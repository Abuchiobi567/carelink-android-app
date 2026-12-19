package com.example.carelink.ui.resident

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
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
import com.example.carelink.data.models.Review
import com.example.carelink.data.models.Visit
import com.example.carelink.data.models.WelfareRequest
import com.example.carelink.domain.RequestWorkflow
import com.example.carelink.ui.common.RefreshOnResume
import com.example.carelink.ui.components.DeadlineChip
import com.example.carelink.ui.components.StatusTimeline
import com.example.carelink.util.DateTimeFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class RequestDetailState(
    val request: WelfareRequest? = null,
    val visit: Visit? = null,
    val review: Review? = null,
    val loaded: Boolean = false,
)

/** Read-only detail; refreshed whenever the screen comes back into view. */
class RequestDetailViewModel(
    private val data: CareLinkData,
    private val requestId: Long,
) : ViewModel() {

    private val _state = MutableStateFlow(RequestDetailState())
    val state: StateFlow<RequestDetailState> = _state.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            val request = data.findById(requestId)
            // staff only: row-level security returns nothing to residents (G12)
            val visit = data.latestVisit(requestId)
            val review = data.reviewsFor(requestId).firstOrNull()
            _state.value = RequestDetailState(request, visit, review, loaded = true)
        }
    }
}

@Composable
fun RequestDetailScreen(
    viewModel: RequestDetailViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RefreshOnResume { viewModel.refresh() }
    val request = state.request
    val visit = state.visit
    val review = state.review
    val loaded = state.loaded

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        TextButton(onClick = onBack) { Text("< Back") }

        val req = request
        if (req == null) {
            Text(
                text = if (loaded) "Request not found" else "Loading...",
                style = MaterialTheme.typography.bodyMedium
            )
        } else {
            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = req.title.ifBlank { "(Untitled request)" },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(16.dp))

            SectionLabel("Progress")
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    StatusTimeline(currentStatus = req.status)
                }
            }

            // a finished case can't be overdue
            if (req.deadlineMillis != null && req.status !in RequestWorkflow.TERMINAL) {
                Spacer(modifier = Modifier.height(12.dp))
                DeadlineChip(deadlineMillis = req.deadlineMillis)
            }

            Spacer(modifier = Modifier.height(16.dp))

            SectionLabel("Request details")
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabelledValue("Category", req.category.ifBlank { "—" })
                    LabelledValue("Address", req.address.ifBlank { "—" })
                    LabelledValue("Description", req.description.ifBlank { "—" })
                    if (req.notes.isNotBlank()) {
                        LabelledValue("Additional notes", req.notes)
                    }
                    LabelledValue("Submitted", DateTimeFormat.dateTime(req.createdAt))
                    LabelledValue("Last updated", DateTimeFormat.dateTime(req.updatedAt))
                }
            }

            // what CareLink tells the resident about the outcome
            if (req.residentSummary.isNotBlank()) {
                Spacer(modifier = Modifier.height(16.dp))
                SectionLabel("Update from CareLink")
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = req.residentSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            // staff only: visit outcome once a Support Worker has completed the visit
            if (visit != null) {
                Spacer(modifier = Modifier.height(16.dp))
                SectionLabel("Visit outcome")
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LabelledValue("Notes", visit?.outcomeNotes?.ifBlank { "—" } ?: "—")
                        LabelledValue("Completed at", DateTimeFormat.dateTime(visit.completedAt))
                    }
                }
            }

            // staff only: the Safeguarding Reviewer's decision
            if (review != null) {
                Spacer(modifier = Modifier.height(16.dp))
                SectionLabel("Safeguarding decision")
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LabelledValue("Decision", RequestStatus.displayName(review.decision))
                        if (review.reason.isNotBlank()) {
                            LabelledValue("Reason", review.reason)
                        }
                        LabelledValue("Reviewed at", DateTimeFormat.dateTime(review.reviewedAt))
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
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

@Composable
private fun LabelledValue(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(text = value, style = MaterialTheme.typography.bodyMedium)
    }
}
