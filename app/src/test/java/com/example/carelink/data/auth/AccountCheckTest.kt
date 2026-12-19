package com.example.carelink.data.auth

import com.example.carelink.data.models.Roles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AccountCheckTest {
    @Test
    fun `same role carries on`() =
        assertNull(signOutReason(Roles.WORKER, AccountCheck.Active(Roles.WORKER)))

    @Test
    fun `a changed role signs the user out`() = assertEquals(
        "Your role has changed. Please sign in again.",
        signOutReason(Roles.WORKER, AccountCheck.Active(Roles.REVIEWER)),
    )

    @Test
    fun `a removed account signs the user out`() = assertEquals(
        "Your account is no longer active. Contact your coordinator.",
        signOutReason(Roles.WORKER, AccountCheck.Removed),
    )

    @Test
    fun `being offline never signs anyone out`() =
        assertNull(signOutReason(Roles.WORKER, AccountCheck.Unknown))
}
