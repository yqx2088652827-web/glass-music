package com.yinyue.music.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.vector.ImageVector

enum class RootTab(
    val label: String,
    val icon: ImageVector,
) {
    Home("现在就听", Icons.Rounded.Home),
    Library("资料库", Icons.Rounded.LibraryMusic),
    Search("搜索", Icons.Rounded.Search),
    Settings("设置", Icons.Rounded.Settings),
}
