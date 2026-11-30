package com.example.carelink.data.models

// one row in the audit_log table (written by the server, never by the app)
data class AuditEntry(
    val id: Long = 0,
    // null if the acting account has since been removed
    val actorUserId: String?,
    val action: String,
    // null when the action isn't tied to a specific request (e.g. REGISTER)
    val targetRequestId: Long? = null,
    val timestampMillis: Long,
    val details: String = ""
)
