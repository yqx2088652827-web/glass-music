package com.yinyue.music.data.lyrics

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.util.Locale

/**
 * Reads embedded lyrics from a local audio document on demand.
 *
 * The read is capped so a malformed or unusually large file cannot exhaust memory. No bytes ever
 * leave the device and the source file is opened read-only.
 */
object EmbeddedLyricsReader {

    private const val MAX_BYTES = 16 * 1024 * 1024

    suspend fun read(
        context: Context,
        uri: Uri,
        mimeType: String,
        fileName: String,
    ): String? = withContext(Dispatchers.IO) {
        val extension = when {
            fileName.substringAfterLast('.', "").isNotBlank() ->
                fileName.substringAfterLast('.').lowercase(Locale.US)
            mimeType.contains("mpeg", ignoreCase = true) -> "mp3"
            mimeType.contains("flac", ignoreCase = true) -> "flac"
            mimeType.contains("mp4", ignoreCase = true) -> "m4a"
            mimeType.contains("ogg", ignoreCase = true) -> "ogg"
            mimeType.contains("opus", ignoreCase = true) -> "ogg"
            else -> ""
        }
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                EmbeddedLyricsParser.parse(input.readBounded(MAX_BYTES), extension)
            }
        }.getOrNull()
    }

    private fun InputStream.readBounded(maxBytes: Int): ByteArray {
        val buffer = ByteArray(64 * 1024)
        val output = java.io.ByteArrayOutputStream(minOf(maxBytes, 1024 * 1024))
        var remaining = maxBytes
        while (remaining > 0) {
            val read = read(buffer, 0, minOf(buffer.size, remaining))
            if (read <= 0) break
            output.write(buffer, 0, read)
            remaining -= read
        }
        return output.toByteArray()
    }
}
