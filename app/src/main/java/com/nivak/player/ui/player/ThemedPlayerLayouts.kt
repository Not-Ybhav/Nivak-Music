package com.nivak.player.ui.player

import android.content.Context
import android.media.AudioManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nivak.player.domain.model.LyricsData
import com.nivak.player.domain.model.PlaybackUiState
import com.nivak.player.domain.model.RepeatModeState
import com.nivak.player.domain.model.Song
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.components.AnimatedArtworkOverlay
import com.nivak.player.ui.components.AudioQualityBadge
import com.nivak.player.ui.components.TransitioningArtworkStage
import com.nivak.player.ui.components.scrubbableSeekGesture
import com.nivak.player.ui.theme.AnimatedPlayPauseButton
import com.nivak.player.ui.theme.AnimatedPlayPauseGlyph
import com.nivak.player.ui.theme.AnimatedSkipButton
import com.nivak.player.ui.theme.AnimatedSkipGlyph
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.ui.theme.rememberIsAppStarted
import com.nivak.player.ui.theme.rememberNivakHaptics
import com.nivak.player.ui.theme.stableStatusBarsPadding
import com.nivak.player.util.FormatUtils
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Shared stateful rotation angle that advances smoothly while [isPlaying] is true
 * and freezes cleanly right where it is when paused (never snaps back to 0°).
 */
@Composable
private fun rememberPlayableRotation(isPlaying: Boolean, degreesPerSecond: Float = 26f): Float {
    val isStarted = rememberIsAppStarted()
    var angle by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying, isStarted, degreesPerSecond) {
        if (!isPlaying || !isStarted) return@LaunchedEffect
        var lastMs = 0L
        while (true) {
            withFrameMillis { now ->
                val dt = if (lastMs == 0L) 0f else ((now - lastMs).coerceIn(0L, 64L)) / 1000f
                lastMs = now
                angle = (angle + degreesPerSecond * dt) % 360f
            }
        }
    }
    return angle
}

@Composable
private fun rememberPlayablePhase(isPlaying: Boolean, speed: Float = 2.6f): Float {
    val isStarted = rememberIsAppStarted()
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying, isStarted, speed) {
        if (!isPlaying || !isStarted) return@LaunchedEffect
        var lastMs = 0L
        while (true) {
            withFrameMillis { now ->
                val dt = if (lastMs == 0L) 0f else ((now - lastMs).coerceIn(0L, 64L)) / 1000f
                lastMs = now
                phase = (phase + speed * dt) % (2f * PI.toFloat())
            }
        }
    }
    return phase
}

@Composable
private fun AnchoredBottomUtilityRow(
    hasLyrics: Boolean,
    sleepActive: Boolean,
    iconTint: Color,
    mutedTint: Color,
    state: FullPlayerUiState,
    onShowLyrics: () -> Unit,
    onShowSleep: () -> Unit,
    onShowQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = com.nivak.player.ui.components.NivakModernIcons.Lyrics,
            contentDescription = "Lyrics",
            tint = if (hasLyrics) iconTint else mutedTint,
            modifier = Modifier
                .size(22.dp)
                .pressableScale(pressedScale = 0.84f)
                .clickable(onClick = onShowLyrics)
        )
        Icon(
            imageVector = com.nivak.player.ui.components.NivakModernIcons.SleepTimer,
            contentDescription = "Sleep timer",
            tint = if (sleepActive) iconTint else mutedTint,
            modifier = Modifier
                .size(22.dp)
                .onGloballyPositioned { coords ->
                    state.sleepTimerAnchorInRoot = coords.boundsInRoot().center
                }
                .pressableScale(pressedScale = 0.84f)
                .clickable(onClick = onShowSleep)
        )
        Icon(
            imageVector = com.nivak.player.ui.components.NivakModernIcons.Queue,
            contentDescription = "Queue",
            tint = iconTint.copy(alpha = 0.88f),
            modifier = Modifier
                .size(24.dp)
                .onGloballyPositioned { coords ->
                    state.queueAnchorInRoot = coords.boundsInRoot().center
                }
                .pressableScale(pressedScale = 0.84f)
                .clickable(onClick = onShowQueue)
        )
    }
}

// â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•
//  1. RETRO PLAYER (matching `retro` screenshot)
//     Muted dusty artwork-tinted background, matte vinyl disc with orbiting dot,
//     dual-rail tick ruler scrubber with orange vertical needle, and 3 tactile blocks.
// â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•

