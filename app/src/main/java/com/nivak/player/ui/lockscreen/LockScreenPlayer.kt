package com.nivak.player.ui.lockscreen

import android.content.Context
import android.graphics.Matrix
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.text.format.DateFormat
import androidx.core.content.res.ResourcesCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.nivak.player.R
import com.nivak.player.domain.model.AppSettings
import com.nivak.player.domain.model.LockScreenBackgroundStyle
import com.nivak.player.domain.model.LockScreenCanvasPriority
import com.nivak.player.domain.model.LockScreenCanvasStyle
import com.nivak.player.domain.model.LockScreenCardStyle
import com.nivak.player.domain.model.LockScreenClockColor
import com.nivak.player.domain.model.LockScreenClockFont
import com.nivak.player.domain.model.LyricsData
import com.nivak.player.domain.model.PlaybackUiState
import com.nivak.player.domain.model.Song
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.components.AnimatedArtworkOverlay
import com.nivak.player.ui.components.AnimatedArtworkRepository
import com.nivak.player.ui.components.AnimatedHeartLikeButton
import com.nivak.player.ui.components.LocalMotionCanvasPolicy
import com.nivak.player.ui.components.MotionCanvasPolicy
import com.nivak.player.ui.components.NivakModernIcons
import com.nivak.player.ui.components.fallbackGradientColors
import com.nivak.player.ui.components.nivakBackdropEffect
import com.nivak.player.ui.components.nivakBackdropSource
import com.nivak.player.ui.components.rememberPaletteColor
import com.nivak.player.ui.player.ArtworkStardustPalette
import com.nivak.player.ui.player.LocalArtworkStardustPalette
import com.nivak.player.ui.player.LyricsViewportStage
import com.nivak.player.ui.player.PlayerProgressBarSwitch
import com.nivak.player.ui.player.rememberStardustDynamicPalette
import com.nivak.player.ui.theme.AnimatedPlayPauseButton
import com.nivak.player.ui.theme.AnimatedSkipButton
import com.nivak.player.ui.theme.NivakMotion
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.ui.theme.rememberArtworkPalette4
import com.nivak.player.ui.theme.rememberNivakHaptics
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeEffectScope
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal const val ART_FADE_FRACTION = 0.42f
internal const val ART_TOP_FADE_FRACTION = 0.20f
internal const val FADE_CURVE_STOPS = 12

private val LYRICS_SIDE_PADDING = 26.dp
private val LYRICS_FADE_TOP = 110.dp
private val LYRICS_FADE_BOTTOM = 72.dp
private val UNLOCK_DISTANCE = 110.dp
private const val UNLOCK_FLING_DP_S = 900f
internal val QUICK_ACTION_SIZE = 52.dp
private val CardShape = RoundedCornerShape(30.dp)
private val LARGE_CLOCK_GAP = 10.dp
private const val CLOCK_FEATURES = "case"

internal fun smootherStep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * x * (x * (x * 6f - 15f) + 10f)
}

internal fun artTop(cardTop: Dp, screen: Dp, art: Dp): Dp {
    val centre = if (cardTop > 0.dp) cardTop / 2 else screen / 2
    return (centre - art / 2).coerceIn(0.dp, (screen - art).coerceAtLeast(0.dp))
}

@Composable
internal fun clockTop(): Dp =
    WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 42.dp

private fun lockTime(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    return "%d:%02d".format(Locale.ROOT, total / 60L, total % 60L)
}

internal fun clockFontResId(font: LockScreenClockFont, thin: Boolean = false): Int {
    if (thin) return R.font.clock_thin
    return when (font) {
        LockScreenClockFont.CLASSIC -> R.font.sf_pro_bold
        LockScreenClockFont.SERIF -> R.font.clock_serif
        LockScreenClockFont.TALL -> R.font.clock_tall
        LockScreenClockFont.MONO -> R.font.clock_mono
        LockScreenClockFont.PIXEL -> R.font.clock_pixel
        LockScreenClockFont.FUNKY -> R.font.funky_clock
    }
}

internal fun resolveClockFontFamily(font: LockScreenClockFont, thin: Boolean = false): FontFamily =
    FontFamily(Font(clockFontResId(font, thin)))

internal fun resolveClockTypeface(context: Context, font: LockScreenClockFont, thin: Boolean = false): Typeface {
    val loaded = runCatching { ResourcesCompat.getFont(context, clockFontResId(font, thin)) }.getOrNull()
    if (loaded != null) return loaded
    return when (font) {
        LockScreenClockFont.SERIF -> Typeface.SERIF
        LockScreenClockFont.MONO -> Typeface.MONOSPACE
        else -> Typeface.DEFAULT_BOLD
    }
}

internal fun effectiveClockGlassAlpha(baseOpacity: Float, scaleY: Float): Float {
    val stretchFactor = ((scaleY - 1f) / 1.65f).coerceIn(0f, 1f)
    return (baseOpacity * (1f - 0.36f * stretchFactor)).coerceIn(0.14f, 0.82f)
}

internal fun effectiveClockRimAlpha(scaleY: Float): Float {
    val stretchFactor = ((scaleY - 1f) / 1.65f).coerceIn(0f, 1f)
    return (0.50f * (1f - 0.24f * stretchFactor)).coerceIn(0.22f, 0.52f)
}

