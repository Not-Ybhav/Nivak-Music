package com.nivak.player.data.canvas

import android.content.Context
import com.nivak.player.data.preferences.SettingsDataStore
import com.nivak.player.data.repository.SpotifySavedPlaylistRecord
import com.nivak.player.data.ytmusic.YtMusicClient
import com.nivak.player.data.ytmusic.YtMusicItem
import com.nivak.player.data.ytmusic.YtMusicItemKind
import com.nivak.player.ui.components.AnimatedArtworkRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class SpotifyCanvasAuthUiState(
    val hasCookie: Boolean = false,
    val loginExpired: Boolean = false
)

internal data class SpotifyCanvasCacheEntry(
    val found: Boolean,
    val canvasUrl: String? = null,
    val updatedAtMs: Long
)

/**
 * Coordinates Spotify Canvas resolution with strict opt-in + encryption + cache semantics:
 * - Zero Spotify network calls occur while `spotifyCanvasDisabled == true` or `sp_dc` is absent.
 * - Caches both Canvas URLs (7d) and misses (`NOT_FOUND`, 24h) on disk.
 * - Surfaces `"Login expired"` without wiping the user's UI state until they re-save or remove `sp_dc`.
 */
@Singleton
class SpotifyCanvasRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val credentialStore: SpotifyCredentialStore,
    private val settingsDataStore: SettingsDataStore
) {
    private val client = SpotifyCanvasClient()
    private val lock = Any()
    private val cacheFile: File by lazy { File(context.cacheDir, "spotify_canvas_v1.json") }
    private var diskLoaded = false
    private val memoryEntries = LinkedHashMap<String, SpotifyCanvasCacheEntry>(96, 0.75f, true)

    private val _loginExpired = MutableStateFlow(false)
    val loginExpired: StateFlow<Boolean> = _loginExpired.asStateFlow()

    val hasCookieFlow: StateFlow<Boolean> = credentialStore.hasSpDcFlow

    val authUiState = combine(credentialStore.hasSpDcFlow, _loginExpired) { hasCookie, expired ->
        SpotifyCanvasAuthUiState(hasCookie = hasCookie, loginExpired = hasCookie && expired)
    }

    init {
        SpotifyCanvasBridge.bind(this)
    }

    fun isReadyToQuerySync(): Boolean {
        return credentialStore.hasSpDc() && !_loginExpired.value
    }

    fun saveSpDcCookie(rawCookie: String): Boolean {
        val saved = credentialStore.saveSpDc(rawCookie)
        if (saved) {
            _loginExpired.value = false
            client.invalidateSession()
            clearNegativeCache()
        }
        return saved
    }

    fun removeSpDcCookie() {
        credentialStore.clearSpDc()
        _loginExpired.value = false
        client.invalidateSession()
        clearAllCache()
    }

    suspend fun resolveCanvasVideoUrl(
        artist: String,
        title: String,
        album: String?,
        durationMs: Long = 0L,
        allowRemoteFetch: Boolean = true
    ): String? {
        val st = settingsDataStore.settings.first()
        if (st.spotifyCanvasDisabled || !credentialStore.hasSpDc()) {
            return null
        }

        val cleanArtist = AnimatedArtworkRepository.extractPrimaryArtist(artist)
        val cleanTitle = AnimatedArtworkRepository.stripTitleNoise(title)
        val cleanAlbum = AnimatedArtworkRepository.stripTitleNoise(album.orEmpty())
            .takeIf { AnimatedArtworkRepository.isMeaningfulAlbum(it) }
            .orEmpty()
        if (cleanTitle.isBlank()) return null

        val key = buildCacheKey(cleanArtist, cleanTitle, cleanAlbum)
        getCachedEntry(key)?.let { cached ->
            return if (cached.found) cached.canvasUrl else null
        }

        if (!allowRemoteFetch || _loginExpired.value) return null

        val spDc = credentialStore.readSpDc() ?: return null
        return withContext(Dispatchers.IO) {
            val res = client.resolveCanvasForSong(
                spDcCookie = spDc,
                title = title,
                artist = artist,
                album = album,
                durationMs = durationMs
            )
            when (res.status) {
                SpotifyCanvasLookupStatus.FOUND -> {
                    _loginExpired.value = false
                    putCacheEntry(
                        key,
                        SpotifyCanvasCacheEntry(
                            found = true,
                            canvasUrl = res.canvasUrl,
                            updatedAtMs = System.currentTimeMillis()
                        )
                    )
                    res.canvasUrl
                }
                SpotifyCanvasLookupStatus.NOT_FOUND -> {
                    _loginExpired.value = false
                    putCacheEntry(
                        key,
                        SpotifyCanvasCacheEntry(
                            found = false,
                            canvasUrl = null,
                            updatedAtMs = System.currentTimeMillis()
                        )
                    )
                    null
                }
                SpotifyCanvasLookupStatus.EXPIRED -> {
                    _loginExpired.value = true
                    null
                }
                SpotifyCanvasLookupStatus.ERROR -> {
                    // Transient error: do not cache NOT_FOUND
                    null
                }
            }
        }
    }

    private fun getCachedEntry(key: String, nowMs: Long = System.currentTimeMillis()): SpotifyCanvasCacheEntry? {
        synchronized(lock) {
            ensureLoadedLocked()
            val entry = memoryEntries[key] ?: return null
            val ttl = if (entry.found) HIT_TTL_MS else NOT_FOUND_TTL_MS
            if (nowMs - entry.updatedAtMs > ttl) {
                memoryEntries.remove(key)
                return null
            }
            return entry
        }
    }

    private fun putCacheEntry(key: String, entry: SpotifyCanvasCacheEntry) {
        synchronized(lock) {
            ensureLoadedLocked()
            memoryEntries[key] = entry
            if (memoryEntries.size > DISK_CACHE_MAX_ENTRIES) {
                val it = memoryEntries.entries.iterator()
                if (it.hasNext()) {
                    it.next()
                    it.remove()
                }
            }
            saveDiskLocked()
        }
    }

    private fun clearNegativeCache() {
        synchronized(lock) {
            ensureLoadedLocked()
            val changed = memoryEntries.entries.removeIf { !it.value.found }
            if (changed) saveDiskLocked()
        }
    }

    private fun clearAllCache() {
        synchronized(lock) {
            memoryEntries.clear()
            diskLoaded = true
            runCatching { cacheFile.delete() }
        }
    }

    private fun ensureLoadedLocked() {
        if (diskLoaded) return
        diskLoaded = true
        if (!cacheFile.exists()) return
        runCatching {
            val root = JSONObject(cacheFile.readText(Charsets.UTF_8))
            val now = System.currentTimeMillis()
            val keys = root.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val obj = root.optJSONObject(k) ?: continue
                val found = obj.optBoolean("found", false)
                val ts = obj.optLong("updatedAtMs", 0L)
                val ttl = if (found) HIT_TTL_MS else NOT_FOUND_TTL_MS
                if (now - ts <= ttl) {
                    memoryEntries[k] = SpotifyCanvasCacheEntry(
                        found = found,
                        canvasUrl = obj.optString("canvasUrl").takeIf { it.isNotBlank() },
                        updatedAtMs = ts
                    )
                }
            }
        }
    }

    private fun saveDiskLocked() {
        runCatching {
            val root = JSONObject()
            memoryEntries.forEach { (k, v) ->
                root.put(k, JSONObject().apply {
                    put("found", v.found)
                    if (!v.canvasUrl.isNullOrBlank()) put("canvasUrl", v.canvasUrl)
                    put("updatedAtMs", v.updatedAtMs)
                })
            }
            cacheFile.writeText(root.toString(), Charsets.UTF_8)
        }
    }

    suspend fun fetchUserLibraryIfEnabled(): Pair<List<YtMusicItem>, List<SpotifySavedPlaylistRecord>>? =
        withContext(Dispatchers.IO) {
            val settings = settingsDataStore.settings.first()
            if (settings.spotifyCanvasDisabled) return@withContext null
            val spDc = credentialStore.readSpDc()?.takeIf { it.isNotBlank() } ?: return@withContext null
            runCatching {
                val (liked, playlists) = client.fetchUserLibrary(spDc)
                val ytLikes = liked.map { t ->
                    YtMusicItem(
                        id = "spotify:${t.trackId}",
                        title = t.title,
                        subtitle = t.artist,
                        artist = t.artist.ifBlank { "Unknown Artist" },
                        album = t.album,
                        artworkUrl = t.artworkUrl,
                        durationSec = (t.durationMs / 1000L).toInt(),
                        kind = YtMusicItemKind.SONG,
                        musicVideoType = YtMusicClient.MUSIC_VIDEO_TYPE_ATV
                    )
                }
                val plRecords = playlists.map { p ->
                    SpotifySavedPlaylistRecord(
                        id = "sp_${p.id}",
                        name = p.name,
                        ownerName = p.ownerName.ifBlank { "Spotify" },
                        trackCount = p.trackCount,
                        artworkUrl = p.artworkUrl
                    )
                }
                ytLikes to plRecords
            }.getOrNull()
        }

    companion object {
        private const val HIT_TTL_MS = 7L * 24 * 60 * 60 * 1000L
        private const val NOT_FOUND_TTL_MS = 24L * 60 * 60 * 1000L
        private const val DISK_CACHE_MAX_ENTRIES = 400

        internal fun buildCacheKey(artist: String, title: String, album: String): String =
            "sc::${AnimatedArtworkRepository.normalizeToken(artist)}::" +
                "${AnimatedArtworkRepository.normalizeToken(title)}::" +
                AnimatedArtworkRepository.normalizeToken(album)
    }
}

/**
 * Lightweight bridge allowing Compose artwork overlays to resolve cached/remote Spotify Canvases
 * through the Hilt-managed [SpotifyCanvasRepository] singleton without direct DI wiring in every layout.
 */
object SpotifyCanvasBridge {
    @Volatile
    private var repo: SpotifyCanvasRepository? = null

    fun bind(repository: SpotifyCanvasRepository) {
        repo = repository
    }

    suspend fun resolveCanvasVideoUrl(
        artist: String,
        title: String,
        album: String?,
        durationMs: Long = 0L,
        allowRemoteFetch: Boolean = true
    ): String? = repo?.resolveCanvasVideoUrl(
        artist = artist,
        title = title,
        album = album,
        durationMs = durationMs,
        allowRemoteFetch = allowRemoteFetch
    )
}
