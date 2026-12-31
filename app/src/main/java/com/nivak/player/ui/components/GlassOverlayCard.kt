package com.nivak.player.ui.components

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader as AndroidShader
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nivak.player.ui.theme.LocalPrefersReducedMotion
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import kotlinx.coroutines.launch

/**
 * In-tree Obsidian-style Liquid Glass overlay card with live backdrop blur ([LocalNivakHazeState])
 * and [NotificationMotion] Hermite pill-to-card morphing out of [anchorBoundsInRoot] / [anchorInRoot],
 * falling back to blur-fade spring physics when unanchored.
 */
@Composable
fun GlassOverlayCard(
    title: String,
    subtitle: String? = null,
    centeredHeader: Boolean = false,
    showCloseButton: Boolean = true,
    headerExtraAction: (@Composable () -> Unit)? = null,
    maxHeight: Dp = 560.dp,
    anchorInRoot: Offset? = null,
    anchorBoundsInRoot: Rect? = null,
    anchorEdge: LiquidAnchorEdge? = null,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.(dismissAnimated: () -> Unit) -> Unit
) {
    val density = LocalDensity.current
    val resolvedBounds = remember(anchorInRoot, anchorBoundsInRoot, density) {
        anchorBoundsInRoot?.takeIf { !it.isEmpty }
            ?: NivakAnchorRegistry.lookupByCenter(anchorInRoot)
            ?: anchorInRoot?.let { c ->
                val half = with(density) { 21.dp.toPx() }
                Rect(c.x - half, c.y - half, c.x + half, c.y + half)
            }
            ?: NivakAnchorRegistry.consumeRecentTap()
    }
    val portal = LocalNivakOverlayPortal.current
    if (portal != null) {
        val entryKey = remember { Any() }
        SideEffect {
            portal.upsert(
                key = entryKey,
                title = title,
                subtitle = subtitle,
                centeredHeader = centeredHeader,
                showCloseButton = showCloseButton,
                headerExtraAction = headerExtraAction,
                maxHeight = maxHeight,
                anchorInRoot = anchorInRoot,
                anchorBoundsInRoot = resolvedBounds,
                anchorEdge = anchorEdge,
                onDismiss = onDismiss,
                content = content
            )
        }
        DisposableEffect(portal, entryKey) {
            onDispose { portal.remove(entryKey) }
        }
        return
    }

    GlassOverlayCardImpl(
        title = title,
        subtitle = subtitle,
        centeredHeader = centeredHeader,
        showCloseButton = showCloseButton,
        headerExtraAction = headerExtraAction,
        maxHeight = maxHeight,
        resolvedBounds = resolvedBounds,
        anchorEdge = anchorEdge,
        onDismiss = onDismiss,
        content = content
    )
}

@Composable
fun NivakOverlayPortalHost(portal: NivakOverlayPortalState) {
    for (entry in portal.entries) {
        key(entry.key) {
            GlassOverlayCardImpl(
                title = entry.title,
                subtitle = entry.subtitle,
                centeredHeader = entry.centeredHeader,
                showCloseButton = entry.showCloseButton,
                headerExtraAction = entry.headerExtraAction,
                maxHeight = entry.maxHeight,
                resolvedBounds = entry.anchorBoundsInRoot ?: entry.anchorInRoot?.let { c ->
                    val half = with(LocalDensity.current) { 21.dp.toPx() }
                    Rect(c.x - half, c.y - half, c.x + half, c.y + half)
                },
                anchorEdge = entry.anchorEdge,
                onDismiss = entry.onDismiss,
                content = entry.content
            )
        }
    }
}