@Composable
internal fun LockScreenPlayer(
    playbackState: PlaybackUiState,
    smoothPositionMs: Long,
    isSeeking: Boolean,
    seekSliderFraction: Float,
    lyrics: LyricsData,
    settings: AppSettings,
    spotifyHasCookie: Boolean = false,
    unlockCancels: Int,
    torchAvailable: Boolean,
    torchOn: Boolean,
    onSeekChange: (Float) -> Unit,
    onSeekFinish: (Long) -> Unit,
    onSeekDirect: (Long) -> Unit,
    onToggleLike: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onRefreshLyrics: () -> Unit,
    onAdjustLyricsOffsetMs: (Int) -> Unit,
    onUnlock: () -> Unit,
    onCancelUnlock: () -> Unit = {},
    onToggleTorch: () -> Unit,
    onOpenApp: () -> Unit,
) {
    val song = playbackState.currentSong
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptics = rememberNivakHaptics()
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val lift = remember { Animatable(0f) }
    val unlockPx = with(density) { UNLOCK_DISTANCE.toPx() }
    var unlocking by remember { mutableStateOf(false) }
    var cardTop by remember { mutableStateOf(0.dp) }
    var lyricsOpen by remember { mutableStateOf(LockScreenController.lyricsOpen) }
    val toggleLyrics: () -> Unit = {
        lyricsOpen = !lyricsOpen
        LockScreenController.lyricsOpen = lyricsOpen
    }

    LaunchedEffect(unlockCancels) {
        if (unlockCancels == 0) return@LaunchedEffect
        unlocking = false
        lift.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 380f))
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(unlockPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (unlocking) return@awaitEachGesture
                    val velocity = VelocityTracker()
                    velocity.addPosition(down.uptimeMillis, down.position)
                    var dx = 0f
                    var dy = 0f
                    var claimed = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        if (!claimed && change.isConsumed) return@awaitEachGesture
                        val delta = change.positionChangeIgnoreConsumed()
                        dx += delta.x
                        dy += delta.y
                        velocity.addPosition(change.uptimeMillis, change.position)
                        if (!claimed && -dy > touchSlop && abs(dy) > abs(dx) * 1.2f) claimed = true
                        if (claimed) {
                            change.consume()
                            scope.launch { lift.snapTo(dy.coerceAtMost(0f)) }
                        }
                    }
                    if (!claimed) return@awaitEachGesture
                    val flingUp = -velocity.calculateVelocity().y / density.density > UNLOCK_FLING_DP_S
                    if (-lift.value >= unlockPx || flingUp) {
                        unlocking = true
                        scope.launch { lift.animateTo(-unlockPx, tween(180, easing = FastOutSlowInEasing)) }
                        onUnlock()
                    } else {
                        scope.launch { lift.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 420f)) }
                    }
                }
            },
    ) {
        val width = maxWidth
        val height = maxHeight
        val pullFrac = (-lift.value / unlockPx).coerceIn(0f, 1f)
        val dimAlpha by animateFloatAsState(
            targetValue = if (unlocking) 0.62f else pullFrac * 0.45f,
            animationSpec = tween(220, easing = FastOutSlowInEasing),
            label = "lockDimAlpha",
        )
        val scaleContent = 1f - (if (unlocking) 0.025f else pullFrac * 0.02f)

        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scaleContent
                    scaleY = scaleContent
                },
        ) {
            if (song != null) {
                val hasPrevious = playbackState.queue.isNotEmpty()
                val hasNext = playbackState.queue.size > 1
                val swipeThresholdPx = with(density) { 72.dp.toPx() }
                Box(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(song.id, hasPrevious, hasNext) {
                            var totalDx = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { totalDx = 0f },
                                onHorizontalDrag = { _, delta -> totalDx += delta },
                                onDragEnd = {
                                    when {
                                        totalDx <= -swipeThresholdPx && hasNext -> {
                                            haptics.click()
                                            onNext()
                                        }
                                        totalDx >= swipeThresholdPx && hasPrevious -> {
                                            haptics.click()
                                            onPrevious()
                                        }
                                    }
                                },
                            )
                        },
                ) {
                    val isOriginalForced = song.id in playbackState.originalThumbnailSongIds
                    LockScreenSleeve(
                        song = song,
                        playbackState = playbackState,
                        settings = settings,
                        spotifyHasCookie = spotifyHasCookie,
                        forceOriginalThumbnail = isOriginalForced,
                        width = width,
                        height = height,
                        lyricsOpen = lyricsOpen,
                        cardTop = cardTop,
                    ) { haze, spotifyCanvasActive, stardustPalette, artworkColors, accentColor ->
                        CompositionLocalProvider(LocalArtworkStardustPalette provides stardustPalette) {
                            LockScreenChrome(
                                song = song,
                                playbackState = playbackState,
                                smoothPositionMs = smoothPositionMs,
                                isSeeking = isSeeking,
                                seekSliderFraction = seekSliderFraction,
                                lyrics = lyrics,
                                settings = settings,
                                artworkColors = artworkColors,
                                accentColor = accentColor,
                                lyricsOpen = lyricsOpen,
                                onToggleLyrics = toggleLyrics,
                                onSeekChange = onSeekChange,
                                onSeekFinish = onSeekFinish,
                                onSeekDirect = onSeekDirect,
                                onToggleLike = onToggleLike,
                                onPrevious = onPrevious,
                                onPlayPause = onPlayPause,
                                onNext = onNext,
                                onRefreshLyrics = onRefreshLyrics,
                                onAdjustLyricsOffsetMs = onAdjustLyricsOffsetMs,
                                haze = haze,
                                spotifyCanvasActive = spotifyCanvasActive,
                                largeClock = settings.lockScreenLargeClock,
                                quickActions = settings.lockScreenQuickActions,
                                torchAvailable = torchAvailable,
                                torchOn = torchOn,
                                onToggleTorch = onToggleTorch,
                                onOpenApp = onOpenApp,
                                onCardTop = { cardTop = it },
                            )
                        }
                    }
                }
            } else {
                LockScreenClock(
                    large = settings.lockScreenLargeClock,
                    clockColor = settings.lockScreenClockColor,
                    clockFont = settings.lockScreenClockFont,
                    clockThin = settings.lockScreenClockThin,
                    clockScaleX = settings.lockScreenClockScaleX,
                    clockScaleY = settings.lockScreenClockScaleY,
                    glassOpacity = settings.lockScreenClockGlassOpacity,
                    dynamicTint = Color.White,
                    haze = null,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = clockTop()),
                )
            }
        }

        // Smooth dim overlay on swipe-up while keeping fingerprint unlock prompt ready without leaving lock screen
        if (dimAlpha > 0.005f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = dimAlpha))
                    .then(
                        if (unlocking) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                unlocking = false
                                onCancelUnlock()
                                scope.launch { lift.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 420f)) }
                            }
                        } else Modifier
                    ),
                contentAlignment = Alignment.BottomCenter,
            ) {
                if (unlocking) {
                    Column(
                        modifier = Modifier.padding(bottom = 68.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .border(0.9.dp, Color.White.copy(alpha = 0.34f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Fingerprint,
                                contentDescription = "Fingerprint unlock",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        Text(
                            text = "Touch fingerprint sensor to unlock",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.85f),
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
    }
}

@Composable
private fun LockScreenSleeve(
    song: Song,
    playbackState: PlaybackUiState,
    settings: AppSettings,
    spotifyHasCookie: Boolean = false,
    forceOriginalThumbnail: Boolean,
    width: Dp,
    height: Dp,
    lyricsOpen: Boolean,
    cardTop: Dp,
    chrome: @Composable (
        haze: HazeState,
        spotifyCanvasActive: Boolean,
        stardustPalette: ArtworkStardustPalette,
        artworkColors: List<Color>,
        accentColor: Color,
    ) -> Unit,
) {
    val context = LocalContext.current
    val tokens = NivakThemeTokens.colors
    val haze = remember { HazeState() }
    val largeClock = settings.lockScreenLargeClock
    val tallArtwork = settings.lockScreenTallArtwork
    val allowAnimated = settings.lockScreenAnimatedArtwork && !forceOriginalThumbnail
    val spotifyAllowed = allowAnimated && spotifyHasCookie
    val prioritizeSpotify = spotifyAllowed &&
        settings.lockScreenCanvasPriority == LockScreenCanvasPriority.SPOTIFY

    val fallbackColors = remember(song.title, song.artist) { fallbackGradientColors("${song.title}-${song.artist}") }
    val artworkColors = rememberArtworkPalette4(
        artworkUri = song.artworkUri,
        fallbackColors = fallbackColors,
        isDark = true
    )
    val accentColor = rememberPaletteColor(
        artworkUri = song.artworkUri,
        seed = "${song.title}-${song.artist}",
        defaultColor = tokens.accent
    )

    val stardustPalette = rememberStardustDynamicPalette(
        artworkColors = artworkColors,
        fallbackAccent = accentColor,
        isDarkSurface = true
    )

    var isVideoActive by remember(song.id) { mutableStateOf(false) }
    var isSpotifyCanvas by remember(song.id) { mutableStateOf(false) }
    val spotifyShowing = isVideoActive && isSpotifyCanvas
    val stillAlpha by animateFloatAsState(if (isVideoActive) 0f else 1f, tween(450), label = "lockStill")

    val stillHeight = if (tallArtwork) width * 4f / 3f else width
    var clipAspect by remember(song.id) { mutableStateOf(0f) }
    val clipPortrait = clipAspect in 0.1f..0.95f
    val clipHeight = when {
        spotifyShowing -> height
        clipPortrait -> minOf(width / clipAspect, height * 0.72f).coerceAtLeast(stillHeight)
        else -> stillHeight
    }
    val stillTop = artTop(cardTop, height, stillHeight)
    val clipTop = artTop(cardTop, height, clipHeight)
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val clockExpandExtra = ((settings.lockScreenClockScaleY - 1f).coerceAtLeast(0f) * 72f).dp
    val topBlurHeight = statusTop + (if (largeClock) 168.dp else 96.dp) + clockExpandExtra
    val useGradientBackdrop = settings.lockScreenCanvasStyle == LockScreenCanvasStyle.CIRCULAR ||
        settings.lockScreenBackgroundStyle == LockScreenBackgroundStyle.ANIMATED_GRADIENT

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .nivakBackdropSource(haze),
        ) {
            LockScreenBackdropLayer(
                artworkUri = song.artworkUri,
                artworkColors = artworkColors,
                backgroundStyle = if (useGradientBackdrop && settings.lockScreenBackgroundStyle != LockScreenBackgroundStyle.PURE_BLACK) {
                    LockScreenBackgroundStyle.ANIMATED_GRADIENT
                } else {
                    settings.lockScreenBackgroundStyle
                },
                blurDp = 54.dp,
            )

            LockScreenArtworkStage(
                song = song,
                isPlaying = playbackState.isPlaying,
                settings = settings,
                spotifyAllowed = spotifyAllowed,
                prioritizeSpotify = prioritizeSpotify,
                forceOriginalThumbnail = forceOriginalThumbnail,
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

            // Mask top & bottom edges of square/tall Immersive motion video using the exact backdrop
            // via DstIn so there is zero hard horizontal cutoff seam on any OEM GPU.
            if (settings.lockScreenCanvasStyle == LockScreenCanvasStyle.IMMERSIVE &&
                !spotifyShowing &&
                isVideoActive
            ) {
                LockScreenImmersiveVideoMask(
                    artworkUri = song.artworkUri,
                    artworkColors = artworkColors,
                    backgroundStyle = if (useGradientBackdrop && settings.lockScreenBackgroundStyle != LockScreenBackgroundStyle.PURE_BLACK) {
                        LockScreenBackgroundStyle.ANIMATED_GRADIENT
                    } else {
                        settings.lockScreenBackgroundStyle
                    },
                    clipTop = clipTop,
                    clipHeight = clipHeight,
                    blurDp = 54.dp,
                )
            }
        }

        // Top blur under status bar & clock
        Box(
            Modifier
                .fillMaxWidth()
                .height(topBlurHeight)
                .lockGlass(haze, edgeBlurStyle) {
                    mask = Brush.verticalGradient(0f to Color.Black, 0.55f to Color.Black.copy(alpha = 0.6f), 1f to Color.Transparent)
                }
                .background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.32f), 1f to Color.Transparent)),
        )

        // Bottom blur band when full-screen Spotify Canvas is active
        if (spotifyShowing) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(height * 0.42f)
                    .lockGlass(haze, edgeBlurStyle) {
                        mask = Brush.verticalGradient(0f to Color.Transparent, 0.45f to Color.Black, 1f to Color.Black)
                    }
                    .background(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.38f))),
            )
        }

        // Full-screen blurred dark scrim when Lyrics mode is active
        val lyricsBlur by animateFloatAsState(
            targetValue = if (lyricsOpen) 1f else 0f,
            animationSpec = tween(if (lyricsOpen) 380 else 280, easing = FastOutSlowInEasing),
            label = "lockLyricsBlur",
        )
        if (lyricsBlur > 0f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = lyricsBlur }
                    .lockGlass(haze, lyricsBlurStyle)
                    .background(Color.Black.copy(alpha = 0.30f)),
            )
        }

        chrome(haze, spotifyShowing, stardustPalette, artworkColors, accentColor)
    }
}

