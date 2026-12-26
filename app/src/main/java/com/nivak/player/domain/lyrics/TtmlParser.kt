package com.nivak.player.domain.lyrics

import com.nivak.player.domain.model.LyricLine
import com.nivak.player.domain.model.LyricWord

/**
 * Pure-Kotlin parser for TTML XML word/syllable-synced lyrics
 * returned by BetterLyrics, LrcRed, and Apple Music-style lyric APIs.
 * Uses resilient regex/token extraction so it works cleanly in pure JVM unit tests too.
 */
object TtmlParser {

    private val P_TAG = Regex("""<p\b([^>]*)>(.*?)</p>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val SPAN_TAG = Regex("""<span\b([^>]*)>(.*?)</span>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val BEGIN_ATTR = Regex("""\bbegin\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val END_ATTR = Regex("""\bend\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val ROLE_BG = Regex("""\brole\s*=\s*["']x-bg["']""", RegexOption.IGNORE_CASE)
    private val STRIP_TAGS = Regex("""<[^>]+>""")

    fun parse(ttml: String?): List<LyricLine> {
        if (ttml.isNullOrBlank() || !ttml.contains("<p", ignoreCase = true)) return emptyList()

        val result = mutableListOf<LyricLine>()

        for (pMatch in P_TAG.findAll(ttml)) {
            val attrs = pMatch.groupValues[1]
            val inner = pMatch.groupValues[2]

            val lineBegin = BEGIN_ATTR.find(attrs)?.groupValues?.getOrNull(1)?.let(::parseTimeMs)
            val lineEnd = END_ATTR.find(attrs)?.groupValues?.getOrNull(1)?.let(::parseTimeMs)

            val words = mutableListOf<LyricWord>()
            val spanMatches = SPAN_TAG.findAll(inner).toList()

            val wordBuf = StringBuilder()
            var wordStart = -1L
            var wordEnd = -1L
            var prevSpanEndIdx = 0
            var prevEndedWithWhitespace = true

            fun flushCurrentWord() {
                val flushed = wordBuf.toString().trim()
                if (flushed.isNotEmpty() && wordStart >= 0L) {
                    words.add(
                        LyricWord(
                            startMs = wordStart,
                            endMs = wordEnd.coerceAtLeast(wordStart + 60L),
                            text = flushed
                        )
                    )
                }
                wordBuf.clear()
                wordStart = -1L
                wordEnd = -1L
            }

            for (span in spanMatches) {
                val sAttrs = span.groupValues[1]
                // Skip nested background vocal container tags to avoid duplicate word text
                if (ROLE_BG.containsMatchIn(sAttrs) && span.groupValues[2].contains("<span", ignoreCase = true)) {
                    continue
                }
                val rawDecoded = decodeEntities(STRIP_TAGS.replace(span.groupValues[2], ""))
                val rawWordText = rawDecoded.trim()
                val gapRaw = if (span.range.first >= prevSpanEndIdx) {
                    decodeEntities(STRIP_TAGS.replace(inner.substring(prevSpanEndIdx, span.range.first), ""))
                } else ""
                val hasGapWhitespace = gapRaw.any { it.isWhitespace() }
                val leadingWhitespace = rawDecoded.firstOrNull()?.isWhitespace() == true
                val trailingWhitespace = rawDecoded.lastOrNull()?.isWhitespace() == true

                prevSpanEndIdx = span.range.last + 1

                if (rawWordText.isEmpty()) {
                    if (rawDecoded.any { it.isWhitespace() }) {
                        flushCurrentWord()
                        prevEndedWithWhitespace = true
                    }
                    continue
                }

                val wStart = BEGIN_ATTR.find(sAttrs)?.groupValues?.getOrNull(1)?.let(::parseTimeMs)
                val wEnd = END_ATTR.find(sAttrs)?.groupValues?.getOrNull(1)?.let(::parseTimeMs)
                if (wStart != null) {
                    val safeEnd = (wEnd ?: (wStart + 420L)).coerceAtLeast(wStart + 60L)
                    val startsNewWord = wordBuf.isEmpty() || prevEndedWithWhitespace || hasGapWhitespace || leadingWhitespace
                    if (startsNewWord && wordBuf.isNotEmpty()) {
                        flushCurrentWord()
                    }
                    if (wordStart < 0L) wordStart = wStart
                    wordBuf.append(rawWordText)
                    wordEnd = maxOf(wordEnd, safeEnd)
                    prevEndedWithWhitespace = trailingWhitespace
                    if (trailingWhitespace) {
                        flushCurrentWord()
                    }
                }
            }
            flushCurrentWord()

            val fullLineText = decodeEntities(STRIP_TAGS.replace(inner, " "))
                .replace(Regex("\\s+"), " ")
                .trim()

            if (words.isNotEmpty()) {
                val sortedWords = words.sortedBy { it.startMs }
                val startMs = minOf(lineBegin ?: sortedWords.first().startMs, sortedWords.first().startMs)
                val text = if (fullLineText.isNotEmpty()) fullLineText else sortedWords.joinToString(" ") { it.text }
                result.add(
                    LyricLine(
                        timestampMs = startMs,
                        text = text,
                        words = sortedWords,
                        sungUntilMs = lineEnd ?: sortedWords.last().endMs
                    )
                )
            } else if (lineBegin != null && fullLineText.isNotEmpty()) {
                result.add(
                    LyricLine(
                        timestampMs = lineBegin,
                        text = fullLineText,
                        words = emptyList(),
                        sungUntilMs = lineEnd
                    )
                )
            }
        }

        return result.sortedBy { it.timestampMs }
    }

    /**
     * Parses TTML timestamps:
     *  - "01:23.456" / "1:02:03.45"
     *  - "83.456s" / "1200ms"
     *  - "01:23"
     */
    fun parseTimeMs(raw: String): Long? {
        val value = raw.trim().lowercase()
        if (value.isEmpty()) return null
        return try {
            when {
                value.endsWith("ms") -> value.removeSuffix("ms").toDouble().toLong()
                value.endsWith("s") -> (value.removeSuffix("s").toDouble() * 1000.0).toLong()
                ':' in value -> {
                    val parts = value.split(':')
                    when (parts.size) {
                        2 -> {
                            val min = parts[0].toLong()
                            val sec = parts[1].toDouble()
                            min * 60_000L + (sec * 1000.0).toLong()
                        }
                        3 -> {
                            val hr = parts[0].toLong()
                            val min = parts[1].toLong()
                            val sec = parts[2].toDouble()
                            hr * 3_600_000L + min * 60_000L + (sec * 1000.0).toLong()
                        }
                        else -> null
                    }
                }
                else -> (value.toDouble() * 1000.0).toLong()
            }
        } catch (_: NumberFormatException) {
            null
        }
    }

    private fun decodeEntities(text: String): String {
        if ('&' !in text) return text
        return text
            .replace(Regex("&#x([0-9a-fA-F]+);")) { it.groupValues[1].toInt(16).toChar().toString() }
            .replace(Regex("&#(\\d+);")) { it.groupValues[1].toInt().toChar().toString() }
            .replace("&apos;", "'")
            .replace("&quot;", "\"")
            .replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
    }
}
