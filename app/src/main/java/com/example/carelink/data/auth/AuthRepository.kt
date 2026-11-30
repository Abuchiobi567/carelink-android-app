package com.example.carelink.data.auth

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
}
