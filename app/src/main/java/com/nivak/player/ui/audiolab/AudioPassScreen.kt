@file:OptIn(ExperimentalMaterial3Api::class)

package com.nivak.player.ui.audiolab

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nivak.player.domain.model.AudioPipelineTelemetry
import com.nivak.player.domain.model.AudioPassMode
import com.nivak.player.domain.model.OutputPrecisionMode
import com.nivak.player.player.audio.pass.AudioOutputs
import com.nivak.player.player.audio.pass.AudioPass
import com.nivak.player.player.audio.pass.BluetoothCodecWatcher
import com.nivak.player.player.audio.pass.PassBlocker
import com.nivak.player.player.audio.pass.UsbDacDetails
import com.nivak.player.player.audio.pass.UsbDacReader
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun AudioPassScreen(
    onBack: () -> Unit,
    isPlaying: Boolean,
    viewModel: AudioLabViewModel = hiltViewModel(),
) {
    val tokens = NivakThemeTokens.colors
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val mixer by viewModel.mixer.collectAsStateWithLifecycle()
    val passStatus by viewModel.passStatus.collectAsStateWithLifecycle()
    val passSkip by viewModel.passSkip.collectAsStateWithLifecycle()
    val dacVolume by viewModel.dacVolume.collectAsStateWithLifecycle()
    val usbPermitted by viewModel.usbPermitted.collectAsStateWithLifecycle()
    val blockers by viewModel.passBlockers.collectAsStateWithLifecycle()
    val canRestore by viewModel.canRestorePassBlockers.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()

    val btWatcher = remember(context) { BluetoothCodecWatcher(context.applicationContext) }
    DisposableEffect(btWatcher) {
        btWatcher.start()
        onDispose { btWatcher.stop() }
    }
    val btState by btWatcher.state.collectAsStateWithLifecycle()

    val btPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) btWatcher.refresh()
    }

    val usbDacDetails = remember(devices) {
        if (devices.any { it.kind == AudioOutputs.Kind.USB }) UsbDacReader.read(context) else null
    }

    var showBlockersOffer by rememberSaveable { mutableStateOf(false) }

    PassBlockersOfferSheet(
        visible = showBlockersOffer,
        blockers = blockers,
        onTurnOff = {
            viewModel.clearPassBlockers()
            showBlockersOffer = false
        },
        onDismiss = { showBlockersOffer = false },
    )

    val hiResEnabled = settings.outputPrecisionMode == OutputPrecisionMode.FLOAT_32
    val hasDspActive = state.eq.enabled || state.reverb.enabled || state.loudness.enabled ||
        state.spatial.enabled || state.eightD.enabled || state.stage.enabled

    AudioLabSubShell(
        title = "Audio Pass",
        onBack = onBack,
    ) {
        item(key = "pass_hero") {
            SignalPathHeroCard(
                telemetry = telemetry,
                devices = devices,
                mixer = mixer,
                passStatus = passStatus,
                passSkip = passSkip,
                hiResEnabled = hiResEnabled,
                resamplerEnabled = settings.hiFiResampler,
                hasDspActive = hasDspActive,
                isPlaying = isPlaying,
            )
        }

        if (settings.audioPassEnabled && blockers.isNotEmpty()) {
            item(key = "pass_blockers") {
                PassBlockersCard(
                    blockers = blockers,
                    onTurnOffBlockers = { showBlockersOffer = true },
                )
            }
        } else if (canRestore) {
            item(key = "pass_restore") {
                AudioLabCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Effects paused for Audio Pass",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = tokens.textPrimary,
                            )
                            Text(
                                text = "Restore your previous EQ, FX, and transition settings",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textMuted,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        OutlinedButton(
                            onClick = viewModel::restorePassBlockers,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("Restore")
                        }
                    }
                }
            }
        }

        item(key = "pass_outputs_heading") {
            LabSectionHeading("Connected Outputs")
        }

        item(key = "pass_outputs_card") {
            ConnectedOutputsCard(
                devices = devices,
                usbDac = usbDacDetails,
                mixer = mixer,
                btState = btState,
                usbPermitted = usbPermitted,
                onRequestUsbPermission = viewModel::requestUsbPermission,
                onRequestBtPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val has = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.BLUETOOTH_CONNECT,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!has) btPermLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                    }
                },
                onOpenBtSettings = {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                    }
                },
            )
        }

        item(key = "pass_engine_heading") {
            LabSectionHeading("Output & Precision")
        }

        item(key = "pass_engine_card") {
            AudioLabCard {
                LabSwitchRow(
                    title = "Use the DAC when connected",
                    subtitle = "Automatically route audio to USB DACs when plugged in",
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Usb,
                            contentDescription = null,
                            tint = if (settings.preferUsbDac) tokens.accent else tokens.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    checked = settings.preferUsbDac,
                    onCheckedChange = viewModel::setPreferUsbDac,
                )

                LabSwitchRow(
                    title = "Hi-res output (32-bit)",
                    subtitle = if (hasDspActive) {
                        "Using 16-bit PCM while Audio Lab DSP effects are active"
                    } else {
                        "32-bit floating-point pipeline for higher dynamic range"
                    },
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.HighQuality,
                            contentDescription = null,
                            tint = if (hiResEnabled) tokens.accent else tokens.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    checked = hiResEnabled,
                    onCheckedChange = viewModel::setHiResOutput,
                )

                LabSwitchRow(
                    title = "Hi-fi resampler",
                    subtitle = "Linear-phase sinc interpolation when sample rates differ",
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = if (settings.hiFiResampler) tokens.accent else tokens.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    checked = settings.hiFiResampler,
                    onCheckedChange = viewModel::setHiFiResampler,
                )
            }
        }

        item(key = "pass_passthrough_heading") {
            LabSectionHeading("Audio Pass (Passthrough)")
        }

        item(key = "pass_passthrough_card") {
            AudioLabCard {
                LabSwitchRow(
                    title = "Bit-perfect passthrough",
                    subtitle = "Bypass the Android mixer on supported USB DACs",
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = if (settings.audioPassEnabled) tokens.accent else tokens.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    checked = settings.audioPassEnabled,
                    onCheckedChange = { enabled ->
                        viewModel.setAudioPassEnabled(enabled)
                        if (enabled && blockers.isNotEmpty()) {
                            showBlockersOffer = true
                        }
                    },
                )

                AnimatedVisibility(
                    visible = settings.audioPassEnabled,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Passthrough mode",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary,
                        )
                        Spacer(Modifier.height(8.dp))

                        val modes = remember {
                            AudioPassMode.entries.filter { Build.VERSION.SDK_INT >= it.minSdk }
                        }
                        modes.forEach { mode ->
                            val selected = settings.audioPassMode == mode
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) tokens.accent.copy(alpha = 0.14f) else tokens.surfaceHighest)
                                    .border(
                                        0.9.dp,
                                        if (selected) tokens.accent else tokens.glassBorder,
                                        RoundedCornerShape(14.dp),
                                    )
                                    .pressableScale(pressedScale = 0.985f)
                                    .clickable { viewModel.setAudioPassMode(mode) }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = passModeLabel(mode),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (selected) tokens.accent else tokens.textPrimary,
                                    )
                                    Text(
                                        text = passModeSubtitle(mode),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.textMuted,
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(6.dp))
                        LabSwitchRow(
                            title = "Lock DAC volume at max",
                            subtitle = "Keep DAC hardware attenuation at 0 dB for pure signal",
                            icon = {
                                Icon(
                                    imageVector = Icons.Rounded.VolumeUp,
                                    contentDescription = null,
                                    tint = if (settings.audioPassFixedVolume) tokens.accent else tokens.textSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            checked = settings.audioPassFixedVolume,
                            onCheckedChange = viewModel::setAudioPassFixedVolume,
                        )

                        val vol = dacVolume
                        if (vol != null && !settings.audioPassFixedVolume && vol.maxDb > vol.minDb) {
                            LabSliderRow(
                                title = "DAC hardware volume",
                                value = vol.currentDb.toFloat(),
                                range = vol.minDb.toFloat()..vol.maxDb.toFloat(),
                                valueText = String.format(Locale.US, "%.1f dB", vol.currentDb),
                                onValueChange = { db -> viewModel.setDacVolume(db.toDouble()) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SignalPathHeroCard(
    telemetry: AudioPipelineTelemetry,
    devices: List<AudioOutputs.Device>,
    mixer: AudioOutputs.Mixer?,
    passStatus: AudioPass.Status,
    passSkip: AudioPass.Skip?,
    hiResEnabled: Boolean,
    resamplerEnabled: Boolean,
    hasDspActive: Boolean,
    isPlaying: Boolean,
) {
    val tokens = NivakThemeTokens.colors
    val activeDevice = devices.firstOrNull { it.isActive } ?: devices.firstOrNull()
    val statusBadge = when (passStatus) {
        is AudioPass.Status.Playing -> if (passStatus.exact) "BIT-PERFECT" else "PASSTHROUGH"
        is AudioPass.Status.Fell -> "FALLBACK"
        is AudioPass.Status.Waiting -> "WAITING DAC"
        AudioPass.Status.Off -> when {
            mixer?.bitPerfect == true -> "BIT-PERFECT"
            hiResEnabled && !hasDspActive -> "HI-RES 32-BIT"
            hasDspActive -> "DSP ACTIVE"
            isPlaying -> "ANDROID MIXER"
            else -> "STANDBY"
        }
    }

    val sourceRateText = if (telemetry.inputSampleRateHz > 0) {
        formatSampleRate(telemetry.inputSampleRateHz)
    } else {
        "—"
    }
    val sourceBitsText = if (telemetry.inputBitDepth > 0) "${telemetry.inputBitDepth}-bit" else ""
    val sourceCodec = mimeDisplayLabel(telemetry.inputMimeType)

    val sinkRate = when (passStatus) {
        is AudioPass.Status.Playing -> passStatus.sampleRate
        else -> mixer?.sampleRate ?: telemetry.sinkSampleRateHz
    }
    val sinkRateText = if (sinkRate > 0) formatSampleRate(sinkRate) else "Auto"
    val sinkBitsText = when (passStatus) {
        is AudioPass.Status.Playing -> "${passStatus.bits}-bit"
        else -> mixer?.encoding?.let { encodingLabel(it) } ?: telemetry.sinkEncodingLabel.orEmpty()
    }

    val stageLabel = when {
        passStatus is AudioPass.Status.Playing -> "Direct Pass"
        resamplerEnabled -> "Sinc Resampler"
        hasDspActive -> "Audio Lab DSP"
        else -> "Direct Pipeline"
    }

    val outDeviceName = when {
        passStatus is AudioPass.Status.Playing -> passStatus.device
        activeDevice != null && activeDevice.name.isNotBlank() -> activeDevice.name
        activeDevice != null -> kindLabel(activeDevice.kind)
        else -> "Device Speaker"
    }

    AudioLabCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "Signal Path",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary,
                )
                Text(
                    text = if (isPlaying) "Live playback telemetry" else "Idle (play a track to inspect)",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textMuted,
                )
            }
            StatusBadgePill(
                label = statusBadge,
                active = isPlaying || passStatus is AudioPass.Status.Playing,
            )
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SignalNodeColumn(
                title = sourceCodec,
                detail = listOf(sourceRateText, sourceBitsText).filter { it.isNotBlank() }.joinToString(" • "),
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = tokens.textMuted,
                modifier = Modifier.size(16.dp),
            )
            SignalNodeColumn(
                title = stageLabel,
                detail = if (hasDspActive) "16-bit PCM" else if (hiResEnabled) "32-bit Float" else "16-bit PCM",
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = tokens.textMuted,
                modifier = Modifier.size(16.dp),
            )
            SignalNodeColumn(
                title = outDeviceName,
                detail = listOf(sinkRateText, sinkBitsText).filter { it.isNotBlank() }.joinToString(" • "),
                modifier = Modifier.weight(1f),
            )
        }

        if (passSkip != null && passStatus !is AudioPass.Status.Playing) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = skipReasonText(passSkip),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textMuted,
            )
        }
    }
}

