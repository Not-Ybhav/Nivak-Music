package com.nivak.player

import com.google.common.truth.Truth.assertThat
import com.nivak.player.domain.search.FuzzySearchEngine
import org.junit.Test
import kotlin.system.measureTimeMillis

class FuzzySearchEngineTest {

    private data class Track(val id: Long, val title: String, val artist: String, val album: String)

    private fun buildEngine(tracks: List<Track>): FuzzySearchEngine<Track> {
        return FuzzySearchEngine<Track>(
            idSelector = { it.id },
            primaryTextSelector = { it.title },
            secondaryTextSelector = { it.artist },
            extraTextSelector = { it.album }
        ).also { it.buildIndex(tracks) }
    }

    private val sampleLibrary = listOf(
        Track(1, "Blinding Lights", "The Weeknd", "After Hours"),
        Track(2, "Save Your Tears", "The Weeknd", "After Hours"),
        Track(3, "Starboy", "The Weeknd", "Starboy"),
        Track(4, "Bohemian Rhapsody", "Queen", "A Night at the Opera"),
        Track(5, "Déjà Vu", "Olivia Rodrigo", "SOUR"),
        Track(6, "Clair de Lune", "Claude Debussy", "Suite bergamasque"),
        Track(7, "Midnight City", "M83", "Hurry Up, We're Dreaming"),
        Track(8, "Symphony No. 9", "Ludwig van Beethoven", "Beethoven Works")
    )

    @Test
    fun typoWekend_findsTheWeekndTracks() {
        val engine = buildEngine(sampleLibrary)
        val results = engine.search("Wekend")
        assertThat(results).isNotEmpty()
        assertThat(results.take(3).map { it.artist }).contains("The Weeknd")
    }

    @Test
    fun accentAndPunctuationNormalized_findsDejaVu() {
        val engine = buildEngine(sampleLibrary)
        val results = engine.search("deja-vu!")
        assertThat(results.first().title).isEqualTo("Déjà Vu")
    }

    @Test
    fun partialQuery_findsMatchingTrack() {
        val engine = buildEngine(sampleLibrary)
        val results = engine.search("midn")
        assertThat(results.map { it.title }).contains("Midnight City")
    }

    @Test
    fun phoneticMatch_findsBeethovenWithTypo() {
        val engine = buildEngine(sampleLibrary)
        val results = engine.search("Bethovn")
        assertThat(results.map { it.artist }).contains("Ludwig van Beethoven")
    }

    @Test
    fun blankQuery_returnsEmpty() {
        val engine = buildEngine(sampleLibrary)
        assertThat(engine.search("   ")).isEmpty()
    }

    @Test
    fun searchPerformanceOn10kTracks_staysFast() {
        val largeLibrary = (1..10_000).map { i ->
            Track(
                id = i.toLong(),
                title = if (i == 7777) "Blinding Lights" else "Track Number $i Echoes",
                artist = if (i == 7777) "The Weeknd" else "Artist ${(i % 500)}",
                album = "Album ${(i % 1000)}"
            )
        }
        val engine = buildEngine(largeLibrary)
        lateinit var results: List<Track>
        val elapsedMs = measureTimeMillis {
            results = engine.search("Wekend")
        }
        assertThat(results.map { it.id }).contains(7777L)
        assertThat(elapsedMs).isLessThan(500L)
    }
}
