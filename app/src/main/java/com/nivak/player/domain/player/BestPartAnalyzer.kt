package com.nivak.player.domain.player

import com.nivak.player.domain.model.LyricLine
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Computes the most replayed ("Best part") timestamp for a track from either:
 *  1. YouTube's public `macroMarkersListEntity` ("Most replayed" heatmap curve), or
 *  2. Repeating chorus lines from time-synced lyrics.
 *
 * Clean-room implementation inspired by BitChord's BestPart algorithm.
 */
object BestPartAnalyzer {

    data class Heatmap(
        val segmentMs: Long,
        val intensity: List<Float>
    ) {
        val durationMs: Long get() = segmentMs * intensity.size
    }

    enum class Source { HEATMAP, LYRICS }

    data class BestPartStart(
        val positionMs: Long,
        val source: Source
    )

    private const val MIN_MARKERS = 10
    private const val MIN_SONG_MS = 60_000L
    private const val SKIP_HEAD_MS = 5_000L
    private const val SKIP_TAIL_MS = 30_000L
    private const val SMOOTH_HALF_MS = 4_500L
    private const val TREND_HALF_MS = 45_000L
    private const val TREND_FLOOR = 0.05f
    private const val MIN_RISE = 0.08f
    private const val MIN_LIFT = 0.03f

    fun parseHeatmap(rawNextJson: String): Heatmap? {
        if (rawNextJson.isBlank()) return null
        val root = runCatching { JSONObject(rawNextJson) }.getOrNull() ?: return null
        return parseHeatmap(root)
    }

    fun parseHeatmap(root: JSONObject): Heatmap? {
        val entities = mutableListOf<JSONObject>()
        collectObjectsByKey(root, "macroMarkersListEntity", entities)
        val heatmapEntity = entities.firstOrNull { ent ->
            ent.optJSONObject("markersList")?.optString("markerType") == "MARKER_TYPE_HEATMAP"
        } ?: return null

        val markersArray = heatmapEntity.optJSONObject("markersList")?.optJSONArray("markers") ?: return null
        val parsed = ArrayList<Triple<Long, Long, Float>>(markersArray.length())
        for (i in 0 until markersArray.length()) {
            val obj = markersArray.optJSONObject(i) ?: continue
            val start = obj.optString("startMillis").toLongOrNull()
                ?: obj.optLong("startMillis", -1L).takeIf { it >= 0L }
                ?: continue
            val len = obj.optString("durationMillis").toLongOrNull()
                ?: obj.optLong("durationMillis", -1L).takeIf { it > 0L }
                ?: continue
            val heat = obj.optDouble("intensityScoreNormalized", Double.NaN)
                .takeIf { !it.isNaN() }?.toFloat()
                ?: obj.optString("intensityScoreNormalized").toFloatOrNull()
                ?: continue
            parsed.add(Triple(start, len, heat.coerceIn(0f, 1f)))
        }
        if (parsed.size < MIN_MARKERS) return null
        val sorted = parsed.sortedBy { it.first }
        val medianSegment = sorted.map { it.second }.sorted()[sorted.size / 2]
        if (medianSegment <= 0L) return null
        return Heatmap(
            segmentMs = medianSegment,
            intensity = sorted.map { it.third }
        )
    }

