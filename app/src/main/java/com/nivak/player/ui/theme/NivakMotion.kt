package com.nivak.player.ui.theme

import android.animation.ValueAnimator
import android.app.ActivityManager
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Collections
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

val LocalHapticsEnabled = compositionLocalOf { true }
val LocalPrefersReducedMotion = compositionLocalOf { false }
val LocalStableStatusBarTopDp = compositionLocalOf { 0.dp }

/**
 * Returns the device's physical status bar height even when [WindowInsetsCompat.Type.statusBars]
 * is hidden via "Hide Status Bar", keeping top controls, 3-dot buttons, and Lyrics headers
 * anchored cleanly in place instead of jumping to the top bezel.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun rememberStableStatusBarTopDp(): Dp {
    val context = LocalContext.current
    val density = LocalDensity.current
    val visibleTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val ignoringTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val localCaptured = LocalStableStatusBarTopDp.current
    val dimenFloor = remember(context, density) {
        val resId = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        if (resId > 0) with(density) { context.resources.getDimensionPixelSize(resId).toDp() } else 0.dp
    }
    var highestObserved by remember { mutableStateOf(0.dp) }
    val liveBest = maxOf(visibleTop, ignoringTop, localCaptured, dimenFloor)
    if (liveBest > highestObserved) {
        highestObserved = liveBest
    }
    return maxOf(liveBest, highestObserved)
}

fun Modifier.stableStatusBarsPadding(): Modifier = composed {
    this.padding(top = rememberStableStatusBarTopDp())
}

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalAppSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalAppAnimatedScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * Lightweight zero-LookaheadScope cover origin registry for smooth cover-expand & exact-reverse
 * transitions without imposing double-pass Lookahead layout across lazy home/library feeds.
 */
object CoverFlightRegistry {
    data class Request(
        val id: Long,
        val fromRect: Rect,
        val toRect: Rect,
        val artworkUri: String?,
        val seed: String,
        val fromCornerDp: Float,
        val toCornerDp: Float
    )

    private val origins = java.util.Collections.synchronizedMap(
        object : LinkedHashMap<String, Rect>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Rect>?): Boolean = size > 64
        }
    )

    var activeRequest by mutableStateOf<Request?>(null)
    private var nextId = 1L

    fun registerOrigin(key: String, rect: Rect) {
        if (!rect.isEmpty && rect.width > 4f && rect.height > 4f) {
            origins[key] = rect
        }
    }

    fun launchOpen(key: String?, artworkUri: String?, seed: String, heroHeightPx: Float, rootWidthPx: Float) {
        if (key.isNullOrBlank() || heroHeightPx <= 1f || rootWidthPx <= 1f) return
        val from = origins[key] ?: return
        val to = Rect(0f, 0f, rootWidthPx, heroHeightPx)
        activeRequest = Request(
            id = nextId++,
            fromRect = from,
            toRect = to,
            artworkUri = artworkUri,
            seed = seed,
            fromCornerDp = 16f,
            toCornerDp = 0f
        )
    }

    fun launchClose(key: String?, artworkUri: String?, seed: String, heroHeightPx: Float, rootWidthPx: Float) {
        if (key.isNullOrBlank() || heroHeightPx <= 1f || rootWidthPx <= 1f) return
        val to = origins[key] ?: return
        val from = Rect(0f, 0f, rootWidthPx, heroHeightPx)
        activeRequest = Request(
            id = nextId++,
            fromRect = from,
            toRect = to,
            artworkUri = artworkUri,
            seed = seed,
            fromCornerDp = 0f,
            toCornerDp = 16f
        )
    }
}

/**
 * Observes the device's system animation scale (`ANIMATOR_DURATION_SCALE == 0f`) plus the
 * in-app Reduced Effects toggle so all app transitions honor reduced motion automatically.
 */
@Composable
fun rememberPrefersReducedMotion(appReducedEffects: Boolean = false): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var systemReduced by remember(context) {
        mutableStateOf(isSystemReducedMotion(context))
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START || event == Lifecycle.Event.ON_RESUME) {
                systemReduced = isSystemReducedMotion(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return appReducedEffects || systemReduced
}

private fun isSystemReducedMotion(context: android.content.Context): Boolean {
    val scale = runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }.getOrDefault(1f)
    return scale <= 0.01f || !ValueAnimator.areAnimatorsEnabled()
}

@Composable
fun Modifier.appSharedElement(key: String): Modifier {
    return this.onGloballyPositioned { coords ->
        CoverFlightRegistry.registerOrigin(key, coords.boundsInRoot())
    }
}

@Composable
fun Modifier.appSharedBounds(key: String): Modifier {
    return this.onGloballyPositioned { coords ->
        CoverFlightRegistry.registerOrigin(key, coords.boundsInRoot())
    }
}

/**
 * Tracks whether the host Lifecycle is currently at least STARTED so continuous
 * animations and frame loops automatically pause when the app is backgrounded
 * or the screen turns off (huge battery & thermal savings).
 */
@Composable
fun rememberIsAppStarted(): Boolean {
    val lifecycleOwner = LocalLifecycleOwner.current
    var isStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> isStarted = true
                Lifecycle.Event.ON_STOP -> isStarted = false
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return isStarted
}

/**
 * Detects low-RAM / entry-level Android devices so heavy blur & shader passes can
 * gracefully fall back without stuttering or running out of memory.
 */
@Composable
fun rememberIsLowRamDevice(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            context.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true
        }.getOrDefault(false)
    }
}

/**
 * Nivak global fluid motion language inspired by Obsidian Music & iOS Dynamic Island.
 */
object NivakMotion {
    val JellySpring = spring<Float>(dampingRatio = 0.62f, stiffness = 320f)
    val JellySpringDp = spring<Dp>(dampingRatio = 0.65f, stiffness = 340f)
    val JellySpringOffset = spring<IntOffset>(dampingRatio = 0.68f, stiffness = 340f)

