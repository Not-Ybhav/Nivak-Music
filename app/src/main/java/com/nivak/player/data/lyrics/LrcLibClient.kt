package com.nivak.player.data.lyrics

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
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

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    suspend fun fetchLyrics(
        title: String,
        artist: String,
        durationMs: Long
    ): LrcLibResult? = withContext(Dispatchers.IO) {
        val cleanTitle = cleanQuery(title)
        val cleanArtist = if (artist.equals("Unknown Artist", ignoreCase = true)) "" else cleanQuery(artist)
        val primary = primaryArtist(cleanArtist)
        val seconds = (durationMs / 1000L).toInt().coerceAtLeast(0)

        // 1. Exact match with full cleaned artist, then primary artist fallback
        val artistsToTry = listOf(cleanArtist, primary).filter { it.isNotBlank() }.distinct()
        for (art in artistsToTry) {
            if (seconds > 0) {
                val exact = runCatching { exactMatch(cleanTitle, art, seconds) }.getOrNull()
                if (exact != null && (!exact.syncedLyrics.isNullOrBlank() || !exact.plainLyrics.isNullOrBlank())) {
                    return@withContext exact
                }
            }
        }

        // 2. Fuzzy search with primary artist first, then title-only fallback
        for (art in artistsToTry + "") {
            val hit = runCatching { searchBestHit(cleanTitle, art, seconds) }.getOrNull()
            if (hit != null && (!hit.syncedLyrics.isNullOrBlank() || !hit.plainLyrics.isNullOrBlank())) {
                return@withContext hit
            }
        }
        null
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
        return try {
            val req = Request.Builder()
                .url(urlStr)
                .header("User-Agent", "NivakPlayer/1.0 (https://github.com/Not-Ybhav/Nivak-Music)")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun primaryArtist(artist: String): String =
        artist.split(ARTIST_SEP_REGEX).firstOrNull { it.isNotBlank() }?.trim().orEmpty()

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
        private val ARTIST_SEP_REGEX = Regex("""\s*(?:,|&|/|\band\b|\bx\b|\bwith\b|\bfeat\.?|\bft\.?)\s*""", RegexOption.IGNORE_CASE)
        private val NOISE_REGEX = Regex(
            """\((?:from|feat\.?|ft\.?|official|lyrical|video|audio|remix|slowed|reverb)[^)]*\)|\[[^]]*]|""" +
                """\b(?:official (?:video|audio|music video)|lyrical|full song|4k video|hd audio)\b""",
            RegexOption.IGNORE_CASE
        )
    }
}
