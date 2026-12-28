package com.nivak.player.data.sources

import com.nivak.player.data.preferences.SettingsDataStore
import com.nivak.player.data.ytmusic.OnlineSearchFilter
import com.nivak.player.data.ytmusic.YtMusicItem
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates Nivak's built-in sources (starting with [YouTubeMusicSource], ON by default)
 * behind the [MusicSource] interface so sources can be toggled on/off or extended cleanly.
 */
@Singleton
class SourceManager @Inject constructor(
    private val youTubeMusicSource: YouTubeMusicSource,
    private val settingsDataStore: SettingsDataStore
) {
    @Suppress("RedundantSuspendModifier")
    suspend fun isBuiltInYouTubeEnabled(): Boolean = true

    suspend fun searchBuiltIn(
        query: String,
        filter: OnlineSearchFilter = OnlineSearchFilter.ALL,
        hideVideoSongs: Boolean = false,
        podcastsEnabled: Boolean = false
    ): Result<MusicSearchResult> {
        if (!isBuiltInYouTubeEnabled()) {
            return Result.failure(MusicSourceException.Disabled(youTubeMusicSource.displayName))
        }
        return youTubeMusicSource.search(query, filter, hideVideoSongs, podcastsEnabled)
    }

    suspend fun getTrackDetails(trackId: String): Result<MusicTrackDetails> {
        if (!isBuiltInYouTubeEnabled()) {
            return Result.failure(MusicSourceException.Disabled(youTubeMusicSource.displayName))
        }
        return youTubeMusicSource.getTrackDetails(trackId)
    }

    suspend fun resolveBuiltInStream(
        trackId: String,
        forceRefresh: Boolean = false,
        excludedUrls: Set<String> = emptySet()
    ): Result<ResolvedAudioStream> {
        if (!isBuiltInYouTubeEnabled()) {
            return Result.failure(MusicSourceException.Disabled(youTubeMusicSource.displayName))
        }
        return youTubeMusicSource.resolvePlaybackStream(
            trackId = trackId,
            forceRefresh = forceRefresh,
            excludedUrls = excludedUrls
        )
    }

    fun invalidateBuiltInStream(trackId: String) {
        youTubeMusicSource.invalidateStream(trackId)
    }

    suspend fun resolveUpNext(
        trackId: String,
        playlistId: String? = null,
        continuationToken: String? = null
    ): com.nivak.player.data.ytmusic.YtMusicWatchQueueResult {
        if (!isBuiltInYouTubeEnabled()) return com.nivak.player.data.ytmusic.YtMusicWatchQueueResult()
        return youTubeMusicSource.resolveUpNext(trackId, playlistId, continuationToken)
    }

    companion object {
        const val LAZY_YT_SCHEME = "nivak-stream"

        fun lazyStreamUri(videoId: String): String = "$LAZY_YT_SCHEME://ytmusic/$videoId"
    }
}
