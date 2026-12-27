package com.nivak.player.domain.search

import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Kotlin high-performance fuzzy search engine designed for 10,000+ songs.
 * Combines:
 *  - Unicode diacritic/accent/punctuation/case normalization
 *  - Inverted trigram index for fast candidate pruning (O(candidates) vs O(N))
 *  - Trigram Jaccard similarity
 *  - Bounded Levenshtein distance
 *  - Phonetic key matching (custom Soundex-like phonetic encoder) so "Wekend" finds "The Weeknd"
 */
class FuzzySearchEngine<T>(
    private val idSelector: (T) -> Long,
    private val primaryTextSelector: (T) -> String,
    private val secondaryTextSelector: (T) -> String = { "" },
    private val extraTextSelector: (T) -> String = { "" }
) {
    private class IndexedEntry<T>(
        val item: T,
        val primaryNorm: String,
        val secondaryNorm: String,
        val combinedNorm: String,
        val tokens: List<String>,
        val phoneticTokens: Set<String>,
        val trigrams: Set<String>
    )

    @Volatile
    private var entries: List<IndexedEntry<T>> = emptyList()

    @Volatile
    private var trigramIndex: Map<String, IntArray> = emptyMap()

    @Volatile
    private var phoneticIndex: Map<String, IntArray> = emptyMap()

    fun buildIndex(items: List<T>) {
        val newEntries = ArrayList<IndexedEntry<T>>(items.size)
        val triBuckets = HashMap<String, MutableList<Int>>(items.size * 4)
        val phoBuckets = HashMap<String, MutableList<Int>>(items.size * 2)

        for (i in items.indices) {
            val item = items[i]
            val pNorm = normalize(primaryTextSelector(item))
            val sNorm = normalize(secondaryTextSelector(item))
            val eNorm = normalize(extraTextSelector(item))
            val combined = listOf(pNorm, sNorm, eNorm).filter { it.isNotEmpty() }.joinToString(" ")
            val tokens = combined.split(' ').filter { it.isNotBlank() }.distinct()
            val phoneticTokens = tokens.mapNotNull { phoneticKey(it).takeIf { k -> k.isNotEmpty() } }.toSet()
            val trigrams = extractTrigrams(combined)

            newEntries.add(
                IndexedEntry(
                    item = item,
                    primaryNorm = pNorm,
                    secondaryNorm = sNorm,
                    combinedNorm = combined,
                    tokens = tokens,
                    phoneticTokens = phoneticTokens,
                    trigrams = trigrams
                )
            )

            for (tri in trigrams) {
                triBuckets.getOrPut(tri) { ArrayList() }.add(i)
            }
            for (pk in phoneticTokens) {
                phoBuckets.getOrPut(pk) { ArrayList() }.add(i)
            }
        }

        val triMap = HashMap<String, IntArray>(triBuckets.size)
        for ((k, v) in triBuckets) triMap[k] = v.toIntArray()

        val phoMap = HashMap<String, IntArray>(phoBuckets.size)
        for ((k, v) in phoBuckets) phoMap[k] = v.toIntArray()

        entries = newEntries
        trigramIndex = triMap
        phoneticIndex = phoMap
    }

    fun search(rawQuery: String, limit: Int = 60): List<T> {
        val query = normalize(rawQuery)
        if (query.isEmpty()) return emptyList()

        val localEntries = entries
        if (localEntries.isEmpty()) return emptyList()

        val queryTokens = query.split(' ').filter { it.isNotBlank() }
        val queryPhonetics = queryTokens.mapNotNull { phoneticKey(it).takeIf { k -> k.isNotEmpty() } }
        val queryTrigrams = extractTrigrams(query)

        // For very short queries (1-2 chars), run fast prefix/substring scan
        val candidateIndices: Collection<Int> = if (query.length <= 2) {
            localEntries.indices.filter { idx ->
                val e = localEntries[idx]
                e.primaryNorm.contains(query) || e.secondaryNorm.contains(query) || e.combinedNorm.contains(query)
            }
        } else {
            val hits = HashMap<Int, Int>(256)
            val triIdx = trigramIndex
            for (tri in queryTrigrams) {
                val posting = triIdx[tri] ?: continue
                // Skip overly common trigrams only if query has plenty of others
                if (posting.size > 4000 && queryTrigrams.size > 4) continue
                for (docIdx in posting) {
                    hits[docIdx] = (hits[docIdx] ?: 0) + 1
                }
            }
            val phoIdx = phoneticIndex
            for (pk in queryPhonetics) {
                val posting = phoIdx[pk] ?: continue
                for (docIdx in posting) {
                    hits[docIdx] = (hits[docIdx] ?: 0) + 3
                }
            }
            // Also guarantee exact substring hits if any high-frequency trigrams were skipped
            if (hits.size < 25) {
                for (i in localEntries.indices) {
                    if (localEntries[i].combinedNorm.contains(query)) {
                        hits[i] = (hits[i] ?: 0) + 5
                    }
                }
            }
            // Keep top candidates by rough bucket score to bound Levenshtein cost on 10k+ tracks
            if (hits.size > 450) {
                hits.entries.sortedByDescending { it.value }.take(450).map { it.key }
            } else {
                hits.keys
            }
        }

        val scored = ArrayList<Pair<T, Double>>(min(candidateIndices.size, limit * 2))
        for (idx in candidateIndices) {
            val entry = localEntries[idx]
            val score = scoreEntry(entry, query, queryTokens, queryPhonetics, queryTrigrams)
            if (score >= MIN_SCORE_THRESHOLD) {
                scored.add(entry.item to score)
            }
        }

        return scored
            .sortedWith(compareByDescending<Pair<T, Double>> { it.second }.thenBy { primaryTextSelector(it.first).lowercase() })
            .take(limit)
            .map { it.first }
    }

    private fun scoreEntry(
        entry: IndexedEntry<T>,
        query: String,
        queryTokens: List<String>,
        queryPhonetics: List<String>,
        queryTrigrams: Set<String>
    ): Double {
        var score = 0.0

        // Exact & prefix boosts
        when {
            entry.primaryNorm == query -> score += 100.0
            entry.secondaryNorm == query -> score += 92.0
            entry.primaryNorm.startsWith(query) -> score += 80.0
            entry.secondaryNorm.startsWith(query) -> score += 74.0
            entry.primaryNorm.contains(query) -> score += 62.0
            entry.secondaryNorm.contains(query) -> score += 56.0
            entry.combinedNorm.contains(query) -> score += 45.0
        }

        // Token-level matching: prefix, Levenshtein, and phonetic
        if (queryTokens.isNotEmpty()) {
            var tokenScoreSum = 0.0
            var matchedTokens = 0
            for (qt in queryTokens) {
                var bestForToken = 0.0
                val qtPhonetic = phoneticKey(qt)

                for (dt in entry.tokens) {
                    val tokenMatch = when {
                        dt == qt -> 1.0
                        dt.startsWith(qt) -> 0.88
                        qt.length >= 3 && dt.contains(qt) -> 0.72
                        else -> {
                            val maxDist = when {
                                qt.length <= 3 -> 1
                                qt.length <= 6 -> 2
                                else -> 3
                            }
                            if (abs(dt.length - qt.length) <= maxDist) {
                                val dist = boundedLevenshtein(qt, dt, maxDist)
                                if (dist <= maxDist) {
                                    val sim = 1.0 - (dist.toDouble() / max(qt.length, dt.length))
                                    sim * 0.85
                                } else {
                                    0.0
                                }
                            } else {
                                0.0
                            }
                        }
                    }
                    if (tokenMatch > bestForToken) bestForToken = tokenMatch
                }

                // Phonetic & collapsed-vowel match fallback ("Wekend" -> "Weeknd", "lalu" -> "laalu")
                val qtCollapsed = collapseRepeats(qt)
                for (dt in entry.tokens) {
                    if (dt.length >= 2 && collapseRepeats(dt) == qtCollapsed) {
                        bestForToken = max(bestForToken, 0.92)
                    }
                }
                if (qtPhonetic.isNotEmpty() && qtPhonetic in entry.phoneticTokens) {
                    bestForToken = max(bestForToken, 0.78)
                }

                if (bestForToken > 0.35) matchedTokens++
                tokenScoreSum += bestForToken
            }
            val tokenCoverage = matchedTokens.toDouble() / queryTokens.size
            val avgTokenScore = tokenScoreSum / queryTokens.size
            score += (avgTokenScore * 45.0) * (0.5 + 0.5 * tokenCoverage)
        }

        // Trigram Jaccard similarity
        if (queryTrigrams.isNotEmpty() && entry.trigrams.isNotEmpty()) {
            var intersection = 0
            for (t in queryTrigrams) {
                if (t in entry.trigrams) intersection++
            }
            val union = queryTrigrams.size + entry.trigrams.size - intersection
            if (union > 0) {
                val jaccard = intersection.toDouble() / union
                score += jaccard * 32.0
            }
        }

        // Whole-string similarity boost for artist or title typos
        if (query.length >= 3) {
            val maxDist = if (query.length <= 5) 2 else 3
            val pDist = boundedLevenshtein(query, entry.primaryNorm.take(query.length + maxDist), maxDist)
            if (pDist <= maxDist) {
                score += (1.0 - pDist.toDouble() / max(query.length, 1)) * 22.0
            }
            val sDist = boundedLevenshtein(query, entry.secondaryNorm.take(query.length + maxDist), maxDist)
            if (sDist <= maxDist) {
                score += (1.0 - sDist.toDouble() / max(query.length, 1)) * 20.0
            }
        }

        return score
    }

    companion object {
        private const val MIN_SCORE_THRESHOLD = 22.0
        private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
        // Preserve Unicode combining marks (\p{M}) so Hindi, Punjabi, Tamil, Telugu, etc. vowel signs & halants remain intact!
        private val NON_ALNUM_REGEX = Regex("[^\\p{L}\\p{M}\\p{N}\\s]")
        private val MULTI_SPACE_REGEX = Regex("\\s+")

        /** Collapses repeated consecutive characters so "laalu" == "lalu" and "weeknd" == "weknd". */
        fun collapseRepeats(word: String): String {
            if (word.length <= 1) return word
            val sb = StringBuilder(word.length)
            var prev = '\u0000'
            for (ch in word) {
                if (ch != prev) {
                    sb.append(ch)
                    prev = ch
                }
            }
            return sb.toString()
        }

        /** Scores a candidate title/subtitle against [rawQuery] for smart ranking & Top Result selection. */
        fun scoreTextPair(rawQuery: String, title: String, subtitle: String = ""): Double {
            val q = normalize(rawQuery)
            if (q.isBlank()) return 0.0
            val t = normalize(title)
            val s = normalize(subtitle)
            val qCollapsed = collapseRepeats(q)
            val tCollapsed = collapseRepeats(t)
            var score = when {
                t == q -> 120.0
                tCollapsed == qCollapsed -> 106.0
                t.startsWith(q) -> 92.0
                tCollapsed.startsWith(qCollapsed) -> 84.0
                t.contains(q) -> 72.0
                s == q -> 68.0
                s.contains(q) -> 48.0
                else -> 0.0
            }
            val qTokens = q.split(' ').filter { it.isNotBlank() }
            val cTokens = "$t $s".trim().split(' ').filter { it.isNotBlank() }
            if (qTokens.isNotEmpty() && cTokens.isNotEmpty()) {
                var matched = 0.0
                for (qt in qTokens) {
                    val qtCol = collapseRepeats(qt)
                    val qtPho = phoneticKey(qt)
                    var best = 0.0
                    for (ct in cTokens) {
                        val ctCol = collapseRepeats(ct)
                        val m = when {
                            ct == qt -> 1.0
                            ctCol == qtCol -> 0.94
                            ct.startsWith(qt) || ctCol.startsWith(qtCol) -> 0.85
                            else -> {
                                val maxD = if (qt.length <= 4) 1 else 2
                                val d = boundedLevenshtein(qtCol, ctCol, maxD)
                                if (d <= maxD) (1.0 - d.toDouble() / max(qtCol.length, ctCol.length)) * 0.82 else 0.0
                            }
                        }
                        if (m > best) best = m
                    }
                    if (best < 0.72 && qtPho.isNotEmpty() && cTokens.any { phoneticKey(it) == qtPho }) {
                        best = 0.74
                    }
                    matched += best
                }
                score += (matched / qTokens.size) * 52.0
            }
            return score
        }

        /**
         * Normalizes case, Unicode accents/diacritics, and punctuation.
         */
        fun normalize(input: String): String {
            if (input.isBlank()) return ""
            val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
            val withoutAccents = DIACRITICS_REGEX.replace(decomposed, "")
            val cleaned = NON_ALNUM_REGEX.replace(withoutAccents.lowercase(), " ")
            return MULTI_SPACE_REGEX.replace(cleaned, " ").trim()
        }

        /**
         * Generates padded character trigrams for typo tolerance.
         */
        fun extractTrigrams(normalized: String): Set<String> {
            if (normalized.isEmpty()) return emptySet()
            val padded = "  $normalized  "
            val result = HashSet<String>(max(4, padded.length))
            for (i in 0..padded.length - 3) {
                result.add(padded.substring(i, i + 3))
            }
            return result
        }

        /**
         * Bounded Levenshtein edit distance with early exit when distance exceeds [maxDistance].
         */
        fun boundedLevenshtein(a: String, b: String, maxDistance: Int): Int {
            if (a == b) return 0
            val lenA = a.length
            val lenB = b.length
            if (abs(lenA - lenB) > maxDistance) return maxDistance + 1
            if (lenA == 0) return lenB
            if (lenB == 0) return lenA

            var prev = IntArray(lenB + 1) { it }
            var curr = IntArray(lenB + 1)

            for (i in 1..lenA) {
                curr[0] = i
                var rowMin = curr[0]
                val ca = a[i - 1]
                for (j in 1..lenB) {
                    val cost = if (ca == b[j - 1]) 0 else 1
                    val valIJ = min(
                        min(curr[j - 1] + 1, prev[j] + 1),
                        prev[j - 1] + cost
                    )
                    curr[j] = valIJ
                    if (valIJ < rowMin) rowMin = valIJ
                }
                if (rowMin > maxDistance) return maxDistance + 1
                val tmp = prev
                prev = curr
                curr = tmp
            }
            return prev[lenB]
        }

        /**
         * Consonant-skeleton phonetic encoder (Soundex-inspired, handles vowel omissions & doubled letters).
         * Examples:
         *  - "wekend" -> "WKND"
         *  - "weeknd" -> "WKND"
         *  - "weekend" -> "WKND"
         *  - "beethoven" -> "BTFN"
         */
        fun phoneticKey(word: String): String {
            val norm = normalize(word)
            if (norm.isEmpty()) return ""
            if (norm.length <= 2) return norm.uppercase()

            val sb = StringBuilder(norm.length)
            var lastChar = '\u0000'
            for (i in norm.indices) {
                val raw = norm[i]
                val mapped = when (raw) {
                    'a', 'e', 'i', 'o', 'u', 'y', 'h' -> if (i == 0) raw.uppercaseChar() else continue
                    'p', 'b' -> 'B'
                    'f', 'v' -> 'F'
                    'c', 'k', 'q' -> 'K'
                    'g', 'j' -> 'J'
                    's', 'z' -> 'S'
                    'd', 't' -> 'T'
                    'w' -> 'W'
                    'l' -> 'L'
                    'm', 'n' -> 'N'
                    'r' -> 'R'
                    'x' -> 'S'
                    else -> raw.uppercaseChar()
                }
                if (mapped != lastChar) {
                    sb.append(mapped)
                    lastChar = mapped
                }
            }
            return sb.toString()
        }
    }
}
