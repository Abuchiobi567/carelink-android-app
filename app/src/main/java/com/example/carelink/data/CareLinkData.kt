package com.example.carelink.data

import com.example.carelink.data.models.ActivityEntry
import com.example.carelink.data.models.AuditEntry
import com.example.carelink.data.models.ResidentUpdate
import com.example.carelink.data.models.Review
import com.example.carelink.data.models.User
import com.example.carelink.data.models.Visit
import com.example.carelink.data.models.WelfareRequest
import com.example.carelink.data.models.WorkerLoad

/**
 * What the ViewModels need from the backend. [com.example.carelink.data.remote.CareLinkRepository]
 * implements it against Supabase; unit tests use a fake.
 *
 * Calls never throw: on failure they return null / false / an empty list, and
 * the repository reports the reason separately (shown in a snackbar).
 */
interface CareLinkData {
    suspend fun findById(requestId: Long): WelfareRequest?
    suspend fun findMine(): List<WelfareRequest>
    suspend fun findInbox(statusFilter: String?, priorityFilter: String?): List<WelfareRequest>
    suspend fun findMyVisits(): List<WelfareRequest>
    suspend fun findReviewQueue(): List<WelfareRequest>

    /** Creates a draft holding these fields; its id, or null on failure. */
    suspend fun createDraft(
        title: String, description: String, category: String, address: String, notes: String,
    ): Long?
    suspend fun updateDraft(
        requestId: Long, title: String, description: String, category: String,
        address: String, notes: String,
    ): Boolean
    suspend fun deleteDraft(requestId: Long): Boolean
    suspend fun setGroupTag(requestId: Long, groupTag: String): Boolean

    suspend fun submit(requestId: Long): Boolean
    suspend fun startReview(requestId: Long): Boolean
    suspend fun assign(
        requestId: Long, currentStatus: String, workerId: String, priority: String,
        deadlineMillis: Long, internalNotes: String,
    ): Boolean
    suspend fun completeVisit(requestId: Long, outcomeNotes: String, startedAtMillis: Long?): Boolean
    suspend fun verify(requestId: Long, residentSummary: String): Boolean
    suspend fun escalate(
        requestId: Long, reason: String, notes: String, newPriority: String, residentSummary: String,
    ): Boolean
    suspend fun close(requestId: Long, reason: String, residentSummary: String): Boolean

    suspend fun latestVisit(requestId: Long): Visit?
    suspend fun reviewsFor(requestId: Long): List<Review>
    suspend fun findWorkers(): List<User>
    suspend fun findUsers(ids: Collection<String>): Map<String, User>
    suspend fun auditLog(): List<AuditEntry>

    /** One request's history, oldest first, trimmed to what the caller may see. */
    suspend fun activityFor(requestId: Long): List<ActivityEntry>

    /** What staff have done across the signed-in resident's requests, newest first. */
    suspend fun myUpdates(): List<ResidentUpdate>
    suspend fun markUpdatesSeen(ids: List<Long>): Boolean

    /** Every support worker's load, busiest first (coordinators and reviewers only). */
    suspend fun workload(): List<WorkerLoad>
}
