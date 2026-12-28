package com.nivak.player.data.ytmusic

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class CachedYtMusicFeed(
    val signedInKey: String = "",
    val homeShelves: List<YtMusicHomeShelf> = emptyList(),
    val moods: List<YtMusicMood> = emptyList(),
    val likedSongs: List<YtMusicItem> = emptyList(),
    val playlists: List<YtMusicItem> = emptyList()
)

/**
 * Persists the last fetched YouTube Music Home shelves, Moods, Playlists, and Liked Songs
 * to disk so the full YouTube Music feed & mixes appear immediately on cold app launch.
 */
@Singleton
class YtMusicFeedCache @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val cacheFile: File by lazy { File(context.filesDir, "ytmusic_feed_cache.json") }
    private val _liveFeed = MutableStateFlow(CachedYtMusicFeed())
    val liveFeed: StateFlow<CachedYtMusicFeed> = _liveFeed.asStateFlow()

    fun load(): CachedYtMusicFeed {
        val loaded = runCatching {
            if (!cacheFile.exists()) return CachedYtMusicFeed()
            val root = JSONObject(cacheFile.readText(Charsets.UTF_8))
            if (root.optInt("version", 1) < CACHE_VERSION) return CachedYtMusicFeed()
            val shelvesArr = root.optJSONArray("homeShelves") ?: JSONArray()
            val shelves = buildList {
                for (i in 0 until shelvesArr.length()) {
                    val sObj = shelvesArr.optJSONObject(i) ?: continue
                    val itemsArr = sObj.optJSONArray("items") ?: JSONArray()
                    val items = parseItems(itemsArr)
                    if (items.isNotEmpty()) {
                        add(
                            YtMusicHomeShelf(
                                title = sObj.optString("title"),
                                items = items,
                                isSongList = sObj.optBoolean("isSongList", false)
                            )
                        )
                    }
                }
            }
            val moodsArr = root.optJSONArray("moods") ?: JSONArray()
            val moods = buildList {
                for (i in 0 until moodsArr.length()) {
                    val mObj = moodsArr.optJSONObject(i) ?: continue
                    val title = mObj.optString("title")
                    if (title.isNotBlank()) {
                        add(
                            YtMusicMood(
                                title = title,
                                colorHex = mObj.optLong("colorHex", 0xFF3949ABL),
                                browseId = mObj.optString("browseId"),
                                params = mObj.optString("params"),
                                artworkUrl = mObj.optString("artworkUrl").takeIf { it.isNotBlank() }
                            )
                        )
                    }
                }
            }
            CachedYtMusicFeed(
                signedInKey = root.optString("signedInKey"),
                homeShelves = shelves,
                moods = moods,
                likedSongs = parseItems(root.optJSONArray("likedSongs") ?: JSONArray()),
                playlists = parseItems(root.optJSONArray("playlists") ?: JSONArray())
            )
        }.getOrDefault(CachedYtMusicFeed())
        _liveFeed.value = loaded
        return loaded
    }

    fun save(feed: CachedYtMusicFeed) {
        _liveFeed.value = feed
        runCatching {
            val root = JSONObject()
                .put("version", CACHE_VERSION)
                .put("signedInKey", feed.signedInKey)
                .put("homeShelves", JSONArray().apply {
                    feed.homeShelves.forEach { shelf ->
                        put(
                            JSONObject()
                                .put("title", shelf.title)
                                .put("isSongList", shelf.isSongList)
                                .put("items", itemsToJson(shelf.items))
                        )
                    }
                })
                .put("moods", JSONArray().apply {
                    feed.moods.forEach { m ->
                        put(
                            JSONObject()
                                .put("title", m.title)
                                .put("colorHex", m.colorHex)
                                .put("browseId", m.browseId)
                                .put("params", m.params)
                                .put("artworkUrl", m.artworkUrl.orEmpty())
                        )
                    }
                })
                .put("likedSongs", itemsToJson(feed.likedSongs))
                .put("playlists", itemsToJson(feed.playlists))
            cacheFile.writeText(root.toString(), Charsets.UTF_8)
        }
    }

    fun clear() {
        _liveFeed.value = CachedYtMusicFeed()
        runCatching { cacheFile.delete() }
    }

    private fun itemsToJson(items: List<YtMusicItem>): JSONArray = JSONArray().apply {
        items.forEach { item ->
            put(itemToJson(item))
        }
    }

    private fun itemToJson(item: YtMusicItem): JSONObject =
        JSONObject()
            .put("id", item.id)
            .put("title", item.title)
            .put("subtitle", item.subtitle)
            .put("artist", item.artist)
            .put("album", item.album)
            .put("artworkUrl", item.artworkUrl ?: "")
            .put("durationSec", item.durationSec)
            .put("kind", item.kind.name)
            .put("browseId", item.browseId ?: "")
            .put("playlistId", item.playlistId ?: "")
            .put("musicVideoType", item.musicVideoType ?: "")
            .apply {
                item.counterpart?.let { put("counterpart", itemToJson(it)) }
            }

    private fun parseItems(arr: JSONArray): List<YtMusicItem> = buildList {
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            parseItem(o)?.let(::add)
        }
    }

    private fun parseItem(o: JSONObject): YtMusicItem? {
        val id = o.optString("id")
        val title = o.optString("title")
        if (id.isBlank() || title.isBlank()) return null
        val kind = runCatching { YtMusicItemKind.valueOf(o.optString("kind")) }
            .getOrDefault(YtMusicItemKind.SONG)
        return YtMusicItem(
            id = id,
            title = title,
            subtitle = o.optString("subtitle"),
            artist = o.optString("artist"),
            album = o.optString("album"),
            artworkUrl = o.optString("artworkUrl").takeIf { it.isNotBlank() },
            durationSec = o.optInt("durationSec", 0),
            kind = kind,
            browseId = o.optString("browseId").takeIf { it.isNotBlank() },
            playlistId = o.optString("playlistId").takeIf { it.isNotBlank() },
            musicVideoType = o.optString("musicVideoType").takeIf { it.isNotBlank() },
            counterpart = o.optJSONObject("counterpart")?.let(::parseItem)
        )
    }

    companion object {
        private const val CACHE_VERSION = 2
    }
}
