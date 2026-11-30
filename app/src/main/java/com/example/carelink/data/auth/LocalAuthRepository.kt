package com.example.carelink.data.auth

import com.example.carelink.data.UserRepository
import com.example.carelink.data.models.Roles
import com.example.carelink.data.models.User

/** The original on-device login, kept for builds with no Supabase configured. */
class LocalAuthRepository(private val users: UserRepository) : AuthRepository {

    override suspend fun signIn(email: String, password: String): AuthResult {
        val user = users.signIn(email, password) ?: return AuthResult.Failure("Invalid email or password")
        return AuthResult.Success(user.toSignedIn())
    }

    override suspend fun register(name: String, email: String, password: String): AuthResult {
        val id = users.register(name, email, password, Roles.RESIDENT)
        if (id == -1L) return AuthResult.Failure("An account with that email already exists")
        val user = users.findById(id) ?: return AuthResult.Failure("Could not create your account")
        return AuthResult.Success(user.toSignedIn())
    }

    // role comes from the user table, not from what SharedPreferences cached
    override suspend fun restoreSession(savedLocalUserId: Long?): SignedInUser? =
        savedLocalUserId?.let { users.findById(it) }?.toSignedIn()

    override suspend fun signOut() = Unit

    private fun User.toSignedIn() = SignedInUser(id, name, email, role)
}
