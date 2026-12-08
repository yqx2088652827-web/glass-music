package com.yinyue.music.data.lyrics

import com.yinyue.music.core.util.ChineseConverter
import com.yinyue.music.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL
import kotlin.math.abs

data class LyricsResult(
    val content: String,
    val isSynced: Boolean,
    val source: String,
)

class LyricsProvider {

    suspend fun fetch(track: Track): LyricsResult? = withContext(Dispatchers.IO) {
        val query = buildString {
            append("track_name=").append(encode(track.title))
            if (track.artist.isNotBlank()) {
                append("&artist_name=").append(encode(track.artist))
            }
            if (track.album.isNotBlank()) {
                append("&album_name=").append(encode(track.album))
            }
        }
        var response = runCatching {
            request("https://lrclib.net/api/search?$query")
        }.getOrNull()
        var array = response?.let { runCatching { JSONArray(it) }.getOrNull() }
        if (array == null || array.length() == 0) {
            val fallbackTerm = URLEncoder.encode(
                listOf(track.title, track.artist).filter(String::isNotBlank).joinToString(" "),
                "UTF-8",
            )
            response = runCatching {
                request("https://lrclib.net/api/search?q=$fallbackTerm")
            }.getOrNull()
            array = response?.let { runCatching { JSONArray(it) }.getOrNull() }
        }
        if (array == null || array.length() == 0) return@withContext null
        var best: Pair<JSONObjectScore, String>? = null
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val synced = item.optString("syncedLyrics").takeIf(String::isNotBlank)
            val plain = item.optString("plainLyrics").takeIf(String::isNotBlank)
            val content = synced ?: plain ?: continue
            val remoteDuration = item.optLong("duration", 0L) * 1_000L
            val durationDelta = if (track.durationMs > 0 && remoteDuration > 0) {
                abs(track.durationMs - remoteDuration)
            } else {
                60_000L
            }
            val score = JSONObjectScore(
                hasSynced = synced != null,
                durationDelta = durationDelta,
                trackMatches = item.optString("trackName").equals(track.title, ignoreCase = true),
            )
            if (best == null || score.betterThan(best.first)) {
                best = score to content
            }
        }
        best?.let { (score, content) ->
            LyricsResult(
                content = ChineseConverter.toSimplified(content),
                isSynced = score.hasSynced,
                source = "LRCLIB",
            )
        }
    }

    private fun request(url: String): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty(
                "User-Agent",
                "Music/0.1 (Android local music player; https://github.com/local-music)",
            )
        }
        return try {
            if (connection.responseCode !in 200..299) {
                error("Lyrics service returned ${connection.responseCode}")
            }
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private data class JSONObjectScore(
        val hasSynced: Boolean,
        val durationDelta: Long,
        val trackMatches: Boolean,
    ) {
        fun betterThan(other: JSONObjectScore): Boolean {
            if (hasSynced != other.hasSynced) return hasSynced
            if (trackMatches != other.trackMatches) return trackMatches
            return durationDelta < other.durationDelta
        }
    }
}
