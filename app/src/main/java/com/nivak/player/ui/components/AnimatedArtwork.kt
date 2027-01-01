package com.nivak.player.ui.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.PowerManager
import android.view.TextureView
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultAllocator
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Collections

data class ArtistMotionArtwork(
    val videoUrl: String?,
    val logoUrl: String? = null,
    val bgColorHex: String? = null
)

data class SongMotionArtwork(
    val squareVideoUrl: String? = null,
    val tallVideoUrl: String? = null,
    val bgColorHex: String? = null
) {
    fun bestFor(preferTall: Boolean): String? =
        if (preferTall) (tallVideoUrl ?: squareVideoUrl) else (squareVideoUrl ?: tallVideoUrl)
}

@Stable
data class MotionCanvasPolicy(
    val allowMobileData: Boolean = false,
    val isVisible: Boolean = true,
    val spotifyEnabled: Boolean = false,
    val prioritizeSpotify: Boolean = false,
    val forceOriginalThumbnail: Boolean = false,
    val onActiveVideoChanged: ((Boolean) -> Unit)? = null
)

val LocalMotionCanvasPolicy = staticCompositionLocalOf { MotionCanvasPolicy() }

data class CanvasEnvironmentState(
    val isForeground: Boolean,
    val isPowerSave: Boolean,
    val isMetered: Boolean,
    val shouldPlayVideo: Boolean,
    val canFetchRemote: Boolean
)

/**
 * Observes app lifecycle foreground state, system Battery Saver mode, and metered/Wi-Fi
 * network state so motion artwork pauses cleanly off-screen, in background, or under
 * battery/mobile-data restrictions without affecting audio playback.
 */
@Composable
fun rememberCanvasEnvironmentState(
    enabled: Boolean,
    isVisibleOnScreen: Boolean,
    allowMobileData: Boolean
): CanvasEnvironmentState {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    var isForeground by remember(lifecycle) {
        mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { owner, _ ->
            isForeground = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    val powerManager = remember(context) {
        runCatching { context.getSystemService(Context.POWER_SERVICE) as? PowerManager }.getOrNull()
    }
    var isPowerSave by remember(powerManager) {
        mutableStateOf(runCatching { powerManager?.isPowerSaveMode == true }.getOrDefault(false))
    }
    DisposableEffect(context, powerManager) {
        if (powerManager == null) return@DisposableEffect onDispose {}
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                isPowerSave = runCatching { powerManager.isPowerSaveMode }.getOrDefault(false)
            }
        }
        val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        runCatching {
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    val connectivityManager = remember(context) {
        runCatching { context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager }.getOrNull()
    }
    var isMetered by remember(connectivityManager) {
        mutableStateOf(runCatching { connectivityManager?.isActiveNetworkMetered == true }.getOrDefault(false))
    }
    DisposableEffect(connectivityManager) {
        if (connectivityManager == null) return@DisposableEffect onDispose {}
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                isMetered = runCatching { connectivityManager.isActiveNetworkMetered }.getOrDefault(false)
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                val unmetered = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                isMetered = !unmetered
            }

            override fun onLost(network: Network) {
                isMetered = runCatching { connectivityManager.isActiveNetworkMetered }.getOrDefault(false)
            }
        }
        runCatching { connectivityManager.registerDefaultNetworkCallback(cb) }
        onDispose { runCatching { connectivityManager.unregisterNetworkCallback(cb) } }
    }

    val networkAllowed = allowMobileData || !isMetered
    return CanvasEnvironmentState(
        isForeground = isForeground,
        isPowerSave = isPowerSave,
        isMetered = isMetered,
        shouldPlayVideo = enabled && isVisibleOnScreen && isForeground && !isPowerSave && networkAllowed,
        canFetchRemote = enabled && !isPowerSave && networkAllowed
    )
}

internal data class MotionCacheEntry(
    val found: Boolean,
    val videoUrl: String? = null,
    val tallVideoUrl: String? = null,
    val logoUrl: String? = null,
    val bgColorHex: String? = null,
    val updatedAtMs: Long
)

/**
 * Resolves Apple Music motion artwork (`editorialVideo`) for both artists and songs/albums,
 * backed by an in-memory LRU + persistent disk cache (`motion_artwork_v2.json`) that
 * explicitly caches `"NOT_FOUND"` results with a 24h TTL.
 */
object AnimatedArtworkRepository {
    private const val MEMORY_CACHE_SIZE = 96
    private const val HIT_TTL_MS = 7L * 24 * 60 * 60 * 1000L
    private const val NOT_FOUND_TTL_MS = 24L * 60 * 60 * 1000L
    private const val DISK_CACHE_MAX_ENTRIES = 400
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"

    private val lock = Any()
    @Volatile
    private var diskCacheFile: File? = null
    private var diskLoaded = false

