package com.gymtrack.ultra.core.panel

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/** Szyfrowanie tokenu urządzenia. Interfejs, żeby logika była testowalna bez Androida. */
interface TokenCipher {
    fun encrypt(plain: String): String

    /** null, gdy nie da się odszyfrować (np. klucz zniknął po przywróceniu kopii na innym telefonie). */
    fun decrypt(stored: String): String?
}

/**
 * AES-256-GCM z kluczem w Android Keystore: klucz nie opuszcza telefonu (i nie trafia do kopii zapasowej),
 * więc zaszyfrowany token jest bezużyteczny poza tym urządzeniem.
 */
class KeystoreTokenCipher @Inject constructor() : TokenCipher {

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    override fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = cipher.iv
        val sealed = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return PREFIX + Base64.encodeToString(iv + sealed, Base64.NO_WRAP)
    }

    override fun decrypt(stored: String): String? = runCatching {
        require(stored.startsWith(PREFIX))
        val bytes = Base64.decode(stored.removePrefix(PREFIX), Base64.NO_WRAP)
        val iv = bytes.copyOfRange(0, IV_BYTES)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        String(cipher.doFinal(bytes.copyOfRange(IV_BYTES, bytes.size)), Charsets.UTF_8)
    }.getOrNull()

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "gymtrack_panel_token"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val PREFIX = "v1:"
        const val IV_BYTES = 12
    }
}

/**
 * Połączenie z Panelem: adres, zaszyfrowany token i stan ostatniej wysyłki.
 * Osobny plik DataStore (`panel_sync`), wyłączony z kopii zapasowej (res/xml: backup_rules, data_extraction_rules).
 */
@Singleton
class PanelStore @Inject constructor(
    @ApplicationContext context: Context,
    private val cipher: TokenCipher,
) {
    private val store: DataStore<Preferences> = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        produceFile = { context.preferencesDataStoreFile(FILE) },
    )

    private object Keys {
        val URL = stringPreferencesKey("base_url")
        val TOKEN = stringPreferencesKey("token_enc")
        val LAST_ATTEMPT = longPreferencesKey("last_attempt_at")
        val LAST_SUCCESS = longPreferencesKey("last_success_at")
        val LAST_RESULT = stringPreferencesKey("last_result")
        val LAST_MESSAGE = stringPreferencesKey("last_message")
    }

    private val data: Flow<Preferences> = store.data.catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }

    val status: Flow<PanelStatus> = data.map { p ->
        PanelStatus(
            baseUrl = p[Keys.URL],
            hasToken = p[Keys.TOKEN] != null,
            lastAttemptAt = p[Keys.LAST_ATTEMPT],
            lastSuccessAt = p[Keys.LAST_SUCCESS],
            lastResult = p[Keys.LAST_RESULT],
            lastMessage = p[Keys.LAST_MESSAGE],
        )
    }.distinctUntilChanged()

    /** Adres i odszyfrowany token — tylko do wysyłki. null, gdy połączenie nie jest skonfigurowane. */
    suspend fun credentials(): Pair<String, String>? {
        val p = data.first()
        val url = p[Keys.URL] ?: return null
        val token = p[Keys.TOKEN]?.let(cipher::decrypt) ?: return null
        return url to token
    }

    suspend fun isConfigured(): Boolean = status.first().isConfigured

    /** [token] = null zostawia zapisany token bez zmian (zmiana samego adresu). */
    suspend fun save(baseUrl: String, token: String?) {
        val encrypted = token?.let(cipher::encrypt)
        store.edit { p ->
            p[Keys.URL] = baseUrl
            if (encrypted != null) p[Keys.TOKEN] = encrypted
            p.remove(Keys.LAST_RESULT)
            p.remove(Keys.LAST_MESSAGE)
        }
    }

    suspend fun clear() {
        store.edit { it.clear() }
    }

    suspend fun record(result: PanelSendResult, at: Long) {
        store.edit { p ->
            p[Keys.LAST_ATTEMPT] = at
            when (result) {
                PanelSendResult.Ok -> {
                    p[Keys.LAST_SUCCESS] = at
                    p[Keys.LAST_RESULT] = "ok"
                    p.remove(Keys.LAST_MESSAGE)
                }
                is PanelSendResult.Rejected -> {
                    p[Keys.LAST_RESULT] = "rejected"
                    p[Keys.LAST_MESSAGE] = result.describe()
                }
                is PanelSendResult.Failed -> {
                    p[Keys.LAST_RESULT] = "failed"
                    p[Keys.LAST_MESSAGE] = result.describe()
                }
            }
        }
    }

    companion object {
        /** Nazwa pliku DataStore — ta sama musi być wykluczona w regułach kopii zapasowej. */
        const val FILE = "panel_sync"
    }
}
