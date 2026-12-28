package com.nivak.player.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nivak.player.data.canvas.SpotifyCanvasAuthUiState
import com.nivak.player.data.canvas.SpotifyCanvasRepository
import com.nivak.player.data.updates.AnnouncementsUiState
import com.nivak.player.data.updates.UpdateUiState
import com.nivak.player.data.updates.UpdatesAndAnnouncementsRepository
import com.nivak.player.data.preferences.SettingsDataStore
import com.nivak.player.data.repository.LyricsRepository
import com.nivak.player.data.repository.MusicRepository
import com.nivak.player.data.repository.OnlineLibraryStore
import com.nivak.player.data.repository.PlaylistRepository
import com.nivak.player.data.repository.PlaylistSyncManager
import com.nivak.player.data.spotify.YtPlaylistPrivacy
import com.nivak.player.data.ytmusic.YtMusicItem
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    private val settingsDataStore: SettingsDataStore,
    private val musicRepository: MusicRepository,
    private val playlistRepository: PlaylistRepository,
    private val lyricsRepository: LyricsRepository,
    private val playbackController: PlaybackController,
    private val playlistSyncManager: PlaylistSyncManager,
    private val onlineLibraryStore: OnlineLibraryStore,
    spotifyCanvasRepository: SpotifyCanvasRepository,
    private val updatesRepo: UpdatesAndAnnouncementsRepository
) : ViewModel() {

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
            if (onTriggerScan) {
                musicRepository.scanLibrary(forceFullRescan = false)
            }
        }
    }

    fun triggerLibraryScan(forceFull: Boolean = false) {
        viewModelScope.launch {
            val found = musicRepository.scanLibrary(forceFull)
            playbackController.showStatusMessage("Scanned $found tracks")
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
}
