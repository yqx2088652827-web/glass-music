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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yinyue.music.data.lyrics.LrcParser
import com.yinyue.music.domain.model.Track
import com.yinyue.music.ui.LyricsUiState
import com.yinyue.music.ui.components.GlassSurface
import com.yinyue.music.ui.components.albumPalette
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import com.yinyue.music.ui.theme.MusicCornerRadius

@Composable
fun LyricsScreen(
    track: Track,
    positionMs: Long,
    state: LyricsUiState,
    onClose: () -> Unit,
    onFetchLyrics: () -> Unit,
    onSeekMs: (Long) -> Unit,
    onOffsetChange: (Long) -> Unit,
    onImportLrc: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = albumPalette(track.artworkSeed)
    val rawContent = state.content ?: track.lyrics
    val lines = remember(rawContent) {
        if (rawContent.isNullOrBlank()) emptyList() else LrcParser.parse(rawContent)
    }
    val offset = track.lyricsOffsetMs
    val adjusted = remember(lines, offset) {
        lines.map { it.copy(timeMs = (it.timeMs + offset).coerceAtLeast(0L)) }
    }
    val currentIndex = remember(adjusted, positionMs) {
        if (adjusted.isEmpty()) -1
        else adjusted.indexOfLast { it.timeMs <= positionMs }.coerceAtLeast(0)
    }
    val listState = rememberLazyListState()

    LaunchedEffect(currentIndex, adjusted.isNotEmpty()) {
        if (currentIndex >= 0 && adjusted.isNotEmpty()) {
            listState.animateScrollToItem((currentIndex - 2).coerceAtLeast(0))
        }
    }

    val background = Brush.verticalGradient(
        listOf(
            palette.first().copy(alpha = 0.55f),
            Color(0xFF101014),
            Color(0xFF060608),
        ),
    )

    val lyricsHaze = rememberHazeState()
    Box(
        modifier = modifier
            .fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(background)
                .hazeSource(lyricsHaze),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
        ) {
            GlassSurface(
                hazeState = lyricsHaze,
                forceDark = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onClose) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "关闭歌词",
                            tint = Color.White.copy(alpha = 0.9f),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "歌词",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.55f),
                        )
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                        )
                    }
                    IconButton(
                        onClick = onFetchLyrics,
                        enabled = !state.isLoading,
                    ) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "重新获取歌词",
                            tint = Color.White.copy(alpha = 0.75f),
                        )
                    }
                }
            }

            when {
                state.isLoading -> {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color.White)
                    }
                }

                !state.errorMessage.isNullOrBlank() && adjusted.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White.copy(alpha = 0.72f),
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(10.dp))
                        TextButton(onClick = onFetchLyrics) {
                            Text("重试", color = Color.White)
                        }
                    }
                }

                rawContent.isNullOrBlank() -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = "这首歌还没有歌词",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "可以从云端获取同步歌词",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.58f),
                        )
                        Spacer(Modifier.height(16.dp))
                        TextButton(onClick = onFetchLyrics) {
                            Text("获取歌词", color = Color.White)
                        }
                        TextButton(onClick = onImportLrc) {
                            Text("导入 LRC 文件", color = Color.White.copy(alpha = 0.75f))
                        }
                    }
                }

                adjusted.isNotEmpty() -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 120.dp),
                    ) {
                        itemsIndexed(adjusted) { index, line ->
                            val active = index == currentIndex
                            Text(
                                text = line.text.ifBlank { " " },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSeekMs(line.timeMs) }
                                    .padding(vertical = 9.dp, horizontal = 4.dp),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) {
                                    Color.White
                                } else {
                                    Color.White.copy(alpha = 0.38f)
                                },
                                textAlign = TextAlign.Start,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OffsetButton("−0.5s") { onOffsetChange(offset - 500L) }
                        Text(
                            text = "偏移 ${offset / 1_000f}s",
                            modifier = Modifier.padding(horizontal = 12.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.5f),
                        )
                        OffsetButton("+0.5s") { onOffsetChange(offset + 500L) }
                        TextButton(onClick = onImportLrc) {
                            Text("导入 LRC", color = Color.White.copy(alpha = 0.7f))
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 80.dp),
                    ) {
                        item {
                            Text(
                                text = rawContent.orEmpty(),
                                style = MaterialTheme.typography.bodyLarge,
                                color = Color.White.copy(alpha = 0.84f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OffsetButton(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        modifier = Modifier
            .clickable(onClick = onClick)
            .background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(MusicCornerRadius))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        style = MaterialTheme.typography.labelSmall,
        color = Color.White.copy(alpha = 0.8f),
    )
}
