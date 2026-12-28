package com.nivak.player.ui.player

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.core.content.FileProvider
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.Clock
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.GaussianBlur
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultAssetLoaderFactory
import androidx.media3.transformer.DefaultDecoderFactory
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.nivak.player.data.addons.StreamTransportRegistry
import com.nivak.player.data.sources.SourceManager
import com.nivak.player.data.ytmusic.YtMusicClient
import com.nivak.player.domain.model.Song
import com.nivak.player.player.OkHttpStreamDataSource
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.ceil

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface LyricsShareAudioEntryPoint {
    fun sourceManager(): SourceManager
    fun ytMusicClient(): YtMusicClient
}

internal class ShareLineWindow(
    val lineIndex: Int,
    val fromUs: Long,
    val toUs: Long
)

internal class ShareTimeline(
    val segments: List<Pair<Long, Long>>,
    val windows: List<ShareLineWindow>,
    val durationMs: Long
) {
    fun trackMsAt(outputUs: Long): Long {
        var left = (outputUs / 1000L).coerceAtLeast(0L)
        for ((start, end) in segments) {
            val segLen = end - start
            if (left < segLen) return start + left
            left -= segLen
        }
        return segments.lastOrNull()?.second ?: 0L
    }
}

internal fun buildShareTimeline(lines: List<LyricsShareLine>): ShareTimeline? {
    val segments = mutableListOf<Pair<Long, Long>>()
    val windows = mutableListOf<ShareLineWindow>()
    var cursor = 0L

    lines.forEachIndexed { idx, line ->
        val start = line.startMs ?: return@forEachIndexed
        val rawEnd = line.endMs ?: return@forEachIndexed
        val room = MAX_SHARE_VIDEO_MS - cursor
        if (room <= MIN_SHARE_LINE_MS) return@forEachIndexed
        val end = minOf(rawEnd, start + room)
        if (end - start < MIN_SHARE_LINE_MS) return@forEachIndexed

        val prev = segments.lastOrNull()
        if (prev != null && prev.second == start) {
            segments[segments.lastIndex] = prev.first to end
        } else {
            segments += start to end
        }
        windows += ShareLineWindow(idx, cursor * 1000L, (cursor + end - start) * 1000L)
        cursor += (end - start)
    }

    return if (windows.isEmpty()) null else ShareTimeline(segments, windows, cursor)
}

internal data class ResolvedShareAudio(
    val uri: Uri,
    val dataSourceFactory: DataSource.Factory,
    val headers: Map<String, String> = emptyMap()
)

private val YT_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")

private suspend fun resolveShareAudio(context: Context, song: Song): ResolvedShareAudio? = withContext(Dispatchers.IO) {
    val content = song.contentUri
    if (content.startsWith("content://") || content.startsWith("file://")) {
        return@withContext ResolvedShareAudio(
            uri = Uri.parse(content),
            dataSourceFactory = DefaultDataSource.Factory(context)
        )
    }
    if (song.filePath.isNotBlank() && !song.filePath.startsWith("ytmusic://")) {
        val localFile = File(song.filePath)
        if (localFile.exists() && localFile.length() > 0L) {
            return@withContext ResolvedShareAudio(
                uri = Uri.fromFile(localFile),
                dataSourceFactory = DefaultDataSource.Factory(context)
            )
        }
    }

    val entryPoint = runCatching {
        EntryPointAccessors.fromApplication(context.applicationContext, LyricsShareAudioEntryPoint::class.java)
    }.getOrNull() ?: return@withContext null

    val ytClient = entryPoint.ytMusicClient()
    val sourceManager = entryPoint.sourceManager()

    val directVid = listOf(
        content.removePrefix("ytmusic://").removePrefix("${SourceManager.LAZY_YT_SCHEME}://ytmusic/").trim(),
        song.filePath.removePrefix("ytmusic://").trim()
    ).firstOrNull { YT_ID_REGEX.matches(it) }

    val resolvedVid: String? = directVid ?: run {
        val query = "${song.title} ${song.artist}".trim()
        if (query.isBlank()) {
            null
        } else {
            val res = sourceManager.searchBuiltIn(
                query = query,
                filter = com.nivak.player.data.ytmusic.OnlineSearchFilter.SONGS
            ).getOrNull()
            (res?.songs?.firstOrNull() ?: res?.topResult)
                ?.id
                ?.takeIf { YT_ID_REGEX.matches(it) }
        }
    }

    if (!resolvedVid.isNullOrBlank()) {
        val stream = sourceManager.resolveBuiltInStream(resolvedVid).getOrNull()
        if (stream != null && stream.url.isNotBlank()) {
            val httpFactory = OkHttpStreamDataSource.Factory(ytClient.streamingHttpClient).apply {
                if (stream.headers.isNotEmpty()) setDefaultRequestProperties(stream.headers.toMutableMap())
            }
            return@withContext ResolvedShareAudio(
                uri = Uri.parse(stream.url),
                dataSourceFactory = DefaultDataSource.Factory(context, httpFactory),
                headers = stream.headers
            )
        }
    }

    if (content.startsWith("http://") || content.startsWith("https://")) {
        val headers = StreamTransportRegistry.headersFor(content)
        val httpFactory = OkHttpStreamDataSource.Factory(ytClient.streamingHttpClient).apply {
            if (headers.isNotEmpty()) setDefaultRequestProperties(headers.toMutableMap())
        }
        return@withContext ResolvedShareAudio(
            uri = Uri.parse(content),
            dataSourceFactory = DefaultDataSource.Factory(context, httpFactory),
            headers = headers
        )
    }

    null
}

