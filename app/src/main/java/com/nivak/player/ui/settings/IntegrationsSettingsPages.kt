package com.nivak.player.ui.settings

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JsResult
import android.webkit.WebChromeClient
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SmartButton
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nivak.player.data.discord.DiscordActivityType
import com.nivak.player.data.discord.DiscordConstants
import com.nivak.player.data.discord.DiscordOnlineStatus
import com.nivak.player.data.discord.DiscordSuperProperties
import com.nivak.player.data.discord.discordAudioQualityLine
import com.nivak.player.data.scrobbling.LastFmClient
import com.nivak.player.domain.model.AppSettings
import com.nivak.player.domain.model.AudioPipelineTelemetry
import com.nivak.player.domain.model.Song
import com.nivak.player.ui.components.AlbumArt
import com.nivak.player.ui.theme.NivakSwitch
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.util.FormatUtils
import java.net.URI
import kotlin.math.roundToInt

@Immutable
data class IntegrationsUiState(
    val hasDiscordToken: Boolean = false,
    val discordVerifying: Boolean = false,
    val discordError: String? = null,
    val lastfmHasSession: Boolean = false,
    val lastfmHasApiCreds: Boolean = false,
    val lastfmIsBuildCreds: Boolean = false,
    val lastfmAwaitingApproval: Boolean = false,
    val lastfmAuthUrl: String? = null,
    val lastfmError: String? = null,
    val pendingScrobbleCount: Int = 0,
    val previewSong: Song? = null,
    val previewPositionMs: Long = 0L,
    val previewDurationMs: Long = 0L,
    val previewTelemetry: AudioPipelineTelemetry? = null
)

@Immutable
data class IntegrationsActions(
    val onSetDiscordRpcEnabled: (Boolean) -> Unit = {},
    val onVerifyDiscordToken: (String, onSuccess: () -> Unit) -> Unit = { _, _ -> },
    val onClearDiscordError: () -> Unit = {},
    val onDisconnectDiscord: () -> Unit = {},
    val onSetDiscordUseDetails: (Boolean) -> Unit = {},
    val onSetDiscordShowAudioQuality: (Boolean) -> Unit = {},
    val onSetDiscordAdvancedMode: (Boolean) -> Unit = {},
    val onSetDiscordStatus: (String) -> Unit = {},
    val onSetDiscordActivityType: (Int) -> Unit = {},
    val onSetDiscordActivityName: (String) -> Unit = {},
    val onSetDiscordButton1Text: (String) -> Unit = {},
    val onSetDiscordButton1Visible: (Boolean) -> Unit = {},
    val onSetDiscordButton2Text: (String) -> Unit = {},
    val onSetDiscordButton2Visible: (Boolean) -> Unit = {},
    val onStartLastfmBrowserAuth: () -> Unit = {},
    val onCancelLastfmAuth: () -> Unit = {},
    val onSaveLastfmApiCredentials: (apiKey: String, apiSecret: String, endpoint: String) -> Unit = { _, _, _ -> },
    val onSetLastfmEnabled: (Boolean) -> Unit = {},
    val onSetLastfmScrobbleEnabled: (Boolean) -> Unit = {},
    val onSetLastfmNowPlayingEnabled: (Boolean) -> Unit = {},
    val onSetLastfmPrimaryArtistOnly: (Boolean) -> Unit = {},
    val onSetScrobbleMinDurationSec: (Int) -> Unit = {},
    val onSetScrobbleDelayPercent: (Float) -> Unit = {},
    val onSetScrobbleDelaySeconds: (Int) -> Unit = {},
    val onFlushPendingScrobbles: () -> Unit = {},
    val onDisconnectLastfm: () -> Unit = {}
)

