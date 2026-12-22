package com.nivak.player.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.nivak.player.data.local.dao.PlaylistDao
import com.nivak.player.data.local.dao.SearchDao
import com.nivak.player.data.local.dao.SongDao
import com.nivak.player.data.local.entity.PlayHistoryEntity
import com.nivak.player.data.local.entity.PlaylistEntity
import com.nivak.player.data.local.entity.PlaylistSongCrossRef
import com.nivak.player.data.local.entity.RecentSearchEntity
import com.nivak.player.data.local.entity.SongEntity

@Database(
    entities = [
        SongEntity::class,
        PlaylistEntity::class,
        PlaylistSongCrossRef::class,
        RecentSearchEntity::class,
        PlayHistoryEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class NivakDatabase : RoomDatabase() {
    abstract fun songDao(): SongDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun searchDao(): SearchDao
}
