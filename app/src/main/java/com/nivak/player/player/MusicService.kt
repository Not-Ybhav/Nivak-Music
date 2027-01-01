package com.nivak.player.player

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.Util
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
import androidx.media3.exoplayer.FormatHolder
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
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
import com.nivak.player.domain.model.CrossmixTempoMatch
import com.nivak.player.domain.model.OutputPrecisionMode
import com.nivak.player.domain.model.RepeatModeState
import com.nivak.player.domain.model.Song
import com.nivak.player.domain.model.TransitionMode
import com.nivak.player.player.audio.NivakCrossmixAudioProcessor
import com.nivak.player.player.audio.NivakLoudnessAudioProcessor
import com.nivak.player.player.audio.NivakSpatialAudioProcessor
import com.nivak.player.player.audio.lab.AudioFxService
import com.nivak.player.player.audio.lab.AudioLabStore
import com.nivak.player.player.audio.lab.CustomEqualizerAudioProcessor
import com.nivak.player.player.audio.lab.EightDAudioProcessor
import com.nivak.player.player.audio.lab.EqualizerService
import com.nivak.player.player.audio.lab.LoudnessAudioProcessor
import com.nivak.player.player.audio.lab.ReverbAudioProcessor
import com.nivak.player.player.audio.lab.SpatialAudioProcessor
import com.nivak.player.player.audio.lab.StageAudioProcessor
import com.nivak.player.player.audio.pass.AudioDecoderPolicy
import com.nivak.player.player.audio.pass.AudioPassController
import com.nivak.player.player.audio.pass.PassRouterSink
import com.nivak.player.player.audio.pass.PassSink
import com.nivak.player.player.audio.pass.PrecisionSink
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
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
    @Inject lateinit var ytMusicClient: com.nivak.player.data.ytmusic.YtMusicClient
    @Inject lateinit var widgetUpdater: com.nivak.player.widget.NivakWidgetUpdater
    @Inject lateinit var audioLabStore: AudioLabStore
    @Inject lateinit var equalizerService: EqualizerService
    @Inject lateinit var audioFxService: AudioFxService
    @Inject lateinit var audioPassController: AudioPassController

    private val playerPipelineSnapshots = java.util.IdentityHashMap<ExoPlayer, AudioPipelineTelemetry>()
    private val playerSpatialProcessors = java.util.IdentityHashMap<ExoPlayer, NivakSpatialAudioProcessor>()
    private val playerLoudnessProcessors = java.util.IdentityHashMap<ExoPlayer, NivakLoudnessAudioProcessor>()
    private val playerCrossmixProcessors = java.util.IdentityHashMap<ExoPlayer, NivakCrossmixAudioProcessor>()
    private val playerCustomEqProcessors = java.util.IdentityHashMap<ExoPlayer, CustomEqualizerAudioProcessor>()

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaSession: MediaSession? = null

    private lateinit var audioAttributes: AudioAttributes
    private lateinit var activePlayer: ExoPlayer
    private lateinit var standbyPlayer: ExoPlayer

    private var currentSettings: AppSettings = AppSettings()
    private var autoMixMonitorJob: Job? = null
    private var crossfadeJob: Job? = null
    private var smartBufferJob: Job? = null
    private var audioManager: AudioManager? = null
    private var audioModeChangedListener: Any? = null
    private var audioDeviceCallback: AudioDeviceCallback? = null
    private val connectedBluetoothSinks = HashSet<Int>()
    @Volatile private var isPhoneSpeakerRoute: Boolean = true
    @Volatile private var hasUsbDacConnected: Boolean = false
    @Volatile private var manuallyPaused: Boolean = false
    private var configuredFloatOutput: Boolean = false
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
    private var serviceAudioFocusRequest: AudioFocusRequest? = null
    private var hasServiceAudioFocus = false
    private var resumeOnAudioFocusGain = false
    private var pausedForExternalAudio = false
    private var pausedForExternalAudioAtMs = 0L
    private var externalAudioResumeJob: kotlinx.coroutines.Job? = null
    private var audioPlaybackCallback: AudioManager.AudioPlaybackCallback? = null
    private var noisyReceiverRegistered = false
    @Volatile private var focusDuckMultiplier: Float = 1f

    private val audioBecomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                manuallyPaused = true
                resumeOnAudioFocusGain = false
                pauseActiveAndStandbyForFocus()
            }
        }
    }

    private val serviceAudioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                hasServiceAudioFocus = true
                focusDuckMultiplier = 1f
                if (!isCrossfading && ::activePlayer.isInitialized) {
                    runCatching { activePlayer.volume = 1f }
                }
                if ((resumeOnAudioFocusGain || pausedForExternalAudio) &&
                    !manuallyPaused &&
                    !isCallActiveOrRinging() &&
                    ::activePlayer.isInitialized
                ) {
                    resumeOnAudioFocusGain = false
                    pausedForExternalAudio = false
                    externalAudioResumeJob?.cancel()
                    activePlayer.playWhenReady = true
                    activePlayer.play()
                }
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                hasServiceAudioFocus = false
                val callActive = isCallActiveOrRinging()
                if (currentSettings.persistentPlayback && !callActive) {
                    return@OnAudioFocusChangeListener
                }
                if (!currentSettings.allowPlaybackDuringCall) {
                    val wasPlaying = !manuallyPaused && ::activePlayer.isInitialized &&
                        (activePlayer.playWhenReady || activePlayer.isPlaying || isCrossfading)
                    resumeOnAudioFocusGain = wasPlaying && !callActive && !currentSettings.persistentPlayback
                    pausedForExternalAudio = wasPlaying && !callActive && !currentSettings.persistentPlayback
                    pausedForExternalAudioAtMs = System.currentTimeMillis()
                    pauseActiveAndStandbyForFocus()
                } else {
                    resumeOnAudioFocusGain = false
                    pausedForExternalAudio = false
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                hasServiceAudioFocus = false
                val callActive = isCallActiveOrRinging()
                if (currentSettings.persistentPlayback && !callActive) {
                    return@OnAudioFocusChangeListener
                }
                if (!currentSettings.allowPlaybackDuringCall) {
                    val wasPlaying = !manuallyPaused && ::activePlayer.isInitialized &&
                        (activePlayer.playWhenReady || activePlayer.isPlaying || isCrossfading)
                    resumeOnAudioFocusGain = wasPlaying
                    pausedForExternalAudio = wasPlaying && !callActive
                    pausedForExternalAudioAtMs = System.currentTimeMillis()
                    pauseActiveAndStandbyForFocus()
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (currentSettings.persistentPlayback && !isCallActiveOrRinging()) {
                    return@OnAudioFocusChangeListener
                }
                focusDuckMultiplier = 0.25f
                if (!isCrossfading && ::activePlayer.isInitialized) {
                    runCatching { activePlayer.volume = 0.25f }
                }
            }
        }
    }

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
            if (playWhenReady) {
                pausedForExternalAudio = false
                externalAudioResumeJob?.cancel()
                val focusOk = ensureServiceAudioFocus()
                if (!focusOk && !currentSettings.allowPlaybackDuringCall && !currentSettings.persistentPlayback) {
                    pauseActiveAndStandbyForFocus()
                    return
                }
            }
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM && isCrossfading) {
                // Outgoing player hit pauseAtEndOfMediaItems sentinel — NEVER abort! Finish into incoming track.
                pausedAtEndDuringCrossfade = true
                return
            }
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
                resumeOnAudioFocusGain = false
                pausedForExternalAudio = false
                externalAudioResumeJob?.cancel()
                if (isCrossfading) {
                    abortCrossfade(restoreVolume = true)
                }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying && isCrossfading) {
                if (pausedAtEndDuringCrossfade || isOutgoingNearEnd()) {
                    pausedAtEndDuringCrossfade = true
                    val outgoing = activePlayer
                    val incoming = activeCrossfadeIncoming
                    if (incoming != null) {
                        val oldJob = crossfadeJob
                        crossfadeJob = null
                        completeRoleSwap(oldActive = outgoing, newActive = incoming)
                        oldJob?.cancel()
                    }
                    return
                }
                if (!activePlayer.playWhenReady) {
                    // Only abort when playWhenReady actually went false (genuine user pause / focus loss)
                    abortCrossfade(restoreVolume = true)
                }
            }
        }

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            val id = activePlayer.currentMediaItem?.mediaId ?: "none"
            val uri = activePlayer.currentMediaItem?.localConfiguration?.uri?.toString() ?: "none"
            com.nivak.player.util.AppLogger.error(
                tag = "MusicService",
                message = "activePlayer error id=$id code=${error.errorCodeName} crossfading=$isCrossfading upgrading=$isUpgradingStreamSwap uri=$uri",
                throwable = error.cause ?: error
            )
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) {
                ensureTelemetryPopulated(activePlayer)
            }
            if (playbackState == Player.STATE_ENDED && isCrossfading) {
                val outgoing = activePlayer
                val incoming = activeCrossfadeIncoming
                if (incoming != null) {
                    val oldJob = crossfadeJob
                    crossfadeJob = null
                    completeRoleSwap(oldActive = outgoing, newActive = incoming)
                    oldJob?.cancel()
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
                if (isCrossfading) {
                    val expectedId = activeCrossfadeIncoming?.currentMediaItem?.mediaId
                    val stillPresent = expectedId != null && (0 until activePlayer.mediaItemCount).any {
                        activePlayer.getMediaItemAt(it).mediaId == expectedId
                    }
                    if (!stillPresent) abortCrossfade(restoreVolume = true)
                } else if (!isUpgradingStreamSwap) {
                    val prepId = standbyPreparedMediaId
                    val stillPresent = prepId != null && (0 until activePlayer.mediaItemCount).any {
                        activePlayer.getMediaItemAt(it).mediaId == prepId
                    }
                    if (!stillPresent) clearStandby()
                }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (!isCrossfading && !isUpgradingStreamSwap) {
                clearStandby()
            }
            playerLoudnessProcessors[activePlayer]?.resetForNewTrack(mediaItem?.mediaId)
            smartBufferJob?.cancel()
            if (mediaItem == null) {
                playerPipelineSnapshots[activePlayer] = AudioPipelineTelemetry(audioSessionId = activePlayer.audioSessionId.coerceAtLeast(0))
                audioPipelineStateHolder.resetTrackTelemetry(keepSessionId = true)
            } else {
                ensureTelemetryPopulated(activePlayer)
                maybeSmartBufferCurrentTrack(mediaItem)
            }
        }
    }

    private val standbyListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            isStandbyReady = playbackState == Player.STATE_READY
        }

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            isStandbyReady = false
            val id = standbyPlayer.currentMediaItem?.mediaId ?: "none"
            com.nivak.player.util.AppLogger.error(
                tag = "AutoMix",
                message = "standbyPlayer error id=$id code=${error.errorCodeName}",
                throwable = error.cause ?: error
            )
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
        audioPassController.start()
        registerBecomingNoisyReceiver()
        registerScreenStateReceiver()
        registerCallStateMonitor()
        registerExternalAudioMonitor()
        refreshAudioRouteFlagsOnly()

        val initialSettings = runCatching { kotlinx.coroutines.runBlocking { settingsDataStore.settings.first() } }.getOrDefault(AppSettings())
        currentSettings = initialSettings
        com.nivak.player.ui.lockscreen.LockScreenController.lastKnownSettings = initialSettings
        configuredFloatOutput = shouldEnableFloatForSettings(initialSettings)
        audioPipelineStateHolder.updateFloatOutputConfigured(configuredFloatOutput)

        // Service owns a single AudioFocusRequest across both ExoPlayers so AutoMix/upgrade swaps never drop focus
        activePlayer = buildExoPlayer(handleAudioFocus = false, enableFloat = configuredFloatOutput)
        standbyPlayer = buildExoPlayer(handleAudioFocus = false, enableFloat = configuredFloatOutput)

        activePlayer.addListener(activeListener)
        standbyPlayer.addListener(standbyListener)
        attachPipelineAnalytics(activePlayer)
        attachPipelineAnalytics(standbyPlayer)

        applyAudioSettingsToPlayers(initialSettings)
        registerAudioDeviceMonitor()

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
                com.nivak.player.ui.lockscreen.LockScreenController.lastKnownSettings = settings
                val shouldPauseAtEnd = !settings.gaplessPlayback && effectiveFadeSeconds(settings) == 0
                activePlayer.pauseAtEndOfMediaItems = shouldPauseAtEnd
                standbyPlayer.pauseAtEndOfMediaItems = shouldPauseAtEnd
                applyAudioSettingsToPlayers(settings)
                val wantFloat = shouldEnableFloatForSettings(settings)
                if (wantFloat != configuredFloatOutput) {
                    rebuildPlayersForOutputConfig(wantFloat, settings)
                }
                if (activePlayer.audioSessionId > 0) {
                    attachEq(activePlayer.audioSessionId)
                }
                if (effectiveFadeSeconds(settings) <= 0 && isCrossfading) {
                    abortCrossfade(restoreVolume = true)
                }
            }
        }

        serviceScope.launch {
            combine(audioLabStore.state, audioLabStore.bypassed) { _, _ -> Unit }.collect {
                val wantFloat = shouldEnableFloatForSettings(currentSettings)
                if (::activePlayer.isInitialized && ::standbyPlayer.isInitialized && wantFloat != configuredFloatOutput) {
                    rebuildPlayersForOutputConfig(wantFloat, currentSettings)
                }
                if (::activePlayer.isInitialized) {
                    applyEffectivePlaybackParameters(activePlayer)
                    if (activePlayer.audioSessionId > 0) {
                        attachEq(activePlayer.audioSessionId)
                    }
                }
            }
        }

        serviceScope.launch {
            audioPipelineStateHolder.preferredOutputDeviceId.collect { devId ->
                applyPreferredOutputDevice(devId)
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

    private fun loudnessLinearGainFor(mediaId: String?): Float? {
        if (mediaId.isNullOrBlank()) return null
        val uriStr = runCatching {
            if (activePlayer.currentMediaItem?.mediaId == mediaId) {
                activePlayer.currentMediaItem?.localConfiguration?.uri?.toString()
            } else {
                null
            }
        }.getOrNull()
        val vid = when {
            uriStr == null -> null
            uriStr.startsWith(com.nivak.player.data.sources.SourceManager.LAZY_YT_SCHEME) ->
                uriStr.substringAfterLast('/').trim().takeIf { it.length == 11 }
            uriStr.startsWith("ytmusic://") ->
                uriStr.removePrefix("ytmusic://").trim().takeIf { it.length == 11 }
            else -> null
        }
        val db = vid?.let { ytMusicClient.loudnessDbFor(it) } ?: return null
        return NivakLoudnessAudioProcessor.linearGainFromLoudnessDb(db)
    }

    private fun shouldEnableFloatForSettings(settings: AppSettings): Boolean {
        if (audioLabStore.hasActiveDspProcessing()) return false
        if (settings.audioPassEnabled && audioPassController.audioPass.engaged) return true
        if (settings.outputPrecisionMode != OutputPrecisionMode.FLOAT_32) return false
        // Allow float on external devices (USB DAC, Bluetooth, Wired) safely; phone speaker stays 16-bit safe
        if (isPhoneSpeakerRoute) return false
        return true
    }

    private fun applyAudioSettingsToPlayers(settings: AppSettings) {
        if (!::activePlayer.isInitialized || !::standbyPlayer.isInitialized) return
        listOf(activePlayer, standbyPlayer).forEach { p ->
            p.skipSilenceEnabled = settings.skipSilence
            playerSpatialProcessors[p]?.apply {
                enabled = false
                bitPerfectBypass = false
            }
            playerLoudnessProcessors[p]?.apply {
                enabled = settings.loudnessNormalization
                disableOnPhoneSpeaker = settings.loudnessDisableOnSpeaker
                isPhoneSpeakerRoute = this@MusicService.isPhoneSpeakerRoute
                bitPerfectBypass = false
            }
        }
        applyPreferredOutputDevice(audioPipelineStateHolder.preferredOutputDeviceId.value)
    }

    private fun applyPreferredOutputDevice(explicitId: Int?) {
        if (!::activePlayer.isInitialized || !::standbyPlayer.isInitialized) return
        val am = audioManager ?: return
        val outputs = runCatching { am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList() }.getOrDefault(emptyList())
        val deviceInfo = when {
            explicitId != null -> outputs.firstOrNull { it.id == explicitId }
            currentSettings.preferUsbDac -> outputs.firstOrNull {
                it.isSink && (it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET)
            }
            else -> null
        }
        runCatching { activePlayer.setPreferredAudioDevice(deviceInfo) }
        runCatching { standbyPlayer.setPreferredAudioDevice(deviceInfo) }
        applyEffectivePlaybackParameters(activePlayer)
    }

    private fun effectivePlaybackParameters(): androidx.media3.common.PlaybackParameters {
        val sp = audioLabStore.state.value.speedPitch
        if (!sp.enabled || audioLabStore.bypassed.value) {
            return androidx.media3.common.PlaybackParameters.DEFAULT
        }
        return androidx.media3.common.PlaybackParameters(
            sp.speed.coerceIn(0.50f, 1.75f),
            sp.pitchMultiplier.coerceIn(0.50f, 2.00f)
        )
    }

    private fun applyEffectivePlaybackParameters(player: ExoPlayer) {
        val target = effectivePlaybackParameters()
        runCatching {
            if (player.playbackParameters != target) {
                player.playbackParameters = target
            }
        }
    }

    private fun rebuildPlayersForOutputConfig(useFloat: Boolean, settings: AppSettings) {
        if (!::activePlayer.isInitialized || !::standbyPlayer.isInitialized) return
        if (isCrossfading) abortCrossfade(restoreVolume = true)
        clearStandby()
        configuredFloatOutput = useFloat
        audioPipelineStateHolder.updateFloatOutputConfigured(useFloat)

        val oldActive = activePlayer
        val oldStandby = standbyPlayer
        val count = oldActive.mediaItemCount
        val items = List(count) { i -> oldActive.getMediaItemAt(i) }
        val idx = oldActive.currentMediaItemIndex.coerceIn(0, (count - 1).coerceAtLeast(0))
        val posMs = oldActive.currentPosition.coerceAtLeast(0L)
        val wasPlayWhenReady = oldActive.playWhenReady
        val repeatMode = oldActive.repeatMode
        val shuffleEnabled = oldActive.shuffleModeEnabled

        oldActive.removeListener(activeListener)
        oldStandby.removeListener(standbyListener)
        playerPipelineSnapshots.remove(oldActive)
        playerPipelineSnapshots.remove(oldStandby)
        playerSpatialProcessors.remove(oldActive)
        playerSpatialProcessors.remove(oldStandby)
        playerLoudnessProcessors.remove(oldActive)
        playerLoudnessProcessors.remove(oldStandby)
        playerCrossmixProcessors.remove(oldActive)
        playerCrossmixProcessors.remove(oldStandby)
        playerCustomEqProcessors.remove(oldActive)?.let { equalizerService.removeAudioProcessor(it) }
        playerCustomEqProcessors.remove(oldStandby)?.let { equalizerService.removeAudioProcessor(it) }

        val newActive = buildExoPlayer(handleAudioFocus = false, enableFloat = useFloat)
        val newStandby = buildExoPlayer(handleAudioFocus = false, enableFloat = useFloat)
        newActive.addListener(activeListener)
        newStandby.addListener(standbyListener)
        attachPipelineAnalytics(newActive)
        attachPipelineAnalytics(newStandby)

        activePlayer = newActive
        standbyPlayer = newStandby
        applyAudioSettingsToPlayers(settings)
        newActive.repeatMode = repeatMode
        newActive.shuffleModeEnabled = shuffleEnabled
        val shouldPauseAtEnd = !settings.gaplessPlayback && !settings.autoMixEnabled && settings.crossfadeSeconds == 0
        newActive.pauseAtEndOfMediaItems = shouldPauseAtEnd
        newStandby.pauseAtEndOfMediaItems = shouldPauseAtEnd

        if (items.isNotEmpty()) {
            newActive.setMediaItems(items, idx, posMs)
            applyEffectivePlaybackParameters(newActive)
            newActive.prepare()
            newActive.playWhenReady = wasPlayWhenReady
            if (wasPlayWhenReady) newActive.play()
        }
        mediaSession?.setPlayer(newActive)
        runCatching { oldActive.release() }
        runCatching { oldStandby.release() }
    }

    private fun maybeSmartBufferCurrentTrack(mediaItem: MediaItem) {
        if (!currentSettings.smartTrackBuffering) return
        val uriStr = mediaItem.localConfiguration?.uri?.toString().orEmpty()
        if (!uriStr.startsWith("http://") && !uriStr.startsWith("https://")) return
        val pathLower = uriStr.substringBefore('?').lowercase()
        if (pathLower.endsWith(".m3u8") || pathLower.endsWith(".mpd") || pathLower.contains("/hls/") || pathLower.contains("/dash/")) {
            return
        }
        val cache = getOrCreateStreamCache() ?: return
        smartBufferJob?.cancel()
        smartBufferJob = serviceScope.launch(Dispatchers.IO) {
            runCatching {
                val httpFactory = OkHttpStreamDataSource.Factory(ytMusicClient.streamingHttpClient)
                val headers = com.nivak.player.data.addons.StreamTransportRegistry.headersFor(uriStr)
                val ds = CacheDataSource.Factory()
                    .setCache(cache)
                    .setUpstreamDataSourceFactory(httpFactory)
                    .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                    .createDataSource()
                val spec = androidx.media3.datasource.DataSpec.Builder()
                    .setUri(Uri.parse(uriStr))
                    .setHttpRequestHeaders(headers)
                    .build()
                try {
                    ds.open(spec)
                    val buf = ByteArray(64 * 1024)
                    while (isActive) {
                        val read = ds.read(buf, 0, buf.size)
                        if (read == C.RESULT_END_OF_INPUT || read < 0) break
                    }
                } finally {
                    runCatching { ds.close() }
                }
            }
        }
    }

    private fun buildExoPlayer(handleAudioFocus: Boolean, enableFloat: Boolean): ExoPlayer {
        val spatialProcessor = NivakSpatialAudioProcessor().apply {
            enabled = false
            bitPerfectBypass = false
        }
        val loudnessProcessor = NivakLoudnessAudioProcessor().apply {
            enabled = currentSettings.loudnessNormalization
            disableOnPhoneSpeaker = currentSettings.loudnessDisableOnSpeaker
            isPhoneSpeakerRoute = this@MusicService.isPhoneSpeakerRoute
            bitPerfectBypass = false
            knownGainProvider = ::loudnessLinearGainFor
        }
        val crossmixProcessor = NivakCrossmixAudioProcessor()
        val customEqProcessor = CustomEqualizerAudioProcessor().also { equalizerService.addAudioProcessor(it) }
        val stageProcessor = StageAudioProcessor(audioFxService)
        val labSpatialProcessor = SpatialAudioProcessor(audioFxService)
        val reverbProcessor = ReverbAudioProcessor(audioFxService)
        val labLoudnessProcessor = LoudnessAudioProcessor(audioFxService)
        val eightDProcessor = EightDAudioProcessor(audioFxService)
        val renderersFactory = object : DefaultRenderersFactory(this) {
            private var router: PassRouterSink? = null
            private var precision: PrecisionSink? = null

            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                val defaultAudioSink = androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloat && !equalizerService.isEnabled() && !audioLabStore.hasActiveDspProcessing())
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(
                        arrayOf(
                            customEqProcessor,
                            stageProcessor,
                            labSpatialProcessor,
                            reverbProcessor,
                            labLoudnessProcessor,
                            eightDProcessor,
                            spatialProcessor,
                            loudnessProcessor,
                            crossmixProcessor
                        )
                    )
                    .build()
                val prec = PrecisionSink(defaultAudioSink, audioPassController.outputs).also { precision = it }
                return PassRouterSink(prec, PassSink(audioPassController.audioPass), audioPassController.audioPass)
                    .also { router = it }
            }

            override fun buildAudioRenderers(
                context: Context,
                extensionRendererMode: Int,
                mediaCodecSelector: MediaCodecSelector,
                enableDecoderFallback: Boolean,
                audioSink: AudioSink,
                eventHandler: Handler,
                eventListener: AudioRendererEventListener,
                out: ArrayList<Renderer>
            ) {
                val songs = router
                val prec = precision
                val audioCodecSelector = MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
                    val decoders = mediaCodecSelector.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
                    AudioDecoderPolicy.selectDecoders(mimeType, decoders, hasFfmpegFallback = false)
                }
                val customRenderer = object : MediaCodecAudioRenderer(
                    context,
                    codecAdapterFactory,
                    audioCodecSelector,
                    enableDecoderFallback,
                    eventHandler,
                    eventListener,
                    audioSink
                ) {
                    private var codecConfiguredFloat: Boolean? = null

                    override fun onDisabled() {
                        codecConfiguredFloat = null
                        super.onDisabled()
                    }

                    override fun onInputFormatChanged(formatHolder: FormatHolder): DecoderReuseEvaluation? {
                        songs?.sourceFormat = formatHolder.format
                        prec?.sourceFormat = formatHolder.format
                        return super.onInputFormatChanged(formatHolder)
                    }

                    override fun canReuseCodec(
                        codecInfo: MediaCodecInfo,
                        oldFormat: Format,
                        newFormat: Format
                    ): DecoderReuseEvaluation {
                        songs?.sourceFormat = newFormat
                        prec?.sourceFormat = newFormat
                        val evaluation = super.canReuseCodec(codecInfo, oldFormat, newFormat)
                        val wantFloat = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                            codecInfo.codecMimeType != MimeTypes.AUDIO_RAW &&
                            newFormat.channelCount > 0 &&
                            newFormat.sampleRate > 0 &&
                            AudioDecoderPolicy.shouldRequestFloatForMediaCodec(newFormat) &&
                            audioSink.getFormatSupport(
                                Util.getPcmFormat(
                                    C.ENCODING_PCM_FLOAT,
                                    newFormat.channelCount,
                                    newFormat.sampleRate
                                )
                            ) == AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY
                        if (codecConfiguredFloat != null && codecConfiguredFloat != wantFloat) {
                            return DecoderReuseEvaluation(
                                codecInfo.name,
                                oldFormat,
                                newFormat,
                                DecoderReuseEvaluation.REUSE_RESULT_NO,
                                evaluation.discardReasons or DecoderReuseEvaluation.DISCARD_REASON_AUDIO_ENCODING_CHANGED
                            )
                        }
                        return evaluation
                    }

                    override fun getMediaFormat(
                        format: Format,
                        codecMimeType: String,
                        codecMaxInputSize: Int,
                        codecOperatingRate: Float
                    ): MediaFormat {
                        songs?.sourceFormat = format
                        prec?.sourceFormat = format
                        val mediaFormat = super.getMediaFormat(format, codecMimeType, codecMaxInputSize, codecOperatingRate)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && codecMimeType != MimeTypes.AUDIO_RAW) {
                            val superRequestedFloat = mediaFormat.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                                mediaFormat.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                            val allowFloat = superRequestedFloat &&
                                AudioDecoderPolicy.shouldRequestFloatForMediaCodec(format)
                            if (!allowFloat) {
                                mediaFormat.setInteger(
                                    MediaFormat.KEY_PCM_ENCODING,
                                    AudioFormat.ENCODING_PCM_16BIT
                                )
                            }
                            codecConfiguredFloat = allowFloat
                        } else {
                            codecConfiguredFloat = false
                        }
                        return mediaFormat
                    }
                }
                val tempOut = ArrayList<Renderer>()
                super.buildAudioRenderers(
                    context,
                    extensionRendererMode,
                    mediaCodecSelector,
                    enableDecoderFallback,
                    audioSink,
                    eventHandler,
                    eventListener,
                    tempOut
                )
                out.add(customRenderer)
                tempOut.forEach { renderer ->
                    if (renderer !is MediaCodecAudioRenderer) {
                        out.add(renderer)
                    }
                }
            }
        }
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)

        // Instant-start buffering thresholds (250ms initial playback; larger cap when Smart Track Buffering is ON)
        val smartBuf = currentSettings.smartTrackBuffering
        val loadControl = DefaultLoadControl.Builder()
            .setAllocator(DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE))
            .setBufferDurationsMs(
                if (smartBuf) 30_000 else 12_000,
                if (smartBuf) 90_000 else 45_000,
                250,
                900
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val httpFactory = OkHttpStreamDataSource.Factory(ytMusicClient.streamingHttpClient)
        val upstreamFactory: DataSource.Factory = getOrCreateStreamCache()?.let { cache ->
            CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(httpFactory)
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        } ?: httpFactory
        val defaultFactory = DefaultDataSource.Factory(this, upstreamFactory)
        val directHttpFactory = DefaultDataSource.Factory(this, httpFactory)
        val tdLibFactory = TdLibDataSource.Factory(tdLibManager)
        val routingFactory = DataSource.Factory {
            val defaultSource = defaultFactory.createDataSource()
            val directNoCacheSource = directHttpFactory.createDataSource()
            val tdLibSource = tdLibFactory.createDataSource()
            object : DataSource {
                private var active: DataSource? = null
                private var activeLazyVideoId: String? = null
                private var currentDataSpec: androidx.media3.datasource.DataSpec? = null
                private var currentStreamUrl: String? = null
                private var bytesReadFromCurrentSpec: Long = 0L
                private var retryReadCount: Int = 0
                private val failedStreamUrls = mutableSetOf<String>()

                override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) {
                    defaultSource.addTransferListener(transferListener)
                    directNoCacheSource.addTransferListener(transferListener)
                    tdLibSource.addTransferListener(transferListener)
                }

                override fun open(dataSpec: androidx.media3.datasource.DataSpec): Long {
                    bytesReadFromCurrentSpec = 0L
                    retryReadCount = 0
                    val uri = dataSpec.uri
                    val scheme = uri.scheme
                    if (scheme == "tdlib") {
                        active = tdLibSource
                        activeLazyVideoId = null
                        currentDataSpec = null
                        currentStreamUrl = null
                        return tdLibSource.open(dataSpec)
                    }
                    if (scheme == com.nivak.player.data.sources.SourceManager.LAZY_YT_SCHEME || scheme == "ytmusic") {
                        val videoId = when (scheme) {
                            "ytmusic" -> uri.host?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment.orEmpty()
                            else -> uri.lastPathSegment.orEmpty()
                        }
                        activeLazyVideoId = videoId
                        currentDataSpec = dataSpec
                        failedStreamUrls.clear()
                        return openResolvedLazy(videoId, dataSpec, attempt = 0)
                    }
                    activeLazyVideoId = null
                    currentDataSpec = null
                    currentStreamUrl = null
                    val extraHeaders = com.nivak.player.data.addons.StreamTransportRegistry.headersFor(uri.toString())
                    val effectiveSpec = if (extraHeaders.isNotEmpty() && scheme?.startsWith("http") == true) {
                        dataSpec.buildUpon()
                            .setHttpRequestHeaders(dataSpec.httpRequestHeaders + extraHeaders)
                            .build()
                    } else {
                        dataSpec
                    }
                    active = directNoCacheSource
                    return directNoCacheSource.open(effectiveSpec)
                }

                private fun extractHttpErrorCode(err: Throwable?): Int? {
                    var cur: Throwable? = err
                    var depth = 0
                    while (cur != null && depth < 6) {
                        if (cur is androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) {
                            return cur.responseCode
                        }
                        cur = cur.cause
                        depth++
                    }
                    return null
                }

                private fun isRetryableOpenFailure(err: Throwable): Boolean {
                    val code = extractHttpErrorCode(err)
                    if (code != null) {
                        return code == 403 || code == 404 || code == 410 || code == 416 || code in 500..599
                    }
                    return err is androidx.media3.datasource.HttpDataSource.HttpDataSourceException ||
                        err is java.io.EOFException ||
                        err.javaClass.name.contains("Cache", ignoreCase = true)
                }

                private fun openResolvedLazy(
                    videoId: String,
                    dataSpec: androidx.media3.datasource.DataSpec,
                    attempt: Int
                ): Long {
                    val forceRefresh = attempt > 0
                    val excludedSnapshot = failedStreamUrls.toSet()
                    val stream = kotlinx.coroutines.runBlocking {
                        sourceManager.resolveBuiltInStream(
                            trackId = videoId,
                            forceRefresh = forceRefresh,
                            excludedUrls = excludedSnapshot
                        )
                    }.getOrElse { err ->
                        com.nivak.player.util.AppLogger.error(
                            "DataSource",
                            "resolveBuiltInStream failed vid=$videoId attempt=$attempt pos=${dataSpec.position}",
                            err
                        )
                        throw java.io.IOException(err.message ?: "Failed to resolve stream for $videoId", err)
                    }
                    currentStreamUrl = stream.url
                    // Always stream YouTube directly via OkHttpStreamDataSource so SimpleCache span locks never break progress-bar seeks
                    val targetSpec = dataSpec.buildUpon()
                        .setUri(Uri.parse(stream.url))
                        .setKey("yt_${videoId}_${stream.url.hashCode()}")
                        .setHttpRequestHeaders(dataSpec.httpRequestHeaders + stream.headers)
                        .build()
                    active = directNoCacheSource
                    return try {
                        directNoCacheSource.open(targetSpec)
                    } catch (e: java.io.IOException) {
                        com.nivak.player.util.AppLogger.error(
                            "DataSource",
                            "openResolvedLazy failed vid=$videoId attempt=$attempt pos=${dataSpec.position} http=${extractHttpErrorCode(e)}",
                            e
                        )
                        if (attempt < 3 && isRetryableOpenFailure(e)) {
                            runCatching { directNoCacheSource.close() }
                            failedStreamUrls.add(stream.url)
                            sourceManager.invalidateBuiltInStream(videoId)
                            openResolvedLazy(videoId, dataSpec, attempt = attempt + 1)
                        } else {
                            throw e
                        }
                    }
                }

                override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                    val src = active ?: return C.RESULT_END_OF_INPUT
                    return try {
                        val read = src.read(buffer, offset, length)
                        if (read > 0) bytesReadFromCurrentSpec += read
                        read
                    } catch (e: java.io.IOException) {
                        val vid = activeLazyVideoId
                        val spec = currentDataSpec
                        com.nivak.player.util.AppLogger.error(
                            "DataSource",
                            "read error vid=$vid retry=$retryReadCount readSoFar=$bytesReadFromCurrentSpec http=${extractHttpErrorCode(e)}",
                            e
                        )
                        if (vid != null && spec != null && retryReadCount < 2 && isRetryableOpenFailure(e)) {
                            retryReadCount++
                            runCatching { src.close() }
                            currentStreamUrl?.let { failedStreamUrls.add(it) }
                            sourceManager.invalidateBuiltInStream(vid)
                            val resumeSpec = PlaybackErrorPolicy.advanceDataSpecForRetry(spec, bytesReadFromCurrentSpec)
                            currentDataSpec = resumeSpec
                            bytesReadFromCurrentSpec = 0L
                            openResolvedLazy(vid, resumeSpec, attempt = 1)
                            val retryRead = active?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT
                            if (retryRead > 0) bytesReadFromCurrentSpec += retryRead
                            retryRead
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

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(routingFactory))
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, handleAudioFocus)
            .setHandleAudioBecomingNoisy(handleAudioFocus)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        playerSpatialProcessors[player] = spatialProcessor
        playerLoudnessProcessors[player] = loudnessProcessor
        playerCrossmixProcessors[player] = crossmixProcessor
        playerCustomEqProcessors[player] = customEqProcessor
        return player
    }

    private fun attachEq(audioSessionId: Int, delayMs: Long = 0L) {
        if (audioSessionId <= 0) return
        eqAttachJob?.cancel()
        eqAttachJob = serviceScope.launch {
            if (delayMs > 0L) delay(delayMs)
            runCatching {
                if (equalizerService.isEnabled() || audioPassController.audioPass.engaged) {
                    equalizerManager.release()
                    return@launch
                }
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

    private fun effectiveFadeSeconds(settings: AppSettings): Int = when {
        settings.transitionMode == TransitionMode.CROSSMIX -> settings.crossmixLength.seconds
        settings.transitionMode == TransitionMode.AUTOMIX || settings.autoMixEnabled ->
            settings.autoMixStyle.defaultSeconds.coerceIn(2, 12)
        settings.crossfadeSeconds > 0 -> settings.crossfadeSeconds.coerceIn(0, 20)
        else -> 0
    }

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
                    // Mix album tracks setting: when disabled, use gapless transition between consecutive songs from same album
                    val skipAlbumMix = (currentSettings.autoMixEnabled && !currentSettings.autoMixMixAlbumTracks) ||
                        (currentSettings.transitionMode == TransitionMode.CROSSMIX && !currentSettings.crossmixAlwaysMix)
                    if (skipAlbumMix) {
                        val curAlbum = activePlayer.currentMediaItem?.mediaMetadata?.albumTitle?.toString().orEmpty().trim()
                        val nxtAlbum = nextItem.mediaMetadata.albumTitle?.toString().orEmpty().trim()
                        if (curAlbum.isNotBlank() &&
                            !curAlbum.equals("YouTube Music", ignoreCase = true) &&
                            curAlbum.equals(nxtAlbum, ignoreCase = true)
                        ) {
                            if (standbyPreparedMediaId != null) clearStandby()
                            autoMixStateHolder.updateStatusText("Gapless (Same Album)")
                            return@runCatching
                        }
                    }
                    val queueSig = computeQueueSignature(activePlayer)
                    val nextUri = nextItem.localConfiguration?.uri?.toString().orEmpty()

                    // Resolve unresolved placeholder ytmusic:// items near blend window cleanly:
                    // When Direct Stream is OFF, warm the fast YT stream immediately; otherwise try addon first.
                    if (onlineStreamPrefetcher.isUnresolvedOnlineUri(nextUri) &&
                        remainingMs <= fadeWindowMs + 22_000L
                    ) {
                        val meta = nextItem.mediaMetadata
                        val placeholderId = nextItem.mediaId.toLongOrNull() ?: 0L
                        val targetIndex = nextIndex
                        val vid = nextUri.removePrefix("ytmusic://").trim()
                        if (!currentSettings.directStreamFromAddons && vid.length == 11) {
                            serviceScope.launch(Dispatchers.IO) {
                                runCatching { sourceManager.resolveBuiltInStream(vid) }
                            }
                        } else {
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
                                    if (!isCrossfading &&
                                        targetIndex in 0 until activePlayer.mediaItemCount &&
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
                    }

                    // Pre-load & buffer upcoming track onto standbyPlayer ~25s before blend window
                    // (keeps HTTP/TCP sockets fresh & prevents stale idle timeouts during fade)
                    val standbyDead = standbyPreparedMediaId == nextItem.mediaId &&
                        (standbyPlayer.playbackState == Player.STATE_IDLE || standbyPlayer.playbackState == Player.STATE_ENDED)
                    if ((remainingMs <= fadeWindowMs + 25_000L) &&
                        (standbyDead || standbyPreparedMediaId != nextItem.mediaId || standbyQueueSignature != queueSig || standbyPreparedIndex != nextIndex)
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
            standbyPlayer.pauseAtEndOfMediaItems = false
            standbyPlayer.repeatMode = activePlayer.repeatMode
            standbyPlayer.shuffleModeEnabled = activePlayer.shuffleModeEnabled
            standbyPlayer.setMediaItems(items, nextIndex, 0L)
            standbyPlayer.prepare()
            android.util.Log.d("NivakAutoMix", "Prepared standby index=$nextIndex id=$nextMediaId")
            com.nivak.player.util.AppLogger.log("AutoMix", "Prepared standby idx=$nextIndex id=$nextMediaId")
        }.onFailure { err ->
            com.nivak.player.util.AppLogger.error("AutoMix", "prepareStandby failed idx=$nextIndex id=$nextMediaId", err)
            autoMixStateHolder.updateStatusText("Prep err: ${err.javaClass.simpleName}")
            clearStandby()
        }
    }

    private fun isOutgoingNearEnd(): Boolean {
        val dur = activePlayer.duration
        if (dur == C.TIME_UNSET || dur <= 0L) return false
        val remaining = (dur - activePlayer.currentPosition.coerceAtLeast(0L)).coerceAtLeast(0L)
        return remaining <= 4500L
    }

    private fun beginDualPlayerCrossfade(durationMs: Long, expectedIncomingId: String) {
        if (isCrossfading) return
        // Finish slightly before outgoing EOF so pauseAtEndOfMediaItems sentinel doesn't race t=1f
        val blendMs = (durationMs - 250L).coerceIn(1000L, 20_000L)
        val myGen = ++crossfadeGeneration
        isCrossfading = true
        pausedAtEndDuringCrossfade = false

        val outgoing = activePlayer
        val incoming = standbyPlayer
        val isCrossmix = currentSettings.transitionMode == TransitionMode.CROSSMIX
        val outProc = playerCrossmixProcessors[outgoing]
        val inProc = playerCrossmixProcessors[incoming]
        val outLoud = playerLoudnessProcessors[outgoing]
        val inLoud = playerLoudnessProcessors[incoming]
        outLoud?.blendTrim = 1f
        inLoud?.blendTrim = 1f
        if (isCrossmix) {
            outProc?.apply {
                role = NivakCrossmixAudioProcessor.Role.OUTGOING
                style = currentSettings.crossmixStyle
                stuntsEnabled = currentSettings.crossmixStunts
                progress = 0f
                mixActive = true
            }
            inProc?.apply {
                role = NivakCrossmixAudioProcessor.Role.INCOMING
                style = currentSettings.crossmixStyle
                stuntsEnabled = currentSettings.crossmixStunts
                progress = 0f
                mixActive = true
            }
            autoMixStateHolder.updateStatusText("Crossmix (${currentSettings.crossmixStyle.displayName})")
        } else {
            outProc?.resetTransition()
            inProc?.resetTransition()
        }
        activeCrossfadeIncoming = incoming

        crossfadeJob?.cancel()
        crossfadeJob = serviceScope.launch {
            try {
                if (incoming.currentMediaItem?.mediaId != expectedIncomingId ||
                    incoming.playbackState != Player.STATE_READY
                ) {
                    abortCrossfade(restoreVolume = true)
                    return@launch
                }
                // Prevent outgoing from auto-advancing into the incoming track during the blend!
                outgoing.pauseAtEndOfMediaItems = true
                incoming.pauseAtEndOfMediaItems = false
                incoming.volume = 0f
                incoming.playWhenReady = true
                incoming.play()
                autoMixStateHolder.updateMixing(isMixing = true, progress = 0f)

                val startMs = SystemClock.elapsedRealtime()
                while (isActive && isCrossfading && crossfadeGeneration == myGen) {
                    val elapsed = SystemClock.elapsedRealtime() - startMs
                    val t = (elapsed.toFloat() / blendMs.toFloat()).coerceIn(0f, 1f)
                    if (pausedAtEndDuringCrossfade || outgoing.playbackState == Player.STATE_ENDED) {
                        // Outgoing reached EOF — complete forward cleanly into incoming track!
                        break
                    }
                    if (!outgoing.isPlaying && !outgoing.playWhenReady) {
                        if (isOutgoingNearEnd() || t >= 0.45f) {
                            break
                        }
                        abortCrossfade(restoreVolume = true)
                        return@launch
                    }
                    if (incoming.currentMediaItem?.mediaId != expectedIncomingId) {
                        abortCrossfade(restoreVolume = true)
                        return@launch
                    }
                    // Gentle S-curve shaped equal-power crossfade + midpoint headroom trim prevents AudioFlinger clipping
                    val easedT = t * t * (3f - 2f * t)
                    val outGain = cos(easedT * (PI / 2.0)).toFloat().coerceIn(0f, 1f) * focusDuckMultiplier
                    val inGain = sin(easedT * (PI / 2.0)).toFloat().coerceIn(0f, 1f) * focusDuckMultiplier
                    val dualTrim = 1f - 0.14f * sin(easedT * PI).toFloat().coerceIn(0f, 1f)
                    outLoud?.blendTrim = dualTrim
                    inLoud?.blendTrim = dualTrim
                    outgoing.volume = outGain
                    incoming.volume = inGain
                    if (isCrossmix) {
                        outProc?.progress = t
                        inProc?.progress = t
                    }
                    autoMixStateHolder.updateMixing(isMixing = true, progress = t)
                    if (t >= 1f) break
                    delay(16L)
                }

                if (isCrossfading && crossfadeGeneration == myGen) {
                    completeRoleSwap(oldActive = outgoing, newActive = incoming)
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (err: Throwable) {
                autoMixStateHolder.updateStatusText("Mix err: ${err.javaClass.simpleName}")
                abortCrossfade(restoreVolume = true)
            }
        }
    }

    private fun completeRoleSwap(
        oldActive: ExoPlayer,
        newActive: ExoPlayer,
        preservePlayWhenReady: Boolean = true,
        isQualityUpgrade: Boolean = false
    ) {
        // Safe swap order adapted from Obsidian Music CrossfadeEngine:
        // 1. Mark non-crossfading first so re-entrant callbacks cannot double-swap.
        // 2. Sync playback mode & volume onto newActive, transfer listeners & MediaSession.
        // 3. Grant focus to newActive BEFORE releasing oldActive so Android AudioFocus cannot bounce to paused!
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
            val shouldKeepPlaying = preservePlayWhenReady && !manuallyPaused && !isCallActiveOrRinging()
            if (newActive.currentMediaItem == null || newActive.playbackState == Player.STATE_IDLE) {
                // Standby was not ready/valid — fall back cleanly by advancing oldActive instead of swapping a dead player!
                oldActive.pauseAtEndOfMediaItems = false
                oldActive.volume = focusDuckMultiplier
                val tl = oldActive.currentTimeline
                val cur = oldActive.currentMediaItemIndex
                val nextIdx = if (!tl.isEmpty && cur in 0 until tl.windowCount) {
                    tl.getNextWindowIndex(cur, oldActive.repeatMode, oldActive.shuffleModeEnabled)
                } else C.INDEX_UNSET
                if (nextIdx != C.INDEX_UNSET && nextIdx in 0 until oldActive.mediaItemCount && nextIdx != cur) {
                    oldActive.seekTo(nextIdx, 0L)
                }
                oldActive.prepare()
                if (shouldKeepPlaying) {
                    if (!currentSettings.allowPlaybackDuringCall) ensureServiceAudioFocus()
                    oldActive.playWhenReady = true
                    oldActive.play()
                }
                if (!isQualityUpgrade) autoMixStateHolder.markSwapped()
                clearStandby()
                return@runCatching
            }

            oldActive.removeListener(activeListener)
            newActive.removeListener(standbyListener)

            // 1. Configure & keep newActive actively playing BEFORE swapping MediaSession so MediaController
            //    never observes an intermediate paused or stopped state.
            newActive.repeatMode = oldActive.repeatMode
            newActive.shuffleModeEnabled = oldActive.shuffleModeEnabled
            val shouldPauseAtEnd = !currentSettings.gaplessPlayback && effectiveFadeSeconds(currentSettings) == 0
            newActive.pauseAtEndOfMediaItems = shouldPauseAtEnd
            newActive.volume = focusDuckMultiplier
            playerCrossmixProcessors[newActive]?.resetTransition()
            playerCrossmixProcessors[oldActive]?.resetTransition()
            playerLoudnessProcessors[newActive]?.blendTrim = 1f
            playerLoudnessProcessors[oldActive]?.blendTrim = 1f
            runCatching {
                oldActive.playbackParameters = androidx.media3.common.PlaybackParameters.DEFAULT
                applyEffectivePlaybackParameters(newActive)
            }
            if (newActive.playbackState == Player.STATE_ENDED) {
                newActive.seekTo(0L)
                newActive.prepare()
            }
            if (shouldKeepPlaying) {
                if (!currentSettings.allowPlaybackDuringCall) ensureServiceAudioFocus()
                newActive.playWhenReady = true
                newActive.play()
            } else {
                newActive.playWhenReady = preservePlayWhenReady
            }
            newActive.addListener(activeListener)
            oldActive.addListener(standbyListener)

            activePlayer = newActive
            standbyPlayer = oldActive
            mediaSession?.setPlayer(newActive)

            // 2. Quietly stop oldActive (service owns a single AudioFocusRequest so zero focus bounce happens!)
            oldActive.volume = 0f
            oldActive.playWhenReady = false
            oldActive.pauseAtEndOfMediaItems = false
            oldActive.stop()
            oldActive.clearMediaItems()

            if (!isQualityUpgrade) {
                autoMixStateHolder.markSwapped()
            }
            val swappedSnapshot = (playerPipelineSnapshots[newActive] ?: AudioPipelineTelemetry())
                .let { snap ->
                    val sid = newActive.audioSessionId.coerceAtLeast(0)
                    if (sid > 0 && snap.audioSessionId <= 0) snap.copy(audioSessionId = sid) else snap
                }
            playerPipelineSnapshots[newActive] = swappedSnapshot
            audioPipelineStateHolder.setSnapshot(swappedSnapshot)
            ensureTelemetryPopulated(newActive)
            android.util.Log.d("NivakAutoMix", "Swapped active player to ${newActive.currentMediaItem?.mediaId} (upgrade=$isQualityUpgrade)")
            com.nivak.player.util.AppLogger.log("AutoMix", "Swapped active player -> id=${newActive.currentMediaItem?.mediaId} idx=${newActive.currentMediaItemIndex} state=${newActive.playbackState} upgrade=$isQualityUpgrade keepPlaying=$shouldKeepPlaying")

            val newSessionId = newActive.audioSessionId
            serviceScope.launch {
                if (newSessionId > 0) {
                    attachEq(newSessionId, delayMs = 60L)
                }
                // Guard playback state cleanly after handoff so AutoMix/upgrade swaps never leave track paused
                for (checkDelay in longArrayOf(50L, 150L, 350L, 700L, 1200L)) {
                    delay(checkDelay)
                    if (shouldKeepPlaying && !manuallyPaused && !isCallActiveOrRinging() && activePlayer === newActive) {
                        newActive.volume = focusDuckMultiplier
                        if (newActive.playbackState == Player.STATE_IDLE) {
                            newActive.prepare()
                        }
                        if (!newActive.playWhenReady || (newActive.playbackState == Player.STATE_READY && !newActive.isPlaying)) {
                            newActive.playWhenReady = true
                            newActive.play()
                        }
                    }
                }
            }
        }.onFailure {
            autoMixStateHolder.reset()
            if (activePlayer !== newActive && newActive.currentMediaItem != null && newActive.playbackState != Player.STATE_IDLE) {
                runCatching {
                    newActive.volume = focusDuckMultiplier
                    if (shouldKeepPlaying()) {
                        newActive.playWhenReady = true
                        newActive.play()
                    }
                    activePlayer = newActive
                    standbyPlayer = oldActive
                    mediaSession?.setPlayer(newActive)
                    oldActive.stop()
                    oldActive.clearMediaItems()
                }.onFailure {
                    abortCrossfade(restoreVolume = true)
                }
            } else {
                runCatching { activePlayer.volume = focusDuckMultiplier }
            }
        }
    }

    private fun shouldKeepPlaying(): Boolean = !manuallyPaused && !isCallActiveOrRinging()

    private fun abortCrossfade(restoreVolume: Boolean) {
        val wasAtEnd = pausedAtEndDuringCrossfade
        crossfadeGeneration++
        crossfadeJob?.cancel()
        crossfadeJob = null
        isCrossfading = false
        pausedAtEndDuringCrossfade = false
        activeCrossfadeIncoming = null
        runCatching {
            playerCrossmixProcessors[activePlayer]?.resetTransition()
            playerCrossmixProcessors[standbyPlayer]?.resetTransition()
            playerLoudnessProcessors[activePlayer]?.blendTrim = 1f
            playerLoudnessProcessors[standbyPlayer]?.blendTrim = 1f
            runCatching { applyEffectivePlaybackParameters(activePlayer) }
            val shouldPauseAtEnd = !currentSettings.gaplessPlayback && effectiveFadeSeconds(currentSettings) == 0
            activePlayer.pauseAtEndOfMediaItems = shouldPauseAtEnd
            val dur = activePlayer.duration
            val nearOrAtEof = wasAtEnd ||
                activePlayer.playbackState == Player.STATE_ENDED ||
                (dur != C.TIME_UNSET && dur > 0L && activePlayer.currentPosition >= dur - 500L)
            if (nearOrAtEof && !manuallyPaused && !isCallActiveOrRinging()) {
                val tl = activePlayer.currentTimeline
                val cur = activePlayer.currentMediaItemIndex
                val nextIdx = if (!tl.isEmpty && cur in 0 until tl.windowCount) {
                    tl.getNextWindowIndex(cur, activePlayer.repeatMode, activePlayer.shuffleModeEnabled)
                } else C.INDEX_UNSET
                if (nextIdx != C.INDEX_UNSET && nextIdx in 0 until activePlayer.mediaItemCount && nextIdx != cur) {
                    activePlayer.seekTo(nextIdx, 0L)
                    activePlayer.prepare()
                    activePlayer.playWhenReady = true
                    activePlayer.play()
                }
            }
        }
        clearStandby()
        if (restoreVolume) {
            runCatching { activePlayer.volume = focusDuckMultiplier }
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

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val result = super.onStartCommand(intent, flags, startId)
        val action = intent?.action ?: return result
        if (action.startsWith("com.nivak.player.widget.")) {
            handleWidgetAction(intent)
        }
        return result
    }

    private fun handleWidgetAction(intent: Intent) {
        if (!::activePlayer.isInitialized) return
        val player = activePlayer
        when (intent.action) {
            ACTION_WIDGET_PLAY_PAUSE -> {
                if (player.mediaItemCount > 0) {
                    if (player.isPlaying) {
                        manuallyPaused = true
                        player.pause()
                    } else {
                        manuallyPaused = false
                        if (player.playbackState == Player.STATE_ENDED) {
                            player.seekTo(0L)
                        }
                        player.play()
                    }
                    pushWidgetPlaybackSnapshot(player)
                } else {
                    serviceScope.launch {
                        if (restoreLastQueueOnService(player)) {
                            manuallyPaused = false
                            player.play()
                            pushWidgetPlaybackSnapshot(player)
                        }
                    }
                }
            }
            ACTION_WIDGET_NEXT -> {
                if (player.mediaItemCount > 0) {
                    manuallyPaused = false
                    if (player.hasNextMediaItem()) player.seekToNextMediaItem() else player.seekTo(0, 0L)
                    player.play()
                    pushWidgetPlaybackSnapshot(player)
                }
            }
            ACTION_WIDGET_PREV -> {
                if (player.mediaItemCount > 0) {
                    manuallyPaused = false
                    if (player.currentPosition > 3_500L || !player.hasPreviousMediaItem()) {
                        player.seekTo(0L)
                    } else {
                        player.seekToPreviousMediaItem()
                    }
                    player.play()
                    pushWidgetPlaybackSnapshot(player)
                }
            }
            ACTION_WIDGET_PLAY_QUEUE_INDEX -> {
                val targetIdx = intent.getIntExtra(EXTRA_WIDGET_QUEUE_INDEX, -1)
                if (targetIdx in 0 until player.mediaItemCount) {
                    manuallyPaused = false
                    player.seekTo(targetIdx, 0L)
                    player.play()
                    pushWidgetPlaybackSnapshot(player)
                }
            }
            ACTION_WIDGET_PLAY_SONG -> {
                val mediaId = intent.getStringExtra(EXTRA_WIDGET_MEDIA_ID)?.toLongOrNull() ?: return
                serviceScope.launch {
                    val all = runCatching { musicRepository.allSongs.first() }.getOrDefault(emptyList())
                    val target = all.firstOrNull { it.id == mediaId }
                    if (target != null) {
                        manuallyPaused = false
                        val ordered = listOf(target) + all.filterNot { it.id == mediaId }
                        player.setMediaItems(ordered.map { it.toMediaItem() }, 0, 0L)
                        player.prepare()
                        player.play()
                        pushWidgetPlaybackSnapshot(player)
                    }
                }
            }
        }
    }

    private suspend fun restoreLastQueueOnService(player: ExoPlayer): Boolean {
        val persisted = runCatching { playbackStateStore.load() }.getOrNull() ?: return false
        val all = runCatching { musicRepository.allSongs.first() }.getOrDefault(emptyList())
        if (all.isEmpty()) return false
        val map = all.associateBy { it.id }
        val items = persisted.queueIds.mapNotNull { map[it] }.ifEmpty { all.take(25) }
        if (items.isEmpty()) return false
        val idx = persisted.currentIndex.coerceIn(0, items.lastIndex)
        player.setMediaItems(items.map { it.toMediaItem() }, idx, persisted.positionMs.coerceAtLeast(0L))
        player.prepare()
        return true
    }

    private fun pushWidgetPlaybackSnapshot(player: ExoPlayer) {
        serviceScope.launch {
            val all = runCatching { musicRepository.allSongs.first() }.getOrDefault(emptyList())
            val recents = runCatching { musicRepository.recentlyPlayed.first() }.getOrDefault(emptyList())
            val byId = all.associateBy { it.id }
            val queue = List(player.mediaItemCount) { idx ->
                val mi = player.getMediaItemAt(idx)
                val sid = mi.mediaId.toLongOrNull() ?: 0L
                val uriStr = mi.localConfiguration?.uri?.toString().orEmpty()
                val ex = mi.mediaMetadata.extras
                val codec = ex?.getString("codec").orEmpty()
                val bitrate = ex?.getInt("bitrate_kbps", 0) ?: 0
                val sampleRate = ex?.getInt("sample_rate_hz", 0) ?: 0
                val bitDepth = ex?.getInt("bit_depth", 0) ?: 0
                byId[sid] ?: Song(
                    id = sid,
                    title = mi.mediaMetadata.title?.toString().orEmpty(),
                    artist = mi.mediaMetadata.artist?.toString().orEmpty(),
                    album = mi.mediaMetadata.albumTitle?.toString().orEmpty(),
                    albumArtist = mi.mediaMetadata.albumArtist?.toString().orEmpty(),
                    albumId = 0L,
                    genre = mi.mediaMetadata.genre?.toString().orEmpty(),
                    year = 0,
                    trackNumber = 0,
                    durationMs = 0L,
                    contentUri = uriStr,
                    artworkUri = mi.mediaMetadata.artworkUri?.toString(),
                    filePath = uriStr,
                    folderPath = uriStr,
                    folderName = "",
                    fileSizeBytes = 0L,
                    dateAddedSec = 0L,
                    codec = codec,
                    bitrateKbps = bitrate,
                    sampleRateHz = sampleRate,
                    bitDepth = bitDepth,
                    isLossless = codec.equals("FLAC", true) || codec.equals("ALAC", true) || bitDepth >= 24
                )
            }
            val curIdx = player.currentMediaItemIndex.takeIf { it in queue.indices } ?: -1
            val current = queue.getOrNull(curIdx)
            val dur = player.duration.takeIf { it > 0L } ?: current?.durationMs ?: 0L
            widgetUpdater.scheduleUpdate(
                playbackState = com.nivak.player.domain.model.PlaybackUiState(
                    currentSong = current,
                    queue = queue,
                    currentIndex = curIdx,
                    isPlaying = player.isPlaying,
                    positionMs = player.currentPosition.coerceAtLeast(0L),
                    durationMs = dur
                ),
                allSongs = all,
                recentlyPlayed = recents,
                force = true
            )
        }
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
                val wasPlayingInitial = activePlayer.playWhenReady || activePlayer.isPlaying || !manuallyPaused

                // If active player is still resolving YT Music before emitting audio, swap directly with zero delay
                if (activePlayer.playbackState != Player.STATE_READY && liveAnchor <= 250L) {
                    activePlayer.setMediaItems(items, currentIdx, 0L)
                    activePlayer.playWhenReady = wasPlayingInitial
                    activePlayer.prepare()
                    if (wasPlayingInitial && !isCallActiveOrRinging()) {
                        activePlayer.play()
                    }
                    finish(SessionResult.RESULT_SUCCESS)
                    return@launch
                }

                isUpgradingStreamSwap = true
                clearStandby()

                // Buffer slightly ahead of live position so activePlayer catches up naturally with ZERO backward FLAC seeks
                val initialLookahead = (liveAnchor + 1100L).let { p ->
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
                standbyPlayer.pauseAtEndOfMediaItems = false
                standbyPlayer.repeatMode = activePlayer.repeatMode
                standbyPlayer.shuffleModeEnabled = activePlayer.shuffleModeEnabled
                standbyPlayer.addListener(upgradeListener)
                try {
                    standbyPlayer.setMediaItems(items, currentIdx, initialLookahead)
                    standbyPlayer.prepare()

                    // Wait for Hi-Res URL to resolve + buffer silently in background while YT Music continues playing
                    var elapsedWaitMs = 0L
                    while (isActive && elapsedWaitMs < 20_000L) {
                        if (activePlayer.currentMediaItem?.mediaId?.toLongOrNull() != targetSongId) {
                            clearStandby()
                            finish(SessionResult.RESULT_ERROR_UNKNOWN)
                            return@launch
                        }
                        if (upgradeStandbyError) {
                            com.nivak.player.util.AppLogger.error("QualityUpgrade", "Standby failed buffering Hi-Res for id=$targetSongId after ${elapsedWaitMs}ms — keeping YT stream")
                            clearStandby()
                            finish(SessionResult.RESULT_ERROR_IO)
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
                    finish(SessionResult.RESULT_ERROR_IO)
                    return@launch
                }

                // Wait smoothly until activePlayer reaches the pre-buffered offset of standbyPlayer (avoiding backward FLAC seeks),
                // or seek forward cleanly if standby buffering took longer than the initial lookahead.
                val standbyAnchorPos = standbyPlayer.currentPosition.coerceAtLeast(0L)
                var alignElapsed = 0L
                while (isActive && alignElapsed < 1400L) {
                    val curActPos = activePlayer.currentPosition.coerceAtLeast(0L)
                    if (activePlayer.currentMediaItem?.mediaId?.toLongOrNull() != targetSongId) {
                        clearStandby()
                        finish(SessionResult.RESULT_ERROR_UNKNOWN)
                        return@launch
                    }
                    if (!wasPlayingInitial || !activePlayer.isPlaying || curActPos >= standbyAnchorPos - 55L) {
                        break
                    }
                    delay(20L)
                    alignElapsed += 20L
                }

                val nowPos = activePlayer.currentPosition.coerceAtLeast(0L)
                val driftMs = standbyPlayer.currentPosition - nowPos
                if (kotlin.math.abs(driftMs) > 220L) {
                    val alignedTarget = (nowPos + 65L).let { p ->
                        if (dur > 1000L) p.coerceAtMost(dur - 300L) else p
                    }
                    standbyPlayer.seekTo(currentIdx, alignedTarget)
                    var seekWait = 0L
                    while (isActive && seekWait < 3500L && standbyPlayer.playbackState != Player.STATE_READY) {
                        if (activePlayer.currentMediaItem?.mediaId?.toLongOrNull() != targetSongId) {
                            clearStandby()
                            finish(SessionResult.RESULT_ERROR_UNKNOWN)
                            return@launch
                        }
                        delay(20L)
                        seekWait += 20L
                    }
                }

                val verifiedIncomingPos = standbyPlayer.currentPosition.coerceAtLeast(0L)
                val verifiedAnchorPos = activePlayer.currentPosition.coerceAtLeast(0L)
                if (verifiedAnchorPos > 2000L && kotlin.math.abs(verifiedIncomingPos - verifiedAnchorPos) > 2500L) {
                    com.nivak.player.util.AppLogger.log(
                        "QualityUpgrade",
                        "Aborting Hi-Res swap id=$targetSongId — seek landed at ${verifiedIncomingPos}ms instead of ${verifiedAnchorPos}ms (prevents 0:00 reset)",
                        "WARN"
                    )
                    clearStandby()
                    finish(SessionResult.RESULT_ERROR_IO)
                    return@launch
                }
                com.nivak.player.util.AppLogger.log(
                    "QualityUpgrade",
                    "Aligned Hi-Res swap id=$targetSongId activePos=${verifiedAnchorPos}ms incomingPos=${verifiedIncomingPos}ms"
                )

                if (activePlayer.currentMediaItem?.mediaId?.toLongOrNull() != targetSongId ||
                    standbyPlayer.playbackState != Player.STATE_READY
                ) {
                    clearStandby()
                    finish(SessionResult.RESULT_ERROR_UNKNOWN)
                    return@launch
                }

                val outgoing = activePlayer
                val incoming = standbyPlayer
                val wasPlaying = wasPlayingInitial || outgoing.playWhenReady || outgoing.isPlaying || !manuallyPaused

                if (wasPlaying && !isCallActiveOrRinging()) {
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
                    preservePlayWhenReady = wasPlaying,
                    isQualityUpgrade = true
                )
                finish(SessionResult.RESULT_SUCCESS)
            } catch (ce: kotlinx.coroutines.CancellationException) {
                clearStandby()
                finish(SessionResult.RESULT_ERROR_UNKNOWN)
                throw ce
            } catch (_: Throwable) {
                clearStandby()
                finish(SessionResult.RESULT_ERROR_UNKNOWN)
            }
        }
    }

    override fun onDestroy() {
        unregisterBecomingNoisyReceiver()
        unregisterScreenStateReceiver()
        unregisterExternalAudioMonitor()
        abandonServiceAudioFocus()
        unregisterCallStateMonitor()
        unregisterAudioDeviceMonitor()
        autoMixMonitorJob?.cancel()
        smartBufferJob?.cancel()
        qualityUpgradeSwapJob?.cancel()
        crossfadeJob?.cancel()
        eqAttachJob?.cancel()
        autoMixStateHolder.reset()
        equalizerManager.release()
        audioPassController.release()
        playerCustomEqProcessors.values.forEach { equalizerService.removeAudioProcessor(it) }
        playerCustomEqProcessors.clear()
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
        if (currentSettings.allowPlaybackDuringCall) return false
        val mode = runCatching { audioManager?.mode }.getOrNull() ?: return false
        return mode == AudioManager.MODE_RINGTONE ||
            mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION
    }

    private fun pauseAllForInterruption() {
        if (currentSettings.allowPlaybackDuringCall) return
        pauseActiveAndStandbyForFocus()
    }

    private fun pauseActiveAndStandbyForFocus() {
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

    private fun ensureServiceAudioFocus(): Boolean {
        if (hasServiceAudioFocus) return true
        val am = audioManager ?: return true
        val sysAttr = android.media.AudioAttributes.Builder()
            .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val req = serviceAudioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(sysAttr)
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener(serviceAudioFocusListener)
            .build()
            .also { serviceAudioFocusRequest = it }
        val res = runCatching { am.requestAudioFocus(req) }.getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
        hasServiceAudioFocus = (res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
        // Treat AUDIOFOCUS_REQUEST_DELAYED as allowed until AudioManager explicitly fires AUDIOFOCUS_LOSS
        return res != AudioManager.AUDIOFOCUS_REQUEST_FAILED
    }

    private fun abandonServiceAudioFocus() {
        hasServiceAudioFocus = false
        val am = audioManager ?: return
        val req = serviceAudioFocusRequest ?: return
        runCatching { am.abandonAudioFocusRequest(req) }
    }

    private fun registerBecomingNoisyReceiver() {
        if (noisyReceiverRegistered) return
        runCatching {
            val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(audioBecomingNoisyReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                registerReceiver(audioBecomingNoisyReceiver, filter)
            }
            noisyReceiverRegistered = true
        }
    }

    private fun unregisterBecomingNoisyReceiver() {
        if (!noisyReceiverRegistered) return
        runCatching { unregisterReceiver(audioBecomingNoisyReceiver) }
        noisyReceiverRegistered = false
    }

    private var screenReceiverRegistered = false
    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val active = if (::activePlayer.isInitialized) {
                activePlayer.mediaItemCount > 0 && (activePlayer.playWhenReady || currentSettings.lockScreenWhenPaused)
            } else false
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF ->
                    com.nivak.player.ui.lockscreen.LockScreenController.onScreenOff(
                        context = context,
                        enabled = currentSettings.lockScreenPlayer,
                        playing = active
                    )
                Intent.ACTION_SCREEN_ON ->
                    com.nivak.player.ui.lockscreen.LockScreenController.onScreenOn(
                        context = context,
                        enabled = currentSettings.lockScreenPlayer,
                        playing = active
                    )
                Intent.ACTION_USER_PRESENT ->
                    com.nivak.player.ui.lockscreen.LockScreenController.onUserPresent()
            }
        }
    }

    private fun registerScreenStateReceiver() {
        if (screenReceiverRegistered) return
        runCatching {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(screenStateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                registerReceiver(screenStateReceiver, filter)
            }
            screenReceiverRegistered = true
        }
    }

    private fun unregisterScreenStateReceiver() {
        if (!screenReceiverRegistered) return
        runCatching { unregisterReceiver(screenStateReceiver) }
        screenReceiverRegistered = false
    }

    private fun registerCallStateMonitor() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            val am = audioManager ?: return
            val listener = AudioManager.OnModeChangedListener { mode ->
                if (!currentSettings.allowPlaybackDuringCall && (
                        mode == AudioManager.MODE_RINGTONE ||
                            mode == AudioManager.MODE_IN_CALL ||
                            mode == AudioManager.MODE_IN_COMMUNICATION
                        )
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

    private fun isBluetoothSinkDevice(info: AudioDeviceInfo): Boolean {
        if (!info.isSink) return false
        return info.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            info.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
            info.type == AudioDeviceInfo.TYPE_BLE_SPEAKER ||
            info.type == AudioDeviceInfo.TYPE_HEARING_AID
    }

    private fun refreshAudioRouteFlagsOnly() {
        val am = audioManager ?: return
        val devices = runCatching { am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList() }.getOrDefault(emptyList())
        val usb = devices.firstOrNull {
            it.isSink && (it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET)
        }
        val bt = devices.firstOrNull { isBluetoothSinkDevice(it) }
        val wired = devices.firstOrNull {
            it.isSink && (it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it.type == AudioDeviceInfo.TYPE_LINE_ANALOG)
        }
        hasUsbDacConnected = usb != null
        isPhoneSpeakerRoute = (usb == null && bt == null && wired == null)
        audioLabStore.isPhoneSpeakerRoute = isPhoneSpeakerRoute
        val routeLabel = when {
            usb != null -> usb.productName?.toString()?.takeIf { it.isNotBlank() } ?: "USB DAC"
            bt != null -> bt.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Bluetooth"
            wired != null -> wired.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Wired Headphones"
            else -> "Phone speaker"
        }
        audioPipelineStateHolder.updateAudioRouteInfo(isPhoneSpeakerRoute, routeLabel)
    }

    private fun refreshConnectedAudioRoute() {
        refreshAudioRouteFlagsOnly()
        if (!::activePlayer.isInitialized || !::standbyPlayer.isInitialized) return
        applyAudioSettingsToPlayers(currentSettings)
        val wantFloat = shouldEnableFloatForSettings(currentSettings)
        if (wantFloat != configuredFloatOutput) {
            serviceScope.launch {
                rebuildPlayersForOutputConfig(wantFloat, currentSettings)
            }
        }
    }

    private fun registerAudioDeviceMonitor() {
        val am = audioManager ?: return
        runCatching {
            am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).forEach {
                if (isBluetoothSinkDevice(it)) connectedBluetoothSinks.add(it.id)
            }
        }
        refreshConnectedAudioRoute()
        val cb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<AudioDeviceInfo>) {
                val freshBt = addedDevices.filter { isBluetoothSinkDevice(it) && connectedBluetoothSinks.add(it.id) }
                refreshConnectedAudioRoute()
                if (freshBt.isNotEmpty() && currentSettings.autoPlayOnBluetoothConnection && !manuallyPaused) {
                    val p = mediaSession?.player
                    if (p != null && p.currentMediaItem != null && !p.isPlaying && p.playbackState != Player.STATE_ENDED) {
                        p.play()
                    }
                }
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<AudioDeviceInfo>) {
                removedDevices.forEach { connectedBluetoothSinks.remove(it.id) }
                refreshConnectedAudioRoute()
            }
        }
        am.registerAudioDeviceCallback(cb, null)
        audioDeviceCallback = cb
    }

    private fun unregisterAudioDeviceMonitor() {
        val cb = audioDeviceCallback ?: return
        runCatching { audioManager?.unregisterAudioDeviceCallback(cb) }
        audioDeviceCallback = null
    }

    private fun unregisterCallStateMonitor() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            val listener = audioModeChangedListener as? AudioManager.OnModeChangedListener ?: return
            runCatching { audioManager?.removeOnModeChangedListener(listener) }
            audioModeChangedListener = null
        }
    }

    private fun countActiveExternalMediaConfigs(configs: List<android.media.AudioPlaybackConfiguration>): Int {
        val mediaConfigs = configs.count { cfg ->
            val u = cfg.audioAttributes.usage
            u == android.media.AudioAttributes.USAGE_MEDIA || u == android.media.AudioAttributes.USAGE_GAME
        }
        val ourPlaying = if (::activePlayer.isInitialized && (activePlayer.isPlaying || isCrossfading)) {
            if (isCrossfading) 2 else 1
        } else {
            0
        }
        return (mediaConfigs - ourPlaying).coerceAtLeast(0)
    }

    private fun registerExternalAudioMonitor() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val am = audioManager ?: return
        val cb = object : AudioManager.AudioPlaybackCallback() {
            override fun onPlaybackConfigChanged(configs: MutableList<android.media.AudioPlaybackConfiguration>) {
                val otherMediaCount = countActiveExternalMediaConfigs(configs)
                val now = System.currentTimeMillis()
                if (!currentSettings.persistentPlayback && !currentSettings.allowPlaybackDuringCall) {
                    if (otherMediaCount > 0 &&
                        !manuallyPaused &&
                        !pausedForExternalAudio &&
                        ::activePlayer.isInitialized &&
                        (activePlayer.playWhenReady || activePlayer.isPlaying || isCrossfading) &&
                        !isCallActiveOrRinging()
                    ) {
                        resumeOnAudioFocusGain = true
                        pausedForExternalAudio = true
                        pausedForExternalAudioAtMs = now
                        pauseActiveAndStandbyForFocus()
                        return
                    }
                }
                if (otherMediaCount == 0 &&
                    pausedForExternalAudio &&
                    !currentSettings.persistentPlayback &&
                    !manuallyPaused &&
                    !isCallActiveOrRinging()
                ) {
                    val sincePaused = (now - pausedForExternalAudioAtMs).coerceAtLeast(0L)
                    externalAudioResumeJob?.cancel()
                    externalAudioResumeJob = serviceScope.launch {
                        val waitMs = maxOf(550L, 950L - sincePaused)
                        kotlinx.coroutines.delay(waitMs)
                        val stillOther = runCatching {
                            countActiveExternalMediaConfigs(audioManager?.activePlaybackConfigurations.orEmpty()) > 0
                        }.getOrDefault(false)
                        if (!stillOther &&
                            pausedForExternalAudio &&
                            !currentSettings.persistentPlayback &&
                            !manuallyPaused &&
                            !isCallActiveOrRinging() &&
                            ::activePlayer.isInitialized
                        ) {
                            pausedForExternalAudio = false
                            resumeOnAudioFocusGain = false
                            ensureServiceAudioFocus()
                            activePlayer.playWhenReady = true
                            activePlayer.play()
                        }
                    }
                } else if (otherMediaCount > 0) {
                    externalAudioResumeJob?.cancel()
                }
            }
        }
        runCatching {
            am.registerAudioPlaybackCallback(cb, Handler(Looper.getMainLooper()))
            audioPlaybackCallback = cb
        }
    }

    private fun unregisterExternalAudioMonitor() {
        externalAudioResumeJob?.cancel()
        externalAudioResumeJob = null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val cb = audioPlaybackCallback ?: return
        runCatching { audioManager?.unregisterAudioPlaybackCallback(cb) }
        audioPlaybackCallback = null
    }

    private inner class NivakSessionCallback : MediaSession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(SessionCommand(COMMAND_SEAMLESS_QUALITY_UPGRADE, Bundle.EMPTY))
                .add(SessionCommand(COMMAND_SET_MANUALLY_PAUSED, Bundle.EMPTY))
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
            if (customCommand.customAction == COMMAND_SET_MANUALLY_PAUSED) {
                manuallyPaused = args.getBoolean(EXTRA_MANUALLY_PAUSED, false)
                if (manuallyPaused) {
                    resumeOnAudioFocusGain = false
                    pausedForExternalAudio = false
                    externalAudioResumeJob?.cancel()
                    abandonServiceAudioFocus()
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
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
        const val ACTION_WIDGET_PLAY_PAUSE = "com.nivak.player.widget.PLAY_PAUSE"
        const val ACTION_WIDGET_NEXT = "com.nivak.player.widget.NEXT"
        const val ACTION_WIDGET_PREV = "com.nivak.player.widget.PREV"
        const val ACTION_WIDGET_PLAY_QUEUE_INDEX = "com.nivak.player.widget.PLAY_QUEUE_INDEX"
        const val ACTION_WIDGET_PLAY_SONG = "com.nivak.player.widget.PLAY_SONG"
        const val EXTRA_WIDGET_QUEUE_INDEX = "widget_queue_index"
        const val EXTRA_WIDGET_MEDIA_ID = "widget_media_id"

        const val COMMAND_SEAMLESS_QUALITY_UPGRADE = "nivak.command.SEAMLESS_QUALITY_UPGRADE"
        const val COMMAND_SET_MANUALLY_PAUSED = "nivak.command.SET_MANUALLY_PAUSED"
        const val EXTRA_MANUALLY_PAUSED = "manually_paused"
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
