package com.nivak.player.data.updates

import java.util.Locale

/**
 * Pure-Kotlin parser and matcher for GitHub Releases API JSON and `announcements.json`.
 * Works identically on Android runtime and pure JVM unit tests with zero external JSON dependencies.
 */
object UpdateMetadataParser {

    private val SHA256_LINE_REGEX = Regex("""([a-fA-F0-9]{64})""")
    private val VERSION_CODE_TAG_REGEX = Regex("""\bversionCode\s*[:=]\s*(\d+)""", RegexOption.IGNORE_CASE)

    fun parseReleaseJson(
        rawJson: String,
        supportedAbis: List<String>,
        companionChecksums: Map<String, String> = emptyMap()
    ): AppReleaseInfo? {
        val root = parseJsonObject(rawJson) ?: return null
        val tagName = (root["tag_name"] as? String)?.trim().orEmpty()
        if (tagName.isEmpty()) return null
        val releaseName = (root["name"] as? String)?.trim().orEmpty()
        val body = (root["body"] as? String)?.trim().orEmpty()
        val htmlUrl = (root["html_url"] as? String)?.trim().orEmpty()
        val publishedAt = (root["published_at"] as? String)?.trim().orEmpty()
        val parsedVersionCode = extractVersionCode(tagName, releaseName, body)

        val bodyShaMap = parseChecksumsText(body)
        val rawAssets = root["assets"] as? List<*> ?: emptyList<Any?>()
        val allAssets = buildList {
            for (item in rawAssets) {
                val obj = item as? Map<*, *> ?: continue
                val name = (obj["name"] as? String)?.trim().orEmpty()
                val downloadUrl = (obj["browser_download_url"] as? String)?.trim().orEmpty()
                val sizeBytes = (obj["size"] as? Number)?.toLong() ?: 0L
                val contentType = (obj["content_type"] as? String)?.trim().orEmpty()
                val rawDigest = (obj["digest"] as? String)?.trim().orEmpty()
                val apiDigest = extractSha256Hex(rawDigest)
                val matchedFallbackDigest = companionChecksums[name.lowercase(Locale.US)]
                    ?: companionChecksums[name]
                    ?: bodyShaMap[name.lowercase(Locale.US)]
                if (name.isNotEmpty() && downloadUrl.isNotEmpty()) {
                    add(
                        ReleaseAsset(
                            name = name,
                            downloadUrl = downloadUrl,
                            sizeBytes = sizeBytes,
                            sha256Digest = apiDigest ?: matchedFallbackDigest,
                            contentType = contentType
                        )
                    )
                }
            }
        }

        val apkAssets = allAssets.filter { asset ->
            val lower = asset.name.lowercase(Locale.US)
            lower.endsWith(".apk") && !lower.contains("-unsigned")
        }
        val matched = selectBestAssetForAbis(apkAssets, supportedAbis)
        val cleanVersion = tagName.removePrefix("v").removePrefix("V").trim().ifEmpty { tagName }
        return AppReleaseInfo(
            tagName = tagName,
            versionName = cleanVersion,
            parsedVersionCode = parsedVersionCode,
            changelog = body.ifBlank { releaseName.ifBlank { "No changelog provided." } },
            htmlUrl = htmlUrl,
            publishedAt = publishedAt,
            assets = apkAssets,
            matchedAsset = matched
        )
    }

    fun selectBestAssetForAbis(
        assets: List<ReleaseAsset>,
        supportedAbis: List<String>
    ): ReleaseAsset? {
        if (assets.isEmpty()) return null
        val apkAssets = assets.filter { it.name.lowercase(Locale.US).endsWith(".apk") }
        if (apkAssets.isEmpty()) return null

        for (rawAbi in supportedAbis) {
            val abi = rawAbi.trim().lowercase(Locale.US)
            val matched = when (abi) {
                "arm64-v8a" -> apkAssets.firstOrNull { a ->
                    val n = a.name.lowercase(Locale.US)
                    n.contains("arm64-v8a") || n.contains("arm64") || n.contains("aarch64")
                }
                "armeabi-v7a" -> apkAssets.firstOrNull { a ->
                    val n = a.name.lowercase(Locale.US)
                    n.contains("armeabi-v7a") || n.contains("armeabi") || n.contains("armv7")
                }
                "x86_64" -> apkAssets.firstOrNull { a ->
                    val n = a.name.lowercase(Locale.US)
                    n.contains("x86_64") || n.contains("x86-64")
                }
                else -> apkAssets.firstOrNull { a -> a.name.lowercase(Locale.US).contains(abi) }
            }
            if (matched != null) return matched
        }

        return apkAssets.firstOrNull { it.name.lowercase(Locale.US).contains("universal") }
            ?: apkAssets.firstOrNull { asset ->
                val n = asset.name.lowercase(Locale.US)
                !n.contains("arm64") && !n.contains("armeabi") && !n.contains("x86")
            }
            ?: apkAssets.firstOrNull()
    }

