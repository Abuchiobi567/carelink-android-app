package com.example.carelink.testing

import com.example.carelink.data.CareLinkData
import com.example.carelink.data.models.ActivityEntry
import com.example.carelink.data.models.AuditEntry
import com.example.carelink.data.models.ResidentUpdate
import com.example.carelink.data.models.Review
import com.example.carelink.data.models.User
import com.example.carelink.data.models.Visit
import com.example.carelink.data.models.WelfareRequest
import com.example.carelink.data.models.WorkerLoad

/** In-memory backend for ViewModel tests; records every write. */
class FakeCareLinkData : CareLinkData {
    val requests = mutableMapOf<Long, WelfareRequest>()
    var workers = listOf<User>()
    var nextDraftId = 100L
    var succeed = true

    /** Every write, in order, e.g. "assign 7 ESCALATED worker-1". */
    val calls = mutableListOf<String>()
    val inboxQueries = mutableListOf<Pair<String?, String?>>()

    override suspend fun findById(requestId: Long) = requests[requestId]
    override suspend fun findMine() = requests.values.toList()
    override suspend fun findInbox(statusFilter: String?, priorityFilter: String?): List<WelfareRequest> {
        inboxQueries += statusFilter to priorityFilter
        return requests.values.filter {
            (statusFilter == null || it.status == statusFilter) && (priorityFilter == null || it.priority == priorityFilter)
        }
    }
    override suspend fun findMyVisits() = requests.values.toList()
    override suspend fun findReviewQueue() = requests.values.toList()

    override suspend fun createDraft(
        title: String, description: String, category: String, address: String, notes: String,
    ): Long? {
        calls += "createDraft $title"
        return if (succeed) nextDraftId else null
    }
    override suspend fun updateDraft(
        requestId: Long, title: String, description: String, category: String, address: String, notes: String,
    ): Boolean = record("updateDraft $requestId $title")
    override suspend fun deleteDraft(requestId: Long) = record("deleteDraft $requestId")
    override suspend fun setGroupTag(requestId: Long, groupTag: String) = record("setGroupTag $requestId $groupTag")

    override suspend fun submit(requestId: Long) = record("submit $requestId")
    override suspend fun startReview(requestId: Long) = record("startReview $requestId")
    override suspend fun assign(
        requestId: Long, currentStatus: String, workerId: String, priority: String,
        deadlineMillis: Long, internalNotes: String,
    ) = record("assign $requestId $currentStatus $workerId $priority $deadlineMillis")
    override suspend fun completeVisit(requestId: Long, outcomeNotes: String, startedAtMillis: Long?) =
        record("completeVisit $requestId $outcomeNotes $startedAtMillis")
    override suspend fun verify(requestId: Long, residentSummary: String) = record("verify $requestId $residentSummary")
    override suspend fun escalate(
        requestId: Long, reason: String, notes: String, newPriority: String, residentSummary: String,
    ) = record("escalate $requestId $reason $newPriority")
    override suspend fun close(requestId: Long, reason: String, residentSummary: String) =
        record("close $requestId $reason")

    override suspend fun latestVisit(requestId: Long): Visit? = null
    override suspend fun reviewsFor(requestId: Long): List<Review> = emptyList()
    override suspend fun findWorkers() = workers
    override suspend fun findUsers(ids: Collection<String>): Map<String, User> = emptyMap()
    override suspend fun auditLog(): List<AuditEntry> = emptyList()
    override suspend fun activityFor(requestId: Long): List<ActivityEntry> = emptyList()
    var updates = listOf<ResidentUpdate>()
    override suspend fun myUpdates(): List<ResidentUpdate> = updates
    override suspend fun markUpdatesSeen(ids: List<Long>) = record("markUpdatesSeen $ids")
    var loads = listOf<WorkerLoad>()
    override suspend fun workload(): List<WorkerLoad> = loads

    private fun record(call: String): Boolean {
        calls += call
        return succeed
    }
}

fun request(
    id: Long,
    status: String,
    residentId: String = "resident-1",
    workerId: String? = null,
    priority: String = "MEDIUM",
) = WelfareRequest(
    id = id, residentId = residentId, title = "Request $id", description = "d", category = "Routine check",
    address = "a", notes = "", status = status, priority = priority, assignedWorkerId = workerId,
    createdAt = 0, updatedAt = 0,
)
