/*
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 *
 * Adapted from github.com/binimum/am-lyrics (MPL-2.0):
 *  - TTML <ttm:agent>, ttm:role="x-bg" background vocals, <translation>, and syllable tokens
 *  - Multi-singer side assignment and 7s instrumental break gap detection
 */
package com.nivak.player.domain.lyrics

import com.nivak.player.domain.model.LyricAlignment
import com.nivak.player.domain.model.LyricLine
import com.nivak.player.domain.model.LyricWord
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Pure-Kotlin/JVM TTML XML parser supporting line, word, and syllable timings,
 * `<ttm:agent>` singer tags, `ttm:role="x-bg"` background vocals, `<translation>` blocks,
 * and `<div ...>` paragraph boundaries.
 */
object TtmlParser {

    data class InstrumentalGap(
        val insertBeforeIndex: Int,
        val gapStartMs: Long,
        val gapEndMs: Long
    )

    private data class TranslationPair(
        val main: String?,
        val bg: String?
    )

    private data class RawSpanToken(
        val textWithSpace: String,
        val trimmedText: String,
        val startMs: Long,
        val endMs: Long,
        val isPart: Boolean
    )

    const val INSTRUMENTAL_THRESHOLD_MS = 7_000L

    fun parse(ttml: String?): List<LyricLine> {
        if (ttml.isNullOrBlank() || !ttml.contains("<p", ignoreCase = true)) return emptyList()

        val domResult = runCatching { parseWithDom(ttml) }.getOrNull()
        if (!domResult.isNullOrEmpty()) {
            return domResult
        }
        return parseWithRegexFallback(ttml)
    }

    /**
     * Computes instrumental breaks >= 7000ms (start of song or between vocal tails including background vocals)
     * cleanly matching binimum/am-lyrics InstrumentalMotion rules.
     */
    fun findInstrumentalGaps(lines: List<LyricLine>, thresholdMs: Long = INSTRUMENTAL_THRESHOLD_MS): List<InstrumentalGap> {
        if (lines.isEmpty()) return emptyList()
        val gaps = mutableListOf<InstrumentalGap>()

        val first = lines.first()
        if (first.timestampMs >= thresholdMs) {
            gaps.add(InstrumentalGap(insertBeforeIndex = 0, gapStartMs = 0L, gapEndMs = first.timestampMs))
        }

        var vocalEnd = 0L
        lines.forEachIndexed { index, line ->
            if (index > 0 && line.timestampMs - vocalEnd >= thresholdMs) {
                gaps.add(
                    InstrumentalGap(
                        insertBeforeIndex = index,
                        gapStartMs = vocalEnd,
                        gapEndMs = line.timestampMs
                    )
                )
            }
            var lineTail = line.sungUntilMs ?: line.timestampMs
            line.words.forEach { if (it.endMs > lineTail) lineTail = it.endMs }
            line.syllables.forEach { if (it.endMs > lineTail) lineTail = it.endMs }
            line.backgroundWords.forEach { if (it.endMs > lineTail) lineTail = it.endMs }
            if (lineTail > vocalEnd) vocalEnd = lineTail
        }
        return gaps
    }

    private fun parseWithDom(ttml: String): List<LyricLine> {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isValidating = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        val cleanXml = sanitizeBareAmpersands(ttml.replace("\uFEFF", "").trim())
        val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(cleanXml.toByteArray(Charsets.UTF_8)))
        doc.documentElement.normalize()

        // 1. Agents (<ttm:agent xml:id="v1" type="person"|"group"|"other"/>)
        val agentTypes = LinkedHashMap<String, String>()
        val agentNodes = elementsByLocalOrTagName(doc.documentElement, "agent")
        for (agentEl in agentNodes) {
            val id = attrAny(agentEl, "xml:id", "ttm:id", "id") ?: continue
            val type = attrAny(agentEl, "type", "ttm:type")?.lowercase() ?: "person"
            agentTypes[id] = type
        }

