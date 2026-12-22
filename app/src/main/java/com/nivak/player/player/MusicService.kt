package com.nivak.player.player

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.nivak.player.MainActivity
import com.nivak.player.NivakApplication
import com.nivak.player.R
import com.nivak.player.data.preferences.PlaybackStateStore
import com.nivak.player.data.preferences.SettingsDataStore
import com.nivak.player.data.streaming.TdLibManager
import com.nivak.player.data.repository.MusicRepository
import com.nivak.player.domain.model.AppSettings
import com.nivak.player.domain.model.RepeatModeState
import com.nivak.player.domain.model.Song
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@AndroidEntryPoint
class MusicService : MediaSessionService() {

    @Inject lateinit var musicRepository: MusicRepository
    @Inject lateinit var playbackStateStore: PlaybackStateStore
    @Inject lateinit var settingsDataStore: SettingsDataStore
    @Inject lateinit var equalizerManager: EqualizerManager
    @Inject lateinit var tdLibManager: TdLibManager
    @Inject lateinit var autoMixStateHolder: AutoMixStateHolder

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaSession: MediaSession? = null

    private lateinit var audioAttributes: AudioAttributes
    private lateinit var activePlayer: ExoPlayer
    private lateinit var standbyPlayer: ExoPlayer

    private var currentSettings: AppSettings = AppSettings()
    private var autoMixMonitorJob: Job? = null
    private var crossfadeJob: Job? = null
    private var isCrossfading = false
    private var crossfadeGeneration = 0L
    private var pausedAtEndDuringCrossfade = false
    private var activeCrossfadeIncoming: ExoPlayer? = null
    private var eqAttachJob: Job? = null
    private var standbyPreparedMediaId: String? = null
    private var standbyPreparedIndex: Int = C.INDEX_UNSET
    private var standbyQueueSignature: Int = 0
    private var isStandbyReady = false

