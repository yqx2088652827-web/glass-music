package com.yinyue.music.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yinyue.music.domain.model.AlbumSummary
import com.yinyue.music.domain.model.Track
import com.yinyue.music.ui.MusicUiState
import com.yinyue.music.ui.components.AlbumArtwork
import com.yinyue.music.ui.components.AlbumCard
import com.yinyue.music.ui.components.Avatar
import com.yinyue.music.ui.components.ScreenBottomInset
import com.yinyue.music.ui.components.SectionHeader
import com.yinyue.music.ui.components.SongRow
import com.yinyue.music.ui.components.albumPalette
import com.yinyue.music.ui.theme.MusicCornerRadius

@Composable
fun HomeScreen(
    uiState: MusicUiState,
    onPlay: (Track, List<Track>) -> Unit,
    onShowActions: (Track) -> Unit,
    onOpenAlbum: (AlbumSummary) -> Unit,
    onScan: () -> Unit,
    onImportFiles: () -> Unit,
    onImportFolder: () -> Unit,
    onOpenPersonalCenter: () -> Unit,
    onScrollExtentChanged: (atTop: Boolean, atBottom: Boolean) -> Unit,
    scrollToTopSignal: Int,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0) listState.animateScrollToItem(0)
    }
    LaunchedEffect(listState) {
        snapshotFlow {
            !listState.canScrollBackward to !listState.canScrollForward
        }.collect { (atTop, atBottom) -> onScrollExtentChanged(atTop, atBottom) }
    }
    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 18.dp,
            bottom = ScreenBottomInset,
        ),
    ) {
        item {
            HomeHeader(
                trackCount = uiState.tracks.size,
                nickname = uiState.settings.nickname,
                avatarPath = uiState.settings.avatarPath,
                onOpenPersonalCenter = onOpenPersonalCenter,
            )
        }

        if (uiState.scanState.isScanning) {
            item {
                ScanningCard(uiState = uiState, modifier = Modifier.padding(top = 20.dp))
            }
        }

        if (uiState.tracks.isEmpty()) {
            item {
                EmptyLibraryCard(
                    onScan = onScan,
                    onImportFiles = onImportFiles,
                    onImportFolder = onImportFolder,
                    modifier = Modifier.padding(top = 28.dp),
                )
            }
        } else {
            val spotlight = uiState.currentTrack ?: uiState.recentlyPlayed.firstOrNull()
                ?: uiState.tracks.firstOrNull()

            if (spotlight != null) {
                item {
                    Spacer(Modifier.height(22.dp))
                    ContinueListeningCard(
                        track = spotlight,
                        albumTrackCount = uiState.tracks.count { it.album == spotlight.album },
                        artworkPath = spotlight.artworkPath,
                        onPlay = {
                            val queue = uiState.tracks.filter { it.album == spotlight.album }
                                .ifEmpty { uiState.tracks }
                            onPlay(spotlight, queue)
                        },
                    )
                }
            }

            if (uiState.recentlyPlayed.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "最近播放",
                        modifier = Modifier.padding(top = 30.dp, bottom = 14.dp),
                    )
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(uiState.recentlyPlayed, key = Track::id) { track ->
                            TrackCard(
                                track = track,
                                onClick = { onPlay(track, uiState.recentlyPlayed) },
                                onMore = { onShowActions(track) },
                            )
                        }
                    }
                }
            }

            if (uiState.recentlyAdded.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "最近添加",
                        modifier = Modifier.padding(top = 30.dp, bottom = 14.dp),
                    )
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(uiState.recentlyAdded, key = AlbumSummary::id) { album ->
                            AlbumCard(
                                album = album,
                                onClick = { onOpenAlbum(album) },
                                modifier = Modifier.width(144.dp),
                            )
                        }
                    }
                }
            }

            val songs = uiState.mostPlayed.ifEmpty { uiState.tracks.take(8) }
            if (songs.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = if (uiState.mostPlayed.isEmpty()) "歌曲" else "常听歌曲",
                        modifier = Modifier.padding(top = 30.dp, bottom = 10.dp),
                    )
                }
                items(songs, key = Track::id) { track ->
                    SongRow(
                        track = track,
                        onClick = { onPlay(track, songs) },
                        isActive = uiState.currentTrack?.id == track.id,
                        isPlaying = uiState.currentTrack?.id == track.id && uiState.isPlaying,
                        onMore = { onShowActions(track) },
                        modifier = Modifier.padding(vertical = 1.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(
    trackCount: Int,
    nickname: String,
    avatarPath: String?,
    onOpenPersonalCenter: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = "主页",
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = if (trackCount > 0) {
                    "您的本地音乐馆 · $trackCount 首"
                } else {
                    "把本地音乐带进来，离线也能听"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(4.dp))
        IconButton(onClick = onOpenPersonalCenter) {
            Avatar(
                nickname = nickname,
                avatarPath = avatarPath,
                modifier = Modifier.size(42.dp),
            )
        }
    }
}

@Composable
private fun ScanningCard(
    uiState: MusicUiState,
    modifier: Modifier = Modifier,
) {
    val progress = uiState.scanState.progress
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(MusicCornerRadius))
            .background(MaterialTheme.colorScheme.surface)
            .padding(16.dp),
    ) {
        Text(
            text = progress?.label ?: "正在扫描音乐",
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(10.dp))
        if (progress != null && progress.total > 0) {
            val fraction = progress.current.toFloat() / progress.total
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${progress.current} / ${progress.total}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun EmptyLibraryCard(
    onScan: () -> Unit,
    onImportFiles: () -> Unit,
    onImportFolder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(MusicCornerRadius))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 20.dp, vertical = 24.dp),
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(MusicCornerRadius))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = "资料库还是空的",
            style = MaterialTheme.typography.headlineMedium,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "扫描设备上的音频，或从文件管理器导入。音频不会上传，云端匹配只在你授权后补全歌曲信息。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))
        PrimaryActionButton(
            label = "扫描设备音乐",
            icon = Icons.Rounded.Refresh,
            onClick = onScan,
        )
        Spacer(Modifier.height(10.dp))
        SecondaryActionButton(
            label = "导入音频文件",
            icon = Icons.Rounded.FolderOpen,
            onClick = onImportFiles,
        )
        Spacer(Modifier.height(10.dp))
        SecondaryActionButton(
            label = "选择文件夹",
            icon = Icons.Rounded.FolderOpen,
            onClick = onImportFolder,
        )
    }
}

