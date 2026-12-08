package com.yinyue.music.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.yinyue.music.MainActivity
import com.yinyue.music.R
import com.yinyue.music.domain.model.Track

/** Writes the latest playback summary and refreshes every placed home-screen widget. */
object MusicWidgetUpdater {

    const val PREFS_NAME = "playback_state"
    const val KEY_TITLE = "widget_title"
    const val KEY_ARTIST = "widget_artist"
    const val KEY_IS_PLAYING = "widget_is_playing"

    fun update(context: Context, track: Track?, isPlaying: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TITLE, track?.title.orEmpty())
            .putString(KEY_ARTIST, track?.displayArtist.orEmpty())
            .putBoolean(KEY_IS_PLAYING, isPlaying)
            .apply()
        updateAll(context)
    }

    fun updateAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(
            ComponentName(context, MusicWidgetProvider::class.java),
        )
        if (ids.isEmpty()) return
        val views = buildViews(context)
        ids.forEach { manager.updateAppWidget(it, views) }
    }

    fun buildViews(context: Context): RemoteViews {
        val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val title = preferences.getString(KEY_TITLE, "").orEmpty()
        val artist = preferences.getString(KEY_ARTIST, "").orEmpty()
        val isPlaying = preferences.getBoolean(KEY_IS_PLAYING, false)
        return RemoteViews(context.packageName, R.layout.widget_music).apply {
            setTextViewText(
                R.id.widget_title,
                title.ifBlank { context.getString(R.string.app_name) },
            )
            setTextViewText(
                R.id.widget_artist,
                artist.ifBlank { "本地音乐" },
            )
            setImageViewResource(
                R.id.widget_play_pause,
                if (isPlaying) android.R.drawable.ic_media_pause
                else android.R.drawable.ic_media_play,
            )
            setContentDescription(
                R.id.widget_play_pause,
                if (isPlaying) "暂停" else "播放",
            )
            setOnClickPendingIntent(R.id.widget_root, openApp(context))
            setOnClickPendingIntent(R.id.widget_previous, control(context, MusicWidgetProvider.ACTION_PREVIOUS, 1))
            setOnClickPendingIntent(R.id.widget_play_pause, control(context, MusicWidgetProvider.ACTION_TOGGLE, 2))
            setOnClickPendingIntent(R.id.widget_next, control(context, MusicWidgetProvider.ACTION_NEXT, 3))
        }
    }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun control(context: Context, action: String, requestCode: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            requestCode,
            Intent(context, MusicWidgetProvider::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
}
