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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.nivak.player.data.addons.AddonDownloadStatus
import com.nivak.player.data.addons.AddonDownloadTask
import com.nivak.player.data.addons.AddonRegistry
import com.nivak.player.data.addons.AddonRegistryEntry
import com.nivak.player.data.addons.AddonTemplate
import com.nivak.player.data.addons.InstalledAddon
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.obsidianGlass
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.util.FormatUtils
import java.io.File

@Composable
fun AddonsSettingsScreen(
    registries: List<AddonRegistry>,
    installedAddons: List<InstalledAddon>,
    downloadTasks: List<AddonDownloadTask>,
    downloadDirLabel: String,
    isBusy: Boolean,
    installingId: String?,
    statusMessage: String?,
    onBack: () -> Unit,
    onOpenOnlineSearch: () -> Unit,
    onAddSourceUrl: (String) -> Unit,
    onAddSpotiFlacPreset: () -> Unit,
    onRefreshRegistry: (String) -> Unit,
    onRemoveRegistry: (String) -> Unit,
    onInstallEntry: (AddonRegistryEntry) -> Unit,
    onToggleAddonEnabled: (String, Boolean) -> Unit,
    onSaveAddonConfig: (addonId: String, values: Map<String, String>, bridgeUrl: String) -> Unit,
    onRunAddonAction: (InstalledAddon, action: String, values: Map<String, String>, bridgeUrl: String) -> Unit,
    onUninstallAddon: (String) -> Unit,
    onPickDownloadFolder: (Uri) -> Unit,
    onResetDownloadFolder: () -> Unit,
    onCancelDownload: (String) -> Unit,
    onRetryDownload: (String) -> Unit,
    onClearFinishedDownloads: () -> Unit,
    onDismissStatus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    val clipboard = LocalClipboardManager.current
    var showAddDialog by remember { mutableStateOf(false) }
    var showDeveloperGuide by remember { mutableStateOf(false) }
    var configuringAddon by remember { mutableStateOf<InstalledAddon?>(null) }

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
        // Header with Search & Plus (+) buttons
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
                text = "Addons",
                style = MaterialTheme.typography.headlineMedium,
                color = tokens.textPrimary,
                modifier = Modifier.weight(1f)
            )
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
                    .clickable { showAddDialog = true },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add addon or repo", tint = tokens.primaryButtonFg, modifier = Modifier.size(21.dp))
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
            // ── Download Folder (SAF Custom Path) ──
            item(key = "download_folder") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .obsidianGlass(RoundedCornerShape(20.dp), tintColor = tokens.surfaceElevated, alpha = if (tokens.isDark) 0.72f else 0.92f, borderAlpha = 0.14f)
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
                items(downloadTasks.take(12), key = { "dl_${it.id}" }) { task ->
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
                                Text(task.track.title, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val sub = when (task.status) {
                                    AddonDownloadStatus.QUEUED -> "Queued • ${task.format.label}"
                                    AddonDownloadStatus.DOWNLOADING -> {
                                        val done = FormatUtils.formatFileSize(task.bytesDownloaded)
                                        val tot = if (task.totalBytes > 0L) " / ${FormatUtils.formatFileSize(task.totalBytes)}" else ""
                                        "${task.format.label} • $done$tot"
                                    }
                                    AddonDownloadStatus.COMPLETED -> "Saved • ${task.format.label}"
                                    AddonDownloadStatus.FAILED -> task.errorMessage ?: "Failed"
                                    AddonDownloadStatus.CANCELLED -> "Cancelled"
                                }
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (task.status == AddonDownloadStatus.FAILED) Color(0xFFFF6B6B) else tokens.textMuted,
                                    maxLines = 1,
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

            // ── Installed Addons ──
            item(key = "installed_hdr") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("INSTALLED ADDONS (${installedAddons.size})", style = MaterialTheme.typography.labelMedium, color = tokens.textMuted)
                    if (installedAddons.any { it.isRunnable && it.enabled }) {
                        Text(
                            text = "Search Online →",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onOpenOnlineSearch)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            if (installedAddons.isEmpty()) {
                item(key = "installed_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(tokens.surfaceElevated)
                            .border(0.75.dp, tokens.divider, RoundedCornerShape(18.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("No addons installed yet", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                        Text(
                            "Tap + above to paste a registry JSON, custom addon JSON, or GitHub repo link.",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textMuted
                        )
                        OutlinedButton(
                            onClick = onAddSpotiFlacPreset,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text("Load SpotiFLAC-Extension Registry", color = tokens.textPrimary)
                        }
                    }
                }
            } else {
                items(installedAddons, key = { "inst_${it.id}" }) { addon ->
                    InstalledAddonCard(
                        addon = addon,
                        onToggleEnabled = { onToggleAddonEnabled(addon.id, it) },
                        onConfigure = { configuringAddon = addon }
                    )
                }
            }

            // ── Repositories / Catalog ──
            item(key = "repos_hdr") {
                Text("REPOSITORIES (${registries.size})", style = MaterialTheme.typography.labelMedium, color = tokens.textMuted)
            }

            registries.forEach { reg ->
                item(key = "reg_${reg.url}") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .obsidianGlass(RoundedCornerShape(18.dp), tintColor = tokens.surfaceElevated, alpha = if (tokens.isDark) 0.65f else 0.9f, borderAlpha = 0.12f)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(reg.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${reg.entries.size} extensions", style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
                            }
                            IconButton(onClick = { onRefreshRegistry(reg.url) }, enabled = !isBusy, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = tokens.textSecondary, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onRemoveRegistry(reg.url) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove", tint = tokens.textMuted, modifier = Modifier.size(18.dp))
                            }
                        }

                        if (!reg.lastError.isNullOrBlank()) {
                            Text(reg.lastError, style = MaterialTheme.typography.labelSmall, color = Color(0xFFFF6B6B))
                        }

                        HorizontalDivider(color = tokens.divider)

                        reg.entries.forEach { entry ->
                            val isInstalled = installedAddons.any { it.id == entry.id }
                            val isInstalling = installingId == entry.id
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AddonIconBox(localPath = null, remoteUrl = entry.iconUrl, modifier = Modifier.size(36.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(entry.displayName, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = if (entry.downloadUrl.endsWith(".sflx", true) || entry.downloadUrl.endsWith(".spotiflac-ext", true)) "On-Device" else "Native",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (entry.isNativelySupported) tokens.accent else tokens.textMuted,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (entry.isNativelySupported) tokens.accent.copy(alpha = 0.16f) else tokens.surfaceHighest)
                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                    if (entry.description.isNotBlank()) {
                                        Text(entry.description, style = MaterialTheme.typography.labelSmall, color = tokens.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                if (isInstalling) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = tokens.accent)
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(if (isInstalled) tokens.surfaceHighest else tokens.primaryButtonBg)
                                            .clickable(enabled = !isBusy) { onInstallEntry(entry) }
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = if (isInstalled) "Update" else "Install",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isInstalled) tokens.textSecondary else tokens.primaryButtonFg
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ── Create Your Own Addon Card ──
            item(key = "dev_guide") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(tokens.surfaceElevated)
                        .border(0.75.dp, tokens.divider, RoundedCornerShape(18.dp))
                        .clickable { showDeveloperGuide = true }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(tokens.iconCircleBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Code, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(20.dp))
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Create Your Own Addon", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                        Text("Copy the open addon.json REST spec to build & host custom sources", style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var urlDraft by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = tokens.dialogBg,
            title = { Text("Add Addon or Repository", color = tokens.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Paste a registry.json URL, custom addon.json manifest, .sflx package URL, or a GitHub repo link.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                    OutlinedTextField(
                        value = urlDraft,
                        onValueChange = { urlDraft = it },
                        placeholder = { Text("https://raw.githubusercontent.com/.../registry.json") },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(
                        onClick = { urlDraft = AddonTemplate.SPOTIFLAC_REGISTRY_URL }
                    ) {
                        Text("Use SpotiFLAC-Extension registry", color = tokens.accent)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddSourceUrl(urlDraft)
                        showAddDialog = false
                    },
                    enabled = urlDraft.isNotBlank() && !isBusy
                ) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeveloperGuide) {
        AlertDialog(
            onDismissRequest = { showDeveloperGuide = false },
            containerColor = tokens.dialogBg,
            title = { Text("Build Your Own Addon", color = tokens.textPrimary) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Host an addon.json file (e.g. on GitHub) pointing to your REST endpoints:\n" +
                            "• search: returns { tracks: [], albums: [] }\n" +
                            "• album: returns { tracks: [], formats: [] }\n" +
                            "• formats (optional): returns per-track formats[]\n" +
                            "• resolve: returns { url, ext, mimeType, headers? }",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(tokens.surfaceElevated)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = AddonTemplate.CUSTOM_ADDON_JSON,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            lineHeight = 14.sp,
                            color = tokens.textPrimary
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    clipboard.setText(AnnotatedString(AddonTemplate.CUSTOM_ADDON_JSON))
                    showDeveloperGuide = false
                }) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy JSON")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeveloperGuide = false }) { Text("Close") }
            }
        )
    }

    configuringAddon?.let { addon ->
        AddonConfigDialog(
            addon = addon,
            isBusy = isBusy,
            onSave = { values, bridge -> onSaveAddonConfig(addon.id, values, bridge) },
            onRunAction = { action, values, bridge -> onRunAddonAction(addon, action, values, bridge) },
            onUninstall = { onUninstallAddon(addon.id) },
            onDismiss = { configuringAddon = null }
        )
    }
}

@Composable
private fun InstalledAddonCard(
    addon: InstalledAddon,
    onToggleEnabled: (Boolean) -> Unit,
    onConfigure: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .obsidianGlass(RoundedCornerShape(18.dp), tintColor = tokens.surfaceElevated, alpha = if (tokens.isDark) 0.72f else 0.92f, borderAlpha = 0.14f)
            .clickable(onClick = onConfigure)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AddonIconBox(localPath = addon.localIconPath, remoteUrl = addon.iconUrl, modifier = Modifier.size(44.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(addon.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = addon.runtimeBadge,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (addon.isRunnable) tokens.accent else tokens.textMuted,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (addon.isRunnable) tokens.accent.copy(alpha = 0.16f) else tokens.surfaceHighest)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
            Text(
                text = "v${addon.version} • ${addon.qualityOptions.size} formats" +
                    if (!addon.isRunnable) " • Setup needed" else "",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textMuted,
                maxLines = 1
            )
        }
        IconButton(onClick = onConfigure, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Rounded.Settings, contentDescription = "Configure", tint = tokens.textSecondary, modifier = Modifier.size(18.dp))
        }
        Switch(checked = addon.enabled, onCheckedChange = onToggleEnabled)
    }
}

@Composable
private fun AddonIconBox(
    localPath: String?,
    remoteUrl: String?,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    val model: Any? = when {
        !localPath.isNullOrBlank() && File(localPath).exists() -> File(localPath)
        !remoteUrl.isNullOrBlank() -> remoteUrl
        else -> null
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(tokens.iconCircleBg),
        contentAlignment = Alignment.Center
    ) {
        if (model != null) {
            AsyncImage(model = model, contentDescription = null, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Rounded.Extension, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(20.dp))
        }
    }
}