@Composable
internal fun RetroPlayerLayout(
    song: Song,
    playbackState: PlaybackUiState,
    smoothPositionMs: Long,
    lyrics: LyricsData,
    artworkColors: List<Color>,
    settings: PlayerSettings,
    actions: PlayerActions,
    state: FullPlayerUiState
) {
    val haptics = rememberNivakHaptics()
    val tokens = NivakThemeTokens.colors
    val baseTint = remember(artworkColors, tokens.isDark) {
        val raw = artworkColors.getOrElse(0) { Color(0xFF7B6B6B) }
        if (tokens.isDark) lerpColor(raw, Color(0xFF4F4649), 0.72f)
        else lerpColor(raw, Color(0xFFAEA3A3), 0.70f)
    }
    val inkPrimary = if (tokens.isDark) Color(0xFFF3EFEF) else Color(0xFF1E1A1A)
    val inkMuted = inkPrimary.copy(alpha = 0.56f)
    val btnSurface = inkPrimary.copy(alpha = if (tokens.isDark) 0.14f else 0.10f)
    val needleColor = Color(0xFFE05A3A)
    val discAngle = rememberPlayableRotation(playbackState.isPlaying, degreesPerSecond = 20f)
    val duration = playbackState.durationMs.coerceAtLeast(1L)
    val progress = if (state.isSeeking) state.seekSliderValue else (smoothPositionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    val displayPosMs = if (state.isSeeking) (state.seekSliderValue * duration).toLong() else smoothPositionMs

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(baseTint, lerpColor(baseTint, Color.Black, if (tokens.isDark) 0.24f else 0.08f))
                )
            )
            .stableStatusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Minimal top chevron + options
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Minimize",
                tint = inkPrimary,
                modifier = Modifier
                    .size(30.dp)
                    .pressableScale(pressedScale = 0.86f)
                    .clickable { actions.onMinimize() }
            )
            Icon(
                imageVector = Icons.Rounded.MoreHoriz,
                contentDescription = "Options",
                tint = inkPrimary,
                modifier = Modifier
                    .size(28.dp)
                    .onGloballyPositioned { state.menuAnchorInRoot = it.boundsInRoot().center }
                    .pressableScale(pressedScale = 0.86f)
                    .clickable { state.menuExpanded = true }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Left-aligned bold retro title + genre/album subtitle
        AnimatedContent(
            targetState = song,
            contentKey = { it.id },
            transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(180)) },
            label = "retro_meta",
            modifier = Modifier.fillMaxWidth()
        ) { current ->
            val titleSharedMod = if (current.id == song.id) Modifier.playerSharedBounds("player_title_${current.id}") else Modifier
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = current.title,
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = titleSharedMod.basicMarquee()
                )
                Text(
                    text = current.genre.ifBlank { current.album.ifBlank { "Offline Audio" } },
                    style = MaterialTheme.typography.bodyMedium,
                    color = inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // Matte dark vinyl disc with centered album art + rotating white edge dot
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth().weight(1.4f, fill = false),
            contentAlignment = Alignment.Center
        ) {
            val retroDisc = minOf(maxWidth * 0.72f, maxHeight, 256.dp).coerceAtLeast(116.dp)
            Box(
                modifier = Modifier.size(retroDisc),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .rotate(discAngle)
                        .clip(CircleShape)
                        .background(Color(0xFF232224)),
                    contentAlignment = Alignment.Center
                ) {
                    // Orbiting white dot marker along bottom rim of the matte vinyl
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.92f))
                    )
                }

                TransitioningArtworkStage(
                    song = song,
                    transition = settings.musicChangeTransition,
                    direction = playbackState.transitionDirection,
                    transitionNonce = playbackState.transitionNonce,
                    shape = CircleShape,
                    accentColor = baseTint,
                    cornerRadius = retroDisc * 0.25f,
                    modifier = Modifier
                        .size(retroDisc * 0.5f)
                        .playerSharedBounds("player_art_${song.id}")
                        .rotate(discAngle)
                ) { current ->
                    Box(modifier = Modifier.fillMaxSize()) {
                        AlbumArt(
                            artworkUri = current.artworkUri,
                            seed = "${current.title}-${current.artist}",
                            shape = CircleShape,
                            iconSize = 36.dp,
                            crossfade = false,
                            modifier = Modifier.fillMaxSize()
                        )
                        AnimatedArtworkOverlay(
                            artist = current.artist,
                            title = current.title,
                            album = current.album,
                            enabled = settings.anyMotionArtworkEnabled && current.id == song.id,
                            useAppleMusic = settings.animatedArtworkEnabled,
                            durationMs = current.durationMs,
                            isPlaying = playbackState.isPlaying
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Sound quality label directly under the thumbnail
        AudioQualityBadge(
            quality = song.qualityInfo,
            isUpgrading = playbackState.isUpgradingQuality,
            contentColorOverride = inkPrimary.copy(alpha = 0.80f),
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(btnSurface)
                .onGloballyPositioned { state.qualityAnchorInRoot = it.boundsInRoot().center }
                .clickable { state.showQualitySheet = true }
                .padding(horizontal = 10.dp, vertical = 4.dp)
        )

        Spacer(modifier = Modifier.weight(1f))

        // Artist row with mini avatar & compact pill button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .clickable {
                        actions.onMinimize()
                        actions.onGoToArtist(song.artist)
                    }
            ) {
                AlbumArt(
                    artworkUri = song.artworkUri,
                    seed = song.artist,
                    shape = CircleShape,
                    iconSize = 12.dp,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = song.artist,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(btnSurface)
                    .pressableScale(pressedScale = 0.92f)
                    .clickable { haptics.tick(); state.showLyrics = true }
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (lyrics.hasLyrics) "Lyrics" else "Find Lyrics",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = inkPrimary
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            com.nivak.player.ui.components.BestPartPill(
                songId = song.id,
                bestPartPositionMs = playbackState.bestPartPositionMs,
                smoothPositionMs = smoothPositionMs,
                isAutoMixing = playbackState.isAutoMixing,
                onSeekTo = actions.onSeekTo,
                isLightBackdrop = !tokens.isDark
            )
        }

        // Retro dual-rail tick-ruler progress scrubber with orange vertical needle
        RetroTickRulerScrubber(
            progress = progress,
            tickColor = inkPrimary.copy(alpha = 0.42f),
            needleColor = needleColor,
            onSeekChange = state::startSeek,
            onSeekFinish = { state.finishSeek(duration, actions.onSeekTo) },
            modifier = Modifier.fillMaxWidth().height(54.dp)
        )

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = FormatUtils.formatDuration(displayPosMs),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = inkMuted
            )
            Text(
                text = if (state.showRemainingTime) "-${FormatUtils.formatDuration((duration - displayPosMs).coerceAtLeast(0L))}"
                else FormatUtils.formatDuration(duration),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = inkMuted,
                modifier = Modifier.clickable { state.showRemainingTime = !state.showRemainingTime }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 3 large tactile rounded-square transport blocks
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AnimatedSkipButton(
                isNext = false,
                icon = Icons.Rounded.SkipPrevious,
                contentDescription = "Previous",
                tint = inkPrimary,
                iconSize = 34.dp,
                onClick = { haptics.click(); actions.onPrevious() },
                modifier = Modifier
                    .weight(1f)
                    .height(84.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(btnSurface)
            )
            AnimatedPlayPauseButton(
                isPlaying = playbackState.isPlaying,
                tint = inkPrimary,
                size = 48.dp,
                haloColor = inkPrimary,
                containerColor = btnSurface,
                onClick = { haptics.click(); actions.onPlayPause() },
                modifier = Modifier
                    .weight(1f)
                    .height(84.dp)
                    .clip(RoundedCornerShape(16.dp))
            )
            AnimatedSkipButton(
                isNext = true,
                icon = Icons.Rounded.SkipNext,
                contentDescription = "Next",
                tint = inkPrimary,
                iconSize = 34.dp,
                onClick = { haptics.click(); actions.onNext() },
                modifier = Modifier
                    .weight(1f)
                    .height(84.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(btnSurface)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        AnchoredBottomUtilityRow(
            hasLyrics = lyrics.hasLyrics,
            sleepActive = playbackState.sleepTimer.isActive,
            iconTint = inkPrimary,
            mutedTint = inkMuted,
            state = state,
            onShowLyrics = { haptics.tick(); state.showLyrics = true },
            onShowSleep = { haptics.tick(); state.showSleepTimer = true },
            onShowQueue = { haptics.tick(); state.showQueueSheet = true }
        )
    }
}

@Composable
private fun RetroTickRulerScrubber(
    progress: Float,
    tickColor: Color,
    needleColor: Color,
    onSeekChange: (Float) -> Unit,
    onSeekFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier.scrubbableSeekGesture(
            onStart = onSeekChange,
            onMove = onSeekChange,
            onEnd = onSeekFinish,
            onCancel = onSeekFinish
        )
    ) {
        val w = size.width
        val h = size.height
        if (w <= 4f || h <= 4f) return@Canvas
        val tickCount = 60
        val step = w / tickCount.toFloat()

        // Top & bottom ruler rails
        drawLine(tickColor, Offset(0f, 2f), Offset(w, 2f), strokeWidth = 1.5f)
        drawLine(tickColor, Offset(0f, h - 2f), Offset(w, h - 2f), strokeWidth = 1.5f)

        for (i in 0..tickCount) {
            val x = i * step
            val len = if (i % 5 == 0) 11.dp.toPx() else 6.dp.toPx()
            drawLine(tickColor, Offset(x, 2f), Offset(x, 2f + len), strokeWidth = 1.8f, cap = StrokeCap.Round)
            drawLine(tickColor, Offset(x, h - 2f), Offset(x, h - 2f - len), strokeWidth = 1.8f, cap = StrokeCap.Round)
        }

        // Tall vertical orange needle indicator
        val needleX = (progress.coerceIn(0f, 1f) * w).coerceIn(2f, (w - 2f).coerceAtLeast(2f))
        drawLine(
            color = needleColor.copy(alpha = 0.28f),
            start = Offset(needleX, 0f),
            end = Offset(needleX, h),
            strokeWidth = 8.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = needleColor,
            start = Offset(needleX, 0f),
            end = Offset(needleX, h),
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

// â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•
//  2. SUPERNOVA PLAYER (matching `supernova` screenshot)
//     Vivid artwork aura fading into deep OLED black, glass CD ring flanked by
//     peeking prev/next covers, circular progress arc + time label at bottom.
// â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•

@Composable
internal fun SupernovaPlayerLayout(
    song: Song,
    playbackState: PlaybackUiState,
    smoothPositionMs: Long,
    lyrics: LyricsData,
    artworkColors: List<Color>,
    settings: PlayerSettings,
    actions: PlayerActions,
    state: FullPlayerUiState
) {
    val haptics = rememberNivakHaptics()
    val rawAuraTop = artworkColors.getOrElse(0) { Color(0xFF7C3AED) }
    val rawAuraMid = lerpColor(artworkColors.getOrElse(1) { rawAuraTop }, Color.Black, 0.56f)
    val rawArcColor = lerpColor(rawAuraTop, Color(0xFF8AB4FF), 0.55f)
    val auraTop by animateColorAsState(rawAuraTop, tween(700), label = "sn_aura_top")
    val auraMid by animateColorAsState(rawAuraMid, tween(700), label = "sn_aura_mid")
    val arcColor by animateColorAsState(rawArcColor, tween(700), label = "sn_arc_color")
    val duration = playbackState.durationMs.coerceAtLeast(1L)
    val progress = if (state.isSeeking) state.seekSliderValue else (smoothPositionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    val displayPosMs = if (state.isSeeking) (state.seekSliderValue * duration).toLong() else smoothPositionMs
    val discAngle = rememberPlayableRotation(playbackState.isPlaying, degreesPerSecond = 18f)

    // Interactive horizontal drag-to-change-track state with slower, liquid-smooth inertia
    var rawSwipeDragPx by remember { mutableFloatStateOf(0f) }
    val swipeDragOffset by animateFloatAsState(
        targetValue = rawSwipeDragPx,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 170f),
        label = "sn_swipe_drag"
    )
    val carouselEase = remember { CubicBezierEasing(0.18f, 1.0f, 0.30f, 1.0f) }

    val prevSong = playbackState.queue.getOrNull(playbackState.currentIndex - 1)
    val nextSong = playbackState.queue.getOrNull(playbackState.currentIndex + 1)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0.00f to auraTop.copy(alpha = 0.90f),
                    0.42f to auraMid,
                    0.68f to Color(0xFF040406),
                    1.00f to Color.Black
                )
            )
            .stableStatusBarsPadding()
            .navigationBarsPadding()
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Minimize",
                tint = Color.White,
                modifier = Modifier
                    .size(30.dp)
                    .pressableScale(pressedScale = 0.86f)
                    .clickable { actions.onMinimize() }
            )
            Box(
                modifier = Modifier
                    .width(34.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.55f))
            )
            Icon(
                imageVector = Icons.Rounded.MoreHoriz,
                contentDescription = "Options",
                tint = Color.White,
                modifier = Modifier
                    .size(28.dp)
                    .onGloballyPositioned { state.menuAnchorInRoot = it.boundsInRoot().center }
                    .pressableScale(pressedScale = 0.86f)
                    .clickable { state.menuExpanded = true }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Left-aligned title/artist + heart row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedContent(
                targetState = song,
                contentKey = { it.id },
                transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(180)) },
                label = "supernova_meta",
                modifier = Modifier.weight(1f)
            ) { current ->
                val titleSharedMod = if (current.id == song.id) Modifier.playerSharedBounds("player_title_${current.id}") else Modifier
                val artistSharedMod = if (current.id == song.id) Modifier.playerSharedBounds("player_artist_${current.id}") else Modifier
                Column {
                    Text(
                        text = current.title,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Medium),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = titleSharedMod.basicMarquee()
                    )
                    Text(
                        text = current.artist,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal),
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = artistSharedMod.clickable {
                            actions.onMinimize()
                            actions.onGoToArtist(current.artist)
                        }
                    )
                }
            }
            ListenTogetherIconBadgeButton(
                isInRoom = settings.isInListenTogetherRoom,
                hasUnreadTag = settings.hasListenTogetherUnreadTag,
                tint = Color.White.copy(alpha = 0.86f),
                accentTint = NivakThemeTokens.colors.accent,
                buttonSize = 30.dp,
                iconSize = 20.dp,
                onClick = {
                    haptics.click()
                    actions.onOpenListenTogether()
                }
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .pressableScale(pressedScale = 0.84f)
                    .clickable {
                        haptics.click()
                        actions.onAddToPlaylist(song)
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Add to playlist",
                    tint = Color.White.copy(alpha = 0.86f),
                    modifier = Modifier.size(23.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Icon(
                imageVector = if (song.isLiked) com.nivak.player.ui.components.NivakModernIcons.HeartFilled else com.nivak.player.ui.components.NivakModernIcons.HeartOutline,
                contentDescription = "Like",
                tint = if (song.isLiked) Color(0xFFFF4D6D) else Color.White.copy(alpha = 0.86f),
                modifier = Modifier
                    .size(25.dp)
                    .pressableScale(pressedScale = 0.84f)
                    .clickable { haptics.confirm(); actions.onToggleLike(song.id) }
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        // Center showcase: swipeable disc carousel (outgoing slides & fades out, incoming slides & fades in!)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1.4f, fill = false)
                .height(290.dp)
                .pointerInput(song.id) {
                    val thresholdPx = 110f
                    detectHorizontalDragGestures(
                        onDragStart = { rawSwipeDragPx = 0f },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            rawSwipeDragPx = (rawSwipeDragPx + dragAmount * 0.72f).coerceIn(-220f, 220f)
                        },
                        onDragEnd = {
                            val finalDrag = rawSwipeDragPx
                            rawSwipeDragPx = 0f
                            when {
                                finalDrag < -thresholdPx -> {
                                    haptics.click()
                                    actions.onNext()
                                }
                                finalDrag > thresholdPx -> {
                                    haptics.click()
                                    actions.onPrevious()
                                }
                            }
                        },
                        onDragCancel = { rawSwipeDragPx = 0f }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            val dragFrac = (abs(swipeDragOffset) / 220f).coerceIn(0f, 1f)

            // Peeking left/right side discs fade & transition smoothly with queue changes
            AnimatedContent(
                targetState = prevSong,
                contentKey = { it?.id ?: -1L },
                transitionSpec = {
                    (fadeIn(tween(340)) + scaleIn(initialScale = 0.72f, animationSpec = tween(360, easing = carouselEase))) togetherWith
                        (fadeOut(tween(240)) + scaleOut(targetScale = 0.72f, animationSpec = tween(260)))
                },
                label = "sn_prev_peek",
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset { IntOffset((-42).dp.roundToPx() + (swipeDragOffset * 0.42f).roundToInt(), 0) }
            ) { prev ->
                if (prev != null) {
                    AlbumArt(
                        artworkUri = prev.artworkUri,
                        seed = "${prev.title}-${prev.artist}",
                        shape = CircleShape,
                        iconSize = 24.dp,
                        crossfade = false,
                        modifier = Modifier
                            .size(104.dp)
                            .graphicsLayer {
                                val boost = if (swipeDragOffset > 0f) 0.25f * dragFrac else 0f
                                alpha = (0.66f + boost).coerceIn(0f, 1f)
                                val sc = 1f + boost * 0.45f
                                scaleX = sc
                                scaleY = sc
                            }
                            .clickable { haptics.click(); actions.onPrevious() }
                    )
                } else {
                    Spacer(modifier = Modifier.size(104.dp))
                }
            }

            AnimatedContent(
                targetState = nextSong,
                contentKey = { it?.id ?: -1L },
                transitionSpec = {
                    (fadeIn(tween(340)) + scaleIn(initialScale = 0.72f, animationSpec = tween(360, easing = carouselEase))) togetherWith
                        (fadeOut(tween(240)) + scaleOut(targetScale = 0.72f, animationSpec = tween(260)))
                },
                label = "sn_next_peek",
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .offset { IntOffset(42.dp.roundToPx() + (swipeDragOffset * 0.42f).roundToInt(), 0) }
            ) { next ->
                if (next != null) {
                    AlbumArt(
                        artworkUri = next.artworkUri,
                        seed = "${next.title}-${next.artist}",
                        shape = CircleShape,
                        iconSize = 24.dp,
                        crossfade = false,
                        modifier = Modifier
                            .size(104.dp)
                            .graphicsLayer {
                                val boost = if (swipeDragOffset < 0f) 0.25f * dragFrac else 0f
                                alpha = (0.66f + boost).coerceIn(0f, 1f)
                                val sc = 1f + boost * 0.45f
                                scaleX = sc
                                scaleY = sc
                            }
                            .clickable { haptics.click(); actions.onNext() }
                    )
                } else {
                    Spacer(modifier = Modifier.size(104.dp))
                }
            }

            val ringSize = minOf(maxWidth * 0.78f, maxHeight, 278.dp).coerceAtLeast(130.dp)
            val centerDiscSize = ringSize * 0.655f
            val currentDuration by rememberUpdatedState(duration)
            // Glass outer vinyl halo + interactive circular progress arc:
            // Slide along the arc ring to scrub smoothly, or tap anywhere on disc/ring to seek!
            Box(
                modifier = Modifier
                    .size(ringSize)
                    .pointerInput(song.id) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val cx = size.width * 0.5f
                            val cy = size.height * 0.5f
                            val outerR = minOf(size.width, size.height) * 0.49f
                            val dx0 = down.position.x - cx
                            val dy0 = down.position.y - cy
                            val distFromCenter = kotlin.math.hypot(dx0, dy0)
                            val isOnArcRing = distFromCenter >= outerR * 0.66f

                            if (isOnArcRing) {
                                down.consume()
                                val initialFrac = computeSupernovaArcFraction(dx0, dy0)
                                haptics.tick()
                                state.startSeek(initialFrac)
                                var latestFrac = initialFrac
                                var canceled = false
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull()
                                        ?: break
                                    if (!change.pressed) {
                                        latestFrac = computeSupernovaArcFraction(
                                            change.position.x - cx,
                                            change.position.y - cy
                                        )
                                        change.consume()
                                        break
                                    }
                                    if (change.isConsumed) {
                                        canceled = true
                                        break
                                    }
                                    latestFrac = computeSupernovaArcFraction(
                                        change.position.x - cx,
                                        change.position.y - cy
                                    )
                                    state.startSeek(latestFrac)
                                    change.consume()
                                }
                                if (canceled) {
                                    state.isSeeking = false
                                } else {
                                    haptics.tick()
                                    state.startSeek(latestFrac)
                                    state.finishSeek(currentDuration, actions.onSeekTo)
                                }
                            } else {
                                // Inner disc: allow tap-to-seek without intercepting horizontal swipe-to-skip!
                                var movedPastSlop = false
                                var upPosition = down.position
                                val touchSlop = viewConfiguration.touchSlop
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull()
                                        ?: break
                                    if (!change.pressed) {
                                        upPosition = change.position
                                        break
                                    }
                                    if ((change.position - down.position).getDistance() > touchSlop) {
                                        movedPastSlop = true
                                        break
                                    }
                                }
                                if (!movedPastSlop) {
                                    val frac = computeSupernovaArcFraction(upPosition.x - cx, upPosition.y - cy)
                                    haptics.tick()
                                    state.startSeek(frac)
                                    state.finishSeek(currentDuration, actions.onSeekTo)
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val outerR = size.minDimension * 0.49f
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.60f to Color.White.copy(alpha = 0.04f),
                            0.84f to Color.White.copy(alpha = 0.14f),
                            1.00f to Color.White.copy(alpha = 0.22f)
                        ),
                        radius = outerR
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.34f),
                        radius = outerR,
                        style = Stroke(width = 1.4.dp.toPx())
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.16f),
                        radius = outerR * 0.80f,
                        style = Stroke(width = 1.dp.toPx())
                    )

                    val arcInset = outerR * 0.11f
                    val arcR = outerR - arcInset
                    val arcSize = arcR * 2f
                    val arcTopLeft = Offset(center.x - arcR, center.y - arcR)
                    val sweep = (324f * progress).coerceIn(0f, 324f)

                    // Subtle full background track arc so the seekable range is always clear
                    drawArc(
                        color = Color.White.copy(alpha = 0.18f),
                        startAngle = 108f,
                        sweepAngle = 324f,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = Size(arcSize, arcSize),
                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                    )
                    // Soft glow behind active progress arc
                    if (sweep > 0.5f) {
                        drawArc(
                            color = arcColor.copy(alpha = 0.34f),
                            startAngle = 108f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = Size(arcSize, arcSize),
                            style = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    // Crisp luminous active arc
                    drawArc(
                        color = arcColor,
                        startAngle = 108f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = Size(arcSize, arcSize),
                        style = Stroke(width = 4.2.dp.toPx(), cap = StrokeCap.Round)
                    )
                    // Glowing orb handle at the tip of the active arc
                    val tipRad = Math.toRadians((108f + sweep).toDouble())
                    val tip = Offset(
                        x = center.x + (arcR * cos(tipRad)).toFloat(),
                        y = center.y + (arcR * sin(tipRad)).toFloat()
                    )
                    drawCircle(color = arcColor.copy(alpha = 0.45f), radius = 9.dp.toPx(), center = tip)
                    drawCircle(color = Color.White, radius = 4.5.dp.toPx(), center = tip)
                }

                // Smooth sliding + fading + scaling Supernova center disc transition
                // Clip each individual disc (NOT the outer AnimatedContent!) so crossing discs
                // never get sliced in half inside the center circle.
                AnimatedContent(
                    targetState = song,
                    contentKey = { it.id },
                    transitionSpec = {
                        val dir = if (playbackState.transitionDirection >= 0) 1 else -1
                        val enter = slideInHorizontally(tween(720, easing = carouselEase)) { (dir * it * 0.90f).roundToInt() } +
                            fadeIn(tween(640, easing = carouselEase)) +
                            scaleIn(initialScale = 0.80f, animationSpec = tween(720, easing = carouselEase))
                        val exit = slideOutHorizontally(tween(650, easing = carouselEase)) { (-dir * it * 0.90f).roundToInt() } +
                            fadeOut(tween(520, easing = carouselEase)) +
                            scaleOut(targetScale = 0.80f, animationSpec = tween(650, easing = carouselEase))
                        (enter togetherWith exit) using SizeTransform(clip = false)
                    },
                    label = "sn_disc_carousel",
                    modifier = Modifier
                        .size(centerDiscSize)
                        .playerSharedBounds("player_art_${song.id}")
                        .graphicsLayer {
                            translationX = swipeDragOffset * 0.78f
                            val sc = 1f - 0.14f * dragFrac
                            scaleX = sc
                            scaleY = sc
                            alpha = 1f - 0.30f * dragFrac
                        }
                ) { current ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .rotate(if (current.id == song.id) discAngle else 0f)
                    ) {
                        AlbumArt(
                            artworkUri = current.artworkUri,
                            seed = "${current.title}-${current.artist}",
                            shape = CircleShape,
                            iconSize = 48.dp,
                            crossfade = false,
                            modifier = Modifier.fillMaxSize()
                        )
                        AnimatedArtworkOverlay(
                            artist = current.artist,
                            title = current.title,
                            album = current.album,
                            enabled = settings.anyMotionArtworkEnabled && current.id == song.id,
                            useAppleMusic = settings.animatedArtworkEnabled,
                            durationMs = current.durationMs,
                            isPlaying = playbackState.isPlaying
                        )
                    }
                }

                // Bottom-centered remaining time pill inside the arc gap
                Text(
                    text = FormatUtils.formatDuration(
                        if (state.showRemainingTime) (duration - displayPosMs).coerceAtLeast(0L) else displayPosMs
                    ),
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 18.dp)
                        .clickable { state.showRemainingTime = !state.showRemainingTime }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Sound quality label directly under the circular showcase
        AudioQualityBadge(
            quality = song.qualityInfo,
            isUpgrading = playbackState.isUpgradingQuality,
            contentColorOverride = Color.White.copy(alpha = 0.85f),
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(Color.White.copy(alpha = 0.10f))
                .onGloballyPositioned { state.qualityAnchorInRoot = it.boundsInRoot().center }
                .clickable { state.showQualitySheet = true }
                .padding(horizontal = 12.dp, vertical = 4.dp)
        )

        Spacer(modifier = Modifier.weight(1f))

        // Minimal transport row
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Shuffle,
                contentDescription = "Shuffle",
                tint = if (playbackState.shuffleEnabled) arcColor else Color.White.copy(alpha = 0.65f),
                modifier = Modifier.size(23.dp).pressableScale(0.84f).clickable { haptics.tick(); actions.onToggleShuffle() }
            )
            AnimatedSkipButton(
                isNext = false,
                icon = Icons.Rounded.SkipPrevious,
                contentDescription = "Previous",
                tint = Color.White,
                iconSize = 36.dp,
                onClick = { haptics.click(); actions.onPrevious() },
                modifier = Modifier.size(48.dp).clip(CircleShape)
            )
            AnimatedPlayPauseButton(
                isPlaying = playbackState.isPlaying,
                tint = Color.White,
                size = 56.dp,
                haloColor = Color.White,
                onClick = { haptics.click(); actions.onPlayPause() },
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
            )
            AnimatedSkipButton(
                isNext = true,
                icon = Icons.Rounded.SkipNext,
                contentDescription = "Next",
                tint = Color.White,
                iconSize = 36.dp,
                onClick = { haptics.click(); actions.onNext() },
                modifier = Modifier.size(48.dp).clip(CircleShape)
            )
            val repIcon = if (playbackState.repeatMode == RepeatModeState.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat
            Icon(
                imageVector = repIcon,
                contentDescription = "Repeat",
                tint = if (playbackState.repeatMode != RepeatModeState.OFF) arcColor else Color.White.copy(alpha = 0.65f),
                modifier = Modifier.size(23.dp).pressableScale(0.84f).clickable { haptics.tick(); actions.onCycleRepeat() }
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        AnchoredBottomUtilityRow(
            hasLyrics = lyrics.hasLyrics,
            sleepActive = playbackState.sleepTimer.isActive,
            iconTint = Color.White,
            mutedTint = Color.White.copy(alpha = 0.52f),
            state = state,
            onShowLyrics = { haptics.tick(); state.showLyrics = true },
            onShowSleep = { haptics.tick(); state.showSleepTimer = true },
            onShowQueue = { haptics.tick(); state.showQueueSheet = true },
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp)
        )
    }
}

