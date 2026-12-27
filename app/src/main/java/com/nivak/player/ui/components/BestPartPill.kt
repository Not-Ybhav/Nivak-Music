package com.nivak.player.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.ui.theme.rememberNivakHaptics

private const val AHEAD_SLACK_MS = 400L
private const val HEARD_WINDOW_MS = 20_000L
private const val PILL_FADE_MS = 280

/**
 * Pill-shaped frosted glass "Best part" button shown above the player progress bar.
 * Jumps to the track's most replayed / chorus moment and gracefully hides once passed.
 */
@Composable
fun BestPartPill(
    songId: Long,
    bestPartPositionMs: Long?,
    smoothPositionMs: Long,
    isAutoMixing: Boolean,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
    isLightBackdrop: Boolean = false
) {
    val haptics = rememberNivakHaptics()
    var heard by remember(songId) { mutableStateOf(false) }

    val ahead by remember(bestPartPositionMs, smoothPositionMs) {
        derivedStateOf {
            bestPartPositionMs != null && smoothPositionMs < bestPartPositionMs - AHEAD_SLACK_MS
        }
    }
    val reaching by remember(bestPartPositionMs, smoothPositionMs) {
        derivedStateOf {
            bestPartPositionMs != null &&
                smoothPositionMs in (bestPartPositionMs - AHEAD_SLACK_MS)..(bestPartPositionMs + HEARD_WINDOW_MS)
        }
    }
    LaunchedEffect(reaching) {
        if (reaching) heard = true
    }

    val visible = bestPartPositionMs != null && ahead && !heard && !isAutoMixing

    val fgColor = if (isLightBackdrop) Color(0xFF14151A) else Color.White
    val bgBrush = if (isLightBackdrop) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.72f),
                Color(0xFFE5E8EF).copy(alpha = 0.52f)
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.24f),
                Color.White.copy(alpha = 0.12f)
            )
        )
    }
    val rimColor = if (isLightBackdrop) {
        Color.Black.copy(alpha = 0.16f)
    } else {
        Color.White.copy(alpha = 0.36f)
    }

    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(tween(PILL_FADE_MS)) +
            fadeIn(tween(PILL_FADE_MS, delayMillis = PILL_FADE_MS / 2)),
        exit = fadeOut(tween(PILL_FADE_MS)) +
            shrinkVertically(tween(PILL_FADE_MS, delayMillis = PILL_FADE_MS / 2)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .padding(bottom = 6.dp)
                .clip(CircleShape)
                .background(bgBrush)
                .border(0.85.dp, rimColor, CircleShape)
                .pressableScale(pressedScale = 0.92f)
                .clickable(role = Role.Button) {
                    val target = bestPartPositionMs ?: return@clickable
                    haptics.click()
                    heard = true
                    onSeekTo(target)
                }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 13.dp, end = 16.dp, top = 7.dp, bottom = 7.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = fgColor,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Best Part",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = fgColor,
                    maxLines = 1
                )
            }
        }
    }
}
