package com.nivak.player.data.listentogether

import android.content.Context
import androidx.media3.common.Player
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.MutableData
import com.google.firebase.database.ServerValue
import com.google.firebase.database.Transaction
import com.google.firebase.database.ValueEventListener
import com.nivak.player.data.preferences.SettingsDataStore
import com.nivak.player.data.social.RoomInvitePolicy
import com.nivak.player.data.social.RoomInviteRecord
import com.nivak.player.data.social.SocialManager
import com.nivak.player.data.social.SocialUserProfile
import com.nivak.player.data.sources.SourceManager
import com.nivak.player.data.ytmusic.OnlineSearchFilter
import com.nivak.player.data.ytmusic.YtMusicClient
import com.nivak.player.data.ytmusic.YtMusicItemKind
import com.nivak.player.domain.model.Song
import com.nivak.player.player.PlaybackController
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.math.abs

@Singleton
class ListenTogetherManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playbackController: PlaybackController,
    private val ytMusicClient: YtMusicClient,
    private val settingsDataStore: SettingsDataStore,
    private val socialManager: SocialManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(
        ListenTogetherUiState(firebaseConfigured = isFirebaseAvailable())
    )
    val uiState: StateFlow<ListenTogetherUiState> = _uiState.asStateFlow()

    private var db: FirebaseDatabase? = null
    private var auth: FirebaseAuth? = null

    private var offsetListener: ValueEventListener? = null
    private var connectedListener: ValueEventListener? = null
    private var roomListener: ValueEventListener? = null
    private var joinRequestListener: ValueEventListener? = null
    private var activeRoomRef: DatabaseReference? = null
    private var activeJoinReqRef: DatabaseReference? = null

    private var syncTickerJob: Job? = null
    private var cooldownTickerJob: Job? = null
    private var localCreateTimestamps: List<Long> = emptyList()
    private var localCooldownUntilMs: Long = 0L
    private var waitingSinceLocalMs: Long = 0L
    private var waitingGeneration: Long = -1L
    private var guestLoadingJob: Job? = null
    private var lastLoadedSyncGen: Long = -1L
    private var lastLoadedTrackKey: String = ""
    private var lastLoadedSongId: String = ""
    private var lastCountdownStartedGen: Long = -1L
    private var hostOfflineDetectedAtLocalMs: Long = 0L
    private var observedHostUidOffline: String = ""
    private var currentlyAdjustingSpeed: Boolean = false
    private var lastPreloadedVideoId: String = ""
    private var localPrefetchCache = mutableMapOf<String, String>() // title|artist -> videoId
    private var pendingHostPlayTrackKey: String = ""
    private var chatSendTimestampsMs: List<Long> = emptyList()
    private var chatTimedOutUntilMs: Long = 0L
    private val knownMessageIds = mutableSetOf<String>()
    private var initialMessagesSeeded: Boolean = false
    private var isRoomScreenVisible: Boolean = false

    init {
        playbackController.onGuestLocalTogglePause = { toggleGuestLocalPause() }
        observeSettings()
        observeHostPlaybackEvents()
        observePlayerReadiness()
        initFirebaseListenersIfReady()
        startCooldownTicker()
    }

    private fun isFirebaseAvailable(): Boolean = runCatching {
        FirebaseApp.getApps(context).isNotEmpty()
    }.getOrDefault(false)

    private fun initFirebaseListenersIfReady(): Boolean {
        val available = isFirebaseAvailable()
        if (!available) {
            _uiState.update {
                it.copy(
                    firebaseConfigured = false,
                    connectionState = if (it.connectionState == ListenTogetherConnectionState.IDLE) {
                        ListenTogetherConnectionState.NEEDS_FIREBASE_SETUP
                    } else it.connectionState
                )
            }
            return false
        }
        if (db == null) {
            db = FirebaseDatabase.getInstance()
            auth = FirebaseAuth.getInstance()
            attachServerOffsetAndConnected()
        }
        _uiState.update {
            it.copy(
                firebaseConfigured = true,
                connectionState = if (it.connectionState == ListenTogetherConnectionState.NEEDS_FIREBASE_SETUP) {
                    ListenTogetherConnectionState.IDLE
                } else it.connectionState
            )
        }
        return true
    }

    private fun attachServerOffsetAndConnected() {
        val database = db ?: return
        offsetListener?.let { database.getReference(".info/serverTimeOffset").removeEventListener(it) }
        val newOffsetListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val offset = (snapshot.value as? Number)?.toLong() ?: 0L
                _uiState.update { it.copy(serverTimeOffsetMs = offset) }
            }

            override fun onCancelled(error: DatabaseError) = Unit
        }
        offsetListener = newOffsetListener
        database.getReference(".info/serverTimeOffset").addValueEventListener(newOffsetListener)

        connectedListener?.let { database.getReference(".info/connected").removeEventListener(it) }
        val newConnListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val connected = snapshot.getValue(Boolean::class.java) == true
                val st = _uiState.value
                if (connected && st.isInRoom && st.selfUid.isNotBlank()) {
                    registerPresenceAndDisconnectHandlers(st.roomCode, st.selfUid)
                }
            }

            override fun onCancelled(error: DatabaseError) = Unit
        }
        connectedListener = newConnListener
        database.getReference(".info/connected").addValueEventListener(newConnListener)
    }

    private fun observeSettings() {
        scope.launch {
            settingsDataStore.settings.collectLatest { s ->
                val defaultName = s.listenTogetherDisplayName.ifBlank { s.userName.trim() }.ifBlank { "Listener" }
                localCreateTimestamps = s.listenTogetherCreateTimestamps
                localCooldownUntilMs = s.listenTogetherCooldownUntilMs
                val cd = RoomCreateCooldown.evaluate(localCreateTimestamps, localCooldownUntilMs, serverNowMs())
                _uiState.update { state ->
                    state.copy(
                        selfName = state.selfName.ifBlank { defaultName },
                        selfAvatar = state.selfAvatar.ifBlank { s.listenTogetherAvatar },
                        bluetoothOffsetMs = s.listenTogetherBluetoothOffsetMs,
                        savedLastRoomCode = s.listenTogetherLastRoomCode,
                        cooldownRemainingMs = cd.remainingCooldownMs,
                        cooldownUntilMs = cd.cooldownUntilMs,
                        remainingRoomCreates = cd.remainingRoomsInWindow
                    )
                }
            }
        }
    }

    private fun startCooldownTicker() {
        cooldownTickerJob?.cancel()
        cooldownTickerJob = scope.launch {
            while (isActive) {
                val cd = RoomCreateCooldown.evaluate(localCreateTimestamps, localCooldownUntilMs, serverNowMs())
                val chatSpam = ChatAntiSpam.evaluate(chatSendTimestampsMs, chatTimedOutUntilMs, System.currentTimeMillis())
                if (!chatSpam.isTimedOut) {
                    chatTimedOutUntilMs = 0L
                }
                _uiState.update {
                    it.copy(
                        cooldownRemainingMs = cd.remainingCooldownMs,
                        cooldownUntilMs = cd.cooldownUntilMs,
                        remainingRoomCreates = cd.remainingRoomsInWindow,
                        chatCooldownRemainingMs = chatSpam.remainingTimeoutMs
                    )
                }
                delay(if (cd.isLocked || chatSpam.isTimedOut) 500L else 5000L)
            }
        }
    }

    private fun observeHostPlaybackEvents() {
        scope.launch {
            playbackController.hostPlaybackEvents.collect { event ->
                val st = _uiState.value
                if (!st.isInRoom || st.role != ListenTogetherRole.HOST) return@collect
                when (event) {
                    is PlaybackController.RoomHostPlaybackEvent.TrackChanged -> {
                        val hasOtherOnlineGuests = st.members.any { it.isOnline && it.uid != st.selfUid }
                        publishHostTrackChange(
                            song = event.song,
                            initialVideoId = event.videoId,
                            queuePairs = event.queue,
                            forcePausedSyncStart = st.meta.syncStartEnabled && hasOtherOnlineGuests
                        )
                    }
                    is PlaybackController.RoomHostPlaybackEvent.PlayPauseChanged -> {
                        if (st.playback.syncState == SyncStartState.WAITING_FOR_BUFFER ||
                            st.playback.syncState == SyncStartState.COUNTDOWN
                        ) {
                            return@collect
                        }
                        publishHostPlayPause(event.isPlaying, event.positionMs)
                    }
                    is PlaybackController.RoomHostPlaybackEvent.SeekChanged -> {
                        if (st.playback.syncState == SyncStartState.WAITING_FOR_BUFFER ||
                            st.playback.syncState == SyncStartState.COUNTDOWN
                        ) {
                            return@collect
                        }
                        publishHostSeek(event.positionMs, event.isPlaying)
                    }
                    PlaybackController.RoomHostPlaybackEvent.QueueChanged -> {
                        publishHostQueueFromController()
                    }
                }
            }
        }
    }

    private fun observePlayerReadiness() {
        scope.launch {
            combine(
                playbackController.exoPlaybackState,
                _uiState
            ) { exoState, st -> exoState to st }
                .collectLatest { (exoState, st) ->
                    if (!st.isInRoom || st.selfUid.isBlank()) return@collectLatest
                    val gen = st.playback.syncGeneration
                    val expectedTrackKey = st.playback.track?.trackKey.orEmpty()
                    val selfMember = st.members.firstOrNull { it.uid == st.selfUid }
                    if (st.playback.syncState == SyncStartState.WAITING_FOR_BUFFER &&
                        gen > 0L &&
                        exoState == Player.STATE_READY &&
                        lastLoadedTrackKey == expectedTrackKey &&
                        !st.isPausedLocally &&
                        (selfMember == null || selfMember.readyGen < gen)
                    ) {
                        updateSelfMemberStatus(
                            roomCode = st.roomCode,
                            uid = st.selfUid,
                            status = RoomMemberStatus.READY,
                            readyGen = gen
                        )
                    }
                }
        }
    }

    private fun serverNowMs(): Long = System.currentTimeMillis() + _uiState.value.serverTimeOffsetMs

    private suspend fun ensureAnonymousUid(): Result<String> {
        if (!initFirebaseListenersIfReady()) {
            return Result.failure(IllegalStateException("Add google-services.json and enable Firebase Realtime Database + Anonymous Auth."))
        }
        val firebaseAuth = auth ?: return Result.failure(IllegalStateException("Firebase Auth unavailable"))
        val existing = firebaseAuth.currentUser?.uid
        if (!existing.isNullOrBlank()) return Result.success(existing)
        return runCatching {
            val res = firebaseAuth.signInAnonymously().await()
            res.user?.uid ?: error("Anonymous sign-in returned no UID")
        }
    }

    // ── Room Lifecycle (Create / Join / Reconnect / Leave) ─────────────────────

    fun setProfile(displayName: String, avatar: String) {
        val cleanName = displayName.trim().take(28).ifBlank { "Listener" }
        _uiState.update { it.copy(selfName = cleanName, selfAvatar = avatar) }
        scope.launch {
            settingsDataStore.setListenTogetherProfile(cleanName, avatar)
            val st = _uiState.value
            if (st.isInRoom && st.selfUid.isNotBlank()) {
                activeRoomRef?.child("members")?.child(st.selfUid)?.updateChildren(
                    mapOf("name" to cleanName, "avatar" to avatar)
                )
            }
        }
    }

    fun createRoom(
        displayNameOverride: String? = null,
        avatarOverride: String? = null,
        roomNameOverride: String? = null
    ) {
        val cleanName = displayNameOverride?.trim()?.takeIf { it.isNotBlank() }
            ?: _uiState.value.selfName.ifBlank { "Host" }
        val cleanRoomName = roomNameOverride?.trim()?.take(36)?.takeIf { it.isNotBlank() }
            ?: "$cleanName's Room"
        val chosenAvatar = avatarOverride ?: _uiState.value.selfAvatar
        _uiState.update {
            it.copy(
                selfName = cleanName,
                selfAvatar = chosenAvatar,
                isBusy = true,
                errorMessage = null,
                connectionState = ListenTogetherConnectionState.CONNECTING
            )
        }
        scope.launch {
            settingsDataStore.setListenTogetherProfile(cleanName, chosenAvatar)
            val uidResult = ensureAnonymousUid()
            val uid = uidResult.getOrElse { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        firebaseConfigured = isFirebaseAvailable(),
                        connectionState = if (!isFirebaseAvailable()) {
                            ListenTogetherConnectionState.NEEDS_FIREBASE_SETUP
                        } else {
                            ListenTogetherConnectionState.ERROR
                        },
                        errorMessage = err.message ?: "Failed to authenticate with Firebase"
                    )
                }
                return@launch
            }
            val database = db ?: return@launch

            // Merge server-persisted UID cooldown state so clearing app data within same session cannot bypass
            val remoteCdSnap = runCatching {
                database.getReference("roomCreateLimits").child(uid).get().await()
            }.getOrNull()
            val remoteTimestamps = remoteCdSnap?.child("timestamps")?.children
                ?.mapNotNull { (it.value as? Number)?.toLong() }
                .orEmpty()
            val remoteCooldownUntil = (remoteCdSnap?.child("cooldownUntilMs")?.value as? Number)?.toLong() ?: 0L
            val mergedTimestamps = (localCreateTimestamps + remoteTimestamps).distinct().sorted()
            val mergedCooldownUntil = maxOf(localCooldownUntilMs, remoteCooldownUntil)
            val nowMs = serverNowMs()
            val cdStatus = RoomCreateCooldown.evaluate(mergedTimestamps, mergedCooldownUntil, nowMs)
            if (cdStatus.isLocked) {
                localCreateTimestamps = cdStatus.recentTimestampsMs
                localCooldownUntilMs = cdStatus.cooldownUntilMs
                settingsDataStore.setListenTogetherCooldownState(localCreateTimestamps, localCooldownUntilMs)
                val mins = (cdStatus.remainingCooldownMs / 60_000L).coerceAtLeast(0L)
                val secs = ((cdStatus.remainingCooldownMs % 60_000L) / 1000L).coerceAtLeast(0L)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        connectionState = ListenTogetherConnectionState.IDLE,
                        cooldownRemainingMs = cdStatus.remainingCooldownMs,
                        cooldownUntilMs = cdStatus.cooldownUntilMs,
                        remainingRoomCreates = 0,
                        errorMessage = "Room limit reached (5 rooms/hour). Wait ${mins}m ${secs}s before creating another."
                    )
                }
                return@launch
            }

            val currentPlaybackUi = playbackController.uiState.value
            val currentSong = currentPlaybackUi.currentSong
            val initialTrack = currentSong?.let {
                val vid = resolveOrSearchVideoId(it, playbackController.resolveVideoIdForRoom(it))
                buildListenTrack(it, vid, uid, cleanName)
            }
            val initialQueue = currentPlaybackUi.queue
                .drop((currentPlaybackUi.currentIndex + 1).coerceAtLeast(0))
                .take(30)
                .map { s ->
                    buildListenTrack(s, playbackController.resolveVideoIdForRoom(s), uid, cleanName)
                }

            var createdCode: String? = null
            repeat(8) {
                val candidate = RoomCodeGenerator.generateCode()
                val roomRef = database.getReference("rooms").child(candidate)
                val initialMap = buildMap<String, Any?> {
                    put(
                        "meta",
                        mapOf(
                            "roomName" to cleanRoomName,
                            "hostUid" to uid,
                            "hostName" to cleanName,
                            "requireApproval" to true,
                            "syncStartEnabled" to true,
                            "createdAt" to ServerValue.TIMESTAMP,
                            "hostLastSeenMs" to ServerValue.TIMESTAMP
                        )
                    )
                    put(
                        "members",
                        mapOf(
                            uid to mapOf(
                                "uid" to uid,
                                "friendId" to socialManager.uiState.value.selfFriendId,
                                "name" to cleanName,
                                "avatar" to chosenAvatar,
                                "joinedAt" to ServerValue.TIMESTAMP,
                                "lastSeenMs" to ServerValue.TIMESTAMP,
                                "status" to RoomMemberStatus.READY.name,
                                "readyGen" to 1L,
                                "isOnline" to true
                            )
                        )
                    )
                    if (initialTrack != null) {
                        val posMs = playbackController.getLocalPositionMs()
                        val playing = playbackController.getLocalPlayWhenReady()
                        put(
                            "playback",
                            mapOf(
                                "track" to initialTrack.toMap(),
                                "isPlaying" to playing,
                                "positionMs" to posMs,
                                "anchorServerTimeMs" to ServerValue.TIMESTAMP,
                                "syncState" to if (playing) SyncStartState.LIVE.name else SyncStartState.IDLE.name,
                                "syncStartAtServerMs" to 0L,
                                "syncGeneration" to 1L
                            )
                        )
                    } else {
                        put(
                            "playback",
                            mapOf(
                                "isPlaying" to false,
                                "positionMs" to 0L,
                                "anchorServerTimeMs" to ServerValue.TIMESTAMP,
                                "syncState" to SyncStartState.IDLE.name,
                                "syncStartAtServerMs" to 0L,
                                "syncGeneration" to 1L
                            )
                        )
                    }
                    if (initialQueue.isNotEmpty()) {
                        put("queue", initialQueue.map { it.toMap() })
                        put("nextPreload", initialQueue.first().toMap())
                    }
                }
                val claimed = claimNewRoomTransaction(roomRef, initialMap)
                if (claimed) {
                    createdCode = candidate
                    return@repeat
                }
            }

            val code = createdCode
            if (code == null) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        connectionState = ListenTogetherConnectionState.ERROR,
                        errorMessage = "Could not allocate a unique room code. Please try again."
                    )
                }
                return@launch
            }

            val (nextTimestamps, nextCooldownUntil) = RoomCreateCooldown.recordCreation(
                timestampsMs = mergedTimestamps,
                cooldownUntilMs = mergedCooldownUntil,
                nowMs = nowMs
            )
            localCreateTimestamps = nextTimestamps
            localCooldownUntilMs = nextCooldownUntil
            settingsDataStore.setListenTogetherCooldownState(nextTimestamps, nextCooldownUntil)
            runCatching {
                database.getReference("roomCreateLimits").child(uid).setValue(
                    mapOf(
                        "timestamps" to nextTimestamps,
                        "cooldownUntilMs" to nextCooldownUntil
                    )
                )
            }
            val afterCreate = RoomCreateCooldown.evaluate(nextTimestamps, nextCooldownUntil, nowMs)
            _uiState.update {
                it.copy(
                    cooldownRemainingMs = afterCreate.remainingCooldownMs,
                    cooldownUntilMs = afterCreate.cooldownUntilMs,
                    remainingRoomCreates = afterCreate.remainingRoomsInWindow
                )
            }

            enterConnectedRoom(code = code, uid = uid, name = cleanName, avatar = chosenAvatar, isHost = true, syncStartEnabled = true)
        }
    }

    fun joinRoom(rawCode: String, displayNameOverride: String? = null, avatarOverride: String? = null) {
        val code = RoomCodeGenerator.normalizeInput(rawCode)
        if (!RoomCodeGenerator.isValidCode(code)) {
            _uiState.update {
                it.copy(
                    errorMessage = "Enter a valid 6-character room code (no 0/O or 1/I)."
                )
            }
            return
        }
        val cleanName = displayNameOverride?.trim()?.takeIf { it.isNotBlank() }
            ?: _uiState.value.selfName.ifBlank { "Listener" }
        val chosenAvatar = avatarOverride ?: _uiState.value.selfAvatar

        _uiState.update {
            it.copy(
                selfName = cleanName,
                selfAvatar = chosenAvatar,
                roomCode = code,
                isBusy = true,
                errorMessage = null,
                connectionState = ListenTogetherConnectionState.CONNECTING
            )
        }

        scope.launch {
            settingsDataStore.setListenTogetherProfile(cleanName, chosenAvatar)
            val uid = ensureAnonymousUid().getOrElse { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        firebaseConfigured = isFirebaseAvailable(),
                        connectionState = if (!isFirebaseAvailable()) {
                            ListenTogetherConnectionState.NEEDS_FIREBASE_SETUP
                        } else {
                            ListenTogetherConnectionState.ERROR
                        },
                        errorMessage = err.message ?: "Failed to authenticate with Firebase"
                    )
                }
                return@launch
            }
            val database = db ?: return@launch
            val roomRef = database.getReference("rooms").child(code)

            // Explicitly check ban node first so banned users always get a clear banned message
            val isBannedPrecheck = runCatching {
                roomRef.child("blocked").child(uid).get().await().exists()
            }.getOrDefault(false)
            if (isBannedPrecheck) {
                settingsDataStore.setListenTogetherLastRoomCode("")
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        connectionState = ListenTogetherConnectionState.KICKED_OR_BLOCKED,
                        errorMessage = "You are banned from this room."
                    )
                }
                return@launch
            }

            val snapshot = runCatching { roomRef.get().await() }.getOrElse { err ->
                val msg = if (err.message?.contains("permission", ignoreCase = true) == true) {
                    "You are banned from this room."
                } else {
                    err.message ?: "Could not reach room $code"
                }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        connectionState = if (msg.contains("banned", ignoreCase = true)) {
                            ListenTogetherConnectionState.KICKED_OR_BLOCKED
                        } else ListenTogetherConnectionState.ERROR,
                        errorMessage = msg
                    )
                }
                return@launch
            }

            if (!snapshot.exists() || !snapshot.child("meta").exists()) {
                settingsDataStore.setListenTogetherLastRoomCode("")
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        connectionState = ListenTogetherConnectionState.ERROR,
                        errorMessage = "Room $code does not exist or has closed."
                    )
                }
                return@launch
            }

            if (snapshot.child("blocked").child(uid).exists()) {
                settingsDataStore.setListenTogetherLastRoomCode("")
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        connectionState = ListenTogetherConnectionState.KICKED_OR_BLOCKED,
                        errorMessage = "You are banned from this room."
                    )
                }
                return@launch
            }

            val meta = parseMeta(code, snapshot.child("meta"))
            val alreadyMember = snapshot.child("members").child(uid).exists()
            val alreadyApproved = snapshot.child("joinRequests").child(uid).child("status")
                .getValue(String::class.java) == JoinRequestStatus.APPROVED.name
            val isInvited = snapshot.child("invitedUids").child(uid).exists()

            if (meta.hostUid == uid || !meta.requireApproval || alreadyMember || alreadyApproved || isInvited) {
                // Keep invitedUids/{uid} intact while the guest stays in the room so ongoing
                // members/{uid} status/readyGen/heartbeat updates continue passing RTDB rules.
                writeSelfMemberJoin(roomRef, uid, cleanName, chosenAvatar)
                enterConnectedRoom(
                    code = code,
                    uid = uid,
                    name = cleanName,
                    avatar = chosenAvatar,
                    isHost = meta.hostUid == uid,
                    syncStartEnabled = meta.syncStartEnabled,
                    roomName = meta.roomName
                )
            } else {
                // Submit pending approval request and listen until host approves or rejects
                val reqRef = roomRef.child("joinRequests").child(uid)
                reqRef.setValue(
                    mapOf(
                        "uid" to uid,
                        "name" to cleanName,
                        "avatar" to chosenAvatar,
                        "requestedAt" to ServerValue.TIMESTAMP,
                        "status" to JoinRequestStatus.PENDING.name
                    )
                ).await()
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        selfUid = uid,
                        roomCode = code,
                        meta = meta,
                        connectionState = ListenTogetherConnectionState.WAITING_APPROVAL
                    )
                }
                observePendingApproval(roomRef, reqRef, code, uid, cleanName, chosenAvatar)
            }
        }
    }

    fun tryReconnectSavedRoom() {
        val code = _uiState.value.savedLastRoomCode
        if (code.isBlank() || _uiState.value.isInRoom) return
        joinRoom(code, _uiState.value.selfName)
    }

    fun cancelWaitingApproval() {
        val uid = _uiState.value.selfUid
        val code = _uiState.value.roomCode
        joinRequestListener?.let { l -> activeJoinReqRef?.removeEventListener(l) }
        joinRequestListener = null
        activeJoinReqRef = null
        if (uid.isNotBlank() && code.isNotBlank()) {
            runCatching {
                db?.getReference("rooms")?.child(code)?.child("joinRequests")?.child(uid)?.removeValue()
            }
        }
        _uiState.update {
            it.copy(
                connectionState = ListenTogetherConnectionState.IDLE,
                roomCode = "",
                isBusy = false
            )
        }
    }

    fun leaveRoom() {
        val st = _uiState.value
        val code = st.roomCode
        val uid = st.selfUid
        detachRoomListeners()
        playbackController.interceptHostTrackForSyncStart = false
        playbackController.isGuestInListenTogetherRoom = false
        playbackController.setRoomPlaybackSpeed(1.0f)
        socialManager.updateSelfActiveRoom("", "")

        scope.launch {
            settingsDataStore.setListenTogetherLastRoomCode("")
            if (code.isNotBlank() && uid.isNotBlank()) {
                val roomRef = db?.getReference("rooms")?.child(code)
                if (roomRef != null) {
                    val snap = runCatching { roomRef.get().await() }.getOrNull()
                    val members = snap?.child("members")?.children?.mapNotNull { parseMember(it) }.orEmpty()
                    val othersOnline = members.filter { it.isOnline && it.uid != uid }
                    if (othersOnline.isEmpty()) {
                        runCatching { roomRef.removeValue().await() }
                    } else {
                        if (st.role == ListenTogetherRole.HOST) {
                            val nextHostUid = ListenTogetherSyncCalculator.selectNextHostUid(members, uid)
                            if (nextHostUid != null) {
                                val nextName = members.firstOrNull { it.uid == nextHostUid }?.name ?: "Host"
                                runCatching {
                                    roomRef.child("meta").updateChildren(
                                        mapOf(
                                            "hostUid" to nextHostUid,
                                            "hostName" to nextName,
                                            "hostLastSeenMs" to ServerValue.TIMESTAMP
                                        )
                                    ).await()
                                }
                            }
                        }
                        runCatching { roomRef.child("members").child(uid).removeValue().await() }
                        runCatching { roomRef.child("invitedUids").child(uid).removeValue().await() }
                    }
                }
            }
            resetRoomUiState()
        }
    }

    private fun resetRoomUiState(
        targetState: ListenTogetherConnectionState = ListenTogetherConnectionState.IDLE,
        error: String? = null
    ) {
        waitingSinceLocalMs = 0L
        waitingGeneration = -1L
        guestLoadingJob?.cancel()
        guestLoadingJob = null
        lastLoadedSyncGen = -1L
        lastLoadedTrackKey = ""
        lastLoadedSongId = ""
        lastCountdownStartedGen = -1L
        knownMessageIds.clear()
        initialMessagesSeeded = false
        hostOfflineDetectedAtLocalMs = 0L
        observedHostUidOffline = ""
        currentlyAdjustingSpeed = false
        lastPreloadedVideoId = ""
        knownMessageIds.clear()
        initialMessagesSeeded = false
        chatSendTimestampsMs = emptyList()
        chatTimedOutUntilMs = 0L
        playbackController.interceptHostTrackForSyncStart = false
        playbackController.isGuestInListenTogetherRoom = false
        playbackController.setRoomPlaybackSpeed(1.0f)
        socialManager.updateSelfActiveRoom("", "")

        _uiState.update {
            it.copy(
                connectionState = targetState,
                roomCode = "",
                role = ListenTogetherRole.NONE,
                meta = RoomMeta(),
                playback = RoomPlaybackState(),
                members = emptyList(),
                joinRequests = emptyList(),
                queue = emptyList(),
                suggestions = emptyList(),
                messages = emptyList(),
                waitingForMemberNames = emptyList(),
                canStartWithoutWaiting = false,
                driftMs = 0L,
                isPausedLocally = false,
                isHostPaused = false,
                isBusy = false,
                errorMessage = error,
                statusBanner = null,
                selectedRoomTab = ListenTogetherRoomTab.OVERVIEW,
                hasUnreadMention = false,
                chatCooldownRemainingMs = 0L
            )
        }
    }

    private fun observePendingApproval(
        roomRef: DatabaseReference,
        reqRef: DatabaseReference,
        code: String,
        uid: String,
        cleanName: String,
        avatar: String
    ) {
        joinRequestListener?.let { l -> activeJoinReqRef?.removeEventListener(l) }
        activeJoinReqRef = reqRef
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val statusStr = snapshot.child("status").getValue(String::class.java)
                when (statusStr) {
                    JoinRequestStatus.APPROVED.name -> {
                        reqRef.removeEventListener(this)
                        joinRequestListener = null
                        activeJoinReqRef = null
                        scope.launch {
                            writeSelfMemberJoin(roomRef, uid, cleanName, avatar)
                            val metaSnap = runCatching { roomRef.child("meta").get().await() }.getOrNull()
                            val meta = if (metaSnap != null) parseMeta(code, metaSnap) else RoomMeta(roomCode = code)
                            enterConnectedRoom(
                                code = code,
                                uid = uid,
                                name = cleanName,
                                avatar = avatar,
                                isHost = meta.hostUid == uid,
                                syncStartEnabled = meta.syncStartEnabled
                            )
                        }
                    }
                    JoinRequestStatus.REJECTED.name -> {
                        reqRef.removeEventListener(this)
                        joinRequestListener = null
                        activeJoinReqRef = null
                        resetRoomUiState(
                            targetState = ListenTogetherConnectionState.REJECTED,
                            error = "Your join request was declined by the host."
                        )
                    }
                }
            }

            override fun onCancelled(error: DatabaseError) {
                resetRoomUiState(
                    targetState = ListenTogetherConnectionState.ERROR,
                    error = error.message
                )
            }
        }
        joinRequestListener = listener
        reqRef.addValueEventListener(listener)
    }

    private suspend fun writeSelfMemberJoin(roomRef: DatabaseReference, uid: String, name: String, avatar: String) {
        roomRef.child("members").child(uid).setValue(
            mapOf(
                "uid" to uid,
                "friendId" to socialManager.uiState.value.selfFriendId,
                "name" to name,
                "avatar" to avatar,
                "joinedAt" to ServerValue.TIMESTAMP,
                "lastSeenMs" to ServerValue.TIMESTAMP,
                "status" to RoomMemberStatus.READY.name,
                "readyGen" to 0L,
                "isOnline" to true
            )
        ).await()
    }

    private fun enterConnectedRoom(
        code: String,
        uid: String,
        name: String,
        avatar: String,
        isHost: Boolean,
        syncStartEnabled: Boolean,
        roomName: String = ""
    ) {
        val database = db ?: return
        val roomRef = database.getReference("rooms").child(code)
        activeRoomRef = roomRef
        waitingSinceLocalMs = 0L
        waitingGeneration = -1L
        guestLoadingJob?.cancel()
        guestLoadingJob = null
        lastLoadedSyncGen = -1L
        lastLoadedTrackKey = ""
        lastLoadedSongId = ""
        lastCountdownStartedGen = -1L
        knownMessageIds.clear()
        initialMessagesSeeded = false

        playbackController.interceptHostTrackForSyncStart = isHost && syncStartEnabled
        playbackController.isGuestInListenTogetherRoom = !isHost
        socialManager.updateSelfActiveRoom(code, roomName.ifBlank { "${name}'s Room" })

        _uiState.update {
            it.copy(
                connectionState = ListenTogetherConnectionState.CONNECTED,
                roomCode = code,
                meta = it.meta.copy(
                    roomCode = code,
                    roomName = roomName.ifBlank { it.meta.roomName }.ifBlank { "${name}'s Room" }
                ),
                role = if (isHost) ListenTogetherRole.HOST else ListenTogetherRole.GUEST,
                selfUid = uid,
                selfName = name,
                selfAvatar = avatar,
                isPausedLocally = false,
                isBusy = false,
                errorMessage = null
            )
        }
        scope.launch { settingsDataStore.setListenTogetherLastRoomCode(code) }
        registerPresenceAndDisconnectHandlers(code, uid)
        attachRoomListener(roomRef, code, uid)
        startSyncTicker()
    }

    private fun registerPresenceAndDisconnectHandlers(code: String, uid: String) {
        val memberRef = db?.getReference("rooms")?.child(code)?.child("members")?.child(uid) ?: return
        memberRef.child("isOnline").onDisconnect().setValue(false)
        memberRef.child("lastSeenMs").onDisconnect().setValue(ServerValue.TIMESTAMP)
        memberRef.updateChildren(
            mapOf(
                "isOnline" to true,
                "lastSeenMs" to ServerValue.TIMESTAMP
            )
        )
    }

    private fun detachRoomListeners() {
        syncTickerJob?.cancel()
        syncTickerJob = null
        roomListener?.let { l -> activeRoomRef?.removeEventListener(l) }
        roomListener = null
        activeRoomRef = null
        joinRequestListener?.let { l -> activeJoinReqRef?.removeEventListener(l) }
        joinRequestListener = null
        activeJoinReqRef = null
    }

    private fun attachRoomListener(roomRef: DatabaseReference, code: String, selfUid: String) {
        roomListener?.let { roomRef.removeEventListener(it) }
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists() || !snapshot.child("meta").exists()) {
                    scope.launch { settingsDataStore.setListenTogetherLastRoomCode("") }
                    detachRoomListeners()
                    resetRoomUiState(
                        targetState = ListenTogetherConnectionState.ROOM_CLOSED,
                        error = "This Listen Together room was closed."
                    )
                    return
                }
                if (snapshot.child("blocked").child(selfUid).exists()) {
                    scope.launch { settingsDataStore.setListenTogetherLastRoomCode("") }
                    detachRoomListeners()
                    resetRoomUiState(
                        targetState = ListenTogetherConnectionState.KICKED_OR_BLOCKED,
                        error = "You are banned from this room."
                    )
                    return
                }

                val members = snapshot.child("members").children.mapNotNull { parseMember(it) }
                    .sortedWith(compareByDescending<RoomMember> { it.isOnline }.thenBy { it.joinedAt })
                val amIMember = members.any { it.uid == selfUid }
                if (!amIMember) {
                    scope.launch { settingsDataStore.setListenTogetherLastRoomCode("") }
                    detachRoomListeners()
                    resetRoomUiState(
                        targetState = ListenTogetherConnectionState.KICKED_OR_BLOCKED,
                        error = "You were kicked from this room."
                    )
                    return
                }

                val meta = parseMeta(code, snapshot.child("meta"))
                val playback = parsePlayback(snapshot.child("playback"))
                val joinRequests = snapshot.child("joinRequests").children
                    .mapNotNull { parseJoinRequest(it) }
                    .filter { it.status == JoinRequestStatus.PENDING }
                    .sortedBy { it.requestedAt }
                val queue = snapshot.child("queue").children.mapNotNull { parseTrack(it) }
                val suggestions = snapshot.child("suggestions").children
                    .mapNotNull { parseSuggestion(it) }
                    .filter { it.status == SuggestionStatus.PENDING }
                    .sortedBy { it.createdAt }
                val nowServer = serverNowMs()
                val rawMessages = snapshot.child("messages").children.mapNotNull { parseMessage(it) }
                val expiredMsgs = rawMessages.filter {
                    it.createdAt > 0L && (nowServer - it.createdAt) >= ROOM_CHAT_TTL_MS
                }
                if (expiredMsgs.isNotEmpty() && (meta.hostUid == selfUid || expiredMsgs.any { it.senderUid == selfUid })) {
                    expiredMsgs.forEach { oldMsg ->
                        if (meta.hostUid == selfUid || oldMsg.senderUid == selfUid) {
                            roomRef.child("messages").child(oldMsg.id).removeValue()
                        }
                    }
                }
                val messages = rawMessages
                    .filterNot { it.createdAt > 0L && (nowServer - it.createdAt) >= ROOM_CHAT_TTL_MS }
                    .sortedBy { it.createdAt }
                    .takeLast(120)

                val otherOnlineGuests = members.any { it.isOnline && it.uid != meta.hostUid }
                val isRoomExpired24h = meta.createdAt > 0L && (nowServer - meta.createdAt) >= ROOM_CHAT_TTL_MS
                if (isRoomExpired24h && !otherOnlineGuests) {
                    runCatching { roomRef.removeValue() }
                    scope.launch { settingsDataStore.setListenTogetherLastRoomCode("") }
                    detachRoomListeners()
                    resetRoomUiState(
                        targetState = ListenTogetherConnectionState.ROOM_CLOSED,
                        error = "Room & chat data expired after 24 hours and was cleared."
                    )
                    return
                }

                val currentUi = _uiState.value
                val viewingChatNow = isRoomScreenVisible && currentUi.selectedRoomTab == ListenTogetherRoomTab.CHAT
                var detectedNewMention = false
                if (!initialMessagesSeeded) {
                    initialMessagesSeeded = true
                    knownMessageIds.addAll(messages.map { it.id })
                } else {
                    for (msg in messages) {
                        if (knownMessageIds.add(msg.id) && msg.senderUid != selfUid && !viewingChatNow) {
                            val myName = currentUi.selfName.trim()
                            val taggedMe = (selfUid.isNotBlank() && selfUid in msg.mentionedUids) ||
                                (myName.isNotBlank() && (
                                    msg.mentionedNames.any { it.equals(myName, ignoreCase = true) } ||
                                        msg.text.contains("@$myName", ignoreCase = true)
                                    )) ||
                                (selfUid.isNotBlank() && msg.replyToSenderUid == selfUid)
                            if (taggedMe) detectedNewMention = true
                        }
                    }
                }
                val nextUnreadMention = if (viewingChatNow) false else (currentUi.hasUnreadMention || detectedNewMention)

                val newRole = if (meta.hostUid == selfUid) ListenTogetherRole.HOST else ListenTogetherRole.GUEST
                val hasOnlineGuests = members.any { it.isOnline && it.uid != meta.hostUid }
                playbackController.interceptHostTrackForSyncStart =
                    newRole == ListenTogetherRole.HOST && meta.syncStartEnabled && hasOnlineGuests
                playbackController.isGuestInListenTogetherRoom = newRole == ListenTogetherRole.GUEST
                socialManager.updateSelfActiveRoom(code, meta.roomName.ifBlank { "${meta.hostName}'s Room" })

                // Waiting list for Sync Start
                val waitingMembers = if (playback.syncState == SyncStartState.WAITING_FOR_BUFFER) {
                    members.filter {
                        it.isOnline &&
                            it.status != RoomMemberStatus.PAUSED_LOCAL &&
                            it.readyGen < playback.syncGeneration
                    }
                } else {
                    emptyList()
                }
                if (playback.syncState == SyncStartState.WAITING_FOR_BUFFER) {
                    if (waitingGeneration != playback.syncGeneration) {
                        waitingGeneration = playback.syncGeneration
                        waitingSinceLocalMs = System.currentTimeMillis()
                    }
                } else {
                    waitingSinceLocalMs = 0L
                    waitingGeneration = -1L
                }

                val waitingElapsed = if (waitingSinceLocalMs > 0L) {
                    System.currentTimeMillis() - waitingSinceLocalMs
                } else 0L

                val previousRole = _uiState.value.role
                val banner = when {
                    previousRole == ListenTogetherRole.GUEST && newRole == ListenTogetherRole.HOST ->
                        "You are now the host"
                    else -> _uiState.value.statusBanner
                }

                _uiState.update {
                    it.copy(
                        role = newRole,
                        meta = meta,
                        playback = playback,
                        members = members,
                        joinRequests = joinRequests,
                        queue = queue,
                        suggestions = suggestions,
                        messages = messages,
                        waitingForMemberNames = waitingMembers.map { m -> m.name },
                        canStartWithoutWaiting = newRole == ListenTogetherRole.HOST &&
                            playback.syncState == SyncStartState.WAITING_FOR_BUFFER &&
                            waitingElapsed >= ListenTogetherSyncCalculator.SYNC_WAIT_TIMEOUT_MS &&
                            waitingMembers.isNotEmpty(),
                        isHostPaused = !playback.isPlaying && playback.syncState != SyncStartState.WAITING_FOR_BUFFER,
                        statusBanner = banner,
                        hasUnreadMention = nextUnreadMention
                    )
                }

                handleIncomingPlaybackSnapshot(
                    role = newRole,
                    meta = meta,
                    playback = playback,
                    queue = queue
                )
            }

            override fun onCancelled(error: DatabaseError) {
                if (error.code == DatabaseError.PERMISSION_DENIED) {
                    detachRoomListeners()
                    resetRoomUiState(
                        targetState = ListenTogetherConnectionState.KICKED_OR_BLOCKED,
                        error = "Permission denied or blocked from room."
                    )
                }
            }
        }
        roomListener = listener
        roomRef.addValueEventListener(listener)
    }

    // ── Host Controls & Toggles ────────────────────────────────────────────────

    fun toggleSyncStart(enabled: Boolean) {
        val st = _uiState.value
        if (!st.isInRoom || st.role != ListenTogetherRole.HOST) return
        val roomRef = activeRoomRef ?: return
        playbackController.interceptHostTrackForSyncStart = enabled
        roomRef.child("meta/syncStartEnabled").setValue(enabled)

        val currentTrack = st.playback.track
        if (enabled && currentTrack != null) {
            // Switched ON mid-song: everyone pauses, loads from 0:00, and restarts together 1s ahead
            val nextGen = st.playback.syncGeneration + 1L
            lastLoadedSyncGen = nextGen
            lastLoadedTrackKey = currentTrack.trackKey
            val curSong = playbackController.uiState.value.currentSong ?: songFromTrack(currentTrack)
            val nextSong = st.queue.firstOrNull()?.let { songFromTrack(it) }
            playbackController.loadTrackForRoom(
                song = curSong,
                nextSong = nextSong,
                startPosMs = 0L,
                autoPlay = false
            )
            waitingGeneration = nextGen
            waitingSinceLocalMs = System.currentTimeMillis()
            scope.launch {
                val updates = mutableMapOf<String, Any?>(
                    "playback/isPlaying" to false,
                    "playback/positionMs" to 0L,
                    "playback/anchorServerTimeMs" to ServerValue.TIMESTAMP,
                    "playback/syncState" to SyncStartState.WAITING_FOR_BUFFER.name,
                    "playback/syncStartAtServerMs" to 0L,
                    "playback/syncGeneration" to nextGen,
                    "members/${st.selfUid}/status" to if (playbackController.isLocalMediaReady()) {
                        RoomMemberStatus.READY.name
                    } else {
                        RoomMemberStatus.BUFFERING.name
                    },
                    "members/${st.selfUid}/readyGen" to if (playbackController.isLocalMediaReady()) nextGen else 0L
                )
                roomRef.updateChildren(updates)
            }
        }
    }

    fun toggleRequireApproval(enabled: Boolean) {
        val st = _uiState.value
        if (!st.isInRoom || st.role != ListenTogetherRole.HOST) return
        activeRoomRef?.child("meta/requireApproval")?.setValue(enabled)
    }

    fun setBluetoothOffsetMs(offsetMs: Int) {
        val clamped = offsetMs.coerceIn(-500, 500)
        _uiState.update { it.copy(bluetoothOffsetMs = clamped) }
        scope.launch { settingsDataStore.setListenTogetherBluetoothOffsetMs(clamped) }
    }

    fun startWithoutWaitingMembers() {
        val st = _uiState.value
        if (!st.isInRoom || st.role != ListenTogetherRole.HOST) return
        if (st.playback.syncState != SyncStartState.WAITING_FOR_BUFFER) return
        triggerCountdownAtServerPlusLead(st.playback)
    }

    fun approveJoinRequest(uid: String) {
        val st = _uiState.value
        if (!st.isInRoom || st.role != ListenTogetherRole.HOST) return
        val req = st.joinRequests.firstOrNull { it.uid == uid } ?: return
        val roomRef = activeRoomRef ?: return
        roomRef.updateChildren(
            mapOf(
                "joinRequests/$uid/status" to JoinRequestStatus.APPROVED.name,
                "members/$uid" to mapOf(
                    "uid" to uid,
                    "name" to req.name,
                    "avatar" to req.avatar,
                    "joinedAt" to ServerValue.TIMESTAMP,
                    "lastSeenMs" to ServerValue.TIMESTAMP,
                    "status" to RoomMemberStatus.BUFFERING.name,
                    "readyGen" to 0L,
                    "isOnline" to true
                )
            )
        )
    }

    fun rejectJoinRequest(uid: String) {
        val st = _uiState.value
        if (!st.isInRoom || st.role != ListenTogetherRole.HOST) return
        activeRoomRef?.child("joinRequests")?.child(uid)?.child("status")
            ?.setValue(JoinRequestStatus.REJECTED.name)
    }

    fun kickMember(uid: String) {
        val st = _uiState.value
        if (!st.isInRoom || st.role != ListenTogetherRole.HOST || uid == st.selfUid) return
        activeRoomRef?.updateChildren(
            mapOf(
                "members/$uid" to null,
                "invitedUids/$uid" to null
            )
        )
    }

    fun blockMember(uid: String) {
        val st = _uiState.value
        if (!st.isInRoom || st.role != ListenTogetherRole.HOST || uid == st.selfUid) return
        activeRoomRef?.updateChildren(
            mapOf(
                "blocked/$uid" to true,
                "members/$uid" to null,
                "invitedUids/$uid" to null,
                "joinRequests/$uid" to null
            )
        )
    }

    fun transferHost(targetUid: String) {
        val st = _uiState.value
        if (!st.isInRoom || st.role != ListenTogetherRole.HOST || targetUid == st.selfUid) return
        val target = st.members.firstOrNull { it.uid == targetUid } ?: return
        activeRoomRef?.child("meta")?.updateChildren(
            mapOf(
                "hostUid" to target.uid,
                "hostName" to target.name,
                "hostLastSeenMs" to ServerValue.TIMESTAMP
            )
        )
    }

    fun inviteFriendToRoom(targetFriend: SocialUserProfile) {
        val st = _uiState.value
        if (!st.isInRoom || st.role != ListenTogetherRole.HOST) {
            _uiState.update { it.copy(errorMessage = "Only the room host can invite friends.") }
            return
        }
        val roomRef = activeRoomRef ?: return
        val rName = st.meta.roomName.ifBlank { "${st.meta.hostName}'s Room" }
        scope.launch {
            // Write invitedUids BEFORE sending the invite so RTDB members/.write allows join & updates immediately
            if (targetFriend.ownerUid.isNotBlank()) {
                runCatching {
                    roomRef.child("invitedUids").child(targetFriend.ownerUid).setValue(true).await()
                }
            }
            val sendRes = socialManager.sendRoomInvite(
                targetFriend = targetFriend,
                roomCode = st.roomCode,
                roomName = rName
            )
            sendRes.fold(
                onSuccess = {
                    _uiState.update { it.copy(statusBanner = "Invited ${targetFriend.displayName} to join!") }
                },
                onFailure = { err ->
                    if (targetFriend.ownerUid.isNotBlank()) {
                        runCatching { roomRef.child("invitedUids").child(targetFriend.ownerUid).removeValue() }
                    }
                    _uiState.update { it.copy(errorMessage = err.message ?: "Could not invite friend.") }
                }
            )
        }
    }

    fun joinFromInvite(invite: RoomInviteRecord) {
        socialManager.clearRoomInvite(invite.id)
        if (RoomInvitePolicy.isExpired(invite, socialManager.serverNowMs())) {
            _uiState.update {
                it.copy(errorMessage = "Room invite expired after 1 minute. Ask the host to invite you again.")
            }
            return
        }
        joinRoom(invite.roomCode)
    }

    fun acceptSuggestion(suggestion: TrackSuggestion, playNow: Boolean = false) {
        val st = _uiState.value
        if (!st.isInRoom || st.role != ListenTogetherRole.HOST) return
        val roomRef = activeRoomRef ?: return
        roomRef.child("suggestions").child(suggestion.id).child("status")
            .setValue(SuggestionStatus.ACCEPTED.name)
        playOrQueueRecommendedTrack(suggestion.track, playNow)
    }

    fun declineSuggestion(suggestionId: String) {
        val st = _uiState.value
        if (!st.isInRoom || st.role != ListenTogetherRole.HOST) return
        activeRoomRef?.child("suggestions")?.child(suggestionId)?.child("status")
            ?.setValue(SuggestionStatus.DECLINED.name)
    }

    fun acceptChatTrack(track: ListenTrack, playNow: Boolean = false) {
        val st = _uiState.value
        if (!st.isInRoom || st.role != ListenTogetherRole.HOST) return
        playOrQueueRecommendedTrack(track, playNow)
    }

    private fun playOrQueueRecommendedTrack(track: ListenTrack, playNow: Boolean) {
        val st = _uiState.value
        scope.launch {
            val baseSong = songFromTrack(track)
            val resolvedVid = if (track.videoId.length == 11) {
                track.videoId
            } else {
                resolveOrSearchVideoId(baseSong, null)
            }
            if (resolvedVid.length != 11) {
                _uiState.update {
                    it.copy(errorMessage = "Could not load stream for \"${track.title}\".")
                }
                return@launch
            }
            val resolvedTrack = track.copy(videoId = resolvedVid)
            val song = songFromTrack(resolvedTrack)
            if (playNow) {
                val hasOtherOnlineGuests = st.members.any { it.isOnline && it.uid != st.selfUid }
                playbackController.interceptHostTrackForSyncStart =
                    st.meta.syncStartEnabled && hasOtherOnlineGuests
                lastLoadedTrackKey = resolvedTrack.trackKey
                playbackController.playSong(
                    song = song,
                    queue = listOf(song),
                    isCollection = false,
                    preserveUserQueue = true
                )
            } else {
                playbackController.addToQueue(song)
                _uiState.update {
                    it.copy(statusBanner = "Added \"${track.title}\" to queue")
                }
            }
        }
    }

    // ── Guest Controls & Suggestions ───────────────────────────────────────────

    fun selectRoomTab(tab: ListenTogetherRoomTab) {
        _uiState.update {
            it.copy(
                selectedRoomTab = tab,
                hasUnreadMention = if (tab == ListenTogetherRoomTab.CHAT && isRoomScreenVisible) false else it.hasUnreadMention
            )
        }
    }

    fun setScreenVisible(visible: Boolean) {
        isRoomScreenVisible = visible
        if (visible && _uiState.value.selectedRoomTab == ListenTogetherRoomTab.CHAT) {
            _uiState.update { it.copy(hasUnreadMention = false) }
        }
    }

    fun sendMessage(
        text: String,
        mentionedMembers: List<RoomMember> = emptyList(),
        attachedTrack: ListenTrack? = null,
        replyTo: RoomMessage? = null
    ) {
        val st = _uiState.value
        val clean = text.trim()
        if (!st.isInRoom || st.selfUid.isBlank() || (clean.isBlank() && attachedTrack == null)) return
        val nowLocalMs = System.currentTimeMillis()
        val spamCheck = ChatAntiSpam.tryConsumeSend(chatSendTimestampsMs, chatTimedOutUntilMs, nowLocalMs)
        chatSendTimestampsMs = spamCheck.recentTimestampsMs
        chatTimedOutUntilMs = spamCheck.timedOutUntilMs
        if (!spamCheck.allowed) {
            val sec = ((spamCheck.remainingTimeoutMs + 999L) / 1000L).coerceAtLeast(1L)
            _uiState.update {
                it.copy(
                    chatCooldownRemainingMs = spamCheck.remainingTimeoutMs,
                    errorMessage = "Too many messages! Chat timeout active for ${sec}s."
                )
            }
            return
        }
        val roomRef = activeRoomRef ?: return
        val msgRef = roomRef.child("messages").push()
        val msgId = msgRef.key ?: return
        knownMessageIds.add(msgId)
        val explicitMentioned = mentionedMembers.filter {
            clean.contains("@${it.name}", ignoreCase = true)
        }
        val autoTagged = st.members.filter {
            it.uid != st.selfUid && clean.contains("@${it.name}", ignoreCase = true)
        }
        val replyMentioned = replyTo?.let { r ->
            st.members.firstOrNull { it.uid == r.senderUid && it.uid != st.selfUid }
        }
        val allMentioned = (explicitMentioned + autoTagged + listOfNotNull(replyMentioned)).distinctBy { it.uid }
        val payload = buildMap<String, Any?> {
            put("id", msgId)
            put("senderUid", st.selfUid)
            put("senderFriendId", socialManager.uiState.value.selfFriendId)
            put("senderName", st.selfName)
            put("senderAvatar", st.selfAvatar)
            put("text", clean.take(400))
            put("mentionedUids", allMentioned.map { it.uid })
            put("mentionedNames", allMentioned.map { it.name })
            if (replyTo != null) {
                put("replyToId", replyTo.id)
                put("replyToSenderName", replyTo.senderName)
                put("replyToSenderUid", replyTo.senderUid)
                put(
                    "replyToText",
                    replyTo.text.ifBlank {
                        replyTo.attachedTrack?.let { "Song: ${it.title} - ${it.artist}" } ?: ""
                    }.take(140)
                )
            }
            if (attachedTrack != null) put("attachedTrack", attachedTrack.toMap())
            put("createdAt", ServerValue.TIMESTAMP)
        }
        msgRef.setValue(payload).addOnFailureListener { err ->
            val msg = err.message.orEmpty()
            val readable = if (msg.contains("permission", ignoreCase = true)) {
                "Message blocked by Firebase rules. Publish the updated database.rules.json rules in Firebase Console."
            } else {
                "Could not send message: ${msg.ifBlank { "network error" }}"
            }
            _uiState.update { it.copy(errorMessage = readable) }
        }
    }

    suspend fun searchTracksForRecommendation(query: String): List<ListenTrack> {
        val clean = query.trim()
        if (clean.isBlank()) return emptyList()
        val resp = runCatching {
            ytMusicClient.search(
                query = clean,
                filter = OnlineSearchFilter.SONGS,
                hideVideoSongs = true,
                podcastsEnabled = false
            )
        }.getOrNull() ?: return emptyList()
        val items = buildList {
            resp.topResult?.takeIf { it.id.length == 11 && it.kind == YtMusicItemKind.SONG }?.let { add(it) }
            addAll(resp.songs.filter { it.id.length == 11 })
        }.distinctBy { it.id }.take(20)
        val st = _uiState.value
        return items.map { item ->
            ListenTrack(
                trackKey = "yt:${item.id}",
                videoId = item.id,
                title = item.title,
                artist = item.artist.ifBlank { item.subtitle.ifBlank { "Unknown Artist" } },
                album = item.album,
                durationMs = item.durationSec * 1000L,
                artworkUrl = item.artworkUrl,
                addedByUid = st.selfUid,
                addedByName = st.selfName
            )
        }
    }

    fun suggestTrackDirectly(
        track: ListenTrack,
        noteText: String = "",
        mentionedMembers: List<RoomMember> = emptyList(),
        replyTo: RoomMessage? = null
    ) {
        val st = _uiState.value
        if (!st.isInRoom || st.selfUid.isBlank()) return
        val normalizedTrack = track.copy(
            trackKey = track.trackKey.ifBlank {
                if (track.videoId.length == 11) "yt:${track.videoId}" else "${track.title}|${track.artist}"
            },
            addedByUid = st.selfUid,
            addedByName = st.selfName
        )
        activeRoomRef?.child("suggestions")?.push()?.let { sugRef ->
            val sugId = sugRef.key ?: return@let
            sugRef.setValue(
                mapOf(
                    "id" to sugId,
                    "track" to normalizedTrack.toMap(),
                    "suggestedByUid" to st.selfUid,
                    "suggestedByName" to st.selfName,
                    "createdAt" to ServerValue.TIMESTAMP,
                    "status" to SuggestionStatus.PENDING.name
                )
            )
        }
        sendMessage(
            text = noteText.trim().ifBlank { "Recommended: ${normalizedTrack.title}" },
            mentionedMembers = mentionedMembers,
            attachedTrack = normalizedTrack,
            replyTo = replyTo
        )
        _uiState.update { it.copy(statusBanner = "Shared \"${normalizedTrack.title}\" in room chat") }
    }

    fun suggestSong(
        song: Song,
        explicitVideoId: String? = null,
        noteText: String = "",
        mentionedMembers: List<RoomMember> = emptyList()
    ) {
        val st = _uiState.value
        if (!st.isInRoom || st.selfUid.isBlank()) return
        scope.launch {
            val vid = resolveOrSearchVideoId(
                song,
                explicitVideoId ?: playbackController.resolveVideoIdForRoom(song)
            )
            if (vid.isBlank()) {
                _uiState.update { it.copy(errorMessage = "Could not find an online stream match for \"${song.title}\".") }
                return@launch
            }
            val track = buildListenTrack(song, vid, st.selfUid, st.selfName)
            suggestTrackDirectly(track, noteText = noteText, mentionedMembers = mentionedMembers)
        }
    }

    fun toggleGuestLocalPause() {
        val st = _uiState.value
        if (!st.isInRoom || st.role != ListenTogetherRole.GUEST) return
        val nextLocalPause = !st.isPausedLocally
        _uiState.update { it.copy(isPausedLocally = nextLocalPause) }
        if (nextLocalPause) {
            playbackController.setRoomPlaybackSpeed(1.0f)
            playbackController.setRoomPlaybackPlaying(false)
            updateSelfMemberStatus(st.roomCode, st.selfUid, RoomMemberStatus.PAUSED_LOCAL, st.playback.syncGeneration)
        } else {
            resyncGuestNow()
        }
    }

    fun resyncGuestNow() {
        val st = _uiState.value
        if (!st.isInRoom || st.role != ListenTogetherRole.GUEST) return
        _uiState.update { it.copy(isPausedLocally = false) }
        val targetPos = ListenTogetherSyncCalculator.computeTargetPositionMs(
            playback = st.playback,
            serverNowMs = serverNowMs(),
            bluetoothOffsetMs = st.bluetoothOffsetMs
        )
        val shouldPlay = st.playback.isPlaying &&
            (st.playback.syncState == SyncStartState.LIVE ||
                (st.playback.syncState == SyncStartState.COUNTDOWN && serverNowMs() >= st.playback.syncStartAtServerMs))
        playbackController.setRoomPlaybackSpeed(1.0f)
        playbackController.setRoomPlaybackPlaying(shouldPlay, seekToMs = targetPos)
        updateSelfMemberStatus(
            roomCode = st.roomCode,
            uid = st.selfUid,
            status = if (playbackController.isLocalMediaReady()) RoomMemberStatus.READY else RoomMemberStatus.BUFFERING,
            readyGen = st.playback.syncGeneration
        )
    }

    fun clearBannerAndError() {
        _uiState.update { it.copy(errorMessage = null, statusBanner = null) }
    }

    // ── Host Publishing to RTDB ────────────────────────────────────────────────

    private fun publishHostTrackChange(
        song: Song,
        initialVideoId: String?,
        queuePairs: List<Pair<Song, String?>>,
        forcePausedSyncStart: Boolean
    ) {
        val st = _uiState.value
        val roomRef = activeRoomRef ?: return
        val nextGen = st.playback.syncGeneration + 1L
        scope.launch {
            val vid = resolveOrSearchVideoId(song, initialVideoId)
            val track = buildListenTrack(song, vid, st.selfUid, st.selfName)
            val queueTracks = queuePairs.drop(1).take(30).map { (qSong, qVid) ->
                buildListenTrack(qSong, qVid, st.selfUid, st.selfName)
            }
            lastLoadedSyncGen = nextGen
            lastLoadedTrackKey = track.trackKey

            val updates = mutableMapOf<String, Any?>(
                "playback/track" to track.toMap(),
                "playback/positionMs" to 0L,
                "playback/anchorServerTimeMs" to ServerValue.TIMESTAMP,
                "playback/syncGeneration" to nextGen
            )
            if (forcePausedSyncStart) {
                waitingGeneration = nextGen
                waitingSinceLocalMs = System.currentTimeMillis()
                updates["playback/isPlaying"] = false
                updates["playback/syncState"] = SyncStartState.WAITING_FOR_BUFFER.name
                updates["playback/syncStartAtServerMs"] = 0L
                val isReadyNow = playbackController.isLocalMediaReady()
                updates["members/${st.selfUid}/status"] =
                    if (isReadyNow) RoomMemberStatus.READY.name else RoomMemberStatus.BUFFERING.name
                updates["members/${st.selfUid}/readyGen"] = if (isReadyNow) nextGen else 0L
            } else {
                updates["playback/isPlaying"] = true
                updates["playback/syncState"] = SyncStartState.LIVE.name
                updates["playback/syncStartAtServerMs"] = 0L
                updates["members/${st.selfUid}/status"] = RoomMemberStatus.READY.name
                updates["members/${st.selfUid}/readyGen"] = nextGen
            }
            updates["queue"] = queueTracks.map { it.toMap() }
            updates["nextPreload"] = queueTracks.firstOrNull()?.toMap()
            roomRef.updateChildren(updates)
        }
    }

    private fun publishHostPlayPause(isPlaying: Boolean, positionMs: Long) {
        val roomRef = activeRoomRef ?: return
        roomRef.child("playback").updateChildren(
            mapOf(
                "isPlaying" to isPlaying,
                "positionMs" to positionMs.coerceAtLeast(0L),
                "anchorServerTimeMs" to ServerValue.TIMESTAMP,
                "syncState" to SyncStartState.LIVE.name
            )
        )
    }

    private fun publishHostSeek(positionMs: Long, isPlaying: Boolean) {
        val roomRef = activeRoomRef ?: return
        roomRef.child("playback").updateChildren(
            mapOf(
                "isPlaying" to isPlaying,
                "positionMs" to positionMs.coerceAtLeast(0L),
                "anchorServerTimeMs" to ServerValue.TIMESTAMP,
                "syncState" to SyncStartState.LIVE.name
            )
        )
    }

    private fun publishHostQueueFromController() {
        val st = _uiState.value
        if (!st.isInRoom || st.role != ListenTogetherRole.HOST) return
        val roomRef = activeRoomRef ?: return
        val ui = playbackController.uiState.value
        val remaining = ui.queue.drop((ui.currentIndex + 1).coerceAtLeast(0)).take(30).map { s ->
            buildListenTrack(s, playbackController.resolveVideoIdForRoom(s), st.selfUid, st.selfName)
        }
        roomRef.updateChildren(
            mapOf(
                "queue" to remaining.map { it.toMap() },
                "nextPreload" to remaining.firstOrNull()?.toMap()
            )
        )
    }

    private fun triggerCountdownAtServerPlusLead(playback: RoomPlaybackState) {
        val roomRef = activeRoomRef ?: return
        val startAt = serverNowMs() + ListenTogetherSyncCalculator.SYNC_START_LEAD_MS
        roomRef.child("playback").updateChildren(
            mapOf(
                "syncState" to SyncStartState.COUNTDOWN.name,
                "syncStartAtServerMs" to startAt,
                "anchorServerTimeMs" to ServerValue.TIMESTAMP,
                "positionMs" to playback.positionMs.coerceAtLeast(0L),
                "isPlaying" to true
            )
        )
    }

    // ── Incoming Snapshot Application + 150ms Drift & Preload Ticker ───────────

    private fun handleIncomingPlaybackSnapshot(
        role: ListenTogetherRole,
        meta: RoomMeta,
        playback: RoomPlaybackState,
        queue: List<ListenTrack>
    ) {
        val nextTrack = queue.firstOrNull()
        if (nextTrack != null && nextTrack.videoId.length == 11 && nextTrack.videoId != lastPreloadedVideoId) {
            lastPreloadedVideoId = nextTrack.videoId
            playbackController.warmNextTrackForRoom(nextTrack.videoId)
        }

        if (role != ListenTogetherRole.GUEST) return
        val track = playback.track ?: return
        val state = _uiState.value
        val expectedSong = songFromTrack(track)
        val expectedId = expectedSong.id.toString()
        val controllerHasTrack = playbackController.isControllerConnected() &&
            playbackController.getLocalMediaItemCount() > 0 &&
            playbackController.getLoadedMediaId() == expectedId
        val isNewTrack = track.trackKey != lastLoadedTrackKey || !controllerHasTrack
        val isNewSyncGen = playback.syncGeneration != lastLoadedSyncGen

        if (isNewTrack || (playback.syncState == SyncStartState.WAITING_FOR_BUFFER && isNewSyncGen)) {
            if (!playbackController.isControllerConnected()) {
                // Retry automatically from syncTicker once MediaController connects
                return
            }
            if (guestLoadingJob?.isActive == true && lastLoadedTrackKey == track.trackKey && controllerHasTrack) {
                return
            }
            lastLoadedTrackKey = track.trackKey
            lastLoadedSyncGen = playback.syncGeneration
            val nextSong = nextTrack?.let { songFromTrack(it) }

            guestLoadingJob?.cancel()
            guestLoadingJob = scope.launch {
                val resolvedVid = if (track.videoId.length == 11) track.videoId else {
                    resolveOrSearchVideoId(expectedSong, null)
                }
                if (resolvedVid.length != 11) {
                    // Allow retry on next snapshot/tick if search failed transiently
                    lastLoadedTrackKey = ""
                    return@launch
                }
                val resolvedSong = songFromTrack(track.copy(videoId = resolvedVid))
                lastLoadedSongId = resolvedSong.id.toString()
                val latestState = _uiState.value
                val latestPb = latestState.playback
                val targetPos = if (latestPb.syncState == SyncStartState.WAITING_FOR_BUFFER ||
                    latestPb.syncState == SyncStartState.COUNTDOWN
                ) {
                    latestPb.positionMs
                } else {
                    ListenTogetherSyncCalculator.computeTargetPositionMs(
                        playback = latestPb,
                        serverNowMs = serverNowMs(),
                        bluetoothOffsetMs = latestState.bluetoothOffsetMs
                    )
                }
                val shouldAutoPlay = !latestState.isPausedLocally &&
                    latestPb.isPlaying &&
                    latestPb.syncState == SyncStartState.LIVE

                updateSelfMemberStatus(
                    roomCode = latestState.roomCode,
                    uid = latestState.selfUid,
                    status = if (latestState.isPausedLocally) RoomMemberStatus.PAUSED_LOCAL else RoomMemberStatus.BUFFERING,
                    readyGen = 0L
                )
                playbackController.loadTrackForRoom(
                    song = resolvedSong,
                    nextSong = nextSong,
                    startPosMs = targetPos,
                    autoPlay = shouldAutoPlay
                )
                if (playbackController.isLocalMediaReady() && !latestState.isPausedLocally) {
                    updateSelfMemberStatus(
                        roomCode = latestState.roomCode,
                        uid = latestState.selfUid,
                        status = RoomMemberStatus.READY,
                        readyGen = latestPb.syncGeneration
                    )
                }
            }
            return
        }

        if (!state.isPausedLocally && playback.syncState == SyncStartState.WAITING_FOR_BUFFER) {
            playbackController.setRoomPlaybackSpeed(1.0f)
            if (playbackController.getLocalPlayWhenReady()) {
                playbackController.setRoomPlaybackPlaying(false, seekToMs = playback.positionMs)
            }
            if (playbackController.isLocalMediaReady()) {
                updateSelfMemberStatus(state.roomCode, state.selfUid, RoomMemberStatus.READY, playback.syncGeneration)
            }
        }
    }

    private fun startSyncTicker() {
        syncTickerJob?.cancel()
        syncTickerJob = scope.launch {
            var lastHeartbeatMs = 0L
            while (isActive) {
                val st = _uiState.value
                if (!st.isInRoom) {
                    delay(300L)
                    continue
                }
                val nowLocal = System.currentTimeMillis()
                val nowServer = serverNowMs()

                // Periodic member heartbeat & host lastSeen update (every 4s)
                if (nowLocal - lastHeartbeatMs >= 4_000L && st.selfUid.isNotBlank()) {
                    lastHeartbeatMs = nowLocal
                    activeRoomRef?.child("members")?.child(st.selfUid)?.updateChildren(
                        mapOf("isOnline" to true, "lastSeenMs" to ServerValue.TIMESTAMP)
                    )
                    if (st.role == ListenTogetherRole.HOST) {
                        activeRoomRef?.child("meta/hostLastSeenMs")?.setValue(ServerValue.TIMESTAMP)
                    }
                }

                // Host: monitor waiting members & start countdown when all ready
                if (st.role == ListenTogetherRole.HOST && st.playback.syncState == SyncStartState.WAITING_FOR_BUFFER) {
                    val selfMember = st.members.firstOrNull { it.uid == st.selfUid }
                    if (selfMember != null &&
                        selfMember.readyGen < st.playback.syncGeneration &&
                        playbackController.isLocalMediaReady()
                    ) {
                        updateSelfMemberStatus(
                            roomCode = st.roomCode,
                            uid = st.selfUid,
                            status = RoomMemberStatus.READY,
                            readyGen = st.playback.syncGeneration
                        )
                    }
                    val waiting = st.members.filter {
                        it.isOnline &&
                            it.status != RoomMemberStatus.PAUSED_LOCAL &&
                            it.readyGen < st.playback.syncGeneration
                    }
                    if (waiting.isEmpty()) {
                        triggerCountdownAtServerPlusLead(st.playback)
                    } else if (waitingSinceLocalMs > 0L) {
                        val elapsed = nowLocal - waitingSinceLocalMs
                        if (elapsed >= ListenTogetherSyncCalculator.SYNC_WAIT_TIMEOUT_MS && !st.canStartWithoutWaiting) {
                            _uiState.update { it.copy(canStartWithoutWaiting = true) }
                        }
                    }
                }

                // Periodically prune chat messages older than 24h in the active room
                if (st.role == ListenTogetherRole.HOST && st.messages.any {
                        it.createdAt > 0L && (nowServer - it.createdAt) >= ROOM_CHAT_TTL_MS
                    }
                ) {
                    st.messages.filter {
                        it.createdAt > 0L && (nowServer - it.createdAt) >= ROOM_CHAT_TTL_MS
                    }.forEach { oldMsg ->
                        activeRoomRef?.child("messages")?.child(oldMsg.id)?.removeValue()
                    }
                }

                // Host + Guests: handle synchronized COUNTDOWN start
                val playback = st.playback
                if (playback.syncState == SyncStartState.COUNTDOWN && playback.syncStartAtServerMs > 0L) {
                    val adjustedTargetServerMs = playback.syncStartAtServerMs - st.bluetoothOffsetMs
                    if (nowServer >= adjustedTargetServerMs && lastCountdownStartedGen != playback.syncGeneration) {
                        lastCountdownStartedGen = playback.syncGeneration
                        if (!st.isPausedLocally) {
                            playbackController.setRoomPlaybackSpeed(1.0f)
                            playbackController.setRoomPlaybackPlaying(true, seekToMs = playback.positionMs)
                        }
                        if (st.role == ListenTogetherRole.HOST) {
                            activeRoomRef?.child("playback")?.updateChildren(
                                mapOf(
                                    "syncState" to SyncStartState.LIVE.name,
                                    "anchorServerTimeMs" to playback.syncStartAtServerMs,
                                    "isPlaying" to true
                                )
                            )
                        }
                    }
                }

                // Guest: continuous drift correction + host drop-out recovery
                if (st.role == ListenTogetherRole.GUEST) {
                    val hostMember = st.members.firstOrNull { it.uid == st.meta.hostUid }
                    if (hostMember == null || !hostMember.isOnline) {
                        if (observedHostUidOffline != st.meta.hostUid) {
                            observedHostUidOffline = st.meta.hostUid
                            hostOfflineDetectedAtLocalMs = nowLocal
                        } else if (nowLocal - hostOfflineDetectedAtLocalMs >= 6_000L) {
                            val nextHost = ListenTogetherSyncCalculator.selectNextHostUid(st.members, st.meta.hostUid)
                            if (nextHost == st.selfUid) {
                                attemptClaimHostAfterDropout(st.roomCode, st.meta.hostUid, st.selfUid, st.selfName)
                            }
                        }
                    } else {
                        observedHostUidOffline = ""
                        hostOfflineDetectedAtLocalMs = 0L
                    }

                    if (!st.isPausedLocally && playback.track != null) {
                        val expectedSongId = songFromTrack(playback.track).id.toString()
                        val controllerReady = playbackController.isControllerConnected()
                        val hasExpectedTrack = controllerReady &&
                            playbackController.getLocalMediaItemCount() > 0 &&
                            playbackController.getLoadedMediaId() == expectedSongId

                        // Guarantee guest loads the room track even if MediaController finished connecting late
                        if (controllerReady && !hasExpectedTrack && guestLoadingJob?.isActive != true) {
                            handleIncomingPlaybackSnapshot(
                                role = st.role,
                                meta = st.meta,
                                playback = playback,
                                queue = st.queue
                            )
                        } else if (playback.syncState == SyncStartState.WAITING_FOR_BUFFER && hasExpectedTrack) {
                            val selfMember = st.members.firstOrNull { it.uid == st.selfUid }
                            if (playbackController.isLocalMediaReady() &&
                                (selfMember == null || selfMember.readyGen < playback.syncGeneration)
                            ) {
                                updateSelfMemberStatus(
                                    roomCode = st.roomCode,
                                    uid = st.selfUid,
                                    status = RoomMemberStatus.READY,
                                    readyGen = playback.syncGeneration
                                )
                            }
                        } else if (playback.syncState == SyncStartState.LIVE && hasExpectedTrack) {
                            val targetPos = ListenTogetherSyncCalculator.computeTargetPositionMs(
                                playback = playback,
                                serverNowMs = nowServer,
                                bluetoothOffsetMs = st.bluetoothOffsetMs
                            )
                            val localPlaying = playbackController.getLocalPlayWhenReady()
                            val localReady = playbackController.isLocalMediaReady()
                            if (localPlaying != playback.isPlaying) {
                                playbackController.setRoomPlaybackSpeed(1.0f)
                                // Never reset HTTP buffer by seeking while still buffering
                                playbackController.setRoomPlaybackPlaying(
                                    playing = playback.isPlaying,
                                    seekToMs = if (localReady) targetPos else null
                                )
                                currentlyAdjustingSpeed = false
                            } else if (playback.isPlaying && localReady) {
                                val localPos = playbackController.getLocalPositionMs()
                                val eval = ListenTogetherSyncCalculator.evaluateDrift(
                                    localPositionMs = localPos,
                                    targetPositionMs = targetPos,
                                    isPlaying = true,
                                    currentlyAdjustingSpeed = currentlyAdjustingSpeed
                                )
                                _uiState.update { it.copy(driftMs = eval.driftMs) }
                                when (eval.action) {
                                    DriftCorrectionAction.SEEK -> {
                                        currentlyAdjustingSpeed = false
                                        playbackController.setRoomPlaybackSpeed(1.0f)
                                        playbackController.applySyncSeek(targetPos)
                                    }
                                    DriftCorrectionAction.SPEED_UP,
                                    DriftCorrectionAction.SLOW_DOWN -> {
                                        currentlyAdjustingSpeed = true
                                        playbackController.setRoomPlaybackSpeed(eval.recommendedSpeed)
                                    }
                                    DriftCorrectionAction.NONE -> {
                                        if (currentlyAdjustingSpeed) {
                                            currentlyAdjustingSpeed = false
                                            playbackController.setRoomPlaybackSpeed(1.0f)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                delay(150L)
            }
        }
    }

    private fun attemptClaimHostAfterDropout(
        code: String,
        expectedOldHostUid: String,
        selfUid: String,
        selfName: String
    ) {
        val metaRef = db?.getReference("rooms")?.child(code)?.child("meta") ?: return
        metaRef.runTransaction(object : Transaction.Handler {
            override fun doTransaction(currentData: MutableData): Transaction.Result {
                val curHost = currentData.child("hostUid").getValue(String::class.java)
                if (curHost != expectedOldHostUid) return Transaction.abort()
                currentData.child("hostUid").value = selfUid
                currentData.child("hostName").value = selfName
                currentData.child("hostLastSeenMs").value = ServerValue.TIMESTAMP
                return Transaction.success(currentData)
            }

            override fun onComplete(error: DatabaseError?, committed: Boolean, currentData: DataSnapshot?) = Unit
        })
    }

    private fun updateSelfMemberStatus(
        roomCode: String,
        uid: String,
        status: RoomMemberStatus,
        readyGen: Long
    ) {
        if (roomCode.isBlank() || uid.isBlank()) return
        db?.getReference("rooms")?.child(roomCode)?.child("members")?.child(uid)?.updateChildren(
            mapOf(
                "status" to status.name,
                "readyGen" to readyGen,
                "lastSeenMs" to ServerValue.TIMESTAMP,
                "isOnline" to true
            )
        )
    }

    private suspend fun claimNewRoomTransaction(
        roomRef: DatabaseReference,
        payload: Map<String, Any?>
    ): Boolean = suspendCancellableCoroutine { cont ->
        roomRef.runTransaction(object : Transaction.Handler {
            override fun doTransaction(currentData: MutableData): Transaction.Result {
                if (currentData.value != null) return Transaction.abort()
                currentData.value = payload
                return Transaction.success(currentData)
            }

            override fun onComplete(error: DatabaseError?, committed: Boolean, currentData: DataSnapshot?) {
                if (cont.isActive) cont.resume(error == null && committed)
            }
        })
    }

    // ── Track & Snapshot Mapping Helpers ───────────────────────────────────────

    private suspend fun resolveOrSearchVideoId(song: Song, existing: String?): String {
        if (!existing.isNullOrBlank() && existing.length == 11) return existing
        val key = "${song.title.lowercase()}|${song.artist.lowercase()}"
        localPrefetchCache[key]?.let { return it }
        val found = runCatching {
            ytMusicClient.findVideoId(song.title, song.artist)
        }.getOrNull().orEmpty()
        if (found.length == 11) {
            localPrefetchCache[key] = found
        }
        return found
    }

    private fun buildListenTrack(
        song: Song,
        videoId: String?,
        uid: String,
        userName: String
    ): ListenTrack {
        val vid = videoId?.takeIf { it.length == 11 }.orEmpty()
        val key = if (vid.isNotBlank()) "yt:$vid" else "meta:${song.title.lowercase()}|${song.artist.lowercase()}"
        return ListenTrack(
            trackKey = key,
            videoId = vid,
            title = song.title,
            artist = song.artist,
            album = song.album,
            durationMs = song.durationMs,
            artworkUrl = song.artworkUri,
            addedByUid = uid,
            addedByName = userName
        )
    }

    private fun songFromTrack(track: ListenTrack): Song {
        val keyHash = abs(track.trackKey.ifBlank { "${track.title}|${track.artist}" }.hashCode().toLong())
            .coerceAtLeast(1000L)
        val vid = track.videoId
        return Song(
            id = -keyHash,
            title = track.title.ifBlank { "Track" },
            artist = track.artist.ifBlank { "Unknown Artist" },
            album = track.album.ifBlank { "YouTube Music" },
            albumArtist = track.artist.ifBlank { "Unknown Artist" },
            albumId = -keyHash,
            genre = "",
            year = 0,
            trackNumber = 0,
            durationMs = track.durationMs,
            contentUri = if (vid.length == 11) SourceManager.lazyStreamUri(vid) else "",
            artworkUri = track.artworkUrl,
            filePath = if (vid.length == 11) "ytmusic://$vid" else "",
            folderPath = if (vid.length == 11) "ytmusic://$vid" else "",
            folderName = "Listen Together",
            fileSizeBytes = 0L,
            dateAddedSec = System.currentTimeMillis() / 1000L,
            codec = "OPUS",
            bitrateKbps = 128,
            sampleRateHz = 48000,
            bitDepth = 16,
            isLossless = false
        )
    }

    private fun ListenTrack.toMap(): Map<String, Any?> = mapOf(
        "trackKey" to trackKey,
        "videoId" to videoId,
        "title" to title,
        "artist" to artist,
        "album" to album,
        "durationMs" to durationMs,
        "artworkUrl" to artworkUrl,
        "addedByUid" to addedByUid,
        "addedByName" to addedByName
    )

    private fun DataSnapshot.asLong(key: String, default: Long = 0L): Long =
        (child(key).value as? Number)?.toLong() ?: default

    private fun DataSnapshot.asBool(key: String, default: Boolean = false): Boolean =
        child(key).getValue(Boolean::class.java) ?: default

    companion object {
        const val ROOM_CHAT_TTL_MS = 24L * 60 * 60 * 1000L // 24 hours
    }

    private fun DataSnapshot.asString(key: String, default: String = ""): String =
        child(key).getValue(String::class.java) ?: default

    private fun parseMeta(code: String, s: DataSnapshot): RoomMeta = RoomMeta(
        roomCode = code,
        roomName = s.asString("roomName"),
        hostUid = s.asString("hostUid"),
        hostName = s.asString("hostName", "Host"),
        requireApproval = s.asBool("requireApproval", true),
        syncStartEnabled = s.asBool("syncStartEnabled", true),
        createdAt = s.asLong("createdAt"),
        hostLastSeenMs = s.asLong("hostLastSeenMs")
    )

    private fun parseTrack(s: DataSnapshot): ListenTrack? {
        if (!s.exists()) return null
        val title = s.asString("title")
        if (title.isBlank()) return null
        return ListenTrack(
            trackKey = s.asString("trackKey"),
            videoId = s.asString("videoId"),
            title = title,
            artist = s.asString("artist", "Unknown Artist"),
            album = s.asString("album"),
            durationMs = s.asLong("durationMs"),
            artworkUrl = s.child("artworkUrl").getValue(String::class.java),
            addedByUid = s.asString("addedByUid"),
            addedByName = s.asString("addedByName")
        )
    }

    private fun parsePlayback(s: DataSnapshot): RoomPlaybackState {
        val syncStr = s.asString("syncState", SyncStartState.IDLE.name)
        val syncState = runCatching { SyncStartState.valueOf(syncStr) }.getOrDefault(SyncStartState.IDLE)
        return RoomPlaybackState(
            track = parseTrack(s.child("track")),
            isPlaying = s.asBool("isPlaying", false),
            positionMs = s.asLong("positionMs", 0L),
            anchorServerTimeMs = s.asLong("anchorServerTimeMs", 0L),
            syncState = syncState,
            syncStartAtServerMs = s.asLong("syncStartAtServerMs", 0L),
            syncGeneration = s.asLong("syncGeneration", 0L)
        )
    }

    private fun parseMember(s: DataSnapshot): RoomMember? {
        val uid = s.key ?: s.asString("uid").takeIf { it.isNotBlank() } ?: return null
        val statusStr = s.asString("status", RoomMemberStatus.READY.name)
        val status = runCatching { RoomMemberStatus.valueOf(statusStr) }.getOrDefault(RoomMemberStatus.READY)
        return RoomMember(
            uid = uid,
            friendId = s.asString("friendId"),
            name = s.asString("name", "Listener"),
            avatar = s.asString("avatar"),
            joinedAt = s.asLong("joinedAt"),
            lastSeenMs = s.asLong("lastSeenMs"),
            status = status,
            readyGen = s.asLong("readyGen"),
            isOnline = s.asBool("isOnline", true)
        )
    }

    private fun parseJoinRequest(s: DataSnapshot): JoinRequest? {
        val uid = s.key ?: s.asString("uid").takeIf { it.isNotBlank() } ?: return null
        val statusStr = s.asString("status", JoinRequestStatus.PENDING.name)
        val status = runCatching { JoinRequestStatus.valueOf(statusStr) }.getOrDefault(JoinRequestStatus.PENDING)
        return JoinRequest(
            uid = uid,
            name = s.asString("name", "Listener"),
            avatar = s.asString("avatar"),
            requestedAt = s.asLong("requestedAt"),
            status = status
        )
    }

    private fun parseMessage(s: DataSnapshot): RoomMessage? {
        val id = s.key ?: s.asString("id").takeIf { it.isNotBlank() } ?: return null
        val uid = s.asString("senderUid")
        if (uid.isBlank()) return null
        val text = s.asString("text")
        val attached = if (s.child("attachedTrack").exists()) parseTrack(s.child("attachedTrack")) else null
        if (text.isBlank() && attached == null) return null
        val mUids = s.child("mentionedUids").children.mapNotNull { it.getValue(String::class.java) }
        val mNames = s.child("mentionedNames").children.mapNotNull { it.getValue(String::class.java) }
        return RoomMessage(
            id = id,
            senderUid = uid,
            senderFriendId = s.asString("senderFriendId"),
            senderName = s.asString("senderName", "Listener"),
            senderAvatar = s.asString("senderAvatar"),
            text = text,
            mentionedUids = mUids,
            mentionedNames = mNames,
            replyToId = s.asString("replyToId"),
            replyToSenderName = s.asString("replyToSenderName"),
            replyToSenderUid = s.asString("replyToSenderUid"),
            replyToText = s.asString("replyToText"),
            attachedTrack = attached,
            createdAt = s.asLong("createdAt")
        )
    }

    private fun parseSuggestion(s: DataSnapshot): TrackSuggestion? {
        val id = s.key ?: s.asString("id").takeIf { it.isNotBlank() } ?: return null
        val track = parseTrack(s.child("track")) ?: return null
        val statusStr = s.asString("status", SuggestionStatus.PENDING.name)
        val status = runCatching { SuggestionStatus.valueOf(statusStr) }.getOrDefault(SuggestionStatus.PENDING)
        return TrackSuggestion(
            id = id,
            track = track,
            suggestedByUid = s.asString("suggestedByUid"),
            suggestedByName = s.asString("suggestedByName", "Guest"),
            createdAt = s.asLong("createdAt"),
            status = status
        )
    }
}