    fun findChecksumCompanionAssets(rawReleaseJson: String): List<ReleaseAsset> {
        val root = parseJsonObject(rawReleaseJson) ?: return emptyList()
        val rawAssets = root["assets"] as? List<*> ?: return emptyList()
        return buildList {
            for (item in rawAssets) {
                val obj = item as? Map<*, *> ?: continue
                val name = (obj["name"] as? String)?.trim().orEmpty()
                val downloadUrl = (obj["browser_download_url"] as? String)?.trim().orEmpty()
                val sizeBytes = (obj["size"] as? Number)?.toLong() ?: 0L
                val lower = name.lowercase(Locale.US)
                if (name.isNotEmpty() && downloadUrl.isNotEmpty() && sizeBytes in 1L..512_000L &&
                    (lower.endsWith(".sha256") || lower.contains("checksum") || lower.contains("sha256sums"))
                ) {
                    add(ReleaseAsset(name = name, downloadUrl = downloadUrl, sizeBytes = sizeBytes))
                }
            }
        }
    }

    fun parseChecksumsText(text: String): Map<String, String> {
        if (text.isBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val hexMatch = SHA256_LINE_REGEX.find(line) ?: continue
            val hex = hexMatch.groupValues[1].lowercase(Locale.US)
            // Support "<sha256>  filename.apk", "<sha256> *filename.apk", and "filename.apk: <sha256>"
            val apkName = Regex("""([A-Za-z0-9._-]+\.apk)""", RegexOption.IGNORE_CASE)
                .find(line)
                ?.groupValues
                ?.getOrNull(1)
                ?.lowercase(Locale.US)
            if (apkName != null) {
                result[apkName] = hex
            }
        }
        return result
    }

    fun extractSha256Hex(rawDigest: String?): String? {
        if (rawDigest.isNullOrBlank()) return null
        val cleaned = rawDigest.trim().removePrefix("sha256:").removePrefix("SHA256:").trim()
        return if (cleaned.length == 64 && cleaned.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
            cleaned.lowercase(Locale.US)
        } else null
    }

    fun extractVersionCode(tagName: String, releaseName: String, body: String): Int? {
        VERSION_CODE_TAG_REGEX.find(body)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        VERSION_CODE_TAG_REGEX.find(releaseName)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        // Optional "+12" build metadata suffix inside tag_name (e.g., v1.0.2+3)
        tagName.substringAfter('+', "").takeWhile { it.isDigit() }.toIntOrNull()?.let { return it }
        return null
    }

    fun isNewerRelease(
        latestVersionName: String,
        latestVersionCode: Int?,
        currentVersionName: String,
        currentVersionCode: Long
    ): Boolean {
        val semverCmp = compareSemver(latestVersionName, currentVersionName)
        if (semverCmp != 0) return semverCmp > 0
        if (latestVersionCode != null) return latestVersionCode.toLong() > currentVersionCode
        return false
    }

    fun compareSemver(a: String, b: String): Int {
        fun parts(raw: String): List<Int> {
            val core = raw.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore('+')
                .substringBefore('-')
            return core.split('.').map { seg ->
                seg.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
            }.let { list ->
                if (list.isEmpty()) listOf(0) else list
            }
        }
        val pa = parts(a)
        val pb = parts(b)
        val len = maxOf(pa.size, pb.size)
        for (i in 0 until len) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }

