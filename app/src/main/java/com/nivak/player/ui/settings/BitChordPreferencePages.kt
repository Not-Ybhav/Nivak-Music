package com.nivak.player.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SpeakerGroup
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.nivak.player.ui.theme.NivakSwitch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.nivak.player.data.backup.BackupCategory
import com.nivak.player.domain.model.AppSettings
import com.nivak.player.domain.model.AudioPipelineTelemetry
import com.nivak.player.domain.model.AutoMixPerformanceMode
import com.nivak.player.domain.model.AutoMixStyle
import com.nivak.player.domain.model.DownloadQualityOption
import com.nivak.player.domain.model.FolderItem
import com.nivak.player.domain.model.HomeSectionItem
import com.nivak.player.domain.model.OutputPrecisionMode
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale

/**
 * Grouped callbacks for the expanded Downloads, Playback DSP, Content Preferences,
 * and Local Music sub-pages in Settings.
 */
data class SettingsPreferenceActions(
    val onOutputPrecisionChange: (OutputPrecisionMode) -> Unit = {},
    val onPreferUsbDacChange: (Boolean) -> Unit = {},
    val onBitPerfectOutputChange: (Boolean) -> Unit = {},
    val onLoudnessNormalizationChange: (Boolean) -> Unit = {},
    val onLoudnessDisableOnSpeakerChange: (Boolean) -> Unit = {},
    val onAutoMixMixAlbumTracksChange: (Boolean) -> Unit = {},
    val onAutoMixArtTransitionChange: (Boolean) -> Unit = {},
    val onAutoMixMiniPlayerArtTransitionChange: (Boolean) -> Unit = {},
    val onOpenAutomixPerformance: () -> Unit = {},
    val onAutoMixPerformanceChange: (AutoMixPerformanceMode) -> Unit = {},
    val onSkipSilenceChange: (Boolean) -> Unit = {},
    val onSmartTrackBufferingChange: (Boolean) -> Unit = {},
    val onFadeOutBeforePausingChange: (Boolean) -> Unit = {},
    val onAutoPlayOnBluetoothChange: (Boolean) -> Unit = {},
    val onAllowPlaybackDuringCallChange: (Boolean) -> Unit = {},
    val onSpatialAudioEnabledChange: (Boolean) -> Unit = {},
    val onDownloadQualityChange: (DownloadQualityOption) -> Unit = {},
    val onDownloadOverWifiOnlyChange: (Boolean) -> Unit = {},
    val onKeepPlaylistsUpdatedChange: (Boolean) -> Unit = {},
    val onDownloadLikedSongsChange: (Boolean) -> Unit = {},
    val onToggleLocalMusicFolder: (String) -> Unit = {},
    val onClearLocalMusicFolders: () -> Unit = {},
    val onFilterNonMusicAudioChange: (Boolean) -> Unit = {},
    val onSaveHomeCustomization: (order: List<String>, hidden: Set<String>) -> Unit = { _, _ -> },
    val onResetHomeCustomization: () -> Unit = {},
    val onReplaceMusicVideosChange: (Boolean) -> Unit = {},
    val onHideRecentsChange: (Boolean) -> Unit = {},
    val onHideVideosFromHomeChange: (Boolean) -> Unit = {},
    val onHideTopPicksChange: (Boolean) -> Unit = {},
    val onHideFindYourMoodChange: (Boolean) -> Unit = {},
    val onHideCategoryChipsChange: (Boolean) -> Unit = {},
    val onSquareVideoThumbnailsChange: (Boolean) -> Unit = {},
    val onPodcastsEnabledChange: (Boolean) -> Unit = {}
)

