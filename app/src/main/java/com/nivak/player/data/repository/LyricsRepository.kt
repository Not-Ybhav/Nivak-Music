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
import com.nivak.player.domain.lyrics.TtmlParser
import com.nivak.player.domain.model.LyricAlignment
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
            // 1. User-imported .lrc / .ttml file
            song.customLrcUri?.let { uriStr ->
                val content = readTextFromUri(Uri.parse(uriStr))
                val parsed = parseImportedContent(content, uriStr)
                if (parsed.hasLyrics) return@withContext parsed
            }

            // 2. Sidecar .ttml (preferred) then .lrc next to audio file
            val resolvedFilePath = song.filePath.ifBlank {
                if (song.contentUri.startsWith("file://")) Uri.parse(song.contentUri).path.orEmpty() else ""
            }
            if (resolvedFilePath.isNotBlank()) {
                val base = resolvedFilePath.substringBeforeLast('.')
                val sidecarTtml = File("$base.ttml")
                if (sidecarTtml.exists() && sidecarTtml.canRead()) {
                    val content = runCatching { sidecarTtml.readText(Charsets.UTF_8) }.getOrNull()
                    val ttmlLines = TtmlParser.parse(content)
                    if (ttmlLines.isNotEmpty()) {
                        return@withContext LyricsData(
                            syncedLines = ttmlLines,
                            source = LyricsSource.IMPORTED_TTML,
                            providerName = "Local .ttml"
                        )
                    }
                }
                val sidecarLrc = File("$base.lrc")
                if (sidecarLrc.exists() && sidecarLrc.canRead()) {
                    val content = runCatching { sidecarLrc.readText(Charsets.UTF_8) }.getOrNull()
                    val parsed = LrcParser.parse(content, LyricsSource.SIDECAR_LRC)
                    if (parsed.hasLyrics) return@withContext parsed.copy(providerName = "Local .lrc")
                }
            }

            // 3. Cached multi-source lyrics (JSON v3 preserves agents, x-bg, syllables, translations)
            if (song.id > 0L) {
                readCachedJson(song.id)?.let { return@withContext it }
            }

            // 4. Embedded metadata lyrics (TTML/LRC synced immediately, or offline fallback)
            if (!embeddedRaw.isNullOrBlank()) {
                val parsed = parseEmbeddedOrTtml(embeddedRaw, LyricsSource.EMBEDDED, "Embedded")
                if (parsed.isSynced || (parsed.hasLyrics && !isNetworkConnected())) {
                    return@withContext parsed
                }
            }
        }

        // 5. Multi-source online fetch (prefers TTML -> word sync -> line-synced LRC -> plain)
        val settings = settingsDataStore.settings.first()
        if ((settings.lrclibEnabled && isNetworkConnected()) || forceOnlineRefresh) {
            val resolvedIsrc = song.isrc?.takeIf { it.isNotBlank() } ?: resolveLocalIsrc(song)
            val remote = runCatching {
                multiSourceClient.fetchBest(
                    title = song.title,
                    artist = song.artist,
                    album = song.album,
                    durationMs = song.durationMs,
                    enabledProviders = settings.enabledLyricsProviders,
                    providerOrder = settings.lyricsProviderOrder,
                    prioritizeWordSync = settings.prioritizeWordSync,
                    isrc = resolvedIsrc,
                    videoId = extractYtVideoId(song)
                )
            }.getOrNull()
            if (remote != null && remote.hasLyrics) {
                if (song.id > 0L) saveCachedJson(song.id, remote)
                return@withContext remote
            }
        }

        // 6. Final fallback to unsynced embedded metadata lyrics
        if (!embeddedRaw.isNullOrBlank()) {
            val parsed = parseEmbeddedOrTtml(embeddedRaw, LyricsSource.EMBEDDED, "Embedded")
            if (parsed.hasLyrics) return@withContext parsed
        }

        LyricsData(source = LyricsSource.NONE)
    }

    private fun parseEmbeddedOrTtml(raw: String, fallbackSource: LyricsSource, label: String): LyricsData {
        if (raw.contains("<tt", ignoreCase = true) || raw.contains("<p ", ignoreCase = true)) {
            val ttmlLines = TtmlParser.parse(raw)
            if (ttmlLines.isNotEmpty()) {
                return LyricsData(syncedLines = ttmlLines, source = fallbackSource, providerName = label)
            }
        }
        return LrcParser.parse(raw, fallbackSource).copy(providerName = label)
    }

    internal fun parseImportedContent(content: String?, uriHint: String = ""): LyricsData {
        if (content.isNullOrBlank()) return LyricsData(source = LyricsSource.NONE)
        val looksLikeTtml = uriHint.contains(".ttml", ignoreCase = true) ||
            uriHint.contains(".xml", ignoreCase = true) ||
            content.contains("<tt", ignoreCase = true) ||
            (content.contains("<p ", ignoreCase = true) && content.contains("</p>", ignoreCase = true))
        if (looksLikeTtml) {
            val ttmlLines = TtmlParser.parse(content)
            if (ttmlLines.isNotEmpty()) {
                return LyricsData(
                    syncedLines = ttmlLines,
                    source = LyricsSource.IMPORTED_TTML,
                    providerName = "Imported .ttml"
                )
            }
        }
        return LrcParser.parse(content, LyricsSource.IMPORTED_LRC).copy(providerName = "Imported .lrc")
    }

    private fun resolveLocalIsrc(song: Song): String? {
        val uriStr = song.contentUri
        val isLocal = uriStr.startsWith("content://") || uriStr.startsWith("file://") || song.filePath.isNotBlank()
        if (!isLocal) return null
        val path = song.filePath.ifBlank {
            if (uriStr.startsWith("file://")) Uri.parse(uriStr).path.orEmpty() else ""
        }
        return audioMetadataParser.extractIsrc(context, Uri.parse(uriStr), path)
    }

    private suspend fun resolveLocalEmbeddedLyrics(song: Song): String? {
        val uriStr = song.contentUri
        val isLocal = uriStr.startsWith("content://") || uriStr.startsWith("file://") || song.filePath.isNotBlank()
        if (!isLocal) return null
        val resolvedPath = song.filePath.ifBlank {
            if (uriStr.startsWith("file://")) Uri.parse(uriStr).path.orEmpty() else ""
        }
        val extracted = runCatching {
            audioMetadataParser.extractEmbeddedLyrics(
                context = context,
                contentUri = Uri.parse(uriStr),
                filePath = resolvedPath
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
        val resolvedIsrc = song.isrc?.takeIf { it.isNotBlank() } ?: resolveLocalIsrc(song)
        val fetched = runCatching {
            multiSourceClient.fetchFromProviderDirect(
                provider = provider,
                title = song.title,
                artist = song.artist,
                album = song.album,
                durationMs = song.durationMs,
                isrc = resolvedIsrc,
                videoId = extractYtVideoId(song)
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
        val parsed = parseImportedContent(content, lrcUri.toString())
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
            fun encodeWordArray(words: List<LyricWord>): JSONArray {
                val arr = JSONArray()
                for (w in words) {
                    arr.put(JSONObject().apply {
                        put("s", w.startMs)
                        put("e", w.endMs)
                        put("t", w.text)
                        if (w.isPart) put("p", true)
                    })
                }
                return arr
            }

            val root = JSONObject().apply {
                put("schema", 3)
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
                        line.agentId?.let { put("agent", it) }
                        line.agentType?.let { put("agentType", it) }
                        if (line.alignment != LyricAlignment.LEFT) put("align", line.alignment.name)
                        if (line.isParagraphStart) put("para", true)
                        line.backgroundText?.let { put("bgText", it) }
                        line.translation?.let { put("tr", it) }
                        line.backgroundTranslation?.let { put("bgTr", it) }
                        if (line.words.isNotEmpty()) put("words", encodeWordArray(line.words))
                        if (line.syllables.isNotEmpty()) put("syl", encodeWordArray(line.syllables))
                        if (line.backgroundWords.isNotEmpty()) put("bgWords", encodeWordArray(line.backgroundWords))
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
        fun decodeWordArray(arr: JSONArray?): List<LyricWord> {
            if (arr == null) return emptyList()
            val out = mutableListOf<LyricWord>()
            for (j in 0 until arr.length()) {
                val wObj = arr.optJSONObject(j) ?: continue
                out.add(
                    LyricWord(
                        startMs = wObj.optLong("s"),
                        endMs = wObj.optLong("e"),
                        text = wObj.optString("t"),
                        isPart = wObj.optBoolean("p", false)
                    )
                )
            }
            return out
        }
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
                val words = decodeWordArray(lObj.optJSONArray("words"))
                val syl = decodeWordArray(lObj.optJSONArray("syl"))
                val bgWords = decodeWordArray(lObj.optJSONArray("bgWords"))
                val align = runCatching { LyricAlignment.valueOf(lObj.optString("align")) }
                    .getOrDefault(LyricAlignment.LEFT)
                lines.add(
                    LyricLine(
                        timestampMs = lObj.optLong("ts"),
                        text = lineText,
                        words = words,
                        syllables = syl,
                        isGap = lObj.optBoolean("gap", false),
                        sungUntilMs = if (lObj.has("until")) lObj.optLong("until") else null,
                        agentId = lObj.optString("agent").takeIf { it.isNotBlank() },
                        agentType = lObj.optString("agentType").takeIf { it.isNotBlank() },
                        alignment = align,
                        backgroundWords = bgWords,
                        backgroundText = lObj.optString("bgText").takeIf { it.isNotBlank() },
                        translation = lObj.optString("tr").takeIf { it.isNotBlank() },
                        backgroundTranslation = lObj.optString("bgTr").takeIf { it.isNotBlank() },
                        isParagraphStart = lObj.optBoolean("para", false)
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

    private fun extractYtVideoId(song: Song): String? {
        val candidates = listOf(song.contentUri, song.filePath, song.folderPath)
        for (raw in candidates) {
            val cleaned = when {
                raw.startsWith("ytmusic://") -> raw.removePrefix("ytmusic://")
                raw.startsWith("nivak-stream://ytmusic/") -> raw.removePrefix("nivak-stream://ytmusic/")
                else -> continue
            }.trim().substringBefore('?')
            if (VIDEO_ID_REGEX.matches(cleaned)) return cleaned
        }
        return null
    }

    private fun readTextFromUri(uri: Uri): String? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            }
        }.getOrNull()
    }

    companion object {
        private val VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
    }
}
