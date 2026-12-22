package com.nivak.player.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.nivak.player.ui.theme.rememberNivakHaptics
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/**
 * Ultra-smooth vertical-bar audio waveform progress bar:
 *  - Pixel-accurate feathered horizontal fill gliding continuously THROUGH bars (never stepping bar-by-bar!)
 *  - Crisp highlight + soft luminous glow halo around the playhead & active bars when tapping or scrubbing
 *  - Deterministic organic phrase peaks/valleys seeded per track
 *  - Subtle AutoMix cue window tint near the tail
 */
@Composable
fun WaveformProgressBar(
    songId: Long,
    progress: Float,
    activeColor: Color,
    inactiveColor: Color,
    autoMixWindowFraction: Float = 0f,
    onSeekChange: (Float) -> Unit,
    onSeekFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isDragging by remember { mutableStateOf(false) }
    var tapHighlight by remember { mutableStateOf(false) }
    var tapSeq by remember { mutableStateOf(0) }
    var dragProgress by remember { mutableFloatStateOf(progress) }
    val currentOnChange by rememberUpdatedState(onSeekChange)
    val currentOnFinish by rememberUpdatedState(onSeekFinish)
    val haptics = rememberNivakHaptics()

    LaunchedEffect(tapSeq) {
        if (tapSeq > 0) {
            tapHighlight = true
            delay(300L)
            tapHighlight = false
        }
    }

    val isInteracting = isDragging || tapHighlight
    val glowAlpha by animateFloatAsState(
        targetValue = if (isInteracting) 1f else 0f,
        animationSpec = tween(durationMillis = if (isInteracting) 110 else 320),
        label = "waveform_glow"
    )
    val barBoost by animateFloatAsState(
        targetValue = if (isDragging) 1.24f else if (tapHighlight) 1.14f else 1.0f,
        animationSpec = tween(durationMillis = 150),
        label = "waveform_boost"
    )

    val shownProgress = (if (isDragging) dragProgress else progress).coerceIn(0f, 1f)

    // Precompute 128 organic normalized amplitudes per track (phrase peaks + intro/outro taper)
    val samples = remember(songId) {
        val rng = Random((songId xor (songId ushr 32)).toInt() xor 0x3C6EF372)
        val count = 128
        val p1 = rng.nextFloat() * 6.28f
        val p2 = rng.nextFloat() * 6.28f
        val raw = FloatArray(count) { i ->
            val t = i.toFloat() / (count - 1).coerceAtLeast(1)
            val edgeEnv = when {
                t < 0.08f -> (t / 0.08f).coerceIn(0.14f, 1f)
                t > 0.92f -> ((1f - t) / 0.08f).coerceIn(0.14f, 1f)
                else -> 1f
            }
            val macro = 0.44f +
                0.30f * abs(sin(t * 14.5f + p1)) +
                0.24f * abs(sin(t * 31.0f + p2))
            val detail = 0.50f + rng.nextFloat() * 0.72f
            (macro * detail * edgeEnv).coerceIn(0.10f, 1.0f)
        }
        FloatArray(count) { i ->
            val prev = raw[(i - 1).coerceAtLeast(0)]
            val curr = raw[i]
            val next = raw[(i + 1).coerceAtMost(count - 1)]
            (curr * 0.62f + prev * 0.19f + next * 0.19f).coerceIn(0.10f, 1.0f)
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (size.width <= 0) return@detectTapGestures
                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    haptics.tick()
                    dragProgress = frac
                    tapSeq++
                    currentOnChange(frac)
                    currentOnFinish()
                }
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset ->
                        if (size.width <= 0) return@detectDragGestures
                        isDragging = true
                        haptics.tick()
                        val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        dragProgress = frac
                        currentOnChange(frac)
                    },
                    onDragEnd = {
                        isDragging = false
                        tapSeq++
                        haptics.tick()
                        currentOnFinish()
                    },
                    onDragCancel = { isDragging = false },
                    onDrag = { change, _ ->
                        if (size.width <= 0) return@detectDragGestures
                        change.consume()
                        val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        dragProgress = frac
                        currentOnChange(frac)
                    }
                )
            }
    ) {
        val w = size.width
        val h = size.height
        if (w <= 4f || h <= 4f || !w.isFinite()) return@Canvas

        val barWidthPx = 2.2.dp.toPx()
        val gapPx = 2.3.dp.toPx()
        val pitchPx = barWidthPx + gapPx
        val barCount = ((w + gapPx) / pitchPx).toInt().coerceIn(16, 120)
        val totalSpan = barCount * pitchPx - gapPx
        val startX = (w - totalSpan) * 0.5f
        val cy = h * 0.5f
        val maxHalfBar = (h * 0.40f).coerceAtLeast(4f)
        val minBarH = 3.dp.toPx()
        val radius = CornerRadius(barWidthPx * 0.5f, barWidthPx * 0.5f)
        val progressX = (startX + totalSpan * shownProgress).coerceIn(startX, startX + totalSpan)

        // 1. Subtle soft ambient halo behind the scrubbed bar region when manually tapping/dragging
        if (glowAlpha > 0.01f) {
            val haloR = 30.dp.toPx()
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        activeColor.copy(alpha = 0.42f * glowAlpha),
                        activeColor.copy(alpha = 0.14f * glowAlpha),
                        Color.Transparent
                    ),
                    center = Offset(progressX, cy),
                    radius = haloR
                ),
                radius = haloR,
                center = Offset(progressX, cy)
            )
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        activeColor.copy(alpha = 0.12f * glowAlpha),
                        Color.Transparent
                    )
                ),
                topLeft = Offset(startX, cy - 12.dp.toPx()),
                size = Size((progressX - startX).coerceAtLeast(0f), 24.dp.toPx())
            )
        }

        // 2. Draw all bars cleanly into the offscreen layer as mask silhouettes
        for (i in 0 until barCount) {
            val frac = if (barCount > 1) i.toFloat() / (barCount - 1) else 0f
            val sampleIdx = (frac * (samples.size - 1)).toInt().coerceIn(0, samples.lastIndex)
            val amp = samples[sampleIdx]
            val dist = abs(frac - shownProgress)
            val localBoost = if (glowAlpha > 0.01f && dist < 0.04f) {
                val factor = 1f - (dist / 0.04f)
                1f + (barBoost - 1f) * factor * glowAlpha
            } else 1f
            val barH = (amp * maxHalfBar * 2f * localBoost).coerceIn(minBarH, h * 0.92f)
            val x = startX + i * pitchPx
            val top = cy - barH * 0.5f

            drawRoundRect(
                color = Color.White,
                topLeft = Offset(x, top),
                size = Size(barWidthPx, barH),
                cornerRadius = radius
            )
        }

        // 3. Apply pixel-smooth feathered gradient across all bars via SrcIn!
        //    Moves silky-smooth continuously through each bar rather than popping whole bars on.
        val featherPx = 4.dp.toPx()
        val gradStart = (progressX - featherPx).coerceIn(0f, w)
        val gradEnd = (progressX + featherPx).coerceIn(gradStart + 0.5f, (w + 0.5f).coerceAtLeast(gradStart + 0.5f))
        val brightActive = if (glowAlpha > 0.01f) {
            Color(
                red = (activeColor.red + (1f - activeColor.red) * 0.25f * glowAlpha).coerceIn(0f, 1f),
                green = (activeColor.green + (1f - activeColor.green) * 0.25f * glowAlpha).coerceIn(0f, 1f),
                blue = (activeColor.blue + (1f - activeColor.blue) * 0.25f * glowAlpha).coerceIn(0f, 1f),
                alpha = (activeColor.alpha + 0.12f * glowAlpha).coerceIn(0f, 1f)
            )
        } else activeColor

        // Generous float32-safe stop margins so coerceIn can NEVER receive min > max
        val stop0 = (gradStart / w).coerceIn(0f, 0.990f)
        val stop1 = (gradEnd / w).coerceIn(stop0 + 0.002f, 0.994f)
        val tailStart = if (autoMixWindowFraction in 0.01f..0.45f) {
            (1f - autoMixWindowFraction).coerceIn(stop1 + 0.002f, 0.997f)
        } else 1f

        val stops = if (autoMixWindowFraction in 0.01f..0.45f && tailStart < 0.996f) {
            arrayOf(
                0f to brightActive,
                stop0 to brightActive,
                stop1 to inactiveColor,
                tailStart to inactiveColor,
                1f to activeColor.copy(alpha = 0.48f)
            )
        } else {
            arrayOf(
                0f to brightActive,
                stop0 to brightActive,
                stop1 to inactiveColor,
                1f to inactiveColor
            )
        }

        drawRect(
            brush = Brush.horizontalGradient(colorStops = stops, startX = 0f, endX = w),
            blendMode = BlendMode.SrcIn
        )
    }
}
