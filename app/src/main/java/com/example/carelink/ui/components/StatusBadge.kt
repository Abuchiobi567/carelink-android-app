package com.example.carelink.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.example.carelink.data.models.Priority
import com.example.carelink.data.models.RequestStatus
import com.example.carelink.ui.theme.CareLinkTheme
import com.example.carelink.ui.theme.Tone

/** A small rounded label, e.g. a status or a priority. */
@Composable
fun Pill(text: String, tone: Tone, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier
            .clip(CircleShape)
            .background(tone.container)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        color = tone.content,
        style = MaterialTheme.typography.labelMedium
    )
}

/** Colour family for a request status: grey new, blue in hand, amber review, green done, red escalated. */
@Composable
@ReadOnlyComposable
fun statusTone(status: String): Tone {
    val c = CareLinkTheme.colors
    return when (status) {
        RequestStatus.ASSIGNED -> c.info
        RequestStatus.UNDER_REVIEW -> c.warning
        RequestStatus.VISIT_COMPLETED, RequestStatus.VERIFIED -> c.success
        RequestStatus.ESCALATED -> c.danger
        else -> c.neutral // draft, submitted, closed
    }
}

// pill showing the current status, colour coded so the row reads at a glance
@Composable
fun StatusBadge(status: String, modifier: Modifier = Modifier) =
    Pill(RequestStatus.displayName(status), statusTone(status), modifier)

@Composable
fun PriorityBadge(priority: String, modifier: Modifier = Modifier) {
    val tone = if (priority == Priority.HIGH) CareLinkTheme.colors.highPriority else CareLinkTheme.colors.neutral
    Pill(priority.lowercase().replaceFirstChar { it.uppercase() }, tone, modifier)
}
