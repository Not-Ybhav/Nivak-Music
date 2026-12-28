package com.nivak.player.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.nivak.player.domain.model.LyricWord
import com.nivak.player.ui.theme.NivakMotion
import kotlin.math.sin

internal data class IntactWordSpan(
    val word: LyricWord,
    val startChar: Int,
    val endChar: Int
)

/**
 * Returns true if [text] contains Indic / Devanagari (Hindi), Arabic, Hebrew, Thai,
 * or combining diacritical marks that require full-line HarfBuzz shaping instead of
 * isolated per-word canvas boxes or shader-brush text draws.
 */
internal fun containsComplexScript(text: String): Boolean {
    for (ch in text) {
        val code = ch.code
        val isComplex =
            (code in 0x0900..0x0DFF) || // Devanagari, Bengali, Gurmukhi, Gujarati, Oriya, Tamil, Telugu, Kannada, Malayalam, Sinhala
            (code in 0x0E00..0x109F) || // Thai, Lao, Tibetan, Myanmar
            (code in 0x0590..0x077F) || // Hebrew, Arabic, Syriac
            (code in 0x1780..0x17FF) || // Khmer
            (code in 0xA8E0..0xA8FF) || // Devanagari Extended
            (code in 0x1CD0..0x1CFF) || // Vedic Extensions
            (code in 0xFB50..0xFEFF) || // Arabic Presentation Forms
            (code in 0x0300..0x036F)    // Combining Diacritical Marks
        if (isComplex) return true
    }
    return false
}

internal fun buildIntactLineSpans(words: List<LyricWord>): Pair<String, List<IntactWordSpan>> {
    if (words.isEmpty()) return "" to emptyList()
    val sb = StringBuilder()
    val spans = ArrayList<IntactWordSpan>(words.size)
    words.forEach { word ->
        val clean = word.text.trim()
        if (clean.isEmpty()) return@forEach
        if (sb.isNotEmpty()) sb.append(' ')
        val start = sb.length
        sb.append(clean)
        spans.add(IntactWordSpan(word = word.copy(text = clean), startChar = start, endChar = sb.length))
    }
    return sb.toString() to spans
}

internal fun computeSungCharCursor(spans: List<IntactWordSpan>, positionMs: Long): Float {
    if (spans.isEmpty()) return -1f
    if (positionMs < spans.first().word.startMs) return -1f
    val last = spans.last()
    if (positionMs >= last.word.endMs) return last.endChar.toFloat()

    val idx = spans.indexOfLast { it.word.startMs <= positionMs }.coerceAtLeast(0)
    val span = spans[idx]
    val dur = (span.word.endMs - span.word.startMs).coerceAtLeast(80L).toFloat()
    val progress = ((positionMs - span.word.startMs).toFloat() / dur).coerceIn(0f, 1f)
    return span.startChar + (span.endChar - span.startChar) * progress
}

private fun normalizeMonotonicSpans(spans: List<IntactWordSpan>): List<IntactWordSpan> {
    if (spans.isEmpty()) return emptyList()
    val out = ArrayList<IntactWordSpan>(spans.size)
    var prevStart = 0L
    for (s in spans) {
        val st = maxOf(prevStart, s.word.startMs)
        val en = maxOf(st + 60L, s.word.endMs)
        prevStart = st
        out.add(s.copy(word = s.word.copy(startMs = st, endMs = en)))
    }
    return out
}

private fun wordVisualHorizontalBounds(
    layout: TextLayoutResult,
    textLength: Int,
    startChar: Int,
    endChar: Int,
    lineIdx: Int
): Pair<Float, Float>? {
    val lStart = layout.getLineStart(lineIdx)
    val lEnd = layout.getLineEnd(lineIdx, visibleEnd = true)
    val s = startChar.coerceAtLeast(lStart).coerceAtMost(textLength)
    val e = endChar.coerceAtMost(lEnd).coerceAtMost(textLength)
    if (e <= s) return null

    // Use HarfBuzz cursor positions first so Devanagari/Arabic matras & ligatures never jump
    val x0 = layout.getHorizontalPosition(s, usePrimaryDirection = true)
    val x1 = layout.getHorizontalPosition(e, usePrimaryDirection = true)
    var minL = minOf(x0, x1)
    var maxR = maxOf(x0, x1)

    if ((maxR - minL) < 1f) {
        var boxMin = Float.POSITIVE_INFINITY
        var boxMax = Float.NEGATIVE_INFINITY
        for (c in s until e) {
            val box = runCatching { layout.getBoundingBox(c) }.getOrNull() ?: continue
            if (box.right > box.left) {
                if (box.left < boxMin) boxMin = box.left
                if (box.right > boxMax) boxMax = box.right
            }
        }
        if (boxMin.isFinite() && boxMax.isFinite()) {
            minL = boxMin
            maxR = boxMax
        }
    }
    return minL to maxR
}