@Composable
internal fun DownloadsSettingsPage(
    settings: AppSettings,
    actions: SettingsPreferenceActions,
    onBack: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    var showQualityDialog by remember { mutableStateOf(false) }

    PreferenceSubShell(title = "Downloads", onBack = onBack) {
        item {
            PreferenceCardGroup {
                PreferenceValueRow(
                    icon = Icons.Rounded.HighQuality,
                    title = "Download quality",
                    subtitle = settings.downloadQuality.subtitle,
                    value = settings.downloadQuality.displayName,
                    onClick = { showQualityDialog = true }
                )
                HorizontalDivider(color = tokens.divider)
                PreferenceToggleRow(
                    icon = Icons.Rounded.Wifi,
                    title = "Download over Wi-Fi only",
                    subtitle = "Pause track and playlist downloads while on mobile data",
                    checked = settings.downloadOverWifiOnly,
                    onCheckedChange = actions.onDownloadOverWifiOnlyChange
                )
                HorizontalDivider(color = tokens.divider)
                PreferenceToggleRow(
                    icon = Icons.Rounded.Sync,
                    title = "Keep playlists updated",
                    subtitle = "Automatically download newly added tracks in saved playlists",
                    checked = settings.keepPlaylistsUpdated,
                    onCheckedChange = actions.onKeepPlaylistsUpdatedChange
                )
                HorizontalDivider(color = tokens.divider)
                PreferenceToggleRow(
                    icon = Icons.Rounded.Favorite,
                    title = "Download liked songs",
                    subtitle = "Automatically save songs you like for offline listening",
                    checked = settings.downloadLikedSongs,
                    onCheckedChange = actions.onDownloadLikedSongsChange
                )
            }
        }
        item {
            Text(
                text = "Downloaded songs are stored with cover artwork and lyrics inside Music/NivakDownloads and appear under Library → Downloads.",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textMuted,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp)
            )
        }
        item { Spacer(modifier = Modifier.height(140.dp)) }
    }

    if (showQualityDialog) {
        AlertDialog(
            onDismissRequest = { showQualityDialog = false },
            containerColor = tokens.dialogBg,
            title = { Text("Download quality", color = tokens.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DownloadQualityOption.entries.forEach { option ->
                        val selected = settings.downloadQuality == option
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) tokens.accent.copy(alpha = 0.14f) else tokens.surfaceElevated)
                                .clickable {
                                    actions.onDownloadQualityChange(option)
                                    showQualityDialog = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (selected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (selected) tokens.accent else tokens.textMuted,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(option.displayName, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                                Text(option.subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showQualityDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
internal fun PlaybackBitChordPage(
    settings: AppSettings,
    telemetry: AudioPipelineTelemetry,
    activeRouteLabel: String,
    floatConfigured: Boolean,
    actions: SettingsPreferenceActions,
    onAutoMixEnabledChange: (Boolean) -> Unit,
    onOpenAutoMixStyleDialog: () -> Unit,
    onGaplessChange: (Boolean) -> Unit,
    onCrossfadeChange: (Int) -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onOpenEqualizer: () -> Unit,
    onBack: () -> Unit
) {
    val tokens = NivakThemeTokens.colors

    val srLabel = when {
        telemetry.sinkSampleRateHz > 0 -> String.format(java.util.Locale.US, "%.1f kHz", telemetry.sinkSampleRateHz / 1000.0)
        telemetry.inputSampleRateHz > 0 -> String.format(java.util.Locale.US, "%.1f kHz", telemetry.inputSampleRateHz / 1000.0)
        else -> "Auto"
    }
    val encLabel = when {
        telemetry.sinkEncodingLabel?.contains("Float", true) == true -> "32-bit float"
        floatConfigured -> "32-bit float requested"
        else -> "16-bit fallback"
    }
    val precisionSummary = "AudioTrack • $activeRouteLabel • $srLabel • $encLabel"

    PreferenceSubShell(title = "Playback", onBack = onBack) {
        item {
            PreferenceCardGroup {
                // Output precision header + 16-bit PCM | 32-bit float segmented pill
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.GraphicEq, null, tint = tokens.textSecondary, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Output precision", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(precisionSummary, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (tokens.isDark) Color(0xFF1F2026) else tokens.surfaceHighest)
                            .border(0.75.dp, tokens.divider, RoundedCornerShape(999.dp))
                            .padding(3.dp)
                    ) {
                        OutputPrecisionMode.entries.forEach { mode ->
                            val selected = settings.outputPrecisionMode == mode
                            val pillBg by animateColorAsState(
                                targetValue = if (selected) (if (tokens.isDark) Color(0xFF3A3C45) else tokens.surface) else Color.Transparent,
                                animationSpec = tween(180),
                                label = "prec_bg"
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(pillBg)
                                    .clickable { actions.onOutputPrecisionChange(mode) }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.displayName,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) tokens.textPrimary else tokens.textMuted
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = tokens.divider)
                PreferenceToggleRow(
                    icon = Icons.Rounded.VolumeUp,
                    title = "Loudness normalization",
                    subtitle = "Levels every track to the same loudness",
                    checked = settings.loudnessNormalization,
                    onCheckedChange = actions.onLoudnessNormalizationChange
                )
                HorizontalDivider(color = tokens.divider)
                PreferenceToggleRow(
                    icon = Icons.Rounded.PhoneAndroid,
                    title = "Disable on Phone Speaker",
                    subtitle = "Skip loudness boost when playing on built-in speaker",
                    checked = settings.loudnessDisableOnSpeaker,
                    onCheckedChange = actions.onLoudnessDisableOnSpeakerChange
                )
                HorizontalDivider(color = tokens.divider)
                PreferenceToggleRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Automix",
                    badgeText = "BETA",
                    subtitle = "Times and blends every transition from the tracks themselves. Turn it off if the phone gets hot or playback stutters.",
                    checked = settings.autoMixEnabled,
                    onCheckedChange = onAutoMixEnabledChange
                )
                if (settings.autoMixEnabled) {
                    HorizontalDivider(color = tokens.divider)
                    PreferenceToggleRow(
                        icon = Icons.Rounded.Album,
                        title = "Mix album tracks",
                        subtitle = "Blend songs in a row from the same album too, instead of playing them gapless",
                        checked = settings.autoMixMixAlbumTracks,
                        onCheckedChange = actions.onAutoMixMixAlbumTracksChange
                    )
                    HorizontalDivider(color = tokens.divider)
                    PreferenceToggleRow(
                        icon = Icons.Rounded.Tune,
                        title = "Mini-player art transition",
                        subtitle = "Shows artwork transitions in the mini-player during AutoMix",
                        checked = settings.autoMixMiniPlayerArtTransition,
                        onCheckedChange = actions.onAutoMixMiniPlayerArtTransitionChange
                    )
                    HorizontalDivider(color = tokens.divider)
                    PreferenceValueRow(
                        icon = Icons.Rounded.Tune,
                        title = "Automix style",
                        value = settings.autoMixStyle.displayName,
                        onClick = onOpenAutoMixStyleDialog
                    )
                }
                HorizontalDivider(color = tokens.divider)
                PreferenceValueRow(
                    icon = Icons.Rounded.Speed,
                    title = "Automix performance",
                    subtitle = "Sets how much CPU background analysis may use",
                    value = settings.autoMixPerformanceMode.displayName,
                    onClick = actions.onOpenAutomixPerformance
                )
                HorizontalDivider(color = tokens.divider)
                PreferenceToggleRow(
                    icon = Icons.Rounded.LinearScale,
                    title = "Skip silence",
                    subtitle = "Trim gaps longer than a second",
                    checked = settings.skipSilence,
                    onCheckedChange = actions.onSkipSilenceChange
                )
                HorizontalDivider(color = tokens.divider)
                PreferenceToggleRow(
                    icon = Icons.Rounded.CloudDone,
                    title = "Smart track buffering",
                    subtitle = "Stores the full track temporarily to prevent playback interruptions. Uses extra storage and data",
                    checked = settings.smartTrackBuffering,
                    onCheckedChange = actions.onSmartTrackBufferingChange
                )
                HorizontalDivider(color = tokens.divider)
                PreferenceToggleRow(
                    icon = Icons.Rounded.TouchApp,
                    title = "Haptic feedback",
                    subtitle = "Vibrates on controls and when playback pauses, resumes or changes track",
                    checked = settings.hapticsEnabled,
                    onCheckedChange = onHapticsChange
                )
                HorizontalDivider(color = tokens.divider)
                PreferenceToggleRow(
                    icon = Icons.Rounded.Bedtime,
                    title = "Fade out before pausing",
                    subtitle = "Gradually lowers volume over the last 30 seconds",
                    checked = settings.fadeOutBeforePausing,
                    onCheckedChange = actions.onFadeOutBeforePausingChange
                )
                HorizontalDivider(color = tokens.divider)
                PreferenceToggleRow(
                    icon = Icons.Rounded.BluetoothAudio,
                    title = "Auto-play on Bluetooth connection",
                    subtitle = "Resumes playback when Bluetooth headphones or a speaker connect, unless you paused it yourself",
                    checked = settings.autoPlayOnBluetoothConnection,
                    onCheckedChange = actions.onAutoPlayOnBluetoothChange
                )
                HorizontalDivider(color = tokens.divider)
                PreferenceToggleRow(
                    icon = Icons.Rounded.Call,
                    title = "Allow playback on call",
                    subtitle = "Keep music playing even during incoming or active phone calls",
                    checked = settings.allowPlaybackDuringCall,
                    onCheckedChange = actions.onAllowPlaybackDuringCallChange
                )
                HorizontalDivider(color = tokens.divider)
                PreferenceToggleRow(
                    icon = Icons.Rounded.LinearScale,
                    title = "Gapless playback",
                    checked = settings.gaplessPlayback,
                    onCheckedChange = onGaplessChange
                )
                if (!settings.autoMixEnabled) {
                    HorizontalDivider(color = tokens.divider)
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(
                            "Manual Crossfade • ${if (settings.crossfadeSeconds == 0) "Off" else "${settings.crossfadeSeconds}s"}",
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
                HorizontalDivider(color = tokens.divider)
                PreferenceNavRow(
                    icon = Icons.Rounded.Equalizer,
                    title = "Equalizer",
                    subtitle = "Tone, seven bands and balance",
                    onClick = onOpenEqualizer
                )
            }
        }
        item { Spacer(modifier = Modifier.height(150.dp)) }
    }
}

@Composable
internal fun AutomixPerformancePage(
    selectedMode: AutoMixPerformanceMode,
    onSelectMode: (AutoMixPerformanceMode) -> Unit,
    onBack: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    PreferenceSubShell(title = "Automix performance", onBack = onBack) {
        item {
            PreferenceCardGroup {
                AutoMixPerformanceMode.entries.forEachIndexed { idx, mode ->
                    if (idx > 0) HorizontalDivider(color = tokens.divider)
                    val selected = selectedMode == mode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectMode(mode) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(mode.displayName, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(mode.description, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
                        }
                        if (selected) {
                            Spacer(modifier = Modifier.width(12.dp))
                            Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = tokens.textPrimary, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
        item {
            Text(
                text = "Higher performance analyses tracks faster, but can use more battery and make the phone warmer.",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textMuted,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp)
            )
        }
        item { Spacer(modifier = Modifier.height(140.dp)) }
    }
}

@Composable
internal fun LocalMusicSettingsPage(
    settings: AppSettings,
    folders: List<FolderItem>,
    actions: SettingsPreferenceActions,
    onBack: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    var showFolderPicker by remember { mutableStateOf(false) }

    PreferenceSubShell(title = "Local music", onBack = onBack) {
        item {
            PreferenceCardGroup {
                PreferenceNavRow(
                    icon = Icons.Rounded.FolderOpen,
                    title = "Local music folder",
                    subtitle = if (settings.localMusicFolders.isEmpty()) {
                        "All audio folders"
                    } else {
                        "${settings.localMusicFolders.size} selected folder${if (settings.localMusicFolders.size == 1) "" else "s"}"
                    },
                    onClick = { showFolderPicker = true }
                )
                HorizontalDivider(color = tokens.divider)
                PreferenceToggleRow(
                    icon = Icons.Rounded.FilterList,
                    title = "Filter non-music audio",
                    subtitle = "Hides clips under 30 seconds, WAV files, voice notes, recordings and system sounds",
                    checked = settings.filterNonMusicAudio,
                    onCheckedChange = actions.onFilterNonMusicAudioChange
                )
            }
        }
        item { Spacer(modifier = Modifier.height(140.dp)) }
    }

    if (showFolderPicker) {
        AlertDialog(
            onDismissRequest = { showFolderPicker = false },
            containerColor = tokens.dialogBg,
            title = { Text("Local music folders", color = tokens.textPrimary) },
            text = {
                LazyColumn(modifier = Modifier.fillMaxWidth().height(320.dp)) {
                    item {
                        val allSelected = settings.localMusicFolders.isEmpty()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { actions.onClearLocalMusicFolders() }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (allSelected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
                                null,
                                tint = if (allSelected) tokens.accent else tokens.textMuted,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text("All audio folders", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                                Text("Include every discovered music folder", style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
                            }
                        }
                        HorizontalDivider(color = tokens.divider)
                    }
                    items(folders, key = { it.path }) { folder ->
                        val selected = folder.path in settings.localMusicFolders
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { actions.onToggleLocalMusicFolder(folder.path) }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(folder.name, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${folder.songCount} tracks • ${folder.path}", style = MaterialTheme.typography.bodySmall, color = tokens.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            NivakSwitch(
                                checked = selected,
                                onCheckedChange = { actions.onToggleLocalMusicFolder(folder.path) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showFolderPicker = false }) { Text("Done") }
            }
        )
    }
}

@Composable
internal fun ContentPreferencesSettingsPage(
    settings: AppSettings,
    actions: SettingsPreferenceActions,
    onShowSpeedDialChange: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    var showCustomizeDialog by remember { mutableStateOf(false) }

    PreferenceSubShell(title = "Content Preferences", onBack = onBack) {
        item {
            PreferenceCardGroup {
                PreferenceNavRow(
                    icon = Icons.Rounded.GridView,
                    title = "Customize Home",
                    subtitle = "Show, hide and reorder sections",
                    onClick = { showCustomizeDialog = true }
                )
                HorizontalDivider(color = tokens.divider)
                PreferenceToggleRow(
                    icon = Icons.Rounded.GridView,
                    title = "Speed dial",
                    subtitle = "Show YouTube's Listen again as a grid at the top of Home",
                    checked = settings.showSpeedDial,
                    onCheckedChange = onShowSpeedDialChange
                )
                HorizontalDivider(color = tokens.divider)
                PreferenceToggleRow(
                    icon = Icons.Rounded.Videocam,
                    title = "Replace music videos with tracks",
                    subtitle = "Play the audio track instead of the video. Installed addons are tried first, then the YouTube Music audio version; the next queue track is prepared ahead of time.",
                    checked = settings.replaceMusicVideosWithTracks,
                    onCheckedChange = actions.onReplaceMusicVideosChange
                )
                HorizontalDivider(color = tokens.divider)
                PreferenceToggleRow(
                    icon = Icons.Rounded.VisibilityOff,
                    title = "Hide Recents",
                    checked = settings.hideRecents,
                    onCheckedChange = actions.onHideRecentsChange
                )
                HorizontalDivider(color = tokens.divider)
                PreferenceToggleRow(
                    icon = Icons.Rounded.VisibilityOff,
                    title = "Hide videos from Home",
                    subtitle = "Shelves of only videos go too. Search, artists and playlists still show them",
                    checked = settings.hideVideosFromHome,
                    onCheckedChange = actions.onHideVideosFromHomeChange
                )
                HorizontalDivider(color = tokens.divider)
                PreferenceToggleRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Hide Top Picks for You",
                    checked = settings.hideTopPicks,
                    onCheckedChange = actions.onHideTopPicksChange
                )
                HorizontalDivider(color = tokens.divider)
                PreferenceToggleRow(
                    icon = Icons.Rounded.Star,
                    title = "Hide Find Your Mood",
                    checked = settings.hideFindYourMood,
                    onCheckedChange = actions.onHideFindYourMoodChange
                )
                HorizontalDivider(color = tokens.divider)
                PreferenceToggleRow(
                    icon = Icons.Rounded.VisibilityOff,
                    title = "Hide Category Chips",
                    checked = settings.hideCategoryChips,
                    onCheckedChange = actions.onHideCategoryChipsChange
                )
                HorizontalDivider(color = tokens.divider)
                PreferenceToggleRow(
                    icon = Icons.Rounded.GridView,
                    title = "Square video thumbnails",
                    subtitle = "Show music videos as squares everywhere, including the player",
                    checked = settings.squareVideoThumbnails,
                    onCheckedChange = actions.onSquareVideoThumbnailsChange
                )
                HorizontalDivider(color = tokens.divider)
                PreferenceToggleRow(
                    icon = Icons.Rounded.Podcasts,
                    title = "Podcasts",
                    subtitle = "Enable podcast shows and episodes across home, search, and collections",
                    checked = settings.podcastsEnabled,
                    onCheckedChange = actions.onPodcastsEnabledChange
                )
            }
        }
        item { Spacer(modifier = Modifier.height(140.dp)) }
    }

    if (showCustomizeDialog) {
        CustomizeHomeDialog(
            initialOrder = settings.homeSectionOrder,
            initialHidden = settings.hiddenHomeSections,
            onReset = {
                actions.onResetHomeCustomization()
                showCustomizeDialog = false
            },
            onDone = { order, hidden ->
                actions.onSaveHomeCustomization(order, hidden)
                showCustomizeDialog = false
            },
            onDismiss = { showCustomizeDialog = false }
        )
    }
}

@Composable
private fun CustomizeHomeDialog(
    initialOrder: List<String>,
    initialHidden: Set<String>,
    onReset: () -> Unit,
    onDone: (List<String>, Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    var order by remember(initialOrder) {
        val base = initialOrder.filter { HomeSectionItem.fromId(it) != null }.toMutableList()
        HomeSectionItem.defaultOrderIds.forEach { if (it !in base) base.add(it) }
        mutableStateOf(base.toList())
    }
    var hidden by remember(initialHidden) { mutableStateOf(initialHidden) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(tokens.dialogBg)
                .border(0.75.dp, tokens.glassBorder, RoundedCornerShape(22.dp))
                .padding(top = 18.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Customize Home",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Show, hide and reorder sections",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textMuted
            )
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = tokens.divider)

            order.forEachIndexed { idx, id ->
                val item = HomeSectionItem.fromId(id) ?: return@forEachIndexed
                val isVisible = id !in hidden
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            hidden = if (isVisible) hidden + id else hidden - id
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragHandle,
                        contentDescription = null,
                        tint = tokens.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (isVisible) tokens.textPrimary else tokens.textMuted,
                        modifier = Modifier.weight(1f)
                    )
                    if (idx > 0) {
                        IconButton(
                            onClick = {
                                val next = order.toMutableList()
                                val swapped = next[idx - 1]
                                next[idx - 1] = next[idx]
                                next[idx] = swapped
                                order = next
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowUp, "Move up", tint = tokens.textSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                    if (idx < order.lastIndex) {
                        IconButton(
                            onClick = {
                                val next = order.toMutableList()
                                val swapped = next[idx + 1]
                                next[idx + 1] = next[idx]
                                next[idx] = swapped
                                order = next
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowDown, "Move down", tint = tokens.textSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = if (isVisible) "Visible" else "Hidden",
                        tint = if (isVisible) tokens.textPrimary else tokens.textMuted.copy(alpha = 0.22f),
                        modifier = Modifier.size(18.dp)
                    )
                }
                HorizontalDivider(color = tokens.divider)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onReset)
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Reset to default",
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.textMuted
                )
            }
            HorizontalDivider(color = tokens.divider)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onDone(order, hidden) }
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Done",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary
                )
            }
        }
    }
}

@Composable
private fun PreferenceSubShell(
    title: String,
    onBack: () -> Unit,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit
) {
    val tokens = NivakThemeTokens.colors
    Column(modifier = Modifier.fillMaxSize().background(tokens.background)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 20.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(tokens.iconCircleBg)
                    .border(0.75.dp, tokens.glassBorder, CircleShape)
                    .pressableScale(0.88f)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = tokens.textPrimary, modifier = Modifier.size(20.dp))
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = tokens.textPrimary,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            content = content
        )
    }
}

@Composable
private fun PreferenceCardGroup(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val tokens = NivakThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(tokens.surfaceElevated)
            .border(0.75.dp, tokens.divider, RoundedCornerShape(18.dp)),
        content = content
    )
}

@Composable
private fun PreferenceToggleRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    badgeText: String? = null
) {
    val tokens = NivakThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = tokens.textSecondary, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                if (!badgeText.isNullOrBlank()) {
                    Spacer(modifier = Modifier.width(7.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(tokens.surfaceHighest)
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(badgeText, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = tokens.textSecondary)
                    }
                }
            }
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        NivakSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun PreferenceValueRow(
    icon: ImageVector,
    title: String,
    value: String,
    onClick: () -> Unit,
    subtitle: String? = null
) {
    val tokens = NivakThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = tokens.textSecondary, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
        Spacer(modifier = Modifier.width(4.dp))
        Icon(Icons.Rounded.ChevronRight, null, tint = tokens.textMuted, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun PreferenceNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = tokens.textSecondary, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = tokens.textMuted, modifier = Modifier.size(18.dp))
    }
}

@Composable
internal fun BackupRestoreSettingsPage(
    state: BackupRestoreUiState,
    onCreateBackup: (android.net.Uri, Set<BackupCategory>) -> Unit,
    onInspectRestoreUri: (android.net.Uri) -> Unit,
    onConfirmRestore: (Set<BackupCategory>) -> Unit,
    onDismissPendingRestore: () -> Unit,
    onDismissStatus: () -> Unit,
    onBack: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    var showBackupOptionsDialog by remember { mutableStateOf(false) }
    var selectedBackupCategories by remember {
        mutableStateOf(BackupCategory.entries.filter { it.defaultSelected }.toSet())
    }
    var selectedRestoreCategories by remember(state.pendingInspection) {
        mutableStateOf(state.pendingInspection?.availableCategories ?: emptySet())
    }

    val createCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            onCreateBackup(uri, selectedBackupCategories)
        }
    }

    val openCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onInspectRestoreUri(uri)
        }
    }

    PreferenceSubShell(title = "Backup & Restore", onBack = onBack) {
        if (!state.statusMessage.isNullOrBlank()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (state.isError) Color(0xFFEF4444).copy(alpha = 0.14f)
                            else tokens.accent.copy(alpha = 0.14f)
                        )
                        .border(
                            0.75.dp,
                            if (state.isError) Color(0xFFEF4444).copy(alpha = 0.4f) else tokens.accent.copy(alpha = 0.35f),
                            RoundedCornerShape(16.dp)
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    if (!state.isBusy) {
                        TextButton(onClick = onDismissStatus) {
                            Text("OK", color = tokens.accent)
                        }
                    }
                }
            }
        }

        item {
            PreferenceCardGroup {
                PreferenceNavRow(
                    icon = Icons.Rounded.Backup,
                    title = "Back up to CSV",
                    subtitle = "Export settings, playlists, liked songs, online library & addons with category toggles",
                    onClick = { if (!state.isBusy) showBackupOptionsDialog = true }
                )
                HorizontalDivider(color = tokens.divider)
                PreferenceNavRow(
                    icon = Icons.Rounded.Restore,
                    title = "Restore from CSV",
                    subtitle = "Import a Nivak CSV backup or standalone CSV playlist",
                    onClick = {
                        if (!state.isBusy) {
                            openCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"))
                        }
                    }
                )
            }
        }

        item {
            Text(
                text = "For security, private login tokens and cookies (Google, Spotify sp_dc, Discord, Last.fm, and Telegram keys) are never written into backup CSV files.",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textMuted,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
        item { Spacer(modifier = Modifier.height(140.dp)) }
    }

    if (showBackupOptionsDialog) {
        BackupCategorySelectionDialog(
            title = "Back up data to CSV",
            subtitle = "Choose which app data to include in the CSV file:",
            confirmLabel = "Create CSV",
            categories = BackupCategory.entries,
            selected = selectedBackupCategories,
            counts = emptyMap(),
            onToggle = { cat, checked ->
                selectedBackupCategories = if (checked) selectedBackupCategories + cat else selectedBackupCategories - cat
            },
            onConfirm = {
                showBackupOptionsDialog = false
                val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmm", java.util.Locale.US).format(java.util.Date())
                createCsvLauncher.launch("Nivak_Backup_$stamp.csv")
            },
            onDismiss = { showBackupOptionsDialog = false }
        )
    }

    val pending = state.pendingInspection
    if (pending != null && state.pendingRestoreUri != null) {
        val availList = BackupCategory.entries.filter { it in pending.availableCategories }
        BackupCategorySelectionDialog(
            title = if (pending.isStandalonePlaylistCsv) "Import CSV Playlist" else "Restore from CSV",
            subtitle = if (pending.isStandalonePlaylistCsv) {
                "Found playlist rows in CSV file:"
            } else {
                "Choose which sections from this backup to restore:"
            },
            confirmLabel = "Restore",
            categories = availList,
            selected = selectedRestoreCategories,
            counts = pending.categoryCounts,
            onToggle = { cat, checked ->
                selectedRestoreCategories = if (checked) selectedRestoreCategories + cat else selectedRestoreCategories - cat
            },
            onConfirm = {
                onConfirmRestore(selectedRestoreCategories)
            },
            onDismiss = onDismissPendingRestore
        )
    }
}

@Composable
private fun BackupCategorySelectionDialog(
    title: String,
    subtitle: String,
    confirmLabel: String,
    categories: List<BackupCategory>,
    selected: Set<BackupCategory>,
    counts: Map<BackupCategory, Int>,
    onToggle: (BackupCategory, Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.dialogBg,
        title = { Text(title, color = tokens.textPrimary) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
                categories.forEach { cat ->
                    val checked = cat in selected
                    val count = counts[cat]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (checked) tokens.selectedRowBg else tokens.surfaceElevated)
                            .clickable { onToggle(cat, !checked) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (count != null) "${cat.title} ($count)" else cat.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.textPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = cat.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textMuted
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        NivakSwitch(
                            checked = checked,
                            onCheckedChange = { onToggle(cat, it) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = selected.isNotEmpty()
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = tokens.textSecondary)
            }
        }
    )
}
