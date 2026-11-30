package com.example.carelink.data.remote

import io.github.jan.supabase.auth.exception.AuthErrorCode
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.auth.exception.AuthWeakPasswordException
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException

/** Plain-language messages for errors from Supabase. */
internal fun messageFor(e: Throwable): String = when (e) {
    is AuthWeakPasswordException -> "Choose a stronger password"
    is AuthRestException -> when (e.errorCode) {
        AuthErrorCode.InvalidCredentials -> "Invalid email or password"
        AuthErrorCode.EmailExists, AuthErrorCode.UserAlreadyExists ->
            "An account with that email already exists"
        else -> e.errorDescription.ifBlank { "Sign-in failed" }
    }
    is HttpRequestException -> "Can't reach CareLink's server. Check your connection and try again."
    // database errors carry the server's own reason, e.g. "deadline must be in the future"
    is RestException -> e.error.replaceFirstChar { it.uppercase() }
    else -> "Something went wrong. Please try again."
}
