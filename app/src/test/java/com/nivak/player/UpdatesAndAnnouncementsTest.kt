package com.nivak.player

import com.nivak.player.data.updates.ApkVerifier
import com.nivak.player.data.updates.PeriodicSyncScheduler
import com.nivak.player.data.updates.ReleaseAsset
import com.nivak.player.data.updates.UpdateMetadataParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import java.util.Locale

class UpdatesAndAnnouncementsTest {

    @Test
    fun selectsPerCpuApkWithUniversalFallback() {
        val assets = listOf(
            ReleaseAsset("app-armeabi-v7a-release.apk", "https://example.com/v7a.apk", 10L),
            ReleaseAsset("app-arm64-v8a-release.apk", "https://example.com/arm64.apk", 11L),
            ReleaseAsset("app-x86_64-release.apk", "https://example.com/x64.apk", 12L),
            ReleaseAsset("app-universal-release.apk", "https://example.com/uni.apk", 20L)
        )

        assertEquals("app-arm64-v8a-release.apk", UpdateMetadataParser.selectBestAssetForAbis(assets, listOf("arm64-v8a", "armeabi-v7a"))?.name)
        assertEquals("app-armeabi-v7a-release.apk", UpdateMetadataParser.selectBestAssetForAbis(assets, listOf("armeabi-v7a"))?.name)
        assertEquals("app-x86_64-release.apk", UpdateMetadataParser.selectBestAssetForAbis(assets, listOf("x86_64"))?.name)
        assertEquals("app-universal-release.apk", UpdateMetadataParser.selectBestAssetForAbis(assets, listOf("riscv64"))?.name)
    }

    @Test
    fun parsesReleaseJsonWithDigestChangelogAndVersionComparison() {
        val json = """
            {
              "tag_name": "v1.0.1",
              "name": "Nivak 1.0.1 (versionCode: 2)",
              "body": "## Changes\n- Added Spotify Canvas\n- Fixed calls audio pause",
              "html_url": "https://github.com/Not-Ybhav/Nivak-Music/releases/tag/v1.0.1",
              "published_at": "2026-12-26T00:00:00Z",
              "assets": [
                {
                  "name": "app-arm64-v8a-release.apk",
                  "browser_download_url": "https://github.com/Not-Ybhav/Nivak-Music/releases/download/v1.0.1/app-arm64-v8a-release.apk",
                  "size": 123456,
                  "digest": "sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
                },
                {
                  "name": "app-universal-release.apk",
                  "browser_download_url": "https://github.com/Not-Ybhav/Nivak-Music/releases/download/v1.0.1/app-universal-release.apk",
                  "size": 223456,
                  "digest": "sha256:abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789"
                }
              ]
            }
        """.trimIndent()

        val release = UpdateMetadataParser.parseReleaseJson(json, listOf("arm64-v8a"))!!
        assertEquals("v1.0.1", release.tagName)
        assertEquals("1.0.1", release.versionName)
        assertEquals(2, release.parsedVersionCode)
        assertEquals("app-arm64-v8a-release.apk", release.matchedAsset?.name)
        assertEquals(
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
            release.matchedAsset?.sha256Digest
        )

        assertTrue(UpdateMetadataParser.isNewerRelease(release.versionName, release.parsedVersionCode, "1.0.0", 1L))
        assertFalse(UpdateMetadataParser.isNewerRelease("1.0.0", 1, "1.0.0", 1L))
        assertTrue(UpdateMetadataParser.isNewerRelease("1.0.0", 2, "1.0.0", 1L))
    }

