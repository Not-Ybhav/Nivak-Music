package com.nivak.player.ui.addons

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import com.nivak.player.ui.theme.NivakSwitch
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nivak.player.data.addons.AddonConnectionResult
import com.nivak.player.data.addons.AddonDownloadStatus
import com.nivak.player.data.addons.AddonDownloadTask
import com.nivak.player.data.addons.AddonHealthStatus
import com.nivak.player.data.addons.BitChordAddon
import com.nivak.player.data.ytmusic.YtMusicSession
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.obsidianGlass
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.util.FormatUtils

/**
 * BitChord-inspired **Sources / Addons** settings screen featuring:
 *  - Default to Addon Search toggle
 *  - Ordered multi-addon list (`SOURCES, TRIED IN THIS ORDER`) with live health status,
 *    quality tier label, downloads-allowed caption, up/down reorder arrows, and enable toggle
 *  - `+ Add an addon` row & top `+` button with live **Test Connection** dialog
 *  - SAF custom download folder picker & live downloads queue
 *  - **Track length tolerance** slider (`1 s – 20 s`, default `5 s`)
 */
@Composable
fun AddonsSettingsScreen(
    addons: List<BitChordAddon>,
    downloadTasks: List<AddonDownloadTask>,
    downloadDirLabel: String,
    defaultToAddonSearch: Boolean,
    directStreamFromAddons: Boolean = false,
    trackLengthToleranceSec: Int,
    builtInYtMusicEnabled: Boolean = true,
    isBusy: Boolean,
    isTestingConnection: Boolean,
    connectionTestResult: AddonConnectionResult?,
    statusMessage: String?,
    onBack: () -> Unit,
    onOpenOnlineSearch: () -> Unit,
    onTestConnection: (String) -> Unit,
    onClearConnectionTest: () -> Unit,
    onAddOrUpdateAddon: (url: String, customName: String, existingId: String?) -> Unit,
    onRefreshAllHealth: () -> Unit,
    onToggleAddonEnabled: (String, Boolean) -> Unit,
    onUpdateAddonQuality: (String, String) -> Unit,
    onMoveAddon: (String, Int) -> Unit,
    onRemoveAddon: (String) -> Unit,
    onToggleBuiltInYtMusic: (Boolean) -> Unit = {},
    onToggleDefaultToAddonSearch: (Boolean) -> Unit,
    onToggleDirectStreamFromAddons: (Boolean) -> Unit = {},
    onChangeTrackLengthTolerance: (Int) -> Unit,
    onPickDownloadFolder: (Uri) -> Unit,
    onResetDownloadFolder: () -> Unit,
    onCancelDownload: (String) -> Unit,
    onRetryDownload: (String) -> Unit,
    onClearFinishedDownloads: () -> Unit,
    onDismissStatus: () -> Unit,
    modifier: Modifier = Modifier,
    ytSession: YtMusicSession = YtMusicSession(),
    onOpenYtLogin: () -> Unit = {},
    onRefreshYtFeed: () -> Unit = {},
    onSignOutYt: () -> Unit = {}
) {
    val tokens = NivakThemeTokens.colors
    var showAddDialog by remember { mutableStateOf(false) }
    var editingAddon by remember { mutableStateOf<BitChordAddon?>(null) }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) onPickDownloadFolder(uri)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        // Header matching BitChord Sources screen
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
            Text(
                text = "Sources",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onRefreshAllHealth, enabled = !isBusy && addons.isNotEmpty(), modifier = Modifier.size(38.dp)) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Check all addons", tint = tokens.textSecondary, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .obsidianGlass(CircleShape, tintColor = tokens.iconCircleBg, alpha = 0.9f, borderAlpha = 0.14f)
                    .pressableScale(pressedScale = 0.88f)
                    .clickable(onClick = onOpenOnlineSearch),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Search, contentDescription = "Search addons", tint = tokens.textPrimary, modifier = Modifier.size(19.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(tokens.primaryButtonBg)
                    .pressableScale(pressedScale = 0.88f)
                    .clickable {
                        onClearConnectionTest()
                        showAddDialog = true
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add addon", tint = tokens.primaryButtonFg, modifier = Modifier.size(21.dp))
            }
        }

        if (!statusMessage.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(tokens.surfaceElevated)
                    .border(0.75.dp, tokens.glassBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismissStatus, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = tokens.textMuted, modifier = Modifier.size(15.dp))
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 156.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // ── Default to Addon Search Toggle ──
            item(key = "default_search_toggle") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .obsidianGlass(
                            RoundedCornerShape(20.dp),
                            tintColor = tokens.surfaceElevated,
                            alpha = if (tokens.isDark) 0.72f else 0.92f,
                            borderAlpha = 0.14f
                        )
                        .clickable { onToggleDefaultToAddonSearch(!defaultToAddonSearch) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Default to Addon Search",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "Open Search directly in Addons mode to stream & download Hi-Res tracks",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textMuted
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    NivakSwitch(
                        checked = defaultToAddonSearch,
                        onCheckedChange = onToggleDefaultToAddonSearch
                    )
                }
            }

            // ── Direct Stream from Addons Toggle (OFF by default, disabled & greyed out until an addon is added) ──
            item(key = "direct_addon_stream_toggle") {
                val hasAddons = addons.isNotEmpty()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (hasAddons) 1f else 0.45f)
                        .obsidianGlass(
                            RoundedCornerShape(20.dp),
                            tintColor = tokens.surfaceElevated,
                            alpha = if (tokens.isDark) 0.72f else 0.92f,
                            borderAlpha = 0.14f
                        )
                        .clickable(enabled = hasAddons) {
                            onToggleDirectStreamFromAddons(!directStreamFromAddons)
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Direct stream from addons",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = if (hasAddons) {
                                "Prioritize loading Hi-Res audio from addons first instead of starting with YouTube Music standard quality"
                            } else {
                                "Add an addon below to enable direct Hi-Res streaming"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textMuted
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    NivakSwitch(
                        checked = if (hasAddons) directStreamFromAddons else false,
                        onCheckedChange = { if (hasAddons) onToggleDirectStreamFromAddons(it) },
                        enabled = hasAddons
                    )
                }
            }

            // ── Optional Google / YouTube Music Account Card ──
            item(key = "yt_account_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .obsidianGlass(
                            RoundedCornerShape(20.dp),
                            tintColor = tokens.surfaceElevated,
                            alpha = if (tokens.isDark) 0.72f else 0.92f,
                            borderAlpha = 0.14f
                        )
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (ytSession.isSignedIn && !ytSession.accountAvatarUrl.isNullOrBlank()) {
                            AlbumArt(
                                artworkUri = ytSession.accountAvatarUrl,
                                seed = ytSession.accountName.ifBlank { "YT" },
                                shape = CircleShape,
                                modifier = Modifier.size(40.dp)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFF0033).copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("YT", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Color(0xFFFF3355))
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (ytSession.isSignedIn) ytSession.accountName.ifBlank { "YouTube Music Connected" } else "YouTube Music Account (Optional)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (ytSession.isSignedIn) {
                                    ytSession.accountHandle.ifBlank { "Syncing Liked Songs, Playlists & Home feed" }
                                } else {
                                    "Sign in to sync your Liked Songs, Playlists & personalized Home mixes"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (ytSession.isSignedIn) {
                            Button(
                                onClick = onRefreshYtFeed,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryButtonBg, contentColor = tokens.primaryButtonFg),
                                modifier = Modifier.weight(1f)
                            ) { Text("Refresh Feed") }
                            OutlinedButton(onClick = onSignOutYt, shape = RoundedCornerShape(999.dp)) {
                                Text("Sign Out", color = Color(0xFFFF6B6B))
                            }
                        } else {
                            Button(
                                onClick = onOpenYtLogin,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryButtonBg, contentColor = tokens.primaryButtonFg),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Sign in with Google") }
                        }
                    }
                }
            }

            // ── Ordered Sources List (BitChord Screenshot Layout) ──
            item(key = "sources_header") {
                Text(
                    text = "SOURCES, TRIED IN THIS ORDER",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textMuted,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                )
            }

            item(key = "sources_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .obsidianGlass(
                            RoundedCornerShape(22.dp),
                            tintColor = tokens.surfaceElevated,
                            alpha = if (tokens.isDark) 0.72f else 0.94f,
                            borderAlpha = 0.14f
                        )
                        .padding(vertical = 4.dp)
                ) {
                    addons.forEachIndexed { index, addon ->
                        SourceAddonRow(
                            orderNumber = index + 1,
                            addon = addon,
                            canMoveUp = index > 0,
                            canMoveDown = index < addons.lastIndex,
                            onMoveUp = { onMoveAddon(addon.id, -1) },
                            onMoveDown = { onMoveAddon(addon.id, 1) },
                            onToggleEnabled = { onToggleAddonEnabled(addon.id, it) },
                            onClick = {
                                onClearConnectionTest()
                                editingAddon = addon
                            }
                        )
                        HorizontalDivider(
                            color = tokens.divider,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }

                    // Built-in YouTube Music source (ON by default & locked so base playback always works)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(Color(0xFFFF0033).copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "YT",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFF3355).copy(alpha = 0.85f)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "YouTube Music",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = "Built-in • Always enabled (search & base streaming)",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        NivakSwitch(
                            checked = true,
                            onCheckedChange = {},
                            enabled = false
                        )
                    }
                    HorizontalDivider(
                        color = tokens.divider,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )

                    // Bottom "+ Add an addon" row matching screenshot
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onClearConnectionTest()
                                showAddDialog = true
                            }
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = null,
                            tint = tokens.textPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Add an addon",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = "Point Nivak at an addon server you host or were given a link to",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textMuted
                            )
                        }
                    }
                }
            }

            item(key = "sources_footer") {
                Text(
                    text = "If a source does not have a track or cannot be reached, Nivak tries the next one in order. Tap any row to test connection, pick quality, or edit.",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textMuted,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
            }

            // ── Source Matching Slider (Track Length Tolerance) ──
            item(key = "matching_hdr") {
                Text(
                    text = "SOURCE MATCHING",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textMuted,
                    modifier = Modifier.padding(start = 4.dp, top = 6.dp)
                )
            }
            item(key = "matching_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .obsidianGlass(
                            RoundedCornerShape(20.dp),
                            tintColor = tokens.surfaceElevated,
                            alpha = if (tokens.isDark) 0.72f else 0.92f,
                            borderAlpha = 0.14f
                        )
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = tokens.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Track length tolerance",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = "Maximum duration difference allowed for a fallback stream",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textMuted
                            )
                        }
                        Text(
                            text = "${trackLengthToleranceSec} s",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary
                        )
                    }
                    Slider(
                        value = trackLengthToleranceSec.toFloat(),
                        onValueChange = { onChangeTrackLengthTolerance(it.toInt().coerceIn(1, 20)) },
                        valueRange = 1f..20f,
                        steps = 18,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = tokens.textPrimary,
                            inactiveTrackColor = tokens.surfaceHighest
                        )
                    )
                    Text(
                        text = "A larger tolerance accepts more source matches; a smaller tolerance is stricter. Default is 5 seconds.",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted
                    )
                }
            }

            // ── Download Folder (SAF Custom Path) ──
            item(key = "download_folder") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .obsidianGlass(
                            RoundedCornerShape(20.dp),
                            tintColor = tokens.surfaceElevated,
                            alpha = if (tokens.isDark) 0.72f else 0.92f,
                            borderAlpha = 0.14f
                        )
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(tokens.iconCircleBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Download Folder", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                            Text(
                                text = downloadDirLabel.ifBlank { "Music/NivakDownloads (default)" },
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { folderPicker.launch(null) },
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryButtonBg, contentColor = tokens.primaryButtonFg),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Choose Folder")
                        }
                        if (downloadDirLabel.isNotBlank()) {
                            OutlinedButton(
                                onClick = onResetDownloadFolder,
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text("Reset", color = tokens.textPrimary)
                            }
                        }
                    }
                }
            }

            // ── Active Downloads Queue ──
            if (downloadTasks.isNotEmpty()) {
                item(key = "downloads_hdr") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("DOWNLOADS (${downloadTasks.size})", style = MaterialTheme.typography.labelMedium, color = tokens.textMuted)
                        TextButton(onClick = onClearFinishedDownloads) {
                            Text("Clear Done", color = tokens.textSecondary)
                        }
                    }
                }
                items(downloadTasks.take(15), key = { "dl_${it.id}" }) { task ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(tokens.surfaceElevated)
                            .border(0.75.dp, tokens.divider, RoundedCornerShape(16.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(task.title, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val sub = when (task.status) {
                                    AddonDownloadStatus.QUEUED -> "Queued • ${task.formatLabel}"
                                    AddonDownloadStatus.DOWNLOADING -> {
                                        if (task.statusNote.isNotBlank() && !task.statusNote.startsWith("Downloading")) {
                                            "${task.statusNote} • ${task.formatLabel}"
                                        } else {
                                            val done = FormatUtils.formatFileSize(task.bytesDownloaded)
                                            val tot = if (task.totalBytes > 0L) " / ${FormatUtils.formatFileSize(task.totalBytes)}" else ""
                                            "${task.addonName} • ${task.formatLabel} • $done$tot"
                                        }
                                    }
                                    AddonDownloadStatus.COMPLETED -> "Saved • ${task.addonName} • ${task.formatLabel}"
                                    AddonDownloadStatus.FAILED -> task.errorMessage?.takeIf { it.isNotBlank() } ?: "Failed"
                                    AddonDownloadStatus.CANCELLED -> "Cancelled"
                                }
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (task.status == AddonDownloadStatus.FAILED) Color(0xFFFF6B6B) else tokens.textMuted,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            when (task.status) {
                                AddonDownloadStatus.QUEUED, AddonDownloadStatus.DOWNLOADING -> {
                                    IconButton(onClick = { onCancelDownload(task.id) }, modifier = Modifier.size(30.dp)) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = tokens.textSecondary, modifier = Modifier.size(16.dp))
                                    }
                                }
                                AddonDownloadStatus.FAILED, AddonDownloadStatus.CANCELLED -> {
                                    IconButton(onClick = { onRetryDownload(task.id) }, modifier = Modifier.size(30.dp)) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "Retry", tint = tokens.accent, modifier = Modifier.size(17.dp))
                                    }
                                }
                                AddonDownloadStatus.COMPLETED -> {}
                            }
                        }
                        if (task.status == AddonDownloadStatus.DOWNLOADING) {
                            if (task.totalBytes > 0L) {
                                LinearProgressIndicator(
                                    progress = { task.progress },
                                    color = tokens.accent,
                                    trackColor = tokens.surfaceHighest,
                                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape)
                                )
                            } else {
                                LinearProgressIndicator(
                                    color = tokens.accent,
                                    trackColor = tokens.surfaceHighest,
                                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        BitChordAddonEditorDialog(
            existingAddon = null,
            isBusy = isBusy,
            isTesting = isTestingConnection,
            testResult = connectionTestResult,
            onTestConnection = onTestConnection,
            onSave = { url, name, existingId -> onAddOrUpdateAddon(url, name, existingId) },
            onDismiss = {
                onClearConnectionTest()
                showAddDialog = false
            }
        )
    }

    editingAddon?.let { addon ->
        val liveAddon = addons.firstOrNull { it.id == addon.id } ?: addon
        BitChordAddonEditorDialog(
            existingAddon = liveAddon,
            isBusy = isBusy,
            isTesting = isTestingConnection,
            testResult = connectionTestResult,
            onTestConnection = onTestConnection,
            onSave = { url, name, existingId -> onAddOrUpdateAddon(url, name, existingId) },
            onSelectQuality = onUpdateAddonQuality,
            onRemove = onRemoveAddon,
            onDismiss = {
                onClearConnectionTest()
                editingAddon = null
            }
        )
    }
}

