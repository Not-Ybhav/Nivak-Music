package com.nivak.player.ui.audiolab

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nivak.player.domain.model.AppSettings
import com.nivak.player.domain.model.DownloadQualityOption
import com.nivak.player.domain.model.TransitionMode
import com.nivak.player.player.audio.lab.AudioLabEqPresets
import com.nivak.player.player.audio.lab.AudioLabSoundProfiles
import com.nivak.player.player.audio.pass.AudioOutputs
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale

@Composable
fun AudioLabScreen(
    settings: AppSettings,
    isPlaying: Boolean,
    addonSourceSummary: String,
    onBack: () -> Unit,
    onOpenStage: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenFx: () -> Unit,
    onOpenPitchSpeed: () -> Unit,
    onOpenQuality: () -> Unit,
    onOpenTransitions: () -> Unit,
    onOpenPass: () -> Unit,
    viewModel: AudioLabViewModel = hiltViewModel(),
) {
    val tokens = NivakThemeTokens.colors
    val state by viewModel.state.collectAsState()
    val bypassed by viewModel.bypassed.collectAsState()
    val devices by viewModel.devices.collectAsState()
    var showResetDialog by remember { mutableStateOf(false) }

    ListenToAudioTap(active = isPlaying)

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            containerColor = tokens.dialogBg,
            title = { Text("Reset all effects", color = tokens.textPrimary) },
            text = {
                Text(
                    text = "Reset all Audio Lab effects and Stage settings to defaults?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textMuted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        viewModel.resetAllFx()
                    },
                ) {
                    Text("OK", color = tokens.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("Cancel", color = tokens.textSecondary)
                }
            },
        )
    }

    val activeFxCount = remember(state.spatial.enabled, state.reverb.enabled, state.loudness.enabled, state.eightD.enabled) {
        listOf(state.spatial.enabled, state.reverb.enabled, state.loudness.enabled, state.eightD.enabled).count { it }
    }

    val activeProfileId = remember(state, bypassed) {
        if (bypassed) null else AudioLabSoundProfiles.matchingProfileId(state)
    }

    val eqPresetName = remember(state.eq, state.customEqPresets) {
        AudioLabEqPresets.byId(state.eq.presetId)?.name
            ?: state.customEqPresets.firstOrNull { it.id == state.eq.presetId }?.name
            ?: "Custom"
    }

    val fxNames = remember(state.reverb.enabled, state.eightD.enabled, state.loudness.enabled, state.spatial.enabled) {
        listOfNotNull(
            if (state.reverb.enabled) "Reverb" else null,
            if (state.eightD.enabled) "8D Audio" else null,
            if (state.loudness.enabled) "Loudness & Dynamics" else null,
            if (state.spatial.enabled) "Spatial Audio" else null,
        )
    }

    val losslessActive = settings.downloadQuality == DownloadQualityOption.LOSSLESS || settings.directStreamFromAddons
    val qualityDescription = remember(settings.downloadQuality, addonSourceSummary) {
        if (addonSourceSummary.isNotBlank()) {
            "${settings.downloadQuality.displayName} · $addonSourceSummary"
        } else {
            settings.downloadQuality.displayName
        }
    }
    val qualityResolution = when (settings.downloadQuality) {
        DownloadQualityOption.LOSSLESS -> 1f
        DownloadQualityOption.HIGH -> 0.72f
        DownloadQualityOption.NORMAL -> 0.42f
    }

    val effectiveTransitionMode = when {
        settings.transitionMode != TransitionMode.OFF -> settings.transitionMode
        settings.autoMixEnabled -> TransitionMode.AUTOMIX
        settings.crossfadeSeconds > 0 -> TransitionMode.CROSSFADE
        else -> TransitionMode.OFF
    }
    val transitionsDescription = when (effectiveTransitionMode) {
        TransitionMode.CROSSMIX -> "Crossmix"
        TransitionMode.AUTOMIX -> "Automix · ${settings.autoMixStyle.defaultSeconds}s"
        TransitionMode.CROSSFADE -> "Crossfade · ${settings.crossfadeSeconds}s"
        TransitionMode.OFF -> "Disabled"
    }

    val usbDac = devices.firstOrNull { it.kind == AudioOutputs.Kind.USB }
    val bluetoothDevice = devices.firstOrNull { it.isActive && it.kind == AudioOutputs.Kind.BLUETOOTH }
    val passStatusLabel = when {
        usbDac != null -> "USB DAC"
        bluetoothDevice != null -> "Bluetooth"
        else -> "Not connected"
    }
    val passSubtitle = when {
        usbDac != null -> usbDac.name.ifBlank { "Connected" }
        bluetoothDevice != null -> bluetoothDevice.name.ifBlank { "Connected" }
        else -> "Plug in some USB DAC / connect your headphones."
    }

    AudioLabSubShell(
        title = "Audio Lab",
        onBack = onBack,
        actions = {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(tokens.iconCircleBg)
                    .border(0.75.dp, tokens.glassBorder, CircleShape)
                    .pressableScale(pressedScale = 0.88f)
                    .clickable { showResetDialog = true },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Reset all effects",
                    tint = tokens.textPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
        },
    ) {
        item(key = "lab_hero") {
            AudioLabSpectrumHero(
                state = state,
                bypassed = bypassed,
                isPlaying = isPlaying,
                onToggleBypass = viewModel::toggleBypass,
                onNavigateEq = onOpenEqualizer,
                onNavigateStage = onOpenStage,
                onNavigateFx = onOpenFx,
                onNavigatePitchSpeed = onOpenPitchSpeed,
            )
        }

        item(key = "lab_profiles") {
            AudioLabSoundProfilesRow(
                activeProfileId = activeProfileId,
                bypassed = bypassed,
                onSelectProfile = viewModel::applySoundProfile,
            )
        }

        item(key = "lab_stage_card") {
            StageHubCard(
                enabled = state.stage.enabled,
                presetLabel = stagePresetLabel(state.stage.presetId),
                sourcesCount = state.stage.objects.size,
                onClick = onOpenStage,
                sketch = {
                    StageSketch(
                        stage = state.stage,
                        isPlaying = isPlaying,
                        stageLevelsProvider = { viewModel.stageLevels },
                        modifier = Modifier.size(width = 116.dp, height = 96.dp),
                    )
                },
            )
        }

        item(key = "lab_eq_fx_row") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SummarySketchCard(
                    title = "Equalizer",
                    subtitle = if (state.eq.enabled) eqPresetName else "Disabled",
                    active = state.eq.enabled,
                    onClick = onOpenEqualizer,
                    modifier = Modifier.weight(1f),
                    sketch = {
                        EqualizerSketch(
                            eq = state.eq,
                            isPlaying = isPlaying,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp),
                        )
                    },
                )

                SummarySketchCard(
                    title = "Audio FX",
                    subtitle = if (fxNames.isNotEmpty()) "${fxNames.size} · ${fxNames.joinToString(", ")}" else "Disabled",
                    active = activeFxCount > 0,
                    onClick = onOpenFx,
                    modifier = Modifier.weight(1f),
                    sketch = {
                        FxSketch(
                            activeCount = activeFxCount,
                            isPlaying = isPlaying,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp),
                        )
                    },
                )
            }
        }

        item(key = "lab_pitch_speed_card") {
            val sp = state.speedPitch
            val spSubtitle = if (sp.enabled) {
                val tmpl = com.nivak.player.player.audio.lab.AudioLabSpeedPitchTemplates.byId(sp.templateId)?.name
                val spdStr = java.lang.String.format(java.util.Locale.US, "%.2fx", sp.speed)
                val pitStr = if (kotlin.math.abs(sp.pitchSemitones) < 0.05f) "0.0 st"
                else java.lang.String.format(java.util.Locale.US, "%+.1f st", sp.pitchSemitones)
                if (!tmpl.isNullOrBlank()) "$tmpl · $spdStr · $pitStr" else "$spdStr · $pitStr"
            } else {
                "Slowed + Reverb, Sped Up & Custom"
            }
            SummarySketchCard(
                title = "Pitch & Speed",
                subtitle = spSubtitle,
                active = sp.enabled,
                onClick = onOpenPitchSpeed,
                modifier = Modifier.fillMaxWidth(),
                sketch = {
                    PitchSpeedSketch(
                        speedPitch = sp,
                        reverbEnabled = state.reverb.enabled,
                        isPlaying = isPlaying,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(60.dp),
                    )
                },
            )
        }

        item(key = "lab_playback_header") {
            LabSectionHeading("Playback")
        }

        item(key = "lab_quality_trans_row") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SummarySketchCard(
                    title = "Audio Quality",
                    subtitle = qualityDescription,
                    active = losslessActive,
                    onClick = onOpenQuality,
                    modifier = Modifier.weight(1f),
                    sketch = {
                        QualitySketch(
                            resolution = qualityResolution,
                            active = losslessActive,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp),
                        )
                    },
                )

                val transitionsActive = effectiveTransitionMode != TransitionMode.OFF
                SummarySketchCard(
                    title = "Transitions",
                    subtitle = transitionsDescription,
                    active = transitionsActive,
                    onClick = onOpenTransitions,
                    modifier = Modifier.weight(1f),
                    sketch = {
                        TransitionSketch(
                            active = transitionsActive,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp),
                        )
                    },
                )
            }
        }

        item(key = "lab_pass_card") {
            AudioPassHubCard(
                statusLabel = passStatusLabel,
                subtitle = passSubtitle,
                active = usbDac != null || settings.audioPassEnabled,
                onClick = onOpenPass,
                sketch = {
                    PassSketch(
                        plugged = usbDac != null,
                        modifier = Modifier.size(width = 92.dp, height = 56.dp),
                    )
                },
            )
        }
    }
}
