package com.example.carelink

import android.app.Application
import com.example.carelink.data.SessionManager
import com.example.carelink.data.auth.AuthRepository
import com.example.carelink.data.auth.SupabaseAuthRepository
import com.example.carelink.data.remote.CareLinkRepository
import com.example.carelink.data.remote.SupabaseProvider
import com.example.carelink.util.NotificationsHelper

// owns the app-wide objects so screens don't have to build them themselves.
// registered in AndroidManifest under <application>.
class CareLinkApplication : Application() {

    lateinit var sessionManager: SessionManager
        private set

    // only usable when local.properties configures Supabase; MainActivity
    // shows a setup message instead of the app when it doesn't
    val authRepository: AuthRepository by lazy { SupabaseAuthRepository(SupabaseProvider.client) }
    val repository: CareLinkRepository by lazy { CareLinkRepository(SupabaseProvider.client) }

    override fun onCreate() {
        super.onCreate()
        sessionManager = SessionManager(applicationContext)
        SupabaseProvider.init(applicationContext)
        // earlier versions kept every request, visit and note in an
        // unencrypted on-device database; all data now lives in Supabase
        deleteDatabase(LEGACY_DATABASE)
        // notification channel - the lecture said to do this once at startup
        NotificationsHelper.createChannel(applicationContext)
    }

    private companion object {
        const val LEGACY_DATABASE = "carelink.db"
    }
}