@Composable
private fun SourceAddonRow(
    orderNumber: Int,
    addon: BitChordAddon,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onClick: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val healthColor = when (addon.healthStatus) {
        AddonHealthStatus.ONLINE -> tokens.textMuted
        AddonHealthStatus.AUTH_REQUIRED -> Color(0xFFFFB74D)
        AddonHealthStatus.ERROR, AddonHealthStatus.UNREACHABLE -> Color(0xFFFF6B6B)
        AddonHealthStatus.UNKNOWN -> tokens.textMuted
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = orderNumber.toString(),
            style = MaterialTheme.typography.labelLarge,
            color = tokens.textMuted,
            modifier = Modifier.width(20.dp)
        )
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(tokens.iconCircleBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Extension,
                contentDescription = null,
                tint = if (addon.enabled && addon.healthStatus != AddonHealthStatus.ERROR) tokens.textPrimary else tokens.textMuted,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = addon.displayName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (addon.enabled) tokens.textPrimary else tokens.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = addon.qualitySummary,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (addon.healthMessage.isNotBlank()) {
                Text(
                    text = addon.healthMessage,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (addon.healthStatus == AddonHealthStatus.ERROR) FontWeight.SemiBold else FontWeight.Normal,
                    color = healthColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    tint = tokens.textMuted,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = if (addon.allowDownloads) "Downloads allowed" else "Streaming only",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textMuted
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton(
                onClick = onMoveUp,
                enabled = canMoveUp,
                modifier = Modifier.size(22.dp)
            ) {
                Icon(
                    Icons.Rounded.ArrowUpward,
                    contentDescription = "Move up",
                    tint = if (canMoveUp) tokens.textSecondary else tokens.textMuted.copy(alpha = 0.25f),
                    modifier = Modifier.size(14.dp)
                )
            }
            IconButton(
                onClick = onMoveDown,
                enabled = canMoveDown,
                modifier = Modifier.size(22.dp)
            ) {
                Icon(
                    Icons.Rounded.ArrowDownward,
                    contentDescription = "Move down",
                    tint = if (canMoveDown) tokens.textSecondary else tokens.textMuted.copy(alpha = 0.25f),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(2.dp))
        NivakSwitch(
            checked = addon.enabled,
            onCheckedChange = onToggleEnabled
        )
    }
}
