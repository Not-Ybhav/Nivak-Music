package com.nivak.player.data.addons

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.nivak.player.data.local.dao.SongDao
import com.nivak.player.data.preferences.SettingsDataStore
import com.nivak.player.data.repository.MusicRepository
import com.nivak.player.data.repository.PlaylistRepository
import com.nivak.player.domain.model.DownloadQualityOption
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bulletproof audio downloader for BitChord HTTP addons:
 *  - Sniffs actual opening bytes (`fLaC`, `ftyp`, `ID3`/MPEG, `RIFF..WAVE`, `OggS`, `WebM`,
 *    `ADTS`, `#EXTM3U`, `<MPD`) just like BitChord's `Downloader.sniff()` so mislabelled manifests
 *    never produce broken `.flac` files.
 *  - Handles cross-protocol HTTP <-> HTTPS redirects cleanly up to 6 hops.
 *  - Downloads progressive files directly AND supports unencrypted HLS / single-rep DASH segment
 *    concatenation (pure Kotlin, refuses DRM/ContentProtection honestly).
 *  - Fixes SAF `DocumentFile.createFile()` double-extension bugs & MediaStore collisions.
 *  - Embeds cover art, metadata, and word-synced lyrics via [AudioMetadataTagger] + writes sidecar
 *    `.lrc` + rescans library so tracks immediately appear under **Library → Artists**.
 */
