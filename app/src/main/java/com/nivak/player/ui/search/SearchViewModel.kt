package com.nivak.player.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nivak.player.data.repository.MusicRepository
import com.nivak.player.data.repository.PlaylistRepository
import com.nivak.player.data.repository.RecentSearchUiItem
import com.nivak.player.data.repository.SearchRepository
import com.nivak.player.domain.model.SearchResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(FlowPreview::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    musicRepository: MusicRepository,
    playlistRepository: PlaylistRepository,
    private val searchRepository: SearchRepository
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _results = MutableStateFlow(SearchResult())
    val results: StateFlow<SearchResult> = _results.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    val recentSearches: StateFlow<List<String>> = searchRepository.recentSearches
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentSearchItems: StateFlow<List<RecentSearchUiItem>> = searchRepository.recentSearchItems
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        // Keep the in-memory fuzzy index fresh whenever library data changes
        viewModelScope.launch {
            combine(
                musicRepository.allSongs,
                musicRepository.artists,
                musicRepository.albums,
                playlistRepository.playlists
            ) { songs, artists, albums, playlists ->
                IndexSnapshot(songs, artists, albums, playlists)
            }.collect { snap ->
                searchRepository.updateIndexes(snap.songs, snap.artists, snap.albums, snap.playlists)
                if (_query.value.isNotBlank()) {
                    _results.value = searchRepository.search(_query.value)
                }
            }
        }

        // Instant debounced fuzzy search
        viewModelScope.launch {
            _query
                .debounce(160)
                .distinctUntilChanged()
                .collect { q ->
                    if (q.isBlank()) {
                        _results.value = SearchResult()
                        _isSearching.value = false
                    } else {
                        _isSearching.value = true
                        _results.value = searchRepository.search(q)
                        _isSearching.value = false
                    }
                }
        }
    }

    fun onQueryChange(newQuery: String) {
        _query.value = newQuery
    }

    fun submitQuery(q: String = _query.value) {
        _query.value = q
        viewModelScope.launch {
            searchRepository.saveRecentSearch(q)
        }
    }

    fun submitQueryWithMeta(
        query: String,
        title: String,
        subtitle: String?,
        artworkUrl: String?,
        isArtist: Boolean = false
    ) {
        val effectiveQuery = query.trim().ifBlank { title.trim() }
        if (effectiveQuery.isNotBlank()) {
            viewModelScope.launch {
                searchRepository.saveRecentSearch(
                    query = effectiveQuery,
                    title = title,
                    subtitle = subtitle,
                    artworkUrl = artworkUrl,
                    isArtist = isArtist
                )
            }
        }
    }

    fun deleteRecent(q: String) {
        viewModelScope.launch { searchRepository.deleteRecentSearch(q) }
    }

    fun clearRecent() {
        viewModelScope.launch { searchRepository.clearAllRecentSearches() }
    }

    private data class IndexSnapshot(
        val songs: List<com.nivak.player.domain.model.Song>,
        val artists: List<com.nivak.player.domain.model.Artist>,
        val albums: List<com.nivak.player.domain.model.Album>,
        val playlists: List<com.nivak.player.domain.model.Playlist>
    )
}
