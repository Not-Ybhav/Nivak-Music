package com.nivak.player.ui.components

import android.os.Build
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeEffectScope
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Shared root [HazeState] so any frosted glass overlay (context menus, queue, catalogues, pickers)
 * blurs live content behind it across screens and the full player.
 */
val LocalNivakHazeState = compositionLocalOf<HazeState?> { null }

/**
 * Root-level portal so [GlassOverlayCard] and [NivakContextMenu] invoked anywhere in the tree
 * (including deep scrolling rows or [FullPlayerScreen]) always render full-screen in the
 * sibling overlay layer above [nivakBackdropSource] and blur everything behind them cleanly.
 */
val LocalNivakOverlayPortal = compositionLocalOf<NivakOverlayPortalState?> { null }

@Stable
class NivakOverlayPortalEntry(
    val key: Any,
    initialTitle: String,
    initialSubtitle: String?,
    initialCenteredHeader: Boolean,
    initialShowCloseButton: Boolean,
    initialHeaderExtraAction: (@Composable () -> Unit)?,
    initialMaxHeight: Dp,
    initialAnchorInRoot: Offset?,
    initialAnchorBoundsInRoot: Rect?,
    initialAnchorEdge: LiquidAnchorEdge?,
    initialOnDismiss: () -> Unit,
    initialContent: @Composable ColumnScope.(dismissAnimated: () -> Unit) -> Unit
) {
    var title by mutableStateOf(initialTitle)
    var subtitle by mutableStateOf(initialSubtitle)
    var centeredHeader by mutableStateOf(initialCenteredHeader)
    var showCloseButton by mutableStateOf(initialShowCloseButton)
    var headerExtraAction by mutableStateOf(initialHeaderExtraAction)
    var maxHeight by mutableStateOf(initialMaxHeight)
    var anchorInRoot by mutableStateOf(initialAnchorInRoot)
    var anchorBoundsInRoot by mutableStateOf(initialAnchorBoundsInRoot)
    var anchorEdge by mutableStateOf(initialAnchorEdge)
    var onDismiss by mutableStateOf(initialOnDismiss)
    var content by mutableStateOf(initialContent)
}

@Stable
class NivakOverlayPortalState {
    val entries = mutableStateListOf<NivakOverlayPortalEntry>()

    fun upsert(
        key: Any,
        title: String,
        subtitle: String?,
        centeredHeader: Boolean,
        showCloseButton: Boolean,
        headerExtraAction: (@Composable () -> Unit)?,
        maxHeight: Dp,
        anchorInRoot: Offset?,
        anchorBoundsInRoot: Rect?,
        anchorEdge: LiquidAnchorEdge?,
        onDismiss: () -> Unit,
        content: @Composable ColumnScope.(dismissAnimated: () -> Unit) -> Unit
    ) {
        val existing = entries.firstOrNull { it.key === key }
        if (existing != null) {
            existing.title = title
            existing.subtitle = subtitle
            existing.centeredHeader = centeredHeader
            existing.showCloseButton = showCloseButton
            existing.headerExtraAction = headerExtraAction
            existing.maxHeight = maxHeight
            existing.anchorInRoot = anchorInRoot
            existing.anchorBoundsInRoot = anchorBoundsInRoot
            existing.anchorEdge = anchorEdge
            existing.onDismiss = onDismiss
            existing.content = content
        } else {
            entries.add(
                NivakOverlayPortalEntry(
                    key = key,
                    initialTitle = title,
                    initialSubtitle = subtitle,
                    initialCenteredHeader = centeredHeader,
                    initialShowCloseButton = showCloseButton,
                    initialHeaderExtraAction = headerExtraAction,
                    initialMaxHeight = maxHeight,
                    initialAnchorInRoot = anchorInRoot,
                    initialAnchorBoundsInRoot = anchorBoundsInRoot,
                    initialAnchorEdge = anchorEdge,
                    initialOnDismiss = onDismiss,
                    initialContent = content
                )
            )
        }
    }

    fun remove(key: Any) {
        entries.removeAll { it.key === key }
    }
}

enum class LiquidAnchorEdge {
    TOP_END,
    TOP_START,
    BOTTOM_CENTER,
}

internal data class LiquidBoundsSpec(
    val rect: Rect,
    val cornerRadiusPx: Float,
)

