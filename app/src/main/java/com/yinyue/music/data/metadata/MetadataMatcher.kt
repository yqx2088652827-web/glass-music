package com.yinyue.music.data.metadata

import com.yinyue.music.core.util.ChineseConverter
import com.yinyue.music.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

data class MetadataCandidate(
    val source: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String,
    val year: Int,
    val genre: String,
    val trackNumber: Int,
    val discNumber: Int,
    val durationMs: Long,
    val artworkUrl: String?,
    val confidence: Int,
) {
    val confidenceLabel: String
        get() = when {
            confidence >= 92 -> "高置信"
            confidence >= 75 -> "建议确认"
            else -> "低置信"
        }
}

class MetadataMatcher {

    suspend fun search(track: Track, queryOverride: String? = null): List<MetadataCandidate> =
        withContext(Dispatchers.IO) {
            val term = queryOverride?.trim().orEmpty().ifBlank {
                listOf(track.title, track.artist)
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
            }
            if (term.isBlank()) return@withContext emptyList()

            val encoded = URLEncoder.encode(term, "UTF-8")
            var results = JSONArray()
            for (country in listOf("CN", "US", "")) {
                val countryQuery = if (country.isBlank()) "" else "&country=$country"
                val url = "https://itunes.apple.com/search" +
                    "?term=$encoded&media=music&entity=song&limit=15$countryQuery"
                val response = runCatching { request(url) }.getOrNull() ?: continue
                results = runCatching {
                    JSONObject(response).optJSONArray("results") ?: JSONArray()
                }.getOrDefault(JSONArray())
                if (results.length() > 0) break
            }

            val primary = buildList {
                for (index in 0 until results.length()) {
                    val item = results.optJSONObject(index) ?: continue
                    val candidate = item.toCandidate(track) ?: continue
                    add(candidate)
                }
            }.distinctBy { "${it.title}|${it.artist}|${it.album}" }
                .sortedByDescending { it.confidence }

            // Provider fallback: only pay the second request when the primary source found
            // nothing useful. Both sources are text-only; audio is never sent.
            if ((primary.firstOrNull()?.confidence ?: 0) >= 75) return@withContext primary
            val fallback = runCatching { searchMusicBrainz(track, term) }
                .getOrDefault(emptyList())
            (primary + fallback)
                .distinctBy { "${it.title}|${it.artist}|${it.album}" }
                .sortedByDescending { it.confidence }
        }

    private fun searchMusicBrainz(local: Track, term: String): List<MetadataCandidate> {
        val encoded = URLEncoder.encode(term, "UTF-8")
        val url = "https://musicbrainz.org/ws/2/recording" +
            "?query=$encoded&fmt=json&limit=15"
        val response = runCatching { request(url) }.getOrNull() ?: return emptyList()
        val recordings = runCatching {
            JSONObject(response).optJSONArray("recordings") ?: JSONArray()
        }.getOrDefault(JSONArray())
        return buildList {
            for (index in 0 until recordings.length()) {
                val item = recordings.optJSONObject(index) ?: continue
                val title = ChineseConverter.toSimplified(item.optString("title").trim())
                if (title.isBlank()) continue
                val artist = ChineseConverter.toSimplified(
                    item.optJSONArray("artist-credit")
                        ?.let { credits ->
                            buildList {
                                for (creditIndex in 0 until credits.length()) {
                                    val credit = credits.optJSONObject(creditIndex) ?: continue
                                    credit.optString("name")
                                        .ifBlank { credit.optJSONObject("artist")?.optString("name").orEmpty() }
                                        .takeIf(String::isNotBlank)
                                        ?.let(::add)
                                }
                            }.joinToString(" & ")
                        }
                        .orEmpty(),
                )
                val release = item.optJSONArray("releases")?.optJSONObject(0)
                val album = ChineseConverter.toSimplified(release?.optString("title").orEmpty())
                val releaseId = release?.optString("id").orEmpty()
                val year = release?.optString("date").orEmpty().take(4).toIntOrNull() ?: 0
                val duration = item.optLong("length", 0L)
                val genre = ChineseConverter.toSimplified(
                    item.optJSONArray("tags")
                        ?.optJSONObject(0)?.optString("name").orEmpty(),
                )
                val artworkUrl = releaseId.takeIf(String::isNotBlank)
                    ?.let { "https://coverartarchive.org/release/$it/front-500" }
                add(
                    MetadataCandidate(
                        source = "MusicBrainz",
                        title = title,
                        artist = artist,
                        album = album,
                        albumArtist = artist,
                        year = year,
                        genre = genre,
                        trackNumber = 0,
                        discNumber = 0,
                        durationMs = duration,
                        artworkUrl = artworkUrl,
                        confidence = confidenceFor(local, title, artist, album, duration),
                    ),
                )
            }
        }.distinctBy { "${it.title}|${it.artist}|${it.album}" }
            .sortedByDescending { it.confidence }
    }

