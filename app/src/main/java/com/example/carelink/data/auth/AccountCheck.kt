package com.example.carelink.data.auth

/** What the server says about the signed-in account right now (gap G13). */
sealed interface AccountCheck {
    data class Active(val role: String) : AccountCheck
    /** Profile deleted or given a role the app doesn't know. */
    data object Removed : AccountCheck
    /** Offline or not signed in: nothing to act on. */
    data object Unknown : AccountCheck
}

/**
 * Why the app should sign the user out, or null to carry on. The server
 * already enforces the new role (RLS reads it on every request); this just
 * stops the app showing screens for a role the user no longer has.
 */
fun signOutReason(cachedRole: String, check: AccountCheck): String? = when (check) {
    is AccountCheck.Active ->
        if (check.role != cachedRole) "Your role has changed. Please sign in again." else null
    AccountCheck.Removed -> "Your account is no longer active. Contact your coordinator."
    AccountCheck.Unknown -> null
}

const val SESSION_EXPIRED_MESSAGE = "Your session has ended. Please sign in again."
