package com.example.carelink.ui.coordinator

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.carelink.data.models.Priority
import com.example.carelink.data.models.RequestStatus
import com.example.carelink.data.models.User
import com.example.carelink.data.models.WelfareRequest
import com.example.carelink.domain.Actor
import com.example.carelink.domain.RequestWorkflow
import com.example.carelink.domain.WorkflowAction
import com.example.carelink.domain.snapshot
import com.example.carelink.ui.common.RefreshOnResume
import com.example.carelink.ui.common.RefreshableList
import com.example.carelink.ui.components.RadioOption
import com.example.carelink.ui.components.RequestRow
import com.example.carelink.ui.components.RoleTopBar
import com.example.carelink.ui.components.WorkerDropdown

@Composable
fun CoordinatorInboxScreen(
    viewModel: CoordinatorInboxViewModel,
    actor: Actor,
    onAssignSingle: (Long) -> Unit,
    onOpenDetail: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAuditLog: () -> Unit,
    onLogout: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RefreshOnResume { viewModel.refresh() }
    val requests = state.requests
    val selectMode = state.selectMode
    val selectedIds = state.selectedIds

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            RoleTopBar(
                title = "Coordinator Inbox",
                subtitle = "Review, prioritise and assign welfare requests",
                onSettings = onOpenSettings,
                onLogout = onLogout,
                onAuditLog = onOpenAuditLog
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val statusLabel = state.statusFilter
                FilterMenu(
                    label = "Status",
                    current = if (statusLabel == null) "All" else RequestStatus.displayName(statusLabel),
                    options = listOf<String?>(null) + RequestStatus.TIMELINE_ORDER + listOf(RequestStatus.ESCALATED, RequestStatus.CLOSED),
                    renderOption = { value -> if (value == null) "All" else RequestStatus.displayName(value) },
                    onSelect = viewModel::setStatusFilter,
                    modifier = Modifier.weight(1f)
                )
                FilterMenu(
                    label = "Priority",
                    current = state.priorityFilter ?: "All",
                    options = listOf<String?>(null) + Priority.ALL,
                    renderOption = { it ?: "All" },
                    onSelect = viewModel::setPriorityFilter,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = state.groupByTag,
                    onCheckedChange = viewModel::setGroupByTag
                )
                Text(text = "Group by tag")

                Spacer(modifier = Modifier.weight(1f))

                if (selectMode) {
                    Text(
                        text = "${selectedIds.size} selected",
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(onClick = viewModel::cancelSelecting) { Text("Cancel") }
                } else {
                    TextButton(onClick = viewModel::startSelecting) { Text("Select multiple") }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            RefreshableList(
                loading = state.loading,
                refreshing = state.refreshing,
                isEmpty = requests.isEmpty(),
                onRefresh = { viewModel.refresh(pulled = true) },
                emptyTitle = "No requests",
                emptyMessage = "Nothing matches the current filters",
                modifier = Modifier.weight(1f)
            ) {
                val grouped = if (state.groupByTag) groupRequestsByTag(requests) else null
                if (grouped != null) {
                    grouped.forEach { (tag, group) ->
                        item(key = "header-$tag") {
                            Text(
                                text = if (tag.isBlank()) "Ungrouped" else tag,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }
                        items(group, key = { "row-${it.id}" }) { req ->
                            InboxRow(
                                req = req,
                                selectMode = selectMode,
                                selected = selectedIds.contains(req.id),
                                canSelect = selectMode && RequestWorkflow.can(actor, req, WorkflowAction.ASSIGN),
                                onToggleSelect = { viewModel.toggleSelected(req.id) },
                                onOpen = { openRequest(req, actor, onAssignSingle, onOpenDetail) }
                            )
                        }
                    }
                } else {
                    items(requests, key = { it.id }) { req ->
                        InboxRow(
                            req = req,
                            selectMode = selectMode,
                            selected = selectedIds.contains(req.id),
                            canSelect = selectMode && RequestWorkflow.can(actor, req, WorkflowAction.ASSIGN),
                            onToggleSelect = { viewModel.toggleSelected(req.id) },
                            onOpen = { openRequest(req, actor, onAssignSingle, onOpenDetail) }
                        )
                    }
                }
            }

            if (selectMode && selectedIds.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = viewModel::openBulkAssign,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Bulk assign (${selectedIds.size})")
                }
            }
        }

        state.bulk?.let { form ->
            BulkAssignPanel(
                selectedCount = selectedIds.size,
                form = form,
                onWorker = viewModel::setBulkWorker,
                onPriority = viewModel::setBulkPriority,
                onDeadlineDays = viewModel::setBulkDeadlineDays,
                onAssign = viewModel::assignSelected,
                onDismiss = viewModel::closeBulkAssign
            )
        }
    }
}

// requests the coordinator can act on (assign, re-visit or close) open the
// action screen; everything else opens read-only detail
private fun openRequest(
    req: WelfareRequest,
    actor: Actor,
    onAssignSingle: (Long) -> Unit,
    onOpenDetail: (Long) -> Unit
) {
    val actionable = RequestWorkflow.availableActions(req.snapshot(), actor).any {
        it == WorkflowAction.ASSIGN || it == WorkflowAction.REASSIGN || it == WorkflowAction.CLOSE
    }
    if (actionable) onAssignSingle(req.id) else onOpenDetail(req.id)
}

// groups by group_tag - empty-tag requests fall under "Ungrouped" at the end
private fun groupRequestsByTag(requests: List<WelfareRequest>): List<Pair<String, List<WelfareRequest>>> {
    val withTag = requests.filter { it.groupTag.isNotBlank() }.groupBy { it.groupTag }
    val withoutTag = requests.filter { it.groupTag.isBlank() }
    val result = mutableListOf<Pair<String, List<WelfareRequest>>>()
    withTag.forEach { (tag, list) -> result.add(tag to list) }
    if (withoutTag.isNotEmpty()) result.add("" to withoutTag)
    return result
}

@Composable
private fun InboxRow(
    req: WelfareRequest,
    selectMode: Boolean,
    selected: Boolean,
    // bulk assign covers new requests only; re-visits are assigned one at a time
    canSelect: Boolean,
    onToggleSelect: () -> Unit,
    onOpen: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (selectMode) {
            Checkbox(
                checked = selected,
                onCheckedChange = { if (canSelect) onToggleSelect() },
                enabled = canSelect
            )
        }
        RequestRow(
            request = req,
            onClick = {
                if (selectMode) {
                    if (canSelect) onToggleSelect()
                } else {
                    onOpen()
                }
            },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun FilterMenu(
    label: String,
    current: String,
    options: List<String?>,
    renderOption: (String?) -> String,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(text = "$label: $current")
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(renderOption(option)) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    }
                )
            }
        }
    }
}

