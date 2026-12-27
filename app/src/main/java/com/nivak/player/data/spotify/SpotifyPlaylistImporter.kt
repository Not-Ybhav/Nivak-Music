package com.nivak.player.data.spotify

import android.content.Context
import com.nivak.player.data.ytmusic.OnlineSearchFilter
import com.nivak.player.data.ytmusic.YtMusicClient
import com.nivak.player.data.ytmusic.YtMusicItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URI
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

enum class ImportLanguagePreference(val label: String, val queryHint: String?) {
    TAMIL("Tamil", "tamil"),
    TELUGU("Telugu", "telugu"),
    KANNADA("Kannada", "kannada"),
    MALAYALAM("Malayalam", "malayalam"),
    HINDI("Hindi", "hindi"),
    ENGLISH("English", "english"),
    MULTILINGUAL("Multilingual", null),
    NO_PREFERENCE("No Preference", null),
    MANUAL("Manual/Other", null)
}

enum class YtPlaylistPrivacy(val label: String, val apiValue: String) {
    PRIVATE("Private", "PRIVATE"),
    UNLISTED("Unlisted", "UNLISTED"),
    PUBLIC("Public", "PUBLIC")
}

data class SpotifyTrackItem(
    val title: String,
    val artists: List<String>,
    val album: String = "",
    val durationMs: Long = 0L,
    val coverUrl: String? = null,
    val isExplicit: Boolean = false
) {
    val primaryArtist: String get() = artists.firstOrNull().orEmpty()
    val artistSummary: String get() = artists.joinToString(", ").ifBlank { "Unknown Artist" }
}

data class SpotifyPlaylistData(
    val id: String,
    val title: String,
    val coverUrl: String? = null,
    val totalTracks: Int = 0,
    val tracks: List<SpotifyTrackItem> = emptyList()
)

sealed class SpotifyFetchException(message: String) : Exception(message) {
    class InvalidLink(message: String) : SpotifyFetchException(message)
    class PrivateOrUnavailable(message: String) : SpotifyFetchException(message)
    class NetworkError(message: String) : SpotifyFetchException(message)
}

/**
 * Clean-room public Spotify playlist importer modeled around BitChord's `SpotifyImporter`
 * technical flow:
 *  1. Extracts an anonymous Bearer token directly from Spotify's public embed page (`__NEXT_DATA__`),
 *     requiring zero Spotify login.
 *  2. Queries Spotify's Pathfinder `fetchPlaylist` GraphQL endpoint across ALL pages so playlists
 *     with 100+ tracks load completely in exact order (not just the embed preview).
 *  3. Matches each track against YouTube Music by normalized title, artist, duration, language
 *     preference, and strict cover/remix avoidance.
 */
