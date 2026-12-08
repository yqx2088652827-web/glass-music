package com.yinyue.music.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.yinyue.music.core.util.formatDuration
import com.yinyue.music.data.lyrics.LrcParser
import com.yinyue.music.ui.MusicUiState
import com.yinyue.music.domain.model.RepeatMode
import com.yinyue.music.domain.model.Track
import com.yinyue.music.ui.components.AlbumArtwork
import com.yinyue.music.ui.components.GlassSurface
import com.yinyue.music.ui.components.albumPalette
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlin.math.abs
import kotlin.math.roundToInt
import com.yinyue.music.ui.theme.MusicCornerRadius

@Composable
fun NowPlayingScreen(
    uiState: MusicUiState,
    onClose: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Float) -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onMore: () -> Unit,
    onLyrics: () -> Unit,
    onQueue: () -> Unit,
    onOutput: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val track = uiState.currentTrack ?: return
    val palette = albumPalette(track.artworkSeed)
    val playerHaze = rememberHazeState()
    val duration = track.durationMs.coerceAtLeast(1L)
    val playbackProgress = (uiState.positionMs.toFloat() / duration).coerceIn(0f, 1f)

    var isSeeking by remember(track.id) { mutableStateOf(false) }
    var seekValue by remember(track.id) { mutableFloatStateOf(playbackProgress) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val dismissThreshold = with(LocalDensity.current) { 120.dp.toPx() }
    val lyricsSwipeThreshold = with(LocalDensity.current) { 72.dp.toPx() }
    val shownProgress = if (isSeeking) seekValue else playbackProgress

    val syncedLyrics = remember(track.id, track.lyrics, track.lyricsOffsetMs) {
        track.lyrics
            ?.let(LrcParser::parse)
            .orEmpty()
            .filter { it.text.isNotBlank() }
            .map { line ->
                line.copy(
                    timeMs = (line.timeMs + track.lyricsOffsetMs).coerceAtLeast(0L),
                )
            }
    }
    val currentLyric = remember(syncedLyrics, uiState.positionMs) {
        if (syncedLyrics.isEmpty()) {
            null
        } else {
            val lineIndex = syncedLyrics.indexOfLast { it.timeMs <= uiState.positionMs }
            syncedLyrics[lineIndex.coerceAtLeast(0)].text
        }
    }

    val backdrop = Brush.verticalGradient(
        colors = listOf(
            lerp(palette.first(), Color.Black, 0.22f),
            lerp(palette.last(), Color.Black, 0.58f),
            Color(0xFF060608),
        ),
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .offset { IntOffset(0, dragOffset.roundToInt()) }
            .background(backdrop)
            .pointerInput(Unit) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var totalX = 0f
                    var totalY = 0f
                    var axis = 0 // 0: undecided, 1: horizontal, 2: vertical
                    var cancelled = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.isConsumed) {
                            cancelled = true
                            break
                        }
                        totalX += change.positionChange().x
                        totalY += change.positionChange().y

                        if (axis == 0 && (abs(totalX) > touchSlop || abs(totalY) > touchSlop)) {
                            axis = if (abs(totalX) > abs(totalY)) 1 else 2
                        }
                        if (axis == 1) {
                            change.consume()
                        } else if (axis == 2 && totalY > 0f) {
                            dragOffset = (dragOffset + change.positionChange().y)
                                .coerceAtLeast(0f)
                            change.consume()
                        }

                        if (change.changedToUpIgnoreConsumed()) break
                    }

                    when {
                        cancelled -> dragOffset = 0f
                        axis == 1 && totalX > lyricsSwipeThreshold -> onLyrics()
                        axis == 2 -> {
                            if (dragOffset > dismissThreshold) onClose() else dragOffset = 0f
                        }
                    }
                }
            },
    ) {
        PlayerAtmosphere(
            palette = palette,
            modifier = Modifier.hazeSource(playerHaze),
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
        ) {
            val isLandscape = maxWidth > maxHeight
            Column(Modifier.fillMaxSize()) {
                GlassSurface(
                    hazeState = playerHaze,
                    forceDark = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    PlayerTopBar(onClose = onClose, onMore = onMore)
                }
                val bodyModifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                if (isLandscape) {
                    LandscapePlayerBody(
                        track = track,
                        hazeState = playerHaze,
                        isPlaying = uiState.isPlaying,
                        isShuffleEnabled = uiState.isShuffleEnabled,
                        repeatMode = uiState.repeatMode,
                        currentLyric = currentLyric,
                        shownProgress = shownProgress,
                        duration = duration,
                        onProgressChanged = {
                            isSeeking = true
                            seekValue = it
                        },
                        onProgressChangeFinished = {
                            onSeek(seekValue)
                            isSeeking = false
                        },
                        onToggleFavorite = onToggleFavorite,
                        onLyrics = onLyrics,
                        onTogglePlayPause = onTogglePlayPause,
                        onNext = onNext,
                        onPrevious = onPrevious,
                        onToggleShuffle = onToggleShuffle,
                        onCycleRepeat = onCycleRepeat,
                        onOutput = onOutput,
                        onQueue = onQueue,
                        modifier = bodyModifier,
                    )
                } else {
                    PlayerBody(
                        track = track,
                        hazeState = playerHaze,
                        isPlaying = uiState.isPlaying,
                        isShuffleEnabled = uiState.isShuffleEnabled,
                        repeatMode = uiState.repeatMode,
                        currentLyric = currentLyric,
                        shownProgress = shownProgress,
                        duration = duration,
                        onProgressChanged = {
                            isSeeking = true
                            seekValue = it
                        },
                        onProgressChangeFinished = {
                            onSeek(seekValue)
                            isSeeking = false
                        },
                        onToggleFavorite = onToggleFavorite,
                        onLyrics = onLyrics,
                        onTogglePlayPause = onTogglePlayPause,
                        onNext = onNext,
                        onPrevious = onPrevious,
                        onToggleShuffle = onToggleShuffle,
                        onCycleRepeat = onCycleRepeat,
                        onOutput = onOutput,
                        onQueue = onQueue,
                        modifier = bodyModifier,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerBody(
    track: Track,
    hazeState: HazeState,
    isPlaying: Boolean,
    isShuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    currentLyric: String?,
    shownProgress: Float,
    duration: Long,
    onProgressChanged: (Float) -> Unit,
    onProgressChangeFinished: () -> Unit,
    onToggleFavorite: () -> Unit,
    onLyrics: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOutput: () -> Unit,
    onQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        val artworkSize = minOf(maxWidth * 0.86f, maxHeight * 0.36f)

        Column(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AlbumArtwork(
                    seed = track.artworkSeed,
                    contentDescription = "正在播放：${track.album}",
                    modifier = Modifier
                        .size(artworkSize)
                        .shadow(30.dp, RoundedCornerShape(MusicCornerRadius), clip = false)
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(MusicCornerRadius),
                        ),
                    shape = RoundedCornerShape(MusicCornerRadius),
                    artworkPath = track.artworkPath,
                )

                Column(Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.headlineLarge,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = "${track.displayArtist} · ${track.displayAlbum}",
                                style = MaterialTheme.typography.bodyLarge,
                                color = Color.White.copy(alpha = 0.64f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = onToggleFavorite) {
                            Icon(
                                imageVector = if (track.favorite) {
                                    Icons.Rounded.Favorite
                                } else {
                                    Icons.Rounded.FavoriteBorder
                                },
                                contentDescription = if (track.favorite) "取消收藏" else "收藏",
                                tint = if (track.favorite) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    Color.White.copy(alpha = 0.86f)
                                },
                            )
                        }
                    }
                    if (currentLyric != null) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = currentLyric,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(MusicCornerRadius))
                                .clickable(onClick = onLyrics)
                                .padding(vertical = 2.dp),
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White.copy(alpha = 0.52f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Column(Modifier.fillMaxWidth()) {
                    AppleMusicSeekBar(
                        progress = shownProgress,
                        onProgressChanged = onProgressChanged,
                        onProgressChangeFinished = onProgressChangeFinished,
                    )
                    Row(Modifier.fillMaxWidth()) {
                        Text(
                            text = formatDuration((duration * shownProgress).toLong()),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.54f),
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "-${formatDuration((duration * (1f - shownProgress)).toLong())}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.54f),
                        )
                    }
                }

                PlaybackControls(
                    isPlaying = isPlaying,
                    isShuffleEnabled = isShuffleEnabled,
                    repeatMode = repeatMode,
                    onTogglePlayPause = onTogglePlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onToggleShuffle = onToggleShuffle,
                    onCycleRepeat = onCycleRepeat,
                )
            }

            GlassSurface(
                hazeState = hazeState,
                forceDark = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp),
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    PlayerBottomActions(
                        onLyricsClick = onLyrics,
                        onOutputClick = onOutput,
                        onQueueClick = onQueue,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun LandscapePlayerBody(
    track: Track,
    hazeState: HazeState,
    isPlaying: Boolean,
    isShuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    currentLyric: String?,
    shownProgress: Float,
    duration: Long,
    onProgressChanged: (Float) -> Unit,
    onProgressChangeFinished: () -> Unit,
    onToggleFavorite: () -> Unit,
    onLyrics: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOutput: () -> Unit,
    onQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.padding(vertical = 6.dp)) {
        val artworkColumnWidth = maxWidth * 0.42f
        val artworkSize = minOf(artworkColumnWidth, maxHeight * 0.92f)
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(artworkColumnWidth)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center,
            ) {
                AlbumArtwork(
                    seed = track.artworkSeed,
                    contentDescription = "正在播放：${track.album}",
                    modifier = Modifier
                        .size(artworkSize)
                        .shadow(30.dp, RoundedCornerShape(MusicCornerRadius), clip = false)
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(MusicCornerRadius),
                        ),
                    shape = RoundedCornerShape(MusicCornerRadius),
                    artworkPath = track.artworkPath,
                )
            }
            Spacer(Modifier.width(28.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceEvenly,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${track.displayArtist} · ${track.displayAlbum}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.64f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            imageVector = if (track.favorite) {
                                Icons.Rounded.Favorite
                            } else {
                                Icons.Rounded.FavoriteBorder
                            },
                            contentDescription = if (track.favorite) "取消收藏" else "收藏",
                            tint = if (track.favorite) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                Color.White.copy(alpha = 0.86f)
                            },
                        )
                    }
                }
                if (currentLyric != null) {
                    Text(
                        text = currentLyric,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(MusicCornerRadius))
                            .clickable(onClick = onLyrics)
                            .padding(vertical = 2.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.52f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(Modifier.fillMaxWidth()) {
                    AppleMusicSeekBar(
                        progress = shownProgress,
                        onProgressChanged = onProgressChanged,
                        onProgressChangeFinished = onProgressChangeFinished,
                    )
                    Row(Modifier.fillMaxWidth()) {
                        Text(
                            text = formatDuration((duration * shownProgress).toLong()),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.54f),
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "-${formatDuration((duration * (1f - shownProgress)).toLong())}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.54f),
                        )
                    }
                }
                PlaybackControls(
                    isPlaying = isPlaying,
                    isShuffleEnabled = isShuffleEnabled,
                    repeatMode = repeatMode,
                    onTogglePlayPause = onTogglePlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onToggleShuffle = onToggleShuffle,
                    onCycleRepeat = onCycleRepeat,
                )
                GlassSurface(
                    hazeState = hazeState,
                    forceDark = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp),
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        PlayerBottomActions(
                            onLyricsClick = onLyrics,
                            onOutputClick = onOutput,
                            onQueueClick = onQueue,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppleMusicSeekBar(
    progress: Float,
    onProgressChanged: (Float) -> Unit,
    onProgressChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isDragging by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(progress.coerceIn(0f, 1f), 0f..1f)
                setProgress {
                    onProgressChanged(it)
                    onProgressChangeFinished()
                    true
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { position ->
                    onProgressChanged((position.x / size.width).coerceIn(0f, 1f))
                    onProgressChangeFinished()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { position ->
                        isDragging = true
                        onProgressChanged((position.x / size.width).coerceIn(0f, 1f))
                    },
                    onHorizontalDrag = { change, _ ->
                        onProgressChanged((change.position.x / size.width).coerceIn(0f, 1f))
                        change.consume()
                    },
                    onDragEnd = {
                        isDragging = false
                        onProgressChangeFinished()
                    },
                    onDragCancel = {
                        isDragging = false
                        onProgressChangeFinished()
                    },
                )
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val trackHeight = 3.5f.dp.toPx()
            val thumbRadius = if (isDragging) 8.5f.dp.toPx() else 7f.dp.toPx()
            val startX = thumbRadius
            val endX = size.width - thumbRadius
            val centerY = size.height / 2f
            val fraction = progress.coerceIn(0f, 1f)
            val thumbX = startX + (endX - startX) * fraction
            val cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)

            drawRoundRect(
                color = Color.White.copy(alpha = 0.22f),
                topLeft = Offset(startX, centerY - trackHeight / 2f),
                size = Size((endX - startX).coerceAtLeast(0f), trackHeight),
                cornerRadius = cornerRadius,
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.94f),
                topLeft = Offset(startX, centerY - trackHeight / 2f),
                size = Size((thumbX - startX).coerceAtLeast(0f), trackHeight),
                cornerRadius = cornerRadius,
            )
            drawCircle(
                color = Color.White,
                radius = thumbRadius,
                center = Offset(thumbX, centerY),
            )
        }
    }
}

