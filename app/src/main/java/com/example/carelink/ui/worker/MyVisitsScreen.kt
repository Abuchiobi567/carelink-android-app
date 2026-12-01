package com.example.carelink.ui.worker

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

/** The signed-in worker's open visits, HIGH priority first, then earliest deadline. */
class MyVisitsViewModel(data: CareLinkData) : ListViewModel<WelfareRequest>(data::findMyVisits)

@Composable
fun MyVisitsScreen(
    viewModel: MyVisitsViewModel,
    onOpenVisit: (Long) -> Unit,
    onOpenSettings: () -> Unit,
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
            title = "My Visits",
            subtitle = "Visits assigned to you, sorted by priority then deadline",
            onSettings = onOpenSettings,
            onLogout = onLogout
        )

        Spacer(modifier = Modifier.height(12.dp))

        RefreshableList(
            loading = state.loading,
            refreshing = state.refreshing,
            isEmpty = state.items.isEmpty(),
            onRefresh = { viewModel.refresh(pulled = true) },
            emptyTitle = "No visits assigned",
            emptyMessage = "Pull down to check for new visits"
        ) {
            items(state.items, key = { it.id }) { req ->
                RequestRow(request = req, onClick = { onOpenVisit(req.id) })
            }
        }
    }
}
