package com.nivak.player.data.ytmusic

import java.util.Locale
import java.util.regex.Pattern
import kotlin.math.log10

/**
 * Clean-room search query normalization, intent classification, derivative filtering,
 * and fame/popularity song ranking modelled after Obsidian-Music's search pipeline.
 */
object SearchRankingEngine {

    data class QueryIntent(
        val rawQuery: String,
        val coreTokens: List<String>,
        val coreQuery: String,
        val preferLatest: Boolean,
        val wantsEditorialOrSoundtrack: Boolean,
        val wantsSongsExplicitly: Boolean,
        val wantsRemix: Boolean,
        val wantsCover: Boolean,
        val wantsSlowed: Boolean,
        val wantsLofi: Boolean,
        val wantsInstrumental: Boolean,
        val wantsLive: Boolean
    )

    private val VIDEO_TAG_REGEX = Pattern.compile(
        """(?i)\s*[\(\[\{]\s*(?:official\s+(?:music\s+)?video|official\s+audio|audio|visualizer|lyric\s+video|lyrics|4k|hd|remastered|video\s+clip)\s*[\)\]\}]"""
    )

    private val FEAT_BRACKET_REGEX = Pattern.compile(
        """(?i)\s*[\(\[\{]\s*(?:feat|ft|featuring)\.?\s+[^)\]\}]+[\)\]\}]"""
    )

    private val FEAT_INLINE_REGEX = Pattern.compile(
        """(?i)\s+(?:feat|ft|featuring)\.?\s+.*$"""
    )

    private val TOPIC_SUFFIX_REGEX = Pattern.compile("""(?i)\s*-\s*topic\b""")
    private val VEVO_SUFFIX_REGEX = Pattern.compile("""(?i)\bvevo\b""")
    private val CLEAN_PUNCTUATION_REGEX = Pattern.compile("""[^\p{L}\p{N}\p{M}\s]""")
    private val WHITESPACE_REGEX = Pattern.compile("""\s+""")

    private val TYPE_KEYWORDS = setOf("song", "video", "artist", "album", "single", "ep", "playlist", "live")
    private val SUBTITLE_SPLIT_REGEX = Regex("""\s*[•·・|]\s*|\s+[\.\-\u2013\u2014]\s*|(?<=\w)\s*\.\s+""")
    private val DURATION_REGEX = Regex("""^\d{1,2}:\d{2}(?::\d{2})?$""")
    private val YEAR_REGEX = Regex("""^(?:19|20)\d{2}$""")

    private val FILLER_TOKENS = setOf(
        "song", "songs", "music", "track", "tracks", "audio", "video",
        "latest", "new", "recent", "trending", "top", "best", "all",
        "hit", "hits", "full", "official", "playlist", "mix"
    )

    private val SONG_EXPLICIT_TOKENS = setOf("song", "songs", "track", "tracks", "music", "audio")
    private val RECENCY_TOKENS = setOf("latest", "new", "recent", "trending", "2025", "2026")

    private val EDITORIAL_HINTS = setOf(
        "hindi", "english", "punjabi", "tamil", "telugu", "bollywood", "hollywood",
        "haryanvi", "bhojpuri", "marathi", "bengali", "pop", "hip", "rap", "rock",
        "indie", "edm", "lofi", "movie", "film", "ost", "bgm", "soundtrack",
        "trailer", "theme", "game", "gta"
    )

    private val ALTERED_TAG_PATTERNS = listOf(
        "remix" to Regex("""\b(?:remix|remixes|rmx|refix|flip|bootleg|mashup)\b""", RegexOption.IGNORE_CASE),
        "slowed" to Regex("""\b(?:slowed|reverb|sped\s*up|speed\s*up|nightcore|daycore|8d)\b""", RegexOption.IGNORE_CASE),
        "cover" to Regex("""\b(?:cover|karaoke|tribute|parody|instrumental)\b""", RegexOption.IGNORE_CASE),
        "lofi" to Regex("""\blo-?fi\b""", RegexOption.IGNORE_CASE),
        "live" to Regex("""\b(?:live\s+(?:at|in|from|version)|unplugged|concert)\b|\(\s*live\s*\)|\[\s*live\s*\]""", RegexOption.IGNORE_CASE),
        "acoustic" to Regex("""\bacoustic\b""", RegexOption.IGNORE_CASE)
    )

