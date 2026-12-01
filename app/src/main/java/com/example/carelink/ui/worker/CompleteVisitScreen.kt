package com.example.carelink.ui.worker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.carelink.data.CareLinkData
import com.example.carelink.data.models.RequestStatus
import com.example.carelink.data.models.WelfareRequest
import com.example.carelink.domain.Actor
import com.example.carelink.domain.RequestWorkflow
import com.example.carelink.domain.WorkflowAction
import com.example.carelink.ui.components.DeadlineChip
import com.example.carelink.util.DateTimeFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CompleteVisitState(
    val request: WelfareRequest? = null,
    val loaded: Boolean = false,
    val canComplete: Boolean = false,
    val notes: String = "",
    /** 0 = the optional visit timer wasn't started. */
    val startedAtMillis: Long = 0L,
    val busy: Boolean = false,
    val errorMessage: String? = null,
)

/** The worker's visit form; notes and the timer survive rotation (G8). */
class CompleteVisitViewModel(
    private val data: CareLinkData,
    private val requestId: Long,
    private val actor: Actor,
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val _state = MutableStateFlow(CompleteVisitState())
    val state: StateFlow<CompleteVisitState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val req = data.findById(requestId)
            _state.update {
                it.copy(
                    request = req,
                    loaded = true,
                    canComplete = req != null && RequestWorkflow.can(actor, req, WorkflowAction.COMPLETE_VISIT),
                )
            }
        }
    }

    fun setNotes(v: String) = _state.update { it.copy(notes = v, errorMessage = null) }
    fun startTimer() = _state.update { it.copy(startedAtMillis = now()) }
    fun resetTimer() = _state.update { it.copy(startedAtMillis = 0L) }

    fun complete(onCompleted: () -> Unit) {
        val s = _state.value
        if (s.busy || !s.canComplete) return
        if (s.notes.isBlank()) return _state.update { it.copy(errorMessage = "Please add outcome notes first") }
        _state.update { it.copy(busy = true, errorMessage = null) }
        viewModelScope.launch {
            // one server call saves the visit and the new status together
            val ok = data.completeVisit(requestId, s.notes, s.startedAtMillis.takeIf { it > 0L })
            _state.update {
                it.copy(busy = false, errorMessage = if (ok) null else "This visit can no longer be marked completed")
            }
            if (ok) onCompleted()
        }
    }
}

@Composable
fun CompleteVisitScreen(
    viewModel: CompleteVisitViewModel,
    onCompleted: () -> Unit,
    onBack: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        TextButton(onClick = onBack) { Text("< Back") }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Complete Visit",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        val req = state.request
        if (req == null) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(text = if (state.loaded) "Visit not found" else "Loading...")
        } else {

        Spacer(modifier = Modifier.height(16.dp))

        SummaryCard(req)

        Spacer(modifier = Modifier.height(16.dp))

        // only the assigned worker, and only while the visit is still open
        if (!state.canComplete) {
            Text(
                text = if (req.status == RequestStatus.ASSIGNED) "This visit is assigned to another worker."
                else "This visit is no longer open: it is " + RequestStatus.displayName(req.status).lowercase() + ".",
                style = MaterialTheme.typography.bodyMedium
            )
        } else {
        SectionLabel("Visit timer (optional)")
        TimerSection(
            startedAtMillis = state.startedAtMillis,
            onStart = viewModel::startTimer,
            onClear = viewModel::resetTimer
        )

        Spacer(modifier = Modifier.height(16.dp))

        SectionLabel("Outcome notes")
        OutlinedTextField(
            value = state.notes,
            onValueChange = viewModel::setNotes,
            label = { Text("What happened during the visit?") },
            minLines = 4,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = "Notes are required before you can mark the visit completed",
            style = MaterialTheme.typography.labelMedium
        )

        state.errorMessage?.let { message ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        // mandatory notes gate - the chosen extra feature.
        // disable the button until notes are non-blank.
        Button(
            onClick = { viewModel.complete(onCompleted) },
            enabled = state.notes.isNotBlank() && !state.busy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Mark Visit Completed")
        }
        } // end if allowed to complete

        Spacer(modifier = Modifier.height(24.dp))
        } // end else (req != null)
    }
}

@Composable
private fun TimerSection(
    startedAtMillis: Long,
    onStart: () -> Unit,
    onClear: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            if (startedAtMillis <= 0L) {
                Text(
                    text = "Tap Start when you arrive at the visit",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(onClick = onStart) {
                    Text("Start visit timer")
                }
            } else {
                Text(
                    text = "Visit started at ${DateTimeFormat.dateTime(startedAtMillis)}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Duration will be recorded when you mark the visit completed",
                    style = MaterialTheme.typography.labelMedium
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(onClick = onClear) {
                    Text("Reset timer")
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(req: WelfareRequest) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = req.title.ifBlank { "(Untitled visit)" },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            if (req.address.isNotBlank()) {
                Text(text = req.address, style = MaterialTheme.typography.bodyMedium)
            }
            if (req.description.isNotBlank()) {
                Text(text = req.description, style = MaterialTheme.typography.bodyMedium)
            }
            if (req.internalNotes.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Coordinator notes",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(text = req.internalNotes, style = MaterialTheme.typography.bodyMedium)
            }
            if (req.deadlineMillis != null) {
                Spacer(modifier = Modifier.height(8.dp))
                DeadlineChip(deadlineMillis = req.deadlineMillis)
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(bottom = 6.dp)
    )
}