package com.nivak.player

import com.nivak.player.data.discord.DiscordConstants
import com.nivak.player.data.discord.discordAudioQualityLine
import com.nivak.player.data.scrobbling.LastFmClient
import com.nivak.player.data.scrobbling.LastFmException
import com.nivak.player.data.scrobbling.PendingScrobble
import com.nivak.player.data.scrobbling.ScrobbleDelivery
import com.nivak.player.data.scrobbling.ScrobbleOutbox
import com.nivak.player.data.scrobbling.ScrobbleProvider
import com.nivak.player.data.scrobbling.ScrobbleRetryManager
import com.nivak.player.data.scrobbling.ScrobbleManager
import com.nivak.player.data.scrobbling.ScrobbleStore
import com.nivak.player.data.scrobbling.primaryArtist
import com.nivak.player.domain.model.AudioPipelineTelemetry
import com.nivak.player.domain.model.LyricLine
import com.nivak.player.domain.model.LyricWord
import com.nivak.player.domain.model.Song
import com.nivak.player.ui.player.buildLyricsShareLines
import com.nivak.player.ui.player.buildShareTimeline
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntegrationsAndLyricsRegressionTest {

    @Test
    fun buildLyricsShareLines_consecutiveSelectedLinesMergeContinuousAudioDespiteSungUntilGap() {
        val synced = listOf(
            LyricLine(
                timestampMs = 10_000L,
                text = "First line sung",
                sungUntilMs = 12_200L,
                words = listOf(LyricWord(10_000L, 12_200L, "First line sung"))
            ),
            LyricLine(
                timestampMs = 14_500L,
                text = "Second line right after",
                sungUntilMs = 17_000L,
                words = listOf(LyricWord(14_500L, 17_000L, "Second line right after"))
            ),
            LyricLine(
                timestampMs = 19_000L,
                text = "Third line",
                sungUntilMs = 21_500L
            )
        )

        val picked = buildLyricsShareLines(
            syncedLines = synced,
            selectedIndices = setOf(0, 1),
            songDurationMs = 60_000L
        )
        assertEquals(2, picked.size)
        // Must end right at 14_500L (next line start), NOT 12_200L, so audio between lines isn't trimmed.
        assertEquals(14_500L, picked[0].endMs)
        // Last selected line keeps its sungUntilMs when not continuing to another selected line.
        assertEquals(17_000L, picked[1].endMs)

        val timeline = buildShareTimeline(picked)
        assertNotNull(timeline)
        assertEquals(1, timeline!!.segments.size)
        assertEquals(10_000L to 17_000L, timeline.segments.first())
    }

    @Test
    fun buildLyricsShareLines_skippedLineInsertsGapAndSplitsSegments() {
        val synced = listOf(
            LyricLine(timestampMs = 5_000L, text = "Line A", sungUntilMs = 7_500L),
            LyricLine(timestampMs = 8_000L, text = "Skipped", sungUntilMs = 10_000L),
            LyricLine(timestampMs = 11_000L, text = "Line C", sungUntilMs = 13_500L)
        )

        val picked = buildLyricsShareLines(syncedLines = synced, selectedIndices = setOf(0, 2))
        assertEquals(3, picked.size)
        assertTrue(picked[1].isGap)
        assertEquals(7_500L, picked[0].endMs)
        assertEquals(13_500L, picked[2].endMs)
    }

    @Test
    fun lastFm_signatureExcludesFormatAndSortsKeysDeterministically() {
        val params = LastFmClient.buildSignedFormParams(
            method = "track.scrobble",
            apiKey = "testKey123",
            secret = "mySecret",
            sessionKey = "sk999",
            extra = mapOf(
                "track[0]" to "Best Friend",
                "artist[0]" to "Arpit Bala",
                "timestamp[0]" to "1700000000"
            )
        )
        // Expected raw concatenation in alphabetical key order:
        // api_keytestKey123artist[0]Arpit Balamethodtrack.scrobblesksk999timestamp[0]1700000000track[0]Best FriendmySecret
        val sig = LastFmClient.computeApiSignature(
            mapOf(
                "api_key" to "testKey123",
                "artist[0]" to "Arpit Bala",
                "method" to "track.scrobble",
                "sk" to "sk999",
                "timestamp[0]" to "1700000000",
                "track[0]" to "Best Friend"
            ),
            secret = "mySecret"
        )
        assertEquals(sig, params["api_sig"])
        assertEquals("json", params["format"])
    }

    @Test
    fun primaryArtist_preservesAcDcAndStripsSeparators() {
        assertEquals("AC/DC", "AC/DC".primaryArtist())
        assertEquals("Arpit Bala", "Arpit Bala, Foosie Gang".primaryArtist())
        assertEquals("Baby Jean", "Baby Jean & RXZOR".primaryArtist())
    }

    @Test
    fun scrobbleOutbox_persistsDedupsAndRetriesCleanly() = runTest {
        var backing: String? = null
        val store = object : ScrobbleStore {
            override fun read(): String? = backing
            override fun write(text: String) { backing = text }
        }
        var clock = 1_000_000L
        val outbox = ScrobbleOutbox(store = store, nowMs = { clock }, jitter = { 0L })

        val e1 = PendingScrobble(
            provider = ScrobbleProvider.LASTFM,
            account = "lastfm:tester",
            artist = "Arpit Bala",
            track = "Best Friend",
            timestampSeconds = 1_700_000_000L
        )
        assertTrue(outbox.enqueue(e1))
        assertTrue(outbox.enqueue(e1.copy(album = "Updated Album")))
        assertEquals(1, outbox.pendingCount())

        var calls = 0
        val res1 = outbox.drain(setOf("lastfm:tester")) {
            calls++
            if (calls == 1) ScrobbleDelivery.Transient("timeout") else ScrobbleDelivery.Sent
        }
        assertEquals(0, res1.sent)
        assertEquals(1, res1.retrying)
        assertEquals(1, outbox.pendingCount())

        // Still backed off -> 0 sent
        val resBeforeBackoff = outbox.drain(setOf("lastfm:tester")) { ScrobbleDelivery.Sent }
        assertEquals(0, resBeforeBackoff.sent)

        // Advance past 30s backoff -> delivers and clears queue
        clock += 35_000L
        val res2 = outbox.drain(setOf("lastfm:tester")) { ScrobbleDelivery.Sent }
        assertEquals(1, res2.sent)
        assertEquals(0, outbox.pendingCount())

        assertTrue(ScrobbleRetryManager.classifyLastFm(LastFmException(29, "Rate limit")) is ScrobbleDelivery.Transient)
        assertTrue(ScrobbleRetryManager.classifyLastFm(LastFmException(9, "Invalid session")) is ScrobbleDelivery.Permanent)
        assertEquals(90_000L, ScrobbleManager.computeRequiredPlayMs(180, 0.5f, 180))
        assertEquals(180_000L, ScrobbleManager.computeRequiredPlayMs(600, 0.5f, 180))
    }

    @Test
    fun discordPreviewDefaultsAndVariableFormattingMatchSpec() {
        val defSong = DiscordConstants.previewDefaultSong()
        assertEquals("Best Friend", defSong.title)
        assertEquals("Arpit Bala", defSong.artist)
        assertEquals("https://music.youtube.com/watch?v=dfWBmrc3ZQQ", DiscordConstants.watchUrl(defSong))
        assertEquals("https://github.com/Not-Ybhav/Nivak-Music", DiscordConstants.PROJECT_URL)
        assertEquals("Visit Nivak", DiscordConstants.DEFAULT_BUTTON_2)

        assertEquals(
            "Best Friend — Arpit Bala",
            DiscordConstants.resolveVariables("{song_name} — {artist_name}", defSong)
        )
        val longBtn = DiscordConstants.formatButtonLabel("{song_name} — 123456789012345678901234567890", "Listen", defSong)
        assertTrue(longBtn.codePointCount(0, longBtn.length) <= DiscordConstants.BUTTON_LABEL_MAX_CODEPOINTS)
        assertTrue(longBtn.endsWith("…"))

        val single = defSong.copy(album = "")
        assertEquals("Fallback", DiscordConstants.formatButtonLabel("{album_name}", "Fallback", single))

        val hiresTel = AudioPipelineTelemetry(
            inputMimeType = "audio/flac",
            inputSampleRateHz = 96_000,
            inputBitDepth = 24,
            inputChannelCount = 2
        )
        val line = discordAudioQualityLine(defSong, hiresTel)
        assertNotNull(line)
        assertTrue(line!!.contains("Hi-Res Lossless"))
        assertTrue(line.contains("24-bit"))
        assertTrue(line.contains("96 kHz"))

        val lossyLow = discordAudioQualityLine(
            defSong,
            AudioPipelineTelemetry(inputMimeType = "audio/opus", inputBitrateBps = 128_000, inputSampleRateHz = 48_000)
        )
        assertEquals("OPUS · 128 kbps · 48 kHz", lossyLow)

        val unknownSong = defSong.copy(codec = "", bitrateKbps = 0, sampleRateHz = 0, bitDepth = 0)
        assertNull(discordAudioQualityLine(unknownSong, AudioPipelineTelemetry()))
        assertFalse(defSong.title.isBlank())
    }
}
