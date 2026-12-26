package com.nivak.player.data.repository

import com.nivak.player.data.local.dao.SearchDao
import com.nivak.player.data.local.entity.RecentSearchEntity
import com.nivak.player.domain.model.Album
import com.nivak.player.domain.model.Artist
import com.nivak.player.domain.model.Playlist
import com.nivak.player.domain.model.SearchResult
import com.nivak.player.domain.model.Song
import com.nivak.player.domain.search.FuzzySearchEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SearchRepository @Inject constructor(
    private val searchDao: SearchDao
) {
    private val songEngine = FuzzySearchEngine<Song>(
        idSelector = { it.id },
        primaryTextSelector = { it.title },
        secondaryTextSelector = { it.artist },
        extraTextSelector = { "${it.album} ${it.genre}" }
    )

    private val artistEngine = FuzzySearchEngine<Artist>(
        idSelector = { it.name.hashCode().toLong() },
        primaryTextSelector = { it.name }
    )

    private val albumEngine = FuzzySearchEngine<Album>(
        idSelector = { it.key.hashCode().toLong() },
        primaryTextSelector = { it.title },
        secondaryTextSelector = { it.artist }
    )

    private val playlistEngine = FuzzySearchEngine<Playlist>(
        idSelector = { it.id },
        primaryTextSelector = { it.name }
    )

    val recentSearches: Flow<List<String>> = searchDao.observeRecentSearches().map { list ->
        list.map { it.query }
    }

    suspend fun updateIndexes(
        songs: List<Song>,
        artists: List<Artist>,
        albums: List<Album>,
        playlists: List<Playlist>
    ) = withContext(Dispatchers.Default) {
        songEngine.buildIndex(songs)
        artistEngine.buildIndex(artists)
        albumEngine.buildIndex(albums)
        playlistEngine.buildIndex(playlists)
    }

    suspend fun search(query: String): SearchResult = withContext(Dispatchers.Default) {
        if (query.isBlank()) return@withContext SearchResult()
        SearchResult(
            songs = songEngine.search(query, limit = 60),
            artists = artistEngine.search(query, limit = 20),
            albums = albumEngine.search(query, limit = 20),
            playlists = playlistEngine.search(query, limit = 15)
        )
    }

    suspend fun saveRecentSearch(query: String) {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return
        searchDao.upsertUniqueRecentSearch(RecentSearchEntity(query = cleaned, timestamp = System.currentTimeMillis()))
    }

    suspend fun deleteRecentSearch(query: String) {
        searchDao.deleteRecentSearch(query)
    }

    suspend fun clearAllRecentSearches() {
        searchDao.clearAllRecentSearches()
    }
}
