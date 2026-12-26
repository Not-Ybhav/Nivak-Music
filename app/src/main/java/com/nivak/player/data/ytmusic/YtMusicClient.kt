package com.nivak.player.data.ytmusic

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

enum class OnlineSearchFilter(val label: String, val ytParams: String?) {
    ALL("All", null),
    SONGS("Songs", "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D"),
    ARTISTS("Artists", "EgWKAQIgAWoKEAkQBRAKEAMQBA%3D%3D"),
    ALBUMS("Albums", "EgWKAQIYAWoKEAkQBRAKEAMQBA%3D%3D"),
    PLAYLISTS("Playlists", "EgWKAQIoAWoKEAkQBRAKEAMQBA%3D%3D")
}

data class YtMusicItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val artist: String = "",
    val album: String = "",
    val artworkUrl: String? = null,
    val durationSec: Int = 0,
    val kind: YtMusicItemKind = YtMusicItemKind.SONG,
    val browseId: String? = null,
    val playlistId: String? = null
)

enum class YtMusicItemKind {
    SONG, ARTIST, ALBUM, PLAYLIST
}

data class YtMusicHomeShelf(
    val title: String,
    val items: List<YtMusicItem>,
    val isSongList: Boolean = false
)

data class YtMusicMood(
    val title: String,
    val colorHex: Long,
    val browseId: String = "",
    val params: String = ""
)

data class YtMusicSearchResponse(
    val topResult: YtMusicItem? = null,
    val songs: List<YtMusicItem> = emptyList(),
    val artists: List<YtMusicItem> = emptyList(),
    val albums: List<YtMusicItem> = emptyList(),
    val playlists: List<YtMusicItem> = emptyList()
) {
    val isEmpty: Boolean
        get() = topResult == null && songs.isEmpty() && artists.isEmpty() && albums.isEmpty() && playlists.isEmpty()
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
    val isAlbum: Boolean = false
)

data class YtMusicArtistShelf(
    val title: String,
    val items: List<YtMusicItem>,
    val isSongList: Boolean = false
)

