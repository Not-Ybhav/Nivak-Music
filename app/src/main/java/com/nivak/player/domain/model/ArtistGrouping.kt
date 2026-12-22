package com.nivak.player.domain.model

import java.util.Locale

/**
 * Canonical artist and album grouping helpers ensuring:
 *  - Strictly one Library entry per artist even when tags vary in casing, whitespace,
 *    featured credits ("feat.", "ft."), or multi-artist separators (",", ";", "/", "&", "x").
 *  - Protected band/artist names containing commas or ampersands (e.g. "Tyler, the Creator")
 *    stay intact even when followed by featured/collab artists ("Tyler, the Creator, Doechii").
 *  - Strictly one Album card per album even when individual tracks carry different per-track
 *    or featured artist tags (e.g. "Graduation" with "Kanye West, Lil Wayne" & "Kanye West").
 */
object ArtistGrouping {

    private val FEAT_SPLIT_REGEX = Regex(
        """\s*(?:[\(\[]\s*(?:feat\.?|ft\.?|featuring|with)\b.*$|\b(?:feat\.?|ft\.?|featuring)\b.*$)""",
        RegexOption.IGNORE_CASE
    )
    private val MULTI_ARTIST_SEP_REGEX = Regex("""\s*(?:;|/|\s&\s|\sx\s|,\s*)\s*""", RegexOption.IGNORE_CASE)
    private val WHITESPACE_REGEX = Regex("""\s+""")

    // Preserved band/duo/stage names that legitimately contain a comma or ampersand
    private val PROTECTED_DUO_KEYS = listOf(
        "tyler, the creator",
        "earth, wind & fire",
        "simon & garfunkel",
        "hall & oates",
        "florence + the machine",
        "brooks & dunn",
        "marcus & martinus",
        "crosby, stills & nash",
        "crosby, stills, nash & young",
        "emerson, lake & palmer",
        "peter, paul and mary"
    ).sortedByDescending { it.length }

    /** Lowercase, single-spaced comparison key for an artist or album string. */
    fun normalizeKey(raw: String): String =
        raw.trim().replace(WHITESPACE_REGEX, " ").lowercase(Locale.ROOT)

    /** Strips featured-artist suffixes ("feat. ...", "ft. ...", "(with ...)") while preserving casing. */
    fun stripFeaturedCredits(raw: String): String {
        val cleaned = raw.trim().replace(WHITESPACE_REGEX, " ")
        val stripped = FEAT_SPLIT_REGEX.replace(cleaned, "").trim().trimEnd(',', '&', ';', '/')
        return stripped.ifBlank { cleaned }
    }

    /**
     * If [stripped] starts with a known protected name (like "Tyler, the Creator"), returns
     * that exact leading substring so subsequent ", Doechii" collabs don't split on the first comma.
     */
    private fun matchProtectedPrefix(stripped: String): String? {
        val key = normalizeKey(stripped)
        for (duo in PROTECTED_DUO_KEYS) {
            if (key == duo) return stripped
            if (key.startsWith(duo)) {
                val tail = key.substring(duo.length)
                if (tail.isNotEmpty() && MULTI_ARTIST_SEP_REGEX.find(tail)?.range?.first == 0) {
                    return stripped.substring(0, duo.length.coerceAtMost(stripped.length)).trim()
                }
            }
        }
        return null
    }

    /** Extracts the leading primary artist token before multi-artist delimiters. */
    fun extractLeadingArtist(raw: String): String {
        val stripped = stripFeaturedCredits(raw)
        val protected = matchProtectedPrefix(stripped)
        if (protected != null) return protected
        val parts = MULTI_ARTIST_SEP_REGEX.split(stripped, limit = 2)
        return parts.firstOrNull()?.trim().orEmpty().ifBlank { stripped }
    }

    /** True when [stripped] has no extra collaborating artists beyond a single artist or protected duo. */
    private fun isStandaloneArtist(stripped: String): Boolean {
        val key = normalizeKey(stripped)
        if (key.isBlank() || key == "<unknown>") return false
        if (PROTECTED_DUO_KEYS.contains(key)) return true
        if (matchProtectedPrefix(stripped) != null) return false
        return !MULTI_ARTIST_SEP_REGEX.containsMatchIn(stripped)
    }

