package com.nivak.player.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.updateTransition
import androidx.compose.runtime.collectAsState
import com.nivak.player.domain.model.PlaybackPositionState
import com.nivak.player.domain.model.PlaybackUiState
import com.nivak.player.ui.player.LocalPlaybackPositionFlow
import com.nivak.player.ui.theme.AnimatedPlayPauseGlyph
import com.nivak.player.ui.theme.AnimatedSkipButton
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.ui.theme.rememberNivakHaptics
import kotlin.math.abs
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

data class NavTabItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private enum class NavMorphState {
    NO_TRACK,
    TABS_EXPANDED,
    PLAYER_EXPANDED
}

/**
 * Dual-morphing floating frosted glass Navigation Bar & Artwork Orb / MiniPlayer capsule
 * ported directly from Obsidian Music's BottomNavigationBar.kt:
 *  - NO crossfade swap pop! The Tabs pill physically shrinks leftwards into a 58dp circle
 *    while the circular Artwork Orb physically expands leftwards into the MiniPlayer pill.
 *  - Physics-driven [LiquidPillMotion] + [LiquidSelectionPill] with live touch-and-drag
 *    tab scrubbing, lift inflation, specular rim, and acceleration squash/stretch.
 *  - Tap the MiniPlayer pill or swipe it upward to expand FullPlayer.
 */