    val SoftSpring = spring<Float>(dampingRatio = 0.78f, stiffness = 420f)
    val SnappySpring = spring<Float>(dampingRatio = 0.70f, stiffness = 580f)
    val SnappySpringDp = spring<Dp>(dampingRatio = 0.72f, stiffness = 580f)
    val BounceSpring = spring<Float>(dampingRatio = 0.56f, stiffness = 420f)
    val SmoothSpring = spring<Float>(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium)

    // Unified subtle motion timings (200–350ms) across tabs, detail pages, player, menus, and lists
    const val TabMs = 240
    const val PageMs = 300
    const val PlayerMorphMs = 300
    const val MenuMs = 250
    const val ListItemMs = 240

    const val FastMs = 180
    const val MediumMs = 260
    const val SlowMs = 340
    const val TapSquishScale = 0.96f

    val FluidEasing = CubicBezierEasing(0.28f, 0.0f, 0.16f, 1.0f)

    val MenuSpring = spring<Float>(
        dampingRatio = 0.80f,
        stiffness = 460f,
        visibilityThreshold = 0.001f
    )
    val PlayerSpring = spring<Float>(
        dampingRatio = 0.88f,
        stiffness = 520f,
        visibilityThreshold = 0.001f
    )

    @OptIn(ExperimentalSharedTransitionApi::class)
    val AppSharedBoundsTransform: BoundsTransform = BoundsTransform { _, _ ->
        tween(PageMs, easing = FluidEasing)
    }

    fun <T> tabTween() = tween<T>(TabMs, easing = FluidEasing)
    fun <T> pageTween() = tween<T>(PageMs, easing = FluidEasing)
    fun <T> fastTween() = tween<T>(FastMs, easing = FastOutSlowInEasing)
    fun <T> mediumTween() = tween<T>(MediumMs, easing = FluidEasing)
    fun <T> slowTween() = tween<T>(SlowMs, easing = FluidEasing)
}

/**
 * Smooth edge-fade modifier (uses DstIn blending in an offscreen layer).
 */
fun Modifier.fadingEdge(brush: Brush): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        drawRect(brush = brush, blendMode = BlendMode.DstIn)
    }

/**
 * Tactile spring squish + optional subtle haptic tick on press without blocking scroll gestures.
 */
fun Modifier.pressableScale(
    pressedScale: Float = NivakMotion.TapSquishScale,
    enabled: Boolean = true
): Modifier = composed {
    val prefersReducedMotion = LocalPrefersReducedMotion.current
    var isPressed by remember { mutableStateOf(false) }
    val haptics = rememberNivakHaptics()

    val scale by animateFloatAsState(
        targetValue = if (enabled && isPressed && !prefersReducedMotion) pressedScale.coerceIn(0.84f, 1f) else 1f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 520f),
        label = "pressable_scale"
    )
    val safeScale = if (prefersReducedMotion || scale.isNaN() || scale <= 0f) 1f else scale.coerceIn(0.84f, 1.08f)

    this
        .graphicsLayer {
            scaleX = safeScale
            scaleY = safeScale
        }
        .pointerInput(enabled, haptics) {
            if (!enabled) {
                isPressed = false
                return@pointerInput
            }
            awaitEachGesture {
                try {
                    awaitFirstDown(requireUnconsumed = false)
                    isPressed = true
                    haptics.tick()
                    waitForUpOrCancellation()
                    isPressed = false
                } catch (_: Throwable) {
                    isPressed = false
                } finally {
                    isPressed = false
                }
            }
        }
}

/**
 * Playful Material 3 Expressive squishy pop + cheeky tilt wiggle for primary collection
 * action buttons (Play, Shuffle, Save/Subscribe). Compresses wide on touch and bursts into
 * a bouncy spring pop + elastic left-right wiggle on release without stealing clicks.
 */
fun Modifier.expressivePopWiggle(
    enabled: Boolean = true
): Modifier = composed {
    val prefersReducedMotion = LocalPrefersReducedMotion.current
    val scaleXAnim = remember { Animatable(1f) }
    val scaleYAnim = remember { Animatable(1f) }
    val rotAnim = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = rememberNivakHaptics()

    this
        .graphicsLayer {
            scaleX = if (prefersReducedMotion) 1f else scaleXAnim.value.coerceIn(0.80f, 1.24f)
            scaleY = if (prefersReducedMotion) 1f else scaleYAnim.value.coerceIn(0.80f, 1.24f)
            rotationZ = if (prefersReducedMotion) 0f else rotAnim.value
        }
        .pointerInput(enabled, haptics, prefersReducedMotion) {
            if (!enabled || prefersReducedMotion) return@pointerInput
            awaitEachGesture {
                try {
                    awaitFirstDown(requireUnconsumed = false)
                    haptics.tick()
                    scope.launch {
                        scaleXAnim.animateTo(1.07f, spring(dampingRatio = 0.6f, stiffness = 620f))
                    }
                    scope.launch {
                        scaleYAnim.animateTo(0.89f, spring(dampingRatio = 0.6f, stiffness = 620f))
                    }
                    scope.launch {
                        rotAnim.animateTo(-4.5f, spring(dampingRatio = 0.55f, stiffness = 540f))
                    }
                    val released = waitForUpOrCancellation()
                    if (released != null) {
                        haptics.click()
                        scope.launch {
                            scaleXAnim.snapTo(1.13f)
                            scaleXAnim.animateTo(1f, spring(dampingRatio = 0.36f, stiffness = 420f))
                        }
                        scope.launch {
                            scaleYAnim.snapTo(0.88f)
                            scaleYAnim.animateTo(1f, spring(dampingRatio = 0.36f, stiffness = 420f))
                        }
                        scope.launch {
                            rotAnim.animateTo(6.5f, spring(dampingRatio = 0.45f, stiffness = 680f))
                            rotAnim.animateTo(-4.0f, spring(dampingRatio = 0.50f, stiffness = 620f))
                            rotAnim.animateTo(0f, spring(dampingRatio = 0.42f, stiffness = 360f))
                        }
                    } else {
                        scope.launch { scaleXAnim.animateTo(1f, NivakMotion.SnappySpring) }
                        scope.launch { scaleYAnim.animateTo(1f, NivakMotion.SnappySpring) }
                        scope.launch { rotAnim.animateTo(0f, NivakMotion.SnappySpring) }
                    }
                } catch (_: Throwable) {
                    scope.launch { scaleXAnim.snapTo(1f) }
                    scope.launch { scaleYAnim.snapTo(1f) }
                    scope.launch { rotAnim.snapTo(0f) }
                }
            }
        }
}

