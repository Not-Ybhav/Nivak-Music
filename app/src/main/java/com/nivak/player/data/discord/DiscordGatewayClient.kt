package com.nivak.player.data.discord

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class DiscordPresencePayload(
    val status: String = "online",
    val activityName: String = "Music",
    val details: String? = null,
    val detailsUrl: String? = null,
    val state: String? = null,
    val type: Int = 2,
    val statusDisplayType: Int = 2,
    val startTimeMs: Long? = null,
    val endTimeMs: Long? = null,
    val sinceMs: Long? = null,
    val largeImage: String? = null,
    val largeText: String? = null,
    val buttons: List<Pair<String, String>> = emptyList(),
    val applicationId: String? = null
) {
    fun toWireJson(): String {
        val activities = JSONArray()
        if (details != null || state != null) {
            val act = JSONObject().apply {
                put("name", activityName)
                put("type", type)
                put("status_display_type", statusDisplayType)
                details?.let { put("details", it) }
                detailsUrl?.let { put("details_url", it) }
                state?.let { put("state", it) }
                if (startTimeMs != null || endTimeMs != null) {
                    put("timestamps", JSONObject().apply {
                        startTimeMs?.let { put("start", it) }
                        endTimeMs?.let { put("end", it) }
                    })
                }
                if (largeImage != null || largeText != null) {
                    put("assets", JSONObject().apply {
                        largeImage?.let { put("large_image", it) }
                        largeText?.let { put("large_text", it) }
                    })
                }
                if (buttons.isNotEmpty()) {
                    put("buttons", JSONArray(buttons.map { it.first }))
                    put("metadata", JSONObject().apply {
                        put("button_urls", JSONArray(buttons.map { it.second }))
                    })
                    applicationId?.let { put("application_id", it) }
                }
            }
            activities.put(act)
        }
        val dObj = JSONObject().apply {
            put("activities", activities)
            put("afk", true)
            put("since", sinceMs ?: JSONObject.NULL)
            put("status", status)
        }
        return JSONObject().apply {
            put("op", OP_PRESENCE_UPDATE)
            put("d", dObj)
        }.toString()
    }

    companion object {
        const val OP_DISPATCH = 0
        const val OP_HEARTBEAT = 1
        const val OP_IDENTIFY = 2
        const val OP_PRESENCE_UPDATE = 3
        const val OP_RESUME = 6
        const val OP_RECONNECT = 7
        const val OP_INVALID_SESSION = 9
        const val OP_HELLO = 10
        const val OP_HEARTBEAT_ACK = 11
    }
}

/**
 * Pure-OkHttp Discord Gateway v9 client modeled after BitChord's KizzyRPC + DiscordWebSocket:
 * - Heartbeat loop with ACK watchdog using SystemClock.elapsedRealtime()
 * - Session RESUME support + exponential reconnect backoff
 * - Replays the latest presence onto new READY/RESUMED sessions
 * - Resolves external artwork URLs into Discord `mp:` proxied asset paths
 */
