package com.yinyue.music.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yinyue.music.domain.model.Track
import com.yinyue.music.ui.navigation.RootTab
import dev.chrisbanes.haze.HazeState

/**
 * Collapsed dock: three separate glass capsules — [主页] [迷你播放器] [搜索].
 * Shown while the page is scrolled away from the top/bottom.
 */
@Composable
fun CollapsedDock(
    selectedTab: RootTab,
    track: Track,
    isPlaying: Boolean,
    hazeState: HazeState,
    onTabSelected: (RootTab) -> Unit,
    onOpenPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DockTabCapsule(
            tab = RootTab.Home,
            selected = selectedTab == RootTab.Home,
            hazeState = hazeState,
            onClick = { onTabSelected(RootTab.Home) },
        )
        Spacer(Modifier.width(8.dp))
        GlassSurface(
            hazeState = hazeState,
            modifier = Modifier
                .weight(1f)
                .height(56.dp),
            shape = RoundedCornerShape(28.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp)
                    .clickable(onClickLabel = "打开播放器", onClick = onOpenPlayer),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AlbumArtwork(
                    seed = track.artworkSeed,
                    contentDescription = null,
                    modifier = Modifier.size(40.dp),
                    shape = RoundedCornerShape(12.dp),
                    artworkPath = track.artworkPath,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                IconButton(onClick = onTogglePlayPause) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "暂停" else "播放",
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        DockTabCapsule(
            tab = RootTab.Search,
            selected = selectedTab == RootTab.Search,
            hazeState = hazeState,
            onClick = { onTabSelected(RootTab.Search) },
        )
    }
}

@Composable
private fun DockTabCapsule(
    tab: RootTab,
    selected: Boolean,
    hazeState: HazeState,
    onClick: () -> Unit,
) {
    val tint = if (selected) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
    }
    GlassSurface(
        hazeState = hazeState,
        modifier = Modifier.size(56.dp),
        shape = RoundedCornerShape(28.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(onClickLabel = tab.label, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (selected) tab.icon else tab.unselectedIcon,
                contentDescription = tab.label,
                tint = tint,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}