fun LayoutCoordinates.rectInRoot(): Rect = Rect(positionInRoot(), size.toSize())

internal fun computeLiquidPopupBounds(
    source: Rect,
    target: Rect,
    origin: Offset,
    frame: NotificationFrame,
    anchorEdge: LiquidAnchorEdge,
    rtl: Boolean,
    maxCornerRadiusPx: Float,
): LiquidBoundsSpec {
    val w = lerp(source.width, target.width, frame.width).coerceAtLeast(source.width * 0.75f)
    val h = lerp(source.height, target.height, frame.height).coerceAtLeast(source.height * 0.75f)
    val clampedH = frame.height.coerceIn(0f, 1f)
    val (x, y) = when (anchorEdge) {
        LiquidAnchorEdge.TOP_END -> {
            val rawX = if (rtl) {
                lerp(source.left, target.left, frame.width) + source.width * frame.driftX
            } else {
                lerp(source.right, target.right, frame.width) - w - source.width * frame.driftX
            }
            val rawY = lerp(source.top, target.top, clampedH) + source.height * frame.driftY
            rawX to rawY
        }

        LiquidAnchorEdge.TOP_START -> {
            val rawX = if (rtl) {
                lerp(source.right, target.right, frame.width) - w - source.width * frame.driftX
            } else {
                lerp(source.left, target.left, frame.width) + source.width * frame.driftX
            }
            val rawY = lerp(source.top, target.top, clampedH) + source.height * frame.driftY
            rawX to rawY
        }

        LiquidAnchorEdge.BOTTOM_CENTER -> {
            val dirSign = if (source.center.x >= target.center.x) -1f else 1f
            val rawX = lerp(source.center.x, target.center.x, frame.width) - w / 2f +
                dirSign * source.width * frame.driftX * 0.5f
            val rawY = lerp(source.bottom, target.bottom, clampedH) - h - source.height * frame.driftY
            rawX to rawY
        }
    }
    val rect = Rect(Offset(x, y) - origin, Size(w, h))
    val radius = minOf(w / 2f, h / 2f, maxCornerRadiusPx)
    return LiquidBoundsSpec(rect = rect, cornerRadiusPx = radius)
}

internal class PanelClip(private val rect: Rect, private val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(rect, CornerRadius(radius)))
}

/**
 * Lightweight root-coordinate anchor registry so triggers that only report their center [Offset],
 * or unparameterized callbacks such as [SongRow] 3-dot buttons and card long-presses, still morph
 * out of their exact pill/button [Rect] bounds without plumbing extra state everywhere.
 */
object NivakAnchorRegistry {
    private val boundsByCenterKey = ConcurrentHashMap<Long, Rect>()
    @Volatile
    private var lastTappedBounds: Rect = Rect.Zero
    @Volatile
    private var lastTappedUptimeMs: Long = 0L

    private fun centerKey(center: Offset): Long {
        val xq = (center.x * 2f).roundToInt().toLong()
        val yq = (center.y * 2f).roundToInt().toLong()
        return (xq shl 32) xor (yq and 0xFFFFFFFFL)
    }

    fun registerBounds(bounds: Rect) {
        if (bounds.isEmpty || bounds.width < 4f || bounds.height < 4f) return
        if (boundsByCenterKey.size > 512) {
            boundsByCenterKey.clear()
        }
        boundsByCenterKey[centerKey(bounds.center)] = bounds
    }

    fun recordTap(bounds: Rect) {
        if (bounds.isEmpty || bounds.width < 4f || bounds.height < 4f) return
        registerBounds(bounds)
        lastTappedBounds = bounds
        lastTappedUptimeMs = SystemClock.uptimeMillis()
    }

    fun lookupByCenter(center: Offset?): Rect? {
        if (center == null) return null
        boundsByCenterKey[centerKey(center)]?.let { return it }
        var best: Rect? = null
        var bestDist = 12f
        for (candidate in boundsByCenterKey.values) {
            val d = abs(candidate.center.x - center.x) + abs(candidate.center.y - center.y)
            if (d < bestDist) {
                bestDist = d
                best = candidate
            }
        }
        return best
    }

