package com.nivak.player.data.ytmusic

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

enum class OnlineSearchFilter(val label: String, val ytParams: String?) {
    ALL("All", null),
    SONGS("Songs", "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D"),
    ARTISTS("Artists", "EgWKAQIgAWoKEAkQBRAKEAMQBA%3D%3D"),
    ALBUMS("Albums", "EgWKAQIYAWoKEAkQBRAKEAMQBA%3D%3D"),
    PLAYLISTS("Playlists", "EgWKAQIoAWoKEAkQBRAKEAMQBA%3D%3D"),
    PODCASTS("Podcasts", "EgWKAQJYAWoKEAkQBRAKEAMQBA%3D%3D");

    companion object {
        fun availableFilters(podcastsEnabled: Boolean): List<OnlineSearchFilter> =
            if (podcastsEnabled) entries else entries.filterNot { it == PODCASTS }
    }
}

data class YtMusicSuggestionsResult(
    val queries: List<String> = emptyList(),
    val entities: List<YtMusicItem> = emptyList()
)

data class YtMusicItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val artist: String = "",
    val album: String = "",
    val albumId: String? = null,
    val artworkUrl: String? = null,
    val durationSec: Int = 0,
    val kind: YtMusicItemKind = YtMusicItemKind.SONG,
    val browseId: String? = null,
    val playlistId: String? = null,
    val musicVideoType: String? = null,
    val counterpart: YtMusicItem? = null,
    val setVideoId: String? = null,
    val isEditable: Boolean = false,
    val viewCount: Long = 0L,
    val recencyScore: Float = 0f,
    val isExplicit: Boolean = false
) {
    val isAudioTrack: Boolean
        get() = musicVideoType == YtMusicClient.MUSIC_VIDEO_TYPE_ATV

    val isPodcastEpisode: Boolean
        get() = musicVideoType == YtMusicClient.MUSIC_VIDEO_TYPE_PODCAST_EPISODE

    val isPodcastOrEpisode: Boolean
        get() = kind == YtMusicItemKind.PODCAST || isPodcastEpisode

    fun resolveAudioOnly(hideVideoSongs: Boolean, podcastsEnabled: Boolean = true): YtMusicItem? {
        if (!podcastsEnabled && isPodcastOrEpisode) return null
        if (!hideVideoSongs || kind != YtMusicItemKind.SONG || isPodcastEpisode) return this
        if (isAudioTrack) return this
        val cp = counterpart?.takeIf { it.isAudioTrack } ?: return null
        return cp.copy(
            album = cp.album.ifBlank { album },
            artworkUrl = cp.artworkUrl ?: artworkUrl
        )
    }
}

data class YtMusicWatchQueueResult(
    val tracks: List<YtMusicItem> = emptyList(),
    val continuationToken: String? = null,
    val playlistTitle: String? = null
)

enum class YtMusicItemKind {
    SONG, ARTIST, ALBUM, PLAYLIST, PODCAST
}

data class YtMusicHomeShelf(
    val title: String,
    val items: List<YtMusicItem>,
    val isSongList: Boolean = false,
    val browseId: String? = null,
    val params: String? = null
)

data class YtMusicMood(
    val title: String,
    val colorHex: Long,
    val browseId: String = "",
    val params: String = "",
    val artworkUrl: String? = null
)

data class YtMusicSearchResponse(
    val topResult: YtMusicItem? = null,
    val songs: List<YtMusicItem> = emptyList(),
    val artists: List<YtMusicItem> = emptyList(),
    val albums: List<YtMusicItem> = emptyList(),
    val playlists: List<YtMusicItem> = emptyList(),
    val podcasts: List<YtMusicItem> = emptyList()
) {
    val isEmpty: Boolean
        get() = topResult == null && songs.isEmpty() && artists.isEmpty() && albums.isEmpty() && playlists.isEmpty() && podcasts.isEmpty()
}

data class YtMusicAccountInfo(
    val name: String,
    val handle: String,
    val avatarUrl: String?
)

data class YtMusicDirectStream(
    val url: String,
    val mimeType: String,
    val codec: String,
    val bitrateKbps: Int,
    val sampleRateHz: Int,
    val headers: Map<String, String> = emptyMap()
)

data class YtMusicCollectionPage(
    val browseId: String,
    val title: String,
    val artist: String = "",
    val subtitle: String = "",
    val year: Int = 0,
    val artworkUrl: String? = null,
    val tracks: List<YtMusicItem> = emptyList(),
    val suggestedTracks: List<YtMusicItem> = emptyList(),
    val isAlbum: Boolean = false,
    val isEditable: Boolean = false,
    val isCollaborative: Boolean = false,
    val collaboratorsText: String? = null,
    val collaboratorAvatars: List<String> = emptyList()
)

data class YtCollaborationResult(
    val success: Boolean,
    val inviteUrl: String? = null,
    val joinToken: String? = null,
    val errorMessage: String? = null
)

data class YtMusicArtistShelf(
    val title: String,
    val items: List<YtMusicItem>,
    val isSongList: Boolean = false,
    val browseId: String? = null,
    val params: String? = null
)

data class YtMusicArtistPage(
    val browseId: String,
    val name: String,
    val bannerUrl: String? = null,
    val description: String = "",
    val subscribers: String = "",
    val monthlyListeners: String = "",
    val topSongs: List<YtMusicItem> = emptyList(),
    val shelves: List<YtMusicArtistShelf> = emptyList(),
    val isSubscribed: Boolean = false
)

/**
 * Pure-Kotlin YouTube Music InnerTube (`WEB_REMIX`) client modelled after BitChord:
 *  - Account info (name, handle, avatar)
 *  - Home screen shelves (Your Top Picks, Listen Again, Mixes, etc.)
 *  - Liked Songs (`VLLM`) & Playlists (`FEmusic_liked_playlists`)
 *  - Album / Playlist / Artist tracklists (`browse`)
 *  - Up Next / Radio queue extraction (`next` with `RDAMVM<videoId>`)
 *  - Filtered search (Songs, Artists, Albums, Playlists)
 *
 * Works anonymously for search & queue extraction, and seamlessly attaches `SAPISIDHASH`
 * when the user opts to sign in with Google.
 */