@Composable
private fun SignalNodeColumn(
    title: String,
    detail: String,
    modifier: Modifier = Modifier,
) {
    val tokens = NivakThemeTokens.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(tokens.surfaceHighest)
            .border(0.75.dp, tokens.glassBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = tokens.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (detail.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ConnectedOutputsCard(
    devices: List<AudioOutputs.Device>,
    usbDac: UsbDacDetails?,
    mixer: AudioOutputs.Mixer?,
    btState: BluetoothCodecWatcher.State,
    usbPermitted: Boolean?,
    onRequestUsbPermission: () -> Unit,
    onRequestBtPermission: () -> Unit,
    onOpenBtSettings: () -> Unit,
) {
    val tokens = NivakThemeTokens.colors
    AudioLabCard {
        if (devices.isEmpty()) {
            Text(
                text = "No output devices detected",
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textMuted,
            )
        } else {
            devices.forEachIndexed { index, device ->
                if (index > 0) Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (device.isActive) tokens.accent.copy(alpha = 0.10f) else tokens.surfaceHighest,
                        )
                        .border(
                            0.8.dp,
                            if (device.isActive) tokens.accent.copy(alpha = 0.45f) else tokens.glassBorder,
                            RoundedCornerShape(14.dp),
                        )
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (device.isActive) tokens.accent.copy(alpha = 0.18f) else tokens.surfaceElevated),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = kindIcon(device.kind),
                            contentDescription = null,
                            tint = if (device.isActive) tokens.accent else tokens.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = device.name.ifBlank { kindLabel(device.kind) },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val caps = buildList {
                            device.maxSampleRate?.let { add("Up to ${formatSampleRate(it)}") }
                            if (device.bitDepths.isNotEmpty()) {
                                add(device.bitDepths.joinToString("/") { "${it}-bit" })
                            }
                        }.joinToString(" • ")
                        if (caps.isNotBlank()) {
                            Text(
                                text = caps,
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textMuted,
                            )
                        }
                    }
                    if (device.isActive) {
                        StatusBadgePill(label = "ACTIVE", active = true)
                    }
                }
            }
        }

        if (usbDac != null) {
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(tokens.surfaceHighest)
                    .border(0.75.dp, tokens.glassBorder, RoundedCornerShape(14.dp))
                    .padding(12.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "USB DAC: ${usbDac.name}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary,
                    )
                    val meta = buildList {
                        usbDac.maker?.let { add(it) }
                        usbDac.uacVersion?.let { add("UAC $it.0") }
                        if (usbDac.asyncClock == true) add("Async clock")
                        if (usbDac.rates.isNotEmpty()) {
                            add("${formatSampleRate(usbDac.rates.min())}–${formatSampleRate(usbDac.rates.max())}")
                        }
                    }.joinToString(" • ")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textMuted,
                        )
                    }
                    if (usbPermitted == false) {
                        Spacer(Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = onRequestUsbPermission,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text("Grant USB permission")
                        }
                    }
                }
            }
        }

        when (btState) {
            is BluetoothCodecWatcher.State.Known -> {
                Spacer(Modifier.height(10.dp))
                val codec = btState.codec
                val details = buildList {
                    add(codec.name)
                    codec.sampleRate?.let { add(formatSampleRate(it)) }
                    codec.bits?.let { add("${it}-bit") }
                    codec.ldac?.kbps?.let { add("${it} kbps") }
                }.joinToString(" • ")
                Text(
                    text = "Bluetooth codec: $details",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.accent,
                )
                codec.better?.let { better ->
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Higher quality codec supported: $better",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted,
                        modifier = Modifier.clickable(onClick = onOpenBtSettings),
                    )
                }
            }
            is BluetoothCodecWatcher.State.NeedsPermission -> {
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onRequestBtPermission,
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text("Allow Bluetooth access to inspect codec")
                }
            }
            is BluetoothCodecWatcher.State.LeAudio -> {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "LE Audio active (${btState.device.ifBlank { "Bluetooth" }})",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textMuted,
                )
            }
            else -> Unit
        }

        if (mixer != null) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Mixer: ${formatSampleRate(mixer.sampleRate)} • ${encodingLabel(mixer.encoding)}" +
                    if (mixer.bitPerfect) " • Bit-perfect" else "",
                style = MaterialTheme.typography.labelMedium,
                color = tokens.textSecondary,
            )
        }
    }
}

