package com.yinyue.music.domain.model

enum class FileState {
    Available,
    Missing,
}

enum class MetadataSource {
    Local,
    FileName,
    Cloud,
    User,
}

data class Track(
    val id: String,
    val uri: String,
    val title: String,
    val artist: String = "",
    val album: String = "",
    val albumArtist: String = "",
    val durationMs: Long = 0L,
    val trackNumber: Int = 0,
    val discNumber: Int = 0,
    val year: Int = 0,
    val genre: String = "",
    val artworkPath: String? = null,
    val fileName: String = "",
    val mimeType: String = "",
    val folderKey: String = "",
    val folderName: String = "",
    val favorite: Boolean = false,
    val dateAdded: Long = 0L,
    val lastPlayedAt: Long = 0L,
    val playCount: Int = 0,
    val fileState: FileState = FileState.Available,
    val lyrics: String? = null,
    val lyricsSource: String? = null,
    val lyricsOffsetMs: Long = 0L,
    val lockedFields: Set<String> = emptySet(),
    val metadataSource: MetadataSource = MetadataSource.Local,
    val originalSnapshot: String? = null,
    val matchSnapshot: String? = null,
    val matchHistoryCount: Int = 0,
    val tagWriteHistoryCount: Int = 0,
    val artworkSeed: Int = id.hashCode(),
) {
    val displayArtist: String get() = artist.ifBlank { "未知艺人" }
    val displayAlbum: String get() = album.ifBlank { "未分类专辑" }
    val effectiveFolderKey: String get() = folderKey.ifBlank { UNKNOWN_FOLDER_KEY }
    val effectiveFolderName: String get() = folderName.ifBlank { "其他音频" }
    val isAvailable: Boolean get() = fileState == FileState.Available

    companion object {
        const val UNKNOWN_FOLDER_KEY = "folder:unknown"
    }
}

data class AlbumSummary(
    val id: String,
    val title: String,
    val artist: String,
    val artworkPath: String? = null,
    val trackIds: List<String>,
    val artworkSeed: Int = id.hashCode(),
)

data class ArtistSummary(
    val name: String,
    val artworkPath: String? = null,
    val albumTitles: List<String>,
    val trackCount: Int,
    val artworkSeed: Int = name.hashCode(),
)

data class PlaylistSummary(
    val id: String,
    val title: String,
    val subtitle: String,
    val trackIds: List<String>,
    val artworkPath: String? = null,
    val artworkSeed: Int = id.hashCode(),
    val isSystem: Boolean = false,
)

data class ScannedFolder(
    val key: String,
    val displayName: String,
    val trackCount: Int,
)
