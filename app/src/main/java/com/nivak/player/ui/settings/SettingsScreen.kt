package com.nivak.player.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nivak.player.BuildConfig
import com.nivak.player.data.canvas.SpotifyCanvasAuthUiState
import com.nivak.player.data.streaming.TdLibAuthStep
import com.nivak.player.data.streaming.TdLibChatItem
import com.nivak.player.data.streaming.TelegramAudioTrack
import com.nivak.player.data.updates.AnnouncementsUiState
import com.nivak.player.data.updates.ReleaseAsset
import com.nivak.player.data.updates.UpdateUiState
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.util.FormatUtils
import com.nivak.player.domain.model.AppSettings
import com.nivak.player.domain.model.AppThemeMode
import com.nivak.player.domain.model.AutoMixStyle
import com.nivak.player.domain.model.ColorProfile
import com.nivak.player.domain.model.EqualizerInfo
import com.nivak.player.domain.model.FolderItem
import com.nivak.player.domain.model.LyricsBackgroundMode
import com.nivak.player.domain.model.LyricsProvider
import com.nivak.player.domain.model.LyricsStyleMode
import com.nivak.player.domain.model.MusicChangeTransition
import com.nivak.player.domain.model.PlayerThemeStyle
import com.nivak.player.domain.model.ProgressBarStyle
import com.nivak.player.domain.model.ScanProgress
import com.nivak.player.ui.player.LyricsBackgroundPickerDialog
import com.nivak.player.ui.player.LyricsBackgroundSwatch
import com.nivak.player.ui.player.LyricsStylePickerDialog
import com.nivak.player.ui.player.PlayerThemePickerDialog
import com.nivak.player.ui.player.ProgressBarPickerDialog
import com.nivak.player.ui.theme.NivakSwitch
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale

private enum class SettingsPage { MAIN, PLAYBACK, APPEARANCE, SPOTIFY_CANVAS, STREAMING, ADDONS, EQUALIZER, APP_UPDATE, ANNOUNCEMENTS }

