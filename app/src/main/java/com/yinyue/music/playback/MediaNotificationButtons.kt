package com.yinyue.music.playback

import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.SessionCommand
import com.google.common.collect.ImmutableList

/**
 * The five controls exposed by both the MediaStyle notification and the platform media
 * notification: shuffle, previous, play/pause, next, repeat.
 */
@OptIn(UnstableApi::class)
object MediaNotificationButtons {

    const val ACTION_TOGGLE_SHUFFLE = "com.yinyue.music.notification.TOGGLE_SHUFFLE"
    const val ACTION_CYCLE_REPEAT = "com.yinyue.music.notification.CYCLE_REPEAT"

    fun shuffleCommand(): SessionCommand = SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY)

    fun repeatCommand(): SessionCommand = SessionCommand(ACTION_CYCLE_REPEAT, Bundle.EMPTY)

    fun fullPreferences(player: Player): ImmutableList<CommandButton> =
        ImmutableList.of(
            shuffleButton(player),
            previousButton(),
            playPauseButton(player),
            nextButton(),
            repeatButton(player),
        )

    private fun shuffleButton(player: Player): CommandButton =
        CommandButton.Builder(
            if (player.shuffleModeEnabled) {
                CommandButton.ICON_SHUFFLE_ON
            } else {
                CommandButton.ICON_SHUFFLE_OFF
            },
        )
            .setSessionCommand(shuffleCommand())
            .setDisplayName("随机播放")
            .setSlots(CommandButton.SLOT_BACK_SECONDARY)
            .build()

    private fun previousButton(): CommandButton =
        CommandButton.Builder(CommandButton.ICON_PREVIOUS)
            .setPlayerCommand(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            .setDisplayName("上一首")
            .setSlots(CommandButton.SLOT_BACK)
            .build()

    private fun playPauseButton(player: Player): CommandButton =
        CommandButton.Builder(
            if (player.playWhenReady) CommandButton.ICON_PAUSE else CommandButton.ICON_PLAY,
        )
            .setPlayerCommand(Player.COMMAND_PLAY_PAUSE)
            .setDisplayName(if (player.playWhenReady) "暂停" else "播放")
            .setSlots(CommandButton.SLOT_CENTRAL)
            .build()

    private fun nextButton(): CommandButton =
        CommandButton.Builder(CommandButton.ICON_NEXT)
            .setPlayerCommand(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            .setDisplayName("下一首")
            .setSlots(CommandButton.SLOT_FORWARD)
            .build()

    private fun repeatButton(player: Player): CommandButton {
        val icon = when (player.repeatMode) {
            Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE
            Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL
            else -> CommandButton.ICON_REPEAT_OFF
        }
        return CommandButton.Builder(icon)
            .setSessionCommand(repeatCommand())
            .setDisplayName("循环播放")
            .setSlots(CommandButton.SLOT_FORWARD_SECONDARY)
            .build()
    }
}
