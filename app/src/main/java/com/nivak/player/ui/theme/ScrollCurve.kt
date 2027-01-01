/*
 * NivakPlayer — 3D Scroll Curve & Expressive Dotted Material 3 Slider
 * Adapted from YumaPlayer ScrollCurve & YumaElasticSlider (https://github.com/MuwMx/YumaPlayer, GNU GPL-3.0).
 */

package com.nivak.player.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

@Immutable
data class ScrollCurveSpec(
    val enabled: Boolean = true,
    val edgeFraction: Float = 0.14f,
    val maxRotationX: Float = 18f,
    val minScale: Float = 0.94f,
    val minAlpha: Float = 0.78f,
    val cameraDistance: Float = 12f
)

val LocalScrollCurveSpec = compositionLocalOf { ScrollCurveSpec() }

@Stable
class ScrollCurveViewport {
    internal var coordinates: LayoutCoordinates? = null
    internal var scrollTick by mutableIntStateOf(0)

    internal val nestedScrollConnection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource
        ): Offset {
            if (consumed.y != 0f) scrollTick++
            return Offset.Zero
        }
    }
}

@Composable
fun rememberScrollCurveViewport(): ScrollCurveViewport = remember { ScrollCurveViewport() }

val LocalScrollCurveViewport = compositionLocalOf<ScrollCurveViewport?> { null }

fun Modifier.scrollCurveViewport(viewport: ScrollCurveViewport): Modifier =
    this
        .then(ScrollCurveViewportElement(viewport))
        .nestedScroll(viewport.nestedScrollConnection)

fun Modifier.scrollCurveItem(): Modifier = this.then(ScrollCurveItemElement)

private class ScrollCurveViewportElement(
    private val viewport: ScrollCurveViewport
) : ModifierNodeElement<ScrollCurveViewportNode>() {
    override fun create(): ScrollCurveViewportNode = ScrollCurveViewportNode(viewport)
    override fun update(node: ScrollCurveViewportNode) {
        if (node.viewport !== viewport) {
            node.viewport.coordinates = null
            node.viewport = viewport
        }
    }
    override fun equals(other: Any?): Boolean = other is ScrollCurveViewportElement && other.viewport === viewport
    override fun hashCode(): Int = viewport.hashCode()
}

private class ScrollCurveViewportNode(
    var viewport: ScrollCurveViewport
) : Modifier.Node(), LayoutAwareModifierNode {
    override fun onPlaced(coordinates: LayoutCoordinates) {
        viewport.coordinates = coordinates
    }
    override fun onDetach() {
        viewport.coordinates = null
    }
}

private data object ScrollCurveItemElement : ModifierNodeElement<ScrollCurveItemNode>() {
    override fun create(): ScrollCurveItemNode = ScrollCurveItemNode()
    override fun update(node: ScrollCurveItemNode) = Unit
}

private class ScrollCurveItemNode :
    Modifier.Node(),
    LayoutModifierNode,
    LayoutAwareModifierNode,
    CompositionLocalConsumerModifierNode {

    private var itemCoordinates: LayoutCoordinates? = null
    private var placementTick by mutableIntStateOf(0)

    override fun onPlaced(coordinates: LayoutCoordinates) {
        itemCoordinates = coordinates
        placementTick++
    }

    override fun onDetach() {
        itemCoordinates = null
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                if (!isAttached) return@placeWithLayer
                val spec = currentValueOf(LocalScrollCurveSpec)
                if (!spec.enabled || currentValueOf(LocalPrefersReducedMotion)) return@placeWithLayer
                val viewport = currentValueOf(LocalScrollCurveViewport) ?: return@placeWithLayer
                if (viewport.scrollTick < 0 || placementTick < 0) return@placeWithLayer

                val coords = itemCoordinates ?: return@placeWithLayer
                val viewportCoords = viewport.coordinates ?: return@placeWithLayer
                if (!coords.isAttached || !viewportCoords.isAttached) return@placeWithLayer
                if (coords.findRootCoordinates() !== viewportCoords.findRootCoordinates()) return@placeWithLayer

                val viewportHeight = viewportCoords.size.height.toFloat()
                val itemHeight = coords.size.height.toFloat()
                if (viewportHeight <= 0f || spec.edgeFraction <= 0f || itemHeight > viewportHeight * 0.42f) {
                    return@placeWithLayer
                }

                val edgePx = viewportHeight * spec.edgeFraction
                val localTop = viewportCoords.localPositionOf(coords, Offset.Zero).y
                val itemCenterY = localTop + coords.size.height * 0.5f

                val signedProgress = when {
                    itemCenterY < edgePx -> {
                        val raw = ((edgePx - itemCenterY) / edgePx).coerceIn(0f, 1f)
                        raw * raw
                    }
                    itemCenterY > viewportHeight - edgePx -> {
                        val raw = ((itemCenterY - (viewportHeight - edgePx)) / edgePx).coerceIn(0f, 1f)
                        -(raw * raw)
                    }
                    else -> 0f
                }

                val absProgress = abs(signedProgress)
                if (absProgress > 0.0005f) {
                    transformOrigin = TransformOrigin.Center
                    cameraDistance = spec.cameraDistance
                    rotationX = signedProgress * spec.maxRotationX
                    val scale = 1f - absProgress * (1f - spec.minScale)
                    scaleX = scale
                    scaleY = scale
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    alpha = 1f - absProgress * (1f - spec.minAlpha)
                }
            }
        }
    }
}

/**
 * Material 3 dotted capsule slider inspired by YumaPlayer's YumaElasticSlider (GPL-3.0).
 */
