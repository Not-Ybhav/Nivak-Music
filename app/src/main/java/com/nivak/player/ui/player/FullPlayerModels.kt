package com.nivak.player.ui.player

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.nivak.player.domain.model.LyricsBackgroundMode
import com.nivak.player.domain.model.LyricsStyleMode
import com.nivak.player.domain.model.MusicChangeTransition
import com.nivak.player.domain.model.PlayerThemeStyle
import com.nivak.player.domain.model.ProgressBarStyle
import com.nivak.player.domain.model.RepeatModeState
import com.nivak.player.domain.model.Song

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
    val blurUnfocusedLyrics: Boolean,
    val lyricsOffsetMs: Int,
    val reducedEffects: Boolean,
    val liveBackground: Boolean,
    val wordSyncEnabled: Boolean,
    val autoMixEnabled: Boolean = false
)

/**
 * Stable bundle of callbacks invoked by [FullPlayerScreen] and its child composables.
 */
@Immutable
data class PlayerActions(
    val onSelectPlayerTheme: (PlayerThemeStyle) -> Unit,
    val onToggleAutoMix: () -> Unit = {},
    val onSelectLyricsStyle: (LyricsStyleMode) -> Unit,
    val onSelectLyricsBackgroundMode: (LyricsBackgroundMode) -> Unit,
    val onAdjustLyricsOffsetMs: (Int) -> Unit,
    val onMinimize: () -> Unit,
    val onPlayPause: () -> Unit,
    val onNext: () -> Unit,
    val onPrevious: () -> Unit,
    val onSeekTo: (Long) -> Unit,
    val onToggleShuffle: () -> Unit,
    val onCycleRepeat: () -> Unit,
    val onSetRepeatMode: (RepeatModeState) -> Unit = {},
    val onToggleLike: (Long) -> Unit,
    val onPlayNext: (Song) -> Unit,
    val onAddToQueue: (Song) -> Unit,
    val onAddToPlaylist: (Song) -> Unit,
    val onShowSongInfo: (Song) -> Unit,
    val onGoToArtist: (String) -> Unit,
    val onGoToAlbum: (String) -> Unit,
    val onMoveQueueItem: (Int, Int) -> Unit,
    val onRemoveQueueItem: (Int) -> Unit,
    val onClearQueue: () -> Unit = {},
    val onTapQueueIndex: (Int) -> Unit,
    val onStartSleepTimerMinutes: (Int) -> Unit,
    val onSetSleepTimerEndOfTrack: () -> Unit,
    val onCancelSleepTimer: () -> Unit,
    val onImportLrc: (Uri) -> Unit,
    val onRefreshLyricsFromLrcLib: () -> Unit,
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
    var showThemePicker by mutableStateOf(false)
    var showDeleteConfirm by mutableStateOf(false)
    var showRemainingTime by mutableStateOf(true)
    var expandedArtModal by mutableStateOf(false)
    var verticalDragOffset by mutableStateOf(0f)
    var isSeeking by mutableStateOf(false)
    var seekSliderValue by mutableStateOf(0f)
    var menuAnchorInRoot by mutableStateOf<Offset?>(null)
    var queueAnchorInRoot by mutableStateOf<Offset?>(null)
    var sleepTimerAnchorInRoot by mutableStateOf<Offset?>(null)

    val anyModalOpen: Boolean
        get() = showQueueSheet || menuExpanded || showSleepTimer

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