/**
 * Fully theme-aware Obsidian-style Settings Hub & Sub-screens.
 * Respects Dark Mode, Light Mode, and all 6 Color Profiles instantly across every row & dialog.
 */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    folders: List<FolderItem>,
    scanProgress: ScanProgress,
    eqInfo: EqualizerInfo,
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
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    var page by remember { mutableStateOf(if (openAnnouncementsNonce > 0) SettingsPage.ANNOUNCEMENTS else SettingsPage.MAIN) }
    LaunchedEffect(openAnnouncementsNonce) {
        if (openAnnouncementsNonce > 0) {
            page = SettingsPage.ANNOUNCEMENTS
        }
    }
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
    var showAboutDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = page != SettingsPage.MAIN) {
        page = when (page) {
            SettingsPage.EQUALIZER -> SettingsPage.PLAYBACK
            SettingsPage.SPOTIFY_CANVAS -> SettingsPage.APPEARANCE
            else -> SettingsPage.MAIN
        }
    }

    LaunchedEffect(page) {
        if (page == SettingsPage.EQUALIZER || page == SettingsPage.PLAYBACK) onRefreshEq()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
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
                SettingsPage.MAIN -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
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
                                    color = tokens.textPrimary
                                )
                            }
                        }
                        // Profile Pill Card
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(tokens.surfaceElevated)
                                    .border(0.75.dp, tokens.divider, RoundedCornerShape(22.dp))
                                    .pressableScale(pressedScale = 0.97f)
                                    .clickable(enabled = !ytSignedIn) { showNameDialog = true }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (ytSignedIn && !ytAvatarUrl.isNullOrBlank()) {
                                    com.nivak.player.ui.components.AlbumArt(
                                        artworkUri = ytAvatarUrl,
                                        seed = ytAccountLabel.ifBlank { "YT" },
                                        shape = CircleShape,
                                        modifier = Modifier.size(48.dp)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(tokens.accent, tokens.surfaceHighest)
                                                )
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        val display = if (ytSignedIn) ytAccountLabel else settings.userName
                                        val initial = display.trim().firstOrNull()?.uppercaseChar()
                                        if (initial != null) {
                                            Text(
                                                initial.toString(),
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = tokens.onAccent
                                            )
                                        } else {
                                            Icon(Icons.Rounded.Person, null, tint = tokens.onAccent)
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (ytSignedIn) ytAccountLabel.ifBlank { "Google Account" } else settings.userName.ifBlank { "Listener" },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (ytSignedIn) {
                                            ytAccountHandle.ifBlank { "YouTube Music â€¢ Connected" }
                                        } else "@local-library",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (ytSignedIn) {
                                    IconButton(
                                        onClick = onSignOutYt,
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(tokens.iconCircleBg)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                                            contentDescription = "Sign out of YouTube Music",
                                            tint = tokens.textPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = "Edit name",
                                        tint = tokens.textSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                        }

                        item { FlatNavRow("Playback") { page = SettingsPage.PLAYBACK } }
                        item { SubtleDivider() }
                        item { FlatNavRow("Appearance") { page = SettingsPage.APPEARANCE } }
                        item { SubtleDivider() }
                        item { FlatNavRow("Streaming") { page = SettingsPage.STREAMING } }
                        if (addonsPageContent != null) {
                            item { SubtleDivider() }
                            item { FlatNavRow("Sources & Addons") { page = SettingsPage.ADDONS } }
                        }
                        if (!ytSignedIn) {
                            item { SubtleDivider() }
                            item {
                                IconSettingRow(
                                    icon = Icons.Rounded.AccountCircle,
                                    title = "Sign in with Google",
                                    subtitle = "Optional â€¢ Sync YouTube Music Home, Liked Songs & Playlists",
                                    onClick = onOpenYtLogin
                                )
                            }
                        }
                        item { SubtleDivider() }
                        item { FlatNavRow("Equalizer & DSP") { page = SettingsPage.EQUALIZER } }
                        item { SubtleDivider() }
                        item { FlatNavRow("Music Folders") { showFolderDialog = true } }

                        item { SectionCapHeader("YOUR DATA") }
                        item {
                            IconSettingRow(
                                icon = Icons.Rounded.Refresh,
                                title = "Rescan Library",
                                subtitle = if (scanProgress.isScanning) {
                                    "Scanningâ€¦ ${scanProgress.scanned}/${scanProgress.total}"
                                } else "Re-read codecs, bitrates & lossless headers",
                                onClick = onRescan
                            )
                        }
                        item {
                            IconSettingRow(
                                icon = Icons.Rounded.DeleteSweep,
                                title = "Clear Lyrics Cache",
                                subtitle = "Remove saved offline word-synced lyrics",
                                onClick = onClearLyricsCache
                            )
                        }

                        item { SectionCapHeader("MORE") }
                        item {
                            val updateSubtitle = when {
                                updateUiState.isChecking -> "Checking GitHub Releasesâ€¦"
                                updateUiState.isUpdateAvailable && updateUiState.latestRelease != null ->
                                    "Update available â€¢ ${updateUiState.latestRelease.tagName}"
                                updateUiState.hasChecked && updateUiState.checkError == null ->
                                    "v${updateUiState.currentVersionName} â€¢ Up to date"
                                else -> "v${updateUiState.currentVersionName} â€¢ Tap to check"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { page = SettingsPage.APP_UPDATE }
                                    .padding(vertical = 12.dp, horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularSettingIcon(Icons.Rounded.SystemUpdate)
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("App update", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                                    Text(
                                        updateSubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (updateUiState.isUpdateAvailable) tokens.accent else tokens.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (updateUiState.isUpdateAvailable) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(tokens.accent)
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            "NEW",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = tokens.onAccent
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Icon(Icons.Rounded.ChevronRight, null, tint = tokens.textMuted, modifier = Modifier.size(18.dp))
                            }
                        }
                        item { SubtleDivider() }
                        item {
                            val unread = announcementsUiState.unreadCount
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { page = SettingsPage.ANNOUNCEMENTS }
                                    .padding(vertical = 12.dp, horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularSettingIcon(Icons.Rounded.NotificationsActive)
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Announcements", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                                    Text(
                                        if (unread > 0) "$unread unread notice${if (unread == 1) "" else "s"}" else "Release notices & news",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (unread > 0) tokens.accent else tokens.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (unread > 0) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Color(0xFFEF4444))
                                            .padding(horizontal = 7.dp, vertical = 2.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            unread.toString(),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Icon(Icons.Rounded.ChevronRight, null, tint = tokens.textMuted, modifier = Modifier.size(18.dp))
                            }
                        }
                        item { SubtleDivider() }
                        item {
                            IconSettingRow(
                                icon = Icons.Rounded.Info,
                                title = "About Nivak",
                                subtitle = "v${updateUiState.currentVersionName} â€¢ Lossless player & multi-source lyrics",
                                onClick = { showAboutDialog = true }
                            )
                        }
                        item { Spacer(modifier = Modifier.height(150.dp)) }
                    }
                }

                SettingsPage.PLAYBACK -> {
                    SubPageShell(title = "Playback", onBack = { page = SettingsPage.MAIN }) {
                        item {
                            IconToggleRow(
                                icon = Icons.Rounded.AutoAwesome,
                                title = "AutoMix [Beta]",
                                checked = settings.autoMixEnabled,
                                onCheckedChange = onAutoMixEnabledChange
                            )
                        }
                        item {
                            IconValueRow(
                                icon = Icons.Rounded.Tune,
                                title = "AutoMix Style",
                                value = settings.autoMixStyle.displayName,
                                onClick = { showAutoMixDialog = true }
                            )
                        }
                        item {
                            IconToggleRow(
                                icon = Icons.Rounded.LinearScale,
                                title = "Gapless Playback",
                                checked = settings.gaplessPlayback,
                                onCheckedChange = onGaplessChange
                            )
                        }
                        if (!settings.autoMixEnabled) {
                            item {
                                Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp)) {
                                    Text(
                                        "Manual Crossfade Ã¢â‚¬Â¢ ${if (settings.crossfadeSeconds == 0) "Off" else "${settings.crossfadeSeconds}s"}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = tokens.textPrimary
                                    )
                                    Slider(
                                        value = settings.crossfadeSeconds.toFloat(),
                                        onValueChange = { onCrossfadeChange(it.toInt()) },
                                        valueRange = 0f..12f,
                                        steps = 11,
                                        colors = SliderDefaults.colors(
                                            thumbColor = tokens.accent,
                                            activeTrackColor = tokens.accent,
                                            inactiveTrackColor = tokens.surfaceHighest
                                        )
                                    )
                                }
                            }
                        }
                        item {
                            IconToggleRow(
                                icon = Icons.Rounded.SurroundSound,
                                title = "Spatial Audio",
                                checked = settings.equalizerEnabled && settings.virtualizerStrength > 0,
                                onCheckedChange = { enable ->
                                    if (enable && !settings.equalizerEnabled) onEqualizerEnabledChange(true)
                                    onVirtualizerChange(if (enable) 650 else 0)
                                }
                            )
                        }
                        item {
                            IconSettingRow(
                                icon = Icons.Rounded.Equalizer,
                                title = "Equalizer",
                                subtitle = null,
                                onClick = { page = SettingsPage.EQUALIZER }
                            )
                        }
                        item { Spacer(modifier = Modifier.height(150.dp)) }
                    }
                }

                SettingsPage.APPEARANCE -> {
                    SubPageShell(title = "Appearance", onBack = { page = SettingsPage.MAIN }) {
                        // Ã¢â€â‚¬Ã¢â€â‚¬ 1. APP COLORS & DISPLAY Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬
                        item { SectionCapHeader("APP COLORS & DISPLAY") }
                        item {
                            IconValueRow(
                                icon = Icons.Rounded.Palette,
                                title = "Theme Mode",
                                value = when (settings.themeMode) {
                                    AppThemeMode.DARK -> "OLED Dark"
                                    AppThemeMode.LIGHT -> "Light"
                                    AppThemeMode.SYSTEM -> "System"
                                },
                                onClick = { showThemeModeDialog = true }
                            )
                        }
                        item {
                            IconValueRow(
                                icon = Icons.Rounded.Gradient,
                                title = "Color Profile",
                                value = settings.colorProfile.displayName,
                                onClick = { showColorProfileDialog = true }
                            )
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            item {
                                PlainToggleRow(
                                    title = "Material You Dynamic Color",
                                    checked = settings.dynamicColor,
                                    onCheckedChange = onDynamicColorChange
                                )
                            }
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
                                icon = Icons.Rounded.GridView,
                                title = "Show Speed Dial",
                                subtitle = if (settings.showSpeedDial) "Visible on Home screen" else "Hidden from Home screen",
                                checked = settings.showSpeedDial,
                                onCheckedChange = onShowSpeedDialChange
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

                        // Ã¢â€â‚¬Ã¢â€â‚¬ 2. PLAYER Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬
                        item { SectionCapHeader("PLAYER") }
                        item {
                            IconValueRow(
                                icon = Icons.Rounded.AutoAwesome,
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
                                icon = Icons.Rounded.BlurOn,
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
                                !settings.spotifyCanvasDisabled && spotifyCanvasAuth.hasCookie -> "On â€¢ Cookie saved"
                                spotifyCanvasAuth.hasCookie -> "Off â€¢ Cookie saved"
                                else -> "Off"
                            }
                            IconSettingRow(
                                icon = Icons.Rounded.AutoAwesome,
                                title = "Spotify Canvas",
                                subtitle = spotifyStatusText,
                                onClick = { page = SettingsPage.SPOTIFY_CANVAS }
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
                                icon = Icons.Rounded.BlurOn,
                                title = "Live Background",
                                checked = settings.liveBackground,
                                onCheckedChange = onLiveBackgroundChange
                            )
                        }
                        item {
                            IconToggleRow(
                                icon = Icons.Rounded.Speed,
                                title = "Reduced effects",
                                subtitle = if (settings.reducedEffects) "Blur & fluid gradients paused" else "Blur, glass haze and transitions are on",
                                checked = settings.reducedEffects,
                                onCheckedChange = onReducedEffectsChange
                            )
                        }

                        // Ã¢â€â‚¬Ã¢â€â‚¬ 3. LYRICS Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬
                        item { SectionCapHeader("LYRICS") }
                        item {
                            PlainNavRow(
                                title = "Lyrics Source Selector",
                                subtitle = "${settings.enabledLyricsProviders.size} enabled",
                                onClick = { showLyricsSourcesDialog = true }
                            )
                        }
                        item {
                            IconValueRow(
                                icon = Icons.Rounded.AutoAwesome,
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
                            PlainToggleRow(
                                title = "Blur unfocused lyrics",
                                checked = settings.blurUnfocusedLyrics,
                                onCheckedChange = onBlurUnfocusedLyricsChange
                            )
                        }
                        item { SectionCapHeader("LYRICS BACKGROUND SELECTOR") }
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(tokens.surfaceElevated)
                                    .border(0.75.dp, tokens.divider, RoundedCornerShape(22.dp))
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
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

                SettingsPage.SPOTIFY_CANVAS -> {
                    SpotifyCanvasSubPage(
                        settings = settings,
                        authState = spotifyCanvasAuth,
                        onBack = { page = SettingsPage.APPEARANCE },
                        onDisableCanvasChange = onSpotifyCanvasDisabledChange,
                        onPrioritizeCanvasChange = onSpotifyCanvasPrioritizeChange,
                        onAutoHideControlsChange = onSpotifyCanvasAutoHideChange,
                        onSaveCookie = onSaveSpotifySpDc,
                        onRemoveCookie = onRemoveSpotifySpDc
                    )
                }

                SettingsPage.APP_UPDATE -> {
                    AppUpdateSubPage(
                        state = updateUiState,
                        onBack = { page = SettingsPage.MAIN },
                        onCheckForUpdates = onCheckForUpdates,
                        onSelectAsset = onSelectUpdateAsset,
                        onDownloadAndVerify = onDownloadAndVerifyUpdate,
                        onInstallOrRequestPermission = onInstallVerifiedUpdate,
                        onRefreshInstallPermission = onRefreshInstallPermission
                    )
                }

                SettingsPage.ANNOUNCEMENTS -> {
                    AnnouncementsSubPage(
                        state = announcementsUiState,
                        onBack = { page = SettingsPage.MAIN },
                        onRefresh = onCheckAnnouncements,
                        onMarkRead = onMarkAnnouncementRead,
                        onMarkAllRead = onMarkAllAnnouncementsRead
                    )
                }

                SettingsPage.EQUALIZER -> {
                    SubPageShell(title = "Equalizer & DSP", onBack = { page = SettingsPage.PLAYBACK }) {
                        item {
                            IconToggleRow(
                                icon = Icons.Rounded.Equalizer,
                                title = "Enable DSP Engine",
                                checked = settings.equalizerEnabled,
                                onCheckedChange = onEqualizerEnabledChange
                            )
                        }
                        item {
                            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                                Text("Bass Boost Ã¢â‚¬Â¢ ${settings.bassBoostStrength / 10}%", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                                Slider(
                                    value = settings.bassBoostStrength.toFloat(),
                                    onValueChange = { onBassBoostChange(it.toInt()) },
                                    enabled = settings.equalizerEnabled,
                                    valueRange = 0f..1000f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = tokens.accent,
                                        activeTrackColor = tokens.accent,
                                        inactiveTrackColor = tokens.surfaceHighest
                                    )
                                )
                                Text("3D Spatial Virtualizer Ã¢â‚¬Â¢ ${settings.virtualizerStrength / 10}%", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                                Slider(
                                    value = settings.virtualizerStrength.toFloat(),
                                    onValueChange = { onVirtualizerChange(it.toInt()) },
                                    enabled = settings.equalizerEnabled,
                                    valueRange = 0f..1000f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = tokens.accent,
                                        activeTrackColor = tokens.accent,
                                        inactiveTrackColor = tokens.surfaceHighest
                                    )
                                )
                            }
                        }
                        if (!eqInfo.isAvailable) {
                            item {
                                Text(
                                    "Play any song to unlock hardware equalizer bands.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.textMuted,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }
                        } else {
                            if (eqInfo.presetNames.isNotEmpty()) {
                                item {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        itemsIndexed(eqInfo.presetNames) { idx, name ->
                                            FilterChip(
                                                selected = settings.equalizerPresetIndex == idx,
                                                onClick = { onSelectEqPreset(idx) },
                                                enabled = settings.equalizerEnabled,
                                                label = { Text(name) }
                                            )
                                        }
                                    }
                                }
                            }
                            itemsIndexed(eqInfo.centerFreqsHz) { bandIdx, hz ->
                                val levelMb = eqInfo.currentBandLevelsMb.getOrElse(bandIdx) { 0 }
                                val freqLabel = if (hz >= 1000) "${hz / 1000} kHz" else "$hz Hz"
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    Text(freqLabel, style = MaterialTheme.typography.labelMedium, color = tokens.textPrimary, modifier = Modifier.width(56.dp))
                                    Slider(
                                        value = levelMb.toFloat(),
                                        onValueChange = { onChangeEqBand(bandIdx, it.toInt()) },
                                        enabled = settings.equalizerEnabled,
                                        valueRange = eqInfo.minLevelMb.toFloat()..eqInfo.maxLevelMb.toFloat(),
                                        colors = SliderDefaults.colors(
                                            thumbColor = tokens.accent,
                                            activeTrackColor = tokens.accent,
                                            inactiveTrackColor = tokens.surfaceHighest
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text("${levelMb / 100} dB", style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary, modifier = Modifier.width(42.dp))
                                }
                            }
                        }
                        item { Spacer(modifier = Modifier.height(150.dp)) }
                    }
                }

                SettingsPage.STREAMING -> {
                    TelegramStreamingSubPage(
                        settings = settings,
                        uiState = telegramUiState,
                        onBack = { page = SettingsPage.MAIN },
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

                SettingsPage.ADDONS -> {
                    addonsPageContent?.invoke { page = SettingsPage.MAIN }
                }
            }
        }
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

    if (showColorProfileDialog) {
        ObsidianOptionDialog(
            title = "Color Profile",
            options = ColorProfile.entries.map { it to it.displayName },
            swatchFor = { Color(it.primaryHex) },
            selected = settings.colorProfile,
            onSelect = { onColorProfileChange(it); showColorProfileDialog = false },
            onDismiss = { showColorProfileDialog = false }
        )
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
            title = "Music Change Transition",
            options = MusicChangeTransition.entries.map { it to it.displayName },
            selected = settings.musicChangeTransition,
            onSelect = { onMusicTransitionChange(it); showTransitionDialog = false },
            onDismiss = { showTransitionDialog = false }
        )
    }

    if (showAutoMixDialog) {
        ObsidianOptionDialog(
            title = "AutoMix Style",
            options = AutoMixStyle.entries.map { it to "${it.displayName} (${it.defaultSeconds}s)" },
            selected = settings.autoMixStyle,
            onSelect = { onAutoMixStyleChange(it); showAutoMixDialog = false },
            onDismiss = { showAutoMixDialog = false }
        )
    }

    if (showThemeModeDialog) {
        ObsidianOptionDialog(
            title = "Theme Mode",
            options = listOf(AppThemeMode.DARK to "OLED Dark", AppThemeMode.LIGHT to "Light", AppThemeMode.SYSTEM to "System"),
            selected = settings.themeMode,
            onSelect = { onThemeModeChange(it); showThemeModeDialog = false },
            onDismiss = { showThemeModeDialog = false }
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

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            containerColor = tokens.dialogBg,
            title = { Text("About Nivak", color = tokens.textPrimary) },
            text = {
                Text(
                    "Nivak V1.0.0\n\nHi-res local audio player with BetterLyrics, LyricsPlus, LrcRed, Portato & LRCLIB word-by-word synced lyrics. Zero analytics, zero tracking.",
                    color = tokens.textSecondary
                )
            },
            confirmButton = { TextButton(onClick = { showAboutDialog = false }) { Text("Close", color = tokens.accent) } }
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
    Column(modifier = Modifier.fillMaxSize().background(tokens.background)) {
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
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            content = content
        )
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
private fun SectionCapHeader(text: String) {
    val tokens = NivakThemeTokens.colors
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = tokens.textMuted,
        modifier = Modifier.padding(top = 24.dp, bottom = 10.dp, start = 4.dp)
    )
}

@Composable
private fun IconSettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    onClick: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .pressableScale(pressedScale = 0.97f)
            .clickable(onClick = onClick)
            .padding(vertical = 13.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularSettingIcon(icon)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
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
    onClick: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .pressableScale(pressedScale = 0.97f)
            .clickable(onClick = onClick)
            .padding(vertical = 13.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularSettingIcon(icon)
        Spacer(modifier = Modifier.width(14.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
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
    onCheckedChange: (Boolean) -> Unit
) {
    val tokens = NivakThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 12.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularSettingIcon(icon)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
            }
        }
        NivakSwitch(checked = checked, onCheckedChange = onCheckedChange)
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
            .clip(CircleShape)
            .background(tokens.iconCircleBg),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, tint = tokens.textPrimary, modifier = Modifier.size(19.dp))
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
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(tokens.dialogBg)
                .border(0.8.dp, tokens.dialogBorder, RoundedCornerShape(28.dp))
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
            Spacer(modifier = Modifier.height(16.dp))
            options.forEach { (value, label) ->
                val isSelected = value == selected
                val rowBg by animateColorAsState(if (isSelected) tokens.selectedRowBg else Color.Transparent, tween(180), label = "opt_bg")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(rowBg)
                        .pressableScale(pressedScale = 0.96f)
                        .clickable { onSelect(value) }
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

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(tokens.dialogBg)
                .border(0.8.dp, tokens.dialogBorder, RoundedCornerShape(28.dp))
                .padding(horizontal = 18.dp, vertical = 22.dp)
        ) {
            Text(
                text = "Lyrics sources",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = tokens.textPrimary,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
            Spacer(modifier = Modifier.height(14.dp))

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
                TextButton(onClick = onDismiss) { Text("Cancel", color = tokens.textSecondary) }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = { onSave(selected, ordered.map { it.name }, prioWord) },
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
                !settings.spotifyCanvasDisabled && authState.hasCookie -> "Active â€¢ sp_dc encrypted on device"
                authState.hasCookie -> "Saved on device â€¢ Disable Canvas is ON"
                else -> "Off â€¢ No Spotify requests until enabled and sp_dc is saved"
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(tokens.surfaceElevated)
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
                        Text(if (authState.hasCookie) "â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢" else "Paste sp_dc value")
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
                    .clip(RoundedCornerShape(16.dp))
                    .background(tokens.surfaceElevated)
                    .border(0.75.dp, tokens.divider, RoundedCornerShape(16.dp))
                    .padding(14.dp),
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
                icon = Icons.Rounded.BlurOn,
                title = "Disable Canvas",
                subtitle = if (settings.spotifyCanvasDisabled) "On â€” no Spotify Canvas requests are sent" else "Off â€” fetch Spotify Canvas when playing",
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
                    .padding(vertical = 8.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(tokens.surfaceElevated)
                    .border(0.75.dp, tokens.divider, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "Direct On-Device TDLib (Up to 2 GB / 4 GB FLAC)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.textPrimary
                )
                Text(
                    text = "Streams lossless audio directly from your Telegram account, channels, and Saved Messages using native TDLib â€” no 20 MB limit, no bots, and no third-party servers. Credentials stay strictly on this device.",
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
                            Text(if (authStep == TdLibAuthStep.CONNECTING) "Connectingâ€¦" else "Connect TDLib", maxLines = 1)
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
                        if (track.suspiciousUpsample) append(" â€¢ Low bitrate")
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
                            ).joinToString(" â€¢ ")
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
    onSelectAsset: (ReleaseAsset) -> Unit,
    onDownloadAndVerify: () -> Unit,
    onInstallOrRequestPermission: () -> Unit,
    onRefreshInstallPermission: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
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

    SubPageShell(title = "App update", onBack = onBack) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(tokens.surfaceElevated)
                    .border(0.75.dp, tokens.divider, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Installed: v${state.currentVersionName} (${state.currentVersionCode})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary
                        )
                        if (state.devicePrimaryAbi.isNotBlank()) {
                            Text(
                                text = "Device CPU: ${state.devicePrimaryAbi}",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textMuted
                            )
                        }
                    }
                    Button(
                        onClick = onCheckForUpdates,
                        enabled = !state.isChecking && !state.isDownloading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.primaryButtonBg,
                            contentColor = tokens.primaryButtonFg
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (state.isChecking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = tokens.primaryButtonFg
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(if (state.isChecking) "Checkingâ€¦" else "Check for updates")
                    }
                }

                if (!state.checkError.isNullOrBlank()) {
                    Text(
                        text = state.checkError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else if (state.hasChecked && state.latestRelease != null && !state.isUpdateAvailable) {
                    Text(
                        text = "You are running the latest release (${state.latestRelease.tagName}).",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.accent
                    )
                }
            }
        }

        val release = state.latestRelease
        if (release != null) {
            item { SectionCapHeader("LATEST RELEASE â€¢ ${release.tagName}") }
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(tokens.surfaceElevated)
                        .border(0.75.dp, tokens.divider, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Changelog",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = release.changelog,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                }
            }

            if (release.assets.isNotEmpty()) {
                item { SectionCapHeader("CHOOSE APK BUILD") }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(release.assets, key = { _, a -> a.name }) { _, asset ->
                            val isSelected = state.selectedAsset?.name == asset.name
                            val isRecommended = release.matchedAsset?.name == asset.name
                            val sizeMb = if (asset.sizeBytes > 0L) {
                                String.format(java.util.Locale.US, " â€¢ %.1f MB", asset.sizeBytes / (1024.0 * 1024.0))
                            } else ""
                            val labelPrefix = when {
                                asset.name.contains("arm64", true) -> "arm64-v8a"
                                asset.name.contains("armeabi", true) -> "armeabi-v7a"
                                asset.name.contains("x86_64", true) -> "x86_64"
                                asset.name.contains("universal", true) -> "universal"
                                else -> asset.name
                            }
                            FilterChip(
                                selected = isSelected,
                                onClick = { if (!state.isDownloading) onSelectAsset(asset) },
                                label = {
                                    Text(
                                        text = if (isRecommended) "$labelPrefix (CPU)$sizeMb" else "$labelPrefix$sizeMb",
                                        maxLines = 1
                                    )
                                }
                            )
                        }
                    }
                }
            }

            if (state.isDownloading) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { state.downloadProgress },
                            color = tokens.accent,
                            trackColor = tokens.surfaceHighest,
                            modifier = Modifier.fillMaxWidth().clip(CircleShape)
                        )
                        val dlMb = state.downloadedBytes / (1024.0 * 1024.0)
                        val totMb = state.totalBytes / (1024.0 * 1024.0)
                        Text(
                            text = if (state.totalBytes > 0L) {
                                String.format(java.util.Locale.US, "Downloading %.1f / %.1f MB (%.0f%%)", dlMb, totMb, state.downloadProgress * 100f)
                            } else {
                                String.format(java.util.Locale.US, "Downloading %.1f MBâ€¦", dlMb)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                    }
                }
            }

            val summary = state.verificationSummary
            if (summary != null) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(tokens.surfaceElevated)
                            .border(
                                0.8.dp,
                                if (summary.allPassed) tokens.accent.copy(alpha = 0.55f) else MaterialTheme.colorScheme.error.copy(alpha = 0.55f),
                                RoundedCornerShape(14.dp)
                            )
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (summary.allPassed) Icons.Rounded.Verified else Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = if (summary.allPassed) tokens.accent else MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (summary.allPassed) {
                                "Verified: size, SHA-256, package ID, and signing key match."
                            } else {
                                summary.errorMessage ?: "Verification failed"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (summary.allPassed) tokens.textPrimary else MaterialTheme.colorScheme.error
                        )
                    }
                }
            } else if (!state.verificationError.isNullOrBlank()) {
                item {
                    Text(
                        text = state.verificationError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            if (state.selectedAsset != null) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.verifiedApkPath == null) {
                            Button(
                                onClick = onDownloadAndVerify,
                                enabled = !state.isDownloading,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.primaryButtonBg,
                                    contentColor = tokens.primaryButtonFg
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Download & Verify ${state.selectedAsset.name}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        } else if (state.needsInstallPermission) {
                            Button(
                                onClick = onInstallOrRequestPermission,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.primaryButtonBg,
                                    contentColor = tokens.primaryButtonFg
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Allow \"Install unknown apps\" to continue")
                            }
                        } else {
                            Button(
                                onClick = onInstallOrRequestPermission,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.primaryButtonBg,
                                    contentColor = tokens.primaryButtonFg
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Install Verified Update")
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(150.dp)) }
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
                    Text(if (state.isChecking) "Checkingâ€¦" else "Refresh")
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
                        .clip(RoundedCornerShape(16.dp))
                        .background(tokens.surfaceElevated)
                        .border(0.75.dp, tokens.divider, RoundedCornerShape(16.dp))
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
                        .background(if (isUnread) tokens.selectedRowBg else tokens.surfaceElevated)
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
                            Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(15.dp))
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
