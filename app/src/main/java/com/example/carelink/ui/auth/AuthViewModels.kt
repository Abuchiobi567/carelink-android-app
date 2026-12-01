package com.example.carelink.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.carelink.data.auth.AuthRepository
import com.example.carelink.data.auth.AuthResult
import com.example.carelink.data.auth.SignedInUser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SignInForm(
    val email: String = "",
    val password: String = "",
    val busy: Boolean = false,
    val errorMessage: String? = null,
)

/**
 * The typed password lives only in memory here. The old screen kept it in
 * rememberSaveable, i.e. in the saved-state bundle Android can write to disk.
 */
class LoginViewModel(private val auth: AuthRepository) : ViewModel() {

    private val _form = MutableStateFlow(SignInForm())
    val form: StateFlow<SignInForm> = _form.asStateFlow()

    fun setEmail(v: String) = _form.update { it.copy(email = v, errorMessage = null) }
    fun setPassword(v: String) = _form.update { it.copy(password = v, errorMessage = null) }

    fun signIn(onSignedIn: (SignedInUser) -> Unit) {
        val f = _form.value
        if (f.busy) return
        if (f.email.isBlank() || f.password.isBlank()) {
            return _form.update { it.copy(errorMessage = "Please enter your email and password") }
        }
        _form.update { it.copy(busy = true, errorMessage = null) }
        viewModelScope.launch {
            when (val result = auth.signIn(f.email, f.password)) {
                is AuthResult.Failure -> _form.update { it.copy(busy = false, errorMessage = result.message) }
                is AuthResult.Success -> {
                    _form.update { it.copy(busy = false, password = "") }
                    onSignedIn(result.user)
                }
            }
        }
    }
}

data class RegisterForm(
    val name: String = "",
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val busy: Boolean = false,
    val errorMessage: String? = null,
)

class RegisterViewModel(private val auth: AuthRepository) : ViewModel() {

    private val _form = MutableStateFlow(RegisterForm())
    val form: StateFlow<RegisterForm> = _form.asStateFlow()

    fun setName(v: String) = _form.update { it.copy(name = v, errorMessage = null) }
    fun setEmail(v: String) = _form.update { it.copy(email = v, errorMessage = null) }
    fun setPassword(v: String) = _form.update { it.copy(password = v, errorMessage = null) }
    fun setConfirmPassword(v: String) = _form.update { it.copy(confirmPassword = v, errorMessage = null) }

    fun register(onRegistered: (SignedInUser) -> Unit) {
        val f = _form.value
        if (f.busy) return
        validate(f)?.let { msg -> return _form.update { it.copy(errorMessage = msg) } }
        _form.update { it.copy(busy = true, errorMessage = null) }
        viewModelScope.launch {
            when (val result = auth.register(f.name, f.email, f.password)) {
                is AuthResult.Failure -> _form.update { it.copy(busy = false, errorMessage = result.message) }
                is AuthResult.Success -> {
                    _form.update { it.copy(busy = false, password = "", confirmPassword = "") }
                    onRegistered(result.user)
                }
            }
        }
    }

    companion object {
        /** null when the input is fine, else the message to show. */
        fun validate(f: RegisterForm): String? = when {
            f.name.isBlank() || f.email.isBlank() || f.password.isBlank() || f.confirmPassword.isBlank() ->
                "Please fill in all fields"
            !f.email.contains("@") || !f.email.contains(".") -> "Please enter a valid email"
            // same rule as the server (supabase/config.jsonc, G10), so it fails fast here
            f.password.length < 8 -> "Password must be at least 8 characters"
            f.password.none { it.isLetter() } || f.password.none { it.isDigit() } ->
                "Password must include letters and numbers"
            f.password != f.confirmPassword -> "Passwords do not match"
            else -> null
        }
    }
}
