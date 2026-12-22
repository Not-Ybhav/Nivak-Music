package com.nivak.player

import com.google.common.truth.Truth.assertThat
import com.nivak.player.data.streaming.TelegramAudioTrack
import com.nivak.player.data.streaming.TelegramPlaylistStore
import com.nivak.player.data.streaming.TelegramValidation
import org.junit.Test

class TelegramStreamClientTest {

    @Test
    fun `validateApiCredentials accepts valid pair and rejects invalid inputs`() {
        assertThat(TelegramValidation.validateApiCredentials("12345678", "0123456789abcdef0123456789ABCDEF")).isNull()
        assertThat(TelegramValidation.validateApiCredentials("abc", "0123456789abcdef0123456789abcdef")).isNotNull()
        assertThat(TelegramValidation.validateApiCredentials("0", "0123456789abcdef0123456789abcdef")).isNotNull()
        assertThat(TelegramValidation.validateApiCredentials("123456", "too-short")).isNotNull()
    }

    @Test
    fun `lossless and codec detection matches common formats`() {
        assertThat(TelegramValidation.isLosslessFormat("song.flac", "")).isTrue()
        assertThat(TelegramValidation.isLosslessFormat("song.wav", "audio/wav")).isTrue()
        assertThat(TelegramValidation.isLosslessFormat("song.mp3", "audio/mpeg")).isFalse()
        assertThat(TelegramValidation.resolveCodecLabel("track.flac", "audio/flac", true)).isEqualTo("FLAC")
        assertThat(TelegramValidation.resolveCodecLabel("track.opus", "audio/ogg", false)).isEqualTo("OPUS")
        assertThat(TelegramValidation.isSupportedAudio("cover.jpg", "image/jpeg", false)).isFalse()
        assertThat(TelegramValidation.isSupportedAudio("album.flac", "application/octet-stream", false)).isTrue()
    }

    @Test
    fun `tdlibStreamUri and toSong map large lossless tracks safely`() {
        val track = TelegramAudioTrack(
            fileId = "unique_1",
            messageId = 42L,
            title = "Hi-Res Track",
            artist = "Artist",
            fileName = "Hi-Res Track.flac",
            mimeType = "audio/flac",
            durationSec = 240,
            fileSizeBytes = 58_000_000L,
            channelLabel = "MyFlacs",
            codec = "FLAC",
            estimatedBitrateKbps = 1933,
            isLossless = true,
            suspiciousUpsample = false,
            tdlibFileId = 77
        )
        val uri = track.tdlibStreamUri()
        assertThat(uri).isEqualTo("tdlib://77?size=58000000")
        val song = track.toSong(uri)
        assertThat(song.id).isLessThan(0L)
        assertThat(song.isLossless).isTrue()
        assertThat(song.codec).isEqualTo("FLAC")
        assertThat(song.durationMs).isEqualTo(240_000L)
    }

    @Test
    fun `channel playlist ids are negative and deterministic`() {
        val id1 = TelegramPlaylistStore.playlistIdForChat(-1001234567890L)
        val id2 = TelegramPlaylistStore.playlistIdForChat(-1001234567890L)
        assertThat(id1).isLessThan(0L)
        assertThat(id1).isEqualTo(id2)
    }

    @Test
    fun `toSong preserves extracted thumbnail uri`() {
        val track = TelegramAudioTrack(
            fileId = "u2",
            messageId = 9L,
            title = "Covered Track",
            artist = "Artist",
            fileName = "cover.flac",
            mimeType = "audio/flac",
            durationSec = 180,
            fileSizeBytes = 30_000_000L,
            channelLabel = "FLAC Hub",
            codec = "FLAC",
            estimatedBitrateKbps = 1333,
            isLossless = true,
            suspiciousUpsample = false,
            tdlibFileId = 88,
            thumbnailUri = "file:///data/user/0/com.nivak.player/files/tdlib_thumbs/full_88.jpg"
        )
        assertThat(track.toSong(track.tdlibStreamUri()).artworkUri)
            .isEqualTo("file:///data/user/0/com.nivak.player/files/tdlib_thumbs/full_88.jpg")
    }
}