internal val DiscordMarkIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "DiscordMark",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.White)) {
            moveTo(20.317f, 4.37f)
            arcTo(19.791f, 19.791f, 0f, false, false, 15.432f, 2.86f)
            arcToRelative(0.074f, 0.074f, 0f, false, false, -0.079f, 0.037f)
            curveToRelative(-0.211f, 0.375f, -0.444f, 0.864f, -0.608f, 1.25f)
            arcToRelative(18.27f, 18.27f, 0f, false, false, -5.487f, 0f)
            arcToRelative(12.64f, 12.64f, 0f, false, false, -0.617f, -1.25f)
            arcToRelative(0.077f, 0.077f, 0f, false, false, -0.079f, -0.037f)
            arcTo(19.736f, 19.736f, 0f, false, false, 3.677f, 4.37f)
            arcToRelative(0.07f, 0.07f, 0f, false, false, -0.032f, 0.027f)
            curveTo(0.533f, 9.046f, -0.32f, 13.58f, 0.099f, 18.057f)
            arcToRelative(0.082f, 0.082f, 0f, false, false, 0.031f, 0.057f)
            arcToRelative(19.9f, 19.9f, 0f, false, false, 5.993f, 3.03f)
            arcToRelative(0.078f, 0.078f, 0f, false, false, 0.084f, -0.028f)
            curveToRelative(0.462f, -0.63f, 0.874f, -1.295f, 1.226f, -1.994f)
            arcToRelative(0.076f, 0.076f, 0f, false, false, -0.041f, -0.106f)
            arcToRelative(13.107f, 13.107f, 0f, false, true, -1.872f, -0.892f)
            arcToRelative(0.077f, 0.077f, 0f, false, true, -0.008f, -0.128f)
            curveToRelative(0.126f, -0.094f, 0.252f, -0.192f, 0.372f, -0.292f)
            arcToRelative(0.074f, 0.074f, 0f, false, true, 0.077f, -0.01f)
            curveToRelative(3.928f, 1.793f, 8.18f, 1.793f, 12.062f, 0f)
            arcToRelative(0.074f, 0.074f, 0f, false, true, 0.078f, 0.01f)
            curveToRelative(0.12f, 0.1f, 0.246f, 0.198f, 0.373f, 0.292f)
            arcToRelative(0.077f, 0.077f, 0f, false, true, -0.006f, 0.127f)
            arcToRelative(12.299f, 12.299f, 0f, false, true, -1.873f, 0.892f)
            arcToRelative(0.077f, 0.077f, 0f, false, false, -0.041f, 0.107f)
            curveToRelative(0.36f, 0.698f, 0.772f, 1.362f, 1.225f, 1.993f)
            arcToRelative(0.076f, 0.076f, 0f, false, false, 0.084f, 0.028f)
            arcToRelative(19.839f, 19.839f, 0f, false, false, 6.002f, -3.03f)
            arcToRelative(0.077f, 0.077f, 0f, false, false, 0.032f, -0.054f)
            curveToRelative(0.5f, -5.177f, -0.838f, -9.674f, -3.549f, -13.66f)
            arcToRelative(0.061f, 0.061f, 0f, false, false, -0.031f, -0.03f)
            close()
            moveTo(8.02f, 15.33f)
            curveToRelative(-1.183f, 0f, -2.157f, -1.085f, -2.157f, -2.419f)
            curveToRelative(0f, -1.333f, 0.956f, -2.419f, 2.157f, -2.419f)
            curveToRelative(1.21f, 0f, 2.176f, 1.096f, 2.157f, 2.42f)
            curveToRelative(0f, 1.333f, -0.956f, 2.418f, -2.157f, 2.418f)
            close()
            moveTo(15.995f, 15.33f)
            curveToRelative(-1.183f, 0f, -2.157f, -1.085f, -2.157f, -2.419f)
            curveToRelative(0f, -1.333f, 0.955f, -2.419f, 2.157f, -2.419f)
            curveToRelative(1.21f, 0f, 2.176f, 1.096f, 2.157f, 2.42f)
            curveToRelative(0f, 1.333f, -0.946f, 2.418f, -2.157f, 2.418f)
            close()
        }
    }.build()
}

@Composable
internal fun IntegrationsHubPage(
    settings: AppSettings,
    state: IntegrationsUiState,
    actions: IntegrationsActions,
    onOpenDiscord: () -> Unit,
    onOpenLastfm: () -> Unit,
    onBack: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            IntegrationsPageHeader(title = "Integrations", onBack = onBack)
        }
        item {
            IntegrationSectionLabel("RICH PRESENCE")
        }
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(tokens.surfaceElevated)
                    .border(0.75.dp, tokens.divider, RoundedCornerShape(18.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressableScale(pressedScale = 0.98f)
                        .clickable(onClick = onOpenDiscord)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(tokens.iconCircleBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = DiscordMarkIcon,
                            contentDescription = null,
                            tint = tokens.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Discord",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = when {
                                !state.hasDiscordToken -> "Tap to connect"
                                !settings.discordRpcEnabled -> "Connected • presence off"
                                settings.discordUsername.isNotBlank() -> "Sharing as @${settings.discordUsername}"
                                else -> "Sharing listens"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = tokens.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = "Show what you are playing on your Discord profile.",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textMuted,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
            )
        }
        item {
            IntegrationSectionLabel("SCROBBLING")
        }
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(tokens.surfaceElevated)
                    .border(0.75.dp, tokens.divider, RoundedCornerShape(18.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressableScale(pressedScale = 0.98f)
                        .clickable(onClick = onOpenLastfm)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(tokens.iconCircleBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = tokens.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Last.fm",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = if (state.lastfmHasSession && settings.lastfmUsername.isNotBlank()) {
                                "Signed in as ${settings.lastfmUsername}"
                            } else if (state.lastfmHasSession) {
                                "Connected"
                            } else {
                                "Tap to sign in"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    NivakSwitch(
                        checked = settings.lastfmEnabled,
                        onCheckedChange = { checked ->
                            if (checked && !state.lastfmHasSession) {
                                onOpenLastfm()
                            } else {
                                actions.onSetLastfmEnabled(checked)
                            }
                        },
                        activeColor = tokens.accent
                    )
                }
            }
            Text(
                text = "Scrobble your listens to Last.fm.",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textMuted,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
            )
        }
        item { Spacer(modifier = Modifier.height(140.dp)) }
    }
}