@Composable
private fun PlayerAtmosphere(palette: List<Color>, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.first().copy(alpha = 0.42f), Color.Transparent),
                    center = Offset(size.width * 0.84f, size.height * 0.12f),
                    radius = size.minDimension * 0.9f,
                ),
                radius = size.minDimension * 0.9f,
                center = Offset(size.width * 0.84f, size.height * 0.12f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.last().copy(alpha = 0.34f), Color.Transparent),
                    center = Offset(size.width * 0.08f, size.height * 0.62f),
                    radius = size.minDimension * 0.8f,
                ),
                radius = size.minDimension * 0.8f,
                center = Offset(size.width * 0.08f, size.height * 0.62f),
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.18f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.46f),
                        ),
                    ),
                ),
        )
    }
}

@Composable
private fun PlayerTopBar(onClose: () -> Unit, onMore: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onClose,
            modifier = Modifier.size(44.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "关闭播放器",
                tint = Color.White.copy(alpha = 0.9f),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "正在播放",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.52f),
            )
            Text(
                text = "本地音乐",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.34f),
            )
        }
        IconButton(
            onClick = onMore,
            modifier = Modifier.size(44.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreHoriz,
                contentDescription = "更多操作",
                tint = Color.White.copy(alpha = 0.86f),
            )
        }
    }
}

