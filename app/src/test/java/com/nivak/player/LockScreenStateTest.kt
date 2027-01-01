package com.nivak.player

import com.nivak.player.domain.model.AppSettings
import com.nivak.player.domain.model.LockScreenBackgroundStyle
import com.nivak.player.domain.model.LockScreenCanvasPriority
import com.nivak.player.domain.model.LockScreenCanvasStyle
import com.nivak.player.domain.model.LockScreenCardStyle
import com.nivak.player.domain.model.LockScreenClockColor
import com.nivak.player.domain.model.LockScreenClockFont
import com.nivak.player.ui.lockscreen.LockScreenController
import com.nivak.player.ui.lockscreen.effectiveClockGlassAlpha
import com.nivak.player.ui.settings.SettingsDestination
import com.nivak.player.ui.settings.SettingsSearchCallbacks
import com.nivak.player.ui.settings.SettingsSearchCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockScreenStateTest {

    @Test
    fun lockScreenDefaultsMatchExpectedBehavior() {
        val defaults = AppSettings()
        assertFalse(defaults.lockScreenPlayer)
        assertFalse(defaults.lockScreenWhenPaused)
        assertTrue(defaults.lockScreenLargeClock)
        assertEquals(LockScreenClockColor.FROSTED_GLASS, defaults.lockScreenClockColor)
        assertEquals(LockScreenClockFont.CLASSIC, defaults.lockScreenClockFont)
        assertFalse(defaults.lockScreenClockThin)
        assertEquals(1.0f, defaults.lockScreenClockScaleX, 0.001f)
        assertEquals(1.0f, defaults.lockScreenClockScaleY, 0.001f)
        assertTrue(defaults.lockScreenAnimatedArtwork)
        assertEquals(LockScreenCanvasPriority.APPLE_MUSIC, defaults.lockScreenCanvasPriority)
        assertEquals(LockScreenCanvasStyle.IMMERSIVE, defaults.lockScreenCanvasStyle)
        assertEquals(LockScreenBackgroundStyle.AUTO_BLUR, defaults.lockScreenBackgroundStyle)
        assertEquals(LockScreenCardStyle.FROSTED, defaults.lockScreenCardStyle)
        assertTrue(defaults.lockScreenTallArtwork)
        assertTrue(defaults.lockScreenQuickActions)
        assertFalse(defaults.lockScreenKeepAwake)
        assertFalse(defaults.persistentPlayback)
        assertEquals(
            listOf(
                LockScreenClockFont.CLASSIC,
                LockScreenClockFont.SERIF,
                LockScreenClockFont.TALL,
                LockScreenClockFont.MONO,
                LockScreenClockFont.PIXEL,
                LockScreenClockFont.FUNKY
            ),
            LockScreenClockFont.entries
        )
        assertTrue(effectiveClockGlassAlpha(0.38f, 1.85f) < effectiveClockGlassAlpha(0.38f, 1.0f))
    }

    @Test
    fun lockScreenControllerTracksVisibilityAndDismissState() {
        LockScreenController.isVisible = false
        LockScreenController.isResumedOnTop = false
        LockScreenController.dismissedWhileLocked = true
        LockScreenController.lyricsOpen = true
        LockScreenController.lastKnownSettings = AppSettings(lockScreenPlayer = true)

        LockScreenController.onUserPresent()
        assertFalse(LockScreenController.dismissedWhileLocked)
        assertTrue(LockScreenController.lyricsOpen)
        assertTrue(LockScreenController.lastKnownSettings?.lockScreenPlayer == true)

        LockScreenController.lyricsOpen = false
        LockScreenController.lastKnownSettings = null
    }

    @Test
    fun settingsSearchFindsLockScreenDestination() {
        val hits = SettingsSearchCatalog.search(
            query = "lock screen",
            settings = AppSettings(),
            callbacks = SettingsSearchCallbacks(),
            hasAddons = false,
        )
        assertTrue(hits.any { it.destination == SettingsDestination.LOCK_SCREEN })
        assertEquals(SettingsDestination.LOCK_SCREEN, hits.first().destination)
    }
}
