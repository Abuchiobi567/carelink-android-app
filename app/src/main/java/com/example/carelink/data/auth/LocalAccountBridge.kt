package com.example.carelink.data.auth

import android.util.Base64
import com.example.carelink.data.UserRepository
import com.example.carelink.data.models.Roles
import java.security.SecureRandom

/** The on-device user table, as far as the bridge needs it. */
interface LocalAccounts {
    fun findIdAndRoleByEmail(email: String): Pair<Long, String>?
    fun create(name: String, email: String, role: String): Long
    fun updateRole(localUserId: Long, role: String)
}

/**
 * TEMPORARY (until the screens read from Supabase, Phase 2 / G4-G5).
 *
 * Supabase decides who someone is and what role they have, but the screens
 * still query the on-device SQLite tables by local user id. This finds (or
 * creates) the matching local row by email and keeps its role in step with the
 * server. The local row's password is random and never used for sign-in.
 */
class LocalAccountBridge(private val accounts: LocalAccounts) {

    fun localIdFor(email: String, name: String, serverRole: String): Long {
        require(serverRole in Roles.ALL) { "unknown role $serverRole" }
        val existing = accounts.findIdAndRoleByEmail(email)
        if (existing == null) {
            val id = accounts.create(name, email, serverRole)
            check(id != -1L) { "could not create local account for $email" }
            return id
        }
        val (id, localRole) = existing
        if (localRole != serverRole) accounts.updateRole(id, serverRole)
        return id
    }
}

/** [LocalAccounts] backed by the app's SQLite user table. */
class SqliteLocalAccounts(private val users: UserRepository) : LocalAccounts {

    override fun findIdAndRoleByEmail(email: String): Pair<Long, String>? =
        users.findByEmail(email)?.let { it.id to it.role }

    override fun create(name: String, email: String, role: String): Long {
        // never used to sign in: Supabase holds the real password
        val unusable = ByteArray(24).also { SecureRandom().nextBytes(it) }
        return users.register(name, email, Base64.encodeToString(unusable, Base64.NO_WRAP), role)
    }

    override fun updateRole(localUserId: Long, role: String) {
        users.updateRole(localUserId, role)
    }
}
