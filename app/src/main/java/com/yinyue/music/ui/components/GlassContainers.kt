package com.yinyue.music.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.rememberHazeState

/**
 * Provides the app-wide [HazeState] to glass surfaces so popups don't have to
 * thread it through every signature. Falls back to an isolated state when absent.
 */
val LocalAppHazeState = compositionLocalOf<HazeState?> { null }

/**
 * Frosted-glass background for popup surfaces (sheets/dialogs): real backdrop blur
 * on supported devices with a scrim fallback, plus a subtle glass edge highlight.
 * No press/lens interaction — lighter than [GlassSurface].
 */
@Composable
fun Modifier.glassSurface(
    shape: Shape,
    blurRadiusDp: Dp = 26.dp,
): Modifier {
    val dark = isSystemInDarkTheme()
    val base = if (dark) Color(0xFF1C1C1E) else Color.White
    val hazeState = LocalAppHazeState.current ?: rememberHazeState()
    val border = Brush.linearGradient(
        listOf(
            Color.White.copy(alpha = if (dark) 0.22f else 0.80f),
            Color.White.copy(alpha = 0.08f),
            Color.Black.copy(alpha = if (dark) 0.10f else 0.05f),
        ),
    )
    return this
        .clip(shape)
        .hazeEffect(state = hazeState) {
            backgroundColor = base.copy(alpha = if (dark) 0.90f else 0.92f)
            tints = listOf(HazeTint(base.copy(alpha = if (dark) 0.10f else 0.14f)))
            blurRadius = blurRadiusDp
            noiseFactor = 0.02f
        }
        .border(width = 1.dp, brush = border, shape = shape)
}

/**
 * Bottom sheet with a liquid-glass container (top-rounded, frosted).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        modifier = modifier,
        containerColor = Color.Transparent,
        dragHandle = null,
        scrimColor = Color.Black.copy(alpha = 0.40f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .glassSurface(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .padding(top = 12.dp)
                .navigationBarsPadding(),
            content = content,
        )
    }
}

/**
 * Alert-style dialog with a liquid-glass container. Centered with a consistent
 * width so the whitespace on all four sides stays balanced.
 */
@Composable
fun GlassAlertDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth(0.88f)
                    .glassSurface(RoundedCornerShape(28.dp))
                    .padding(24.dp),
                content = content,
            )
        }
    }
}