@Singleton
class SpotifyPlaylistImporter @Inject constructor(
    private val ytMusicClient: YtMusicClient
) {
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    @Volatile
    private var cachedFetchPlaylistHash: String? = null

    suspend fun fetchPublicPlaylist(rawInput: String): SpotifyPlaylistData = withContext(Dispatchers.IO) {
        val resolvedInput = resolveShortLinkIfNeeded(rawInput.trim())
        val playlistId = parsePlaylistId(resolvedInput)
            ?: throw SpotifyFetchException.InvalidLink(
                "Please enter a valid Spotify playlist link (for example https://open.spotify.com/playlist/...)."
            )

        val embedUrl = "https://open.spotify.com/embed/playlist/$playlistId"
        val embedResp = executeGet(embedUrl)
        if (embedResp.code == 404 || embedResp.code == 403 || embedResp.code == 410) {
            throw SpotifyFetchException.PrivateOrUnavailable(
                "This Spotify playlist is private, deleted, or unavailable."
            )
        }
        if (embedResp.code !in 200..299 || embedResp.body.isBlank()) {
            throw SpotifyFetchException.NetworkError(
                "Could not load Spotify playlist (HTTP ${embedResp.code}). Check your internet connection."
            )
        }

        val nextDataJson = extractNextDataJson(embedResp.body)
            ?: throw SpotifyFetchException.PrivateOrUnavailable(
                "This Spotify playlist could not be read. Make sure it is a public playlist link."
            )
        val parsedEmbed = parseEmbedNextData(playlistId, nextDataJson)
        val anonToken = parsedEmbed.accessToken
        if (anonToken.isNullOrBlank()) {
            if (parsedEmbed.tracks.isNotEmpty() && parsedEmbed.totalTracks <= parsedEmbed.tracks.size) {
                return@withContext SpotifyPlaylistData(
                    id = playlistId,
                    title = parsedEmbed.title.ifBlank { "Imported Spotify Playlist" },
                    coverUrl = parsedEmbed.coverUrl,
                    totalTracks = parsedEmbed.tracks.size,
                    tracks = parsedEmbed.tracks
                )
            }
            throw SpotifyFetchException.PrivateOrUnavailable(
                "This Spotify playlist appears private or restricted."
            )
        }

        val clientToken = parsedEmbed.clientId?.takeIf { it.isNotBlank() }?.let { fetchClientToken(it) }
        val discoveredHash = cachedFetchPlaylistHash
            ?: discoverFetchPlaylistHash(embedResp.body)?.also { cachedFetchPlaylistHash = it }

        val candidateHashes = buildList {
            add(BITCHORD_FETCH_PLAYLIST_HASH)
            if (!discoveredHash.isNullOrBlank()) add(discoveredHash)
            addAll(KNOWN_FETCH_PLAYLIST_HASHES)
        }.distinct()

        // Follow BitChord's reliable embed + Pathfinder v1 flow:
        // Embed gives immediate tracks up to 100; Pathfinder v1 GET enriches full album/explicit metadata
        // and paginates beyond 100. If Pathfinder refuses for any reason, parsed embed tracks still succeed!
        val pagedResult = runCatching {
            fetchAllPathfinderPages(
                playlistId = playlistId,
                accessToken = anonToken,
                clientToken = clientToken,
                candidateHashes = candidateHashes,
                embedHtml = embedResp.body
            )
        }.getOrNull()

        if (pagedResult != null && pagedResult.tracks.isNotEmpty()) {
            val finalTracks = if (pagedResult.tracks.size < parsedEmbed.tracks.size) {
                parsedEmbed.tracks
            } else {
                pagedResult.tracks
            }
            return@withContext pagedResult.copy(
                title = pagedResult.title.ifBlank { parsedEmbed.title.ifBlank { "Imported Spotify Playlist" } },
                coverUrl = pagedResult.coverUrl ?: parsedEmbed.coverUrl,
                totalTracks = maxOf(pagedResult.totalTracks, finalTracks.size),
                tracks = finalTracks
            )
        }

        if (parsedEmbed.tracks.isNotEmpty()) {
            return@withContext SpotifyPlaylistData(
                id = playlistId,
                title = parsedEmbed.title.ifBlank { "Imported Spotify Playlist" },
                coverUrl = parsedEmbed.coverUrl,
                totalTracks = parsedEmbed.tracks.size,
                tracks = parsedEmbed.tracks
            )
        }

        throw SpotifyFetchException.PrivateOrUnavailable(
            "Unable to load tracks from this Spotify playlist. Make sure the playlist is Public."
        )
    }

    data class SpotifyMatchOutcome(
        val matched: YtMusicItem? = null,
        val candidates: List<YtMusicItem> = emptyList(),
        val bestScore: Double = 0.0
    )

    suspend fun matchTrackOnYtMusic(
        track: SpotifyTrackItem,
        languagePref: ImportLanguagePreference,
        manualLanguage: String,
        allowVideos: Boolean = false
    ): YtMusicItem? = matchTrackWithCandidates(track, languagePref, manualLanguage, allowVideos).matched

    suspend fun matchTrackWithCandidates(
        track: SpotifyTrackItem,
        languagePref: ImportLanguagePreference,
        manualLanguage: String,
        allowVideos: Boolean = false
    ): SpotifyMatchOutcome {
        val rawLang = when (languagePref) {
            ImportLanguagePreference.MANUAL -> manualLanguage.trim()
            else -> languagePref.queryHint.orEmpty()
        }
        val cleanLang = rawLang.takeIf {
            it.isNotBlank() &&
                !it.equals("No Preference", ignoreCase = true) &&
                !it.equals("Multilingual", ignoreCase = true)
        }

        val target = BitChordTrackMatcher.Target(
            title = track.title,
            artist = track.artistSummary,
            durationSec = track.durationMs.takeIf { it > 0L }?.div(1000L)?.toInt(),
            album = track.album.takeIf { it.isNotBlank() },
            isExplicit = track.isExplicit
        )

        val rawFullQuery = listOf(track.title, track.artistSummary).filter { it.isNotBlank() }.joinToString(" ").trim()
        val matcherQueries = BitChordTrackMatcher.queries(target)
        val songQueries = linkedSetOf<String>()
        if (cleanLang != null) {
            val langBase = listOf(track.title, track.primaryArtist, cleanLang).filter { it.isNotBlank() }.joinToString(" ").trim()
            if (langBase.isNotBlank()) songQueries.add(langBase)
        }
        if (rawFullQuery.isNotBlank()) songQueries.add(rawFullQuery)
        songQueries.addAll(matcherQueries)
        if (songQueries.isEmpty()) return SpotifyMatchOutcome()

        val collected = linkedMapOf<String, YtMusicItem>()
        for (q in songQueries) {
            val songs = runCatching {
                ytMusicClient.search(
                    query = q,
                    filter = OnlineSearchFilter.SONGS,
                    hideVideoSongs = !allowVideos
                ).songs.take(12)
            }.getOrDefault(emptyList())
            songs.forEach { s -> if (s.id.isNotBlank()) collected.putIfAbsent(s.id, s) }
            val immediateOutcome = scoreAndRankYtMatches(
                track = track,
                candidates = collected.values.toList(),
                langHint = cleanLang,
                queriedWithLang = cleanLang != null,
                allowFirstHitFallback = false
            )
            if (immediateOutcome.matched != null) return immediateOutcome
        }

        if (collected.isEmpty() && allowVideos) {
            val fallbackQuery = songQueries.firstOrNull().orEmpty()
            if (fallbackQuery.isNotBlank()) {
                val allSongs = runCatching {
                    ytMusicClient.search(fallbackQuery, OnlineSearchFilter.ALL, hideVideoSongs = false).songs.take(12)
                }.getOrDefault(emptyList())
                allSongs.forEach { item ->
                    if (item.id.isNotBlank()) collected.putIfAbsent(item.id, item)
                }
            }
        }

        // BitChord SpotifyImporter rule: if TrackMatcher didn't find a strict hit, fall back to
        // non-conflicting search's first hit so valid songs aren't lost to metadata differences.
        return scoreAndRankYtMatches(
            track = track,
            candidates = collected.values.toList(),
            langHint = cleanLang,
            queriedWithLang = cleanLang != null,
            allowFirstHitFallback = true
        )
    }

    private fun resolveShortLinkIfNeeded(input: String): String {
        if (!isShortSpotifyLink(input)) return input
        val url = if (input.startsWith("http://", true) || input.startsWith("https://", true)) {
            input
        } else {
            "https://$input"
        }
        val host = runCatching { URI(url).host?.lowercase(Locale.US).orEmpty() }.getOrDefault("")
        if (host != "spotify.link" && host != "spoti.fi") return input
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", WEB_USER_AGENT)
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                resp.request.url.toString()
            }
        }.getOrDefault(input)
    }

    private fun fetchClientToken(clientId: String): String? {
        val payload = """{"client_data":{"client_version":"1.2.52.442","client_id":"$clientId","js_sdk_data":{"device_brand":"unknown","device_model":"unknown","os":"windows","os_version":"NT 10.0","device_id":"$clientId","device_type":"computer"}}}"""
        return runCatching {
            val req = Request.Builder()
                .url("https://clienttoken.spotify.com/v1/clienttoken")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .header("Accept", "application/json")
                .header("User-Agent", WEB_USER_AGENT)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val map = parseJsonObject(resp.body?.string().orEmpty()) ?: return@use null
                val granted = map["granted_token"] as? Map<*, *>
                granted?.get("token") as? String
            }
        }.getOrNull()
    }

    private fun discoverFetchPlaylistHash(embedHtml: String): String? {
        val scriptMatches = SCRIPT_SRC_REGEX.findAll(embedHtml)
            .map { it.groupValues[1] }
            .filter { it.contains("open.spotifycdn.com", true) || it.contains("scdn.co", true) }
            .take(5)
            .toList()
        for (src in scriptMatches) {
            val resolvedSrc = if (src.startsWith("//")) "https:$src" else src
            val js = executeGet(resolvedSrc).body
            if (js.isBlank()) continue
            val m = HASH_NEAR_FETCH_PLAYLIST_REGEX.find(js)
                ?: HASH_AFTER_FETCH_PLAYLIST_REGEX.find(js)
            if (m != null) {
                val hash = m.groupValues.drop(1).firstOrNull { it.length == 64 }
                if (!hash.isNullOrBlank()) return hash
            }
        }
        return null
    }

    private fun fetchAllPathfinderPages(
        playlistId: String,
        accessToken: String,
        clientToken: String?,
        candidateHashes: List<String>,
        embedHtml: String
    ): SpotifyPlaylistData? {
        var activeHash = candidateHashes.firstOrNull() ?: return null
        var triedHashIdx = 0
        var offset = 0
        val limit = 100
        var title = ""
        var coverUrl: String? = null
        var totalTracks = 0
        val collected = mutableListOf<SpotifyTrackItem>()

        while (true) {
            val res = queryPathfinderPlaylistPage(
                playlistId = playlistId,
                offset = offset,
                limit = limit,
                sha256Hash = activeHash,
                accessToken = accessToken,
                clientToken = clientToken
            )
            if (res.isPersistedQueryNotFound) {
                triedHashIdx++
                if (triedHashIdx < candidateHashes.size) {
                    activeHash = candidateHashes[triedHashIdx]
                    continue
                }
                val liveHash = discoverFetchPlaylistHash(embedHtml)
                if (!liveHash.isNullOrBlank() && liveHash != activeHash) {
                    cachedFetchPlaylistHash = liveHash
                    activeHash = liveHash
                    continue
                }
                return null
            }
            if (res.isNotFoundOrPrivate) {
                throw SpotifyFetchException.PrivateOrUnavailable(
                    "This Spotify playlist is private, deleted, or unavailable."
                )
            }
            val page = res.data ?: return if (collected.isNotEmpty()) {
                SpotifyPlaylistData(playlistId, title, coverUrl, maxOf(totalTracks, collected.size), collected)
            } else null

            if (title.isBlank()) title = page.title
            if (coverUrl == null) coverUrl = page.coverUrl
            if (page.totalTracks > totalTracks) totalTracks = page.totalTracks
            cachedFetchPlaylistHash = activeHash

            if (page.tracks.isEmpty()) break
            collected.addAll(page.tracks)
            offset += page.tracks.size
            if (totalTracks > 0 && collected.size >= totalTracks) break
            if (page.tracks.size < limit) break
        }

        return SpotifyPlaylistData(
            id = playlistId,
            title = title,
            coverUrl = coverUrl,
            totalTracks = maxOf(totalTracks, collected.size),
            tracks = collected
        )
    }

    private data class HttpTextResponse(val code: Int, val body: String)

    private fun executeGet(url: String): HttpTextResponse = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", WEB_USER_AGENT)
            .header("Accept-Language", "en-US,en;q=0.9")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            HttpTextResponse(resp.code, resp.body?.string().orEmpty())
        }
    }.getOrDefault(HttpTextResponse(-1, ""))

    internal data class PathfinderPageOutcome(
        val data: SpotifyPlaylistData? = null,
        val isPersistedQueryNotFound: Boolean = false,
        val isNotFoundOrPrivate: Boolean = false
    )

    internal data class ParsedEmbedData(
        val title: String = "",
        val coverUrl: String? = null,
        val accessToken: String? = null,
        val clientId: String? = null,
        val totalTracks: Int = 0,
        val tracks: List<SpotifyTrackItem> = emptyList()
    )

    private fun queryPathfinderPlaylistPage(
        playlistId: String,
        offset: Int,
        limit: Int,
        sha256Hash: String,
        accessToken: String,
        clientToken: String?
    ): PathfinderPageOutcome {
        // Primary: BitChord's working Pathfinder v1 GET request
        val variables = """{"uri":"spotify:playlist:$playlistId","offset":$offset,"limit":$limit,"enableWatchFeedEntrypoint":false}"""
        val extensions = """{"persistedQuery":{"version":1,"sha256Hash":"$sha256Hash"}}"""
        val getUrl = "https://api-partner.spotify.com/pathfinder/v1/query".toHttpUrl()
            .newBuilder()
            .addQueryParameter("operationName", "fetchPlaylist")
            .addQueryParameter("variables", variables)
            .addQueryParameter("extensions", extensions)
            .build()
        val getReq = Request.Builder()
            .url(getUrl)
            .get()
            .header("Authorization", "Bearer $accessToken")
            .header("App-platform", "WebPlayer")
            .header("Accept", "application/json")
            .header("User-Agent", WEB_USER_AGENT)
            .apply {
                if (!clientToken.isNullOrBlank()) header("Client-Token", clientToken)
            }
            .build()
        val getOutcome = runCatching {
            httpClient.newCall(getReq).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (resp.code == 404) return@use PathfinderPageOutcome(isNotFoundOrPrivate = true)
                if (!resp.isSuccessful || text.isBlank()) {
                    if (text.contains("PersistedQueryNotFound", ignoreCase = true)) {
                        return@use PathfinderPageOutcome(isPersistedQueryNotFound = true)
                    }
                    return@use PathfinderPageOutcome()
                }
                parsePathfinderPlaylistResponse(playlistId, text)
            }
        }.getOrDefault(PathfinderPageOutcome())
        if (getOutcome.data != null || getOutcome.isNotFoundOrPrivate) return getOutcome

        // Fallback: v1 POST if GET was declined with PersistedQueryNotFound or non-200
        val body = """{"variables":$variables,"operationName":"fetchPlaylist","extensions":$extensions}"""
        val postReq = Request.Builder()
            .url("https://api-partner.spotify.com/pathfinder/v1/query")
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
            .header("Authorization", "Bearer $accessToken")
            .header("Origin", "https://open.spotify.com")
            .header("Referer", "https://open.spotify.com/playlist/$playlistId")
            .header("Accept", "application/json")
            .header("App-platform", "WebPlayer")
            .header("User-Agent", WEB_USER_AGENT)
            .apply {
                if (!clientToken.isNullOrBlank()) header("Client-Token", clientToken)
            }
            .build()
        return runCatching {
            httpClient.newCall(postReq).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (resp.code == 404) return@use PathfinderPageOutcome(isNotFoundOrPrivate = true)
                if (!resp.isSuccessful || text.isBlank()) {
                    if (text.contains("PersistedQueryNotFound", ignoreCase = true)) {
                        return@use PathfinderPageOutcome(isPersistedQueryNotFound = true)
                    }
                    return@use PathfinderPageOutcome()
                }
                parsePathfinderPlaylistResponse(playlistId, text)
            }
        }.getOrDefault(getOutcome)
    }

    private data class UnusedPlaceholderRemoved(val ok: Boolean = true)

    companion object {
        private const val WEB_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val BITCHORD_FETCH_PLAYLIST_HASH =
            "19ff1327c29e99c208c86d7a9d8f1929cfdf3d3202a0ff4253c821f1901aa94d"

        private val PLAYLIST_URL_REGEX = Regex(
            """(?:https?://)?(?:open\.)?spotify\.com/(?:embed/|intl-[a-z]{2}(?:-[a-z]{2})?/)?playlist/([A-Za-z0-9]{10,})""",
            RegexOption.IGNORE_CASE
        )
        private val PLAYLIST_URI_REGEX = Regex(
            """^spotify:playlist:([A-Za-z0-9]{10,})$""",
            RegexOption.IGNORE_CASE
        )
        private val SHORT_LINK_REGEX = Regex(
            """^(?:https?://)?(?:spotify\.link|spoti\.fi)/[A-Za-z0-9_-]+(?:\?.*)?$""",
            RegexOption.IGNORE_CASE
        )
        private val NEXT_DATA_REGEX = Regex(
            """<script\s+id=["']__NEXT_DATA__["'][^>]*>(.*?)</script>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        private val SCRIPT_SRC_REGEX = Regex(
            """<script[^>]+src=["']([^"']+\.js[^"']*)["']""",
            RegexOption.IGNORE_CASE
        )
        private val HASH_NEAR_FETCH_PLAYLIST_REGEX = Regex(
            """["']([0-9a-f]{64})["'][^}]{0,220}fetchPlaylist|fetchPlaylist[^}]{0,220}["']([0-9a-f]{64})["']"""
        )
        private val HASH_AFTER_FETCH_PLAYLIST_REGEX = Regex(
            """fetchPlaylist.*?sha256Hash["']?\s*[:=]\s*["']([0-9a-f]{64})["']"""
        )
        private val KNOWN_FETCH_PLAYLIST_HASHES = listOf(
            "7982b11e21535cd2594badc40030b745671b61a1fa66766e569d45e6364f3422",
            "837211ef46f604a734f9220e090a27a875d0c954c4692c8011573f8f18c7f7d3",
            "b39f62e9b566aa849b174092b0025f7a25e5208e07366f3a0206041c24b85f79"
        )

        private const val SPOTIFY_PREFS = "nivak_spotify_prefs"
        private const val KEY_MATCHER_VERSION = "matcher_version"
        private const val CURRENT_MATCHER_VERSION = 7

        private val KNOWN_IMPORT_LANGUAGES = listOf(
            "Tamil", "Telugu", "Kannada", "Malayalam", "Hindi",
            "English", "Punjabi", "Marathi", "Bengali", "Bhojpuri", "Gujarati"
        )

        /** Clears any pre-existing cached Spotify matches so re-imports run the clean-room BitChord matcher. */
        fun clearStaleMatchCacheIfNeeded(context: Context) {
            val prefs = context.getSharedPreferences(SPOTIFY_PREFS, Context.MODE_PRIVATE)
            if (prefs.getInt(KEY_MATCHER_VERSION, 0) < CURRENT_MATCHER_VERSION) {
                prefs.edit().clear().putInt(KEY_MATCHER_VERSION, CURRENT_MATCHER_VERSION).apply()
            }
        }

        fun parsePlaylistId(rawInput: String): String? {
            val trimmed = rawInput.trim()
            if (trimmed.isEmpty()) return null
            PLAYLIST_URI_REGEX.matchEntire(trimmed)?.let { return it.groupValues[1] }
            PLAYLIST_URL_REGEX.find(trimmed)?.let { return it.groupValues[1] }
            return null
        }

        fun isShortSpotifyLink(rawInput: String): Boolean =
            SHORT_LINK_REGEX.matches(rawInput.trim())

        fun isValidPlaylistInput(rawInput: String): Boolean =
            parsePlaylistId(rawInput) != null || isShortSpotifyLink(rawInput)

        internal fun pickBestYtMatch(
            track: SpotifyTrackItem,
            candidates: List<YtMusicItem>,
            langHint: String?,
            queriedWithLang: Boolean
        ): YtMusicItem? = scoreAndRankYtMatches(track, candidates, langHint, queriedWithLang, allowFirstHitFallback = false).matched

        /**
         * Resolves YouTube Music candidates using BitChord's `TrackMatcher` + `SpotifyImporter` language logic:
         * filters conflicting-language tracks when a language preference is chosen, selects the highest-scoring
         * candidate from [BitChordTrackMatcher], and falls back to the search's first valid song when
         * [allowFirstHitFallback] is true.
         */
        internal fun scoreAndRankYtMatches(
            track: SpotifyTrackItem,
            candidates: List<YtMusicItem>,
            langHint: String?,
            queriedWithLang: Boolean,
            allowFirstHitFallback: Boolean = false
        ): SpotifyMatchOutcome {
            val validCandidates = candidates.filter { it.id.isNotBlank() }
            if (validCandidates.isEmpty()) return SpotifyMatchOutcome()

            val target = BitChordTrackMatcher.Target(
                title = track.title,
                artist = track.artistSummary,
                durationSec = track.durationMs.takeIf { it > 0L }?.div(1000L)?.toInt(),
                album = track.album.takeIf { it.isNotBlank() },
                isExplicit = track.isExplicit
            )

            val cleanLang = langHint?.trim()?.takeIf {
                it.isNotBlank() &&
                    !it.equals("No Preference", ignoreCase = true) &&
                    !it.equals("Multilingual", ignoreCase = true)
            }

            val rankedAll = BitChordTrackMatcher.ranked(validCandidates, target)
            val nonConflicting = if (cleanLang != null) {
                val conflicting = KNOWN_IMPORT_LANGUAGES.filter { !it.equals(cleanLang, ignoreCase = true) }
                validCandidates.filter { cand ->
                    val meta = "${cand.title} ${cand.artist} ${cand.album} ${cand.subtitle}".lowercase(Locale.ROOT)
                    conflicting.none { other ->
                        val l = other.lowercase(Locale.ROOT)
                        meta.contains("($l)") || meta.contains("$l version") || meta.contains("$l song")
                    }
                }.ifEmpty { validCandidates }
            } else {
                validCandidates
            }

            val rankedPreferred = BitChordTrackMatcher.ranked(nonConflicting, target)
            val matchedStrict = rankedPreferred.firstOrNull() ?: rankedAll.firstOrNull()
            val matched = matchedStrict ?: if (allowFirstHitFallback) {
                nonConflicting.firstOrNull() ?: validCandidates.firstOrNull()
            } else {
                null
            }

            val top3Candidates = (rankedPreferred + rankedAll + nonConflicting + validCandidates)
                .distinctBy { it.id }
                .take(3)
            val topScore = matchedStrict?.let { BitChordTrackMatcher.score(it, target)?.toDouble() } ?: 0.0

            return SpotifyMatchOutcome(
                matched = matched,
                candidates = top3Candidates,
                bestScore = topScore
            )
        }

        internal fun parsePathfinderPlaylistResponse(playlistId: String, jsonText: String): PathfinderPageOutcome {
            val root = parseJsonObject(jsonText) ?: return PathfinderPageOutcome()
            val errors = root["errors"] as? List<*>
            if (!errors.isNullOrEmpty()) {
                val joined = errors.joinToString(" ") { it.toString() }
                if (joined.contains("PersistedQueryNotFound", ignoreCase = true)) {
                    return PathfinderPageOutcome(isPersistedQueryNotFound = true)
                }
            }
            val data = root["data"] as? Map<*, *> ?: return PathfinderPageOutcome()
            val playlistV2 = data["playlistV2"] as? Map<*, *> ?: return PathfinderPageOutcome(isNotFoundOrPrivate = true)
            val typename = playlistV2["__typename"] as? String
            if (typename == "NotFound" || typename == "GenericError") {
                return PathfinderPageOutcome(isNotFoundOrPrivate = true)
            }

            val name = (playlistV2["name"] as? String).orEmpty().trim()
            val coverUrl = extractPathfinderCover(playlistV2["images"] as? Map<*, *>)
            val content = playlistV2["content"] as? Map<*, *> ?: return PathfinderPageOutcome()
            val totalCount = (content["totalCount"] as? Number)?.toInt() ?: 0
            val items = content["items"] as? List<*> ?: emptyList<Any?>()
            val tracks = mutableListOf<SpotifyTrackItem>()

            for (rawItem in items) {
                val itemObj = rawItem as? Map<*, *> ?: continue
                val itemV2 = itemObj["itemV2"] as? Map<*, *> ?: continue
                val trackObj = itemV2["data"] as? Map<*, *> ?: continue
                val trackType = trackObj["__typename"] as? String
                if (trackType != null && trackType != "Track" && !trackObj.containsKey("name")) continue
                val trackTitle = (trackObj["name"] as? String).orEmpty().trim()
                if (trackTitle.isBlank()) continue

                val artists = extractArtistsFromPathfinder(trackObj["artists"] as? Map<*, *>)
                val albumObj = trackObj["albumOfTrack"] as? Map<*, *>
                val albumName = (albumObj?.get("name") as? String).orEmpty().trim()
                val albumCover = extractSourcesBestUrl((albumObj?.get("coverArt") as? Map<*, *>)?.get("sources") as? List<*>)
                val durMs = ((trackObj["duration"] as? Map<*, *>)?.get("totalMilliseconds") as? Number)?.toLong()
                    ?: ((trackObj["trackDuration"] as? Map<*, *>)?.get("totalMilliseconds") as? Number)?.toLong()
                    ?: 0L
                val isExplicit = ((trackObj["contentRating"] as? Map<*, *>)?.get("label") as? String)
                    ?.equals("EXPLICIT", ignoreCase = true) == true ||
                    (trackObj["explicit"] as? Boolean) == true

                tracks.add(
                    SpotifyTrackItem(
                        title = trackTitle,
                        artists = artists,
                        album = albumName,
                        durationMs = durMs,
                        coverUrl = albumCover,
                        isExplicit = isExplicit
                    )
                )
            }

            return PathfinderPageOutcome(
                data = SpotifyPlaylistData(
                    id = playlistId,
                    title = name,
                    coverUrl = coverUrl,
                    totalTracks = totalCount,
                    tracks = tracks
                )
            )
        }

        internal fun extractNextDataJson(html: String): String? {
            val m = NEXT_DATA_REGEX.find(html) ?: return null
            return m.groupValues[1].trim().takeIf { it.startsWith("{") }
        }

        internal fun parseEmbedNextData(playlistId: String, nextDataJson: String): ParsedEmbedData {
            val root = parseJsonObject(nextDataJson) ?: return ParsedEmbedData()
            val props = root["props"] as? Map<*, *>
            val pageProps = props?.get("pageProps") as? Map<*, *>
            val state = pageProps?.get("state") as? Map<*, *>
            val settings = state?.get("settings") as? Map<*, *>
            val session = settings?.get("session") as? Map<*, *>

            val accessToken = (session?.get("accessToken") as? String)
                ?: findStringDeep(root, "accessToken")
            val clientId = (session?.get("clientId") as? String)
                ?: findStringDeep(root, "clientId")

            val dataObj = state?.get("data") as? Map<*, *>
            val entity = dataObj?.get("entity") as? Map<*, *> ?: return ParsedEmbedData(
                accessToken = accessToken,
                clientId = clientId
            )

            val title = ((entity["name"] as? String) ?: (entity["title"] as? String)).orEmpty().trim()
            val visualIdentity = entity["visualIdentity"] as? Map<*, *>
            val coverUrl = extractSourcesBestUrl((entity["coverArt"] as? Map<*, *>)?.get("sources") as? List<*>)
                ?: extractSourcesBestUrl(visualIdentity?.get("image") as? List<*>)

            val rawTracks = entity["trackList"] as? List<*> ?: emptyList<Any?>()
            val tracks = rawTracks.mapNotNull { entry ->
                val obj = entry as? Map<*, *> ?: return@mapNotNull null
                val tTitle = (obj["title"] as? String).orEmpty().trim()
                if (tTitle.isBlank()) return@mapNotNull null
                val subtitle = (obj["subtitle"] as? String).orEmpty().trim()
                val artists = subtitle.split(",").map { it.trim() }.filter { it.isNotBlank() }
                val durMs = (obj["duration"] as? Number)?.toLong() ?: 0L
                val isExplicit = (obj["isExplicit"] as? Boolean) == true || (obj["explicit"] as? Boolean) == true
                SpotifyTrackItem(
                    title = tTitle,
                    artists = artists,
                    durationMs = durMs,
                    isExplicit = isExplicit
                )
            }
            val total = (entity["total"] as? Number)?.toInt() ?: tracks.size

            return ParsedEmbedData(
                title = title,
                coverUrl = coverUrl,
                accessToken = accessToken,
                clientId = clientId,
                totalTracks = total,
                tracks = tracks
            )
        }

        private fun extractPathfinderCover(imagesObj: Map<*, *>?): String? {
            val items = imagesObj?.get("items") as? List<*> ?: return null
            val first = items.firstOrNull() as? Map<*, *> ?: return null
            return extractSourcesBestUrl(first["sources"] as? List<*>)
        }

        private fun extractSourcesBestUrl(sources: List<*>?): String? {
            if (sources.isNullOrEmpty()) return null
            var bestUrl: String? = null
            var bestWidth = -1
            for (item in sources) {
                val map = item as? Map<*, *> ?: continue
                val url = (map["url"] as? String)?.trim().orEmpty()
                val width = (map["width"] as? Number)?.toInt() ?: (map["maxWidth"] as? Number)?.toInt() ?: 0
                if (url.startsWith("http") && width >= bestWidth) {
                    bestWidth = width
                    bestUrl = url
                }
            }
            return bestUrl
        }

        private fun extractArtistsFromPathfinder(artistsObj: Map<*, *>?): List<String> {
            val items = artistsObj?.get("items") as? List<*> ?: return emptyList()
            return items.mapNotNull { entry ->
                val obj = entry as? Map<*, *> ?: return@mapNotNull null
                val profile = obj["profile"] as? Map<*, *>
                ((profile?.get("name") as? String) ?: (obj["name"] as? String))?.trim()?.takeIf { it.isNotBlank() }
            }
        }

        private fun findStringDeep(node: Any?, key: String): String? {
            when (node) {
                is Map<*, *> -> {
                    (node[key] as? String)?.takeIf { it.isNotBlank() }?.let { return it }
                    for (v in node.values) {
                        findStringDeep(v, key)?.let { return it }
                    }
                }
                is List<*> -> {
                    for (v in node) {
                        findStringDeep(v, key)?.let { return it }
                    }
                }
            }
            return null
        }

        @Suppress("UNCHECKED_CAST")
        internal fun parseJsonObject(json: String): Map<String, Any?>? {
            return runCatching {
                MiniJsonReader(json).readObject()
            }.getOrNull()
        }
    }
}

