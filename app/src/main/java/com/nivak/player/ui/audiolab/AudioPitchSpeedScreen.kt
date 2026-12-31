package com.nivak.player.ui.audiolab

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nivak.player.player.audio.lab.AudioLabSpeedPitchTemplate
import com.nivak.player.player.audio.lab.AudioLabSpeedPitchTemplates
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudioPitchSpeedScreen(
    onBack: () -> Unit,
    isPlaying: Boolean,
    viewModel: AudioLabViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val tokens = NivakThemeTokens.colors
    val speedPitch = state.speedPitch

    ListenToAudioTap(active = isPlaying)

    val speedLabel = String.format(Locale.US, "%.2fx", speedPitch.speed)
    val pitchToneLabel = when {
        speedPitch.pitchSemitones <= -0.15f -> "Deep"
        speedPitch.pitchSemitones >= 0.15f -> "Up"
        else -> "Original"
    }
    val pitchLabel = buildString {
        if (abs(speedPitch.pitchSemitones) < 0.05f) {
            append("0.0 st")
        } else {
            append(String.format(Locale.US, "%+.1f st", speedPitch.pitchSemitones))
        }
        append(" · ")
        append(pitchToneLabel)
    }

    AudioLabSubShell(
        title = "Pitch & Speed",
        onBack = onBack,
    ) {
        item(key = "sp_preview_card") {
            AudioLabCard {
                PitchSpeedPicture(
                    speedPitch = speedPitch,
                    reverbEnabled = state.reverb.enabled,
                    isPlaying = isPlaying,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SpeedPitchLivePill(
                        label = "Speed $speedLabel",
                        active = speedPitch.enabled && abs(speedPitch.speed - 1.0f) > 0.01f,
                        modifier = Modifier.weight(1f),
                    )
                    SpeedPitchLivePill(
                        label = "Pitch $pitchLabel",
                        active = speedPitch.enabled && abs(speedPitch.pitchSemitones) > 0.05f,
                        modifier = Modifier.weight(1.3f),
                    )
                    SpeedPitchLivePill(
                        label = if (state.reverb.enabled) "Reverb On" else "Reverb Off",
                        active = state.reverb.enabled,
                        modifier = Modifier.weight(0.9f),
                    )
                }

                Spacer(Modifier.height(10.dp))
                LabSwitchRow(
                    title = "Pitch & Speed",
                    subtitle = "Real-time playback tempo & vocal pitch control",
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = if (speedPitch.enabled) tokens.accent else tokens.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    checked = speedPitch.enabled,
                    onCheckedChange = { enabled ->
                        viewModel.updateSpeedPitch { current ->
                            current.copy(enabled = enabled)
                        }
                    },
                )

                LabSliderRow(
                    title = "Speed",
                    value = speedPitch.speed,
                    range = 0.50f..1.75f,
                    valueText = speedLabel,
                    onValueChange = { raw ->
                        val snapped = ((raw * 100f).roundToInt() / 100f).coerceIn(0.50f, 1.75f)
                        viewModel.updateSpeedPitch { current ->
                            current.copy(
                                enabled = true,
                                templateId = "custom",
                                speed = snapped,
                            )
                        }
                    },
                )

                LabSliderRow(
                    title = "Pitch (Deep ↔ Up)",
                    value = speedPitch.pitchSemitones,
                    range = -6.0f..6.0f,
                    valueText = pitchLabel,
                    onValueChange = { raw ->
                        val snapped = ((raw * 10f).roundToInt() / 10f).coerceIn(-6.0f, 6.0f)
                        viewModel.updateSpeedPitch { current ->
                            current.copy(
                                enabled = true,
                                templateId = "custom",
                                pitchSemitones = snapped,
                            )
                        }
                    },
                )

                AnimatedVisibility(
                    visible = state.reverb.enabled,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        LabSwitchRow(
                            title = "Template Reverb",
                            subtitle = "Ambient reflection tail mixed with pitch/speed",
                            icon = {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = tokens.accent,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            checked = state.reverb.enabled,
                            onCheckedChange = { en ->
                                viewModel.updateReverb { it.copy(enabled = en) }
                            },
                        )
                        LabSliderRow(
                            title = "Reverb Mix",
                            value = state.reverb.mix,
                            range = 0f..1f,
                            valueText = "${(state.reverb.mix * 100).roundToInt()}%",
                            onValueChange = { v ->
                                viewModel.updateReverb { it.copy(mix = v) }
                            },
                        )
                    }
                }
            }
        }

        item(key = "sp_templates_heading") { LabSectionHeading("Templates") }
        item(key = "sp_templates") {
            AudioLabCard {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    maxItemsInEachRow = 2,
                ) {
                    AudioLabSpeedPitchTemplates.All.forEach { template ->
                        val isSelected = if (template.id == AudioLabSpeedPitchTemplates.Normal.id) {
                            !speedPitch.enabled || speedPitch.templateId == AudioLabSpeedPitchTemplates.Normal.id
                        } else {
                            speedPitch.enabled && speedPitch.templateId == template.id
                        }
                        SpeedPitchTemplateCard(
                            template = template,
                            selected = isSelected,
                            onClick = { viewModel.applySpeedPitchTemplate(template) },
                            modifier = Modifier
                                .fillMaxWidth(0.485f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedPitchLivePill(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val tokens = NivakThemeTokens.colors
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) tokens.accent.copy(alpha = 0.16f) else tokens.surfaceHighest)
            .border(
                0.75.dp,
                if (active) tokens.accent.copy(alpha = 0.45f) else tokens.glassBorder,
                RoundedCornerShape(10.dp),
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (active) tokens.accent else tokens.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SpeedPitchTemplateCard(
    template: AudioLabSpeedPitchTemplate,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NivakThemeTokens.colors
    val shape = RoundedCornerShape(14.dp)
    val bg = if (selected) tokens.accent.copy(alpha = 0.16f) else tokens.surfaceHighest
    val border = if (selected) tokens.accent.copy(alpha = 0.65f) else tokens.glassBorder
    Column(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .border(0.9.dp, border, shape)
            .pressableScale(pressedScale = 0.96f)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text = template.name,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = if (selected) tokens.accent else tokens.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = template.subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
