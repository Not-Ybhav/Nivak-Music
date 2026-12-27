package com.nivak.player.data.canvas

import com.nivak.player.ui.components.AnimatedArtworkRepository
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URI
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs

class SpotifyLoginExpiredException(message: String = "Login expired") : Exception(message)

internal data class SpotifyWebSession(
    val accessToken: String,
    val clientId: String,
    val expiresAtMs: Long
)

internal data class SpotifyTrackCandidate(
    val trackId: String,
    val title: String,
    val artists: List<String>,
    val albumName: String,
    val durationMs: Long
) {
    val trackUri: String get() = "spotify:track:$trackId"
}

internal data class SpotifyLikedTrackSummary(
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val artworkUrl: String?
)

internal data class SpotifyUserPlaylistSummary(
    val id: String,
    val name: String,
    val ownerName: String,
    val trackCount: Int,
    val artworkUrl: String?
)

internal enum class SpotifyCanvasLookupStatus {
    FOUND,
    NOT_FOUND,
    EXPIRED,
    ERROR
}

internal data class SpotifyCanvasLookupResult(
    val status: SpotifyCanvasLookupStatus,
    val canvasUrl: String? = null,
    val trackUri: String? = null
)

/**
 * Clean-room Spotify Canvas client referencing Spotify's web-player token flow,
 * track catalog matching, and Pathfinder `canvas` GraphQL query (`data.trackUnion.canvas.url`).
 *
 * Security invariants:
 * - Never logs `sp_dc` or Bearer/Client tokens.
 * - Redirects are disabled and every request host is verified against official Spotify domains.
 */