    @Test
    fun verifiesApkIntegrityAndArchiveUpgradeCompatibilityStrictly() {
        val tempFile = File.createTempFile("nivak_upd_test_", ".apk")
        try {
            val bytes = "NIVAK-FAKE-APK-PAYLOAD".toByteArray(Charsets.UTF_8)
            tempFile.writeBytes(bytes)
            val sha = MessageDigest.getInstance("SHA-256")
                .digest(bytes)
                .joinToString("") { "%02x".format(Locale.US, it) }

            val ok = ApkVerifier.verifyApkFileIntegrity(tempFile, bytes.size.toLong(), sha)
            assertTrue(ok.first && ok.second)

            val wrongSize = ApkVerifier.verifyApkFileIntegrity(tempFile, bytes.size.toLong() + 1L, sha)
            assertFalse(wrongSize.first)

            val wrongHash = ApkVerifier.verifyApkFileIntegrity(tempFile, bytes.size.toLong(), "0".repeat(64))
            assertTrue(wrongHash.first)
            assertFalse(wrongHash.second)

            val missingHash = ApkVerifier.verifyApkFileIntegrity(tempFile, bytes.size.toLong(), null)
            assertFalse(missingHash.second)
        } finally {
            tempFile.delete()
        }

        val matchingCert = setOf("a1b2c3d4")
        val otherCert = setOf("deadbeef")

        // Valid upgrade v1 -> v2 with matching package ID and signing key
        assertNull(
            ApkVerifier.verifyArchiveUpgradeCompatibility(
                installedPackage = "com.nivak.player",
                installedVersionCode = 1L,
                installedCertSha256s = matchingCert,
                archivePackage = "com.nivak.player",
                archiveVersionCode = 2L,
                archiveCertSha256s = matchingCert
            )
        )

        // Reject wrong package ID, downgrade, and mismatched signing key
        assertNotNull(
            ApkVerifier.verifyArchiveUpgradeCompatibility("com.nivak.player", 1L, matchingCert, "com.other.app", 2L, matchingCert)
        )
        assertNotNull(
            ApkVerifier.verifyArchiveUpgradeCompatibility("com.nivak.player", 3L, matchingCert, "com.nivak.player", 2L, matchingCert)
        )
        assertNotNull(
            ApkVerifier.verifyArchiveUpgradeCompatibility("com.nivak.player", 1L, matchingCert, "com.nivak.player", 2L, otherCert)
        )
    }

    @Test
    fun parsesAnnouncementsNewestFirstDeduplicatesAndValidatesLinks() {
        val raw = """
            [
              {
                "id": "ann-1",
                "title": "Older announcement",
                "message": "First post",
                "date": "2026-12-20",
                "link": "javascript:alert(1)"
              },
              {
                "id": "ann-2",
                "title": "Spotify Canvas Added",
                "message": "Update to try animated Canvas loops.",
                "date": "2026-12-26",
                "link": "https://github.com/Not-Ybhav/Nivak-Music/releases"
              },
              {
                "id": "ann-2",
                "title": "Duplicate",
                "message": "Should be ignored",
                "date": "2026-12-27"
              }
            ]
        """.trimIndent()

        val items = UpdateMetadataParser.parseAnnouncementsJson(raw)
        assertEquals(2, items.size)
        assertEquals("ann-2", items[0].id)
        assertEquals("https://github.com/Not-Ybhav/Nivak-Music/releases", items[0].link)
        assertEquals("ann-1", items[1].id)
        assertNull(items[1].link)
        assertEquals(3L * 60L * 60L * 1000L, PeriodicSyncScheduler.CHECK_INTERVAL_MS)
    }

    @Test
    fun repositoryAnnouncementsJsonParsesCleanly() {
        val candidates = listOf(
            File("announcements.json"),
            File("../announcements.json")
        )
        val target = candidates.firstOrNull { it.exists() }
        assertNotNull("Expected announcements.json at repo root", target)
        val items = UpdateMetadataParser.parseAnnouncementsJson(target!!.readText(Charsets.UTF_8))
        assertTrue("announcements.json should contain active release announcement", items.isNotEmpty())
        assertEquals("hotfix-2026-12-30-android11-streaming", items.first().id)
        assertTrue(items.all { it.id.isNotBlank() && it.title.isNotBlank() && it.message.isNotBlank() })
    }
}
