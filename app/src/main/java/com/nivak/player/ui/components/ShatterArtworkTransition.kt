package com.nivak.player.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas as AndroidCanvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.nivak.player.domain.model.MusicChangeTransition
import com.nivak.player.domain.model.Song
import com.nivak.player.ui.theme.NivakMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Unified track artwork transition stage featuring a real GPU-accelerated 3D BitmapShader
 * triangular shatter wave (adapted directly from Obsidian Music's ShatterArtworkTransition.kt).
 *
 * Triggers identically for manual next, manual previous, AutoMix, and automatic track completion.
 */
@Composable
fun TransitioningArtworkStage(
    song: Song,
    transition: MusicChangeTransition,
    direction: Int,
    transitionNonce: Long,
    shape: Shape,
    accentColor: Color,
    cornerRadius: Dp = 24.dp,
    modifier: Modifier = Modifier,
    artworkContent: @Composable (Song) -> Unit
) {
    when (transition) {
        MusicChangeTransition.SHATTER -> {
            ShatterTransitionHost(
                song = song,
                direction = direction,
                transitionNonce = transitionNonce,
                shape = shape,
                cornerRadius = cornerRadius,
                modifier = modifier,
                artworkContent = artworkContent
            )
        }
        MusicChangeTransition.COLOR_LOOSE -> {
            ColorLooseTransitionHost(
                song = song,
                direction = direction,
                transitionNonce = transitionNonce,
                shape = shape,
                modifier = modifier,
                artworkContent = artworkContent
            )
        }
        MusicChangeTransition.APPLE_MUSIC_BLEND -> {
            AppleMusicBlendTransitionHost(
                song = song,
                transitionNonce = transitionNonce,
                shape = shape,
                modifier = modifier,
                artworkContent = artworkContent
            )
        }
        MusicChangeTransition.SLIDE -> {
            val slideEase = remember { CubicBezierEasing(0.24f, 0.0f, 0.14f, 1.0f) }
            AnimatedContent(
                targetState = song,
                contentKey = { it.id },
                transitionSpec = {
                    val dir = if (direction >= 0) 1 else -1
                    (slideInHorizontally(tween(420, easing = slideEase)) { dir * it } + fadeIn(tween(260))) togetherWith
                        (slideOutHorizontally(tween(420, easing = slideEase)) { -dir * (it * 0.45f).toInt() } + fadeOut(tween(280)))
                },
                label = "artwork_slide_classic",
                modifier = modifier.clip(shape)
            ) { current ->
                artworkContent(current)
            }
        }
    }
}

private enum class ShatterDir { RIGHT_TO_LEFT, LEFT_TO_RIGHT }

private object ShatterWaveMath {
    const val MIN_DURATION = 0.8f
    const val MAX_DURATION = 1.2f
    const val MAX_DELAY_PRIMARY = 0.9f
    const val MAX_DELAY_CROSS = 0.125f
    const val STRETCH = 0.145f
    const val TOTAL_DURATION = MAX_DURATION + MAX_DELAY_PRIMARY + MAX_DELAY_CROSS + (STRETCH * MAX_DURATION)
    const val SETTLE_PHASE_FRACTION = 0.96f
    const val CAMERA_Z_FACTOR = 0.65f
    const val WAVE_DURATION_MS = 1850

    fun easeInOutCubic(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return if (x < 0.5f) 4f * x * x * x else {
            val f = -2f * x + 2f
            1f - (f * f * f) * 0.5f
        }
    }

    fun cubicBezier(p0: Float, p1: Float, p2: Float, p3: Float, t: Float): Float {
        val u = 1f - t
        val uu = u * u
        val tt = t * t
        return (uu * u * p0) + (3f * uu * t * p1) + (3f * u * tt * p2) + (tt * t * p3)
    }

    fun mapLinear(x: Float, a1: Float, a2: Float, b1: Float, b2: Float): Float {
        val span = a2 - a1
        if (abs(span) < 1e-6f) return b1
        return b1 + (x - a1) * (b2 - b1) / span
    }

    fun baseTriangleDelay(
        cx: Float,
        cy: Float,
        halfW: Float,
        halfH: Float,
        dir: ShatterDir,
        isIncoming: Boolean
    ): Float {
        val safeW = halfW.coerceAtLeast(1e-3f)
        val safeH = halfH.coerceAtLeast(1e-3f)
        val delayPrimary = when (dir) {
            ShatterDir.RIGHT_TO_LEFT -> mapLinear(cx, +safeW, -safeW, 0f, MAX_DELAY_PRIMARY)
            ShatterDir.LEFT_TO_RIGHT -> mapLinear(cx, -safeW, +safeW, 0f, MAX_DELAY_PRIMARY)
        }.coerceIn(0f, MAX_DELAY_PRIMARY)
        val delayCross = if (isIncoming) {
            mapLinear(abs(cy), 0f, safeH, 0f, MAX_DELAY_CROSS)
        } else {
            mapLinear(abs(cy), 0f, safeH, MAX_DELAY_CROSS, 0f)
        }.coerceIn(0f, MAX_DELAY_CROSS)
        return (delayPrimary + delayCross).coerceAtLeast(0f)
    }
}

private class FastRng(private var state: Int) {
    fun nextFloat(): Float {
        state += 0x6D2B79F5
        var t = state
        t = (t xor (t ushr 15)) * (t or 1)
        t = t xor (t + (t xor (t ushr 7)) * (t or 61))
        val unsigned = (t xor (t ushr 14)).toLong() and 0xFFFFFFFFL
        return unsigned.toFloat() / 4294967296f
    }

    fun range(minVal: Float, maxVal: Float): Float = minVal + (maxVal - minVal) * nextFloat()
    fun spread(span: Float): Float = (nextFloat() - 0.5f) * span
}

private class SlideBuffers {
    companion object {
        const val Z_SLICES = 32
        const val FLAT_SLICE = 16
        const val HALF_SLICES = 16
    }

    var activeCount = 0
    var verts = FloatArray(0)
    var texs = FloatArray(0)
    var sliceOf = IntArray(0)
    val sliceHeads = IntArray(Z_SLICES + 1)
    var nextInSlice = IntArray(0)

    fun ensureCapacity(maxTris: Int) {
        if (sliceOf.size < maxTris) {
            verts = FloatArray(maxTris * 6)
            texs = FloatArray(maxTris * 6)
            sliceOf = IntArray(maxTris)
            nextInSlice = IntArray(maxTris)
        }
    }

    fun resetSlices() {
        for (i in sliceHeads.indices) sliceHeads[i] = -1
    }
}

private class ShatterMeshBuffers {
    companion object {
        const val MAX_TRIS_PER_DRAW = 6_000
    }

    var builtW = -1f
        private set
    var builtH = -1f
        private set
    var builtCornerRadius = -1f
        private set
    private var builtDir: ShatterDir? = null
    private var prevWaveNonce = -1L
    private var prevProgress = 1f
    private var builtCols = -1
    private var builtRows = -1
    private var builtCellW = 0f
    private var builtCellH = 0f
    private var triangleCount = 0

    private val flatClipPath = AndroidPath()
    private var flatPathW = -1f
    private var flatPathH = -1f
    private var flatPathR = -1f

    private var triCx = FloatArray(0)
    private var triCy = FloatArray(0)
    private var localVx = FloatArray(0)
    private var localVy = FloatArray(0)

    private var outDelay0 = FloatArray(0)
    private var outDelay1 = FloatArray(0)
    private var outDelay2 = FloatArray(0)
    private var outDuration = FloatArray(0)
    private var outC0x = FloatArray(0)
    private var outC0y = FloatArray(0)
    private var outC0z = FloatArray(0)
    private var outC1x = FloatArray(0)
    private var outC1y = FloatArray(0)
    private var outC1z = FloatArray(0)
    private var outBaseTex = FloatArray(0)

    private var inDelay0 = FloatArray(0)
    private var inDelay1 = FloatArray(0)
    private var inDelay2 = FloatArray(0)
    private var inDuration = FloatArray(0)
    private var inC0x = FloatArray(0)
    private var inC0y = FloatArray(0)
    private var inC0z = FloatArray(0)
    private var inC1x = FloatArray(0)
    private var inC1y = FloatArray(0)
    private var inC1z = FloatArray(0)
    private var inBaseTex = FloatArray(0)

    val outProj = SlideBuffers()
    val inProj = SlideBuffers()
    private var emitVerts = FloatArray(0)
    private var emitTexs = FloatArray(0)

    fun beginFrame(w: Float, h: Float, dir: ShatterDir, radius: Float, progress: Float, waveNonce: Long): Boolean {
        val newWave = builtDir != dir || prevWaveNonce != waveNonce || progress < prevProgress
        if (newWave) ensureBuilt(w, h, dir, radius)
        val needsProjection = newWave || progress != prevProgress
        prevProgress = progress
        prevWaveNonce = waveNonce
        return needsProjection
    }

    fun updateFlatClipPath(meshW: Float, meshH: Float, r: Float): AndroidPath {
        if (abs(meshW - flatPathW) > 0.25f || abs(meshH - flatPathH) > 0.25f || abs(r - flatPathR) > 0.25f) {
            flatClipPath.rewind()
            flatClipPath.addRoundRect(0f, 0f, meshW, meshH, r, r, AndroidPath.Direction.CW)
            flatPathW = meshW
            flatPathH = meshH
            flatPathR = r
        }
        return flatClipPath
    }

    private fun ensureBuilt(w: Float, h: Float, dir: ShatterDir, radiusPx: Float) {
        val minDim = min(w, h)
        val gridDim = (minDim / 18f).toInt().coerceIn(22, 34)
        val cols = if (w >= h) gridDim else max(14, (gridDim * (w / h)).toInt())
        val rows = if (h >= w) gridDim else max(14, (gridDim * (h / w)).toInt())
        val clampedR = radiusPx.coerceIn(0f, minDim * 0.5f)
        if (abs(w - builtW) < 1f && abs(h - builtH) < 1f && cols == builtCols && rows == builtRows &&
            abs(clampedR - builtCornerRadius) < 1f && dir == builtDir
        ) return

        builtW = w
        builtH = h
        builtCols = cols
        builtRows = rows
        builtCornerRadius = clampedR
        builtDir = dir

        val maxCount = cols * rows * 2
        if (triCx.size < maxCount) {
            triCx = FloatArray(maxCount)
            triCy = FloatArray(maxCount)
            localVx = FloatArray(maxCount * 3)
            localVy = FloatArray(maxCount * 3)

            outDelay0 = FloatArray(maxCount); outDelay1 = FloatArray(maxCount); outDelay2 = FloatArray(maxCount)
            outDuration = FloatArray(maxCount)
            outC0x = FloatArray(maxCount); outC0y = FloatArray(maxCount); outC0z = FloatArray(maxCount)
            outC1x = FloatArray(maxCount); outC1y = FloatArray(maxCount); outC1z = FloatArray(maxCount)
            outBaseTex = FloatArray(maxCount * 6)

            inDelay0 = FloatArray(maxCount); inDelay1 = FloatArray(maxCount); inDelay2 = FloatArray(maxCount)
            inDuration = FloatArray(maxCount)
            inC0x = FloatArray(maxCount); inC0y = FloatArray(maxCount); inC0z = FloatArray(maxCount)
            inC1x = FloatArray(maxCount); inC1y = FloatArray(maxCount); inC1z = FloatArray(maxCount)
            inBaseTex = FloatArray(maxCount * 6)

            outProj.ensureCapacity(maxCount)
            inProj.ensureCapacity(maxCount)
            if (emitVerts.size < MAX_TRIS_PER_DRAW * 6) {
                emitVerts = FloatArray(MAX_TRIS_PER_DRAW * 6)
                emitTexs = FloatArray(MAX_TRIS_PER_DRAW * 6)
            }
        }

        val halfW = w * 0.5f
        val halfH = h * 0.5f
        val cellW = w / cols.toFloat()
        val cellH = h / rows.toFloat()
        builtCellW = cellW
        builtCellH = cellH
        val innerW = (halfW - clampedR).coerceAtLeast(0f)
        val innerH = (halfH - clampedR).coerceAtLeast(0f)

        val outRng = FastRng(0x51A77E11)
        val inRng = FastRng(0x3B9ACA07)

        var triIdx = 0
        for (r in 0 until rows) {
            val y0 = -halfH + r * cellH
            val y1 = y0 + cellH
            for (c in 0 until cols) {
                val x0 = -halfW + c * cellW
                val x1 = x0 + cellW
                triIdx = tryAddTriangle(triIdx, x0, y0, x0, y1, x1, y0, w, h, halfW, halfH, minDim, clampedR, innerW, innerH, dir, outRng, inRng)
                triIdx = tryAddTriangle(triIdx, x0, y1, x1, y1, x1, y0, w, h, halfW, halfH, minDim, clampedR, innerW, innerH, dir, outRng, inRng)
            }
        }
        triangleCount = triIdx
    }

    private fun isOutsideCorner(x: Float, y: Float, innerW: Float, innerH: Float, r: Float): Boolean {
        val ax = abs(x); val ay = abs(y)
        if (ax <= innerW || ay <= innerH) return false
        val dx = (ax - innerW) / r
        val dy = (ay - innerH) / r
        return dx * dx + dy * dy > 1f
    }

    private fun clampCornerX(x: Float, y: Float, innerW: Float, innerH: Float, r: Float): Float {
        val dx = (abs(x) - innerW) / r
        val dy = (abs(y) - innerH) / r
        val dist = hypot(dx, dy).coerceAtLeast(1e-4f)
        return (if (x >= 0f) 1f else -1f) * (innerW + (dx / dist) * r)
    }

    private fun clampCornerY(x: Float, y: Float, innerW: Float, innerH: Float, r: Float): Float {
        val dx = (abs(x) - innerW) / r
        val dy = (abs(y) - innerH) / r
        val dist = hypot(dx, dy).coerceAtLeast(1e-4f)
        return (if (y >= 0f) 1f else -1f) * (innerH + (dy / dist) * r)
    }

    private fun tryAddTriangle(
        idx: Int,
        rawAx: Float, rawAy: Float, rawBx: Float, rawBy: Float, rawCx: Float, rawCy: Float,
        w: Float, h: Float, halfW: Float, halfH: Float, minDim: Float,
        r: Float, innerW: Float, innerH: Float,
        dir: ShatterDir, outRng: FastRng, inRng: FastRng
    ): Int {
        var ax = rawAx; var ay = rawAy; var bx = rawBx; var by = rawBy; var cx = rawCx; var cy = rawCy
        if (r > 1f) {
            val oA = isOutsideCorner(ax, ay, innerW, innerH, r)
            val oB = isOutsideCorner(bx, by, innerW, innerH, r)
            val oC = isOutsideCorner(cx, cy, innerW, innerH, r)
            if (oA && oB && oC) return idx
            if (oA) { val nx = clampCornerX(ax, ay, innerW, innerH, r); val ny = clampCornerY(ax, ay, innerW, innerH, r); ax = nx; ay = ny }
            if (oB) { val nx = clampCornerX(bx, by, innerW, innerH, r); val ny = clampCornerY(bx, by, innerW, innerH, r); bx = nx; by = ny }
            if (oC) { val nx = clampCornerX(cx, cy, innerW, innerH, r); val ny = clampCornerY(cx, cy, innerW, innerH, r); cx = nx; cy = ny }
        }
        val centX = (ax + bx + cx) / 3f
        val centY = (ay + by + cy) / 3f
        triCx[idx] = centX
        triCy[idx] = centY

        val vBase = idx * 3
        localVx[vBase] = ax - centX; localVy[vBase] = ay - centY
        localVx[vBase + 1] = bx - centX; localVy[vBase + 1] = by - centY
        localVx[vBase + 2] = cx - centX; localVy[vBase + 2] = cy - centY

        val tBase = idx * 6
        outBaseTex[tBase] = ax + halfW; outBaseTex[tBase + 1] = ay + halfH
        outBaseTex[tBase + 2] = bx + halfW; outBaseTex[tBase + 3] = by + halfH
        outBaseTex[tBase + 4] = cx + halfW; outBaseTex[tBase + 5] = cy + halfH
        System.arraycopy(outBaseTex, tBase, inBaseTex, tBase, 6)

        val zAmp = 0.22f * max(w, h)
        val sy = if (centY >= 0f) 1f else -1f
        val xSignDir = if (dir == ShatterDir.LEFT_TO_RIGHT) 1f else -1f

        val outDur = outRng.range(ShatterWaveMath.MIN_DURATION, ShatterWaveMath.MAX_DURATION)
        val outBase = ShatterWaveMath.baseTriangleDelay(centX, centY, halfW, halfH, dir, isIncoming = false)
        outDuration[idx] = outDur
        outDelay0[idx] = outBase + outRng.nextFloat() * ShatterWaveMath.STRETCH * outDur
        outDelay1[idx] = outBase + outRng.nextFloat() * ShatterWaveMath.STRETCH * outDur
        outDelay2[idx] = outBase + outRng.nextFloat() * ShatterWaveMath.STRETCH * outDur
        outC0x[idx] = xSignDir * outRng.range(0.1f, 0.3f) * 0.50f * w
        outC0y[idx] = sy * outRng.range(0.1f, 0.3f) * 1.15f * minDim
        outC0z[idx] = outRng.spread(zAmp)
        outC1x[idx] = xSignDir * outRng.range(0.3f, 0.6f) * 0.50f * w
        outC1y[idx] = -sy * outRng.range(0.3f, 0.6f) * 1.15f * minDim
        outC1z[idx] = outRng.spread(zAmp)

        val inDur = inRng.range(ShatterWaveMath.MIN_DURATION, ShatterWaveMath.MAX_DURATION)
        val inBase = ShatterWaveMath.baseTriangleDelay(centX, centY, halfW, halfH, dir, isIncoming = true)
        inDuration[idx] = inDur
        inDelay0[idx] = inBase + inRng.nextFloat() * ShatterWaveMath.STRETCH * inDur
        inDelay1[idx] = inBase + inRng.nextFloat() * ShatterWaveMath.STRETCH * inDur
        inDelay2[idx] = inBase + inRng.nextFloat() * ShatterWaveMath.STRETCH * inDur
        inC0x[idx] = -xSignDir * inRng.range(0.1f, 0.3f) * 0.50f * w
        inC0y[idx] = -sy * inRng.range(0.1f, 0.3f) * 1.15f * minDim
        inC0z[idx] = -inRng.spread(zAmp)
        inC1x[idx] = -xSignDir * inRng.range(0.3f, 0.6f) * 0.50f * w
        inC1y[idx] = sy * inRng.range(0.3f, 0.6f) * 1.15f * minDim
        inC1z[idx] = -inRng.spread(zAmp)
        return idx + 1
    }

    fun projectSlide(isIncoming: Boolean, uTime: Float, halfW: Float, halfH: Float, camZ: Float, zRange: Float): Int {
        val target = if (isIncoming) inProj else outProj
        target.resetSlices()
        val d0Arr = if (isIncoming) inDelay0 else outDelay0
        val d1Arr = if (isIncoming) inDelay1 else outDelay1
        val d2Arr = if (isIncoming) inDelay2 else outDelay2
        val durArr = if (isIncoming) inDuration else outDuration
        val c0xArr = if (isIncoming) inC0x else outC0x
        val c0yArr = if (isIncoming) inC0y else outC0y
        val c0zArr = if (isIncoming) inC0z else outC0z
        val c1xArr = if (isIncoming) inC1x else outC1x
        val c1yArr = if (isIncoming) inC1y else outC1y
        val c1zArr = if (isIncoming) inC1z else outC1z
        val texSrc = if (isIncoming) inBaseTex else outBaseTex
        val projVerts = target.verts
        val projTexs = target.texs
        val projSlice = target.sliceOf
        val sliceHeads = target.sliceHeads
        val nextInSlice = target.nextInSlice
        val safeZRange = zRange.coerceAtLeast(1f)
        val minPerspZ = camZ * 0.25f

        var activeCount = 0
        for (i in 0 until triangleCount) {
            val dur = durArr[i]
            val td0 = d0Arr[i]; val td1 = d1Arr[i]; val td2 = d2Arr[i]
            val minD = min(td0, min(td1, td2))
            val maxD = max(td0, max(td1, td2))
            if (uTime <= minD && isIncoming) continue
            if (uTime >= maxD + dur && !isIncoming) continue

            if (uTime <= minD || uTime >= maxD + dur) {
                val outV = activeCount * 6
                System.arraycopy(texSrc, i * 6, projVerts, outV, 6)
                System.arraycopy(texSrc, i * 6, projTexs, outV, 6)
                val slice = SlideBuffers.FLAT_SLICE
                projSlice[activeCount] = slice
                nextInSlice[activeCount] = sliceHeads[slice]
                sliceHeads[slice] = activeCount
                activeCount++
                continue
            }

            val tp0 = ShatterWaveMath.easeInOutCubic((uTime - td0).coerceIn(0f, dur) / dur)
            val tp1 = ShatterWaveMath.easeInOutCubic((uTime - td1).coerceIn(0f, dur) / dur)
            val tp2 = ShatterWaveMath.easeInOutCubic((uTime - td2).coerceIn(0f, dur) / dur)
            val sc0 = if (isIncoming) tp0 else 1f - tp0
            val sc1 = if (isIncoming) tp1 else 1f - tp1
            val sc2 = if (isIncoming) tp2 else 1f - tp2
            if (sc0 + sc1 + sc2 <= 0.005f) continue

            val cx0 = triCx[i]; val cy0 = triCy[i]
            val p1x = cx0 + c0xArr[i]; val p1y = cy0 + c0yArr[i]; val p1z = c0zArr[i]
            val p2x = cx0 + c1xArr[i]; val p2y = cy0 + c1yArr[i]; val p2z = c1zArr[i]
            val vBase = i * 3
            val outV = activeCount * 6

            val bx0 = ShatterWaveMath.cubicBezier(cx0, p1x, p2x, cx0, tp0)
            val by0 = ShatterWaveMath.cubicBezier(cy0, p1y, p2y, cy0, tp0)
            val bz0 = ShatterWaveMath.cubicBezier(0f, p1z, p2z, 0f, tp0)
            val ps0 = camZ / (camZ - bz0).coerceAtLeast(minPerspZ)
            projVerts[outV] = halfW + (bx0 + localVx[vBase] * sc0) * ps0
            projVerts[outV + 1] = halfH + (by0 + localVy[vBase] * sc0) * ps0

            val bx1 = ShatterWaveMath.cubicBezier(cx0, p1x, p2x, cx0, tp1)
            val by1 = ShatterWaveMath.cubicBezier(cy0, p1y, p2y, cy0, tp1)
            val bz1 = ShatterWaveMath.cubicBezier(0f, p1z, p2z, 0f, tp1)
            val ps1 = camZ / (camZ - bz1).coerceAtLeast(minPerspZ)
            projVerts[outV + 2] = halfW + (bx1 + localVx[vBase + 1] * sc1) * ps1
            projVerts[outV + 3] = halfH + (by1 + localVy[vBase + 1] * sc1) * ps1

            val bx2 = ShatterWaveMath.cubicBezier(cx0, p1x, p2x, cx0, tp2)
            val by2 = ShatterWaveMath.cubicBezier(cy0, p1y, p2y, cy0, tp2)
            val bz2 = ShatterWaveMath.cubicBezier(0f, p1z, p2z, 0f, tp2)
            val ps2 = camZ / (camZ - bz2).coerceAtLeast(minPerspZ)
            projVerts[outV + 4] = halfW + (bx2 + localVx[vBase + 2] * sc2) * ps2
            projVerts[outV + 5] = halfH + (by2 + localVy[vBase + 2] * sc2) * ps2

            System.arraycopy(texSrc, i * 6, projTexs, outV, 6)

            val zMean = (bz0 + bz1 + bz2) / 3f
            val slice = if (zMean < 0f) {
                val n = ((zMean + safeZRange) / safeZRange).coerceIn(0f, 0.999f)
                (n * SlideBuffers.HALF_SLICES).toInt().coerceIn(0, SlideBuffers.HALF_SLICES - 1)
            } else {
                val n = (zMean / safeZRange).coerceIn(0f, 0.999f)
                (SlideBuffers.FLAT_SLICE + 1) + (n * SlideBuffers.HALF_SLICES).toInt().coerceIn(0, SlideBuffers.HALF_SLICES - 1)
            }
            projSlice[activeCount] = slice
            nextInSlice[activeCount] = sliceHeads[slice]
            sliceHeads[slice] = activeCount
            activeCount++
        }
        target.activeCount = activeCount
        return activeCount
    }

    fun drawSlice(canvas: AndroidCanvas, slide: SlideBuffers, slice: Int, paint: AndroidPaint) {
        var idx = slide.sliceHeads[slice]
        if (idx == -1) return
        val srcV = slide.verts
        val srcT = slide.texs
        val next = slide.nextInSlice
        while (idx != -1) {
            var tris = 0
            while (idx != -1 && tris < MAX_TRIS_PER_DRAW) {
                val s = idx * 6
                val d = tris * 6
                System.arraycopy(srcV, s, emitVerts, d, 6)
                System.arraycopy(srcT, s, emitTexs, d, 6)
                tris++
                idx = next[idx]
            }
            if (tris > 0) {
                runCatching {
                    canvas.drawVertices(
                        AndroidCanvas.VertexMode.TRIANGLES,
                        tris * 6,
                        emitVerts, 0,
                        emitTexs, 0,
                        null, 0,
                        null, 0, 0,
                        paint
                    )
                }
            }
        }
    }
}

private fun updateCropMatrix(m: Matrix, bmpW: Int, bmpH: Int, viewW: Float, viewH: Float) {
    val sw = bmpW.coerceAtLeast(1).toFloat()
    val sh = bmpH.coerceAtLeast(1).toFloat()
    val scale = max(viewW / sw, viewH / sh)
    val dw = sw * scale
    val dh = sh * scale
    m.reset()
    m.setScale(scale, scale)
    m.postTranslate((viewW - dw) * 0.5f, (viewH - dh) * 0.5f)
}

private fun createFallbackArtworkBitmap(seed: String): Bitmap {
    val colors = fallbackGradientColors(seed)
    val bmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(bmp)
    val p = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, 256f, 256f,
            colors.first().toArgb(),
            colors.last().toArgb(),
            Shader.TileMode.CLAMP
        )
    }
    c.drawRect(0f, 0f, 256f, 256f, p)
    return bmp
}