@Composable
fun FluidBottomNavBar(
    tabs: List<NavTabItem>,
    selectedIndex: Int,
    onSelectTab: (NavTabItem) -> Unit,
    playbackState: PlaybackUiState? = null,
    onExpandPlayer: (() -> Unit)? = null,
    onPlayPause: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    onPrevious: (() -> Unit)? = null,
    onToggleLike: (() -> Unit)? = null,
    isMusicExpanded: Boolean? = null,
    onMusicExpandedChange: ((Boolean) -> Unit)? = null,
    onMiniPlayerBoundsChanged: ((Rect) -> Unit)? = null,
    externalExpandProgressProvider: () -> Float = { 0f },
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    val safeIndex = selectedIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
    val currentSong = playbackState?.currentSong
    val hasTrack = currentSong != null && onExpandPlayer != null && onPlayPause != null && onNext != null

    var internalExpanded by remember { mutableStateOf(false) }
    val musicExpanded = isMusicExpanded ?: internalExpanded
    val setMusicExpanded: (Boolean) -> Unit = { expanded ->
        internalExpanded = expanded
        onMusicExpandedChange?.invoke(expanded)
    }

    LaunchedEffect(hasTrack) {
        if (!hasTrack) setMusicExpanded(false)
    }

    val morphState = when {
        !hasTrack -> NavMorphState.NO_TRACK
        musicExpanded -> NavMorphState.PLAYER_EXPANDED
        else -> NavMorphState.TABS_EXPANDED
    }

    val navGlassFill by animateColorAsState(
        targetValue = tokens.navBarBg.copy(alpha = if (tokens.isDark) 0.78f else 0.86f),
        animationSpec = tween(550),
        label = "nav_glass_fill"
    )
    val playerGlassFill by animateColorAsState(
        targetValue = tokens.miniPlayerTint.copy(alpha = if (tokens.isDark) 0.84f else 0.90f),
        animationSpec = tween(550),
        label = "player_glass_fill"
    )
    val glassSheenTop = if (tokens.isDark) {
        lerp(Color.White, tokens.accentSoft, 0.35f).copy(alpha = 0.14f)
    } else {
        Color.White.copy(alpha = 0.80f)
    }
    val glassSheenBot = if (tokens.isDark) {
        tokens.accent.copy(alpha = 0.05f)
    } else {
        tokens.accent.copy(alpha = 0.04f)
    }
    val glassRimTop = if (tokens.isDark) {
        lerp(Color.White, tokens.accent, 0.45f).copy(alpha = 0.32f)
    } else {
        tokens.accent.copy(alpha = 0.22f)
    }
    val glassRimBot = if (tokens.isDark) {
        tokens.accent.copy(alpha = 0.12f)
    } else {
        Color.Black.copy(alpha = 0.06f)
    }
    val shadowSpot = (if (tokens.isDark) lerp(Color.Black, tokens.accent, 0.18f) else Color.Black).copy(
        alpha = if (tokens.isDark) 0.46f else 0.12f
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, bottom = 12.dp, top = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        // Keep the floating glass nav capsule balanced & centered in landscape / tablets
        val totalWidth = minOf(maxWidth, 460.dp)
        val spacing = 10.dp
        val circleSize = 62.dp
        val expandedWidth = (totalWidth - spacing - circleSize).coerceAtLeast(circleSize)

        val transition = updateTransition(targetState = morphState, label = "NavBarDualMorph")
        val springSpecDp = remember { spring<Dp>(dampingRatio = 0.75f, stiffness = 200f) }
        val springSpecFloat = remember { spring<Float>(dampingRatio = 0.75f, stiffness = 200f) }

        val currentSpacing by transition.animateDp(transitionSpec = { springSpecDp }, label = "spacing") { state ->
            if (state == NavMorphState.NO_TRACK) 0.dp else spacing
        }
        val tabsWidth by transition.animateDp(transitionSpec = { springSpecDp }, label = "tabs_width") { state ->
            when (state) {
                NavMorphState.NO_TRACK -> totalWidth
                NavMorphState.TABS_EXPANDED -> expandedWidth
                NavMorphState.PLAYER_EXPANDED -> circleSize
            }
        }
        val playerWidth by transition.animateDp(transitionSpec = { springSpecDp }, label = "player_width") { state ->
            when (state) {
                NavMorphState.NO_TRACK -> 0.dp
                NavMorphState.TABS_EXPANDED -> circleSize
                NavMorphState.PLAYER_EXPANDED -> expandedWidth
            }
        }
        val tabsExpandedAlpha by transition.animateFloat(transitionSpec = { springSpecFloat }, label = "tabs_exp_alpha") { state ->
            if (state == NavMorphState.NO_TRACK || state == NavMorphState.TABS_EXPANDED) 1f else 0f
        }
        val tabsCircleAlpha by transition.animateFloat(transitionSpec = { springSpecFloat }, label = "tabs_circ_alpha") { state ->
            if (state == NavMorphState.PLAYER_EXPANDED) 1f else 0f
        }
        val playerProgress by transition.animateFloat(transitionSpec = { springSpecFloat }, label = "player_progress") { state ->
            if (state == NavMorphState.PLAYER_EXPANDED) 1f else 0f
        }

        Row(
            modifier = Modifier.width(totalWidth),
            horizontalArrangement = Arrangement.spacedBy(currentSpacing.coerceAtLeast(0.dp)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // ── LEFT: Tabs Pill <-> Active Tab Circle ──
            if (tabsWidth > 0.dp) {
                Box(
                    modifier = Modifier
                        .width(tabsWidth.coerceAtLeast(0.dp))
                        .height(62.dp)
                        .shadow(16.dp, CircleShape, spotColor = shadowSpot, ambientColor = shadowSpot)
                        .clip(CircleShape)
                        .background(navGlassFill, CircleShape)
                        .background(Brush.verticalGradient(listOf(glassSheenTop, glassSheenBot)), CircleShape)
                        .border(0.85.dp, Brush.verticalGradient(listOf(glassRimTop, glassRimBot)), CircleShape)
                ) {
                    if (tabsExpandedAlpha > 0.01f) {
                        Box(modifier = Modifier.fillMaxSize().alpha(tabsExpandedAlpha.coerceIn(0f, 1f))) {
                            ExpandedTabsContent(
                                tabs = tabs,
                                selectedIndex = safeIndex,
                                hasTrack = hasTrack,
                                currentWidth = Dp(tabsWidth.value.coerceAtLeast(expandedWidth.value)),
                                onSelectTab = onSelectTab
                            )
                        }
                    }
                    if (tabsCircleAlpha > 0.01f) {
                        Box(modifier = Modifier.fillMaxSize().alpha(tabsCircleAlpha.coerceIn(0f, 1f))) {
                            TabsCircleContent(
                                tabs = tabs,
                                selectedIndex = safeIndex,
                                onClick = { setMusicExpanded(false) }
                            )
                        }
                    }
                }
            }

            // ── RIGHT: Artwork Orb <-> MiniPlayer Capsule ──
            if (playerWidth > 0.dp && currentSong != null) {
                Box(
                    modifier = Modifier
                        .width(playerWidth.coerceAtLeast(0.dp))
                        .height(62.dp)
                        .onGloballyPositioned { coords ->
                            onMiniPlayerBoundsChanged?.invoke(coords.boundsInRoot())
                        }
                        .shadow(16.dp, CircleShape, spotColor = shadowSpot, ambientColor = shadowSpot)
                        .clip(CircleShape)
                        .background(playerGlassFill, CircleShape)
                        .background(Brush.verticalGradient(listOf(glassSheenTop, glassSheenBot)), CircleShape)
                        .border(0.85.dp, Brush.verticalGradient(listOf(glassRimTop, glassRimBot)), CircleShape)
                ) {
                    UnifiedPlayerMorphContent(
                        playbackState = playbackState,
                        progress = playerProgress.coerceIn(0f, 1f),
                        externalExpandProgressProvider = externalExpandProgressProvider,
                        onPlayPause = { onPlayPause?.invoke() },
                        onNext = { onNext?.invoke() },
                        onPrevious = { onPrevious?.invoke() },
                        onToggleLike = onToggleLike,
                        onExpandFull = { onExpandPlayer?.invoke() },
                        onCircleClick = { setMusicExpanded(true) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpandedTabsContent(
    tabs: List<NavTabItem>,
    selectedIndex: Int,
    hasTrack: Boolean,
    currentWidth: Dp,
    onSelectTab: (NavTabItem) -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val density = LocalDensity.current
    val haptics = rememberNivakHaptics()
    val scope = rememberCoroutineScope()

    val motion = remember { LiquidPillMotion(scope, selectedIndex) }
    var isDragging by remember { mutableStateOf(false) }

    LaunchedEffect(selectedIndex) {
        if (!isDragging && motion.index != selectedIndex) {
            motion.animateTo(selectedIndex)
        }
    }

    val itemCount = tabs.size.coerceAtLeast(1)
    val animatedIndex = motion.position
    val activeTint by animateColorAsState(tokens.navBarActiveFg, tween(400), label = "nav_active_tint")
    val inactiveTint = tokens.navBarInactiveFg

    Box(
        modifier = Modifier
            .fillMaxHeight()
            .requiredWidth(currentWidth)
            .padding(horizontal = 5.dp, vertical = 5.dp)
            .pointerInput(itemCount, selectedIndex, currentWidth) {
                val totalWidthPx = size.width.toFloat().coerceAtLeast(1f)
                val tabWidthPx = (totalWidthPx / itemCount).coerceAtLeast(1f)
                motion.stepDp = with(density) { tabWidthPx.toDp().value }
                val velocityTracker = VelocityTracker()
                val touchSlop = viewConfiguration.touchSlop
                val maxIndex = (itemCount - 1).toFloat()

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    velocityTracker.resetTracking()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)

                    val downX = down.position.x
                    val startIndex = motion.position
                    var hasDragged = false
                    var lastHapticIndex = startIndex.roundToInt().coerceIn(0, itemCount - 1)

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break

                            if (!change.pressed) {
                                if (!hasDragged) {
                                    val tapIndex = ((change.position.x / tabWidthPx).toInt()).coerceIn(0, itemCount - 1)
                                    haptics.tick()
                                    onSelectTab(tabs[tapIndex])
                                    motion.animateTo(tapIndex)
                                } else {
                                    isDragging = false
                                    val velocityX = velocityTracker.calculateVelocity().x
                                    val curPos = motion.position
                                    val targetIndex = when {
                                        velocityX > 600f -> (curPos.toInt() + 1).coerceIn(0, itemCount - 1)
                                        velocityX < -600f -> curPos.toInt().coerceIn(0, itemCount - 1)
                                        else -> curPos.roundToInt().coerceIn(0, itemCount - 1)
                                    }
                                    if (targetIndex != selectedIndex) {
                                        haptics.tick()
                                        onSelectTab(tabs[targetIndex])
                                    }
                                    motion.release(targetIndex, initialVelocityTabsPerSec = velocityX / tabWidthPx)
                                }
                                break
                            } else {
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                val totalDeltaX = change.position.x - downX
                                if (!hasDragged) {
                                    if (totalDeltaX.absoluteValue > touchSlop) {
                                        hasDragged = true
                                        isDragging = true
                                        motion.startDrag()
                                        change.consume()
                                    }
                                } else {
                                    change.consume()
                                    val deltaIndex = totalDeltaX / tabWidthPx
                                    val rawIndex = startIndex + deltaIndex
                                    val clampedIndex = when {
                                        rawIndex < 0f -> (rawIndex * 0.25f).coerceAtLeast(-0.35f)
                                        rawIndex > maxIndex -> maxIndex + ((rawIndex - maxIndex) * 0.25f).coerceAtMost(0.35f)
                                        else -> rawIndex
                                    }
                                    motion.dragTo(clampedIndex)
                                    val currentTabZone = clampedIndex.roundToInt().coerceIn(0, itemCount - 1)
                                    if (currentTabZone != lastHapticIndex) {
                                        lastHapticIndex = currentTabZone
                                        haptics.tick()
                                    }
                                }
                            }
                        }
                    } finally {
                        if (isDragging) {
                            isDragging = false
                            val targetIndex = motion.position.roundToInt().coerceIn(0, itemCount - 1)
                            if (targetIndex != selectedIndex) {
                                haptics.tick()
                                onSelectTab(tabs[targetIndex])
                            }
                            motion.release(targetIndex)
                        }
                    }
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        LiquidSelectionPill(
            motion = motion,
            itemCount = itemCount
        )

        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { index, item ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clipToBounds(),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.graphicsLayer {
                            val dist = abs(animatedIndex - index)
                            val progress = (1f - dist).coerceIn(0f, 1f)
                            val finalProgress = if (hasTrack) 0f else progress
                            val iconSizePx = 22.dp.toPx()
                            val spacingPx = 6.dp.toPx()
                            val textWidth = (size.width - iconSizePx - spacingPx).coerceAtLeast(0f)
                            translationX = (textWidth + spacingPx) / 2f * (1f - finalProgress)
                        }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer {
                                    val dist = abs(animatedIndex - index)
                                    val progress = (1f - dist).coerceIn(0f, 1f)
                                    val s = 1.0f + 0.12f * progress
                                    scaleX = s
                                    scaleY = s
                                }
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.label,
                                tint = inactiveTint,
                                modifier = Modifier.fillMaxSize()
                            )
                            Icon(
                                imageVector = item.icon,
                                contentDescription = null,
                                tint = activeTint,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val dist = abs(animatedIndex - index)
                                        alpha = (1f - dist).coerceIn(0f, 1f)
                                    }
                            )
                        }

                        if (!hasTrack) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                color = activeTint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.graphicsLayer {
                                    val dist = abs(animatedIndex - index)
                                    val p = (1f - dist).coerceIn(0f, 1f)
                                    alpha = (p - 0.4f).coerceAtLeast(0f) * (1f / 0.6f)
                                    val s = 0.85f + 0.15f * p
                                    scaleX = s
                                    scaleY = s
                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabsCircleContent(
    tabs: List<NavTabItem>,
    selectedIndex: Int,
    onClick: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val haptics = rememberNivakHaptics()
    val activeItem = tabs.getOrElse(selectedIndex) { tabs.first() }
    val otherItems = tabs.filter { it.route != activeItem.route }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pressableScale(pressedScale = 0.86f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                haptics.tick()
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        otherItems.forEachIndexed { index, item ->
            val offsetDp = ((index - 0.5f) * 6f).dp
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = (if (tokens.isDark) Color(0xFF8A8A93) else tokens.navBarInactiveFg).copy(alpha = 0.36f),
                modifier = Modifier.size(16.dp).offset(x = offsetDp, y = offsetDp)
            )
        }
        Icon(
            imageVector = activeItem.icon,
            contentDescription = activeItem.label,
            tint = tokens.navBarActiveFg,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
private fun UnifiedPlayerMorphContent(
    playbackState: PlaybackUiState,
    progress: Float,
    externalExpandProgressProvider: () -> Float = { 0f },
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleLike: (() -> Unit)?,
    onExpandFull: () -> Unit,
    onCircleClick: () -> Unit
) {
    val song = playbackState.currentSong ?: return
    val tokens = NivakThemeTokens.colors
    val haptics = rememberNivakHaptics()
    val currentProgress by rememberUpdatedState(progress)

    val contentAlpha = (progress * 3f - 1f).coerceIn(0f, 1f)
    val ringActive by animateColorAsState(tokens.accent, tween(450), label = "mini_ring_active")
    val ringTrack = tokens.textPrimary.copy(alpha = 0.20f)
    val fgPrimary = tokens.textPrimary

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = (1f - (externalExpandProgressProvider() / 0.25f)).coerceIn(0f, 1f)
            }
            .pointerInput(song.id) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val touchSlop = viewConfiguration.touchSlop
                    var handledSwipe = false
                    val downX = down.position.x
                    val downY = down.position.y

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            if (!handledSwipe && !change.isConsumed) {
                                haptics.click()
                                if (currentProgress < 0.5f) onCircleClick() else onExpandFull()
                            }
                            break
                        }
                        val dx = change.position.x - downX
                        val dy = change.position.y - downY
                        if (!handledSwipe) {
                            if (dy < -touchSlop * 2.2f && abs(dy) > abs(dx)) {
                                handledSwipe = true
                                change.consume()
                                haptics.click()
                                onExpandFull()
                            } else if (currentProgress > 0.7f && abs(dx) > touchSlop * 3.5f && abs(dx) > abs(dy)) {
                                handledSwipe = true
                                change.consume()
                                haptics.click()
                                if (dx < 0f) onNext() else onPrevious()
                            }
                        }
                    }
                }
            }
    ) {
        // Progress ring isolated in its own leaf composable so 250ms ticks never recompose the bar
        val artOffset = 7.dp - (1.dp * progress)
        MiniPlayerProgressRing(
            fallbackPosMs = playbackState.positionMs,
            fallbackDurMs = playbackState.durationMs,
            ringTrack = ringTrack,
            ringActive = ringActive,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = artOffset - 3.dp)
                .size(54.dp)
        )

        // Shared circular album artwork anchored seamlessly inside the progress ring
        AlbumArt(
            artworkUri = song.artworkUri,
            seed = "${song.title}-${song.artist}",
            shape = CircleShape,
            iconSize = 19.dp,
            maxSizePx = 192,
            crossfade = false,
            useRotatingDiscFallback = song.contentUri.startsWith("tdlib://"),
            isPlaying = playbackState.isPlaying,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = artOffset)
                .size(48.dp)
        )

        // Expanded MiniPlayer Title + Artist + Bigger Like & Transport Controls
        if (contentAlpha > 0.01f) {
            val titleOffset = 62.dp + (10.dp * (1f - progress))
            val fgMuted = fgPrimary.copy(alpha = 0.50f)
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = titleOffset, end = 6.dp)
                    .alpha(contentAlpha),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 4.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = if (playbackState.isAutoMixing) "Mixing • ${song.title}" else song.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            lineHeight = 16.sp
                        ),
                        color = fgPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.basicMarquee()
                    )
                    Text(
                        text = song.artist,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.Normal,
                            fontSize = 11.5.sp,
                            lineHeight = 13.5.sp
                        ),
                        color = fgMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (onToggleLike != null) {
                    IconButton(
                        onClick = { haptics.confirm(); onToggleLike() },
                        modifier = Modifier.size(38.dp).pressableScale(pressedScale = 0.82f)
                    ) {
                        Icon(
                            imageVector = if (song.isLiked) NivakModernIcons.HeartFilled else NivakModernIcons.HeartOutline,
                            contentDescription = if (song.isLiked) "Unlike track" else "Like track",
                            tint = if (song.isLiked) Color(0xFFFF4D6D) else fgPrimary.copy(alpha = 0.82f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                IconButton(
                    onClick = { haptics.click(); onPlayPause() },
                    modifier = Modifier.size(42.dp).pressableScale(pressedScale = 0.84f)
                ) {
                    AnimatedPlayPauseGlyph(
                        isPlaying = playbackState.isPlaying,
                        tint = fgPrimary,
                        size = 27.dp
                    )
                }
                AnimatedSkipButton(
                    isNext = true,
                    icon = Icons.Rounded.SkipNext,
                    contentDescription = "Next track",
                    tint = fgPrimary,
                    iconSize = 26.dp,
                    onClick = { haptics.click(); onNext() },
                    modifier = Modifier.size(38.dp).clip(CircleShape)
                )
            }
        }
    }
}

@Composable
private fun MiniPlayerProgressRing(
    fallbackPosMs: Long,
    fallbackDurMs: Long,
    ringTrack: Color,
    ringActive: Color,
    modifier: Modifier = Modifier
) {
    val posFlow = LocalPlaybackPositionFlow.current
    val posState by (posFlow?.collectAsState() ?: remember { mutableStateOf(PlaybackPositionState(fallbackPosMs, fallbackDurMs, 0L)) })
    val pos = if (posState.durationMs > 0L || posState.positionMs > 0L) posState.positionMs else fallbackPosMs
    val dur = if (posState.durationMs > 0L) posState.durationMs else fallbackDurMs
    val fraction = if (dur > 0L) (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f

    Canvas(modifier = modifier) {
        val sw = 2.8.dp.toPx()
        drawCircle(color = ringTrack, style = Stroke(width = sw))
        if (fraction > 0f) {
            drawArc(
                color = ringActive,
                startAngle = -90f,
                sweepAngle = 360f * fraction,
                useCenter = false,
                style = Stroke(width = sw, cap = StrokeCap.Round)
            )
        }
    }
}