@Singleton
class YtMusicClient @Inject constructor(
    private val authStore: YtMusicAuthStore,
    private val poTokenGenerator: PoTokenGenerator? = null
) {
    private val connectionEvictor = java.util.concurrent.Executors.newSingleThreadExecutor { task ->
        Thread(task, "Nivak-connection-evictor").apply { isDaemon = true }
    }

    private val sharedDispatcher = Dispatcher().apply {
        maxRequestsPerHost = 16
    }

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(sharedDispatcher)
        .connectionPool(ConnectionPool(8, 2, TimeUnit.MINUTES))
        .pingInterval(15, TimeUnit.SECONDS)
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .dns(YouTubeAddressFamilyGuard.dns)
        .addInterceptor(YouTubeAddressFamilyGuard.connectGuard)
        .retryOnConnectionFailure(true)
        .build()

    /** Pooled OkHttp client for long-lived media streams (no per-call deadline). */
    val streamingHttpClient: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(sharedDispatcher)
        .connectionPool(ConnectionPool(12, 2, TimeUnit.MINUTES))
        .pingInterval(15, TimeUnit.SECONDS)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .dns(YouTubeAddressFamilyGuard.dns)
        .addInterceptor(YouTubeAddressFamilyGuard.connectGuard)
        .retryOnConnectionFailure(true)
        .build()

    private val probeHttpClient: OkHttpClient = streamingHttpClient.newBuilder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(6, TimeUnit.SECONDS)
        .build()

    init {
        YouTubeAddressFamilyGuard.installConnectionEvictor(::evictConnections)
    }

    /**
     * Builds an OkHttp client for NewPipeExtractor sharing DNS/IP-family routing
     * while isolating its watch-page connection pool so stale sockets never stall extraction.
     */
    fun createNewPipeHttpClient(): OkHttpClient = streamingHttpClient.newBuilder()
        .connectionPool(ConnectionPool(4, 30, TimeUnit.SECONDS))
        .pingInterval(5, TimeUnit.SECONDS)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .build()

    fun evictConnections() {
        connectionEvictor.execute {
            runCatching { httpClient.connectionPool.evictAll() }
            runCatching { streamingHttpClient.connectionPool.evictAll() }
        }
    }

    enum class StreamProbeResult {
        OK,
        REFUSED,
        UNREACHABLE
    }

    @Volatile
    private var preferredStreamClientKey: String? = null

    /** Quick media-byte probe so dead/403-trapped URLs are rejected before handing them to ExoPlayer. */
    fun probeStream(url: String, headers: Map<String, String> = emptyMap()): StreamProbeResult {
        if (!url.startsWith("http")) return StreamProbeResult.REFUSED
        return try {
            val isGoogleVideo = url.contains("googlevideo.com", ignoreCase = true)
            val parsed = url.toHttpUrlOrNull()
            val totalLen = parsed?.queryParameter("clen")?.toLongOrNull()
            val effectiveHeaders = if (headers.isEmpty() && isGoogleVideo) {
                StreamPlayerClient.forStreamUrl(url).mediaHeaders()
            } else {
                headers
            }
            val start = if (isGoogleVideo && totalLen != null && totalLen > PROBE_AUTH_BOUNDARY_BYTES + PROBE_READ_BYTES) {
                PROBE_AUTH_BOUNDARY_BYTES
            } else {
                0L
            }
            val maxWindow = if (isGoogleVideo) StreamPlayerClient.maxRangeBytesFor(url) else Long.MAX_VALUE
            val rangeHeader = when {
                maxWindow != Long.MAX_VALUE -> {
                    val end = (minOf(start + maxWindow, totalLen ?: Long.MAX_VALUE) - 1L).coerceAtLeast(start)
                    "bytes=$start-$end"
                }
                totalLen != null && totalLen > 0L -> "bytes=$start-${(totalLen - 1L).coerceAtLeast(start)}"
                else -> "bytes=$start-${start + PROBE_FALLBACK_WINDOW_BYTES - 1L}"
            }
            val req = Request.Builder()
                .url(url)
                .get()
                .header("Range", rangeHeader)
                .apply { effectiveHeaders.forEach { (k, v) -> header(k, v) } }
                .build()
            probeHttpClient.newCall(req).execute().use { resp ->
                when {
                    resp.code == 403 || resp.code == 404 || resp.code == 410 -> StreamProbeResult.REFUSED
                    resp.code !in 200..299 && resp.code != 416 -> StreamProbeResult.UNREACHABLE
                    resp.code == 416 -> StreamProbeResult.OK
                    else -> {
                        val contentType = resp.header("Content-Type").orEmpty()
                        if (isGoogleVideo && contentType.isNotBlank() && !contentType.startsWith("audio/", ignoreCase = true)) {
                            StreamProbeResult.REFUSED
                        } else {
                            val bytesNeeded = if (totalLen != null && totalLen < PROBE_READ_BYTES) {
                                totalLen.coerceAtLeast(1L)
                            } else {
                                PROBE_READ_BYTES
                            }
                            val gotBytes = resp.body?.source()?.request(bytesNeeded) == true
                            if (gotBytes) StreamProbeResult.OK else StreamProbeResult.UNREACHABLE
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            StreamProbeResult.UNREACHABLE
        }
    }

    /** Convenience boolean wrapper around [probeStream]. */
    fun isStreamReachable(url: String, headers: Map<String, String> = emptyMap()): Boolean =
        probeStream(url, headers) == StreamProbeResult.OK

    suspend fun warmVisitorData() {
        withContext(Dispatchers.IO) { resolveAnonVisitorData() }
    }
    suspend fun fetchAccountInfo(): YtMusicAccountInfo? = withContext(Dispatchers.IO) {
        if (!authStore.currentSession().isSignedIn) return@withContext null
        val resp = postMusic("account/account_menu", JSONObject(), requireAuth = true) ?: return@withContext null
        val hdr = findFirstObjectByKey(resp, "activeAccountHeaderRenderer") ?: return@withContext null
        val name = extractRunsText(hdr.optJSONObject("accountName"))
        val handle = extractRunsText(hdr.optJSONObject("channelHandle"))
            .ifBlank { extractRunsText(hdr.optJSONObject("email")) }
        val avatar = bestThumbUrl(hdr.optJSONObject("accountPhoto"))
        if (name.isBlank() && handle.isBlank()) null
        else YtMusicAccountInfo(name = name, handle = handle, avatarUrl = avatar)
    }

    suspend fun fetchHomeShelves(): List<YtMusicHomeShelf> = withContext(Dispatchers.IO) {
        val allShelves = mutableListOf<YtMusicHomeShelf>()
        val seenTitles = mutableSetOf<String>()
        val firstResp = postMusic("browse", JSONObject().put("browseId", "FEmusic_home"), requireAuth = false)
            ?: return@withContext emptyList()
        parseShelves(firstResp).forEach { shelf ->
            if (seenTitles.add(shelf.title.lowercase())) allShelves.add(shelf)
        }
        // Follow continuation tokens using YouTube Music's own FEmusic_home order
        var token = findContinuationToken(firstResp)
        var hops = 0
        while (!token.isNullOrBlank() && hops < 6) {
            val contResp = postMusic("browse", JSONObject().put("continuation", token), requireAuth = false) ?: break
            parseShelves(contResp).forEach { shelf ->
                if (seenTitles.add(shelf.title.lowercase())) allShelves.add(shelf)
            }
            token = findContinuationToken(contResp)
            hops++
        }
        allShelves
    }

    fun isVideoOnlyShelfTitle(title: String): Boolean {
        val t = title.trim().lowercase()
        return t == "videos" ||
            t == "music videos" ||
            t.contains("music video") ||
            t.contains("related video") ||
            t.contains("recommended video")
    }

    fun isPodcastShelfTitle(title: String): Boolean {
        val t = title.trim().lowercase()
        return t == "podcasts" ||
            t == "podcast" ||
            t.contains("podcast") ||
            t.contains("episodes for you") ||
            t.contains("popular episodes") ||
            t.contains("shows for you")
    }

    fun filterShelves(
        shelves: List<YtMusicHomeShelf>,
        hideVideoSongs: Boolean,
        podcastsEnabled: Boolean = false
    ): List<YtMusicHomeShelf> {
        return shelves.mapNotNull { shelf ->
            if (hideVideoSongs && isVideoOnlyShelfTitle(shelf.title)) return@mapNotNull null
            if (!podcastsEnabled && isPodcastShelfTitle(shelf.title)) return@mapNotNull null
            val filtered = shelf.items.mapNotNull {
                it.resolveAudioOnly(hideVideoSongs = hideVideoSongs, podcastsEnabled = podcastsEnabled)
            }.distinctBy { "${it.kind}_${it.id}_${it.browseId}" }
            if (filtered.isEmpty() && shelf.items.isNotEmpty()) null
            else shelf.copy(items = filtered)
        }
    }

    fun filterArtistPage(
        page: YtMusicArtistPage,
        hideVideoSongs: Boolean,
        podcastsEnabled: Boolean = false
    ): YtMusicArtistPage {
        val filteredTop = page.topSongs.mapNotNull {
            it.resolveAudioOnly(hideVideoSongs = hideVideoSongs, podcastsEnabled = podcastsEnabled)
        }.distinctBy { it.id }
        val filteredShelves = page.shelves.mapNotNull { shelf ->
            if (hideVideoSongs && isVideoOnlyShelfTitle(shelf.title)) return@mapNotNull null
            if (!podcastsEnabled && isPodcastShelfTitle(shelf.title)) return@mapNotNull null
            val filtered = shelf.items.mapNotNull {
                it.resolveAudioOnly(hideVideoSongs = hideVideoSongs, podcastsEnabled = podcastsEnabled)
            }.distinctBy { "${it.kind}_${it.id}_${it.browseId}" }
            if (filtered.isEmpty() && shelf.items.isNotEmpty()) null
            else shelf.copy(items = filtered)
        }
        return page.copy(topSongs = filteredTop, shelves = filteredShelves)
    }

    fun filterCollectionPage(
        page: YtMusicCollectionPage,
        hideVideoSongs: Boolean,
        podcastsEnabled: Boolean = false
    ): YtMusicCollectionPage {
        val isPodcastPage = page.browseId.startsWith("MPSP", ignoreCase = true)
        val filteredTracks = page.tracks.mapNotNull { track ->
            val resolved = track.resolveAudioOnly(
                hideVideoSongs = hideVideoSongs,
                podcastsEnabled = podcastsEnabled || isPodcastPage
            )
            if (resolved != null) resolved
            else if (page.isAlbum && track.musicVideoType == null) track
            else null
        }.distinctBy { it.id }
        return page.copy(tracks = filteredTracks)
    }

    suspend fun fetchMoods(): List<YtMusicMood> = withContext(Dispatchers.IO) {
        val resp = postMusic("browse", JSONObject().put("browseId", "FEmusic_moods_and_genres"), requireAuth = false)
        val parsed = mutableListOf<YtMusicMood>()
        if (resp != null) {
            collectMoodButtons(resp, parsed)
        }
        val palette = listOf(
            0xFFD9382E, 0xFF3949AB, 0xFF00897B, 0xFF1E88E5,
            0xFF2E7D32, 0xFFE65100, 0xFFD81B60, 0xFF6A1B9A
        )
        if (parsed.isNotEmpty()) {
            parsed.distinctBy { it.title.lowercase() }.take(12).mapIndexed { idx, m ->
                if (isVibrantMoodColor(m.colorHex)) m else m.copy(colorHex = palette[idx % palette.size])
            }
        } else {
            emptyList()
        }
    }

    /**
     * Fetches the curated Mixes & Playlists (and/or tracks) inside a YouTube Music
     * "Find Your Mood" category (`FEmusic_moods_and_genres_category`), preserving all playlist artwork.
     */
    suspend fun fetchMoodCatalogue(mood: YtMusicMood, hideVideoSongs: Boolean = false): List<YtMusicItem> =
        withContext(Dispatchers.IO) {
            if (mood.browseId.isNotBlank() && mood.params.isNotBlank()) {
                val body = JSONObject().put("browseId", mood.browseId).put("params", mood.params)
                val resp = postMusic("browse", body, requireAuth = false)
                if (resp != null) {
                    val items = mutableListOf<YtMusicItem>()
                    collectTwoRowItems(resp, items)
                    collectResponsiveListItems(resp, items)
                    val filtered = items.mapNotNull { item ->
                        if (item.kind == YtMusicItemKind.SONG) item.resolveAudioOnly(hideVideoSongs) else item
                    }.distinctBy { "${it.kind}_${it.id}_${it.browseId}" }
                    if (filtered.isNotEmpty()) return@withContext filtered
                }
            }
            search(mood.title, OnlineSearchFilter.SONGS, hideVideoSongs = hideVideoSongs).songs
        }

    /** Populates cover artwork URLs for Mood tiles from their top curated playlist/mix in parallel. */
    suspend fun enrichMoodArtworks(moods: List<YtMusicMood>): List<YtMusicMood> = withContext(Dispatchers.IO) {
        if (moods.isEmpty()) return@withContext moods
        coroutineScope {
            moods.map { mood ->
                async(Dispatchers.IO) {
                    if (!mood.artworkUrl.isNullOrBlank() || mood.browseId.isBlank() || mood.params.isBlank()) {
                        mood
                    } else {
                        val thumb = runCatching {
                            val body = JSONObject().put("browseId", mood.browseId).put("params", mood.params)
                            val resp = postMusic("browse", body, requireAuth = false) ?: return@runCatching null
                            val items = mutableListOf<YtMusicItem>()
                            collectTwoRowItems(resp, items)
                            if (items.isEmpty()) collectResponsiveListItems(resp, items)
                            items.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl
                        }.getOrNull()
                        if (!thumb.isNullOrBlank()) mood.copy(artworkUrl = thumb) else mood
                    }
                }
            }.awaitAll()
        }
    }

    suspend fun fetchMoodTracks(mood: YtMusicMood, hideVideoSongs: Boolean = false): List<YtMusicItem> = withContext(Dispatchers.IO) {
        val catalogue = fetchMoodCatalogue(mood, hideVideoSongs = hideVideoSongs)
        val songs = catalogue.filter { it.kind == YtMusicItemKind.SONG }
        if (songs.isNotEmpty()) songs
        else search(mood.title, OnlineSearchFilter.SONGS, hideVideoSongs = hideVideoSongs).songs
    }

    suspend fun fetchLikedSongs(): List<YtMusicItem> = withContext(Dispatchers.IO) {
        if (!authStore.currentSession().isSignedIn) return@withContext emptyList()
        for (bid in listOf("VLLM", "LM", "FEmusic_liked_videos")) {
            val tracks = fetchCollectionTracks(bid, requireAuth = true)
            if (tracks.isNotEmpty()) return@withContext tracks
        }
        emptyList()
    }

    /** Likes or unlikes a track on the user's YouTube Music account when signed in. */
    suspend fun rateVideo(videoId: String, liked: Boolean): Boolean = withContext(Dispatchers.IO) {
        if (!authStore.currentSession().isSignedIn || videoId.isBlank()) return@withContext false
        val endpoint = if (liked) "like/like" else "like/removelike"
        val body = JSONObject().put("target", JSONObject().put("videoId", videoId))
        val resp = postMusic(endpoint, body, requireAuth = true) ?: return@withContext false
        !resp.has("error")
    }

    suspend fun fetchPlaylists(): List<YtMusicItem> = withContext(Dispatchers.IO) {
        if (!authStore.currentSession().isSignedIn) return@withContext emptyList()
        val found = mutableListOf<YtMusicItem>()
        for (bid in listOf("FEmusic_liked_playlists", "FEmusic_library_landing")) {
            val resp = postMusic("browse", JSONObject().put("browseId", bid), requireAuth = true) ?: continue
            parseShelves(resp).forEach { found.addAll(it.items) }
            collectTwoRowItems(resp, found)
            collectResponsiveListItems(resp, found)
        }
        found.filter {
            val b = it.browseId.orEmpty()
            it.kind == YtMusicItemKind.PLAYLIST || b.startsWith("VL") || b.startsWith("PL") || b == "LM"
        }.map { item ->
            val bid = (item.browseId ?: item.id).uppercase()
            val editableHeuristic = item.isEditable ||
                ((bid.startsWith("VLPL") || bid.startsWith("PL")) &&
                    !item.subtitle.contains("YouTube Music", ignoreCase = true))
            item.copy(isEditable = editableHeuristic)
        }.distinctBy { it.browseId ?: it.id }
    }

    suspend fun fetchLibraryAlbums(): List<YtMusicItem> = withContext(Dispatchers.IO) {
        if (!authStore.currentSession().isSignedIn) return@withContext emptyList()
        val found = mutableListOf<YtMusicItem>()
        for (bid in listOf("FEmusic_liked_albums", "FEmusic_library_landing")) {
            val firstResp = postMusic("browse", JSONObject().put("browseId", bid), requireAuth = true) ?: continue
            collectTwoRowItems(firstResp, found)
            collectResponsiveListItems(firstResp, found)
            var token = findContinuationToken(firstResp)
            var hops = 0
            while (!token.isNullOrBlank() && hops < 2) {
                val cont = postMusic("browse", JSONObject().put("continuation", token), requireAuth = true) ?: break
                collectTwoRowItems(cont, found)
                collectResponsiveListItems(cont, found)
                token = findContinuationToken(cont)
                hops++
            }
        }
        found.filter { item ->
            val b = item.browseId.orEmpty()
            item.kind == YtMusicItemKind.ALBUM ||
                b.startsWith("MPRE") ||
                b.startsWith("OLAK") ||
                b.startsWith("VLOLAK") ||
                item.subtitle.contains("Album", ignoreCase = true) ||
                item.subtitle.contains("Single", ignoreCase = true) ||
                item.subtitle.contains("EP", ignoreCase = true)
        }.distinctBy { it.browseId ?: it.id }
    }

    suspend fun fetchLibraryArtists(): List<YtMusicItem> = withContext(Dispatchers.IO) {
        if (!authStore.currentSession().isSignedIn) return@withContext emptyList()
        val found = mutableListOf<YtMusicItem>()
        for (bid in listOf("FEmusic_library_corpus_artists", "FEmusic_library_corpus_track_artists")) {
            val firstResp = postMusic("browse", JSONObject().put("browseId", bid), requireAuth = true) ?: continue
            collectTwoRowItems(firstResp, found)
            collectResponsiveListItems(firstResp, found)
            var token = findContinuationToken(firstResp)
            var hops = 0
            while (!token.isNullOrBlank() && hops < 2) {
                val cont = postMusic("browse", JSONObject().put("continuation", token), requireAuth = true) ?: break
                collectTwoRowItems(cont, found)
                collectResponsiveListItems(cont, found)
                token = findContinuationToken(cont)
                hops++
            }
        }
        found.filter {
            val b = it.browseId.orEmpty()
            it.kind == YtMusicItemKind.ARTIST || b.startsWith("UC")
        }.distinctBy { it.browseId ?: it.id }
    }

    suspend fun subscribeChannel(channelId: String, subscribe: Boolean): Boolean = withContext(Dispatchers.IO) {
        if (!authStore.currentSession().isSignedIn || channelId.isBlank()) return@withContext false
        val endpoint = if (subscribe) "subscription/subscribe" else "subscription/unsubscribe"
        val body = JSONObject().put("channelIds", JSONArray().put(channelId.trim()))
        val resp = postMusic(endpoint, body, requireAuth = true) ?: return@withContext false
        !resp.has("error")
    }

    suspend fun createPlaylist(title: String, privacyStatus: String = "PRIVATE"): String? =
        withContext(Dispatchers.IO) {
            if (!authStore.session.value.isSignedIn || title.isBlank()) return@withContext null
            val body = JSONObject()
                .put("title", title.trim())
                .put("privacyStatus", privacyStatus)
            val resp = postMusic("playlist/create", body, requireAuth = true) ?: return@withContext null
            resp.optString("playlistId").trim().takeIf { it.isNotBlank() }
        }

    suspend fun addVideosToPlaylist(playlistId: String, videoIds: List<String>): Boolean =
        withContext(Dispatchers.IO) {
            if (!authStore.currentSession().isSignedIn) return@withContext false
            val cleanId = playlistId.trim().removePrefix("VL")
            val validIds = videoIds.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            if (cleanId.isBlank()) return@withContext false
            if (validIds.isEmpty()) return@withContext true

            var allSucceeded = true
            validIds.chunked(50).forEach { chunk ->
                val actions = JSONArray()
                chunk.forEach { vid ->
                    actions.put(
                        JSONObject()
                            .put("action", "ACTION_ADD_VIDEO")
                            .put("addedVideoId", vid)
                    )
                }
                val body = JSONObject()
                    .put("playlistId", cleanId)
                    .put("actions", actions)
                val resp = postMusic("browse/edit_playlist", body, requireAuth = true)
                val status = resp?.optString("status").orEmpty()
                if (resp == null || resp.has("error") || (status.isNotBlank() && !status.equals("STATUS_SUCCEEDED", true))) {
                    allSucceeded = false
                }
            }
            allSucceeded
        }

    /** Adds one video to a YT Music playlist and returns (succeeded, addedSetVideoId). */
    suspend fun addVideoToPlaylistWithSetId(playlistId: String, videoId: String): Pair<Boolean, String?> =
        withContext(Dispatchers.IO) {
            if (!authStore.currentSession().isSignedIn) return@withContext (false to null)
            val cleanId = playlistId.trim().removePrefix("VL")
            val cleanVid = videoId.trim()
            if (cleanId.isBlank() || cleanVid.isBlank()) return@withContext (false to null)
            val body = JSONObject()
                .put("playlistId", cleanId)
                .put(
                    "actions",
                    JSONArray().put(
                        JSONObject()
                            .put("action", "ACTION_ADD_VIDEO")
                            .put("addedVideoId", cleanVid)
                    )
                )
            val resp = postMusic("browse/edit_playlist", body, requireAuth = true)
                ?: return@withContext (false to null)
            if (resp.has("error")) return@withContext (false to null)
            val setId = resp.optJSONArray("playlistEditResults")
                ?.optJSONObject(0)
                ?.optJSONObject("playlistEditVideoAddedResultData")
                ?.optString("setVideoId")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
            true to setId
        }

    suspend fun removeVideoFromPlaylist(
        playlistId: String,
        videoId: String,
        setVideoId: String
    ): Boolean = withContext(Dispatchers.IO) {
        if (!authStore.currentSession().isSignedIn) return@withContext false
        val cleanId = playlistId.trim().removePrefix("VL")
        if (cleanId.isBlank() || videoId.isBlank() || setVideoId.isBlank()) return@withContext false
        val action = JSONObject()
            .put("action", "ACTION_REMOVE_VIDEO")
            .put("removedVideoId", videoId.trim())
            .put("setVideoId", setVideoId.trim())
        val body = JSONObject()
            .put("playlistId", cleanId)
            .put("actions", JSONArray().put(action))
        val resp = postMusic("browse/edit_playlist", body, requireAuth = true) ?: return@withContext false
        !resp.has("error")
    }

    suspend fun moveVideoInPlaylist(
        playlistId: String,
        movedSetVideoId: String,
        successorSetVideoId: String?
    ): Boolean = withContext(Dispatchers.IO) {
        if (!authStore.currentSession().isSignedIn) return@withContext false
        val cleanId = playlistId.trim().removePrefix("VL")
        if (cleanId.isBlank() || movedSetVideoId.isBlank()) return@withContext false
        val action = JSONObject()
            .put("action", "ACTION_MOVE_VIDEO_BEFORE")
            .put("setVideoId", movedSetVideoId.trim())
            .apply {
                if (!successorSetVideoId.isNullOrBlank()) {
                    put("movedSetVideoIdSuccessor", successorSetVideoId.trim())
                }
            }
        val body = JSONObject()
            .put("playlistId", cleanId)
            .put("actions", JSONArray().put(action))
        val resp = postMusic("browse/edit_playlist", body, requireAuth = true) ?: return@withContext false
        !resp.has("error")
    }

    suspend fun renamePlaylistRemote(playlistId: String, newName: String): Boolean =
        withContext(Dispatchers.IO) {
            if (!authStore.currentSession().isSignedIn) return@withContext false
            val cleanId = playlistId.trim().removePrefix("VL")
            val trimmed = newName.trim()
            if (cleanId.isBlank() || trimmed.isBlank()) return@withContext false
            val action = JSONObject()
                .put("action", "ACTION_SET_PLAYLIST_NAME")
                .put("playlistName", trimmed)
            val body = JSONObject()
                .put("playlistId", cleanId)
                .put("actions", JSONArray().put(action))
            val resp = postMusic("browse/edit_playlist", body, requireAuth = true) ?: return@withContext false
            !resp.has("error")
        }

    suspend fun deletePlaylistRemote(playlistId: String): Boolean = withContext(Dispatchers.IO) {
        if (!authStore.currentSession().isSignedIn) return@withContext false
        val cleanId = playlistId.trim().removePrefix("VL")
        if (cleanId.isBlank()) return@withContext false
        val body = JSONObject().put("playlistId", cleanId)
        val resp = postMusic("playlist/delete", body, requireAuth = true) ?: return@withContext false
        !resp.has("error")
    }

    internal fun buildCollaborationEditBody(
        playlistId: String,
        enable: Boolean,
        setPrivacyUnlisted: Boolean = false
    ): JSONObject {
        val cleanId = playlistId.trim().removePrefix("VL")
        val actions = JSONArray()
        if (enable) {
            if (setPrivacyUnlisted) {
                actions.put(
                    JSONObject()
                        .put("action", "ACTION_SET_PLAYLIST_PRIVACY")
                        .put("playlistPrivacy", "UNLISTED")
                )
            }
            actions.put(JSONObject().put("action", "ACTION_CREATE_COLLABORATION_INVITE_LINK"))
        } else {
            actions.put(
                JSONObject()
                    .put("action", "ACTION_SET_CLOSED_TO_CONTRIBUTIONS")
                    .put("closedToContributions", true)
            )
        }
        return JSONObject()
            .put("playlistId", cleanId)
            .put("actions", actions)
    }

    internal fun buildJoinCollaborationBody(playlistId: String, joinToken: String): JSONObject {
        val cleanId = playlistId.trim().removePrefix("VL")
        val action = JSONObject()
            .put("action", "ACTION_JOIN_COLLABORATION")
            .put("joinCollaborationToken", joinToken.trim())
        return JSONObject()
            .put("playlistId", cleanId)
            .put("actions", JSONArray().put(action))
    }

    /**
     * Enables collaboration on an owned YouTube Music playlist and returns the shareable invite URL
     * (`?list=...&jct=...`). If YouTube rejects creating a link because the playlist is Private,
     * automatically switches it to Unlisted and retries so collaboration works cleanly.
     */
    suspend fun enablePlaylistCollaboration(playlistId: String): YtCollaborationResult =
        withContext(Dispatchers.IO) {
            if (!authStore.currentSession().isSignedIn) {
                return@withContext YtCollaborationResult(false, errorMessage = "Sign in with Google to collaborate on playlists.")
            }
            val cleanId = playlistId.trim().removePrefix("VL")
            if (cleanId.isBlank()) {
                return@withContext YtCollaborationResult(false, errorMessage = "Invalid playlist ID.")
            }

            fun parseInvite(resp: JSONObject?): YtCollaborationResult? {
                if (resp == null || resp.has("error")) return null
                val inviteRaw = resp.optString("collaborationInviteLink").trim()
                val statusOk = resp.optString("status").contains("SUCCEEDED", ignoreCase = true) || inviteRaw.isNotBlank()
                if (!statusOk || inviteRaw.isBlank()) return null
                val inviteUrl = when {
                    inviteRaw.startsWith("http", ignoreCase = true) -> inviteRaw
                    inviteRaw.startsWith("/") -> "$MUSIC_ORIGIN$inviteRaw"
                    else -> "$MUSIC_ORIGIN/playlist?list=$cleanId&jct=$inviteRaw"
                }
                val jct = runCatching {
                    android.net.Uri.parse(inviteUrl).getQueryParameter("jct")
                }.getOrNull()?.takeIf { it.isNotBlank() }
                    ?: Regex("""(?:[?&]|^)jct=([^&\s]+)""").find(inviteUrl)?.groupValues?.getOrNull(1)
                return YtCollaborationResult(success = true, inviteUrl = inviteUrl, joinToken = jct)
            }

            val directResp = postMusic(
                "browse/edit_playlist",
                buildCollaborationEditBody(cleanId, enable = true, setPrivacyUnlisted = false),
                requireAuth = true
            )
            parseInvite(directResp)?.let { return@withContext it }

            val unlistedResp = postMusic(
                "browse/edit_playlist",
                buildCollaborationEditBody(cleanId, enable = true, setPrivacyUnlisted = true),
                requireAuth = true
            )
            parseInvite(unlistedResp)?.let { return@withContext it }

            YtCollaborationResult(
                success = false,
                errorMessage = "Could not create a collaboration invite link on YouTube Music."
            )
        }

    suspend fun disablePlaylistCollaboration(playlistId: String): Boolean =
        withContext(Dispatchers.IO) {
            if (!authStore.currentSession().isSignedIn) return@withContext false
            val cleanId = playlistId.trim().removePrefix("VL")
            if (cleanId.isBlank()) return@withContext false
            val resp = postMusic(
                "browse/edit_playlist",
                buildCollaborationEditBody(cleanId, enable = false),
                requireAuth = true
            ) ?: return@withContext false
            !resp.has("error") && resp.optString("status").contains("SUCCEEDED", ignoreCase = true)
        }

    suspend fun joinCollaborativePlaylist(playlistId: String, joinToken: String): Boolean =
        withContext(Dispatchers.IO) {
            if (!authStore.currentSession().isSignedIn) return@withContext false
            val cleanId = playlistId.trim().removePrefix("VL")
            val cleanToken = joinToken.trim()
            if (cleanId.isBlank() || cleanToken.isBlank()) return@withContext false
            val resp = postMusic(
                "browse/edit_playlist",
                buildJoinCollaborationBody(cleanId, cleanToken),
                requireAuth = true
            ) ?: return@withContext false
            !resp.has("error")
        }

    suspend fun fetchCollectionTracks(browseId: String, requireAuth: Boolean = false): List<YtMusicItem> =
        withContext(Dispatchers.IO) {
            fetchCollectionPage(browseId, requireAuth = requireAuth).tracks
        }

    suspend fun fetchCollectionPage(
        browseId: String,
        fallbackTitle: String = "",
        fallbackSubtitle: String = "",
        fallbackArtwork: String? = null,
        requireAuth: Boolean = false,
        followContinuations: Boolean = true
    ): YtMusicCollectionPage = withContext(Dispatchers.IO) {
        val normalizedId = when {
            browseId.startsWith("PL") || browseId.startsWith("OLAK") || browseId.startsWith("RD") || browseId == "LM" -> "VL$browseId"
            else -> browseId
        }
        val body = JSONObject().put("browseId", normalizedId)
        var resp = postMusic("browse", body, requireAuth = requireAuth)
        if (resp == null && normalizedId != browseId) {
            resp = postMusic("browse", JSONObject().put("browseId", browseId), requireAuth = requireAuth)
        }
        resp ?: return@withContext YtMusicCollectionPage(
            browseId = browseId,
            title = fallbackTitle,
            subtitle = fallbackSubtitle,
            artworkUrl = fallbackArtwork
        )

        val editableHeaderWrapper = findFirstObjectByKey(resp, "musicEditablePlaylistDetailHeaderRenderer")
        val header = findFirstObjectByKey(resp, "musicResponsiveHeaderRenderer")
            ?: findFirstObjectByKey(resp, "musicDetailHeaderRenderer")
            ?: editableHeaderWrapper
                ?.optJSONObject("header")
                ?.let { h ->
                    h.optJSONObject("musicResponsiveHeaderRenderer") ?: h.optJSONObject("musicDetailHeaderRenderer")
                }
        val title = extractRunsText(header?.optJSONObject("title")).trim().ifBlank { fallbackTitle }
        val subtitle = extractRunsText(header?.optJSONObject("subtitle")).trim().ifBlank { fallbackSubtitle }
        val secondSubtitle = extractRunsText(header?.optJSONObject("secondSubtitle")).trim()
        val artist = extractRunsText(header?.optJSONObject("straplineTextOne")).trim()
            .ifBlank { subtitle.split(" • ").firstOrNull { !it.equals("Album", true) && !it.equals("Single", true) && !it.equals("EP", true) && !it.equals("Playlist", true) && !it.equals("Podcast", true) }.orEmpty() }
        val year = Regex("""\b(19|20)\d{2}\b""").find(subtitle)?.value?.toIntOrNull() ?: 0
        val art = upgradeThumb(
            bestThumbUrl(header?.optJSONObject("thumbnail")?.optJSONObject("musicThumbnailRenderer")?.optJSONObject("thumbnail"))
                ?: bestThumbUrl(header?.optJSONObject("thumbnail")?.optJSONObject("croppedSquareThumbnailRenderer")?.optJSONObject("thumbnail"))
                ?: bestThumbUrl(findFirstObjectByKey(header?.optJSONObject("thumbnail"), "thumbnail"))
        ) ?: fallbackArtwork

        // Collaborator metadata (returned by YT Music when a playlist is collaborative)
        val collabText = extractRunsText(findFirstObjectByKey(header, "collaborators")?.optJSONObject("text"))
            .ifBlank {
                val strapRuns = extractRunsText(header?.optJSONObject("straplineTextOne"))
                if (strapRuns.contains(" and ", ignoreCase = true) && strapRuns.contains("other", ignoreCase = true)) strapRuns else ""
            }
            .trim()
            .takeIf { it.isNotBlank() }
        val collabAvatars = buildList {
            val arr = findFirstObjectByKey(header, "collaborators")?.optJSONArray("avatars")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    bestThumbUrl(arr.optJSONObject(i))?.let(::add)
                }
            }
        }
        val isCollaborativeFlag = collabText != null ||
            findFirstStringByKey(resp, "collaborationInviteLink") != null ||
            findFirstStringByKey(editableHeaderWrapper, "collaboratorSettingsEndpoint") != null ||
            resp.toString().contains("ACTION_SET_CLOSED_TO_CONTRIBUTIONS", ignoreCase = true)

        val items = mutableListOf<YtMusicItem>()
        val rawSuggestions = mutableListOf<YtMusicItem>()

        // Strictly collect ONLY from the primary playlist/album/podcast track container
        // so YT Music's trailing "Suggestions" / "Related" sections & sectionList continuations
        // NEVER leak random recommended songs into playlist tracks or imports.
        val playlistShelf = findFirstObjectByKey(resp, "musicPlaylistShelfRenderer")
        val fallbackShelf = if (playlistShelf == null) {
            findFirstObjectByKey(resp, "musicShelfRenderer")?.takeUnless { shelf ->
                val st = extractRunsText(shelf.optJSONObject("title")).trim()
                st.contains("suggest", ignoreCase = true) ||
                    st.contains("recommend", ignoreCase = true) ||
                    st.contains("related", ignoreCase = true)
            }
        } else null
        val hasAnyMusicShelf = findFirstObjectByKey(resp, "musicShelfRenderer") != null
        val primaryTrackShelf = playlistShelf ?: fallbackShelf

        if (primaryTrackShelf != null) {
            collectResponsiveListItems(primaryTrackShelf, items)
            collectMultiRowListItems(primaryTrackShelf, items, fallbackShowName = title, fallbackShowArt = art)
            if (followContinuations) {
                var token = extractContinuationFromNode(primaryTrackShelf)
                var hops = 0
                while (!token.isNullOrBlank() && hops < 12) {
                    val cont = postMusic("browse", JSONObject().put("continuation", token), requireAuth = requireAuth) ?: break
                    val contShelf = cont.optJSONObject("continuationContents")
                        ?.let { cc ->
                            cc.optJSONObject("musicPlaylistShelfContinuation")
                                ?: cc.optJSONObject("musicShelfContinuation")
                        }
                        ?: findFirstObjectByKey(cont, "musicPlaylistShelfContinuation")
                        ?: findFirstObjectByKey(cont, "musicShelfContinuation")
                    if (contShelf != null) {
                        collectResponsiveListItems(contShelf, items)
                        collectMultiRowListItems(contShelf, items, fallbackShowName = title, fallbackShowArt = art)
                        token = extractContinuationFromNode(contShelf)
                    } else {
                        break
                    }
                    hops++
                }
            }
        } else if (!hasAnyMusicShelf) {
            collectResponsiveListItems(resp, items)
            collectMultiRowListItems(resp, items, fallbackShowName = title, fallbackShowArt = art)
        }

        // Separately inspect any explicit Suggestions shelf / sectionListRenderer continuation (for playlist suggestions UI)
        collectCollectionSuggestions(resp, primaryTrackShelf, rawSuggestions, requireAuth = requireAuth)

        val rawSongs = items.filter { it.id.isNotBlank() && it.kind == YtMusicItemKind.SONG }
            .distinctBy { it.id }
        val effectiveArt = art ?: rawSongs.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl
        val songs = rawSongs
            .map { s ->
                s.copy(
                    artworkUrl = s.artworkUrl ?: effectiveArt,
                    album = s.album.ifBlank { title },
                    artist = if (s.artist == "Unknown Artist" && artist.isNotBlank()) artist else s.artist
                )
            }
        val trackIdsSet = songs.mapTo(HashSet()) { it.id }
        val cleanSuggestions = rawSuggestions
            .filter { it.id.isNotBlank() && it.kind == YtMusicItemKind.SONG && it.id !in trackIdsSet }
            .distinctBy { it.id }
            .take(20)
        val combinedSubtitle = listOf(collabText, subtitle, secondSubtitle).filterNotNull().filter { it.isNotBlank() }.distinct().joinToString(" • ")
        val headerEditable = findFirstStringByKey(resp, "deletePlaylistEndpoint") != null ||
            findFirstStringByKey(resp, "playlistEditorEndpoint") != null ||
            songs.any { !it.setVideoId.isNullOrBlank() }
        YtMusicCollectionPage(
            browseId = browseId,
            title = title,
            artist = artist,
            subtitle = combinedSubtitle,
            year = year,
            artworkUrl = effectiveArt,
            tracks = songs,
            suggestedTracks = cleanSuggestions,
            isAlbum = !normalizedId.startsWith("MPSP", ignoreCase = true) &&
                (normalizedId.startsWith("MPRE") || subtitle.contains("Album", true) || subtitle.contains("Single", true)),
            isEditable = !normalizedId.startsWith("MPRE") && !normalizedId.startsWith("MPSP", ignoreCase = true) && headerEditable,
            isCollaborative = isCollaborativeFlag,
            collaboratorsText = collabText,
            collaboratorAvatars = collabAvatars
        )
    }

    private fun extractContinuationFromNode(node: JSONObject?): String? {
        node ?: return null
        val directConts = node.optJSONArray("continuations")
        if (directConts != null) {
            for (i in 0 until directConts.length()) {
                val c = directConts.optJSONObject(i) ?: continue
                c.optJSONObject("nextContinuationData")?.optString("continuation")?.takeIf { it.isNotBlank() }?.let { return it }
                c.optJSONObject("nextRadioContinuationData")?.optString("continuation")?.takeIf { it.isNotBlank() }?.let { return it }
                c.optJSONObject("reloadContinuationData")?.optString("continuation")?.takeIf { it.isNotBlank() }?.let { return it }
            }
        }
        return findContinuationToken(node.optJSONObject("contents"))
            ?: findContinuationToken(node.optJSONArray("contents"))
    }

    private suspend fun collectCollectionSuggestions(
        resp: JSONObject,
        primaryTrackShelf: JSONObject?,
        out: MutableList<YtMusicItem>,
        requireAuth: Boolean
    ) {
        val secondarySection = resp.optJSONObject("contents")
            ?.optJSONObject("twoColumnBrowseResultsRenderer")
            ?.optJSONObject("secondaryContents")
            ?.optJSONObject("sectionListRenderer")
            ?: findFirstObjectByKey(resp, "sectionListRenderer")

        val secContents = secondarySection?.optJSONArray("contents")
        if (secContents != null) {
            for (i in 0 until secContents.length()) {
                val entry = secContents.optJSONObject(i) ?: continue
                val shelf = entry.optJSONObject("musicShelfRenderer") ?: continue
                if (shelf === primaryTrackShelf) continue
                val shelfTitle = extractRunsText(shelf.optJSONObject("title")).trim()
                if (shelfTitle.contains("suggest", ignoreCase = true) ||
                    shelfTitle.contains("recommend", ignoreCase = true) ||
                    i > 0
                ) {
                    collectResponsiveListItems(shelf, out)
                }
            }
        }

        if (out.isEmpty()) {
            val secToken = extractContinuationFromNode(secondarySection)
            if (!secToken.isNullOrBlank()) {
                val contResp = postMusic("browse", JSONObject().put("continuation", secToken), requireAuth = requireAuth)
                if (contResp != null) {
                    val shelf = findFirstObjectByKey(contResp, "musicShelfRenderer")
                    if (shelf != null) {
                        collectResponsiveListItems(shelf, out)
                    }
                }
            }
        }
    }

    private fun findFirstStringByKey(node: Any?, key: String): String? {
        when (node) {
            is JSONObject -> {
                if (node.has(key)) return key
                val keys = node.keys()
                while (keys.hasNext()) {
                    findFirstStringByKey(node.opt(keys.next()), key)?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findFirstStringByKey(node.opt(i), key)?.let { return it }
                }
            }
        }
        return null
    }

    suspend fun fetchArtistPage(
        browseId: String,
        fallbackName: String = "",
        fallbackBanner: String? = null
    ): YtMusicArtistPage = withContext(Dispatchers.IO) {
        val resp = postMusic("browse", JSONObject().put("browseId", browseId), requireAuth = false)
            ?: return@withContext YtMusicArtistPage(browseId = browseId, name = fallbackName, bannerUrl = fallbackBanner)

        val header = findFirstObjectByKey(resp, "musicImmersiveHeaderRenderer")
            ?: findFirstObjectByKey(resp, "musicVisualHeaderRenderer")
            ?: findFirstObjectByKey(resp, "musicHeaderRenderer")
        val name = extractRunsText(header?.optJSONObject("title")).trim().ifBlank { fallbackName }
        val banner = upgradeThumb(
            bestThumbUrl(header?.optJSONObject("thumbnail")?.optJSONObject("musicThumbnailRenderer")?.optJSONObject("thumbnail"))
                ?: bestThumbUrl(header?.optJSONObject("foregroundThumbnail")?.optJSONObject("musicThumbnailRenderer")?.optJSONObject("thumbnail"))
        ) ?: fallbackBanner
        val description = extractRunsText(header?.optJSONObject("description")).trim()
        val subRenderer = header?.optJSONObject("subscriptionButton")
            ?.optJSONObject("subscribeButtonRenderer")
        val subscribed = subRenderer?.optBoolean("subscribed", false) == true
        val subscribers = extractRunsText(subRenderer?.optJSONObject("subscriberCountText")).ifBlank {
            extractRunsText(subRenderer?.optJSONObject("longSubscriberCountText"))
        }
        val monthlyListeners = extractRunsText(header?.optJSONObject("monthlyListenerCount")).trim()

        // Top songs live inside musicShelfRenderer
        val topSongs = mutableListOf<YtMusicItem>()
        findFirstObjectByKey(resp, "musicShelfRenderer")?.let { shelf ->
            collectResponsiveListItems(shelf, topSongs)
        }
        val distinctTop = topSongs.filter { it.kind == YtMusicItemKind.SONG && it.id.isNotBlank() }.distinctBy { it.id }

        // Albums, Singles & EPs, Featured on, Playlists, Fans might also like
        val rawShelves = parseShelves(resp).map { s ->
            YtMusicArtistShelf(
                title = s.title,
                items = s.items,
                isSongList = s.isSongList,
                browseId = s.browseId,
                params = s.params
            )
        }

        YtMusicArtistPage(
            browseId = browseId,
            name = name,
            bannerUrl = banner,
            description = description,
            subscribers = subscribers,
            monthlyListeners = monthlyListeners,
            topSongs = distinctTop,
            shelves = rawShelves,
            isSubscribed = subscribed
        )
    }

    /**
     * Fetches the expanded list for an artist/home "Show all" shelf endpoint (`browseId` + optional `params`).
     */
    suspend fun fetchBrowseItems(browseId: String, params: String? = null): List<YtMusicItem> =
        withContext(Dispatchers.IO) {
            if (browseId.isBlank()) return@withContext emptyList()
            val body = JSONObject().put("browseId", browseId).apply {
                if (!params.isNullOrBlank()) put("params", params)
            }
            val resp = postMusic("browse", body, requireAuth = false) ?: return@withContext emptyList()
            val collected = mutableListOf<YtMusicItem>()
            collectTwoRowItems(resp, collected)
            collectResponsiveListItems(resp, collected)
            var token = findContinuationToken(resp)
            var hops = 0
            while (!token.isNullOrBlank() && hops < 2) {
                val cont = postMusic("browse", JSONObject().put("continuation", token), requireAuth = false) ?: break
                collectTwoRowItems(cont, collected)
                collectResponsiveListItems(cont, collected)
                token = findContinuationToken(cont)
                hops++
            }
            collected.distinctBy { "${it.kind}_${it.id}_${it.browseId}" }
        }

    /**
     * Resolves a direct playable audio URL from YouTube's InnerTube `/player` endpoint
     * (zero addons required — verified live against `www.youtube.com`).
     *
     * Prioritizes `ANDROID_VR` first (never letting `IOS` win a latency race ahead of `ANDROID_VR`),
     * then falls back sequentially to `ANDROID`, secondary `ANDROID_VR`, and `IOS`.
     * When [excludedUrls] is non-empty (e.g. after a playback open error), already-failed URLs are
     * skipped and remaining candidates are verified with a lightweight byte-range check.
     */
    suspend fun resolveDirectAudioStream(
        videoId: String,
        excludedUrls: Set<String> = emptySet(),
        verifyFullStream: Boolean = false
    ): YtMusicDirectStream? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null
        val visionOsClient = StreamPlayerClient.visionOs()
        val orderedClients = listOf(
            PlayerClientSpec(
                key = "ANDROID_VR_165",
                name = "ANDROID_VR",
                version = "1.65.10",
                clientId = "28",
                host = YOUTUBE_ORIGIN,
                userAgent = StreamPlayerClient.ANDROID_VR_165.userAgent,
                sdkVersion = 32,
                deviceMake = "Oculus",
                deviceModel = "Quest 3",
                osName = "Android",
                osVersion = "12L"
            ),
            PlayerClientSpec(
                key = "ANDROID_20",
                name = "ANDROID",
                version = "20.10.38",
                clientId = "3",
                host = YOUTUBE_ORIGIN,
                userAgent = StreamPlayerClient.ANDROID_20.userAgent,
                sdkVersion = 34,
                osName = "Android",
                osVersion = "14"
            ),
            PlayerClientSpec(
                key = "VISIONOS_0_1",
                name = "VISIONOS",
                version = visionOsClient.clientVersion,
                clientId = "101",
                host = YOUTUBE_ORIGIN,
                userAgent = visionOsClient.userAgent,
                deviceMake = "Apple",
                deviceModel = "RealityDevice14,1",
                osName = "visionOS",
                osVersion = "1.3.21O771"
            ),
            PlayerClientSpec(
                key = "ANDROID_MUSIC_8",
                name = "ANDROID_MUSIC",
                version = StreamPlayerClient.ANDROID_MUSIC.clientVersion,
                clientId = "21",
                host = MUSIC_ORIGIN,
                userAgent = StreamPlayerClient.ANDROID_MUSIC.userAgent,
                sdkVersion = 35,
                deviceMake = "Google",
                deviceModel = "Pixel 9 Pro",
                osName = "Android",
                osVersion = "15"
            ),
            PlayerClientSpec(
                key = "ANDROID_21",
                name = "ANDROID",
                version = StreamPlayerClient.ANDROID_21.clientVersion,
                clientId = "3",
                host = YOUTUBE_ORIGIN,
                userAgent = StreamPlayerClient.ANDROID_21.userAgent,
                sdkVersion = 35,
                deviceMake = "Google",
                deviceModel = "Pixel 9 Pro",
                osName = "Android",
                osVersion = "15"
            ),
            PlayerClientSpec(
                key = "ANDROID_VR_143",
                name = "ANDROID_VR",
                version = "1.43.32",
                clientId = "28",
                host = YOUTUBE_ORIGIN,
                userAgent = StreamPlayerClient.ANDROID_VR_143.userAgent,
                sdkVersion = 32,
                deviceMake = "Oculus",
                deviceModel = "Quest 3",
                osName = "Android",
                osVersion = "12L"
            ),
            PlayerClientSpec(
                key = "IOS_21",
                name = "IOS",
                version = StreamPlayerClient.IOS_21.clientVersion,
                clientId = "5",
                host = YOUTUBE_ORIGIN,
                userAgent = StreamPlayerClient.IOS_21.userAgent,
                deviceMake = "Apple",
                deviceModel = "iPhone16,2",
                osName = "iPhone",
                osVersion = "18.3.2.22D82"
            ),
            PlayerClientSpec(
                key = "IOS_2010",
                name = "IOS",
                version = StreamPlayerClient.IOS_20.clientVersion,
                clientId = "5",
                host = YOUTUBE_ORIGIN,
                userAgent = StreamPlayerClient.IOS_20.userAgent,
                deviceMake = "Apple",
                deviceModel = "iPhone16,2",
                osName = "iPhone",
                osVersion = "18.3.2.22D82"
            ),
            PlayerClientSpec(
                key = "TVHTML5",
                name = "TVHTML5",
                version = StreamPlayerClient.TVHTML5.clientVersion,
                clientId = "7",
                host = YOUTUBE_ORIGIN,
                userAgent = StreamPlayerClient.TVHTML5.userAgent,
                origin = YOUTUBE_ORIGIN
            )
        )

        val pref = preferredStreamClientKey
        val shouldVerifyReachability = verifyFullStream || excludedUrls.isNotEmpty()

        // Fast path: hedge ANDROID_VR_165 with distinct client family ANDROID_20 after 150ms
        // (or immediately if primary returns null) so carrier/IP blocks fail over immediately
        if (!shouldVerifyReachability) {
            val vrPrimary = orderedClients[0]
            val androidSecondary = orderedClients[1]
            val primary = if (pref == androidSecondary.key) androidSecondary else vrPrimary
            val secondary = if (pref == androidSecondary.key) vrPrimary else androidSecondary
            val triggerSecondary = CompletableDeferred<Unit>()
            val hedgedWinner = coroutineScope {
                val timerJob = launch {
                    delay(150L)
                    triggerSecondary.complete(Unit)
                }
                val primaryDef = async(Dispatchers.IO) {
                    val res = fetchPlayerAudioCandidatesForClient(videoId, primary, excludedUrls, allowVisitorResolve = false).firstOrNull()
                    if (res == null) triggerSecondary.complete(Unit)
                    res?.let { primary.key to it }
                }
                val secondaryDef = async(Dispatchers.IO) {
                    triggerSecondary.await()
                    fetchPlayerAudioCandidatesForClient(videoId, secondary, excludedUrls, allowVisitorResolve = false).firstOrNull()?.let { secondary.key to it }
                }
                try {
                    val firstDone = select<Pair<String, YtMusicDirectStream>?> {
                        primaryDef.onAwait { res ->
                            res ?: secondaryDef.await()
                        }
                        secondaryDef.onAwait { res ->
                            res ?: primaryDef.await()
                        }
                    }
                    if (firstDone != null) {
                        preferredStreamClientKey = firstDone.first
                    }
                    firstDone?.second
                } finally {
                    timerJob.cancel()
                    primaryDef.cancel()
                    secondaryDef.cancel()
                }
            }
            if (hedgedWinner != null) {
                com.nivak.player.data.addons.StreamTransportRegistry.declareHeaders(hedgedWinner.url, hedgedWinner.headers)
                return@withContext hedgedWinner
            }
        }

        // Resolve visitorData once if missing on fallback retries so mobile carrier IPs succeed cleanly
        val allowVisitorResolve = cachedAnonVisitorData == null
        val fallbackClients = if (!shouldVerifyReachability) orderedClients.drop(2) else orderedClients
        var attemptedIpv4Trial = false
        for (client in fallbackClients) {
            val candidates = fetchPlayerAudioCandidatesForClient(
                videoId = videoId,
                spec = client,
                excludedUrls = excludedUrls,
                allowVisitorResolve = allowVisitorResolve
            )
            if (candidates.isEmpty()) continue
            if (shouldVerifyReachability) {
                var sawRefused = false
                for (candidate in candidates.take(2)) {
                    when (probeStream(candidate.url, candidate.headers)) {
                        StreamProbeResult.OK -> {
                            preferredStreamClientKey = client.key
                            com.nivak.player.data.addons.StreamTransportRegistry.declareHeaders(candidate.url, candidate.headers)
                            return@withContext candidate
                        }
                        StreamProbeResult.REFUSED -> sawRefused = true
                        StreamProbeResult.UNREACHABLE -> Unit
                    }
                }
                // Dual-stack IPv4/IPv6 mismatch fix: retry this client once with YouTube pinned to IPv4
                if (sawRefused && !attemptedIpv4Trial && YouTubeAddressFamilyGuard.beginIpv4Trial()) {
                    attemptedIpv4Trial = true
                    var ipv4Success = false
                    try {
                        val ipv4Candidates = fetchPlayerAudioCandidatesForClient(
                            videoId = videoId,
                            spec = client,
                            excludedUrls = excludedUrls,
                            allowVisitorResolve = allowVisitorResolve
                        )
                        val pickedIpv4 = ipv4Candidates.take(2).firstOrNull {
                            probeStream(it.url, it.headers) == StreamProbeResult.OK
                        }
                        if (pickedIpv4 != null) {
                            ipv4Success = true
                            preferredStreamClientKey = client.key
                            com.nivak.player.data.addons.StreamTransportRegistry.declareHeaders(pickedIpv4.url, pickedIpv4.headers)
                            return@withContext pickedIpv4
                        }
                    } finally {
                        YouTubeAddressFamilyGuard.endIpv4Trial(ipv4Success)
                    }
                }
            } else {
                val picked = candidates.firstOrNull()
                if (picked != null) {
                    preferredStreamClientKey = client.key
                    com.nivak.player.data.addons.StreamTransportRegistry.declareHeaders(picked.url, picked.headers)
                    return@withContext picked
                }
            }
        }
        // Additive PO Token fallback: only runs if all native InnerTube clients above failed
        // and the user has saved a PO Token in Settings > Profile > PO Token.
        val bundle = poTokenGenerator?.getCachedBundle()
        if (bundle != null && bundle.poToken.isNotBlank()) {
            val poFallbackClients = listOf(
                orderedClients[0], // ANDROID_VR_165
                orderedClients[1], // ANDROID_20
                orderedClients[2], // VISIONOS_0_1
                orderedClients.last() // TVHTML5
            )
            for (client in poFallbackClients) {
                val poCandidates = fetchPlayerAudioCandidatesForClient(
                    videoId = videoId,
                    spec = client,
                    excludedUrls = excludedUrls,
                    allowVisitorResolve = true,
                    poTokenOverride = bundle.poToken,
                    visitorDataOverride = bundle.visitorData.takeIf { it.isNotBlank() }
                )
                val pickedPo = if (shouldVerifyReachability) {
                    poCandidates.take(2).firstOrNull {
                        probeStream(it.url, it.headers) == StreamProbeResult.OK
                    }
                } else {
                    poCandidates.firstOrNull()
                }
                if (pickedPo != null) {
                    com.nivak.player.util.AppLogger.log("PoToken", "Stream recovered via PO Token using ${client.key} for $videoId")
                    preferredStreamClientKey = client.key
                    com.nivak.player.data.addons.StreamTransportRegistry.declareHeaders(pickedPo.url, pickedPo.headers)
                    return@withContext pickedPo
                }
            }
        }
        null
    }

    suspend fun resolveVisitorDataForPoToken(): String? = withContext(Dispatchers.IO) {
        cachedAnonVisitorData?.first?.takeIf { it.isNotBlank() } ?: resolveAnonVisitorData()
    }

    private data class PlayerClientSpec(
        val key: String,
        val name: String,
        val version: String,
        val clientId: String,
        val host: String,
        val userAgent: String,
        val sdkVersion: Int? = null,
        val deviceMake: String? = null,
        val deviceModel: String? = null,
        val osName: String? = null,
        val osVersion: String? = null,
        val origin: String? = null
    )

    private fun fetchPlayerAudioCandidatesForClient(
        videoId: String,
        spec: PlayerClientSpec,
        excludedUrls: Set<String>,
        allowVisitorResolve: Boolean = false,
        poTokenOverride: String? = null,
        visitorDataOverride: String? = null
    ): List<YtMusicDirectStream> {
        return try {
            val locale = Locale.getDefault()
            val hl = normalizeLang(locale.language)
            val gl = normalizeRegion(locale.country)
            val activePoToken = poTokenOverride ?: poTokenGenerator?.getCachedBundle()?.poToken
            val visitor = visitorDataOverride
                ?: poTokenGenerator?.getCachedBundle()?.visitorData?.takeIf { it.isNotBlank() }
                ?: cachedAnonVisitorData?.first?.takeIf { it.isNotBlank() }
                ?: if (allowVisitorResolve) resolveAnonVisitorData() else null
            val clientObj = JSONObject()
                .put("clientName", spec.name)
                .put("clientVersion", spec.version)
                .put("hl", hl)
                .put("gl", gl)
            visitor?.let { clientObj.put("visitorData", it) }
            spec.sdkVersion?.let { clientObj.put("androidSdkVersion", it) }
            spec.deviceMake?.let { clientObj.put("deviceMake", it) }
            spec.deviceModel?.let { clientObj.put("deviceModel", it) }
            spec.osName?.let { clientObj.put("osName", it) }
            spec.osVersion?.let { clientObj.put("osVersion", it) }
            val payloadJson = JSONObject()
                .put("videoId", videoId)
                .put("contentCheckOk", true)
                .put("racyCheckOk", true)
                .put("context", JSONObject().put("client", clientObj))
            if (!activePoToken.isNullOrBlank()) {
                payloadJson.put(
                    "serviceIntegrityDimensions",
                    JSONObject().put("poToken", activePoToken)
                )
            }
            val payload = payloadJson.toString()

            val req = Request.Builder()
                .url("${spec.host}/youtubei/v1/player?prettyPrint=false")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .header("User-Agent", spec.userAgent)
                .header("X-YouTube-Client-Name", spec.clientId)
                .header("X-YouTube-Client-Version", spec.version)
                .apply {
                    spec.origin?.let {
                        header("Origin", it)
                        header("Referer", "$it/")
                    }
                    visitor?.let { header("X-Goog-Visitor-Id", it) }
                }
                .build()
            val text = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                resp.body?.string().orEmpty()
            }
            if (text.isBlank()) return emptyList()
            val root = JSONObject(text)
            val playability = root.optJSONObject("playabilityStatus")?.optString("status").orEmpty()
            if (playability.isNotBlank() && !playability.equals("OK", ignoreCase = true)) {
                return emptyList()
            }
            val loudnessDb = root.optJSONObject("playerConfig")
                ?.optJSONObject("audioConfig")
                ?.optDouble("loudnessDb", Double.NaN)
                ?.takeIf { !it.isNaN() }
                ?.toFloat()
            if (loudnessDb != null) {
                loudnessDbByVideoId[videoId] = loudnessDb
            }
            val streamingData = root.optJSONObject("streamingData") ?: return emptyList()
            val fallbackMediaHeaders = buildMap {
                put("User-Agent", spec.userAgent)
                spec.origin?.let {
                    put("Origin", it)
                    put("Referer", "$it/")
                }
            }

            fun collectAudio(arr: JSONArray?): List<Pair<Int, YtMusicDirectStream>> {
                if (arr == null) return emptyList()
                val out = mutableListOf<Pair<Int, YtMusicDirectStream>>()
                for (i in 0 until arr.length()) {
                    val f = arr.optJSONObject(i) ?: continue
                    val mime = f.optString("mimeType")
                    if (!mime.startsWith("audio/")) continue
                    val url = f.optString("url").trim()
                    if (!url.startsWith("http") || url in excludedUrls) continue
                    val mediaHeaders = if (url.toHttpUrlOrNull()?.queryParameter("c") != null) {
                        StreamPlayerClient.forStreamUrl(url).mediaHeaders()
                    } else {
                        fallbackMediaHeaders
                    }
                    val bitrate = f.optInt("bitrate", 0)
                    val sr = f.optString("audioSampleRate").toIntOrNull() ?: 48000
                    val isOpus = mime.contains("opus", true)
                    val codec = if (isOpus) "OPUS" else "AAC"
                    val score = bitrate + (if (!isOpus) 15_000 else 0)
                    out.add(
                        score to YtMusicDirectStream(
                            url = url,
                            mimeType = mime.substringBefore(';').trim(),
                            codec = codec,
                            bitrateKbps = bitrate / 1000,
                            sampleRateHz = sr,
                            headers = mediaHeaders
                        )
                    )
                }
                return out
            }

            (collectAudio(streamingData.optJSONArray("adaptiveFormats")) +
                collectAudio(streamingData.optJSONArray("formats")))
                .sortedByDescending { it.first }
                .map { it.second }
                .distinctBy { it.url }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /**
     * Fetches the Up Next / Radio queue via YouTube Music's `next` endpoint (`RDAMVM<videoId>`),
     * handling `playlistPanelVideoWrapperRenderer` (primary + `counterpart`), continuation tokens,
     * and preserving YouTube Music's exact ordering without custom re-ranking.
     */
    suspend fun fetchWatchQueue(
        videoId: String? = null,
        playlistId: String? = null,
        continuationToken: String? = null
    ): YtMusicWatchQueueResult = withContext(Dispatchers.IO) {
        val cont = continuationToken?.trim()?.takeIf { it.isNotBlank() }
        val cleanVid = videoId?.trim().orEmpty()
        if (cont == null && cleanVid.isBlank() && playlistId.isNullOrBlank()) {
            return@withContext YtMusicWatchQueueResult()
        }

        val body = JSONObject().apply {
            if (cont != null) {
                put("continuation", cont)
            } else {
                if (cleanVid.isNotBlank()) put("videoId", cleanVid)
                put("playlistId", playlistId?.takeIf { it.isNotBlank() } ?: "RDAMVM$cleanVid")
                put("isAudioOnly", true)
                put("enablePersistentPlaylistPanel", true)
                put("tunerSettingValue", "AUTOMIX_SETTING_NORMAL")
            }
        }
        val resp = postMusic("next", body, requireAuth = false) ?: return@withContext YtMusicWatchQueueResult()
        val panel = findFirstObjectByKey(resp, "playlistPanelRenderer")
            ?: findFirstObjectByKey(resp, "playlistPanelContinuation")
            ?: return@withContext YtMusicWatchQueueResult()
        val panelTitle = panel.optString("title").trim().takeIf { it.isNotBlank() }
        val nextToken = findContinuationToken(panel) ?: findContinuationToken(resp)
        val contents = panel.optJSONArray("contents") ?: return@withContext YtMusicWatchQueueResult(
            continuationToken = nextToken,
            playlistTitle = panelTitle
        )
        val tracks = buildList {
            for (i in 0 until contents.length()) {
                val entry = contents.optJSONObject(i) ?: continue
                val wrapper = entry.optJSONObject("playlistPanelVideoWrapperRenderer")
                if (wrapper != null) {
                    val primaryObj = wrapper.optJSONObject("primaryRenderer")
                        ?.optJSONObject("playlistPanelVideoRenderer")
                    val counterpartItem = parseCounterpartRenderer(wrapper.optJSONArray("counterpart"))
                    val primaryItem = primaryObj?.let(::parsePlaylistPanelVideo)
                    val resolved = when {
                        primaryItem != null -> primaryItem.copy(counterpart = counterpartItem)
                        counterpartItem != null -> counterpartItem
                        else -> null
                    }
                    if (resolved != null) add(resolved)
                } else {
                    entry.optJSONObject("playlistPanelVideoRenderer")
                        ?.let(::parsePlaylistPanelVideo)
                        ?.let(::add)
                }
            }
        }.distinctBy { it.id }

        YtMusicWatchQueueResult(
            tracks = tracks,
            continuationToken = nextToken,
            playlistTitle = panelTitle
        )
    }

    private fun parseCounterpartRenderer(arr: JSONArray?): YtMusicItem? {
        if (arr == null) return null
        var firstParsed: YtMusicItem? = null
        for (i in 0 until arr.length()) {
            val cObj = arr.optJSONObject(i)?.optJSONObject("counterpartRenderer")
                ?.optJSONObject("playlistPanelVideoRenderer") ?: continue
            val parsed = parsePlaylistPanelVideo(cObj) ?: continue
            if (parsed.isAudioTrack) return parsed
            if (firstParsed == null) firstParsed = parsed
        }
        return firstParsed
    }

    private fun parsePlaylistPanelVideo(r: JSONObject): YtMusicItem? {
        val vid = r.optString("videoId").trim()
        if (vid.isBlank()) return null
        val title = extractRunsText(r.optJSONObject("title")).trim()
        if (title.isBlank()) return null
        val byline = extractRunsText(r.optJSONObject("shortBylineText"))
            .ifBlank { extractRunsText(r.optJSONObject("longBylineText")) }
        val parts = byline.split(" • ").map { it.trim() }.filter { it.isNotBlank() }
        val artist = parts.firstOrNull().orEmpty().ifBlank { "Unknown Artist" }
        val album = parts.getOrNull(1)?.takeUnless { it.matches(Regex("""\d{4}""")) }.orEmpty()
        val durText = extractRunsText(r.optJSONObject("lengthText"))
        val thumb = upgradeThumb(bestThumbUrl(r.optJSONObject("thumbnail")))
        val watch = r.optJSONObject("navigationEndpoint")?.optJSONObject("watchEndpoint")
        val mvType = extractMusicVideoType(r)
        return YtMusicItem(
            id = vid,
            title = title,
            subtitle = artist,
            artist = artist,
            album = album,
            artworkUrl = thumb,
            durationSec = parseDurationSec(durText),
            kind = YtMusicItemKind.SONG,
            playlistId = watch?.optString("playlistId")?.takeIf { it.isNotBlank() },
            musicVideoType = mvType
        )
    }

    /**
     * Reports a played track to YouTube Music (`playbackTracking.videostatsPlaybackUrl`)
     * following `ytmusicapi`'s `add_history_item` flow (`ver=2`, `c=WEB_REMIX`, random `cpn`)
     * when signed in, so YouTube Music recommendations & Home feed adapt to the user's taste.
     */
    suspend fun reportPlayback(videoId: String): Boolean = withContext(Dispatchers.IO) {
        val session = authStore.currentSession()
        if (!session.isSignedIn || videoId.length != 11) return@withContext false
        val cpn = generateCpn()
        val playerBody = JSONObject()
            .put("videoId", videoId)
            .put("cpn", cpn)
            .put(
                "playbackContext",
                JSONObject().put(
                    "contentPlaybackContext",
                    JSONObject().put("html5Preference", "HTML5_PREF_WANTS")
                )
            )
        val resp = postMusic("player", playerBody, requireAuth = true) ?: return@withContext false
        val tracking = resp.optJSONObject("playbackTracking") ?: return@withContext false
        val baseUrl = tracking.optJSONObject("videostatsPlaybackUrl")
            ?.optString("baseUrl")?.trim()
            ?.takeIf { it.startsWith("http") } ?: return@withContext false
        val url = baseUrl.toHttpUrlOrNull()?.newBuilder()
            ?.setQueryParameter("ver", "2")
            ?.setQueryParameter("c", "WEB_REMIX")
            ?.setQueryParameter("cpn", cpn)
            ?.build() ?: return@withContext false
        val req = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", USER_AGENT)
            .apply {
                authStore.authHeaders().forEach { (k, v) -> header(k, v) }
            }
            .build()
        runCatching {
            httpClient.newCall(req).execute().use { it.isSuccessful || it.code == 204 }
        }.getOrDefault(false)
    }

    private fun generateCpn(): String {
        val alphabet = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-_"
        val rnd = java.security.SecureRandom()
        return buildString(16) {
            repeat(16) { append(alphabet[rnd.nextInt(alphabet.length)]) }
        }
    }

    /** Backwards-compatible wrapper returning Up Next items in exact YTM order. */
    suspend fun fetchUpNextQueue(videoId: String, playlistId: String? = null): List<YtMusicItem> {
        return fetchWatchQueue(videoId = videoId, playlistId = playlistId)
            .tracks
            .filterNot { it.id == videoId }
    }

    /** Looks up a single videoId via `next` and returns its ATV entry or audio counterpart if available. */
    suspend fun resolveAudioCounterpart(videoId: String): YtMusicItem? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null
        val queue = fetchWatchQueue(videoId = videoId, playlistId = "RDAMVM$videoId")
        val match = queue.tracks.firstOrNull { it.id == videoId }
        match?.resolveAudioOnly(hideVideoSongs = true)
    }

    suspend fun fetchSearchSuggestionsWithEntities(
        query: String,
        hideVideoSongs: Boolean = false,
        podcastsEnabled: Boolean = false
    ): YtMusicSuggestionsResult = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isBlank()) return@withContext YtMusicSuggestionsResult()
        val resp = postMusicWithFallback(
            endpoint = "music/get_search_suggestions",
            body = JSONObject().put("input", clean),
            isEmpty = { json -> parseSearchSuggestions(json, hideVideoSongs, podcastsEnabled).let { it.queries.isEmpty() && it.entities.isEmpty() } }
        ) ?: return@withContext YtMusicSuggestionsResult()
        parseSearchSuggestions(resp, hideVideoSongs, podcastsEnabled)
    }

    private fun parseSearchSuggestions(
        resp: JSONObject,
        hideVideoSongs: Boolean,
        podcastsEnabled: Boolean = false
    ): YtMusicSuggestionsResult {
        val queriesOut = mutableListOf<String>()
        val entitiesOut = mutableListOf<YtMusicItem>()
        fun walk(node: Any?) {
            when (node) {
                is JSONObject -> {
                    val renderer = node.optJSONObject("searchSuggestionRenderer")
                    if (renderer != null) {
                        val txt = renderer.optJSONObject("navigationEndpoint")
                            ?.optJSONObject("searchEndpoint")
                            ?.optString("query")
                            ?.takeIf { it.isNotBlank() }
                            ?: extractRunsText(renderer.optJSONObject("suggestion")).trim()
                        if (txt.isNotBlank()) queriesOut.add(txt)
                    }
                    val rowRenderer = node.optJSONObject("musicResponsiveListItemRenderer")
                    if (rowRenderer != null) {
                        val item = parseResponsiveItem(rowRenderer)
                        val resolved = item?.resolveAudioOnly(hideVideoSongs, podcastsEnabled)
                        if (resolved != null && resolved.title.isNotBlank()) {
                            entitiesOut.add(resolved)
                        }
                        return
                    }
                    val keys = node.keys()
                    while (keys.hasNext()) walk(node.opt(keys.next()))
                }
                is JSONArray -> for (i in 0 until node.length()) walk(node.opt(i))
            }
        }
        walk(resp)
        return YtMusicSuggestionsResult(
            queries = queriesOut.distinctBy { it.lowercase(Locale.ROOT) }.take(8),
            entities = entitiesOut.distinctBy { "${it.kind}_${it.id}_${it.browseId}" }.take(8)
        )
    }

    suspend fun fetchSearchSuggestions(
        query: String,
        hideVideoSongs: Boolean = false,
        podcastsEnabled: Boolean = false
    ): List<String> {
        val res = fetchSearchSuggestionsWithEntities(query, hideVideoSongs, podcastsEnabled)
        return (res.queries + res.entities.map { it.title }).distinctBy { it.lowercase(Locale.ROOT) }.take(8)
    }

    suspend fun search(
        query: String,
        filter: OnlineSearchFilter = OnlineSearchFilter.ALL,
        hideVideoSongs: Boolean = false,
        podcastsEnabled: Boolean = false
    ): YtMusicSearchResponse = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isBlank()) return@withContext YtMusicSearchResponse()
        if (filter == OnlineSearchFilter.PODCASTS && !podcastsEnabled) {
            return@withContext YtMusicSearchResponse()
        }

        fun executeSearch(fParams: String?, q: String = clean): JSONObject? {
            val body = JSONObject().put("query", q)
            if (!fParams.isNullOrBlank()) {
                body.put("params", java.net.URLDecoder.decode(fParams, "UTF-8"))
            }
            return postMusicWithFallback(
                endpoint = "search",
                body = body,
                isEmpty = { json ->
                    parseTopCardResult(json) == null &&
                        mutableListOf<YtMusicItem>().also {
                            collectSearchItemsPreservingShelves(json, it, hideVideoSongs = false)
                        }.isEmpty()
                }
            )
        }

        if (filter == OnlineSearchFilter.ALL) {
            val intent = SearchRankingEngine.analyzeQuery(clean)
            coroutineScope {
                val allDef = async(Dispatchers.IO) { executeSearch(null) }
                val songsDef = async(Dispatchers.IO) { executeSearch(OnlineSearchFilter.SONGS.ytParams) }
                val suggDef = async(Dispatchers.IO) {
                    runCatching {
                        fetchSearchSuggestionsWithEntities(
                            clean,
                            hideVideoSongs = false,
                            podcastsEnabled = podcastsEnabled
                        )
                    }.getOrNull()
                }

                val resp = allDef.await()
                val songsResp = songsDef.await()
                val suggestions = suggDef.await()

                val rawAllItems = mutableListOf<YtMusicItem>()
                if (resp != null) {
                    collectSearchItemsPreservingShelves(
                        resp,
                        rawAllItems,
                        hideVideoSongs = hideVideoSongs,
                        podcastsEnabled = podcastsEnabled
                    )
                }

                suspend fun ensureCategoryShelf(kind: YtMusicItemKind, category: OnlineSearchFilter): List<YtMusicItem> {
                    val existing = rawAllItems.filter { it.kind == kind }
                    if (existing.isNotEmpty() || (resp == null && songsResp == null)) return existing
                    val catResp = executeSearch(category.ytParams) ?: return emptyList()
                    val parsed = mutableListOf<YtMusicItem>()
                    collectSearchItemsPreservingShelves(catResp, parsed, hideVideoSongs = false, podcastsEnabled = podcastsEnabled)
                    return parsed.filter { it.kind == kind }
                }

                val artDef = async(Dispatchers.IO) { ensureCategoryShelf(YtMusicItemKind.ARTIST, OnlineSearchFilter.ARTISTS) }
                val albDef = async(Dispatchers.IO) { ensureCategoryShelf(YtMusicItemKind.ALBUM, OnlineSearchFilter.ALBUMS) }
                val plDef = async(Dispatchers.IO) { ensureCategoryShelf(YtMusicItemKind.PLAYLIST, OnlineSearchFilter.PLAYLISTS) }

                val rawSongsItems = mutableListOf<YtMusicItem>()
                if (songsResp != null) {
                    collectSearchItemsPreservingShelves(
                        songsResp,
                        rawSongsItems,
                        hideVideoSongs = hideVideoSongs,
                        podcastsEnabled = podcastsEnabled
                    )
                }

                val suggestionEntities = suggestions?.entities.orEmpty()
                val suggestedPlayables = suggestionEntities
                    .filter { it.kind == YtMusicItemKind.SONG && !it.isPodcastEpisode }
                    .mapNotNull { it.resolveAudioOnly(hideVideoSongs, podcastsEnabled) }
                val suggestedIds = suggestedPlayables.mapTo(HashSet()) { it.id }
                val topSuggestionQuery = suggestions?.queries.orEmpty()
                    .firstOrNull { !it.equals(clean, ignoreCase = true) }

                val artists = (suggestionEntities.filter { it.kind == YtMusicItemKind.ARTIST } + artDef.await())
                    .distinctBy { it.browseId ?: it.id }
                val albums = (suggestionEntities.filter { it.kind == YtMusicItemKind.ALBUM } + albDef.await())
                    .distinctBy { it.browseId ?: it.id }
                val playlists = (suggestionEntities.filter { it.kind == YtMusicItemKind.PLAYLIST } + plDef.await())
                    .distinctBy { it.browseId ?: it.id }
                val podcasts = if (podcastsEnabled) {
                    (suggestionEntities.filter { it.isPodcastOrEpisode } +
                        rawAllItems.filter { it.isPodcastOrEpisode })
                        .distinctBy { it.browseId ?: it.id }
                } else {
                    emptyList()
                }

                val songPool = (suggestedPlayables +
                    rawSongsItems.filter { it.kind == YtMusicItemKind.SONG && !it.isPodcastEpisode } +
                    rawAllItems.filter { it.kind == YtMusicItemKind.SONG && !it.isPodcastEpisode })
                    .mapNotNull { it.resolveAudioOnly(hideVideoSongs, podcastsEnabled) }
                    .distinctBy { it.id }

                val supplementSongs = if (!SearchRankingEngine.hasStrongMatches(songPool, clean) ||
                    intent.wantsEditorialOrSoundtrack ||
                    intent.preferLatest ||
                    (suggestedPlayables.isNotEmpty() && songPool.size < 10)
                ) {
                    fetchBroadSongSupplement(
                        rawQuery = clean,
                        intent = intent,
                        knownPlaylists = playlists,
                        topSuggestionQuery = topSuggestionQuery,
                        hideVideoSongs = hideVideoSongs,
                        executeSearch = ::executeSearch
                    )
                } else {
                    emptyList()
                }

                val rankedSongs = SearchRankingEngine.rankSongs(
                    results = songPool + supplementSongs,
                    query = clean,
                    suggestedIds = suggestedIds
                )

                val explicitTop = resp?.let(::parseTopCardResult)?.let { top ->
                    val resolved = top.resolveAudioOnly(hideVideoSongs, podcastsEnabled)
                    resolved?.takeIf { card ->
                        val topAltered = SearchRankingEngine.extractAlteredVersions(card.title)
                        val queryAltered = SearchRankingEngine.extractAlteredVersions(clean)
                        (topAltered - queryAltered).isEmpty()
                    }
                }
                val enrichedExplicitTop = explicitTop?.let { top ->
                    rankedSongs.firstOrNull { it.id == top.id } ?: top
                }

                val resolvedTop = selectObsidianTopMatch(
                    query = clean,
                    intent = intent,
                    explicitTop = enrichedExplicitTop,
                    rankedSongs = rankedSongs,
                    artists = artists,
                    albums = albums,
                    playlists = playlists,
                    suggestionEntities = suggestionEntities,
                    podcasts = podcasts
                )

                YtMusicSearchResponse(
                    topResult = resolvedTop,
                    songs = rankedSongs,
                    artists = artists,
                    albums = albums,
                    playlists = playlists,
                    podcasts = podcasts
                )
            }
        } else if (filter == OnlineSearchFilter.SONGS) {
            val intent = SearchRankingEngine.analyzeQuery(clean)
            coroutineScope {
                val songsDef = async(Dispatchers.IO) { executeSearch(OnlineSearchFilter.SONGS.ytParams) }
                val suggDef = async(Dispatchers.IO) {
                    runCatching { fetchSearchSuggestionsWithEntities(clean, hideVideoSongs = hideVideoSongs) }.getOrNull()
                }
                val songsResp = songsDef.await()
                val suggestions = suggDef.await()

                val rawSongs = mutableListOf<YtMusicItem>()
                if (songsResp != null) {
                    collectSearchItemsPreservingShelves(songsResp, rawSongs, hideVideoSongs = hideVideoSongs)
                }
                val suggestionEntities = suggestions?.entities.orEmpty()
                val suggestedPlayables = suggestionEntities
                    .filter { it.kind == YtMusicItemKind.SONG }
                    .mapNotNull { it.resolveAudioOnly(hideVideoSongs) }
                val suggestedIds = suggestedPlayables.mapTo(HashSet()) { it.id }
                val topSuggestionQuery = suggestions?.queries.orEmpty()
                    .firstOrNull { !it.equals(clean, ignoreCase = true) }

                val seedSongs = (suggestedPlayables + rawSongs.filter { it.kind == YtMusicItemKind.SONG })
                    .mapNotNull { it.resolveAudioOnly(hideVideoSongs) }
                    .distinctBy { it.id }

                val supplement = if (!SearchRankingEngine.hasStrongMatches(seedSongs, clean) ||
                    intent.wantsEditorialOrSoundtrack ||
                    intent.preferLatest ||
                    (suggestedPlayables.isNotEmpty() && seedSongs.size < 10)
                ) {
                    fetchBroadSongSupplement(
                        rawQuery = clean,
                        intent = intent,
                        knownPlaylists = emptyList(),
                        topSuggestionQuery = topSuggestionQuery,
                        hideVideoSongs = hideVideoSongs,
                        executeSearch = ::executeSearch
                    )
                } else {
                    emptyList()
                }

                val rankedSongs = SearchRankingEngine.rankSongs(
                    results = seedSongs + supplement,
                    query = clean,
                    suggestedIds = suggestedIds
                )
                YtMusicSearchResponse(
                    topResult = rankedSongs.firstOrNull(),
                    songs = rankedSongs
                )
            }
        } else {
            val resp = executeSearch(filter.ytParams)
            if (resp == null) return@withContext YtMusicSearchResponse()
            parseSearchResponse(
                filter = filter,
                resp = resp,
                songsFilterResp = null,
                hideVideoSongs = hideVideoSongs,
                podcastsEnabled = podcastsEnabled
            )
        }
    }

    private suspend fun fetchBroadSongSupplement(
        rawQuery: String,
        intent: SearchRankingEngine.QueryIntent,
        knownPlaylists: List<YtMusicItem>,
        topSuggestionQuery: String?,
        hideVideoSongs: Boolean,
        executeSearch: (String?, String) -> JSONObject?
    ): List<YtMusicItem> = coroutineScope {
        val coreQuery = intent.coreQuery
        val coreDef = if (coreQuery.isNotBlank() && !coreQuery.equals(rawQuery, ignoreCase = true)) {
            async(Dispatchers.IO) {
                executeSearch(OnlineSearchFilter.SONGS.ytParams, coreQuery)?.let { json ->
                    mutableListOf<YtMusicItem>().also {
                        collectSearchItemsPreservingShelves(json, it, hideVideoSongs = hideVideoSongs)
                    }
                }.orEmpty()
            }
        } else null

        val suggDef = if (!topSuggestionQuery.isNullOrBlank() &&
            !topSuggestionQuery.equals(rawQuery, ignoreCase = true) &&
            !topSuggestionQuery.equals(coreQuery, ignoreCase = true)
        ) {
            async(Dispatchers.IO) {
                executeSearch(OnlineSearchFilter.SONGS.ytParams, topSuggestionQuery)?.let { json ->
                    mutableListOf<YtMusicItem>().also {
                        collectSearchItemsPreservingShelves(json, it, hideVideoSongs = hideVideoSongs)
                    }
                }.orEmpty()
            }
        } else null

        val videosDef = if (!hideVideoSongs) {
            async(Dispatchers.IO) {
                executeSearch(VIDEOS_FILTER_PARAMS, rawQuery)?.let { json ->
                    mutableListOf<YtMusicItem>().also {
                        collectSearchItemsPreservingShelves(json, it, hideVideoSongs = false)
                    }
                }.orEmpty()
            }
        } else null

        val playlistTracksDef = if (intent.wantsEditorialOrSoundtrack || intent.preferLatest) {
            async(Dispatchers.IO) {
                val collections = knownPlaylists.ifEmpty {
                    executeSearch(OnlineSearchFilter.PLAYLISTS.ytParams, rawQuery)?.let { json ->
                        mutableListOf<YtMusicItem>().also {
                            collectSearchItemsPreservingShelves(json, it, hideVideoSongs = false)
                        }
                    }.orEmpty()
                }
                collections
                    .mapNotNull { it.browseId ?: it.id.takeIf { id -> id.startsWith("VL") || id.startsWith("PL") } }
                    .distinct()
                    .take(2)
                    .map { bid ->
                        async(Dispatchers.IO) {
                            runCatching {
                                fetchCollectionTracks(bid, requireAuth = false)
                                    .mapNotNull { it.resolveAudioOnly(hideVideoSongs) }
                                    .take(40)
                            }.getOrDefault(emptyList())
                        }
                    }
                    .awaitAll()
                    .flatten()
            }
        } else null

        val out = mutableListOf<YtMusicItem>()
        suggDef?.await()?.let(out::addAll)
        coreDef?.await()?.let(out::addAll)
        playlistTracksDef?.await()?.let(out::addAll)
        videosDef?.await()?.let(out::addAll)
        out.filter { it.kind == YtMusicItemKind.SONG }.mapNotNull { it.resolveAudioOnly(hideVideoSongs) }
    }

    internal fun selectObsidianTopMatch(
        query: String,
        intent: SearchRankingEngine.QueryIntent,
        explicitTop: YtMusicItem?,
        rankedSongs: List<YtMusicItem>,
        artists: List<YtMusicItem>,
        albums: List<YtMusicItem>,
        playlists: List<YtMusicItem>,
        suggestionEntities: List<YtMusicItem> = emptyList(),
        podcasts: List<YtMusicItem> = emptyList()
    ): YtMusicItem? {
        val exactArtist = artists.firstOrNull {
            it.title.equals(query, ignoreCase = true) ||
                SearchRankingEngine.normalizeArtist(it.title) == intent.coreQuery
        }
        val exactAlbum = albums.firstOrNull {
            it.title.equals(query, ignoreCase = true) ||
                SearchRankingEngine.normalizeTitle(it.title) == intent.coreQuery
        }
        val exactSong = rankedSongs.firstOrNull {
            it.title.equals(query, ignoreCase = true) ||
                SearchRankingEngine.normalizeTitle(it.title) == intent.coreQuery
        }
        val topFamousSong = exactSong ?: rankedSongs.firstOrNull()
        val bestSongCandidate = when {
            exactSong != null -> exactSong
            explicitTop != null && explicitTop.kind == YtMusicItemKind.SONG &&
                (topFamousSong == null || explicitTop.viewCount >= topFamousSong.viewCount) -> explicitTop
            else -> topFamousSong
        }
        val isPureArtistSearch = !intent.wantsSongsExplicitly &&
            !intent.wantsEditorialOrSoundtrack &&
            !intent.preferLatest &&
            exactArtist != null &&
            exactSong == null

        return when {
            (intent.wantsSongsExplicitly || intent.wantsEditorialOrSoundtrack || intent.preferLatest) && bestSongCandidate != null -> bestSongCandidate
            isPureArtistSearch -> exactArtist
            bestSongCandidate != null && (exactSong != null || explicitTop?.kind == YtMusicItemKind.SONG || explicitTop == null) -> bestSongCandidate
            explicitTop != null -> explicitTop
            exactAlbum != null -> exactAlbum
            suggestionEntities.isNotEmpty() -> suggestionEntities.first()
            artists.isNotEmpty() -> artists.first()
            albums.isNotEmpty() -> albums.first()
            playlists.isNotEmpty() -> playlists.first()
            podcasts.isNotEmpty() -> podcasts.first()
            else -> rankedSongs.firstOrNull()
        }
    }

    internal fun parseSearchResponse(
        filter: OnlineSearchFilter,
        resp: JSONObject?,
        songsFilterResp: JSONObject?,
        hideVideoSongs: Boolean,
        podcastsEnabled: Boolean = false
    ): YtMusicSearchResponse {
        val intent = SearchRankingEngine.analyzeQuery("")
        val rawTopCard = if (filter == OnlineSearchFilter.ALL && resp != null) parseTopCardResult(resp) else null
        val all = mutableListOf<YtMusicItem>()
        if (resp != null) {
            collectSearchItemsPreservingShelves(resp, all, hideVideoSongs = hideVideoSongs, podcastsEnabled = podcastsEnabled)
        }
        val songItemsFromFilter = mutableListOf<YtMusicItem>()
        if (songsFilterResp != null) {
            collectSearchItemsPreservingShelves(songsFilterResp, songItemsFromFilter, hideVideoSongs = hideVideoSongs, podcastsEnabled = podcastsEnabled)
        }

        val distinctAll = all.distinctBy { "${it.kind}_${it.id}_${it.browseId}" }
        val songPool = (songItemsFromFilter.filter { it.kind == YtMusicItemKind.SONG && !it.isPodcastEpisode } +
            distinctAll.filter { it.kind == YtMusicItemKind.SONG && !it.isPodcastEpisode })
            .mapNotNull { it.resolveAudioOnly(hideVideoSongs, podcastsEnabled) }
            .distinctBy { it.id }

        val artists = distinctAll.filter { it.kind == YtMusicItemKind.ARTIST }
        val albums = distinctAll.filter { it.kind == YtMusicItemKind.ALBUM }
        val playlists = distinctAll.filter { it.kind == YtMusicItemKind.PLAYLIST }
        val podcasts = if (podcastsEnabled) distinctAll.filter { it.isPodcastOrEpisode } else emptyList()

        val resolvedTop = when (filter) {
            OnlineSearchFilter.ALL -> {
                val topFiltered = rawTopCard?.resolveAudioOnly(hideVideoSongs, podcastsEnabled)
                selectObsidianTopMatch("", intent, topFiltered, songPool, artists, albums, playlists, podcasts = podcasts)
            }
            OnlineSearchFilter.SONGS -> songPool.firstOrNull()
            OnlineSearchFilter.PODCASTS -> podcasts.firstOrNull()
            else -> null
        }

        return YtMusicSearchResponse(
            topResult = resolvedTop,
            songs = songPool,
            artists = artists,
            albums = albums,
            playlists = playlists,
            podcasts = podcasts
        )
    }

    private fun collectSearchItemsPreservingShelves(
        root: JSONObject,
        out: MutableList<YtMusicItem>,
        hideVideoSongs: Boolean,
        outSongShelfIds: MutableSet<String>? = null,
        podcastsEnabled: Boolean = false
    ) {
        fun walk(node: Any?) {
            when (node) {
                is JSONObject -> {
                    // Top result card (`musicCardShelfRenderer`) is parsed separately in `parseTopCardResult`;
                    // never recurse into its `contents` (slowed/reverb/mashup/podcast sub-items).
                    if (node.has("musicCardShelfRenderer")) {
                        val keys = node.keys()
                        while (keys.hasNext()) {
                            val key = keys.next()
                            if (key != "musicCardShelfRenderer") walk(node.opt(key))
                        }
                        return
                    }
                    val shelf = node.optJSONObject("musicShelfRenderer")
                    if (shelf != null) {
                        val title = extractRunsText(shelf.optJSONObject("title")).trim()
                        if (hideVideoSongs && isVideoOnlyShelfTitle(title)) return
                        if (!podcastsEnabled && isPodcastShelfTitle(title)) return
                        val isSongShelf = title.contains("song", ignoreCase = true) || title.contains("top", ignoreCase = true)
                        val contents = shelf.optJSONArray("contents")
                        if (contents != null) {
                            for (i in 0 until contents.length()) {
                                val el = contents.optJSONObject(i) ?: continue
                                el.optJSONObject("musicResponsiveListItemRenderer")
                                    ?.let(::parseResponsiveItem)
                                    ?.resolveAudioOnly(hideVideoSongs, podcastsEnabled)
                                    ?.let { item ->
                                        out.add(item)
                                        if (isSongShelf && item.kind == YtMusicItemKind.SONG && !item.isPodcastEpisode) {
                                            outSongShelfIds?.add(item.id)
                                        }
                                    }
                                el.optJSONObject("musicTwoRowItemRenderer")
                                    ?.let(::parseTwoRow)
                                    ?.resolveAudioOnly(hideVideoSongs, podcastsEnabled)
                                    ?.let(out::add)
                                el.optJSONObject("musicMultiRowListItemRenderer")
                                    ?.let { parseMultiRowItem(it) }
                                    ?.resolveAudioOnly(hideVideoSongs, podcastsEnabled)
                                    ?.let(out::add)
                            }
                        }
                        return
                    }
                    val carousel = node.optJSONObject("musicCarouselShelfRenderer")
                    if (carousel != null) {
                        val title = extractRunsText(
                            carousel.optJSONObject("header")
                                ?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")
                                ?.optJSONObject("title")
                        ).trim()
                        if (hideVideoSongs && isVideoOnlyShelfTitle(title)) return
                        if (!podcastsEnabled && isPodcastShelfTitle(title)) return
                        val contents = carousel.optJSONArray("contents")
                        if (contents != null) {
                            for (i in 0 until contents.length()) {
                                val el = contents.optJSONObject(i) ?: continue
                                el.optJSONObject("musicTwoRowItemRenderer")
                                    ?.let(::parseTwoRow)
                                    ?.resolveAudioOnly(hideVideoSongs, podcastsEnabled)
                                    ?.let(out::add)
                                el.optJSONObject("musicResponsiveListItemRenderer")
                                    ?.let(::parseResponsiveItem)
                                    ?.resolveAudioOnly(hideVideoSongs, podcastsEnabled)
                                    ?.let(out::add)
                                el.optJSONObject("musicMultiRowListItemRenderer")
                                    ?.let { parseMultiRowItem(it) }
                                    ?.resolveAudioOnly(hideVideoSongs, podcastsEnabled)
                                    ?.let(out::add)
                            }
                        }
                        return
                    }
                    node.optJSONObject("musicResponsiveListItemRenderer")
                        ?.let(::parseResponsiveItem)
                        ?.resolveAudioOnly(hideVideoSongs, podcastsEnabled)
                        ?.let(out::add)
                    node.optJSONObject("musicTwoRowItemRenderer")
                        ?.let(::parseTwoRow)
                        ?.resolveAudioOnly(hideVideoSongs, podcastsEnabled)
                        ?.let(out::add)
                    node.optJSONObject("musicMultiRowListItemRenderer")
                        ?.let { parseMultiRowItem(it) }
                        ?.resolveAudioOnly(hideVideoSongs, podcastsEnabled)
                        ?.let(out::add)
                    val keys = node.keys()
                    while (keys.hasNext()) walk(node.opt(keys.next()))
                }
                is JSONArray -> for (i in 0 until node.length()) walk(node.opt(i))
            }
        }
        walk(root)
    }

    private fun parseTopCardResult(root: JSONObject): YtMusicItem? {
        val card = findFirstObjectByKey(root, "musicCardShelfRenderer") ?: return null
        val title = extractRunsText(card.optJSONObject("title")).trim()
        if (title.isBlank()) return null
        val subtitleObj = card.optJSONObject("subtitle")
        val subtitle = extractRunsText(subtitleObj).trim()
        val thumbRenderer = card.optJSONObject("thumbnail")
        val thumb = upgradeThumb(
            bestThumbUrl(thumbRenderer?.optJSONObject("musicThumbnailRenderer")?.optJSONObject("thumbnail"))
                ?: bestThumbUrl(thumbRenderer?.optJSONObject("croppedSquareThumbnailRenderer")?.optJSONObject("thumbnail"))
                ?: bestThumbUrl(findFirstObjectByKey(thumbRenderer, "thumbnail"))
        )

        val onTap = card.optJSONObject("onTap")
        val titleNav = card.optJSONObject("title")
            ?.optJSONArray("runs")
            ?.optJSONObject(0)
            ?.optJSONObject("navigationEndpoint")
        val buttonCmd = card.optJSONArray("buttons")
            ?.optJSONObject(0)
            ?.optJSONObject("buttonRenderer")
            ?.optJSONObject("command")
        val playOverlayWatch = card.optJSONObject("thumbnailOverlay")
            ?.optJSONObject("musicItemThumbnailOverlayRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("musicPlayButtonRenderer")
            ?.optJSONObject("playNavigationEndpoint")
            ?.optJSONObject("watchEndpoint")

        val watch = listOfNotNull(onTap, titleNav, buttonCmd)
            .firstNotNullOfOrNull { it.optJSONObject("watchEndpoint") }
            ?: playOverlayWatch
        val browse = listOfNotNull(onTap, titleNav, buttonCmd)
            .firstNotNullOfOrNull { it.optJSONObject("browseEndpoint") }
        val buttonPlaylistId = listOfNotNull(buttonCmd, onTap)
            .firstNotNullOfOrNull { it.optJSONObject("watchPlaylistEndpoint")?.optString("playlistId")?.takeIf { pid -> pid.isNotBlank() } }

        val watchId = watch?.optString("videoId").orEmpty()
        val browseId = browse?.optString("browseId").orEmpty()
        val kind = when {
            browseId.startsWith("MPSP", ignoreCase = true) -> YtMusicItemKind.PODCAST
            browseId.startsWith("UC") -> YtMusicItemKind.ARTIST
            browseId.startsWith("MPRE") -> YtMusicItemKind.ALBUM
            browseId.startsWith("VL") || browseId.startsWith("PL") -> YtMusicItemKind.PLAYLIST
            watchId.isNotBlank() -> YtMusicItemKind.SONG
            subtitle.contains("Podcast", true) -> YtMusicItemKind.PODCAST
            subtitle.contains("Artist", true) -> YtMusicItemKind.ARTIST
            subtitle.contains("Album", true) || subtitle.contains("Single", true) || subtitle.contains("EP", true) -> YtMusicItemKind.ALBUM
            subtitle.contains("Playlist", true) -> YtMusicItemKind.PLAYLIST
            else -> return null
        }
        val id = if (kind == YtMusicItemKind.SONG) watchId else browseId.ifBlank { watchId }
        if (id.isBlank()) return null

        val parts = subtitle.split(" • ").map { it.trim() }.filter { it.isNotBlank() }
        val subtitleArtistFromParts = parts.firstOrNull {
            !it.equals("Song", true) && !it.equals("Video", true) && !it.equals("Album", true) &&
                !it.equals("Single", true) && !it.equals("EP", true) && !it.equals("Artist", true) &&
                !it.equals("Playlist", true) && !it.contains("audience", true) && !it.contains("subscribers", true) &&
                !it.contains("views", true) && !it.contains("plays", true) && !it.contains(":") &&
                !it.matches(Regex("""\d{4}"""))
        }.orEmpty()
        val ucArtists = mutableListOf<String>()
        val subRuns = subtitleObj?.optJSONArray("runs")
        if (subRuns != null) {
            for (i in 0 until subRuns.length()) {
                val runObj = subRuns.optJSONObject(i) ?: continue
                val bid = runObj.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty()
                if (bid.startsWith("UC")) {
                    runObj.optString("text").trim().takeIf { it.isNotBlank() }?.let(ucArtists::add)
                }
            }
        }
        val artist = when {
            kind == YtMusicItemKind.ARTIST -> title
            subtitleArtistFromParts.isNotBlank() -> subtitleArtistFromParts
            ucArtists.isNotEmpty() -> ucArtists.joinToString(", ")
            else -> ""
        }
        val durSec = parts.lastOrNull()?.takeIf { it.contains(":") }?.let(::parseDurationSec) ?: 0
        // Extract musicVideoType strictly from watch/nav/overlay (not from card.contents sub-items)
        val mvType = extractMusicVideoType(watch)
            ?: extractMusicVideoType(onTap)
            ?: extractMusicVideoType(playOverlayWatch)
        val explicitBadge = card.optJSONArray("badges")?.toString()?.contains("EXPLICIT", ignoreCase = true) == true
        return YtMusicItem(
            id = id,
            title = title,
            subtitle = subtitle,
            artist = artist,
            artworkUrl = thumb,
            durationSec = durSec,
            kind = kind,
            browseId = browseId.takeIf { it.isNotBlank() },
            playlistId = watch?.optString("playlistId")?.takeIf { it.isNotBlank() } ?: buttonPlaylistId,
            musicVideoType = mvType,
            viewCount = parseViewCount(subtitle),
            isExplicit = explicitBadge
        )
    }

    /** Convenience helper: resolve a track title+artist to its YouTube Music videoId for radio queue extraction. */
    suspend fun findVideoId(title: String, artist: String): String? = withContext(Dispatchers.IO) {
        val primaryArtist = artist.split(",", "&", "feat.", "ft.").firstOrNull()?.trim().orEmpty()
        val res = search("$title $primaryArtist".trim(), OnlineSearchFilter.SONGS, hideVideoSongs = false)
        res.songs.firstOrNull()?.id
    }

    @Volatile
    private var cachedAnonVisitorData: Pair<String, Long>? = null

    private fun resolveAnonVisitorData(): String? {
        val now = System.currentTimeMillis()
        cachedAnonVisitorData?.let { (v, ts) ->
            if (v.isNotBlank() && now - ts < 30 * 60_000L) return v
        }
        return runCatching {
            val req = Request.Builder()
                .url("$MUSIC_ORIGIN/")
                .header("User-Agent", USER_AGENT)
                .header("Cookie", "SOCS=CAI")
                .build()
            val html = httpClient.newCall(req).execute().use { r ->
                if (!r.isSuccessful) "" else r.body?.string().orEmpty()
            }
            val match = Regex(""""VISITOR_DATA"\s*:\s*"([^"]+)"""").find(html)
            val v = match?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
            if (v != null) cachedAnonVisitorData = v to now
            v
        }.getOrNull()
    }

    private fun postMusicWithFallback(
        endpoint: String,
        body: JSONObject,
        isEmpty: (JSONObject) -> Boolean
    ): JSONObject? {
        val locale = Locale.getDefault()
        val hl = normalizeLang(locale.language)
        val gl = normalizeRegion(locale.country)
        val session = authStore.currentSession()

        // 1. Primary attempt (authenticated if signed in, local region)
        val primary = postMusicInternal(endpoint, body, requireAuth = false, forceAnonymous = false, hl = hl, gl = gl)
        if (primary != null && !isEmpty(primary)) return primary

        // 2. If user was signed in and cookie produced empty/rejected search, retry anonymously cleanly
        if (session.isSignedIn) {
            val anonLocal = postMusicInternal(endpoint, body, requireAuth = false, forceAnonymous = true, hl = hl, gl = gl)
            if (anonLocal != null && !isEmpty(anonLocal)) return anonLocal
        }

        // 3. Global region fallback (US/en) when regional catalog returns empty
        if (!gl.equals("US", ignoreCase = true) || !hl.equals("en", ignoreCase = true)) {
            val globalAnon = postMusicInternal(
                endpoint = endpoint,
                body = body,
                requireAuth = false,
                forceAnonymous = true,
                hl = "en",
                gl = "US"
            )
            if (globalAnon != null && !isEmpty(globalAnon)) return globalAnon
        }
        return primary
    }

    private fun normalizeLang(raw: String): String = when (val c = raw.trim().lowercase(Locale.US)) {
        "iw" -> "he"
        "in" -> "id"
        "ji" -> "yi"
        else -> c.takeIf { it.matches(Regex("[a-z]{2,3}")) } ?: "en"
    }

    private fun normalizeRegion(raw: String): String {
        val upper = raw.trim().uppercase(Locale.US).takeIf { it.matches(Regex("[A-Z]{2}")) } ?: return "US"
        return when (upper) {
            "UK" -> "GB"
            "XX", "ZZ", "EU", "AP", "AN", "T1", "XA", "XB", "EN",
            "CU", "IR", "KP", "LY", "MM", "PS", "SD", "SS", "SY", "XK" -> "US"
            else -> upper
        }
    }

    private fun postMusic(endpoint: String, body: JSONObject, requireAuth: Boolean): JSONObject? {
        val locale = Locale.getDefault()
        val hl = normalizeLang(locale.language)
        val gl = normalizeRegion(locale.country)
        val primary = postMusicInternal(endpoint, body, requireAuth = requireAuth, forceAnonymous = false, hl = hl, gl = gl)
        if (primary == null && !requireAuth && authStore.currentSession().isSignedIn) {
            return postMusicInternal(endpoint, body, requireAuth = false, forceAnonymous = true, hl = hl, gl = gl)
        }
        return primary
    }

    private fun postMusicInternal(
        endpoint: String,
        body: JSONObject,
        requireAuth: Boolean,
        forceAnonymous: Boolean,
        hl: String,
        gl: String
    ): JSONObject? {
        return try {
            val session = authStore.currentSession()
            if (requireAuth && !session.isSignedIn) return null
            val sendAuth = !forceAnonymous && session.isSignedIn
            val clientVer = DEFAULT_WEB_REMIX_VERSION
            val visitor = if (sendAuth) {
                session.visitorData?.takeIf { it.isNotBlank() } ?: resolveAnonVisitorData()
            } else {
                resolveAnonVisitorData() ?: session.visitorData?.takeIf { it.isNotBlank() }
            }
            val ctx = JSONObject().put(
                "client",
                JSONObject()
                    .put("clientName", "WEB_REMIX")
                    .put("clientVersion", clientVer)
                    .put("hl", hl)
                    .put("gl", gl)
                    .apply {
                        visitor?.let { put("visitorData", it) }
                    }
            )
            session.dataSyncId?.takeIf { it.isNotBlank() && sendAuth }?.let {
                ctx.put("user", JSONObject().put("onBehalfOfUser", it))
            }
            val payload = JSONObject(body.toString()).put("context", ctx).toString()

            val effectiveCookie = if (!sendAuth) {
                "SOCS=CAI"
            } else if (session.cookie.contains("SOCS=", ignoreCase = true)) {
                session.cookie
            } else {
                "${session.cookie}; SOCS=CAI"
            }

            val req = Request.Builder()
                .url("$MUSIC_ORIGIN/youtubei/v1/$endpoint?prettyPrint=false")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .header("Accept", "application/json")
                .header("User-Agent", USER_AGENT)
                .header("Origin", MUSIC_ORIGIN)
                .header("Referer", "$MUSIC_ORIGIN/")
                .header("X-Origin", MUSIC_ORIGIN)
                .header("X-YouTube-Client-Name", "67")
                .header("X-YouTube-Client-Version", clientVer)
                .header("Cookie", effectiveCookie)
                .apply {
                    visitor?.let { header("X-Goog-Visitor-Id", it) }
                    if (sendAuth) {
                        authStore.authHeaders().forEach { (k, v) ->
                            if (!k.equals("Cookie", ignoreCase = true)) header(k, v)
                        }
                    }
                }
                .build()
            val text = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string().orEmpty()
            }
            if (text.isBlank()) null else JSONObject(text)
        } catch (_: Throwable) {
            null
        }
    }

    private fun parseShelves(root: JSONObject): List<YtMusicHomeShelf> {
        val shelves = mutableListOf<YtMusicHomeShelf>()
        fun walk(node: Any?) {
            when (node) {
                is JSONObject -> {
                    val carousel = node.optJSONObject("musicCarouselShelfRenderer")
                    if (carousel != null) {
                        val headerObj = carousel.optJSONObject("header")
                            ?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")
                        val title = extractRunsText(headerObj?.optJSONObject("title")).trim()
                        val moreEndpoint = headerObj?.optJSONObject("moreContentButton")
                            ?.optJSONObject("buttonRenderer")
                            ?.optJSONObject("navigationEndpoint")
                            ?.optJSONObject("browseEndpoint")
                        val shelfBrowseId = moreEndpoint?.optString("browseId")?.trim()?.takeIf { it.isNotBlank() }
                        val shelfParams = moreEndpoint?.optString("params")?.trim()?.takeIf { it.isNotBlank() }
                        val items = mutableListOf<YtMusicItem>()
                        carousel.optJSONArray("contents")?.let { arr ->
                            for (i in 0 until arr.length()) {
                                val el = arr.optJSONObject(i) ?: continue
                                el.optJSONObject("musicTwoRowItemRenderer")?.let { parseTwoRow(it) }?.let(items::add)
                                el.optJSONObject("musicResponsiveListItemRenderer")?.let { parseResponsiveItem(it) }?.let(items::add)
                            }
                        }
                        if (items.isNotEmpty()) {
                            val distinct = items.distinctBy { "${it.kind}_${it.id}_${it.browseId}" }
                            val songCount = distinct.count { it.kind == YtMusicItemKind.SONG }
                            val isSongList = songCount >= distinct.size * 0.7f
                            shelves.add(
                                YtMusicHomeShelf(
                                    title = title.ifBlank { "Picked for you" },
                                    items = distinct,
                                    isSongList = isSongList,
                                    browseId = shelfBrowseId,
                                    params = shelfParams
                                )
                            )
                        }
                        return
                    }
                    val keys = node.keys()
                    while (keys.hasNext()) walk(node.opt(keys.next()))
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) walk(node.opt(i))
                }
            }
        }
        walk(root)
        return shelves
    }

    private fun collectTwoRowItems(node: Any?, out: MutableList<YtMusicItem>) {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("musicTwoRowItemRenderer")?.let { parseTwoRow(it) }?.let(out::add)
                val keys = node.keys()
                while (keys.hasNext()) collectTwoRowItems(node.opt(keys.next()), out)
            }
            is JSONArray -> for (i in 0 until node.length()) collectTwoRowItems(node.opt(i), out)
        }
    }

    private fun collectResponsiveListItems(node: Any?, out: MutableList<YtMusicItem>) {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("musicResponsiveListItemRenderer")?.let { parseResponsiveItem(it) }?.let(out::add)
                val keys = node.keys()
                while (keys.hasNext()) collectResponsiveListItems(node.opt(keys.next()), out)
            }
            is JSONArray -> for (i in 0 until node.length()) collectResponsiveListItems(node.opt(i), out)
        }
    }

    private fun collectMultiRowListItems(
        node: Any?,
        out: MutableList<YtMusicItem>,
        fallbackShowName: String = "",
        fallbackShowArt: String? = null
    ) {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("musicMultiRowListItemRenderer")
                    ?.let { parseMultiRowItem(it, fallbackShowName, fallbackShowArt) }
                    ?.let(out::add)
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectMultiRowListItems(node.opt(keys.next()), out, fallbackShowName, fallbackShowArt)
                }
            }
            is JSONArray -> for (i in 0 until node.length()) {
                collectMultiRowListItems(node.opt(i), out, fallbackShowName, fallbackShowArt)
            }
        }
    }

    private fun parseMultiRowItem(
        r: JSONObject,
        fallbackShowName: String = "",
        fallbackShowArt: String? = null
    ): YtMusicItem? {
        val title = extractRunsText(r.optJSONObject("title")).trim()
        if (title.isBlank()) return null
        val onTap = r.optJSONObject("onTap")
        val playWatch = r.optJSONObject("overlay")
            ?.optJSONObject("musicItemThumbnailOverlayRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("musicPlayButtonRenderer")
            ?.optJSONObject("playNavigationEndpoint")
            ?.optJSONObject("watchEndpoint")
        val watch = onTap?.optJSONObject("watchEndpoint") ?: playWatch
        val videoId = watch?.optString("videoId").orEmpty()
        if (videoId.isBlank()) return null
        val thumb = upgradeThumb(
            bestThumbUrl(r.optJSONObject("thumbnail")?.optJSONObject("musicThumbnailRenderer")?.optJSONObject("thumbnail"))
                ?: bestThumbUrl(findFirstObjectByKey(r.optJSONObject("thumbnail"), "thumbnail"))
        ) ?: fallbackShowArt
        val subtitle = extractRunsText(r.optJSONObject("subtitle")).trim()
        val durationText = extractRunsText(
            r.optJSONObject("playbackProgress")
                ?.optJSONObject("musicPlaybackProgressRenderer")
                ?.optJSONObject("durationText")
        ).trim().ifBlank { subtitle }
        val durSec = parseHumanDurationSec(durationText)
        val showTitle = extractRunsText(r.optJSONObject("secondTitle")).trim()
            .ifBlank { fallbackShowName }
            .ifBlank { "Podcast" }
        return YtMusicItem(
            id = videoId,
            title = title,
            subtitle = listOf(showTitle, subtitle).filter { it.isNotBlank() }.distinct().joinToString(" • "),
            artist = showTitle,
            album = showTitle,
            artworkUrl = thumb,
            durationSec = durSec,
            kind = YtMusicItemKind.SONG,
            playlistId = watch?.optString("playlistId")?.takeIf { it.isNotBlank() },
            musicVideoType = MUSIC_VIDEO_TYPE_PODCAST_EPISODE
        )
    }

    private fun parseTwoRow(r: JSONObject): YtMusicItem? {
        val title = extractRunsText(r.optJSONObject("title")).trim()
        if (title.isBlank()) return null
        val subtitle = extractRunsText(r.optJSONObject("subtitle")).trim()
        val thumbRenderer = r.optJSONObject("thumbnailRenderer")
        val thumb = upgradeThumb(
            bestThumbUrl(thumbRenderer?.optJSONObject("musicThumbnailRenderer")?.optJSONObject("thumbnail"))
                ?: bestThumbUrl(thumbRenderer?.optJSONObject("croppedSquareThumbnailRenderer")?.optJSONObject("thumbnail"))
                ?: bestThumbUrl(r.optJSONObject("thumbnail")?.optJSONObject("musicThumbnailRenderer")?.optJSONObject("thumbnail"))
                ?: bestThumbUrl(findFirstObjectByKey(thumbRenderer, "thumbnail"))
        )
        val nav = r.optJSONObject("navigationEndpoint")
        val watch = nav?.optJSONObject("watchEndpoint")
        val browse = nav?.optJSONObject("browseEndpoint")
        val videoId = watch?.optString("videoId").orEmpty()
        val browseId = browse?.optString("browseId").orEmpty()

        val kind = when {
            browseId.startsWith("MPSP", ignoreCase = true) -> YtMusicItemKind.PODCAST
            videoId.isNotBlank() -> YtMusicItemKind.SONG
            browseId.startsWith("UC") -> YtMusicItemKind.ARTIST
            browseId.startsWith("MPRE") -> YtMusicItemKind.ALBUM
            browseId.startsWith("VL") || browseId.startsWith("PL") || browseId.startsWith("RD") -> YtMusicItemKind.PLAYLIST
            subtitle.contains("Podcast", true) -> YtMusicItemKind.PODCAST
            else -> if (subtitle.contains("Artist", true)) YtMusicItemKind.ARTIST
            else if (subtitle.contains("Album", true) || subtitle.contains("Single", true) || subtitle.contains("EP", true)) YtMusicItemKind.ALBUM
            else YtMusicItemKind.PLAYLIST
        }
        val id = videoId.ifBlank { browseId }
        if (id.isBlank()) return null
        val artist = subtitle.split(" • ").firstOrNull {
            !it.equals("Song", true) && !it.equals("Video", true) && !it.equals("Album", true) && !it.equals("Single", true) && !it.equals("EP", true) && !it.equals("Playlist", true)
        }.orEmpty()
        val hasDeleteOrEdit = r.optJSONObject("menu")?.toString()?.let {
            it.contains("deletePlaylistEndpoint", true) || it.contains("playlistEditorEndpoint", true)
        } == true
        return YtMusicItem(
            id = id,
            title = title,
            subtitle = subtitle,
            artist = if (kind == YtMusicItemKind.ARTIST) title else artist,
            artworkUrl = thumb,
            kind = kind,
            browseId = browseId.takeIf { it.isNotBlank() },
            playlistId = watch?.optString("playlistId")?.takeIf { it.isNotBlank() },
            musicVideoType = if (kind == YtMusicItemKind.SONG) extractMusicVideoType(r) else null,
            isEditable = kind == YtMusicItemKind.PLAYLIST && hasDeleteOrEdit
        )
    }

    private fun parseResponsiveItem(r: JSONObject): YtMusicItem? {
        val cols = r.optJSONArray("flexColumns") ?: return null
        if (cols.length() == 0) return null
        val col0 = extractRunsText(cols.optJSONObject(0)?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")?.optJSONObject("text")).trim()
        if (col0.isBlank()) return null
        val col1 = if (cols.length() > 1) {
            extractRunsText(cols.optJSONObject(1)?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")?.optJSONObject("text")).trim()
        } else ""
        val col2 = if (cols.length() > 2) {
            extractRunsText(cols.optJSONObject(2)?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")?.optJSONObject("text")).trim()
        } else ""
        val thumb = upgradeThumb(bestThumbUrl(r.optJSONObject("thumbnail")?.optJSONObject("musicThumbnailRenderer")?.optJSONObject("thumbnail")))

        val col0Watch = cols.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.optJSONArray("runs")
            ?.optJSONObject(0)
            ?.optJSONObject("navigationEndpoint")
            ?.optJSONObject("watchEndpoint")
        val playEndpoint = r.optJSONObject("overlay")
            ?.optJSONObject("musicItemThumbnailOverlayRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("musicPlayButtonRenderer")
            ?.optJSONObject("playNavigationEndpoint")
        val watchId = playEndpoint?.optJSONObject("watchEndpoint")?.optString("videoId").orEmpty()
            .ifBlank { col0Watch?.optString("videoId").orEmpty() }
            .ifBlank { r.optJSONObject("playlistItemData")?.optString("videoId").orEmpty() }
        val browseId = r.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty()

        val parts = col1.split(" • ").map { it.trim() }.filter { it.isNotBlank() }
        val kind = when {
            browseId.startsWith("MPSP", ignoreCase = true) -> YtMusicItemKind.PODCAST
            watchId.isNotBlank() && !browseId.startsWith("MPRE") && !browseId.startsWith("VL") && !browseId.startsWith("UC") && !browseId.startsWith("MPSP", ignoreCase = true) -> YtMusicItemKind.SONG
            browseId.startsWith("UC") -> YtMusicItemKind.ARTIST
            browseId.startsWith("MPRE") -> YtMusicItemKind.ALBUM
            browseId.startsWith("VL") || browseId.startsWith("PL") -> YtMusicItemKind.PLAYLIST
            watchId.isNotBlank() -> YtMusicItemKind.SONG
            else -> return null
        }

        val durSec = parts.lastOrNull()?.let(::parseHumanDurationSec)?.takeIf { it > 0 } ?: 0
        val artist = parts.firstOrNull {
            !it.equals("Song", true) && !it.equals("Video", true) && !it.equals("Album", true) &&
                !it.equals("Single", true) && !it.equals("EP", true) && !it.equals("Artist", true) &&
                !it.equals("Playlist", true) && !it.equals("Podcast", true) && !it.equals("Episode", true) &&
                !it.contains(":")
        }.orEmpty()
        val album = parts.firstOrNull {
            it != artist && !it.contains(":") && !it.contains("views", true) && !it.contains("plays", true) &&
                !it.matches(Regex("""\d{4}""")) && !it.equals("Song", true) && !it.equals("Video", true)
        }.orEmpty()

        val id = if (kind == YtMusicItemKind.SONG) watchId else browseId.ifBlank { watchId }
        if (id.isBlank()) return null

        val watchEndpoint = playEndpoint?.optJSONObject("watchEndpoint")
            ?: col0Watch
            ?: r.optJSONObject("navigationEndpoint")?.optJSONObject("watchEndpoint")
        val mvType = if (kind == YtMusicItemKind.SONG) extractMusicVideoType(r) else null
        val setVid = r.optJSONObject("playlistItemData")?.optString("playlistSetVideoId")
            ?.trim()?.takeIf { it.isNotBlank() }
        val explicitBadge = r.optJSONArray("badges")?.toString()?.contains("EXPLICIT", ignoreCase = true) == true

        // Obsidian-Music style structured multi-column parsing across flexColumns[1..N]:
        // extract UC artist IDs (`formatArtistsDisplay`), MPRE/OLAK albumId + albumName, play counts, and release recency
        val col1Runs = if (cols.length() > 1) {
            cols.optJSONObject(1)?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                ?.optJSONObject("text")?.optJSONArray("runs")
        } else null
        var parsedArtistFromRuns = ""
        var parsedAlbumFromRuns = ""
        var parsedAlbumIdFromRuns: String? = null
        var colViews = parseViewCount("$col1 • $col2")
        var colRecency = 0f

        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        val yearExtractRegex = Regex("""\b((?:19|20)\d{2})\b""")
        val numCols = cols.length()
        for (cIdx in 1 until numCols) {
            val cRuns = cols.optJSONObject(cIdx)?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                ?.optJSONObject("text")?.optJSONArray("runs") ?: continue
            for (rIdx in 0 until cRuns.length()) {
                val runObj = cRuns.optJSONObject(rIdx) ?: continue
                val txt = runObj.optString("text").trim()
                if (txt.isBlank() || txt == "•" || txt == "," || txt == "&") continue
                val navBid = runObj.optJSONObject("navigationEndpoint")
                    ?.optJSONObject("browseEndpoint")
                    ?.optString("browseId").orEmpty()
                if ((navBid.startsWith("MPRE") || navBid.startsWith("OLAK")) && parsedAlbumIdFromRuns == null) {
                    parsedAlbumIdFromRuns = navBid
                    parsedAlbumFromRuns = txt
                }
                val lowerTxt = txt.lowercase(Locale.US)
                if (lowerTxt.contains("play") || lowerTxt.contains("view")) {
                    val vc = parseViewCount(txt)
                    if (vc > colViews) colViews = vc
                } else if (lowerTxt.contains("ago")) {
                    val num = lowerTxt.replace(Regex("[^0-9]"), "").toFloatOrNull() ?: 0f
                    val days = when {
                        lowerTxt.contains("hour") || lowerTxt.contains("minute") -> 0f
                        lowerTxt.contains("day") -> num
                        lowerTxt.contains("week") -> num * 7f
                        lowerTxt.contains("month") -> num * 30f
                        lowerTxt.contains("year") -> num * 365f
                        else -> 180f
                    }
                    colRecency = maxOf(colRecency, maxOf(0f, 1f - (days / 365f)))
                } else {
                    val yr = yearExtractRegex.find(txt)?.groupValues?.get(1)?.toIntOrNull()
                    if (yr != null && yr <= currentYear + 1) {
                        val ageYears = (currentYear - yr).coerceAtLeast(0)
                        val yrScore = when (ageYears) {
                            0 -> 1.0f
                            1 -> 0.85f
                            2 -> 0.68f
                            3, 4 -> 0.45f
                            in 5..8 -> 0.25f
                            else -> 0.08f
                        }
                        colRecency = maxOf(colRecency, yrScore)
                    }
                }
            }
        }

        if (col1Runs != null && kind == YtMusicItemKind.SONG) {
            val artistRunParts = mutableListOf<String>()
            var reachedDot = false
            for (i in 0 until col1Runs.length()) {
                val runObj = col1Runs.optJSONObject(i) ?: continue
                val txt = runObj.optString("text")
                val trimmed = txt.trim()
                if (trimmed == "•" || trimmed == "·") {
                    if (artistRunParts.isNotEmpty()) reachedDot = true
                    continue
                }
                if (trimmed.isBlank() || trimmed == "," || trimmed == "&") continue
                val navBid = runObj.optJSONObject("navigationEndpoint")
                    ?.optJSONObject("browseEndpoint")
                    ?.optString("browseId").orEmpty()
                if (navBid.startsWith("UC") || navBid.startsWith("FE")) {
                    if (trimmed !in artistRunParts) artistRunParts.add(trimmed)
                } else if (navBid.startsWith("MPRE") || navBid.startsWith("OLAK")) {
                    if (parsedAlbumFromRuns.isEmpty()) parsedAlbumFromRuns = trimmed
                    if (parsedAlbumIdFromRuns == null) parsedAlbumIdFromRuns = navBid
                } else if (!reachedDot && !SearchRankingEngine.isMetadataNoiseToken(trimmed)) {
                    val cleanText = trimmed.replace(",", "").replace("&", "").trim()
                    if (cleanText.isNotBlank() && cleanText !in artistRunParts) artistRunParts.add(cleanText)
                }
            }
            if (artistRunParts.isNotEmpty()) {
                parsedArtistFromRuns = SearchRankingEngine.formatArtistsDisplay(artistRunParts)
            }
        }

        val resolvedArtist = when {
            kind == YtMusicItemKind.ARTIST -> col0
            artist.isNotBlank() -> artist
            parsedArtistFromRuns.isNotBlank() -> parsedArtistFromRuns
            else -> "Unknown Artist"
        }
        val resolvedAlbum = when {
            kind != YtMusicItemKind.SONG -> ""
            parsedAlbumFromRuns.isNotBlank() -> parsedAlbumFromRuns
            else -> album
        }

        return YtMusicItem(
            id = id,
            title = col0,
            subtitle = col1,
            artist = resolvedArtist,
            album = resolvedAlbum,
            albumId = parsedAlbumIdFromRuns,
            artworkUrl = thumb,
            durationSec = durSec,
            kind = kind,
            browseId = browseId.takeIf { it.isNotBlank() },
            playlistId = watchEndpoint?.optString("playlistId")?.takeIf { it.isNotBlank() },
            musicVideoType = mvType,
            setVideoId = setVid,
            viewCount = colViews,
            recencyScore = colRecency,
            isExplicit = explicitBadge
        )
    }

    private fun extractMusicVideoType(node: Any?): String? {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("watchEndpointMusicConfig")
                    ?.optString("musicVideoType")
                    ?.takeIf { it.isNotBlank() }
                    ?.let { return it }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key == "counterpart" || key == "counterpartRenderer") continue
                    extractMusicVideoType(node.opt(key))?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    extractMusicVideoType(node.opt(i))?.let { return it }
                }
            }
        }
        return null
    }

    private fun extractRunsText(obj: JSONObject?): String {
        if (obj == null) return ""
        obj.optString("simpleText").takeIf { it.isNotBlank() }?.let { return it }
        val runs = obj.optJSONArray("runs") ?: return ""
        return buildString {
            for (i in 0 until runs.length()) {
                append(runs.optJSONObject(i)?.optString("text").orEmpty())
            }
        }
    }

    private fun bestThumbUrl(thumbObj: JSONObject?): String? {
        val arr = thumbObj?.optJSONArray("thumbnails") ?: return null
        var best: String? = null
        var bestW = -1
        for (i in 0 until arr.length()) {
            val t = arr.optJSONObject(i) ?: continue
            var u = t.optString("url").trim()
            if (u.startsWith("//")) u = "https:$u"
            val w = t.optInt("width", i)
            if (u.startsWith("http") && w >= bestW) {
                best = u
                bestW = w
            }
        }
        return best
    }

    private fun upgradeThumb(url: String?): String? =
        com.nivak.player.data.addons.BitChordParser.upgradeArtworkUrl(url)

    /** Returns false for gray / desaturated / overly pale or pitch-dark stripe colors from YouTube. */
    private fun isVibrantMoodColor(colorHex: Long): Boolean {
        if (colorHex == 0L) return false
        val r = ((colorHex shr 16) and 0xFF).toInt()
        val g = ((colorHex shr 8) and 0xFF).toInt()
        val b = (colorHex and 0xFF).toInt()
        val maxC = maxOf(r, g, b)
        val minC = minOf(r, g, b)
        val chroma = maxC - minC
        return chroma >= 48 && maxC >= 110 && minC <= 200
    }

    internal fun parseHumanDurationSec(text: String): Int {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return 0
        if (trimmed.contains(":")) {
            val clock = parseDurationSec(trimmed)
            if (clock > 0) return clock
        }
        var total = 0
        val hr = Regex("""(\d+)\s*(?:hr|hrs|hour|hours|h)\b""", RegexOption.IGNORE_CASE).find(trimmed)?.groupValues?.get(1)?.toIntOrNull()
        val min = Regex("""(\d+)\s*(?:min|mins|minute|minutes|m)\b""", RegexOption.IGNORE_CASE).find(trimmed)?.groupValues?.get(1)?.toIntOrNull()
        val sec = Regex("""(\d+)\s*(?:sec|secs|second|seconds|s)\b""", RegexOption.IGNORE_CASE).find(trimmed)?.groupValues?.get(1)?.toIntOrNull()
        if (hr != null) total += hr * 3600
        if (min != null) total += min * 60
        if (sec != null) total += sec
        return total
    }

    private fun parseDurationSec(text: String): Int {
        val parts = text.trim().split(":").mapNotNull { it.toIntOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> 0
        }
    }

    private fun findContinuationToken(node: Any?): String? {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("nextRadioContinuationData")?.optString("continuation")?.takeIf { it.isNotBlank() }?.let { return it }
                node.optJSONObject("nextContinuationData")?.optString("continuation")?.takeIf { it.isNotBlank() }?.let { return it }
                node.optJSONObject("continuationCommand")?.optString("token")?.takeIf { it.isNotBlank() }?.let { return it }
                val keys = node.keys()
                while (keys.hasNext()) {
                    findContinuationToken(node.opt(keys.next()))?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findContinuationToken(node.opt(i))?.let { return it }
                }
            }
        }
        return null
    }

    private val loudnessDbByVideoId = java.util.Collections.synchronizedMap(
        object : LinkedHashMap<String, Float>(256, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Float>?): Boolean =
                size > 256
        }
    )

    fun loudnessDbFor(videoId: String?): Float? =
        videoId?.trim()?.takeIf { it.isNotEmpty() }?.let { loudnessDbByVideoId[it] }

    private val heatmapCache = java.util.Collections.synchronizedMap(
        object : LinkedHashMap<String, OptionalHeatmap>(128, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, OptionalHeatmap>?): Boolean =
                size > 128
        }
    )

    private class OptionalHeatmap(val heatmap: com.nivak.player.domain.player.BestPartAnalyzer.Heatmap?)

    /**
     * Fetches YouTube's public "Most replayed" heatmap curve from youtube.com WEB `/next`.
     * Returns null (and caches the miss briefly) when the video has no heatmap markers.
     */
    suspend fun fetchWebHeatmap(videoId: String): com.nivak.player.domain.player.BestPartAnalyzer.Heatmap? =
        withContext(Dispatchers.IO) {
            val cleanId = videoId.trim()
            if (cleanId.length != 11) return@withContext null
            heatmapCache[cleanId]?.let { return@withContext it.heatmap }

            val lang = Locale.getDefault().language.ifBlank { "en" }
            val region = Locale.getDefault().country.ifBlank { "US" }
            val payload = JSONObject().apply {
                put("videoId", cleanId)
                put(
                    "context",
                    JSONObject().put(
                        "client",
                        JSONObject()
                            .put("clientName", "WEB")
                            .put("clientVersion", WEB_CLIENT_VERSION)
                            .put("hl", lang)
                            .put("gl", region)
                    )
                )
            }
            val raw: String? = runCatching {
                val req = Request.Builder()
                    .url("$YOUTUBE_ORIGIN/youtubei/v1/next?prettyPrint=false")
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .header("Origin", YOUTUBE_ORIGIN)
                    .header("Referer", "$YOUTUBE_ORIGIN/watch?v=$cleanId")
                    .header("User-Agent", USER_AGENT)
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    resp.body?.string()
                }
            }.getOrNull()
            val heat = raw?.let { com.nivak.player.domain.player.BestPartAnalyzer.parseHeatmap(it) }
            heatmapCache[cleanId] = OptionalHeatmap(heat)
            heat
        }

    private fun collectMoodButtons(node: Any?, out: MutableList<YtMusicMood>) {
        when (node) {
            is JSONObject -> {
                val btn = node.optJSONObject("musicNavigationButtonRenderer")
                if (btn != null) {
                    val label = extractRunsText(btn.optJSONObject("buttonText")).trim()
                    val ep = btn.optJSONObject("clickCommand")?.optJSONObject("browseEndpoint")
                    val bid = ep?.optString("browseId").orEmpty()
                    val params = ep?.optString("params").orEmpty()
                    val rawColor = btn.optJSONObject("solid")?.optLong("leftStripeColor", 0L) ?: 0L
                    val colorHex = if (rawColor != 0L) (rawColor or 0xFF000000L) else 0L
                    if (label.isNotBlank()) {
                        out.add(YtMusicMood(label, colorHex, bid, params))
                    }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext()) collectMoodButtons(node.opt(keys.next()), out)
            }
            is JSONArray -> for (i in 0 until node.length()) collectMoodButtons(node.opt(i), out)
        }
    }

    private fun findFirstObjectByKey(node: Any?, key: String): JSONObject? {
        when (node) {
            is JSONObject -> {
                if (node.has(key)) {
                    node.optJSONObject(key)?.let { return it }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    findFirstObjectByKey(node.opt(keys.next()), key)?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findFirstObjectByKey(node.opt(i), key)?.let { return it }
                }
            }
        }
        return null
    }

    companion object {
        const val MUSIC_VIDEO_TYPE_ATV = "MUSIC_VIDEO_TYPE_ATV"
        const val MUSIC_VIDEO_TYPE_PODCAST_EPISODE = "MUSIC_VIDEO_TYPE_PODCAST_EPISODE"
        private const val VIDEOS_FILTER_PARAMS = "EgWKAQIQAWoKEAkQBRAKEAMQBA%3D%3D"
        private const val DEFAULT_WEB_REMIX_VERSION = "1.20260707.12.00"
        private const val WEB_CLIENT_VERSION = "2.20250101.00.00"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val MUSIC_ORIGIN = "https://music.youtube.com"
        private const val YOUTUBE_ORIGIN = "https://www.youtube.com"
        private const val PROBE_AUTH_BOUNDARY_BYTES = 1024L * 1024L
        private const val PROBE_READ_BYTES = 16L * 1024L
        private const val PROBE_FALLBACK_WINDOW_BYTES = 256L * 1024L
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"

        private val VIEW_COUNT_REGEX = Regex("""(\d+(?:[.,]\d+)?)\s*([kmb])?\s*(?:views?|plays?)""", RegexOption.IGNORE_CASE)

        internal fun parseViewCount(text: String): Long {
            if (text.isBlank()) return 0L
            val m = VIEW_COUNT_REGEX.find(text) ?: return 0L
            val rawNum = m.groupValues[1].replace(",", "")
            val value = rawNum.toDoubleOrNull() ?: return 0L
            val mult = when (m.groupValues[2].lowercase()) {
                "b" -> 1_000_000_000.0
                "m" -> 1_000_000.0
                "k" -> 1_000.0
                else -> 1.0
            }
            return (value * mult).toLong().coerceAtLeast(0L)
        }

        internal fun parseHumanDurationSec(text: String): Int {
            val trimmed = text.trim()
            if (trimmed.isBlank()) return 0
            if (trimmed.contains(":")) {
                val parts = trimmed.split(":").mapNotNull { it.toIntOrNull() }
                val clock = when (parts.size) {
                    2 -> parts[0] * 60 + parts[1]
                    3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
                    else -> 0
                }
                if (clock > 0) return clock
            }
            var total = 0
            val hr = Regex("""(\d+)\s*(?:hr|hrs|hour|hours|h)\b""", RegexOption.IGNORE_CASE).find(trimmed)?.groupValues?.get(1)?.toIntOrNull()
            val min = Regex("""(\d+)\s*(?:min|mins|minute|minutes|m)\b""", RegexOption.IGNORE_CASE).find(trimmed)?.groupValues?.get(1)?.toIntOrNull()
            val sec = Regex("""(\d+)\s*(?:sec|secs|second|seconds|s)\b""", RegexOption.IGNORE_CASE).find(trimmed)?.groupValues?.get(1)?.toIntOrNull()
            if (hr != null) total += hr * 3600
            if (min != null) total += min * 60
            if (sec != null) total += sec
            return total
        }

        internal fun isVideoOnlyShelfTitle(title: String): Boolean {
            val t = title.trim().lowercase()
            return t == "videos" ||
                t == "music videos" ||
                t.contains("music video") ||
                t.contains("related video") ||
                t.contains("recommended video")
        }

        internal fun isPodcastShelfTitle(title: String): Boolean {
            val t = title.trim().lowercase()
            return t == "podcasts" ||
                t == "podcast" ||
                t.contains("podcast") ||
                t.contains("episodes for you") ||
                t.contains("popular episodes") ||
                t.contains("shows for you")
        }

        internal fun filterShelvesStatic(
            shelves: List<YtMusicHomeShelf>,
            hideVideoSongs: Boolean,
            podcastsEnabled: Boolean = false
        ): List<YtMusicHomeShelf> {
            return shelves.mapNotNull { shelf ->
                if (hideVideoSongs && isVideoOnlyShelfTitle(shelf.title)) return@mapNotNull null
                if (!podcastsEnabled && isPodcastShelfTitle(shelf.title)) return@mapNotNull null
                val filtered = shelf.items.mapNotNull {
                    it.resolveAudioOnly(hideVideoSongs = hideVideoSongs, podcastsEnabled = podcastsEnabled)
                }.distinctBy { "${it.kind}_${it.id}_${it.browseId}" }
                if (filtered.isEmpty() && shelf.items.isNotEmpty()) null
                else shelf.copy(items = filtered)
            }
        }

        internal fun buildCollaborationEditBody(
            playlistId: String,
            enable: Boolean,
            setPrivacyUnlisted: Boolean = false
        ): JSONObject {
            val cleanId = playlistId.trim().removePrefix("VL")
            val actions = JSONArray()
            if (enable) {
                if (setPrivacyUnlisted) {
                    actions.put(
                        JSONObject()
                            .put("action", "ACTION_SET_PLAYLIST_PRIVACY")
                            .put("playlistPrivacy", "UNLISTED")
                    )
                }
                actions.put(JSONObject().put("action", "ACTION_CREATE_COLLABORATION_INVITE_LINK"))
            } else {
                actions.put(
                    JSONObject()
                        .put("action", "ACTION_SET_CLOSED_TO_CONTRIBUTIONS")
                        .put("closedToContributions", true)
                )
            }
            return JSONObject()
                .put("playlistId", cleanId)
                .put("actions", actions)
        }

        internal fun findPrimaryPlaylistShelf(resp: JSONObject): JSONObject? {
            fun findObj(node: Any?, key: String): JSONObject? {
                when (node) {
                    is JSONObject -> {
                        if (node.has(key)) node.optJSONObject(key)?.let { return it }
                        val keys = node.keys()
                        while (keys.hasNext()) findObj(node.opt(keys.next()), key)?.let { return it }
                    }
                    is JSONArray -> {
                        for (i in 0 until node.length()) findObj(node.opt(i), key)?.let { return it }
                    }
                }
                return null
            }
            findObj(resp, "musicPlaylistShelfRenderer")?.let { return it }
            return findObj(resp, "musicShelfRenderer")?.takeUnless { shelf ->
                val titleRuns = shelf.optJSONObject("title")?.optJSONArray("runs")
                val st = buildString {
                    if (titleRuns != null) {
                        for (i in 0 until titleRuns.length()) {
                            append(titleRuns.optJSONObject(i)?.optString("text").orEmpty())
                        }
                    }
                }.trim()
                st.contains("suggest", ignoreCase = true) ||
                    st.contains("recommend", ignoreCase = true) ||
                    st.contains("related", ignoreCase = true)
            }
        }

        internal fun buildJoinCollaborationBody(playlistId: String, joinToken: String): JSONObject {
            val cleanId = playlistId.trim().removePrefix("VL")
            val action = JSONObject()
                .put("action", "ACTION_JOIN_COLLABORATION")
                .put("joinCollaborationToken", joinToken.trim())
            return JSONObject()
                .put("playlistId", cleanId)
                .put("actions", JSONArray().put(action))
        }
    }
}
