package com.nivak.player.data.repository

import android.content.Context
import android.net.Uri
import com.nivak.player.data.local.dao.PlaylistDao
import com.nivak.player.data.local.entity.PlaylistEntity
import com.nivak.player.data.mapper.toDomain
import com.nivak.player.domain.model.Playlist
import com.nivak.player.domain.model.Song
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaylistRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playlistDao: PlaylistDao
) {
    private val coversDir: File by lazy {
        File(context.filesDir, "playlist_covers").apply { mkdirs() }
    }

    val playlists: Flow<List<Playlist>> = playlistDao.observePlaylistsWithCounts().map { rows ->
        rows.map { row ->
            val validCover = row.coverUri?.takeIf { isArtworkReadable(it) }
            val fallbackArt = if (validCover == null && row.songCount > 0) {
                playlistDao.getFirstArtworkForPlaylist(row.id)
            } else null
            Playlist(
                id = row.id,
                name = row.name,
                coverUri = validCover,
                createdAt = row.createdAt,
                songCount = row.songCount,
                totalPlays = row.totalPlays,
                fallbackArtworkUri = fallbackArt
            )
        }
    }

    fun observePlaylist(playlistId: Long): Flow<Playlist?> =
        playlistDao.observePlaylistById(playlistId).map { entity ->
            entity?.let {
                val validCover = it.coverUri?.takeIf { u -> isArtworkReadable(u) }
                val fallbackArt = if (validCover == null) {
                    playlistDao.getFirstArtworkForPlaylist(it.id)
                } else null
                Playlist(
                    id = it.id,
                    name = it.name,
                    coverUri = validCover,
                    createdAt = it.createdAt,
                    fallbackArtworkUri = fallbackArt
                )
            }
        }

    fun observeSongsInPlaylist(playlistId: Long): Flow<List<Song>> =
        playlistDao.observeSongsForPlaylist(playlistId).map { list -> list.map { it.toDomain() } }

    suspend fun createPlaylist(name: String, coverUri: String? = null): Long {
        val persistedCover = persistCoverLocally(coverUri)
        return playlistDao.insertPlaylist(
            PlaylistEntity(name = name.trim(), coverUri = persistedCover)
        )
    }

    suspend fun updatePlaylistCover(playlistId: Long, coverUri: String?) = withContext(Dispatchers.IO) {
        val existing = playlistDao.observePlaylistById(playlistId).first() ?: return@withContext
        val persistedCover = persistCoverLocally(coverUri)
        playlistDao.updatePlaylist(existing.copy(coverUri = persistedCover))
    }

    suspend fun deletePlaylist(playlistId: Long) {
        val existing = playlistDao.observePlaylistById(playlistId).first()
        playlistDao.deletePlaylistCompletely(playlistId)
        existing?.coverUri?.let { path ->
            if (path.startsWith("file://")) {
                runCatching { File(Uri.parse(path).path.orEmpty()).takeIf { it.parentFile == coversDir }?.delete() }
            }
        }
    }

    suspend fun renamePlaylist(playlistId: Long, newName: String) = withContext(Dispatchers.IO) {
        val trimmed = newName.trim()
        if (trimmed.isNotBlank()) {
            playlistDao.renamePlaylist(playlistId, trimmed)
        }
    }

    suspend fun getOrderedSongsOnce(playlistId: Long): List<Song> = withContext(Dispatchers.IO) {
        playlistDao.observeSongsForPlaylist(playlistId).first().map { it.toDomain() }
    }

    suspend fun reorderSong(playlistId: Long, fromIndex: Int, toIndex: Int): Boolean = withContext(Dispatchers.IO) {
        val ids = playlistDao.getOrderedSongIds(playlistId).toMutableList()
        if (fromIndex !in ids.indices || toIndex !in ids.indices || fromIndex == toIndex) return@withContext false
        val moved = ids.removeAt(fromIndex)
        ids.add(toIndex, moved)
        ids.forEachIndexed { idx, sid ->
            playlistDao.updateSongPosition(playlistId, sid, idx)
        }
        true
    }

    suspend fun addSongToPlaylist(playlistId: Long, songId: Long) {
        playlistDao.insertSongAtTop(playlistId, songId)
    }

    suspend fun removeSongFromPlaylist(playlistId: Long, songId: Long) {
        playlistDao.removeSongFromPlaylist(playlistId, songId)
    }

    /**
     * Copies a picked photo URI into app-private internal storage so custom playlist covers
     * persist reliably across app restarts without losing temporary Photo Picker permissions.
     */
    private suspend fun persistCoverLocally(rawUri: String?): String? = withContext(Dispatchers.IO) {
        if (rawUri.isNullOrBlank()) return@withContext null
        val parsed = runCatching { Uri.parse(rawUri) }.getOrNull() ?: return@withContext null
        if (parsed.scheme == "file" && File(parsed.path.orEmpty()).exists()) {
            return@withContext rawUri
        }
        runCatching {
            val mime = context.contentResolver.getType(parsed).orEmpty()
            val ext = when {
                mime.contains("png") -> "png"
                mime.contains("webp") -> "webp"
                else -> "jpg"
            }
            val dest = File(coversDir, "cover_${UUID.randomUUID()}.$ext")
            context.contentResolver.openInputStream(parsed)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            } ?: return@runCatching null
            if (dest.length() > 0L) Uri.fromFile(dest).toString() else {
                dest.delete()
                null
            }
        }.getOrNull()
    }

    private fun isArtworkReadable(uriString: String): Boolean {
        val parsed = runCatching { Uri.parse(uriString) }.getOrNull() ?: return false
        return if (parsed.scheme == "file") {
            val f = File(parsed.path.orEmpty())
            f.exists() && f.length() > 0L
        } else {
            true
        }
    }
}
