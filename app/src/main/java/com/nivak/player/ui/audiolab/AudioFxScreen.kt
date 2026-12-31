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
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nivak.player.player.audio.lab.SpatialMode
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun AudioFxScreen(
    onBack: () -> Unit,
    onOpenStage: () -> Unit,
    isPlaying: Boolean,
    viewModel: AudioLabViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val tokens = NivakThemeTokens.colors

    ListenToAudioTap(active = isPlaying)

    AudioLabSubShell(
        title = "Audio FX",
        onBack = onBack,
    ) {
        item(key = "fx_stage_preview") {
            AudioLabCard(onClick = onOpenStage) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(142.dp),
                ) {
                    StageSketch(
                        stage = state.stage,
                        isPlaying = isPlaying,
                        stageLevelsProvider = { viewModel.stageLevels },
                        modifier = Modifier.matchParentSize(),
                    )
                    Text(
                        text = "Stage",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(4.dp),
                    )
                }
            }
        }

        // Reverb
        item(key = "fx_reverb_heading") { LabSectionHeading("Reverb") }
        item(key = "fx_reverb") {
            AudioLabCard {
                ReverbPicture(reverb = state.reverb, isPlaying = isPlaying)
                Spacer(Modifier.height(10.dp))
                LabSwitchRow(
                    title = "Reverb",
                    subtitle = "Simulate acoustic room reflections and decay",
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = if (state.reverb.enabled) tokens.accent else tokens.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    checked = state.reverb.enabled,
                    onCheckedChange = { enabled -> viewModel.updateReverb { it.copy(enabled = enabled) } },
                )
                AnimatedVisibility(
                    visible = state.reverb.enabled,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        LabSliderRow(
                            title = "Mix",
                            value = state.reverb.mix,
                            range = 0f..1f,
                            valueText = "${(state.reverb.mix * 100).roundToInt()}%",
                            onValueChange = { v -> viewModel.updateReverb { it.copy(mix = v) } },
                        )
                        LabSliderRow(
                            title = "Room size",
                            value = state.reverb.roomSize,
                            range = 0f..1f,
                            valueText = "${(state.reverb.roomSize * 100).roundToInt()}%",
                            onValueChange = { v -> viewModel.updateReverb { it.copy(roomSize = v) } },
                        )
                        LabSliderRow(
                            title = "Damping",
                            value = state.reverb.damping,
                            range = 0f..1f,
                            valueText = "${(state.reverb.damping * 100).roundToInt()}%",
                            onValueChange = { v -> viewModel.updateReverb { it.copy(damping = v) } },
                        )
                        LabSliderRow(
                            title = "Stereo width",
                            value = state.reverb.width,
                            range = 0f..1f,
                            valueText = "${(state.reverb.width * 100).roundToInt()}%",
                            onValueChange = { v -> viewModel.updateReverb { it.copy(width = v) } },
                        )
                        LabSliderRow(
                            title = "Pre-delay",
                            value = state.reverb.preDelayMs,
                            range = 0f..100f,
                            valueText = "${state.reverb.preDelayMs.roundToInt()} ms",
                            onValueChange = { v -> viewModel.updateReverb { it.copy(preDelayMs = v) } },
                        )
                        LabSliderRow(
                            title = "Low cut",
                            value = state.reverb.lowCutHz,
                            range = 20f..1000f,
                            valueText = "${state.reverb.lowCutHz.roundToInt()} Hz",
                            onValueChange = { v -> viewModel.updateReverb { it.copy(lowCutHz = v) } },
                        )
                    }
                }
            }
        }

        // 8D Audio
        item(key = "fx_8d_heading") { LabSectionHeading("8D Audio") }
        item(key = "fx_8d") {
            AudioLabCard {
                EightDPicture(eightD = state.eightD, isPlaying = isPlaying)
                Spacer(Modifier.height(10.dp))
                LabSwitchRow(
                    title = "8D Audio",
                    subtitle = "Rotate sound around your head (best with headphones)",
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = if (state.eightD.enabled) tokens.accent else tokens.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    checked = state.eightD.enabled,
                    onCheckedChange = { enabled -> viewModel.updateEightD { it.copy(enabled = enabled) } },
                )
                AnimatedVisibility(
                    visible = state.eightD.enabled,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        LabSliderRow(
                            title = "Rotation speed",
                            value = state.eightD.rotationSpeedHz,
                            range = 0.05f..1f,
                            valueText = String.format(Locale.US, "%.2f Hz", state.eightD.rotationSpeedHz),
                            onValueChange = { v -> viewModel.updateEightD { it.copy(rotationSpeedHz = v) } },
                        )
                        LabSliderRow(
                            title = "Depth",
                            value = state.eightD.depth,
                            range = 0f..1f,
                            valueText = "${(state.eightD.depth * 100).roundToInt()}%",
                            onValueChange = { v -> viewModel.updateEightD { it.copy(depth = v) } },
                        )
                        LabSliderRow(
                            title = "8D reverb",
                            value = state.eightD.reverbLevel,
                            range = 0f..1f,
                            valueText = "${(state.eightD.reverbLevel * 100).roundToInt()}%",
                            onValueChange = { v -> viewModel.updateEightD { it.copy(reverbLevel = v) } },
                        )
                    }
                }
            }
        }

        // Loudness & Dynamics
        item(key = "fx_loudness_heading") { LabSectionHeading("Loudness & Dynamics") }
        item(key = "fx_loudness") {
            AudioLabCard {
                LoudnessPicture(
                    loudness = state.loudness,
                    reductionDbProvider = { viewModel.loudnessReductionDb },
                    isPlaying = isPlaying,
                )
                Spacer(Modifier.height(10.dp))
                LabSwitchRow(
                    title = "Loudness & Dynamics",
                    subtitle = "Boost perceived loudness with dynamic limiting",
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.VolumeUp,
                            contentDescription = null,
                            tint = if (state.loudness.enabled) tokens.accent else tokens.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    checked = state.loudness.enabled,
                    onCheckedChange = { enabled -> viewModel.updateLoudness { it.copy(enabled = enabled) } },
                )
                AnimatedVisibility(
                    visible = state.loudness.enabled,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        LabSliderRow(
                            title = "Loudness boost",
                            value = state.loudness.boostDb,
                            range = 0f..12f,
                            valueText = String.format(Locale.US, "%.1f dB", state.loudness.boostDb),
                            onValueChange = { v -> viewModel.updateLoudness { it.copy(boostDb = v) } },
                        )
                        LabSliderRow(
                            title = "Compression",
                            value = state.loudness.compression,
                            range = 0f..1f,
                            valueText = "${(state.loudness.compression * 100).roundToInt()}%",
                            onValueChange = { v -> viewModel.updateLoudness { it.copy(compression = v) } },
                        )
                    }
                }
                LabSwitchRow(
                    title = "Loudness normalization",
                    subtitle = "Level every track to consistent ReplayGain volume",
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = if (settings.loudnessNormalization) tokens.accent else tokens.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    checked = settings.loudnessNormalization,
                    onCheckedChange = viewModel::setLoudnessNormalization,
                )
                LabSwitchRow(
                    title = "Disable on phone speaker",
                    subtitle = "Skip normalization gain on built-in speaker",
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.PhoneAndroid,
                            contentDescription = null,
                            tint = if (settings.loudnessDisableOnSpeaker) tokens.accent else tokens.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    checked = settings.loudnessDisableOnSpeaker,
                    onCheckedChange = viewModel::setLoudnessDisableOnSpeaker,
                )
            }
        }

        // Spatial Audio
        item(key = "fx_spatial_heading") { LabSectionHeading("Spatial Audio") }
        item(key = "fx_spatial") {
            AudioLabCard {
                SpatialPicture(spatial = state.spatial, isPlaying = isPlaying)
                Spacer(Modifier.height(10.dp))
                LabSwitchRow(
                    title = "Spatial Audio",
                    subtitle = "Adjust stereo imaging and virtual soundstage",
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = if (state.spatial.enabled) tokens.accent else tokens.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    checked = state.spatial.enabled,
                    onCheckedChange = { enabled -> viewModel.updateSpatial { it.copy(enabled = enabled) } },
                )
                AnimatedVisibility(
                    visible = state.spatial.enabled,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Spatial mode",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SpatialMode.entries.forEach { mode ->
                                val selected = state.spatial.mode == mode
                                val label = when (mode) {
                                    SpatialMode.Crossfeed -> "Crossfeed"
                                    SpatialMode.Speakers -> "Speakers"
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) tokens.accent else tokens.surfaceHighest)
                                        .border(
                                            0.8.dp,
                                            if (selected) tokens.accent else tokens.glassBorder,
                                            RoundedCornerShape(12.dp),
                                        )
                                        .pressableScale(pressedScale = 0.96f)
                                        .clickable { viewModel.updateSpatial { it.copy(mode = mode) } },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) tokens.onAccent else tokens.textPrimary,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        if (state.spatial.mode == SpatialMode.Crossfeed) {
                            LabSliderRow(
                                title = "Cutoff frequency",
                                value = state.spatial.cutoffHz,
                                range = 200f..2000f,
                                valueText = "${state.spatial.cutoffHz.roundToInt()} Hz",
                                onValueChange = { v -> viewModel.updateSpatial { it.copy(cutoffHz = v) } },
                            )
                            LabSliderRow(
                                title = "Feed level",
                                value = state.spatial.feedDb,
                                range = 0f..12f,
                                valueText = String.format(Locale.US, "%.1f dB", state.spatial.feedDb),
                                onValueChange = { v -> viewModel.updateSpatial { it.copy(feedDb = v) } },
                            )
                        } else {
                            LabSliderRow(
                                title = "Speaker angle",
                                value = state.spatial.speakerAngle,
                                range = 10f..60f,
                                valueText = "${state.spatial.speakerAngle.roundToInt()}°",
                                onValueChange = { v -> viewModel.updateSpatial { it.copy(speakerAngle = v) } },
                            )
                            LabSliderRow(
                                title = "Spatial amount",
                                value = state.spatial.amount,
                                range = 0f..1f,
                                valueText = "${(state.spatial.amount * 100).roundToInt()}%",
                                onValueChange = { v -> viewModel.updateSpatial { it.copy(amount = v) } },
                            )
                        }
                        LabSwitchRow(
                            title = "Surround expansion",
                            checked = state.spatial.surround,
                            onCheckedChange = { surround -> viewModel.updateSpatial { it.copy(surround = surround) } },
                        )
                        LabSwitchRow(
                            title = "Mono downmix",
                            checked = state.spatial.mono,
                            onCheckedChange = { mono -> viewModel.updateSpatial { it.copy(mono = mono) } },
                        )
                    }
                }
            }
        }
    }
}
