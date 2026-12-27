package com.nivak.player.data.repository

import android.content.Context
import com.nivak.player.data.addons.BitChordParser
import com.nivak.player.data.sources.SourceManager
import com.nivak.player.data.spotify.MiniJsonReader
import com.nivak.player.data.ytmusic.YtMusicItem
import com.nivak.player.domain.model.Playlist
import com.nivak.player.domain.model.Song
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

data class ImportedTrackRecord(
    val videoId: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val artworkUri: String?
) {
    fun toSong(playlistName: String): Song {
        val stableId = -((abs("imported:${videoId}:${title}".hashCode().toLong()) % 700_000_000L) + 120_000_000L)
        return Song(
            id = stableId,
            title = title,
            artist = artist.ifBlank { "Unknown Artist" },
            album = album.ifBlank { playlistName },
            albumArtist = artist.ifBlank { "Unknown Artist" },
            albumId = stableId,
            genre = "",
            year = 0,
            trackNumber = 0,
            durationMs = durationMs.coerceAtLeast(0L),
            contentUri = SourceManager.lazyStreamUri(videoId),
            artworkUri = BitChordParser.upgradeArtworkUrl(artworkUri) ?: artworkUri,
            filePath = "ytmusic://$videoId",
            folderPath = BitChordParser.encodeSongRef("ytmusic", videoId),
            folderName = "YouTube Music",
            fileSizeBytes = 0L,
            dateAddedSec = System.currentTimeMillis() / 1000L,
            codec = "OPUS",
            bitrateKbps = 128,
            sampleRateHz = 48000,
            bitDepth = 16,
            isLossless = false
        )
    }
}

data class ImportedPlaylistRecord(
    val playlistId: Long,
    val name: String,
    val coverUri: String?,
    val createdAt: Long,
    val tracks: List<ImportedTrackRecord>
) {
    fun toPlaylist(): Playlist = Playlist(
        id = playlistId,
        name = name,
        coverUri = coverUri,
        createdAt = createdAt,
        songCount = tracks.size,
        totalPlays = 0,
        fallbackArtworkUri = tracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri
    )

    fun toSongs(): List<Song> = tracks.map { it.toSong(name) }
}

/**
 * Persists Spotify-imported YouTube Music playlists locally in `filesDir/imported_playlists.json`
 * when the user is not signed in to a YouTube Music account, keeping negative playlist IDs
 * isolated from local MediaStore `SongDao` / `PlaylistDao` scans.
 */
@Singleton
class ImportedPlaylistStore @Inject constructor(
    @ApplicationContext context: Context
) : BaseImportedPlaylistStorage(
    storeFile = File(context.filesDir, "imported_playlists.json"),
    deferInitialLoad = true
)

