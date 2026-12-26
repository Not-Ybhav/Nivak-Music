package com.nivak.player.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DecoderCounters
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultAllocator
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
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
import com.nivak.player.domain.model.AudioPipelineTelemetry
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
    @Inject lateinit var audioPipelineStateHolder: AudioPipelineStateHolder
    @Inject lateinit var onlineStreamPrefetcher: com.nivak.player.data.addons.OnlineStreamPrefetcher
    @Inject lateinit var sourceManager: com.nivak.player.data.sources.SourceManager

    private val playerPipelineSnapshots = java.util.IdentityHashMap<ExoPlayer, AudioPipelineTelemetry>()

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaSession: MediaSession? = null

    private lateinit var audioAttributes: AudioAttributes
    private lateinit var activePlayer: ExoPlayer
    private lateinit var standbyPlayer: ExoPlayer

    private var currentSettings: AppSettings = AppSettings()
    private var autoMixMonitorJob: Job? = null
    private var crossfadeJob: Job? = null
    private var audioManager: AudioManager? = null
    private var audioModeChangedListener: Any? = null
    private var isCrossfading = false
    private var isUpgradingStreamSwap = false
    private var qualityUpgradeSwapJob: Job? = null
    private var crossfadeGeneration = 0L
    private var pausedAtEndDuringCrossfade = false
    private var activeCrossfadeIncoming: ExoPlayer? = null
    private var streamDiskCache: SimpleCache? = null
    private var eqAttachJob: Job? = null
    private var standbyPreparedMediaId: String? = null
    private var standbyPreparedIndex: Int = C.INDEX_UNSET
    private var standbyQueueSignature: Int = 0
    private var isStandbyReady = false

    private val activeListener = object : Player.Listener {
        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            attachEq(audioSessionId)
            audioPipelineStateHolder.updateSessionId(audioSessionId)
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (playWhenReady && isCallActiveOrRinging()) {
                pauseAllForInterruption()
                return
            }
            if (!playWhenReady && (
                    reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS ||
                        reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY
                    )
            ) {
                if (isCrossfading) {
                    abortCrossfade(restoreVolume = true)
                }
                runCatching {
                    if (standbyPlayer.playWhenReady || standbyPlayer.isPlaying) {
                        standbyPlayer.pause()
                    }
                }
                return
            }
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
            if (playbackState == Player.STATE_READY) {
                ensureTelemetryPopulated(activePlayer)
            }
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
            if (!isCrossfading && !isUpgradingStreamSwap) {
                clearStandby()
            }
            if (mediaItem == null) {
                playerPipelineSnapshots[activePlayer] = AudioPipelineTelemetry(audioSessionId = activePlayer.audioSessionId.coerceAtLeast(0))
                audioPipelineStateHolder.resetTrackTelemetry(keepSessionId = true)
            } else {
                ensureTelemetryPopulated(activePlayer)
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

        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        registerCallStateMonitor()

        activePlayer = buildExoPlayer(handleAudioFocus = true)
        standbyPlayer = buildExoPlayer(handleAudioFocus = false)

        activePlayer.addListener(activeListener)
        standbyPlayer.addListener(standbyListener)
        attachPipelineAnalytics(activePlayer)
        attachPipelineAnalytics(standbyPlayer)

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

        serviceScope.launch {
            audioPipelineStateHolder.preferredOutputDeviceId.collect { devId ->
                val deviceInfo = if (devId == null) null else {
                    runCatching {
                        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                        am?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.firstOrNull { it.id == devId }
                    }.getOrNull()
                }
                runCatching { activePlayer.setPreferredAudioDevice(deviceInfo) }
                runCatching { standbyPlayer.setPreferredAudioDevice(deviceInfo) }
            }
        }

        startAutoMixMonitor()
    }

    private fun attachPipelineAnalytics(player: ExoPlayer) {
        player.addAnalyticsListener(object : AnalyticsListener {
            private fun updateSnap(block: (AudioPipelineTelemetry) -> AudioPipelineTelemetry) {
                val updated = block(playerPipelineSnapshots[player] ?: AudioPipelineTelemetry())
                playerPipelineSnapshots[player] = updated
                if (player === activePlayer) {
                    audioPipelineStateHolder.setSnapshot(updated)
                }
            }

            override fun onAudioSessionIdChanged(
                eventTime: AnalyticsListener.EventTime,
                audioSessionId: Int
            ) {
                updateSnap { it.copy(audioSessionId = audioSessionId.coerceAtLeast(0)) }
            }

            override fun onAudioDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long
            ) {
                updateSnap { it.copy(decoderName = decoderName.takeIf { d -> d.isNotBlank() }) }
            }

            @Deprecated("Deprecated in Java")
            override fun onAudioDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializationDurationMs: Long
            ) {
                updateSnap { it.copy(decoderName = decoderName.takeIf { d -> d.isNotBlank() }) }
            }

            override fun onAudioInputFormatChanged(
                eventTime: AnalyticsListener.EventTime,
                format: Format,
                decoderReuseEvaluation: DecoderReuseEvaluation?
            ) {
                val bitDepth = AudioPipelineStateHolder.pcmEncodingBitDepth(format.pcmEncoding)
                updateSnap {
                    it.copy(
                        inputMimeType = format.sampleMimeType?.takeIf { m -> m.isNotBlank() },
                        inputSampleRateHz = format.sampleRate.coerceAtLeast(0),
                        inputChannelCount = format.channelCount.coerceAtLeast(0),
                        inputBitDepth = bitDepth,
                        inputBitrateBps = format.bitrate.coerceAtLeast(0)
                    )
                }
            }

            override fun onAudioTrackInitialized(
                eventTime: AnalyticsListener.EventTime,
                audioTrackConfig: AudioSink.AudioTrackConfig
            ) {
                updateSnap {
                    it.copy(
                        sinkSampleRateHz = audioTrackConfig.sampleRate.coerceAtLeast(0),
                        sinkEncodingLabel = AudioPipelineStateHolder.audioTrackEncodingLabel(audioTrackConfig.encoding),
                        sinkChannelCount = AudioPipelineStateHolder.channelConfigToCount(audioTrackConfig.channelConfig),
                        sinkOffload = audioTrackConfig.offload,
                        sinkBufferSizeBytes = audioTrackConfig.bufferSize.coerceAtLeast(0)
                    )
                }
            }

            override fun onAudioTrackReleased(
                eventTime: AnalyticsListener.EventTime,
                audioTrackConfig: AudioSink.AudioTrackConfig
            ) {
                updateSnap {
                    it.copy(
                        sinkSampleRateHz = 0,
                        sinkEncodingLabel = null,
                        sinkChannelCount = 0,
                        sinkOffload = false,
                        sinkBufferSizeBytes = 0
                    )
                }
            }

            override fun onAudioDisabled(
                eventTime: AnalyticsListener.EventTime,
                counters: DecoderCounters
            ) {
                updateSnap { prev ->
                    AudioPipelineTelemetry(audioSessionId = prev.audioSessionId)
                }
            }
        })
    }

    private fun getOrCreateStreamCache(): SimpleCache? {
        streamDiskCache?.let { return it }
        return runCatching {
            val cacheDir = java.io.File(cacheDir, "nivak_stream_cache")
            SimpleCache(
                cacheDir,
                LeastRecentlyUsedCacheEvictor(128L * 1024L * 1024L),
                StandaloneDatabaseProvider(this)
            ).also { streamDiskCache = it }
        }.getOrNull()
    }

    private fun buildExoPlayer(handleAudioFocus: Boolean): ExoPlayer {
        val renderersFactory = DefaultRenderersFactory(this)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)

        // Instant-start buffering thresholds (250ms initial playback instead of default 2500ms)
        val loadControl = DefaultLoadControl.Builder()
            .setAllocator(DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE))
            .setBufferDurationsMs(
                12_000, // minBufferMs
                45_000, // maxBufferMs
                250,    // bufferForPlaybackMs
                900     // bufferForPlaybackAfterRebufferMs
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val httpFactory = androidx.media3.datasource.DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(6_000)
            .setReadTimeoutMs(10_000)
        val upstreamFactory: DataSource.Factory = getOrCreateStreamCache()?.let { cache ->
            CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(httpFactory)
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        } ?: httpFactory
        val defaultFactory = DefaultDataSource.Factory(this, upstreamFactory)
        val tdLibFactory = TdLibDataSource.Factory(tdLibManager)
        val routingFactory = DataSource.Factory {
            val defaultSource = defaultFactory.createDataSource()
            val tdLibSource = tdLibFactory.createDataSource()
            object : DataSource {
                private var active: DataSource? = null
                private var activeLazyVideoId: String? = null
                private var currentDataSpec: androidx.media3.datasource.DataSpec? = null

                override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) {
                    defaultSource.addTransferListener(transferListener)
                    tdLibSource.addTransferListener(transferListener)
                }

                override fun open(dataSpec: androidx.media3.datasource.DataSpec): Long {
                    val uri = dataSpec.uri
                    val scheme = uri.scheme
                    if (scheme == "tdlib") {
                        active = tdLibSource
                        activeLazyVideoId = null
                        currentDataSpec = null
                        return tdLibSource.open(dataSpec)
                    }
                    if (scheme == com.nivak.player.data.sources.SourceManager.LAZY_YT_SCHEME || scheme == "ytmusic") {
                        val videoId = when (scheme) {
                            "ytmusic" -> uri.host?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment.orEmpty()
                            else -> uri.lastPathSegment.orEmpty()
                        }
                        activeLazyVideoId = videoId
                        currentDataSpec = dataSpec
                        return openResolvedLazy(videoId, dataSpec, forceRefresh = false)
                    }
                    activeLazyVideoId = null
                    currentDataSpec = null
                    val extraHeaders = com.nivak.player.data.addons.StreamTransportRegistry.headersFor(uri.toString())
                    active = defaultSource
                    return if (extraHeaders.isNotEmpty() && scheme?.startsWith("http") == true) {
                        defaultSource.open(
                            dataSpec.buildUpon()
                                .setHttpRequestHeaders(dataSpec.httpRequestHeaders + extraHeaders)
                                .build()
                        )
                    } else {
                        defaultSource.open(dataSpec)
                    }
                }

                private fun openResolvedLazy(
                    videoId: String,
                    dataSpec: androidx.media3.datasource.DataSpec,
                    forceRefresh: Boolean
                ): Long {
                    val stream = kotlinx.coroutines.runBlocking {
                        sourceManager.resolveBuiltInStream(videoId, forceRefresh = forceRefresh)
                    }.getOrElse { err ->
                        throw java.io.IOException(err.message ?: "Failed to resolve stream for $videoId", err)
                    }
                    val targetSpec = dataSpec.buildUpon()
                        .setUri(Uri.parse(stream.url))
                        .setKey("yt_${videoId}_${stream.codec}_${stream.bitrateKbps}")
                        .setHttpRequestHeaders(dataSpec.httpRequestHeaders + stream.headers)
                        .build()
                    active = defaultSource
                    return try {
                        defaultSource.open(targetSpec)
                    } catch (e: androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) {
                        if (!forceRefresh && (e.responseCode == 403 || e.responseCode == 404 || e.responseCode == 410)) {
                            runCatching { defaultSource.close() }
                            sourceManager.invalidateBuiltInStream(videoId)
                            openResolvedLazy(videoId, dataSpec, forceRefresh = true)
                        } else {
                            throw e
                        }
                    }
                }

                override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                    val src = active ?: return C.RESULT_END_OF_INPUT
                    return try {
                        src.read(buffer, offset, length)
                    } catch (e: androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) {
                        val vid = activeLazyVideoId
                        val spec = currentDataSpec
                        if (vid != null && spec != null && (e.responseCode == 403 || e.responseCode == 410)) {
                            runCatching { src.close() }
                            sourceManager.invalidateBuiltInStream(vid)
                            openResolvedLazy(vid, spec, forceRefresh = true)
                            src.read(buffer, offset, length)
                        } else {
                            throw e
                        }
                    }
                }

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
            .setLoadControl(loadControl)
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
                    if (isCrossfading || isUpgradingStreamSwap) return@runCatching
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
                    val nextUri = nextItem.localConfiguration?.uri?.toString().orEmpty()
                    val reachedMidway = durationMs > 0L && positionMs >= (durationMs / 2L)

                    // Midway online queue prefetch: resolve next placeholder ytmusic:// item from
                    // the fastest highest-quality BitChord addon BEFORE AutoMix blend window arrives!
                    if (onlineStreamPrefetcher.isUnresolvedOnlineUri(nextUri) &&
                        (reachedMidway || remainingMs <= fadeWindowMs + 25_000L)
                    ) {
                        val meta = nextItem.mediaMetadata
                        val placeholderId = nextItem.mediaId.toLongOrNull() ?: 0L
                        val targetIndex = nextIndex
                        autoMixStateHolder.updateStatusText("Prefetching next…")
                        serviceScope.launch(Dispatchers.IO) {
                            val resolved = onlineStreamPrefetcher.resolveOnlineItem(
                                placeholderId = placeholderId,
                                title = meta.title?.toString().orEmpty(),
                                artist = meta.artist?.toString().orEmpty(),
                                album = meta.albumTitle?.toString().orEmpty(),
                                durationMs = 0L,
                                artworkUrl = meta.artworkUri?.toString(),
                                sourceKey = nextUri
                            ) ?: return@launch
                            kotlinx.coroutines.withContext(Dispatchers.Main) {
                                if (targetIndex in 0 until activePlayer.mediaItemCount &&
                                    activePlayer.getMediaItemAt(targetIndex).mediaId == nextItem.mediaId
                                ) {
                                    activePlayer.replaceMediaItem(targetIndex, resolved.toMediaItem())
                                    val newSig = computeQueueSignature(activePlayer)
                                    prepareStandby(targetIndex, resolved.id.toString(), newSig)
                                }
                            }
                        }
                        return@runCatching
                    }

                    // Pre-load & buffer upcoming track onto standbyPlayer well ahead of blend window
                    if (!onlineStreamPrefetcher.isUnresolvedOnlineUri(nextUri) &&
                        (reachedMidway || remainingMs <= fadeWindowMs + 15_000L) &&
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

    private fun completeRoleSwap(
        oldActive: ExoPlayer,
        newActive: ExoPlayer,
        preservePlayWhenReady: Boolean = true
    ) {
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
            val shouldPauseAtEnd = !currentSettings.gaplessPlayback &&
                !currentSettings.autoMixEnabled &&
                currentSettings.crossfadeSeconds == 0
            newActive.pauseAtEndOfMediaItems = shouldPauseAtEnd
            newActive.volume = 1f
            newActive.playWhenReady = preservePlayWhenReady
            if (preservePlayWhenReady && newActive.playbackState == Player.STATE_READY && !newActive.isPlaying) {
                newActive.play()
            }

            // Transfer Android AudioFocus & noisy-output handling strictly to the newly active player
            oldActive.setAudioAttributes(audioAttributes, false)
            oldActive.setHandleAudioBecomingNoisy(false)
            newActive.setAudioAttributes(audioAttributes, true)
            newActive.setHandleAudioBecomingNoisy(true)

            newActive.addListener(activeListener)
            oldActive.addListener(standbyListener)

            activePlayer = newActive
            standbyPlayer = oldActive

            // Keep oldActive silenced & prevented from auto-advancing while Media3 swaps session
            oldActive.volume = 0f
            oldActive.playWhenReady = false

            mediaSession?.setPlayer(newActive)
            autoMixStateHolder.markSwapped()
            val swappedSnapshot = (playerPipelineSnapshots[newActive] ?: AudioPipelineTelemetry())
                .let { snap ->
                    val sid = newActive.audioSessionId.coerceAtLeast(0)
                    if (sid > 0 && snap.audioSessionId <= 0) snap.copy(audioSessionId = sid) else snap
                }
            playerPipelineSnapshots[newActive] = swappedSnapshot
            audioPipelineStateHolder.setSnapshot(swappedSnapshot)
            ensureTelemetryPopulated(newActive)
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

    private fun ensureTelemetryPopulated(player: ExoPlayer) {
        val current = playerPipelineSnapshots[player] ?: AudioPipelineTelemetry()
        val fmt = player.audioFormat
        val sid = player.audioSessionId.coerceAtLeast(0)
        val merged = current.copy(
            inputMimeType = current.inputMimeType ?: fmt?.sampleMimeType?.takeIf { it.isNotBlank() },
            inputSampleRateHz = if (current.inputSampleRateHz > 0) current.inputSampleRateHz else (fmt?.sampleRate?.coerceAtLeast(0) ?: 0),
            inputChannelCount = if (current.inputChannelCount > 0) current.inputChannelCount else (fmt?.channelCount?.coerceAtLeast(0) ?: 0),
            inputBitDepth = if (current.inputBitDepth > 0) current.inputBitDepth else AudioPipelineStateHolder.pcmEncodingBitDepth(fmt?.pcmEncoding ?: C.ENCODING_INVALID),
            inputBitrateBps = if (current.inputBitrateBps > 0) current.inputBitrateBps else (fmt?.bitrate?.coerceAtLeast(0) ?: 0),
            audioSessionId = if (current.audioSessionId > 0) current.audioSessionId else sid
        )
        if (merged != current) {
            playerPipelineSnapshots[player] = merged
            if (player === activePlayer) {
                audioPipelineStateHolder.setSnapshot(merged)
            }
        }
    }

    /**
     * Pre-buffers the Hi-Res addon stream silently on [standbyPlayer] at the live playback offset
     * while YouTube Music continues uninterrupted on [activePlayer], then swaps players smoothly
     * with zero playback pause or progress-bar jump.
     */
    private fun performSeamlessQualityUpgrade(
        targetSongId: Long,
        upgradedItem: MediaItem,
        resultFuture: SettableFuture<SessionResult>
    ) {
        qualityUpgradeSwapJob?.cancel()
        qualityUpgradeSwapJob = serviceScope.launch {
            var completed = false
            fun finish(code: Int) {
                if (!completed) {
                    completed = true
                    isUpgradingStreamSwap = false
                    resultFuture.set(SessionResult(code))
                }
            }
            try {
                // Wait briefly if AutoMix crossfade is finishing
                var waitCrossfade = 0
                while (isCrossfading && waitCrossfade < 60 && isActive) {
                    delay(50L)
                    waitCrossfade++
                }
                if (isCrossfading) {
                    finish(SessionResult.RESULT_ERROR_UNKNOWN)
                    return@launch
                }

                val currentIdx = activePlayer.currentMediaItemIndex
                val activeId = activePlayer.currentMediaItem?.mediaId?.toLongOrNull()
                if (activeId != targetSongId || currentIdx !in 0 until activePlayer.mediaItemCount) {
                    finish(SessionResult.RESULT_ERROR_UNKNOWN)
                    return@launch
                }

                val items = MutableList(activePlayer.mediaItemCount) { idx -> activePlayer.getMediaItemAt(idx) }
                items[currentIdx] = upgradedItem

                val dur = activePlayer.duration
                val liveAnchor = activePlayer.currentPosition.coerceAtLeast(0L)

                // If active player is still resolving YT Music before emitting audio, swap directly with zero delay
                if (activePlayer.playbackState != Player.STATE_READY && liveAnchor <= 250L) {
                    val wasPlaying = activePlayer.playWhenReady
                    activePlayer.setMediaItems(items, currentIdx, 0L)
                    activePlayer.prepare()
                    activePlayer.playWhenReady = wasPlaying
                    finish(SessionResult.RESULT_SUCCESS)
                    return@launch
                }

                isUpgradingStreamSwap = true
                clearStandby()

                val initialLookahead = (liveAnchor + 900L).let { p ->
                    if (dur > 2500L) p.coerceAtMost(dur - 800L) else p
                }

                var upgradeStandbyError = false
                val upgradeListener = object : Player.Listener {
                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                        upgradeStandbyError = true
                    }
                }

                standbyPlayer.stop()
                standbyPlayer.clearMediaItems()
                standbyPlayer.volume = 0f
                standbyPlayer.playWhenReady = false
                standbyPlayer.repeatMode = activePlayer.repeatMode
                standbyPlayer.shuffleModeEnabled = activePlayer.shuffleModeEnabled
                standbyPlayer.addListener(upgradeListener)
                try {
                    standbyPlayer.setMediaItems(items, currentIdx, initialLookahead)
                    standbyPlayer.prepare()

                    // Wait for Hi-Res URL to resolve + buffer silently in background while YT Music continues playing
                    var elapsedWaitMs = 0L
                    while (isActive && elapsedWaitMs < 16_000L) {
                        if (activePlayer.currentMediaItem?.mediaId?.toLongOrNull() != targetSongId) {
                            clearStandby()
                            finish(SessionResult.RESULT_ERROR_UNKNOWN)
                            return@launch
                        }
                        if (upgradeStandbyError) {
                            clearStandby()
                            finish(SessionResult.RESULT_ERROR_UNKNOWN)
                            return@launch
                        }
                        if (standbyPlayer.playbackState == Player.STATE_READY) break
                        delay(30L)
                        elapsedWaitMs += 30L
                    }
                } finally {
                    standbyPlayer.removeListener(upgradeListener)
                }

                if (standbyPlayer.playbackState != Player.STATE_READY) {
                    clearStandby()
                    finish(SessionResult.RESULT_ERROR_UNKNOWN)
                    return@launch
                }

                // Re-align standby precisely to active playback millisecond
                val nowPos = activePlayer.currentPosition.coerceAtLeast(0L)
                val alignedTarget = (nowPos + 55L).let { p ->
                    if (dur > 1000L) p.coerceAtMost(dur - 300L) else p
                }
                if (kotlin.math.abs(standbyPlayer.currentPosition - alignedTarget) > 140L) {
                    standbyPlayer.seekTo(currentIdx, alignedTarget)
                    var seekWait = 0L
                    while (isActive && seekWait < 1200L && standbyPlayer.playbackState != Player.STATE_READY) {
                        if (activePlayer.currentMediaItem?.mediaId?.toLongOrNull() != targetSongId) {
                            clearStandby()
                            finish(SessionResult.RESULT_ERROR_UNKNOWN)
                            return@launch
                        }
                        delay(20L)
                        seekWait += 20L
                    }
                }

                if (activePlayer.currentMediaItem?.mediaId?.toLongOrNull() != targetSongId ||
                    standbyPlayer.playbackState != Player.STATE_READY
                ) {
                    clearStandby()
                    finish(SessionResult.RESULT_ERROR_UNKNOWN)
                    return@launch
                }

                val outgoing = activePlayer
                val incoming = standbyPlayer
                val wasPlaying = outgoing.playWhenReady

                if (wasPlaying) {
                    incoming.volume = 0f
                    incoming.playWhenReady = true
                    incoming.play()
                    // 45ms ultra-fast click-free gain handoff (inaudible transition, zero progress jump)
                    val steps = 3
                    for (s in 1..steps) {
                        val t = s.toFloat() / steps.toFloat()
                        outgoing.volume = cos(t * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
                        incoming.volume = sin(t * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
                        delay(15L)
                    }
                }

                completeRoleSwap(
                    oldActive = outgoing,
                    newActive = incoming,
                    preservePlayWhenReady = wasPlaying
                )
                finish(SessionResult.RESULT_SUCCESS)
            } catch (_: Throwable) {
                clearStandby()
                finish(SessionResult.RESULT_ERROR_UNKNOWN)
            }
        }
    }

    override fun onDestroy() {
        unregisterCallStateMonitor()
        autoMixMonitorJob?.cancel()
        qualityUpgradeSwapJob?.cancel()
        crossfadeJob?.cancel()
        eqAttachJob?.cancel()
        autoMixStateHolder.reset()
        equalizerManager.release()
        mediaSession?.release()
        mediaSession = null
        runCatching { activePlayer.release() }
        runCatching { standbyPlayer.release() }
        runCatching { streamDiskCache?.release() }
        streamDiskCache = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun isCallActiveOrRinging(): Boolean {
        val mode = runCatching { audioManager?.mode }.getOrNull() ?: return false
        return mode == AudioManager.MODE_RINGTONE ||
            mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION
    }

    private fun pauseAllForInterruption() {
        if (isCrossfading) {
            abortCrossfade(restoreVolume = true)
        }
        runCatching {
            if (activePlayer.playWhenReady || activePlayer.isPlaying) {
                activePlayer.pause()
            }
        }
        runCatching {
            if (standbyPlayer.playWhenReady || standbyPlayer.isPlaying) {
                standbyPlayer.pause()
            }
        }
    }

    private fun registerCallStateMonitor() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            val am = audioManager ?: return
            val listener = AudioManager.OnModeChangedListener { mode ->
                if (mode == AudioManager.MODE_RINGTONE ||
                    mode == AudioManager.MODE_IN_CALL ||
                    mode == AudioManager.MODE_IN_COMMUNICATION
                ) {
                    pauseAllForInterruption()
                }
            }
            runCatching {
                am.addOnModeChangedListener(mainExecutor, listener)
                audioModeChangedListener = listener
            }
        }
    }

    private fun unregisterCallStateMonitor() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            val listener = audioModeChangedListener as? AudioManager.OnModeChangedListener ?: return
            runCatching { audioManager?.removeOnModeChangedListener(listener) }
            audioModeChangedListener = null
        }
    }

    private inner class NivakSessionCallback : MediaSession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(SessionCommand(COMMAND_SEAMLESS_QUALITY_UPGRADE, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == COMMAND_SEAMLESS_QUALITY_UPGRADE) {
                val targetSongId = args.getLong(EXTRA_UPGRADED_MEDIA_ID, 0L)
                val uri = args.getString(EXTRA_UPGRADED_URI).orEmpty()
                if (targetSongId != 0L && uri.isNotBlank()) {
                    val extras = Bundle().apply {
                        putLong("song_id", targetSongId)
                        putString("codec", args.getString(EXTRA_UPGRADED_CODEC).orEmpty())
                        putInt("bitrate_kbps", args.getInt(EXTRA_UPGRADED_BITRATE, 0))
                        putInt("sample_rate_hz", args.getInt(EXTRA_UPGRADED_SAMPLE_RATE, 0))
                        putInt("bit_depth", args.getInt(EXTRA_UPGRADED_BIT_DEPTH, 0))
                    }
                    val metadata = MediaMetadata.Builder()
                        .setTitle(args.getString(EXTRA_UPGRADED_TITLE).orEmpty())
                        .setArtist(args.getString(EXTRA_UPGRADED_ARTIST).orEmpty())
                        .setAlbumTitle(args.getString(EXTRA_UPGRADED_ALBUM).orEmpty())
                        .setArtworkUri(args.getString(EXTRA_UPGRADED_ARTWORK)?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
                        .setExtras(extras)
                        .build()
                    val builder = MediaItem.Builder()
                        .setMediaId(targetSongId.toString())
                        .setUri(Uri.parse(uri))
                        .setMediaMetadata(metadata)
                    val declaredTransport = com.nivak.player.data.addons.StreamTransportRegistry.transportFor(uri)
                    val pathLower = uri.substringBefore('?').lowercase()
                    when {
                        declaredTransport == "dash" || pathLower.endsWith(".mpd") || pathLower.contains("/dash/") ->
                            builder.setMimeType(androidx.media3.common.MimeTypes.APPLICATION_MPD)
                        declaredTransport == "hls" || pathLower.endsWith(".m3u8") || pathLower.contains("/hls/") ->
                            builder.setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8)
                    }
                    val future = SettableFuture.create<SessionResult>()
                    performSeamlessQualityUpgrade(targetSongId, builder.build(), future)
                    return future
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_BAD_VALUE))
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }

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
        const val COMMAND_SEAMLESS_QUALITY_UPGRADE = "nivak.command.SEAMLESS_QUALITY_UPGRADE"
        const val EXTRA_UPGRADED_MEDIA_ID = "target_song_id"
        const val EXTRA_UPGRADED_URI = "upgraded_uri"
        const val EXTRA_UPGRADED_TITLE = "upgraded_title"
        const val EXTRA_UPGRADED_ARTIST = "upgraded_artist"
        const val EXTRA_UPGRADED_ALBUM = "upgraded_album"
        const val EXTRA_UPGRADED_ARTWORK = "upgraded_artwork"
        const val EXTRA_UPGRADED_CODEC = "upgraded_codec"
        const val EXTRA_UPGRADED_BITRATE = "upgraded_bitrate"
        const val EXTRA_UPGRADED_SAMPLE_RATE = "upgraded_sample_rate"
        const val EXTRA_UPGRADED_BIT_DEPTH = "upgraded_bit_depth"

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

            val builder = MediaItem.Builder()
                .setMediaId(id.toString())
                .setUri(Uri.parse(contentUri))
                .setMediaMetadata(metadata)

            // Route HLS/DASH Hi-Res addon streams explicitly even on extensionless URLs
            val declaredTransport = com.nivak.player.data.addons.StreamTransportRegistry.transportFor(contentUri)
            val pathLower = contentUri.substringBefore('?').lowercase()
            when {
                declaredTransport == "dash" || pathLower.endsWith(".mpd") || pathLower.contains("/dash/") ->
                    builder.setMimeType(androidx.media3.common.MimeTypes.APPLICATION_MPD)
                declaredTransport == "hls" || pathLower.endsWith(".m3u8") || pathLower.contains("/hls/") ->
                    builder.setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8)
            }

            return builder.build()
        }
    }
}