class DiscordGatewayClient(
    context: Context,
    private val httpClient: OkHttpClient,
    private val token: String
) {
    private val userAgent = DiscordSuperProperties.resolveUserAgent(context)
    private val superPropsBase64 = DiscordSuperProperties.buildBase64(userAgent)

    private val supervisor = SupervisorJob()
    private val scope = CoroutineScope(supervisor + Dispatchers.IO)
    private val loopLock = Any()
    private val presenceLock = Mutex()
    private val retrySignal = Channel<Unit>(Channel.CONFLATED)

    private var connectionLoop: Job? = null
    private var heartbeatJob: Job? = null
    @Volatile private var activeSocket: WebSocket? = null
    @Volatile private var closed = false
    @Volatile private var sequence = 0
    @Volatile private var sessionId: String? = null
    @Volatile private var resumeGatewayUrl: String? = null
    @Volatile private var heartbeatIntervalMs = 0L
    @Volatile private var lastAckAtMs = 0L
    @Volatile private var awaitingAck = false
    @Volatile private var immediateRetry = false
    @Volatile private var lastPresence: DiscordPresencePayload? = null
    @Volatile private var deliveredPresence: DiscordPresencePayload? = null
    private val sessionReady = MutableStateFlow(false)

    private val externalAssetCache = HashMap<String, String>()

    fun connect() {
        if (closed) return
        synchronized(loopLock) {
            if (connectionLoop?.isActive == true) return
            connectionLoop = scope.launch { runConnectionLoop() }
        }
    }

    fun retryNow() {
        retrySignal.trySend(Unit)
    }

    fun isConnected(): Boolean =
        sessionReady.value && activeSocket != null && !isStale()

    suspend fun sendActivity(payload: DiscordPresencePayload) {
        val resolvedPayload = resolveImagesIfNeeded(payload)
        lastPresence = resolvedPayload
        if (closed) return
        if (sessionReady.value && isStale()) {
            dropActiveSocket("stale before presence push")
        }
        connect()
        retryNow()
        val ready = withTimeoutOrNull(SESSION_WAIT_TIMEOUT_MS) {
            sessionReady.first { it }
        }
        if (ready == null) return
        sendPresence(resolvedPayload)
    }

    suspend fun clearActivity() {
        val empty = DiscordPresencePayload(status = "online")
        lastPresence = empty
        if (closed || !isConnected()) return
        sendPresence(empty)
    }

    fun close() {
        closed = true
        sessionReady.value = false
        lastPresence = null
        heartbeatJob?.cancel()
        heartbeatJob = null
        connectionLoop?.cancel()
        connectionLoop = null
        forgetSession()
        val sock = activeSocket
        activeSocket = null
        runCatching { sock?.close(1000, "Client closed") }
        runCatching { sock?.cancel() }
        supervisor.cancel()
    }

    private suspend fun runConnectionLoop() {
        var attemptDelayMs = INITIAL_RECONNECT_DELAY_MS
        while (scope.isActive && !closed) {
            val connectedOk = runSingleSession()
            if (closed || !scope.isActive) break
            if (connectedOk) {
                attemptDelayMs = INITIAL_RECONNECT_DELAY_MS
            }
            if (immediateRetry) {
                immediateRetry = false
                attemptDelayMs = INITIAL_RECONNECT_DELAY_MS
                continue
            }
            drainRetrySignal()
            withTimeoutOrNull(attemptDelayMs) { retrySignal.receive() }
            attemptDelayMs = (attemptDelayMs * 2L).coerceAtMost(MAX_RECONNECT_DELAY_MS)
        }
    }

    private suspend fun runSingleSession(): Boolean {
        val url = resumeGatewayUrl ?: DEFAULT_GATEWAY_URL
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .build()

        val done = CompletableDeferred<Boolean>()
        var becameReady = false

        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                activeSocket = webSocket
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                scope.launch {
                    val readyNow = handleIncomingFrame(webSocket, text)
                    if (readyNow) becameReady = true
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                if (code in FATAL_AUTH_CODES) {
                    forgetSession()
                }
                webSocket.close(code, reason)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (code in FATAL_AUTH_CODES) forgetSession()
                cleanupSessionSocket(webSocket)
                done.complete(becameReady)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                cleanupSessionSocket(webSocket)
                done.complete(becameReady)
            }
        }

        val socket = httpClient.newWebSocket(request, listener)
        activeSocket = socket
        return try {
            done.await()
        } catch (t: Throwable) {
            cleanupSessionSocket(socket)
            false
        }
    }

    private suspend fun handleIncomingFrame(socket: WebSocket, raw: String): Boolean {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return false
        val op = root.optInt("op", -1)
        if (!root.isNull("s")) {
            val s = root.optInt("s", 0)
            if (s > 0) sequence = s
        }
        when (op) {
            DiscordPresencePayload.OP_HELLO -> {
                val d = root.optJSONObject("d") ?: return false
                heartbeatIntervalMs = d.optLong("heartbeat_interval", 41_250L).coerceAtLeast(5_000L)
                if (sequence > 0 && !sessionId.isNullOrBlank()) {
                    sendResume(socket)
                } else {
                    sendIdentify(socket)
                }
                startHeartbeatJob(socket, heartbeatIntervalMs)
                return false
            }

            DiscordPresencePayload.OP_HEARTBEAT -> {
                sendHeartbeat(socket)
                return false
            }

            DiscordPresencePayload.OP_HEARTBEAT_ACK -> {
                awaitingAck = false
                lastAckAtMs = SystemClock.elapsedRealtime()
                return false
            }

            DiscordPresencePayload.OP_RECONNECT -> {
                immediateRetry = true
                dropActiveSocket("gateway requested reconnect")
                return false
            }

            DiscordPresencePayload.OP_INVALID_SESSION -> {
                forgetSession()
                delay(150L)
                sendIdentify(socket)
                return false
            }

            DiscordPresencePayload.OP_DISPATCH -> {
                val t = root.optString("t", "")
                if (t == "READY") {
                    val d = root.optJSONObject("d")
                    d?.optString("session_id", "")?.takeIf { it.isNotBlank() }?.let { sessionId = it }
                    d?.optString("resume_gateway_url", "")?.takeIf { it.isNotBlank() }?.let {
                        resumeGatewayUrl = "$it/?v=9&encoding=json"
                    }
                    onSessionReady()
                    return true
                }
                if (t == "RESUMED") {
                    onSessionReady()
                    return true
                }
                return false
            }
        }
        return false
    }

    private fun onSessionReady() {
        lastAckAtMs = SystemClock.elapsedRealtime()
        sessionReady.value = true
        val presence = lastPresence ?: return
        scope.launch {
            runCatching { sendPresence(presence) }
        }
    }

    private fun sendIdentify(socket: WebSocket) {
        val identify = JSONObject().apply {
            put("op", DiscordPresencePayload.OP_IDENTIFY)
            put("d", JSONObject().apply {
                put("token", token)
                put("capabilities", 0)
                put("properties", JSONObject().apply {
                    put("\$os", DiscordSuperProperties.OS)
                    put("\$browser", DiscordSuperProperties.BROWSER)
                    put("\$device", "")
                })
                put("compress", false)
                put("intents", 0)
            })
        }
        socket.send(identify.toString())
    }

    private fun sendResume(socket: WebSocket) {
        val resume = JSONObject().apply {
            put("op", DiscordPresencePayload.OP_RESUME)
            put("d", JSONObject().apply {
                put("token", token)
                put("session_id", sessionId)
                put("seq", sequence)
            })
        }
        socket.send(resume.toString())
    }

    private fun sendHeartbeat(socket: WebSocket) {
        val hb = JSONObject().apply {
            put("op", DiscordPresencePayload.OP_HEARTBEAT)
            put("d", if (sequence == 0) JSONObject.NULL else sequence)
        }
        socket.send(hb.toString())
    }

    private fun startHeartbeatJob(socket: WebSocket, intervalMs: Long) {
        heartbeatJob?.cancel()
        awaitingAck = false
        lastAckAtMs = SystemClock.elapsedRealtime()
        heartbeatJob = scope.launch {
            while (isActive && activeSocket === socket) {
                if (awaitingAck) {
                    dropActiveSocket("heartbeat unacknowledged")
                    return@launch
                }
                awaitingAck = true
                sendHeartbeat(socket)
                delay(intervalMs)
            }
        }
    }

    private suspend fun sendPresence(payload: DiscordPresencePayload) = presenceLock.withLock {
        if (deliveredPresence == payload) return@withLock
        val sock = activeSocket ?: return@withLock
        if (sock.send(payload.toWireJson())) {
            deliveredPresence = payload
        }
    }

    private suspend fun resolveImagesIfNeeded(payload: DiscordPresencePayload): DiscordPresencePayload {
        val raw = payload.largeImage ?: return payload
        if (raw.startsWith("mp:") || !raw.startsWith("http")) return payload
        externalAssetCache[raw]?.let { cached ->
            return payload.copy(largeImage = cached)
        }
        val appId = payload.applicationId ?: DiscordConstants.APPLICATION_ID
        val resolved = fetchExternalAsset(
            httpClient = httpClient,
            applicationId = appId,
            token = token,
            imageUrl = raw,
            userAgent = userAgent,
            superPropsBase64 = superPropsBase64
        ) ?: return payload.copy(largeImage = null)
        externalAssetCache[raw] = resolved
        return payload.copy(largeImage = resolved)
    }

    private fun isStale(): Boolean {
        val interval = heartbeatIntervalMs
        if (interval <= 0L || lastAckAtMs == 0L) return false
        return (SystemClock.elapsedRealtime() - lastAckAtMs) > (interval + STALE_GRACE_MS)
    }

    private fun dropActiveSocket(reason: String) {
        val sock = activeSocket
        cleanupSessionSocket(sock)
        runCatching { sock?.close(4000, reason) }
        runCatching { sock?.cancel() }
    }

    private fun cleanupSessionSocket(socket: WebSocket?) {
        if (socket != null && activeSocket !== socket) return
        sessionReady.value = false
        deliveredPresence = null
        heartbeatJob?.cancel()
        heartbeatJob = null
        activeSocket = null
    }

    private fun forgetSession() {
        sequence = 0
        sessionId = null
        resumeGatewayUrl = null
    }

    private fun drainRetrySignal() {
        while (retrySignal.tryReceive().isSuccess) Unit
    }

    companion object {
        private const val DEFAULT_GATEWAY_URL = "wss://gateway.discord.gg/?v=9&encoding=json"
        private const val INITIAL_RECONNECT_DELAY_MS = 1_000L
        private const val MAX_RECONNECT_DELAY_MS = 60_000L
        private const val STALE_GRACE_MS = 15_000L
        private const val SESSION_WAIT_TIMEOUT_MS = 20_000L
        private val FATAL_AUTH_CODES = setOf(4004, 4010, 4011, 4012, 4013, 4014)

        suspend fun fetchUserInfo(
            context: Context,
            httpClient: OkHttpClient,
            token: String
        ): Result<DiscordUserInfo> = withContext(Dispatchers.IO) {
            runCatching {
                val ua = DiscordSuperProperties.resolveUserAgent(context)
                val sp = DiscordSuperProperties.buildBase64(ua)
                val req = Request.Builder()
                    .url("https://discord.com/api/v9/users/@me")
                    .header("Authorization", token)
                    .header("User-Agent", ua)
                    .header("X-Super-Properties", sp)
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    check(resp.isSuccessful) { "Discord rejected token (HTTP ${resp.code})" }
                    val obj = JSONObject(body)
                    val id = obj.optString("id", "").takeIf { it.isNotBlank() }
                        ?: error("Discord returned no user id")
                    val username = obj.optString("username", "").takeIf { it.isNotBlank() }
                        ?: error("Discord returned no username")
                    val displayName = obj.optString("global_name", "")
                        .takeIf { it.isNotBlank() && it != "null" }
                        ?: username
                    val avatarHash = obj.optString("avatar", "")
                        .takeIf { it.isNotBlank() && it != "null" }
                    val avatarUrl = avatarHash?.let {
                        "https://cdn.discordapp.com/avatars/$id/$it.png?size=256"
                    }
                    DiscordUserInfo(id = id, username = username, displayName = displayName, avatarUrl = avatarUrl)
                }
            }
        }

        private suspend fun fetchExternalAsset(
            httpClient: OkHttpClient,
            applicationId: String,
            token: String,
            imageUrl: String,
            userAgent: String,
            superPropsBase64: String
        ): String? = withContext(Dispatchers.IO) {
            runCatching {
                val payload = JSONObject().apply {
                    put("urls", JSONArray(listOf(imageUrl)))
                }.toString()
                val req = Request.Builder()
                    .url("https://discord.com/api/v9/applications/$applicationId/external-assets")
                    .header("Authorization", token)
                    .header("User-Agent", userAgent)
                    .header("X-Super-Properties", superPropsBase64)
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val arr = JSONArray(resp.body?.string().orEmpty())
                    val first = arr.optJSONObject(0) ?: return@use null
                    first.optString("external_asset_path", "")
                        .takeIf { it.isNotBlank() }
                        ?.let { "mp:$it" }
                }
            }.getOrNull()
        }

        fun buildDefaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