@Composable
internal fun LockScreenBackdropLayer(
    artworkUri: String?,
    artworkColors: List<Color>,
    backgroundStyle: LockScreenBackgroundStyle,
    blurDp: Dp = 54.dp,
    modifier: Modifier = Modifier.fillMaxSize(),
) {
    val c0 = artworkColors.getOrElse(0) { Color(0xFF141824) }
    val c1 = artworkColors.getOrElse(1) { Color(0xFF0E121B) }
    val c2 = artworkColors.getOrElse(2) { Color(0xFF080A0F) }
    val c3 = artworkColors.getOrElse(3) { c0 }

    when (backgroundStyle) {
        LockScreenBackgroundStyle.PURE_BLACK -> {
            Box(modifier.background(Color.Black))
        }
        LockScreenBackgroundStyle.ANIMATED_GRADIENT -> {
            val infinite = rememberInfiniteTransition(label = "lock_grad_bg")
            val phase by infinite.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Reverse),
                label = "lock_grad_phase",
            )
            Box(modifier.background(Color(0xFF07080D))) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    drawRect(
                        brush = Brush.verticalGradient(
                            listOf(c0.copy(alpha = 0.85f), c1.copy(alpha = 0.88f), c2.copy(alpha = 0.96f))
                        )
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(c0.copy(alpha = 0.56f), Color.Transparent),
                            center = Offset(w * (0.25f + 0.45f * phase), h * (0.22f + 0.14f * phase)),
                            radius = maxOf(w, h) * 0.68f,
                        )
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(c3.copy(alpha = 0.48f), Color.Transparent),
                            center = Offset(w * (0.82f - 0.42f * phase), h * (0.64f - 0.16f * phase)),
                            radius = maxOf(w, h) * 0.62f,
                        )
                    )
                }
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.24f)))
            }
        }
        LockScreenBackgroundStyle.AUTO_BLUR -> {
            val backdropGradient = remember(artworkColors) {
                Brush.verticalGradient(listOf(c0.copy(alpha = 0.85f), c1.copy(alpha = 0.92f), c2))
            }
            Box(modifier) {
                Box(Modifier.fillMaxSize().background(backdropGradient))
                if (!artworkUri.isNullOrBlank()) {
                    AsyncImage(
                        model = artworkUri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = 0.72f
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    val r = blurDp.toPx()
                                    renderEffect = BlurEffect(r, r, TileMode.Clamp)
                                }
                                scaleX = 1.12f
                                scaleY = 1.12f
                            },
                    )
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Black.copy(alpha = 0.22f),
                                        Color.Black.copy(alpha = 0.34f),
                                        Color.Black.copy(alpha = 0.56f),
                                    )
                                )
                            )
                    )
                }
            }
        }
    }
}