/**
 * Theme-aware frosted glass surface with delicate top-down specular hairline border.
 */
fun Modifier.obsidianGlass(
    shape: Shape = RoundedCornerShape(24.dp),
    tintColor: Color? = null,
    alpha: Float = 0.78f,
    borderAlpha: Float = 0.14f,
    highlightColor: Color? = null
): Modifier = composed {
    val tokens = NivakThemeTokens.colors
    val base = tintColor ?: tokens.glassSurface
    val borderTint = highlightColor ?: if (tokens.isDark) Color.White else Color.Black
    val topAlpha = (alpha + if (tokens.isDark) 0.06f else 0.10f).coerceAtMost(0.96f)

    this
        .clip(shape)
        .background(
            Brush.verticalGradient(
                colors = listOf(
                    base.copy(alpha = topAlpha),
                    base.copy(alpha = alpha)
                )
            )
        )
        .border(
            width = 0.75.dp,
            brush = Brush.verticalGradient(
                colors = listOf(
                    borderTint.copy(alpha = if (tokens.isDark) borderAlpha * 1.25f else borderAlpha * 0.6f),
                    borderTint.copy(alpha = if (tokens.isDark) borderAlpha * 0.28f else borderAlpha * 0.25f)
                )
            ),
            shape = shape
        )
}

/**
 * Fluid, ultra-responsive spring morph between Play and Pause icons.
 */
@Composable
fun AnimatedPlayPauseButton(
    isPlaying: Boolean,
    tint: Color,
    size: Dp = 28.dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    haloColor: Color = tint,
    containerColor: Color = Color.Transparent,
    borderWidth: Dp = 0.dp,
    borderColor: Color = Color.Transparent
) {
    val prefersReducedMotion = LocalPrefersReducedMotion.current
    val haptics = rememberNivakHaptics()
    val scope = rememberCoroutineScope()
    val pressScale = remember { Animatable(1f) }
    val haloScale = remember { Animatable(0.75f) }
    val haloAlpha = remember { Animatable(0f) }

    fun triggerPulse() {
        if (prefersReducedMotion) return
        scope.launch {
            haloAlpha.snapTo(0.24f)
            haloScale.snapTo(0.76f)
            launch {
                haloScale.animateTo(1.16f, spring(dampingRatio = 0.68f, stiffness = 560f))
            }
            haloAlpha.animateTo(0f, tween(300, easing = FastOutSlowInEasing))
        }
    }

    Box(
        modifier = modifier
            .then(
                if (containerColor != Color.Transparent) {
                    Modifier.background(containerColor, CircleShape)
                } else Modifier
            )
            .then(
                if (borderWidth > 0.dp && borderColor != Color.Transparent) {
                    Modifier.border(borderWidth, borderColor, CircleShape)
                } else Modifier
            )
            .graphicsLayer {
                val s = if (prefersReducedMotion) 1f else pressScale.value
                scaleX = s
                scaleY = s
            }
            .pointerInput(haptics, prefersReducedMotion) {
                awaitEachGesture {
                    try {
                        awaitFirstDown(requireUnconsumed = false)
                        haptics.tick()
                        if (!prefersReducedMotion) {
                            scope.launch {
                                pressScale.animateTo(0.84f, spring(dampingRatio = 0.72f, stiffness = 820f))
                            }
                            scope.launch {
                                haloAlpha.snapTo(0.18f)
                                haloScale.snapTo(0.82f)
                            }
                        }
                        waitForUpOrCancellation()
                    } finally {
                        if (!prefersReducedMotion) {
                            scope.launch {
                                pressScale.animateTo(1f, spring(dampingRatio = 0.56f, stiffness = 680f))
                            }
                            scope.launch {
                                haloAlpha.animateTo(0f, tween(240, easing = FastOutSlowInEasing))
                            }
                        }
                    }
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    triggerPulse()
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        if (haloAlpha.value > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val s = haloScale.value
                        scaleX = s
                        scaleY = s
                        alpha = haloAlpha.value
                    }
                    .clip(CircleShape)
                    .background(haloColor)
            )
        }
        AnimatedPlayPauseGlyph(
            isPlaying = isPlaying,
            tint = tint,
            size = size
        )
    }
}

@Composable
fun AnimatedPlayPauseGlyph(
    isPlaying: Boolean,
    tint: Color,
    size: Dp = 28.dp,
    modifier: Modifier = Modifier
) {
    val punchScale = remember { Animatable(1f) }
    var firstMount by remember { mutableStateOf(true) }
    LaunchedEffect(isPlaying) {
        if (firstMount) {
            firstMount = false
            return@LaunchedEffect
        }
        punchScale.snapTo(0.80f)
        punchScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.56f, stiffness = 760f)
        )
    }

    AnimatedContent(
        targetState = isPlaying,
        transitionSpec = {
            (scaleIn(
                initialScale = 0.54f,
                animationSpec = spring(dampingRatio = 0.60f, stiffness = 760f)
            ) + fadeIn(tween(95, easing = FastOutSlowInEasing))) togetherWith
                (scaleOut(
                    targetScale = 0.54f,
                    animationSpec = tween(85, easing = FastOutSlowInEasing)
                ) + fadeOut(tween(80, easing = FastOutSlowInEasing)))
        },
        label = "play_pause_morph",
        modifier = modifier.graphicsLayer {
            val s = punchScale.value
            scaleX = s
            scaleY = s
        }
    ) { playing ->
        Icon(
            imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = if (playing) "Pause" else "Play",
            tint = tint,
            modifier = Modifier.size(size)
        )
    }
}

