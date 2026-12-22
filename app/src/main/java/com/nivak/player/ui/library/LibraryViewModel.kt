package com.nivak.player.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nivak.player.data.preferences.SettingsDataStore
import com.nivak.player.data.repository.MusicRepository
import com.nivak.player.data.repository.PlaylistRepository
import com.nivak.player.data.streaming.TelegramPlaylistStore
import com.nivak.player.domain.model.Album
import com.nivak.player.domain.model.Artist
import com.nivak.player.domain.model.ArtistGrouping
import com.nivak.player.domain.model.FolderItem
import com.nivak.player.domain.model.LibraryFilter
import com.nivak.player.domain.model.LibrarySort
import com.nivak.player.domain.model.Playlist
import com.nivak.player.domain.model.Song
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val musicRepository: MusicRepository,
    private val playlistRepository: PlaylistRepository,
    private val settingsDataStore: SettingsDataStore,
    private val telegramPlaylistStore: TelegramPlaylistStore
) : ViewModel() {

    private val _selectedFilter = MutableStateFlow(LibraryFilter.PLAYLISTS)
    val selectedFilter: StateFlow<LibraryFilter> = _selectedFilter.asStateFlow()

    init {
        viewModelScope.launch {
            settingsDataStore.settings
                .map { it.defaultLibraryTab }
                .distinctUntilChanged()
                .collect { defaultTab ->
                    _selectedFilter.value = defaultTab
                }
        }
    }

    private val _selectedSort = MutableStateFlow(LibrarySort.RECENT)
    val selectedSort: StateFlow<LibrarySort> = _selectedSort.asStateFlow()

    val likedSongs: StateFlow<List<Song>> = musicRepository.likedSongs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteSongs: StateFlow<List<Song>> = musicRepository.favoriteSongs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<Playlist>> = combine(
        playlistRepository.playlists,
        telegramPlaylistStore.playlistsFlow,
        _selectedSort
    ) { localList, tgList, sort ->
        val merged = (localList + tgList).distinctBy { it.id }
        when (sort) {
            LibrarySort.RECENT -> merged.sortedByDescending { it.createdAt }
            LibrarySort.ALPHABETICAL -> merged.sortedBy { it.name.lowercase() }
            LibrarySort.MOST_PLAYED -> merged.sortedByDescending { it.totalPlays }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val albums: StateFlow<List<Album>> = combine(
        musicRepository.albums,
        _selectedSort
    ) { list, sort ->
        when (sort) {
            LibrarySort.RECENT -> list.sortedByDescending { it.latestAddedSec }
            LibrarySort.ALPHABETICAL -> list.sortedBy { it.title.lowercase() }
            LibrarySort.MOST_PLAYED -> list.sortedByDescending { it.totalPlays }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val artists: StateFlow<List<Artist>> = combine(
        musicRepository.artists,
        _selectedSort
    ) { list, sort ->
        when (sort) {
            LibrarySort.RECENT -> list.sortedByDescending { it.latestAddedSec }
            LibrarySort.ALPHABETICAL -> list.sortedBy { it.name.lowercase() }
            LibrarySort.MOST_PLAYED -> list.sortedByDescending { it.totalPlays }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val folders: StateFlow<List<FolderItem>> = combine(
        musicRepository.allFolders,
        _selectedSort
    ) { list, sort ->
        val active = list.filter { !it.isExcluded }
        when (sort) {
            LibrarySort.RECENT -> active.sortedByDescending { it.songCount }
            LibrarySort.ALPHABETICAL -> active.sortedBy { it.name.lowercase() }
            LibrarySort.MOST_PLAYED -> active.sortedByDescending { it.totalPlays }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allFolders: StateFlow<List<FolderItem>> = combine(
        musicRepository.allFolders,
        _selectedSort
    ) { list, sort ->
        val sorted = when (sort) {
            LibrarySort.RECENT -> list.sortedByDescending { it.songCount }
            LibrarySort.ALPHABETICAL -> list.sortedBy { it.name.lowercase() }
            LibrarySort.MOST_PLAYED -> list.sortedByDescending { it.totalPlays }
        }
        sorted.sortedBy { it.isExcluded }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isScanning: StateFlow<Boolean> = musicRepository.scanProgress
        .map { it.isScanning }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val allSongs: StateFlow<List<Song>> = musicRepository.allSongs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun selectFilter(filter: LibraryFilter) {
        _selectedFilter.value = filter
    }

    fun selectSort(sort: LibrarySort) {
        _selectedSort.value = sort
    }

    fun createPlaylist(name: String, coverUri: String?) {
        viewModelScope.launch {
            playlistRepository.createPlaylist(name, coverUri)
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            if (telegramPlaylistStore.isTelegramPlaylist(playlistId)) {
                telegramPlaylistStore.removePlaylist(playlistId)
            } else {
                playlistRepository.deletePlaylist(playlistId)
            }
        }
    }

    fun removeSongFromPlaylist(playlistId: Long, songId: Long) {
        viewModelScope.launch {
            if (!telegramPlaylistStore.isTelegramPlaylist(playlistId)) {
                playlistRepository.removeSongFromPlaylist(playlistId, songId)
            }
        }
    }

    fun songsForPlaylist(playlistId: Long): Flow<List<Song>> =
        if (telegramPlaylistStore.isTelegramPlaylist(playlistId)) {
            telegramPlaylistStore.observeSongsForPlaylist(playlistId)
        } else {
            playlistRepository.observeSongsInPlaylist(playlistId)
        }

    fun observePlaylist(playlistId: Long): Flow<Playlist?> =
        if (telegramPlaylistStore.isTelegramPlaylist(playlistId)) {
            telegramPlaylistStore.observePlaylist(playlistId)
        } else {
            playlistRepository.observePlaylist(playlistId)
        }
    fun updatePlaylistCover(playlistId: Long, coverUri: String?) {
        viewModelScope.launch {
            playlistRepository.updatePlaylistCover(playlistId, coverUri)
        }
    }
    fun toggleFolderExclusion(folderPath: String, exclude: Boolean) {
        viewModelScope.launch {
            settingsDataStore.toggleExcludedFolder(folderPath, exclude)
        }
    }

    fun rescanLibrary() {
        viewModelScope.launch {
            musicRepository.scanLibrary(forceFullRescan = false)
        }
    }

    fun songsForAlbum(albumKey: String): Flow<List<Song>> = musicRepository.allSongs.map { list ->
        ArtistGrouping.songsForAlbum(list, albumKey).sortedBy { it.trackNumber }
    }
    fun songsForArtist(artistName: String): Flow<List<Song>> = musicRepository.allSongs.map { list ->
        ArtistGrouping.songsForArtist(list, artistName).sortedByDescending { it.playCount }
    }
    fun songsForFolder(folderPath: String): Flow<List<Song>> = musicRepository.allSongs.map { list ->
        list.filter { it.folderPath == folderPath }.sortedBy { it.title.lowercase() }
    }
}
