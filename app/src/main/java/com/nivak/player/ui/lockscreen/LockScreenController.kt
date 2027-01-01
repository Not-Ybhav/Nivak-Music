package com.nivak.player.ui.lockscreen

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import com.nivak.player.domain.model.AppSettings
import com.nivak.player.util.AppLogger
import java.lang.ref.WeakReference

/**
 * Coordinates launching [LockScreenActivity] over the system keyguard when the screen turns off
 * or wakes while locked. Never bypasses the keyguard; swiping up dims & requests unlock, and
 * unlocking by fingerprint or PIN immediately closes any visible lock screen window.
 */
internal object LockScreenController {

    @Volatile
    var isVisible: Boolean = false

    @Volatile
    var isResumedOnTop: Boolean = false

    @Volatile
    var dismissedWhileLocked: Boolean = false

    @Volatile
    var lyricsOpen: Boolean = false

    @Volatile
    private var activeActivityRef: WeakReference<Activity>? = null

    /**
     * Synchronous snapshot of the latest DataStore [AppSettings] so [LockScreenActivity] never
     * boots with `lockScreenPlayer = false` during the first composition frame before DataStore emits.
     */
    @Volatile
    var lastKnownSettings: AppSettings? = null

    fun attachActivity(activity: Activity) {
        activeActivityRef = WeakReference(activity)
    }

    fun detachActivity(activity: Activity) {
        if (activeActivityRef?.get() === activity) {
            activeActivityRef = null
        }
    }

    private fun wanted(context: Context, enabled: Boolean): Boolean =
        enabled && LockScreenAccess.granted(context)

    fun onScreenOff(context: Context, enabled: Boolean, playing: Boolean) {
        dismissedWhileLocked = false
        if (!playing || !wanted(context, enabled)) return
        launch(context)
    }

    fun onScreenOn(context: Context, enabled: Boolean, playing: Boolean) {
        if (!playing || dismissedWhileLocked || !wanted(context, enabled)) return
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (keyguard?.isKeyguardLocked != true) {
            onUserPresent()
            return
        }
        if (isVisible && isResumedOnTop) return
        launch(context)
    }

    fun onUserPresent() {
        dismissedWhileLocked = false
        isResumedOnTop = false
        isVisible = false
        val act = activeActivityRef?.get() ?: return
        act.runOnUiThread {
            if (!act.isFinishing && !act.isDestroyed) {
                act.finish()
            }
        }
    }

    private fun launch(context: Context) {
        runCatching {
            context.startActivity(
                Intent(context, LockScreenActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT,
                ),
            )
        }.onFailure { err ->
            AppLogger.log("LockScreen", "Lock screen launch refused: ${err.message}")
        }
    }
}
