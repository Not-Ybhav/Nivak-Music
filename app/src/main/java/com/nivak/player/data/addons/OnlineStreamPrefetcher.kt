package com.nivak.player.data.addons

import com.nivak.player.data.preferences.SettingsDataStore
import com.nivak.player.domain.model.Song
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Shared coordinator bridging [MusicService]'s midway AutoMix prefetch and [PlaybackController]
 * so placeholder online queue items (`ytmusic://<videoId>`) are resolved into the fastest,
 * highest-quality BitChord addon stream well before the crossfade window begins.
 */
@Singleton
class OnlineStreamPrefetcher @Inject constructor(
    private val addonClient: AddonClient,
    private val addonRepository: AddonRepository,
    private val settingsDataStore: SettingsDataStore
) {
    private val resolvedCache = ConcurrentHashMap<String, Song>()
    private val inFlight = ConcurrentHashMap.newKeySet<String>()

    private val _resolvedUpdates = MutableSharedFlow<Pair<Long, Song>>(extraBufferCapacity = 16)
    val resolvedUpdates: SharedFlow<Pair<Long, Song>> = _resolvedUpdates.asSharedFlow()

    fun cachedFor(placeholderId: Long, key: String): Song? = resolvedCache[key]

    fun isUnresolvedOnlineUri(uri: String?): Boolean =
        uri != null && uri.startsWith("ytmusic://")

    suspend fun resolveOnlineItem(
        placeholderId: Long,
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
        artworkUrl: String?,
        sourceKey: String
    ): Song? {
        resolvedCache[sourceKey]?.let { return it }
        if (!inFlight.add(sourceKey)) return null
        return try {
            val settings = settingsDataStore.settings.first()
            val queryTrack = AddonSearchTrack(
                addonId = "",
                addonName = "YouTube Music",
                trackId = sourceKey.removePrefix("ytmusic://"),
                title = title,
                artist = artist,
                album = album,
                durationSec = (durationMs / 1000L).toInt(),
                artworkUrl = artworkUrl
            )
            when (
                val res = addonClient.resolveFastestBestStream(
                    orderedAddons = addonRepository.addons.value,
                    track = queryTrack,
                    toleranceSec = settings.addonTrackLengthToleranceSec
                )
            ) {
                is AddonResult.Success -> {
                    val (matched, stream) = res.data
                    val song = BitChordParser.toStreamSong(
                        matched.copy(
                            title = matched.title.ifBlank { title },
                            artist = matched.artist.ifBlank { artist },
                            album = matched.album.ifBlank { album },
                            artworkUrl = matched.artworkUrl ?: artworkUrl
                        ),
                        stream
                    ).copy(id = placeholderId)
                    resolvedCache[sourceKey] = song
                    _resolvedUpdates.tryEmit(placeholderId to song)
                    song
                }
                is AddonResult.Error -> null
            }
        } finally {
            inFlight.remove(sourceKey)
        }
    }

    fun clearCache() {
        resolvedCache.clear()
    }
}