/**
 * Directional elastic skip glyph/button: reacts on frame 0 with an immediate directional
 * nudge + squeeze-bounce + soft halo bloom toward the track change while invoking [onClick] immediately.
 */
@Composable
fun AnimatedSkipGlyph(
    icon: ImageVector,
    contentDescription: String?,
    triggerCount: Int,
    isNext: Boolean,
    tint: Color,
    iconSize: Dp,
    modifier: Modifier = Modifier
) {
    val nudgePx = remember { Animatable(0f) }
    val squeeze = remember { Animatable(1f) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val dirSign = if (isNext) 1f else -1f

    LaunchedEffect(triggerCount) {
        if (triggerCount <= 0) return@LaunchedEffect
        val kick = with(density) { 8.5.dp.toPx() } * dirSign
        launch {
            squeeze.snapTo(0.78f)
            squeeze.animateTo(1f, spring(dampingRatio = 0.52f, stiffness = 780f))
        }
        nudgePx.snapTo(kick)
        nudgePx.animateTo(0f, spring(dampingRatio = 0.56f, stiffness = 680f))
    }

    Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier
            .size(iconSize)
            .graphicsLayer {
                translationX = nudgePx.value
                val s = squeeze.value
                scaleX = s
                scaleY = s
            }
    )
}

@Composable
fun AnimatedSkipButton(
    isNext: Boolean,
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    iconSize: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val prefersReducedMotion = LocalPrefersReducedMotion.current
    val haptics = rememberNivakHaptics()
    val scope = rememberCoroutineScope()
    var skipNonce by remember { mutableIntStateOf(0) }
    val pressScale = remember { Animatable(1f) }
    val haloScale = remember { Animatable(0.72f) }
    val haloAlpha = remember { Animatable(0f) }

    Box(
        modifier = modifier
            .graphicsLayer {
                val s = if (prefersReducedMotion) 1f else pressScale.value
                scaleX = s
                scaleY = s
            }
            .pointerInput(haptics, prefersReducedMotion) {
                awaitEachGesture {
                    try {
                        awaitFirstDown(requireUnconsumed = false)
                        haptics.tick()
                        if (!prefersReducedMotion) {
                            scope.launch {
                                pressScale.animateTo(0.84f, spring(dampingRatio = 0.72f, stiffness = 840f))
                            }
                            scope.launch {
                                haloAlpha.snapTo(0.18f)
                                haloScale.snapTo(0.78f)
                            }
                        }
                        waitForUpOrCancellation()
                    } finally {
                        if (!prefersReducedMotion) {
                            scope.launch {
                                pressScale.animateTo(1f, spring(dampingRatio = 0.56f, stiffness = 700f))
                            }
                            scope.launch {
                                haloAlpha.animateTo(0f, tween(240, easing = FastOutSlowInEasing))
                            }
                        }
                    }
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    skipNonce++
                    if (!prefersReducedMotion) {
                        scope.launch {
                            haloAlpha.snapTo(0.24f)
                            haloScale.snapTo(0.72f)
                            launch {
                                haloScale.animateTo(1.16f, spring(dampingRatio = 0.68f, stiffness = 560f))
                            }
                            haloAlpha.animateTo(0f, tween(300, easing = FastOutSlowInEasing))
                        }
                    }
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        if (haloAlpha.value > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val s = haloScale.value
                        scaleX = s
                        scaleY = s
                        alpha = haloAlpha.value
                    }
                    .clip(CircleShape)
                    .background(tint)
            )
        }
        AnimatedSkipGlyph(
            icon = icon,
            contentDescription = contentDescription,
            triggerCount = skipNonce,
            isNext = isNext,
            tint = tint,
            iconSize = iconSize
        )
    }
}

// ── 4-Color Fluid Mesh Shader (adapted from Obsidian Music's AnimatedMeshBackground) ─────────

private const val FLUID_MESH_AGSL = """
    uniform float2 resolution;
    uniform float time;
    layout(color) uniform half4 color1;
    layout(color) uniform half4 color2;
    layout(color) uniform half4 color3;
    layout(color) uniform half4 color4;

    half4 main(in float2 fragCoord) {
        float2 uv = fragCoord / resolution.xy;
        float2 p = uv * 2.0 - 1.0;

        p.x += sin(time * 0.36 + p.y * 2.0) * 0.42;
        p.y += cos(time * 0.44 + p.x * 2.4) * 0.42;
        p.x += cos(time * 0.24 + p.y * 1.5) * 0.22;

        float d1 = length(p - float2(-0.80 + sin(time * 0.52) * 0.34, -0.78 + cos(time * 0.42) * 0.32));
        float d2 = length(p - float2(0.80 + cos(time * 0.62) * 0.34, -0.76 + sin(time * 0.50) * 0.32));
        float d3 = length(p - float2(-0.78 + cos(time * 0.68) * 0.32, 0.80 + sin(time * 0.56) * 0.32));
        float d4 = length(p - float2(0.80 + sin(time * 0.44) * 0.34, 0.78 + cos(time * 0.64) * 0.32));

        float a1 = d1 + 0.10;
        float a2 = d2 + 0.10;
        float a3 = d3 + 0.10;
        float a4 = d4 + 0.10;
        float w1 = 1.0 / (a1 * a1);
        float w2 = 1.0 / (a2 * a2);
        float w3 = 1.0 / (a3 * a3);
        float w4 = 1.0 / (a4 * a4);

        float sum = w1 + w2 + w3 + w4;
        return (color1 * w1 + color2 * w2 + color3 * w3 + color4 * w4) / sum;
    }
"""

private val meshPaletteCache: MutableMap<String, List<Color>> = Collections.synchronizedMap(
    object : LinkedHashMap<String, List<Color>>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Color>>?): Boolean = size > 128
    }
)