@Composable
private fun PassBlockersCard(
    blockers: Set<PassBlocker>,
    onTurnOffBlockers: () -> Unit,
) {
    val tokens = NivakThemeTokens.colors
    AudioLabCard(borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.45f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Audio Pass paused by active processing",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Active: ${PassBlocker.entries.filter { it in blockers }.joinToString(", ") { it.label }}",
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textMuted,
        )
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = onTurnOffBlockers,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = tokens.accent,
                contentColor = tokens.onAccent,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Turn off conflicting effects")
        }
    }
}

@Composable
private fun PassBlockersOfferSheet(
    visible: Boolean,
    blockers: Set<PassBlocker>,
    onTurnOff: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!visible) return
    val tokens = NivakThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surfaceElevated,
        contentColor = tokens.textPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = "Disable conflicting audio effects?",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Bit-perfect passthrough requires bypassing DSP effects, normalization, and transitions. You can restore them anytime.",
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textMuted,
            )
            Spacer(Modifier.height(12.dp))
            PassBlocker.entries.filter { it in blockers }.forEach { blocker ->
                Row(
                    modifier = Modifier.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(tokens.accent),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = blocker.label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textPrimary,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onTurnOff,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.accent,
                    contentColor = tokens.onAccent,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Turn off effects & engage Audio Pass")
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Keep current effects")
            }
        }
    }
}

