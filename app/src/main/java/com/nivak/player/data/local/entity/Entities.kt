package com.nivak.player.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "songs",
    indices = [
        Index("artist"),
        Index("album"),
        Index("folderPath"),
        Index("isLiked"),
        Index("isPinned"),
        Index("playCount"),
        Index("dateAddedSec")
    ]
)
data class SongEntity(
    @PrimaryKey val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String,
    val albumId: Long,
    val genre: String,
    val year: Int,
    val trackNumber: Int,
    val durationMs: Long,
    val contentUri: String,
    val artworkUri: String?,
    val filePath: String,
    val folderPath: String,
    val folderName: String,
    val fileSizeBytes: Long,
    val dateAddedSec: Long,
    val codec: String,
    val bitrateKbps: Int,
    val sampleRateHz: Int,
    val bitDepth: Int,
    val isLossless: Boolean,
    val isLiked: Boolean = false,
    val isPinned: Boolean = false,
    val pinOrder: Int = 0,
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L,
    val embeddedLyrics: String? = null,
    val customLrcUri: String? = null,
    val lastModifiedSec: Long = 0L
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val coverUri: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_songs",
    primaryKeys = ["playlistId", "songId"],
    indices = [Index("songId")]
)
data class PlaylistSongCrossRef(
    val playlistId: Long,
    val songId: Long,
    val position: Int = 0,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "recent_searches")
data class RecentSearchEntity(
    @PrimaryKey val query: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "play_history")
data class PlayHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val songId: Long,
    val playedAt: Long = System.currentTimeMillis(),
    val hourOfDay: Int
)

@Entity(
    tableName = "listening_stats_log",
    indices = [
        Index("trackKey"),
        Index("playedAtMs")
    ]
)
data class ListeningStatsEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val trackKey: String,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String = "",
    val artworkUrl: String? = null,
    val durationListenedMs: Long = 0L,
    val playCountDelta: Int = 0,
    val playedAtMs: Long = System.currentTimeMillis()
)
