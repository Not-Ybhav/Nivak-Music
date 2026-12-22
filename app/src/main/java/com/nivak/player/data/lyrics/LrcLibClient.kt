package com.nivak.player.data.lyrics

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

data class LrcLibResult(
    val syncedLyrics: String? = null,
    val plainLyrics: String? = null
)

/**
 * Fetches synced (including Enhanced A2 word-by-word) and plain lyrics from LRCLIB
 * (https://lrclib.net) using built-in HttpURLConnection + org.json (zero extra dependencies).
 * Inspired by Obsidian Music's LrcLib fetcher with title-noise cleaning and closest-duration fallback.
 */
@Singleton
class LrcLibClient @Inject constructor() {

    suspend fun fetchLyrics(
        title: String,
        artist: String,
        durationMs: Long
    ): LrcLibResult? = withContext(Dispatchers.IO) {
        val cleanTitle = cleanQuery(title)
        val cleanArtist = if (artist.equals("Unknown Artist", ignoreCase = true)) "" else cleanQuery(artist)
        val seconds = (durationMs / 1000L).toInt().coerceAtLeast(0)

        // 1. Try exact match first
        val exact = if (cleanArtist.isNotEmpty() && seconds > 0) {
            runCatching { exactMatch(cleanTitle, cleanArtist, seconds) }.getOrNull()
        } else null
        if (exact != null && (!exact.syncedLyrics.isNullOrBlank() || !exact.plainLyrics.isNullOrBlank())) {
            return@withContext exact
        }

        // 2. Fallback to fuzzy search selecting closest duration hit (preferring synced lyrics)
        runCatching { searchBestHit(cleanTitle, cleanArtist, seconds) }.getOrNull()
    }

    private fun exactMatch(title: String, artist: String, seconds: Int): LrcLibResult? {
        val qTitle = encode(title)
        val qArtist = encode(artist)
        val url = "$BASE_URL/get?track_name=$qTitle&artist_name=$qArtist&duration=$seconds"
        val body = httpGet(url) ?: return null
        val obj = JSONObject(body)
        return LrcLibResult(
            syncedLyrics = obj.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" },
            plainLyrics = obj.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
        )
    }

    private fun searchBestHit(title: String, artist: String, seconds: Int): LrcLibResult? {
        val params = buildString {
            append("track_name=").append(encode(title))
            if (artist.isNotBlank()) append("&artist_name=").append(encode(artist))
        }
        val url = "$BASE_URL/search?$params"
        val body = httpGet(url) ?: return null
        val array = JSONArray(body)
        if (array.length() == 0) return null

        val hits = (0 until array.length()).mapNotNull { i -> array.optJSONObject(i) }

        val bestSynced = hits
            .filter {
                val s = it.optString("syncedLyrics")
                s.isNotBlank() && s != "null"
            }
            .minByOrNull { abs(it.optDouble("duration", seconds.toDouble()) - seconds) }

        if (bestSynced != null) {
            return LrcLibResult(
                syncedLyrics = bestSynced.optString("syncedLyrics"),
                plainLyrics = bestSynced.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
            )
        }

        val bestPlain = hits
            .filter {
                val p = it.optString("plainLyrics")
                p.isNotBlank() && p != "null"
            }
            .minByOrNull { abs(it.optDouble("duration", seconds.toDouble()) - seconds) }

        return bestPlain?.let {
            LrcLibResult(plainLyrics = it.optString("plainLyrics"))
        }
    }

    private fun httpGet(urlStr: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 7_000
                setRequestProperty("User-Agent", "NivakPlayer/1.0 (https://github.com/nivak)")
                setRequestProperty("Accept", "application/json")
            }
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun cleanQuery(raw: String): String {
        return raw
            .replace(NOISE_REGEX, " ")
            .substringBefore(" | ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifBlank { raw.trim() }
    }

    companion object {
        private const val BASE_URL = "https://lrclib.net/api"
        private val NOISE_REGEX = Regex(
            """\((?:from|feat\.?|ft\.?|official|lyrical|video|audio|remix|slowed|reverb)[^)]*\)|\[[^]]*]|""" +
                """\b(?:official (?:video|audio|music video)|lyrical|full song|4k video|hd audio)\b""",
            RegexOption.IGNORE_CASE
        )
    }
}
