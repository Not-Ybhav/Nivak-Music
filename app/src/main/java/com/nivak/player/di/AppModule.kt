package com.nivak.player.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.nivak.player.data.local.NivakDatabase
import com.nivak.player.data.local.dao.ListeningStatsDao
import com.nivak.player.data.local.dao.PlaylistDao
import com.nivak.player.data.local.dao.SearchDao
import com.nivak.player.data.local.dao.SongDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    private val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `listening_stats_log` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `trackKey` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `artist` TEXT NOT NULL,
                    `album` TEXT NOT NULL,
                    `genre` TEXT NOT NULL DEFAULT '',
                    `artworkUrl` TEXT,
                    `durationListenedMs` INTEGER NOT NULL DEFAULT 0,
                    `playCountDelta` INTEGER NOT NULL DEFAULT 0,
                    `playedAtMs` INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_stats_log_trackKey` ON `listening_stats_log` (`trackKey`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_stats_log_playedAtMs` ON `listening_stats_log` (`playedAtMs`)")
        }
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): NivakDatabase {
        return Room.databaseBuilder(
            context,
            NivakDatabase::class.java,
            "nivak_music.db"
        )
            .addMigrations(MIGRATION_1_2)
            .fallbackToDestructiveMigration()
            .build()
    }

    @Provides
    fun provideSongDao(db: NivakDatabase): SongDao = db.songDao()

    @Provides
    fun providePlaylistDao(db: NivakDatabase): PlaylistDao = db.playlistDao()

    @Provides
    fun provideSearchDao(db: NivakDatabase): SearchDao = db.searchDao()

    @Provides
    fun provideListeningStatsDao(db: NivakDatabase): ListeningStatsDao = db.listeningStatsDao()
}