        // 2. Translations (<translation><text for="...">...</text></translation>)
        val translations = HashMap<String, TranslationPair>()
        for (trEl in elementsByLocalOrTagName(doc.documentElement, "translation")) {
            val textNodes = elementsByLocalOrTagName(trEl, "text")
            for (tEl in textNodes) {
                val targetKey = attrAny(tEl, "for", "xml:id") ?: continue
                val mainBuf = StringBuilder()
                val bgBuf = StringBuilder()
                val children = tEl.childNodes
                for (i in 0 until children.length) {
                    val child = children.item(i)
                    if (child is Element && isBgElement(child)) {
                        bgBuf.append(child.textContent.orEmpty())
                    } else {
                        mainBuf.append(child.textContent.orEmpty())
                    }
                }
                val mainStr = mainBuf.toString().replace(Regex("\\s+"), " ").trim().takeIf { it.isNotEmpty() }
                val bgStr = bgBuf.toString().replace(Regex("\\s+"), " ").trim().takeIf { it.isNotEmpty() }
                if (mainStr != null || bgStr != null) {
                    translations[targetKey] = TranslationPair(mainStr, bgStr)
                }
            }
        }

        // 3. Walk <p> elements inside <body>/<div>
        val pNodes = elementsByLocalOrTagName(doc.documentElement, "p")
        if (pNodes.isEmpty()) return emptyList()

        val rawLines = mutableListOf<LyricLine>()
        val pAgentIds = mutableListOf<String?>()
        var lastDivElement: Element? = null

        for (p in pNodes) {
            val parentEl = p.parentNode as? Element
            val isNewParagraph = parentEl != null && parentEl.tagName.substringAfter(':') == "div" &&
                lastDivElement != null && parentEl !== lastDivElement
            if (parentEl != null && parentEl.tagName.substringAfter(':') == "div") {
                lastDivElement = parentEl
            }

            val lineBegin = attrAny(p, "begin")?.let(::parseTimeMs)
            val lineEnd = attrAny(p, "end")?.let(::parseTimeMs)
            val lineKey = attrAny(p, "itunes:key", "ttm:key", "lrc:key", "key", "xml:id")
            val agentId = attrAny(p, "ttm:agent", "agent")?.takeIf { it.isNotBlank() }

            val leadTokens = mutableListOf<RawSpanToken>()
            val bgTokens = mutableListOf<RawSpanToken>()
            val leadPlainBuf = StringBuilder()
            val bgPlainBuf = StringBuilder()

            fun collectFromNode(node: Node, insideBg: Boolean) {
                when (node.nodeType) {
                    Node.TEXT_NODE, Node.CDATA_SECTION_NODE -> {
                        val txt = node.nodeValue.orEmpty()
                        if (txt.isNotEmpty()) {
                            if (insideBg) bgPlainBuf.append(txt) else leadPlainBuf.append(txt)
                        }
                    }
                    Node.ELEMENT_NODE -> {
                        val el = node as Element
                        val tag = el.tagName.substringAfter(':').lowercase()
                        val role = attrAny(el, "ttm:role", "role")?.lowercase()
                        if (role == "x-roman" || role == "x-translation" || role == "x-translit" || role == "x-orig") {
                            return
                        }
                        val elIsBg = insideBg || role == "x-bg"
                        if (tag == "span") {
                            val hasNestedSpans = hasChildSpan(el)
                            val sBegin = attrAny(el, "begin")?.let(::parseTimeMs)
                            val sEnd = attrAny(el, "end")?.let(::parseTimeMs)
                            if (hasNestedSpans && (elIsBg || sBegin == null)) {
                                // Recurse into container spans such as <span ttm:role="x-bg"><span>...</span></span>
                                val kids = el.childNodes
                                for (k in 0 until kids.length) collectFromNode(kids.item(k), elIsBg)
                            } else {
                                var spanText = el.textContent.orEmpty()
                                val nextSibling = el.nextSibling
                                val siblingStartsWithSpace = nextSibling != null &&
                                    (nextSibling.nodeType == Node.TEXT_NODE || nextSibling.nodeType == Node.CDATA_SECTION_NODE) &&
                                    (nextSibling.nodeValue.orEmpty().firstOrNull()?.isWhitespace() == true)
                                if (siblingStartsWithSpace && !spanText.endsWith(" ")) {
                                    spanText += " "
                                }
                                val trimmed = spanText.trim()
                                if (elIsBg) bgPlainBuf.append(spanText) else leadPlainBuf.append(spanText)

                                if (trimmed.isNotEmpty()) {
                                    val tStart = sBegin ?: lineBegin ?: 0L
                                    val tEnd = (sEnd ?: lineEnd ?: (tStart + 420L)).coerceAtLeast(tStart + 60L)
                                    val isPart = spanText.lastOrNull()?.isWhitespace() != true
                                    val token = RawSpanToken(
                                        textWithSpace = spanText,
                                        trimmedText = trimmed,
                                        startMs = tStart,
                                        endMs = tEnd,
                                        isPart = isPart
                                    )
                                    if (sBegin != null) {
                                        if (elIsBg) bgTokens.add(token) else leadTokens.add(token)
                                    }
                                }
                            }
                        } else {
                            val kids = el.childNodes
                            for (k in 0 until kids.length) collectFromNode(kids.item(k), elIsBg)
                        }
                    }
                }
            }

            val children = p.childNodes
            for (c in 0 until children.length) {
                collectFromNode(children.item(c), insideBg = false)
            }

            val leadSyllables = tokensToSyllables(leadTokens)
            val leadMergedWords = mergeTokensIntoWholeWords(leadTokens)
            val bgMergedWords = mergeTokensIntoWholeWords(bgTokens)

            val resolvedLeadText = leadPlainBuf.toString()
                .replace(Regex("\\s+"), " ")
                .trim()
                .ifEmpty { leadMergedWords.joinToString(" ") { it.text } }

            val resolvedBgText = bgPlainBuf.toString()
                .replace(Regex("\\s+"), " ")
                .trim()
                .ifEmpty { bgMergedWords.joinToString(" ") { it.text } }
                .takeIf { it.isNotBlank() }

            if (resolvedLeadText.isBlank() && lineBegin == null) continue

            val startMs = when {
                leadMergedWords.isNotEmpty() -> minOf(lineBegin ?: leadMergedWords.first().startMs, leadMergedWords.first().startMs)
                lineBegin != null -> lineBegin
                else -> continue
            }
            val endMs = maxOf(
                lineEnd ?: 0L,
                leadMergedWords.maxOfOrNull { it.endMs } ?: 0L,
                bgMergedWords.maxOfOrNull { it.endMs } ?: 0L,
                startMs
            )

            val trPair = lineKey?.let { translations[it] }
            rawLines.add(
                LyricLine(
                    timestampMs = startMs,
                    text = resolvedLeadText,
                    words = leadMergedWords,
                    syllables = leadSyllables,
                    sungUntilMs = if (endMs > startMs) endMs else null,
                    agentId = agentId,
                    agentType = agentId?.let { resolveAgentType(it, agentTypes) },
                    alignment = LyricAlignment.LEFT,
                    backgroundWords = bgMergedWords,
                    backgroundText = resolvedBgText,
                    translation = trPair?.main,
                    backgroundTranslation = trPair?.bg,
                    isParagraphStart = isNewParagraph
                )
            )
            pAgentIds.add(agentId)
        }