@Composable
private fun PrimaryActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(MusicCornerRadius))
            .background(MaterialTheme.colorScheme.primary)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.titleMedium, color = Color.White)
    }
}

@Composable
private fun SecondaryActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(MusicCornerRadius))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun ContinueListeningCard(
    track: Track,
    albumTrackCount: Int,
    artworkPath: String?,
    onPlay: () -> Unit,
) {
    val palette = albumPalette(track.artworkSeed)
    val background = Brush.linearGradient(
        colors = listOf(palette[0], palette[2]),
        start = Offset.Zero,
        end = Offset(1_000f, 800f),
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(170.dp)
            .clip(RoundedCornerShape(MusicCornerRadius))
            .clickable(onClick = onPlay)
            .background(background),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                color = Color.White.copy(alpha = 0.10f),
                radius = size.minDimension * 0.62f,
                center = Offset(size.width * 0.94f, size.height * 0.04f),
            )
            drawCircle(
                color = Color.Black.copy(alpha = 0.10f),
                radius = size.minDimension * 0.46f,
                center = Offset(size.width * 0.20f, size.height * 1.06f),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 17.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (track.lastPlayedAt > 0) "继续聆听" else "开始聆听",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.72f),
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    text = track.displayAlbum,
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${track.displayArtist} · $albumTrackCount 首",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.76f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.weight(1f))
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(onClick = onPlay)
                        .padding(horizontal = 13.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color(0xFF111114),
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = "播放",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF111114),
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            AlbumArtwork(
                seed = track.artworkSeed,
                contentDescription = "专辑封面：${track.displayAlbum}",
                modifier = Modifier
                    .size(116.dp)
                    .rotate(-4f)
                    .shadow(18.dp, RoundedCornerShape(MusicCornerRadius), clip = false),
                shape = RoundedCornerShape(MusicCornerRadius),
                artworkPath = artworkPath,
            )
        }
    }
}

@Composable
private fun TrackCard(
    track: Track,
    onClick: () -> Unit,
    onMore: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(138.dp)
            .clickable(onClick = onClick),
    ) {
        AlbumArtwork(
            seed = track.artworkSeed,
            contentDescription = "专辑封面：${track.displayAlbum}",
            modifier = Modifier
                .size(138.dp)
                .shadow(8.dp, RoundedCornerShape(MusicCornerRadius), clip = false),
            artworkPath = track.artworkPath,
        )
        Spacer(Modifier.height(9.dp))
        Text(
            text = track.title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = track.displayArtist,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.Rounded.MoreHoriz,
                contentDescription = "更多操作",
                modifier = Modifier
                    .size(20.dp)
                    .clickable(onClick = onMore),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
