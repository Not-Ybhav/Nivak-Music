package com.nivak.player.data.scrobbling

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.nivak.player.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Hardware-backed Android Keystore (AES-256-GCM) credential store for Last.fm:
 * - Encrypted session key (`sk`)
 * - Encrypted optional user-provided API key + secret when not baked via local.properties
 */
@Singleton
class LastFmCredentialStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    private val lock = Any()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _hasSessionFlow = MutableStateFlow(false)
    val hasSessionFlow: StateFlow<Boolean> = _hasSessionFlow.asStateFlow()

    private val _hasApiCredentialsFlow = MutableStateFlow(hasBuildConfigCredentials())
    val hasApiCredentialsFlow: StateFlow<Boolean> = _hasApiCredentialsFlow.asStateFlow()

    init {
        ioScope.launch {
            _hasSessionFlow.value = !prefs.getString(KEY_SESSION_BLOB, null).isNullOrBlank()
            _hasApiCredentialsFlow.value =
                hasBuildConfigCredentials() ||
                (!prefs.getString(KEY_API_KEY_BLOB, null).isNullOrBlank() &&
                    !prefs.getString(KEY_API_SECRET_BLOB, null).isNullOrBlank())
        }
    }

    fun hasSession(): Boolean = _hasSessionFlow.value

    fun hasApiCredentials(): Boolean =
        readApiCredentials() != null

    fun isBuildConfigProvided(): Boolean = hasBuildConfigCredentials()

    fun saveSessionKey(sessionKey: String): Boolean {
        val clean = sessionKey.trim()
        if (clean.isEmpty()) return false
        return synchronized(lock) {
            val ok = writeEncrypted(KEY_SESSION_BLOB, clean)
            _hasSessionFlow.value = ok && !prefs.getString(KEY_SESSION_BLOB, null).isNullOrBlank()
            ok
        }
    }

    fun readSessionKey(): String? = synchronized(lock) { readEncrypted(KEY_SESSION_BLOB) }

    fun clearSessionKey() {
        synchronized(lock) {
            prefs.edit().remove(KEY_SESSION_BLOB).commit()
            _hasSessionFlow.value = false
        }
    }

    fun saveCustomApiCredentials(apiKey: String, apiSecret: String): Boolean {
        val k = apiKey.trim()
        val s = apiSecret.trim()
        if (k.isEmpty() || s.isEmpty()) return false
        return synchronized(lock) {
            val ok1 = writeEncrypted(KEY_API_KEY_BLOB, k)
            val ok2 = writeEncrypted(KEY_API_SECRET_BLOB, s)
            _hasApiCredentialsFlow.value = ok1 && ok2
            ok1 && ok2
        }
    }

    fun clearCustomApiCredentials() {
        synchronized(lock) {
            prefs.edit()
                .remove(KEY_API_KEY_BLOB)
                .remove(KEY_API_SECRET_BLOB)
                .commit()
            _hasApiCredentialsFlow.value = hasBuildConfigCredentials()
        }
    }

    fun readApiCredentials(): Pair<String, String>? {
        val customKey = synchronized(lock) { readEncrypted(KEY_API_KEY_BLOB) }
        val customSecret = synchronized(lock) { readEncrypted(KEY_API_SECRET_BLOB) }
        if (!customKey.isNullOrBlank() && !customSecret.isNullOrBlank()) {
            return customKey to customSecret
        }
        val buildKey = BuildConfig.LASTFM_API_KEY.trim()
        val buildSecret = BuildConfig.LASTFM_SECRET.trim()
        return if (buildKey.isNotEmpty() && buildSecret.isNotEmpty()) {
            buildKey to buildSecret
        } else null
    }

    private fun writeEncrypted(prefKey: String, plain: String): Boolean = runCatching {
        val key = getOrCreateKeystoreKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val payload = ByteArray(1 + iv.size + encrypted.size).apply {
            this[0] = iv.size.toByte()
            System.arraycopy(iv, 0, this, 1, iv.size)
            System.arraycopy(encrypted, 0, this, 1 + iv.size, encrypted.size)
        }
        prefs.edit().putString(prefKey, Base64.encodeToString(payload, Base64.NO_WRAP)).commit()
    }.getOrDefault(false)

    private fun readEncrypted(prefKey: String): String? = runCatching {
        val encoded = prefs.getString(prefKey, null) ?: return null
        val blob = Base64.decode(encoded, Base64.NO_WRAP)
        if (blob.size <= 1 + GCM_IV_LEN) return null
        val ivLen = blob[0].toInt() and 0xFF
        if (ivLen !in 8..32 || blob.size <= 1 + ivLen) return null
        val key = getExistingKeystoreKey() ?: return null
        val iv = blob.copyOfRange(1, 1 + ivLen)
        val cipherText = blob.copyOfRange(1 + ivLen, blob.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        String(cipher.doFinal(cipherText), Charsets.UTF_8).takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun getExistingKeystoreKey(): SecretKey? = runCatching {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
    }.getOrNull()

    private fun getOrCreateKeystoreKey(): SecretKey {
        getExistingKeystoreKey()?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        gen.init(spec)
        return gen.generateKey()
    }

    private fun hasBuildConfigCredentials(): Boolean =
        BuildConfig.LASTFM_API_KEY.isNotBlank() && BuildConfig.LASTFM_SECRET.isNotBlank()

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "nivak_lastfm_gcm_v1"
        private const val PREFS_NAME = "nivak_lastfm_secure"
        private const val KEY_SESSION_BLOB = "lastfm_sk_v1"
        private const val KEY_API_KEY_BLOB = "lastfm_api_key_v1"
        private const val KEY_API_SECRET_BLOB = "lastfm_api_secret_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val GCM_IV_LEN = 12
    }
}
