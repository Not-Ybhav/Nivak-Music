package com.nivak.player.domain.mix

import com.nivak.player.domain.model.ArtistGrouping
import com.nivak.player.domain.model.Mix
import com.nivak.player.domain.model.Song

/**
 * On-device heuristic mix generator. Fully offline, deterministic, and fast.
 */
object MixGenerator {

    private val LATE_NIGHT_GENRES = setOf(
        "ambient", "chill", "lo-fi", "lofi", "jazz", "r&b", "rnb", "soul",
        "acoustic", "classical", "downtempo", "ballad", "dream pop", "indie folk", "sleep"
    )

    fun generateMixes(
        songs: List<Song>,
        lateNightHistoryIds: Set<Long>
    ): List<Mix> {
        if (songs.isEmpty()) return emptyList()
        val mixes = mutableListOf<Mix>()

        // 1. Most-played Artist Mix
        val topArtistGroup = ArtistGrouping.groupSongsByArtist(songs)
            .filterKeys { it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true) }
            .maxByOrNull { (_, tracks) -> tracks.sumOf { it.playCount } * 10 + tracks.size }
        if (topArtistGroup != null && topArtistGroup.value.size >= 2) {
            val tracks = topArtistGroup.value.sortedByDescending { it.playCount }
            mixes += Mix(
                id = "mix_top_artist",
                title = "${topArtistGroup.key} Mix",
                subtitle = "Your most-played artist • ${tracks.size} tracks",
                artworkUri = tracks.firstOrNull { it.artworkUri != null }?.artworkUri,
                songIds = tracks.map { it.id },
                accentHex = 0xFF7C3AED
            )
        }

        // 2. Late Night Mix (history from 21:00-05:00 + chill/ambient genres)
        val lateNightTracks = songs.filter { song ->
            song.id in lateNightHistoryIds ||
                LATE_NIGHT_GENRES.any { g -> song.genre.lowercase().contains(g) }
        }.sortedByDescending { (if (it.id in lateNightHistoryIds) 100 else 0) + it.playCount }
            .ifEmpty {
                songs.sortedByDescending { it.durationMs }.take(20)
            }
        if (lateNightTracks.size >= 2) {
            val sample = lateNightTracks.take(25)
            mixes += Mix(
                id = "mix_late_night",
                title = "Late Night Mix",
                subtitle = "Smooth & ambient • ${sample.size} tracks",
                artworkUri = sample.firstOrNull { it.artworkUri != null }?.artworkUri,
                songIds = sample.map { it.id },
                accentHex = 0xFF1E3A8A
            )
        }

        // 3. Recently Added Mix
        val recentlyAdded = songs.sortedByDescending { it.dateAddedSec }.take(25)
        if (recentlyAdded.isNotEmpty()) {
            mixes += Mix(
                id = "mix_recently_added",
                title = "Recently Added Mix",
                subtitle = "Fresh on your device • ${recentlyAdded.size} tracks",
                artworkUri = recentlyAdded.firstOrNull { it.artworkUri != null }?.artworkUri,
                songIds = recentlyAdded.map { it.id },
                accentHex = 0xFF0F766E
            )
        }

        // 4. Hi-Res Lossless Mix (if user has lossless tracks)
        val lossless = songs.filter { it.isLossless }.sortedByDescending { it.bitDepth * 1_000_000 + it.sampleRateHz }
        if (lossless.size >= 2) {
            mixes += Mix(
                id = "mix_hires",
                title = "Hi-Res Lossless Mix",
                subtitle = "FLAC, ALAC & WAV • ${lossless.size} tracks",
                artworkUri = lossless.firstOrNull { it.artworkUri != null }?.artworkUri,
                songIds = lossless.take(30).map { it.id },
                accentHex = 0xFFB45309
            )
        }

        // 5. Top Genre Mixes (up to 2)
        val genreGroups = songs
            .filter { it.genre.isNotBlank() && !it.genre.equals("Unknown", ignoreCase = true) }
            .groupBy { it.genre.trim() }
            .filterValues { it.size >= 3 }
            .entries
            .sortedByDescending { (_, list) -> list.sumOf { it.playCount } + list.size }
            .take(2)

        val genreColors = listOf(0xFFBE123C, 0xFF0369A1)
        genreGroups.forEachIndexed { idx, (genre, list) ->
            val ordered = list.sortedByDescending { it.playCount }.take(30)
            mixes += Mix(
                id = "mix_genre_${genre.lowercase().replace(" ", "_")}",
                title = "$genre Essentials",
                subtitle = "On-device mix • ${ordered.size} tracks",
                artworkUri = ordered.firstOrNull { it.artworkUri != null }?.artworkUri,
                songIds = ordered.map { it.id },
                accentHex = genreColors.getOrElse(idx) { 0xFF4F46E5 }
            )
        }

        return mixes
    }

    fun topPicks(songs: List<Song>, limit: Int = 12): List<Song> {
        val now = System.currentTimeMillis()
        val weekMs = 7L * 24 * 60 * 60 * 1000
        return songs.sortedByDescending { song ->
            val recencyBonus = if (song.lastPlayedAt > 0L) {
                val age = (now - song.lastPlayedAt).coerceAtLeast(0L)
                (1.0 - (age.toDouble() / weekMs)).coerceIn(0.0, 1.0) * 18.0
            } else 0.0
            val playScore = song.playCount * 5.0
            val likeBonus = if (song.isLiked) 15.0 else 0.0
            val pinBonus = if (song.isPinned) 12.0 else 0.0
            val losslessBonus = if (song.isLossless) 2.0 else 0.0
            playScore + recencyBonus + likeBonus + pinBonus + losslessBonus
        }.take(limit)
    }

    fun speedDial(songs: List<Song>, limit: Int = 9): List<Song> {
        val pinned = songs.filter { it.isPinned }.sortedBy { it.pinOrder }
        val pinnedIds = pinned.map { it.id }.toSet()
        val fill = songs
            .filter { it.id !in pinnedIds }
            .sortedWith(compareByDescending<Song> { it.playCount }.thenByDescending { it.lastPlayedAt }.thenByDescending { it.isLiked })
        return (pinned + fill).take(limit)
    }
}
