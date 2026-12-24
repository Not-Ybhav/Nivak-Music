package com.nivak.player.data.addons

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.nivak.player.data.preferences.SettingsDataStore
import com.nivak.player.data.repository.MusicRepository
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
 * Downloads single tracks or entire albums fetched via addons directly into the user's
 * chosen SAF custom folder (`OpenDocumentTree`) — or `Music/NivakDownloads` by default —
 * and automatically rescans the local library when completed.
 */
@Singleton
class AddonDownloadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val addonClient: AddonClient,
    private val addonRepository: AddonRepository,
    private val sflxRuntime: SflxRuntimeEngine,
    private val settingsDataStore: SettingsDataStore,
    private val musicRepository: MusicRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val semaphore = Semaphore(2)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _tasks = MutableStateFlow<List<AddonDownloadTask>>(emptyList())
    val tasks: StateFlow<List<AddonDownloadTask>> = _tasks.asStateFlow()

    fun enqueueTrack(addon: InstalledAddon, track: AddonSearchTrack, format: AddonFormatOption) {
        val task = AddonDownloadTask(
            id = UUID.randomUUID().toString(),
            addonId = addon.id,
            addonName = addon.displayName,
            track = track,
            format = format
        )
        _tasks.update { listOf(task) + it }
        launchTask(task, addon, triggerScanWhenDone = true)
    }

    fun enqueueAlbum(addon: InstalledAddon, albumDetails: AddonAlbumDetails, format: AddonFormatOption) {
        if (albumDetails.tracks.isEmpty()) return
        val newTasks = albumDetails.tracks.mapIndexed { idx, t ->
            val withAlbum = t.copy(
                album = t.album.ifBlank { albumDetails.album.title },
                artist = t.artist.ifBlank { albumDetails.album.artist },
                trackNumber = if (t.trackNumber > 0) t.trackNumber else idx + 1
            )
            AddonDownloadTask(
                id = UUID.randomUUID().toString(),
                addonId = addon.id,
                addonName = addon.displayName,
                track = withAlbum,
                format = format
            )
        }
        _tasks.update { newTasks + it }
        val remaining = java.util.concurrent.atomic.AtomicInteger(newTasks.size)
        newTasks.forEach { task ->
            launchTask(task, addon, triggerScanWhenDone = false) {
                if (remaining.decrementAndGet() == 0) {
                    scope.launch { runCatching { musicRepository.scanLibrary(forceFullRescan = false) } }
                }
            }
        }
    }

    fun cancelTask(taskId: String) {
        _tasks.value.firstOrNull { it.id == taskId }?.let { sflxRuntime.cancelDownload(it.addonId) }
        activeJobs.remove(taskId)?.cancel()
        updateTask(taskId) { it.copy(status = AddonDownloadStatus.CANCELLED) }
    }

    fun retryTask(taskId: String, addons: List<InstalledAddon>) {
        val existing = _tasks.value.firstOrNull { it.id == taskId } ?: return
        val addon = addons.firstOrNull { it.id == existing.addonId } ?: return
        updateTask(taskId) {
            it.copy(status = AddonDownloadStatus.QUEUED, bytesDownloaded = 0L, errorMessage = null)
        }
        launchTask(existing, addon, triggerScanWhenDone = true)
    }

    fun clearFinished() {
        _tasks.update { list ->
            list.filter { it.status == AddonDownloadStatus.QUEUED || it.status == AddonDownloadStatus.DOWNLOADING }
        }
    }

    private fun launchTask(
        task: AddonDownloadTask,
        addon: InstalledAddon,
        triggerScanWhenDone: Boolean,
        onFinally: (() -> Unit)? = null
    ) {
        val job = scope.launch {
            semaphore.withPermit {
                try {
                    updateTask(task.id) { it.copy(status = AddonDownloadStatus.DOWNLOADING, errorMessage = null) }
                    val savedPath = if (addon.sourceType == AddonSourceType.SFLX_MANIFEST && addon.bridgeUrl.isBlank()) {
                        downloadViaSflxRuntime(task, addon)
                    } else {
                        val resolved = when (val r = addonClient.resolveDownload(addon, task.track, task.format)) {
                            is AddonResult.Success -> r.data
                            is AddonResult.Error -> error(r.message)
                        }
                        streamToDestination(task, resolved)
                    }
                    updateTask(task.id) {
                        it.copy(
                            status = AddonDownloadStatus.COMPLETED,
                            savedLocation = savedPath,
                            totalBytes = if (it.totalBytes > 0L) it.totalBytes else it.bytesDownloaded
                        )
                    }
                    if (triggerScanWhenDone) {
                        runCatching { musicRepository.scanLibrary(forceFullRescan = false) }
                    }
                } catch (_: CancellationException) {
                    updateTask(task.id) { it.copy(status = AddonDownloadStatus.CANCELLED) }
                } catch (e: Throwable) {
                    updateTask(task.id) {
                        it.copy(
                            status = AddonDownloadStatus.FAILED,
                            errorMessage = e.message ?: "Download failed"
                        )
                    }
                } finally {
                    activeJobs.remove(task.id)
                    onFinally?.invoke()
                }
            }
        }
        activeJobs[task.id] = job
    }

    private suspend fun downloadViaSflxRuntime(
        task: AddonDownloadTask,
        addon: InstalledAddon
    ): String = withContext(Dispatchers.IO) {
        val script = addonRepository.ensureScriptCached(addon)
            ?: error("Could not load extension script (index.js) for ${addon.displayName}.")
        val tmpDir = File(context.cacheDir, "addon_tmp").apply { mkdirs() }
        val guessedExt = task.format.containerExt.takeIf { it.isNotBlank() && it != "bin" }
            ?: if (task.format.isLossless) "flac" else "m4a"
        val tmpFile = File(tmpDir, "${task.id}.$guessedExt")
        try {
            val res = sflxRuntime.downloadTrack(
                addon = addon,
                scriptFile = script,
                track = task.track,
                format = task.format,
                outputFile = tmpFile
            ) { frac ->
                val estTotal = if (task.format.estimatedSizeBytes > 0L) task.format.estimatedSizeBytes else 100L
                updateTask(task.id) {
                    it.copy(
                        bytesDownloaded = (frac.coerceIn(0f, 1f) * estTotal).toLong(),
                        totalBytes = estTotal
                    )
                }
            }
            val downloaded = when (res) {
                is AddonResult.Success -> res.data
                is AddonResult.Error -> error(res.message)
            }
            val actualFile = downloaded.file
            val actualSize = actualFile.length()
            updateTask(task.id) { it.copy(bytesDownloaded = actualSize, totalBytes = actualSize) }
            val ext = actualFile.extension.lowercase().ifBlank { guessedExt }
            val mime = AddonParser.mimeTypeForExtension(ext)
            val saved = writeFileToDestination(
                task = task,
                ext = ext,
                mime = mime,
                suggestedFileName = null
            ) { out ->
                actualFile.inputStream().use { input -> input.copyTo(out, 16 * 1024) }
                out.flush()
            }
            runCatching { actualFile.delete() }
            runCatching { tmpFile.delete() }
            saved
        } catch (e: Throwable) {
            runCatching { tmpFile.delete() }
            throw e
        }
    }

    private suspend fun writeFileToDestination(
        task: AddonDownloadTask,
        ext: String,
        mime: String,
        suggestedFileName: String?,
        writer: (OutputStream) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val settings = settingsDataStore.settings.first()
        val artistFolder = AddonParser.sanitizeFileSegment(task.track.artist, "Unknown Artist")
        val albumFolder = AddonParser.sanitizeFileSegment(task.track.album.ifBlank { "Singles" }, "Singles")
        val trackPrefix = if (task.track.trackNumber > 0) "%02d - ".format(task.track.trackNumber) else ""
        val baseName = suggestedFileName?.substringBeforeLast('.')
            ?.let { AddonParser.sanitizeFileSegment(it, "Track") }
            ?: AddonParser.sanitizeFileSegment("$trackPrefix${task.track.title}", "Track")
        val finalFileName = "$baseName.$ext"

        val customTreeUri = settings.addonDownloadDirUri.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
        if (customTreeUri != null) {
            val root = DocumentFile.fromTreeUri(context, customTreeUri)
            if (root != null && root.canWrite()) {
                val artistDir = root.findFile(artistFolder)?.takeIf { it.isDirectory }
                    ?: root.createDirectory(artistFolder) ?: root
                val targetDir = artistDir.findFile(albumFolder)?.takeIf { it.isDirectory }
                    ?: artistDir.createDirectory(albumFolder) ?: artistDir
                targetDir.findFile(finalFileName)?.delete()
                val doc = targetDir.createFile(mime, finalFileName)
                    ?: error("Could not create file in selected folder.")
                try {
                    context.contentResolver.openOutputStream(doc.uri)?.use(writer)
                        ?: error("Unable to open output stream for selected folder.")
                } catch (e: Throwable) {
                    runCatching { doc.delete() }
                    throw e
                }
                return@withContext "${settings.addonDownloadDirLabel.ifBlank { "Custom Folder" }}/$artistFolder/$albumFolder/$finalFileName"
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relPath = "${Environment.DIRECTORY_MUSIC}/NivakDownloads/$artistFolder/$albumFolder"
            val cv = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, finalFileName)
                put(MediaStore.Audio.Media.MIME_TYPE, mime)
                put(MediaStore.Audio.Media.RELATIVE_PATH, relPath)
                put(MediaStore.Audio.Media.TITLE, task.track.title)
                put(MediaStore.Audio.Media.ARTIST, task.track.artist)
                if (task.track.album.isNotBlank()) put(MediaStore.Audio.Media.ALBUM, task.track.album)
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
            return@withContext "$relPath/$finalFileName"
        } else {
            @Suppress("DEPRECATION")
            val baseDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                "NivakDownloads/$artistFolder/$albumFolder"
            ).apply { mkdirs() }
            val dest = File(baseDir, finalFileName)
            try {
                FileOutputStream(dest).use(writer)
                MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), arrayOf(mime), null)
            } catch (e: Throwable) {
                runCatching { dest.delete() }
                throw e
            }
            return@withContext dest.absolutePath
        }
    }

    private suspend fun streamToDestination(
        task: AddonDownloadTask,
        resolved: AddonResolvedDownload
    ): String = withContext(Dispatchers.IO) {
        val ext = (resolved.extension?.takeIf { it.isNotBlank() }
            ?: task.format.containerExt.takeIf { it.isNotBlank() }
            ?: "flac").trimStart('.').lowercase()
        val mime = resolved.mimeType?.takeIf { it.isNotBlank() } ?: AddonParser.mimeTypeForExtension(ext)

        val conn = (URL(resolved.url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 45_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "NivakPlayer/1.0")
            resolved.headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error("Download HTTP $code (${conn.responseMessage})")
            }
            val total = conn.contentLengthLong.takeIf { it > 0L } ?: resolved.expectedBytes
            updateTask(task.id) { it.copy(totalBytes = total) }

            writeFileToDestination(task, ext, mime, resolved.fileName) { out ->
                copyWithProgress(task.id, conn, out)
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun copyWithProgress(taskId: String, conn: HttpURLConnection, out: OutputStream) {
        val buf = ByteArray(16 * 1024)
        var written = 0L
        var lastEmit = 0L
        conn.inputStream.use { input ->
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                out.write(buf, 0, read)
                written += read
                val now = System.currentTimeMillis()
                if (now - lastEmit >= 180L) {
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
}
