package com.nivak.player.player.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * Clean-room ExoPlayer AudioProcessor providing subtle mid/side stereo widening
 * and low-passed crossfeed for an immersive headphone/speaker soundstage.
 * Supports both 16-bit integer PCM and 32-bit float PCM pipelines.
 */
@UnstableApi
class NivakSpatialAudioProcessor : BaseAudioProcessor() {

    @Volatile
    var enabled: Boolean = false

    @Volatile
    var bitPerfectBypass: Boolean = false

    private val widthGain = 2.35f
    private val outputGain = 0.84f
    private val crossfeedGain = 0.18f
    private val lowpassCoeff = 0.30f

    private var delayLeft = FloatArray(0)
    private var delayRight = FloatArray(0)
    private var delayIndex = 0
    private var lowpassLeft = 0f
    private var lowpassRight = 0f
    private var limiterGain = 1f
    private var releaseCoeff = 0.999f

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val encoding = inputAudioFormat.encoding
        if (encoding != C.ENCODING_PCM_16BIT && encoding != C.ENCODING_PCM_FLOAT) {
            throw UnhandledAudioFormatException(inputAudioFormat)
        }
        if (inputAudioFormat.channelCount != 2 || inputAudioFormat.sampleRate <= 0) {
            delayLeft = FloatArray(0)
            delayRight = FloatArray(0)
            return inputAudioFormat
        }
        val delaySamples = (inputAudioFormat.sampleRate * DELAY_MS / 1000f)
            .roundToInt()
            .coerceAtLeast(1)
        if (delayLeft.size != delaySamples) {
            delayLeft = FloatArray(delaySamples)
            delayRight = FloatArray(delaySamples)
        }
        delayIndex = 0
        lowpassLeft = 0f
        lowpassRight = 0f
        limiterGain = 1f
        releaseCoeff = exp(-1.0 / (inputAudioFormat.sampleRate * LIMITER_RELEASE_SEC)).toFloat()
        return inputAudioFormat
    }

    override fun isActive(): Boolean {
        return super.isActive() && enabled && !bitPerfectBypass && inputAudioFormat.channelCount == 2
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val remaining = inputBuffer.remaining()
        val out = replaceOutputBuffer(remaining)

        if (inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) {
            processFloat(inputBuffer, out)
        } else {
            processPcm16(inputBuffer, out)
        }
        out.flip()
    }

    private fun processFloat(inp: ByteBuffer, out: ByteBuffer) {
        val dSize = delayLeft.size
        if (dSize == 0) {
            out.put(inp)
            return
        }
        while (inp.remaining() >= 8) {
            val l = inp.float
            val r = inp.float
            val (ol, or) = processStereoSample(l, r, dSize)
            out.putFloat(ol)
            out.putFloat(or)
        }
    }

    private fun processPcm16(inp: ByteBuffer, out: ByteBuffer) {
        val dSize = delayLeft.size
        if (dSize == 0) {
            out.put(inp)
            return
        }
        while (inp.remaining() >= 4) {
            val l = inp.short / 32768f
            val r = inp.short / 32768f
            val (ol, or) = processStereoSample(l, r, dSize)
            out.putShort((ol * 32767f).roundToInt().coerceIn(-32768, 32767).toShort())
            out.putShort((or * 32767f).roundToInt().coerceIn(-32768, 32767).toShort())
        }
    }

    private inline fun processStereoSample(l: Float, r: Float, dSize: Int): Pair<Float, Float> {
        val mid = (l + r) * 0.5f
        val side = (l - r) * 0.5f * widthGain
        var outL = (mid + side) * outputGain
        var outR = (mid - side) * outputGain

        val delayedL = delayLeft[delayIndex]
        val delayedR = delayRight[delayIndex]
        delayLeft[delayIndex] = l
        delayRight[delayIndex] = r
        delayIndex = (delayIndex + 1) % dSize

        lowpassLeft += (delayedL - lowpassLeft) * lowpassCoeff
        lowpassRight += (delayedR - lowpassRight) * lowpassCoeff

        outL += lowpassRight * crossfeedGain
        outR += lowpassLeft * crossfeedGain

        val peak = maxOf(abs(outL), abs(outR))
        val desired = if (peak > PEAK_CEILING) PEAK_CEILING / peak else 1f
        limiterGain = if (desired < limiterGain) {
            desired
        } else {
            (limiterGain + (1f - limiterGain) * (1f - releaseCoeff)).coerceAtMost(1f)
        }
        return (outL * limiterGain) to (outR * limiterGain)
    }

    override fun onFlush() {
        delayLeft.fill(0f)
        delayRight.fill(0f)
        delayIndex = 0
        lowpassLeft = 0f
        lowpassRight = 0f
        limiterGain = 1f
    }

    override fun onReset() {
        delayLeft = FloatArray(0)
        delayRight = FloatArray(0)
        delayIndex = 0
        lowpassLeft = 0f
        lowpassRight = 0f
        limiterGain = 1f
    }

    companion object {
        private const val DELAY_MS = 12f
        private const val PEAK_CEILING = 0.96f
        private const val LIMITER_RELEASE_SEC = 0.12
    }
}