/** Lightweight zero-dependency recursive JSON parser working identically on Android and JVM tests. */
internal class MiniJsonReader(private val s: String) {
    private var pos = 0

    fun readObject(): Map<String, Any?> {
        skipWs()
        require(pos < s.length && s[pos] == '{')
        pos++
        val map = LinkedHashMap<String, Any?>()
        skipWs()
        if (pos < s.length && s[pos] == '}') {
            pos++
            return map
        }
        while (pos < s.length) {
            skipWs()
            val key = readString()
            skipWs()
            require(pos < s.length && s[pos] == ':')
            pos++
            val value = readValue()
            map[key] = value
            skipWs()
            if (pos < s.length && s[pos] == ',') {
                pos++
            } else if (pos < s.length && s[pos] == '}') {
                pos++
                break
            } else {
                break
            }
        }
        return map
    }

    private fun readValue(): Any? {
        skipWs()
        if (pos >= s.length) return null
        return when (val c = s[pos]) {
            '{' -> readObject()
            '[' -> readArray()
            '"' -> readString()
            't' -> { expect("true"); true }
            'f' -> { expect("false"); false }
            'n' -> { expect("null"); null }
            '-', in '0'..'9' -> readNumber()
            else -> throw IllegalArgumentException("Unexpected char $c at $pos")
        }
    }

