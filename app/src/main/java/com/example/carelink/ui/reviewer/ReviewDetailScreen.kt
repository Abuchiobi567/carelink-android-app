package com.example.carelink.ui.reviewer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import com.example.carelink.data.models.EscalationReason
import com.example.carelink.data.models.Priority
import com.example.carelink.data.models.RequestStatus
import com.example.carelink.data.models.Review
import com.example.carelink.data.models.Visit
import com.example.carelink.data.models.WelfareRequest
import com.example.carelink.domain.Actor
import com.example.carelink.domain.RequestWorkflow
import com.example.carelink.domain.WorkflowAction
import com.example.carelink.ui.components.RadioOption
import com.example.carelink.util.DateTimeFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReviewState(
    val request: WelfareRequest? = null,
    val visit: Visit? = null,
    val pastReviews: List<Review> = emptyList(),
    val loaded: Boolean = false,
    val canDecide: Boolean = false,
    val residentSummary: String = "",
    val escalating: Boolean = false,
    val reason: String? = null,
    val newPriority: String = Priority.MEDIUM,
    val extraNotes: String = "",
    val busy: Boolean = false,
    val errorMessage: String? = null,
)

/** The reviewer's decision; everything typed survives rotation (G8). */
class ReviewDetailViewModel(
    private val data: CareLinkData,
    private val requestId: Long,
    private val actor: Actor,
) : ViewModel() {

    private val _state = MutableStateFlow(ReviewState())
    val state: StateFlow<ReviewState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val req = data.findById(requestId)
            val visit = data.latestVisit(requestId)
            val reviews = data.reviewsFor(requestId)
            _state.update {
                it.copy(
                    request = req,
                    visit = visit,
                    pastReviews = reviews,
                    loaded = true,
                    canDecide = req != null && RequestWorkflow.can(actor, req, WorkflowAction.VERIFY),
                    newPriority = req?.priority ?: Priority.MEDIUM,
                )
            }
        }
    }

    fun setResidentSummary(v: String) = _state.update { it.copy(residentSummary = v) }
    fun startEscalating() = _state.update { it.copy(escalating = true, errorMessage = null) }
    fun cancelEscalating() = _state.update {
        it.copy(escalating = false, reason = null, extraNotes = "", errorMessage = null,
            newPriority = it.request?.priority ?: Priority.MEDIUM)
    }
    fun setReason(v: String) = _state.update { it.copy(reason = v, errorMessage = null) }
    fun setNewPriority(v: String) = _state.update { it.copy(newPriority = v) }
    fun setExtraNotes(v: String) = _state.update { it.copy(extraNotes = v) }

    fun verify(onDone: () -> Unit) = decide(onDone, "This visit can no longer be verified") {
        // the server records the review and the new status together
        data.verify(requestId, it.residentSummary)
    }

    fun escalate(onDone: () -> Unit) {
        val reason = _state.value.reason
            ?: return _state.update { it.copy(errorMessage = "Please choose an escalation reason") }
        decide(onDone, "This visit can no longer be escalated") {
            data.escalate(requestId, reason, it.extraNotes, it.newPriority, it.residentSummary)
        }
    }

    private fun decide(onDone: () -> Unit, failure: String, call: suspend (ReviewState) -> Boolean) {
        val s = _state.value
        if (s.busy || !s.canDecide) return
        _state.update { it.copy(busy = true, errorMessage = null) }
        viewModelScope.launch {
            val ok = call(s)
            _state.update { it.copy(busy = false, errorMessage = if (ok) null else failure) }
            if (ok) onDone()
        }
    }
}

