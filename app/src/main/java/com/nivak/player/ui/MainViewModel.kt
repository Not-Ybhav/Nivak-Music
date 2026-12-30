package com.nivak.player.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nivak.player.data.canvas.SpotifyCanvasAuthUiState
import com.nivak.player.data.canvas.SpotifyCanvasRepository
import com.nivak.player.data.listentogether.ListenTogetherManager
import com.nivak.player.data.listentogether.ListenTogetherRoomTab
import com.nivak.player.data.listentogether.ListenTogetherUiState
import com.nivak.player.data.listentogether.ListenTrack
import com.nivak.player.data.listentogether.RoomMember
import com.nivak.player.data.listentogether.RoomMessage
import com.nivak.player.data.listentogether.TrackSuggestion
import com.nivak.player.data.updates.AnnouncementsUiState
import com.nivak.player.data.updates.UpdateUiState
import com.nivak.player.data.updates.UpdatesAndAnnouncementsRepository
import com.nivak.player.data.preferences.SettingsDataStore
import com.nivak.player.data.repository.LyricsRepository
import com.nivak.player.data.repository.MusicRepository
import com.nivak.player.data.repository.OnlineLibraryStore
import com.nivak.player.data.repository.PlaylistRepository
import com.nivak.player.data.repository.PlaylistSyncManager
import com.nivak.player.data.social.FriendNowPlaying
import com.nivak.player.data.social.FriendPresenceStatus
import com.nivak.player.data.social.FriendRequestRecord
import com.nivak.player.data.social.RoomInviteRecord
import com.nivak.player.data.social.SocialFriendsTab
import com.nivak.player.data.social.SocialManager
import com.nivak.player.data.social.SocialUiState
import com.nivak.player.data.social.SocialUserProfile
import com.nivak.player.data.sources.SourceManager
import com.nivak.player.data.spotify.YtPlaylistPrivacy
import com.nivak.player.data.stats.ListeningStatsRepository
import com.nivak.player.data.stats.ListeningStatsSummary
import com.nivak.player.data.stats.StatsTimeRange
import com.nivak.player.data.ytmusic.OnlineSearchFilter
import com.nivak.player.data.ytmusic.YtMusicClient
import com.nivak.player.data.ytmusic.YtMusicItem
import com.nivak.player.data.ytmusic.YtMusicItemKind
import com.nivak.player.domain.model.AppSettings
import com.nivak.player.domain.model.LyricsData
import com.nivak.player.domain.model.LyricsSource
import com.nivak.player.domain.model.Playlist
import com.nivak.player.domain.model.RepeatModeState
import com.nivak.player.domain.model.ScanProgress
import com.nivak.player.domain.model.Song
import com.nivak.player.player.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class MainViewModel @Inject constructor(
    private val settingsDataStore: SettingsDataStore,
    private val musicRepository: MusicRepository,
    private val playlistRepository: PlaylistRepository,
    private val lyricsRepository: LyricsRepository,
    private val playbackController: PlaybackController,
    private val playlistSyncManager: PlaylistSyncManager,
    private val onlineLibraryStore: OnlineLibraryStore,
    spotifyCanvasRepository: SpotifyCanvasRepository,
    private val updatesRepo: UpdatesAndAnnouncementsRepository,
    private val listenTogetherManager: ListenTogetherManager,
    private val listeningStatsRepository: ListeningStatsRepository,
    private val socialManager: SocialManager,
    private val ytMusicClient: YtMusicClient,
    private val replayStoryAudioPlayer: com.nivak.player.player.ReplayStoryAudioPlayer
) : ViewModel() {

    val listenTogetherState: StateFlow<ListenTogetherUiState> = listenTogetherManager.uiState
    val socialState: StateFlow<SocialUiState> = socialManager.uiState

    private val _statsTimeRange = MutableStateFlow(StatsTimeRange.LIFETIME)
    val statsTimeRange: StateFlow<StatsTimeRange> = _statsTimeRange.asStateFlow()

    val listeningStatsSummary: StateFlow<ListeningStatsSummary> = _statsTimeRange
        .flatMapLatest { range -> listeningStatsRepository.observeSummary(range) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ListeningStatsSummary())

    val allTimeStatsSummary: StateFlow<ListeningStatsSummary> = listeningStatsRepository
        .observeSummary(StatsTimeRange.LIFETIME)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ListeningStatsSummary())

    val spotifyCanvasAuth: StateFlow<SpotifyCanvasAuthUiState> = spotifyCanvasRepository.authUiState
        .stateIn(viewModelScope, SharingStarted.Eagerly, SpotifyCanvasAuthUiState())

    val updateUiState: StateFlow<UpdateUiState> = updatesRepo.updateUiState
    val announcementsUiState: StateFlow<AnnouncementsUiState> = updatesRepo.announcementsUiState

    val loadedSettings: StateFlow<AppSettings?> = settingsDataStore.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val settings: StateFlow<AppSettings> = loadedSettings
        .map { it ?: AppSettings() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val playbackState = playbackController.uiState
    val playbackPositionState = playbackController.positionState

    val allSongs: StateFlow<List<Song>> = musicRepository.allSongs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<Playlist>> = playlistRepository.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val scanProgress: StateFlow<ScanProgress> = musicRepository.scanProgress

    private val _lyrics = MutableStateFlow(LyricsData(source = LyricsSource.NONE))
    val lyrics: StateFlow<LyricsData> = _lyrics.asStateFlow()

    private val _songForPlaylistSheet = MutableStateFlow<Song?>(null)
    val songForPlaylistSheet: StateFlow<Song?> = _songForPlaylistSheet.asStateFlow()

    private val _songForInfoDialog = MutableStateFlow<Song?>(null)
    val songForInfoDialog: StateFlow<Song?> = _songForInfoDialog.asStateFlow()

    private val _songForOptionsMenu = MutableStateFlow<Song?>(null)
    val songForOptionsMenu: StateFlow<Song?> = _songForOptionsMenu.asStateFlow()

    private var lastLoadedLyricsSongId: Long = -1L
    private var lyricsLoadJob: Job? = null

    init {
        viewModelScope.launch {
            updatesRepo.cleanupInstalledUpdateApks()
            updatesRepo.loadCachedAnnouncements()
            updatesRepo.checkAnnouncements(notifyIfNew = true)
            updatesRepo.checkForUpdates()
        }

        // CRITICAL FIX: Observe ONLY song ID changes (not 250ms positionMs emissions!)
        // Previously collectLatest cancelled the in-flight lyrics fetch every 250ms.
        viewModelScope.launch {
            playbackController.uiState
                .map { it.currentSong }
                .distinctUntilChangedBy { it?.id }
                .collect { current ->
                    lyricsLoadJob?.cancel()
                    if (current == null) {
                        lastLoadedLyricsSongId = -1L
                        _lyrics.value = LyricsData(source = LyricsSource.NONE)
                        return@collect
                    }
                    lastLoadedLyricsSongId = current.id
                    _lyrics.value = LyricsData(source = LyricsSource.NONE, isLoading = true)
                    val targetSongId = current.id
                    lyricsLoadJob = viewModelScope.launch {
                        val loaded = runCatching {
                            lyricsRepository.loadLyrics(current, forceOnlineRefresh = false)
                        }.getOrDefault(LyricsData(source = LyricsSource.NONE))
                        // Guard against stale async responses after rapid skipping
                        if (lastLoadedLyricsSongId == targetSongId) {
                            _lyrics.value = loaded
                            playbackController.updateLyricsForBestPart(targetSongId, loaded.syncedLines)
                        }
                    }
                }
        }
    }

    fun refreshLyricsFromLrcLib() {
        val current = playbackState.value.currentSong ?: return
        val targetSongId = current.id
        lyricsLoadJob?.cancel()
        lyricsLoadJob = viewModelScope.launch {
            _lyrics.value = _lyrics.value.copy(isLoading = true)
            val fetched = runCatching {
                lyricsRepository.loadLyrics(current, forceOnlineRefresh = true)
            }.getOrDefault(LyricsData(source = LyricsSource.NONE))
            if (lastLoadedLyricsSongId == targetSongId) {
                _lyrics.value = fetched
                playbackController.updateLyricsForBestPart(targetSongId, fetched.syncedLines)
            }
            playbackController.showStatusMessage(
                if (fetched.hasLyrics) {
                    when {
                        fetched.isSynced && fetched.hasWordSync -> "Word-synced lyrics loaded"
                        fetched.isSynced -> "Synced lyrics loaded"
                        else -> "Lyrics loaded"
                    }
                } else "No lyrics found"
            )
        }
    }

    /**
     * Switches the active lyrics source for the current track (or auto-selects best source when null).
     */
    fun selectLyricsSource(provider: com.nivak.player.domain.model.LyricsProvider?) {
        val current = playbackState.value.currentSong ?: return
        val targetSongId = current.id
        lyricsLoadJob?.cancel()
        lyricsLoadJob = viewModelScope.launch {
            _lyrics.value = _lyrics.value.copy(
                isLoading = true,
                providerName = provider?.displayName ?: "Auto"
            )
            val fetched = runCatching {
                lyricsRepository.loadLyricsFromProvider(current, provider)
            }.getOrDefault(LyricsData(source = LyricsSource.NONE, providerName = provider?.displayName))
            if (lastLoadedLyricsSongId == targetSongId) {
                _lyrics.value = fetched
                playbackController.updateLyricsForBestPart(targetSongId, fetched.syncedLines)
            }
            val label = provider?.displayName ?: "Best source"
            playbackController.showStatusMessage(
                if (fetched.hasLyrics) "$label lyrics loaded" else "No lyrics from $label"
            )
        }
    }

    fun setLyricsStyle(mode: com.nivak.player.domain.model.LyricsStyleMode) {
        viewModelScope.launch { settingsDataStore.setLyricsStyle(mode) }
    }

    fun setLyricsBackgroundMode(mode: com.nivak.player.domain.model.LyricsBackgroundMode) {
        viewModelScope.launch { settingsDataStore.setLyricsBackgroundMode(mode) }
    }

    fun setLyricsShareShowLogo(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setLyricsShareShowLogo(enabled) }
    }

    fun setProgressBarStyle(style: com.nivak.player.domain.model.ProgressBarStyle) {
        viewModelScope.launch { settingsDataStore.setProgressBarStyle(style) }
    }

    fun setAnimatedArtworkEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setAnimatedArtworkEnabled(enabled) }
    }

    fun setLyricsOffsetMs(offsetMs: Int) {
        viewModelScope.launch { settingsDataStore.setLyricsOffsetMs(offsetMs) }
    }

    fun setPlayerTheme(style: com.nivak.player.domain.model.PlayerThemeStyle) {
        viewModelScope.launch { settingsDataStore.setPlayerTheme(style) }
    }

    fun setAutoMixEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setAutoMixEnabled(enabled)
            val isLoopOne = playbackState.value.repeatMode == RepeatModeState.ONE
            val msg = when {
                !enabled -> "AutoMix off"
                isLoopOne -> "AutoMix on (disable Loop One to blend)"
                else -> "AutoMix on (${settings.value.autoMixStyle.defaultSeconds}s blend)"
            }
            playbackController.showStatusMessage(msg)
        }
    }

    fun updatePlaylistCover(playlistId: Long, coverUri: String?) {
        viewModelScope.launch {
            playlistRepository.updatePlaylistCover(playlistId, coverUri)
            playbackController.showStatusMessage("Playlist cover updated")
        }
    }

    fun completeOnboarding(name: String, onTriggerScan: Boolean) {
        viewModelScope.launch {
            settingsDataStore.completeOnboarding(name)
            if (onTriggerScan && settings.value.localMusicFolders.isNotEmpty()) {
                musicRepository.scanLibrary(forceFullRescan = false)
            }
        }
    }

    fun triggerLibraryScan(forceFull: Boolean = false) {
        viewModelScope.launch {
            val selected = settings.value.localMusicFolders
            if (selected.isEmpty()) {
                playbackController.showStatusMessage("Add folders in Settings > Local music first")
                return@launch
            }
            val found = musicRepository.scanLibrary(forceFull)
            playbackController.showStatusMessage("Scanned $found tracks from ${selected.size} folder${if (selected.size == 1) "" else "s"}")
        }
    }

    fun playSong(song: Song, queue: List<Song> = listOf(song)) = playbackController.playSong(song, queue)
    fun playAtIndex(index: Int) = playbackController.playAtIndex(index)
    fun playRandomSong() {
        val list = allSongs.value
        if (list.isEmpty()) {
            playbackController.showStatusMessage("No songs in library yet")
            return
        }
        playbackController.playRandomSong(list)
    }

    fun togglePlayPause() = playbackController.togglePlayPause()
    fun skipNext() = playbackController.skipNext()
    fun skipPrevious() = playbackController.skipPrevious()
    fun seekTo(posMs: Long) = playbackController.seekTo(posMs)

    fun testTransitionOnCurrentSong(
        crossfadeSec: Int,
        transitionMode: com.nivak.player.domain.model.TransitionMode,
        crossmixLength: com.nivak.player.domain.model.CrossmixLength
    ) {
        val state = playbackState.value
        val song = state.currentSong
        if (song == null) {
            playbackController.showStatusMessage("Start playing a song first")
            return
        }
        if (state.queue.size < 2) {
            playbackController.showStatusMessage("Add another song to the queue to preview transition")
            return
        }
        val duration = state.durationMs
        if (duration <= 10_000L) {
            playbackController.showStatusMessage("Track is still buffering — try again in a moment")
            return
        }
        val effectiveSec = when (transitionMode) {
            com.nivak.player.domain.model.TransitionMode.OFF -> 3
            com.nivak.player.domain.model.TransitionMode.CROSSFADE -> crossfadeSec.coerceIn(1, 12)
            com.nivak.player.domain.model.TransitionMode.AUTOMIX -> crossfadeSec.coerceIn(3, 9)
            com.nivak.player.domain.model.TransitionMode.CROSSMIX -> when (crossmixLength) {
                com.nivak.player.domain.model.CrossmixLength.SHORT -> 6
                com.nivak.player.domain.model.CrossmixLength.MEDIUM -> 9
                com.nivak.player.domain.model.CrossmixLength.LONG -> 12
                com.nivak.player.domain.model.CrossmixLength.EXTENDED -> 16
            }
        }
        val targetLeadMs = (effectiveSec * 1000L + 1800L).coerceAtMost((duration - 2500L).coerceAtLeast(3000L))
        val targetPos = (duration - targetLeadMs).coerceAtLeast(0L)
        if (!state.isPlaying) {
            playbackController.togglePlayPause()
        }
        playbackController.seekTo(targetPos)
        playbackController.showStatusMessage("Testing ${transitionMode.displayName} transition…")
    }
    fun toggleShuffle() = playbackController.toggleShuffle()
    fun cycleRepeatMode() = playbackController.cycleRepeatMode()
    fun setRepeatMode(mode: RepeatModeState) = playbackController.setRepeatMode(mode)

    fun playNext(song: Song) = playbackController.playNext(song)
    fun addToQueue(song: Song) = playbackController.addToQueue(song)
    fun startRadioForSong(song: Song) = playbackController.startRadioForSong(song)

    fun playNextList(songs: List<Song>, label: String) {
        if (songs.isEmpty()) {
            playbackController.showStatusMessage("No playable tracks in $label")
            return
        }
        val current = playbackState.value.currentSong
        if (current == null) {
            playbackController.playSong(songs.first(), songs, isCollection = true)
        } else {
            songs.asReversed().forEach { playbackController.playNext(it) }
            playbackController.showStatusMessage("Playing $label next")
        }
    }

    fun addListToQueue(songs: List<Song>, label: String) {
        if (songs.isEmpty()) {
            playbackController.showStatusMessage("No playable tracks in $label")
            return
        }
        val current = playbackState.value.currentSong
        if (current == null) {
            playbackController.playSong(songs.first(), songs, isCollection = true)
        } else {
            songs.forEach { playbackController.addToQueue(it) }
            playbackController.showStatusMessage("Added $label to queue")
        }
    }
    fun moveQueueItem(from: Int, to: Int) = playbackController.moveQueueItem(from, to)
    fun removeQueueItem(index: Int) = playbackController.removeQueueItem(index)
    fun clearQueueExceptCurrent() = playbackController.clearQueueExceptCurrent()

    fun startSleepTimerMinutes(minutes: Int) = playbackController.startSleepTimerMinutes(minutes)
    fun startSleepTimerMillis(ms: Long) = playbackController.startSleepTimerMillis(ms)
    fun setSleepTimerEndOfTrack() = playbackController.setSleepTimerEndOfTrack()
    fun cancelSleepTimer() = playbackController.cancelSleepTimer()

    fun toggleLike(songId: Long) = playbackController.toggleLikeSong(songId)

    fun revertCurrentToOriginalStream(song: Song) = playbackController.revertCurrentStreamToOriginal(song)
    fun revertToOriginalThumbnail(song: Song) = playbackController.revertToOriginalThumbnail(song)
    fun restoreAnimatedCanvas(song: Song) = playbackController.restoreAnimatedCanvas(song)
    fun shareSongAsYtMusicLink(song: Song) = playbackController.shareSongAsYtMusicLink(song)

    fun selectAudioOutputDevice(deviceId: Int?) = playbackController.selectAudioOutputDevice(deviceId)
    fun getEqualizerPresetNames(): List<String> = playbackController.getEqualizerInfo().presetNames

    fun togglePin(songId: Long) {
        viewModelScope.launch {
            val nowPinned = musicRepository.togglePin(songId)
            playbackController.showStatusMessage(if (nowPinned) "Pinned to Speed Dial" else "Unpinned from Speed Dial")
        }
    }

    val syncedYtBrowseIds: StateFlow<Set<String>> = playlistSyncManager.links
        .map { map -> map.values.map { it.ytPlaylistId.removePrefix("VL") }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val syncedLocalPlaylistIds: StateFlow<Set<Long>> = playlistSyncManager.links
        .map { map -> map.keys.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    fun openAddToPlaylistSheet(song: Song) {
        _songForPlaylistSheet.value = song
    }

    fun dismissAddToPlaylistSheet() {
        _songForPlaylistSheet.value = null
    }

    fun addSongToPlaylist(playlistId: Long, songId: Long) {
        viewModelScope.launch {
            val candidate = _songForPlaylistSheet.value?.takeIf { it.id == songId }
                ?: playbackState.value.currentSong?.takeIf { it.id == songId }
                ?: musicRepository.getSongById(songId)
            if (candidate != null && songId < 0L) {
                musicRepository.upsertOnlineSong(candidate)
            }
            playlistRepository.addSongToPlaylist(playlistId, songId)
            onlineLibraryStore.recordPlaylistUpdated("local:$playlistId")
            playlistSyncManager.linkedYtPlaylistId(playlistId)?.let { ytId ->
                val clean = ytId.removePrefix("VL")
                onlineLibraryStore.recordPlaylistUpdated("yt:VL$clean")
                onlineLibraryStore.recordPlaylistUpdated("yt:$clean")
            }
            candidate?.let { playlistSyncManager.enqueueAddSong(playlistId, it) }
            playbackController.showStatusMessage("Added to playlist")
        }
    }

    fun addSongToYtPlaylist(ytPlaylist: YtMusicItem, song: Song) {
        val bid = (ytPlaylist.browseId ?: ytPlaylist.id).trim()
        if (bid.isBlank()) return
        playlistSyncManager.enqueueAddSong(-1L, song, directYtPlaylistId = bid)
        onlineLibraryStore.recordPlaylistUpdated("yt:$bid")
        onlineLibraryStore.recordPlaylistUpdated("yt:${bid.removePrefix("VL")}")
        playbackController.showStatusMessage("Added to ${ytPlaylist.title}")
    }

    fun createPlaylistAndAddSong(
        name: String,
        coverUri: String?,
        songId: Long?,
        syncWithYtMusic: Boolean = true,
        privacy: YtPlaylistPrivacy = YtPlaylistPrivacy.PRIVATE,
        onYtSyncedCreated: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val id = playlistRepository.createPlaylist(name, coverUri)
            val candidate = if (songId != null) {
                _songForPlaylistSheet.value?.takeIf { it.id == songId }
                    ?: playbackState.value.currentSong?.takeIf { it.id == songId }
                    ?: musicRepository.getSongById(songId)
            } else null

            if (syncWithYtMusic) {
                val createdYtId = playlistSyncManager.createSyncedRemotePlaylist(id, name, privacy)
                if (createdYtId != null) {
                    val clean = createdYtId.removePrefix("VL")
                    onlineLibraryStore.recordPlaylistUpdated("yt:VL$clean")
                    onlineLibraryStore.recordPlaylistUpdated("yt:$clean")
                    onYtSyncedCreated()
                }
            }

            onlineLibraryStore.recordPlaylistUpdated("local:$id")
            if (songId != null) {
                if (candidate != null && songId < 0L) {
                    musicRepository.upsertOnlineSong(candidate)
                }
                playlistRepository.addSongToPlaylist(id, songId)
                candidate?.let { playlistSyncManager.enqueueAddSong(id, it) }
            }
            playbackController.showStatusMessage("Created \"$name\"")
        }
    }

    fun openSongOptionsMenu(song: Song) {
        _songForOptionsMenu.value = song
    }

    fun dismissSongOptionsMenu() {
        _songForOptionsMenu.value = null
    }

    fun openSongInfo(song: Song) {
        _songForInfoDialog.value = song
    }

    fun dismissSongInfo() {
        _songForInfoDialog.value = null
    }

    fun importLrcForCurrentSong(uri: Uri) {
        val current = playbackState.value.currentSong ?: return
        viewModelScope.launch {
            val imported = lyricsRepository.importLrcFile(current.id, uri)
            if (imported.hasLyrics) {
                _lyrics.value = imported
                playbackController.showStatusMessage("Imported lyrics")
            } else {
                playbackController.showStatusMessage("Could not read lyrics file")
            }
        }
    }

    fun removeSongAfterSystemDelete(songId: Long) {
        viewModelScope.launch {
            playbackController.onSongDeleted(songId)
            musicRepository.removeSongRecord(songId)
            playbackController.showStatusMessage("Song deleted")
        }
    }

    fun deleteSongLegacy(song: Song) {
        viewModelScope.launch {
            val ok = musicRepository.deleteSongFromDeviceLegacy(song)
            if (ok) {
                playbackController.onSongDeleted(song.id)
                playbackController.showStatusMessage("Deleted \"${song.title}\"")
            } else {
                playbackController.showStatusMessage("Unable to delete file")
            }
        }
    }

    fun showMessage(msg: String) = playbackController.showStatusMessage(msg)
    fun clearMessage() = playbackController.clearStatusMessage()

    fun setListenTogetherProfile(displayName: String, avatar: String) {
        listenTogetherManager.setProfile(displayName, avatar)
        socialManager.updateSelfProfile(displayName, avatar)
    }
    fun createListenTogetherRoom(displayName: String?, avatar: String? = null, roomName: String? = null) =
        listenTogetherManager.createRoom(displayName, avatar, roomName)
    fun joinListenTogetherRoom(code: String, displayName: String?, avatar: String? = null) =
        listenTogetherManager.joinRoom(code, displayName, avatar)
    fun sendListenTogetherMessage(
        text: String,
        mentions: List<RoomMember> = emptyList(),
        replyTo: RoomMessage? = null
    ) = listenTogetherManager.sendMessage(text, mentions, replyTo = replyTo)
    fun selectListenTogetherRoomTab(tab: ListenTogetherRoomTab) =
        listenTogetherManager.selectRoomTab(tab)
    fun setListenTogetherScreenVisible(visible: Boolean) =
        listenTogetherManager.setScreenVisible(visible)
    suspend fun searchListenTogetherRecommendSongs(query: String): List<ListenTrack> =
        listenTogetherManager.searchTracksForRecommendation(query)
    fun suggestTrackDirectlyToRoom(track: ListenTrack, note: String = "") =
        listenTogetherManager.suggestTrackDirectly(track, noteText = note)
    fun acceptListenTogetherChatTrack(track: ListenTrack, playNow: Boolean) =
        listenTogetherManager.acceptChatTrack(track, playNow)
    fun rejoinListenTogetherRoom() = listenTogetherManager.tryReconnectSavedRoom()
    fun cancelListenTogetherApprovalWait() = listenTogetherManager.cancelWaitingApproval()
    fun leaveListenTogetherRoom() = listenTogetherManager.leaveRoom()
    fun toggleListenTogetherSyncStart(enabled: Boolean) = listenTogetherManager.toggleSyncStart(enabled)
    fun toggleListenTogetherRequireApproval(enabled: Boolean) = listenTogetherManager.toggleRequireApproval(enabled)
    fun startListenTogetherWithoutWaiting() = listenTogetherManager.startWithoutWaitingMembers()
    fun approveListenTogetherJoinRequest(uid: String) = listenTogetherManager.approveJoinRequest(uid)
    fun rejectListenTogetherJoinRequest(uid: String) = listenTogetherManager.rejectJoinRequest(uid)
    fun kickListenTogetherMember(uid: String) = listenTogetherManager.kickMember(uid)
    fun blockListenTogetherMember(uid: String) = listenTogetherManager.blockMember(uid)
    fun transferListenTogetherHost(uid: String) = listenTogetherManager.transferHost(uid)
    fun acceptListenTogetherSuggestion(sug: TrackSuggestion, playNow: Boolean) =
        listenTogetherManager.acceptSuggestion(sug, playNow)
    fun declineListenTogetherSuggestion(id: String) = listenTogetherManager.declineSuggestion(id)
    fun toggleListenTogetherGuestLocalPause() = listenTogetherManager.toggleGuestLocalPause()
    fun resyncListenTogetherGuest() = listenTogetherManager.resyncGuestNow()
    fun setListenTogetherBluetoothOffsetMs(offsetMs: Int) = listenTogetherManager.setBluetoothOffsetMs(offsetMs)
    fun clearListenTogetherMessage() = listenTogetherManager.clearBannerAndError()
    fun suggestSongToListenTogether(song: Song, explicitVideoId: String? = null) =
        listenTogetherManager.suggestSong(song, explicitVideoId)
    fun inviteFriendToListenTogetherRoom(friend: SocialUserProfile) =
        listenTogetherManager.inviteFriendToRoom(friend)
    fun joinListenTogetherFromInvite(invite: RoomInviteRecord) =
        listenTogetherManager.joinFromInvite(invite)
    fun dismissListenTogetherInvite(inviteId: String) =
        socialManager.clearRoomInvite(inviteId)

    // ── Listening Stats & Replay ───────────────────────────────────────────────
    private var pausedMainForReplayStory = false

    fun setStatsTimeRange(range: StatsTimeRange) {
        _statsTimeRange.value = range
    }

    fun onReplayStoryOpened() {
        pausedMainForReplayStory = playbackController.pauseForOverlay()
    }

    fun playReplayStoryTrack(
        current: com.nivak.player.data.stats.TopStatSong?,
        preloadNext: com.nivak.player.data.stats.TopStatSong?
    ) {
        replayStoryAudioPlayer.playSlideTrack(current, preloadNext)
    }

    fun setReplayStoryPaused(paused: Boolean) {
        replayStoryAudioPlayer.setPaused(paused)
    }

    fun setReplayStoryMuted(muted: Boolean) {
        replayStoryAudioPlayer.setMuted(muted)
    }

    fun onReplayStoryClosed() {
        replayStoryAudioPlayer.stopAndRelease()
        if (pausedMainForReplayStory) {
            pausedMainForReplayStory = false
            playbackController.resumeAfterOverlay()
        }
    }

    suspend fun saveReplayImageToGallery(summary: ListeningStatsSummary, accentColorInt: Int): Result<Uri> =
        listeningStatsRepository.saveReplayCardToGallery(summary, accentColorInt)

    suspend fun renderReplayShareUri(summary: ListeningStatsSummary, accentColorInt: Int): Result<Uri> =
        listeningStatsRepository.renderReplayShareUri(summary, accentColorInt)

    // ── Friends & Social Presence ──────────────────────────────────────────────
    fun searchFriendById(rawId: String) = socialManager.searchUserByFriendId(rawId)
    fun clearFriendSearch() = socialManager.clearSearch()
    fun sendFriendRequest(targetId: String, targetUser: SocialUserProfile? = null) =
        socialManager.sendFriendRequest(targetId, targetUser)
    fun selectFriendsTab(tab: SocialFriendsTab) = socialManager.selectFriendsTab(tab)
    fun acceptFriendRequest(request: FriendRequestRecord) = socialManager.acceptFriendRequest(request)
    fun declineFriendRequest(fromId: String) = socialManager.declineFriendRequest(fromId)
    fun cancelOutgoingFriendRequest(targetId: String) = socialManager.cancelOutgoingFriendRequest(targetId)
    suspend fun lookupChatSenderProfile(
        friendId: String,
        ownerUid: String,
        fallbackName: String,
        fallbackAvatar: String
    ): SocialUserProfile? = socialManager.lookupProfileByFriendIdOrUid(friendId, ownerUid, fallbackName, fallbackAvatar)
    fun removeFriend(friendId: String) = socialManager.removeFriend(friendId)
    fun setSocialStatusMode(status: FriendPresenceStatus) = socialManager.setStatusMode(status)
    fun updateSocialProfile(displayName: String, avatar: String) {
        socialManager.updateSelfProfile(displayName, avatar)
        listenTogetherManager.setProfile(displayName, avatar)
    }
    fun clearSocialBanner() = socialManager.clearBannerAndError()

    fun playFriendTrack(np: FriendNowPlaying) {
        if (np.videoId.length == 11) {
            val ytItem = YtMusicItem(
                id = np.videoId,
                title = np.title,
                subtitle = np.artist,
                artist = np.artist,
                album = np.album,
                artworkUrl = np.artworkUrl,
                kind = YtMusicItemKind.SONG
            )
            val id = -(kotlin.math.abs(("yt:${np.videoId}").hashCode().toLong()).coerceAtLeast(1000L))
            val song = Song(
                id = id,
                title = np.title,
                artist = np.artist.ifBlank { "Unknown Artist" },
                album = np.album.ifBlank { "YouTube Music" },
                albumArtist = np.artist,
                albumId = id,
                genre = "",
                year = 0,
                trackNumber = 0,
                durationMs = 0L,
                contentUri = SourceManager.lazyStreamUri(np.videoId),
                artworkUri = np.artworkUrl,
                filePath = "ytmusic://${np.videoId}",
                folderPath = "ytmusic://${np.videoId}",
                folderName = "Friends",
                fileSizeBytes = 0L,
                dateAddedSec = System.currentTimeMillis() / 1000L,
                codec = "OPUS",
                bitrateKbps = 128,
                sampleRateHz = 48000,
                bitDepth = 16,
                isLossless = false
            )
            playbackController.playOnlineSongWithRadio(song, ytItem)
            return
        }
        viewModelScope.launch {
            val resp = runCatching {
                ytMusicClient.search("${np.title} ${np.artist}", filter = OnlineSearchFilter.SONGS, hideVideoSongs = true)
            }.getOrNull()
            val hit = resp?.topResult?.takeIf { it.id.length == 11 }
                ?: resp?.songs?.firstOrNull { it.id.length == 11 }
            if (hit != null) {
                val id = -(kotlin.math.abs(("yt:${hit.id}").hashCode().toLong()).coerceAtLeast(1000L))
                val song = Song(
                    id = id,
                    title = hit.title,
                    artist = hit.artist.ifBlank { np.artist },
                    album = hit.album.ifBlank { np.album },
                    albumArtist = hit.artist.ifBlank { np.artist },
                    albumId = id,
                    genre = "",
                    year = 0,
                    trackNumber = 0,
                    durationMs = hit.durationSec * 1000L,
                    contentUri = hit.artworkUrl?.let { SourceManager.lazyStreamUri(hit.id) } ?: SourceManager.lazyStreamUri(hit.id),
                    artworkUri = hit.artworkUrl ?: np.artworkUrl,
                    filePath = "ytmusic://${hit.id}",
                    folderPath = "ytmusic://${hit.id}",
                    folderName = "Friends",
                    fileSizeBytes = 0L,
                    dateAddedSec = System.currentTimeMillis() / 1000L,
                    codec = "OPUS",
                    bitrateKbps = 128,
                    sampleRateHz = 48000,
                    bitDepth = 16,
                    isLossless = false
                )
                playbackController.playOnlineSongWithRadio(song, hit)
            } else {
                playbackController.showStatusMessage("Could not find stream for \"${np.title}\"")
            }
        }
    }

    override fun onCleared() {
        replayStoryAudioPlayer.stopAndRelease()
        super.onCleared()
    }
}
