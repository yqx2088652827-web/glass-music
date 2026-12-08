package com.yinyue.music.data.library

import com.yinyue.music.domain.model.Track
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

data class DuplicateGroup(
    val title: String,
    val artist: String,
    val tracks: List<Track>,
) {
    val primaryCandidate: Track
        get() = tracks.maxWithOrNull(
            compareBy<Track>(
                { completeness(it) },
                { it.playCount },
                { it.favorite },
                { -it.dateAdded },
            ),
        ) ?: tracks.first()

    private fun completeness(track: Track): Int {
        var score = 0
        if (track.title.isNotBlank()) score++
        if (track.artist.isNotBlank()) score++
        if (track.album.isNotBlank()) score++
        if (track.albumArtist.isNotBlank()) score++
        if (track.artworkPath != null) score++
        if (!track.lyrics.isNullOrBlank()) score++
        if (track.year > 0) score++
        if (track.genre.isNotBlank()) score++
        return score
    }
}

/**
 * Finds likely duplicate tracks using local-only fingerprints: normalized title/artist plus a
 * duration tolerance. No audio content is read, hashed server-side or uploaded.
 */
object DuplicateDetector {

    const val DEFAULT_DURATION_TOLERANCE_MS = 2_000L

    fun findDuplicates(
        tracks: List<Track>,
        durationToleranceMs: Long = DEFAULT_DURATION_TOLERANCE_MS,
    ): List<DuplicateGroup> {
        val grouped = tracks
            .filter { it.isAvailable && it.title.isNotBlank() }
            .groupBy { "${normalize(it.title)}\u0000${normalize(it.artist)}" }
        val groups = mutableListOf<DuplicateGroup>()
        grouped.values.forEach { candidates ->
            if (candidates.size < 2) return@forEach
            val clusters = mutableListOf<MutableList<Track>>()
            candidates.sortedBy(Track::durationMs).forEach { track ->
                val cluster = clusters.firstOrNull { existing ->
                    val anchor = existing.first()
                    val sameDuration = if (anchor.durationMs <= 0L || track.durationMs <= 0L) {
                        anchor.durationMs == track.durationMs
                    } else {
                        abs(anchor.durationMs - track.durationMs) <= durationToleranceMs
                    }
                    sameDuration
                }
                if (cluster != null) cluster += track else clusters += mutableListOf(track)
            }
            clusters.filter { it.size > 1 }.forEach { cluster ->
                val primary = cluster.maxWithOrNull(
                    compareBy<Track>({ it.playCount }, { !it.favorite }, { it.dateAdded }),
                ) ?: cluster.first()
                groups += DuplicateGroup(
                    title = primary.title,
                    artist = primary.displayArtist,
                    tracks = cluster.sortedWith(
                        compareByDescending<Track> { it.playCount }.thenBy { it.title },
                    ),
                )
            }
        }
        return groups.sortedWith(
            compareByDescending<DuplicateGroup> { it.tracks.size }
                .thenBy { it.title.lowercase(Locale.ROOT) },
        )
    }

    fun normalize(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
            .replace(Regex("[\\(（\\[【].*?[\\)）\\]】]"), " ")
            .replace(Regex("[\\p{Punct}\\s]+"), "")
            .trim()
}