@Composable
fun ReviewDetailScreen(
    viewModel: ReviewDetailViewModel,
    onDecisionMade: () -> Unit,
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
            text = "Safeguarding Review",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        val req = state.request
        if (req == null) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(text = if (state.loaded) "Request not found" else "Loading...")
        } else {

        Spacer(modifier = Modifier.height(16.dp))

        SummaryCard(req)

        Spacer(modifier = Modifier.height(16.dp))

        SectionLabel("Visit outcome")
        VisitCard(state.visit)

        // reviewer notes history (extra feature) - only shown when there
        // are previous reviews for this request, e.g. after a re-escalation
        if (state.pastReviews.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            SectionLabel("Previous reviews")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.pastReviews.forEach { r ->
                    PastReviewCard(r)
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        state.errorMessage?.let { errorMessage ->
            Text(
                text = errorMessage,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        SectionLabel("Decision")

        // verify and escalate are open only while the visit awaits review
        if (!state.canDecide) {
            Text(
                text = "Already decided: this request is " +
                    RequestStatus.displayName(req.status).lowercase() + ".",
                style = MaterialTheme.typography.bodyMedium
            )
        } else {
        // shown to the resident on their request; staff notes never are (G12)
        OutlinedTextField(
            value = state.residentSummary,
            onValueChange = viewModel::setResidentSummary,
            label = { Text("Message for the resident (optional)") },
            supportingText = { Text("e.g. \"Your relative is well; no further action is needed.\"") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (!state.escalating) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { viewModel.verify(onDecisionMade) },
                    enabled = !state.busy,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Verify")
                }
                OutlinedButton(
                    onClick = viewModel::startEscalating,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Escalate...")
                }
            }
        } else {
            EscalateForm(
                currentPriority = req.priority,
                selectedReason = state.reason,
                onReasonChange = viewModel::setReason,
                newPriority = state.newPriority,
                onPriorityChange = viewModel::setNewPriority,
                extraNotes = state.extraNotes,
                onNotesChange = viewModel::setExtraNotes,
                onCancel = viewModel::cancelEscalating,
                onConfirm = { viewModel.escalate(onDecisionMade) }
            )
        }
        } // end if allowed to decide

        Spacer(modifier = Modifier.height(24.dp))
        } // end else (req != null)
    }
}

@Composable
private fun EscalateForm(
    currentPriority: String,
    selectedReason: String?,
    onReasonChange: (String) -> Unit,
    newPriority: String,
    onPriorityChange: (String) -> Unit,
    extraNotes: String,
    onNotesChange: (String) -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Escalation reason",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(4.dp))
            // structured escalation reasons (extra feature) - radio group of
            // predefined options keeps reviewers' decisions consistent
            Column {
                EscalationReason.ALL.forEach { option ->
                    RadioOption(
                        label = option,
                        selected = selectedReason == option,
                        onSelect = { onReasonChange(option) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // priority override - bumps the request priority during escalation
            Text(
                text = "New priority (currently $currentPriority)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Row {
                Priority.ALL.forEach { option ->
                    RadioOption(
                        label = option.lowercase().replaceFirstChar { it.uppercase() },
                        selected = newPriority == option,
                        onSelect = { onPriorityChange(option) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = extraNotes,
                onValueChange = onNotesChange,
                label = { Text("Additional notes (optional)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = onConfirm,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Confirm escalation")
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
                text = req.title.ifBlank { "(Untitled request)" },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            if (req.category.isNotBlank()) {
                Text(text = req.category, style = MaterialTheme.typography.bodyMedium)
            }
            if (req.address.isNotBlank()) {
                Text(text = req.address, style = MaterialTheme.typography.bodyMedium)
            }
            if (req.description.isNotBlank()) {
                Text(text = req.description, style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                text = "Priority: ${req.priority}",
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
private fun VisitCard(visit: Visit?) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (visit == null) {
                Text(text = "No visit recorded", style = MaterialTheme.typography.bodyMedium)
                return@Card
            }
            Text(
                text = "Worker's notes",
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.labelMedium
            )
            Text(
                text = visit.outcomeNotes.ifBlank { "(no notes recorded)" },
                style = MaterialTheme.typography.bodyMedium
            )
            if (visit.startedAt != null) {
                val durationMinutes = (visit.completedAt - visit.startedAt) / 60000L
                Text(
                    text = "On site for ${durationMinutes} ${if (durationMinutes == 1L) "minute" else "minutes"}",
                    style = MaterialTheme.typography.labelMedium
                )
            }
            Text(
                text = "Completed at ${DateTimeFormat.dateTime(visit.completedAt)}",
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
private fun PastReviewCard(review: Review) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = RequestStatus.displayName(review.decision),
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodyMedium
            )
            if (review.reason.isNotBlank()) {
                Text(text = review.reason, style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                text = DateTimeFormat.dateTime(review.reviewedAt),
                style = MaterialTheme.typography.labelMedium
            )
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