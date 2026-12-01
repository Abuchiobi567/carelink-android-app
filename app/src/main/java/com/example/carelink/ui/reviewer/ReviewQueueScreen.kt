package com.example.carelink.ui.reviewer

import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.carelink.data.CareLinkData
import com.example.carelink.data.models.WelfareRequest
import com.example.carelink.ui.common.ListViewModel
import com.example.carelink.ui.common.RefreshOnResume
import com.example.carelink.ui.common.RefreshableList
import com.example.carelink.ui.components.RequestRow
import com.example.carelink.ui.components.ScreenHeader
import com.example.carelink.ui.components.SectionTitle

/** Completed visits waiting for a decision, oldest first. */
class ReviewQueueViewModel(data: CareLinkData) : ListViewModel<WelfareRequest>(data::findReviewQueue)

@Composable
fun ReviewQueueScreen(
    viewModel: ReviewQueueViewModel,
    onOpenReview: (Long) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RefreshOnResume { viewModel.refresh() }

    RefreshableList(
        loading = state.loading,
        refreshing = state.refreshing,
        isEmpty = state.items.isEmpty(),
        onRefresh = { viewModel.refresh(pulled = true) },
        emptyTitle = "Nothing to review",
        emptyMessage = "Every completed visit has been reviewed.",
        emptyIcon = Icons.Outlined.TaskAlt,
        header = {
            item(key = "header") { ScreenHeader(title = "Reviews", eyebrow = "Safeguarding reviewer") }
            if (state.items.isNotEmpty()) item(key = "title") {
                SectionTitle("Completed visits", trailing = "Oldest first")
            }
        }
    ) {
        items(state.items, key = { it.id }) { req ->
            RequestRow(request = req, onClick = { onOpenReview(req.id) }, showPriority = true)
        }
    }
}