@Composable
internal fun LockScreenArtworkStage(
    song: Song,
    isPlaying: Boolean,
    settings: AppSettings,
    spotifyAllowed: Boolean,
    prioritizeSpotify: Boolean,
    forceOriginalThumbnail: Boolean,
    allowAnimated: Boolean,
    isVideoActive: Boolean,
    spotifyShowing: Boolean,
    stillAlpha: Float,
    width: Dp,
    height: Dp,
    cardTop: Dp,
    stillHeight: Dp,
    stillTop: Dp,
    clipHeight: Dp,
    clipTop: Dp,
    artworkColors: List<Color>,
    accentColor: Color,
    onVideoActiveChange: (Boolean) -> Unit,
    onVideoSourceKindChange: (Boolean) -> Unit,
    onVideoAspectRatioChange: (Float) -> Unit,
) {
    val style = settings.lockScreenCanvasStyle
    val tallArtwork = settings.lockScreenTallArtwork
    val centerTop = artTop(cardTop, height, width * 0.72f)
    val availableAboveCard = if (cardTop > 0.dp) (cardTop - height * 0.14f).coerceAtLeast(width * 0.52f) else height * 0.44f

    @Composable
    fun ShapedArtFrame(
        frameWidth: Dp,
        frameHeight: Dp,
        frameTop: Dp,
        shape: androidx.compose.ui.graphics.Shape,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(
                modifier = Modifier
                    .padding(top = frameTop)
                    .size(width = frameWidth, height = frameHeight)
                    .shadow(22.dp, shape, ambientColor = accentColor.copy(alpha = 0.45f), spotColor = Color.Black.copy(alpha = 0.7f))
                    .clip(shape)
                    .border(
                        1.1.dp,
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.42f),
                                accentColor.copy(alpha = 0.25f),
                                Color.White.copy(alpha = 0.14f),
                            )
                        ),
                        shape,
                    ),
            ) {
                if (stillAlpha > 0f && !song.artworkUri.isNullOrBlank()) {
                    AlbumArt(
                        artworkUri = song.artworkUri,
                        seed = "${song.title}-${song.artist}",
                        shape = shape,
                        crossfade = true,
                        maxSizePx = 0,
                        isPlaying = isPlaying,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = stillAlpha },
                    )
                }
                if (allowAnimated) {
                    CompositionLocalProvider(
                        LocalMotionCanvasPolicy provides MotionCanvasPolicy(
                            allowMobileData = settings.animatedArtworkOnMobileData,
                            isVisible = true,
                            spotifyEnabled = spotifyAllowed,
                            prioritizeSpotify = prioritizeSpotify,
                            forceOriginalThumbnail = forceOriginalThumbnail,
                            onActiveVideoChanged = onVideoActiveChange,
                        )
                    ) {
                        AnimatedArtworkOverlay(
                            artist = song.artist,
                            title = song.title,
                            album = song.album,
                            enabled = true,
                            isPlaying = isPlaying,
                            allowMobileData = settings.animatedArtworkOnMobileData,
                            isVisibleOnScreen = true,
                            preferTallAspect = style == LockScreenCanvasStyle.PILL || tallArtwork,
                            useAppleMusic = true,
                            durationMs = song.durationMs,
                            onVideoActiveChange = onVideoActiveChange,
                            onVideoSourceKindChange = onVideoSourceKindChange,
                            onVideoAspectRatioChange = onVideoAspectRatioChange,
                            modifier = Modifier.fillMaxSize().clip(shape),
                        )
                    }
                }
            }
        }
    }

    when (style) {
        LockScreenCanvasStyle.CIRCULAR -> {
            val circleSize = minOf(width * 0.70f, availableAboveCard * 0.86f).coerceAtLeast(110.dp)
            val circleTop = artTop(cardTop, height, circleSize)
            ShapedArtFrame(circleSize, circleSize, circleTop, CircleShape)
        }
        LockScreenCanvasStyle.PILL -> {
            val pillW = (width * 0.56f).coerceAtLeast(96.dp)
            val pillH = minOf(width * 0.88f, availableAboveCard * 0.92f).coerceAtLeast(pillW * 1.25f)
            val pillTop = artTop(cardTop, height, pillH)
            ShapedArtFrame(pillW, pillH, pillTop, RoundedCornerShape(percent = 50))
        }
        LockScreenCanvasStyle.BOX -> {
            val boxW = (width * 0.76f).coerceAtLeast(120.dp)
            val boxH = if (tallArtwork) minOf(boxW * 1.18f, availableAboveCard * 0.90f) else minOf(boxW, availableAboveCard * 0.88f)
            val boxTop = artTop(cardTop, height, boxH)
            ShapedArtFrame(boxW, boxH, boxTop, RoundedCornerShape(28.dp))
        }
        LockScreenCanvasStyle.IMMERSIVE -> {
            if (stillAlpha > 0f && !song.artworkUri.isNullOrBlank()) {
                AlbumArt(
                    artworkUri = song.artworkUri,
                    seed = "${song.title}-${song.artist}",
                    shape = RoundedCornerShape(0.dp),
                    crossfade = true,
                    maxSizePx = 0,
                    isPlaying = isPlaying,
                    modifier = Modifier
                        .offset(y = stillTop)
                        .fillMaxWidth()
                        .height(stillHeight)
                        .graphicsLayer {
                            alpha = stillAlpha
                            compositingStrategy = CompositingStrategy.Offscreen
                        }
                        .edgeFade(top = ART_TOP_FADE_FRACTION, bottom = ART_FADE_FRACTION),
                )
            }
            if (allowAnimated) {
                CompositionLocalProvider(
                    LocalMotionCanvasPolicy provides MotionCanvasPolicy(
                        allowMobileData = settings.animatedArtworkOnMobileData,
                        isVisible = true,
                        spotifyEnabled = spotifyAllowed,
                        prioritizeSpotify = prioritizeSpotify,
                        forceOriginalThumbnail = forceOriginalThumbnail,
                        onActiveVideoChanged = onVideoActiveChange,
                    )
                ) {
                    val canvasBoxMod = if (spotifyShowing) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier
                            .offset(y = clipTop)
                            .fillMaxWidth()
                            .height(clipHeight)
                    }
                    Box(canvasBoxMod) {
                        AnimatedArtworkOverlay(
                            artist = song.artist,
                            title = song.title,
                            album = song.album,
                            enabled = true,
                            isPlaying = isPlaying,
                            allowMobileData = settings.animatedArtworkOnMobileData,
                            isVisibleOnScreen = true,
                            preferTallAspect = tallArtwork,
                            useAppleMusic = true,
                            durationMs = song.durationMs,
                            onVideoActiveChange = onVideoActiveChange,
                            onVideoSourceKindChange = onVideoSourceKindChange,
                            onVideoAspectRatioChange = onVideoAspectRatioChange,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun LockScreenImmersiveVideoMask(
    artworkUri: String?,
    artworkColors: List<Color>,
    backgroundStyle: LockScreenBackgroundStyle,
    clipTop: Dp,
    clipHeight: Dp,
    blurDp: Dp = 54.dp,
) {
    val density = LocalDensity.current
    val clipTopPx = with(density) { clipTop.toPx() }
    val clipBottomPx = with(density) { (clipTop + clipHeight).toPx() }
    val topFadePx = with(density) { (clipHeight * ART_TOP_FADE_FRACTION).toPx() }.coerceAtLeast(1f)
    val bottomFadePx = with(density) { (clipHeight * ART_FADE_FRACTION).toPx() }.coerceAtLeast(1f)
    LockScreenBackdropLayer(
        artworkUri = artworkUri,
        artworkColors = artworkColors,
        backgroundStyle = backgroundStyle,
        blurDp = blurDp,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val h = size.height.coerceAtLeast(1f)
                val topStart = (clipTopPx / h).coerceIn(0f, 0.90f)
                val topEnd = ((clipTopPx + topFadePx) / h).coerceIn(topStart + 0.001f, 0.94f)
                val botEnd = (clipBottomPx / h).coerceIn(topEnd + 0.002f, 1f)
                val botStart = ((clipBottomPx - bottomFadePx) / h).coerceIn(topEnd + 0.001f, botEnd)
                val maskStops = buildList {
                    add(0f to Color.Black)
                    if (topStart > 0f) add(topStart to Color.Black)
                    for (i in 1..4) {
                        val t = i / 4f
                        add((topStart + (topEnd - topStart) * t) to Color.Black.copy(alpha = 1f - smootherStep(t)))
                    }
                    for (i in 0..4) {
                        val t = i / 4f
                        add((botStart + (botEnd - botStart) * t) to Color.Black.copy(alpha = smootherStep(t)))
                    }
                    if (botEnd < 1f) add(botEnd to Color.Black)
                    add(1f to Color.Black)
                }.toTypedArray()
                drawRect(
                    brush = Brush.verticalGradient(colorStops = maskStops),
                    blendMode = BlendMode.DstIn,
                )
            },
    )
}

internal val lyricsBlurStyle = HazeStyle(
    backgroundColor = Color.Transparent,
    tints = emptyList(),
    blurRadius = 56.dp,
    noiseFactor = 0.04f,
)

internal val edgeBlurStyle = HazeStyle(
    backgroundColor = Color.Transparent,
    tints = emptyList(),
    blurRadius = 36.dp,
    noiseFactor = 0.02f,
)

internal val cardGlassStyle = HazeStyle(
    backgroundColor = Color.Transparent,
    tints = listOf(HazeTint(Color.White.copy(alpha = 0.10f))),
    blurRadius = 32.dp,
    noiseFactor = 0.04f,
)

internal val buttonGlassStyle = HazeStyle(
    backgroundColor = Color.Transparent,
    tints = listOf(HazeTint(Color.Black.copy(alpha = 0.18f))),
    blurRadius = 24.dp,
    noiseFactor = 0.03f,
)

@OptIn(ExperimentalHazeApi::class)
internal fun Modifier.lockGlass(
    haze: HazeState,
    style: HazeStyle,
    fallbackColor: Color = Color(0x8824262E),
    block: (HazeEffectScope.() -> Unit)? = null,
): Modifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    this.hazeEffect(haze, style) {
        canDrawArea = { true }
        blurEnabled = true
        fallbackTint = HazeTint(fallbackColor)
        block?.invoke(this)
    }
} else {
    this.nivakBackdropEffect(state = haze, style = style, fallbackColor = fallbackColor, block = block)
}

private fun Modifier.edgeFade(top: Float, bottom: Float): Modifier = drawWithContent {
    drawContent()
    val stops = Array(FADE_CURVE_STOPS + 1) { i ->
        val t = i / FADE_CURVE_STOPS.toFloat()
        t to Color.Black.copy(alpha = 1f - smootherStep(t))
    }
    drawRect(
        brush = Brush.verticalGradient(colorStops = stops, startY = size.height * (1f - bottom), endY = size.height),
        blendMode = BlendMode.DstIn,
    )
    drawRect(
        brush = Brush.verticalGradient(colorStops = stops, startY = size.height * top, endY = 0f),
        blendMode = BlendMode.DstIn,
    )
}

@Composable
private fun LockScreenChrome(
    song: Song,
    playbackState: PlaybackUiState,
    smoothPositionMs: Long,
    isSeeking: Boolean,
    seekSliderFraction: Float,
    lyrics: LyricsData,
    settings: AppSettings,
    artworkColors: List<Color>,
    accentColor: Color,
    lyricsOpen: Boolean,
    onToggleLyrics: () -> Unit,
    onSeekChange: (Float) -> Unit,
    onSeekFinish: (Long) -> Unit,
    onSeekDirect: (Long) -> Unit,
    onToggleLike: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onRefreshLyrics: () -> Unit,
    onAdjustLyricsOffsetMs: (Int) -> Unit,
    haze: HazeState,
    spotifyCanvasActive: Boolean,
    largeClock: Boolean,
    quickActions: Boolean,
    torchAvailable: Boolean,
    torchOn: Boolean,
    onToggleTorch: () -> Unit,
    onOpenApp: () -> Unit,
    onCardTop: (Dp) -> Unit,
) {
    val density = LocalDensity.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val clockTint = artworkColors.firstOrNull() ?: accentColor

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = 520.dp)
                .fillMaxSize()
                .padding(bottom = 27.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = !lyricsOpen,
                    enter = fadeIn(tween(320)),
                    exit = fadeOut(tween(200)),
                    modifier = Modifier.align(Alignment.TopCenter),
                ) {
                    LockScreenClock(
                        large = largeClock,
                        clockColor = settings.lockScreenClockColor,
                        clockFont = settings.lockScreenClockFont,
                        clockThin = settings.lockScreenClockThin,
                        clockScaleX = settings.lockScreenClockScaleX,
                        clockScaleY = settings.lockScreenClockScaleY,
                        glassOpacity = settings.lockScreenClockGlassOpacity,
                        dynamicTint = clockTint,
                        haze = haze,
                        modifier = Modifier.padding(top = clockTop()),
                    )
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = lyricsOpen,
                    enter = fadeIn(tween(320)),
                    exit = fadeOut(tween(200)),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LyricsViewportStage(
                        song = song,
                        lyrics = lyrics,
                        effectivePosMs = (smoothPositionMs + settings.lyricsOffsetMs).coerceAtLeast(0L),
                        isPlaying = playbackState.isPlaying,
                        wordSyncEnabled = settings.wordSyncedLyrics,
                        lyricsStyle = settings.lyricsStyle,
                        blurUnfocused = settings.blurUnfocusedLyrics,
                        lyricsOffsetMs = settings.lyricsOffsetMs,
                        reducedEffects = settings.reducedEffects,
                        accentColor = accentColor,
                        secondaryAccent = artworkColors.getOrElse(1) { accentColor },
                        artworkColors = artworkColors,
                        inkColor = Color.White,
                        inkSecondary = Color.White.copy(alpha = 0.68f),
                        chipGlassBg = Color.White.copy(alpha = 0.14f),
                        chipGlassBorder = Color.White.copy(alpha = 0.22f),
                        showOffsetBar = false,
                        onAdjustOffsetMs = onAdjustLyricsOffsetMs,
                        onSeekTo = onSeekDirect,
                        onImportLrc = {},
                        onRefreshSources = onRefreshLyrics,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = statusTop + 6.dp)
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                val top = LYRICS_FADE_TOP.toPx().coerceAtMost(size.height / 2f)
                                val bottom = LYRICS_FADE_BOTTOM.toPx().coerceAtMost(size.height / 2f)
                                val stops = Array(FADE_CURVE_STOPS + 1) { i ->
                                    val t = i / FADE_CURVE_STOPS.toFloat()
                                    t to Color.Black.copy(alpha = smootherStep(t))
                                }
                                drawRect(
                                    brush = Brush.verticalGradient(colorStops = stops, startY = 0f, endY = top),
                                    topLeft = Offset.Zero,
                                    size = Size(size.width, top),
                                    blendMode = BlendMode.DstIn,
                                )
                                drawRect(
                                    brush = Brush.verticalGradient(colorStops = stops, startY = size.height, endY = size.height - bottom),
                                    topLeft = Offset(0f, size.height - bottom),
                                    size = Size(size.width, bottom),
                                    blendMode = BlendMode.DstIn,
                                )
                            }
                            .padding(horizontal = LYRICS_SIDE_PADDING),
                    )
                }

                if (playbackState.isAutoMixing && !lyricsOpen) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 8.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.Black.copy(alpha = 0.34f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = playbackState.autoMixHint.ifBlank { "AutoMixing" },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            maxLines = 1,
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            LockMediaCard(
                song = song,
                playbackState = playbackState,
                smoothPositionMs = smoothPositionMs,
                isSeeking = isSeeking,
                seekSliderFraction = seekSliderFraction,
                settings = settings,
                accentColor = accentColor,
                lyricsOpen = lyricsOpen,
                onToggleLyrics = onToggleLyrics,
                onSeekChange = onSeekChange,
                onSeekFinish = onSeekFinish,
                onToggleLike = onToggleLike,
                onPrevious = onPrevious,
                onPlayPause = onPlayPause,
                onNext = onNext,
                haze = haze,
                modifier = Modifier
                    .padding(horizontal = 13.dp)
                    .onGloballyPositioned { onCardTop(with(density) { it.positionInParent().y.toDp() }) },
            )

            Spacer(Modifier.height(19.dp))

            if (!quickActions) {
                Spacer(Modifier.height(QUICK_ACTION_SIZE))
            } else {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 49.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (torchAvailable) {
                        LockQuickActionButton(
                            active = torchOn,
                            haze = haze,
                            onClick = onToggleTorch,
                        ) {
                            Icon(
                                imageVector = if (torchOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                                contentDescription = "Flashlight",
                                tint = if (torchOn) Color.Black else Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    } else {
                        Spacer(Modifier.size(QUICK_ACTION_SIZE))
                    }
                    LockQuickActionButton(
                        active = false,
                        haze = haze,
                        onClick = onOpenApp,
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_nivak_foreground),
                            contentDescription = "Open Nivak",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun LockMediaCard(
    song: Song,
    playbackState: PlaybackUiState,
    smoothPositionMs: Long,
    isSeeking: Boolean,
    seekSliderFraction: Float,
    settings: AppSettings,
    accentColor: Color = Color.White,
    lyricsOpen: Boolean,
    onToggleLyrics: () -> Unit,
    onSeekChange: (Float) -> Unit,
    onSeekFinish: (Long) -> Unit,
    onToggleLike: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    haze: HazeState?,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberNivakHaptics()
    val duration = playbackState.durationMs.coerceAtLeast(1L)
    val progress = if (isSeeking) seekSliderFraction else (smoothPositionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    val playedMs = if (isSeeking) (seekSliderFraction * duration).toLong() else smoothPositionMs.coerceIn(0L, duration)

    val resolvedCardStyle = when (settings.lockScreenCardStyle) {
        LockScreenCardStyle.FROSTED -> cardGlassStyle
        LockScreenCardStyle.TINTED -> HazeStyle(
            backgroundColor = Color.Transparent,
            tints = listOf(HazeTint(accentColor.copy(alpha = 0.24f))),
            blurRadius = 32.dp,
            noiseFactor = 0.04f,
        )
        LockScreenCardStyle.DARK -> HazeStyle(
            backgroundColor = Color.Transparent,
            tints = listOf(HazeTint(Color(0xFF0A0C12).copy(alpha = 0.58f))),
            blurRadius = 32.dp,
            noiseFactor = 0.03f,
        )
    }
    val cardScrim = when (settings.lockScreenCardStyle) {
        LockScreenCardStyle.FROSTED -> Color.Black.copy(alpha = 0.24f)
        LockScreenCardStyle.TINTED -> accentColor.copy(alpha = 0.14f)
        LockScreenCardStyle.DARK -> Color.Black.copy(alpha = 0.48f)
    }
    val cardBorderTop = when (settings.lockScreenCardStyle) {
        LockScreenCardStyle.FROSTED -> Color.White.copy(alpha = 0.30f)
        LockScreenCardStyle.TINTED -> accentColor.copy(alpha = 0.52f)
        LockScreenCardStyle.DARK -> Color.White.copy(alpha = 0.18f)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(CardShape)
            .then(
                if (haze != null) Modifier.lockGlass(haze, resolvedCardStyle, fallbackColor = Color(0xB8262830))
                else Modifier
            )
            .background(cardScrim)
            .border(
                0.8.dp,
                Brush.verticalGradient(listOf(cardBorderTop, Color.White.copy(alpha = 0.12f))),
                CardShape,
            )
            .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AnimatedContent(
            targetState = song,
            contentKey = { it.id },
            transitionSpec = {
                (slideInVertically(tween(240, easing = NivakMotion.FluidEasing)) { playbackState.transitionDirection * it / 3 } +
                    fadeIn(tween(200))) togetherWith
                    (slideOutVertically(tween(180, easing = NivakMotion.FluidEasing)) { -playbackState.transitionDirection * it / 3 } +
                        fadeOut(tween(140)))
            },
            label = "lock_credits_transition",
        ) { current ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = current.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.basicMarquee(),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = current.artist,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                    color = Color.White.copy(alpha = 0.62f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = lockTime(playedMs),
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp, fontFeatureSettings = "tnum"),
                color = Color.White.copy(alpha = 0.72f),
                modifier = Modifier.widthIn(min = 38.dp),
            )
            Box(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                PlayerProgressBarSwitch(
                    songId = song.id,
                    style = settings.progressBarStyle,
                    progress = progress,
                    isPlaying = playbackState.isPlaying,
                    activeColor = Color.White.copy(alpha = 0.92f),
                    inactiveColor = Color.White.copy(alpha = 0.26f),
                    thumbColor = Color.White,
                    autoMixWindowFraction = if (playbackState.isAutoMixing) 0.08f else 0f,
                    isAutoMixing = playbackState.isAutoMixing,
                    useThickerTrack = false,
                    onSeekChange = onSeekChange,
                    onSeekFinish = { onSeekFinish(duration) },
                )
            }
            Text(
                text = "-${lockTime((duration - playedMs).coerceAtLeast(0L))}",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.5.sp,
                    fontFeatureSettings = "tnum",
                    textAlign = TextAlign.End,
                ),
                color = Color.White.copy(alpha = 0.72f),
                modifier = Modifier.widthIn(min = 42.dp),
            )
        }

        Spacer(Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedHeartLikeButton(
                songId = song.id,
                isLiked = song.isLiked,
                onClick = {
                    haptics.click()
                    onToggleLike()
                },
                inactiveTint = Color.White.copy(alpha = 0.85f),
                buttonSize = 42.dp,
                iconSize = 24.dp,
            )

            AnimatedSkipButton(
                isNext = false,
                icon = NivakModernIcons.TransportPrev,
                contentDescription = "Previous",
                tint = Color.White,
                iconSize = 36.dp,
                onClick = {
                    haptics.click()
                    onPrevious()
                },
                modifier = Modifier.size(52.dp).clip(CircleShape),
            )

            AnimatedPlayPauseButton(
                isPlaying = playbackState.isPlaying,
                tint = Color.White,
                size = 42.dp,
                haloColor = Color.White,
                containerColor = Color.Transparent,
                borderWidth = 0.dp,
                borderColor = Color.Transparent,
                onClick = {
                    haptics.click()
                    onPlayPause()
                },
                modifier = Modifier.size(56.dp).clip(CircleShape),
            )

            AnimatedSkipButton(
                isNext = true,
                icon = NivakModernIcons.TransportNext,
                contentDescription = "Next",
                tint = Color.White,
                iconSize = 36.dp,
                onClick = {
                    haptics.click()
                    onNext()
                },
                modifier = Modifier.size(52.dp).clip(CircleShape),
            )

            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(if (lyricsOpen) Color.White.copy(alpha = 0.22f) else Color.Transparent)
                    .pressableScale(pressedScale = 0.86f)
                    .clickable {
                        haptics.click()
                        onToggleLyrics()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = NivakModernIcons.Lyrics,
                    contentDescription = if (lyricsOpen) "Close lyrics" else "Open lyrics",
                    tint = if (lyricsOpen) Color.White else Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(23.dp),
                )
            }
        }
    }
}

@Composable
private fun LockQuickActionButton(
    active: Boolean,
    haze: HazeState?,
    buttonSize: Dp = QUICK_ACTION_SIZE,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier
            .size(buttonSize)
            .clip(CircleShape)
            .then(
                if (active) Modifier.background(Color.White)
                else if (haze != null) Modifier
                    .lockGlass(haze, buttonGlassStyle, fallbackColor = Color(0x8814161D))
                    .background(Color.Black.copy(alpha = 0.16f))
                else Modifier.background(Color.Black.copy(alpha = 0.34f))
            )
            .border(0.8.dp, Color.White.copy(alpha = if (active) 0f else 0.18f), CircleShape)
            .pressableScale(pressedScale = 0.90f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = if (active) Color.Black else Color.White),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
internal fun LockScreenClock(
    large: Boolean,
    clockColor: LockScreenClockColor = LockScreenClockColor.FROSTED_GLASS,
    clockFont: LockScreenClockFont = LockScreenClockFont.CLASSIC,
    clockThin: Boolean = false,
    clockScaleX: Float = 1.0f,
    clockScaleY: Float = 1.0f,
    glassOpacity: Float = 0.38f,
    dynamicTint: Color = Color.White,
    fontSizeSp: Float = 104f,
    dateSizeSp: Float = 23f,
    haze: HazeState?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay((60 - now.second) * 1000L - now.nano / 1_000_000L + 50L)
        }
    }
    val locale = Locale.getDefault()
    val timeFormat = remember(locale) {
        DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm", locale)
    }
    val dateFormat = remember(locale, large) {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEMMMd"), locale)
    }
    val family = remember(clockFont, clockThin) { resolveClockFontFamily(clockFont, clockThin) }
    val clampedScaleX = clockScaleX.coerceIn(0.75f, 1.65f)
    val clampedScaleY = clockScaleY.coerceIn(0.90f, 2.65f)
    val dateInk = when (clockColor) {
        LockScreenClockColor.WHITE -> Color.White.copy(alpha = 0.92f)
        LockScreenClockColor.FROSTED_GLASS -> Color.White.copy(alpha = 0.86f)
        LockScreenClockColor.DYNAMIC -> lerpClockTint(Color.White, dynamicTint, 0.34f).copy(alpha = 0.92f)
    }

    if (large) {
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = now.format(dateFormat),
                style = TextStyle(fontFamily = family, fontSize = dateSizeSp.sp, fontWeight = FontWeight.W700, letterSpacing = 0.sp),
                color = dateInk,
            )
            val timeStyle = TextStyle(
                fontFamily = family,
                fontSize = fontSizeSp.sp,
                lineHeight = fontSizeSp.sp,
                fontWeight = FontWeight.Normal,
                letterSpacing = if (clockFont == LockScreenClockFont.FUNKY) 0.5.sp else (-1.5).sp,
                fontFeatureSettings = CLOCK_FEATURES,
                lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
            )
            VectorClockDigitsText(
                text = now.format(timeFormat),
                style = timeStyle,
                clockFont = clockFont,
                clockThin = clockThin,
                scaleX = clampedScaleX,
                scaleY = clampedScaleY,
                clockColor = clockColor,
                glassOpacity = glassOpacity,
                dynamicTint = dynamicTint,
                haze = haze,
                modifier = Modifier.padding(top = (LARGE_CLOCK_GAP.value * (fontSizeSp / 104f)).dp),
            )
        }
        return
    }

    val compactSizeSp = (25f * (dateSizeSp / 23f)).sp
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        Text(
            text = now.format(timeFormat),
            style = TextStyle(
                fontFamily = family,
                fontSize = compactSizeSp,
                fontWeight = FontWeight.W700,
                letterSpacing = (-0.2).sp,
                fontFeatureSettings = CLOCK_FEATURES,
            ),
            color = dateInk,
        )
        Spacer(Modifier.width((22f * (dateSizeSp / 23f)).dp))
        Text(
            text = now.format(dateFormat),
            style = TextStyle(fontFamily = family, fontSize = compactSizeSp, fontWeight = FontWeight.W700, letterSpacing = (-0.2).sp),
            color = dateInk.copy(alpha = 0.80f),
        )
    }
}

