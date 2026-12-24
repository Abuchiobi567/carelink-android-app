package com.example.carelink.nav

// every navigation route the NavHost knows about. having them here means
// autocomplete works and we can't accidentally typo a route name.
object Routes {
    // checks who is signed in (and their current role) before showing anything
    const val STARTUP = "startup"
    const val LOGIN = "login"
    const val REGISTER = "register"

    const val RESIDENT_HOME = "resident_home"
    const val UPDATES = "updates"
    // "submit_request/{requestId}"; NEW_DRAFT opens an empty form that is only
    // created on the server when it is first saved or submitted (G9)
    const val SUBMIT_REQUEST = "submit_request/{requestId}"
    const val NEW_DRAFT = -1L
    fun submitRequest(requestId: Long) = "submit_request/$requestId"
    const val REQUEST_DETAIL = "request_detail/{requestId}"
    fun requestDetail(requestId: Long) = "request_detail/$requestId"

    const val COORDINATOR_INBOX = "coordinator_inbox"
    const val ASSIGN_TASK = "assign_task/{requestId}"
    fun assignTask(requestId: Long) = "assign_task/$requestId"

    const val MY_VISITS = "my_visits"
    const val COMPLETE_VISIT = "complete_visit/{requestId}"
    fun completeVisit(requestId: Long) = "complete_visit/$requestId"

    const val REVIEW_QUEUE = "review_queue"
    const val REVIEW_DETAIL = "review_detail/{requestId}"
    fun reviewDetail(requestId: Long) = "review_detail/$requestId"

    const val TEAM = "team"
    const val AUDIT_LOG = "audit_log"
    const val SETTINGS = "settings"
}