        if (rawLines.isEmpty()) return emptyList()

        val alignments = calculateAlignments(pAgentIds, agentTypes)
        val aligned = rawLines.mapIndexed { idx, line ->
            line.copy(alignment = alignments[idx])
        }
        return aligned.sortedBy { it.timestampMs }
    }

    /**
     * Multi-singer alignment rules adapted from binimum/am-lyrics + prompt specification:
     *  - No agent tag -> LEFT (never guess from artist list)
     *  - Group (`type="group"` or `"v1000"`) -> CENTER
     *  - First person -> LEFT, second person -> RIGHT, 3+ singers -> each singer pinned consistently
     *  - If >= 85% of attributed non-group lines landed RIGHT, flip LEFT <-> RIGHT
     */
    internal fun calculateAlignments(
        lineAgentIds: List<String?>,
        agentTypes: Map<String, String>
    ): List<LyricAlignment> {
        val result = MutableList(lineAgentIds.size) { LyricAlignment.LEFT }
        val personSideByAgent = LinkedHashMap<String, LyricAlignment>()
        var nextPersonIsLeft = true
        var nonGroupAttributed = 0
        var rightCount = 0

        lineAgentIds.forEachIndexed { idx, agentId ->
            if (agentId.isNullOrBlank()) {
                result[idx] = LyricAlignment.LEFT
                return@forEachIndexed
            }
            val type = resolveAgentType(agentId, agentTypes)
            when (type) {
                "group" -> {
                    result[idx] = LyricAlignment.CENTER
                }
                else -> {
                    val assigned = personSideByAgent.getOrPut(agentId) {
                        val side = when {
                            personSideByAgent.isEmpty() && type == "other" -> {
                                nextPersonIsLeft = true
                                LyricAlignment.RIGHT
                            }
                            nextPersonIsLeft -> {
                                nextPersonIsLeft = false
                                LyricAlignment.LEFT
                            }
                            else -> {
                                nextPersonIsLeft = true
                                LyricAlignment.RIGHT
                            }
                        }
                        side
                    }
                    result[idx] = assigned
                    nonGroupAttributed++
                    if (assigned == LyricAlignment.RIGHT) rightCount++
                }
            }
        }

        if (nonGroupAttributed > 0 && Math.round((rightCount.toDouble() / nonGroupAttributed.toDouble()) * 100.0) >= 85L) {
            for (i in result.indices) {
                result[i] = when (result[i]) {
                    LyricAlignment.LEFT -> LyricAlignment.RIGHT
                    LyricAlignment.RIGHT -> LyricAlignment.LEFT
                    LyricAlignment.CENTER -> LyricAlignment.CENTER
                }
            }
        }
        return result
    }

    private fun resolveAgentType(agentId: String, agentTypes: Map<String, String>): String {
        return agentTypes[agentId] ?: when (agentId.lowercase()) {
            "v1000" -> "group"
            "v2000" -> "other"
            else -> "person"
        }
    }

    private fun tokensToSyllables(tokens: List<RawSpanToken>): List<LyricWord> {
        if (tokens.isEmpty()) return emptyList()
        return tokens.map { t ->
            LyricWord(
                startMs = t.startMs,
                endMs = t.endMs,
                text = t.trimmedText,
                isPart = t.isPart
            )
        }.sortedBy { it.startMs }
    }

    private fun mergeTokensIntoWholeWords(tokens: List<RawSpanToken>): List<LyricWord> {
        if (tokens.isEmpty()) return emptyList()
        val out = mutableListOf<LyricWord>()
        val buf = StringBuilder()
        var wStart = -1L
        var wEnd = -1L
        var prevWasPart = false

        fun flush() {
            val txt = buf.toString().trim()
            if (txt.isNotEmpty() && wStart >= 0L) {
                out.add(LyricWord(startMs = wStart, endMs = wEnd.coerceAtLeast(wStart + 60L), text = txt, isPart = false))
            }
            buf.clear()
            wStart = -1L
            wEnd = -1L
        }

        for (tok in tokens) {
            val startsNew = buf.isEmpty() || !prevWasPart || (tok.textWithSpace.firstOrNull()?.isWhitespace() == true)
            if (startsNew && buf.isNotEmpty()) {
                flush()
            }
            if (wStart < 0L) wStart = tok.startMs
            buf.append(tok.trimmedText)
            wEnd = maxOf(wEnd, tok.endMs)
            prevWasPart = tok.isPart
            if (!tok.isPart) {
                flush()
            }
        }
        flush()
        return out.sortedBy { it.startMs }
    }

    private fun sanitizeBareAmpersands(xml: String): String =
        BARE_AMP_REGEX.replace(xml, "&amp;")

    private fun isBgElement(el: Element): Boolean {
        val role = attrAny(el, "ttm:role", "role")?.lowercase() ?: return false
        return role == "x-bg"
    }

    private val BARE_AMP_REGEX = Regex("""&(?!(?:amp|lt|gt|quot|apos|#\d+|#x[0-9a-fA-F]+);)""")

    private fun hasChildSpan(el: Element): Boolean {
        val children = el.childNodes
        for (i in 0 until children.length) {
            val n = children.item(i)
            if (n is Element) {
                val tag = n.tagName.substringAfter(':').lowercase()
                if (tag == "span" || hasChildSpan(n)) return true
            }
        }
        return false
    }

    private fun attrAny(el: Element, vararg names: String): String? {
        for (n in names) {
            if (el.hasAttribute(n)) {
                return el.getAttribute(n)
            }
        }
        val attrs = el.attributes
        for (i in 0 until attrs.length) {
            val item = attrs.item(i)
            val local = item.nodeName.substringAfter(':').lowercase()
            if (names.any { it.substringAfter(':').lowercase() == local }) {
                return item.nodeValue
            }
        }
        return null
    }

    private fun elementsByLocalOrTagName(root: Element, localTarget: String): List<Element> {
        val out = mutableListOf<Element>()
        fun walk(el: Element) {
            if (el.tagName.substringAfter(':').equals(localTarget, ignoreCase = true)) {
                out.add(el)
            }
            val kids = el.childNodes
            for (i in 0 until kids.length) {
                val n = kids.item(i)
                if (n is Element) walk(n)
            }
        }
        walk(root)
        return out
    }

    private val P_TAG = Regex("""<p\b([^>]*)>(.*?)</p>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val SPAN_TAG = Regex("""<span\b([^>]*)>(.*?)</span>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val BEGIN_ATTR = Regex("""\bbegin\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val END_ATTR = Regex("""\bend\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val STRIP_TAGS = Regex("""<[^>]+>""")

    private fun parseWithRegexFallback(ttml: String): List<LyricLine> {
        val result = mutableListOf<LyricLine>()
        for (pMatch in P_TAG.findAll(ttml)) {
            val attrs = pMatch.groupValues[1]
            val inner = pMatch.groupValues[2]
            val lineBegin = BEGIN_ATTR.find(attrs)?.groupValues?.getOrNull(1)?.let(::parseTimeMs)
            val lineEnd = END_ATTR.find(attrs)?.groupValues?.getOrNull(1)?.let(::parseTimeMs)

            val words = mutableListOf<LyricWord>()
            val wordBuf = StringBuilder()
            var wordStart = -1L
            var wordEnd = -1L
            var prevSpanEndIdx = 0
            var prevEndedWithWs = true

            fun flush() {
                val t = wordBuf.toString().trim()
                if (t.isNotEmpty() && wordStart >= 0L) {
                    words.add(LyricWord(wordStart, wordEnd.coerceAtLeast(wordStart + 60L), t))
                }
                wordBuf.clear()
                wordStart = -1L
                wordEnd = -1L
            }

            for (span in SPAN_TAG.findAll(inner)) {
                val sAttrs = span.groupValues[1]
                val rawDecoded = decodeEntities(STRIP_TAGS.replace(span.groupValues[2], ""))
                val rawWordText = rawDecoded.trim()
                val gapRaw = if (span.range.first >= prevSpanEndIdx) {
                    decodeEntities(STRIP_TAGS.replace(inner.substring(prevSpanEndIdx, span.range.first), ""))
                } else ""
                prevSpanEndIdx = span.range.last + 1
                if (rawWordText.isEmpty()) {
                    if (rawDecoded.any { it.isWhitespace() }) {
                        flush()
                        prevEndedWithWs = true
                    }
                    continue
                }
                val wStart = BEGIN_ATTR.find(sAttrs)?.groupValues?.getOrNull(1)?.let(::parseTimeMs) ?: continue
                val wEnd = END_ATTR.find(sAttrs)?.groupValues?.getOrNull(1)?.let(::parseTimeMs) ?: (wStart + 420L)
                val startsNew = wordBuf.isEmpty() || prevEndedWithWs || gapRaw.any { it.isWhitespace() } ||
                    (rawDecoded.firstOrNull()?.isWhitespace() == true)
                if (startsNew && wordBuf.isNotEmpty()) flush()
                if (wordStart < 0L) wordStart = wStart
                wordBuf.append(rawWordText)
                wordEnd = maxOf(wordEnd, wEnd)
                prevEndedWithWs = rawDecoded.lastOrNull()?.isWhitespace() == true
                if (prevEndedWithWs) flush()
            }
            flush()

            val fullText = decodeEntities(STRIP_TAGS.replace(inner, " ")).replace(Regex("\\s+"), " ").trim()
            if (words.isNotEmpty()) {
                val sorted = words.sortedBy { it.startMs }
                result.add(
                    LyricLine(
                        timestampMs = minOf(lineBegin ?: sorted.first().startMs, sorted.first().startMs),
                        text = fullText.ifEmpty { sorted.joinToString(" ") { it.text } },
                        words = sorted,
                        sungUntilMs = lineEnd ?: sorted.last().endMs
                    )
                )
            } else if (lineBegin != null && fullText.isNotEmpty()) {
                result.add(LyricLine(timestampMs = lineBegin, text = fullText, sungUntilMs = lineEnd))
            }
        }
        return result.sortedBy { it.timestampMs }
    }

    /**
     * Parses TTML timestamps:
     *  - "01:23.456" / "1:02:03.45"
     *  - "83.456s" / "1200ms" / "1.5m"
     *  - "01:23"
     */
    fun parseTimeMs(raw: String): Long? {
        val value = raw.trim().lowercase()
        if (value.isEmpty()) return null
        return try {
            when {
                value.endsWith("ms") -> value.removeSuffix("ms").toDouble().toLong()
                value.endsWith("h") -> (value.removeSuffix("h").toDouble() * 3_600_000.0).toLong()
                value.endsWith("m") -> (value.removeSuffix("m").toDouble() * 60_000.0).toLong()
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
