package com.nivak.player.data.streaming

import android.content.Context
import android.net.Uri
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.File
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class TdLibAuthStep {
    IDLE,
    CONNECTING,
    WAIT_PHONE,
    WAIT_CODE,
    WAIT_PASSWORD,
    READY,
    LOGGING_OUT,
    ERROR
}

data class TdLibAuthState(
    val step: TdLibAuthStep = TdLibAuthStep.IDLE,
    val statusText: String = "Enter your API ID and API Hash from my.telegram.org to sign in.",
    val passwordHint: String = "",
    val accountLabel: String = "",
    val isError: Boolean = false
)

data class TdLibChatItem(
    val id: Long,
    val title: String,
    val isChannel: Boolean,
    val isSavedMessages: Boolean
)

/**
 * On-device TDLib MTProto client manager for NivakPlayer.
 *
 * Streams arbitrarily large FLAC / WAV / ALAC / AIFF / MP3 files (up to 2 GB / 4 GB Premium)
 * directly from the user's personal Telegram account, channels, and Saved Messages —
 * matching BitChord's Unofficial Telegram Music patch with ZERO Bot API 20 MB limit and
 * ZERO external servers.
 */
@Singleton
class TdLibManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var client: Client? = null
    private var activeApiId: Int = 0
    private var activeApiHash: String = ""
    private var myUserId: Long = 0L

    private val _authState = MutableStateFlow(TdLibAuthState())
    val authState: StateFlow<TdLibAuthState> = _authState.asStateFlow()

    private val thumbsDir: File by lazy {
        File(context.filesDir, "tdlib_thumbs").apply { mkdirs() }
    }

    private val thumbOwners = java.util.concurrent.ConcurrentHashMap<Int, Int>() // thumbFileId -> audioTdlibFileId

    private val _thumbnailUpdates = MutableSharedFlow<Pair<Int, String>>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val thumbnailUpdates: kotlinx.coroutines.flow.SharedFlow<Pair<Int, String>> = _thumbnailUpdates

    private val fileUpdates = MutableSharedFlow<TdApi.File>(
        extraBufferCapacity = 128,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    @Volatile
    private var logHandlerConfigured = false

    private fun ensureLogHandler() {
        if (logHandlerConfigured) return
        logHandlerConfigured = true
        runCatching { Client.setLogMessageHandler(1) { _, _ -> } }
    }

    @Synchronized
    fun startOrReconnect(apiIdStr: String, apiHashStr: String): Boolean {
        val err = TelegramValidation.validateApiCredentials(apiIdStr, apiHashStr)
        if (err != null) {
            _authState.value = TdLibAuthState(TdLibAuthStep.ERROR, err, isError = true)
            return false
        }
        val apiId = apiIdStr.trim().toInt()
        val apiHash = apiHashStr.trim()

        if (client != null && activeApiId == apiId && activeApiHash == apiHash &&
            _authState.value.step != TdLibAuthStep.ERROR && _authState.value.step != TdLibAuthStep.IDLE
        ) {
            return true
        }

        activeApiId = apiId
        activeApiHash = apiHash
        _authState.value = TdLibAuthState(TdLibAuthStep.CONNECTING, "Starting TDLib engine…")

        runCatching {
            ensureLogHandler()
            if (client == null) {
                client = Client.create(
                    { obj -> handleUpdate(obj) },
                    { e -> reportError(e?.localizedMessage ?: "TDLib update error") },
                    { e -> reportError(e?.localizedMessage ?: "TDLib fatal error") }
                )
            } else {
                sendTdlibParameters()
            }
        }.onFailure { t ->
            _authState.value = TdLibAuthState(
                step = TdLibAuthStep.ERROR,
                statusText = "Failed to initialize TDLib: ${t.localizedMessage ?: t.javaClass.simpleName}",
                isError = true
            )
            return false
        }
        return true
    }

    private fun handleUpdate(obj: TdApi.Object?) {
        when (obj) {
            is TdApi.UpdateAuthorizationState -> handleAuthState(obj.authorizationState)
            is TdApi.UpdateFile -> {
                val f = obj.file
                fileUpdates.tryEmit(f)
                val ownerAudioId = thumbOwners[f.id]
                if (ownerAudioId != null && f.local?.isDownloadingCompleted == true && !f.local.path.isNullOrBlank()) {
                    scope.launch {
                        val saved = copyThumbToCache(File(f.local.path), "full_$ownerAudioId.jpg")
                        if (saved != null) {
                            thumbOwners.remove(f.id)
                            _thumbnailUpdates.tryEmit(ownerAudioId to saved)
                        }
                    }
                }
            }
        }
    }

    private fun handleAuthState(state: TdApi.AuthorizationState?) {
        when (state) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> sendTdlibParameters()
            is TdApi.AuthorizationStateWaitPhoneNumber -> {
                _authState.value = TdLibAuthState(
                    step = TdLibAuthStep.WAIT_PHONE,
                    statusText = "Enter your Telegram phone number (with country code, e.g. +91…)."
                )
            }
            is TdApi.AuthorizationStateWaitCode -> {
                _authState.value = TdLibAuthState(
                    step = TdLibAuthStep.WAIT_CODE,
                    statusText = "Login code sent! Enter the OTP from your Telegram app or SMS."
                )
            }
            is TdApi.AuthorizationStateWaitPassword -> {
                _authState.value = TdLibAuthState(
                    step = TdLibAuthStep.WAIT_PASSWORD,
                    statusText = "Two-step verification enabled. Enter your Telegram cloud password.",
                    passwordHint = state.passwordHint.orEmpty()
                )
            }
            is TdApi.AuthorizationStateReady -> {
                _authState.value = TdLibAuthState(
                    step = TdLibAuthStep.READY,
                    statusText = "Connected to Telegram • Streaming up to 2 GB / 4 GB FLACs."
                )
                scope.launch { refreshAccountLabel() }
            }
            is TdApi.AuthorizationStateLoggingOut -> {
                _authState.value = TdLibAuthState(TdLibAuthStep.LOGGING_OUT, "Signing out of Telegram…")
            }
            is TdApi.AuthorizationStateClosed -> {
                client = null
                myUserId = 0L
                _authState.value = TdLibAuthState(
                    step = TdLibAuthStep.IDLE,
                    statusText = "Signed out of Telegram."
                )
            }
        }
    }

    private fun sendTdlibParameters() {
        val c = client ?: return
        if (activeApiId <= 0 || activeApiHash.isBlank()) return
        val baseDir = File(context.filesDir, "tdlib")
        val dbDir = File(baseDir, "db").apply { mkdirs() }
        val filesDir = File(baseDir, "files").apply { mkdirs() }

        val params = TdApi.SetTdlibParameters(
            /* useTestDc = */ false,
            /* databaseDirectory = */ dbDir.absolutePath,
            /* filesDirectory = */ filesDir.absolutePath,
            /* databaseEncryptionKey = */ ByteArray(0),
            /* useFileDatabase = */ true,
            /* useChatInfoDatabase = */ true,
            /* useMessageDatabase = */ true,
            /* useSecretChats = */ false,
            /* apiId = */ activeApiId,
            /* apiHash = */ activeApiHash,
            /* systemLanguageCode = */ Locale.getDefault().language.ifBlank { "en" },
            /* deviceModel = */ "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "Android" },
            /* systemVersion = */ "Android ${Build.VERSION.RELEASE ?: Build.VERSION.SDK_INT}",
            /* applicationVersion = */ "NivakPlayer 1.0"
        )
        c.send(params) { res ->
            if (res is TdApi.Error) {
                reportError("TDLib parameters rejected: ${res.message}")
            }
        }
    }

    private suspend fun refreshAccountLabel() {
        runCatching {
            val me = sendAsync<TdApi.User>(TdApi.GetMe())
            myUserId = me.id
            val handle = me.usernames?.activeUsernames?.firstOrNull()?.let { "@$it" }.orEmpty()
            val fullName = listOfNotNull(me.firstName.takeIf { it.isNotBlank() }, me.lastName.takeIf { it.isNotBlank() })
                .joinToString(" ")
            val label = when {
                fullName.isNotBlank() && handle.isNotBlank() -> "$fullName ($handle)"
                handle.isNotBlank() -> handle
                fullName.isNotBlank() -> fullName
                else -> "Telegram User"
            }
            if (_authState.value.step == TdLibAuthStep.READY) {
                _authState.value = _authState.value.copy(
                    accountLabel = label,
                    statusText = "Signed in as $label • No 20 MB limit"
                )
            }
        }
    }

    suspend fun submitPhone(phone: String): TelegramResult<Unit> {
        val clean = phone.trim()
        if (clean.isEmpty()) return TelegramResult.Error("Enter your phone number with country code.")
        return runCatching {
            sendAsync<TdApi.Ok>(TdApi.SetAuthenticationPhoneNumber(clean, null))
            TelegramResult.Success(Unit)
        }.getOrElse { TelegramResult.Error(it.localizedMessage ?: "Failed to send code") }
    }

    suspend fun submitCode(code: String): TelegramResult<Unit> {
        val clean = code.trim()
        if (clean.isEmpty()) return TelegramResult.Error("Enter the verification code.")
        return runCatching {
            sendAsync<TdApi.Ok>(TdApi.CheckAuthenticationCode(clean))
            TelegramResult.Success(Unit)
        }.getOrElse { TelegramResult.Error(it.localizedMessage ?: "Invalid verification code") }
    }

    suspend fun submitPassword(password: String): TelegramResult<Unit> {
        if (password.isEmpty()) return TelegramResult.Error("Enter your 2FA password.")
        return runCatching {
            sendAsync<TdApi.Ok>(TdApi.CheckAuthenticationPassword(password))
            TelegramResult.Success(Unit)
        }.getOrElse { TelegramResult.Error(it.localizedMessage ?: "Incorrect 2FA password") }
    }

    suspend fun logOut(): TelegramResult<Unit> = runCatching {
        if (client != null) {
            sendAsync<TdApi.Ok>(TdApi.LogOut())
        } else {
            _authState.value = TdLibAuthState(TdLibAuthStep.IDLE, "Signed out of Telegram.")
        }
        TelegramResult.Success(Unit)
    }.getOrElse {
        _authState.value = TdLibAuthState(TdLibAuthStep.IDLE, "Signed out of Telegram.")
        TelegramResult.Success(Unit)
    }

    suspend fun loadChats(limit: Int = 60): TelegramResult<List<TdLibChatItem>> = withContext(Dispatchers.IO) {
        if (_authState.value.step != TdLibAuthStep.READY) {
            return@withContext TelegramResult.Error("Sign in to Telegram first.")
        }
        runCatching {
            if (myUserId == 0L) {
                myUserId = runCatching { sendAsync<TdApi.User>(TdApi.GetMe()).id }.getOrDefault(0L)
            }
            val chatsRes = sendAsync<TdApi.Chats>(TdApi.GetChats(TdApi.ChatListMain(), limit))
            val items = mutableListOf<TdLibChatItem>()
            for (chatId in chatsRes.chatIds) {
                val chat = runCatching { sendAsync<TdApi.Chat>(TdApi.GetChat(chatId)) }.getOrNull() ?: continue
                val isSaved = myUserId != 0L && chat.id == myUserId
                val isChannel = chat.type is TdApi.ChatTypeSupergroup && (chat.type as TdApi.ChatTypeSupergroup).isChannel
                items += TdLibChatItem(
                    id = chat.id,
                    title = if (isSaved) "Saved Messages" else chat.title.ifBlank { "Chat $chatId" },
                    isChannel = isChannel,
                    isSavedMessages = isSaved
                )
            }
            val sorted = items.sortedWith(
                compareByDescending<TdLibChatItem> { it.isSavedMessages }
                    .thenByDescending { it.isChannel }
                    .thenBy { it.title.lowercase() }
            )
            TelegramResult.Success(sorted)
        }.getOrElse { TelegramResult.Error(it.localizedMessage ?: "Failed to load Telegram chats") }
    }

    suspend fun resolvePublicChat(username: String): TelegramResult<TdLibChatItem> = withContext(Dispatchers.IO) {
        val clean = username.trim().removePrefix("@").substringBefore("/")
        if (clean.isEmpty()) return@withContext TelegramResult.Error("Enter a public channel @username.")
        runCatching {
            val chat = sendAsync<TdApi.Chat>(TdApi.SearchPublicChat(clean))
            val isChannel = chat.type is TdApi.ChatTypeSupergroup && (chat.type as TdApi.ChatTypeSupergroup).isChannel
            TelegramResult.Success(
                TdLibChatItem(
                    id = chat.id,
                    title = chat.title.ifBlank { "@$clean" },
                    isChannel = isChannel,
                    isSavedMessages = false
                )
            )
        }.getOrElse { TelegramResult.Error(it.localizedMessage ?: "Channel @$clean not found") }
    }

    suspend fun scanChatAudio(
        chatId: Long,
        chatTitle: String,
        preferLossless: Boolean,
        detectFakeLossless: Boolean,
        limit: Int = 100
    ): TelegramResult<List<TelegramAudioTrack>> = withContext(Dispatchers.IO) {
        if (_authState.value.step != TdLibAuthStep.READY) {
            return@withContext TelegramResult.Error("Sign in to Telegram first.")
        }
        runCatching {
            val seenFileIds = LinkedHashSet<Int>()
            val tracks = mutableListOf<TelegramAudioTrack>()

            suspend fun runFilter(filter: TdApi.SearchMessagesFilter) {
                var fromMsgId = 0L
                var fetched = 0
                while (fetched < limit) {
                    val pageLimit = (limit - fetched).coerceIn(1, 50)
                    val found = sendAsync<TdApi.FoundChatMessages>(
                        TdApi.SearchChatMessages(chatId, null, "", null, fromMsgId, 0, pageLimit, filter)
                    )
                    val msgs = found.messages
                    if (msgs.isNullOrEmpty()) break
                    for (m in msgs) {
                        val track = extractTrackFromMessage(m, chatTitle, detectFakeLossless) ?: continue
                        val fid = track.tdlibFileId ?: continue
                        if (seenFileIds.add(fid)) {
                            tracks += track
                        }
                    }
                    fetched += msgs.size
                    val next = found.nextFromMessageId
                    if (next == 0L || next == fromMsgId) break
                    fromMsgId = next
                }
            }

            runFilter(TdApi.SearchMessagesFilterAudio())
            runFilter(TdApi.SearchMessagesFilterDocument())

            val sorted = if (preferLossless) {
                tracks.sortedWith(
                    compareByDescending<TelegramAudioTrack> { it.isLossless && !it.suspiciousUpsample }
                        .thenByDescending { it.isLossless }
                        .thenByDescending { it.estimatedBitrateKbps }
                )
            } else tracks

            TelegramResult.Success(sorted)
        }.getOrElse { TelegramResult.Error(it.localizedMessage ?: "Failed to scan audio in $chatTitle") }
    }

    private fun extractTrackFromMessage(
        msg: TdApi.Message,
        chatTitle: String,
        detectFakeLossless: Boolean
    ): TelegramAudioTrack? {
        return when (val content = msg.content) {
            is TdApi.MessageAudio -> {
                val a = content.audio ?: return null
                val f = a.audio ?: return null
                val fileName = a.fileName.orEmpty().ifBlank { "${a.title.ifBlank { "audio" }}.flac" }
                val mime = a.mimeType.orEmpty()
                val size = if (f.size > 0) f.size else f.expectedSize
                val isLossless = TelegramValidation.isLosslessFormat(fileName, mime)
                val bitrate = if (a.duration > 0 && size > 0) ((size * 8L) / a.duration / 1000L).toInt() else 0
                val suspicious = detectFakeLossless && isLossless && bitrate in 1..380
                val thumbUri = resolveTrackThumbnail(
                    audioFileId = f.id,
                    mini = a.albumCoverMinithumbnail,
                    thumb = a.albumCoverThumbnail
                )
                TelegramAudioTrack(
                    fileId = f.remote?.uniqueId?.ifBlank { f.id.toString() } ?: f.id.toString(),
                    messageId = msg.id,
                    title = a.title.orEmpty().ifBlank { fileName.substringBeforeLast('.').ifBlank { "Telegram Audio" } },
                    artist = a.performer.orEmpty().ifBlank { chatTitle },
                    fileName = fileName,
                    mimeType = mime,
                    durationSec = a.duration.coerceAtLeast(0),
                    fileSizeBytes = size.coerceAtLeast(0L),
                    channelLabel = chatTitle,
                    codec = TelegramValidation.resolveCodecLabel(fileName, mime, isLossless),
                    estimatedBitrateKbps = bitrate,
                    isLossless = isLossless,
                    suspiciousUpsample = suspicious,
                    tdlibFileId = f.id,
                    thumbnailUri = thumbUri
                )
            }
            is TdApi.MessageDocument -> {
                val d = content.document ?: return null
                val f = d.document ?: return null
                val fileName = d.fileName.orEmpty()
                val mime = d.mimeType.orEmpty()
                if (!TelegramValidation.isSupportedAudio(fileName, mime, isAudioMessage = false)) return null
                val size = if (f.size > 0) f.size else f.expectedSize
                val isLossless = TelegramValidation.isLosslessFormat(fileName, mime)
                val thumbUri = resolveTrackThumbnail(
                    audioFileId = f.id,
                    mini = d.minithumbnail,
                    thumb = d.thumbnail
                )
                TelegramAudioTrack(
                    fileId = f.remote?.uniqueId?.ifBlank { f.id.toString() } ?: f.id.toString(),
                    messageId = msg.id,
                    title = fileName.substringBeforeLast('.').ifBlank { "Telegram Audio" },
                    artist = chatTitle,
                    fileName = fileName,
                    mimeType = mime,
                    durationSec = 0,
                    fileSizeBytes = size.coerceAtLeast(0L),
                    channelLabel = chatTitle,
                    codec = TelegramValidation.resolveCodecLabel(fileName, mime, isLossless),
                    estimatedBitrateKbps = 0,
                    isLossless = isLossless,
                    suspiciousUpsample = false,
                    tdlibFileId = f.id,
                    thumbnailUri = thumbUri
                )
            }
            else -> null
        }
    }

    /**
     * Requests TDLib to download a chunk starting at [offset] with max streaming priority (32)
     * and waits until at least [minBytes] are readable from [TdApi.LocalFile.path] (or EOF).
     */
    suspend fun ensureBytesAvailable(
        fileId: Int,
        offset: Long,
        minBytes: Long,
        chunkLimit: Long = 2L * 1024L * 1024L,
        timeoutMs: Long = 25_000L
    ): TdApi.File? = withContext(Dispatchers.IO) {
        if (fileId <= 0 || client == null) return@withContext null

        val current = runCatching { sendAsync<TdApi.File>(TdApi.GetFile(fileId)) }.getOrNull() ?: return@withContext null
        if (hasReadableBytes(current, offset, minBytes)) {
            // Prefetch ahead gently in background
            if (!current.local.isDownloadingCompleted) {
                client?.send(TdApi.DownloadFile(fileId, 16, offset, chunkLimit, false), null)
            }
            return@withContext current
        }

        // Kick off high-priority range download right at the requested offset (enables fast seek!)
        client?.send(TdApi.DownloadFile(fileId, 32, offset.coerceAtLeast(0L), chunkLimit, false), null)

        val result = withTimeoutOrNull(timeoutMs) {
            fileUpdates
                .filter { it.id == fileId && hasReadableBytes(it, offset, minBytes) }
                .first()
        }
        result ?: runCatching { sendAsync<TdApi.File>(TdApi.GetFile(fileId)) }.getOrNull()
    }

    private fun hasReadableBytes(file: TdApi.File, offset: Long, minBytes: Long): Boolean {
        val local = file.local ?: return false
        if (local.path.isNullOrBlank()) return false
        if (local.isDownloadingCompleted) return true
        val start = local.downloadOffset
        val end = start + local.downloadedPrefixSize
        val total = if (file.size > 0) file.size else file.expectedSize
        val neededEnd = if (total > 0) minOf(offset + minBytes, total) else offset + minBytes
        return offset >= start && end >= neededEnd
    }

    private suspend fun <T : TdApi.Object> sendAsync(function: TdApi.Function<T>): T {
        val c = client ?: throw IllegalStateException("TDLib client is not initialized.")
        return suspendCancellableCoroutine { cont ->
            c.send(function) { obj ->
                if (!cont.isActive) return@send
                when (obj) {
                    is TdApi.Error -> cont.resumeWithException(IllegalStateException(obj.message ?: "TDLib error ${obj.code}"))
                    else -> {
                        @Suppress("UNCHECKED_CAST")
                        cont.resume(obj as T)
                    }
                }
            }
        }
    }

    private fun reportError(message: String) {
        val prev = _authState.value
        if (prev.step == TdLibAuthStep.READY) return
        _authState.value = prev.copy(
            step = if (prev.step == TdLibAuthStep.CONNECTING) TdLibAuthStep.ERROR else prev.step,
            statusText = message,
            isError = true
        )
    }

    private fun resolveTrackThumbnail(
        audioFileId: Int,
        mini: TdApi.Minithumbnail?,
        thumb: TdApi.Thumbnail?
    ): String? {
        val fullCached = File(thumbsDir, "full_$audioFileId.jpg")
        if (fullCached.exists() && fullCached.length() > 0L) {
            return Uri.fromFile(fullCached).toString()
        }
        val thumbFile = thumb?.file
        if (thumbFile != null) {
            val localPath = thumbFile.local?.path
            if (thumbFile.local?.isDownloadingCompleted == true && !localPath.isNullOrBlank()) {
                copyThumbToCache(File(localPath), "full_$audioFileId.jpg")?.let { return it }
            } else {
                thumbOwners[thumbFile.id] = audioFileId
                client?.send(TdApi.DownloadFile(thumbFile.id, 20, 0L, 0L, false), null)
            }
        }
        val miniBytes = mini?.data
        if (miniBytes != null && miniBytes.isNotEmpty()) {
            val miniFile = File(thumbsDir, "mini_$audioFileId.jpg")
            runCatching {
                if (!miniFile.exists() || miniFile.length() == 0L) {
                    miniFile.writeBytes(miniBytes)
                }
                return Uri.fromFile(miniFile).toString()
            }
        }
        return null
    }

    private fun copyThumbToCache(source: File, targetName: String): String? {
        if (!source.exists() || source.length() <= 0L) return null
        return runCatching {
            val dest = File(thumbsDir, targetName)
            source.copyTo(dest, overwrite = true)
            if (dest.length() > 0L) Uri.fromFile(dest).toString() else null
        }.getOrNull()
    }

    fun clearLocalCache() {
        runCatching {
            File(context.filesDir, "tdlib/files").deleteRecursively()
            thumbsDir.deleteRecursively()
            thumbsDir.mkdirs()
        }
    }

    // Re-export CancellationException safety helper if needed
    private fun Throwable.rethrowIfCancel() {
        if (this is CancellationException) throw this
    }
}