@Composable
internal fun LastFmSettingsPage(
    settings: AppSettings,
    state: IntegrationsUiState,
    actions: IntegrationsActions,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val tokens = NivakThemeTokens.colors
    var showApiKeyDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { IntegrationsPageHeader(title = "Last.fm", onBack = onBack) }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(tokens.surfaceElevated)
                    .border(0.75.dp, tokens.divider, RoundedCornerShape(18.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (state.lastfmHasSession) {
                                actions.onSetLastfmEnabled(!settings.lastfmEnabled)
                            } else if (state.lastfmHasApiCreds) {
                                actions.onStartLastfmBrowserAuth()
                            } else {
                                showApiKeyDialog = true
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(tokens.iconCircleBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.History, null, tint = tokens.textPrimary, modifier = Modifier.size(20.dp))
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (state.lastfmHasSession) {
                                settings.lastfmUsername.ifBlank { "Connected" }
                            } else {
                                "Not signed in"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = when {
                                state.lastfmHasSession -> "Tap switch to ${if (settings.lastfmEnabled) "pause" else "resume"} scrobbling"
                                else -> "Tap to sign in on last.fm in your browser"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textMuted
                        )
                    }
                    NivakSwitch(
                        checked = settings.lastfmEnabled,
                        onCheckedChange = { checked ->
                            if (checked && !state.lastfmHasSession) {
                                if (state.lastfmHasApiCreds) actions.onStartLastfmBrowserAuth()
                                else showApiKeyDialog = true
                            } else {
                                actions.onSetLastfmEnabled(checked)
                            }
                        },
                        activeColor = tokens.accent
                    )
                }
            }
        }

        // Always allow configuring scrobbling preferences; only require sign-in to publish
        if (true) {
            item { IntegrationSectionLabel("SCROBBLING") }
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(tokens.surfaceElevated)
                        .border(0.75.dp, tokens.divider, RoundedCornerShape(18.dp))
                ) {
                    IntegrationSwitchRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = "Scrobble tracks",
                        subtitle = "Log tracks after playing past the delay threshold",
                        checked = settings.lastfmScrobbleEnabled,
                        onCheckedChange = actions.onSetLastfmScrobbleEnabled
                    )
                    HorizontalDivider(color = tokens.divider)
                    IntegrationSwitchRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = "Primary artist only",
                        subtitle = "Strip featured artists separated by commas or &",
                        checked = settings.lastfmPrimaryArtistOnly,
                        onCheckedChange = actions.onSetLastfmPrimaryArtistOnly
                    )
                    HorizontalDivider(color = tokens.divider)
                    IntegrationSwitchRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = "Now playing",
                        subtitle = "Show live currently playing track on Last.fm",
                        checked = settings.lastfmNowPlayingEnabled,
                        onCheckedChange = actions.onSetLastfmNowPlayingEnabled
                    )
                }
            }

            item { IntegrationSectionLabel("SCROBBLE TIMING") }
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(tokens.surfaceElevated)
                        .border(0.75.dp, tokens.divider, RoundedCornerShape(18.dp))
                        .padding(vertical = 6.dp)
                ) {
                    IntegrationSliderRow(
                        title = "Min song duration",
                        subtitle = "Tracks shorter than this will not scrobble",
                        valueLabel = "${settings.scrobbleMinDurationSec}s",
                        sliderValue = settings.scrobbleMinDurationSec.toFloat(),
                        valueRange = 15f..120f,
                        steps = 20,
                        onValueChange = { actions.onSetScrobbleMinDurationSec(it.roundToInt()) }
                    )
                    HorizontalDivider(color = tokens.divider)
                    IntegrationSliderRow(
                        title = "Scrobble delay",
                        subtitle = "Percentage of track played before scrobbling",
                        valueLabel = "${(settings.scrobbleDelayPercent * 100f).roundToInt()}%",
                        sliderValue = settings.scrobbleDelayPercent,
                        valueRange = 0.1f..1.0f,
                        steps = 8,
                        onValueChange = actions.onSetScrobbleDelayPercent
                    )
                    HorizontalDivider(color = tokens.divider)
                    IntegrationSliderRow(
                        title = "Max delay",
                        subtitle = "Maximum seconds before a long track scrobbles",
                        valueLabel = "${settings.scrobbleDelaySeconds}s",
                        sliderValue = settings.scrobbleDelaySeconds.toFloat(),
                        valueRange = 30f..300f,
                        steps = 26,
                        onValueChange = { actions.onSetScrobbleDelaySeconds(it.roundToInt()) }
                    )
                }
            }

            if (state.pendingScrobbleCount > 0) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(tokens.surfaceElevated)
                            .border(0.75.dp, tokens.divider, RoundedCornerShape(16.dp))
                            .clickable(onClick = actions.onFlushPendingScrobbles)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Sync, null, tint = tokens.accent, modifier = Modifier.size(19.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${state.pendingScrobbleCount} offline scrobble${if (state.pendingScrobbleCount == 1) "" else "s"} queued",
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = "Tap to retry delivery now",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textMuted
                            )
                        }
                    }
                }
            }
        }

        if (state.lastfmHasSession) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(tokens.surfaceElevated)
                        .border(0.75.dp, tokens.divider, RoundedCornerShape(16.dp))
                        .clickable(onClick = actions.onDisconnectLastfm)
                        .padding(vertical = 15.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Sign out of Last.fm",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(140.dp)) }
    }

    if (state.lastfmAwaitingApproval || !state.lastfmError.isNullOrBlank()) {
        AlertDialog(
            onDismissRequest = actions.onCancelLastfmAuth,
            containerColor = tokens.dialogBg,
            title = { Text("Last.fm sign-in", color = tokens.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = state.lastfmError ?: "Approve Nivak in your browser, then return here. Waiting for Last.fm approval…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (state.lastfmError != null) MaterialTheme.colorScheme.error else tokens.textSecondary
                    )
                }
            },
            confirmButton = {
                val url = state.lastfmAuthUrl
                if (!url.isNullOrBlank()) {
                    TextButton(onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }) {
                        Text("Open Last.fm again", color = tokens.accent)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = actions.onCancelLastfmAuth) {
                    Text("Cancel", color = tokens.textSecondary)
                }
            }
        )
    }

    if (showApiKeyDialog) {
        var keyInput by remember { mutableStateOf("") }
        var secretInput by remember { mutableStateOf("") }
        var useLibre by remember { mutableStateOf(settings.lastfmEndpoint == LastFmClient.LIBREFM_API_ENDPOINT) }
        AlertDialog(
            onDismissRequest = { showApiKeyDialog = false },
            containerColor = tokens.dialogBg,
            title = { Text("Last.fm API credentials", color = tokens.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter your Last.fm API key & shared secret from last.fm/api/account/create. Keys stay encrypted on device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        label = { Text("API Key") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = secretInput,
                        onValueChange = { secretInput = it },
                        label = { Text("Shared Secret") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { useLibre = !useLibre }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Use Libre.fm instead of Last.fm", style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary, modifier = Modifier.weight(1f))
                        NivakSwitch(checked = useLibre, onCheckedChange = { useLibre = it }, activeColor = tokens.accent)
                    }
                    TextButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://www.last.fm/api/account/create"))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.Link, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Create Last.fm API key")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = keyInput.isNotBlank() && secretInput.isNotBlank(),
                    onClick = {
                        val endpoint = if (useLibre) LastFmClient.LIBREFM_API_ENDPOINT else LastFmClient.DEFAULT_API_ENDPOINT
                        actions.onSaveLastfmApiCredentials(keyInput, secretInput, endpoint)
                        showApiKeyDialog = false
                    }
                ) {
                    Text("Save", color = tokens.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showApiKeyDialog = false }) {
                    Text("Cancel", color = tokens.textSecondary)
                }
            }
        )
    }
}

