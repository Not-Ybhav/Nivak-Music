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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivak.player.data.addons.AddonConnectionResult
import com.nivak.player.data.addons.BitChordAddon
import com.nivak.player.data.ytmusic.YtMusicItem
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.components.GlassOverlayCard
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.util.FormatUtils
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.IconButton
import androidx.compose.ui.text.style.TextOverflow

/**
 * Add or Edit a BitChord HTTP addon server with live **Test Connection** verification
 * and optional quality tier selector (when the addon advertises `settings[key=quality]`).
 */
@Composable
fun BitChordAddonEditorDialog(
    existingAddon: BitChordAddon? = null,
    isBusy: Boolean,
    isTesting: Boolean,
    testResult: AddonConnectionResult?,
    onTestConnection: (String) -> Unit,
    onSave: (url: String, customName: String, existingId: String?) -> Unit,
    onSelectQuality: (addonId: String, quality: String) -> Unit = { _, _ -> },
    onRemove: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    var urlDraft by remember(existingAddon?.id) { mutableStateOf(existingAddon?.baseUrl.orEmpty()) }
    var nameDraft by remember(existingAddon?.id) { mutableStateOf(existingAddon?.name.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.dialogBg,
        title = {
            Text(
                text = if (existingAddon == null) "Add Nivak Addon" else "Edit Addon",
                color = tokens.textPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Paste a Nivak addon URL, /manifest.json link, or addon share code. You can add as many addons as you like.",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )

                OutlinedTextField(
                    value = urlDraft,
                    onValueChange = { urlDraft = it },
                    label = { Text("Addon URL") },
                    placeholder = { Text("https://your-addon.example.com") },
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    label = { Text("Display Name (optional)") },
                    placeholder = { Text("Auto-detected from manifest") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Live Test Connection button
                OutlinedButton(
                    onClick = { onTestConnection(urlDraft) },
                    enabled = urlDraft.isNotBlank() && !isTesting && !isBusy,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = tokens.accent
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Testing connection…", color = tokens.textPrimary)
                    } else {
                        Icon(
                            Icons.Rounded.NetworkCheck,
                            contentDescription = null,
                            tint = tokens.accent,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Test Connection", color = tokens.textPrimary)
                    }
                }

                // Connection test result pill
                testResult?.let { res ->
                    val tint = when {
                        res.isOnline -> Color(0xFF34D399)
                        res.requiresAuth -> Color(0xFFFFB74D)
                        else -> Color(0xFFFF6B6B)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(tint.copy(alpha = 0.14f))
                            .border(0.75.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (res.isOnline) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            val title = res.manifest?.displayName?.takeIf { it.isNotBlank() }
                                ?: if (res.isOnline) "Server Online" else "Connection Failed"
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = tint
                            )
                            Text(
                                text = res.message,
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textSecondary
                            )
                        }
                    }
                }

                // Quality options selector (when editing an existing addon that advertises quality choices)
                if (existingAddon != null && existingAddon.qualityOptions.size > 1) {
                    HorizontalDivider(color = tokens.divider)
                    Text(
                        text = "Streaming & Download Quality",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textPrimary
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        existingAddon.qualityOptions.forEach { opt ->
                            val selected = (existingAddon.pickedQuality ?: existingAddon.qualityOptions.first().value) == opt.value
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) tokens.accent.copy(alpha = 0.16f) else tokens.surfaceElevated)
                                    .border(
                                        0.75.dp,
                                        if (selected) tokens.accent else tokens.divider,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable { onSelectQuality(existingAddon.id, opt.value) }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = opt.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected) tokens.accent else tokens.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                if (selected) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(tokens.accent)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(urlDraft, nameDraft, existingAddon?.id)
                    onDismiss()
                },
                enabled = urlDraft.isNotBlank() && !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.primaryButtonBg,
                    contentColor = tokens.primaryButtonFg
                )
            ) {
                Text(if (existingAddon == null) "Add Addon" else "Save")
            }
        },
        dismissButton = {
            Row {
                if (existingAddon != null && onRemove != null) {
                    TextButton(onClick = {
                        onRemove(existingAddon.id)
                        onDismiss()
                    }) { Text("Remove", color = Color(0xFFFF6B6B)) }
                }
                TextButton(onClick = onDismiss) { Text("Cancel", color = tokens.textSecondary) }
            }
        }
    )
}

/** Frosted-glass modal displaying tracks inside a tapped YouTube Music playlist, album, artist, or Liked Songs. */
@Composable
fun OnlineCollectionSheet(
    state: OnlineCollectionState,
    onPlayTrack: (YtMusicItem) -> Unit,
    onDownloadTrack: (YtMusicItem) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val fgPrimary = if (tokens.isDark) Color.White else Color(0xFF111318)
    val fgSecondary = if (tokens.isDark) Color.White.copy(alpha = 0.72f) else Color(0xFF4B5260)

    GlassOverlayCard(
        title = state.title,
        subtitle = state.subtitle,
        centeredHeader = false,
        showCloseButton = true,
        maxHeight = 560.dp,
        onDismiss = onDismiss
    ) { _ ->
        when {
            state.isLoading -> {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = tokens.accent)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Loading tracks…", color = fgSecondary)
                }
            }
            state.tracks.isEmpty() -> {
                Text(
                    text = "No playable tracks found.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = fgSecondary,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(state.tracks, key = { "col_${it.id}" }) { track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onPlayTrack(track) }
                                .padding(horizontal = 6.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AlbumArt(artworkUri = track.artworkUrl, seed = track.title, shape = RoundedCornerShape(8.dp), modifier = Modifier.size(44.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.title, style = MaterialTheme.typography.titleSmall, color = fgPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    buildString {
                                        append(track.artist)
                                        if (track.durationSec > 0) append(" • ${FormatUtils.formatDuration(track.durationSec * 1000L)}")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = fgSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onDownloadTrack(track) }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.Download, contentDescription = "Download", tint = fgSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
