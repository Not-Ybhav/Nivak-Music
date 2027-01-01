package com.nivak.player.ui.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import kotlin.math.roundToInt
import androidx.core.content.ContextCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BlurCircular
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.HideImage
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nivak.player.BuildConfig
import com.nivak.player.R
import com.nivak.player.data.canvas.SpotifyCanvasAuthUiState
import com.nivak.player.data.social.FriendPresenceStatus
import com.nivak.player.data.social.SocialUiState
import com.nivak.player.data.streaming.TdLibAuthStep
import com.nivak.player.data.streaming.TdLibChatItem
import com.nivak.player.data.streaming.TelegramAudioTrack
import com.nivak.player.data.updates.AnnouncementsUiState
import com.nivak.player.data.updates.ReleaseAsset
import com.nivak.player.data.updates.UpdateUiState
import com.nivak.player.ui.components.AlbumArt
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.nivak.player.ui.components.ContextMenuAction
import com.nivak.player.ui.components.GlassOverlayCard
import com.nivak.player.ui.components.NivakContextMenu
import com.nivak.player.ui.components.NivakModernIcons
import com.nivak.player.ui.components.SocialUserAvatar
import com.nivak.player.ui.components.encodeSocialAvatarBase64
import com.nivak.player.ui.components.presenceStatusColor
import com.nivak.player.util.FormatUtils
import com.nivak.player.domain.model.AppSettings
import com.nivak.player.domain.model.AppThemeMode
import com.nivak.player.domain.model.AutoMixStyle
import com.nivak.player.domain.model.ColorProfile
import com.nivak.player.domain.model.CrossmixLength
import com.nivak.player.domain.model.CrossmixStyle
import com.nivak.player.domain.model.EqualizerInfo
import com.nivak.player.domain.model.FolderItem
import com.nivak.player.domain.model.HomeBackgroundStyle
import com.nivak.player.domain.model.LyricsBackgroundMode
import com.nivak.player.domain.model.LyricsProvider
import com.nivak.player.domain.model.LyricsStyleMode
import com.nivak.player.domain.model.MusicChangeTransition
import com.nivak.player.domain.model.PlayerThemeStyle
import com.nivak.player.domain.model.ProgressBarStyle
import com.nivak.player.domain.model.QuickPicksDisplayMode
import com.nivak.player.domain.model.ScanProgress
import com.nivak.player.domain.model.SettingsLayoutMode
import com.nivak.player.domain.model.Song
import com.nivak.player.domain.model.TransitionMode
import com.nivak.player.ui.audiolab.AudioFxScreen
import com.nivak.player.ui.audiolab.AudioLabEqualizerScreen
import com.nivak.player.ui.audiolab.AudioLabScreen
import com.nivak.player.ui.audiolab.AudioPassScreen
import com.nivak.player.ui.audiolab.AudioPitchSpeedScreen
import com.nivak.player.ui.audiolab.stage.StageScreen
import com.nivak.player.ui.player.LyricsBackgroundPickerDialog
import com.nivak.player.ui.player.LyricsBackgroundSwatch
import com.nivak.player.ui.player.LyricsStylePickerDialog
import com.nivak.player.ui.player.PlayerThemePickerDialog
import com.nivak.player.ui.player.ProgressBarPickerDialog
import com.nivak.player.ui.theme.LocalHasGlobalAmbientBg
import com.nivak.player.ui.theme.LocalScrollCurveViewport
import com.nivak.player.ui.theme.M3DottedSlider
import com.nivak.player.ui.theme.NivakSwitch
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.ui.theme.rememberScrollCurveViewport
import com.nivak.player.ui.theme.scrollCurveItem
import com.nivak.player.ui.theme.scrollCurveViewport

