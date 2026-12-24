package com.nivak.player.data.addons

import android.content.Context
import android.util.Base64
import android.util.Log
import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.function
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

data class SflxDownloadResult(
    val file: File,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val mimeType: String? = null
)

/**
 * Embedded QuickJS runtime that executes SpotiFLAC / Mornye `.sflx` JavaScript extensions
 * directly on-device inside NivakPlayer — no companion bridge server required.
 *
 * Exposes the host contract expected by registry extensions:
 *  - `registerExtension(ext)`
 *  - `http.{get,post,put,delete,head,request}` and synchronous `fetch(url, options)`
 *  - `file.{download,downloadSegments,transformPatternedBlocks,delete,exists,size,readText,writeText}`
 *  - `storage.{get,set,remove,clear}` (persistent per-addon JSON store)
 *  - `utils.{md5,sha256,hmacSha256,base64Encode,base64Decode,randomUserAgent,appUserAgent,sleep,...}`
 *  - `log` / `console` / `btoa` / `atob`
 */
@Singleton
class SflxRuntimeEngine @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val storageDir: File by lazy {
        File(context.filesDir, "addon_storage").apply { mkdirs() }
    }

    private val mutexes = ConcurrentHashMap<String, Mutex>()
    private val cancelledFlags = ConcurrentHashMap<String, AtomicBoolean>()

    private fun mutexFor(addonId: String): Mutex =
        mutexes.getOrPut(addonId) { Mutex() }

    private fun storageFileFor(addonId: String): File =
        File(storageDir, "${AddonParser.sanitizeFileSegment(addonId, "addon")}.json")

    fun cancelDownload(addonId: String) {
        cancelledFlags[addonId]?.set(true)
    }

    suspend fun search(
        addon: InstalledAddon,
        scriptFile: File,
        query: String
    ): AddonSearchResults = withContext(Dispatchers.IO) {
        mutexFor(addon.id).withLock {
            withEngine(addon, scriptFile, cancelFlag = AtomicBoolean(false)) { qjs ->
                val tracks = mutableListOf<AddonSearchTrack>()
                val albums = mutableListOf<AddonSearchAlbum>()
                val errors = mutableListOf<String>()
                val seenTrackIds = mutableSetOf<String>()
                val seenAlbumIds = mutableSetOf<String>()

                fun ingestJsonArray(arr: JSONArray?) {
                    if (arr == null) return
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val itemType = o.optString("item_type")
                            .ifBlank { o.optString("itemType") }
                            .ifBlank { o.optString("type") }
                            .lowercase()
                        if (itemType == "album") {
                            parseSflxAlbum(addon, o)?.let { alb ->
                                if (seenAlbumIds.add(alb.albumId)) albums.add(alb)
                            }
                        } else if (itemType == "playlist" || itemType == "artist") {
                            // Keep search results focused on downloadable tracks & albums
                        } else {
                            parseSflxTrack(addon, o)?.let { tr ->
                                if (seenTrackIds.add(tr.trackId)) tracks.add(tr)
                            }
                        }
                    }
                }

                // 1. Try customSearch(query, { filter: "tracks", limit: 20 })
                val tracksRes = invokeRaw(
                    qjs,
                    "customSearch",
                    JSONArray().put(query).put(JSONObject().put("filter", "tracks").put("limit", 20))
                )
                if (tracksRes.has("__error")) {
                    // Fallback to searchTracks(query, 20)
                    val stRes = invokeRaw(qjs, "searchTracks", JSONArray().put(query).put(20))
                    if (stRes.has("__error")) {
                        val allRes = invokeRaw(qjs, "customSearch", JSONArray().put(query))
                        if (allRes.has("__error")) {
                            errors.add("${addon.displayName}: ${allRes.optString("__error")}")
                        } else {
                            ingestJsonArray(extractResultArray(allRes))
                        }
                    } else {
                        ingestJsonArray(extractResultArray(stRes))
                    }
                } else {
                    ingestJsonArray(extractResultArray(tracksRes))
                }

                // 2. Try customSearch(query, { filter: "albums", limit: 12 })
                val albumsRes = invokeRaw(
                    qjs,
                    "customSearch",
                    JSONArray().put(query).put(JSONObject().put("filter", "albums").put("limit", 12))
                )
                if (!albumsRes.has("__error")) {
                    val arr = extractResultArray(albumsRes)
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            parseSflxAlbum(addon, o)?.let { alb ->
                                if (seenAlbumIds.add(alb.albumId)) albums.add(alb)
                            }
                        }
                    }
                }

                AddonSearchResults(tracks = tracks, albums = albums, errors = errors)
            }
        }
    }

    suspend fun fetchAlbumDetails(
        addon: InstalledAddon,
        scriptFile: File,
        album: AddonSearchAlbum
    ): AddonResult<AddonAlbumDetails> = withContext(Dispatchers.IO) {
        mutexFor(addon.id).withLock {
            runCatching {
                withEngine(addon, scriptFile, cancelFlag = AtomicBoolean(false)) { qjs ->
                    val res = invokeRaw(qjs, "getAlbum", JSONArray().put(album.albumId))
                    if (res.has("__error")) error(res.optString("__error"))
                    val obj = res.optJSONObject("result")
                        ?: error("Extension returned empty album details.")
                    val tracksArr = obj.optJSONArray("tracks")
                        ?: obj.optJSONArray("items")
                        ?: obj.optJSONArray("songs")
                        ?: JSONArray()
                    val tracks = buildList {
                        for (i in 0 until tracksArr.length()) {
                            val tObj = tracksArr.optJSONObject(i) ?: continue
                            val parsed = parseSflxTrack(addon, tObj) ?: continue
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
                    AddonAlbumDetails(
                        album = album.copy(
                            trackCount = tracks.size,
                            availableFormats = album.availableFormats.ifEmpty { addon.qualityOptions }
                        ),
                        tracks = tracks
                    )
                }
            }.fold(
                onSuccess = { AddonResult.Success(it) },
                onFailure = { AddonResult.Error(it.message ?: "Failed to load album from ${addon.displayName}") }
            )
        }
    }

    suspend fun downloadTrack(
        addon: InstalledAddon,
        scriptFile: File,
        track: AddonSearchTrack,
        format: AddonFormatOption,
        outputFile: File,
        onProgress: (Float) -> Unit
    ): AddonResult<SflxDownloadResult> = withContext(Dispatchers.IO) {
        val cancelFlag = AtomicBoolean(false)
        cancelledFlags[addon.id] = cancelFlag
        mutexFor(addon.id).withLock {
            runCatching {
                outputFile.parentFile?.mkdirs()
                withEngine(addon, scriptFile, cancelFlag = cancelFlag, onProgress = onProgress) { qjs ->
                    val options = JSONObject().apply {
                        track.rawJson?.let { raw ->
                            runCatching {
                                put("preparedContext", JSONObject().put("track", JSONObject(raw)))
                            }
                        }
                    }
                    val args = JSONArray()
                        .put(track.trackId)
                        .put(format.id)
                        .put(outputFile.absolutePath)
                        .put(JSONObject.NULL)
                        .put(options)

                    val dlRes = invokeRaw(qjs, "download", args)
                    val dlObj = dlRes.optJSONObject("result")
                    if (!dlRes.has("__error") && dlObj != null) {
                        val success = dlObj.optBoolean("success", false)
                        if (!success) {
                            val errMsg = dlObj.optString("error_message")
                                .ifBlank { dlObj.optString("error") }
                                .ifBlank { "Extension download failed." }
                            error(errMsg)
                        }
                        val actualPath = dlObj.optString("file_path")
                            .ifBlank { dlObj.optString("filePath") }
                            .ifBlank { dlObj.optString("path") }
                            .ifBlank { outputFile.absolutePath }
                        val actualFile = locateDownloadedFile(actualPath, outputFile)
                            ?: error("Downloaded file was not written by ${addon.displayName}.")
                        return@withEngine SflxDownloadResult(
                            file = actualFile,
                            title = dlObj.optString("title").ifBlank { dlObj.optString("name") }.takeIf { it.isNotBlank() },
                            artist = dlObj.optString("artist").ifBlank { dlObj.optString("artists") }.takeIf { it.isNotBlank() },
                            album = dlObj.optString("album").takeIf { it.isNotBlank() }
                        )
                    }

                    // Fallback: some extensions expose getDownloadUrl(trackId, formatId, options)
                    val urlRes = invokeRaw(
                        qjs,
                        "getDownloadUrl",
                        JSONArray().put(track.trackId).put(format.id).put(options)
                    )
                    val urlObj = urlRes.optJSONObject("result")
                    val directUrl = urlObj?.optString("url")
                        ?.ifBlank { urlObj.optString("downloadUrl") }
                        ?.ifBlank { urlObj.optString("download_url") }
                        .orEmpty()
                    if (directUrl.isNotBlank()) {
                        val headers = mutableMapOf<String, String>()
                        urlObj?.optJSONObject("headers")?.let { h ->
                            val ks = h.keys()
                            while (ks.hasNext()) {
                                val k = ks.next()
                                headers[k] = h.optString(k)
                            }
                        }
                        val downloaded = performFileDownload(directUrl, outputFile.absolutePath, headers, cancelFlag, onProgress)
                        if (!downloaded.optBoolean("success", false)) {
                            error(downloaded.optString("error_message").ifBlank { "Direct download failed." })
                        }
                        val f = locateDownloadedFile(outputFile.absolutePath, outputFile)
                            ?: error("Downloaded file missing.")
                        return@withEngine SflxDownloadResult(file = f)
                    }

                    val errText = dlRes.optString("__error").ifBlank { urlRes.optString("__error") }
                        .ifBlank { "${addon.displayName} could not download this track." }
                    error(errText)
                }
            }.fold(
                onSuccess = { AddonResult.Success(it) },
                onFailure = { AddonResult.Error(it.message ?: "Download failed") }
            ).also {
                cancelledFlags.remove(addon.id)
            }
        }
    }

    suspend fun runCustomAction(
        addon: InstalledAddon,
        scriptFile: File,
        action: String
    ): AddonResult<String> = withContext(Dispatchers.IO) {
        mutexFor(addon.id).withLock {
            runCatching {
                withEngine(addon, scriptFile, cancelFlag = AtomicBoolean(false)) { qjs ->
                    val res = invokeRaw(qjs, action, JSONArray())
                    if (res.has("__error")) error(res.optString("__error"))
                    val result = res.opt("result")
                    if (result is JSONObject) {
                        if (result.has("success") && !result.optBoolean("success", true)) {
                            error(result.optString("error_message").ifBlank { result.optString("error") }.ifBlank { "Action failed" })
                        }
                        result.optString("message").ifBlank { "Done!" }
                    } else {
                        "Completed $action!"
                    }
                }
            }.fold(
                onSuccess = { AddonResult.Success(it) },
                onFailure = { AddonResult.Error(it.message ?: "Action failed") }
            )
        }
    }

    private fun locateDownloadedFile(actualPath: String, fallbackFile: File): File? {
        val primary = File(actualPath)
        if (primary.exists() && primary.length() > 0L) return primary
        if (fallbackFile.exists() && fallbackFile.length() > 0L) return fallbackFile
        val base = fallbackFile.absolutePath.substringBeforeLast('.')
        for (ext in listOf("m4a", "flac", "mp3", "opus", "ogg", "wav", "aac", "aiff")) {
            val candidate = File("$base.$ext")
            if (candidate.exists() && candidate.length() > 0L) return candidate
        }
        return null
    }

    private suspend fun <T> withEngine(
        addon: InstalledAddon,
        scriptFile: File,
        cancelFlag: AtomicBoolean,
        onProgress: ((Float) -> Unit)? = null,
        block: suspend (QuickJs) -> T
    ): T {
        val qjs = QuickJs.create(Dispatchers.IO)
        try {
            val store = loadStorageMap(addon.id)
            // Seed addon settings directly into storage AND pass to initialize(settings)
            val initSettings = JSONObject()
            addon.settingsSchema.forEach { field ->
                val v = addon.settingsValues[field.key] ?: field.defaultValue
                if (v.isNotBlank()) {
                    initSettings.put(field.key, if (field.type.equals("boolean", true)) v.equals("true", true) else v)
                    if (!store.containsKey(field.key)) store[field.key] = v
                }
            }
            addon.settingsValues.forEach { (k, v) ->
                initSettings.put(k, v)
                store[k] = v
            }

            qjs.function("__nivakHostCall") { args ->
                val reqJson = args.firstOrNull()?.toString() ?: "{}"
                handleHostCall(addon, store, cancelFlag, onProgress, reqJson)
            }

            qjs.evaluate<Any?>(HOST_BOOTSTRAP_JS)
            val scriptSource = scriptFile.readText(Charsets.UTF_8)
            qjs.evaluate<Any?>(scriptSource)

            // Invoke extension.initialize(settings) if exported
            invokeRaw(qjs, "initialize", JSONArray().put(initSettings))

            return withTimeout(if (onProgress != null) 180_000L else 45_000L) {
                block(qjs)
            }
        } finally {
            runCatching { qjs.close() }
        }
    }

    private suspend fun invokeRaw(qjs: QuickJs, method: String, args: JSONArray): JSONObject {
        val escapedMethod = JSONObject.quote(method)
        val escapedArgs = JSONObject.quote(args.toString())
        val raw = runCatching {
            qjs.evaluate<String>("globalThis.__nivakInvoke($escapedMethod, $escapedArgs)")
        }.getOrElse { err ->
            return JSONObject().put("__error", err.message ?: err.javaClass.simpleName)
        }
        return runCatching { JSONObject(raw) }
            .getOrElse { JSONObject().put("__error", "Malformed JSON response from extension.") }
    }

    private fun handleHostCall(
        addon: InstalledAddon,
        store: MutableMap<String, String>,
        cancelFlag: AtomicBoolean,
        onProgress: ((Float) -> Unit)?,
        reqJson: String
    ): String {
        return try {
            val req = JSONObject(reqJson)
            val op = req.optString("op")
            val p = req.optJSONObject("payload") ?: JSONObject()
            val result: Any = when (op) {
                "http.request" -> performHttpRequest(
                    method = p.optString("method", "GET").uppercase(),
                    url = p.optString("url"),
                    body = if (p.isNull("body")) null else p.optString("body"),
                    headers = jsonObjectToMap(p.optJSONObject("headers"))
                )
                "file.download" -> {
                    val outPath = p.optString("outputPath")
                    val headers = jsonObjectToMap(p.optJSONObject("headers"))
                    performFileDownload(p.optString("url"), outPath, headers, cancelFlag, onProgress)
                }
                "file.downloadSegments" -> {
                    val urlsArr = p.optJSONArray("urls") ?: JSONArray()
                    val urls = List(urlsArr.length()) { urlsArr.optString(it) }.filter { it.isNotBlank() }
                    val outPath = p.optString("outputPath")
                    val headers = jsonObjectToMap(p.optJSONObject("headers"))
                    performDownloadSegments(urls, outPath, headers, cancelFlag, onProgress)
                }
                "file.transformPatternedBlocks" -> {
                    val srcPath = p.optString("inputPath")
                    val dstPath = p.optString("outputPath")
                    val spec = p.optJSONObject("spec") ?: JSONObject()
                    performTransformPatternedBlocks(srcPath, dstPath, spec, onProgress)
                }
                "file.delete" -> {
                    val f = File(p.optString("path"))
                    val ok = !f.exists() || f.delete()
                    JSONObject().put("success", ok)
                }
                "file.exists" -> JSONObject().put("exists", File(p.optString("path")).exists())
                "file.size" -> {
                    val f = File(p.optString("path"))
                    JSONObject().put("size", if (f.exists()) f.length() else 0L)
                }
                "file.readText" -> {
                    val f = File(p.optString("path"))
                    JSONObject().put("text", if (f.exists()) f.readText(Charsets.UTF_8) else "")
                }
                "file.writeText" -> {
                    val f = File(p.optString("path"))
                    f.parentFile?.mkdirs()
                    f.writeText(p.optString("text"), Charsets.UTF_8)
                    JSONObject().put("success", true)
                }
                "storage.get" -> {
                    val k = p.optString("key")
                    val v = store[k]
                    if (v != null) JSONObject().put("found", true).put("value", v)
                    else JSONObject().put("found", false).put("value", JSONObject.NULL)
                }
                "storage.set" -> {
                    val k = p.optString("key")
                    val v = if (p.isNull("value")) null else p.optString("value")
                    if (v == null) store.remove(k) else store[k] = v
                    saveStorageMap(addon.id, store)
                    JSONObject().put("success", true)
                }
                "storage.remove" -> {
                    store.remove(p.optString("key"))
                    saveStorageMap(addon.id, store)
                    JSONObject().put("success", true)
                }
                "storage.clear" -> {
                    store.clear()
                    saveStorageMap(addon.id, store)
                    JSONObject().put("success", true)
                }
                "utils.md5" -> JSONObject().put("value", hashHex(p.optString("input"), "MD5"))
                "utils.sha256" -> JSONObject().put("value", hashHex(p.optString("input"), "SHA-256"))
                "utils.hmacSha256" -> JSONObject().put("value", hmacSha256Hex(p.optString("key"), p.optString("input")))
                "utils.base64Encode" -> {
                    val bytes = p.optString("input").toByteArray(Charsets.UTF_8)
                    JSONObject().put("value", Base64.encodeToString(bytes, Base64.NO_WRAP))
                }
                "utils.base64Decode" -> {
                    val bytes = Base64.decode(p.optString("input"), Base64.DEFAULT)
                    JSONObject().put("value", String(bytes, Charsets.UTF_8))
                }
                "utils.sleep" -> {
                    val ms = p.optLong("ms", 0L).coerceIn(0L, 10_000L)
                    if (ms > 0L) Thread.sleep(ms)
                    JSONObject().put("ok", true)
                }
                "utils.isCancelled" -> JSONObject().put("cancelled", cancelFlag.get())
                "utils.randomUserAgent" -> JSONObject().put("value", RANDOM_UAS.random())
                "utils.appUserAgent" -> JSONObject().put("value", APP_USER_AGENT)
                "log" -> {
                    val level = p.optString("level", "debug")
                    val msg = "[Sflx:${addon.id}] ${p.optString("message")}"
                    when (level) {
                        "error" -> Log.e("NivakAddons", msg)
                        "warn" -> Log.w("NivakAddons", msg)
                        "info" -> Log.i("NivakAddons", msg)
                        else -> Log.d("NivakAddons", msg)
                    }
                    JSONObject().put("ok", true)
                }
                "ffmpeg.convert" -> JSONObject()
                    .put("success", false)
                    .put("error_message", "FFmpeg remuxing is not bundled in NivakPlayer.")
                else -> JSONObject().put("error", "Unsupported host op: $op")
            }
            result.toString()
        } catch (e: Throwable) {
            JSONObject()
                .put("ok", false)
                .put("success", false)
                .put("error", e.message ?: e.javaClass.simpleName)
                .put("error_message", e.message ?: e.javaClass.simpleName)
                .toString()
        }
    }

    private fun performHttpRequest(
        method: String,
        url: String,
        body: String?,
        headers: Map<String, String>
    ): JSONObject {
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            return JSONObject().put("ok", false).put("statusCode", 0).put("status", 0)
                .put("body", "").put("error", "Invalid URL scheme: $url")
        }
        var currentUrl = url
        var redirects = 0
        while (redirects < 6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 15_000
                readTimeout = 25_000
                instanceFollowRedirects = false
                if (!headers.keys.any { it.equals("User-Agent", true) }) {
                    setRequestProperty("User-Agent", APP_USER_AGENT)
                }
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
                if (body != null && method in setOf("POST", "PUT", "PATCH")) {
                    doOutput = true
                    outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
            }
            try {
                val code = conn.responseCode
                if (code in setOf(301, 302, 303, 307, 308)) {
                    val loc = conn.getHeaderField("Location")
                    if (!loc.isNullOrBlank()) {
                        currentUrl = URL(URL(currentUrl), loc).toString()
                        redirects++
                        continue
                    }
                }
                val stream = if (code in 200..399) conn.inputStream else conn.errorStream
                val respBody = if (method == "HEAD") "" else stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                val respHeaders = JSONObject()
                conn.headerFields.forEach { (k, values) ->
                    if (k != null && !values.isNullOrEmpty()) {
                        respHeaders.put(k, values.joinToString(", "))
                        respHeaders.put(k.lowercase(), values.joinToString(", "))
                    }
                }
                return JSONObject()
                    .put("ok", code in 200..299)
                    .put("statusCode", code)
                    .put("status", code)
                    .put("body", respBody)
                    .put("headers", respHeaders)
                    .put("url", currentUrl)
                    .apply {
                        if (code !in 200..299) put("error", "HTTP $code")
                    }
            } catch (e: Throwable) {
                return JSONObject()
                    .put("ok", false)
                    .put("statusCode", 0)
                    .put("status", 0)
                    .put("body", "")
                    .put("headers", JSONObject())
                    .put("url", currentUrl)
                    .put("error", e.message ?: "Network error")
            } finally {
                conn.disconnect()
            }
        }
        return JSONObject().put("ok", false).put("statusCode", 0).put("status", 0)
            .put("body", "").put("error", "Too many redirects")
    }

    private fun performFileDownload(
        url: String,
        outputPath: String,
        headers: Map<String, String>,
        cancelFlag: AtomicBoolean,
        onProgress: ((Float) -> Unit)?
    ): JSONObject {
        if (url.isBlank() || outputPath.isBlank()) {
            return JSONObject().put("success", false).put("error_message", "Missing download URL or output path.")
        }
        val dest = File(outputPath)
        dest.parentFile?.mkdirs()
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 45_000
            instanceFollowRedirects = true
            if (!headers.keys.any { it.equals("User-Agent", true) }) {
                setRequestProperty("User-Agent", APP_USER_AGENT)
            }
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                return JSONObject()
                    .put("success", false)
                    .put("error_message", "Download HTTP $code")
                    .put("error_type", "http_error")
            }
            val total = conn.contentLengthLong
            var written = 0L
            val buf = ByteArray(16 * 1024)
            var lastEmit = 0L
            conn.inputStream.use { input ->
                FileOutputStream(dest).use { out ->
                    while (true) {
                        if (cancelFlag.get()) {
                            runCatching { dest.delete() }
                            return JSONObject().put("success", false).put("error_type", "cancelled").put("error_message", "Cancelled")
                        }
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        written += read
                        val now = System.currentTimeMillis()
                        if (total > 0L && now - lastEmit >= 160L) {
                            lastEmit = now
                            onProgress?.invoke((written.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                    out.flush()
                }
            }
            onProgress?.invoke(1f)
            JSONObject()
                .put("success", true)
                .put("file_path", dest.absolutePath)
                .put("size", written)
        } catch (e: Throwable) {
            runCatching { dest.delete() }
            JSONObject()
                .put("success", false)
                .put("error_message", e.message ?: "Download failed")
                .put("error_type", "download_error")
        } finally {
            conn.disconnect()
        }
    }

    private fun performDownloadSegments(
        urls: List<String>,
        outputPath: String,
        headers: Map<String, String>,
        cancelFlag: AtomicBoolean,
        onProgress: ((Float) -> Unit)?
    ): JSONObject {
        if (urls.isEmpty() || outputPath.isBlank()) {
            return JSONObject().put("success", false).put("error_message", "No segments to download.")
        }
        val dest = File(outputPath)
        dest.parentFile?.mkdirs()
        var totalWritten = 0L
        val buf = ByteArray(16 * 1024)
        return try {
            FileOutputStream(dest).use { out ->
                urls.forEachIndexed { idx, segUrl ->
                    if (cancelFlag.get()) {
                        runCatching { dest.delete() }
                        return JSONObject().put("success", false).put("error_type", "cancelled").put("error_message", "Cancelled")
                    }
                    val conn = (URL(segUrl).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 15_000
                        readTimeout = 30_000
                        instanceFollowRedirects = true
                        if (!headers.keys.any { it.equals("User-Agent", true) }) {
                            setRequestProperty("User-Agent", APP_USER_AGENT)
                        }
                        headers.forEach { (k, v) -> setRequestProperty(k, v) }
                    }
                    try {
                        val code = conn.responseCode
                        if (code !in 200..299) error("Segment $idx HTTP $code")
                        conn.inputStream.use { input ->
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                out.write(buf, 0, read)
                                totalWritten += read
                            }
                        }
                    } finally {
                        conn.disconnect()
                    }
                    onProgress?.invoke(((idx + 1).toFloat() / urls.size.toFloat()).coerceIn(0f, 1f))
                }
                out.flush()
            }
            JSONObject().put("success", true).put("file_path", dest.absolutePath).put("size", totalWritten)
        } catch (e: Throwable) {
            runCatching { dest.delete() }
            JSONObject().put("success", false).put("error_message", e.message ?: "Segment download failed")
        }
    }

    /**
     * Supports Deezer's Blowfish-CBC patterned block decryption (`transformEvery = 3`, `segmentSize = 2048`).
     */
    private fun performTransformPatternedBlocks(
        inputPath: String,
        outputPath: String,
        spec: JSONObject,
        onProgress: ((Float) -> Unit)?
    ): JSONObject {
        val src = File(inputPath)
        val dst = File(outputPath)
        if (!src.exists()) {
            return JSONObject().put("success", false).put("error_message", "Encrypted input file not found.")
        }
        return try {
            dst.parentFile?.mkdirs()
            val algo = spec.optString("algorithm", "blowfish").lowercase()
            val mode = spec.optString("mode", "cbc").uppercase()
            val cipherName = when (algo) {
                "aes" -> "AES/$mode/NoPadding"
                else -> "Blowfish/$mode/NoPadding"
            }
            val keySpecName = if (algo == "aes") "AES" else "Blowfish"
            val keyStr = spec.optString("key")
            val ivStr = spec.optString("iv")
            val keyBytes = if (spec.optString("keyEncoding", "hex").equals("hex", true)) {
                hexToBytes(keyStr)
            } else keyStr.toByteArray(Charsets.UTF_8)
            val ivBytes = if (spec.optString("ivEncoding", "hex").equals("hex", true)) {
                hexToBytes(ivStr)
            } else ivStr.toByteArray(Charsets.UTF_8)

            val segSize = spec.optInt("segmentSize", 2048).coerceAtLeast(16)
            val transformEvery = spec.optInt("transformEvery", 3).coerceAtLeast(1)
            val transformOffset = spec.optInt("transformOffset", 0)
            val transformPartial = spec.optBoolean("transformPartial", false)
            val opMode = if (spec.optString("operation", "decrypt").equals("encrypt", true)) {
                Cipher.ENCRYPT_MODE
            } else Cipher.DECRYPT_MODE

            val keySpec = SecretKeySpec(keyBytes, keySpecName)
            val ivSpec = IvParameterSpec(ivBytes)
            val totalSize = src.length().coerceAtLeast(1L)
            var processed = 0L
            var blockIndex = 0L
            val block = ByteArray(segSize)

            FileInputStream(src).use { input ->
                FileOutputStream(dst).use { out ->
                    while (true) {
                        var filled = 0
                        while (filled < segSize) {
                            val r = input.read(block, filled, segSize - filled)
                            if (r <= 0) break
                            filled += r
                        }
                        if (filled <= 0) break
                        val shouldTransform = ((blockIndex - transformOffset) % transformEvery == 0L) &&
                            (filled == segSize || transformPartial)
                        if (shouldTransform) {
                            val cipher = Cipher.getInstance(cipherName)
                            cipher.init(opMode, keySpec, ivSpec)
                            val transformed = cipher.doFinal(block, 0, filled)
                            out.write(transformed)
                        } else {
                            out.write(block, 0, filled)
                        }
                        processed += filled
                        blockIndex++
                        if (blockIndex % 64L == 0L) {
                            onProgress?.invoke((processed.toFloat() / totalSize.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                    out.flush()
                }
            }
            onProgress?.invoke(1f)
            JSONObject().put("success", true).put("file_path", dst.absolutePath).put("size", dst.length())
        } catch (e: Throwable) {
            runCatching { dst.delete() }
            JSONObject().put("success", false).put("error_message", e.message ?: "Block decrypt failed")
        }
    }

    private fun extractResultArray(res: JSONObject): JSONArray? {
        val raw = res.opt("result") ?: return null
        return when (raw) {
            is JSONArray -> raw
            is JSONObject -> raw.optJSONArray("tracks")
                ?: raw.optJSONArray("items")
                ?: raw.optJSONArray("results")
                ?: raw.optJSONArray("songs")
            else -> null
        }
    }

    private fun parseSflxTrack(addon: InstalledAddon, o: JSONObject): AddonSearchTrack? {
        val id = o.optString("id")
            .ifBlank { o.optString("track_id") }
            .ifBlank { o.optString("spotify_id") }
            .ifBlank { o.optString("token") }
            .ifBlank { o.optString("url") }
            .trim()
        val title = o.optString("name").ifBlank { o.optString("title") }.trim()
        if (id.isBlank() || title.isBlank()) return null

        val artist = extractArtistString(o)
        val album = when (val a = o.opt("album")) {
            is JSONObject -> a.optString("name").ifBlank { a.optString("title") }
            is String -> a
            else -> ""
        }.ifBlank { o.optString("album_name").ifBlank { o.optString("albumName") } }

        val albumId = o.optString("album_id")
            .ifBlank { o.optString("albumId") }
            .ifBlank { (o.opt("album") as? JSONObject)?.optString("id").orEmpty() }
            .takeIf { it.isNotBlank() }

        val coverUrl = extractImageUrl(o)
        val durationMs = when {
            o.has("duration_ms") -> o.optLong("duration_ms")
            o.has("durationMs") -> o.optLong("durationMs")
            o.has("duration") -> o.optLong("duration").let { if (it in 1..2000) it * 1000L else it }
            else -> 0L
        }
        val year = o.optString("release_date").take(4).toIntOrNull()
            ?: o.optInt("year", 0)
        val isLossless = addon.qualityOptions.any { it.isLossless } || o.optBoolean("isLossless", false)

        return AddonSearchTrack(
            addonId = addon.id,
            addonName = addon.displayName,
            trackId = id,
            title = title,
            artist = artist.ifBlank { "Unknown Artist" },
            album = album,
            albumId = albumId,
            artworkUrl = coverUrl,
            durationMs = durationMs,
            year = year,
            trackNumber = o.optInt("track_number", o.optInt("trackNumber", 0)),
            isLossless = isLossless,
            availableFormats = addon.qualityOptions,
            rawJson = o.toString()
        )
    }

    private fun parseSflxAlbum(addon: InstalledAddon, o: JSONObject): AddonSearchAlbum? {
        val id = o.optString("id")
            .ifBlank { o.optString("album_id") }
            .ifBlank { o.optString("token") }
            .ifBlank { o.optString("url") }
            .trim()
        val title = o.optString("name").ifBlank { o.optString("title") }.trim()
        if (id.isBlank() || title.isBlank()) return null

        return AddonSearchAlbum(
            addonId = addon.id,
            addonName = addon.displayName,
            albumId = id,
            title = title,
            artist = extractArtistString(o).ifBlank { "Unknown Artist" },
            artworkUrl = extractImageUrl(o),
            year = o.optString("release_date").take(4).toIntOrNull() ?: o.optInt("year", 0),
            trackCount = o.optInt("total_tracks", o.optInt("track_count", o.optInt("trackCount", 0))),
            availableFormats = addon.qualityOptions
        )
    }

    private fun extractArtistString(o: JSONObject): String {
        val raw = o.opt("artists") ?: o.opt("artist") ?: return o.optString("album_artist")
        return when (raw) {
            is String -> raw
            is JSONArray -> buildList {
                for (i in 0 until raw.length()) {
                    when (val el = raw.opt(i)) {
                        is String -> if (el.isNotBlank()) add(el)
                        is JSONObject -> el.optString("name").takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }.joinToString(", ")
            is JSONObject -> raw.optString("name")
            else -> ""
        }
    }

    private fun extractImageUrl(o: JSONObject): String? {
        for (key in listOf("cover_url", "coverUrl", "artwork_url", "artworkUrl", "images", "image", "thumbnail")) {
            val v = o.opt(key) ?: continue
            when (v) {
                is String -> if (v.startsWith("http")) return v
                is JSONArray -> {
                    for (i in 0 until v.length()) {
                        val el = v.opt(i)
                        if (el is String && el.startsWith("http")) return el
                        if (el is JSONObject) {
                            val u = el.optString("url").ifBlank { el.optString("link") }
                            if (u.startsWith("http")) return u
                        }
                    }
                }
            }
        }
        return null
    }

    private fun jsonObjectToMap(obj: JSONObject?): Map<String, String> {
        if (obj == null) return emptyMap()
        return buildMap {
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                put(k, obj.optString(k))
            }
        }
    }

    private fun hashHex(input: String, algo: String): String {
        val digest = MessageDigest.getInstance(algo).digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun hmacSha256Hex(key: String, input: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(input.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        val len = clean.length / 2
        val out = ByteArray(len)
        for (i in 0 until len) {
            out[i] = clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        return out
    }

    private fun loadStorageMap(addonId: String): MutableMap<String, String> {
        val f = storageFileFor(addonId)
        if (!f.exists() || f.length() == 0L) return mutableMapOf()
        return runCatching {
            val obj = JSONObject(f.readText(Charsets.UTF_8))
            val out = mutableMapOf<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                out[k] = obj.optString(k)
            }
            out
        }.getOrDefault(mutableMapOf())
    }

    private fun saveStorageMap(addonId: String, map: Map<String, String>) {
        runCatching {
            val obj = JSONObject()
            map.forEach { (k, v) -> obj.put(k, v) }
            storageFileFor(addonId).writeText(obj.toString(), Charsets.UTF_8)
        }
    }

    companion object {
        private const val APP_USER_AGENT = "SpotiFLAC-Mobile/4.0 (NivakPlayer Android)"
        private val RANDOM_UAS = listOf(
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36",
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36",
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_5) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        )

        private val HOST_BOOTSTRAP_JS = """
            (function () {
              var _ext = null;
              function _call(op, payload) {
                var raw = __nivakHostCall(JSON.stringify({ op: op, payload: payload || {} }));
                return JSON.parse(raw);
              }
              globalThis.registerExtension = function (ext) {
                _ext = ext;
                globalThis.__nivakExt = ext;
              };
              globalThis.__nivakInvoke = function (method, argsJson) {
                try {
                  if (!_ext || typeof _ext[method] !== "function") {
                    return JSON.stringify({ __error: "Method '" + method + "' not exported by extension" });
                  }
                  var args = argsJson ? JSON.parse(argsJson) : [];
                  var out = _ext[method].apply(_ext, args);
                  return JSON.stringify({ result: out === undefined ? null : out });
                } catch (e) {
                  return JSON.stringify({ __error: (e && e.message) ? e.message : String(e) });
                }
              };
              globalThis.http = {
                request: function (url, opts) {
                  opts = opts || {};
                  return _call("http.request", {
                    method: opts.method || "GET",
                    url: String(url || ""),
                    body: opts.body === undefined ? null : String(opts.body),
                    headers: opts.headers || {}
                  });
                },
                get: function (url, headers) {
                  return _call("http.request", { method: "GET", url: String(url || ""), headers: headers || {} });
                },
                post: function (url, body, headers) {
                  return _call("http.request", {
                    method: "POST",
                    url: String(url || ""),
                    body: body === undefined || body === null ? null : (typeof body === "string" ? body : JSON.stringify(body)),
                    headers: headers || {}
                  });
                },
                put: function (url, body, headers) {
                  return _call("http.request", {
                    method: "PUT",
                    url: String(url || ""),
                    body: body === undefined || body === null ? null : (typeof body === "string" ? body : JSON.stringify(body)),
                    headers: headers || {}
                  });
                },
                delete: function (url, headers) {
                  return _call("http.request", { method: "DELETE", url: String(url || ""), headers: headers || {} });
                },
                head: function (url, headers) {
                  return _call("http.request", { method: "HEAD", url: String(url || ""), headers: headers || {} });
                }
              };
              globalThis.fetch = function (url, opts) {
                opts = opts || {};
                var r = _call("http.request", {
                  method: opts.method || "GET",
                  url: String(url || ""),
                  body: opts.body === undefined || opts.body === null ? null : String(opts.body),
                  headers: opts.headers || {}
                });
                r.text = function () { return r.body || ""; };
                r.json = function () { return JSON.parse(r.body || "{}"); };
                return r;
              };
              globalThis.file = {
                download: function (url, outputPath, opts) {
                  opts = opts || {};
                  var headers = opts.headers || (!opts.onProgress ? opts : {});
                  var res = _call("file.download", {
                    url: String(url || ""),
                    outputPath: String(outputPath || ""),
                    headers: headers || {}
                  });
                  if (res && res.success && typeof opts.onProgress === "function") {
                    try { opts.onProgress(res.size || 1, res.size || 1); } catch (_) {}
                  }
                  return res;
                },
                downloadSegments: function (urls, outputPath, opts) {
                  opts = opts || {};
                  var res = _call("file.downloadSegments", {
                    urls: Array.isArray(urls) ? urls : [],
                    outputPath: String(outputPath || ""),
                    headers: opts.headers || {}
                  });
                  if (res && res.success && typeof opts.onProgress === "function") {
                    try { opts.onProgress(res.size || 1, res.size || 1, urls.length, urls.length); } catch (_) {}
                  }
                  return res;
                },
                transformPatternedBlocks: function (inputPath, outputPath, spec, onProgress) {
                  var res = _call("file.transformPatternedBlocks", {
                    inputPath: String(inputPath || ""),
                    outputPath: String(outputPath || ""),
                    spec: spec || {}
                  });
                  if (res && res.success && typeof onProgress === "function") {
                    try { onProgress(res.size || 1, res.size || 1); } catch (_) {}
                  }
                  return res;
                },
                delete: function (path) { return _call("file.delete", { path: String(path || "") }); },
                exists: function (path) { return _call("file.exists", { path: String(path || "") }).exists; },
                size: function (path) { return _call("file.size", { path: String(path || "") }).size; },
                readText: function (path) { return _call("file.readText", { path: String(path || "") }).text; },
                writeText: function (path, text) { return _call("file.writeText", { path: String(path || ""), text: String(text || "") }); }
              };
              globalThis.storage = {
                get: function (key) {
                  var r = _call("storage.get", { key: String(key || "") });
                  return r.found ? r.value : null;
                },
                set: function (key, value) {
                  _call("storage.set", { key: String(key || ""), value: value === undefined || value === null ? null : String(value) });
                },
                remove: function (key) { _call("storage.remove", { key: String(key || "") }); },
                clear: function () { _call("storage.clear", {}); }
              };
              globalThis.utils = {
                md5: function (s) { return _call("utils.md5", { input: String(s || "") }).value; },
                sha256: function (s) { return _call("utils.sha256", { input: String(s || "") }).value; },
                hmacSha256: function (k, s) { return _call("utils.hmacSha256", { key: String(k || ""), input: String(s || "") }).value; },
                base64Encode: function (s) { return _call("utils.base64Encode", { input: String(s || "") }).value; },
                base64Decode: function (s) { return _call("utils.base64Decode", { input: String(s || "") }).value; },
                randomUserAgent: function () { return _call("utils.randomUserAgent", {}).value; },
                appUserAgent: function () { return _call("utils.appUserAgent", {}).value; },
                sleep: function (ms) { _call("utils.sleep", { ms: Number(ms) || 0 }); },
                isDownloadCancelled: function () { return !!_call("utils.isCancelled", {}).cancelled; },
                isRequestCancelled: function () { return !!_call("utils.isCancelled", {}).cancelled; },
                hexToBytes: function (hex) {
                  var out = [];
                  for (var i = 0; i < hex.length; i += 2) out.push(parseInt(hex.substr(i, 2), 16));
                  return out;
                },
                bytesToHex: function (arr) {
                  var hex = "";
                  for (var i = 0; i < arr.length; i++) hex += ("0" + (arr[i] & 0xff).toString(16)).slice(-2);
                  return hex;
                }
              };
              globalThis.btoa = function (s) { return globalThis.utils.base64Encode(s); };
              globalThis.atob = function (s) { return globalThis.utils.base64Decode(s); };
              globalThis.ffmpeg = {
                convert: function () { return _call("ffmpeg.convert", {}); }
              };
              function _log(level, args) {
                var parts = [];
                for (var i = 0; i < args.length; i++) {
                  var v = args[i];
                  parts.push(typeof v === "string" ? v : (function () { try { return JSON.stringify(v); } catch (_) { return String(v); } })());
                }
                _call("log", { level: level, message: parts.join(" ") });
              }
              globalThis.log = {
                debug: function () { _log("debug", arguments); },
                info: function () { _log("info", arguments); },
                warn: function () { _log("warn", arguments); },
                error: function () { _log("error", arguments); }
              };
              globalThis.console = {
                log: function () { _log("info", arguments); },
                debug: function () { _log("debug", arguments); },
                info: function () { _log("info", arguments); },
                warn: function () { _log("warn", arguments); },
                error: function () { _log("error", arguments); }
              };
              if (!globalThis.session) {
                globalThis.session = {
                  completeGrant: function () { return { success: false, error_message: "Interactive web session grant not supported." }; },
                  signedFetch: function (url, opts) { return globalThis.fetch(url, opts); }
                };
              }
            })();
        """.trimIndent()
    }
}
