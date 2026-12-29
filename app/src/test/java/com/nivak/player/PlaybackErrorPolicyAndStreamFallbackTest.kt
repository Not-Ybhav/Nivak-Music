package com.nivak.player

import com.nivak.player.domain.model.AppSettings
import com.nivak.player.domain.model.Song
import com.nivak.player.player.PlaybackErrorPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackErrorPolicyAndStreamFallbackTest {

    private fun sampleSong(id: Long, uri: String) = Song(
        id = id,
        title = "Test Track",
        artist = "Test Artist",
        album = "Test Album",
        albumArtist = "Test Artist",
        albumId = 1L,
        genre = "",
        year = 2026,
        trackNumber = 1,
        durationMs = 180_000L,
        contentUri = uri,
        artworkUri = null,
        filePath = uri,
        folderPath = "",
        folderName = "",
        fileSizeBytes = 0L,
        dateAddedSec = 0L,
        codec = "OPUS",
        bitrateKbps = 128,
        sampleRateHz = 48_000,
        bitDepth = 16,
        isLossless = false
    )

    @Test
    fun `online schemes and negative ids are classified as online media`() {
        assertTrue(PlaybackErrorPolicy.isOnlineMedia(sampleSong(-42L, "nivak-stream://ytmusic/dQw4w9WgXcQ"), null))
        assertTrue(PlaybackErrorPolicy.isOnlineMedia(sampleSong(10L, "ytmusic://dQw4w9WgXcQ"), null))
        assertTrue(PlaybackErrorPolicy.isOnlineMedia(sampleSong(10L, "https://example.com/audio.flac"), null))
        assertTrue(PlaybackErrorPolicy.isOnlineMedia(sampleSong(10L, "tdlib://12345"), null))
        assertFalse(PlaybackErrorPolicy.isOnlineMedia(sampleSong(10L, "content://media/external/audio/media/10"), null))
    }

    @Test
    fun `online playback errors stop skipping after second consecutive failure and never delete local db`() {
        val first = PlaybackErrorPolicy.decide(
            isOnline = true,
            consecutiveErrors = 1,
            hasMoreTracksAfterFailing = true,
            title = "Song A"
        )
        assertEquals(PlaybackErrorPolicy.Action.REMOVE_AND_ADVANCE, first.action)
        assertFalse(first.message.contains("corrupted", ignoreCase = true))

        val second = PlaybackErrorPolicy.decide(
            isOnline = true,
            consecutiveErrors = 2,
            hasMoreTracksAfterFailing = true,
            title = "Song B"
        )
        assertEquals(PlaybackErrorPolicy.Action.PAUSE_AND_NOTIFY, second.action)
        assertTrue(second.message.contains("Unable to stream"))

        val singleTrack = PlaybackErrorPolicy.decide(
            isOnline = true,
            consecutiveErrors = 1,
            hasMoreTracksAfterFailing = false,
            title = "Solo Song"
        )
        assertEquals(PlaybackErrorPolicy.Action.PAUSE_AND_NOTIFY, singleTrack.action)
    }

    @Test
    fun `local missing file errors delete db row only when local and stop after threshold`() {
        val firstLocal = PlaybackErrorPolicy.decide(
            isOnline = false,
            consecutiveErrors = 1,
            hasMoreTracksAfterFailing = true,
            title = "Broken.mp3"
        )
        assertEquals(PlaybackErrorPolicy.Action.REMOVE_AND_DELETE_LOCAL_AND_ADVANCE, firstLocal.action)

        val thirdLocal = PlaybackErrorPolicy.decide(
            isOnline = false,
            consecutiveErrors = 3,
            hasMoreTracksAfterFailing = true,
            title = "Broken3.mp3"
        )
        assertEquals(PlaybackErrorPolicy.Action.PAUSE_AND_NOTIFY, thirdLocal.action)
    }

    @Test
    fun `allowPlaybackDuringCall defaults to false`() {
        assertFalse(AppSettings().allowPlaybackDuringCall)
    }

    @Test
    fun `directStreamFromAddons defaults to false`() {
        assertFalse(AppSettings().directStreamFromAddons)
    }

    @Test
    fun `upgradeArtworkUrl preserves signed ytimg sqp urls without corrupting signature`() {
        val signedHq = "https://i.ytimg.com/vi/0hVw_W9QGzQ/hqdefault.jpg?sqp=-oaymwEWCJAD&rs=ABC"
        assertEquals(signedHq, com.nivak.player.data.addons.BitChordParser.upgradeArtworkUrl(signedHq))
        val unsignedDefault = "https://i.ytimg.com/vi/0hVw_W9QGzQ/default.jpg"
        assertEquals("https://i.ytimg.com/vi/0hVw_W9QGzQ/sddefault.jpg", com.nivak.player.data.addons.BitChordParser.upgradeArtworkUrl(unsignedDefault))
    }

    @Test
    fun `advanceDataSpecForRetry resumes at exact byte offset without rewinding to zero`() {
        val (nextPos, nextLen) = PlaybackErrorPolicy.advanceOffsetAndLength(
            position = 1_000_000L,
            length = 500_000L,
            bytesAlreadyRead = 128_000L
        )
        assertEquals(1_128_000L, nextPos)
        assertEquals(372_000L, nextLen)

        val (unboundedPos, unboundedLen) = PlaybackErrorPolicy.advanceOffsetAndLength(
            position = 250_000L,
            length = androidx.media3.common.C.LENGTH_UNSET.toLong(),
            bytesAlreadyRead = 64_000L
        )
        assertEquals(314_000L, unboundedPos)
        assertEquals(androidx.media3.common.C.LENGTH_UNSET.toLong(), unboundedLen)
    }

    @Test
    fun `shouldRetrySameSongSeek allows single same-song retry after seek and blocks infinite loops`() {
        assertTrue(
            PlaybackErrorPolicy.shouldRetrySameSongSeek(
                isOnline = true,
                songId = -100L,
                lastSeekSongId = -100L,
                elapsedSinceSeekMs = 1_500L,
                alreadyRetried = false,
                isGuestInListenTogether = false
            )
        )
        assertFalse(
            PlaybackErrorPolicy.shouldRetrySameSongSeek(
                isOnline = true,
                songId = -100L,
                lastSeekSongId = -100L,
                elapsedSinceSeekMs = 1_500L,
                alreadyRetried = true,
                isGuestInListenTogether = false
            )
        )
        assertFalse(
            PlaybackErrorPolicy.shouldRetrySameSongSeek(
                isOnline = true,
                songId = -100L,
                lastSeekSongId = -100L,
                elapsedSinceSeekMs = 12_000L,
                alreadyRetried = false,
                isGuestInListenTogether = false
            )
        )
        assertFalse(
            PlaybackErrorPolicy.shouldRetrySameSongSeek(
                isOnline = true,
                songId = -100L,
                lastSeekSongId = -100L,
                elapsedSinceSeekMs = 1_500L,
                alreadyRetried = false,
                isGuestInListenTogether = true
            )
        )
    }
}
