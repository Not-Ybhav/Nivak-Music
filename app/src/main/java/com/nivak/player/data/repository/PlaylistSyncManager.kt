package com.nivak.player.data.repository

import android.content.Context
import com.nivak.player.data.addons.BitChordParser
import com.nivak.player.data.sources.SourceManager
import com.nivak.player.data.spotify.YtPlaylistPrivacy
import com.nivak.player.data.ytmusic.YtMusicAuthStore
import com.nivak.player.data.ytmusic.YtMusicClient
import com.nivak.player.domain.model.Song
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

enum class PlaylistSyncOpType {
    ADD_VIDEO,
    REMOVE_VIDEO,
    MOVE_VIDEO,
    RENAME_PLAYLIST
}

data class SyncedPlaylistLink(
    val localPlaylistId: Long,
    val ytPlaylistId: String,
    val privacy: String = "PRIVATE",
    val setVideoIdsByVideoId: Map<String, String> = emptyMap()
)

data class PendingPlaylistSyncOp(
    val opId: String = UUID.randomUUID().toString(),
    val type: PlaylistSyncOpType,
    val localPlaylistId: Long = -1L,
    val ytPlaylistId: String,
    val videoId: String = "",
    val title: String = "",
    val artist: String = "",
    val setVideoId: String = "",
    val successorVideoId: String? = null,
    val successorSetVideoId: String? = null,
    val newName: String = "",
    val attempts: Int = 0,
    val createdAtMs: Long = System.currentTimeMillis()
)

/**
 * Manages two-way YouTube Music playlist sync for Nivak playlists and editable YT playlists:
 *  - Tracks `localPlaylistId -> ytPlaylistId` links and per-track `setVideoId`s on disk
 *  - Sends adds, removals, reorders (`ACTION_MOVE_VIDEO_BEFORE`), and renames (`ACTION_SET_PLAYLIST_NAME`)
 *  - Retries failed operations reliably with backoff and remote state verification so retries
 *    NEVER create duplicate tracks on YouTube Music
 *  - Never deletes remote playlists without explicit user confirmation
 */
