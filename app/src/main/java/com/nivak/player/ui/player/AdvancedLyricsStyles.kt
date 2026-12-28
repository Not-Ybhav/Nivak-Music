package com.nivak.player.ui.player

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nivak.player.domain.lyrics.LrcParser
import com.nivak.player.domain.model.LyricLine
import com.nivak.player.domain.model.LyricWord
import com.nivak.player.domain.model.Song
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.theme.NivakMotion
import com.nivak.player.ui.theme.fadingEdge
import com.nivak.player.ui.theme.rememberIsAppStarted
import kotlin.math.abs
import kotlin.math.exp

// ═══════════════════════════════════════════════════════════════════════════
//  1. CHASE LYRICS (faithful adaptation of Obsidian Music TimelineLyricsView / chase.mp4)
//     Glowing horizontal subway-style rail with smooth S-curve elevation changes,
//     luminous word node dots, active glowing orb halo, and word-level tracking.
// ═══════════════════════════════════════════════════════════════════════════

@Immutable
private data class ChaseWordNode(
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val worldX: Float,
    val centerX: Float,
    val widthPx: Float,
    val layout: TextLayoutResult
)

@Immutable
private data class ChasePhraseNode(
    val index: Int,
    val sourceIndex: Int,
    val startMs: Long,
    val endMs: Long,
    val worldY: Float,
    val entryX: Float,
    val exitX: Float,
    val words: List<ChaseWordNode>
)

