package com.example.carelink.domain

import com.example.carelink.data.models.RequestStatus
import com.example.carelink.data.models.Roles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RequestWorkflowTest {

    private val resident = Actor(userId = "resident-1", role = Roles.RESIDENT)
    private val otherResident = Actor(userId = "resident-2", role = Roles.RESIDENT)
    private val coordinator = Actor(userId = "coordinator-1", role = Roles.COORDINATOR)
    private val worker = Actor(userId = "worker-1", role = Roles.WORKER)
    private val otherWorker = Actor(userId = "worker-2", role = Roles.WORKER)
    private val reviewer = Actor(userId = "reviewer-1", role = Roles.REVIEWER)

    private fun request(status: String, workerId: String? = null) =
        RequestSnapshot(status = status, residentId = resident.userId, assignedWorkerId = workerId)

    private fun allowed(req: RequestSnapshot, actor: Actor, action: WorkflowAction): String {
        val d = RequestWorkflow.decide(req, actor, action)
        assertTrue("expected $action to be allowed but got $d", d is Decision.Allowed)
        return (d as Decision.Allowed).newStatus
    }

    private fun denied(req: RequestSnapshot, actor: Actor, action: WorkflowAction) {
        val d = RequestWorkflow.decide(req, actor, action)
        assertTrue("expected $action to be denied but got $d", d is Decision.Denied)
    }

    @Test
    fun `happy path runs from draft to verified`() {
        var status = RequestStatus.DRAFT
        status = allowed(request(status), resident, WorkflowAction.SUBMIT)
        status = allowed(request(status), coordinator, WorkflowAction.START_REVIEW)
        status = allowed(request(status), coordinator, WorkflowAction.ASSIGN)
        status = allowed(request(status, worker.userId), worker, WorkflowAction.COMPLETE_VISIT)
        status = allowed(request(status, worker.userId), reviewer, WorkflowAction.VERIFY)
        assertEquals(RequestStatus.VERIFIED, status)
    }

    @Test
    fun `coordinator can assign straight from submitted`() {
        assertEquals(
            RequestStatus.ASSIGNED,
            allowed(request(RequestStatus.SUBMITTED), coordinator, WorkflowAction.ASSIGN)
        )
    }

    @Test
    fun `escalated case can be sent back for a re-visit`() {
        val escalated = request(RequestStatus.ESCALATED, worker.userId)
        assertEquals(RequestStatus.ASSIGNED, allowed(escalated, coordinator, WorkflowAction.REASSIGN))
    }

    @Test
    fun `escalated case can be closed as referred out`() {
        val escalated = request(RequestStatus.ESCALATED, worker.userId)
        assertEquals(RequestStatus.CLOSED, allowed(escalated, coordinator, WorkflowAction.CLOSE))
    }

    @Test
    fun `every non-terminal status has a way forward`() {
        val everyone = listOf(resident, coordinator, worker, reviewer)
        val statuses = listOf(
            RequestStatus.DRAFT, RequestStatus.SUBMITTED, RequestStatus.UNDER_REVIEW,
            RequestStatus.ASSIGNED, RequestStatus.VISIT_COMPLETED, RequestStatus.ESCALATED,
        )
        for (status in statuses) {
            val req = request(status, worker.userId)
            val anyAction = everyone.any { RequestWorkflow.availableActions(req, it).isNotEmpty() }
            assertTrue("$status is a dead end", anyAction)
        }
    }

    @Test
    fun `terminal statuses have no actions`() {
        val everyone = listOf(resident, coordinator, worker, reviewer)
        for (status in RequestWorkflow.TERMINAL) {
            val req = request(status, worker.userId)
            for (actor in everyone) {
                assertEquals(emptyList<WorkflowAction>(), RequestWorkflow.availableActions(req, actor))
            }
        }
    }

    @Test
    fun `each action is limited to its role`() {
        for (action in WorkflowAction.entries) {
            val req = request(action.from.first(), worker.userId)
            for (actor in listOf(resident, coordinator, worker, reviewer)) {
                if (actor.role != action.role) denied(req, actor, action)
            }
        }
    }

    @Test
    fun `resident cannot submit another resident's draft`() {
        denied(request(RequestStatus.DRAFT), otherResident, WorkflowAction.SUBMIT)
    }

    @Test
    fun `worker can only complete visits assigned to them`() {
        val req = request(RequestStatus.ASSIGNED, worker.userId)
        denied(req, otherWorker, WorkflowAction.COMPLETE_VISIT)
        denied(request(RequestStatus.ASSIGNED, workerId = null), worker, WorkflowAction.COMPLETE_VISIT)
    }

    @Test
    fun `stale screens cannot skip steps`() {
        denied(request(RequestStatus.SUBMITTED), reviewer, WorkflowAction.VERIFY)
        denied(request(RequestStatus.VERIFIED), reviewer, WorkflowAction.ESCALATE)
        denied(request(RequestStatus.ASSIGNED, worker.userId), coordinator, WorkflowAction.ASSIGN)
    }

    // the buttons each screen shows come from availableActions, so pin them down

    private fun actions(status: String, actor: Actor) =
        RequestWorkflow.availableActions(request(status, worker.userId), actor).toSet()

    @Test
    fun `coordinator buttons follow the status`() {
        assertEquals(setOf(WorkflowAction.START_REVIEW, WorkflowAction.ASSIGN), actions(RequestStatus.SUBMITTED, coordinator))
        assertEquals(setOf(WorkflowAction.ASSIGN), actions(RequestStatus.UNDER_REVIEW, coordinator))
        assertEquals(setOf(WorkflowAction.REASSIGN, WorkflowAction.CLOSE), actions(RequestStatus.ESCALATED, coordinator))
        assertEquals(emptySet<WorkflowAction>(), actions(RequestStatus.ASSIGNED, coordinator))
        assertEquals(emptySet<WorkflowAction>(), actions(RequestStatus.VERIFIED, coordinator))
    }

    @Test
    fun `worker sees complete only on their own open visit`() {
        assertEquals(setOf(WorkflowAction.COMPLETE_VISIT), actions(RequestStatus.ASSIGNED, worker))
        assertEquals(emptySet<WorkflowAction>(), actions(RequestStatus.ASSIGNED, otherWorker))
        assertEquals(emptySet<WorkflowAction>(), actions(RequestStatus.VISIT_COMPLETED, worker))
    }

    @Test
    fun `reviewer decides only on completed visits`() {
        assertEquals(setOf(WorkflowAction.VERIFY, WorkflowAction.ESCALATE), actions(RequestStatus.VISIT_COMPLETED, reviewer))
        assertEquals(emptySet<WorkflowAction>(), actions(RequestStatus.ESCALATED, reviewer))
        assertEquals(emptySet<WorkflowAction>(), actions(RequestStatus.ASSIGNED, reviewer))
    }

    @Test
    fun `resident can only submit their own draft`() {
        assertEquals(setOf(WorkflowAction.SUBMIT), actions(RequestStatus.DRAFT, resident))
        assertEquals(emptySet<WorkflowAction>(), actions(RequestStatus.DRAFT, otherResident))
        assertEquals(emptySet<WorkflowAction>(), actions(RequestStatus.SUBMITTED, resident))
    }
}
