package com.example.carelink.data.models

/** How much one support worker has on, from the server's worker_workload(). */
data class WorkerLoad(
    val workerId: String,
    val name: String,
    /** Assigned and not yet visited. */
    val openVisits: Int,
    /** Open visits past their deadline. */
    val overdue: Int,
    /** Open visits marked HIGH priority. */
    val highPriority: Int,
    /** Visits done, waiting for a safeguarding reviewer. */
    val awaitingReview: Int,
    /** Visits completed in the last 30 days. */
    val completedLast30Days: Int,
)
