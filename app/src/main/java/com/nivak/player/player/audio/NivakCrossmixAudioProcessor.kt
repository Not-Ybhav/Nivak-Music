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
import com.nivak.player.domain.model.CrossmixStyleCategory
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Click-free, per-sample-smoothed Crossmix crossover filter processor (16-bit PCM & 32-bit float).
 *
 * Uses a unified complementary 1-pole crossover (`lp` & `hp = x - lp`) with continuous per-frame
 * exponential parameter smoothing for cutoff alpha, filter polarity blend, and wet mix, plus a
 * soft-knee output ceiling so dual-player sweeps never click, zipper, or clip near track end.
 */
@UnstableApi
class NivakCrossmixAudioProcessor : BaseAudioProcessor() {

    enum class Role { OUTGOING, INCOMING }

    @Volatile var mixActive: Boolean = false
    @Volatile var role: Role = Role.OUTGOING
    @Volatile var progress: Float = 0f
    @Volatile var style: CrossmixStyle = CrossmixStyle.AUTO
    @Volatile var stuntsEnabled: Boolean = true

    private var channels = 2
    private var sampleRate = 48000

    private var lpState = FloatArray(8)
    private var paramSmoothCoeff = 0.0008f
    private var smoothedLpAlpha = 0.25f
    private var smoothedWetMix = 0f
    private var smoothedHpBlend = 0f // 0 = low-pass, 1 = high-pass
    private var stateWarm = false

