package com.nivak.player.domain.model

import java.util.Locale

data class DeviceAudioHardwareInfo(
    val mixerSampleRateHz: Int = 0,
    val framesPerBuffer: Int = 0,
    val deviceTypeLabel: String? = null,
    val supportedRatesLabel: String? = null,
    val supportedEncodingsLabel: String? = null
)

data class PipelineStageDisplay(
    val title: String,
    val value: String,
    val statusTag: String,
    val subtitle: String = "",
    val specs: List<Pair<String, String>> = emptyList()
)

/**
 * Formats real ExoPlayer / DSP / AudioManager values into the 5-stage pipeline display
 * (`Track > Decoder > Resampler > DSP > Output`). Never invents values; missing telemetry
 * renders strictly as "Unknown".
 */
object AudioPipelineFormatter {

    const val UNKNOWN = "Unknown"

    fun buildStages(
        song: Song?,
        telemetry: AudioPipelineTelemetry,
        dspSettings: AppSettings?,
        presetNames: List<String> = emptyList(),
        outputDeviceName: String? = null,
        hardwareInfo: DeviceAudioHardwareInfo? = null
    ): List<PipelineStageDisplay> {
        return listOf(
            buildTrackStage(song, telemetry),
            buildDecoderStage(song, telemetry),
            buildResamplerStage(song, telemetry, hardwareInfo),
            buildDspStage(telemetry, dspSettings, presetNames),
            buildOutputStage(telemetry, outputDeviceName, hardwareInfo)
        )
    }

    private fun buildTrackStage(song: Song?, telemetry: AudioPipelineTelemetry): PipelineStageDisplay {
        val codec = mimeToCodecLabel(telemetry.inputMimeType)
            ?: song?.codec?.trim()?.takeIf { it.isNotBlank() && !it.equals(UNKNOWN, ignoreCase = true) }
        val sampleRateHz = telemetry.inputSampleRateHz.takeIf { it > 0 }
            ?: song?.sampleRateHz?.takeIf { it > 0 }
            ?: 0
        val bitDepth = telemetry.inputBitDepth.takeIf { it > 0 }
            ?: song?.bitDepth?.takeIf { it > 0 }
            ?: 0
        val bitrateKbps = (telemetry.inputBitrateBps / 1000).takeIf { it > 0 }
            ?: song?.bitrateKbps?.takeIf { it > 0 }
            ?: 0
        val channels = channelLabel(telemetry.inputChannelCount)

        val parts = buildList {
            if (codec != null) add(codec)
            if (bitDepth > 0) add("${bitDepth}-bit")
            if (sampleRateHz > 0) add(formatSampleRate(sampleRateHz))
            channels?.let { add(it) }
            if (bitrateKbps > 0) add("${bitrateKbps} kbps")
        }

        val value = if (parts.isEmpty()) UNKNOWN else parts.joinToString(" · ")
        val tag = when {
            parts.isEmpty() -> UNKNOWN
            song?.isLossless == true -> "Lossless"
            codec != null -> codec
            else -> "Input"
        }
        val origin = when {
            song == null -> UNKNOWN
            song.contentUri.startsWith("tdlib://") || song.folderPath.startsWith("tdlib://") -> "Telegram TDLib"
            song.folderName.equals("YouTube Music", ignoreCase = true) ||
                song.contentUri.startsWith("nivak-stream://") ||
                song.folderPath.startsWith("ytmusic://") -> "YouTube Music"
            song.folderPath.startsWith("bitchord://") -> song.folderName.ifBlank { "Addon Stream" }
            song.contentUri.startsWith("http") -> song.folderName.ifBlank { "Online Stream" }
            else -> "Local Storage"
        }
        val specs = if (song == null && parts.isEmpty()) emptyList() else listOf(
            "Codec" to (codec ?: UNKNOWN),
            "Sample Rate" to if (sampleRateHz > 0) "${sampleRateHz} Hz" else UNKNOWN,
            "Depth / Rate" to buildList {
                if (bitDepth > 0) add("${bitDepth}-bit")
                if (bitrateKbps > 0) add("${bitrateKbps} kbps")
            }.joinToString(" · ").ifBlank { UNKNOWN },
            "Channels" to (channels ?: UNKNOWN),
            "Source" to origin
        )
        return PipelineStageDisplay(
            title = "Track",
            value = value,
            statusTag = tag,
            subtitle = "Source bitstream & container",
            specs = specs
        )
    }