    fun parseAnnouncementsJson(rawJson: String): List<AnnouncementItem> {
        if (rawJson.isBlank()) return emptyList()
        val root = runCatching { JsonReader(rawJson).readValue() }.getOrNull() ?: return emptyList()
        val rawList: List<*> = when (root) {
            is List<*> -> root
            is Map<*, *> -> (root["announcements"] as? List<*>) ?: emptyList<Any?>()
            else -> emptyList<Any?>()
        }
        val seenIds = HashSet<String>()
        val parsed = buildList {
            for (entry in rawList) {
                val obj = entry as? Map<*, *> ?: continue
                val id = (obj["id"] as? String)?.trim().orEmpty()
                val title = (obj["title"] as? String)?.trim().orEmpty()
                val message = (obj["message"] as? String)?.trim().orEmpty()
                val date = (obj["date"] as? String)?.trim().orEmpty()
                val rawLink = (obj["link"] as? String)?.trim()?.takeIf { it.isNotBlank() }
                val safeLink = rawLink?.takeIf {
                    it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
                }
                if (id.isNotEmpty() && title.isNotEmpty() && message.isNotEmpty() && seenIds.add(id)) {
                    add(
                        AnnouncementItem(
                            id = id,
                            title = title,
                            message = message,
                            date = date,
                            link = safeLink
                        )
                    )
                }
            }
        }
        return parsed.withIndex()
            .sortedWith(
                compareByDescending<IndexedValue<AnnouncementItem>> { it.value.date }
                    .thenBy { it.index }
            )
            .map { it.value }
    }

    internal fun parseJsonObject(rawJson: String): Map<String, Any?>? =
        runCatching { JsonReader(rawJson).readValue() as? Map<*, *> }
            .getOrNull()
            ?.entries
            ?.associate { (k, v) -> k.toString() to v }

    private class JsonReader(private val s: String) {
        private var pos = 0

        fun readValue(): Any? {
            skipWs()
            if (pos >= s.length) return null
            return when (val ch = s[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> { expect("true"); true }
                'f' -> { expect("false"); false }
                'n' -> { expect("null"); null }
                '-', in '0'..'9' -> readNumber()
                else -> error("Unexpected JSON char '$ch' at $pos")
            }
        }

        private fun readObject(): Map<String, Any?> {
            pos++
            val map = LinkedHashMap<String, Any?>()
            skipWs()
            if (pos < s.length && s[pos] == '}') {
                pos++
                return map
            }
            while (pos < s.length) {
                skipWs()
                val key = readString()
                skipWs()
                require(pos < s.length && s[pos] == ':')
                pos++
                map[key] = readValue()
                skipWs()
                if (pos < s.length && s[pos] == ',') {
                    pos++
                } else if (pos < s.length && s[pos] == '}') {
                    pos++
                    return map
                } else {
                    break
                }
            }
            return map
        }

        private fun readArray(): List<Any?> {
            pos++
            val list = ArrayList<Any?>()
            skipWs()
            if (pos < s.length && s[pos] == ']') {
                pos++
                return list
            }
            while (pos < s.length) {
                list.add(readValue())
                skipWs()
                if (pos < s.length && s[pos] == ',') {
                    pos++
                } else if (pos < s.length && s[pos] == ']') {
                    pos++
                    return list
                } else {
                    break
                }
            }
            return list
        }

        private fun readString(): String {
            require(pos < s.length && s[pos] == '"')
            pos++
            val sb = StringBuilder()
            while (pos < s.length) {
                val ch = s[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> if (pos < s.length) {
                        when (val esc = s[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> if (pos + 4 <= s.length) {
                                sb.append(s.substring(pos, pos + 4).toInt(16).toChar())
                                pos += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            return sb.toString()
        }

        private fun readNumber(): Number {
            val start = pos
            while (pos < s.length && (s[pos] in '0'..'9' || s[pos] in "-+.eE")) pos++
            val txt = s.substring(start, pos)
            return if (txt.contains('.') || txt.contains('e', true)) txt.toDouble() else txt.toLong()
        }

        private fun expect(lit: String) {
            require(s.regionMatches(pos, lit, 0, lit.length))
            pos += lit.length
        }

        private fun skipWs() {
            while (pos < s.length && s[pos].isWhitespace()) pos++
        }
    }
}
