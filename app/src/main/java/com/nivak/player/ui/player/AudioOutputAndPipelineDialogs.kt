package com.nivak.player.ui.player

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.unit.IntOffset
import com.nivak.player.domain.model.DeviceAudioHardwareInfo
import kotlin.math.exp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nivak.player.R
import com.nivak.player.domain.model.AppSettings
import com.nivak.player.domain.model.AudioPipelineFormatter
import com.nivak.player.domain.model.AudioPipelineTelemetry
import com.nivak.player.domain.model.OutputPrecisionMode
import com.nivak.player.domain.model.PipelineStageDisplay
import com.nivak.player.domain.model.PlaybackUiState
import com.nivak.player.domain.model.QualityTier
import com.nivak.player.domain.model.Song
import com.nivak.player.ui.components.GlassOverlayCard
import com.nivak.player.ui.theme.NivakThemeTokens
import com.nivak.player.ui.theme.pressableScale
import com.nivak.player.ui.theme.rememberNivakHaptics
import com.nivak.player.util.FormatUtils
import androidx.compose.ui.res.painterResource
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class AudioOutputRoute(
    val deviceId: Int?,
    val name: String,
    val subtitle: String,
    val isBluetooth: Boolean,
    val isSpeaker: Boolean,
    val icon: ImageVector
)

internal data class AudioOutputRoutesSnapshot(
    val currentDevice: AudioOutputRoute,
    val phoneSpeaker: AudioOutputRoute,
    val externalDevices: List<AudioOutputRoute>
)

internal fun resolveAudioOutputRoutes(
    context: Context,
    preferredDeviceId: Int?
): AudioOutputRoutesSnapshot {
    val fallbackPhoneName = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Phone Speaker"
    val audioManager = runCatching {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }.getOrNull()
    val devices = runCatching {
        audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.toList().orEmpty()
    }.getOrDefault(emptyList())

    val speakerInfo = devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
    val phoneSpeaker = AudioOutputRoute(
        deviceId = speakerInfo?.id,
        name = "Phone speaker",
        subtitle = "$fallbackPhoneName · Built-in",
        isBluetooth = false,
        isSpeaker = true,
        icon = Icons.Rounded.Speaker
    )

    val externalRoutes = mutableListOf<AudioOutputRoute>()
    val seenKeys = mutableSetOf<String>()

    devices.forEach { dev ->
        val isBt = dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                (dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET || dev.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)) ||
            dev.type == AudioDeviceInfo.TYPE_HEARING_AID
        val isWired = dev.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            dev.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            dev.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
            dev.type == AudioDeviceInfo.TYPE_USB_DEVICE

        if (!isBt && !isWired) return@forEach

        val product = runCatching { dev.productName?.toString()?.trim() }.getOrNull()
            ?.takeIf { it.isNotBlank() }
        val label = product ?: if (isBt) "Bluetooth Audio" else "Wired Audio"
        val dedupeKey = "${dev.type}:$label"
        if (!seenKeys.add(dedupeKey)) return@forEach

        val typeSub = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                (dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET || dev.type == AudioDeviceInfo.TYPE_BLE_SPEAKER) ->
                "Bluetooth LE Audio"
            isBt -> "Bluetooth Audio"
            dev.type == AudioDeviceInfo.TYPE_USB_HEADSET || dev.type == AudioDeviceInfo.TYPE_USB_DEVICE ->
                "USB Audio"
            else -> "Wired Headphones"
        }

        externalRoutes += AudioOutputRoute(
            deviceId = dev.id,
            name = label,
            subtitle = typeSub,
            isBluetooth = isBt,
            isSpeaker = false,
            icon = if (isBt) Icons.Rounded.BluetoothAudio else Icons.Rounded.Headphones
        )
    }

    val matchedPreferred = if (preferredDeviceId != null) {
        when {
            phoneSpeaker.deviceId == preferredDeviceId -> phoneSpeaker
            else -> externalRoutes.firstOrNull { it.deviceId == preferredDeviceId }
        }
    } else null

    val currentDevice = matchedPreferred
        ?: externalRoutes.firstOrNull { it.isBluetooth }
        ?: externalRoutes.firstOrNull()
        ?: phoneSpeaker

    return AudioOutputRoutesSnapshot(
        currentDevice = currentDevice,
        phoneSpeaker = phoneSpeaker,
        externalDevices = externalRoutes
    )
}

