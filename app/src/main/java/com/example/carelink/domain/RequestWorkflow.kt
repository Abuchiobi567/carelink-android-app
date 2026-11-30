package com.example.carelink.domain

import com.example.carelink.data.models.RequestStatus
import com.example.carelink.data.models.Roles
import com.example.carelink.data.models.WelfareRequest

/**
 * The single definition of how a welfare request moves between statuses and
 * who may move it. Screens, repositories and the Supabase `transition_request`
 * function (supabase/migrations) must all agree with this table; the unit tests
 * in RequestWorkflowTest pin it down.
 *
 *   DRAFT -> SUBMITTED -> UNDER_REVIEW -> ASSIGNED -> VISIT_COMPLETED -> VERIFIED
 *                 \______________________/                 |
 *                   (assign directly)                      v
 *                                    ASSIGNED <------- ESCALATED -> CLOSED
 *                                  (re-visit)                  (referred out)
 */
enum class WorkflowAction(
    val from: Set<String>,
    val to: String,
    val role: String,
) {
    SUBMIT(setOf(RequestStatus.DRAFT), RequestStatus.SUBMITTED, Roles.RESIDENT),
    START_REVIEW(setOf(RequestStatus.SUBMITTED), RequestStatus.UNDER_REVIEW, Roles.COORDINATOR),
    ASSIGN(
        setOf(RequestStatus.SUBMITTED, RequestStatus.UNDER_REVIEW),
        RequestStatus.ASSIGNED,
        Roles.COORDINATOR
    ),
    COMPLETE_VISIT(setOf(RequestStatus.ASSIGNED), RequestStatus.VISIT_COMPLETED, Roles.WORKER),
    VERIFY(setOf(RequestStatus.VISIT_COMPLETED), RequestStatus.VERIFIED, Roles.REVIEWER),
    ESCALATE(setOf(RequestStatus.VISIT_COMPLETED), RequestStatus.ESCALATED, Roles.REVIEWER),
    // the two exits from ESCALATED that the original app was missing (gap G2)
    REASSIGN(setOf(RequestStatus.ESCALATED), RequestStatus.ASSIGNED, Roles.COORDINATOR),
    CLOSE(setOf(RequestStatus.ESCALATED), RequestStatus.CLOSED, Roles.COORDINATOR),
}

/** Who is acting: their Supabase user id and the role the server gave them. */
data class Actor(val userId: String, val role: String)

/** The parts of a request the workflow needs to decide on. */
data class RequestSnapshot(
    val status: String,
    val residentId: String,
    val assignedWorkerId: String?,
)

fun WelfareRequest.snapshot() = RequestSnapshot(status, residentId, assignedWorkerId)

sealed interface Decision {
    data class Allowed(val newStatus: String) : Decision
    data class Denied(val reason: String) : Decision
}

object RequestWorkflow {

    /** Statuses no action can leave. */
    val TERMINAL: Set<String> = setOf(RequestStatus.VERIFIED, RequestStatus.CLOSED)

    fun decide(request: RequestSnapshot, actor: Actor, action: WorkflowAction): Decision {
        if (actor.role != action.role) {
            return Decision.Denied(
                "${Roles.displayName(actor.role)} can't ${action.label()}"
            )
        }
        if (request.status !in action.from) {
            return Decision.Denied(
                "Can't ${action.label()} a request that is " +
                    RequestStatus.displayName(request.status).lowercase()
            )
        }
        // ownership: residents act only on their own requests, workers only on
        // visits assigned to them
        if (actor.role == Roles.RESIDENT && request.residentId != actor.userId) {
            return Decision.Denied("This request belongs to another resident")
        }
        if (actor.role == Roles.WORKER && request.assignedWorkerId != actor.userId) {
            return Decision.Denied("This visit is assigned to another worker")
        }
        return Decision.Allowed(action.to)
    }

    /** Actions [actor] could take on [request] right now, for showing buttons. */
    fun availableActions(request: RequestSnapshot, actor: Actor): List<WorkflowAction> =
        WorkflowAction.entries.filter { decide(request, actor, it) is Decision.Allowed }

    fun can(actor: Actor, request: WelfareRequest, action: WorkflowAction): Boolean =
        decide(request.snapshot(), actor, action) is Decision.Allowed

    private fun WorkflowAction.label(): String = name.lowercase().replace('_', ' ')
}
