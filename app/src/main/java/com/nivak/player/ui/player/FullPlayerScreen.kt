package com.nivak.player.ui.player

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.statusBars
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
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.RingVolume
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.nivak.player.domain.model.LyricsData
import com.nivak.player.domain.model.PlaybackUiState
import com.nivak.player.domain.model.PlayerThemeStyle
import com.nivak.player.domain.model.ProgressBarStyle
import com.nivak.player.domain.model.RepeatModeState
import com.nivak.player.domain.model.SleepTimerState
import com.nivak.player.domain.model.Song
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.components.AnimatedArtworkOverlay
import com.nivak.player.ui.components.LocalMotionCanvasPolicy
import com.nivak.player.ui.components.MotionCanvasPolicy
import com.nivak.player.ui.components.AudioQualityBadge
import com.nivak.player.ui.components.ContextMenuAction
import com.nivak.player.ui.components.EqualizerProgressBar
import com.nivak.player.ui.components.GlassOverlayCard
import com.nivak.player.ui.components.HeartbeatProgressBar
import com.nivak.player.ui.components.NivakContextMenu
import com.nivak.player.ui.components.OscilloscopeProgressBar
import com.nivak.player.ui.components.SquigglyWaveformProgressBar
import com.nivak.player.ui.components.TransitioningArtworkStage
import com.nivak.player.ui.components.WaveformProgressBar
import com.nivak.player.ui.components.fallbackGradientColors
import com.nivak.player.ui.components.rememberPaletteColor
import com.nivak.player.ui.components.scrubbableSeekGesture
import com.nivak.player.ui.theme.AnimatedFluidArtworkBackdrop
import com.nivak.player.ui.theme.AnimatedPlayPauseGlyph
import com.nivak.player.ui.theme.NivakMotion
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.fadingEdge
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.ui.theme.rememberArtworkPalette4
import com.nivak.player.ui.theme.rememberIsAppStarted
import com.nivak.player.ui.theme.rememberNivakHaptics
import com.nivak.player.util.AudioFileActions
import com.nivak.player.util.FormatUtils
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val LocalFullPlayerUiState = staticCompositionLocalOf<FullPlayerUiState?> { null }