@OptIn(UnstableApi::class)
internal suspend fun exportLyricsShareVideo(
    context: Context,
    song: Song,
    timeline: ShareTimeline?,
    painter: LyricsShareCardPainter,
    backgroundMode: LyricsShareVideoBackground,
    canvasVideoUrl: String?,
    blurStrength: Float = 1.0f,
    onProgress: ((Int) -> Unit)? = null
): File? {
    val shareDir = File(context.cacheDir, "shared").apply { mkdirs() }
    val outFile = File(shareDir, "nivak-lyrics.mp4")
    val width = painter.width and 1.inv()
    val height = painter.height and 1.inv()
    val lengthMs = timeline?.durationMs ?: DEFAULT_UNSYNCED_VIDEO_MS

    val useClipBackdrop = backgroundMode != LyricsShareVideoBackground.GRADIENT && !canvasVideoUrl.isNullOrBlank()
    val overlay = SyncedShareCardOverlay(
        painter = painter.copyForExport(),
        timeline = timeline,
        transparentBg = useClipBackdrop,
        animatedGradient = !useClipBackdrop
    )

    val seedPng = if (!useClipBackdrop) {
        withContext(Dispatchers.IO) {
            runCatching {
                val seedFile = File(shareDir, "nivak-lyrics-seed.png")
                val seedBmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                    eraseColor(android.graphics.Color.BLACK)
                }
                FileOutputStream(seedFile).use { seedBmp.compress(Bitmap.CompressFormat.PNG, 85, it) }
                seedBmp.recycle()
                seedFile
            }.getOrNull()
        } ?: return null
    } else null

    val audio = if (timeline != null) resolveShareAudio(context, song) else null

    suspend fun runExport(withAudio: Boolean): Boolean {
        val activeAudio = if (withAudio) audio ?: return false else null

        if (!useClipBackdrop && seedPng != null) {
            val stillItem = EditedMediaItem.Builder(
                MediaItem.Builder()
                    .setUri(Uri.fromFile(seedPng))
                    .setMimeType(MimeTypes.IMAGE_PNG)
                    .setImageDurationMs(lengthMs)
                    .build()
            )
                .setFrameRate(VIDEO_FPS)
                .setEffects(Effects(emptyList(), listOf(fitCrop(width, height))))
                .build()
            return executeTransformer(
                context = context,
                videoSeq = EditedMediaItemSequence.Builder(stillItem).build(),
                audio = activeAudio,
                timeline = timeline,
                overlay = overlay,
                outFile = outFile,
                onProgress = onProgress
            )
        }

        val url = canvasVideoUrl ?: return false
        val clipItemBuilder = EditedMediaItem.Builder(
            MediaItem.Builder()
                .setUri(url)
                .apply {
                    if (url.contains(".m3u8", ignoreCase = true)) {
                        setMimeType(MimeTypes.APPLICATION_M3U8)
                    }
                }
                .build()
        )
            .setFrameRate(VIDEO_FPS)
            .setRemoveAudio(true)
            .setEffects(blurredClipEffects(width, height, blurStrength))
            .build()

        val videoSeq = if (activeAudio != null) {
            EditedMediaItemSequence.Builder(clipItemBuilder)
                .setIsLooping(true)
                .build()
        } else {
            val clipLen = probeClipDurationMs(context, url) ?: 8_000L
            val repeats = ceil(lengthMs / clipLen.coerceAtLeast(500L).toDouble()).toInt().coerceIn(1, 24)
            EditedMediaItemSequence.Builder(List(repeats) { clipItemBuilder }).build()
        }

        return executeTransformer(
            context = context,
            videoSeq = videoSeq,
            audio = activeAudio,
            timeline = timeline,
            overlay = overlay,
            outFile = outFile,
            onProgress = onProgress
        )
    }

    if (audio != null && runExport(withAudio = true)) return outFile
    return if (runExport(withAudio = false)) outFile else null
}

