package com.nivak.player.data.ytmusic

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class YtMusicSession(
    val cookie: String = "",
    val dataSyncId: String? = null,
    val pageId: String? = null,
    val authUser: String? = null,
    val visitorData: String? = null,
    val clientVersion: String = "1.20250101.01.00",
    val accountName: String = "",
    val accountHandle: String = "",
    val accountAvatarUrl: String? = null
) {
    val isSignedIn: Boolean get() = cookie.isNotBlank() && YtMusicAuthStore.hasApiSid(cookie)
}

/**
 * Optional Google / YouTube Music session store (modelled directly after BitChord's `AuthStore`
 * and `Innertube` SAPISIDHASH signing). Nothing is mandatory — NivakPlayer works anonymously too.
 */
@Singleton
class YtMusicAuthStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val file: File by lazy { File(context.filesDir, "ytmusic_auth.json") }
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val loadLock = Any()
    @Volatile
    private var loadedFromDisk = false

    private val _session = MutableStateFlow(YtMusicSession())
    val session: StateFlow<YtMusicSession> = _session.asStateFlow()

    init {
        ioScope.launch { ensureLoadedSync() }
    }

    @Suppress("SENSELESS_COMPARISON")
    private fun ensureLoadedSync() {
        val lock = loadLock ?: return
        if (loadedFromDisk) return
        synchronized(lock) {
            if (!loadedFromDisk) {
                val diskSession = runCatching { load() }.getOrDefault(YtMusicSession())
                if (diskSession.cookie.isNotBlank() && _session.value.cookie.isBlank()) {
                    _session.value = diskSession
                }
                loadedFromDisk = true
            }
        }
    }

    fun currentSession(): YtMusicSession {
        ensureLoadedSync()
        return _session.value
    }

    fun saveSession(session: YtMusicSession) {
        loadedFromDisk = true
        _session.value = session
        runCatching {
            val obj = JSONObject()
                .put("cookie", session.cookie)
                .put("dataSyncId", session.dataSyncId ?: "")
                .put("pageId", session.pageId ?: "")
                .put("authUser", session.authUser ?: "")
                .put("visitorData", session.visitorData ?: "")
                .put("clientVersion", session.clientVersion)
                .put("accountName", session.accountName)
                .put("accountHandle", session.accountHandle)
                .put("accountAvatarUrl", session.accountAvatarUrl ?: "")
            file.writeText(obj.toString(), Charsets.UTF_8)
        }
    }

    fun updateAccountDetails(name: String, handle: String, avatarUrl: String?) {
        ensureLoadedSync()
        val current = _session.value
        if (!current.isSignedIn) return
        saveSession(
            current.copy(
                accountName = name.ifBlank { current.accountName },
                accountHandle = handle.ifBlank { current.accountHandle },
                accountAvatarUrl = avatarUrl ?: current.accountAvatarUrl
            )
        )
    }

    fun signOut() {
        loadedFromDisk = true
        _session.value = YtMusicSession()
        runCatching { file.delete() }
    }

    fun authHeaders(): Map<String, String> {
        ensureLoadedSync()
        val s = _session.value
        if (!s.isSignedIn) return emptyMap()
        val sapisid = extractApiSid(s.cookie) ?: return emptyMap()
        val headers = linkedMapOf(
            "Cookie" to s.cookie,
            "Authorization" to sapisidHash(sapisid, MUSIC_ORIGIN),
            "Origin" to MUSIC_ORIGIN,
            "Referer" to "$MUSIC_ORIGIN/",
            "X-Origin" to MUSIC_ORIGIN,
            "X-Goog-AuthUser" to (s.authUser?.takeIf { it.isNotBlank() } ?: "0")
        )
        s.pageId?.takeIf { it.isNotBlank() }?.let { headers["X-Goog-PageId"] = it }
        s.visitorData?.takeIf { it.isNotBlank() }?.let { headers["X-Goog-Visitor-Id"] = it }
        return headers
    }

    private fun load(): YtMusicSession = runCatching {
        if (!file.exists() || file.length() == 0L) return@runCatching YtMusicSession()
        val obj = JSONObject(file.readText(Charsets.UTF_8))
        YtMusicSession(
            cookie = obj.optString("cookie"),
            dataSyncId = obj.optString("dataSyncId").takeIf { it.isNotBlank() },
            pageId = obj.optString("pageId").takeIf { it.isNotBlank() },
            authUser = obj.optString("authUser").takeIf { it.isNotBlank() },
            visitorData = obj.optString("visitorData").takeIf { it.isNotBlank() },
            clientVersion = obj.optString("clientVersion").ifBlank { "1.20250101.01.00" },
            accountName = obj.optString("accountName"),
            accountHandle = obj.optString("accountHandle"),
            accountAvatarUrl = obj.optString("accountAvatarUrl").takeIf { it.isNotBlank() }
        )
    }.getOrDefault(YtMusicSession())

    companion object {
        const val MUSIC_ORIGIN = "https://music.youtube.com"
        private val SAPISID_NAMES = listOf("SAPISID", "__Secure-3PAPISID", "__Secure-1PAPISID")

        fun hasApiSid(cookie: String): Boolean = extractApiSid(cookie) != null

        fun extractApiSid(cookie: String): String? {
            val jar = cookie.split(";")
                .mapNotNull { entry ->
                    val name = entry.substringBefore('=', "").trim()
                    val value = entry.substringAfter('=', "").trim()
                    if (name.isEmpty() || value.isEmpty()) null else name to value
                }
                .toMap()
            return SAPISID_NAMES.firstNotNullOfOrNull { jar[it] }
        }

        fun sapisidHash(sapisid: String, origin: String = MUSIC_ORIGIN): String {
            val timestamp = System.currentTimeMillis() / 1000L
            val digest = MessageDigest.getInstance("SHA-1")
                .digest("$timestamp $sapisid $origin".toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(Locale.ROOT, it) }
            return "SAPISIDHASH ${timestamp}_$digest"
        }
    }
}
