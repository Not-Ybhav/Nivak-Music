package com.nivak.player.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivak.player.ui.theme.LocalPrefersReducedMotion
import com.nivak.player.ui.theme.pressableScale
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val DefaultHeartPink = Color(0xFFFF4D6D)

private data class FloatingHeartSpec(
    val xDriftDp: Float,
    val yRiseDp: Float,
    val swayAmpDp: Float,
    val swayFreq: Float,
    val sizeDp: Float,
    val startDelay: Float,
    val tiltDeg: Float,
)

private data class ShatterSparkSpec(
    val vxDp: Float,
    val vyDp: Float,
    val gravityDp: Float,
    val sizeDp: Float,
    val alphaPeak: Float,
)

private val LikeBurstHearts = listOf(
    FloatingHeartSpec(-9f, 38f, 4.5f, 2.2f, 9.5f, 0.00f, -14f),
    FloatingHeartSpec(10f, 44f, 5.0f, 2.6f, 8.0f, 0.05f, 16f),
    FloatingHeartSpec(-2f, 49f, 3.8f, 2.0f, 10.5f, 0.09f, -6f),
    FloatingHeartSpec(14f, 34f, 4.0f, 2.4f, 7.2f, 0.13f, 22f),
    FloatingHeartSpec(-13f, 33f, 3.5f, 2.1f, 7.6f, 0.16f, -20f),
    FloatingHeartSpec(4f, 41f, 4.2f, 2.3f, 6.8f, 0.21f, 10f),
)

private val UnlikeSparks = listOf(
    ShatterSparkSpec(-18f, -6f, 44f, 2.6f, 0.92f),
    ShatterSparkSpec(19f, -5f, 46f, 2.5f, 0.90f),
    ShatterSparkSpec(-10f, 4f, 52f, 2.1f, 0.85f),
    ShatterSparkSpec(11f, 3f, 54f, 2.2f, 0.85f),
    ShatterSparkSpec(-24f, 2f, 48f, 1.9f, 0.78f),
    ShatterSparkSpec(24f, 1f, 48f, 1.8f, 0.78f),
    ShatterSparkSpec(-4f, 8f, 60f, 2.0f, 0.82f),
    ShatterSparkSpec(5f, 9f, 58f, 1.9f, 0.80f),
    ShatterSparkSpec(-14f, 12f, 55f, 1.7f, 0.74f),
    ShatterSparkSpec(15f, 11f, 55f, 1.7f, 0.74f),
)

private fun buildHeartPath(size: Float): Path {
    val w = size
    val h = size
    return Path().apply {
        moveTo(w * 0.5f, h * 0.90f)
        cubicTo(
            w * 0.16f, h * 0.66f,
            0f, h * 0.44f,
            0f, h * 0.29f
        )
        cubicTo(
            0f, h * 0.12f,
            w * 0.13f, h * 0.02f,
            w * 0.28f, h * 0.02f
        )
        cubicTo(
            w * 0.38f, h * 0.02f,
            w * 0.46f, h * 0.08f,
            w * 0.5f, h * 0.18f
        )
        cubicTo(
            w * 0.54f, h * 0.08f,
            w * 0.62f, h * 0.02f,
            w * 0.72f, h * 0.02f
        )
        cubicTo(
            w * 0.87f, h * 0.02f,
            w, h * 0.12f,
            w, h * 0.29f
        )
        cubicTo(
            w, h * 0.44f,
            w * 0.84f, h * 0.66f,
            w * 0.5f, h * 0.90f
        )
        close()
    }
}