@OptIn(UnstableApi::class)
private fun fitCrop(width: Int, height: Int) =
    Presentation.createForWidthAndHeight(width, height, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP)

@OptIn(UnstableApi::class)
private fun blurredClipEffects(width: Int, height: Int, blurStrength: Float = 1.0f): Effects {
    val clamped = blurStrength.coerceIn(0f, 2.0f)
    val dim = (0.78f - 0.16f * clamped.coerceAtMost(1.4f)).coerceIn(0.54f, 0.80f)
    val dimEffect = RgbAdjustment.Builder().setRedScale(dim).setGreenScale(dim).setBlueScale(dim).build()
    if (clamped <= 0.02f) {
        return Effects(emptyList(), listOf(fitCrop(width, height), dimEffect))
    }
    val sigma = (12f * clamped).coerceIn(0.5f, 25f)
    return Effects(
        emptyList(),
        listOf(
            fitCrop((width / 4) and 1.inv(), (height / 4) and 1.inv()),
            GaussianBlur(sigma),
            fitCrop(width, height),
            dimEffect
        )
    )
}

@OptIn(UnstableApi::class)
private class SyncedShareCardOverlay(
    private val painter: LyricsShareCardPainter,
    private val timeline: ShareTimeline?,
    private val transparentBg: Boolean,
    private val animatedGradient: Boolean
) : BitmapOverlay() {
    // Ping-pong two Bitmaps so Media3 GL texture upload never holds a stale Bitmap generation cache.
    private val buffers = Array(2) { Bitmap.createBitmap(painter.width, painter.height, Bitmap.Config.ARGB_8888) }
    private var bufferIdx = 0
    private var lastFrameBucket = Long.MIN_VALUE

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val bucket = presentationTimeUs / 33_333L
        if (animatedGradient || bucket != lastFrameBucket) {
            lastFrameBucket = bucket
            bufferIdx = 1 - bufferIdx
            val target = buffers[bufferIdx]
            val trackMs = timeline?.trackMsAt(presentationTimeUs)
            painter.render(
                positionMs = trackMs,
                into = target,
                transparentBg = transparentBg,
                animatedGradientUs = if (animatedGradient) presentationTimeUs else null
            )
            return target
        }
        return buffers[bufferIdx]
    }
}

private object SongAudioMarker

@OptIn(UnstableApi::class)
private class ShareRoutingMediaSourceFactory(
    private val defaultFactory: MediaSource.Factory,
    private val audioFactory: MediaSource.Factory
) : MediaSource.Factory {
    override fun setDrmSessionManagerProvider(drmSessionManagerProvider: DrmSessionManagerProvider): MediaSource.Factory = apply {
        defaultFactory.setDrmSessionManagerProvider(drmSessionManagerProvider)
        audioFactory.setDrmSessionManagerProvider(drmSessionManagerProvider)
    }

    override fun setLoadErrorHandlingPolicy(loadErrorHandlingPolicy: LoadErrorHandlingPolicy): MediaSource.Factory = apply {
        defaultFactory.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
        audioFactory.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
    }

    override fun getSupportedTypes(): IntArray = defaultFactory.supportedTypes

    override fun createMediaSource(mediaItem: MediaItem): MediaSource =
        if (mediaItem.localConfiguration?.tag === SongAudioMarker) audioFactory.createMediaSource(mediaItem)
        else defaultFactory.createMediaSource(mediaItem)
}

@OptIn(UnstableApi::class)
private suspend fun probeClipDurationMs(context: Context, url: String): Long? = withContext(Dispatchers.Main) {
    val player = ExoPlayer.Builder(context).build()
    try {
        withTimeoutOrNull(8_000L) {
            suspendCancellableCoroutine { cont ->
                player.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY && cont.isActive) {
                            cont.resume(player.duration.takeIf { it != C.TIME_UNSET && it > 0L })
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        if (cont.isActive) cont.resume(null)
                    }
                })
                player.volume = 0f
                val item = MediaItem.Builder()
                    .setUri(url)
                    .apply { if (url.contains(".m3u8", ignoreCase = true)) setMimeType(MimeTypes.APPLICATION_M3U8) }
                    .build()
                player.setMediaItem(item)
                player.prepare()
            }
        }
    } finally {
        runCatching { player.release() }
    }
}