/**
 * Renders word-by-word karaoke highlighting across ONE cohesive shaped [TextLayoutResult]
 * using physical per-word bounding boxes and solid-color `clipRect` passes rather than
 * splitting Indic/Hindi words across isolated canvases or gradient shaders, keeping every
 * matra & conjunct intact while sweeping smoothly at 60fps.
 *
 * Reads [positionMsProvider] only inside the Canvas draw phase so parent/sibling Composables
 * never recompose at 60fps and inactive Hindi lines stay 100% flicker-free.
 */
@Composable
internal fun IntactLineWordWipe(
    words: List<LyricWord>,
    positionMsProvider: () -> Long,
    textStyle: TextStyle,
    inkColor: Color,
    glowColor: Color,
    isDark: Boolean,
    centered: Boolean,
    kineticPop: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val (fullLine, spans) = remember(words) {
        val (line, rawSpans) = buildIntactLineSpans(words)
        line to normalizeMonotonicSpans(rawSpans)
    }
    if (fullLine.isEmpty()) return

    val resolvedStyle = remember(textStyle, centered) {
        textStyle.copy(textAlign = if (centered) TextAlign.Center else TextAlign.Start)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onLongClick = onLongClick,
                onClick = onClick
            )
            .padding(vertical = 2.dp)
    ) {
        val maxWidthPx = with(density) { maxWidth.toPx().toInt().coerceAtLeast(64) }
        val hPadPx = with(density) { 6.dp.toPx() }
        val vPadPx = with(density) { 6.dp.toPx() }
        val layout = remember(fullLine, resolvedStyle, maxWidthPx) {
            textMeasurer.measure(
                text = AnnotatedString(fullLine),
                style = resolvedStyle,
                constraints = Constraints(minWidth = maxWidthPx, maxWidth = maxWidthPx)
            )
        }
        val lineWordBounds = remember(layout, spans) {
            Array(layout.lineCount) { lineIdx ->
                val lStart = layout.getLineStart(lineIdx)
                val lEnd = layout.getLineEnd(lineIdx, visibleEnd = true)
                spans.map { span ->
                    if (span.endChar > lStart && span.startChar < lEnd) {
                        wordVisualHorizontalBounds(layout, fullLine.length, span.startChar, span.endChar, lineIdx)
                    } else null
                }
            }
        }
        val heightDp = with(density) { (layout.size.height + vPadPx * 2f).toDp() }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(heightDp)
        ) {
            val positionMs = positionMsProvider()
            val activeSpanIdx = when {
                spans.isEmpty() || positionMs < spans.first().word.startMs -> -1
                positionMs >= spans.last().word.endMs -> spans.lastIndex
                else -> spans.indexOfLast { it.word.startMs <= positionMs }.coerceAtLeast(0)
            }
            val activeSpan = spans.getOrNull(activeSpanIdx)
            val isSingingNow = activeSpan != null && positionMs <= activeSpan.word.endMs
            val activeWordProgress = if (activeSpan != null) {
                val dur = (activeSpan.word.endMs - activeSpan.word.startMs).coerceAtLeast(80L).toFloat()
                ((positionMs - activeSpan.word.startMs).toFloat() / dur).coerceIn(0f, 1f)
            } else 0f

            val dimColor = inkColor.copy(alpha = if (isDark) 0.34f else 0.28f)
            val topLeft = Offset(0f, vPadPx)

            // 1. Intact base full-line pass in dim ink (never splits conjuncts/matras)
            drawText(
                textLayoutResult = layout,
                color = dimColor,
                topLeft = topLeft
            )

            if (activeSpanIdx < 0) return@Canvas

            val softHaloColor = if (isDark) glowColor.copy(alpha = 0.20f) else Color.Transparent
            val featherPx = 12.dp.toPx()
            val canvasW = size.width
            val canvasH = size.height
            val matraOverhang = vPadPx * 0.65f

            for (lineIdx in 0 until layout.lineCount) {
                val lStart = layout.getLineStart(lineIdx)
                val lEnd = layout.getLineEnd(lineIdx, visibleEnd = true)
                val clipTop = if (lineIdx == 0) 0f else (vPadPx + layout.getLineTop(lineIdx) - matraOverhang).coerceAtLeast(0f)
                val clipBottom = if (lineIdx == layout.lineCount - 1) canvasH else (vPadPx + layout.getLineBottom(lineIdx) + matraOverhang).coerceAtMost(canvasH)
                val isRtl = layout.getParagraphDirection(lStart.coerceIn(0, fullLine.lastIndex.coerceAtLeast(0))) ==
                    ResolvedTextDirection.Rtl

                val lastPastInLineIdx = (0 until activeSpanIdx).lastOrNull { idx ->
                    val sp = spans[idx]
                    sp.endChar > lStart && sp.startChar < lEnd
                }
                val activeInLine = activeSpan?.takeIf { it.endChar > lStart && it.startChar < lEnd }

                if (activeInLine == null) {
                    val activeAlreadyPassedLine = activeSpan != null && activeSpan.startChar >= lEnd
                    val lastPastSpan = lastPastInLineIdx?.let { spans[it] }
                    if (activeAlreadyPassedLine || (lastPastSpan != null && lastPastSpan.endChar >= lEnd)) {
                        clipRect(left = -hPadPx, top = clipTop, right = canvasW + hPadPx, bottom = clipBottom) {
                            drawText(textLayoutResult = layout, color = inkColor, topLeft = topLeft)
                        }
                    } else if (lastPastInLineIdx != null) {
                        val b = lineWordBounds[lineIdx].getOrNull(lastPastInLineIdx)
                        if (b != null) {
                            if (!isRtl) {
                                clipRect(left = -hPadPx, top = clipTop, right = b.second, bottom = clipBottom) {
                                    drawText(textLayoutResult = layout, color = inkColor, topLeft = topLeft)
                                }
                            } else {
                                clipRect(left = b.first, top = clipTop, right = canvasW + hPadPx, bottom = clipBottom) {
                                    drawText(textLayoutResult = layout, color = inkColor, topLeft = topLeft)
                                }
                            }
                        }
                    }
                    continue
                }

                // Active word is inside this visual line: smoothly wipe cached pixel bounds [left .. right]
                val bounds = lineWordBounds[lineIdx].getOrNull(activeSpanIdx) ?: continue

                if (!isRtl) {
                    val wipeX = bounds.first + (bounds.second - bounds.first) * activeWordProgress
                    clipRect(left = -hPadPx, top = clipTop, right = wipeX, bottom = clipBottom) {
                        if (isSingingNow && softHaloColor.alpha > 0.01f) {
                            drawText(
                                textLayoutResult = layout,
                                color = softHaloColor,
                                topLeft = Offset(topLeft.x, topLeft.y + 0.5f)
                            )
                        }
                        drawText(textLayoutResult = layout, color = inkColor, topLeft = topLeft)
                    }
                    val step = featherPx / 2f
                    val alphas = floatArrayOf(0.68f, 0.34f)
                    for (s in 0..1) {
                        val sl = wipeX + s * step
                        val sr = sl + step
                        clipRect(left = sl, top = clipTop, right = sr, bottom = clipBottom) {
                            drawText(
                                textLayoutResult = layout,
                                color = inkColor.copy(alpha = alphas[s]),
                                topLeft = topLeft
                            )
                        }
                    }
                } else {
                    val wipeX = bounds.second - (bounds.second - bounds.first) * activeWordProgress
                    clipRect(left = wipeX, top = clipTop, right = canvasW + hPadPx, bottom = clipBottom) {
                        drawText(textLayoutResult = layout, color = inkColor, topLeft = topLeft)
                    }
                    val step = featherPx / 2f
                    val alphas = floatArrayOf(0.68f, 0.34f)
                    for (s in 0..1) {
                        val sr = wipeX - s * step
                        val sl = sr - step
                        clipRect(left = sl, top = clipTop, right = sr, bottom = clipBottom) {
                            drawText(
                                textLayoutResult = layout,
                                color = inkColor.copy(alpha = alphas[s]),
                                topLeft = topLeft
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun IntactLineWordWipe(
    words: List<LyricWord>,
    positionMs: Long,
    textStyle: TextStyle,
    inkColor: Color,
    glowColor: Color,
    isDark: Boolean,
    centered: Boolean,
    kineticPop: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) = IntactLineWordWipe(
    words = words,
    positionMsProvider = { positionMs },
    textStyle = textStyle,
    inkColor = inkColor,
    glowColor = glowColor,
    isDark = isDark,
    centered = centered,
    kineticPop = kineticPop,
    onClick = onClick,
    onLongClick = onLongClick,
    modifier = modifier
)
