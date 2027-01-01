package com.nivak.player.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CropPortrait
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.nivak.player.data.canvas.SpotifyCanvasAuthUiState
import com.nivak.player.domain.model.AppSettings
import com.nivak.player.domain.model.LockScreenCanvasPriority
import com.nivak.player.domain.model.Song
import com.nivak.player.ui.lockscreen.LockScreenAccess
import com.nivak.player.ui.lockscreen.LockScreenEditorDialog
import com.nivak.player.ui.lockscreen.LockScreenPreviewCard
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.rememberNivakHaptics

@Composable
internal fun LockScreenSettingsPage(
    settings: AppSettings,
    currentSong: Song? = null,
    isPlaying: Boolean = false,
    spotifyCanvasAuth: SpotifyCanvasAuthUiState = SpotifyCanvasAuthUiState(),
    actions: SettingsPreferenceActions,
    onBack: () -> Unit,
) {
    val tokens = NivakThemeTokens.colors
    val context = LocalContext.current
    val haptics = rememberNivakHaptics()
    var lockAccess by remember { mutableStateOf(LockScreenAccess.granted(context)) }
    var enableOnReturn by rememberSaveable { mutableStateOf(false) }
    var showEditor by rememberSaveable { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        lockAccess = LockScreenAccess.granted(context)
        if (enableOnReturn) {
            enableOnReturn = false
            if (lockAccess) actions.onLockScreenPlayerChange(true)
        }
    }

    val setLockScreenPlayer: (Boolean) -> Unit = { on ->
        when {
            !on -> actions.onLockScreenPlayerChange(false)
            lockAccess -> actions.onLockScreenPlayerChange(true)
            else -> {
                enableOnReturn = true
                LockScreenAccess.openNextMissing(context)
            }
        }
    }

    PreferenceSubShell(title = "Lock Screen", onBack = onBack) {
        item {
            PreferenceCardGroup {
                PreferenceToggleRow(
                    icon = Icons.Rounded.Lock,
                    title = "Lock screen player",
                    subtitle = "Shows the song full screen over the lock screen while music plays. Swipe up to unlock",
                    checked = settings.lockScreenPlayer,
                    onCheckedChange = setLockScreenPlayer,
                )
                if (settings.lockScreenPlayer && !lockAccess) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { LockScreenAccess.openNextMissing(context) }
                            .padding(horizontal = 4.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Grant lock screen display permission",
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.accent,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Required for the player to open when the screen turns off",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textMuted,
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, null, tint = tokens.accent, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        item {
            val enabled = settings.lockScreenPlayer
            val spotifyAvailable = spotifyCanvasAuth.hasCookie
            val effectivePriority = if (spotifyAvailable) {
                settings.lockScreenCanvasPriority
            } else {
                LockScreenCanvasPriority.APPLE_MUSIC
            }

            PreferenceCardGroup {
                PreferenceToggleRow(
                    icon = Icons.Rounded.PauseCircleOutline,
                    title = "Show while paused",
                    subtitle = "Also appears when a song is paused, not only while music plays",
                    checked = settings.lockScreenWhenPaused,
                    enabled = enabled,
                    onCheckedChange = actions.onLockScreenWhenPausedChange,
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (enabled) 1f else 0.45f)
                        .padding(horizontal = 2.dp, vertical = 12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Schedule, null, tint = tokens.textSecondary, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Clock", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "A compact line beside the date, or the large clock above the artwork",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textMuted,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(tokens.surfaceHighest)
                            .border(0.75.dp, tokens.glassBorder, RoundedCornerShape(14.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf("Large" to true, "Compact" to false).forEach { (label, isLarge) ->
                            val selected = settings.lockScreenLargeClock == isLarge
                            val pillBg by animateColorAsState(
                                targetValue = if (selected) tokens.surfaceElevated else Color.Transparent,
                                animationSpec = tween(180),
                                label = "clock_seg_bg",
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(pillBg)
                                    .clickable(enabled = enabled) {
                                        haptics.tick()
                                        actions.onLockScreenLargeClockChange(isLarge)
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) tokens.textPrimary else tokens.textSecondary,
                                )
                            }
                        }
                    }
                }

                PreferenceToggleRow(
                    icon = Icons.Rounded.BrightnessHigh,
                    title = "Keep screen awake",
                    subtitle = "Stops the screen timing out while the player shows. Uses more battery",
                    checked = settings.lockScreenKeepAwake,
                    enabled = enabled,
                    onCheckedChange = actions.onLockScreenKeepAwakeChange,
                )
            }
        }

        item {
            val enabled = settings.lockScreenPlayer
            val spotifyAvailable = spotifyCanvasAuth.hasCookie
            val effectivePriority = if (spotifyAvailable) {
                settings.lockScreenCanvasPriority
            } else {
                LockScreenCanvasPriority.APPLE_MUSIC
            }

            PreferenceCardGroup {
                PreferenceToggleRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Animated canvas",
                    subtitle = "Plays Canvas and motion covers on the lock screen (off shows static art only)",
                    checked = settings.lockScreenAnimatedArtwork,
                    enabled = enabled,
                    onCheckedChange = actions.onLockScreenAnimatedArtworkChange,
                )

                if (settings.lockScreenAnimatedArtwork) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (enabled) 1f else 0.45f)
                            .padding(horizontal = 2.dp, vertical = 10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Tune, null, tint = tokens.textSecondary, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Canvas priority", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = if (!spotifyAvailable) {
                                        "Apple Music by default. Add Spotify sp_dc cookie in Appearance > Spotify Canvas to enable Spotify priority"
                                    } else {
                                        "Preferred animated canvas source on the lock screen (Spotify Canvas fills the screen)"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.textMuted,
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(tokens.surfaceHighest)
                                .border(0.75.dp, tokens.glassBorder, RoundedCornerShape(14.dp))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            LockScreenCanvasPriority.entries.forEach { option ->
                                val canSelect = enabled && (option != LockScreenCanvasPriority.SPOTIFY || spotifyAvailable)
                                val selected = effectivePriority == option
                                val pillBg by animateColorAsState(
                                    targetValue = if (selected) tokens.surfaceElevated else Color.Transparent,
                                    animationSpec = tween(180),
                                    label = "canvas_prio_bg",
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(pillBg)
                                        .alpha(if (canSelect) 1f else 0.42f)
                                        .clickable(enabled = canSelect) {
                                            haptics.tick()
                                            actions.onLockScreenCanvasPriorityChange(option)
                                        }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = option.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (selected) tokens.textPrimary else tokens.textSecondary,
                                    )
                                }
                            }
                        }
                    }
                }

                PreferenceToggleRow(
                    icon = Icons.Rounded.CropPortrait,
                    title = "Tall artwork",
                    subtitle = "Crops still covers to a tall 3:4 frame instead of a square",
                    checked = settings.lockScreenTallArtwork,
                    enabled = enabled,
                    onCheckedChange = actions.onLockScreenTallArtworkChange,
                )

                PreferenceToggleRow(
                    icon = Icons.Rounded.FlashlightOn,
                    title = "Flashlight and Nivak buttons",
                    subtitle = "The two round buttons under the player: the flashlight, and one that unlocks into the app",
                    checked = settings.lockScreenQuickActions,
                    enabled = enabled,
                    onCheckedChange = actions.onLockScreenQuickActionsChange,
                )
            }
        }

        item {
            Text(
                text = "The player stands over your phone's own lock screen rather than replacing it, so your PIN, pattern and fingerprint still guard the phone. Swipe up or press Back to reach it.",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textMuted,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        item {
            PreferenceGroupHeading(title = "Lock Screen Preview", showTopDivider = false, addTopSpacing = false)
            Spacer(Modifier.height(6.dp))
            LockScreenPreviewCard(
                currentSong = currentSong,
                isPlaying = isPlaying,
                settings = settings,
                spotifyHasCookie = spotifyCanvasAuth.hasCookie,
                onOpenEditor = { showEditor = true },
            )
            Spacer(Modifier.height(120.dp))
        }
    }

    if (showEditor) {
        LockScreenEditorDialog(
            currentSong = currentSong,
            isPlaying = isPlaying,
            settings = settings,
            spotifyHasCookie = spotifyCanvasAuth.hasCookie,
            actions = actions,
            onDismiss = { showEditor = false },
        )
    }
}