/**
 * Fully theme-aware Settings Hub & Sub-screens.
 * Respects Dark Mode, Light Mode, and all Color Profiles across every row & dialog.
 */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    folders: List<FolderItem>,
    scanProgress: ScanProgress,
    eqInfo: EqualizerInfo,
    currentSong: Song? = null,
    onBack: () -> Unit,
    onRefreshEq: () -> Unit,
    onUpdateName: (String) -> Unit,
    onRescan: () -> Unit,
    onToggleFolderExclusion: (folderPath: String, exclude: Boolean) -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onColorProfileChange: (ColorProfile) -> Unit,
    onPlayerThemeChange: (PlayerThemeStyle) -> Unit,
    onLyricsStyleChange: (LyricsStyleMode) -> Unit,
    onLyricsBackgroundModeChange: (LyricsBackgroundMode) -> Unit,
    onProgressBarStyleChange: (ProgressBarStyle) -> Unit,
    onAnimatedArtworkChange: (Boolean) -> Unit,
    onAnimatedArtistCanvasChange: (Boolean) -> Unit = {},
    onAnimatedArtworkMobileDataChange: (Boolean) -> Unit = {},
    spotifyCanvasAuth: SpotifyCanvasAuthUiState = SpotifyCanvasAuthUiState(),
    onSpotifyCanvasDisabledChange: (Boolean) -> Unit = {},
    onSpotifyCanvasPrioritizeChange: (Boolean) -> Unit = {},
    onSpotifyCanvasAutoHideChange: (Boolean) -> Unit = {},
    onSaveSpotifySpDc: (String) -> Unit = {},
    onRemoveSpotifySpDc: () -> Unit = {},
    onMusicTransitionChange: (MusicChangeTransition) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onReducedEffectsChange: (Boolean) -> Unit,
    onLinearProgressChange: (Boolean) -> Unit,
    onLiveBackgroundChange: (Boolean) -> Unit,
    onBlurUnfocusedLyricsChange: (Boolean) -> Unit,
    onSaveLyricsSources: (Set<String>, List<String>, Boolean) -> Unit,
    onAutoMixEnabledChange: (Boolean) -> Unit,
    onAutoMixStyleChange: (AutoMixStyle) -> Unit,
    onGaplessChange: (Boolean) -> Unit,
    onCrossfadeChange: (Int) -> Unit,
    onEqualizerEnabledChange: (Boolean) -> Unit,
    onSelectEqPreset: (Int) -> Unit,
    onChangeEqBand: (bandIndex: Int, levelMb: Int) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onVirtualizerChange: (Int) -> Unit,
    onLrclibEnabledChange: (Boolean) -> Unit,
    onWordSyncedLyricsChange: (Boolean) -> Unit,
    onClearLyricsCache: () -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onForceMaxRefreshRateChange: (Boolean) -> Unit = {},
    onShowSpeedDialChange: (Boolean) -> Unit = {},
    onHideStatusBarChange: (Boolean) -> Unit = {},
    onHideVideoSongsChange: (Boolean) -> Unit = {},
    onDefaultLibraryTabChange: (com.nivak.player.domain.model.LibraryFilter) -> Unit = {},
    ytAccountLabel: String = "",
    ytAccountHandle: String = "",
    ytAvatarUrl: String? = null,
    ytSignedIn: Boolean = false,
    onOpenYtLogin: () -> Unit = {},
    onSignOutYt: () -> Unit = {},
    telegramUiState: TelegramStreamUiState = TelegramStreamUiState(),
    onTelegramEnabledChange: (Boolean) -> Unit = {},
    onTelegramQualityChange: (preferLossless: Boolean, detectFakeLossless: Boolean) -> Unit = { _, _ -> },
    onSaveTelegramCredentials: (apiId: String, apiHash: String, phone: String) -> Unit = { _, _, _ -> },
    onSaveTelegramConfigOnly: (apiId: String, apiHash: String, phone: String) -> Unit = { _, _, _ -> },
    onSubmitTelegramPhone: (String) -> Unit = {},
    onSubmitTelegramCode: (String) -> Unit = {},
    onSubmitTelegramPassword: (String) -> Unit = {},
    onLoadTelegramChats: () -> Unit = {},
    onOpenPublicTelegramChannel: (String) -> Unit = {},
    onScanTelegramChat: (TdLibChatItem) -> Unit = {},
    onPlayTelegramTrack: (TelegramAudioTrack) -> Unit = {},
    onClearTelegramCache: () -> Unit = {},
    onLogOutTelegram: () -> Unit = {},
    addonsPageContent: (@Composable (onBack: () -> Unit) -> Unit)? = null,
    openAnnouncementsNonce: Int = 0,
    updateUiState: UpdateUiState = UpdateUiState(
        currentVersionName = BuildConfig.VERSION_NAME,
        currentVersionCode = BuildConfig.VERSION_CODE.toLong()
    ),
    onCheckForUpdates: () -> Unit = {},
    onSelectUpdateAsset: (ReleaseAsset) -> Unit = {},
    onDownloadAndVerifyUpdate: () -> Unit = {},
    onInstallVerifiedUpdate: () -> Unit = {},
    onRefreshInstallPermission: () -> Unit = {},
    announcementsUiState: AnnouncementsUiState = AnnouncementsUiState(),
    onCheckAnnouncements: () -> Unit = {},
    onMarkAnnouncementRead: (String) -> Unit = {},
    onMarkAllAnnouncementsRead: () -> Unit = {},
    audioPipelineTelemetry: com.nivak.player.domain.model.AudioPipelineTelemetry = com.nivak.player.domain.model.AudioPipelineTelemetry(),
    activeRouteLabel: String = "Phone speaker",
    floatOutputConfigured: Boolean = false,
    preferenceActions: SettingsPreferenceActions = SettingsPreferenceActions(),
    integrationsState: IntegrationsUiState = IntegrationsUiState(),
    integrationsActions: IntegrationsActions = IntegrationsActions(),
    backupRestoreState: BackupRestoreUiState = BackupRestoreUiState(),
    onCreateCsvBackup: (android.net.Uri, Set<com.nivak.player.data.backup.BackupCategory>) -> Unit = { _, _ -> },
    onInspectRestoreCsvUri: (android.net.Uri) -> Unit = {},
    onConfirmRestoreCsv: (Set<com.nivak.player.data.backup.BackupCategory>) -> Unit = {},
    onDismissPendingRestore: () -> Unit = {},
    onDismissBackupStatus: () -> Unit = {},
    initialDestination: SettingsDestination = SettingsDestination.MAIN,
    destinationNonce: Int = 0,
    hasAddons: Boolean = addonsPageContent != null,
    onToggleDefaultToAddonSearch: (Boolean) -> Unit = {},
    onToggleDirectStreamFromAddons: (Boolean) -> Unit = {},
    socialState: SocialUiState = SocialUiState(),
    onUpdateSocialProfile: (String, String) -> Unit = { _, _ -> },
    onSetSocialStatus: (FriendPresenceStatus) -> Unit = {},
    onAppLogsEnabledChange: (Boolean) -> Unit = {},
    onAppLogsFolderSelected: (Uri) -> Unit = {},
    onSyncWithYtMusicChange: (Boolean) -> Unit = {},
    poTokenState: com.nivak.player.data.ytmusic.PoTokenUiState = com.nivak.player.data.ytmusic.PoTokenUiState(),
    poTokenActions: PoTokenSettingsActions = PoTokenSettingsActions(),
    onShowMessage: (String) -> Unit = {},
    onPureBlackDarkChange: (Boolean) -> Unit = {},
    onSettingsLayoutModeChange: (SettingsLayoutMode) -> Unit = {},
    onQuickPicksDisplayModeChange: (QuickPicksDisplayMode) -> Unit = {},
    onRichCarouselCardsChange: (Boolean) -> Unit = {},
    onHomeBackgroundStyleChange: (HomeBackgroundStyle) -> Unit = {},
    onHomeBackgroundBrightnessChange: (Float) -> Unit = {},
    onRandomBackgroundOnStartupChange: (Boolean) -> Unit = {},
    onHomeBackgroundParallaxChange: (Boolean) -> Unit = {},
    onCustomBackgroundPicked: (Uri) -> Unit = {},
    onClearCustomBackground: () -> Unit = {},
    onCustomBgBlurChange: (Float) -> Unit = {},
    onColorFromCustomBgChange: (Boolean) -> Unit = {},
    onBlurNavBarChange: (Boolean) -> Unit = {},
    onBlurRadiusDpChange: (Float) -> Unit = {},
    onTransitionBlurChange: (Boolean) -> Unit = {},
    onTransitionModeChange: (TransitionMode) -> Unit = {},
    onCrossmixLengthChange: (CrossmixLength) -> Unit = {},
    onCrossmixStyleChange: (CrossmixStyle) -> Unit = {},
    onCrossmixTempoMatchChange: (com.nivak.player.domain.model.CrossmixTempoMatch) -> Unit = {},
    onCrossmixStuntsChange: (Boolean) -> Unit = {},
    onCrossmixAlwaysMixChange: (Boolean) -> Unit = {},
    autoMixStatusText: String = "",
    onTestTransition: () -> Unit = {},
    hasCurrentQueueForTransitionTest: Boolean = false,
    isPlaying: Boolean = false,
    addonSourceSummary: String = "",
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    var page by remember {
        mutableStateOf(
            when {
                destinationNonce > 0 -> initialDestination
                openAnnouncementsNonce > 0 -> SettingsDestination.ANNOUNCEMENTS
                else -> SettingsDestination.MAIN
            }
        )
    }
    LaunchedEffect(destinationNonce, openAnnouncementsNonce) {
        if (destinationNonce > 0) {
            page = initialDestination
        } else if (openAnnouncementsNonce > 0) {
            page = SettingsDestination.ANNOUNCEMENTS
        }
    }
    var settingsSearchQuery by remember(page) { mutableStateOf("") }
    var showNameDialog by remember { mutableStateOf(false) }
    var showFolderDialog by remember { mutableStateOf(false) }
    var showLyricsStyleDialog by remember { mutableStateOf(false) }
    var showLyricsBgDialog by remember { mutableStateOf(false) }
    var showProgressStyleDialog by remember { mutableStateOf(false) }
    var showLyricsSourcesDialog by remember { mutableStateOf(false) }
    var showColorProfileDialog by remember { mutableStateOf(false) }
    var showPlayerThemeDialog by remember { mutableStateOf(false) }
    var showTransitionDialog by remember { mutableStateOf(false) }
    var showAutoMixDialog by remember { mutableStateOf(false) }
    var showThemeModeDialog by remember { mutableStateOf(false) }
    var showDefaultLibraryTabDialog by remember { mutableStateOf(false) }
    var showQuickPicksModeDialog by remember { mutableStateOf(false) }
    var showHomeBgStyleDialog by remember { mutableStateOf(false) }

    val settingsContext = LocalContext.current
    val storagePermName = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE
    }
    val notifPermName = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.POST_NOTIFICATIONS
        else null
    }
    var storagePermGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(settingsContext, storagePermName) == PackageManager.PERMISSION_GRANTED
        )
    }
    var notifPermGranted by remember {
        mutableStateOf(
            notifPermName == null ||
                ContextCompat.checkSelfPermission(settingsContext, notifPermName) == PackageManager.PERMISSION_GRANTED
        )
    }
    val settingsPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { res ->
        storagePermGranted = res[storagePermName] == true || storagePermGranted
        if (notifPermName != null) {
            notifPermGranted = res[notifPermName] == true || notifPermGranted
        }
    }

    val customBgPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) onCustomBackgroundPicked(uri)
    }

    var graphicsBackDest by remember { mutableStateOf(SettingsDestination.MAIN) }

    BackHandler(enabled = page != SettingsDestination.MAIN) {
        page = when (page) {
            SettingsDestination.EQUALIZER,
            SettingsDestination.AUDIO_LAB_STAGE,
            SettingsDestination.AUDIO_LAB_FX,
            SettingsDestination.AUDIO_LAB_PITCH_SPEED,
            SettingsDestination.AUDIO_LAB_PASS,
            SettingsDestination.TRANSITIONS,
            SettingsDestination.ADDONS -> SettingsDestination.AUDIO_LAB
            SettingsDestination.AUTOMIX_PERFORMANCE -> SettingsDestination.TRANSITIONS
            SettingsDestination.SPOTIFY_CANVAS -> SettingsDestination.APPEARANCE
            SettingsDestination.GRAPHICS -> graphicsBackDest
            SettingsDestination.DISCORD_RPC, SettingsDestination.LASTFM, SettingsDestination.PO_TOKEN -> SettingsDestination.PROFILE
            SettingsDestination.INTEGRATIONS -> SettingsDestination.PROFILE
            else -> SettingsDestination.MAIN
        }
    }

    LaunchedEffect(page) {
        if (page == SettingsDestination.EQUALIZER || page == SettingsDestination.PLAYBACK) onRefreshEq()
    }

    val searchCallbacks = remember(
        preferenceActions,
        integrationsActions,
        onDynamicColorChange,
        onColorFromCustomBgChange,
        onReducedEffectsChange,
        onForceMaxRefreshRateChange,
        onHideStatusBarChange,
        onHapticsChange,
        onAnimatedArtworkChange,
        onAnimatedArtistCanvasChange,
        onAnimatedArtworkMobileDataChange,
        onLiveBackgroundChange,
        onLrclibEnabledChange,
        onBlurUnfocusedLyricsChange,
        onAutoMixEnabledChange,
        onGaplessChange,
        onEqualizerEnabledChange,
        onShowSpeedDialChange,
        onTelegramEnabledChange,
        onToggleDefaultToAddonSearch,
        onToggleDirectStreamFromAddons
    ) {
        SettingsSearchCallbacks(
            onDynamicColorChange = onDynamicColorChange,
            onColorFromCustomBgChange = onColorFromCustomBgChange,
            onReducedEffectsChange = onReducedEffectsChange,
            onForceMaxRefreshRateChange = onForceMaxRefreshRateChange,
            onHideStatusBarChange = onHideStatusBarChange,
            onHapticsChange = onHapticsChange,
            onAnimatedArtworkChange = onAnimatedArtworkChange,
            onAnimatedArtistCanvasChange = onAnimatedArtistCanvasChange,
            onAnimatedArtworkMobileDataChange = onAnimatedArtworkMobileDataChange,
            onLiveBackgroundChange = onLiveBackgroundChange,
            onLrclibEnabledChange = onLrclibEnabledChange,
            onBlurUnfocusedLyricsChange = onBlurUnfocusedLyricsChange,
            onLoudnessNormalizationChange = preferenceActions.onLoudnessNormalizationChange,
            onLoudnessDisableOnSpeakerChange = preferenceActions.onLoudnessDisableOnSpeakerChange,
            onAutoMixEnabledChange = onAutoMixEnabledChange,
            onAutoMixMixAlbumTracksChange = preferenceActions.onAutoMixMixAlbumTracksChange,
            onAutoMixMiniPlayerArtTransitionChange = preferenceActions.onAutoMixMiniPlayerArtTransitionChange,
            onSkipSilenceChange = preferenceActions.onSkipSilenceChange,
            onSmartTrackBufferingChange = preferenceActions.onSmartTrackBufferingChange,
            onFadeOutBeforePausingChange = preferenceActions.onFadeOutBeforePausingChange,
            onAutoPlayOnBluetoothChange = preferenceActions.onAutoPlayOnBluetoothChange,
            onAllowPlaybackDuringCallChange = preferenceActions.onAllowPlaybackDuringCallChange,
            onGaplessChange = onGaplessChange,
            onEqualizerEnabledChange = onEqualizerEnabledChange,
            onShowSpeedDialChange = onShowSpeedDialChange,
            onReplaceMusicVideosChange = preferenceActions.onReplaceMusicVideosChange,
            onPodcastsEnabledChange = preferenceActions.onPodcastsEnabledChange,
            onHideRecentsChange = preferenceActions.onHideRecentsChange,
            onHideVideosFromHomeChange = preferenceActions.onHideVideosFromHomeChange,
            onHideTopPicksChange = preferenceActions.onHideTopPicksChange,
            onHideFindYourMoodChange = preferenceActions.onHideFindYourMoodChange,
            onHideCategoryChipsChange = preferenceActions.onHideCategoryChipsChange,
            onSquareVideoThumbnailsChange = preferenceActions.onSquareVideoThumbnailsChange,
            onDownloadOverWifiOnlyChange = preferenceActions.onDownloadOverWifiOnlyChange,
            onKeepPlaylistsUpdatedChange = preferenceActions.onKeepPlaylistsUpdatedChange,
            onDownloadLikedSongsChange = preferenceActions.onDownloadLikedSongsChange,
            onFilterNonMusicAudioChange = preferenceActions.onFilterNonMusicAudioChange,
            onTelegramEnabledChange = onTelegramEnabledChange,
            onDefaultToAddonSearchChange = onToggleDefaultToAddonSearch,
            onDirectStreamFromAddonsChange = onToggleDirectStreamFromAddons,
            onDiscordRpcEnabledChange = integrationsActions.onSetDiscordRpcEnabled,
            onLastfmEnabledChange = integrationsActions.onSetLastfmEnabled
        )
    }

    val settingsSearchHits = remember(settingsSearchQuery, settings, searchCallbacks, hasAddons) {
        SettingsSearchCatalog.search(
            query = settingsSearchQuery,
            settings = settings,
            callbacks = searchCallbacks,
            hasAddons = hasAddons
        )
    }

    val hasGlobalAmbient = LocalHasGlobalAmbientBg.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (hasGlobalAmbient) Color.Transparent else tokens.background)
    ) {
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                val forward = targetState.ordinal >= initialState.ordinal
                val dir = if (forward) 1 else -1
                (slideInHorizontally(tween(260)) { dir * it / 4 } + fadeIn(tween(200))) togetherWith
                    (slideOutHorizontally(tween(200)) { -dir * it / 5 } + fadeOut(tween(150)))
            },
            label = "settings_page_nav"
        ) { currentPage ->
            when (currentPage) {
                SettingsDestination.MAIN -> {
                    val mainScrollViewport = rememberScrollCurveViewport()
                    CompositionLocalProvider(LocalScrollCurveViewport provides mainScrollViewport) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .scrollCurveViewport(mainScrollViewport),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)
                    ) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp, bottom = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(tokens.iconCircleBg)
                                        .pressableScale(pressedScale = 0.88f)
                                        .clickable(onClick = onBack),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = tokens.textPrimary, modifier = Modifier.size(19.dp))
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "Settings",
                                    style = MaterialTheme.typography.displaySmall,
                                    color = tokens.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                SettingsLayoutSegmentedToggle(
                                    selected = settings.settingsLayoutMode,
                                    onSelect = onSettingsLayoutModeChange
                                )
                            }
                        }
                        // Search Settings bar
                        item(key = "settings_search_bar") {
                            OutlinedTextField(
                                value = settingsSearchQuery,
                                onValueChange = { settingsSearchQuery = it },
                                placeholder = {
                                    Text(
                                        "Search settings, toggles, menus…",
                                        color = tokens.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = tokens.textMuted
                                    )
                                },
                                trailingIcon = {
                                    if (settingsSearchQuery.isNotEmpty()) {
                                        IconButton(onClick = { settingsSearchQuery = "" }) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Clear",
                                                tint = tokens.textSecondary
                                            )
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(999.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedBorderColor = tokens.accent.copy(alpha = 0.7f),
                                    unfocusedBorderColor = tokens.divider,
                                    focusedTextColor = tokens.textPrimary,
                                    unfocusedTextColor = tokens.textPrimary,
                                    cursorColor = tokens.accent
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 14.dp)
                            )
                        }

                        if (settingsSearchQuery.isNotBlank()) {
                            if (settingsSearchHits.isEmpty()) {
                                item(key = "settings_search_empty") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 36.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "No matching settings",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = tokens.textPrimary
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Try searching \"automix\", \"backup\", \"discord\", or \"lyrics\"",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = tokens.textMuted,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            } else {
                                item(key = "settings_search_hdr") {
                                    PreferenceGroupHeading(
                                        title = "Matches (${settingsSearchHits.size})",
                                        showTopDivider = false
                                    )
                                }
                                itemsIndexed(settingsSearchHits, key = { _, hit -> hit.id }) { _, hit ->
                                    SettingsSearchHitRow(
                                        hit = hit,
                                        onNavigate = { dest ->
                                            settingsSearchQuery = ""
                                            page = dest
                                        }
                                    )
                                }
                            }
                            item { Spacer(modifier = Modifier.height(150.dp)) }
                        } else {
                        if (!storagePermGranted || !notifPermGranted) {
                            item(key = "settings_perm_banner") {
                                SettingsPermissionBannerCard(
                                    onRequestPermissions = {
                                        val toRequest = buildList {
                                            if (!storagePermGranted) add(storagePermName)
                                            if (!notifPermGranted && notifPermName != null) add(notifPermName)
                                        }
                                        if (toRequest.isNotEmpty()) {
                                            settingsPermLauncher.launch(toRequest.toTypedArray())
                                        }
                                    },
                                    modifier = Modifier.padding(bottom = 14.dp)
                                )
                            }
                        }

                        // Blurred-glow M3 Profile Banner Card -> Opens Profile Details & Integrations
                        item(key = "settings_profile_banner") {
                            SettingsM3ProfileBannerCard(
                                displayName = if (ytSignedIn) ytAccountLabel.ifBlank { "Google Account" } else settings.userName.ifBlank { "Listener" },
                                subtitle = buildString {
                                    append(if (ytSignedIn) ytAccountHandle.ifBlank { "YouTube Music" } else "@local-library")
                                    append(" • Profile & Integrations")
                                },
                                avatarUrl = if (ytSignedIn) ytAvatarUrl else null,
                                onClick = { page = SettingsDestination.PROFILE },
                                modifier = Modifier.padding(bottom = 12.dp)
                            )
                        }

                        val updateSubtitle = when {
                            updateUiState.isChecking -> "Checking GitHub Releases…"
                            updateUiState.isUpdateAvailable && updateUiState.latestRelease != null ->
                                "Update available • ${updateUiState.latestRelease.tagName}"
                            updateUiState.hasChecked && updateUiState.checkError == null ->
                                "v${updateUiState.currentVersionName} • Up to date"
                            else -> "v${updateUiState.currentVersionName} • Tap to check"
                        }
                        val unreadAnn = announcementsUiState.unreadCount
                        val menuGroups = listOf(
                            SettingsMenuGroupModel(
                                title = "Experience",
                                items = listOf(
                                    SettingsMenuItemModel(
                                        key = "appearance",
                                        title = "Appearance",
                                        subtitle = "Display, player styles, canvas & lyrics",
                                        icon = Icons.Rounded.Palette,
                                        tint = Color(0xFF8B5CF6),
                                        onClick = { page = SettingsDestination.APPEARANCE }
                                    ),
                                    SettingsMenuItemModel(
                                        key = "graphics",
                                        title = "Look and Feel",
                                        subtitle = if (settings.customBackgroundImageUri.isNotBlank()) {
                                            "Custom wallpaper • Blur ${settings.customBackgroundBlurLevel.toInt()}"
                                        } else {
                                            settings.homeBackgroundStyle.displayName
                                        },
                                        icon = Icons.Rounded.BlurOn,
                                        tint = Color(0xFF14B8A6),
                                        onClick = {
                                            graphicsBackDest = SettingsDestination.MAIN
                                            page = SettingsDestination.GRAPHICS
                                        }
                                    ),
                                    SettingsMenuItemModel(
                                        key = "lock_screen",
                                        title = "Lock Screen",
                                        subtitle = if (settings.lockScreenPlayer) "Active over lock screen" else "Controls, canvas & lyrics over keyguard",
                                        icon = Icons.Rounded.Lock,
                                        tint = Color(0xFF0EA5E9),
                                        onClick = { page = SettingsDestination.LOCK_SCREEN }
                                    ),
                                    SettingsMenuItemModel(
                                        key = "playback",
                                        title = "Playback",
                                        subtitle = "Skip silence, buffering, Bluetooth & gapless",
                                        icon = Icons.Rounded.PlayArrow,
                                        tint = Color(0xFFEC4899),
                                        onClick = { page = SettingsDestination.PLAYBACK }
                                    ),
                                    SettingsMenuItemModel(
                                        key = "content_prefs",
                                        title = "Content Preferences",
                                        subtitle = "Home layout, videos & podcasts",
                                        icon = Icons.Rounded.Tune,
                                        tint = Color(0xFF06B6D4),
                                        onClick = { page = SettingsDestination.CONTENT_PREFERENCES }
                                    ),
                                    SettingsMenuItemModel(
                                        key = "audio_lab",
                                        title = "Audio Lab",
                                        subtitle = "Equalizer, spatial audio & DSP",
                                        icon = Icons.Rounded.Equalizer,
                                        tint = Color(0xFFF59E0B),
                                        onClick = { page = SettingsDestination.AUDIO_LAB }
                                    )
                                )
                            ),
                            SettingsMenuGroupModel(
                                title = "Sources & Library",
                                items = buildList {
                                    add(
                                        SettingsMenuItemModel(
                                            key = "streaming",
                                            title = "Streaming",
                                            subtitle = if (settings.telegramEnabled) "Telegram lossless connected" else "Cloud sources",
                                            icon = Icons.Rounded.CloudQueue,
                                            tint = Color(0xFF3B82F6),
                                            onClick = { page = SettingsDestination.STREAMING }
                                        )
                                    )
                                    add(
                                        SettingsMenuItemModel(
                                            key = "local_music",
                                            title = "Local music",
                                            subtitle = "Selected folders & audio filter",
                                            icon = Icons.Rounded.LibraryMusic,
                                            tint = Color(0xFF6366F1),
                                            onClick = { page = SettingsDestination.LOCAL_MUSIC }
                                        )
                                    )
                                    add(
                                        SettingsMenuItemModel(
                                            key = "downloads",
                                            title = "Downloads",
                                            subtitle = settings.downloadQuality.displayName,
                                            icon = Icons.Rounded.Download,
                                            tint = Color(0xFF14B8A6),
                                            onClick = { page = SettingsDestination.DOWNLOADS }
                                        )
                                    )
                                    if (!ytSignedIn) {
                                        add(
                                            SettingsMenuItemModel(
                                                key = "yt_signin",
                                                title = "Sign in with Google",
                                                subtitle = "Sync YouTube Music Home & Playlists",
                                                icon = Icons.Rounded.AccountCircle,
                                                tint = Color(0xFFEF4444),
                                                onClick = onOpenYtLogin
                                            )
                                        )
                                    }
                                }
                            ),
                            SettingsMenuGroupModel(
                                title = "Data & Backup",
                                items = listOf(
                                    SettingsMenuItemModel(
                                        key = "backup_restore",
                                        title = "Backup & Restore",
                                        subtitle = "CSV export & restore",
                                        icon = Icons.Rounded.Backup,
                                        tint = Color(0xFF8B5CF6),
                                        onClick = { page = SettingsDestination.BACKUP_RESTORE }
                                    ),
                                    SettingsMenuItemModel(
                                        key = "rescan",
                                        title = "Rescan Library",
                                        subtitle = if (scanProgress.isScanning) {
                                            "Scanning ${scanProgress.scanned}/${scanProgress.total}"
                                        } else "Refresh folders & lossless tags",
                                        icon = Icons.Rounded.Refresh,
                                        tint = Color(0xFF22C55E),
                                        onClick = onRescan
                                    ),
                                    SettingsMenuItemModel(
                                        key = "clear_lyrics",
                                        title = "Clear Lyrics Cache",
                                        subtitle = "Remove cached word-synced lyrics",
                                        icon = Icons.Rounded.DeleteSweep,
                                        tint = Color(0xFFF97316),
                                        onClick = onClearLyricsCache
                                    )
                                )
                            ),
                            SettingsMenuGroupModel(
                                title = "Updates & Info",
                                items = listOf(
                                    SettingsMenuItemModel(
                                        key = "app_update",
                                        title = "App update",
                                        subtitle = updateSubtitle,
                                        icon = Icons.Rounded.SystemUpdate,
                                        tint = Color(0xFF3B82F6),
                                        badge = if (updateUiState.isUpdateAvailable) "NEW" else null,
                                        emphasizeSubtitle = updateUiState.isUpdateAvailable,
                                        onClick = { page = SettingsDestination.APP_UPDATE }
                                    ),
                                    SettingsMenuItemModel(
                                        key = "announcements",
                                        title = "Announcements",
                                        subtitle = if (unreadAnn > 0) "$unreadAnn unread" else "Release news",
                                        icon = Icons.Rounded.NotificationsActive,
                                        tint = Color(0xFFEC4899),
                                        badge = if (unreadAnn > 0) unreadAnn.toString() else null,
                                        emphasizeSubtitle = unreadAnn > 0,
                                        onClick = { page = SettingsDestination.ANNOUNCEMENTS }
                                    ),
                                    SettingsMenuItemModel(
                                        key = "about",
                                        title = "About Nivak",
                                        subtitle = "v${updateUiState.currentVersionName} • By Vaibhav",
                                        icon = Icons.Rounded.Info,
                                        tint = Color(0xFF64748B),
                                        onClick = { page = SettingsDestination.ABOUT }
                                    )
                                )
                            )
                        )

                        item(key = "settings_groups_content") {
                            @OptIn(ExperimentalSharedTransitionApi::class)
                            SharedTransitionLayout {
                                AnimatedContent(
                                    targetState = settings.settingsLayoutMode,
                                    transitionSpec = {
                                        fadeIn(tween(240)) togetherWith fadeOut(tween(180))
                                    },
                                    label = "settings_layout_morph"
                                ) { layoutMode ->
                                    if (layoutMode == SettingsLayoutMode.BENTO) {
                                        SettingsBentoSection(
                                            groups = menuGroups,
                                            sharedTransitionScope = this@SharedTransitionLayout,
                                            animatedVisibilityScope = this@AnimatedContent
                                        )
                                    } else {
                                        SettingsM3ListSection(
                                            groups = menuGroups,
                                            sharedTransitionScope = this@SharedTransitionLayout,
                                            animatedVisibilityScope = this@AnimatedContent
                                        )
                                    }
                                }
                            }
                        }
                        item { Spacer(modifier = Modifier.height(150.dp)) }
                        }
                    }
                    }
                }

                SettingsDestination.PROFILE -> {
                    ProfileAndIntegrationsSubPage(
                        settings = settings,
                        userName = settings.userName,
                        ytSignedIn = ytSignedIn,
                        ytAccountLabel = ytAccountLabel,
                        ytAccountHandle = ytAccountHandle,
                        ytAvatarUrl = ytAvatarUrl,
                        socialState = socialState,
                        onUpdateSocialProfile = onUpdateSocialProfile,
                        onSetSocialStatus = onSetSocialStatus,
                        onAppLogsEnabledChange = onAppLogsEnabledChange,
                        onAppLogsFolderSelected = onAppLogsFolderSelected,
                        onSyncWithYtMusicChange = onSyncWithYtMusicChange,
                        poTokenState = poTokenState,
                        onOpenPoToken = { page = SettingsDestination.PO_TOKEN },
                        onShowMessage = onShowMessage,
                        integrationsState = integrationsState,
                        integrationsActions = integrationsActions,
                        onEditUserName = { showNameDialog = true },
                        onOpenYtLogin = onOpenYtLogin,
                        onSignOutYt = onSignOutYt,
                        onOpenDiscord = { page = SettingsDestination.DISCORD_RPC },
                        onOpenLastfm = { page = SettingsDestination.LASTFM },
                        onBack = { page = SettingsDestination.MAIN }
                    )
                }

                SettingsDestination.PO_TOKEN -> {
                    PoTokenGeneratorSubPage(
                        state = poTokenState,
                        actions = poTokenActions,
                        onBack = { page = SettingsDestination.PROFILE },
                        onShowMessage = onShowMessage
                    )
                }

                SettingsDestination.DOWNLOADS -> {
                    DownloadsSettingsPage(
                        settings = settings,
                        actions = preferenceActions,
                        onBack = { page = SettingsDestination.MAIN }
                    )
                }

                SettingsDestination.PLAYBACK -> {
                    PlaybackBitChordPage(
                        settings = settings,
                        actions = preferenceActions,
                        onGaplessChange = onGaplessChange,
                        onHapticsChange = onHapticsChange,
                        onBack = { page = SettingsDestination.MAIN }
                    )
                }

                SettingsDestination.LOCK_SCREEN -> {
                    LockScreenSettingsPage(
                        settings = settings,
                        currentSong = currentSong,
                        isPlaying = isPlaying,
                        spotifyCanvasAuth = spotifyCanvasAuth,
                        actions = preferenceActions,
                        onBack = { page = SettingsDestination.MAIN }
                    )
                }

                SettingsDestination.TRANSITIONS -> {
                    TransitionsSettingsPage(
                        settings = settings,
                        autoMixStatusText = autoMixStatusText,
                        onTransitionModeChange = onTransitionModeChange,
                        onCrossfadeChange = onCrossfadeChange,
                        onGaplessChange = onGaplessChange,
                        onAutoMixStyleChange = onAutoMixStyleChange,
                        onAutoMixMixAlbumChange = preferenceActions.onAutoMixMixAlbumTracksChange,
                        onAutoMixMiniArtChange = preferenceActions.onAutoMixMiniPlayerArtTransitionChange,
                        onOpenAutomixPerformance = { page = SettingsDestination.AUTOMIX_PERFORMANCE },
                        onCrossmixLengthChange = onCrossmixLengthChange,
                        onCrossmixStyleChange = onCrossmixStyleChange,
                        onCrossmixTempoMatchChange = onCrossmixTempoMatchChange,
                        onCrossmixStuntsChange = onCrossmixStuntsChange,
                        onCrossmixAlwaysMixChange = onCrossmixAlwaysMixChange,
                        onTestTransition = onTestTransition,
                        hasQueueForTest = hasCurrentQueueForTransitionTest,
                        onBack = { page = SettingsDestination.AUDIO_LAB }
                    )
                }

                SettingsDestination.AUTOMIX_PERFORMANCE -> {
                    AutomixPerformancePage(
                        selectedMode = settings.autoMixPerformanceMode,
                        onSelectMode = { mode ->
                            preferenceActions.onAutoMixPerformanceChange(mode)
                        },
                        onBack = { page = SettingsDestination.TRANSITIONS }
                    )
                }

                SettingsDestination.AUDIO_LAB -> {
                    AudioLabScreen(
                        settings = settings,
                        isPlaying = isPlaying,
                        addonSourceSummary = addonSourceSummary,
                        onBack = { page = SettingsDestination.MAIN },
                        onOpenStage = { page = SettingsDestination.AUDIO_LAB_STAGE },
                        onOpenEqualizer = { page = SettingsDestination.EQUALIZER },
                        onOpenFx = { page = SettingsDestination.AUDIO_LAB_FX },
                        onOpenPitchSpeed = { page = SettingsDestination.AUDIO_LAB_PITCH_SPEED },
                        onOpenQuality = { page = SettingsDestination.ADDONS },
                        onOpenTransitions = { page = SettingsDestination.TRANSITIONS },
                        onOpenPass = { page = SettingsDestination.AUDIO_LAB_PASS },
                    )
                }

                SettingsDestination.AUDIO_LAB_STAGE -> {
                    StageScreen(
                        onBack = { page = SettingsDestination.AUDIO_LAB },
                        isPlaying = isPlaying,
                    )
                }

                SettingsDestination.AUDIO_LAB_FX -> {
                    AudioFxScreen(
                        onBack = { page = SettingsDestination.AUDIO_LAB },
                        onOpenStage = { page = SettingsDestination.AUDIO_LAB_STAGE },
                        isPlaying = isPlaying,
                    )
                }

                SettingsDestination.AUDIO_LAB_PITCH_SPEED -> {
                    AudioPitchSpeedScreen(
                        onBack = { page = SettingsDestination.AUDIO_LAB },
                        isPlaying = isPlaying,
                    )
                }

                SettingsDestination.AUDIO_LAB_PASS -> {
                    AudioPassScreen(
                        onBack = { page = SettingsDestination.AUDIO_LAB },
                        isPlaying = isPlaying,
                    )
                }

                SettingsDestination.CONTENT_PREFERENCES -> {
                    ContentPreferencesSettingsPage(
                        settings = settings,
                        actions = preferenceActions,
                        onShowSpeedDialChange = onShowSpeedDialChange,
                        onBack = { page = SettingsDestination.MAIN }
                    )
                }

                SettingsDestination.LOCAL_MUSIC -> {
                    LocalMusicSettingsPage(
                        settings = settings,
                        folders = folders,
                        actions = preferenceActions,
                        onBack = { page = SettingsDestination.MAIN }
                    )
                }

                SettingsDestination.APPEARANCE -> {
                    SubPageShell(title = "Appearance", onBack = { page = SettingsDestination.MAIN }) {
                        // -- 1. DISPLAY & HOME --
                        item { PreferenceGroupHeading("Display & Home", showTopDivider = false) }
                        item {
                            IconSettingRow(
                                icon = Icons.Rounded.BlurOn,
                                title = "Look and Feel",
                                subtitle = if (settings.customBackgroundImageUri.isNotBlank()) {
                                    "Theme, custom wallpaper, blur & effects"
                                } else {
                                    "Theme, ${settings.homeBackgroundStyle.displayName} • ${if (settings.blurNavBar) "Blur ${settings.blurRadiusDp.toInt()}dp" else "Blur off"}"
                                },
                                onClick = {
                                    graphicsBackDest = SettingsDestination.APPEARANCE
                                    page = SettingsDestination.GRAPHICS
                                }
                            )
                        }
                        item {
                            IconValueRow(
                                icon = Icons.Rounded.GridView,
                                title = "Quick Picks display mode",
                                value = settings.quickPicksDisplayMode.displayName,
                                onClick = { showQuickPicksModeDialog = true }
                            )
                        }
                        item {
                            IconToggleRow(
                                icon = Icons.Rounded.AutoAwesome,
                                title = "Rich carousel cards",
                                subtitle = "Include mixes & playlists in the Home hero carousel",
                                checked = settings.richCarouselCards,
                                onCheckedChange = onRichCarouselCardsChange
                            )
                        }
                        item {
                            IconToggleRow(
                                icon = Icons.Rounded.Speed,
                                title = "Force Max Refresh Rate",
                                subtitle = if (settings.forceMaxRefreshRate) {
                                    "Locked to highest supported Hz (e.g. 90/120 Hz)"
                                } else {
                                    "Let system adapt refresh rate automatically"
                                },
                                checked = settings.forceMaxRefreshRate,
                                onCheckedChange = onForceMaxRefreshRateChange
                            )
                        }
                        item {
                            IconToggleRow(
                                icon = Icons.Rounded.Fullscreen,
                                title = "Hide Status Bar",
                                subtitle = "Hide in Home, full player, lyrics & collections",
                                checked = settings.hideStatusBar,
                                onCheckedChange = onHideStatusBarChange
                            )
                        }
                        item {
                            IconValueRow(
                                icon = Icons.Rounded.LibraryMusic,
                                title = "Default Library Tab",
                                value = when (settings.defaultLibraryTab) {
                                    com.nivak.player.domain.model.LibraryFilter.PLAYLISTS -> "Playlists"
                                    com.nivak.player.domain.model.LibraryFilter.ALBUMS -> "Albums"
                                    com.nivak.player.domain.model.LibraryFilter.ARTISTS -> "Artists"
                                    com.nivak.player.domain.model.LibraryFilter.FOLDERS -> "Folders"
                                },
                                onClick = { showDefaultLibraryTabDialog = true }
                            )
                        }
                        item {
                            IconToggleRow(
                                icon = Icons.Rounded.Vibration,
                                title = "Tactile Haptics",
                                checked = settings.hapticsEnabled,
                                onCheckedChange = onHapticsChange
                            )
                        }

                        // -- 2. PLAYER --
                        item { PreferenceGroupHeading("Player & Visuals", showTopDivider = true) }
                        item {
                            IconValueRow(
                                icon = Icons.Rounded.Style,
                                title = "Player Styles",
                                value = settings.playerTheme.displayName,
                                onClick = { showPlayerThemeDialog = true }
                            )
                        }
                        item {
                            IconValueRow(
                                icon = Icons.Rounded.SwapHoriz,
                                title = "Transition Themes",
                                value = settings.musicChangeTransition.displayName,
                                onClick = { showTransitionDialog = true }
                            )
                        }
                        item {
                            IconValueRow(
                                icon = Icons.Rounded.LinearScale,
                                title = "Progress Slider",
                                value = settings.progressBarStyle.displayName,
                                onClick = { showProgressStyleDialog = true }
                            )
                        }
                        item {
                            IconToggleRow(
                                icon = Icons.Rounded.SlowMotionVideo,
                                title = "Animated Song Covers",
                                subtitle = "Play motion album covers in the player",
                                checked = settings.animatedArtworkEnabled,
                                onCheckedChange = onAnimatedArtworkChange
                            )
                        }
                        item {
                            IconToggleRow(
                                icon = Icons.Rounded.Person,
                                title = "Animated Artist Canvas",
                                subtitle = "Play looping motion artwork on artist headers",
                                checked = settings.animatedArtistCanvasEnabled,
                                onCheckedChange = onAnimatedArtistCanvasChange
                            )
                        }
                        item {
                            val spotifyStatusText = when {
                                spotifyCanvasAuth.loginExpired -> "Login expired"
                                !settings.spotifyCanvasDisabled && spotifyCanvasAuth.hasCookie -> "On • Cookie saved"
                                spotifyCanvasAuth.hasCookie -> "Off • Cookie saved"
                                else -> "Off"
                            }
                            IconSettingRow(
                                icon = NivakModernIcons.Spotify,
                                title = "Spotify Canvas",
                                subtitle = spotifyStatusText,
                                onClick = { page = SettingsDestination.SPOTIFY_CANVAS }
                            )
                        }
                        item {
                            IconToggleRow(
                                icon = Icons.Rounded.CellTower,
                                title = "Canvas on Mobile Data",
                                subtitle = "Stream motion artwork over metered cellular networks",
                                checked = settings.animatedArtworkOnMobileData,
                                onCheckedChange = onAnimatedArtworkMobileDataChange
                            )
                        }
                        item {
                            IconToggleRow(
                                icon = Icons.Rounded.Wallpaper,
                                title = "Live Background",
                                checked = settings.liveBackground,
                                onCheckedChange = onLiveBackgroundChange
                            )
                        }

                        // -- 3. LYRICS --
                        item { PreferenceGroupHeading("Lyrics", showTopDivider = true) }
                        item {
                            IconSettingRow(
                                icon = Icons.AutoMirrored.Rounded.FormatListBulleted,
                                title = "Lyrics Source Selector",
                                subtitle = "${settings.enabledLyricsProviders.size} enabled",
                                onClick = { showLyricsSourcesDialog = true }
                            )
                        }
                        item {
                            IconValueRow(
                                icon = Icons.Rounded.Animation,
                                title = "Animation Selector",
                                value = settings.lyricsStyle.displayName,
                                onClick = { showLyricsStyleDialog = true }
                            )
                        }
                        item {
                            IconToggleRow(
                                icon = Icons.Rounded.Lyrics,
                                title = "Synced lyrics",
                                checked = settings.lrclibEnabled,
                                onCheckedChange = onLrclibEnabledChange
                            )
                        }
                        item {
                            IconToggleRow(
                                icon = Icons.Rounded.BlurCircular,
                                title = "Blur unfocused lyrics",
                                checked = settings.blurUnfocusedLyrics,
                                onCheckedChange = onBlurUnfocusedLyricsChange
                            )
                        }
                        item { PreferenceGroupHeading("Lyrics Background", showTopDivider = true) }
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                LyricsBackgroundMode.entries.forEach { bgMode ->
                                    val isSelected = settings.lyricsBackgroundMode == bgMode
                                    val rowBg by animateColorAsState(
                                        targetValue = if (isSelected) tokens.selectedRowBg else Color.Transparent,
                                        animationSpec = tween(180),
                                        label = "settings_lyrics_bg_row"
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(rowBg)
                                            .pressableScale(pressedScale = 0.97f)
                                            .clickable { onLyricsBackgroundModeChange(bgMode) }
                                            .padding(horizontal = 10.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        LyricsBackgroundSwatch(
                                            mode = bgMode,
                                            previewColors = listOf(
                                                tokens.accent,
                                                Color(0xFFB44C6D),
                                                Color(0xFF2D6A8A),
                                                if (tokens.isDark) Color(0xFF101119) else Color(0xFF2A2D45)
                                            )
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = bgMode.displayName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = tokens.textPrimary
                                            )
                                            Text(
                                                text = bgMode.subtitle,
                                                style = MaterialTheme.typography.bodySmall,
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
                        item { Spacer(modifier = Modifier.height(150.dp)) }
                    }
                }

                SettingsDestination.GRAPHICS -> {
                    val hasCustomBg = settings.customBackgroundImageUri.isNotBlank()
                    SubPageShell(title = "Look and Feel", onBack = { page = graphicsBackDest }) {
                        item {
                            DeviceLoadHudCard(
                                blurEnabled = settings.blurNavBar && !settings.reducedEffects,
                                blurRadiusDp = settings.blurRadiusDp,
                                bgStyle = if (hasCustomBg) HomeBackgroundStyle.OFF else settings.homeBackgroundStyle,
                                parallaxEnabled = !hasCustomBg && settings.homeBackgroundParallaxEnabled,
                                forceMaxRefreshRate = settings.forceMaxRefreshRate,
                                reducedEffects = settings.reducedEffects,
                                modifier = Modifier
                                    .scrollCurveItem()
                                    .padding(vertical = 4.dp)
                            )
                        }

                        item { PreferenceGroupHeading("Theme & Dynamic Colors", showTopDivider = false, addTopSpacing = true) }
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(tokens.surfaceElevated)
                                    .border(0.75.dp, tokens.glassBorder, RoundedCornerShape(999.dp))
                                    .padding(4.dp)
                            ) {
                                listOf(AppThemeMode.LIGHT to "Light", AppThemeMode.DARK to "Dark").forEach { (mode, label) ->
                                    val selected = settings.themeMode == mode
                                    val pillBg by animateColorAsState(
                                        targetValue = if (selected) tokens.accent else Color.Transparent,
                                        animationSpec = tween(200),
                                        label = "lf_theme_pill_${mode.name}"
                                    )
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(pillBg)
                                            .clickable { onThemeModeChange(mode) }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) tokens.onAccent else tokens.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                        if (settings.themeMode != AppThemeMode.LIGHT) {
                            item {
                                IconToggleRow(
                                    icon = Icons.Rounded.Opacity,
                                    title = "OLED Dark",
                                    subtitle = if (settings.pureBlackDark) "Pure #000000 black background" else "Deep slate dark surface",
                                    checked = settings.pureBlackDark,
                                    onCheckedChange = onPureBlackDarkChange
                                )
                            }
                        }
                        item {
                            IconToggleRow(
                                icon = Icons.Rounded.ColorLens,
                                title = "Dynamic Theme",
                                subtitle = "Theme Home, MiniPlayer, NavBar & accents from playing song",
                                checked = settings.dynamicSongTheme,
                                onCheckedChange = onDynamicColorChange
                            )
                        }

                        item { PreferenceGroupHeading("Background", showTopDivider = true) }
                        item {
                            IconValueRow(
                                icon = Icons.Rounded.Wallpaper,
                                title = "Home background",
                                value = if (hasCustomBg) "Disabled" else settings.homeBackgroundStyle.displayName,
                                enabled = !hasCustomBg,
                                onClick = { showHomeBgStyleDialog = true }
                            )
                        }
                        item {
                            val rowShape = RoundedCornerShape(20.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .scrollCurveItem()
                                    .padding(vertical = 4.dp)
                                    .clip(rowShape)
                                    .background(tokens.surfaceElevated)
                                    .border(
                                        width = if (hasCustomBg) 1.dp else 0.75.dp,
                                        color = if (hasCustomBg) tokens.accent.copy(alpha = 0.55f) else tokens.glassBorder,
                                        shape = rowShape
                                    )
                                    .pressableScale(pressedScale = 0.98f)
                                    .clickable { customBgPicker.launch("image/*") }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(tokens.accentSoft.copy(alpha = 0.22f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (hasCustomBg) {
                                        AlbumArt(
                                            artworkUri = settings.customBackgroundImageUri,
                                            seed = "bg",
                                            shape = CircleShape,
                                            maxSizePx = 128,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Image,
                                            contentDescription = null,
                                            tint = tokens.accent,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Custom image background",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.textPrimary
                                    )
                                    Text(
                                        text = if (hasCustomBg) {
                                            "Fixed wallpaper active • tap to change"
                                        } else {
                                            "Pick any photo from your device files"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (hasCustomBg) {
                                    IconButton(
                                        onClick = onClearCustomBackground,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove custom background",
                                            tint = tokens.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Image,
                                        contentDescription = "Choose image",
                                        tint = tokens.accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                        if (hasCustomBg) {
                            item {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .scrollCurveItem()
                                        .padding(horizontal = 4.dp, vertical = 8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Blur level",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.textPrimary
                                        )
                                        Text(
                                            text = "${settings.customBackgroundBlurLevel.toInt()}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = tokens.accent
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    M3DottedSlider(
                                        value = settings.customBackgroundBlurLevel,
                                        onValueChange = onCustomBgBlurChange,
                                        valueRange = 0f..80f
                                    )
                                }
                            }
                            item {
                                IconToggleRow(
                                    icon = Icons.Rounded.ColorLens,
                                    title = "Pick color from custom image",
                                    subtitle = "Extract app theme colors from wallpaper (turns off Dynamic Theme)",
                                    checked = settings.colorFromCustomBg,
                                    onCheckedChange = onColorFromCustomBgChange
                                )
                            }
                        }
                        item {
                            IconToggleRow(
                                icon = Icons.Rounded.AutoAwesome,
                                title = "Random on startup",
                                subtitle = if (hasCustomBg) "Disabled while custom background is set" else "Pick a fresh ambient background each launch",
                                checked = settings.randomBackgroundOnStartup,
                                enabled = !hasCustomBg,
                                onCheckedChange = onRandomBackgroundOnStartupChange
                            )
                        }
                        item {
                            IconToggleRow(
                                icon = Icons.Rounded.SwapHoriz,
                                title = "Motion parallax",
                                subtitle = if (hasCustomBg) "Custom wallpaper stays fixed in place" else "Subtle accelerometer depth tilt for effects",
                                checked = settings.homeBackgroundParallaxEnabled,
                                enabled = !hasCustomBg,
                                onCheckedChange = onHomeBackgroundParallaxChange
                            )
                        }
                        if (!hasCustomBg && (settings.homeBackgroundStyle != HomeBackgroundStyle.OFF || settings.randomBackgroundOnStartup)) {
                            item {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .scrollCurveItem()
                                        .padding(horizontal = 4.dp, vertical = 8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Background brightness", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                                        Text("${(settings.homeBackgroundBrightness * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, color = tokens.accent)
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    M3DottedSlider(
                                        value = settings.homeBackgroundBrightness,
                                        onValueChange = onHomeBackgroundBrightnessChange,
                                        valueRange = 0.15f..1.0f
                                    )
                                }
                            }
                        }

                        item { PreferenceGroupHeading("Blur & Surfaces", showTopDivider = true) }
                        item {
                            IconToggleRow(
                                icon = Icons.Rounded.BlurOn,
                                title = "Blur effects",
                                subtitle = "Translucent frosted glass nav bar & mini player",
                                checked = settings.blurNavBar && !settings.reducedEffects,
                                onCheckedChange = onBlurNavBarChange
                            )
                        }
                        if (settings.blurNavBar && !settings.reducedEffects) {
                            item {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .scrollCurveItem()
                                        .padding(horizontal = 4.dp, vertical = 8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Blur radius", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                                        Text("${settings.blurRadiusDp.toInt()} dp", style = MaterialTheme.typography.labelLarge, color = tokens.accent)
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    M3DottedSlider(
                                        value = settings.blurRadiusDp,
                                        onValueChange = onBlurRadiusDpChange,
                                        valueRange = 6f..40f
                                    )
                                }
                            }
                        }
                        item {
                            IconToggleRow(
                                icon = Icons.Rounded.BlurCircular,
                                title = "Transition blur",
                                subtitle = "Iris feather blur wipe across Home carousel slides",
                                checked = settings.transitionBlur,
                                onCheckedChange = onTransitionBlurChange
                            )
                        }
                        item {
                            IconToggleRow(
                                icon = Icons.Rounded.Opacity,
                                title = "Reduced Glass Effect",
                                subtitle = if (settings.reducedEffects) "Blur & fluid gradients paused" else "Blur & fluid gradients active",
                                checked = settings.reducedEffects,
                                onCheckedChange = onReducedEffectsChange
                            )
                        }
                        item { Spacer(modifier = Modifier.height(150.dp)) }
                    }
                }

                SettingsDestination.SPOTIFY_CANVAS -> {
                    SpotifyCanvasSubPage(
                        settings = settings,
                        authState = spotifyCanvasAuth,
                        onBack = { page = SettingsDestination.APPEARANCE },
                        onDisableCanvasChange = onSpotifyCanvasDisabledChange,
                        onPrioritizeCanvasChange = onSpotifyCanvasPrioritizeChange,
                        onAutoHideControlsChange = onSpotifyCanvasAutoHideChange,
                        onSaveCookie = onSaveSpotifySpDc,
                        onRemoveCookie = onRemoveSpotifySpDc
                    )
                }

                SettingsDestination.APP_UPDATE -> {
                    AppUpdateSubPage(
                        state = updateUiState,
                        onBack = { page = SettingsDestination.MAIN },
                        onCheckForUpdates = onCheckForUpdates,
                        onSelectAsset = onSelectUpdateAsset,
                        onDownloadAndVerify = onDownloadAndVerifyUpdate,
                        onInstallOrRequestPermission = onInstallVerifiedUpdate,
                        onRefreshInstallPermission = onRefreshInstallPermission
                    )
                }

                SettingsDestination.ANNOUNCEMENTS -> {
                    AnnouncementsSubPage(
                        state = announcementsUiState,
                        onBack = { page = SettingsDestination.MAIN },
                        onRefresh = onCheckAnnouncements,
                        onMarkRead = onMarkAnnouncementRead,
                        onMarkAllRead = onMarkAllAnnouncementsRead
                    )
                }

                SettingsDestination.BACKUP_RESTORE -> {
                    BackupRestoreSettingsPage(
                        state = backupRestoreState,
                        onCreateBackup = onCreateCsvBackup,
                        onInspectRestoreUri = onInspectRestoreCsvUri,
                        onConfirmRestore = onConfirmRestoreCsv,
                        onDismissPendingRestore = onDismissPendingRestore,
                        onDismissStatus = onDismissBackupStatus,
                        onBack = { page = SettingsDestination.MAIN }
                    )
                }

                SettingsDestination.ABOUT -> {
                    AboutNivakSubPage(
                        versionName = updateUiState.currentVersionName,
                        onBack = { page = SettingsDestination.MAIN },
                        onShowMessage = onShowMessage
                    )
                }

                SettingsDestination.EQUALIZER -> {
                    AudioLabEqualizerScreen(
                        onBack = { page = SettingsDestination.AUDIO_LAB },
                        isPlaying = isPlaying,
                        audioSessionId = audioPipelineTelemetry.audioSessionId,
                    )
                }

                SettingsDestination.STREAMING -> {
                    TelegramStreamingSubPage(
                        settings = settings,
                        uiState = telegramUiState,
                        onBack = { page = SettingsDestination.MAIN },
                        onEnabledChange = onTelegramEnabledChange,
                        onQualityChange = onTelegramQualityChange,
                        onConnect = onSaveTelegramCredentials,
                        onSaveConfigOnly = onSaveTelegramConfigOnly,
                        onSubmitPhone = onSubmitTelegramPhone,
                        onSubmitCode = onSubmitTelegramCode,
                        onSubmitPassword = onSubmitTelegramPassword,
                        onLoadChats = onLoadTelegramChats,
                        onOpenPublicChannel = onOpenPublicTelegramChannel,
                        onScanChat = onScanTelegramChat,
                        onPlayTrack = onPlayTelegramTrack,
                        onClearCache = onClearTelegramCache,
                        onLogOut = onLogOutTelegram
                    )
                }

                SettingsDestination.ADDONS -> {
                    addonsPageContent?.invoke { page = SettingsDestination.AUDIO_LAB }
                }

                SettingsDestination.INTEGRATIONS -> {
                    IntegrationsHubPage(
                        settings = settings,
                        state = integrationsState,
                        actions = integrationsActions,
                        onOpenDiscord = { page = SettingsDestination.DISCORD_RPC },
                        onOpenLastfm = { page = SettingsDestination.LASTFM },
                        onBack = { page = SettingsDestination.PROFILE }
                    )
                }

                SettingsDestination.DISCORD_RPC -> {
                    DiscordSettingsPage(
                        settings = settings,
                        state = integrationsState,
                        actions = integrationsActions,
                        onBack = { page = SettingsDestination.PROFILE }
                    )
                }

                SettingsDestination.LASTFM -> {
                    LastFmSettingsPage(
                        settings = settings,
                        state = integrationsState,
                        actions = integrationsActions,
                        onBack = { page = SettingsDestination.PROFILE }
                    )
                }
            }
        }

        if (showPlayerThemeDialog) {
            PlayerThemePickerDialog(
                selected = settings.playerTheme,
                onSelect = { onPlayerThemeChange(it); showPlayerThemeDialog = false },
                onDismiss = { showPlayerThemeDialog = false }
            )
        }

        if (showTransitionDialog) {
            ObsidianOptionDialog(
                title = "Transition Theme",
                options = MusicChangeTransition.entries.map { it to it.displayName },
                selected = settings.musicChangeTransition,
                onSelect = { onMusicTransitionChange(it); showTransitionDialog = false },
                onDismiss = { showTransitionDialog = false }
            )
        }

        if (showLyricsStyleDialog) {
            LyricsStylePickerDialog(
                selected = settings.lyricsStyle,
                onSelect = { onLyricsStyleChange(it); showLyricsStyleDialog = false },
                onDismiss = { showLyricsStyleDialog = false }
            )
        }

        if (showLyricsBgDialog) {
            LyricsBackgroundPickerDialog(
                selected = settings.lyricsBackgroundMode,
                onSelect = { onLyricsBackgroundModeChange(it); showLyricsBgDialog = false },
                onDismiss = { showLyricsBgDialog = false }
            )
        }

        if (showProgressStyleDialog) {
            ProgressBarPickerDialog(
                selected = settings.progressBarStyle,
                onSelect = { onProgressBarStyleChange(it); showProgressStyleDialog = false },
                onDismiss = { showProgressStyleDialog = false }
            )
        }

        if (showLyricsSourcesDialog) {
            LyricsSourcesDialog(
                enabled = settings.enabledLyricsProviders,
                order = settings.lyricsProviderOrder,
                prioritizeWordSync = settings.prioritizeWordSync,
                onSave = { en, ord, prio ->
                    onSaveLyricsSources(en, ord, prio)
                    showLyricsSourcesDialog = false
                },
                onDismiss = { showLyricsSourcesDialog = false }
            )
        }

        if (showThemeModeDialog) {
            ObsidianOptionDialog(
                title = "Theme Mode",
                options = listOf(AppThemeMode.LIGHT to "Light", AppThemeMode.DARK to "Dark"),
                selected = settings.themeMode,
                onSelect = { onThemeModeChange(it); showThemeModeDialog = false },
                onDismiss = { showThemeModeDialog = false }
            )
        }

        if (showQuickPicksModeDialog) {
            ObsidianOptionDialog(
                title = "Quick Picks display mode",
                options = QuickPicksDisplayMode.entries.map { it to "${it.displayName} • ${it.subtitle}" },
                selected = settings.quickPicksDisplayMode,
                onSelect = { onQuickPicksDisplayModeChange(it); showQuickPicksModeDialog = false },
                onDismiss = { showQuickPicksModeDialog = false }
            )
        }

        if (showHomeBgStyleDialog) {
            HomeBackgroundPickerDialog(
                selected = settings.homeBackgroundStyle,
                onSelect = { onHomeBackgroundStyleChange(it); showHomeBgStyleDialog = false },
                onDismiss = { showHomeBgStyleDialog = false }
            )
        }

        if (showDefaultLibraryTabDialog) {
            ObsidianOptionDialog(
                title = "Default Library Tab",
                options = listOf(
                    com.nivak.player.domain.model.LibraryFilter.PLAYLISTS to "Playlists",
                    com.nivak.player.domain.model.LibraryFilter.ALBUMS to "Albums",
                    com.nivak.player.domain.model.LibraryFilter.ARTISTS to "Artists",
                    com.nivak.player.domain.model.LibraryFilter.FOLDERS to "Folders"
                ),
                selected = settings.defaultLibraryTab,
                onSelect = { onDefaultLibraryTabChange(it); showDefaultLibraryTabDialog = false },
                onDismiss = { showDefaultLibraryTabDialog = false }
            )
        }
    }

    if (showNameDialog) {
        var draft by remember { mutableStateOf(settings.userName) }
        AlertDialog(
            onDismissRequest = { showNameDialog = false },
            containerColor = tokens.dialogBg,
            title = { Text("Edit Display Name", color = tokens.textPrimary) },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text("Your name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = { onUpdateName(draft); showNameDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryButtonBg, contentColor = tokens.primaryButtonFg)
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showNameDialog = false }) { Text("Cancel", color = tokens.textSecondary) } }
        )
    }

    if (showFolderDialog) {
        AlertDialog(
            onDismissRequest = { showFolderDialog = false },
            containerColor = tokens.dialogBg,
            title = { Text("Music Folders", color = tokens.textPrimary) },
            text = {
                if (folders.isEmpty()) {
                    Text("No folders discovered yet. Rescan your library first.", color = tokens.textSecondary)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        folders.forEach { folder ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(folder.name, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary, maxLines = 1)
                                    Text("${folder.songCount} tracks", style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
                                }
                                NivakSwitch(
                                    checked = !folder.isExcluded,
                                    onCheckedChange = { include -> onToggleFolderExclusion(folder.path, !include) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showFolderDialog = false }) { Text("Done", color = tokens.accent) } }
        )
    }
}

@Composable
private fun SubtleDivider() {
    HorizontalDivider(color = NivakThemeTokens.colors.divider, thickness = 0.6.dp)
}

@Composable
private fun SubPageShell(
    title: String,
    onBack: () -> Unit,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val hasAmbient = LocalHasGlobalAmbientBg.current
    val viewport = rememberScrollCurveViewport()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (hasAmbient) Color.Transparent else tokens.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(tokens.iconCircleBg)
                    .pressableScale(pressedScale = 0.88f)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = tokens.textPrimary, modifier = Modifier.size(19.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(title, style = MaterialTheme.typography.headlineMedium, color = tokens.textPrimary)
        }
        CompositionLocalProvider(LocalScrollCurveViewport provides viewport) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .scrollCurveViewport(viewport),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                content = content
            )
        }
    }
}

@Composable
private fun FlatNavRow(title: String, onClick: () -> Unit) {
    val tokens = NivakThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .pressableScale(pressedScale = 0.97f)
            .clickable(onClick = onClick)
            .padding(vertical = 17.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
        Icon(Icons.Rounded.ChevronRight, null, tint = tokens.textMuted, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun SectionCapHeader(text: String, showTopDivider: Boolean = false) {
    PreferenceGroupHeading(title = text, showTopDivider = showTopDivider, addTopSpacing = true)
}

@Composable
fun SettingsSearchHitRow(
    hit: SettingsSearchHit,
    onNavigate: (SettingsDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .pressableScale(pressedScale = 0.98f)
            .clickable { onNavigate(hit.destination) }
            .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularSettingIcon(hit.icon)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = hit.title,
                style = MaterialTheme.typography.titleSmall,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val hideToggleDesc = hit is SettingsSearchHit.ToggleHit && (
                hit.destination == SettingsDestination.PLAYBACK ||
                    hit.destination == SettingsDestination.CONTENT_PREFERENCES ||
                    hit.destination == SettingsDestination.ADDONS
                )
            Text(
                text = buildString {
                    append(hit.categoryLabel)
                    if (!hideToggleDesc && hit.subtitle.isNotBlank()) {
                        append(" • ")
                        append(hit.subtitle)
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        when (hit) {
            is SettingsSearchHit.ToggleHit -> {
                NivakSwitch(
                    checked = hit.checked,
                    onCheckedChange = { if (hit.enabled) hit.onToggle(it) },
                    enabled = hit.enabled
                )
            }
            is SettingsSearchHit.MenuHit -> {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Open ${hit.title}",
                    tint = tokens.textMuted,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun ProfileAndIntegrationsSubPage(
    settings: AppSettings,
    userName: String,
    ytSignedIn: Boolean,
    ytAccountLabel: String,
    ytAccountHandle: String,
    ytAvatarUrl: String?,
    socialState: SocialUiState,
    onUpdateSocialProfile: (String, String) -> Unit,
    onSetSocialStatus: (FriendPresenceStatus) -> Unit,
    onAppLogsEnabledChange: (Boolean) -> Unit,
    onAppLogsFolderSelected: (Uri) -> Unit,
    onSyncWithYtMusicChange: (Boolean) -> Unit,
    poTokenState: com.nivak.player.data.ytmusic.PoTokenUiState,
    onOpenPoToken: () -> Unit,
    onShowMessage: (String) -> Unit,
    integrationsState: IntegrationsUiState,
    integrationsActions: IntegrationsActions,
    onEditUserName: () -> Unit,
    onOpenYtLogin: () -> Unit,
    onSignOutYt: () -> Unit,
    onOpenDiscord: () -> Unit,
    onOpenLastfm: () -> Unit,
    onBack: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val context = LocalContext.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val nameFocusRequester = remember { FocusRequester() }
    val activeName = socialState.selfDisplayName
        .ifBlank { if (ytSignedIn) ytAccountLabel else userName }
        .ifBlank { "Listener" }
    val activeAvatar = socialState.selfAvatar.ifBlank { ytAvatarUrl.orEmpty() }
    var showStatusMenu by remember { mutableStateOf(false) }
    var isEditingName by remember { mutableStateOf(false) }
    var nameDraft by remember(activeName) { mutableStateOf(activeName.take(16)) }

    LaunchedEffect(isEditingName) {
        if (isEditingName) {
            kotlinx.coroutines.delay(60L)
            runCatching { nameFocusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            encodeSocialAvatarBase64(context, uri)?.let { encoded ->
                onUpdateSocialProfile(activeName, encoded)
                onShowMessage("Profile avatar updated")
            }
        }
    }

    val logsFolderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(treeUri, flags)
            }
            onAppLogsFolderSelected(treeUri)
        } else {
            onShowMessage("App logs cancelled — no folder selected")
        }
    }

    fun saveCustomName() {
        val cleaned = nameDraft.trim().take(16)
        if (cleaned.isNotBlank()) {
            onUpdateSocialProfile(cleaned, socialState.selfAvatar)
            onShowMessage("Name updated")
        }
        isEditingName = false
        keyboardController?.hide()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (LocalHasGlobalAmbientBg.current) Color.Transparent else tokens.background)
    ) {
        // Custom top bar with mini exit (sign-out) icon on the top right
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = tokens.textPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Profile & Integrations",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary,
                modifier = Modifier.weight(1f)
            )
            if (ytSignedIn) {
                IconButton(onClick = onSignOutYt, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                        contentDescription = "Sign out",
                        tint = tokens.textPrimary,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            item {
                PreferenceGroupHeading("Account Details", showTopDivider = false)
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Tappable larger avatar with mini pencil badge for status selection
                    var statusAnchorBounds by remember { mutableStateOf<Rect?>(null) }
                    Box {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .onGloballyPositioned { statusAnchorBounds = it.boundsInRoot() }
                                .clickable { showStatusMenu = true }
                        ) {
                            SocialUserAvatar(
                                name = activeName,
                                avatar = activeAvatar,
                                size = 82.dp,
                                status = socialState.effectiveStatus
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(2.dp)
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(tokens.surfaceElevated)
                                    .border(1.dp, tokens.divider, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Change status",
                                    tint = tokens.textPrimary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                        NivakContextMenu(
                            expanded = showStatusMenu,
                            onDismiss = { showStatusMenu = false },
                            title = "Presence Status",
                            anchorBoundsInRoot = statusAnchorBounds,
                            actions = FriendPresenceStatus.entries.map { st ->
                                val selected = socialState.preferredStatus == st
                                ContextMenuAction(
                                    label = if (selected) "${st.label} (Active)" else st.label,
                                    icon = if (selected) Icons.Rounded.Check else Icons.Rounded.Person,
                                    onClick = { onSetSocialStatus(st) }
                                )
                            }
                        )
                    }

                    Spacer(modifier = Modifier.width(18.dp))

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isEditingName) {
                            OutlinedTextField(
                                value = nameDraft,
                                onValueChange = { if (it.length <= 16) nameDraft = it },
                                singleLine = true,
                                label = { Text("Name (max 16)") },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { saveCustomName() }),
                                trailingIcon = {
                                    IconButton(onClick = { saveCustomName() }) {
                                        Icon(Icons.Rounded.Check, contentDescription = "Save name", tint = tokens.accent)
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = tokens.accent,
                                    unfocusedBorderColor = tokens.divider,
                                    focusedTextColor = tokens.textPrimary,
                                    unfocusedTextColor = tokens.textPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(nameFocusRequester)
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = activeName,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                IconButton(
                                    onClick = {
                                        nameDraft = activeName.take(16)
                                        isEditingName = true
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = "Edit name",
                                        tint = tokens.textSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        Text(
                            text = if (ytSignedIn) ytAccountHandle.ifBlank { "YouTube Music • Signed in" } else "@local-library",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (socialState.selfFriendId.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(tokens.accent.copy(alpha = 0.14f))
                                    .clickable {
                                        clipboard.setText(AnnotatedString(socialState.selfFriendId))
                                        onShowMessage("Copied ID ${socialState.selfFriendId}")
                                    }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Friend ID: ${socialState.selfFriendId}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.accent
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Copy",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textSecondary
                                )
                            }
                        }
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = {
                            avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = tokens.accent.copy(alpha = if (tokens.isDark) 0.22f else 0.16f),
                            contentColor = tokens.accent
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .pressableScale(0.96f)
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Add photo", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    FilledTonalButton(
                        onClick = {
                            onUpdateSocialProfile(activeName, "")
                            onShowMessage(if (ytSignedIn && !ytAvatarUrl.isNullOrBlank()) "Using Google profile picture" else "Custom image removed")
                        },
                        enabled = socialState.selfAvatar.isNotBlank(),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (socialState.selfAvatar.isNotBlank()) MaterialTheme.colorScheme.errorContainer else tokens.surfaceElevated,
                            contentColor = if (socialState.selfAvatar.isNotBlank()) MaterialTheme.colorScheme.onErrorContainer else tokens.textMuted
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .pressableScale(0.96f)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Delete photo", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (!ytSignedIn) {
                item {
                    Button(
                        onClick = onOpenYtLogin,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                            .height(46.dp)
                    ) {
                        Icon(Icons.Rounded.AccountCircle, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sign in with Google", fontWeight = FontWeight.Bold)
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSyncWithYtMusicChange(!settings.syncWithYtMusic) }
                        .padding(vertical = 13.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularSettingIcon(Icons.Rounded.Sync)
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Sync with YouTube Music", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                        Text(
                            if (ytSignedIn) {
                                "Automatically sync playlists, liked songs, artists & albums"
                            } else {
                                "Sign in with Google to sync your library automatically"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    NivakSwitch(
                        checked = settings.syncWithYtMusic,
                        onCheckedChange = onSyncWithYtMusicChange
                    )
                }
            }

        item {
            PreferenceGroupHeading("Integrations", showTopDivider = false, addTopSpacing = true)
        }
        item {
            val discordStatus = when {
                !integrationsState.hasDiscordToken -> "Tap to connect Discord Rich Presence"
                !settings.discordRpcEnabled -> "Connected • Rich Presence off"
                settings.discordUsername.isNotBlank() -> "Sharing as @${settings.discordUsername}"
                else -> "Sharing listens on Discord"
            }
            IconSettingRow(
                icon = DiscordMarkIcon,
                title = "Discord Rich Presence",
                subtitle = discordStatus,
                onClick = onOpenDiscord
            )
        }
        item {
            val lastfmConnected = integrationsState.lastfmHasSession
            val lastfmSubtitle = if (lastfmConnected && settings.lastfmUsername.isNotBlank()) {
                "Signed in as ${settings.lastfmUsername}"
            } else if (lastfmConnected) {
                "Connected to Last.fm"
            } else {
                "Tap to sign in and scrobble listens"
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .pressableScale(pressedScale = 0.98f)
                    .clickable(onClick = onOpenLastfm)
                    .padding(vertical = 13.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularSettingIcon(Icons.Rounded.History)
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Last.fm", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                    Text(
                        lastfmSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                NivakSwitch(
                    checked = settings.lastfmEnabled && lastfmConnected,
                    onCheckedChange = { enabled ->
                        if (enabled && !lastfmConnected) {
                            onOpenLastfm()
                        } else {
                            integrationsActions.onSetLastfmEnabled(enabled)
                        }
                    }
                )
            }
        }
        item {
            PreferenceGroupHeading("Diagnostics", showTopDivider = false, addTopSpacing = true)
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .pressableScale(pressedScale = 0.98f)
                    .clickable(onClick = onOpenPoToken)
                    .padding(vertical = 13.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularSettingIcon(Icons.Rounded.Key)
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("PO Token", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                    Text(
                        poTokenState.statusSummary(),
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Open PO Token Generator",
                    tint = tokens.textMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        item {
            val logsRemainingMs = remember(settings.appLogsEnabled, settings.appLogsEnabledAtMs) {
                if (!settings.appLogsEnabled) 0L
                else com.nivak.player.util.AppLogger.remainingMs(context)
            }
            val folderLabel = remember(settings.appLogsEnabled) {
                com.nivak.player.util.AppLogger.getLogFolderLabel(context)
            }
            val logsSubtitle = if (settings.appLogsEnabled && logsRemainingMs > 0L) {
                val hours = logsRemainingMs / 3_600_000L
                val mins = (logsRemainingMs % 3_600_000L) / 60_000L
                val where = if (folderLabel.isNotBlank()) " → $folderLabel/${com.nivak.player.util.AppLogger.currentLogFileName()}" else ""
                "Recording$where • off in ${hours}h ${mins}m"
            } else {
                "Off by default • prompts for folder • auto-off in 24h"
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        if (!settings.appLogsEnabled) {
                            logsFolderPicker.launch(null)
                        } else {
                            onAppLogsEnabledChange(false)
                        }
                    }
                    .padding(vertical = 13.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularSettingIcon(Icons.Rounded.BugReport)
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("App logs", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                    Text(
                        logsSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                NivakSwitch(
                    checked = settings.appLogsEnabled,
                    onCheckedChange = { enable ->
                        if (enable) logsFolderPicker.launch(null) else onAppLogsEnabledChange(false)
                    }
                )
            }
        }
        item { Spacer(modifier = Modifier.height(150.dp)) }
        }
    }
}

@Composable
private fun IconSettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    onClick: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .scrollCurveItem()
            .padding(vertical = 4.dp)
            .clip(shape)
            .background(tokens.surfaceElevated)
            .border(0.75.dp, tokens.glassBorder, shape)
            .pressableScale(pressedScale = 0.98f)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularSettingIcon(icon)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = tokens.textMuted, modifier = Modifier.size(19.dp))
    }
}

@Composable
private fun IconValueRow(
    icon: ImageVector,
    title: String,
    value: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .scrollCurveItem()
            .padding(vertical = 4.dp)
            .clip(shape)
            .background(tokens.surfaceElevated)
            .border(0.75.dp, tokens.glassBorder, shape)
            .graphicsLayer { alpha = if (enabled) 1f else 0.48f }
            .then(if (enabled) Modifier.pressableScale(pressedScale = 0.98f).clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularSettingIcon(icon)
        Spacer(modifier = Modifier.width(14.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = tokens.accent)
        Spacer(modifier = Modifier.width(4.dp))
        Icon(Icons.Rounded.ChevronRight, null, tint = tokens.textMuted, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun IconToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .scrollCurveItem()
            .padding(vertical = 4.dp)
            .clip(shape)
            .background(tokens.surfaceElevated)
            .border(0.75.dp, tokens.glassBorder, shape)
            .graphicsLayer { alpha = if (enabled) 1f else 0.48f }
            .then(if (enabled) Modifier.clickable { onCheckedChange(!checked) } else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularSettingIcon(icon)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        NivakSwitch(
            checked = checked,
            onCheckedChange = { if (enabled) onCheckedChange(it) }
        )
    }
}

@Composable
private fun PlainToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val tokens = NivakThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(start = 56.dp, end = 2.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
        NivakSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PlainNavRow(title: String, subtitle: String?, onClick: () -> Unit) {
    val tokens = NivakThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(start = 56.dp, end = 2.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary, modifier = Modifier.weight(1f))
        if (!subtitle.isNullOrBlank()) {
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
            Spacer(modifier = Modifier.width(4.dp))
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = tokens.textMuted, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun CircularSettingIcon(icon: ImageVector) {
    val tokens = NivakThemeTokens.colors
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(tokens.accent.copy(alpha = if (tokens.isDark) 0.16f else 0.12f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, tint = tokens.accent, modifier = Modifier.size(19.dp))
    }
}

@Composable
private fun <T> ObsidianOptionDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    swatchFor: ((T) -> Color)? = null
) {
    val tokens = NivakThemeTokens.colors
    GlassOverlayCard(
        title = title,
        centeredHeader = true,
        showCloseButton = false,
        onDismiss = onDismiss
    ) { dismissAnimated ->
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            options.forEach { (value, label) ->
                val isSelected = value == selected
                val rowBg by animateColorAsState(if (isSelected) tokens.selectedRowBg else Color.Transparent, tween(180), label = "opt_bg")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(rowBg)
                        .pressableScale(pressedScale = 0.96f)
                        .clickable {
                            dismissAnimated()
                            onSelect(value)
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (swatchFor != null) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(swatchFor(value))
                                .border(0.75.dp, tokens.divider, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) tokens.textPrimary else tokens.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    if (isSelected) Icon(Icons.Rounded.Check, null, tint = tokens.accent, modifier = Modifier.size(19.dp))
                }
            }
        }
    }
}

@Composable
private fun LyricsSourcesDialog(
    enabled: Set<String>,
    order: List<String>,
    prioritizeWordSync: Boolean,
    onSave: (Set<String>, List<String>, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    var selected by remember { mutableStateOf(enabled) }
    var ordered by remember {
        mutableStateOf(
            (order + LyricsProvider.defaultOrder.map { it.name })
                .distinct()
                .mapNotNull { n -> runCatching { LyricsProvider.valueOf(n) }.getOrNull() }
        )
    }
    var prioWord by remember { mutableStateOf(prioritizeWordSync) }

    GlassOverlayCard(
        title = "Lyrics sources",
        centeredHeader = true,
        showCloseButton = false,
        onDismiss = onDismiss
    ) { dismissAnimated ->
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (prioWord) tokens.selectedRowBg else tokens.surfaceElevated)
                    .clickable { prioWord = !prioWord }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Prioritize word-by-word sync",
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                NivakSwitch(checked = prioWord, onCheckedChange = { prioWord = it })
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyColumn(modifier = Modifier.heightIn(max = 310.dp)) {
                itemsIndexed(ordered, key = { _, p -> p.name }) { idx, provider ->
                    val isChecked = provider.name in selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isChecked) tokens.selectedRowBg else Color.Transparent)
                            .clickable {
                                selected = if (isChecked) selected - provider.name else selected + provider.name
                            }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isChecked) tokens.accent else Color.Transparent)
                                .border(1.5.dp, if (isChecked) tokens.accent else tokens.textMuted, RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isChecked) Icon(Icons.Rounded.Check, null, tint = tokens.onAccent, modifier = Modifier.size(15.dp))
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(provider.displayName, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                            Text(provider.tag, style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
                        }
                        IconButton(
                            enabled = idx > 0,
                            onClick = {
                                if (idx > 0) {
                                    val copy = ordered.toMutableList()
                                    val item = copy.removeAt(idx)
                                    copy.add(idx - 1, item)
                                    ordered = copy
                                }
                            },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowUp, null, tint = if (idx > 0) tokens.textPrimary else tokens.textMuted.copy(alpha = 0.4f))
                        }
                        IconButton(
                            enabled = idx < ordered.lastIndex,
                            onClick = {
                                if (idx < ordered.lastIndex) {
                                    val copy = ordered.toMutableList()
                                    val item = copy.removeAt(idx)
                                    copy.add(idx + 1, item)
                                    ordered = copy
                                }
                            },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowDown, null, tint = if (idx < ordered.lastIndex) tokens.textPrimary else tokens.textMuted.copy(alpha = 0.4f))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = dismissAnimated) { Text("Cancel", color = tokens.textSecondary) }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        dismissAnimated()
                        onSave(selected, ordered.map { it.name }, prioWord)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryButtonBg, contentColor = tokens.primaryButtonFg)
                ) { Text("Done") }
            }
        }
    }
}


@Composable
private fun SpotifyCanvasSubPage(
    settings: AppSettings,
    authState: SpotifyCanvasAuthUiState,
    onBack: () -> Unit,
    onDisableCanvasChange: (Boolean) -> Unit,
    onPrioritizeCanvasChange: (Boolean) -> Unit,
    onAutoHideControlsChange: (Boolean) -> Unit,
    onSaveCookie: (String) -> Unit,
    onRemoveCookie: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    var cookieInput by remember { mutableStateOf("") }
    var showCookieText by remember { mutableStateOf(false) }

    SubPageShell(title = "Spotify Canvas", onBack = onBack) {
        item {
            val statusColor = when {
                authState.loginExpired -> MaterialTheme.colorScheme.error
                !settings.spotifyCanvasDisabled && authState.hasCookie -> tokens.accent
                else -> tokens.textSecondary
            }
            val statusText = when {
                authState.loginExpired -> "Login expired"
                !settings.spotifyCanvasDisabled && authState.hasCookie -> "Active • sp_dc encrypted on device"
                authState.hasCookie -> "Saved on device • Disable Canvas is ON"
                else -> "Off • No Spotify requests until enabled and sp_dc is saved"
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .border(
                        width = 0.8.dp,
                        color = if (authState.loginExpired) MaterialTheme.colorScheme.error.copy(alpha = 0.55f) else tokens.divider,
                        shape = RoundedCornerShape(16.dp)
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (authState.loginExpired) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = statusColor
                )
            }
        }

        item { SectionCapHeader("SPOTIFY SESSION (SP_DC)") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = cookieInput,
                    onValueChange = { cookieInput = it },
                    label = {
                        Text(if (authState.hasCookie) "sp_dc cookie (saved encrypted)" else "sp_dc cookie")
                    },
                    placeholder = {
                        Text(if (authState.hasCookie) "••••••••••••" else "Paste sp_dc value")
                    },
                    singleLine = true,
                    visualTransformation = if (showCookieText) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showCookieText = !showCookieText }) {
                            Icon(
                                imageVector = if (showCookieText) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showCookieText) "Hide cookie" else "Show cookie"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            val trimmed = cookieInput.trim()
                            if (trimmed.isNotEmpty()) {
                                onSaveCookie(trimmed)
                                cookieInput = ""
                                showCookieText = false
                            }
                        },
                        enabled = cookieInput.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.primaryButtonBg,
                            contentColor = tokens.primaryButtonFg
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Save")
                    }
                    OutlinedButton(
                        onClick = {
                            cookieInput = ""
                            showCookieText = false
                            onRemoveCookie()
                        },
                        enabled = authState.hasCookie || cookieInput.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Remove", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        item { SectionCapHeader("HOW TO GET SP_DC") }
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp, horizontal = 2.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "1. Open open.spotify.com in a desktop browser and sign in.",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )
                Text(
                    text = "2. Open DevTools -> Application -> Cookies -> open.spotify.com and copy the sp_dc value.",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )
                Text(
                    text = "3. Paste it above, tap Save, then turn Disable Canvas off. Your cookie is encrypted on this device and sent only to Spotify.",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )
            }
        }

        item { SectionCapHeader("CANVAS OPTIONS") }
        item {
            IconToggleRow(
                icon = Icons.Rounded.HideImage,
                title = "Disable Canvas",
                subtitle = if (settings.spotifyCanvasDisabled) "On — no Spotify Canvas requests are sent" else "Off — fetch Spotify Canvas when playing",
                checked = settings.spotifyCanvasDisabled,
                onCheckedChange = onDisableCanvasChange
            )
        }
        item {
            IconToggleRow(
                icon = Icons.Rounded.AutoAwesome,
                title = "Prioritize Canvas",
                subtitle = if (settings.spotifyCanvasPrioritize) "Prefer Spotify Canvas over Apple Music motion" else "Prefer Apple Music artwork first",
                checked = settings.spotifyCanvasPrioritize,
                onCheckedChange = onPrioritizeCanvasChange
            )
        }
        item {
            IconToggleRow(
                icon = Icons.Rounded.Tune,
                title = "Auto-hide controls (5s)",
                subtitle = "Fade player controls after 5s while looping Canvas",
                checked = settings.spotifyCanvasAutoHideControls,
                onCheckedChange = onAutoHideControlsChange
            )
        }
        item { Spacer(modifier = Modifier.height(150.dp)) }
    }
}

@Composable
private fun TelegramStreamingSubPage(
    settings: AppSettings,
    uiState: TelegramStreamUiState,
    onBack: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onQualityChange: (preferLossless: Boolean, detectFakeLossless: Boolean) -> Unit,
    onConnect: (apiId: String, apiHash: String, phone: String) -> Unit,
    onSaveConfigOnly: (apiId: String, apiHash: String, phone: String) -> Unit,
    onSubmitPhone: (String) -> Unit,
    onSubmitCode: (String) -> Unit,
    onSubmitPassword: (String) -> Unit,
    onLoadChats: () -> Unit,
    onOpenPublicChannel: (String) -> Unit,
    onScanChat: (TdLibChatItem) -> Unit,
    onPlayTrack: (TelegramAudioTrack) -> Unit,
    onClearCache: () -> Unit,
    onLogOut: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    var apiId by remember(settings.telegramApiId) { mutableStateOf(settings.telegramApiId) }
    var apiHash by remember(settings.telegramApiHash) { mutableStateOf(settings.telegramApiHash) }
    var phone by remember(settings.telegramPhoneNumber) { mutableStateOf(settings.telegramPhoneNumber) }
    var authCode by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var publicHandle by remember { mutableStateOf("") }
    var showHash by remember { mutableStateOf(false) }
    var showPassword by remember { mutableStateOf(false) }

    val authStep = uiState.authState.step

    SubPageShell(title = "Streaming", onBack = onBack) {
        item {
            IconToggleRow(
                icon = Icons.Rounded.CloudQueue,
                title = "Telegram TDLib Streaming",
                checked = settings.telegramEnabled,
                onCheckedChange = onEnabledChange
            )
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp, horizontal = 2.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "Direct On-Device TDLib (Up to 2 GB / 4 GB FLAC)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.textPrimary
                )
                Text(
                    text = "Streams lossless audio directly from your Telegram account, channels, and Saved Messages using native TDLib — no 20 MB limit, no bots, and no third-party servers. Credentials stay strictly on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )
            }
        }

        if (uiState.isBusy || uiState.statusText.isNotBlank()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (uiState.isError) MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                            else if (authStep == TdLibAuthStep.READY) tokens.accent.copy(alpha = 0.14f)
                            else tokens.surfaceElevated
                        )
                        .border(
                            0.75.dp,
                            if (uiState.isError) MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
                            else if (authStep == TdLibAuthStep.READY) tokens.accent.copy(alpha = 0.35f)
                            else tokens.divider,
                            RoundedCornerShape(14.dp)
                        )
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (uiState.isBusy || authStep == TdLibAuthStep.CONNECTING || authStep == TdLibAuthStep.LOGGING_OUT) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = tokens.accent)
                    }
                    Text(
                        text = uiState.statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (uiState.isError) MaterialTheme.colorScheme.error else tokens.textPrimary
                    )
                }
            }
        }

        // â”€â”€ Step 1: API Credentials & Connect â”€â”€
        if (authStep == TdLibAuthStep.IDLE || authStep == TdLibAuthStep.ERROR || authStep == TdLibAuthStep.CONNECTING) {
            item { SectionCapHeader("TELEGRAM API CREDENTIALS") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = apiId,
                        onValueChange = { apiId = it.filter { ch -> ch.isDigit() } },
                        label = { Text("API ID") },
                        placeholder = { Text("From my.telegram.org/apps") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = apiHash,
                        onValueChange = { apiHash = it.trim() },
                        label = { Text("API Hash (32-char hex)") },
                        placeholder = { Text("From my.telegram.org/apps") },
                        singleLine = true,
                        visualTransformation = if (showHash) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showHash = !showHash }) {
                                Icon(
                                    imageVector = if (showHash) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showHash) "Hide API Hash" else "Show API Hash"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onConnect(apiId, apiHash, phone) },
                            enabled = !uiState.isBusy && authStep != TdLibAuthStep.CONNECTING,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.primaryButtonBg,
                                contentColor = tokens.primaryButtonFg
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (authStep == TdLibAuthStep.CONNECTING) "Connecting…" else "Connect TDLib", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onSaveConfigOnly(apiId, apiHash, phone) },
                            enabled = !uiState.isBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Save Config", color = tokens.textPrimary, maxLines = 1)
                        }
                    }
                }
            }
        }

        // â”€â”€ Step 2: Phone Number â”€â”€
        if (authStep == TdLibAuthStep.WAIT_PHONE) {
            item { SectionCapHeader("SIGN IN WITH PHONE") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it.trim() },
                        label = { Text("Phone Number") },
                        placeholder = { Text("+919876543210") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onSubmitPhone(phone) },
                        enabled = !uiState.isBusy && phone.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryButtonBg, contentColor = tokens.primaryButtonFg),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Send Login Code") }
                }
            }
        }

        // â”€â”€ Step 3: OTP Verification Code â”€â”€
        if (authStep == TdLibAuthStep.WAIT_CODE) {
            item { SectionCapHeader("ENTER VERIFICATION CODE") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = authCode,
                        onValueChange = { authCode = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Telegram Code (OTP)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onSubmitCode(authCode); authCode = "" },
                        enabled = !uiState.isBusy && authCode.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryButtonBg, contentColor = tokens.primaryButtonFg),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Verify Code") }
                }
            }
        }

        // â”€â”€ Step 4: Optional 2FA Password â”€â”€
        if (authStep == TdLibAuthStep.WAIT_PASSWORD) {
            item { SectionCapHeader("TWO-STEP VERIFICATION") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (uiState.authState.passwordHint.isNotBlank()) {
                        Text(
                            text = "Hint: ${uiState.authState.passwordHint}",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textMuted
                        )
                    }
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Cloud Password") },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showPassword) "Hide password" else "Show password"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onSubmitPassword(password); password = "" },
                        enabled = !uiState.isBusy && password.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryButtonBg, contentColor = tokens.primaryButtonFg),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Unlock Account") }
                }
            }
        }

        // â”€â”€ Stream Quality Preferences â”€â”€
        item { SectionCapHeader("STREAM QUALITY") }
        item {
            IconToggleRow(
                icon = Icons.Rounded.AutoAwesome,
                title = "Prefer Lossless (FLAC / ALAC / WAV)",
                checked = settings.telegramPreferLossless,
                onCheckedChange = { onQualityChange(it, settings.telegramDetectFakeLossless) }
            )
        }
        item {
            IconToggleRow(
                icon = Icons.Rounded.WarningAmber,
                title = "Flag Suspicious / Upsampled Lossless",
                checked = settings.telegramDetectFakeLossless,
                onCheckedChange = { onQualityChange(settings.telegramPreferLossless, it) }
            )
        }

        // â”€â”€ Connected Account: Channels, Search, & FLAC List â”€â”€
        if (authStep == TdLibAuthStep.READY) {
            item { SectionCapHeader("YOUR CHANNELS & SAVED MESSAGES") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = publicHandle,
                            onValueChange = { publicHandle = it.trim() },
                            label = { Text("Open public @channel") },
                            placeholder = { Text("@flac_archive") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (publicHandle.isNotBlank()) {
                                    onOpenPublicChannel(publicHandle)
                                    publicHandle = ""
                                }
                            },
                            enabled = !uiState.isBusy && publicHandle.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryButtonBg, contentColor = tokens.primaryButtonFg),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("Scan") }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onSaveConfigOnly(apiId, apiHash, phone) },
                            enabled = !uiState.isBusy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text("Save Config", color = tokens.textPrimary, maxLines = 1) }
                        OutlinedButton(
                            onClick = onLoadChats,
                            enabled = !uiState.isBusy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text("Refresh", color = tokens.textPrimary, maxLines = 1) }
                        OutlinedButton(
                            onClick = onClearCache,
                            enabled = !uiState.isBusy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text("Cache", color = tokens.textPrimary, maxLines = 1) }
                        TextButton(onClick = onLogOut, enabled = !uiState.isBusy) {
                            Text("Out", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            if (uiState.chats.isNotEmpty()) {
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        itemsIndexed(uiState.chats, key = { _, c -> c.id }) { _, chat ->
                            val selected = uiState.selectedChat?.id == chat.id
                            FilterChip(
                                selected = selected,
                                onClick = { onScanChat(chat) },
                                label = {
                                    Text(
                                        text = chat.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }
            }

            if (uiState.tracks.isNotEmpty()) {
                item { SectionCapHeader("STREAMABLE TRACKS (${uiState.tracks.size})") }
                itemsIndexed(uiState.tracks, key = { _, t -> "${t.tdlibFileId}_${t.messageId}" }) { _, track ->
                    val sizeMb = if (track.fileSizeBytes > 0) String.format(java.util.Locale.US, "%.1f MB", track.fileSizeBytes / (1024.0 * 1024.0)) else ""
                    val durStr = if (track.durationSec > 0) FormatUtils.formatDuration(track.durationSec * 1000L) else ""
                    val badgeText = buildString {
                        append(track.codec)
                        if (track.suspiciousUpsample) append(" • Low bitrate")
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(tokens.surfaceElevated)
                            .border(0.75.dp, tokens.divider, RoundedCornerShape(14.dp))
                            .pressableScale(0.97f)
                            .clickable(enabled = !uiState.isBusy) { onPlayTrack(track) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AlbumArt(
                            artworkUri = track.thumbnailUri,
                            seed = "${track.title}-${track.artist}",
                            shape = RoundedCornerShape(10.dp),
                            iconSize = 18.dp,
                            useRotatingDiscFallback = true,
                            isPlaying = true,
                            modifier = Modifier.size(42.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val meta = listOfNotNull(
                                track.artist.takeIf { it.isNotBlank() },
                                badgeText,
                                durStr.takeIf { it.isNotBlank() },
                                sizeMb.takeIf { it.isNotBlank() }
                            ).joinToString(" • ")
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (track.suspiciousUpsample) MaterialTheme.colorScheme.error else tokens.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(150.dp)) }
    }
}

@Composable
private fun AppUpdateSubPage(
    state: UpdateUiState,
    onBack: () -> Unit,
    onCheckForUpdates: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onSelectAsset: (ReleaseAsset) -> Unit,
    onDownloadAndVerify: () -> Unit,
    onInstallOrRequestPermission: () -> Unit,
    onRefreshInstallPermission: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshInstallPermission()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    val openGitHubReleases: () -> Unit = {
        runCatching {
            context.startActivity(
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse(com.nivak.player.data.updates.UpdatesAndAnnouncementsRepository.RELEASES_HTML_URL)
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    SubPageShell(title = "App update", onBack = onBack) {
        item {
            UpdatesM3HeroCard(
                state = state,
                onCheckForUpdates = onCheckForUpdates,
                onDownloadAndVerify = onDownloadAndVerify,
                onInstallOrRequestPermission = onInstallOrRequestPermission,
                onOpenGitHubReleases = openGitHubReleases
            )
        }
        item {
            Spacer(modifier = Modifier.height(6.dp))
            UpdatesChannelBadgeCard(channelName = "Release")
        }

        val release = state.latestRelease
        if (release != null) {
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(tokens.surfaceElevated)
                        .border(0.75.dp, tokens.glassBorder, RoundedCornerShape(22.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Changelog · ${release.tagName}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary
                        )
                        val dateText = release.publishedAt.take(10).takeIf { it.length == 10 }
                        if (dateText != null) {
                            Text(
                                text = dateText,
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textMuted
                            )
                        }
                    }
                    CleanMarkdownContent(markdown = release.changelog)
                }
            }
        }
        item { Spacer(modifier = Modifier.height(150.dp)) }
    }
}

@Composable
private fun CleanMarkdownContent(markdown: String) {
    val tokens = NivakThemeTokens.colors
    val cleaned = remember(markdown) {
        markdown
            .replace("\r\n", "\n")
            .replace(Regex("""<!--[\s\S]*?-->"""), "")
            .replace(Regex("""(?im)^versionCode\s*[:=]\s*\d+\s*$"""), "")
            .trim()
    }
    if (cleaned.isBlank()) {
        Text(
            text = "No release notes provided.",
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textMuted
        )
        return
    }

    val lines = remember(cleaned) { cleaned.lines() }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        var inCodeFence = false
        lines.forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.startsWith("```")) {
                inCodeFence = !inCodeFence
                return@forEach
            }
            if (inCodeFence) {
                Text(
                    text = rawLine,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = tokens.textSecondary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(tokens.surfaceHighest, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
                return@forEach
            }
            if (trimmed.isEmpty()) {
                Spacer(modifier = Modifier.height(3.dp))
                return@forEach
            }
            if (trimmed == "---" || trimmed == "***" || trimmed == "___") {
                HorizontalDivider(
                    color = tokens.divider,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
                return@forEach
            }

            val headingMatch = Regex("""^(#{1,4})\s+(.+)$""").find(trimmed)
            if (headingMatch != null) {
                val level = headingMatch.groupValues[1].length
                val headingBody = headingMatch.groupValues[2].trim()
                val style = when (level) {
                    1 -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    2 -> MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    else -> MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                }
                Text(
                    text = buildInlineMarkdown(headingBody, tokens.textPrimary, tokens.accent, tokens.surfaceHighest),
                    style = style,
                    color = tokens.textPrimary,
                    modifier = Modifier.padding(top = 4.dp)
                )
                return@forEach
            }

            if (trimmed.startsWith(">")) {
                val quoteBody = trimmed.removePrefix(">").trimStart()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .clip(RoundedCornerShape(8.dp))
                        .background(tokens.surfaceHighest.copy(alpha = 0.6f))
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .fillMaxHeight()
                            .background(tokens.accent.copy(alpha = 0.7f))
                    )
                    Text(
                        text = buildInlineMarkdown(quoteBody, tokens.textPrimary, tokens.accent, tokens.surfaceHighest),
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                return@forEach
            }

            val taskMatch = Regex("""^[-*+]\s+\[([ xX])\]\s+(.+)$""").find(trimmed)
            if (taskMatch != null) {
                val done = taskMatch.groupValues[1].equals("x", ignoreCase = true)
                val bodyText = taskMatch.groupValues[2].trim()
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 2.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = if (done) "☑" else "☐",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (done) tokens.accent else tokens.textMuted,
                        modifier = Modifier.width(18.dp)
                    )
                    Text(
                        text = buildInlineMarkdown(bodyText, tokens.textPrimary, tokens.accent, tokens.surfaceHighest),
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                        color = tokens.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                }
                return@forEach
            }

            val bulletMatch = Regex("""^[-*+•]\s+(.+)$""").find(trimmed)
            if (bulletMatch != null) {
                val bodyText = bulletMatch.groupValues[1].trim()
                val leadingSpaces = rawLine.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
                val indentDp = ((leadingSpaces / 2).coerceAtMost(3) * 12 + 2).dp
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = indentDp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textMuted,
                        modifier = Modifier.width(14.dp)
                    )
                    Text(
                        text = buildInlineMarkdown(bodyText, tokens.textPrimary, tokens.accent, tokens.surfaceHighest),
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                        color = tokens.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                }
                return@forEach
            }

            val orderedMatch = Regex("""^(\d+\.)\s+(.+)$""").find(trimmed)
            if (orderedMatch != null) {
                val marker = orderedMatch.groupValues[1]
                val bodyText = orderedMatch.groupValues[2].trim()
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 2.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = marker,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textMuted,
                        modifier = Modifier.width(22.dp)
                    )
                    Text(
                        text = buildInlineMarkdown(bodyText, tokens.textPrimary, tokens.accent, tokens.surfaceHighest),
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                        color = tokens.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                }
                return@forEach
            }

            Text(
                text = buildInlineMarkdown(trimmed, tokens.textPrimary, tokens.accent, tokens.surfaceHighest),
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                color = tokens.textSecondary
            )
        }
    }
}

private val INLINE_MD_TOKEN = Regex(
    """(\[([^\]]+)\]\((https?://[^)\s]+)\)|\*\*([^*]+)\*\*|__([^_]+)__|`([^`]+)`|~~([^~]+)~~|\*([^*\n]+)\*)"""
)

private fun buildInlineMarkdown(
    text: String,
    primaryColor: Color,
    accentColor: Color,
    codeBgColor: Color
): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    for (m in INLINE_MD_TOKEN.findAll(text)) {
        if (m.range.first > cursor) {
            append(text.substring(cursor, m.range.first))
        }
        val linkLabel = m.groups[2]?.value
        val linkUrl = m.groups[3]?.value
        val boldStar = m.groups[4]?.value
        val boldUnder = m.groups[5]?.value
        val codeText = m.groups[6]?.value
        val strikeText = m.groups[7]?.value
        val italicStar = m.groups[8]?.value

        when {
            linkLabel != null && linkUrl != null -> {
                withLink(
                    LinkAnnotation.Url(
                        url = linkUrl,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = accentColor,
                                textDecoration = TextDecoration.Underline
                            )
                        )
                    )
                ) {
                    append(linkLabel)
                }
            }
            boldStar != null || boldUnder != null -> {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = primaryColor)) {
                    append(boldStar ?: boldUnder.orEmpty())
                }
            }
            codeText != null -> {
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = codeBgColor,
                        color = primaryColor
                    )
                ) {
                    append(" $codeText ")
                }
            }
            strikeText != null -> {
                withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                    append(strikeText)
                }
            }
            italicStar != null -> {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(italicStar)
                }
            }
        }
        cursor = m.range.last + 1
    }
    if (cursor < text.length) {
        append(text.substring(cursor))
    }
}