@Singleton
class PlaylistSyncManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val ytMusicClient: YtMusicClient,
    private val ytMusicAuthStore: YtMusicAuthStore
) {
    private val file: File by lazy { File(context.filesDir, "playlist_sync_v1.json") }
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val stateLock = Any()
    private val workerMutex = Mutex()

    private val _links = MutableStateFlow<Map<Long, SyncedPlaylistLink>>(emptyMap())
    val links: StateFlow<Map<Long, SyncedPlaylistLink>> = _links.asStateFlow()

    private val _pendingOps = MutableStateFlow<List<PendingPlaylistSyncOp>>(emptyList())
    val pendingOps: StateFlow<List<PendingPlaylistSyncOp>> = _pendingOps.asStateFlow()

    private var retryJob: Job? = null

    init {
        ioScope.launch {
            loadFromDisk()
            if (_pendingOps.value.isNotEmpty()) {
                scheduleFlush(delayMs = 800L)
            }
        }
    }

    fun isSyncedPlaylist(localPlaylistId: Long): Boolean = localPlaylistId in _links.value

    fun linkedYtPlaylistId(localPlaylistId: Long): String? = _links.value[localPlaylistId]?.ytPlaylistId

    fun syncedYtBrowseIds(): Set<String> =
        _links.value.values.map { it.ytPlaylistId.removePrefix("VL") }.toSet()

    suspend fun createSyncedRemotePlaylist(
        localPlaylistId: Long,
        name: String,
        privacy: YtPlaylistPrivacy
    ): String? {
        if (!ytMusicAuthStore.currentSession().isSignedIn) return null
        val created = ytMusicClient.createPlaylist(name, privacy.apiValue)?.removePrefix("VL")
            ?: return null
        synchronized(stateLock) {
            _links.update { cur ->
                cur + (localPlaylistId to SyncedPlaylistLink(localPlaylistId, created, privacy.apiValue))
            }
            saveToDiskLocked()
        }
        return created
    }

    fun enqueueAddSong(localPlaylistId: Long, song: Song, directYtPlaylistId: String? = null) {
        val targetYtId = directYtPlaylistId?.removePrefix("VL")?.takeIf { it.isNotBlank() }
            ?: _links.value[localPlaylistId]?.ytPlaylistId
            ?: return
        val vid = extractVideoId(song).orEmpty()
        val op = PendingPlaylistSyncOp(
            type = PlaylistSyncOpType.ADD_VIDEO,
            localPlaylistId = localPlaylistId,
            ytPlaylistId = targetYtId,
            videoId = vid,
            title = song.title,
            artist = song.artist
        )
        enqueueOp(op)
    }

    fun enqueueRemoveSong(localPlaylistId: Long, song: Song, directYtPlaylistId: String? = null, explicitSetVideoId: String? = null) {
        val link = _links.value[localPlaylistId]
        val targetYtId = directYtPlaylistId?.removePrefix("VL")?.takeIf { it.isNotBlank() }
            ?: link?.ytPlaylistId
            ?: return
        val vid = extractVideoId(song).orEmpty()
        if (vid.isBlank()) return
        val knownSetId = explicitSetVideoId ?: link?.setVideoIdsByVideoId?.get(vid).orEmpty()
        val op = PendingPlaylistSyncOp(
            type = PlaylistSyncOpType.REMOVE_VIDEO,
            localPlaylistId = localPlaylistId,
            ytPlaylistId = targetYtId,
            videoId = vid,
            setVideoId = knownSetId
        )
        enqueueOp(op)
    }

    fun enqueueMoveSong(
        localPlaylistId: Long,
        movedSong: Song,
        successorSong: Song?,
        directYtPlaylistId: String? = null,
        explicitMovedSetId: String? = null,
        explicitSuccessorSetId: String? = null
    ) {
        val link = _links.value[localPlaylistId]
        val targetYtId = directYtPlaylistId?.removePrefix("VL")?.takeIf { it.isNotBlank() }
            ?: link?.ytPlaylistId
            ?: return
        val movedVid = extractVideoId(movedSong).orEmpty()
        if (movedVid.isBlank()) return
        val succVid = successorSong?.let(::extractVideoId)
        val op = PendingPlaylistSyncOp(
            type = PlaylistSyncOpType.MOVE_VIDEO,
            localPlaylistId = localPlaylistId,
            ytPlaylistId = targetYtId,
            videoId = movedVid,
            setVideoId = explicitMovedSetId ?: link?.setVideoIdsByVideoId?.get(movedVid).orEmpty(),
            successorVideoId = succVid,
            successorSetVideoId = explicitSuccessorSetId ?: succVid?.let { link?.setVideoIdsByVideoId?.get(it) }
        )
        enqueueOp(op)
    }

    fun enqueueRenamePlaylist(localPlaylistId: Long, newName: String, directYtPlaylistId: String? = null) {
        val targetYtId = directYtPlaylistId?.removePrefix("VL")?.takeIf { it.isNotBlank() }
            ?: _links.value[localPlaylistId]?.ytPlaylistId
            ?: return
        val op = PendingPlaylistSyncOp(
            type = PlaylistSyncOpType.RENAME_PLAYLIST,
            localPlaylistId = localPlaylistId,
            ytPlaylistId = targetYtId,
            newName = newName.trim()
        )
        enqueueOp(op)
    }

    fun unlinkLocalPlaylist(localPlaylistId: Long) {
        synchronized(stateLock) {
            _links.update { it - localPlaylistId }
            _pendingOps.update { ops -> ops.filterNot { it.localPlaylistId == localPlaylistId } }
            saveToDiskLocked()
        }
    }

    suspend fun deleteRemotePlaylistConfirmed(localPlaylistId: Long? = null, ytPlaylistId: String? = null): Boolean {
        val cleanYtId = ytPlaylistId?.removePrefix("VL")?.takeIf { it.isNotBlank() }
            ?: localPlaylistId?.let { _links.value[it]?.ytPlaylistId }
            ?: return false
        localPlaylistId?.let(::unlinkLocalPlaylist)
        return ytMusicClient.deletePlaylistRemote(cleanYtId)
    }

    private fun enqueueOp(op: PendingPlaylistSyncOp) {
        synchronized(stateLock) {
            _pendingOps.update { cur -> mergePendingOp(cur, op) }
            saveToDiskLocked()
        }
        scheduleFlush(delayMs = 50L)
    }

    private fun scheduleFlush(delayMs: Long) {
        retryJob?.cancel()
        retryJob = ioScope.launch {
            if (delayMs > 0L) delay(delayMs)
            flushPendingOps()
        }
    }

    suspend fun flushPendingOps() {
        workerMutex.withLock {
            if (!ytMusicAuthStore.currentSession().isSignedIn) return
            while (true) {
                val nextOp = _pendingOps.value.firstOrNull() ?: return
                val success = executeOp(nextOp)
                if (success) {
                    synchronized(stateLock) {
                        _pendingOps.update { list -> list.filterNot { it.opId == nextOp.opId } }
                        saveToDiskLocked()
                    }
                } else {
                    val attempts = nextOp.attempts + 1
                    synchronized(stateLock) {
                        if (attempts >= MAX_RETRY_ATTEMPTS) {
                            _pendingOps.update { list -> list.filterNot { it.opId == nextOp.opId } }
                        } else {
                            _pendingOps.update { list ->
                                list.map { if (it.opId == nextOp.opId) it.copy(attempts = attempts) else it }
                            }
                        }
                        saveToDiskLocked()
                    }
                    if (attempts < MAX_RETRY_ATTEMPTS) {
                        val backoffMs = (2_000L * (1L shl (attempts - 1).coerceAtMost(4))).coerceAtMost(30_000L)
                        scheduleFlush(backoffMs)
                    }
                    return
                }
            }
        }
    }

    private suspend fun executeOp(op: PendingPlaylistSyncOp): Boolean {
        return when (op.type) {
            PlaylistSyncOpType.ADD_VIDEO -> executeAdd(op)
            PlaylistSyncOpType.REMOVE_VIDEO -> executeRemove(op)
            PlaylistSyncOpType.MOVE_VIDEO -> executeMove(op)
            PlaylistSyncOpType.RENAME_PLAYLIST -> ytMusicClient.renamePlaylistRemote(op.ytPlaylistId, op.newName)
        }
    }

    private suspend fun executeAdd(op: PendingPlaylistSyncOp): Boolean {
        val vid = op.videoId.ifBlank {
            ytMusicClient.findVideoId(op.title, op.artist).orEmpty()
        }
        if (vid.isBlank()) return true // Unmatchable local file: don't block queue forever

        // Duplicate-prevention guard on retry: inspect current remote playlist before adding!
        val remotePage = ytMusicClient.fetchCollectionPage("VL${op.ytPlaylistId}", requireAuth = true)
        val existingMatch = remotePage.tracks.firstOrNull { it.id == vid }
        if (existingMatch != null) {
            existingMatch.setVideoId?.let { updateSetVideoId(op.localPlaylistId, vid, it) }
            return true
        }

        val (ok, addedSetId) = ytMusicClient.addVideoToPlaylistWithSetId(op.ytPlaylistId, vid)
        if (!ok) return false

        val resolvedSetId = addedSetId ?: ytMusicClient.fetchCollectionPage("VL${op.ytPlaylistId}", requireAuth = true)
            .tracks.firstOrNull { it.id == vid }?.setVideoId
        if (!resolvedSetId.isNullOrBlank()) {
            updateSetVideoId(op.localPlaylistId, vid, resolvedSetId)
        }
        return true
    }

    private suspend fun executeRemove(op: PendingPlaylistSyncOp): Boolean {
        val remotePage = ytMusicClient.fetchCollectionPage("VL${op.ytPlaylistId}", requireAuth = true)
        val remoteMatch = remotePage.tracks.firstOrNull { it.id == op.videoId }
        if (remoteMatch == null) {
            // Already absent remotely (idempotent retry!)
            return true
        }
        val setId = op.setVideoId.ifBlank { remoteMatch.setVideoId.orEmpty() }
        if (setId.isBlank()) return false
        return ytMusicClient.removeVideoFromPlaylist(op.ytPlaylistId, op.videoId, setId)
    }

    private suspend fun executeMove(op: PendingPlaylistSyncOp): Boolean {
        var movedSetId = op.setVideoId
        var succSetId = op.successorSetVideoId
        if (movedSetId.isBlank() || (op.successorVideoId != null && succSetId.isNullOrBlank())) {
            val remotePage = ytMusicClient.fetchCollectionPage("VL${op.ytPlaylistId}", requireAuth = true)
            remotePage.tracks.forEach { t ->
                t.setVideoId?.let { updateSetVideoId(op.localPlaylistId, t.id, it) }
            }
            if (movedSetId.isBlank()) {
                movedSetId = remotePage.tracks.firstOrNull { it.id == op.videoId }?.setVideoId.orEmpty()
            }
            if (op.successorVideoId != null && succSetId.isNullOrBlank()) {
                succSetId = remotePage.tracks.firstOrNull { it.id == op.successorVideoId }?.setVideoId
            }
        }
        if (movedSetId.isBlank()) return false
        return ytMusicClient.moveVideoInPlaylist(op.ytPlaylistId, movedSetId, succSetId)
    }

    private fun updateSetVideoId(localPlaylistId: Long, videoId: String, setVideoId: String) {
        if (localPlaylistId < 0L || videoId.isBlank() || setVideoId.isBlank()) return
        synchronized(stateLock) {
            _links.update { cur ->
                val existing = cur[localPlaylistId] ?: return@update cur
                val updatedMap = existing.setVideoIdsByVideoId + (videoId to setVideoId)
                cur + (localPlaylistId to existing.copy(setVideoIdsByVideoId = updatedMap))
            }
            saveToDiskLocked()
        }
    }

    private fun extractVideoId(song: Song): String? {
        if (song.contentUri.startsWith(SourceManager.LAZY_YT_SCHEME)) {
            return song.contentUri.substringAfterLast('/').trim().takeIf { it.length == 11 }
        }
        if (song.contentUri.startsWith("ytmusic://")) {
            return song.contentUri.removePrefix("ytmusic://").trim().takeIf { it.length == 11 }
        }
        val ref = BitChordParser.decodeSongRef(song.folderPath)
        if (ref?.first == "ytmusic" && ref.second.length == 11) return ref.second
        return null
    }

    private fun loadFromDisk() {
        runCatching {
            if (!file.exists() || file.length() == 0L) return
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val linksArr = root.optJSONArray("links") ?: JSONArray()
            val linkMap = LinkedHashMap<Long, SyncedPlaylistLink>()
            for (i in 0 until linksArr.length()) {
                val o = linksArr.optJSONObject(i) ?: continue
                val localId = o.optLong("localId", -1L)
                val ytId = o.optString("ytId")
                if (localId >= 0L && ytId.isNotBlank()) {
                    val svObj = o.optJSONObject("setVideoIds") ?: JSONObject()
                    val svMap = LinkedHashMap<String, String>()
                    val keys = svObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        svMap[k] = svObj.optString(k)
                    }
                    linkMap[localId] = SyncedPlaylistLink(
                        localPlaylistId = localId,
                        ytPlaylistId = ytId,
                        privacy = o.optString("privacy", "PRIVATE"),
                        setVideoIdsByVideoId = svMap
                    )
                }
            }
            val opsArr = root.optJSONArray("pendingOps") ?: JSONArray()
            val opList = buildList {
                for (i in 0 until opsArr.length()) {
                    val o = opsArr.optJSONObject(i) ?: continue
                    val type = runCatching { PlaylistSyncOpType.valueOf(o.optString("type")) }.getOrNull() ?: continue
                    add(
                        PendingPlaylistSyncOp(
                            opId = o.optString("opId").ifBlank { UUID.randomUUID().toString() },
                            type = type,
                            localPlaylistId = o.optLong("localId", -1L),
                            ytPlaylistId = o.optString("ytId"),
                            videoId = o.optString("videoId"),
                            title = o.optString("title"),
                            artist = o.optString("artist"),
                            setVideoId = o.optString("setVideoId"),
                            successorVideoId = o.optString("succVideoId").takeIf { it.isNotBlank() },
                            successorSetVideoId = o.optString("succSetId").takeIf { it.isNotBlank() },
                            newName = o.optString("newName"),
                            attempts = o.optInt("attempts", 0),
                            createdAtMs = o.optLong("createdAtMs", 0L)
                        )
                    )
                }
            }
            synchronized(stateLock) {
                if (_links.value.isEmpty()) _links.value = linkMap
                else _links.update { linkMap + it }
                if (opList.isNotEmpty()) _pendingOps.update { (opList + it).distinctBy { op -> op.opId } }
            }
        }
    }

    private fun saveToDiskLocked() {
        runCatching {
            val linksArr = JSONArray()
            _links.value.values.forEach { l ->
                linksArr.put(
                    JSONObject()
                        .put("localId", l.localPlaylistId)
                        .put("ytId", l.ytPlaylistId)
                        .put("privacy", l.privacy)
                        .put("setVideoIds", JSONObject().apply {
                            l.setVideoIdsByVideoId.forEach { (k, v) -> put(k, v) }
                        })
                )
            }
            val opsArr = JSONArray()
            _pendingOps.value.forEach { op ->
                opsArr.put(
                    JSONObject()
                        .put("opId", op.opId)
                        .put("type", op.type.name)
                        .put("localId", op.localPlaylistId)
                        .put("ytId", op.ytPlaylistId)
                        .put("videoId", op.videoId)
                        .put("title", op.title)
                        .put("artist", op.artist)
                        .put("setVideoId", op.setVideoId)
                        .put("succVideoId", op.successorVideoId ?: "")
                        .put("succSetId", op.successorSetVideoId ?: "")
                        .put("newName", op.newName)
                        .put("attempts", op.attempts)
                        .put("createdAtMs", op.createdAtMs)
                )
            }
            val root = JSONObject()
                .put("links", linksArr)
                .put("pendingOps", opsArr)
            file.writeText(root.toString(), Charsets.UTF_8)
        }
    }

    companion object {
        private const val MAX_RETRY_ATTEMPTS = 6

        internal fun mergePendingOp(
            current: List<PendingPlaylistSyncOp>,
            incoming: PendingPlaylistSyncOp
        ): List<PendingPlaylistSyncOp> {
            return when (incoming.type) {
                PlaylistSyncOpType.RENAME_PLAYLIST -> current.filterNot {
                    it.type == PlaylistSyncOpType.RENAME_PLAYLIST &&
                        it.ytPlaylistId == incoming.ytPlaylistId
                } + incoming
                PlaylistSyncOpType.ADD_VIDEO -> {
                    val isDuplicatePendingAdd = incoming.videoId.isNotBlank() && current.any {
                        it.type == PlaylistSyncOpType.ADD_VIDEO &&
                            it.ytPlaylistId == incoming.ytPlaylistId &&
                            it.videoId == incoming.videoId
                    }
                    if (isDuplicatePendingAdd) current else current + incoming
                }
                else -> current + incoming
            }
        }

        internal fun <T> computeMoveTargetAndSuccessor(
            items: List<T>,
            fromIndex: Int,
            toIndex: Int
        ): Pair<T, T?>? {
            if (fromIndex == toIndex || fromIndex !in items.indices || toIndex !in items.indices) return null
            val mutable = items.toMutableList()
            val moved = mutable.removeAt(fromIndex)
            mutable.add(toIndex, moved)
            return moved to mutable.getOrNull(toIndex + 1)
        }
    }
}