@Composable
internal fun DiscordSettingsPage(
    settings: AppSettings,
    state: IntegrationsUiState,
    actions: IntegrationsActions,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val tokens = NivakThemeTokens.colors
    var showWebLogin by remember { mutableStateOf(false) }
    var showTokenDialog by remember { mutableStateOf(false) }
    var tokenInput by remember { mutableStateOf("") }
    var showStatusPicker by remember { mutableStateOf(false) }
    var showActivityPicker by remember { mutableStateOf(false) }
    var showNameEditor by remember { mutableStateOf(false) }
    var showButton1Editor by remember { mutableStateOf(false) }
    var showButton2Editor by remember { mutableStateOf(false) }

    val hasAccount = state.hasDiscordToken
    val activeStatus = DiscordOnlineStatus.fromWire(settings.discordStatus)
    val activeType = DiscordActivityType.fromWire(settings.discordActivityType)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { IntegrationsPageHeader(title = "Discord", onBack = onBack) }

        // 1. Account Card
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(tokens.surfaceElevated)
                    .border(0.75.dp, tokens.divider, RoundedCornerShape(18.dp))
                    .pressableScale(pressedScale = 0.98f)
                    .clickable {
                        actions.onClearDiscordError()
                        showWebLogin = true
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (hasAccount && settings.discordAvatarUrl.isNotBlank()) {
                    AlbumArt(
                        artworkUri = settings.discordAvatarUrl,
                        seed = settings.discordUsername.ifBlank { "Discord" },
                        shape = CircleShape,
                        modifier = Modifier.size(44.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (hasAccount) tokens.accent.copy(alpha = 0.22f) else tokens.iconCircleBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = DiscordMarkIcon,
                            contentDescription = null,
                            tint = if (hasAccount) tokens.accent else tokens.textSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (hasAccount) {
                            settings.discordDisplayName.ifBlank {
                                settings.discordUsername.ifBlank { "Connected" }
                            }
                        } else "Not connected",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            hasAccount && settings.discordUsername.isNotBlank() -> "@${settings.discordUsername}"
                            hasAccount -> "Connected with Discord"
                            else -> "Tap to sign in with Discord"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(Icons.Rounded.ChevronRight, null, tint = tokens.textMuted, modifier = Modifier.size(18.dp))
            }
        }

        // 2. Enter a token instead
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(tokens.surfaceElevated)
                    .border(0.75.dp, tokens.divider, RoundedCornerShape(18.dp))
                    .pressableScale(pressedScale = 0.98f)
                    .clickable {
                        actions.onClearDiscordError()
                        tokenInput = ""
                        showTokenDialog = true
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(tokens.iconCircleBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Key, null, tint = tokens.textPrimary, modifier = Modifier.size(17.dp))
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Enter a token instead",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "Use this if the login page does not load",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textMuted
                    )
                }
                Icon(Icons.Rounded.ChevronRight, null, tint = tokens.textMuted, modifier = Modifier.size(18.dp))
            }
            Text(
                text = "Signing in opens Discord's login page. Nothing is typed into Nivak.",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textMuted,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
            )
        }

        // 3. RICH PRESENCE toggles
        item { IntegrationSectionLabel("RICH PRESENCE") }
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(tokens.surfaceElevated)
                    .border(0.75.dp, tokens.divider, RoundedCornerShape(18.dp))
            ) {
                IntegrationSwitchRow(
                    icon = DiscordMarkIcon,
                    title = "Show what I am playing",
                    subtitle = if (hasAccount) "Display current track on your Discord profile" else "Connect an account first",
                    checked = settings.discordRpcEnabled && hasAccount,
                    enabled = hasAccount,
                    onCheckedChange = actions.onSetDiscordRpcEnabled
                )
                HorizontalDivider(color = tokens.divider)
                IntegrationSwitchRow(
                    icon = Icons.Rounded.Label,
                    title = "Lead with the song",
                    subtitle = "Puts the title on the bold line instead of the artist",
                    checked = settings.discordUseDetails,
                    onCheckedChange = actions.onSetDiscordUseDetails
                )
                HorizontalDivider(color = tokens.divider)
                IntegrationSwitchRow(
                    icon = Icons.Rounded.GraphicEq,
                    title = "Show audio quality",
                    subtitle = "Hi-Res, lossless and codec specs on the presence card",
                    checked = settings.discordShowAudioQuality,
                    onCheckedChange = actions.onSetDiscordShowAudioQuality
                )
                HorizontalDivider(color = tokens.divider)
                IntegrationSwitchRow(
                    icon = Icons.Rounded.Tune,
                    title = "Customize the card",
                    subtitle = "Status, wording and both buttons",
                    checked = settings.discordAdvancedMode,
                    onCheckedChange = actions.onSetDiscordAdvancedMode
                )
            }
            Text(
                text = "The card updates when the track, position or playback state changes. It clears when playback stops.",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textMuted,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
            )
        }

        // 4. Customize PRESENCE & BUTTONS (shown when Customize the card is ON)
        item {
            AnimatedVisibility(
                visible = settings.discordAdvancedMode,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    IntegrationSectionLabel("PRESENCE")
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(tokens.surfaceElevated)
                            .border(0.75.dp, tokens.divider, RoundedCornerShape(18.dp))
                    ) {
                        IntegrationValueRow(
                            icon = Icons.Rounded.RadioButtonChecked,
                            title = "Status",
                            value = activeStatus.label,
                            onClick = { showStatusPicker = true }
                        )
                        HorizontalDivider(color = tokens.divider)
                        IntegrationValueRow(
                            icon = Icons.Rounded.Tune,
                            title = "Activity",
                            value = activeType.label,
                            onClick = { showActivityPicker = true }
                        )
                        HorizontalDivider(color = tokens.divider)
                        IntegrationValueRow(
                            icon = Icons.Rounded.Label,
                            title = "Name",
                            subtitle = settings.discordActivityName.ifBlank { DiscordConstants.APP_NAME_FALLBACK },
                            value = "",
                            onClick = { showNameEditor = true }
                        )
                    }

                    IntegrationSectionLabel("BUTTONS")
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(tokens.surfaceElevated)
                            .border(0.75.dp, tokens.divider, RoundedCornerShape(18.dp))
                    ) {
                        IntegrationSwitchNavRow(
                            icon = Icons.Rounded.TouchApp,
                            title = "First button",
                            subtitle = settings.discordButton1Text.ifBlank { DiscordConstants.DEFAULT_BUTTON_1 },
                            checked = settings.discordButton1Visible,
                            onCheckedChange = actions.onSetDiscordButton1Visible,
                            onRowClick = { showButton1Editor = true }
                        )
                        HorizontalDivider(color = tokens.divider)
                        IntegrationSwitchNavRow(
                            icon = Icons.Rounded.TouchApp,
                            title = "Second button",
                            subtitle = settings.discordButton2Text.ifBlank { DiscordConstants.DEFAULT_BUTTON_2 },
                            checked = settings.discordButton2Visible,
                            onCheckedChange = actions.onSetDiscordButton2Visible,
                            onRowClick = { showButton2Editor = true }
                        )
                    }
                    Text(
                        text = "{song_name}, {artist_name} and {album_name} are replaced with the track. The first button opens the song on YouTube Music and the second opens this project.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textMuted,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }

        // 5. PREVIEW card (defaults to Best Friend - Arpit Bala, switches live to currently playing track)
        item {
            Spacer(modifier = Modifier.height(2.dp))
            IntegrationSectionLabel("PREVIEW")
            val activeSong = state.previewSong ?: DiscordConstants.previewDefaultSong()
            val posMs = if (state.previewSong != null) {
                state.previewPositionMs.coerceAtLeast(0L)
            } else DiscordConstants.PREVIEW_DEFAULT_POSITION_MS
            val durMs = if (state.previewSong != null) {
                state.previewDurationMs.takeIf { it > 0L } ?: activeSong.durationMs.coerceAtLeast(1L)
            } else DiscordConstants.PREVIEW_DEFAULT_DURATION_MS

            DiscordPresencePreviewCard(
                song = activeSong,
                positionMs = posMs,
                durationMs = durMs,
                telemetry = if (state.previewSong != null) state.previewTelemetry else null,
                settings = settings,
                onClickButton1 = {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(DiscordConstants.watchUrl(activeSong)))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                },
                onClickButton2 = {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(DiscordConstants.PROJECT_URL))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
            )
        }

        // 6. Disconnect button when connected
        if (hasAccount) {
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(tokens.surfaceElevated)
                        .border(0.75.dp, tokens.divider, RoundedCornerShape(16.dp))
                        .pressableScale(pressedScale = 0.98f)
                        .clickable {
                            clearDiscordWebSession()
                            actions.onDisconnectDiscord()
                        }
                        .padding(vertical = 15.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Disconnect",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textPrimary
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(140.dp)) }
    }

    // WebView login overlay
    if (showWebLogin) {
        DiscordWebLoginDialog(
            onTokenCaptured = { capturedToken ->
                showWebLogin = false
                actions.onVerifyDiscordToken(capturedToken) {}
            },
            onDismiss = { showWebLogin = false }
        )
    }

    // Manual token entry dialog
    if (showTokenDialog) {
        AlertDialog(
            onDismissRequest = { if (!state.discordVerifying) showTokenDialog = false },
            containerColor = tokens.dialogBg,
            title = { Text("Discord token", color = tokens.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = state.discordError ?: "Paste your Discord token if the web sign-in cannot load. Never share it with anyone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.discordError != null) MaterialTheme.colorScheme.error else tokens.textSecondary
                    )
                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        label = { Text("Token") },
                        singleLine = true,
                        enabled = !state.discordVerifying,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            if (tokenInput.isNotBlank() && !state.discordVerifying) {
                                actions.onVerifyDiscordToken(tokenInput) { showTokenDialog = false }
                            }
                        }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = tokenInput.isNotBlank() && !state.discordVerifying,
                    onClick = {
                        actions.onVerifyDiscordToken(tokenInput) { showTokenDialog = false }
                    }
                ) {
                    Text(if (state.discordVerifying) "Checking…" else "Save", color = tokens.accent)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !state.discordVerifying,
                    onClick = { showTokenDialog = false }
                ) {
                    Text("Cancel", color = tokens.textSecondary)
                }
            }
        )
    }

    if (showStatusPicker) {
        AlertDialog(
            onDismissRequest = { showStatusPicker = false },
            containerColor = tokens.dialogBg,
            title = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text("Status", color = tokens.textPrimary, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "What your account shows while presence is active.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DiscordOnlineStatus.entries.forEach { st ->
                        val selected = st == activeStatus
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) tokens.accent.copy(alpha = 0.14f) else Color.Transparent)
                                .clickable {
                                    actions.onSetDiscordStatus(st.wireValue)
                                    showStatusPicker = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(st.label, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                                Text(st.subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
                            }
                            if (selected) Icon(Icons.Rounded.Check, null, tint = tokens.accent, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showStatusPicker = false }) { Text("Cancel", color = tokens.textSecondary) }
            }
        )
    }

    if (showActivityPicker) {
        AlertDialog(
            onDismissRequest = { showActivityPicker = false },
            containerColor = tokens.dialogBg,
            title = { Text("Activity", color = tokens.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DiscordActivityType.entries.forEach { tp ->
                        val selected = tp == activeType
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) tokens.accent.copy(alpha = 0.14f) else Color.Transparent)
                                .clickable {
                                    actions.onSetDiscordActivityType(tp.wireValue)
                                    showActivityPicker = false
                                }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(tp.label, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary, modifier = Modifier.weight(1f))
                            if (selected) Icon(Icons.Rounded.Check, null, tint = tokens.accent, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showActivityPicker = false }) { Text("Cancel", color = tokens.textSecondary) }
            }
        )
    }

    if (showNameEditor) {
        var nameInput by remember { mutableStateOf(settings.discordActivityName) }
        AlertDialog(
            onDismissRequest = { showNameEditor = false },
            containerColor = tokens.dialogBg,
            title = { Text("Name", color = tokens.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "What follows the verb on the profile. Leave it empty to use Nivak.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        placeholder = { Text(DiscordConstants.APP_NAME_FALLBACK) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    actions.onSetDiscordActivityName(nameInput)
                    showNameEditor = false
                }) { Text("Save", color = tokens.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showNameEditor = false }) { Text("Cancel", color = tokens.textSecondary) }
            }
        )
    }

    if (showButton1Editor) {
        var btnText by remember { mutableStateOf(settings.discordButton1Text) }
        AlertDialog(
            onDismissRequest = { showButton1Editor = false },
            containerColor = tokens.dialogBg,
            title = { Text("First button", color = tokens.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Opens the song on YouTube Music. Supports {song_name}, {artist_name}, {album_name}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                    OutlinedTextField(
                        value = btnText,
                        onValueChange = { btnText = it },
                        placeholder = { Text(DiscordConstants.DEFAULT_BUTTON_1) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    actions.onSetDiscordButton1Text(btnText.ifBlank { DiscordConstants.DEFAULT_BUTTON_1 })
                    showButton1Editor = false
                }) { Text("Save", color = tokens.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showButton1Editor = false }) { Text("Cancel", color = tokens.textSecondary) }
            }
        )
    }

    if (showButton2Editor) {
        var btnText by remember { mutableStateOf(settings.discordButton2Text) }
        AlertDialog(
            onDismissRequest = { showButton2Editor = false },
            containerColor = tokens.dialogBg,
            title = { Text("Second button", color = tokens.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Links to Nivak on GitHub. Supports {song_name}, {artist_name}, {album_name}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                    OutlinedTextField(
                        value = btnText,
                        onValueChange = { btnText = it },
                        placeholder = { Text(DiscordConstants.DEFAULT_BUTTON_2) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    actions.onSetDiscordButton2Text(btnText.ifBlank { DiscordConstants.DEFAULT_BUTTON_2 })
                    showButton2Editor = false
                }) { Text("Save", color = tokens.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showButton2Editor = false }) { Text("Cancel", color = tokens.textSecondary) }
            }
        )
    }
}

@Composable
private fun DiscordPresencePreviewCard(
    song: Song,
    positionMs: Long,
    durationMs: Long,
    telemetry: AudioPipelineTelemetry?,
    settings: AppSettings,
    onClickButton1: () -> Unit,
    onClickButton2: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val actType = if (settings.discordAdvancedMode) {
        DiscordActivityType.fromWire(settings.discordActivityType)
    } else DiscordActivityType.LISTENING
    val actName = if (settings.discordAdvancedMode) {
        settings.discordActivityName.trim().ifBlank { DiscordConstants.APP_NAME_FALLBACK }
    } else {
        DiscordConstants.DEFAULT_ACTIVITY_NAME
    }
    val status = if (settings.discordAdvancedMode) {
        DiscordOnlineStatus.fromWire(settings.discordStatus)
    } else DiscordOnlineStatus.ONLINE
    val statusDotColor = when (status) {
        DiscordOnlineStatus.ONLINE -> Color(0xFF23A55A)
        DiscordOnlineStatus.IDLE -> Color(0xFFF0B232)
        DiscordOnlineStatus.DND -> Color(0xFFF23F43)
    }

    val headerLine = "${actType.previewPrefix} ${actName.uppercase()}"
    val boldLine = if (settings.discordUseDetails) song.title else song.artist.ifBlank { "Unknown Artist" }
    val subLine = if (settings.discordUseDetails) song.artist.ifBlank { "Unknown Artist" } else song.title
    val qualityLine = if (settings.discordShowAudioQuality) {
        discordAudioQualityLine(song, telemetry)
    } else null

    val safeDur = durationMs.coerceAtLeast(1L)
    val clampedPos = positionMs.coerceIn(0L, safeDur)
    val progressFrac = (clampedPos.toFloat() / safeDur.toFloat()).coerceIn(0.03f, 1f)

    val showBtn1 = !settings.discordAdvancedMode || settings.discordButton1Visible
    val showBtn2 = !settings.discordAdvancedMode || settings.discordButton2Visible
    val btn1Label = DiscordConstants.formatButtonLabel(settings.discordButton1Text, DiscordConstants.DEFAULT_BUTTON_1, song)
    val btn2Label = DiscordConstants.formatButtonLabel(settings.discordButton2Text, DiscordConstants.DEFAULT_BUTTON_2, song)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(tokens.surfaceElevated)
            .border(0.75.dp, tokens.divider, RoundedCornerShape(18.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = headerLine,
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.6.sp),
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(statusDotColor)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AlbumArt(
                artworkUri = song.artworkUri,
                seed = "${song.title}-${song.artist}",
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.size(72.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = boldLine,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!qualityLine.isNullOrBlank()) {
                    Text(
                        text = qualityLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(tokens.textMuted.copy(alpha = 0.25f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progressFrac)
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(tokens.textPrimary)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = FormatUtils.formatDuration(clampedPos),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted
                    )
                    Text(
                        text = FormatUtils.formatDuration(safeDur),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted
                    )
                }
            }
        }

        if (showBtn1) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(tokens.surfaceHighest)
                    .border(0.6.dp, tokens.divider, RoundedCornerShape(10.dp))
                    .clickable(onClick = onClickButton1)
                    .padding(vertical = 10.dp, horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = btn1Label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (showBtn2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(tokens.surfaceHighest)
                    .border(0.6.dp, tokens.divider, RoundedCornerShape(10.dp))
                    .clickable(onClick = onClickButton2)
                    .padding(vertical = 10.dp, horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = btn2Label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun DiscordWebLoginDialog(
    onTokenCaptured: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(tokens.background)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = tokens.textPrimary)
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Sign in with Discord",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary,
                    modifier = Modifier.weight(1f)
                )
            }

            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.userAgentString = DiscordSuperProperties.browserUserAgent(settings.userAgentString)

                        var captured = false
                        var attempts = 0

                        fun harvestToken() {
                            if (captured || attempts >= 12) return
                            attempts++
                            evaluateJavascript(DISCORD_TOKEN_SNIPPET, null)
                        }

                        webViewClient = object : WebViewClient() {
                            @Deprecated("Deprecated in Java")
                            override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
                                if (!isAllowedDiscordWebUrl(url)) return true
                                if (isDiscordSignedInUrl(url)) harvestToken()
                                return false
                            }

                            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                if (isAllowedDiscordWebUrl(url) && isDiscordSignedInUrl(url)) harvestToken()
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                canGoBack = view?.canGoBack() == true
                                if (isAllowedDiscordWebUrl(url) && isDiscordSignedInUrl(url)) harvestToken()
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onJsAlert(
                                view: WebView,
                                url: String,
                                message: String,
                                result: JsResult
                            ): Boolean {
                                result.confirm()
                                if (captured) return true
                                if (!isAllowedDiscordWebUrl(view.url)) {
                                    view.postDelayed({ harvestToken() }, 500L)
                                    return true
                                }
                                val tok = message.takeUnless { it.isBlank() || it == "null" || it == "undefined" }
                                if (tok == null || tok.count { it == '.' } != 2 || tok.length < 50) {
                                    view.postDelayed({ harvestToken() }, 500L)
                                    return true
                                }
                                captured = true
                                view.visibility = View.GONE
                                view.stopLoading()
                                view.loadUrl("about:blank")
                                onTokenCaptured(tok)
                                return true
                            }
                        }
                        webViewRef = this
                        loadUrl("https://discord.com/login")
                    }
                },
                onRelease = { it.destroy() }
            )
        }
        BackHandler(enabled = canGoBack) {
            webViewRef?.goBack()
        }
    }
}

