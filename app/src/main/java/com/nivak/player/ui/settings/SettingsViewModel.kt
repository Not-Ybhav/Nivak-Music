package com.nivak.player.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nivak.player.data.canvas.SpotifyCanvasAuthUiState
import com.nivak.player.data.canvas.SpotifyCanvasRepository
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
import com.nivak.player.domain.model.DownloadQualityOption
import com.nivak.player.domain.model.EqualizerInfo
import com.nivak.player.domain.model.FolderItem
import com.nivak.player.domain.model.LyricsStyleMode
import com.nivak.player.domain.model.MusicChangeTransition
import com.nivak.player.domain.model.OutputPrecisionMode
import com.nivak.player.domain.model.PlayerThemeStyle
import com.nivak.player.domain.model.ScanProgress
import com.nivak.player.player.AudioPipelineStateHolder
import com.nivak.player.player.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsDataStore: SettingsDataStore,
    private val musicRepository: MusicRepository,
    private val lyricsRepository: LyricsRepository,
    private val playbackController: PlaybackController,
    private val tdLibManager: TdLibManager,
    private val telegramPlaylistStore: TelegramPlaylistStore,
    private val spotifyCanvasRepository: SpotifyCanvasRepository,
    private val updatesRepo: UpdatesAndAnnouncementsRepository,
    private val audioPipelineStateHolder: AudioPipelineStateHolder
) : ViewModel() {

    val audioPipelineTelemetry: StateFlow<AudioPipelineTelemetry> = audioPipelineStateHolder.telemetry
    val activeRouteLabel: StateFlow<String> = audioPipelineStateHolder.activeRouteLabel
    val floatOutputConfigured: StateFlow<Boolean> = audioPipelineStateHolder.floatOutputConfigured

    val updateUiState: StateFlow<UpdateUiState> = updatesRepo.updateUiState
    val announcementsUiState: StateFlow<AnnouncementsUiState> = updatesRepo.announcementsUiState

    val spotifyCanvasAuth: StateFlow<SpotifyCanvasAuthUiState> = spotifyCanvasRepository.authUiState
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SpotifyCanvasAuthUiState())

    private val _telegramUiState = MutableStateFlow(TelegramStreamUiState())
    val telegramUiState: StateFlow<TelegramStreamUiState> = _telegramUiState.asStateFlow()

    val settings: StateFlow<AppSettings> = settingsDataStore.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val folders: StateFlow<List<FolderItem>> = musicRepository.allFolders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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
        viewModelScope.launch { settingsDataStore.setDynamicColor(enabled) }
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
        viewModelScope.launch { settingsDataStore.setCrossfadeSeconds(seconds) }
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
            viewModelScope.launch { settingsDataStore.setEqualizerBands(current) }
        }
    }

    fun setBassBoost(strength: Int) {
        playbackController.applyBassBoost(settings.value.equalizerEnabled, strength)
        viewModelScope.launch { settingsDataStore.setBassBoostStrength(strength) }
    }

    fun setVirtualizer(strength: Int) {
        playbackController.applyVirtualizer(settings.value.equalizerEnabled, strength)
        viewModelScope.launch { settingsDataStore.setVirtualizerStrength(strength) }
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
        viewModelScope.launch { settingsDataStore.toggleLocalMusicFolder(path) }
    }

    fun clearLocalMusicFolders() {
        viewModelScope.launch { settingsDataStore.setLocalMusicFolders(emptySet()) }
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
