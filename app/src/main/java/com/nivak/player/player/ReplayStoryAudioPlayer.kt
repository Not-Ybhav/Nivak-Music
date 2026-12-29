package com.nivak.player.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.nivak.player.data.addons.StreamTransportRegistry
import com.nivak.player.data.repository.MusicRepository
import com.nivak.player.data.sources.SourceManager
import com.nivak.player.data.stats.TopStatSong
import com.nivak.player.data.ytmusic.OnlineSearchFilter
import com.nivak.player.data.ytmusic.YtMusicClient
import com.nivak.player.domain.player.BestPartAnalyzer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Dual-deck background audio preview controller for Replay story slides.
 * Plays each slide's track starting from its most-replayed ("Best Part") position
 * without touching the main playback queue, history, stats, or scrobblers.
 */
@Singleton
@OptIn(UnstableApi::class)
class ReplayStoryAudioPlayer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sourceManager: SourceManager,
    private val ytMusicClient: YtMusicClient,
    private val musicRepository: MusicRepository
) {
    private data class ResolvedStoryClip(
        val trackKey: String,
        val uri: String,
        val headers: Map<String, String>,
        val startMs: Long
    )

    private class Deck(val player: ExoPlayer) {
        var trackKey: String? = null
        var activeSong: TopStatSong? = null
        var retriedFresh: Boolean = false
        var fadeJob: Job? = null
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val clipCache = ConcurrentHashMap<String, ResolvedStoryClip>()
    private val inFlightResolves = ConcurrentHashMap<String, CompletableDeferred<ResolvedStoryClip?>>()

    private val decks = arrayOfNulls<Deck>(2)
    private var liveDeckIdx = 0
    private var activeSlideJob: Job? = null
    private var preloadJob: Job? = null
    private var sessionToken: Long = 0L

    var isMuted: Boolean = false
        private set

    var isPaused: Boolean = false
        private set

    private fun ensureDecks(): Array<Deck> {
        for (i in 0..1) {
            if (decks[i] == null) {
                lateinit var holder: Deck
                val player = ExoPlayer.Builder(context)
                    .build()
                    .apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(C.USAGE_MEDIA)
                                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                                .build(),
                            false
                        )
                        repeatMode = Player.REPEAT_MODE_ONE
                        volume = 0f
                        addListener(object : Player.Listener {
                            override fun onPlayerError(error: PlaybackException) {
                                val song = holder.activeSong ?: return
                                if (!holder.retriedFresh && song.trackKey.startsWith("yt:")) {
                                    holder.retriedFresh = true
                                    clipCache.remove(song.trackKey)
                                    val vid = song.trackKey.removePrefix("yt:")
                                    scope.launch {
                                        val refreshed = resolveYouTubeClip(song, vid, forceRefresh = true)
                                            ?: return@launch
                                        if (holder.trackKey != song.trackKey) return@launch
                                        clipCache[song.trackKey] = refreshed
                                        loadDeckWithClip(holder, refreshed)
                                    }
                                }
                            }
                        })
                    }
                holder = Deck(player)
                decks[i] = holder
            }
        }
        return arrayOf(decks[0]!!, decks[1]!!)
    }

    private fun loadDeckWithClip(deck: Deck, resolved: ResolvedStoryClip) {
        val mergedHeaders = LinkedHashMap<String, String>()
        mergedHeaders.putAll(StreamTransportRegistry.headersFor(resolved.uri))
        mergedHeaders.putAll(resolved.headers)
        val httpFactory = OkHttpStreamDataSource.Factory(ytMusicClient.streamingHttpClient).apply {
            if (mergedHeaders.isNotEmpty()) {
                setDefaultRequestProperties(mergedHeaders)
            }
        }
        val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)
        val mediaSource = DefaultMediaSourceFactory(dataSourceFactory)
            .createMediaSource(MediaItem.fromUri(Uri.parse(resolved.uri)))

        deck.player.apply {
            stop()
            volume = 0f
            setMediaSource(mediaSource, resolved.startMs.coerceAtLeast(0L))
            playWhenReady = !isPaused
            prepare()
        }
        if (!isPaused) {
            fadeDeck(deck, if (isMuted) 0f else 1f, FADE_IN_MS)
        }
    }

    fun playSlideTrack(current: TopStatSong?, preloadNext: TopStatSong?) {
        val currentToken = sessionToken
        preloadJob?.cancel()
        if (preloadNext != null && preloadNext.trackKey != current?.trackKey) {
            preloadJob = scope.launch(Dispatchers.IO) {
                resolveClip(preloadNext)
            }
        }

        activeSlideJob?.cancel()
        if (current == null) {
            val activeDeck = decks[liveDeckIdx]
            if (activeDeck != null && activeDeck.trackKey != null) {
                fadeDeck(activeDeck, 0f, FADE_OUT_MS, pauseOnZero = true)
            }
            return
        }

        val currentDeck = decks[liveDeckIdx]
        if (currentDeck != null && currentDeck.trackKey == current.trackKey) {
            // Same song across consecutive slides — keep playing continuously without restarting
            if (!isPaused) {
                currentDeck.player.playWhenReady = true
                fadeDeck(currentDeck, if (isMuted) 0f else 1f, 240L)
            }
            return
        }

        activeSlideJob = scope.launch {
            val resolved = resolveClip(current) ?: return@launch
            if (currentToken != sessionToken) return@launch
            val pair = ensureDecks()
            val oldDeck = pair[liveDeckIdx]
            val nextIdx = 1 - liveDeckIdx
            val newDeck = pair[nextIdx]
            liveDeckIdx = nextIdx

            // Fade out the old deck immediately while preparing the new deck
            if (oldDeck.trackKey != null) {
                fadeDeck(oldDeck, 0f, FADE_OUT_MS, pauseOnZero = true)
            }

            newDeck.fadeJob?.cancel()
            newDeck.trackKey = current.trackKey
            newDeck.activeSong = current
            newDeck.retriedFresh = false
            loadDeckWithClip(newDeck, resolved)
        }
    }

    fun setMuted(muted: Boolean) {
        isMuted = muted
        val deck = decks[liveDeckIdx] ?: return
        if (deck.trackKey != null && !isPaused) {
            fadeDeck(deck, if (muted) 0f else 1f, 200L)
        } else {
            deck.player.volume = if (muted) 0f else 1f
        }
    }

    fun setPaused(paused: Boolean) {
        isPaused = paused
        val deck = decks[liveDeckIdx] ?: return
        if (deck.trackKey == null) return
        if (paused) {
            fadeDeck(deck, 0f, 160L, pauseOnZero = true)
        } else {
            deck.player.playWhenReady = true
            fadeDeck(deck, if (isMuted) 0f else 1f, 220L)
        }
    }

    fun stopAndRelease() {
        sessionToken++
        activeSlideJob?.cancel()
        preloadJob?.cancel()
        isPaused = false
        for (i in 0..1) {
            decks[i]?.let { d ->
                d.fadeJob?.cancel()
                d.trackKey = null
                runCatching {
                    d.player.stop()
                    d.player.release()
                }
            }
            decks[i] = null
        }
    }

    private fun fadeDeck(deck: Deck, targetVolume: Float, durationMs: Long, pauseOnZero: Boolean = false) {
        deck.fadeJob?.cancel()
        val p = deck.player
        if (durationMs <= 0L) {
            p.volume = targetVolume
            if (pauseOnZero && targetVolume <= 0f) p.playWhenReady = false
            return
        }
        deck.fadeJob = scope.launch {
            val startVol = p.volume.coerceIn(0f, 1f)
            val steps = 12
            val stepDelay = (durationMs / steps).coerceAtLeast(12L)
            for (s in 1..steps) {
                val frac = s / steps.toFloat()
                p.volume = (startVol + (targetVolume - startVol) * frac).coerceIn(0f, 1f)
                delay(stepDelay)
            }
            p.volume = targetVolume
            if (pauseOnZero && targetVolume <= 0f) {
                p.playWhenReady = false
                p.pause()
                deck.trackKey = null
            }
        }
    }

    private suspend fun resolveClip(song: TopStatSong): ResolvedStoryClip? = withContext(Dispatchers.IO) {
        clipCache[song.trackKey]?.let { return@withContext it }

        val existing = inFlightResolves[song.trackKey]
        if (existing != null) return@withContext existing.await()

        val deferred = CompletableDeferred<ResolvedStoryClip?>()
        val prev = inFlightResolves.putIfAbsent(song.trackKey, deferred)
        if (prev != null) return@withContext prev.await()

        val result = runCatching {
            when {
                song.trackKey.startsWith("local:") -> resolveLocalClip(song)
                song.trackKey.startsWith("yt:") -> resolveYouTubeClip(song, song.trackKey.removePrefix("yt:"))
                else -> resolveFallbackSearchClip(song)
            }
        }.getOrNull()

        if (result != null) {
            clipCache[song.trackKey] = result
        }
        deferred.complete(result)
        inFlightResolves.remove(song.trackKey, deferred)
        result
    }

    private suspend fun resolveLocalClip(song: TopStatSong): ResolvedStoryClip? {
        val localId = song.trackKey.removePrefix("local:").toLongOrNull() ?: return null
        val all = musicRepository.allSongs.first()
        val match = all.firstOrNull { it.id == localId }
            ?: all.firstOrNull {
                it.title.equals(song.title, ignoreCase = true) &&
                    it.artist.equals(song.artist, ignoreCase = true)
            }
            ?: return null
        val hookMs = fallbackHookStartMs(match.durationMs)
        return ResolvedStoryClip(
            trackKey = song.trackKey,
            uri = match.contentUri,
            headers = emptyMap(),
            startMs = hookMs
        )
    }

    private suspend fun resolveYouTubeClip(
        song: TopStatSong,
        videoId: String,
        forceRefresh: Boolean = false
    ): ResolvedStoryClip? = coroutineScope {
        if (videoId.length != 11) return@coroutineScope null
        val streamDeferred = async {
            sourceManager.resolveBuiltInStream(videoId, forceRefresh = forceRefresh).getOrNull()
        }
        // Short timeout so slow heatmap scraping never stalls Replay story audio past the slide timer
        val heatmapDeferred = async {
            withTimeoutOrNull(1_400L) {
                runCatching { ytMusicClient.fetchWebHeatmap(videoId) }.getOrNull()
            }
        }

        val stream = streamDeferred.await() ?: return@coroutineScope null
        val heat = heatmapDeferred.await()
        val durMs = heat?.durationMs?.takeIf { it > 0L } ?: 180_000L

        val bestMs = heat?.let { BestPartAnalyzer.peakMs(it, durMs) } ?: fallbackHookStartMs(durMs)
        ResolvedStoryClip(
            trackKey = song.trackKey,
            uri = stream.url,
            headers = stream.headers,
            startMs = bestMs
        )
    }

    private suspend fun resolveFallbackSearchClip(song: TopStatSong): ResolvedStoryClip? {
        val query = "${song.title} ${song.artist}".trim()
        if (query.isBlank()) return null
        val found = sourceManager.searchBuiltIn(query, filter = OnlineSearchFilter.SONGS).getOrNull()
        val item = found?.songs?.firstOrNull() ?: found?.topResult ?: return null
        return resolveYouTubeClip(song, item.id)
    }

    private fun fallbackHookStartMs(durationMs: Long): Long {
        if (durationMs <= 0L) return 35_000L
        if (durationMs <= 45_000L) return (durationMs * 0.25f).toLong().coerceAtLeast(0L)
        return (durationMs * 0.34f).toLong().coerceIn(22_000L, (durationMs - 25_000L).coerceAtLeast(22_000L))
    }

    companion object {
        private const val FADE_IN_MS = 450L
        private const val FADE_OUT_MS = 380L
    }
}
