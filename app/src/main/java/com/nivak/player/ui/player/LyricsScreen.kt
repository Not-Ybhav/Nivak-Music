package com.nivak.player.ui.player

import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalContext
import kotlin.math.roundToInt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nivak.player.domain.lyrics.LrcParser
import com.nivak.player.domain.model.LyricLine
import com.nivak.player.domain.model.LyricWord
import com.nivak.player.domain.model.LyricsBackgroundMode
import com.nivak.player.domain.model.LyricsData
import com.nivak.player.domain.model.LyricsProvider
import com.nivak.player.domain.model.LyricsStyleMode
import com.nivak.player.domain.model.ProgressBarStyle
import com.nivak.player.domain.model.Song
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.components.AnimatedArtworkOverlay
import com.nivak.player.ui.components.ContextMenuAction
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.nivak.player.ui.components.GlassOverlayCard
import com.nivak.player.ui.components.NivakAnchorRegistry
import com.nivak.player.ui.components.NivakContextMenu
import com.nivak.player.ui.components.NivakModernIcons
import com.nivak.player.ui.components.fallbackGradientColors
import com.nivak.player.ui.theme.AnimatedFluidArtworkBackdrop
import com.nivak.player.ui.theme.AnimatedPlayPauseButton
import com.nivak.player.ui.theme.AnimatedPlayPauseGlyph
import com.nivak.player.ui.theme.AnimatedSkipButton
import com.nivak.player.ui.theme.AnimatedPlayPauseButton
import com.nivak.player.ui.theme.AnimatedSkipButton
import com.nivak.player.ui.theme.NivakMotion
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.fadingEdge
import com.nivak.player.ui.theme.obsidianGlass
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.ui.theme.rememberArtworkPalette4
import com.nivak.player.ui.theme.rememberIsAppStarted
import com.nivak.player.ui.theme.stableStatusBarsPadding
import com.nivak.player.util.FormatUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private val LyricScrollEasing = CubicBezierEasing(0.32f, 0.0f, 0.14f, 1.0f)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun LyricsScreen(
    song: Song,
    lyrics: LyricsData,
    positionMs: Long,
    positionUpdatedAtMs: Long,
    durationMs: Long = song.durationMs,
    isPlaying: Boolean,
    wordSyncEnabled: Boolean,
    lyricsStyle: LyricsStyleMode,
    lyricsBackgroundMode: LyricsBackgroundMode,
    progressBarStyle: ProgressBarStyle = ProgressBarStyle.STANDARD,
    blurUnfocused: Boolean,
    lyricsOffsetMs: Int,
    reducedEffects: Boolean,
    animatedArtworkEnabled: Boolean = false,
    useAppleMusicCovers: Boolean = true,
    spotifyCanvasEnabled: Boolean = false,
    allowMobileData: Boolean = false,
    showShareLogo: Boolean = true,
    accentColor: Color,
    secondaryAccent: Color,
    onSelectStyle: (LyricsStyleMode) -> Unit,
    onSelectBackgroundMode: (LyricsBackgroundMode) -> Unit,
    onSetShowShareLogo: (Boolean) -> Unit = {},
    onAdjustOffsetMs: (Int) -> Unit,
    onBack: () -> Unit,
    onPlayPause: () -> Unit = {},
    onNext: () -> Unit = {},
    onPrevious: () -> Unit = {},
    onSeekTo: (Long) -> Unit,
    onImportLrc: (Uri) -> Unit,
    onRefreshSources: () -> Unit,
    onSelectSource: (LyricsProvider?) -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    outputDeviceLabel: String = "Phone speaker",
    onShowAudioOutput: () -> Unit = {},
    onShowQueue: () -> Unit = {},
    suppressAnimatedBackdrop: Boolean = false
) {
    val tokens = NivakThemeTokens.colors
    // Pure Black mode always uses crisp white ink for AMOLED readability; other modes follow theme
    val isDark = tokens.isDark || lyricsBackgroundMode == LyricsBackgroundMode.PURE_BLACK
    val inkColor = if (isDark) Color.White else Color(0xFF101116)
    val inkSecondary = if (isDark) Color.White.copy(alpha = 0.68f) else Color(0xFF101116).copy(alpha = 0.62f)
    val chipGlassBg = if (isDark) Color.Black.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.56f)
    val chipGlassBorder = if (isDark) Color.White.copy(alpha = 0.15f) else Color.Black.copy(alpha = 0.09f)

    val lrcPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportLrc(uri) }

    var showStyleDialog by remember { mutableStateOf(false) }
    var showBgDialog by remember { mutableStateOf(false) }
    var showSourceDialog by remember { mutableStateOf(false) }
    var showOffsetBar by remember { mutableStateOf(false) }
    var styleAnchorInRoot by remember { mutableStateOf<Offset?>(null) }
    var bgAnchorInRoot by remember { mutableStateOf<Offset?>(null) }
    var sourceAnchorInRoot by remember { mutableStateOf<Offset?>(null) }

    var controlsVisible by remember(song.id) { mutableStateOf(true) }
    var interactionNonce by remember(song.id) { mutableLongStateOf(0L) }
    var isSeekingControls by remember(song.id) { mutableStateOf(false) }
    var seekFractionControls by remember(song.id) { mutableStateOf(0f) }
    var pickedIndices by remember(song.id) { mutableStateOf(emptySet<Int>()) }
    var showShareSheet by remember(song.id) { mutableStateOf(false) }
    val isPicking = pickedIndices.isNotEmpty()
    val plainLines = remember(lyrics.plainText) {
        lyrics.plainText.orEmpty().lines().map { it.trimEnd() }.filter { it.isNotBlank() }
    }

    BackHandler(enabled = isPicking || showShareSheet) {
        when {
            showShareSheet -> showShareSheet = false
            isPicking -> pickedIndices = emptySet()
        }
    }

    LaunchedEffect(
        controlsVisible,
        interactionNonce,
        showStyleDialog,
        showBgDialog,
        showSourceDialog,
        showOffsetBar,
        isSeekingControls,
        isPicking,
        showShareSheet
    ) {
        if (
            controlsVisible &&
            !showStyleDialog &&
            !showBgDialog &&
            !showSourceDialog &&
            !showOffsetBar &&
            !isSeekingControls &&
            !isPicking &&
            !showShareSheet
        ) {
            delay(5_000L)
            controlsVisible = false
        }
    }

    // Smooth 60fps interpolated clock anchored to ExoPlayer playback position (pauses in background)
    val isAppStarted = rememberIsAppStarted()
    var smoothPositionMs by remember(song.id) { mutableLongStateOf(positionMs) }
    LaunchedEffect(positionMs, positionUpdatedAtMs, isPlaying, isAppStarted) {
        smoothPositionMs = positionMs
        if (isAppStarted && isPlaying && positionUpdatedAtMs > 0L) {
            while (true) {
                withFrameMillis {
                    val elapsed = (SystemClock.elapsedRealtime() - positionUpdatedAtMs).coerceIn(0L, 650L)
                    smoothPositionMs = positionMs + elapsed
                }
            }
        }
    }

    val effectivePosMs = (smoothPositionMs + lyricsOffsetMs).coerceAtLeast(0L)
    val coroutineScope = rememberCoroutineScope()

    val fallbackColors = remember(song.title, song.artist) {
        fallbackGradientColors("${song.title}-${song.artist}")
    }
    val artworkColors = rememberArtworkPalette4(
        artworkUri = song.artworkUri,
        fallbackColors = fallbackColors,
        isDark = isDark
    )
    val solidTarget by animateColorAsState(artworkColors[0], tween(1000), label = "lyrics_solid_bg")
    val gradTop by animateColorAsState(artworkColors[0], tween(1000), label = "lyrics_grad_top")
    val gradMid by animateColorAsState(artworkColors[1], tween(1000), label = "lyrics_grad_mid")
    val gradBot by animateColorAsState(artworkColors[3], tween(1000), label = "lyrics_grad_bot")

    val touchSlop = LocalViewConfiguration.current.touchSlop
    val animScope = LocalPlayerAnimatedScope.current
    val lyricsStageEnterExitMod = if (animScope != null) {
        with(animScope) {
            Modifier.animateEnterExit(
                enter = fadeIn(tween(240)),
                exit = fadeOut(tween(180))
            )
        }
    } else Modifier

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(song.id, controlsVisible, touchSlop) {
                awaitPointerEventScope {
                    var downId: PointerId? = null
                    var downPos = Offset.Zero
                    var wokenOnDrag = false
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val changes = event.changes
                        val firstDown = changes.firstOrNull { it.changedToDownIgnoreConsumed() }
                        if (firstDown != null) {
                            downId = firstDown.id
                            downPos = firstDown.position
                            wokenOnDrag = false
                        }
                        val tracked = downId?.let { id -> changes.firstOrNull { it.id == id } }
                        if (tracked != null && !wokenOnDrag) {
                            val dist = (tracked.position - downPos).getDistance()
                            if (dist > touchSlop * 0.7f) {
                                wokenOnDrag = true
                                if (!controlsVisible) controlsVisible = true
                            }
                        }
                        val up = changes.firstOrNull { it.id == downId && it.changedToUpIgnoreConsumed() }
                        if (up != null) {
                            if (!controlsVisible && (up.position - downPos).getDistance() <= touchSlop) {
                                controlsVisible = true
                            }
                            downId = null
                        }
                    }
                }
            }
    ) {
        // 4 User-Customizable Lyrics Background Modes with smooth crossfade
        AnimatedContent(
            targetState = if (reducedEffects && lyricsBackgroundMode == LyricsBackgroundMode.ANIMATED_GRADIENT) {
                LyricsBackgroundMode.GRADIENT
            } else {
                lyricsBackgroundMode
            },
            transitionSpec = { fadeIn(tween(420)) togetherWith fadeOut(tween(380)) },
            label = "lyrics_bg_mode"
        ) { mode ->
            when (mode) {
                LyricsBackgroundMode.PURE_BLACK -> {
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black))
                }
                LyricsBackgroundMode.SOLID_COLOR -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(solidTarget)
                    ) {
                        // Ultra-subtle readability vignette
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Black.copy(alpha = if (isDark) 0.18f else 0.0f),
                                            Color.Transparent,
                                            Color.Black.copy(alpha = if (isDark) 0.28f else 0.03f)
                                        )
                                    )
                                )
                        )
                    }
                }
                LyricsBackgroundMode.GRADIENT -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(gradTop, gradMid, gradBot)
                                )
                            )
                    )
                }
                LyricsBackgroundMode.ANIMATED_GRADIENT -> {
                    if (!suppressAnimatedBackdrop) {
                        AnimatedFluidArtworkBackdrop(
                            artworkUri = song.artworkUri,
                            fallbackColors = fallbackColors,
                            isAnimating = true,
                            isDark = isDark,
                            darkenOverlay = if (isDark) 0.14f else 0.06f
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .stableStatusBarsPadding()
                .navigationBarsPadding()
        ) {
            val stardustPalette = rememberStardustDynamicPalette(
                artworkColors = artworkColors,
                fallbackAccent = accentColor,
                isDarkSurface = isDark
            )
            val isLandscapeLyrics = maxWidth > maxHeight
            CompositionLocalProvider(LocalArtworkStardustPalette provides stardustPalette) {
            if (isLandscapeLyrics) {
                val landArtSize = minOf(maxHeight * 0.36f, maxWidth * 0.26f).coerceIn(80.dp, 148.dp)
                val safeDur = durationMs.coerceAtLeast(1L)
                val landProgress = if (isSeekingControls) seekFractionControls else (smoothPositionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
                val displayPosMs = if (isSeekingControls) (seekFractionControls * safeDur).toLong() else smoothPositionMs
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 18.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(0.40f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .size(landArtSize)
                                .playerSharedBounds("player_art_${song.id}")
                                .clip(RoundedCornerShape(16.dp))
                                .border(0.75.dp, chipGlassBorder, RoundedCornerShape(16.dp))
                                .pressableScale(pressedScale = 0.94f)
                                .clickable(onClick = onBack)
                        ) {
                            AlbumArt(
                                artworkUri = song.artworkUri,
                                seed = "${song.title}-${song.artist}",
                                shape = RoundedCornerShape(16.dp),
                                iconSize = 44.dp,
                                crossfade = false,
                                maxSizePx = 0,
                                useRotatingDiscFallback = song.contentUri.startsWith("tdlib://"),
                                isPlaying = isPlaying,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AnimatedSkipButton(
                                isNext = false,
                                icon = NivakModernIcons.TransportPrev,
                                contentDescription = "Previous",
                                tint = inkColor,
                                iconSize = 28.dp,
                                onClick = onPrevious,
                                modifier = Modifier.size(40.dp).clip(CircleShape)
                            )
                            AnimatedPlayPauseButton(
                                isPlaying = isPlaying,
                                tint = inkColor,
                                size = 32.dp,
                                haloColor = inkColor,
                                containerColor = Color.Transparent,
                                borderWidth = 0.dp,
                                borderColor = Color.Transparent,
                                onClick = onPlayPause,
                                modifier = Modifier.size(46.dp).clip(CircleShape)
                            )
                            AnimatedSkipButton(
                                isNext = true,
                                icon = NivakModernIcons.TransportNext,
                                contentDescription = "Next",
                                tint = inkColor,
                                iconSize = 28.dp,
                                onClick = onNext,
                                modifier = Modifier.size(40.dp).clip(CircleShape)
                            )
                        }

                        Column(modifier = Modifier.fillMaxWidth()) {
                            PlayerProgressBarSwitch(
                                songId = song.id,
                                style = progressBarStyle,
                                progress = landProgress,
                                isPlaying = isPlaying,
                                activeColor = inkColor.copy(alpha = 0.94f),
                                inactiveColor = inkColor.copy(alpha = 0.24f),
                                thumbColor = inkColor,
                                autoMixWindowFraction = 0f,
                                isAutoMixing = false,
                                useThickerTrack = false,
                                onSeekChange = { frac ->
                                    interactionNonce++
                                    isSeekingControls = true
                                    seekFractionControls = frac
                                },
                                onSeekFinish = {
                                    isSeekingControls = false
                                    onSeekTo((seekFractionControls * safeDur).toLong())
                                }
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = FormatUtils.formatDuration(displayPosMs),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontFeatureSettings = "tnum"),
                                    color = inkSecondary
                                )
                                Text(
                                    text = FormatUtils.formatDuration(safeDur),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontFeatureSettings = "tnum"),
                                    color = inkSecondary
                                )
                            }
                        }

                        AnimatedContent(
                            targetState = isPicking,
                            transitionSpec = {
                                fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 4 } togetherWith
                                    fadeOut(tween(140)) + slideOutVertically(tween(180)) { it / 4 }
                            },
                            label = "lyrics_land_bottom_mode"
                        ) { pickingNow ->
                            if (pickingNow) {
                                LyricsSelectionActionBar(
                                    selectedCount = pickedIndices.size,
                                    inkColor = inkColor,
                                    chipGlassBg = chipGlassBg,
                                    chipGlassBorder = chipGlassBorder,
                                    onCancel = { pickedIndices = emptySet() },
                                    onShare = { showShareSheet = true }
                                )
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceAround,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(56.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(inkColor.copy(alpha = 0.18f))
                                            .pressableScale(pressedScale = 0.88f)
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                                onClick = onBack
                                            )
                                            .padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(NivakModernIcons.Lyrics, "Hide lyrics", tint = inkColor, modifier = Modifier.size(20.dp))
                                    }
                                    var landAudioOutBounds by remember { mutableStateOf(Rect.Zero) }
                                    Box(
                                        modifier = Modifier
                                            .width(58.dp)
                                            .onGloballyPositioned { coords ->
                                                val r = coords.boundsInRoot()
                                                landAudioOutBounds = r
                                                NivakAnchorRegistry.registerBounds(r)
                                            }
                                            .clip(RoundedCornerShape(10.dp))
                                            .pressableScale(pressedScale = 0.88f)
                                            .clickable {
                                                if (!landAudioOutBounds.isEmpty) NivakAnchorRegistry.recordTap(landAudioOutBounds)
                                                interactionNonce++
                                                onShowAudioOutput()
                                            }
                                            .padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(NivakModernIcons.AudioOutput, "Audio output", tint = inkColor.copy(alpha = 0.88f), modifier = Modifier.size(20.dp))
                                    }
                                    var landQueueBounds by remember { mutableStateOf(Rect.Zero) }
                                    Box(
                                        modifier = Modifier
                                            .width(56.dp)
                                            .onGloballyPositioned { coords ->
                                                val r = coords.boundsInRoot()
                                                landQueueBounds = r
                                                NivakAnchorRegistry.registerBounds(r)
                                            }
                                            .clip(RoundedCornerShape(10.dp))
                                            .pressableScale(pressedScale = 0.88f)
                                            .clickable {
                                                if (!landQueueBounds.isEmpty) NivakAnchorRegistry.recordTap(landQueueBounds)
                                                interactionNonce++
                                                onShowQueue()
                                            }
                                            .padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(NivakModernIcons.Queue, "Queue", tint = inkColor.copy(alpha = 0.88f), modifier = Modifier.size(21.dp))
                                    }
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(0.60f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = song.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = inkColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .playerSharedBounds("player_title_${song.id}")
                                        .basicMarquee()
                                )
                                Text(
                                    text = if (lyrics.isLoading) "Finding synced lyrics…" else song.artist,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = inkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.playerSharedBounds("player_artist_${song.id}")
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(if (showOffsetBar) accentColor.copy(alpha = 0.30f) else chipGlassBg)
                                        .border(0.75.dp, chipGlassBorder, CircleShape)
                                        .pressableScale(pressedScale = 0.90f)
                                        .clickable { showOffsetBar = !showOffsetBar },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Tune, "Sync offset", tint = inkColor, modifier = Modifier.size(15.dp))
                                }
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .onGloballyPositioned { styleAnchorInRoot = it.boundsInRoot().center }
                                        .clip(CircleShape)
                                        .background(chipGlassBg)
                                        .border(0.75.dp, chipGlassBorder, CircleShape)
                                        .pressableScale(pressedScale = 0.90f)
                                        .clickable { showStyleDialog = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Lyrics, "Lyrics style", tint = inkColor, modifier = Modifier.size(15.dp))
                                }
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .onGloballyPositioned { bgAnchorInRoot = it.boundsInRoot().center }
                                        .clip(CircleShape)
                                        .background(if (showBgDialog) accentColor.copy(alpha = 0.30f) else chipGlassBg)
                                        .border(0.75.dp, chipGlassBorder, CircleShape)
                                        .pressableScale(pressedScale = 0.90f)
                                        .clickable { showBgDialog = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Gradient, "Lyrics background", tint = inkColor, modifier = Modifier.size(15.dp))
                                }
                            }
                        }

                        LyricsViewportStage(
                            song = song,
                            lyrics = lyrics,
                            effectivePosMs = effectivePosMs,
                            isPlaying = isPlaying,
                            wordSyncEnabled = wordSyncEnabled,
                            lyricsStyle = lyricsStyle,
                            blurUnfocused = blurUnfocused,
                            lyricsOffsetMs = lyricsOffsetMs,
                            reducedEffects = reducedEffects,
                            accentColor = accentColor,
                            secondaryAccent = secondaryAccent,
                            artworkColors = artworkColors,
                            inkColor = inkColor,
                            inkSecondary = inkSecondary,
                            chipGlassBg = chipGlassBg,
                            chipGlassBorder = chipGlassBorder,
                            showOffsetBar = showOffsetBar,
                            onAdjustOffsetMs = onAdjustOffsetMs,
                            onSeekTo = onSeekTo,
                            onImportLrc = { lrcPicker.launch(arrayOf("*/*")) },
                            onRefreshSources = onRefreshSources,
                            picking = isPicking,
                            pickedIndices = pickedIndices,
                            onLongPressLine = { lineIdx ->
                                interactionNonce++
                                pickedIndices = if (lineIdx in pickedIndices) pickedIndices else pickedIndices + lineIdx
                            },
                            onTogglePickLine = { lineIdx ->
                                interactionNonce++
                                pickedIndices = if (lineIdx in pickedIndices) pickedIndices - lineIdx else pickedIndices + lineIdx
                            },
                            onUserInteract = { interactionNonce++ },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .then(lyricsStageEnterExitMod)
                        )
                    }
                }
            } else {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Shared-element Top Bar: artwork shrinks to top-left, title + artist glide beside it
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .playerSharedBounds("player_art_${song.id}")
                        .clip(RoundedCornerShape(12.dp))
                        .border(0.75.dp, chipGlassBorder, RoundedCornerShape(12.dp))
                        .pressableScale(pressedScale = 0.92f)
                        .clickable(onClick = onBack)
                ) {
                    AlbumArt(
                        artworkUri = song.artworkUri,
                        seed = "${song.title}-${song.artist}",
                        shape = RoundedCornerShape(12.dp),
                        iconSize = 22.dp,
                        crossfade = false,
                        maxSizePx = 512,
                        useRotatingDiscFallback = song.contentUri.startsWith("tdlib://"),
                        isPlaying = isPlaying,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = inkColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .playerSharedBounds("player_title_${song.id}")
                            .basicMarquee()
                    )
                    val subtitle = when {
                        lyrics.isLoading -> "Finding synced lyrics…"
                        else -> song.artist
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.playerSharedBounds("player_artist_${song.id}")
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Compact circular utility buttons (Style button at top right left as is)
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (showOffsetBar) accentColor.copy(alpha = 0.30f) else chipGlassBg)
                            .border(0.75.dp, chipGlassBorder, CircleShape)
                            .pressableScale(pressedScale = 0.90f)
                            .clickable { showOffsetBar = !showOffsetBar },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Sync offset",
                            tint = inkColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .onGloballyPositioned { styleAnchorInRoot = it.boundsInRoot().center }
                            .clip(CircleShape)
                            .background(chipGlassBg)
                            .border(0.75.dp, chipGlassBorder, CircleShape)
                            .pressableScale(pressedScale = 0.90f)
                            .clickable { showStyleDialog = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lyrics,
                            contentDescription = "Lyrics style",
                            tint = inkColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .onGloballyPositioned { bgAnchorInRoot = it.boundsInRoot().center }
                            .clip(CircleShape)
                            .background(if (showBgDialog) accentColor.copy(alpha = 0.30f) else chipGlassBg)
                            .border(0.75.dp, chipGlassBorder, CircleShape)
                            .pressableScale(pressedScale = 0.90f)
                            .clickable { showBgDialog = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Gradient,
                            contentDescription = "Lyrics background",
                            tint = inkColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(chipGlassBg)
                            .border(0.75.dp, chipGlassBorder, CircleShape)
                            .pressableScale(pressedScale = 0.90f)
                            .clickable(onClick = onBack),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close lyrics",
                            tint = inkColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Lyrics Stage (shared reusable viewport)
            LyricsViewportStage(
                song = song,
                lyrics = lyrics,
                effectivePosMs = effectivePosMs,
                isPlaying = isPlaying,
                wordSyncEnabled = wordSyncEnabled,
                lyricsStyle = lyricsStyle,
                blurUnfocused = blurUnfocused,
                lyricsOffsetMs = lyricsOffsetMs,
                reducedEffects = reducedEffects,
                accentColor = accentColor,
                secondaryAccent = secondaryAccent,
                artworkColors = artworkColors,
                inkColor = inkColor,
                inkSecondary = inkSecondary,
                chipGlassBg = chipGlassBg,
                chipGlassBorder = chipGlassBorder,
                showOffsetBar = showOffsetBar,
                onAdjustOffsetMs = onAdjustOffsetMs,
                onSeekTo = onSeekTo,
                onImportLrc = { lrcPicker.launch(arrayOf("*/*")) },
                onRefreshSources = onRefreshSources,
                picking = isPicking,
                pickedIndices = pickedIndices,
                onLongPressLine = { lineIdx ->
                    controlsVisible = true
                    interactionNonce++
                    pickedIndices = if (lineIdx in pickedIndices) pickedIndices else pickedIndices + lineIdx
                },
                onTogglePickLine = { lineIdx ->
                    interactionNonce++
                    pickedIndices = if (lineIdx in pickedIndices) pickedIndices - lineIdx else pickedIndices + lineIdx
                },
                onUserInteract = {
                    controlsVisible = true
                    interactionNonce++
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .then(lyricsStageEnterExitMod)
            )

            // Bottom Selection Action Bar OR Controls Dock
            AnimatedContent(
                targetState = isPicking,
                transitionSpec = {
                    fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 4 } togetherWith
                        fadeOut(tween(140)) + slideOutVertically(tween(180)) { it / 4 }
                },
                label = "lyrics_bottom_mode"
            ) { pickingNow ->
                if (pickingNow) {
                    LyricsSelectionActionBar(
                        selectedCount = pickedIndices.size,
                        inkColor = inkColor,
                        chipGlassBg = chipGlassBg,
                        chipGlassBorder = chipGlassBorder,
                        onCancel = { pickedIndices = emptySet() },
                        onShare = { showShareSheet = true }
                    )
                } else {
                    AnimatedVisibility(
                        visible = controlsVisible,
                        enter = fadeIn(spring(dampingRatio = 0.90f, stiffness = 360f)) +
                            slideInVertically(spring(dampingRatio = 0.88f, stiffness = 360f)) { it / 5 },
                        exit = fadeOut(spring(dampingRatio = 0.92f, stiffness = 380f)) +
                            slideOutVertically(spring(dampingRatio = 0.88f, stiffness = 380f)) { it / 5 },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                val safeDuration = durationMs.coerceAtLeast(1L)
                val progress = if (isSeekingControls) {
                    seekFractionControls
                } else {
                    (smoothPositionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                }
                val displayPos = if (isSeekingControls) {
                    (seekFractionControls * safeDuration).toLong()
                } else {
                    smoothPositionMs
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .padding(top = 6.dp, bottom = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Timestamps row + discreet source pill in center
                    val providerLabel = (lyrics.providerName?.takeIf { it.isNotBlank() }
                        ?: lyrics.source.takeIf { it != com.nivak.player.domain.model.LyricsSource.NONE }?.name
                        ?: "Source").uppercase()
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            PlayerProgressBarSwitch(
                                songId = song.id,
                                style = progressBarStyle,
                                progress = progress,
                                isPlaying = isPlaying,
                                activeColor = inkColor.copy(alpha = 0.92f),
                                inactiveColor = inkColor.copy(alpha = 0.24f),
                                thumbColor = inkColor,
                                autoMixWindowFraction = 0f,
                                onSeekChange = { frac ->
                                    isSeekingControls = true
                                    seekFractionControls = frac
                                    interactionNonce++
                                },
                                onSeekFinish = {
                                    onSeekTo((seekFractionControls * safeDuration).toLong())
                                    isSeekingControls = false
                                    interactionNonce++
                                }
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = FormatUtils.formatDuration(displayPos),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontFeatureSettings = "tnum"),
                                    color = inkColor.copy(alpha = 0.62f)
                                )
                                Row(
                                    modifier = Modifier
                                        .onGloballyPositioned { sourceAnchorInRoot = it.boundsInRoot().center }
                                        .clip(RoundedCornerShape(999.dp))
                                        .pressableScale(pressedScale = 0.92f)
                                        .clickable {
                                            interactionNonce++
                                            showSourceDialog = true
                                        }
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (lyrics.hasWordSync) {
                                        Box(
                                            modifier = Modifier
                                                .size(4.dp)
                                                .clip(CircleShape)
                                                .background(if (isDark) Color.White.copy(alpha = 0.85f) else accentColor)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                    }
                                    Text(
                                        text = providerLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.6.sp),
                                        color = inkColor.copy(alpha = 0.72f)
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowUp,
                                        contentDescription = "Switch lyrics source",
                                        tint = inkColor.copy(alpha = 0.64f),
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                                Text(
                                    text = "-${FormatUtils.formatDuration((safeDuration - displayPos).coerceAtLeast(0L))}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontFeatureSettings = "tnum"),
                                    color = inkColor.copy(alpha = 0.62f)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AnimatedSkipButton(
                                isNext = false,
                                icon = Icons.Rounded.SkipPrevious,
                                contentDescription = "Previous",
                                tint = inkColor,
                                iconSize = 40.dp,
                                onClick = {
                                    interactionNonce++
                                    onPrevious()
                                },
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                            )
                            AnimatedPlayPauseButton(
                                isPlaying = isPlaying,
                                tint = inkColor,
                                size = 56.dp,
                                haloColor = inkColor,
                                onClick = {
                                    interactionNonce++
                                    onPlayPause()
                                },
                                modifier = Modifier
                                    .size(68.dp)
                                    .clip(CircleShape)
                            )
                            AnimatedSkipButton(
                                isNext = true,
                                icon = Icons.Rounded.SkipNext,
                                contentDescription = "Next",
                                tint = inkColor,
                                iconSize = 40.dp,
                                onClick = {
                                    interactionNonce++
                                    onNext()
                                },
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                            )
                        }
                    }

                    // Volume slider matching the Immersive player bottom deck
                    LyricsVolumeSlider(
                        ink = inkColor,
                        onInteract = { interactionNonce++ }
                    )

                    // Lower 3 utility buttons matching Now Playing bottom dock (Lyrics, Audio Output, Queue + active output label)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp, bottom = 2.dp),
                            horizontalArrangement = Arrangement.SpaceAround,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // 1. Lyrics (active return to Now Playing)
                            Box(
                                modifier = Modifier
                                    .width(68.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(inkColor.copy(alpha = 0.16f))
                                    .pressableScale(pressedScale = 0.88f)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = onBack
                                    )
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = NivakModernIcons.Lyrics,
                                    contentDescription = "Back to player",
                                    tint = inkColor,
                                    modifier = Modifier.size(23.dp)
                                )
                            }

                            // 2. Audio Output (Airplay / Speaker / Bluetooth)
                            var portAudioOutBounds by remember { mutableStateOf(Rect.Zero) }
                            Box(
                                modifier = Modifier
                                    .width(72.dp)
                                    .onGloballyPositioned { coords ->
                                        val r = coords.boundsInRoot()
                                        portAudioOutBounds = r
                                        NivakAnchorRegistry.registerBounds(r)
                                    }
                                    .clip(RoundedCornerShape(12.dp))
                                    .pressableScale(pressedScale = 0.88f)
                                    .clickable {
                                        if (!portAudioOutBounds.isEmpty) NivakAnchorRegistry.recordTap(portAudioOutBounds)
                                        interactionNonce++
                                        onShowAudioOutput()
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = NivakModernIcons.AudioOutput,
                                    contentDescription = "Audio output",
                                    tint = inkColor.copy(alpha = 0.88f),
                                    modifier = Modifier.size(23.dp)
                                )
                            }

                            // 3. Queue
                            var portQueueBounds by remember { mutableStateOf(Rect.Zero) }
                            Box(
                                modifier = Modifier
                                    .width(68.dp)
                                    .onGloballyPositioned { coords ->
                                        val r = coords.boundsInRoot()
                                        portQueueBounds = r
                                        NivakAnchorRegistry.registerBounds(r)
                                    }
                                    .clip(RoundedCornerShape(12.dp))
                                    .pressableScale(pressedScale = 0.88f)
                                    .clickable {
                                        if (!portQueueBounds.isEmpty) NivakAnchorRegistry.recordTap(portQueueBounds)
                                        interactionNonce++
                                        onShowQueue()
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = NivakModernIcons.Queue,
                                    contentDescription = "Queue",
                                    tint = inkColor.copy(alpha = 0.88f),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Text(
                            text = outputDeviceLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                            color = inkColor.copy(alpha = 0.66f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    interactionNonce++
                                    onShowAudioOutput()
                                }
                                .padding(horizontal = 10.dp, vertical = 2.dp)
                        )
                    }
                }
            }
                }
            }
        }
        } // end portrait else
        } // CompositionLocalProvider(LocalArtworkStardustPalette)
        } // end BoxWithConstraints
    }

    if (showSourceDialog) {
        LyricsSourcePickerDialog(
            currentProviderName = lyrics.providerName,
            anchorInRoot = sourceAnchorInRoot,
            onSelectAuto = {
                showSourceDialog = false
                onSelectSource(null)
            },
            onSelectProvider = { provider ->
                showSourceDialog = false
                onSelectSource(provider)
            },
            onImportLrc = {
                showSourceDialog = false
                lrcPicker.launch(arrayOf("*/*"))
            },
            onDismiss = { showSourceDialog = false }
        )
    }

    if (showStyleDialog) {
        LyricsStylePickerDialog(
            selected = lyricsStyle,
            anchorInRoot = styleAnchorInRoot,
            onSelect = {
                onSelectStyle(it)
                showStyleDialog = false
            },
            onDismiss = { showStyleDialog = false }
        )
    }

    if (showBgDialog) {
        LyricsBackgroundPickerDialog(
            selected = lyricsBackgroundMode,
            previewColors = artworkColors,
            anchorInRoot = bgAnchorInRoot,
            onSelect = {
                onSelectBackgroundMode(it)
                showBgDialog = false
            },
            onDismiss = { showBgDialog = false }
        )
    }

    val shareLines = remember(lyrics.syncedLines, plainLines, pickedIndices, durationMs) {
        buildLyricsShareLines(
            syncedLines = lyrics.syncedLines,
            selectedIndices = pickedIndices,
            plainLines = plainLines,
            songDurationMs = durationMs
        )
    }
    LyricsShareBottomSheet(
        visible = showShareSheet && shareLines.isNotEmpty(),
        song = song,
        selectedLines = shareLines,
        paletteColors = artworkColors,
        animatedArtworkEnabled = useAppleMusicCovers,
        spotifyCanvasEnabled = spotifyCanvasEnabled,
        allowMobileData = allowMobileData,
        showLogo = showShareLogo,
        onSetShowLogo = onSetShowShareLogo,
        onDismiss = { showShareSheet = false },
        onShowMessage = onShowMessage
    )
}

