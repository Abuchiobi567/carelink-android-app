package com.example.carelink.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.carelink.ui.theme.CareLinkTheme
import com.example.carelink.util.DeadlineFormatter

// clock icon + "Due in 2 days"; overdue turns red and bold so it stands out
// in lists without relying on colour alone (the words say "Overdue")
@Composable
fun DeadlineChip(deadlineMillis: Long?, modifier: Modifier = Modifier) {
    val overdue = DeadlineFormatter.isOverdue(deadlineMillis)
    val color = if (overdue) CareLinkTheme.colors.overdue else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(Icons.Outlined.Schedule, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
        Text(
            text = DeadlineFormatter.format(deadlineMillis),
            color = color,
            fontWeight = if (overdue) FontWeight.SemiBold else FontWeight.Normal,
            style = MaterialTheme.typography.bodySmall
        )
    }
}
