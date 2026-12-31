/*
 * NivakPlayer — Complete 14-Style Dynamic Ambient Home Background Engine
 * Adapted from YumaPlayer (https://github.com/MuwMx/YumaPlayer, GNU GPL-3.0).
 */

package com.nivak.player.ui.home

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nivak.player.domain.model.HomeBackgroundStyle
import com.nivak.player.ui.theme.LocalDynamicSongPalette
import com.nivak.player.ui.theme.LocalPrefersReducedMotion
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.rememberIsAppStarted
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private class ParticleData(
    var x: Float,
    var y: Float,
    val vx: Float,
    val vy: Float,
    val sizeDp: Float,
    val alpha: Float,
    var phase: Float,
    val speed: Float,
    val slot: Int
)

private data class ParallaxSpec(val x: Float, val y: Float, val r: Float, val colorSlot: Int, val alpha: Float, val depth: Float, val period: Float)

private data class MeshNodeData(
    val baseX: Float,
    val baseY: Float,
    val offsetX: Float,
    val offsetY: Float,
    val baseDepth: Float,
    val zAmp: Float
)

private val CircleSpecs = listOf(
    ParallaxSpec(0.18f, 0.22f, 0.30f, 0, 0.22f, 0.8f, 8.0f),
    ParallaxSpec(0.84f, 0.19f, 0.26f, 2, 0.16f, 0.6f, 9.0f),
    ParallaxSpec(0.70f, 0.46f, 0.22f, 2, 0.18f, 0.5f, 7.5f),
    ParallaxSpec(0.80f, 0.80f, 0.34f, 1, 0.16f, 0.7f, 9.5f),
    ParallaxSpec(0.25f, 0.79f, 0.24f, 0, 0.18f, 0.6f, 8.2f),
    ParallaxSpec(0.52f, 0.94f, 0.28f, 1, 0.17f, 0.6f, 8.8f)
)

private const val LAVA_AGSL = """
uniform float4 blobs[8];
uniform float4 colors[8];
uniform float alpha;
half4 main(float2 p) {
    float field = 0.0;
    float3 color = float3(0.0);
    for (int i = 0; i < 8; i++) {
        float4 b = blobs[i];
        float2 d = p - b.xy;
        d.y /= b.w;
        float f = b.z * b.z / max(dot(d, d), 1.0);
        field += f;
        color += colors[i].rgb * f;
    }
    color /= max(field, 0.0001);
    float body = smoothstep(0.85, 1.15, field);
    float halo = smoothstep(0.3, 0.9, field) * 0.3;
    float a = max(body, halo) * alpha;
    return half4(color * a, a);
}
"""

@Composable
private fun rememberParallaxTilt(enabled: Boolean, lowPower: Boolean): Pair<State<Float>, State<Float>> {
    val context = LocalContext.current
    val smoothX = remember { Animatable(0f) }
    val smoothY = remember { Animatable(0f) }
    val targetFlow = remember { MutableStateFlow(Offset.Zero) }

    LaunchedEffect(enabled) {
        if (!enabled) {
            targetFlow.value = Offset.Zero
            smoothX.snapTo(0f)
            smoothY.snapTo(0f)
            return@LaunchedEffect
        }
        targetFlow.collectLatest { target ->
            coroutineScope {
                launch { smoothX.animateTo(target.x, spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessVeryLow)) }
                launch { smoothY.animateTo(target.y, spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessVeryLow)) }
            }
        }
    }

    DisposableEffect(enabled, lowPower, context) {
        if (!enabled) return@DisposableEffect onDispose {}
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accel = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sm == null || accel == null) return@DisposableEffect onDispose {}
        var lastTx = 0f
        var lastTy = 0f
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val tx = (-event.values[0] / 9.81f).coerceIn(-0.6f, 0.6f)
                val ty = ((event.values[1] - 4.5f) / 9.81f).coerceIn(-0.6f, 0.6f)
                // Deadband filter prevents micro-jitter from keeping spring animations running continuously
                if (abs(tx - lastTx) > 0.025f || abs(ty - lastTy) > 0.025f) {
                    lastTx = tx
                    lastTy = ty
                    targetFlow.value = Offset(tx, ty)
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        val delayUs = if (lowPower) SensorManager.SENSOR_DELAY_NORMAL else SensorManager.SENSOR_DELAY_UI
        runCatching { sm.registerListener(listener, accel, delayUs) }
        onDispose { runCatching { sm.unregisterListener(listener) } }
    }

    return smoothX.asState() to smoothY.asState()
}