    fun readArray(): List<Any?> {
        skipWs()
        require(pos < s.length && s[pos] == '[')
        pos++
        val list = ArrayList<Any?>()
        skipWs()
        if (pos < s.length && s[pos] == ']') {
            pos++
            return list
        }
        while (pos < s.length) {
            list.add(readValue())
            skipWs()
            if (pos < s.length && s[pos] == ',') {
                pos++
            } else if (pos < s.length && s[pos] == ']') {
                pos++
                break
            } else {
                break
            }
        }
        return list
    }

    private fun readString(): String {
        require(pos < s.length && s[pos] == '"')
        pos++
        val sb = StringBuilder()
        while (pos < s.length) {
            val ch = s[pos++]
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> if (pos < s.length) {
                    when (val esc = s[pos++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> if (pos + 4 <= s.length) {
                            sb.append(s.substring(pos, pos + 4).toInt(16).toChar())
                            pos += 4
                        }
                        else -> sb.append(esc)
                    }
                }
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun readNumber(): Number {
        val start = pos
        while (pos < s.length && (s[pos] in '0'..'9' || s[pos] in "-+.eE")) {
            pos++
        }
        val numStr = s.substring(start, pos)
        return if (numStr.contains('.') || numStr.contains('e', true)) {
            numStr.toDouble()
        } else {
            numStr.toLong()
        }
    }

    private fun expect(lit: String) {
        require(s.regionMatches(pos, lit, 0, lit.length))
        pos += lit.length
    }

    private fun skipWs() {
        while (pos < s.length && s[pos].isWhitespace()) pos++
    }
}
