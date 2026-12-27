package com.nivak.player.data.streaming

import android.content.Context
import com.nivak.player.domain.model.Playlist
import com.nivak.player.domain.model.Song
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

data class TelegramChannelPlaylist(
    val playlistId: Long,
    val chatId: Long,
    val name: String,
    val updatedAt: Long,
    val tracks: List<TelegramAudioTrack>
) {
    fun toPlaylist(): Playlist = Playlist(
        id = playlistId,
        name = name,
        coverUri = null,
        createdAt = updatedAt,
        songCount = tracks.size,
        totalPlays = 0,
        fallbackArtworkUri = tracks.firstOrNull { !it.thumbnailUri.isNullOrBlank() }?.thumbnailUri
    )

    fun toSongs(): List<Song> = tracks.map { it.toSong(it.tdlibStreamUri()) }
}

/**
 * Persists scanned Telegram channels as standalone playlists inside `filesDir/telegram_playlists.json`.
 * Uses negative playlist IDs so they never collide with Room auto-increment local playlists
 * or get wiped by MediaStore library rescans.
 */
@Singleton
class TelegramPlaylistStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val storeFile: File by lazy { File(context.filesDir, "telegram_playlists.json") }
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _channels = MutableStateFlow<List<TelegramChannelPlaylist>>(emptyList())
    private val initialLoadJob: Job = ioScope.launch {
        val loaded = loadFromDisk()
        if (_channels.value.isEmpty() && loaded.isNotEmpty()) {
            _channels.value = loaded
        }
    }
    val channelsFlow: StateFlow<List<TelegramChannelPlaylist>> = _channels.asStateFlow()

    val playlistsFlow: Flow<List<Playlist>> = _channels.map { list -> list.map { it.toPlaylist() } }

    fun observePlaylist(playlistId: Long): Flow<Playlist?> =
        _channels.map { list -> list.firstOrNull { it.playlistId == playlistId }?.toPlaylist() }

    fun observeSongsForPlaylist(playlistId: Long): Flow<List<Song>> =
        _channels.map { list -> list.firstOrNull { it.playlistId == playlistId }?.toSongs().orEmpty() }

    fun isTelegramPlaylist(playlistId: Long): Boolean = playlistId <= TELEGRAM_PLAYLIST_ID_BASE

    fun hasChannel(chatId: Long): Boolean =
        _channels.value.any { it.chatId == chatId }

    suspend fun upsertChannelPlaylist(chatId: Long, channelName: String, tracks: List<TelegramAudioTrack>): Long =
        withContext(Dispatchers.IO) {
            initialLoadJob.join()
            val playlistId = playlistIdForChat(chatId)
            val entry = TelegramChannelPlaylist(
                playlistId = playlistId,
                chatId = chatId,
                name = channelName.trim().ifBlank { "Telegram Channel" },
                updatedAt = System.currentTimeMillis(),
                tracks = tracks
            )
            val updated = _channels.value.filterNot { it.playlistId == playlistId } + entry
            _channels.value = updated.sortedByDescending { it.updatedAt }
            saveToDisk(_channels.value)
            playlistId
        }

    suspend fun updateThumbnailForFile(tdlibFileId: Int, thumbnailUri: String) = withContext(Dispatchers.IO) {
        if (tdlibFileId <= 0 || thumbnailUri.isBlank()) return@withContext
        initialLoadJob.join()
        var changed = false
        val updated = _channels.value.map { ch ->
            val newTracks = ch.tracks.map { t ->
                if (t.tdlibFileId == tdlibFileId && t.thumbnailUri != thumbnailUri) {
                    changed = true
                    t.copy(thumbnailUri = thumbnailUri)
                } else t
            }
            if (newTracks !== ch.tracks) ch.copy(tracks = newTracks) else ch
        }
        if (changed) {
            _channels.value = updated
            saveToDisk(updated)
        }
    }

    suspend fun removePlaylist(playlistId: Long) = withContext(Dispatchers.IO) {
        initialLoadJob.join()
        val updated = _channels.value.filterNot { it.playlistId == playlistId }
        _channels.value = updated
        saveToDisk(updated)
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        initialLoadJob.join()
        _channels.value = emptyList()
        runCatching { storeFile.delete() }
    }

    private fun loadFromDisk(): List<TelegramChannelPlaylist> = runCatching {
        if (!storeFile.exists() || storeFile.length() == 0L) return@runCatching emptyList()
        val arr = JSONArray(storeFile.readText())
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val tracksArr = obj.optJSONArray("tracks") ?: JSONArray()
                val tracks = buildList {
                    for (j in 0 until tracksArr.length()) {
                        val t = tracksArr.optJSONObject(j) ?: continue
                        add(
                            TelegramAudioTrack(
                                fileId = t.optString("fileId"),
                                messageId = t.optLong("messageId"),
                                title = t.optString("title"),
                                artist = t.optString("artist"),
                                fileName = t.optString("fileName"),
                                mimeType = t.optString("mimeType"),
                                durationSec = t.optInt("durationSec"),
                                fileSizeBytes = t.optLong("fileSizeBytes"),
                                channelLabel = t.optString("channelLabel"),
                                codec = t.optString("codec"),
                                estimatedBitrateKbps = t.optInt("estimatedBitrateKbps"),
                                isLossless = t.optBoolean("isLossless"),
                                suspiciousUpsample = t.optBoolean("suspiciousUpsample"),
                                tdlibFileId = if (t.has("tdlibFileId") && !t.isNull("tdlibFileId")) t.optInt("tdlibFileId") else null,
                                thumbnailUri = t.optString("thumbnailUri").takeIf { it.isNotBlank() }
                            )
                        )
                    }
                }
                add(
                    TelegramChannelPlaylist(
                        playlistId = obj.optLong("playlistId"),
                        chatId = obj.optLong("chatId"),
                        name = obj.optString("name"),
                        updatedAt = obj.optLong("updatedAt"),
                        tracks = tracks
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun saveToDisk(list: List<TelegramChannelPlaylist>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { ch ->
                val tracksArr = JSONArray()
                ch.tracks.forEach { t ->
                    tracksArr.put(
                        JSONObject()
                            .put("fileId", t.fileId)
                            .put("messageId", t.messageId)
                            .put("title", t.title)
                            .put("artist", t.artist)
                            .put("fileName", t.fileName)
                            .put("mimeType", t.mimeType)
                            .put("durationSec", t.durationSec)
                            .put("fileSizeBytes", t.fileSizeBytes)
                            .put("channelLabel", t.channelLabel)
                            .put("codec", t.codec)
                            .put("estimatedBitrateKbps", t.estimatedBitrateKbps)
                            .put("isLossless", t.isLossless)
                            .put("suspiciousUpsample", t.suspiciousUpsample)
                            .put("tdlibFileId", t.tdlibFileId ?: JSONObject.NULL)
                            .put("thumbnailUri", t.thumbnailUri ?: "")
                    )
                }
                arr.put(
                    JSONObject()
                        .put("playlistId", ch.playlistId)
                        .put("chatId", ch.chatId)
                        .put("name", ch.name)
                        .put("updatedAt", ch.updatedAt)
                        .put("tracks", tracksArr)
                )
            }
            storeFile.writeText(arr.toString())
        }
    }

    companion object {
        private const val TELEGRAM_PLAYLIST_ID_BASE = -1_000_000L

        fun playlistIdForChat(chatId: Long): Long =
            TELEGRAM_PLAYLIST_ID_BASE - (abs(chatId) % 900_000_000L)
    }
}
