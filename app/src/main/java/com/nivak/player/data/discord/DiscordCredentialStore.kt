package com.nivak.player.data.discord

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
 * Hardware-backed Android Keystore (AES-256-GCM) credential store for the Discord user token.
 * Token is never logged, exposed to DataStore, or sent anywhere except *.discord.com.
 */
@Singleton
class DiscordCredentialStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    private val lock = Any()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _hasTokenFlow = MutableStateFlow(false)
    val hasTokenFlow: StateFlow<Boolean> = _hasTokenFlow.asStateFlow()

    init {
        ioScope.launch {
            _hasTokenFlow.value = !prefs.getString(KEY_TOKEN_BLOB, null).isNullOrBlank()
        }
    }

    fun hasToken(): Boolean = _hasTokenFlow.value

    fun saveToken(rawToken: String): Boolean {
        val clean = normalizeTokenInput(rawToken)
        if (clean.isBlank()) return false
        return synchronized(lock) {
            val ok = runCatching {
                val key = getOrCreateKeystoreKey()
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, key)
                val iv = cipher.iv
                val encrypted = cipher.doFinal(clean.toByteArray(Charsets.UTF_8))
                val payload = ByteArray(1 + iv.size + encrypted.size).apply {
                    this[0] = iv.size.toByte()
                    System.arraycopy(iv, 0, this, 1, iv.size)
                    System.arraycopy(encrypted, 0, this, 1 + iv.size, encrypted.size)
                }
                prefs.edit().putString(KEY_TOKEN_BLOB, Base64.encodeToString(payload, Base64.NO_WRAP)).commit()
            }.getOrDefault(false)
            _hasTokenFlow.value = ok && !prefs.getString(KEY_TOKEN_BLOB, null).isNullOrBlank()
            ok
        }
    }

    fun readToken(): String? = synchronized(lock) {
        runCatching {
            val encoded = prefs.getString(KEY_TOKEN_BLOB, null) ?: return null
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
    }

    fun clearToken() {
        synchronized(lock) {
            prefs.edit().remove(KEY_TOKEN_BLOB).commit()
            _hasTokenFlow.value = false
        }
    }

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
        private const val KEY_ALIAS = "nivak_discord_token_v1"
        private const val PREFS_NAME = "nivak_discord_secure"
        private const val KEY_TOKEN_BLOB = "discord_token_gcm_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val GCM_IV_LEN = 12

        internal fun normalizeTokenInput(raw: String): String =
            raw.trim().trim('"', '\'', ' ')

        internal fun isValidTokenShape(token: String): Boolean =
            token.length >= 50 &&
                token.none { it.isWhitespace() } &&
                token.count { it == '.' } == 2
    }
}
