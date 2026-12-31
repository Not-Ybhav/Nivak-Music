package com.nivak.player.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nivak.player.data.repository.MusicRepository
import com.nivak.player.data.repository.OnlineLibraryStore
import com.nivak.player.data.repository.PlaylistRepository
import com.nivak.player.data.repository.RecentPlayedArtistRecord
import com.nivak.player.data.repository.RecentPlayedCollectionRecord
import com.nivak.player.domain.model.Album
import com.nivak.player.domain.model.Artist
import com.nivak.player.domain.model.ArtistGrouping
import com.nivak.player.domain.model.Mix
import com.nivak.player.domain.model.Playlist
import com.nivak.player.domain.model.Song
import com.nivak.player.domain.search.FuzzySearchEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    musicRepository: MusicRepository,
    playlistRepository: PlaylistRepository,
    private val onlineLibraryStore: OnlineLibraryStore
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

    val recentlyPlayed: StateFlow<List<Song>> = combine(
        musicRepository.recentlyPlayed,
        onlineLibraryStore.snapshot
    ) { localRecents, snap ->
        val localByKey = LinkedHashMap<String, Song>()
        localRecents.forEach { song ->
            val key = OnlineLibraryStore.trackDedupeKey(song.title, song.artist)
            if (key.isNotBlank()) localByKey[key] = song
        }
        val combined = ArrayList<Song>(snap.recentPlayedSongs.size + localRecents.size)
        val seenKeys = HashSet<String>()
        snap.recentPlayedSongs.forEach { rec ->
            val key = OnlineLibraryStore.trackDedupeKey(rec.song.title, rec.song.artist)
                .ifBlank { rec.song.id.toString() }
            if (seenKeys.add(key)) {
                val matchedLocal = if (rec.song.id > 0L) localByKey[key] else null
                val merged = if (matchedLocal != null) {
                    matchedLocal.copy(lastPlayedAt = maxOf(matchedLocal.lastPlayedAt, rec.lastPlayedAtMs))
                } else {
                    rec.song.copy(lastPlayedAt = rec.lastPlayedAtMs)
                }
                combined.add(merged)
            }
        }
        localRecents.forEach { song ->
            val key = OnlineLibraryStore.trackDedupeKey(song.title, song.artist)
                .ifBlank { song.id.toString() }
            if (seenKeys.add(key)) {
                combined.add(song)
            }
        }
        combined.sortedByDescending { it.lastPlayedAt }.take(40)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentlyPlayedPlaylists: StateFlow<List<RecentPlayedCollectionRecord>> = combine(
        playlistRepository.playlists,
        onlineLibraryStore.snapshot
    ) { localPls, snap ->
        val out = LinkedHashMap<String, RecentPlayedCollectionRecord>()
        snap.recentPlayedPlaylists.forEach { rec ->
            out[rec.key.lowercase()] = rec
        }
        localPls.forEach { pl ->
            val stat = snap.playlistStats["local:${pl.id}"] ?: return@forEach
            val key = "local:${pl.id}"
            val existing = out[key]
            if (existing == null || stat.lastPlayedAtMs > existing.lastPlayedAtMs) {
                out[key] = RecentPlayedCollectionRecord(
                    key = key,
                    title = pl.name,
                    subtitle = "${pl.songCount} songs",
                    artworkUrl = pl.coverUri ?: pl.fallbackArtworkUri,
                    isAlbum = false,
                    browseId = null,
                    localPlaylistId = pl.id,
                    albumKey = null,
                    isOnline = false,
                    lastPlayedAtMs = stat.lastPlayedAtMs
                )
            }
        }
        out.values.sortedByDescending { it.lastPlayedAtMs }.take(25)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentlyPlayedAlbums: StateFlow<List<RecentPlayedCollectionRecord>> = combine(
        musicRepository.allSongs,
        onlineLibraryStore.snapshot
    ) { songs, snap ->
        val out = LinkedHashMap<String, RecentPlayedCollectionRecord>()
        snap.recentPlayedAlbums.forEach { rec ->
            val normKey = "${FuzzySearchEngine.normalize(rec.title)}::${FuzzySearchEngine.normalize(rec.subtitle)}"
            val existing = out[normKey]
            if (existing == null || rec.lastPlayedAtMs > existing.lastPlayedAtMs) {
                out[normKey] = rec
            }
        }
        songs.filter { it.lastPlayedAt > 0L && it.album.isNotBlank() && !it.album.equals("Unknown Album", true) }
            .groupBy { "${it.album}||${it.albumArtist.ifBlank { it.artist }}" }
            .forEach { (albumKey, tracks) ->
                val sample = tracks.first()
                val albArtist = sample.albumArtist.ifBlank { sample.artist }
                val normKey = "${FuzzySearchEngine.normalize(sample.album)}::${FuzzySearchEngine.normalize(albArtist)}"
                val latestAt = tracks.maxOf { it.lastPlayedAt }
                val existing = out[normKey]
                if (existing == null || latestAt > existing.lastPlayedAtMs) {
                    out[normKey] = RecentPlayedCollectionRecord(
                        key = "local_alb:$normKey",
                        title = sample.album,
                        subtitle = albArtist,
                        artworkUrl = tracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri ?: existing?.artworkUrl,
                        isAlbum = true,
                        browseId = existing?.browseId,
                        localPlaylistId = null,
                        albumKey = albumKey,
                        isOnline = false,
                        lastPlayedAtMs = latestAt
                    )
                }
            }
        out.values.sortedByDescending { it.lastPlayedAtMs }.take(25)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentlyPlayedArtists: StateFlow<List<RecentPlayedArtistRecord>> = combine(
        musicRepository.artists,
        onlineLibraryStore.snapshot
    ) { localArtists, snap ->
        val artByKey = localArtists.associateBy { ArtistGrouping.normalizeKey(it.name) }
        val out = LinkedHashMap<String, RecentPlayedArtistRecord>()
        snap.recentPlayedArtists.forEach { rec ->
            val localMatch = artByKey[rec.key]
            out[rec.key] = if (rec.artworkUrl.isNullOrBlank() && localMatch?.artworkUri != null) {
                rec.copy(artworkUrl = localMatch.artworkUri)
            } else {
                rec
            }
        }
        snap.artistStats.forEach { (key, stat) ->
            if (key !in out && stat.lastPlayedAtMs > 0L) {
                val localMatch = artByKey[key]
                if (localMatch != null) {
                    out[key] = RecentPlayedArtistRecord(
                        key = key,
                        name = localMatch.name,
                        artworkUrl = localMatch.artworkUri,
                        browseId = null,
                        isOnline = false,
                        lastPlayedAtMs = stat.lastPlayedAtMs
                    )
                }
            }
        }
        out.values.sortedByDescending { it.lastPlayedAtMs }.take(25)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentlyAdded: StateFlow<List<Song>> = musicRepository.recentlyAdded
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val topAlbums: StateFlow<List<Album>> = musicRepository.albums
        .map { albums ->
            albums
                .sortedWith(compareByDescending<Album> { it.totalPlays }.thenByDescending { it.latestAddedSec })
                .take(10)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun recordLocalPlaylistOpened(playlist: Playlist) {
        onlineLibraryStore.recordPlaylistOpenOrPlay(
            key = "local:${playlist.id}",
            title = playlist.name,
            subtitle = "${playlist.songCount} songs",
            artworkUrl = playlist.coverUri ?: playlist.fallbackArtworkUri,
            browseId = null,
            localPlaylistId = playlist.id,
            isOnline = false
        )
    }

    fun recordLocalAlbumOpened(albumKey: String) {
        val parts = albumKey.split("||")
        val title = parts.getOrNull(0).orEmpty().trim()
        val artist = parts.getOrNull(1).orEmpty().trim()
        if (title.isBlank()) return
        onlineLibraryStore.recordAlbumOpenOrPlay(
            key = "local_alb:${FuzzySearchEngine.normalize(title)}::${FuzzySearchEngine.normalize(artist)}",
            title = title,
            artist = artist,
            artworkUrl = null,
            browseId = null,
            albumKey = albumKey,
            isOnline = false
        )
    }
}