private fun formatSampleRate(hz: Int): String =
    if (hz % 1000 == 0) "${hz / 1000} kHz" else String.format(Locale.US, "%.1f kHz", hz / 1000f)

private fun encodingLabel(encoding: Int): String = when (encoding) {
    AudioFormat.ENCODING_PCM_16BIT -> "16-bit"
    AudioFormat.ENCODING_PCM_24BIT_PACKED -> "24-bit"
    AudioFormat.ENCODING_PCM_32BIT -> "32-bit"
    AudioFormat.ENCODING_PCM_FLOAT -> "32-bit float"
    else -> "PCM"
}

private fun mimeDisplayLabel(mime: String?): String = when {
    mime == null -> "Audio"
    mime.contains("flac", ignoreCase = true) -> "FLAC"
    mime.contains("alac", ignoreCase = true) -> "ALAC"
    mime.contains("opus", ignoreCase = true) -> "Opus"
    mime.contains("mp4a", ignoreCase = true) || mime.contains("aac", ignoreCase = true) -> "AAC"
    mime.contains("mpeg", ignoreCase = true) || mime.contains("mp3", ignoreCase = true) -> "MP3"
    mime.contains("raw", ignoreCase = true) -> "PCM"
    else -> mime.substringAfter('/').uppercase(Locale.US)
}