@Composable
fun HomeScreenBackground(
    style: HomeBackgroundStyle,
    brightness: Float = 0.55f,
    parallaxEnabled: Boolean = true,
    isPaused: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (style == HomeBackgroundStyle.OFF) return

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isAppResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    var isPowerSave by remember {
        mutableStateOf(
            (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true
        )
    }
    val isLowEndDevice = remember(context) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mi = ActivityManager.MemoryInfo()
        runCatching { am?.getMemoryInfo(mi) }
        val totalMb = mi.totalMem / (1024L * 1024L)
        am?.isLowRamDevice == true || (totalMb in 1..4200L)
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isAppResumed = true
                isPowerSave = (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true
            } else if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                isAppResumed = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val tokens = NivakThemeTokens.colors
    val songPalette = LocalDynamicSongPalette.current
    val prefersReducedMotion = LocalPrefersReducedMotion.current
    val isStarted = rememberIsAppStarted()
    val lowPowerMode = isLowEndDevice || isPowerSave
    val activePaused = isPaused || !isAppResumed

    val primary by animateColorAsState(songPalette.getOrElse(0) { tokens.accent }, tween(750), label = "hbg_p")
    val secondary by animateColorAsState(songPalette.getOrElse(1) { tokens.accentSoft }, tween(750), label = "hbg_s")
    val tertiary by animateColorAsState(songPalette.getOrElse(2) { tokens.accent.copy(alpha = 0.7f) }, tween(750), label = "hbg_t")
    val (tiltXState, tiltYState) = rememberParallaxTilt(
        enabled = parallaxEnabled && !prefersReducedMotion && !activePaused,
        lowPower = lowPowerMode
    )

    val dustPool = remember {
        val rng = Random(107)
        List(44) { idx ->
            ParticleData(
                x = rng.nextFloat(),
                y = rng.nextFloat(),
                vx = (rng.nextFloat() - 0.5f) * 0.014f,
                vy = -(0.008f + rng.nextFloat() * 0.022f),
                sizeDp = 1.2f + rng.nextFloat() * 2.2f,
                alpha = 0.22f + rng.nextFloat() * 0.36f,
                phase = rng.nextFloat() * 6.28318f,
                speed = 1.1f + rng.nextFloat() * 2.0f,
                slot = idx % 3
            )
        }
    }
    val snowPool = remember {
        val rng = Random(303)
        List(42) { idx ->
            ParticleData(
                x = rng.nextFloat(),
                y = rng.nextFloat(),
                vx = (rng.nextFloat() - 0.5f) * 0.025f,
                vy = 0.035f + rng.nextFloat() * 0.055f,
                sizeDp = 1.8f + rng.nextFloat() * 2.3f,
                alpha = 0.24f + rng.nextFloat() * 0.40f,
                phase = rng.nextFloat() * 6.28318f,
                speed = 1.0f + rng.nextFloat() * 1.4f,
                slot = idx % 3
            )
        }
    }
    val starPool = remember {
        val rng = Random(777)
        List(64) { idx ->
            ParticleData(
                x = (rng.nextFloat() - 0.5f) * 2f,
                y = (rng.nextFloat() - 0.5f) * 2f,
                vx = 0f,
                vy = 0f,
                sizeDp = 1.0f + rng.nextFloat() * 1.8f,
                alpha = 0.35f + rng.nextFloat() * 0.55f,
                phase = rng.nextFloat(),
                speed = 0.14f + rng.nextFloat() * 0.36f,
                slot = idx % 3
            )
        }
    }

    var timeSec by remember { mutableFloatStateOf(0f) }
    val shouldAnimate = isStarted && !prefersReducedMotion && !activePaused && style != HomeBackgroundStyle.TONAL
    val currentStyle by rememberUpdatedState(style)
    val frameIntervalNs = if (lowPowerMode) 41_666_666L else 27_777_777L // ~24 fps low-power, ~36 fps standard
    LaunchedEffect(shouldAnimate, frameIntervalNs) {
        if (!shouldAnimate) return@LaunchedEffect
        var lastTickNanos = 0L
        while (isActive) {
            withFrameNanos { nanos ->
                if (lastTickNanos != 0L && (nanos - lastTickNanos) < frameIntervalNs) return@withFrameNanos
                val dt = if (lastTickNanos == 0L) 0.028f else ((nanos - lastTickNanos) / 1e9f).coerceAtMost(0.08f)
                lastTickNanos = nanos
                timeSec = (timeSec + dt) % 3600f
                val st = currentStyle
                if (st == HomeBackgroundStyle.PARTICLES) {
                    for (p in dustPool) {
                        p.x = (p.x + p.vx * dt).let { if (it < 0f) 1f else if (it > 1f) 0f else it }
                        p.y = (p.y + p.vy * dt).let { if (it < 0f) 1f else if (it > 1f) 0f else it }
                        p.phase += p.speed * dt
                    }
                } else if (st == HomeBackgroundStyle.SNOW || st == HomeBackgroundStyle.PIXEL_SNOW || st == HomeBackgroundStyle.AURORA_SNOW) {
                    for (p in snowPool) {
                        p.y = (p.y + p.vy * dt).let { if (it > 1f) 0f else it }
                        p.phase += p.speed * dt
                    }
                }
            }
        }
    }

    val lavaShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(LAVA_AGSL) }.getOrNull()
        } else null
    }
    val lavaBrush = remember(lavaShader) { lavaShader?.let(::ShaderBrush) }
    val lavaBlobArr = remember { FloatArray(32) }
    val lavaColorArr = remember { FloatArray(32) }
    val dotGridDimPts = remember { ArrayList<Offset>(1024) }
    val dotGridLitPts = remember { ArrayList<Offset>(256) }
    val signalPts = remember { ArrayList<Offset>(256) }
    val particleStride = if (lowPowerMode) 2 else 1
    val auroraPath = remember { Path() }
    val meshNodes = remember {
        val rng = Random(4242)
        val rows = 9
        val cols = 9
        List(rows * cols) { idx ->
            val r = idx / cols
            val c = idx % cols
            val bx = c / (cols - 1f)
            val by = r / (rows - 1f)
            val dx = (bx - 0.5f) * 2f
            val dy = (by - 0.5f) * 2f
            MeshNodeData(
                baseX = bx,
                baseY = by,
                offsetX = (rng.nextFloat() - 0.5f) * 0.045f,
                offsetY = (rng.nextFloat() - 0.5f) * 0.045f,
                baseDepth = sqrt(dx * dx + dy * dy) / sqrt(2f),
                zAmp = rng.nextFloat() * 0.16f
            )
        }
    }
    val intensity = brightness.coerceIn(0.15f, 1.0f) * (if (tokens.isDark) 0.85f else 0.48f)

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val t = timeSec
        val tx = tiltXState.value
        val ty = tiltYState.value
        val unit = minOf(w, h)
        val snowTint = if (tokens.isDark) Color.White else Color(0xFF445873)

        when (style) {
            HomeBackgroundStyle.OFF -> Unit

            HomeBackgroundStyle.TONAL -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to primary.copy(alpha = (0.34f * intensity).coerceIn(0f, 0.60f)),
                        0.45f to secondary.copy(alpha = (0.18f * intensity).coerceIn(0f, 0.35f)),
                        1.0f to Color.Transparent
                    )
                )
                val c = Offset(w * 0.5f + tx * 16.dp.toPx(), h * 0.10f + ty * 16.dp.toPx())
                drawCircle(
                    brush = Brush.radialGradient(
                        0f to primary.copy(alpha = (0.58f * intensity).coerceIn(0f, 0.85f)),
                        0.45f to secondary.copy(alpha = (0.28f * intensity).coerceIn(0f, 0.45f)),
                        1f to Color.Transparent,
                        center = c,
                        radius = w * 1.15f
                    ),
                    radius = w * 1.15f,
                    center = c
                )
            }

            HomeBackgroundStyle.CIRCLES -> {
                val palette = arrayOf(primary, secondary, tertiary)
                CircleSpecs.forEach { spec ->
                    val r = (spec.r * unit).coerceAtMost(185.dp.toPx())
                    val px = tx * spec.depth * unit * 0.09f
                    val py = ty * spec.depth * unit * 0.09f
                    val center = Offset(
                        spec.x * w + sin(t * 2f * PI.toFloat() / spec.period) * w * 0.03f + px,
                        spec.y * h + cos(t * 2f * PI.toFloat() / (spec.period * 0.9f)) * h * 0.03f + py
                    )
                    drawCircle(palette[spec.colorSlot].copy(alpha = spec.alpha * intensity), radius = r, center = center)
                }
            }

            HomeBackgroundStyle.RINGS -> {
                val palette = arrayOf(primary, secondary, tertiary)
                val anchors = listOf(0.22f to 0.22f, 0.82f to 0.18f, 0.50f to 0.52f, 0.18f to 0.78f, 0.80f to 0.82f)
                anchors.forEachIndexed { idx, (ax, ay) ->
                    val col = palette[idx % 3]
                    val center = Offset(
                        ax * w + sin(t * 0.5f + idx) * 18.dp.toPx() + tx * 20.dp.toPx(),
                        ay * h + cos(t * 0.45f + idx) * 18.dp.toPx() + ty * 20.dp.toPx()
                    )
                    for (ringIdx in 0..2) {
                        val radius = unit * (0.16f + ringIdx * 0.07f)
                        drawCircle(
                            color = col.copy(alpha = (0.16f - ringIdx * 0.04f) * intensity),
                            radius = radius,
                            center = center,
                            style = Stroke(width = (3f - ringIdx * 0.7f).dp.toPx())
                        )
                    }
                }
            }

            HomeBackgroundStyle.MESH -> {
                val rows = 9
                val cols = 9
                val camZ = 1.6f
                val tiltRad = Math.toRadians(10.0)
                val sinTilt = sin(tiltRad).toFloat()
                val cosTilt = cos(tiltRad).toFloat()
                val phaseT = ((t * 1000f) % 40000f).let { raw ->
                    if (raw < 20000f) raw * PI.toFloat() / 20000f else (40000f - raw) * PI.toFloat() / 20000f
                }
                fun project(n: MeshNodeData): Offset {
                    val xf = 1f + n.baseX * 0.5f
                    val yf = 1.2f + n.baseY * 0.6f
                    val zf = 0.8f + (n.baseX + n.baseY) * 0.4f
                    val x = n.baseX + n.offsetX * sin(phaseT * xf + n.baseX * 6.283f)
                    val y = n.baseY + n.offsetY * cos(phaseT * yf + n.baseY * 9.424f)
                    val z = n.zAmp * sin(phaseT * zf + (n.baseX + n.baseY) * 4.712f)
                    val nx = (x - 0.5f) * 3.8f
                    val ny = (y - 0.5f) * 2.8f
                    val ry = ny * cosTilt - z * sinTilt
                    val rz = ny * sinTilt + z * cosTilt
                    val persp = camZ / (camZ - rz).coerceAtLeast(0.25f)
                    val pStr = n.baseDepth * unit * 0.1f
                    return Offset(
                        nx * persp * w * 0.48f + w * 0.5f + tx * pStr,
                        ry * persp * h * 0.48f + h * 0.5f + ty * pStr
                    )
                }
                val palette = arrayOf(primary, secondary, tertiary)
                val strokeW = (if (unit < 180f) 1.dp else 1.8.dp).toPx()
                for (r in 0 until rows - 1) {
                    for (c in 0 until cols - 1) {
                        val idx = r * cols + c
                        val p1 = project(meshNodes[idx])
                        val p2 = project(meshNodes[idx + 1])
                        val p3 = project(meshNodes[idx + cols])
                        val p4 = project(meshNodes[idx + cols + 1])
                        val col = palette[(r + c) % 3]
                        val a = ((0.18f + meshNodes[idx].baseDepth * 0.08f) * intensity * 1.35f).coerceIn(0f, 0.58f)
                        auroraPath.reset()
                        auroraPath.moveTo(p1.x, p1.y)
                        auroraPath.lineTo(p2.x, p2.y)
                        auroraPath.lineTo(p3.x, p3.y)
                        auroraPath.close()
                        drawPath(auroraPath, col.copy(alpha = a), style = Stroke(width = strokeW))
                        auroraPath.reset()
                        auroraPath.moveTo(p2.x, p2.y)
                        auroraPath.lineTo(p4.x, p4.y)
                        auroraPath.lineTo(p3.x, p3.y)
                        auroraPath.close()
                        drawPath(auroraPath, col.copy(alpha = a), style = Stroke(width = strokeW))
                    }
                }
            }

            HomeBackgroundStyle.GRID -> {
                val cols = 11
                val rows = 19
                val cellW = w / (cols - 1).toFloat()
                val cellH = h / (rows - 1).toFloat()
                val maxDist = sqrt(w * w + h * h) * 0.5f
                val palette = arrayOf(primary, secondary, tertiary)
                for (row in 0 until rows) {
                    for (col in 0 until cols) {
                        val bx = col * cellW + tx * unit * 0.02f
                        val by = row * cellH + ty * unit * 0.02f
                        val dx = bx - w * 0.5f
                        val dy = by - h * 0.5f
                        val dist = sqrt(dx * dx + dy * dy)
                        val wave = sin(t * 1.7f - dist * 0.012f)
                        val r = (unit * 0.0065f + wave * unit * 0.003f).coerceAtLeast(unit * 0.0015f)
                        val a = ((0.26f + wave * 0.10f) * (1f - dist / maxDist).coerceIn(0.45f, 1f) * intensity).coerceIn(0f, 0.55f)
                        drawCircle(palette[(col + row) % 3].copy(alpha = a), radius = r, center = Offset(bx, by))
                    }
                }
            }

            HomeBackgroundStyle.PARTICLES -> {
                val glow = Offset(w * 0.5f + tx * 22.dp.toPx(), h * 0.12f + ty * 22.dp.toPx())
                drawCircle(
                    Brush.radialGradient(listOf(primary.copy(alpha = 0.24f * intensity), Color.Transparent), glow, w),
                    radius = w,
                    center = glow
                )
                for (idx in dustPool.indices step particleStride) {
                    val p = dustPool[idx]
                    val col = when (p.slot) {
                        0 -> primary
                        1 -> secondary
                        else -> Color.White
                    }
                    val twinkle = 0.45f + 0.55f * (0.5f + 0.5f * sin(p.phase))
                    val alpha = (p.alpha * twinkle * intensity * 1.3f).coerceIn(0f, 0.78f)
                    val cx = p.x * w + tx * (8f + p.slot * 6f).dp.toPx()
                    val cy = p.y * h + ty * (8f + p.slot * 6f).dp.toPx()
                    if (alpha > 0.015f) {
                        drawCircle(col.copy(alpha = alpha), radius = p.sizeDp.dp.toPx(), center = Offset(cx, cy))
                    }
                }
            }

            HomeBackgroundStyle.SNOW, HomeBackgroundStyle.PIXEL_SNOW -> {
                val pixelMode = style == HomeBackgroundStyle.PIXEL_SNOW
                for (idx in snowPool.indices step particleStride) {
                    val p = snowPool[idx]
                    val sway = sin(p.phase) * 14.dp.toPx()
                    val sx = ((p.x * w + sway + tx * 16.dp.toPx()) % w + w) % w
                    val sy = p.y * h
                    val alpha = (p.alpha * intensity * 1.1f).coerceIn(0f, 0.75f)
                    if (pixelMode) {
                        val ps = (p.sizeDp * 1.4f).dp.toPx()
                        drawRect(snowTint.copy(alpha = alpha), Offset((sx / 6f).toInt() * 6f, (sy / 6f).toInt() * 6f), Size(ps, ps))
                    } else {
                        drawCircle(snowTint.copy(alpha = alpha), radius = p.sizeDp.dp.toPx(), center = Offset(sx, sy))
                    }
                }
            }

            HomeBackgroundStyle.SPACE -> {
                val cx = w * 0.5f + tx * 24.dp.toPx()
                val cy = h * 0.45f + ty * 24.dp.toPx()
                for (idx in starPool.indices step particleStride) {
                    val p = starPool[idx]
                    val depthProg = (p.phase + t * p.speed) % 1f
                    val sx = cx + p.x * w * 0.65f * depthProg
                    val sy = cy + p.y * h * 0.65f * depthProg
                    if (sx in 0f..w && sy in 0f..h) {
                        val prev = (depthProg - 0.03f).coerceAtLeast(0f)
                        val px0 = cx + p.x * w * 0.65f * prev
                        val py0 = cy + p.y * h * 0.65f * prev
                        val alpha = (depthProg * p.alpha * intensity * 1.25f).coerceIn(0f, 0.85f)
                        drawLine(
                            color = snowTint.copy(alpha = alpha),
                            start = Offset(px0, py0),
                            end = Offset(sx, sy),
                            strokeWidth = (p.sizeDp * (0.4f + 0.8f * depthProg)).dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }
            }

            HomeBackgroundStyle.LAVA -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && lavaShader != null && lavaBrush != null) {
                    val palette = arrayOf(primary, secondary, tertiary)
                    for (i in 0 until 8) {
                        val prog = (t * (0.045f + i * 0.008f) + i * 0.13f) % 1f
                        val bx = w * (0.14f + (i % 4) * 0.24f) + sin(t * 0.6f + i) * w * 0.06f + tx * 16.dp.toPx()
                        val by = h * (1.15f - prog * 1.3f)
                        val br = unit * (0.13f + (i % 3) * 0.04f)
                        lavaBlobArr[i * 4] = bx
                        lavaBlobArr[i * 4 + 1] = by
                        lavaBlobArr[i * 4 + 2] = br
                        lavaBlobArr[i * 4 + 3] = 1.25f
                        val argb = palette[i % 3].toArgb()
                        lavaColorArr[i * 4] = ((argb ushr 16) and 0xFF) / 255f
                        lavaColorArr[i * 4 + 1] = ((argb ushr 8) and 0xFF) / 255f
                        lavaColorArr[i * 4 + 2] = (argb and 0xFF) / 255f
                        lavaColorArr[i * 4 + 3] = 1f
                    }
                    lavaShader.setFloatUniform("blobs", lavaBlobArr)
                    lavaShader.setFloatUniform("colors", lavaColorArr)
                    lavaShader.setFloatUniform("alpha", (0.28f * intensity).coerceIn(0f, 0.5f))
                    drawRect(lavaBrush)
                } else {
                    val palette = arrayOf(primary, secondary, tertiary)
                    for (i in 0..5) {
                        val y = h * ((1.1f - ((t * 0.05f + i * 0.18f) % 1.2f)))
                        val x = w * (0.2f + (i % 3) * 0.3f) + sin(t * 0.5f + i) * 28.dp.toPx()
                        val r = unit * 0.28f
                        drawCircle(
                            Brush.radialGradient(listOf(palette[i % 3].copy(alpha = 0.22f * intensity), Color.Transparent), Offset(x, y), r),
                            radius = r,
                            center = Offset(x, y)
                        )
                    }
                }
            }

            HomeBackgroundStyle.AURORA_FIELD, HomeBackgroundStyle.AURORA_SNOW -> {
                val orbR = maxOf(w, h) * 0.55f
                val orbPalette = arrayOf(primary, secondary, tertiary, primary)
                val orbCount = if (lowPowerMode) 3 else 4
                for (i in 0 until orbCount) {
                    val phase = i * 1.57f
                    val cx = w * (0.5f + 0.30f * cos(t * (0.42f + i * 0.09f) + phase)) + tx * 14.dp.toPx()
                    val cy = h * (0.5f + 0.28f * sin(t * (0.34f + i * 0.08f) + phase * 1.3f)) + ty * 14.dp.toPx()
                    val alpha = ((0.28f - i * 0.03f) * intensity).coerceIn(0f, 0.55f)
                    drawCircle(
                        brush = Brush.radialGradient(listOf(orbPalette[i].copy(alpha = alpha), Color.Transparent), Offset(cx, cy), orbR),
                        radius = orbR,
                        center = Offset(cx, cy)
                    )
                }
                if (style == HomeBackgroundStyle.AURORA_SNOW) {
                    for (idx in snowPool.indices step particleStride) {
                        val p = snowPool[idx]
                        val sx = ((p.x * w + sin(p.phase) * 12.dp.toPx()) % w + w) % w
                        val sy = p.y * h
                        drawCircle(snowTint.copy(alpha = (p.alpha * intensity * 1.1f).coerceIn(0f, 0.72f)), radius = p.sizeDp.dp.toPx(), center = Offset(sx, sy))
                    }
                }
            }

            HomeBackgroundStyle.SIGNAL_FLOW -> {
                // Batched into 1 drawPoints call instead of ~180 individual drawCircle calls
                val step = (if (unit < 180f) 8.dp else if (lowPowerMode) 18.dp else 14.dp).toPx().coerceAtLeast(4f)
                val dotStroke = (if (unit < 180f) 2.2.dp else 3.8.dp).toPx()
                val cols = (w / step).toInt().coerceAtLeast(1)
                val rows = if (lowPowerMode) 5 else 6
                val rowSpacing = h / (rows + 1)
                val amp = (if (unit < 180f) 5.dp else 16.dp).toPx()
                val speed = 2.6f
                signalPts.clear()
                for (row in 0 until rows) {
                    val baseY = rowSpacing * (row + 1)
                    val offsetTy = ty * 8.dp.toPx()
                    for (col in 0..cols) {
                        val x = col * step + step * 0.5f
                        val wave = sin(col * 0.35f + t * speed + row * 0.75f)
                        signalPts.add(Offset(x, baseY + wave * amp + offsetTy))
                    }
                }
                drawPoints(
                    points = signalPts,
                    pointMode = PointMode.Points,
                    color = primary.copy(alpha = (0.42f * intensity).coerceIn(0.08f, 0.72f)),
                    strokeWidth = dotStroke,
                    cap = StrokeCap.Round
                )
            }

            HomeBackgroundStyle.DOT_GRID -> {
                // Batched into 2 drawPoints calls (dim grid + highlighted wave) instead of ~1,800 drawCircles
                val step = (if (unit < 180f) 10.dp else if (lowPowerMode) 22.dp else 18.dp).toPx().coerceAtLeast(5f)
                val baseDiameter = (if (unit < 180f) 2.0.dp else 3.0.dp).toPx()
                val baseAlpha = (0.14f * intensity).coerceIn(0f, 0.38f)
                val waveAlpha = (0.62f * intensity).coerceIn(0f, 0.85f)
                val phase = t * 1.15f
                val offX = tx * 8.dp.toPx()
                val offY = ty * 8.dp.toPx()
                dotGridDimPts.clear()
                dotGridLitPts.clear()
                var rowIdx = 0
                var y = step * 0.5f
                while (y < h) {
                    var colIdx = 0
                    var x = step * 0.5f
                    while (x < w) {
                        val wave = sin(colIdx * 0.22f + rowIdx * 0.18f - phase)
                        val pt = Offset(x + offX, y + offY)
                        if (wave > 0.62f) {
                            dotGridLitPts.add(pt)
                        } else {
                            dotGridDimPts.add(pt)
                        }
                        x += step
                        colIdx++
                    }
                    y += step
                    rowIdx++
                }
                if (dotGridDimPts.isNotEmpty()) {
                    drawPoints(
                        points = dotGridDimPts,
                        pointMode = PointMode.Points,
                        color = snowTint.copy(alpha = baseAlpha),
                        strokeWidth = baseDiameter,
                        cap = StrokeCap.Round
                    )
                }
                if (dotGridLitPts.isNotEmpty()) {
                    drawPoints(
                        points = dotGridLitPts,
                        pointMode = PointMode.Points,
                        color = primary.copy(alpha = waveAlpha),
                        strokeWidth = baseDiameter * 1.45f,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

/**
 * Full-bleed fixed custom wallpaper background rendered behind scrollable UI panes.
 * Uses [ContentScale.Crop] so landscape images zoom proportionally to fill the entire
 * screen without any black bars on top or sides, and keeps position fixed across scrolls.
 */
@Composable
fun CustomFixedBackgroundImage(
    imageUri: String,
    blurLevel: Float,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    if (imageUri.isBlank()) return
    val context = LocalContext.current
    val clampedBlur = blurLevel.coerceIn(0f, 80f)

    Box(modifier = modifier.fillMaxSize().clipToBounds()) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val request = remember(context, imageUri) {
                ImageRequest.Builder(context)
                    .data(imageUri)
                    .precision(Precision.INEXACT)
                    .allowRgb565(true)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        // Slight overscan prevents blur edge clamping from exposing dark borders
                        val overscan = if (clampedBlur > 0.5f) 1.07f else 1f
                        scaleX = overscan
                        scaleY = overscan
                        renderEffect = if (clampedBlur > 0.5f) {
                            RenderEffect
                                .createBlurEffect(clampedBlur, clampedBlur, Shader.TileMode.CLAMP)
                                .asComposeRenderEffect()
                        } else null
                    }
            )
        } else {
            val baseBitmap by produceState<Bitmap?>(initialValue = null, imageUri) {
                value = withContext(Dispatchers.IO) {
                    runCatching {
                        val uri = Uri.parse(imageUri)
                        val raw = context.contentResolver.openInputStream(uri)?.use {
                            BitmapFactory.decodeStream(it)
                        } ?: return@runCatching null
                        val maxSide = maxOf(raw.width, raw.height)
                        if (maxSide > 720) {
                            val scale = 720f / maxSide.toFloat()
                            val sw = (raw.width * scale).toInt().coerceAtLeast(64)
                            val sh = (raw.height * scale).toInt().coerceAtLeast(64)
                            val scaled = Bitmap.createScaledBitmap(raw, sw, sh, true)
                            if (scaled !== raw) raw.recycle()
                            scaled
                        } else {
                            raw
                        }
                    }.getOrNull()
                }
            }
            val blurredBitmap by produceState<Bitmap?>(initialValue = baseBitmap, baseBitmap, clampedBlur) {
                val src = baseBitmap ?: return@produceState
                if (clampedBlur <= 1f) {
                    value = src
                    return@produceState
                }
                kotlinx.coroutines.delay(28L)
                value = withContext(Dispatchers.Default) {
                    runCatching {
                        val downFactor = (1f + clampedBlur / 14f).coerceIn(1.5f, 5f)
                        val sw = (src.width / downFactor).toInt().coerceAtLeast(32)
                        val sh = (src.height / downFactor).toInt().coerceAtLeast(32)
                        val small = Bitmap.createScaledBitmap(src, sw, sh, true)
                        val radius = (clampedBlur / 4f).toInt().coerceIn(1, 20)
                        fastBoxBlur(small, radius)
                    }.getOrNull() ?: src
                }
            }
            val bmp = blurredBitmap ?: baseBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    if (isDark) Color.Black.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.16f)
                )
        )
    }
}

