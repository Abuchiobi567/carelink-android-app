package com.example.carelink.ui.reviewer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.carelink.data.CareLinkData
import com.example.carelink.data.models.WelfareRequest
import com.example.carelink.ui.common.ListViewModel
import com.example.carelink.ui.common.RefreshOnResume
import com.example.carelink.ui.common.RefreshableList
import com.example.carelink.ui.components.RequestRow
import com.example.carelink.ui.components.RoleTopBar

/** Completed visits waiting for a decision, oldest first. */
class ReviewQueueViewModel(data: CareLinkData) : ListViewModel<WelfareRequest>(data::findReviewQueue)

@Composable
fun ReviewQueueScreen(
    viewModel: ReviewQueueViewModel,
    onOpenReview: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAuditLog: () -> Unit,
    onLogout: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RefreshOnResume { viewModel.refresh() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        RoleTopBar(
            title = "Review Queue",
            subtitle = "Completed visits awaiting safeguarding review",
            onSettings = onOpenSettings,
            onLogout = onLogout,
            onAuditLog = onOpenAuditLog
        )

        Spacer(modifier = Modifier.height(12.dp))

        RefreshableList(
            loading = state.loading,
            refreshing = state.refreshing,
            isEmpty = state.items.isEmpty(),
            onRefresh = { viewModel.refresh(pulled = true) },
            emptyTitle = "Nothing to review",
            emptyMessage = "All completed visits have been reviewed"
        ) {
            items(state.items, key = { it.id }) { req ->
                RequestRow(request = req, onClick = { onOpenReview(req.id) })
            }
        }
    }
}