    fun consumeRecentTap(maxAgeMs: Long = 900L): Rect? {
        val age = SystemClock.uptimeMillis() - lastTappedUptimeMs
        val b = lastTappedBounds
        return if (!b.isEmpty && age in 0..maxAgeMs) {
            lastTappedBounds = Rect.Zero
            b
        } else null
    }
}

fun Modifier.recordNivakAnchor(
    onBounds: ((Rect) -> Unit)? = null
): Modifier = this.onGloballyPositioned { coords ->
    val rect = coords.boundsInRoot()
    NivakAnchorRegistry.registerBounds(rect)
    onBounds?.invoke(rect)
}

internal fun nativeBackdrop(sdk: Int, hardware: Boolean, enabled: Boolean) =
    sdk >= 31 && hardware && enabled

internal fun previewSize(width: Int, height: Int, maxDimension: Int = 144): IntSize {
    if (width <= 0 || height <= 0) return IntSize.Zero
    val scale = minOf(1f, maxDimension.toFloat() / maxOf(width, height))
    return IntSize(
        (width * scale).roundToInt().coerceAtLeast(1),
        (height * scale).roundToInt().coerceAtLeast(1)
    )
}

@Composable
private fun nativeBackdrop(): Boolean = nativeBackdrop(
    Build.VERSION.SDK_INT,
    LocalView.current.isHardwareAccelerated,
    HazeDefaults.blurEnabled()
)

private class PreviewLayer(val z: Float) {
    var origin by mutableStateOf(Offset.Unspecified)
    var dimensions by mutableStateOf(IntSize.Zero)
    var image by mutableStateOf<ImageBitmap?>(null)
}

private class BackdropBucket {
    val previews = mutableStateListOf<PreviewLayer>()
    var readers by mutableIntStateOf(0)
}

private val backdrops = WeakHashMap<HazeState, BackdropBucket>()

