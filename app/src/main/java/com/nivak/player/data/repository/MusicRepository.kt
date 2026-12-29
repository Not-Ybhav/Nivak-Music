package com.nivak.player.data.repository

import android.content.Context
import android.net.Uri
import com.nivak.player.data.local.dao.PlaylistDao
import com.nivak.player.data.local.dao.SongDao
import com.nivak.player.data.local.entity.PlayHistoryEntity
import com.nivak.player.data.mapper.toDomain
import com.nivak.player.data.mapper.toEntity
import com.nivak.player.data.preferences.SettingsDataStore
import com.nivak.player.data.scanner.LibraryScanner
import com.nivak.player.domain.mix.MixGenerator
import com.nivak.player.domain.model.Album
import com.nivak.player.domain.model.Artist
import com.nivak.player.domain.model.ArtistGrouping
import com.nivak.player.domain.model.FolderItem
import com.nivak.player.domain.model.Mix
import com.nivak.player.domain.model.ScanProgress
import com.nivak.player.domain.model.Song
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MusicRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val songDao: SongDao,
    private val playlistDao: PlaylistDao,
    private val settingsDataStore: SettingsDataStore,
    private val libraryScanner: LibraryScanner
) {
    val scanProgress: StateFlow<ScanProgress> = libraryScanner.scanProgress

    private val nonMusicPathSegments = listOf(
        "/alarms/", "/notifications/", "/ringtones/", "/podcasts/", "/audiobooks/",
        "/recordings/", "/voice recorder/", "/sound_recorder/", "/call_rec/", "/whatsapp voice notes/"
    )

    private fun isMusicTrack(entity: com.nivak.player.data.local.entity.SongEntity, filterNonMusic: Boolean): Boolean {
        if (!filterNonMusic) return true
        if (entity.durationMs in 1L..29_999L) return false
        if (entity.codec.equals("WAV", ignoreCase = true) || entity.filePath.endsWith(".wav", ignoreCase = true)) {
            return false
        }
        val lowerPath = entity.filePath.replace('\\', '/').lowercase()
        if (nonMusicPathSegments.any { lowerPath.contains(it) }) return false
        return true
    }

    /** All songs after applying local music folder selection, exclusions, and non-music filter. */
    val allSongs: Flow<List<Song>> = combine(
        songDao.observeAllSongs(),
        settingsDataStore.settings
    ) { entities, settings ->
        val folderAllowList = settings.localMusicFolders
        entities
            .filter { entity ->
                val allowedByFolder = if (folderAllowList.isNotEmpty()) {
                    entity.folderPath in folderAllowList
                } else {
                    entity.folderPath !in settings.excludedFolders
                }
                allowedByFolder && isMusicTrack(entity, settings.filterNonMusicAudio)
            }
            .map { it.toDomain() }
    }

    /** Raw list of every discovered folder (including excluded ones) for Settings management. */
    val allFolders: Flow<List<FolderItem>> = combine(
        songDao.observeAllSongs(),
        settingsDataStore.settings
    ) { entities, settings ->
        entities.groupBy { it.folderPath }.map { (path, tracks) ->
            FolderItem(
                path = path,
                name = tracks.first().folderName,
                songCount = tracks.size,
                totalPlays = tracks.sumOf { it.playCount },
                artworkUri = tracks.firstOrNull { it.artworkUri != null }?.artworkUri,
                isExcluded = path in settings.excludedFolders
            )
        }.sortedBy { it.name.lowercase() }
    }

    val albums: Flow<List<Album>> = allSongs.map { songs ->
        ArtistGrouping.groupSongsByAlbum(songs)
    }

    val artists: Flow<List<Artist>> = allSongs.map { songs ->
        ArtistGrouping.groupSongsByArtist(songs).map { (artistName, tracks) ->
            val normName = ArtistGrouping.normalizeKey(artistName)
            val bestArtwork = tracks
                .firstOrNull { it.artworkUri != null && ArtistGrouping.normalizeKey(ArtistGrouping.stripFeaturedCredits(it.artist)) == normName }
                ?.artworkUri
                ?: tracks.firstOrNull { it.artworkUri != null }?.artworkUri
            Artist(
                name = artistName,
                songCount = tracks.size,
                albumCount = tracks.map { ArtistGrouping.normalizeKey(it.album) }.distinct().size,
                artworkUri = bestArtwork,
                totalPlays = tracks.sumOf { it.playCount },
                latestAddedSec = tracks.maxOfOrNull { it.dateAddedSec } ?: 0L
            )
        }
    }

    val likedSongs: Flow<List<Song>> = songDao.observeLikedSongs().map { list -> list.map { it.toDomain() } }

    val favoriteSongs: Flow<List<Song>> = allSongs.map { songs ->
        songs.filter { it.isPinned || it.playCount > 0 || it.isLiked }
            .sortedWith(compareByDescending<Song> { it.isPinned }.thenByDescending { it.playCount }.thenByDescending { it.lastPlayedAt })
    }

    val recentlyPlayed: Flow<List<Song>> = songDao.observeRecentlyPlayed(25).map { list -> list.map { it.toDomain() } }

    val recentlyAdded: Flow<List<Song>> = songDao.observeRecentlyAdded(25).map { list -> list.map { it.toDomain() } }

    val speedDialSongs: Flow<List<Song>> = allSongs.map { MixGenerator.speedDial(it, limit = 9) }

    val topPicksSongs: Flow<List<Song>> = allSongs.map { MixGenerator.topPicks(it, limit = 12) }

    val mixes: Flow<List<Mix>> = allSongs.map { songs ->
        val lateIds = withContext(Dispatchers.IO) { songDao.getLateNightSongIds().toSet() }
        MixGenerator.generateMixes(songs, lateIds)
    }

    fun observeSong(songId: Long): Flow<Song?> = songDao.observeSongById(songId).map { it?.toDomain() }

    suspend fun getSongById(songId: Long): Song? = songDao.getSongById(songId)?.toDomain()

    suspend fun getSongsByIds(ids: List<Long>): List<Song> {
        if (ids.isEmpty()) return emptyList()
        val map = songDao.getSongsByIds(ids).associateBy { it.id }
        return ids.mapNotNull { map[it]?.toDomain() }
    }

    suspend fun discoverDeviceAudioFolders(): List<FolderItem> {
        return libraryScanner.discoverDeviceAudioFolders()
    }

    suspend fun scanLibrary(forceFullRescan: Boolean = false, extraFolders: Set<String> = emptySet()): Int {
        return libraryScanner.scanLibrary(forceFullRescan, extraFolders)
    }

    suspend fun toggleLike(songId: Long) {
        val current = songDao.getSongById(songId) ?: return
        songDao.setLiked(songId, !current.isLiked)
    }

    suspend fun togglePin(songId: Long): Boolean {
        val current = songDao.getSongById(songId) ?: return false
        val newPinned = !current.isPinned
        val nextOrder = if (newPinned) songDao.getMaxPinOrder() + 1 else 0
        songDao.setPinned(songId, newPinned, nextOrder)
        return newPinned
    }

    suspend fun recordPlay(songId: Long) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        songDao.incrementPlayCount(songId, now)
        songDao.insertPlayHistory(PlayHistoryEntity(songId = songId, playedAt = now, hourOfDay = hour))
    }

    suspend fun removeSongRecord(songId: Long) = withContext(Dispatchers.IO) {
        playlistDao.removeDeletedSongFromAllPlaylists(songId)
        songDao.deleteSongById(songId)
    }

    suspend fun deleteSongFromDeviceLegacy(song: Song): Boolean = withContext(Dispatchers.IO) {
        val uri = Uri.parse(song.contentUri)
        val deletedRows = runCatching { context.contentResolver.delete(uri, null, null) }.getOrDefault(0)
        val fileDeleted = runCatching { File(song.filePath).takeIf { it.exists() }?.delete() ?: false }.getOrDefault(false)
        if (deletedRows > 0 || fileDeleted) {
            removeSongRecord(song.id)
            true
        } else {
            false
        }
    }

    suspend fun setCustomLrcUri(songId: Long, lrcUri: String?) {
        songDao.setCustomLrcUri(songId, lrcUri)
    }

    suspend fun setEmbeddedLyrics(songId: Long, embeddedLyrics: String?) {
        songDao.setEmbeddedLyrics(songId, embeddedLyrics)
    }

    suspend fun upsertOnlineSong(song: Song) = withContext(Dispatchers.IO) {
        songDao.upsertSongs(listOf(song.toEntity()))
    }
}
