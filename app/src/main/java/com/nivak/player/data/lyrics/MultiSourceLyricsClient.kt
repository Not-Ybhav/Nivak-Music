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
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/**
 * Multi-provider word-by-word synced lyrics engine modeled directly after Obsidian Music:
 *  - BetterLyrics (TTML/LRC syllable sync)
 *  - LyricsPlus (6-mirror race, millisecond syllable JSON)
 *  - LrcRed (ISRC-based TTML syllable sync)
 *  - BetterLyrics Portato (QQ Music karaoke word sync)
 *  - LRCLIB (community synced & plain fallback)
 */
@Singleton
class MultiSourceLyricsClient @Inject constructor(
    private val lrcLibClient: LrcLibClient
) {
    private val lastGoodLyricsPlusHost = AtomicReference<String?>(null)

    suspend fun fetchBest(
        title: String,
        artist: String,
        album: String?,
        durationMs: Long,
        enabledProviders: Set<String>,
        providerOrder: List<String>,
        prioritizeWordSync: Boolean
    ): LyricsData? = coroutineScope {
        val cleanTitle = cleanQuery(title)
        val cleanArtist = if (artist.equals("Unknown Artist", ignoreCase = true)) "" else cleanQuery(artist)
        val cleanAlbum = album?.takeIf { it.isNotBlank() && !it.equals("Unknown Album", ignoreCase = true) }

        val ordered = (providerOrder + LyricsProvider.defaultOrder.map { it.name })
            .distinct()
            .mapNotNull { name -> runCatching { LyricsProvider.valueOf(name) }.getOrNull() }
            .filter { it.name in enabledProviders }

        if (ordered.isEmpty()) return@coroutineScope null

        val jobs: List<Pair<LyricsProvider, Deferred<LyricsData?>>> = ordered.map { provider ->
            provider to async(Dispatchers.IO) {
                runCatching {
                    fetchFromProvider(provider, cleanTitle, cleanArtist, cleanAlbum, durationMs)
                }.getOrNull()
            }
        }

        try {
            var bestSyncedFallback: LyricsData? = null
            var bestPlainFallback: LyricsData? = null

            for ((_, deferred) in jobs) {
                val res = runCatching { deferred.await() }.getOrNull() ?: continue
                if (!res.hasLyrics) continue

                if (res.hasWordSync) {
                    // Genuine word-by-word syllable sync wins immediately!
                    return@coroutineScope res
                }
                if (res.isSynced) {
                    if (!prioritizeWordSync) return@coroutineScope res
                    if (bestSyncedFallback == null) bestSyncedFallback = res
                } else if (bestPlainFallback == null) {
                    bestPlainFallback = res
                }
            }
            bestSyncedFallback ?: bestPlainFallback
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
        durationMs: Long
    ): LyricsData? = runCatching {
        val cleanTitle = cleanQuery(title)
        val cleanArtist = if (artist.equals("Unknown Artist", ignoreCase = true)) "" else cleanQuery(artist)
        val cleanAlbum = album?.takeIf { it.isNotBlank() && !it.equals("Unknown Album", ignoreCase = true) }
        fetchFromProvider(provider, cleanTitle, cleanArtist, cleanAlbum, durationMs)
    }.getOrNull()

    private suspend fun fetchFromProvider(
        provider: LyricsProvider,
        title: String,
        artist: String,
        album: String?,
        durationMs: Long
    ): LyricsData? = when (provider) {
        LyricsProvider.BETTER_LYRICS -> fetchBetterLyrics(BETTER_LYRICS_URL, title, artist, album, durationMs, LyricsSource.BETTER_LYRICS, "BetterLyrics")
        LyricsProvider.BETTER_LYRICS_PORTATO -> fetchBetterLyrics(PORTATO_URL, title, artist, album, durationMs, LyricsSource.PORTATO, "Portato")
        LyricsProvider.LYRICS_PLUS -> fetchLyricsPlus(title, artist, album, durationMs)
        LyricsProvider.LRC_RED -> fetchLrcRed(title, artist, durationMs)
        LyricsProvider.LRCLIB -> fetchLrcLib(title, artist, durationMs)
    }

    private suspend fun fetchBetterLyrics(
        endpoint: String,
        title: String,
        artist: String,
        album: String?,
        durationMs: Long,
        source: LyricsSource,
        label: String
    ): LyricsData? = withContext(Dispatchers.IO) {
        val seconds = (durationMs / 1000L).toInt()
        val url = buildString {
            append(endpoint)
            append("?s=").append(encode(title))
            if (artist.isNotBlank()) append("&a=").append(encode(artist))
            if (seconds > 0) append("&d=").append(seconds)
            if (!album.isNullOrBlank()) append("&al=").append(encode(album))
        }
        val body = httpGet(url) ?: return@withContext null
        val content = unwrapWirePayload(body) ?: return@withContext null
        parseFlexible(content, source, label)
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
        val pending = hosts.map { host ->
            host to async(Dispatchers.IO) {
                val url = buildString {
                    append(host).append("/v2/lyrics/get")
                    append("?title=").append(encode(title))
                    if (artist.isNotBlank()) append("&artist=").append(encode(artist))
                    if (seconds > 0) append("&duration=").append(seconds)
                    if (!album.isNullOrBlank()) append("&album=").append(encode(album))
                }
                val body = httpGet(url, timeoutMs = 4_500) ?: return@async null
                parseLyricsPlusJson(body)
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

    private fun parseLyricsPlusJson(raw: String): LyricsData? {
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
                // Merge consecutive syllables that don't end with space into words cleanly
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
                    // If syllable ends with whitespace or is last, flush word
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
                        sungUntilMs = (if (lineDur > 0) startTime + lineDur else sorted.last().endMs)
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
        durationMs: Long
    ): LyricsData? = withContext(Dispatchers.IO) {
        val q = encode("$title $artist".trim())
        val searchBody = httpGet("https://lrc.red/search.json?q=$q") ?: return@withContext null
        val obj = runCatching { JSONObject(searchBody) }.getOrNull() ?: return@withContext null
        val hits = obj.optJSONArray("hits") ?: return@withContext null
        val targetSec = durationMs / 1000.0
        val normTitle = normalizeSimple(title)

        var bestIsrc: String? = null
        var bestDiff = 3.5

        for (i in 0 until hits.length()) {
            val h = hits.optJSONObject(i) ?: continue
            val isrc = h.optString("isrc").uppercase()
            if (!ISRC_REGEX.matches(isrc)) continue
            val hTitle = normalizeSimple(h.optString("title"))
            if (hTitle != normTitle && !hTitle.contains(normTitle) && !normTitle.contains(hTitle)) continue
            val hDur = h.optDouble("duration", targetSec)
            val diff = abs(hDur - targetSec)
            if (diff <= bestDiff) {
                bestDiff = diff
                bestIsrc = isrc
            }
        }

        val isrc = bestIsrc ?: return@withContext null
        val ttml = httpGet("https://lrc.red/s/$isrc.ttml") ?: return@withContext null
        val lines = TtmlParser.parse(ttml)
        if (lines.isEmpty()) return@withContext null
        LyricsData(
            syncedLines = lines,
            source = LyricsSource.LRC_RED,
            providerName = "LrcRed"
        )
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

    private fun parseFlexible(content: String, source: LyricsSource, label: String): LyricsData? {
        val unescaped = if (content.contains("&lt;tt", ignoreCase = true)) {
            content.replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")
        } else content

        if (unescaped.contains("<tt", ignoreCase = true) || unescaped.contains("<p ", ignoreCase = true)) {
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

    private fun parseKaraokeQrc(raw: String): List<LyricLine> {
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

    private fun unwrapWirePayload(raw: String): String? {
        val cleaned = raw.replace("\uFEFF", "").trim()
        if (cleaned.isEmpty()) return null
        if (cleaned.startsWith("<")) return cleaned
        val json = runCatching { JSONObject(cleaned) }.getOrNull() ?: return cleaned
        val keys = listOf("ttml", "ttmlContent", "lyrics", "lrc", "syncedLyrics", "plainLyrics", "content", "text", "data")
        for (k in keys) {
            val v = json.opt(k)
            if (v is String && v.isNotBlank() && v != "null") return v.trim()
            if (v is JSONObject) {
                val nested = unwrapWirePayload(v.toString())
                if (!nested.isNullOrBlank()) return nested
            }
        }
        return null
    }

    private fun httpGet(urlStr: String, timeoutMs: Int = 6_000): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("User-Agent", "NivakPlayer/1.0")
                setRequestProperty("Accept", "application/json, text/plain, application/xml, */*")
            }
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun encode(v: String): String = URLEncoder.encode(v, "UTF-8")

    private fun cleanQuery(raw: String): String = raw
        .replace(NOISE_REGEX, " ")
        .substringBefore(" | ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .ifBlank { raw.trim() }

    private fun normalizeSimple(s: String): String = s.lowercase()
        .replace(Regex("""\(feat\..*?\)|\(ft\..*?\)|\[.*?]"""), "")
        .replace(Regex("""[^a-z0-9]"""), "")

    companion object {
        private const val BETTER_LYRICS_URL = "https://lyrics-api.boidu.dev/getLyrics"
        private const val PORTATO_URL = "https://lyrics-api.boidu.dev/qq/getLyrics"
        private val ISRC_REGEX = Regex("""^[A-Z]{2}[A-Z0-9]{3}\d{7}$""")
        private val NOISE_REGEX = Regex(
            """\((?:from|feat\.?|ft\.?|official|lyrical|video|audio|remix|slowed|reverb)[^)]*\)|\[[^]]*]|""" +
                """\b(?:official (?:video|audio|music video)|lyrical|full song|4k video|hd audio)\b""",
            RegexOption.IGNORE_CASE
        )
        private val LYRICS_PLUS_MIRRORS = listOf(
            "https://lyricsplus.prjktla.my.id",
            "https://lyricsplus.atomix.one",
            "https://lyricsplus.binimum.org",
            "https://lyricsplus.prjktla.workers.dev",
            "https://lyricsplus-seven.vercel.app",
            "https://lyrics-plus-backend.vercel.app"
        )
    }
}
