package com.nivak.player.data.repository

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import com.nivak.player.data.lyrics.MultiSourceLyricsClient
import com.nivak.player.data.preferences.SettingsDataStore
import com.nivak.player.data.scanner.AudioMetadataParser
import com.nivak.player.domain.lyrics.LrcParser
import com.nivak.player.domain.model.LyricLine
import com.nivak.player.domain.model.LyricWord
import com.nivak.player.domain.model.LyricsData
import com.nivak.player.domain.model.LyricsProvider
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
    private val settingsDataStore: SettingsDataStore,
    private val audioMetadataParser: AudioMetadataParser
) {
    private val cacheDir: File by lazy {
        File(context.cacheDir, "lyrics_cache").apply { mkdirs() }
    }

    suspend fun loadLyrics(song: Song, forceOnlineRefresh: Boolean = false): LyricsData = withContext(Dispatchers.IO) {
        val embeddedRaw = song.embeddedLyrics?.takeIf { it.isNotBlank() } ?: resolveLocalEmbeddedLyrics(song)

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

            // 4. Embedded metadata lyrics (synced immediately, or immediately offline when disconnected)
            if (!embeddedRaw.isNullOrBlank()) {
                val parsed = LrcParser.parse(embeddedRaw, LyricsSource.EMBEDDED)
                if (parsed.isSynced || (parsed.hasLyrics && !isNetworkConnected())) {
                    return@withContext parsed.copy(providerName = "Embedded")
                }
            }
        }

        // 5. Multi-source online fetch (BetterLyrics, LyricsPlus, LrcRed, Portato, LRCLIB)
        val settings = settingsDataStore.settings.first()
        if ((settings.lrclibEnabled && isNetworkConnected()) || forceOnlineRefresh) {
            val remote = runCatching {
                multiSourceClient.fetchBest(
                    title = song.title,
                    artist = song.artist,
                    album = song.album,
                    durationMs = song.durationMs,
                    enabledProviders = settings.enabledLyricsProviders,
                    providerOrder = settings.lyricsProviderOrder,
                    prioritizeWordSync = settings.prioritizeWordSync
                )
            }.getOrNull()
            if (remote != null && remote.hasLyrics) {
                saveCachedJson(song.id, remote)
                return@withContext remote
            }
        }

        // 6. Final fallback to unsynced embedded metadata lyrics
        if (!embeddedRaw.isNullOrBlank()) {
            val parsed = LrcParser.parse(embeddedRaw, LyricsSource.EMBEDDED)
            if (parsed.hasLyrics) return@withContext parsed.copy(providerName = "Embedded")
        }

        LyricsData(source = LyricsSource.NONE)
    }

    private suspend fun resolveLocalEmbeddedLyrics(song: Song): String? {
        val uriStr = song.contentUri
        val isLocal = uriStr.startsWith("content://") || uriStr.startsWith("file://") || song.filePath.isNotBlank()
        if (!isLocal) return null
        val extracted = runCatching {
            audioMetadataParser.extractEmbeddedLyrics(
                context = context,
                contentUri = Uri.parse(uriStr),
                filePath = song.filePath
            )
        }.getOrNull()
        if (!extracted.isNullOrBlank() && song.id > 0L) {
            runCatching { musicRepository.setEmbeddedLyrics(song.id, extracted) }
        }
        return extracted
    }

    private fun isNetworkConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /**
     * Fetches lyrics directly from a user-selected [LyricsProvider] (or auto best match when null)
     * and caches any valid match for subsequent loads.
     */
    suspend fun loadLyricsFromProvider(
        song: Song,
        provider: LyricsProvider?
    ): LyricsData = withContext(Dispatchers.IO) {
        if (provider == null) {
            return@withContext loadLyrics(song, forceOnlineRefresh = true)
        }
        val fetched = runCatching {
            multiSourceClient.fetchFromProviderDirect(
                provider = provider,
                title = song.title,
                artist = song.artist,
                album = song.album,
                durationMs = song.durationMs
            )
        }.getOrNull()
        if (fetched != null && fetched.hasLyrics) {
            saveCachedJson(song.id, fetched)
            return@withContext fetched
        }
        LyricsData(
            source = LyricsSource.NONE,
            providerName = provider.displayName
        )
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
                put("schema", 2)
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
            val schema = root.optInt("schema", 1)
            val source = runCatching { LyricsSource.valueOf(root.optString("source")) }
                .getOrDefault(LyricsSource.NONE)
            val providerName = root.optString("providerName").takeIf { it.isNotBlank() }
            val plain = root.optString("plainText").takeIf { it.isNotBlank() }
            val linesArr = root.optJSONArray("lines") ?: JSONArray()
            val lines = mutableListOf<LyricLine>()
            var hasComplexScript = false
            for (i in 0 until linesArr.length()) {
                val lObj = linesArr.optJSONObject(i) ?: continue
                val lineText = lObj.optString("text")
                if (lineText.any { it.code in 0x0900..0x0DFF }) hasComplexScript = true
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
                        text = lineText,
                        words = words,
                        isGap = lObj.optBoolean("gap", false),
                        sungUntilMs = if (lObj.has("until")) lObj.optLong("until") else null
                    )
                )
            }
            if (schema < 2 && hasComplexScript) return@runCatching null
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
