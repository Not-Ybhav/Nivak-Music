package com.nivak.player

import com.nivak.player.data.addons.AddonEndpoints
import com.nivak.player.data.addons.AddonFormatOption
import com.nivak.player.data.addons.AddonParser
import com.nivak.player.data.addons.AddonRegistryEntry
import com.nivak.player.data.addons.AddonSourceType
import com.nivak.player.data.addons.InstalledAddon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddonModelsTest {

    @Test
    fun normalizesGithubRepoAndBlobUrls() {
        val repoCandidates = AddonParser.candidateUrlsForInput("https://github.com/zarzet/SpotiFLAC-Extension")
        assertTrue(repoCandidates.contains("https://raw.githubusercontent.com/zarzet/SpotiFLAC-Extension/main/registry.json"))

        val blobRaw = AddonParser.normalizeInputUrl("https://github.com/owner/repo/blob/main/addon.json")
        assertEquals("https://raw.githubusercontent.com/owner/repo/main/addon.json", blobRaw)
    }

    @Test
    fun detectsNativeAndRunnableAddonsProperly() {
        val jellyfinEntry = AddonRegistryEntry(
            id = "jellyfin",
            name = "jellyfin",
            displayName = "Jellyfin",
            version = "1.1.1",
            description = "Self-hosted Jellyfin",
            downloadUrl = "https://raw.githubusercontent.com/mornyeapp/Mornye-Extension/main/extensions/jellyfin.sflx"
        )
        assertTrue(jellyfinEntry.isNativelySupported)

        val unlinkedSflx = InstalledAddon(
            id = "other",
            name = "other",
            displayName = "Other",
            version = "1.0.0",
            description = "",
            sourceType = AddonSourceType.SFLX_MANIFEST
        )
        assertFalse(unlinkedSflx.isRunnable)
        assertTrue(unlinkedSflx.copy(localScriptPath = "/data/addon_packages/other/index.js").isRunnable)
        assertTrue(unlinkedSflx.copy(sourceUrl = "https://example.com/other.sflx").isRunnable)
        assertTrue(unlinkedSflx.copy(bridgeUrl = "http://localhost:8080").isRunnable)

        val restAddon = unlinkedSflx.copy(
            sourceType = AddonSourceType.NIVAK_JSON,
            endpoints = AddonEndpoints(searchUrl = "https://example.com/search?q={query}")
        )
        assertTrue(restAddon.isRunnable)
    }

    @Test
    fun formatsQualityBadgesAndMimeTypes() {
        val hiRes = AddonFormatOption(
            id = "flac_24",
            label = "Hi-Res FLAC",
            codec = "flac",
            bitDepth = 24,
            sampleRateHz = 96000,
            isLossless = true
        )
        assertEquals("FLAC • 24-bit / 96 kHz", hiRes.detailBadge)
        assertEquals("audio/flac", AddonParser.mimeTypeForExtension("flac"))
        assertEquals("m4a", AddonParser.inferExtFromCodec("ALAC"))
        assertEquals("OPUS", AddonParser.inferCodecFromText("Opus 128 kbps"))
    }

    @Test
    fun sanitizesUnsafeFilenameSegments() {
        assertEquals("Tyler_ the Creator_ Igor", AddonParser.sanitizeFileSegment("Tyler: the Creator/ Igor?", "Track"))
        assertEquals("Track", AddonParser.sanitizeFileSegment("???///", "Track"))
    }
}
