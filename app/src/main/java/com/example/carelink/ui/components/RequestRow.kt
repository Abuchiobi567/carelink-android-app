package com.example.carelink.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.carelink.data.models.WelfareRequest
import com.example.carelink.domain.RequestWorkflow

/**
 * The request card used by every list: status (and optionally priority) on
 * top, the title, "category · address", then the deadline. [action] puts a
 * button at the bottom right, e.g. the coordinator's Assign.
 */
@Composable
fun RequestRow(
    request: WelfareRequest,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showPriority: Boolean = false,
    action: (@Composable () -> Unit)? = null,
) {
    CareCard(modifier = modifier, onClick = onClick) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StatusBadge(status = request.status)
            if (showPriority && request.priority.isNotBlank()) PriorityBadge(request.priority)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = request.title.ifBlank { "(Untitled draft)" },
            style = MaterialTheme.typography.titleMedium
        )
        val meta = listOf(request.category, request.address).filter { it.isNotBlank() }.joinToString(" · ")
        if (meta.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(meta, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        // a deadline only matters while the case is still open
        val deadline = request.deadlineMillis?.takeIf { request.status !in RequestWorkflow.TERMINAL }
        if (deadline != null || action != null) {
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (deadline != null) DeadlineChip(deadlineMillis = deadline)
                Spacer(Modifier.weight(1f))
                action?.invoke()
            }
        }
    }
}
