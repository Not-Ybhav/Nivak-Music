package com.nivak.player

import com.nivak.player.data.addons.AudioMetadataTagger
import com.nivak.player.data.addons.AudioTagMetadata
import com.nivak.player.data.scanner.AudioMetadataParser
import com.nivak.player.data.streaming.TdLibChatItem
import com.nivak.player.ui.player.computePastelBubbleHsv
import com.nivak.player.ui.player.computeSupernovaArcFraction
import com.nivak.player.ui.settings.prioritizeAddedTelegramChats
import com.nivak.player.ui.theme.computeSoftenedHsl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class NivakEnhancementsTest {

    private val parser = AudioMetadataParser()

    @Test
    fun extractsEmbeddedLyricsFromTaggedFlacBytes() {
        val streamInfo = ByteArray(34) { 0x11 }
        val audioPayload = byteArrayOf(0xFF.toByte(), 0xF8.toByte(), 0x01, 0x02)
        val rawFlac = ByteArrayOutputStream().apply {
            write("fLaC".toByteArray(Charsets.ISO_8859_1))
            write(0x80)
            write(0x00); write(0x00); write(34)
            write(streamInfo)
            write(audioPayload)
        }.toByteArray()

        val lrc = "[00:05.00]Hello world\n[00:10.00]Offline lyrics work"
        val tagged = AudioMetadataTagger.embedFlacBytes(
            input = rawFlac,
            meta = AudioTagMetadata(title = "Song", artist = "Artist"),
            coverBytes = null,
            lyricsText = lrc
        )

        val extracted = parser.extractEmbeddedLyricsFromBytes("flac", tagged)
        assertEquals(lrc, extracted)
    }

    @Test
    fun extractsEmbeddedLyricsFromTaggedMp3Bytes() {
        val audioFrames = byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00)
        val lrc = "[00:01.00]Line one\n[00:04.50]Line two"
        val tagged = AudioMetadataTagger.embedMp3Bytes(
            input = audioFrames,
            meta = AudioTagMetadata(title = "Track", artist = "Band"),
            coverBytes = null,
            lyricsText = lrc
        )

        val extracted = parser.extractEmbeddedLyricsFromBytes("mp3", tagged)
        assertEquals(lrc, extracted)
    }

    @Test
    fun extractsEmbeddedLyricsFromOpusAndOggVorbisTags() {
        val commentText = "LYRICS=[00:02.00]Opus embedded line"
        val vendor = "Nivak".toByteArray(Charsets.UTF_8)
        val commentBytes = commentText.toByteArray(Charsets.UTF_8)
        val out = ByteArrayOutputStream().apply {
            write("OggS".toByteArray(Charsets.US_ASCII))
            write(ByteArray(24))
            write("OpusTags".toByteArray(Charsets.US_ASCII))
            write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(vendor.size).array())
            write(vendor)
            write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(1).array())
            write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(commentBytes.size).array())
            write(commentBytes)
        }.toByteArray()

        val extracted = parser.extractEmbeddedLyricsFromBytes("opus", out)
        assertEquals("[00:02.00]Opus embedded line", extracted)
    }

    @Test
    fun computesSupernovaArcFractionAccurately() {
        // 108 degrees (cos=-0.309, sin=0.951) -> start (~0f)
        val start = computeSupernovaArcFraction(-0.309f, 0.951f)
        assertEquals(0f, start, 0.03f)

        // 270 degrees (straight up: dx=0, dy=-1) -> midpoint (~0.5f)
        val mid = computeSupernovaArcFraction(0f, -1f)
        assertEquals(0.5f, mid, 0.02f)

        // 72 degrees (cos=0.309, sin=0.951) -> end (~1.0f)
        val end = computeSupernovaArcFraction(0.309f, 0.951f)
        assertEquals(1f, end, 0.03f)
    }

    @Test
    fun prioritizesAddedTdlibChannelsFirstInList() {
        val chats = listOf(
            TdLibChatItem(id = 1L, title = "Saved Messages", isChannel = false, isSavedMessages = true),
            TdLibChatItem(id = 2L, title = "Alpha Music", isChannel = true, isSavedMessages = false),
            TdLibChatItem(id = 3L, title = "Zeta FLAC", isChannel = true, isSavedMessages = false),
            TdLibChatItem(id = 4L, title = "General Group", isChannel = false, isSavedMessages = false)
        )

        val ordered = prioritizeAddedTelegramChats(chats, addedChannelIdsInOrder = listOf(3L, 2L))
        assertNotNull(ordered)
        assertEquals(listOf(3L, 2L, 1L, 4L), ordered.map { it.id })
    }

    @Test
    fun softensHarshGreenIntoEmeraldTealAndNeonPinkIntoBabyPink() {
        val (emHue, emSat, emLight) = computeSoftenedHsl(
            hue = 120f,
            saturation = 0.98f,
            lightness = 0.52f,
            isDark = true,
            slotIndex = 0
        )
        assertEquals(true, emHue in 148f..170f)
        assertEquals(true, emSat <= 0.48f)
        assertEquals(true, emLight in 0.26f..0.44f)

        val (pinkHue, pinkSat, pinkVal) = computePastelBubbleHsv(
            hue = 330f,
            saturation = 0.95f,
            value = 0.95f
        )
        assertEquals(330f, pinkHue, 0.1f)
        assertEquals(true, pinkSat in 0.22f..0.38f)
        assertEquals(true, pinkVal in 0.86f..0.95f)
    }
}
