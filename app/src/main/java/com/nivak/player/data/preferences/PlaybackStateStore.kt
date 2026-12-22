package com.nivak.player.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nivak.player.domain.model.RepeatModeState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

private val Context.playbackStateDataStore: DataStore<Preferences> by preferencesDataStore(name = "nivak_playback_state")

data class PersistedPlaybackState(
    val queueIds: List<Long>,
    val currentIndex: Int,
    val positionMs: Long,
    val shuffleEnabled: Boolean,
    val repeatMode: RepeatModeState
)

@Singleton
class PlaybackStateStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val QUEUE_IDS = stringPreferencesKey("queue_ids")
        val CURRENT_INDEX = intPreferencesKey("current_index")
        val POSITION_MS = longPreferencesKey("position_ms")
        val SHUFFLE = booleanPreferencesKey("shuffle")
        val REPEAT = stringPreferencesKey("repeat")
    }

    suspend fun save(state: PersistedPlaybackState) {
        context.playbackStateDataStore.edit { prefs ->
            // Store up to 500 IDs to keep preference writes fast and compact
            prefs[Keys.QUEUE_IDS] = state.queueIds.take(500).joinToString(",")
            prefs[Keys.CURRENT_INDEX] = state.currentIndex
            prefs[Keys.POSITION_MS] = state.positionMs
            prefs[Keys.SHUFFLE] = state.shuffleEnabled
            prefs[Keys.REPEAT] = state.repeatMode.name
        }
    }

    suspend fun load(): PersistedPlaybackState {
        val prefs = context.playbackStateDataStore.data.first()
        val ids = prefs[Keys.QUEUE_IDS]
            ?.split(",")
            ?.mapNotNull { it.trim().toLongOrNull() }
            ?: emptyList()
        val repeat = prefs[Keys.REPEAT]?.let {
            runCatching { RepeatModeState.valueOf(it) }.getOrDefault(RepeatModeState.OFF)
        } ?: RepeatModeState.OFF
        return PersistedPlaybackState(
            queueIds = ids,
            currentIndex = (prefs[Keys.CURRENT_INDEX] ?: 0).coerceAtLeast(0),
            positionMs = (prefs[Keys.POSITION_MS] ?: 0L).coerceAtLeast(0L),
            shuffleEnabled = prefs[Keys.SHUFFLE] ?: false,
            repeatMode = repeat
        )
    }
}
