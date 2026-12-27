package com.nivak.player.ui.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivak.player.data.spotify.ImportLanguagePreference
import com.nivak.player.data.spotify.SpotifyPlaylistImporter
import com.nivak.player.data.spotify.SpotifyTrackItem
import com.nivak.player.data.spotify.YtPlaylistPrivacy
import com.nivak.player.data.ytmusic.YtMusicItem
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.components.GlassOverlayCard
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.obsidianGlass
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.util.FormatUtils

data class UnmatchedTrackCandidates(
    val track: SpotifyTrackItem,
    val candidates: List<YtMusicItem> = emptyList()
)

enum class SpotifyImportPhase {
    IDLE,
    FETCHING_PLAYLIST,
    MATCHING_TRACKS,
    SAVING_PLAYLIST,
    COMPLETED,
    ERROR
}

data class SpotifyImportUiState(
    val phase: SpotifyImportPhase = SpotifyImportPhase.IDLE,
    val playlistTitle: String = "",
    val totalTracks: Int = 0,
    val processedTracks: Int = 0,
    val matchedCount: Int = 0,
    val savedToYtMusic: Boolean = false,
    val savedLocalPlaylistId: Long? = null,
    val savedYtBrowseId: String? = null,
    val selectedPrivacy: YtPlaylistPrivacy = YtPlaylistPrivacy.PRIVATE,
    val unmatchedTracks: List<SpotifyTrackItem> = emptyList(),
    val unmatchedWithCandidates: List<UnmatchedTrackCandidates> = emptyList(),
    val errorMessage: String? = null
) {
    val isRunning: Boolean
        get() = phase == SpotifyImportPhase.FETCHING_PLAYLIST ||
            phase == SpotifyImportPhase.MATCHING_TRACKS ||
            phase == SpotifyImportPhase.SAVING_PLAYLIST
}

