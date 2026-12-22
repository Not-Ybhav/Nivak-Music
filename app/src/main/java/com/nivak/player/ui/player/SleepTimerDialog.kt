package com.nivak.player.ui.player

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivak.player.domain.model.SleepTimerState
import com.nivak.player.ui.components.GlassOverlayCard
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.ui.theme.rememberNivakHaptics
import com.nivak.player.util.FormatUtils

/**
 * Frosted-glass Sleep Timer overlay that pops bouncily out from the Sleep Timer button
 * and absorbs cleanly back into it when dismissed (matching Options & Queue menus).
 */
@Composable
fun SleepTimerDialog(
    state: SleepTimerState,
    anchorInRoot: Offset? = null,
    onDismiss: () -> Unit,
    onSelectMinutes: (Int) -> Unit,
    onSelectEndOfTrack: () -> Unit,
    onCancelTimer: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val haptics = rememberNivakHaptics()
    val presets = listOf(5, 10, 15, 30, 45, 60)
    var showCustom by remember { mutableStateOf(false) }
    var customMinutes by remember { mutableFloatStateOf(20f) }

    val fgPrimary = if (tokens.isDark) Color.White else Color(0xFF111318)
    val fgSecondary = if (tokens.isDark) Color.White.copy(alpha = 0.72f) else Color(0xFF4B5260)
    val chipFill = if (tokens.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f)
    val chipBorder = if (tokens.isDark) Color.White.copy(alpha = 0.20f) else Color.Black.copy(alpha = 0.10f)

    val subtitle = if (state.isActive) {
        if (state.isEndOfTrack) "Pausing at end of track"
        else "${FormatUtils.formatDuration(state.remainingMillis)} remaining"
    } else {
        "Gently fades out before pausing"
    }

    GlassOverlayCard(
        title = "Sleep Timer",
        subtitle = subtitle,
        centeredHeader = false,
        showCloseButton = true,
        maxHeight = 460.dp,
        anchorInRoot = anchorInRoot,
        onDismiss = onDismiss
    ) { dismissAnimated ->
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            presets.chunked(3).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    row.forEach { mins ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(chipFill)
                                .border(0.75.dp, chipBorder, RoundedCornerShape(14.dp))
                                .pressableScale(pressedScale = 0.92f)
                                .clickable {
                                    haptics.tick()
                                    onSelectMinutes(mins)
                                    dismissAnimated()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${mins} min",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = fgPrimary
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (state.isEndOfTrack) tokens.accent.copy(alpha = 0.28f) else chipFill)
                    .border(
                        0.75.dp,
                        if (state.isEndOfTrack) tokens.accent.copy(alpha = 0.50f) else chipBorder,
                        RoundedCornerShape(14.dp)
                    )
                    .pressableScale(pressedScale = 0.95f)
                    .clickable {
                        haptics.tick()
                        onSelectEndOfTrack()
                        dismissAnimated()
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "End of current track",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = fgPrimary
                )
            }

            if (!showCustom) {
                TextButton(
                    onClick = { haptics.tick(); showCustom = true },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text("Custom duration", color = fgSecondary)
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(chipFill)
                        .border(0.75.dp, chipBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "Custom: ${customMinutes.toInt()} minutes",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = fgPrimary
                    )
                    Slider(
                        value = customMinutes,
                        onValueChange = { customMinutes = it },
                        valueRange = 1f..180f,
                        steps = 178,
                        colors = SliderDefaults.colors(
                            thumbColor = fgPrimary,
                            activeTrackColor = tokens.accent,
                            inactiveTrackColor = fgSecondary.copy(alpha = 0.30f)
                        )
                    )
                    Button(
                        onClick = {
                            haptics.confirm()
                            onSelectMinutes(customMinutes.toInt())
                            dismissAnimated()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.primaryButtonBg,
                            contentColor = tokens.primaryButtonFg
                        )
                    ) {
                        Text("Start ${customMinutes.toInt()} min timer")
                    }
                }
            }

            if (state.isActive) {
                Spacer(modifier = Modifier.height(2.dp))
                TextButton(
                    onClick = {
                        haptics.click()
                        onCancelTimer()
                        dismissAnimated()
                    },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text("Turn off sleep timer", color = Color(0xFFFF6B81), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
