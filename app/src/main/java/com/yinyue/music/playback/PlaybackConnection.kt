package com.yinyue.music.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.yinyue.music.domain.model.RepeatMode
import com.yinyue.music.domain.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class PlaybackSnapshot(
    val connected: Boolean = false,
    val currentTrackId: String? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val queueTrackIds: List<String> = emptyList(),
    val currentIndex: Int = -1,
    val isShuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.Off,
    val errorMessage: String? = null,
)

class PlaybackConnection(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var tickerJob: Job? = null
    private var pendingAction: (() -> Unit)? = null
    private var crossfadeJob: Job? = null
    private var crossfadeSeconds = 0
    private var fadingOut = false
    private var lastTrackId: String? = null
    private var lastPositionMs = 0L

    private val _state = MutableStateFlow(PlaybackSnapshot())
    val state: StateFlow<PlaybackSnapshot> = _state.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            publish(player)
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.value = _state.value.copy(
                isPlaying = false,
                errorMessage = error.localizedMessage ?: "播放失败",
            )
        }
    }

    fun connect() {
        if (controller != null || controllerFuture != null) return
        val token = SessionToken(
            context,
            ComponentName(context, PlaybackService::class.java),
        )
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching {
                    val connected = future.get()
                    controller = connected
                    connected.addListener(listener)
                    _state.value = _state.value.copy(connected = true)
                    publish(connected)
                    pendingAction?.invoke()
                    pendingAction = null
                    startTicker()
                }.onFailure {
                    _state.value = _state.value.copy(
                        connected = false,
                        errorMessage = "无法连接播放服务",
                    )
                }
            },
            MoreExecutors.directExecutor(),
        )
    }

    fun playQueue(tracks: List<Track>, startIndex: Int) {
        if (tracks.isEmpty()) return
        val safeIndex = startIndex.coerceIn(tracks.indices)
        runWhenConnected {
            val mediaController = controller ?: return@runWhenConnected
            val items = tracks.map { it.toMediaItem() }
            mediaController.setMediaItems(items, safeIndex, 0L)
            mediaController.prepare()
            mediaController.play()
        }
    }

    fun restoreQueue(tracks: List<Track>, startIndex: Int, positionMs: Long) {
        if (tracks.isEmpty()) return
        runWhenConnected {
            val mediaController = controller ?: return@runWhenConnected
            if (mediaController.mediaItemCount > 0) return@runWhenConnected
            val items = tracks.map { it.toMediaItem() }
            mediaController.setMediaItems(items, startIndex.coerceIn(tracks.indices), positionMs)
            mediaController.prepare()
        }
    }

    fun playQueueItem(index: Int) {
        val mediaController = controller ?: return
        if (index in 0 until mediaController.mediaItemCount) {
            mediaController.seekToDefaultPosition(index)
            mediaController.play()
        }
    }

    fun addToQueue(track: Track) {
        runWhenConnected {
            val mediaController = controller ?: return@runWhenConnected
            if (mediaController.mediaItemCount == 0) {
                mediaController.setMediaItem(track.toMediaItem())
                mediaController.prepare()
            } else {
                mediaController.addMediaItem(track.toMediaItem())
            }
        }
    }

    fun playNext(track: Track) {
        runWhenConnected {
            val mediaController = controller ?: return@runWhenConnected
            val index = if (mediaController.mediaItemCount == 0) {
                0
            } else {
                (mediaController.currentMediaItemIndex + 1).coerceIn(0, mediaController.mediaItemCount)
            }
            mediaController.addMediaItem(index, track.toMediaItem())
            mediaController.prepare()
        }
    }

    fun pause() {
        controller?.pause()
    }

    fun togglePlayPause() {
        runWhenConnected {
            val mediaController = controller ?: return@runWhenConnected
            if (mediaController.isPlaying) {
                mediaController.pause()
            } else {
                if (mediaController.mediaItemCount > 0) {
                    if (mediaController.playbackState == Player.STATE_IDLE) {
                        mediaController.prepare()
                    }
                    mediaController.play()
                }
            }
        }
    }

    fun next() {
        controller?.let {
            if (it.hasNextMediaItem()) it.seekToNextMediaItem()
        }
    }

    fun previous() {
        controller?.let {
            if (it.currentPosition > 3_000L || !it.hasPreviousMediaItem()) {
                it.seekTo(0L)
            } else {
                it.seekToPreviousMediaItem()
            }
        }
    }

    fun seekToFraction(fraction: Float) {
        val mediaController = controller ?: return
        val duration = mediaController.duration.takeIf { it > 0 && it != C.TIME_UNSET }
            ?: return
        mediaController.seekTo((duration * fraction.coerceIn(0f, 1f)).toLong())
        publish(mediaController)
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs.coerceAtLeast(0L))
        controller?.let(::publish)
    }

    fun toggleShuffle() {
        controller?.let {
            it.shuffleModeEnabled = !it.shuffleModeEnabled
            publish(it)
        }
    }

    fun cycleRepeatMode() {
        controller?.let {
            it.repeatMode = when (it.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
            publish(it)
        }
    }

    fun removeQueueItem(index: Int) {
        val mediaController = controller ?: return
        if (index in 0 until mediaController.mediaItemCount) {
            mediaController.removeMediaItem(index)
            publish(mediaController)
        }
    }

    /**
     * Applies the safe, single-player crossfade equivalent: gain fades down near the end of a
     * track and back up when the next track starts. ExoPlayer's Media3 session exposes one player,
     * so a true overlapping dual-player crossfade is intentionally not attempted.
     */
    fun configureCrossfade(seconds: Int) {
        crossfadeSeconds = seconds.coerceIn(0, 12)
        if (crossfadeSeconds == 0) {
            crossfadeJob?.cancel()
            fadingOut = false
            controller?.let { runCatching { it.volume = 1f } }
        }
    }

    fun release() {
        tickerJob?.cancel()
        crossfadeJob?.cancel()
        controller?.removeListener(listener)
        controller?.release()
        controller = null
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
    }

    private fun runWhenConnected(action: () -> Unit) {
        if (controller != null) {
            action()
        } else {
            pendingAction = action
            connect()
        }
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive) {
                controller?.let(::publish)
                delay(500L)
            }
        }
    }

    private fun publish(player: Player) {
        val currentId = player.currentMediaItem?.mediaId
        maybeCrossfade(player)
        val queue = buildList {
            for (index in 0 until player.mediaItemCount) {
                add(player.getMediaItemAt(index).mediaId)
            }
        }
        _state.value = PlaybackSnapshot(
            connected = true,
            currentTrackId = currentId,
            isPlaying = player.isPlaying,
            isBuffering = player.playbackState == Player.STATE_BUFFERING,
            positionMs = player.currentPosition.coerceAtLeast(0L),
            durationMs = player.duration.takeIf { it > 0 && it != C.TIME_UNSET } ?: 0L,
            queueTrackIds = queue,
            currentIndex = player.currentMediaItemIndex,
            isShuffleEnabled = player.shuffleModeEnabled,
            repeatMode = when (player.repeatMode) {
                Player.REPEAT_MODE_ALL -> RepeatMode.All
                Player.REPEAT_MODE_ONE -> RepeatMode.One
                else -> RepeatMode.Off
            },
            errorMessage = null,
        )
    }

    private fun maybeCrossfade(player: Player) {
        if (crossfadeSeconds <= 0) {
            if (fadingOut) {
                crossfadeJob?.cancel()
                fadingOut = false
                runCatching { player.volume = 1f }
            }
            lastTrackId = player.currentMediaItem?.mediaId
            return
        }
        val currentId = player.currentMediaItem?.mediaId
        val position = player.currentPosition
        if (currentId == lastTrackId && fadingOut && position + 5_000L < lastPositionMs) {
            // Repeat-one or manual restart: the media id does not change but playback wrapped.
            fadeIn(player)
            fadingOut = false
            lastPositionMs = position
            return
        }
        if (currentId != lastTrackId) {
            lastTrackId = currentId
            lastPositionMs = position
            if (fadingOut && player.isPlaying) {
                fadeIn(player)
            } else {
                runCatching { player.volume = 1f }
                crossfadeJob?.cancel()
            }
            fadingOut = false
            return
        }
        lastPositionMs = position
        if (!player.isPlaying) {
            if (fadingOut) {
                crossfadeJob?.cancel()
                fadingOut = false
                runCatching { player.volume = 1f }
            }
            return
        }
        if (fadingOut) return
        val duration = player.duration
        if (duration <= 0L) return
        val remaining = duration - player.currentPosition
        val fadeWindow = crossfadeSeconds * 1_000L
        if (remaining in 1..fadeWindow) {
            fadingOut = true
            fadeOut(player, remaining)
        }
    }

    private fun fadeOut(player: Player, remainingMs: Long) {
        crossfadeJob?.cancel()
        crossfadeJob = scope.launch {
            val steps = (remainingMs / 100L).coerceIn(1L, 120L).toInt()
            for (step in steps downTo 0) {
                runCatching { player.volume = step.toFloat() / steps }
                delay(100L)
            }
        }
    }

    private fun fadeIn(player: Player) {
        crossfadeJob?.cancel()
        crossfadeJob = scope.launch {
            val steps = 10
            for (step in 1..steps) {
                runCatching { player.volume = step.toFloat() / steps }
                delay(80L)
            }
            runCatching { player.volume = 1f }
        }
    }

    private fun Track.toMediaItem(): MediaItem {
        val artworkUri = artworkPath?.let { path -> Uri.fromFile(File(path)) }
        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(displayArtist)
                    .setAlbumTitle(displayAlbum)
                    .setArtworkUri(artworkUri)
                    .setIsPlayable(true)
                    .build(),
            )
            .build()
    }
}
