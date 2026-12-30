package com.nivak.player.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nivak.player.data.repository.MusicRepository
import com.nivak.player.data.repository.PlaylistRepository
import com.nivak.player.domain.model.Album
import com.nivak.player.domain.model.Artist
import com.nivak.player.domain.model.Mix
import com.nivak.player.domain.model.Playlist
import com.nivak.player.domain.model.Song
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    musicRepository: MusicRepository,
    playlistRepository: PlaylistRepository
) : ViewModel() {

    val allSongs: StateFlow<List<Song>> = musicRepository.allSongs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<Playlist>> = playlistRepository.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val speedDial: StateFlow<List<Song>> = musicRepository.speedDialSongs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val topPicks: StateFlow<List<Song>> = musicRepository.topPicksSongs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mixes: StateFlow<List<Mix>> = musicRepository.mixes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteArtists: StateFlow<List<Artist>> = musicRepository.artists
        .map { artists ->
            artists
                .filter { !it.name.equals("Unknown Artist", ignoreCase = true) }
                .sortedWith(compareByDescending<Artist> { it.totalPlays }.thenByDescending { it.songCount })
                .take(15)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentlyPlayed: StateFlow<List<Song>> = musicRepository.recentlyPlayed
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentlyAdded: StateFlow<List<Song>> = musicRepository.recentlyAdded
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val topAlbums: StateFlow<List<Album>> = musicRepository.albums
        .map { albums ->
            albums
                .sortedWith(compareByDescending<Album> { it.totalPlays }.thenByDescending { it.latestAddedSec })
                .take(10)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
}
