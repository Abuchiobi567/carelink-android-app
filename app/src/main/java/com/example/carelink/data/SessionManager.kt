package com.example.carelink.data

import android.content.Context
import android.content.SharedPreferences
import com.example.carelink.data.auth.SignedInUser
import com.example.carelink.domain.Actor

// keeps the logged-in user and theme choice between app launches
class SessionManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // a cache for the screens; the role is re-read from the server on every launch
    fun saveSession(user: SignedInUser) {
        prefs.edit()
            .putString(KEY_USER_ID, user.id)
            .putString(KEY_USER_ROLE, user.role)
            .putString(KEY_USER_NAME, user.name)
            .putString(KEY_USER_EMAIL, user.email)
            .putBoolean(KEY_IS_LOGGED_IN, true)
            .apply()
    }

    // sign-out: drop session keys but keep the theme choice
    fun clearSession() {
        prefs.edit()
            .remove(KEY_USER_ID)
            .remove(KEY_USER_ROLE)
            .remove(KEY_USER_NAME)
            .remove(KEY_USER_EMAIL)
            .remove(KEY_IS_LOGGED_IN)
            .apply()
    }

    fun isLoggedIn(): Boolean = prefs.getBoolean(KEY_IS_LOGGED_IN, false)

    fun getUserId(): String = runCatching { prefs.getString(KEY_USER_ID, "") }.getOrNull().orEmpty()

    fun getUserRole(): String = prefs.getString(KEY_USER_ROLE, "") ?: ""

    fun getUserName(): String = prefs.getString(KEY_USER_NAME, "") ?: ""

    fun getUserEmail(): String = prefs.getString(KEY_USER_EMAIL, "") ?: ""

    /** The signed-in person, for deciding which actions a screen offers. */
    fun currentActor(): Actor = Actor(getUserId(), getUserRole())

    fun setDarkMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_MODE, enabled).apply()
    }

    // wipes the override so the app falls back to "follow system theme"
    fun clearThemeOverride() {
        prefs.edit().remove(KEY_DARK_MODE).apply()
    }

    // null = follow system theme
    fun getDarkModeOverride(): Boolean? {
        return if (prefs.contains(KEY_DARK_MODE)) {
            prefs.getBoolean(KEY_DARK_MODE, false)
        } else null
    }

    companion object {
        const val PREFS_NAME = "carelink_prefs"
        const val KEY_USER_ID = "user_id"
        const val KEY_USER_ROLE = "user_role"
        const val KEY_USER_NAME = "user_name"
        const val KEY_USER_EMAIL = "user_email"
        const val KEY_IS_LOGGED_IN = "is_logged_in"
        const val KEY_DARK_MODE = "dark_mode"
    }
}