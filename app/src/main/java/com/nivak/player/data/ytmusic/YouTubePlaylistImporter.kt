package com.nivak.player.data.ytmusic

import java.net.URI
import java.net.URLDecoder
import javax.inject.Inject
import javax.inject.Singleton

data class ParsedYouTubePlaylistLink(
    val playlistId: String,
    val browseId: String,
    val joinToken: String? = null
) {
    val isCollaborativeInvite: Boolean
        get() = !joinToken.isNullOrBlank()
}

data class FetchedYouTubePlaylistImport(
    val title: String,
    val coverUrl: String?,
    val subtitle: String,
    val browseId: String,
    val playlistId: String,
    val joinToken: String?,
    val tracks: List<YtMusicItem>
)

@Singleton
class YouTubePlaylistImporter @Inject constructor(
    private val ytMusicClient: YtMusicClient,
    private val authStore: YtMusicAuthStore
) {
    suspend fun fetchPlaylistForImport(rawUrl: String): FetchedYouTubePlaylistImport {
        val parsed = extractPlaylistLink(rawUrl)
            ?: throw IllegalArgumentException("Paste a valid YouTube or YouTube Music playlist link.")
        val page = ytMusicClient.fetchCollectionPage(
            browseId = parsed.browseId,
            requireAuth = authStore.currentSession().isSignedIn,
            followContinuations = true
        )
        if (page.tracks.isEmpty() && !parsed.isCollaborativeInvite) {
            throw IllegalStateException("This playlist has no tracks, is private, or could not be loaded.")
        }
        return FetchedYouTubePlaylistImport(
            title = page.title.ifBlank { "YouTube Playlist" },
            coverUrl = page.artworkUrl,
            subtitle = page.subtitle,
            browseId = parsed.browseId,
            playlistId = parsed.playlistId,
            joinToken = parsed.joinToken,
            tracks = page.tracks
        )
    }

    companion object {
        private val RAW_ID_REGEX = Regex("""^(VL)?(PL|OLAK|RDCLAK|RD|UU)[A-Za-z0-9_-]{8,}$""")

        /**
         * Parses YouTube / YouTube Music playlist links (including `&jct=` collaboration invites)
         * or raw playlist IDs purely with JVM URI parsing for unit testability.
         */
        fun extractPlaylistLink(rawInput: String): ParsedYouTubePlaylistLink? {
            val trimmed = rawInput.trim()
            if (trimmed.isBlank()) return null

            if (!trimmed.contains("://") && !trimmed.contains("/") && RAW_ID_REGEX.matches(trimmed)) {
                val clean = trimmed.removePrefix("VL")
                return ParsedYouTubePlaylistLink(
                    playlistId = clean,
                    browseId = if (trimmed.startsWith("VL")) trimmed else "VL$clean",
                    joinToken = null
                )
            }

            val withScheme = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
                trimmed
            } else if (trimmed.contains("youtube.com", true) || trimmed.contains("youtu.be", true)) {
                "https://$trimmed"
            } else {
                return null
            }

            val uri = runCatching { URI(withScheme) }.getOrNull() ?: return null
            val host = uri.host?.lowercase().orEmpty()
            if (!host.contains("youtube.com") && !host.contains("youtu.be")) return null

            val params = parseQueryParams(uri.rawQuery.orEmpty())
            val rawList = params["list"]?.trim().orEmpty()
                .ifBlank {
                    val pathSegs = uri.path.orEmpty().trim('/').split('/')
                    pathSegs.lastOrNull()?.takeIf { RAW_ID_REGEX.matches(it) }.orEmpty()
                }
            if (rawList.isBlank() || rawList.length < 10) return null

            val cleanList = rawList.removePrefix("VL")
            val browseId = if (cleanList.startsWith("VL")) cleanList else "VL$cleanList"
            val jct = params["jct"]?.trim()?.takeIf { it.isNotBlank() }

            return ParsedYouTubePlaylistLink(
                playlistId = cleanList,
                browseId = browseId,
                joinToken = jct
            )
        }

        private fun parseQueryParams(rawQuery: String): Map<String, String> {
            if (rawQuery.isBlank()) return emptyMap()
            val out = LinkedHashMap<String, String>()
            rawQuery.split('&').forEach { pair ->
                val idx = pair.indexOf('=')
                if (idx > 0) {
                    val key = runCatching { URLDecoder.decode(pair.substring(0, idx), "UTF-8") }.getOrDefault(pair.substring(0, idx))
                    val value = runCatching { URLDecoder.decode(pair.substring(idx + 1), "UTF-8") }.getOrDefault(pair.substring(idx + 1))
                    out[key] = value
                }
            }
            return out
        }
    }
}
