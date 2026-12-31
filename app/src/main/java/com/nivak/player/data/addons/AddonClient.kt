package com.nivak.player.data.addons

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/**
 * Pure-HTTP BitChord addon client supporting:
 *  - Ordered multi-addon search (`GET {base}/search?q=...&title=...&artist=...&quality=...`)
 *  - Stream resolution (`GET {base}/stream/{trackId}?quality=...`) with `track.streamURL` fallback
 *  - Automatic ordered fallback across enabled sources with track-length tolerance matching
 *  - `429 Retry-After` backoff, honest `401 WWW-Authenticate: BitChord` detection, DRM refusal.
 */
@Singleton
class AddonClient @Inject constructor(
    private val addonRepository: AddonRepository,
    private val ytMusicClient: com.nivak.player.data.ytmusic.YtMusicClient,
    private val sourceManager: com.nivak.player.data.sources.SourceManager
) {
    private val quietUntilByAddon = ConcurrentHashMap<String, Long>()
    private val quietMessageByAddon = ConcurrentHashMap<String, String>()

    fun clearAddonCooldown(addonId: String) {
        quietUntilByAddon.remove(addonId)
        quietMessageByAddon.remove(addonId)
    }

    suspend fun searchAll(
        addons: List<BitChordAddon>,
        query: String,
        preferredAddonId: String? = null,
        cancelFlag: AtomicBoolean = AtomicBoolean(false)
    ): AddonSearchResults = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank() || cancelFlag.get()) return@withContext AddonSearchResults()

        val active = addons.filter { it.enabled && !it.requiresBitChordAuth }
        if (active.isEmpty()) {
            // YouTube Music provides direct search & playback with zero addons required!
            return@withContext AddonSearchResults()
        }

        val ordered = if (!preferredAddonId.isNullOrBlank()) {
            active.filter { it.id == preferredAddonId }.ifEmpty { active }
        } else {
            active
        }

        val errors = mutableListOf<String>()
        for (addon in ordered) {
            if (cancelFlag.get()) return@withContext AddonSearchResults()
            when (val res = searchSingle(addon, cleanQuery)) {
                is AddonResult.Success -> {
                    if (res.data.isNotEmpty()) {
                        return@withContext AddonSearchResults(tracks = res.data)
                    }
                }
                is AddonResult.Error -> {
                    errors.add("${addon.displayName}: ${res.message}")
                    if (res.code == 401 || res.code == 403) {
                        val st = if (res.code == 401) AddonHealthStatus.AUTH_REQUIRED else AddonHealthStatus.ERROR
                        addonRepository.recordHealthFailure(addon.id, st, res.message)
                    }
                }
            }
        }

        AddonSearchResults(tracks = emptyList(), errors = errors.distinct().take(2))
    }

    suspend fun searchSingle(
        addon: BitChordAddon,
        query: String,
        title: String = "",
        artist: String = ""
    ): AddonResult<List<AddonSearchTrack>> = withContext(Dispatchers.IO) {
        val params = buildParams(addon, title = title, artist = artist)
        params["q"] = query.trim()
        val url = buildUrl(addon.baseUrl, listOf("search"), params)
        when (val bodyRes = getWithBackoff(addon, url, timeoutMs = 15_000)) {
            is AddonResult.Success -> runCatching {
                BitChordParser.parseSearchResponse(addon, bodyRes.data)
            }.fold(
                onSuccess = { AddonResult.Success(it) },
                onFailure = { AddonResult.Error("Malformed search JSON from ${addon.displayName}") }
            )
            is AddonResult.Error -> bodyRes
        }
    }

    suspend fun resolveStream(
        addon: BitChordAddon,
        trackId: String,
        fallbackStreamUrl: String? = null,
        fallbackFormat: String = ""
    ): AddonResult<AddonResolvedStream> = withContext(Dispatchers.IO) {
        val params = buildParams(addon)
        val url = buildUrl(addon.baseUrl, listOf("stream", trackId), params)
        when (val bodyRes = getWithBackoff(addon, url, timeoutMs = 25_000)) {
            is AddonResult.Success -> {
                val stream = runCatching { BitChordParser.parseStreamResponse(addon, trackId, bodyRes.data) }
                    .getOrNull()
                when {
                    stream != null && stream.url.isNotBlank() && !stream.isEncrypted ->
                        AddonResult.Success(stream)
                    stream != null && stream.isEncrypted ->
                        AddonResult.Error("${addon.displayName} returned a DRM-protected stream.")
                    !fallbackStreamUrl.isNullOrBlank() ->
                        AddonResult.Success(
                            AddonResolvedStream(
                                url = fallbackStreamUrl,
                                addonId = addon.id,
                                addonName = addon.displayName,
                                trackId = trackId,
                                format = fallbackFormat,
                                codec = fallbackFormat.lowercase()
                            )
                        )
                    else -> AddonResult.Error(stream?.error ?: "No playable stream URL returned by ${addon.displayName}.")
                }
            }
            is AddonResult.Error -> {
                if (!fallbackStreamUrl.isNullOrBlank()) {
                    AddonResult.Success(
                        AddonResolvedStream(
                            url = fallbackStreamUrl,
                            addonId = addon.id,
                            addonName = addon.displayName,
                            trackId = trackId,
                            format = fallbackFormat,
                            codec = fallbackFormat.lowercase()
                        )
                    )
                } else bodyRes
            }
        }
    }

    /**
     * Resolves the highest-quality playable stream for [track], trying its origin addon first
     * and then walking the rest of [orderedAddons] in user-defined order while enforcing
     * [toleranceSec] track-length matching.
     */
    suspend fun resolveBestStreamWithFallback(
        orderedAddons: List<BitChordAddon>,
        track: AddonSearchTrack,
        toleranceSec: Int,
        requireDownloadsAllowed: Boolean = false
    ): AddonResult<Pair<AddonSearchTrack, AddonResolvedStream>> = withContext(Dispatchers.IO) {
        val origin = orderedAddons.firstOrNull { it.id == track.addonId && it.enabled && !it.requiresBitChordAuth }
        val others = orderedAddons.filter {
            it.enabled && !it.requiresBitChordAuth && it.id != track.addonId &&
                (!requireDownloadsAllowed || it.allowDownloads)
        }
        val candidates = buildList {
            if (origin != null && (!requireDownloadsAllowed || origin.allowDownloads)) add(origin)
            addAll(others)
        }
        if (candidates.isEmpty()) {
            return@withContext AddonResult.Error(
                if (requireDownloadsAllowed) "No enabled addon allows downloads."
                else "No enabled addon available."
            )
        }

        var lastErr = "No playable stream found."
        for (addon in candidates) {
            val matchedTrack = if (addon.id == track.addonId) {
                track
            } else {
                findMatchingTrack(addon, track, toleranceSec)
            } ?: continue

            when (val res = resolveStream(addon, matchedTrack.trackId, matchedTrack.streamUrl, matchedTrack.format)) {
                is AddonResult.Success -> return@withContext AddonResult.Success(matchedTrack to res.data)
                is AddonResult.Error -> lastErr = "${addon.displayName}: ${res.message}"
            }
        }
        AddonResult.Error(lastErr)
    }

    /**
     * Collects all playable download candidates across enabled addons that allow downloads
     * (so [AddonDownloadManager] can prefer real progressive FLAC/M4A files over manifests
     * and fall back seamlessly if any server refuses).
     */
    suspend fun resolveDownloadCandidates(
        orderedAddons: List<BitChordAddon>,
        track: AddonSearchTrack,
        toleranceSec: Int
    ): List<Pair<AddonSearchTrack, AddonResolvedStream>> = coroutineScope {
        val origin = orderedAddons.firstOrNull {
            it.id == track.addonId && it.enabled && !it.requiresBitChordAuth && it.allowDownloads
        }
        val others = orderedAddons.filter {
            it.enabled && !it.requiresBitChordAuth && it.id != track.addonId && it.allowDownloads
        }
        val candidates = buildList {
            if (origin != null) add(origin)
            addAll(others)
        }
        val addonHits = candidates.map { addon ->
            async(Dispatchers.IO) {
                val matched = if (addon.id == track.addonId) track else findMatchingTrack(addon, track, toleranceSec)
                if (matched == null) return@async null
                val res = resolveStream(addon, matched.trackId, matched.streamUrl, matched.format)
                (res as? AddonResult.Success)?.let { matched to it.data }
            }
        }.awaitAll().filterNotNull()
        if (addonHits.isNotEmpty()) return@coroutineScope addonHits

        // Fallback to built-in YouTube Music source so downloads work even without addons
        val videoId = if (track.addonId.isBlank() && track.trackId.matches(Regex("""^[A-Za-z0-9_-]{11}$"""))) {
            track.trackId
        } else {
            ytMusicClient.findVideoId(track.title, track.artist)
        }
        val builtIn = videoId?.let { sourceManager.resolveBuiltInStream(it).getOrNull() }
        if (builtIn != null) {
            listOf(
                track.copy(addonId = "ytmusic", trackId = builtIn.trackId) to AddonResolvedStream(
                    url = builtIn.url,
                    addonId = "ytmusic",
                    addonName = builtIn.sourceName,
                    trackId = builtIn.trackId,
                    format = builtIn.codec.lowercase(),
                    qualityLabel = "${builtIn.codec} • ${builtIn.bitrateKbps} kbps",
                    codec = builtIn.codec.lowercase(),
                    mimeType = builtIn.mimeType,
                    sampleRateHz = builtIn.sampleRateHz,
                    bitrateKbps = builtIn.bitrateKbps,
                    isLossless = false
                )
            )
        } else emptyList()
    }

    /**
     * Resolves an immediate playable YouTube Music stream via [SourceManager] / NewPipeExtractor
     * (zero addons required!).
     */
    suspend fun resolveDirectYtMusicStream(
        track: AddonSearchTrack
    ): AddonResult<Pair<AddonSearchTrack, AddonResolvedStream>> = withContext(Dispatchers.IO) {
        val videoId = if (track.addonId.isBlank() && track.trackId.matches(Regex("""^[A-Za-z0-9_-]{11}$"""))) {
            track.trackId
        } else {
            ytMusicClient.findVideoId(track.title, track.artist)
        } ?: return@withContext AddonResult.Error("Could not find \"${track.title}\" on YouTube Music.")

        val streamRes = sourceManager.resolveBuiltInStream(videoId)
        streamRes.fold(
            onSuccess = { builtIn ->
                val resolved = AddonResolvedStream(
                    url = com.nivak.player.data.sources.SourceManager.lazyStreamUri(builtIn.trackId),
                    addonId = "ytmusic",
                    addonName = builtIn.sourceName,
                    trackId = builtIn.trackId,
                    format = builtIn.codec.lowercase(),
                    qualityLabel = "${builtIn.codec} • ${builtIn.bitrateKbps} kbps",
                    codec = builtIn.codec.lowercase(),
                    mimeType = builtIn.mimeType,
                    sampleRateHz = builtIn.sampleRateHz,
                    bitrateKbps = builtIn.bitrateKbps,
                    isLossless = false
                )
                AddonResult.Success(track.copy(addonId = "ytmusic", trackId = builtIn.trackId) to resolved)
            },
            onFailure = { err ->
                AddonResult.Error(err.message ?: "Could not load audio stream for \"${track.title}\".")
            }
        )
    }

    /**
     * Background upgrade lookup across enabled Nivak addons only — returns a higher-quality
     * (lossless / hi-res) stream when available, or null if none match.
     */
    suspend fun resolveAddonUpgradeStream(
        orderedAddons: List<BitChordAddon>,
        track: AddonSearchTrack,
        toleranceSec: Int
    ): Pair<AddonSearchTrack, AddonResolvedStream>? =
        (resolveAddonUpgradeResult(orderedAddons, track, toleranceSec) as? AddonResult.Success)?.data

    /**
     * Same as [resolveAddonUpgradeStream], but preserves explicit quota / auth errors
     * (such as HTTP 429 daily quota messages) so UI can notify the user cleanly once.
     */
    suspend fun resolveAddonUpgradeResult(
        orderedAddons: List<BitChordAddon>,
        track: AddonSearchTrack,
        toleranceSec: Int,
        excludedAddonIds: Set<String> = emptySet()
    ): AddonResult<Pair<AddonSearchTrack, AddonResolvedStream>> = coroutineScope {
        val active = orderedAddons.filter { it.enabled && !it.requiresBitChordAuth && it.id !in excludedAddonIds }
        if (active.isEmpty()) return@coroutineScope AddonResult.Error("No enabled addons")
        val searchCacheByAddon = ConcurrentHashMap<String, List<AddonSearchTrack>>()
        val pending = active.map { addon ->
            async(Dispatchers.IO) {
                if (addon.id == track.addonId && track.addonId.isNotBlank()) {
                    val res = resolveStream(addon, track.trackId, track.streamUrl, track.format)
                    when (res) {
                        is AddonResult.Success -> AddonResult.Success(track to res.data)
                        is AddonResult.Error -> res
                    }
                } else {
                    val primaryArtist = track.artist.split(",", "&", "feat.", "ft.").firstOrNull()?.trim().orEmpty()
                    val cleanTitle = cleanQueryTitle(track.title, primaryArtist)
                    val q = "$cleanTitle $primaryArtist".trim()
                    when (val searchRes = searchSingle(addon, q, title = cleanTitle, artist = primaryArtist)) {
                        is AddonResult.Error -> searchRes
                        is AddonResult.Success -> {
                            searchCacheByAddon[addon.id] = searchRes.data
                            val best = searchRes.data.mapNotNull { cand ->
                                val score = scoreMatch(target = track, candidate = cand, toleranceSec = toleranceSec)
                                if (score >= 70) cand to score else null
                            }.maxByOrNull { (_, score) -> score }?.first
                            if (best == null) {
                                AddonResult.Error("No matching track on ${addon.displayName}", code = 404)
                            } else {
                                when (val streamRes = resolveStream(addon, best.trackId, best.streamUrl, best.format)) {
                                    is AddonResult.Success -> AddonResult.Success(best to streamRes.data)
                                    is AddonResult.Error -> streamRes
                                }
                            }
                        }
                    }
                }
            }
        }.toMutableList()
        try {
            var bestFallback: Pair<AddonSearchTrack, AddonResolvedStream>? = null
            var lastQuotaOrAuthError: AddonResult.Error? = null
            while (pending.isNotEmpty()) {
                val (winner, result) = select { pending.forEach { d -> d.onAwait { d to it } } }
                pending.remove(winner)
                when (result) {
                    is AddonResult.Success -> {
                        val pair = result.data
                        if (pair.second.isLossless) return@coroutineScope AddonResult.Success(pair)
                        if (bestFallback == null || pair.second.bitrateKbps > bestFallback.second.bitrateKbps) {
                            bestFallback = pair
                        }
                    }
                    is AddonResult.Error -> {
                        if (result.code == 429 || result.code == 401 || result.code == 403) {
                            lastQuotaOrAuthError = result
                        }
                    }
                }
            }
            if (bestFallback != null) {
                return@coroutineScope AddonResult.Success(bestFallback)
            }

            // Relaxed duration fallback for YT Music vs streaming master intro/outro differences:
            // requires strict title + artist match (score >= 120) within relaxed tolerance.
            val relaxedTolerance = maxOf(toleranceSec + 10, 16)
            if (track.durationSec > 0 && lastQuotaOrAuthError == null && searchCacheByAddon.isNotEmpty()) {
                for (addon in active) {
                    val cached = searchCacheByAddon[addon.id].orEmpty()
                    if (cached.isEmpty()) continue
                    val strongCand = cached.mapNotNull { cand ->
                        val score = scoreMatch(target = track, candidate = cand, toleranceSec = relaxedTolerance)
                        if (score >= 120) cand to score else null
                    }.maxByOrNull { (_, score) -> score }?.first ?: continue
                    val streamRes = resolveStream(addon, strongCand.trackId, strongCand.streamUrl, strongCand.format)
                    if (streamRes is AddonResult.Success) {
                        return@coroutineScope AddonResult.Success(strongCand to streamRes.data)
                    }
                }
            }

            lastQuotaOrAuthError ?: AddonResult.Error("No lossless upgrade match found", code = 404)
        } finally {
            pending.forEach { it.cancel() }
        }
    }

    /**
     * Races ALL enabled Nivak addons in parallel to play any online song from the
     * highest-quality, fastest responding source (prefers lossless/hi-res when fast!).
     */
    suspend fun resolveFastestBestStream(
        orderedAddons: List<BitChordAddon>,
        track: AddonSearchTrack,
        toleranceSec: Int
    ): AddonResult<Pair<AddonSearchTrack, AddonResolvedStream>> = coroutineScope {
        val active = orderedAddons.filter { it.enabled && !it.requiresBitChordAuth }
        if (active.isNotEmpty()) {
            val pending = active.map { addon ->
                async(Dispatchers.IO) {
                    val matched = if (addon.id == track.addonId) track else findMatchingTrack(addon, track, toleranceSec)
                    if (matched == null) return@async null
                    val res = resolveStream(addon, matched.trackId, matched.streamUrl, matched.format)
                    (res as? AddonResult.Success)?.let { matched to it.data }
                }
            }.toMutableList()

            try {
                var firstLossyFallback: Pair<AddonSearchTrack, AddonResolvedStream>? = null
                while (pending.isNotEmpty()) {
                    val (winnerDeferred, result) = select {
                        pending.forEach { d -> d.onAwait { d to it } }
                    }
                    pending.remove(winnerDeferred)
                    if (result != null) {
                        val (_, stream) = result
                        if (stream.isLossless) {
                            return@coroutineScope AddonResult.Success(result)
                        }
                        if (firstLossyFallback == null) {
                            firstLossyFallback = result
                        }
                    }
                }
                if (firstLossyFallback != null) {
                    return@coroutineScope AddonResult.Success(firstLossyFallback)
                }
            } finally {
                pending.forEach { it.cancel() }
            }
        }

        // Seamless built-in YouTube Music fallback (zero addons required — addons only upgrade to Hi-Res Lossless!)
        val direct = resolveDirectYtMusicStream(track)
        if (direct is AddonResult.Success) return@coroutineScope direct
        AddonResult.Error((direct as? AddonResult.Error)?.message ?: "Could not load audio stream for \"${track.title}\".")
    }

    private suspend fun findMatchingTrackResult(
        addon: BitChordAddon,
        target: AddonSearchTrack,
        toleranceSec: Int
    ): AddonResult<AddonSearchTrack> {
        val primaryArtist = target.artist.split(",", "&", "feat.", "ft.").firstOrNull()?.trim().orEmpty()
        val cleanTitle = cleanQueryTitle(target.title, primaryArtist)
        val q = "$cleanTitle $primaryArtist".trim()
        return when (val searchRes = searchSingle(addon, q, title = cleanTitle, artist = primaryArtist)) {
            is AddonResult.Error -> searchRes
            is AddonResult.Success -> {
                val best = searchRes.data.mapNotNull { cand ->
                    val score = scoreMatch(target, cand, toleranceSec)
                    if (score >= 70) cand to score else null
                }.maxByOrNull { (_, score) -> score }?.first
                if (best != null) AddonResult.Success(best)
                else AddonResult.Error("No matching track on ${addon.displayName}", code = 404)
            }
        }
    }

    private suspend fun findMatchingTrack(
        addon: BitChordAddon,
        target: AddonSearchTrack,
        toleranceSec: Int
    ): AddonSearchTrack? = (findMatchingTrackResult(addon, target, toleranceSec) as? AddonResult.Success)?.data

    private fun buildParams(addon: BitChordAddon, title: String = "", artist: String = ""): LinkedHashMap<String, String> {
        val params = LinkedHashMap<String, String>()
        addon.settingsDefaults.forEach { (k, v) -> if (k.isNotBlank() && v.isNotBlank()) params[k] = v }
        val quality = addon.pickedQuality?.takeIf { it.isNotBlank() }
            ?: addon.qualityOptions.firstOrNull()?.value
            ?: "LOSSLESS"
        params[BitChordParser.QUALITY_KEY] = quality
        if (title.isNotBlank()) params["title"] = title.trim()
        if (artist.isNotBlank()) params["artist"] = artist.trim()
        return params
    }

    private fun buildUrl(base: String, segments: List<String>, params: Map<String, String>): String {
        val cleanBase = base.trimEnd('/')
        val path = segments.joinToString("/") { encPath(it) }
        val query = params.entries.joinToString("&") { (k, v) -> "${enc(k)}=${enc(v)}" }
        return if (query.isNotEmpty()) "$cleanBase/$path?$query" else "$cleanBase/$path"
    }

    private fun enc(v: String): String = URLEncoder.encode(v, "UTF-8")
    private fun encPath(v: String): String = URLEncoder.encode(v, "UTF-8").replace("+", "%20")

    private suspend fun getWithBackoff(
        addon: BitChordAddon,
        url: String,
        timeoutMs: Int
    ): AddonResult<String> {
        var attempt = 0
        while (true) {
            val wait = (quietUntilByAddon[addon.id] ?: 0L) - System.currentTimeMillis()
            if (wait > 10_000L) {
                val cachedMsg = quietMessageByAddon[addon.id]
                    ?: "${addon.displayName} is rate-limiting requests (HTTP 429)"
                return AddonResult.Error(cachedMsg, code = 429)
            }
            if (wait > 0L) delay(wait)

            val resp = executeGet(url, timeoutMs)
            when {
                resp.code in 200..299 && resp.body.isNotBlank() ->
                    return AddonResult.Success(resp.body)
                resp.code == 401 && resp.wwwAuth.trimStart().startsWith("BitChord", ignoreCase = true) ->
                    return AddonResult.Error("Requires addon verification (HTTP 401)", code = 401)
                resp.code == 404 ->
                    return AddonResult.Error("Track not found on ${addon.displayName}", code = 404)
                resp.code == 429 -> {
                    val serverErr = extractJsonError(resp.body)
                    val retrySec = resp.retryAfter?.toDoubleOrNull()
                    val isLongCooldown = (retrySec != null && retrySec > 30.0) ||
                        serverErr?.contains("quota", ignoreCase = true) == true ||
                        serverErr?.contains("limit", ignoreCase = true) == true
                    if (isLongCooldown || attempt >= 2) {
                        val cooldownMs = if (isLongCooldown) {
                            ((retrySec ?: 300.0) * 1000.0).toLong().coerceIn(30_000L, 6 * 3_600_000L)
                        } else {
                            8_000L
                        }
                        val msg = serverErr ?: "${addon.displayName} is rate-limiting requests (HTTP 429)"
                        quietUntilByAddon[addon.id] = System.currentTimeMillis() + cooldownMs
                        quietMessageByAddon[addon.id] = msg
                        return AddonResult.Error(msg, code = 429)
                    }
                    val backoffMs = if (retrySec != null) (retrySec * 1000).toLong() else (500L shl attempt)
                    quietUntilByAddon[addon.id] = System.currentTimeMillis() + backoffMs.coerceIn(500L, 8_000L)
                    attempt++
                }
                resp.code > 0 ->
                    return AddonResult.Error(extractJsonError(resp.body) ?: "HTTP ${resp.code}", code = resp.code)
                else ->
                    return AddonResult.Error(resp.error.ifBlank { "Could not reach ${addon.displayName}" })
            }
        }
    }

    internal fun extractJsonError(body: String): String? =
        runCatching {
            JSONObject(body).optString("error").trim().takeIf { it.isNotBlank() && !it.equals("null", true) }
        }.getOrNull()

    private data class HttpResp(val code: Int, val body: String, val wwwAuth: String, val retryAfter: String?, val error: String)

    private fun executeGet(url: String, timeoutMs: Int): HttpResp {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "Nivak/1.0 (Addon Client)")
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            HttpResp(
                code = code,
                body = body,
                wwwAuth = conn.getHeaderField("WWW-Authenticate").orEmpty(),
                retryAfter = conn.getHeaderField("Retry-After"),
                error = if (code !in 200..299) "HTTP $code" else ""
            )
        } catch (e: Throwable) {
            val msg = e.message?.trim()?.takeIf { it.isNotBlank() && !it.equals("null", true) } ?: "Connection error"
            HttpResp(0, "", "", null, msg)
        } finally {
            conn?.disconnect()
        }
    }

    companion object {
        fun cleanQueryTitle(rawTitle: String, primaryArtist: String = ""): String {
            var cleaned = rawTitle
                .replace(Regex("""\(feat\..*?\)|\(ft\..*?\)|\[.*?]|\((?:official|lyrics?|audio|music video|video|reel edit|slowed|reverb|sped up|8d|lo-?fi|cover|unplugged|live|from )[^)]*\)""", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("""\b(?:official video|official audio|lyric video|full song|reel edit|slowed|reverb|sped up|8d audio)\b""", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (primaryArtist.isNotBlank() && cleaned.length > primaryArtist.length + 3 &&
                cleaned.endsWith(primaryArtist, ignoreCase = true)
            ) {
                cleaned = cleaned.dropLast(primaryArtist.length).trim(' ', '-', '|', '•')
            }
            return cleaned.ifBlank { rawTitle.trim() }
        }

        fun scoreMatch(target: AddonSearchTrack, candidate: AddonSearchTrack, toleranceSec: Int): Int {
            // Enforce track-length tolerance strictly when both durations are known
            if (target.durationSec > 0 && candidate.durationSec > 0) {
                val diff = abs(target.durationSec - candidate.durationSec)
                if (diff > toleranceSec.coerceAtLeast(1)) return -1
            }

            var score = 0
            val tt = normalize(target.title)
            val ct = normalize(candidate.title)
            if (tt.isNotBlank() && ct.isNotBlank()) {
                val titleScore = when {
                    tt == ct -> 100
                    ct.contains(tt) || tt.contains(ct) -> 60
                    else -> {
                        val tw = tt.split(" ").filter { it.length > 1 }.toSet()
                        val cw = ct.split(" ").filter { it.length > 1 }.toSet()
                        if (tw.isNotEmpty()) ((tw.intersect(cw).size.toFloat() / tw.size) * 50).toInt() else 0
                    }
                }
                if (titleScore < 35) return -1
                score += titleScore
            }

            val ta = normalize(target.artist)
            val ca = normalize(candidate.artist)
            val tPrimary = normalize(target.artist.split(",", "&", "feat.", "ft.").firstOrNull().orEmpty())
            val hasKnownArtist = ta.isNotBlank() && !ta.contains("unknown artist")
            if (hasKnownArtist && ca.isNotBlank()) {
                val tWords = tPrimary.split(" ").filter { it.length > 1 }.toSet()
                val cWords = ca.split(" ").filter { it.length > 1 }.toSet()
                val wordOverlap = tWords.isNotEmpty() && cWords.isNotEmpty() && tWords.intersect(cWords).isNotEmpty()
                val artistScore = when {
                    ta == ca -> 55
                    tPrimary.isNotBlank() && (ca.contains(tPrimary) || ta.contains(ca)) -> 40
                    wordOverlap -> 25
                    else -> -1
                }
                if (artistScore < 0) return -1
                score += artistScore
            }

            if (target.durationSec > 0 && candidate.durationSec > 0) {
                val diff = abs(target.durationSec - candidate.durationSec)
                if (diff <= 1) score += 25 else if (diff <= 3) score += 15
            }

            // Slight bonus for lossless / hi-res candidates
            if (candidate.isHiRes) score += 12 else if (candidate.isLossless) score += 8
            return score
        }

        private fun normalize(raw: String): String = cleanQueryTitle(raw).lowercase()
            .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }
}