@Composable
fun ChaseLyricsStage(
    lines: List<LyricLine>,
    positionMs: Long,
    wordSyncEnabled: Boolean,
    isDark: Boolean,
    inkColor: Color,
    artworkColors: List<Color>,
    onSeekTo: (Long) -> Unit,
    picking: Boolean = false,
    onLongPressLine: (Int) -> Unit = {},
    onTogglePickLine: (Int) -> Unit = {},
    modifier: Modifier = Modifier,
    isPlaying: Boolean = true
) {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()

    // Harmonize a warm luminous rail accent from the album artwork (matches chase.mp4)
    val railAccent = remember(artworkColors, isDark) {
        val raw = artworkColors.getOrElse(0) { Color(0xFFE6BE8A) }
        if (isDark) lerpColor(raw, Color(0xFFFFE1B8), 0.62f)
        else lerpColor(raw, Color(0xFF4A3628), 0.40f)
    }
    val hasComplexLines = remember(lines) { lines.any { containsComplexScript(it.text) } }
    val wordStyle = remember(hasComplexLines) {
        TextStyle(
            fontSize = 21.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = if (hasComplexLines) 0.sp else (-0.25).sp
        )
    }

    val wordGapPx = with(density) { 16.dp.toPx() }
    val connectorSpanPx = with(density) { 96.dp.toPx() }
    val stepOffsetPx = with(density) { 52.dp.toPx() }
    val nodeAboveTextPx = with(density) { 26.dp.toPx() }
    val railWidthPx = with(density) { 4.dp.toPx() }
    val glowWidthPx = with(density) { 11.dp.toPx() }
    val nodeRadiusPx = with(density) { 5.8.dp.toPx() }
    val activeOrbRadiusPx = with(density) { 6.8.dp.toPx() }
    val activeHaloRadiusPx = with(density) { 22.dp.toPx() }

    val phrases = remember(lines, wordSyncEnabled, wordGapPx, connectorSpanPx, stepOffsetPx) {
        val valid = lines.mapIndexedNotNull { srcIdx, line ->
            if (!line.isGap && line.text.isNotBlank()) srcIdx to line else null
        }
        val built = ArrayList<ChasePhraseNode>(valid.size)
        var cursorX = 0f
        valid.forEachIndexed { idx, (srcIdx, line) ->
            val nextStart = valid.getOrNull(idx + 1)?.second?.timestampMs ?: (line.timestampMs + 3600L)
            val endMs = maxOf(nextStart, line.timestampMs + 600L)
            val words = when {
                wordSyncEnabled && line.hasWordSync -> line.words
                else -> LrcParser.effectiveWordsForLine(line, endMs)
            }.ifEmpty {
                listOf(LyricWord(startMs = line.timestampMs, endMs = endMs, text = line.text))
            }

            // Alternate between upper & lower elevation lanes so consecutive phrases S-curve smoothly
            val laneY = if (idx % 2 == 0) 0f else -stepOffsetPx
            val wordNodes = ArrayList<ChaseWordNode>(words.size)
            val entryX = cursorX
            words.forEachIndexed { wIdx, word ->
                val layout = textMeasurer.measure(text = word.text, style = wordStyle)
                val wPx = layout.size.width.toFloat().coerceAtLeast(18f)
                val cX = cursorX + wPx * 0.5f
                wordNodes += ChaseWordNode(
                    text = word.text,
                    startMs = word.startMs,
                    endMs = word.endMs.coerceAtLeast(word.startMs + 80L),
                    worldX = cursorX,
                    centerX = cX,
                    widthPx = wPx,
                    layout = layout
                )
                cursorX += wPx + if (wIdx == words.lastIndex) 0f else wordGapPx
            }
            val exitX = cursorX.coerceAtLeast(entryX + 20f)
            built += ChasePhraseNode(
                index = idx,
                sourceIndex = srcIdx,
                startMs = line.timestampMs,
                endMs = endMs,
                worldY = laneY,
                entryX = entryX,
                exitX = exitX,
                words = wordNodes
            )
            cursorX += connectorSpanPx
        }
        built
    }

    if (phrases.isEmpty()) return

    // Compute exact continuous world X & Y target for current playback time
    fun computePlayheadTarget(posMs: Long): Triple<Float, Float, Pair<Int, Int>> {
        val pIdx = phrases.indexOfLast { it.startMs <= posMs }.coerceAtLeast(0)
        val phrase = phrases[pIdx]
        val words = phrase.words
        val wIdx = words.indexOfLast { it.startMs <= posMs }.coerceAtLeast(0)
        val word = words[wIdx]
        val nextWord = words.getOrNull(wIdx + 1)

        val targetX: Float
        val targetY: Float
        if (nextWord != null) {
            val dur = (nextWord.startMs - word.startMs).coerceAtLeast(80L).toFloat()
            val frac = ((posMs - word.startMs).toFloat() / dur).coerceIn(0f, 1f)
            val eased = FastOutSlowInEasing.transform(frac)
            targetX = word.centerX + (nextWord.centerX - word.centerX) * eased
            targetY = phrase.worldY
        } else {
            val nextPhrase = phrases.getOrNull(pIdx + 1)
            val wEnd = maxOf(word.endMs, word.startMs + 220L)
            if (nextPhrase != null && posMs > wEnd) {
                val bridgeDur = (nextPhrase.startMs - wEnd).coerceAtLeast(180L).toFloat()
                val frac = ((posMs - wEnd).toFloat() / bridgeDur).coerceIn(0f, 1f)
                val eased = FastOutSlowInEasing.transform(frac)
                val firstNext = nextPhrase.words.first()
                targetX = word.centerX + (firstNext.centerX - word.centerX) * eased
                targetY = phrase.worldY + (nextPhrase.worldY - phrase.worldY) * eased
            } else {
                targetX = word.centerX
                targetY = phrase.worldY
            }
        }
        return Triple(targetX, targetY, pIdx to wIdx)
    }

    val initialTarget = remember(phrases) { computePlayheadTarget(positionMs) }
    var camX by remember(phrases) { mutableFloatStateOf(initialTarget.first) }
    var camY by remember(phrases) { mutableFloatStateOf(initialTarget.second) }
    var scrubbingDeltaPx by remember { mutableFloatStateOf(0f) }

    var latestPosMs by remember { mutableStateOf(positionMs) }
    latestPosMs = positionMs

    val isStarted = rememberIsAppStarted()
    // Silky 60fps exponential camera chase — stops cleanly when paused & settled or backgrounded
    LaunchedEffect(phrases, isStarted, isPlaying, positionMs) {
        if (!isStarted) return@LaunchedEffect
        var lastMs = 0L
        while (true) {
            val (tx, ty, _) = computePlayheadTarget(latestPosMs)
            val dist = abs(tx - camX) + abs(ty - camY)
            if (!isPlaying && dist < 0.6f) {
                camX = tx
                camY = ty
                break
            }
            withFrameMillis { now ->
                val dt = if (lastMs == 0L) 16f else (now - lastMs).coerceIn(4L, 50L).toFloat()
                lastMs = now
                val (curTx, curTy, _) = computePlayheadTarget(latestPosMs)
                val k = (1f - exp(-dt / 95f)).coerceIn(0.08f, 1f)
                camX += (curTx - camX) * k
                camY += (curTy - camY) * k
            }
        }
    }

    val (_, _, activePair) = remember(positionMs, phrases) { computePlayheadTarget(positionMs) }
    val activePhraseIdx = activePair.first
    val activeWordIdx = activePair.second

    val fullConnectorPath = remember(phrases) { Path() }
    val activeConnectorPath = remember(phrases) { Path() }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val viewportW = with(density) { maxWidth.toPx() }
        val viewportH = with(density) { maxHeight.toPx() }
        val focusScreenX = viewportW * 0.42f
        val focusScreenY = viewportH * 0.48f

        val hFadeBrush = remember {
            Brush.horizontalGradient(
                0.00f to Color.Transparent,
                0.08f to Color.Black,
                0.92f to Color.Black,
                1.00f to Color.Transparent
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .fadingEdge(hFadeBrush)
                .pointerInput(phrases, viewportW, picking) {
                    detectTapGestures(
                        onLongPress = { offset ->
                            val worldTapX = offset.x - focusScreenX + camX
                            var closestPhrase: ChasePhraseNode? = null
                            var bestDist = Float.MAX_VALUE
                            phrases.forEach { p ->
                                p.words.forEach { w ->
                                    val d = abs(w.centerX - worldTapX)
                                    if (d < bestDist) {
                                        bestDist = d
                                        closestPhrase = p
                                    }
                                }
                            }
                            closestPhrase?.let { onLongPressLine(it.sourceIndex) }
                        },
                        onTap = { offset ->
                            val worldTapX = offset.x - focusScreenX + camX
                            var closestPhrase: ChasePhraseNode? = null
                            var closestWord: ChaseWordNode? = null
                            var bestDist = Float.MAX_VALUE
                            phrases.forEach { p ->
                                p.words.forEach { w ->
                                    val d = abs(w.centerX - worldTapX)
                                    if (d < bestDist) {
                                        bestDist = d
                                        closestPhrase = p
                                        closestWord = w
                                    }
                                }
                            }
                            if (picking) {
                                closestPhrase?.let { onTogglePickLine(it.sourceIndex) }
                            } else {
                                closestWord?.let { onSeekTo(it.startMs) }
                            }
                        }
                    )
                }
                .pointerInput(phrases) {
                    var dragStartCamX = 0f
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragStartCamX = camX
                            scrubbingDeltaPx = 0f
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            scrubbingDeltaPx -= dragAmount
                        },
                        onDragEnd = {
                            val targetWorldX = dragStartCamX + scrubbingDeltaPx
                            val nearest = phrases
                                .flatMap { it.words }
                                .minByOrNull { abs(it.centerX - targetWorldX) }
                            scrubbingDeltaPx = 0f
                            nearest?.let { onSeekTo(it.startMs) }
                        },
                        onDragCancel = { scrubbingDeltaPx = 0f }
                    )
                }
        ) {
            val viewCamX = camX + scrubbingDeltaPx
            val viewCamY = camY
            fun toScreenX(wx: Float): Float = focusScreenX + (wx - viewCamX)
            fun toScreenY(wy: Float): Float = focusScreenY + (wy - viewCamY)

            val cullLeft = -240f
            val cullRight = viewportW + 240f

            // 1. Build continuous smooth S-curve rail path across visible phrases
            fullConnectorPath.reset()
            activeConnectorPath.reset()

            var startedFull = false
            var startedActive = false
            phrases.forEachIndexed { idx, p ->
                val sx0 = toScreenX(p.entryX - 24f)
                val sx1 = toScreenX(p.exitX + 24f)
                val sy = toScreenY(p.worldY) - nodeAboveTextPx
                if (sx1 < cullLeft && idx < phrases.lastIndex && toScreenX(phrases[idx + 1].entryX - 24f) < cullLeft) {
                    return@forEachIndexed
                }
                if (sx0 > cullRight && idx > 0 && toScreenX(phrases[idx - 1].exitX + 24f) > cullRight) {
                    return@forEachIndexed
                }

                if (!startedFull) {
                    fullConnectorPath.moveTo(sx0, sy)
                    startedFull = true
                } else {
                    val prev = phrases[idx - 1]
                    val px = toScreenX(prev.exitX + 24f)
                    val py = toScreenY(prev.worldY) - nodeAboveTextPx
                    val midX = (px + sx0) * 0.5f
                    fullConnectorPath.cubicTo(midX, py, midX, sy, sx0, sy)
                }
                fullConnectorPath.lineTo(sx1, sy)

                // Illuminated completed segment up to playhead X
                val playX = focusScreenX
                if (sx0 <= playX) {
                    val clampedEnd = sx1.coerceAtMost(playX)
                    if (!startedActive) {
                        activeConnectorPath.moveTo(sx0, sy)
                        startedActive = true
                    } else {
                        val prev = phrases[idx - 1]
                        val px = toScreenX(prev.exitX + 24f)
                        val py = toScreenY(prev.worldY) - nodeAboveTextPx
                        val midX = (px + sx0) * 0.5f
                        activeConnectorPath.cubicTo(midX, py, midX, sy, sx0, sy)
                    }
                    if (clampedEnd > sx0) activeConnectorPath.lineTo(clampedEnd, sy)
                }
            }

            // Base track line (muted warm tone ahead of playhead)
            drawPath(
                path = fullConnectorPath,
                color = railAccent.copy(alpha = if (isDark) 0.42f else 0.34f),
                style = Stroke(width = railWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            // Soft outer glow behind completed track
            drawPath(
                path = activeConnectorPath,
                color = railAccent.copy(alpha = if (isDark) 0.28f else 0.20f),
                style = Stroke(width = glowWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            // Crisp bright completed track
            drawPath(
                path = activeConnectorPath,
                color = if (isDark) lerpColor(railAccent, Color.White, 0.58f) else railAccent,
                style = Stroke(width = railWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // 2. Draw word node dots and crisp words directly beneath
            phrases.forEachIndexed { pIdx, phrase ->
                val sy = toScreenY(phrase.worldY)
                val railY = sy - nodeAboveTextPx
                phrase.words.forEachIndexed { wIdx, word ->
                    val cx = toScreenX(word.centerX)
                    if (cx < -180f || cx > viewportW + 180f) return@forEachIndexed

                    val isCurrent = pIdx == activePhraseIdx && wIdx == activeWordIdx
                    val isPast = pIdx < activePhraseIdx || (pIdx == activePhraseIdx && wIdx < activeWordIdx)

                    // Node circle above the word
                    when {
                        isCurrent -> {
                            // Multi-layer luminous orb glow matching chase.mp4
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = if (isDark) 0.85f else 0.65f),
                                        railAccent.copy(alpha = 0.35f),
                                        Color.Transparent
                                    ),
                                    center = Offset(cx, railY),
                                    radius = activeHaloRadiusPx
                                ),
                                radius = activeHaloRadiusPx,
                                center = Offset(cx, railY)
                            )
                            drawCircle(
                                color = if (isDark) Color.White else railAccent,
                                radius = activeOrbRadiusPx,
                                center = Offset(cx, railY)
                            )
                        }
                        isPast -> {
                            drawCircle(
                                color = inkColor.copy(alpha = if (isDark) 0.58f else 0.45f),
                                radius = nodeRadiusPx,
                                center = Offset(cx, railY)
                            )
                        }
                        else -> {
                            drawCircle(
                                color = if (isDark) Color(0xFF141316) else Color.White,
                                radius = nodeRadiusPx,
                                center = Offset(cx, railY)
                            )
                            drawCircle(
                                color = if (isDark) Color.White.copy(alpha = 0.90f) else railAccent,
                                radius = nodeRadiusPx,
                                center = Offset(cx, railY),
                                style = Stroke(width = 2.2.dp.toPx())
                            )
                        }
                    }

                    // Word text directly underneath the node dot
                    val distFromCenter = (abs(cx - focusScreenX) / (viewportW * 0.55f)).coerceIn(0f, 1f)
                    val edgeAlpha = (1f - distFromCenter * 0.55f).coerceIn(0.28f, 1f)
                    val textAlpha = when {
                        isCurrent -> 1f
                        isPast -> 0.62f * edgeAlpha
                        else -> 0.78f * edgeAlpha
                    }
                    val wordColor = inkColor.copy(alpha = textAlpha)
                    val scale = if (isCurrent) 1.09f else 1.0f

                    drawContext.canvas.save()
                    drawContext.canvas.translate(cx, sy + word.layout.size.height * 0.5f)
                    drawContext.canvas.scale(scale, scale)
                    drawText(
                        textLayoutResult = word.layout,
                        color = wordColor,
                        topLeft = Offset(-word.widthPx * 0.5f, -word.layout.size.height * 0.5f)
                    )
                    drawContext.canvas.restore()
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════
//  2. BUBBLE LYRICS (faithful adaptation of Obsidian Music KineticLyricsView / bubble.mp4)
//     Rotating blurred circular album artwork disc behind poster-style uppercase
//     display words + delicate italic connector words + morphing coral/accent bubble pill!
// ═══════════════════════════════════════════════════════════════════════════

private val BUBBLE_CONNECTOR_WORDS = setOf(
    "into", "with", "the", "a", "an", "to", "of", "on", "in", "for",
    "and", "or", "but", "by", "at", "from", "as", "my", "her", "his",
    "our", "their", "it", "is", "are", "was", "were", "be", "im", "i'm",
    "so", "no", "we", "me", "ya"
)

private fun pickContrastingBubbleInk(bg: Color): Color {
    return if (bg.luminance() > 0.48f) Color(0xFF101116) else Color.White
}

internal fun computePastelBubbleHsv(hue: Float, saturation: Float, value: Float): Triple<Float, Float, Float> {
    var h = ((hue % 360f) + 360f) % 360f
    // Soften harsh lime / pure green hues slightly toward mint/emerald
    if (h in 74f..136f) {
        val progress = ((h - 74f) / (136f - 74f)).coerceIn(0f, 1f)
        val targetMintEmerald = 148f + progress * 16f
        hsvShift(h, targetMintEmerald, 0.72f).also { h = it }
    }
    // Soft baby-pastel palette (e.g. baby pink instead of neon magenta, soft mint instead of acid green)
    val s = (saturation * 0.54f).coerceIn(0.22f, 0.38f)
    val v = value.coerceIn(0.86f, 0.95f)
    return Triple(h, s, v)
}

private fun hsvShift(a: Float, b: Float, t: Float): Float = a + (b - a) * t

/**
 * Picks a luminous, song-matched bubble highlight accent directly from [artworkColors]
 * while preserving the track's true palette hue rather than forcing a single fixed tint.
 */
internal fun pickDynamicBubbleAccent(artworkColors: List<Color>): Color {
    if (artworkColors.isEmpty()) return Color(0xFF64B5F6)
    val hsv = FloatArray(3)
    var bestColor = artworkColors[0]
    var bestScore = -1f
    for (candidate in artworkColors.take(4)) {
        val argb = (
            ((candidate.alpha * 255f).toInt().coerceIn(0, 255) shl 24) or
                ((candidate.red * 255f).toInt().coerceIn(0, 255) shl 16) or
                ((candidate.green * 255f).toInt().coerceIn(0, 255) shl 8) or
                (candidate.blue * 255f).toInt().coerceIn(0, 255)
            )
        android.graphics.Color.colorToHSV(argb, hsv)
        val sat = hsv[1]
        val valB = hsv[2]
        // Prefer richer chromatic hues with usable brightness for the frosted pill
        val score = sat * 1.4f + (if (valB in 0.25f..0.95f) 0.45f else 0.1f)
        if (score > bestScore) {
            bestScore = score
            bestColor = candidate
        }
    }
    val argb = (
        (0xFF shl 24) or
            ((bestColor.red * 255f).toInt().coerceIn(0, 255) shl 16) or
            ((bestColor.green * 255f).toInt().coerceIn(0, 255) shl 8) or
            (bestColor.blue * 255f).toInt().coerceIn(0, 255)
        )
    android.graphics.Color.colorToHSV(argb, hsv)
    if (hsv[1] < 0.08f) {
        // Monochrome cover: crisp silver-white highlight derived from the cover tone
        return lerpColor(bestColor, Color(0xFFE6EAF2), 0.72f)
    }
    val (h, s, v) = computePastelBubbleHsv(hsv[0], hsv[1], hsv[2])
    hsv[0] = h
    hsv[1] = s
    hsv[2] = v
    return Color(android.graphics.Color.HSVToColor(hsv))
}

@Composable
fun BubbleLyricsStage(
    song: Song,
    lines: List<LyricLine>,
    listState: LazyListState,
    activeIndex: Int,
    positionMs: Long,
    isPlaying: Boolean,
    isUserBrowsing: Boolean,
    blurUnfocused: Boolean,
    reducedEffects: Boolean,
    wordSyncEnabled: Boolean,
    artworkColors: List<Color>,
    inkColor: Color,
    isDark: Boolean,
    targetFocusOffset: Int,
    onSeekTo: (Long) -> Unit,
    onStopBrowsing: () -> Unit,
    picking: Boolean = false,
    pickedIndices: Set<Int> = emptySet(),
    onLongPressLine: (Int) -> Unit = {},
    onTogglePickLine: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    // Dynamically themed pill accent matching the currently playing song's artwork colors
    val targetAccent = remember(artworkColors) { pickDynamicBubbleAccent(artworkColors) }
    val pillAccent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(700),
        label = "bubble_pill_accent"
    )
    val pillInk = remember(pillAccent) { pickContrastingBubbleInk(pillAccent) }

    val isStarted = rememberIsAppStarted()
    var currentAngle by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying, isStarted, reducedEffects) {
        if (!isPlaying || !isStarted || reducedEffects) return@LaunchedEffect
        var lastMs = 0L
        while (true) {
            withFrameMillis { now ->
                val dt = if (lastMs == 0L) 0f else (now - lastMs).coerceIn(0L, 64L) / 1000f
                lastMs = now
                currentAngle = (currentAngle + 15f * dt) % 360f
            }
        }
    }

    LaunchedEffect(activeIndex, isUserBrowsing, picking) {
        if (activeIndex >= 0 && !isUserBrowsing && !picking) {
            listState.animateScrollToItem(index = activeIndex, scrollOffset = targetFocusOffset)
        }
    }

    val edgeFadeBrush = remember {
        Brush.verticalGradient(
            0.0f to Color.Transparent,
            0.14f to Color.Black,
            0.82f to Color.Black,
            1.0f to Color.Transparent
        )
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val discSize = minOf(maxWidth * 0.72f, maxHeight * 0.76f, 274.dp).coerceAtLeast(120.dp)
        val isCompactH = maxHeight < 420.dp
        // Rotating blurred circular album-artwork spotlight disc directly behind active lyric
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(discSize)
                .graphicsLayer {
                    scaleX = if (isPlaying) 1.0f else 0.94f
                    scaleY = if (isPlaying) 1.0f else 0.94f
                    alpha = if (isDark) 0.56f else 0.28f
                }
                .clip(CircleShape)
                .rotate(currentAngle)
                .then(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !reducedEffects) {
                        Modifier.blur(12.dp)
                    } else Modifier
                )
        ) {
            AlbumArt(
                artworkUri = song.artworkUri,
                seed = "${song.title}-${song.artist}",
                shape = CircleShape,
                iconSize = 64.dp,
                modifier = Modifier.fillMaxSize()
            )
            // Soft vignette rim matching bubble.mp4 spotlight edge
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            0.0f to Color.Transparent,
                            0.62f to Color.Black.copy(alpha = 0.08f),
                            1.0f to Color.Black.copy(alpha = 0.58f)
                        )
                    )
            )
        }

        // Kinetic stacked poster lyric rows centered over the spotlight disc
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .fadingEdge(edgeFadeBrush),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = if (isCompactH) 68.dp else 180.dp),
            verticalArrangement = Arrangement.spacedBy(if (isCompactH) 18.dp else 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            itemsIndexed(
                items = lines,
                key = { idx, line -> "bub_${idx}_${line.timestampMs}" }
            ) { idx, line ->
                val isActive = idx == activeIndex
                val distance = if (activeIndex >= 0) abs(idx - activeIndex) else idx.coerceAtMost(4)
                val nextLineStartMs = lines.getOrNull(idx + 1)?.timestampMs ?: (line.timestampMs + 3800L)

                if (line.isGap) {
                    if (isActive) {
                        BubbleGapEqBars(color = pillAccent, isAnimating = isPlaying && isStarted && !reducedEffects)
                    }
                } else {
                    val words = remember(line, nextLineStartMs, wordSyncEnabled) {
                        when {
                            !wordSyncEnabled -> emptyList()
                            line.hasWordSync -> line.words
                            else -> LrcParser.effectiveWordsForLine(line, nextLineStartMs)
                        }
                    }

                    val isPicked = idx in pickedIndices
                    val rowScale by animateFloatAsState(
                        targetValue = when {
                            isPicked -> 0.96f
                            isActive -> 1.0f
                            distance == 1 -> 0.84f
                            else -> 0.72f
                        },
                        animationSpec = spring(dampingRatio = 0.78f, stiffness = 260f),
                        label = "bubble_row_scale"
                    )
                    val rowAlpha by animateFloatAsState(
                        targetValue = when {
                            isPicked -> 1.0f
                            picking -> 0.56f
                            isActive -> 1.0f
                            isUserBrowsing -> 0.72f
                            distance == 1 -> 0.52f
                            distance == 2 -> 0.28f
                            else -> 0.16f
                        },
                        animationSpec = tween(300),
                        label = "bubble_row_alpha"
                    )
                    val blurDp by animateDpAsState(
                        targetValue = when {
                            reducedEffects || !blurUnfocused || isActive || isUserBrowsing || picking -> 0.dp
                            distance == 1 -> 1.1.dp
                            else -> 2.1.dp
                        },
                        animationSpec = tween(320),
                        label = "bubble_row_blur"
                    )

                    BubblePhraseBlock(
                        line = line,
                        words = words,
                        isActive = isActive,
                        positionMs = if (isActive) positionMs else -1L,
                        inkColor = inkColor,
                        pillAccent = pillAccent,
                        pillInk = pillInk,
                        isDark = isDark,
                        animateCursor = isPlaying && isStarted && !reducedEffects,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurDp > 0.05.dp) {
                                    Modifier.blur(blurDp)
                                } else Modifier
                            )
                            .graphicsLayer {
                                scaleX = rowScale
                                scaleY = rowScale
                                alpha = rowAlpha
                                transformOrigin = TransformOrigin(0.5f, 0.5f)
                            }
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                when {
                                    isPicked -> inkColor.copy(alpha = 0.16f)
                                    picking -> inkColor.copy(alpha = 0.05f)
                                    else -> Color.Transparent
                                }
                            )
                            .combinedClickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onLongClick = { onLongPressLine(idx) },
                                onClick = {
                                    if (picking) {
                                        onTogglePickLine(idx)
                                    } else {
                                        onStopBrowsing()
                                        onSeekTo(line.timestampMs)
                                    }
                                }
                            )
                            .then(if (picking) Modifier.padding(horizontal = 8.dp, vertical = 6.dp) else Modifier)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BubblePhraseBlock(
    line: LyricLine,
    words: List<LyricWord>,
    isActive: Boolean,
    positionMs: Long,
    inkColor: Color,
    pillAccent: Color,
    pillInk: Color,
    isDark: Boolean,
    animateCursor: Boolean = true,
    modifier: Modifier = Modifier
) {
    val activeWordIdx = remember(words, positionMs, isActive) {
        if (!isActive || words.isEmpty()) -1
        else words.indexOfLast { it.startMs <= positionMs }.coerceAtLeast(0)
    }

    val tokens = remember(line.text, words) {
        if (words.isNotEmpty()) words.map { it.text }
        else line.text.split(Regex("\\s+")).filter { it.isNotBlank() }
    }

    FlowRow(
        modifier = modifier.padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        tokens.forEachIndexed { idx, rawWord ->
            val clean = rawWord.trim().trimEnd(',', '.', '!', '?').lowercase()
            val isConnector = clean in BUBBLE_CONNECTOR_WORDS && tokens.size > 2
            val isCurrentWord = isActive && idx == activeWordIdx
            val isPastWord = isActive && activeWordIdx >= 0 && idx < activeWordIdx
            val displayWord = if (isConnector) rawWord.lowercase() else rawWord.uppercase()

            val popScale by animateFloatAsState(
                targetValue = if (isCurrentWord) 1.07f else 1.0f,
                animationSpec = spring(dampingRatio = 0.65f, stiffness = 360f),
                label = "bubble_word_pop"
            )

            Box(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = popScale
                        scaleY = popScale
                    }
                    .then(
                        if (isCurrentWord) {
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(pillAccent)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        } else {
                            Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isConnector -> Text(
                        text = displayWord,
                        fontSize = 18.sp,
                        lineHeight = 26.sp,
                        fontStyle = FontStyle.Italic,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Normal,
                        color = when {
                            isCurrentWord -> pillInk
                            isPastWord -> inkColor.copy(alpha = 0.90f)
                            else -> inkColor.copy(alpha = 0.68f)
                        },
                        textAlign = TextAlign.Center
                    )
                    isCurrentWord -> Text(
                        text = displayWord,
                        fontSize = 25.sp,
                        lineHeight = 30.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.4.sp,
                        color = pillInk,
                        textAlign = TextAlign.Center
                    )
                    isActive && !isPastWord -> {
                        // Crisp outlined/hollow unsung display word (signature bubble.mp4 look!)
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = displayWord,
                                style = TextStyle(
                                    fontSize = 25.sp,
                                    lineHeight = 30.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 0.4.sp,
                                    color = inkColor.copy(alpha = if (isDark) 0.56f else 0.48f),
                                    drawStyle = Stroke(width = 2.2f, join = StrokeJoin.Round)
                                ),
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = displayWord,
                                fontSize = 25.sp,
                                lineHeight = 30.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.4.sp,
                                color = inkColor.copy(alpha = 0.14f),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    else -> Text(
                        text = displayWord,
                        fontSize = 25.sp,
                        lineHeight = 30.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.4.sp,
                        color = inkColor.copy(alpha = if (isPastWord) 1f else 0.85f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // Signature trailing blinking accent block cursor in active Bubble line
        if (isActive && tokens.isNotEmpty()) {
            val blink = if (animateCursor) {
                rememberInfiniteTransition(label = "bubble_cursor").animateFloat(
                    initialValue = 0.45f,
                    targetValue = 1.0f,
                    animationSpec = infiniteRepeatable(tween(460), RepeatMode.Reverse),
                    label = "bubble_cursor_alpha"
                ).value
            } else 0.85f
            Box(
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .width(10.dp)
                    .height(24.dp)
                    .graphicsLayer { alpha = blink }
                    .clip(RoundedCornerShape(3.dp))
                    .background(pillAccent)
            )
        }
    }
}

@Composable
private fun BubbleGapEqBars(color: Color, isAnimating: Boolean = true) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(32.dp)
    ) {
        val delays = listOf(0, 110, 220, 90, 180)
        val staticHeights = listOf(12f, 20f, 24f, 16f, 10f)
        if (isAnimating) {
            val infinite = rememberInfiniteTransition(label = "bub_eq")
            delays.forEachIndexed { idx, delay ->
                val h by infinite.animateFloat(
                    initialValue = 8f,
                    targetValue = 28f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(420 + idx * 45, delayMillis = delay, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "eq_$idx"
                )
                Box(
                    modifier = Modifier
                        .width(5.dp)
                        .height(h.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(color)
                )
            }
        } else {
            staticHeights.forEach { h ->
                Box(
                    modifier = Modifier
                        .width(5.dp)
                        .height(h.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(color)
                )
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════
//  3. MINIMAL WORD-BY-WORD SWEEP (matches minimal.mp4)
//     Ultra-clean left-aligned modern sans-serif with silky horizontal
//     luminance sweep per word and zero distracting neon bounce/glow.
// ═══════════════════════════════════════════════════════════════════════════

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MinimalWordWipeLine(
    words: List<LyricWord>,
    positionMs: Long,
    inkColor: Color,
    isDark: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val baseStyle = remember {
        TextStyle(
            fontSize = 27.sp,
            lineHeight = 35.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp
        )
    }
    val hasComplexScript = remember(words) {
        words.any { containsComplexScript(it.text) }
    }
    if (hasComplexScript) {
        IntactLineWordWipe(
            words = words,
            positionMs = positionMs,
            textStyle = baseStyle.copy(letterSpacing = 0.sp),
            inkColor = inkColor,
            glowColor = inkColor,
            isDark = isDark,
            centered = false,
            kineticPop = false,
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = modifier
        )
        return
    }

    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onLongClick = onLongClick,
                onClick = onClick
            )
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        words.forEach { word ->
            val duration = (word.endMs - word.startMs).coerceAtLeast(80L).toFloat()
            val rawProgress = ((positionMs - word.startMs).toFloat() / duration).coerceIn(0f, 1f)
            val layout = remember(word.text, baseStyle) {
                textMeasurer.measure(text = word.text, style = baseStyle)
            }
            val widthDp = with(density) { layout.size.width.toDp() }
            val heightDp = with(density) { layout.size.height.toDp() }

            Canvas(modifier = Modifier.size(width = widthDp + 1.dp, height = heightDp + 1.dp)) {
                val bright = inkColor
                val dim = inkColor.copy(alpha = if (isDark) 0.34f else 0.28f)
                val w = layout.size.width.toFloat().coerceAtLeast(1f)

                val bandPercent = 36f
                val posPercent = -bandPercent + rawProgress * (100f + bandPercent)
                val lo = posPercent / 100f
                val hi = (posPercent + bandPercent) / 100f
                val bandW = (hi - lo).coerceAtLeast(0.001f)
                fun colorAt(x: Float): Color =
                    lerpColor(bright, dim, ((x - lo) / bandW).coerceIn(0f, 1f))

                val s0 = lo.coerceIn(0.0001f, 0.9994f)
                val s1 = hi.coerceIn(s0 + 0.0003f, 0.9998f)
                val brush = Brush.horizontalGradient(
                    0f to colorAt(0f),
                    s0 to colorAt(s0),
                    s1 to colorAt(s1),
                    1f to colorAt(1f),
                    startX = 0f,
                    endX = w
                )

                drawText(
                    textLayoutResult = layout,
                    brush = brush,
                    topLeft = Offset.Zero
                )
            }
        }
    }
}
