package com.example.carelink.ui.resident

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.carelink.data.models.WelfareRequest
import com.example.carelink.domain.RequestWorkflow
import com.example.carelink.ui.components.CareCard
import com.example.carelink.ui.components.Pill
import com.example.carelink.ui.components.ProgressSegments
import com.example.carelink.ui.components.progressFor
import com.example.carelink.ui.theme.CareLinkTheme
import com.example.carelink.util.DeadlineFormatter

/**
 * A resident's request: title, a deadline pill, a 4-step progress bar and,
 * in words, where it is ("Worker assigned · visit due").
 */
@Composable
fun ResidentRequestCard(request: WelfareRequest, onClick: () -> Unit) {
    val progress = progressFor(request.status)
    val deadline = request.deadlineMillis?.takeIf { request.status !in RequestWorkflow.TERMINAL }
    CareCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                request.title.ifBlank { "(Untitled draft)" },
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            if (deadline != null) {
                Spacer(Modifier.width(8.dp))
                if (DeadlineFormatter.isOverdue(deadline)) Pill("Overdue", CareLinkTheme.colors.danger)
                else Pill(DeadlineFormatter.format(deadline).removePrefix("Due in ") + " left", CareLinkTheme.colors.info)
            }
        }
        Spacer(Modifier.height(12.dp))
        ProgressSegments(progress)
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)) {
                        append(progress.headline)
                    }
                    if (progress.detail.isNotBlank()) append(" · ${progress.detail}")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (request.address.isNotBlank()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    request.address.substringBefore(','),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