@Composable
private fun GlassOverlayCardImpl(
    title: String,
    subtitle: String?,
    centeredHeader: Boolean,
    showCloseButton: Boolean,
    headerExtraAction: (@Composable () -> Unit)?,
    maxHeight: Dp,
    resolvedBounds: Rect?,
    anchorEdge: LiquidAnchorEdge?,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.(dismissAnimated: () -> Unit) -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val prefersReducedMotion = LocalPrefersReducedMotion.current
    val hazeState = LocalNivakHazeState.current
    val density = LocalDensity.current
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    val fallbackPillBounds = resolvedBounds

    val maxCornerRadius = 32.dp
    val fgPrimary = if (tokens.isDark) Color.White else Color(0xFF111318)
    val fgSecondary = if (tokens.isDark) Color.White.copy(alpha = 0.76f) else Color(0xFF4B5260)
    val closeBtnBg = if (tokens.isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f)

    if (fallbackPillBounds != null && !fallbackPillBounds.isEmpty && !prefersReducedMotion) {
        var targetVisible by remember { mutableStateOf(true) }
        var sample by remember { mutableStateOf(PopupMorphSample(ClosedNotificationFrame, 0f)) }
        var origin by remember { mutableStateOf(Offset.Zero) }
        var panel by remember { mutableStateOf(Rect.Zero) }
        var closingPanel by remember { mutableStateOf(Rect.Zero) }

        val dismissAnimated: () -> Unit = {
            if (targetVisible) {
                closingPanel = panel
                targetVisible = false
            }
        }

        BackHandler(enabled = targetVisible, onBack = dismissAnimated)

        LaunchedEffect(targetVisible) {
            val from = sample
            val duration = notificationDuration(targetVisible)
            animate(
                initialValue = 0f,
                targetValue = duration.toFloat(),
                animationSpec = tween(duration, easing = LinearEasing)
            ) { ms, _ ->
                sample = popupMorphSample(ms, targetVisible, from)
            }
            if (!targetVisible) {
                currentOnDismiss()
            }
        }

        val frame = sample.frame
        val targetPanel = if (!targetVisible && !closingPanel.isEmpty) closingPanel else panel
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val scrimMaxAlpha = if (hazeState != null) {
            if (tokens.isDark) 0.45f else 0.25f
        } else {
            if (tokens.isDark) 0.60f else 0.35f
        }
        val unifiedGlassStyle = remember {
            HazeStyle(
                blurRadius = 60.dp,
                backgroundColor = Color.Transparent,
                tint = HazeTint(Color.Transparent),
                noiseFactor = 0.06f,
            )
        }
        val pillStartFill = if (tokens.isDark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.56f)
        val dialogEndFill = if (hazeState != null) {
            if (tokens.isDark) Color(0xFF0F1117).copy(alpha = 0.44f) else Color(0xFFF6F8FC).copy(alpha = 0.56f)
        } else {
            if (tokens.isDark) Color(0xFF1E2028).copy(alpha = 0.92f) else Color(0xFFF6F8FC).copy(alpha = 0.95f)
        }
        val borderTargetColor = if (tokens.isDark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.55f)

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(24f)
                .onGloballyPositioned { origin = it.positionInRoot() }
        ) {
            val containerW = with(density) { maxWidth.toPx() }
            val containerH = with(density) { maxHeight.toPx() }
            val resolvedEdge = anchorEdge ?: when {
                fallbackPillBounds.center.y >= containerH * 0.58f -> LiquidAnchorEdge.BOTTOM_CENTER
                fallbackPillBounds.center.x >= containerW * 0.50f -> LiquidAnchorEdge.TOP_END
                else -> LiquidAnchorEdge.TOP_START
            }

            // Scrim
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = frame.width.coerceIn(0f, 1f) }
                    .background(Color.Black.copy(alpha = scrimMaxAlpha))
                    .then(
                        if (targetVisible) {
                            Modifier.pointerInput(Unit) { detectTapGestures { dismissAnimated() } }
                        } else Modifier
                    )
            )

            val surfaceModifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val f = frame
                    val target = targetPanel
                    val openFraction = f.width.coerceIn(0f, 1f)
                    alpha = if (target.isEmpty) 0f else 1f - sample.triggerAlpha
                    if (alpha > 0f) {
                        val spec = computeLiquidPopupBounds(
                            source = fallbackPillBounds,
                            target = target,
                            origin = origin,
                            frame = f,
                            anchorEdge = resolvedEdge,
                            rtl = rtl,
                            maxCornerRadiusPx = maxCornerRadius.toPx(),
                        )
                        shape = PanelClip(spec.rect, spec.cornerRadiusPx)
                        clip = true
                        shadowElevation = 24.dp.toPx() * openFraction * openFraction
                    }
                }
                .then(
                    if (hazeState != null) {
                        Modifier.nivakBackdropEffect(
                            state = hazeState,
                            style = unifiedGlassStyle,
                            fallbackColor = dialogEndFill,
                        )
                    } else Modifier
                )
                .drawWithContent {
                    val target = targetPanel
                    if (!target.isEmpty) {
                        val openFraction = frame.width.coerceIn(0f, 1f)
                        val spec = computeLiquidPopupBounds(
                            source = fallbackPillBounds,
                            target = target,
                            origin = origin,
                            frame = frame,
                            anchorEdge = resolvedEdge,
                            rtl = rtl,
                            maxCornerRadiusPx = maxCornerRadius.toPx(),
                        )
                        val r = CornerRadius(spec.cornerRadiusPx, spec.cornerRadiusPx)
                        val animatedFill = lerpColor(pillStartFill, dialogEndFill, openFraction)
                        drawRoundRect(
                            color = animatedFill,
                            topLeft = spec.rect.topLeft,
                            size = spec.rect.size,
                            cornerRadius = r,
                        )
                        drawContent()
                        if (openFraction > 0.04f) {
                            val strokeColor = lerpColor(
                                Color.White.copy(alpha = 0.24f),
                                borderTargetColor,
                                openFraction,
                            ).let { it.copy(alpha = it.alpha * (openFraction / 0.15f).coerceIn(0f, 1f)) }
                            drawRoundRect(
                                color = strokeColor,
                                topLeft = spec.rect.topLeft,
                                size = spec.rect.size,
                                cornerRadius = r,
                                style = Stroke(width = 1.dp.toPx()),
                            )
                        }
                    } else {
                        drawContent()
                    }
                }

            val isShort = this.maxHeight < 460.dp
            val vPad = if (isShort) 14.dp else 44.dp
            val effectiveMaxH = minOf(maxHeight, (this.maxHeight - vPad * 2).coerceAtLeast(180.dp))

            Box(
                modifier = Modifier
                    .zIndex(1f)
                    .then(surfaceModifier)
                    .safeDrawingPadding()
                    .imePadding(),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp)
                        .padding(horizontal = 22.dp, vertical = vPad)
                        .heightIn(max = effectiveMaxH)
                        .onGloballyPositioned { panel = it.rectInRoot() }
                        .pointerInput(Unit) { detectTapGestures { } }
                        .graphicsLayer {
                            val focus = frame.focus
                            alpha = focus
                            val radius = 12.dp.toPx() * (1f - focus)
                            renderEffect = if (Build.VERSION.SDK_INT >= 31 && focus > 0f && radius > 0.01f) {
                                BlurEffect(radius, radius, TileMode.Decal)
                            } else null
                        }
                ) {
                    GlassOverlayCardBody(
                        title = title,
                        subtitle = subtitle,
                        centeredHeader = centeredHeader,
                        showCloseButton = showCloseButton,
                        headerExtraAction = headerExtraAction,
                        fgPrimary = fgPrimary,
                        fgSecondary = fgSecondary,
                        closeBtnBg = closeBtnBg,
                        dismissAnimated = dismissAnimated,
                        content = content
                    )
                }
            }
        }
    } else {
        // Unanchored ObsidianDialog-style blur + spring reveal
        val scope = rememberCoroutineScope()
        val scaleAnim = remember { Animatable(if (prefersReducedMotion) 1f else 0.90f) }
        val blurAnim = remember { Animatable(if (prefersReducedMotion) 0f else 20f) }
        val alphaAnim = remember { Animatable(if (prefersReducedMotion) 1f else 0f) }
        val backdropAnim = remember { Animatable(if (prefersReducedMotion) 1f else 0f) }
        var isClosing by remember { mutableStateOf(false) }

        LaunchedEffect(prefersReducedMotion) {
            if (prefersReducedMotion) {
                scaleAnim.snapTo(1f)
                blurAnim.snapTo(0f)
                alphaAnim.snapTo(1f)
                backdropAnim.snapTo(1f)
            } else {
                launch {
                    scaleAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow)
                    )
                }
                launch {
                    blurAnim.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
                    )
                }
                launch {
                    alphaAnim.animateTo(1f, tween(280, easing = FastOutSlowInEasing))
                }
                launch {
                    backdropAnim.animateTo(1f, tween(280, easing = LinearOutSlowInEasing))
                }
            }
        }

        val dismissAnimated: () -> Unit = {
            if (!isClosing) {
                isClosing = true
                scope.launch {
                    if (prefersReducedMotion) {
                        alphaAnim.animateTo(0f, tween(90))
                        backdropAnim.snapTo(0f)
                    } else {
                        val closeJobs = listOf(
                            launch {
                                scaleAnim.animateTo(
                                    targetValue = 0.90f,
                                    animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow)
                                )
                            },
                            launch {
                                blurAnim.animateTo(20f, tween(200, easing = FastOutLinearInEasing))
                            },
                            launch {
                                alphaAnim.animateTo(0f, tween(200, easing = FastOutLinearInEasing))
                            },
                            launch {
                                backdropAnim.animateTo(0f, tween(220, easing = FastOutLinearInEasing))
                            }
                        )
                        closeJobs.forEach { it.join() }
                    }
                    currentOnDismiss()
                }
            }
        }

        BackHandler(onBack = dismissAnimated)

        val targetScrimAlpha = if (hazeState != null) {
            if (tokens.isDark) 0.35f else 0.22f
        } else {
            if (tokens.isDark) 0.55f else 0.32f
        }
        val cardShape = RoundedCornerShape(maxCornerRadius)

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(24f)
                .background(Color.Black.copy(alpha = targetScrimAlpha * backdropAnim.value.coerceIn(0f, 1f)))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = dismissAnimated
                ),
            contentAlignment = Alignment.Center
        ) {
            val isShort = this.maxHeight < 460.dp
            val vPad = if (isShort) 14.dp else 44.dp
            val effectiveMaxH = minOf(maxHeight, (this.maxHeight - vPad * 2).coerceAtLeast(180.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .padding(horizontal = 22.dp, vertical = vPad)
                    .heightIn(max = effectiveMaxH)
                    .graphicsLayer {
                        scaleX = scaleAnim.value
                        scaleY = scaleAnim.value
                        alpha = alphaAnim.value.coerceIn(0f, 1f)
                    }
                    .nivakObsidianGlassEffect(
                        hazeState = hazeState,
                        shape = cardShape,
                        blurRadius = 80.dp,
                        isDark = tokens.isDark
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            val b = blurAnim.value
                            if (b > 0.1f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                renderEffect = AndroidRenderEffect.createBlurEffect(
                                    b,
                                    b,
                                    AndroidShader.TileMode.CLAMP
                                ).asComposeRenderEffect()
                            }
                        }
                ) {
                    GlassOverlayCardBody(
                        title = title,
                        subtitle = subtitle,
                        centeredHeader = centeredHeader,
                        showCloseButton = showCloseButton,
                        headerExtraAction = headerExtraAction,
                        fgPrimary = fgPrimary,
                        fgSecondary = fgSecondary,
                        closeBtnBg = closeBtnBg,
                        dismissAnimated = dismissAnimated,
                        content = content
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassOverlayCardBody(
    title: String,
    subtitle: String?,
    centeredHeader: Boolean,
    showCloseButton: Boolean,
    headerExtraAction: (@Composable () -> Unit)?,
    fgPrimary: Color,
    fgSecondary: Color,
    closeBtnBg: Color,
    dismissAnimated: () -> Unit,
    content: @Composable ColumnScope.(dismissAnimated: () -> Unit) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 20.dp)
    ) {
        if (centeredHeader) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = fgPrimary,
                        textAlign = TextAlign.Center
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = fgSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                if (headerExtraAction != null || showCloseButton) {
                    Row(
                        modifier = Modifier.align(Alignment.CenterEnd),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        headerExtraAction?.invoke()
                        if (showCloseButton) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(closeBtnBg)
                                    .pressableScale(pressedScale = 0.88f)
                                    .clickable(onClick = dismissAnimated),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Close",
                                    tint = fgPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp, start = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = fgPrimary
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = fgSecondary
                        )
                    }
                }
                if (headerExtraAction != null || showCloseButton) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        headerExtraAction?.invoke()
                        if (showCloseButton) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(closeBtnBg)
                                    .pressableScale(pressedScale = 0.88f)
                                    .clickable(onClick = dismissAnimated),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Close",
                                    tint = fgPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        content(dismissAnimated)
    }
}
