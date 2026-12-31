package com.nivak.player.data.scrobbling

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class LastFmSessionInfo(
    val username: String,
    val sessionKey: String,
    val subscriber: Int = 0
)

class LastFmException(
    val code: Int,
    override val message: String
) : Exception(message)

/**
 * Pure-OkHttp Last.fm / Libre.fm AudioScrobbler 2.0 client.
 * Signs every parameter payload with Last.fm MD5 `api_sig` (excluding `format` and `api_sig`).
 */
@Singleton
class LastFmClient @Inject constructor(
    private val credentialStore: LastFmCredentialStore
) {
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    @Volatile
    var endpoint: String = DEFAULT_API_ENDPOINT
        private set

    fun setEndpoint(raw: String) {
        endpoint = normalizeEndpointOrDefault(raw)
    }

    fun resolveCredentials(): Pair<String, String>? {
        credentialStore.readApiCredentials()?.let { return it }
        return if (endpoint == LIBREFM_API_ENDPOINT) {
            LIBREFM_COMPAT_API_KEY to LIBREFM_COMPAT_SECRET
        } else {
            null
        }
    }

    fun getAuthUrl(token: String, apiKey: String): String {
        return if (endpoint == LIBREFM_API_ENDPOINT) {
            "https://libre.fm/api/auth?api_key=$apiKey&token=$token"
        } else {
            "https://www.last.fm/api/auth?api_key=$apiKey&token=$token"
        }
    }

    fun getLoginAuthUrl(token: String, apiKey: String): String {
        return if (endpoint == LIBREFM_API_ENDPOINT) {
            "https://libre.fm/login?next=/api/auth%3Fapi_key%3D$apiKey%26token%3D$token"
        } else {
            "https://www.last.fm/login?next=/api/auth%3Fapi_key%3D$apiKey%26token%3D$token"
        }
    }

    suspend fun getToken(): Result<String> = runCatching {
        val creds = resolveCredentials()
            ?: throw LastFmException(10, "Last.fm client key is not bundled in this build (Last.fm Pro API required)")
        val raw = postSigned(
            apiEndpoint = endpoint,
            apiKey = creds.first,
            secret = creds.second,
            method = "auth.getToken",
            sessionKey = null,
            extra = emptyMap()
        )
        val tok = JSONObject(raw).optString("token", "")
        require(tok.isNotBlank()) { "Last.fm returned an empty token" }
        tok
    }

    suspend fun getSession(token: String): Result<LastFmSessionInfo> = runCatching {
        val creds = resolveCredentials()
            ?: throw LastFmException(10, "Last.fm client key is not bundled in this build (Last.fm Pro API required)")
        val raw = postSigned(
            apiEndpoint = endpoint,
            apiKey = creds.first,
            secret = creds.second,
            method = "auth.getSession",
            sessionKey = null,
            extra = mapOf("token" to token)
        )
        val sessionObj = JSONObject(raw).optJSONObject("session")
            ?: throw LastFmException(14, "Missing session object")
        val name = sessionObj.optString("name", "")
        val key = sessionObj.optString("key", "")
        val subscriber = sessionObj.optInt("subscriber", 0)
        require(name.isNotBlank() && key.isNotBlank()) { "Invalid Last.fm session response" }
        LastFmSessionInfo(username = name, sessionKey = key, subscriber = subscriber)
    }

    suspend fun awaitSession(
        token: String,
        pollMs: Long = 2_500L,
        timeoutMs: Long = 10 * 60_000L
    ): Result<LastFmSessionInfo> {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (true) {
            val result = getSession(token)
            if (!isAwaitingApproval(result)) return result
            if (System.currentTimeMillis() + pollMs > deadline) {
                return Result.failure(LastFmException(ERROR_TOKEN_EXPIRED, "Sign-in timed out"))
            }
            delay(pollMs)
        }
    }

    suspend fun updateNowPlaying(
        artist: String,
        track: String,
        album: String? = null,
        durationSeconds: Int? = null
    ): Result<Unit> = runCatching {
        val creds = resolveCredentials()
            ?: throw LastFmException(10, "Last.fm API credentials not configured")
        val sk = credentialStore.readSessionKey()
            ?: throw LastFmException(9, "Last.fm session key missing")
        postSigned(
            apiEndpoint = endpoint,
            apiKey = creds.first,
            secret = creds.second,
            method = "track.updateNowPlaying",
            sessionKey = sk,
            extra = buildMap {
                put("artist", artist)
                put("track", track)
                album?.takeIf { it.isNotBlank() }?.let { put("album", it) }
                durationSeconds?.takeIf { it > 0 }?.let { put("duration", it.toString()) }
            }
        )
    }

    suspend fun scrobble(
        artist: String,
        track: String,
        timestampSeconds: Long,
        album: String? = null,
        durationSeconds: Int? = null
    ): Result<Unit> = runCatching {
        val creds = resolveCredentials()
            ?: throw LastFmException(10, "Last.fm API credentials not configured")
        val sk = credentialStore.readSessionKey()
            ?: throw LastFmException(9, "Last.fm session key missing")
        postSigned(
            apiEndpoint = endpoint,
            apiKey = creds.first,
            secret = creds.second,
            method = "track.scrobble",
            sessionKey = sk,
            extra = buildMap {
                put("artist[0]", artist)
                put("track[0]", track)
                put("timestamp[0]", timestampSeconds.toString())
                album?.takeIf { it.isNotBlank() }?.let { put("album[0]", it) }
                durationSeconds?.takeIf { it > 0 }?.let { put("duration[0]", it.toString()) }
            }
        )
    }

    private suspend fun postSigned(
        apiEndpoint: String,
        apiKey: String,
        secret: String,
        method: String,
        sessionKey: String?,
        extra: Map<String, String>
    ): String = withContext(Dispatchers.IO) {
        val params = buildSignedFormParams(
            method = method,
            apiKey = apiKey,
            secret = secret,
            sessionKey = sessionKey,
            extra = extra
        )
        val formBody = FormBody.Builder().apply {
            params.forEach { (k, v) -> add(k, v) }
        }.build()

        val req = Request.Builder()
            .url(apiEndpoint)
            .header("User-Agent", USER_AGENT)
            .post(formBody)
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (bodyStr.contains("\"error\"")) {
                val obj = runCatching { JSONObject(bodyStr) }.getOrNull()
                if (obj != null && obj.has("error")) {
                    val code = obj.optInt("error", resp.code)
                    val msg = obj.optString("message", resp.message.ifBlank { "Last.fm error $code" })
                    throw LastFmException(code, msg)
                }
            }
            if (!resp.isSuccessful) {
                throw LastFmException(resp.code, resp.message.ifBlank { "HTTP ${resp.code}" })
            }
            bodyStr
        }
    }

    companion object {
        const val DEFAULT_API_ENDPOINT = "https://ws.audioscrobbler.com/2.0/"
        const val LIBREFM_API_ENDPOINT = "https://libre.fm/2.0/"
        const val LIBREFM_COMPAT_API_KEY = "nivakplayer"
        const val LIBREFM_COMPAT_SECRET = "nivakplayer"
        const val USER_AGENT = "Nivak (https://github.com/Not-Ybhav/Nivak-Music)"
        const val ERROR_TOKEN_UNAUTHORIZED = 14
        const val ERROR_TOKEN_EXPIRED = 15

        const val DEFAULT_SCROBBLE_MIN_DURATION_SEC = 30
        const val DEFAULT_SCROBBLE_DELAY_PERCENT = 0.5f
        const val DEFAULT_SCROBBLE_DELAY_SECONDS = 180

        internal fun computeApiSignature(paramsForSig: Map<String, String>, secret: String): String {
            val sorted = paramsForSig.toSortedMap()
            val raw = sorted.entries.joinToString("") { "${it.key}${it.value}" } + secret
            val digest = MessageDigest.getInstance("MD5").digest(raw.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(Locale.ROOT, it) }
        }

        internal fun buildSignedFormParams(
            method: String,
            apiKey: String,
            secret: String,
            sessionKey: String? = null,
            extra: Map<String, String> = emptyMap(),
            format: String = "json"
        ): Map<String, String> {
            val paramsForSig = LinkedHashMap<String, String>().apply {
                put("method", method)
                put("api_key", apiKey)
                sessionKey?.let { put("sk", it) }
                putAll(extra)
            }
            val sig = computeApiSignature(paramsForSig, secret)
            return LinkedHashMap(paramsForSig).apply {
                put("api_sig", sig)
                put("format", format)
            }
        }

        internal fun isAwaitingApproval(result: Result<*>): Boolean {
            val failure = result.exceptionOrNull() ?: return false
            val code = (failure as? LastFmException)?.code ?: return true
            return code == ERROR_TOKEN_UNAUTHORIZED || code == 8 || code == 11 || code == 16 || code in 500..599
        }

        internal fun normalizeEndpointOrDefault(raw: String): String {
            return runCatching {
                val uri = URI(raw.trim())
                val scheme = uri.scheme?.lowercase(Locale.ROOT)
                require(scheme == "http" || scheme == "https")
                require(!uri.host.isNullOrBlank())
                val path = uri.path?.takeIf { it.isNotBlank() && it != "/" }?.trimEnd('/') ?: "/2.0"
                URI(scheme, uri.userInfo, uri.host, uri.port, "$path/", null, null).toString()
            }.getOrDefault(DEFAULT_API_ENDPOINT)
        }
    }
}
