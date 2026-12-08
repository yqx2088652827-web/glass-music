package com.yinyue.music.playback

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.common.Player
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionError
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.ListeningExecutorService
import com.google.common.util.concurrent.MoreExecutors
import com.yinyue.music.MainActivity
import com.yinyue.music.R
import com.yinyue.music.data.db.MusicDatabase
import com.yinyue.music.data.settings.SettingsRepository
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/**
 * Foreground media service. It is a [MediaLibraryService] so the same session can power the
 * system media notification and a minimal Android Auto / Automotive browse tree, without
 * uploading anything. The browse tree is built from the local SQLite library only.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {

    private var mediaSession: MediaLibrarySession? = null
    private val libraryExecutor: ListeningExecutorService =
        MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor())
    private val database by lazy { MusicDatabase(this) }

    private val libraryCallback = object : MediaLibrarySession.Callback {
        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> =
            Futures.immediateFuture(LibraryResult.ofItem(rootItem(), params))

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<com.google.common.collect.ImmutableList<MediaItem>>> =
            libraryExecutor.submit(
                Callable {
                    runCatching {
                        LibraryResult.ofItemList(children(parentId, page, pageSize), params)
                    }.getOrElse {
                        LibraryResult.ofError(SessionError.ERROR_IO, params)
                    }
                },
            )

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> =
            libraryExecutor.submit(
                Callable {
                    val item = queryTrack(mediaId)
                    if (item != null) {
                        LibraryResult.ofItem(item, null)
                    } else {
                        LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
                    }
                },
            )

        override fun onConnectAsync(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.ConnectionResult> {
            val defaults = if (controller.isTrusted) {
                MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
            } else {
                MediaSession.ConnectionResult.DEFAULT_UNTRUSTED_SESSION_AND_LIBRARY_COMMANDS
            }
            val commands = defaults.buildUpon()
                .add(MediaNotificationButtons.shuffleCommand())
                .add(MediaNotificationButtons.repeatCommand())
                .build()
            return Futures.immediateFuture(
                MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
                    .setAvailableSessionCommands(commands)
                    .build(),
            )
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: androidx.media3.session.SessionCommand,
            args: android.os.Bundle,
        ): ListenableFuture<SessionResult> {
            val player = session.player
            when (customCommand.customAction) {
                MediaNotificationButtons.ACTION_TOGGLE_SHUFFLE -> {
                    player.shuffleModeEnabled = !player.shuffleModeEnabled
                }

                MediaNotificationButtons.ACTION_CYCLE_REPEAT -> {
                    player.repeatMode = when (player.repeatMode) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                }

                else -> {
                    return Futures.immediateFuture(
                        SessionResult(SessionError.ERROR_NOT_SUPPORTED),
                    )
                }
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> =
            Futures.immediateFuture(LibraryResult.ofVoid(params))

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<com.google.common.collect.ImmutableList<MediaItem>>> =
            Futures.immediateFuture(LibraryResult.ofItemList(emptyList(), params))
    }

    override fun onCreate() {
        super.onCreate()

        val settings = SettingsRepository(this).load()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            // When gapless is on, ExoPlayer keeps adjacent compatible tracks on the same audio
            // pipeline. Turning it off inserts the conventional end-of-track pause.
            .setPauseAtEndOfMediaItems(!settings.gaplessPlayback)
            .build()

        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        setMediaNotificationProvider(FiveButtonMediaNotificationProvider(this))

        mediaSession = MediaLibrarySession.Builder(this, player, libraryCallback)
            .setSessionActivity(sessionActivity)
            .setMediaButtonPreferences(MediaNotificationButtons.fullPreferences(player))
            .build()

        // Refresh the platform media controls when the button icons depend on player state.
        player.addListener(
            object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) {
                    mediaSession?.setMediaButtonPreferences(
                        MediaNotificationButtons.fullPreferences(player),
                    )
                }
            },
        )
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        libraryExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun rootItem(): MediaItem = MediaItem.Builder()
        .setMediaId(ROOT_ID)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle("音乐")
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                .build(),
        )
        .build()

    private fun songsFolderItem(): MediaItem = MediaItem.Builder()
        .setMediaId(SONGS_ID)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle("全部歌曲")
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                .build(),
        )
        .build()

    private fun children(
        parentId: String,
        page: Int,
        pageSize: Int,
    ): List<MediaItem> {
        val items = when (parentId) {
            ROOT_ID -> listOf(songsFolderItem())
            SONGS_ID -> queryTracks()
            else -> emptyList()
        }
        if (page <= 0 || pageSize <= 0) return items
        val start = (page - 1) * pageSize
        if (start >= items.size) return emptyList()
        return items.subList(start, minOf(items.size, start + pageSize))
    }

    private fun queryTracks(): List<MediaItem> {
        val result = mutableListOf<MediaItem>()
        database.readableDatabase.rawQuery(
            "SELECT id, uri, title, artist, album, artwork_path FROM tracks " +
                "WHERE file_state = 0 ORDER BY title COLLATE NOCASE ASC",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += cursor.toMediaItem()
            }
        }
        return result
    }

    private fun queryTrack(mediaId: String): MediaItem? {
        return database.readableDatabase.rawQuery(
            "SELECT id, uri, title, artist, album, artwork_path FROM tracks WHERE id = ?",
            arrayOf(mediaId),
        ).use { cursor ->
            if (cursor.moveToNext()) cursor.toMediaItem() else null
        }
    }

    private fun android.database.Cursor.toMediaItem(): MediaItem {
        val artwork = getString(5)?.let { File(it) }?.takeIf(File::exists)
        return MediaItem.Builder()
            .setMediaId(getLong(0).toString())
            .setUri(Uri.parse(getString(1)))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(getString(2))
                    .setArtist(getString(3).orEmpty())
                    .setAlbumTitle(getString(4).orEmpty())
                    .setArtworkUri(artwork?.let(Uri::fromFile))
                    .setIsPlayable(true)
                    .setIsBrowsable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                    .build(),
            )
            .build()
    }

    private companion object {
        const val ROOT_ID = "root"
        const val SONGS_ID = "songs"
    }
}