@Composable
fun M3DottedSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    dotCount: Int = 12,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    val haptics = rememberNivakHaptics()
    val reducedMotion = LocalPrefersReducedMotion.current
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1e-6f)
    val externalFraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }

    // Hold local drag position briefly after lift so async backing state never snaps thumb backward
    LaunchedEffect(isDragging, externalFraction) {
        if (!isDragging && dragFraction != null) {
            val df = dragFraction ?: return@LaunchedEffect
            if (abs(externalFraction - df) < 0.015f) {
                dragFraction = null
            } else {
                kotlinx.coroutines.delay(220L)
                dragFraction = null
            }
        }
    }

    val targetFraction = dragFraction ?: externalFraction
    val displayFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = if (isDragging || dragFraction != null || reducedMotion) {
            snap()
        } else {
            spring(dampingRatio = 0.85f, stiffness = 620f)
        },
        label = "m3_dotted_frac"
    )
    val currentOnChange by rememberUpdatedState(onValueChange)

    fun stepSnapAndDispatch(rawFrac: Float): Float {
        if (!enabled) return externalFraction
        var f = rawFrac.coerceIn(0f, 1f)
        if (steps > 0) {
            val stepIdx = (f * (steps + 1)).roundToInt().coerceIn(0, steps + 1)
            f = stepIdx.toFloat() / (steps + 1)
        }
        currentOnChange(valueRange.start + f * span)
        return f
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .pointerInput(valueRange, steps, enabled) {
                if (!enabled) return@pointerInput
                val padPx = 8.dp.toPx()
                val usableW = (size.width.toFloat() - padPx * 2f).coerceAtLeast(1f)
                fun fracAt(x: Float): Float = ((x - padPx) / usableW).coerceIn(0f, 1f)

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var locked = false
                    var lastSent = -1f
                    val lockSlop = viewConfiguration.touchSlop * 0.35f
                    val yieldSlop = viewConfiguration.touchSlop

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                            ?: event.changes.firstOrNull()
                            ?: break
                        if (!change.pressed) {
                            if (!locked) {
                                // Single tap anywhere along the slider jumps directly there
                                change.consume()
                                haptics.tick()
                                dragFraction = stepSnapAndDispatch(fracAt(change.position.x))
                            }
                            break
                        }
                        val dx = change.position.x - down.position.x
                        val dy = change.position.y - down.position.y
                        if (!locked) {
                            if (abs(dx) >= lockSlop && abs(dx) >= abs(dy) * 0.65f) {
                                locked = true
                                isDragging = true
                                haptics.tick()
                                change.consume()
                                val f = stepSnapAndDispatch(fracAt(change.position.x))
                                dragFraction = f
                                lastSent = f
                            } else if (abs(dy) > yieldSlop && abs(dy) > abs(dx) * 1.35f) {
                                // Vertical scroll gesture — yield cleanly to parent LazyColumn
                                break
                            }
                        } else {
                            change.consume()
                            val rawF = fracAt(change.position.x)
                            dragFraction = if (steps > 0) {
                                val idx = (rawF * (steps + 1)).roundToInt().coerceIn(0, steps + 1)
                                idx.toFloat() / (steps + 1)
                            } else {
                                rawF
                            }
                            if (abs(rawF - lastSent) > 0.001f) {
                                lastSent = stepSnapAndDispatch(rawF)
                            }
                        }
                    }
                    isDragging = false
                }
            }
            .drawWithCache {
                val trackH = if (isDragging) 14.dp.toPx() else 11.dp.toPx()
                val padX = 8.dp.toPx()
                val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
                val cy = size.height * 0.5f
                val top = cy - trackH * 0.5f
                val radius = CornerRadius(trackH * 0.5f, trackH * 0.5f)
                val thumbR = if (isDragging) 11.dp.toPx() else 9.dp.toPx()
                val innerDotR = 4.dp.toPx()
                val activeBrush = Brush.horizontalGradient(
                    colors = listOf(tokens.accent.copy(alpha = 0.78f), tokens.accent),
                    startX = padX,
                    endX = padX + usableW
                )
                onDrawBehind {
                    val fNow = (dragFraction ?: displayFraction).coerceIn(0f, 1f)
                    val filled = usableW * fNow
                    val thumbX = padX + filled
                    drawRoundRect(
                        color = tokens.surfaceHighest,
                        topLeft = Offset(padX, top),
                        size = Size(usableW, trackH),
                        cornerRadius = radius
                    )
                    if (filled > 1f) {
                        drawRoundRect(
                            brush = activeBrush,
                            topLeft = Offset(padX, top),
                            size = Size(filled, trackH),
                            cornerRadius = radius
                        )
                    }
                    val count = dotCount.coerceIn(4, 24)
                    for (i in 1..count) {
                        val dx = padX + usableW * (i.toFloat() / (count + 1))
                        if (abs(dx - thumbX) > thumbR + 3.dp.toPx()) {
                            val isActiveDot = dx < thumbX
                            drawCircle(
                                color = if (isActiveDot) tokens.onAccent.copy(alpha = 0.55f) else tokens.textMuted.copy(alpha = 0.48f),
                                radius = 1.6.dp.toPx(),
                                center = Offset(dx, cy)
                            )
                        }
                    }
                    drawCircle(
                        color = tokens.surface,
                        radius = thumbR,
                        center = Offset(thumbX, cy)
                    )
                    drawCircle(
                        color = tokens.accent,
                        radius = innerDotR,
                        center = Offset(thumbX, cy)
                    )
                }
            }
    )
}