@Composable
private fun PlaybackControls(
    isPlaying: Boolean,
    isShuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        PlayerControlButton(
            icon = Icons.Rounded.Shuffle,
            contentDescription = "随机播放",
            active = isShuffleEnabled,
            onClick = onToggleShuffle,
        )
        PlayerControlButton(
            icon = Icons.Rounded.SkipPrevious,
            contentDescription = "上一首",
            iconSize = 32.dp,
            onClick = onPrevious,
        )
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(Color.White)
                .clickable(onClick = onTogglePlayPause),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "暂停" else "播放",
                modifier = Modifier.size(34.dp),
                tint = Color(0xFF0B0B0D),
            )
        }
        PlayerControlButton(
            icon = Icons.Rounded.SkipNext,
            contentDescription = "下一首",
            iconSize = 32.dp,
            onClick = onNext,
        )
        PlayerControlButton(
            icon = if (repeatMode == RepeatMode.One) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
            contentDescription = when (repeatMode) {
                RepeatMode.Off -> "开启循环"
                RepeatMode.All -> "切换为单曲循环"
                RepeatMode.One -> "关闭循环"
            },
            active = repeatMode != RepeatMode.Off,
            onClick = onCycleRepeat,
        )
    }
}

@Composable
private fun PlayerControlButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean = false,
    iconSize: androidx.compose.ui.unit.Dp = 26.dp,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(iconSize),
            tint = if (active) Color.White else Color.White.copy(alpha = 0.45f),
        )
    }
}

@Composable
private fun PlayerBottomActions(
    onLyricsClick: () -> Unit,
    onOutputClick: () -> Unit,
    onQueueClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayerBottomAction(Icons.Rounded.Lyrics, "歌词", onLyricsClick)
        PlayerBottomAction(Icons.Rounded.Devices, "输出设备", onOutputClick)
        PlayerBottomAction(Icons.AutoMirrored.Rounded.QueueMusic, "播放队列", onQueueClick)
    }
}

@Composable
private fun PlayerBottomAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(MusicCornerRadius))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = Color.White.copy(alpha = 0.66f),
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.50f),
            textAlign = TextAlign.Center,
        )
    }
}
