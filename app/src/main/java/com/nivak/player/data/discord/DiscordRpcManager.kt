package com.nivak.player.data.discord

import android.content.Context
import android.os.SystemClock
import com.nivak.player.data.preferences.SettingsDataStore
import com.nivak.player.domain.model.AppSettings
import com.nivak.player.domain.model.AudioPipelineTelemetry
import com.nivak.player.domain.model.Song
import com.nivak.player.player.AudioPipelineStateHolder
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates Discord Rich Presence updates from playback state, telemetry, and Settings.
 * Updates on track changes, play/pause, seeks, speed changes, and live audio quality upgrades.
 */
@Singleton
class DiscordRpcManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val credentialStore: DiscordCredentialStore,
    private val settingsDataStore: SettingsDataStore,
    private val audioPipelineStateHolder: AudioPipelineStateHolder
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val httpClient: OkHttpClient by lazy { DiscordGatewayClient.buildDefaultHttpClient() }

    private val gatewayLock = Any()
    @Volatile private var gateway: DiscordGatewayClient? = null
    @Volatile private var gatewayToken: String? = null

    @Volatile private var currentSettings = AppSettings()
    @Volatile private var currentSong: Song? = null
    @Volatile private var currentTelemetry: AudioPipelineTelemetry? = null
    @Volatile private var isPlaying = false
    @Volatile private var positionMs = 0L
    @Volatile private var positionAnchorElapsedMs = 0L
    @Volatile private var durationMs = 0L
    @Volatile private var playbackSpeed = 1.0f

    private var pushJob: Job? = null

    init {
        scope.launch {
            settingsDataStore.settings.collectLatest { st ->
                currentSettings = st
                scheduleSync(debounceMs = 120L)
            }
        }
        scope.launch {
            credentialStore.hasTokenFlow.collectLatest {
                scheduleSync(debounceMs = 60L)
            }
        }
        scope.launch {
            audioPipelineStateHolder.telemetry.collectLatest { tel ->
                currentTelemetry = tel
                if (isPlaying && currentSettings.discordRpcEnabled && currentSettings.discordShowAudioQuality) {
                    scheduleSync(debounceMs = 280L)
                }
            }
        }
    }

    fun onPlaybackUpdated(
        song: Song?,
        isPlaying: Boolean,
        positionMs: Long,
        durationMs: Long,
        playbackSpeed: Float = 1.0f
    ) {
        this.currentSong = song
        this.isPlaying = isPlaying
        this.positionMs = positionMs.coerceAtLeast(0L)
        this.positionAnchorElapsedMs = SystemClock.elapsedRealtime()
        this.durationMs = durationMs.coerceAtLeast(0L)
        this.playbackSpeed = playbackSpeed.coerceIn(0.25f, 4.0f)
        scheduleSync(debounceMs = 80L)
    }

    fun clearAndDisconnect() {
        pushJob?.cancel()
        scope.launch {
            val gw = synchronized(gatewayLock) {
                val old = gateway
                gateway = null
                gatewayToken = null
                old
            }
            if (gw != null) {
                runCatching { gw.clearActivity() }
                gw.close()
            }
        }
    }

    suspend fun verifyAndSaveToken(rawToken: String): Result<DiscordUserInfo> {
        val clean = DiscordCredentialStore.normalizeTokenInput(rawToken)
        if (!DiscordCredentialStore.isValidTokenShape(clean)) {
            return Result.failure(IllegalArgumentException("Token doesn't look like a Discord token"))
        }
        val userResult = DiscordGatewayClient.fetchUserInfo(context, httpClient, clean)
        userResult.onSuccess { info ->
            credentialStore.saveToken(clean)
            settingsDataStore.setDiscordAccountInfo(
                username = info.username,
                displayName = info.displayName,
                avatarUrl = info.avatarUrl.orEmpty()
            )
            settingsDataStore.setDiscordRpcEnabled(true)
        }
        return userResult
    }

    private fun scheduleSync(debounceMs: Long) {
        pushJob?.cancel()
        pushJob = scope.launch {
            delay(debounceMs)
            syncNow()
        }
    }

    private suspend fun syncNow() {
        val st = currentSettings
        val token = credentialStore.readToken()
        if (!st.discordRpcEnabled || token.isNullOrBlank()) {
            closeActiveGateway()
            return
        }

        val gw = getOrCreateGateway(token)
        val song = currentSong
        if (song == null || !isPlaying) {
            gw.clearActivity()
            return
        }

        val elapsedSinceAnchor = (SystemClock.elapsedRealtime() - positionAnchorElapsedMs).coerceIn(0L, 10_000L)
        val livePosMs = (positionMs + elapsedSinceAnchor).coerceAtLeast(0L)
        val totalDurMs = durationMs.takeIf { it > 0L } ?: song.durationMs.coerceAtLeast(livePosMs)

        val nowMs = System.currentTimeMillis()
        val adjPos = (livePosMs / playbackSpeed).toLong()
        val startTime = nowMs - adjPos
        val adjRem = ((totalDurMs - livePosMs).coerceAtLeast(0L) / playbackSpeed).toLong()
        val endTime = nowMs + adjRem

        val titleWithSpeed = if (playbackSpeed != 1.0f) {
            "${song.title} [${String.format(Locale.ROOT, "%.2fx", playbackSpeed)}]"
        } else {
            song.title
        }

        val liveTelemetry = audioPipelineStateHolder.telemetry.value
        val qualityLine = if (st.discordShowAudioQuality) {
            discordAudioQualityLine(song, liveTelemetry)
        } else null

        val actType = if (st.discordAdvancedMode) {
            DiscordActivityType.fromWire(st.discordActivityType).wireValue
        } else DiscordActivityType.LISTENING.wireValue

        val actName = if (st.discordAdvancedMode) {
            st.discordActivityName.trim().ifBlank { DiscordConstants.APP_NAME_FALLBACK }
        } else {
            DiscordConstants.APP_NAME_FALLBACK
        }

        val status = if (st.discordAdvancedMode) {
            DiscordOnlineStatus.fromWire(st.discordStatus).wireValue
        } else DiscordOnlineStatus.ONLINE.wireValue

        val buttons = buildList {
            if (!st.discordAdvancedMode || st.discordButton1Visible) {
                val label = DiscordConstants.formatButtonLabel(
                    template = st.discordButton1Text,
                    fallback = DiscordConstants.DEFAULT_BUTTON_1,
                    song = song
                )
                add(label to DiscordConstants.watchUrl(song))
            }
            if (!st.discordAdvancedMode || st.discordButton2Visible) {
                val label = DiscordConstants.formatButtonLabel(
                    template = st.discordButton2Text,
                    fallback = DiscordConstants.DEFAULT_BUTTON_2,
                    song = song
                )
                add(label to DiscordConstants.PROJECT_URL)
            }
        }

        val rawArtwork = song.artworkUri?.takeIf { it.startsWith("http") }

        val payload = DiscordPresencePayload(
            status = status,
            activityName = actName.take(DiscordConstants.TEXT_LIMIT),
            details = titleWithSpeed.take(DiscordConstants.TEXT_LIMIT),
            detailsUrl = DiscordConstants.watchUrl(song),
            state = song.artist.ifBlank { "Unknown Artist" }.take(DiscordConstants.TEXT_LIMIT),
            type = actType,
            statusDisplayType = if (st.discordUseDetails) 2 else 1,
            startTimeMs = startTime,
            endTimeMs = if (totalDurMs > 0L) endTime else null,
            sinceMs = nowMs,
            largeImage = rawArtwork,
            largeText = qualityLine,
            buttons = buttons,
            applicationId = DiscordConstants.APPLICATION_ID
        )
        gw.sendActivity(payload)
    }

    private fun getOrCreateGateway(token: String): DiscordGatewayClient = synchronized(gatewayLock) {
        val existing = gateway
        if (existing != null && gatewayToken == token) return existing
        existing?.close()
        DiscordGatewayClient(context, httpClient, token).also {
            gateway = it
            gatewayToken = token
        }
    }

    private fun closeActiveGateway() {
        val old = synchronized(gatewayLock) {
            val g = gateway
            gateway = null
            gatewayToken = null
            g
        }
        old?.let {
            scope.launch {
                runCatching { it.clearActivity() }
                it.close()
            }
        }
    }
}
