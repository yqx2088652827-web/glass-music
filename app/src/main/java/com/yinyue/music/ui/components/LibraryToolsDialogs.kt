package com.yinyue.music.ui.components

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yinyue.music.core.util.formatDuration
import com.yinyue.music.data.library.DuplicateGroup
import com.yinyue.music.domain.model.MetadataFields
import com.yinyue.music.domain.model.Track
import com.yinyue.music.ui.DuplicateUiState
import com.yinyue.music.ui.theme.MusicCornerRadius

@Composable
fun WriteTagsDialog(
    track: Track,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit,
) {
    var selected by remember(track.id) {
        mutableStateOf(
            buildSet {
                if (track.title.isNotBlank()) add(MetadataFields.Title)
                if (track.artist.isNotBlank()) add(MetadataFields.Artist)
                if (track.album.isNotBlank()) add(MetadataFields.Album)
                if (track.genre.isNotBlank()) add(MetadataFields.Genre)
                if (track.year > 0) add(MetadataFields.Year)
                if (track.trackNumber > 0) add(MetadataFields.TrackNumber)
            },
        )
    }
    val fields = listOf(
        MetadataFields.Title to "歌名：${track.title}",
        MetadataFields.Artist to "歌手：${track.displayArtist}",
        MetadataFields.Album to "专辑：${track.displayAlbum}",
        MetadataFields.Genre to "流派：${track.genre.ifBlank { "（空）" }}",
        MetadataFields.Year to "年份：${track.year.takeIf { it > 0 } ?: "（空）"}",
        MetadataFields.TrackNumber to "音轨号：${track.trackNumber}",
    )
    GlassAlertDialog(onDismissRequest = onDismiss) {
        Text("写入文件标签？", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(16.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 500.dp)
                .verticalScroll(rememberScrollState()),
        ) {
                Text(
                    text = "只修改音频文件的文本标签，不改动音频内容或文件名。写入前会保存原标签快照；" +
                        "写入后会立即校验，失败会自动回滚。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                fields.forEach { (field, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(MusicCornerRadius))
                            .clickable {
                                selected = if (field in selected) {
                                    selected - field
                                } else {
                                    selected + field
                                }
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = field in selected,
                            onCheckedChange = { checked ->
                                selected = if (checked) selected + field else selected - field
                            },
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "仅支持系统媒体库管理且已获得写入授权的文件。文件夹导入（SAF）文件和内嵌封面" +
                        "暂不支持写回，应用内信息始终保留。",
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
                enabled = selected.isNotEmpty(),
                onClick = { onConfirm(selected) },
            ) { Text("写入") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuplicateMergeSheet(
    state: DuplicateUiState,
    onDismiss: () -> Unit,
    onMerge: (DuplicateGroup) -> Unit,
) {
    GlassSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .padding(horizontal = 20.dp),
        ) {
            Text("整理重复歌曲", style = MaterialTheme.typography.headlineMedium)
            Text(
                text = "按歌名、歌手和时长在本机识别重复项。合并只整理资料库记录，绝不删除设备上的音频文件。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            when {
                state.isLoading -> {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center,
                    ) { CircularProgressIndicator() }
                }

                state.groups.isEmpty() -> {
                    Text(
                        text = "没有发现重复歌曲。",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 40.dp),
                    )
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        items(state.groups) { group ->
                            DuplicateGroupCard(
                                group = group,
                                enabled = !state.isMerging,
                                onMerge = { onMerge(group) },
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
            if (state.isMerging) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("正在合并…", style = MaterialTheme.typography.labelMedium)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DuplicateGroupCard(
    group: DuplicateGroup,
    enabled: Boolean,
    onMerge: () -> Unit,
) {
    Column(Modifier.padding(vertical = 12.dp)) {
        Text(
            text = group.title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "${group.artist} · ${group.tracks.size} 个版本",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        val primary = group.primaryCandidate
        group.tracks.forEach { track ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AlbumArtwork(
                    seed = track.artworkSeed,
                    contentDescription = null,
                    modifier = Modifier.size(36.dp),
                    shape = RoundedCornerShape(MusicCornerRadius),
                    artworkPath = track.artworkPath,
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = track.title + if (track.id == primary.id) "（保留）" else "",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${track.displayAlbum} · ${formatDuration(track.durationMs)} · " +
                            "播放 ${track.playCount} 次",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = onMerge,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("保留“${primary.title}”，合并其余 ${group.tracks.size - 1} 条记录")
        }
    }
}

