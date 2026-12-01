package com.example.carelink.ui.coordinator

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.carelink.data.CareLinkData
import com.example.carelink.data.models.WorkerLoad
import com.example.carelink.ui.common.ListViewModel
import com.example.carelink.ui.common.RefreshOnResume
import com.example.carelink.ui.common.RefreshableList
import com.example.carelink.ui.components.CareCard
import com.example.carelink.ui.components.Pill
import com.example.carelink.ui.components.ScreenHeader
import com.example.carelink.ui.components.SectionTitle
import com.example.carelink.ui.theme.CareLinkTheme

/** Every support worker's load, from worker_workload(), busiest first. */
class TeamWorkloadViewModel(data: CareLinkData) : ListViewModel<WorkerLoad>(data::workload)

/**
 * Who should take the next case: fewest open visits, then fewest overdue,
 * then fewest high-priority, then by name so the choice is stable.
 */
fun suggestedWorker(loads: List<WorkerLoad>): WorkerLoad? =
    loads.minWithOrNull(compareBy<WorkerLoad>({ it.openVisits }, { it.overdue }, { it.highPriority }, { it.name }))

/** Totals for the summary card. */
data class TeamTotals(val open: Int, val overdue: Int, val awaitingReview: Int, val doneLast30Days: Int)

fun teamTotals(loads: List<WorkerLoad>) = TeamTotals(
    open = loads.sumOf { it.openVisits },
    overdue = loads.sumOf { it.overdue },
    awaitingReview = loads.sumOf { it.awaitingReview },
    doneLast30Days = loads.sumOf { it.completedLast30Days },
)

@Composable
fun TeamWorkloadScreen(viewModel: TeamWorkloadViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RefreshOnResume { viewModel.refresh() }
    val loads = state.items
    val suggested = suggestedWorker(loads)
    val maxOpen = loads.maxOfOrNull { it.openVisits }?.coerceAtLeast(1) ?: 1

    RefreshableList(
        loading = state.loading,
        refreshing = state.refreshing,
        isEmpty = loads.isEmpty(),
        onRefresh = { viewModel.refresh(pulled = true) },
        emptyTitle = "No support workers yet",
        emptyMessage = "Support workers appear here once they have an account.",
        emptyIcon = Icons.Outlined.Groups,
        header = {
            item(key = "header") { ScreenHeader(title = "Team workload", eyebrow = "Support workers") }
            if (loads.isNotEmpty()) {
                item(key = "summary") { TeamSummary(teamTotals(loads), loads.size) }
                item(key = "title") { SectionTitle("Workers", trailing = "Busiest first") }
            }
        }
    ) {
        items(loads, key = { it.workerId }) { load ->
            WorkerCard(load, maxOpen, suggested = load.workerId == suggested?.workerId)
        }
    }
}

@Composable
private fun TeamSummary(totals: TeamTotals, workers: Int) {
    val ink = CareLinkTheme.colors.ink
    Surface(color = ink.container, contentColor = Color.White, shape = MaterialTheme.shapes.medium) {
        Column(modifier = Modifier.fillMaxWidth().padding(18.dp)) {
            Text(
                "${totals.open} open ${if (totals.open == 1) "visit" else "visits"} across $workers " +
                    if (workers == 1) "worker" else "workers",
                style = MaterialTheme.typography.titleSmall
            )
            Spacer(Modifier.height(14.dp))
            Row {
                TotalNumber("${totals.overdue}", "Overdue", ink.content, Modifier.weight(1f))
                TotalNumber("${totals.awaitingReview}", "Awaiting review", ink.content, Modifier.weight(1f))
                TotalNumber("${totals.doneLast30Days}", "Done, last 30 days", ink.content, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun TotalNumber(value: String, label: String, labelColor: Color, modifier: Modifier) {
    Column(modifier = modifier.semantics(mergeDescendants = true) {}) {
        Text(value, style = MaterialTheme.typography.headlineSmall)
        Text(label, style = MaterialTheme.typography.bodySmall, color = labelColor)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkerCard(load: WorkerLoad, maxOpen: Int, suggested: Boolean) {
    val colors = CareLinkTheme.colors
    CareCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(44.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    initials(load.name),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(load.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${load.openVisits} open ${if (load.openVisits == 1) "visit" else "visits"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (suggested) Pill("Next in line", colors.success)
        }
        Spacer(Modifier.height(12.dp))
        LoadBar(load.openVisits, maxOpen, alert = load.overdue > 0)
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (load.overdue > 0) Pill("${load.overdue} overdue", colors.danger)
            if (load.highPriority > 0) Pill("${load.highPriority} high priority", colors.highPriority)
            if (load.awaitingReview > 0) Pill("${load.awaitingReview} awaiting review", colors.warning)
            Pill("${load.completedLast30Days} done in 30 days", colors.neutral)
        }
    }
}

/** Open visits as a share of the busiest worker's; red when any are overdue. */
@Composable
private fun LoadBar(open: Int, maxOpen: Int, alert: Boolean) {
    val fraction = open.toFloat() / maxOpen
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .background(CareLinkTheme.colors.progressTrack, RoundedCornerShape(4.dp))
            .semantics { contentDescription = "$open of the busiest worker's $maxOpen open visits" }
    ) {
        if (open > 0) {
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .height(8.dp)
                    .background(
                        if (alert) CareLinkTheme.colors.overdue else MaterialTheme.colorScheme.primary,
                        RoundedCornerShape(4.dp)
                    )
            )
        }
    }
}

private fun initials(name: String): String =
    name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifBlank { "?" }
