package com.nivak.player.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

data class AutoMixStatus(
    val isMixing: Boolean = false,
    val progress: Float = 0f,
    val swapNonce: Long = 0L,
    val statusText: String = ""
)

/**
 * Shared singleton coordinator bridging MusicService's real dual-ExoPlayer crossfade engine
 * with PlaybackController's UI state & track transition animations.
 */
@Singleton
class AutoMixStateHolder @Inject constructor() {
    private val _status = MutableStateFlow(AutoMixStatus())
    val status: StateFlow<AutoMixStatus> = _status.asStateFlow()

    @Volatile
    var sleepEndOfTrack: Boolean = false

    fun updateMixing(isMixing: Boolean, progress: Float, statusText: String = if (isMixing) "Mixing ${(progress.coerceIn(0f, 1f) * 100).toInt()}%" else "") {
        _status.update {
            it.copy(
                isMixing = isMixing,
                progress = progress.coerceIn(0f, 1f),
                statusText = statusText
            )
        }
    }

    fun updateStatusText(text: String) {
        _status.update {
            if (it.statusText == text) it else it.copy(statusText = text)
        }
    }

    fun markSwapped() {
        _status.update {
            AutoMixStatus(
                isMixing = false,
                progress = 0f,
                swapNonce = it.swapNonce + 1L,
                statusText = "Swapped ✓"
            )
        }
    }

    fun reset(statusText: String = "") {
        _status.update {
            if (!it.isMixing && it.progress == 0f && it.statusText == statusText) it
            else it.copy(isMixing = false, progress = 0f, statusText = statusText)
        }
    }
}
