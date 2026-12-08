package com.yinyue.music.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.yinyue.music.R

/**
 * Keeps Media3's notification template but exposes the same five transport buttons as the
 * in-app player. The compact notification shows the three system slots; expanding it reveals
 * all five controls, including shuffle and repeat.
 */
@OptIn(UnstableApi::class)
class FiveButtonMediaNotificationProvider(
    context: Context,
) : DefaultMediaNotificationProvider(
    context,
    NotificationIdProvider { DEFAULT_NOTIFICATION_ID },
    DEFAULT_CHANNEL_ID,
    R.string.playback_channel_name,
) {

    override fun getMediaButtons(
        session: MediaSession,
        playerCommands: Player.Commands,
        mediaButtonPreferences: ImmutableList<CommandButton>,
        showPauseButton: Boolean,
    ): ImmutableList<CommandButton> =
        MediaNotificationButtons.fullPreferences(session.player)
}