/**
 * Compact, low-register FullPlayer entry point.
 * Parameters are grouped into @Immutable [PlayerSettings] and [PlayerActions] bundles,
 * and UI/shader/menu sections live in smaller composables to prevent ART DEX VerifyError.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun FullPlayerScreen(
    playbackState: PlaybackUiState,
    lyrics: LyricsData,
    settings: PlayerSettings,
    actions: PlayerActions,
    modifier: Modifier = Modifier
) {
    val song = playbackState.currentSong ?: return
    val tokens = NivakThemeTokens.colors
    val haptics = rememberNivakHaptics()
    val state = rememberFullPlayerUiState()

    val ink = remember(tokens, settings.playerTheme) {
        resolvePlayerInkPalette(tokens.isDark, settings.playerTheme, tokens.accent, tokens.onAccent, tokens.primaryButtonBg, tokens.primaryButtonFg)
    }

    val smoothPositionMs = rememberSmoothPositionMs(
        songId = song.id,
        playbackState = playbackState,
        isSeeking = state.isSeeking
    )

    BackHandler {
        when {
            state.showAudioPipeline -> state.showAudioPipeline = false
            state.showAudioOutput -> state.showAudioOutput = false
            state.showSleepTimer -> state.showSleepTimer = false
            state.showQueueSheet -> state.showQueueSheet = false
            state.menuExpanded -> state.menuExpanded = false
            state.showLyrics -> state.showLyrics = false
            state.expandedArtModal -> state.expandedArtModal = false
            else -> actions.onMinimize()
        }
    }

    val rawAccent = rememberPaletteColor(
        artworkUri = song.artworkUri,
        seed = "${song.title}-${song.artist}",
        defaultColor = tokens.accent
    )
    val accent by animateColorAsState(targetValue = rawAccent, tween(800), label = "player_accent")
    val fallbackColors = remember(song.title, song.artist) { fallbackGradientColors("${song.title}-${song.artist}") }
    val artworkColors = rememberArtworkPalette4(
        artworkUri = song.artworkUri,
        fallbackColors = fallbackColors,
        isDark = true
    )

    val isOriginalThumbnailForced = song.id in playbackState.originalThumbnailSongIds
    androidx.compose.runtime.LaunchedEffect(song.id) {
        state.hasActiveCanvas = false
    }

    val menuActions = rememberPlayerMenuActions(
        song = song,
        playerTheme = settings.playerTheme,
        state = state,
        actions = actions,
        hasActiveCanvas = settings.anyMotionArtworkEnabled && state.hasActiveCanvas && !isOriginalThumbnailForced
    )

    val bgBlurDp by animateDpAsState(
        targetValue = if (!settings.reducedEffects && state.anyModalOpen) 20.dp else 0.dp,
        animationSpec = tween(220),
        label = "player_modal_blur"
    )
    val touchSlop = LocalViewConfiguration.current.touchSlop

    CompositionLocalProvider(LocalFullPlayerUiState provides state) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .pointerInput(song.id, state.showLyrics, touchSlop) {
                    if (state.showLyrics) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var dragStarted = false
                        var dragSettled = false
                        var aborted = false
                        var accumDx = 0f
                        var accumDy = 0f
                        var tracker: VelocityTracker? = null

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (dragStarted) {
                                    dragSettled = true
                                    val vy = tracker?.let { runCatching { it.calculateVelocity().y }.getOrDefault(0f) } ?: 0f
                                    actions.onMinimizeDragEnd(vy)
                                }
                                break
                            }

                            if (!dragStarted) {
                                if (change.isConsumed || state.anyModalOpen || state.expandedArtModal) {
                                    aborted = true
                                }
                                if (aborted) continue
                                val delta = change.positionChange()
                                accumDx += delta.x
                                accumDy += delta.y
                                if (kotlin.math.abs(accumDx) > touchSlop && kotlin.math.abs(accumDx) >= accumDy) {
                                    aborted = true
                                    continue
                                }
                                if (accumDy > touchSlop && accumDy > kotlin.math.abs(accumDx) * 1.15f) {
                                    dragStarted = true
                                    tracker = VelocityTracker().apply {
                                        addPosition(change.uptimeMillis, change.position)
                                    }
                                    change.consume()
                                    actions.onMinimizeDragDelta(accumDy)
                                } else if (accumDy < -touchSlop) {
                                    aborted = true
                                }
                            } else {
                                val dy = change.positionChange().y
                                tracker?.addPosition(change.uptimeMillis, change.position)
                                change.consume()
                                actions.onMinimizeDragDelta(dy)
                            }
                        }
                        if (dragStarted && !dragSettled) {
                            actions.onMinimizeDragEnd(0f)
                        }
                    }
                }
                .background(if (tokens.isDark) Color(0xFF000000) else tokens.background)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && bgBlurDp > 0.2.dp) {
                            Modifier.blur(bgBlurDp)
                        } else Modifier
                    )
            ) {
                SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
                    CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                        AnimatedContent(
                            targetState = state.showLyrics,
                            transitionSpec = {
                                fadeIn(spring(dampingRatio = 0.88f, stiffness = 360f)) togetherWith
                                    fadeOut(spring(dampingRatio = 0.92f, stiffness = 380f))
                            },
                            label = "now_playing_lyrics_shared"
                        ) { showingLyrics ->
                            CompositionLocalProvider(LocalPlayerAnimatedScope provides this) {
                                if (showingLyrics) {
                                    val lyricsContext = LocalContext.current
                                    val lyricsOutputDeviceLabel = remember(
                                        playbackState.isPlaying,
                                        song.id,
                                        playbackState.preferredOutputDeviceId
                                    ) {
                                        resolveAudioOutputRoutes(
                                            lyricsContext,
                                            playbackState.preferredOutputDeviceId
                                        ).currentDevice.name
                                    }
                                    LyricsScreen(
                                        song = song,
                                        lyrics = lyrics,
                                        positionMs = playbackState.positionMs,
                                        positionUpdatedAtMs = playbackState.positionUpdatedAtMs,
                                        durationMs = playbackState.durationMs,
                                        isPlaying = playbackState.isPlaying,
                                        wordSyncEnabled = settings.wordSyncEnabled,
                                        lyricsStyle = settings.lyricsStyle,
                                        lyricsBackgroundMode = settings.lyricsBackgroundMode,
                                        progressBarStyle = settings.progressBarStyle,
                                        blurUnfocused = settings.blurUnfocusedLyrics,
                                        lyricsOffsetMs = settings.lyricsOffsetMs,
                                        reducedEffects = settings.reducedEffects,
                                        animatedArtworkEnabled = settings.anyMotionArtworkEnabled && !isOriginalThumbnailForced,
                                        useAppleMusicCovers = settings.animatedArtworkEnabled,
                                        accentColor = accent,
                                        secondaryAccent = tokens.accentSoft,
                                        onSelectStyle = actions.onSelectLyricsStyle,
                                        onSelectBackgroundMode = actions.onSelectLyricsBackgroundMode,
                                        onAdjustOffsetMs = actions.onAdjustLyricsOffsetMs,
                                        onBack = { state.showLyrics = false },
                                        onPlayPause = { haptics.click(); actions.onPlayPause() },
                                        onNext = { haptics.click(); actions.onNext() },
                                        onPrevious = { haptics.click(); actions.onPrevious() },
                                        onSeekTo = actions.onSeekTo,
                                        onImportLrc = actions.onImportLrc,
                                        onRefreshSources = actions.onRefreshLyricsFromLrcLib,
                                        onSelectSource = actions.onSelectLyricsSource,
                                        outputDeviceLabel = lyricsOutputDeviceLabel,
                                        onShowAudioOutput = { haptics.tick(); state.showAudioOutput = true },
                                        onShowQueue = { haptics.tick(); state.showQueueSheet = true }
                                    )
                                } else {
                                    CompositionLocalProvider(
                                        LocalMotionCanvasPolicy provides MotionCanvasPolicy(
                                            allowMobileData = settings.animatedArtworkOnMobileData,
                                            isVisible = !state.showLyrics && !state.expandedArtModal,
                                            spotifyEnabled = settings.spotifyCanvasEnabled,
                                            prioritizeSpotify = settings.spotifyCanvasPrioritize,
                                            forceOriginalThumbnail = isOriginalThumbnailForced,
                                            onActiveVideoChanged = { active -> state.hasActiveCanvas = active }
                                        )
                                    ) {
                                        FullPlayerContent(
                                            song = song,
                                            playbackState = playbackState,
                                            smoothPositionMs = smoothPositionMs,
                                            lyrics = lyrics,
                                            settings = settings,
                                            actions = actions,
                                            state = state,
                                            ink = ink,
                                            accent = accent,
                                            fallbackColors = fallbackColors,
                                            artworkColors = artworkColors
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                FullPlayerOverlays(
                    song = song,
                    playbackState = playbackState,
                    lyrics = lyrics,
                    settings = settings,
                    actions = actions,
                    state = state,
                    accent = accent,
                    secondaryAccent = tokens.accentSoft,
                    fallbackColors = fallbackColors
                )
            }

            // Root-level in-tree frosted glass Options, Audio Output & Queue overlays pop bouncily from their icons
            NivakContextMenu(
                expanded = state.menuExpanded,
                onDismiss = { state.menuExpanded = false },
                actions = menuActions,
                anchorInRoot = state.menuAnchorInRoot,
                headerContent = { dismissAnimated ->
                    PlayerSleepTimerBar(
                        sleepTimer = playbackState.sleepTimer,
                        onSelectMinutes = { mins ->
                            haptics.tick()
                            actions.onStartSleepTimerMinutes(mins)
                        },
                        onSelectEndOfTrack = {
                            haptics.tick()
                            actions.onSetSleepTimerEndOfTrack()
                        },
                        onCancelTimer = {
                            haptics.tick()
                            actions.onCancelSleepTimer()
                        },
                        onOpenCustom = {
                            haptics.click()
                            dismissAnimated()
                            state.showSleepTimer = true
                        }
                    )
                }
            )

            if (state.showQueueSheet) {
                QueueBottomSheet(
                    queue = playbackState.queue,
                    currentIndex = playbackState.currentIndex,
                    repeatMode = playbackState.repeatMode,
                    shuffleEnabled = playbackState.shuffleEnabled,
                    autoMixEnabled = settings.autoMixEnabled,
                    autoMixHint = playbackState.autoMixHint,
                    onDismiss = { state.showQueueSheet = false },
                    onTapSong = actions.onTapQueueIndex,
                    onMoveItem = actions.onMoveQueueItem,
                    onRemoveItem = actions.onRemoveQueueItem,
                    onClearQueue = actions.onClearQueue,
                    onCycleRepeatMode = actions.onCycleRepeat,
                    onSetRepeatMode = actions.onSetRepeatMode,
                    onToggleShuffle = actions.onToggleShuffle,
                    onToggleAutoMix = actions.onToggleAutoMix,
                    anchorInRoot = state.queueAnchorInRoot
                )
            }

            if (state.showSleepTimer) {
                SleepTimerDialog(
                    state = playbackState.sleepTimer,
                    anchorInRoot = state.sleepTimerAnchorInRoot ?: state.menuAnchorInRoot,
                    onDismiss = { state.showSleepTimer = false },
                    onSelectMinutes = actions.onStartSleepTimerMinutes,
                    onSelectEndOfTrack = actions.onSetSleepTimerEndOfTrack,
                    onCancelTimer = actions.onCancelSleepTimer
                )
            }

            if (state.showAudioOutput) {
                AudioOutputDialog(
                    song = song,
                    playbackState = playbackState,
                    dspSettings = settings.dspSettings,
                    equalizerPresetNames = settings.equalizerPresetNames,
                    anchorInRoot = state.audioOutputAnchorInRoot,
                    onSelectOutputDevice = actions.onSelectAudioOutputDevice,
                    onRecordPipelineAnchor = { anchor -> state.audioPipelineAnchorInRoot = anchor },
                    onOpenAudioPipeline = {
                        state.showAudioOutput = false
                        state.showAudioPipeline = true
                    },
                    onDismiss = { state.showAudioOutput = false }
                )
            }

            if (state.showAudioPipeline) {
                AudioPipelineDialog(
                    song = song,
                    playbackState = playbackState,
                    dspSettings = settings.dspSettings,
                    equalizerPresetNames = settings.equalizerPresetNames,
                    anchorInRoot = state.audioPipelineAnchorInRoot ?: state.audioOutputAnchorInRoot,
                    onDismiss = { state.showAudioPipeline = false }
                )
            }
        }
    }

    FullPlayerDialogs(
        song = song,
        playbackState = playbackState,
        settings = settings,
        actions = actions,
        state = state
    )
}

private fun resolvePlayerInkPalette(
    isDark: Boolean,
    playerTheme: PlayerThemeStyle,
    accent: Color,
    onAccent: Color,
    primaryButtonBg: Color,
    primaryButtonFg: Color
): PlayerInkPalette {
    val useLightInk = isDark || playerTheme == PlayerThemeStyle.IMMERSIVE
    return PlayerInkPalette(
        primary = if (useLightInk) Color.White else Color(0xFF101116),
        secondary = if (useLightInk) Color.White.copy(alpha = 0.70f) else Color(0xFF101116).copy(alpha = 0.62f),
        muted = if (useLightInk) Color.White.copy(alpha = 0.56f) else Color(0xFF101116).copy(alpha = 0.50f),
        glassBtnBg = if (useLightInk) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.06f),
        glassBtnBorder = if (useLightInk) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.09f),
        playBtnBg = if (useLightInk) accent else primaryButtonBg,
        playBtnFg = if (useLightInk) onAccent else primaryButtonFg,
        activeTint = accent
    )
}

@Composable
private fun rememberSmoothPositionMs(
    songId: Long,
    playbackState: PlaybackUiState,
    isSeeking: Boolean
): Long {
    val isAppStarted = rememberIsAppStarted()
    var smoothPositionMs by remember(songId) { mutableLongStateOf(playbackState.positionMs) }
    LaunchedEffect(playbackState.positionMs, playbackState.positionUpdatedAtMs, playbackState.isPlaying, isSeeking, isAppStarted) {
        smoothPositionMs = playbackState.positionMs
        if (isAppStarted && playbackState.isPlaying && !isSeeking && playbackState.positionUpdatedAtMs > 0L) {
            while (true) {
                withFrameMillis {
                    val elapsed = (SystemClock.elapsedRealtime() - playbackState.positionUpdatedAtMs).coerceIn(0L, 650L)
                    smoothPositionMs = (playbackState.positionMs + elapsed).coerceAtMost(playbackState.durationMs.coerceAtLeast(1L))
                }
            }
        }
    }
    return smoothPositionMs
}

@Composable
private fun rememberPlayerMenuActions(
    song: Song,
    playerTheme: PlayerThemeStyle,
    state: FullPlayerUiState,
    actions: PlayerActions,
    hasActiveCanvas: Boolean = false
): List<ContextMenuAction> {
    val context = LocalContext.current
    return remember(song, context, playerTheme, hasActiveCanvas) {
        val canRevertToOriginal = song.id < 0L &&
            !song.contentUri.startsWith("tdlib://") &&
            !song.contentUri.startsWith(com.nivak.player.data.sources.SourceManager.LAZY_YT_SCHEME) &&
            !song.folderPath.startsWith("bitchord://ytmusic/") &&
            !song.folderPath.startsWith("ytmusic://")
        buildList {
            add(ContextMenuAction("Player theme", Icons.Rounded.Palette) { state.showThemePicker = true })
            if (hasActiveCanvas) {
                add(
                    ContextMenuAction("Original Thumbnail", Icons.AutoMirrored.Rounded.Undo) {
                        actions.onRevertToOriginalThumbnail(song)
                    }
                )
            }
            if (canRevertToOriginal) {
                add(
                    ContextMenuAction("Revert to YouTube Music", Icons.Rounded.Restore) {
                        actions.onRevertToOriginalStream(song)
                    }
                )
            }
            add(ContextMenuAction("Play next", Icons.AutoMirrored.Rounded.PlaylistPlay) { actions.onPlayNext(song) })
            add(ContextMenuAction("Add to queue", com.nivak.player.ui.components.NivakModernIcons.Queue) { actions.onAddToQueue(song) })
            add(ContextMenuAction("Add to playlist", Icons.AutoMirrored.Rounded.PlaylistAdd) { actions.onAddToPlaylist(song) })
            add(ContextMenuAction("Song info", Icons.Rounded.Info, dividerBefore = true) { actions.onShowSongInfo(song) })
            add(ContextMenuAction("Go to artist", Icons.Rounded.Person) { actions.onMinimize(); actions.onGoToArtist(song.artist) })
            add(ContextMenuAction("Go to album", Icons.Rounded.Album) {
                actions.onMinimize()
                actions.onGoToAlbum("${song.album}||${song.albumArtist}")
            })
            add(ContextMenuAction("Share", Icons.Rounded.Share) { AudioFileActions.shareSong(context, song) })
            add(ContextMenuAction("Set as ringtone", Icons.Rounded.RingVolume) {
                val ok = AudioFileActions.setAsRingtone(context, song)
                actions.onShowMessage(if (ok) "Set as ringtone" else "Allow Modify System Settings to set ringtone")
            })
            add(ContextMenuAction("Delete from device", Icons.Rounded.DeleteOutline, isDestructive = true, dividerBefore = true) {
                state.showDeleteConfirm = true
            })
        }
    }
}

@Composable
private fun FullPlayerContent(
    song: Song,
    playbackState: PlaybackUiState,
    smoothPositionMs: Long,
    lyrics: LyricsData,
    settings: PlayerSettings,
    actions: PlayerActions,
    state: FullPlayerUiState,
    ink: PlayerInkPalette,
    accent: Color,
    fallbackColors: List<Color>,
    artworkColors: List<Color>
) {
    val isDark = NivakThemeTokens.colors.isDark
    val haptics = rememberNivakHaptics()

    when (settings.playerTheme) {
        PlayerThemeStyle.RETRO -> RetroPlayerLayout(
            song = song,
            playbackState = playbackState,
            smoothPositionMs = smoothPositionMs,
            lyrics = lyrics,
            artworkColors = artworkColors,
            settings = settings,
            actions = actions,
            state = state
        )
        PlayerThemeStyle.SUPERNOVA -> SupernovaPlayerLayout(
            song = song,
            playbackState = playbackState,
            smoothPositionMs = smoothPositionMs,
            lyrics = lyrics,
            artworkColors = artworkColors,
            settings = settings,
            actions = actions,
            state = state
        )
        PlayerThemeStyle.FLAT -> FlatPlayerLayout(
            song = song,
            playbackState = playbackState,
            smoothPositionMs = smoothPositionMs,
            lyrics = lyrics,
            settings = settings,
            actions = actions,
            state = state
        )
        PlayerThemeStyle.HEADS_UP -> HeadsUpPlayerLayout(
            song = song,
            playbackState = playbackState,
            smoothPositionMs = smoothPositionMs,
            lyrics = lyrics,
            settings = settings,
            actions = actions,
            state = state
        )
        PlayerThemeStyle.CASSETTE -> CassettePlayerLayout(
            song = song,
            playbackState = playbackState,
            smoothPositionMs = smoothPositionMs,
            lyrics = lyrics,
            settings = settings,
            actions = actions,
            state = state
        )
        PlayerThemeStyle.OLD_SKOOL -> OldSkoolPlayerLayout(
            song = song,
            playbackState = playbackState,
            smoothPositionMs = smoothPositionMs,
            lyrics = lyrics,
            settings = settings,
            actions = actions,
            state = state
        )
        PlayerThemeStyle.SUPER_MINIMAL -> SuperMinimalPlayerLayout(
            song = song,
            playbackState = playbackState,
            smoothPositionMs = smoothPositionMs,
            lyrics = lyrics,
            settings = settings,
            actions = actions,
            state = state
        )
        PlayerThemeStyle.VINYL_STUDIO -> VinylStudioPlayerLayout(
            song = song,
            playbackState = playbackState,
            smoothPositionMs = smoothPositionMs,
            lyrics = lyrics,
            settings = settings,
            actions = actions,
            state = state,
            ink = ink,
            accent = accent,
            fallbackColors = fallbackColors
        )
        PlayerThemeStyle.IMMERSIVE,
        PlayerThemeStyle.MINIMAL_OLED -> {
            val useDarkBackdrop = isDark || settings.playerTheme == PlayerThemeStyle.IMMERSIVE
            ImmersivePlayerLayout(
                song = song,
                playbackState = playbackState,
                smoothPositionMs = smoothPositionMs,
                lyrics = lyrics,
                artworkColors = artworkColors,
                musicChangeTransition = settings.musicChangeTransition,
                progressBarStyle = settings.progressBarStyle,
                animatedArtworkEnabled = settings.anyMotionArtworkEnabled,
                useAppleMusicCovers = settings.animatedArtworkEnabled,
                spotifyCanvasEnabled = settings.spotifyCanvasEnabled,
                autoHideCanvasControls = settings.spotifyCanvasAutoHideControls,
                startInCardMode = settings.playerTheme != PlayerThemeStyle.IMMERSIVE,
                showAnimatedBackdrop = settings.playerTheme != PlayerThemeStyle.MINIMAL_OLED && !settings.reducedEffects && settings.liveBackground,
                isDarkSurface = useDarkBackdrop,
                isSeeking = state.isSeeking,
                seekSliderValue = state.seekSliderValue,
                showRemainingTime = state.showRemainingTime,
                onToggleMenu = { state.menuExpanded = it },
                onToggleRemaining = { state.showRemainingTime = !state.showRemainingTime },
                onSeekChange = state::startSeek,
                onSeekFinish = { dur -> state.finishSeek(dur, actions.onSeekTo) },
                onMinimize = actions.onMinimize,
                onPlayPause = { haptics.click(); actions.onPlayPause() },
                onNext = { haptics.click(); actions.onNext() },
                onPrevious = { haptics.click(); actions.onPrevious() },
                onToggleLike = { haptics.confirm(); actions.onToggleLike(song.id) },
                downloadingSongKeys = settings.downloadingSongKeys,
                downloadedSongKeys = settings.downloadedSongKeys,
                onDownloadSong = { haptics.click(); actions.onDownloadCurrentSong(song) },
                onShowLyrics = { haptics.tick(); state.showLyrics = true },
                onShowQueue = { haptics.tick(); state.showQueueSheet = true },
                onShowAudioOutput = { haptics.tick(); state.showAudioOutput = true },
                onShowSongInfo = { actions.onShowSongInfo(song) },
                onGoToArtist = { actions.onMinimize(); actions.onGoToArtist(song.artist) }
            )
        }
    }
}

@Composable
private fun VinylStudioPlayerLayout(
    song: Song,
    playbackState: PlaybackUiState,
    smoothPositionMs: Long,
    lyrics: LyricsData,
    settings: PlayerSettings,
    actions: PlayerActions,
    state: FullPlayerUiState,
    ink: PlayerInkPalette,
    accent: Color,
    fallbackColors: List<Color>
) {
    val haptics = rememberNivakHaptics()
    val tokens = NivakThemeTokens.colors

    VinylStudioBackdrop(
        artworkUri = song.artworkUri,
        fallbackColors = fallbackColors,
        accent = accent,
        isDark = tokens.isDark,
        reducedEffects = settings.reducedEffects,
        liveBackground = settings.liveBackground
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(vertical = 8.dp)
    ) {
        val isLandscape = maxWidth > maxHeight
        if (isLandscape) {
            Column(modifier = Modifier.fillMaxSize()) {
                VinylStudioTopBar(
                    isAutoMixing = playbackState.isAutoMixing,
                    isLiked = song.isLiked,
                    ink = ink,
                    onMinimize = actions.onMinimize,
                    onToggleLike = { haptics.confirm(); actions.onToggleLike(song.id) }
                )
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(0.45f).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        VinylStudioArtworkShowcase(
                            song = song,
                            playbackState = playbackState,
                            settings = settings,
                            accent = accent,
                            onTapArtwork = {
                                haptics.click()
                                state.expandedArtModal = true
                            },
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        AudioQualityBadge(
                            quality = song.qualityInfo,
                            showDetailText = false,
                            compact = true,
                            isUpgrading = playbackState.isUpgradingQuality,
                            contentColorOverride = ink.primary.copy(alpha = 0.85f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { actions.onShowSongInfo(song) }
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Box(modifier = Modifier.weight(0.55f), contentAlignment = Alignment.Center) {
                        VinylStudioControlsDeck(
                            song = song,
                            playbackState = playbackState,
                            smoothPositionMs = smoothPositionMs,
                            lyrics = lyrics,
                            settings = settings,
                            actions = actions,
                            state = state,
                            ink = ink
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                VinylStudioTopBar(
                    isAutoMixing = playbackState.isAutoMixing,
                    isLiked = song.isLiked,
                    ink = ink,
                    onMinimize = actions.onMinimize,
                    onToggleLike = { haptics.confirm(); actions.onToggleLike(song.id) }
                )

                VinylStudioArtworkShowcase(
                    song = song,
                    playbackState = playbackState,
                    settings = settings,
                    accent = accent,
                    onTapArtwork = {
                        haptics.click()
                        state.expandedArtModal = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .padding(horizontal = 22.dp, vertical = 4.dp)
                )

                AudioQualityBadge(
                    quality = song.qualityInfo,
                    showDetailText = false,
                    compact = false,
                    isUpgrading = playbackState.isUpgradingQuality,
                    contentColorOverride = ink.primary.copy(alpha = 0.85f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { actions.onShowSongInfo(song) }
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )

                VinylStudioControlsDeck(
                    song = song,
                    playbackState = playbackState,
                    smoothPositionMs = smoothPositionMs,
                    lyrics = lyrics,
                    settings = settings,
                    actions = actions,
                    state = state,
                    ink = ink
                )
            }
        }
    }
}

@Composable
private fun VinylStudioBackdrop(
    artworkUri: String?,
    fallbackColors: List<Color>,
    accent: Color,
    isDark: Boolean,
    reducedEffects: Boolean,
    liveBackground: Boolean
) {
    val tokens = NivakThemeTokens.colors
    if (reducedEffects || !liveBackground) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        if (isDark) listOf(accent.copy(alpha = 0.36f), Color(0xFF030305))
                        else listOf(accent.copy(alpha = 0.16f), tokens.background)
                    )
                )
        )
    } else {
        AnimatedFluidArtworkBackdrop(
            artworkUri = artworkUri,
            fallbackColors = fallbackColors,
            isAnimating = true,
            isDark = isDark,
            darkenOverlay = if (isDark) 0.28f else 0.12f
        )
    }
}

@Composable
private fun VinylStudioTopBar(
    isAutoMixing: Boolean,
    isLiked: Boolean,
    ink: PlayerInkPalette,
    onMinimize: () -> Unit,
    onToggleLike: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(ink.glassBtnBg)
                .border(0.75.dp, ink.glassBtnBorder, CircleShape)
                .pressableScale(pressedScale = 0.88f)
                .clickable(onClick = onMinimize),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Minimize player",
                tint = ink.primary,
                modifier = Modifier.size(24.dp)
            )
        }

        AnimatedContent(
            targetState = isAutoMixing,
            label = "player_top_label"
        ) { mixing ->
            if (mixing) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(ink.glassBtnBg)
                        .border(0.75.dp, ink.activeTint.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = ink.activeTint, modifier = Modifier.size(12.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("AutoMixing", style = MaterialTheme.typography.labelSmall, color = ink.primary)
                }
            } else {
                Text(
                    text = "Now Playing",
                    style = MaterialTheme.typography.labelLarge,
                    color = ink.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.size(38.dp))
    }
}

@Composable
private fun VinylStudioArtworkShowcase(
    song: Song,
    playbackState: PlaybackUiState,
    settings: PlayerSettings,
    accent: Color,
    onTapArtwork: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isAppStarted = rememberIsAppStarted()
    var rotation by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playbackState.isPlaying, isAppStarted) {
        if (!playbackState.isPlaying || !isAppStarted) return@LaunchedEffect
        var lastMs = 0L
        while (true) {
            withFrameMillis { now ->
                val dt = if (lastMs == 0L) 0f else (now - lastMs).coerceIn(0L, 64L) / 1000f
                lastMs = now
                rotation = (rotation + 25.7f * dt) % 360f
            }
        }
    }

    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val discOuter = minOf(maxWidth, maxHeight, 286.dp).coerceAtLeast(120.dp)
        val artInner = discOuter * 0.545f
        val spindleSize = (discOuter * 0.077f).coerceIn(10.dp, 22.dp)
        Box(
            modifier = Modifier
                .size(discOuter)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onTapArtwork
                ),
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .size(discOuter * 0.972f)
                    .rotate(rotation)
            ) {
                drawCircle(color = Color(0xFF0E0E11))
                for (r in 1..10) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.055f),
                        radius = size.minDimension * (0.28f + r * 0.022f),
                        style = Stroke(width = 1.1f)
                    )
                }
                drawCircle(
                    brush = Brush.sweepGradient(
                        listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.14f),
                            Color.Transparent,
                            Color.White.copy(alpha = 0.10f),
                            Color.Transparent
                        )
                    ),
                    center = Offset(size.width / 2, size.height / 2)
                )
            }
            TransitioningArtworkStage(
                song = song,
                transition = settings.musicChangeTransition,
                direction = playbackState.transitionDirection,
                transitionNonce = playbackState.transitionNonce,
                shape = CircleShape,
                accentColor = accent,
                cornerRadius = artInner * 0.5f,
                modifier = Modifier
                    .size(artInner)
                    .playerSharedBounds("player_art_${song.id}")
                    .rotate(rotation)
            ) { current ->
                Box(modifier = Modifier.fillMaxSize()) {
                    AlbumArt(
                        artworkUri = current.artworkUri,
                        seed = "${current.title}-${current.artist}",
                        shape = CircleShape,
                        iconSize = 46.dp,
                        crossfade = false,
                        useRotatingDiscFallback = current.contentUri.startsWith("tdlib://"),
                        isPlaying = playbackState.isPlaying,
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
            Box(
                modifier = Modifier
                    .size(spindleSize)
                    .clip(CircleShape)
                    .background(Color(0xFF0A0A0D))
            )
        }
    }
}

@Composable
private fun VinylStudioControlsDeck(
    song: Song,
    playbackState: PlaybackUiState,
    smoothPositionMs: Long,
    lyrics: LyricsData,
    settings: PlayerSettings,
    actions: PlayerActions,
    state: FullPlayerUiState,
    ink: PlayerInkPalette
) {
    val haptics = rememberNivakHaptics()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedContent(
                targetState = song,
                contentKey = { it.id },
                transitionSpec = {
                    (slideInVertically(tween(260, easing = NivakMotion.FluidEasing)) { playbackState.transitionDirection * it / 3 } + fadeIn(tween(220))) togetherWith
                        (slideOutVertically(tween(180, easing = NivakMotion.FluidEasing)) { -playbackState.transitionDirection * it / 3 } + fadeOut(tween(150)))
                },
                label = "player_meta_switch",
                modifier = Modifier.weight(1f)
            ) { current ->
                val titleSharedMod = if (current.id == song.id) Modifier.playerSharedBounds("player_title_${current.id}") else Modifier
                val artistSharedMod = if (current.id == song.id) Modifier.playerSharedBounds("player_artist_${current.id}") else Modifier
                Column {
                    Text(
                        text = current.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = ink.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = titleSharedMod.basicMarquee()
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = current.artist,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Normal,
                        color = ink.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = artistSharedMod
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                actions.onMinimize()
                                actions.onGoToArtist(current.artist)
                            }
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Box(
                modifier = Modifier
                    .size(38.dp)
                    .onGloballyPositioned { coords ->
                        state.menuAnchorInRoot = coords.boundsInRoot().center
                    }
                    .clip(CircleShape)
                    .background(ink.glassBtnBg)
                    .border(0.75.dp, ink.glassBtnBorder, CircleShape)
                    .pressableScale(pressedScale = 0.88f)
                    .clickable { state.menuExpanded = true },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreHoriz,
                    contentDescription = "Track options",
                    tint = ink.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .playerSharedBounds("player_controls_${song.id}"),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            VinylStudioProgressSection(
                song = song,
                playbackState = playbackState,
                smoothPositionMs = smoothPositionMs,
                progressBarStyle = settings.progressBarStyle,
                state = state,
                ink = ink,
                onSeekTo = actions.onSeekTo,
                onShowSongInfo = { actions.onShowSongInfo(song) }
            )

            VinylStudioTransportRow(
                playbackState = playbackState,
                ink = ink,
                onToggleShuffle = { haptics.tick(); actions.onToggleShuffle() },
                onPrevious = { haptics.click(); actions.onPrevious() },
                onPlayPause = { haptics.click(); actions.onPlayPause() },
                onNext = { haptics.click(); actions.onNext() },
                onCycleRepeat = { haptics.tick(); actions.onCycleRepeat() }
            )
        }

        VinylStudioUtilityRow(
            hasLyrics = lyrics.hasLyrics,
            sleepActive = playbackState.sleepTimer.isActive,
            ink = ink,
            onShowLyrics = { state.showLyrics = true },
            onAddToPlaylist = { actions.onAddToPlaylist(song) },
            onShowQueue = { state.showQueueSheet = true },
            onShowSleep = { state.showSleepTimer = true }
        )
    }
}

@Composable
private fun VinylStudioProgressSection(
    song: Song,
    playbackState: PlaybackUiState,
    smoothPositionMs: Long,
    progressBarStyle: ProgressBarStyle,
    state: FullPlayerUiState,
    ink: PlayerInkPalette,
    onSeekTo: (Long) -> Unit,
    onShowSongInfo: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        val duration = playbackState.durationMs.coerceAtLeast(1L)
        val progress = if (state.isSeeking) state.seekSliderValue else (smoothPositionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        val displayPosMs = if (state.isSeeking) (state.seekSliderValue * duration).toLong() else smoothPositionMs

        PlayerProgressBarSwitch(
            songId = song.id,
            style = progressBarStyle,
            progress = progress,
            isPlaying = playbackState.isPlaying,
            activeColor = ink.activeTint,
            inactiveColor = ink.primary.copy(alpha = 0.20f),
            thumbColor = ink.primary,
            autoMixWindowFraction = if (playbackState.isAutoMixing) 0.08f else 0f,
            onSeekChange = state::startSeek,
            onSeekFinish = { state.finishSeek(duration, onSeekTo) }
        )

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = FormatUtils.formatDuration(displayPosMs),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontFeatureSettings = "tnum"),
                color = ink.muted
            )
            val rightLabel = if (state.showRemainingTime) {
                "-${FormatUtils.formatDuration((duration - displayPosMs).coerceAtLeast(0L))}"
            } else FormatUtils.formatDuration(duration)
            Text(
                text = rightLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontFeatureSettings = "tnum"),
                color = ink.muted,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { state.showRemainingTime = !state.showRemainingTime }
            )
        }
    }
}

@Composable
private fun VinylStudioTransportRow(
    playbackState: PlaybackUiState,
    ink: PlayerInkPalette,
    onToggleShuffle: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onCycleRepeat: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .pressableScale(pressedScale = 0.85f)
                .clickable(onClick = onToggleShuffle),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Shuffle,
                contentDescription = "Shuffle",
                tint = if (playbackState.shuffleEnabled) ink.activeTint else ink.muted,
                modifier = Modifier.size(22.dp)
            )
        }

        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .pressableScale(pressedScale = 0.84f)
                .clickable(onClick = onPrevious),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = ink.primary, modifier = Modifier.size(38.dp))
        }

        Surface(
            onClick = onPlayPause,
            shape = CircleShape,
            color = ink.playBtnBg,
            shadowElevation = 10.dp,
            modifier = Modifier
                .size(72.dp)
                .pressableScale(pressedScale = 0.89f)
        ) {
            Box(contentAlignment = Alignment.Center) {
                AnimatedPlayPauseGlyph(
                    isPlaying = playbackState.isPlaying,
                    tint = ink.playBtnFg,
                    size = 38.dp
                )
            }
        }

        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .pressableScale(pressedScale = 0.84f)
                .clickable(onClick = onNext),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = ink.primary, modifier = Modifier.size(38.dp))
        }

        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .pressableScale(pressedScale = 0.85f)
                .clickable(onClick = onCycleRepeat),
            contentAlignment = Alignment.Center
        ) {
            val repeatIcon = if (playbackState.repeatMode == RepeatModeState.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat
            val repeatTint = if (playbackState.repeatMode != RepeatModeState.OFF) ink.activeTint else ink.muted
            Icon(repeatIcon, contentDescription = "Repeat mode", tint = repeatTint, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun VinylStudioUtilityRow(
    hasLyrics: Boolean,
    sleepActive: Boolean,
    ink: PlayerInkPalette,
    onShowLyrics: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onShowQueue: () -> Unit,
    onShowSleep: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularPlayerUtilityButton(
            icon = com.nivak.player.ui.components.NivakModernIcons.Lyrics,
            contentDescription = "Lyrics",
            isActive = hasLyrics,
            bg = ink.glassBtnBg,
            border = ink.glassBtnBorder,
            fg = ink.primary,
            activeBg = ink.activeTint.copy(alpha = 0.24f),
            onClick = onShowLyrics
        )
        CircularPlayerUtilityButton(
            icon = Icons.Rounded.Add,
            contentDescription = "Add to playlist",
            isActive = false,
            bg = ink.glassBtnBg,
            border = ink.glassBtnBorder,
            fg = ink.primary,
            activeBg = ink.glassBtnBg,
            onClick = onAddToPlaylist
        )
        val uiState = LocalFullPlayerUiState.current
        CircularPlayerUtilityButton(
            icon = com.nivak.player.ui.components.NivakModernIcons.Queue,
            contentDescription = "Queue",
            isActive = false,
            bg = ink.glassBtnBg,
            border = ink.glassBtnBorder,
            fg = ink.primary,
            activeBg = ink.glassBtnBg,
            onClick = onShowQueue,
            modifier = Modifier.onGloballyPositioned { coords ->
                uiState?.queueAnchorInRoot = coords.boundsInRoot().center
            }
        )
        CircularPlayerUtilityButton(
            icon = com.nivak.player.ui.components.NivakModernIcons.SleepTimer,
            contentDescription = "Sleep timer",
            isActive = sleepActive,
            bg = ink.glassBtnBg,
            border = ink.glassBtnBorder,
            fg = ink.primary,
            activeBg = ink.activeTint.copy(alpha = 0.24f),
            onClick = onShowSleep,
            modifier = Modifier.onGloballyPositioned { coords ->
                uiState?.sleepTimerAnchorInRoot = coords.boundsInRoot().center
            }
        )
    }
}

@Composable
private fun FullPlayerOverlays(
    song: Song,
    playbackState: PlaybackUiState,
    lyrics: LyricsData,
    settings: PlayerSettings,
    actions: PlayerActions,
    state: FullPlayerUiState,
    accent: Color,
    secondaryAccent: Color,
    fallbackColors: List<Color>
) {
    val haptics = rememberNivakHaptics()

    AnimatedVisibility(
        visible = state.expandedArtModal,
        enter = fadeIn(tween(240)) + scaleIn(initialScale = 0.88f, animationSpec = NivakMotion.SoftSpring),
        exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.90f, animationSpec = tween(160))
    ) {
        CompositionLocalProvider(
            LocalMotionCanvasPolicy provides MotionCanvasPolicy(
                allowMobileData = settings.animatedArtworkOnMobileData,
                isVisible = state.expandedArtModal,
                spotifyEnabled = settings.spotifyCanvasEnabled,
                prioritizeSpotify = settings.spotifyCanvasPrioritize,
                forceOriginalThumbnail = song.id in playbackState.originalThumbnailSongIds
            )
        ) {
            ExpandedArtworkOverlay(
                song = song,
                playbackState = playbackState,
                animatedArtworkEnabled = settings.anyMotionArtworkEnabled && (song.id !in playbackState.originalThumbnailSongIds),
                accentColor = accent,
                fallbackColors = fallbackColors,
                onDismiss = { state.expandedArtModal = false },
                onPlayPause = { haptics.click(); actions.onPlayPause() },
                onNext = { haptics.click(); actions.onNext() },
                onPrevious = { haptics.click(); actions.onPrevious() }
            )
        }
    }
}

@Composable
private fun FullPlayerDialogs(
    song: Song,
    playbackState: PlaybackUiState,
    settings: PlayerSettings,
    actions: PlayerActions,
    state: FullPlayerUiState
) {
    val context = LocalContext.current
    val tokens = NivakThemeTokens.colors
    val haptics = rememberNivakHaptics()

    val deleteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            actions.onSongDeletedFromSystem(song.id)
        }
    }

    if (state.showThemePicker) {
        PlayerThemePickerDialog(
            selected = settings.playerTheme,
            onSelect = { style ->
                haptics.click()
                actions.onSelectPlayerTheme(style)
                state.showThemePicker = false
            },
            onDismiss = { state.showThemePicker = false }
        )
    }

    if (state.showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { state.showDeleteConfirm = false },
            containerColor = tokens.dialogBg,
            title = { Text("Delete song from device?", color = tokens.textPrimary) },
            text = { Text("This will permanently delete \"${song.title}\" from your storage.", color = tokens.textSecondary) },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.showDeleteConfirm = false
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            runCatching {
                                val pi = MediaStore.createDeleteRequest(
                                    context.contentResolver,
                                    listOf(Uri.parse(song.contentUri))
                                )
                                deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                            }.onFailure {
                                actions.onDeleteSongLegacy(song)
                            }
                        } else {
                            actions.onDeleteSongLegacy(song)
                        }
                    }
                ) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { state.showDeleteConfirm = false }) { Text("Cancel", color = tokens.textSecondary) }
            }
        )
    }
}

/**
 * Apple Music-style Immersive Player Layout with in-place morph between
 * full-bleed edge-to-edge artwork and centered rounded-square card.
 */
