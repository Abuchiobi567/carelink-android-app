package com.example.carelink.data.auth

import com.example.carelink.data.models.Roles
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import com.example.carelink.data.remote.messageFor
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
class SupabaseAuthRepository(private val client: SupabaseClient) : AuthRepository {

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

    override suspend fun restoreSession(): SignedInUser? {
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

    /** Reads the signed-in user's profile (and so their role) from the server. */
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
        return AuthResult.Success(
            SignedInUser(authUser.id, profile.fullName, authUser.email.orEmpty(), profile.role)
        )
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