private fun lerpClockTint(a: Color, b: Color, t: Float): Color =
    androidx.compose.ui.graphics.lerp(a, b, t.coerceIn(0f, 1f))

private class ClockGlyphs(val path: Path, val size: IntSize)

@Composable
private fun VectorClockDigitsText(
    text: String,
    style: TextStyle,
    clockFont: LockScreenClockFont,
    clockThin: Boolean,
    scaleX: Float,
    scaleY: Float,
    clockColor: LockScreenClockColor,
    glassOpacity: Float,
    dynamicTint: Color,
    haze: HazeState?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val typeface = remember(context, clockFont, clockThin) {
        resolveClockTypeface(context, clockFont, clockThin)
    }
    val screenMaxWidthPx = with(density) { (context.resources.displayMetrics.widthPixels * 0.90f).coerceAtLeast(240f) }
    val glyphs = remember(text, style, typeface, scaleX, scaleY, density, screenMaxWidthPx) {
        val fontSizePx = with(density) { style.fontSize.toPx() }
        val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = fontSizePx
            if (style.letterSpacing.isSp && style.fontSize.isSp) {
                letterSpacing = style.letterSpacing.value / style.fontSize.value
            }
            fontFeatureSettings = style.fontFeatureSettings
        }
        val outline = AndroidPath()
        paint.getTextPath(text, 0, text.length, 0f, 0f, outline)
        val rawBounds = RectF()
        outline.computeBounds(rawBounds, true)
        val rawWidth = rawBounds.width().coerceAtLeast(1f)
        val cappedScaleX = (scaleX.coerceIn(0.75f, 1.65f)).let { sx ->
            if (rawWidth * sx > screenMaxWidthPx) screenMaxWidthPx / rawWidth else sx
        }
        val clampedScaleY = scaleY.coerceIn(0.90f, 2.65f)
        if (kotlin.math.abs(cappedScaleX - 1f) > 0.005f || kotlin.math.abs(clampedScaleY - 1f) > 0.005f) {
            val stretch = Matrix().apply { setScale(cappedScaleX, clampedScaleY) }
            outline.transform(stretch)
        }
        val ink = RectF()
        outline.computeBounds(ink, true)
        outline.offset(-ink.left, -ink.top)
        ClockGlyphs(
            outline.asComposePath(),
            IntSize(ceil(ink.width()).toInt().coerceAtLeast(1), ceil(ink.height()).toInt().coerceAtLeast(1)),
        )
    }
    val shape = remember(glyphs) { GenericShape { _, _ -> addPath(glyphs.path) } }
    val sizeDp = with(density) { DpSize(glyphs.size.width.toDp(), glyphs.size.height.toDp()) }

    val glassFillAlpha = remember(glassOpacity, scaleY) {
        effectiveClockGlassAlpha(glassOpacity, scaleY)
    }
    val rimAlpha = remember(scaleY) { effectiveClockRimAlpha(scaleY) }

    Box(modifier.size(sizeDp)) {
        Canvas(
            Modifier
                .matchParentSize()
                .graphicsLayer {
                    translationY = 2.dp.toPx()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val radius = 10.dp.toPx()
                        renderEffect = BlurEffect(radius, radius, TileMode.Decal)
                    }
                },
        ) { drawPath(glyphs.path, Color.Black.copy(alpha = 0.22f)) }

        when (clockColor) {
            LockScreenClockColor.WHITE -> {
                Canvas(Modifier.matchParentSize()) {
                    drawPath(glyphs.path, Color.White.copy(alpha = 0.94f))
                }
            }
            LockScreenClockColor.FROSTED_GLASS, LockScreenClockColor.DYNAMIC -> {
                val baseTint = if (clockColor == LockScreenClockColor.DYNAMIC) {
                    lerpClockTint(dynamicTint, Color.White, 0.35f)
                } else {
                    Color.White
                }
                val dynamicGlassStyle = remember(baseTint, glassFillAlpha) {
                    HazeStyle(
                        backgroundColor = Color.Transparent,
                        tints = listOf(HazeTint(baseTint.copy(alpha = glassFillAlpha))),
                        blurRadius = 14.dp,
                        noiseFactor = 0.02f,
                    )
                }
                if (haze != null) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .clip(shape)
                            .lockGlass(haze, dynamicGlassStyle, fallbackColor = baseTint.copy(alpha = (glassFillAlpha + 0.32f).coerceAtMost(0.88f))),
                    )
                } else {
                    Canvas(Modifier.matchParentSize()) {
                        drawPath(glyphs.path, baseTint.copy(alpha = (glassFillAlpha + 0.32f).coerceAtMost(0.88f)))
                    }
                }
                Box(
                    Modifier
                        .matchParentSize()
                        .clip(shape),
                ) {
                    Canvas(
                        Modifier
                            .matchParentSize()
                            .graphicsLayer {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    val radius = 3.dp.toPx()
                                    renderEffect = BlurEffect(radius, radius, TileMode.Decal)
                                }
                            },
                    ) {
                        val edgeColor = if (clockColor == LockScreenClockColor.DYNAMIC) {
                            lerpClockTint(Color.White, dynamicTint, 0.45f)
                        } else {
                            Color.White
                        }
                        drawPath(
                            glyphs.path,
                            brush = Brush.verticalGradient(
                                0f to edgeColor.copy(alpha = rimAlpha),
                                0.5f to edgeColor.copy(alpha = rimAlpha * 0.25f),
                                1f to edgeColor.copy(alpha = rimAlpha * 0.56f),
                            ),
                            style = Stroke(width = 3.dp.toPx()),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun HomeIndicator(modifier: Modifier = Modifier) {
    Box(
        modifier
            .width(140.dp)
            .height(5.dp)
            .clip(CircleShape)
            .background(Color.White),
    )
}

/**
 * Interactive miniature preview of the lock screen shown at the bottom of Lock Screen settings.
 * Displays the currently playing track (with its live Canvas if available and Canvas is ON)
 * or defaults to Michael Jackson's "Human Nature" (studio music version, not music video).
 * Includes an Edit icon button directly below the preview screen that opens the in-app Lock Screen Editor.
 */
@Composable
internal fun LockScreenPreviewCard(
    currentSong: Song?,
    isPlaying: Boolean,
    settings: AppSettings,
    spotifyHasCookie: Boolean,
    onOpenEditor: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val tokens = NivakThemeTokens.colors
    val haptics = rememberNivakHaptics()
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

    val previewSong = remember(currentSong, defaultArtworkUrl) {
        currentSong ?: defaultHumanNaturePreviewSong(defaultArtworkUrl)
    }

    val isUsingCurrentSong = currentSong != null
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = if (isUsingCurrentSong) {
                "Previewing now playing: ${previewSong.title} — ${previewSong.artist}"
            } else {
                "Default preview: Human Nature — Michael Jackson"
            },
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(10.dp))

        val previewFrameShape = RoundedCornerShape(28.dp)
        BoxWithConstraints(
            modifier = Modifier
                .widthIn(max = 246.dp)
                .fillMaxWidth()
                .height(500.dp)
                .clip(previewFrameShape)
                .background(Color.Black)
                .border(1.5.dp, Color.White.copy(alpha = 0.22f), previewFrameShape)
                .then(
                    if (onOpenEditor != null) {
                        Modifier.clickable {
                            haptics.click()
                            onOpenEditor()
                        }
                    } else Modifier
                ),
        ) {
            LockScreenPreviewStage(
                song = previewSong,
                isPlaying = isPlaying || currentSong == null,
                settings = settings,
                spotifyHasCookie = spotifyHasCookie,
                width = maxWidth,
                height = maxHeight,
            )
        }

        if (onOpenEditor != null) {
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(tokens.surfaceHighest)
                    .border(0.85.dp, tokens.glassBorder, CircleShape)
                    .pressableScale(pressedScale = 0.94f)
                    .clickable {
                        haptics.click()
                        onOpenEditor()
                    }
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Edit lock screen",
                    tint = tokens.textPrimary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Customize",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.textPrimary,
                )
            }
        }
    }
}

