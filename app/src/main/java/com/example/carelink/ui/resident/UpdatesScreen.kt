package com.example.carelink.ui.resident

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.carelink.data.CareLinkData
import com.example.carelink.data.models.ResidentUpdate
import com.example.carelink.ui.common.ListViewModel
import com.example.carelink.ui.common.RefreshOnResume
import com.example.carelink.ui.common.RefreshableList
import com.example.carelink.ui.components.CareCard
import com.example.carelink.ui.components.ScreenHeader
import com.example.carelink.ui.components.SectionTitle
import com.example.carelink.ui.components.activityLabel
import com.example.carelink.ui.theme.CareLinkTheme
import com.example.carelink.util.DateTimeFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Shared by the Updates screen and the badge on its tab. */
class UpdatesViewModel(private val data: CareLinkData) : ListViewModel<ResidentUpdate>(data::myUpdates) {

    private val seen = MutableStateFlow(emptySet<Long>())

    /** For the badge. Items keep their "new" look on screen after this drops to 0. */
    val unseen: StateFlow<Int> = combine(state, seen) { list, seen ->
        list.items.count { it.isNew && it.id !in seen }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    /**
     * Loads the list, then marks what it shows as seen. This ViewModel outlives
     * the screen, so [onScreen] is asked once the list has arrived: someone who
     * left while it was loading hasn't seen anything.
     */
    suspend fun open(pulled: Boolean = false, onScreen: () -> Boolean) {
        refresh(pulled).join()
        if (!onScreen()) return
        val shown = state.value.items.filter { it.isNew && it.id !in seen.value }.map { it.id }
        if (shown.isEmpty()) return
        // they have been seen now, so save that even if the screen closes
        viewModelScope.launch {
            if (data.markUpdatesSeen(shown)) seen.update { it + shown }
        }
    }
}

@Composable
fun UpdatesScreen(viewModel: UpdatesViewModel, onOpenRequest: (Long) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    val open = { pulled: Boolean ->
        scope.launch { viewModel.open(pulled) { lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) } }
        Unit
    }
    RefreshOnResume { open(false) }

    val (new, earlier) = state.items.partition { it.isNew }
    RefreshableList(
        loading = state.loading,
        refreshing = state.refreshing,
        isEmpty = state.items.isEmpty(),
        onRefresh = { open(true) },
        emptyTitle = "No updates yet",
        emptyMessage = "When something happens on one of your requests, you'll see it here.",
        emptyIcon = Icons.Outlined.Notifications,
        header = { item(key = "header") { ScreenHeader("Updates") } }
    ) {
        section("New", new, onOpenRequest)
        section("Earlier", earlier, onOpenRequest)
    }
}

private fun LazyListScope.section(title: String, updates: List<ResidentUpdate>, onOpen: (Long) -> Unit) {
    if (updates.isEmpty()) return
    item(key = "title-$title") { SectionTitle(title) }
    items(updates, key = { it.id }) { UpdateCard(it, onClick = { onOpen(it.requestId) }) }
}

@Composable
private fun UpdateCard(update: ResidentUpdate, onClick: () -> Unit) {
    val dot = when {
        update.action == "ESCALATE" -> CareLinkTheme.colors.overdue
        update.isNew -> MaterialTheme.colorScheme.primary
        else -> CareLinkTheme.colors.progressTrack
    }
    CareCard(onClick = onClick, modifier = Modifier.semantics { if (update.isNew) stateDescription = "New" }) {
        Row {
            Box(Modifier.padding(top = 5.dp).size(10.dp).background(dot, CircleShape))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(activityLabel(update.action), style = MaterialTheme.typography.titleMedium)
                Text(
                    update.requestTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "${update.actor} · ${DateTimeFormat.dateTime(update.timestampMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
