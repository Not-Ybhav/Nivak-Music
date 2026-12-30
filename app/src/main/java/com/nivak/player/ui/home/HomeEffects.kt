/*
 * NivakPlayer — Complete 14-Style Dynamic Ambient Home Background Engine
 * Adapted from YumaPlayer (https://github.com/MuwMx/YumaPlayer, GNU GPL-3.0).
 */

package com.nivak.player.ui.home

import android.content.Context
import android.graphics.RuntimeShader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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
private fun rememberParallaxTilt(enabled: Boolean): Pair<State<Float>, State<Float>> {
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

    DisposableEffect(enabled, context) {
        if (!enabled) return@DisposableEffect onDispose {}
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accel = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sm == null || accel == null) return@DisposableEffect onDispose {}
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val tx = (-event.values[0] / 9.81f).coerceIn(-0.6f, 0.6f)
                val ty = ((event.values[1] - 4.5f) / 9.81f).coerceIn(-0.6f, 0.6f)
                targetFlow.value = Offset(tx, ty)
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        runCatching { sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI) }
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

    val tokens = NivakThemeTokens.colors
    val songPalette = LocalDynamicSongPalette.current
    val prefersReducedMotion = LocalPrefersReducedMotion.current
    val isStarted = rememberIsAppStarted()

    val primary by animateColorAsState(songPalette.getOrElse(0) { tokens.accent }, tween(750), label = "hbg_p")
    val secondary by animateColorAsState(songPalette.getOrElse(1) { tokens.accentSoft }, tween(750), label = "hbg_s")
    val tertiary by animateColorAsState(songPalette.getOrElse(2) { tokens.accent.copy(alpha = 0.7f) }, tween(750), label = "hbg_t")
    val (tiltXState, tiltYState) = rememberParallaxTilt(enabled = parallaxEnabled && !prefersReducedMotion && !isPaused)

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
    val shouldAnimate = isStarted && !prefersReducedMotion && !isPaused && style != HomeBackgroundStyle.TONAL
    val currentStyle by rememberUpdatedState(style)
    LaunchedEffect(shouldAnimate) {
        if (!shouldAnimate) return@LaunchedEffect
        var lastNanos = 0L
        while (isActive) {
            withFrameNanos { nanos ->
                val dt = if (lastNanos == 0L) 0.016f else ((nanos - lastNanos) / 1e9f).coerceAtMost(0.05f)
                lastNanos = nanos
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
                val c = Offset(w * 0.5f + tx * 16.dp.toPx(), h * 0.08f + ty * 16.dp.toPx())
                drawCircle(
                    brush = Brush.radialGradient(
                        0f to primary.copy(alpha = 0.42f * intensity),
                        0.45f to secondary.copy(alpha = 0.16f * intensity),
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
                for (p in dustPool) {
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
                for (p in snowPool) {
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
                for (p in starPool) {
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
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && lavaShader != null) {
                    val blobArr = FloatArray(32)
                    val colorArr = FloatArray(32)
                    val palette = arrayOf(primary, secondary, tertiary)
                    for (i in 0 until 8) {
                        val prog = (t * (0.045f + i * 0.008f) + i * 0.13f) % 1f
                        val bx = w * (0.14f + (i % 4) * 0.24f) + sin(t * 0.6f + i) * w * 0.06f + tx * 16.dp.toPx()
                        val by = h * (1.15f - prog * 1.3f)
                        val br = unit * (0.13f + (i % 3) * 0.04f)
                        blobArr[i * 4] = bx
                        blobArr[i * 4 + 1] = by
                        blobArr[i * 4 + 2] = br
                        blobArr[i * 4 + 3] = 1.25f
                        val argb = palette[i % 3].toArgb()
                        colorArr[i * 4] = ((argb ushr 16) and 0xFF) / 255f
                        colorArr[i * 4 + 1] = ((argb ushr 8) and 0xFF) / 255f
                        colorArr[i * 4 + 2] = (argb and 0xFF) / 255f
                        colorArr[i * 4 + 3] = 1f
                    }
                    lavaShader.setFloatUniform("blobs", blobArr)
                    lavaShader.setFloatUniform("colors", colorArr)
                    lavaShader.setFloatUniform("alpha", (0.28f * intensity).coerceIn(0f, 0.5f))
                    drawRect(ShaderBrush(lavaShader))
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
                for (i in 0 until 4) {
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
                    for (p in snowPool) {
                        val sx = ((p.x * w + sin(p.phase) * 12.dp.toPx()) % w + w) % w
                        val sy = p.y * h
                        drawCircle(snowTint.copy(alpha = (p.alpha * intensity * 1.1f).coerceIn(0f, 0.72f)), radius = p.sizeDp.dp.toPx(), center = Offset(sx, sy))
                    }
                }
            }

            HomeBackgroundStyle.SIGNAL_FLOW -> {
                val step = (if (unit < 180f) 7.dp else 14.dp).toPx().coerceAtLeast(4f)
                val dotR = (if (unit < 180f) 1.1.dp else 1.9.dp).toPx()
                val cols = (w / step).toInt().coerceAtLeast(1)
                val rows = 6
                val rowSpacing = h / (rows + 1)
                val amp = (if (unit < 180f) 5.dp else 16.dp).toPx()
                val speed = 2.6f
                for (row in 0 until rows) {
                    val baseY = rowSpacing * (row + 1)
                    for (col in 0..cols) {
                        val x = col * step + step * 0.5f
                        val wave = sin(col * 0.35f + t * speed + row * 0.75f)
                        val y = baseY + wave * amp + ty * 8.dp.toPx()
                        val a = ((0.24f + 0.28f * ((wave + 1f) * 0.5f)) * intensity * 1.25f).coerceIn(0f, 0.85f)
                        drawCircle(primary.copy(alpha = a), radius = dotR, center = Offset(x, y))
                    }
                }
            }

            HomeBackgroundStyle.DOT_GRID -> {
                val step = (if (unit < 180f) 9.dp else 18.dp).toPx().coerceAtLeast(4f)
                val baseDotR = (if (unit < 180f) 1.0.dp else 1.5.dp).toPx()
                val baseAlpha = (0.14f * intensity).coerceIn(0f, 0.38f)
                val waveAlpha = (0.62f * intensity).coerceIn(0f, 0.85f)
                val phase = t * 1.15f
                var rowIdx = 0
                var y = step * 0.5f
                while (y < h) {
                    var colIdx = 0
                    var x = step * 0.5f
                    while (x < w) {
                        val wave = sin(colIdx * 0.22f + rowIdx * 0.18f - phase)
                        val hl = ((wave - 0.55f) * 2.2222223f).coerceIn(0f, 1f)
                        val col = if (hl > 0.05f) primary.copy(alpha = baseAlpha + (waveAlpha - baseAlpha) * hl) else snowTint.copy(alpha = baseAlpha)
                        drawCircle(
                            color = col,
                            radius = baseDotR * (1f + hl * 0.65f),
                            center = Offset(x + tx * 8.dp.toPx(), y + ty * 8.dp.toPx())
                        )
                        x += step
                        colIdx++
                    }
                    y += step
                    rowIdx++
                }
            }
        }
    }
}
