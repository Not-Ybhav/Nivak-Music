package com.nivak.player.domain.model

import java.util.Locale

/**
 * Canonical artist grouping helper ensuring each artist gets exactly one Library entry
 * even when track tags vary in casing, whitespace, featured credits ("feat.", "ft."),
 * or multi-artist separators (",", ";", "/", "&", "x").
 */
object ArtistGrouping {

    private val FEAT_SPLIT_REGEX = Regex(
        """\s*(?:[\(\[]\s*(?:feat\.?|ft\.?|featuring|with)\b.*$|\b(?:feat\.?|ft\.?|featuring)\b.*$)""",
        RegexOption.IGNORE_CASE
    )
    private val MULTI_ARTIST_SEP_REGEX = Regex("""\s*(?:;|/|\s&\s|\sx\s|,\s*)\s*""", RegexOption.IGNORE_CASE)
    private val WHITESPACE_REGEX = Regex("""\s+""")

    // Preserved band/duo names that legitimately contain a comma or ampersand
    private val PROTECTED_DUO_KEYS = setOf(
        "tyler, the creator",
        "simon & garfunkel",
        "hall & oates",
        "earth, wind & fire",
        "florence + the machine",
        "brooks & dunn",
        "marcus & martinus"
    )

    /** Lowercase, single-spaced comparison key for an artist string. */
    fun normalizeKey(raw: String): String =
        raw.trim().replace(WHITESPACE_REGEX, " ").lowercase(Locale.ROOT)

    /** Strips featured-artist suffixes ("feat. ...", "ft. ...", "(with ...)") while preserving casing. */
    fun stripFeaturedCredits(raw: String): String {
        val cleaned = raw.trim().replace(WHITESPACE_REGEX, " ")
        val stripped = FEAT_SPLIT_REGEX.replace(cleaned, "").trim().trimEnd(',', '&', ';', '/')
        return stripped.ifBlank { cleaned }
    }

    /** Extracts the leading primary artist token before multi-artist delimiters. */
    private fun extractLeadingArtist(stripped: String): String {
        val key = normalizeKey(stripped)
        if (key in PROTECTED_DUO_KEYS) return stripped
        val parts = MULTI_ARTIST_SEP_REGEX.split(stripped, limit = 2)
        return parts.firstOrNull()?.trim().orEmpty().ifBlank { stripped }
    }

    /**
     * Resolves a canonical grouping key for [rawArtist].
     * Multi-artist credits ("A, B", "A & B") fold into "A" whenever "A" exists as a
     * standalone artist in [standaloneKeys]; featured credits ("A feat. B") always fold into "A".
     */
    fun canonicalKey(rawArtist: String, standaloneKeys: Set<String> = emptySet()): String {
        val stripped = stripFeaturedCredits(rawArtist)
        val strippedKey = normalizeKey(stripped)
        if (strippedKey.isBlank() || strippedKey == "<unknown>") return "unknown artist"
        if (strippedKey in PROTECTED_DUO_KEYS) return strippedKey

        val leading = extractLeadingArtist(stripped)
        val leadingKey = normalizeKey(leading)
        if (leadingKey != strippedKey && leadingKey.isNotBlank()) {
            if (standaloneKeys.isEmpty() || leadingKey in standaloneKeys) {
                return leadingKey
            }
        }
        return strippedKey
    }

    /**
     * Groups songs so there is strictly one entry per canonical artist, picking the most
     * frequently used clean display name (preferring proper mixed case over all-lowercase).
     */
    fun groupSongsByArtist(songs: List<Song>): Map<String, List<Song>> {
        if (songs.isEmpty()) return emptyMap()

        // Pass 1: discover all standalone artist keys (tags without multi-artist separators)
        val standaloneKeys = mutableSetOf<String>()
        for (song in songs) {
            val stripped = stripFeaturedCredits(song.artist)
            val key = normalizeKey(stripped)
            if (key.isBlank() || key == "<unknown>") continue
            if (key in PROTECTED_DUO_KEYS || !MULTI_ARTIST_SEP_REGEX.containsMatchIn(stripped)) {
                standaloneKeys += key
            }
        }

        // Pass 2: bucket songs by canonical key (case-insensitive, one bucket per artist)
        val buckets = LinkedHashMap<String, MutableList<Song>>()
        for (song in songs) {
            val key = canonicalKey(song.artist, standaloneKeys)
            buckets.getOrPut(key) { mutableListOf() }.add(song)
        }

        // Pass 3: choose the best display name for each bucket
        val result = LinkedHashMap<String, List<Song>>(buckets.size)
        for ((key, tracks) in buckets) {
            if (key == "unknown artist") {
                result["Unknown Artist"] = tracks
                continue
            }
            val displayName = tracks
                .map { stripFeaturedCredits(it.artist) }
                .filter { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
                .groupingBy { name ->
                    val stripped = extractLeadingArtist(name)
                    if (normalizeKey(stripped) == key) stripped else name
                }
                .eachCount()
                .maxWithOrNull(
                    compareBy<Map.Entry<String, Int>> { entry ->
                        // Prefer entries whose exact normalized form matches the canonical key
                        if (normalizeKey(entry.key) == key) 1 else 0
                    }
                        .thenBy { it.value }
                        .thenBy { entry ->
                            // Prefer properly capitalized display name over all-lowercase
                            if (entry.key.any { ch -> ch.isUpperCase() }) 1 else 0
                        }
                )?.key ?: tracks.first().artist.trim().ifBlank { "Unknown Artist" }

            result[displayName] = tracks
        }
        return result
    }

    /** Returns every song belonging to the canonical artist matching [artistName]. */
    fun songsForArtist(songs: List<Song>, artistName: String): List<Song> {
        val targetKey = canonicalKey(artistName)
        val grouped = groupSongsByArtist(songs)
        val exactMatch = grouped.entries.firstOrNull { normalizeKey(it.key) == targetKey }
        if (exactMatch != null) return exactMatch.value

        // Fallback: check leading canonical key across all buckets
        val standaloneKeys = songs
            .map { stripFeaturedCredits(it.artist) }
            .filter { !MULTI_ARTIST_SEP_REGEX.containsMatchIn(it) || normalizeKey(it) in PROTECTED_DUO_KEYS }
            .map { normalizeKey(it) }
            .toSet()
        return songs.filter { canonicalKey(it.artist, standaloneKeys) == targetKey }
    }
}
