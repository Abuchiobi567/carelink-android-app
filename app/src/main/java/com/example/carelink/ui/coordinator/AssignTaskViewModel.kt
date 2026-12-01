package com.example.carelink.ui.coordinator

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.carelink.data.CareLinkData
import com.example.carelink.data.models.Priority
import com.example.carelink.data.models.User
import com.example.carelink.data.models.WelfareRequest
import com.example.carelink.domain.Actor
import com.example.carelink.domain.RequestWorkflow
import com.example.carelink.domain.WorkflowAction
import com.example.carelink.util.MILLIS_PER_DAY
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AssignState(
    val request: WelfareRequest? = null,
    val loaded: Boolean = false,
    val workers: List<User> = emptyList(),
    /** Open visits per worker id, so the coordinator can spread the load. */
    val openVisits: Map<String, Int> = emptyMap(),
    val worker: User? = null,
    val priority: String = Priority.MEDIUM,
    /** 0 = not picked yet. */
    val deadlineDays: Int = 0,
    val internalNotes: String = "",
    val groupTag: String = "",
    val closeReason: String = "",
    val closeSummary: String = "",
    val busy: Boolean = false,
    val assignError: String? = null,
    val closeError: String? = null,
) {
    fun can(actor: Actor, action: WorkflowAction) =
        request != null && RequestWorkflow.can(actor, request, action)
}

/**
 * The coordinator's action screen for one request: assign it, send an
 * escalated case back for a re-visit, or close it. Everything typed lives here,
 * so rotation keeps it (G8). Opening the screen no longer changes the
 * request's status; starting a review is an explicit action (G9).
 */
class AssignTaskViewModel(
    private val data: CareLinkData,
    private val requestId: Long,
    val actor: Actor,
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val _state = MutableStateFlow(AssignState())
    val state: StateFlow<AssignState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val req = data.findById(requestId)
            val workers = data.findWorkers()
            val openVisits = data.workload().associate { it.workerId to it.openVisits }
            _state.update {
                it.copy(
                    request = req,
                    loaded = true,
                    workers = workers,
                    openVisits = openVisits,
                    priority = req?.priority ?: Priority.MEDIUM,
                    internalNotes = req?.internalNotes.orEmpty(),
                    groupTag = req?.groupTag.orEmpty(),
                )
            }
        }
    }

    fun setWorker(v: User) = _state.update { it.copy(worker = v, assignError = null) }
    fun setPriority(v: String) = _state.update { it.copy(priority = v) }
    fun setDeadlineDays(v: Int) = _state.update { it.copy(deadlineDays = v, assignError = null) }
    fun setInternalNotes(v: String) = _state.update { it.copy(internalNotes = v) }
    fun setGroupTag(v: String) = _state.update { it.copy(groupTag = v) }
    fun setCloseReason(v: String) = _state.update { it.copy(closeReason = v, closeError = null) }
    fun setCloseSummary(v: String) = _state.update { it.copy(closeSummary = v) }

    /** Marks a newly submitted request as being looked at; optional, never automatic. */
    fun startReview() = act {
        if (data.startReview(requestId)) {
            val req = data.findById(requestId)
            _state.update { it.copy(request = req ?: it.request) }
        }
    }

    fun assign(onDone: () -> Unit) {
        val s = _state.value
        val req = s.request ?: return
        val worker = s.worker ?: return _state.update { it.copy(assignError = "Please choose a Support Worker") }
        if (s.deadlineDays <= 0) return _state.update { it.copy(assignError = "Please pick a deadline") }
        act {
            // ASSIGN for new requests, REASSIGN (re-visit) for escalated ones
            val ok = data.assign(
                requestId = requestId,
                currentStatus = req.status,
                workerId = worker.id,
                priority = s.priority,
                deadlineMillis = now() + s.deadlineDays.toLong() * MILLIS_PER_DAY,
                internalNotes = s.internalNotes,
            )
            if (!ok) {
                _state.update { it.copy(assignError = "This request can't be assigned (it may already be in progress)") }
            } else {
                data.setGroupTag(requestId, s.groupTag)
                onDone()
            }
        }
    }

    fun close(onDone: () -> Unit) {
        val s = _state.value
        val reason = s.closeReason.trim()
        if (reason.isEmpty()) return _state.update { it.copy(closeError = "Please say why the case is being closed") }
        act {
            if (data.close(requestId, reason, s.closeSummary)) onDone()
            else _state.update { it.copy(closeError = "This case can no longer be closed") }
        }
    }

    // one action at a time, so a double tap can't act twice
    private fun act(block: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, assignError = null, closeError = null) }
        viewModelScope.launch {
            try {
                block()
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }
}
