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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.nivak.player.ui.theme.rememberIsAppStarted
import com.nivak.player.ui.theme.rememberNivakHaptics
import kotlinx.coroutines.delay
import kotlin.math.sin

/**
 * Custom animated wavy / squiggly waveform progress bar adapted directly from
 * Obsidian Music's SquigglySlider.kt.
 *
 * - Plays a smooth flowing sine wave across the played segment while playing
 * - Gently flattens to a sleek straight line when paused
 * - Shows a subtle cue marker for AutoMix transition window near track end
 * - Supports accurate tap & drag scrubbing with crisp tactile haptics
 */
@Composable
fun SquigglyWaveformProgressBar(
    progress: Float,
    isPlaying: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    thumbColor: Color = activeColor,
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
        label = "squiggly_glow"
    )

    val shownProgress = (if (isDragging) dragProgress else progress).coerceIn(0f, 1f)

    val targetAmp = if (isPlaying && !isDragging) 11f else if (isDragging) 5f else 0f
    val amplitude by animateFloatAsState(
        targetValue = targetAmp,
        animationSpec = tween(durationMillis = 480),
        label = "squiggly_amp"
    )

    val isStarted = rememberIsAppStarted()
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying, isDragging, isStarted) {
        if (isStarted && (isPlaying || isDragging)) {
            var lastNs = 0L
            while (true) {
                withFrameNanos { now ->
                    if (lastNs != 0L) {
                        val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0f, 0.06f)
                        phase -= dt * 7.2f
                    }
                    lastNs = now
                }
            }
        }
    }

    val wavePath = remember { Path() }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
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
        if (w <= 2f || h <= 2f || !w.isFinite()) return@Canvas
        val cy = h / 2f
        val progressX = w * shownProgress
        val strokePx = if (isDragging) 4.2.dp.toPx() else 3.2.dp.toPx()

        // Active squiggly wave segment
        if (progressX > 1f) {
            wavePath.rewind()
            val frequency = 24f
            val step = 4f
            val startY = cy + sin(phase) * amplitude
            wavePath.moveTo(0f, startY)
            var x = step
            while (x < progressX) {
                val y = cy + sin((x / frequency) + phase) * amplitude
                wavePath.lineTo(x, y)
                x += step
            }
            wavePath.lineTo(progressX, cy + sin((progressX / frequency) + phase) * amplitude)

            if (glowAlpha > 0.01f) {
                drawPath(
                    path = wavePath,
                    color = activeColor.copy(alpha = 0.28f * glowAlpha),
                    style = Stroke(width = strokePx + 9.dp.toPx() * glowAlpha, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
            drawPath(
                path = wavePath,
                color = activeColor,
                style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        // Inactive straight track segment
        if (progressX < w - 1f) {
            drawLine(
                color = inactiveColor,
                start = Offset(progressX, cy),
                end = Offset(w, cy),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Optional AutoMix cue window highlight near end of track
        if (autoMixWindowFraction in 0.01f..0.45f) {
            val winStartX = (w * (1f - autoMixWindowFraction)).coerceAtLeast(progressX)
            if (w - winStartX > 4f) {
                val hPx = 3.dp.toPx()
                drawRoundRect(
                    color = activeColor.copy(alpha = 0.42f),
                    topLeft = Offset(winStartX, cy - hPx / 2f),
                    size = Size(w - winStartX, hPx),
                    cornerRadius = CornerRadius(hPx / 2f, hPx / 2f)
                )
            }
        }

        // Luminous highlight halo + crisp thumb centered cleanly on the track
        if (glowAlpha > 0.01f) {
            val haloR = 20.dp.toPx()
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        thumbColor.copy(alpha = 0.45f * glowAlpha),
                        thumbColor.copy(alpha = 0.14f * glowAlpha),
                        Color.Transparent
                    ),
                    center = Offset(progressX, cy),
                    radius = haloR
                ),
                radius = haloR,
                center = Offset(progressX, cy)
            )
        }
        val thumbRadius = if (isDragging) 8.5.dp.toPx() else if (tapHighlight) 7.5.dp.toPx() else 6.2.dp.toPx()
        drawCircle(
            color = thumbColor,
            radius = thumbRadius,
            center = Offset(progressX, cy)
        )
    }
}
