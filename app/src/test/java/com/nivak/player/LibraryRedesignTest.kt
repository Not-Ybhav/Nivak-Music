package com.nivak.player

import com.nivak.player.data.repository.OnlineLibrarySnapshot
import com.nivak.player.data.repository.OnlineLibraryStore
import com.nivak.player.data.ytmusic.YtMusicClient
import com.nivak.player.data.ytmusic.YtMusicItem
import com.nivak.player.ui.library.LibraryArtistCard
import com.nivak.player.ui.library.LibraryMode
import com.nivak.player.ui.library.LibraryPlaylistCard
import com.nivak.player.ui.library.LibrarySectionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryRedesignTest {

    @Test
    fun `trackDedupeKey strips featured artists and normalizes titles`() {
        val k1 = OnlineLibraryStore.trackDedupeKey("Die For You (Remix)", "The Weeknd & Ariana Grande")
        val k2 = OnlineLibraryStore.trackDedupeKey("Die For You (Remix)", "The Weeknd, Ariana Grande")
        val k3 = OnlineLibraryStore.trackDedupeKey("Save Your Tears", "The Weeknd")
        assertEquals(k1, k2)
        assertTrue(k1 != k3)
    }

    @Test
    fun `artists sort puts subscribed and most played artists first`() {
        val list = listOf(
            LibraryArtistCard("a1", "Small Local", "1 song", null, 1, totalPlays = 2, lastPlayedAtMs = 0L, isSubscribed = false),
            LibraryArtistCard("a2", "Heavy Rotation", "12 songs", null, 12, totalPlays = 95, lastPlayedAtMs = 5000L, isSubscribed = false),
            LibraryArtistCard("a3", "Subbed Mid", "Subscribed", null, 0, totalPlays = 10, lastPlayedAtMs = 1000L, isSubscribed = true),
            LibraryArtistCard("a4", "Subbed Top", "Subscribed • 8 songs", null, 8, totalPlays = 60, lastPlayedAtMs = 9000L, isSubscribed = true)
        )
        val sorted = list.sortedWith(
            compareByDescending<LibraryArtistCard> { it.isSubscribed }
                .thenByDescending { it.totalPlays }
                .thenByDescending { it.lastPlayedAtMs }
                .thenByDescending { it.songCount }
        )
        assertEquals(listOf("Subbed Top", "Subbed Mid", "Heavy Rotation", "Small Local"), sorted.map { it.name })
    }

    @Test
    fun `playlists sort puts recently played and most played first`() {
        val list = listOf(
            LibraryPlaylistCard("p1", "p1", "Older Unplayed", "", null, 5, totalPlays = 0, lastPlayedAtMs = 0L, createdAtMs = 100L, isOffline = true),
            LibraryPlaylistCard("p2", "p2", "Most Played Older", "", null, 10, totalPlays = 42, lastPlayedAtMs = 2000L, createdAtMs = 50L, isOffline = true),
            LibraryPlaylistCard("p3", "p3", "Played Just Now", "", null, 12, totalPlays = 8, lastPlayedAtMs = 9000L, createdAtMs = 200L, isOffline = true),
            LibraryPlaylistCard("p4", "p4", "Never Played Higher Count", "", null, 12, totalPlays = 15, lastPlayedAtMs = 0L, createdAtMs = 10L, isOffline = true)
        )
        val sorted = list.sortedWith(
            compareByDescending<LibraryPlaylistCard> { it.lastPlayedAtMs }
                .thenByDescending { it.totalPlays }
                .thenByDescending { it.createdAtMs }
        )
        assertEquals(
            listOf("Played Just Now", "Most Played Older", "Never Played Higher Count", "Older Unplayed"),
            sorted.map { it.title }
        )
    }

    @Test
    fun `section order matches exact specification`() {
        assertEquals(
            listOf(
                LibrarySectionType.NIVAK_PLAYLISTS,
                LibrarySectionType.YT_MUSIC_PLAYLISTS,
                LibrarySectionType.SPOTIFY_PLAYLISTS,
                LibrarySectionType.ALBUMS,
                LibrarySectionType.ARTISTS
            ),
            LibrarySectionType.entries.toList()
        )
        assertEquals(listOf(LibraryMode.ONLINE, LibraryMode.LOCAL), LibraryMode.entries.toList())
    }

    @Test
    fun `online library snapshot tracks hidden albums and artists for removal`() {
        val snap = OnlineLibrarySnapshot(
            hiddenOnlineAlbumKeys = setOf("after hours::the weeknd"),
            hiddenOnlineArtistKeys = setOf("karan aujla")
        )
        assertTrue("after hours::the weeknd" in snap.hiddenOnlineAlbumKeys)
        assertTrue("karan aujla" in snap.hiddenOnlineArtistKeys)
    }
}