@OptIn(UnstableApi::class)
private suspend fun executeTransformer(
    context: Context,
    videoSeq: EditedMediaItemSequence,
    audio: ResolvedShareAudio?,
    timeline: ShareTimeline?,
    overlay: BitmapOverlay,
    outFile: File,
    onProgress: ((Int) -> Unit)?
): Boolean {
    val sequences = mutableListOf(videoSeq)
    var audioMediaFactory: MediaSource.Factory = DefaultMediaSourceFactory(context)

    if (audio != null && timeline != null) {
        val clippedPieces = timeline.segments.map { (start, end) ->
            EditedMediaItem.Builder(
                MediaItem.Builder()
                    .setUri(audio.uri)
                    .setTag(SongAudioMarker)
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(start)
                            .setEndPositionMs(end)
                            .build()
                    )
                    .build()
            )
                .setRemoveVideo(true)
                .build()
        }
        sequences += EditedMediaItemSequence.Builder(clippedPieces).build()
        audioMediaFactory = DefaultMediaSourceFactory(audio.dataSourceFactory)
    }

    val composition = Composition.Builder(sequences)
        .setEffects(Effects(emptyList(), listOf(OverlayEffect(listOf(overlay)))))
        .build()

    return withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val holder = ProgressHolder()
            val handler = Handler(Looper.getMainLooper())
            var lastPct = -1
            var transformerRef: Transformer? = null

            val progressPoller = object : Runnable {
                override fun run() {
                    if (!cont.isActive) return
                    val tf = transformerRef
                    if (tf != null && tf.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                        val pct = holder.progress
                        if (pct != lastPct) {
                            lastPct = pct
                            onProgress?.invoke(pct)
                        }
                    }
                    handler.postDelayed(this, 100L)
                }
            }

            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .setAssetLoaderFactory(
                    DefaultAssetLoaderFactory(
                        context,
                        DefaultDecoderFactory.Builder(context).build(),
                        Clock.DEFAULT,
                        ShareRoutingMediaSourceFactory(DefaultMediaSourceFactory(context), audioMediaFactory),
                        DataSourceBitmapLoader(context)
                    )
                )
                .setEncoderFactory(
                    DefaultEncoderFactory.Builder(context)
                        .setRequestedVideoEncoderSettings(
                            VideoEncoderSettings.Builder().setBitrate(VIDEO_BITRATE).build()
                        )
                        .build()
                )
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        handler.removeCallbacks(progressPoller)
                        onProgress?.invoke(100)
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        handler.removeCallbacks(progressPoller)
                        if (cont.isActive) cont.resume(false)
                    }
                })
                .build()

            transformerRef = transformer
            runCatching { outFile.delete() }
            transformer.start(composition, outFile.path)
            handler.post(progressPoller)

            cont.invokeOnCancellation {
                handler.removeCallbacks(progressPoller)
                Handler(Looper.getMainLooper()).post { runCatching { transformer.cancel() } }
            }
        }
    }
}

internal suspend fun saveLyricsVideoToGallery(
    context: Context,
    videoFile: File,
    songTitle: String
): Boolean = withContext(Dispatchers.IO) {
    val safe = songTitle.replace(Regex("""[^A-Za-z0-9]+"""), "-").trim('-').lowercase(Locale.ROOT).ifBlank { "track" }
    val name = "nivak-lyrics-$safe.mp4"
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Nivak")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("MediaStore video insert failed")
            try {
                val written = resolver.openOutputStream(uri)?.use { out ->
                    videoFile.inputStream().use { it.copyTo(out) }
                } ?: error("OutputStream null")
                check(written == videoFile.length())
                resolver.update(
                    uri,
                    ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) },
                    null,
                    null
                )
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw t
            }
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "Nivak")
            dir.mkdirs()
            videoFile.copyTo(File(dir, name), overwrite = true)
        }
        true
    }.getOrDefault(false)
}

internal fun shareLyricsVideoIntent(context: Context, videoFile: File): Intent? = runCatching {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", videoFile)
    Intent(Intent.ACTION_SEND)
        .setType("video/mp4")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}.getOrNull()

private const val DEFAULT_UNSYNCED_VIDEO_MS = 10_000L
private const val MAX_SHARE_VIDEO_MS = 90_000L
private const val MIN_SHARE_LINE_MS = 300L
private const val VIDEO_FPS = 30
private const val VIDEO_BITRATE = 10_000_000
