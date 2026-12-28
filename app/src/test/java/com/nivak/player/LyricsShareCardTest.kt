package com.nivak.player

import androidx.compose.ui.graphics.Color
import com.nivak.player.domain.model.LyricLine
import com.nivak.player.ui.player.LyricsShareMediaMode
import com.nivak.player.ui.player.LyricsShareVideoBackground
import com.nivak.player.ui.player.buildLyricsShareLines
import com.nivak.player.ui.player.buildShareTimeline
import com.nivak.player.ui.player.isShareRtl
import com.nivak.player.ui.player.pickSolidCoverColorInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsShareCardTest {

    @Test
    fun buildLyricsShareLinesPreservesOrderAndInsertsGapMarker() {
        val synced = listOf(
            LyricLine(timestampMs = 1_000L, text = "Boy, I'm tryna meet your mama"),
            LyricLine(timestampMs = 3_000L, text = "On a Sunday"),
            LyricLine(timestampMs = 5_000L, text = "Then make a lotta love"),
            LyricLine(timestampMs = 7_500L, text = "On a Monday"),
            LyricLine(timestampMs = 10_000L, text = "Never need no")
        )

        // Select indices 1, 2, 4 (skipping index 3 -> expects gap marker before index 4)
        val built = buildLyricsShareLines(
            syncedLines = synced,
            selectedIndices = setOf(4, 1, 2),
            songDurationMs = 14_000L
        )

        assertEquals(4, built.size)
        assertEquals("On a Sunday", built[0].text)
        assertFalse(built[0].isGap)
        assertEquals("Then make a lotta love", built[1].text)
        assertFalse(built[1].isGap)
        assertTrue(built[2].isGap)
        assertEquals("(...)", built[2].text)
        assertEquals("Never need no", built[3].text)
        assertFalse(built[3].isGap)
    }

    @Test
    fun buildShareTimelineMergesConsecutiveSegmentsAndTracksClock() {
        val synced = listOf(
            LyricLine(timestampMs = 1_000L, text = "Line A"),
            LyricLine(timestampMs = 3_000L, text = "Line B"),
            LyricLine(timestampMs = 6_000L, text = "Line C"),
            LyricLine(timestampMs = 10_000L, text = "Line D")
        )

        val picked = buildLyricsShareLines(
            syncedLines = synced,
            selectedIndices = setOf(0, 1, 3),
            songDurationMs = 13_500L
        )
        val timeline = buildShareTimeline(picked)
        assertNotNull(timeline)
        timeline!!

        // Line 0 (1000..3000), Line 1 (3000..6000), Gap (6000..10000), Line 3 (10000..13500) -> 12.5s
        assertEquals(12_500L, timeline.durationMs)
        assertEquals(1_000L, timeline.trackMsAt(0L))
        assertEquals(4_000L, timeline.trackMsAt(3_000_000L))
        assertEquals(13_500L, timeline.trackMsAt(99_000_000L))
    }

    @Test
    fun unsyncedPlainLinesBuildStillShareWithoutTimeline() {
        val built = buildLyricsShareLines(
            syncedLines = emptyList(),
            selectedIndices = setOf(0, 2),
            plainLines = listOf("First verse", "Middle verse", "Chorus line")
        )

        assertEquals(3, built.size)
        assertEquals("First verse", built[0].text)
        assertTrue(built[1].isGap)
        assertEquals("Chorus line", built[2].text)
        assertNull(buildShareTimeline(built))
    }

    @Test
    fun detectsRtlAndPicksBoundedSolidCoverColor() {
        assertTrue(isShareRtl("مرحبا بكم في الموسيقى"))
        assertFalse(isShareRtl("Switching them positions for you"))

        val bg = pickSolidCoverColorInt(null, listOf(Color(0xFF4C7A68), Color(0xFF1A2520)))
        assertTrue(bg != 0)
        assertEquals(3, LyricsShareVideoBackground.entries.size)
        assertEquals(2, LyricsShareMediaMode.entries.size)
    }
}
