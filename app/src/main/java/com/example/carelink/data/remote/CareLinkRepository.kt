@file:OptIn(ExperimentalTime::class)

package com.example.carelink.data.remote

import com.example.carelink.data.CareLinkData
import com.example.carelink.data.models.ActivityEntry
import com.example.carelink.data.models.AuditEntry
import com.example.carelink.data.models.Priority
import com.example.carelink.data.models.RequestStatus
import com.example.carelink.data.models.ResidentUpdate
import com.example.carelink.data.models.Review
import com.example.carelink.data.models.Roles
import com.example.carelink.data.models.User
import com.example.carelink.data.models.Visit
import com.example.carelink.data.models.WelfareRequest
import com.example.carelink.data.models.WorkerLoad
import com.example.carelink.domain.WorkflowAction
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

// ---------------------------------------------------------------- rows

@Serializable
private data class RequestRow(
    val id: Long,
    @SerialName("resident_id") val residentId: String,
    val title: String,
    val description: String,
    val category: String,
    val address: String,
    val notes: String,
    val status: String,
    val priority: String,
    val deadline: String? = null,
    @SerialName("assigned_worker_id") val assignedWorkerId: String? = null,
    @SerialName("resident_summary") val residentSummary: String = "",
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
private data class InternalRow(
    @SerialName("request_id") val requestId: Long,
    @SerialName("internal_notes") val internalNotes: String = "",
    @SerialName("group_tag") val groupTag: String = "",
)

@Serializable
private data class GroupTagRow(
    @SerialName("request_id") val requestId: Long,
    @SerialName("group_tag") val groupTag: String,
)

@Serializable
private data class NewDraftRow(
    @SerialName("resident_id") val residentId: String,
    val title: String,
    val description: String,
    val category: String,
    val address: String,
    val notes: String,
)

@Serializable
private data class IdRow(val id: Long)

@Serializable
private data class DraftFieldsRow(
    val title: String,
    val description: String,
    val category: String,
    val address: String,
    val notes: String,
)

@Serializable
private data class ProfileRow(
    val id: String,
    @SerialName("full_name") val fullName: String,
    val role: String,
)

@Serializable
private data class VisitRow(
    val id: Long,
    @SerialName("request_id") val requestId: Long,
    @SerialName("worker_id") val workerId: String,
    @SerialName("outcome_notes") val outcomeNotes: String,
    @SerialName("started_at") val startedAt: String? = null,
    @SerialName("completed_at") val completedAt: String,
)

@Serializable
private data class ReviewRow(
    val id: Long,
    @SerialName("request_id") val requestId: Long,
    @SerialName("reviewer_id") val reviewerId: String,
    val decision: String,
    val reason: String,
    @SerialName("reviewed_at") val reviewedAt: String,
)

@Serializable
private data class AuditRow(
    val id: Long,
    @SerialName("actor_id") val actorId: String? = null,
    val action: String,
    @SerialName("request_id") val requestId: Long? = null,
    val details: String = "",
    @SerialName("created_at") val createdAt: String,
)

@Serializable
private data class ActivityRow(
    val action: String,
    @SerialName("created_at") val createdAt: String,
    val actor: String,
    val details: String,
)

@Serializable
private data class UpdateRow(
    val id: Long,
    @SerialName("request_id") val requestId: Long,
    val title: String,
    val action: String,
    @SerialName("created_at") val createdAt: String,
    val actor: String,
    @SerialName("is_new") val isNew: Boolean,
)

@Serializable
private data class WorkloadRow(
    @SerialName("worker_id") val workerId: String,
    @SerialName("full_name") val fullName: String,
    @SerialName("open_visits") val openVisits: Int,
    val overdue: Int,
    @SerialName("high_priority") val highPriority: Int,
    @SerialName("awaiting_review") val awaitingReview: Int,
    @SerialName("completed_30d") val completed30d: Int,
)

private fun millis(iso: String): Long = Instant.parse(iso).toEpochMilliseconds()
private fun iso(millis: Long): String = Instant.fromEpochMilliseconds(millis).toString()

private fun RequestRow.toModel(internal: InternalRow?) = WelfareRequest(
    id = id,
    residentId = residentId,
    title = title,
    description = description,
    category = category,
    address = address,
    notes = notes,
    status = status,
    priority = priority,
    deadlineMillis = deadline?.let(::millis),
    assignedWorkerId = assignedWorkerId,
    residentSummary = residentSummary,
    internalNotes = internal?.internalNotes.orEmpty(),
    groupTag = internal?.groupTag.orEmpty(),
    createdAt = millis(createdAt),
    updatedAt = millis(updatedAt),
)

/**
 * Everything the screens read and write, served by Supabase. Row-level
 * security decides what each signed-in user can see; every status change goes
 * through the server's transition_request() function, which re-checks role and
 * ownership and writes the status, visit/review row and audit entry in one
 * transaction (gaps G3, G4).
 *
 * Calls never throw: on failure they return null / false / an empty list and
 * publish a plain-language reason on [errors], which the app shows in a
 * snackbar.
 */
class CareLinkRepository(private val client: SupabaseClient) : CareLinkData {

    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val errors: SharedFlow<String> = _errors

    private val requests get() = client.from("welfare_requests")
    private val internal get() = client.from("request_internal")

    private fun me(): String =
        client.auth.currentUserOrNull()?.id ?: error("not signed in")

    private suspend fun <T> guard(fallback: T, block: suspend () -> T): T =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _errors.tryEmit(messageFor(e))
            fallback
        }

    // ------------------------------------------------------------ requests

    override suspend fun findById(requestId: Long): WelfareRequest? = guard(null) {
        val row = requests.select { filter { eq("id", requestId) } }.decodeSingleOrNull<RequestRow>()
        row?.toModel(internalFor(listOf(requestId))[requestId])
    }

    /** The signed-in resident's own requests, drafts included. */
    override suspend fun findMine(): List<WelfareRequest> = guard(emptyList()) {
        requests.select {
            filter { eq("resident_id", me()) }
            order("updated_at", Order.DESCENDING)
        }.decodeList<RequestRow>().map { it.toModel(null) }
    }

    /** Coordinator inbox: every submitted request, newest activity first. */
    override suspend fun findInbox(statusFilter: String?, priorityFilter: String?): List<WelfareRequest> =
        guard(emptyList()) {
            val rows = requests.select {
                filter {
                    neq("status", RequestStatus.DRAFT)
                    if (statusFilter != null) eq("status", statusFilter)
                    if (priorityFilter != null) eq("priority", priorityFilter)
                }
                order("updated_at", Order.DESCENDING)
            }.decodeList<RequestRow>()
            withInternal(rows)
        }

    /** The signed-in worker's open visits: HIGH first, then earliest deadline. */
    override suspend fun findMyVisits(): List<WelfareRequest> = guard(emptyList()) {
        val rows = requests.select {
            filter {
                eq("assigned_worker_id", me())
                eq("status", RequestStatus.ASSIGNED)
            }
        }.decodeList<RequestRow>()
        withInternal(rows).sortedWith(
            compareBy<WelfareRequest> { Priority.rank(it.priority) }
                .thenBy { it.deadlineMillis ?: Long.MAX_VALUE }
        )
    }

    /** Completed visits waiting for a reviewer, oldest first. */
    override suspend fun findReviewQueue(): List<WelfareRequest> = guard(emptyList()) {
        requests.select {
            filter { eq("status", RequestStatus.VISIT_COMPLETED) }
            order("updated_at", Order.ASCENDING)
        }.decodeList<RequestRow>().map { it.toModel(null) }
    }

    private suspend fun withInternal(rows: List<RequestRow>): List<WelfareRequest> {
        val notes = internalFor(rows.map { it.id })
        return rows.map { it.toModel(notes[it.id]) }
    }

    // residents get an empty map: RLS hides request_internal from them
    private suspend fun internalFor(ids: List<Long>): Map<Long, InternalRow> {
        if (ids.isEmpty()) return emptyMap()
        return internal.select { filter { isIn("request_id", ids) } }
            .decodeList<InternalRow>()
            .associateBy { it.requestId }
    }

    // ------------------------------------------------------------- drafts

    /** New draft for the signed-in resident, made on its first save; null on failure. */
    override suspend fun createDraft(
        title: String, description: String, category: String, address: String, notes: String,
    ): Long? = guard(null) {
        requests.insert(
            NewDraftRow(me(), title.trim(), description.trim(), category, address.trim(), notes.trim())
        ) { select() }.decodeSingle<IdRow>().id
    }

    override suspend fun updateDraft(
        requestId: Long, title: String, description: String, category: String,
        address: String, notes: String,
    ): Boolean = guard(false) {
        // RLS only lets a resident update their own DRAFT, so 0 rows = not allowed
        requests.update(
            DraftFieldsRow(title.trim(), description.trim(), category, address.trim(), notes.trim())
        ) {
            select()
            filter {
                eq("id", requestId)
                eq("status", RequestStatus.DRAFT)
            }
        }.decodeList<IdRow>().isNotEmpty()
    }

    override suspend fun deleteDraft(requestId: Long): Boolean = guard(false) {
        requests.delete {
            select()
            filter {
                eq("id", requestId)
                eq("status", RequestStatus.DRAFT)
            }
        }.decodeList<IdRow>().isNotEmpty()
    }

    override suspend fun setGroupTag(requestId: Long, groupTag: String): Boolean = guard(false) {
        internal.upsert(GroupTagRow(requestId, groupTag.trim())) { onConflict = "request_id" }
        true
    }

    // ---------------------------------------------------------- workflow

    private suspend fun transition(requestId: Long, action: WorkflowAction, params: JsonObject = JsonObject(emptyMap())) =
        guard(false) {
            client.postgrest.rpc(
                function = "transition_request",
                parameters = buildJsonObject {
                    put("p_request_id", requestId)
                    put("p_action", action.name)
                    put("p_params", params)
                }
            )
            true
        }

    override suspend fun submit(requestId: Long): Boolean = transition(requestId, WorkflowAction.SUBMIT)

    override suspend fun startReview(requestId: Long): Boolean = transition(requestId, WorkflowAction.START_REVIEW)

    /** Assigns a new request, or sends an escalated one back for a re-visit. */
    override suspend fun assign(
        requestId: Long, currentStatus: String, workerId: String, priority: String,
        deadlineMillis: Long, internalNotes: String,
    ): Boolean {
        val action = if (currentStatus in WorkflowAction.REASSIGN.from) WorkflowAction.REASSIGN else WorkflowAction.ASSIGN
        return transition(requestId, action, buildJsonObject {
            put("worker_id", workerId)
            put("deadline", iso(deadlineMillis))
            put("priority", priority)
            put("internal_notes", internalNotes.trim())
        })
    }

    override suspend fun completeVisit(requestId: Long, outcomeNotes: String, startedAtMillis: Long?): Boolean =
        transition(requestId, WorkflowAction.COMPLETE_VISIT, buildJsonObject {
            put("outcome_notes", outcomeNotes.trim())
            if (startedAtMillis != null) put("started_at", iso(startedAtMillis))
        })

    override suspend fun verify(requestId: Long, residentSummary: String): Boolean =
        transition(requestId, WorkflowAction.VERIFY, buildJsonObject {
            if (residentSummary.isNotBlank()) put("resident_summary", residentSummary.trim())
        })

    override suspend fun escalate(
        requestId: Long, reason: String, notes: String, newPriority: String, residentSummary: String,
    ): Boolean = transition(requestId, WorkflowAction.ESCALATE, buildJsonObject {
        put("reason", reason)
        if (notes.isNotBlank()) put("notes", notes.trim())
        put("priority", newPriority)
        if (residentSummary.isNotBlank()) put("resident_summary", residentSummary.trim())
    })

    override suspend fun close(requestId: Long, reason: String, residentSummary: String): Boolean =
        transition(requestId, WorkflowAction.CLOSE, buildJsonObject {
            put("reason", reason.trim())
            if (residentSummary.isNotBlank()) put("resident_summary", residentSummary.trim())
        })

    // ------------------------------------------------- visits and reviews

    override suspend fun latestVisit(requestId: Long): Visit? = guard(null) {
        client.from("visits").select {
            filter { eq("request_id", requestId) }
            order("completed_at", Order.DESCENDING)
            limit(1)
        }.decodeList<VisitRow>().firstOrNull()?.let {
            Visit(it.id, it.requestId, it.workerId, it.outcomeNotes, it.startedAt?.let(::millis), millis(it.completedAt))
        }
    }

    override suspend fun reviewsFor(requestId: Long): List<Review> = guard(emptyList()) {
        client.from("reviews").select {
            filter { eq("request_id", requestId) }
            order("reviewed_at", Order.DESCENDING)
        }.decodeList<ReviewRow>().map {
            Review(it.id, it.requestId, it.reviewerId, it.decision, it.reason, millis(it.reviewedAt))
        }
    }

    // --------------------------------------------------------- people

    override suspend fun findWorkers(): List<User> = guard(emptyList()) {
        client.from("profiles").select {
            filter { eq("role", Roles.WORKER) }
            order("full_name", Order.ASCENDING)
        }.decodeList<ProfileRow>().map { User(it.id, it.fullName, it.role) }
    }

    override suspend fun findUsers(ids: Collection<String>): Map<String, User> = guard(emptyMap()) {
        if (ids.isEmpty()) return@guard emptyMap()
        client.from("profiles").select { filter { isIn("id", ids.toList()) } }
            .decodeList<ProfileRow>()
            .associate { it.id to User(it.id, it.fullName, it.role) }
    }

    // ---------------------------------------------------------- audit

    /** Newest first; coordinators and reviewers only (RLS). */
    override suspend fun auditLog(): List<AuditEntry> = guard(emptyList()) {
        client.from("audit_log").select {
            order("created_at", Order.DESCENDING)
            limit(500)
        }.decodeList<AuditRow>().map {
            AuditEntry(it.id, it.actorId, it.action, it.requestId, millis(it.createdAt), it.details)
        }
    }

    // request_activity() decides what each caller sees (names for staff, roles for the resident)
    override suspend fun activityFor(requestId: Long): List<ActivityEntry> = guard(emptyList()) {
        client.postgrest.rpc("request_activity", buildJsonObject { put("p_request_id", requestId) })
            .decodeList<ActivityRow>()
            .map { ActivityEntry(it.action, millis(it.createdAt), it.actor, it.details) }
    }

    override suspend fun myUpdates(): List<ResidentUpdate> = guard(emptyList()) {
        client.postgrest.rpc("my_updates").decodeList<UpdateRow>().map {
            ResidentUpdate(it.id, it.requestId, it.title, it.action, millis(it.createdAt), it.actor, it.isNew)
        }
    }

    override suspend fun markUpdatesSeen(ids: List<Long>): Boolean = guard(false) {
        client.postgrest.rpc("mark_updates_seen", buildJsonObject { put("p_ids", JsonArray(ids.map(::JsonPrimitive))) })
        true
    }

    override suspend fun workload(): List<WorkerLoad> = guard(emptyList()) {
        client.postgrest.rpc("worker_workload").decodeList<WorkloadRow>().map {
            WorkerLoad(it.workerId, it.fullName, it.openVisits, it.overdue, it.highPriority, it.awaitingReview, it.completed30d)
        }
    }
}
