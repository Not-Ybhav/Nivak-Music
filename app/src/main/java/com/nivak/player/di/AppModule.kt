package com.nivak.player.di

import android.content.Context
import androidx.room.Room
import com.nivak.player.data.local.NivakDatabase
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

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): NivakDatabase {
        return Room.databaseBuilder(
            context,
            NivakDatabase::class.java,
            "nivak_music.db"
        )
            .fallbackToDestructiveMigration()
            .build()
    }

    @Provides
    fun provideSongDao(db: NivakDatabase): SongDao = db.songDao()

    @Provides
    fun providePlaylistDao(db: NivakDatabase): PlaylistDao = db.playlistDao()

    @Provides
    fun provideSearchDao(db: NivakDatabase): SearchDao = db.searchDao()
}