    private val urlCache: MutableMap<String, String?> = Collections.synchronizedMap(
        object : LinkedHashMap<String, String?>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String?>?): Boolean =
                size > 64
        }
    )

    private val persistentEntries = object : LinkedHashMap<String, MotionCacheEntry>(MEMORY_CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MotionCacheEntry>?): Boolean =
            size > DISK_CACHE_MAX_ENTRIES
    }

    internal fun ensureCacheInitialized(cacheDir: File?) {
        if (cacheDir == null) return
        synchronized(lock) {
            if (diskCacheFile?.parentFile != cacheDir) {
                diskCacheFile = File(cacheDir, "motion_artwork_v2.json")
                diskLoaded = false
                persistentEntries.clear()
            }
            if (!diskLoaded) {
                diskLoaded = true
                loadDiskLocked()
            }
        }
    }

    internal fun getCachedEntryForTest(key: String, nowMs: Long = System.currentTimeMillis()): MotionCacheEntry? {
        synchronized(lock) {
            val entry = persistentEntries[key] ?: return null
            val ttl = if (entry.found) HIT_TTL_MS else NOT_FOUND_TTL_MS
            if (nowMs - entry.updatedAtMs > ttl) {
                persistentEntries.remove(key)
                return null
            }
            return entry
        }
    }

    internal fun putCacheEntry(key: String, entry: MotionCacheEntry) {
        synchronized(lock) {
            persistentEntries[key] = entry
            saveDiskLocked()
        }
    }

    private fun loadDiskLocked() {
        val file = diskCacheFile ?: return
        if (!file.exists()) return
        runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val now = System.currentTimeMillis()
            val keys = root.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val obj = root.optJSONObject(k) ?: continue
                val found = obj.optBoolean("found", false)
                val ts = obj.optLong("updatedAtMs", 0L)
                val ttl = if (found) HIT_TTL_MS else NOT_FOUND_TTL_MS
                if (now - ts <= ttl) {
                    persistentEntries[k] = MotionCacheEntry(
                        found = found,
                        videoUrl = obj.optString("videoUrl").takeIf { it.isNotBlank() },
                        tallVideoUrl = obj.optString("tallVideoUrl").takeIf { it.isNotBlank() },
                        logoUrl = obj.optString("logoUrl").takeIf { it.isNotBlank() },
                        bgColorHex = obj.optString("bgColorHex").takeIf { it.isNotBlank() },
                        updatedAtMs = ts
                    )
                }
            }
        }
    }

    private fun saveDiskLocked() {
        val file = diskCacheFile ?: return
        runCatching {
            val root = JSONObject()
            persistentEntries.forEach { (k, v) ->
                val obj = JSONObject().apply {
                    put("found", v.found)
                    if (!v.videoUrl.isNullOrBlank()) put("videoUrl", v.videoUrl)
                    if (!v.tallVideoUrl.isNullOrBlank()) put("tallVideoUrl", v.tallVideoUrl)
                    if (!v.logoUrl.isNullOrBlank()) put("logoUrl", v.logoUrl)
                    if (!v.bgColorHex.isNullOrBlank()) put("bgColorHex", v.bgColorHex)
                    put("updatedAtMs", v.updatedAtMs)
                }
                root.put(k, obj)
            }
            file.writeText(root.toString(), Charsets.UTF_8)
        }
    }

    /**
     * Resolves Apple Music `editorialVideo` + optional artist logo + optional bgColor
     * for [artistName], persisting both hits and explicit "NOT_FOUND" misses to disk.
     */
    suspend fun resolveArtistEditorialVideo(
        context: Context,
        artistName: String,
        allowRemoteFetch: Boolean = true
    ): ArtistMotionArtwork? {
        ensureCacheInitialized(context.applicationContext.cacheDir)
        val cleanArtist = extractPrimaryArtist(artistName)
        if (cleanArtist.isBlank()) return null

        val key = "artist::${normalizeToken(cleanArtist)}"
        getCachedEntryForTest(key)?.let { cached ->
            return if (cached.found && !cached.videoUrl.isNullOrBlank()) {
                ArtistMotionArtwork(
                    videoUrl = cached.videoUrl,
                    logoUrl = cached.logoUrl,
                    bgColorHex = cached.bgColorHex
                )
            } else {
                null
            }
        }

        if (!allowRemoteFetch) return null

        return withContext(Dispatchers.IO) {
            val outcome = runCatching { lookupArtistEditorialVideo(cleanArtist) }.getOrNull()
            if (outcome == null) {
                // Network or HTTP error — don't poison disk cache
                return@withContext null
            }
            val result = outcome.first
            val entry = if (result != null && !result.videoUrl.isNullOrBlank()) {
                MotionCacheEntry(
                    found = true,
                    videoUrl = result.videoUrl,
                    logoUrl = result.logoUrl,
                    bgColorHex = result.bgColorHex,
                    updatedAtMs = System.currentTimeMillis()
                )
            } else {
                MotionCacheEntry(
                    found = false,
                    updatedAtMs = System.currentTimeMillis()
                )
            }
            putCacheEntry(key, entry)
            result
        }
    }

    /**
     * Returns Pair(ArtistMotionArtwork?, httpSucceeded) so transient offline failures are
     * distinguished from real "NOT_FOUND" responses.
     */
    private fun lookupArtistEditorialVideo(cleanArtist: String): Pair<ArtistMotionArtwork?, Boolean>? {
        val term = URLEncoder.encode(cleanArtist, "UTF-8")
        val searchJson = httpGet("https://itunes.apple.com/search?term=$term&entity=musicArtist&limit=6")
            ?: return null
        val results = JSONObject(searchJson).optJSONArray("results") ?: JSONArray()
        val matchedUrl = pickBestArtistLink(cleanArtist, results)
            ?: return (null to true) // Confident miss / unsure match -> cache NOT_FOUND

        val html = httpGet(matchedUrl) ?: return null
        val payload = extractSerializedServerData(html) ?: return (null to true)
        val extracted = extractArtistHeroAssets(payload)
        return (extracted to true)
    }

    internal fun pickBestArtistLink(queryArtist: String, results: JSONArray): String? {
        val candidates = buildList {
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val candidateName = item.optString("artistName").takeIf { it.isNotBlank() } ?: continue
                val link = item.optString("artistLinkUrl").takeIf { it.isNotBlank() } ?: continue
                add(candidateName to link)
            }
        }
        return pickBestArtistLinkFromCandidates(queryArtist, candidates)
    }

    internal fun pickBestArtistLinkFromCandidates(
        queryArtist: String,
        candidates: List<Pair<String, String>>
    ): String? {
        var bestScore = 0f
        var bestUrl: String? = null
        for ((candidateName, link) in candidates) {
            if (candidateName.isBlank() || link.isBlank()) continue
            val score = matchNameScore(queryArtist, candidateName)
            if (score > bestScore) {
                bestScore = score
                bestUrl = link.substringBefore('?')
            }
        }
        return if (bestScore >= 0.80f) bestUrl else null
    }

    private fun extractSerializedServerData(html: String): Any? {
        val marker = html.indexOf("id=\"serialized-server-data\"")
        if (marker < 0) return null
        val start = html.indexOf('>', marker) + 1
        val end = html.indexOf("</script>", start)
        if (start <= 0 || end <= start) return null
        return runCatching {
            JSONObject("{\"d\":" + html.substring(start, end) + "}").opt("d")
        }.getOrNull()
    }

    internal fun extractArtistHeroAssets(payload: Any?): ArtistMotionArtwork? {
        var videoUrl: String? = null
        var logoUrl: String? = null
        var bgColorHex: String? = null

        fun asMapLookup(obj: Any?, key: String): Any? = when (obj) {
            is JSONObject -> obj.opt(key)
            is Map<*, *> -> obj[key]
            else -> null
        }

        fun childKeys(obj: Any?): Sequence<String> = when (obj) {
            is JSONObject -> obj.keys().asSequence()
            is Map<*, *> -> obj.keys.asSequence().mapNotNull { it?.toString() }
            else -> emptySequence()
        }

        fun strVal(obj: Any?, key: String): String? = when (obj) {
            is JSONObject -> obj.optString(key).takeIf { it.isNotBlank() }
            is Map<*, *> -> (obj[key] as? String)?.takeIf { it.isNotBlank() }
            else -> null
        }

        fun pickSlot(videoNode: Any?): Pair<String?, String?> {
            val clip = asMapLookup(videoNode, "dictionary") ?: videoNode
            val slotOrder = listOf(
                "motionArtistWide16x9",
                "motionArtistSquare1x1",
                "motionDetailSquare",
                "motionAlbumSquare1x1",
                "motionSquareVideo1x1",
                "motionFeaturedSquare",
                "motionSquare",
                "motionDetailTall"
            )
            for (slotKey in slotOrder) {
                val slot = asMapLookup(clip, slotKey) ?: continue
                val url = strVal(slot, "video")?.takeIf { isSupportedVideoUrl(it) }
                if (url != null) {
                    val bgHex = strVal(asMapLookup(slot, "previewFrame"), "bgColor")
                    return url to bgHex
                }
            }
            for (k in childKeys(clip)) {
                val child = asMapLookup(clip, k) ?: continue
                val url = strVal(child, "video")?.takeIf { isSupportedVideoUrl(it) }
                if (url != null) {
                    val bgHex = strVal(asMapLookup(child, "previewFrame"), "bgColor")
                    return url to bgHex
                }
            }
            return null to null
        }

        fun scan(node: Any?) {
            when (node) {
                is JSONObject, is Map<*, *> -> {
                    val edVideo = asMapLookup(node, "editorialVideo")
                        ?: asMapLookup(node, "videoArtwork")
                        ?: asMapLookup(node, "tallVideoArtwork")
                    if (edVideo != null && videoUrl == null) {
                        val (foundVid, foundBg) = pickSlot(edVideo)
                        if (!foundVid.isNullOrBlank()) {
                            videoUrl = foundVid
                            if (!foundBg.isNullOrBlank()) bgColorHex = foundBg
                        }
                    }
                    if (logoUrl == null) {
                        val logoObj = asMapLookup(node, "logoArtwork")
                            ?: asMapLookup(node, "wordmarkArtwork")
                            ?: asMapLookup(node, "artistLogo")
                            ?: asMapLookup(node, "titleArtwork")
                        val dict = asMapLookup(logoObj, "dictionary") ?: logoObj
                        logoUrl = resolveArtworkTemplate(strVal(dict, "url"), w = 800, h = 240, ext = "png")
                    }
                    if (videoUrl == null || logoUrl == null) {
                        for (k in childKeys(node)) {
                            scan(asMapLookup(node, k))
                            if (videoUrl != null && logoUrl != null) break
                        }
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        scan(node.opt(i))
                        if (videoUrl != null && logoUrl != null) break
                    }
                }
                is List<*> -> {
                    for (item in node) {
                        scan(item)
                        if (videoUrl != null && logoUrl != null) break
                    }
                }
            }
        }

        scan(payload)
        return if (!videoUrl.isNullOrBlank()) {
            ArtistMotionArtwork(videoUrl = videoUrl, logoUrl = logoUrl, bgColorHex = bgColorHex)
        } else {
            null
        }
    }

    internal fun resolveArtworkTemplate(template: String?, w: Int, h: Int, ext: String): String? {
        if (template.isNullOrBlank() || !template.startsWith("http")) return null
        val resolved = template
            .replace("{w}", w.toString())
            .replace("{h}", h.toString())
            .replace("{c}", "bb")
            .replace("{f}", ext)
        return resolved.takeIf { !it.contains('{') }
    }

    private fun isSupportedVideoUrl(url: String?): Boolean {
        val u = url?.trim() ?: return false
        if (!u.startsWith("http", ignoreCase = true)) return false
        val lower = u.lowercase()
        return lower.contains(".mp4") || lower.contains(".m3u8")
    }

    /**
     * Resolves motion album artwork (`editorialVideo` / `videoArtwork`) for the current song's
     * album by strictly verifying title, artist, and album against candidates before fetching
     * the album page. Persistently caches both hits and `"NOT_FOUND"` misses to disk.
     */
    suspend fun resolveSongMotionArtwork(
        context: Context?,
        artist: String,
        title: String,
        album: String? = null,
        allowRemoteFetch: Boolean = true
    ): SongMotionArtwork? {
        context?.applicationContext?.cacheDir?.let { ensureCacheInitialized(it) }
        val cleanArtist = extractPrimaryArtist(artist)
        val cleanTitle = stripTitleNoise(title)
        val cleanAlbum = stripTitleNoise(album.orEmpty()).takeIf { isMeaningfulAlbum(it) }.orEmpty()
        if (cleanArtist.isBlank() || (cleanTitle.isBlank() && cleanAlbum.isBlank())) return null

        val key = buildSongCacheKey(cleanArtist, cleanTitle, cleanAlbum)
        getCachedEntryForTest(key)?.let { cached ->
            return if (cached.found && (!cached.videoUrl.isNullOrBlank() || !cached.tallVideoUrl.isNullOrBlank())) {
                SongMotionArtwork(
                    squareVideoUrl = cached.videoUrl,
                    tallVideoUrl = cached.tallVideoUrl,
                    bgColorHex = cached.bgColorHex
                )
            } else {
                null
            }
        }

        if (!allowRemoteFetch) return null

        return withContext(Dispatchers.IO) {
            val outcome = runCatching { lookupAlbumMotionArtwork(cleanArtist, cleanTitle, cleanAlbum) }.getOrNull()
            if (outcome == null) {
                // Transient offline/HTTP failure: do not cache NOT_FOUND
                return@withContext null
            }
            val result = outcome.first
            val entry = if (result != null && (!result.squareVideoUrl.isNullOrBlank() || !result.tallVideoUrl.isNullOrBlank())) {
                MotionCacheEntry(
                    found = true,
                    videoUrl = result.squareVideoUrl,
                    tallVideoUrl = result.tallVideoUrl,
                    bgColorHex = result.bgColorHex,
                    updatedAtMs = System.currentTimeMillis()
                )
            } else {
                MotionCacheEntry(
                    found = false,
                    updatedAtMs = System.currentTimeMillis()
                )
            }
            putCacheEntry(key, entry)
            result
        }
    }

    suspend fun resolveMotionVideoUrl(
        artist: String,
        title: String,
        album: String? = null
    ): String? {
        val res = resolveSongMotionArtwork(
            context = null,
            artist = artist,
            title = title,
            album = album,
            allowRemoteFetch = true
        )
        return res?.bestFor(preferTall = false)
    }

    internal data class SongCandidate(
        val artistName: String,
        val trackName: String,
        val albumName: String,
        val albumViewUrl: String
    )

    private fun lookupAlbumMotionArtwork(
        cleanArtist: String,
        cleanTitle: String,
        cleanAlbum: String
    ): Pair<SongMotionArtwork?, Boolean>? {
        val songTerm = URLEncoder.encode("$cleanArtist $cleanTitle".trim(), "UTF-8")
        val songSearchJson = httpGet("https://itunes.apple.com/search?term=$songTerm&entity=song&limit=18")
            ?: return null
        val songResults = JSONObject(songSearchJson).optJSONArray("results") ?: JSONArray()
        val candidates = mutableListOf<SongCandidate>()
        for (i in 0 until songResults.length()) {
            val r = songResults.optJSONObject(i) ?: continue
            val candUrl = r.optString("collectionViewUrl").takeIf { it.isNotBlank() }
                ?: r.optString("trackViewUrl").takeIf { it.isNotBlank() }
                ?: continue
            candidates.add(
                SongCandidate(
                    artistName = r.optString("artistName"),
                    trackName = r.optString("trackName"),
                    albumName = r.optString("collectionName"),
                    albumViewUrl = candUrl.substringBefore('?')
                )
            )
        }

        var matchedUrl = pickBestSongOrAlbumViewUrl(cleanArtist, cleanTitle, cleanAlbum, candidates)

        // Fallback album-entity search if meaningful album exists and song entity missed it
        if (matchedUrl == null && cleanAlbum.isNotBlank() && normalizeToken(cleanAlbum) != normalizeToken(cleanTitle)) {
            val albumTerm = URLEncoder.encode("$cleanArtist $cleanAlbum".trim(), "UTF-8")
            val albumSearchJson = httpGet("https://itunes.apple.com/search?term=$albumTerm&entity=album&limit=8")
            if (albumSearchJson != null) {
                val albResults = JSONObject(albumSearchJson).optJSONArray("results") ?: JSONArray()
                val albCandidates = buildList {
                    for (i in 0 until albResults.length()) {
                        val r = albResults.optJSONObject(i) ?: continue
                        val url = r.optString("collectionViewUrl").takeIf { it.isNotBlank() } ?: continue
                        add(
                            SongCandidate(
                                artistName = r.optString("artistName"),
                                trackName = cleanTitle,
                                albumName = r.optString("collectionName"),
                                albumViewUrl = url.substringBefore('?')
                            )
                        )
                    }
                }
                matchedUrl = pickBestSongOrAlbumViewUrl(cleanArtist, cleanTitle, cleanAlbum, albCandidates, albumEntitySearch = true)
            }
        }

        if (matchedUrl == null) {
            return (null to true) // Confidently unsure / no match -> cache NOT_FOUND
        }

        val html = httpGet(matchedUrl) ?: return null
        val payload = extractSerializedServerData(html) ?: return (null to true)
        val extracted = extractAlbumMotionAssets(payload)
        return (extracted to true)
    }

    internal fun pickBestSongOrAlbumViewUrl(
        queryArtist: String,
        queryTitle: String,
        queryAlbum: String,
        candidates: List<SongCandidate>,
        albumEntitySearch: Boolean = false
    ): String? {
        val cleanArtist = extractPrimaryArtist(queryArtist)
        val cleanTitle = stripTitleNoise(queryTitle)
        val hasAlbum = isMeaningfulAlbum(queryAlbum)
        val cleanAlbum = if (hasAlbum) stripTitleNoise(queryAlbum) else ""
        val normTitle = normalizeToken(cleanTitle)
        val normAlbum = normalizeToken(cleanAlbum)
        val originalLower = "${queryTitle.lowercase()} ${queryAlbum.lowercase()}"

        var bestScore = 0f
        var bestUrl: String? = null

        for (cand in candidates) {
            if (cand.albumViewUrl.isBlank()) continue
            val candPrimaryArtist = extractPrimaryArtist(cand.artistName).ifBlank { cand.artistName }
            val artistScore = maxOf(
                matchNameScore(cleanArtist, candPrimaryArtist),
                matchNameScore(cleanArtist, cand.artistName)
            )
            if (artistScore < 0.74f) continue

            val candCleanTrack = stripTitleNoise(cand.trackName)
            val candCleanAlbum = stripTitleNoise(cand.albumName)
            val titleScore = if (albumEntitySearch) 0.85f else matchNameScore(cleanTitle, candCleanTrack)
            if (!albumEntitySearch && titleScore < 0.68f) continue

            val albumScore = if (hasAlbum && candCleanAlbum.isNotBlank()) {
                matchNameScore(cleanAlbum, candCleanAlbum)
            } else -1f

            // Reject cover/karaoke/tribute/live mismatches unless queried explicitly
            val candModLower = "${cand.trackName.lowercase()} ${cand.albumName.lowercase()}"
            val spuriousTag = listOf("karaoke", "tribute", "instrumental", "8-bit", "lullaby", "made famous by")
                .any { tag -> tag in candModLower && tag !in originalLower }
            if (spuriousTag) continue

            if (hasAlbum) {
                val singleTitleMatchesAlbum = normTitle.isNotBlank() &&
                    normalizeToken(candCleanAlbum).startsWith(normTitle) &&
                    titleScore >= 0.85f
                val queryAlbumMatchesTrackSingle = normTitle.isNotBlank() &&
                    (normAlbum == normTitle || normAlbum.startsWith(normTitle)) &&
                    artistScore >= 0.88f && titleScore >= 0.90f
                if (albumScore < 0.48f && !singleTitleMatchesAlbum && !queryAlbumMatchesTrackSingle) continue
            }

            val combined = if (hasAlbum && albumScore >= 0f) {
                artistScore * 0.36f + titleScore * 0.38f + albumScore * 0.26f
            } else {
                artistScore * 0.48f + titleScore * 0.52f
            }
            if (combined > bestScore) {
                bestScore = combined
                bestUrl = cand.albumViewUrl.substringBefore('?')
            }
        }
        return if (bestScore >= 0.72f) bestUrl else null
    }

    internal fun extractAlbumMotionAssets(payload: Any?): SongMotionArtwork? {
        var squareUrl: String? = null
        var tallUrl: String? = null
        var bgColorHex: String? = null

        fun asMapLookup(obj: Any?, key: String): Any? = when (obj) {
            is JSONObject -> obj.opt(key)
            is Map<*, *> -> obj[key]
            else -> null
        }

        fun childKeys(obj: Any?): Sequence<String> = when (obj) {
            is JSONObject -> obj.keys().asSequence()
            is Map<*, *> -> obj.keys.asSequence().mapNotNull { it?.toString() }
            else -> emptySequence()
        }

        fun strVal(obj: Any?, key: String): String? = when (obj) {
            is JSONObject -> obj.optString(key).takeIf { it.isNotBlank() }
            is Map<*, *> -> (obj[key] as? String)?.takeIf { it.isNotBlank() }
            else -> null
        }

        fun readVideoNode(node: Any?) {
            val clip = asMapLookup(node, "dictionary") ?: node
            val squareSlots = listOf(
                "motionAlbumSquare1x1",
                "motionDetailSquare",
                "motionSquareVideo1x1",
                "motionFeaturedSquare",
                "motionSquare"
            )
            val tallSlots = listOf(
                "motionAlbumTall3x4",
                "motionDetailTall",
                "motionTallVideo3x4"
            )
            if (squareUrl == null) {
                for (k in squareSlots) {
                    val slot = asMapLookup(clip, k) ?: continue
                    val u = strVal(slot, "video")?.takeIf { isSupportedVideoUrl(it) }
                    if (u != null) {
                        squareUrl = u
                        if (bgColorHex == null) bgColorHex = strVal(asMapLookup(slot, "previewFrame"), "bgColor")
                        break
                    }
                }
            }
            if (tallUrl == null) {
                for (k in tallSlots) {
                    val slot = asMapLookup(clip, k) ?: continue
                    val u = strVal(slot, "video")?.takeIf { isSupportedVideoUrl(it) }
                    if (u != null) {
                        tallUrl = u
                        if (bgColorHex == null) bgColorHex = strVal(asMapLookup(slot, "previewFrame"), "bgColor")
                        break
                    }
                }
            }
            if (squareUrl == null && tallUrl == null) {
                for (k in childKeys(clip)) {
                    val child = asMapLookup(clip, k) ?: continue
                    val u = strVal(child, "video")?.takeIf { isSupportedVideoUrl(it) }
                    if (u != null) {
                        squareUrl = u
                        if (bgColorHex == null) bgColorHex = strVal(asMapLookup(child, "previewFrame"), "bgColor")
                        break
                    }
                }
            }
        }

        fun scan(node: Any?) {
            when (node) {
                is JSONObject, is Map<*, *> -> {
                    val v = asMapLookup(node, "videoArtwork")
                        ?: asMapLookup(node, "tallVideoArtwork")
                        ?: asMapLookup(node, "editorialVideo")
                    if (v != null) readVideoNode(v)
                    if (squareUrl != null && tallUrl != null) return
                    for (k in childKeys(node)) {
                        scan(asMapLookup(node, k))
                        if (squareUrl != null && tallUrl != null) return
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        scan(node.opt(i))
                        if (squareUrl != null && tallUrl != null) return
                    }
                }
                is List<*> -> {
                    for (item in node) {
                        scan(item)
                        if (squareUrl != null && tallUrl != null) return
                    }
                }
            }
        }

        scan(payload)
        return if (!squareUrl.isNullOrBlank() || !tallUrl.isNullOrBlank()) {
            SongMotionArtwork(squareVideoUrl = squareUrl, tallVideoUrl = tallUrl, bgColorHex = bgColorHex)
        } else null
    }

    internal fun buildSongCacheKey(artist: String, title: String, album: String): String {
        val a = normalizeToken(extractPrimaryArtist(artist))
        val alb = normalizeToken(stripTitleNoise(album)).takeIf { isMeaningfulAlbum(alb = it) }.orEmpty()
        val t = normalizeToken(stripTitleNoise(title))
        return "cover_v3::$a||$alb||$t"
    }

    internal fun isMeaningfulAlbum(alb: String): Boolean {
        val norm = normalizeToken(alb)
        if (norm.isBlank()) return false
        return norm !in setOf(
            "online", "up next", "youtube music", "unknown", "unknown album",
            "downloads", "nivakdownloads", "music", "local"
        )
    }

    internal fun stripTitleNoise(raw: String): String = raw
        .replace(Regex("""\((?:feat\.?|ft\.?|official|audio|video|lyrics|lyric|remaster(?:ed)?|deluxe|extended|bonus track(?: version)?|original motion picture soundtrack|soundtrack|from [^)]*|explicit|clean)[^)]*\)""", RegexOption.IGNORE_CASE), " ")
        .replace(Regex("""\[[^]]*]"""), " ")
        .replace(Regex("""\s+-\s+(?:Single|EP|Deluxe(?: Edition)?|Extended(?: Edition)?|Explicit|Clean|Live).*$""", RegexOption.IGNORE_CASE), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()

    internal fun extractPrimaryArtist(artist: String): String =
        artist
            .substringBefore(",")
            .substringBefore("&")
            .substringBefore(" feat.")
            .substringBefore(" ft.")
            .trim()

    internal fun normalizeToken(raw: String): String {
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .lowercase()
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    internal fun matchNameScore(query: String, candidate: String): Float {
        val a = normalizeToken(query)
        val b = normalizeToken(candidate)
        if (a.isBlank() || b.isBlank()) return 0f
        if (a == b) return 1f
        val aTokens = a.split(' ').filter { it.isNotBlank() }.toSet()
        val bTokens = b.split(' ').filter { it.isNotBlank() }.toSet()
        if (aTokens.isEmpty() || bTokens.isEmpty()) return 0f
        val intersection = aTokens.intersect(bTokens).size
        val union = aTokens.union(bTokens).size
        val jaccard = intersection.toFloat() / union.toFloat()
        return if (b.contains(a) || a.contains(b)) maxOf(jaccard, 0.84f) else jaccard
    }

    /**
     * Resolves an official studio album track cover (explicitly excluding music videos)
     * via iTunes Song Search API, upgrading artwork to 800x800 and caching in memory.
     */
    suspend fun resolveTrackArtworkUrl(
        artist: String,
        title: String,
        album: String? = null
    ): String? {
        val cleanArtist = extractPrimaryArtist(artist)
        val cleanTitle = stripTitleNoise(title)
        if (cleanArtist.isBlank() || cleanTitle.isBlank()) return null
        val key = "art_song::${normalizeToken(cleanArtist)}||${normalizeToken(cleanTitle)}"
        urlCache[key]?.let { return it }

        return withContext(Dispatchers.IO) {
            val query = URLEncoder.encode("$cleanTitle $cleanArtist", "UTF-8")
            val json = httpGet("https://itunes.apple.com/search?term=$query&media=music&entity=song&limit=12")
                ?: return@withContext null
            val arr = JSONObject(json).optJSONArray("results") ?: JSONArray()
            val targetAlbum = normalizeToken(album.orEmpty())
            var bestScore = -1f
            var bestArt: String? = null
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val kind = obj.optString("kind").lowercase()
                val wrapper = obj.optString("wrapperType").lowercase()
                if (kind.contains("video") || wrapper.contains("video")) continue
                val candTrack = obj.optString("trackName")
                val candArtist = obj.optString("artistName")
                val candAlbum = obj.optString("collectionName")
                val art100 = obj.optString("artworkUrl100").takeIf { it.isNotBlank() } ?: continue
                val tScore = matchNameScore(cleanTitle, stripTitleNoise(candTrack))
                val aScore = matchNameScore(cleanArtist, extractPrimaryArtist(candArtist))
                if (tScore < 0.70f || aScore < 0.70f) continue
                var total = tScore * 2f + aScore * 2f
                if (targetAlbum.isNotBlank() && matchNameScore(targetAlbum, stripTitleNoise(candAlbum)) >= 0.75f) {
                    total += 1.5f
                }
                if (total > bestScore) {
                    bestScore = total
                    bestArt = art100
                        .replace("100x100bb", "800x800bb")
                        .replace("100x100", "800x800")
                }
            }
            if (!bestArt.isNullOrBlank()) {
                urlCache[key] = bestArt
            }
            bestArt
        }
    }

    private fun httpGet(urlString: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 8000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json,text/html,*/*")
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else null
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}

/**
 * Looping muted Apple Music `editorialVideo` hero player for Artist pages.
 * Starts seamlessly with the static backdrop, crossfades smoothly on first video frame,
 * extracts a live color from the rendered video frame, and pauses when off-screen,
 * backgrounded, or under Battery Saver / restricted mobile data.
 */
@OptIn(UnstableApi::class)
@Composable
fun AnimatedArtistHeaderVideo(
    artistName: String,
    enabled: Boolean,
    allowMobileData: Boolean,
    isHeroVisible: Boolean,
    onLogoResolved: (String?) -> Unit,
    onVideoColorExtracted: (Color?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val env = rememberCanvasEnvironmentState(
        enabled = enabled,
        isVisibleOnScreen = isHeroVisible,
        allowMobileData = allowMobileData
    )

    var artistMotion by remember(artistName) { mutableStateOf<ArtistMotionArtwork?>(null) }
    var isVideoReady by remember(artistMotion?.videoUrl) { mutableStateOf(false) }
    var failed by remember(artistMotion?.videoUrl) { mutableStateOf(false) }
    var colorSampleNonce by remember(artistMotion?.videoUrl) { mutableIntStateOf(0) }

    LaunchedEffect(artistName, env.canFetchRemote, enabled) {
        if (!enabled) {
            artistMotion = null
            onLogoResolved(null)
            onVideoColorExtracted(null)
            return@LaunchedEffect
        }
        if (artistMotion?.videoUrl != null) return@LaunchedEffect
        val resolved = AnimatedArtworkRepository.resolveArtistEditorialVideo(
            context = context,
            artistName = artistName,
            allowRemoteFetch = env.canFetchRemote
        )
        artistMotion = resolved
        onLogoResolved(resolved?.logoUrl)
        val hex = resolved?.bgColorHex?.trim()?.removePrefix("#")
        if (!hex.isNullOrBlank() && hex.length in listOf(6, 8)) {
            runCatching {
                val parsed = android.graphics.Color.parseColor("#$hex")
                onVideoColorExtracted(Color(parsed))
            }
        }
    }

    val activeUrl = artistMotion?.videoUrl
    if (!enabled || activeUrl.isNullOrBlank() || failed) return

    val exoPlayer = remember(context) {
        runCatching { buildMemoryBoundedVideoPlayer(context) }.getOrNull()
    } ?: return

    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                isVideoReady = true
                colorSampleNonce++
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                textureViewRef?.let { tv ->
                    applyCenterCropMatrix(tv, videoSize.width, videoSize.height)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                failed = true
                isVideoReady = false
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            runCatching {
                exoPlayer.removeListener(listener)
                textureViewRef?.let { exoPlayer.clearVideoTextureView(it) }
                textureViewRef = null
                exoPlayer.release()
            }
        }
    }

    LaunchedEffect(activeUrl, exoPlayer) {
        isVideoReady = false
        failed = false
        runCatching {
            exoPlayer.setMediaItem(buildMotionMediaItem(activeUrl))
            exoPlayer.prepare()
        }.onFailure {
            failed = true
            isVideoReady = false
        }
    }

    LaunchedEffect(env.shouldPlayVideo, exoPlayer) {
        runCatching {
            exoPlayer.playWhenReady = env.shouldPlayVideo
        }
    }

    // Extract a live background color directly from the rendered video frame
    LaunchedEffect(colorSampleNonce, isVideoReady) {
        if (!isVideoReady || failed) return@LaunchedEffect
        suspend fun sampleFrameColor() {
            val bmp = textureViewRef?.takeIf { it.isAvailable }?.let { tv ->
                runCatching { tv.getBitmap(64, 64) }.getOrNull()
            } ?: return
            val extracted = withContext(Dispatchers.Default) {
                runCatching {
                    val pal = Palette.from(bmp).generate()
                    val rgb = pal.darkVibrantSwatch?.rgb
                        ?: pal.vibrantSwatch?.rgb
                        ?: pal.dominantSwatch?.rgb
                        ?: pal.mutedSwatch?.rgb
                        ?: pal.darkMutedSwatch?.rgb
                    rgb?.let { Color(it) }
                }.getOrNull().also {
                    runCatching { bmp.recycle() }
                }
            }
            if (extracted != null) onVideoColorExtracted(extracted)
        }
        sampleFrameColor()
        delay(950L)
        if (isVideoReady && !failed) sampleFrameColor()
    }

    val videoAlpha by animateFloatAsState(
        targetValue = if (isVideoReady && !failed && env.shouldPlayVideo) 1f else 0f,
        animationSpec = tween(480),
        label = "artist_motion_alpha"
    )

    Box(modifier = modifier.fillMaxSize().clipToBounds().graphicsLayer { alpha = videoAlpha }) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                        val sz = exoPlayer.videoSize
                        if (sz.width > 0 && sz.height > 0 && (v as? TextureView)?.isAvailable == true) {
                            applyCenterCropMatrix(v, sz.width, sz.height)
                        }
                    }
                    textureViewRef = this
                    runCatching { exoPlayer.setVideoTextureView(this) }
                }
            },
            update = { view ->
                runCatching {
                    if (textureViewRef !== view) {
                        textureViewRef = view
                        exoPlayer.setVideoTextureView(view)
                    }
                    val sz = exoPlayer.videoSize
                    if (sz.width > 0 && sz.height > 0 && view.isAvailable) {
                        applyCenterCropMatrix(view, sz.width, sz.height)
                    }
                }
            },
            onRelease = { view ->
                if (textureViewRef === view) textureViewRef = null
                runCatching { exoPlayer.clearVideoTextureView(view) }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

/**
 * Memory-bounded muted looping video artwork overlay supporting Apple Music motion artwork
 * and Spotify Canvas with ordered fallback (other animated source -> static cover underneath).
 */
@OptIn(UnstableApi::class)
@Composable
fun AnimatedArtworkOverlay(
    artist: String,
    title: String,
    album: String?,
    enabled: Boolean,
    isPlaying: Boolean,
    allowMobileData: Boolean = false,
    isVisibleOnScreen: Boolean = true,
    preferTallAspect: Boolean = false,
    useAppleMusic: Boolean = true,
    durationMs: Long = 0L,
    onVideoActiveChange: (Boolean) -> Unit = {},
    onVideoSourceKindChange: (isSpotifyCanvas: Boolean) -> Unit = {},
    onVideoAspectRatioChange: (Float) -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (!enabled) return
    val context = LocalContext.current
    val policy = LocalMotionCanvasPolicy.current
    val env = rememberCanvasEnvironmentState(
        enabled = enabled,
        isVisibleOnScreen = isVisibleOnScreen && policy.isVisible,
        allowMobileData = allowMobileData || policy.allowMobileData
    )
    val spotifyEnabled = policy.spotifyEnabled
    val prioritizeSpotify = policy.prioritizeSpotify
    val forceOriginalThumbnail = policy.forceOriginalThumbnail

    var candidateUrls by remember(artist, title, album, preferTallAspect, useAppleMusic, spotifyEnabled, prioritizeSpotify) {
        mutableStateOf<List<String>>(emptyList())
    }
    var candidateIndex by remember(candidateUrls) { mutableIntStateOf(0) }
    val videoUrl = candidateUrls.getOrNull(candidateIndex)
    var isVideoReady by remember(videoUrl) { mutableStateOf(false) }
    var failed by remember(videoUrl) { mutableStateOf(false) }

    LaunchedEffect(
        artist,
        title,
        album,
        preferTallAspect,
        useAppleMusic,
        spotifyEnabled,
        prioritizeSpotify,
        forceOriginalThumbnail,
        enabled,
        env.canFetchRemote
    ) {
        if (!enabled || forceOriginalThumbnail) {
            if (forceOriginalThumbnail && candidateUrls.isNotEmpty()) {
                isVideoReady = false
                delay(440L)
            }
            candidateUrls = emptyList()
            isVideoReady = false
            failed = false
            return@LaunchedEffect
        }
        candidateUrls = emptyList()
        isVideoReady = false
        failed = false

        suspend fun resolveCachedPair(): Pair<String?, String?> {
            val apple = if (useAppleMusic) {
                AnimatedArtworkRepository.resolveSongMotionArtwork(
                    context = context,
                    artist = artist,
                    title = title,
                    album = album,
                    allowRemoteFetch = false
                )?.bestFor(preferTallAspect)
            } else null
            val spotify = if (spotifyEnabled) {
                com.nivak.player.data.canvas.SpotifyCanvasBridge.resolveCanvasVideoUrl(
                    artist = artist,
                    title = title,
                    album = album,
                    durationMs = durationMs,
                    allowRemoteFetch = false
                )
            } else null
            return if (prioritizeSpotify) spotify to apple else apple to spotify
        }

        val (cachedPrimary, cachedSecondary) = resolveCachedPair()
        val immediate = listOfNotNull(cachedPrimary, cachedSecondary).distinct()
        if (immediate.isNotEmpty()) {
            candidateUrls = immediate
        }

        if (!env.canFetchRemote) return@LaunchedEffect
        if (cachedPrimary != null && cachedSecondary != null) return@LaunchedEffect

        delay(260L)
        if (prioritizeSpotify) {
            val sp = cachedPrimary ?: if (spotifyEnabled) {
                com.nivak.player.data.canvas.SpotifyCanvasBridge.resolveCanvasVideoUrl(
                    artist = artist,
                    title = title,
                    album = album,
                    durationMs = durationMs,
                    allowRemoteFetch = true
                )
            } else null
            if (!sp.isNullOrBlank()) {
                val apFallback = if (useAppleMusic) {
                    cachedSecondary ?: AnimatedArtworkRepository.resolveSongMotionArtwork(
                        context = context,
                        artist = artist,
                        title = title,
                        album = album,
                        allowRemoteFetch = true
                    )?.bestFor(preferTallAspect)
                } else null
                candidateUrls = listOfNotNull(sp, apFallback).distinct()
            } else if (useAppleMusic) {
                val ap = cachedSecondary ?: AnimatedArtworkRepository.resolveSongMotionArtwork(
                    context = context,
                    artist = artist,
                    title = title,
                    album = album,
                    allowRemoteFetch = true
                )?.bestFor(preferTallAspect)
                candidateUrls = listOfNotNull(ap)
            }
        } else {
            val ap = if (useAppleMusic) {
                cachedPrimary ?: AnimatedArtworkRepository.resolveSongMotionArtwork(
                    context = context,
                    artist = artist,
                    title = title,
                    album = album,
                    allowRemoteFetch = true
                )?.bestFor(preferTallAspect)
            } else null
            if (!ap.isNullOrBlank()) {
                val spFallback = if (spotifyEnabled) {
                    cachedSecondary ?: com.nivak.player.data.canvas.SpotifyCanvasBridge.resolveCanvasVideoUrl(
                        artist = artist,
                        title = title,
                        album = album,
                        durationMs = durationMs,
                        allowRemoteFetch = true
                    )
                } else null
                candidateUrls = listOfNotNull(ap, spFallback).distinct()
            } else if (spotifyEnabled) {
                val sp = cachedSecondary ?: com.nivak.player.data.canvas.SpotifyCanvasBridge.resolveCanvasVideoUrl(
                    artist = artist,
                    title = title,
                    album = album,
                    durationMs = durationMs,
                    allowRemoteFetch = true
                )
                candidateUrls = listOfNotNull(sp)
            }
        }
    }

    val isActiveVideo = isVideoReady && !failed && env.shouldPlayVideo && !videoUrl.isNullOrBlank() && !forceOriginalThumbnail
    val activeIsSpotify = isActiveVideo && activeUrlIsSpotifyCanvas(videoUrl)
    LaunchedEffect(isActiveVideo, activeIsSpotify, policy.onActiveVideoChanged) {
        onVideoActiveChange(isActiveVideo)
        onVideoSourceKindChange(activeIsSpotify)
        policy.onActiveVideoChanged?.invoke(isActiveVideo)
    }
    DisposableEffect(policy.onActiveVideoChanged) {
        onDispose {
            onVideoActiveChange(false)
            onVideoSourceKindChange(false)
            policy.onActiveVideoChanged?.invoke(false)
        }
    }

    val activeUrl = videoUrl
    if (activeUrl.isNullOrBlank() || failed) return

    val exoPlayer = remember(context) {
        runCatching { buildMemoryBoundedVideoPlayer(context) }.getOrNull()
    } ?: return

    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                isVideoReady = true
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    onVideoAspectRatioChange(videoSize.width.toFloat() / videoSize.height.toFloat())
                }
                textureViewRef?.let { tv ->
                    applyCenterCropMatrix(tv, videoSize.width, videoSize.height)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (candidateIndex + 1 < candidateUrls.size) {
                    isVideoReady = false
                    candidateIndex++
                } else {
                    failed = true
                    isVideoReady = false
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            runCatching {
                exoPlayer.removeListener(listener)
                textureViewRef?.let { exoPlayer.clearVideoTextureView(it) }
                textureViewRef = null
                exoPlayer.release()
            }
        }
    }

    LaunchedEffect(activeUrl, exoPlayer) {
        isVideoReady = false
        runCatching {
            exoPlayer.setMediaItem(buildMotionMediaItem(activeUrl))
            exoPlayer.prepare()
        }.onFailure {
            failed = true
            isVideoReady = false
        }
    }

    LaunchedEffect(isPlaying, env.shouldPlayVideo, forceOriginalThumbnail, exoPlayer) {
        runCatching {
            exoPlayer.playWhenReady = isPlaying && env.shouldPlayVideo && !forceOriginalThumbnail
        }
    }

    val videoAlpha by animateFloatAsState(
        targetValue = if (isVideoReady && !failed && env.shouldPlayVideo && !forceOriginalThumbnail) 1f else 0f,
        animationSpec = tween(420),
        label = "motion_art_alpha"
    )

    Box(modifier = modifier.fillMaxSize().clipToBounds().graphicsLayer { alpha = videoAlpha }) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                        val sz = exoPlayer.videoSize
                        if (sz.width > 0 && sz.height > 0 && (v as? TextureView)?.isAvailable == true) {
                            applyCenterCropMatrix(v, sz.width, sz.height)
                        }
                    }
                    textureViewRef = this
                    runCatching { exoPlayer.setVideoTextureView(this) }
                }
            },
            update = { view ->
                runCatching {
                    if (textureViewRef !== view) {
                        textureViewRef = view
                        exoPlayer.setVideoTextureView(view)
                    }
                    val sz = exoPlayer.videoSize
                    if (sz.width > 0 && sz.height > 0 && view.isAvailable) {
                        applyCenterCropMatrix(view, sz.width, sz.height)
                    }
                }
            },
            onRelease = { view ->
                if (textureViewRef === view) textureViewRef = null
                runCatching { exoPlayer.clearVideoTextureView(view) }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

private fun activeUrlIsSpotifyCanvas(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val lower = url.lowercase()
    return lower.contains("canvaz.scdn.co") ||
        lower.contains("scdn.co/") ||
        (lower.endsWith(".mp4") && !lower.contains("itunes.apple.com") && !lower.contains("apple.com"))
}

private fun buildMotionMediaItem(url: String): MediaItem {
    val builder = MediaItem.Builder().setUri(url)
    if (url.contains(".m3u8", ignoreCase = true)) {
        builder.setMimeType(MimeTypes.APPLICATION_M3U8)
    }
    return builder.build()
}

private fun applyCenterCropMatrix(view: TextureView, videoW: Int, videoH: Int) {
    val vw = view.width.toFloat()
    val vh = view.height.toFloat()
    if (vw <= 0f || vh <= 0f || videoW <= 0 || videoH <= 0) return
    val scaleX = vw / videoW
    val scaleY = vh / videoH
    val scale = maxOf(scaleX, scaleY)
    val scaledW = videoW * scale
    val scaledH = videoH * scale
    val matrix = Matrix().apply {
        setScale(scaledW / vw, scaledH / vh, vw / 2f, vh / 2f)
    }
    view.setTransform(matrix)
}

@OptIn(UnstableApi::class)
private fun buildMemoryBoundedVideoPlayer(context: Context): ExoPlayer {
    val loadControl = DefaultLoadControl.Builder()
        .setAllocator(DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE))
        .setBufferDurationsMs(2500, 12000, 500, 1000)
        .setTargetBufferBytes(32 * 1024 * 1024)
        .setPrioritizeTimeOverSizeThresholds(false)
        .setBackBuffer(0, false)
        .build()

    val renderersFactory = DefaultRenderersFactory(context)
        .setEnableDecoderFallback(true)

    val bandwidthMeter = DefaultBandwidthMeter.Builder(context)
        .setInitialBitrateEstimate(50_000_000L)
        .build()

    val trackSelector = DefaultTrackSelector(context, AdaptiveTrackSelection.Factory()).apply {
        setParameters(
            buildUponParameters()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                .setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
                .setMaxVideoBitrate(Int.MAX_VALUE)
                .setForceHighestSupportedBitrate(true)
                .setAllowVideoMixedDecoderSupportAdaptiveness(true)
        )
    }

    return ExoPlayer.Builder(context, renderersFactory)
        .setTrackSelector(trackSelector)
        .setBandwidthMeter(bandwidthMeter)
        .setLoadControl(loadControl)
        .build()
        .apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
            videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
        }
}
