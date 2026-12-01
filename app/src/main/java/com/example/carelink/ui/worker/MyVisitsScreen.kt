package com.example.carelink.ui.worker

import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.carelink.data.CareLinkData
import com.example.carelink.data.models.WelfareRequest
import com.example.carelink.ui.common.ListViewModel
import com.example.carelink.ui.common.RefreshOnResume
import com.example.carelink.ui.common.RefreshableList
import com.example.carelink.ui.common.greeting
import com.example.carelink.ui.components.RequestRow
import com.example.carelink.ui.components.ScreenHeader
import com.example.carelink.ui.components.SectionTitle

/** The signed-in worker's open visits, HIGH priority first, then earliest deadline. */
class MyVisitsViewModel(data: CareLinkData) : ListViewModel<WelfareRequest>(data::findMyVisits)

@Composable
fun MyVisitsScreen(
    viewModel: MyVisitsViewModel,
    onOpenVisit: (Long) -> Unit,
    userName: String,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RefreshOnResume { viewModel.refresh() }

    RefreshableList(
        loading = state.loading,
        refreshing = state.refreshing,
        isEmpty = state.items.isEmpty(),
        onRefresh = { viewModel.refresh(pulled = true) },
        emptyTitle = "No visits assigned",
        emptyMessage = "New visits from your coordinator will appear here. Pull down to check.",
        emptyIcon = Icons.Outlined.EventAvailable,
        header = {
            item(key = "header") { ScreenHeader(title = "My visits", eyebrow = greeting(userName)) }
            if (state.items.isNotEmpty()) item(key = "title") {
                SectionTitle("To visit", trailing = "Most urgent first")
            }
        }
    ) {
        items(state.items, key = { it.id }) { req ->
            RequestRow(request = req, onClick = { onOpenVisit(req.id) }, showPriority = true)
        }
    }
}