    fun peakMs(heat: Heatmap, durationMs: Long = 0L): Long? {
        val duration = durationMs.takeIf { it > 0L } ?: heat.durationMs
        val n = heat.intensity.size
        if (duration < MIN_SONG_MS || n < MIN_MARKERS) return null
        val seg = heat.segmentMs.coerceAtLeast(1L)

        val half = (SMOOTH_HALF_MS / seg).toDouble().roundToInt().coerceAtLeast(1)
        val smooth = FloatArray(n) { i ->
            var sum = 0f
            var count = 0
            for (j in (i - half).coerceAtLeast(0)..(i + half).coerceAtMost(n - 1)) {
                sum += heat.intensity[j]
                count++
            }
            sum / count
        }

        val wide = (TREND_HALF_MS / seg).toDouble().roundToInt().coerceAtLeast(3)
        val trend = FloatArray(n) { i ->
            val from = (i - wide).coerceAtLeast(1)
            val to = (i + wide).coerceAtMost(n - 1)
            val window = (from..to).map { smooth[it] }.sorted()
            if (window.isEmpty()) smooth[i] else window[window.size / 2]
        }

        fun rise(i: Int): Float = smooth[i] / trend[i].coerceAtLeast(TREND_FLOOR) - 1f

        val head = maxOf(SKIP_HEAD_MS, 2L * seg)
        val tailCutoff = duration - SKIP_TAIL_MS
        val candidates = (0 until n).filter { i ->
            val t = i * seg
            t >= head && t <= tailCutoff
        }
        if (candidates.isEmpty()) return null

        val peak = candidates.maxByOrNull { rise(it) } ?: return null
        val peakRise = rise(peak)
        if (peakRise < MIN_RISE || (smooth[peak] - trend[peak]) < MIN_LIFT) return null

        val floor = peakRise * 0.5f
        var start = peak
        while ((start - 1) in candidates && rise(start - 1) >= floor) {
            start--
        }
        var jump = start
        for (i in start..peak) {
            val rawRise = heat.intensity[i] / trend[i].coerceAtLeast(TREND_FLOOR) - 1f
            if (rawRise >= floor) {
                jump = i
                break
            }
        }
        return jump * seg
    }

    fun chorusMs(lines: List<LyricLine>, durationMs: Long): Long? {
        if (durationMs in 1L until MIN_SONG_MS) return null
        val timed = lines.filter { it.timestampMs >= 0L && !it.isGap && it.text.isNotBlank() }
        if (timed.size < 4) return null
        val keys = timed.map { normalizeText(it.text) }
        val counts = keys.filter { it.length >= 4 }.groupingBy { it }.eachCount()
        val most = counts.values.maxOrNull() ?: return null
        if (most < 2) return null

        val limit = if (durationMs > 0L) durationMs - SKIP_TAIL_MS else Long.MAX_VALUE
        val first = keys.indices.firstOrNull { i ->
            counts[keys[i]] == most && timed[i].timestampMs >= SKIP_HEAD_MS && timed[i].timestampMs <= limit
        } ?: return null

        var start = first
        while (start - 1 >= 0) {
            val count = counts[keys[start - 1]] ?: 0
            if (count < 2 || count < most - 1) break
            if (timed[start - 1].timestampMs < SKIP_HEAD_MS || (first - start) >= 4) break
            start--
        }
        return timed[start].timestampMs
    }

    fun pick(
        heat: Heatmap?,
        lines: List<LyricLine>,
        durationMs: Long
    ): BestPartStart? {
        val lineStarts = lines.filter { it.timestampMs >= 0L && !it.isGap }.map { it.timestampMs }
        heat?.let { peakMs(it, durationMs) }?.let { peak ->
            return BestPartStart(snapToLine(peak, lineStarts), Source.HEATMAP)
        }
        chorusMs(lines, durationMs)?.let { chorus ->
            return BestPartStart(snapToLine(chorus, lineStarts), Source.LYRICS)
        }
        return null
    }

    private fun snapToLine(targetMs: Long, lineStarts: List<Long>): Long {
        lineStarts
            .filter { it in (targetMs - 4_000L)..(targetMs + 1_500L) }
            .minByOrNull { abs(it - targetMs) + if (it > targetMs) 1_500L else 0L }
            ?.let { return (it - 250L).coerceAtLeast(0L) }
        return (targetMs - 1_000L).coerceAtLeast(0L)
    }

    private fun normalizeText(text: String): String =
        text.lowercase().filter { it.isLetterOrDigit() }

    private fun collectObjectsByKey(node: Any?, key: String, out: MutableList<JSONObject>) {
        when (node) {
            is JSONObject -> {
                if (node.has(key)) {
                    node.optJSONObject(key)?.let { out.add(it) }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectObjectsByKey(node.opt(keys.next()), key, out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectObjectsByKey(node.opt(i), key, out)
                }
            }
        }
    }
}