    private fun buildDecoderStage(song: Song?, telemetry: AudioPipelineTelemetry): PipelineStageDisplay {
        val name = telemetry.decoderName?.trim()?.takeIf { it.isNotBlank() }
        val mime = telemetry.inputMimeType?.trim()?.takeIf { it.isNotBlank() }
        if (name == null && mime == null) {
            return PipelineStageDisplay(
                title = "Decoder",
                value = UNKNOWN,
                statusTag = UNKNOWN,
                subtitle = "MediaCodec / FFmpeg extractor",
                specs = emptyList()
            )
        }
        val tag = when {
            name == null -> "Pending"
            name.contains("c2.", ignoreCase = true) -> "Codec2"
            name.contains("omx.", ignoreCase = true) -> "OpenMAX"
            name.contains("ffmpeg", ignoreCase = true) -> "FFmpeg"
            else -> "Active"
        }
        val backend = when {
            name == null -> UNKNOWN
            name.contains("c2.android", ignoreCase = true) -> "Android Codec2 SW"
            name.contains("c2.", ignoreCase = true) -> "Vendor Codec2 HW/DSP"
            name.contains("ffmpeg", ignoreCase = true) -> "Media3 FFmpeg Ext"
            name.contains("omx.", ignoreCase = true) -> "OpenMAX IL"
            else -> "Media3 AudioDecoder"
        }
        val decodedRate = telemetry.inputSampleRateHz.takeIf { it > 0 }
            ?: song?.sampleRateHz?.takeIf { it > 0 }
            ?: 0
        val specs = listOf(
            "Decoder" to (name ?: UNKNOWN),
            "Backend" to backend,
            "MIME Type" to (mime ?: UNKNOWN),
            "PCM Target" to buildList {
                if (telemetry.inputBitDepth > 0) add("${telemetry.inputBitDepth}-bit")
                if (decodedRate > 0) add(formatSampleRate(decodedRate))
                channelLabel(telemetry.inputChannelCount)?.let { add(it) }
            }.joinToString(" · ").ifBlank { UNKNOWN }
        )
        return PipelineStageDisplay(
            title = "Decoder",
            value = name ?: (mime ?: UNKNOWN),
            statusTag = tag,
            subtitle = "MediaCodec / FFmpeg pipeline",
            specs = specs
        )
    }