private val DEFAULT_DARK_MESH = listOf(
    Color(0xFF2B2D3C), Color(0xFF474A60), Color(0xFF1B1C26), Color(0xFF0E0F14)
)

private val DEFAULT_LIGHT_MESH = listOf(
    Color(0xFFE7E9F2), Color(0xFFDDE2F0), Color(0xFFF3F1F6), Color(0xFFF7F8FC)
)

private fun extractAccurateMeshPalette(bitmap: Bitmap): List<Color> {
    val palette = Palette.from(bitmap)
        .maximumColorCount(32)
        .clearFilters()
        .generate()
    val swatches = palette.swatches
    if (swatches.isEmpty()) return DEFAULT_DARK_MESH

    val totalPop = swatches.sumOf { it.population.toLong() }.coerceAtLeast(1L)
    val weightedSat = swatches.sumOf { (it.hsl[1] * it.population).toDouble() } / totalPop
    val maxSat = swatches.maxOfOrNull { it.hsl[1] } ?: 0f

    // Monochrome / B&W artwork -> silver mist, slate, steel & onyx
    if (weightedSat < 0.08 && maxSat < 0.14) {
        val sortedByL = swatches.sortedBy { it.hsl[2] }
        val minL = sortedByL.first().hsl[2]
        val maxL = sortedByL.last().hsl[2]
        fun pick(targetL: Float): Color = Color(
            sortedByL.minByOrNull { abs(it.hsl[2] - targetL) }?.rgb
                ?: ColorUtils.HSLToColor(floatArrayOf(0f, 0f, targetL))
        )
        return listOf(
            pick((maxL * 0.85f).coerceIn(0.45f, 0.72f)),
            pick((minL + (maxL - minL) * 0.58f).coerceIn(0.32f, 0.52f)),
            pick((minL + (maxL - minL) * 0.28f).coerceIn(0.18f, 0.34f)),
            pick((minL * 1.1f).coerceIn(0.08f, 0.16f))
        )
    }

    val ranked = swatches.sortedByDescending { swatch ->
        val sat = swatch.hsl[1]
        val light = swatch.hsl[2]
        val lightWeight = when {
            light < 0.08f -> 0.15f
            light > 0.92f -> 0.20f
            light in 0.22f..0.72f -> 1.0f
            else -> 0.65f
        }
        swatch.population * (sat * sat + 0.16f) * lightWeight
    }

    fun isDistinct(a: Int, b: Int): Boolean {
        val hsl1 = FloatArray(3).also { ColorUtils.colorToHSL(a, it) }
        val hsl2 = FloatArray(3).also { ColorUtils.colorToHSL(b, it) }
        val hueDiff = abs(hsl1[0] - hsl2[0]).let { min(it, 360f - it) }
        val lightDiff = abs(hsl1[2] - hsl2[2])
        return hueDiff >= 26f || (hueDiff >= 14f && lightDiff >= 0.20f) || lightDiff >= 0.30f
    }

    val chosen = mutableListOf<Int>()
    val hero = ranked.firstOrNull()?.rgb
        ?: palette.dominantSwatch?.rgb
        ?: palette.vibrantSwatch?.rgb
        ?: 0xFF282040.toInt()
    chosen.add(hero)

    for (s in ranked) {
        if (chosen.all { isDistinct(it, s.rgb) }) {
            chosen.add(s.rgb)
            if (chosen.size == 4) break
        }
    }

    val baseHsl = FloatArray(3).also { ColorUtils.colorToHSL(hero, it) }
    while (chosen.size < 4) {
        when (chosen.size) {
            1 -> chosen.add(
                ColorUtils.HSLToColor(
                    floatArrayOf(
                        baseHsl[0],
                        baseHsl[1].coerceAtLeast(0.36f),
                        (baseHsl[2] + 0.20f).coerceIn(0.40f, 0.68f)
                    )
                )
            )
            2 -> {
                val secHsl = FloatArray(3).also { ColorUtils.colorToHSL(chosen[1], it) }
                chosen.add(
                    ColorUtils.HSLToColor(
                        floatArrayOf(
                            (secHsl[0] + 24f) % 360f,
                            secHsl[1].coerceIn(0.32f, 0.78f),
                            (secHsl[2] * 0.72f).coerceIn(0.18f, 0.42f)
                        )
                    )
                )
            }
            3 -> chosen.add(
                ColorUtils.HSLToColor(
                    floatArrayOf(baseHsl[0], baseHsl[1].coerceIn(0.24f, 0.62f), 0.12f)
                )
            )
        }
    }
    return chosen.map { Color(it) }
}

internal fun computeSoftenedHsl(
    hue: Float,
    saturation: Float,
    lightness: Float,
    isDark: Boolean,
    slotIndex: Int
): Triple<Float, Float, Float> {
    var h = ((hue % 360f) + 360f) % 360f
    // Guide harsh lime / pure green hues (72°..136°) toward refined emerald / teal (148°..166°)
    if (h in 72f..136f && saturation > 0.14f) {
        val progress = ((h - 72f) / (136f - 72f)).coerceIn(0f, 1f)
        val targetEmeraldTeal = 148f + progress * 18f
        val shiftWeight = ((saturation - 0.14f) / 0.36f).coerceIn(0f, 1f) * 0.80f
        h += (targetEmeraldTeal - h) * shiftWeight
    }

    val maxDarkSat = when {
        h in 44f..72f -> 0.44f    // tame harsh yellows
        h in 130f..178f -> 0.48f  // velvety emerald / teal
        h in 300f..355f -> 0.50f  // soft dusty rose / blush instead of neon pink
        else -> 0.56f
    }

    return if (isDark) {
        val targetSat = (saturation * 0.74f).coerceAtMost(maxDarkSat)
        val targetLight = when (slotIndex) {
            0 -> lightness.coerceIn(0.26f, 0.44f)
            1 -> lightness.coerceIn(0.19f, 0.33f)
            2 -> lightness.coerceIn(0.12f, 0.22f)
            else -> lightness.coerceIn(0.06f, 0.13f)
        }
        Triple(h, targetSat, targetLight)
    } else {
        val maxLightSat = if (h in 130f..178f || h in 300f..355f) 0.38f else 0.44f
        val targetSat = (saturation * 0.58f).coerceAtMost(maxLightSat)
        val targetLight = when (slotIndex) {
            0 -> lightness.coerceIn(0.74f, 0.86f)
            1 -> lightness.coerceIn(0.80f, 0.91f)
            2 -> lightness.coerceIn(0.86f, 0.95f)
            else -> lightness.coerceIn(0.92f, 0.98f)
        }
        Triple(h, targetSat, targetLight)
    }
}

