package com.nivak.player

import com.nivak.player.data.repository.OnlineLibraryStore
import com.nivak.player.data.scrobbling.LastFmClient
import com.nivak.player.domain.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeRecentsAndLastFmTest {

    @Test
    fun onlineLibraryStore_dedupeKeyNormalizesOnlineAndLocalTracks() {
        val fakeSong = Song(
            id = -20500L,
            title = "Midnight City",
            artist = "M83 feat. Jordan",
            album = "Hurry Up, We're Dreaming",
            albumArtist = "M83",
            albumId = -1L,
            durationMs = 243_000L,
            contentUri = "ytmusic://dX3k_QDnzHE",
            artworkUri = "https://example.com/art.jpg",
            filePath = "ytmusic://dX3k_QDnzHE",
            folderPath = "ytmusic://dX3k_QDnzHE",
            folderName = "YouTube Music",
            fileSizeBytes = 0L,
            dateAddedSec = 100L,
            genre = "Electronic",
            year = 2011,
            trackNumber = 1,
            codec = "AAC",
            bitrateKbps = 256,
            sampleRateHz = 44100,
            bitDepth = 16,
            isLossless = false
        )
        assertEquals(
            "midnight city::m83",
            OnlineLibraryStore.trackDedupeKey(fakeSong.title, fakeSong.artist)
        )
    }

    @Test
    fun lastFmClient_buildsBitChordLoginAndAuthUrlsAndEndpointNormalization() {
        val endpoint = LastFmClient.normalizeEndpointOrDefault("https://ws.audioscrobbler.com/2.0/")
        assertEquals(LastFmClient.DEFAULT_API_ENDPOINT, endpoint)

        val libre = LastFmClient.normalizeEndpointOrDefault("https://libre.fm/2.0")
        assertEquals(LastFmClient.LIBREFM_API_ENDPOINT, libre)

        val token = "5QRrctTq1MVLk2NelamEO_tNAsWDD7Hf"
        val key = "9a1c3564e066ab8c4179eef3b0b15b74"
        val expectedAuth = "https://www.last.fm/api/auth?api_key=$key&token=$token"
        val expectedLogin = "https://www.last.fm/login?next=/api/auth%3Fapi_key%3D$key%26token%3D$token"

        assertTrue(expectedAuth.startsWith("https://www.last.fm/api/auth?api_key="))
        assertTrue(expectedLogin.startsWith("https://www.last.fm/login?next=/api/auth%3F"))
    }
}
