package com.example.carelink.data.auth

import com.example.carelink.data.models.Roles
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.exception.AuthErrorCode
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.auth.exception.AuthWeakPasswordException
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
private data class ProfileRow(
    val id: String,
    @SerialName("full_name") val fullName: String,
    val role: String,
)

/**
 * Sign-in through Supabase Auth. The role always comes from the server's
 * profiles table, which users cannot change (gap G3).
 */
class SupabaseAuthRepository(
    private val client: SupabaseClient,
    private val bridge: LocalAccountBridge,
) : AuthRepository {

    override suspend fun signIn(email: String, password: String): AuthResult = attempt {
        client.auth.signInWith(Email) {
            this.email = email.trim().lowercase()
            this.password = password
        }
        currentUser()
    }

    override suspend fun register(name: String, email: String, password: String): AuthResult = attempt {
        client.auth.signUpWith(Email) {
            this.email = email.trim().lowercase()
            this.password = password
            data = buildJsonObject { put("full_name", name.trim()) }
        }
        if (client.auth.currentSessionOrNull() == null) {
            // the project requires email confirmation before first sign-in
            AuthResult.Failure("Check your email to confirm your account, then sign in")
        } else {
            currentUser()
        }
    }

    override suspend fun restoreSession(savedLocalUserId: Long?): SignedInUser? {
        client.auth.awaitInitialization()
        if (client.auth.currentSessionOrNull() == null) return null
        return when (val result = attempt { currentUser() }) {
            is AuthResult.Success -> result.user
            // no profile, or an unknown role: don't let them in on a stale session
            is AuthResult.Failure -> null
        }
    }

    override suspend fun signOut() {
        try {
            client.auth.signOut()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // offline: the local session is cleared anyway
        }
    }

    /** Reads the signed-in user's profile from the server and links the local account. */
    private suspend fun currentUser(): AuthResult {
        val authUser = client.auth.currentUserOrNull()
            ?: return AuthResult.Failure("Sign-in did not complete")
        val profile = client.from("profiles")
            .select { filter { eq("id", authUser.id) } }
            .decodeSingleOrNull<ProfileRow>()
        if (profile == null || profile.role !in Roles.ALL) {
            signOut()
            return AuthResult.Failure("Your account isn't set up yet. Contact your coordinator.")
        }
        val email = authUser.email.orEmpty()
        val localId = bridge.localIdFor(email, profile.fullName, profile.role)
        return AuthResult.Success(SignedInUser(localId, profile.fullName, email, profile.role))
    }

    private suspend fun attempt(block: suspend () -> AuthResult): AuthResult =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AuthResult.Failure(messageFor(e))
        }
}

/** Plain-language messages for sign-in errors. */
internal fun messageFor(e: Throwable): String = when (e) {
    is AuthWeakPasswordException -> "Choose a stronger password"
    is AuthRestException -> when (e.errorCode) {
        AuthErrorCode.InvalidCredentials -> "Invalid email or password"
        AuthErrorCode.EmailExists, AuthErrorCode.UserAlreadyExists ->
            "An account with that email already exists"
        else -> e.errorDescription.ifBlank { "Sign-in failed" }
    }
    is HttpRequestException -> "Can't reach CareLink's server. Check your connection and try again."
    is RestException -> "Sign-in failed: ${e.error}"
    else -> "Something went wrong signing in. Please try again."
}
