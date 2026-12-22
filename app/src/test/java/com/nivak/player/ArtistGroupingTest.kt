package com.nivak.player

import com.nivak.player.domain.model.ArtistGrouping
import com.nivak.player.domain.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistGroupingTest {

    private fun song(id: Long, artist: String, title: String = "Track $id") = Song(
        id = id,
        title = title,
        artist = artist,
        album = "Album",
        albumArtist = artist,
        albumId = 1L,
        genre = "Pop",
        year = 2024,
        trackNumber = id.toInt(),
        durationMs = 180_000L,
        contentUri = "content://media/$id",
        artworkUri = null,
        filePath = "/storage/$id.flac",
        folderPath = "/storage",
        folderName = "Music",
        fileSizeBytes = 10_000_000L,
        dateAddedSec = 1000L + id,
        codec = "FLAC",
        bitrateKbps = 900,
        sampleRateHz = 44100,
        bitDepth = 16,
        isLossless = true
    )

    @Test
    fun mergesCaseWhitespaceAndCollaborationsIntoSingleArtist() {
        val songs = listOf(
            song(1, "The Weeknd"),
            song(2, "the weeknd "),
            song(3, "The Weeknd feat. Daft Punk"),
            song(4, "The Weeknd, Ariana Grande"),
            song(5, "The Weeknd & Kendrick Lamar")
        )
        val grouped = ArtistGrouping.groupSongsByArtist(songs)
        assertEquals(1, grouped.size)
        assertEquals("The Weeknd", grouped.keys.first())
        assertEquals(5, grouped.values.first().size)
    }

    @Test
    fun preservesStandaloneDuoWhenNoSoloArtistExists() {
        val songs = listOf(
            song(1, "CHANYEOL & Punch"),
            song(2, "chanyeol & punch"),
            song(3, "Tyler, The Creator")
        )
        val grouped = ArtistGrouping.groupSongsByArtist(songs)
        assertEquals(2, grouped.size)
        assertTrue(grouped.keys.any { it.equals("CHANYEOL & Punch", ignoreCase = true) })
        assertTrue(grouped.keys.any { it == "Tyler, The Creator" })
    }

    @Test
    fun songsForArtistReturnsAllMergedVariants() {
        val songs = listOf(
            song(1, "Drake"),
            song(2, "drake"),
            song(3, "Drake ft. Rihanna"),
            song(4, "Kanye West")
        )
        val result = ArtistGrouping.songsForArtist(songs, "Drake")
        assertEquals(3, result.size)
        assertEquals(setOf(1L, 2L, 3L), result.map { it.id }.toSet())
    }

    @Test
    fun collapsesProtectedPrefixCollaborationsLikeTylerTheCreator() {
        val songs = listOf(
            song(1, "Tyler, the Creator"),
            song(2, "Tyler, the Creator, Doechii"),
            song(3, "Tyler, the Creator, Teezo Touchdown"),
            song(4, "Tyler, the Creator, Lola Young")
        )
        val grouped = ArtistGrouping.groupSongsByArtist(songs)
        assertEquals(1, grouped.size)
        assertEquals("Tyler, the Creator", grouped.keys.first())
        assertEquals(4, grouped.values.first().size)
    }

    @Test
    fun collapsesRepeatedLeadingMultiArtistCollaborations() {
        val songs = listOf(
            song(1, "T-Pain, Akon"),
            song(2, "T-Pain, Yung Joc"),
            song(3, "JAŸ-Z, Kanye West"),
            song(4, "JAŸ-Z, Kanye West, Frank Ocean")
        )
        val grouped = ArtistGrouping.groupSongsByArtist(songs)
        assertEquals(2, grouped.size)
        assertTrue(grouped.keys.any { it == "T-Pain" })
        assertTrue(grouped.keys.any { it == "JAŸ-Z" })
    }

    @Test
    fun mergesAlbumWithFeaturedPerTrackArtistsIntoSingleAlbum() {
        val songs = listOf(
            song(1, "Kanye West").copy(album = "Graduation", albumArtist = "Kanye West"),
            song(2, "Kanye West, Lil Wayne").copy(album = "Graduation", albumArtist = "Kanye West, Lil Wayne"),
            song(3, "Kanye West, Mos Def").copy(album = "graduation", albumArtist = "Kanye West, Mos Def"),
            song(4, "Tyler, the Creator").copy(album = "CHROMAKOPIA", albumArtist = "Tyler, the Creator"),
            song(5, "Tyler, the Creator, Doechii").copy(album = "CHROMAKOPIA", albumArtist = "Tyler, the Creator, Doechii"),
            song(6, "T-Pain, Akon").copy(album = "Happy Hour", albumArtist = "T-Pain, Akon"),
            song(7, "T-Pain, Yung Joc").copy(album = "Happy Hour", albumArtist = "T-Pain, Yung Joc")
        )
        val albums = ArtistGrouping.groupSongsByAlbum(songs)
        assertEquals(3, albums.size)
        val grad = albums.first { it.title.equals("Graduation", ignoreCase = true) }
        assertEquals(3, grad.songCount)
        assertEquals("Kanye West", grad.artist)
        val chroma = albums.first { it.title == "CHROMAKOPIA" }
        assertEquals(2, chroma.songCount)
        assertEquals("Tyler, the Creator", chroma.artist)
        val happy = albums.first { it.title == "Happy Hour" }
        assertEquals(2, happy.songCount)
        assertEquals("T-Pain", happy.artist)
    }
}
