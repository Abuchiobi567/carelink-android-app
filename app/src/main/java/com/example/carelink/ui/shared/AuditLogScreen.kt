package com.example.carelink.ui.shared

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

@Composable
fun AuditLogScreen(
    viewModel: AuditLogViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val filtered = state.filtered

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        TextButton(onClick = onBack) { Text("< Back") }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Audit Log",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = "Every action recorded by the system, newest first",
            style = MaterialTheme.typography.bodyMedium
        )

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ActionFilterMenu(
                current = state.actionFilter,
                options = listOf<String?>(null) + state.knownActions,
                onSelect = viewModel::setActionFilter,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = state.actorSearch,
                onValueChange = viewModel::setActorSearch,
                label = { Text("Search user") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (state.loading) {
            Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (filtered.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(text = "No matching audit entries")
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(filtered, key = { it.id }) { entry ->
                    AuditRow(
                        entry = entry,
                        actorName = state.nameOf(entry)
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionFilterMenu(
    current: String?,
    options: List<String?>,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(text = "Action: ${current ?: "All"}")
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option ?: "All") },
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
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = entry.action,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "$actorName  ·  ${DateTimeFormat.dateTime(entry.timestampMillis)}",
                style = MaterialTheme.typography.labelMedium
            )
            if (entry.targetRequestId != null) {
                Text(
                    text = "Request #${entry.targetRequestId}",
                    style = MaterialTheme.typography.labelMedium
                )
            }
            if (entry.details.isNotBlank()) {
                Text(
                    text = entry.details,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}