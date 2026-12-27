package com.nivak.player.data.canvas

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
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
 * Hardware-backed Android Keystore (AES-256-GCM) storage for Spotify's `sp_dc` cookie.
 *
 * Security invariants:
 * - Never writes plaintext `sp_dc` to SharedPreferences, DataStore, or files.
 * - Never logs `sp_dc` or exposes the decrypted value in UI state.
 * - Decrypted only on demand right before making an authenticated `*.spotify.com` request.
 */
@Singleton
class SpotifyCredentialStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    private val lock = Any()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _hasSpDcFlow = MutableStateFlow(false)
    val hasSpDcFlow: StateFlow<Boolean> = _hasSpDcFlow.asStateFlow()

    init {
        ioScope.launch {
            val present = checkStoredPresent()
            if (present) _hasSpDcFlow.value = true
        }
    }

    fun hasSpDc(): Boolean = _hasSpDcFlow.value

    fun saveSpDc(rawCookie: String): Boolean {
        val normalized = normalizeSpDcInput(rawCookie)
        if (normalized.isEmpty()) return false
        return synchronized(lock) {
            val key = getOrCreateKeystoreKey()
            val payload = encryptWithKey(normalized.toByteArray(Charsets.UTF_8), key)
            val encoded = Base64.encodeToString(payload, Base64.NO_WRAP)
            val committed = prefs.edit().putString(KEY_CIPHER_BLOB, encoded).commit()
            _hasSpDcFlow.value = committed && checkStoredPresent()
            committed
        }
    }

    fun readSpDc(): String? {
        return synchronized(lock) {
            val encoded = prefs.getString(KEY_CIPHER_BLOB, null) ?: return null
            val payload = runCatching { Base64.decode(encoded, Base64.NO_WRAP) }.getOrNull() ?: return null
            val key = getExistingKeystoreKey() ?: return null
            val plainBytes = runCatching { decryptWithKey(payload, key) }.getOrNull() ?: return null
            String(plainBytes, Charsets.UTF_8).takeIf { it.isNotBlank() }
        }
    }

    fun clearSpDc() {
        synchronized(lock) {
            prefs.edit().remove(KEY_CIPHER_BLOB).commit()
            _hasSpDcFlow.value = false
        }
    }

    private fun checkStoredPresent(): Boolean =
        runCatching { !prefs.getString(KEY_CIPHER_BLOB, null).isNullOrBlank() }.getOrDefault(false)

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

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "nivak_spotify_sp_dc_v1"
        private const val PREFS_NAME = "nivak_spotify_secure"
        private const val KEY_CIPHER_BLOB = "sp_dc_gcm_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val GCM_IV_LEN = 12

        internal fun normalizeSpDcInput(raw: String): String {
            var clean = raw.trim()
            if (clean.startsWith("sp_dc=", ignoreCase = true)) {
                clean = clean.substringAfter("sp_dc=").substringBefore(';')
            } else if (clean.contains("sp_dc=")) {
                clean = clean.substringAfter("sp_dc=").substringBefore(';')
            }
            return clean.trim().trim('"', '\'', ';')
        }

        internal fun encryptWithKey(plainBytes: ByteArray, key: SecretKey): ByteArray {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plainBytes)
            return ByteArray(1 + iv.size + encrypted.size).apply {
                this[0] = iv.size.toByte()
                System.arraycopy(iv, 0, this, 1, iv.size)
                System.arraycopy(encrypted, 0, this, 1 + iv.size, encrypted.size)
            }
        }

        internal fun decryptWithKey(blob: ByteArray, key: SecretKey): ByteArray {
            require(blob.size > 1 + GCM_IV_LEN) { "Corrupted encrypted payload" }
            val ivLen = blob[0].toInt() and 0xFF
            require(ivLen in 8..32 && blob.size > 1 + ivLen) { "Invalid IV length" }
            val iv = blob.copyOfRange(1, 1 + ivLen)
            val cipherText = blob.copyOfRange(1 + ivLen, blob.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            return cipher.doFinal(cipherText)
        }
    }
}
