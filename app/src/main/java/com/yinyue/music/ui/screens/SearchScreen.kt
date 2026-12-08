package com.yinyue.music.ui.screens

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yinyue.music.domain.model.Track
import com.yinyue.music.ui.MusicUiState
import com.yinyue.music.ui.components.ScreenBottomInset
import com.yinyue.music.ui.components.SongRow
import com.yinyue.music.ui.components.albumPalette
import com.yinyue.music.ui.navigation.LibrarySection
import com.github.promeg.pinyinhelper.Pinyin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import com.yinyue.music.ui.theme.MusicCornerRadius

private val recentSearches = listOf("林深", "城市微光", "夜航星", "南岸乐队")

private data class BrowseCategory(
    val title: String,
    val subtitle: String,
    val librarySection: LibrarySection? = null,
    val opensHome: Boolean = false,
)

private data class SearchIndexEntry(
    val pinyin: String,
    val initials: String,
)

private val browseCategories = listOf(
    BrowseCategory("歌曲", "按标题浏览", LibrarySection.Songs),
    BrowseCategory("专辑", "完整唱片", LibrarySection.Albums),
    BrowseCategory("艺人", "熟悉的声音", LibrarySection.Artists),
    BrowseCategory("播放列表", "你的编排", LibrarySection.Playlists),
    BrowseCategory("收藏", "喜欢的音乐", LibrarySection.Playlists),
    BrowseCategory("最近添加", "刚刚入柜", opensHome = true),
)

@Composable
fun SearchScreen(
    uiState: MusicUiState,
    onPlay: (Track, List<Track>) -> Unit,
    onShowActions: (Track) -> Unit,
    onOpenLibrarySection: (LibrarySection) -> Unit,
    onOpenHome: () -> Unit,
    onScrollExtentChanged: (atTop: Boolean, atBottom: Boolean) -> Unit,
    scrollToTopSignal: Int,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0) listState.animateScrollToItem(0)
    }
    LaunchedEffect(listState) {
        snapshotFlow {
            !listState.canScrollBackward to !listState.canScrollForward
        }.collect { (atTop, atBottom) -> onScrollExtentChanged(atTop, atBottom) }
    }
    val keyboardController = LocalSoftwareKeyboardController.current

    val searchIndex by produceState(
        initialValue = emptyMap<String, SearchIndexEntry>(),
        key1 = uiState.tracks,
    ) {
        value = withContext(Dispatchers.Default) {
            uiState.tracks.associate { track ->
                val searchable = listOf(
                    track.title,
                    track.displayArtist,
                    track.displayAlbum,
                    track.genre,
                    track.fileName,
                ).joinToString(" ")
                val pinyin = runCatching {
                    Pinyin.toPinyin(searchable, "").lowercase(Locale.ROOT)
                }.getOrDefault("")
                val initials = buildString {
                    searchable.forEach { char ->
                        when {
                            Pinyin.isChinese(char) -> {
                                Pinyin.toPinyin(char).firstOrNull()
                                    ?.lowercaseChar()
                                    ?.let(::append)
                            }
                            char.isLetterOrDigit() -> append(char.lowercaseChar())
                        }
                    }
                }
                track.id to SearchIndexEntry(pinyin = pinyin, initials = initials)
            }
        }
    }

    val results = if (query.isBlank()) {
        emptyList()
    } else {
        val normalized = query.trim()
        val compact = normalized.lowercase(Locale.ROOT).replace(" ", "")
        uiState.tracks.filter { track ->
            val pinyinIndex = searchIndex[track.id]
            track.title.contains(normalized, ignoreCase = true) ||
                track.artist.contains(normalized, ignoreCase = true) ||
                track.album.contains(normalized, ignoreCase = true) ||
                track.genre.contains(normalized, ignoreCase = true) ||
                track.fileName.contains(normalized, ignoreCase = true) ||
                pinyinIndex?.pinyin?.contains(compact) == true ||
                pinyinIndex?.initials?.contains(compact) == true
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding(),
    ) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text(
                text = "搜索",
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(14.dp))
            TextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(
                        text = "搜索歌曲、歌手、拼音或首字母",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "清除搜索",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    null
                },
                singleLine = true,
                shape = RoundedCornerShape(MusicCornerRadius),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = { keyboardController?.hide() },
                ),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = MaterialTheme.colorScheme.primary,
                ),
            )
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 20.dp,
                bottom = ScreenBottomInset,
            ),
        ) {
            if (query.isBlank()) {
                item {
                    Text(
                        text = "浏览本地资料库",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.height(12.dp))
                }

                items(browseCategories.chunked(2)) { row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        row.forEach { category ->
                            BrowseCategoryCard(
                                title = category.title,
                                subtitle = category.subtitle,
                                seed = browseCategories.indexOf(category),
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    when {
                                        category.opensHome -> onOpenHome()
                                        category.librarySection != null ->
                                            onOpenLibrarySection(category.librarySection)
                                    }
                                },
                            )
                        }
                        if (row.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }

                item {
                    Spacer(Modifier.height(24.dp))
                    Text(
                        text = "最近搜索",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        recentSearches.take(3).forEach { search ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(MusicCornerRadius))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .clickable { query = search }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = search,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            } else if (results.isEmpty()) {
                item {
                    EmptySearchResult(query = query)
                }
            } else {
                item {
                    Text(
                        text = "${results.size} 首歌曲",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                items(results, key = Track::id) { track ->
                    SongRow(
                        track = track,
                        onClick = {
                            keyboardController?.hide()
                            onPlay(track, results)
                        },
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
private fun BrowseCategoryCard(
    title: String,
    subtitle: String,
    seed: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val palette = albumPalette(seed + 1)
    Box(
        modifier = modifier
            .height(82.dp)
            .clip(RoundedCornerShape(MusicCornerRadius))
            .background(
                Brush.linearGradient(
                    listOf(palette.first().copy(alpha = 0.92f), palette.last()),
                ),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun EmptySearchResult(query: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 54.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(62.dp)
                .clip(RoundedCornerShape(MusicCornerRadius))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.SearchOff,
                contentDescription = null,
                modifier = Modifier.size(28.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = "没有找到“$query”",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(5.dp))
        Text(
            text = "试试歌曲名、歌手或专辑名",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
