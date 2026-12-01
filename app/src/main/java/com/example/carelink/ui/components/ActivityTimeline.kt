package com.example.carelink.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.carelink.data.models.ActivityEntry
import com.example.carelink.ui.theme.CareLinkTheme
import com.example.carelink.util.DateTimeFormat

/** Plain words for an audit action, e.g. ASSIGN -> "Support worker assigned". */
fun activityLabel(action: String): String = when (action) {
    "DRAFT_CREATED" -> "Draft started"
    "DRAFT_DELETED" -> "Draft deleted"
    "SUBMIT" -> "Request sent"
    "START_REVIEW" -> "Review started"
    "ASSIGN" -> "Support worker assigned"
    "COMPLETE_VISIT" -> "Visit completed"
    "VERIFY" -> "Checked and verified"
    "ESCALATE" -> "Escalated for extra support"
    "REASSIGN" -> "Sent back for another visit"
    "CLOSE" -> "Case closed"
    else -> action.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
}

/** Steps worth showing: every save of a draft would only add noise. */
fun visibleActivity(entries: List<ActivityEntry>): List<ActivityEntry> =
    entries.filter { it.action != "DRAFT_UPDATED" }

/**
 * A vertical history: a dot per step joined by a line, newest at the bottom
 * and highlighted. Each step reads as one item for screen readers.
 */
@Composable
fun ActivityTimeline(entries: List<ActivityEntry>, modifier: Modifier = Modifier) {
    Column(modifier) {
        entries.forEachIndexed { index, entry ->
            val last = index == entries.lastIndex
            val alert = entry.action == "ESCALATE"
            val dot = if (alert) CareLinkTheme.colors.overdue else MaterialTheme.colorScheme.primary
            Row(modifier = Modifier.height(IntrinsicSize.Min).semantics(mergeDescendants = true) {}) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(20.dp)) {
                    Spacer(Modifier.height(4.dp))
                    Box(
                        Modifier
                            .size(12.dp)
                            .then(
                                if (last) Modifier.background(dot, CircleShape)
                                else Modifier.border(2.dp, dot, CircleShape)
                            )
                    )
                    if (!last) {
                        Box(
                            Modifier
                                .padding(vertical = 4.dp)
                                .width(2.dp)
                                .fillMaxHeight()
                                .background(CareLinkTheme.colors.progressTrack)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.padding(bottom = if (last) 0.dp else 18.dp)) {
                    Text(activityLabel(entry.action), style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${entry.actor} · ${DateTimeFormat.dateTime(entry.timestampMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (entry.details.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(entry.details, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
