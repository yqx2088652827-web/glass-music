package com.yinyue.music.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yinyue.music.data.settings.ThemeMode
import com.yinyue.music.ui.theme.MusicTheme

@Composable
fun MusicRoot(viewModel: MusicViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isAppReady by viewModel.isAppReady.collectAsStateWithLifecycle()
    val darkTheme = when (uiState.settings.themeMode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }

    MusicTheme(darkTheme = darkTheme) {
        MusicApp(
            viewModel = viewModel,
            uiState = uiState,
            darkTheme = darkTheme,
            isAppReady = isAppReady,
        )
    }
}