    fun resetTransition() {
        mixActive = false
        progress = 0f
        smoothedWetMix = 0f
        smoothedHpBlend = 0f
        stateWarm = false
        lpState.fill(0f)
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val supported = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        if (!supported) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        channels = inputAudioFormat.channelCount.coerceIn(1, 8)
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        // ~28ms smooth glide per parameter update prevents any zipper or step crackles
        paramSmoothCoeff = (1.0 - exp(-1.0 / (sampleRate * 0.028))).toFloat().coerceIn(0.0001f, 0.05f)
        if (lpState.size < channels) {
            lpState = FloatArray(channels)
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        lpState.fill(0f)
        smoothedWetMix = 0f
        stateWarm = false
    }

    override fun onReset() {
        resetTransition()
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val out = replaceOutputBuffer(remaining)
        val activeNow = mixActive && stuntsEnabled
        if (!activeNow && smoothedWetMix <= 0.0005f) {
            smoothedWetMix = 0f
            stateWarm = false
            out.put(inputBuffer)
            out.flip()
            return
        }

        val p = progress.coerceIn(0f, 1f)
        val (modeHighPass, cutoffHz, rawWetMix) = if (activeNow) {
            computeFilterTarget(role, style, p)
        } else {
            Triple(smoothedHpBlend >= 0.5f, 1200f, 0f)
        }

        val rc = 1.0f / (2.0f * PI.toFloat() * cutoffHz.coerceIn(60f, sampleRate * 0.40f))
        val dt = 1.0f / sampleRate.toFloat()
        val targetLpAlpha = (dt / (rc + dt)).coerceIn(0.001f, 0.94f)
        val targetHpBlend = if (modeHighPass) 1f else 0f
        val targetWetMix = rawWetMix.coerceIn(0f, 0.85f)

        val encoding = inputAudioFormat.encoding
        if (encoding == C.ENCODING_PCM_FLOAT) {
            processFloat(inputBuffer, out, targetLpAlpha, targetHpBlend, targetWetMix)
        } else {
            processPcm16(inputBuffer, out, targetLpAlpha, targetHpBlend, targetWetMix)
        }
        out.flip()
    }

    private fun processFloat(
        inp: ByteBuffer,
        out: ByteBuffer,
        targetLpAlpha: Float,
        targetHpBlend: Float,
        targetWetMix: Float
    ) {
        val frameBytes = channels * 4
        while (inp.remaining() >= frameBytes) {
            advanceSmoothing(targetLpAlpha, targetHpBlend, targetWetMix)
            for (ch in 0 until channels) {
                val raw = inp.float
                val x = if (raw.isFinite()) raw else 0f
                val blended = filterAndLimitSample(ch, x)
                out.putFloat(blended)
            }
        }
        if (inp.hasRemaining()) {
            out.put(inp)
        }
    }

    private fun processPcm16(
        inp: ByteBuffer,
        out: ByteBuffer,
        targetLpAlpha: Float,
        targetHpBlend: Float,
        targetWetMix: Float
    ) {
        val frameBytes = channels * 2
        while (inp.remaining() >= frameBytes) {
            advanceSmoothing(targetLpAlpha, targetHpBlend, targetWetMix)
            for (ch in 0 until channels) {
                val x = inp.short.toFloat() / 32768f
                val blended = filterAndLimitSample(ch, x)
                out.putShort((blended * 32767f).toInt().coerceIn(-32768, 32767).toShort())
            }
        }
        if (inp.hasRemaining()) {
            out.put(inp)
        }
    }

    private inline fun advanceSmoothing(
        targetLpAlpha: Float,
        targetHpBlend: Float,
        targetWetMix: Float
    ) {
        if (!stateWarm) {
            smoothedLpAlpha = targetLpAlpha
            smoothedHpBlend = targetHpBlend
            // Always start wet mix at 0 so transition engagement glides in seamlessly
            smoothedWetMix = 0f
            stateWarm = true
        }
        smoothedLpAlpha += (targetLpAlpha - smoothedLpAlpha) * paramSmoothCoeff
        smoothedHpBlend += (targetHpBlend - smoothedHpBlend) * paramSmoothCoeff
        smoothedWetMix += (targetWetMix - smoothedWetMix) * paramSmoothCoeff
    }

    private inline fun filterAndLimitSample(ch: Int, x: Float): Float {
        if (!stateWarm) {
            lpState[ch] = x
        }
        val lp = lpState[ch] + smoothedLpAlpha * (x - lpState[ch])
        lpState[ch] = lp
        val hp = x - lp
        val filtered = lp + (hp - lp) * smoothedHpBlend
        val mixed = x + (filtered - x) * smoothedWetMix
        // Soft-knee saturation prevents harsh digital clipping near 0 dBFS
        return if (abs(mixed) > 0.90f) {
            0.90f * tanh(mixed / 0.90f)
        } else {
            mixed
        }
    }

    private fun computeFilterTarget(
        role: Role,
        style: CrossmixStyle,
        p: Float
    ): Triple<Boolean, Float, Float> {
        return when {
            style == CrossmixStyle.BASS_SWAP || style == CrossmixStyle.DROP_CUT || style == CrossmixStyle.VOCAL_HANDOFF -> {
                if (role == Role.OUTGOING) {
                    val cutoff = 65f + (p * p) * 740f
                    Triple(true, cutoff, (p * 1.1f).coerceIn(0f, 0.82f))
                } else {
                    val cutoff = 380f * (1f - p) + 35f
                    Triple(true, cutoff, ((1f - p) * 1.15f).coerceIn(0f, 0.82f))
                }
            }
            style == CrossmixStyle.FILTER_SWEEP || style == CrossmixStyle.LOFI_MELT -> {
                if (role == Role.OUTGOING) {
                    val cutoff = (8500f * (1f - p) * (1f - p) + 300f)
                    Triple(false, cutoff, (p * 1.05f).coerceIn(0f, 0.85f))
                } else {
                    Triple(true, 950f * (1f - p) + 45f, ((1f - p) * 1.1f).coerceIn(0f, 0.82f))
                }
            }
            style.category == CrossmixStyleCategory.LIFT -> {
                if (role == Role.OUTGOING) {
                    Triple(true, 85f + p * 1400f, (p * 1.1f).coerceIn(0f, 0.85f))
                } else {
                    val cutoff = 480f + (p * p) * 11500f
                    Triple(false, cutoff, (1f - p).coerceIn(0f, 0.85f))
                }
            }
            style.category == CrossmixStyleCategory.FALL -> {
                if (role == Role.OUTGOING) {
                    val cutoff = (9000f * (1f - p) * (1f - p) + 280f)
                    Triple(false, cutoff, (p * 1.1f).coerceIn(0f, 0.85f))
                } else {
                    Triple(true, 180f * (1f - p) + 40f, (1f - p) * 0.45f)
                }
            }
            style.category == CrossmixStyleCategory.FLAVOUR -> {
                if (role == Role.OUTGOING) {
                    val sweep = sin(p * PI.toFloat() * 0.5f)
                    Triple(true, 100f + sweep * 1750f, (sweep * 0.88f).coerceIn(0f, 0.85f))
                } else {
                    val open = p * p
                    Triple(false, 540f + open * 13000f, (1f - open).coerceIn(0f, 0.84f))
                }
            }
            else -> {
                // AUTO / SILK_BLEND / Everyday gentle sweep
                if (role == Role.OUTGOING) {
                    val cutoff = 60f + (p * p) * 820f
                    Triple(true, cutoff, (p * 1.1f).coerceIn(0f, 0.80f))
                } else {
                    val wet = ((1f - p) * 1.15f).coerceIn(0f, 0.80f)
                    Triple(true, 320f * (1f - p) + 40f, wet)
                }
            }
        }
    }
}
