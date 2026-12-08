package com.yinyue.music.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.yinyue.music.playback.PlaybackService

/**
 * Small home-screen media widget. Controls connect to the existing Media3 session, so the widget
 * does not create a second player or keep its own audio state.
 */
class MusicWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        appWidgetIds.forEach { id ->
            appWidgetManager.updateAppWidget(id, MusicWidgetUpdater.buildViews(context))
        }
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        MusicWidgetUpdater.updateAll(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_TOGGLE, ACTION_NEXT, ACTION_PREVIOUS -> {
                handleControl(context, intent.action.orEmpty())
            }

            else -> super.onReceive(context, intent)
        }
    }

    private fun handleControl(context: Context, action: String) {
        val pendingResult = goAsync()
        val token = SessionToken(
            context,
            ComponentName(context, PlaybackService::class.java),
        )
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener(
            {
                runCatching {
                    val controller = future.get()
                    when (action) {
                        ACTION_TOGGLE -> {
                            if (controller.isPlaying) {
                                controller.pause()
                            } else if (controller.mediaItemCount > 0) {
                                if (controller.playbackState == androidx.media3.common.Player.STATE_IDLE) {
                                    controller.prepare()
                                }
                                controller.play()
                            }
                        }

                        ACTION_NEXT -> {
                            if (controller.hasNextMediaItem()) controller.seekToNextMediaItem()
                        }

                        ACTION_PREVIOUS -> {
                            if (controller.currentPosition > 3_000L ||
                                !controller.hasPreviousMediaItem()
                            ) {
                                controller.seekTo(0L)
                            } else {
                                controller.seekToPreviousMediaItem()
                            }
                        }
                    }
                    controller.release()
                }
                MediaController.releaseFuture(future)
                pendingResult.finish()
                Handler(Looper.getMainLooper()).postDelayed(
                    { MusicWidgetUpdater.updateAll(context) },
                    700L,
                )
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    companion object {
        const val ACTION_TOGGLE = "com.yinyue.music.widget.TOGGLE"
        const val ACTION_NEXT = "com.yinyue.music.widget.NEXT"
        const val ACTION_PREVIOUS = "com.yinyue.music.widget.PREVIOUS"
    }
}
