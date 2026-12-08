package com.yinyue.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddToQueue
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.yinyue.music.core.util.formatDuration
import com.yinyue.music.data.MetadataPayload
import com.yinyue.music.data.metadata.MetadataCandidate
import com.yinyue.music.domain.model.MetadataFields
import com.yinyue.music.domain.model.MetadataSource
import com.yinyue.music.domain.model.PlaylistSummary
import com.yinyue.music.domain.model.ScannedFolder
import com.yinyue.music.domain.model.Track
import com.yinyue.music.ui.BatchMatchUiState
import com.yinyue.music.ui.MatchUiState
import com.yinyue.music.ui.theme.MusicCornerRadius

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongActionsSheet(
    track: Track,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onMatch: () -> Unit,
    onEdit: () -> Unit,
    onUndoMatch: (() -> Unit)?,
    onRestoreOriginal: (() -> Unit)?,
    onWriteTags: (() -> Unit)?,
    onUndoTags: (() -> Unit)?,
    onRemoveFromLibrary: () -> Unit,
) {
    GlassSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AlbumArtwork(
                    seed = track.artworkSeed,
                    contentDescription = null,
                    modifier = Modifier.size(56.dp),
                    shape = RoundedCornerShape(MusicCornerRadius),
                    artworkPath = track.artworkPath,
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${track.displayArtist} · ${track.displayAlbum}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            ActionRow(Icons.Rounded.PlayArrow, "播放") {
                onPlay()
                onDismiss()
            }
            ActionRow(Icons.Rounded.SkipNext, "下一首播放") {
                onPlayNext()
                onDismiss()
            }
            ActionRow(Icons.Rounded.AddToQueue, "添加到播放队列") {
                onAddToQueue()
                onDismiss()
            }
            ActionRow(
                if (track.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                if (track.favorite) "取消收藏" else "收藏",
            ) {
                onToggleFavorite()
                onDismiss()
            }
            ActionRow(Icons.AutoMirrored.Rounded.PlaylistAdd, "添加到播放列表") {
                onAddToPlaylist()
                onDismiss()
            }
            ActionRow(Icons.Rounded.Cloud, "匹配歌曲信息") {
                onMatch()
                onDismiss()
            }
            ActionRow(Icons.Rounded.Edit, "编辑歌曲信息") {
                onEdit()
                onDismiss()
            }
            if (onUndoMatch != null) {
                val label = if (track.matchHistoryCount > 1) {
                    "撤销云端匹配（可回退 ${track.matchHistoryCount} 次）"
                } else {
                    "撤销云端匹配"
                }
                ActionRow(Icons.Rounded.CloudQueue, label) {
                    onUndoMatch()
                    onDismiss()
                }
            }
            if (onRestoreOriginal != null) {
                ActionRow(Icons.Rounded.CloudQueue, "恢复原始标签信息") {
                    onRestoreOriginal()
                    onDismiss()
                }
            }
            if (onWriteTags != null) {
                ActionRow(Icons.Rounded.FileDownload, "写入文件标签…") {
                    onWriteTags()
                    onDismiss()
                }
            }
            if (onUndoTags != null) {
                ActionRow(Icons.Rounded.CloudQueue, "恢复写入前的文件标签") {
                    onUndoTags()
                    onDismiss()
                }
            }
            ActionRow(
                icon = Icons.Rounded.DeleteOutline,
                label = "从资料库移除",
                tint = MaterialTheme.colorScheme.error,
            ) {
                onRemoveFromLibrary()
                onDismiss()
            }
        }
    }
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                shape = RoundedCornerShape(18.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp), tint = tint)
        Spacer(Modifier.width(14.dp))
        Text(label, style = MaterialTheme.typography.titleMedium, color = tint)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistPickSheet(
    playlists: List<PlaylistSummary>,
    tracks: List<Track>,
    onDismiss: () -> Unit,
    onSelect: (PlaylistSummary) -> Unit,
    onCreateNew: () -> Unit,
) {
    val saved = playlists.filterNot(PlaylistSummary::isSystem)
    GlassSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text("添加到播放列表", style = MaterialTheme.typography.headlineMedium)
            Text(
                text = if (tracks.size == 1) tracks.first().title else "${tracks.size} 首歌曲",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(12.dp))
            if (saved.isEmpty()) {
                Text(
                    text = "还没有自建播放列表",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(saved, key = PlaylistSummary::id) { playlist ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(playlist) }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AlbumArtwork(
                                seed = playlist.artworkSeed,
                                contentDescription = null,
                                modifier = Modifier.size(44.dp),
                                shape = RoundedCornerShape(MusicCornerRadius),
                                artworkPath = playlist.artworkPath,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(playlist.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    playlist.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            ActionRow(Icons.Rounded.Add, "新建播放列表") {
                onCreateNew()
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
fun CreatePlaylistDialog(
    title: String = "新建播放列表",
    initialName: String = "",
    confirmLabel: String = "创建",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    GlassAlertDialog(onDismissRequest = onDismiss) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("名称") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onDismiss) { Text("取消") }
            Spacer(Modifier.width(8.dp))
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onConfirm(name.trim()) },
            ) { Text(confirmLabel) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistManageSheet(
    playlist: PlaylistSummary,
    onDismiss: () -> Unit,
    onChangeCover: () -> Unit,
    onRename: () -> Unit,
    onExportM3u: () -> Unit,
    onDelete: () -> Unit,
) {
    GlassSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text(playlist.title, style = MaterialTheme.typography.headlineMedium)
            Text(
                playlist.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            ActionRow(Icons.Rounded.Image, "更换封面") {
                onChangeCover()
                onDismiss()
            }
            ActionRow(Icons.Rounded.Edit, "重命名") {
                onRename()
                onDismiss()
            }
            ActionRow(Icons.Rounded.FileDownload, "导出 M3U") {
                onExportM3u()
                onDismiss()
            }
            ActionRow(
                Icons.Rounded.DeleteOutline,
                "删除播放列表",
                MaterialTheme.colorScheme.error,
            ) {
                onDelete()
                onDismiss()
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun TrackEditDialog(
    track: Track,
    tagWritable: Boolean,
    onDismiss: () -> Unit,
    onSave: (MetadataPayload) -> Unit,
    onRestoreOriginal: (() -> Unit)?,
    onPickArtwork: () -> Unit,
) {
    var title by remember(track.id) { mutableStateOf(track.title) }
    var artist by remember(track.id) { mutableStateOf(track.artist) }
    var album by remember(track.id) { mutableStateOf(track.album) }
    var albumArtist by remember(track.id) { mutableStateOf(track.albumArtist) }
    var year by remember(track.id) { mutableStateOf(track.year.takeIf { it > 0 }?.toString().orEmpty()) }
    var genre by remember(track.id) { mutableStateOf(track.genre) }
    var trackNumber by remember(track.id) {
        mutableStateOf(track.trackNumber.takeIf { it > 0 }?.toString().orEmpty())
    }
    var discNumber by remember(track.id) {
        mutableStateOf(track.discNumber.takeIf { it > 0 }?.toString().orEmpty())
    }

    GlassAlertDialog(onDismissRequest = onDismiss) {
        Text("编辑歌曲信息", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(16.dp))
        Column(
            modifier = Modifier
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AlbumArtwork(
                    seed = track.artworkSeed,
                    contentDescription = null,
                    modifier = Modifier.size(64.dp),
                    shape = RoundedCornerShape(MusicCornerRadius),
                    artworkPath = track.artworkPath,
                )
                Spacer(Modifier.width(12.dp))
                TextButton(onClick = onPickArtwork) { Text("更换封面") }
            }
            Text(
                text = "信息来源：${track.metadataSource.label()}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 2.dp, bottom = 4.dp),
            )
            Text(
                text = if (tagWritable) {
                    "文件标签：可写回（需要逐次系统授权）"
                } else {
                    "文件标签：仅更新应用内信息（SAF 文件夹、旧系统或只读文件不支持写回）"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 2.dp, bottom = 4.dp),
            )
            Spacer(Modifier.height(4.dp))
            EditField("歌名", title) { title = it }
            EditField("歌手", artist) { artist = it }
            EditField("专辑", album) { album = it }
            EditField("专辑艺人", albumArtist) { albumArtist = it }
            EditField("年份", year, KeyboardType.Number) { year = it.filter(Char::isDigit).take(4) }
            EditField("流派", genre) { genre = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EditField(
                    label = "音轨号",
                    value = trackNumber,
                    type = KeyboardType.Number,
                    modifier = Modifier.weight(1f),
                ) { trackNumber = it.filter(Char::isDigit).take(3) }
                EditField(
                    label = "碟号",
                    value = discNumber,
                    type = KeyboardType.Number,
                    modifier = Modifier.weight(1f),
                ) { discNumber = it.filter(Char::isDigit).take(3) }
            }
            if (onRestoreOriginal != null) {
                TextButton(onClick = onRestoreOriginal) {
                    Text("恢复原始标签信息")
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onDismiss) { Text("取消") }
            Spacer(Modifier.width(8.dp))
            TextButton(
                enabled = title.isNotBlank(),
                onClick = {
                    onSave(
                        MetadataPayload(
                            title = title.trim(),
                            artist = artist.trim(),
                            album = album.trim(),
                            albumArtist = albumArtist.trim(),
                            trackNumber = trackNumber.toIntOrNull() ?: 0,
                            discNumber = discNumber.toIntOrNull() ?: 0,
                            year = year.toIntOrNull() ?: 0,
                            genre = genre.trim(),
                        ),
                    )
                },
            ) { Text("保存") }
        }
    }
}

@Composable
private fun EditField(
    label: String,
    value: String,
    type: KeyboardType = KeyboardType.Text,
    modifier: Modifier = Modifier,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = type),
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetadataMatchSheet(
    state: MatchUiState,
    onDismiss: () -> Unit,
    onSearch: (String) -> Unit,
    onApply: (MetadataCandidate) -> Unit,
) {
    var query by remember(state.track?.id) { mutableStateOf(state.query) }
    GlassSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .padding(horizontal = 20.dp),
        ) {
            Text("匹配歌曲信息", style = MaterialTheme.typography.headlineMedium)
            Text(
                text = state.track?.title.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("输入歌名或歌手") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = { onSearch(query) },
                    enabled = !state.isLoading,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = "搜索", tint = Color.White)
                }
            }
            Spacer(Modifier.height(12.dp))
            when {
                state.isLoading || state.isApplying -> {
                    Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                state.candidates.isEmpty() -> {
                    Text(
                        text = state.errorMessage ?: "没有找到结果",
                        modifier = Modifier.padding(vertical = 32.dp),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        items(state.candidates) { candidate ->
                            CandidateCard(candidate = candidate, onApply = { onApply(candidate) })
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CandidateCard(candidate: MetadataCandidate, onApply: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (candidate.artworkUrl != null) {
            AsyncImage(
                model = candidate.artworkUrl,
                contentDescription = null,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(MusicCornerRadius)),
            )
        } else {
            AlbumArtwork(
                seed = candidate.title.hashCode(),
                contentDescription = null,
                modifier = Modifier.size(56.dp),
                shape = RoundedCornerShape(MusicCornerRadius),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = candidate.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${candidate.artist} · ${candidate.album}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = buildString {
                    append(candidate.source)
                    append(" · ")
                    if (candidate.year > 0) append("${candidate.year} · ")
                    append(formatDuration(candidate.durationMs))
                    append(" · ${candidate.confidence}% ${candidate.confidenceLabel}")
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (candidate.confidence >= 92) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
        TextButton(onClick = onApply) { Text("应用") }
    }
}

@Composable
fun MatchConfirmDialog(
    track: Track,
    candidate: MetadataCandidate,
    isApplying: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit,
) {
    val initiallySelected = remember(track.id, candidate) {
        buildSet {
            if (MetadataFields.Title !in track.lockedFields) add(MetadataFields.Title)
            if (MetadataFields.Artist !in track.lockedFields) add(MetadataFields.Artist)
            if (MetadataFields.Album !in track.lockedFields) add(MetadataFields.Album)
            if (
                candidate.albumArtist.isNotBlank() &&
                MetadataFields.AlbumArtist !in track.lockedFields
            ) {
                add(MetadataFields.AlbumArtist)
            }
            if (candidate.trackNumber > 0 || candidate.discNumber > 0) {
                if (MetadataFields.TrackNumber !in track.lockedFields) add(MetadataFields.TrackNumber)
                if (MetadataFields.DiscNumber !in track.lockedFields) add(MetadataFields.DiscNumber)
            }
            if (candidate.year > 0 && MetadataFields.Year !in track.lockedFields) {
                add(MetadataFields.Year)
            }
            if (candidate.genre.isNotBlank() && MetadataFields.Genre !in track.lockedFields) {
                add(MetadataFields.Genre)
            }
            if (candidate.artworkUrl != null && MetadataFields.Artwork !in track.lockedFields) {
                add(MetadataFields.Artwork)
            }
            if (MetadataFields.Lyrics !in track.lockedFields) add(MetadataFields.Lyrics)
        }
    }
    var selectedFields by remember(track.id, candidate) { mutableStateOf(initiallySelected) }

    GlassAlertDialog(onDismissRequest = onDismiss) {
        Text("选择要应用的信息", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(16.dp))
        Column(
            modifier = Modifier
                .heightIn(max = 500.dp)
                .verticalScroll(rememberScrollState()),
        ) {
                Text(
                    text = "来源：${candidate.source} · 置信度 ${candidate.confidence}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
                FieldCheckbox(
                    label = "歌名",
                    oldValue = track.title,
                    newValue = candidate.title,
                    checked = MetadataFields.Title in selectedFields,
                    enabled = MetadataFields.Title !in track.lockedFields,
                    onCheckedChange = { checked ->
                        selectedFields = selectedFields.toggle(MetadataFields.Title, checked)
                    },
                )
                FieldCheckbox(
                    label = "歌手",
                    oldValue = track.displayArtist,
                    newValue = candidate.artist,
                    checked = MetadataFields.Artist in selectedFields,
                    enabled = MetadataFields.Artist !in track.lockedFields,
                    onCheckedChange = { checked ->
                        selectedFields = selectedFields.toggle(MetadataFields.Artist, checked)
                    },
                )
                FieldCheckbox(
                    label = "专辑",
                    oldValue = track.displayAlbum,
                    newValue = candidate.album,
                    checked = MetadataFields.Album in selectedFields,
                    enabled = MetadataFields.Album !in track.lockedFields,
                    onCheckedChange = { checked ->
                        selectedFields = selectedFields.toggle(MetadataFields.Album, checked)
                    },
                )
                if (candidate.albumArtist.isNotBlank()) {
                    FieldCheckbox(
                        label = "专辑艺人",
                        oldValue = track.albumArtist,
                        newValue = candidate.albumArtist,
                        checked = MetadataFields.AlbumArtist in selectedFields,
                        enabled = MetadataFields.AlbumArtist !in track.lockedFields,
                        onCheckedChange = { checked ->
                            selectedFields = selectedFields.toggle(MetadataFields.AlbumArtist, checked)
                        },
                    )
                }
                if (candidate.trackNumber > 0 || candidate.discNumber > 0) {
                    FieldCheckbox(
                        label = "音轨/碟号",
                        oldValue = listOf(track.trackNumber, track.discNumber)
                            .joinToString(" / "),
                        newValue = listOf(candidate.trackNumber, candidate.discNumber)
                            .joinToString(" / "),
                        checked = MetadataFields.TrackNumber in selectedFields &&
                            MetadataFields.DiscNumber in selectedFields,
                        enabled = MetadataFields.TrackNumber !in track.lockedFields &&
                            MetadataFields.DiscNumber !in track.lockedFields,
                        onCheckedChange = { checked ->
                            selectedFields = selectedFields
                                .toggle(MetadataFields.TrackNumber, checked)
                                .toggle(MetadataFields.DiscNumber, checked)
                        },
                    )
                }
                if (candidate.year > 0) {
                    FieldCheckbox(
                        label = "年份",
                        oldValue = track.year.takeIf { it > 0 }?.toString().orEmpty(),
                        newValue = candidate.year.toString(),
                        checked = MetadataFields.Year in selectedFields,
                        enabled = MetadataFields.Year !in track.lockedFields,
                        onCheckedChange = { checked ->
                            selectedFields = selectedFields.toggle(MetadataFields.Year, checked)
                        },
                    )
                }
                if (candidate.genre.isNotBlank()) {
                    FieldCheckbox(
                        label = "流派",
                        oldValue = track.genre,
                        newValue = candidate.genre,
                        checked = MetadataFields.Genre in selectedFields,
                        enabled = MetadataFields.Genre !in track.lockedFields,
                        onCheckedChange = { checked ->
                            selectedFields = selectedFields.toggle(MetadataFields.Genre, checked)
                        },
                    )
                }
                if (candidate.artworkUrl != null) {
                    FieldCheckbox(
                        label = "封面",
                        oldValue = if (track.artworkPath == null) "无" else "已有封面",
                        newValue = "下载并保存到本机",
                        checked = MetadataFields.Artwork in selectedFields,
                        enabled = MetadataFields.Artwork !in track.lockedFields,
                        onCheckedChange = { checked ->
                            selectedFields = selectedFields.toggle(MetadataFields.Artwork, checked)
                        },
                    )
                }
                FieldCheckbox(
                    label = "歌词",
                    oldValue = if (track.lyrics.isNullOrBlank()) "无" else "已有歌词",
                    newValue = "从云端获取（如可用）",
                    checked = MetadataFields.Lyrics in selectedFields,
                    enabled = MetadataFields.Lyrics !in track.lockedFields,
                    onCheckedChange = { checked ->
                        selectedFields = selectedFields.toggle(MetadataFields.Lyrics, checked)
                    },
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "已锁定或未勾选的字段不会被修改。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onDismiss) { Text("取消") }
            Spacer(Modifier.width(8.dp))
            TextButton(
                onClick = { onConfirm(selectedFields) },
                enabled = !isApplying && selectedFields.isNotEmpty(),
            ) {
                Text(if (isApplying) "应用中…" else "应用")
            }
        }
    }
}

@Composable
private fun FieldCheckbox(
    label: String,
    oldValue: String,
    newValue: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = if (enabled) onCheckedChange else null,
            enabled = enabled,
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "${oldValue.ifBlank { "（空）" }} → ${newValue.ifBlank { "（空）" }}",
                style = MaterialTheme.typography.bodyMedium,
                color = if (checked) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            if (!enabled) {
                Text(
                    text = "已锁定",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                )
            }
        }
    }
}

private fun Set<String>.toggle(field: String, enabled: Boolean): Set<String> =
    if (enabled) this + field else this - field

private fun MetadataSource.label(): String = when (this) {
    MetadataSource.Local -> "本地标签"
    MetadataSource.FileName -> "文件名推断"
    MetadataSource.Cloud -> "云端匹配"
    MetadataSource.User -> "手动编辑"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(
    queue: List<Track>,
    currentTrackId: String?,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
    onRemove: (Int) -> Unit,
) {
    GlassSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.8f)
                .padding(horizontal = 20.dp),
        ) {
            Text("播放队列", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.weight(1f)) {
                itemsIndexed(queue, key = { index, track -> "$index-${track.id}" }) { index, track ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(index) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AlbumArtwork(
                            seed = track.artworkSeed,
                            contentDescription = null,
                            modifier = Modifier.size(44.dp),
                            shape = RoundedCornerShape(MusicCornerRadius),
                            artworkPath = track.artworkPath,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (track.id == currentTrackId) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = track.displayArtist,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        IconButton(onClick = { onRemove(index) }) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "从队列移除",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OutputSheet(
    onDismiss: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
) {
    GlassSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text("输出设备", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(MusicCornerRadius))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.CloudQueue,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("系统当前输出", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "本机扬声器、蓝牙和有线耳机由系统管理",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(onClick = onOpenBluetoothSettings, modifier = Modifier.fillMaxWidth()) {
                Text("打开蓝牙设置")
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "播放时也可以从系统通知栏的媒体输出按钮切换设备。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchMatchSheet(
    state: BatchMatchUiState,
    onDismiss: () -> Unit,
    onUndoBatch: () -> Unit,
) {
    GlassSheet(
        onDismissRequest = { if (!state.isRunning) onDismiss() },
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text("批量完善歌曲信息", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (state.isRunning) "正在逐首查找高置信匹配结果" else "批量匹配已结束",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(18.dp))
            val progress = if (state.total > 0) state.current.toFloat() / state.total else 0f
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "${state.current} / ${state.total}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Text("已更新 ${state.applied}", style = MaterialTheme.typography.bodyMedium)
                Text("跳过 ${state.skipped}", style = MaterialTheme.typography.bodyMedium)
                if (state.failed > 0) {
                    Text(
                        "失败 ${state.failed}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "只自动应用置信度 ≥ 92% 且时长接近的结果。每首歌都可以在歌曲操作中撤销匹配。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            if (!state.isRunning) {
                if (state.applied > 0) {
                    TextButton(
                        onClick = onUndoBatch,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("撤销本批已应用的更新") }
                    Spacer(Modifier.height(6.dp))
                }
                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                    Text("完成")
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderSelectionSheet(
    folders: List<ScannedFolder>,
    ignoredKeys: Set<String>,
    onDismiss: () -> Unit,
    onApply: (Set<String>) -> Unit,
) {
    var visibleKeys by remember(folders, ignoredKeys) {
        mutableStateOf(
            folders.map(ScannedFolder::key)
                .filterNot(ignoredKeys::contains)
                .toSet(),
        )
    }
    GlassSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("选择显示的音频文件夹", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "取消勾选后，该文件夹内的所有音频都会从应用中隐藏",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = { visibleKeys = folders.map(ScannedFolder::key).toSet() },
                    enabled = folders.isNotEmpty(),
                ) {
                    Text("全部显示")
                }
            }
            Spacer(Modifier.height(10.dp))
            if (folders.isEmpty()) {
                Text(
                    text = "还没有扫描到文件夹",
                    modifier = Modifier.padding(vertical = 28.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    items(folders, key = ScannedFolder::key) { folder ->
                        val checked = folder.key in visibleKeys
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    visibleKeys = if (checked) {
                                        visibleKeys - folder.key
                                    } else {
                                        visibleKeys + folder.key
                                    }
                                }
                                .padding(vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = null,
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = folder.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${folder.trackCount} 首歌曲",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDismiss) { Text("取消") }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        onApply(folders.map(ScannedFolder::key).toSet() - visibleKeys)
                        onDismiss()
                    },
                ) {
                    Text("应用")
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
