package com.nivak.player.ui.addons

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nivak.player.data.addons.AddonFormatOption
import com.nivak.player.data.addons.AddonSearchTrack
import com.nivak.player.data.addons.AddonSourceType
import com.nivak.player.data.addons.InstalledAddon
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.components.GlassOverlayCard
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.util.FormatUtils

/**
 * SpotiFLAC-style frosted-glass format & quality selector displayed before downloading
 * a single track or an entire album from an addon.
 */
@Composable
fun AddonFormatPickerSheet(
    target: FormatPickerTarget,
    onSelectFormat: (AddonFormatOption) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val fgPrimary = if (tokens.isDark) Color.White else Color(0xFF111318)
    val fgSecondary = if (tokens.isDark) Color.White.copy(alpha = 0.72f) else Color(0xFF4B5260)

    GlassOverlayCard(
        title = if (target.albumDetails != null) "Download Album" else "Select Format",
        subtitle = target.addon.displayName,
        centeredHeader = false,
        showCloseButton = true,
        maxHeight = 520.dp,
        onDismiss = onDismiss
    ) { _ ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AlbumArt(
                artworkUri = target.artworkUrl,
                seed = target.title,
                shape = RoundedCornerShape(12.dp),
                iconSize = 24.dp,
                modifier = Modifier.size(54.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = target.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = fgPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = target.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = fgSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        HorizontalDivider(color = fgPrimary.copy(alpha = 0.12f), thickness = 0.75.dp)
        Spacer(modifier = Modifier.height(10.dp))

        if (target.isLoadingFormats) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 18.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = tokens.accent)
                Spacer(modifier = Modifier.width(10.dp))
                Text("Fetching available formats…", style = MaterialTheme.typography.bodyMedium, color = fgSecondary)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 320.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            target.formats.forEach { fmt ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (tokens.isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.05f))
                        .border(0.75.dp, fgPrimary.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                        .pressableScale(pressedScale = 0.96f)
                        .clickable { onSelectFormat(fmt) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (fmt.isLossless) tokens.accent.copy(alpha = 0.18f) else fgPrimary.copy(alpha = 0.08f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (fmt.isLossless) Icons.Rounded.HighQuality else Icons.Rounded.Download,
                            contentDescription = null,
                            tint = if (fmt.isLossless) tokens.accent else fgPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = fmt.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = fgPrimary
                            )
                            if (fmt.isLossless) {
                                Text(
                                    text = "LOSSLESS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.accent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(tokens.accent.copy(alpha = 0.16f))
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                        val sub = buildString {
                            if (fmt.detailBadge.isNotBlank()) append(fmt.detailBadge)
                            if (fmt.description.isNotBlank()) {
                                if (isNotEmpty()) append(" • ")
                                append(fmt.description)
                            }
                            if (fmt.estimatedSizeBytes > 0L) {
                                if (isNotEmpty()) append(" • ")
                                append("~${FormatUtils.formatFileSize(fmt.estimatedSizeBytes)}")
                            }
                        }
                        if (sub.isNotBlank()) {
                            Text(sub, style = MaterialTheme.typography.bodySmall, color = fgSecondary, maxLines = 2)
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(Icons.Rounded.Download, contentDescription = "Download", tint = fgPrimary, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/**
 * Online album details modal fetched from an addon, featuring a prominent Download Album button
 * plus per-track format picker selection.
 */
@Composable
fun AddonOnlineAlbumSheet(
    state: OnlineAlbumModalState,
    onDownloadWholeAlbum: () -> Unit,
    onSelectTrack: (AddonSearchTrack) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val fgPrimary = if (tokens.isDark) Color.White else Color(0xFF111318)
    val fgSecondary = if (tokens.isDark) Color.White.copy(alpha = 0.72f) else Color(0xFF4B5260)

    GlassOverlayCard(
        title = state.album.title,
        subtitle = buildString {
            append(state.album.artist)
            if (state.album.year > 0) append(" • ${state.album.year}")
            append(" • ${state.addon.displayName}")
        },
        centeredHeader = false,
        showCloseButton = true,
        maxHeight = 580.dp,
        onDismiss = onDismiss
    ) { _ ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AlbumArt(
                artworkUri = state.album.artworkUrl,
                seed = state.album.title,
                shape = RoundedCornerShape(14.dp),
                iconSize = 28.dp,
                modifier = Modifier.size(72.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Button(
                onClick = onDownloadWholeAlbum,
                enabled = !state.isLoading && !state.details?.tracks.isNullOrEmpty(),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.primaryButtonBg,
                    contentColor = tokens.primaryButtonFg
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .pressableScale(pressedScale = 0.94f)
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = state.details?.let { "Download Album (${it.tracks.size})" } ?: "Download Album",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        when {
            state.isLoading -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = tokens.accent)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Loading tracklist…", color = fgSecondary)
                }
            }
            !state.error.isNullOrBlank() -> {
                Text(
                    text = state.error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFFF6B6B),
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            }
            else -> {
                val tracks = state.details?.tracks.orEmpty()
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(tracks, key = { "${it.addonId}_${it.trackId}" }) { track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectTrack(track) }
                                .padding(horizontal = 8.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (track.trackNumber > 0) "${track.trackNumber}" else "•",
                                style = MaterialTheme.typography.labelMedium,
                                color = fgSecondary,
                                modifier = Modifier.width(24.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = fgPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val meta = buildString {
                                    append(track.artist)
                                    if (track.durationMs > 0L) append(" • ${FormatUtils.formatDuration(track.durationMs)}")
                                }
                                Text(meta, style = MaterialTheme.typography.bodySmall, color = fgSecondary, maxLines = 1)
                            }
                            Icon(Icons.Rounded.Download, contentDescription = "Choose format", tint = fgSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dynamic configuration dialog generated directly from an addon's `settings[]` manifest schema,
 * plus optional Companion Bridge URL for `.sflx` packages.
 */
@Composable
fun AddonConfigDialog(
    addon: InstalledAddon,
    isBusy: Boolean,
    onSave: (values: Map<String, String>, bridgeUrl: String) -> Unit,
    onRunAction: (action: String, values: Map<String, String>, bridgeUrl: String) -> Unit,
    onUninstall: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val draftValues = remember(addon.id) {
        mutableStateMapOf<String, String>().apply { putAll(addon.settingsValues) }
    }
    var bridgeUrl by remember(addon.id) { mutableStateOf(addon.bridgeUrl) }
    val secretVisible = remember { mutableStateMapOf<String, Boolean>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.dialogBg,
        title = {
            Column {
                Text(addon.displayName, color = tokens.textPrimary)
                Text(
                    "v${addon.version} • ${addon.runtimeBadge}",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textMuted
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (addon.description.isNotBlank()) {
                    Text(addon.description, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
                }

                if (addon.sourceType == AddonSourceType.SFLX_MANIFEST) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(tokens.surfaceElevated)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            "Optional Companion Bridge URL",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary
                        )
                        Text(
                            "Runs directly on your phone via the built-in QuickJS engine by default. Only enter a URL here if you want to route this addon through your own server instead.",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textMuted
                        )
                        OutlinedTextField(
                            value = bridgeUrl,
                            onValueChange = { bridgeUrl = it },
                            placeholder = { Text("http://192.168.1.50:8080") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                addon.settingsSchema.forEach { field ->
                    when (field.type.lowercase()) {
                        "boolean", "bool", "toggle" -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(field.label, style = MaterialTheme.typography.bodyMedium, color = tokens.textPrimary)
                                    if (field.description.isNotBlank()) {
                                        Text(field.description, style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
                                    }
                                }
                                Switch(
                                    checked = draftValues[field.key].equals("true", true),
                                    onCheckedChange = { draftValues[field.key] = it.toString() }
                                )
                            }
                        }
                        "button" -> {
                            OutlinedButton(
                                onClick = { onRunAction(field.action.ifBlank { field.key }, draftValues.toMap(), bridgeUrl) },
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(field.label, color = tokens.textPrimary)
                            }
                            if (field.description.isNotBlank()) {
                                Text(field.description, style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
                            }
                        }
                        else -> {
                            val showPlain = secretVisible[field.key] == true
                            OutlinedTextField(
                                value = draftValues[field.key].orEmpty(),
                                onValueChange = { draftValues[field.key] = it },
                                label = { Text(field.label + if (field.required) " *" else "") },
                                supportingText = field.description.takeIf { it.isNotBlank() }?.let { desc -> { Text(desc) } },
                                singleLine = true,
                                visualTransformation = if (field.secret && !showPlain) PasswordVisualTransformation() else VisualTransformation.None,
                                trailingIcon = if (field.secret) {
                                    {
                                        IconButton(onClick = { secretVisible[field.key] = !showPlain }) {
                                            Icon(
                                                if (showPlain) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = null
                                            )
                                        }
                                    }
                                } else null,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                if (addon.qualityOptions.isNotEmpty()) {
                    HorizontalDivider(color = tokens.divider)
                    Text("Advertised Formats", style = MaterialTheme.typography.labelMedium, color = tokens.textMuted)
                    addon.qualityOptions.forEach { q ->
                        Text(
                            "• ${q.label}" + (q.description.takeIf { it.isNotBlank() }?.let { " — $it" } ?: ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textSecondary
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(draftValues.toMap(), bridgeUrl)
                    onDismiss()
                }
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    onUninstall()
                    onDismiss()
                }) { Text("Uninstall", color = Color(0xFFFF6B6B)) }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    )
}