    private fun buildResamplerStage(
        song: Song?,
        telemetry: AudioPipelineTelemetry,
        hardwareInfo: DeviceAudioHardwareInfo?
    ): PipelineStageDisplay {
        val inHz = telemetry.inputSampleRateHz.takeIf { it > 0 } ?: song?.sampleRateHz?.takeIf { it > 0 } ?: 0
        val outHz = telemetry.sinkSampleRateHz
        val mixerRate = hardwareInfo?.mixerSampleRateHz?.takeIf { it > 0 } ?: 0
        val stage = when {
            inHz > 0 && outHz > 0 && inHz != outHz -> PipelineStageDisplay(
                title = "Resampler",
                value = "${formatSampleRate(inHz)} → ${formatSampleRate(outHz)}",
                statusTag = "Resampling",
                subtitle = "Sample-rate conversion active"
            )
            inHz > 0 && outHz > 0 && telemetry.sinkOffload -> PipelineStageDisplay(
                title = "Resampler",
                value = "${formatSampleRate(inHz)} · Direct offload",
                statusTag = "Offload",
                subtitle = "Bypassed mixer · Hardware offload"
            )
            inHz > 0 && outHz > 0 -> PipelineStageDisplay(
                title = "Resampler",
                value = "${formatSampleRate(inHz)} → ${formatSampleRate(outHz)} (Matched)",
                statusTag = "Direct",
                subtitle = "1:1 clock-matched path"
            )
            outHz > 0 -> PipelineStageDisplay(
                title = "Resampler",
                value = "Sink ${formatSampleRate(outHz)}",
                statusTag = "Active",
                subtitle = "AudioFlinger output clock"
            )
            else -> PipelineStageDisplay(
                title = "Resampler",
                value = UNKNOWN,
                statusTag = UNKNOWN,
                subtitle = "AudioFlinger sample-rate conversion"
            )
        }
        val specs = if (stage.value == UNKNOWN && mixerRate <= 0) emptyList() else listOf(
            "Input Clock" to if (inHz > 0) formatSampleRate(inHz) else UNKNOWN,
            "Sink Clock" to if (outHz > 0) formatSampleRate(outHz) else UNKNOWN,
            "HAL Native" to if (mixerRate > 0) formatSampleRate(mixerRate) else UNKNOWN,
            "Path Mode" to when {
                telemetry.sinkOffload -> "Direct Offload"
                inHz > 0 && outHz > 0 && inHz == outHz -> "Bit-Matched (1:1)"
                inHz > 0 && outHz > 0 -> "SRC Active"
                else -> UNKNOWN
            }
        )
        return stage.copy(specs = specs)
    }

    private fun buildDspStage(
        telemetry: AudioPipelineTelemetry,
        settings: AppSettings?,
        presetNames: List<String>
    ): PipelineStageDisplay {
        if (telemetry.audioSessionId <= 0) {
            return PipelineStageDisplay(
                title = "DSP",
                value = UNKNOWN,
                statusTag = UNKNOWN,
                subtitle = "Android AudioEffect session"
            )
        }
        val activeEffects = buildList {
            if (settings?.equalizerEnabled == true) {
                val presetName = presetNames.getOrNull(settings.equalizerPresetIndex)
                    ?: if (settings.equalizerBandLevelsMb.isNotEmpty()) "Custom EQ" else "EQ"
                add(presetName)
                if (settings.bassBoostStrength > 0) add("Bass ${(settings.bassBoostStrength / 10)}%")
                if (settings.virtualizerStrength > 0) add("Spatial ${(settings.virtualizerStrength / 10)}%")
            }
        }
        val eqLabel = when {
            settings?.equalizerEnabled != true -> "Off (Bypass)"
            else -> presetNames.getOrNull(settings.equalizerPresetIndex)
                ?: if (settings.equalizerBandLevelsMb.isNotEmpty()) "Custom (${settings.equalizerBandLevelsMb.size} bands)" else "Enabled"
        }
        val bassStr = if (settings?.equalizerEnabled == true && settings.bassBoostStrength > 0) "${settings.bassBoostStrength / 10}%" else "Off"
        val spatialStr = if (settings?.equalizerEnabled == true && settings.virtualizerStrength > 0) "${settings.virtualizerStrength / 10}%" else "Off"
        val specs = listOf(
            "Session ID" to "#${telemetry.audioSessionId}",
            "Equalizer" to eqLabel,
            "Bass Boost" to bassStr,
            "Spatializer" to spatialStr
        )
        return if (activeEffects.isEmpty()) {
            PipelineStageDisplay(
                title = "DSP",
                value = "Bypass · Session #${telemetry.audioSessionId}",
                statusTag = "Bypass",
                subtitle = "Uncolored direct signal",
                specs = specs
            )
        } else {
            PipelineStageDisplay(
                title = "DSP",
                value = "${activeEffects.joinToString(" · ")} · Session #${telemetry.audioSessionId}",
                statusTag = "Active",
                subtitle = "Real-time AudioEffect chain",
                specs = specs
            )
        }
    }

