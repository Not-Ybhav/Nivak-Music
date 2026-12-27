package com.nivak.player.widget

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nivak.player.R
import org.json.JSONArray
import org.json.JSONObject

internal object NivakWidgetKeys {
    val IS_AVAILABLE = booleanPreferencesKey("w_is_available")
    val CURRENT_MEDIA_ID = stringPreferencesKey("w_current_media_id")
    val TRACK_TITLE = stringPreferencesKey("w_track_title")
    val TRACK_ARTIST = stringPreferencesKey("w_track_artist")
    val IS_PLAYING = booleanPreferencesKey("w_is_playing")
    val ART_PATH = stringPreferencesKey("w_art_path")
    val DOMINANT_COLOR = intPreferencesKey("w_dominant_color")
    val PLAYBACK_POSITION = floatPreferencesKey("w_playback_position")
    val RECENT_ITEMS_JSON = stringPreferencesKey("w_recent_items_json")
    val UP_NEXT_ITEMS_JSON = stringPreferencesKey("w_up_next_items_json")
    val INSIGHTS_JSON = stringPreferencesKey("w_insights_json")
}

@Immutable
data class WidgetMediaItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val artPath: String? = null,
    val queueIndex: Int = -1
) {
    fun widgetItemId(): Long = (id.hashCode().toLong() shl 16) xor queueIndex.toLong()
}

@Immutable
data class WidgetInsightSection(
    val title: String,
    val lines: List<String>,
    val emptyMessage: String
)

@Immutable
data class WidgetInsightsState(
    val listeningTime: String,
    val totalPlays: String,
    val topSongSummary: String?,
    val topArtists: List<String>,
    val topGenres: List<String>,
    val recommendations: List<String>
)

internal object WidgetJsonCodec {
    fun encodeMediaItems(items: List<WidgetMediaItem>): String {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("t", item.title)
                    put("s", item.subtitle)
                    if (!item.artPath.isNullOrBlank()) put("a", item.artPath)
                    put("q", item.queueIndex)
                }
            )
        }
        return arr.toString()
    }

    fun decodeMediaItems(raw: String?): List<WidgetMediaItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val title = obj.optString("t")
                    if (id.isBlank() || title.isBlank()) continue
                    add(
                        WidgetMediaItem(
                            id = id,
                            title = title,
                            subtitle = obj.optString("s"),
                            artPath = obj.optString("a").takeIf { it.isNotBlank() },
                            queueIndex = obj.optInt("q", -1)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun encodeInsights(state: WidgetInsightsState): String =
        JSONObject().apply {
            put("time", state.listeningTime)
            put("plays", state.totalPlays)
            if (!state.topSongSummary.isNullOrBlank()) put("top", state.topSongSummary)
            put("artists", JSONArray(state.topArtists))
            put("genres", JSONArray(state.topGenres))
            put("recs", JSONArray(state.recommendations))
        }.toString()

    fun decodeInsights(raw: String?): WidgetInsightsState? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val obj = JSONObject(raw)
            fun strList(key: String): List<String> {
                val arr = obj.optJSONArray(key) ?: return emptyList()
                return buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        arr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }
            WidgetInsightsState(
                listeningTime = obj.optString("time", "0m"),
                totalPlays = obj.optString("plays", "0"),
                topSongSummary = obj.optString("top").takeIf { it.isNotBlank() },
                topArtists = strList("artists"),
                topGenres = strList("genres"),
                recommendations = strList("recs")
            )
        }.getOrNull()
    }
}

internal fun Preferences.widgetRecentItems(): List<WidgetMediaItem> =
    WidgetJsonCodec.decodeMediaItems(this[NivakWidgetKeys.RECENT_ITEMS_JSON])

internal fun Preferences.widgetUpNextItems(): List<WidgetMediaItem> =
    WidgetJsonCodec.decodeMediaItems(this[NivakWidgetKeys.UP_NEXT_ITEMS_JSON])

internal fun Preferences.toWidgetInsightsState(context: Context): WidgetInsightsState =
    WidgetJsonCodec.decodeInsights(this[NivakWidgetKeys.INSIGHTS_JSON]) ?: WidgetInsightsState(
        listeningTime = "0m",
        totalPlays = "0",
        topSongSummary = null,
        topArtists = emptyList(),
        topGenres = emptyList(),
        recommendations = emptyList()
    )

internal fun chooseResponsiveColumns(
    availableWidthDp: Float,
    minTileDp: Float = 66f,
    spacingDp: Float = 8f,
    maxColumns: Int = 4
): Int {
    if (availableWidthDp <= minTileDp) return 1
    var cols = ((availableWidthDp + spacingDp) / (minTileDp + spacingDp)).toInt()
    if (cols < 1) cols = 1
    return cols.coerceAtMost(maxColumns)
}
