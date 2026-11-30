package com.example.carelink.data.auth

import com.example.carelink.data.models.Roles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LocalAccountBridgeTest {

    private class FakeAccounts : LocalAccounts {
        val rows = mutableMapOf<String, Pair<Long, String>>() // email -> (id, role)
        var nextId = 100L
        override fun findIdAndRoleByEmail(email: String) = rows[email]
        override fun create(name: String, email: String, role: String): Long {
            val id = nextId++
            rows[email] = id to role
            return id
        }
        override fun updateRole(localUserId: Long, role: String) {
            val email = rows.entries.first { it.value.first == localUserId }.key
            rows[email] = localUserId to role
        }
    }

    @Test
    fun `existing local account is reused`() {
        val accounts = FakeAccounts().apply { rows["worker@carelink.test"] = 2L to Roles.WORKER }
        val id = LocalAccountBridge(accounts).localIdFor("worker@carelink.test", "Worker Demo", Roles.WORKER)
        assertEquals(2L, id)
        assertEquals(1, accounts.rows.size)
    }

    @Test
    fun `new server user gets a local account with the server role`() {
        val accounts = FakeAccounts()
        val id = LocalAccountBridge(accounts).localIdFor("new@carelink.test", "New Person", Roles.RESIDENT)
        assertEquals(100L, id)
        assertEquals(Roles.RESIDENT, accounts.rows["new@carelink.test"]?.second)
    }

    @Test
    fun `the server role wins over a stale local role`() {
        // e.g. an admin promoted a resident to support worker on the server
        val accounts = FakeAccounts().apply { rows["jane@carelink.test"] = 7L to Roles.RESIDENT }
        LocalAccountBridge(accounts).localIdFor("jane@carelink.test", "Jane", Roles.WORKER)
        assertEquals(Roles.WORKER, accounts.rows["jane@carelink.test"]?.second)
    }

    @Test
    fun `an unknown server role is refused`() {
        assertThrows(IllegalArgumentException::class.java) {
            LocalAccountBridge(FakeAccounts()).localIdFor("x@carelink.test", "X", "ADMIN")
        }
    }
}