// â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•
//  3. FLAT PLAYER (matching `flat` screenshot)
//     Crisp matte canvas, vinyl record flanked by live gentle sine wave,
//     italic serif title, and rotating scalloped/squiggly Play/Pause button!
// â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•

@Composable
internal fun FlatPlayerLayout(
    song: Song,
    playbackState: PlaybackUiState,
    smoothPositionMs: Long,
    lyrics: LyricsData,
    settings: PlayerSettings,
    actions: PlayerActions,
    state: FullPlayerUiState
) {
    val haptics = rememberNivakHaptics()
    val tokens = NivakThemeTokens.colors
    val isDark = tokens.isDark
    val bg = if (isDark) Color(0xFF141518) else Color(0xFFF6F6F8)
    val inkPrimary = if (isDark) Color(0xFFF2F2F5) else Color(0xFF191B20)
    val inkMuted = inkPrimary.copy(alpha = 0.45f)
    val playBg = if (isDark) Color(0xFFF2F2F5) else Color(0xFF191B20)
    val playFg = if (isDark) Color(0xFF141518) else Color.White

    val discAngle = rememberPlayableRotation(playbackState.isPlaying, degreesPerSecond = 28f)
    val squiggleAngle = rememberPlayableRotation(playbackState.isPlaying, degreesPerSecond = 34f)
    val wavePhase = rememberPlayablePhase(playbackState.isPlaying, speed = 3.2f)
    val duration = playbackState.durationMs.coerceAtLeast(1L)
    val progress = if (state.isSeeking) state.seekSliderValue else (smoothPositionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    val displayPosMs = if (state.isSeeking) (state.seekSliderValue * duration).toLong() else smoothPositionMs

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .stableStatusBarsPadding()
            .navigationBarsPadding()
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Minimize",
                tint = inkPrimary,
                modifier = Modifier
                    .size(28.dp)
                    .pressableScale(0.86f)
                    .clickable { actions.onMinimize() }
            )
            Text(
                text = "NOW PLAYING",
                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.6.sp, fontWeight = FontWeight.Bold),
                color = inkMuted
            )
            Icon(
                imageVector = Icons.Rounded.MoreHoriz,
                contentDescription = "Options",
                tint = inkPrimary,
                modifier = Modifier
                    .size(26.dp)
                    .onGloballyPositioned { state.menuAnchorInRoot = it.boundsInRoot().center }
                    .pressableScale(0.86f)
                    .clickable { state.menuExpanded = true }
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        val wavePath = remember { Path() }
        // Full-width subtle animated wave passing seamlessly behind the spinning vinyl record
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth().weight(1.4f, fill = false).height(236.dp),
            contentAlignment = Alignment.Center
        ) {
            val flatDiscSize = minOf(maxWidth * 0.62f, maxHeight * 0.90f, 214.dp).coerceAtLeast(110.dp)
            Canvas(modifier = Modifier.fillMaxWidth().height(72.dp)) {
                wavePath.rewind()
                val midY = size.height * 0.5f
                val amp = if (playbackState.isPlaying) 14.dp.toPx() else 2.5.dp.toPx()
                val steps = 80
                for (i in 0..steps) {
                    val x = size.width * (i.toFloat() / steps)
                    val envelope = sin(PI * (i.toFloat() / steps)).toFloat()
                    val y = midY + sin((i * 0.42f) + wavePhase) * amp * (0.45f + 0.55f * (1f - abs(envelope - 0.5f)))
                    if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
                }
                drawPath(
                    path = wavePath,
                    color = inkPrimary.copy(alpha = 0.72f),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            Box(
                modifier = Modifier
                    .size(flatDiscSize)
                    .shadow(18.dp, CircleShape, spotColor = Color.Black.copy(alpha = 0.28f))
                    .clip(CircleShape)
                    .background(Color(0xFF0E0E11))
                    .rotate(discAngle),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    for (r in 52..100 step 9) {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.06f),
                            radius = size.minDimension * (r / 214f),
                            style = Stroke(width = 0.8.dp.toPx())
                        )
                    }
                    drawCircle(
                        brush = Brush.sweepGradient(
                            listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.16f),
                                Color.Transparent,
                                Color.White.copy(alpha = 0.10f),
                                Color.Transparent
                            )
                        )
                    )
                }

                TransitioningArtworkStage(
                    song = song,
                    transition = settings.musicChangeTransition,
                    direction = playbackState.transitionDirection,
                    transitionNonce = playbackState.transitionNonce,
                    shape = CircleShape,
                    accentColor = tokens.accent,
                    cornerRadius = 46.dp,
                    modifier = Modifier
                        .size(92.dp)
                        .playerSharedBounds("player_art_${song.id}")
                ) { current ->
                    Box(modifier = Modifier.fillMaxSize()) {
                        AlbumArt(
                            artworkUri = current.artworkUri,
                            seed = "${current.title}-${current.artist}",
                            shape = CircleShape,
                            iconSize = 26.dp,
                            crossfade = false,
                            modifier = Modifier.fillMaxSize()
                        )
                        AnimatedArtworkOverlay(
                            artist = current.artist,
                            title = current.title,
                            album = current.album,
                            enabled = settings.anyMotionArtworkEnabled && current.id == song.id,
                            useAppleMusic = settings.animatedArtworkEnabled,
                            durationMs = current.durationMs,
                            isPlaying = playbackState.isPlaying
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Sound quality label directly under the vinyl thumbnail
        AudioQualityBadge(
            quality = song.qualityInfo,
            isUpgrading = playbackState.isUpgradingQuality,
            contentColorOverride = inkPrimary.copy(alpha = 0.72f),
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .onGloballyPositioned { state.qualityAnchorInRoot = it.boundsInRoot().center }
                .clickable { state.showQualitySheet = true }
                .padding(horizontal = 8.dp, vertical = 2.dp)
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Centered italic serif title + subtle artist name
        AnimatedContent(
            targetState = song,
            contentKey = { it.id },
            transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(180)) },
            label = "flat_meta",
            modifier = Modifier.padding(horizontal = 28.dp)
        ) { current ->
            val titleSharedMod = if (current.id == song.id) Modifier.playerSharedBounds("player_title_${current.id}") else Modifier
            val artistSharedMod = if (current.id == song.id) Modifier.playerSharedBounds("player_artist_${current.id}") else Modifier
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = current.title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = FontFamily.Serif,
                        fontStyle = FontStyle.Italic,
                        fontWeight = FontWeight.Bold
                    ),
                    color = inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = titleSharedMod.basicMarquee()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = current.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = artistSharedMod.clickable {
                        actions.onMinimize()
                        actions.onGoToArtist(current.artist)
                    }
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // Clean thin flat progress bar with circular thumb
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp)) {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                com.nivak.player.ui.components.BestPartPill(
                    songId = song.id,
                    bestPartPositionMs = playbackState.bestPartPositionMs,
                    smoothPositionMs = smoothPositionMs,
                    isAutoMixing = playbackState.isAutoMixing,
                    onSeekTo = actions.onSeekTo,
                    isLightBackdrop = !isDark
                )
            }
            PlayerProgressBarSwitch(
                songId = song.id,
                style = settings.progressBarStyle,
                progress = progress,
                isPlaying = playbackState.isPlaying,
                activeColor = inkPrimary,
                inactiveColor = inkPrimary.copy(alpha = 0.16f),
                thumbColor = inkPrimary,
                autoMixWindowFraction = computeAutoMixWindowFraction(
                    durationMs = duration,
                    isAutoMixing = playbackState.isAutoMixing,
                    autoMixEnabled = settings.autoMixEnabled,
                    crossfadeSeconds = settings.dspSettings?.crossfadeSeconds ?: 6,
                    repeatOne = playbackState.repeatMode == RepeatModeState.ONE
                ),
                isAutoMixing = playbackState.isAutoMixing,
                onSeekChange = state::startSeek,
                onSeekFinish = { state.finishSeek(duration, actions.onSeekTo) }
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = FormatUtils.formatDuration(displayPosMs),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.SemiBold),
                    color = inkPrimary
                )
                Text(
                    text = if (state.showRemainingTime) "-${FormatUtils.formatDuration((duration - displayPosMs).coerceAtLeast(0L))}"
                    else FormatUtils.formatDuration(duration),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = inkMuted,
                    modifier = Modifier.clickable { state.showRemainingTime = !state.showRemainingTime }
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Transport row with ROTATING squiggly/scalloped Play/Pause button!
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Shuffle,
                contentDescription = "Shuffle",
                tint = if (playbackState.shuffleEnabled) inkPrimary else inkMuted,
                modifier = Modifier.size(22.dp).pressableScale(0.84f).clickable { haptics.tick(); actions.onToggleShuffle() }
            )
            AnimatedSkipButton(
                isNext = false,
                icon = Icons.Rounded.SkipPrevious,
                contentDescription = "Previous",
                tint = inkPrimary,
                iconSize = 34.dp,
                onClick = { haptics.click(); actions.onPrevious() },
                modifier = Modifier.size(46.dp).clip(CircleShape)
            )
            ScallopedPlayPauseButton(
                isPlaying = playbackState.isPlaying,
                rotationDeg = squiggleAngle,
                containerColor = playBg,
                glyphColor = playFg,
                onClick = { haptics.click(); actions.onPlayPause() }
            )
            AnimatedSkipButton(
                isNext = true,
                icon = Icons.Rounded.SkipNext,
                contentDescription = "Next",
                tint = inkPrimary,
                iconSize = 34.dp,
                onClick = { haptics.click(); actions.onNext() },
                modifier = Modifier.size(46.dp).clip(CircleShape)
            )
            val repIcon = if (playbackState.repeatMode == RepeatModeState.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat
            Icon(
                imageVector = repIcon,
                contentDescription = "Repeat",
                tint = if (playbackState.repeatMode != RepeatModeState.OFF) inkPrimary else inkMuted,
                modifier = Modifier.size(22.dp).pressableScale(0.84f).clickable { haptics.tick(); actions.onCycleRepeat() }
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        AnchoredBottomUtilityRow(
            hasLyrics = lyrics.hasLyrics,
            sleepActive = playbackState.sleepTimer.isActive,
            iconTint = inkPrimary,
            mutedTint = inkMuted,
            state = state,
            onShowLyrics = { haptics.tick(); state.showLyrics = true },
            onShowSleep = { haptics.tick(); state.showSleepTimer = true },
            onShowQueue = { haptics.tick(); state.showQueueSheet = true },
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun ScallopedPlayPauseButton(
    isPlaying: Boolean,
    rotationDeg: Float,
    containerColor: Color,
    glyphColor: Color,
    onClick: () -> Unit
) {
    val scallopPath = remember { Path() }
    Box(
        modifier = Modifier
            .size(84.dp)
            .pressableScale(pressedScale = 0.88f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .rotate(rotationDeg)
        ) {
            scallopPath.rewind()
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val baseR = size.minDimension * 0.42f
            val amp = size.minDimension * 0.055f
            val lobes = 10
            val steps = 120
            for (i in 0..steps) {
                val theta = (2.0 * PI * i) / steps
                val r = baseR + amp * sin(theta * lobes).toFloat()
                val x = cx + r * cos(theta).toFloat()
                val y = cy + r * sin(theta).toFloat()
                if (i == 0) scallopPath.moveTo(x, y) else scallopPath.lineTo(x, y)
            }
            scallopPath.close()
            drawPath(path = scallopPath, color = containerColor)
        }
        AnimatedPlayPauseGlyph(isPlaying = isPlaying, tint = glyphColor, size = 34.dp)
    }
}

// â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•
//  4. HEADS UP PLAYER (matching `heads up` screenshot)
//     Oversized top semicircular CD arch with translucent spindle hole,
//     centered artist/album metadata, symmetrical dotted vertical waveform!
// â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•

@Composable
internal fun HeadsUpPlayerLayout(
    song: Song,
    playbackState: PlaybackUiState,
    smoothPositionMs: Long,
    lyrics: LyricsData,
    settings: PlayerSettings,
    actions: PlayerActions,
    state: FullPlayerUiState
) {
    val haptics = rememberNivakHaptics()
    val tokens = NivakThemeTokens.colors
    val isDark = tokens.isDark
    val deckBg = if (isDark) Color(0xFF23262C) else Color(0xFFECEEF2)
    val inkPrimary = if (isDark) Color.White else Color(0xFF14161B)
    val inkMuted = inkPrimary.copy(alpha = 0.56f)
    val cdAngle = rememberPlayableRotation(playbackState.isPlaying, degreesPerSecond = 20f)
    val duration = playbackState.durationMs.coerceAtLeast(1L)
    val progress = if (state.isSeeking) state.seekSliderValue else (smoothPositionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    val displayPosMs = if (state.isSeeking) (state.seekSliderValue * duration).toLong() else smoothPositionMs

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(deckBg)
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Oversized top semicircular CD artwork sweeping cleanly across the upper screen
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth().weight(0.95f),
            contentAlignment = Alignment.TopCenter
        ) {
            val archSize = maxWidth * 1.18f
            val visibleH = maxHeight
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { clip = true },
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(
                    modifier = Modifier
                        .size(archSize)
                        .align(Alignment.BottomCenter)
                        .playerSharedBounds("player_art_${song.id}")
                        .clip(CircleShape)
                        .rotate(cdAngle),
                    contentAlignment = Alignment.Center
                ) {
                    TransitioningArtworkStage(
                        song = song,
                        transition = settings.musicChangeTransition,
                        direction = playbackState.transitionDirection,
                        transitionNonce = playbackState.transitionNonce,
                        shape = CircleShape,
                        accentColor = tokens.accent,
                        cornerRadius = archSize * 0.5f,
                        modifier = Modifier.fillMaxSize()
                    ) { current ->
                        Box(modifier = Modifier.fillMaxSize()) {
                            AlbumArt(
                                artworkUri = current.artworkUri,
                                seed = "${current.title}-${current.artist}",
                                shape = CircleShape,
                                iconSize = 84.dp,
                                crossfade = false,
                                modifier = Modifier.fillMaxSize()
                            )
                            AnimatedArtworkOverlay(
                                artist = current.artist,
                                title = current.title,
                                album = current.album,
                                enabled = settings.anyMotionArtworkEnabled && current.id == song.id,
                                useAppleMusic = settings.animatedArtworkEnabled,
                                durationMs = current.durationMs,
                                isPlaying = playbackState.isPlaying
                            )
                        }
                    }
                }

                // Translucent spindle ring + center cutout hole matching `heads up` CD style
                val ringY = (visibleH * 0.34f)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = ringY)
                        .size(134.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.24f))
                        .border(1.5.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(deckBg)
                    )
                }

                // Floating top bar overlay controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .stableStatusBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.34f))
                            .pressableScale(0.88f)
                            .clickable { actions.onMinimize() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Minimize", tint = Color.White, modifier = Modifier.size(24.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .onGloballyPositioned { state.menuAnchorInRoot = it.boundsInRoot().center }
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.34f))
                            .pressableScale(0.88f)
                            .clickable { state.menuExpanded = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.MoreHoriz, contentDescription = "Options", tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 22.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // Sound quality label directly under the CD arch thumbnail
                AudioQualityBadge(
                    quality = song.qualityInfo,
                    isUpgrading = playbackState.isUpgradingQuality,
                    contentColorOverride = inkPrimary.copy(alpha = 0.78f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(inkPrimary.copy(alpha = 0.08f))
                        .onGloballyPositioned { state.qualityAnchorInRoot = it.boundsInRoot().center }
                        .clickable { state.showQualitySheet = true }
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                AnimatedContent(
                    targetState = song,
                    contentKey = { it.id },
                    transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(180)) },
                    label = "headsup_meta"
                ) { current ->
                    val titleSharedMod = if (current.id == song.id) Modifier.playerSharedBounds("player_title_${current.id}") else Modifier
                    val artistSharedMod = if (current.id == song.id) Modifier.playerSharedBounds("player_artist_${current.id}") else Modifier
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = current.title,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = titleSharedMod.basicMarquee()
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("artist", style = MaterialTheme.typography.labelMedium, color = inkMuted)
                            Text(
                                text = current.artist,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = artistSharedMod.clickable {
                                    actions.onMinimize()
                                    actions.onGoToArtist(current.artist)
                                }
                            )
                        }
                        if (current.album.isNotBlank()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("album", style = MaterialTheme.typography.labelMedium, color = inkMuted)
                                Text(
                                    text = current.album,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                    color = inkPrimary.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Symmetrical dotted vertical-stem waveform scrubber matching `heads up`
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    com.nivak.player.ui.components.BestPartPill(
                        songId = song.id,
                        bestPartPositionMs = playbackState.bestPartPositionMs,
                        smoothPositionMs = smoothPositionMs,
                        isAutoMixing = playbackState.isAutoMixing,
                        onSeekTo = actions.onSeekTo,
                        isLightBackdrop = !isDark
                    )
                }
                HeadsUpDottedWaveformScrubber(
                    songId = song.id,
                    progress = progress,
                    lineColor = inkPrimary,
                    onSeekChange = state::startSeek,
                    onSeekFinish = { state.finishSeek(duration, actions.onSeekTo) },
                    modifier = Modifier.fillMaxWidth().height(76.dp)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = FormatUtils.formatDuration(displayPosMs),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = inkMuted
                    )
                    Text(
                        text = if (state.showRemainingTime) "-${FormatUtils.formatDuration((duration - displayPosMs).coerceAtLeast(0L))}"
                        else FormatUtils.formatDuration(duration),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = inkMuted,
                        modifier = Modifier.clickable { state.showRemainingTime = !state.showRemainingTime }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedSkipButton(
                    isNext = false,
                    icon = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous",
                    tint = inkPrimary,
                    iconSize = 26.dp,
                    onClick = { haptics.click(); actions.onPrevious() },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(inkPrimary.copy(alpha = 0.08f))
                )
                AnimatedPlayPauseButton(
                    isPlaying = playbackState.isPlaying,
                    tint = inkPrimary,
                    size = 34.dp,
                    haloColor = inkPrimary,
                    containerColor = inkPrimary.copy(alpha = 0.14f),
                    onClick = { haptics.click(); actions.onPlayPause() },
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                )
                AnimatedSkipButton(
                    isNext = true,
                    icon = Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    tint = inkPrimary,
                    iconSize = 26.dp,
                    onClick = { haptics.click(); actions.onNext() },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(inkPrimary.copy(alpha = 0.08f))
                )
            }

            AnchoredBottomUtilityRow(
                hasLyrics = lyrics.hasLyrics,
                sleepActive = playbackState.sleepTimer.isActive,
                iconTint = inkPrimary,
                mutedTint = inkMuted,
                state = state,
                onShowLyrics = { haptics.tick(); state.showLyrics = true },
                onShowSleep = { haptics.tick(); state.showSleepTimer = true },
                onShowQueue = { haptics.tick(); state.showQueueSheet = true }
            )
        }
    }
}

