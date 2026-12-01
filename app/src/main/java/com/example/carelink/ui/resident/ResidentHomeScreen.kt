package com.example.carelink.ui.resident

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.carelink.data.CareLinkData
import com.example.carelink.data.models.RequestStatus
import com.example.carelink.data.models.WelfareRequest
import com.example.carelink.ui.common.ListViewModel
import com.example.carelink.ui.common.RefreshOnResume
import com.example.carelink.ui.common.RefreshableList
import com.example.carelink.ui.components.RequestRow
import com.example.carelink.ui.components.RoleTopBar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The signed-in resident's requests, drafts included. */
class ResidentHomeViewModel(private val data: CareLinkData) :
    ListViewModel<WelfareRequest>(data::findMine) {

    private val _creating = MutableStateFlow(false)
    /** A new draft is being created; the button is disabled meanwhile. */
    val creating: StateFlow<Boolean> = _creating.asStateFlow()

    fun newRequest(onCreated: (Long) -> Unit) {
        if (_creating.value) return
        _creating.value = true
        viewModelScope.launch {
            val id = data.createDraft()
            _creating.value = false
            if (id != null) onCreated(id)
        }
    }
}

@Composable
fun ResidentHomeScreen(
    viewModel: ResidentHomeViewModel,
    onOpenDraft: (Long) -> Unit,
    onOpenRequestDetail: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onLogout: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val creating by viewModel.creating.collectAsStateWithLifecycle()
    RefreshOnResume { viewModel.refresh() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        RoleTopBar(
            title = "My Welfare Requests",
            subtitle = "Submit and track requests for the people you care for",
            onSettings = onOpenSettings,
            onLogout = onLogout
        )

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = { viewModel.newRequest(onOpenDraft) },
            enabled = !creating,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("+ New Request")
        }

        Spacer(modifier = Modifier.height(16.dp))

        RefreshableList(
            loading = state.loading,
            refreshing = state.refreshing,
            isEmpty = state.items.isEmpty(),
            onRefresh = { viewModel.refresh(pulled = true) },
            emptyTitle = "No requests yet",
            emptyMessage = "Tap + New Request to get started"
        ) {
            items(state.items, key = { it.id }) { req ->
                RequestRow(
                    request = req,
                    onClick = {
                        // drafts open the editor, everything else opens the read-only detail
                        if (req.status == RequestStatus.DRAFT) onOpenDraft(req.id)
                        else onOpenRequestDetail(req.id)
                    }
                )
            }
        }
    }
}