internal fun resolveDeviceAudioHardwareInfo(
    context: Context,
    activeRoute: AudioOutputRoute
): DeviceAudioHardwareInfo {
    val audioManager = runCatching {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }.getOrNull() ?: return DeviceAudioHardwareInfo(deviceTypeLabel = activeRoute.subtitle)

    val mixerRate = runCatching {
        audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()
    }.getOrNull() ?: 0
    val framesPerBuf = runCatching {
        audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)?.toIntOrNull()
    }.getOrNull() ?: 0

    val devices = runCatching {
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.toList().orEmpty()
    }.getOrDefault(emptyList())
    val matchedDev = activeRoute.deviceId?.let { id -> devices.firstOrNull { it.id == id } }

    val rates = matchedDev?.sampleRates?.filter { it > 0 }?.distinct()?.sorted().orEmpty()
    val ratesLabel = if (rates.isNotEmpty()) {
        rates.take(5).joinToString(" / ") { AudioPipelineFormatter.formatSampleRate(it) }
    } else null

    return DeviceAudioHardwareInfo(
        mixerSampleRateHz = mixerRate.coerceAtLeast(0),
        framesPerBuffer = framesPerBuf.coerceAtLeast(0),
        deviceTypeLabel = activeRoute.subtitle,
        supportedRatesLabel = ratesLabel
    )
}

/**
 * Nivak-styled frosted-glass Audio Output sheet reusing [GlassOverlayCard]'s bouncy spring
 * open/absorb animation and background blur. Lists current device, phone speaker,
 * live Bluetooth/wired devices, "Connect new device", live media volume, and Audio Pipeline.
 */