// inline panel for assigning many requests at once (the chosen extra feature)
@Composable
private fun BulkAssignPanel(
    selectedCount: Int,
    form: BulkAssignForm,
    onWorker: (User) -> Unit,
    onPriority: (String) -> Unit,
    onDeadlineDays: (Int) -> Unit,
    onAssign: () -> Unit,
    onDismiss: () -> Unit
) {
    val assigning = form.assigning
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.4f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        // empty onClick so taps inside the card don't bubble to the scrim
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .clickable(onClick = {})
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Bulk Assignment",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "$selectedCount requests will be assigned with the same priority, deadline and worker",
                    style = MaterialTheme.typography.bodyMedium
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text("Priority", fontWeight = FontWeight.SemiBold)
                Row {
                    Priority.ALL.forEach { option ->
                        RadioOption(
                            label = option.lowercase().replaceFirstChar { it.uppercase() },
                            selected = form.priority == option,
                            onSelect = { onPriority(option) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text("Deadline", fontWeight = FontWeight.SemiBold)
                Column {
                    listOf(1, 3, 7, 14).forEach { days ->
                        RadioOption(
                            label = "$days ${if (days == 1) "day" else "days"} from now",
                            selected = form.deadlineDays == days,
                            onSelect = { onDeadlineDays(days) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text("Support Worker", fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(4.dp))
                WorkerDropdown(
                    workers = form.workers,
                    selected = form.worker,
                    onSelected = onWorker
                )

                if (form.error != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = form.error,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        enabled = !assigning
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = onAssign,
                        modifier = Modifier.weight(1f),
                        enabled = !assigning
                    ) {
                        Text(if (assigning) "Assigning..." else "Assign all")
                    }
                }
            }
        }
    }
}