@Composable
private fun ImmersivePlayerLayout(
    song: Song,
    playbackState: PlaybackUiState,
    smoothPositionMs: Long,
    lyrics: LyricsData,
    artworkColors: List<Color>,
    musicChangeTransition: com.nivak.player.domain.model.MusicChangeTransition,
    progressBarStyle: ProgressBarStyle,
    animatedArtworkEnabled: Boolean,
    useAppleMusicCovers: Boolean = true,
    spotifyCanvasEnabled: Boolean = false,
    autoHideCanvasControls: Boolean = true,
    startInCardMode: Boolean,
    showAnimatedBackdrop: Boolean,
    isDarkSurface: Boolean,
    isSeeking: Boolean,
    seekSliderValue: Float,
    showRemainingTime: Boolean,
    onToggleMenu: (Boolean) -> Unit,
    onToggleRemaining: () -> Unit,
    onSeekChange: (Float) -> Unit,
    onSeekFinish: (Long) -> Unit,
    onMinimize: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleLike: () -> Unit,
    downloadingSongKeys: Set<String> = emptySet(),
    downloadedSongKeys: Set<String> = emptySet(),
    onDownloadSong: () -> Unit = {},
    onShowLyrics: () -> Unit,
    onShowQueue: () -> Unit,
    onShowAudioOutput: () -> Unit,
    onShowSongInfo: () -> Unit,
    onGoToArtist: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val haptics = rememberNivakHaptics()

    val bgTop by animateColorAsState(artworkColors[0], tween(1100), label = "imm_top")
    val bgMid by animateColorAsState(artworkColors[1], tween(1100), label = "imm_mid")
    val bgBot by animateColorAsState(artworkColors[3], tween(1100), label = "imm_bot")

    var isCardMode by remember(startInCardMode) { mutableStateOf(startInCardMode) }
    var cardRevealNonce by remember { mutableStateOf(0) }
    var isCanvasVideoActive by remember(song.id) { mutableStateOf(false) }
    var canvasControlsVisible by remember(song.id) { mutableStateOf(true) }
    var canvasTouchNonce by remember(song.id) { mutableStateOf(0L) }
    val showHiddenControlsTapGuard = !isCardMode && !canvasControlsVisible

    // Auto-hide controls after 5s only when Auto-hide is ON and Spotify Canvas is looping.
    // When Auto-hide is OFF, controls remain visible until the user explicitly taps the artwork.
    LaunchedEffect(
        canvasControlsVisible,
        canvasTouchNonce,
        autoHideCanvasControls,
        spotifyCanvasEnabled,
        isCanvasVideoActive,
        isCardMode,
        isSeeking,
        playbackState.isPlaying
    ) {
        if (!spotifyCanvasEnabled || !isCanvasVideoActive || isCardMode) {
            canvasControlsVisible = true
            return@LaunchedEffect
        }
        if (
            canvasControlsVisible &&
            autoHideCanvasControls &&
            !isSeeking &&
            playbackState.isPlaying
        ) {
            delay(5_000L)
            canvasControlsVisible = false
        }
    }

    // Automatically morph back from rounded-corner square card to full-bleed immersive
    // after a short pause (matching the reference video rhythm: ~3 seconds).
    LaunchedEffect(isCardMode, cardRevealNonce, startInCardMode) {
        if (!startInCardMode && isCardMode) {
            delay(3000L)
            isCardMode = false
        }
    }

    val morphProgress by animateFloatAsState(
        targetValue = if (isCardMode) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 240f),
        label = "imm_morph_progress"
    )
    val fullscreenProgress by animateFloatAsState(
        targetValue = if (!isCardMode && !canvasControlsVisible) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 195f),
        label = "imm_canvas_fullscreen"
    )
    val t = morphProgress.coerceIn(0f, 1f)
    val fs = fullscreenProgress.coerceIn(0f, 1f)
    val cardHorizontalPad = lerp(0.dp, 26.dp, t)
    val cardCorner = lerp(0.dp, 26.dp, t)
    val cardShadow = lerp(0.dp, 22.dp, t)
    val fadeStrength = ((1f - t) * (1f - fs)).coerceIn(0f, 1f)
    val fallbackColors = remember(song.title, song.artist) { fallbackGradientColors("${song.title}-${song.artist}") }
    val statusTop: Dp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (showHiddenControlsTapGuard) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        canvasControlsVisible = true
                        canvasTouchNonce++
                    }
                } else Modifier
            )
            .background(
                if (showAnimatedBackdrop || isDarkSurface) {
                    Brush.verticalGradient(listOf(bgTop, bgMid, bgBot))
                } else {
                    Brush.verticalGradient(
                        listOf(
                            bgTop.copy(alpha = 0.30f),
                            bgMid.copy(alpha = 0.16f),
                            tokens.background
                        )
                    )
                }
            )
    ) {
        val isLandscape = maxWidth > maxHeight
        val landArtSize = minOf(maxHeight - 76.dp, maxWidth * 0.40f).coerceAtLeast(120.dp)
        val fullArtworkHeight = maxHeight * 0.59f
        val maxSquare = (maxHeight * 0.56f).coerceAtLeast(100.dp)
        val squareArtworkSize = (maxWidth - 52.dp).coerceIn(minOf(180.dp, maxSquare), maxSquare)
        val stageTopPad = lerp(0.dp, statusTop + 68.dp, t)
        val baseStageHeight = lerp(fullArtworkHeight, squareArtworkSize, t)
        val stageHeight = lerp(baseStageHeight, maxHeight, fs)

        if (showAnimatedBackdrop) {
            AnimatedFluidArtworkBackdrop(
                artworkUri = song.artworkUri,
                fallbackColors = fallbackColors,
                isAnimating = true,
                isDark = isDarkSurface,
                darkenOverlay = if (isDarkSurface) 0.14f else 0.06f
            )
        } else if (!isDarkSurface) {
            Box(modifier = Modifier.fillMaxSize().background(tokens.background))
        } else {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black))
        }

        val deckInk = if (isDarkSurface) Color.White else Color(0xFF111318)

        if (isLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Column(
                    modifier = Modifier.weight(0.45f).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(landArtSize)
                            .playerSharedBounds("player_art_${song.id}")
                            .shadow(18.dp, RoundedCornerShape(22.dp), ambientColor = bgTop.copy(alpha = 0.4f))
                            .clip(RoundedCornerShape(22.dp))
                    ) {
                        TransitioningArtworkStage(
                            song = song,
                            transition = musicChangeTransition,
                            direction = playbackState.transitionDirection,
                            transitionNonce = playbackState.transitionNonce,
                            shape = RoundedCornerShape(22.dp),
                            accentColor = bgTop,
                            cornerRadius = 22.dp,
                            modifier = Modifier.fillMaxSize()
                        ) { current ->
                            Box(modifier = Modifier.fillMaxSize()) {
                                AlbumArt(
                                    artworkUri = current.artworkUri,
                                    seed = "${current.title}-${current.artist}",
                                    shape = RoundedCornerShape(22.dp),
                                    iconSize = 64.dp,
                                    crossfade = false,
                                    useRotatingDiscFallback = current.contentUri.startsWith("tdlib://"),
                                    isPlaying = playbackState.isPlaying,
                                    modifier = Modifier.fillMaxSize()
                                )
                                AnimatedArtworkOverlay(
                                    artist = current.artist,
                                    title = current.title,
                                    album = current.album,
                                    enabled = animatedArtworkEnabled && current.id == song.id,
                                    useAppleMusic = useAppleMusicCovers,
                                    durationMs = current.durationMs,
                                    isPlaying = playbackState.isPlaying
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    AudioQualityBadge(
                        quality = song.qualityInfo,
                        isUpgrading = playbackState.isUpgradingQuality,
                        contentColorOverride = deckInk.copy(alpha = 0.85f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onShowSongInfo)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(0.55f).fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    ImmersiveHeader(
                        song = song,
                        isAutoMixing = playbackState.isAutoMixing,
                        isCardMode = true,
                        isDarkSurface = isDarkSurface,
                        onMinimize = onMinimize,
                        onToggleMenu = { onToggleMenu(true) }
                    )
                    ImmersiveControlsDeck(
                        song = song,
                        playbackState = playbackState,
                        smoothPositionMs = smoothPositionMs,
                        hasLyrics = lyrics.hasLyrics,
                        progressBarStyle = progressBarStyle,
                        isSeeking = isSeeking,
                        seekSliderValue = seekSliderValue,
                        showRemainingTime = showRemainingTime,
                        isDarkSurface = isDarkSurface,
                        onToggleRemaining = onToggleRemaining,
                        onSeekChange = onSeekChange,
                        onSeekFinish = onSeekFinish,
                        onPlayPause = onPlayPause,
                        onNext = onNext,
                        onPrevious = onPrevious,
                        onToggleLike = onToggleLike,
                        downloadingSongKeys = downloadingSongKeys,
                        downloadedSongKeys = downloadedSongKeys,
                        onDownloadSong = onDownloadSong,
                        onShowLyrics = onShowLyrics,
                        onShowQueue = onShowQueue,
                        onShowAudioOutput = onShowAudioOutput,
                        onShowSongInfo = onShowSongInfo,
                        onGoToArtist = onGoToArtist
                    )
                }
            }
        } else {
            val controlsAlpha = (1f - fs * 1.48f).coerceIn(0f, 1f)
            val miniFooterAlpha = ((fs - 0.14f) / 0.86f).coerceIn(0f, 1f)
            ImmersiveArtworkStage(
                song = song,
                playbackState = playbackState,
                musicChangeTransition = musicChangeTransition,
                animatedArtworkEnabled = animatedArtworkEnabled,
                useAppleMusicCovers = useAppleMusicCovers,
                isCardMode = isCardMode,
                cardHorizontalPad = cardHorizontalPad.coerceAtLeast(0.dp),
                cardTopPad = stageTopPad.coerceAtLeast(0.dp),
                stageHeight = stageHeight.coerceAtLeast(120.dp),
                cardCorner = cardCorner.coerceAtLeast(0.dp),
                cardShadow = cardShadow.coerceAtLeast(0.dp),
                fadeStrength = fadeStrength,
                bgTop = bgTop,
                onVideoActiveChange = { active -> isCanvasVideoActive = active },
                onToggleCardMode = {
                    haptics.tick()
                    canvasTouchNonce++
                    if (!canvasControlsVisible) {
                        canvasControlsVisible = true
                    } else if (spotifyCanvasEnabled && isCanvasVideoActive && !isCardMode) {
                        canvasControlsVisible = false
                    } else if (!isCardMode) {
                        isCardMode = true
                        cardRevealNonce++
                    } else {
                        isCardMode = false
                    }
                }
            )

            // Fullscreen Canvas mini footer: original thumbnail + song title + artist glide smoothly into the bottom
            if (fs > 0.01f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                        .graphicsLayer {
                            alpha = miniFooterAlpha
                            translationY = -(38.dp.toPx()) * (1f - fs)
                            val sc = 0.93f + 0.07f * fs
                            scaleX = sc
                            scaleY = sc
                        }
                ) {
                    FullscreenCanvasMiniTrackBar(
                        song = song,
                        scaleFraction = miniFooterAlpha,
                        onTapRestore = {
                            haptics.tick()
                            canvasControlsVisible = true
                            canvasTouchNonce++
                        }
                    )
                }
            }

            if (controlsAlpha > 0.01f || canvasControlsVisible) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = controlsAlpha
                            translationY = 22.dp.toPx() * fs
                        }
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ImmersiveHeader(
                        song = song,
                        isAutoMixing = playbackState.isAutoMixing,
                        isCardMode = isCardMode,
                        isDarkSurface = isDarkSurface,
                        onMinimize = onMinimize,
                        onToggleMenu = { canvasTouchNonce++; onToggleMenu(true) }
                    )

                    Spacer(modifier = Modifier.weight(1f))

                    // Sound quality badge directly under the thumbnail across Immersive & Minimal OLED
                    AudioQualityBadge(
                        quality = song.qualityInfo,
                        isUpgrading = playbackState.isUpgradingQuality,
                        contentColorOverride = deckInk.copy(alpha = 0.88f),
                        modifier = Modifier
                            .padding(bottom = 2.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = canvasControlsVisible, onClick = onShowSongInfo)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )

                    ImmersiveControlsDeck(
                        song = song,
                        playbackState = playbackState,
                        smoothPositionMs = smoothPositionMs,
                        hasLyrics = lyrics.hasLyrics,
                        progressBarStyle = progressBarStyle,
                        isSeeking = isSeeking,
                        seekSliderValue = seekSliderValue,
                        showRemainingTime = showRemainingTime,
                        isDarkSurface = isDarkSurface,
                        onToggleRemaining = { canvasTouchNonce++; onToggleRemaining() },
                        onSeekChange = { canvasTouchNonce++; onSeekChange(it) },
                        onSeekFinish = { canvasTouchNonce++; onSeekFinish(it) },
                        onPlayPause = { canvasTouchNonce++; onPlayPause() },
                        onNext = { canvasTouchNonce++; onNext() },
                        onPrevious = { canvasTouchNonce++; onPrevious() },
                        onToggleLike = { canvasTouchNonce++; onToggleLike() },
                        downloadingSongKeys = downloadingSongKeys,
                        downloadedSongKeys = downloadedSongKeys,
                        onDownloadSong = { canvasTouchNonce++; onDownloadSong() },
                        onShowLyrics = onShowLyrics,
                        onShowQueue = { canvasTouchNonce++; onShowQueue() },
                        onShowAudioOutput = { canvasTouchNonce++; onShowAudioOutput() },
                        onShowSongInfo = onShowSongInfo,
                        onGoToArtist = onGoToArtist
                    )
                }
            }
        }
    }
}

