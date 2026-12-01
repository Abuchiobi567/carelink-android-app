package com.example.carelink.ui.resident

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.carelink.data.CareLinkData
import com.example.carelink.data.models.ConcernCategory
import com.example.carelink.domain.Actor
import com.example.carelink.domain.RequestWorkflow
import com.example.carelink.domain.WorkflowAction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DraftForm(
    val title: String = "",
    val description: String = "",
    val category: String = ConcernCategory.ROUTINE,
    val address: String = "",
    val notes: String = "",
    val loaded: Boolean = false,
    /** Only the owner can edit, and only while it is still a draft. */
    val editable: Boolean = false,
    val busy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

/**
 * The resident's draft editor. Typed text lives here, not in the screen, so
 * rotating the phone no longer throws it away (gap G8).
 */
class SubmitRequestViewModel(
    private val data: CareLinkData,
    private val requestId: Long,
    private val actor: Actor,
) : ViewModel() {

    private val _form = MutableStateFlow(DraftForm())
    val form: StateFlow<DraftForm> = _form.asStateFlow()

    init {
        // loaded once: reloading on resume would overwrite what was typed
        viewModelScope.launch {
            val req = data.findById(requestId)
            _form.value = if (req == null) {
                DraftForm(loaded = true)
            } else {
                DraftForm(
                    title = req.title,
                    description = req.description,
                    category = req.category.ifBlank { ConcernCategory.ROUTINE },
                    address = req.address,
                    notes = req.notes,
                    loaded = true,
                    editable = RequestWorkflow.can(actor, req, WorkflowAction.SUBMIT),
                )
            }
        }
    }

    private fun edit(change: (DraftForm) -> DraftForm) =
        _form.update { change(it).copy(statusMessage = null, errorMessage = null) }

    fun setTitle(v: String) = edit { it.copy(title = v) }
    fun setDescription(v: String) = edit { it.copy(description = v) }
    fun setCategory(v: String) = edit { it.copy(category = v) }
    fun setAddress(v: String) = edit { it.copy(address = v) }
    fun setNotes(v: String) = edit { it.copy(notes = v) }

    fun save() = act { f ->
        val ok = persist(f)
        _form.update {
            if (ok) it.copy(statusMessage = "Draft saved") else it.copy(errorMessage = "Could not save draft")
        }
    }

    /** Saves the latest text, then submits; [onSubmitted] gets the title for the confirmation. */
    fun submit(onSubmitted: (String) -> Unit) {
        validateForSubmit(_form.value)?.let { msg -> return _form.update { it.copy(errorMessage = msg) } }
        act { f ->
            when {
                !persist(f) -> _form.update { it.copy(errorMessage = "Could not save your changes") }
                !data.submit(requestId) -> _form.update { it.copy(errorMessage = "Could not submit this request") }
                else -> onSubmitted(f.title)
            }
        }
    }

    fun delete(onDeleted: () -> Unit) = act {
        if (data.deleteDraft(requestId)) onDeleted()
        else _form.update { it.copy(errorMessage = "Could not delete this draft") }
    }

    private suspend fun persist(f: DraftForm) =
        data.updateDraft(requestId, f.title, f.description, f.category, f.address, f.notes)

    // one action at a time, so a double tap can't submit twice
    private fun act(block: suspend (DraftForm) -> Unit) {
        val f = _form.value
        if (f.busy || !f.editable) return
        _form.update { it.copy(busy = true, statusMessage = null, errorMessage = null) }
        viewModelScope.launch {
            try {
                block(f)
            } finally {
                _form.update { it.copy(busy = false) }
            }
        }
    }

    companion object {
        /** null when the draft can be submitted, else what's missing. */
        fun validateForSubmit(f: DraftForm): String? = when {
            f.title.isBlank() -> "Please add a title"
            f.description.isBlank() -> "Please describe the concern"
            f.address.isBlank() -> "Please add the resident's address"
            else -> null
        }
    }
}
