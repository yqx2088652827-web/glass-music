package com.yinyue.music.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yinyue.music.domain.model.AlbumSummary
import com.yinyue.music.domain.model.ArtistSummary
import com.yinyue.music.domain.model.PlaylistSummary
import com.yinyue.music.domain.model.Track
import com.yinyue.music.ui.MusicUiState
import com.yinyue.music.ui.components.AlbumArtwork
import com.yinyue.music.ui.components.AlbumCard
import com.yinyue.music.ui.components.ScreenBottomInset
import com.yinyue.music.ui.components.SongRow
import com.yinyue.music.ui.components.VerticalScrollBar
import com.yinyue.music.ui.components.albumPalette
import com.yinyue.music.ui.navigation.LibrarySection
import java.util.Locale
import com.yinyue.music.ui.theme.MusicCornerRadius

private enum class TrackSort(val label: String) {
    Title("标题"),
    Artist("歌手"),
    Album("专辑"),
    Newest("添加时间"),
    Duration("时长"),
    PlayCount("播放次数"),
}

@Composable
fun LibraryScreen(
    uiState: MusicUiState,
    selectedSection: LibrarySection,
    onSectionSelected: (LibrarySection) -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    onShowActions: (Track) -> Unit,
    onScan: () -> Unit,
    onCreatePlaylist: () -> Unit,
    onManagePlaylist: (PlaylistSummary) -> Unit,
    onOpenAlbum: (AlbumSummary) -> Unit,
    onOpenArtist: (ArtistSummary) -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
    onBulkFavorite: (List<Track>, Boolean) -> Unit,
    onBulkAddToQueue: (List<Track>) -> Unit,
    onBulkAddToPlaylist: (List<Track>) -> Unit,
    onRequestRemoveTracks: (List<Track>) -> Unit,
    onScrollExtentChanged: (atTop: Boolean, atBottom: Boolean) -> Unit,
    scrollToTopSignal: Int,
    modifier: Modifier = Modifier,
) {
    val section = selectedSection
    val listState = rememberLazyListState()
    val genreGroups = remember(uiState.tracks) {
        uiState.tracks
            .groupBy { it.genre.ifBlank { "未分类" } }
            .toList()
            .sortedBy { it.first.lowercase() }
    }
    var sortModeName by rememberSaveable { mutableStateOf(TrackSort.Title.name) }
    val sortMode = runCatching { TrackSort.valueOf(sortModeName) }.getOrDefault(TrackSort.Title)
    var showSortMenu by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(emptySet<String>()) }
    val sortedTracks = remember(uiState.tracks, sortMode) {
        when (sortMode) {
            TrackSort.Title -> uiState.tracks.sortedBy { it.title.lowercase(Locale.ROOT) }
            TrackSort.Artist -> uiState.tracks.sortedWith(
                compareBy<Track> { it.displayArtist.lowercase(Locale.ROOT) }
                    .thenBy { it.title.lowercase(Locale.ROOT) },
            )
            TrackSort.Album -> uiState.tracks.sortedWith(
                compareBy<Track> { it.displayAlbum.lowercase(Locale.ROOT) }
                    .thenBy { it.discNumber }
                    .thenBy { it.trackNumber }
                    .thenBy { it.title.lowercase(Locale.ROOT) },
            )
            TrackSort.Newest -> uiState.tracks.sortedByDescending(Track::dateAdded)
            TrackSort.Duration -> uiState.tracks.sortedBy(Track::durationMs)
            TrackSort.PlayCount -> uiState.tracks.sortedByDescending(Track::playCount)
        }
    }
    val selectedTracks = sortedTracks.filter { it.id in selectedIds }
    val allSelected = sortedTracks.isNotEmpty() && sortedTracks.all { it.id in selectedIds }
    val allFavorite = selectedTracks.isNotEmpty() && selectedTracks.all(Track::favorite)
    fun clearSelection() {
        selectionMode = false
        selectedIds = emptySet()
    }

    LaunchedEffect(section) {
        if (section != LibrarySection.Songs) {
            selectionMode = false
            selectedIds = emptySet()
        }
        listState.scrollToItem(0)
    }
    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0) listState.animateScrollToItem(0)
    }
    LaunchedEffect(listState) {
        snapshotFlow {
            !listState.canScrollBackward to !listState.canScrollForward
        }.collect { (atTop, atBottom) -> onScrollExtentChanged(atTop, atBottom) }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(
                top = 18.dp,
                bottom = ScreenBottomInset,
            ),
        ) {
        item(key = "library-header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "资料库",
                        style = MaterialTheme.typography.displayLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "${uiState.tracks.size} 首歌曲 · ${uiState.albums.size} 张专辑",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (section == LibrarySection.Songs) {
                    IconButton(
                        onClick = {
                            selectionMode = !selectionMode
                            if (!selectionMode) selectedIds = emptySet()
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Checklist,
                            contentDescription = "多选",
                            tint = if (selectionMode) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Sort,
                                contentDescription = "排序",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                        ) {
                            TrackSort.entries.forEach { mode ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = mode.label,
                                            color = if (mode == sortMode) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                        )
                                    },
                                    onClick = {
                                        sortModeName = mode.name
                                        showSortMenu = false
                                    },
                                )
                            }
                        }
                    }
                }
                IconButton(onClick = onScan) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "重新扫描",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (uiState.tracks.isEmpty()) {
            item(key = "library-empty") {
                LibraryEmptyState(
                    isScanning = uiState.scanState.isScanning,
                    progress = uiState.scanState.progress?.let {
                        if (it.total > 0) "${it.current} / ${it.total}" else null
                    },
                    onScan = onScan,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 32.dp),
                )
            }
        } else {
            item(key = "library-filters") {
                LazyRow(
                    modifier = Modifier
                        .padding(top = 18.dp, bottom = 14.dp)
                        .selectableGroup(),
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(LibrarySection.entries) { item ->
                        LibraryFilterChip(
                            label = item.label,
                            selected = item == section,
                            onClick = { onSectionSelected(item) },
                        )
                    }
                }
            }

            if (selectionMode && section == LibrarySection.Songs) {
                item(key = "selection-actions") {
                    SelectionActionBar(
                        count = selectedTracks.size,
                        allSelected = allSelected,
                        allFavorite = allFavorite,
                        enabled = selectedTracks.isNotEmpty(),
                        onToggleAll = {
                            selectedIds = if (allSelected) {
                                emptySet()
                            } else {
                                sortedTracks.map(Track::id).toSet()
                            }
                        },
                        onFavorite = {
                            onBulkFavorite(selectedTracks, !allFavorite)
                            clearSelection()
                        },
                        onQueue = {
                            onBulkAddToQueue(selectedTracks.filter(Track::isAvailable))
                            clearSelection()
                        },
                        onPlaylist = {
                            onBulkAddToPlaylist(selectedTracks)
                            clearSelection()
                        },
                        onRemove = {
                            onRequestRemoveTracks(selectedTracks)
                            clearSelection()
                        },
                        onCancel = ::clearSelection,
                    )
                }
            }

            when (section) {
                LibrarySection.Songs -> {
                    items(sortedTracks, key = Track::id) { track ->
                        val selected = track.id in selectedIds
                        SongRow(
                            track = track,
                            onClick = {
                                if (selectionMode) {
                                    selectedIds = if (selected) {
                                        selectedIds - track.id
                                    } else {
                                        selectedIds + track.id
                                    }
                                } else {
                                    onPlay(track, sortedTracks)
                                }
                            },
                            isActive = uiState.currentTrack?.id == track.id,
                            isPlaying = uiState.currentTrack?.id == track.id && uiState.isPlaying,
                            onMore = if (selectionMode) null else {
                                { onShowActions(track) }
                            },
                            selectionMode = selectionMode,
                            selected = selected,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 1.dp),
                        )
                    }
                }

                LibrarySection.Albums -> {
                    items(
                        items = uiState.albums.chunked(2),
                        key = { row -> row.joinToString("|") { it.id } },
                    ) { row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            row.forEach { album ->
                                AlbumCard(
                                    album = album,
                                    onClick = { onOpenAlbum(album) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (row.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }

                LibrarySection.Artists -> {
                    items(uiState.artists, key = ArtistSummary::name) { artist ->
                        ArtistRow(
                            artist = artist,
                            onClick = { onOpenArtist(artist) },
                        )
                    }
                }

                LibrarySection.Playlists -> {
                    item(key = "new-playlist") {
                        NewPlaylistRow(onClick = onCreatePlaylist)
                    }
                    items(uiState.playlists, key = PlaylistSummary::id) { playlist ->
                        PlaylistRow(
                            playlist = playlist,
                            onClick = { onOpenPlaylist(playlist) },
                            onManage = if (!playlist.isSystem) {
                                { onManagePlaylist(playlist) }
                            } else {
                                null
                            },
                        )
                    }
                }

                LibrarySection.Genres -> {
                    items(genreGroups, key = { it.first }) { (genre, tracks) ->
                        GenreRow(
                            genre = genre,
                            trackCount = tracks.size,
                            artworkPath = tracks.firstNotNullOfOrNull(Track::artworkPath),
                            onClick = {
                                tracks.firstOrNull()?.let { onPlay(it, tracks) }
                            },
                        )
                    }
                }
            }
        }
        }

        VerticalScrollBar(
            listState = listState,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .statusBarsPadding()
                .padding(top = 22.dp, bottom = ScreenBottomInset)
                .width(14.dp)
                .fillMaxHeight(),
        )
    }
}

@Composable
private fun SelectionActionBar(
    count: Int,
    allSelected: Boolean,
    allFavorite: Boolean,
    enabled: Boolean,
    onToggleAll: () -> Unit,
    onFavorite: () -> Unit,
    onQueue: () -> Unit,
    onPlaylist: () -> Unit,
    onRemove: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(MusicCornerRadius))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "$count 首已选择",
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 6.dp),
                style = MaterialTheme.typography.titleMedium,
            )
            TextButton(onClick = onCancel) { Text("完成") }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            SelectionAction(
                icon = Icons.Rounded.DoneAll,
                label = if (allSelected) "取消全选" else "全选",
                enabled = true,
                onClick = onToggleAll,
            )
            SelectionAction(
                icon = if (allFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                label = if (allFavorite) "取消收藏" else "收藏",
                enabled = enabled,
                onClick = onFavorite,
            )
            SelectionAction(
                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                label = "加入队列",
                enabled = enabled,
                onClick = onQueue,
            )
            SelectionAction(
                icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                label = "加入列表",
                enabled = enabled,
                onClick = onPlaylist,
            )
            SelectionAction(
                icon = Icons.Rounded.DeleteOutline,
                label = "移除",
                enabled = enabled,
                onClick = onRemove,
            )
        }
    }
}