@Composable
private fun AboutNivakSubPage(
    versionName: String,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit = {}
) {
    val tokens = NivakThemeTokens.colors
    val context = LocalContext.current
    var showMoreMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 14.dp, bottom = 148.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = tokens.textPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
            var moreAnchorBounds by remember { mutableStateOf<Rect?>(null) }
            Box {
                IconButton(
                    onClick = { showMoreMenu = true },
                    modifier = Modifier
                        .size(40.dp)
                        .onGloballyPositioned { moreAnchorBounds = it.boundsInRoot() }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More options",
                        tint = tokens.textPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }
                NivakContextMenu(
                    expanded = showMoreMenu,
                    onDismiss = { showMoreMenu = false },
                    title = "Options",
                    anchorBoundsInRoot = moreAnchorBounds,
                    actions = listOf(
                        ContextMenuAction(
                            label = "Download app logs",
                            icon = Icons.Rounded.Download,
                            onClick = {
                                val result = com.nivak.player.util.AppLogger.exportToDownloads(context)
                                onShowMessage(result.message)
                            }
                        )
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "About Us",
            style = MaterialTheme.typography.displaySmall,
            color = tokens.textPrimary
        )

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFFD01736))
                    .border(0.75.dp, tokens.glassBorder, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_nivak_foreground),
                    contentDescription = "Nivak",
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.24f
                            scaleY = 1.24f
                        }
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "Nivak",
                    style = MaterialTheme.typography.headlineSmall,
                    color = tokens.textPrimary
                )
                Text(
                    text = "Version $versionName · Build ${BuildConfig.VERSION_CODE}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textMuted
                )
            }
        }

        Spacer(modifier = Modifier.height(30.dp))

        SectionCapHeader("DEVELOPER")

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .pressableScale(pressedScale = 0.98f)
                .clickable {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/not-ybhav"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
                .padding(vertical = 10.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AlbumArt(
                artworkUri = "https://github.com/not-ybhav.png",
                seed = "Vaibhav",
                shape = CircleShape,
                iconSize = 20.dp,
                maxSizePx = 180,
                modifier = Modifier
                    .size(46.dp)
                    .border(0.75.dp, tokens.glassBorder, CircleShape)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Vaibhav",
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary
                )
                Text(
                    text = "GitHub",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textMuted
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Open GitHub",
                tint = tokens.textMuted,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.height(22.dp))

        Text(
            text = "Your ready-to-go YouTube Music client and local music player with hi-res lossless audio, synced lyrics, and seamless playback.",
            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
            color = tokens.textSecondary
        )

        Spacer(modifier = Modifier.height(22.dp))
        SectionCapHeader("CREDITS & LICENSES")
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Includes UI design elements, Hero Carousel, Stardust Slider, and Crossmix audio transition components inspired by YumaPlayer (github.com/MuwMx/YumaPlayer, GNU GPL-3.0), BitChord addons & stats, Obsidian Music search/pill navigation, and am-lyrics (MPL-2.0).",
            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
            color = tokens.textMuted
        )
    }
}

