package com.example.carelink.ui.coordinator

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.carelink.data.CareLinkData
import com.example.carelink.data.models.Priority
import com.example.carelink.data.models.User
import com.example.carelink.data.models.WelfareRequest
import com.example.carelink.util.MILLIS_PER_DAY
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The bulk-assign form, open while non-null. */
data class BulkAssignForm(
    val workers: List<User> = emptyList(),
    /** Open visits per worker id, so the coordinator can spread the load. */
    val openVisits: Map<String, Int> = emptyMap(),
    val worker: User? = null,
    val priority: String = Priority.MEDIUM,
    val deadlineDays: Int = 3,
    val error: String? = null,
    val assigning: Boolean = false,
)

data class InboxState(
    val requests: List<WelfareRequest> = emptyList(),
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val statusFilter: String? = null,
    val priorityFilter: String? = null,
    val groupByTag: Boolean = false,
    val selectMode: Boolean = false,
    val selectedIds: Set<Long> = emptySet(),
    val bulk: BulkAssignForm? = null,
)

/**
 * Everything on the coordinator inbox (filters, grouping, multi-select and the
 * bulk-assign form) lives here, so none of it is lost when the phone rotates.
 */
class CoordinatorInboxViewModel(
    private val data: CareLinkData,
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val _state = MutableStateFlow(InboxState())
    val state: StateFlow<InboxState> = _state.asStateFlow()

    private var loadJob: Job? = null

    fun refresh(pulled: Boolean = false) {
        // a newer request (e.g. a filter change) wins over one still loading
        loadJob?.cancel()
        if (pulled) _state.update { it.copy(refreshing = true) }
        val (status, priority) = _state.value.let { it.statusFilter to it.priorityFilter }
        loadJob = viewModelScope.launch {
            val requests = data.findInbox(status, priority)
            _state.update { it.copy(requests = requests, loading = false, refreshing = false) }
        }
    }

    fun setStatusFilter(status: String?) {
        _state.update { it.copy(statusFilter = status) }
        refresh()
    }

    fun setPriorityFilter(priority: String?) {
        _state.update { it.copy(priorityFilter = priority) }
        refresh()
    }

    fun setGroupByTag(group: Boolean) = _state.update { it.copy(groupByTag = group) }

    fun startSelecting() = _state.update { it.copy(selectMode = true) }

    fun cancelSelecting() = _state.update { it.copy(selectMode = false, selectedIds = emptySet()) }

    fun toggleSelected(id: Long) = _state.update {
        it.copy(selectedIds = if (id in it.selectedIds) it.selectedIds - id else it.selectedIds + id)
    }

    // ------------------------------------------------------- bulk assign

    fun openBulkAssign() {
        _state.update { it.copy(bulk = BulkAssignForm()) }
        viewModelScope.launch {
            val workers = data.findWorkers()
            val openVisits = data.workload().associate { it.workerId to it.openVisits }
            updateBulk { it.copy(workers = workers, openVisits = openVisits) }
        }
    }

    fun closeBulkAssign() = _state.update { it.copy(bulk = null) }

    fun setBulkWorker(worker: User) = updateBulk { it.copy(worker = worker, error = null) }
    fun setBulkPriority(priority: String) = updateBulk { it.copy(priority = priority) }
    fun setBulkDeadlineDays(days: Int) = updateBulk { it.copy(deadlineDays = days) }

    fun assignSelected() {
        val form = _state.value.bulk ?: return
        if (form.assigning) return
        val worker = form.worker ?: return updateBulk { it.copy(error = "Please choose a Support Worker") }
        val ids = _state.value.selectedIds.toList()
        updateBulk { it.copy(assigning = true, error = null) }
        viewModelScope.launch {
            val deadline = now() + form.deadlineDays.toLong() * MILLIS_PER_DAY
            // each assignment is its own server transaction; the server
            // re-checks every request's status
            var assigned = 0
            for (id in ids) {
                val req = data.findById(id) ?: continue
                val ok = data.assign(
                    requestId = id,
                    currentStatus = req.status,
                    workerId = worker.id,
                    priority = form.priority,
                    deadlineMillis = deadline,
                    internalNotes = req.internalNotes
                )
                if (ok) assigned++
            }
            if (assigned == 0) {
                updateBulk { it.copy(assigning = false, error = "No requests could be assigned") }
            } else {
                _state.update { it.copy(bulk = null, selectMode = false, selectedIds = emptySet()) }
                refresh()
            }
        }
    }

    private fun updateBulk(change: (BulkAssignForm) -> BulkAssignForm) =
        _state.update { s -> s.bulk?.let { s.copy(bulk = change(it)) } ?: s }
}