@Composable
private fun FullscreenCanvasMiniTrackBar(
    song: Song,
    scaleFraction: Float,
    onTapRestore: () -> Unit
) {
    val thumbScale = 0.74f + 0.26f * scaleFraction.coerceIn(0f, 1f)
    val textShadow = Shadow(
        color = Color.Black.copy(alpha = 0.75f),
        offset = Offset(0f, 2f),
        blurRadius = 10f
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.Black.copy(alpha = 0.42f))
            .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(18.dp))
            .clickable(onClick = onTapRestore)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumArt(
            artworkUri = song.artworkUri,
            seed = "${song.title}-${song.artist}",
            shape = RoundedCornerShape(10.dp),
            iconSize = 22.dp,
            crossfade = false,
            useRotatingDiscFallback = song.contentUri.startsWith("tdlib://"),
            isPlaying = false,
            modifier = Modifier
                .size(46.dp)
                .graphicsLayer {
                    scaleX = thumbScale
                    scaleY = thumbScale
                }
                .shadow(8.dp, RoundedCornerShape(10.dp))
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    shadow = textShadow
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.basicMarquee()
            )
            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodySmall.copy(shadow = textShadow),
                color = Color.White.copy(alpha = 0.80f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ImmersiveArtworkStage(
    song: Song,
    playbackState: PlaybackUiState,
    musicChangeTransition: com.nivak.player.domain.model.MusicChangeTransition,
    animatedArtworkEnabled: Boolean,
    useAppleMusicCovers: Boolean = true,
    isCardMode: Boolean = false,
    cardHorizontalPad: Dp,
    cardTopPad: Dp,
    stageHeight: Dp,
    cardCorner: Dp,
    cardShadow: Dp,
    fadeStrength: Float,
    bgTop: Color,
    onVideoActiveChange: (Boolean) -> Unit = {},
    onToggleCardMode: () -> Unit
) {
    // Seamless multi-stop alpha dissolve so the artwork melts straight into the live swirling
    // backdrop with ZERO hard horizontal seam (matching Obsidian Music's DstIn fade).
    val f = fadeStrength.coerceIn(0f, 1f)
    val artworkFadeBrush = remember(f) {
        Brush.verticalGradient(
            0.00f to Color.Black,
            0.40f to Color.Black,
            0.56f to Color.Black.copy(alpha = 1f - 0.16f * f),
            0.71f to Color.Black.copy(alpha = 1f - 0.48f * f),
            0.84f to Color.Black.copy(alpha = 1f - 0.78f * f),
            0.94f to Color.Black.copy(alpha = 1f - 0.95f * f),
            1.00f to Color.Black.copy(alpha = 1f - f)
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = cardHorizontalPad, end = cardHorizontalPad, top = cardTopPad)
            .height(stageHeight)
            .playerSharedBounds("player_art_${song.id}")
            .shadow(
                elevation = cardShadow,
                shape = RoundedCornerShape(cardCorner),
                ambientColor = bgTop.copy(alpha = 0.45f),
                spotColor = Color.Black.copy(alpha = 0.55f)
            )
            .clip(RoundedCornerShape(cardCorner))
            .then(
                if (f > 0.02f) Modifier.fadingEdge(artworkFadeBrush) else Modifier
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onToggleCardMode
            )
    ) {
        TransitioningArtworkStage(
            song = song,
            transition = musicChangeTransition,
            direction = playbackState.transitionDirection,
            transitionNonce = playbackState.transitionNonce,
            shape = RoundedCornerShape(cardCorner),
            accentColor = bgTop,
            cornerRadius = cardCorner,
            modifier = Modifier.fillMaxSize()
        ) { current ->
            Box(modifier = Modifier.fillMaxSize()) {
                AlbumArt(
                    artworkUri = current.artworkUri,
                    seed = "${current.title}-${current.artist}",
                    shape = RoundedCornerShape(cardCorner),
                    iconSize = 96.dp,
                    crossfade = false,
                    useRotatingDiscFallback = current.contentUri.startsWith("tdlib://"),
                    isPlaying = playbackState.isPlaying,
                    modifier = Modifier.fillMaxSize()
                )
                AnimatedArtworkOverlay(
                    artist = current.artist,
                    title = current.title,
                    album = current.album,
                    enabled = animatedArtworkEnabled && current.id == song.id,
                    useAppleMusic = useAppleMusicCovers,
                    durationMs = current.durationMs,
                    isPlaying = playbackState.isPlaying,
                    preferTallAspect = !isCardMode,
                    onVideoActiveChange = onVideoActiveChange
                )
            }
        }
        if (f > 0.05f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.45f * f), Color.Transparent)
                        )
                    )
            )
        }
    }
}

