package com.yinyue.music.domain.model

object MetadataFields {
    const val Title = "title"
    const val Artist = "artist"
    const val Album = "album"
    const val AlbumArtist = "albumArtist"
    const val TrackNumber = "trackNumber"
    const val DiscNumber = "discNumber"
    const val Year = "year"
    const val Genre = "genre"
    const val Artwork = "artwork"
    const val Lyrics = "lyrics"

    val All: Set<String> = setOf(
        Title,
        Artist,
        Album,
        AlbumArtist,
        TrackNumber,
        DiscNumber,
        Year,
        Genre,
        Artwork,
        Lyrics,
    )
}
