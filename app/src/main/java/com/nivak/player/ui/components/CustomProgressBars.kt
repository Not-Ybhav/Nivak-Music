package com.nivak.player.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.nivak.player.ui.theme.LocalPrefersReducedMotion
import com.nivak.player.ui.theme.rememberIsAppStarted
import com.nivak.player.ui.theme.rememberNivakHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Unified zero-slop seek gesture supporting instant tap, press-and-hold, and continuous
 * horizontal scrubbing without letting parent vertical swipe-to-dismiss steal the touch.
 */
@Composable
fun Modifier.scrubbableSeekGesture(
    onStart: (Float) -> Unit,
    onMove: (Float) -> Unit,
    onEnd: () -> Unit,
    onCancel: () -> Unit = onEnd
): Modifier {
    val currentOnStart by rememberUpdatedState(onStart)
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnEnd by rememberUpdatedState(onEnd)
    val currentOnCancel by rememberUpdatedState(onCancel)

    return this.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (size.width <= 0) return@awaitEachGesture
            down.consume()
            val widthF = size.width.toFloat().coerceAtLeast(1f)
            var lastFrac = (down.position.x / widthF).coerceIn(0f, 1f)
            var completed = false
            try {
                currentOnStart(lastFrac)
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        change.consume()
                        completed = true
                        currentOnEnd()
                        break
                    }
                    change.consume()
                    val frac = (change.position.x / widthF).coerceIn(0f, 1f)
                    if (frac != lastFrac) {
                        lastFrac = frac
                        currentOnMove(frac)
                    }
                }
            } finally {
                if (!completed) {
                    currentOnCancel()
                }
            }
        }
    }
}

@Composable
fun rememberAutoMixBlinkAlpha(isAutoMixing: Boolean): Float {
    if (!isAutoMixing) return 1f
    val infinite = rememberInfiniteTransition(label = "automix_blink")
    val alpha by infinite.animateFloat(
        initialValue = 0.42f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 520, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "automix_blink_alpha"
    )
    return alpha
}

/**
 * Draws the tiny vertical AutoMix cue marker at `(1f - autoMixWindowFraction) * w`
 * and pulses smoothly while AutoMix is actively crossfading.
 */
fun DrawScope.drawAutoMixTriggerMarker(
    w: Float,
    cy: Float,
    autoMixWindowFraction: Float,
    activeColor: Color,
    isAutoMixing: Boolean,
    blinkAlpha: Float,
    barHeightPx: Float
) {
    if (autoMixWindowFraction !in 0.01f..0.45f || w <= 4f) return
    val markX = (w * (1f - autoMixWindowFraction)).coerceIn(4f, w - 4f)
    val tickW = 2.6.dp.toPx()
    val tickH = (barHeightPx * 2.2f).coerceIn(11.dp.toPx(), 16.dp.toPx())
    val markerAlpha = if (isAutoMixing) blinkAlpha else 0.78f

    if (isAutoMixing) {
        val haloR = 11.dp.toPx()
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(activeColor.copy(alpha = 0.45f * blinkAlpha), Color.Transparent),
                center = Offset(markX, cy),
                radius = haloR
            ),
            radius = haloR,
            center = Offset(markX, cy)
        )
    }

    drawRoundRect(
        color = activeColor.copy(alpha = markerAlpha),
        topLeft = Offset(markX - tickW * 0.5f, cy - tickH * 0.5f),
        size = Size(tickW, tickH),
        cornerRadius = CornerRadius(tickW * 0.5f, tickW * 0.5f)
    )
}

@Composable
private fun rememberLoopingPhase(isPlaying: Boolean, speedRadPerSec: Float = 3.2f): Float {
    val isStarted = rememberIsAppStarted()
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying, isStarted, speedRadPerSec) {
        if (!isPlaying || !isStarted) return@LaunchedEffect
        var lastMs = 0L
        while (true) {
            withFrameMillis { now ->
                val dt = if (lastMs == 0L) 0f else ((now - lastMs).coerceIn(0L, 64L)) / 1000f
                lastMs = now
                phase = (phase + speedRadPerSec * dt) % (2f * PI.toFloat())
            }
        }
    }
    return phase
}

/**
 * Equalizer spectrum slider matching the uploaded reference image:
 * Animated vertical spectrum bars riding directly above a glowing seek bar with orb thumb.
 */
