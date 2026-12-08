package com.yinyue.music.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import java.io.File
import com.yinyue.music.ui.theme.MusicCornerRadius

private val artPalettes = listOf(
    listOf(Color(0xFFEF5B5B), Color(0xFFF0A35E), Color(0xFF7A1E2C)),
    listOf(Color(0xFF0F4C81), Color(0xFF2AA7A1), Color(0xFF071D38)),
    listOf(Color(0xFF6D8F73), Color(0xFFC5B27A), Color(0xFF2B3B32)),
    listOf(Color(0xFF3655D9), Color(0xFF8859E8), Color(0xFF10143A)),
    listOf(Color(0xFF9B3B72), Color(0xFFE77B8B), Color(0xFF2A1024)),
    listOf(Color(0xFFC5892D), Color(0xFFE9C46A), Color(0xFF452B1A)),
)

fun albumPalette(seed: Int): List<Color> = artPalettes[Math.floorMod(seed, artPalettes.size)]

/**
 * Deterministic, locally generated cover used until indexed artwork is available.
 * A real artwork URI can replace this composable at the call site without changing layout.
 */
@Composable
fun AlbumArtwork(
    seed: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(MusicCornerRadius),
    artworkPath: String? = null,
) {
    val palette = albumPalette(seed)
    val artworkFile = artworkPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
    val gradient = Brush.linearGradient(
        colors = palette,
        start = Offset.Zero,
        end = Offset.Infinite,
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(gradient)
            .semantics {
                if (contentDescription != null) {
                    this.contentDescription = contentDescription
                }
            },
    ) {
        if (artworkFile != null) {
            AsyncImage(
                model = artworkFile,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Canvas(Modifier.fillMaxSize()) {
            val shortest = size.minDimension
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.30f), Color.Transparent),
                    center = Offset(size.width * 0.78f, size.height * 0.18f),
                    radius = shortest * 0.72f,
                ),
                radius = shortest * 0.72f,
                center = Offset(size.width * 0.78f, size.height * 0.18f),
            )
            drawCircle(
                color = Color.Black.copy(alpha = 0.12f),
                radius = shortest * 0.55f,
                center = Offset(size.width * 0.10f, size.height * 0.92f),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.18f),
                radius = shortest * 0.34f,
                center = Offset(size.width * 0.74f, size.height * 0.72f),
                style = Stroke(width = shortest * 0.012f),
            )
            drawArc(
                color = Color.White.copy(alpha = 0.16f),
                startAngle = 205f,
                sweepAngle = 112f,
                useCenter = false,
                topLeft = Offset(size.width * 0.08f, size.height * 0.16f),
                size = Size(shortest * 0.52f, shortest * 0.52f),
                style = Stroke(width = shortest * 0.014f),
            )

            val barWidth = shortest * 0.045f
            val gap = barWidth * 1.3f
            val heights = listOf(0.20f, 0.34f, 0.47f, 0.27f, 0.39f)
            val totalWidth = heights.size * barWidth + (heights.size - 1) * gap
            var x = (size.width - totalWidth) / 2f
            val centerY = size.height * 0.51f
            heights.forEach { fraction ->
                val barHeight = shortest * fraction
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.76f),
                    topLeft = Offset(x, centerY - barHeight / 2f),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                )
                x += barWidth + gap
            }
            }
        }
    }
}