@Composable
internal fun LyricsViewportStage(
    song: Song,
    lyrics: LyricsData,
    effectivePosMs: Long,
    isPlaying: Boolean,
    wordSyncEnabled: Boolean,
    lyricsStyle: LyricsStyleMode,
    blurUnfocused: Boolean,
    lyricsOffsetMs: Int,
    reducedEffects: Boolean,
    accentColor: Color,
    secondaryAccent: Color,
    artworkColors: List<Color>,
    inkColor: Color,
    inkSecondary: Color,
    chipGlassBg: Color,
    chipGlassBorder: Color,
    showOffsetBar: Boolean,
    onAdjustOffsetMs: (Int) -> Unit,
    onSeekTo: (Long) -> Unit,
    onImportLrc: () -> Unit,
    onRefreshSources: () -> Unit,
    picking: Boolean = false,
    pickedIndices: Set<Int> = emptySet(),
    onLongPressLine: (Int) -> Unit = {},
    onTogglePickLine: (Int) -> Unit = {},
    onUserInteract: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val latestEffectivePosMs by rememberUpdatedState(effectivePosMs)
    val tokens = NivakThemeTokens.colors
    val isDark = tokens.isDark || (inkColor == Color.White)
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val activeIndex by remember(lyrics.isSynced, lyrics.syncedLines) {
        derivedStateOf {
            if (lyrics.isSynced) LrcParser.findActiveLineIndex(lyrics.syncedLines, latestEffectivePosMs) else -1
        }
    }

    var isUserBrowsing by remember(song.id) { mutableStateOf(false) }
    val browseResumeMs = if (lyricsStyle == LyricsStyleMode.APPLE_MUSIC) 3_000L else 10_000L
    LaunchedEffect(listState.interactionSource, browseResumeMs) {
        var resumeJob: kotlinx.coroutines.Job? = null
        listState.interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is DragInteraction.Start -> {
                    resumeJob?.cancel()
                    isUserBrowsing = true
                    onUserInteract()
                }
                is DragInteraction.Stop, is DragInteraction.Cancel -> {
                    onUserInteract()
                    resumeJob?.cancel()
                    resumeJob = launch {
                        delay(browseResumeMs)
                        isUserBrowsing = false
                    }
                }
            }
        }
    }

    Column(modifier = modifier) {
        AnimatedVisibility(
            visible = showOffsetBar,
            enter = expandVertically(tween(220)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(chipGlassBg)
                    .border(0.75.dp, chipGlassBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Offset  ${String.format(java.util.Locale.US, "%+.1fs", lyricsOffsetMs / 1000f)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = inkColor
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onAdjustOffsetMs(lyricsOffsetMs - 100) }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Earlier", tint = inkColor, modifier = Modifier.size(17.dp))
                    }
                    TextButton(onClick = { onAdjustOffsetMs(0) }) {
                        Text("Reset", color = if (isDark) Color.White else tokens.accent, style = MaterialTheme.typography.labelMedium)
                    }
                    IconButton(onClick = { onAdjustOffsetMs(lyricsOffsetMs + 100) }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Add, contentDescription = "Later", tint = inkColor, modifier = Modifier.size(17.dp))
                    }
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val viewportHeightPx = with(LocalDensity.current) { maxHeight.toPx() }
            val targetFocusOffset = -(viewportHeightPx * 0.28f).toInt()

            LaunchedEffect(activeIndex, lyricsStyle, isUserBrowsing, picking) {
                if (
                    activeIndex >= 0 && lyrics.isSynced && !isUserBrowsing && !picking &&
                    lyricsStyle != LyricsStyleMode.APPLE_MUSIC &&
                    lyricsStyle != LyricsStyleMode.CHASE &&
                    lyricsStyle != LyricsStyleMode.BUBBLE
                ) {
                    listState.animateScrollToItem(
                        index = activeIndex,
                        scrollOffset = targetFocusOffset
                    )
                }
            }

            when {
                lyrics.isLoading -> LyricsShimmerSkeleton(inkColor)

                lyrics.isSynced && lyricsStyle == LyricsStyleMode.APPLE_MUSIC -> {
                    val isCompactH = maxHeight < 420.dp
                    AppleMusicLyricsStage(
                        lines = lyrics.syncedLines,
                        listState = listState,
                        activeSourceIndex = activeIndex,
                        positionMsProvider = { latestEffectivePosMs },
                        isUserBrowsing = isUserBrowsing,
                        blurUnfocused = blurUnfocused,
                        reducedEffects = reducedEffects,
                        wordSyncEnabled = wordSyncEnabled,
                        inkColor = inkColor,
                        glowColor = if (isDark) secondaryAccent else accentColor,
                        isDark = isDark,
                        viewportHeightPx = viewportHeightPx,
                        isCompactHeight = isCompactH,
                        picking = picking,
                        pickedIndices = pickedIndices,
                        onLongPressLine = onLongPressLine,
                        onTogglePickLine = onTogglePickLine,
                        onSeekTo = { seekMs ->
                            isUserBrowsing = false
                            onSeekTo(seekMs)
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                lyrics.isSynced && lyricsStyle == LyricsStyleMode.CHASE -> {
                    ChaseLyricsStage(
                        lines = lyrics.syncedLines,
                        positionMs = effectivePosMs,
                        wordSyncEnabled = wordSyncEnabled,
                        isDark = isDark,
                        inkColor = inkColor,
                        artworkColors = artworkColors,
                        onSeekTo = { seekMs ->
                            isUserBrowsing = false
                            onSeekTo(seekMs)
                        },
                        picking = picking,
                        onLongPressLine = onLongPressLine,
                        onTogglePickLine = onTogglePickLine,
                        isPlaying = isPlaying,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                lyrics.isSynced && lyricsStyle == LyricsStyleMode.BUBBLE -> {
                    BubbleLyricsStage(
                        song = song,
                        lines = lyrics.syncedLines,
                        listState = listState,
                        activeIndex = activeIndex,
                        positionMs = effectivePosMs,
                        isPlaying = isPlaying,
                        isUserBrowsing = isUserBrowsing,
                        blurUnfocused = blurUnfocused,
                        reducedEffects = reducedEffects,
                        wordSyncEnabled = wordSyncEnabled,
                        artworkColors = artworkColors,
                        inkColor = inkColor,
                        isDark = isDark,
                        targetFocusOffset = -(viewportHeightPx * 0.34f).toInt(),
                        onSeekTo = onSeekTo,
                        onStopBrowsing = { isUserBrowsing = false },
                        picking = picking,
                        pickedIndices = pickedIndices,
                        onLongPressLine = onLongPressLine,
                        onTogglePickLine = onTogglePickLine,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                lyrics.isSynced -> {
                    val edgeFadeBrush = remember {
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.11f to Color.Black,
                            0.84f to Color.Black,
                            1.0f to Color.Transparent
                        )
                    }
                    val effectiveLines = lyrics.syncedLines
                    val isCompactH = maxHeight < 420.dp
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .fadingEdge(edgeFadeBrush),
                        contentPadding = PaddingValues(
                            start = if (lyricsStyle == LyricsStyleMode.TIMELINE) 18.dp else 24.dp,
                            end = if (lyricsStyle == LyricsStyleMode.TIMELINE) 18.dp else 24.dp,
                            top = if (isCompactH) 36.dp else 120.dp,
                            bottom = if (isCompactH) 64.dp else 220.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(
                            when (lyricsStyle) {
                                LyricsStyleMode.APPLE_MUSIC -> 22.dp
                                LyricsStyleMode.MINIMAL -> 26.dp
                                LyricsStyleMode.CENTERED -> 28.dp
                                LyricsStyleMode.TIMELINE -> 0.dp
                                LyricsStyleMode.CHASE -> 0.dp
                                LyricsStyleMode.BUBBLE -> 0.dp
                            }
                        )
                    ) {
                        itemsIndexed(
                            items = effectiveLines,
                            key = { idx, line -> "${idx}_${line.timestampMs}" }
                        ) { idx, line ->
                            val isActive = idx == activeIndex
                            val isPast = activeIndex >= 0 && idx < activeIndex
                            val distance = if (activeIndex >= 0) abs(idx - activeIndex) else idx.coerceAtMost(4)
                            val nextLineStartMs = effectiveLines.getOrNull(idx + 1)?.timestampMs
                                ?: (line.timestampMs + 4200L)

                            val lineWords = remember(line, nextLineStartMs, wordSyncEnabled) {
                                when {
                                    !wordSyncEnabled -> emptyList()
                                    line.hasWordSync -> line.words
                                    else -> LrcParser.effectiveWordsForLine(line, nextLineStartMs)
                                }
                            }

                            val isPicked = idx in pickedIndices
                            val blurDp by animateDpAsState(
                                targetValue = when {
                                    reducedEffects || !blurUnfocused || isActive || isUserBrowsing || picking -> 0.dp
                                    distance == 1 -> 0.9.dp
                                    distance == 2 -> 1.7.dp
                                    else -> 2.6.dp
                                },
                                animationSpec = tween(360, easing = LyricScrollEasing),
                                label = "lyric_blur"
                            )

                            val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurDp > 0.05.dp) {
                                Modifier.blur(blurDp)
                            } else Modifier

                            val inactiveAlpha = when {
                                isPicked -> 1f
                                picking -> 0.56f
                                isUserBrowsing -> 0.72f
                                distance == 1 -> if (isPast) 0.42f else 0.56f
                                distance == 2 -> if (isPast) 0.30f else 0.40f
                                else -> 0.24f
                            }

                            if (line.isGap) {
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = isActive,
                                    enter = fadeIn(tween(260)) + scaleIn(initialScale = 0.7f, animationSpec = NivakMotion.SoftSpring),
                                    exit = fadeOut(tween(220)) + scaleOut(targetScale = 0.7f)
                                ) {
                                    InstrumentalBreakDots(
                                        dotColor = inkColor,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    )
                                }
                            } else {
                                when (lyricsStyle) {
                                    LyricsStyleMode.MINIMAL -> MinimalLyricRow(
                                        line = line,
                                        words = lineWords,
                                        isActive = isActive && !picking,
                                        inactiveAlpha = if (isPicked) 1f else inactiveAlpha,
                                        positionMsProvider = { latestEffectivePosMs },
                                        inkColor = inkColor,
                                        isDark = isDark,
                                        blurModifier = blurModifier,
                                        picking = picking,
                                        isPicked = isPicked,
                                        onLongClick = { onLongPressLine(idx) },
                                        onClick = {
                                            if (picking) {
                                                onTogglePickLine(idx)
                                            } else {
                                                isUserBrowsing = false
                                                onSeekTo(line.timestampMs)
                                            }
                                        }
                                    )

                                    LyricsStyleMode.CENTERED -> ObsidianLyricRow(
                                        line = line,
                                        words = lineWords,
                                        isActive = isActive && !picking,
                                        inactiveAlpha = if (isPicked) 1f else inactiveAlpha,
                                        positionMsProvider = { latestEffectivePosMs },
                                        lineEndMs = nextLineStartMs,
                                        inkColor = inkColor,
                                        glowColor = if (isDark) secondaryAccent else accentColor,
                                        isDark = isDark,
                                        centered = true,
                                        kineticPop = true,
                                        fontSize = 30.sp,
                                        lineHeight = 40.sp,
                                        blurModifier = blurModifier,
                                        picking = picking,
                                        isPicked = isPicked,
                                        onLongClick = { onLongPressLine(idx) },
                                        onClick = {
                                            if (picking) {
                                                onTogglePickLine(idx)
                                            } else {
                                                isUserBrowsing = false
                                                onSeekTo(line.timestampMs)
                                            }
                                        }
                                    )

                                    LyricsStyleMode.TIMELINE -> TimelineLyricRow(
                                        line = line,
                                        words = lineWords,
                                        isActive = isActive && !picking,
                                        isPast = isPast,
                                        isFirst = idx == 0,
                                        isLast = idx == effectiveLines.lastIndex,
                                        inactiveAlpha = if (isPicked) 1f else inactiveAlpha,
                                        positionMsProvider = { latestEffectivePosMs },
                                        inkColor = inkColor,
                                        accent = if (isDark) Color.White else accentColor,
                                        blurModifier = blurModifier,
                                        picking = picking,
                                        isPicked = isPicked,
                                        onLongClick = { onLongPressLine(idx) },
                                        onClick = {
                                            if (picking) {
                                                onTogglePickLine(idx)
                                            } else {
                                                isUserBrowsing = false
                                                onSeekTo(line.timestampMs)
                                            }
                                        }
                                    )

                                    LyricsStyleMode.APPLE_MUSIC,
                                    LyricsStyleMode.CHASE,
                                    LyricsStyleMode.BUBBLE -> Unit
                                }
                            }
                        }
                    }
                }

                !lyrics.plainText.isNullOrBlank() -> {
                    val plainLines = remember(lyrics.plainText) {
                        lyrics.plainText.orEmpty().lines().map { it.trimEnd() }.filter { it.isNotBlank() }
                    }
                    val edgeFadeBrush = remember {
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.08f to Color.Black,
                            0.88f to Color.Black,
                            1.0f to Color.Transparent
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .fadingEdge(edgeFadeBrush)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp, vertical = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        plainLines.forEachIndexed { idx, lineText ->
                            val isPicked = idx in pickedIndices
                            val bg = when {
                                isPicked -> inkColor.copy(alpha = 0.16f)
                                picking -> inkColor.copy(alpha = 0.05f)
                                else -> Color.Transparent
                            }
                            Text(
                                text = lineText,
                                fontSize = 21.sp,
                                lineHeight = 32.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = inkColor.copy(
                                    alpha = when {
                                        isPicked -> 1f
                                        picking -> 0.56f
                                        else -> 0.88f
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(bg)
                                    .combinedClickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onLongClick = { onLongPressLine(idx) },
                                        onClick = {
                                            if (picking) onTogglePickLine(idx) else onUserInteract()
                                        }
                                    )
                                    .padding(horizontal = if (picking) 10.dp else 0.dp, vertical = if (picking) 6.dp else 2.dp)
                            )
                        }
                    }
                }

                else -> {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lyrics,
                            contentDescription = null,
                            tint = inkColor.copy(alpha = 0.42f),
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "No lyrics found",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = inkColor
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Searched your enabled providers. Try again or import a local .lrc file.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = inkSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(22.dp))
                        Button(
                            onClick = onRefreshSources,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.primaryButtonBg,
                                contentColor = tokens.primaryButtonFg
                            ),
                            modifier = Modifier.pressableScale()
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Retry Sources")
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onImportLrc,
                            shape = RoundedCornerShape(999.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, chipGlassBorder),
                            modifier = Modifier.pressableScale()
                        ) {
                            Icon(Icons.Rounded.FileUpload, null, tint = inkColor, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Import .lrc", color = inkColor)
                        }
                    }
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = isUserBrowsing && !picking && lyrics.isSynced && activeIndex >= 0,
                enter = fadeIn(tween(180)) + slideInVertically { it / 2 },
                exit = fadeOut(tween(160)) + slideOutVertically { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = 14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(chipGlassBg)
                        .border(0.75.dp, chipGlassBorder, RoundedCornerShape(999.dp))
                        .pressableScale(pressedScale = 0.92f)
                        .clickable {
                            isUserBrowsing = false
                            coroutineScope.launch {
                                listState.animateScrollToItem(
                                    index = activeIndex.coerceAtLeast(0),
                                    scrollOffset = targetFocusOffset
                                )
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Sync, null, tint = inkColor, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sync", style = MaterialTheme.typography.labelMedium, color = inkColor)
                }
            }
        }
    }
}

/**
 * Single-pass feathered horizontal karaoke wipe word renderer inspired by Obsidian Music's LyricsRenderer.kt.
 * Renders every word with a smooth linear gradient sweeping from bright -> dim across a soft feathered band,
 * plus subtle vertical lift and spring scale when actively sung.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeatheredWordWipeLine(
    words: List<LyricWord>,
    positionMsProvider: () -> Long,
    inkColor: Color,
    glowColor: Color,
    isDark: Boolean,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    centered: Boolean,
    kineticPop: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val baseStyle = remember(fontSize, lineHeight, kineticPop) {
        TextStyle(
            fontSize = fontSize,
            lineHeight = lineHeight,
            fontWeight = if (kineticPop) FontWeight.Black else FontWeight.ExtraBold,
            letterSpacing = if (kineticPop) (-0.6).sp else (-0.45).sp
        )
    }
    val hasComplexScript = remember(words) {
        words.any { containsComplexScript(it.text) }
    }
    if (hasComplexScript) {
        IntactLineWordWipe(
            words = words,
            positionMsProvider = positionMsProvider,
            textStyle = baseStyle.copy(letterSpacing = 0.sp),
            inkColor = inkColor,
            glowColor = glowColor,
            isDark = isDark,
            centered = centered,
            kineticPop = kineticPop,
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = modifier
        )
        return
    }

    val positionMs = positionMsProvider()

    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onLongClick = onLongClick,
                onClick = onClick
            )
            .padding(vertical = 2.dp),
        horizontalArrangement = if (centered) Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally) else Arrangement.spacedBy(7.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        words.forEach { word ->
            val duration = (word.endMs - word.startMs).coerceAtLeast(80L).toFloat()
            val rawProgress = ((positionMs - word.startMs).toFloat() / duration).coerceIn(0f, 1f)
            val isSinging = rawProgress > 0f && rawProgress < 1f

            // Subtle rise & scale (kineticPop bounces slightly higher)
            val liftTargetDp = when {
                isSinging && kineticPop -> -4.5f
                isSinging -> -1.6f
                else -> 0f
            }
            val liftPx by animateFloatAsState(
                targetValue = with(density) { liftTargetDp.dp.toPx() },
                animationSpec = if (kineticPop) NivakMotion.BounceSpring else NivakMotion.SoftSpring,
                label = "wipe_lift"
            )
            val scaleTarget = when {
                isSinging && kineticPop -> 1.09f
                isSinging -> 1.025f
                else -> 1.0f
            }
            val wordScale by animateFloatAsState(
                targetValue = scaleTarget,
                animationSpec = if (kineticPop) NivakMotion.BounceSpring else NivakMotion.SoftSpring,
                label = "wipe_scale"
            )

            val layout = remember(word.text, baseStyle) {
                textMeasurer.measure(text = word.text, style = baseStyle)
            }
            val widthDp = with(density) { layout.size.width.toDp() }
            val heightDp = with(density) { layout.size.height.toDp() }

            Canvas(
                modifier = Modifier
                    .size(width = widthDp + 2.dp, height = heightDp + 2.dp)
                    .graphicsLayer {
                        translationY = liftPx
                        scaleX = wordScale
                        scaleY = wordScale
                        transformOrigin = TransformOrigin(0.5f, 0.72f)
                    }
            ) {
                val bright = inkColor
                val dim = inkColor.copy(alpha = if (isDark) 0.36f else 0.28f)
                val w = layout.size.width.toFloat().coerceAtLeast(1f)

                // Mirror Obsidian Music's -22%..102% feathered sweep band
                val bandPercent = 28f
                val posPercent = -bandPercent + rawProgress * (100f + bandPercent)
                val lo = posPercent / 100f
                val hi = (posPercent + bandPercent) / 100f
                val bandW = (hi - lo).coerceAtLeast(0.001f)
                fun colorAt(x: Float): Color =
                    lerp(bright, dim, ((x - lo) / bandW).coerceIn(0f, 1f))

                val s0 = lo.coerceIn(0.0001f, 0.9995f)
                val s1 = hi.coerceIn(s0 + 0.0002f, 0.9998f)
                val brush = Brush.horizontalGradient(
                    0f to colorAt(0f),
                    s0 to colorAt(s0),
                    s1 to colorAt(s1),
                    1f to colorAt(1f),
                    startX = 0f,
                    endX = w
                )

                val glowShadow = if (isSinging && isDark) {
                    val glowStrength = (kotlin.math.sin(rawProgress * Math.PI).toFloat()).coerceIn(0f, 1f)
                    Shadow(
                        color = glowColor.copy(alpha = 0.42f * glowStrength),
                        offset = Offset.Zero,
                        blurRadius = 16f
                    )
                } else null

                drawText(
                    textLayoutResult = layout,
                    brush = brush,
                    shadow = glowShadow,
                    topLeft = Offset(1f, 1f)
                )
            }
        }
    }
}

@Composable
private fun ObsidianLyricRow(
    line: LyricLine,
    words: List<LyricWord>,
    isActive: Boolean,
    inactiveAlpha: Float,
    positionMsProvider: () -> Long,
    lineEndMs: Long,
    inkColor: Color,
    glowColor: Color,
    isDark: Boolean,
    centered: Boolean,
    kineticPop: Boolean,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    blurModifier: Modifier,
    picking: Boolean = false,
    isPicked: Boolean = false,
    onLongClick: () -> Unit = {},
    onClick: () -> Unit
) {
    val rowScale by animateFloatAsState(
        targetValue = if (isActive) 1.0f else if (kineticPop) 0.94f else 0.97f,
        animationSpec = if (kineticPop) NivakMotion.JellySpring else NivakMotion.SoftSpring,
        label = "obs_row_scale"
    )
    val origin = if (centered) TransformOrigin(0.5f, 0.5f) else TransformOrigin(0.0f, 0.5f)
    val rowBg = when {
        isPicked -> inkColor.copy(alpha = 0.16f)
        picking -> inkColor.copy(alpha = 0.05f)
        else -> Color.Transparent
    }

    if (isActive && words.isNotEmpty() && !picking) {
        FeatheredWordWipeLine(
            words = words,
            positionMsProvider = positionMsProvider,
            inkColor = inkColor,
            glowColor = glowColor,
            isDark = isDark,
            fontSize = fontSize,
            lineHeight = lineHeight,
            centered = centered,
            kineticPop = kineticPop,
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = Modifier.graphicsLayer {
                scaleX = rowScale
                scaleY = rowScale
                transformOrigin = origin
            }
        )
    } else {
        val targetAlpha = if (isActive) 1f else inactiveAlpha
        val animatedAlpha by animateFloatAsState(
            targetValue = targetAlpha,
            animationSpec = tween(320, easing = LyricScrollEasing),
            label = "obs_row_alpha"
        )
        Text(
            text = line.text,
            fontSize = if (isActive) fontSize else (fontSize.value - 2f).sp,
            lineHeight = if (isActive) lineHeight else (lineHeight.value - 2f).sp,
            fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Bold,
            letterSpacing = (-0.45).sp,
            textAlign = if (centered) TextAlign.Center else TextAlign.Start,
            color = inkColor.copy(alpha = animatedAlpha),
            modifier = Modifier
                .fillMaxWidth()
                .then(blurModifier)
                .graphicsLayer {
                    scaleX = rowScale
                    scaleY = rowScale
                    transformOrigin = origin
                }
                .clip(RoundedCornerShape(14.dp))
                .background(rowBg)
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onLongClick = onLongClick,
                    onClick = onClick
                )
                .padding(horizontal = if (picking) 10.dp else 0.dp, vertical = if (picking) 6.dp else 2.dp)
        )
    }
}

@Composable
private fun MinimalLyricRow(
    line: LyricLine,
    words: List<LyricWord>,
    isActive: Boolean,
    inactiveAlpha: Float,
    positionMsProvider: () -> Long,
    inkColor: Color,
    isDark: Boolean,
    blurModifier: Modifier,
    picking: Boolean = false,
    isPicked: Boolean = false,
    onLongClick: () -> Unit = {},
    onClick: () -> Unit
) {
    val rowBg = when {
        isPicked -> inkColor.copy(alpha = 0.16f)
        picking -> inkColor.copy(alpha = 0.05f)
        else -> Color.Transparent
    }
    if (isActive && words.isNotEmpty() && !picking) {
        MinimalWordWipeLine(
            words = words,
            positionMs = positionMsProvider(),
            inkColor = inkColor,
            isDark = isDark,
            onClick = onClick,
            onLongClick = onLongClick
        )
    } else {
        val alpha by animateFloatAsState(
            targetValue = if (isActive) 1f else inactiveAlpha,
            animationSpec = tween(300, easing = LyricScrollEasing),
            label = "min_a"
        )
        Text(
            text = line.text,
            fontSize = if (isActive) 27.sp else 25.sp,
            lineHeight = if (isActive) 35.sp else 33.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.38).sp,
            color = inkColor.copy(alpha = alpha),
            modifier = Modifier
                .fillMaxWidth()
                .then(blurModifier)
                .clip(RoundedCornerShape(14.dp))
                .background(rowBg)
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onLongClick = onLongClick,
                    onClick = onClick
                )
                .padding(horizontal = if (picking) 10.dp else 0.dp, vertical = if (picking) 6.dp else 2.dp)
        )
    }
}

@Composable
private fun TimelineLyricRow(
    line: LyricLine,
    words: List<LyricWord>,
    isActive: Boolean,
    isPast: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    inactiveAlpha: Float,
    positionMsProvider: () -> Long,
    inkColor: Color,
    accent: Color,
    blurModifier: Modifier,
    picking: Boolean = false,
    isPicked: Boolean = false,
    onLongClick: () -> Unit = {},
    onClick: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val dotSize by animateDpAsState(if (isActive) 10.dp else 5.dp, NivakMotion.SoftSpring.let { tween(220) }, label = "tl_dot")
    val railColor = inkColor.copy(alpha = 0.14f)
    val rowBg = when {
        isPicked -> inkColor.copy(alpha = 0.16f)
        picking -> inkColor.copy(alpha = 0.05f)
        else -> Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(14.dp))
            .background(rowBg)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onLongClick = onLongClick,
                onClick = onClick
            )
            .padding(horizontal = if (picking) 8.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = FormatUtils.formatDuration(line.timestampMs),
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = if (isActive) accent else inkColor.copy(alpha = 0.36f),
            modifier = Modifier.width(38.dp)
        )

        Box(
            modifier = Modifier
                .width(22.dp)
                .fillMaxHeight(),
            contentAlignment = Alignment.Center
        ) {
            if (!isFirst) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .width(1.dp)
                        .fillMaxHeight(0.5f)
                        .background(if (isPast || isActive) accent.copy(alpha = 0.42f) else railColor)
                )
            }
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .width(1.dp)
                        .fillMaxHeight(0.5f)
                        .background(if (isPast) accent.copy(alpha = 0.42f) else railColor)
                )
            }
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(
                        when {
                            isActive -> accent
                            isPast -> inkColor.copy(alpha = 0.46f)
                            else -> inkColor.copy(alpha = 0.20f)
                        }
                    )
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 13.dp)
                .then(blurModifier)
        ) {
            if (isActive && words.isNotEmpty() && !picking) {
                FeatheredWordWipeLine(
                    words = words,
                    positionMsProvider = positionMsProvider,
                    inkColor = inkColor,
                    glowColor = accent,
                    isDark = tokens.isDark,
                    fontSize = 23.sp,
                    lineHeight = 30.sp,
                    centered = false,
                    kineticPop = false,
                    onClick = onClick,
                    onLongClick = onLongClick
                )
            } else {
                Text(
                    text = line.text,
                    fontSize = if (isActive) 23.sp else 18.sp,
                    lineHeight = if (isActive) 30.sp else 24.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                    color = inkColor.copy(alpha = if (isActive) 1f else inactiveAlpha)
                )
            }
        }
    }
}

/**
 * Theme-aware Obsidian-style Lyrics Style selector dialog (strictly lyric animation styles).
 */
@Composable
fun LyricsStylePickerDialog(
    selected: LyricsStyleMode,
    onSelect: (LyricsStyleMode) -> Unit,
    onDismiss: () -> Unit,
    anchorInRoot: Offset? = null
) {
    val tokens = NivakThemeTokens.colors
    GlassOverlayCard(
        title = "Lyrics Style",
        centeredHeader = true,
        showCloseButton = false,
        anchorInRoot = anchorInRoot,
        onDismiss = onDismiss
    ) { dismissAnimated ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            LyricsStyleMode.entries.forEach { mode ->
                val isSelected = mode == selected
                val rowBg by animateColorAsState(
                    targetValue = if (isSelected) tokens.selectedRowBg else Color.Transparent,
                    animationSpec = tween(180),
                    label = "style_row_bg"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(rowBg)
                        .pressableScale(pressedScale = 0.96f)
                        .clickable {
                            dismissAnimated()
                            onSelect(mode)
                        }
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LyricsStyleMiniPreview(mode = mode, accent = tokens.accent)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = mode.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) tokens.textPrimary else tokens.textSecondary
                        )
                        Text(
                            text = mode.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected",
                            tint = tokens.accent,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LyricsBackgroundSwatch(
    mode: LyricsBackgroundMode,
    previewColors: List<Color>,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    val c0 = previewColors.getOrElse(0) { Color(0xFF4F46E5) }
    val c1 = previewColors.getOrElse(1) { Color(0xFFDB2777) }
    val c2 = previewColors.getOrElse(2) { Color(0xFF0EA5E9) }
    val c3 = previewColors.getOrElse(3) { Color(0xFF1E1B4B) }
    val shape = RoundedCornerShape(12.dp)

    Box(
        modifier = modifier
            .size(width = 40.dp, height = 40.dp)
            .clip(shape)
            .border(0.8.dp, tokens.divider, shape)
            .then(
                when (mode) {
                    LyricsBackgroundMode.ANIMATED_GRADIENT -> Modifier.background(
                        Brush.sweepGradient(listOf(c0, c1, c2, c3, c0))
                    )
                    LyricsBackgroundMode.GRADIENT -> Modifier.background(
                        Brush.verticalGradient(listOf(c0, c1, c3))
                    )
                    LyricsBackgroundMode.SOLID_COLOR -> Modifier.background(c0)
                    LyricsBackgroundMode.PURE_BLACK -> Modifier.background(Color.Black)
                }
            )
    )
}

@Composable
fun LyricsBackgroundPickerDialog(
    selected: LyricsBackgroundMode,
    onSelect: (LyricsBackgroundMode) -> Unit,
    onDismiss: () -> Unit,
    previewColors: List<Color> = listOf(
        Color(0xFF5B4B9A),
        Color(0xFFB44C6D),
        Color(0xFF2D6A8A),
        Color(0xFF12131F)
    ),
    anchorInRoot: Offset? = null
) {
    val tokens = NivakThemeTokens.colors
    GlassOverlayCard(
        title = "Lyrics Background",
        centeredHeader = true,
        showCloseButton = false,
        anchorInRoot = anchorInRoot,
        onDismiss = onDismiss
    ) { dismissAnimated ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            LyricsBackgroundMode.entries.forEach { mode ->
                val isSelected = mode == selected
                val rowBg by animateColorAsState(if (isSelected) tokens.selectedRowBg else Color.Transparent, tween(180), label = "bg_opt")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(rowBg)
                        .pressableScale(pressedScale = 0.96f)
                        .clickable {
                            dismissAnimated()
                            onSelect(mode)
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LyricsBackgroundSwatch(mode = mode, previewColors = previewColors)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(mode.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                        Text(mode.subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
                    }
                    if (isSelected) Icon(Icons.Rounded.Check, null, tint = tokens.accent, modifier = Modifier.size(19.dp))
                }
            }
        }
    }
}

@Composable
private fun InstrumentalBreakDots(
    dotColor: Color,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "break_dots")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier) {
        repeat(3) { idx ->
            val pulse by infinite.animateFloat(
                initialValue = 0.35f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(720, delayMillis = idx * 180, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "dot_$idx"
            )
            Box(
                modifier = Modifier
                    .size(11.dp)
                    .graphicsLayer {
                        val s = 0.78f + 0.32f * pulse
                        scaleX = s
                        scaleY = s
                        alpha = 0.32f + 0.68f * pulse
                    }
                    .clip(CircleShape)
                    .background(dotColor)
            )
        }
    }
}

@Composable
private fun LyricsShimmerSkeleton(inkColor: Color) {
    val infinite = rememberInfiniteTransition(label = "lyrics_shimmer")
    val shift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "shimmer_x"
    )
    val brush = Brush.linearGradient(
        colors = listOf(inkColor.copy(alpha = 0.06f), inkColor.copy(alpha = 0.16f), inkColor.copy(alpha = 0.06f)),
        start = Offset(shift - 300f, 0f),
        end = Offset(shift + 300f, 0f)
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 96.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        listOf(0.84f, 0.62f, 0.90f, 0.54f, 0.78f, 0.66f).forEach { frac ->
            Box(
                modifier = Modifier
                    .fillMaxWidth(frac)
                    .height(26.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(brush)
            )
        }
    }
}

@Composable
internal fun LyricsSourcePickerDialog(
    currentProviderName: String?,
    onSelectAuto: () -> Unit,
    onSelectProvider: (LyricsProvider) -> Unit,
    onImportLrc: () -> Unit,
    onDismiss: () -> Unit,
    anchorInRoot: Offset? = null
) {
    val tokens = NivakThemeTokens.colors
    GlassOverlayCard(
        title = "Lyrics Source",
        centeredHeader = true,
        showCloseButton = false,
        anchorInRoot = anchorInRoot,
        onDismiss = onDismiss
    ) { dismissAnimated ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val isAuto = currentProviderName.isNullOrBlank() || currentProviderName.equals("Auto", ignoreCase = true)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isAuto) tokens.selectedRowBg else Color.Transparent)
                    .pressableScale(pressedScale = 0.96f)
                    .clickable {
                        dismissAnimated()
                        onSelectAuto()
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = tokens.accent, modifier = Modifier.size(19.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto (Best Match)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                    Text("Searches all sources & picks best sync", style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
                }
                if (isAuto) Icon(Icons.Rounded.Check, null, tint = tokens.accent, modifier = Modifier.size(19.dp))
            }

            Spacer(modifier = Modifier.height(6.dp))

            LyricsProvider.entries.forEach { provider ->
                val isSelected = currentProviderName?.equals(provider.displayName, ignoreCase = true) == true
                val rowBg by animateColorAsState(if (isSelected) tokens.selectedRowBg else Color.Transparent, tween(180), label = "src_opt")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(rowBg)
                        .pressableScale(pressedScale = 0.96f)
                        .clickable {
                            dismissAnimated()
                            onSelectProvider(provider)
                        }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(provider.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                        Text(provider.tag, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
                    }
                    if (isSelected) Icon(Icons.Rounded.Check, null, tint = tokens.accent, modifier = Modifier.size(19.dp))
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(tokens.selectedRowBg.copy(alpha = 0.55f))
                    .border(0.75.dp, tokens.divider, RoundedCornerShape(16.dp))
                    .pressableScale(pressedScale = 0.96f)
                    .clickable {
                        dismissAnimated()
                        onImportLrc()
                    }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.FileUpload, null, tint = tokens.textPrimary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Text("Import .lrc / .ttml file", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium, color = tokens.textPrimary)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LyricsSelectionActionBar(
    selectedCount: Int,
    inkColor: Color,
    chipGlassBg: Color,
    chipGlassBorder: Color,
    onCancel: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    val isDark = tokens.isDark || (inkColor == Color.White)
    val shareBg = if (selectedCount > 0) {
        if (isDark) Color.White else tokens.primaryButtonBg
    } else {
        inkColor.copy(alpha = 0.18f)
    }
    val shareFg = if (selectedCount > 0) {
        if (isDark) Color(0xFF101116) else tokens.primaryButtonFg
    } else {
        inkColor.copy(alpha = 0.45f)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(chipGlassBg)
                .border(0.75.dp, chipGlassBorder, RoundedCornerShape(16.dp))
                .pressableScale(pressedScale = 0.95f)
                .clickable(onClick = onCancel),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Close, contentDescription = null, tint = inkColor, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Cancel",
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                fontWeight = FontWeight.SemiBold,
                color = inkColor
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(shareBg)
                .pressableScale(pressedScale = 0.95f)
                .clickable(enabled = selectedCount > 0, onClick = onShare),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.IosShare, contentDescription = null, tint = shareFg, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Share",
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                fontWeight = FontWeight.Bold,
                color = shareFg
            )
        }
    }
}

@Composable
private fun LyricsVolumeSlider(
    ink: Color,
    onInteract: () -> Unit
) {
    val context = LocalContext.current
    val audioManager = remember(context) {
        runCatching { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }.getOrNull()
    }
    val maxVol = remember(audioManager) {
        runCatching { audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }.getOrNull()?.coerceAtLeast(1) ?: 1
    }
    var volFraction by remember {
        mutableStateOf(
            runCatching {
                audioManager?.let {
                    it.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol.toFloat()
                }
            }.getOrNull()?.coerceIn(0f, 1f) ?: 0.5f
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.AutoMirrored.Rounded.VolumeDown, null, tint = ink.copy(alpha = 0.68f), modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Slider(
            value = volFraction,
            onValueChange = {
                onInteract()
                volFraction = it
                runCatching {
                    audioManager?.setStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        (it * maxVol).roundToInt().coerceIn(0, maxVol),
                        0
                    )
                }
            },
            track = { state ->
                SliderDefaults.Track(
                    sliderState = state,
                    modifier = Modifier.height(5.dp),
                    thumbTrackGapSize = 0.dp,
                    colors = SliderDefaults.colors(
                        activeTrackColor = ink.copy(alpha = 0.90f),
                        inactiveTrackColor = ink.copy(alpha = 0.24f)
                    )
                )
            },
            thumb = { Spacer(modifier = Modifier.size(1.dp)) },
            modifier = Modifier.weight(1f).height(20.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, tint = ink.copy(alpha = 0.68f), modifier = Modifier.size(18.dp))
    }
}
