package com.nivak.player.data.addons

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Executes real search, album browsing, format discovery, and download URL resolution
 * for:
 *  - Native Jellyfin servers (self-hosted, installed directly from registry.json or manually)
 *  - Open Nivak JSON REST addons (custom user-created addons)
 *  - Companion-bridge-linked `.sflx` extensions
 */
@Singleton
class AddonClient @Inject constructor(
    private val addonRepository: AddonRepository,
    private val sflxRuntime: SflxRuntimeEngine
) {

    private data class JellyfinSession(
        val baseUrl: String,
        val token: String,
        val userId: String
    )

    private val jellyfinSessions = ConcurrentHashMap<String, JellyfinSession>()

    suspend fun searchAll(addons: List<InstalledAddon>, query: String): AddonSearchResults = coroutineScope {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return@coroutineScope AddonSearchResults()

        val active = addons.filter { it.enabled && it.capabilities.search && it.isRunnable }
        if (active.isEmpty()) {
            return@coroutineScope AddonSearchResults(
                errors = listOf("No active runnable addons configured. Open Settings → Addons to enable or configure one.")
            )
        }

        val deferred = active.map { addon ->
            async(Dispatchers.IO) {
                runCatching { searchSingle(addon, cleanQuery) }
                    .getOrElse { AddonSearchResults(errors = listOf("${addon.displayName}: ${it.message ?: "Search failed"}")) }
            }
        }
        val all = deferred.awaitAll()
        AddonSearchResults(
            tracks = all.flatMap { it.tracks },
            albums = all.flatMap { it.albums },
            errors = all.flatMap { it.errors }
        )
    }

    private suspend fun searchSingle(addon: InstalledAddon, query: String): AddonSearchResults {
        return when (addon.sourceType) {
            AddonSourceType.JELLYFIN -> searchJellyfin(addon, query)
            AddonSourceType.NIVAK_JSON -> searchRestAddon(addon, effectiveEndpoints(addon), query)
            AddonSourceType.SFLX_MANIFEST -> {
                if (addon.bridgeUrl.isNotBlank()) {
                    searchRestAddon(addon, effectiveEndpoints(addon), query)
                } else {
                    val script = addonRepository.ensureScriptCached(addon)
                        ?: return AddonSearchResults(
                            errors = listOf("${addon.displayName}: Could not load extension script (index.js). Try tapping Update in Settings → Addons.")
                        )
                    sflxRuntime.search(addon, script, query)
                }
            }
        }
    }

    suspend fun fetchAlbumDetails(addon: InstalledAddon, album: AddonSearchAlbum): AddonResult<AddonAlbumDetails> =
        withContext(Dispatchers.IO) {
            if (addon.sourceType == AddonSourceType.SFLX_MANIFEST && addon.bridgeUrl.isBlank()) {
                val script = addonRepository.ensureScriptCached(addon)
                    ?: return@withContext AddonResult.Error("Could not load script for ${addon.displayName}.")
                return@withContext sflxRuntime.fetchAlbumDetails(addon, script, album)
            }
            runCatching {
                when (addon.sourceType) {
                    AddonSourceType.JELLYFIN -> fetchJellyfinAlbum(addon, album)
                    AddonSourceType.NIVAK_JSON, AddonSourceType.SFLX_MANIFEST ->
                        fetchRestAlbum(addon, effectiveEndpoints(addon), album)
                }
            }.fold(
                onSuccess = { AddonResult.Success(it) },
                onFailure = { AddonResult.Error(it.message ?: "Failed to load album") }
            )
        }

    suspend fun fetchTrackFormats(addon: InstalledAddon, track: AddonSearchTrack): List<AddonFormatOption> =
        withContext(Dispatchers.IO) {
            if (track.availableFormats.isNotEmpty()) return@withContext track.availableFormats
            if (addon.sourceType == AddonSourceType.JELLYFIN) {
                return@withContext addon.qualityOptions.ifEmpty { defaultJellyfinFormats() }
            }
            val ep = effectiveEndpoints(addon)
            if (ep.formatsUrl.isNotBlank()) {
                val url = substituteUrl(ep.formatsUrl, mapOf("id" to track.trackId, "addon" to addon.id))
                val text = runCatching { httpGet(url, authHeaders(addon)) }.getOrNull()
                if (!text.isNullOrBlank()) {
                    val parsed = runCatching {
                        val trimmed = text.trim()
                        val arr = if (trimmed.startsWith("[")) JSONArray(trimmed)
                        else JSONObject(trimmed).let { it.optJSONArray("formats") ?: it.optJSONArray("qualityOptions") }
                        AddonParser.parseQualityOptions(arr)
                    }.getOrDefault(emptyList())
                    if (parsed.isNotEmpty()) return@withContext parsed
                }
            }
            addon.qualityOptions.ifEmpty {
                listOf(AddonFormatOption(id = "ORIGINAL", label = "Original", description = "Default format"))
            }
        }

    suspend fun resolveDownload(
        addon: InstalledAddon,
        track: AddonSearchTrack,
        format: AddonFormatOption
    ): AddonResult<AddonResolvedDownload> = withContext(Dispatchers.IO) {
        runCatching {
            when (addon.sourceType) {
                AddonSourceType.JELLYFIN -> resolveJellyfinDownload(addon, track, format)
                AddonSourceType.NIVAK_JSON, AddonSourceType.SFLX_MANIFEST ->
                    resolveRestDownload(addon, effectiveEndpoints(addon), track, format)
            }
        }.fold(
            onSuccess = { AddonResult.Success(it) },
            onFailure = { AddonResult.Error(it.message ?: "Failed to resolve download URL") }
        )
    }

    suspend fun runAction(addon: InstalledAddon, action: String): AddonResult<String> = withContext(Dispatchers.IO) {
        when {
            addon.sourceType == AddonSourceType.JELLYFIN && action == "clearSession" -> {
                jellyfinSessions.remove(addon.id)
                AddonResult.Success("Saved Jellyfin session cleared.")
            }
            addon.sourceType == AddonSourceType.JELLYFIN && action == "testConnection" -> {
                runCatching {
                    jellyfinSessions.remove(addon.id)
                    val s = ensureJellyfinSession(addon)
                    AddonResult.Success("Connected to ${s.baseUrl}!")
                }.getOrElse { AddonResult.Error(it.message ?: "Connection failed") }
            }
            else -> {
                if (addon.sourceType == AddonSourceType.SFLX_MANIFEST && addon.bridgeUrl.isBlank()) {
                    val script = addonRepository.ensureScriptCached(addon)
                        ?: return@withContext AddonResult.Error("Could not load script for ${addon.displayName}.")
                    return@withContext sflxRuntime.runCustomAction(addon, script, action)
                }
                val health = effectiveEndpoints(addon).healthUrl
                if (health.isBlank()) {
                    AddonResult.Success("Addon settings saved.")
                } else {
                    runCatching {
                        httpGet(health, authHeaders(addon))
                        AddonResult.Success("Connected successfully!")
                    }.getOrElse { AddonResult.Error(it.message ?: "Health check failed") }
                }
            }
        }
    }

    // ── Generic Nivak JSON REST Addon Protocol (also used by Companion Bridge) ──

    private fun effectiveEndpoints(addon: InstalledAddon): AddonEndpoints {
        if (addon.endpoints != null && addon.endpoints.searchUrl.isNotBlank()) return addon.endpoints
        val b = addon.bridgeUrl.trim().trimEnd('/')
        if (b.isBlank()) return AddonEndpoints()
        return AddonEndpoints(
            searchUrl = "$b/search?addon=${enc(addon.id)}&q={query}",
            albumUrl = "$b/album?addon=${enc(addon.id)}&id={id}",
            formatsUrl = "$b/formats?addon=${enc(addon.id)}&id={id}",
            resolveUrl = "$b/resolve?addon=${enc(addon.id)}&id={id}&format={format}",
            healthUrl = "$b/health"
        )
    }

    private fun authHeaders(addon: InstalledAddon): Map<String, String> {
        val key = addon.settingsValues["api_key"].orEmpty().trim()
        if (key.isBlank()) return emptyMap()
        return mapOf(
            "Authorization" to "Bearer $key",
            "X-API-Key" to key
        )
    }

    private fun searchRestAddon(addon: InstalledAddon, ep: AddonEndpoints, query: String): AddonSearchResults {
        val url = if ("{query}" in ep.searchUrl) {
            substituteUrl(ep.searchUrl, mapOf("query" to query, "addon" to addon.id))
        } else {
            val sep = if ("?" in ep.searchUrl) "&" else "?"
            "${ep.searchUrl}${sep}q=${enc(query)}"
        }
        val body = httpGet(url, authHeaders(addon)).trim()
        val tracks = mutableListOf<AddonSearchTrack>()
        val albums = mutableListOf<AddonSearchAlbum>()

        if (body.startsWith("[")) {
            val arr = JSONArray(body)
            for (i in 0 until arr.length()) {
                parseRestTrack(addon, arr.optJSONObject(i) ?: continue)?.let(tracks::add)
            }
        } else {
            val root = JSONObject(body)
            val tArr = root.optJSONArray("tracks") ?: root.optJSONArray("songs") ?: root.optJSONArray("results")
            if (tArr != null) {
                for (i in 0 until tArr.length()) {
                    parseRestTrack(addon, tArr.optJSONObject(i) ?: continue)?.let(tracks::add)
                }
            }
            val aArr = root.optJSONArray("albums")
            if (aArr != null) {
                for (i in 0 until aArr.length()) {
                    parseRestAlbum(addon, aArr.optJSONObject(i) ?: continue)?.let(albums::add)
                }
            }
        }
        return AddonSearchResults(tracks = tracks, albums = albums)
    }

    private fun fetchRestAlbum(addon: InstalledAddon, ep: AddonEndpoints, album: AddonSearchAlbum): AddonAlbumDetails {
        if (ep.albumUrl.isBlank()) error("${addon.displayName} does not expose an album endpoint.")
        val url = substituteUrl(ep.albumUrl, mapOf("id" to album.albumId, "addon" to addon.id))
        val root = JSONObject(httpGet(url, authHeaders(addon)))
        val tArr = root.optJSONArray("tracks") ?: root.optJSONArray("songs") ?: JSONArray()
        val tracks = buildList {
            for (i in 0 until tArr.length()) {
                val parsed = parseRestTrack(addon, tArr.optJSONObject(i) ?: continue) ?: continue
                add(
                    parsed.copy(
                        album = parsed.album.ifBlank { album.title },
                        albumId = parsed.albumId ?: album.albumId,
                        artworkUrl = parsed.artworkUrl ?: album.artworkUrl,
                        trackNumber = if (parsed.trackNumber > 0) parsed.trackNumber else i + 1
                    )
                )
            }
        }
        val formats = AddonParser.parseQualityOptions(root.optJSONArray("formats") ?: root.optJSONArray("qualityOptions"))
            .ifEmpty { album.availableFormats }
            .ifEmpty { addon.qualityOptions }
        return AddonAlbumDetails(
            album = album.copy(trackCount = tracks.size, availableFormats = formats),
            tracks = tracks
        )
    }

    private fun resolveRestDownload(
        addon: InstalledAddon,
        ep: AddonEndpoints,
        track: AddonSearchTrack,
        format: AddonFormatOption
    ): AddonResolvedDownload {
        if (ep.resolveUrl.isBlank()) error("${addon.displayName} does not expose a download/resolve endpoint.")
        val url = substituteUrl(
            ep.resolveUrl,
            mapOf("id" to track.trackId, "format" to format.id, "quality" to format.id, "addon" to addon.id)
        )
        val root = JSONObject(httpGet(url, authHeaders(addon)))
        val streamUrl = root.optString("url")
            .ifBlank { root.optString("downloadUrl") }
            .ifBlank { root.optString("download_url") }
            .ifBlank { error("Addon did not return a download URL.") }
        val headersObj = root.optJSONObject("headers")
        val headers = buildMap {
            if (headersObj != null) {
                val keys = headersObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    put(k, headersObj.optString(k))
                }
            }
        }
        val ext = root.optString("extension")
            .ifBlank { root.optString("ext") }
            .ifBlank { format.containerExt }
            .ifBlank { "flac" }
            .trimStart('.')
        return AddonResolvedDownload(
            url = streamUrl,
            fileName = root.optString("fileName").ifBlank { root.optString("filename") }.takeIf { it.isNotBlank() },
            mimeType = root.optString("mimeType").ifBlank { AddonParser.mimeTypeForExtension(ext) },
            extension = ext,
            headers = headers,
            expectedBytes = root.optLong("sizeBytes", root.optLong("size", 0L))
        )
    }

    private fun parseRestTrack(addon: InstalledAddon, o: JSONObject): AddonSearchTrack? {
        val id = o.optString("id").ifBlank { o.optString("trackId") }.trim()
        val title = o.optString("title").ifBlank { o.optString("name") }.trim()
        if (id.isBlank() || title.isBlank()) return null
        val durationMs = when {
            o.has("durationMs") -> o.optLong("durationMs")
            o.has("duration_ms") -> o.optLong("duration_ms")
            o.has("duration") -> o.optLong("duration").let { if (it in 1..2000) it * 1000L else it }
            else -> 0L
        }
        val formats = AddonParser.parseQualityOptions(o.optJSONArray("formats") ?: o.optJSONArray("qualityOptions"))
        return AddonSearchTrack(
            addonId = addon.id,
            addonName = addon.displayName,
            trackId = id,
            title = title,
            artist = o.optString("artist").ifBlank { o.optString("artists") }.ifBlank { "Unknown Artist" },
            album = o.optString("album"),
            albumId = o.optString("albumId").ifBlank { o.optString("album_id") }.takeIf { it.isNotBlank() },
            artworkUrl = o.optString("artworkUrl")
                .ifBlank { o.optString("coverUrl") }
                .ifBlank { o.optString("cover") }
                .takeIf { it.isNotBlank() },
            durationMs = durationMs,
            year = o.optInt("year", 0),
            trackNumber = o.optInt("trackNumber", o.optInt("track", 0)),
            isLossless = o.optBoolean("isLossless", formats.any { it.isLossless }),
            availableFormats = formats
        )
    }

    private fun parseRestAlbum(addon: InstalledAddon, o: JSONObject): AddonSearchAlbum? {
        val id = o.optString("id").ifBlank { o.optString("albumId") }.trim()
        val title = o.optString("title").ifBlank { o.optString("name") }.trim()
        if (id.isBlank() || title.isBlank()) return null
        val formats = AddonParser.parseQualityOptions(o.optJSONArray("formats") ?: o.optJSONArray("qualityOptions"))
        return AddonSearchAlbum(
            addonId = addon.id,
            addonName = addon.displayName,
            albumId = id,
            title = title,
            artist = o.optString("artist").ifBlank { "Unknown Artist" },
            artworkUrl = o.optString("artworkUrl")
                .ifBlank { o.optString("coverUrl") }
                .ifBlank { o.optString("cover") }
                .takeIf { it.isNotBlank() },
            year = o.optInt("year", 0),
            trackCount = o.optInt("trackCount", o.optInt("tracksCount", 0)),
            availableFormats = formats
        )
    }

    // ── Built-in Native Jellyfin Server Adapter ──

    private fun ensureJellyfinSession(addon: InstalledAddon): JellyfinSession {
        val baseUrl = addon.settingsValues["server_url"].orEmpty().trim().trimEnd('/').removeSuffix("/web")
        if (baseUrl.isBlank()) error("Set your Jellyfin Server URL in addon settings.")
        val cached = jellyfinSessions[addon.id]
        if (cached != null && cached.baseUrl == baseUrl) return cached

        val apiKey = addon.settingsValues["api_key"].orEmpty().trim()
        val username = addon.settingsValues["username"].orEmpty().trim()
        val password = addon.settingsValues["password"].orEmpty()

        val authHeader = """MediaBrowser Client="NivakPlayer", Device="Android", DeviceId="nivak-${addon.id}", Version="1.0.0""""

        val session = if (apiKey.isNotBlank()) {
            val usersArr = JSONArray(httpGet("$baseUrl/Users", mapOf("X-Emby-Token" to apiKey, "X-Emby-Authorization" to authHeader)))
            val userObj = (0 until usersArr.length()).mapNotNull { usersArr.optJSONObject(it) }
                .firstOrNull { username.isBlank() || it.optString("Name").equals(username, true) }
                ?: error("No matching Jellyfin user found for API key.")
            JellyfinSession(baseUrl = baseUrl, token = apiKey, userId = userObj.optString("Id"))
        } else {
            if (username.isBlank()) error("Enter Jellyfin Username or API key in addon settings.")
            val payload = JSONObject().put("Username", username).put("Pw", password).toString()
            val resp = JSONObject(
                httpPostJson("$baseUrl/Users/AuthenticateByName", payload, mapOf("X-Emby-Authorization" to authHeader))
            )
            val token = resp.optString("AccessToken")
            val userId = resp.optJSONObject("User")?.optString("Id").orEmpty()
            if (token.isBlank() || userId.isBlank()) error("Jellyfin login returned invalid credentials.")
            JellyfinSession(baseUrl = baseUrl, token = token, userId = userId)
        }
        jellyfinSessions[addon.id] = session
        return session
    }

    private fun searchJellyfin(addon: InstalledAddon, query: String): AddonSearchResults {
        val s = ensureJellyfinSession(addon)
        val headers = mapOf("X-Emby-Token" to s.token)
        val url = "${s.baseUrl}/Users/${s.userId}/Items?searchTerm=${enc(query)}&IncludeItemTypes=Audio,MusicAlbum&Recursive=true&Limit=40&Fields=ProductionYear,MediaSources,PrimaryImageAspectRatio,RunTimeTicks,AlbumArtist"
        val items = JSONObject(httpGet(url, headers)).optJSONArray("Items") ?: JSONArray()

        val tracks = mutableListOf<AddonSearchTrack>()
        val albums = mutableListOf<AddonSearchAlbum>()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val type = item.optString("Type")
            val id = item.optString("Id")
            val title = item.optString("Name")
            val artUrl = "${s.baseUrl}/Items/$id/Images/Primary?maxWidth=600&quality=90&api_key=${enc(s.token)}"
            if (type.equals("MusicAlbum", true)) {
                albums.add(
                    AddonSearchAlbum(
                        addonId = addon.id,
                        addonName = addon.displayName,
                        albumId = id,
                        title = title,
                        artist = item.optString("AlbumArtist").ifBlank { "Unknown Artist" },
                        artworkUrl = artUrl,
                        year = item.optInt("ProductionYear", 0),
                        trackCount = item.optInt("ChildCount", 0),
                        availableFormats = addon.qualityOptions.ifEmpty { defaultJellyfinFormats() }
                    )
                )
            } else {
                tracks.add(parseJellyfinTrack(addon, s, item))
            }
        }
        return AddonSearchResults(tracks = tracks, albums = albums)
    }

    private fun fetchJellyfinAlbum(addon: InstalledAddon, album: AddonSearchAlbum): AddonAlbumDetails {
        val s = ensureJellyfinSession(addon)
        val url = "${s.baseUrl}/Users/${s.userId}/Items?ParentId=${enc(album.albumId)}&IncludeItemTypes=Audio&SortBy=ParentIndexNumber,IndexNumber&Fields=ProductionYear,MediaSources,RunTimeTicks,AlbumArtist"
        val items = JSONObject(httpGet(url, mapOf("X-Emby-Token" to s.token))).optJSONArray("Items") ?: JSONArray()
        val tracks = buildList {
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                add(parseJellyfinTrack(addon, s, item))
            }
        }
        return AddonAlbumDetails(
            album = album.copy(trackCount = tracks.size, availableFormats = addon.qualityOptions.ifEmpty { defaultJellyfinFormats() }),
            tracks = tracks
        )
    }

    private fun parseJellyfinTrack(addon: InstalledAddon, s: JellyfinSession, item: JSONObject): AddonSearchTrack {
        val id = item.optString("Id")
        val artistsArr = item.optJSONArray("Artists")
        val artist = if (artistsArr != null && artistsArr.length() > 0) artistsArr.optString(0)
        else item.optString("AlbumArtist").ifBlank { "Unknown Artist" }
        val durationMs = item.optLong("RunTimeTicks", 0L) / 10_000L
        val albumId = item.optString("AlbumId").takeIf { it.isNotBlank() }
        val imgId = albumId ?: id
        val container = item.optJSONArray("MediaSources")?.optJSONObject(0)?.optString("Container").orEmpty()
        return AddonSearchTrack(
            addonId = addon.id,
            addonName = addon.displayName,
            trackId = id,
            title = item.optString("Name"),
            artist = artist,
            album = item.optString("Album"),
            albumId = albumId,
            artworkUrl = "${s.baseUrl}/Items/$imgId/Images/Primary?maxWidth=600&quality=90&api_key=${enc(s.token)}",
            durationMs = durationMs,
            year = item.optInt("ProductionYear", 0),
            trackNumber = item.optInt("IndexNumber", 0),
            isLossless = container.lowercase() in setOf("flac", "alac", "wav", "aiff"),
            availableFormats = addon.qualityOptions.ifEmpty { defaultJellyfinFormats() }
        )
    }

    private fun resolveJellyfinDownload(
        addon: InstalledAddon,
        track: AddonSearchTrack,
        format: AddonFormatOption
    ): AddonResolvedDownload {
        val s = ensureJellyfinSession(addon)
        val headers = mapOf("X-Emby-Token" to s.token)
        return when (format.id.uppercase()) {
            "ORIGINAL" -> AddonResolvedDownload(
                url = "${s.baseUrl}/Items/${enc(track.trackId)}/Download?api_key=${enc(s.token)}",
                extension = format.containerExt.ifBlank { if (track.isLossless) "flac" else "mp3" },
                headers = headers
            )
            "MP3_320" -> AddonResolvedDownload(
                url = "${s.baseUrl}/Audio/${enc(track.trackId)}/universal?userId=${enc(s.userId)}&audioCodec=mp3&container=mp3&transcodingContainer=mp3&audioBitRate=320000&maxStreamingBitrate=320000&static=false&api_key=${enc(s.token)}",
                extension = "mp3",
                mimeType = "audio/mpeg",
                headers = headers
            )
            "MP3_192" -> AddonResolvedDownload(
                url = "${s.baseUrl}/Audio/${enc(track.trackId)}/universal?userId=${enc(s.userId)}&audioCodec=mp3&container=mp3&transcodingContainer=mp3&audioBitRate=192000&maxStreamingBitrate=192000&static=false&api_key=${enc(s.token)}",
                extension = "mp3",
                mimeType = "audio/mpeg",
                headers = headers
            )
            "OPUS_128" -> AddonResolvedDownload(
                url = "${s.baseUrl}/Audio/${enc(track.trackId)}/universal?userId=${enc(s.userId)}&audioCodec=opus&container=opus&transcodingContainer=ogg&audioBitRate=128000&maxStreamingBitrate=128000&static=false&api_key=${enc(s.token)}",
                extension = "opus",
                mimeType = "audio/opus",
                headers = headers
            )
            else -> AddonResolvedDownload(
                url = "${s.baseUrl}/Items/${enc(track.trackId)}/Download?api_key=${enc(s.token)}",
                extension = format.containerExt.ifBlank { "flac" },
                headers = headers
            )
        }
    }

    private fun defaultJellyfinFormats(): List<AddonFormatOption> = listOf(
        AddonFormatOption("ORIGINAL", "Original", "Unchanged file from server (e.g. FLAC)", isLossless = true),
        AddonFormatOption("MP3_320", "MP3 320 kbps", "Transcoded by server", codec = "MP3", bitrateKbps = 320, containerExt = "mp3"),
        AddonFormatOption("MP3_192", "MP3 192 kbps", "Transcoded by server", codec = "MP3", bitrateKbps = 192, containerExt = "mp3"),
        AddonFormatOption("OPUS_128", "Opus 128 kbps", "Transcoded by server", codec = "OPUS", bitrateKbps = 128, containerExt = "opus")
    )

    private fun substituteUrl(template: String, values: Map<String, String>): String {
        var out = template
        values.forEach { (k, v) -> out = out.replace("{$k}", enc(v)) }
        return out
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun httpGet(url: String, headers: Map<String, String>): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "NivakPlayer/1.0")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("HTTP $code: ${body.take(120).ifBlank { conn.responseMessage }}")
            body
        } finally {
            conn.disconnect()
        }
    }

    private fun httpPostJson(url: String, jsonBody: String, headers: Map<String, String>): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 12_000
            readTimeout = 20_000
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("User-Agent", "NivakPlayer/1.0")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("HTTP $code: ${body.take(120).ifBlank { conn.responseMessage }}")
            body
        } finally {
            conn.disconnect()
        }
    }
}
