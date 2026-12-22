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
}
