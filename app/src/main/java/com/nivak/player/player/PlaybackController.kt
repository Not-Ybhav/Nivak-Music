package com.nivak.player.player

import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import com.nivak.player.data.preferences.PersistedPlaybackState
import com.nivak.player.data.preferences.PlaybackStateStore
import com.nivak.player.data.preferences.SettingsDataStore
import com.nivak.player.data.repository.MusicRepository
import com.nivak.player.domain.model.AutoMixStyle
import com.nivak.player.domain.model.PlaybackUiState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import com.nivak.player.domain.model.RepeatModeState
import com.nivak.player.domain.model.SleepTimerState
import com.nivak.player.domain.model.Song
import com.nivak.player.player.MusicService.Companion.toMediaItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Central MVVM controller bridging the UI layer and Media3's MediaSessionService.
 * Handles:
 *  - Playback, queue management (reorder, remove, play next, add to queue)
 *  - Shuffle & Repeat (Off / One / All infinite)
 *  - Play count & history tracking
 *  - Sleep timer with 5-second smooth audio fade-out and "End of track" mode
 *  - Crossfade volume ramp transitions
 *  - Graceful recovery if a queued file is deleted or corrupted
 *  - Process-kill persistence & restoration
 */
@Singleton
class PlaybackController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val musicRepository: MusicRepository,
    private val playbackStateStore: PlaybackStateStore,
    private val settingsDataStore: SettingsDataStore,
    private val equalizerManager: EqualizerManager,
    private val autoMixStateHolder: AutoMixStateHolder
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: MediaController? = null
    private var positionJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var fadeJob: Job? = null
    private var crossfadeSeconds: Int = 0
    private var autoMixEnabled: Boolean = false
    private var autoMixStyle: AutoMixStyle = AutoMixStyle.SMOOTH_BLEND
    private var lastRecordedSongId: Long = -1L
    private var lastTransitionSongId: Long = -1L
    private var pendingDirection: Int = 1
    private var transitionNonceCounter: Long = 0L
    private var fadeGeneration: Long = 0L
    private var lastSaveTimeMs: Long = 0L
    private var hasRestoredQueue = false

    private val _uiState = MutableStateFlow(PlaybackUiState())
    val uiState: StateFlow<PlaybackUiState> = _uiState.asStateFlow()

    private val songCache = mutableMapOf<Long, Song>()

    private var lastHandledSwapNonce: Long = 0L

    init {
        connectToService()
        observeSettings()
        observeLibraryUpdates()
        observeAutoMixStatus()
    }

    private fun observeAutoMixStatus() {
        scope.launch {
            autoMixStateHolder.status.collect { status ->
                _uiState.update {
                    it.copy(
                        isAutoMixing = status.isMixing,
                        autoMixProgress = status.progress,
                        autoMixHint = status.statusText
                    )
                }
                if (status.swapNonce != lastHandledSwapNonce) {
                    lastHandledSwapNonce = status.swapNonce
                    // Run independently so rapid 40ms progress ticks NEVER cancel post-swap sync!
                    scope.launch {
                        delay(60L)
                        controller?.let { mc ->
                            runCatching {
                                val songId = mc.currentMediaItem?.mediaId?.toLongOrNull()
                                if (songId != null && songId != lastTransitionSongId) {
                                    lastTransitionSongId = songId
                                    transitionNonceCounter++
                                    _uiState.update {
                                        it.copy(
                                            transitionDirection = 1,
                                            transitionNonce = transitionNonceCounter
                                        )
                                    }
                                }
                                if (songId != null && songId != lastRecordedSongId) {
                                    lastRecordedSongId = songId
                                    musicRepository.recordPlay(songId)
                                }
                                syncFromController(mc)
                                persistState(mc, force = true)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun connectToService() {
        val token = SessionToken(context, ComponentName(context, MusicService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            runCatching { future.get() }.onSuccess { mediaController ->
                controller = mediaController
                attachListener(mediaController)
                startPositionLoop()
                restoreLastQueueIfEmpty(mediaController)
                syncFromController(mediaController)
            }
        }, MoreExecutors.directExecutor())
    }

    private fun observeSettings() {
        scope.launch {
            settingsDataStore.settings.collectLatest { settings ->
                crossfadeSeconds = settings.crossfadeSeconds
                autoMixEnabled = settings.autoMixEnabled
                autoMixStyle = settings.autoMixStyle
            }
        }
    }

    private fun observeLibraryUpdates() {
        scope.launch {
            musicRepository.allSongs.collectLatest { songs ->
                songCache.clear()
                songs.forEach { songCache[it.id] = it }
                // Refresh current song and queue metadata (like/pin/play count) seamlessly
                _uiState.update { state ->
                    val updatedQueue = state.queue.map { songCache[it.id] ?: it }
                    val updatedCurrent = state.currentSong?.let { songCache[it.id] ?: it }
                    state.copy(queue = updatedQueue, currentSong = updatedCurrent)
                }
            }
        }
    }

    private fun attachListener(mc: MediaController) {
        mc.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying && fadeJob?.isActive == true) {
                    fadeGeneration++
                    fadeJob?.cancel()
                    mc.volume = 1f
                    _uiState.update { it.copy(isAutoMixing = false, autoMixProgress = 0f) }
                }
                syncFromController(mc)
                persistState(mc, force = true)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED && _uiState.value.sleepTimer.isEndOfTrack) {
                    cancelSleepTimer()
                }
                syncFromController(mc)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // End-of-track sleep timer stops right before transitioning to the next track
                if (_uiState.value.sleepTimer.isEndOfTrack && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    mc.pause()
                    mc.seekTo(0)
                    cancelSleepTimer()
                    _uiState.update { it.copy(statusMessage = "Sleep timer paused playback") }
                    return
                }

                // Real overlapping dual-player AutoMix/Crossfade runs directly inside MusicService.
                // Just keep local volume clean on standard MediaItem transitions.
                cancelActiveFadeAndRestoreVolume(mc)

                val songId = mediaItem?.mediaId?.toLongOrNull()
                if (songId != null && songId != lastRecordedSongId) {
                    lastRecordedSongId = songId
                    scope.launch { musicRepository.recordPlay(songId) }
                }
                if (songId != null && songId != lastTransitionSongId) {
                    lastTransitionSongId = songId
                    transitionNonceCounter++
                    val dir = if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) 1 else pendingDirection
                    pendingDirection = 1
                    _uiState.update {
                        it.copy(
                            transitionDirection = dir,
                            transitionNonce = transitionNonceCounter
                        )
                    }
                }

                syncFromController(mc)
                persistState(mc, force = true)
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                _uiState.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
                persistState(mc, force = true)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                _uiState.update { it.copy(repeatMode = repeatMode.toRepeatState()) }
                persistState(mc, force = true)
            }

            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                syncFromController(mc)
            }

            override fun onPlayerError(error: PlaybackException) {
                val failingIndex = mc.currentMediaItemIndex
                val failingId = mc.currentMediaItem?.mediaId?.toLongOrNull()
                val title = _uiState.value.currentSong?.title ?: "Track"
                _uiState.update {
                    it.copy(statusMessage = "Skipped \"$title\" (file unavailable or corrupted)")
                }
                if (failingIndex >= 0 && failingIndex < mc.mediaItemCount) {
                    mc.removeMediaItem(failingIndex)
                    if (mc.mediaItemCount > 0) {
                        mc.prepare()
                        mc.play()
                    }
                }
                if (failingId != null) {
                    scope.launch { musicRepository.removeSongRecord(failingId) }
                }
                syncFromController(mc)
            }
        })
    }

    private fun restoreLastQueueIfEmpty(mc: MediaController) {
        if (hasRestoredQueue || mc.mediaItemCount > 0) return
        hasRestoredQueue = true
        scope.launch {
            val saved = playbackStateStore.load()
            if (saved.queueIds.isEmpty()) return@launch
            val songs = musicRepository.getSongsByIds(saved.queueIds)
            if (songs.isEmpty()) return@launch
            songs.forEach { songCache[it.id] = it }
            mc.setMediaItems(
                songs.map { it.toMediaItem() },
                saved.currentIndex.coerceIn(0, songs.lastIndex),
                saved.positionMs
            )
            mc.shuffleModeEnabled = saved.shuffleEnabled
            mc.repeatMode = saved.repeatMode.toPlayerRepeat()
            mc.prepare()
            syncFromController(mc)
        }
    }

    private fun startPositionLoop() {
        positionJob?.cancel()
        positionJob = scope.launch {
            var lastEmittedPos = -1L
            var lastEmittedDur = -1L
            while (isActive) {
                val mc = controller
                val isPlaying = mc != null && mc.isPlaying
                if (mc != null && mc.mediaItemCount > 0) {
                    val pos = mc.currentPosition.coerceAtLeast(0L)
                    val dur = mc.duration.takeIf { it > 0L } ?: _uiState.value.currentSong?.durationMs ?: 0L
                    // Avoid churning Compose state while paused with identical position/duration
                    if (isPlaying || pos != lastEmittedPos || dur != lastEmittedDur) {
                        lastEmittedPos = pos
                        lastEmittedDur = dur
                        val nowElapsed = SystemClock.elapsedRealtime()
                        _uiState.update { it.copy(positionMs = pos, durationMs = dur, positionUpdatedAtMs = nowElapsed) }
                    }

                    // Periodically save position every 5 seconds while playing
                    if (isPlaying && System.currentTimeMillis() - lastSaveTimeMs > 5000L) {
                        persistState(mc, force = false)
                    }
                }
                delay(if (isPlaying) 250L else 1000L)
            }
        }
    }

    private fun syncFromController(mc: MediaController) {
        runCatching {
            val count = mc.mediaItemCount
            val queue = buildList {
                for (i in 0 until count) {
                    val item = mc.getMediaItemAt(i)
                    val id = item.mediaId.toLongOrNull() ?: continue
                    songCache[id]?.let { add(it) }
                }
            }
            val idx = mc.currentMediaItemIndex.takeIf { it in queue.indices } ?: -1
            val current = if (idx >= 0) queue[idx] else _uiState.value.currentSong?.takeIf { queue.isEmpty() }
            val dur = mc.duration.takeIf { it > 0L } ?: current?.durationMs ?: 0L

            _uiState.update {
                it.copy(
                    currentSong = current,
                    queue = queue,
                    currentIndex = idx,
                    isPlaying = mc.isPlaying,
                    positionMs = mc.currentPosition.coerceAtLeast(0L),
                    durationMs = dur,
                    positionUpdatedAtMs = SystemClock.elapsedRealtime(),
                    shuffleEnabled = mc.shuffleModeEnabled,
                    repeatMode = mc.repeatMode.toRepeatState()
                )
            }
        }
    }

    private fun persistState(mc: MediaController, force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastSaveTimeMs < 4000L) return
        lastSaveTimeMs = now
        runCatching {
            val count = mc.mediaItemCount
            val ids = (0 until count).mapNotNull { mc.getMediaItemAt(it).mediaId.toLongOrNull() }
            val state = PersistedPlaybackState(
                queueIds = ids,
                currentIndex = mc.currentMediaItemIndex.coerceAtLeast(0),
                positionMs = mc.currentPosition.coerceAtLeast(0L),
                shuffleEnabled = mc.shuffleModeEnabled,
                repeatMode = mc.repeatMode.toRepeatState()
            )
            scope.launch { playbackStateStore.save(state) }
        }
    }

    fun playSong(song: Song, queue: List<Song> = listOf(song)) {
        val mc = controller ?: return
        val targetQueue = if (queue.isEmpty()) listOf(song) else queue
        targetQueue.forEach { songCache[it.id] = it }
        val startIndex = targetQueue.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
        cancelActiveFadeAndRestoreVolume(mc)
        pendingDirection = 1
        if (song.id != lastTransitionSongId) {
            lastTransitionSongId = song.id
            transitionNonceCounter++
            _uiState.update { it.copy(transitionDirection = 1, transitionNonce = transitionNonceCounter) }
        }
        mc.setMediaItems(targetQueue.map { it.toMediaItem() }, startIndex, 0L)
        mc.prepare()
        mc.play()
        lastRecordedSongId = song.id
        if (song.id >= 0L) {
            scope.launch { musicRepository.recordPlay(song.id) }
        }
        syncFromController(mc)
        persistState(mc, force = true)
    }

    fun playAtIndex(index: Int) {
        val mc = controller ?: return
        if (index in 0 until mc.mediaItemCount) {
            cancelActiveFadeAndRestoreVolume(mc)
            pendingDirection = if (index < mc.currentMediaItemIndex) -1 else 1
            mc.seekTo(index, 0L)
            mc.play()
        }
    }

    fun playRandomSong(songs: List<Song>): Song? {
        if (songs.isEmpty()) return null
        val picked = songs.random()
        val shuffled = songs.shuffled().toMutableList().apply {
            removeAll { it.id == picked.id }
            add(0, picked)
        }
        playSong(picked, shuffled)
        return picked
    }

    fun playNext(song: Song) {
        val mc = controller ?: return
        songCache[song.id] = song
        if (mc.mediaItemCount == 0) {
            playSong(song, listOf(song))
            return
        }
        val insertIndex = (mc.currentMediaItemIndex + 1).coerceAtMost(mc.mediaItemCount)
        mc.addMediaItem(insertIndex, song.toMediaItem())
        _uiState.update { it.copy(statusMessage = "Playing next: ${song.title}") }
        syncFromController(mc)
        persistState(mc, force = true)
    }

    fun addToQueue(song: Song) {
        val mc = controller ?: return
        songCache[song.id] = song
        if (mc.mediaItemCount == 0) {
            playSong(song, listOf(song))
            return
        }
        mc.addMediaItem(song.toMediaItem())
        _uiState.update { it.copy(statusMessage = "Added to queue: ${song.title}") }
        syncFromController(mc)
        persistState(mc, force = true)
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val mc = controller ?: return
        if (fromIndex == toIndex) return
        if (fromIndex !in 0 until mc.mediaItemCount || toIndex !in 0 until mc.mediaItemCount) return
        mc.moveMediaItem(fromIndex, toIndex)
        syncFromController(mc)
        persistState(mc, force = true)
    }

    fun removeQueueItem(index: Int) {
        val mc = controller ?: return
        if (index !in 0 until mc.mediaItemCount) return
        mc.removeMediaItem(index)
        syncFromController(mc)
        persistState(mc, force = true)
    }

    fun clearQueueExceptCurrent() {
        val mc = controller ?: return
        val count = mc.mediaItemCount
        if (count <= 1) return
        val currentIdx = mc.currentMediaItemIndex
        if (currentIdx !in 0 until count) {
            mc.clearMediaItems()
        } else {
            // Remove items after current first so currentIdx stays valid, then remove items before current
            if (currentIdx + 1 < count) {
                mc.removeMediaItems(currentIdx + 1, count)
            }
            if (currentIdx > 0) {
                mc.removeMediaItems(0, currentIdx)
            }
        }
        _uiState.update { it.copy(statusMessage = "Cleared queue") }
        syncFromController(mc)
        persistState(mc, force = true)
    }

    fun togglePlayPause() {
        val mc = controller ?: return
        if (mc.isPlaying) {
            mc.pause()
        } else {
            mc.volume = 1f
            mc.play()
        }
    }

    fun skipNext() {
        val mc = controller ?: return
        cancelActiveFadeAndRestoreVolume(mc)
        pendingDirection = 1
        if (mc.hasNextMediaItem()) {
            mc.seekToNextMediaItem()
        } else if (mc.mediaItemCount > 0) {
            mc.seekTo(0, 0L)
        }
    }

    fun skipPrevious() {
        val mc = controller ?: return
        cancelActiveFadeAndRestoreVolume(mc)
        pendingDirection = -1
        if (mc.currentPosition > 3500L) {
            mc.seekTo(0L)
        } else if (mc.hasPreviousMediaItem()) {
            mc.seekToPreviousMediaItem()
        } else {
            mc.seekTo(0L)
        }
    }

    fun seekTo(positionMs: Long) {
        val mc = controller ?: return
        cancelActiveFadeAndRestoreVolume(mc)
        mc.seekTo(positionMs.coerceAtLeast(0L))
        _uiState.update {
            it.copy(
                positionMs = positionMs.coerceAtLeast(0L),
                positionUpdatedAtMs = SystemClock.elapsedRealtime()
            )
        }
    }

    fun toggleShuffle() {
        val mc = controller ?: return
        mc.shuffleModeEnabled = !mc.shuffleModeEnabled
    }

    fun cycleRepeatMode() {
        val mc = controller ?: return
        mc.repeatMode = when (mc.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun setRepeatMode(mode: RepeatModeState) {
        controller?.repeatMode = mode.toPlayerRepeat()
    }

    fun startSleepTimerMinutes(minutes: Int) {
        val totalMs = minutes.coerceAtLeast(1) * 60_000L
        startSleepTimerMillis(totalMs)
    }

    fun startSleepTimerMillis(totalMs: Long) {
        sleepTimerJob?.cancel()
        fadeJob?.cancel()
        autoMixStateHolder.sleepEndOfTrack = false
        controller?.volume = 1f

        val clampedTotal = totalMs.coerceAtLeast(5_000L)
        _uiState.update {
            it.copy(
                sleepTimer = SleepTimerState(
                    isActive = true,
                    isEndOfTrack = false,
                    remainingMillis = clampedTotal,
                    totalMillis = clampedTotal
                ),
                statusMessage = "Sleep timer set"
            )
        }

        sleepTimerJob = scope.launch {
            var remaining = clampedTotal
            val fadeWindowMs = 5_000L
            while (remaining > 0L && isActive) {
                delay(1_000L)
                remaining = (remaining - 1_000L).coerceAtLeast(0L)
                _uiState.update {
                    it.copy(
                        sleepTimer = it.sleepTimer.copy(remainingMillis = remaining)
                    )
                }
                if (remaining in 1..fadeWindowMs) {
                    val vol = (remaining.toFloat() / fadeWindowMs).coerceIn(0.02f, 1f)
                    controller?.volume = vol
                }
            }
            controller?.pause()
            controller?.volume = 1f
            _uiState.update {
                it.copy(
                    sleepTimer = SleepTimerState(),
                    statusMessage = "Sleep timer paused playback"
                )
            }
        }
    }

    fun setSleepTimerEndOfTrack() {
        sleepTimerJob?.cancel()
        fadeJob?.cancel()
        autoMixStateHolder.sleepEndOfTrack = true
        _uiState.update {
            it.copy(
                sleepTimer = SleepTimerState(isActive = true, isEndOfTrack = true),
                statusMessage = "Will pause at end of track"
            )
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        fadeJob?.cancel()
        autoMixStateHolder.sleepEndOfTrack = false
        controller?.volume = 1f
        _uiState.update { it.copy(sleepTimer = SleepTimerState()) }
    }

    private fun cancelActiveFadeAndRestoreVolume(mc: MediaController) {
        fadeGeneration++
        fadeJob?.cancel()
        fadeJob = null
        mc.volume = 1f
        if (_uiState.value.isAutoMixing || _uiState.value.autoMixProgress > 0f) {
            _uiState.update { it.copy(isAutoMixing = false, autoMixProgress = 0f) }
        }
    }

    private fun runVolumeFade(
        from: Float,
        to: Float,
        durationMs: Long,
        reportAutoMix: Boolean = false,
        onComplete: (() -> Unit)? = null
    ) {
        val mc = controller ?: return
        val myGen = ++fadeGeneration
        fadeJob?.cancel()
        fadeJob = scope.launch {
            val steps = 28
            val stepDelay = (durationMs / steps).coerceAtLeast(16L)
            for (i in 0..steps) {
                if (fadeGeneration != myGen || !isActive) return@launch
                val frac = i.toFloat() / steps
                val eased = (0.5 - 0.5 * cos(frac * PI)).toFloat()
                mc.volume = from + (to - from) * eased
                if (reportAutoMix) {
                    _uiState.update { it.copy(autoMixProgress = 0.5f + frac * 0.5f) }
                }
                delay(stepDelay)
            }
            if (fadeGeneration == myGen) {
                mc.volume = to
                onComplete?.invoke()
            }
        }
    }

    fun onSongDeleted(songId: Long) {
        val mc = controller ?: return
        for (i in mc.mediaItemCount - 1 downTo 0) {
            if (mc.getMediaItemAt(i).mediaId.toLongOrNull() == songId) {
                mc.removeMediaItem(i)
            }
        }
        syncFromController(mc)
        persistState(mc, force = true)
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun showStatusMessage(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    fun applyEqualizerEnabled(enabled: Boolean) {
        equalizerManager.setEnabled(enabled)
    }

    fun applyEqualizerPreset(index: Int): List<Int> {
        return equalizerManager.applyPreset(index)
    }

    fun applyEqualizerBand(bandIndex: Int, levelMb: Int) {
        equalizerManager.setBandLevel(bandIndex, levelMb)
    }

    fun applyBassBoost(enabled: Boolean, strength: Int) {
        equalizerManager.setBassBoost(enabled, strength)
    }

    fun applyVirtualizer(enabled: Boolean, strength: Int) {
        equalizerManager.setVirtualizer(enabled, strength)
    }

    fun getEqualizerInfo() = equalizerManager.getInfo()

    private fun Int.toRepeatState(): RepeatModeState = when (this) {
        Player.REPEAT_MODE_ONE -> RepeatModeState.ONE
        Player.REPEAT_MODE_ALL -> RepeatModeState.ALL
        else -> RepeatModeState.OFF
    }

    private fun RepeatModeState.toPlayerRepeat(): Int = when (this) {
        RepeatModeState.ONE -> Player.REPEAT_MODE_ONE
        RepeatModeState.ALL -> Player.REPEAT_MODE_ALL
        RepeatModeState.OFF -> Player.REPEAT_MODE_OFF
    }
}