private fun DrawScope.drawVectorHeart(
    center: Offset,
    sizePx: Float,
    color: Color,
    alpha: Float = 1f,
    rotationDeg: Float = 0f,
    scaleFactor: Float = 1f
) {
    if (alpha <= 0.01f || sizePx <= 0.5f || scaleFactor <= 0.02f) return
    val half = sizePx * 0.5f
    val path = buildHeartPath(sizePx)
    translate(left = center.x - half, top = center.y - half) {
        rotate(degrees = rotationDeg, pivot = Offset(half, half)) {
            scale(scaleX = scaleFactor, scaleY = scaleFactor, pivot = Offset(half, half)) {
                drawPath(path = path, color = color.copy(alpha = alpha.coerceIn(0f, 1f)))
            }
        }
    }
}

/**
 * Interactive Like/Unlike heart button matching the reference video:
 * - Liking (`false -> true`): spring pop + soft rising mini pink hearts floating upward.
 * - Unliking (`true -> false`): outline heart settles immediately while a split broken heart rises,
 *   cracks in two, tilts apart downward, and dissolves into pink spark particles.
 */
@Composable
fun AnimatedHeartLikeButton(
    songId: Long,
    isLiked: Boolean,
    onClick: () -> Unit,
    inactiveTint: Color,
    likedTint: Color = DefaultHeartPink,
    buttonSize: Dp = 36.dp,
    iconSize: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalPrefersReducedMotion.current
    var prevSongId by remember { mutableStateOf(songId) }
    var prevLiked by remember { mutableStateOf(isLiked) }
    var likeBurstNonce by remember { mutableIntStateOf(0) }
    var unlikeBurstNonce by remember { mutableIntStateOf(0) }

    val iconScale = remember { Animatable(1f) }
    val likeProgress = remember { Animatable(1f) }
    val unlikeProgress = remember { Animatable(1f) }

    LaunchedEffect(songId, isLiked) {
        if (prevSongId != songId) {
            prevSongId = songId
            prevLiked = isLiked
            iconScale.snapTo(1f)
            likeProgress.snapTo(1f)
            unlikeProgress.snapTo(1f)
            return@LaunchedEffect
        }
        if (prevLiked == isLiked) return@LaunchedEffect
        prevLiked = isLiked
        if (reducedMotion) {
            iconScale.snapTo(1f)
            return@LaunchedEffect
        }
        if (isLiked) {
            likeBurstNonce++
            launch {
                iconScale.snapTo(0.74f)
                iconScale.animateTo(
                    targetValue = 1.32f,
                    animationSpec = spring(dampingRatio = 0.42f, stiffness = 780f)
                )
                iconScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.65f, stiffness = 500f)
                )
            }
            launch {
                likeProgress.snapTo(0f)
                likeProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 760, easing = LinearEasing)
                )
            }
        } else {
            unlikeBurstNonce++
            launch {
                iconScale.snapTo(0.84f)
                iconScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.58f, stiffness = 560f)
                )
            }
            launch {
                unlikeProgress.snapTo(0f)
                unlikeProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 780, easing = LinearEasing)
                )
            }
        }
    }

    Box(
        modifier = modifier
            .size(buttonSize)
            .graphicsLayer { clip = false },
        contentAlignment = Alignment.Center
    ) {
        // Particle & split-heart burst canvas (renders unclipped above/around button)
        val showLikeParticles = likeBurstNonce > 0 && likeProgress.value < 0.99f
        val showUnlikeParticles = unlikeBurstNonce > 0 && unlikeProgress.value < 0.99f
        if (showLikeParticles || showUnlikeParticles) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { clip = false }
            ) {
                val center = Offset(size.width * 0.5f, size.height * 0.5f)
                if (showLikeParticles) {
                    val t = likeProgress.value.coerceIn(0f, 1f)
                    LikeBurstHearts.forEach { spec ->
                        val localT = ((t - spec.startDelay) / (1f - spec.startDelay)).coerceIn(0f, 1f)
                        if (localT > 0f) {
                            val easeOut = 1f - (1f - localT) * (1f - localT)
                            val alpha = when {
                                localT < 0.18f -> localT / 0.18f
                                localT < 0.55f -> 1f
                                else -> ((1f - localT) / 0.45f).coerceIn(0f, 1f)
                            } * 0.90f
                            val swayX = sin(localT * PI.toFloat() * spec.swayFreq) * spec.swayAmpDp.dp.toPx()
                            val px = center.x + spec.xDriftDp.dp.toPx() * easeOut + swayX
                            val py = center.y - 6.dp.toPx() - spec.yRiseDp.dp.toPx() * easeOut
                            val popScale = if (localT < 0.25f) 0.5f + 0.5f * (localT / 0.25f) else 1f - 0.22f * localT
                            drawVectorHeart(
                                center = Offset(px, py),
                                sizePx = spec.sizeDp.dp.toPx(),
                                color = likedTint,
                                alpha = alpha,
                                rotationDeg = spec.tiltDeg * (0.4f + 0.6f * localT),
                                scaleFactor = popScale
                            )
                        }
                    }
                }

                if (showUnlikeParticles) {
                    val t = unlikeProgress.value.coerceIn(0f, 1f)
                    val heartSz = (iconSize * 0.95f).toPx()
                    val halfSz = heartSz * 0.5f
                    val crackCenterY = center.y - 14.dp.toPx() + 26.dp.toPx() * (t * t)
                    val sepDist = (1f - (1f - t) * (1f - t)) * 18.dp.toPx()
                    val splitAlpha = when {
                        t < 0.15f -> 1f
                        t < 0.72f -> 1f - (t - 0.15f) / 0.68f
                        else -> 0f
                    }.coerceIn(0f, 1f)
                    val rot = t * 40f
                    val heartPath = buildHeartPath(heartSz)

                    if (splitAlpha > 0.01f) {
                        // Left broken half
                        translate(
                            left = center.x - halfSz - sepDist,
                            top = crackCenterY - halfSz
                        ) {
                            rotate(degrees = -rot, pivot = Offset(halfSz, halfSz)) {
                                clipRect(left = 0f, top = 0f, right = halfSz, bottom = heartSz) {
                                    drawPath(heartPath, likedTint.copy(alpha = splitAlpha))
                                }
                            }
                        }
                        // Right broken half
                        translate(
                            left = center.x - halfSz + sepDist,
                            top = crackCenterY - halfSz
                        ) {
                            rotate(degrees = rot, pivot = Offset(halfSz, halfSz)) {
                                clipRect(left = halfSz, top = 0f, right = heartSz, bottom = heartSz) {
                                    drawPath(heartPath, likedTint.copy(alpha = splitAlpha))
                                }
                            }
                        }
                    }

                    // Shatter sparks arcing outward & downward from split crack
                    val sparkProgress = ((t - 0.10f) / 0.90f).coerceIn(0f, 1f)
                    if (sparkProgress > 0f) {
                        val sparkAlphaFade = (1f - sparkProgress * sparkProgress).coerceIn(0f, 1f)
                        UnlikeSparks.forEach { sp ->
                            val sx = center.x + sp.vxDp.dp.toPx() * sparkProgress
                            val sy = crackCenterY + sp.vyDp.dp.toPx() * sparkProgress +
                                0.5f * sp.gravityDp.dp.toPx() * sparkProgress * sparkProgress
                            drawCircle(
                                color = likedTint.copy(alpha = sp.alphaPeak * sparkAlphaFade),
                                radius = sp.sizeDp.dp.toPx() * (1f - 0.35f * sparkProgress),
                                center = Offset(sx, sy)
                            )
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .pressableScale(pressedScale = 0.86f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isLiked) NivakModernIcons.HeartFilled else NivakModernIcons.HeartOutline,
                contentDescription = "Like",
                tint = if (isLiked) likedTint else inactiveTint,
                modifier = Modifier
                    .size(iconSize)
                    .graphicsLayer {
                        val s = iconScale.value
                        scaleX = s
                        scaleY = s
                    }
            )
        }
    }
}

