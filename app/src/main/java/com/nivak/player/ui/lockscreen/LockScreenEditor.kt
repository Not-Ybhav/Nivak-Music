package com.nivak.player.ui.lockscreen

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropPortrait
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.nivak.player.R
import com.nivak.player.domain.model.AppSettings
import com.nivak.player.domain.model.LockScreenBackgroundStyle
import com.nivak.player.domain.model.LockScreenCanvasPriority
import com.nivak.player.domain.model.LockScreenCanvasStyle
import com.nivak.player.domain.model.LockScreenCardStyle
import com.nivak.player.domain.model.LockScreenClockColor
import com.nivak.player.domain.model.LockScreenClockFont
import com.nivak.player.domain.model.PlaybackUiState
import com.nivak.player.domain.model.Song
import com.nivak.player.ui.components.AnimatedArtworkRepository
import com.nivak.player.ui.components.ClosedNotificationFrame
import com.nivak.player.ui.components.GlassOverlayCard
import com.nivak.player.ui.components.LiquidAnchorEdge
import com.nivak.player.ui.components.LocalNivakHazeState
import com.nivak.player.ui.components.LocalNivakOverlayPortal
import com.nivak.player.ui.components.PopupMorphSample
import com.nivak.player.ui.components.computeLiquidPopupBounds
import com.nivak.player.ui.components.fallbackGradientColors
import com.nivak.player.ui.components.nivakBackdropSource
import com.nivak.player.ui.components.nivakObsidianGlassEffect
import com.nivak.player.ui.components.notificationDuration
import com.nivak.player.ui.components.popupMorphSample
import com.nivak.player.ui.components.rememberPaletteColor
import com.nivak.player.ui.player.LocalArtworkStardustPalette
import com.nivak.player.ui.player.rememberStardustDynamicPalette
import com.nivak.player.ui.settings.SettingsPreferenceActions
import com.nivak.player.ui.theme.NivakSwitch
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.ui.theme.rememberArtworkPalette4
import com.nivak.player.ui.theme.rememberNivakHaptics
import dev.chrisbanes.haze.HazeState
import kotlin.math.roundToInt

private enum class EditorSheet {
    NONE,
    CLOCK_DUAL_MENUS,
    CANVAS_STYLE,
    SONG_CARD,
    BACKGROUND,
}

private const val MIN_CLOCK_SCALE_X = 0.75f
private const val MAX_CLOCK_SCALE_X = 1.65f
private const val MIN_CLOCK_SCALE_Y = 0.90f
private const val MAX_CLOCK_SCALE_Y = 2.65f