@Composable
fun SpotifyLogoMark(
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.5f
        val cy = h * 0.5f
        val radius = minOf(w, h) * 0.48f

        drawCircle(
            color = Color(0xFF1DB954),
            radius = radius,
            center = Offset(cx, cy)
        )

        val arcColor = Color(0xFF0B0E11)
        fun drawWaveArc(yRatio: Float, spanRatio: Float, curveDip: Float, strokeDp: Float) {
            val path = Path().apply {
                val left = cx - radius * spanRatio
                val right = cx + radius * spanRatio
                val y = cy + radius * yRatio
                moveTo(left, y + radius * curveDip)
                quadraticBezierTo(cx, y - radius * curveDip * 1.4f, right, y + radius * (curveDip * 1.5f))
            }
            drawPath(
                path = path,
                color = arcColor,
                style = Stroke(width = strokeDp.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        val scale = size.value / 44f
        drawWaveArc(-0.22f, 0.56f, 0.08f, 3.3f * scale)
        drawWaveArc(0.02f, 0.48f, 0.07f, 2.8f * scale)
        drawWaveArc(0.24f, 0.39f, 0.06f, 2.4f * scale)
    }
}

@Composable
fun ImportSpotifySquareCard(
    onAnchorRecorded: (Offset) -> Unit = {},
    onClick: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    Column(
        modifier = Modifier
            .width(134.dp)
            .onGloballyPositioned { onAnchorRecorded(it.boundsInRoot().center) }
            .pressableScale(pressedScale = 0.94f)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(134.dp)
                .obsidianGlass(
                    shape = RoundedCornerShape(20.dp),
                    tintColor = tokens.surfaceElevated,
                    alpha = if (tokens.isDark) 0.78f else 0.90f,
                    borderAlpha = if (tokens.isDark) 0.16f else 0.10f
                )
                .background(
                    Brush.radialGradient(
                        listOf(Color(0xFF1DB954).copy(alpha = 0.18f), Color.Transparent)
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            SpotifyLogoMark(size = 48.dp)
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text("Import Spotify", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = tokens.textPrimary, maxLines = 1)
        Text("From a playlist link", style = MaterialTheme.typography.bodySmall, color = tokens.textMuted, maxLines = 1)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImportSpotifyDialog(
    ytSignedIn: Boolean,
    importState: SpotifyImportUiState,
    anchorInRoot: Offset? = null,
    onStartImport: (
        link: String,
        languagePref: ImportLanguagePreference,
        manualLanguage: String,
        privacy: YtPlaylistPrivacy
    ) -> Unit,
    onChooseUnmatchedCandidate: (SpotifyTrackItem, YtMusicItem) -> Unit = { _, _ -> },
    onCancelImport: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    var linkInput by remember { mutableStateOf("") }
    var selectedLanguage by remember { mutableStateOf(ImportLanguagePreference.NO_PREFERENCE) }
    var manualLanguage by remember { mutableStateOf("") }
    var selectedPrivacy by remember { mutableStateOf(YtPlaylistPrivacy.PRIVATE) }

    val trimmedLink = linkInput.trim()
    val isLinkValid = SpotifyPlaylistImporter.isValidPlaylistInput(trimmedLink)
    val showLinkValidationHint = trimmedLink.isNotEmpty() && !isLinkValid
    val canImport = isLinkValid && !importState.isRunning &&
        (selectedLanguage != ImportLanguagePreference.MANUAL || manualLanguage.isNotBlank())

    GlassOverlayCard(
        title = "Import Spotify",
        subtitle = if (ytSignedIn) "Creates a YouTube Music playlist" else "Saves to your Nivak Library",
        centeredHeader = true,
        showCloseButton = false,
        maxHeight = 620.dp,
        anchorInRoot = anchorInRoot,
        onDismiss = {
            if (importState.isRunning) {
                onCancelImport()
            }
            onDismiss()
        }
    ) { dismissAnimated ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (importState.phase) {
                SpotifyImportPhase.IDLE,
                SpotifyImportPhase.ERROR -> {
                    if (importState.phase == SpotifyImportPhase.ERROR && !importState.errorMessage.isNullOrBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFFFF5252).copy(alpha = 0.14f))
                                .border(0.75.dp, Color(0xFFFF5252).copy(alpha = 0.40f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = Color(0xFFFF6B6B), modifier = Modifier.size(18.dp))
                            Text(
                                text = importState.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (tokens.isDark) Color(0xFFFFD6D6) else Color(0xFF991B1B),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = linkInput,
                        onValueChange = { linkInput = it },
                        label = { Text("Spotify playlist link") },
                        placeholder = { Text("https://open.spotify.com/playlist/...") },
                        leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = if (linkInput.isNotEmpty()) {
                            {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .clickable { linkInput = "" },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear link", modifier = Modifier.size(16.dp))
                                }
                            }
                        } else null,
                        singleLine = true,
                        isError = showLinkValidationHint,
                        supportingText = if (showLinkValidationHint) {
                            { Text("Enter a valid public Spotify playlist URL or URI") }
                        } else null,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF1DB954),
                            unfocusedBorderColor = tokens.divider,
                            focusedLabelColor = Color(0xFF1DB954)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Preferred Language",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ImportLanguagePreference.entries.forEach { lang ->
                                val selected = selectedLanguage == lang
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (selected) Color(0xFF1DB954).copy(alpha = 0.22f) else tokens.surfaceElevated)
                                        .border(
                                            width = 0.85.dp,
                                            color = if (selected) Color(0xFF1DB954) else tokens.divider,
                                            shape = RoundedCornerShape(999.dp)
                                        )
                                        .pressableScale(0.95f)
                                        .clickable { selectedLanguage = lang }
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = lang.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) Color(0xFF1DB954) else tokens.textSecondary
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(visible = selectedLanguage == ImportLanguagePreference.MANUAL) {
                            OutlinedTextField(
                                value = manualLanguage,
                                onValueChange = { manualLanguage = it },
                                label = { Text("Enter language") },
                                placeholder = { Text("e.g. Punjabi, Marathi, Korean") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color(0xFF1DB954),
                                    unfocusedBorderColor = tokens.divider
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp)
                            )
                        }
                    }

                    if (ytSignedIn) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "YouTube Music Visibility",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.textPrimary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                YtPlaylistPrivacy.entries.forEach { vis ->
                                    val selected = selectedPrivacy == vis
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (selected) tokens.selectedRowBg else tokens.surfaceElevated)
                                            .border(
                                                width = 0.85.dp,
                                                color = if (selected) tokens.accent else tokens.divider,
                                                shape = RoundedCornerShape(14.dp)
                                            )
                                            .pressableScale(0.95f)
                                            .clickable { selectedPrivacy = vis }
                                            .padding(vertical = 9.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = vis.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) tokens.textPrimary else tokens.textMuted
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { dismissAnimated() }) {
                            Text("Cancel", color = tokens.textSecondary)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            enabled = canImport,
                            onClick = {
                                onStartImport(trimmedLink, selectedLanguage, manualLanguage, selectedPrivacy)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF1DB954),
                                contentColor = Color(0xFF0A0D0B),
                                disabledContainerColor = Color(0xFF1DB954).copy(alpha = 0.30f),
                                disabledContentColor = tokens.textMuted
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Import", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                SpotifyImportPhase.FETCHING_PLAYLIST,
                SpotifyImportPhase.MATCHING_TRACKS,
                SpotifyImportPhase.SAVING_PLAYLIST -> {
                    val statusHeadline = when (importState.phase) {
                        SpotifyImportPhase.FETCHING_PLAYLIST -> "Loading public Spotify playlist…"
                        SpotifyImportPhase.MATCHING_TRACKS ->
                            "Matching songs on YouTube Music (${importState.processedTracks}/${importState.totalTracks})…"
                        SpotifyImportPhase.SAVING_PLAYLIST ->
                            if (ytSignedIn) "Saving playlist to YouTube Music…" else "Saving playlist to Nivak…"
                        else -> ""
                    }
                    if (importState.playlistTitle.isNotBlank()) {
                        Text(
                            text = importState.playlistTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = statusHeadline,
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                    if (importState.phase == SpotifyImportPhase.MATCHING_TRACKS && importState.totalTracks > 0) {
                        val frac = (importState.processedTracks.toFloat() / importState.totalTracks.toFloat()).coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { frac },
                            color = Color(0xFF1DB954),
                            trackColor = tokens.divider,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                        )
                        Text(
                            text = "${importState.matchedCount} matched so far",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textMuted
                        )
                    } else {
                        LinearProgressIndicator(
                            color = Color(0xFF1DB954),
                            trackColor = tokens.divider,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = {
                            onCancelImport()
                            dismissAnimated()
                        }) {
                            Text("Cancel", color = Color(0xFFFF6B6B), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                SpotifyImportPhase.COMPLETED -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF1DB954), modifier = Modifier.size(26.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = importState.playlistTitle.ifBlank { "Playlist Imported" },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val dest = if (importState.savedToYtMusic) {
                                "Saved to YouTube Music (${importState.selectedPrivacy.label})"
                            } else {
                                "Saved to Nivak Library"
                            }
                            Text(
                                text = "Imported ${importState.matchedCount} of ${importState.totalTracks} tracks • $dest",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        }
                    }

                    val reviewItems = if (importState.unmatchedWithCandidates.isNotEmpty()) {
                        importState.unmatchedWithCandidates
                    } else {
                        importState.unmatchedTracks.map { UnmatchedTrackCandidates(it, emptyList()) }
                    }

                    if (reviewItems.isNotEmpty()) {
                        Text(
                            text = "Unmatched songs (${reviewItems.size}) — choose match to add",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(tokens.surfaceElevated)
                                .border(0.75.dp, tokens.divider, RoundedCornerShape(16.dp))
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            reviewItems.forEach { item ->
                                val t = item.track
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${t.title} — ${t.artistSummary}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (item.candidates.isEmpty()) {
                                        Text(
                                            text = "No confident YouTube Music match found",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.textMuted
                                        )
                                    } else {
                                        item.candidates.take(3).forEach { cand ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(tokens.dialogBg)
                                                    .pressableScale(0.98f)
                                                    .clickable { onChooseUnmatchedCandidate(t, cand) }
                                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                AlbumArt(
                                                    artworkUri = cand.artworkUrl,
                                                    seed = "${cand.title}-${cand.artist}",
                                                    shape = RoundedCornerShape(8.dp),
                                                    maxSizePx = 128,
                                                    modifier = Modifier.size(36.dp)
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = cand.title,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = tokens.textPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = buildString {
                                                            append(cand.artist)
                                                            if (cand.durationSec > 0) {
                                                                append(" • ${FormatUtils.formatDuration(cand.durationSec * 1000L)}")
                                                            }
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = tokens.textMuted,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Text(
                                                    text = "Use",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF1DB954)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Button(
                            onClick = { dismissAnimated() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF1DB954),
                                contentColor = Color(0xFF0A0D0B)
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Done", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
