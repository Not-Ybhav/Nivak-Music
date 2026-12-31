package com.nivak.player.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.nivak.player.data.local.entity.ListeningStatsEntity
import com.nivak.player.data.local.entity.PlayHistoryEntity
import com.nivak.player.data.local.entity.PlaylistEntity
import com.nivak.player.data.local.entity.PlaylistSongCrossRef
import com.nivak.player.data.local.entity.RecentSearchEntity
import com.nivak.player.data.local.entity.SongEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SongDao {
    @Query("SELECT * FROM songs ORDER BY title COLLATE NOCASE ASC")
    fun observeAllSongs(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs ORDER BY title COLLATE NOCASE ASC")
    suspend fun getAllSongsOnce(): List<SongEntity>

    @Query("SELECT * FROM songs WHERE id = :id LIMIT 1")
    suspend fun getSongById(id: Long): SongEntity?

    @Query("SELECT * FROM songs WHERE id = :id LIMIT 1")
    fun observeSongById(id: Long): Flow<SongEntity?>

    @Query("SELECT * FROM songs WHERE id IN (:ids)")
    suspend fun getSongsByIds(ids: List<Long>): List<SongEntity>

    @Query("SELECT * FROM songs WHERE isLiked = 1 ORDER BY lastPlayedAt DESC, title COLLATE NOCASE ASC")
    fun observeLikedSongs(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE isPinned = 1 ORDER BY pinOrder ASC, playCount DESC")
    fun observePinnedSongs(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE playCount > 0 ORDER BY playCount DESC, lastPlayedAt DESC LIMIT :limit")
    fun observeMostPlayed(limit: Int = 50): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE lastPlayedAt > 0 ORDER BY lastPlayedAt DESC LIMIT :limit")
    fun observeRecentlyPlayed(limit: Int = 30): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs ORDER BY dateAddedSec DESC LIMIT :limit")
    fun observeRecentlyAdded(limit: Int = 30): Flow<List<SongEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSongs(songs: List<SongEntity>)

    @Update
    suspend fun updateSong(song: SongEntity)

    @Query("UPDATE songs SET isLiked = :liked WHERE id = :songId")
    suspend fun setLiked(songId: Long, liked: Boolean)

    @Query("UPDATE songs SET isPinned = :pinned, pinOrder = :pinOrder WHERE id = :songId")
    suspend fun setPinned(songId: Long, pinned: Boolean, pinOrder: Int)

    @Query("SELECT COALESCE(MAX(pinOrder), 0) FROM songs WHERE isPinned = 1")
    suspend fun getMaxPinOrder(): Int

    @Query("UPDATE songs SET playCount = playCount + 1, lastPlayedAt = :playedAt WHERE id = :songId")
    suspend fun incrementPlayCount(songId: Long, playedAt: Long)

    @Query("UPDATE songs SET customLrcUri = :lrcUri WHERE id = :songId")
    suspend fun setCustomLrcUri(songId: Long, lrcUri: String?)

    @Query("UPDATE songs SET embeddedLyrics = :embeddedLyrics WHERE id = :songId")
    suspend fun setEmbeddedLyrics(songId: Long, embeddedLyrics: String?)

    @Query("UPDATE songs SET artworkUri = :artworkUri WHERE id = :songId")
    suspend fun setArtworkUri(songId: Long, artworkUri: String?)

    @Query("DELETE FROM songs WHERE id = :songId")
    suspend fun deleteSongById(songId: Long)

    @Query("DELETE FROM songs WHERE id >= 0 AND id NOT IN (:validIds)")
    suspend fun deleteSongsNotIn(validIds: List<Long>)

    @Query("DELETE FROM songs")
    suspend fun deleteAllSongs()

    @Insert
    suspend fun insertPlayHistory(entry: PlayHistoryEntity)

    @Query("SELECT songId FROM play_history WHERE hourOfDay >= 21 OR hourOfDay <= 5 GROUP BY songId ORDER BY COUNT(*) DESC LIMIT 40")
    suspend fun getLateNightSongIds(): List<Long>
}

data class PlaylistWithCountRow(
    val id: Long,
    val name: String,
    val coverUri: String?,
    val createdAt: Long,
    val songCount: Int,
    val totalPlays: Int
)

@Dao
interface PlaylistDao {
    @Query(
        """
        SELECT p.id, p.name, p.coverUri, p.createdAt,
               COUNT(ps.songId) AS songCount,
               COALESCE(SUM(s.playCount), 0) AS totalPlays
        FROM playlists p
        LEFT JOIN playlist_songs ps ON p.id = ps.playlistId
        LEFT JOIN songs s ON ps.songId = s.id
        GROUP BY p.id
        ORDER BY p.createdAt DESC
        """
    )
    fun observePlaylistsWithCounts(): Flow<List<PlaylistWithCountRow>>

    @Query("SELECT * FROM playlists WHERE id = :playlistId LIMIT 1")
    fun observePlaylistById(playlistId: Long): Flow<PlaylistEntity?>

    @Query(
        """
        SELECT s.* FROM songs s
        INNER JOIN playlist_songs ps ON s.id = ps.songId
        WHERE ps.playlistId = :playlistId
        ORDER BY ps.position ASC, ps.addedAt DESC
        """
    )
    fun observeSongsForPlaylist(playlistId: Long): Flow<List<SongEntity>>

    @Query("SELECT s.artworkUri FROM songs s INNER JOIN playlist_songs ps ON s.id = ps.songId WHERE ps.playlistId = :playlistId AND s.artworkUri IS NOT NULL LIMIT 1")
    suspend fun getFirstArtworkForPlaylist(playlistId: Long): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Update
    suspend fun updatePlaylist(playlist: PlaylistEntity)

    @Query("UPDATE playlists SET name = :newName WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: Long, newName: String)

    @Query("SELECT songId FROM playlist_songs WHERE playlistId = :playlistId ORDER BY position ASC, addedAt ASC")
    suspend fun getOrderedSongIds(playlistId: Long): List<Long>

    @Query("UPDATE playlist_songs SET position = :position WHERE playlistId = :playlistId AND songId = :songId")
    suspend fun updateSongPosition(playlistId: Long, songId: Long, position: Int)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylistById(playlistId: Long)

    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId")
    suspend fun clearPlaylistSongs(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addSongToPlaylist(crossRef: PlaylistSongCrossRef)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_songs WHERE playlistId = :playlistId")
    suspend fun getNextPosition(playlistId: Long): Int

    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId AND songId = :songId")
    suspend fun removeSongFromPlaylist(playlistId: Long, songId: Long)

    @Query("DELETE FROM playlist_songs WHERE songId = :songId")
    suspend fun removeDeletedSongFromAllPlaylists(songId: Long)

    @Transaction
    suspend fun deletePlaylistCompletely(playlistId: Long) {
        clearPlaylistSongs(playlistId)
        deletePlaylistById(playlistId)
    }

    @Query("UPDATE playlist_songs SET position = position + 1 WHERE playlistId = :playlistId")
    suspend fun shiftPositionsDown(playlistId: Long)

    @Transaction
    suspend fun insertSongAtEnd(playlistId: Long, songId: Long) {
        val nextPos = getNextPosition(playlistId)
        addSongToPlaylist(PlaylistSongCrossRef(playlistId = playlistId, songId = songId, position = nextPos))
    }

    @Transaction
    suspend fun insertSongAtTop(playlistId: Long, songId: Long) {
        shiftPositionsDown(playlistId)
        addSongToPlaylist(
            PlaylistSongCrossRef(
                playlistId = playlistId,
                songId = songId,
                position = 0,
                addedAt = System.currentTimeMillis()
            )
        )
    }
}

@Dao
interface SearchDao {
    @Query("SELECT * FROM recent_searches ORDER BY timestamp DESC LIMIT 25")
    fun observeRecentSearches(): Flow<List<RecentSearchEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecentSearch(entity: RecentSearchEntity)

    @Query("DELETE FROM recent_searches WHERE LOWER(TRIM(query)) = LOWER(TRIM(:query))")
    suspend fun deleteRecentSearch(query: String)

    @Transaction
    suspend fun upsertUniqueRecentSearch(entity: RecentSearchEntity) {
        deleteRecentSearch(entity.query)
        upsertRecentSearch(entity)
    }

    @Query("DELETE FROM recent_searches")
    suspend fun clearAllRecentSearches()
}

@Dao
interface ListeningStatsDao {
    @Insert
    suspend fun insert(entry: ListeningStatsEntity)

    @Insert
    suspend fun insertAll(entries: List<ListeningStatsEntity>)

    @Query("SELECT * FROM listening_stats_log ORDER BY playedAtMs DESC")
    fun observeAll(): Flow<List<ListeningStatsEntity>>

    @Query("SELECT * FROM listening_stats_log ORDER BY playedAtMs DESC")
    suspend fun getAllOnce(): List<ListeningStatsEntity>

    @Query("SELECT MIN(playedAtMs) FROM listening_stats_log")
    suspend fun getEarliestPlayedAtMs(): Long?

    @Query("SELECT COUNT(*) FROM listening_stats_log WHERE trackKey = :trackKey AND playedAtMs = :playedAtMs")
    suspend fun countExactMatch(trackKey: String, playedAtMs: Long): Int
}
