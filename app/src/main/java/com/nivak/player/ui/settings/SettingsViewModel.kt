package com.nivak.player.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nivak.player.BuildConfig
import com.nivak.player.data.backup.BackupAndRestoreRepository
import com.nivak.player.data.backup.BackupCategory
import com.nivak.player.data.backup.BackupInspectionResult
import com.nivak.player.data.canvas.SpotifyCanvasAuthUiState
import com.nivak.player.data.canvas.SpotifyCanvasRepository
import com.nivak.player.data.discord.DiscordCredentialStore
import com.nivak.player.data.discord.DiscordRpcManager
import com.nivak.player.data.scrobbling.LastFmClient
import com.nivak.player.data.scrobbling.LastFmCredentialStore
import com.nivak.player.data.scrobbling.ScrobbleRetryManager
import com.nivak.player.data.updates.AnnouncementsUiState
import com.nivak.player.data.updates.ReleaseAsset
import com.nivak.player.data.updates.UpdateUiState
import com.nivak.player.data.updates.UpdatesAndAnnouncementsRepository
import com.nivak.player.data.preferences.SettingsDataStore
import com.nivak.player.data.repository.LyricsRepository
import com.nivak.player.data.repository.MusicRepository
import com.nivak.player.data.streaming.TdLibAuthState
import com.nivak.player.data.streaming.TdLibAuthStep
import com.nivak.player.data.streaming.TdLibChatItem
import com.nivak.player.data.streaming.TdLibManager
import com.nivak.player.data.streaming.TelegramAudioTrack
import com.nivak.player.data.streaming.TelegramPlaylistStore
import com.nivak.player.data.streaming.TelegramResult
import com.nivak.player.data.streaming.TelegramValidation
import com.nivak.player.domain.model.AppSettings
import com.nivak.player.domain.model.AppThemeMode
import com.nivak.player.domain.model.AudioPipelineTelemetry
import com.nivak.player.domain.model.AutoMixPerformanceMode
import com.nivak.player.domain.model.AutoMixStyle
import com.nivak.player.domain.model.ColorProfile
import com.nivak.player.domain.model.CrossmixLength
import com.nivak.player.domain.model.CrossmixStyle
import com.nivak.player.domain.model.CrossmixTempoMatch
import com.nivak.player.domain.model.DownloadQualityOption
import com.nivak.player.domain.model.EqualizerInfo
import com.nivak.player.domain.model.FolderItem
import com.nivak.player.domain.model.HomeBackgroundStyle
import com.nivak.player.domain.model.LockScreenBackgroundStyle
import com.nivak.player.domain.model.LockScreenCanvasPriority
import com.nivak.player.domain.model.LockScreenCanvasStyle
import com.nivak.player.domain.model.LockScreenCardStyle
import com.nivak.player.domain.model.LockScreenClockColor
import com.nivak.player.domain.model.LockScreenClockFont
import com.nivak.player.domain.model.LyricsStyleMode
import com.nivak.player.domain.model.MusicChangeTransition
import com.nivak.player.domain.model.OutputPrecisionMode
import com.nivak.player.domain.model.PlayerThemeStyle
import com.nivak.player.domain.model.QuickPicksDisplayMode
import com.nivak.player.domain.model.ScanProgress
import com.nivak.player.domain.model.SettingsLayoutMode
import com.nivak.player.domain.model.TransitionMode
import com.nivak.player.player.AudioPipelineStateHolder
import com.nivak.player.player.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TelegramStreamUiState(
    val authState: TdLibAuthState = TdLibAuthState(),
    val isBusy: Boolean = false,
    val statusText: String = "",
    val isError: Boolean = false,
    val chats: List<TdLibChatItem> = emptyList(),
    val selectedChat: TdLibChatItem? = null,
    val tracks: List<TelegramAudioTrack> = emptyList()
)

