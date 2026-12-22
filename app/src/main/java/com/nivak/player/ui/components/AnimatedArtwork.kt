package com.nivak.player.ui.components

import android.content.Context
import android.graphics.Matrix
import android.view.TextureView
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultAllocator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Collections

/**
 * Resolves official looping motion album artwork URLs via the public iTunes Search + album
 * metadata JSON (matching Obsidian Music's MotionArtistArtRepository technique).
 *
 * Results are LRU-cached in memory so each release is queried at most once per session,
 * and unavailable / unsupported / offline tracks fall back cleanly to static album art.
 */
object AnimatedArtworkRepository {
    private const val CACHE_SIZE = 64
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"

    private val urlCache: MutableMap<String, String?> = Collections.synchronizedMap(
        object : LinkedHashMap<String, String?>(CACHE_SIZE, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String?>?): Boolean =
                size > CACHE_SIZE
        }
    )

    suspend fun resolveMotionVideoUrl(
        artist: String,
        title: String,
        album: String? = null
    ): String? {
        val cleanArtist = artist.substringBefore(",").substringBefore("&").substringBefore(" feat.").trim()
        val cleanTitle = title.replace(Regex("\\s*[\\[(].*?[\\])]"), "").trim()
        if (cleanArtist.isBlank() || cleanTitle.isBlank()) return null

        val key = "${cleanArtist.lowercase()}||${(album ?: cleanTitle).lowercase()}"
        if (urlCache.containsKey(key)) return urlCache[key]

        val resolved = withContext(Dispatchers.IO) {
            runCatching { lookupMotionArtwork(cleanArtist, cleanTitle) }.getOrNull()
        }
        urlCache[key] = resolved
        return resolved
    }

    private fun lookupMotionArtwork(artist: String, title: String): String? {
        val term = URLEncoder.encode("$artist $title", "UTF-8")
        val searchJson = httpGet("https://itunes.apple.com/search?term=$term&entity=song&limit=3") ?: return null
        val results = JSONObject(searchJson).optJSONArray("results") ?: JSONArray()
        if (results.length() == 0) return null

        var pageUrl: String? = null
        for (i in 0 until results.length()) {
            val r = results.optJSONObject(i) ?: continue
            val candidate = r.optString("collectionViewUrl").takeIf { it.isNotBlank() }
                ?: r.optString("trackViewUrl").takeIf { it.isNotBlank() }
            if (candidate != null) {
                pageUrl = candidate.substringBefore('?')
                break
            }
        }
        if (pageUrl == null) return null

        val html = httpGet(pageUrl) ?: return null
        val marker = html.indexOf("id=\"serialized-server-data\"")
        if (marker < 0) return null
        val start = html.indexOf('>', marker) + 1
        val end = html.indexOf("</script>", start)
        if (start <= 0 || end <= start) return null

        val payload = JSONObject("{\"d\":" + html.substring(start, end) + "}").opt("d") ?: return null
        return findMotionVideoUrl(payload)
    }

    private fun findMotionVideoUrl(node: Any?): String? {
        when (node) {
            is JSONObject -> {
                val videoArt = node.optJSONObject("videoArtwork")
                    ?: node.optJSONObject("tallVideoArtwork")
                    ?: node.optJSONObject("editorialVideo")
                if (videoArt != null) {
                    val clip = videoArt.optJSONObject("dictionary") ?: videoArt
                    val slot = clip.optJSONObject("motionDetailSquare")
                        ?: clip.optJSONObject("motionAlbumSquare1x1")
                        ?: clip.optJSONObject("motionSquare")
                        ?: clip.optJSONObject("motionDetailTall")
                    val video = slot?.optString("video")?.takeIf {
                        it.startsWith("http") && (it.contains(".mp4", ignoreCase = true) || !it.contains(".m3u8", ignoreCase = true))
                    }
                    if (!video.isNullOrBlank()) return video
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val hit = findMotionVideoUrl(node.opt(keys.next()))
                    if (hit != null) return hit
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val hit = findMotionVideoUrl(node.opt(i))
                    if (hit != null) return hit
                }
            }
        }
        return null
    }

    private fun httpGet(urlString: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 8000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json,text/html,*/*")
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else null
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}

/**
 * Memory-bounded muted looping video artwork overlay (adapted from Obsidian Music's CanvasArtworkPlayer).
 * Falls back gracefully to the static AlbumArt underneath on any error, offline state, or unsupported format.
 */
@OptIn(UnstableApi::class)
@Composable
fun AnimatedArtworkOverlay(
    artist: String,
    title: String,
    album: String?,
    enabled: Boolean,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    if (!enabled) return
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    var videoUrl by remember(artist, title, album) { mutableStateOf<String?>(null) }
    var isVideoReady by remember(videoUrl) { mutableStateOf(false) }
    var failed by remember(videoUrl) { mutableStateOf(false) }
    var isForeground by remember(lifecycle) {
        mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { owner, _ ->
            isForeground = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(artist, title, album, enabled) {
        videoUrl = null
        isVideoReady = false
        failed = false
        if (enabled) {
            // Defer TextureView/ExoPlayer spin-up until FullPlayer slide/fade transition settles
            kotlinx.coroutines.delay(380L)
            videoUrl = AnimatedArtworkRepository.resolveMotionVideoUrl(artist, title, album)
        }
    }

    val activeUrl = videoUrl
    if (activeUrl.isNullOrBlank() || failed) return

    val exoPlayer = remember(context) {
        runCatching { buildMemoryBoundedVideoPlayer(context) }.getOrNull()
    } ?: return

    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                isVideoReady = true
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                textureViewRef?.let { tv ->
                    applyCenterCropMatrix(tv, videoSize.width, videoSize.height)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                failed = true
                isVideoReady = false
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            runCatching {
                exoPlayer.removeListener(listener)
                textureViewRef?.let { exoPlayer.clearVideoTextureView(it) }
                textureViewRef = null
                exoPlayer.release()
            }
        }
    }

    LaunchedEffect(activeUrl, exoPlayer) {
        isVideoReady = false
        runCatching {
            exoPlayer.setMediaItem(MediaItem.fromUri(activeUrl))
            exoPlayer.prepare()
        }.onFailure {
            failed = true
            isVideoReady = false
        }
    }

    LaunchedEffect(isPlaying, isForeground, exoPlayer) {
        runCatching {
            exoPlayer.playWhenReady = isPlaying && isForeground
        }
    }

    val videoAlpha by animateFloatAsState(
        targetValue = if (isVideoReady && !failed) 1f else 0f,
        animationSpec = tween(420),
        label = "motion_art_alpha"
    )

    Box(modifier = modifier.fillMaxSize().graphicsLayer { alpha = videoAlpha }) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    textureViewRef = this
                    runCatching { exoPlayer.setVideoTextureView(this) }
                }
            },
            update = { view ->
                runCatching {
                    if (textureViewRef !== view) {
                        textureViewRef = view
                        exoPlayer.setVideoTextureView(view)
                    }
                    val sz = exoPlayer.videoSize
                    if (sz.width > 0 && sz.height > 0 && view.isAvailable) {
                        applyCenterCropMatrix(view, sz.width, sz.height)
                    }
                }
            },
            onRelease = { view ->
                if (textureViewRef === view) textureViewRef = null
                runCatching { exoPlayer.clearVideoTextureView(view) }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

private fun applyCenterCropMatrix(view: TextureView, videoW: Int, videoH: Int) {
    val vw = view.width.toFloat()
    val vh = view.height.toFloat()
    if (vw <= 0f || vh <= 0f || videoW <= 0 || videoH <= 0) return
    val scaleX = vw / videoW
    val scaleY = vh / videoH
    val scale = maxOf(scaleX, scaleY)
    val scaledW = videoW * scale
    val scaledH = videoH * scale
    val matrix = Matrix().apply {
        setScale(scaledW / vw, scaledH / vh, vw / 2f, vh / 2f)
    }
    view.setTransform(matrix)
}

@OptIn(UnstableApi::class)
private fun buildMemoryBoundedVideoPlayer(context: Context): ExoPlayer {
    val loadControl = DefaultLoadControl.Builder()
        .setAllocator(DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE))
        .setBufferDurationsMs(1500, 4500, 400, 800)
        .setTargetBufferBytes(5 * 1024 * 1024)
        .setPrioritizeTimeOverSizeThresholds(false)
        .setBackBuffer(0, false)
        .build()

    val renderersFactory = DefaultRenderersFactory(context)
        .setEnableDecoderFallback(true)

    val trackSelector = DefaultTrackSelector(context).apply {
        setParameters(
            buildUponParameters()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                .setMaxVideoSize(1080, 1080)
                .setMaxVideoBitrate(4_000_000)
        )
    }

    return ExoPlayer.Builder(context, renderersFactory)
        .setTrackSelector(trackSelector)
        .setLoadControl(loadControl)
        .build()
        .apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
            videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
        }
}
