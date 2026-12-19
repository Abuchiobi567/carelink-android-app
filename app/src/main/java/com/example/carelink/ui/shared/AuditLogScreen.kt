package com.example.carelink.ui.shared

import com.example.carelink.ui.components.ScreenHeader
import com.example.carelink.ui.components.CareCard
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.Icon
import androidx.compose.material3.FilterChip
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.carelink.data.CareLinkData
import com.example.carelink.data.models.AuditEntry
import com.example.carelink.util.DateTimeFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuditLogState(
    val entries: List<AuditEntry> = emptyList(),
    val actorNames: Map<String, String> = emptyMap(),
    val loading: Boolean = true,
    val actionFilter: String? = null,
    val actorSearch: String = "",
) {
    val knownActions: List<String> get() = entries.map { it.action }.toSet().sorted()

    fun nameOf(entry: AuditEntry): String =
        entry.actorUserId?.let { actorNames[it] } ?: "Removed account"

    val filtered: List<AuditEntry> get() = entries.filter { entry ->
        (actionFilter == null || entry.action == actionFilter) &&
            (actorSearch.isBlank() || nameOf(entry).contains(actorSearch, ignoreCase = true))
    }
}

/** The server's audit log with names resolved; filter and search survive rotation. */
class AuditLogViewModel(private val data: CareLinkData) : ViewModel() {

    private val _state = MutableStateFlow(AuditLogState())
    val state: StateFlow<AuditLogState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val entries = data.auditLog()
            val ids = entries.mapNotNull { it.actorUserId }.toSet()
            val users = data.findUsers(ids)
            val names = ids.associateWith { users[it]?.name ?: "Unknown user" }
            _state.update { it.copy(entries = entries, actorNames = names, loading = false) }
        }
    }

    fun setActionFilter(action: String?) = _state.update { it.copy(actionFilter = action) }
    fun setActorSearch(text: String) = _state.update { it.copy(actorSearch = text) }
}

/** "DRAFT_CREATED" -> "Draft created". */
internal fun humanAction(action: String): String =
    action.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }

@Composable
fun AuditLogScreen(viewModel: AuditLogViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val filtered = state.filtered

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "header") {
            ScreenHeader(title = "Audit log", eyebrow = "Every action, newest first")
        }
        item(key = "filters") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = state.actorSearch,
                    onValueChange = viewModel::setActorSearch,
                    placeholder = { Text("Search by person") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.weight(1f)
                )
                ActionFilterMenu(
                    current = state.actionFilter,
                    options = listOf<String?>(null) + state.knownActions,
                    onSelect = viewModel::setActionFilter
                )
            }
        }
        when {
            state.loading -> item(key = "loading") {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            filtered.isEmpty() -> item(key = "empty") {
                Text(
                    text = "No entries match.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                    textAlign = TextAlign.Center
                )
            }
            else -> items(filtered, key = { it.id }) { entry ->
                AuditRow(entry = entry, actorName = state.nameOf(entry))
            }
        }
    }
}

@Composable
private fun ActionFilterMenu(
    current: String?,
    options: List<String?>,
    onSelect: (String?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = current != null,
            onClick = { expanded = true },
            label = { Text(current?.let(::humanAction) ?: "All actions") },
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null) }
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option?.let(::humanAction) ?: "All actions") },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun AuditRow(entry: AuditEntry, actorName: String) {
    CareCard(contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = humanAction(entry.action),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f)
            )
            if (entry.targetRequestId != null) {
                Text(
                    text = "#${entry.targetRequestId}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = "$actorName · ${DateTimeFormat.dateTime(entry.timestampMillis)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (entry.details.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(text = entry.details, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
