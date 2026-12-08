package com.yinyue.music.data.artwork

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class ArtworkStore(private val context: Context) {

    private val directory: File
        get() = File(context.filesDir, "artwork").apply { mkdirs() }

    suspend fun extractFromUri(uri: Uri, key: String): String? = withContext(Dispatchers.IO) {
        cachedFile(key)?.let { return@withContext it.absolutePath }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val bitmap = context.contentResolver.loadThumbnail(uri, Size(640, 640), null)
                saveBitmap(bitmap, key)?.let { return@withContext it }
            }
        }

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val embedded = retriever.embeddedPicture
            if (embedded != null && embedded.isNotEmpty()) {
                saveBytes(embedded, key)
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun importImage(uri: Uri, key: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = context.contentResolver.openInputStream(uri)?.use(BitmapFactory::decodeStream)
                ?: return@runCatching null
            saveBitmap(bitmap, key)
        }.getOrNull()
    }

    suspend fun download(url: String, key: String): String? = withContext(Dispatchers.IO) {
        cachedFile(key)?.let { return@withContext it.absolutePath }
        if (url.isBlank()) return@withContext null

        runCatching {
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 20_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Music/0.1 (Android local music player)")
            }
            try {
                if (connection.responseCode !in 200..299) return@runCatching null
                val bitmap = connection.inputStream.use(BitmapFactory::decodeStream)
                    ?: return@runCatching null
                saveBitmap(bitmap, key)
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }

    fun clear() {
        directory.listFiles()?.forEach { it.delete() }
    }

    fun clearExcept(keepAbsolutePaths: Set<String>) {
        directory.listFiles()?.forEach { file ->
            if (file.absolutePath !in keepAbsolutePaths) file.delete()
        }
    }

    fun cacheSizeBytes(): Long =
        directory.listFiles()?.sumOf { it.length() } ?: 0L

    fun deleteForTrack(key: String) {
        cachedFile(key)?.delete()
    }

    private fun cachedFile(key: String): File? {
        val file = File(directory, "${hash(key)}.img")
        return file.takeIf { it.exists() && it.length() > 0L }
    }

    private fun saveBitmap(bitmap: Bitmap, key: String): String? = runCatching {
        val file = File(directory, "${hash(key)}.img")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        file.absolutePath
    }.getOrNull()

    private fun saveBytes(bytes: ByteArray, key: String): String? = runCatching {
        val file = File(directory, "${hash(key)}.img")
        file.writeBytes(bytes)
        file.absolutePath
    }.getOrNull()

    private fun hash(key: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray())
        return digest.joinToString("") { "%02x".format(it.toInt() and 0xff) }.take(32)
    }
}