/**
 * Softens harsh/neon extracted colors (shifting sharp yellow-greens & pure greens toward
 * emerald/teal and taming harsh pinks/magentas) while preserving rich gradient depth.
 */
internal fun softenPaletteColor(
    hue: Float,
    saturation: Float,
    lightness: Float,
    isDark: Boolean,
    slotIndex: Int
): Color {
    val (h, targetSat, targetLight) = computeSoftenedHsl(hue, saturation, lightness, isDark, slotIndex)
    return Color(ColorUtils.HSLToColor(floatArrayOf(h, targetSat, targetLight)))
}

private fun adaptColorForTheme(color: Color, isDark: Boolean, slotIndex: Int): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.toArgb(), hsl)
    return softenPaletteColor(hsl[0], hsl[1], hsl[2], isDark, slotIndex)
}

@Composable
private fun rememberMeshFrameIntervalMs(): Long {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return 33L
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(PowerManager::class.java) } ?: return 33L
    var status by remember(manager) { mutableIntStateOf(0) }
    DisposableEffect(manager) {
        val listener = PowerManager.OnThermalStatusChangedListener { status = it }
        val registered = runCatching { manager.addThermalStatusListener(listener) }.isSuccess
        onDispose { if (registered) runCatching { manager.removeThermalStatusListener(listener) } }
    }
    return when {
        status >= PowerManager.THERMAL_STATUS_SEVERE -> 100L
        status >= PowerManager.THERMAL_STATUS_MODERATE -> 66L
        else -> 33L
    }
}

@Composable
private fun rememberMeshTime(isActive: Boolean, intervalMs: Long): State<Float> {
    val time = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isActive, intervalMs) {
        if (!isActive || intervalMs <= 0L) return@LaunchedEffect
        var lastFrameMs = -1L
        while (true) {
            withInfiniteAnimationFrameMillis { frameMs ->
                if (lastFrameMs < 0L) lastFrameMs = frameMs
                val elapsed = frameMs - lastFrameMs
                if (elapsed >= intervalMs - 1L) {
                    time.floatValue += elapsed.coerceAtMost(100L) / 1000f
                    lastFrameMs = frameMs
                }
            }
        }
    }
    return time
}

/**
 * Living 4-color fluid ambient gradient backdrop (AGSL shader on API 33+, cached radial orbs below).
 * Extracts 4 harmonious tones from artwork via Coil singleton + LRU cache, smoothly morphs over 1400ms
 * without flashing black, pauses when app stops, and adapts seamlessly to Dark & Light themes!
 */