@Composable
private fun AnnouncementsSubPage(
    state: AnnouncementsUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onMarkRead: (String) -> Unit,
    onMarkAllRead: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val context = LocalContext.current

    SubPageShell(title = "Announcements", onBack = onBack) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onRefresh,
                    enabled = !state.isChecking,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.primaryButtonBg,
                        contentColor = tokens.primaryButtonFg
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (state.isChecking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = tokens.primaryButtonFg
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(if (state.isChecking) "Checking…" else "Refresh")
                }
                if (state.unreadCount > 0) {
                    OutlinedButton(
                        onClick = onMarkAllRead,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Mark all read (${state.unreadCount})", color = tokens.textPrimary, maxLines = 1)
                    }
                }
            }
        }

        if (!state.lastError.isNullOrBlank()) {
            item {
                Text(
                    text = state.lastError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        if (state.items.isEmpty() && !state.isChecking) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("No announcements yet", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "New announcements from Not-Ybhav/Nivak-Music appear here automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textMuted
                    )
                }
            }
        } else {
            itemsIndexed(state.items, key = { _, item -> item.id }) { _, item ->
                val isUnread = item.id !in state.readIds
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isUnread) tokens.accent.copy(alpha = 0.08f) else Color.Transparent)
                        .border(
                            0.75.dp,
                            if (isUnread) tokens.accent.copy(alpha = 0.55f) else tokens.divider,
                            RoundedCornerShape(16.dp)
                        )
                        .clickable { if (isUnread) onMarkRead(item.id) }
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isUnread) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFEF4444))
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        if (item.date.isNotBlank()) {
                            Text(
                                text = item.date,
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textMuted
                            )
                        }
                    }
                    Text(
                        text = item.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                    if (!item.link.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = {
                                if (isUnread) onMarkRead(item.id)
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(item.link))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open link", color = tokens.textPrimary)
                        }
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(150.dp)) }
    }
}