    fun normalizeTitle(title: String): String {
        if (title.isBlank()) return ""
        var cleaned = title
        cleaned = VIDEO_TAG_REGEX.matcher(cleaned).replaceAll("")
        cleaned = FEAT_BRACKET_REGEX.matcher(cleaned).replaceAll("")
        cleaned = FEAT_INLINE_REGEX.matcher(cleaned).replaceAll("")
        cleaned = CLEAN_PUNCTUATION_REGEX.matcher(cleaned).replaceAll(" ")
        cleaned = WHITESPACE_REGEX.matcher(cleaned).replaceAll(" ").trim()
        return cleaned.lowercase(Locale.ROOT)
    }

    fun normalizeArtist(artist: String): String {
        if (artist.isBlank()) return ""
        var cleaned = artist
        cleaned = TOPIC_SUFFIX_REGEX.matcher(cleaned).replaceAll("")
        cleaned = VEVO_SUFFIX_REGEX.matcher(cleaned).replaceAll("")
        cleaned = FEAT_BRACKET_REGEX.matcher(cleaned).replaceAll("")
        cleaned = FEAT_INLINE_REGEX.matcher(cleaned).replaceAll("")
        cleaned = CLEAN_PUNCTUATION_REGEX.matcher(cleaned).replaceAll(" ")
        cleaned = WHITESPACE_REGEX.matcher(cleaned).replaceAll(" ").trim()
        return cleaned.lowercase(Locale.ROOT)
    }

    fun isMetadataNoiseToken(token: String): Boolean {
        val lower = token.trim().lowercase(Locale.ROOT)
        if (lower.isEmpty()) return true
        if (lower in TYPE_KEYWORDS) return true
        if (lower.contains("view") || lower.contains("play") || lower.contains("subscriber") ||
            lower.contains("audience") || lower.contains("listener")
        ) return true
        if (lower.endsWith("ago") || lower.contains(" ago")) return true
        if (DURATION_REGEX.matches(lower) || YEAR_REGEX.matches(lower)) return true
        if (lower.matches(Regex("""^[\d,.]+\s*[kmb]?$"""))) return true
        return false
    }

    fun parseSubtitleArtistAndViews(subtitle: String): Pair<String, Long> {
        if (subtitle.isBlank()) return "" to 0L
        val parts = subtitle.split(SUBTITLE_SPLIT_REGEX).map { it.trim().trimEnd('.') }.filter { it.isNotBlank() }
        var cleanArtist = ""
        var parsedViews = 0L

        for (part in parts) {
            val lower = part.lowercase(Locale.ROOT)
            if (lower in TYPE_KEYWORDS) continue
            if (lower.contains("view") || lower.contains("play") || lower.contains("subscriber") ||
                lower.matches(Regex("""(?i)^[\d,.]+\s*[kmb]?$"""))
            ) {
                val digits = Regex("""(?i)([\d,.]+)\s*([kmb])?""").find(part)
                if (digits != null && !YEAR_REGEX.matches(part.trim())) {
                    val numStr = digits.groupValues[1].replace(",", "")
                    val mult = digits.groupValues.getOrNull(2)?.lowercase(Locale.ROOT)
                    val baseNum = numStr.toDoubleOrNull() ?: 0.0
                    val value = when (mult) {
                        "k" -> (baseNum * 1_000L).toLong()
                        "m" -> (baseNum * 1_000_000L).toLong()
                        "b" -> (baseNum * 1_000_000_000L).toLong()
                        else -> baseNum.toLong()
                    }
                    if (value > parsedViews && (lower.contains("view") || lower.contains("play") || mult != null)) {
                        parsedViews = value
                    }
                }
                continue
            }
            if (isMetadataNoiseToken(part)) continue
            if (cleanArtist.isBlank()) cleanArtist = part
        }

        if (cleanArtist.isBlank() && !isMetadataNoiseToken(subtitle) && !subtitle.contains("•") && !subtitle.contains("·")) {
            cleanArtist = subtitle
        }
        return cleanArtist to parsedViews
    }

    fun formatArtistsDisplay(artists: List<String>, fallback: String = ""): String {
        val cleaned = artists.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        return when (cleaned.size) {
            0 -> fallback
            1 -> cleaned[0]
            2 -> "${cleaned[0]} & ${cleaned[1]}"
            else -> "${cleaned.dropLast(1).joinToString(", ")} & ${cleaned.last()}"
        }
    }

    fun extractAlteredVersions(title: String): Set<String> =
        ALTERED_TAG_PATTERNS.mapNotNullTo(HashSet()) { (tag, regex) ->
            if (regex.containsMatchIn(title)) tag else null
        }

