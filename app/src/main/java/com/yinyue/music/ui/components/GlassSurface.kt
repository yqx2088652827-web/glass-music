package com.yinyue.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import com.yinyue.music.ui.theme.MusicCornerRadius

/**
 * Shared liquid-glass surface.
 *
 * Haze renders the real backdrop blur on supported devices and falls back to a
 * translucent scrim on older hardware. Visual tokens follow docs/PRD.md §5.2.
 */
@Composable
fun GlassSurface(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(MusicCornerRadius),
    forceDark: Boolean? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val dark = forceDark ?: isSystemInDarkTheme()
    val base = if (dark) Color(0xFF19191C) else Color.White
    val border = Brush.linearGradient(
        listOf(
            Color.White.copy(alpha = if (dark) 0.26f else 0.86f),
            Color.White.copy(alpha = 0.10f),
            Color.Black.copy(alpha = if (dark) 0.10f else 0.05f),
        ),
    )

    Box(
        modifier = modifier
            .shadow(elevation = 18.dp, shape = shape, clip = false)
            .clip(shape)
            .hazeEffect(state = hazeState) {
                backgroundColor = base.copy(alpha = if (dark) 0.82f else 0.84f)
                tints = listOf(HazeTint(base.copy(alpha = if (dark) 0.12f else 0.16f)))
                blurRadius = 28.dp
                noiseFactor = 0.025f
            }
            .border(width = 1.dp, brush = border, shape = shape),
    ) {
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (dark) 0.08f else 0.28f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )
        content()
    }
}
