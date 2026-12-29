package com.nivak.player.data.social

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import com.nivak.player.data.preferences.SettingsDataStore
import com.nivak.player.data.ytmusic.YtMusicAuthStore
import com.nivak.player.data.ytmusic.YtMusicSession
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
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SocialManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsDataStore: SettingsDataStore,
    private val ytMusicAuthStore: YtMusicAuthStore,
    private val playbackController: PlaybackController
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(SocialUiState())
    val uiState: StateFlow<SocialUiState> = _uiState.asStateFlow()

    private var db: FirebaseDatabase? = null
    private var auth: FirebaseAuth? = null
    private var connectedListener: ValueEventListener? = null
    private var serverOffsetListener: ValueEventListener? = null
    private var requestsListener: ValueEventListener? = null
    private var sentRequestsListener: ValueEventListener? = null
    private var friendsListListener: ValueEventListener? = null
    private var invitesListener: ValueEventListener? = null
    private val friendProfileListeners = mutableMapOf<String, Pair<DatabaseReference, ValueEventListener>>()
    private val friendProfilesMap = mutableMapOf<String, SocialUserProfile>()

    private var attachedForFriendId: String = ""
    private var currentAccountHash: String = ""
    private var lastSyncedPresenceKey: String = ""
    private var isConnectedToRtdb: Boolean = false
    private var identitySyncJob: Job? = null
    private var nowPlayingDebounceJob: Job? = null
    private var tickerJob: Job? = null
    private var lastInviteSentAtMs: Long = 0L

    init {
        observeIdentityAndSettings()
        observePlaybackForNowPlaying()
        startInviteAndCooldownTicker()
    }

    fun serverNowMs(): Long = System.currentTimeMillis() + _uiState.value.serverTimeOffsetMs

    private fun ensureFirebaseReady(): Boolean {
        val ok = runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)
        _uiState.update { it.copy(firebaseConfigured = ok) }
        if (!ok) return false
        if (db == null) {
            db = FirebaseDatabase.getInstance()
            auth = FirebaseAuth.getInstance()
            attachConnectedObserver()
        }
        return true
    }

    private suspend fun ensureAnonymousUid(): String? {
        if (!ensureFirebaseReady()) return null
        val firebaseAuth = auth ?: return null
        val existing = firebaseAuth.currentUser?.uid
        if (!existing.isNullOrBlank()) return existing
        return runCatching { firebaseAuth.signInAnonymously().await().user?.uid }.getOrNull()
    }

    private fun attachConnectedObserver() {
        val database = db ?: return
        connectedListener?.let { database.getReference(".info/connected").removeEventListener(it) }
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val connected = snapshot.getValue(Boolean::class.java) == true
                isConnectedToRtdb = connected
                if (connected) {
                    schedulePresenceSync(force = true)
                } else {
                    _uiState.update { st ->
                        st.copy(
                            effectiveStatus = computeEffectiveStatus(st.preferredStatus, false)
                        )
                    }
                }
            }

            override fun onCancelled(error: DatabaseError) = Unit
        }
        connectedListener = listener
        database.getReference(".info/connected").addValueEventListener(listener)

        serverOffsetListener?.let { database.getReference(".info/serverTimeOffset").removeEventListener(it) }
        val offListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val off = (snapshot.value as? Number)?.toLong() ?: 0L
                _uiState.update { it.copy(serverTimeOffsetMs = off) }
            }
            override fun onCancelled(error: DatabaseError) = Unit
        }
        serverOffsetListener = offListener
        database.getReference(".info/serverTimeOffset").addValueEventListener(offListener)
    }

    private fun startInviteAndCooldownTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                val st = _uiState.value
                val nowLocal = System.currentTimeMillis()
                val cooldown = RoomInvitePolicy.remainingCooldownMs(lastInviteSentAtMs, nowLocal)
                if (cooldown != st.inviteCooldownRemainingMs) {
                    _uiState.update { it.copy(inviteCooldownRemainingMs = cooldown) }
                }

                if (st.pendingRoomInvites.isNotEmpty() && st.selfFriendId.isNotBlank()) {
                    val nowServer = serverNowMs()
                    val expired = st.pendingRoomInvites.filter { RoomInvitePolicy.isExpired(it, nowServer) }
                    if (expired.isNotEmpty()) {
                        expired.forEach { inv ->
                            db?.getReference("roomInvites")?.child(st.selfFriendId)?.child(inv.id)?.removeValue()
                        }
                        _uiState.update { cur ->
                            cur.copy(
                                pendingRoomInvites = cur.pendingRoomInvites.filterNot {
                                    RoomInvitePolicy.isExpired(it, nowServer)
                                }
                            )
                        }
                    }
                }
                delay(if (cooldown > 0L || st.pendingRoomInvites.isNotEmpty()) 1_000L else 5_000L)
            }
        }
    }

    private fun observeIdentityAndSettings() {
        scope.launch {
            combine(
                settingsDataStore.settings,
                ytMusicAuthStore.session
            ) { settings, ytSession -> settings to ytSession }
                .collectLatest { (settings, ytSession) ->
                    val status = FriendPresenceStatus.fromString(settings.socialStatusMode)
                    val displayName = settings.socialDisplayName
                        .ifBlank { ytSession.accountName }
                        .ifBlank { settings.listenTogetherDisplayName }
                        .ifBlank { settings.userName }
                        .ifBlank { "Listener" }
                    val avatar = settings.socialAvatar
                        .ifBlank { settings.listenTogetherAvatar }
                        .ifBlank { ytSession.accountAvatarUrl.orEmpty() }

                    _uiState.update {
                        it.copy(
                            isYtSignedIn = ytSession.isSignedIn,
                            selfDisplayName = displayName,
                            selfAvatar = avatar,
                            preferredStatus = status,
                            effectiveStatus = computeEffectiveStatus(status, isConnectedToRtdb)
                        )
                    }

                    if (ytSession.isSignedIn) {
                        val accountKey = resolveStableAccountKey(ytSession)
                        if (accountKey != null) {
                            syncDeterministicFriendIdentity(accountKey, displayName, avatar, status)
                        }
                    } else if (settings.socialFriendId.isNotBlank() && attachedForFriendId != settings.socialFriendId) {
                        val cachedId = settings.socialFriendId
                        scope.launch {
                            val uid = ensureAnonymousUid() ?: return@launch
                            _uiState.update {
                                it.copy(
                                    selfFriendId = it.selfFriendId.ifBlank { cachedId },
                                    selfUid = uid
                                )
                            }
                            syncPresenceAwait()
                            attachSocialListeners(cachedId)
                        }
                    } else {
                        schedulePresenceSync(force = false)
                    }
                }
        }
    }

    private fun observePlaybackForNowPlaying() {
        scope.launch {
            combine(
                playbackController.uiState,
                playbackController.activePlaybackContext
            ) { playUi, ctx -> playUi to ctx }
                .collectLatest { (playUi, ctx) ->
                    nowPlayingDebounceJob?.cancel()
                    nowPlayingDebounceJob = scope.launch {
                        delay(350L)
                        syncNowPlayingFromPlayback(playUi.currentSong, playUi.isPlaying, ctx)
                    }
                }
        }
    }

    private fun resolveStableAccountKey(session: YtMusicSession): String? {
        return session.accountHandle.trim().takeIf { it.isNotBlank() }
            ?: session.dataSyncId?.substringBefore("||")?.trim()?.takeIf { it.isNotBlank() }
            ?: session.pageId?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun syncDeterministicFriendIdentity(
        accountKey: String,
        displayName: String,
        avatar: String,
        status: FriendPresenceStatus
    ) {
        val hash = FriendIdHelper.accountHash(accountKey)
        if (hash == currentAccountHash && _uiState.value.selfFriendId.isNotBlank()) {
            schedulePresenceSync(force = false)
            return
        }
        currentAccountHash = hash
        identitySyncJob?.cancel()
        identitySyncJob = scope.launch {
            val uid = ensureAnonymousUid() ?: return@launch
            val database = db ?: return@launch

            val mapRef = database.getReference("accountIds").child(hash)
            val existingMapped = runCatching { mapRef.child("friendId").get().await().getValue(String::class.java) }.getOrNull()

            var resolvedId = existingMapped?.takeIf { FriendIdHelper.isValidFriendId(it) }
            if (resolvedId == null) {
                for (attempt in 0 until 12) {
                    val candidate = FriendIdHelper.deriveCandidateId(accountKey, attempt)
                    val userSnap = runCatching {
                        database.getReference("users").child(candidate).get().await()
                    }.getOrNull()
                    val existingHash = userSnap?.child("accountHash")?.getValue(String::class.java)
                    if (userSnap == null || !userSnap.exists() || existingHash == hash) {
                        resolvedId = candidate
                        break
                    }
                }
                val finalId = resolvedId ?: FriendIdHelper.deriveCandidateId(accountKey, 0)
                resolvedId = finalId
                runCatching {
                    mapRef.setValue(
                        mapOf(
                            "friendId" to finalId,
                            "ownerUid" to uid,
                            "createdAtMs" to ServerValue.TIMESTAMP
                        )
                    ).await()
                }
            }

            settingsDataStore.setSocialFriendId(resolvedId)
            _uiState.update {
                it.copy(
                    selfFriendId = resolvedId,
                    selfUid = uid,
                    selfDisplayName = displayName,
                    selfAvatar = avatar,
                    preferredStatus = status
                )
            }
            // Write and await users/{resolvedId}/ownerUid BEFORE attaching listeners so RTDB rules pass immediately
            syncPresenceAwait()
            attachSocialListeners(resolvedId)
        }
    }

    private fun attachSocialListeners(friendId: String) {
        if (friendId.isBlank() || attachedForFriendId == friendId) return
        val database = db ?: return
        detachSocialListeners()
        attachedForFriendId = friendId

        val reqRef = database.getReference("friendRequests").child(friendId)
        val reqListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = snapshot.children.mapNotNull { parseFriendRequest(it) }
                    .sortedByDescending { it.createdAtMs }
                _uiState.update { it.copy(incomingRequests = list) }
            }
            override fun onCancelled(error: DatabaseError) {
                if (error.code == DatabaseError.PERMISSION_DENIED) {
                    _uiState.update { it.copy(errorMessage = "Could not sync incoming requests: check Firebase Realtime Database rules.") }
                }
            }
        }
        requestsListener = reqListener
        reqRef.addValueEventListener(reqListener)

        val sentRef = database.getReference("sentFriendRequests").child(friendId)
        val sentListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = snapshot.children.mapNotNull { parseOutgoingFriendRequest(it) }
                    .sortedByDescending { it.createdAtMs }
                _uiState.update {
                    it.copy(
                        outgoingRequests = list,
                        outgoingRequestIds = list.map { r -> r.targetFriendId }.toSet()
                    )
                }
            }
            override fun onCancelled(error: DatabaseError) = Unit
        }
        sentRequestsListener = sentListener
        sentRef.addValueEventListener(sentListener)

        val frRef = database.getReference("friends").child(friendId)
        val frListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val friendIds = snapshot.children.mapNotNull { child ->
                    if (child.getValue(Boolean::class.java) == true) child.key else null
                }.toSet()
                reconcileFriendProfileListeners(friendIds)
            }
            override fun onCancelled(error: DatabaseError) = Unit
        }
        friendsListListener = frListener
        frRef.addValueEventListener(frListener)

        val invRef = database.getReference("roomInvites").child(friendId)
        val invListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val now = serverNowMs()
                val parsed = snapshot.children.mapNotNull { parseRoomInvite(it) }
                parsed.filter { RoomInvitePolicy.isExpired(it, now) }.forEach { stale ->
                    invRef.child(stale.id).removeValue()
                }
                val active = parsed.filterNot { RoomInvitePolicy.isExpired(it, now) }
                    .sortedByDescending { it.createdAtMs }
                _uiState.update { it.copy(pendingRoomInvites = active) }
            }
            override fun onCancelled(error: DatabaseError) = Unit
        }
        invitesListener = invListener
        invRef.addValueEventListener(invListener)
    }

    private fun reconcileFriendProfileListeners(friendIds: Set<String>) {
        val database = db ?: return
        val removed = friendProfileListeners.keys - friendIds
        removed.forEach { fid ->
            friendProfileListeners.remove(fid)?.let { (ref, l) -> ref.removeEventListener(l) }
            friendProfilesMap.remove(fid)
        }
        friendIds.forEach { fid ->
            if (!friendProfileListeners.containsKey(fid)) {
                val ref = database.getReference("users").child(fid)
                val listener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        val profile = parseUserProfile(snapshot)
                        if (profile != null) {
                            friendProfilesMap[fid] = profile
                        } else {
                            friendProfilesMap.remove(fid)
                        }
                        emitSortedFriends()
                    }
                    override fun onCancelled(error: DatabaseError) = Unit
                }
                friendProfileListeners[fid] = ref to listener
                ref.addValueEventListener(listener)
            }
        }
        emitSortedFriends()
    }

    private fun emitSortedFriends() {
        val sorted = friendProfilesMap.values.sortedWith(
            compareBy<SocialUserProfile> {
                when (it.effectiveStatus) {
                    FriendPresenceStatus.ONLINE -> 0
                    FriendPresenceStatus.DND -> 1
                    FriendPresenceStatus.OFFLINE -> 2
                    FriendPresenceStatus.INVISIBLE -> 3
                }
            }.thenBy { it.displayName.lowercase() }
        )
        _uiState.update { it.copy(friends = sorted) }
    }

    private fun detachSocialListeners() {
        val database = db
        attachedForFriendId.takeIf { it.isNotBlank() }?.let { fid ->
            if (database != null) {
                requestsListener?.let { database.getReference("friendRequests").child(fid).removeEventListener(it) }
                sentRequestsListener?.let { database.getReference("sentFriendRequests").child(fid).removeEventListener(it) }
                friendsListListener?.let { database.getReference("friends").child(fid).removeEventListener(it) }
                invitesListener?.let { database.getReference("roomInvites").child(fid).removeEventListener(it) }
            }
        }
        requestsListener = null
        sentRequestsListener = null
        friendsListListener = null
        invitesListener = null
        friendProfileListeners.values.forEach { (ref, l) -> ref.removeEventListener(l) }
        friendProfileListeners.clear()
        friendProfilesMap.clear()
        attachedForFriendId = ""
    }

    fun selectFriendsTab(tab: SocialFriendsTab) {
        _uiState.update { it.copy(selectedFriendsTab = tab) }
    }

    private suspend fun syncPresenceAwait() {
        val st = _uiState.value
        val fid = st.selfFriendId
        if (fid.isBlank() || !ensureFirebaseReady()) return
        val database = db ?: return
        val uid = auth?.currentUser?.uid ?: st.selfUid
        if (uid.isBlank()) return
        val ref = database.getReference("users").child(fid)
        val hideRoom = st.preferredStatus == FriendPresenceStatus.INVISIBLE
        val payload = buildMap<String, Any?> {
            put("friendId", fid)
            put("ownerUid", uid)
            if (currentAccountHash.isNotBlank()) put("accountHash", currentAccountHash)
            put("displayName", st.selfDisplayName.ifBlank { "Listener" })
            put("avatar", st.selfAvatar)
            put("status", st.preferredStatus.name)
            put("isConnected", st.preferredStatus != FriendPresenceStatus.INVISIBLE && st.preferredStatus != FriendPresenceStatus.OFFLINE && isConnectedToRtdb)
            put("activeRoomCode", if (hideRoom) "" else st.myActiveRoomCode)
            put("activeRoomName", if (hideRoom) "" else st.myActiveRoomName)
            put("lastSeenMs", ServerValue.TIMESTAMP)
        }
        lastSyncedPresenceKey = "${fid}|${uid}|${st.selfDisplayName}|${st.selfAvatar.take(40)}|${st.preferredStatus}|${st.myActiveRoomCode}|${st.myActiveRoomName}|$isConnectedToRtdb"
        runCatching { ref.updateChildren(payload).await() }
        if (st.preferredStatus == FriendPresenceStatus.INVISIBLE) {
            runCatching { ref.child("nowPlaying").removeValue() }
        }
        runCatching {
            ref.onDisconnect().updateChildren(
                mapOf(
                    "isConnected" to false,
                    "lastSeenMs" to ServerValue.TIMESTAMP,
                    "nowPlaying" to null,
                    "activeRoomCode" to "",
                    "activeRoomName" to ""
                )
            )
        }
    }

    fun updateSelfProfile(displayName: String, avatar: String) {
        val clean = displayName.trim().take(28).ifBlank { "Listener" }
        scope.launch {
            settingsDataStore.setSocialProfile(clean, avatar)
            schedulePresenceSync(force = true)
        }
    }

    fun setStatusMode(status: FriendPresenceStatus) {
        scope.launch {
            settingsDataStore.setSocialStatusMode(status.name)
            _uiState.update {
                it.copy(
                    preferredStatus = status,
                    effectiveStatus = computeEffectiveStatus(status, isConnectedToRtdb)
                )
            }
            schedulePresenceSync(force = true)
        }
    }

    fun updateSelfActiveRoom(roomCode: String, roomName: String) {
        _uiState.update {
            it.copy(
                myActiveRoomCode = roomCode.trim(),
                myActiveRoomName = roomName.trim()
            )
        }
        schedulePresenceSync(force = true)
    }

    private fun syncNowPlayingFromPlayback(
        song: Song?,
        isPlaying: Boolean,
        ctx: PlaybackController.PlaybackContextInfo
    ) {
        val st = _uiState.value
        val fid = st.selfFriendId
        if (fid.isBlank() || !ensureFirebaseReady()) return
        val database = db ?: return
        val userRef = database.getReference("users").child(fid)

        val npMap: Map<String, Any?>? = if (song != null && isPlaying && st.preferredStatus != FriendPresenceStatus.INVISIBLE && st.myActiveRoomCode.isBlank()) {
            val vid = playbackController.resolveVideoIdForRoom(song).orEmpty()
            val trackKey = if (vid.length == 11) "yt:$vid" else "track:${song.title}|${song.artist}"
            mapOf(
                "trackKey" to trackKey,
                "videoId" to vid,
                "title" to song.title,
                "artist" to song.artist,
                "album" to song.album,
                "contextType" to ctx.contextType,
                "contextTitle" to ctx.contextTitle.ifBlank { if (ctx.contextType == "ALBUM") song.album else "" },
                "artworkUrl" to song.artworkUri,
                "updatedAtMs" to ServerValue.TIMESTAMP
            )
        } else {
            null
        }
        userRef.child("nowPlaying").setValue(npMap)
    }

    private fun schedulePresenceSync(force: Boolean) {
        val st = _uiState.value
        val fid = st.selfFriendId
        if (fid.isBlank() || !ensureFirebaseReady()) return
        val database = db ?: return
        val uid = auth?.currentUser?.uid ?: st.selfUid
        if (uid.isBlank()) return

        val key = "${fid}|${uid}|${st.selfDisplayName}|${st.selfAvatar.take(40)}|${st.preferredStatus}|${st.myActiveRoomCode}|${st.myActiveRoomName}|$isConnectedToRtdb"
        if (!force && key == lastSyncedPresenceKey) return
        lastSyncedPresenceKey = key

        val ref = database.getReference("users").child(fid)
        val hideRoom = st.preferredStatus == FriendPresenceStatus.INVISIBLE
        val payload = buildMap<String, Any?> {
            put("friendId", fid)
            put("ownerUid", uid)
            if (currentAccountHash.isNotBlank()) put("accountHash", currentAccountHash)
            put("displayName", st.selfDisplayName.ifBlank { "Listener" })
            put("avatar", st.selfAvatar)
            put("status", st.preferredStatus.name)
            put("isConnected", st.preferredStatus != FriendPresenceStatus.INVISIBLE && st.preferredStatus != FriendPresenceStatus.OFFLINE && isConnectedToRtdb)
            put("activeRoomCode", if (hideRoom) "" else st.myActiveRoomCode)
            put("activeRoomName", if (hideRoom) "" else st.myActiveRoomName)
            put("lastSeenMs", ServerValue.TIMESTAMP)
        }
        ref.updateChildren(payload)

        if (st.preferredStatus == FriendPresenceStatus.INVISIBLE) {
            ref.child("nowPlaying").removeValue()
        }

        ref.onDisconnect().updateChildren(
            mapOf(
                "isConnected" to false,
                "lastSeenMs" to ServerValue.TIMESTAMP,
                "nowPlaying" to null,
                "activeRoomCode" to "",
                "activeRoomName" to ""
            )
        )
    }

    fun searchUserByFriendId(rawQuery: String) {
        val normalized = FriendIdHelper.normalizeInput(rawQuery)
        if (!FriendIdHelper.isValidFriendId(normalized)) {
            _uiState.update {
                it.copy(
                    searchResult = null,
                    isSearching = false,
                    searchError = "Enter a valid 9-digit Friend ID."
                )
            }
            return
        }
        if (normalized == _uiState.value.selfFriendId) {
            _uiState.update {
                it.copy(searchResult = null, isSearching = false, searchError = "That is your own Friend ID.")
            }
            return
        }
        scope.launch {
            _uiState.update { it.copy(isSearching = true, searchError = null, searchResult = null) }
            val uid = ensureAnonymousUid()
            val database = db
            if (uid == null || database == null) {
                _uiState.update {
                    it.copy(isSearching = false, searchError = "Connect to Firebase to search users.")
                }
                return@launch
            }
            val snap = runCatching { database.getReference("users").child(normalized).get().await() }.getOrNull()
            val profile = snap?.let { parseUserProfile(it) }
            if (profile == null) {
                _uiState.update {
                    it.copy(isSearching = false, searchResult = null, searchError = "No user found with ID $normalized.")
                }
            } else {
                _uiState.update {
                    it.copy(isSearching = false, searchResult = profile, searchError = null)
                }
            }
        }
    }

    fun clearSearch() {
        _uiState.update { it.copy(searchResult = null, searchError = null, isSearching = false) }
    }

    fun sendFriendRequest(targetFriendId: String, targetUser: SocialUserProfile? = null) {
        val st = _uiState.value
        val selfId = st.selfFriendId
        if (!FriendIdHelper.isValidFriendId(selfId)) {
            _uiState.update { it.copy(errorMessage = "Sign in with Google to activate your 9-digit ID before adding friends.") }
            return
        }
        if (!FriendIdHelper.isValidFriendId(targetFriendId) || targetFriendId == selfId) return
        if (st.friends.any { it.friendId == targetFriendId }) {
            _uiState.update { it.copy(statusBanner = "Already friends!") }
            return
        }
        scope.launch {
            val uid = ensureAnonymousUid() ?: return@launch
            val database = db ?: return@launch
            syncPresenceAwait()
            val resolvedTarget = targetUser ?: runCatching {
                database.getReference("users").child(targetFriendId).get().await()
            }.getOrNull()?.let { parseUserProfile(it) }
            val incomingPayload = mapOf(
                "fromFriendId" to selfId,
                "fromUid" to uid,
                "fromName" to st.selfDisplayName.ifBlank { "Listener" },
                "fromAvatar" to st.selfAvatar,
                "createdAtMs" to ServerValue.TIMESTAMP
            )
            val outgoingPayload = mapOf(
                "targetFriendId" to targetFriendId,
                "targetUid" to (resolvedTarget?.ownerUid ?: ""),
                "targetName" to (resolvedTarget?.displayName ?: "User $targetFriendId"),
                "targetAvatar" to (resolvedTarget?.avatar ?: ""),
                "createdAtMs" to ServerValue.TIMESTAMP
            )
            val updates = mapOf(
                "friendRequests/$targetFriendId/$selfId" to incomingPayload,
                "sentFriendRequests/$selfId/$targetFriendId" to outgoingPayload
            )
            database.reference.updateChildren(updates)
                .addOnSuccessListener {
                    _uiState.update {
                        it.copy(
                            outgoingRequestIds = it.outgoingRequestIds + targetFriendId,
                            statusBanner = "Friend request sent (check Pending)"
                        )
                    }
                }
                .addOnFailureListener { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "Failed to send request.") }
                }
        }
    }

    fun acceptFriendRequest(request: FriendRequestRecord) {
        val selfId = _uiState.value.selfFriendId
        if (selfId.isBlank() || request.fromFriendId.isBlank()) return
        scope.launch {
            ensureAnonymousUid() ?: return@launch
            val database = db ?: return@launch
            syncPresenceAwait()
            val updates = mapOf(
                "friends/$selfId/${request.fromFriendId}" to true,
                "friends/${request.fromFriendId}/$selfId" to true,
                "friendRequests/$selfId/${request.fromFriendId}" to null,
                "sentFriendRequests/${request.fromFriendId}/$selfId" to null
            )
            database.reference.updateChildren(updates)
                .addOnSuccessListener {
                    _uiState.update { it.copy(statusBanner = "${request.fromName} added to Friends") }
                }
                .addOnFailureListener { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "Could not accept request.") }
                }
        }
    }

    fun declineFriendRequest(fromFriendId: String) {
        val selfId = _uiState.value.selfFriendId
        if (selfId.isBlank() || fromFriendId.isBlank()) return
        db?.reference?.updateChildren(
            mapOf(
                "friendRequests/$selfId/$fromFriendId" to null,
                "sentFriendRequests/$fromFriendId/$selfId" to null
            )
        )
    }

    fun cancelOutgoingFriendRequest(targetFriendId: String) {
        val selfId = _uiState.value.selfFriendId
        if (selfId.isBlank() || targetFriendId.isBlank()) return
        db?.reference?.updateChildren(
            mapOf(
                "sentFriendRequests/$selfId/$targetFriendId" to null,
                "friendRequests/$targetFriendId/$selfId" to null
            )
        )
    }

    suspend fun lookupProfileByFriendIdOrUid(
        friendId: String,
        ownerUid: String,
        fallbackName: String,
        fallbackAvatar: String
    ): SocialUserProfile? {
        if (!ensureFirebaseReady()) return null
        val database = db ?: return null
        if (FriendIdHelper.isValidFriendId(friendId)) {
            val snap = runCatching { database.getReference("users").child(friendId).get().await() }.getOrNull()
            snap?.let { parseUserProfile(it) }?.let { return it }
        }
        if (ownerUid.isNotBlank()) {
            val qSnap = runCatching {
                database.getReference("users").orderByChild("ownerUid").equalTo(ownerUid).limitToFirst(1).get().await()
            }.getOrNull()
            val first = qSnap?.children?.firstOrNull()?.let { parseUserProfile(it) }
            if (first != null) return first
        }
        return SocialUserProfile(
            friendId = friendId,
            ownerUid = ownerUid,
            displayName = fallbackName.ifBlank { "Listener" },
            avatar = fallbackAvatar,
            status = FriendPresenceStatus.ONLINE,
            isConnected = true
        )
    }

    fun removeFriend(friendId: String) {
        val selfId = _uiState.value.selfFriendId
        if (selfId.isBlank() || friendId.isBlank()) return
        db?.reference?.updateChildren(
            mapOf(
                "friends/$selfId/$friendId" to null,
                "friends/$friendId/$selfId" to null
            )
        )
    }

    fun sendRoomInvite(
        targetFriend: SocialUserProfile,
        roomCode: String,
        roomName: String
    ): Result<Unit> {
        val st = _uiState.value
        val selfId = st.selfFriendId.ifBlank { "000000000" }
        val nowLocal = System.currentTimeMillis()
        val cooldownRem = RoomInvitePolicy.remainingCooldownMs(lastInviteSentAtMs, nowLocal)
        if (cooldownRem > 0L) {
            val sec = ((cooldownRem + 999L) / 1000L).coerceAtLeast(1L)
            return Result.failure(IllegalStateException("Invite cooldown: wait ${sec}s before sending another invite."))
        }
        if (targetFriend.effectiveStatus == FriendPresenceStatus.DND) {
            return Result.failure(IllegalStateException("${targetFriend.displayName} is in Do Not Disturb mode."))
        }
        if (targetFriend.isInAnotherRoomVisible) {
            return Result.failure(IllegalStateException("${targetFriend.displayName} is already in another room."))
        }
        val database = db ?: return Result.failure(IllegalStateException("Firebase not configured."))
        val inviteRef = database.getReference("roomInvites").child(targetFriend.friendId).push()
        val inviteId = inviteRef.key ?: return Result.failure(IllegalStateException("Failed to create invite."))
        lastInviteSentAtMs = nowLocal
        _uiState.update { it.copy(inviteCooldownRemainingMs = RoomInvitePolicy.INVITE_COOLDOWN_MS) }
        inviteRef.setValue(
            mapOf(
                "id" to inviteId,
                "roomCode" to roomCode,
                "roomName" to roomName,
                "fromFriendId" to selfId,
                "fromName" to st.selfDisplayName.ifBlank { "Host" },
                "fromAvatar" to st.selfAvatar,
                "createdAtMs" to ServerValue.TIMESTAMP
            )
        )
        return Result.success(Unit)
    }

    fun clearRoomInvite(inviteId: String) {
        val selfId = _uiState.value.selfFriendId
        if (selfId.isBlank() || inviteId.isBlank()) return
        db?.getReference("roomInvites")?.child(selfId)?.child(inviteId)?.removeValue()
    }

    fun clearBannerAndError() {
        _uiState.update { it.copy(statusBanner = null, errorMessage = null) }
    }

    private fun computeEffectiveStatus(pref: FriendPresenceStatus, connected: Boolean): FriendPresenceStatus =
        when (pref) {
            FriendPresenceStatus.INVISIBLE -> FriendPresenceStatus.INVISIBLE
            FriendPresenceStatus.DND -> FriendPresenceStatus.DND
            FriendPresenceStatus.OFFLINE -> FriendPresenceStatus.OFFLINE
            FriendPresenceStatus.ONLINE -> if (connected) FriendPresenceStatus.ONLINE else FriendPresenceStatus.OFFLINE
        }

    private fun parseUserProfile(s: DataSnapshot): SocialUserProfile? {
        if (!s.exists()) return null
        val fid = s.key ?: s.child("friendId").getValue(String::class.java) ?: return null
        if (!FriendIdHelper.isValidFriendId(fid)) return null
        val status = FriendPresenceStatus.fromString(s.child("status").getValue(String::class.java))
        val connected = s.child("isConnected").getValue(Boolean::class.java) ?: false
        val npSnap = s.child("nowPlaying")
        val nowPlaying = if (npSnap.exists() && status != FriendPresenceStatus.INVISIBLE) {
            val title = npSnap.child("title").getValue(String::class.java).orEmpty()
            if (title.isBlank()) null else FriendNowPlaying(
                trackKey = npSnap.child("trackKey").getValue(String::class.java).orEmpty(),
                videoId = npSnap.child("videoId").getValue(String::class.java).orEmpty(),
                title = title,
                artist = npSnap.child("artist").getValue(String::class.java).orEmpty(),
                album = npSnap.child("album").getValue(String::class.java).orEmpty(),
                contextType = npSnap.child("contextType").getValue(String::class.java).orEmpty().ifBlank { "SONG" },
                contextTitle = npSnap.child("contextTitle").getValue(String::class.java).orEmpty(),
                artworkUrl = npSnap.child("artworkUrl").getValue(String::class.java),
                updatedAtMs = (npSnap.child("updatedAtMs").value as? Number)?.toLong() ?: 0L
            )
        } else null

        return SocialUserProfile(
            friendId = fid,
            ownerUid = s.child("ownerUid").getValue(String::class.java).orEmpty(),
            displayName = s.child("displayName").getValue(String::class.java).orEmpty().ifBlank { "Listener" },
            avatar = s.child("avatar").getValue(String::class.java).orEmpty(),
            status = status,
            isConnected = connected,
            lastSeenMs = (s.child("lastSeenMs").value as? Number)?.toLong() ?: 0L,
            nowPlaying = nowPlaying,
            activeRoomCode = s.child("activeRoomCode").getValue(String::class.java).orEmpty(),
            activeRoomName = s.child("activeRoomName").getValue(String::class.java).orEmpty()
        )
    }

    private fun parseFriendRequest(s: DataSnapshot): FriendRequestRecord? {
        if (!s.exists()) return null
        val fromId = s.key ?: s.child("fromFriendId").getValue(String::class.java) ?: return null
        return FriendRequestRecord(
            fromFriendId = fromId,
            fromUid = s.child("fromUid").getValue(String::class.java).orEmpty(),
            fromName = s.child("fromName").getValue(String::class.java).orEmpty().ifBlank { "Listener" },
            fromAvatar = s.child("fromAvatar").getValue(String::class.java).orEmpty(),
            createdAtMs = (s.child("createdAtMs").value as? Number)?.toLong() ?: 0L
        )
    }

    private fun parseOutgoingFriendRequest(s: DataSnapshot): OutgoingFriendRequestRecord? {
        if (!s.exists()) return null
        val targetId = s.key ?: s.child("targetFriendId").getValue(String::class.java) ?: return null
        return OutgoingFriendRequestRecord(
            targetFriendId = targetId,
            targetUid = s.child("targetUid").getValue(String::class.java).orEmpty(),
            targetName = s.child("targetName").getValue(String::class.java).orEmpty().ifBlank { "User $targetId" },
            targetAvatar = s.child("targetAvatar").getValue(String::class.java).orEmpty(),
            createdAtMs = (s.child("createdAtMs").value as? Number)?.toLong() ?: 0L
        )
    }

    private fun parseRoomInvite(s: DataSnapshot): RoomInviteRecord? {
        if (!s.exists()) return null
        val id = s.key ?: s.child("id").getValue(String::class.java) ?: return null
        val code = s.child("roomCode").getValue(String::class.java).orEmpty()
        if (code.isBlank()) return null
        return RoomInviteRecord(
            id = id,
            roomCode = code,
            roomName = s.child("roomName").getValue(String::class.java).orEmpty().ifBlank { "Listen Together" },
            fromFriendId = s.child("fromFriendId").getValue(String::class.java).orEmpty(),
            fromName = s.child("fromName").getValue(String::class.java).orEmpty().ifBlank { "Host" },
            fromAvatar = s.child("fromAvatar").getValue(String::class.java).orEmpty(),
            createdAtMs = (s.child("createdAtMs").value as? Number)?.toLong() ?: 0L
        )
    }
}