private fun kindLabel(kind: AudioOutputs.Kind): String = when (kind) {
    AudioOutputs.Kind.PHONE -> "Phone Speaker"
    AudioOutputs.Kind.WIRED -> "Wired Headphones"
    AudioOutputs.Kind.USB -> "USB DAC"
    AudioOutputs.Kind.BLUETOOTH -> "Bluetooth Audio"
    AudioOutputs.Kind.HDMI -> "HDMI Output"
}

private fun kindIcon(kind: AudioOutputs.Kind): ImageVector = when (kind) {
    AudioOutputs.Kind.PHONE -> Icons.Rounded.Speaker
    AudioOutputs.Kind.WIRED -> Icons.Rounded.Headphones
    AudioOutputs.Kind.USB -> Icons.Rounded.Usb
    AudioOutputs.Kind.BLUETOOTH -> Icons.Rounded.BluetoothAudio
    AudioOutputs.Kind.HDMI -> Icons.Rounded.Speaker
}

private fun passModeLabel(mode: AudioPassMode): String = when (mode) {
    AudioPassMode.SONG_RATE -> "Song sample rate"
    AudioPassMode.BIT_PERFECT -> "Android Bit-Perfect Mixer (API 34+)"
    AudioPassMode.DIRECT_USB -> "Direct USB DAC (Mixer Pass)"
    AudioPassMode.EXCLUSIVE_USB -> "Exclusive USB"
    AudioPassMode.EXCLUSIVE_DAC -> "Exclusive DAC"
}

private fun passModeSubtitle(mode: AudioPassMode): String = when (mode) {
    AudioPassMode.SONG_RATE -> "Match output sample rate to current track"
    AudioPassMode.BIT_PERFECT -> "Bit-exact routing via Android 14 AudioMixerAttributes"
    AudioPassMode.DIRECT_USB -> "Route PCM directly to connected USB DAC when supported"
    AudioPassMode.EXCLUSIVE_USB -> "Prefer USB DAC exclusively without OS resampling"
    AudioPassMode.EXCLUSIVE_DAC -> "Exclusive lossless output to connected DAC"
}

private fun skipReasonText(skip: AudioPass.Skip): String = when (skip) {
    AudioPass.Skip.Busy -> "Another player is holding exclusive DAC access"
    AudioPass.Skip.Format -> "Current track format is not eligible for passthrough"
    AudioPass.Skip.Lossy -> "Track is lossy; this mode requires lossless PCM/FLAC/ALAC"
    AudioPass.Skip.Decoded16 -> "Decoder delivered 16-bit for high-bit source"
    AudioPass.Skip.FellBefore -> "Passthrough fell back on this sample rate earlier"
    AudioPass.Skip.NoDac -> "Connect a compatible USB DAC for passthrough"
    AudioPass.Skip.NoUsbAccess -> "USB permission required to open DAC"
    AudioPass.Skip.DacCantPlay -> "DAC mixer does not advertise a bit-perfect format for this track"
}
