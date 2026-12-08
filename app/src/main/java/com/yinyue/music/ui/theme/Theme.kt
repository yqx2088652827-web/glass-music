package com.yinyue.music.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/** One shared corner radius for every rounded-rectangle surface in the app. */
val MusicCornerRadius = 16.dp

private val MusicShapes = Shapes(
    extraSmall = RoundedCornerShape(MusicCornerRadius),
    small = RoundedCornerShape(MusicCornerRadius),
    medium = RoundedCornerShape(MusicCornerRadius),
    large = RoundedCornerShape(MusicCornerRadius),
    extraLarge = RoundedCornerShape(MusicCornerRadius),
)

private val LightColors = lightColorScheme(
    primary = MusicRed,
    onPrimary = PaperElevated,
    primaryContainer = MusicRedSoft,
    onPrimaryContainer = MusicRed,
    background = Paper,
    onBackground = Ink,
    surface = PaperElevated,
    onSurface = Ink,
    surfaceVariant = Paper,
    onSurfaceVariant = InkSecondary,
    outline = HairlineLight,
    outlineVariant = HairlineLight,
)

private val DarkColors = darkColorScheme(
    primary = MusicRed,
    onPrimary = PaperElevated,
    primaryContainer = MusicRed.copy(alpha = 0.18f),
    onPrimaryContainer = MusicRed,
    background = Night,
    onBackground = PaperElevated,
    surface = NightElevated,
    onSurface = PaperElevated,
    surfaceVariant = NightElevated,
    onSurfaceVariant = NightSecondary,
    outline = HairlineDark,
    outlineVariant = HairlineDark,
)

@Composable
fun MusicTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MusicTypography,
        shapes = MusicShapes,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides colorScheme.onBackground,
            content = content,
        )
    }
}
