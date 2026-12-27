package com.nivak.player.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.palette.graphics.Palette
import com.nivak.player.domain.model.PlaybackUiState
import com.nivak.player.domain.model.Song
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Serialized Glance widget state & artwork cache updater driving all 12 responsive widgets.
 */
@Singleton
class NivakWidgetUpdater @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val updateMutex = Mutex()
    private val colorCache = ConcurrentHashMap<String, Int>()
    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    private val widgets: List<GlanceAppWidget> by lazy {
        listOf(
            NivakAlbumArtWidget(),
            NivakMiniPlayerWidget(),
            NivakMusicBarWidget(),
            NivakPlaybackCapsuleWidget(),
            NivakPlaybackCommandWidget(),
            NivakPlaybackDeckWidget(),
            NivakPlaybackSpotlightWidget(),
            NivakNowPlayingCardWidget(),
            NivakArtworkNowPlayingWidget(),
            NivakRecentlyPlayedWidget(),
            NivakUpNextWidget(),
            NivakInsightsWidget()
        )
    }

    @Volatile
    private var lastSignature: String = ""

    @Volatile
    private var lastUpdateAtMs: Long = 0L

    fun scheduleUpdate(
        playbackState: PlaybackUiState,
        allSongs: List<Song> = emptyList(),
        recentlyPlayed: List<Song> = emptyList(),
        force: Boolean = false
    ) {
        val song = playbackState.currentSong
        val posBucket = if (playbackState.durationMs > 0L) {
            ((playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()) * 40f).toInt()
        } else 0
        val sig = "${song?.id}|${playbackState.isPlaying}|${playbackState.currentIndex}|${playbackState.queue.size}|${recentlyPlayed.firstOrNull()?.id}|$posBucket"
        val now = System.currentTimeMillis()
        if (!force && sig == lastSignature && now - lastUpdateAtMs < 1500L) return
        lastSignature = sig
        lastUpdateAtMs = now

        scope.launch {
            updateMutex.withLock {
                runCatching { pushNow(playbackState, allSongs, recentlyPlayed) }
            }
        }
    }

    private suspend fun pushNow(
        playbackState: PlaybackUiState,
        allSongs: List<Song>,
        recentlyPlayed: List<Song>
    ) {
        val manager = GlanceAppWidgetManager(context)
        val activeWidgetPairs: List<Pair<GlanceAppWidget, List<GlanceId>>> = widgets.mapNotNull { widget ->
            val ids = runCatching { manager.getGlanceIds(widget::class.java) }.getOrDefault(emptyList())
            if (ids.isEmpty()) null else widget to ids
        }
        if (activeWidgetPairs.isEmpty()) return

        val song = playbackState.currentSong
        val artFilePath = resolveAndCacheArtFile(song?.artworkUri)
        val dominant = artFilePath?.let { extractDominantColor(it) }
        val duration = playbackState.durationMs.coerceAtLeast(1L)
        val posFraction = if (song != null && playbackState.durationMs > 0L) {
            (playbackState.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        } else 0f

        val recentItems = recentlyPlayed.take(8).map { s ->
            WidgetMediaItem(
                id = s.id.toString(),
                title = s.title,
                subtitle = s.artist,
                artPath = resolveAndCacheArtFile(s.artworkUri),
                queueIndex = -1
            )
        }

        val curIdx = playbackState.currentIndex.coerceAtLeast(0)
        val upNextItems = if (playbackState.queue.size > curIdx + 1) {
            playbackState.queue.drop(curIdx + 1).take(8).mapIndexed { offset, s ->
                WidgetMediaItem(
                    id = s.id.toString(),
                    title = s.title,
                    subtitle = s.artist,
                    artPath = resolveAndCacheArtFile(s.artworkUri),
                    queueIndex = curIdx + 1 + offset
                )
            }
        } else emptyList()

        val insights = buildInsightsState(allSongs, recentlyPlayed)
        val recentJson = WidgetJsonCodec.encodeMediaItems(recentItems)
        val upNextJson = WidgetJsonCodec.encodeMediaItems(upNextItems)
        val insightsJson = WidgetJsonCodec.encodeInsights(insights)

        for ((widget, glanceIds) in activeWidgetPairs) {
            for (gid in glanceIds) {
                runCatching {
                    updateAppWidgetState(context, PreferencesGlanceStateDefinition, gid) { prefs ->
                        prefs.toMutablePreferences().apply {
                            this[NivakWidgetKeys.IS_AVAILABLE] = song != null
                            this[NivakWidgetKeys.CURRENT_MEDIA_ID] = song?.id?.toString().orEmpty()
                            this[NivakWidgetKeys.TRACK_TITLE] = song?.title.orEmpty()
                            this[NivakWidgetKeys.TRACK_ARTIST] = song?.artist.orEmpty()
                            this[NivakWidgetKeys.IS_PLAYING] = playbackState.isPlaying
                            if (artFilePath != null) {
                                this[NivakWidgetKeys.ART_PATH] = artFilePath
                            } else {
                                remove(NivakWidgetKeys.ART_PATH)
                            }
                            if (dominant != null) {
                                this[NivakWidgetKeys.DOMINANT_COLOR] = dominant
                            } else {
                                remove(NivakWidgetKeys.DOMINANT_COLOR)
                            }
                            this[NivakWidgetKeys.PLAYBACK_POSITION] = posFraction
                            this[NivakWidgetKeys.RECENT_ITEMS_JSON] = recentJson
                            this[NivakWidgetKeys.UP_NEXT_ITEMS_JSON] = upNextJson
                            this[NivakWidgetKeys.INSIGHTS_JSON] = insightsJson
                        }
                    }
                    widget.update(context, gid)
                }
            }
        }
    }

    private fun buildInsightsState(allSongs: List<Song>, recentlyPlayed: List<Song>): WidgetInsightsState {
        val pool = (allSongs + recentlyPlayed).distinctBy { it.id }
        val totalPlays = pool.sumOf { it.playCount.coerceAtLeast(0) }
        val totalMs = pool.sumOf { it.durationMs.coerceAtLeast(0L) * it.playCount.coerceAtLeast(0) }
        val totalMins = (totalMs / 60_000L).coerceAtLeast(0L)
        val hours = totalMins / 60L
        val mins = totalMins % 60L
        val timeText = when {
            hours > 0L -> "${hours}h ${mins}m"
            totalMins > 0L -> "${totalMins}m"
            else -> "0m"
        }

        val topSong = pool.filter { it.playCount > 0 }.maxByOrNull { it.playCount }
        val topSongSummary = topSong?.let {
            "Top song: ${it.title} • ${it.artist} (${it.playCount} plays)"
        }

        val topArtists = pool
            .filter { it.playCount > 0 && it.artist.isNotBlank() && !it.artist.equals("Unknown Artist", ignoreCase = true) }
            .groupBy { it.artist }
            .mapValues { (_, list) -> list.sumOf { it.playCount } }
            .entries
            .sortedByDescending { it.value }
            .take(4)
            .map { it.key }

        val topGenres = pool
            .filter { it.playCount > 0 && it.genre.isNotBlank() && !it.genre.equals("Unknown", ignoreCase = true) }
            .groupBy { it.genre }
            .mapValues { (_, list) -> list.sumOf { it.playCount } }
            .entries
            .sortedByDescending { it.value }
            .take(4)
            .map { it.key }

        val recs = pool.sortedByDescending { it.playCount }.take(3).map { "${it.title} — ${it.artist}" }

        return WidgetInsightsState(
            listeningTime = timeText,
            totalPlays = totalPlays.toString(),
            topSongSummary = topSongSummary,
            topArtists = topArtists,
            topGenres = topGenres,
            recommendations = recs
        )
    }

    private fun resolveAndCacheArtFile(uriStr: String?): String? {
        if (uriStr.isNullOrBlank()) return null
        val dir = File(context.cacheDir, "widget_art").apply { mkdirs() }
        val key = uriStr.hashCode().toUInt().toString(16)
        val outFile = File(dir, "$key.jpg")
        if (outFile.exists() && outFile.length() > 128L) {
            return outFile.absolutePath
        }

        val bytes: ByteArray? = when {
            uriStr.startsWith("http://") || uriStr.startsWith("https://") -> {
                runCatching {
                    httpClient.newCall(Request.Builder().url(uriStr).build()).execute().use { resp ->
                        if (resp.isSuccessful) resp.body?.bytes() else null
                    }
                }.getOrNull()
            }
            uriStr.startsWith("file://") -> {
                runCatching { Uri.parse(uriStr).path?.let(::File)?.takeIf { it.isFile }?.readBytes() }.getOrNull()
            }
            uriStr.startsWith("/") -> {
                runCatching { File(uriStr).takeIf { it.isFile }?.readBytes() }.getOrNull()
            }
            else -> {
                runCatching {
                    context.contentResolver.openInputStream(Uri.parse(uriStr))?.use { it.readBytes() }
                }.getOrNull()
            }
        }
        if (bytes == null || bytes.isEmpty()) return null

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / sample > 512 && bounds.outHeight / sample > 512) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        runCatching {
            FileOutputStream(outFile).use { fos ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }
            trimWidgetArtCache(dir)
        }.also { bmp.recycle() }

        return outFile.takeIf { it.exists() && it.length() > 128L }?.absolutePath
    }

    private fun trimWidgetArtCache(dir: File) {
        val files = dir.listFiles() ?: return
        if (files.size <= 48) return
        files.sortedBy { it.lastModified() }.take(files.size - 40).forEach { runCatching { it.delete() } }
    }

    private fun extractDominantColor(filePath: String): Int? {
        colorCache[filePath]?.let { return it }
        val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
        val bmp = runCatching { BitmapFactory.decodeFile(filePath, opts) }.getOrNull() ?: return null
        return try {
            val palette = Palette.from(bmp).generate()
            val chosen = palette.vibrantSwatch?.rgb
                ?: palette.lightVibrantSwatch?.rgb
                ?: palette.mutedSwatch?.rgb
                ?: palette.dominantSwatch?.rgb
            if (chosen != null) colorCache[filePath] = chosen
            chosen
        } finally {
            bmp.recycle()
        }
    }
}