private fun fastBoxBlur(src: Bitmap, radius: Int): Bitmap {
    val w = src.width
    val h = src.height
    val pix = IntArray(w * h)
    src.getPixels(pix, 0, w, 0, 0, w, h)
    val wm = w - 1
    val hm = h - 1
    val div = radius * 2 + 1
    val r = IntArray(w * h)
    val g = IntArray(w * h)
    val b = IntArray(w * h)
    val vmin = IntArray(maxOf(w, h))
    var yw = 0
    for (y in 0 until h) {
        var rSum = 0; var gSum = 0; var bSum = 0
        for (i in -radius..radius) {
            val p = pix[yw + i.coerceIn(0, wm)]
            rSum += (p shr 16) and 0xff; gSum += (p shr 8) and 0xff; bSum += p and 0xff
        }
        for (x in 0 until w) {
            r[yw + x] = rSum / div; g[yw + x] = gSum / div; b[yw + x] = bSum / div
            val p1 = pix[yw + (x + radius + 1).coerceAtMost(wm)]
            val p2 = pix[yw + (x - radius).coerceAtLeast(0)]
            rSum += ((p1 shr 16) and 0xff) - ((p2 shr 16) and 0xff)
            gSum += ((p1 shr 8) and 0xff) - ((p2 shr 8) and 0xff)
            bSum += (p1 and 0xff) - (p2 and 0xff)
        }
        yw += w
    }
    for (x in 0 until w) {
        var rSum = 0; var gSum = 0; var bSum = 0
        for (i in -radius..radius) {
            val idx = i.coerceIn(0, hm) * w + x
            rSum += r[idx]; gSum += g[idx]; bSum += b[idx]
        }
        for (y in 0 until h) {
            pix[y * w + x] = (0xff shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
            val i1 = (y + radius + 1).coerceAtMost(hm) * w + x
            val i2 = (y - radius).coerceAtLeast(0) * w + x
            rSum += r[i1] - r[i2]; gSum += g[i1] - g[i2]; bSum += b[i1] - b[i2]
        }
    }
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    out.setPixels(pix, 0, w, 0, 0, w, h)
    return out
}
