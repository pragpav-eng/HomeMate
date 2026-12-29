package com.homemate.app.core.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class Session(
    val accessToken: String,
    val refreshToken: String,
    val familyName: String,
    /** Kept until the user confirms they have saved it. */
    val recoveryCode: String? = null,
)

/** Asked to join a family and waiting for an admin. */
@Serializable
data class PendingJoin(
    val requestToken: String,
    val familyName: String,
    val declined: Boolean = false,
    val code: String = "",
)

/** The signed-in session, saved encrypted with an Android Keystore key. */
@Singleton
class SessionStore @Inject constructor(@ApplicationContext context: Context) {
    private val preferences = context.getSharedPreferences("session", Context.MODE_PRIVATE)
    private val _session = MutableStateFlow<Session?>(read(ENTRY))
    val session: StateFlow<Session?> = _session.asStateFlow()

    private val _pending = MutableStateFlow<PendingJoin?>(read(PENDING))
    val pending: StateFlow<PendingJoin?> = _pending.asStateFlow()

    @Synchronized
    fun save(session: Session) {
        write(ENTRY, Json.encodeToString(session))
        savePending(null)
        _session.value = session
    }

    @Synchronized
    fun savePending(pending: PendingJoin?) {
        if (pending == null) {
            preferences.edit { remove(PENDING) }
        } else {
            write(PENDING, Json.encodeToString(pending))
        }
        _pending.value = pending
    }

    @Synchronized
    fun clear() {
        preferences.edit { remove(ENTRY) }
        _session.value = null
    }

    private fun write(entry: String, text: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val sealed = cipher.iv + cipher.doFinal(text.toByteArray())
        preferences.edit { putString(entry, Base64.encodeToString(sealed, Base64.NO_WRAP)) }
    }

    private inline fun <reified T> read(entry: String): T? {
        val stored = preferences.getString(entry, null) ?: return null
        return runCatching {
            val sealed = Base64.decode(stored, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION).apply {
                init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed, 0, IV_SIZE))
            }
            Json.decodeFromString<T>(
                String(cipher.doFinal(sealed, IV_SIZE, sealed.size - IV_SIZE)),
            )
        }.getOrNull() // unreadable means signed out
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getKey(ALIAS, null) as SecretKey?)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).run {
            init(
                KeyGenParameterSpec.Builder(
                    ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
            generateKey()
        }
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "homemate.session"
        const val ENTRY = "family-session"
        const val PENDING = "join-request"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
    }
}