    private fun buildOutputStage(
        telemetry: AudioPipelineTelemetry,
        outputDeviceName: String?,
        hardwareInfo: DeviceAudioHardwareInfo?
    ): PipelineStageDisplay {
        val device = outputDeviceName?.trim()?.takeIf { it.isNotBlank() }
        val encoding = telemetry.sinkEncodingLabel?.trim()?.takeIf { it.isNotBlank() }
        val rate = telemetry.sinkSampleRateHz.takeIf { it > 0 }?.let { formatSampleRate(it) }
        val ch = channelLabel(telemetry.sinkChannelCount)

        val formatParts = buildList {
            if (encoding != null) add(encoding)
            if (rate != null) add(rate)
            if (ch != null) add(ch)
            if (telemetry.sinkOffload) add("Offload")
        }

        val value = when {
            device != null && formatParts.isNotEmpty() -> "$device · ${formatParts.joinToString(" · ")}"
            formatParts.isNotEmpty() -> formatParts.joinToString(" · ")
            device != null -> "$device · $UNKNOWN"
            else -> UNKNOWN
        }
        val tag = when {
            formatParts.isNotEmpty() && telemetry.sinkOffload -> "Offload"
            formatParts.isNotEmpty() -> "Live"
            else -> UNKNOWN
        }
        val bufferText = buildList {
            if (telemetry.sinkBufferSizeBytes > 0) {
                val kb = telemetry.sinkBufferSizeBytes / 1024f
                add(if (kb >= 1f) String.format(Locale.US, "%.1f KB", kb) else "${telemetry.sinkBufferSizeBytes} B")
            }
            if ((hardwareInfo?.framesPerBuffer ?: 0) > 0) {
                add("${hardwareInfo!!.framesPerBuffer} frames")
            }
        }.joinToString(" · ").ifBlank { UNKNOWN }

        val specs = if (value == UNKNOWN && hardwareInfo == null) emptyList() else listOf(
            "Endpoint" to (device ?: UNKNOWN),
            "Route Type" to (hardwareInfo?.deviceTypeLabel ?: UNKNOWN),
            "Sink Format" to formatParts.joinToString(" · ").ifBlank { UNKNOWN },
            "Buffer" to bufferText,
            "HW Rates" to (hardwareInfo?.supportedRatesLabel ?: UNKNOWN)
        )
        return PipelineStageDisplay(
            title = "Output",
            value = value,
            statusTag = tag,
            subtitle = "AudioTrack HAL & physical sink",
            specs = specs
        )
    }

    fun formatSampleRate(hz: Int): String {
        if (hz <= 0) return UNKNOWN
        val khz = hz / 1000.0
        return if (hz % 1000 == 0) {
            "${hz / 1000} kHz"
        } else {
            String.format(Locale.US, "%.1f kHz", khz)
        }
    }

    fun mimeToCodecLabel(mimeType: String?): String? {
        val m = mimeType?.trim()?.lowercase(Locale.US) ?: return null
        return when {
            m.contains("flac") -> "FLAC"
            m.contains("alac") -> "ALAC"
            m.contains("opus") -> "Opus"
            m.contains("vorbis") -> "Vorbis"
            m.contains("mpeg") || m.contains("mp3") -> "MP3"
            m.contains("mp4a") || m.contains("aac") -> "AAC"
            m.contains("ac3") -> "AC3"
            m.contains("eac3") -> "E-AC3"
            m.contains("raw") || m.contains("pcm") -> "PCM"
            m.startsWith("audio/") -> m.removePrefix("audio/").uppercase(Locale.US)
            else -> null
        }
    }

    private fun channelLabel(channels: Int): String? = when (channels) {
        1 -> "Mono"
        2 -> "Stereo"
        in 3..16 -> "${channels}ch"
        else -> null
    }
}