data class BackupRestoreUiState(
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val isError: Boolean = false,
    val pendingRestoreUri: Uri? = null,
    val pendingInspection: BackupInspectionResult? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val settingsDataStore: SettingsDataStore,
    private val musicRepository: MusicRepository,
    private val lyricsRepository: LyricsRepository,
    private val playbackController: PlaybackController,
    private val tdLibManager: TdLibManager,
    private val telegramPlaylistStore: TelegramPlaylistStore,
    private val spotifyCanvasRepository: SpotifyCanvasRepository,
    private val updatesRepo: UpdatesAndAnnouncementsRepository,
    private val audioPipelineStateHolder: AudioPipelineStateHolder,
    private val discordCredentialStore: DiscordCredentialStore,
    private val discordRpcManager: DiscordRpcManager,
    private val lastFmCredentialStore: LastFmCredentialStore,
    private val lastFmClient: LastFmClient,
    private val scrobbleRetryManager: ScrobbleRetryManager,
    private val backupAndRestoreRepository: BackupAndRestoreRepository,
    private val poTokenGenerator: com.nivak.player.data.ytmusic.PoTokenGenerator,
    private val ytMusicClient: com.nivak.player.data.ytmusic.YtMusicClient
) : ViewModel() {

    private data class IntegrationTransientState(
        val discordVerifying: Boolean = false,
        val discordError: String? = null,
        val lastfmAwaitingApproval: Boolean = false,
        val lastfmAuthUrl: String? = null,
        val lastfmError: String? = null,
        val pendingCountRefresh: Int = 0
    )

    private val _integrationTransient = MutableStateFlow(IntegrationTransientState())
    private var lastfmAuthJob: Job? = null

    val integrationsUiState: StateFlow<IntegrationsUiState> = combine(
        discordCredentialStore.hasTokenFlow,
        lastFmCredentialStore.hasSessionFlow,
        lastFmCredentialStore.hasApiCredentialsFlow,
        _integrationTransient,
        playbackController.uiState
    ) { hasDiscord, hasLfmSession, hasLfmCreds, tr, pb ->
        IntegrationsUiState(
            hasDiscordToken = hasDiscord,
            discordVerifying = tr.discordVerifying,
            discordError = tr.discordError,
            lastfmHasSession = hasLfmSession,
            lastfmHasApiCreds = hasLfmCreds,
            lastfmIsBuildCreds = lastFmCredentialStore.isBuildConfigProvided(),
            lastfmAwaitingApproval = tr.lastfmAwaitingApproval,
            lastfmAuthUrl = tr.lastfmAuthUrl,
            lastfmError = tr.lastfmError,
            pendingScrobbleCount = scrobbleRetryManager.pendingCount(),
            previewSong = pb.currentSong,
            previewPositionMs = pb.positionMs,
            previewDurationMs = pb.durationMs,
            previewTelemetry = pb.audioPipeline
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        IntegrationsUiState(
            hasDiscordToken = discordCredentialStore.hasToken(),
            lastfmHasSession = lastFmCredentialStore.hasSession(),
            lastfmHasApiCreds = lastFmCredentialStore.hasApiCredentials(),
            lastfmIsBuildCreds = lastFmCredentialStore.isBuildConfigProvided()
        )
    )

    val audioPipelineTelemetry: StateFlow<AudioPipelineTelemetry> = audioPipelineStateHolder.telemetry
    val activeRouteLabel: StateFlow<String> = audioPipelineStateHolder.activeRouteLabel
    val floatOutputConfigured: StateFlow<Boolean> = audioPipelineStateHolder.floatOutputConfigured

    val updateUiState: StateFlow<UpdateUiState> = updatesRepo.updateUiState
    val announcementsUiState: StateFlow<AnnouncementsUiState> = updatesRepo.announcementsUiState

    val spotifyCanvasAuth: StateFlow<SpotifyCanvasAuthUiState> = spotifyCanvasRepository.authUiState
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SpotifyCanvasAuthUiState())

    private val _telegramUiState = MutableStateFlow(TelegramStreamUiState())
    val telegramUiState: StateFlow<TelegramStreamUiState> = _telegramUiState.asStateFlow()

    private data class LiveSliderOverrides(
        val homeBackgroundBrightness: Float? = null,
        val customBackgroundBlurLevel: Float? = null,
        val blurRadiusDp: Float? = null,
        val crossfadeSeconds: Int? = null,
        val bassBoostStrength: Int? = null,
        val virtualizerStrength: Int? = null,
        val scrobbleMinDurationSec: Int? = null,
        val scrobbleDelayPercent: Float? = null,
        val scrobbleDelaySeconds: Int? = null
    )

    private val _liveSliderOverrides = MutableStateFlow(LiveSliderOverrides())
    private val sliderPersistJobs = HashMap<String, Job>()

    private fun scheduleSliderPersist(
        key: String,
        delayMs: Long = 140L,
        clearOverride: (LiveSliderOverrides) -> LiveSliderOverrides,
        persist: suspend () -> Unit
    ) {
        sliderPersistJobs[key]?.cancel()
        sliderPersistJobs[key] = viewModelScope.launch {
            kotlinx.coroutines.delay(delayMs)
            persist()
            _liveSliderOverrides.value = clearOverride(_liveSliderOverrides.value)
        }
    }

    val settings: StateFlow<AppSettings> = combine(
        settingsDataStore.settings,
        _liveSliderOverrides
    ) { base, ov ->
        base.copy(
            homeBackgroundBrightness = ov.homeBackgroundBrightness ?: base.homeBackgroundBrightness,
            customBackgroundBlurLevel = ov.customBackgroundBlurLevel ?: base.customBackgroundBlurLevel,
            blurRadiusDp = ov.blurRadiusDp ?: base.blurRadiusDp,
            crossfadeSeconds = ov.crossfadeSeconds ?: base.crossfadeSeconds,
            bassBoostStrength = ov.bassBoostStrength ?: base.bassBoostStrength,
            virtualizerStrength = ov.virtualizerStrength ?: base.virtualizerStrength,
            scrobbleMinDurationSec = ov.scrobbleMinDurationSec ?: base.scrobbleMinDurationSec,
            scrobbleDelayPercent = ov.scrobbleDelayPercent ?: base.scrobbleDelayPercent,
            scrobbleDelaySeconds = ov.scrobbleDelaySeconds ?: base.scrobbleDelaySeconds
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    private val _discoveredFolders = MutableStateFlow<List<FolderItem>>(emptyList())

    val folders: StateFlow<List<FolderItem>> = combine(
        musicRepository.allFolders,
        _discoveredFolders
    ) { scanned, discovered ->
        val merged = LinkedHashMap<String, FolderItem>()
        scanned.forEach { merged[it.path] = it }
        discovered.forEach { merged.putIfAbsent(it.path, it) }
        merged.values.sortedByDescending { it.songCount }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun refreshDeviceAudioFolders() {
        viewModelScope.launch {
            _discoveredFolders.value = musicRepository.discoverDeviceAudioFolders()
        }
    }

    val scanProgress: StateFlow<ScanProgress> = musicRepository.scanProgress

    private val _eqInfo = MutableStateFlow(playbackController.getEqualizerInfo())
    val eqInfo: StateFlow<EqualizerInfo> = _eqInfo.asStateFlow()

    private var autoReconnectAttempted = false

    init {
        viewModelScope.launch {
            tdLibManager.authState.collect { auth ->
                _telegramUiState.value = _telegramUiState.value.copy(
                    authState = auth,
                    statusText = auth.statusText,
                    isError = auth.isError
                )
                if (auth.step == TdLibAuthStep.READY && _telegramUiState.value.chats.isEmpty()) {
                    loadTelegramChats()
                }
                if (auth.step == TdLibAuthStep.IDLE) {
                    _telegramUiState.value = _telegramUiState.value.copy(chats = emptyList(), selectedChat = null, tracks = emptyList())
                }
            }
        }
        viewModelScope.launch {
            tdLibManager.thumbnailUpdates.collect { (fileId, thumbUri) ->
                val curTracks = _telegramUiState.value.tracks
                if (curTracks.any { it.tdlibFileId == fileId && it.thumbnailUri != thumbUri }) {
                    _telegramUiState.value = _telegramUiState.value.copy(
                        tracks = curTracks.map { if (it.tdlibFileId == fileId) it.copy(thumbnailUri = thumbUri) else it }
                    )
                }
                telegramPlaylistStore.updateThumbnailForFile(fileId, thumbUri)
            }
        }
        viewModelScope.launch {
            settingsDataStore.settings.collect { st ->
                if (!autoReconnectAttempted && st.telegramEnabled &&
                    st.telegramApiId.isNotBlank() && st.telegramApiHash.isNotBlank()
                ) {
                    autoReconnectAttempted = true
                    tdLibManager.startOrReconnect(st.telegramApiId, st.telegramApiHash)
                }
            }
        }
    }

    fun refreshEqualizer() { _eqInfo.value = playbackController.getEqualizerInfo() }

    fun updateUserName(name: String) {
        viewModelScope.launch {
            settingsDataStore.setUserName(name)
            playbackController.showStatusMessage("Name updated")
        }
    }

    fun rescanLibrary() {
        viewModelScope.launch {
            val selected = settings.value.localMusicFolders
            if (selected.isEmpty()) {
                playbackController.showStatusMessage("Add folders in Settings > Local music first")
                refreshDeviceAudioFolders()
                return@launch
            }
            val count = musicRepository.scanLibrary(forceFullRescan = true)
            playbackController.showStatusMessage("Library refreshed • $count tracks")
        }
    }

    fun toggleFolderExclusion(folderPath: String, exclude: Boolean) {
        viewModelScope.launch { settingsDataStore.toggleExcludedFolder(folderPath, exclude) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { settingsDataStore.setThemeMode(mode) }
    }

    fun setPureBlackDark(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setPureBlackDark(enabled) }
    }

    fun setDynamicSongTheme(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setDynamicSongTheme(enabled) }
    }

    fun setSettingsLayoutMode(mode: SettingsLayoutMode) {
        viewModelScope.launch { settingsDataStore.setSettingsLayoutMode(mode) }
    }

    fun setQuickPicksDisplayMode(mode: QuickPicksDisplayMode) {
        viewModelScope.launch { settingsDataStore.setQuickPicksDisplayMode(mode) }
    }

    fun setRichCarouselCards(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setRichCarouselCards(enabled) }
    }

    fun setHomeBackgroundStyle(style: HomeBackgroundStyle) {
        viewModelScope.launch { settingsDataStore.setHomeBackgroundStyle(style) }
    }

    fun setHomeBackgroundBrightness(value: Float) {
        val clamped = value.coerceIn(0.15f, 1.0f)
        _liveSliderOverrides.value = _liveSliderOverrides.value.copy(homeBackgroundBrightness = clamped)
        scheduleSliderPersist(
            key = "home_bg_brightness",
            clearOverride = { it.copy(homeBackgroundBrightness = null) }
        ) {
            settingsDataStore.setHomeBackgroundBrightness(clamped)
        }
    }

    fun setRandomBackgroundOnStartup(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setRandomBackgroundOnStartup(enabled) }
    }

    fun setHomeBackgroundParallaxEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setHomeBackgroundParallaxEnabled(enabled) }
    }

    fun pickAndPersistCustomBackground(uri: android.net.Uri) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val savedPath = runCatching {
                val bgDir = java.io.File(appContext.filesDir, "custom_bg").apply { mkdirs() }
                bgDir.listFiles()?.forEach { old -> runCatching { old.delete() } }
                val raw = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
                var sample = 1
                val maxSrc = maxOf(bounds.outWidth, bounds.outHeight)
                while (maxSrc / sample > 2200) sample *= 2
                val bmpOpts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
                val decoded = android.graphics.BitmapFactory.decodeByteArray(raw, 0, raw.size, bmpOpts) ?: return@runCatching null
                val outFile = java.io.File(bgDir, "bg_${System.currentTimeMillis()}.jpg")
                java.io.FileOutputStream(outFile).use { out ->
                    decoded.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, out)
                }
                decoded.recycle()
                android.net.Uri.fromFile(outFile).toString()
            }.getOrNull()
            if (!savedPath.isNullOrBlank()) {
                settingsDataStore.setCustomBackgroundImageUri(savedPath)
            }
        }
    }

    fun clearCustomBackgroundImage() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                java.io.File(appContext.filesDir, "custom_bg").listFiles()?.forEach { it.delete() }
            }
            settingsDataStore.setCustomBackgroundImageUri("")
        }
    }

    fun setCustomBackgroundBlurLevel(blur: Float) {
        val clamped = blur.coerceIn(0f, 80f)
        _liveSliderOverrides.value = _liveSliderOverrides.value.copy(customBackgroundBlurLevel = clamped)
        scheduleSliderPersist(
            key = "custom_bg_blur",
            clearOverride = { it.copy(customBackgroundBlurLevel = null) }
        ) {
            settingsDataStore.setCustomBackgroundBlurLevel(clamped)
        }
    }

    fun setColorFromCustomBg(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setColorFromCustomBg(enabled) }
    }

    fun setBlurNavBar(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setBlurNavBar(enabled) }
    }

    fun setBlurRadiusDp(radius: Float) {
        val clamped = radius.coerceIn(6f, 40f)
        _liveSliderOverrides.value = _liveSliderOverrides.value.copy(blurRadiusDp = clamped)
        scheduleSliderPersist(
            key = "blur_radius_dp",
            clearOverride = { it.copy(blurRadiusDp = null) }
        ) {
            settingsDataStore.setBlurRadiusDp(clamped)
        }
    }

    fun setTransitionBlur(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setTransitionBlur(enabled) }
    }

    fun setTransitionMode(mode: TransitionMode) {
        viewModelScope.launch {
            settingsDataStore.setTransitionMode(mode)
            playbackController.showStatusMessage("Transition: ${mode.displayName}")
        }
    }

    fun setCrossmixLength(length: CrossmixLength) {
        viewModelScope.launch {
            settingsDataStore.setCrossmixLength(length)
            playbackController.showStatusMessage("Crossmix length: ${length.displayName}")
        }
    }

    fun setCrossmixStyle(style: CrossmixStyle) {
        viewModelScope.launch {
            settingsDataStore.setCrossmixStyle(style)
            playbackController.showStatusMessage("Crossmix style: ${style.displayName}")
        }
    }

    fun setCrossmixTempoMatch(mode: CrossmixTempoMatch) {
        viewModelScope.launch { settingsDataStore.setCrossmixTempoMatch(mode) }
    }

    fun setCrossmixStunts(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setCrossmixStunts(enabled) }
    }

    fun setCrossmixAlwaysMix(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setCrossmixAlwaysMix(enabled) }
    }

    fun setDefaultLibraryTab(tab: com.nivak.player.domain.model.LibraryFilter) {
        viewModelScope.launch {
            settingsDataStore.setDefaultLibraryTab(tab)
            val label = when (tab) {
                com.nivak.player.domain.model.LibraryFilter.PLAYLISTS -> "Playlists"
                com.nivak.player.domain.model.LibraryFilter.ALBUMS -> "Albums"
                com.nivak.player.domain.model.LibraryFilter.ARTISTS -> "Artists"
                com.nivak.player.domain.model.LibraryFilter.FOLDERS -> "Folders"
            }
            playbackController.showStatusMessage("Default Library tab: $label")
        }
    }

    fun setColorProfile(profile: ColorProfile) {
        viewModelScope.launch {
            settingsDataStore.setColorProfile(profile)
            playbackController.showStatusMessage("${profile.displayName} applied")
        }
    }

    fun setPlayerTheme(style: PlayerThemeStyle) {
        viewModelScope.launch {
            settingsDataStore.setPlayerTheme(style)
            playbackController.showStatusMessage("Player: ${style.displayName}")
        }
    }

    fun setLyricsStyle(mode: LyricsStyleMode) {
        viewModelScope.launch {
            settingsDataStore.setLyricsStyle(mode)
            playbackController.showStatusMessage("Lyrics: ${mode.displayName}")
        }
    }

    fun setLyricsBackgroundMode(mode: com.nivak.player.domain.model.LyricsBackgroundMode) {
        viewModelScope.launch {
            settingsDataStore.setLyricsBackgroundMode(mode)
            playbackController.showStatusMessage("Background: ${mode.displayName}")
        }
    }

    fun setProgressBarStyle(style: com.nivak.player.domain.model.ProgressBarStyle) {
        viewModelScope.launch {
            settingsDataStore.setProgressBarStyle(style)
            playbackController.showStatusMessage("Seekbar: ${style.displayName}")
        }
    }

    fun setAnimatedArtworkEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setAnimatedArtworkEnabled(enabled)
            playbackController.showStatusMessage(if (enabled) "Animated song covers on" else "Animated song covers off")
        }
    }

    fun setAnimatedArtistCanvasEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setAnimatedArtistCanvasEnabled(enabled)
            playbackController.showStatusMessage(if (enabled) "Animated artist canvas on" else "Animated artist canvas off")
        }
    }

    fun setAnimatedArtworkOnMobileData(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setAnimatedArtworkOnMobileData(enabled)
            playbackController.showStatusMessage(if (enabled) "Canvas mobile data streaming on" else "Canvas limited to Wi-Fi")
        }
    }

    fun setSpotifyCanvasDisabled(disabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setSpotifyCanvasDisabled(disabled)
            playbackController.showStatusMessage(if (disabled) "Spotify Canvas disabled" else "Spotify Canvas enabled")
        }
    }

    fun setSpotifyCanvasPrioritize(prioritize: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setSpotifyCanvasPrioritize(prioritize)
            playbackController.showStatusMessage(if (prioritize) "Prioritizing Spotify Canvas" else "Apple Music artwork prioritized")
        }
    }

    fun setSpotifyCanvasAutoHideControls(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setSpotifyCanvasAutoHideControls(enabled)
        }
    }

    fun saveSpotifySpDc(rawCookie: String) {
        val ok = spotifyCanvasRepository.saveSpDcCookie(rawCookie)
        playbackController.showStatusMessage(
            if (ok) "sp_dc saved securely on device" else "Paste a valid sp_dc cookie first"
        )
    }

    fun removeSpotifySpDc() {
        spotifyCanvasRepository.removeSpDcCookie()
        playbackController.showStatusMessage("sp_dc removed from device")
    }

    fun checkForUpdates() {
        viewModelScope.launch { updatesRepo.checkForUpdates() }
    }

    fun selectUpdateAsset(asset: ReleaseAsset) {
        updatesRepo.selectApkAsset(asset)
    }

    fun downloadAndVerifyUpdate() {
        viewModelScope.launch { updatesRepo.downloadAndVerifySelectedApk() }
    }

    fun installVerifiedUpdate() {
        updatesRepo.installVerifiedApkOrRequestPermission()
    }

    fun refreshInstallPermission() {
        updatesRepo.refreshInstallPermissionState()
    }

    fun checkAnnouncements() {
        viewModelScope.launch { updatesRepo.checkAnnouncements(notifyIfNew = true) }
    }

    fun markAnnouncementRead(id: String) {
        viewModelScope.launch { updatesRepo.markAnnouncementRead(id) }
    }

    fun markAllAnnouncementsRead() {
        viewModelScope.launch { updatesRepo.markAllAnnouncementsRead() }
    }

    fun setMusicChangeTransition(transition: MusicChangeTransition) {
        viewModelScope.launch {
            settingsDataStore.setMusicChangeTransition(transition)
            playbackController.showStatusMessage("Transition: ${transition.displayName}")
        }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setDynamicSongTheme(enabled) }
    }

    fun setReducedEffects(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setReducedEffects(enabled) }
    }

    fun setLinearProgressBar(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setLinearProgressBar(enabled) }
    }

    fun setLiveBackground(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setLiveBackground(enabled) }
    }

    fun setBlurUnfocusedLyrics(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setBlurUnfocusedLyrics(enabled) }
    }

    fun saveLyricsSources(enabled: Set<String>, order: List<String>, prioritizeWordSync: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setLyricsSources(enabled, order, prioritizeWordSync)
            playbackController.showStatusMessage("Lyrics sources updated")
        }
    }

    fun setGaplessPlayback(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setGaplessPlayback(enabled) }
    }

    fun setAutoMixEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setAutoMixEnabled(enabled)
            playbackController.showStatusMessage(if (enabled) "AutoMix enabled" else "AutoMix off")
        }
    }

    fun setAutoMixStyle(style: AutoMixStyle) {
        viewModelScope.launch { settingsDataStore.setAutoMixStyle(style) }
    }

    fun setCrossfadeSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(0, 20)
        _liveSliderOverrides.value = _liveSliderOverrides.value.copy(crossfadeSeconds = clamped)
        scheduleSliderPersist(
            key = "crossfade_seconds",
            clearOverride = { it.copy(crossfadeSeconds = null) }
        ) {
            settingsDataStore.setCrossfadeSeconds(clamped)
        }
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        playbackController.applyEqualizerEnabled(enabled)
        viewModelScope.launch { settingsDataStore.setEqualizerEnabled(enabled) }
        refreshEqualizer()
    }

    fun selectEqualizerPreset(index: Int) {
        val bands = playbackController.applyEqualizerPreset(index)
        viewModelScope.launch { settingsDataStore.setEqualizerPreset(index, bands) }
        refreshEqualizer()
    }

    fun setEqualizerBand(bandIndex: Int, levelMb: Int) {
        playbackController.applyEqualizerBand(bandIndex, levelMb)
        val current = _eqInfo.value.currentBandLevelsMb.toMutableList()
        if (bandIndex in current.indices) {
            current[bandIndex] = levelMb
            _eqInfo.value = _eqInfo.value.copy(currentBandLevelsMb = current)
            scheduleSliderPersist(
                key = "eq_bands",
                clearOverride = { it }
            ) {
                settingsDataStore.setEqualizerBands(current)
            }
        }
    }

    fun setBassBoost(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        playbackController.applyBassBoost(settings.value.equalizerEnabled, clamped)
        _liveSliderOverrides.value = _liveSliderOverrides.value.copy(bassBoostStrength = clamped)
        scheduleSliderPersist(
            key = "bass_boost",
            clearOverride = { it.copy(bassBoostStrength = null) }
        ) {
            settingsDataStore.setBassBoostStrength(clamped)
        }
    }

    fun setVirtualizer(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        playbackController.applyVirtualizer(settings.value.equalizerEnabled, clamped)
        _liveSliderOverrides.value = _liveSliderOverrides.value.copy(virtualizerStrength = clamped)
        scheduleSliderPersist(
            key = "virtualizer",
            clearOverride = { it.copy(virtualizerStrength = null) }
        ) {
            settingsDataStore.setVirtualizerStrength(clamped)
        }
    }

    fun setLrclibEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setLrclibEnabled(enabled) }
    }

    fun setWordSyncedLyrics(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setWordSyncedLyrics(enabled) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setHapticsEnabled(enabled) }
    }

    fun setForceMaxRefreshRate(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setForceMaxRefreshRate(enabled)
            playbackController.showStatusMessage(
                if (enabled) "Locked to highest display refresh rate" else "Using adaptive system refresh rate"
            )
        }
    }

    fun setShowSpeedDial(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setShowSpeedDial(enabled)
            playbackController.showStatusMessage(
                if (enabled) "Speed Dial enabled on Home" else "Speed Dial hidden from Home"
            )
        }
    }

    fun setHideStatusBar(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setHideStatusBar(enabled)
            playbackController.showStatusMessage(
                if (enabled) "Status bar hidden in player & collection views" else "Status bar always visible"
            )
        }
    }

    fun setHideVideoSongs(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setHideVideoSongs(enabled)
            playbackController.showStatusMessage(
                if (enabled) "Hiding video songs across YouTube Music" else "Showing all tracks including videos"
            )
        }
    }

    fun clearLyricsCache() {
        viewModelScope.launch {
            val count = lyricsRepository.clearLyricsCache()
            playbackController.showStatusMessage("Cleared $count cached lyric files")
        }
    }

    fun setTelegramEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setTelegramEnabled(enabled) }
    }

    fun setTelegramQualityPrefs(preferLossless: Boolean, detectFakeLossless: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setTelegramQualityPrefs(preferLossless, detectFakeLossless)
        }
    }

    fun saveTelegramConfigOnly(
        apiId: String,
        apiHash: String,
        phoneNumber: String
    ) {
        if (apiId.isNotBlank() || apiHash.isNotBlank()) {
            val validationError = TelegramValidation.validateApiCredentials(apiId, apiHash)
            if (validationError != null) {
                _telegramUiState.value = _telegramUiState.value.copy(statusText = validationError, isError = true)
                playbackController.showStatusMessage(validationError)
                return
            }
        }
        viewModelScope.launch {
            settingsDataStore.saveTelegramCredentials(apiId, apiHash, phoneNumber, "", "")
            _telegramUiState.value = _telegramUiState.value.copy(
                statusText = "Streaming configuration saved locally.",
                isError = false
            )
            playbackController.showStatusMessage("Streaming config saved")
        }
    }

    fun saveAndConnectTelegram(apiId: String, apiHash: String, phoneNumber: String = "") {
        val validationError = TelegramValidation.validateApiCredentials(apiId, apiHash)
        if (validationError != null) {
            _telegramUiState.value = _telegramUiState.value.copy(statusText = validationError, isError = true)
            playbackController.showStatusMessage(validationError)
            return
        }
        viewModelScope.launch {
            settingsDataStore.setTelegramEnabled(true)
            settingsDataStore.saveTelegramCredentials(apiId, apiHash, phoneNumber, "", "")
            val ok = tdLibManager.startOrReconnect(apiId, apiHash)
            if (ok) {
                playbackController.showStatusMessage("Connecting TDLib…")
            }
        }
    }

    fun submitTelegramPhone(phone: String) {
        viewModelScope.launch {
            settingsDataStore.saveTelegramCredentials(
                settings.value.telegramApiId,
                settings.value.telegramApiHash,
                phone,
                "",
                ""
            )
            _telegramUiState.value = _telegramUiState.value.copy(isBusy = true, statusText = "Requesting login code…", isError = false)
            when (val res = tdLibManager.submitPhone(phone)) {
                is TelegramResult.Success -> _telegramUiState.value = _telegramUiState.value.copy(isBusy = false)
                is TelegramResult.Error -> _telegramUiState.value = _telegramUiState.value.copy(isBusy = false, statusText = res.message, isError = true)
            }
        }
    }

    fun submitTelegramCode(code: String) {
        viewModelScope.launch {
            _telegramUiState.value = _telegramUiState.value.copy(isBusy = true, statusText = "Verifying code…", isError = false)
            when (val res = tdLibManager.submitCode(code)) {
                is TelegramResult.Success -> _telegramUiState.value = _telegramUiState.value.copy(isBusy = false)
                is TelegramResult.Error -> _telegramUiState.value = _telegramUiState.value.copy(isBusy = false, statusText = res.message, isError = true)
            }
        }
    }

    fun submitTelegramPassword(password: String) {
        viewModelScope.launch {
            _telegramUiState.value = _telegramUiState.value.copy(isBusy = true, statusText = "Unlocking 2FA…", isError = false)
            when (val res = tdLibManager.submitPassword(password)) {
                is TelegramResult.Success -> _telegramUiState.value = _telegramUiState.value.copy(isBusy = false)
                is TelegramResult.Error -> _telegramUiState.value = _telegramUiState.value.copy(isBusy = false, statusText = res.message, isError = true)
            }
        }
    }

    fun loadTelegramChats() {
        viewModelScope.launch {
            _telegramUiState.value = _telegramUiState.value.copy(isBusy = true, statusText = "Loading your chats & channels…", isError = false)
            when (val res = tdLibManager.loadChats()) {
                is TelegramResult.Success -> {
                    val savedAdded = telegramPlaylistStore.channelsFlow.value
                        .sortedByDescending { it.updatedAt }
                    val syntheticFromSaved = savedAdded.map { saved ->
                        TdLibChatItem(
                            id = saved.chatId,
                            title = saved.name,
                            isChannel = true,
                            isSavedMessages = false
                        )
                    }
                    val prioritized = prioritizeAddedTelegramChats(
                        chats = (res.data + syntheticFromSaved).distinctBy { it.id },
                        addedChannelIdsInOrder = savedAdded.map { it.chatId }
                    )
                    _telegramUiState.value = _telegramUiState.value.copy(
                        isBusy = false,
                        chats = prioritized,
                        statusText = if (prioritized.isEmpty()) "No chats found yet." else "Select a channel or Saved Messages to scan FLACs."
                    )
                }
                is TelegramResult.Error -> {
                    _telegramUiState.value = _telegramUiState.value.copy(isBusy = false, statusText = res.message, isError = true)
                }
            }
        }
    }

    fun openPublicTelegramChannel(username: String) {
        viewModelScope.launch {
            _telegramUiState.value = _telegramUiState.value.copy(isBusy = true, statusText = "Searching @$username…", isError = false)
            when (val res = tdLibManager.resolvePublicChat(username)) {
                is TelegramResult.Success -> {
                    val chat = res.data
                    val merged = (listOf(chat) + _telegramUiState.value.chats).distinctBy { it.id }
                    _telegramUiState.value = _telegramUiState.value.copy(isBusy = false, chats = merged)
                    scanTelegramChat(chat)
                }
                is TelegramResult.Error -> {
                    _telegramUiState.value = _telegramUiState.value.copy(isBusy = false, statusText = res.message, isError = true)
                }
            }
        }
    }

    fun scanTelegramChat(chat: TdLibChatItem) {
        val st = settings.value
        viewModelScope.launch {
            val reorderedChats = (listOf(chat) + _telegramUiState.value.chats).distinctBy { it.id }
            _telegramUiState.value = _telegramUiState.value.copy(
                isBusy = true,
                chats = reorderedChats,
                selectedChat = chat,
                statusText = "Scanning audio in ${chat.title}…",
                isError = false
            )
            when (val res = tdLibManager.scanChatAudio(
                chatId = chat.id,
                chatTitle = chat.title,
                preferLossless = st.telegramPreferLossless,
                detectFakeLossless = st.telegramDetectFakeLossless
            )) {
                is TelegramResult.Success -> {
                    if (res.data.isNotEmpty()) {
                        telegramPlaylistStore.upsertChannelPlaylist(chat.id, chat.title, res.data)
                    }
                    val msg = if (res.data.isEmpty()) {
                        "No audio/FLAC files found in ${chat.title}."
                    } else {
                        "Found ${res.data.size} track${if (res.data.size == 1) "" else "s"} • Saved \"${chat.title}\" playlist to Library."
                    }
                    _telegramUiState.value = _telegramUiState.value.copy(
                        isBusy = false,
                        tracks = res.data,
                        statusText = msg,
                        isError = false
                    )
                }
                is TelegramResult.Error -> {
                    _telegramUiState.value = _telegramUiState.value.copy(isBusy = false, statusText = res.message, isError = true)
                }
            }
        }
    }

    fun playTelegramTrack(track: TelegramAudioTrack) {
        val list = _telegramUiState.value.tracks.ifEmpty { listOf(track) }
        val songs = list.map { it.toSong(it.tdlibStreamUri()) }
        val picked = songs.firstOrNull { it.contentUri == track.tdlibStreamUri() } ?: track.toSong(track.tdlibStreamUri())
        playbackController.playSong(picked, songs)
        playbackController.showStatusMessage("Streaming ${picked.title} (${picked.codec})")
    }

    fun clearTelegramCache() {
        tdLibManager.clearLocalCache()
        playbackController.showStatusMessage("Cleared TDLib stream cache")
    }

    fun logOutTelegram() {
        viewModelScope.launch {
            tdLibManager.logOut()
            telegramPlaylistStore.clearAll()
            settingsDataStore.clearTelegramCredentials()
            _telegramUiState.value = TelegramStreamUiState(statusText = "Signed out and credentials cleared.")
            playbackController.showStatusMessage("Signed out of Telegram")
        }
    }

    // BitChord Audio, Playback, Downloads, Local Music, and Content Preferences setters
    fun setOutputPrecisionMode(mode: OutputPrecisionMode) {
        viewModelScope.launch {
            settingsDataStore.setOutputPrecisionMode(mode)
            playbackController.showStatusMessage("Output precision: ${mode.displayName}")
        }
    }

    fun setPreferUsbDac(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setPreferUsbDac(enabled) }
    }

    fun setBitPerfectOutput(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setBitPerfectOutput(enabled)
            playbackController.showStatusMessage(if (enabled) "Bit-perfect USB DAC enabled" else "Bit-perfect output off")
        }
    }

    fun setLoudnessNormalization(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setLoudnessNormalization(enabled) }
    }

    fun setLoudnessDisableOnSpeaker(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setLoudnessDisableOnSpeaker(enabled) }
    }

    fun setAutoMixMixAlbumTracks(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setAutoMixMixAlbumTracks(enabled) }
    }

    fun setAutoMixArtTransition(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setAutoMixArtTransition(enabled) }
    }

    fun setAutoMixMiniPlayerArtTransition(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setAutoMixMiniPlayerArtTransition(enabled) }
    }

    fun setAutoMixPerformanceMode(mode: AutoMixPerformanceMode) {
        viewModelScope.launch {
            settingsDataStore.setAutoMixPerformanceMode(mode)
            playbackController.showStatusMessage("Automix performance: ${mode.displayName}")
        }
    }

    fun setSkipSilence(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setSkipSilence(enabled) }
    }

    fun setSmartTrackBuffering(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setSmartTrackBuffering(enabled) }
    }

    fun setFadeOutBeforePausing(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setFadeOutBeforePausing(enabled) }
    }

    fun setAutoPlayOnBluetoothConnection(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setAutoPlayOnBluetoothConnection(enabled) }
    }

    fun setAllowPlaybackDuringCall(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setAllowPlaybackDuringCall(enabled) }
    }

    fun setPersistentPlayback(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setPersistentPlayback(enabled) }
    }

    fun setSpatialAudioEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setSpatialAudioEnabled(enabled) }
    }

    fun setDownloadQuality(quality: DownloadQualityOption) {
        viewModelScope.launch {
            settingsDataStore.setDownloadQuality(quality)
            playbackController.showStatusMessage("Download quality: ${quality.displayName}")
        }
    }

    fun setDownloadOverWifiOnly(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setDownloadOverWifiOnly(enabled) }
    }

    fun setKeepPlaylistsUpdated(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setKeepPlaylistsUpdated(enabled) }
    }

    fun setDownloadLikedSongs(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setDownloadLikedSongs(enabled) }
    }

    fun toggleLocalMusicFolder(path: String) {
        viewModelScope.launch {
            settingsDataStore.toggleLocalMusicFolder(path)
            val count = musicRepository.scanLibrary(forceFullRescan = false)
            val selected = settings.value.localMusicFolders.size
            if (selected == 0) {
                playbackController.showStatusMessage("Local folder cleared")
            } else {
                playbackController.showStatusMessage("Synced $count tracks from selected folders")
            }
        }
    }

    fun clearLocalMusicFolders() {
        viewModelScope.launch {
            settingsDataStore.setLocalMusicFolders(emptySet())
            musicRepository.scanLibrary(forceFullRescan = false)
            playbackController.showStatusMessage("Cleared selected local folders")
        }
    }

    fun setFilterNonMusicAudio(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setFilterNonMusicAudio(enabled) }
    }

    fun saveHomeCustomization(order: List<String>, hidden: Set<String>) {
        viewModelScope.launch {
            settingsDataStore.setHomeSectionOrder(order)
            settingsDataStore.setHiddenHomeSections(hidden)
            playbackController.showStatusMessage("Home layout updated")
        }
    }

    fun resetHomeCustomization() {
        viewModelScope.launch {
            settingsDataStore.resetHomeCustomization()
            playbackController.showStatusMessage("Home layout reset to default")
        }
    }

    fun setReplaceMusicVideosWithTracks(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setReplaceMusicVideosWithTracks(enabled)
            settingsDataStore.setHideVideoSongs(enabled)
        }
    }

    fun setHideRecents(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setHideRecents(enabled) }
    }

    fun setHideVideosFromHome(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setHideVideosFromHome(enabled) }
    }

    fun setHideTopPicks(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setHideTopPicks(enabled) }
    }

    fun setHideFindYourMood(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setHideFindYourMood(enabled) }
    }

    fun setHideCategoryChips(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setHideCategoryChips(enabled) }
    }

    fun setSquareVideoThumbnails(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setSquareVideoThumbnails(enabled) }
    }

    fun setPodcastsEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setPodcastsEnabled(enabled) }
    }

    // ---- Discord Rich Presence ----
    fun setDiscordRpcEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setDiscordRpcEnabled(enabled) }
    }

    fun clearDiscordError() {
        _integrationTransient.value = _integrationTransient.value.copy(discordError = null)
    }

    fun verifyDiscordToken(rawToken: String, onSuccess: () -> Unit) {
        if (_integrationTransient.value.discordVerifying) return
        _integrationTransient.value = _integrationTransient.value.copy(discordVerifying = true, discordError = null)
        viewModelScope.launch {
            val res = discordRpcManager.verifyAndSaveToken(rawToken)
            res.onSuccess { info ->
                _integrationTransient.value = _integrationTransient.value.copy(discordVerifying = false, discordError = null)
                playbackController.showStatusMessage("Discord connected as @${info.username}")
                onSuccess()
            }.onFailure { err ->
                _integrationTransient.value = _integrationTransient.value.copy(
                    discordVerifying = false,
                    discordError = err.message ?: "Could not verify Discord token"
                )
            }
        }
    }

    fun disconnectDiscord() {
        viewModelScope.launch {
            discordRpcManager.clearAndDisconnect()
            discordCredentialStore.clearToken()
            settingsDataStore.setDiscordRpcEnabled(false)
            settingsDataStore.setDiscordAccountInfo("", "", "")
            playbackController.showStatusMessage("Discord disconnected")
        }
    }

    fun setDiscordUseDetails(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setDiscordUseDetails(enabled) }
    }

    fun setDiscordShowAudioQuality(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setDiscordShowAudioQuality(enabled) }
    }

    fun setDiscordAdvancedMode(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setDiscordAdvancedMode(enabled) }
    }

    fun setDiscordStatus(status: String) {
        viewModelScope.launch { settingsDataStore.setDiscordStatus(status) }
    }

    fun setDiscordActivityType(type: Int) {
        viewModelScope.launch { settingsDataStore.setDiscordActivityType(type) }
    }

    fun setDiscordActivityName(name: String) {
        viewModelScope.launch { settingsDataStore.setDiscordActivityName(name) }
    }

    fun setDiscordButton1Text(text: String) {
        viewModelScope.launch { settingsDataStore.setDiscordButton1Text(text) }
    }

    fun setDiscordButton1Visible(visible: Boolean) {
        viewModelScope.launch { settingsDataStore.setDiscordButton1Visible(visible) }
    }

    fun setDiscordButton2Text(text: String) {
        viewModelScope.launch { settingsDataStore.setDiscordButton2Text(text) }
    }

    fun setDiscordButton2Visible(visible: Boolean) {
        viewModelScope.launch { settingsDataStore.setDiscordButton2Visible(visible) }
    }

    // ---- Last.fm Scrobbling ----
    fun saveLastfmApiCredentials(apiKey: String, apiSecret: String, endpoint: String) {
        viewModelScope.launch {
            lastFmClient.setEndpoint(endpoint)
            settingsDataStore.setLastfmEndpoint(endpoint)
            val saved = lastFmCredentialStore.saveCustomApiCredentials(apiKey, apiSecret)
            if (saved) {
                playbackController.showStatusMessage("Last.fm credentials saved")
                startLastfmBrowserAuth()
            } else {
                playbackController.showStatusMessage("Invalid Last.fm API credentials")
            }
        }
    }

    fun setLastfmEndpoint(endpoint: String) {
        viewModelScope.launch {
            val normalized = LastFmClient.normalizeEndpointOrDefault(endpoint)
            lastFmClient.setEndpoint(normalized)
            settingsDataStore.setLastfmEndpoint(normalized)
        }
    }

    fun startLastfmBrowserAuth() {
        lastfmAuthJob?.cancel()
        lastfmAuthJob = viewModelScope.launch {
            val currentEndpoint = settingsDataStore.settings.first().lastfmEndpoint
            lastFmClient.setEndpoint(currentEndpoint)
            val creds = lastFmClient.resolveCredentials()
            if (creds == null) {
                _integrationTransient.value = _integrationTransient.value.copy(
                    lastfmAwaitingApproval = false,
                    lastfmError = "Last.fm now requires Last.fm Pro to generate API keys (add LASTFM_API_KEY and LASTFM_SECRET to local.properties), or enable Libre.fm below for free scrobbling."
                )
                return@launch
            }
            _integrationTransient.value = _integrationTransient.value.copy(
                lastfmAwaitingApproval = true,
                lastfmError = null
            )
            val tokenRes = lastFmClient.getToken()
            val token = tokenRes.getOrElse { err ->
                _integrationTransient.value = _integrationTransient.value.copy(
                    lastfmAwaitingApproval = false,
                    lastfmError = err.message ?: "Failed to start Last.fm sign-in"
                )
                return@launch
            }
            val authUrl = lastFmClient.getAuthUrl(token, creds.first)
            _integrationTransient.value = _integrationTransient.value.copy(lastfmAuthUrl = authUrl)
            runCatching {
                appContext.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(authUrl))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            val sessRes = lastFmClient.awaitSession(token)
            sessRes.onSuccess { session ->
                lastFmCredentialStore.saveSessionKey(session.sessionKey)
                settingsDataStore.setLastfmUsername(session.username)
                settingsDataStore.setLastfmEnabled(true)
                settingsDataStore.setLastfmScrobbleEnabled(true)
                settingsDataStore.setLastfmNowPlayingEnabled(true)
                _integrationTransient.value = _integrationTransient.value.copy(
                    lastfmAwaitingApproval = false,
                    lastfmAuthUrl = null,
                    lastfmError = null
                )
                playbackController.showStatusMessage("Last.fm signed in as ${session.username}")
            }.onFailure { err ->
                _integrationTransient.value = _integrationTransient.value.copy(
                    lastfmAwaitingApproval = false,
                    lastfmError = err.message ?: "Last.fm approval did not complete"
                )
            }
        }
    }

    fun cancelLastfmAuth() {
        lastfmAuthJob?.cancel()
        _integrationTransient.value = _integrationTransient.value.copy(
            lastfmAwaitingApproval = false,
            lastfmAuthUrl = null,
            lastfmError = null
        )
    }

    fun setLastfmEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setLastfmEnabled(enabled) }
    }

    fun setLastfmScrobbleEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setLastfmScrobbleEnabled(enabled) }
    }

    fun setLastfmNowPlayingEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setLastfmNowPlayingEnabled(enabled) }
    }

    fun setLastfmPrimaryArtistOnly(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setLastfmPrimaryArtistOnly(enabled) }
    }

    fun setScrobbleMinDurationSec(seconds: Int) {
        val clamped = seconds.coerceIn(15, 120)
        _liveSliderOverrides.value = _liveSliderOverrides.value.copy(scrobbleMinDurationSec = clamped)
        scheduleSliderPersist(
            key = "scrobble_min_dur",
            clearOverride = { it.copy(scrobbleMinDurationSec = null) }
        ) {
            settingsDataStore.setScrobbleMinDurationSec(clamped)
        }
    }

    fun setScrobbleDelayPercent(percent: Float) {
        val clamped = percent.coerceIn(0.1f, 1.0f)
        _liveSliderOverrides.value = _liveSliderOverrides.value.copy(scrobbleDelayPercent = clamped)
        scheduleSliderPersist(
            key = "scrobble_delay_pct",
            clearOverride = { it.copy(scrobbleDelayPercent = null) }
        ) {
            settingsDataStore.setScrobbleDelayPercent(clamped)
        }
    }

    fun setScrobbleDelaySeconds(seconds: Int) {
        val clamped = seconds.coerceIn(30, 300)
        _liveSliderOverrides.value = _liveSliderOverrides.value.copy(scrobbleDelaySeconds = clamped)
        scheduleSliderPersist(
            key = "scrobble_delay_sec",
            clearOverride = { it.copy(scrobbleDelaySeconds = null) }
        ) {
            settingsDataStore.setScrobbleDelaySeconds(clamped)
        }
    }

    fun flushPendingScrobbles() {
        viewModelScope.launch {
            val res = scrobbleRetryManager.flush()
            _integrationTransient.value = _integrationTransient.value.copy(
                pendingCountRefresh = _integrationTransient.value.pendingCountRefresh + 1
            )
            playbackController.showStatusMessage(
                if (res.sent > 0) "Submitted ${res.sent} scrobble(s)" else "Pending scrobbles: ${res.remaining}"
            )
        }
    }

    private val _backupRestoreState = MutableStateFlow(BackupRestoreUiState())
    val backupRestoreState: StateFlow<BackupRestoreUiState> = _backupRestoreState.asStateFlow()

    fun createCsvBackup(uri: Uri, selectedCategories: Set<BackupCategory>) {
        if (selectedCategories.isEmpty()) {
            _backupRestoreState.value = BackupRestoreUiState(
                isError = true,
                statusMessage = "Select at least one category to back up."
            )
            return
        }
        viewModelScope.launch {
            _backupRestoreState.value = BackupRestoreUiState(isBusy = true, statusMessage = "Writing CSV backup…")
            backupAndRestoreRepository.createBackupToUri(
                uri = uri,
                selectedCategories = selectedCategories,
                appVersionName = BuildConfig.VERSION_NAME
            ).fold(
                onSuccess = { lines ->
                    _backupRestoreState.value = BackupRestoreUiState(
                        isBusy = false,
                        isError = false,
                        statusMessage = "Backup saved ($lines rows) covering ${selectedCategories.size} categories."
                    )
                    playbackController.showStatusMessage("CSV backup saved")
                },
                onFailure = { err ->
                    _backupRestoreState.value = BackupRestoreUiState(
                        isBusy = false,
                        isError = true,
                        statusMessage = err.message ?: "Failed to write CSV backup."
                    )
                }
            )
        }
    }

    fun inspectRestoreCsvUri(uri: Uri) {
        viewModelScope.launch {
            _backupRestoreState.value = BackupRestoreUiState(isBusy = true, statusMessage = "Inspecting CSV backup…")
            val inspection = backupAndRestoreRepository.inspectBackupUri(uri)
            if (!inspection.isValid) {
                _backupRestoreState.value = BackupRestoreUiState(
                    isBusy = false,
                    isError = true,
                    statusMessage = inspection.errorMessage ?: "Invalid CSV backup file."
                )
            } else {
                _backupRestoreState.value = BackupRestoreUiState(
                    isBusy = false,
                    pendingRestoreUri = uri,
                    pendingInspection = inspection
                )
            }
        }
    }

    fun confirmRestoreCsv(selectedCategories: Set<BackupCategory>) {
        val uri = _backupRestoreState.value.pendingRestoreUri ?: return
        if (selectedCategories.isEmpty()) {
            _backupRestoreState.value = _backupRestoreState.value.copy(
                isError = true,
                statusMessage = "Select at least one section to restore."
            )
            return
        }
        viewModelScope.launch {
            _backupRestoreState.value = BackupRestoreUiState(isBusy = true, statusMessage = "Restoring selected data…")
            backupAndRestoreRepository.restoreFromUri(uri, selectedCategories).fold(
                onSuccess = { sum ->
                    val summaryMsg = buildString {
                        append("Restored ${sum.restoredPlaylistsCount} playlists, ")
                        append("${sum.restoredLikedCount} liked songs, ")
                        append("${sum.restoredSettingsCount} settings & ")
                        append("${sum.restoredAddonsCount} addons")
                        if (sum.restoredStatsCount > 0) {
                            append(", plus ${sum.restoredStatsCount} listening logs")
                        }
                        append(".")
                        if (!sum.statsBlockedReason.isNullOrBlank()) {
                            append("\n")
                            append(sum.statsBlockedReason)
                        }
                    }
                    _backupRestoreState.value = BackupRestoreUiState(
                        isBusy = false,
                        isError = !sum.statsBlockedReason.isNullOrBlank() && sum.totalRestored == 0,
                        statusMessage = summaryMsg
                    )
                    playbackController.showStatusMessage(
                        if (!sum.statsBlockedReason.isNullOrBlank()) "Restored (stats blocked: ID mismatch)" else "Backup restored"
                    )
                },
                onFailure = { err ->
                    _backupRestoreState.value = BackupRestoreUiState(
                        isBusy = false,
                        isError = true,
                        statusMessage = err.message ?: "Failed to restore backup."
                    )
                }
            )
        }
    }

    fun dismissPendingRestore() {
        _backupRestoreState.value = _backupRestoreState.value.copy(
            pendingRestoreUri = null,
            pendingInspection = null
        )
    }

    fun dismissBackupStatus() {
        _backupRestoreState.value = _backupRestoreState.value.copy(statusMessage = null, isError = false)
    }

    val poTokenUiState: StateFlow<com.nivak.player.data.ytmusic.PoTokenUiState> = poTokenGenerator.uiState

    fun setPoTokenEnabled(enabled: Boolean) {
        poTokenGenerator.setEnabled(enabled)
        playbackController.showStatusMessage(
            if (enabled) "PO Token enabled"
            else "PO Token disabled"
        )
    }

    fun saveManualPoToken(poToken: String, visitorData: String) {
        poTokenGenerator.saveManualToken(poToken, visitorData)
        playbackController.showStatusMessage(
            if (poToken.isNotBlank()) "PO Token saved"
            else "Saved Visitor Data"
        )
    }

    fun generatePoTokenNow() {
        viewModelScope.launch {
            val res = poTokenGenerator.generateWithWebView(
                visitorDataProvider = { ytMusicClient.resolveVisitorDataForPoToken() }
            )
            playbackController.showStatusMessage(
                if (res.isSuccess) "PO Token & Visitor Data generated"
                else res.exceptionOrNull()?.message ?: "Could not generate PO Token"
            )
        }
    }

    fun clearManualPoToken() {
        poTokenGenerator.clearToken()
        playbackController.showStatusMessage("PO Token cleared")
    }

    fun setAppLogsEnabled(enabled: Boolean) {
        val enabledAtMs = com.nivak.player.util.AppLogger.setEnabled(appContext, enabled)
        viewModelScope.launch {
            settingsDataStore.setAppLogsEnabled(enabled, enabledAtMs)
            playbackController.showStatusMessage(
                if (enabled) {
                    val fileName = com.nivak.player.util.AppLogger.currentLogFileName()
                    "App logs enabled • saving $fileName (off in 24h)"
                } else {
                    "App logs turned off"
                }
            )
        }
    }

    fun setAppLogsFolder(treeUri: Uri) {
        val label = com.nivak.player.util.AppLogger.setLogFolderUri(appContext, treeUri)
        val enabledAtMs = com.nivak.player.util.AppLogger.setEnabled(appContext, true)
        viewModelScope.launch {
            settingsDataStore.setAppLogsEnabled(true, enabledAtMs)
            val fileName = com.nivak.player.util.AppLogger.currentLogFileName()
            playbackController.showStatusMessage("Logging to $label/$fileName (off in 24h)")
        }
    }

    fun setSyncWithYtMusic(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setSyncWithYtMusic(enabled)
            playbackController.showStatusMessage(
                if (enabled) "Auto-sync with YouTube Music enabled"
                else "Auto-sync with YouTube Music paused"
            )
        }
    }

    fun setLockScreenPlayer(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setLockScreenPlayer(enabled) }
    }

    fun setLockScreenWhenPaused(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setLockScreenWhenPaused(enabled) }
    }

    fun setLockScreenLargeClock(large: Boolean) {
        viewModelScope.launch { settingsDataStore.setLockScreenLargeClock(large) }
    }

    fun setLockScreenClockColor(color: LockScreenClockColor) {
        viewModelScope.launch { settingsDataStore.setLockScreenClockColor(color) }
    }

    fun setLockScreenClockFont(font: LockScreenClockFont) {
        viewModelScope.launch { settingsDataStore.setLockScreenClockFont(font) }
    }

    fun setLockScreenClockThin(thin: Boolean) {
        viewModelScope.launch { settingsDataStore.setLockScreenClockThin(thin) }
    }

    fun setLockScreenClockScaleX(scaleX: Float) {
        viewModelScope.launch { settingsDataStore.setLockScreenClockScaleX(scaleX) }
    }

    fun setLockScreenClockScaleY(scaleY: Float) {
        viewModelScope.launch { settingsDataStore.setLockScreenClockScaleY(scaleY) }
    }

    fun setLockScreenClockGlassOpacity(opacity: Float) {
        viewModelScope.launch { settingsDataStore.setLockScreenClockGlassOpacity(opacity) }
    }

    fun setLockScreenAnimatedArtwork(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setLockScreenAnimatedArtwork(enabled) }
    }

    fun setLockScreenCanvasPriority(priority: LockScreenCanvasPriority) {
        viewModelScope.launch { settingsDataStore.setLockScreenCanvasPriority(priority) }
    }

    fun setLockScreenCanvasStyle(style: LockScreenCanvasStyle) {
        viewModelScope.launch { settingsDataStore.setLockScreenCanvasStyle(style) }
    }

    fun setLockScreenBackgroundStyle(style: LockScreenBackgroundStyle) {
        viewModelScope.launch { settingsDataStore.setLockScreenBackgroundStyle(style) }
    }

    fun setLockScreenCardStyle(style: LockScreenCardStyle) {
        viewModelScope.launch { settingsDataStore.setLockScreenCardStyle(style) }
    }

    fun setLockScreenTallArtwork(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setLockScreenTallArtwork(enabled) }
    }

    fun setLockScreenQuickActions(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setLockScreenQuickActions(enabled) }
    }

    fun setLockScreenKeepAwake(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setLockScreenKeepAwake(enabled) }
    }

    fun disconnectLastfm() {
        lastfmAuthJob?.cancel()
        viewModelScope.launch {
            lastFmCredentialStore.clearSessionKey()
            scrobbleRetryManager.clearLastFm()
            settingsDataStore.setLastfmEnabled(false)
            settingsDataStore.setLastfmUsername("")
            playbackController.showStatusMessage("Signed out of Last.fm")
        }
    }
}

/**
 * Orders added/saved TDLib channels first (matching [addedChannelIdsInOrder] priority),
 * followed by Saved Messages and remaining chats without duplicates.
 */
internal fun prioritizeAddedTelegramChats(
    chats: List<TdLibChatItem>,
    addedChannelIdsInOrder: List<Long>
): List<TdLibChatItem> {
    if (addedChannelIdsInOrder.isEmpty()) return chats.distinctBy { it.id }
    val priorityMap = addedChannelIdsInOrder
        .distinct()
        .withIndex()
        .associate { (idx, id) -> id to idx }
    return chats
        .distinctBy { it.id }
        .sortedWith(
            compareBy<TdLibChatItem> { priorityMap[it.id] ?: Int.MAX_VALUE }
                .thenByDescending { it.isSavedMessages }
                .thenByDescending { it.isChannel }
                .thenBy { it.title.lowercase() }
        )
}
