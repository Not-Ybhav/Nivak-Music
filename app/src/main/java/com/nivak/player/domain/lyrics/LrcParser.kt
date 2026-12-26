package com.nivak.player.domain.lyrics

import com.nivak.player.domain.model.LyricLine
import com.nivak.player.domain.model.LyricWord
import com.nivak.player.domain.model.LyricsData
import com.nivak.player.domain.model.LyricsSource

/**
 * Pure-Kotlin parser supporting:
 *  - Standard line-synced LRC: [mm:ss.xx] / [mm:ss.xxx]
 *  - Enhanced ("A2") word-by-word LRC: [mm:ss.xx]<mm:ss.xx>Word <mm:ss.xx>word
 *  - Multiple timestamps per line & [offset:±ms]
 *  - Instrumental break gap detection (shows animated breathing dots)
 *  - Plain unsynced lyrics fallback
 */
object LrcParser {

    private val TIMESTAMP_REGEX = Regex("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?]")
    private val WORD_STAMP_REGEX = Regex("<(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?>")
    private val OFFSET_REGEX = Regex("\\[offset:\\s*([+-]?\\d+)\\s*]", RegexOption.IGNORE_CASE)
    private val METADATA_TAG_REGEX = Regex("^\\[(ti|ar|al|by|length|re|ve|au|id|la):.*]$", RegexOption.IGNORE_CASE)
    private const val MIN_GAP_MS = 4_500L
    private const val DEFAULT_WORD_TAIL_MS = 700L

    fun parse(rawContent: String?, source: LyricsSource): LyricsData {
        if (rawContent.isNullOrBlank()) return LyricsData(source = LyricsSource.NONE)

        val lines = rawContent.replace("\r\n", "\n").replace("\r", "\n").lines()
        val offsetMs = OFFSET_REGEX.find(rawContent)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L

        val timedEntries = mutableListOf<LyricLine>()
        val plainBuilder = mutableListOf<String>()

        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                if (timedEntries.isEmpty() && plainBuilder.isNotEmpty() && plainBuilder.last().isNotEmpty()) {
                    plainBuilder.add("")
                }
                continue
            }
            if (METADATA_TAG_REGEX.matches(trimmed) || OFFSET_REGEX.matches(trimmed)) {
                continue
            }

