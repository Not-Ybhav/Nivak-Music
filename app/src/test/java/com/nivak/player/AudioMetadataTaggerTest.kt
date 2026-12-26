package com.nivak.player

import com.nivak.player.data.addons.AddonClient
import com.nivak.player.data.addons.AudioMetadataTagger
import com.nivak.player.data.addons.AudioTagMetadata
import com.nivak.player.domain.model.LyricLine
import com.nivak.player.domain.model.LyricsData
import com.nivak.player.domain.model.LyricsSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class AudioMetadataTaggerTest {

    private val fakePng = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
        0x00, 0x00, 0x00, 0x0D,
        'I'.code.toByte(), 'H'.code.toByte(), 'D'.code.toByte(), 'R'.code.toByte(),
        0x00, 0x00, 0x00, 0x02,
        0x00, 0x00, 0x00, 0x03
    )

    @Test
    fun detectsPngDimensionsAndJpegMime() {
        val png = AudioMetadataTagger.detectImageInfo(fakePng)!!
        assertEquals("image/png", png.mime)
        assertEquals(2, png.width)
        assertEquals(3, png.height)
        assertTrue(png.isPng)

        val jpg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0, 0, 0, 0, 0, 0, 0, 0)
        assertEquals("image/jpeg", AudioMetadataTagger.detectImageInfo(jpg)?.mime)
    }

    @Test
    fun embedsFlacVorbisCommentAndPictureWithoutCorruptingAudio() {
        val streamInfo = ByteArray(34) { 0x11 }
        val audioPayload = byteArrayOf(0xFF.toByte(), 0xF8.toByte(), 0x01, 0x02, 0x03, 0x04)
        val rawFlac = ByteArrayOutputStream().apply {
            write("fLaC".toByteArray(Charsets.ISO_8859_1))
            write(0x80)
            write(0x00); write(0x00); write(34)
            write(streamInfo)
            write(audioPayload)
        }.toByteArray()

        val meta = AudioTagMetadata(
            title = "Bargad",
            artist = "Arpit Bala",
            album = "Bargad",
            year = 2024,
            trackNumber = 1,
            isrc = "INABC2400001"
        )
        val tagged = AudioMetadataTagger.embedFlacBytes(rawFlac, meta, fakePng, "[00:05.00]Hello world")
        val text = String(tagged, Charsets.UTF_8)

        assertTrue(text.startsWith("fLaC"))
        assertTrue(text.contains("TITLE=Bargad"))
        assertTrue(text.contains("ARTIST=Arpit Bala"))
        assertTrue(text.contains("ISRC=INABC2400001"))
        assertTrue(text.contains("LYRICS=[00:05.00]Hello world"))
        assertTrue(text.contains("image/png"))

        val tail = tagged.copyOfRange(tagged.size - audioPayload.size, tagged.size)
        assertEquals(audioPayload.toList(), tail.toList())
    }

    @Test
    fun embedsMp3Id3v23FramesWithApicAndUslt() {
        val mpegPayload = byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x64, 0x12, 0x34)
        val meta = AudioTagMetadata(
            title = "Careless Whisper",
            artist = "George Michael",
            album = "Make It Big",
            year = 1984
        )
        val tagged = AudioMetadataTagger.embedMp3Bytes(mpegPayload, meta, fakePng, "[00:10.50]I feel so unsure")

        assertEquals("ID3", String(tagged, 0, 3, Charsets.ISO_8859_1))
        assertEquals(3, tagged[3].toInt())
        val rawStr = String(tagged, Charsets.ISO_8859_1)
        assertTrue(rawStr.contains("TIT2"))
        assertTrue(rawStr.contains("TPE1"))
        assertTrue(rawStr.contains("TALB"))
        assertTrue(rawStr.contains("TYER"))
        assertTrue(rawStr.contains("USLT"))
        assertTrue(rawStr.contains("APIC"))
        assertTrue(rawStr.contains("image/png"))

        val tail = tagged.copyOfRange(tagged.size - mpegPayload.size, tagged.size)
        assertEquals(mpegPayload.toList(), tail.toList())
    }

    @Test
    fun embedsM4aMetadataAndPatchesStcoWhenMoovPrecedesMdat() {
        fun box(type: String, payload: ByteArray): ByteArray {
            return ByteBuffer.allocate(8 + payload.size).order(ByteOrder.BIG_ENDIAN)
                .putInt(8 + payload.size)
                .put(type.toByteArray(Charsets.ISO_8859_1))
                .put(payload)
                .array()
        }

        val stcoPayload = ByteBuffer.allocate(12).order(ByteOrder.BIG_ENDIAN)
            .putInt(0)
            .putInt(1)
            .putInt(100)
            .array()
        val stbl = box("stbl", box("stco", stcoPayload))
        val minf = box("minf", stbl)
        val mdia = box("mdia", minf)
        val trak = box("trak", mdia)
        val moov = box("moov", trak)
        val ftyp = box("ftyp", "M4A \u0000\u0000\u0000\u0000M4A ".toByteArray(Charsets.ISO_8859_1))
        val mdat = box("mdat", ByteArray(32) { 0x55 })

        val raw = ByteArrayOutputStream().apply { write(ftyp); write(moov); write(mdat) }.toByteArray()
        val tagged = AudioMetadataTagger.embedM4aBytes(
            raw,
            AudioTagMetadata(title = "Test Song", artist = "Test Artist", album = "Test Album"),
            fakePng,
            "[00:01.00]Line"
        )
        val delta = tagged.size - raw.size
        assertTrue("Expected moov to grow with metadata", delta > 0)

        val stcoEntryPos = ftyp.size + 8 * 6 + 8
        val patchedOffset = ByteBuffer.wrap(tagged, stcoEntryPos, 4).order(ByteOrder.BIG_ENDIAN).int
        assertEquals(100 + delta, patchedOffset)
    }

    @Test
    fun formatsSyncedLyricsToLrc() {
        val data = LyricsData(
            syncedLines = listOf(
                LyricLine(timestampMs = 5_240L, text = "First line"),
                LyricLine(timestampMs = 65_080L, text = "Second line")
            ),
            source = LyricsSource.LYRICS_PLUS
        )
        assertEquals("[00:05.24]First line\n[01:05.08]Second line", AudioMetadataTagger.formatLyricsToLrc(data))
    }

    @Test
    fun cleansReelEditAndTrailingArtistFromCrossSourceTitle() {
        assertEquals(
            "Rakh Lo Tum Chupake",
            AddonClient.cleanQueryTitle("Rakh Lo Tum Chupake (Reel Edit) Arpit Bala", "Arpit Bala")
        )
    }
}
