package com.nivak.player.ui.components

import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AnimatedArtworkRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `pickBestArtistLinkFromCandidates selects exact match and rejects unrelated names`() {
        val candidates = listOf(
            "Daft Punk Tribute Band" to "https://music.apple.com/us/artist/tribute/111?uo=4",
            "Daft Punk" to "https://music.apple.com/us/artist/daft-punk/5468295?uo=4"
        )

        val picked = AnimatedArtworkRepository.pickBestArtistLinkFromCandidates("Daft Punk", candidates)
        assertThat(picked).isEqualTo("https://music.apple.com/us/artist/daft-punk/5468295")

        val noMatch = AnimatedArtworkRepository.pickBestArtistLinkFromCandidates("Arpit Bala", candidates)
        assertThat(noMatch).isNull()
    }

    @Test
    fun `extractArtistHeroAssets parses editorialVideo m3u8 and artist logo template`() {
        val payload = mapOf(
            "sections" to listOf(
                mapOf(
                    "editorialVideo" to mapOf(
                        "motionArtistWide16x9" to mapOf(
                            "video" to "https://mvod.itunes.apple.com/itunes-assets/artist-motion.m3u8",
                            "previewFrame" to mapOf("bgColor" to "1b2a3c")
                        )
                    ),
                    "logoArtwork" to mapOf(
                        "url" to "https://is1-ssl.mzstatic.com/image/thumb/logo/{w}x{h}{c}.{f}"
                    )
                )
            )
        )

        val extracted = AnimatedArtworkRepository.extractArtistHeroAssets(payload)
        assertThat(extracted).isNotNull()
        assertThat(extracted!!.videoUrl).isEqualTo("https://mvod.itunes.apple.com/itunes-assets/artist-motion.m3u8")
        assertThat(extracted.logoUrl).isEqualTo("https://is1-ssl.mzstatic.com/image/thumb/logo/800x240bb.png")
        assertThat(extracted.bgColorHex).isEqualTo("1b2a3c")
    }

    @Test
    fun `persistent cache stores both hits and NOT_FOUND entries cleanly`() {
        val dir = tempFolder.newFolder("motion_cache")
        AnimatedArtworkRepository.ensureCacheInitialized(dir)

        val now = System.currentTimeMillis()
        AnimatedArtworkRepository.putCacheEntry(
            "artist::test missing",
            MotionCacheEntry(found = false, updatedAtMs = now)
        )
        AnimatedArtworkRepository.putCacheEntry(
            "artist::test hit",
            MotionCacheEntry(
                found = true,
                videoUrl = "https://mvod.itunes.apple.com/clip.m3u8",
                logoUrl = "https://is1-ssl.mzstatic.com/logo.png",
                updatedAtMs = now
            )
        )

        val missed = AnimatedArtworkRepository.getCachedEntryForTest("artist::test missing", now + 1000L)
        assertThat(missed).isNotNull()
        assertThat(missed!!.found).isFalse()

        val hit = AnimatedArtworkRepository.getCachedEntryForTest("artist::test hit", now + 1000L)
        assertThat(hit).isNotNull()
        assertThat(hit!!.found).isTrue()
        assertThat(hit.videoUrl).isEqualTo("https://mvod.itunes.apple.com/clip.m3u8")
        assertThat(hit.logoUrl).isEqualTo("https://is1-ssl.mzstatic.com/logo.png")

        // Expired NOT_FOUND entry is evicted cleanly
        val expiredMiss = AnimatedArtworkRepository.getCachedEntryForTest(
            "artist::test missing",
            now + (25L * 60 * 60 * 1000L)
        )
        assertThat(expiredMiss).isNull()
    }

    @Test
    fun `pickBestSongOrAlbumViewUrl strictly validates title artist and album`() {
        val candidates = listOf(
            AnimatedArtworkRepository.SongCandidate(
                artistName = "Daft Punk",
                trackName = "Instant Crush (Karaoke Version)",
                albumName = "Karaoke Party Hits",
                albumViewUrl = "https://music.apple.com/us/album/karaoke/1?i=1"
            ),
            AnimatedArtworkRepository.SongCandidate(
                artistName = "Daft Punk",
                trackName = "Instant Crush (feat. Julian Casablancas)",
                albumName = "Random Access Memories",
                albumViewUrl = "https://music.apple.com/us/album/random-access-memories/617154241?i=617154366"
            ),
            AnimatedArtworkRepository.SongCandidate(
                artistName = "Daft Punk",
                trackName = "Instant Crush",
                albumName = "Greatest Remixes Live",
                albumViewUrl = "https://music.apple.com/us/album/greatest-remixes/999?i=2"
            )
        )

        val exact = AnimatedArtworkRepository.pickBestSongOrAlbumViewUrl(
            queryArtist = "Daft Punk",
            queryTitle = "Instant Crush",
            queryAlbum = "Random Access Memories",
            candidates = candidates
        )
        assertThat(exact).isEqualTo("https://music.apple.com/us/album/random-access-memories/617154241")

        // Unrelated album must not match confidently
        val wrongAlbum = AnimatedArtworkRepository.pickBestSongOrAlbumViewUrl(
            queryArtist = "Daft Punk",
            queryTitle = "Instant Crush",
            queryAlbum = "Discovery",
            candidates = candidates
        )
        assertThat(wrongAlbum).isNull()
    }

    @Test
    fun `extractAlbumMotionAssets extracts both square and tall album motion slots`() {
        val payload = mapOf(
            "sections" to listOf(
                mapOf(
                    "videoArtwork" to mapOf(
                        "dictionary" to mapOf(
                            "motionAlbumSquare1x1" to mapOf(
                                "video" to "https://mvod.itunes.apple.com/square.m3u8",
                                "previewFrame" to mapOf("bgColor" to "102030")
                            ),
                            "motionAlbumTall3x4" to mapOf(
                                "video" to "https://mvod.itunes.apple.com/tall.m3u8"
                            )
                        )
                    )
                )
            )
        )

        val assets = AnimatedArtworkRepository.extractAlbumMotionAssets(payload)
        assertThat(assets).isNotNull()
        assertThat(assets!!.squareVideoUrl).isEqualTo("https://mvod.itunes.apple.com/square.m3u8")
        assertThat(assets.tallVideoUrl).isEqualTo("https://mvod.itunes.apple.com/tall.m3u8")
        assertThat(assets.bestFor(preferTall = true)).isEqualTo("https://mvod.itunes.apple.com/tall.m3u8")
        assertThat(assets.bestFor(preferTall = false)).isEqualTo("https://mvod.itunes.apple.com/square.m3u8")
        assertThat(assets.bgColorHex).isEqualTo("102030")
    }

    @Test
    fun `pickBestSongOrAlbumViewUrl handles deluxe and single suffixes cleanly`() {
        val candidates = listOf(
            AnimatedArtworkRepository.SongCandidate(
                artistName = "Ariana Grande & Nicki Minaj",
                trackName = "Side To Side (feat. Nicki Minaj)",
                albumName = "Dangerous Woman (Deluxe)",
                albumViewUrl = "https://music.apple.com/us/album/dangerous-woman-deluxe/1440850516?i=1440850525"
            )
        )
        val matched = AnimatedArtworkRepository.pickBestSongOrAlbumViewUrl(
            queryArtist = "Ariana Grande",
            queryTitle = "Side To Side (feat. Nicki Minaj)",
            queryAlbum = "Dangerous Woman - Single",
            candidates = candidates
        )
        assertThat(matched).isEqualTo("https://music.apple.com/us/album/dangerous-woman-deluxe/1440850516")
    }
}
