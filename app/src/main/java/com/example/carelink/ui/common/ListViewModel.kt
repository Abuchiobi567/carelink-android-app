package com.example.carelink.ui.common

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ListState<T>(
    val items: List<T> = emptyList(),
    /** True until the first load finishes, so screens can show a spinner, not "nothing here". */
    val loading: Boolean = true,
    /** A pull-to-refresh is running. */
    val refreshing: Boolean = false,
)

/**
 * Holds a list a screen shows. It lives as long as the screen's back-stack
 * entry, so the list survives rotation, and [refresh] runs whenever the screen
 * comes back into view, so it is never stale (replaces the old Refresh buttons).
 */
open class ListViewModel<T>(private val load: suspend () -> List<T>) : ViewModel() {

    private val _state = MutableStateFlow(ListState<T>())
    val state: StateFlow<ListState<T>> = _state.asStateFlow()

    private var job: Job? = null

    /** [pulled] = the user pulled to refresh, so show the pull indicator. Returns the running load. */
    fun refresh(pulled: Boolean = false): Job {
        job?.takeIf { it.isActive }?.let { return it }
        return viewModelScope.launch {
            if (pulled) _state.update { it.copy(refreshing = true) }
            val items = load()
            _state.value = ListState(items = items, loading = false, refreshing = false)
        }.also { job = it }
    }
}