@Composable
private fun ImmersiveHeader(
    song: Song,
    isAutoMixing: Boolean,
    isCardMode: Boolean,
    isDarkSurface: Boolean,
    onMinimize: () -> Unit,
    onToggleMenu: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val inkPrimary = if (isDarkSurface) Color.White else tokens.textPrimary
    val inkSub = if (isDarkSurface) Color.White.copy(alpha = 0.78f) else tokens.textSecondary
    val iconSurface = if (isDarkSurface) Color.Black.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.08f)
    val iconBorder = if (isDarkSurface) Color.White.copy(alpha = 0.20f) else Color.Black.copy(alpha = 0.10f)
    val uiState = LocalFullPlayerUiState.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isCardMode) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(iconSurface)
                    .border(0.75.dp, iconBorder, CircleShape)
                    .pressableScale(pressedScale = 0.88f)
                    .clickable(onClick = onMinimize),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Minimize", tint = inkPrimary, modifier = Modifier.size(22.dp))
            }
        } else {
            Spacer(modifier = Modifier.size(36.dp))
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onMinimize
                )
        ) {
            Box(
                modifier = Modifier
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(inkPrimary.copy(alpha = 0.72f))
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = if (isAutoMixing) "AutoMixing" else song.album.ifBlank { "Playing from Library" },
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = inkSub,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Top-right three-dot menu button (also exposes Sleep Timer bar inside)
        Box(
            modifier = Modifier
                .size(36.dp)
                .onGloballyPositioned { coords ->
                    uiState?.menuAnchorInRoot = coords.boundsInRoot().center
                }
                .clip(CircleShape)
                .background(iconSurface)
                .border(0.75.dp, iconBorder, CircleShape)
                .pressableScale(pressedScale = 0.88f)
                .clickable(onClick = onToggleMenu),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.MoreHoriz, contentDescription = "Options", tint = inkPrimary, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun ImmersiveControlsDeck(
    song: Song,
    playbackState: PlaybackUiState,
    smoothPositionMs: Long,
    hasLyrics: Boolean,
    progressBarStyle: ProgressBarStyle,
    isSeeking: Boolean,
    seekSliderValue: Float,
    showRemainingTime: Boolean,
    isDarkSurface: Boolean = true,
    onToggleRemaining: () -> Unit,
    onSeekChange: (Float) -> Unit,
    onSeekFinish: (Long) -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleLike: () -> Unit,
    downloadingSongKeys: Set<String> = emptySet(),
    downloadedSongKeys: Set<String> = emptySet(),
    onDownloadSong: () -> Unit = {},
    onShowLyrics: () -> Unit,
    onShowQueue: () -> Unit,
    onShowAudioOutput: () -> Unit,
    onShowSongInfo: () -> Unit,
    onGoToArtist: () -> Unit
) {
    val context = LocalContext.current
    val outputDeviceLabel = remember(playbackState.isPlaying, song.id, playbackState.preferredOutputDeviceId) {
        resolveAudioOutputRoutes(context, playbackState.preferredOutputDeviceId).currentDevice.name
    }
    val ink = if (isDarkSurface) Color.White else Color(0xFF111318)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedContent(
                targetState = song,
                contentKey = { it.id },
                transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(180)) },
                label = "imm_meta",
                modifier = Modifier.weight(1f)
            ) { current ->
                val titleSharedMod = if (current.id == song.id) Modifier.playerSharedBounds("player_title_${current.id}") else Modifier
                val artistSharedMod = if (current.id == song.id) Modifier.playerSharedBounds("player_artist_${current.id}") else Modifier
                Column {
                    Text(
                        text = current.title,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = titleSharedMod.basicMarquee()
                    )
                    Text(
                        text = current.artist,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Normal,
                        color = ink.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = artistSharedMod.clickable(onClick = onGoToArtist)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (song.folderPath.startsWith("bitchord://") || song.folderPath.startsWith("ytmusic://")) {
                    val isDownloading = song.folderPath in downloadingSongKeys
                    val isDownloaded = song.folderPath in downloadedSongKeys
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .pressableScale(pressedScale = 0.86f)
                            .clickable(enabled = !isDownloading, onClick = onDownloadSong),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            isDownloading -> androidx.compose.material3.CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = ink
                            )
                            isDownloaded -> Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Downloaded",
                                tint = Color(0xFF34D399),
                                modifier = Modifier.size(21.dp)
                            )
                            else -> Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Download highest quality",
                                tint = ink.copy(alpha = 0.88f),
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .pressableScale(pressedScale = 0.86f)
                        .clickable(onClick = onToggleLike),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (song.isLiked) com.nivak.player.ui.components.NivakModernIcons.HeartFilled else com.nivak.player.ui.components.NivakModernIcons.HeartOutline,
                        contentDescription = "Like",
                        tint = if (song.isLiked) Color(0xFFFF4D6D) else ink.copy(alpha = 0.90f),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .playerSharedBounds("player_controls_${song.id}"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                val duration = playbackState.durationMs.coerceAtLeast(1L)
                val progress = if (isSeeking) seekSliderValue else (smoothPositionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                val displayPosMs = if (isSeeking) (seekSliderValue * duration).toLong() else smoothPositionMs

                PlayerProgressBarSwitch(
                    songId = song.id,
                    style = progressBarStyle,
                    progress = progress,
                    isPlaying = playbackState.isPlaying,
                    activeColor = ink.copy(alpha = 0.95f),
                    inactiveColor = ink.copy(alpha = 0.26f),
                    thumbColor = ink,
                    autoMixWindowFraction = if (playbackState.isAutoMixing) 0.08f else 0f,
                    useThickerTrack = true,
                    onSeekChange = onSeekChange,
                    onSeekFinish = { onSeekFinish(duration) }
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = FormatUtils.formatDuration(displayPosMs),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                        color = ink.copy(alpha = 0.68f)
                    )
                    val rightText = if (showRemainingTime) "-${FormatUtils.formatDuration((duration - displayPosMs).coerceAtLeast(0L))}"
                    else FormatUtils.formatDuration(duration)
                    Text(
                        text = rightText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                        color = ink.copy(alpha = 0.68f),
                        modifier = Modifier.clickable(onClick = onToggleRemaining)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(CircleShape)
                        .pressableScale(pressedScale = 0.84f)
                        .clickable(onClick = onPrevious),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = com.nivak.player.ui.components.NivakModernIcons.TransportPrev,
                        contentDescription = "Previous",
                        tint = ink,
                        modifier = Modifier.size(44.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(78.dp)
                        .clip(CircleShape)
                        .pressableScale(pressedScale = 0.86f)
                        .clickable(onClick = onPlayPause),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedPlayPauseGlyph(isPlaying = playbackState.isPlaying, tint = ink, size = 54.dp)
                }
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(CircleShape)
                        .pressableScale(pressedScale = 0.84f)
                        .clickable(onClick = onNext),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = com.nivak.player.ui.components.NivakModernIcons.TransportNext,
                        contentDescription = "Next",
                        tint = ink,
                        modifier = Modifier.size(44.dp)
                    )
                }
            }
        }

        ImmersiveVolumeRow(ink = ink)

        ImmersiveBottomActions(
            hasLyrics = hasLyrics,
            outputDeviceLabel = outputDeviceLabel,
            ink = ink,
            onShowLyrics = onShowLyrics,
            onShowAudioOutput = onShowAudioOutput,
            onShowQueue = onShowQueue
        )
    }
}

@Composable
private fun ImmersiveVolumeRow(ink: Color = Color.White) {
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
                    modifier = Modifier.height(6.dp),
                    thumbTrackGapSize = 0.dp,
                    colors = SliderDefaults.colors(
                        activeTrackColor = ink.copy(alpha = 0.92f),
                        inactiveTrackColor = ink.copy(alpha = 0.24f)
                    )
                )
            },
            thumb = { Spacer(modifier = Modifier.size(1.dp)) },
            modifier = Modifier.weight(1f).height(22.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, tint = ink.copy(alpha = 0.68f), modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun ImmersiveBottomActions(
    hasLyrics: Boolean,
    outputDeviceLabel: String,
    ink: Color = Color.White,
    onShowLyrics: () -> Unit,
    onShowAudioOutput: () -> Unit,
    onShowQueue: () -> Unit
) {
    val uiState = LocalFullPlayerUiState.current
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
            Box(
                modifier = Modifier
                    .width(68.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .pressableScale(pressedScale = 0.88f)
                    .clickable(onClick = onShowLyrics)
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                val tint = if (hasLyrics) ink else ink.copy(alpha = 0.65f)
                Icon(
                    imageVector = com.nivak.player.ui.components.NivakModernIcons.Lyrics,
                    contentDescription = "Lyrics",
                    tint = tint,
                    modifier = Modifier.size(23.dp)
                )
            }
            Box(
                modifier = Modifier
                    .width(72.dp)
                    .onGloballyPositioned { coords ->
                        uiState?.audioOutputAnchorInRoot = coords.boundsInRoot().center
                    }
                    .clip(RoundedCornerShape(12.dp))
                    .pressableScale(pressedScale = 0.88f)
                    .clickable(onClick = onShowAudioOutput)
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = com.nivak.player.ui.components.NivakModernIcons.AudioOutput,
                    contentDescription = "Audio output",
                    tint = ink.copy(alpha = 0.88f),
                    modifier = Modifier.size(23.dp)
                )
            }
            Box(
                modifier = Modifier
                    .width(68.dp)
                    .onGloballyPositioned { coords ->
                        uiState?.queueAnchorInRoot = coords.boundsInRoot().center
                    }
                    .clip(RoundedCornerShape(12.dp))
                    .pressableScale(pressedScale = 0.88f)
                    .clickable(onClick = onShowQueue)
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = com.nivak.player.ui.components.NivakModernIcons.Queue,
                    contentDescription = "Queue",
                    tint = ink.copy(alpha = 0.88f),
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        Text(
            text = outputDeviceLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
            color = ink.copy(alpha = 0.66f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onShowAudioOutput)
                .padding(horizontal = 10.dp, vertical = 2.dp)
        )
    }
}

/**
 * Crash-proof expanded immersive artwork overlay.
 */
@Composable
private fun ExpandedArtworkOverlay(
    song: Song,
    playbackState: PlaybackUiState,
    animatedArtworkEnabled: Boolean,
    accentColor: Color,
    fallbackColors: List<Color>,
    onDismiss: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit
) {
    var dragY by remember { mutableStateOf(0f) }
    val animY by animateFloatAsState(dragY.coerceAtLeast(0f), NivakMotion.SnappySpring, label = "exp_art_drag")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .offset { IntOffset(0, animY.roundToInt()) }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (dragY > 140f) onDismiss()
                        dragY = 0f
                    },
                    onDragCancel = { dragY = 0f },
                    onVerticalDrag = { _, d -> if (dragY + d >= 0f) dragY += d }
                )
            }
    ) {
        AnimatedFluidArtworkBackdrop(
            artworkUri = song.artworkUri,
            fallbackColors = fallbackColors,
            isAnimating = playbackState.isPlaying,
            isDark = true,
            darkenOverlay = 0.36f
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            val isLandscape = maxWidth > maxHeight
            val artDim = if (isLandscape) {
                minOf(maxHeight - 24.dp, maxWidth * 0.52f).coerceAtLeast(120.dp)
            } else {
                minOf(maxWidth - 8.dp, maxHeight * 0.58f).coerceAtLeast(140.dp)
            }

            if (isLandscape) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(artDim)
                            .shadow(28.dp, RoundedCornerShape(22.dp), ambientColor = accentColor.copy(alpha = 0.4f))
                            .clip(RoundedCornerShape(22.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onDismiss
                            )
                    ) {
                        AlbumArt(
                            artworkUri = song.artworkUri,
                            seed = "${song.title}-${song.artist}",
                            shape = RoundedCornerShape(22.dp),
                            iconSize = 84.dp,
                            useRotatingDiscFallback = song.contentUri.startsWith("tdlib://"),
                            isPlaying = playbackState.isPlaying,
                            modifier = Modifier.fillMaxSize()
                        )
                        AnimatedArtworkOverlay(
                            artist = song.artist,
                            title = song.title,
                            album = song.album,
                            enabled = animatedArtworkEnabled,
                            durationMs = song.durationMs,
                            isPlaying = playbackState.isPlaying
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(song.title, style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(song.artist, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.16f))
                                    .pressableScale(pressedScale = 0.88f)
                                    .clickable(onClick = onDismiss),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close expanded artwork", tint = Color.White, modifier = Modifier.size(19.dp))
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(bottom = 12.dp)
                        ) {
                            Box(
                                modifier = Modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).pressableScale().clickable(onClick = onPrevious),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.SkipPrevious, null, tint = Color.White, modifier = Modifier.size(28.dp))
                            }
                            Box(
                                modifier = Modifier.size(64.dp).clip(CircleShape).background(Color.White).pressableScale().clickable(onClick = onPlayPause),
                                contentAlignment = Alignment.Center
                            ) {
                                AnimatedPlayPauseGlyph(isPlaying = playbackState.isPlaying, tint = Color(0xFF0A0A0D), size = 34.dp)
                            }
                            Box(
                                modifier = Modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).pressableScale().clickable(onClick = onNext),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.SkipNext, null, tint = Color.White, modifier = Modifier.size(28.dp))
                            }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(song.title, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(song.artist, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f))
                                .pressableScale(pressedScale = 0.88f)
                                .clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close expanded artwork", tint = Color.White, modifier = Modifier.size(19.dp))
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(artDim)
                            .shadow(28.dp, RoundedCornerShape(22.dp), ambientColor = accentColor.copy(alpha = 0.4f))
                            .clip(RoundedCornerShape(22.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onDismiss
                            )
                    ) {
                        AlbumArt(
                            artworkUri = song.artworkUri,
                            seed = "${song.title}-${song.artist}",
                            shape = RoundedCornerShape(22.dp),
                            iconSize = 100.dp,
                            useRotatingDiscFallback = song.contentUri.startsWith("tdlib://"),
                            isPlaying = playbackState.isPlaying,
                            modifier = Modifier.fillMaxSize()
                        )
                        AnimatedArtworkOverlay(
                            artist = song.artist,
                            title = song.title,
                            album = song.album,
                            enabled = animatedArtworkEnabled,
                            durationMs = song.durationMs,
                            isPlaying = playbackState.isPlaying
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 12.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).pressableScale().clickable(onClick = onPrevious),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.SkipPrevious, null, tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                        Box(
                            modifier = Modifier.size(64.dp).clip(CircleShape).background(Color.White).pressableScale().clickable(onClick = onPlayPause),
                            contentAlignment = Alignment.Center
                        ) {
                            AnimatedPlayPauseGlyph(isPlaying = playbackState.isPlaying, tint = Color(0xFF0A0A0D), size = 34.dp)
                        }
                        Box(
                            modifier = Modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).pressableScale().clickable(onClick = onNext),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.SkipNext, null, tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlayerProgressBarSwitch(
    songId: Long,
    style: ProgressBarStyle,
    progress: Float,
    isPlaying: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    thumbColor: Color,
    autoMixWindowFraction: Float,
    useThickerTrack: Boolean = false,
    onSeekChange: (Float) -> Unit,
    onSeekFinish: () -> Unit
) {
    when (style) {
        ProgressBarStyle.WAVEFORM -> {
            WaveformProgressBar(
                songId = songId,
                progress = progress,
                activeColor = activeColor,
                inactiveColor = inactiveColor,
                autoMixWindowFraction = autoMixWindowFraction,
                onSeekChange = onSeekChange,
                onSeekFinish = onSeekFinish
            )
        }
        ProgressBarStyle.WAVY -> {
            SquigglyWaveformProgressBar(
                progress = progress,
                isPlaying = isPlaying,
                activeColor = activeColor,
                inactiveColor = inactiveColor,
                thumbColor = thumbColor,
                autoMixWindowFraction = autoMixWindowFraction,
                onSeekChange = onSeekChange,
                onSeekFinish = onSeekFinish
            )
        }
        ProgressBarStyle.LINEAR -> {
            MinimalLinearProgressBar(
                progress = progress,
                activeColor = activeColor,
                trackColor = inactiveColor,
                onSeekChange = onSeekChange,
                onSeekFinish = onSeekFinish
            )
        }
        ProgressBarStyle.STANDARD -> {
            StandardGlowProgressBar(
                progress = progress,
                activeColor = activeColor,
                inactiveColor = inactiveColor,
                thumbColor = thumbColor,
                baseTrackHeight = if (useThickerTrack) 5.dp else 3.5.dp,
                onSeekChange = onSeekChange,
                onSeekFinish = onSeekFinish
            )
        }
        ProgressBarStyle.EQ_SLIDER -> {
            EqualizerProgressBar(
                songId = songId,
                progress = progress,
                isPlaying = isPlaying,
                activeColor = activeColor,
                inactiveColor = inactiveColor,
                thumbColor = thumbColor,
                onSeekChange = onSeekChange,
                onSeekFinish = onSeekFinish
            )
        }
        ProgressBarStyle.HEARTBEAT -> {
            HeartbeatProgressBar(
                progress = progress,
                isPlaying = isPlaying,
                activeColor = activeColor,
                inactiveColor = inactiveColor,
                thumbColor = thumbColor,
                onSeekChange = onSeekChange,
                onSeekFinish = onSeekFinish
            )
        }
        ProgressBarStyle.OSCILLOSCOPE -> {
            OscilloscopeProgressBar(
                songId = songId,
                progress = progress,
                isPlaying = isPlaying,
                activeColor = activeColor,
                inactiveColor = inactiveColor,
                thumbColor = thumbColor,
                onSeekChange = onSeekChange,
                onSeekFinish = onSeekFinish
            )
        }
    }
}

@Composable
private fun StandardGlowProgressBar(
    progress: Float,
    activeColor: Color,
    inactiveColor: Color,
    thumbColor: Color,
    baseTrackHeight: Dp = 3.5.dp,
    onSeekChange: (Float) -> Unit,
    onSeekFinish: () -> Unit
) {
    var dragging by remember { mutableStateOf(false) }
    var tapHighlight by remember { mutableStateOf(false) }
    var tapSeq by remember { mutableStateOf(0) }
    var dragFrac by remember { mutableStateOf(progress) }
    val haptics = rememberNivakHaptics()

    LaunchedEffect(tapSeq) {
        if (tapSeq > 0) {
            tapHighlight = true
            delay(300L)
            tapHighlight = false
        }
    }

    val isInteracting = dragging || tapHighlight
    val glowAlpha by animateFloatAsState(if (isInteracting) 1f else 0f, tween(if (isInteracting) 110 else 320), label = "std_glow")
    val trackHeight by animateDpAsState(if (isInteracting) (baseTrackHeight + 2.dp) else baseTrackHeight, tween(140), label = "std_h")
    val shown = (if (dragging) dragFrac else progress).coerceIn(0f, 1f)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .scrubbableSeekGesture(
                onStart = { frac ->
                    dragging = true
                    haptics.tick()
                    dragFrac = frac
                    onSeekChange(frac)
                },
                onMove = { frac ->
                    dragFrac = frac
                    onSeekChange(frac)
                },
                onEnd = {
                    dragging = false
                    tapSeq++
                    haptics.tick()
                    onSeekFinish()
                },
                onCancel = {
                    dragging = false
                    onSeekFinish()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(28.dp)) {
            val w = size.width
            if (w <= 0f) return@Canvas
            val cy = size.height * 0.5f
            val hPx = trackHeight.toPx()
            val r = CornerRadius(hPx / 2f, hPx / 2f)
            val x = (w * shown).coerceIn(0f, w)

            drawRoundRect(color = inactiveColor, topLeft = Offset(0f, cy - hPx / 2f), size = Size(w, hPx), cornerRadius = r)
            if (glowAlpha > 0.01f && x > 0f) {
                val gh = hPx + 8.dp.toPx() * glowAlpha
                drawRoundRect(
                    color = activeColor.copy(alpha = 0.30f * glowAlpha),
                    topLeft = Offset(0f, cy - gh / 2f),
                    size = Size(x, gh),
                    cornerRadius = CornerRadius(gh / 2f, gh / 2f)
                )
            }
            if (x > 0f) {
                drawRoundRect(color = activeColor, topLeft = Offset(0f, cy - hPx / 2f), size = Size(x, hPx), cornerRadius = r)
            }
            if (glowAlpha > 0.01f) {
                val haloR = 18.dp.toPx()
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(thumbColor.copy(alpha = 0.45f * glowAlpha), thumbColor.copy(alpha = 0.14f * glowAlpha), Color.Transparent),
                        center = Offset(x, cy),
                        radius = haloR
                    ),
                    radius = haloR,
                    center = Offset(x, cy)
                )
            }
            val thumbR = if (dragging) 8.dp.toPx() else if (tapHighlight) 7.dp.toPx() else 5.5.dp.toPx()
            drawCircle(color = thumbColor, radius = thumbR, center = Offset(x, cy))
        }
    }
}

