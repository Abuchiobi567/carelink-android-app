package com.example.carelink.ui

import com.example.carelink.data.models.RequestStatus
import com.example.carelink.data.models.Roles
import com.example.carelink.data.models.User
import com.example.carelink.domain.Actor
import com.example.carelink.nav.Routes
import com.example.carelink.testing.FakeCareLinkData
import com.example.carelink.testing.MainDispatcherRule
import com.example.carelink.testing.request
import com.example.carelink.ui.auth.RegisterForm
import com.example.carelink.ui.auth.RegisterViewModel
import com.example.carelink.ui.coordinator.AssignTaskViewModel
import com.example.carelink.ui.coordinator.CoordinatorInboxViewModel
import com.example.carelink.ui.resident.SubmitRequestViewModel
import com.example.carelink.ui.reviewer.ReviewDetailViewModel
import com.example.carelink.ui.worker.CompleteVisitViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val DAY = 24L * 60 * 60 * 1000
private val resident = Actor("resident-1", Roles.RESIDENT)
private val coordinator = Actor("coordinator-1", Roles.COORDINATOR)
private val worker = Actor("worker-1", Roles.WORKER)
private val reviewer = Actor("reviewer-1", Roles.REVIEWER)
private val janeWorker = User("worker-1", "Worker Demo", Roles.WORKER)

class SubmitRequestViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val data = FakeCareLinkData().apply { requests[1] = request(1, RequestStatus.DRAFT) }

    @Test
    fun `the owner can edit their draft, another resident cannot`() {
        assertTrue(SubmitRequestViewModel(data, 1, resident).form.value.editable)
        assertFalse(SubmitRequestViewModel(data, 1, Actor("resident-2", Roles.RESIDENT)).form.value.editable)
    }

    @Test
    fun `typed text survives because it lives in the ViewModel`() {
        val vm = SubmitRequestViewModel(data, 1, resident)
        vm.setTitle("Uncle Tom not seen")
        assertEquals("Uncle Tom not seen", vm.form.value.title)
    }

    @Test
    fun `submit refuses an incomplete draft without calling the server`() {
        val vm = SubmitRequestViewModel(data, 1, resident)
        vm.setDescription("")
        vm.submit {}
        assertEquals("Please describe the concern", vm.form.value.errorMessage)
        assertTrue(data.calls.isEmpty())
    }

    @Test
    fun `submit saves the latest text first, then submits`() {
        val vm = SubmitRequestViewModel(data, 1, resident)
        vm.setTitle("New title")
        var submittedTitle: String? = null
        vm.submit { submittedTitle = it }
        assertEquals(listOf("updateDraft 1 New title", "submit 1"), data.calls)
        assertEquals("New title", submittedTitle)
    }

    @Test
    fun `a new request creates nothing on the server until it is saved (G9)`() {
        val vm = SubmitRequestViewModel(data, Routes.NEW_DRAFT, resident)
        assertTrue(vm.form.value.isNew && vm.form.value.editable)
        vm.setTitle("Mum's heating")
        assertTrue(data.calls.isEmpty())

        vm.save()
        vm.setTitle("Mum's heating is off")
        vm.save()
        assertEquals(listOf("createDraft Mum's heating", "updateDraft 100 Mum's heating is off"), data.calls)
        assertFalse(vm.form.value.isNew)
    }

    @Test
    fun `discarding a never-saved request calls nothing`() {
        var gone = false
        SubmitRequestViewModel(data, Routes.NEW_DRAFT, resident).delete { gone = true }
        assertTrue(gone)
        assertTrue(data.calls.isEmpty())
    }

    @Test
    fun `submitting a new request creates it, then submits that id`() {
        val vm = SubmitRequestViewModel(data, Routes.NEW_DRAFT, resident)
        vm.setTitle("t"); vm.setDescription("d"); vm.setAddress("a")
        vm.submit {}
        assertEquals(listOf("createDraft t", "submit 100"), data.calls)
    }
}

class AssignTaskViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val data = FakeCareLinkData().apply {
        requests[1] = request(1, RequestStatus.SUBMITTED)
        requests[8] = request(8, RequestStatus.ESCALATED, workerId = "worker-1")
        workers = listOf(janeWorker)
    }
    private fun vm(id: Long) = AssignTaskViewModel(data, id, coordinator, now = { 1_000L })

    @Test
    fun `opening a request does not change its status (G9)`() {
        vm(1)
        assertTrue(data.calls.none { it.startsWith("startReview") })
    }

    @Test
    fun `start review is an explicit action`() {
        vm(1).startReview()
        assertEquals(listOf("startReview 1"), data.calls)
    }

    @Test
    fun `assign needs a worker and a deadline`() {
        val vm = vm(1)
        vm.assign {}
        assertEquals("Please choose a Support Worker", vm.state.value.assignError)
        vm.setWorker(janeWorker)
        vm.assign {}
        assertEquals("Please pick a deadline", vm.state.value.assignError)
        assertTrue(data.calls.isEmpty())
    }

    @Test
    fun `an escalated case is re-assigned with its current status and deadline`() {
        val vm = vm(8)
        vm.setWorker(janeWorker)
        vm.setDeadlineDays(3)
        var done = false
        vm.assign { done = true }
        assertEquals("assign 8 ESCALATED worker-1 MEDIUM ${1_000L + 3 * DAY}", data.calls.first())
        assertTrue(done)
    }

    @Test
    fun `closing needs a reason`() {
        val vm = vm(8)
        vm.close {}
        assertEquals("Please say why the case is being closed", vm.state.value.closeError)
        vm.setCloseReason("Adult social care took it on")
        vm.close {}
        assertEquals(listOf("close 8 Adult social care took it on"), data.calls)
    }
}

class CompleteVisitViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val data = FakeCareLinkData().apply { requests[4] = request(4, RequestStatus.ASSIGNED, workerId = "worker-1") }

    @Test
    fun `notes are required`() {
        val vm = CompleteVisitViewModel(data, 4, worker)
        vm.complete {}
        assertEquals("Please add outcome notes first", vm.state.value.errorMessage)
        assertTrue(data.calls.isEmpty())
    }

    @Test
    fun `the timer start time is sent with the visit`() {
        val vm = CompleteVisitViewModel(data, 4, worker, now = { 5_000L })
        vm.startTimer()
        vm.setNotes("All well")
        vm.complete {}
        assertEquals(listOf("completeVisit 4 All well 5000"), data.calls)
    }

    @Test
    fun `another worker can't complete the visit`() {
        val vm = CompleteVisitViewModel(data, 4, Actor("worker-2", Roles.WORKER))
        assertFalse(vm.state.value.canComplete)
        vm.setNotes("x")
        vm.complete {}
        assertTrue(data.calls.isEmpty())
    }
}

class ReviewDetailViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val data = FakeCareLinkData().apply { requests[6] = request(6, RequestStatus.VISIT_COMPLETED) }

    @Test
    fun `escalating needs a reason`() {
        val vm = ReviewDetailViewModel(data, 6, reviewer)
        vm.startEscalating()
        vm.escalate {}
        assertEquals("Please choose an escalation reason", vm.state.value.errorMessage)
        vm.setReason("Medical concern")
        vm.setNewPriority("HIGH")
        vm.escalate {}
        assertEquals(listOf("escalate 6 Medical concern HIGH"), data.calls)
    }

    @Test
    fun `verify sends the message for the resident`() {
        val vm = ReviewDetailViewModel(data, 6, reviewer)
        vm.setResidentSummary("All is well")
        vm.verify {}
        assertEquals(listOf("verify 6 All is well"), data.calls)
    }
}

class CoordinatorInboxViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val data = FakeCareLinkData().apply {
        requests[1] = request(1, RequestStatus.SUBMITTED)
        requests[2] = request(2, RequestStatus.SUBMITTED)
        requests[3] = request(3, RequestStatus.VERIFIED)
        workers = listOf(janeWorker)
    }

    @Test
    fun `changing a filter reloads with it`() {
        val vm = CoordinatorInboxViewModel(data)
        vm.refresh()
        vm.setStatusFilter(RequestStatus.SUBMITTED)
        assertEquals(RequestStatus.SUBMITTED to null, data.inboxQueries.last())
        assertEquals(2, vm.state.value.requests.size)
    }

    @Test
    fun `bulk assign needs a worker, then assigns each selected request`() {
        val vm = CoordinatorInboxViewModel(data, now = { 0L })
        vm.startSelecting()
        vm.toggleSelected(1)
        vm.toggleSelected(2)
        vm.openBulkAssign()
        vm.assignSelected()
        assertEquals("Please choose a Support Worker", vm.state.value.bulk?.error)

        vm.setBulkWorker(janeWorker)
        vm.assignSelected()
        assertEquals(2, data.calls.count { it.startsWith("assign ") })
        assertNull(vm.state.value.bulk)
        assertFalse(vm.state.value.selectMode)
        assertTrue(vm.state.value.selectedIds.isEmpty())
    }
}

class RegisterValidationTest {
    @Test
    fun `registration input is checked before anything is sent`() {
        val ok = RegisterForm("Ada", "ada@carelink.test", "secret12", "secret12")
        assertNull(RegisterViewModel.validate(ok))
        assertEquals("Please fill in all fields", RegisterViewModel.validate(ok.copy(name = "")))
        assertEquals("Please enter a valid email", RegisterViewModel.validate(ok.copy(email = "ada")))
        assertEquals("Password must be at least 8 characters", RegisterViewModel.validate(ok.copy(password = "abc1", confirmPassword = "abc1")))
        assertEquals("Password must include letters and numbers", RegisterViewModel.validate(ok.copy(password = "longpassword", confirmPassword = "longpassword")))
        assertEquals("Passwords do not match", RegisterViewModel.validate(ok.copy(confirmPassword = "secret13")))
    }
}
