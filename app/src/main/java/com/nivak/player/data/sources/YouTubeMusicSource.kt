package com.nivak.player.data.sources

import com.nivak.player.data.addons.StreamTransportRegistry
import com.nivak.player.data.ytmusic.OnlineSearchFilter
import com.nivak.player.data.ytmusic.StreamPlayerClient
import com.nivak.player.data.ytmusic.YtMusicClient
import com.nivak.player.data.ytmusic.YtMusicItem
import com.nivak.player.data.ytmusic.YtMusicItemKind
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.exceptions.AccountTerminatedException
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.GeographicRestrictionException
import org.schabi.newpipe.extractor.exceptions.PaidContentException
import org.schabi.newpipe.extractor.exceptions.PrivateContentException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.exceptions.UnsupportedContentInCountryException
import org.schabi.newpipe.extractor.exceptions.YoutubeMusicPremiumContentException
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Built-in, enabled-by-default **YouTube Music** [MusicSource] powered by
 * **NewPipeExtractor** for search, track metadata, and playable stream extraction,
 * backed by URL expiry tracking, byte-range stream validation, and structured error mapping.
 */
@Singleton
class YouTubeMusicSource @Inject constructor(
    private val ytMusicClient: YtMusicClient
) : MusicSource {

    override val id: String = SOURCE_ID
    override val displayName: String = "YouTube Music"
    override val isBuiltIn: Boolean = true

    private val streamCache = ConcurrentHashMap<String, ResolvedAudioStream>()
    private val inFlightStreams = ConcurrentHashMap<String, CompletableDeferred<Result<ResolvedAudioStream>>>()
    private val extractionMutex = Mutex()

    init {
        // Defer NewPipe initialization & visitorData warmup off the main thread so Hilt injection stays fast
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO).launch {
            ensureNewPipeInitialized(ytMusicClient.createNewPipeHttpClient())
            ytMusicClient.warmVisitorData()
        }
    }

    override suspend fun search(
        query: String,
        filter: OnlineSearchFilter,
        hideVideoSongs: Boolean,
        podcastsEnabled: Boolean
    ): Result<MusicSearchResult> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isBlank()) return@withContext Result.success(MusicSearchResult())

        // Always use YouTube Music InnerTube WEB_REMIX search (with Songs filter & hl/gl),
        // never falling back to generic YouTube search.
        val ytAttempt = runCatching {
            ytMusicClient.search(
                query = clean,
                filter = filter,
                hideVideoSongs = hideVideoSongs,
                podcastsEnabled = podcastsEnabled
            )
        }
        ytAttempt.fold(
            onSuccess = { ytRes ->
                Result.success(
                    MusicSearchResult(
                        topResult = ytRes.topResult,
                        songs = ytRes.songs,
                        artists = ytRes.artists,
                        albums = ytRes.albums,
                        playlists = ytRes.playlists,
                        podcasts = ytRes.podcasts
                    )
                )
            },
            onFailure = { err ->
                Result.failure(mapException(err, "Search failed for \"$clean\""))
            }
        )
    }

    private fun searchWithNewPipe(query: String, filter: OnlineSearchFilter): MusicSearchResult {
        val contentFilters = when (filter) {
            OnlineSearchFilter.ALL, OnlineSearchFilter.SONGS -> listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS)
            OnlineSearchFilter.ARTISTS -> listOf(YoutubeSearchQueryHandlerFactory.MUSIC_ARTISTS)
            OnlineSearchFilter.ALBUMS -> listOf(YoutubeSearchQueryHandlerFactory.MUSIC_ALBUMS)
            OnlineSearchFilter.PLAYLISTS -> listOf(YoutubeSearchQueryHandlerFactory.MUSIC_PLAYLISTS)
            OnlineSearchFilter.PODCASTS -> listOf(YoutubeSearchQueryHandlerFactory.MUSIC_PLAYLISTS)
        }
        val extractor = ServiceList.YouTube.getSearchExtractor(query, contentFilters, "")
        extractor.fetchPage()

        val songs = mutableListOf<YtMusicItem>()
        val artists = mutableListOf<YtMusicItem>()
        val albums = mutableListOf<YtMusicItem>()
        val playlists = mutableListOf<YtMusicItem>()

        for (item: InfoItem in extractor.initialPage.items) {
            when (item) {
                is StreamInfoItem -> {
                    val vid = extractVideoId(item.url)
                    if (vid.isNotBlank()) {
                        val thumb = bestNewPipeThumb(item.thumbnails)
                        val artistName = item.uploaderName.orEmpty().ifBlank { "Unknown Artist" }
                        songs.add(
                            YtMusicItem(
                                id = vid,
                                title = item.name.orEmpty(),
                                subtitle = artistName,
                                artist = artistName,
                                artworkUrl = thumb,
                                durationSec = item.duration.coerceAtLeast(0L).toInt(),
                                kind = YtMusicItemKind.SONG
                            )
                        )
                    }
                }
                is ChannelInfoItem -> {
                    val bid = item.url.substringAfterLast("/").trim()
                    if (bid.isNotBlank()) {
                        artists.add(
                            YtMusicItem(
                                id = bid,
                                title = item.name.orEmpty(),
                                subtitle = "Artist",
                                artist = item.name.orEmpty(),
                                artworkUrl = bestNewPipeThumb(item.thumbnails),
                                kind = YtMusicItemKind.ARTIST,
                                browseId = bid
                            )
                        )
                    }
                }
                is PlaylistInfoItem -> {
                    val listId = item.url.toHttpUrlOrNull()?.queryParameter("list")
                        ?: item.url.substringAfterLast("list=").substringBefore('&')
                    val kind = if (filter == OnlineSearchFilter.ALBUMS) YtMusicItemKind.ALBUM else YtMusicItemKind.PLAYLIST
                    if (listId.isNotBlank()) {
                        val browseId = if (listId.startsWith("VL") || listId.startsWith("MPRE")) listId else "VL$listId"
                        val entry = YtMusicItem(
                            id = listId,
                            title = item.name.orEmpty(),
                            subtitle = item.uploaderName.orEmpty().ifBlank { if (kind == YtMusicItemKind.ALBUM) "Album" else "Playlist" },
                            artist = item.uploaderName.orEmpty(),
                            artworkUrl = bestNewPipeThumb(item.thumbnails),
                            kind = kind,
                            browseId = browseId
                        )
                        if (kind == YtMusicItemKind.ALBUM) albums.add(entry) else playlists.add(entry)
                    }
                }
            }
        }
        return MusicSearchResult(
            songs = songs.distinctBy { it.id },
            artists = artists.distinctBy { it.id },
            albums = albums.distinctBy { it.id },
            playlists = playlists.distinctBy { it.id }
        )
    }

    override suspend fun getTrackDetails(trackId: String): Result<MusicTrackDetails> =
        withContext(Dispatchers.IO) {
            val videoId = cleanVideoId(trackId)
                ?: return@withContext Result.failure(MusicSourceException.Unavailable("Invalid track ID."))
            ensureNewPipeInitialized(ytMusicClient.createNewPipeHttpClient())
            runCatching {
                val extractor = ServiceList.YouTube.getStreamExtractor("https://www.youtube.com/watch?v=$videoId")
                extractor.fetchPage()
                val progressive = extractor.audioStreams
                    .filter { !it.content.isNullOrBlank() && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
                val picked = selectBestAudioStream(progressive)
                val resolved = picked?.let { buildResolvedStream(videoId, it) }
                val thumbs = runCatching { extractor.thumbnails }.getOrDefault(emptyList())
                MusicTrackDetails(
                    trackId = videoId,
                    title = extractor.name.orEmpty(),
                    artist = extractor.uploaderName.orEmpty(),
                    durationSec = extractor.length.coerceAtLeast(0L).toInt(),
                    artworkUrl = bestNewPipeThumb(thumbs),
                    bestStream = resolved,
                    alternateStreamsCount = progressive.size
                )
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { err -> Result.failure(mapException(err, "Could not load track details.")) }
            )
        }

    override suspend fun resolvePlaybackStream(
        trackId: String,
        forceRefresh: Boolean,
        excludedUrls: Set<String>
    ): Result<ResolvedAudioStream> = withContext(Dispatchers.IO) {
        val videoId = cleanVideoId(trackId)
            ?: return@withContext Result.failure(MusicSourceException.Unavailable("Invalid YouTube track ID."))
        ensureNewPipeInitialized(ytMusicClient.createNewPipeHttpClient())

        if (!forceRefresh) {
            val cached = streamCache[videoId]
            if (cached != null && !cached.isExpired() && cached.url !in excludedUrls) {
                return@withContext Result.success(cached)
            }
            inFlightStreams[videoId]?.let { existing ->
                val res = existing.await()
                val ok = res.getOrNull()
                if (ok == null || ok.url !in excludedUrls) return@withContext res
            }
        } else {
            streamCache.remove(videoId)
            inFlightStreams.remove(videoId)
        }

        val deferred = CompletableDeferred<Result<ResolvedAudioStream>>()
        val previous = inFlightStreams.putIfAbsent(videoId, deferred)
        if (previous != null) {
            return@withContext previous.await()
        }

        val result = try {
            val isRecoveryRetry = excludedUrls.isNotEmpty() || forceRefresh
            com.nivak.player.util.AppLogger.log("YouTubeSource", "Resolving vid=$videoId retry=$isRecoveryRetry excluded=${excludedUrls.size}")
            if (isRecoveryRetry) {
                // On stream open/seek recovery retries, prefer verified direct InnerTube clients first
                // so carrier/CDN range rejections switch away from the failing stream family cleanly.
                val direct = runCatching {
                    ytMusicClient.resolveDirectAudioStream(videoId, excludedUrls = excludedUrls, verifyFullStream = true)
                }.getOrNull()
                if (direct != null) {
                    com.nivak.player.util.AppLogger.log("YouTubeSource", "Direct fallback OK vid=$videoId codec=${direct.codec} bitrate=${direct.bitrateKbps}")
                    val directStream = ResolvedAudioStream(
                        trackId = videoId,
                        sourceId = id,
                        sourceName = displayName,
                        url = direct.url,
                        mimeType = direct.mimeType,
                        codec = direct.codec,
                        bitrateKbps = direct.bitrateKbps,
                        sampleRateHz = direct.sampleRateHz,
                        isLossless = false,
                        expiresAtMs = parseExpiresAtMs(direct.url),
                        headers = direct.headers
                    )
                    cacheStream(videoId, directStream)
                    Result.success(directStream)
                } else {
                    com.nivak.player.util.AppLogger.log("YouTubeSource", "Direct fallback returned null for vid=$videoId, trying NewPipe", "WARN")
                    resolveViaNewPipeOnly(
                        videoId = videoId,
                        excludedUrls = excludedUrls,
                        verifyReachability = true
                    )
                }
            } else {
                // Primary path: NewPipeExtractor (deobfuscates n-param & signature timestamps cleanly)
                val npResult = resolveViaNewPipeOnly(
                    videoId = videoId,
                    excludedUrls = excludedUrls,
                    verifyReachability = false
                )
                if (npResult.isSuccess) {
                    val s = npResult.getOrNull()
                    com.nivak.player.util.AppLogger.log("YouTubeSource", "NewPipe OK vid=$videoId codec=${s?.codec} bitrate=${s?.bitrateKbps}")
                    npResult
                } else {
                    com.nivak.player.util.AppLogger.error("YouTubeSource", "NewPipe failed vid=$videoId, falling back to InnerTube clients", npResult.exceptionOrNull())
                    // Fallback path: InnerTube direct clients verified across both range & full stream reads
                    val direct = runCatching {
                        ytMusicClient.resolveDirectAudioStream(videoId, excludedUrls = excludedUrls, verifyFullStream = true)
                    }.getOrNull()
                    if (direct != null) {
                        com.nivak.player.util.AppLogger.log("YouTubeSource", "InnerTube fallback OK vid=$videoId codec=${direct.codec} bitrate=${direct.bitrateKbps}")
                        val fastStream = ResolvedAudioStream(
                            trackId = videoId,
                            sourceId = id,
                            sourceName = displayName,
                            url = direct.url,
                            mimeType = direct.mimeType,
                            codec = direct.codec,
                            bitrateKbps = direct.bitrateKbps,
                            sampleRateHz = direct.sampleRateHz,
                            isLossless = false,
                            expiresAtMs = parseExpiresAtMs(direct.url),
                            headers = direct.headers
                        )
                        cacheStream(videoId, fastStream)
                        Result.success(fastStream)
                    } else {
                        com.nivak.player.util.AppLogger.error("YouTubeSource", "All fallbacks failed for vid=$videoId", npResult.exceptionOrNull())
                        npResult
                    }
                }
            }
        } catch (t: Throwable) {
            com.nivak.player.util.AppLogger.error("YouTubeSource", "resolvePlaybackStream exception vid=$videoId", t)
            Result.failure(mapException(t, "Stream unavailable"))
        } finally {
            inFlightStreams.remove(videoId, deferred)
        }
        deferred.complete(result)
        result
    }

    private suspend fun resolveViaNewPipeOnly(
        videoId: String,
        excludedUrls: Set<String>,
        verifyReachability: Boolean
    ): Result<ResolvedAudioStream> {
        val npAttempt = runCatching {
            val extractor = ServiceList.YouTube.getStreamExtractor("https://www.youtube.com/watch?v=$videoId")
            extractor.fetchPage()
            val progressive = sortAudioCandidates(
                extractor.audioStreams.filter {
                    !it.content.isNullOrBlank() &&
                        it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP &&
                        it.content !in excludedUrls
                }
            )
            val picked = if (verifyReachability) {
                progressive.take(3).firstOrNull { stream ->
                    ytMusicClient.isStreamReachable(
                        stream.content,
                        StreamPlayerClient.forStreamUrl(stream.content).mediaHeaders()
                    )
                }
            } else {
                progressive.firstOrNull()
            }
                ?: throw MusicSourceException.Unavailable("No playable audio streams found for track.")
            buildResolvedStream(videoId, picked)
        }

        val npStream = npAttempt.getOrNull()
        if (npStream != null) {
            cacheStream(videoId, npStream)
            return Result.success(npStream)
        }
        return Result.failure(mapException(npAttempt.exceptionOrNull(), "Stream unavailable"))
    }

    override fun invalidateStream(trackId: String) {
        cleanVideoId(trackId)?.let { streamCache.remove(it) }
    }

    override suspend fun resolveUpNext(
        trackId: String,
        playlistId: String?,
        continuationToken: String?
    ): com.nivak.player.data.ytmusic.YtMusicWatchQueueResult {
        if (!continuationToken.isNullOrBlank()) {
            return ytMusicClient.fetchWatchQueue(continuationToken = continuationToken)
        }
        val videoId = cleanVideoId(trackId) ?: return com.nivak.player.data.ytmusic.YtMusicWatchQueueResult()
        return ytMusicClient.fetchWatchQueue(videoId = videoId, playlistId = playlistId)
    }

    private fun cacheStream(videoId: String, stream: ResolvedAudioStream) {
        if (streamCache.size >= 48) {
            val now = System.currentTimeMillis()
            streamCache.entries.removeAll { it.value.isExpired(now) }
            if (streamCache.size >= 48) streamCache.clear()
        }
        streamCache[videoId] = stream
        StreamTransportRegistry.declareHeaders(stream.url, stream.headers)
    }

    private fun buildResolvedStream(videoId: String, s: AudioStream): ResolvedAudioStream {
        val fmt = s.format
        val isM4a = fmt == MediaFormat.M4A
        val codec = if (isM4a) "AAC" else "OPUS"
        val mime = fmt?.mimeType ?: if (isM4a) "audio/mp4" else "audio/webm"
        return ResolvedAudioStream(
            trackId = videoId,
            sourceId = id,
            sourceName = displayName,
            url = s.content,
            mimeType = mime,
            codec = codec,
            bitrateKbps = s.averageBitrate.coerceAtLeast(64),
            sampleRateHz = 48_000,
            isLossless = false,
            expiresAtMs = parseExpiresAtMs(s.content),
            headers = StreamPlayerClient.forStreamUrl(s.content).mediaHeaders()
        )
    }

    private fun sortAudioCandidates(streams: List<AudioStream>): List<AudioStream> =
        streams.sortedByDescending { s ->
            val bonus = if (s.format == MediaFormat.M4A) 20 else 0
            s.averageBitrate + bonus
        }

    private fun selectBestAudioStream(streams: List<AudioStream>): AudioStream? =
        sortAudioCandidates(streams).firstOrNull()

    private fun parseExpiresAtMs(url: String): Long {
        val parsedSec = url.toHttpUrlOrNull()?.queryParameter("expire")?.toLongOrNull()
        val now = System.currentTimeMillis()
        val defaultExpiry = now + DEFAULT_STREAM_TTL_MS
        if (parsedSec == null || parsedSec <= 0L) return defaultExpiry
        val urlExpiryMs = parsedSec * 1000L
        return minOf(urlExpiryMs, defaultExpiry)
    }

    private fun mapException(err: Throwable?, fallbackMsg: String): MusicSourceException {
        if (err is MusicSourceException) return err
        return when (err) {
            is ReCaptchaException -> MusicSourceException.RateLimited("YouTube Music rate-limited this request. Try again shortly.", err)
            is AgeRestrictedContentException -> MusicSourceException.AgeRestricted("This track is age-restricted on YouTube.", err)
            is GeographicRestrictionException, is UnsupportedContentInCountryException ->
                MusicSourceException.GeoBlocked("This track is not available in your region.", err)
            is PaidContentException, is YoutubeMusicPremiumContentException ->
                MusicSourceException.Unavailable("This track requires YouTube Music Premium.", err)
            is PrivateContentException, is AccountTerminatedException ->
                MusicSourceException.Unavailable("This track is private or unavailable.", err)
            is IOException -> MusicSourceException.Network("Network error: ${err.message ?: "connection failed"}", err)
            else -> err?.cause?.takeIf { it !== err }?.let { mapException(it, fallbackMsg) }
                ?: MusicSourceException.Unavailable(err?.message?.takeIf { it.isNotBlank() } ?: fallbackMsg, err)
        }
    }

    private fun extractVideoId(url: String): String {
        val qv = url.toHttpUrlOrNull()?.queryParameter("v")
        if (!qv.isNullOrBlank()) return qv
        return url.substringAfter("youtu.be/", "")
            .substringBefore('?')
            .trim()
            .takeIf { it.length == 11 }
            .orEmpty()
    }

    private fun cleanVideoId(raw: String): String? {
        val cleaned = raw.removePrefix("ytmusic://").removePrefix("nivak-stream://ytmusic/").trim()
        return cleaned.takeIf { VIDEO_ID_REGEX.matches(it) }
    }

    private fun bestNewPipeThumb(thumbs: List<org.schabi.newpipe.extractor.Image>): String? {
        if (thumbs.isEmpty()) return null
        // Prefer Googleusercontent square music art when available; otherwise highest width
        val sorted = thumbs.sortedWith(
            compareByDescending<org.schabi.newpipe.extractor.Image> {
                it.url.contains("googleusercontent.com", true) || it.url.contains("ggpht.com", true)
            }.thenByDescending { it.width }
        )
        val picked = sorted.firstOrNull()?.url ?: return null
        return com.nivak.player.data.addons.BitChordParser.upgradeArtworkUrl(picked)
    }

    companion object {
        const val SOURCE_ID = "builtin_ytmusic"
        private const val DEFAULT_STREAM_TTL_MS = 2 * 60 * 60 * 1000L
        private val VIDEO_ID_REGEX = Regex("""^[A-Za-z0-9_-]{11}$""")

        @Volatile
        private var initialized = false

        fun ensureNewPipeInitialized(client: okhttp3.OkHttpClient = NewPipeOkHttpDownloader.defaultHttpClient()) {
            if (initialized) return
            synchronized(this) {
                if (!initialized) {
                    NewPipe.init(NewPipeOkHttpDownloader(client))
                    initialized = true
                }
            }
        }
    }
}
