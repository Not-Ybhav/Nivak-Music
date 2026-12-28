package com.nivak.player.data.sources

import com.nivak.player.data.ytmusic.OnlineSearchFilter
import com.nivak.player.data.ytmusic.YtMusicItem
import java.io.IOException

/**
 * Pluggable online music source interface so built-in sources (like [YouTubeMusicSource])
 * and user-added Hi-Res addons can be queried, enabled/disabled, and swapped uniformly.
 */
interface MusicSource {
    val id: String
    val displayName: String
    val isBuiltIn: Boolean

    suspend fun search(
        query: String,
        filter: OnlineSearchFilter = OnlineSearchFilter.ALL,
        hideVideoSongs: Boolean = false,
        podcastsEnabled: Boolean = false
    ): Result<MusicSearchResult>

    suspend fun getTrackDetails(trackId: String): Result<MusicTrackDetails>

    suspend fun resolvePlaybackStream(
        trackId: String,
        forceRefresh: Boolean = false,
        excludedUrls: Set<String> = emptySet()
    ): Result<ResolvedAudioStream>

    fun invalidateStream(trackId: String)

    suspend fun resolveUpNext(
        trackId: String,
        playlistId: String? = null,
        continuationToken: String? = null
    ): com.nivak.player.data.ytmusic.YtMusicWatchQueueResult =
        com.nivak.player.data.ytmusic.YtMusicWatchQueueResult()
}

data class MusicSearchResult(
    val topResult: YtMusicItem? = null,
    val songs: List<YtMusicItem> = emptyList(),
    val artists: List<YtMusicItem> = emptyList(),
    val albums: List<YtMusicItem> = emptyList(),
    val playlists: List<YtMusicItem> = emptyList(),
    val podcasts: List<YtMusicItem> = emptyList()
)

data class ResolvedAudioStream(
    val trackId: String,
    val sourceId: String,
    val sourceName: String,
    val url: String,
    val mimeType: String,
    val codec: String,
    val bitrateKbps: Int,
    val sampleRateHz: Int = 48_000,
    val isLossless: Boolean = false,
    val expiresAtMs: Long,
    val headers: Map<String, String> = emptyMap()
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        nowMs >= (expiresAtMs - EXPIRY_BUFFER_MS)

    companion object {
        private const val EXPIRY_BUFFER_MS = 60_000L
    }
}

data class MusicTrackDetails(
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationSec: Int = 0,
    val artworkUrl: String? = null,
    val bestStream: ResolvedAudioStream? = null,
    val alternateStreamsCount: Int = 0
)

sealed class MusicSourceException(
    message: String,
    cause: Throwable? = null,
    val isPermanent: Boolean = false
) : IOException(message, cause) {
    class Disabled(sourceName: String) : MusicSourceException("$sourceName is disabled in Sources.")
    class RateLimited(message: String, cause: Throwable? = null) : MusicSourceException(message, cause)
    class AgeRestricted(message: String, cause: Throwable? = null) : MusicSourceException(message, cause, isPermanent = true)
    class GeoBlocked(message: String, cause: Throwable? = null) : MusicSourceException(message, cause, isPermanent = true)
    class Unavailable(message: String, cause: Throwable? = null) : MusicSourceException(message, cause, isPermanent = true)
    class ExpiredStream(message: String, cause: Throwable? = null) : MusicSourceException(message, cause)
    class Network(message: String, cause: Throwable? = null) : MusicSourceException(message, cause)
}
