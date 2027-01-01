package com.nivak.player.ui.player

import android.net.Uri
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.nivak.player.domain.model.AppSettings
import com.nivak.player.domain.model.LyricsBackgroundMode
import com.nivak.player.domain.model.LyricsProvider
import com.nivak.player.domain.model.LyricsStyleMode
import com.nivak.player.domain.model.MusicChangeTransition
import com.nivak.player.domain.model.PlaybackPositionState
import com.nivak.player.domain.model.PlayerThemeStyle
import com.nivak.player.domain.model.ProgressBarStyle
import com.nivak.player.domain.model.RepeatModeState
import com.nivak.player.domain.model.Song
import kotlinx.coroutines.flow.StateFlow

/**
 * Stable bundle of visual/playback configuration values consumed by [FullPlayerScreen].
 * Grouping these keeps the composable signature compact and prevents ART DEX register overflow.
 */
@Immutable
data class PlayerSettings(
    val playerTheme: PlayerThemeStyle,
    val lyricsStyle: LyricsStyleMode,
    val lyricsBackgroundMode: LyricsBackgroundMode,
    val progressBarStyle: ProgressBarStyle,
    val musicChangeTransition: MusicChangeTransition,
    val animatedArtworkEnabled: Boolean,
    val animatedArtworkOnMobileData: Boolean = false,
    val spotifyCanvasEnabled: Boolean = false,
    val spotifyCanvasPrioritize: Boolean = false,
    val spotifyCanvasAutoHideControls: Boolean = true,
    val lyricsShareShowLogo: Boolean = true,
    val blurUnfocusedLyrics: Boolean,
    val lyricsOffsetMs: Int,
    val reducedEffects: Boolean,
    val liveBackground: Boolean,
    val wordSyncEnabled: Boolean,
    val autoMixEnabled: Boolean = false,
    val dspSettings: AppSettings? = null,
    val equalizerPresetNames: List<String> = emptyList(),
    val downloadingSongKeys: Set<String> = emptySet(),
    val downloadedSongKeys: Set<String> = emptySet(),
    val isInListenTogetherRoom: Boolean = false,
    val hasListenTogetherUnreadTag: Boolean = false
) {
    val anyMotionArtworkEnabled: Boolean
        get() = animatedArtworkEnabled || spotifyCanvasEnabled
}

/**
 * Stable bundle of callbacks invoked by [FullPlayerScreen] and its child composables.
 */
@Immutable
data class PlayerActions(
    val onSelectPlayerTheme: (PlayerThemeStyle) -> Unit,
    val onToggleAutoMix: () -> Unit = {},
    val onSelectLyricsStyle: (LyricsStyleMode) -> Unit,
    val onSelectLyricsBackgroundMode: (LyricsBackgroundMode) -> Unit,
    val onSetLyricsShareShowLogo: (Boolean) -> Unit = {},
    val onAdjustLyricsOffsetMs: (Int) -> Unit,
    val onMinimize: () -> Unit,
    val onMinimizeDragDelta: (Float) -> Unit = {},
    val onMinimizeDragEnd: (Float) -> Unit = {},
    val onPlayPause: () -> Unit,
    val onNext: () -> Unit,
    val onPrevious: () -> Unit,
    val onSeekTo: (Long) -> Unit,
    val onToggleShuffle: () -> Unit,
    val onCycleRepeat: () -> Unit,
    val onSetRepeatMode: (RepeatModeState) -> Unit = {},
    val onToggleLike: (Long) -> Unit,
    val onDownloadCurrentSong: (Song) -> Unit = {},
    val onRevertToOriginalStream: (Song) -> Unit = {},
    val onRevertToOriginalThumbnail: (Song) -> Unit = {},
    val onRestoreAnimatedCanvas: (Song) -> Unit = {},
    val onPlayNext: (Song) -> Unit,
    val onAddToQueue: (Song) -> Unit,
    val onStartRadio: (Song) -> Unit = {},
    val onSuggestToRoom: (Song) -> Unit = {},
    val onOpenListenTogether: () -> Unit = {},
    val onAddToPlaylist: (Song) -> Unit,
    val onShareSong: (Song) -> Unit = {},
    val onShowSongInfo: (Song) -> Unit,
    val onGoToArtist: (String) -> Unit,
    val onGoToAlbum: (String) -> Unit,
    val onMoveQueueItem: (Int, Int) -> Unit,
    val onRemoveQueueItem: (Int) -> Unit,
    val onClearQueue: () -> Unit = {},
    val onTapQueueIndex: (Int) -> Unit,
    val onLongPressQueueSong: (Song) -> Unit = {},
    val onStartSleepTimerMinutes: (Int) -> Unit,
    val onSetSleepTimerEndOfTrack: () -> Unit,
    val onCancelSleepTimer: () -> Unit,
    val onImportLrc: (Uri) -> Unit,
    val onRefreshLyricsFromLrcLib: () -> Unit,
    val onSelectLyricsSource: (LyricsProvider?) -> Unit = {},
    val onSelectAudioOutputDevice: (Int?) -> Unit = {},
    val onSongDeletedFromSystem: (Long) -> Unit,
    val onDeleteSongLegacy: (Song) -> Unit,
    val onShowMessage: (String) -> Unit
)