@Composable
private fun MinimalLinearProgressBar(
    progress: Float,
    activeColor: Color,
    trackColor: Color,
    onSeekChange: (Float) -> Unit,
    onSeekFinish: () -> Unit
) {
    var dragging by remember { mutableStateOf(false) }
    var tapHighlight by remember { mutableStateOf(false) }
    var tapSeq by remember { mutableStateOf(0) }
    var dragFrac by remember { mutableStateOf(progress) }
    val haptics = rememberNivakHaptics()

    LaunchedEffect(tapSeq) {
        if (tapSeq > 0) {
            tapHighlight = true
            delay(300L)
            tapHighlight = false
        }
    }

    val isInteracting = dragging || tapHighlight
    val glowAlpha by animateFloatAsState(if (isInteracting) 1f else 0f, tween(if (isInteracting) 110 else 320), label = "lin_glow")
    val trackHeight by animateDpAsState(if (isInteracting) 6.dp else 3.dp, tween(140), label = "bar_h")
    val shown = (if (dragging) dragFrac else progress).coerceIn(0f, 1f)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(26.dp)
            .scrubbableSeekGesture(
                onStart = { frac ->
                    dragging = true
                    haptics.tick()
                    dragFrac = frac
                    onSeekChange(frac)
                },
                onMove = { frac ->
                    dragFrac = frac
                    onSeekChange(frac)
                },
                onEnd = {
                    dragging = false
                    tapSeq++
                    haptics.tick()
                    onSeekFinish()
                },
                onCancel = {
                    dragging = false
                    onSeekFinish()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(26.dp)) {
            val w = size.width
            if (w <= 0f) return@Canvas
            val cy = size.height * 0.5f
            val hPx = trackHeight.toPx()
            val r = CornerRadius(hPx / 2f, hPx / 2f)
            val fillW = (w * shown).coerceIn(0f, w)

            drawRoundRect(color = trackColor, topLeft = Offset(0f, cy - hPx / 2f), size = Size(w, hPx), cornerRadius = r)
            if (glowAlpha > 0.01f && fillW > 0f) {
                val gh = hPx + 10.dp.toPx() * glowAlpha
                drawRoundRect(
                    color = activeColor.copy(alpha = 0.28f * glowAlpha),
                    topLeft = Offset(0f, cy - gh / 2f),
                    size = Size(fillW, gh),
                    cornerRadius = CornerRadius(gh / 2f, gh / 2f)
                )
                val haloR = 16.dp.toPx()
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(activeColor.copy(alpha = 0.45f * glowAlpha), Color.Transparent),
                        center = Offset(fillW, cy),
                        radius = haloR
                    ),
                    radius = haloR,
                    center = Offset(fillW, cy)
                )
            }
            if (fillW > 0f) {
                drawRoundRect(color = activeColor, topLeft = Offset(0f, cy - hPx / 2f), size = Size(fillW, hPx), cornerRadius = r)
            }
        }
    }
}