/**
 * Full-screen interactive Lock Screen customizer launched from the Edit icon below
 * Lock Screen Preview. Lets users customize the clock face (tap for 2 bottom menus,
 * long-press to drag width & height directly from the resize box), Canvas Style
 * (long-press artwork), Song Card, and Background.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LockScreenEditorDialog(
    currentSong: Song?,
    isPlaying: Boolean,
    settings: AppSettings,
    spotifyHasCookie: Boolean,
    actions: SettingsPreferenceActions,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val tokens = NivakThemeTokens.colors
        val haptics = rememberNivakHaptics()
        val density = LocalDensity.current

        var defaultArtworkUrl by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(currentSong?.id) {
            if (currentSong == null && defaultArtworkUrl == null) {
                defaultArtworkUrl = AnimatedArtworkRepository.resolveTrackArtworkUrl(
                    artist = "Michael Jackson",
                    title = "Human Nature",
                    album = "Thriller",
                )
            }
        }
        val song = remember(currentSong, defaultArtworkUrl) {
            currentSong ?: defaultHumanNaturePreviewSong(defaultArtworkUrl)
        }
        val fakePlaybackState = remember(song, isPlaying, currentSong) {
            PlaybackUiState(
                currentSong = song,
                isPlaying = isPlaying || currentSong == null,
                durationMs = song.durationMs.coerceAtLeast(180_000L),
            )
        }

        val haze = remember { HazeState() }
        val fallbackColors = remember(song.title, song.artist) { fallbackGradientColors("${song.title}-${song.artist}") }
        val artworkColors = rememberArtworkPalette4(
            artworkUri = song.artworkUri,
            fallbackColors = fallbackColors,
            isDark = true,
        )
        val accentColor = rememberPaletteColor(
            artworkUri = song.artworkUri,
            seed = "${song.title}-${song.artist}",
            defaultColor = tokens.accent,
        )
        val stardustPalette = rememberStardustDynamicPalette(
            artworkColors = artworkColors,
            fallbackAccent = accentColor,
            isDarkSurface = true,
        )

        var activeSheet by remember { mutableStateOf(EditorSheet.NONE) }
        var isResizingClock by remember { mutableStateOf(false) }
        var liveClockScaleX by remember(settings.lockScreenClockScaleX) {
            mutableFloatStateOf(settings.lockScreenClockScaleX.coerceIn(MIN_CLOCK_SCALE_X, MAX_CLOCK_SCALE_X))
        }
        var liveClockScaleY by remember(settings.lockScreenClockScaleY) {
            mutableFloatStateOf(settings.lockScreenClockScaleY.coerceIn(MIN_CLOCK_SCALE_Y, MAX_CLOCK_SCALE_Y))
        }
        var liveGlassOpacity by remember(settings.lockScreenClockGlassOpacity) {
            mutableFloatStateOf(settings.lockScreenClockGlassOpacity.coerceIn(0.15f, 0.75f))
        }

        var activeAnchorBounds by remember { mutableStateOf<Rect?>(null) }
        var clockBounds by remember { mutableStateOf<Rect?>(null) }
        var artBounds by remember { mutableStateOf<Rect?>(null) }
        var cardBounds by remember { mutableStateOf<Rect?>(null) }
        var bgChipBounds by remember { mutableStateOf<Rect?>(null) }

        var cardTop by remember { mutableStateOf(0.dp) }
        var isVideoActive by remember(song.id) { mutableStateOf(false) }
        var isSpotifyCanvas by remember(song.id) { mutableStateOf(false) }
        var clipAspect by remember(song.id) { mutableFloatStateOf(0f) }

        val allowAnimated = settings.lockScreenAnimatedArtwork
        val spotifyAllowed = allowAnimated && spotifyHasCookie
        val prioritizeSpotify = spotifyAllowed &&
            settings.lockScreenCanvasPriority == LockScreenCanvasPriority.SPOTIFY
        val spotifyShowing = isVideoActive && isSpotifyCanvas
        val stillAlpha by animateFloatAsState(if (isVideoActive) 0f else 1f, tween(420), label = "editorStill")

        val useGradientBackdrop = settings.lockScreenCanvasStyle == LockScreenCanvasStyle.CIRCULAR ||
            settings.lockScreenBackgroundStyle == LockScreenBackgroundStyle.ANIMATED_GRADIENT
        val resolvedBgStyle = if (useGradientBackdrop && settings.lockScreenBackgroundStyle != LockScreenBackgroundStyle.PURE_BLACK) {
            LockScreenBackgroundStyle.ANIMATED_GRADIENT
        } else {
            settings.lockScreenBackgroundStyle
        }

        val clockTint = artworkColors.firstOrNull() ?: accentColor

        fun commitClockSize() {
            actions.onLockScreenClockScaleXChange(liveClockScaleX)
            actions.onLockScreenClockScaleYChange(liveClockScaleY)
        }

        CompositionLocalProvider(
            LocalArtworkStardustPalette provides stardustPalette,
            LocalNivakHazeState provides haze,
            LocalNivakOverlayPortal provides null,
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
            ) {
                val width = maxWidth
                val height = maxHeight
                val tallArtwork = settings.lockScreenTallArtwork
                val stillHeight = if (tallArtwork) width * 4f / 3f else width
                val clipPortrait = clipAspect in 0.1f..0.95f
                val clipHeight = when {
                    spotifyShowing -> height
                    clipPortrait -> minOf(width / clipAspect, height * 0.72f).coerceAtLeast(stillHeight)
                    else -> stillHeight
                }
                val stillTop = artTop(cardTop, height, stillHeight)
                val clipTop = artTop(cardTop, height, clipHeight)
                val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                val clockExpandExtra = ((liveClockScaleY - 1f).coerceAtLeast(0f) * 72f).dp
                val topBlurHeight = statusTop + (if (settings.lockScreenLargeClock) 168.dp else 96.dp) + clockExpandExtra

                // 1. Live Lock Screen Background & Artwork/Canvas Layer
                // Disabled when resizing clock so dragging down/wide never triggers background or canvas menus.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .nivakBackdropSource(haze)
                        .then(
                            if (!isResizingClock) {
                                Modifier.combinedClickable(
                                    onClick = {
                                        activeAnchorBounds = bgChipBounds
                                        activeSheet = EditorSheet.BACKGROUND
                                    },
                                    onLongClick = {
                                        haptics.confirm()
                                        activeAnchorBounds = artBounds
                                        activeSheet = EditorSheet.CANVAS_STYLE
                                    },
                                )
                            } else Modifier
                        ),
                ) {
                    LockScreenBackdropLayer(
                        artworkUri = song.artworkUri,
                        artworkColors = artworkColors,
                        backgroundStyle = resolvedBgStyle,
                        blurDp = 54.dp,
                    )
                    LockScreenArtworkStage(
                        song = song,
                        isPlaying = fakePlaybackState.isPlaying,
                        settings = settings.copy(
                            lockScreenClockScaleX = liveClockScaleX,
                            lockScreenClockScaleY = liveClockScaleY,
                            lockScreenClockGlassOpacity = liveGlassOpacity,
                        ),
                        spotifyAllowed = spotifyAllowed,
                        prioritizeSpotify = prioritizeSpotify,
                        forceOriginalThumbnail = false,
                        allowAnimated = allowAnimated,
                        isVideoActive = isVideoActive,
                        spotifyShowing = spotifyShowing,
                        stillAlpha = stillAlpha,
                        width = width,
                        height = height,
                        cardTop = cardTop,
                        stillHeight = stillHeight,
                        stillTop = stillTop,
                        clipHeight = clipHeight,
                        clipTop = clipTop,
                        artworkColors = artworkColors,
                        accentColor = accentColor,
                        onVideoActiveChange = { isVideoActive = it },
                        onVideoSourceKindChange = { isSpotifyCanvas = it },
                        onVideoAspectRatioChange = { clipAspect = it },
                    )
                    if (settings.lockScreenCanvasStyle == LockScreenCanvasStyle.IMMERSIVE &&
                        !spotifyShowing &&
                        isVideoActive
                    ) {
                        LockScreenImmersiveVideoMask(
                            artworkUri = song.artworkUri,
                            artworkColors = artworkColors,
                            backgroundStyle = resolvedBgStyle,
                            clipTop = clipTop,
                            clipHeight = clipHeight,
                            blurDp = 54.dp,
                        )
                    }
                }

                // Top blur band under status bar & clock
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(topBlurHeight)
                        .lockGlass(haze, edgeBlurStyle) {
                            mask = Brush.verticalGradient(0f to Color.Black, 0.55f to Color.Black.copy(alpha = 0.6f), 1f to Color.Transparent)
                        }
                        .background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.28f), 1f to Color.Transparent)),
                )

                // Full-screen blocker while resizing clock so stray drags outside the box never open any menu
                if (isResizingClock) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .zIndex(5f)
                            .pointerInput(Unit) {
                                detectTapGestures {
                                    isResizingClock = false
                                    commitClockSize()
                                }
                            }
                            .pointerInput(Unit) {
                                // Swallow stray drags so underlying artwork/backdrop never sees them
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    liveClockScaleX = (liveClockScaleX + dragAmount.x / 260f)
                                        .coerceIn(MIN_CLOCK_SCALE_X, MAX_CLOCK_SCALE_X)
                                    liveClockScaleY = (liveClockScaleY + dragAmount.y / 200f)
                                        .coerceIn(MIN_CLOCK_SCALE_Y, MAX_CLOCK_SCALE_Y)
                                }
                            },
                    )
                }

                // 2. Editor Foreground Chrome
                Column(
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxSize()
                        .zIndex(if (isResizingClock) 10f else 2f)
                        .padding(bottom = 27.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Top Editor Close & Hint Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = statusTop + 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.52f))
                                .border(0.85.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                                .pressableScale(0.92f)
                                .clickable {
                                    haptics.click()
                                    if (isResizingClock) {
                                        commitClockSize()
                                    }
                                    onDismiss()
                                }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.Close, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Text("Done", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Color.White)
                        }

                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.44f))
                                .border(0.75.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Rounded.TouchApp, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(14.dp))
                            Text(
                                text = if (isResizingClock) "Drag box or corners to resize" else "Tap clock • Hold clock or art",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.88f),
                                maxLines = 1,
                            )
                        }
                    }

                    // Upper Stage: Editable Clock + Long-press Artwork Hit Zone
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        // Interactive Clock Box (tap -> 2 bottom menus; long-press -> dual-axis resize box)
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 8.dp)
                                .onGloballyPositioned { clockBounds = it.boundsInRoot() }
                                .then(
                                    if (isResizingClock) {
                                        Modifier
                                            .clip(RoundedCornerShape(24.dp))
                                            .background(Color.Black.copy(alpha = 0.22f))
                                            .border(
                                                1.6.dp,
                                                Brush.linearGradient(
                                                    listOf(
                                                        Color.White.copy(alpha = 0.90f),
                                                        accentColor.copy(alpha = 0.82f),
                                                    )
                                                ),
                                                RoundedCornerShape(24.dp),
                                            )
                                            // Drag directly anywhere on/in the box to resize width & height smoothly!
                                            .pointerInput(Unit) {
                                                detectDragGestures(
                                                    onDragEnd = { commitClockSize() },
                                                    onDragCancel = { commitClockSize() },
                                                ) { change, dragAmount ->
                                                    change.consume()
                                                    liveClockScaleX = (liveClockScaleX + dragAmount.x / 230f)
                                                        .coerceIn(MIN_CLOCK_SCALE_X, MAX_CLOCK_SCALE_X)
                                                    liveClockScaleY = (liveClockScaleY + dragAmount.y / 190f)
                                                        .coerceIn(MIN_CLOCK_SCALE_Y, MAX_CLOCK_SCALE_Y)
                                                }
                                            }
                                            .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 38.dp)
                                    } else {
                                        Modifier
                                            .clip(RoundedCornerShape(22.dp))
                                            .border(
                                                0.9.dp,
                                                Color.White.copy(alpha = 0.24f),
                                                RoundedCornerShape(22.dp),
                                            )
                                            .combinedClickable(
                                                onClick = {
                                                    haptics.click()
                                                    activeAnchorBounds = clockBounds
                                                    activeSheet = EditorSheet.CLOCK_DUAL_MENUS
                                                },
                                                onLongClick = {
                                                    haptics.confirm()
                                                    if (!settings.lockScreenLargeClock) {
                                                        actions.onLockScreenLargeClockChange(true)
                                                    }
                                                    isResizingClock = true
                                                },
                                            )
                                            .padding(horizontal = 14.dp, vertical = 8.dp)
                                    }
                                ),
                        ) {
                            LockScreenClock(
                                large = settings.lockScreenLargeClock,
                                clockColor = settings.lockScreenClockColor,
                                clockFont = settings.lockScreenClockFont,
                                clockThin = settings.lockScreenClockThin,
                                clockScaleX = liveClockScaleX,
                                clockScaleY = liveClockScaleY,
                                glassOpacity = liveGlassOpacity,
                                dynamicTint = clockTint,
                                haze = haze,
                                modifier = Modifier.align(Alignment.TopCenter),
                            )

                            if (isResizingClock) {
                                val atMaxY = liveClockScaleY >= MAX_CLOCK_SCALE_Y - 0.01f
                                // Right-edge width drag handle
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .size(width = 16.dp, height = 44.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.85f))
                                        .pointerInput(Unit) {
                                            detectHorizontalDragGestures(
                                                onDragEnd = { commitClockSize() },
                                                onDragCancel = { commitClockSize() },
                                            ) { change, dragAmount ->
                                                change.consume()
                                                liveClockScaleX = (liveClockScaleX + dragAmount / 220f)
                                                    .coerceIn(MIN_CLOCK_SCALE_X, MAX_CLOCK_SCALE_X)
                                            }
                                        },
                                )

                                // Bottom bar inside the resize box: Vertical stretch pill + Corner dual-axis grip + Done/Reset
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(top = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    // Vertical stretch handle
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (atMaxY) accentColor else Color.White.copy(alpha = 0.94f))
                                            .pointerInput(Unit) {
                                                detectVerticalDragGestures(
                                                    onDragEnd = { commitClockSize() },
                                                    onDragCancel = { commitClockSize() },
                                                ) { change, dragAmount ->
                                                    change.consume()
                                                    val next = (liveClockScaleY + dragAmount / 180f)
                                                        .coerceIn(MIN_CLOCK_SCALE_Y, MAX_CLOCK_SCALE_Y)
                                                    if ((next == MAX_CLOCK_SCALE_Y && liveClockScaleY < MAX_CLOCK_SCALE_Y) ||
                                                        (next == MIN_CLOCK_SCALE_Y && liveClockScaleY > MIN_CLOCK_SCALE_Y)
                                                    ) {
                                                        haptics.tick()
                                                    }
                                                    liveClockScaleY = next
                                                }
                                            }
                                            .padding(horizontal = 14.dp, vertical = 4.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Icon(Icons.Rounded.DragHandle, "Drag height", tint = Color.Black, modifier = Modifier.size(15.dp))
                                            Text(
                                                text = if (atMaxY) "Max" else "${(liveClockScaleX * 100).roundToInt()}×${(liveClockScaleY * 100).roundToInt()}%",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.Black,
                                            )
                                        }
                                    }

                                    // Corner dual-axis diagonal grip (resize both width & height at once)
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.92f))
                                            .pointerInput(Unit) {
                                                detectDragGestures(
                                                    onDragEnd = { commitClockSize() },
                                                    onDragCancel = { commitClockSize() },
                                                ) { change, dragAmount ->
                                                    change.consume()
                                                    liveClockScaleX = (liveClockScaleX + dragAmount.x / 210f)
                                                        .coerceIn(MIN_CLOCK_SCALE_X, MAX_CLOCK_SCALE_X)
                                                    liveClockScaleY = (liveClockScaleY + dragAmount.y / 180f)
                                                        .coerceIn(MIN_CLOCK_SCALE_Y, MAX_CLOCK_SCALE_Y)
                                                }
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.OpenWith, "Resize width & height", tint = Color.Black, modifier = Modifier.size(15.dp))
                                    }

                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.72f))
                                            .border(0.75.dp, Color.White.copy(alpha = 0.38f), CircleShape)
                                            .clickable {
                                                haptics.click()
                                                isResizingClock = false
                                                commitClockSize()
                                            }
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                    ) {
                                        Text("Done", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }
                            }
                        }

                        // Center Artwork Hit Zone (disabled while resizing clock so drags don't pop Canvas menu!)
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth(0.78f)
                                .height(120.dp)
                                .onGloballyPositioned { artBounds = it.boundsInRoot() }
                                .then(
                                    if (!isResizingClock) {
                                        Modifier.combinedClickable(
                                            onClick = {},
                                            onLongClick = {
                                                haptics.confirm()
                                                activeAnchorBounds = artBounds
                                                activeSheet = EditorSheet.CANVAS_STYLE
                                            },
                                        )
                                    } else Modifier
                                ),
                        )
                    }

                    // Quick Edit Category Dock right above Song Card (fades/disabled during clock resize)
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        EditorSectionChip(
                            icon = Icons.Rounded.Schedule,
                            label = "Clock face",
                            enabled = !isResizingClock,
                            onPositioned = {},
                            onClick = {
                                activeAnchorBounds = clockBounds
                                activeSheet = EditorSheet.CLOCK_DUAL_MENUS
                            },
                        )
                        EditorSectionChip(
                            icon = Icons.Rounded.AutoAwesome,
                            label = "Canvas: ${settings.lockScreenCanvasStyle.displayName}",
                            enabled = !isResizingClock,
                            onPositioned = {},
                            onClick = {
                                activeAnchorBounds = artBounds
                                activeSheet = EditorSheet.CANVAS_STYLE
                            },
                        )
                        EditorSectionChip(
                            icon = Icons.Rounded.Style,
                            label = "Song card",
                            enabled = !isResizingClock,
                            onPositioned = {},
                            onClick = {
                                activeAnchorBounds = cardBounds
                                activeSheet = EditorSheet.SONG_CARD
                            },
                        )
                        EditorSectionChip(
                            icon = Icons.Rounded.Gradient,
                            label = "Background",
                            enabled = !isResizingClock,
                            onPositioned = { bgChipBounds = it },
                            onClick = {
                                activeAnchorBounds = bgChipBounds
                                activeSheet = EditorSheet.BACKGROUND
                            },
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    // Live Editable Media Card (disabled while resizing clock)
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 13.dp)
                            .onGloballyPositioned { coords ->
                                cardBounds = coords.boundsInRoot()
                                cardTop = with(density) { coords.positionInParent().y.toDp() }
                            }
                            .then(
                                if (!isResizingClock) {
                                    Modifier.combinedClickable(
                                        onClick = {
                                            haptics.click()
                                            activeAnchorBounds = cardBounds
                                            activeSheet = EditorSheet.SONG_CARD
                                        },
                                        onLongClick = {
                                            haptics.confirm()
                                            activeAnchorBounds = artBounds
                                            activeSheet = EditorSheet.CANVAS_STYLE
                                        },
                                    )
                                } else Modifier
                            ),
                    ) {
                        LockMediaCard(
                            song = song,
                            playbackState = fakePlaybackState,
                            smoothPositionMs = 46_000L,
                            isSeeking = false,
                            seekSliderFraction = 0.28f,
                            settings = settings,
                            accentColor = accentColor,
                            lyricsOpen = false,
                            onToggleLyrics = {
                                if (!isResizingClock) {
                                    activeAnchorBounds = cardBounds
                                    activeSheet = EditorSheet.SONG_CARD
                                }
                            },
                            onSeekChange = {},
                            onSeekFinish = {},
                            onToggleLike = {},
                            onPrevious = {},
                            onPlayPause = {},
                            onNext = {},
                            haze = haze,
                        )
                    }

                    Spacer(Modifier.height(19.dp))

                    // Standard Flashlight & Nivak App Quick Action Buttons (no custom replacement)
                    if (!settings.lockScreenQuickActions) {
                        Spacer(Modifier.height(QUICK_ACTION_SIZE))
                    } else {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 49.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(QUICK_ACTION_SIZE)
                                    .clip(CircleShape)
                                    .lockGlass(haze, buttonGlassStyle, fallbackColor = Color(0x8814161D))
                                    .background(Color.Black.copy(alpha = 0.16f))
                                    .border(0.8.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.FlashlightOff, "Flashlight", tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .size(QUICK_ACTION_SIZE)
                                    .clip(CircleShape)
                                    .lockGlass(haze, buttonGlassStyle, fallbackColor = Color(0x8814161D))
                                    .background(Color.Black.copy(alpha = 0.16f))
                                    .border(0.8.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.ic_nivak_foreground),
                                    contentDescription = "Open Nivak",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(34.dp).clip(CircleShape),
                                )
                            }
                        }
                    }
                }

                HomeIndicator(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp),
                )

                // 3. Bottom Sheets in Exact Player 3-Dots Obsidian Liquid Glass Morph Animation
                when (activeSheet) {
                    EditorSheet.CLOCK_DUAL_MENUS -> {
                        ClockDualBottomMenusSheet(
                            settings = settings,
                            liveScaleX = liveClockScaleX,
                            liveScaleY = liveClockScaleY,
                            liveGlassOpacity = liveGlassOpacity,
                            dynamicTint = clockTint,
                            anchorBoundsInRoot = activeAnchorBounds,
                            onClockColorChange = actions.onLockScreenClockColorChange,
                            onClockFontChange = { font ->
                                actions.onLockScreenClockFontChange(font)
                            },
                            onClockThinChange = actions.onLockScreenClockThinChange,
                            onLargeClockChange = actions.onLockScreenLargeClockChange,
                            onGlassOpacitySlide = { liveGlassOpacity = it },
                            onGlassOpacityCommit = { actions.onLockScreenClockGlassOpacityChange(liveGlassOpacity) },
                            onResetScale = {
                                liveClockScaleX = 1.0f
                                liveClockScaleY = 1.0f
                                commitClockSize()
                            },
                            onEnterResize = {
                                activeSheet = EditorSheet.NONE
                                if (!settings.lockScreenLargeClock) {
                                    actions.onLockScreenLargeClockChange(true)
                                }
                                isResizingClock = true
                            },
                            onDismiss = {
                                actions.onLockScreenClockGlassOpacityChange(liveGlassOpacity)
                                activeSheet = EditorSheet.NONE
                            },
                        )
                    }
                    EditorSheet.CANVAS_STYLE -> {
                        GlassOverlayCard(
                            title = "Canvas Style",
                            subtitle = "Customize how the album art and Canvas look on your lock screen",
                            centeredHeader = true,
                            anchorBoundsInRoot = activeAnchorBounds,
                            anchorEdge = LiquidAnchorEdge.BOTTOM_CENTER,
                            onDismiss = { activeSheet = EditorSheet.NONE },
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    LockScreenCanvasStyle.entries.forEach { style ->
                                        val selected = settings.lockScreenCanvasStyle == style
                                        CanvasStyleChoiceCard(
                                            style = style,
                                            selected = selected,
                                            accent = accentColor,
                                            onClick = {
                                                haptics.tick()
                                                actions.onLockScreenCanvasStyleChange(style)
                                            },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                                SheetToggleLine(
                                    icon = Icons.Rounded.AutoAwesome,
                                    title = "Animated canvas",
                                    subtitle = "Plays live Apple Music or Spotify Canvas",
                                    checked = settings.lockScreenAnimatedArtwork,
                                    onCheckedChange = actions.onLockScreenAnimatedArtworkChange,
                                )
                                if (settings.lockScreenCanvasStyle == LockScreenCanvasStyle.IMMERSIVE ||
                                    settings.lockScreenCanvasStyle == LockScreenCanvasStyle.BOX
                                ) {
                                    SheetToggleLine(
                                        icon = Icons.Rounded.CropPortrait,
                                        title = "Tall 3:4 frame",
                                        subtitle = "Use a taller vertical aspect ratio for covers",
                                        checked = settings.lockScreenTallArtwork,
                                        onCheckedChange = actions.onLockScreenTallArtworkChange,
                                    )
                                }
                            }
                        }
                    }
                    EditorSheet.SONG_CARD -> {
                        GlassOverlayCard(
                            title = "Song Card",
                            subtitle = "Choose the glass treatment of the playback card",
                            centeredHeader = true,
                            anchorBoundsInRoot = activeAnchorBounds,
                            anchorEdge = LiquidAnchorEdge.BOTTOM_CENTER,
                            onDismiss = { activeSheet = EditorSheet.NONE },
                        ) { dismiss ->
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                LockScreenCardStyle.entries.forEach { style ->
                                    val selected = settings.lockScreenCardStyle == style
                                    SheetOptionRow(
                                        title = style.displayName,
                                        subtitle = when (style) {
                                            LockScreenCardStyle.FROSTED -> "Neutral translucent frosted glass"
                                            LockScreenCardStyle.TINTED -> "Soft liquid glass tinted to the song palette"
                                            LockScreenCardStyle.DARK -> "Deep high-contrast obsidian glass"
                                        },
                                        selected = selected,
                                        accent = accentColor,
                                        onClick = {
                                            haptics.tick()
                                            actions.onLockScreenCardStyleChange(style)
                                        },
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                SheetToggleLine(
                                    icon = Icons.Rounded.FlashlightOn,
                                    title = "Flashlight & Nivak buttons",
                                    subtitle = "Show the flashlight and Nivak app shortcuts below the card",
                                    checked = settings.lockScreenQuickActions,
                                    onCheckedChange = {
                                        actions.onLockScreenQuickActionsChange(it)
                                        if (!it) dismiss()
                                    },
                                )
                            }
                        }
                    }
                    EditorSheet.BACKGROUND -> {
                        GlassOverlayCard(
                            title = "Lock Screen Background",
                            subtitle = if (settings.lockScreenCanvasStyle == LockScreenCanvasStyle.CIRCULAR) {
                                "Circular canvas style uses a live animated gradient unless set to Pure Dark"
                            } else {
                                "Choose the backdrop behind the clock and player"
                            },
                            centeredHeader = true,
                            anchorBoundsInRoot = activeAnchorBounds,
                            anchorEdge = LiquidAnchorEdge.BOTTOM_CENTER,
                            onDismiss = { activeSheet = EditorSheet.NONE },
                        ) { dismiss ->
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                LockScreenBackgroundStyle.entries.forEach { bg ->
                                    val selected = settings.lockScreenBackgroundStyle == bg
                                    SheetOptionRow(
                                        title = bg.displayName,
                                        subtitle = when (bg) {
                                            LockScreenBackgroundStyle.AUTO_BLUR -> "Heavily blurred album artwork backdrop"
                                            LockScreenBackgroundStyle.ANIMATED_GRADIENT -> "Flowing multi-point animated song colors"
                                            LockScreenBackgroundStyle.PURE_BLACK -> "Clean true-black OLED background"
                                        },
                                        selected = selected,
                                        accent = accentColor,
                                        onClick = {
                                            haptics.tick()
                                            actions.onLockScreenBackgroundStyleChange(bg)
                                            dismiss()
                                        },
                                    )
                                }
                            }
                        }
                    }
                    EditorSheet.NONE -> Unit
                }
            }
        }
    }
}

/**
 * Dual stacked bottom menus opened when tapping the Clock Face inside the Lock Screen Editor.
 * Replicates the player screen's 3-dots Obsidian Hermite Liquid Glass bottom-up morph animation:
 * - Menu 1: Color (White / Frosted Glass / Dynamic) & 6 distinct real-time Clock Fonts
 * - Menu 2: Large / Compact / Thin wireframe toggle, Resize trigger, and smooth Glass opacity slider.
 */