/**
 * Local UI state holder for [FullPlayerScreen]. Uses boxed [mutableStateOf] for Float values
 * to avoid ART copy-cat1 verifier issues with high-register MutableFloatState slots.
 */
@Stable
class FullPlayerUiState {
    var menuExpanded by mutableStateOf(false)
    var showLyrics by mutableStateOf(false)
    var showQueueSheet by mutableStateOf(false)
    var showSleepTimer by mutableStateOf(false)
    var showAudioOutput by mutableStateOf(false)
    var showAudioPipeline by mutableStateOf(false)
    var showQualitySheet by mutableStateOf(false)
    var showThemePicker by mutableStateOf(false)
    var showDeleteConfirm by mutableStateOf(false)
    var showRemainingTime by mutableStateOf(true)
    var expandedArtModal by mutableStateOf(false)
    var hasActiveCanvas by mutableStateOf(false)
    var verticalDragOffset by mutableStateOf(0f)
    var isSeeking by mutableStateOf(false)
    var seekSliderValue by mutableStateOf(0f)
    var menuAnchorInRoot by mutableStateOf<Offset?>(null)
    var queueAnchorInRoot by mutableStateOf<Offset?>(null)
    var sleepTimerAnchorInRoot by mutableStateOf<Offset?>(null)
    var audioOutputAnchorInRoot by mutableStateOf<Offset?>(null)
    var audioPipelineAnchorInRoot by mutableStateOf<Offset?>(null)
    var qualityAnchorInRoot by mutableStateOf<Offset?>(null)

    val anyModalOpen: Boolean
        get() = showQueueSheet || menuExpanded || showSleepTimer || showAudioOutput || showAudioPipeline || showQualitySheet

    fun startSeek(value: Float) {
        isSeeking = true
        seekSliderValue = value
    }

    fun finishSeek(durationMs: Long, onSeekTo: (Long) -> Unit) {
        onSeekTo((seekSliderValue * durationMs).toLong())
        isSeeking = false
    }
}

@Composable
fun rememberFullPlayerUiState(): FullPlayerUiState = remember { FullPlayerUiState() }

@Immutable
internal data class PlayerInkPalette(
    val primary: androidx.compose.ui.graphics.Color,
    val secondary: androidx.compose.ui.graphics.Color,
    val muted: androidx.compose.ui.graphics.Color,
    val glassBtnBg: androidx.compose.ui.graphics.Color,
    val glassBtnBorder: androidx.compose.ui.graphics.Color,
    val playBtnBg: androidx.compose.ui.graphics.Color,
    val playBtnFg: androidx.compose.ui.graphics.Color,
    val activeTint: androidx.compose.ui.graphics.Color
)

@Stable
class PlayerMorphAnchors {
    var artRect: Rect = Rect.Zero
    var artCornerDp: Float = 0f
    var titleRect: Rect = Rect.Zero
    var playBtnRect: Rect = Rect.Zero
    var nextBtnRect: Rect = Rect.Zero
    var isImmersiveTheme: Boolean = false
}

val LocalPlayerMorphAnchors = staticCompositionLocalOf<PlayerMorphAnchors?> { null }
val LocalPlayerExpandProgress = staticCompositionLocalOf { 1f }
val LocalPlayerExpandProgressProvider = staticCompositionLocalOf<(() -> Float)> { { 1f } }
val LocalPlaybackPositionFlow = staticCompositionLocalOf<StateFlow<PlaybackPositionState>?> { null }

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }

val LocalPlayerAnimatedScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

@OptIn(ExperimentalSharedTransitionApi::class)
val PlayerLyricsBoundsTransform: BoundsTransform = BoundsTransform { _, _ ->
    spring(dampingRatio = 0.88f, stiffness = 520f)
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.playerSharedBounds(key: String): Modifier {
    val sharedScope = LocalSharedTransitionScope.current ?: return this
    val animatedScope = LocalPlayerAnimatedScope.current ?: return this
    return with(sharedScope) {
        this@playerSharedBounds.sharedBounds(
            sharedContentState = rememberSharedContentState(key = key),
            animatedVisibilityScope = animatedScope,
            boundsTransform = PlayerLyricsBoundsTransform,
            resizeMode = SharedTransitionScope.ResizeMode.ScaleToBounds()
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.playerSharedElement(key: String): Modifier {
    val sharedScope = LocalSharedTransitionScope.current ?: return this
    val animatedScope = LocalPlayerAnimatedScope.current ?: return this
    return with(sharedScope) {
        this@playerSharedElement.sharedElement(
            sharedContentState = rememberSharedContentState(key = key),
            animatedVisibilityScope = animatedScope,
            boundsTransform = PlayerLyricsBoundsTransform
        )
    }
}