fun Modifier.nivakBackdropSource(
    state: HazeState,
    zIndex: Float = 0f,
    retainPreview: Boolean = false,
    previewRefreshMs: Long = 120L,
    previewAllowed: () -> Boolean = { true },
): Modifier = composed {
    val native = nativeBackdrop()
    val primary = if (native) this.hazeSource(state, zIndex = zIndex) else this
    if (native && !retainPreview) return@composed primary

    val backdrop = remember(state) { backdrops.getOrPut(state) { BackdropBucket() } }
    val preview = remember(state, zIndex) { PreviewLayer(zIndex) }
    val source = rememberGraphicsLayer()
    val small = rememberGraphicsLayer()
    val dirty = remember(preview) { Channel<Unit>(Channel.CONFLATED) }

    DisposableEffect(preview) {
        backdrop.previews.add(preview)
        backdrop.previews.sortBy { it.z }
        onDispose {
            backdrop.previews.remove(preview)
            dirty.close()
        }
    }

    LaunchedEffect(preview) {
        for (signal in dirty) {
            if (backdrop.readers == 0 || small.size == IntSize.Zero || !previewAllowed()) continue
            try {
                val pixels = small.toImageBitmap()
                preview.image = withContext(Dispatchers.Default) {
                    StackBlur.blur(pixels.asAndroidBitmap(), if (retainPreview) 2 else 3).asImageBitmap()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: RuntimeException) {
                if (!retainPreview) {
                    preview.image = null
                    break
                }
            }
            delay(120)
        }
    }

    val lastCapture = remember(preview) { longArrayOf(0L) }
    primary
        .onGloballyPositioned {
            preview.origin = it.positionOnScreen()
            preview.dimensions = it.size
        }
        .drawWithContent {
            val target = previewSize(
                size.width.roundToInt(),
                size.height.roundToInt(),
                maxDimension = if (retainPreview) 216 else 144,
            )
            val now = SystemClock.uptimeMillis()
            if (backdrop.readers == 0 || target == IntSize.Zero ||
                !previewAllowed() || (retainPreview && now - lastCapture[0] < previewRefreshMs)
            ) {
                drawContent()
            } else {
                lastCapture[0] = now
                source.record { this@drawWithContent.drawContent() }
                drawLayer(source)
                val sx = target.width / size.width
                val sy = target.height / size.height
                small.record(size = target) {
                    scale(sx, sy, Offset.Zero) { drawLayer(source) }
                }
                dirty.trySend(Unit)
            }
        }
}

@OptIn(ExperimentalHazeApi::class)
fun Modifier.nivakBackdropEffect(
    state: HazeState,
    style: HazeStyle,
    useStyleFallback: Boolean = false,
    fallbackColor: Color = Color(0xE61A1C24),
    block: (HazeEffectScope.() -> Unit)? = null,
): Modifier = composed {
    if (nativeBackdrop()) {
        return@composed this.hazeEffect(state, style) {
            if (!useStyleFallback) fallbackTint = HazeTint(fallbackColor)
            block?.invoke(this)
        }
    }
    val backdrop = remember(state) { backdrops.getOrPut(state) { BackdropBucket() } }
    DisposableEffect(backdrop) {
        backdrop.readers++
        onDispose { backdrop.readers-- }
    }
    var origin by remember { mutableStateOf(Offset.Unspecified) }
    onGloballyPositioned { origin = it.positionOnScreen() }
        .drawWithContent {
            clipRect {
                if (useStyleFallback) {
                    val base = style.backgroundColor.takeIf { it != Color.Unspecified }
                        ?: Color.White.copy(alpha = 0.15f)
                    var sampled = false
                    val at = origin
                    if (at.isSpecified) {
                        for (frame in backdrop.previews) {
                            val image = frame.image ?: continue
                            val from = frame.origin
                            val dimensions = frame.dimensions
                            if (!from.isSpecified || dimensions == IntSize.Zero) continue
                            val local = from - at
                            if (local.x >= size.width || local.y >= size.height ||
                                local.x + dimensions.width <= 0f || local.y + dimensions.height <= 0f
                            ) continue
                            sampled = true
                            drawImage(
                                image = image,
                                dstOffset = local.round(),
                                dstSize = dimensions,
                                filterQuality = FilterQuality.Low,
                            )
                        }
                    }
                    if (!sampled) drawRect(base)
                    for (tint in style.tints) {
                        if (tint.color != Color.Unspecified && tint.color.alpha > 0f) {
                            drawRect(tint.color)
                        }
                    }
                } else {
                    drawRect(fallbackColor)
                    if (origin.isSpecified) {
                        for (frame in backdrop.previews) {
                            val image = frame.image ?: continue
                            if (!frame.origin.isSpecified || frame.dimensions == IntSize.Zero) continue
                            drawImage(
                                image = image,
                                dstOffset = (frame.origin - origin).round(),
                                dstSize = frame.dimensions,
                            )
                        }
                    }
                    val overlayTint = style.backgroundColor.takeIf { it != Color.Unspecified && it.alpha > 0f }
                        ?: Color(0x700F1117)
                    drawRect(overlayTint)
                }
            }
            drawContent()
        }
}

private val GlassBorderBrushDark = Brush.linearGradient(
    colors = listOf(Color.White.copy(alpha = 0.25f), Color.White.copy(alpha = 0.03f))
)
private val GlassBorderBrushLight = Brush.linearGradient(
    colors = listOf(Color.White.copy(alpha = 0.72f), Color.Black.copy(alpha = 0.08f))
)

@Composable
fun Modifier.nivakObsidianGlassEffect(
    hazeState: HazeState?,
    shape: Shape,
    blurRadius: Dp = 60.dp,
    isDark: Boolean = true,
): Modifier {
    val style = remember(blurRadius, isDark) {
        HazeStyle(
            blurRadius = blurRadius,
            backgroundColor = if (isDark) Color(0xFF0F1117).copy(alpha = 0.38f) else Color(0xFFF6F8FC).copy(alpha = 0.54f),
            tint = HazeTint(if (isDark) Color.White.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.20f)),
            noiseFactor = 0.06f,
        )
    }
    val fallback = if (isDark) Color(0xFF14161D).copy(alpha = 0.90f) else Color(0xFFF4F6FA).copy(alpha = 0.94f)
    val base = this.clip(shape)
    val withBlur = if (hazeState != null) {
        base.nivakBackdropEffect(
            state = hazeState,
            style = style,
            fallbackColor = fallback,
        )
    } else {
        base.background(fallback, shape)
    }
    return withBlur.border(
        width = 1.dp,
        brush = if (isDark) GlassBorderBrushDark else GlassBorderBrushLight,
        shape = shape
    )
}
