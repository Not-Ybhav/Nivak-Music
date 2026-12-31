package com.nivak.player

import com.nivak.player.domain.model.AppSettings
import com.nivak.player.ui.settings.SettingsDestination
import com.nivak.player.ui.settings.SettingsSearchCallbacks
import com.nivak.player.ui.settings.SettingsSearchCatalog
import com.nivak.player.ui.settings.SettingsSearchHit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchTest {

    @Test
    fun `blank query returns no settings hits`() {
        val hits = SettingsSearchCatalog.search("   ", AppSettings())
        assertTrue(hits.isEmpty())
    }

    @Test
    fun `menu searches return expected destinations`() {
        val backupHits = SettingsSearchCatalog.search("backup", AppSettings())
        assertTrue(backupHits.any { it.destination == SettingsDestination.BACKUP_RESTORE })

        val playbackHits = SettingsSearchCatalog.search("playback", AppSettings())
        assertTrue(playbackHits.any { it.destination == SettingsDestination.PLAYBACK })

        val discordHits = SettingsSearchCatalog.search("discord", AppSettings())
        assertTrue(discordHits.any { it.destination == SettingsDestination.DISCORD_RPC })
    }

    @Test
    fun `toggle searches return interactive ToggleHit and invoke callback`() {
        var autoMixValue: Boolean? = null
        var podcastsValue: Boolean? = null
        val callbacks = SettingsSearchCallbacks(
            onAutoMixEnabledChange = { autoMixValue = it },
            onPodcastsEnabledChange = { podcastsValue = it }
        )

        val autoMixHits = SettingsSearchCatalog.search("automix", AppSettings(autoMixEnabled = false), callbacks)
        val autoMixToggle = autoMixHits.filterIsInstance<SettingsSearchHit.ToggleHit>()
            .firstOrNull { it.destination == SettingsDestination.TRANSITIONS && it.title.contains("AutoMix", ignoreCase = true) }
        assertTrue("Expected AutoMix toggle hit", autoMixToggle != null)
        assertFalse(autoMixToggle!!.checked)
        autoMixToggle.onToggle(true)
        assertEquals(true, autoMixValue)

        val podcastHits = SettingsSearchCatalog.search("podcast", AppSettings(podcastsEnabled = true), callbacks)
        val podcastToggle = podcastHits.filterIsInstance<SettingsSearchHit.ToggleHit>()
            .firstOrNull { it.destination == SettingsDestination.CONTENT_PREFERENCES }
        assertTrue("Expected Podcasts toggle hit", podcastToggle != null)
        assertTrue(podcastToggle!!.checked)
        podcastToggle.onToggle(false)
        assertEquals(false, podcastsValue)
    }

    @Test
    fun `keyword searches match 32-bit output and loudness normalization`() {
        val floatHits = SettingsSearchCatalog.search("32-bit", AppSettings())
        assertTrue(floatHits.any { it.destination == SettingsDestination.AUDIO_LAB_PASS })

        val loudnessHits = SettingsSearchCatalog.search("loudness", AppSettings())
        assertTrue(loudnessHits.any { it is SettingsSearchHit.ToggleHit && it.destination == SettingsDestination.AUDIO_LAB_FX })
    }

    @Test
    fun `direct stream from addons toggle is disabled when no addons are added`() {
        val hits = SettingsSearchCatalog.search(
            query = "direct stream",
            settings = AppSettings(directStreamFromAddons = true),
            hasAddons = false
        )
        val toggle = hits.filterIsInstance<SettingsSearchHit.ToggleHit>().firstOrNull()
        assertTrue("Expected Direct stream toggle hit", toggle != null)
        assertFalse(toggle!!.enabled)
        assertFalse(toggle.checked)
    }
}