@Composable
private fun ClockDualBottomMenusSheet(
    settings: AppSettings,
    liveScaleX: Float,
    liveScaleY: Float,
    liveGlassOpacity: Float,
    dynamicTint: Color,
    anchorBoundsInRoot: Rect?,
    onClockColorChange: (LockScreenClockColor) -> Unit,
    onClockFontChange: (LockScreenClockFont) -> Unit,
    onClockThinChange: (Boolean) -> Unit,
    onLargeClockChange: (Boolean) -> Unit,
    onGlassOpacitySlide: (Float) -> Unit,
    onGlassOpacityCommit: () -> Unit,
    onResetScale: () -> Unit,
    onEnterResize: () -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = rememberNivakHaptics()
    val hazeState = LocalNivakHazeState.current
    val density = LocalDensity.current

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

    LaunchedEffect(targetVisible) {
        val from = sample
        val duration = notificationDuration(targetVisible)
        animate(
            initialValue = 0f,
            targetValue = duration.toFloat(),
            animationSpec = tween(duration, easing = LinearEasing),
        ) { ms, _ ->
            sample = popupMorphSample(ms, targetVisible, from)
        }
        if (!targetVisible) onDismiss()
    }

    val frame = sample.frame
    val openFrac = frame.width.coerceIn(0f, 1f)
    val slideOffsetY = with(density) { (1f - openFrac) * 44.dp.toPx() }
    val fgPrimary = Color.White
    val fgMuted = Color.White.copy(alpha = 0.68f)
    val isFrostedOrDynamic = settings.lockScreenClockColor != LockScreenClockColor.WHITE
    val fontsLimited = remember { LockScreenClockFont.entries.take(6) }
    val glassFill = Color(0xFF10131B).copy(alpha = if (hazeState != null) 0.56f else 0.90f)
    val cardBorder = Color.White.copy(alpha = 0.18f)
    val cardShape = RoundedCornerShape(28.dp)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(28f)
            .onGloballyPositioned { origin = it.positionInRoot() },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = openFrac }
                .background(Color.Black.copy(alpha = 0.24f))
                .pointerInput(Unit) { detectTapGestures { dismissAnimated() } },
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 14.dp)
                .onGloballyPositioned { coords ->
                    val p = coords.positionInRoot()
                    panel = Rect(p.x, p.y, p.x + coords.size.width, p.y + coords.size.height)
                }
                .graphicsLayer {
                    val target = if (!targetVisible && !closingPanel.isEmpty) closingPanel else panel
                    val bounds = anchorBoundsInRoot
                    if (bounds != null && !target.isEmpty && target.width > 1f && target.height > 1f) {
                        val spec = computeLiquidPopupBounds(
                            source = bounds,
                            target = target,
                            origin = origin,
                            frame = frame,
                            anchorEdge = LiquidAnchorEdge.BOTTOM_CENTER,
                            rtl = false,
                            maxCornerRadiusPx = with(density) { 28.dp.toPx() },
                        )
                        alpha = (1f - sample.triggerAlpha) * openFrac.coerceIn(0f, 1f)
                        scaleX = (spec.rect.width / target.width).coerceIn(0.35f, 1.15f)
                        scaleY = (spec.rect.height / target.height).coerceIn(0.35f, 1.15f)
                        translationX = (spec.rect.center.x - target.center.x) * 0.25f
                        translationY = ((spec.rect.center.y - target.center.y) * 0.18f) + slideOffsetY
                    } else {
                        alpha = openFrac
                        translationY = slideOffsetY
                    }
                }
                .pointerInput(Unit) { detectTapGestures { /* consume taps on cards */ } },
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // MENU 1: Color (White / Frosted Glass / Dynamic) & Fonts (6 distinct fonts, rendered synchronously)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .then(
                        if (hazeState != null) {
                            Modifier.nivakObsidianGlassEffect(
                                hazeState = hazeState,
                                shape = cardShape,
                                isDark = true,
                            )
                        } else {
                            Modifier.background(glassFill).border(0.85.dp, cardBorder, cardShape)
                        }
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Clock Style & Font",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = fgPrimary,
                    )
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .clickable { dismissAnimated() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Close, "Close", tint = fgPrimary, modifier = Modifier.size(16.dp))
                    }
                }

                // 3 Clock Color Options: White, Frosted Glass, Dynamic
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LockScreenClockColor.entries.forEach { colorOption ->
                        val selected = settings.lockScreenClockColor == colorOption
                        val swatchBrush = when (colorOption) {
                            LockScreenClockColor.WHITE -> Brush.linearGradient(listOf(Color.White, Color(0xFFE6EAF2)))
                            LockScreenClockColor.FROSTED_GLASS -> Brush.linearGradient(
                                listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.16f))
                            )
                            LockScreenClockColor.DYNAMIC -> Brush.linearGradient(
                                listOf(
                                    lerp(dynamicTint, Color.White, 0.25f).copy(alpha = 0.85f),
                                    dynamicTint.copy(alpha = 0.42f),
                                )
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (selected) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.06f))
                                .border(
                                    width = if (selected) 1.4.dp else 0.75.dp,
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(16.dp),
                                )
                                .clickable {
                                    haptics.tick()
                                    onClockColorChange(colorOption)
                                }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(swatchBrush)
                                    .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        null,
                                        tint = if (colorOption == LockScreenClockColor.WHITE) Color.Black else Color.White,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                            Text(
                                text = colorOption.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = fgPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // 6 Fonts Grid (2 rows x 3 columns, max 6 fonts)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    fontsLimited.chunked(3).forEach { rowFonts ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowFonts.forEach { fontOption ->
                                val selected = settings.lockScreenClockFont == fontOption && !settings.lockScreenClockThin
                                val family = remember(fontOption) { resolveClockFontFamily(fontOption, thin = false) }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(if (selected) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.06f))
                                        .border(
                                            width = if (selected) 1.4.dp else 0.75.dp,
                                            color = if (selected) Color.White else Color.White.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(16.dp),
                                        )
                                        .clickable {
                                            haptics.tick()
                                            onClockThinChange(false)
                                            onClockFontChange(fontOption)
                                        }
                                        .padding(vertical = 8.dp, horizontal = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        text = "12:00",
                                        fontFamily = family,
                                        fontSize = 21.sp,
                                        color = fgPrimary,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = fontOption.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) fgPrimary else fgMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // MENU 2: Layout, Thin Tall line style (Image 4), Resize box trigger & silky smooth Glass slider
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .then(
                        if (hazeState != null) {
                            Modifier.nivakObsidianGlassEffect(
                                hazeState = hazeState,
                                shape = cardShape,
                                isDark = true,
                            )
                        } else {
                            Modifier.background(glassFill).border(0.85.dp, cardBorder, cardShape)
                        }
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // Large / Compact switcher
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf("Large" to true, "Compact" to false).forEach { (label, large) ->
                            val selected = settings.lockScreenLargeClock == large
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(if (selected) Color.White.copy(alpha = 0.22f) else Color.Transparent)
                                    .clickable {
                                        haptics.tick()
                                        onLargeClockChange(large)
                                    }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = fgPrimary,
                                )
                            }
                        }
                    }

                    // Thin Tall line style pill (matches thin condensed lock screen style)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (settings.lockScreenClockThin) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.10f))
                            .border(
                                width = if (settings.lockScreenClockThin) 1.2.dp else 0.75.dp,
                                color = if (settings.lockScreenClockThin) Color.White else Color.White.copy(alpha = 0.20f),
                                shape = RoundedCornerShape(14.dp),
                            )
                            .clickable {
                                haptics.tick()
                                onClockThinChange(!settings.lockScreenClockThin)
                            }
                            .padding(horizontal = 11.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = "Thin",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = fgPrimary,
                        )
                    }

                    // Width & Height Resize box button
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(14.dp))
                            .clickable {
                                haptics.click()
                                onEnterResize()
                            }
                            .padding(horizontal = 11.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = "Resize",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = fgPrimary,
                        )
                    }

                    if (liveScaleY > 1.03f || liveScaleY < 0.97f || liveScaleX > 1.03f || liveScaleX < 0.97f) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .clickable {
                                    haptics.tick()
                                    onResetScale()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Refresh, "Reset size", tint = fgPrimary, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                if (isFrostedOrDynamic && settings.lockScreenLargeClock) {
                    val effectiveAlphaPct = (effectiveClockGlassAlpha(liveGlassOpacity, liveScaleY) * 100).roundToInt()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Glass ($effectiveAlphaPct%)",
                            style = MaterialTheme.typography.labelSmall,
                            color = fgMuted,
                            modifier = Modifier.width(74.dp),
                        )
                        Slider(
                            value = liveGlassOpacity,
                            onValueChange = onGlassOpacitySlide,
                            onValueChangeFinished = onGlassOpacityCommit,
                            valueRange = 0.15f..0.75f,
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = Color.White.copy(alpha = 0.88f),
                                inactiveTrackColor = Color.White.copy(alpha = 0.22f),
                            ),
                            modifier = Modifier.weight(1f).height(44.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorSectionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean = true,
    onPositioned: (Rect) -> Unit,
    onClick: () -> Unit,
) {
    val haptics = rememberNivakHaptics()
    Row(
        modifier = Modifier
            .onGloballyPositioned { onPositioned(it.boundsInRoot()) }
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = if (enabled) 0.48f else 0.22f))
            .border(0.8.dp, Color.White.copy(alpha = if (enabled) 0.24f else 0.10f), CircleShape)
            .pressableScale(0.94f)
            .clickable(enabled = enabled) {
                haptics.click()
                onClick()
            }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, null, tint = Color.White.copy(alpha = if (enabled) 1f else 0.45f), modifier = Modifier.size(14.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = if (enabled) 1f else 0.45f), maxLines = 1)
    }
}