@Singleton
class AddonDownloadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val addonClient: AddonClient,
    private val addonRepository: AddonRepository,
    private val audioMetadataTagger: AudioMetadataTagger,
    private val settingsDataStore: SettingsDataStore,
    private val musicRepository: MusicRepository,
    private val playlistRepository: PlaylistRepository,
    private val songDao: SongDao
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val semaphore = Semaphore(2)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _tasks = MutableStateFlow<List<AddonDownloadTask>>(emptyList())
    val tasks: StateFlow<List<AddonDownloadTask>> = _tasks.asStateFlow()

    fun enqueueTrack(track: AddonSearchTrack, targetPlaylistId: Long? = null) {
        val songKey = BitChordParser.encodeSongRef(track.addonId, track.trackId)
        val existing = _tasks.value.firstOrNull {
            it.songKey == songKey && (it.status == AddonDownloadStatus.QUEUED || it.status == AddonDownloadStatus.DOWNLOADING)
        }
        if (existing != null) return

        val task = AddonDownloadTask(
            id = UUID.randomUUID().toString(),
            songKey = songKey,
            addonId = track.addonId,
            addonName = track.addonName,
            title = track.title,
            artist = track.artist,
            album = track.album,
            artworkUrl = track.artworkUrl,
            durationMs = track.durationMs,
            trackId = track.trackId,
            formatLabel = track.qualityBadge.ifBlank { "Highest Quality" }
        )
        _tasks.update { listOf(task) + it }
        launchTask(task, track, targetPlaylistId)
    }

    fun cancelTask(taskId: String) {
        activeJobs.remove(taskId)?.cancel()
        updateTask(taskId) { it.copy(status = AddonDownloadStatus.CANCELLED, statusNote = "") }
    }

    fun retryTask(taskId: String) {
        val existing = _tasks.value.firstOrNull { it.id == taskId } ?: return
        val track = AddonSearchTrack(
            addonId = existing.addonId,
            addonName = existing.addonName,
            trackId = existing.trackId,
            title = existing.title,
            artist = existing.artist,
            album = existing.album,
            durationSec = (existing.durationMs / 1000L).toInt(),
            artworkUrl = existing.artworkUrl
        )
        updateTask(taskId) {
            it.copy(status = AddonDownloadStatus.QUEUED, statusNote = "", bytesDownloaded = 0L, errorMessage = null)
        }
        launchTask(existing, track, null)
    }

    fun clearFinished() {
        _tasks.update { list ->
            list.filter { it.status == AddonDownloadStatus.QUEUED || it.status == AddonDownloadStatus.DOWNLOADING }
        }
    }

    private fun isWifiConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            !cm.isActiveNetworkMetered
    }

    private fun launchTask(task: AddonDownloadTask, track: AddonSearchTrack, targetPlaylistId: Long? = null) {
        val job = scope.launch {
            semaphore.withPermit {
                try {
                    val settings = settingsDataStore.settings.first()
                    if (settings.downloadOverWifiOnly && !isWifiConnected()) {
                        error("Wi-Fi only downloads enabled in Settings → Downloads")
                    }
                    updateTask(task.id) {
                        it.copy(status = AddonDownloadStatus.DOWNLOADING, statusNote = "Finding best stream for ${settings.downloadQuality.displayName}…", errorMessage = null)
                    }
                    val rawCandidates = addonClient.resolveDownloadCandidates(
                        orderedAddons = addonRepository.addons.value,
                        track = track,
                        toleranceSec = settings.addonTrackLengthToleranceSec
                    )
                    val candidates = when (settings.downloadQuality) {
                        DownloadQualityOption.LOSSLESS -> rawCandidates
                        DownloadQualityOption.HIGH -> {
                            val nonHiResLossy = rawCandidates.filter { !it.second.isLossless }
                            if (nonHiResLossy.isNotEmpty()) nonHiResLossy + rawCandidates.filter { it.second.isLossless } else rawCandidates
                        }
                        DownloadQualityOption.NORMAL -> {
                            rawCandidates.sortedWith(
                                compareBy<Pair<AddonSearchTrack, AddonResolvedStream>> { it.second.isLossless }
                                    .thenBy { (it.second.bitrateKbps ?: 256).let { br -> if (br <= 0) 256 else br } }
                            )
                        }
                    }
                    if (candidates.isEmpty()) {
                        error("No enabled download source found a matching track for \"${track.title}\".")
                    }

                    // Pass 1: prefer real progressive audio files (FLAC/M4A/MP3/WAV/OGG) over HLS/DASH manifests
                    var savedResult: String? = null
                    var lastErr = "Download failed"
                    val manifestFallbacks = mutableListOf<Pair<AddonSearchTrack, AddonResolvedStream>>()

                    for ((matchedTrack, stream) in candidates) {
                        val probe = probeUrl(stream.url, stream.codec)
                        when (probe) {
                            is ProbeResult.Manifest -> {
                                manifestFallbacks.add(matchedTrack to stream.copy(transport = if (probe.isDash) "dash" else "hls"))
                            }
                            is ProbeResult.AudioFile -> {
                                val ext = probe.ext
                                val mime = probe.mime
                                val fmtLabel = stream.qualitySummary.ifBlank { ext.uppercase() }
                                updateTask(task.id) {
                                    it.copy(
                                        addonName = stream.addonName,
                                        formatLabel = fmtLabel,
                                        totalBytes = probe.totalBytes ?: 0L,
                                        statusNote = "Downloading from ${stream.addonName}…"
                                    )
                                }
                                val dlRes = runCatching {
                                    downloadProgressiveAndSave(task, matchedTrack, stream, ext, mime)
                                }
                                dlRes.onSuccess { path -> savedResult = path }
                                    .onFailure { err -> lastErr = err.message ?: "Download failed" }
                                if (savedResult != null) break
                            }
                            null -> {
                                // Probe inconclusive (server may block Range); still try direct GET
                                val ext = BitChordParser.extensionForStream(stream)
                                val mime = BitChordParser.mimeTypeForExtension(ext)
                                updateTask(task.id) {
                                    it.copy(
                                        addonName = stream.addonName,
                                        formatLabel = stream.qualitySummary.ifBlank { ext.uppercase() },
                                        statusNote = "Downloading from ${stream.addonName}…"
                                    )
                                }
                                val dlRes = runCatching {
                                    downloadProgressiveAndSave(task, matchedTrack, stream, ext, mime)
                                }
                                dlRes.onSuccess { path -> savedResult = path }
                                    .onFailure { err -> lastErr = err.message ?: "Download failed" }
                                if (savedResult != null) break
                            }
                        }
                        if (savedResult != null) break
                    }

                    // Pass 2: if no progressive file was available, download unencrypted HLS/DASH segments!
                    if (savedResult == null && manifestFallbacks.isNotEmpty()) {
                        for ((matchedTrack, stream) in manifestFallbacks) {
                            updateTask(task.id) {
                                it.copy(
                                    addonName = stream.addonName,
                                    formatLabel = stream.qualitySummary.ifBlank { stream.transport?.uppercase().orEmpty() },
                                    statusNote = "Downloading ${stream.transport?.uppercase() ?: "stream"} segments…"
                                )
                            }
                            val dlRes = runCatching {
                                if (stream.transport == "dash") {
                                    downloadDashAndSave(task, matchedTrack, stream)
                                } else {
                                    downloadHlsAndSave(task, matchedTrack, stream)
                                }
                            }
                            dlRes.onSuccess { path -> savedResult = path }
                                .onFailure { err -> lastErr = err.message ?: "Segment download failed" }
                            if (savedResult != null) break
                        }
                    }

                    val finalPath = savedResult ?: error(lastErr)
                    val savedCoverUri = persistCoverFile(track, resolvedCover = track.artworkUrl?.takeIf { it.isNotBlank() } ?: task.artworkUrl)
                    updateTask(task.id) {
                        it.copy(
                            status = AddonDownloadStatus.COMPLETED,
                            statusNote = "Saved with artwork & lyrics",
                            savedLocation = finalPath,
                            totalBytes = if (it.totalBytes > 0L) it.totalBytes else it.bytesDownloaded
                        )
                    }
                    runCatching {
                        val defaultDlDir = File(
                            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                            "NivakDownloads"
                        ).absolutePath
                        val downloadParent = buildSet {
                            if (finalPath.startsWith("/")) {
                                File(finalPath).parent?.let(::add)
                            }
                            add(defaultDlDir)
                        }
                        musicRepository.scanLibrary(forceFullRescan = true, extraFolders = downloadParent)
                        val titleKey = track.title.trim().lowercase()
                        val artistKey = track.artist.trim().lowercase()
                        val targetFileName = finalPath.substringAfterLast('/')
                        val matchedSong = musicRepository.allSongs.first().firstOrNull { s ->
                            (targetFileName.isNotBlank() && s.filePath.endsWith(targetFileName, ignoreCase = true)) ||
                                (s.title.trim().lowercase() == titleKey &&
                                    (artistKey.isBlank() || s.artist.trim().lowercase().contains(artistKey) || artistKey.contains(s.artist.trim().lowercase())))
                        }
                        if (matchedSong != null) {
                            if (!savedCoverUri.isNullOrBlank()) {
                                songDao.setArtworkUri(matchedSong.id, savedCoverUri)
                            }
                            if (targetPlaylistId != null) {
                                playlistRepository.addSongToPlaylist(targetPlaylistId, matchedSong.id)
                            }
                        }
                    }
                } catch (_: CancellationException) {
                    updateTask(task.id) { it.copy(status = AddonDownloadStatus.CANCELLED, statusNote = "") }
                } catch (e: Throwable) {
                    val msg = e.message?.trim()?.takeIf { it.isNotBlank() && !it.equals("null", true) } ?: "Download failed"
                    updateTask(task.id) {
                        it.copy(status = AddonDownloadStatus.FAILED, statusNote = "", errorMessage = msg)
                    }
                } finally {
                    activeJobs.remove(task.id)
                }
            }
        }
        activeJobs[task.id] = job
    }

    private suspend fun downloadProgressiveAndSave(
        task: AddonDownloadTask,
        track: AddonSearchTrack,
        stream: AddonResolvedStream,
        initialExt: String,
        initialMime: String
    ): String = withContext(Dispatchers.IO) {
        val tmpDir = File(context.cacheDir, "addon_tmp").apply { mkdirs() }
        val tmpFile = File(tmpDir, "${task.id}.$initialExt")
        val conn = openWithRedirects(stream.url, timeoutMs = 45_000, extraHeaders = emptyMap())
        try {
            val code = conn.responseCode
            if (code !in 200..299) error("Download HTTP $code")
            val total = conn.contentLengthLong.takeIf { it > 0L } ?: 0L
            updateTask(task.id) { it.copy(totalBytes = total) }

            FileOutputStream(tmpFile).use { out -> copyWithProgress(task.id, conn, out) }
            if (tmpFile.length() <= 0L) error("Server sent an empty file.")

            // Re-sniff actual downloaded file header in case server returned manifest on 200 OK
            val head = tmpFile.inputStream().use { inp ->
                val b = ByteArray(512)
                val r = inp.read(b)
                if (r > 0) b.copyOf(r) else ByteArray(0)
            }
            val sniffed = sniffBytes(head, conn.contentType.orEmpty(), stream.codec, tmpFile.length())
            if (sniffed is ProbeResult.Manifest) {
                error("Server returned a streaming manifest (${if (sniffed.isDash) "DASH" else "HLS"}) instead of raw audio.")
            }

            val finalExt = (sniffed as? ProbeResult.AudioFile)?.ext ?: initialExt
            val finalMime = (sniffed as? ProbeResult.AudioFile)?.mime ?: initialMime
            val targetFile = if (finalExt != tmpFile.extension) {
                val renamed = File(tmpDir, "${task.id}.$finalExt")
                if (tmpFile.renameTo(renamed)) renamed else tmpFile
            } else tmpFile

            tagAndPersist(task, track, targetFile, finalExt, finalMime)
        } catch (e: Throwable) {
            runCatching { tmpFile.delete() }
            throw e
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun downloadHlsAndSave(
        task: AddonDownloadTask,
        track: AddonSearchTrack,
        stream: AddonResolvedStream
    ): String = withContext(Dispatchers.IO) {
        val manifestConn = openWithRedirects(stream.url, timeoutMs = 20_000, extraHeaders = emptyMap())
        val playlistUrl = manifestConn.url.toString()
        val playlistText = try {
            if (manifestConn.responseCode !in 200..299) error("HLS HTTP ${manifestConn.responseCode}")
            manifestConn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            manifestConn.disconnect()
        }

        if (playlistText.contains("#EXT-X-KEY", ignoreCase = true) && !playlistText.contains("METHOD=NONE", ignoreCase = true)) {
            error("HLS stream is encrypted (DRM) and cannot be saved.")
        }

        // Handle master playlist -> pick highest bandwidth variant
        var mediaUrl = playlistUrl
        var mediaText = playlistText
        if (playlistText.contains("#EXT-X-STREAM-INF", ignoreCase = true)) {
            val lines = playlistText.lines()
            var bestBw = -1L
            var bestUri: String? = null
            for (i in lines.indices) {
                val line = lines[i].trim()
                if (line.startsWith("#EXT-X-STREAM-INF")) {
                    val bw = Regex("""BANDWIDTH=(\d+)""").find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                    val nextLine = lines.drop(i + 1).firstOrNull { it.isNotBlank() && !it.startsWith("#") }?.trim()
                    if (nextLine != null && bw >= bestBw) {
                        bestBw = bw
                        bestUri = URL(URL(playlistUrl), nextLine).toString()
                    }
                }
            }
            mediaUrl = bestUri ?: error("No playable HLS audio variant found.")
            val subConn = openWithRedirects(mediaUrl, timeoutMs = 20_000, extraHeaders = emptyMap())
            mediaText = try {
                if (subConn.responseCode !in 200..299) error("HLS variant HTTP ${subConn.responseCode}")
                subConn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                subConn.disconnect()
            }
        }

        if (mediaText.contains("#EXT-X-KEY", ignoreCase = true) && !mediaText.contains("METHOD=NONE", ignoreCase = true)) {
            error("HLS stream is encrypted (DRM) and cannot be saved.")
        }

        val initUri = Regex("""#EXT-X-MAP:URI="([^"]+)"""").find(mediaText)?.groupValues?.get(1)
            ?.let { URL(URL(mediaUrl), it).toString() }
        val segments = mediaText.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .map { URL(URL(mediaUrl), it).toString() }
        if (segments.isEmpty()) error("HLS playlist contains no audio segments.")

        val allUrls = buildList {
            if (initUri != null) add(initUri)
            addAll(segments)
        }
        downloadSegmentsAndSave(task, track, stream, allUrls)
    }

    private suspend fun downloadDashAndSave(
        task: AddonDownloadTask,
        track: AddonSearchTrack,
        stream: AddonResolvedStream
    ): String = withContext(Dispatchers.IO) {
        val mpdConn = openWithRedirects(stream.url, timeoutMs = 20_000, extraHeaders = emptyMap())
        val baseUrl = mpdConn.url.toString()
        val mpd = try {
            if (mpdConn.responseCode !in 200..299) error("DASH HTTP ${mpdConn.responseCode}")
            mpdConn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            mpdConn.disconnect()
        }
        if (mpd.contains("<ContentProtection", ignoreCase = true)) {
            error("DASH stream is DRM-protected and cannot be saved.")
        }
        // Check if MPD actually wraps an HLS playlist
        if (mpd.trimStart().startsWith("#EXTM3U")) {
            return@withContext downloadHlsAndSave(task, track, stream.copy(transport = "hls"))
        }

        val mpdBase = Regex("""<BaseURL>([^<]+)</BaseURL>""").find(mpd)?.groupValues?.get(1)
            ?.let { URL(URL(baseUrl), it.trim()).toString() } ?: baseUrl

        val segTemplate = Regex("""<SegmentTemplate([^>]+)>""").find(mpd)?.groupValues?.get(1)
            ?: Regex("""<SegmentTemplate([^>]+)/>""").find(mpd)?.groupValues?.get(1)
        if (segTemplate == null) {
            // Single-file BaseURL DASH (common on Tidal/Qobuz Hi-Res)
            if (mpdBase != baseUrl) {
                return@withContext downloadProgressiveAndSave(
                    task, track, stream.copy(url = mpdBase, transport = null),
                    if (stream.isLossless) "flac" else "m4a",
                    if (stream.isLossless) "audio/flac" else "audio/mp4"
                )
            }
            error("Unsupported DASH manifest structure.")
        }

        val initTmpl = Regex("""initialization="([^"]+)"""").find(segTemplate)?.groupValues?.get(1)
        val mediaTmpl = Regex("""media="([^"]+)"""").find(segTemplate)?.groupValues?.get(1)
            ?: error("DASH manifest missing segment media template.")
        val startNum = Regex("""startNumber="(\d+)"""").find(segTemplate)?.groupValues?.get(1)?.toIntOrNull() ?: 1

        // Expand SegmentTimeline <S d="..." r="..."/>
        var totalSegments = 0
        val timelineBlock = Regex("""<SegmentTimeline>(.*?)</SegmentTimeline>""", RegexOption.DOT_MATCHES_ALL)
            .find(mpd)?.groupValues?.get(1)
        if (timelineBlock != null) {
            Regex("""<S\b([^>]+)/?>""").findAll(timelineBlock).forEach { m ->
                val attrs = m.groupValues[1]
                val repeat = Regex("""r="(-?\d+)"""").find(attrs)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                totalSegments += 1 + repeat.coerceAtLeast(0)
            }
        }
        if (totalSegments <= 0) {
            val durSec = (track.durationMs / 1000.0).coerceAtLeast(1.0)
            val timescale = Regex("""timescale="(\d+)"""").find(segTemplate)?.groupValues?.get(1)?.toDoubleOrNull() ?: 1.0
            val segDur = Regex("""duration="(\d+)"""").find(segTemplate)?.groupValues?.get(1)?.toDoubleOrNull() ?: 4.0 * timescale
            totalSegments = kotlin.math.ceil(durSec / (segDur / timescale)).toInt().coerceIn(1, 500)
        }

        val repId = Regex("""<Representation[^>]*id="([^"]+)"""").find(mpd)?.groupValues?.get(1).orEmpty()
        fun resolveTmpl(tmpl: String, num: Int? = null): String {
            var out = tmpl.replace("&amp;", "&").replace("${'$'}RepresentationID${'$'}", repId)
            if (num != null) {
                val numberRegex = Regex("\\\$Number(%0\\d+d)?\\\$")
                out = numberRegex.replace(out) { m ->
                    val fmt = m.groupValues[1]
                    if (fmt.isNotBlank()) fmt.format(num) else num.toString()
                }
            }
            return URL(URL(mpdBase), out).toString()
        }

        val urls = buildList {
            if (!initTmpl.isNullOrBlank()) add(resolveTmpl(initTmpl))
            for (i in 0 until totalSegments) {
                add(resolveTmpl(mediaTmpl, startNum + i))
            }
        }
        downloadSegmentsAndSave(task, track, stream, urls)
    }

    private suspend fun downloadSegmentsAndSave(
        task: AddonDownloadTask,
        track: AddonSearchTrack,
        stream: AddonResolvedStream,
        urls: List<String>
    ): String = withContext(Dispatchers.IO) {
        val tmpDir = File(context.cacheDir, "addon_tmp").apply { mkdirs() }
        val tmpFile = File(tmpDir, "${task.id}.bin")
        var totalWritten = 0L
        val buf = ByteArray(32 * 1024)
        try {
            FileOutputStream(tmpFile).use { out ->
                urls.forEachIndexed { idx, segUrl ->
                    val conn = openWithRedirects(segUrl, timeoutMs = 25_000, extraHeaders = emptyMap())
                    try {
                        if (conn.responseCode !in 200..299) {
                            // Some DASH timelines overestimate the last segment by 1
                            if (idx == urls.lastIndex && totalWritten > 0L) return@forEachIndexed
                            error("Segment ${idx + 1}/${urls.size} HTTP ${conn.responseCode}")
                        }
                        conn.inputStream.use { inp ->
                            while (true) {
                                val r = inp.read(buf)
                                if (r <= 0) break
                                out.write(buf, 0, r)
                                totalWritten += r
                            }
                        }
                    } finally {
                        conn.disconnect()
                    }
                    updateTask(task.id) {
                        it.copy(
                            bytesDownloaded = totalWritten,
                            totalBytes = if (idx + 1 == urls.size) totalWritten else (totalWritten.toDouble() / (idx + 1) * urls.size).toLong(),
                            statusNote = "Downloading segment ${idx + 1}/${urls.size}…"
                        )
                    }
                }
                out.flush()
            }
            if (tmpFile.length() <= 0L) error("Downloaded segments were empty.")

            val head = tmpFile.inputStream().use { inp ->
                val b = ByteArray(512)
                val r = inp.read(b)
                if (r > 0) b.copyOf(r) else ByteArray(0)
            }
            val sniffed = sniffBytes(head, "", stream.codec, tmpFile.length()) as? ProbeResult.AudioFile
            val finalExt = sniffed?.ext ?: if (stream.isLossless) "flac" else "m4a"
            val finalMime = sniffed?.mime ?: BitChordParser.mimeTypeForExtension(finalExt)
            val typedFile = File(tmpDir, "${task.id}.$finalExt")
            val finalFile = if (tmpFile.renameTo(typedFile)) typedFile else tmpFile

            tagAndPersist(task, track, finalFile, finalExt, finalMime)
        } catch (e: Throwable) {
            runCatching { tmpFile.delete() }
            throw e
        }
    }

    private suspend fun tagAndPersist(
        task: AddonDownloadTask,
        track: AddonSearchTrack,
        audioFile: File,
        ext: String,
        mime: String
    ): String {
        updateTask(task.id) { it.copy(statusNote = "Embedding artwork & lyrics…") }
        val resolvedCover = track.artworkUrl?.takeIf { it.isNotBlank() } ?: task.artworkUrl?.takeIf { it.isNotBlank() }
        val tagMeta = AudioTagMetadata(
            title = track.title.ifBlank { task.title },
            artist = track.artist.ifBlank { task.artist },
            album = track.album.ifBlank { task.album },
            albumArtist = track.artist.ifBlank { task.artist },
            coverUrl = resolvedCover,
            durationMs = if (track.durationMs > 0L) track.durationMs else task.durationMs
        )
        val lyricsLrc = audioMetadataTagger.embedMetadataAndFetchLyrics(audioFile, tagMeta)
        val finalSize = audioFile.length()
        updateTask(task.id) { it.copy(bytesDownloaded = finalSize, totalBytes = finalSize) }

        val saved = writeFileToDestination(tagMeta, ext, mime, lyricsLrc) { out ->
            audioFile.inputStream().use { inp -> inp.copyTo(out, 32 * 1024) }
            out.flush()
        }
        runCatching { audioFile.delete() }
        return saved
    }

    private suspend fun persistCoverFile(track: AddonSearchTrack, resolvedCover: String?): String? {
        val url = resolvedCover?.takeIf { it.startsWith("http", ignoreCase = true) } ?: return null
        val bytes = audioMetadataTagger.downloadNormalizedCoverBytes(url) ?: return null
        return runCatching {
            val coversDir = File(context.filesDir, "download_covers").apply { mkdirs() }
            val key = "${track.title}_${track.artist}".lowercase().replace(Regex("[^a-z0-9]+"), "_").take(48)
            val hash = url.hashCode().toUInt().toString(16)
            val outFile = File(coversDir, "${key}_${hash}.jpg")
            outFile.writeBytes(bytes)
            Uri.fromFile(outFile).toString()
        }.getOrNull()
    }

    private suspend fun writeFileToDestination(
        meta: AudioTagMetadata,
        ext: String,
        mime: String,
        lyricsLrc: String?,
        writer: (OutputStream) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val settings = settingsDataStore.settings.first()
        val safeArtist = BitChordParser.sanitizeFileSegment(meta.artist, "Unknown Artist")
        val safeTitle = BitChordParser.sanitizeFileSegment(meta.title, "Track")
        val baseName = if (safeArtist.equals("Unknown Artist", ignoreCase = true)) safeTitle else "$safeArtist - $safeTitle"
        val finalFileName = "$baseName.$ext"
        val sidecarLrcName = "$baseName.lrc"

        // Save flat directly inside user's custom SAF root (NO per-song / artist / addon nested folders!)
        val customTreeUri = settings.addonDownloadDirUri.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
        if (customTreeUri != null) {
            val safSaved = runCatching {
                val root = DocumentFile.fromTreeUri(context, customTreeUri) ?: error("Folder inaccessible")
                if (!root.canWrite()) error("No write permission for selected folder")
                root.findFile(finalFileName)?.delete()
                root.findFile("$finalFileName.$ext")?.delete()
                // Use octet-stream when passing explicit extension so Android doesn't append duplicate ".flac.flac"
                val doc = root.createFile("application/octet-stream", finalFileName)
                    ?: root.createFile(mime, baseName)
                    ?: error("Could not create file in selected folder.")
                try {
                    context.contentResolver.openOutputStream(doc.uri)?.use(writer)
                        ?: error("Unable to open output stream.")
                } catch (e: Throwable) {
                    runCatching { doc.delete() }
                    throw e
                }
                if (!lyricsLrc.isNullOrBlank()) {
                    runCatching {
                        root.findFile(sidecarLrcName)?.delete()
                        val lrcDoc = root.createFile("application/octet-stream", sidecarLrcName)
                        if (lrcDoc != null) {
                            context.contentResolver.openOutputStream(lrcDoc.uri)?.use { out ->
                                out.write(lyricsLrc.toByteArray(Charsets.UTF_8))
                            }
                        }
                    }
                }
                "${settings.addonDownloadDirLabel.ifBlank { "Custom Folder" }}/$finalFileName"
            }.getOrNull()
            if (safSaved != null) return@withContext safSaved
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relPath = "${Environment.DIRECTORY_MUSIC}/NivakDownloads"
            val uniqueName = "$baseName.$ext"
            val cv = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, uniqueName)
                put(MediaStore.Audio.Media.MIME_TYPE, mime)
                put(MediaStore.Audio.Media.RELATIVE_PATH, relPath)
                put(MediaStore.Audio.Media.TITLE, meta.title)
                put(MediaStore.Audio.Media.ARTIST, meta.artist)
                if (meta.album.isNotBlank()) put(MediaStore.Audio.Media.ALBUM, meta.album)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cv)
                ?: error("Could not create audio file in Music/NivakDownloads.")
            try {
                context.contentResolver.openOutputStream(uri)?.use(writer)
                    ?: error("Unable to write downloaded file.")
                val doneCv = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
                context.contentResolver.update(uri, doneCv, null, null)
            } catch (e: Throwable) {
                runCatching { context.contentResolver.delete(uri, null, null) }
                throw e
            }
            if (!lyricsLrc.isNullOrBlank()) {
                runCatching {
                    val lrcCv = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, sidecarLrcName)
                        put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                        put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                    }
                    val lrcUri = context.contentResolver.insert(MediaStore.Files.getContentUri("external"), lrcCv)
                    if (lrcUri != null) {
                        context.contentResolver.openOutputStream(lrcUri)?.use { out ->
                            out.write(lyricsLrc.toByteArray(Charsets.UTF_8))
                        }
                    }
                }
            }
            return@withContext "$relPath/$uniqueName"
        } else {
            @Suppress("DEPRECATION")
            val baseDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                "NivakDownloads"
            ).apply { mkdirs() }
            val dest = File(baseDir, finalFileName)
            try {
                FileOutputStream(dest).use(writer)
                if (!lyricsLrc.isNullOrBlank()) {
                    runCatching { File(baseDir, sidecarLrcName).writeText(lyricsLrc, Charsets.UTF_8) }
                }
                MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), arrayOf(mime), null)
            } catch (e: Throwable) {
                runCatching { dest.delete() }
                throw e
            }
            return@withContext dest.absolutePath
        }
    }

    private fun openWithRedirects(
        initialUrl: String,
        timeoutMs: Int,
        extraHeaders: Map<String, String>
    ): HttpURLConnection {
        var current = initialUrl
        var hops = 0
        while (hops < 6) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = timeoutMs
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "Nivak/1.0")
                setRequestProperty("Accept", "*/*")
                extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            val code = conn.responseCode
            if (code in setOf(301, 302, 303, 307, 308)) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (!loc.isNullOrBlank()) {
                    current = URL(URL(current), loc).toString()
                    hops++
                    continue
                }
                error("Redirect missing Location header")
            }
            return conn
        }
        error("Too many redirects")
    }

    private fun probeUrl(url: String, statedCodec: String): ProbeResult? = runCatching {
        val conn = openWithRedirects(url, timeoutMs = 10_000, extraHeaders = mapOf("Range" to "bytes=0-511"))
        try {
            val code = conn.responseCode
            if (code !in 200..299) return@runCatching null
            val total = if (code == 206) {
                conn.getHeaderField("Content-Range")?.substringAfter('/', "")?.toLongOrNull()
            } else {
                conn.contentLengthLong
            }?.takeIf { it > 0L }
            val out = ByteArrayOutputStream()
            val buf = ByteArray(512)
            conn.inputStream.use { inp ->
                val r = inp.read(buf)
                if (r > 0) out.write(buf, 0, r)
            }
            sniffBytes(out.toByteArray(), conn.contentType.orEmpty(), statedCodec, total)
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun copyWithProgress(taskId: String, conn: HttpURLConnection, out: OutputStream) {
        val buf = ByteArray(32 * 1024)
        var written = 0L
        var lastEmit = 0L
        conn.inputStream.use { input ->
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                out.write(buf, 0, read)
                written += read
                val now = System.currentTimeMillis()
                if (now - lastEmit >= 160L) {
                    lastEmit = now
                    updateTask(taskId) { it.copy(bytesDownloaded = written) }
                }
            }
        }
        out.flush()
        updateTask(taskId) { it.copy(bytesDownloaded = written) }
    }

    private fun updateTask(taskId: String, transform: (AddonDownloadTask) -> AddonDownloadTask) {
        _tasks.update { list -> list.map { if (it.id == taskId) transform(it) else it } }
    }

    sealed interface ProbeResult {
        data class AudioFile(val ext: String, val mime: String, val totalBytes: Long?) : ProbeResult
        data class Manifest(val isDash: Boolean) : ProbeResult
    }

    companion object {
        fun sniffBytes(head: ByteArray, contentType: String, statedCodec: String, totalBytes: Long?): ProbeResult? {
            if (head.isEmpty()) return null
            val ct = contentType.lowercase()
            val text = String(head, Charsets.ISO_8859_1).removePrefix("\u00EF\u00BB\u00BF").trimStart()
            if ("mpegurl" in ct || text.startsWith("#EXTM3U")) return ProbeResult.Manifest(isDash = false)
            if ("dash+xml" in ct || "<MPD" in text) return ProbeResult.Manifest(isDash = true)

            fun at(off: Int, ascii: String): Boolean =
                head.size >= off + ascii.length && ascii.indices.all { head[off + it] == ascii[it].code.toByte() }

            return when {
                at(0, "fLaC") -> ProbeResult.AudioFile("flac", "audio/flac", totalBytes)
                at(0, "RIFF") && at(8, "WAVE") -> ProbeResult.AudioFile("wav", "audio/wav", totalBytes)
                at(4, "ftyp") -> ProbeResult.AudioFile("m4a", "audio/mp4", totalBytes)
                at(0, "OggS") -> ProbeResult.AudioFile("ogg", "audio/ogg", totalBytes)
                head.size >= 4 && head[0] == 0x1A.toByte() && head[1] == 0x45.toByte() &&
                    head[2] == 0xDF.toByte() && head[3] == 0xA3.toByte() -> ProbeResult.AudioFile("webm", "audio/webm", totalBytes)
                at(0, "ID3") -> if (statedCodec.equals("aac", true)) {
                    ProbeResult.AudioFile("aac", "audio/aac", totalBytes)
                } else ProbeResult.AudioFile("mp3", "audio/mpeg", totalBytes)
                head.size >= 2 && head[0] == 0xFF.toByte() -> {
                    val b1 = head[1].toInt() and 0xFF
                    when {
                        b1 and 0xF6 == 0xF0 -> ProbeResult.AudioFile("aac", "audio/aac", totalBytes)
                        b1 and 0xE0 == 0xE0 && b1 and 0x06 != 0 -> ProbeResult.AudioFile("mp3", "audio/mpeg", totalBytes)
                        else -> null
                    }
                }
                else -> null
            }
        }
    }
}