class SpotifyCanvasClient(
    private val baseUrls: SpotifyBaseUrls = SpotifyBaseUrls(),
    private val okHttp: OkHttpClient = defaultSafeClient()
) {
    data class SpotifyBaseUrls(
        val openSpotify: String = "https://open.spotify.com",
        val apiSpotify: String = "https://api.spotify.com",
        val partnerSpotify: String = "https://api-partner.spotify.com",
        val clientTokenSpotify: String = "https://clienttoken.spotify.com"
    )

    private val sessionLock = Any()
    @Volatile
    private var cachedSession: SpotifyWebSession? = null
    @Volatile
    private var cachedClientToken: Pair<String, Long>? = null
    @Volatile
    private var dynamicTotpSpec: TotpSecretSpec? = null

    fun invalidateSession() {
        synchronized(sessionLock) {
            cachedSession = null
            cachedClientToken = null
        }
    }

    internal fun resolveCanvasForSong(
        spDcCookie: String,
        title: String,
        artist: String,
        album: String?,
        durationMs: Long
    ): SpotifyCanvasLookupResult {
        val cleanCookie = SpotifyCredentialStore.normalizeSpDcInput(spDcCookie)
        if (cleanCookie.isEmpty()) return SpotifyCanvasLookupResult(SpotifyCanvasLookupStatus.EXPIRED)

        return try {
            val session = getOrRefreshWebSession(cleanCookie, forceRefresh = false)
            val trackUri = findMatchingTrackUri(
                spDcCookie = cleanCookie,
                initialSession = session,
                title = title,
                artist = artist,
                album = album,
                durationMs = durationMs
            ) ?: return SpotifyCanvasLookupResult(SpotifyCanvasLookupStatus.NOT_FOUND)

            val canvasUrl = queryPathfinderCanvasUrl(cleanCookie, trackUri)
            if (!canvasUrl.isNullOrBlank()) {
                SpotifyCanvasLookupResult(
                    status = SpotifyCanvasLookupStatus.FOUND,
                    canvasUrl = canvasUrl,
                    trackUri = trackUri
                )
            } else {
                SpotifyCanvasLookupResult(SpotifyCanvasLookupStatus.NOT_FOUND, trackUri = trackUri)
            }
        } catch (_: SpotifyLoginExpiredException) {
            invalidateSession()
            SpotifyCanvasLookupResult(SpotifyCanvasLookupStatus.EXPIRED)
        } catch (_: Throwable) {
            SpotifyCanvasLookupResult(SpotifyCanvasLookupStatus.ERROR)
        }
    }

    internal fun fetchUserLibrary(
        spDcCookie: String
    ): Pair<List<SpotifyLikedTrackSummary>, List<SpotifyUserPlaylistSummary>> {
        val cleanCookie = SpotifyCredentialStore.normalizeSpDcInput(spDcCookie)
        if (cleanCookie.isEmpty()) return emptyList<SpotifyLikedTrackSummary>() to emptyList()
        var session = getOrRefreshWebSession(cleanCookie, forceRefresh = false)
        val clientToken = getOrFetchClientToken(session.clientId)

        fun authedGet(url: String): String? {
            if (!isAllowedHost(url)) return null
            var retried = false
            while (true) {
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer ${session.accessToken}")
                    .header("Accept", "application/json")
                    .header("User-Agent", WEB_USER_AGENT)
                    .apply { if (!clientToken.isNullOrBlank()) header("client-token", clientToken) }
                    .get()
                    .build()
                val body = okHttp.newCall(req).execute().use { resp ->
                    if ((resp.code == 401 || resp.code == 403) && !retried) {
                        retried = true
                        session = getOrRefreshWebSession(cleanCookie, forceRefresh = true)
                        null
                    } else if (!resp.isSuccessful) {
                        return null
                    } else {
                        resp.body?.string().orEmpty()
                    }
                }
                if (body != null) return body
            }
        }

        val liked = runCatching {
            val raw = authedGet("${baseUrls.apiSpotify}/v1/me/tracks?limit=50") ?: return@runCatching emptyList()
            val root = parseJsonObject(raw) ?: return@runCatching emptyList()
            val items = root["items"] as? List<*> ?: return@runCatching emptyList()
            items.mapNotNull { entry ->
                val wrapper = entry as? Map<*, *> ?: return@mapNotNull null
                val track = wrapper["track"] as? Map<*, *> ?: return@mapNotNull null
                val id = (track["id"] as? String)?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val name = (track["name"] as? String)?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val artists = (track["artists"] as? List<*>)
                    ?.mapNotNull { (it as? Map<*, *>)?.get("name") as? String }
                    ?.joinToString(", ")
                    .orEmpty()
                val albMap = track["album"] as? Map<*, *>
                val albName = (albMap?.get("name") as? String).orEmpty()
                val imgUrl = (albMap?.get("images") as? List<*>)
                    ?.firstOrNull()
                    ?.let { (it as? Map<*, *>)?.get("url") as? String }
                val durMs = (track["duration_ms"] as? Number)?.toLong() ?: 0L
                SpotifyLikedTrackSummary(id, name, artists, albName, durMs, imgUrl)
            }
        }.getOrDefault(emptyList())

        val playlists = runCatching {
            val raw = authedGet("${baseUrls.apiSpotify}/v1/me/playlists?limit=30") ?: return@runCatching emptyList()
            val root = parseJsonObject(raw) ?: return@runCatching emptyList()
            val items = root["items"] as? List<*> ?: return@runCatching emptyList()
            items.mapNotNull { entry ->
                val pl = entry as? Map<*, *> ?: return@mapNotNull null
                val id = (pl["id"] as? String)?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val name = (pl["name"] as? String)?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val owner = ((pl["owner"] as? Map<*, *>)?.get("display_name") as? String).orEmpty()
                val count = ((pl["tracks"] as? Map<*, *>)?.get("total") as? Number)?.toInt() ?: 0
                val imgUrl = (pl["images"] as? List<*>)
                    ?.firstOrNull()
                    ?.let { (it as? Map<*, *>)?.get("url") as? String }
                SpotifyUserPlaylistSummary(id, name, owner, count, imgUrl)
            }
        }.getOrDefault(emptyList())

        return liked to playlists
    }

    private fun getOrRefreshWebSession(spDcCookie: String, forceRefresh: Boolean): SpotifyWebSession {
        synchronized(sessionLock) {
            val now = System.currentTimeMillis()
            val cur = cachedSession
            if (!forceRefresh && cur != null && cur.expiresAtMs - 60_000L > now) {
                return cur
            }
            val serverEpochSec = fetchServerTimeSeconds() ?: (now / 1000L)
            val minted = mintWebPlayerSession(spDcCookie, serverEpochSec)
            cachedSession = minted
            return minted
        }
    }

    private fun fetchServerTimeSeconds(): Long? {
        val url = "${baseUrls.openSpotify}/api/server-time"
        if (!isAllowedHost(url)) return null
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", WEB_USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()
        return runCatching {
            okHttp.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val map = parseJsonObject(resp.body?.string().orEmpty()) ?: return@use null
                (map["serverTime"] as? Number)?.toLong()?.takeIf { it > 1_600_000_000L }
            }
        }.getOrNull()
    }

    private fun mintWebPlayerSession(spDcCookie: String, epochSec: Long): SpotifyWebSession {
        // 1. First try active Web Player TOTP versions (`dynamicTotpSpec`, then v61/v60/v59)
        var sawAuthFailure = false
        var sawTotpExpired = false
        val candidates = buildList {
            dynamicTotpSpec?.let(::add)
            addAll(TOTP_SECRETS)
        }.distinctBy { it.version }

        for (secretSpec in candidates) {
            val res = requestApiTokenWithSecret(spDcCookie, epochSec, secretSpec)
            if (res.session != null) return res.session
            if (res.isAuthExpired) sawAuthFailure = true
            if (res.isTotpRejected) sawTotpExpired = true
        }

        // 2. If Spotify rotated web-player secrets past v61, discover the latest secret anonymously
        if (sawTotpExpired) {
            val discovered = discoverLiveTotpSpecFromWebPlayer()
            if (discovered != null) {
                dynamicTotpSpec = discovered
                val freshEpoch = fetchServerTimeSeconds() ?: epochSec
                val retry = requestApiTokenWithSecret(spDcCookie, freshEpoch, discovered)
                if (retry.session != null) return retry.session
                if (retry.isAuthExpired) sawAuthFailure = true
            }
        }

        // 3. Fallback: try extracting authenticated `<script id="session">` directly from open.spotify.com HTML
        fetchSessionFromOpenSpotifyHtml(spDcCookie)?.let { return it }

        if (sawAuthFailure) throw SpotifyLoginExpiredException()
        throw IllegalStateException("Unable to mint Spotify web-player token")
    }

    private data class TokenAttemptResult(
        val session: SpotifyWebSession? = null,
        val isAuthExpired: Boolean = false,
        val isTotpRejected: Boolean = false
    )

    private fun requestApiTokenWithSecret(
        spDcCookie: String,
        epochSec: Long,
        secretSpec: TotpSecretSpec
    ): TokenAttemptResult {
        val secretBytes = deriveTotpSecretBytes(secretSpec.encodedSecret)
        val totp = generateSpotifyTotp(epochSec, secretBytes)
        val clientEpochSec = System.currentTimeMillis() / 1000L
        val totpClient = generateSpotifyTotp(clientEpochSec, secretBytes)
        val url = "${baseUrls.openSpotify}/api/token" +
            "?reason=init&productType=web-player" +
            "&totp=$totpClient&totpServer=$totp&totpVer=${secretSpec.version}"
        if (!isAllowedHost(url)) error("Blocked non-Spotify token URL")
        val req = Request.Builder()
            .url(url)
            .header("Cookie", "sp_dc=$spDcCookie")
            .header("User-Agent", WEB_USER_AGENT)
            .header("App-Platform", "WebPlayer")
            .header("Accept", "application/json")
            .get()
            .build()
        return runCatching {
            okHttp.newCall(req).execute().use { resp ->
                val code = resp.code
                val body = resp.body?.string().orEmpty()
                if (code == 401 || code == 403) {
                    return@use TokenAttemptResult(isAuthExpired = true)
                }
                if (code == 400) {
                    return@use TokenAttemptResult(isTotpRejected = true)
                }
                if (!resp.isSuccessful) {
                    return@use TokenAttemptResult()
                }
                val parsed = parseTokenPayload(body)
                TokenAttemptResult(session = parsed)
            }
        }.getOrElse { err ->
            if (err is SpotifyLoginExpiredException) TokenAttemptResult(isAuthExpired = true)
            else TokenAttemptResult()
        }
    }

    private fun fetchSessionFromOpenSpotifyHtml(spDcCookie: String): SpotifyWebSession? {
        val url = "${baseUrls.openSpotify}/"
        if (!isAllowedHost(url)) return null
        val req = Request.Builder()
            .url(url)
            .header("Cookie", "sp_dc=$spDcCookie")
            .header("User-Agent", WEB_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml")
            .get()
            .build()
        return runCatching {
            okHttp.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val html = resp.body?.string().orEmpty()
                val match = Regex("""<script id="session"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
                    .find(html) ?: return@use null
                parseTokenPayload(match.groupValues[1])
            }
        }.getOrNull()
    }

    private fun discoverLiveTotpSpecFromWebPlayer(): TotpSecretSpec? {
        // Never send sp_dc when downloading public static web-player JS bundles
        val openUrl = "${baseUrls.openSpotify}/"
        if (!isAllowedHost(openUrl)) return null
        val html = runCatching {
            okHttp.newCall(
                Request.Builder().url(openUrl).header("User-Agent", WEB_USER_AGENT).get().build()
            ).execute().use { if (it.isSuccessful) it.body?.string().orEmpty() else "" }
        }.getOrDefault("")
        val bundleUrl = Regex("""https://open\.spotifycdn\.com/cdn/build/web-player/web-player\.[^"']+\.js""")
            .find(html)?.value ?: return null
        if (!isAllowedSpotifyCdnHost(bundleUrl)) return null
        val js = runCatching {
            okHttp.newCall(
                Request.Builder().url(bundleUrl).header("User-Agent", WEB_USER_AGENT).get().build()
            ).execute().use { if (it.isSuccessful) it.body?.string().orEmpty() else "" }
        }.getOrDefault("")
        if (js.isEmpty()) return null
        val verIdx = js.indexOf("totpVer:String(")
        if (verIdx <= 0) return null
        val window = js.substring(maxOf(0, verIdx - 7000), verIdx)
        val m = Regex("""\{secret:(['"])(.*?)\1,version:(\d+)\}""").find(window) ?: return null
        val ver = m.groupValues[3].toIntOrNull() ?: return null
        val rawSecret = m.groupValues[2]
            .replace("\\\\", "\\")
            .replace("\\'", "'")
            .replace("\\\"", "\"")
        return TotpSecretSpec(version = ver, encodedSecret = rawSecret)
    }

    private fun parseTokenPayload(rawJson: String): SpotifyWebSession? {
        if (rawJson.isBlank()) return null
        val obj = parseJsonObject(rawJson) ?: return null
        if ((obj["isAnonymous"] as? Boolean) == true) {
            throw SpotifyLoginExpiredException("Anonymous session returned for sp_dc")
        }
        val token = (obj["accessToken"] as? String)?.trim().orEmpty()
        if (token.isEmpty()) return null
        val clientId = (obj["clientId"] as? String)?.trim().orEmpty()
        val expMs = (obj["accessTokenExpirationTimestampMs"] as? Number)?.toLong()
            ?: (System.currentTimeMillis() + 30 * 60_000L)
        return SpotifyWebSession(accessToken = token, clientId = clientId, expiresAtMs = expMs)
    }

    private fun getOrFetchClientToken(clientId: String): String? {
        if (clientId.isBlank()) return null
        val now = System.currentTimeMillis()
        cachedClientToken?.let { (tok, exp) ->
            if (exp - 60_000L > now) return tok
        }
        val url = "${baseUrls.clientTokenSpotify}/v1/clienttoken"
        if (!isAllowedHost(url)) return null
        val deviceId = java.util.UUID.randomUUID().toString()
        val payload = """{"client_data":{"client_version":"${jsonEscape(WEB_CLIENT_VERSION)}","client_id":"${jsonEscape(clientId)}","js_sdk_data":{"device_brand":"unknown","device_model":"unknown","os":"windows","os_version":"NT 10.0","device_id":"${jsonEscape(deviceId)}","device_type":"computer"}}}"""
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", WEB_USER_AGENT)
            .header("Accept", "application/json")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        return runCatching {
            okHttp.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val obj = parseJsonObject(resp.body?.string().orEmpty()) ?: return@use null
                val granted = obj["granted_token"] as? Map<*, *> ?: return@use null
                val tok = (granted["token"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return@use null
                val ttlSec = (granted["expires_after_seconds"] as? Number)?.toLong()?.coerceAtLeast(120L) ?: 3600L
                cachedClientToken = tok to (System.currentTimeMillis() + ttlSec * 1000L)
                tok
            }
        }.getOrNull()
    }

    private fun findMatchingTrackUri(
        spDcCookie: String,
        initialSession: SpotifyWebSession,
        title: String,
        artist: String,
        album: String?,
        durationMs: Long
    ): String? {
        val cleanArtist = AnimatedArtworkRepository.extractPrimaryArtist(artist)
        val cleanTitle = AnimatedArtworkRepository.stripTitleNoise(title)
        if (cleanTitle.isBlank()) return null

        val searchQuery = if (cleanArtist.isNotBlank()) "$cleanTitle $cleanArtist" else cleanTitle
        var session = initialSession
        var clientToken = getOrFetchClientToken(session.clientId)

        // 1. Primary: Pathfinder GraphQL `searchSuggestions` (same Web Player gateway as `canvas`, avoids `/v1/search` 429s)
        val pfItems = queryPathfinderSearchTracks(
            spDcCookie = spDcCookie,
            queryText = searchQuery,
            session = session,
            clientToken = clientToken
        )
        pickBestSpotifyTrack(title, artist, album, durationMs, pfItems)?.let { return it.trackUri }

        // 2. Fallback: public REST `/v1/search`
        session = getOrRefreshWebSession(spDcCookie, forceRefresh = false)
        val queries = buildList {
            if (cleanArtist.isNotBlank()) {
                add("track:\"$cleanTitle\" artist:\"$cleanArtist\"")
            }
            add(searchQuery)
        }
        var retriedAuth = false
        for (q in queries) {
            val encoded = URLEncoder.encode(q, "UTF-8")
            val url = "${baseUrls.apiSpotify}/v1/search?q=$encoded&type=track&limit=8"
            if (!isAllowedHost(url)) continue
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer ${session.accessToken}")
                .header("Accept", "application/json")
                .header("User-Agent", WEB_USER_AGENT)
                .apply { if (!clientToken.isNullOrBlank()) header("client-token", clientToken) }
                .get()
                .build()
            val items = okHttp.newCall(req).execute().use { resp ->
                if ((resp.code == 401 || resp.code == 403) && !retriedAuth) {
                    retriedAuth = true
                    session = getOrRefreshWebSession(spDcCookie, forceRefresh = true)
                    clientToken = getOrFetchClientToken(session.clientId)
                    null
                } else if (resp.code == 401 || resp.code == 403) {
                    throw SpotifyLoginExpiredException()
                } else if (!resp.isSuccessful) {
                    emptyList()
                } else {
                    parseSearchTrackItems(resp.body?.string().orEmpty())
                }
            }
            if (items == null) {
                val retryReq = req.newBuilder()
                    .header("Authorization", "Bearer ${session.accessToken}")
                    .build()
                val retryItems = okHttp.newCall(retryReq).execute().use { resp ->
                    if (resp.code == 401 || resp.code == 403) throw SpotifyLoginExpiredException()
                    if (!resp.isSuccessful) emptyList() else parseSearchTrackItems(resp.body?.string().orEmpty())
                }
                pickBestSpotifyTrack(title, artist, album, durationMs, retryItems)?.let { return it.trackUri }
            } else {
                pickBestSpotifyTrack(title, artist, album, durationMs, items)?.let { return it.trackUri }
            }
        }
        return null
    }

    private fun queryPathfinderSearchTracks(
        spDcCookie: String,
        queryText: String,
        session: SpotifyWebSession,
        clientToken: String?
    ): List<SpotifyTrackCandidate> {
        val url = "${baseUrls.partnerSpotify}/pathfinder/v2/query"
        if (!isAllowedHost(url)) return emptyList()
        val bodyJson = """{"variables":{"query":"${jsonEscape(queryText)}","limit":15,"numberOfTopResults":15,"offset":0,"includeAuthors":false,"includeAlbumPreReleases":true,"includeEpisodeContentRatingsV2":false},"operationName":"searchSuggestions","extensions":{"persistedQuery":{"version":1,"sha256Hash":"$PATHFINDER_SEARCH_SUGGESTIONS_HASH"}}}"""

        var activeSess = session
        var activeClientToken = clientToken
        var refreshed = false
        for (attempt in 0..1) {
            val builder = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer ${activeSess.accessToken}")
                .header("app-platform", "WebPlayer")
                .header("spotify-app-version", WEB_CLIENT_VERSION)
                .header("User-Agent", WEB_USER_AGENT)
                .header("Accept", "application/json")
                .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
            if (!activeClientToken.isNullOrBlank()) {
                builder.header("client-token", activeClientToken)
            }
            val result = okHttp.newCall(builder.build()).execute().use { resp ->
                when {
                    (resp.code == 401 || resp.code == 403) && !refreshed -> {
                        refreshed = true
                        activeSess = getOrRefreshWebSession(spDcCookie, forceRefresh = true)
                        activeClientToken = getOrFetchClientToken(activeSess.clientId)
                        null
                    }
                    resp.code == 401 || resp.code == 403 -> throw SpotifyLoginExpiredException()
                    !resp.isSuccessful -> emptyList()
                    else -> parsePathfinderSearchTracks(resp.body?.string().orEmpty())
                }
            }
            if (result != null) return result
        }
        return emptyList()
    }

    private fun queryPathfinderCanvasUrl(spDcCookie: String, trackUri: String): String? {
        var session = getOrRefreshWebSession(spDcCookie, forceRefresh = false)
        val clientToken = getOrFetchClientToken(session.clientId)
        val bodyJson = """{"variables":{"trackUri":"${jsonEscape(trackUri)}"},"operationName":"canvas","extensions":{"persistedQuery":{"version":1,"sha256Hash":"$PATHFINDER_CANVAS_HASH"}}}"""

        val endpoints = listOf(
            "${baseUrls.partnerSpotify}/pathfinder/v2/query",
            "${baseUrls.partnerSpotify}/pathfinder/v1/query"
        )
        var refreshedOnce = false
        for (endpoint in endpoints) {
            if (!isAllowedHost(endpoint)) continue
            var attempts = 0
            while (attempts < 2) {
                attempts++
                val builder = Request.Builder()
                    .url(endpoint)
                    .header("Authorization", "Bearer ${session.accessToken}")
                    .header("app-platform", "WebPlayer")
                    .header("spotify-app-version", WEB_CLIENT_VERSION)
                    .header("User-Agent", WEB_USER_AGENT)
                    .header("Accept", "application/json")
                    .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
                if (!clientToken.isNullOrBlank()) {
                    builder.header("client-token", clientToken)
                }
                val outcome = okHttp.newCall(builder.build()).execute().use { resp ->
                    when {
                        (resp.code == 401 || resp.code == 403) && !refreshedOnce -> {
                            refreshedOnce = true
                            session = getOrRefreshWebSession(spDcCookie, forceRefresh = true)
                            PathfinderOutcome.Retry
                        }
                        resp.code == 401 || resp.code == 403 -> throw SpotifyLoginExpiredException()
                        resp.code == 404 -> PathfinderOutcome.TryFallbackEndpoint
                        !resp.isSuccessful -> PathfinderOutcome.Empty
                        else -> PathfinderOutcome.Done(extractCanvasUrlFromPathfinderJson(resp.body?.string().orEmpty()))
                    }
                }
                when (outcome) {
                    is PathfinderOutcome.Done -> return outcome.url
                    PathfinderOutcome.Retry -> continue
                    PathfinderOutcome.TryFallbackEndpoint -> break
                    PathfinderOutcome.Empty -> return null
                }
            }
        }
        return null
    }

    private sealed class PathfinderOutcome {
        data class Done(val url: String?) : PathfinderOutcome()
        data object Retry : PathfinderOutcome()
        data object TryFallbackEndpoint : PathfinderOutcome()
        data object Empty : PathfinderOutcome()
    }

    private fun isAllowedHost(url: String): Boolean {
        val allowedConfigured = listOf(
            baseUrls.openSpotify,
            baseUrls.apiSpotify,
            baseUrls.partnerSpotify,
            baseUrls.clientTokenSpotify
        ).mapNotNull { runCatching { URI(it).host?.lowercase(Locale.US) }.getOrNull() }.toSet()
        return isAllowedSpotifyHost(url, allowedConfigured)
    }

    private data class TotpSecretSpec(val version: Int, val encodedSecret: String)

    companion object {
        internal const val PATHFINDER_CANVAS_HASH =
            "575138ab27cd5c1b3e54da54d0a7cc8d85485402de26340c2145f0f6bb5e7a9f"
        internal const val PATHFINDER_SEARCH_SUGGESTIONS_HASH =
            "384b40abf8539c17d0627bc004f87b92b98bead65ff7173f68895633c66b1c06"
        private const val WEB_CLIENT_VERSION = "1.2.62.580.g4f80150d"
        private const val WEB_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private val TOTP_SECRETS = listOf(
            TotpSecretSpec(61, ",7/*F(\"rLJ2oxaKL^f+E1xvP@N"),
            TotpSecretSpec(60, "OmE{ZA.J^\":0FG\\Uz?[@WW"),
            TotpSecretSpec(59, "{iOFn;4}<1PFYKPV?5{%u14]M>/V0hDH")
        )

        internal fun deriveTotpSecretBytes(encodedSecret: String): ByteArray {
            val digitsStr = buildString(encodedSecret.length * 2) {
                encodedSecret.forEachIndexed { t, ch ->
                    append(ch.code xor ((t % 33) + 9))
                }
            }
            return digitsStr.toByteArray(Charsets.UTF_8)
        }

        private fun isAllowedSpotifyCdnHost(url: String): Boolean {
            val host = runCatching { URI(url).host?.lowercase(Locale.US) }.getOrNull() ?: return false
            return host == "open.spotifycdn.com" || host.endsWith(".spotifycdn.com")
        }

        internal fun parsePathfinderSearchTracks(rawJson: String): List<SpotifyTrackCandidate> {
            if (rawJson.isBlank()) return emptyList()
            val root = parseJsonObject(rawJson) ?: return emptyList()
            val data = root["data"] as? Map<*, *> ?: return emptyList()
            val searchV2 = data["searchV2"] as? Map<*, *> ?: return emptyList()
            val top = searchV2["topResultsV2"] as? Map<*, *> ?: return emptyList()
            val items = top["itemsV2"] as? List<*> ?: return emptyList()
            return buildList {
                for (entry in items) {
                    val row = entry as? Map<*, *> ?: continue
                    val item = row["item"] as? Map<*, *> ?: continue
                    val typename = (item["__typename"] as? String).orEmpty()
                    if (typename != "TrackResponseWrapper") continue
                    val tr = item["data"] as? Map<*, *> ?: continue
                    val id = (tr["id"] as? String)?.trim()
                        ?: (tr["uri"] as? String)?.substringAfterLast(':')?.trim()
                        ?: ""
                    val name = (tr["name"] as? String)?.trim().orEmpty()
                    if (id.isEmpty() || name.isEmpty()) continue
                    val artistsMap = tr["artists"] as? Map<*, *>
                    val artistItems = artistsMap?.get("items") as? List<*> ?: emptyList<Any?>()
                    val artistNames = buildList {
                        for (a in artistItems) {
                            val aMap = a as? Map<*, *> ?: continue
                            val profile = aMap["profile"] as? Map<*, *>
                            val aName = (profile?.get("name") as? String)?.trim()
                                ?: (aMap["name"] as? String)?.trim()
                            if (!aName.isNullOrBlank()) add(aName)
                        }
                    }
                    val albumMap = tr["albumOfTrack"] as? Map<*, *>
                    val albumName = (albumMap?.get("name") as? String).orEmpty().trim()
                    val durationMap = tr["duration"] as? Map<*, *>
                    val durationMs = (durationMap?.get("totalMilliseconds") as? Number)?.toLong() ?: 0L
                    add(
                        SpotifyTrackCandidate(
                            trackId = id,
                            title = name,
                            artists = artistNames,
                            albumName = albumName,
                            durationMs = durationMs
                        )
                    )
                }
            }
        }

        fun defaultSafeClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()

        internal fun isAllowedSpotifyHost(
            url: String,
            extraAllowedHosts: Set<String> = emptySet()
        ): Boolean {
            val host = runCatching { URI(url).host?.lowercase(Locale.US) }.getOrNull() ?: return false
            return host == "spotify.com" ||
                host.endsWith(".spotify.com") ||
                host in extraAllowedHosts
        }

        internal fun generateSpotifyTotp(epochSeconds: Long, secretBytes: ByteArray): String {
            val counter = epochSeconds / 30L
            val counterBytes = ByteBuffer.allocate(8).putLong(counter).array()
            val mac = Mac.getInstance("HmacSHA1")
            mac.init(SecretKeySpec(secretBytes, "HmacSHA1"))
            val digest = mac.doFinal(counterBytes)
            val offset = digest[digest.size - 1].toInt() and 0x0F
            val code = (
                ((digest[offset].toInt() and 0x7F) shl 24) or
                    ((digest[offset + 1].toInt() and 0xFF) shl 16) or
                    ((digest[offset + 2].toInt() and 0xFF) shl 8) or
                    (digest[offset + 3].toInt() and 0xFF)
                ) % 1_000_000
            return String.format(Locale.US, "%06d", code)
        }

        internal fun extractCanvasUrlFromPathfinderJson(rawJson: String): String? {
            if (rawJson.isBlank()) return null
            val root = parseJsonObject(rawJson) ?: return null
            val data = root["data"] as? Map<*, *> ?: return null
            val trackUnion = data["trackUnion"] as? Map<*, *> ?: return null
            val canvas = trackUnion["canvas"] as? Map<*, *> ?: return null
            val canvasUrl = (canvas["url"] as? String)?.trim().orEmpty()
            return canvasUrl.takeIf { it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true) }
        }

        internal fun parseSearchTrackItems(rawJson: String): List<SpotifyTrackCandidate> {
            if (rawJson.isBlank()) return emptyList()
            val root = parseJsonObject(rawJson) ?: return emptyList()
            val tracks = root["tracks"] as? Map<*, *> ?: return emptyList()
            val items = tracks["items"] as? List<*> ?: return emptyList()
            return buildList {
                for (rawItem in items) {
                    val item = rawItem as? Map<*, *> ?: continue
                    val id = (item["id"] as? String)?.trim().orEmpty()
                    val name = (item["name"] as? String)?.trim().orEmpty()
                    if (id.isEmpty() || name.isEmpty()) continue
                    val artistsArr = item["artists"] as? List<*> ?: emptyList<Any?>()
                    val artistNames = buildList {
                        for (a in artistsArr) {
                            val aMap = a as? Map<*, *> ?: continue
                            (aMap["name"] as? String)?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
                        }
                    }
                    val albumMap = item["album"] as? Map<*, *>
                    val albumName = (albumMap?.get("name") as? String).orEmpty().trim()
                    val durationMs = (item["duration_ms"] as? Number)?.toLong() ?: 0L
                    add(
                        SpotifyTrackCandidate(
                            trackId = id,
                            title = name,
                            artists = artistNames,
                            albumName = albumName,
                            durationMs = durationMs
                        )
                    )
                }
            }
        }

        internal fun jsonEscape(value: String): String = buildString(value.length) {
            for (ch in value) {
                when (ch) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> append(ch)
                }
            }
        }

        internal fun parseJsonObject(rawJson: String): Map<String, Any?>? =
            runCatching { JsonReader(rawJson).readValue() as? Map<*, *> }
                .getOrNull()
                ?.entries
                ?.associate { (k, v) -> k.toString() to v }

        private class JsonReader(private val s: String) {
            private var pos = 0

            fun readValue(): Any? {
                skipWs()
                if (pos >= s.length) return null
                return when (val ch = s[pos]) {
                    '{' -> readObject()
                    '[' -> readArray()
                    '"' -> readString()
                    't' -> { expect("true"); true }
                    'f' -> { expect("false"); false }
                    'n' -> { expect("null"); null }
                    '-', in '0'..'9' -> readNumber()
                    else -> error("Unexpected char '$ch' at $pos")
                }
            }

            private fun readObject(): Map<String, Any?> {
                pos++ // '{'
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
                        return map
                    } else {
                        break
                    }
                }
                return map
            }

            private fun readArray(): List<Any?> {
                pos++ // '['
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
                        return list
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

        internal fun pickBestSpotifyTrack(
            queryTitle: String,
            queryArtist: String,
            queryAlbum: String?,
            queryDurationMs: Long,
            candidates: List<SpotifyTrackCandidate>
        ): SpotifyTrackCandidate? {
            if (candidates.isEmpty()) return null
            val cleanArtist = AnimatedArtworkRepository.extractPrimaryArtist(queryArtist)
            val cleanTitle = AnimatedArtworkRepository.stripTitleNoise(queryTitle)
            val cleanAlbum = AnimatedArtworkRepository.stripTitleNoise(queryAlbum.orEmpty())
                .takeIf { AnimatedArtworkRepository.isMeaningfulAlbum(it) }
                .orEmpty()
            val queryLower = "${queryTitle.lowercase(Locale.US)} ${queryAlbum.orEmpty().lowercase(Locale.US)}"

            var best: SpotifyTrackCandidate? = null
            var bestScore = 0f

            for (cand in candidates) {
                val candCleanTitle = AnimatedArtworkRepository.stripTitleNoise(cand.title)
                val titleScore = AnimatedArtworkRepository.matchNameScore(cleanTitle, candCleanTitle)
                if (titleScore < 0.68f) continue

                val candArtistsStr = cand.artists.joinToString(", ")
                val artistScore = if (cleanArtist.isNotBlank()) {
                    maxOf(
                        cand.artists.maxOfOrNull { AnimatedArtworkRepository.matchNameScore(cleanArtist, it) } ?: 0f,
                        AnimatedArtworkRepository.matchNameScore(cleanArtist, candArtistsStr)
                    )
                } else {
                    0.8f
                }
                if (cleanArtist.isNotBlank() && artistScore < 0.72f) continue

                val candLower = "${cand.title.lowercase(Locale.US)} ${cand.albumName.lowercase(Locale.US)}"
                val spurious = listOf("karaoke", "tribute", "instrumental", "8-bit", "lullaby", "made famous by")
                    .any { tag -> tag in candLower && tag !in queryLower }
                if (spurious) continue

                val albumScore = if (cleanAlbum.isNotBlank() && cand.albumName.isNotBlank()) {
                    AnimatedArtworkRepository.matchNameScore(
                        cleanAlbum,
                        AnimatedArtworkRepository.stripTitleNoise(cand.albumName)
                    )
                } else 0.75f

                val durationBonus = if (queryDurationMs > 10_000L && cand.durationMs > 10_000L) {
                    val diffSec = abs(queryDurationMs - cand.durationMs) / 1000.0
                    when {
                        diffSec <= 4.0 -> 0.12f
                        diffSec <= 12.0 -> 0.04f
                        diffSec > 35.0 -> -0.25f
                        else -> 0f
                    }
                } else 0f

                val score = titleScore * 0.44f + artistScore * 0.40f + albumScore * 0.16f + durationBonus
                if (score > bestScore) {
                    bestScore = score
                    best = cand
                }
            }
            return if (bestScore >= 0.72f) best else null
        }
    }
}
