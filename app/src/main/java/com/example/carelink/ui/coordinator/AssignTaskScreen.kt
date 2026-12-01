package com.example.carelink.ui.coordinator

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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.carelink.data.models.Priority
import com.example.carelink.data.models.RequestStatus
import com.example.carelink.data.models.WelfareRequest
import com.example.carelink.domain.WorkflowAction
import com.example.carelink.ui.components.RadioOption
import com.example.carelink.ui.components.WorkerDropdown
import com.example.carelink.util.DateTimeFormat

// quick-pick deadline options - simpler than a date picker and covers the
// usual response windows for welfare check-ins
private data class DeadlineChoice(val label: String, val days: Int)

private val deadlineChoices = listOf(
    DeadlineChoice("Same day (1 day)", 1),
    DeadlineChoice("3 days", 3),
    DeadlineChoice("1 week", 7),
    DeadlineChoice("2 weeks", 14)
)

@Composable
fun AssignTaskScreen(
    viewModel: AssignTaskViewModel,
    onAssigned: () -> Unit,
    onBack: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val actor = viewModel.actor
    val req = state.request

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        TextButton(onClick = onBack) { Text("< Back") }

        Spacer(modifier = Modifier.height(8.dp))

        val isEscalated = req?.status == RequestStatus.ESCALATED
        Text(
            text = if (isEscalated) "Escalated Case" else "Assign Welfare Request",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        if (req == null) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(text = if (state.loaded) "Request not found" else "Loading...")
            return@Column
        }

        Spacer(modifier = Modifier.height(16.dp))

        SummaryCard(req)

        Spacer(modifier = Modifier.height(16.dp))

        // offer only what the workflow allows this coordinator to do now
        val canAssign = state.can(actor, WorkflowAction.ASSIGN) || state.can(actor, WorkflowAction.REASSIGN)
        val canClose = state.can(actor, WorkflowAction.CLOSE)
        if (!canAssign && !canClose) {
            Text(
                text = "Nothing to do here: this request is " +
                    RequestStatus.displayName(req.status).lowercase() + ".",
                style = MaterialTheme.typography.bodyMedium
            )
        }

        // opening a request no longer changes its status (G9); a coordinator
        // can say they're on it, or go straight to assigning
        if (state.can(actor, WorkflowAction.START_REVIEW)) {
            OutlinedButton(
                onClick = viewModel::startReview,
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Mark as under review")
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        if (canAssign) {
            SectionLabel("Priority")
            Row {
                Priority.ALL.forEach { option ->
                    RadioOption(
                        label = option.lowercase().replaceFirstChar { it.uppercase() },
                        selected = state.priority == option,
                        onSelect = { viewModel.setPriority(option) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            SectionLabel("Response deadline")
            Column {
                deadlineChoices.forEach { option ->
                    RadioOption(
                        label = option.label,
                        selected = state.deadlineDays == option.days,
                        onSelect = { viewModel.setDeadlineDays(option.days) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            SectionLabel("Assign to Support Worker")
            WorkerDropdown(
                workers = state.workers,
                selected = state.worker,
                onSelected = viewModel::setWorker
            )

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = state.internalNotes,
                onValueChange = viewModel::setInternalNotes,
                label = { Text("Internal notes (staff only)") },
                supportingText = { Text("Coordinators, reviewers and the assigned worker see these; the resident doesn't") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = state.groupTag,
                onValueChange = viewModel::setGroupTag,
                label = { Text("Group tag (optional, e.g. address)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            state.assignError?.let {
                Spacer(modifier = Modifier.height(12.dp))
                Text(text = it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = { viewModel.assign(onAssigned) },
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isEscalated) "Assign re-visit" else "Assign")
            }
        }

        // an escalated case either goes back for a re-visit (above) or is closed
        // because another service has taken it on
        if (canClose) {
            Spacer(modifier = Modifier.height(24.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(16.dp))

            SectionLabel("Or close this case")
            Text(
                text = "Close it when another service (adult social care, police, NHS) " +
                    "has taken it on and no more CareLink visits are needed.",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = state.closeReason,
                onValueChange = viewModel::setCloseReason,
                label = { Text("Reason for closing (required)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = state.closeSummary,
                onValueChange = viewModel::setCloseSummary,
                label = { Text("Message for the resident (optional)") },
                supportingText = { Text("Shown to the resident; staff notes are not") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            state.closeError?.let {
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = { viewModel.close(onAssigned) },
                enabled = !state.busy,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Close case")
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

// short read-only summary of the request the coordinator is acting on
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
                text = "Submitted ${DateTimeFormat.dateTime(req.createdAt)}",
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