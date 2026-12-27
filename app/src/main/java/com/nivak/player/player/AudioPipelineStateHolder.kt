package com.nivak.player.player

import android.media.AudioFormat
import androidx.media3.common.C
import com.nivak.player.domain.model.AudioPipelineTelemetry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Shared singleton exposing live ExoPlayer audio pipeline telemetry and user-selected
 * preferred audio output device across MusicService and PlaybackController.
 */
@Singleton
class AudioPipelineStateHolder @Inject constructor() {

    private val _telemetry = MutableStateFlow(AudioPipelineTelemetry())
    val telemetry: StateFlow<AudioPipelineTelemetry> = _telemetry.asStateFlow()

    private val _preferredOutputDeviceId = MutableStateFlow<Int?>(null)
    val preferredOutputDeviceId: StateFlow<Int?> = _preferredOutputDeviceId.asStateFlow()

    private val _isPhoneSpeakerActive = MutableStateFlow(true)
    val isPhoneSpeakerActive: StateFlow<Boolean> = _isPhoneSpeakerActive.asStateFlow()

    private val _activeRouteLabel = MutableStateFlow("Phone speaker")
    val activeRouteLabel: StateFlow<String> = _activeRouteLabel.asStateFlow()

    private val _floatOutputConfigured = MutableStateFlow(false)
    val floatOutputConfigured: StateFlow<Boolean> = _floatOutputConfigured.asStateFlow()

    fun updateAudioRouteInfo(isPhoneSpeaker: Boolean, routeLabel: String) {
        _isPhoneSpeakerActive.value = isPhoneSpeaker
        if (routeLabel.isNotBlank()) _activeRouteLabel.value = routeLabel
    }

    fun updateFloatOutputConfigured(enabled: Boolean) {
        _floatOutputConfigured.value = enabled
    }

    fun setSnapshot(snapshot: AudioPipelineTelemetry) {
        _telemetry.value = snapshot
    }

    fun updateInputFormat(
        mimeType: String?,
        sampleRateHz: Int,
        channelCount: Int,
        pcmEncoding: Int,
        bitrateBps: Int
    ) {
        val bitDepth = pcmEncodingBitDepth(pcmEncoding)
        _telemetry.update {
            it.copy(
                inputMimeType = mimeType?.takeIf { m -> m.isNotBlank() },
                inputSampleRateHz = sampleRateHz.coerceAtLeast(0),
                inputChannelCount = channelCount.coerceAtLeast(0),
                inputBitDepth = bitDepth,
                inputBitrateBps = bitrateBps.coerceAtLeast(0)
            )
        }
    }

    fun updateDecoder(decoderName: String?) {
        _telemetry.update {
            it.copy(decoderName = decoderName?.takeIf { name -> name.isNotBlank() })
        }
    }

    fun updateAudioTrack(
        sampleRateHz: Int,
        encoding: Int,
        channelConfig: Int,
        offload: Boolean,
        bufferSizeBytes: Int
    ) {
        _telemetry.update {
            it.copy(
                sinkSampleRateHz = sampleRateHz.coerceAtLeast(0),
                sinkEncodingLabel = audioTrackEncodingLabel(encoding),
                sinkChannelCount = channelConfigToCount(channelConfig),
                sinkOffload = offload,
                sinkBufferSizeBytes = bufferSizeBytes.coerceAtLeast(0)
            )
        }
    }

    fun clearAudioTrack() {
        _telemetry.update {
            it.copy(
                sinkSampleRateHz = 0,
                sinkEncodingLabel = null,
                sinkChannelCount = 0,
                sinkOffload = false,
                sinkBufferSizeBytes = 0
            )
        }
    }

    fun updateSessionId(sessionId: Int) {
        _telemetry.update {
            it.copy(audioSessionId = sessionId.coerceAtLeast(0))
        }
    }

    fun resetTrackTelemetry(keepSessionId: Boolean = true) {
        _telemetry.update { prev ->
            AudioPipelineTelemetry(
                audioSessionId = if (keepSessionId) prev.audioSessionId else 0
            )
        }
    }

    fun selectPreferredDevice(deviceId: Int?) {
        _preferredOutputDeviceId.value = deviceId
    }

    companion object {
        fun pcmEncodingBitDepth(encoding: Int): Int = when (encoding) {
            AudioFormat.ENCODING_PCM_8BIT -> 8
            AudioFormat.ENCODING_PCM_16BIT,
            C.ENCODING_PCM_16BIT_BIG_ENDIAN -> 16
            AudioFormat.ENCODING_PCM_24BIT_PACKED,
            C.ENCODING_PCM_24BIT,
            C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 24
            AudioFormat.ENCODING_PCM_32BIT,
            AudioFormat.ENCODING_PCM_FLOAT,
            C.ENCODING_PCM_32BIT,
            C.ENCODING_PCM_32BIT_BIG_ENDIAN -> 32
            else -> 0
        }

        fun audioTrackEncodingLabel(encoding: Int): String? = when (encoding) {
            AudioFormat.ENCODING_PCM_8BIT -> "8-bit PCM"
            AudioFormat.ENCODING_PCM_16BIT,
            C.ENCODING_PCM_16BIT_BIG_ENDIAN -> "16-bit PCM"
            AudioFormat.ENCODING_PCM_24BIT_PACKED,
            C.ENCODING_PCM_24BIT,
            C.ENCODING_PCM_24BIT_BIG_ENDIAN -> "24-bit PCM"
            AudioFormat.ENCODING_PCM_32BIT,
            C.ENCODING_PCM_32BIT,
            C.ENCODING_PCM_32BIT_BIG_ENDIAN -> "32-bit PCM"
            AudioFormat.ENCODING_PCM_FLOAT -> "32-bit Float"
            AudioFormat.ENCODING_MP3 -> "MP3 Offload"
            AudioFormat.ENCODING_AAC_LC,
            AudioFormat.ENCODING_AAC_HE_V1,
            AudioFormat.ENCODING_AAC_HE_V2 -> "AAC Offload"
            AudioFormat.ENCODING_AC3 -> "AC3"
            AudioFormat.ENCODING_E_AC3 -> "E-AC3"
            AudioFormat.ENCODING_OPUS -> "Opus Offload"
            else -> null
        }

        fun channelConfigToCount(channelConfig: Int): Int {
            if (channelConfig <= 0) return 0
            // Android channelOut masks encode speakers as a bitmask; e.g. CHANNEL_OUT_STEREO (12) has 2 bits set
            return when (channelConfig) {
                AudioFormat.CHANNEL_OUT_MONO -> 1
                AudioFormat.CHANNEL_OUT_STEREO -> 2
                else -> Integer.bitCount(channelConfig).coerceIn(1, 16)
            }
        }
    }
}
