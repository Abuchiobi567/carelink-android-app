package com.example.carelink.ui

import com.example.carelink.data.models.ResidentUpdate
import com.example.carelink.testing.FakeCareLinkData
import com.example.carelink.testing.MainDispatcherRule
import com.example.carelink.ui.resident.UpdatesViewModel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class UpdatesTest {
    @get:Rule val main = MainDispatcherRule()

    private fun update(id: Long, isNew: Boolean) =
        ResidentUpdate(id, requestId = 1, requestTitle = "r", action = "ASSIGN", timestampMillis = 0, actor = "A care coordinator", isNew = isNew)

    private val data = FakeCareLinkData().apply { updates = listOf(update(9, true), update(7, true), update(3, false)) }
    // lazy: must be created after the rule has set the main dispatcher
    private val vm by lazy { UpdatesViewModel(data) }

    @Test
    fun `refreshing for the badge counts new updates without marking them seen`() {
        vm.refresh()
        assertEquals(2, vm.unseen.value)
        assertTrue(data.calls.isEmpty())
    }

    @Test
    fun `opening the list marks what it shows as seen and clears the badge, but keeps them highlighted`() = runTest {
        vm.open { true }
        assertEquals(listOf("markUpdatesSeen [9, 7]"), data.calls)
        assertEquals(0, vm.unseen.value)
        assertEquals(2, vm.state.value.items.count { it.isNew })
    }

    @Test
    fun `an update that arrives afterwards counts again`() = runTest {
        vm.open { true }
        data.updates = listOf(update(12, true), update(9, false))
        vm.refresh()
        assertEquals(1, vm.unseen.value)
    }

    @Test
    fun `an update that was saved late still counts, though newer ones were seen`() = runTest {
        vm.open { true }
        data.updates = listOf(update(9, false), update(8, true), update(7, false))
        vm.refresh()
        assertEquals(1, vm.unseen.value)
        vm.open { true }
        assertEquals("markUpdatesSeen [8]", data.calls.last())
        assertEquals(0, vm.unseen.value)
    }

    @Test
    fun `leaving before the list arrives marks nothing as seen`() = runTest {
        vm.open { false }
        assertEquals(3, vm.state.value.items.size)
        assertTrue(data.calls.isEmpty())
        assertEquals(2, vm.unseen.value)
    }

    @Test
    fun `the badge stays if the server could not save it`() = runTest {
        data.succeed = false
        vm.open { true }
        assertEquals(2, vm.unseen.value)
    }

    @Test
    fun `nothing is saved when nothing is new`() = runTest {
        data.updates = listOf(update(3, false))
        vm.open { true }
        assertEquals(1, vm.state.value.items.size)
        assertTrue(data.calls.isEmpty())
    }
}
