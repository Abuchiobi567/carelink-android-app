package com.example.carelink.ui.resident

import com.example.carelink.ui.theme.CareLinkTheme
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.Alignment
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.carelink.data.CareLinkData
import com.example.carelink.data.models.RequestStatus
import com.example.carelink.data.models.WelfareRequest
import com.example.carelink.domain.RequestWorkflow
import com.example.carelink.ui.common.ListViewModel
import com.example.carelink.ui.common.RefreshOnResume
import com.example.carelink.ui.common.RefreshableList
import com.example.carelink.ui.common.greeting
import com.example.carelink.ui.components.SectionTitle
import com.example.carelink.util.DeadlineFormatter

class ResidentHomeViewModel(data: CareLinkData) :
    ListViewModel<WelfareRequest>(data::findMine)

@Composable
fun ResidentHomeScreen(
    viewModel: ResidentHomeViewModel,
    onNewRequest: () -> Unit,
    onOpenDraft: (Long) -> Unit,
    onOpenRequestDetail: (Long) -> Unit,
    userName: String,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RefreshOnResume { viewModel.refresh() }

    val drafts = state.items.filter { it.status == RequestStatus.DRAFT }
    val open = state.items.filter { it.status != RequestStatus.DRAFT && it.status !in RequestWorkflow.TERMINAL }
    val finished = state.items.filter { it.status in RequestWorkflow.TERMINAL }
    val late = open.count { DeadlineFormatter.isOverdue(it.deadlineMillis) }
    val openRequest: (WelfareRequest) -> Unit = { req ->
        // drafts open the editor, everything else opens the read-only detail
        if (req.status == RequestStatus.DRAFT) onOpenDraft(req.id) else onOpenRequestDetail(req.id)
    }

    RefreshableList(
        loading = state.loading,
        refreshing = state.refreshing,
        isEmpty = state.items.isEmpty(),
        onRefresh = { viewModel.refresh(pulled = true) },
        emptyTitle = "No requests yet",
        emptyMessage = "When you're worried about someone, ask for a welfare check and track it here.",
        emptyIcon = Icons.Outlined.Description,
        header = {
            item(key = "header") {
                Row(
                    modifier = Modifier.padding(top = 12.dp, bottom = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(48.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            initials(userName),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            greeting(userName),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "How can we help today?",
                            style = MaterialTheme.typography.headlineSmall,
                            modifier = Modifier.semantics { heading() }
                        )
                    }
                }
            }
            item(key = "new") { NewRequestCard(onNewRequest) }
            if (late > 0) item(key = "late") {
                Text(
                    "$late of your requests ${if (late == 1) "is" else "are"} past the deadline. We're following up.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = CareLinkTheme.colors.overdue,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    ) {
        section("Your requests", open, openRequest)
        section("Drafts", drafts, openRequest)
        section("Finished", finished, openRequest)
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.section(
    title: String,
    requests: List<WelfareRequest>,
    onOpen: (WelfareRequest) -> Unit,
) {
    if (requests.isEmpty()) return
    item(key = "title-$title") { SectionTitle(title) }
    items(requests, key = { it.id }) { req -> ResidentRequestCard(request = req, onClick = { onOpen(req) }) }
}

/** The big indigo "ask for a welfare check" button at the top of the home screen. */
@Composable
private fun NewRequestCard(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.18f), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column {
                Text("Ask for a welfare check", style = MaterialTheme.typography.titleMedium)
                Text("Takes about 2 minutes", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private fun initials(name: String): String =
    name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifBlank { "?" }
