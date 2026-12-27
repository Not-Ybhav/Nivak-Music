package com.nivak.player.widget

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import com.nivak.player.player.MusicService

internal object WidgetServiceBridge {
    fun dispatch(context: Context, action: String, configure: (Intent.() -> Unit)? = null) {
        val intent = Intent(context, MusicService::class.java).apply {
            this.action = action
            configure?.invoke(this)
        }
        runCatching {
            context.startService(intent)
        }.onFailure {
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }
    }
}

class PlayPauseWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetServiceBridge.dispatch(context, MusicService.ACTION_WIDGET_PLAY_PAUSE)
    }
}

class SkipNextWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetServiceBridge.dispatch(context, MusicService.ACTION_WIDGET_NEXT)
    }
}

class SkipPrevWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetServiceBridge.dispatch(context, MusicService.ACTION_WIDGET_PREV)
    }
}

class PlayQueueItemWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val qIdx = parameters[WidgetActionKeys.QueueIndex] ?: -1
        val mediaId = parameters[WidgetActionKeys.MediaId]
        WidgetServiceBridge.dispatch(context, MusicService.ACTION_WIDGET_PLAY_QUEUE_INDEX) {
            putExtra(MusicService.EXTRA_WIDGET_QUEUE_INDEX, qIdx)
            if (!mediaId.isNullOrBlank()) putExtra(MusicService.EXTRA_WIDGET_MEDIA_ID, mediaId)
        }
    }
}

class PlaySongWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val mediaId = parameters[WidgetActionKeys.MediaId] ?: return
        WidgetServiceBridge.dispatch(context, MusicService.ACTION_WIDGET_PLAY_SONG) {
            putExtra(MusicService.EXTRA_WIDGET_MEDIA_ID, mediaId)
        }
    }
}