data class YtMusicArtistPage(
    val browseId: String,
    val name: String,
    val bannerUrl: String? = null,
    val description: String = "",
    val subscribers: String = "",
    val monthlyListeners: String = "",
    val topSongs: List<YtMusicItem> = emptyList(),
    val shelves: List<YtMusicArtistShelf> = emptyList()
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
    private val authStore: YtMusicAuthStore
) {
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(8, 2, TimeUnit.MINUTES))
        .pingInterval(15, TimeUnit.SECONDS)
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
    suspend fun fetchAccountInfo(): YtMusicAccountInfo? = withContext(Dispatchers.IO) {
        if (!authStore.session.value.isSignedIn) return@withContext null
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
        // Follow up to 4 continuation tokens so we get ALL shelves (Listen again, Mixed for you,
        // Trending songs for you, Albums for you, Your daily discover, etc.)
        var token = findContinuationToken(firstResp)
        var hops = 0
        while (!token.isNullOrBlank() && hops < 4) {
            val contResp = postMusic("browse", JSONObject().put("continuation", token), requireAuth = false) ?: break
            parseShelves(contResp).forEach { shelf ->
                if (seenTitles.add(shelf.title.lowercase())) allShelves.add(shelf)
            }
            token = findContinuationToken(contResp)
            hops++
        }
        allShelves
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
            listOf(
                YtMusicMood("Heartbreak", 0xFFD9382E),
                YtMusicMood("Focus", 0xFFE65100),
                YtMusicMood("Relax", 0xFF1E88E5),
                YtMusicMood("Feeling Blue", 0xFF283593),
                YtMusicMood("Energize", 0xFF2E7D32),
                YtMusicMood("Feel Good", 0xFF00897B),
                YtMusicMood("Love", 0xFFD81B60)
            )
        }
    }

    suspend fun fetchMoodTracks(mood: YtMusicMood): List<YtMusicItem> = withContext(Dispatchers.IO) {
        if (mood.browseId.isNotBlank() && mood.params.isNotBlank()) {
            val body = JSONObject().put("browseId", mood.browseId).put("params", mood.params)
            val resp = postMusic("browse", body, requireAuth = false)
            if (resp != null) {
                val items = mutableListOf<YtMusicItem>()
                collectResponsiveListItems(resp, items)
                collectTwoRowItems(resp, items)
                val songs = items.filter { it.kind == YtMusicItemKind.SONG }.distinctBy { it.id }
                if (songs.isNotEmpty()) return@withContext songs
            }
        }
        search("${mood.title} music", OnlineSearchFilter.SONGS).songs
    }

    suspend fun fetchLikedSongs(): List<YtMusicItem> = withContext(Dispatchers.IO) {
        if (!authStore.session.value.isSignedIn) return@withContext emptyList()
        for (bid in listOf("VLLM", "LM", "FEmusic_liked_videos")) {
            val tracks = fetchCollectionTracks(bid, requireAuth = true)
            if (tracks.isNotEmpty()) return@withContext tracks
        }
        emptyList()
    }

    /** Likes or unlikes a track on the user's YouTube Music account when signed in. */
    suspend fun rateVideo(videoId: String, liked: Boolean): Boolean = withContext(Dispatchers.IO) {
        if (!authStore.session.value.isSignedIn || videoId.isBlank()) return@withContext false
        val endpoint = if (liked) "like/like" else "like/removelike"
        val body = JSONObject().put("target", JSONObject().put("videoId", videoId))
        val resp = postMusic(endpoint, body, requireAuth = true) ?: return@withContext false
        !resp.has("error")
    }

    suspend fun fetchPlaylists(): List<YtMusicItem> = withContext(Dispatchers.IO) {
        if (!authStore.session.value.isSignedIn) return@withContext emptyList()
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
        }.distinctBy { it.browseId ?: it.id }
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
        requireAuth: Boolean = false
    ): YtMusicCollectionPage = withContext(Dispatchers.IO) {
        val normalizedId = when {
            browseId.startsWith("PL") || browseId.startsWith("OLAK") || browseId == "LM" -> "VL$browseId"
            else -> browseId
        }
        val body = JSONObject().put("browseId", normalizedId)
        val resp = postMusic("browse", body, requireAuth = requireAuth)
            ?: return@withContext YtMusicCollectionPage(
                browseId = browseId,
                title = fallbackTitle,
                subtitle = fallbackSubtitle,
                artworkUrl = fallbackArtwork
            )

        val header = findFirstObjectByKey(resp, "musicResponsiveHeaderRenderer")
            ?: findFirstObjectByKey(resp, "musicDetailHeaderRenderer")
        val title = extractRunsText(header?.optJSONObject("title")).trim().ifBlank { fallbackTitle }
        val subtitle = extractRunsText(header?.optJSONObject("subtitle")).trim().ifBlank { fallbackSubtitle }
        val secondSubtitle = extractRunsText(header?.optJSONObject("secondSubtitle")).trim()
        val artist = extractRunsText(header?.optJSONObject("straplineTextOne")).trim()
            .ifBlank { subtitle.split(" • ").firstOrNull { !it.equals("Album", true) && !it.equals("Single", true) && !it.equals("EP", true) && !it.equals("Playlist", true) }.orEmpty() }
        val year = Regex("""\b(19|20)\d{2}\b""").find(subtitle)?.value?.toIntOrNull() ?: 0
        val art = upgradeThumb(
            bestThumbUrl(header?.optJSONObject("thumbnail")?.optJSONObject("musicThumbnailRenderer")?.optJSONObject("thumbnail"))
                ?: bestThumbUrl(header?.optJSONObject("thumbnail")?.optJSONObject("croppedSquareThumbnailRenderer")?.optJSONObject("thumbnail"))
        ) ?: fallbackArtwork

        val items = mutableListOf<YtMusicItem>()
        collectResponsiveListItems(resp, items)
        val songs = items.filter { it.id.isNotBlank() && it.kind == YtMusicItemKind.SONG }
            .distinctBy { it.id }
            .map { s ->
                s.copy(
                    artworkUrl = s.artworkUrl ?: art,
                    album = s.album.ifBlank { title },
                    artist = if (s.artist == "Unknown Artist" && artist.isNotBlank()) artist else s.artist
                )
            }
        val combinedSubtitle = listOf(subtitle, secondSubtitle).filter { it.isNotBlank() }.joinToString(" • ")
        YtMusicCollectionPage(
            browseId = browseId,
            title = title,
            artist = artist,
            subtitle = combinedSubtitle,
            year = year,
            artworkUrl = art,
            tracks = songs,
            isAlbum = normalizedId.startsWith("MPRE") || subtitle.contains("Album", true) || subtitle.contains("Single", true)
        )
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
        val subscribers = extractRunsText(
            header?.optJSONObject("subscriptionButton")
                ?.optJSONObject("subscribeButtonRenderer")
                ?.optJSONObject("subscriberCountText")
        ).ifBlank {
            extractRunsText(
                header?.optJSONObject("subscriptionButton")
                    ?.optJSONObject("subscribeButtonRenderer")
                    ?.optJSONObject("longSubscriberCountText")
            )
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
            YtMusicArtistShelf(title = s.title, items = s.items, isSongList = s.isSongList)
        }

        YtMusicArtistPage(
            browseId = browseId,
            name = name,
            bannerUrl = banner,
            description = description,
            subscribers = subscribers,
            monthlyListeners = monthlyListeners,
            topSongs = distinctTop,
            shelves = rawShelves
        )
    }

    /**
     * Resolves a direct playable audio URL from YouTube's InnerTube `/player` endpoint
     * (zero addons required — verified live against `www.youtube.com`).
     * Races `ANDROID_VR` and `IOS` over a pooled HTTP/2 connection for BitChord-speed
     * instant start, falling back sequentially to `ANDROID` and legacy `IOS`.
     */
    suspend fun resolveDirectAudioStream(videoId: String): YtMusicDirectStream? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null
        val vrClient = PlayerClientSpec(
            name = "ANDROID_VR",
            version = "1.65.10",
            clientId = "28",
            host = YOUTUBE_ORIGIN,
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            sdkVersion = 32,
            deviceMake = "Oculus",
            deviceModel = "Quest 3",
            osName = "Android",
            osVersion = "12L"
        )
        val iosClient = PlayerClientSpec(
            name = "IOS",
            version = "20.10.4",
            clientId = "5",
            host = YOUTUBE_ORIGIN,
            userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            deviceMake = "Apple",
            deviceModel = "iPhone16,2",
            osName = "iPhone",
            osVersion = "18.3.2.22D82"
        )
        val fallbacks = listOf(
            PlayerClientSpec(
                name = "ANDROID",
                version = "20.10.38",
                clientId = "3",
                host = YOUTUBE_ORIGIN,
                userAgent = "com.google.android.youtube/20.10.38 (Linux; U; Android 14; gzip)",
                sdkVersion = 34,
                osName = "Android",
                osVersion = "14"
            ),
            PlayerClientSpec(
                name = "IOS",
                version = "20.03.02",
                clientId = "5",
                host = YOUTUBE_ORIGIN,
                userAgent = "com.google.ios.youtube/20.03.02 (iPhone16,2; U; CPU iOS 18_2 like Mac OS X;)",
                deviceMake = "Apple",
                deviceModel = "iPhone16,2",
                osName = "iPhone",
                osVersion = "18.2"
            )
        )

        val primaryWinner = coroutineScope {
            val pending = listOf(vrClient, iosClient).map { spec ->
                async(Dispatchers.IO) { fetchPlayerAudioForClient(videoId, spec) }
            }.toMutableList()
            try {
                while (pending.isNotEmpty()) {
                    val (winner, stream) = select {
                        pending.forEach { d -> d.onAwait { d to it } }
                    }
                    pending.remove(winner)
                    if (stream != null) return@coroutineScope stream
                }
                null
            } finally {
                pending.forEach { it.cancel() }
            }
        }
        if (primaryWinner != null) {
            com.nivak.player.data.addons.StreamTransportRegistry.declareHeaders(primaryWinner.url, primaryWinner.headers)
            return@withContext primaryWinner
        }

        for (client in fallbacks) {
            val stream = fetchPlayerAudioForClient(videoId, client)
            if (stream != null) {
                com.nivak.player.data.addons.StreamTransportRegistry.declareHeaders(stream.url, stream.headers)
                return@withContext stream
            }
        }
        null
    }

    private data class PlayerClientSpec(
        val name: String,
        val version: String,
        val clientId: String,
        val host: String,
        val userAgent: String,
        val sdkVersion: Int? = null,
        val deviceMake: String? = null,
        val deviceModel: String? = null,
        val osName: String? = null,
        val osVersion: String? = null
    )

    private fun fetchPlayerAudioForClient(videoId: String, spec: PlayerClientSpec): YtMusicDirectStream? {
        return try {
            val clientObj = JSONObject()
                .put("clientName", spec.name)
                .put("clientVersion", spec.version)
                .put("hl", "en")
                .put("gl", "US")
            spec.sdkVersion?.let { clientObj.put("androidSdkVersion", it) }
            spec.deviceMake?.let { clientObj.put("deviceMake", it) }
            spec.deviceModel?.let { clientObj.put("deviceModel", it) }
            spec.osName?.let { clientObj.put("osName", it) }
            spec.osVersion?.let { clientObj.put("osVersion", it) }
            val payload = JSONObject()
                .put("videoId", videoId)
                .put("contentCheckOk", true)
                .put("racyCheckOk", true)
                .put("context", JSONObject().put("client", clientObj))
                .toString()

            val req = Request.Builder()
                .url("${spec.host}/youtubei/v1/player?prettyPrint=false")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .header("User-Agent", spec.userAgent)
                .header("X-YouTube-Client-Name", spec.clientId)
                .header("X-YouTube-Client-Version", spec.version)
                .build()
            val text = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string().orEmpty()
            }
            if (text.isBlank()) return null
            val root = JSONObject(text)
            val playability = root.optJSONObject("playabilityStatus")?.optString("status").orEmpty()
            if (playability.isNotBlank() && !playability.equals("OK", ignoreCase = true)) {
                return null
            }
            val streamingData = root.optJSONObject("streamingData") ?: return null
            val mediaHeaders = mapOf("User-Agent" to spec.userAgent)

            fun pickBestAudio(arr: JSONArray?): YtMusicDirectStream? {
                if (arr == null) return null
                var best: YtMusicDirectStream? = null
                var bestScore = -1
                for (i in 0 until arr.length()) {
                    val f = arr.optJSONObject(i) ?: continue
                    val mime = f.optString("mimeType")
                    if (!mime.startsWith("audio/")) continue
                    val url = f.optString("url").trim()
                    if (!url.startsWith("http")) continue
                    val bitrate = f.optInt("bitrate", 0)
                    val sr = f.optString("audioSampleRate").toIntOrNull() ?: 48000
                    val isOpus = mime.contains("opus", true)
                    val codec = if (isOpus) "OPUS" else "AAC"
                    // Prefer highest bitrate audio (slight bonus for AAC/M4A compatibility on downloads)
                    val score = bitrate + (if (!isOpus) 15_000 else 0)
                    if (score > bestScore) {
                        bestScore = score
                        best = YtMusicDirectStream(
                            url = url,
                            mimeType = mime.substringBefore(';').trim(),
                            codec = codec,
                            bitrateKbps = bitrate / 1000,
                            sampleRateHz = sr,
                            headers = mediaHeaders
                        )
                    }
                }
                return best
            }

            pickBestAudio(streamingData.optJSONArray("adaptiveFormats"))
                ?: pickBestAudio(streamingData.optJSONArray("formats"))
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Extracts the **Up Next / Radio Queue** directly from YouTube Music (`next` endpoint)
     * just like BitChord!
     */
    suspend fun fetchUpNextQueue(videoId: String, playlistId: String? = null): List<YtMusicItem> =
        withContext(Dispatchers.IO) {
            if (videoId.isBlank()) return@withContext emptyList()
            val body = JSONObject().apply {
                put("videoId", videoId)
                put("playlistId", playlistId?.takeIf { it.isNotBlank() } ?: "RDAMVM$videoId")
                put("isAudioOnly", true)
            }
            val resp = postMusic("next", body, requireAuth = false) ?: return@withContext emptyList()
            val panel = findFirstObjectByKey(resp, "playlistPanelRenderer") ?: return@withContext emptyList()
            val contents = panel.optJSONArray("contents") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until contents.length()) {
                    val wrapper = contents.optJSONObject(i) ?: continue
                    val r = wrapper.optJSONObject("playlistPanelVideoRenderer") ?: continue
                    val vid = r.optString("videoId").trim()
                    if (vid.isBlank() || vid == videoId) continue
                    val title = extractRunsText(r.optJSONObject("title")).trim()
                    if (title.isBlank()) continue
                    val byline = extractRunsText(r.optJSONObject("shortBylineText"))
                        .ifBlank { extractRunsText(r.optJSONObject("longBylineText")) }
                    val parts = byline.split(" • ").map { it.trim() }.filter { it.isNotBlank() }
                    val artist = parts.firstOrNull().orEmpty().ifBlank { "Unknown Artist" }
                    val album = parts.getOrNull(1)?.takeUnless { it.matches(Regex("""\d{4}""")) }.orEmpty()
                    val durText = extractRunsText(r.optJSONObject("lengthText"))
                    val thumb = upgradeThumb(bestThumbUrl(r.optJSONObject("thumbnail")))
                    add(
                        YtMusicItem(
                            id = vid,
                            title = title,
                            subtitle = artist,
                            artist = artist,
                            album = album,
                            artworkUrl = thumb,
                            durationSec = parseDurationSec(durText),
                            kind = YtMusicItemKind.SONG
                        )
                    )
                }
            }.distinctBy { it.id }
        }

    suspend fun fetchSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isBlank()) return@withContext emptyList()
        val resp = postMusic("music/get_search_suggestions", JSONObject().put("input", clean), requireAuth = false)
            ?: return@withContext emptyList()
        val out = mutableListOf<String>()
        fun walk(node: Any?) {
            when (node) {
                is JSONObject -> {
                    val renderer = node.optJSONObject("searchSuggestionRenderer")
                    if (renderer != null) {
                        val txt = extractRunsText(renderer.optJSONObject("suggestion")).trim()
                        if (txt.isNotBlank()) out.add(txt)
                    }
                    val keys = node.keys()
                    while (keys.hasNext()) walk(node.opt(keys.next()))
                }
                is JSONArray -> for (i in 0 until node.length()) walk(node.opt(i))
            }
        }
        walk(resp)
        out.distinctBy { it.lowercase() }.take(8)
    }

    suspend fun search(query: String, filter: OnlineSearchFilter = OnlineSearchFilter.ALL): YtMusicSearchResponse =
        withContext(Dispatchers.IO) {
            val clean = query.trim()
            if (clean.isBlank()) return@withContext YtMusicSearchResponse()
            val body = JSONObject().put("query", clean)
            if (filter.ytParams != null) {
                body.put("params", java.net.URLDecoder.decode(filter.ytParams, "UTF-8"))
            }
            val resp = postMusic("search", body, requireAuth = false) ?: return@withContext YtMusicSearchResponse()
            val topCard = if (filter == OnlineSearchFilter.ALL) parseTopCardResult(resp) else null
            val all = mutableListOf<YtMusicItem>()
            collectResponsiveListItems(resp, all)
            collectTwoRowItems(resp, all)
            val distinct = all.distinctBy { "${it.kind}_${it.id}_${it.browseId}" }
            val rawSongs = distinct.filter { it.kind == YtMusicItemKind.SONG }
            val rawArtists = distinct.filter { it.kind == YtMusicItemKind.ARTIST }
            val rawAlbums = distinct.filter { it.kind == YtMusicItemKind.ALBUM }
            val rawPlaylists = distinct.filter { it.kind == YtMusicItemKind.PLAYLIST }

            val rankedSongs = rankAndDedupeYtItems(clean, rawSongs)
            val rankedArtists = rankAndDedupeYtItems(clean, rawArtists)
            val rankedAlbums = rankAndDedupeYtItems(clean, rawAlbums)
            val rankedPlaylists = rankAndDedupeYtItems(clean, rawPlaylists)

            val resolvedTop = if (filter == OnlineSearchFilter.ALL) {
                topCard ?: pickSmartTopResult(clean, rankedArtists, rankedAlbums, rankedSongs, rankedPlaylists)
            } else null

            YtMusicSearchResponse(
                topResult = resolvedTop,
                songs = rankedSongs,
                artists = rankedArtists,
                albums = rankedAlbums,
                playlists = rankedPlaylists
            )
        }

    private fun parseTopCardResult(root: JSONObject): YtMusicItem? {
        val card = findFirstObjectByKey(root, "musicCardShelfRenderer") ?: return null
        val title = extractRunsText(card.optJSONObject("title")).trim()
        if (title.isBlank()) return null
        val subtitle = extractRunsText(card.optJSONObject("subtitle")).trim()
        val thumb = upgradeThumb(
            bestThumbUrl(
                card.optJSONObject("thumbnail")?.optJSONObject("musicThumbnailRenderer")?.optJSONObject("thumbnail")
            )
        )
        val nav = card.optJSONObject("onTap")
            ?: card.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)?.optJSONObject("navigationEndpoint")
        val watch = nav?.optJSONObject("watchEndpoint")
        val browse = nav?.optJSONObject("browseEndpoint")
        val watchId = watch?.optString("videoId").orEmpty()
        val browseId = browse?.optString("browseId").orEmpty()
        val kind = when {
            watchId.isNotBlank() && !browseId.startsWith("MPRE") && !browseId.startsWith("VL") && !browseId.startsWith("UC") -> YtMusicItemKind.SONG
            browseId.startsWith("UC") -> YtMusicItemKind.ARTIST
            browseId.startsWith("MPRE") -> YtMusicItemKind.ALBUM
            browseId.startsWith("VL") || browseId.startsWith("PL") -> YtMusicItemKind.PLAYLIST
            subtitle.contains("Artist", true) -> YtMusicItemKind.ARTIST
            subtitle.contains("Album", true) || subtitle.contains("Single", true) || subtitle.contains("EP", true) -> YtMusicItemKind.ALBUM
            subtitle.contains("Playlist", true) -> YtMusicItemKind.PLAYLIST
            watchId.isNotBlank() -> YtMusicItemKind.SONG
            else -> YtMusicItemKind.SONG
        }
        val id = if (kind == YtMusicItemKind.SONG) watchId else browseId.ifBlank { watchId }
        if (id.isBlank()) return null
        val parts = subtitle.split(" • ").map { it.trim() }.filter { it.isNotBlank() }
        val artist = parts.firstOrNull {
            !it.equals("Song", true) && !it.equals("Video", true) && !it.equals("Album", true) &&
                !it.equals("Single", true) && !it.equals("EP", true) && !it.equals("Artist", true) &&
                !it.equals("Playlist", true) && !it.contains("audience", true) && !it.contains("subscribers", true) &&
                !it.contains("views", true) && !it.contains("plays", true) && !it.contains(":")
        }.orEmpty()
        val durSec = parts.lastOrNull()?.takeIf { it.contains(":") }?.let(::parseDurationSec) ?: 0
        return YtMusicItem(
            id = id,
            title = title,
            subtitle = subtitle,
            artist = if (kind == YtMusicItemKind.ARTIST) title else artist,
            artworkUrl = thumb,
            durationSec = durSec,
            kind = kind,
            browseId = browseId.takeIf { it.isNotBlank() },
            playlistId = watch?.optString("playlistId")?.takeIf { it.isNotBlank() }
        )
    }

    private fun rankAndDedupeYtItems(query: String, items: List<YtMusicItem>): List<YtMusicItem> {
        if (items.size <= 1) return items
        val deduped = LinkedHashMap<String, Pair<YtMusicItem, Double>>(items.size)
        for ((idx, item) in items.withIndex()) {
            val score = com.nivak.player.domain.search.FuzzySearchEngine.scoreTextPair(
                rawQuery = query,
                title = item.title,
                subtitle = item.artist.ifBlank { item.subtitle }
            ) - (idx * 0.45) // Slight tie-breaker preserving original relevance order
            val dedupeKey = "${item.kind.name}:${com.nivak.player.domain.search.FuzzySearchEngine.normalize(item.title)}:${com.nivak.player.domain.search.FuzzySearchEngine.normalize(item.artist)}"
            val existing = deduped[dedupeKey]
            if (existing == null || score > existing.second) {
                deduped[dedupeKey] = item to score
            }
        }
        return deduped.values.sortedByDescending { it.second }.map { it.first }
    }

    private fun pickSmartTopResult(
        query: String,
        artists: List<YtMusicItem>,
        albums: List<YtMusicItem>,
        songs: List<YtMusicItem>,
        playlists: List<YtMusicItem>
    ): YtMusicItem? {
        val candidates = listOfNotNull(
            artists.firstOrNull(),
            albums.firstOrNull(),
            songs.firstOrNull(),
            playlists.firstOrNull()
        )
        return candidates.maxByOrNull { item ->
            val bonus = when (item.kind) {
                YtMusicItemKind.ARTIST -> 6.0
                YtMusicItemKind.ALBUM -> 4.0
                YtMusicItemKind.SONG -> 2.0
                YtMusicItemKind.PLAYLIST -> 0.0
            }
            com.nivak.player.domain.search.FuzzySearchEngine.scoreTextPair(
                rawQuery = query,
                title = item.title,
                subtitle = item.artist.ifBlank { item.subtitle }
            ) + bonus
        }
    }

    /** Convenience helper: resolve a track title+artist to its YouTube Music videoId for radio queue extraction. */
    suspend fun findVideoId(title: String, artist: String): String? = withContext(Dispatchers.IO) {
        val primaryArtist = artist.split(",", "&", "feat.", "ft.").firstOrNull()?.trim().orEmpty()
        val res = search("$title $primaryArtist".trim(), OnlineSearchFilter.SONGS)
        res.songs.firstOrNull()?.id
    }

    private fun postMusic(endpoint: String, body: JSONObject, requireAuth: Boolean): JSONObject? {
        return try {
            val session = authStore.session.value
            if (requireAuth && !session.isSignedIn) return null
            val ctx = JSONObject().put(
                "client",
                JSONObject()
                    .put("clientName", "WEB_REMIX")
                    .put("clientVersion", session.clientVersion.ifBlank { "1.20250101.01.00" })
                    .put("hl", "en")
                    .apply {
                        session.visitorData?.takeIf { it.isNotBlank() }?.let { put("visitorData", it) }
                    }
            )
            session.dataSyncId?.takeIf { it.isNotBlank() && session.isSignedIn }?.let {
                ctx.put("user", JSONObject().put("onBehalfOfUser", it))
            }
            val payload = JSONObject(body.toString()).put("context", ctx).toString()

            val req = Request.Builder()
                .url("$MUSIC_ORIGIN/youtubei/v1/$endpoint?prettyPrint=false")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .header("User-Agent", USER_AGENT)
                .header("X-YouTube-Client-Name", "67")
                .header("X-YouTube-Client-Version", session.clientVersion.ifBlank { "1.20250101.01.00" })
                .apply {
                    if (session.isSignedIn) {
                        authStore.authHeaders().forEach { (k, v) -> header(k, v) }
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
                        val title = extractRunsText(
                            carousel.optJSONObject("header")
                                ?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")
                                ?.optJSONObject("title")
                        ).trim()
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
                            shelves.add(YtMusicHomeShelf(title.ifBlank { "Picked for you" }, distinct, isSongList = isSongList))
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
            videoId.isNotBlank() -> YtMusicItemKind.SONG
            browseId.startsWith("UC") -> YtMusicItemKind.ARTIST
            browseId.startsWith("MPRE") -> YtMusicItemKind.ALBUM
            browseId.startsWith("VL") || browseId.startsWith("PL") || browseId.startsWith("RD") -> YtMusicItemKind.PLAYLIST
            else -> if (subtitle.contains("Artist", true)) YtMusicItemKind.ARTIST
            else if (subtitle.contains("Album", true) || subtitle.contains("Single", true) || subtitle.contains("EP", true)) YtMusicItemKind.ALBUM
            else YtMusicItemKind.PLAYLIST
        }
        val id = videoId.ifBlank { browseId }
        if (id.isBlank()) return null
        val artist = subtitle.split(" • ").firstOrNull {
            !it.equals("Song", true) && !it.equals("Album", true) && !it.equals("Single", true) && !it.equals("EP", true) && !it.equals("Playlist", true)
        }.orEmpty()
        return YtMusicItem(
            id = id,
            title = title,
            subtitle = subtitle,
            artist = if (kind == YtMusicItemKind.ARTIST) title else artist,
            artworkUrl = thumb,
            kind = kind,
            browseId = browseId.takeIf { it.isNotBlank() },
            playlistId = watch?.optString("playlistId")?.takeIf { it.isNotBlank() }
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
        val thumb = upgradeThumb(bestThumbUrl(r.optJSONObject("thumbnail")?.optJSONObject("musicThumbnailRenderer")?.optJSONObject("thumbnail")))

        val playEndpoint = r.optJSONObject("overlay")
            ?.optJSONObject("musicItemThumbnailOverlayRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("musicPlayButtonRenderer")
            ?.optJSONObject("playNavigationEndpoint")
        val watchId = playEndpoint?.optJSONObject("watchEndpoint")?.optString("videoId").orEmpty()
            .ifBlank { r.optJSONObject("playlistItemData")?.optString("videoId").orEmpty() }
        val browseId = r.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty()
            .ifBlank {
                // Also inspect embedded artist/album links if row-level browseId is empty
                ""
            }

        val parts = col1.split(" • ").map { it.trim() }.filter { it.isNotBlank() }
        val kind = when {
            watchId.isNotBlank() && !browseId.startsWith("MPRE") && !browseId.startsWith("VL") && !browseId.startsWith("UC") -> YtMusicItemKind.SONG
            browseId.startsWith("UC") -> YtMusicItemKind.ARTIST
            browseId.startsWith("MPRE") -> YtMusicItemKind.ALBUM
            browseId.startsWith("VL") || browseId.startsWith("PL") -> YtMusicItemKind.PLAYLIST
            watchId.isNotBlank() -> YtMusicItemKind.SONG
            else -> return null
        }

        val durSec = parts.lastOrNull()?.takeIf { it.contains(":") }?.let(::parseDurationSec) ?: 0
        val artist = parts.firstOrNull {
            !it.equals("Song", true) && !it.equals("Video", true) && !it.equals("Album", true) &&
                !it.equals("Single", true) && !it.equals("EP", true) && !it.equals("Artist", true) &&
                !it.equals("Playlist", true) && !it.contains(":")
        }.orEmpty()
        val album = parts.firstOrNull {
            it != artist && !it.contains(":") && !it.contains("views", true) && !it.contains("plays", true) &&
                !it.matches(Regex("""\d{4}""")) && !it.equals("Song", true) && !it.equals("Video", true)
        }.orEmpty()

        val id = if (kind == YtMusicItemKind.SONG) watchId else browseId.ifBlank { watchId }
        if (id.isBlank()) return null

        return YtMusicItem(
            id = id,
            title = col0,
            subtitle = col1,
            artist = if (kind == YtMusicItemKind.ARTIST) col0 else artist.ifBlank { "Unknown Artist" },
            album = if (kind == YtMusicItemKind.SONG) album else "",
            artworkUrl = thumb,
            durationSec = durSec,
            kind = kind,
            browseId = browseId.takeIf { it.isNotBlank() }
        )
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
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val MUSIC_ORIGIN = "https://music.youtube.com"
        private const val YOUTUBE_ORIGIN = "https://www.youtube.com"
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    }
}
