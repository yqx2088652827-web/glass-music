package com.yinyue.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yinyue.music.domain.model.AlbumSummary
import com.yinyue.music.domain.model.ArtistSummary
import com.yinyue.music.domain.model.PlaylistSummary
import com.yinyue.music.domain.model.Track
import com.yinyue.music.ui.components.AlbumArtwork
import com.yinyue.music.ui.components.AlbumCard
import com.yinyue.music.ui.components.GlassSurface
import com.yinyue.music.ui.components.ScreenBottomInset
import com.yinyue.music.ui.components.SongRow
import com.yinyue.music.ui.theme.MusicCornerRadius
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

@Composable
fun AlbumDetailScreen(
    album: AlbumSummary,
    tracks: List<Track>,
    currentTrackId: String?,
    isPlaying: Boolean,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onShowActions: (Track) -> Unit,
    modifier: Modifier = Modifier,
) {
    LibraryDetailScaffold(
        onBack = onBack,
        modifier = modifier,
    ) {
        item {
            AlbumHeader(
                title = album.title,
                subtitle = album.artist,
                meta = "${tracks.size} 首歌曲 · ${formatTotalDuration(tracks)}",
                artworkPath = album.artworkPath,
                artworkSeed = album.artworkSeed,
                onPlay = onPlayAll,
            )
        }
        items(tracks, key = Track::id) { track ->
            SongRow(
                track = track,
                onClick = { onPlayTrack(track) },
                isActive = track.id == currentTrackId,
                isPlaying = track.id == currentTrackId && isPlaying,
                onMore = { onShowActions(track) },
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
    }
}

@Composable
fun ArtistDetailScreen(
    artist: ArtistSummary,
    albums: List<AlbumSummary>,
    tracks: List<Track>,
    currentTrackId: String?,
    isPlaying: Boolean,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onOpenAlbum: (AlbumSummary) -> Unit,
    onShowActions: (Track) -> Unit,
    modifier: Modifier = Modifier,
) {
    LibraryDetailScaffold(
        onBack = onBack,
        modifier = modifier,
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AlbumArtwork(
                    seed = artist.artworkSeed,
                    contentDescription = null,
                    modifier = Modifier
                        .size(180.dp)
                        .shadow(20.dp, CircleShape, clip = false),
                    shape = CircleShape,
                    artworkPath = artist.artworkPath,
                )
                Spacer(Modifier.height(18.dp))
                Text(
                    text = artist.name,
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "${artist.albumTitles.size} 张专辑 · ${artist.trackCount} 首歌曲",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                PlayPill(onPlay = onPlayAll)
            }
        }
        if (albums.isNotEmpty()) {
            item {
                Text(
                    text = "专辑",
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 12.dp),
                    style = MaterialTheme.typography.headlineMedium,
                )
            }
            items(albums.chunked(2), key = { row -> row.joinToString("|") { it.id } }) { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    row.forEach { album ->
                        AlbumCard(
                            album = album,
                            onClick = { onOpenAlbum(album) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        if (tracks.isNotEmpty()) {
            item {
                Text(
                    text = "歌曲",
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 10.dp),
                    style = MaterialTheme.typography.headlineMedium,
                )
            }
            items(tracks, key = Track::id) { track ->
                SongRow(
                    track = track,
                    onClick = { onPlayTrack(track) },
                    isActive = track.id == currentTrackId,
                    isPlaying = track.id == currentTrackId && isPlaying,
                    onMore = { onShowActions(track) },
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
        }
    }
}

@Composable
fun PlaylistDetailScreen(
    playlist: PlaylistSummary,
    tracks: List<Track>,
    currentTrackId: String?,
    isPlaying: Boolean,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onShowActions: (Track) -> Unit,
    onRemoveTrack: ((Track) -> Unit)?,
    onMoveTrack: ((Track, Int) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    LibraryDetailScaffold(
        onBack = onBack,
        modifier = modifier,
    ) {
        item {
            AlbumHeader(
                title = playlist.title,
                subtitle = if (playlist.isSystem) "系统智能播放列表" else "我的播放列表",
                meta = "${tracks.size} 首歌曲 · ${formatTotalDuration(tracks)}",
                artworkPath = playlist.artworkPath,
                artworkSeed = playlist.artworkSeed,
                onPlay = onPlayAll,
            )
        }
        if (tracks.isEmpty()) {
            item {
                Text(
                    text = "这个播放列表还没有歌曲",
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 32.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(tracks, key = Track::id) { track ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 8.dp),
                ) {
                    SongRow(
                        track = track,
                        onClick = { onPlayTrack(track) },
                        isActive = track.id == currentTrackId,
                        isPlaying = track.id == currentTrackId && isPlaying,
                        onMore = { onShowActions(track) },
                        modifier = Modifier.weight(1f),
                    )
                    if (onMoveTrack != null) {
                        IconButton(
                            onClick = { onMoveTrack(track, -1) },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                Icons.Rounded.ArrowUpward,
                                contentDescription = "上移",
                                modifier = Modifier.size(17.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { onMoveTrack(track, 1) },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                Icons.Rounded.ArrowDownward,
                                contentDescription = "下移",
                                modifier = Modifier.size(17.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (onRemoveTrack != null) {
                        IconButton(onClick = { onRemoveTrack(track) }) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "从播放列表移除",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryDetailScaffold(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    val hazeState = rememberHazeState()
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
                .statusBarsPadding(),
            contentPadding = PaddingValues(top = 66.dp, bottom = ScreenBottomInset),
        ) {
            content()
        }

        GlassSurface(
            hazeState = hazeState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .fillMaxWidth()
                .height(48.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = "资料库",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AlbumHeader(
    title: String,
    subtitle: String,
    meta: String,
    artworkPath: String?,
    artworkSeed: Int,
    onPlay: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
    ) {
        AlbumArtwork(
            seed = artworkSeed,
            contentDescription = "专辑封面：$title",
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .shadow(24.dp, RoundedCornerShape(MusicCornerRadius), clip = false),
            shape = RoundedCornerShape(MusicCornerRadius),
            artworkPath = artworkPath,
        )
        Spacer(Modifier.height(18.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = meta,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        PlayPill(onPlay = onPlay)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun PlayPill(onPlay: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(MusicCornerRadius))
            .background(MaterialTheme.colorScheme.primary)
            .clickable(onClick = onPlay)
            .padding(horizontal = 18.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White)
        Spacer(Modifier.width(5.dp))
        Text("播放", style = MaterialTheme.typography.titleMedium, color = Color.White)
    }
}

private fun formatTotalDuration(tracks: List<Track>): String {
    val totalMinutes = (tracks.sumOf(Track::durationMs) / 60_000L).coerceAtLeast(0L)
    return if (totalMinutes >= 60) {
        "${totalMinutes / 60} 小时 ${totalMinutes % 60} 分钟"
    } else {
        "$totalMinutes 分钟"
    }
}