private fun isAllowedDiscordWebUrl(url: String?): Boolean {
    val host = runCatching { URI(url ?: return false).host?.lowercase() }.getOrNull() ?: return false
    return host == "discord.com" || host.endsWith(".discord.com") ||
        host == "discordapp.com" || host.endsWith(".discordapp.com")
}

private fun isDiscordSignedInUrl(url: String?): Boolean =
    url != null &&
        url.startsWith("https://discord.com/") &&
        !url.contains("/login") &&
        !url.contains("/register")

private fun clearDiscordWebSession() {
    val cookies = runCatching { CookieManager.getInstance() }.getOrNull()
    if (cookies != null) {
        listOf("https://discord.com", "https://discordapp.com").forEach { origin ->
            val names = cookies.getCookie(origin)?.split(";")
                ?.map { it.substringBefore("=").trim() }
                ?.filter { it.isNotEmpty() }
                .orEmpty()
            for (name in names) {
                val expired = "$name=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/"
                cookies.setCookie(origin, expired)
                cookies.setCookie(origin, "$expired; Domain=.discord.com")
                cookies.setCookie(origin, "$expired; Domain=.discordapp.com")
            }
        }
        runCatching { cookies.flush() }
    }
    runCatching {
        val storage = WebStorage.getInstance()
        storage.deleteOrigin("https://discord.com")
        storage.deleteOrigin("https://discordapp.com")
    }
}

