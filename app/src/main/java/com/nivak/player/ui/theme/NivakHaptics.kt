package com.nivak.player.ui.theme

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView

/**
 * Reliable, hardware-aware haptic feedback helper for NivakPlayer.
 * Uses Android View.performHapticFeedback with FLAG_IGNORE_VIEW_SETTING plus a crisp
 * Vibrator/VibrationEffect fallback when supported, and safely no-ops when disabled
 * or on devices without a vibrator (zero fake haptics).
 */
class NivakHaptics(
    private val view: View,
    private val context: Context,
    private val enabled: Boolean
) {
    private val vibrator: Vibrator? by lazy {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull()
    }

    val isSupported: Boolean
        get() = vibrator?.hasVibrator() == true

    private fun vibrateOneShot(durationMs: Long, amplitude: Int) {
        if (!enabled || !isSupported) return
        val vib = vibrator ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(durationMs, amplitude.coerceIn(1, 255)))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(durationMs)
            }
        }
    }

    /** Crisp micro-tick for buttons, pills, tabs, and switches. */
    fun tick() {
        if (!enabled) return
        val performed = runCatching {
            view.performHapticFeedback(
                HapticFeedbackConstants.CLOCK_TICK,
                HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
            )
        }.getOrDefault(false)
        if (!performed) vibrateOneShot(12L, 70)
    }

    /** Clear tactile click for primary playback controls (play/pause, skip, menu selection). */
    fun click() {
        if (!enabled) return
        val performed = runCatching {
            view.performHapticFeedback(
                HapticFeedbackConstants.VIRTUAL_KEY,
                HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
            )
        }.getOrDefault(false)
        if (!performed) vibrateOneShot(18L, 120)
    }

    /** Subtle confirmation bump for likes, pinning, toggles, or timer set. */
    fun confirm() {
        if (!enabled) return
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.CONTEXT_CLICK
        }
        val performed = runCatching {
            view.performHapticFeedback(constant, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)
        }.getOrDefault(false)
        if (!performed) vibrateOneShot(22L, 145)
    }

    /** Solid feedback for long-press actions (pinning, queue reorder). */
    fun longPress() {
        if (!enabled) return
        val performed = runCatching {
            view.performHapticFeedback(
                HapticFeedbackConstants.LONG_PRESS,
                HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
            )
        }.getOrDefault(false)
        if (!performed) vibrateOneShot(32L, 180)
    }
}

@Composable
fun rememberNivakHaptics(): NivakHaptics {
    val view = LocalView.current
    val context = LocalContext.current
    val enabled = LocalHapticsEnabled.current
    return remember(view, context, enabled) { NivakHaptics(view, context, enabled) }
}
