package com.example.carelink.data.models

/** Something staff did on one of the resident's requests. [actor] is a role, never a name. */
data class ResidentUpdate(
    val id: Long,
    val requestId: Long,
    val requestTitle: String,
    val action: String,
    val timestampMillis: Long,
    val actor: String,
    /** Not yet seen when the list was loaded. */
    val isNew: Boolean,
)
