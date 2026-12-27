package com.nivak.player.data.lyrics

import com.nivak.player.domain.lyrics.LrcParser
import com.nivak.player.domain.lyrics.TtmlParser
import com.nivak.player.domain.model.LyricLine
import com.nivak.player.domain.model.LyricWord
import com.nivak.player.domain.model.LyricsData
import com.nivak.player.domain.model.LyricsProvider
import com.nivak.player.domain.model.LyricsSource
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/**
 * Multi-provider word-by-word synced & plain lyrics engine:
 *  - BetterLyrics (TTML + KuGou endpoint fallback)
 *  - Unison (VideoId + metadata lookup, variants & search)
 *  - BiniLyrics (word-synced TTML lookup)
 *  - LyricsPlus (/v1/ttml/get + /v2/lyrics/get across mirrors)
 *  - lrc.red (ISRC & Unicode NFKD metadata search -> TTML)
 *  - SimpMusic (YT Music videoId matched lyrics)
 *  - KuGou (song hash + keyword LRC Base64 with credit stripping)
 *  - Megalobiz (synced LRC web lookup)
 *  - Portato (QQ karaoke word sync)
 *  - LRCLIB (community synced & plain fallback)
 *  - Genius (clean public JSON / lyrics extraction when un-gated)
 */
@Singleton
class MultiSourceLyricsClient @Inject constructor(
    private val lrcLibClient: LrcLibClient
) {
    private val lastGoodLyricsPlusHost = AtomicReference<String?>(null)

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(9, TimeUnit.SECONDS)
            .callTimeout(11, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    suspend fun fetchBest(
        title: String,
        artist: String,
        album: String?,
        durationMs: Long,
        enabledProviders: Set<String>,
        providerOrder: List<String>,
        prioritizeWordSync: Boolean,
        isrc: String? = null,
        videoId: String? = null
    ): LyricsData? = coroutineScope {
        val cleanTitle = cleanQuery(title)
        val cleanArtist = if (artist.equals("Unknown Artist", ignoreCase = true)) "" else cleanQuery(artist)
        val cleanAlbum = album?.takeIf { it.isNotBlank() && !it.equals("Unknown Album", ignoreCase = true) }
        val cleanIsrc = isrc?.trim()?.uppercase()?.takeIf { ISRC_REGEX.matches(it) }
        val cleanVideoId = videoId?.trim()?.takeIf { VIDEO_ID_REGEX.matches(it) }

        val ordered = (providerOrder + LyricsProvider.defaultOrder.map { it.name })
            .distinct()
            .mapNotNull { name -> runCatching { LyricsProvider.valueOf(name) }.getOrNull() }
            .filter { it.name in enabledProviders }

        if (ordered.isEmpty()) return@coroutineScope null

        val jobs: List<Pair<LyricsProvider, Deferred<LyricsData?>>> = ordered.map { provider ->
            provider to async(Dispatchers.IO) {
                runCatching {
                    fetchFromProvider(
                        provider = provider,
                        title = cleanTitle,
                        artist = cleanArtist,
                        album = cleanAlbum,
                        durationMs = durationMs,
                        isrc = cleanIsrc,
                        videoId = cleanVideoId
                    )
                }.getOrNull()
            }
        }

        try {
            var bestRichTtml: LyricsData? = null
            var bestWordFallback: LyricsData? = null
            var bestSyncedFallback: LyricsData? = null
            var bestPlainFallback: LyricsData? = null

            for ((_, deferred) in jobs) {
                val res = runCatching { deferred.await() }.getOrNull() ?: continue
                if (!res.hasLyrics) continue

                when {
                    res.hasRichTtml && res.hasWordSync -> return@coroutineScope res
                    res.hasRichTtml -> if (bestRichTtml == null) bestRichTtml = res
                    res.hasWordSync -> {
                        if (!prioritizeWordSync) return@coroutineScope res
                        if (bestWordFallback == null) bestWordFallback = res
                    }
                    res.isSynced -> if (bestSyncedFallback == null) bestSyncedFallback = res
                    else -> if (bestPlainFallback == null) bestPlainFallback = res
                }
            }
            bestRichTtml ?: bestWordFallback ?: bestSyncedFallback ?: bestPlainFallback
        } finally {
            jobs.forEach { it.second.cancel() }
        }
    }

    /**
     * Fetches lyrics directly from a single specific [LyricsProvider] with cleaned metadata.
     */
    suspend fun fetchFromProviderDirect(
        provider: LyricsProvider,
        title: String,
        artist: String,
        album: String?,
        durationMs: Long,
        isrc: String? = null,
        videoId: String? = null
    ): LyricsData? = runCatching {
        val cleanTitle = cleanQuery(title)
        val cleanArtist = if (artist.equals("Unknown Artist", ignoreCase = true)) "" else cleanQuery(artist)
        val cleanAlbum = album?.takeIf { it.isNotBlank() && !it.equals("Unknown Album", ignoreCase = true) }
        val cleanIsrc = isrc?.trim()?.uppercase()?.takeIf { ISRC_REGEX.matches(it) }
        val cleanVideoId = videoId?.trim()?.takeIf { VIDEO_ID_REGEX.matches(it) }
        fetchFromProvider(provider, cleanTitle, cleanArtist, cleanAlbum, durationMs, cleanIsrc, cleanVideoId)
    }.getOrNull()

    private suspend fun fetchFromProvider(
        provider: LyricsProvider,
        title: String,
        artist: String,
        album: String?,
        durationMs: Long,
        isrc: String? = null,
        videoId: String? = null
    ): LyricsData? = when (provider) {
        LyricsProvider.BETTER_LYRICS -> fetchBetterLyrics(title, artist, album, durationMs)
        LyricsProvider.UNISON -> fetchUnison(videoId, title, artist, album, durationMs)
        LyricsProvider.BINI_LYRICS -> fetchBiniLyrics(title, artist, album, durationMs)
        LyricsProvider.LYRICS_PLUS -> fetchLyricsPlus(title, artist, album, durationMs)
        LyricsProvider.LRC_RED -> fetchLrcRed(title, artist, durationMs, isrc)
        LyricsProvider.SIMP_MUSIC -> fetchSimpMusic(videoId, durationMs)
        LyricsProvider.KUGOU -> fetchKuGou(title, artist, durationMs)
        LyricsProvider.MEGALOBIZ -> fetchMegalobiz(title, artist)
        LyricsProvider.BETTER_LYRICS_PORTATO -> fetchBetterLyricsEndpoints(
            endpoints = listOf(PORTATO_URL),
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            source = LyricsSource.PORTATO,
            label = "Portato"
        )
        LyricsProvider.LRCLIB -> fetchLrcLib(title, artist, durationMs)
        LyricsProvider.GENIUS -> fetchGenius(title, artist)
    }

    private suspend fun fetchBetterLyrics(
        title: String,
        artist: String,
        album: String?,
        durationMs: Long
    ): LyricsData? = fetchBetterLyricsEndpoints(
        endpoints = listOf(BETTER_LYRICS_URL, BETTER_LYRICS_KUGOU_URL),
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        source = LyricsSource.BETTER_LYRICS,
        label = "BetterLyrics"
    )

    private suspend fun fetchBetterLyricsEndpoints(
        endpoints: List<String>,
        title: String,
        artist: String,
        album: String?,
        durationMs: Long,
        source: LyricsSource,
        label: String
    ): LyricsData? = withContext(Dispatchers.IO) {
        val seconds = (durationMs / 1000L).toInt()
        val artistsToTry = artistCandidates(artist)

        for (endpoint in endpoints) {
            for (art in artistsToTry) {
                val url = buildString {
                    append(endpoint)
                    append("?s=").append(encode(title))
                    if (art.isNotBlank()) append("&a=").append(encode(art))
                    if (seconds > 0) append("&d=").append(seconds)
                    if (!album.isNullOrBlank()) append("&al=").append(encode(album))
                }
                val body = httpGet(url, timeoutMs = 8_000) ?: continue
                val content = unwrapWirePayload(body) ?: continue
                val parsed = parseFlexible(content, source, label)
                if (parsed != null && parsed.hasLyrics) return@withContext parsed
            }
        }
        null
    }

    private suspend fun fetchUnison(
        videoId: String?,
        title: String,
        artist: String,
        album: String?,
        durationMs: Long
    ): LyricsData? = withContext(Dispatchers.IO) {
        val seconds = (durationMs / 1000L).toInt()
        val urls = mutableListOf<String>()
        if (!videoId.isNullOrBlank()) {
            urls += "${UNISON_BASE_URL}lyrics?v=${encode(videoId)}"
            urls += "${UNISON_BASE_URL}lyrics/variants/${encode(videoId)}?limit=5"
        }
        for (art in artistCandidates(artist)) {
            if (title.isBlank() || art.isBlank()) continue
            val params = buildString {
                append("song=").append(encode(title))
                append("&artist=").append(encode(art))
                if (!album.isNullOrBlank()) append("&album=").append(encode(album))
                if (seconds > 0) append("&duration=").append(seconds)
            }
            urls += "${UNISON_BASE_URL}lyrics?$params"
            urls += "${UNISON_BASE_URL}lyrics/search?$params&limit=5"
        }

        for (url in urls.distinct()) {
            val body = httpGet(url, timeoutMs = 7_500) ?: continue
            val parsed = parseUnisonResponse(body)
            if (parsed != null && parsed.hasLyrics) return@withContext parsed
        }
        null
    }

    internal fun parseUnisonResponse(raw: String): LyricsData? {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return parseFlexible(raw, LyricsSource.UNISON, "Unison")
        if (root.has("success") && !root.optBoolean("success", true)) return null
        val data = root.opt("data")
        val content = when (data) {
            is JSONObject -> unwrapWirePayload(data.toString())
            is JSONArray -> {
                var found: String? = null
                for (i in 0 until data.length()) {
                    val item = data.optJSONObject(i) ?: continue
                    val candidate = unwrapWirePayload(item.toString())
                    if (!candidate.isNullOrBlank()) {
                        found = candidate
                        break
                    }
                }
                found
            }
            else -> unwrapWirePayload(raw)
        } ?: return null
        return parseFlexible(content, LyricsSource.UNISON, "Unison")
    }

    private suspend fun fetchBiniLyrics(
        title: String,
        artist: String,
        album: String?,
        durationMs: Long
    ): LyricsData? = withContext(Dispatchers.IO) {
        val targetSec = (durationMs / 1000.0)
        for (art in artistCandidates(artist)) {
            if (title.isBlank() || art.isBlank()) continue
            val url = buildString {
                append(BINI_LYRICS_URL)
                append("?track=").append(encode(title))
                append("&artist=").append(encode(art))
                if (!album.isNullOrBlank()) append("&album=").append(encode(album))
                if (durationMs > 0L) append("&duration=").append((durationMs / 1000L).toInt())
            }
            val body = httpGet(
                urlStr = url,
                timeoutMs = 7_000,
                accept = "application/json"
            ) ?: continue
            val obj = runCatching { JSONObject(body) }.getOrNull() ?: continue
            val results = obj.optJSONArray("results") ?: continue
            val matches = (0 until results.length()).mapNotNull { i ->
                val item = results.optJSONObject(i) ?: return@mapNotNull null
                val lyricsUrl = item.optString("lyricsUrl").trim()
                if (!lyricsUrl.startsWith("https://")) return@mapNotNull null
                val timingType = item.optString("timing_type")
                val itemDur = if (item.has("duration") && !item.isNull("duration")) item.optDouble("duration", -1.0) else -1.0
                val delta = if (targetSec > 0.0 && itemDur > 0.0) abs(itemDur - targetSec) else Double.MAX_VALUE
                Triple(lyricsUrl, timingType == "word", delta)
            }.sortedWith(
                compareByDescending<Triple<String, Boolean, Double>> { it.second }
                    .thenBy { it.third }
            )
            for ((lyricsUrl, _, _) in matches) {
                val ttml = httpGet(lyricsUrl, timeoutMs = 7_000, accept = "application/ttml+xml, application/xml, text/xml")
                    ?: continue
                val parsed = parseFlexible(ttml, LyricsSource.BINI_LYRICS, "BiniLyrics")
                if (parsed != null && parsed.hasLyrics) return@withContext parsed
            }
        }
        null
    }

    private suspend fun fetchLyricsPlus(
        title: String,
        artist: String,
        album: String?,
        durationMs: Long
    ): LyricsData? = coroutineScope {
        val hosts = lastGoodLyricsPlusHost.get()
            ?.let { listOf(it) + LYRICS_PLUS_MIRRORS.filterNot { m -> m == it } }
            ?: LYRICS_PLUS_MIRRORS

        val seconds = (durationMs / 1000L).toInt()
        val art = primaryArtist(artist).ifBlank { artist }
        val pending = hosts.map { host ->
            host to async(Dispatchers.IO) {
                val queryParams = buildString {
                    append("?title=").append(encode(title))
                    if (art.isNotBlank()) append("&artist=").append(encode(art))
                    if (seconds > 0) append("&duration=").append(seconds)
                    if (!album.isNullOrBlank()) append("&album=").append(encode(album))
                }
                // Try v1/ttml/get first for full word/syllable/agent TTML
                val ttmlBody = httpGet("$host/v1/ttml/get$queryParams", timeoutMs = 5_500)
                if (!ttmlBody.isNullOrBlank()) {
                    val unwrapped = unwrapWirePayload(ttmlBody) ?: ttmlBody
                    val ttmlParsed = parseFlexible(unwrapped, LyricsSource.LYRICS_PLUS, "LyricsPlus")
                    if (ttmlParsed != null && ttmlParsed.hasLyrics) return@async ttmlParsed
                }
                // Fallback to v2/lyrics/get JSON
                val jsonBody = httpGet("$host/v2/lyrics/get$queryParams", timeoutMs = 5_000)
                    ?: return@async null
                parseLyricsPlusJson(jsonBody)
            }
        }.toMutableList()

        try {
            while (pending.isNotEmpty()) {
                val (host, result) = select {
                    pending.forEach { (h, d) -> d.onAwait { h to it } }
                }
                pending.removeAll { it.first == host }
                if (result != null && result.hasLyrics) {
                    lastGoodLyricsPlusHost.set(host)
                    return@coroutineScope result
                }
            }
            null
        } finally {
            pending.forEach { it.second.cancel() }
        }
    }

    internal fun parseLyricsPlusJson(raw: String): LyricsData? {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val arr = root.optJSONArray("lyrics") ?: return null
        val parsed = mutableListOf<LyricLine>()

        for (i in 0 until arr.length()) {
            val lineObj = arr.optJSONObject(i) ?: continue
            val startTime = lineObj.optLong("time", -1L)
            if (startTime < 0L) continue
            val lineDur = lineObj.optLong("duration", 0L)

            val syllabus = lineObj.optJSONArray("syllabus")
            val words = mutableListOf<LyricWord>()
            if (syllabus != null && syllabus.length() > 0) {
                val currentText = StringBuilder()
                var wordStart = -1L
                var wordEnd = -1L

                for (j in 0 until syllabus.length()) {
                    val syl = syllabus.optJSONObject(j) ?: continue
                    val sText = syl.optString("text")
                    val sTime = syl.optLong("time", -1L)
                    val sDur = syl.optLong("duration", 0L).coerceAtLeast(40L)
                    if (sTime < 0L || sText.isEmpty()) continue

                    val trimmedStart = sText.trimStart()
                    if (trimmedStart.isNotEmpty()) {
                        if (wordStart < 0L) wordStart = sTime
                        currentText.append(trimmedStart)
                        wordEnd = maxOf(wordEnd, sTime + sDur)
                    }
                    val endsWord = sText.endsWith(" ") || j == syllabus.length() - 1
                    if (endsWord && currentText.isNotEmpty()) {
                        val flushed = currentText.toString().trim()
                        if (flushed.isNotEmpty()) {
                            words.add(LyricWord(startMs = wordStart, endMs = maxOf(wordEnd, wordStart + 60L), text = flushed))
                        }
                        currentText.clear()
                        wordStart = -1L
                        wordEnd = -1L
                    }
                }
            }

            if (words.isNotEmpty()) {
                val sorted = words.sortedBy { it.startMs }
                parsed.add(
                    LyricLine(
                        timestampMs = minOf(startTime, sorted.first().startMs),
                        text = sorted.joinToString(" ") { it.text },
                        words = sorted,
                        sungUntilMs = if (lineDur > 0) startTime + lineDur else sorted.last().endMs
                    )
                )
            } else {
                val text = lineObj.optString("text").trim()
                if (text.isNotEmpty()) {
                    parsed.add(
                        LyricLine(
                            timestampMs = startTime,
                            text = text,
                            sungUntilMs = if (lineDur > 0) startTime + lineDur else null
                        )
                    )
                }
            }
        }

        if (parsed.isEmpty()) return null
        return LyricsData(
            syncedLines = parsed.sortedBy { it.timestampMs },
            source = LyricsSource.LYRICS_PLUS,
            providerName = "LyricsPlus"
        )
    }

    private suspend fun fetchLrcRed(
        title: String,
        artist: String,
        durationMs: Long,
        explicitIsrc: String? = null
    ): LyricsData? = withContext(Dispatchers.IO) {
        if (!explicitIsrc.isNullOrBlank() && ISRC_REGEX.matches(explicitIsrc)) {
            val directTtml = httpGet(
                urlStr = "https://lrc.red/s/$explicitIsrc.ttml",
                accept = "application/ttml+xml, application/xml, text/xml"
            )
            if (!directTtml.isNullOrBlank()) {
                val directLines = TtmlParser.parse(directTtml)
                if (directLines.isNotEmpty()) {
                    return@withContext LyricsData(
                        syncedLines = directLines,
                        source = LyricsSource.LRC_RED,
                        providerName = "lrc.red"
                    )
                }
            }
        }

        val wantedArtists = splitArtists(artist)
        val wantedTitle = normalizeUnicode(cleanLrcRedTitle(title))
        if (wantedTitle.isBlank()) return@withContext null

        val queries = listOf(
            "${cleanLrcRedTitle(title)} ${primaryArtist(artist)}".trim(),
            cleanLrcRedTitle(title)
        ).filter { it.isNotBlank() }.distinct()

        val targetSec = durationMs / 1000.0
        for (query in queries) {
            val searchBody = httpGet(
                urlStr = "https://lrc.red/search.json?q=${encode(query)}",
                accept = "application/json"
            ) ?: continue
            val obj = runCatching { JSONObject(searchBody) }.getOrNull() ?: continue
            val hits = obj.optJSONArray("hits") ?: continue

            var bestIsrc: String? = null
            var bestScore = -1
            var bestDiff = Double.MAX_VALUE

            for (i in 0 until hits.length()) {
                val h = hits.optJSONObject(i) ?: continue
                val isrc = h.optString("isrc").uppercase()
                if (!ISRC_REGEX.matches(isrc)) continue
                val hTitle = normalizeUnicode(cleanLrcRedTitle(h.optString("title")))
                val titleScore = when {
                    hTitle.isBlank() -> 0
                    hTitle == wantedTitle -> 2
                    hTitle.contains(wantedTitle) || wantedTitle.contains(hTitle) -> 1
                    else -> 0
                }
                if (titleScore == 0) continue

                val hArtist = h.optString("artist")
                if (wantedArtists.isNotEmpty() && !artistMatches(wantedArtists, hArtist)) continue

                val hasDur = h.has("duration") && !h.isNull("duration")
                val hDur = if (hasDur) h.optDouble("duration", -1.0) else -1.0
                val diff = if (targetSec > 0 && hDur > 0) abs(hDur - targetSec) else 0.0
                if (targetSec > 0 && hDur > 0 && diff > 5.0) continue

                if (titleScore > bestScore || (titleScore == bestScore && diff < bestDiff)) {
                    bestScore = titleScore
                    bestDiff = diff
                    bestIsrc = isrc
                }
            }

            val chosen = bestIsrc ?: continue
            val ttml = httpGet(
                urlStr = "https://lrc.red/s/$chosen.ttml",
                accept = "application/ttml+xml, application/xml, text/xml"
            ) ?: continue
            val lines = TtmlParser.parse(ttml)
            if (lines.isNotEmpty()) {
                return@withContext LyricsData(
                    syncedLines = lines,
                    source = LyricsSource.LRC_RED,
                    providerName = "lrc.red"
                )
            }
        }
        null
    }

    private suspend fun fetchSimpMusic(
        videoId: String?,
        durationMs: Long
    ): LyricsData? = withContext(Dispatchers.IO) {
        val cleanId = videoId?.takeIf { VIDEO_ID_REGEX.matches(it) } ?: return@withContext null
        val body = httpGet(
            urlStr = "https://api-lyrics.simpmusic.org/v1/$cleanId",
            timeoutMs = 7_000,
            userAgent = "SimpMusicLyrics/1.0",
            accept = "application/json"
        ) ?: return@withContext null

        val obj = runCatching { JSONObject(body) }.getOrNull() ?: return@withContext null
        if (!obj.optBoolean("success", false)) return@withContext null
        val data = obj.optJSONArray("data") ?: return@withContext null
        if (data.length() == 0) return@withContext null

        val targetSec = (durationMs / 1000L).toInt()
        val items = (0 until data.length()).mapNotNull { data.optJSONObject(it) }
        val sorted = if (targetSec > 0) {
            items.sortedBy { abs(it.optInt("duration", targetSec) - targetSec) }
        } else items

        for (item in sorted) {
            val synced = item.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
            val plain = item.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
            val candidate = synced ?: plain ?: continue
            val parsed = LrcParser.parse(candidate, LyricsSource.SIMP_MUSIC)
            if (parsed.hasLyrics) return@withContext parsed.copy(providerName = "SimpMusic")
        }
        null
    }

    private suspend fun fetchKuGou(
        title: String,
        artist: String,
        durationMs: Long
    ): LyricsData? = withContext(Dispatchers.IO) {
        val cleanTitle = normalizeKuGouTitle(title)
        if (cleanTitle.isBlank()) return@withContext null
        val cleanArt = normalizeKuGouArtist(primaryArtist(artist).ifBlank { artist })
        val keyword = if (cleanArt.isNotBlank()) "$cleanTitle - $cleanArt" else cleanTitle
        val durationSec = (durationMs / 1000L).toInt().takeIf { it > 0 } ?: -1

        // 1. Song search -> match duration within 8s -> hash lyric lookup
        val songBody = httpGet(
            "https://mobileservice.kugou.com/api/v3/search/song?version=9108&plat=0&pagesize=8&showtype=0&keyword=${encode(keyword)}",
            timeoutMs = 7_000
        )
        val songInfos = runCatching {
            JSONObject(songBody ?: "").optJSONObject("data")?.optJSONArray("info")
        }.getOrNull()

        var bestCandidate: Pair<Long, String>? = null
        if (songInfos != null) {
            for (i in 0 until songInfos.length()) {
                val info = songInfos.optJSONObject(i) ?: continue
                val dur = info.optInt("duration", -1)
                if (durationSec != -1 && dur > 0 && abs(dur - durationSec) > 8) continue
                val hash = info.optString("hash").trim()
                if (hash.isEmpty()) continue
                val lyrSearch = httpGet(
                    "https://lyrics.kugou.com/search?ver=1&man=yes&client=pc&hash=${encode(hash)}",
                    timeoutMs = 6_000
                ) ?: continue
                val cand = runCatching {
                    JSONObject(lyrSearch).optJSONArray("candidates")?.optJSONObject(0)
                }.getOrNull()
                if (cand != null) {
                    val id = cand.optLong("id", -1L)
                    val accessKey = cand.optString("accesskey").trim()
                    if (id > 0 && accessKey.isNotEmpty()) {
                        bestCandidate = id to accessKey
                        break
                    }
                }
            }
        }

        // 2. Keyword lyric search fallback
        if (bestCandidate == null) {
            val lyrUrl = buildString {
                append("https://lyrics.kugou.com/search?ver=1&man=yes&client=pc")
                if (durationSec > 0) append("&duration=").append(durationSec * 1000)
                append("&keyword=").append(encode(keyword))
            }
            val lyrSearch = httpGet(lyrUrl, timeoutMs = 7_000)
            val cand = runCatching {
                JSONObject(lyrSearch ?: "").optJSONArray("candidates")?.optJSONObject(0)
            }.getOrNull()
            if (cand != null) {
                val id = cand.optLong("id", -1L)
                val accessKey = cand.optString("accesskey").trim()
                if (id > 0 && accessKey.isNotEmpty()) {
                    bestCandidate = id to accessKey
                }
            }
        }

        val (id, accessKey) = bestCandidate ?: return@withContext null
        val dlBody = httpGet(
            "https://lyrics.kugou.com/download?fmt=lrc&charset=utf8&client=pc&ver=1&id=$id&accesskey=${encode(accessKey)}",
            timeoutMs = 7_000
        ) ?: return@withContext null
        val contentB64 = runCatching { JSONObject(dlBody).optString("content") }.getOrNull().orEmpty()
        if (contentB64.isBlank()) return@withContext null

        val decoded = decodeBase64Utf8(contentB64) ?: return@withContext null
        val normalized = normalizeKuGouLrc(decoded)
        val parsed = LrcParser.parse(normalized.ifBlank { decoded }, LyricsSource.KUGOU)
        if (parsed.hasLyrics) parsed.copy(providerName = "KuGou") else null
    }

    private suspend fun fetchMegalobiz(
        title: String,
        artist: String
    ): LyricsData? = withContext(Dispatchers.IO) {
        val art = primaryArtist(artist).ifBlank { artist }
        val query = "$art $title".trim()
        if (query.isBlank()) return@withContext null
        val searchHtml = httpGet(
            urlStr = "https://www.megalobiz.com/searchall?qry=${encode(query)}",
            timeoutMs = 7_500,
            userAgent = DESKTOP_UA,
            accept = "text/html,application/xhtml+xml"
        ) ?: return@withContext null
        val pathMatch = MEGALOBIZ_LRC_PATH_REGEX.find(searchHtml)?.groupValues?.getOrNull(1) ?: return@withContext null
        val detailHtml = httpGet(
            urlStr = "https://www.megalobiz.com$pathMatch",
            timeoutMs = 7_500,
            userAgent = DESKTOP_UA,
            accept = "text/html,application/xhtml+xml"
        ) ?: return@withContext null
        val rawSpan = MEGALOBIZ_SPAN_REGEX.find(detailHtml)?.groupValues?.getOrNull(1) ?: return@withContext null
        val cleanedLrc = rawSpan
            .replace("<br>", "\n", ignoreCase = true)
            .replace("<br/>", "\n", ignoreCase = true)
            .replace("<br />", "\n", ignoreCase = true)
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
            .replace("&apos;", "'")
            .replace("&#039;", "'")
            .replace("&quot;", "\"")
            .replace(HTML_TAG_REGEX, "")
            .trim()
        if (cleanedLrc.isBlank()) return@withContext null
        val parsed = LrcParser.parse(cleanedLrc, LyricsSource.MEGALOBIZ)
        if (parsed.hasLyrics) parsed.copy(providerName = "Megalobiz") else null
    }

    private suspend fun fetchLrcLib(
        title: String,
        artist: String,
        durationMs: Long
    ): LyricsData? {
        val res = lrcLibClient.fetchLyrics(title, artist, durationMs) ?: return null
        if (!res.syncedLyrics.isNullOrBlank()) {
            val parsed = LrcParser.parse(res.syncedLyrics, LyricsSource.LRCLIB_SYNCED)
            if (parsed.hasLyrics) return parsed.copy(providerName = "LRCLIB")
        }
        if (!res.plainLyrics.isNullOrBlank()) {
            val parsed = LrcParser.parse(res.plainLyrics, LyricsSource.LRCLIB_PLAIN)
            if (parsed.hasLyrics) return parsed.copy(providerName = "LRCLIB")
        }
        return null
    }

    /**
     * Queries Genius's public multi-search JSON only when not bot-challenged (never bypasses anti-bot/CAPTCHA).
     */
    private suspend fun fetchGenius(
        title: String,
        artist: String
    ): LyricsData? = withContext(Dispatchers.IO) {
        val art = primaryArtist(artist).ifBlank { artist }
        val q = "$title $art".trim()
        if (q.isBlank()) return@withContext null
        val searchBody = httpGet(
            urlStr = "https://genius.com/api/search/multi?per_page=5&q=${encode(q)}",
            timeoutMs = 6_000,
            accept = "application/json"
        ) ?: return@withContext null
        // Abort cleanly if an HTML anti-bot challenge page was returned
        if (!searchBody.trimStart().startsWith("{")) return@withContext null

        val songUrl = runCatching {
            val sections = JSONObject(searchBody).optJSONObject("response")?.optJSONArray("sections") ?: return@runCatching null
            var foundUrl: String? = null
            for (s in 0 until sections.length()) {
                val sec = sections.optJSONObject(s) ?: continue
                if (sec.optString("type") !in setOf("song", "top_hit")) continue
                val hits = sec.optJSONArray("hits") ?: continue
                for (h in 0 until hits.length()) {
                    val result = hits.optJSONObject(h)?.optJSONObject("result") ?: continue
                    val url = result.optString("url")
                    if (url.startsWith("https://genius.com/")) {
                        foundUrl = url
                        break
                    }
                }
                if (foundUrl != null) break
            }
            foundUrl
        }.getOrNull() ?: return@withContext null

        val html = httpGet(songUrl, timeoutMs = 6_000, accept = "text/html") ?: return@withContext null
        val blocks = GENIUS_LYRICS_CONTAINER_REGEX.findAll(html).map { m ->
            m.groupValues[1]
                .replace("<br>", "\n", ignoreCase = true)
                .replace("<br/>", "\n", ignoreCase = true)
                .replace("<br />", "\n", ignoreCase = true)
                .replace(HTML_TAG_REGEX, "")
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#x27;", "'")
                .replace("&#039;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .trim()
        }.filter { it.isNotBlank() }.toList()
        if (blocks.isEmpty()) return@withContext null
        val plain = blocks.joinToString("\n\n").trim()
        if (plain.isBlank()) return@withContext null
        LyricsData(
            plainText = plain,
            source = LyricsSource.GENIUS,
            providerName = "Genius"
        )
    }

    internal fun parseFlexible(content: String, source: LyricsSource, label: String): LyricsData? {
        val unescaped = if (content.contains("&lt;tt", ignoreCase = true)) {
            content.replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")
        } else content

        if (unescaped.contains("<tt", ignoreCase = true) || unescaped.contains("<p ", ignoreCase = true) ||
            unescaped.contains("<tt:", ignoreCase = true)
        ) {
            val ttmlLines = TtmlParser.parse(unescaped)
            if (ttmlLines.isNotEmpty()) {
                return LyricsData(syncedLines = ttmlLines, source = source, providerName = label)
            }
        }

        val qrcLines = parseKaraokeQrc(unescaped)
        if (qrcLines.isNotEmpty()) {
            return LyricsData(syncedLines = qrcLines, source = source, providerName = label)
        }

        val lrcParsed = LrcParser.parse(unescaped, source)
        return if (lrcParsed.hasLyrics) lrcParsed.copy(providerName = label) else null
    }

    internal fun parseKaraokeQrc(raw: String): List<LyricLine> {
        val lineRegex = Regex("""^\[(\d{1,8}),(\d{1,8})](.*)$""")
        val wordRegex = Regex("""([^()]+)\((\d{1,8}),(\d{1,8})(?:,\d+)?\)""")
        val out = mutableListOf<LyricLine>()
        for (rawLine in raw.lineSequence()) {
            val m = lineRegex.matchEntire(rawLine.trim()) ?: continue
            val lStart = m.groupValues[1].toLong()
            val lDur = m.groupValues[2].toLong()
            val body = m.groupValues[3]
            val words = wordRegex.findAll(body).mapNotNull { wm ->
                val text = wm.groupValues[1].trim()
                if (text.isEmpty()) return@mapNotNull null
                val s = wm.groupValues[2].toLong()
                val d = wm.groupValues[3].toLong().coerceAtLeast(40L)
                LyricWord(startMs = s, endMs = s + d, text = text)
            }.toList()
            if (words.isNotEmpty()) {
                out.add(
                    LyricLine(
                        timestampMs = minOf(lStart, words.first().startMs),
                        text = words.joinToString(" ") { it.text },
                        words = words,
                        sungUntilMs = lStart + lDur
                    )
                )
            }
        }
        return out.sortedBy { it.timestampMs }
    }

    internal fun unwrapWirePayload(raw: String, depth: Int = 0): String? {
        if (depth > 3) return null
        val cleaned = raw.replace("\uFEFF", "").trim()
        if (cleaned.isEmpty()) return null
        if (cleaned.startsWith("<") && TTML_ROOT_REGEX.containsMatchIn(cleaned.take(4096))) return cleaned
        val json = runCatching { JSONObject(cleaned) }.getOrNull() ?: return cleaned
        val keys = listOf("ttml", "ttmlContent", "lyrics", "lrc", "syncedLyrics", "plainLyrics", "content", "text", "data", "result", "response")
        for (k in keys) {
            val v = json.opt(k)
            when (v) {
                is String -> if (v.isNotBlank() && v != "null") {
                    val trimmed = v.trim()
                    if (trimmed.startsWith("{")) {
                        unwrapWirePayload(trimmed, depth + 1)?.let { return it }
                    } else {
                        return trimmed
                    }
                }
                is JSONObject -> {
                    val nested = unwrapWirePayload(v.toString(), depth + 1)
                    if (!nested.isNullOrBlank()) return nested
                }
            }
        }
        return null
    }

    internal fun normalizeKuGouLrc(raw: String): String =
        raw.replace("&apos;", "'")
            .lines()
            .filter { it.matches(KUGOU_ACCEPTED_REGEX) }
            .let { lines ->
                var headCutLine = 0
                for (i in minOf(30, lines.lastIndex) downTo 0) {
                    if (lines[i].matches(KUGOU_BANNED_REGEX)) {
                        headCutLine = i + 1
                        break
                    }
                }
                val filteredLines = lines.drop(headCutLine)
                var tailCutLine = 0
                for (i in minOf(maxOf(0, lines.size - 30), lines.lastIndex) downTo 0) {
                    if (lines[lines.lastIndex - i].matches(KUGOU_BANNED_REGEX)) {
                        tailCutLine = i + 1
                        break
                    }
                }
                filteredLines.dropLast(tailCutLine).joinToString("\n")
            }

    private fun decodeBase64Utf8(b64: String): String? = runCatching {
        String(java.util.Base64.getMimeDecoder().decode(b64.trim()), Charsets.UTF_8)
    }.recoverCatching {
        String(java.util.Base64.getDecoder().decode(b64.trim()), Charsets.UTF_8)
    }.getOrNull()

    private fun httpGet(
        urlStr: String,
        timeoutMs: Int = 7_500,
        userAgent: String = "NivakPlayer/1.0 (+https://github.com/Not-Ybhav/Nivak-Music)",
        accept: String = "application/json, text/plain, application/xml, application/ttml+xml, */*"
    ): String? {
        return try {
            val req = Request.Builder()
                .url(urlStr)
                .header("User-Agent", userAgent)
                .header("Accept", accept)
                .build()
            val callClient = if (timeoutMs == 7_500) {
                client
            } else {
                client.newBuilder()
                    .readTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
                    .callTimeout((timeoutMs + 2_000).toLong(), TimeUnit.MILLISECONDS)
                    .build()
            }
            callClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun encode(v: String): String = URLEncoder.encode(v, "UTF-8")

    private fun artistCandidates(artist: String): List<String> {
        val primary = primaryArtist(artist)
        return listOf(artist.trim(), primary).filter { it.isNotBlank() }.distinct().ifEmpty { listOf("") }
    }

    private fun primaryArtist(artist: String): String =
        artist.split(ARTIST_SEP_REGEX).firstOrNull { it.isNotBlank() }?.trim() ?: artist.trim()

    private fun splitArtists(artist: String): List<String> =
        artist.split(ARTIST_SEP_REGEX).map(::normalizeUnicode).filter { it.isNotEmpty() }.distinct()

    private fun artistMatches(wantedArtists: List<String>, candidateArtist: String): Boolean {
        val candidates = splitArtists(candidateArtist)
        val joinedCandidate = normalizeUnicode(candidateArtist)
        return wantedArtists.any { wanted ->
            joinedCandidate.contains(wanted) ||
                candidates.any { c -> c.contains(wanted) || wanted.contains(c) }
        }
    }

    private fun cleanLrcRedTitle(title: String): String =
        title.replace(BRACKET_REGEX, "")
            .replace(FEAT_REGEX, "")
            .substringBefore(" - ")
            .trim()
            .ifEmpty { title.trim() }

    internal fun normalizeUnicode(value: String): String {
        val noLatinAccents = Normalizer.normalize(value, Normalizer.Form.NFKD)
            .replace(LATIN_COMBINING_REGEX, "")
        return Normalizer.normalize(noLatinAccents, Normalizer.Form.NFC)
            .lowercase(Locale.ROOT)
            .replace(NON_WORD_UNICODE_REGEX, "")
    }

    private fun normalizeKuGouTitle(title: String): String =
        title.replace(Regex("""\(.*\)|（.*）|「.*」|『.*』|<.*>|《.*》|〈.*〉|＜.*＞"""), "").trim()

    private fun normalizeKuGouArtist(artist: String): String =
        artist.replace(", ", "、").replace(" & ", "、").replace(".", "")
            .replace("和", "、").replace(Regex("""\(.*\)|（.*）"""), "").trim()

    private fun cleanQuery(raw: String): String = raw
        .replace(NOISE_REGEX, " ")
        .substringBefore(" | ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .ifBlank { raw.trim() }

    companion object {
        private const val BETTER_LYRICS_URL = "https://lyrics-api.boidu.dev/getLyrics"
        private const val BETTER_LYRICS_KUGOU_URL = "https://lyrics-api.boidu.dev/kugou/getLyrics"
        private const val PORTATO_URL = "https://lyrics-api.boidu.dev/qq/getLyrics"
        private const val UNISON_BASE_URL = "https://unison.betterlyrics.org/"
        private const val BINI_LYRICS_URL = "https://lyrics-api.binimum.org/"
        private const val DESKTOP_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"

        private val ISRC_REGEX = Regex("""^[A-Z0-9]{12}$""")
        private val VIDEO_ID_REGEX = Regex("""^[A-Za-z0-9_-]{11}$""")
        private val TTML_ROOT_REGEX = Regex("""<(?:[A-Za-z_][\w.-]*:)?tt(?:\s|>)""", RegexOption.IGNORE_CASE)
        private val BRACKET_REGEX = Regex("""\s*[(\[【][^)\]】]*[)\]】]""")
        private val FEAT_REGEX = Regex("""\s+(?:feat\.?|ft\.?|featuring)\s+.*$""", RegexOption.IGNORE_CASE)
        private val ARTIST_SEP_REGEX = Regex("""\s*(?:,|&|/|\band\b|\bx\b|\bwith\b|\bfeat\.?|\bft\.?)\s*""", RegexOption.IGNORE_CASE)
        private val LATIN_COMBINING_REGEX = Regex("""[\u0300-\u036F]+""")
        private val NON_WORD_UNICODE_REGEX = Regex("""[^\p{L}\p{M}\p{N}]+""")
        private val KUGOU_ACCEPTED_REGEX = Regex("""\[(\d\d):(\d\d)\.(\d{2,3})].*""")
        private val KUGOU_BANNED_REGEX = Regex(""".+].+[:：].+""")
        private val MEGALOBIZ_LRC_PATH_REGEX = Regex("""href=["'](/lrc/maker/download/[^"']+)["']""")
        private val MEGALOBIZ_SPAN_REGEX = Regex("""id=["']lrc_[^"']*_details["'][^>]*>(.*?)</span>""", RegexOption.DOT_MATCHES_ALL)
        private val GENIUS_LYRICS_CONTAINER_REGEX = Regex("""data-lyrics-container="true"[^>]*>(.*?)</div>""", RegexOption.DOT_MATCHES_ALL)
        private val HTML_TAG_REGEX = Regex("""<[^>]+>""")
        private val NOISE_REGEX = Regex(
            """\((?:from|feat\.?|ft\.?|official|lyrical|video|audio|remix|slowed|reverb)[^)]*\)|\[[^]]*]|""" +
                """\b(?:official (?:video|audio|music video)|lyrical|full song|4k video|hd audio)\b""",
            RegexOption.IGNORE_CASE
        )
        private val LYRICS_PLUS_MIRRORS = listOf(
            "https://lyricsplus.binimum.org",
            "https://lyricsplus.prjktla.my.id",
            "https://lyricsplus.prjktla.workers.dev",
            "https://lyricsplus.atomix.one",
            "https://lyricsplus-seven.vercel.app"
        )
    }
}
