package com.example.carelink.data.auth

import kotlinx.coroutines.flow.Flow

/** The person using the app, with the role the server says they have. */
data class SignedInUser(
    /** Supabase Auth user id (also the profiles row id). */
    val id: String,
    val name: String,
    val email: String,
    val role: String,
)

sealed interface AuthResult {
    data class Success(val user: SignedInUser) : AuthResult
    data class Failure(val message: String) : AuthResult
}

/** Sign-in for the app, backed by Supabase Auth ([SupabaseAuthRepository]). */
interface AuthRepository {
    suspend fun signIn(email: String, password: String): AuthResult

    /** Self-registration creates a resident; staff roles are granted on the server. */
    suspend fun register(name: String, email: String, password: String): AuthResult

    /**
     * Called on app start. Returns the signed-in user with their role as it is
     * now (not as it was cached on the phone), or null to show the login screen.
     */
    suspend fun restoreSession(): SignedInUser?

    suspend fun signOut()

    /**
     * Emits when the server ends the session without the user signing out in
     * the app, e.g. the refresh token expired or was revoked (G13).
     */
    val sessionEnded: Flow<Unit>

    /** Re-reads the signed-in account's profile, so role changes reach the app (G13). */
    suspend fun checkAccount(): AccountCheck
}
