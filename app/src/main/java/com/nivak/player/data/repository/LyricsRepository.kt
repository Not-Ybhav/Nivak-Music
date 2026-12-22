package com.nivak.player.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.nivak.player.data.lyrics.MultiSourceLyricsClient
import com.nivak.player.data.preferences.SettingsDataStore
import com.nivak.player.domain.lyrics.LrcParser
import com.nivak.player.domain.model.LyricLine
import com.nivak.player.domain.model.LyricWord
import com.nivak.player.domain.model.LyricsData
import com.nivak.player.domain.model.LyricsSource
import com.nivak.player.domain.model.Song
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LyricsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val musicRepository: MusicRepository,
    private val multiSourceClient: MultiSourceLyricsClient,
    private val settingsDataStore: SettingsDataStore
) {
    private val cacheDir: File by lazy {
        File(context.cacheDir, "lyrics_cache").apply { mkdirs() }
    }

    suspend fun loadLyrics(song: Song, forceOnlineRefresh: Boolean = false): LyricsData = withContext(Dispatchers.IO) {
        if (!forceOnlineRefresh) {
            // 1. User-imported .lrc file
            song.customLrcUri?.let { uriStr ->
                val content = readTextFromUri(Uri.parse(uriStr))
                val parsed = LrcParser.parse(content, LyricsSource.IMPORTED_LRC)
                if (parsed.hasLyrics) return@withContext parsed.copy(providerName = "Imported .lrc")
            }

            // 2. Sidecar .lrc next to audio file
            if (song.filePath.isNotBlank()) {
                val sidecar = File(song.filePath.substringBeforeLast('.') + ".lrc")
                if (sidecar.exists() && sidecar.canRead()) {
                    val content = runCatching { sidecar.readText(Charsets.UTF_8) }.getOrNull()
                    val parsed = LrcParser.parse(content, LyricsSource.SIDECAR_LRC)
                    if (parsed.hasLyrics) return@withContext parsed.copy(providerName = "Local .lrc")
                }
            }

            // 3. Cached multi-source lyrics (JSON preserves exact word-by-word timestamps offline!)
            readCachedJson(song.id)?.let { return@withContext it }

            // 4. Synced embedded lyrics
            if (!song.embeddedLyrics.isNullOrBlank()) {
                val parsed = LrcParser.parse(song.embeddedLyrics, LyricsSource.EMBEDDED)
                if (parsed.isSynced) return@withContext parsed.copy(providerName = "Embedded")
            }
        }

        // 5. Multi-source online fetch (BetterLyrics, LyricsPlus, LrcRed, Portato, LRCLIB)
        val settings = settingsDataStore.settings.first()
        if (settings.lrclibEnabled || forceOnlineRefresh) {
            val remote = multiSourceClient.fetchBest(
                title = song.title,
                artist = song.artist,
                album = song.album,
                durationMs = song.durationMs,
                enabledProviders = settings.enabledLyricsProviders,
                providerOrder = settings.lyricsProviderOrder,
                prioritizeWordSync = settings.prioritizeWordSync
            )
            if (remote != null && remote.hasLyrics) {
                saveCachedJson(song.id, remote)
                return@withContext remote
            }
        }

        // 6. Final fallback to unsynced embedded lyrics
        if (!song.embeddedLyrics.isNullOrBlank()) {
            val parsed = LrcParser.parse(song.embeddedLyrics, LyricsSource.EMBEDDED)
            if (parsed.hasLyrics) return@withContext parsed.copy(providerName = "Embedded")
        }

        LyricsData(source = LyricsSource.NONE)
    }

    suspend fun importLrcFile(songId: Long, lrcUri: Uri): LyricsData = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                lrcUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val content = readTextFromUri(lrcUri)
        val parsed = LrcParser.parse(content, LyricsSource.IMPORTED_LRC).copy(providerName = "Imported .lrc")
        if (parsed.hasLyrics) {
            musicRepository.setCustomLrcUri(songId, lrcUri.toString())
        }
        parsed
    }

    suspend fun clearLyricsCache(): Int = withContext(Dispatchers.IO) {
        val files = cacheDir.listFiles().orEmpty()
        var deleted = 0
        files.forEach { if (it.delete()) deleted++ }
        deleted
    }

    private fun saveCachedJson(songId: Long, data: LyricsData) {
        runCatching {
            val root = JSONObject().apply {
                put("source", data.source.name)
                put("providerName", data.providerName ?: "")
                if (!data.plainText.isNullOrBlank()) put("plainText", data.plainText)
                val linesArr = JSONArray()
                for (line in data.syncedLines) {
                    val lObj = JSONObject().apply {
                        put("ts", line.timestampMs)
                        put("text", line.text)
                        put("gap", line.isGap)
                        line.sungUntilMs?.let { put("until", it) }
                        if (line.words.isNotEmpty()) {
                            val wArr = JSONArray()
                            for (w in line.words) {
                                wArr.put(JSONObject().apply {
                                    put("s", w.startMs)
                                    put("e", w.endMs)
                                    put("t", w.text)
                                })
                            }
                            put("words", wArr)
                        }
                    }
                    linesArr.put(lObj)
                }
                put("lines", linesArr)
            }
            File(cacheDir, "$songId.v2.json").writeText(root.toString(), Charsets.UTF_8)
        }
    }

    private fun readCachedJson(songId: Long): LyricsData? {
        val file = File(cacheDir, "$songId.v2.json")
        if (!file.exists()) return null
        return runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val source = runCatching { LyricsSource.valueOf(root.optString("source")) }
                .getOrDefault(LyricsSource.NONE)
            val providerName = root.optString("providerName").takeIf { it.isNotBlank() }
            val plain = root.optString("plainText").takeIf { it.isNotBlank() }
            val linesArr = root.optJSONArray("lines") ?: JSONArray()
            val lines = mutableListOf<LyricLine>()
            for (i in 0 until linesArr.length()) {
                val lObj = linesArr.optJSONObject(i) ?: continue
                val wArr = lObj.optJSONArray("words")
                val words = mutableListOf<LyricWord>()
                if (wArr != null) {
                    for (j in 0 until wArr.length()) {
                        val wObj = wArr.optJSONObject(j) ?: continue
                        words.add(
                            LyricWord(
                                startMs = wObj.optLong("s"),
                                endMs = wObj.optLong("e"),
                                text = wObj.optString("t")
                            )
                        )
                    }
                }
                lines.add(
                    LyricLine(
                        timestampMs = lObj.optLong("ts"),
                        text = lObj.optString("text"),
                        words = words,
                        isGap = lObj.optBoolean("gap", false),
                        sungUntilMs = if (lObj.has("until")) lObj.optLong("until") else null
                    )
                )
            }
            LyricsData(
                syncedLines = lines,
                plainText = plain,
                source = source,
                providerName = providerName
            ).takeIf { it.hasLyrics }
        }.getOrNull()
    }

    private fun readTextFromUri(uri: Uri): String? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            }
        }.getOrNull()
    }
}
