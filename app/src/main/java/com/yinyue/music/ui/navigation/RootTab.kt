package com.yinyue.music.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.ui.graphics.vector.ImageVector

enum class RootTab(
    val label: String,
    val icon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    Home("主页", Icons.Rounded.Home, Icons.Outlined.Home),
    Library("资料库", Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic),
    Search("搜索", Icons.Rounded.Search, Icons.Outlined.Search),
}
