/*
 * NivakPlayer — Crossmix Filter AudioProcessor
 * Inspired by YumaPlayer CrossmixTransitionAudioProcessor (https://github.com/MuwMx/YumaPlayer, GNU GPL-3.0).
 */

package com.nivak.player.player.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.nivak.player.domain.model.CrossmixStyle
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * Real-time lightweight Crossmix filter processor supporting 16-bit PCM and 32-bit float.
 * Pass-through (inactive) whenever no Crossmix filter is applied.
 */
@UnstableApi
class NivakCrossmixAudioProcessor : BaseAudioProcessor() {

    enum class Role { OUTGOING, INCOMING }

    @Volatile var mixActive: Boolean = false
    @Volatile var role: Role = Role.OUTGOING
    @Volatile var progress: Float = 0f
    @Volatile var style: CrossmixStyle = CrossmixStyle.EVERYDAY
    @Volatile var stuntsEnabled: Boolean = true

    private var channels = 2
    private var sampleRate = 48000

    // Per-channel 1-pole state for zero-allocation low-pass / high-pass shaping
    private var lpState = FloatArray(8)
    private var hpPrevIn = FloatArray(8)
    private var hpPrevOut = FloatArray(8)

    fun resetTransition() {
        mixActive = false
        progress = 0f
        lpState.fill(0f)
        hpPrevIn.fill(0f)
        hpPrevOut.fill(0f)
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val supported = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        if (!supported) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        channels = inputAudioFormat.channelCount.coerceIn(1, 8)
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        if (lpState.size < channels) {
            lpState = FloatArray(channels)
            hpPrevIn = FloatArray(channels)
            hpPrevOut = FloatArray(channels)
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        lpState.fill(0f)
        hpPrevIn.fill(0f)
        hpPrevOut.fill(0f)
    }

    override fun onReset() {
        resetTransition()
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val out = replaceOutputBuffer(remaining)
        if (!mixActive || !stuntsEnabled) {
            out.put(inputBuffer)
            out.flip()
            return
        }

        val p = progress.coerceIn(0f, 1f)
        // Compute cutoff alpha smoothly according to style & role
        val (modeHighPass, cutoffHz, wetMix) = computeFilterTarget(role, style, p)
        if (wetMix <= 0.01f) {
            out.put(inputBuffer)
            out.flip()
            return
        }

        val rc = 1.0f / (2.0f * PI.toFloat() * cutoffHz.coerceIn(80f, sampleRate * 0.42f))
        val dt = 1.0f / sampleRate.toFloat()
        val lpAlpha = (dt / (rc + dt)).coerceIn(0.001f, 0.99f)
        val hpAlpha = (rc / (rc + dt)).coerceIn(0.001f, 0.995f)

        val encoding = inputAudioFormat.encoding
        var ch = 0
        if (encoding == C.ENCODING_PCM_FLOAT) {
            while (inputBuffer.remaining() >= 4) {
                val sample = inputBuffer.float
                val filtered = processSample(ch, sample, modeHighPass, lpAlpha, hpAlpha)
                val blended = sample + (filtered - sample) * wetMix
                out.putFloat(blended.coerceIn(-1.0f, 1.0f))
                ch = (ch + 1) % channels
            }
        } else {
            while (inputBuffer.remaining() >= 2) {
                val s16 = inputBuffer.short.toFloat() / 32768f
                val filtered = processSample(ch, s16, modeHighPass, lpAlpha, hpAlpha)
                val blended = (s16 + (filtered - s16) * wetMix).coerceIn(-1.0f, 1.0f)
                out.putShort((blended * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                ch = (ch + 1) % channels
            }
        }
        out.flip()
    }

    private fun processSample(
        ch: Int,
        x: Float,
        highPass: Boolean,
        lpAlpha: Float,
        hpAlpha: Float
    ): Float {
        if (highPass) {
            val y = hpAlpha * (hpPrevOut[ch] + x - hpPrevIn[ch])
            hpPrevIn[ch] = x
            hpPrevOut[ch] = y
            return y
        } else {
            val y = lpState[ch] + lpAlpha * (x - lpState[ch])
            lpState[ch] = y
            return y
        }
    }

    private fun computeFilterTarget(
        role: Role,
        style: CrossmixStyle,
        p: Float
    ): Triple<Boolean, Float, Float> {
        return when (style) {
            CrossmixStyle.EVERYDAY -> {
                if (role == Role.OUTGOING) {
                    // Gently carve bass on outgoing track during middle-to-end so incoming kick pops cleanly
                    val cutoff = 60f + (p * p) * 900f
                    Triple(true, cutoff, (p * 1.15f).coerceIn(0f, 0.85f))
                } else {
                    val wet = ((1f - p) * 1.25f).coerceIn(0f, 0.85f)
                    Triple(true, 340f * (1f - p) + 40f, wet)
                }
            }
            CrossmixStyle.LIFT -> {
                if (role == Role.OUTGOING) {
                    Triple(true, 90f + p * 1600f, (p * 1.2f).coerceIn(0f, 0.92f))
                } else {
                    val cutoff = 420f + (p * p) * 12000f
                    Triple(false, cutoff, (1f - p).coerceIn(0f, 0.90f))
                }
            }
            CrossmixStyle.FALL -> {
                if (role == Role.OUTGOING) {
                    val cutoff = (9500f * (1f - p) * (1f - p) + 260f)
                    Triple(false, cutoff, (p * 1.1f).coerceIn(0f, 0.92f))
                } else {
                    Triple(true, 180f * (1f - p) + 40f, (1f - p) * 0.45f)
                }
            }
            CrossmixStyle.FLAVOUR -> {
                if (role == Role.OUTGOING) {
                    val sweep = sin(p * PI.toFloat() * 0.5f)
                    Triple(true, 110f + sweep * 1950f, (sweep * 0.95f).coerceIn(0f, 0.95f))
                } else {
                    val open = p * p
                    Triple(false, 520f + open * 13500f, (1f - open).coerceIn(0f, 0.88f))
                }
            }
        }
    }
}
