package com.nivak.player

import com.google.common.truth.Truth.assertThat
import com.nivak.player.data.lyrics.LrcLibClient
import com.nivak.player.data.lyrics.MultiSourceLyricsClient
import com.nivak.player.domain.lyrics.TtmlParser
import com.nivak.player.domain.model.LyricsProvider
import com.nivak.player.domain.model.LyricsSource
import com.nivak.player.domain.model.MusicChangeTransition
import com.nivak.player.widget.WidgetInsightsState
import com.nivak.player.widget.WidgetJsonCodec
import com.nivak.player.widget.WidgetMediaItem
import com.nivak.player.widget.chooseResponsiveColumns
import org.junit.Test

class LyricsExpansionAndWidgetTest {

    private val client = MultiSourceLyricsClient(LrcLibClient())

    @Test
    fun ttmlParser_escapesBareAmpersandsAndSkipsTranslitRoles() {
        val rawTtml = """
            <?xml version="1.0" encoding="utf-8"?>
            <tt xmlns:ttm="http://www.w3.org/ns/ttml#metadata">
              <head><metadata><agent xml:id="v1" type="person"/></metadata></head>
              <body><div>
                <p begin="00:01.000" end="00:05.000" ttm:agent="v1">
                  <span begin="00:01.000" end="00:02.500">You </span>
                  <span begin="00:02.500" end="00:03.500">& </span>
                  <span begin="00:03.500" end="00:05.000">Me</span>
                  <span ttm:role="x-roman">yuu ando mii</span>
                </p>
              </div></body>
            </tt>
        """.trimIndent()

        val parsed = TtmlParser.parse(rawTtml)
        assertThat(parsed).hasSize(1)
        assertThat(parsed[0].text).isEqualTo("You & Me")
        assertThat(parsed[0].words.map { it.text }).containsExactly("You", "&", "Me").inOrder()
    }

    @Test
    fun multiSource_parsesUnisonTtmlAndKuGouNormalization() {
        val unisonJson = """
            {"success":true,"data":{"id":42,"format":"ttml","lyrics":"<tt><body><div><p begin=\"1.0s\" end=\"3.0s\"><span begin=\"1.0s\" end=\"2.0s\">Hello </span><span begin=\"2.0s\" end=\"3.0s\">world</span></p></div></body></tt>"}}
        """.trimIndent()
        val parsedUnison = client.parseUnisonResponse(unisonJson)
        assertThat(parsedUnison).isNotNull()
        assertThat(parsedUnison!!.source).isEqualTo(LyricsSource.UNISON)
        assertThat(parsedUnison.hasWordSync).isTrue()
        assertThat(parsedUnison.syncedLines.first().text).isEqualTo("Hello world")

        val rawKuGou = """
            [00:00.50]Song: Kalyani
            [00:01.20]Lyricist: Test Writer
            [00:12.40]First real lyric line
            [00:18.90]Second real lyric line
        """.trimIndent()
        val normalized = client.normalizeKuGouLrc(rawKuGou)
        assertThat(normalized).doesNotContain("Lyricist:")
        assertThat(normalized).contains("[00:12.40]First real lyric line")
        assertThat(normalized).contains("[00:18.90]Second real lyric line")
    }

    @Test
    fun multiSource_unicodeNormalizationPreservesIndicScripts() {
        val hindi = client.normalizeUnicode("कल्याणी (From \"Movie\")")
        assertThat(hindi).contains("कल्याण")
    }

    @Test
    fun allRequestedLyricsProvidersPresentAndEnabledByDefault() {
        val names = LyricsProvider.entries.map { it.name }.toSet()
        assertThat(names).containsAtLeast(
            "BETTER_LYRICS",
            "UNISON",
            "BINI_LYRICS",
            "LYRICS_PLUS",
            "LRC_RED",
            "SIMP_MUSIC",
            "KUGOU",
            "MEGALOBIZ",
            "LRCLIB",
            "GENIUS"
        )
        assertThat(LyricsProvider.defaultEnabled).containsExactlyElementsIn(names)
    }

    @Test
    fun appleMusicBlendTransitionRoundTrips() {
        assertThat(MusicChangeTransition.fromStored("APPLE_MUSIC_BLEND"))
            .isEqualTo(MusicChangeTransition.APPLE_MUSIC_BLEND)
    }

    @Test
    fun widgetJsonAndResponsiveColumnsBehaveProperly() {
        val items = listOf(
            WidgetMediaItem(id = "10", title = "Kalyani", subtitle = "ARJN", queueIndex = 2),
            WidgetMediaItem(id = "11", title = "One Kiss", subtitle = "Calvin Harris", queueIndex = 3)
        )
        val encoded = WidgetJsonCodec.encodeMediaItems(items)
        val decoded = WidgetJsonCodec.decodeMediaItems(encoded)
        assertThat(decoded).isEqualTo(items)

        val insights = WidgetInsightsState(
            listeningTime = "4h 12m",
            totalPlays = "128",
            topSongSummary = "Top song: Kalyani • ARJN (19 plays)",
            topArtists = listOf("ARJN", "Calvin Harris"),
            topGenres = listOf("Indie", "Pop"),
            recommendations = listOf("Kalyani — ARJN")
        )
        assertThat(WidgetJsonCodec.decodeInsights(WidgetJsonCodec.encodeInsights(insights))).isEqualTo(insights)

        assertThat(chooseResponsiveColumns(availableWidthDp = 120f)).isEqualTo(1)
        assertThat(chooseResponsiveColumns(availableWidthDp = 220f)).isEqualTo(3)
        assertThat(chooseResponsiveColumns(availableWidthDp = 340f)).isEqualTo(4)
    }
}
