package com.nivak.player

import com.nivak.player.domain.lyrics.TtmlParser
import com.nivak.player.domain.model.LyricAlignment
import com.nivak.player.domain.model.LyricsStyleMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppleMusicLyricsAndTtmlTest {

    @Test
    fun duetAndGroupAgentsAlignLeftRightCenterWithoutGuessing() {
        val ttml = """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata">
              <head>
                <metadata>
                  <ttm:agent xml:id="v1" type="person" />
                  <ttm:agent xml:id="v2" type="person" />
                  <ttm:agent xml:id="v3" type="person" />
                  <ttm:agent xml:id="v1000" type="group" />
                </metadata>
              </head>
              <body>
                <div>
                  <p begin="00:08.000" end="00:11.000" ttm:agent="v1">First singer line</p>
                  <p begin="00:12.000" end="00:15.000" ttm:agent="v2">Second singer line</p>
                  <p begin="00:16.000" end="00:19.000" ttm:agent="v1000">Together chorus line</p>
                  <p begin="00:20.000" end="00:23.000" ttm:agent="v3">Third singer stays consistent</p>
                  <p begin="00:24.000" end="00:27.000" ttm:agent="v3">Third singer again same side</p>
                </div>
              </body>
            </tt>
        """.trimIndent()

        val lines = TtmlParser.parse(ttml)
        assertEquals(5, lines.size)
        assertEquals(LyricAlignment.LEFT, lines[0].alignment)
        assertEquals(LyricAlignment.RIGHT, lines[1].alignment)
        assertEquals(LyricAlignment.CENTER, lines[2].alignment)
        // Third singer gets pinned consistently to one side across lines
        assertEquals(lines[3].alignment, lines[4].alignment)
        assertEquals(LyricAlignment.LEFT, lines[3].alignment)
    }

    @Test
    fun linesWithoutAgentTagAlwaysAlignLeft() {
        val ttml = """
            <tt xmlns="http://www.w3.org/ns/ttml">
              <body><div>
                <p begin="00:05.000" end="00:08.000">Unattributed verse line</p>
                <p begin="00:09.000" end="00:12.000">Another line without agent</p>
              </div></body>
            </tt>
        """.trimIndent()

        val lines = TtmlParser.parse(ttml)
        assertEquals(2, lines.size)
        assertNull(lines[0].agentId)
        assertEquals(LyricAlignment.LEFT, lines[0].alignment)
        assertEquals(LyricAlignment.LEFT, lines[1].alignment)
    }

    @Test
    fun extractsBackgroundVocalsSyllablesAndTranslations() {
        val ttml = """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata" xmlns:itunes="http://music.apple.com/lyric-ttml-internal">
              <head>
                <metadata>
                  <iTunesMetadata xmlns="http://music.apple.com/lyric-ttml-internal">
                    <translations>
                      <translation xml:lang="en">
                        <text for="L1">Keep running <span ttm:role="x-bg">(oh yeah)</span></text>
                      </translation>
                    </translations>
                  </iTunesMetadata>
                </metadata>
              </head>
              <body>
                <div>
                  <p begin="00:10.000" end="00:14.000" itunes:key="L1">
                    <span begin="00:10.000" end="00:10.400">Run</span><span begin="00:10.400" end="00:10.900">ning </span>
                    <span begin="00:11.000" end="00:11.800">fast</span>
                    <span ttm:role="x-bg"><span begin="00:12.000" end="00:12.800">oh </span><span begin="00:12.800" end="00:13.800">yeah</span></span>
                  </p>
                </div>
              </body>
            </tt>
        """.trimIndent()

        val lines = TtmlParser.parse(ttml)
        assertEquals(1, lines.size)
        val line = lines[0]

        // Main lead text & words must NOT include x-bg duplicate tokens
        assertEquals(listOf("Running", "fast"), line.words.map { it.text })
        // Granular syllables preserve isPart boundary for partial syllables
        assertEquals(3, line.syllables.size)
        assertTrue(line.syllables[0].isPart) // "Run" joins "ning"
        assertFalse(line.syllables[1].isPart)

        // Background vocals preserved separately under lead line
        assertTrue(line.hasBackgroundVocals)
        assertEquals("oh yeah", line.backgroundText)
        assertEquals(listOf("oh", "yeah"), line.backgroundWords.map { it.text })

        // Translations split cleanly into lead + background
        assertEquals("Keep running", line.translation)
        assertEquals("(oh yeah)", line.backgroundTranslation)
    }

    @Test
    fun findsInstrumentalGapsAtLeast7Seconds() {
        val ttml = """
            <tt xmlns="http://www.w3.org/ns/ttml">
              <body><div>
                <p begin="00:08.500" end="00:11.000">Intro came after 8.5s</p>
                <p begin="00:22.000" end="00:25.000">Long 11s solo gap before this</p>
              </div></body>
            </tt>
        """.trimIndent()

        val lines = TtmlParser.parse(ttml)
        val gaps = TtmlParser.findInstrumentalGaps(lines)
        assertEquals(2, gaps.size)
        assertEquals(0, gaps[0].insertBeforeIndex)
        assertEquals(0L, gaps[0].gapStartMs)
        assertEquals(8_500L, gaps[0].gapEndMs)
        assertEquals(1, gaps[1].insertBeforeIndex)
        assertEquals(11_000L, gaps[1].gapStartMs)
        assertEquals(22_000L, gaps[1].gapEndMs)
    }

    @Test
    fun appleMusicIsDefaultOnlyWhenPreferenceUnset() {
        assertEquals(LyricsStyleMode.APPLE_MUSIC, LyricsStyleMode.fromStored(null))
        assertEquals(LyricsStyleMode.MINIMAL, LyricsStyleMode.fromStored(LyricsStyleMode.MINIMAL.name))
        assertEquals(LyricsStyleMode.CENTERED, LyricsStyleMode.fromStored(LyricsStyleMode.CENTERED.name))
        assertEquals(LyricsStyleMode.BUBBLE, LyricsStyleMode.fromStored(LyricsStyleMode.BUBBLE.name))
    }
}