@Composable
private fun CanvasStyleChoiceCard(
    style: LockScreenCanvasStyle,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NivakThemeTokens.colors
    val borderColor by animateColorAsState(
        if (selected) Color.White else tokens.glassBorder,
        tween(180),
        label = "canvas_choice_border",
    )
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) Color.White.copy(alpha = 0.16f) else tokens.surfaceElevated.copy(alpha = 0.65f))
            .border(if (selected) 1.4.dp else 0.75.dp, borderColor, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(width = 36.dp, height = 46.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center,
        ) {
            val previewShape = when (style) {
                LockScreenCanvasStyle.IMMERSIVE -> RoundedCornerShape(4.dp)
                LockScreenCanvasStyle.CIRCULAR -> CircleShape
                LockScreenCanvasStyle.PILL -> RoundedCornerShape(percent = 50)
                LockScreenCanvasStyle.BOX -> RoundedCornerShape(9.dp)
            }
            val sizeMod = when (style) {
                LockScreenCanvasStyle.IMMERSIVE -> Modifier.fillMaxWidth().height(30.dp)
                LockScreenCanvasStyle.CIRCULAR -> Modifier.size(26.dp)
                LockScreenCanvasStyle.PILL -> Modifier.size(width = 20.dp, height = 34.dp)
                LockScreenCanvasStyle.BOX -> Modifier.size(26.dp)
            }
            Box(
                modifier = sizeMod
                    .clip(previewShape)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                accent.copy(alpha = 0.85f),
                                Color.White.copy(alpha = 0.65f),
                            )
                        )
                    )
                    .border(0.75.dp, Color.White.copy(alpha = 0.55f), previewShape),
            )
        }
        Text(
            text = style.displayName,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else tokens.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SheetOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    accent: Color,
    leading: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val tokens = NivakThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.06f))
            .border(
                width = if (selected) 1.2.dp else 0.75.dp,
                color = if (selected) Color.White else Color.White.copy(alpha = 0.12f),
                shape = RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                leading()
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Color.White)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Rounded.Check, null, tint = accent, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun SheetToggleLine(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Color.White.copy(alpha = 0.86f), modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.68f))
        }
        Spacer(Modifier.width(10.dp))
        NivakSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