private const val DISCORD_TOKEN_SNIPPET = """
    (function () {
      try {
        var frame = document.createElement('iframe');
        document.body.appendChild(frame);
        var token = frame.contentWindow.localStorage.token;
        document.body.removeChild(frame);
        alert(token ? token.slice(1, -1) : '');
      } catch (e) {
        alert('');
      }
    })()
"""

@Composable
private fun IntegrationsPageHeader(title: String, onBack: () -> Unit) {
    val tokens = NivakThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 10.dp),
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
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = tokens.textPrimary
        )
    }
}

@Composable
private fun IntegrationSectionLabel(title: String) {
    val tokens = NivakThemeTokens.colors
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
        fontWeight = FontWeight.Bold,
        color = tokens.textMuted,
        modifier = Modifier.padding(start = 4.dp, top = 6.dp)
    )
}

@Composable
private fun IntegrationSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    val tokens = NivakThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.48f)
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = tokens.textSecondary, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium, color = tokens.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
        }
        Spacer(modifier = Modifier.width(10.dp))
        NivakSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            activeColor = tokens.accent
        )
    }
}

@Composable
private fun IntegrationValueRow(
    icon: ImageVector,
    title: String,
    value: String,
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
        Icon(icon, null, tint = tokens.textSecondary, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium, color = tokens.textPrimary)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
            }
        }
        if (value.isNotBlank()) {
            Text(value, style = MaterialTheme.typography.bodyMedium, color = tokens.textMuted)
            Spacer(modifier = Modifier.width(4.dp))
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = tokens.textMuted, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun IntegrationSwitchNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onRowClick: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onRowClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = tokens.textSecondary, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium, color = tokens.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(modifier = Modifier.width(10.dp))
        NivakSwitch(checked = checked, onCheckedChange = onCheckedChange, activeColor = tokens.accent)
    }
}

@Composable
private fun IntegrationSliderRow(
    title: String,
    subtitle: String,
    valueLabel: String,
    sliderValue: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit
) {
    val tokens = NivakThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium, color = tokens.textPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = tokens.accent
            )
        }
        Slider(
            value = sliderValue.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = tokens.accent,
                activeTrackColor = tokens.accent,
                inactiveTrackColor = tokens.textMuted.copy(alpha = 0.25f)
            )
        )
    }
}