    /**
     * Builds the set of canonical standalone artist keys, plus leading-artist keys that appear
     * across multiple distinct multi-artist strings (e.g. "T-Pain, Akon" & "T-Pain, Yung Joc"
     * both fold under "t-pain" even when no solo "T-Pain" track exists!).
     */
    private fun buildCollapseKeys(rawArtists: List<String>): Set<String> {
        val standaloneKeys = mutableSetOf<String>()
        val leadingVariants = mutableMapOf<String, MutableSet<String>>()

        for (raw in rawArtists) {
            val stripped = stripFeaturedCredits(raw)
            val fullKey = normalizeKey(stripped)
            if (fullKey.isBlank() || fullKey == "<unknown>") continue

            if (isStandaloneArtist(stripped)) {
                standaloneKeys += fullKey
            } else {
                val leadKey = normalizeKey(extractLeadingArtist(stripped))
                if (leadKey.isNotBlank() && leadKey != "<unknown>") {
                    leadingVariants.getOrPut(leadKey) { mutableSetOf() }.add(fullKey)
                }
            }
        }

        // Collapse any leading artist shared by 2+ collab strings (e.g. "JAŸ-Z, Kanye West" + "JAŸ-Z, Kanye West, Frank")
        val collapseKeys = standaloneKeys.toMutableSet()
        for ((leadKey, variants) in leadingVariants) {
            if (variants.size >= 2) {
                collapseKeys += leadKey
            }
        }
        return collapseKeys
    }

    /**
     * Resolves a canonical grouping key for [rawArtist].
     * Protected prefixes ("Tyler, the Creator, Doechii") always fold into "tyler, the creator".
     * Multi-artist credits ("A, B", "A & B") fold into "A" whenever "A" is in [collapseKeys]
     * (or always when [collapseKeys] is empty).
     */
    fun canonicalKey(rawArtist: String, collapseKeys: Set<String> = emptySet()): String {
        val stripped = stripFeaturedCredits(rawArtist)
        val strippedKey = normalizeKey(stripped)
        if (strippedKey.isBlank() || strippedKey == "<unknown>") return "unknown artist"
        if (strippedKey in PROTECTED_DUO_KEYS) return strippedKey

        val protectedPrefix = matchProtectedPrefix(stripped)
        if (protectedPrefix != null) return normalizeKey(protectedPrefix)

        val leading = extractLeadingArtist(stripped)
        val leadingKey = normalizeKey(leading)
        if (leadingKey != strippedKey && leadingKey.isNotBlank()) {
            if (collapseKeys.isEmpty() || leadingKey in collapseKeys) {
                return leadingKey
            }
        }
        return strippedKey
    }

    /**
     * Canonical album grouping key ensuring one card per album even when tracks have different
     * per-track featured artists (e.g. "Graduation" by "Kanye West" and "Kanye West, Lil Wayne").
     * Still keeps genuinely unrelated albums with the same title separate (e.g. two different
     * artists' "Greatest Hits").
     */
    fun albumKey(song: Song, collapseKeys: Set<String> = emptySet()): String {
        val albumNorm = normalizeKey(song.album).ifBlank { "unknown album" }
        val rawArtist = song.albumArtist.ifBlank { song.artist }
        // For albums, always anchor to the primary leading artist so collab tracks NEVER fork a duplicate album card
        val artistKey = if (albumNorm == "unknown album") {
            "unknown artist"
        } else {
            val lead = canonicalKey(rawArtist, collapseKeys)
            val primaryLead = normalizeKey(extractLeadingArtist(lead))
            if (primaryLead.isNotBlank() && primaryLead != "<unknown>") primaryLead else lead
        }
        return "$albumNorm||$artistKey"
    }