internal fun defaultHumanNaturePreviewSong(artworkUrl: String?): Song = Song(
    id = -99999L,
    title = "Human Nature",
    artist = "Michael Jackson",
    album = "Thriller",
    albumArtist = "Michael Jackson",
    albumId = -99L,
    genre = "Pop",
    year = 1982,
    trackNumber = 6,
    durationMs = 246_000L,
    contentUri = "",
    artworkUri = artworkUrl,
    filePath = "",
    folderPath = "",
    folderName = "",
    fileSizeBytes = 0L,
    dateAddedSec = 0L,
    codec = "AAC",
    bitrateKbps = 256,
    sampleRateHz = 44100,
    bitDepth = 16,
    isLossless = false,
    isLiked = true,
)

@Composable
private fun LockScreenPreviewStage(
    song: Song,
    isPlaying: Boolean,
    settings: AppSettings,
    spotifyHasCookie: Boolean,
    width: Dp,
    height: Dp,
) {
    val haze = remember { HazeState() }
    val largeClock = settings.lockScreenLargeClock
    val tallArtwork = settings.lockScreenTallArtwork
    val allowAnimated = settings.lockScreenAnimatedArtwork
    val spotifyAllowed = allowAnimated && spotifyHasCookie
    val prioritizeSpotify = spotifyAllowed &&
        settings.lockScreenCanvasPriority == LockScreenCanvasPriority.SPOTIFY

    val fallbackColors = remember(song.title, song.artist) { fallbackGradientColors("${song.title}-${song.artist}") }
    val artworkColors = rememberArtworkPalette4(
        artworkUri = song.artworkUri,
        fallbackColors = fallbackColors,
        isDark = true,
    )
    val accentColor = rememberPaletteColor(
        artworkUri = song.artworkUri,
        seed = "${song.title}-${song.artist}",
        defaultColor = Color.White,
    )
    val stardustPalette = rememberStardustDynamicPalette(
        artworkColors = artworkColors,
        fallbackAccent = accentColor,
        isDarkSurface = true,
    )

    var isVideoActive by remember(song.id) { mutableStateOf(false) }
    var isSpotifyCanvas by remember(song.id) { mutableStateOf(false) }
    var clipAspect by remember(song.id) { mutableStateOf(0f) }
    val spotifyShowing = isVideoActive && isSpotifyCanvas
    val stillAlpha by animateFloatAsState(if (isVideoActive) 0f else 1f, tween(400), label = "previewStill")

    val stillHeight = if (tallArtwork) width * 4f / 3f else width
    val clipPortrait = clipAspect in 0.1f..0.95f
    val clipHeight = when {
        spotifyShowing -> height
        clipPortrait -> minOf(width / clipAspect, height * 0.72f).coerceAtLeast(stillHeight)
        else -> stillHeight
    }
    val estimatedCardTop = height - (if (settings.lockScreenQuickActions) 172.dp else 132.dp)
    val stillTop = artTop(estimatedCardTop, height, stillHeight)
    val clipTop = artTop(estimatedCardTop, height, clipHeight)
    val useGradientBackdrop = settings.lockScreenCanvasStyle == LockScreenCanvasStyle.CIRCULAR ||
        settings.lockScreenBackgroundStyle == LockScreenBackgroundStyle.ANIMATED_GRADIENT
    val resolvedBgStyle = if (useGradientBackdrop && settings.lockScreenBackgroundStyle != LockScreenBackgroundStyle.PURE_BLACK) {
        LockScreenBackgroundStyle.ANIMATED_GRADIENT
    } else {
        settings.lockScreenBackgroundStyle
    }

    CompositionLocalProvider(LocalArtworkStardustPalette provides stardustPalette) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().nivakBackdropSource(haze)) {
                LockScreenBackdropLayer(
                    artworkUri = song.artworkUri,
                    artworkColors = artworkColors,
                    backgroundStyle = resolvedBgStyle,
                    blurDp = 34.dp,
                )

                LockScreenArtworkStage(
                    song = song,
                    isPlaying = isPlaying,
                    settings = settings,
                    spotifyAllowed = spotifyAllowed,
                    prioritizeSpotify = prioritizeSpotify,
                    forceOriginalThumbnail = false,
                    allowAnimated = allowAnimated,
                    isVideoActive = isVideoActive,
                    spotifyShowing = spotifyShowing,
                    stillAlpha = stillAlpha,
                    width = width,
                    height = height,
                    cardTop = estimatedCardTop,
                    stillHeight = stillHeight,
                    stillTop = stillTop,
                    clipHeight = clipHeight,
                    clipTop = clipTop,
                    artworkColors = artworkColors,
                    accentColor = accentColor,
                    onVideoActiveChange = { isVideoActive = it },
                    onVideoSourceKindChange = { sp -> isSpotifyCanvas = sp },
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
                        blurDp = 34.dp,
                    )
                }
            }

            LockScreenClock(
                large = largeClock,
                clockColor = settings.lockScreenClockColor,
                clockFont = settings.lockScreenClockFont,
                clockThin = settings.lockScreenClockThin,
                clockScaleX = settings.lockScreenClockScaleX,
                clockScaleY = settings.lockScreenClockScaleY,
                glassOpacity = settings.lockScreenClockGlassOpacity,
                dynamicTint = artworkColors.firstOrNull() ?: accentColor,
                fontSizeSp = 54f,
                dateSizeSp = 11.5f,
                haze = haze,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 18.dp),
            )

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val cardBg = when (settings.lockScreenCardStyle) {
                    LockScreenCardStyle.FROSTED -> Color.Black.copy(alpha = 0.24f)
                    LockScreenCardStyle.TINTED -> accentColor.copy(alpha = 0.24f)
                    LockScreenCardStyle.DARK -> Color.Black.copy(alpha = 0.56f)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .lockGlass(haze, cardGlassStyle, fallbackColor = Color(0xB8262830))
                        .background(cardBg)
                        .border(0.6.dp, Color.White.copy(alpha = 0.26f), RoundedCornerShape(18.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = song.artist,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = Color.White.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.26f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.42f)
                                .height(3.5.dp)
                                .clip(CircleShape)
                                .background(stardustPalette.primary.takeIf { it != Color.Unspecified } ?: Color.White.copy(alpha = 0.90f)),
                        )
                    }
                    Spacer(Modifier.height(7.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AnimatedHeartLikeButton(
                            songId = song.id,
                            isLiked = song.isLiked,
                            onClick = {},
                            inactiveTint = Color.White.copy(alpha = 0.85f),
                            buttonSize = 20.dp,
                            iconSize = 13.dp,
                        )
                        Icon(NivakModernIcons.TransportPrev, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(21.dp))
                        Icon(NivakModernIcons.TransportNext, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Icon(NivakModernIcons.Lyrics, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(13.dp))
                    }
                }

                Spacer(Modifier.height(10.dp))

                if (settings.lockScreenQuickActions) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .lockGlass(haze, buttonGlassStyle, fallbackColor = Color(0x8814161D))
                                .border(0.6.dp, Color.White.copy(alpha = 0.20f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.FlashlightOff, null, tint = Color.White, modifier = Modifier.size(13.dp))
                        }
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .lockGlass(haze, buttonGlassStyle, fallbackColor = Color(0x8814161D))
                                .border(0.6.dp, Color.White.copy(alpha = 0.20f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_nivak_foreground),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(19.dp).clip(CircleShape),
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.height(28.dp))
                }

                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .width(68.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.90f)),
                )
            }
        }
    }
}
