package com.example.carelink.data.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import io.github.jan.supabase.auth.SessionManager
import io.github.jan.supabase.auth.exception.NoSessionFoundException
import io.github.jan.supabase.auth.user.UserSession
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Keeps the Supabase sign-in session (access and refresh tokens) encrypted on
 * the phone (gap G11). The AES key lives in the Android Keystore, so it can't
 * be read out of the app's files, and it never leaves the device: a copied or
 * backed-up prefs file can't be decrypted elsewhere.
 *
 * supabase-kt's default manager stores the tokens as plain JSON.
 */
class EncryptedSessionManager(context: Context) : SessionManager {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    init {
        dropPlainTextSessions(context)
    }

    override suspend fun saveSession(session: UserSession) {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val sealed = cipher.iv + cipher.doFinal(json.encodeToString(session).toByteArray())
        prefs.edit { putString(KEY_SESSION, Base64.encodeToString(sealed, Base64.NO_WRAP)) }
    }

    /** supabase-kt treats NoSessionFoundException as "signed out". */
    override suspend fun loadSession(): UserSession {
        val stored = prefs.getString(KEY_SESSION, null)
        if (stored == null) throw NoSessionFoundException()
        return try {
            val sealed = Base64.decode(stored, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION).apply {
                init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, sealed, 0, IV_BYTES))
            }
            json.decodeFromString<UserSession>(String(cipher.doFinal(sealed, IV_BYTES, sealed.size - IV_BYTES)))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // key gone (e.g. app data restored to a new phone) or data tampered with: sign in again
            deleteSession()
            throw NoSessionFoundException()
        }
    }

    override suspend fun deleteSession() {
        prefs.edit { remove(KEY_SESSION) }
    }

    /**
     * Builds before this one let supabase-kt keep the session as plain JSON in
     * the default prefs file, under "sb-<host>-session". Remove any left behind.
     */
    private fun dropPlainTextSessions(context: Context) {
        val legacy = context.getSharedPreferences("${context.packageName}_preferences", Context.MODE_PRIVATE)
        val stale = legacy.all.keys.filter { it.startsWith("sb-") && it.endsWith("-session") }
        if (stale.isNotEmpty()) legacy.edit { stale.forEach(::remove) }
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply {
            init(
                KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
        }.generateKey()
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "carelink_session_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
        const val PREFS = "carelink_auth"
        const val KEY_SESSION = "session"
    }
}
