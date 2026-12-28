package com.nivak.player

import com.nivak.player.data.addons.AddonClient
import com.nivak.player.data.addons.AddonDownloadManager
import com.nivak.player.data.addons.AddonResolvedStream
import com.nivak.player.data.addons.AddonSearchTrack
import com.nivak.player.data.addons.AddonUrlCodec
import com.nivak.player.data.addons.BitChordParser
import com.nivak.player.data.addons.StreamTransportRegistry
import com.nivak.player.data.ytmusic.YtMusicAuthStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AddonModelsTest {

    @Test
    fun normalizesManifestAndTrailingSlashUrls() {
        assertEquals(
            "https://addon.example.com",
            AddonUrlCodec.normalizeBaseUrl("https://addon.example.com/manifest.json")
        )
        assertEquals(
            "https://addon.example.com/token123",
            AddonUrlCodec.normalizeBaseUrl("https://addon.example.com/token123/")
        )
        assertEquals(
            "https://addon.example.com",
            AddonUrlCodec.normalizeBaseUrl("addon.example.com/addon.json")
        )
    }

    @Test
    fun encodesAndDecodesSongRefForPlayerDownloadButton() {
        val ref = BitChordParser.encodeSongRef("addon-1", "track_xyz")
        assertEquals("bitchord://addon-1/track_xyz", ref)
        assertEquals("addon-1" to "track_xyz", BitChordParser.decodeSongRef(ref))
        assertNull(BitChordParser.decodeSongRef("/storage/emulated/0/Music"))
    }

    @Test
    fun enforcesTrackLengthToleranceInCrossSourceMatching() {
        val target = AddonSearchTrack(
            addonId = "a1", addonName = "Source 1", trackId = "1",
            title = "O Meri Laila", artist = "Atif Aslam", durationSec = 240
        )
        val goodMatch = AddonSearchTrack(
            addonId = "a2", addonName = "Source 2", trackId = "2",
            title = "O Meri Laila", artist = "Atif Aslam, Jyotica Tangri", durationSec = 243
        )
        val tooLong = AddonSearchTrack(
            addonId = "a2", addonName = "Source 2", trackId = "3",
            title = "O Meri Laila", artist = "Atif Aslam", durationSec = 260
        )

        assertTrue(AddonClient.scoreMatch(target, goodMatch, toleranceSec = 5) >= 100)
        assertEquals(-1, AddonClient.scoreMatch(target, tooLong, toleranceSec = 5))
        assertTrue(AddonClient.scoreMatch(target, tooLong, toleranceSec = 20) >= 100)
    }

    @Test
    fun mapsBitChordStreamToLosslessSongAndDeclaresTransport() {
        val track = AddonSearchTrack(
            addonId = "a1", addonName = "HiRes Addon", trackId = "t42",
            title = "Kesariya", artist = "Arijit Singh", album = "Brahmastra",
            durationSec = 268, artworkUrl = "https://cdn.example.com/art.jpg"
        )
        val stream = AddonResolvedStream(
            url = "https://cdn.example.com/dash/t42",
            addonId = "a1", addonName = "HiRes Addon", trackId = "t42",
            codec = "flac", transport = "dash", sampleRateHz = 96000, bitDepth = 24, isLossless = true
        )
        val song = BitChordParser.toStreamSong(track, stream)
        assertTrue(song.id < 0L)
        assertTrue(song.isLossless)
        assertEquals("FLAC", song.codec)
        assertEquals(24, song.bitDepth)
        assertEquals(96000, song.sampleRateHz)
        assertEquals("dash", StreamTransportRegistry.transportFor(stream.url))
        assertEquals("bitchord://a1/t42", song.folderPath)
    }

    @Test
    fun infersExtensionForStreams() {
        val flac = AddonResolvedStream(url = "https://x.com/stream", addonId = "a", addonName = "A", trackId = "1", codec = "flac", isLossless = true)
        val m4a = AddonResolvedStream(url = "https://x.com/track.m4a", addonId = "a", addonName = "A", trackId = "2", codec = "aac")
        val mp3 = AddonResolvedStream(url = "https://x.com/track.mp3", addonId = "a", addonName = "A", trackId = "3")
        assertEquals("flac", BitChordParser.extensionForStream(flac))
        assertEquals("m4a", BitChordParser.extensionForStream(m4a))
        assertEquals("mp3", BitChordParser.extensionForStream(mp3))
    }

    @Test
    fun sniffsAudioContainersAndStreamingManifests() {
        val flac = byteArrayOf('f'.code.toByte(), 'L'.code.toByte(), 'a'.code.toByte(), 'C'.code.toByte(), 0, 0, 0, 0)
        val hls = "#EXTM3U\n#EXT-X-VERSION:3".toByteArray(Charsets.UTF_8)
        val dash = "<?xml version=\"1.0\"?><MPD xmlns=\"urn:mpeg:dash:schema:mpd:2011\">".toByteArray(Charsets.UTF_8)
        val mp4 = byteArrayOf(0, 0, 0, 0x18, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(), 'M'.code.toByte(), '4'.code.toByte(), 'A'.code.toByte(), ' '.code.toByte())

        val flacRes = AddonDownloadManager.sniffBytes(flac, "", "", 1234L) as AddonDownloadManager.ProbeResult.AudioFile
        assertEquals("flac", flacRes.ext)
        assertEquals("audio/flac", flacRes.mime)

        val mp4Res = AddonDownloadManager.sniffBytes(mp4, "", "", 5678L) as AddonDownloadManager.ProbeResult.AudioFile
        assertEquals("m4a", mp4Res.ext)

        val hlsRes = AddonDownloadManager.sniffBytes(hls, "audio/flac", "flac", null) as AddonDownloadManager.ProbeResult.Manifest
        assertEquals(false, hlsRes.isDash)

        val dashRes = AddonDownloadManager.sniffBytes(dash, "", "", null) as AddonDownloadManager.ProbeResult.Manifest
        assertEquals(true, dashRes.isDash)
    }

    @Test
    fun buildsSapisidHashHeaderFromCookie() {
        val cookie = "SID=abc; __Secure-3PAPISID=secret123; HSID=xyz"
        assertTrue(YtMusicAuthStore.hasApiSid(cookie))
        assertEquals("secret123", YtMusicAuthStore.extractApiSid(cookie))
        val header = YtMusicAuthStore.sapisidHash("secret123")
        assertTrue(header.startsWith("SAPISIDHASH "))
        assertTrue(header.contains("_"))
    }

    @Test
    fun upgradesArtworkUrlsToHighResolution() {
        assertEquals(
            "https://lh3.googleusercontent.com/abc=w1200-h1200-l95-rj",
            BitChordParser.upgradeArtworkUrl("https://lh3.googleusercontent.com/abc=w120-h120-l90-rj")
        )
        assertEquals(
            "https://lh3.googleusercontent.com/xyz=s1200",
            BitChordParser.upgradeArtworkUrl("//lh3.googleusercontent.com/xyz=s60")
        )
        assertEquals(
            "https://is1-ssl.mzstatic.com/image/thumb/1200x1200bb.jpg",
            BitChordParser.upgradeArtworkUrl("https://is1-ssl.mzstatic.com/image/thumb/100x100bb.jpg")
        )
        assertEquals(
            "https://i.ytimg.com/vi/xbnvuaVCJC8/sddefault.jpg",
            BitChordParser.upgradeArtworkUrl("https://i.ytimg.com/vi/xbnvuaVCJC8/hqdefault.jpg")
        )
    }

    @Test
    fun parsesAddonJsonErrorFieldCleanly() {
        val raw = """{"error":"Muzo Data daily quota used up; it resets at 00:00 UTC."}"""
        val msg = runCatching { org.json.JSONObject(raw).optString("error").trim() }.getOrNull()
        assertEquals("Muzo Data daily quota used up; it resets at 00:00 UTC.", msg)
    }
}