            val matches = TIMESTAMP_REGEX.findAll(trimmed).toList()
            if (matches.isNotEmpty()) {
                val body = trimmed.substring(matches.last().range.last + 1)
                val cleanText = decodeEntities(WORD_STAMP_REGEX.replace(body, "").trim())
                val words = parseWordTimestamps(body, offsetMs)

                for (match in matches) {
                    val totalMs = parseStamp(match, offsetMs)
                    if (cleanText.isNotEmpty()) {
                        timedEntries.add(
                            LyricLine(
                                timestampMs = totalMs,
                                text = cleanText,
                                words = words,
                                isGap = false
                            )
                        )
                    } else {
                        // Explicit empty timestamp line represents an instrumental gap
                        timedEntries.add(
                            LyricLine(
                                timestampMs = totalMs,
                                text = "",
                                words = emptyList(),
                                isGap = true
                            )
                        )
                    }
                }
            } else {
                plainBuilder.add(decodeEntities(trimmed))
            }
        }

        if (timedEntries.isNotEmpty()) {
            val sorted = timedEntries.sortedBy { it.timestampMs }
            val withGaps = finalizeWordEndsAndGaps(sorted)
            return LyricsData(
                syncedLines = withGaps,
                plainText = null,
                source = source
            )
        }

        val plain = plainBuilder.joinToString("\n").trim()
        return if (plain.isNotEmpty()) {
            LyricsData(syncedLines = emptyList(), plainText = plain, source = source)
        } else {
            LyricsData(source = LyricsSource.NONE)
        }
    }

    private fun parseWordTimestamps(body: String, offsetMs: Long): List<LyricWord> {
        val marks = WORD_STAMP_REGEX.findAll(body).toList()
        if (marks.isEmpty()) return emptyList()

        // Merge consecutive syllable runs unless separated by whitespace so Indic/Hindi conjuncts & matras stay intact.
        data class MergedRun(val startMs: Long, val nextBoundaryMs: Long?, val text: String)
        val merged = mutableListOf<MergedRun>()
        val buf = StringBuilder()
        var currentStart = -1L
        var prevEndedWithSpace = true

        marks.forEachIndexed { idx, mark ->
            val startMs = parseStamp(mark, offsetMs)
            val textEnd = marks.getOrNull(idx + 1)?.range?.first ?: body.length
            val rawUnclipped = decodeEntities(body.substring(mark.range.last + 1, textEnd))
            val trimmed = rawUnclipped.trim()
            val startsWithSpace = rawUnclipped.firstOrNull()?.isWhitespace() == true
            val endsWithSpace = rawUnclipped.lastOrNull()?.isWhitespace() == true

            if (trimmed.isEmpty()) {
                if (rawUnclipped.any { it.isWhitespace() } && buf.isNotEmpty()) {
                    merged.add(MergedRun(currentStart, startMs, buf.toString()))
                    buf.clear()
                    currentStart = -1L
                    prevEndedWithSpace = true
                }
                return@forEachIndexed
            }

            if (buf.isNotEmpty() && (prevEndedWithSpace || startsWithSpace)) {
                merged.add(MergedRun(currentStart, startMs, buf.toString()))
                buf.clear()
                currentStart = -1L
            }
            if (currentStart < 0L) currentStart = startMs
            buf.append(trimmed)
            prevEndedWithSpace = endsWithSpace
            if (endsWithSpace && buf.isNotEmpty()) {
                merged.add(MergedRun(currentStart, null, buf.toString()))
                buf.clear()
                currentStart = -1L
            }
        }
        if (buf.isNotEmpty() && currentStart >= 0L) {
            merged.add(MergedRun(currentStart, null, buf.toString()))
        }

        if (merged.isEmpty()) return emptyList()

        return merged.mapIndexed { idx, run ->
            val nextStart = merged.getOrNull(idx + 1)?.startMs ?: run.nextBoundaryMs
            val endMs = nextStart?.coerceAtLeast(run.startMs + 80L)
                ?: (run.startMs + DEFAULT_WORD_TAIL_MS)
            LyricWord(startMs = run.startMs, endMs = endMs, text = run.text)
        }
    }

    private fun finalizeWordEndsAndGaps(sorted: List<LyricLine>): List<LyricLine> {
        // Filter out too-short explicit gaps and refine last word end time against next line start
        val refined = sorted.mapIndexedNotNull { idx, line ->
            val next = sorted.getOrNull(idx + 1)
            if (line.isGap) {
                if (next != null && next.timestampMs - line.timestampMs < MIN_GAP_MS) {
                    return@mapIndexedNotNull null
                }
                return@mapIndexedNotNull line
            }
            if (line.words.isNotEmpty() && next != null && next.timestampMs > line.words.last().startMs) {
                val updatedLast = line.words.last().copy(
                    endMs = minOf(next.timestampMs, line.words.last().startMs + 1400L)
                )
                line.copy(words = line.words.dropLast(1) + updatedLast)
            } else {
                line
            }
        }
        return refined
    }

    private fun parseStamp(match: MatchResult, offsetMs: Long): Long {
        val min = match.groupValues[1].toLongOrNull() ?: 0L
        val sec = match.groupValues[2].toLongOrNull() ?: 0L
        val fracStr = match.groupValues.getOrNull(3).orEmpty()
        val fracMs = when (fracStr.length) {
            0 -> 0L
            1 -> fracStr.toLong() * 100L
            2 -> fracStr.toLong() * 10L
            else -> fracStr.take(3).toLong()
        }
        return (min * 60_000L + sec * 1_000L + fracMs - offsetMs).coerceAtLeast(0L)
    }

    private fun decodeEntities(text: String): String {
        if ('&' !in text) return text
        return text
            .replace("&apos;", "'")
            .replace("&quot;", "\"")
            .replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
    }

    /**
     * Synthesizes smooth per-word timing across a line when only line-level timestamps exist,
     * so karaoke word sweep feels fluid on both Enhanced A2 and regular LRCLIB synced lyrics!
     */
    fun effectiveWordsForLine(line: LyricLine, lineEndMs: Long): List<LyricWord> {
        if (line.words.isNotEmpty()) return line.words
        val tokens = line.text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()
        val totalDuration = (lineEndMs - line.timestampMs).coerceIn(600L, 12_000L)
        val totalWeight = tokens.sumOf { maxOf(1, it.length) }.toDouble()
        var cursor = line.timestampMs.toDouble()
        return tokens.map { token ->
            val weight = maxOf(1, token.length) / totalWeight
            val sliceMs = (totalDuration * weight).coerceAtLeast(90.0)
            val start = cursor.toLong()
            val end = (cursor + sliceMs).toLong()
            cursor += sliceMs
            LyricWord(startMs = start, endMs = end, text = token)
        }
    }

    fun findActiveLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var low = 0
        var high = lines.lastIndex
        var result = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timestampMs <= positionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }
}
