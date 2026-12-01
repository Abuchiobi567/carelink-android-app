package com.example.carelink.data.models

/**
 * One step in a request's history, as the signed-in person may see it:
 * staff get names and details; the resident gets "You" or a role, and no details.
 */
data class ActivityEntry(
    val action: String,
    val timestampMillis: Long,
    val actor: String,
    val details: String,
)