@Composable
fun EqualizerProgressBar(
    songId: Long,
    progress: Float,
    isPlaying: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    thumbColor: Color,
    onSeekChange: (Float) -> Unit,
    onSeekFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberNivakHaptics()
    var dragging by remember { mutableStateOf(false) }
    var dragFrac by remember { mutableFloatStateOf(progress) }
    var tapSeq by remember { mutableIntStateOf(0) }
    var highlight by remember { mutableStateOf(false) }
    LaunchedEffect(tapSeq) {
        if (tapSeq > 0) {
            highlight = true
            delay(280L)
            highlight = false
        }
    }

    val phase = rememberLoopingPhase(isPlaying, speedRadPerSec = 4.6f)
    val glowAlpha by animateFloatAsState(if (dragging || highlight) 0.55f else 0.18f, tween(200), label = "eq_glow")
    val barCount = 46
    val baseProfile = remember(songId) {
        val rng = java.util.Random(songId * 17L + 3L)
        FloatArray(barCount) { idx ->
            val x = idx.toFloat() / (barCount - 1).toFloat()
            val peak1 = exp(-((x - 0.22f) * (x - 0.22f)) / 0.008f) * 0.72f
            val peak2 = exp(-((x - 0.50f) * (x - 0.50f)) / 0.005f) * 0.92f
            val peak3 = exp(-((x - 0.72f) * (x - 0.72f)) / 0.010f) * 0.44f
            (0.14f + peak1 + peak2 + peak3 + rng.nextFloat() * 0.20f).coerceIn(0.12f, 1.0f)
        }
    }
    val displayFrac = if (dragging) dragFrac else progress.coerceIn(0f, 1f)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .scrubbableSeekGesture(
                onStart = { frac ->
                    dragging = true
                    dragFrac = frac
                    haptics.tick()
                    onSeekChange(frac)
                },
                onMove = { frac ->
                    dragFrac = frac
                    onSeekChange(frac)
                },
                onEnd = {
                    dragging = false
                    tapSeq++
                    haptics.tick()
                    onSeekFinish()
                },
                onCancel = {
                    dragging = false
                    onSeekFinish()
                }
            )
    ) {
        val w = size.width
        val h = size.height
        if (w <= 4f || h <= 4f) return@Canvas
        val lineY = h - 10.dp.toPx()
        val spectrumBottomY = lineY - 9.dp.toPx()
        val maxBarH = h * 0.56f
        val slotW = w / barCount.toFloat()
        val barStroke = (slotW * 0.50f).coerceIn(2.dp.toPx(), 4.dp.toPx())

        // Spectrum equalizer bars riding above the seek rail
        for (i in 0 until barCount) {
            val x = i * slotW + slotW * 0.5f
            val frac = i.toFloat() / (barCount - 1).toFloat()
            val played = frac <= displayFrac
            val animMul = if (isPlaying) {
                0.76f + 0.24f * sin(phase + i * 0.55f)
            } else {
                0.86f
            }
            val barH = (maxBarH * baseProfile[i] * animMul).coerceAtLeast(3.dp.toPx())
            drawLine(
                color = if (played) activeColor else inactiveColor.copy(alpha = 0.72f),
                start = Offset(x, spectrumBottomY),
                end = Offset(x, spectrumBottomY - barH),
                strokeWidth = barStroke,
                cap = StrokeCap.Round
            )
        }

        // Dashed subtle baseline directly under bars
        val dashLen = 3.dp.toPx()
        var dx = 0f
        while (dx < w) {
            drawLine(
                color = inactiveColor.copy(alpha = 0.36f),
                start = Offset(dx, lineY - 6.dp.toPx()),
                end = Offset((dx + dashLen).coerceAtMost(w), lineY - 6.dp.toPx()),
                strokeWidth = 1.dp.toPx()
            )
            dx += dashLen * 2f
        }

        // Seek rail (inactive + glowing active)
        drawLine(inactiveColor, Offset(0f, lineY), Offset(w, lineY), strokeWidth = 3.5.dp.toPx(), cap = StrokeCap.Round)
        val px = w * displayFrac
        if (px > 1f) {
            drawLine(
                color = activeColor.copy(alpha = glowAlpha),
                start = Offset(0f, lineY),
                end = Offset(px, lineY),
                strokeWidth = 9.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = activeColor,
                start = Offset(0f, lineY),
                end = Offset(px, lineY),
                strokeWidth = 3.8.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Glowing orb thumb
        drawCircle(
            color = thumbColor.copy(alpha = glowAlpha + 0.14f),
            radius = if (dragging || highlight) 13.dp.toPx() else 10.dp.toPx(),
            center = Offset(px, lineY)
        )
        drawCircle(
            color = thumbColor,
            radius = if (dragging || highlight) 6.5.dp.toPx() else 5.2.dp.toPx(),
            center = Offset(px, lineY)
        )
    }
}

/**
 * ECG Heartbeat monitor progress bar matching `video_2026-12-21_04-52-31.mp4`:
 * A sweeping luminous P-QRS-T heartbeat pulse racing along the progress track!
 */
@Composable
fun HeartbeatProgressBar(
    progress: Float,
    isPlaying: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    thumbColor: Color,
    onSeekChange: (Float) -> Unit,
    onSeekFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberNivakHaptics()
    var dragging by remember { mutableStateOf(false) }
    var dragFrac by remember { mutableFloatStateOf(progress) }
    val sweepPhase = rememberLoopingPhase(isPlaying, speedRadPerSec = 2.6f)
    val sweepCenter = (sweepPhase / (2f * PI.toFloat())).coerceIn(0f, 1f)
    val displayFrac = if (dragging) dragFrac else progress.coerceIn(0f, 1f)
    val inactivePath = remember { Path() }
    val activePath = remember { Path() }

    // Classic ECG P-QRS-T pulse wave relative to pulse center u in [-0.14 .. +0.14]
    fun ecgOffset(u: Float): Float {
        return when {
            u in -0.10f..-0.055f -> {
                val t = (u + 0.10f) / 0.045f
                -sin(t * PI).toFloat() * 0.18f
            }
            u in -0.045f..-0.025f -> {
                val t = (u + 0.045f) / 0.020f
                sin(t * PI).toFloat() * 0.30f
            }
            u in -0.025f..0.012f -> {
                val t = (u + 0.025f) / 0.037f
                -sin(t * PI).toFloat() * 1.0f
            }
            u in 0.012f..0.035f -> {
                val t = (u - 0.012f) / 0.023f
                sin(t * PI).toFloat() * 0.42f
            }
            u in 0.050f..0.115f -> {
                val t = (u - 0.050f) / 0.065f
                -sin(t * PI).toFloat() * 0.28f
            }
            else -> 0f
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .scrubbableSeekGesture(
                onStart = { frac ->
                    dragging = true
                    dragFrac = frac
                    haptics.tick()
                    onSeekChange(frac)
                },
                onMove = { frac ->
                    dragFrac = frac
                    onSeekChange(frac)
                },
                onEnd = {
                    dragging = false
                    haptics.tick()
                    onSeekFinish()
                },
                onCancel = {
                    dragging = false
                    onSeekFinish()
                }
            )
    ) {
        val w = size.width
        val h = size.height
        if (w <= 4f || h <= 4f) return@Canvas
        val midY = h * 0.56f
        val amp = h * 0.44f
        val steps = 110
        val pulseAnchor = if (isPlaying) sweepCenter else displayFrac

        inactivePath.rewind()
        activePath.rewind()
        for (i in 0..steps) {
            val f = i.toFloat() / steps.toFloat()
            val x = w * f
            val u = f - pulseAnchor
            val spike = if (isPlaying || abs(u) < 0.14f) ecgOffset(u) * amp else 0f
            val y = midY + spike

            if (i == 0) {
                inactivePath.moveTo(x, y)
            } else {
                inactivePath.lineTo(x, y)
            }

            if (f <= displayFrac) {
                if (i == 0) activePath.moveTo(x, y) else activePath.lineTo(x, y)
            }
        }

        drawPath(
            path = inactivePath,
            color = inactiveColor.copy(alpha = 0.60f),
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = activePath,
            color = activeColor.copy(alpha = 0.30f),
            style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = activePath,
            color = activeColor,
            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        val thumbX = w * displayFrac
        val thumbY = midY + (if (isPlaying || abs(displayFrac - pulseAnchor) < 0.14f) ecgOffset(displayFrac - pulseAnchor) * amp else 0f)
        drawCircle(color = thumbColor.copy(alpha = if (dragging) 0.45f else 0.22f), radius = if (dragging) 11.dp.toPx() else 8.dp.toPx(), center = Offset(thumbX, thumbY))
        drawCircle(color = thumbColor, radius = if (dragging) 5.dp.toPx() else 4.dp.toPx(), center = Offset(thumbX, thumbY))
    }
}

/**
 * Live seismograph / audio oscilloscope progress bar matching `video_2026-12-21_04-52-28.mp4`:
 * Jagged dynamic audio waveform trace with feathered edges gliding cleanly while playing!
 */
@Composable
fun OscilloscopeProgressBar(
    songId: Long,
    progress: Float,
    isPlaying: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    thumbColor: Color,
    onSeekChange: (Float) -> Unit,
    onSeekFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberNivakHaptics()
    var dragging by remember { mutableStateOf(false) }
    var dragFrac by remember { mutableFloatStateOf(progress) }
    val phase = rememberLoopingPhase(isPlaying, speedRadPerSec = 5.4f)
    val displayFrac = if (dragging) dragFrac else progress.coerceIn(0f, 1f)
    val seedNoise = remember(songId) {
        val rng = java.util.Random(songId * 41L + 13L)
        FloatArray(68) { rng.nextFloat() * 2f - 1f }
    }
    val fullPath = remember { Path() }
    val playedPath = remember { Path() }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .scrubbableSeekGesture(
                onStart = { frac ->
                    dragging = true
                    dragFrac = frac
                    haptics.tick()
                    onSeekChange(frac)
                },
                onMove = { frac ->
                    dragFrac = frac
                    onSeekChange(frac)
                },
                onEnd = {
                    dragging = false
                    haptics.tick()
                    onSeekFinish()
                },
                onCancel = {
                    dragging = false
                    onSeekFinish()
                }
            )
    ) {
        val w = size.width
        val h = size.height
        if (w <= 4f || h <= 4f) return@Canvas
        val midY = h * 0.5f
        val maxAmp = h * 0.42f
        val n = seedNoise.size
        val step = w / (n - 1).toFloat()

        fullPath.rewind()
        playedPath.rewind()
        for (i in 0 until n) {
            val f = i.toFloat() / (n - 1).toFloat()
            val x = i * step
            val envelope = sin(f * PI).toFloat()
            val waveMod = if (isPlaying) {
                val sharp = sin(phase * 1.4f + i * 0.9f) * 0.55f + sin(phase * 2.3f - i * 1.7f) * 0.45f
                (seedNoise[i] * 0.55f + sharp * 0.65f) * (0.25f + 0.75f * envelope)
            } else {
                seedNoise[i] * 0.22f * envelope
            }
            val y = midY + waveMod * maxAmp
            if (i == 0) fullPath.moveTo(x, y) else fullPath.lineTo(x, y)
            if (f <= displayFrac) {
                if (i == 0) playedPath.moveTo(x, y) else playedPath.lineTo(x, y)
            }
        }

        drawPath(
            path = fullPath,
            brush = Brush.horizontalGradient(
                0.00f to Color.Transparent,
                0.10f to inactiveColor.copy(alpha = 0.65f),
                0.90f to inactiveColor.copy(alpha = 0.65f),
                1.00f to Color.Transparent
            ),
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = playedPath,
            brush = Brush.horizontalGradient(
                0.00f to activeColor.copy(alpha = 0.35f),
                0.12f to activeColor,
                1.00f to activeColor
            ),
            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        val thumbX = (w * displayFrac).coerceIn(2f, (w - 2f).coerceAtLeast(2f))
        drawCircle(color = thumbColor.copy(alpha = if (dragging) 0.42f else 0.20f), radius = if (dragging) 10.dp.toPx() else 7.dp.toPx(), center = Offset(thumbX, midY))
        drawCircle(color = thumbColor, radius = if (dragging) 4.5.dp.toPx() else 3.5.dp.toPx(), center = Offset(thumbX, midY))
    }
}

private class StardustDriftParticle(
    var normX: Float,
    var normY: Float,
    val vx: Float,
    val vy: Float,
    val radiusScale: Float,
    val alpha: Float,
    var phase: Float,
    val twinkleSpeed: Float,
)

private class StardustDrawCache {
    var cachedWidth: Float = -1f
    var cachedAccent: Color = Color.Unspecified
    var cachedSecondary: Color = Color.Unspecified
    var activeBrush: Brush? = null
    var cachedGlowRadius: Float = -1f
    var cachedGlowColor: Color = Color.Unspecified
    var glowBrush: Brush? = null
    var cachedClipHeight: Float = -1f
    var cachedClipWidth: Float = -1f
    val capsulePath: Path = Path()
}

private fun wrapStardustUnit(v: Float): Float = if (v < 0f) 1f else if (v > 1f) 0f else v

/**
 * Capsule seekbar with twinkling drifting stardust particles and glowing tip ported from YumaPlayer (GPL-3.0).
 */
@Composable
fun StardustProgressBar(
    progress: Float,
    isPlaying: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    secondaryColor: Color = Color.Unspecified,
    autoMixWindowFraction: Float = 0f,
    isAutoMixing: Boolean = false,
    onSeekChange: (Float) -> Unit,
    onSeekFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberNivakHaptics()
    val reducedMotion = LocalPrefersReducedMotion.current
    val isStarted = rememberIsAppStarted()
    var dragging by remember { mutableStateOf(false) }
    var dragFrac by remember { mutableFloatStateOf(progress.coerceIn(0f, 1f)) }
    val displayFrac = if (dragging) dragFrac else progress.coerceIn(0f, 1f)
    val blinkAlpha = rememberAutoMixBlinkAlpha(isAutoMixing)

    val trackHeight by animateDpAsState(
        targetValue = if (dragging) 15.dp else 10.dp,
        animationSpec = tween(durationMillis = 220),
        label = "stardust_track_h"
    )

    val particles = remember {
        val rng = Random(42)
        val twoPi = (2.0 * PI).toFloat()
        List(48) {
            StardustDriftParticle(
                normX = rng.nextFloat(),
                normY = rng.nextFloat(),
                vx = (rng.nextFloat() - 0.5f) * 0.08f,
                vy = (rng.nextFloat() - 0.5f) * 0.22f,
                radiusScale = 0.55f + rng.nextFloat() * 0.85f,
                alpha = 0.30f + rng.nextFloat() * 0.65f,
                phase = rng.nextFloat() * twoPi,
                twinkleSpeed = 1.8f + rng.nextFloat() * 2.8f,
            )
        }
    }
    var particleFrame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(isPlaying, reducedMotion, isStarted) {
        if (!isPlaying || reducedMotion || !isStarted) return@LaunchedEffect
        var lastNanos = 0L
        while (isActive) {
            withFrameNanos { nanos ->
                val dt = if (lastNanos == 0L) 0.016f else ((nanos - lastNanos) / 1e9f).coerceAtMost(0.05f)
                lastNanos = nanos
                for (i in particles.indices) {
                    val p = particles[i]
                    p.normX = wrapStardustUnit(p.normX + p.vx * dt)
                    p.normY = wrapStardustUnit(p.normY + p.vy * dt)
                    p.phase += p.twinkleSpeed * dt
                }
                particleFrame++
            }
        }
    }

    val cache = remember { StardustDrawCache() }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp)
            .scrubbableSeekGesture(
                onStart = { frac ->
                    dragging = true
                    dragFrac = frac
                    haptics.tick()
                    onSeekChange(frac)
                },
                onMove = { frac ->
                    dragFrac = frac
                    onSeekChange(frac)
                },
                onEnd = {
                    dragging = false
                    haptics.tick()
                    onSeekFinish()
                },
                onCancel = {
                    dragging = false
                    onSeekFinish()
                }
            )
    ) {
        @Suppress("UNUSED_EXPRESSION")
        particleFrame

        val w = size.width
        val h = size.height
        if (w <= 4f || h <= 4f) return@Canvas
        val trackHeightPx = trackHeight.toPx()
        val top = (h - trackHeightPx) * 0.5f
        val cornerRadius = CornerRadius(trackHeightPx * 0.5f, trackHeightPx * 0.5f)
        val fillWidth = (w * displayFrac).coerceIn(0f, w)

        drawRoundRect(
            color = inactiveColor.copy(alpha = 0.35f),
            topLeft = Offset(0f, top),
            size = Size(w, trackHeightPx),
            cornerRadius = cornerRadius
        )

        val activeWidth = w.coerceAtLeast(1f)
        val hasSecondary = secondaryColor != Color.Unspecified
        val effectiveSecondary = if (hasSecondary) secondaryColor else activeColor
        val activeBrush = if (
            cache.activeBrush != null &&
            cache.cachedWidth == activeWidth &&
            cache.cachedAccent == activeColor &&
            cache.cachedSecondary == effectiveSecondary
        ) {
            cache.activeBrush!!
        } else {
            val brush = if (hasSecondary) {
                val startCol = lerp(effectiveSecondary, Color.Black, 0.14f)
                val midCol = lerp(effectiveSecondary, activeColor, 0.56f)
                val endCol = lerp(activeColor, Color.White, 0.20f)
                Brush.horizontalGradient(
                    colorStops = arrayOf(
                        0f to startCol,
                        0.55f to midCol,
                        1f to endCol
                    ),
                    startX = 0f,
                    endX = activeWidth
                )
            } else {
                val brightExcess = ((activeColor.luminance() - 0.45f) / 0.55f).coerceIn(0f, 1f)
                val startMul = 0.45f - brightExcess * 0.17f
                val midMul = 1f - brightExcess * 0.48f
                val endMul = 1f - brightExcess * 0.42f
                val endColor = lerp(lerp(Color.Black, activeColor, endMul), Color.White, 0.08f * (1f - brightExcess))
                Brush.horizontalGradient(
                    colorStops = arrayOf(
                        0f to lerp(Color.Black, activeColor, startMul),
                        0.60f to lerp(Color.Black, activeColor, midMul),
                        1f to endColor
                    ),
                    startX = 0f,
                    endX = activeWidth
                )
            }
            brush.also {
                cache.cachedWidth = activeWidth
                cache.cachedAccent = activeColor
                cache.cachedSecondary = effectiveSecondary
                cache.activeBrush = it
            }
        }

        val glowRadius = trackHeightPx * 0.72f
        val tipTint = lerp(activeColor, Color.White, 0.52f)
        val glowBrush = if (
            cache.glowBrush != null &&
            cache.cachedGlowRadius == glowRadius &&
            cache.cachedGlowColor == tipTint
        ) {
            cache.glowBrush!!
        } else {
            val dynamicGlow = listOf(tipTint.copy(alpha = 0.55f), activeColor.copy(alpha = 0.22f), Color.Transparent)
            Brush.radialGradient(colors = dynamicGlow, center = Offset.Zero, radius = glowRadius).also {
                cache.cachedGlowRadius = glowRadius
                cache.cachedGlowColor = tipTint
                cache.glowBrush = it
            }
        }

        if (cache.cachedClipHeight != trackHeightPx || cache.cachedClipWidth != w) {
            cache.cachedClipHeight = trackHeightPx
            cache.cachedClipWidth = w
            cache.capsulePath.reset()
            cache.capsulePath.addRoundRect(RoundRect(0f, top, w, top + trackHeightPx, cornerRadius))
        }

        clipPath(cache.capsulePath) {
            if (fillWidth > 0.5f) {
                drawRoundRect(
                    brush = activeBrush,
                    topLeft = Offset(0f, top),
                    size = Size(fillWidth, trackHeightPx),
                    cornerRadius = cornerRadius
                )
                val baseParticleRadius = 1.4.dp.toPx()
                val particleReveal = ((displayFrac - 0.04f) / 0.25f).coerceIn(0f, 1f)
                if (particleReveal > 0f) {
                    val fadePx = trackHeightPx * 1.2f
                    clipRect(left = 0f, top = top, right = fillWidth, bottom = top + trackHeightPx) {
                        for (i in particles.indices) {
                            val p = particles[i]
                            val px = p.normX * w
                            if (px <= 0f || px >= fillWidth) continue
                            val leftFade = (px / fadePx).coerceIn(0f, 1f)
                            val rightFade = ((fillWidth - px) / fadePx).coerceIn(0f, 1f)
                            val yFade = (p.normY / 0.2f).coerceIn(0f, 1f) * ((1f - p.normY) / 0.2f).coerceIn(0f, 1f)
                            val twinkle = 0.45f + 0.55f * (0.5f + 0.5f * sin(p.phase))
                            val a = p.alpha * 0.85f * particleReveal * leftFade * rightFade * yFade * twinkle
                            if (a > 0.01f) {
                                drawCircle(
                                    color = Color.White,
                                    radius = baseParticleRadius * p.radiusScale * (0.85f + 0.25f * twinkle),
                                    center = Offset(px, top + p.normY * trackHeightPx),
                                    alpha = a
                                )
                            }
                        }
                    }
                }
                val tipX = (fillWidth.coerceIn(0f, w) - trackHeightPx * 0.5f).coerceAtLeast(0f)
                val centerY = h * 0.5f
                translate(left = tipX, top = centerY) {
                    drawCircle(brush = glowBrush, radius = glowRadius, center = Offset.Zero)
                    drawCircle(color = Color.White, radius = trackHeightPx * 0.32f, center = Offset.Zero)
                }
            }
        }

        if (autoMixWindowFraction in 0.01f..0.45f) {
            drawAutoMixTriggerMarker(
                w = w,
                cy = h * 0.5f,
                autoMixWindowFraction = autoMixWindowFraction,
                activeColor = activeColor,
                isAutoMixing = isAutoMixing,
                blinkAlpha = blinkAlpha,
                barHeightPx = trackHeightPx
            )
        }
    }
}
