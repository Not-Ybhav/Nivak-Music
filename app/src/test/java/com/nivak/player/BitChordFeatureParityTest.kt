package com.nivak.player

import com.nivak.player.domain.model.AppSettings
import com.nivak.player.domain.model.AutoMixPerformanceMode
import com.nivak.player.domain.model.DownloadQualityOption
import com.nivak.player.domain.model.HomeSectionItem
import com.nivak.player.domain.model.LyricLine
import com.nivak.player.domain.model.OutputPrecisionMode
import com.nivak.player.domain.player.BestPartAnalyzer
import com.nivak.player.player.audio.NivakLoudnessAudioProcessor
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BitChordFeatureParityTest {

    private fun buildNextAnswerJson(markers: List<Float>, markerType: String = "MARKER_TYPE_HEATMAP"): String {
        val segment = 2_400L
        val markerArr = JSONArray()
        markers.forEachIndexed { idx, heat ->
            markerArr.put(
                JSONObject()
                    .put("startMillis", (idx * segment).toString())
                    .put("durationMillis", segment.toString())
                    .put("intensityScoreNormalized", heat)
            )
        }
        val chaptersMutation = JSONObject().put(
            "payload",
            JSONObject().put(
                "macroMarkersListEntity",
                JSONObject().put(
                    "markersList",
                    JSONObject()
                        .put("markerType", "MARKER_TYPE_CHAPTERS")
                        .put("markers", JSONArray())
                )
            )
        )
        val heatMutation = JSONObject().put(
            "payload",
            JSONObject().put(
                "macroMarkersListEntity",
                JSONObject().put(
                    "markersList",
                    JSONObject()
                        .put("markerType", markerType)
                        .put("markers", markerArr)
                )
            )
        )
        return JSONObject().put(
            "frameworkUpdates",
            JSONObject().put(
                "entityBatchUpdate",
                JSONObject().put(
                    "mutations",
                    JSONArray().put(chaptersMutation).put(heatMutation)
                )
            )
        ).toString()
    }

    @Test
    fun heatmapParser_ignoresChaptersAndFindsBumpAboveDecayingTrend() {
        val curve = List(100) { i ->
            val base = if (i == 0) 1f else 0.6f - 0.003f * i
            val bump = if (i in 45..54) 0.30f else 0f
            base + bump
        }
        val json = buildNextAnswerJson(curve)
        val parsed = BestPartAnalyzer.parseHeatmap(json)
        assertNotNull(parsed)
        assertEquals(2_400L, parsed!!.segmentMs)
        assertEquals(100, parsed.intensity.size)

        val peak = BestPartAnalyzer.peakMs(parsed, 240_000L)
        assertNotNull(peak)
        assertTrue("Expected peak near chorus bump [96s..132s], was $peak", peak!! in 96_000L..132_000L)
    }

    @Test
    fun heatmapParser_returnsNullWithoutHeatmapMarkersOrWhenTooFlat() {
        val jsonNoHeat = buildNextAnswerJson(List(100) { 0.5f }, markerType = "MARKER_TYPE_CHAPTERS")
        assertNull(BestPartAnalyzer.parseHeatmap(jsonNoHeat))

        val flatCurve = BestPartAnalyzer.Heatmap(2_400L, List(100) { 0.4f })
        assertNull(BestPartAnalyzer.peakMs(flatCurve, 240_000L))
    }

    @Test
    fun chorusFallback_findsRepeatedChorusInSyncedLyrics() {
        val lines = listOf(
            LyricLine(5_000L, "Opening verse line one"),
            LyricLine(10_000L, "Opening verse line two"),
            LyricLine(40_000L, "Shining through the city lights"),
            LyricLine(45_000L, "Dancing till the morning comes"),
            LyricLine(80_000L, "Second verse continues here"),
            LyricLine(110_000L, "Shining through the city lights"),
            LyricLine(115_000L, "Dancing till the morning comes")
        )
        val picked = BestPartAnalyzer.pick(heat = null, lines = lines, durationMs = 200_000L)
        assertNotNull(picked)
        assertEquals(BestPartAnalyzer.Source.LYRICS, picked!!.source)
        assertTrue("Expected snap near 40s chorus entrance, got ${picked.positionMs}", picked.positionMs in 39_000L..41_000L)
    }

    @Test
    fun loudnessGain_attenuatesHotMastersAndCapsQuietBoost() {
        val loudGain = NivakLoudnessAudioProcessor.linearGainFromLoudnessDb(6.0f)
        assertTrue("Expected attenuation ~0.50, was $loudGain", loudGain in 0.48f..0.52f)

        val quietGain = NivakLoudnessAudioProcessor.linearGainFromLoudnessDb(-8.0f)
        assertTrue("Expected safe capped boost <= 1.42, was $quietGain", quietGain <= 1.42f)
    }

    @Test
    fun appSettings_bitChordDefaultsMatchExpectations() {
        val defaults = AppSettings()
        assertEquals(OutputPrecisionMode.PCM_16, defaults.outputPrecisionMode)
        assertEquals(AutoMixPerformanceMode.BALANCED, defaults.autoMixPerformanceMode)
        assertEquals(DownloadQualityOption.LOSSLESS, defaults.downloadQuality)
        assertTrue(defaults.preferUsbDac)
        assertFalse(defaults.bitPerfectOutput)
        assertFalse(defaults.loudnessNormalization)
        assertTrue(defaults.loudnessDisableOnSpeaker)
        assertTrue(defaults.fadeOutBeforePausing)
        assertFalse(defaults.autoPlayOnBluetoothConnection)
        assertTrue(defaults.filterNonMusicAudio)
        assertFalse(defaults.hideVideosFromHome)
        assertFalse(defaults.hideVideoSongs)
        assertEquals(7, HomeSectionItem.defaultOrderIds.size)
        assertEquals(HomeSectionItem.defaultOrderIds, defaults.homeSectionOrder)
    }
}