    private val activeListener = object : Player.Listener {
        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            attachEq(audioSessionId)
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!isCrossfading) return
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                // Outgoing player hit pauseAtEndOfMediaItems sentinel — NEVER abort! Finish into incoming track.
                pausedAtEndDuringCrossfade = true
                return
            }
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
                // User explicitly pressed Pause during blend — abort cleanly.
                abortCrossfade(restoreVolume = true)
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying && isCrossfading) {
                if (pausedAtEndDuringCrossfade || isOutgoingNearEnd()) {
                    pausedAtEndDuringCrossfade = true
                    val outgoing = activePlayer
                    val incoming = activeCrossfadeIncoming
                    if (incoming != null) {
                        crossfadeJob?.cancel()
                        crossfadeJob = null
                        serviceScope.launch {
                            if (activeCrossfadeIncoming === incoming && isCrossfading) {
                                completeRoleSwap(oldActive = outgoing, newActive = incoming)
                            }
                        }
                    }
                    return
                }
                if (!activePlayer.playWhenReady) {
                    // Only abort when playWhenReady actually went false (genuine user pause / focus loss)
                    abortCrossfade(restoreVolume = true)
                }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED && isCrossfading) {
                val outgoing = activePlayer
                val incoming = activeCrossfadeIncoming
                if (incoming != null) {
                    crossfadeJob?.cancel()
                    crossfadeJob = null
                    serviceScope.launch {
                        if (activeCrossfadeIncoming === incoming && isCrossfading) {
                            completeRoleSwap(oldActive = outgoing, newActive = incoming)
                        }
                    }
                }
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK && isCrossfading) {
                abortCrossfade(restoreVolume = true)
            } else if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                clearStandby()
            }
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
                if (isCrossfading) abortCrossfade(restoreVolume = true)
                clearStandby()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (!isCrossfading) {
                clearStandby()
            }
        }
    }

    private val standbyListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            isStandbyReady = playbackState == Player.STATE_READY
        }

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            isStandbyReady = false
            autoMixStateHolder.updateStatusText("Standby err: ${error.errorCodeName}")
            clearStandby()
        }
    }

    override fun onCreate() {
        super.onCreate()

        audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        activePlayer = buildExoPlayer(handleAudioFocus = false)
        standbyPlayer = buildExoPlayer(handleAudioFocus = false)

        activePlayer.addListener(activeListener)
        standbyPlayer.addListener(standbyListener)

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(NivakApplication.PLAYBACK_CHANNEL_ID)
            .setChannelName(R.string.notification_channel_name)
            .build()
        notificationProvider.setSmallIcon(R.drawable.ic_nivak_launcher)
        setMediaNotificationProvider(notificationProvider)

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaSession = MediaSession.Builder(this, activePlayer)
            .setSessionActivity(sessionActivity)
            .setCallback(NivakSessionCallback())
            .build()

        serviceScope.launch {
            settingsDataStore.settings.collect { settings ->
                currentSettings = settings
                val shouldPauseAtEnd = !settings.gaplessPlayback && !settings.autoMixEnabled && settings.crossfadeSeconds == 0
                activePlayer.pauseAtEndOfMediaItems = shouldPauseAtEnd
                standbyPlayer.pauseAtEndOfMediaItems = shouldPauseAtEnd
                if (activePlayer.audioSessionId > 0) {
                    attachEq(activePlayer.audioSessionId)
                }
                if (effectiveFadeSeconds(settings) <= 0 && isCrossfading) {
                    abortCrossfade(restoreVolume = true)
                }
            }
        }

        startAutoMixMonitor()
    }

    private fun buildExoPlayer(handleAudioFocus: Boolean): ExoPlayer {
        val renderersFactory = DefaultRenderersFactory(this)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)

        val defaultFactory = DefaultDataSource.Factory(this)
        val tdLibFactory = TdLibDataSource.Factory(tdLibManager)
        val routingFactory = DataSource.Factory {
            val defaultSource = defaultFactory.createDataSource()
            val tdLibSource = tdLibFactory.createDataSource()
            object : DataSource {
                private var active: DataSource? = null
                override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) {
                    defaultSource.addTransferListener(transferListener)
                    tdLibSource.addTransferListener(transferListener)
                }
                override fun open(dataSpec: androidx.media3.datasource.DataSpec): Long {
                    val chosen = if (dataSpec.uri.scheme == "tdlib") tdLibSource else defaultSource
                    active = chosen
                    return chosen.open(dataSpec)
                }
                override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
                    active?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT
                override fun getUri(): android.net.Uri? = active?.uri
                override fun getResponseHeaders(): Map<String, List<String>> =
                    active?.responseHeaders ?: emptyMap()
                override fun close() {
                    active?.close()
                    active = null
                }
            }
        }

        return ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(routingFactory))
            .setAudioAttributes(audioAttributes, handleAudioFocus)
            .setHandleAudioBecomingNoisy(handleAudioFocus)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
    }

    private fun attachEq(audioSessionId: Int, delayMs: Long = 0L) {
        if (audioSessionId <= 0) return
        eqAttachJob?.cancel()
        eqAttachJob = serviceScope.launch {
            if (delayMs > 0L) delay(delayMs)
            runCatching {
                val s = settingsDataStore.settings.first()
                if (!s.equalizerEnabled && s.bassBoostStrength <= 0 && s.virtualizerStrength <= 0) {
                    // Never allocate native AudioEffect instances unnecessarily during dual-player swaps
                    equalizerManager.release()
                    return@launch
                }
                equalizerManager.attachToSession(
                    audioSessionId = audioSessionId,
                    enabled = s.equalizerEnabled,
                    presetIndex = s.equalizerPresetIndex,
                    bandLevelsMb = s.equalizerBandLevelsMb,
                    bassBoostStrength = s.bassBoostStrength,
                    virtualizerStrength = s.virtualizerStrength
                )
            }
        }
    }

    private fun effectiveFadeSeconds(settings: AppSettings): Int =
        if (settings.autoMixEnabled) settings.autoMixStyle.defaultSeconds.coerceIn(2, 12)
        else settings.crossfadeSeconds.coerceIn(0, 12)

    private fun computeQueueSignature(player: ExoPlayer): Int {
        var hash = player.mediaItemCount
        for (i in 0 until player.mediaItemCount) {
            hash = 31 * hash + player.getMediaItemAt(i).mediaId.hashCode()
        }
        return hash
    }

    private fun startAutoMixMonitor() {
        autoMixMonitorJob?.cancel()
        autoMixMonitorJob = serviceScope.launch {
            while (isActive) {
                // Back off polling significantly when idle/paused to save battery on all devices
                val nextDelayMs = if (!isCrossfading && (!activePlayer.isPlaying || effectiveFadeSeconds(currentSettings) <= 0)) {
                    1000L
                } else {
                    200L
                }
                delay(nextDelayMs)
                runCatching {
                    if (isCrossfading) return@runCatching
                    val fadeSec = effectiveFadeSeconds(currentSettings)
                    if (fadeSec <= 0) {
                        if (standbyPreparedMediaId != null) clearStandby()
                        autoMixStateHolder.updateStatusText("")
                        return@runCatching
                    }
                    if (autoMixStateHolder.sleepEndOfTrack) {
                        if (standbyPreparedMediaId != null) clearStandby()
                        autoMixStateHolder.updateStatusText("Paused (Sleep timer)")
                        return@runCatching
                    }
                    val count = activePlayer.mediaItemCount
                    if (count < 2) {
                        autoMixStateHolder.updateStatusText("Need 2+ tracks")
                        return@runCatching
                    }
                    if (activePlayer.repeatMode == Player.REPEAT_MODE_ONE) {
                        autoMixStateHolder.updateStatusText("Paused (Loop One)")
                        return@runCatching
                    }
                    if (!activePlayer.isPlaying) {
                        autoMixStateHolder.updateStatusText("Ready (${fadeSec}s)")
                        return@runCatching
                    }

                    val timeline = activePlayer.currentTimeline
                    val currentIndex = activePlayer.currentMediaItemIndex
                    if (timeline.isEmpty || currentIndex !in 0 until timeline.windowCount || currentIndex !in 0 until count) {
                        autoMixStateHolder.updateStatusText("Waiting for queue")
                        return@runCatching
                    }
                    val nextIndex = timeline.getNextWindowIndex(
                        currentIndex,
                        activePlayer.repeatMode,
                        activePlayer.shuffleModeEnabled
                    )
                    if (nextIndex == C.INDEX_UNSET || nextIndex == currentIndex || nextIndex !in 0 until count) {
                        autoMixStateHolder.updateStatusText("Last track")
                        return@runCatching
                    }

                    val durationMs = activePlayer.duration
                    if (durationMs == C.TIME_UNSET || durationMs <= 6000L) {
                        autoMixStateHolder.updateStatusText("Track too short")
                        return@runCatching
                    }
                    val positionMs = activePlayer.currentPosition.coerceAtLeast(0L)
                    val remainingMs = (durationMs - positionMs).coerceAtLeast(0L)
                    val fadeWindowMs = (fadeSec * 1000L).coerceAtMost(durationMs / 2L).coerceAtLeast(1500L)

                    val nextItem = activePlayer.getMediaItemAt(nextIndex)
                    val queueSig = computeQueueSignature(activePlayer)

                    // Pre-load & buffer upcoming track onto standbyPlayer well ahead of blend window
                    if (remainingMs <= fadeWindowMs + 10_000L &&
                        (standbyPreparedMediaId != nextItem.mediaId || standbyQueueSignature != queueSig || standbyPreparedIndex != nextIndex)
                    ) {
                        prepareStandby(nextIndex, nextItem.mediaId, queueSig)
                    }

                    // Trigger real dual-player overlapping equal-power crossfade as soon as standby is ready
                    val standbyActuallyReady = isStandbyReady || standbyPlayer.playbackState == Player.STATE_READY
                    if (remainingMs <= fadeWindowMs + 10_000L && !standbyActuallyReady) {
                        autoMixStateHolder.updateStatusText("Buffering next…")
                    } else if (remainingMs > fadeWindowMs) {
                        autoMixStateHolder.updateStatusText("Armed (${fadeSec}s blend)")
                    }
                    if (remainingMs in 1L..fadeWindowMs &&
                        standbyPreparedMediaId == nextItem.mediaId &&
                        standbyPlayer.currentMediaItem?.mediaId == nextItem.mediaId &&
                        standbyActuallyReady
                    ) {
                        android.util.Log.d("NivakAutoMix", "Starting blend into ${nextItem.mediaId} (${remainingMs}ms left)")
                        beginDualPlayerCrossfade(
                            durationMs = remainingMs.coerceAtMost(fadeWindowMs),
                            expectedIncomingId = nextItem.mediaId
                        )
                    }
                }.onFailure { err ->
                    autoMixStateHolder.updateStatusText("Err: ${err.javaClass.simpleName}")
                }
            }
        }
    }

    private fun prepareStandby(nextIndex: Int, nextMediaId: String, queueSig: Int) {
        runCatching {
            val count = activePlayer.mediaItemCount
            val items = List(count) { i -> activePlayer.getMediaItemAt(i) }
            isStandbyReady = false
            standbyPreparedMediaId = nextMediaId
            standbyPreparedIndex = nextIndex
            standbyQueueSignature = queueSig

            standbyPlayer.stop()
            standbyPlayer.clearMediaItems()
            standbyPlayer.volume = 0f
            standbyPlayer.playWhenReady = false
            standbyPlayer.repeatMode = activePlayer.repeatMode
            standbyPlayer.shuffleModeEnabled = activePlayer.shuffleModeEnabled
            standbyPlayer.setMediaItems(items, nextIndex, 0L)
            standbyPlayer.prepare()
            android.util.Log.d("NivakAutoMix", "Prepared standby index=$nextIndex id=$nextMediaId")
        }.onFailure { err ->
            autoMixStateHolder.updateStatusText("Prep err: ${err.javaClass.simpleName}")
            clearStandby()
        }
    }

    private fun isOutgoingNearEnd(): Boolean {
        val dur = activePlayer.duration
        if (dur == C.TIME_UNSET || dur <= 0L) return false
        val remaining = (dur - activePlayer.currentPosition.coerceAtLeast(0L)).coerceAtLeast(0L)
        return remaining <= 2000L
    }

    private fun beginDualPlayerCrossfade(durationMs: Long, expectedIncomingId: String) {
        if (isCrossfading) return
        // Finish slightly before outgoing EOF so pauseAtEndOfMediaItems sentinel doesn't race t=1f
        val blendMs = (durationMs - 250L).coerceIn(1000L, 12_000L)
        val myGen = ++crossfadeGeneration
        isCrossfading = true
        pausedAtEndDuringCrossfade = false

        val outgoing = activePlayer
        val incoming = standbyPlayer
        activeCrossfadeIncoming = incoming

        crossfadeJob?.cancel()
        crossfadeJob = serviceScope.launch {
            runCatching {
                // Prevent outgoing from auto-advancing into the incoming track during the blend!
                outgoing.pauseAtEndOfMediaItems = true
                incoming.pauseAtEndOfMediaItems = false
                incoming.volume = 0f
                incoming.playWhenReady = true
                incoming.play()
                autoMixStateHolder.updateMixing(isMixing = true, progress = 0f)

                val startMs = SystemClock.elapsedRealtime()
                while (isActive && isCrossfading && crossfadeGeneration == myGen) {
                    if (pausedAtEndDuringCrossfade || outgoing.playbackState == Player.STATE_ENDED) {
                        // Outgoing reached EOF — complete forward cleanly into incoming track!
                        break
                    }
                    if (!outgoing.isPlaying && !outgoing.playWhenReady) {
                        if (isOutgoingNearEnd()) {
                            break
                        }
                        abortCrossfade(restoreVolume = true)
                        return@launch
                    }
                    if (incoming.currentMediaItem?.mediaId != expectedIncomingId) {
                        abortCrossfade(restoreVolume = true)
                        return@launch
                    }
                    val elapsed = SystemClock.elapsedRealtime() - startMs
                    val t = (elapsed.toFloat() / blendMs.toFloat()).coerceIn(0f, 1f)
                    val outGain = cos(t * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
                    val inGain = sin(t * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
                    outgoing.volume = outGain
                    incoming.volume = inGain
                    autoMixStateHolder.updateMixing(isMixing = true, progress = t)
                    if (t >= 1f) break
                    delay(40L)
                }

                if (isCrossfading && crossfadeGeneration == myGen) {
                    completeRoleSwap(oldActive = outgoing, newActive = incoming)
                }
            }.onFailure { err ->
                autoMixStateHolder.updateStatusText("Mix err: ${err.javaClass.simpleName}")
                abortCrossfade(restoreVolume = true)
            }
        }
    }

    private fun completeRoleSwap(oldActive: ExoPlayer, newActive: ExoPlayer) {
        // Safe swap order adapted from Obsidian Music CrossfadeEngine:
        // 1. Mark non-crossfading first so re-entrant callbacks cannot double-swap.
        // 2. Sync playback mode & volume onto newActive, transfer listeners & MediaSession.
        // 3. Mute & stop oldActive (keep volume at 0f until next prepareStandby).
        // 4. Defer Equalizer AudioEffect attachment so it never races the player handoff.
        crossfadeGeneration++
        isCrossfading = false
        pausedAtEndDuringCrossfade = false
        activeCrossfadeIncoming = null
        standbyPreparedMediaId = null
        standbyPreparedIndex = C.INDEX_UNSET
        standbyQueueSignature = 0
        isStandbyReady = false

        runCatching {
            oldActive.removeListener(activeListener)
            newActive.removeListener(standbyListener)

            newActive.repeatMode = oldActive.repeatMode
            newActive.shuffleModeEnabled = oldActive.shuffleModeEnabled
            newActive.pauseAtEndOfMediaItems = false
            newActive.volume = 1f
            newActive.playWhenReady = true
            if (newActive.playbackState == Player.STATE_READY && !newActive.isPlaying) {
                newActive.play()
            }

            newActive.addListener(activeListener)
            oldActive.addListener(standbyListener)

            activePlayer = newActive
            standbyPlayer = oldActive

            // Keep oldActive silenced & prevented from auto-advancing while Media3 swaps session
            oldActive.volume = 0f
            oldActive.playWhenReady = false

            mediaSession?.setPlayer(newActive)
            autoMixStateHolder.markSwapped()
            android.util.Log.d("NivakAutoMix", "Swapped active player to ${newActive.currentMediaItem?.mediaId}")

            val newSessionId = newActive.audioSessionId
            serviceScope.launch {
                delay(120L)
                runCatching {
                    oldActive.pauseAtEndOfMediaItems = false
                    oldActive.stop()
                    oldActive.clearMediaItems()
                    oldActive.volume = 0f
                }
                if (newSessionId > 0) {
                    attachEq(newSessionId, delayMs = 150L)
                }
            }
        }.onFailure {
            abortCrossfade(restoreVolume = true)
        }
    }

    private fun abortCrossfade(restoreVolume: Boolean) {
        crossfadeGeneration++
        crossfadeJob?.cancel()
        crossfadeJob = null
        isCrossfading = false
        pausedAtEndDuringCrossfade = false
        activeCrossfadeIncoming = null
        runCatching {
            val shouldPauseAtEnd = !currentSettings.gaplessPlayback &&
                !currentSettings.autoMixEnabled &&
                currentSettings.crossfadeSeconds == 0
            activePlayer.pauseAtEndOfMediaItems = shouldPauseAtEnd
        }
        clearStandby()
        if (restoreVolume) {
            runCatching { activePlayer.volume = 1f }
        }
        autoMixStateHolder.reset()
    }

    private fun clearStandby() {
        isStandbyReady = false
        standbyPreparedMediaId = null
        standbyPreparedIndex = C.INDEX_UNSET
        standbyQueueSignature = 0
        runCatching {
            standbyPlayer.playWhenReady = false
            standbyPlayer.volume = 0f
            standbyPlayer.stop()
            standbyPlayer.clearMediaItems()
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val currentPlayer = mediaSession?.player
        if (currentPlayer == null || !currentPlayer.playWhenReady || currentPlayer.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        autoMixMonitorJob?.cancel()
        crossfadeJob?.cancel()
        eqAttachJob?.cancel()
        autoMixStateHolder.reset()
        equalizerManager.release()
        mediaSession?.release()
        mediaSession = null
        runCatching { activePlayer.release() }
        runCatching { standbyPlayer.release() }
        serviceScope.cancel()
        super.onDestroy()
    }

    private inner class NivakSessionCallback : MediaSession.Callback {

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
            serviceScope.launch {
                try {
                    val saved = playbackStateStore.load()
                    val songs = musicRepository.getSongsByIds(saved.queueIds)
                    if (songs.isEmpty()) {
                        future.setException(IllegalStateException("No saved queue to resume"))
                        return@launch
                    }
                    val items = songs.map { it.toMediaItem() }
                    val startIndex = saved.currentIndex.coerceIn(0, items.lastIndex)
                    activePlayer.shuffleModeEnabled = saved.shuffleEnabled
                    activePlayer.repeatMode = when (saved.repeatMode) {
                        RepeatModeState.OFF -> Player.REPEAT_MODE_OFF
                        RepeatModeState.ONE -> Player.REPEAT_MODE_ONE
                        RepeatModeState.ALL -> Player.REPEAT_MODE_ALL
                    }
                    future.set(
                        MediaSession.MediaItemsWithStartPosition(
                            items,
                            startIndex,
                            saved.positionMs
                        )
                    )
                } catch (e: Exception) {
                    future.setException(e)
                }
            }
            return future
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> {
            return Futures.immediateFuture(mediaItems.toMutableList())
        }
    }

    companion object {
        fun Song.toMediaItem(): MediaItem {
            val extras = Bundle().apply {
                putLong("song_id", id)
                putString("codec", codec)
                putInt("bitrate_kbps", bitrateKbps)
                putInt("sample_rate_hz", sampleRateHz)
                putInt("bit_depth", bitDepth)
            }
            val metadata = MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setAlbumArtist(albumArtist)
                .setGenre(genre.takeIf { it.isNotBlank() })
                .setArtworkUri(artworkUri?.let { Uri.parse(it) })
                .setExtras(extras)
                .build()

            return MediaItem.Builder()
                .setMediaId(id.toString())
                .setUri(Uri.parse(contentUri))
                .setMediaMetadata(metadata)
                .build()
        }
    }
}