@Composable
private fun OldSkoolSCurveTonearm(
    isPlaying: Boolean,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    // Classic turntable S-curve arm: smoothly rests ON the groove when playing (22°),
    // lifts & swings cleanly off the edge when paused (-6°).
    val armAngleDeg by animateFloatAsState(
        targetValue = if (isPlaying) 22f else -6f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 110f),
        label = "oldskool_tonearm_angle"
    )
    val armLift by animateFloatAsState(
        targetValue = if (isPlaying) 0f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 140f),
        label = "oldskool_tonearm_lift"
    )

    val shadowPath = remember { Path() }
    val armPath = remember { Path() }

    Canvas(modifier = modifier) {
        val pivot = Offset(size.width * 0.80f, size.height * 0.14f)
        val totalLen = size.height * 0.74f
        val rad = Math.toRadians(armAngleDeg.toDouble())
        val dir = Offset(-sin(rad).toFloat(), cos(rad).toFloat())
        val perp = Offset(dir.y, -dir.x)

        val rearEnd = pivot - dir * 18.dp.toPx()
        val p1 = pivot + dir * (totalLen * 0.34f) + perp * 6.dp.toPx()
        val p2 = pivot + dir * (totalLen * 0.68f) - perp * 16.dp.toPx()
        val endPt = pivot + dir * totalLen + perp * 6.dp.toPx()

        val shadowShift = Offset(5f + 6f * armLift, 7f + 8f * armLift)
        shadowPath.rewind()
        shadowPath.moveTo(rearEnd.x + shadowShift.x, rearEnd.y + shadowShift.y)
        shadowPath.cubicTo(
            p1.x + shadowShift.x, p1.y + shadowShift.y,
            p2.x + shadowShift.x, p2.y + shadowShift.y,
            endPt.x + shadowShift.x, endPt.y + shadowShift.y
        )
        drawPath(
            path = shadowPath,
            color = Color.Black.copy(alpha = (if (isDark) 0.45f else 0.24f) - 0.06f * armLift),
            style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
        )

        // S-curved brushed chrome arm tube
        armPath.rewind()
        armPath.moveTo(rearEnd.x, rearEnd.y)
        armPath.cubicTo(p1.x, p1.y, p2.x, p2.y, endPt.x, endPt.y)
        drawPath(
            path = armPath,
            brush = Brush.linearGradient(
                listOf(Color(0xFF7D828B), Color(0xFFF6F7FA), Color(0xFF696F78), Color(0xFFDCDEE3)),
                start = rearEnd,
                end = endPt
            ),
            style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round)
        )
        drawPath(
            path = armPath,
            color = Color.White.copy(alpha = 0.72f),
            style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round)
        )

        // Classic angled white/silver headshell + cartridge stylus
        val shellTip = endPt + dir * 24.dp.toPx() + perp * 12.dp.toPx()
        drawLine(
            color = Color.Black.copy(alpha = 0.25f),
            start = endPt + shadowShift * 0.6f,
            end = shellTip + shadowShift * 0.6f,
            strokeWidth = 15.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = if (isDark) Color(0xFFDDE0E6) else Color(0xFFF7F8FA),
            start = endPt,
            end = shellTip,
            strokeWidth = 14.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color(0xFFB5BBC4),
            start = endPt + perp * 6.dp.toPx(),
            end = shellTip + perp * 5.dp.toPx(),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Circular brushed aluminum gimbal pivot base
        drawCircle(
            color = Color.Black.copy(alpha = 0.20f),
            radius = 22.dp.toPx(),
            center = pivot + Offset(2f, 4f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0xFFF7F8FA), Color(0xFFD7DAE0), Color(0xFFAEB3BD)),
                center = pivot - Offset(5f, 5f),
                radius = 24.dp.toPx()
            ),
            radius = 21.dp.toPx(),
            center = pivot
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.8f),
            radius = 21.dp.toPx(),
            center = pivot,
            style = Stroke(width = 1.dp.toPx())
        )
        drawCircle(
            color = if (isDark) Color(0xFF2B2F37) else Color(0xFFECEEF2),
            radius = 8.dp.toPx(),
            center = pivot
        )
        drawCircle(
            color = Color(0xFF8C929C),
            radius = 3.dp.toPx(),
            center = pivot
        )
    }
}