    fun analyzeQuery(query: String): QueryIntent {
        val normalized = normalizeTitle(query)
        val tokens = normalized.split(' ').filter { it.isNotBlank() }
        val lower = query.lowercase(Locale.ROOT)
        val preferLatest = tokens.any { it in RECENCY_TOKENS } || lower.contains("latest") || lower.contains("new")
        val coreTokens = tokens.filterNot { it in FILLER_TOKENS }.ifEmpty { tokens }
        val wantsSongsExplicitly = tokens.any { it in SONG_EXPLICIT_TOKENS }
        val wantsEditorialOrSoundtrack =
            (tokens.any { it in EDITORIAL_HINTS } && (tokens.any { it in FILLER_TOKENS } || coreTokens.size >= 2)) ||
                lower.contains("movie") || lower.contains("ost") || lower.contains("soundtrack") ||
                lower.contains("trailer") || lower.contains("gta")
        return QueryIntent(
            rawQuery = query.trim(),
            coreTokens = coreTokens,
            coreQuery = coreTokens.joinToString(" ").ifBlank { query.trim().lowercase(Locale.ROOT) },
            preferLatest = preferLatest,
            wantsEditorialOrSoundtrack = wantsEditorialOrSoundtrack,
            wantsSongsExplicitly = wantsSongsExplicitly,
            wantsRemix = lower.contains("remix") || lower.contains("dj") || lower.contains("mashup"),
            wantsCover = lower.contains("cover") || lower.contains("karaoke") || lower.contains("tribute"),
            wantsSlowed = lower.contains("slowed") || lower.contains("reverb") || lower.contains("sped up") || lower.contains("speed up"),
            wantsLofi = lower.contains("lofi") || lower.contains("lo-fi"),
            wantsInstrumental = lower.contains("instrumental") || lower.contains("piano") ||
                lower.contains("acoustic") || lower.contains("karaoke") || lower.contains("ringtone"),
            wantsLive = lower.contains("live") || lower.contains("unplugged") || lower.contains("concert")
        )
    }

    fun hasStrongMatches(results: List<YtMusicItem>, query: String, minCount: Int = 5): Boolean {
        val intent = analyzeQuery(query)
        if (intent.coreTokens.isEmpty()) return results.size >= minCount
        val strong = results.count { item ->
            item.kind == YtMusicItemKind.SONG &&
                matchedTokenRatio(item, intent.coreTokens) >= 0.5 &&
                !isUnsolicitedDerivative(item.title.lowercase(Locale.ROOT), intent)
        }
        return strong >= minCount
    }

    /**
     * Ranks search results so relevant, famous (high view/play count), and recent official tracks
     * stay at the top while unsolicited covers, slowed edits, or obscure tracks descend naturally.
     */
    fun rankSongs(
        results: List<YtMusicItem>,
        query: String,
        suggestedIds: Set<String> = emptySet()
    ): List<YtMusicItem> {
        if (results.size <= 1) return results
        val intent = analyzeQuery(query)

        val deduped = LinkedHashMap<String, YtMusicItem>(results.size)
        for (item in results) {
            if (item.id.isBlank() || item.kind != YtMusicItemKind.SONG) continue
            val existing = deduped[item.id]
            if (existing == null) {
                deduped[item.id] = item
            } else {
                val mergedArtist = when {
                    existing.artist.isNotBlank() && !isMetadataNoiseToken(existing.artist) && !existing.artist.equals("Unknown Artist", true) -> existing.artist
                    item.artist.isNotBlank() && !isMetadataNoiseToken(item.artist) && !item.artist.equals("Unknown Artist", true) -> item.artist
                    else -> existing.artist.ifBlank { item.artist }
                }
                val mergedMvType = if (existing.isAudioTrack) existing.musicVideoType else item.musicVideoType ?: existing.musicVideoType
                deduped[item.id] = existing.copy(
                    artist = mergedArtist,
                    subtitle = existing.subtitle.ifBlank { item.subtitle },
                    artworkUrl = existing.artworkUrl ?: item.artworkUrl,
                    viewCount = maxOf(existing.viewCount, item.viewCount),
                    recencyScore = maxOf(existing.recencyScore, item.recencyScore),
                    durationSec = if (existing.durationSec > 0) existing.durationSec else item.durationSec,
                    album = existing.album.ifBlank { item.album },
                    albumId = existing.albumId ?: item.albumId,
                    musicVideoType = mergedMvType,
                    counterpart = existing.counterpart ?: item.counterpart,
                    isExplicit = existing.isExplicit || item.isExplicit
                )
            }
        }

        val indexed = deduped.values.toList()
        return indexed
            .mapIndexed { idx, item -> item to scoreResult(item, idx, intent, suggestedIds) }
            .sortedByDescending { it.second }
            .map { it.first }
    }

