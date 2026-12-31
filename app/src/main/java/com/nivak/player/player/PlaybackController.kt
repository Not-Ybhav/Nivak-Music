package com.nivak.player.player

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import com.nivak.player.data.preferences.PersistedPlaybackState
import com.nivak.player.data.preferences.PlaybackStateStore
import com.nivak.player.data.preferences.SettingsDataStore
import com.nivak.player.data.repository.MusicRepository
import com.nivak.player.domain.model.AutoMixStyle
import com.nivak.player.domain.model.PlaybackPositionState
import com.nivak.player.domain.model.PlaybackUiState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import com.nivak.player.domain.model.RepeatModeState
import com.nivak.player.domain.model.SleepTimerState
import com.nivak.player.domain.model.Song
import com.nivak.player.player.MusicService.Companion.toMediaItem
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import coil.imageLoader
import coil.request.ImageRequest
import coil.size.Precision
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
    private val autoMixStateHolder: AutoMixStateHolder,
    private val audioPipelineStateHolder: AudioPipelineStateHolder,
    private val onlineStreamPrefetcher: com.nivak.player.data.addons.OnlineStreamPrefetcher,
    private val addonClient: com.nivak.player.data.addons.AddonClient,
    private val addonRepository: com.nivak.player.data.addons.AddonRepository,
    private val sourceManager: com.nivak.player.data.sources.SourceManager,
    private val ytMusicClient: com.nivak.player.data.ytmusic.YtMusicClient,
    private val onlineLibraryStore: com.nivak.player.data.repository.OnlineLibraryStore,
    private val widgetUpdater: com.nivak.player.widget.NivakWidgetUpdater,
    private val scrobbleManager: com.nivak.player.data.scrobbling.ScrobbleManager,
    private val discordRpcManager: com.nivak.player.data.discord.DiscordRpcManager,
    private val listeningStatsRepository: com.nivak.player.data.stats.ListeningStatsRepository
) {
    data class PlaybackContextInfo(
        val contextType: String = "SONG",
        val contextTitle: String = ""
    )

    private val _activePlaybackContext = MutableStateFlow(PlaybackContextInfo())
    val activePlaybackContext: StateFlow<PlaybackContextInfo> = _activePlaybackContext.asStateFlow()

    fun setPlaybackContext(contextType: String, contextTitle: String) {
        _activePlaybackContext.value = PlaybackContextInfo(
            contextType = contextType,
            contextTitle = contextTitle.trim()
        )
    }

    private enum class QueueOrigin {
        PRIMARY,
        COLLECTION,
        PLAY_NEXT,
        ADD_TO_QUEUE,
        RADIO
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: MediaController? = null
    private var positionJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var fadeJob: Job? = null
    private var qualityUpgradeJob: Job? = null
    private var streamPrefetchJob: Job? = null
    private var initialRadioJob: Job? = null
    private var radioContinuationJob: Job? = null
    private var filterQueueJob: Job? = null
    private var bestPartJob: Job? = null
    private val cachedHeatmapsBySongId = ConcurrentHashMap<Long, com.nivak.player.domain.player.BestPartAnalyzer.Heatmap>()
    private val cachedLyricsBySongId = ConcurrentHashMap<Long, List<com.nivak.player.domain.model.LyricLine>>()
    private var lastUpgradeCheckedKey: String = ""
    private var inFlightUpgradeSongId: Long? = null
    private val upgradedSuccessSongIds = java.util.Collections.synchronizedSet(HashSet<Long>())
    private val upgradeAttemptsBySongId = ConcurrentHashMap<Long, Int>()
    private val preloadedArtworkUris = java.util.Collections.synchronizedSet(LinkedHashSet<String>())
    private val likedOnlineSongIds = mutableSetOf<Long>()
    private val revertedSongIds = mutableSetOf<Long>()
    private val originalThumbnailSongIds = mutableSetOf<Long>()
    private val originalYtVideoIdBySongId = ConcurrentHashMap<Long, String>()
    private val ytMetaBySongId = ConcurrentHashMap<Long, com.nivak.player.data.ytmusic.YtMusicItem>()
    private val recentlyPlayedVideoIds = LinkedHashSet<String>()
    private val recentlyPlayedTrackSigs = LinkedHashSet<String>()
    private var lastPlaybackTrackingVideoId: String = ""
    private var hideVideoSongs: Boolean = false
    private var latestAllSongs: List<Song> = emptyList()
    private var latestRecentlyPlayed: List<Song> = emptyList()
    private var queueGeneration: Long = 0L
    private var activeRadioSeedVideoId: String? = null
    private var activeRadioContinuationToken: String? = null
    private var activeCollectionMode: Boolean = false
    private var isLoadingRadioContinuation: Boolean = false
    private var crossfadeSeconds: Int = 0
    private var autoMixEnabled: Boolean = false
    private var autoMixStyle: AutoMixStyle = AutoMixStyle.SMOOTH_BLEND
    private var fadeOutBeforePausing: Boolean = true
    private var lastRecordedSongId: Long = -1L
    private var lastTransitionSongId: Long = -1L
    private var pendingDirection: Int = 1
    private var transitionNonceCounter: Long = 0L
    private var fadeGeneration: Long = 0L
    private var lastSaveTimeMs: Long = 0L
    private var hasRestoredQueue = false
    private var consecutivePlaybackErrors: Int = 0
    private var lastUserSeekSongId: Long = -1L
    private var lastUserSeekPositionMs: Long = 0L
    private var lastUserSeekElapsedMs: Long = 0L
    private var retriedSeekNonceMs: Long = -1L
    @Volatile private var isManuallyPausedByUser: Boolean = false
    private var lastShownAddonQuotaMessage: String? = null

    private val _uiState = MutableStateFlow(PlaybackUiState())
    val uiState: StateFlow<PlaybackUiState> = _uiState.asStateFlow()

    private val _positionState = MutableStateFlow(PlaybackPositionState())
    val positionState: StateFlow<PlaybackPositionState> = _positionState.asStateFlow()

    private val _exoPlaybackState = MutableStateFlow(Player.STATE_IDLE)
    val exoPlaybackState: StateFlow<Int> = _exoPlaybackState.asStateFlow()

    sealed interface RoomHostPlaybackEvent {
        data class TrackChanged(
            val song: Song,
            val videoId: String?,
            val queue: List<Pair<Song, String?>>
        ) : RoomHostPlaybackEvent
        data class PlayPauseChanged(val isPlaying: Boolean, val positionMs: Long) : RoomHostPlaybackEvent
        data class SeekChanged(val positionMs: Long, val isPlaying: Boolean) : RoomHostPlaybackEvent
        data object QueueChanged : RoomHostPlaybackEvent
    }

    private val _hostPlaybackEvents = MutableSharedFlow<RoomHostPlaybackEvent>(extraBufferCapacity = 32)
    val hostPlaybackEvents: SharedFlow<RoomHostPlaybackEvent> = _hostPlaybackEvents.asSharedFlow()

    @Volatile var isApplyingRemoteRoomSync: Boolean = false
    @Volatile var interceptHostTrackForSyncStart: Boolean = false
    @Volatile var isGuestInListenTogetherRoom: Boolean = false
    @Volatile var onGuestLocalTogglePause: (() -> Unit)? = null

    private val songCache = mutableMapOf<Long, Song>()

    private var lastHandledSwapNonce: Long = 0L

    init {
        connectToService()
        observeSettings()
        observeLibraryUpdates()
        observeAutoMixStatus()
        observePrefetchedSongs()
        observeAudioPipeline()
    }

    private fun observeAudioPipeline() {
        scope.launch {
            audioPipelineStateHolder.telemetry.collect { telemetry ->
                _uiState.update { it.copy(audioPipeline = telemetry) }
            }
        }
        scope.launch {
            audioPipelineStateHolder.preferredOutputDeviceId.collect { deviceId ->
                _uiState.update { it.copy(preferredOutputDeviceId = deviceId) }
            }
        }
    }

    private fun observePrefetchedSongs() {
        scope.launch {
            onlineStreamPrefetcher.resolvedUpdates.collect { (id, resolvedSong) ->
                songCache[id] = resolvedSong
                var activeUpdated: Song? = null
                _uiState.update { state ->
                    val isCurrent = state.currentSong?.id == id
                    if (isCurrent) activeUpdated = resolvedSong
                    state.copy(
                        queue = state.queue.map { if (it.id == id) resolvedSong else it },
                        currentSong = if (isCurrent) resolvedSong else state.currentSong
                    )
                }
                activeUpdated?.let { cur ->
                    val st = _uiState.value
                    discordRpcManager.onPlaybackUpdated(
                        song = cur,
                        isPlaying = st.isPlaying,
                        positionMs = _positionState.value.positionMs,
                        durationMs = st.durationMs
                    )
                }
            }
        }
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
                                _uiState.value.currentSong?.let { current ->
                                    recordPlayedTrackForHistory(current)
                                    maybeTriggerQualityUpgrade(current)
                                }
                                maybeLoadMoreRadioIfNeeded(mc)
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
                fadeOutBeforePausing = settings.fadeOutBeforePausing
                val wasHiding = hideVideoSongs
                hideVideoSongs = settings.hideVideoSongs
                if (!wasHiding && hideVideoSongs) {
                    filterActiveQueueForAudioOnly()
                }
            }
        }
    }

    private fun observeLibraryUpdates() {
        scope.launch {
            musicRepository.allSongs.collectLatest { songs ->
                latestAllSongs = songs
                // Preserve remote/addon streamed songs (negative IDs) across local library rescans
                val remoteEntries = songCache.filterKeys { it < 0L }
                songCache.clear()
                songCache.putAll(remoteEntries)
                songs.forEach { songCache[it.id] = it }
                // Refresh current song and queue metadata (like/pin/play count) seamlessly
                _uiState.update { state ->
                    val updatedQueue = state.queue.map { songCache[it.id] ?: it }
                    val updatedCurrent = state.currentSong?.let { songCache[it.id] ?: it }
                    state.copy(queue = updatedQueue, currentSong = updatedCurrent)
                }
                widgetUpdater.scheduleUpdate(_uiState.value, latestAllSongs, latestRecentlyPlayed)
            }
        }
        scope.launch {
            musicRepository.recentlyPlayed.collectLatest { recents ->
                latestRecentlyPlayed = recents
                widgetUpdater.scheduleUpdate(_uiState.value, latestAllSongs, latestRecentlyPlayed)
            }
        }
    }

    private fun attachListener(mc: MediaController) {
        mc.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    consecutivePlaybackErrors = 0
                } else if (fadeJob?.isActive == true) {
                    fadeGeneration++
                    fadeJob?.cancel()
                    mc.volume = 1f
                    _uiState.update { it.copy(isAutoMixing = false, autoMixProgress = 0f) }
                }
                syncFromController(mc)
                persistState(mc, force = true)
                _uiState.value.currentSong?.let { current ->
                    recordPlayedTrackForHistory(current)
                    maybeTriggerQualityUpgrade(current)
                    resolveBestPartForSong(current)
                    scrobbleManager.onPlayerStateChanged(
                        isPlaying = isPlaying,
                        song = current,
                        durationMs = _positionState.value.durationMs.takeIf { it > 0L } ?: current.durationMs
                    )
                    discordRpcManager.onPlaybackUpdated(
                        song = current,
                        isPlaying = isPlaying,
                        positionMs = mc.currentPosition.coerceAtLeast(0L),
                        durationMs = mc.duration.takeIf { it > 0L } ?: current.durationMs
                    )
                } ?: run {
                    scrobbleManager.onSongStop()
                    discordRpcManager.onPlaybackUpdated(null, false, 0L, 0L)
                }
                maybeLoadMoreRadioIfNeeded(mc)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                _exoPlaybackState.value = playbackState
                if (playbackState == Player.STATE_ENDED && _uiState.value.sleepTimer.isEndOfTrack) {
                    cancelSleepTimer()
                }
                syncFromController(mc)
                if (playbackState == Player.STATE_READY) {
                    _uiState.value.currentSong?.let { current ->
                        maybeTriggerQualityUpgrade(current)
                    }
                }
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
                val curTitle = _uiState.value.currentSong?.title ?: mediaItem?.mediaMetadata?.title?.toString().orEmpty()
                com.nivak.player.util.AppLogger.log("Playback", "Transition -> '$curTitle' id=$songId reason=$reason idx=${mc.currentMediaItemIndex}/${mc.mediaItemCount}")

                if (songId != null && songId != lastTransitionSongId) {
                    lastTransitionSongId = songId
                    lastAutoRetriedSongId = Long.MIN_VALUE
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
                _uiState.value.currentSong?.let { current ->
                    recordPlayedTrackForHistory(current)
                    maybeTriggerQualityUpgrade(current)
                    resolveBestPartForSong(current)
                    if (!isApplyingRemoteRoomSync && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                        val queuePairs = _uiState.value.queue.map { it to resolveYtVideoIdAny(it) }
                        _hostPlaybackEvents.tryEmit(
                            RoomHostPlaybackEvent.TrackChanged(
                                song = current,
                                videoId = resolveYtVideoIdAny(current),
                                queue = queuePairs
                            )
                        )
                    }
                    scrobbleManager.onSongStart(
                        song = current,
                        isPlaying = mc.isPlaying || mc.playWhenReady,
                        durationMs = mc.duration.takeIf { it > 0L } ?: current.durationMs
                    )
                    discordRpcManager.onPlaybackUpdated(
                        song = current,
                        isPlaying = mc.isPlaying || mc.playWhenReady,
                        positionMs = mc.currentPosition.coerceAtLeast(0L),
                        durationMs = mc.duration.takeIf { it > 0L } ?: current.durationMs
                    )
                }
                maybeLoadMoreRadioIfNeeded(mc)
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
                val failingItem = if (failingIndex in 0 until mc.mediaItemCount) {
                    mc.getMediaItemAt(failingIndex)
                } else {
                    mc.currentMediaItem
                }
                val failingId = failingItem?.mediaId?.toLongOrNull()
                val curSong = failingId?.let { songCache[it] } ?: _uiState.value.currentSong
                val title = curSong?.title?.takeIf { it.isNotBlank() } ?: "Track"
                val uri = failingItem?.localConfiguration?.uri?.toString() ?: curSong?.contentUri

                // Invalidate any cached direct stream link so retrying fetches a fresh client URL
                curSong?.let { extractLazyVideoId(it) }?.let { sourceManager.invalidateBuiltInStream(it) }

                val isOnline = PlaybackErrorPolicy.isOnlineMedia(curSong, uri)
                val songId = failingId ?: curSong?.id ?: -1L
                val nowElapsed = SystemClock.elapsedRealtime()
                val canRecoverSeek = PlaybackErrorPolicy.shouldRetrySameSongSeek(
                    isOnline = isOnline,
                    songId = songId,
                    lastSeekSongId = lastUserSeekSongId,
                    elapsedSinceSeekMs = nowElapsed - lastUserSeekElapsedMs,
                    alreadyRetried = retriedSeekNonceMs == lastUserSeekElapsedMs,
                    isGuestInListenTogether = isGuestInListenTogetherRoom
                )
                if (canRecoverSeek && failingIndex in 0 until mc.mediaItemCount) {
                    retriedSeekNonceMs = lastUserSeekElapsedMs
                    val resumePos = lastUserSeekPositionMs.coerceAtLeast(0L)
                    com.nivak.player.util.AppLogger.log("Playback", "Recovering seek error for '$title' at ${resumePos}ms", "WARN")
                    _uiState.update { it.copy(statusMessage = "Re-buffering stream…", isUpgradingQuality = false) }
                    mc.seekTo(failingIndex, resumePos)
                    mc.playWhenReady = true
                    mc.prepare()
                    mc.play()
                    syncFromController(mc)
                    return
                }

                // If this was an addon/upgraded HTTPS stream and we have the original YouTube Music track ID,
                // immediately revert back to YouTube Music instead of retrying the dead addon URL or skipping the song!
                val fallbackYtVid = curSong?.let {
                    originalYtVideoIdBySongId[it.id] ?: ytMetaBySongId[it.id]?.id?.takeIf { vid -> vid.length == 11 }
                }
                val isNonYtAddonHttp = !uri.isNullOrBlank() &&
                    (uri.startsWith("http://") || uri.startsWith("https://")) &&
                    !uri.contains("googlevideo.com", ignoreCase = true)
                if (isNonYtAddonHttp && !fallbackYtVid.isNullOrBlank() && curSong != null &&
                    failingIndex in 0 until mc.mediaItemCount && curSong.id !in revertedSongIds
                ) {
                    revertedSongIds.add(curSong.id)
                    val curPosMs = mc.currentPosition.coerceAtLeast(0L)
                    val ytSong = curSong.copy(
                        contentUri = com.nivak.player.data.sources.SourceManager.lazyStreamUri(fallbackYtVid),
                        folderPath = "ytmusic://$fallbackYtVid",
                        folderName = "YouTube Music",
                        codec = "OPUS",
                        bitrateKbps = 160,
                        sampleRateHz = 48000,
                        bitDepth = 16,
                        isLossless = false
                    )
                    songCache[curSong.id] = ytSong
                    com.nivak.player.util.AppLogger.log(
                        "Playback",
                        "Addon stream failed for '${curSong.title}' — reverting to YouTube Music ($fallbackYtVid) at ${curPosMs}ms instead of skipping",
                        "WARN"
                    )
                    _uiState.update {
                        it.copy(
                            currentSong = if (it.currentSong?.id == curSong.id) ytSong else it.currentSong,
                            queue = it.queue.map { q -> if (q.id == curSong.id) ytSong else q },
                            statusMessage = "Switched to YouTube Music stream",
                            isUpgradingQuality = false
                        )
                    }
                    mc.replaceMediaItem(failingIndex, ytSong.toMediaItem())
                    if (curPosMs > 0L) mc.seekTo(failingIndex, curPosMs)
                    mc.playWhenReady = true
                    mc.prepare()
                    mc.play()
                    syncFromController(mc)
                    return
                }

                // One-time automatic fresh-URL retry for online tracks before ever skipping (prevents post-AutoMix & stale URL skips!)
                val curPosMs = mc.currentPosition.coerceAtLeast(0L)
                val shouldRetrySameTrack = isOnline &&
                    !isGuestInListenTogetherRoom &&
                    failingIndex in 0 until mc.mediaItemCount &&
                    lastAutoRetriedSongId != songId
                if (shouldRetrySameTrack) {
                    lastAutoRetriedSongId = songId
                    com.nivak.player.util.AppLogger.log(
                        "Playback",
                        "Auto-retrying '$title' (id=$songId) once at ${curPosMs}ms after ${PlaybackErrorPolicy.formatErrorDetail(error)}",
                        "WARN"
                    )
                    _uiState.update { it.copy(statusMessage = "Refreshing stream…", isUpgradingQuality = false) }
                    mc.seekTo(failingIndex, curPosMs)
                    mc.playWhenReady = true
                    mc.prepare()
                    mc.play()
                    syncFromController(mc)
                    return
                }

                consecutivePlaybackErrors++
                val hasNextTrack = failingIndex >= 0 && failingIndex + 1 < mc.mediaItemCount
                val errorDetail = PlaybackErrorPolicy.formatErrorDetail(error)
                com.nivak.player.util.AppLogger.error(
                    tag = "Playback",
                    message = "onPlayerError title='$title' online=$isOnline idx=$failingIndex uri=$uri detail=$errorDetail",
                    throwable = error
                )
                val decision = PlaybackErrorPolicy.decide(
                    isOnline = isOnline,
                    consecutiveErrors = consecutivePlaybackErrors,
                    hasMoreTracksAfterFailing = hasNextTrack,
                    title = title,
                    errorDetail = errorDetail
                )

                _uiState.update { it.copy(statusMessage = decision.message, isUpgradingQuality = false) }
                when (decision.action) {
                    PlaybackErrorPolicy.Action.REMOVE_AND_ADVANCE -> {
                        if (failingIndex in 0 until mc.mediaItemCount) {
                            mc.removeMediaItem(failingIndex)
                            if (mc.mediaItemCount > 0) {
                                mc.playWhenReady = true
                                mc.prepare()
                                mc.play()
                            }
                        }
                    }
                    PlaybackErrorPolicy.Action.REMOVE_AND_DELETE_LOCAL_AND_ADVANCE -> {
                        if (failingIndex in 0 until mc.mediaItemCount) {
                            mc.removeMediaItem(failingIndex)
                            if (mc.mediaItemCount > 0) {
                                mc.playWhenReady = true
                                mc.prepare()
                                mc.play()
                            }
                        }
                        if (failingId != null && failingId >= 0L) {
                            scope.launch { musicRepository.removeSongRecord(failingId) }
                        }
                    }
                    PlaybackErrorPolicy.Action.PAUSE_AND_NOTIFY -> {
                        mc.playWhenReady = false
                        mc.pause()
                    }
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
                    // Avoid churning root PlaybackUiState every 250ms; emit only to positionState leaf flow
                    if (isPlaying || pos != lastEmittedPos || dur != lastEmittedDur) {
                        lastEmittedPos = pos
                        lastEmittedDur = dur
                        val nowElapsed = SystemClock.elapsedRealtime()
                        _positionState.value = PlaybackPositionState(
                            positionMs = pos,
                            durationMs = dur,
                            positionUpdatedAtMs = nowElapsed
                        )
                    }

                    // Periodically save position every 5 seconds while playing
                    if (isPlaying && System.currentTimeMillis() - lastSaveTimeMs > 5000L) {
                        persistState(mc, force = false)
                    }
                    if (isPlaying) {
                        _uiState.value.currentSong?.let { cur ->
                            listeningStatsRepository.onPlaybackTick(
                                song = cur,
                                deltaMs = 250L,
                                resolvedYtVideoId = resolveYtVideoIdAny(cur)
                            )
                        }
                        widgetUpdater.scheduleUpdate(
                            _uiState.value.copy(positionMs = pos, durationMs = dur, isPlaying = true),
                            latestAllSongs,
                            latestRecentlyPlayed
                        )
                    } else {
                        listeningStatsRepository.flushCurrentSession()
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
                    songCache[id]?.let { cached ->
                        add(if (id < 0L && id in likedOnlineSongIds) cached.copy(isLiked = true) else cached)
                    }
                }
            }
            val idx = mc.currentMediaItemIndex.takeIf { it in queue.indices } ?: -1
            val current = if (idx >= 0) queue[idx] else _uiState.value.currentSong?.takeIf { queue.isEmpty() }
            val dur = mc.duration.takeIf { it > 0L } ?: current?.durationMs ?: 0L

            val pos = mc.currentPosition.coerceAtLeast(0L)
            val nowElapsed = SystemClock.elapsedRealtime()
            _positionState.value = PlaybackPositionState(
                positionMs = pos,
                durationMs = dur,
                positionUpdatedAtMs = nowElapsed
            )
            _uiState.update {
                it.copy(
                    currentSong = current,
                    queue = queue,
                    currentIndex = idx,
                    isPlaying = mc.isPlaying,
                    positionMs = pos,
                    durationMs = dur,
                    positionUpdatedAtMs = nowElapsed,
                    shuffleEnabled = mc.shuffleModeEnabled,
                    repeatMode = mc.repeatMode.toRepeatState()
                )
            }
            widgetUpdater.scheduleUpdate(_uiState.value, latestAllSongs, latestRecentlyPlayed, force = true)
            preloadUpcomingThumbnails(mc, queue, idx)
        }
    }

    private fun preloadUpcomingThumbnails(mc: MediaController, queue: List<Song>, currentIdx: Int) {
        if (queue.isEmpty() || currentIdx !in queue.indices) return
        val timeline = mc.currentTimeline
        val upcomingIndices = buildList {
            var cursor = currentIdx
            repeat(3) {
                val nextIdx = if (!timeline.isEmpty && cursor in 0 until timeline.windowCount) {
                    timeline.getNextWindowIndex(cursor, mc.repeatMode, mc.shuffleModeEnabled)
                } else {
                    cursor + 1
                }
                if (nextIdx == androidx.media3.common.C.INDEX_UNSET ||
                    nextIdx !in queue.indices ||
                    nextIdx == currentIdx ||
                    nextIdx in this
                ) {
                    return@buildList
                }
                add(nextIdx)
                cursor = nextIdx
            }
        }
        val imageLoader = context.imageLoader
        upcomingIndices.forEach { targetIdx ->
            val rawUri = queue[targetIdx].artworkUri?.trim().takeIf { !it.isNullOrBlank() } ?: return@forEach
            val upgradedUri = com.nivak.player.data.addons.BitChordParser.upgradeArtworkUrl(rawUri) ?: rawUri
            listOf(upgradedUri, rawUri).distinct().forEach { uri ->
                val added = synchronized(preloadedArtworkUris) {
                    if (uri in preloadedArtworkUris) {
                        false
                    } else {
                        if (preloadedArtworkUris.size >= 90) {
                            preloadedArtworkUris.firstOrNull()?.let { preloadedArtworkUris.remove(it) }
                        }
                        preloadedArtworkUris.add(uri)
                        true
                    }
                }
                if (added) {
                    imageLoader.enqueue(
                        ImageRequest.Builder(context)
                            .data(uri)
                            .size(1024)
                            .precision(Precision.INEXACT)
                            .allowHardware(true)
                            .build()
                    )
                }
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

    /**
     * Toggles the Like state for BOTH local database tracks (`id >= 0`) and online streamed tracks (`id < 0`),
     * updating active player UI state immediately and syncing remote YT Music likes when signed in.
     */
    fun toggleLikeSong(songId: Long) {
        val cached = songCache[songId] ?: _uiState.value.currentSong?.takeIf { it.id == songId }
            ?: _uiState.value.queue.firstOrNull { it.id == songId }
        val wasLiked = cached?.isLiked == true || (songId < 0L && songId in likedOnlineSongIds)
        val newLiked = !wasLiked

        if (songId >= 0L) {
            updateSongLikedState(songId, newLiked)
            scope.launch {
                musicRepository.toggleLike(songId)
            }
            showStatusMessage(if (newLiked) "Added to Liked Songs" else "Removed from Liked Songs")
            return
        }

        // Online / streamed song (`id < 0`)
        if (newLiked) likedOnlineSongIds.add(songId) else likedOnlineSongIds.remove(songId)
        updateSongLikedState(songId, newLiked)
        showStatusMessage(if (newLiked) "Added to Liked Songs" else "Removed from Liked Songs")

        val videoId = cached?.let { resolveYtVideoIdFromSong(it) }
        if (cached != null) {
            val ytItem = ytMetaBySongId[songId] ?: com.nivak.player.data.ytmusic.YtMusicItem(
                id = videoId ?: "online:${cached.id}",
                title = cached.title,
                subtitle = cached.artist,
                artist = cached.artist,
                album = cached.album,
                artworkUrl = cached.artworkUri,
                durationSec = (cached.durationMs / 1000L).toInt(),
                kind = com.nivak.player.data.ytmusic.YtMusicItemKind.SONG,
                musicVideoType = com.nivak.player.data.ytmusic.YtMusicClient.MUSIC_VIDEO_TYPE_ATV
            )
            onlineLibraryStore.recordOnlineLike(ytItem, newLiked)
        }
        if (!videoId.isNullOrBlank()) {
            scope.launch { ytMusicClient.rateVideo(videoId, newLiked) }
        }
    }

    private fun updateSongLikedState(songId: Long, isLiked: Boolean) {
        songCache[songId]?.let { songCache[songId] = it.copy(isLiked = isLiked) }
        _uiState.update { state ->
            state.copy(
                currentSong = if (state.currentSong?.id == songId) state.currentSong.copy(isLiked = isLiked) else state.currentSong,
                queue = state.queue.map { if (it.id == songId) it.copy(isLiked = isLiked) else it }
            )
        }
    }

    private fun resolveYtVideoIdFromSong(song: Song): String? {
        originalYtVideoIdBySongId[song.id]?.let { return it }
        val ref = com.nivak.player.data.addons.BitChordParser.decodeSongRef(song.folderPath)
        if (ref?.first == "ytmusic" && ref.second.isNotBlank()) return ref.second
        if (song.contentUri.startsWith("ytmusic://")) return song.contentUri.removePrefix("ytmusic://")
        if (song.contentUri.startsWith(com.nivak.player.data.sources.SourceManager.LAZY_YT_SCHEME)) {
            return song.contentUri.substringAfterLast('/')
        }
        return null
    }

    /**
     * Reverts a wrongly matched or addon-upgraded stream back to the original YouTube Music stream
     * at the exact current playback position and prevents auto-re-upgrading that queue item.
     */
    fun revertCurrentStreamToOriginal(song: Song) {
        revertedSongIds.add(song.id)
        qualityUpgradeJob?.cancel()
        setUpgradingQuality(false)
        showStatusMessage("Reverting to YouTube Music…")

        scope.launch {
            val videoId = resolveYtVideoIdFromSong(song)
                ?: ytMusicClient.findVideoId(song.title, song.artist)
            if (videoId.isNullOrBlank()) {
                showStatusMessage("Could not find original YouTube Music track")
                return@launch
            }
            val res = sourceManager.resolveBuiltInStream(videoId, forceRefresh = false)
            res.onSuccess { builtIn ->
                val reverted = song.copy(
                    contentUri = com.nivak.player.data.sources.SourceManager.lazyStreamUri(builtIn.trackId),
                    filePath = com.nivak.player.data.sources.SourceManager.lazyStreamUri(builtIn.trackId),
                    folderPath = com.nivak.player.data.addons.BitChordParser.encodeSongRef("ytmusic", builtIn.trackId),
                    folderName = "YouTube Music",
                    codec = builtIn.codec.uppercase(),
                    bitrateKbps = builtIn.bitrateKbps,
                    sampleRateHz = builtIn.sampleRateHz,
                    bitDepth = 0,
                    isLossless = false
                )
                originalYtVideoIdBySongId[song.id] = builtIn.trackId
                upgradeCurrentStream(song.id, reverted)
                showStatusMessage("Reverted to YouTube Music")
            }.onFailure { err ->
                showStatusMessage(err.message ?: "Could not revert to YouTube Music")
            }
        }
    }

    /**
     * Reverts the animated Spotify Canvas or Apple Music motion artwork back to
     * the song's original still thumbnail image for the given track.
     */
    fun revertToOriginalThumbnail(song: Song) {
        if (originalThumbnailSongIds.add(song.id)) {
            _uiState.update { it.copy(originalThumbnailSongIds = originalThumbnailSongIds.toSet()) }
        }
        showStatusMessage("Reverted to original thumbnail")
    }

    /**
     * Switches back from the static thumbnail image to the live Spotify / Apple Music Canvas
     * for the given track.
     */
    fun restoreAnimatedCanvas(song: Song) {
        if (originalThumbnailSongIds.remove(song.id)) {
            _uiState.update { it.copy(originalThumbnailSongIds = originalThumbnailSongIds.toSet()) }
        }
        showStatusMessage("Switched to live canvas")
    }

    fun shareSongAsYtMusicLink(song: Song) {
        val existingVid = resolveYtVideoIdFromSong(song)?.takeIf { it.length == 11 }
        if (existingVid != null) {
            com.nivak.player.util.AudioFileActions.shareUrl(
                context = context,
                title = song.title,
                url = "https://music.youtube.com/watch?v=$existingVid"
            )
            return
        }
        scope.launch {
            val foundVid = runCatching {
                ytMusicClient.findVideoId(song.title, song.artist)
            }.getOrNull()?.takeIf { it.isNotBlank() }
            val url = if (foundVid != null) {
                "https://music.youtube.com/watch?v=$foundVid"
            } else {
                "https://music.youtube.com/search?q=${android.net.Uri.encode("${song.title} ${song.artist}".trim())}"
            }
            com.nivak.player.util.AudioFileActions.shareUrl(
                context = context,
                title = song.title,
                url = url
            )
        }
    }

    private var lastAutoRetriedSongId: Long = Long.MIN_VALUE

    /** Updates the subtle "Upgrading quality…" badge in the player UI during background Hi-Res upgrades. */
    fun setUpgradingQuality(upgrading: Boolean) {
        _uiState.update { it.copy(isUpgradingQuality = upgrading) }
    }

    /**
     * Seamlessly upgrades the currently playing stream to a Hi-Res Lossless addon stream
     * by silently pre-buffering on MusicService's standbyPlayer and executing a sample-aligned
     * role swap with zero playback pause, delay, or progress-bar jump.
     */
    fun upgradeCurrentStream(
        targetSongId: Long,
        upgradedSong: Song,
        onSwapIoFailure: (() -> Unit)? = null
    ) {
        val mc = controller ?: return
        val currentIdx = mc.currentMediaItemIndex
        val currentId = mc.currentMediaItem?.mediaId?.toLongOrNull()
        if (currentIdx !in 0 until mc.mediaItemCount || currentId != targetSongId) {
            setUpgradingQuality(false)
            return
        }
        val existingLiked = songCache[targetSongId]?.isLiked == true || (targetSongId in likedOnlineSongIds)
        val keptSong = upgradedSong.copy(id = targetSongId, isLiked = existingLiked || upgradedSong.isLiked)

        val args = Bundle().apply {
            putLong(MusicService.EXTRA_UPGRADED_MEDIA_ID, targetSongId)
            putString(MusicService.EXTRA_UPGRADED_URI, keptSong.contentUri)
            putString(MusicService.EXTRA_UPGRADED_TITLE, keptSong.title)
            putString(MusicService.EXTRA_UPGRADED_ARTIST, keptSong.artist)
            putString(MusicService.EXTRA_UPGRADED_ALBUM, keptSong.album)
            putString(MusicService.EXTRA_UPGRADED_ARTWORK, keptSong.artworkUri ?: "")
            putString(MusicService.EXTRA_UPGRADED_CODEC, keptSong.codec)
            putInt(MusicService.EXTRA_UPGRADED_BITRATE, keptSong.bitrateKbps)
            putInt(MusicService.EXTRA_UPGRADED_SAMPLE_RATE, keptSong.sampleRateHz)
            putInt(MusicService.EXTRA_UPGRADED_BIT_DEPTH, keptSong.bitDepth)
        }
        val wasPlayingBeforeUpgrade = mc.playWhenReady || mc.isPlaying
        val future = mc.sendCustomCommand(
            SessionCommand(MusicService.COMMAND_SEAMLESS_QUALITY_UPGRADE, Bundle.EMPTY),
            args
        )
        future.addListener({
            val result = runCatching { future.get() }.getOrNull()
            val stillOnSameSong = mc.currentMediaItem?.mediaId?.toLongOrNull() == targetSongId
            if (!stillOnSameSong) {
                setUpgradingQuality(false)
                return@addListener
            }
            if (result?.resultCode == SessionResult.RESULT_SUCCESS) {
                com.nivak.player.util.AppLogger.log("QualityUpgrade", "Seamless swap OK id=$targetSongId -> ${keptSong.codec} ${keptSong.bitrateKbps}kbps")
                upgradedSuccessSongIds.add(targetSongId)
                songCache[targetSongId] = keptSong
                val shouldBePlaying = wasPlayingBeforeUpgrade || mc.playWhenReady || mc.isPlaying
                if (shouldBePlaying) {
                    if (!mc.playWhenReady) mc.playWhenReady = true
                    if (!mc.isPlaying) mc.play()
                }
                _uiState.update { state ->
                    state.copy(
                        currentSong = if (state.currentSong?.id == targetSongId) keptSong else state.currentSong,
                        queue = state.queue.map { if (it.id == targetSongId) keptSong else it },
                        isPlaying = shouldBePlaying,
                        isUpgradingQuality = false
                    )
                }
                syncFromController(mc)
            } else if (result?.resultCode == SessionResult.RESULT_ERROR_IO) {
                // Addon URL could not open/buffer on standbyPlayer — allow fallback addon or keep YT Music active
                if (onSwapIoFailure != null) {
                    onSwapIoFailure.invoke()
                } else {
                    setUpgradingQuality(false)
                }
            } else {
                // Safe fallback if dual-player swap could not run (e.g. IPC error): upgrade active item cleanly
                val idx = mc.currentMediaItemIndex
                if (idx in 0 until mc.mediaItemCount) {
                    val preservePosMs = mc.currentPosition.coerceAtLeast(0L)
                    val wasPlaying = wasPlayingBeforeUpgrade || mc.playWhenReady || mc.isPlaying || !isManuallyPausedByUser
                    upgradedSuccessSongIds.add(targetSongId)
                    songCache[targetSongId] = keptSong
                    mc.replaceMediaItem(idx, keptSong.toMediaItem())
                    if (preservePosMs > 0L) mc.seekTo(idx, preservePosMs)
                    mc.prepare()
                    if (wasPlaying) {
                        mc.playWhenReady = true
                        mc.play()
                    }
                    _uiState.update { state ->
                        state.copy(
                            currentSong = if (state.currentSong?.id == targetSongId) keptSong else state.currentSong,
                            queue = state.queue.map { if (it.id == targetSongId) keptSong else it },
                            isPlaying = wasPlaying,
                            isUpgradingQuality = false
                        )
                    }
                    syncFromController(mc)
                } else {
                    setUpgradingQuality(false)
                }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    /**
     * Universally upgrades any online track (started from Home, Search, Playlist, Queue tap,
     * Next/Prev skip, auto-advance, or AutoMix) to Hi-Res Lossless whenever an enabled
     * Nivak addon can supply a higher-quality copy.
     */
    private fun maybeTriggerQualityUpgrade(
        song: Song,
        resetKey: Boolean = false,
        excludedAddonIds: Set<String> = emptySet()
    ) {
        if (song.id in revertedSongIds) {
            if (inFlightUpgradeSongId == song.id) {
                qualityUpgradeJob?.cancel()
                inFlightUpgradeSongId = null
            }
            setUpgradingQuality(false)
            return
        }
        val isOnline = (song.id < 0L && !song.contentUri.startsWith("spotify-track://")) ||
            song.contentUri.startsWith(com.nivak.player.data.sources.SourceManager.LAZY_YT_SCHEME) ||
            song.contentUri.startsWith("ytmusic://") ||
            song.folderPath.startsWith("bitchord://") ||
            song.folderPath.startsWith("ytmusic://")
        if (!isOnline || song.isLossless) {
            if (inFlightUpgradeSongId == song.id) {
                qualityUpgradeJob?.cancel()
                inFlightUpgradeSongId = null
            }
            setUpgradingQuality(false)
            return
        }
        if (song.id in upgradedSuccessSongIds && !resetKey) {
            return
        }
        if (resetKey) {
            upgradeAttemptsBySongId.remove(song.id)
            upgradedSuccessSongIds.remove(song.id)
        } else {
            if (inFlightUpgradeSongId == song.id && excludedAddonIds.isEmpty()) return
            if ((upgradeAttemptsBySongId[song.id] ?: 0) >= 2 && excludedAddonIds.isEmpty()) return
        }

        lastUpgradeCheckedKey = "${song.id}"
        inFlightUpgradeSongId = song.id
        resolveYtVideoIdFromSong(song)?.let { originalYtVideoIdBySongId[song.id] = it }
        qualityUpgradeJob?.cancel()

        qualityUpgradeJob = scope.launch {
            try {
                val activeAddons = addonRepository.awaitLoaded().filter {
                    it.enabled && !it.requiresBitChordAuth && it.id !in excludedAddonIds
                }
                if (activeAddons.isEmpty()) {
                    com.nivak.player.util.AppLogger.log("QualityUpgrade", "Skip '${song.title}' — no enabled addons")
                    setUpgradingQuality(false)
                    return@launch
                }
                com.nivak.player.util.AppLogger.log("QualityUpgrade", "Checking ${activeAddons.size} addon(s) for '${song.title}' by '${song.artist}'")
                setUpgradingQuality(true)

                var resolvedDurMs = song.durationMs.takeIf { it > 0L } ?: controller?.duration?.takeIf { it > 0L } ?: 0L
                var polledMs = 0L
                if (resolvedDurMs <= 0L) {
                    repeat(24) {
                        delay(100L)
                        polledMs += 100L
                        resolvedDurMs = controller?.duration?.takeIf { it > 0L } ?: song.durationMs.takeIf { it > 0L } ?: 0L
                        if (resolvedDurMs > 0L) return@repeat
                    }
                }
                if (polledMs < 200L && excludedAddonIds.isEmpty()) {
                    delay(200L - polledMs)
                }

                upgradeAttemptsBySongId[song.id] = (upgradeAttemptsBySongId[song.id] ?: 0) + 1
                val ref = com.nivak.player.data.addons.BitChordParser.decodeSongRef(song.folderPath)
                val durSec = (resolvedDurMs / 1000L).toInt()
                val queryTrack = com.nivak.player.data.addons.AddonSearchTrack(
                    addonId = ref?.first?.takeUnless { it == "ytmusic" }.orEmpty(),
                    addonName = song.folderName.ifBlank { "YouTube Music" },
                    trackId = ref?.second ?: song.contentUri.removePrefix("ytmusic://").substringAfterLast('/'),
                    title = song.title,
                    artist = song.artist,
                    album = song.album,
                    durationSec = durSec,
                    artworkUrl = song.artworkUri
                )

                val tolerance = runCatching { settingsDataStore.settings.first().addonTrackLengthToleranceSec }.getOrDefault(5)
                val upgradeRes = runCatching {
                    addonClient.resolveAddonUpgradeResult(
                        orderedAddons = activeAddons,
                        track = queryTrack,
                        toleranceSec = tolerance,
                        excludedAddonIds = excludedAddonIds
                    )
                }.getOrNull()
                val upgrade = (upgradeRes as? com.nivak.player.data.addons.AddonResult.Success)?.data
                val stream = upgrade?.second
                val isQualBetter = stream != null && (
                    stream.isLossless ||
                        stream.isAtmos ||
                        stream.bitrateKbps >= 240 ||
                        stream.bitrateKbps > song.bitrateKbps + 32 ||
                        stream.codec.lowercase() in setOf("flac", "alac", "wav", "aiff") ||
                        stream.qualityLabel.contains("lossless", true) ||
                        stream.qualityLabel.contains("hi-res", true) ||
                        stream.qualityLabel.contains("high", true)
                    )
                if (upgrade != null && isQualBetter) {
                    val (upTrack, upStream) = upgrade
                    com.nivak.player.util.AppLogger.log(
                        "QualityUpgrade",
                        "Matched '${song.title}' -> ${upStream.codec} lossless=${upStream.isLossless} ${upStream.bitrateKbps}kbps ${upStream.sampleRateHz}Hz"
                    )
                    val upgradedSong = com.nivak.player.data.addons.BitChordParser.toStreamSong(
                        upTrack.copy(
                            title = song.title,
                            artist = song.artist,
                            album = upTrack.album.ifBlank { song.album },
                            artworkUrl = song.artworkUri ?: upTrack.artworkUrl
                        ),
                        upStream
                    )
                    val canRetryAnotherAddon = excludedAddonIds.size < activeAddons.size - 1
                    upgradeCurrentStream(
                        targetSongId = song.id,
                        upgradedSong = upgradedSong,
                        onSwapIoFailure = if (canRetryAnotherAddon) {
                            {
                                val nextExcluded = excludedAddonIds + upStream.addonId
                                maybeTriggerQualityUpgrade(song, resetKey = false, excludedAddonIds = nextExcluded)
                            }
                        } else null
                    )
                } else {
                    setUpgradingQuality(false)
                    val err = upgradeRes as? com.nivak.player.data.addons.AddonResult.Error
                    com.nivak.player.util.AppLogger.log(
                        "QualityUpgrade",
                        "No upgrade for '${song.title}' (err=${err?.code}: ${err?.message ?: "no match"})"
                    )
                    if (err != null && (err.code == 429 || err.code == 401 || err.code == 403) &&
                        err.message != lastShownAddonQuotaMessage
                    ) {
                        lastShownAddonQuotaMessage = err.message
                        showStatusMessage(err.message)
                    }
                }
            } finally {
                if (inFlightUpgradeSongId == song.id) {
                    inFlightUpgradeSongId = null
                }
                // Only after current track Hi-Res upgrade finishes (or finds none), preload the next track for AutoMix!
                preloadNextQueueTrackForAutoMix(expectedCurrentSongId = song.id)
            }
        }
    }

    fun registerYtMetadata(songId: Long, item: com.nivak.player.data.ytmusic.YtMusicItem) {
        ytMetaBySongId[songId] = item
        if (item.id.length == 11) {
            originalYtVideoIdBySongId[songId] = item.id
        }
    }

    fun playSong(
        song: Song,
        queue: List<Song> = listOf(song),
        isCollection: Boolean = queue.size > 1,
        preserveUserQueue: Boolean = true
    ) {
        val mc = controller ?: return
        com.nivak.player.util.AppLogger.log("Playback", "playSong '${song.title}' by '${song.artist}' queueSize=${queue.size} collection=$isCollection hideVideos=$hideVideoSongs")
        consecutivePlaybackErrors = 0
        lastAutoRetriedSongId = Long.MIN_VALUE
        queueGeneration++
        initialRadioJob?.cancel()
        radioContinuationJob?.cancel()
        filterQueueJob?.cancel()
        isLoadingRadioContinuation = false

        val baseQueue = if (queue.isEmpty()) listOf(song) else queue
        baseQueue.forEach { songCache[it.id] = it }
        if (!isCollection || baseQueue.size <= 1) {
            _activePlaybackContext.value = PlaybackContextInfo(contextType = "SONG", contextTitle = "")
        } else {
            val distinctAlbums = baseQueue.map { it.album.trim() }.filter {
                it.isNotBlank() && !it.equals("YouTube Music", ignoreCase = true)
            }.distinct()
            if (distinctAlbums.size == 1) {
                _activePlaybackContext.value = PlaybackContextInfo(contextType = "ALBUM", contextTitle = distinctAlbums.first())
            } else {
                _activePlaybackContext.value = PlaybackContextInfo(contextType = "PLAYLIST", contextTitle = "")
            }
        }
        val rawStartIndex = baseQueue.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
        val activeSong = baseQueue[rawStartIndex]

        // Preserve any unplayed tracks explicitly added via "Play next" or "Add to queue"
        val baseIds = baseQueue.map { it.id }.toSet()
        val preservedPlayNext = mutableListOf<Song>()
        val preservedAddToQueue = mutableListOf<Song>()
        if (preserveUserQueue && mc.mediaItemCount > 0) {
            val curIdx = mc.currentMediaItemIndex.coerceAtLeast(-1)
            for (i in (curIdx + 1) until mc.mediaItemCount) {
                val mi = mc.getMediaItemAt(i)
                val sid = mi.mediaId.toLongOrNull() ?: continue
                if (sid in baseIds) continue
                val cached = songCache[sid] ?: continue
                when (mi.queueOrigin()) {
                    QueueOrigin.PLAY_NEXT -> preservedPlayNext.add(cached)
                    QueueOrigin.ADD_TO_QUEUE -> preservedAddToQueue.add(cached)
                    else -> Unit
                }
            }
        }

        val beforeItems = baseQueue.take(rawStartIndex).map { it.toMediaItemWithOrigin(QueueOrigin.COLLECTION) }
        val currentItem = activeSong.toMediaItemWithOrigin(QueueOrigin.PRIMARY)
        val playNextItems = preservedPlayNext.map { it.toMediaItemWithOrigin(QueueOrigin.PLAY_NEXT) }
        val afterCollectionItems = baseQueue.drop(rawStartIndex + 1).map { it.toMediaItemWithOrigin(QueueOrigin.COLLECTION) }
        val addToQueueItems = preservedAddToQueue.map { it.toMediaItemWithOrigin(QueueOrigin.ADD_TO_QUEUE) }

        val targetMediaItems = beforeItems + currentItem + playNextItems + afterCollectionItems + addToQueueItems
        val targetSongs = baseQueue.take(rawStartIndex) + activeSong + preservedPlayNext + baseQueue.drop(rawStartIndex + 1) + preservedAddToQueue
        val startIndex = beforeItems.size

        val holdPausedForSyncStart = !isApplyingRemoteRoomSync && interceptHostTrackForSyncStart
        cancelActiveFadeAndRestoreVolume(mc)
        sendManualPauseState(mc, holdPausedForSyncStart)
        lastUpgradeCheckedKey = ""
        pendingDirection = 1
        if (activeSong.id != lastTransitionSongId) {
            lastTransitionSongId = activeSong.id
            transitionNonceCounter++
            _uiState.update {
                it.copy(
                    currentSong = activeSong,
                    queue = targetSongs,
                    currentIndex = startIndex,
                    isPlaying = !holdPausedForSyncStart,
                    positionMs = 0L,
                    durationMs = activeSong.durationMs,
                    positionUpdatedAtMs = SystemClock.elapsedRealtime(),
                    transitionDirection = 1,
                    transitionNonce = transitionNonceCounter,
                    isUpgradingQuality = false
                )
            }
        } else {
            _uiState.update { it.copy(isPlaying = !holdPausedForSyncStart, isUpgradingQuality = false) }
        }

        activeCollectionMode = isCollection
        activeRadioContinuationToken = null
        activeRadioSeedVideoId = resolveYtVideoIdAny(activeSong)

        mc.setMediaItems(targetMediaItems, startIndex, 0L)
        mc.playWhenReady = !holdPausedForSyncStart
        mc.prepare()
        if (holdPausedForSyncStart) {
            mc.pause()
        } else {
            mc.play()
        }
        if (!isApplyingRemoteRoomSync) {
            _hostPlaybackEvents.tryEmit(
                RoomHostPlaybackEvent.TrackChanged(
                    song = activeSong,
                    videoId = resolveYtVideoIdAny(activeSong),
                    queue = targetSongs.map { it to resolveYtVideoIdAny(it) }
                )
            )
        }
        lastRecordedSongId = activeSong.id
        if (activeSong.id >= 0L) {
            scope.launch { musicRepository.recordPlay(activeSong.id) }
        }
        recordPlayedTrackForHistory(activeSong)
        syncFromController(mc)
        persistState(mc, force = true)
        warmAndPrefetchBuiltInStreams(activeSong, targetSongs, startIndex)
        maybeTriggerQualityUpgrade(activeSong, resetKey = true)
        maybeLoadMoreRadioIfNeeded(mc)
        scrobbleManager.onSongStart(
            song = activeSong,
            isPlaying = true,
            durationMs = activeSong.durationMs
        )
        discordRpcManager.onPlaybackUpdated(
            song = activeSong,
            isPlaying = true,
            positionMs = 0L,
            durationMs = activeSong.durationMs
        )
    }

    /**
     * Plays an online YouTube Music song immediately while building the Up Next queue
     * from InnerTube `watch/next` (`RDAMVM<videoId>`), preserving YTM order, removing
     * duplicates/recently played tracks, and keeping any Play Next / Add to Queue items intact.
     */
    fun playOnlineSongWithRadio(
        song: Song,
        ytItem: com.nivak.player.data.ytmusic.YtMusicItem
    ) {
        registerYtMetadata(song.id, ytItem)
        playSong(song, listOf(song), isCollection = false, preserveUserQueue = true)
        val gen = queueGeneration
        val seedVid = ytItem.id.takeIf { it.length == 11 } ?: return
        activeRadioSeedVideoId = seedVid
        initialRadioJob?.cancel()
        initialRadioJob = scope.launch {
            val res = runCatching {
                sourceManager.resolveUpNext(trackId = seedVid, playlistId = "RDAMVM$seedVid")
            }.getOrNull() ?: return@launch
            if (gen != queueGeneration) return@launch
            activeRadioContinuationToken = res.continuationToken
            appendWatchQueueTracks(
                rawTracks = res.tracks,
                expectedGen = gen,
                currentSeedVid = seedVid,
                autoContinueDepth = 0
            )
        }
    }

    /**
     * Builds and replaces the upcoming queue with a fresh YouTube Music radio mix (`RDAMVM<videoId>`)
     * seeded from [song] while keeping the currently playing track uninterrupted.
     */
    fun startRadioForSong(song: Song) {
        if (controller == null) return
        val gen = queueGeneration
        activeCollectionMode = false
        initialRadioJob?.cancel()
        radioContinuationJob?.cancel()
        showStatusMessage("Starting radio for ${song.title}…")
        initialRadioJob = scope.launch {
            val seedVid = resolveYtVideoIdAny(song)
                ?: runCatching { ytMusicClient.findVideoId(song.title, song.artist) }.getOrNull()
            if (seedVid.isNullOrBlank()) {
                showStatusMessage("Could not start radio for ${song.title}")
                return@launch
            }
            val res = runCatching {
                sourceManager.resolveUpNext(trackId = seedVid, playlistId = "RDAMVM$seedVid")
            }.getOrNull()
            if (gen != queueGeneration) return@launch
            if (res == null || res.tracks.isEmpty()) {
                showStatusMessage("No radio tracks found for ${song.title}")
                return@launch
            }
            val safeMc = controller ?: return@launch
            val nowIdx = safeMc.currentMediaItemIndex.coerceAtLeast(0)
            if (safeMc.mediaItemCount > nowIdx + 1) {
                safeMc.removeMediaItems(nowIdx + 1, safeMc.mediaItemCount)
            }
            activeRadioSeedVideoId = seedVid
            activeRadioContinuationToken = res.continuationToken
            appendWatchQueueTracks(
                rawTracks = res.tracks,
                expectedGen = gen,
                currentSeedVid = seedVid,
                autoContinueDepth = 0
            )
            val queued = (safeMc.mediaItemCount - nowIdx - 1).coerceAtLeast(0)
            showStatusMessage(
                if (queued > 0) "Radio started • $queued tracks queued"
                else "Radio ready"
            )
        }
    }

    /** Appends YouTube Music Up Next radio items to the active queue without duplicates or overwriting user queue. */
    fun appendRadioQueue(songs: List<Song>) {
        val mc = controller ?: return
        if (songs.isEmpty()) return
        val existingIds = (0 until mc.mediaItemCount).map { mc.getMediaItemAt(it).mediaId }.toSet()
        val toAdd = songs.filter { it.id.toString() !in existingIds }
        if (toAdd.isEmpty()) return
        toAdd.forEach { songCache[it.id] = it }
        mc.addMediaItems(toAdd.map { it.toMediaItemWithOrigin(QueueOrigin.RADIO) })
        syncFromController(mc)
        val currentIdx = mc.currentMediaItemIndex.coerceAtLeast(0)
        val q = _uiState.value.queue
        warmAndPrefetchBuiltInStreams(q.getOrNull(currentIdx), q, currentIdx)
    }

    private fun appendWatchQueueTracks(
        rawTracks: List<com.nivak.player.data.ytmusic.YtMusicItem>,
        expectedGen: Long,
        currentSeedVid: String,
        autoContinueDepth: Int
    ) {
        val mc = controller ?: return
        if (expectedGen != queueGeneration) return

        val existingVideoIds = mutableSetOf(currentSeedVid)
        val existingSigs = mutableSetOf<String>()
        for (i in 0 until mc.mediaItemCount) {
            val sid = mc.getMediaItemAt(i).mediaId.toLongOrNull() ?: continue
            val s = songCache[sid] ?: continue
            resolveYtVideoIdAny(s)?.let { existingVideoIds.add(it) }
            ytMetaBySongId[sid]?.id?.let { existingVideoIds.add(it) }
            existingSigs.add(trackSignature(s.title, s.artist))
        }

        val toAppend = mutableListOf<Song>()
        for (raw in rawTracks) {
            val resolved = raw.resolveAudioOnly(hideVideoSongs) ?: continue
            val vid = resolved.id.trim()
            if (vid.isBlank() || vid in existingVideoIds || vid in recentlyPlayedVideoIds) continue
            val sig = trackSignature(resolved.title, resolved.artist)
            if (sig.isNotBlank() && (sig in existingSigs || sig in recentlyPlayedTrackSigs)) continue

            existingVideoIds.add(vid)
            if (sig.isNotBlank()) existingSigs.add(sig)

            val song = ytItemToQueueSong(resolved)
            registerYtMetadata(song.id, resolved)
            songCache[song.id] = song
            toAppend.add(song)
        }

        if (toAppend.isNotEmpty()) {
            mc.addMediaItems(toAppend.map { it.toMediaItemWithOrigin(QueueOrigin.RADIO) })
            syncFromController(mc)
            persistState(mc, force = false)
            val currentIdx = mc.currentMediaItemIndex.coerceAtLeast(0)
            val q = _uiState.value.queue
            warmAndPrefetchBuiltInStreams(q.getOrNull(currentIdx), q, currentIdx)
        } else if (autoContinueDepth < 2 && !activeRadioContinuationToken.isNullOrBlank()) {
            // Pull next continuation page if this page only had duplicates/recently played tracks
            loadNextRadioContinuation(autoContinueDepth + 1)
        }
    }

    private fun maybeLoadMoreRadioIfNeeded(mc: MediaController) {
        if (isLoadingRadioContinuation) return
        val curIdx = mc.currentMediaItemIndex
        if (curIdx !in 0 until mc.mediaItemCount) return
        val remaining = (mc.mediaItemCount - 1) - curIdx
        val nextToken = activeRadioContinuationToken

        if (remaining <= 5 && !nextToken.isNullOrBlank()) {
            loadNextRadioContinuation(autoContinueDepth = 0)
            return
        }

        // For Playlists & Albums, wait until near the end of the ordered collection before starting RDAMVM radio
        if (activeCollectionMode && nextToken.isNullOrBlank() && remaining <= 2) {
            val lastMediaId = mc.getMediaItemAt(mc.mediaItemCount - 1).mediaId.toLongOrNull() ?: return
            val lastSong = songCache[lastMediaId] ?: return
            val lastVid = resolveYtVideoIdAny(lastSong) ?: return
            activeCollectionMode = false
            val gen = queueGeneration
            isLoadingRadioContinuation = true
            radioContinuationJob?.cancel()
            radioContinuationJob = scope.launch {
                try {
                    val res = runCatching {
                        sourceManager.resolveUpNext(trackId = lastVid, playlistId = "RDAMVM$lastVid")
                    }.getOrNull() ?: return@launch
                    if (gen != queueGeneration) return@launch
                    activeRadioSeedVideoId = lastVid
                    activeRadioContinuationToken = res.continuationToken
                    appendWatchQueueTracks(res.tracks, gen, currentSeedVid = lastVid, autoContinueDepth = 0)
                } finally {
                    isLoadingRadioContinuation = false
                }
            }
        }
    }

    private fun loadNextRadioContinuation(autoContinueDepth: Int) {
        val token = activeRadioContinuationToken?.takeIf { it.isNotBlank() } ?: return
        val seedVid = activeRadioSeedVideoId.orEmpty()
        val gen = queueGeneration
        if (isLoadingRadioContinuation && autoContinueDepth == 0) return
        isLoadingRadioContinuation = true
        if (autoContinueDepth == 0) radioContinuationJob?.cancel()
        radioContinuationJob = scope.launch {
            try {
                val res = runCatching {
                    sourceManager.resolveUpNext(trackId = seedVid, continuationToken = token)
                }.getOrNull()
                if (gen != queueGeneration) return@launch
                activeRadioContinuationToken = res?.continuationToken
                if (res != null && res.tracks.isNotEmpty()) {
                    appendWatchQueueTracks(
                        rawTracks = res.tracks,
                        expectedGen = gen,
                        currentSeedVid = seedVid,
                        autoContinueDepth = autoContinueDepth
                    )
                }
            } finally {
                isLoadingRadioContinuation = false
            }
        }
    }

    private fun filterActiveQueueForAudioOnly() {
        val mc = controller ?: return
        val currentIdx = mc.currentMediaItemIndex
        if (mc.mediaItemCount == 0) return
        val gen = queueGeneration
        filterQueueJob?.cancel()

        // Step 1: Resolve/remove any upcoming items whose ATV counterpart or non-ATV status is already known
        val needsLookup = mutableListOf<Pair<Long, String>>()
        for (i in (mc.mediaItemCount - 1) downTo (currentIdx + 1).coerceAtLeast(0)) {
            val mi = mc.getMediaItemAt(i)
            val sid = mi.mediaId.toLongOrNull() ?: continue
            val origin = mi.queueOrigin()
            val meta = ytMetaBySongId[sid]
            val song = songCache[sid]
            val vid = meta?.id ?: song?.let { resolveYtVideoIdAny(it) }
            if (meta != null) {
                if (meta.isAudioTrack) continue
                val cp = meta.counterpart?.takeIf { it.isAudioTrack }
                if (cp != null) {
                    val swappedSong = ytItemToQueueSong(cp)
                    registerYtMetadata(swappedSong.id, cp)
                    songCache[swappedSong.id] = swappedSong
                    mc.replaceMediaItem(i, swappedSong.toMediaItemWithOrigin(origin))
                } else {
                    mc.removeMediaItem(i)
                }
            } else if (!vid.isNullOrBlank()) {
                needsLookup.add(sid to vid)
            }
        }
        syncFromController(mc)
        persistState(mc, force = false)

        if (needsLookup.isEmpty()) return
        // Step 2: Check counterparts via InnerTube `next` for upcoming tracks without cached musicVideoType
        filterQueueJob = scope.launch {
            for ((targetSongId, vid) in needsLookup) {
                if (gen != queueGeneration || !hideVideoSongs) return@launch
                val audioItem = ytMusicClient.resolveAudioCounterpart(vid)
                if (gen != queueGeneration || !hideVideoSongs) return@launch
                val liveMc = controller ?: return@launch
                val liveCur = liveMc.currentMediaItemIndex
                val foundIdx = ((liveCur + 1).coerceAtLeast(0) until liveMc.mediaItemCount)
                    .firstOrNull { idx -> liveMc.getMediaItemAt(idx).mediaId.toLongOrNull() == targetSongId }
                    ?: continue
                val origin = liveMc.getMediaItemAt(foundIdx).queueOrigin()
                if (audioItem != null) {
                    val swappedSong = ytItemToQueueSong(audioItem)
                    registerYtMetadata(swappedSong.id, audioItem)
                    songCache[swappedSong.id] = swappedSong
                    if (swappedSong.id != targetSongId) {
                        liveMc.replaceMediaItem(foundIdx, swappedSong.toMediaItemWithOrigin(origin))
                    } else {
                        ytMetaBySongId[targetSongId] = audioItem
                    }
                } else {
                    liveMc.removeMediaItem(foundIdx)
                }
                syncFromController(liveMc)
            }
        }
    }

    private fun recordPlayedTrackForHistory(song: Song) {
        onlineLibraryStore.recordSongPlay(song)
        val sig = trackSignature(song.title, song.artist)
        if (sig.isNotBlank()) {
            recentlyPlayedTrackSigs.remove(sig)
            recentlyPlayedTrackSigs.add(sig)
            while (recentlyPlayedTrackSigs.size > 60) {
                recentlyPlayedTrackSigs.iterator().let { if (it.hasNext()) { it.next(); it.remove() } }
            }
        }
        val vid = resolveYtVideoIdAny(song) ?: return
        recentlyPlayedVideoIds.remove(vid)
        recentlyPlayedVideoIds.add(vid)
        while (recentlyPlayedVideoIds.size > 60) {
            recentlyPlayedVideoIds.iterator().let { if (it.hasNext()) { it.next(); it.remove() } }
        }
        if (vid != lastPlaybackTrackingVideoId) {
            lastPlaybackTrackingVideoId = vid
            scope.launch(Dispatchers.IO) {
                runCatching { ytMusicClient.reportPlayback(vid) }
            }
        }
    }

    private fun resolveYtVideoIdAny(song: Song): String? {
        originalYtVideoIdBySongId[song.id]?.takeIf { it.length == 11 }?.let { return it }
        return extractLazyVideoId(song)
    }

    private fun trackSignature(title: String, artist: String): String {
        val normTitle = com.nivak.player.domain.search.FuzzySearchEngine.normalize(title)
        val normArtist = com.nivak.player.domain.search.FuzzySearchEngine.normalize(artist)
        return if (normTitle.isBlank()) "" else "$normTitle::$normArtist"
    }

    private fun ytItemToQueueSong(item: com.nivak.player.data.ytmusic.YtMusicItem): Song {
        val stableId = -((abs("ytmusic:${item.id}".hashCode().toLong()) % 900_000_000L) + 20_000_000L)
        val art = com.nivak.player.data.addons.BitChordParser.upgradeArtworkUrl(item.artworkUrl) ?: item.artworkUrl
        return Song(
            id = stableId,
            title = item.title,
            artist = item.artist.ifBlank { "Unknown Artist" },
            album = item.album.ifBlank { "YouTube Music" },
            albumArtist = item.artist.ifBlank { "Unknown Artist" },
            albumId = stableId,
            genre = "",
            year = 0,
            trackNumber = 0,
            durationMs = item.durationSec * 1000L,
            contentUri = com.nivak.player.data.sources.SourceManager.lazyStreamUri(item.id),
            artworkUri = art,
            filePath = "ytmusic://${item.id}",
            folderPath = "ytmusic://${item.id}",
            folderName = "YouTube Music",
            fileSizeBytes = 0L,
            dateAddedSec = System.currentTimeMillis() / 1000L,
            codec = "OPUS",
            bitrateKbps = 128,
            sampleRateHz = 48000,
            bitDepth = 16,
            isLossless = false
        )
    }

    private fun Song.toMediaItemWithOrigin(origin: QueueOrigin): MediaItem {
        val base = toMediaItem()
        val extras = Bundle(base.mediaMetadata.extras ?: Bundle()).apply {
            putString(EXTRA_QUEUE_ORIGIN, origin.name)
        }
        val meta = base.mediaMetadata.buildUpon().setExtras(extras).build()
        return base.buildUpon().setMediaMetadata(meta).build()
    }

    private fun MediaItem.queueOrigin(): QueueOrigin {
        val raw = mediaMetadata.extras?.getString(EXTRA_QUEUE_ORIGIN) ?: return QueueOrigin.PRIMARY
        return runCatching { QueueOrigin.valueOf(raw) }.getOrDefault(QueueOrigin.PRIMARY)
    }

    companion object {
        private const val EXTRA_QUEUE_ORIGIN = "nivak_queue_origin"
    }

    fun updateLyricsForBestPart(songId: Long, lines: List<com.nivak.player.domain.model.LyricLine>) {
        if (lines.isEmpty()) {
            cachedLyricsBySongId.remove(songId)
        } else {
            cachedLyricsBySongId[songId] = lines
        }
        val current = _uiState.value.currentSong ?: return
        if (current.id == songId) {
            recomputeBestPart(current)
        }
    }

    private fun resolveBestPartForSong(song: Song) {
        bestPartJob?.cancel()
        // Immediate chorus fallback if synced lyrics already arrived
        recomputeBestPart(song)
        val vid = extractLazyVideoId(song)
            ?: originalYtVideoIdBySongId[song.id]
            ?: song.filePath.takeIf { it.startsWith("ytmusic://") }?.removePrefix("ytmusic://")?.trim()?.takeIf { it.length == 11 }
        if (vid.isNullOrBlank()) return
        if (cachedHeatmapsBySongId.containsKey(song.id)) return
        bestPartJob = scope.launch {
            val heat = runCatching { ytMusicClient.fetchWebHeatmap(vid) }.getOrNull()
            if (heat != null) {
                cachedHeatmapsBySongId[song.id] = heat
            }
            if (_uiState.value.currentSong?.id == song.id) {
                recomputeBestPart(song)
            }
        }
    }

    private fun recomputeBestPart(song: Song) {
        val heat = cachedHeatmapsBySongId[song.id]
        val lines = cachedLyricsBySongId[song.id].orEmpty()
        val durationMs = song.durationMs.coerceAtLeast(_uiState.value.durationMs)
        val picked = com.nivak.player.domain.player.BestPartAnalyzer.pick(heat, lines, durationMs)
        _uiState.update { state ->
            if (state.currentSong?.id == song.id) {
                state.copy(bestPartPositionMs = picked?.positionMs)
            } else {
                state
            }
        }
    }

    private fun extractLazyVideoId(song: Song?): String? {
        val uri = song?.contentUri ?: return null
        return when {
            uri.startsWith(com.nivak.player.data.sources.SourceManager.LAZY_YT_SCHEME) ->
                uri.substringAfterLast('/').trim().takeIf { it.length == 11 }
            uri.startsWith("ytmusic://") ->
                uri.removePrefix("ytmusic://").trim().takeIf { it.length == 11 }
            else -> null
        }
    }

    private fun warmAndPrefetchBuiltInStreams(currentSong: Song?, queue: List<Song>, startIndex: Int) {
        val currentVid = extractLazyVideoId(currentSong) ?: return
        streamPrefetchJob?.cancel()
        streamPrefetchJob = scope.launch(Dispatchers.IO) {
            // Resolve ONLY the active track immediately in parallel with MediaController IPC so it never competes
            // with next-track lookups; YouTubeMusicSource deduplicates via inFlightStreams.
            runCatching { sourceManager.resolveBuiltInStream(currentVid) }
        }
    }

    /**
     * Runs strictly AFTER the current song's Hi-Res quality upgrade completes (or finishes checking)
     * so AutoMix has the next track's YouTube Music stream pre-resolved and ready without blocking
     * current playback or risking unverified addon URLs breaking the AutoMix transition.
     */
    private fun preloadNextQueueTrackForAutoMix(expectedCurrentSongId: Long) {
        val mc = controller ?: return
        val curIdx = mc.currentMediaItemIndex
        val curId = mc.currentMediaItem?.mediaId?.toLongOrNull()
        if (curId != expectedCurrentSongId || curIdx !in 0 until mc.mediaItemCount) return
        val timeline = mc.currentTimeline
        val nextIdx = if (!timeline.isEmpty && curIdx in 0 until timeline.windowCount) {
            timeline.getNextWindowIndex(curIdx, mc.repeatMode, mc.shuffleModeEnabled)
        } else {
            curIdx + 1
        }
        if (nextIdx == androidx.media3.common.C.INDEX_UNSET || nextIdx !in 0 until mc.mediaItemCount || nextIdx == curIdx) return
        val nextItem = mc.getMediaItemAt(nextIdx)
        val nextSongId = nextItem.mediaId.toLongOrNull() ?: return
        val nextSong = songCache[nextSongId] ?: _uiState.value.queue.getOrNull(nextIdx) ?: return
        val nextVid = extractLazyVideoId(nextSong) ?: return

        streamPrefetchJob?.cancel()
        streamPrefetchJob = scope.launch(Dispatchers.IO) {
            // Pre-resolve the clean YouTube Music stream URL so AutoMix standby buffering is instant and reliable;
            // Hi-Res upgrade runs safely via maybeTriggerQualityUpgrade() once the track becomes active.
            runCatching { sourceManager.resolveBuiltInStream(nextVid) }
        }
    }

    fun playAtIndex(index: Int) {
        val mc = controller ?: return
        if (index !in 0 until mc.mediaItemCount) return
        val item = mc.getMediaItemAt(index)
        val uri = item.localConfiguration?.uri?.toString().orEmpty()
        if (onlineStreamPrefetcher.isUnresolvedOnlineUri(uri)) {
            val videoId = uri.removePrefix("ytmusic://").trim()
            val id = item.mediaId.toLongOrNull() ?: 0L
            val cachedSong = onlineStreamPrefetcher.cachedFor(id, uri)
            val existing = cachedSong ?: songCache[id]?.copy(
                contentUri = com.nivak.player.data.sources.SourceManager.lazyStreamUri(videoId)
            )
            if (existing != null) {
                songCache[id] = existing
                mc.replaceMediaItem(index, existing.toMediaItem())
                cancelActiveFadeAndRestoreVolume(mc)
                sendManualPauseState(mc, false)
                lastUpgradeCheckedKey = ""
                pendingDirection = if (index < mc.currentMediaItemIndex) -1 else 1
                mc.seekTo(index, 0L)
                mc.playWhenReady = true
                mc.play()
                syncFromController(mc)
                recordPlayedTrackForHistory(existing)
                maybeTriggerQualityUpgrade(existing, resetKey = true)
                maybeLoadMoreRadioIfNeeded(mc)
                return
            }
        }
        val holdPausedForSyncStart = !isApplyingRemoteRoomSync && interceptHostTrackForSyncStart
        cancelActiveFadeAndRestoreVolume(mc)
        consecutivePlaybackErrors = 0
        sendManualPauseState(mc, holdPausedForSyncStart)
        lastUpgradeCheckedKey = ""
        pendingDirection = if (index < mc.currentMediaItemIndex) -1 else 1
        mc.seekTo(index, 0L)
        mc.playWhenReady = !holdPausedForSyncStart
        if (mc.playbackState == Player.STATE_IDLE) {
            mc.prepare()
        }
        if (holdPausedForSyncStart) {
            mc.pause()
        } else {
            mc.play()
        }
        syncFromController(mc)
        val currentQueue = _uiState.value.queue
        val activeSong = currentQueue.getOrNull(index) ?: _uiState.value.currentSong
        warmAndPrefetchBuiltInStreams(activeSong, currentQueue, index)
        activeSong?.let {
            recordPlayedTrackForHistory(it)
            maybeTriggerQualityUpgrade(it, resetKey = true)
            if (!isApplyingRemoteRoomSync) {
                _hostPlaybackEvents.tryEmit(
                    RoomHostPlaybackEvent.TrackChanged(
                        song = it,
                        videoId = resolveYtVideoIdAny(it),
                        queue = currentQueue.map { q -> q to resolveYtVideoIdAny(q) }
                    )
                )
            }
        }
        maybeLoadMoreRadioIfNeeded(mc)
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
            playSong(song, listOf(song), isCollection = false)
            return
        }
        val insertIndex = (mc.currentMediaItemIndex + 1).coerceAtMost(mc.mediaItemCount)
        mc.addMediaItem(insertIndex, song.toMediaItemWithOrigin(QueueOrigin.PLAY_NEXT))
        _uiState.update { it.copy(statusMessage = "Playing next: ${song.title}") }
        syncFromController(mc)
        persistState(mc, force = true)
        if (!isApplyingRemoteRoomSync) _hostPlaybackEvents.tryEmit(RoomHostPlaybackEvent.QueueChanged)
    }

    fun addToQueue(song: Song) {
        val mc = controller ?: return
        songCache[song.id] = song
        if (mc.mediaItemCount == 0) {
            playSong(song, listOf(song), isCollection = false)
            return
        }
        // Place after Play Next & ordered Album/Playlist collection items, before auto-recommended Radio items
        val curIdx = mc.currentMediaItemIndex.coerceAtLeast(-1)
        val firstRadioIdx = ((curIdx + 1) until mc.mediaItemCount)
            .firstOrNull { idx -> mc.getMediaItemAt(idx).queueOrigin() == QueueOrigin.RADIO }
        val item = song.toMediaItemWithOrigin(QueueOrigin.ADD_TO_QUEUE)
        if (firstRadioIdx != null) {
            mc.addMediaItem(firstRadioIdx, item)
        } else {
            mc.addMediaItem(item)
        }
        _uiState.update { it.copy(statusMessage = "Added to queue: ${song.title}") }
        syncFromController(mc)
        persistState(mc, force = true)
        if (!isApplyingRemoteRoomSync) _hostPlaybackEvents.tryEmit(RoomHostPlaybackEvent.QueueChanged)
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val mc = controller ?: return
        if (fromIndex == toIndex) return
        if (fromIndex !in 0 until mc.mediaItemCount || toIndex !in 0 until mc.mediaItemCount) return
        mc.moveMediaItem(fromIndex, toIndex)
        syncFromController(mc)
        persistState(mc, force = true)
        if (!isApplyingRemoteRoomSync) _hostPlaybackEvents.tryEmit(RoomHostPlaybackEvent.QueueChanged)
    }

    fun removeQueueItem(index: Int) {
        val mc = controller ?: return
        if (index !in 0 until mc.mediaItemCount) return
        mc.removeMediaItem(index)
        syncFromController(mc)
        persistState(mc, force = true)
        if (!isApplyingRemoteRoomSync) _hostPlaybackEvents.tryEmit(RoomHostPlaybackEvent.QueueChanged)
    }

    fun clearQueueExceptCurrent() {
        val mc = controller ?: return
        consecutivePlaybackErrors = 0
        queueGeneration++
        initialRadioJob?.cancel()
        radioContinuationJob?.cancel()
        filterQueueJob?.cancel()
        isLoadingRadioContinuation = false
        activeRadioContinuationToken = null
        activeCollectionMode = false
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
        if (!isApplyingRemoteRoomSync) _hostPlaybackEvents.tryEmit(RoomHostPlaybackEvent.QueueChanged)
    }

    private fun sendManualPauseState(mc: MediaController, pausedByUser: Boolean) {
        isManuallyPausedByUser = pausedByUser
        runCatching {
            val args = Bundle().apply { putBoolean(MusicService.EXTRA_MANUALLY_PAUSED, pausedByUser) }
            mc.sendCustomCommand(SessionCommand(MusicService.COMMAND_SET_MANUALLY_PAUSED, Bundle.EMPTY), args)
        }
    }

    fun togglePlayPause() {
        if (!isApplyingRemoteRoomSync && isGuestInListenTogetherRoom) {
            onGuestLocalTogglePause?.invoke()
            return
        }
        val mc = controller ?: return
        val currentlyPlaying = mc.isPlaying || mc.playWhenReady
        com.nivak.player.util.AppLogger.log("Action", "${if (currentlyPlaying) "Pause" else "Play"} '${_uiState.value.currentSong?.title}' pos=${mc.currentPosition}ms")
        // Optimistic immediate UI update & instant 0ms audio pause/play
        _uiState.update { it.copy(isPlaying = !currentlyPlaying) }
        cancelActiveFadeAndRestoreVolume(mc)
        if (currentlyPlaying) {
            sendManualPauseState(mc, true)
            mc.playWhenReady = false
            mc.pause()
        } else {
            consecutivePlaybackErrors = 0
            sendManualPauseState(mc, false)
            if (mc.playbackState == Player.STATE_ENDED && mc.mediaItemCount > 0) {
                mc.seekTo(0L)
            }
            if (mc.playbackState == Player.STATE_IDLE && mc.mediaItemCount > 0) {
                mc.prepare()
            }
            mc.playWhenReady = true
            mc.play()
        }
        if (!isApplyingRemoteRoomSync) {
            _hostPlaybackEvents.tryEmit(
                RoomHostPlaybackEvent.PlayPauseChanged(
                    isPlaying = !currentlyPlaying,
                    positionMs = mc.currentPosition.coerceAtLeast(0L)
                )
            )
        }
    }

    /** Pauses active playback for temporary full-screen audio previews (e.g. Replay story). */
    fun pauseForOverlay(): Boolean {
        val mc = controller ?: return false
        val currentlyPlaying = mc.isPlaying || mc.playWhenReady
        if (!currentlyPlaying) return false
        _uiState.update { it.copy(isPlaying = false) }
        cancelActiveFadeAndRestoreVolume(mc)
        sendManualPauseState(mc, true)
        mc.playWhenReady = false
        mc.pause()
        return true
    }

    /** Resumes playback only if it was paused by [pauseForOverlay]. */
    fun resumeAfterOverlay() {
        val mc = controller ?: return
        consecutivePlaybackErrors = 0
        sendManualPauseState(mc, false)
        if (mc.playbackState == Player.STATE_IDLE && mc.mediaItemCount > 0) {
            mc.prepare()
        }
        _uiState.update { it.copy(isPlaying = true) }
        mc.playWhenReady = true
        mc.play()
    }

    fun skipNext() {
        if (!isApplyingRemoteRoomSync && isGuestInListenTogetherRoom) {
            showStatusMessage("Host controls playback in Listen Together")
            return
        }
        val mc = controller ?: return
        com.nivak.player.util.AppLogger.log("Action", "Skip Next from '${_uiState.value.currentSong?.title}' idx=${mc.currentMediaItemIndex}/${mc.mediaItemCount}")
        val holdPausedForSyncStart = !isApplyingRemoteRoomSync && interceptHostTrackForSyncStart
        consecutivePlaybackErrors = 0
        cancelActiveFadeAndRestoreVolume(mc)
        sendManualPauseState(mc, holdPausedForSyncStart)
        lastUpgradeCheckedKey = ""
        pendingDirection = 1
        val timeline = mc.currentTimeline
        val targetIdx = if (!timeline.isEmpty && mc.currentMediaItemIndex in 0 until timeline.windowCount) {
            val nextW = timeline.getNextWindowIndex(mc.currentMediaItemIndex, mc.repeatMode, mc.shuffleModeEnabled)
            if (nextW != androidx.media3.common.C.INDEX_UNSET) nextW else if (mc.mediaItemCount > 0) 0 else -1
        } else -1
        val queue = _uiState.value.queue
        if (targetIdx in queue.indices) {
            val nextSong = queue[targetIdx]
            if (nextSong.id != lastTransitionSongId) {
                lastTransitionSongId = nextSong.id
                transitionNonceCounter++
            }
            val nowElapsed = SystemClock.elapsedRealtime()
            _positionState.value = PlaybackPositionState(0L, nextSong.durationMs, nowElapsed)
            _uiState.update {
                it.copy(
                    currentSong = nextSong,
                    currentIndex = targetIdx,
                    isPlaying = !holdPausedForSyncStart,
                    positionMs = 0L,
                    durationMs = nextSong.durationMs,
                    positionUpdatedAtMs = nowElapsed,
                    transitionDirection = 1,
                    transitionNonce = transitionNonceCounter,
                    isUpgradingQuality = false
                )
            }
            maybeTriggerQualityUpgrade(nextSong, resetKey = true)
            if (!isApplyingRemoteRoomSync) {
                _hostPlaybackEvents.tryEmit(
                    RoomHostPlaybackEvent.TrackChanged(
                        song = nextSong,
                        videoId = resolveYtVideoIdAny(nextSong),
                        queue = queue.map { it to resolveYtVideoIdAny(it) }
                    )
                )
            }
        }
        if (mc.hasNextMediaItem()) {
            mc.seekToNextMediaItem()
        } else if (mc.mediaItemCount > 0) {
            mc.seekTo(0, 0L)
        }
        mc.playWhenReady = !holdPausedForSyncStart
        if (holdPausedForSyncStart) mc.pause() else mc.play()
    }

    fun skipPrevious() {
        if (!isApplyingRemoteRoomSync && isGuestInListenTogetherRoom) {
            showStatusMessage("Host controls playback in Listen Together")
            return
        }
        val mc = controller ?: return
        com.nivak.player.util.AppLogger.log("Action", "Skip Previous from '${_uiState.value.currentSong?.title}' pos=${mc.currentPosition}ms")
        val holdPausedForSyncStart = !isApplyingRemoteRoomSync && interceptHostTrackForSyncStart
        consecutivePlaybackErrors = 0
        cancelActiveFadeAndRestoreVolume(mc)
        sendManualPauseState(mc, holdPausedForSyncStart)
        pendingDirection = -1
        if (mc.currentPosition > 3500L) {
            val nowElapsed = SystemClock.elapsedRealtime()
            val curDur = _positionState.value.durationMs.takeIf { it > 0L } ?: _uiState.value.durationMs
            _positionState.value = PlaybackPositionState(0L, curDur, nowElapsed)
            _uiState.update {
                it.copy(isPlaying = true, positionMs = 0L, positionUpdatedAtMs = nowElapsed)
            }
            mc.seekTo(0L)
            mc.playWhenReady = true
            mc.play()
            if (!isApplyingRemoteRoomSync) {
                _hostPlaybackEvents.tryEmit(RoomHostPlaybackEvent.SeekChanged(0L, isPlaying = true))
            }
            return
        }
        lastUpgradeCheckedKey = ""
        val timeline = mc.currentTimeline
        val targetIdx = if (!timeline.isEmpty && mc.currentMediaItemIndex in 0 until timeline.windowCount) {
            timeline.getPreviousWindowIndex(mc.currentMediaItemIndex, mc.repeatMode, mc.shuffleModeEnabled)
        } else androidx.media3.common.C.INDEX_UNSET
        val queue = _uiState.value.queue
        if (targetIdx in queue.indices) {
            val prevSong = queue[targetIdx]
            if (prevSong.id != lastTransitionSongId) {
                lastTransitionSongId = prevSong.id
                transitionNonceCounter++
            }
            val nowElapsed = SystemClock.elapsedRealtime()
            _positionState.value = PlaybackPositionState(0L, prevSong.durationMs, nowElapsed)
            _uiState.update {
                it.copy(
                    currentSong = prevSong,
                    currentIndex = targetIdx,
                    isPlaying = !holdPausedForSyncStart,
                    positionMs = 0L,
                    durationMs = prevSong.durationMs,
                    positionUpdatedAtMs = nowElapsed,
                    transitionDirection = -1,
                    transitionNonce = transitionNonceCounter,
                    isUpgradingQuality = false
                )
            }
            maybeTriggerQualityUpgrade(prevSong, resetKey = true)
            if (!isApplyingRemoteRoomSync) {
                _hostPlaybackEvents.tryEmit(
                    RoomHostPlaybackEvent.TrackChanged(
                        song = prevSong,
                        videoId = resolveYtVideoIdAny(prevSong),
                        queue = queue.map { it to resolveYtVideoIdAny(it) }
                    )
                )
            }
        }
        if (mc.hasPreviousMediaItem()) {
            mc.seekToPreviousMediaItem()
        } else {
            mc.seekTo(0L)
        }
        mc.playWhenReady = !holdPausedForSyncStart
        if (holdPausedForSyncStart) mc.pause() else mc.play()
    }

    fun seekTo(positionMs: Long) {
        if (!isApplyingRemoteRoomSync && isGuestInListenTogetherRoom) {
            showStatusMessage("Host controls playback in Listen Together")
            return
        }
        val mc = controller ?: return
        cancelActiveFadeAndRestoreVolume(mc)
        val clamped = positionMs.coerceAtLeast(0L)
        com.nivak.player.util.AppLogger.log("Action", "Seek bar -> ${clamped}ms on '${_uiState.value.currentSong?.title}'")
        if (!isApplyingRemoteRoomSync && !isGuestInListenTogetherRoom) {
            lastUserSeekSongId = _uiState.value.currentSong?.id ?: -1L
            lastUserSeekPositionMs = clamped
            lastUserSeekElapsedMs = SystemClock.elapsedRealtime()
        }
        mc.seekTo(clamped)
        val nowElapsed = SystemClock.elapsedRealtime()
        val dur = _positionState.value.durationMs.takeIf { it > 0L } ?: _uiState.value.durationMs
        _positionState.value = PlaybackPositionState(
            positionMs = clamped,
            durationMs = dur,
            positionUpdatedAtMs = nowElapsed
        )
        _uiState.update {
            it.copy(
                positionMs = clamped,
                positionUpdatedAtMs = nowElapsed
            )
        }
        if (!isApplyingRemoteRoomSync) {
            _hostPlaybackEvents.tryEmit(
                RoomHostPlaybackEvent.SeekChanged(
                    positionMs = clamped,
                    isPlaying = mc.isPlaying || mc.playWhenReady
                )
            )
        }
        _uiState.value.currentSong?.let { current ->
            discordRpcManager.onPlaybackUpdated(
                song = current,
                isPlaying = mc.isPlaying || mc.playWhenReady,
                positionMs = clamped,
                durationMs = dur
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
            val fadeWindowMs = if (fadeOutBeforePausing) 30_000L else 5_000L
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
        com.nivak.player.util.AppLogger.log("Status", message)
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

    fun selectAudioOutputDevice(deviceId: Int?) {
        audioPipelineStateHolder.selectPreferredDevice(deviceId)
    }

    fun getEqualizerInfo() = equalizerManager.getInfo()

    // ── Listen Together Room Sync Helpers ──────────────────────────────────────

    fun resolveVideoIdForRoom(song: Song): String? = resolveYtVideoIdAny(song)

    fun getLocalPositionMs(): Long = controller?.currentPosition?.coerceAtLeast(0L) ?: _positionState.value.positionMs

    fun getLocalPlayWhenReady(): Boolean = controller?.playWhenReady == true

    fun isLocalMediaReady(): Boolean = controller?.playbackState == Player.STATE_READY

    fun isControllerConnected(): Boolean = controller != null

    fun getLocalPlaybackState(): Int = controller?.playbackState ?: Player.STATE_IDLE

    fun getLocalMediaItemCount(): Int = controller?.mediaItemCount ?: 0

    fun getLoadedMediaId(): String? = controller?.currentMediaItem?.mediaId

    fun setRoomPlaybackSpeed(speed: Float) {
        val mc = controller ?: return
        val clamped = speed.coerceIn(0.85f, 1.15f)
        runCatching { mc.setPlaybackSpeed(clamped) }
    }

    fun applySyncSeek(positionMs: Long) {
        val mc = controller ?: return
        val wasApplying = isApplyingRemoteRoomSync
        isApplyingRemoteRoomSync = true
        try {
            val clamped = positionMs.coerceAtLeast(0L)
            mc.seekTo(clamped)
            val nowElapsed = SystemClock.elapsedRealtime()
            val dur = _positionState.value.durationMs.takeIf { it > 0L } ?: _uiState.value.durationMs
            _positionState.value = PlaybackPositionState(clamped, dur, nowElapsed)
            _uiState.update { it.copy(positionMs = clamped, positionUpdatedAtMs = nowElapsed) }
        } finally {
            isApplyingRemoteRoomSync = wasApplying
        }
    }

    fun setRoomPlaybackPlaying(playing: Boolean, seekToMs: Long? = null) {
        val mc = controller ?: return
        val wasApplying = isApplyingRemoteRoomSync
        isApplyingRemoteRoomSync = true
        try {
            cancelActiveFadeAndRestoreVolume(mc)
            if (seekToMs != null) {
                mc.seekTo(seekToMs.coerceAtLeast(0L))
            }
            if (playing) {
                sendManualPauseState(mc, false)
                if (mc.playbackState == Player.STATE_IDLE && mc.mediaItemCount > 0) mc.prepare()
                mc.playWhenReady = true
                mc.play()
            } else {
                sendManualPauseState(mc, true)
                mc.playWhenReady = false
                mc.pause()
            }
            syncFromController(mc)
        } finally {
            isApplyingRemoteRoomSync = wasApplying
        }
    }

    fun loadTrackForRoom(
        song: Song,
        nextSong: Song?,
        startPosMs: Long,
        autoPlay: Boolean
    ) {
        val mc = controller ?: return
        val wasApplying = isApplyingRemoteRoomSync
        isApplyingRemoteRoomSync = true
        try {
            val items = buildList {
                songCache[song.id] = song
                add(song)
                if (nextSong != null && nextSong.id != song.id) {
                    songCache[nextSong.id] = nextSong
                    add(nextSong)
                }
            }
            val mediaItems = items.mapIndexed { idx, s ->
                s.toMediaItemWithOrigin(if (idx == 0) QueueOrigin.PRIMARY else QueueOrigin.COLLECTION)
            }
            cancelActiveFadeAndRestoreVolume(mc)
            sendManualPauseState(mc, !autoPlay)
            if (song.id != lastTransitionSongId) {
                lastTransitionSongId = song.id
                transitionNonceCounter++
            }
            val nowElapsed = SystemClock.elapsedRealtime()
            _positionState.value = PlaybackPositionState(startPosMs.coerceAtLeast(0L), song.durationMs, nowElapsed)
            _uiState.update {
                it.copy(
                    currentSong = song,
                    queue = items,
                    currentIndex = 0,
                    isPlaying = autoPlay,
                    positionMs = startPosMs.coerceAtLeast(0L),
                    durationMs = song.durationMs,
                    positionUpdatedAtMs = nowElapsed,
                    transitionDirection = 1,
                    transitionNonce = transitionNonceCounter
                )
            }
            mc.setMediaItems(mediaItems, 0, startPosMs.coerceAtLeast(0L))
            mc.setPlaybackSpeed(1.0f)
            mc.playWhenReady = autoPlay
            mc.prepare()
            if (autoPlay) mc.play() else mc.pause()
            warmAndPrefetchBuiltInStreams(song, items, 0)
        } finally {
            isApplyingRemoteRoomSync = wasApplying
        }
    }

    fun warmNextTrackForRoom(videoId: String) {
        if (videoId.length != 11) return
        scope.launch(Dispatchers.IO) {
            runCatching { sourceManager.resolveBuiltInStream(videoId) }
        }
    }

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

/**
 * Prevents infinite queue-skip loops and preserves online tracks/queues on transient streaming failures.
 */
internal object PlaybackErrorPolicy {
    enum class Action {
        REMOVE_AND_ADVANCE,
        REMOVE_AND_DELETE_LOCAL_AND_ADVANCE,
        PAUSE_AND_NOTIFY
    }

    data class Decision(
        val action: Action,
        val message: String
    )

    fun isOnlineMedia(song: Song?, uri: String?): Boolean {
        if (song != null && song.id < 0L) return true
        val checkUri = (uri ?: song?.contentUri).orEmpty().trim().lowercase()
        return checkUri.startsWith(com.nivak.player.data.sources.SourceManager.LAZY_YT_SCHEME) ||
            checkUri.startsWith("ytmusic://") ||
            checkUri.startsWith("http://") ||
            checkUri.startsWith("https://") ||
            checkUri.startsWith("tdlib://")
    }

    fun advanceOffsetAndLength(
        position: Long,
        length: Long,
        bytesAlreadyRead: Long
    ): Pair<Long, Long> {
        val safeRead = bytesAlreadyRead.coerceAtLeast(0L)
        val nextPos = position + safeRead
        val nextLen = if (length == androidx.media3.common.C.LENGTH_UNSET.toLong()) {
            androidx.media3.common.C.LENGTH_UNSET.toLong()
        } else {
            (length - safeRead).coerceAtLeast(0L)
        }
        return nextPos to nextLen
    }

    /**
     * Computes a resumed [androidx.media3.datasource.DataSpec] starting at [spec.position + bytesAlreadyRead]
     * so mid-stream retry opens never rewind back to byte 0 and corrupt active demuxer framing.
     */
    fun advanceDataSpecForRetry(
        spec: androidx.media3.datasource.DataSpec,
        bytesAlreadyRead: Long
    ): androidx.media3.datasource.DataSpec {
        val (nextPos, nextLen) = advanceOffsetAndLength(spec.position, spec.length, bytesAlreadyRead)
        return spec.buildUpon()
            .setPosition(nextPos)
            .setLength(nextLen)
            .build()
    }

    /**
     * Allows a single same-song retry right after a user seek gesture so range-seek errors
     * recover cleanly at the seeked timestamp instead of skipping across the queue.
     */
    fun shouldRetrySameSongSeek(
        isOnline: Boolean,
        songId: Long,
        lastSeekSongId: Long,
        elapsedSinceSeekMs: Long,
        alreadyRetried: Boolean,
        isGuestInListenTogether: Boolean
    ): Boolean {
        if (!isOnline || isGuestInListenTogether || alreadyRetried) return false
        if (songId == -1L || songId != lastSeekSongId) return false
        return elapsedSinceSeekMs in 0L..8_000L
    }

    fun formatErrorDetail(error: PlaybackException): String {
        var cur: Throwable? = error
        var httpCode: Int? = null
        var depth = 0
        while (cur != null && depth < 6) {
            if (cur is androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) {
                httpCode = cur.responseCode
                break
            }
            cur = cur.cause
            depth++
        }
        return if (httpCode != null) "HTTP $httpCode" else error.errorCodeName
    }

    fun decide(
        isOnline: Boolean,
        consecutiveErrors: Int,
        hasMoreTracksAfterFailing: Boolean,
        title: String,
        errorDetail: String? = null
    ): Decision {
        val safeTitle = title.ifBlank { "Track" }
        val suffix = errorDetail?.trim()?.takeIf { it.isNotEmpty() }?.let { " ($it)" }.orEmpty()
        return if (isOnline) {
            if (consecutiveErrors < 2 && hasMoreTracksAfterFailing) {
                Decision(
                    action = Action.REMOVE_AND_ADVANCE,
                    message = "Could not stream \"$safeTitle\"$suffix — trying next track"
                )
            } else {
                Decision(
                    action = Action.PAUSE_AND_NOTIFY,
                    message = "Unable to stream \"$safeTitle\"$suffix. Check internet connection or tap Play to retry."
                )
            }
        } else {
            if (consecutiveErrors < 3 && hasMoreTracksAfterFailing) {
                Decision(
                    action = Action.REMOVE_AND_DELETE_LOCAL_AND_ADVANCE,
                    message = "Skipped \"$safeTitle\" (file unavailable or corrupted)"
                )
            } else {
                Decision(
                    action = Action.PAUSE_AND_NOTIFY,
                    message = "Stopped: local file \"$safeTitle\" is unavailable or corrupted"
                )
            }
        }
    }
}