@Composable
private fun HeadsUpDottedWaveformScrubber(
    songId: Long,
    progress: Float,
    lineColor: Color,
    onSeekChange: (Float) -> Unit,
    onSeekFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    val heights = remember(songId) {
        val rng = java.util.Random(songId * 31L + 7L)
        FloatArray(36) { 0.24f + rng.nextFloat() * 0.72f }
    }

    Canvas(
        modifier = modifier.scrubbableSeekGesture(
            onStart = onSeekChange,
            onMove = onSeekChange,
            onEnd = onSeekFinish,
            onCancel = onSeekFinish
        )
    ) {
        val w = size.width
        val h = size.height
        if (w <= 8f || h <= 8f) return@Canvas
        val midY = h * 0.5f
        val maxStem = h * 0.44f
        val step = w / (heights.size - 1).toFloat()

        // Fine center baseline
        drawLine(lineColor.copy(alpha = 0.20f), Offset(0f, midY), Offset(w, midY), strokeWidth = 1.dp.toPx())

        heights.forEachIndexed { idx, amp ->
            val x = idx * step
            val frac = idx.toFloat() / (heights.size - 1).toFloat()
            val played = frac <= progress
            val stemColor = lineColor.copy(alpha = if (played) 0.85f else 0.28f)
            val len = maxStem * amp
            drawLine(stemColor, Offset(x, midY - len), Offset(x, midY + len), strokeWidth = 1.dp.toPx())
            drawCircle(stemColor, radius = 2.dp.toPx(), center = Offset(x, midY - len))
            drawCircle(stemColor, radius = 2.dp.toPx(), center = Offset(x, midY + len))
        }

        // Vertical seek needle + small oval playhead marker
        val nx = (progress.coerceIn(0f, 1f) * w).coerceIn(4f, (w - 4f).coerceAtLeast(4f))
        drawLine(lineColor, Offset(nx, 2f), Offset(nx, h - 2f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
        drawRoundRect(
            color = lineColor,
            topLeft = Offset(nx - 6.dp.toPx(), midY - 4.dp.toPx()),
            size = Size(12.dp.toPx(), 8.dp.toPx()),
            cornerRadius = CornerRadius(99f, 99f)
        )
    }
}

// â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•
//  5. SUPER MINIMAL PLAYER (matching `super minimal` screenshot)
//     Stark AMOLED black (or crisp pure white), rounded square cover,
//     timestamps above minimal progress bar, crisp solid-ring Play/Pause circle.
// â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•

@Composable
internal fun SuperMinimalPlayerLayout(
    song: Song,
    playbackState: PlaybackUiState,
    smoothPositionMs: Long,
    lyrics: LyricsData,
    settings: PlayerSettings,
    actions: PlayerActions,
    state: FullPlayerUiState
) {
    val haptics = rememberNivakHaptics()
    val tokens = NivakThemeTokens.colors
    val isDark = tokens.isDark
    val bg = if (isDark) Color.Black else Color.White
    val inkPrimary = if (isDark) Color.White else Color.Black
    val inkMuted = inkPrimary.copy(alpha = 0.56f)
    val duration = playbackState.durationMs.coerceAtLeast(1L)
    val progress = if (state.isSeeking) state.seekSliderValue else (smoothPositionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    val displayPosMs = if (state.isSeeking) (state.seekSliderValue * duration).toLong() else smoothPositionMs

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .stableStatusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Minimize",
                tint = inkPrimary,
                modifier = Modifier.size(28.dp).pressableScale(0.86f).clickable { actions.onMinimize() }
            )
            Text(
                text = "Now Playing",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = inkPrimary
            )
            Icon(
                imageVector = Icons.Rounded.MoreHoriz,
                contentDescription = "Options",
                tint = inkPrimary,
                modifier = Modifier
                    .size(26.dp)
                    .onGloballyPositioned { state.menuAnchorInRoot = it.boundsInRoot().center }
                    .pressableScale(0.86f)
                    .clickable { state.menuExpanded = true }
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth().weight(1.4f, fill = false),
            contentAlignment = Alignment.Center
        ) {
            val artSize = minOf(maxWidth - 24.dp, maxHeight, 258.dp).coerceAtLeast(110.dp)
            TransitioningArtworkStage(
                song = song,
                transition = settings.musicChangeTransition,
                direction = playbackState.transitionDirection,
                transitionNonce = playbackState.transitionNonce,
                shape = RoundedCornerShape(22.dp),
                accentColor = tokens.accent,
                cornerRadius = 22.dp,
                modifier = Modifier
                    .size(artSize)
                    .playerSharedBounds("player_art_${song.id}")
            ) { current ->
            Box(modifier = Modifier.fillMaxSize()) {
                AlbumArt(
                    artworkUri = current.artworkUri,
                    seed = "${current.title}-${current.artist}",
                    shape = RoundedCornerShape(22.dp),
                    iconSize = 68.dp,
                    crossfade = false,
                    modifier = Modifier.fillMaxSize()
                )
                AnimatedArtworkOverlay(
                    artist = current.artist,
                    title = current.title,
                    album = current.album,
                    enabled = settings.anyMotionArtworkEnabled && current.id == song.id,
                    useAppleMusic = settings.animatedArtworkEnabled,
                    durationMs = current.durationMs,
                    isPlaying = playbackState.isPlaying
                )
            }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Sound quality label directly under the square thumbnail
        AudioQualityBadge(
            quality = song.qualityInfo,
            isUpgrading = playbackState.isUpgradingQuality,
            contentColorOverride = inkPrimary.copy(alpha = 0.72f),
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .onGloballyPositioned { state.qualityAnchorInRoot = it.boundsInRoot().center }
                .clickable { state.showQualitySheet = true }
                .padding(horizontal = 8.dp, vertical = 2.dp)
        )

        Spacer(modifier = Modifier.height(18.dp))

        AnimatedContent(
            targetState = song,
            contentKey = { it.id },
            transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(180)) },
            label = "smin_meta"
        ) { current ->
            val titleSharedMod = if (current.id == song.id) Modifier.playerSharedBounds("player_title_${current.id}") else Modifier
            val artistSharedMod = if (current.id == song.id) Modifier.playerSharedBounds("player_artist_${current.id}") else Modifier
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = current.title,
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = titleSharedMod.basicMarquee()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = current.artist,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal),
                    color = inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = artistSharedMod.clickable {
                        actions.onMinimize()
                        actions.onGoToArtist(current.artist)
                    }
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Column(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = FormatUtils.formatDuration(displayPosMs),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = inkPrimary
                )
                Text(
                    text = if (state.showRemainingTime) "-${FormatUtils.formatDuration((duration - displayPosMs).coerceAtLeast(0L))}"
                    else FormatUtils.formatDuration(duration),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = inkMuted,
                    modifier = Modifier.clickable { state.showRemainingTime = !state.showRemainingTime }
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                com.nivak.player.ui.components.BestPartPill(
                    songId = song.id,
                    bestPartPositionMs = playbackState.bestPartPositionMs,
                    smoothPositionMs = smoothPositionMs,
                    isAutoMixing = playbackState.isAutoMixing,
                    onSeekTo = actions.onSeekTo,
                    isLightBackdrop = true
                )
            }
            PlayerProgressBarSwitch(
                songId = song.id,
                style = settings.progressBarStyle,
                progress = progress,
                isPlaying = playbackState.isPlaying,
                activeColor = inkPrimary,
                inactiveColor = inkPrimary.copy(alpha = 0.22f),
                thumbColor = inkPrimary,
                autoMixWindowFraction = computeAutoMixWindowFraction(
                    durationMs = duration,
                    isAutoMixing = playbackState.isAutoMixing,
                    autoMixEnabled = settings.autoMixEnabled,
                    crossfadeSeconds = settings.dspSettings?.crossfadeSeconds ?: 6,
                    repeatOne = playbackState.repeatMode == RepeatModeState.ONE
                ),
                isAutoMixing = playbackState.isAutoMixing,
                onSeekChange = state::startSeek,
                onSeekFinish = { state.finishSeek(duration, actions.onSeekTo) }
            )
        }

        Spacer(modifier = Modifier.height(22.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedSkipButton(
                isNext = false,
                icon = Icons.Rounded.SkipPrevious,
                contentDescription = "Previous",
                tint = inkPrimary,
                iconSize = 34.dp,
                onClick = { haptics.click(); actions.onPrevious() },
                modifier = Modifier.size(46.dp).clip(CircleShape)
            )
            AnimatedPlayPauseButton(
                isPlaying = playbackState.isPlaying,
                tint = bg,
                size = 32.dp,
                haloColor = inkPrimary,
                containerColor = inkPrimary,
                borderWidth = 4.dp,
                borderColor = inkPrimary.copy(alpha = 0.32f),
                onClick = { haptics.click(); actions.onPlayPause() },
                modifier = Modifier
                    .size(66.dp)
                    .clip(CircleShape)
            )
            AnimatedSkipButton(
                isNext = true,
                icon = Icons.Rounded.SkipNext,
                contentDescription = "Next",
                tint = inkPrimary,
                iconSize = 34.dp,
                onClick = { haptics.click(); actions.onNext() },
                modifier = Modifier.size(46.dp).clip(CircleShape)
            )
        }

        Spacer(modifier = Modifier.height(22.dp))

        AnchoredBottomUtilityRow(
            hasLyrics = lyrics.hasLyrics,
            sleepActive = playbackState.sleepTimer.isActive,
            iconTint = inkPrimary,
            mutedTint = inkMuted,
            state = state,
            onShowLyrics = { haptics.tick(); state.showLyrics = true },
            onShowSleep = { haptics.tick(); state.showSleepTimer = true },
            onShowQueue = { haptics.tick(); state.showQueueSheet = true }
        )
    }
}

// â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•
//  6. CASSETTE PLAYER (matching MiniDisc / CD cassette shell reference image)
//     Translucent frosty acrylic shell with holographic rainbow CD rotating inside,
//     4 corner screw dimples, and black sliding shutter window framing album art!
// â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•

@Composable
internal fun CassettePlayerLayout(
    song: Song,
    playbackState: PlaybackUiState,
    smoothPositionMs: Long,
    lyrics: LyricsData,
    settings: PlayerSettings,
    actions: PlayerActions,
    state: FullPlayerUiState
) {
    val haptics = rememberNivakHaptics()
    val tokens = NivakThemeTokens.colors
    val isDark = tokens.isDark
    val bg = if (isDark) Color(0xFF101319) else Color(0xFFF3F6FB)
    val inkPrimary = if (isDark) Color(0xFFF2F5FA) else Color(0xFF2B313C)
    val inkMuted = inkPrimary.copy(alpha = 0.50f)
    val discAngle = rememberPlayableRotation(playbackState.isPlaying, degreesPerSecond = 32f)
    val duration = playbackState.durationMs.coerceAtLeast(1L)
    val progress = if (state.isSeeking) state.seekSliderValue else (smoothPositionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    val displayPosMs = if (state.isSeeking) (state.seekSliderValue * duration).toLong() else smoothPositionMs

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .stableStatusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Minimal header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Minimize",
                tint = inkPrimary,
                modifier = Modifier.size(28.dp).pressableScale(0.86f).clickable { actions.onMinimize() }
            )
            Icon(
                imageVector = Icons.Rounded.MoreHoriz,
                contentDescription = "Options",
                tint = inkPrimary,
                modifier = Modifier
                    .size(26.dp)
                    .onGloballyPositioned { state.menuAnchorInRoot = it.boundsInRoot().center }
                    .pressableScale(0.86f)
                    .clickable { state.menuExpanded = true }
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        // Rich full-width frosted MiniDisc / CD cassette shell matching the reference photo
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth().weight(1.4f, fill = false),
            contentAlignment = Alignment.Center
        ) {
            val shellSize = minOf(maxWidth - 4.dp, maxHeight - 16.dp, 344.dp).coerceAtLeast(130.dp)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(shellSize)
                        .shadow(
                            elevation = if (isDark) 28.dp else 22.dp,
                            shape = RoundedCornerShape(22.dp),
                            spotColor = Color(0xFF7D9AD4).copy(alpha = if (isDark) 0.34f else 0.52f)
                        )
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.linearGradient(
                                if (isDark) listOf(Color(0xFF2E3645), Color(0xFF1D222D), Color(0xFF262D3A))
                                else listOf(Color(0xFFFFFFFF), Color(0xFFE7EEF9), Color(0xFFF6F9FE))
                            )
                        )
                        .border(
                            width = 1.6.dp,
                            color = if (isDark) Color.White.copy(alpha = 0.24f) else Color.White,
                            shape = RoundedCornerShape(22.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    // Rotating vivid holographic iridescent CD disc inside the clear acrylic casing
                    Canvas(
                        modifier = Modifier
                            .size(shellSize * 0.89f)
                            .rotate(discAngle)
                    ) {
                        val r = size.minDimension * 0.5f
                        drawCircle(
                            brush = Brush.sweepGradient(
                                listOf(
                                    Color(0xFFEBF1FA),
                                    Color(0xFF81B6FF),
                                    Color(0xFFC4A7FF),
                                    Color(0xFFFFC1DF),
                                    Color(0xFFF9FBFF),
                                    Color(0xFF88D4FF),
                                    Color(0xFFD5BEFF),
                                    Color(0xFFEBF1FA)
                                )
                            ),
                            radius = r
                        )
                        // Fine concentric laser track grooves across the holographic surface
                        for (pct in 42..94 step 6) {
                            drawCircle(
                                color = Color.White.copy(alpha = 0.16f),
                                radius = r * (pct / 100f),
                                style = Stroke(width = 0.8.dp.toPx())
                            )
                        }
                        drawCircle(
                            brush = Brush.radialGradient(
                                0.0f to Color.Transparent,
                                0.68f to Color.White.copy(alpha = 0.16f),
                                1.0f to Color(0xFF6B85B3).copy(alpha = 0.28f)
                            ),
                            radius = r
                        )
                        // Dark clamping hub + multi-ring brushed silver center
                        drawCircle(color = Color(0xFF1A1D24), radius = r * 0.34f)
                        drawCircle(color = Color(0xFF282D38), radius = r * 0.29f, style = Stroke(width = 2.dp.toPx()))
                        drawCircle(color = Color(0xFFD6DCE6), radius = r * 0.24f)
                        drawCircle(color = Color(0xFF9AA2B2), radius = r * 0.20f, style = Stroke(width = 1.6.dp.toPx()))
                        drawCircle(color = Color(0xFFF2F5FA), radius = r * 0.14f)
                        drawCircle(color = Color(0xFF1A1D24), radius = r * 0.055f)
                    }

                    // Molded acrylic shell details: screw dimples, alignment rings, bevel detents, glass sheen
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val inset = 16.dp.toPx()
                        val screwR = 4.6.dp.toPx()
                        // Upper-left & right-side molded circular alignment recesses
                        drawCircle(
                            color = (if (isDark) Color.White else Color(0xFF6D82A8)).copy(alpha = 0.16f),
                            radius = 18.dp.toPx(),
                            center = Offset(size.width * 0.11f, size.height * 0.12f),
                            style = Stroke(width = 1.4.dp.toPx())
                        )
                        drawCircle(
                            color = (if (isDark) Color.White else Color(0xFF6D82A8)).copy(alpha = 0.16f),
                            radius = 16.dp.toPx(),
                            center = Offset(size.width * 0.89f, size.height * 0.12f),
                            style = Stroke(width = 1.4.dp.toPx())
                        )
                        drawCircle(
                            color = (if (isDark) Color.White else Color(0xFF6D82A8)).copy(alpha = 0.14f),
                            radius = 15.dp.toPx(),
                            center = Offset(size.width * 0.89f, size.height * 0.85f),
                            style = Stroke(width = 1.4.dp.toPx())
                        )
                        // Subtle translucent acrylic shutter track border on left half
                        drawRoundRect(
                            color = Color.White.copy(alpha = if (isDark) 0.12f else 0.56f),
                            topLeft = Offset(0f, 0f),
                            size = Size(size.width * 0.48f, size.height),
                            cornerRadius = CornerRadius(22.dp.toPx(), 22.dp.toPx()),
                            style = Stroke(width = 1.2.dp.toPx())
                        )
                        // 4 corner metallic screws
                        listOf(
                            Offset(inset, inset),
                            Offset(size.width - inset, inset),
                            Offset(inset, size.height - inset),
                            Offset(size.width - inset, size.height - inset)
                        ).forEach { pt ->
                            drawCircle(Color.Black.copy(alpha = if (isDark) 0.44f else 0.18f), radius = screwR + 2.5f, center = pt)
                            drawCircle(Color(0xFFC1C9D6), radius = screwR, center = pt)
                            drawCircle(Color.Black.copy(alpha = 0.34f), radius = 1.8.dp.toPx(), center = pt)
                        }
                        // Dual diagonal glossy glass reflections
                        drawLine(
                            color = Color.White.copy(alpha = if (isDark) 0.08f else 0.48f),
                            start = Offset(0f, size.height * 0.25f),
                            end = Offset(size.width * 0.58f, 0f),
                            strokeWidth = 22.dp.toPx()
                        )
                        drawLine(
                            color = Color.White.copy(alpha = if (isDark) 0.05f else 0.28f),
                            start = Offset(size.width * 0.52f, size.height),
                            end = Offset(size.width, size.height * 0.64f),
                            strokeWidth = 14.dp.toPx()
                        )
                    }

                    // Prominent left-side black sliding shutter window framing the song's album art
                    Row(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 6.dp)
                            .height(112.dp)
                            .shadow(12.dp, RoundedCornerShape(12.dp))
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF14161B))
                            .border(1.2.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(12.dp))
                            .padding(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(18.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(7.dp))
                                .background(
                                    Brush.verticalGradient(listOf(Color(0xFF3E4452), Color(0xFF232730)))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "MD",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.sp, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp),
                                color = Color.White.copy(alpha = 0.80f)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        TransitioningArtworkStage(
                            song = song,
                            transition = settings.musicChangeTransition,
                            direction = playbackState.transitionDirection,
                            transitionNonce = playbackState.transitionNonce,
                            shape = RoundedCornerShape(8.dp),
                            accentColor = tokens.accent,
                            cornerRadius = 8.dp,
                            modifier = Modifier
                                .size(96.dp)
                                .playerSharedBounds("player_art_${song.id}")
                        ) { current ->
                            Box(modifier = Modifier.fillMaxSize()) {
                                AlbumArt(
                                    artworkUri = current.artworkUri,
                                    seed = "${current.title}-${current.artist}",
                                    shape = RoundedCornerShape(8.dp),
                                    iconSize = 28.dp,
                                    crossfade = false,
                                    modifier = Modifier.fillMaxSize()
                                )
                                AnimatedArtworkOverlay(
                                    artist = current.artist,
                                    title = current.title,
                                    album = current.album,
                                    enabled = settings.anyMotionArtworkEnabled && current.id == song.id,
                                    useAppleMusic = settings.animatedArtworkEnabled,
                                    durationMs = current.durationMs,
                                    isPlaying = playbackState.isPlaying
                                )
                            }
                        }
                    }
                }
                // Soft ambient reflection bar directly under the translucent shell
                Box(
                    modifier = Modifier
                        .width(shellSize * 0.86f)
                        .height(14.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    (if (isDark) Color(0xFF88A4DE) else Color(0xFF9EB4E0)).copy(alpha = if (isDark) 0.14f else 0.24f),
                                    Color.Transparent
                                )
                            )
                        )
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Sound quality label directly under the cassette shell
        AudioQualityBadge(
            quality = song.qualityInfo,
            isUpgrading = playbackState.isUpgradingQuality,
            contentColorOverride = inkPrimary.copy(alpha = 0.72f),
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(inkPrimary.copy(alpha = 0.06f))
                .onGloballyPositioned { state.qualityAnchorInRoot = it.boundsInRoot().center }
                .clickable { state.showQualitySheet = true }
                .padding(horizontal = 10.dp, vertical = 3.dp)
        )

        Spacer(modifier = Modifier.weight(1f))

        // Title / Artist + Heart / Lyrics icons matching the cassette layout
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedContent(
                targetState = song,
                contentKey = { it.id },
                transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(180)) },
                label = "cassette_meta",
                modifier = Modifier.weight(1f)
            ) { current ->
                val titleSharedMod = if (current.id == song.id) Modifier.playerSharedBounds("player_title_${current.id}") else Modifier
                val artistSharedMod = if (current.id == song.id) Modifier.playerSharedBounds("player_artist_${current.id}") else Modifier
                Column {
                    Text(
                        text = current.title,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = titleSharedMod.basicMarquee()
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = current.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = artistSharedMod.clickable {
                            actions.onMinimize()
                            actions.onGoToArtist(current.artist)
                        }
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            ListenTogetherIconBadgeButton(
                isInRoom = settings.isInListenTogetherRoom,
                hasUnreadTag = settings.hasListenTogetherUnreadTag,
                tint = inkPrimary.copy(alpha = 0.82f),
                accentTint = NivakThemeTokens.colors.accent,
                buttonSize = 30.dp,
                iconSize = 20.dp,
                onClick = {
                    haptics.click()
                    actions.onOpenListenTogether()
                }
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .pressableScale(0.84f)
                    .clickable {
                        haptics.click()
                        actions.onAddToPlaylist(song)
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Add to playlist",
                    tint = inkPrimary.copy(alpha = 0.82f),
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Icon(
                imageVector = if (song.isLiked) com.nivak.player.ui.components.NivakModernIcons.HeartFilled else com.nivak.player.ui.components.NivakModernIcons.HeartOutline,
                contentDescription = "Like",
                tint = if (song.isLiked) Color(0xFFFF4D6D) else inkPrimary.copy(alpha = 0.80f),
                modifier = Modifier.size(24.dp).pressableScale(0.84f).clickable { haptics.confirm(); actions.onToggleLike(song.id) }
            )
            Spacer(modifier = Modifier.width(14.dp))
            Icon(
                imageVector = com.nivak.player.ui.components.NivakModernIcons.Lyrics,
                contentDescription = "Lyrics",
                tint = if (lyrics.hasLyrics) inkPrimary else inkMuted,
                modifier = Modifier.size(23.dp).pressableScale(0.84f).clickable { haptics.tick(); state.showLyrics = true }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            com.nivak.player.ui.components.BestPartPill(
                songId = song.id,
                bestPartPositionMs = playbackState.bestPartPositionMs,
                smoothPositionMs = smoothPositionMs,
                isAutoMixing = playbackState.isAutoMixing,
                onSeekTo = actions.onSeekTo,
                isLightBackdrop = !isDark
            )
        }

        PlayerProgressBarSwitch(
            songId = song.id,
            style = settings.progressBarStyle,
            progress = progress,
            isPlaying = playbackState.isPlaying,
            activeColor = inkPrimary,
            inactiveColor = inkPrimary.copy(alpha = 0.16f),
            thumbColor = inkPrimary,
            autoMixWindowFraction = computeAutoMixWindowFraction(
                durationMs = duration,
                isAutoMixing = playbackState.isAutoMixing,
                autoMixEnabled = settings.autoMixEnabled,
                crossfadeSeconds = settings.dspSettings?.crossfadeSeconds ?: 6,
                repeatOne = playbackState.repeatMode == RepeatModeState.ONE
            ),
            isAutoMixing = playbackState.isAutoMixing,
            onSeekChange = state::startSeek,
            onSeekFinish = { state.finishSeek(duration, actions.onSeekTo) }
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = FormatUtils.formatDuration(displayPosMs),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = inkMuted
            )
            Text(
                text = if (state.showRemainingTime) "-${FormatUtils.formatDuration((duration - displayPosMs).coerceAtLeast(0L))}"
                else FormatUtils.formatDuration(duration),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = inkMuted,
                modifier = Modifier.clickable { state.showRemainingTime = !state.showRemainingTime }
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Clean transport row (Repeat / Prev / Play / Next / Queue)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val repIcon = if (playbackState.repeatMode == RepeatModeState.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat
            Icon(
                imageVector = repIcon,
                contentDescription = "Repeat",
                tint = if (playbackState.repeatMode != RepeatModeState.OFF) inkPrimary else inkMuted,
                modifier = Modifier.size(23.dp).pressableScale(0.84f).clickable { haptics.tick(); actions.onCycleRepeat() }
            )
            AnimatedSkipButton(
                isNext = false,
                icon = Icons.Rounded.SkipPrevious,
                contentDescription = "Previous",
                tint = inkPrimary,
                iconSize = 34.dp,
                onClick = { haptics.click(); actions.onPrevious() },
                modifier = Modifier.size(46.dp).clip(CircleShape)
            )
            AnimatedPlayPauseButton(
                isPlaying = playbackState.isPlaying,
                tint = inkPrimary,
                size = 40.dp,
                haloColor = inkPrimary,
                onClick = { haptics.click(); actions.onPlayPause() },
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
            )
            AnimatedSkipButton(
                isNext = true,
                icon = Icons.Rounded.SkipNext,
                contentDescription = "Next",
                tint = inkPrimary,
                iconSize = 34.dp,
                onClick = { haptics.click(); actions.onNext() },
                modifier = Modifier.size(46.dp).clip(CircleShape)
            )
            Icon(
                imageVector = com.nivak.player.ui.components.NivakModernIcons.Queue,
                contentDescription = "Queue",
                tint = inkPrimary.copy(alpha = 0.85f),
                modifier = Modifier
                    .size(24.dp)
                    .onGloballyPositioned { state.queueAnchorInRoot = it.boundsInRoot().center }
                    .pressableScale(0.84f)
                    .clickable { haptics.tick(); state.showQueueSheet = true }
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Compact sleep timer trigger anchor
        Icon(
            imageVector = com.nivak.player.ui.components.NivakModernIcons.SleepTimer,
            contentDescription = "Sleep timer",
            tint = if (playbackState.sleepTimer.isActive) inkPrimary else inkMuted,
            modifier = Modifier
                .size(20.dp)
                .onGloballyPositioned { state.sleepTimerAnchorInRoot = it.boundsInRoot().center }
                .pressableScale(0.84f)
                .clickable { haptics.tick(); state.showSleepTimer = true }
        )
    }
}

// â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•
//  7. OLD SKOOL PLAYER (matching skeuomorphic turntable reference image)
//     Brushed aluminum deck, top inset bevel seek bar, grooved vinyl record
//     with S-curved chrome tonearm (swings on/off on play/pause!), raised
//     circular metallic transport buttons, and bottom inset volume slider!
// â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•

@Composable
internal fun OldSkoolPlayerLayout(
    song: Song,
    playbackState: PlaybackUiState,
    smoothPositionMs: Long,
    lyrics: LyricsData,
    settings: PlayerSettings,
    actions: PlayerActions,
    state: FullPlayerUiState
) {
    val context = LocalContext.current
    val haptics = rememberNivakHaptics()
    val tokens = NivakThemeTokens.colors
    val isDark = tokens.isDark
    val deckTop = if (isDark) Color(0xFF262A31) else Color(0xFFECEEEF)
    val deckBot = if (isDark) Color(0xFF191B20) else Color(0xFFDCDFE3)
    val inkPrimary = if (isDark) Color(0xFFECEFF4) else Color(0xFF3E424A)
    val inkMuted = inkPrimary.copy(alpha = 0.54f)
    val bevelSurface = if (isDark) Color(0xFF2F343D) else Color(0xFFE9EBEE)
    val discAngle = rememberPlayableRotation(playbackState.isPlaying, degreesPerSecond = 26f)
    val duration = playbackState.durationMs.coerceAtLeast(1L)
    val progress = if (state.isSeeking) state.seekSliderValue else (smoothPositionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    val displayPosMs = if (state.isSeeking) (state.seekSliderValue * duration).toLong() else smoothPositionMs

    val audioManager = remember(context) {
        runCatching { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }.getOrNull()
    }
    val maxVol = remember(audioManager) {
        runCatching { audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }.getOrNull()?.coerceAtLeast(1) ?: 1
    }
    var volFraction by remember {
        mutableFloatStateOf(
            runCatching {
                audioManager?.let { it.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol.toFloat() }
            }.getOrNull()?.coerceIn(0f, 1f) ?: 0.55f
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(deckTop, deckBot)))
            .stableStatusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top classic inset bevel progress track with elapsed/remaining times
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            com.nivak.player.ui.components.BestPartPill(
                songId = song.id,
                bestPartPositionMs = playbackState.bestPartPositionMs,
                smoothPositionMs = smoothPositionMs,
                isAutoMixing = playbackState.isAutoMixing,
                onSeekTo = actions.onSeekTo,
                isLightBackdrop = !isDark
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = FormatUtils.formatDuration(displayPosMs),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Medium),
                color = inkMuted
            )
            OldSkoolMetallicSlider(
                fraction = progress,
                isDark = isDark,
                onChange = state::startSeek,
                onFinish = { state.finishSeek(duration, actions.onSeekTo) },
                modifier = Modifier.weight(1f).height(22.dp)
            )
            Text(
                text = if (state.showRemainingTime) "-${FormatUtils.formatDuration((duration - displayPosMs).coerceAtLeast(0L))}"
                else FormatUtils.formatDuration(duration),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Medium),
                color = inkMuted,
                modifier = Modifier.clickable { state.showRemainingTime = !state.showRemainingTime }
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Subtle minimize + options row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Minimize",
                tint = inkPrimary,
                modifier = Modifier.size(28.dp).pressableScale(0.86f).clickable { actions.onMinimize() }
            )
            Icon(
                imageVector = Icons.Rounded.MoreHoriz,
                contentDescription = "Options",
                tint = inkPrimary,
                modifier = Modifier
                    .size(26.dp)
                    .onGloballyPositioned { state.menuAnchorInRoot = it.boundsInRoot().center }
                    .pressableScale(0.86f)
                    .clickable { state.menuExpanded = true }
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        // Skeuomorphic grooved vinyl turntable + S-curved brushed chrome tonearm
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth().weight(1.5f, fill = false),
            contentAlignment = Alignment.Center
        ) {
            val scaleF = minOf(maxWidth / 312.dp, maxHeight / 290.dp, 1f).coerceAtLeast(0.45f)
            val deckW = 312.dp * scaleF
            val deckH = 290.dp * scaleF
            Box(
                modifier = Modifier.size(width = deckW, height = deckH),
                contentAlignment = Alignment.Center
            ) {
                // Outer recessed aluminum platter ring
                Box(
                    modifier = Modifier
                        .size(268.dp * scaleF)
                        .shadow(16.dp, CircleShape, spotColor = Color.Black.copy(alpha = 0.36f))
                        .clip(CircleShape)
                        .background(if (isDark) Color(0xFF1A1C21) else Color(0xFFD0D4DA))
                        .padding(6.dp * scaleF)
                        .clip(CircleShape)
                        .background(Color(0xFF0E0F12))
                        .rotate(discAngle),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        for (step in 52..120 step 5) {
                            drawCircle(
                                color = Color.White.copy(alpha = if (step % 15 == 0) 0.08f else 0.035f),
                                radius = size.minDimension * (step / 256f),
                                style = Stroke(width = 0.8.dp.toPx())
                            )
                        }
                        drawCircle(
                            brush = Brush.sweepGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.14f),
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.09f),
                                    Color.Transparent
                                )
                            )
                        )
                    }

                    TransitioningArtworkStage(
                        song = song,
                        transition = settings.musicChangeTransition,
                        direction = playbackState.transitionDirection,
                        transitionNonce = playbackState.transitionNonce,
                        shape = CircleShape,
                        accentColor = tokens.accent,
                        cornerRadius = 56.dp * scaleF,
                        modifier = Modifier
                            .size(112.dp * scaleF)
                            .playerSharedBounds("player_art_${song.id}")
                    ) { current ->
                        Box(modifier = Modifier.fillMaxSize()) {
                            AlbumArt(
                                artworkUri = current.artworkUri,
                                seed = "${current.title}-${current.artist}",
                                shape = CircleShape,
                                iconSize = 30.dp * scaleF,
                                crossfade = false,
                                modifier = Modifier.fillMaxSize()
                            )
                            AnimatedArtworkOverlay(
                                artist = current.artist,
                                title = current.title,
                                album = current.album,
                                enabled = settings.anyMotionArtworkEnabled && current.id == song.id,
                                useAppleMusic = settings.animatedArtworkEnabled,
                                durationMs = current.durationMs,
                                isPlaying = playbackState.isPlaying
                            )
                        }
                    }

                    // Silver turntable center spindle cap
                    Box(
                        modifier = Modifier
                            .size(16.dp * scaleF)
                            .clip(CircleShape)
                            .background(Color(0xFF8E95A0))
                            .border(2.dp, Color(0xFF22262E), CircleShape)
                    )
                }

                // Iconic S-curve brushed chrome tonearm anchored at upper right
                OldSkoolSCurveTonearm(
                    isPlaying = playbackState.isPlaying,
                    isDark = isDark,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(width = 166.dp * scaleF, height = 250.dp * scaleF)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Sound quality label directly under the vinyl platter
        AudioQualityBadge(
            quality = song.qualityInfo,
            isUpgrading = playbackState.isUpgradingQuality,
            contentColorOverride = inkPrimary.copy(alpha = 0.78f),
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(inkPrimary.copy(alpha = 0.08f))
                .onGloballyPositioned { state.qualityAnchorInRoot = it.boundsInRoot().center }
                .clickable { state.showQualitySheet = true }
                .padding(horizontal = 10.dp, vertical = 3.dp)
        )

        Spacer(modifier = Modifier.height(8.dp))

        AnimatedContent(
            targetState = song,
            contentKey = { it.id },
            transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(180)) },
            label = "oldskool_meta"
        ) { current ->
            val titleSharedMod = if (current.id == song.id) Modifier.playerSharedBounds("player_title_${current.id}") else Modifier
            val artistSharedMod = if (current.id == song.id) Modifier.playerSharedBounds("player_artist_${current.id}") else Modifier
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = current.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = titleSharedMod.basicMarquee()
                )
                Text(
                    text = current.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = artistSharedMod
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // Raised skeuomorphic circular transport buttons
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val repIcon = if (playbackState.repeatMode == RepeatModeState.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat
            Icon(
                imageVector = repIcon,
                contentDescription = "Repeat",
                tint = if (playbackState.repeatMode != RepeatModeState.OFF) inkPrimary else inkMuted,
                modifier = Modifier.size(22.dp).pressableScale(0.84f).clickable { haptics.tick(); actions.onCycleRepeat() }
            )
            var prevNonce by remember { mutableIntStateOf(0) }
            OldSkoolRoundButton(size = 56.dp, bg = bevelSurface, isDark = isDark, onClick = { prevNonce++; haptics.click(); actions.onPrevious() }) {
                AnimatedSkipGlyph(icon = Icons.Rounded.SkipPrevious, contentDescription = "Previous", triggerCount = prevNonce, isNext = false, tint = inkPrimary, iconSize = 28.dp)
            }
            OldSkoolRoundButton(size = 76.dp, bg = bevelSurface, isDark = isDark, onClick = { haptics.click(); actions.onPlayPause() }) {
                AnimatedPlayPauseGlyph(isPlaying = playbackState.isPlaying, tint = inkPrimary, size = 34.dp)
            }
            var nextNonce by remember { mutableIntStateOf(0) }
            OldSkoolRoundButton(size = 56.dp, bg = bevelSurface, isDark = isDark, onClick = { nextNonce++; haptics.click(); actions.onNext() }) {
                AnimatedSkipGlyph(icon = Icons.Rounded.SkipNext, contentDescription = "Next", triggerCount = nextNonce, isNext = true, tint = inkPrimary, iconSize = 28.dp)
            }
            Icon(
                imageVector = Icons.Rounded.Shuffle,
                contentDescription = "Shuffle",
                tint = if (playbackState.shuffleEnabled) inkPrimary else inkMuted,
                modifier = Modifier.size(22.dp).pressableScale(0.84f).clickable { haptics.tick(); actions.onToggleShuffle() }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Classic recessed horizontal volume slider
        OldSkoolMetallicSlider(
            fraction = volFraction,
            isDark = isDark,
            onChange = { v ->
                volFraction = v
                runCatching {
                    audioManager?.setStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        (v * maxVol).roundToInt().coerceIn(0, maxVol),
                        0
                    )
                }
            },
            onFinish = {},
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(26.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        AnchoredBottomUtilityRow(
            hasLyrics = lyrics.hasLyrics,
            sleepActive = playbackState.sleepTimer.isActive,
            iconTint = inkPrimary,
            mutedTint = inkMuted,
            state = state,
            onShowLyrics = { haptics.tick(); state.showLyrics = true },
            onShowSleep = { haptics.tick(); state.showSleepTimer = true },
            onShowQueue = { haptics.tick(); state.showQueueSheet = true }
        )
    }
}

@Composable
private fun OldSkoolRoundButton(
    size: Dp,
    bg: Color,
    isDark: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(size)
            .shadow(if (isDark) 10.dp else 8.dp, CircleShape, spotColor = Color.Black.copy(alpha = 0.28f))
            .clip(CircleShape)
            .background(
                Brush.verticalGradient(
                    if (isDark) listOf(Color(0xFF393F4A), bg)
                    else listOf(Color(0xFFFDFDFE), Color(0xFFDCDFE4))
                )
            )
            .border(1.2.dp, if (isDark) Color.White.copy(alpha = 0.14f) else Color.White, CircleShape)
            .pressableScale(0.90f)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun OldSkoolMetallicSlider(
    fraction: Float,
    isDark: Boolean,
    onChange: (Float) -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier.scrubbableSeekGesture(
            onStart = onChange,
            onMove = onChange,
            onEnd = onFinish,
            onCancel = onFinish
        )
    ) {
        val w = size.width
        val h = size.height
        val trackH = 8.dp.toPx()
        val trackTop = (h - trackH) * 0.5f
        val r = CornerRadius(trackH * 0.5f, trackH * 0.5f)
        val frac = fraction.coerceIn(0f, 1f)

        // Recessed trough
        drawRoundRect(
            color = if (isDark) Color(0xFF14161B) else Color(0xFFC1C5CB),
            topLeft = Offset(0f, trackTop),
            size = Size(w, trackH),
            cornerRadius = r
        )
        drawRoundRect(
            color = if (isDark) Color(0xFF565C68) else Color(0xFF8E949E),
            topLeft = Offset(0f, trackTop),
            size = Size(w * frac, trackH),
            cornerRadius = r
        )
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.20f),
            topLeft = Offset(0f, trackTop),
            size = Size(w, trackH),
            cornerRadius = r,
            style = Stroke(width = 1.dp.toPx())
        )

        // Glossy metallic thumb knob
        val thumbW = 14.dp.toPx()
        val thumbH = 18.dp.toPx()
        val tx = (w * frac - thumbW * 0.5f).coerceIn(0f, (w - thumbW).coerceAtLeast(0f))
        val ty = (h - thumbH) * 0.5f
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.24f),
            topLeft = Offset(tx, ty + 2f),
            size = Size(thumbW, thumbH),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        )
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFD2D6DC))),
            topLeft = Offset(tx, ty),
            size = Size(thumbW, thumbH),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        )
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.22f),
            topLeft = Offset(tx, ty),
            size = Size(thumbW, thumbH),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            style = Stroke(width = 0.8.dp.toPx())
        )
    }
}

/**
 * Maps a vector `(dx, dy)` relative to the Supernova circular progress center to `[0f, 1f]`
 * along its 324° clockwise sweep starting at 108° (bottom-left gap edge).
 */
internal fun computeSupernovaArcFraction(dx: Float, dy: Float): Float {
    val deg = (Math.toDegrees(kotlin.math.atan2(dy.toDouble(), dx.toDouble())) + 360.0) % 360.0
    val rel = ((deg - 108.0 + 360.0) % 360.0)
    return when {
        rel <= 324.0 -> (rel / 324.0).toFloat()
        rel < 342.0 -> 1f
        else -> 0f
    }.coerceIn(0f, 1f)
}