@Composable
private fun SelectionAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(MusicCornerRadius))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(21.dp),
            tint = if (enabled) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f)
            },
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f)
            },
        )
    }
}

@Composable
private fun LibraryEmptyState(
    isScanning: Boolean,
    progress: String?,
    onScan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(MusicCornerRadius))
            .background(MaterialTheme.colorScheme.surface)
            .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = if (isScanning) "正在扫描本地音乐…" else "资料库还是空的",
            style = MaterialTheme.typography.headlineMedium,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = progress ?: "授权音频读取权限后，扫描设备上的音乐。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(MusicCornerRadius))
                .background(MaterialTheme.colorScheme.primary)
                .clickable(enabled = !isScanning, onClick = onScan)
                .padding(horizontal = 18.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.White)
            Spacer(Modifier.width(8.dp))
            Text("扫描设备音乐", style = MaterialTheme.typography.titleMedium, color = Color.White)
        }
    }
}

@Composable
private fun LibraryFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val background by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        label = "filter-background",
    )
    val content by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.surface
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "filter-content",
    )

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(MusicCornerRadius))
            .background(background)
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.Tab,
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = content,
        )
    }
}

@Composable
private fun ArtistRow(
    artist: ArtistSummary,
    onClick: () -> Unit,
) {
    val palette = albumPalette(artist.artworkSeed)
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (artist.artworkPath != null) {
                AlbumArtwork(
                    seed = artist.artworkSeed,
                    contentDescription = null,
                    modifier = Modifier.size(54.dp),
                    shape = CircleShape,
                    artworkPath = artist.artworkPath,
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(palette)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = artist.name.take(1),
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = artist.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${artist.albumTitles.size} 张专辑 · ${artist.trackCount} 首歌曲",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        HorizontalDivider(
            modifier = Modifier.padding(start = 88.dp, end = 20.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        )
    }
}

@Composable
private fun GenreRow(
    genre: String,
    trackCount: Int,
    artworkPath: String?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AlbumArtwork(
            seed = genre.hashCode(),
            contentDescription = null,
            modifier = Modifier
                .size(54.dp)
                .shadow(6.dp, RoundedCornerShape(MusicCornerRadius), clip = false),
            shape = RoundedCornerShape(MusicCornerRadius),
            artworkPath = artworkPath,
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = genre,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "$trackCount 首歌曲",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    HorizontalDivider(
        modifier = Modifier.padding(start = 88.dp, end = 20.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
    )
}

@Composable
private fun NewPlaylistRow(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(MusicCornerRadius))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = "新建播放列表",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    HorizontalDivider(
        modifier = Modifier.padding(start = 84.dp, end = 20.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
    )
}

@Composable
private fun PlaylistRow(
    playlist: PlaylistSummary,
    onClick: () -> Unit,
    onManage: (() -> Unit)?,
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(start = 20.dp, end = 8.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AlbumArtwork(
                seed = playlist.artworkSeed,
                contentDescription = null,
                modifier = Modifier
                    .size(56.dp)
                    .shadow(6.dp, RoundedCornerShape(MusicCornerRadius), clip = false),
                shape = RoundedCornerShape(MusicCornerRadius),
                artworkPath = playlist.artworkPath,
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = playlist.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (onManage != null) {
                IconButton(onClick = onManage) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = "播放列表操作",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    modifier = Modifier.padding(horizontal = 10.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(start = 90.dp, end = 20.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        )
    }
}