@Composable
private fun CircularPlayerUtilityButton(
    icon: ImageVector,
    contentDescription: String,
    isActive: Boolean,
    bg: Color,
    border: Color,
    fg: Color,
    activeBg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor by animateColorAsState(if (isActive) activeBg else bg, tween(180), label = "util_bg")
    Box(
        modifier = modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(containerColor)
            .border(0.75.dp, border, CircleShape)
            .pressableScale(pressedScale = 0.88f)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = fg.copy(alpha = if (isActive) 1f else 0.82f),
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * Compact interactive Sleep Timer bar embedded directly inside the three-dot menu.
 */
@Composable
private fun PlayerSleepTimerBar(
    sleepTimer: SleepTimerState,
    onSelectMinutes: (Int) -> Unit,
    onSelectEndOfTrack: () -> Unit,
    onCancelTimer: () -> Unit,
    onOpenCustom: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val fgPrimary = if (tokens.isDark) Color.White else Color(0xFF111318)
    val fgMuted = if (tokens.isDark) Color.White.copy(alpha = 0.66f) else Color(0xFF4B5260)
    val barFill = if (tokens.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.045f)
    val chipFill = if (tokens.isDark) Color.White.copy(alpha = 0.11f) else Color.Black.copy(alpha = 0.06f)

    val statusText = when {
        !sleepTimer.isActive -> "Off"
        sleepTimer.isEndOfTrack -> "End of track"
        else -> FormatUtils.formatDuration(sleepTimer.remainingMillis)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(barFill)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = com.nivak.player.ui.components.NivakModernIcons.SleepTimer,
                    contentDescription = null,
                    tint = if (sleepTimer.isActive) tokens.accent else fgPrimary.copy(alpha = 0.88f),
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Sleep Timer",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = fgPrimary
                )
            }
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall,
                color = if (sleepTimer.isActive) tokens.accent else fgMuted
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val presets = listOf(
                0 to "Off",
                15 to "15m",
                30 to "30m",
                60 to "60m"
            )
            presets.forEach { (mins, label) ->
                val active = (mins == 0 && !sleepTimer.isActive) ||
                    (mins > 0 && sleepTimer.isActive && !sleepTimer.isEndOfTrack &&
                        ((sleepTimer.totalMillis + 30_000L) / 60_000L).toInt() == mins)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (active) tokens.accent.copy(alpha = 0.24f) else chipFill)
                        .border(
                            0.75.dp,
                            if (active) tokens.accent.copy(alpha = 0.65f) else Color.Transparent,
                            RoundedCornerShape(11.dp)
                        )
                        .pressableScale(pressedScale = 0.92f)
                        .clickable {
                            if (mins == 0) onCancelTimer() else onSelectMinutes(mins)
                        }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) tokens.accent else fgPrimary
                    )
                }
            }
            val endActive = sleepTimer.isActive && sleepTimer.isEndOfTrack
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (endActive) tokens.accent.copy(alpha = 0.24f) else chipFill)
                    .border(
                        0.75.dp,
                        if (endActive) tokens.accent.copy(alpha = 0.65f) else Color.Transparent,
                        RoundedCornerShape(11.dp)
                    )
                    .pressableScale(pressedScale = 0.92f)
                    .clickable(onClick = onSelectEndOfTrack)
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "End",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (endActive) FontWeight.Bold else FontWeight.Medium,
                    color = if (endActive) tokens.accent else fgPrimary
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(11.dp))
                    .background(chipFill)
                    .pressableScale(pressedScale = 0.92f)
                    .clickable(onClick = onOpenCustom)
                    .padding(horizontal = 9.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "...",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = fgPrimary
                )
            }
        }
    }
}
