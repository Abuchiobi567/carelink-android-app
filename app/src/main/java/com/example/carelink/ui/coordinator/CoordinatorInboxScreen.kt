package com.example.carelink.ui.coordinator

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.layout
import com.example.carelink.util.DeadlineFormatter
import com.example.carelink.ui.theme.CareLinkTheme
import com.example.carelink.ui.common.greeting
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.Surface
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import com.example.carelink.ui.components.ScreenHeader
import com.example.carelink.ui.components.SectionTitle
import com.example.carelink.ui.components.WorkerDropdown

@Composable
fun CoordinatorInboxScreen(
    viewModel: CoordinatorInboxViewModel,
    actor: Actor,
    onAssignSingle: (Long) -> Unit,
    onOpenDetail: (Long) -> Unit,
    userName: String = "",
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RefreshOnResume { viewModel.refresh() }
    val requests = state.requests
    val selectMode = state.selectMode
    val selectedIds = state.selectedIds

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            RefreshableList(
                loading = state.loading,
                refreshing = state.refreshing,
                isEmpty = requests.isEmpty(),
                onRefresh = { viewModel.refresh(pulled = true) },
                emptyTitle = "Nothing here",
                emptyMessage = "No requests match these filters.",
                modifier = Modifier.weight(1f),
                header = {
                    item(key = "header") {
                        ScreenHeader(title = "Today's inbox", eyebrow = greeting(userName)) {
                            if (selectMode) {
                                TextButton(onClick = viewModel::cancelSelecting) { Text("Cancel") }
                            } else {
                                OutlinedButton(onClick = viewModel::startSelecting) { Text("Select") }
                            }
                        }
                    }
                    // the at-a-glance numbers only make sense for the unfiltered inbox
                    if (!state.loading && state.statusFilter == null && state.priorityFilter == null && requests.isNotEmpty()) {
                        item(key = "summary") { InboxSummary(requests) }
                    }
                    item(key = "filters") {
                        InboxFilters(
                            statusFilter = state.statusFilter,
                            priorityFilter = state.priorityFilter,
                            groupByTag = state.groupByTag,
                            onStatus = viewModel::setStatusFilter,
                            onPriority = viewModel::setPriorityFilter,
                            onGroupByTag = viewModel::setGroupByTag
                        )
                    }
                    if (selectMode) item(key = "selecting") {
                        Text(
                            text = "${selectedIds.size} selected · new requests can be assigned together",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            ) {
                val groups = if (state.groupByTag) groupRequestsByTag(requests) else listOf(null to requests)
                groups.forEach { (tag, group) ->
                    if (tag != null) item(key = "header-$tag") { SectionTitle(tag.ifBlank { "Ungrouped" }) }
                    items(group, key = { "row-${it.id}" }) { req ->
                        InboxRow(
                            req = req,
                            actor = actor,
                            selectMode = selectMode,
                            selected = selectedIds.contains(req.id),
                            canSelect = selectMode && RequestWorkflow.can(actor, req, WorkflowAction.ASSIGN),
                            onToggleSelect = { viewModel.toggleSelected(req.id) },
                            onAct = { onAssignSingle(req.id) },
                            onOpen = { openRequest(req, actor, onAssignSingle, onOpenDetail) }
                        )
                    }
                }
            }

            if (selectMode && selectedIds.isNotEmpty()) {
                Button(
                    onClick = viewModel::openBulkAssign,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).height(52.dp)
                ) {
                    Text("Assign ${selectedIds.size} ${if (selectedIds.size == 1) "request" else "requests"}")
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
    actor: Actor,
    selectMode: Boolean,
    selected: Boolean,
    // bulk assign covers new requests only; re-visits are assigned one at a time
    canSelect: Boolean,
    onToggleSelect: () -> Unit,
    onAct: () -> Unit,
    onOpen: () -> Unit
) {
    val actions = RequestWorkflow.availableActions(req.snapshot(), actor)
    val actionLabel = when {
        WorkflowAction.ASSIGN in actions -> "Assign"
        WorkflowAction.REASSIGN in actions -> "Reassign"
        WorkflowAction.CLOSE in actions -> "Close case"
        else -> null
    }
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
            showPriority = true,
            onClick = {
                if (selectMode) {
                    if (canSelect) onToggleSelect()
                } else {
                    onOpen()
                }
            },
            action = if (selectMode || actionLabel == null) null else {
                {
                    if (actionLabel == "Assign") {
                        Button(onClick = onAct, modifier = Modifier.height(40.dp)) { Text(actionLabel) }
                    } else {
                        OutlinedButton(onClick = onAct, modifier = Modifier.height(40.dp)) { Text(actionLabel) }
                    }
                }
            },
            modifier = Modifier.weight(1f)
        )
    }
}

/** Dark card: how many cases are late, then new / escalated / with workers. */
@Composable
private fun InboxSummary(requests: List<WelfareRequest>) {
    val open = requests.filter { it.status !in RequestWorkflow.TERMINAL }
    val late = open.count { DeadlineFormatter.isOverdue(it.deadlineMillis) }
    val toAssign = open.count { it.status == RequestStatus.SUBMITTED || it.status == RequestStatus.UNDER_REVIEW }
    val escalated = open.count { it.status == RequestStatus.ESCALATED }
    val withWorkers = open.count { it.status == RequestStatus.ASSIGNED }
    val ink = CareLinkTheme.colors.ink
    Surface(
        color = ink.container,
        contentColor = Color.White,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                when (late) {
                    0 -> "Nothing is past its deadline"
                    1 -> "1 case is past its deadline"
                    else -> "$late cases are past their deadline"
                },
                style = MaterialTheme.typography.titleSmall
            )
            Spacer(Modifier.height(14.dp))
            Row {
                SummaryNumber("$toAssign", "To assign", ink.content, Modifier.weight(1f))
                SummaryNumber("$escalated", "Escalated", ink.content, Modifier.weight(1f))
                SummaryNumber("$withWorkers", "With workers", ink.content, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SummaryNumber(value: String, label: String, labelColor: Color, modifier: Modifier) {
    Column(modifier = modifier.semantics(mergeDescendants = true) {}) {
        Text(value, style = MaterialTheme.typography.headlineSmall)
        Text(label, style = MaterialTheme.typography.bodySmall, color = labelColor)
    }
}

/** Widens a child past its parent's horizontal padding by [margin] on each side. */
private fun Modifier.bleed(margin: Dp) = layout { measurable, constraints ->
    val extra = (margin * 2).roundToPx()
    val placeable = measurable.measure(
        constraints.copy(minWidth = constraints.minWidth + extra, maxWidth = constraints.maxWidth + extra)
    )
    layout(placeable.width - extra, placeable.height) { placeable.place(-extra / 2, 0) }
}

private val STATUS_FILTERS = listOf<String?>(
    null, RequestStatus.SUBMITTED, RequestStatus.UNDER_REVIEW, RequestStatus.ASSIGNED,
    RequestStatus.VISIT_COMPLETED, RequestStatus.ESCALATED, RequestStatus.VERIFIED, RequestStatus.CLOSED,
)

@Composable
private fun InboxFilters(
    statusFilter: String?,
    priorityFilter: String?,
    groupByTag: Boolean,
    onStatus: (String?) -> Unit,
    onPriority: (String?) -> Unit,
    onGroupByTag: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // the chips scroll under the page margins out to the screen edges,
        // while the first and last chip still line up with the cards
        Row(
            modifier = Modifier
                .bleed(20.dp)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            STATUS_FILTERS.forEach { status ->
                FilterChip(
                    selected = statusFilter == status,
                    onClick = { onStatus(status) },
                    label = { Text(if (status == null) "All" else RequestStatus.displayName(status)) }
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            var open by remember { mutableStateOf(false) }
            Box {
                FilterChip(
                    selected = priorityFilter != null,
                    onClick = { open = true },
                    label = { Text("Priority: ${priorityFilter?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "Any"}") },
                    trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null) }
                )
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    (listOf<String?>(null) + Priority.ALL).forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "Any") },
                            onClick = {
                                onPriority(option)
                                open = false
                            }
                        )
                    }
                }
            }
            FilterChip(
                selected = groupByTag,
                onClick = { onGroupByTag(!groupByTag) },
                label = { Text("Group by tag") }
            )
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
                    openVisits = form.openVisits,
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
