package com.example.carelink.ui

import com.example.carelink.data.models.Roles
import com.example.carelink.data.models.User
import com.example.carelink.data.models.WorkerLoad
import com.example.carelink.testing.FakeCareLinkData
import com.example.carelink.testing.MainDispatcherRule
import com.example.carelink.ui.components.workerLabel
import com.example.carelink.ui.components.workersByLoad
import com.example.carelink.ui.coordinator.TeamWorkloadViewModel
import com.example.carelink.ui.coordinator.suggestedWorker
import com.example.carelink.ui.coordinator.teamTotals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class WorkloadTest {
    @get:Rule val main = MainDispatcherRule()

    private fun load(id: String, name: String, open: Int, overdue: Int = 0, high: Int = 0, done: Int = 0) =
        WorkerLoad(id, name, open, overdue, high, awaitingReview = 0, completedLast30Days = done)

    @Test
    fun `the next case goes to whoever has least on, then fewest overdue`() {
        val loads = listOf(
            load("a", "Ana", open = 3),
            load("b", "Ben", open = 1, overdue = 1),
            load("c", "Cleo", open = 1),
        )
        assertEquals("c", suggestedWorker(loads)?.workerId)
        assertNull(suggestedWorker(emptyList()))
    }

    @Test
    fun `totals add up across the team`() {
        val totals = teamTotals(listOf(load("a", "Ana", 2, overdue = 1, done = 4), load("b", "Ben", 1, done = 2)))
        assertEquals(3, totals.open)
        assertEquals(1, totals.overdue)
        assertEquals(6, totals.doneLast30Days)
    }

    @Test
    fun `the worker picker lists the least busy first, with their counts`() {
        val jane = User("w1", "Jane Foster", Roles.WORKER)
        val sam = User("w2", "Sam Okafor", Roles.WORKER)
        val counts = mapOf("w1" to 3, "w2" to 1)
        assertEquals(listOf(sam, jane), workersByLoad(listOf(jane, sam), counts))
        assertEquals("Sam Okafor · 1 open visit", workerLabel(sam, counts))
        assertEquals("Jane Foster", workerLabel(jane, emptyMap()))
    }

    @Test
    fun `the team screen loads from the server`() {
        val data = FakeCareLinkData().apply { loads = listOf(load("a", "Ana", 2)) }
        val vm = TeamWorkloadViewModel(data)
        vm.refresh()
        assertEquals(1, vm.state.value.items.size)
        assertFalse(vm.state.value.loading)
    }
}