open class BaseImportedPlaylistStorage(
    private val storeFile: File,
    deferInitialLoad: Boolean = false
) {
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _playlists = MutableStateFlow<List<ImportedPlaylistRecord>>(
        if (deferInitialLoad) emptyList() else loadFromDisk()
    )
    private val initialLoadJob: Job? = if (deferInitialLoad) {
        ioScope.launch {
            val loaded = loadFromDisk()
            if (_playlists.value.isEmpty() && loaded.isNotEmpty()) {
                _playlists.value = loaded
            }
        }
    } else null

    val recordsFlow: StateFlow<List<ImportedPlaylistRecord>> = _playlists.asStateFlow()

    val playlistsFlow: Flow<List<Playlist>> = _playlists.map { list -> list.map { it.toPlaylist() } }

    fun observePlaylist(playlistId: Long): Flow<Playlist?> =
        _playlists.map { list -> list.firstOrNull { it.playlistId == playlistId }?.toPlaylist() }

    fun observeSongsForPlaylist(playlistId: Long): Flow<List<Song>> =
        _playlists.map { list -> list.firstOrNull { it.playlistId == playlistId }?.toSongs().orEmpty() }

    fun isImportedPlaylist(playlistId: Long): Boolean = playlistId <= IMPORTED_PLAYLIST_ID_BASE

    suspend fun saveImportedPlaylist(
        name: String,
        coverUri: String?,
        matchedTracks: List<YtMusicItem>
    ): Long = withContext(Dispatchers.IO) {
        initialLoadJob?.join()
        val now = System.currentTimeMillis()
        val pid = IMPORTED_PLAYLIST_ID_BASE - abs((now xor name.hashCode().toLong()) % 500_000_000L) - 1L
        val record = ImportedPlaylistRecord(
            playlistId = pid,
            name = name.trim().ifBlank { "Imported Playlist" },
            coverUri = coverUri,
            createdAt = now,
            tracks = matchedTracks.map { item ->
                ImportedTrackRecord(
                    videoId = item.id,
                    title = item.title,
                    artist = item.artist,
                    album = item.album,
                    durationMs = item.durationSec * 1000L,
                    artworkUri = item.artworkUrl
                )
            }
        )
        val updated = (listOf(record) + _playlists.value).distinctBy { it.playlistId }
        _playlists.value = updated
        saveToDisk(updated)
        pid
    }

    suspend fun updatePlaylistCover(playlistId: Long, coverUri: String?) = withContext(Dispatchers.IO) {
        initialLoadJob?.join()
        val updated = _playlists.value.map { rec ->
            if (rec.playlistId == playlistId) rec.copy(coverUri = coverUri) else rec
        }
        _playlists.value = updated
        saveToDisk(updated)
    }

    suspend fun removeSongFromPlaylist(playlistId: Long, songId: Long) = withContext(Dispatchers.IO) {
        initialLoadJob?.join()
        val updated = _playlists.value.map { rec ->
            if (rec.playlistId != playlistId) rec
            else {
                val keep = rec.tracks.filter { it.toSong(rec.name).id != songId }
                rec.copy(tracks = keep)
            }
        }
        _playlists.value = updated
        saveToDisk(updated)
    }

    suspend fun appendTrackToPlaylist(playlistId: Long, item: YtMusicItem) = withContext(Dispatchers.IO) {
        initialLoadJob?.join()
        val newRec = ImportedTrackRecord(
            videoId = item.id,
            title = item.title,
            artist = item.artist,
            album = item.album,
            durationMs = item.durationSec * 1000L,
            artworkUri = item.artworkUrl
        )
        val updated = _playlists.value.map { rec ->
            if (rec.playlistId != playlistId) rec
            else if (rec.tracks.any { it.videoId == item.id }) rec
            else rec.copy(tracks = rec.tracks + newRec)
        }
        _playlists.value = updated
        saveToDisk(updated)
    }

    suspend fun replaceTrackInPlaylist(
        playlistId: Long,
        oldSongId: Long,
        oldVideoId: String?,
        replacement: YtMusicItem
    ) = withContext(Dispatchers.IO) {
        initialLoadJob?.join()
        val repRec = ImportedTrackRecord(
            videoId = replacement.id,
            title = replacement.title,
            artist = replacement.artist,
            album = replacement.album,
            durationMs = replacement.durationSec * 1000L,
            artworkUri = replacement.artworkUrl
        )
        val updated = _playlists.value.map { rec ->
            if (rec.playlistId != playlistId) rec
            else {
                var replaced = false
                val nextTracks = rec.tracks.map { t ->
                    val matchesId = (!oldVideoId.isNullOrBlank() && t.videoId == oldVideoId) ||
                        t.toSong(rec.name).id == oldSongId
                    if (!replaced && matchesId) {
                        replaced = true
                        repRec
                    } else t
                }
                rec.copy(tracks = nextTracks)
            }
        }
        _playlists.value = updated
        saveToDisk(updated)
    }

    suspend fun deletePlaylist(playlistId: Long) = withContext(Dispatchers.IO) {
        initialLoadJob?.join()
        val updated = _playlists.value.filterNot { it.playlistId == playlistId }
        _playlists.value = updated
        saveToDisk(updated)
    }

    private fun loadFromDisk(): List<ImportedPlaylistRecord> = runCatching {
        if (!storeFile.exists() || storeFile.length() == 0L) return@runCatching emptyList()
        val arr = MiniJsonReader(storeFile.readText(Charsets.UTF_8)).readArray()
        buildList {
            for (raw in arr) {
                val obj = raw as? Map<*, *> ?: continue
                val pid = (obj["playlistId"] as? Number)?.toLong() ?: continue
                val name = (obj["name"] as? String).orEmpty()
                val cover = (obj["coverUri"] as? String)?.takeIf { it.isNotBlank() }
                val createdAt = (obj["createdAt"] as? Number)?.toLong() ?: 0L
                val tracksRaw = obj["tracks"] as? List<*> ?: emptyList<Any?>()
                val tracks = tracksRaw.mapNotNull { tr ->
                    val tm = tr as? Map<*, *> ?: return@mapNotNull null
                    val vid = (tm["videoId"] as? String).orEmpty()
                    if (vid.isBlank()) return@mapNotNull null
                    ImportedTrackRecord(
                        videoId = vid,
                        title = (tm["title"] as? String).orEmpty(),
                        artist = (tm["artist"] as? String).orEmpty(),
                        album = (tm["album"] as? String).orEmpty(),
                        durationMs = (tm["durationMs"] as? Number)?.toLong() ?: 0L,
                        artworkUri = (tm["artworkUri"] as? String)?.takeIf { it.isNotBlank() }
                    )
                }
                add(ImportedPlaylistRecord(pid, name, cover, createdAt, tracks))
            }
        }
    }.getOrDefault(emptyList())

    private fun saveToDisk(list: List<ImportedPlaylistRecord>) {
        runCatching {
            storeFile.parentFile?.mkdirs()
            val sb = StringBuilder("[")
            list.forEachIndexed { idx, rec ->
                if (idx > 0) sb.append(',')
                sb.append('{')
                sb.append("\"playlistId\":").append(rec.playlistId).append(',')
                sb.append("\"name\":").append(jsonStr(rec.name)).append(',')
                sb.append("\"coverUri\":").append(if (rec.coverUri == null) "null" else jsonStr(rec.coverUri)).append(',')
                sb.append("\"createdAt\":").append(rec.createdAt).append(',')
                sb.append("\"tracks\":[")
                rec.tracks.forEachIndexed { tidx, t ->
                    if (tidx > 0) sb.append(',')
                    sb.append('{')
                    sb.append("\"videoId\":").append(jsonStr(t.videoId)).append(',')
                    sb.append("\"title\":").append(jsonStr(t.title)).append(',')
                    sb.append("\"artist\":").append(jsonStr(t.artist)).append(',')
                    sb.append("\"album\":").append(jsonStr(t.album)).append(',')
                    sb.append("\"durationMs\":").append(t.durationMs).append(',')
                    sb.append("\"artworkUri\":").append(if (t.artworkUri == null) "null" else jsonStr(t.artworkUri))
                    sb.append('}')
                }
                sb.append("]}")
            }
            sb.append(']')
            storeFile.writeText(sb.toString(), Charsets.UTF_8)
        }
    }

    private fun jsonStr(raw: String): String {
        val sb = StringBuilder("\"")
        for (ch in raw) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> sb.append(ch)
            }
        }
        sb.append('"')
        return sb.toString()
    }

    companion object {
        private const val IMPORTED_PLAYLIST_ID_BASE = -2_000_000_000L
    }
}
