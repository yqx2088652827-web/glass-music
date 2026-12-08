package com.yinyue.music.ui.navigation

sealed interface LibraryDetail {
    data class Album(val id: String) : LibraryDetail
    data class Artist(val name: String) : LibraryDetail
    data class Playlist(val id: String) : LibraryDetail
}