private val HeartFlightEasing = CubicBezierEasing(0.22f, 0.72f, 0.25f, 1.0f)

/**
 * Full-screen overlay rendering the artwork double-tap pink heart + circular glow
 * blooming over the album art and smoothly flying down into the Heart button.
 */
@Composable
fun ArtworkDoubleTapHeartOverlay(
    triggerNonce: Long,
    artCenterInRoot: Offset?,
    heartCenterInRoot: Offset?,
    likedTint: Color = Color(0xFFFF6D8D),
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalPrefersReducedMotion.current
    val flight = remember { Animatable(1f) }
    var activeOrigin by remember { mutableStateOf<Offset?>(null) }
    var activeDest by remember { mutableStateOf<Offset?>(null) }
    var activeNonce by remember { mutableStateOf(0L) }

    LaunchedEffect(triggerNonce) {
        if (triggerNonce <= 0L || triggerNonce == activeNonce) return@LaunchedEffect
        val origin = artCenterInRoot ?: return@LaunchedEffect
        activeNonce = triggerNonce
        activeOrigin = origin
        activeDest = heartCenterInRoot
        if (reducedMotion) {
            flight.snapTo(1f)
            return@LaunchedEffect
        }
        flight.snapTo(0f)
        flight.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 720, easing = LinearEasing)
        )
    }

    val origin = activeOrigin
    if (origin == null || flight.value >= 0.995f) return

    Canvas(modifier = modifier.fillMaxSize()) {
        val t = flight.value.coerceIn(0f, 1f)
        val dest = activeDest ?: heartCenterInRoot

        // Phase 1 (0..0.42): center artwork bloom + radial halo pulse
        val bloomT = (t / 0.24f).coerceIn(0f, 1f)
        val bloomScale = FastOutSlowInEasing.transform(bloomT)
        val haloAlpha = when {
            t < 0.24f -> bloomT * 0.26f
            t < 0.56f -> ((0.56f - t) / 0.32f) * 0.26f
            else -> 0f
        }
        if (haloAlpha > 0.005f) {
            val haloR = 64.dp.toPx() * (0.85f + 0.22f * bloomScale)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = haloAlpha), Color.Transparent),
                    center = origin,
                    radius = haloR
                ),
                radius = haloR,
                center = origin
            )
            drawCircle(
                color = Color.White.copy(alpha = haloAlpha * 0.65f),
                radius = 52.dp.toPx() * (0.90f + 0.14f * bloomScale),
                center = origin
            )
        }

        // Phase 2 (0.42..1.0): fly & shrink smoothly into heart button anchor
        val flyLinear = ((t - 0.42f) / 0.58f).coerceIn(0f, 1f)
        val flyEased = HeartFlightEasing.transform(flyLinear)
        val curPos = if (dest != null && dest != Offset.Zero) {
            Offset(
                x = origin.x + (dest.x - origin.x) * flyEased,
                y = origin.y + (dest.y - origin.y) * flyEased - sin(flyEased * PI.toFloat()) * 14.dp.toPx()
            )
        } else {
            origin
        }

        val startHeartSize = 86.dp.toPx()
        val endHeartSize = if (dest != null && dest != Offset.Zero) 20.dp.toPx() else 68.dp.toPx()
        val curSize = (startHeartSize + (endHeartSize - startHeartSize) * flyEased) *
            (if (t < 0.24f) 0.55f + 0.52f * bloomScale else if (t < 0.36f) 1.07f - 0.07f * ((t - 0.24f) / 0.12f) else 1f)
        val heartAlpha = when {
            t < 0.12f -> t / 0.12f
            t < 0.84f -> 0.88f
            else -> ((1f - t) / 0.16f).coerceIn(0f, 1f) * 0.88f
        }

        drawVectorHeart(
            center = curPos,
            sizePx = curSize,
            color = likedTint,
            alpha = heartAlpha
        )
    }
}
