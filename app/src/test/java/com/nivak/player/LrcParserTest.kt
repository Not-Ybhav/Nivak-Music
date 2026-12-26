package com.nivak.player

import com.google.common.truth.Truth.assertThat
import com.nivak.player.domain.lyrics.LrcParser
import com.nivak.player.domain.model.LyricsSource
import org.junit.Test

class LrcParserTest {

    @Test
    fun parsesSyncedLrcWithOffsetAndMultiTimestamps() {
        val raw = """
            [ti:Sample Song]
            [ar:Test Artist]
            [offset:0]
            [00:10.50]First line
            [00:20.00][00:40.00]Repeated chorus
            [01:05.250]Final verse
        """.trimIndent()

        val parsed = LrcParser.parse(raw, LyricsSource.SIDECAR_LRC)
        assertThat(parsed.isSynced).isTrue()
        assertThat(parsed.source).isEqualTo(LyricsSource.SIDECAR_LRC)
        assertThat(parsed.syncedLines).hasSize(4)
        assertThat(parsed.syncedLines[0].timestampMs).isEqualTo(10_500L)
        assertThat(parsed.syncedLines[0].text).isEqualTo("First line")
        assertThat(parsed.syncedLines[2].timestampMs).isEqualTo(40_000L)
        assertThat(parsed.syncedLines[3].timestampMs).isEqualTo(65_250L)

        val activeAt25s = LrcParser.findActiveLineIndex(parsed.syncedLines, 25_000L)
        assertThat(activeAt25s).isEqualTo(1)
    }

    @Test
    fun parsesPlainTextLyricsWhenNoTimestamps() {
        val raw = "Line one\nLine two\n\nChorus line"
        val parsed = LrcParser.parse(raw, LyricsSource.EMBEDDED)
        assertThat(parsed.isSynced).isFalse()
        assertThat(parsed.hasLyrics).isTrue()
        assertThat(parsed.plainText).contains("Chorus line")
    }

    @Test
    fun parsesEnhancedWordByWordLrc() {
        val raw = "[00:05.00]<00:05.00>Hello <00:05.45>world <00:05.90>tonight\n[00:07.20]Next line"
        val parsed = LrcParser.parse(raw, LyricsSource.LRCLIB_SYNCED)
        assertThat(parsed.isSynced).isTrue()
        assertThat(parsed.hasWordSync).isTrue()
        assertThat(parsed.syncedLines[0].text).isEqualTo("Hello world tonight")
        assertThat(parsed.syncedLines[0].words).hasSize(3)
        assertThat(parsed.syncedLines[0].words[0].text).isEqualTo("Hello")
        assertThat(parsed.syncedLines[0].words[1].startMs).isEqualTo(5_450L)
        assertThat(parsed.syncedLines[0].words[2].endMs).isEqualTo(7_200L)
    }

    @Test
    fun parsesTtmlWordByWordLyrics() {
        val ttml = """
            <tt xmlns="http://www.w3.org/ns/ttml">
              <body><div>
                <p begin="00:12.000" end="00:14.500">
                  <span begin="00:12.000" end="00:12.600">Blinding</span>
                  <span begin="00:12.650" end="00:13.400">lights</span>
                  <span begin="00:13.500" end="00:14.500">tonight</span>
                </p>
              </div></body>
            </tt>
        """.trimIndent()
        val lines = com.nivak.player.domain.lyrics.TtmlParser.parse(ttml)
        assertThat(lines).hasSize(1)
        assertThat(lines[0].hasWordSync).isTrue()
        assertThat(lines[0].words).hasSize(3)
        assertThat(lines[0].words[1].text).isEqualTo("lights")
        assertThat(lines[0].words[1].startMs).isEqualTo(12_650L)
        assertThat(lines[0].words[2].endMs).isEqualTo(14_500L)
    }

    @Test
    fun emptyInput_returnsNone() {
        val parsed = LrcParser.parse("   ", LyricsSource.NONE)
        assertThat(parsed.hasLyrics).isFalse()
        assertThat(parsed.source).isEqualTo(LyricsSource.NONE)
    }

    @Test
    fun mergesHindiSyllableSpansInTtmlWithoutDisassemblingWords() {
        val ttml = """
            <tt xmlns="http://www.w3.org/ns/ttml">
              <body><div>
                <p begin="00:05.000" end="00:07.500">
                  <span begin="00:05.000" end="00:05.400">हम</span><span begin="00:05.400" end="00:05.800">न</span><span begin="00:05.800" end="00:06.200">वा</span> <span begin="00:06.300" end="00:06.900">मे</span><span begin="00:06.900" end="00:07.500">रे</span>
                </p>
              </div></body>
            </tt>
        """.trimIndent()
        val lines = com.nivak.player.domain.lyrics.TtmlParser.parse(ttml)
        assertThat(lines).hasSize(1)
        assertThat(lines[0].words.map { it.text }).containsExactly("हमनवा", "मेरे").inOrder()
        assertThat(lines[0].words[0].startMs).isEqualTo(5_000L)
        assertThat(lines[0].words[0].endMs).isEqualTo(6_200L)
    }

    @Test
    fun mergesHindiEnhancedLrcSyllablesWithoutSpaces() {
        val raw = "[00:10.00]<00:10.00>ते<00:10.30>री <00:10.50>मे<00:10.80>री\n[00:12.00]अगली"
        val parsed = LrcParser.parse(raw, LyricsSource.LRCLIB_SYNCED)
        assertThat(parsed.syncedLines[0].words.map { it.text }).containsExactly("तेरी", "मेरी").inOrder()
    }
}
