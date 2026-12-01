package com.example.carelink.data.remote

import android.content.Context
import com.example.carelink.BuildConfig
import com.example.carelink.data.auth.EncryptedSessionManager
import com.example.carelink.domain.WorkflowAction
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * The app's single Supabase client. The URL and publishable key come from
 * local.properties via BuildConfig (see app/build.gradle.kts), so no project
 * keys live in git. Until they're set, [isConfigured] is false and the app
 * shows a setup message instead.
 */
object SupabaseProvider {

    private lateinit var appContext: Context

    /** Called once from CareLinkApplication.onCreate, before [client] is used. */
    fun init(context: Context) {
        appContext = context.applicationContext
    }

    val isConfigured: Boolean =
        BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_PUBLISHABLE_KEY.isNotBlank()

    val client: SupabaseClient by lazy {
        check(isConfigured) { "Set supabase.url and supabase.publishableKey in local.properties" }
        createSupabaseClient(
            supabaseUrl = BuildConfig.SUPABASE_URL,
            supabaseKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY
        ) {
            install(Auth) {
                // tokens are stored encrypted, not as plain JSON (G11)
                sessionManager = EncryptedSessionManager(appContext)
            }
            install(Postgrest)
        }
    }
}

/**
 * Every status change goes through the server's transition_request() function,
 * which re-checks the caller's role and ownership and writes the status, any
 * visit or review row, and the audit entry in one transaction.
 */
class RemoteWorkflow(private val client: SupabaseClient = SupabaseProvider.client) {

    suspend fun transition(requestId: Long, action: WorkflowAction, params: JsonObject = JsonObject(emptyMap())) {
        client.postgrest.rpc(
            function = "transition_request",
            parameters = buildJsonObject {
                put("p_request_id", requestId)
                put("p_action", action.name)
                put("p_params", params)
            }
        )
    }
}
