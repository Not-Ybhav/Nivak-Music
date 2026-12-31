package com.nivak.player.data.repository

import android.content.Context
import androidx.compose.runtime.Immutable
import com.nivak.player.data.local.dao.SearchDao
import com.nivak.player.data.local.entity.RecentSearchEntity
import com.nivak.player.domain.model.Album
import com.nivak.player.domain.model.Artist
import com.nivak.player.domain.model.Playlist
import com.nivak.player.domain.model.SearchResult
import com.nivak.player.domain.model.Song
import com.nivak.player.domain.search.FuzzySearchEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Immutable
data class RecentSearchUiItem(
    val query: String,
    val title: String = query,
    val subtitle: String? = null,
    val artworkUrl: String? = null,
    val isArtist: Boolean = false
)

@Singleton
class SearchRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val searchDao: SearchDao
) {
    private val metaPrefs = context.getSharedPreferences("nivak_recent_search_meta", Context.MODE_PRIVATE)
    private val metaRevision = MutableStateFlow(0)
    @Volatile private var cachedSongs: List<Song> = emptyList()
    @Volatile private var cachedArtists: List<Artist> = emptyList()
    @Volatile private var cachedAlbums: List<Album> = emptyList()
    @Volatile private var cachedPlaylists: List<Playlist> = emptyList()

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

    val recentSearchItems: Flow<List<RecentSearchUiItem>> = combine(
        searchDao.observeRecentSearches(),
        metaRevision
    ) { list, _ ->
        list.map { row -> resolveMetaForQuery(row.query) }
    }

    private fun resolveMetaForQuery(query: String): RecentSearchUiItem {
        val key = query.trim().lowercase()
        val rawJson = metaPrefs.getString(key, null)
        if (!rawJson.isNullOrBlank()) {
            val parsed = runCatching {
                val obj = JSONObject(rawJson)
                RecentSearchUiItem(
                    query = query,
                    title = obj.optString("title", query).ifBlank { query },
                    subtitle = obj.optString("subtitle", "").ifBlank { null },
                    artworkUrl = obj.optString("artworkUrl", "").ifBlank { null },
                    isArtist = obj.optBoolean("isArtist", false)
                )
            }.getOrNull()
            if (parsed != null && (!parsed.artworkUrl.isNullOrBlank() || !parsed.subtitle.isNullOrBlank())) {
                return parsed
            }
        }
        // Fallback enrichment against indexed library songs/artists/albums/playlists
        cachedArtists.firstOrNull { it.name.equals(key, ignoreCase = true) }?.let { art ->
            return RecentSearchUiItem(
                query = query,
                title = art.name,
                subtitle = if (art.songCount > 0) "${art.songCount} songs • Artist" else "Artist",
                artworkUrl = art.artworkUri,
                isArtist = true
            )
        }
        cachedSongs.firstOrNull { it.title.equals(key, ignoreCase = true) || "${it.title} ${it.artist}".equals(key, ignoreCase = true) }?.let { s ->
            return RecentSearchUiItem(
                query = query,
                title = s.title,
                subtitle = s.artist,
                artworkUrl = s.artworkUri,
                isArtist = false
            )
        }
        cachedAlbums.firstOrNull { it.title.equals(key, ignoreCase = true) }?.let { alb ->
            return RecentSearchUiItem(
                query = query,
                title = alb.title,
                subtitle = "Album • ${alb.artist}",
                artworkUrl = alb.artworkUri,
                isArtist = false
            )
        }
        cachedPlaylists.firstOrNull { it.name.equals(key, ignoreCase = true) }?.let { pl ->
            return RecentSearchUiItem(
                query = query,
                title = pl.name,
                subtitle = "Playlist • ${pl.songCount} songs",
                artworkUrl = pl.coverUri ?: pl.fallbackArtworkUri,
                isArtist = false
            )
        }
        return RecentSearchUiItem(query = query)
    }

    suspend fun updateIndexes(
        songs: List<Song>,
        artists: List<Artist>,
        albums: List<Album>,
        playlists: List<Playlist>
    ) = withContext(Dispatchers.Default) {
        cachedSongs = songs
        cachedArtists = artists
        cachedAlbums = albums
        cachedPlaylists = playlists
        songEngine.buildIndex(songs)
        artistEngine.buildIndex(artists)
        albumEngine.buildIndex(albums)
        playlistEngine.buildIndex(playlists)
        metaRevision.value = metaRevision.value + 1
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

    suspend fun saveRecentSearch(
        query: String,
        title: String? = null,
        subtitle: String? = null,
        artworkUrl: String? = null,
        isArtist: Boolean = false
    ) {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return
        val key = cleaned.lowercase()
        if (!title.isNullOrBlank() || !subtitle.isNullOrBlank() || !artworkUrl.isNullOrBlank() || isArtist) {
            val obj = JSONObject().apply {
                put("title", title?.trim()?.ifBlank { cleaned } ?: cleaned)
                put("subtitle", subtitle?.trim().orEmpty())
                put("artworkUrl", artworkUrl?.trim().orEmpty())
                put("isArtist", isArtist)
            }
            metaPrefs.edit().putString(key, obj.toString()).apply()
            metaRevision.value = metaRevision.value + 1
        }
        searchDao.upsertUniqueRecentSearch(RecentSearchEntity(query = cleaned, timestamp = System.currentTimeMillis()))
    }

    suspend fun deleteRecentSearch(query: String) {
        metaPrefs.edit().remove(query.trim().lowercase()).apply()
        metaRevision.value = metaRevision.value + 1
        searchDao.deleteRecentSearch(query)
    }

    suspend fun clearAllRecentSearches() {
        metaPrefs.edit().clear().apply()
        metaRevision.value = metaRevision.value + 1
        searchDao.clearAllRecentSearches()
    }
}
