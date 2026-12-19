package com.example.carelink.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.carelink.data.models.RequestStatus
import com.example.carelink.ui.theme.CareLinkTheme

/** Where a request is, for the resident: how many of the 4 steps are done, and in words. */
data class Progress(val stepsDone: Int, val headline: String, val detail: String, val alert: Boolean = false)

const val PROGRESS_STEPS = 4

/** Sent → reviewed → worker assigned → done. */
fun progressFor(status: String): Progress = when (status) {
    RequestStatus.DRAFT -> Progress(0, "Draft", "not sent yet")
    RequestStatus.SUBMITTED -> Progress(1, "Sent", "waiting for review")
    RequestStatus.UNDER_REVIEW -> Progress(2, "Being reviewed", "by a coordinator")
    RequestStatus.ASSIGNED -> Progress(3, "Worker assigned", "visit due")
    RequestStatus.VISIT_COMPLETED -> Progress(3, "Visit done", "being checked")
    RequestStatus.ESCALATED -> Progress(3, "Escalated", "getting extra support", alert = true)
    RequestStatus.VERIFIED -> Progress(4, "All done", "the visit was checked")
    RequestStatus.CLOSED -> Progress(4, "Closed", "passed to another service")
    else -> Progress(0, RequestStatus.displayName(status), "")
}

/** A 4-segment bar; red-filled for an escalated case. Read out as "Step 2 of 4". */
@Composable
fun ProgressSegments(progress: Progress, modifier: Modifier = Modifier) {
    val fill = if (progress.alert) CareLinkTheme.colors.overdue else MaterialTheme.colorScheme.primary
    val track = CareLinkTheme.colors.progressTrack
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Step ${progress.stepsDone} of $PROGRESS_STEPS" },
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        repeat(PROGRESS_STEPS) { i ->
            Box(
                Modifier
                    .weight(1f)
                    .height(6.dp)
                    .background(if (i < progress.stepsDone) fill else track, RoundedCornerShape(3.dp))
            )
        }
    }
}