    private fun scoreResult(
        item: YtMusicItem,
        originalIdx: Int,
        intent: QueryIntent,
        suggestedIds: Set<String>
    ): Double {
        val normTitle = normalizeTitle(item.title)
        val normArtist = normalizeArtist(item.artist)
        val rawLower = item.title.lowercase(Locale.ROOT)
        val derivative = isUnsolicitedDerivative(rawLower, intent)
        var score = 0.0

        val baseRatio = matchedTokenRatio(item, intent.coreTokens)
        val effectiveTokenRatio = if (baseRatio < 0.5 && item.id in suggestedIds && !derivative) 1.0 else baseRatio
        score += effectiveTokenRatio * 24.0

        if (intent.coreQuery.isNotBlank() && normTitle == intent.coreQuery) {
            score += 18.0
        } else if (intent.coreQuery.isNotBlank() && normTitle.contains(intent.coreQuery)) {
            score += 8.0
        }
        if (intent.coreQuery.isNotBlank() && (normArtist == intent.coreQuery || normArtist.contains(intent.coreQuery))) {
            score += 10.0
        }

        if (item.isAudioTrack) score += 4.0
        if (item.artist.endsWith("- Topic", ignoreCase = true) || !item.albumId.isNullOrBlank() || item.album.isNotBlank()) {
            score += 4.0
        }

        if (derivative) {
            score -= 42.0
        } else if (matchesRequestedVariant(rawLower, intent)) {
            score += 28.0
        }

        val fameScore = if (item.viewCount > 0L) {
            log10((item.viewCount + 1L).toDouble()) * 14.0
        } else if (item.isAudioTrack && (item.artist.endsWith("- Topic", ignoreCase = true) || !item.albumId.isNullOrBlank() || item.album.isNotBlank())) {
            28.0
        } else {
            0.0
        }
        score += fameScore

        val recencyWeight = if (intent.preferLatest) 12.0 else 4.0
        score += item.recencyScore.coerceIn(0f, 1f).toDouble() * recencyWeight
        score += (3.0 - originalIdx * 0.12).coerceAtLeast(0.0)
        return score
    }

    private fun matchedTokenRatio(item: YtMusicItem, tokens: List<String>): Double {
        if (tokens.isEmpty()) return 1.0
        val haystack = "${normalizeTitle(item.title)} ${normalizeArtist(item.artist)} ${item.album.lowercase(Locale.ROOT)}"
        val matched = tokens.count { token -> haystack.contains(token) }
        return matched.toDouble() / tokens.size.toDouble()
    }

    private fun matchesRequestedVariant(rawLower: String, intent: QueryIntent): Boolean {
        return (intent.wantsRemix && (rawLower.contains("remix") || rawLower.contains("mashup") || rawLower.contains("dj"))) ||
            (intent.wantsCover && (rawLower.contains("cover") || rawLower.contains("karaoke") || rawLower.contains("tribute"))) ||
            (intent.wantsSlowed && (rawLower.contains("slowed") || rawLower.contains("reverb") || rawLower.contains("sped up") || rawLower.contains("speed up"))) ||
            (intent.wantsLofi && (rawLower.contains("lofi") || rawLower.contains("lo-fi"))) ||
            (intent.wantsInstrumental && (rawLower.contains("instrumental") || rawLower.contains("acoustic") || rawLower.contains("piano"))) ||
            (intent.wantsLive && (rawLower.contains("live") || rawLower.contains("unplugged") || rawLower.contains("concert")))
    }

    fun isUnsolicitedDerivative(rawLower: String, intent: QueryIntent): Boolean {
        return (!intent.wantsRemix && (rawLower.contains("remix") || rawLower.contains("mashup") || rawLower.contains("nonstop") ||
            rawLower.contains("dj mix") || rawLower.contains("club mix") || rawLower.contains("bass boosted") || rawLower.contains("8d"))) ||
            (!intent.wantsCover && (rawLower.contains("cover") || rawLower.contains("karaoke") || rawLower.contains("tribute") || rawLower.contains("parody"))) ||
            (!intent.wantsSlowed && (rawLower.contains("slowed") || rawLower.contains("reverb") || rawLower.contains("sped up") || rawLower.contains("speed up") || rawLower.contains("nightcore"))) ||
            (!intent.wantsLofi && (rawLower.contains("lofi") || rawLower.contains("lo-fi"))) ||
            (!intent.wantsInstrumental && (rawLower.contains("instrumental") || rawLower.contains("acoustic") || rawLower.contains("piano") || rawLower.contains("ringtone"))) ||
            (!intent.wantsLive && (rawLower.contains("(live") || rawLower.contains("[live") || rawLower.contains("live at") || rawLower.contains("unplugged") || rawLower.contains("concert")))
    }
}
