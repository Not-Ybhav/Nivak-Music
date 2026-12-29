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

    @Test
    fun `stream player client matches googlevideo url params and origin rules`() {
        val vrHeaders = com.nivak.player.data.ytmusic.StreamPlayerClient
            .forStreamUrl("https://rr1---sn.googlevideo.com/videoplayback?c=ANDROID_VR&cver=1.65.10")
            .mediaHeaders()
        assertTrue(vrHeaders["User-Agent"].orEmpty().contains("youtube.vr.oculus/1.65.10"))
        assertFalse(vrHeaders.containsKey("Origin"))
        assertFalse(vrHeaders.containsKey("Referer"))

        val iosHeaders = com.nivak.player.data.ytmusic.StreamPlayerClient
            .forStreamUrl("https://rr1---sn.googlevideo.com/videoplayback?c=IOS&cver=21.26.4")
            .mediaHeaders()
        assertTrue(iosHeaders["User-Agent"].orEmpty().contains("com.google.ios.youtube/21.26.4"))
        assertFalse(iosHeaders.containsKey("Origin"))

        val visionClient = com.nivak.player.data.ytmusic.StreamPlayerClient
            .forStreamUrl("https://rr1---sn.googlevideo.com/videoplayback?c=VISIONOS&cver=0.1")
        assertEquals("VISIONOS", visionClient.clientName)
        assertFalse(visionClient.mediaHeaders().containsKey("Origin"))

        val tvHeaders = com.nivak.player.data.ytmusic.StreamPlayerClient
            .forStreamUrl("https://rr1---sn.googlevideo.com/videoplayback?c=TVHTML5&cver=7.20260707.07.00")
            .mediaHeaders()
        assertEquals("https://www.youtube.com", tvHeaders["Origin"])
        assertEquals("https://www.youtube.com/", tvHeaders["Referer"])

        val webRemixHeaders = com.nivak.player.data.ytmusic.StreamPlayerClient
            .forStreamUrl("https://rr1---sn.googlevideo.com/videoplayback?c=WEB_REMIX&cver=1.20260707.12.00")
            .mediaHeaders()
        assertEquals("https://music.youtube.com", webRemixHeaders["Origin"])
    }

    @Test
    fun `stream player client max range bytes limits vr and tvhtml5 simply to 512kb`() {
        assertEquals(
            512L * 1024L,
            com.nivak.player.data.ytmusic.StreamPlayerClient.maxRangeBytesFor(
                "https://rr1---sn.googlevideo.com/videoplayback?c=ANDROID_VR"
            )
        )
        assertEquals(
            1024L * 1024L,
            com.nivak.player.data.ytmusic.StreamPlayerClient.maxRangeBytesFor(
                "https://rr1---sn.googlevideo.com/videoplayback?c=VISIONOS"
            )
        )
        assertEquals(
            Long.MAX_VALUE,
            com.nivak.player.data.ytmusic.StreamPlayerClient.maxRangeBytesFor(
                "https://cdn.example.com/track.flac"
            )
        )
    }

    @Test
    fun `youtube address family guard pins youtube hosts to ipv4 only during trial and respects cooldown`() {
        val guard = com.nivak.player.data.ytmusic.YouTubeAddressFamilyGuard
        guard.resetForTest()
        try {
            val v4 = java.net.InetAddress.getByName("142.250.190.46")
            val v6 = java.net.InetAddress.getByName("2607:f8b0:4009:816::200e")
            val both = listOf(v6, v4)

            assertEquals(both, guard.filterAddresses("rr1.googlevideo.com", both))
            assertTrue(guard.beginIpv4Trial(nowMs = 1_000L))
            assertEquals(listOf(v4), guard.filterAddresses("rr1.googlevideo.com", both))
            assertEquals(both, guard.filterAddresses("lrclib.net", both))

            guard.endIpv4Trial(succeeded = false, nowMs = 2_000L)
            assertFalse(guard.isIpv4Pinned())
            assertFalse(guard.beginIpv4Trial(nowMs = 3_000L))
            assertTrue(guard.beginIpv4Trial(nowMs = 2_000L + 21 * 60 * 1000L))
        } finally {
            guard.resetForTest()
        }
    }

    @Test
    fun `patched newpipe utils url encodes and decodes utf8 without api 33 overloads`() {
        val raw = "Arijit Singh & Shreya Ghoshal — हिंदी"
        val encoded = org.schabi.newpipe.extractor.utils.Utils.encodeUrlUtf8(raw)
        assertEquals(raw, org.schabi.newpipe.extractor.utils.Utils.decodeUrlUtf8(encoded))
        assertTrue(org.schabi.newpipe.extractor.utils.Utils.isBlank(" \t\n "))
        assertFalse(org.schabi.newpipe.extractor.utils.Utils.isBlank("a"))
    }

    @Test
    fun `error policy appends diagnostic detail when present`() {
        val decision = PlaybackErrorPolicy.decide(
            isOnline = true,
            consecutiveErrors = 2,
            hasMoreTracksAfterFailing = false,
            title = "Positions",
            errorDetail = "HTTP 403"
        )
        assertEquals(PlaybackErrorPolicy.Action.PAUSE_AND_NOTIFY, decision.action)
        assertTrue(decision.message.contains("(HTTP 403)"))
    }
}