private enum class NivakGpuLoadTier(val label: String, val drawableRes: Int) {
    LOW("Low", R.drawable.gpu_load_low),
    MEDIUM("Medium", R.drawable.gpu_load_medium),
    HIGH("High", R.drawable.gpu_load_high)
}

@Composable
private fun DeviceLoadHudCard(
    blurEnabled: Boolean,
    blurRadiusDp: Float,
    bgStyle: HomeBackgroundStyle,
    parallaxEnabled: Boolean,
    forceMaxRefreshRate: Boolean,
    reducedEffects: Boolean,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    var score = 0f
    if (blurEnabled) {
        val ratio = ((blurRadiusDp - 6f) / 34f).coerceIn(0f, 1f)
        score += 12f + ratio * 16f
    }
    val bgScore = when (bgStyle) {
        HomeBackgroundStyle.OFF, HomeBackgroundStyle.TONAL -> 0f
        HomeBackgroundStyle.DOT_GRID -> 4f
        HomeBackgroundStyle.CIRCLES, HomeBackgroundStyle.RINGS,
        HomeBackgroundStyle.GRID, HomeBackgroundStyle.SIGNAL_FLOW -> 8f
        HomeBackgroundStyle.AURORA_FIELD, HomeBackgroundStyle.PIXEL_SNOW,
        HomeBackgroundStyle.PARTICLES, HomeBackgroundStyle.SNOW, HomeBackgroundStyle.SPACE -> 12f
        HomeBackgroundStyle.MESH, HomeBackgroundStyle.AURORA_SNOW -> 15f
        HomeBackgroundStyle.LAVA -> 20f
    }
    if (bgScore > 0f) {
        score += bgScore + if (parallaxEnabled) 6f else 0f
    }
    if (forceMaxRefreshRate) score += 14f
    if (reducedEffects) score = (score - 12f).coerceAtLeast(0f)

    val isAnimatedBg = bgStyle != HomeBackgroundStyle.OFF && bgStyle != HomeBackgroundStyle.TONAL

    val rawFraction = (score / 100f).coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = rawFraction,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 360f),
        label = "gpu_hud_frac"
    )
    val pct = kotlin.math.round(animatedFraction * 100f).toInt().coerceIn(0, 100)
    val tier = when {
        pct <= 38 -> NivakGpuLoadTier.LOW
        pct <= 68 -> NivakGpuLoadTier.MEDIUM
        else -> NivakGpuLoadTier.HIGH
    }
    val targetColor = if (animatedFraction <= 0.5f) {
        lerp(Color(0xFF34C759), Color(0xFFFF9F0A), (animatedFraction / 0.5f).coerceIn(0f, 1f))
    } else {
        lerp(Color(0xFFFF9F0A), Color(0xFFFF453A), ((animatedFraction - 0.5f) / 0.5f).coerceIn(0f, 1f))
    }
    val animatedColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(250),
        label = "gpu_hud_color"
    )

    val cardShape = RoundedCornerShape(22.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(114.dp)
            .clip(cardShape)
            .background(tokens.surfaceElevated)
            .border(0.85.dp, tokens.glassBorder, cardShape)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Device Load & GPU",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary
            )
            LinearProgressIndicator(
                progress = { animatedFraction },
                color = animatedColor,
                trackColor = tokens.surfaceHighest,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
            Text(
                text = if (isAnimatedBg) {
                    "Render load: $pct% • ${tier.label} • 36 fps capped"
                } else {
                    "Render load: $pct% • ${tier.label}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary
            )
        }

        Box(
            modifier = Modifier
                .size(88.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(tokens.surfaceHighest),
            contentAlignment = Alignment.Center
        ) {
            Crossfade(
                targetState = tier,
                animationSpec = tween(180),
                label = "gpu_tier_sticker"
            ) { currentTier ->
                Image(
                    painter = painterResource(id = currentTier.drawableRes),
                    contentDescription = currentTier.label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun HomeBackgroundPickerDialog(
    selected: HomeBackgroundStyle,
    onSelect: (HomeBackgroundStyle) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    GlassOverlayCard(
        title = "Home background",
        subtitle = "${HomeBackgroundStyle.entries.size} animated & tonal styles",
        centeredHeader = true,
        showCloseButton = false,
        maxHeight = 580.dp,
        onDismiss = onDismiss
    ) { dismissAnimated ->
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 430.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            itemsIndexed(HomeBackgroundStyle.entries, key = { _, st -> st.name }) { _, style ->
                val isSelected = style == selected
                val rowBg by animateColorAsState(
                    targetValue = if (isSelected) tokens.accent.copy(alpha = if (tokens.isDark) 0.22f else 0.16f) else tokens.surfaceHighest.copy(alpha = 0.55f),
                    animationSpec = tween(180),
                    label = "bg_pick_${style.name}"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(rowBg)
                        .border(
                            width = if (isSelected) 1.2.dp else 0.7.dp,
                            color = if (isSelected) tokens.accent else tokens.divider,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .pressableScale(0.97f)
                        .clickable {
                            dismissAnimated()
                            onSelect(style)
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Live mini animated canvas preview next to style name
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (tokens.isDark) Color(0xFF0A0B0F) else Color(0xFF1A1C24))
                            .border(0.75.dp, tokens.glassBorder, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (style == HomeBackgroundStyle.OFF) {
                            Icon(
                                imageVector = Icons.Rounded.HideImage,
                                contentDescription = null,
                                tint = tokens.textMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            com.nivak.player.ui.home.HomeScreenBackground(
                                style = style,
                                brightness = 0.92f,
                                parallaxEnabled = false,
                                isPaused = false,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = style.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (tokens.isDark) Color.White else Color(0xFF111318),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = style.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (tokens.isDark) Color.White.copy(alpha = 0.72f) else Color(0xFF4B5260),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isSelected) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected",
                            tint = tokens.accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        FilledTonalButton(
            onClick = dismissAnimated,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Cancel", fontWeight = FontWeight.SemiBold)
        }
    }
}
