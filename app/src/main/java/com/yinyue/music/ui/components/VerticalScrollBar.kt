package com.yinyue.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Minimal scroll indicator that only shows while the list is actively scrolling,
 * then fades away after a short idle delay.
 */
@Composable
fun VerticalScrollBar(
    listState: LazyListState,
    modifier: Modifier = Modifier,
    thumbWidth: Dp = 4.dp,
    minimumThumbHeight: Dp = 44.dp,
) {
    var visible by remember { mutableStateOf(false) }
    val scrolling = listState.isScrollInProgress
    LaunchedEffect(scrolling) {
        if (scrolling) {
            visible = true
        } else {
            delay(750)
            visible = false
        }
    }

    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(animationSpec = tween(120)),
        exit = fadeOut(animationSpec = tween(280)),
    ) {
        val layoutInfo = listState.layoutInfo
        val visibleItems = layoutInfo.visibleItemsInfo
        val totalItems = layoutInfo.totalItemsCount
        if (totalItems == 0 || visibleItems.isEmpty() || visibleItems.size >= totalItems) {
            Box(Modifier.fillMaxSize())
        } else {
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) {
                val viewport = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset)
                    .toFloat()
                    .coerceAtLeast(1f)
                val averageItemSize = visibleItems.sumOf { it.size }.toFloat() / visibleItems.size
                val estimatedContent = (totalItems * averageItemSize).coerceAtLeast(viewport)
                val firstItem = visibleItems.first()
                val scrollOffset = firstItem.index * averageItemSize + firstItem.offset
                val maxScroll = (estimatedContent - viewport).coerceAtLeast(1f)
                val fraction = (viewport / estimatedContent).coerceIn(0.04f, 1f)
                val thumbHeight = (maxHeight * fraction)
                    .coerceAtLeast(minimumThumbHeight)
                    .coerceAtMost(maxHeight)
                val thumbTop = (maxHeight - thumbHeight) *
                    (scrollOffset / maxScroll).coerceIn(0f, 1f)

                Box(
                    modifier = Modifier
                        .offset(y = thumbTop)
                        .width(thumbWidth)
                        .height(thumbHeight)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)),
                )
            }
        }
    }
}
