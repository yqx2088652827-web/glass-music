package com.yinyue.music.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import com.yinyue.music.ui.theme.MusicCornerRadius

/** How much the surface bulges while pressed, as a fake "lens" refraction. */
private val LiquidPressScale = 1.012f

/** Peak alpha of the specular light spot, per theme. */
private val SpotPeakAlphaLight = 0.45f
private val SpotPeakAlphaDark = 0.20f

/**
 * Shared liquid-glass surface.
 *
 * Haze renders the real backdrop blur on supported devices and falls back to a
 * translucent scrim on older hardware. Visual tokens follow docs/PRD.md §5.2.
 *
 * On top of the blur this adds three "liquid" touches:
 *  - edge refraction via an AGSL runtime shader ([Modifier.liquidLens]) on Android 13+,
 *    which bends the backdrop near the rounded-rect edges like a real lens;
 *  - a specular light spot that fades in at the press position and follows the finger;
 *  - a tiny lens bulge (scale) while pressed.
 */
@Composable
fun GlassSurface(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(MusicCornerRadius),
    forceDark: Boolean? = null,
    refractionHeight: Dp = 24.dp,
    refractionAmount: Dp = 24.dp,
    chromaticAberration: Dp = 0.dp,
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

    // Liquid touch state: pressed position drives the specular spot and the lens bulge.
    val pressPosition = remember { mutableStateOf<Offset?>(null) }
    val spotCenter = animateOffsetAsState(
        targetValue = pressPosition.value ?: Offset.Zero,
        animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
        label = "glassSpotCenter",
    )
    val spotAlpha = animateFloatAsState(
        targetValue = if (pressPosition.value != null) 1f else 0f,
        animationSpec = tween(durationMillis = 240),
        label = "glassSpotAlpha",
    )
    val pressScale = animateFloatAsState(
        targetValue = if (pressPosition.value != null) LiquidPressScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "glassLensScale",
    )
    val spotPeakAlpha = if (dark) SpotPeakAlphaDark else SpotPeakAlphaLight
    val cornerShape = shape as? CornerBasedShape

    Box(
        modifier = modifier
            .graphicsLayer {
                val s = pressScale.value
                scaleX = s
                scaleY = s
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressPosition.value = down.position
                    try {
                        var pressed = true
                        while (pressed) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.pressed }
                            if (change != null) {
                                pressPosition.value = change.position
                            } else {
                                pressed = false
                            }
                        }
                    } finally {
                        pressPosition.value = null
                    }
                }
            }
            .shadow(elevation = 18.dp, shape = shape, clip = false)
            .clip(shape)
            .border(width = 1.dp, brush = border, shape = shape),
    ) {
        // Blurred backdrop; refracted near the rounded-rect edges on Android 13+.
        Box(
            Modifier
                .matchParentSize()
                .hazeEffect(state = hazeState) {
                    backgroundColor = base.copy(alpha = if (dark) 0.82f else 0.84f)
                    tints = listOf(HazeTint(base.copy(alpha = if (dark) 0.12f else 0.16f)))
                    blurRadius = 28.dp
                    noiseFactor = 0.025f
                }
                .then(
                    if (cornerShape != null) {
                        Modifier.liquidLens(
                            shape = cornerShape,
                            refractionHeight = refractionHeight,
                            refractionAmount = refractionAmount,
                            chromaticAberration = chromaticAberration,
                        )
                    } else {
                        Modifier
                    },
                ),
        )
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
        // Dynamic specular light spot, kept below the content so text stays crisp.
        Box(
            Modifier
                .matchParentSize()
                .drawBehind {
                    val a = spotAlpha.value
                    if (a > 0.01f) {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = spotPeakAlpha * a),
                                    Color.Transparent,
                                ),
                                center = spotCenter.value,
                                radius = size.maxDimension * 0.55f,
                            ),
                        )
                    }
                },
        )
        content()
    }
}