@Composable
internal fun AudioOutputDialog(
    song: Song,
    playbackState: PlaybackUiState,
    dspSettings: AppSettings?,
    equalizerPresetNames: List<String>,
    anchorInRoot: Offset?,
    onSelectOutputDevice: (Int?) -> Unit,
    onRecordPipelineAnchor: (Offset) -> Unit,
    onOpenAudioPipeline: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val tokens = NivakThemeTokens.colors
    val haptics = rememberNivakHaptics()
    val audioManager = remember(context) {
        runCatching { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }.getOrNull()
    }

    var devicesVersion by remember { mutableIntStateOf(0) }
    DisposableEffect(audioManager) {
        if (audioManager == null) return@DisposableEffect onDispose {}
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                devicesVersion++
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                devicesVersion++
            }
        }
        runCatching { audioManager.registerAudioDeviceCallback(callback, null) }
        onDispose {
            runCatching { audioManager.unregisterAudioDeviceCallback(callback) }
        }
    }

    val routes = remember(context, devicesVersion, playbackState.preferredOutputDeviceId) {
        resolveAudioOutputRoutes(context, playbackState.preferredOutputDeviceId)
    }

    val maxVol = remember(audioManager) {
        runCatching { audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }.getOrNull()?.coerceAtLeast(1) ?: 1
    }
    var volFraction by remember {
        mutableStateOf(
            runCatching {
                audioManager?.let {
                    it.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol.toFloat()
                }
            }.getOrNull()?.coerceIn(0f, 1f) ?: 0.5f
        )
    }

    val pipelineStages = remember(
        song.id,
        playbackState.audioPipeline,
        dspSettings,
        equalizerPresetNames,
        routes.currentDevice.name
    ) {
        AudioPipelineFormatter.buildStages(
            song = song,
            telemetry = playbackState.audioPipeline,
            dspSettings = dspSettings,
            presetNames = equalizerPresetNames,
            outputDeviceName = routes.currentDevice.name
        )
    }
    val pipelinePreview = remember(pipelineStages) {
        val trackSummary = pipelineStages.firstOrNull()?.statusTag ?: AudioPipelineFormatter.UNKNOWN
        val outRate = playbackState.audioPipeline.sinkSampleRateHz
            .takeIf { it > 0 }
            ?.let { AudioPipelineFormatter.formatSampleRate(it) }
            ?: AudioPipelineFormatter.UNKNOWN
        "$trackSummary → $outRate"
    }

    val fgPrimary = if (tokens.isDark) Color.White else Color(0xFF111318)
    val fgSecondary = if (tokens.isDark) Color.White.copy(alpha = 0.70f) else Color(0xFF4B5260)
    val cardFill = if (tokens.isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.045f)
    val activeFill = tokens.accent.copy(alpha = if (tokens.isDark) 0.16f else 0.12f)
    val cardBorder = if (tokens.isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)
    val activeBorder = tokens.accent.copy(alpha = 0.48f)
    val iconPillBg = if (tokens.isDark) Color.White.copy(alpha = 0.13f) else Color.Black.copy(alpha = 0.06f)

    GlassOverlayCard(
        title = "Audio output",
        centeredHeader = false,
        showCloseButton = true,
        maxHeight = 560.dp,
        anchorInRoot = anchorInRoot,
        onDismiss = onDismiss
    ) { dismissAnimated ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Current active device
            SectionMiniLabel("CURRENT DEVICE", fgSecondary)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(activeFill)
                    .border(0.85.dp, activeBorder, RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(tokens.accent.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(routes.currentDevice.icon, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = routes.currentDevice.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = fgPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Playing here · ${routes.currentDevice.subtitle}",
                        style = MaterialTheme.typography.bodySmall,
                        color = fgSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(iconPillBg)
                        .pressableScale(pressedScale = 0.92f)
                        .clickable {
                            haptics.click()
                            openSystemMediaOutput(context)
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Switch",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = fgPrimary
                    )
                }
            }

            // 2. Phone speaker
            val isSpeakerSelected = routes.currentDevice.isSpeaker
            OutputDeviceRowCard(
                route = routes.phoneSpeaker,
                isSelected = isSpeakerSelected,
                cardFill = cardFill,
                activeFill = activeFill,
                cardBorder = cardBorder,
                activeBorder = activeBorder,
                iconPillBg = iconPillBg,
                fgPrimary = fgPrimary,
                fgSecondary = fgSecondary,
                accentColor = tokens.accent,
                onClick = {
                    haptics.tick()
                    if (routes.phoneSpeaker.deviceId != null) {
                        onSelectOutputDevice(routes.phoneSpeaker.deviceId)
                    } else {
                        openSystemMediaOutput(context)
                    }
                }
            )

            // 3. Bluetooth & External devices
            SectionMiniLabel("BLUETOOTH & CONNECTED DEVICES", fgSecondary)
            if (routes.externalDevices.isEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(cardFill.copy(alpha = 0.65f))
                        .border(0.75.dp, cardBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Bluetooth, contentDescription = null, tint = fgSecondary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "No Bluetooth devices connected",
                        style = MaterialTheme.typography.bodySmall,
                        color = fgSecondary
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    routes.externalDevices.forEach { device ->
                        val isSelected = routes.currentDevice.deviceId == device.deviceId &&
                            routes.currentDevice.name == device.name
                        OutputDeviceRowCard(
                            route = device,
                            isSelected = isSelected,
                            cardFill = cardFill,
                            activeFill = activeFill,
                            cardBorder = cardBorder,
                            activeBorder = activeBorder,
                            iconPillBg = iconPillBg,
                            fgPrimary = fgPrimary,
                            fgSecondary = fgSecondary,
                            accentColor = tokens.accent,
                            onClick = {
                                haptics.tick()
                                onSelectOutputDevice(device.deviceId)
                            }
                        )
                    }
                }
            }

            // 4. "Connect new device" -> System Bluetooth pairing / output chooser
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(cardFill)
                    .border(0.75.dp, cardBorder, RoundedCornerShape(18.dp))
                    .pressableScale(pressedScale = 0.97f)
                    .clickable {
                        haptics.click()
                        dismissAnimated()
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }.onFailure {
                            openSystemMediaOutput(context)
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(iconPillBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Bluetooth, contentDescription = null, tint = fgPrimary, modifier = Modifier.size(19.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Connect new device",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = fgPrimary
                    )
                    Text(
                        text = "Pair Bluetooth speakers or headphones",
                        style = MaterialTheme.typography.bodySmall,
                        color = fgSecondary
                    )
                }
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = fgSecondary, modifier = Modifier.size(20.dp))
            }

            // 5. Media Volume slider card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(cardFill)
                    .border(0.75.dp, cardBorder, RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Volume", tint = fgPrimary.copy(alpha = 0.85f), modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Slider(
                    value = volFraction,
                    onValueChange = {
                        volFraction = it
                        runCatching {
                            audioManager?.setStreamVolume(
                                AudioManager.STREAM_MUSIC,
                                (it * maxVol).roundToInt().coerceIn(0, maxVol),
                                0
                            )
                        }
                    },
                    track = { sliderState ->
                        SliderDefaults.Track(
                            sliderState = sliderState,
                            modifier = Modifier.height(6.dp),
                            thumbTrackGapSize = 0.dp,
                            colors = SliderDefaults.colors(
                                activeTrackColor = tokens.accent,
                                inactiveTrackColor = fgPrimary.copy(alpha = 0.20f)
                            )
                        )
                    },
                    thumb = { Spacer(modifier = Modifier.size(1.dp)) },
                    modifier = Modifier.weight(1f).height(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "${(volFraction * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = fgSecondary
                )
            }

            // 6. Audio Pipeline launcher row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        onRecordPipelineAnchor(coords.boundsInRoot().center)
                    }
                    .clip(RoundedCornerShape(18.dp))
                    .background(cardFill)
                    .border(0.75.dp, cardBorder, RoundedCornerShape(18.dp))
                    .pressableScale(pressedScale = 0.97f)
                    .clickable {
                        haptics.click()
                        dismissAnimated()
                        onOpenAudioPipeline()
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(tokens.accent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Audio Pipeline",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = fgPrimary
                    )
                    Text(
                        text = pipelinePreview,
                        style = MaterialTheme.typography.bodySmall,
                        color = fgSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = fgSecondary, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/**
 * Nivak-styled frosted-glass Audio Pipeline popup displaying the 5 live detailed stages
 * (`Track > Decoder > Resampler > DSP > Output`) along one unified continuous signal line
 * with a silky 60fps Gaussian pulse beam, smooth animated highlight bars, and full real
 * hardware/ExoPlayer/DSP specifications (falling back strictly to "Unknown" when unavailable).
 */
@Composable
internal fun AudioPipelineDialog(
    song: Song,
    playbackState: PlaybackUiState,
    dspSettings: AppSettings?,
    equalizerPresetNames: List<String>,
    anchorInRoot: Offset?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val tokens = NivakThemeTokens.colors
    val routes = remember(context, playbackState.preferredOutputDeviceId, playbackState.audioPipeline.audioSessionId) {
        resolveAudioOutputRoutes(context, playbackState.preferredOutputDeviceId)
    }
    val hardwareInfo = remember(context, routes.currentDevice) {
        resolveDeviceAudioHardwareInfo(context, routes.currentDevice)
    }

    val stages = remember(
        song.id,
        song.codec,
        song.sampleRateHz,
        song.bitDepth,
        song.bitrateKbps,
        song.contentUri,
        playbackState.audioPipeline,
        dspSettings,
        equalizerPresetNames,
        routes.currentDevice.name,
        hardwareInfo
    ) {
        AudioPipelineFormatter.buildStages(
            song = song,
            telemetry = playbackState.audioPipeline,
            dspSettings = dspSettings,
            presetNames = equalizerPresetNames,
            outputDeviceName = routes.currentDevice.name,
            hardwareInfo = hardwareInfo
        )
    }

    // Frame-locked continuous 60fps pulse phase (-0.18f .. 1.18f) so entry/exit & restarts never jump
    var pulsePhase by remember { mutableFloatStateOf(-0.2f) }
    LaunchedEffect(playbackState.isPlaying) {
        if (!playbackState.isPlaying) {
            pulsePhase = -0.2f
            return@LaunchedEffect
        }
        var lastNs = 0L
        if (pulsePhase < -0.18f || pulsePhase > 1.18f) pulsePhase = -0.18f
        while (true) {
            withFrameNanos { now ->
                val dt = if (lastNs == 0L) 0f else ((now - lastNs).coerceIn(0L, 64_000_000L) / 1_000_000_000f)
                lastNs = now
                // 2.65s smooth sweep across 1.36 phase span (-0.18 .. +1.18) -> no wrap snap
                var next = pulsePhase + (dt / 2.65f) * 1.36f
                if (next > 1.18f) next -= 1.36f
                pulsePhase = next
            }
        }
    }

    val fgPrimary = if (tokens.isDark) Color.White else Color(0xFF111318)
    val fgSecondary = if (tokens.isDark) Color.White.copy(alpha = 0.72f) else Color(0xFF4B5260)
    val fgMuted = if (tokens.isDark) Color.White.copy(alpha = 0.50f) else Color(0xFF6B7280)
    val cardFill = if (tokens.isDark) Color.White.copy(alpha = 0.075f) else Color.Black.copy(alpha = 0.045f)
    val cardBorder = if (tokens.isDark) Color.White.copy(alpha = 0.13f) else Color.Black.copy(alpha = 0.08f)
    val specCellFill = if (tokens.isDark) Color.Black.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.55f)
    val lineBaseColor = tokens.accent.copy(alpha = if (tokens.isDark) 0.24f else 0.20f)

    // Measure exact center-Y of each card in unified container space for seam-free signal drawing
    val nodeCentersY = remember(stages.size) {
        mutableStateListOf<Float>().apply { repeat(stages.size) { add(-1f) } }
    }

    GlassOverlayCard(
        title = "Audio Pipeline",
        subtitle = buildString {
            append(if (playbackState.isPlaying) "Signal active" else "Signal standby")
            val outHz = playbackState.audioPipeline.sinkSampleRateHz
            if (outHz > 0) append(" · ${AudioPipelineFormatter.formatSampleRate(outHz)}")
            if (playbackState.audioPipeline.audioSessionId > 0) append(" · Session #${playbackState.audioPipeline.audioSessionId}")
        },
        centeredHeader = false,
        showCloseButton = true,
        maxHeight = 620.dp,
        anchorInRoot = anchorInRoot,
        onDismiss = onDismiss
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                // One unified continuous vertical rail & glowing signal pulse across all 5 stages
                Canvas(
                    modifier = Modifier
                        .width(26.dp)
                        .matchParentSize()
                ) {
                    // matchParentSize expands Canvas across parent Box width; pin rail cleanly in left 26dp gutter
                    val cx = 13.dp.toPx()
                    val firstY = nodeCentersY.firstOrNull()?.takeIf { it > 0f } ?: return@Canvas
                    val lastY = nodeCentersY.lastOrNull()?.takeIf { it > firstY } ?: firstY
                    val trackSpan = (lastY - firstY).coerceAtLeast(1f)
                    val lineStrokePx = 2.6.dp.toPx()

                    // Continuous unbroken rail
                    drawLine(
                        color = lineBaseColor,
                        start = Offset(cx, firstY),
                        end = Offset(cx, lastY),
                        strokeWidth = lineStrokePx,
                        cap = StrokeCap.Round
                    )

                    val activePulseY = if (playbackState.isPlaying && pulsePhase >= -0.18f) {
                        firstY + trackSpan * pulsePhase
                    } else null

                    if (activePulseY != null) {
                        val edgeFade = when {
                            pulsePhase < 0f -> ((pulsePhase + 0.18f) / 0.18f).coerceIn(0f, 1f)
                            pulsePhase > 1f -> ((1.18f - pulsePhase) / 0.18f).coerceIn(0f, 1f)
                            else -> 1f
                        }
                        val tailPx = (trackSpan * 0.24f).coerceIn(48f, 150f)
                        val segStartY = (activePulseY - tailPx).coerceIn(firstY, lastY)
                        val segEndY = activePulseY.coerceIn(firstY, lastY)
                        if (segEndY > segStartY + 1f && edgeFade > 0.01f) {
                            drawLine(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        tokens.accent.copy(alpha = 0.72f * edgeFade),
                                        Color.White.copy(alpha = 0.92f * edgeFade)
                                    ),
                                    startY = segStartY,
                                    endY = segEndY
                                ),
                                start = Offset(cx, segStartY),
                                end = Offset(cx, segEndY),
                                strokeWidth = lineStrokePx * 1.45f,
                                cap = StrokeCap.Round
                            )
                        }
                        if (activePulseY in (firstY - 8f)..(lastY + 8f) && edgeFade > 0.02f) {
                            val clampedY = activePulseY.coerceIn(firstY, lastY)
                            val haloR = 11.dp.toPx()
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        tokens.accent.copy(alpha = 0.62f * edgeFade),
                                        Color.Transparent
                                    ),
                                    center = Offset(cx, clampedY),
                                    radius = haloR
                                ),
                                radius = haloR,
                                center = Offset(cx, clampedY)
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = 0.95f * edgeFade),
                                radius = 3.dp.toPx(),
                                center = Offset(cx, clampedY)
                            )
                        }
                    }

                    // Stage node circles
                    stages.forEachIndexed { idx, stage ->
                        val ny = nodeCentersY.getOrNull(idx)?.takeIf { it > 0f } ?: return@forEachIndexed
                        val isUnknown = stage.value == AudioPipelineFormatter.UNKNOWN
                        val glow = if (activePulseY != null) {
                            val distNorm = (activePulseY - ny) / (trackSpan / (stages.size - 1).coerceAtLeast(1) * 0.62f)
                            exp((-distNorm * distNorm).toDouble()).toFloat().coerceIn(0f, 1f)
                        } else 0f

                        if (glow > 0.01f) {
                            drawCircle(
                                color = tokens.accent.copy(alpha = 0.36f * glow),
                                radius = 6.5.dp.toPx() + 5.dp.toPx() * glow,
                                center = Offset(cx, ny)
                            )
                        }
                        val dotColor = if (isUnknown) fgMuted else lerp(tokens.accent, Color.White, 0.38f * glow)
                        val dotR = 4.3.dp.toPx() + 1.8.dp.toPx() * glow
                        drawCircle(color = dotColor, radius = dotR, center = Offset(cx, ny))
                        drawCircle(
                            color = lerp(fgPrimary.copy(alpha = 0.16f), Color.White, glow),
                            radius = dotR * 0.42f,
                            center = Offset(cx, ny)
                        )
                    }
                }

                // Vertical stack of 5 detailed stage cards
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val firstY = nodeCentersY.firstOrNull()?.takeIf { it > 0f } ?: 0f
                    val lastY = nodeCentersY.lastOrNull()?.takeIf { it > firstY } ?: firstY
                    val trackSpan = (lastY - firstY).coerceAtLeast(1f)
                    val activePulseY = if (playbackState.isPlaying && pulsePhase >= -0.18f && lastY > firstY) {
                        firstY + trackSpan * pulsePhase
                    } else null

                    stages.forEachIndexed { idx, stage ->
                        val ny = nodeCentersY.getOrNull(idx)?.takeIf { it > 0f }
                        val glow = if (activePulseY != null && ny != null) {
                            val step = trackSpan / (stages.size - 1).coerceAtLeast(1) * 0.62f
                            val d = (activePulseY - ny) / step
                            exp((-d * d).toDouble()).toFloat().coerceIn(0f, 1f)
                        } else 0f

                        DetailedPipelineStageCard(
                            stage = stage,
                            signalGlow = glow,
                            accentColor = tokens.accent,
                            fgPrimary = fgPrimary,
                            fgSecondary = fgSecondary,
                            fgMuted = fgMuted,
                            cardFill = cardFill,
                            cardBorder = cardBorder,
                            specCellFill = specCellFill,
                            modifier = Modifier.onGloballyPositioned { coords ->
                                val center = coords.positionInParent().y + coords.size.height * 0.5f
                                if (idx in nodeCentersY.indices && abs(nodeCentersY[idx] - center) > 0.5f) {
                                    nodeCentersY[idx] = center
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailedPipelineStageCard(
    stage: PipelineStageDisplay,
    signalGlow: Float,
    accentColor: Color,
    fgPrimary: Color,
    fgSecondary: Color,
    fgMuted: Color,
    cardFill: Color,
    cardBorder: Color,
    specCellFill: Color,
    modifier: Modifier = Modifier
) {
    val isUnknown = stage.value == AudioPipelineFormatter.UNKNOWN
    val cardBg = lerp(cardFill, accentColor.copy(alpha = 0.14f), signalGlow * 0.65f)
    val borderColor = lerp(cardBorder, accentColor.copy(alpha = 0.62f), signalGlow)
    val barBaseColor = if (isUnknown) fgMuted.copy(alpha = 0.35f) else accentColor

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(0.85.dp, borderColor, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Smoothly interpolated left vertical highlight bar next to the stage header & summary
                Canvas(
                    modifier = Modifier
                        .width(4.dp)
                        .height(34.dp)
                ) {
                    val activeFrac = (0.48f + 0.52f * signalGlow).coerceIn(0.45f, 1f)
                    val barH = size.height * activeFrac
                    val topY = (size.height - barH) * 0.5f
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                barBaseColor.copy(alpha = 0.30f + 0.55f * signalGlow),
                                lerp(barBaseColor, Color.White, 0.38f * signalGlow).copy(alpha = 0.52f + 0.48f * signalGlow),
                                barBaseColor.copy(alpha = 0.30f + 0.55f * signalGlow)
                            ),
                            startY = topY,
                            endY = topY + barH
                        ),
                        topLeft = Offset(0f, topY),
                        size = androidx.compose.ui.geometry.Size(size.width, barH),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.width * 0.5f)
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stage.title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = fgPrimary
                            )
                            if (stage.subtitle.isNotBlank()) {
                                Text(
                                    text = stage.subtitle,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = fgMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (stage.statusTag == AudioPipelineFormatter.UNKNOWN) {
                                        fgSecondary.copy(alpha = 0.14f)
                                    } else {
                                        lerp(
                                            accentColor.copy(alpha = 0.18f),
                                            accentColor.copy(alpha = 0.34f),
                                            signalGlow
                                        )
                                    }
                                )
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = stage.statusTag,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                fontWeight = FontWeight.SemiBold,
                                color = if (stage.statusTag == AudioPipelineFormatter.UNKNOWN) fgSecondary else accentColor
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stage.value,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = if (isUnknown) fgSecondary else fgPrimary.copy(alpha = 0.92f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (stage.specs.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(specCellFill)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    stage.specs.forEach { (label, metric) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                color = fgMuted,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = metric,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = if (metric == AudioPipelineFormatter.UNKNOWN) fgMuted else fgPrimary.copy(alpha = 0.90f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OutputDeviceRowCard(
    route: AudioOutputRoute,
    isSelected: Boolean,
    cardFill: Color,
    activeFill: Color,
    cardBorder: Color,
    activeBorder: Color,
    iconPillBg: Color,
    fgPrimary: Color,
    fgSecondary: Color,
    accentColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (isSelected) activeFill else cardFill)
            .border(0.8.dp, if (isSelected) activeBorder else cardBorder, RoundedCornerShape(18.dp))
            .pressableScale(pressedScale = 0.97f)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(if (isSelected) accentColor.copy(alpha = 0.22f) else iconPillBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = route.icon,
                contentDescription = null,
                tint = if (isSelected) accentColor else fgPrimary,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = route.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = fgPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = route.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = fgSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isSelected) {
            Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = accentColor, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun SectionMiniLabel(text: String, color: Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 10.5.sp,
            letterSpacing = 0.9.sp,
            fontWeight = FontWeight.SemiBold
        ),
        color = color.copy(alpha = 0.85f),
        modifier = Modifier.padding(start = 4.dp, top = 2.dp)
    )
}

@Composable
internal fun AudioQualityDialog(
    song: Song,
    playbackState: PlaybackUiState,
    dspSettings: AppSettings?,
    anchorInRoot: Offset?,
    onOpenAudioPipeline: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val tokens = NivakThemeTokens.colors
    val haptics = rememberNivakHaptics()
    val quality = song.qualityInfo
    val telemetry = playbackState.audioPipeline
    val hardwareInfo = remember(playbackState.preferredOutputDeviceId, playbackState.isPlaying) {
        val routes = resolveAudioOutputRoutes(context, playbackState.preferredOutputDeviceId)
        resolveDeviceAudioHardwareInfo(context, routes.currentDevice)
    }
    val activeRoute = remember(playbackState.preferredOutputDeviceId, playbackState.isPlaying) {
        resolveAudioOutputRoutes(context, playbackState.preferredOutputDeviceId).currentDevice
    }

    val fgPrimary = if (tokens.isDark) Color.White else Color(0xFF111318)
    val fgSecondary = if (tokens.isDark) Color.White.copy(alpha = 0.72f) else Color(0xFF4B5260)
    val fgMuted = if (tokens.isDark) Color.White.copy(alpha = 0.52f) else Color(0xFF6B7280)
    val cardFill = if (tokens.isDark) Color.White.copy(alpha = 0.075f) else Color.Black.copy(alpha = 0.045f)
    val cardBorder = if (tokens.isDark) Color.White.copy(alpha = 0.13f) else Color.Black.copy(alpha = 0.08f)
    val pillFill = if (tokens.isDark) Color.Black.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.65f)

    val sourceLabel = remember(song.id, song.folderName, song.contentUri) {
        when {
            song.contentUri.startsWith("tdlib://") -> "Telegram Cloud"
            song.id < 0L -> song.folderName.ifBlank { "YouTube Music" }
            else -> "Local Device"
        }
    }
    val effSampleRate = telemetry.inputSampleRateHz.takeIf { it > 0 } ?: song.sampleRateHz
    val effBitDepth = telemetry.inputBitDepth.takeIf { it > 0 } ?: song.bitDepth
    val effBitrate = (telemetry.inputBitrateBps / 1000).takeIf { it > 0 } ?: song.bitrateKbps
    val effChannels = telemetry.inputChannelCount.takeIf { it > 0 } ?: 2
    val effCodec = quality.codecDisplay.ifBlank { telemetry.inputMimeType ?: "PCM" }

    val channelText = when (effChannels) {
        1 -> "Mono (1 ch)"
        2 -> "Stereo (2 ch)"
        6 -> "5.1 Surround (6 ch)"
        8 -> "7.1 Surround (8 ch)"
        else -> "$effChannels ch"
    }
    val sizeOrTypeText = when {
        song.fileSizeBytes > 0L -> FormatUtils.formatFileSize(song.fileSizeBytes)
        song.id < 0L && quality.isLossless -> "Lossless Stream"
        song.id < 0L -> "Online Stream"
        else -> "Local File"
    }
    val precisionLabel = when (dspSettings?.outputPrecisionMode) {
        OutputPrecisionMode.FLOAT_32 -> "32-bit Float"
        else -> "16-bit PCM"
    }

    GlassOverlayCard(
        title = "Audio Quality",
        subtitle = "${quality.badgeLabel} · ${song.title}",
        centeredHeader = false,
        showCloseButton = true,
        maxHeight = 560.dp,
        anchorInRoot = anchorInRoot,
        onDismiss = onDismiss
    ) { dismissAnimated ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(cardFill)
                    .border(0.8.dp, cardBorder, RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(pillFill),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_lossless),
                        contentDescription = null,
                        tint = when (quality.tier) {
                            QualityTier.HI_RES_LOSSLESS -> fgPrimary
                            QualityTier.HIGH -> lerp(fgPrimary, Color(0xFF93C5FD), 0.35f)
                            QualityTier.ENHANCED -> lerp(fgPrimary, Color(0xFFC4B5FD), 0.35f)
                            else -> fgSecondary
                        },
                        modifier = Modifier.size(width = 22.dp, height = 13.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = quality.badgeLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = fgPrimary
                    )
                    Text(
                        text = buildString {
                            append(sourceLabel)
                            if (quality.detailText.isNotBlank()) append(" · ${quality.detailText}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = fgSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(cardFill)
                    .border(0.8.dp, cardBorder, RoundedCornerShape(18.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QualitySpecTile("Codec", effCodec, pillFill, fgMuted, fgPrimary, Modifier.weight(1f))
                    QualitySpecTile(
                        "Sample Rate",
                        if (effSampleRate > 0) FormatUtils.formatSampleRate(effSampleRate) else "48.0 kHz",
                        pillFill, fgMuted, fgPrimary, Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QualitySpecTile(
                        "Bit Depth",
                        if (effBitDepth > 0) "$effBitDepth-bit" else if (quality.isLossless) "16-bit" else "Dynamic",
                        pillFill, fgMuted, fgPrimary, Modifier.weight(1f)
                    )
                    QualitySpecTile(
                        "Bitrate",
                        if (effBitrate > 0) "$effBitrate kbps" else "Variable",
                        pillFill, fgMuted, fgPrimary, Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QualitySpecTile("Channels", channelText, pillFill, fgMuted, fgPrimary, Modifier.weight(1f))
                    QualitySpecTile("Source Type", sizeOrTypeText, pillFill, fgMuted, fgPrimary, Modifier.weight(1f))
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(cardFill)
                    .border(0.8.dp, cardBorder, RoundedCornerShape(18.dp))
                    .pressableScale(pressedScale = 0.97f)
                    .clickable {
                        haptics.click()
                        dismissAnimated()
                        onOpenAudioPipeline()
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(pillFill),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.GraphicEq, null, tint = fgPrimary, modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Audio Pipeline",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = fgPrimary
                    )
                    Text(
                        text = buildString {
                            append(activeRoute.name)
                            append(" · ")
                            append(precisionLabel)
                            if (hardwareInfo.mixerSampleRateHz > 0) {
                                append(" · ${AudioPipelineFormatter.formatSampleRate(hardwareInfo.mixerSampleRateHz)}")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = fgSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(Icons.Rounded.ChevronRight, null, tint = fgMuted, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun QualitySpecTile(
    label: String,
    value: String,
    bg: Color,
    labelColor: Color,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = labelColor,
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun openSystemMediaOutput(context: Context) {
    val mediaOutputIntent = Intent("com.android.settings.panel.action.MEDIA_OUTPUT").apply {
        putExtra("com.android.settings.panel.extra.PACKAGE_NAME", context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val opened = runCatching { context.startActivity(mediaOutputIntent); true }.getOrDefault(false)
    if (!opened) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
