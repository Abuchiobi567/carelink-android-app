package com.example.carelink.ui

import com.example.carelink.data.models.RequestStatus
import com.example.carelink.data.models.ActivityEntry
import com.example.carelink.ui.common.greeting
import com.example.carelink.ui.components.activityLabel
import com.example.carelink.ui.components.visibleActivity
import com.example.carelink.ui.components.PROGRESS_STEPS
import com.example.carelink.ui.components.progressFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PresentationTest {
    @Test
    fun `progress moves forward through the workflow and ends full`() {
        val path = listOf(
            RequestStatus.DRAFT, RequestStatus.SUBMITTED, RequestStatus.UNDER_REVIEW,
            RequestStatus.ASSIGNED, RequestStatus.VERIFIED,
        ).map { progressFor(it).stepsDone }
        assertEquals(path.sorted(), path)
        assertEquals(PROGRESS_STEPS, progressFor(RequestStatus.VERIFIED).stepsDone)
        assertEquals(PROGRESS_STEPS, progressFor(RequestStatus.CLOSED).stepsDone)
    }

    @Test
    fun `only an escalated case is shown as an alert`() {
        assertTrue(progressFor(RequestStatus.ESCALATED).alert)
        assertTrue(RequestStatus.TIMELINE_ORDER.none { progressFor(it).alert })
    }

    @Test
    fun `greeting uses the first name and the time of day`() {
        assertEquals("Good morning, Margaret", greeting("Margaret Thompson", 9))
        assertEquals("Good afternoon", greeting("", 14))
        assertEquals("Good evening, Sam", greeting("Sam", 21))
    }

    @Test
    fun `activity reads in plain words and skips draft saves`() {
        assertEquals("Support worker assigned", activityLabel("ASSIGN"))
        assertEquals("Something new", activityLabel("SOMETHING_NEW"))
        val entries = listOf("DRAFT_CREATED", "DRAFT_UPDATED", "DRAFT_UPDATED", "SUBMIT").map { ActivityEntry(it, 0, "You", "") }
        assertEquals(listOf("DRAFT_CREATED", "SUBMIT"), visibleActivity(entries).map { it.action })
    }
}