    private fun JSONObject.toCandidate(local: Track): MetadataCandidate? {
        val trackName = ChineseConverter.toSimplified(optString("trackName").trim())
        if (trackName.isBlank()) return null
        val artistName = ChineseConverter.toSimplified(optString("artistName").trim())
        val collectionName = ChineseConverter.toSimplified(optString("collectionName").trim())
        val duration = optLong("trackTimeMillis", 0L)
        val artwork = optString("artworkUrl100")
            .replace("100x100bb", "600x600bb")
            .ifBlank { null }
        val releaseYear = optString("releaseDate").take(4).toIntOrNull() ?: 0
        val genre = ChineseConverter.toSimplified(optString("primaryGenreName"))
        val trackNumber = optInt("trackNumber")
        val discNumber = optInt("discNumber")

        return MetadataCandidate(
            source = "iTunes",
            title = trackName,
            artist = artistName,
            album = collectionName,
            albumArtist = artistName,
            year = releaseYear,
            genre = genre,
            trackNumber = trackNumber,
            discNumber = discNumber,
            durationMs = duration,
            artworkUrl = artwork,
            confidence = confidenceFor(local, trackName, artistName, collectionName, duration),
        )
    }

    private fun confidenceFor(
        local: Track,
        remoteTitle: String,
        remoteArtist: String,
        remoteAlbum: String,
        remoteDurationMs: Long,
    ): Int {
        val titleScore = similarity(local.title, remoteTitle)
        val artistScore = if (local.artist.isBlank()) null else similarity(local.artist, remoteArtist)
        val albumScore = if (local.album.isBlank()) null else similarity(local.album, remoteAlbum)
        val durationScore = if (local.durationMs > 0 && remoteDurationMs > 0) {
            durationSimilarity(local.durationMs, remoteDurationMs)
        } else {
            null
        }

        var weighted = 0.0
        var weights = 0.0
        fun add(score: Double?, weight: Double) {
            if (score != null) {
                weighted += score * weight
                weights += weight
            }
        }
        add(titleScore, 35.0)
        add(artistScore, 30.0)
        add(albumScore, 15.0)
        add(durationScore, 20.0)

        var confidence = if (weights > 0) ((weighted / weights) * 100).toInt() else 0
        if (artistScore == null && albumScore == null) confidence = (confidence * 0.72).toInt()
        if (durationScore == 0.0) confidence = (confidence * 0.75).toInt()
        return confidence.coerceIn(0, 100)
    }

    private fun durationSimilarity(localMs: Long, remoteMs: Long): Double {
        val delta = abs(localMs - remoteMs)
        return when {
            delta <= 2_000 -> 1.0
            delta <= 5_000 -> 0.8
            delta <= 10_000 -> 0.5
            delta <= 15_000 -> 0.2
            else -> 0.0
        }
    }

    private fun similarity(left: String, right: String): Double {
        val a = normalize(left)
        val b = normalize(right)
        if (a.isBlank() || b.isBlank()) return 0.0
        if (a == b) return 1.0
        if (a.contains(b) || b.contains(a)) return 0.9
        val distance = levenshtein(a, b)
        return max(0.0, 1.0 - distance.toDouble() / max(a.length, b.length))
    }

    private fun normalize(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
            .replace(Regex("[\\(（\\[【].*?[\\)）\\]】]"), " ")
            .replace(Regex("[\\p{Punct}\\s]+"), " ")
            .trim()

    private fun levenshtein(a: String, b: String): Int {
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var previous = IntArray(b.length + 1) { it }
        var current = IntArray(b.length + 1)
        for (i in 1..a.length) {
            current[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(
                    current[j - 1] + 1,
                    previous[j] + 1,
                    previous[j - 1] + cost,
                )
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[b.length]
    }

    private fun request(url: String): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "Music/0.1 (Android local music player)")
        }
        return try {
            if (connection.responseCode !in 200..299) {
                error("Metadata service returned ${connection.responseCode}")
            }
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