private suspend fun loadShatterBitmap(context: Context, song: Song): Bitmap = withContext(Dispatchers.IO) {
    val uri = song.artworkUri
    if (!uri.isNullOrBlank()) {
        val loaded = runCatching {
            val req = ImageRequest.Builder(context)
                .data(uri)
                .allowHardware(false)
                .size(512)
                .build()
            val res = context.imageLoader.execute(req) as? SuccessResult ?: return@runCatching null
            val d = res.drawable
            if (d is BitmapDrawable) d.bitmap?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }
            else if (d.intrinsicWidth > 0 && d.intrinsicHeight > 0) d.toBitmap()
            else null
        }.getOrNull()
        if (loaded != null) return@withContext loaded
    }
    createFallbackArtworkBitmap("${song.title}-${song.artist}")
}

@Composable
private fun ShatterTransitionHost(
    song: Song,
    direction: Int,
    transitionNonce: Long,
    shape: Shape,
    cornerRadius: Dp,
    modifier: Modifier = Modifier,
    artworkContent: @Composable (Song) -> Unit
) {
    val context = LocalContext.current
    val radiusPx = with(LocalDensity.current) { cornerRadius.toPx() }

    val buffers = remember { ShatterMeshBuffers() }
    val paint = remember { AndroidPaint() }
    val matA = remember { Matrix() }
    val matB = remember { Matrix() }
    val progress = remember { Animatable(1f) }

    var settledSong by remember { mutableStateOf(song) }
    var activeSongId by remember { mutableStateOf(song.id) }
    var isTransitionActive by remember { mutableStateOf(false) }
    var currentBmp by remember { mutableStateOf<Bitmap?>(null) }
    var outgoingBmp by remember { mutableStateOf<Bitmap?>(null) }
    var outShader by remember { mutableStateOf<BitmapShader?>(null) }
    var inShader by remember { mutableStateOf<BitmapShader?>(null) }
    var activeNonce by remember { mutableStateOf(transitionNonce) }
    var activeDir by remember { mutableStateOf(if (direction >= 0) ShatterDir.RIGHT_TO_LEFT else ShatterDir.LEFT_TO_RIGHT) }
    val waveEase = remember { CubicBezierEasing(0.30f, 0.0f, 0.18f, 1.0f) }

    LaunchedEffect(song.id, transitionNonce) {
        if (activeSongId == song.id && currentBmp != null) {
            settledSong = song
            return@LaunchedEffect
        }
        val nextBmp = loadShatterBitmap(context, song)
        val prev = currentBmp
        if (prev == null) {
            currentBmp = nextBmp
            activeSongId = song.id
            settledSong = song
            isTransitionActive = false
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        outgoingBmp = prev
        currentBmp = nextBmp
        activeSongId = song.id
        activeNonce = transitionNonce
        activeDir = if (direction >= 0) ShatterDir.RIGHT_TO_LEFT else ShatterDir.LEFT_TO_RIGHT
        outShader = runCatching { BitmapShader(prev, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }.getOrNull()
        inShader = runCatching { BitmapShader(nextBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }.getOrNull()
        progress.snapTo(0f)
        isTransitionActive = true
        progress.animateTo(1f, tween(durationMillis = ShatterWaveMath.WAVE_DURATION_MS, easing = waveEase))
        // Keep the finished Canvas frame visible while artworkContent commits cleanly underneath,
        // avoiding any B -> A -> B reversion or Coil crossfade flash.
        settledSong = song
        withFrameNanos {}
        withFrameNanos {}
        isTransitionActive = false
        outgoingBmp = null
        outShader = null
        inShader = null
    }

    val p = progress.value
    val isShattering = isTransitionActive && outgoingBmp != null && currentBmp != null && outShader != null && inShader != null
    val showUnderlay = !isShattering || p >= 0.975f

    Box(modifier = modifier) {
        // Keep incoming artwork mounted underneath while transitioning so Coil finishes decoding
        // long before the final frame — ZERO flash/glitch on handoff!
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .graphicsLayer { alpha = if (showUnderlay) 1f else 0f }
        ) {
            artworkContent(if (isShattering) song else settledSong)
        }
        if (isShattering) {
            val outB = outgoingBmp
            val inB = currentBmp
            val outS = outShader
            val inS = inShader
            if (outB != null && inB != null && outS != null && inS != null) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    runCatching {
                        drawShatterWave(
                            w = size.width,
                            h = size.height,
                            progress = p,
                            dir = activeDir,
                            outBmp = outB,
                            inBmp = inB,
                            outShader = outS,
                            inShader = inS,
                            matA = matA,
                            matB = matB,
                            paint = paint,
                            buffers = buffers,
                            cornerRadiusPx = radiusPx,
                            waveNonce = activeNonce
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawShatterWave(
    w: Float,
    h: Float,
    progress: Float,
    dir: ShatterDir,
    outBmp: Bitmap,
    inBmp: Bitmap,
    outShader: BitmapShader,
    inShader: BitmapShader,
    matA: Matrix,
    matB: Matrix,
    paint: AndroidPaint,
    buffers: ShatterMeshBuffers,
    cornerRadiusPx: Float,
    waveNonce: Long
) {
    if (w <= 1f || h <= 1f || outBmp.isRecycled || inBmp.isRecycled) return
    val effR = cornerRadiusPx.coerceIn(0f, min(w, h) * 0.5f)
    val needsProj = buffers.beginFrame(w, h, dir, effR, progress, waveNonce)
    val meshW = buffers.builtW
    val meshH = buffers.builtH
    val waveP = (progress / ShatterWaveMath.SETTLE_PHASE_FRACTION).coerceIn(0f, 1f)
    val uTime = waveP * ShatterWaveMath.TOTAL_DURATION
    val maxDim = max(meshW, meshH)
    val camZ = maxDim * ShatterWaveMath.CAMERA_Z_FACTOR
    val zRange = 0.22f * maxDim

    updateCropMatrix(matA, outBmp.width, outBmp.height, w, h)
    matA.postScale(meshW / w, meshH / h)
    outShader.setLocalMatrix(matA)

    updateCropMatrix(matB, inBmp.width, inBmp.height, w, h)
    matB.postScale(meshW / w, meshH / h)
    inShader.setLocalMatrix(matB)

    if (needsProj) {
        buffers.projectSlide(false, uTime, meshW * 0.5f, meshH * 0.5f, camZ, zRange)
        buffers.projectSlide(true, uTime, meshW * 0.5f, meshH * 0.5f, camZ, zRange)
    }

    val flatClip = if (effR > 0.5f) buffers.updateFlatClipPath(meshW, meshH, effR * (meshW / w)) else null
    val native = drawContext.canvas.nativeCanvas
    val save = native.save()
    paint.isAntiAlias = false
    paint.alpha = 255
    try {
        native.scale(w / meshW, h / meshH)
        for (slice in 0..SlideBuffers.Z_SLICES) {
            val clipFlat = slice == SlideBuffers.FLAT_SLICE && flatClip != null &&
                (buffers.outProj.sliceHeads[slice] != -1 || buffers.inProj.sliceHeads[slice] != -1)
            val sSave = if (clipFlat && flatClip != null) native.save().also { native.clipPath(flatClip) } else -1
            try {
                if (slice == SlideBuffers.FLAT_SLICE || (slice and 1) == 0) {
                    paint.shader = outShader
                    buffers.drawSlice(native, buffers.outProj, slice, paint)
                    paint.shader = inShader
                    buffers.drawSlice(native, buffers.inProj, slice, paint)
                } else {
                    paint.shader = inShader
                    buffers.drawSlice(native, buffers.inProj, slice, paint)
                    paint.shader = outShader
                    buffers.drawSlice(native, buffers.outProj, slice, paint)
                }
            } finally {
                if (sSave >= 0) native.restoreToCount(sSave)
            }
        }
    } finally {
        paint.shader = null
        native.restoreToCount(save)
    }
}

// ── COLOR LOOSE (Exact Obsidian Music 4-Stage GPU Graphite Pencil & Watercolor Wave) ───────

private object ColorLooseTimeline {
    const val MASTER_DURATION_MS = 2500
    const val STAGE1_END_MS = 680f      // Outgoing vivid color -> Outgoing graphite pencil
    const val STAGE2_END_MS = 1480f     // Outgoing pencil sweeps directly into Incoming pencil (ZERO blank gap!)
    const val STAGE4_HOLD_END_MS = 1660f // Crisp incoming pencil hold -> Stage 4 watercolor bloom
}

private val ColorLooseSweepEase = CubicBezierEasing(0.28f, 0.0f, 0.18f, 1.0f)

private const val CINEMATIC_PENCIL_WAVE_AGSL = """
uniform shader uArt;
uniform float2 uSize;
uniform float uProgress;
uniform float uMode;
uniform float uDir;
uniform float uBand;
uniform float uGlow;

float lumOf(half3 c) {
    return dot(float3(c), float3(0.299, 0.587, 0.114));
}

half4 main(float2 fragCoord) {
    float u = clamp(fragCoord.x / max(uSize.x, 1.0), 0.0, 1.0);
    float v = clamp(fragCoord.y / max(uSize.y, 1.0), 0.0, 1.0);
    float axis = (uDir > 0.0) ? u : (1.0 - u);

    float band = max(uBand, 0.04);
    float vCentered = v - 0.5;
    float diag = vCentered * 0.16;
    float bow = (vCentered * vCentered) * 0.44;
    float silk = sin(v * 7.2 + uProgress * 6.0) * 0.030
               + sin(v * 17.0 - uProgress * 8.5) * 0.012
               + cos(axis * 9.0 + v * 11.0) * 0.012;
    float frontPos = clamp(axis + diag + bow + silk, 0.0, 1.24);
    float mWave = smoothstep(0.0, 1.0, (uProgress * (1.28 + band) - frontPos) / band);
    float zWave = clamp(sin(mWave * 3.14159265), 0.0, 1.0);

    float refractAmt = (uMode < 2.5) ? (zWave * zWave) : 0.0;
    float2 refractDelta = float2(
        -uDir * refractAmt * 13.0,
        cos(v * 12.0 + uProgress * 6.0) * refractAmt * 5.5
    );
    float2 sampleCoord = fragCoord + refractDelta;

    half4 center = uArt.eval(sampleCoord);
    half4 rawCenter = uArt.eval(fragCoord);

    float splitPx = refractAmt * 4.2;
    half rSplit = uArt.eval(sampleCoord + float2(uDir * splitPx, 0.0)).r;
    half bSplit = uArt.eval(sampleCoord - float2(uDir * splitPx, 0.0)).b;
    half4 lensCenter = half4(
        mix(center.r, rSplit, half(refractAmt * 0.65)),
        center.g,
        mix(center.b, bSplit, half(refractAmt * 0.65)),
        center.a
    );

    float l0 = lumOf(center.rgb);

    float r1 = 1.4;
    float r3 = 7.5;
    float d2 = 2.7;
    float d3 = 5.3;

    half3 cN1  = uArt.eval(sampleCoord + float2( 0.0, -r1)).rgb;
    half3 cS1  = uArt.eval(sampleCoord + float2( 0.0,  r1)).rgb;
    half3 cW1  = uArt.eval(sampleCoord + float2(-r1,  0.0)).rgb;
    half3 cE1  = uArt.eval(sampleCoord + float2( r1,  0.0)).rgb;

    half3 cNW2 = uArt.eval(sampleCoord + float2(-d2, -d2)).rgb;
    half3 cNE2 = uArt.eval(sampleCoord + float2( d2, -d2)).rgb;
    half3 cSW2 = uArt.eval(sampleCoord + float2(-d2,  d2)).rgb;
    half3 cSE2 = uArt.eval(sampleCoord + float2( d2,  d2)).rgb;

    half3 cN3  = uArt.eval(sampleCoord + float2( 0.0, -r3)).rgb;
    half3 cS3  = uArt.eval(sampleCoord + float2( 0.0,  r3)).rgb;
    half3 cW3  = uArt.eval(sampleCoord + float2(-r3,  0.0)).rgb;
    half3 cE3  = uArt.eval(sampleCoord + float2( r3,  0.0)).rgb;
    half3 cNW3 = uArt.eval(sampleCoord + float2(-d3, -d3)).rgb;
    half3 cNE3 = uArt.eval(sampleCoord + float2( d3, -d3)).rgb;
    half3 cSW3 = uArt.eval(sampleCoord + float2(-d3,  d3)).rgb;
    half3 cSE3 = uArt.eval(sampleCoord + float2( d3,  d3)).rgb;

    float blurWide = (
        l0 + lumOf(cN1) + lumOf(cS1) + lumOf(cW1) + lumOf(cE1) +
        lumOf(cNW2) + lumOf(cNE2) + lumOf(cSW2) + lumOf(cSE2) +
        lumOf(cN3) + lumOf(cS3) + lumOf(cW3) + lumOf(cE3) +
        lumOf(cNW3) + lumOf(cNE3) + lumOf(cSW3) + lumOf(cSE3)
    ) / 17.0;

    float dRaw = clamp(l0 / max(blurWide + 0.03, 0.03), 0.0, 1.25) * 0.96;
    float dodgeTone = clamp(dRaw * dRaw * (1.28 - 0.28 * dRaw), 0.0, 1.0);

    half3 gxFine = cE1 - cW1;
    half3 gyFine = cS1 - cN1;
    float edgeFine = max(
        length(float2(gxFine.r, gyFine.r)),
        max(length(float2(gxFine.g, gyFine.g)), length(float2(gxFine.b, gyFine.b)))
    );

    half3 gxBroad = (cNE2 + cSE2 - cNW2 - cSW2) * 0.7 + (cE3 - cW3) * 0.5;
    half3 gyBroad = (cSW2 + cSE2 - cNW2 - cNE2) * 0.7 + (cS3 - cN3) * 0.5;
    float edgeBroad = max(
        length(float2(gxBroad.r, gyBroad.r)),
        max(length(float2(gxBroad.g, gyBroad.g)), length(float2(gxBroad.b, gyBroad.b)))
    );

    float strokeWeight = clamp((edgeFine - 0.035) * 1.65 + (edgeBroad - 0.09) * 0.95, 0.0, 0.94);

    float shadowAmt = 1.0 - smoothstep(0.06, 0.54, l0);
    float deepShadow = 1.0 - smoothstep(0.02, 0.28, l0);
    float hatch1 = 0.5 + 0.5 * sin((fragCoord.x + fragCoord.y) * 0.88 + sin(fragCoord.x * 0.055) * 1.15);
    float hatch2 = 0.5 + 0.5 * sin((fragCoord.x - fragCoord.y) * 0.96 + cos(fragCoord.y * 0.055) * 1.15);

    float hatchStroke = shadowAmt * (1.0 - smoothstep(0.18, 0.68, hatch1)) * 0.28
                      + deepShadow * (1.0 - smoothstep(0.22, 0.72, hatch2)) * 0.25;

    float graphite = clamp(1.0 - dodgeTone * (1.0 - strokeWeight) + hatchStroke, 0.0, 0.95);
    float val = clamp(1.0 - graphite, 0.04, 0.98);
    float paperGrain = (sin(fragCoord.x * 1.37 + fragCoord.y * 0.91) * cos(fragCoord.x * 0.53 - fragCoord.y * 1.61)) * 0.020;
    half3 paperRgb = clamp(half3(0.958, 0.953, 0.934) + half3(half(paperGrain)), half3(0.0), half3(1.0));
    half3 leadRgb = half3(0.092, 0.102, 0.132);
    half4 pencilPx = half4(mix(leadRgb, paperRgb, half(val)) * center.a, center.a);

    if (uMode > 2.5) {
        float p = clamp(uProgress, 0.0, 1.0);
        float originX = (uDir > 0.0) ? 0.20 : 0.80;
        float radDist = length(float2(u - originX, (v - 0.46) * 0.86));
        float skLum = clamp(dot(pencilPx.rgb, half3(0.299, 0.587, 0.114)), 0.0, 1.0);
        float micro = sin(u * 19.0 + cos(v * 17.0) * 1.5) * 0.026;

        float threshold = clamp(radDist * 0.55 + skLum * 0.24 + micro, 0.0, 0.86);
        float startP = threshold * (1.0 - p);
        float f = clamp(smoothstep(startP, startP + 0.28, p) * 0.74 + smoothstep(0.0, 1.0, p) * 0.26, 0.0, 1.0);

        float rim = sin(clamp(f, 0.0, 1.0) * 3.14159265);
        float bloomSheen = (rim * rim * rim) * 0.20 * (1.0 - smoothstep(0.84, 1.0, p));

        half4 mixed = mix(pencilPx, rawCenter, half(f));
        mixed.rgb = clamp(mixed.rgb + half3(1.0, 0.96, 0.90) * half(bloomSheen * rawCenter.a), half3(0.0), half3(rawCenter.a));
        return mixed;
    }

    half4 fromPx;
    half4 toPx;
    if (uMode < 0.5) {
        fromPx = lensCenter;
        toPx = pencilPx;
    } else if (uMode < 1.5) {
        fromPx = pencilPx;
        toPx = half4(0.0);
    } else {
        fromPx = half4(0.0);
        toPx = pencilPx;
    }

    half4 outPx = mix(fromPx, toPx, half(mWave));
    float alphaOut = outPx.a;

    float gCore = (zWave * zWave * zWave) * uGlow * smoothstep(0.03, 0.38, alphaOut);
    float gTrail = (zWave * zWave) * uGlow * 0.50 * smoothstep(0.03, 0.38, alphaOut);
    half3 prismGlow = half3(1.0, 0.98, 0.94) * half(gCore * alphaOut)
                    + half3(0.72, 0.90, 1.0) * half(gTrail * alphaOut * 0.45);
    outPx.rgb = clamp(outPx.rgb + prismGlow, half3(0.0), half3(alphaOut));
    return outPx;
}
"""

private fun colorLoosePhase(ms: Float, start: Float, end: Float): Float {
    val span = (end - start).coerceAtLeast(1f)
    return ((ms - start) / span).coerceIn(0f, 1f)
}

private fun updateCropZoomMatrix(
    m: Matrix,
    bmpW: Int,
    bmpH: Int,
    viewW: Float,
    viewH: Float,
    scaleMul: Float,
    offsetX: Float
) {
    val sw = bmpW.coerceAtLeast(1).toFloat()
    val sh = bmpH.coerceAtLeast(1).toFloat()
    val base = max(viewW / sw, viewH / sh) * scaleMul
    val dw = sw * base
    val dh = sh * base
    m.reset()
    m.setScale(base, base)
    m.postTranslate((viewW - dw) * 0.5f + offsetX, (viewH - dh) * 0.5f)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object ColorLooseApi33 {
    private var cachedShader: Shader? = null

    fun obtainShader(): Shader? =
        cachedShader ?: runCatching<Shader> { android.graphics.RuntimeShader(CINEMATIC_PENCIL_WAVE_AGSL) }
            .getOrNull()
            ?.also { cachedShader = it }

    fun drawWave(
        native: AndroidCanvas,
        w: Float,
        h: Float,
        ms: Float,
        dirSign: Float,
        outColB: Bitmap,
        inColB: Bitmap,
        outColorShader: BitmapShader,
        inColorShader: BitmapShader,
        matrixA: Matrix,
        shader: Shader,
        paint: AndroidPaint
    ): Boolean {
        val rt = shader as? android.graphics.RuntimeShader ?: return false
        return runCatching {
            when {
                ms < ColorLooseTimeline.STAGE1_END_MS -> {
                    val p = ColorLooseSweepEase.transform(colorLoosePhase(ms, 0f, ColorLooseTimeline.STAGE1_END_MS))
                    val outScale = 1.0f + 0.032f * p
                    updateCropZoomMatrix(matrixA, outColB.width, outColB.height, w, h, outScale, -dirSign * w * 0.012f * p)
                    outColorShader.setLocalMatrix(matrixA)
                    rt.setInputShader("uArt", outColorShader)
                    rt.setFloatUniform("uSize", w, h)
                    rt.setFloatUniform("uProgress", p)
                    rt.setFloatUniform("uMode", 0f)
                    rt.setFloatUniform("uDir", dirSign)
                    rt.setFloatUniform("uBand", 0.22f)
                    rt.setFloatUniform("uGlow", 0.26f)
                    paint.shader = shader
                    paint.alpha = 255
                    native.drawRect(0f, 0f, w, h, paint)
                }
                ms < ColorLooseTimeline.STAGE2_END_MS -> {
                    // Direct sketch-to-sketch sculpted wave (ZERO transparent empty box or shadow artifact!)
                    val p = ColorLooseSweepEase.transform(colorLoosePhase(ms, ColorLooseTimeline.STAGE1_END_MS, ColorLooseTimeline.STAGE2_END_MS))
                    val inScale = 1.030f - 0.020f * p
                    // 1. Base layer: crisp full incoming graphite pencil drawing
                    updateCropZoomMatrix(matrixA, inColB.width, inColB.height, w, h, inScale, dirSign * w * 0.010f * (1f - p))
                    inColorShader.setLocalMatrix(matrixA)
                    rt.setInputShader("uArt", inColorShader)
                    rt.setFloatUniform("uSize", w, h)
                    rt.setFloatUniform("uProgress", 1f)
                    rt.setFloatUniform("uMode", 0f)
                    rt.setFloatUniform("uDir", dirSign)
                    rt.setFloatUniform("uBand", 0.22f)
                    rt.setFloatUniform("uGlow", 0f)
                    paint.shader = shader
                    paint.alpha = 255
                    native.drawRect(0f, 0f, w, h, paint)

                    // 2. Top layer: outgoing graphite pencil sweeps cleanly away revealing incoming underneath!
                    updateCropZoomMatrix(matrixA, outColB.width, outColB.height, w, h, 1.032f, -dirSign * w * 0.012f)
                    outColorShader.setLocalMatrix(matrixA)
                    rt.setInputShader("uArt", outColorShader)
                    rt.setFloatUniform("uSize", w, h)
                    rt.setFloatUniform("uProgress", p)
                    rt.setFloatUniform("uMode", 1f)
                    rt.setFloatUniform("uDir", dirSign)
                    rt.setFloatUniform("uBand", 0.22f)
                    rt.setFloatUniform("uGlow", 0.26f)
                    paint.shader = shader
                    paint.alpha = 255
                    native.drawRect(0f, 0f, w, h, paint)
                }
                ms < ColorLooseTimeline.STAGE4_HOLD_END_MS -> {
                    // Brief crisp incoming graphite pencil hold before color blooms back in
                    updateCropZoomMatrix(matrixA, inColB.width, inColB.height, w, h, 1.010f, 0f)
                    inColorShader.setLocalMatrix(matrixA)
                    rt.setInputShader("uArt", inColorShader)
                    rt.setFloatUniform("uSize", w, h)
                    rt.setFloatUniform("uProgress", 1f)
                    rt.setFloatUniform("uMode", 0f)
                    rt.setFloatUniform("uDir", dirSign)
                    rt.setFloatUniform("uBand", 0.22f)
                    rt.setFloatUniform("uGlow", 0f)
                    paint.shader = shader
                    paint.alpha = 255
                    native.drawRect(0f, 0f, w, h, paint)
                }
                else -> {
                    val p = FastOutSlowInEasing.transform(colorLoosePhase(ms, ColorLooseTimeline.STAGE4_HOLD_END_MS, ColorLooseTimeline.MASTER_DURATION_MS.toFloat()))
                    val settleP = colorLoosePhase(ms, ColorLooseTimeline.STAGE4_HOLD_END_MS, ColorLooseTimeline.MASTER_DURATION_MS - 80f)
                    val inScale = 1.010f - 0.010f * FastOutSlowInEasing.transform(settleP)
                    updateCropZoomMatrix(matrixA, inColB.width, inColB.height, w, h, inScale, 0f)
                    inColorShader.setLocalMatrix(matrixA)
                    rt.setInputShader("uArt", inColorShader)
                    rt.setFloatUniform("uSize", w, h)
                    rt.setFloatUniform("uProgress", p)
                    rt.setFloatUniform("uMode", 3f)
                    rt.setFloatUniform("uDir", dirSign)
                    rt.setFloatUniform("uBand", 0.20f)
                    rt.setFloatUniform("uGlow", 0f)
                    paint.shader = shader
                    paint.alpha = 255
                    native.drawRect(0f, 0f, w, h, paint)
                }
            }
            paint.shader = null
            true
        }.getOrDefault(false).also {
            runCatching { paint.shader = null }
        }
    }
}

private fun bakePaperSketchBitmap(source: Bitmap): Bitmap {
    val maxDim = 384
    val scale = (maxDim.toFloat() / max(source.width, source.height).coerceAtLeast(1)).coerceAtMost(1f)
    val w = (source.width * scale).toInt().coerceAtLeast(1)
    val h = (source.height * scale).toInt().coerceAtLeast(1)
    val scaled = if (scale < 1f) Bitmap.createScaledBitmap(source, w, h, true) else source

    val pixels = IntArray(w * h)
    scaled.getPixels(pixels, 0, w, 0, 0, w, h)
    if (scaled !== source) scaled.recycle()

    val lum = FloatArray(w * h)
    for (i in pixels.indices) {
        val c = pixels[i]
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        lum[i] = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
    }

    val out = IntArray(w * h)
    for (y in 0 until h) {
        val yUp = if (y > 0) y - 1 else 0
        val yDn = if (y < h - 1) y + 1 else h - 1
        for (x in 0 until w) {
            val idx = y * w + x
            val xL = if (x > 0) x - 1 else 0
            val xR = if (x < w - 1) x + 1 else w - 1

            val l0 = lum[idx]
            val blur = (lum[yUp * w + x] + lum[yDn * w + x] + lum[y * w + xL] + lum[y * w + xR]) * 0.25f
            val gx = abs(lum[y * w + xR] - lum[y * w + xL])
            val gy = abs(lum[yDn * w + x] - lum[yUp * w + x])
            val edge = (gx + gy) * 3.1f

            val dodge = (l0 / (blur + 0.06f)).coerceIn(0f, 1.15f)
            val tone = (dodge * 0.88f - edge * 0.72f + (l0 - 0.5f) * 0.20f).coerceIn(0.06f, 0.98f)
            val v = tone.coerceIn(0.05f, 0.98f)

            val pr = ((23 + v * (244 - 23)).toInt()).coerceIn(0, 255)
            val pg = ((25 + v * (242 - 25)).toInt()).coerceIn(0, 255)
            val pb = ((32 + v * (236 - 32)).toInt()).coerceIn(0, 255)
            out[idx] = (0xFF shl 24) or (pr shl 16) or (pg shl 8) or pb
        }
    }
    return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
}

private fun DrawScope.drawCompatMaskedWipe(
    w: Float,
    h: Float,
    visibleFraction: Float,
    dirSign: Float,
    bmp: Bitmap,
    shader: BitmapShader,
    matrix: Matrix,
    paint: AndroidPaint,
    maskPaint: AndroidPaint
) {
    if (visibleFraction <= 0.005f || bmp.isRecycled) return
    val native = drawContext.canvas.nativeCanvas
    val save = native.saveLayer(0f, 0f, w, h, null)
    try {
        updateCropZoomMatrix(matrix, bmp.width, bmp.height, w, h, 1f, 0f)
        shader.setLocalMatrix(matrix)
        paint.shader = shader
        paint.alpha = 255
        native.drawRect(0f, 0f, w, h, paint)

        val feather = (w * 0.16f).coerceAtLeast(1f)
        val xStart = if (dirSign > 0f) (-feather + (w + feather) * visibleFraction) else (w + feather - (w + feather) * visibleFraction)
        val xEnd = if (dirSign > 0f) xStart + feather else xStart - feather
        maskPaint.shader = LinearGradient(
            xStart, 0f, xEnd, 0f,
            0xFF000000.toInt(), 0x00000000,
            Shader.TileMode.CLAMP
        )
        maskPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        native.drawRect(0f, 0f, w, h, maskPaint)
    } finally {
        maskPaint.shader = null
        maskPaint.xfermode = null
        paint.shader = null
        native.restoreToCount(save)
    }
}

@Composable
private fun ColorLooseTransitionHost(
    song: Song,
    direction: Int,
    transitionNonce: Long,
    shape: Shape,
    modifier: Modifier = Modifier,
    artworkContent: @Composable (Song) -> Unit
) {
    val context = LocalContext.current
    val progress = remember { Animatable(1f) }
    val paint = remember { AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG) }
    val maskPaint = remember { AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG) }
    val matA = remember { Matrix() }
    val matB = remember { Matrix() }

    var settledSong by remember { mutableStateOf(song) }
    var activeSongId by remember { mutableStateOf(song.id) }
    var isTransitionActive by remember { mutableStateOf(false) }
    var activeDirSign by remember { mutableStateOf(if (direction >= 0) 1f else -1f) }
    var currentBmp by remember { mutableStateOf<Bitmap?>(null) }
    var currentSketch by remember { mutableStateOf<Bitmap?>(null) }
    var outBmp by remember { mutableStateOf<Bitmap?>(null) }
    var outSketch by remember { mutableStateOf<Bitmap?>(null) }
    var outColorShader by remember { mutableStateOf<BitmapShader?>(null) }
    var inColorShader by remember { mutableStateOf<BitmapShader?>(null) }
    var outSketchShader by remember { mutableStateOf<BitmapShader?>(null) }
    var inSketchShader by remember { mutableStateOf<BitmapShader?>(null) }

    val agslShader = remember<Shader?> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ColorLooseApi33.obtainShader() else null
    }

    LaunchedEffect(song.id, transitionNonce) {
        if (activeSongId == song.id && currentBmp != null) {
            settledSong = song
            return@LaunchedEffect
        }
        val nextBmp = loadShatterBitmap(context, song)
        val nextSk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && agslShader != null) {
            null
        } else {
            withContext(Dispatchers.Default) { runCatching { bakePaperSketchBitmap(nextBmp) }.getOrNull() ?: nextBmp }
        }
        val prevBmp = currentBmp
        if (prevBmp == null) {
            currentBmp = nextBmp
            currentSketch = nextSk
            activeSongId = song.id
            settledSong = song
            isTransitionActive = false
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        outBmp = prevBmp
        outSketch = currentSketch ?: prevBmp
        currentBmp = nextBmp
        currentSketch = nextSk
        activeSongId = song.id
        activeDirSign = if (direction >= 0) 1f else -1f
        outColorShader = runCatching { BitmapShader(prevBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }.getOrNull()
        inColorShader = runCatching { BitmapShader(nextBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }.getOrNull()
        outSketchShader = outSketch?.let { runCatching { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }.getOrNull() }
        inSketchShader = currentSketch?.let { runCatching { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }.getOrNull() }
        progress.snapTo(0f)
        isTransitionActive = true
        progress.animateTo(1f, tween(durationMillis = ColorLooseTimeline.MASTER_DURATION_MS, easing = LinearEasing))
        // Keep the finished opaque Canvas frame visible while artworkContent commits cleanly underneath,
        // avoiding any B -> A -> B reversion or Coil crossfade flash.
        settledSong = song
        withFrameNanos {}
        withFrameNanos {}
        isTransitionActive = false
        outBmp = null
        outSketch = null
        outColorShader = null
        inColorShader = null
        outSketchShader = null
        inSketchShader = null
    }

    val p = progress.value
    val isRunning = isTransitionActive && outBmp != null && currentBmp != null && outColorShader != null && inColorShader != null
    val showUnderlay = !isRunning || p >= 0.92f

    Box(modifier = modifier.clip(shape)) {
        // Pre-mount incoming artwork during the transition so Coil finishes decoding long before
        // the final frame — completely eliminates the end-of-transition flash/glitch!
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (showUnderlay) 1f else 0f }
        ) {
            artworkContent(if (isRunning) song else settledSong)
        }
        if (isRunning) {
            val oCol = outBmp
            val iCol = currentBmp
            val oShader = outColorShader
            val iShader = inColorShader
            if (oCol != null && iCol != null && oShader != null && iShader != null && !oCol.isRecycled && !iCol.isRecycled) {
                val ms = (p * ColorLooseTimeline.MASTER_DURATION_MS).coerceIn(0f, ColorLooseTimeline.MASTER_DURATION_MS.toFloat())
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    if (w <= 1f || h <= 1f) return@Canvas

                    val drewAgsl = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && agslShader != null) {
                        ColorLooseApi33.drawWave(
                            native = drawContext.canvas.nativeCanvas,
                            w = w,
                            h = h,
                            ms = ms,
                            dirSign = activeDirSign,
                            outColB = oCol,
                            inColB = iCol,
                            outColorShader = oShader,
                            inColorShader = iShader,
                            matrixA = matA,
                            shader = agslShader,
                            paint = paint
                        )
                    } else false

                    if (!drewAgsl) {
                        val oSk = outSketch
                        val iSk = currentSketch
                        val oSkS = outSketchShader
                        val iSkS = inSketchShader
                        if (oSk != null && iSk != null && oSkS != null && iSkS != null) {
                            when {
                                ms < ColorLooseTimeline.STAGE1_END_MS -> {
                                    val t = ColorLooseSweepEase.transform(colorLoosePhase(ms, 0f, ColorLooseTimeline.STAGE1_END_MS))
                                    updateCropZoomMatrix(matA, oCol.width, oCol.height, w, h, 1f, 0f)
                                    oShader.setLocalMatrix(matA)
                                    paint.shader = oShader
                                    paint.alpha = 255
                                    drawContext.canvas.nativeCanvas.drawRect(0f, 0f, w, h, paint)
                                    drawCompatMaskedWipe(w, h, t, activeDirSign, oSk, oSkS, matB, paint, maskPaint)
                                }
                                ms < ColorLooseTimeline.STAGE2_END_MS -> {
                                    val t = ColorLooseSweepEase.transform(colorLoosePhase(ms, ColorLooseTimeline.STAGE1_END_MS, ColorLooseTimeline.STAGE2_END_MS))
                                    updateCropZoomMatrix(matA, iSk.width, iSk.height, w, h, 1f, 0f)
                                    iSkS.setLocalMatrix(matA)
                                    paint.shader = iSkS
                                    paint.alpha = 255
                                    drawContext.canvas.nativeCanvas.drawRect(0f, 0f, w, h, paint)
                                    drawCompatMaskedWipe(w, h, 1f - t, activeDirSign, oSk, oSkS, matB, paint, maskPaint)
                                }
                                ms < ColorLooseTimeline.STAGE4_HOLD_END_MS -> {
                                    updateCropZoomMatrix(matA, iSk.width, iSk.height, w, h, 1f, 0f)
                                    iSkS.setLocalMatrix(matA)
                                    paint.shader = iSkS
                                    paint.alpha = 255
                                    drawContext.canvas.nativeCanvas.drawRect(0f, 0f, w, h, paint)
                                }
                                else -> {
                                    val t = FastOutSlowInEasing.transform(colorLoosePhase(ms, ColorLooseTimeline.STAGE4_HOLD_END_MS, ColorLooseTimeline.MASTER_DURATION_MS.toFloat()))
                                    updateCropZoomMatrix(matA, iSk.width, iSk.height, w, h, 1f, 0f)
                                    iSkS.setLocalMatrix(matA)
                                    paint.shader = iSkS
                                    paint.alpha = 255
                                    drawContext.canvas.nativeCanvas.drawRect(0f, 0f, w, h, paint)
                                    updateCropZoomMatrix(matB, iCol.width, iCol.height, w, h, 1f, 0f)
                                    iShader.setLocalMatrix(matB)
                                    paint.shader = iShader
                                    paint.alpha = (t * 255f).toInt().coerceIn(0, 255)
                                    drawContext.canvas.nativeCanvas.drawRect(0f, 0f, w, h, paint)
                                    paint.alpha = 255
                                }
                            }
                            paint.shader = null
                        }
                    }
                }
            }
        }
    }
}

/**
 * Apple Music-style slow, calming track transition (`video_2026-12-27_19-00-40.mp4`):
 * Both covers stay composed on GPU layers with a velvety 1350ms cubic-bezier dissolve,
 * gentle outgoing settle-out (1.0 -> 0.965), and incoming breath-in (1.03 -> 1.0),
 * ensuring zero sudden flash or frame drop when skipping or AutoMixing.
 */
@Composable
private fun AppleMusicBlendTransitionHost(
    song: Song,
    transitionNonce: Long,
    shape: Shape,
    modifier: Modifier = Modifier,
    artworkContent: @Composable (Song) -> Unit
) {
    var activeSong by remember { mutableStateOf(song) }
    var outgoingSong by remember { mutableStateOf<Song?>(null) }
    var lastHandledNonce by remember { mutableStateOf(transitionNonce) }
    val blendProgress = remember { Animatable(1f) }
    val blendEase = remember { CubicBezierEasing(0.22f, 0.0f, 0.12f, 1.0f) }

    LaunchedEffect(song.id, transitionNonce) {
        if (song.id == activeSong.id && transitionNonce == lastHandledNonce) return@LaunchedEffect
        lastHandledNonce = transitionNonce
        if (song.id == activeSong.id) {
            activeSong = song
            return@LaunchedEffect
        }
        outgoingSong = activeSong
        activeSong = song
        blendProgress.snapTo(0f)
        blendProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1350, easing = blendEase)
        )
        outgoingSong = null
    }

    val p = blendProgress.value.coerceIn(0f, 1f)
    val prev = outgoingSong

    Box(modifier = modifier.clip(shape)) {
        if (prev != null && p < 0.995f) {
            val outAlpha = (1f - (p * 1.06f).coerceIn(0f, 1f))
            val outScale = 1f - 0.035f * p
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = outAlpha
                        scaleX = outScale
                        scaleY = outScale
                    }
            ) {
                artworkContent(prev)
            }
        }

        val inAlpha = if (prev != null) ((p - 0.06f) / 0.94f).coerceIn(0f, 1f) else 1f
        val inScale = if (prev != null) (1.032f - 0.032f * p) else 1f
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = inAlpha
                    scaleX = inScale
                    scaleY = inScale
                }
        ) {
            artworkContent(activeSong)
        }
    }
}