@Composable
fun AnimatedFluidArtworkBackdrop(
    artworkUri: String?,
    fallbackColors: List<Color>,
    isAnimating: Boolean = true,
    isDark: Boolean = NivakThemeTokens.colors.isDark,
    darkenOverlay: Float = 0.22f,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isLowRam = rememberIsLowRamDevice()

    var rawPalette by remember {
        mutableStateOf(
            artworkUri?.let { meshPaletteCache[it] }
                ?: if (isDark) DEFAULT_DARK_MESH else DEFAULT_LIGHT_MESH
        )
    }

    LaunchedEffect(artworkUri, fallbackColors, isDark) {
        if (artworkUri.isNullOrBlank()) {
            val base = if (fallbackColors.isNotEmpty()) fallbackColors else if (isDark) DEFAULT_DARK_MESH else DEFAULT_LIGHT_MESH
            val padded = List(4) { i -> base.getOrElse(i) { lerp(base.first(), if (isDark) Color.Black else Color.White, i * 0.22f) } }
            rawPalette = padded
            return@LaunchedEffect
        }
        val cached = meshPaletteCache[artworkUri]
        if (cached != null) {
            rawPalette = cached
            return@LaunchedEffect
        }
        val extracted = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(artworkUri)
                    .allowHardware(false)
                    .size(220)
                    .build()
                val result = context.imageLoader.execute(request) as? SuccessResult ?: return@runCatching null
                val bitmap = drawableToBitmapSafe(result.drawable) ?: return@runCatching null
                extractAccurateMeshPalette(bitmap).also { meshPaletteCache[artworkUri] = it }
            }.getOrNull()
        }
        if (extracted != null) {
            rawPalette = extracted
        }
    }

    val targetColors = remember(rawPalette, isDark) {
        List(4) { i -> adaptColorForTheme(rawPalette.getOrElse(i) { rawPalette.first() }, isDark, i) }
    }

    val morphSpec = tween<Color>(durationMillis = 1350, easing = CubicBezierEasing(0.35f, 0.0f, 0.25f, 1.0f))
    val c1 by animateColorAsState(targetColors[0], morphSpec, label = "fluid_c1")
    val c2 by animateColorAsState(targetColors[1], morphSpec, label = "fluid_c2")
    val c3 by animateColorAsState(targetColors[2], morphSpec, label = "fluid_c3")
    val c4 by animateColorAsState(targetColors[3], morphSpec, label = "fluid_c4")

    val isStarted = rememberIsAppStarted()
    val prefersReducedMotion = LocalPrefersReducedMotion.current
    val intervalMs = rememberMeshFrameIntervalMs()
    val time by rememberMeshTime(
        isStarted && isAnimating && !prefersReducedMotion,
        if (isLowRam) maxOf(intervalMs, 66L) else intervalMs
    )
    val baseFill = if (isDark) Color(0xFF040407) else Color(0xFFF6F7FB)

    val runtimeShader = remember(isLowRam) {
        if (!isLowRam && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            FluidMeshApi33.createShader(FLUID_MESH_AGSL)
        } else null
    }

    Box(modifier = modifier.fillMaxSize().background(baseFill)) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && runtimeShader != null) {
            val shaderBrush = remember(runtimeShader) { ShaderBrush(runtimeShader) }
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (size.width > 0f && size.height > 0f) {
                    val ok = FluidMeshApi33.updateUniforms(
                        shader = runtimeShader,
                        width = size.width,
                        height = size.height,
                        time = time,
                        c1 = c1.toArgb(),
                        c2 = c2.toArgb(),
                        c3 = c3.toArgb(),
                        c4 = c4.toArgb()
                    )
                    if (ok) {
                        val drawn = runCatching { drawRect(brush = shaderBrush) }.isSuccess
                        if (!drawn) {
                            drawRect(Brush.verticalGradient(listOf(c1, c2, c4)))
                        }
                    } else {
                        drawRect(Brush.verticalGradient(listOf(c1, c2, c4)))
                    }
                }
            }
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) return@Canvas
                val t = time
                val r = maxOf(w, h) * 0.92f
                drawRect(c4)
                val o1 = Offset(w * (0.28f + 0.36f * sin(t * 0.38f)), h * (0.26f + 0.28f * cos(t * 0.44f)))
                val o2 = Offset(w * (0.76f + 0.34f * cos(t * 0.48f)), h * (0.44f + 0.30f * sin(t * 0.32f)))
                val o3 = Offset(w * (0.42f - 0.32f * sin(t * 0.42f)), h * (0.78f - 0.26f * cos(t * 0.54f)))
                val o4 = Offset(w * (0.72f + 0.26f * sin(t * 0.30f)), h * (0.82f - 0.24f * sin(t * 0.46f)))
                drawCircle(Brush.radialGradient(listOf(c1.copy(alpha = 0.92f), Color.Transparent), o1, r), r, o1)
                drawCircle(Brush.radialGradient(listOf(c2.copy(alpha = 0.88f), Color.Transparent), o2, r), r, o2)
                drawCircle(Brush.radialGradient(listOf(c3.copy(alpha = 0.78f), Color.Transparent), o3, r), r, o3)
                drawCircle(Brush.radialGradient(listOf(c1.copy(alpha = 0.52f), Color.Transparent), o4, r * 0.82f), r * 0.82f, o4)
            }
        }

        // Subtle atmospheric legibility scrim (adapts to theme so lyrics & controls stay crisp)
        val scrimTop = if (isDark) Color.Black.copy(alpha = darkenOverlay * 0.75f) else Color.White.copy(alpha = darkenOverlay * 0.45f)
        val scrimMid = if (isDark) Color.Black.copy(alpha = darkenOverlay * 0.55f) else Color.White.copy(alpha = darkenOverlay * 0.25f)
        val scrimBot = if (isDark) Color.Black.copy(alpha = (darkenOverlay * 1.45f).coerceAtMost(0.58f)) else Color.White.copy(alpha = (darkenOverlay * 0.85f).coerceAtMost(0.45f))
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(scrimTop, scrimMid, scrimBot)))
        )
    }
}

private fun drawableToBitmapSafe(drawable: android.graphics.drawable.Drawable): Bitmap? {
    if (drawable is BitmapDrawable) {
        return drawable.bitmap?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }
    }
    return if (drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0) {
        runCatching { drawable.toBitmap() }.getOrNull()
    } else null
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object FluidMeshApi33 {
    fun createShader(agsl: String): android.graphics.Shader? =
        runCatching<android.graphics.Shader> { android.graphics.RuntimeShader(agsl) }.getOrNull()

    fun updateUniforms(
        shader: android.graphics.Shader,
        width: Float,
        height: Float,
        time: Float,
        c1: Int,
        c2: Int,
        c3: Int,
        c4: Int
    ): Boolean {
        val rt = shader as? android.graphics.RuntimeShader ?: return false
        if (width <= 0f || height <= 0f || !width.isFinite() || !height.isFinite()) return false
        return runCatching {
            rt.setFloatUniform("resolution", width, height)
            rt.setFloatUniform("time", if (time.isFinite()) time else 0f)
            rt.setColorUniform("color1", c1)
            rt.setColorUniform("color2", c2)
            rt.setColorUniform("color3", c3)
            rt.setColorUniform("color4", c4)
            true
        }.getOrDefault(false)
    }
}

/**
 * Legacy-compatible two-color drifting ambient mesh backdrop (now theme-aware!).
 */
@Composable
fun AnimatedMeshBackdrop(
    primaryColor: Color,
    secondaryColor: Color,
    baseColor: Color = NivakThemeTokens.colors.background,
    intensity: Float = 0.55f,
    modifier: Modifier = Modifier
) {
    val isDark = NivakThemeTokens.colors.isDark
    val adaptedPrimary = adaptColorForTheme(primaryColor, isDark, 0)
    val adaptedSecondary = adaptColorForTheme(secondaryColor, isDark, 1)
    val adaptedTertiary = lerp(adaptedPrimary, baseColor, 0.35f)
    val animP by animateColorAsState(adaptedPrimary, tween(900), label = "mesh_p")
    val animS by animateColorAsState(adaptedSecondary, tween(900), label = "mesh_s")
    val isStarted = rememberIsAppStarted()
    val time by rememberMeshTime(isActive = isStarted, intervalMs = 33L)

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(baseColor)
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val orb1 = Offset(w * (0.28f + 0.18f * cos(time * 0.4f)), h * (0.24f + 0.10f * sin(time * 0.35f)))
        val orb2 = Offset(w * (0.76f + 0.16f * sin(time * 0.32f)), h * (0.50f + 0.12f * cos(time * 0.28f)))
        val orb3 = Offset(w * (0.45f + 0.20f * cos(time * 0.45f + 1.4f)), h * (0.78f + 0.08f * sin(time * 0.36f)))

        drawRect(Brush.radialGradient(listOf(animP.copy(alpha = intensity * 0.9f), Color.Transparent), orb1, w * 0.95f))
        drawRect(Brush.radialGradient(listOf(animS.copy(alpha = intensity * 0.7f), Color.Transparent), orb2, w * 0.88f))
        drawRect(Brush.radialGradient(listOf(adaptedTertiary.copy(alpha = intensity * 0.42f), Color.Transparent), orb3, w * 0.82f))

        drawRect(
            Brush.verticalGradient(
                listOf(
                    baseColor.copy(alpha = 0.12f),
                    Color.Transparent,
                    baseColor.copy(alpha = 0.62f),
                    baseColor.copy(alpha = 0.96f)
                )
            )
        )
    }
}

