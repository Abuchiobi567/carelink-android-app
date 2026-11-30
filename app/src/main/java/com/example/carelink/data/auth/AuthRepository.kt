package com.example.carelink.data.auth

/** The person using the app, with the role the server (or local DB) says they have. */
data class SignedInUser(
    /** Row id in the on-device database the screens still read from. */
    val localUserId: Long,
    val name: String,
    val email: String,
    val role: String,
)

sealed interface AuthResult {
    data class Success(val user: SignedInUser) : AuthResult
    data class Failure(val message: String) : AuthResult
}

/**
 * Sign-in for the app. [SupabaseAuthRepository] is used whenever Supabase is
 * configured in local.properties; [LocalAuthRepository] keeps the old
 * on-device login working for builds without it.
 */
interface AuthRepository {
    suspend fun signIn(email: String, password: String): AuthResult

    /** Self-registration creates a resident; staff roles are granted on the server. */
    suspend fun register(name: String, email: String, password: String): AuthResult

    /**
     * Called on app start. Returns the signed-in user with their role as it is
     * now (not as it was cached on the phone), or null to show the login screen.
     */
    suspend fun restoreSession(savedLocalUserId: Long?): SignedInUser?

    suspend fun signOut()
}
