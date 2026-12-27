package com.nivak.player.player.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Clean-room per-player DSP loudness normalization + peak limiter.
 *
 * When a track's YouTube ReplayGain (`loudnessDb`) is available, applies exact smoothed gain
 * toward -14 LUFS; otherwise uses an ultra-gentle slow RMS envelope leveler so quiet tracks
 * and hot masters stay consistent without audible pumping.
 */
@UnstableApi
class NivakLoudnessAudioProcessor : BaseAudioProcessor() {

    @Volatile
    var enabled: Boolean = false

    @Volatile
    var disableOnPhoneSpeaker: Boolean = true

    @Volatile
    var isPhoneSpeakerRoute: Boolean = false

    @Volatile
    var bitPerfectBypass: Boolean = false

    @Volatile
    var mediaId: String? = null

    @Volatile
    var knownGainProvider: (String?) -> Float? = { null }

    @Volatile
    var blendTrim: Float = 1f

    private var currentGain = 1f
    private var currentTrim = 1f
    private var limiterReduction = 1f
    private var rmsEnergySq = 0.04f
    private var glideCoeff = 0.002f
    private var rmsAttackCoeff = 0.0005f
    private var releaseCoeff = 0.999f

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val encoding = inputAudioFormat.encoding
        if (encoding != C.ENCODING_PCM_16BIT && encoding != C.ENCODING_PCM_FLOAT) {
            throw UnhandledAudioFormatException(inputAudioFormat)
        }
        val sr = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        glideCoeff = (1.0 - exp(-1.0 / (sr * 0.25))).toFloat()
        rmsAttackCoeff = (1.0 - exp(-1.0 / (sr * 0.85))).toFloat()
        releaseCoeff = exp(-1.0 / (sr * 0.14)).toFloat()
        return inputAudioFormat
    }

    override fun isActive(): Boolean {
        val normActive = enabled && !(disableOnPhoneSpeaker && isPhoneSpeakerRoute) && !bitPerfectBypass
        return super.isActive() && (normActive || abs(blendTrim - 1f) > 0.005f)
    }

    fun resetForNewTrack(newMediaId: String?) {
        mediaId = newMediaId
        rmsEnergySq = 0.04f
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val out = replaceOutputBuffer(inputBuffer.remaining())
        val normActive = enabled && !(disableOnPhoneSpeaker && isPhoneSpeakerRoute) && !bitPerfectBypass
        val targetFromTag = if (normActive) knownGainProvider(mediaId) else null
        val targetTrim = blendTrim.coerceIn(0.4f, 1.0f)

        if (inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) {
            processFloat(inputBuffer, out, normActive, targetFromTag, targetTrim)
        } else {
            processPcm16(inputBuffer, out, normActive, targetFromTag, targetTrim)
        }
        out.flip()
    }

    private fun processFloat(
        inp: ByteBuffer,
        out: ByteBuffer,
        normActive: Boolean,
        knownGain: Float?,
        targetTrim: Float
    ) {
        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        var s = 0
        while (inp.remaining() >= 4) {
            val raw = inp.float
            val processed = applySampleGain(raw, normActive, knownGain, targetTrim, updateEnvelope = (s % channels == 0))
            out.putFloat(processed)
            s++
        }
    }

    private fun processPcm16(
        inp: ByteBuffer,
        out: ByteBuffer,
        normActive: Boolean,
        knownGain: Float?,
        targetTrim: Float
    ) {
        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        var s = 0
        while (inp.remaining() >= 2) {
            val raw = inp.short / 32768f
            val processed = applySampleGain(raw, normActive, knownGain, targetTrim, updateEnvelope = (s % channels == 0))
            out.putShort((processed * 32767f).roundToInt().coerceIn(-32768, 32767).toShort())
            s++
        }
    }

    private fun applySampleGain(
        sample: Float,
        normActive: Boolean,
        knownGain: Float?,
        targetTrim: Float,
        updateEnvelope: Boolean
    ): Float {
        if (updateEnvelope) {
            val targetGain = when {
                !normActive -> 1f
                knownGain != null -> knownGain.coerceIn(MIN_LINEAR_GAIN, MAX_LINEAR_GAIN)
                else -> {
                    val sq = sample * sample
                    rmsEnergySq += (sq - rmsEnergySq) * rmsAttackCoeff
                    val rms = sqrt(rmsEnergySq.toDouble()).toFloat().coerceAtLeast(0.015f)
                    (TARGET_RMS / rms).coerceIn(MIN_DYNAMIC_GAIN, MAX_DYNAMIC_GAIN)
                }
            }
            currentGain += (targetGain - currentGain) * glideCoeff
            currentTrim += (targetTrim - currentTrim) * glideCoeff
        }

        val scaled = sample * currentGain * currentTrim
        val mag = abs(scaled)
        val needed = if (mag > PEAK_CEILING) PEAK_CEILING / mag else 1f
        limiterReduction = if (needed < limiterReduction) {
            needed
        } else {
            (limiterReduction + (1f - limiterReduction) * (1f - releaseCoeff)).coerceAtMost(1f)
        }
        return scaled * limiterReduction
    }

    override fun onFlush() {
        limiterReduction = 1f
        rmsEnergySq = 0.04f
    }

    override fun onReset() {
        currentGain = 1f
        currentTrim = 1f
        limiterReduction = 1f
        rmsEnergySq = 0.04f
    }

    companion object {
        private const val TARGET_RMS = 0.178f // ~ -15 dBFS balanced loudness target
        private const val MIN_LINEAR_GAIN = 0.18f // ~ -15 dB
        private const val MAX_LINEAR_GAIN = 1.42f // ~ +3 dB
        private const val MIN_DYNAMIC_GAIN = 0.35f
        private const val MAX_DYNAMIC_GAIN = 1.45f
        private const val PEAK_CEILING = 0.96f

        fun linearGainFromLoudnessDb(loudnessDb: Float): Float {
            // YouTube loudnessDb is already relative to target (-14 LUFS); positive means loud -> attenuate
            val dbAdjustment = (-loudnessDb).coerceIn(-15f, 3f)
            return 10f.pow(dbAdjustment / 20f).coerceIn(MIN_LINEAR_GAIN, MAX_LINEAR_GAIN)
        }
    }
}