/**
 * Dynamic-Island-inspired floating glass popup pill for instant tactile notifications.
 */
@Composable
fun NivakFloatingPopupPill(
    message: String?,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    AnimatedVisibility(
        visible = !message.isNullOrBlank(),
        enter = slideInVertically(NivakMotion.JellySpringOffset) { -it } +
            scaleIn(initialScale = 0.78f, animationSpec = NivakMotion.BounceSpring) +
            fadeIn(tween(180)),
        exit = slideOutVertically(tween(220)) { -it } +
            scaleOut(targetScale = 0.84f, animationSpec = tween(180)) +
            fadeOut(tween(160)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .obsidianGlass(
                    shape = RoundedCornerShape(999.dp),
                    tintColor = tokens.dialogBg,
                    alpha = 0.92f,
                    borderAlpha = 0.22f,
                    highlightColor = accentColor
                )
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = message.orEmpty(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Theme-aware refined pill switch matching Obsidian Music's crisp minimalist feel.
 */
/**
 * Reusable extracted artwork palette helper used across Static Gradient, Solid Color,
 * and Animated Gradient lyrics/player backgrounds.
 */
@Composable
fun rememberArtworkPalette4(
    artworkUri: String?,
    fallbackColors: List<Color>,
    isDark: Boolean
): List<Color> {
    val context = LocalContext.current
    var rawPalette by remember {
        mutableStateOf(
            artworkUri?.let { meshPaletteCache[it] }
                ?: if (isDark) DEFAULT_DARK_MESH else DEFAULT_LIGHT_MESH
        )
    }

    LaunchedEffect(artworkUri, fallbackColors, isDark) {
        if (artworkUri.isNullOrBlank()) {
            val base = if (fallbackColors.isNotEmpty()) fallbackColors else if (isDark) DEFAULT_DARK_MESH else DEFAULT_LIGHT_MESH
            rawPalette = List(4) { i -> base.getOrElse(i) { lerp(base.first(), if (isDark) Color.Black else Color.White, i * 0.22f) } }
            return@LaunchedEffect
        }
        meshPaletteCache[artworkUri]?.let {
            rawPalette = it
            return@LaunchedEffect
        }
        val extracted = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(artworkUri)
                    .allowHardware(false)
                    .size(220)
                    .build()
                val result = context.imageLoader.execute(request) as? SuccessResult ?: return@runCatching null
                val bitmap = drawableToBitmapSafe(result.drawable) ?: return@runCatching null
                extractAccurateMeshPalette(bitmap).also { meshPaletteCache[artworkUri] = it }
            }.getOrNull()
        }
        if (extracted != null) rawPalette = extracted
    }

    return remember(rawPalette, isDark) {
        List(4) { i -> adaptColorForTheme(rawPalette.getOrElse(i) { rawPalette.first() }, isDark, i) }
    }
}

@Composable
fun NivakSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    activeColor: Color = NivakThemeTokens.colors.switchActiveTrack
) {
    val tokens = NivakThemeTokens.colors
    val haptics = rememberNivakHaptics()
    val isDefaultActive = activeColor == tokens.switchActiveTrack
    val targetThumbActive = if (isDefaultActive) {
        tokens.switchActiveThumb
    } else if (activeColor.red * 0.299f + activeColor.green * 0.587f + activeColor.blue * 0.114f > 0.58f) {
        Color(0xFF0A0A0D)
    } else {
        Color.White
    }

    val trackColor by animateColorAsState(
        targetValue = if (checked) activeColor else tokens.switchInactiveTrack,
        animationSpec = tween(220),
        label = "switch_track"
    )
    val thumbSize by animateDpAsState(
        targetValue = if (checked) 24.dp else 18.dp,
        animationSpec = NivakMotion.SnappySpringDp,
        label = "switch_thumb_size"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 24.dp else 6.dp,
        animationSpec = NivakMotion.SnappySpringDp,
        label = "switch_thumb_x"
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) targetThumbActive else tokens.switchInactiveThumb,
        animationSpec = tween(180),
        label = "switch_thumb_color"
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) activeColor.copy(alpha = 0.78f) else tokens.switchBorder,
        animationSpec = tween(220),
        label = "switch_border"
    )

    Box(
        modifier = modifier
            .width(52.dp)
            .height(32.dp)
            .clip(CircleShape)
            .background(if (enabled) trackColor else trackColor.copy(alpha = 0.45f))
            .border(1.1.dp, borderColor, CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                haptics.confirm()
                onCheckedChange(!checked)
            }
            .pressableScale(pressedScale = 0.92f, enabled = enabled),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(thumbSize)
                .clip(CircleShape)
                .background(thumbColor),
            contentAlignment = Alignment.Center
        ) {
            AnimatedVisibility(
                visible = checked,
                enter = scaleIn(initialScale = 0.55f, animationSpec = tween(150)) + fadeIn(tween(120)),
                exit = scaleOut(targetScale = 0.55f, animationSpec = tween(110)) + fadeOut(tween(100))
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = activeColor,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}
