package com.example.carelink.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.carelink.data.models.User

/** "Jane Foster · 2 open visits", or just the name when the count is unknown. */
fun workerLabel(worker: User, openVisits: Map<String, Int>): String {
    val open = openVisits[worker.id] ?: return worker.name
    return "${worker.name} · $open open ${if (open == 1) "visit" else "visits"}"
}

/** Least busy first when the counts are known, so the fairest choice is on top. */
fun workersByLoad(workers: List<User>, openVisits: Map<String, Int>): List<User> =
    if (openVisits.isEmpty()) workers
    else workers.sortedWith(compareBy<User>({ openVisits[it.id] ?: Int.MAX_VALUE }, { it.name }))

// dropdown that lets a coordinator pick a Support Worker.
// reused on the assign screen and in the bulk-assign panel.
@Composable
fun WorkerDropdown(
    workers: List<User>,
    selected: User?,
    onSelected: (User) -> Unit,
    enabled: Boolean = true,
    openVisits: Map<String, Int> = emptyMap(),
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { if (enabled) expanded = true },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(text = selected?.let { workerLabel(it, openVisits) } ?: "Choose a Support Worker")
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            if (workers.isEmpty()) {
                DropdownMenuItem(
                    text = { Text("No workers available") },
                    onClick = { expanded = false }
                )
            }
            workersByLoad(workers, openVisits).forEach { worker ->
                DropdownMenuItem(
                    text = { Text(workerLabel(worker, openVisits), style = MaterialTheme.typography.bodyLarge) },
                    onClick = {
                        onSelected(worker)
                        expanded = false
                    }
                )
            }
        }
    }
}