    /**
     * Groups songs into strictly one [Album] bucket per album, returning a map keyed by
     * canonical album key.
     */
    fun groupSongsByAlbum(songs: List<Song>): List<Album> {
        if (songs.isEmpty()) return emptyList()
        val collapseKeys = buildCollapseKeys(songs.map { it.albumArtist.ifBlank { it.artist } })
        val buckets = LinkedHashMap<String, MutableList<Song>>()
        for (song in songs) {
            val key = albumKey(song, collapseKeys)
            buckets.getOrPut(key) { mutableListOf() }.add(song)
        }
        return buckets.map { (key, tracks) ->
            val displayTitle = tracks
                .map { it.album.trim() }
                .filter { it.isNotBlank() }
                .groupingBy { it }
                .eachCount()
                .maxWithOrNull(
                    compareBy<Map.Entry<String, Int>> { it.value }
                        .thenBy { if (it.key.any { ch -> ch.isUpperCase() }) 1 else 0 }
                )?.key ?: "Unknown Album"

            val primaryArtistKey = key.substringAfter("||", "")
            val displayArtist = pickBestArtistDisplayName(
                tracks.map { it.albumArtist.ifBlank { it.artist } },
                primaryArtistKey
            )

            // Prefer cover art from a solo/primary track matching the album display artist
            val bestArtwork = tracks
                .firstOrNull { it.artworkUri != null && normalizeKey(stripFeaturedCredits(it.artist)) == normalizeKey(displayArtist) }
                ?.artworkUri
                ?: tracks.firstOrNull { it.artworkUri != null }?.artworkUri

            Album(
                key = key,
                title = displayTitle,
                artist = displayArtist,
                artworkUri = bestArtwork,
                songCount = tracks.size,
                totalDurationMs = tracks.sumOf { it.durationMs },
                year = tracks.maxOfOrNull { it.year } ?: 0,
                totalPlays = tracks.sumOf { it.playCount },
                latestAddedSec = tracks.maxOfOrNull { it.dateAddedSec } ?: 0L
            )
        }
    }

    /** Returns every song belonging to the canonical album matching [albumKey]. */
    fun songsForAlbum(songs: List<Song>, albumKey: String): List<Song> {
        if (songs.isEmpty()) return emptyList()
        val collapseKeys = buildCollapseKeys(songs.map { it.albumArtist.ifBlank { it.artist } })
        val direct = songs.filter { albumKey(it, collapseKeys) == albumKey }
        if (direct.isNotEmpty()) return direct

        // Legacy fallback for routes formatted as "Title||RawAlbumArtist"
        val titlePart = albumKey.substringBefore("||")
        val artistPart = albumKey.substringAfter("||", "")
        val targetNormKey = "${normalizeKey(titlePart)}||${normalizeKey(extractLeadingArtist(canonicalKey(artistPart, collapseKeys)))}"
        return songs.filter {
            albumKey(it, collapseKeys) == targetNormKey ||
                "${it.album}||${it.albumArtist}" == albumKey
        }
    }

    private fun pickBestArtistDisplayName(rawArtists: List<String>, targetKey: String): String {
        if (targetKey == "unknown artist") return "Unknown Artist"
        val candidates = rawArtists
            .map { stripFeaturedCredits(it) }
            .filter { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
        if (candidates.isEmpty()) return "Unknown Artist"

        return candidates
            .groupingBy { name ->
                val leading = extractLeadingArtist(name)
                if (normalizeKey(leading) == targetKey) leading else name
            }
            .eachCount()
            .maxWithOrNull(
                compareBy<Map.Entry<String, Int>> { entry ->
                    if (normalizeKey(entry.key) == targetKey) 1 else 0
                }
                    .thenBy { it.value }
                    .thenBy { entry ->
                        if (entry.key.any { ch -> ch.isUpperCase() }) 1 else 0
                    }
            )?.key ?: candidates.first()
    }

    /**
     * Groups songs so there is strictly one entry per canonical artist, picking the most
     * frequently used clean display name (preferring proper mixed case over all-lowercase).
     */
    fun groupSongsByArtist(songs: List<Song>): Map<String, List<Song>> {
        if (songs.isEmpty()) return emptyMap()

        val collapseKeys = buildCollapseKeys(songs.map { it.artist })

        val buckets = LinkedHashMap<String, MutableList<Song>>()
        for (song in songs) {
            val key = canonicalKey(song.artist, collapseKeys)
            buckets.getOrPut(key) { mutableListOf() }.add(song)
        }

        val result = LinkedHashMap<String, List<Song>>(buckets.size)
        for ((key, tracks) in buckets) {
            val displayName = pickBestArtistDisplayName(tracks.map { it.artist }, key)
            result[displayName] = tracks
        }
        return result
    }

    /** Returns every song belonging to the canonical artist matching [artistName]. */
    fun songsForArtist(songs: List<Song>, artistName: String): List<Song> {
        val collapseKeys = buildCollapseKeys(songs.map { it.artist })
        val targetKey = canonicalKey(artistName, collapseKeys)
        val grouped = groupSongsByArtist(songs)
        val exactMatch = grouped.entries.firstOrNull { normalizeKey(it.key) == targetKey }
        if (exactMatch != null) return exactMatch.value
        return songs.filter { canonicalKey(it.artist, collapseKeys) == targetKey }
    }
}
