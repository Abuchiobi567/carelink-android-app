package com.example.carelink.data.models

// one welfare check-in request - shows up on the resident detail screen,
// the coordinator inbox, and the worker's visit list
data class WelfareRequest(
    val id: Long = 0,
    /** Supabase user id of the resident who raised it. */
    val residentId: String,
    val title: String,
    val description: String,
    val category: String,
    val address: String,
    val notes: String,
    val status: String,
    val priority: String,
    // epoch millis. null while it's still a draft / unassigned.
    val deadlineMillis: Long? = null,
    val assignedWorkerId: String? = null,
    /** What the resident is told about the outcome; staff notes stay internal. */
    val residentSummary: String = "",
    // staff-only (request_internal); always empty for residents
    val internalNotes: String = "",
    // free-text tag the coordinator can use to bundle related requests.
    // empty string means no group.
    val groupTag: String = "",
    val createdAt: Long,
    val updatedAt: Long
)
