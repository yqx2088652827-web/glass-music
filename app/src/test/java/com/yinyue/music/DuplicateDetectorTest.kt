package com.yinyue.music

import com.yinyue.music.data.library.DuplicateDetector
import com.yinyue.music.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DuplicateDetectorTest {

    @Test
    fun groupsSameTitleArtistAndCloseDuration() {
        val tracks = listOf(
            track("1", "夜曲", "周杰伦", 226_000L),
            track("2", "夜曲 (Live)", "周杰伦", 227_500L),
            track("3", "夜曲", "周杰伦", 250_000L),
        )
        val groups = DuplicateDetector.findDuplicates(tracks)
        assertEquals(1, groups.size)
        assertEquals(setOf("1", "2"), groups.single().tracks.map(Track::id).toSet())
    }

    @Test
    fun doesNotGroupDifferentArtists() {
        val tracks = listOf(
            track("1", "Hello", "A", 200_000L),
            track("2", "Hello", "B", 200_000L),
        )
        assertTrue(DuplicateDetector.findDuplicates(tracks).isEmpty())
    }

    @Test
    fun normalizesPunctuationAndFullWidthForms() {
        val tracks = listOf(
            track("1", "Ｈｅｌｌｏ, World!", "Artist", 200_000L),
            track("2", "hello world", "artist", 200_500L),
        )
        val groups = DuplicateDetector.findDuplicates(tracks)
        assertEquals(1, groups.size)
        assertEquals(2, groups.single().tracks.size)
    }

    private fun track(id: String, title: String, artist: String, durationMs: Long) = Track(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = title,
        artist = artist,
        durationMs = durationMs,
    )
}
