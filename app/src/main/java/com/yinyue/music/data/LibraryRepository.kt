package com.yinyue.music.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.yinyue.music.data.artwork.ArtworkStore
import com.yinyue.music.data.db.MusicDatabase
import com.yinyue.music.data.library.DuplicateGroup
import com.yinyue.music.data.library.DuplicateDetector
import com.yinyue.music.data.lyrics.EmbeddedLyricsReader
import com.yinyue.music.domain.model.FileState
import com.yinyue.music.domain.model.MetadataFields
import com.yinyue.music.domain.model.MetadataSource
import com.yinyue.music.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.Locale

data class SavedPlaylist(
    val id: Long,
    val name: String,
    val trackIds: List<String>,
    val coverPath: String? = null,
)

data class ScanProgress(
    val current: Int,
    val total: Int,
    val label: String,
)

data class ScanResult(
    val imported: Int,
    val skipped: Int,
    val failed: Int,
)

data class MetadataPayload(
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String,
    val trackNumber: Int,
    val discNumber: Int,
    val year: Int,
    val genre: String,
)

data class TagWriteResult(
    val success: Boolean,
    val message: String,
    val rolledBack: Boolean = false,
)

data class DuplicateMergeResult(
    val removed: Int,
    val playlistsMoved: Int,
    val failed: Int,
)

class LibraryRepository(context: Context) {

    private val appContext = context.applicationContext
    private val database = MusicDatabase(appContext)
    private val artworkStore = ArtworkStore(appContext)

    private val _tracks = MutableStateFlow<List<Track>>(emptyList())
    val tracks: StateFlow<List<Track>> = _tracks.asStateFlow()

    private val _savedPlaylists = MutableStateFlow<List<SavedPlaylist>>(emptyList())
    val savedPlaylists: StateFlow<List<SavedPlaylist>> = _savedPlaylists.asStateFlow()

    /**
     * Loads the persisted library. Safe to call repeatedly.
     */
    suspend fun load() = withContext(Dispatchers.IO) {
        reloadInternal()
    }

    suspend fun scanMediaStore(
        minDurationSeconds: Int,
        includeShortAudio: Boolean,
        onProgress: (ScanProgress) -> Unit = {},
    ): ScanResult = withContext(Dispatchers.IO) {
        val resolver = appContext.contentResolver
        val uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.GENRE,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.DATA,
        )
        val minDurationMs = if (includeShortAudio) 0L else minDurationSeconds * 1_000L
        val selection = "${MediaStore.Audio.Media.DURATION} >= ?"
        val cursor = resolver.query(
            uri,
            projection,
            selection,
            arrayOf(minDurationMs.toString()),
            "${MediaStore.Audio.Media.DATE_ADDED} DESC",
        ) ?: return@withContext ScanResult(0, 0, 0)

        var imported = 0
        var skipped = 0
        var failed = 0
        val artworkByAlbum = mutableMapOf<Long, String?>()

        cursor.use {
            val total = it.count
            var current = 0
            val existingUris = existingUris()
            while (it.moveToNext()) {
                current++
                onProgress(ScanProgress(current, total, "正在扫描设备音乐"))
                val mediaId = it.getLong(it.getColumnIndexOrThrow(MediaStore.Audio.Media._ID))
                val contentUri = ContentUris.withAppendedId(uri, mediaId)
                val displayName = it.getStringOrEmpty(MediaStore.Audio.Media.DISPLAY_NAME)
                val duration = it.getLongOrZero(MediaStore.Audio.Media.DURATION)
                if (!includeShortAudio && duration < minDurationMs) {
                    skipped++
                    continue
                }
                try {
                    val albumId = it.getLongOrZero(MediaStore.Audio.Media.ALBUM_ID)
                    val artworkPath = if (albumId != 0L) {
                        artworkByAlbum.getOrPut(albumId) {
                            runBlockingArtwork(contentUri, "album-$albumId")
                        }
                    } else {
                        null
                    }
                    val title = it.getStringOrEmpty(MediaStore.Audio.Media.TITLE)
                        .ifBlank { displayName.substringBeforeLast('.') }
                    val folder = mediaFolderInfo(
                        it.getStringOrEmpty(MediaStore.Audio.Media.DATA),
                    )
                    val inserted = insertOrRefresh(
                        uri = contentUri.toString(),
                        title = title,
                        artist = it.getStringOrEmpty(MediaStore.Audio.Media.ARTIST),
                        album = it.getStringOrEmpty(MediaStore.Audio.Media.ALBUM),
                        albumArtist = it.getStringOrEmpty(MediaStore.Audio.Media.ARTIST),
                        durationMs = duration,
                        trackNumber = normalizeTrackNumber(
                            it.getIntOrZero(MediaStore.Audio.Media.TRACK),
                        ),
                        discNumber = 0,
                        year = it.getIntOrZero(MediaStore.Audio.Media.YEAR),
                        genre = it.getStringOrEmpty(MediaStore.Audio.Media.GENRE),
                        artworkPath = artworkPath,
                        fileName = displayName,
                        mimeType = it.getStringOrEmpty(MediaStore.Audio.Media.MIME_TYPE),
                        dateAdded = it.getLongOrZero(MediaStore.Audio.Media.DATE_ADDED) * 1_000L,
                        originalSnapshot = null,
                        folderKey = folder.first,
                        folderName = folder.second,
                    )
                    if (inserted) imported++ else if (contentUri.toString() in existingUris) skipped++ else imported++
                } catch (_: Exception) {
                    failed++
                }
            }
        }

        reloadInternal()
        ScanResult(imported, skipped, failed)
    }

    suspend fun rescanSavedFolders(
        minDurationSeconds: Int,
        includeShortAudio: Boolean,
        onProgress: (ScanProgress) -> Unit = {},
    ): ScanResult = withContext(Dispatchers.IO) {
        val treeUris = mutableListOf<Uri>()
        database.readableDatabase.rawQuery(
            "SELECT uri FROM scan_sources WHERE kind = 'tree'",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                cursor.getString(0)?.let { runCatching { Uri.parse(it) }.getOrNull() }
                    ?.let(treeUris::add)
            }
        }
        if (treeUris.isEmpty()) return@withContext ScanResult(0, 0, 0)

        var imported = 0
        var skipped = 0
        var failed = 0
        treeUris.forEach { treeUri ->
            val root = runCatching { DocumentFile.fromTreeUri(appContext, treeUri) }.getOrNull()
                ?: return@forEach
            val mediaWithLyrics = linkedMapOf<Uri, Uri?>()
            collectAudioWithSidecar(root, mediaWithLyrics, depth = 0)
            if (mediaWithLyrics.isEmpty()) return@forEach
            val result = importUris(
                uris = mediaWithLyrics.keys.toList(),
                minDurationSeconds = minDurationSeconds,
                includeShortAudio = includeShortAudio,
                onProgress = onProgress,
                folderKey = treeUri.toString(),
                folderName = root.name ?: "已保存文件夹",
            )
            applySidecarLyrics(mediaWithLyrics)
            imported += result.imported
            skipped += result.skipped
            failed += result.failed
        }
        ScanResult(imported, skipped, failed)
    }

    suspend fun importUris(
        uris: List<Uri>,
        minDurationSeconds: Int,
        includeShortAudio: Boolean,
        onProgress: (ScanProgress) -> Unit = {},
        folderKey: String = "folder:imported",
        folderName: String = "导入的文件",
    ): ScanResult = withContext(Dispatchers.IO) {
        var imported = 0
        var skipped = 0
        var failed = 0
        val minDurationMs = if (includeShortAudio) 0L else minDurationSeconds * 1_000L
        val existing = existingUris()

        uris.forEachIndexed { index, uri ->
            onProgress(ScanProgress(index + 1, uris.size, "正在导入音频"))
            try {
                contentResolverTakePermission(uri)
                val metadata = readDocumentMetadata(uri) ?: run {
                    failed++
                    return@forEachIndexed
                }
                if (!includeShortAudio && metadata.durationMs in 1..<minDurationMs) {
                    skipped++
                    return@forEachIndexed
                }
                val wasInserted = insertOrRefresh(
                    uri = uri.toString(),
                    title = metadata.title,
                    artist = metadata.artist,
                    album = metadata.album,
                    albumArtist = metadata.albumArtist,
                    durationMs = metadata.durationMs,
                    trackNumber = metadata.trackNumber,
                    discNumber = metadata.discNumber,
                    year = metadata.year,
                    genre = metadata.genre,
                    artworkPath = metadata.artworkPath,
                    fileName = metadata.fileName,
                    mimeType = metadata.mimeType,
                    dateAdded = System.currentTimeMillis(),
                    originalSnapshot = null,
                    folderKey = folderKey,
                    folderName = folderName,
                )
                if (wasInserted || uri.toString() !in existing) imported++ else skipped++
            } catch (_: Exception) {
                failed++
            }
        }
        reloadInternal()
        ScanResult(imported, skipped, failed)
    }

    suspend fun importFolder(
        treeUri: Uri,
        minDurationSeconds: Int,
        includeShortAudio: Boolean,
        onProgress: (ScanProgress) -> Unit = {},
    ): ScanResult = withContext(Dispatchers.IO) {
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        val root = DocumentFile.fromTreeUri(appContext, treeUri) ?: return@withContext ScanResult(0, 0, 1)
        val mediaWithLyrics = linkedMapOf<Uri, Uri?>()
        collectAudioWithSidecar(root, mediaWithLyrics, depth = 0)
        saveScanSource(treeUri, "tree")
        val result = importUris(
            uris = mediaWithLyrics.keys.toList(),
            minDurationSeconds = minDurationSeconds,
            includeShortAudio = includeShortAudio,
            onProgress = onProgress,
            folderKey = treeUri.toString(),
            folderName = root.name ?: "已扫描文件夹",
        )
        applySidecarLyrics(mediaWithLyrics)
        result
    }

    suspend fun setFavorite(trackId: String, favorite: Boolean) = withContext(Dispatchers.IO) {
        val db = database.writableDatabase
        db.update(
            "tracks",
            ContentValues().apply { put("favorite", if (favorite) 1 else 0) },
            "id = ?",
            arrayOf(trackId),
        )
        reloadInternal()
    }

    suspend fun recordPlayed(trackId: String) = withContext(Dispatchers.IO) {
        val db = database.writableDatabase
        val now = System.currentTimeMillis()
        db.execSQL(
            "UPDATE tracks SET play_count = play_count + 1, last_played_at = ? WHERE id = ?",
            arrayOf(now.toString(), trackId),
        )
        reloadInternal()
    }

    suspend fun removeTrack(trackId: String) = withContext(Dispatchers.IO) {
        database.writableDatabase.delete("tracks", "id = ?", arrayOf(trackId))
        reloadInternal()
    }

    suspend fun setFavorites(trackIds: List<String>, favorite: Boolean) = withContext(Dispatchers.IO) {
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            trackIds.forEach { trackId ->
                db.update(
                    "tracks",
                    ContentValues().apply { put("favorite", if (favorite) 1 else 0) },
                    "id = ?",
                    arrayOf(trackId),
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        reloadInternal()
    }

    suspend fun removeTracks(trackIds: List<String>) = withContext(Dispatchers.IO) {
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            trackIds.forEach { id ->
                db.delete("tracks", "id = ?", arrayOf(id))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        reloadInternal()
    }

    suspend fun markFileState(trackId: String, state: FileState) = withContext(Dispatchers.IO) {
        database.writableDatabase.update(
            "tracks",
            ContentValues().apply { put("file_state", state.ordinal) },
            "id = ?",
            arrayOf(trackId),
        )
        reloadInternal()
    }

    suspend fun saveUserMetadata(
        trackId: String,
        payload: MetadataPayload,
        artworkPath: String? = null,
        lockFields: Boolean = true,
    ) = withContext(Dispatchers.IO) {
        val existing = findTrack(trackId) ?: return@withContext
        val values = ContentValues().apply {
            put("title", payload.title.trim())
            put("artist", payload.artist.trim())
            put("album", payload.album.trim())
            put("album_artist", payload.albumArtist.trim())
            put("track_no", payload.trackNumber)
            put("disc_no", payload.discNumber)
            put("year", payload.year)
            put("genre", payload.genre.trim())
            if (artworkPath != null) put("artwork_path", artworkPath)
            put("metadata_source", MetadataSource.User.name)
            if (lockFields) {
                val locked = existing.lockedFields + setOf(
                    "title", "artist", "album", "albumArtist", "trackNumber",
                    "discNumber", "year", "genre", "artwork",
                )
                put("locked_fields", locked.joinToString(","))
            }
        }
        database.writableDatabase.update("tracks", values, "id = ?", arrayOf(trackId))
        reloadInternal()
    }

    suspend fun applyCloudMetadata(
        trackId: String,
        payload: MetadataPayload,
        artworkPath: String? = null,
        lyrics: String? = null,
        lyricsSource: String? = null,
        fields: Set<String> = MetadataFields.All,
        source: String = "iTunes",
        batchId: String? = null,
    ): Boolean = withContext(Dispatchers.IO) {
        val existing = findTrack(trackId) ?: return@withContext false
        if (fields.isEmpty()) return@withContext false
        val snapshot = snapshotJson(existing)
        val locked = existing.lockedFields
        val values = ContentValues().apply {
            if (MetadataFields.Title in fields && MetadataFields.Title !in locked) {
                put("title", payload.title.trim())
            }
            if (MetadataFields.Artist in fields && MetadataFields.Artist !in locked) {
                put("artist", payload.artist.trim())
            }
            if (MetadataFields.Album in fields && MetadataFields.Album !in locked) {
                put("album", payload.album.trim())
            }
            if (MetadataFields.AlbumArtist in fields && MetadataFields.AlbumArtist !in locked) {
                put("album_artist", payload.albumArtist.trim())
            }
            if (MetadataFields.TrackNumber in fields && MetadataFields.TrackNumber !in locked) {
                put("track_no", payload.trackNumber)
            }
            if (MetadataFields.DiscNumber in fields && MetadataFields.DiscNumber !in locked) {
                put("disc_no", payload.discNumber)
            }
            if (MetadataFields.Year in fields && MetadataFields.Year !in locked) {
                put("year", payload.year)
            }
            if (MetadataFields.Genre in fields && MetadataFields.Genre !in locked) {
                put("genre", payload.genre.trim())
            }
            if (
                artworkPath != null &&
                MetadataFields.Artwork in fields &&
                MetadataFields.Artwork !in locked
            ) {
                put("artwork_path", artworkPath)
            }
            if (lyrics != null && MetadataFields.Lyrics in fields) {
                put("lyrics", lyrics)
                put("lyrics_source", lyricsSource ?: "cloud")
            }
            put("metadata_source", MetadataSource.Cloud.name)
            put("match_snapshot", snapshot)
        }
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            db.insert(
                "match_history",
                null,
                ContentValues().apply {
                    put("track_id", trackId.toLongOrNull() ?: 0L)
                    put("snapshot", snapshot)
                    put("source", source)
                    if (batchId != null) put("batch_id", batchId)
                    put("applied_at", System.currentTimeMillis())
                },
            )
            db.update("tracks", values, "id = ?", arrayOf(trackId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        reloadInternal()
        true
    }

    /**
     * Undoes one applied cloud match. Each application stores a snapshot in `match_history`, so
     * repeated calls walk backwards through every applied change (newest first).
     */
    suspend fun undoLastMatch(trackId: String): Boolean = withContext(Dispatchers.IO) {
        val existing = findTrack(trackId) ?: return@withContext false
        val db = database.writableDatabase
        val row = db.rawQuery(
            "SELECT id, snapshot FROM match_history WHERE track_id = ? ORDER BY id DESC LIMIT 1",
            arrayOf(trackId),
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) to cursor.getString(1) else null
        }
        if (row != null) {
            val (historyId, snapshot) = row
            val values = valuesFromSnapshot(snapshot) ?: return@withContext false
            val remainingSnapshot = db.rawQuery(
                "SELECT snapshot FROM match_history WHERE track_id = ? AND id < ? " +
                    "ORDER BY id DESC LIMIT 1",
                arrayOf(trackId, historyId.toString()),
            ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
            db.beginTransaction()
            try {
                db.delete("match_history", "id = ?", arrayOf(historyId.toString()))
                if (remainingSnapshot != null) {
                    values.put("match_snapshot", remainingSnapshot)
                } else {
                    values.putNull("match_snapshot")
                }
                db.update("tracks", values, "id = ?", arrayOf(trackId))
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            reloadInternal()
            return@withContext true
        }

        // Legacy snapshot written before match_history existed.
        val snapshot = existing.matchSnapshot ?: return@withContext false
        val values = valuesFromSnapshot(snapshot) ?: return@withContext false
        values.putNull("match_snapshot")
        db.update("tracks", values, "id = ?", arrayOf(trackId))
        reloadInternal()
        true
    }

    suspend fun undoLastBatch(batchId: String? = null): Int = withContext(Dispatchers.IO) {
        val db = database.writableDatabase
        val resolvedBatch = batchId ?: db.rawQuery(
            "SELECT batch_id FROM match_history WHERE batch_id IS NOT NULL " +
                "ORDER BY id DESC LIMIT 1",
            null,
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
            ?: return@withContext 0

        val rows = mutableListOf<Pair<Long, Pair<Long, String>>>()
        db.rawQuery(
            "SELECT id, track_id, snapshot FROM match_history WHERE batch_id = ? ORDER BY id ASC",
            arrayOf(resolvedBatch),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                rows += cursor.getLong(0) to (cursor.getLong(1) to cursor.getString(2))
            }
        }
        if (rows.isEmpty()) return@withContext 0
        // One restore per track, using the earliest snapshot in the batch so the track returns to
        // its pre-batch state.
        val firstSnapshotByTrack = linkedMapOf<Long, String>()
        rows.forEach { (_, trackSnapshot) ->
            firstSnapshotByTrack.putIfAbsent(trackSnapshot.first, trackSnapshot.second)
        }
        var restored = 0
        db.beginTransaction()
        try {
            firstSnapshotByTrack.forEach { (trackId, snapshot) ->
                valuesFromSnapshot(snapshot)?.let { values ->
                    val remainingSnapshot = db.rawQuery(
                        "SELECT snapshot FROM match_history WHERE track_id = ? " +
                            "AND (batch_id IS NULL OR batch_id != ?) ORDER BY id DESC LIMIT 1",
                        arrayOf(trackId.toString(), resolvedBatch),
                    ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                    if (remainingSnapshot != null) {
                        values.put("match_snapshot", remainingSnapshot)
                    } else {
                        values.putNull("match_snapshot")
                    }
                    db.update("tracks", values, "id = ?", arrayOf(trackId.toString()))
                    restored++
                }
            }
            db.delete("match_history", "batch_id = ?", arrayOf(resolvedBatch))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (restored > 0) reloadInternal()
        restored
    }

    suspend fun restoreOriginal(trackId: String): Boolean = withContext(Dispatchers.IO) {
        val existing = findTrack(trackId) ?: return@withContext false
        val snapshot = existing.originalSnapshot ?: return@withContext false
        val values = valuesFromSnapshot(snapshot) ?: return@withContext false
        values.put("locked_fields", "")
        values.put("metadata_source", MetadataSource.Local.name)
        values.putNull("match_snapshot")
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            db.delete("match_history", "track_id = ?", arrayOf(trackId))
            db.update("tracks", values, "id = ?", arrayOf(trackId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        reloadInternal()
        true
    }

    suspend fun importUserArtwork(trackId: String, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val existing = findTrack(trackId) ?: return@withContext false
        val path = artworkStore.importImage(uri, "user-$trackId") ?: return@withContext false
        database.writableDatabase.update(
            "tracks",
            ContentValues().apply {
                put("artwork_path", path)
                put("metadata_source", MetadataSource.User.name)
                put("locked_fields", (existing.lockedFields + "artwork").joinToString(","))
            },
            "id = ?",
            arrayOf(trackId),
        )
        reloadInternal()
        true
    }

    suspend fun saveArtwork(trackId: String, path: String?) = withContext(Dispatchers.IO) {
        database.writableDatabase.update(
            "tracks",
            ContentValues().apply {
                if (path == null) putNull("artwork_path") else put("artwork_path", path)
            },
            "id = ?",
            arrayOf(trackId),
        )
        reloadInternal()
    }

    suspend fun saveLyrics(
        trackId: String,
        lyrics: String,
        source: String,
        offsetMs: Long? = null,
    ) = withContext(Dispatchers.IO) {
        database.writableDatabase.update(
            "tracks",
            ContentValues().apply {
                put("lyrics", lyrics)
                put("lyrics_source", source)
                if (offsetMs != null) put("lyrics_offset_ms", offsetMs)
            },
            "id = ?",
            arrayOf(trackId),
        )
        reloadInternal()
    }

    suspend fun saveLyricsOffset(trackId: String, offsetMs: Long) = withContext(Dispatchers.IO) {
        database.writableDatabase.update(
            "tracks",
            ContentValues().apply { put("lyrics_offset_ms", offsetMs) },
            "id = ?",
            arrayOf(trackId),
        )
        reloadInternal()
    }

    suspend fun readEmbeddedLyrics(track: Track): String? = withContext(Dispatchers.IO) {
        EmbeddedLyricsReader.read(
            context = appContext,
            uri = Uri.parse(track.uri),
            mimeType = track.mimeType,
            fileName = track.fileName,
        )
    }

    fun canWriteTags(track: Track): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            track.uri.startsWith("content://media/")

    /**
     * Writes confirmed text tags back into a MediaStore-managed audio file. The caller must have
     * obtained the per-operation write grant (MediaStore.createWriteRequest). The previous values
     * are snapshotted first; a failed verification rolls the file back to that snapshot.
     */
    suspend fun writeMediaStoreTags(trackId: String, fields: Set<String>): TagWriteResult =
        withContext(Dispatchers.IO) {
            val track = findTrack(trackId)
                ?: return@withContext TagWriteResult(false, "找不到歌曲记录")
            if (!canWriteTags(track)) {
                return@withContext TagWriteResult(
                    false,
                    "当前文件不是可通过系统媒体库写入的格式；应用内信息已保留",
                )
            }
            val uri = Uri.parse(track.uri)
            val supported = fields.intersect(TAG_WRITE_FIELDS)
            if (supported.isEmpty()) {
                return@withContext TagWriteResult(false, "没有选择要写入的标签")
            }
            val resolver = appContext.contentResolver
            val before = readMediaStoreTags(uri)
                ?: return@withContext TagWriteResult(false, "无法读取文件当前标签")
            val beforeJson = JSONObject(before).toString()
            val values = ContentValues().apply {
                if (MetadataFields.Title in supported) put(MediaStore.Audio.Media.TITLE, track.title)
                if (MetadataFields.Artist in supported) put(MediaStore.Audio.Media.ARTIST, track.artist)
                if (MetadataFields.Album in supported) put(MediaStore.Audio.Media.ALBUM, track.album)
                if (MetadataFields.Genre in supported) put(MediaStore.Audio.Media.GENRE, track.genre)
                if (MetadataFields.Year in supported) put(MediaStore.Audio.Media.YEAR, track.year)
                if (MetadataFields.TrackNumber in supported) {
                    put(MediaStore.Audio.Media.TRACK, track.trackNumber)
                }
            }
            if (values.size() == 0) {
                return@withContext TagWriteResult(false, "没有可写入的标签字段")
            }
            val db = database.writableDatabase
            val historyId = db.insert(
                "tag_write_history",
                null,
                ContentValues().apply {
                    put("track_id", trackId.toLongOrNull() ?: 0L)
                    put("before_json", beforeJson)
                    put("fields", supported.joinToString(","))
                    put("written_at", System.currentTimeMillis())
                    put("status", "pending")
                },
            )

            fun mark(status: String) {
                runCatching {
                    val after = readMediaStoreTags(uri)
                    db.update(
                        "tag_write_history",
                        ContentValues().apply {
                            put("status", status)
                            if (after != null) put("after_json", JSONObject(after).toString())
                        },
                        "id = ?",
                        arrayOf(historyId.toString()),
                    )
                }
            }

            try {
                val rows = resolver.update(uri, values, null, null)
                if (rows <= 0) error("系统没有更新文件")
                val after = readMediaStoreTags(uri)
                val mismatch = TAG_WRITE_FIELDS.filter { it in supported }.any { field ->
                    !tagValueMatches(field, expectedTagValue(track, field), after?.get(field))
                }
                if (mismatch || after == null) {
                    rollbackTags(uri, before)
                    mark("rolled_back")
                    return@withContext TagWriteResult(
                        success = false,
                        message = "写入后的标签校验失败，已回滚到原标签",
                        rolledBack = true,
                    )
                }
                mark("verified")
                TagWriteResult(true, "已写入 ${supported.size} 个标签并完成校验")
            } catch (error: SecurityException) {
                runCatching { rollbackTags(uri, before) }
                mark("failed")
                TagWriteResult(
                    false,
                    "系统未授予写入权限，文件未被修改",
                    rolledBack = true,
                )
            } catch (error: Exception) {
                runCatching { rollbackTags(uri, before) }
                mark("rolled_back")
                TagWriteResult(
                    false,
                    "写入失败，已尝试回滚：${error.message ?: "未知错误"}",
                    rolledBack = true,
                )
            }
        }

    suspend fun undoLastTagWrite(trackId: String): Boolean = withContext(Dispatchers.IO) {
        val row = database.readableDatabase.rawQuery(
            "SELECT id, before_json FROM tag_write_history WHERE track_id = ? " +
                "AND status = 'verified' ORDER BY id DESC LIMIT 1",
            arrayOf(trackId),
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) to cursor.getString(1) else null
        } ?: return@withContext false
        val track = findTrack(trackId) ?: return@withContext false
        val uri = Uri.parse(track.uri)
        val before = parseTagMap(row.second) ?: return@withContext false
        val restored = runCatching { rollbackTags(uri, before) }.isSuccess
        if (restored) {
            database.writableDatabase.update(
                "tag_write_history",
                ContentValues().apply { put("status", "undone") },
                "id = ?",
                arrayOf(row.first.toString()),
            )
            reloadInternal()
        }
        restored
    }

    suspend fun findDuplicateGroups(): List<DuplicateGroup> = withContext(Dispatchers.IO) {
        DuplicateDetector.findDuplicates(queryAllTracks())
    }

    suspend fun mergeDuplicates(
        primaryId: String,
        duplicateIds: List<String>,
    ): DuplicateMergeResult = withContext(Dispatchers.IO) {
        val primary = findTrack(primaryId)
            ?: return@withContext DuplicateMergeResult(0, 0, duplicateIds.size)
        val db = database.writableDatabase
        var removed = 0
        var playlistsMoved = 0
        var failed = 0
        db.beginTransaction()
        try {
            val merged = primary.copy()
            val duplicates = duplicateIds
                .filter { it != primaryId }
                .mapNotNull(::findTrack)
            var title = merged.title
            var artist = merged.artist
            var album = merged.album
            var albumArtist = merged.albumArtist
            var genre = merged.genre
            var year = merged.year
            var trackNumber = merged.trackNumber
            var discNumber = merged.discNumber
            var artwork = merged.artworkPath
            var lyrics = merged.lyrics
            var lyricsSource = merged.lyricsSource
            var favorite = merged.favorite
            var playCount = merged.playCount
            var lastPlayed = merged.lastPlayedAt
            var dateAdded = merged.dateAdded.takeIf { it > 0 } ?: Long.MAX_VALUE
            var originalSnapshot = merged.originalSnapshot
            var matchSnapshot = merged.matchSnapshot
            var metadataSource = merged.metadataSource
            val locked = merged.lockedFields.toMutableSet()
            duplicates.forEach { duplicate ->
                if (title.isBlank()) title = duplicate.title
                if (artist.isBlank()) artist = duplicate.artist
                if (album.isBlank()) album = duplicate.album
                if (albumArtist.isBlank()) albumArtist = duplicate.albumArtist
                if (genre.isBlank()) genre = duplicate.genre
                if (year <= 0) year = duplicate.year
                if (trackNumber <= 0) trackNumber = duplicate.trackNumber
                if (discNumber <= 0) discNumber = duplicate.discNumber
                if (artwork == null) artwork = duplicate.artworkPath
                if (lyrics.isNullOrBlank()) {
                    lyrics = duplicate.lyrics
                    lyricsSource = duplicate.lyricsSource
                }
                favorite = favorite || duplicate.favorite
                playCount += duplicate.playCount
                lastPlayed = maxOf(lastPlayed, duplicate.lastPlayedAt)
                if (duplicate.dateAdded > 0) dateAdded = minOf(dateAdded, duplicate.dateAdded)
                if (originalSnapshot == null) originalSnapshot = duplicate.originalSnapshot
                if (matchSnapshot == null) matchSnapshot = duplicate.matchSnapshot
                if (duplicate.metadataSource == MetadataSource.User) {
                    metadataSource = MetadataSource.User
                }
                locked += duplicate.lockedFields
            }
            val update = ContentValues().apply {
                put("title", title)
                put("artist", artist)
                put("album", album)
                put("album_artist", albumArtist)
                put("genre", genre)
                put("year", year)
                put("track_no", trackNumber)
                put("disc_no", discNumber)
                if (artwork == null) putNull("artwork_path") else put("artwork_path", artwork)
                if (lyrics.isNullOrBlank()) putNull("lyrics") else put("lyrics", lyrics)
                put("lyrics_source", lyricsSource)
                put("favorite", if (favorite) 1 else 0)
                put("play_count", playCount)
                put("last_played_at", lastPlayed)
                put("date_added", if (dateAdded == Long.MAX_VALUE) 0L else dateAdded)
                put("locked_fields", locked.joinToString(","))
                put("metadata_source", metadataSource.name)
                put("original_snapshot", originalSnapshot)
                put("match_snapshot", matchSnapshot)
            }
            db.update("tracks", update, "id = ?", arrayOf(primaryId))
            duplicates.forEach { duplicate ->
                val moved = db.rawQuery(
                    "SELECT COUNT(*) FROM playlist_tracks WHERE track_id = ?",
                    arrayOf(duplicate.id),
                ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 }
                db.execSQL(
                    "INSERT OR IGNORE INTO playlist_tracks (playlist_id, track_id, position) " +
                        "SELECT playlist_id, ?, position FROM playlist_tracks WHERE track_id = ?",
                    arrayOf(primaryId, duplicate.id),
                )
                db.execSQL(
                    "DELETE FROM playlist_tracks WHERE track_id = ?",
                    arrayOf(duplicate.id),
                )
                playlistsMoved += moved
                try {
                    db.delete("tracks", "id = ?", arrayOf(duplicate.id))
                    removed++
                } catch (_: Exception) {
                    failed++
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        reloadInternal()
        DuplicateMergeResult(removed, playlistsMoved, failed)
    }

    suspend fun createPlaylist(name: String): Long? = withContext(Dispatchers.IO) {
        val clean = name.trim()
        if (clean.isBlank()) return@withContext null
        val id = database.writableDatabase.insert(
            "playlists",
            null,
            ContentValues().apply {
                put("name", clean)
                put("created_at", System.currentTimeMillis())
            },
        )
        reloadInternal()
        id.takeIf { it != -1L }
    }

    suspend fun setPlaylistCoverFromUri(playlistId: Long, uri: Uri): Boolean =
        withContext(Dispatchers.IO) {
            val path = artworkStore.importImage(uri, "playlist-$playlistId")
                ?: return@withContext false
            database.writableDatabase.update(
                "playlists",
                ContentValues().apply { put("cover_path", path) },
                "id = ?",
                arrayOf(playlistId.toString()),
            )
            reloadInternal()
            true
        }

    suspend fun renamePlaylist(playlistId: Long, name: String) = withContext(Dispatchers.IO) {
        if (name.isBlank()) return@withContext
        database.writableDatabase.update(
            "playlists",
            ContentValues().apply { put("name", name.trim()) },
            "id = ?",
            arrayOf(playlistId.toString()),
        )
        reloadInternal()
    }

    suspend fun deletePlaylist(playlistId: Long) = withContext(Dispatchers.IO) {
        database.writableDatabase.delete("playlists", "id = ?", arrayOf(playlistId.toString()))
        reloadInternal()
    }

    suspend fun addToPlaylist(playlistId: Long, trackId: String) =
        addTracksToPlaylist(playlistId, listOf(trackId))

    suspend fun addTracksToPlaylist(
        playlistId: Long,
        trackIds: List<String>,
    ) = withContext(Dispatchers.IO) {
        val db = database.writableDatabase
        var nextPosition = db.rawQuery(
            "SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_tracks WHERE playlist_id = ?",
            arrayOf(playlistId.toString()),
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
        db.beginTransaction()
        try {
            trackIds.forEach { trackId ->
                val numericId = trackId.toLongOrNull() ?: return@forEach
                db.insertWithOnConflict(
                    "playlist_tracks",
                    null,
                    ContentValues().apply {
                        put("playlist_id", playlistId)
                        put("track_id", numericId)
                        put("position", nextPosition)
                    },
                    android.database.sqlite.SQLiteDatabase.CONFLICT_IGNORE,
                )
                nextPosition++
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        reloadInternal()
    }

    suspend fun removeFromPlaylist(playlistId: Long, trackId: String) = withContext(Dispatchers.IO) {
        database.writableDatabase.delete(
            "playlist_tracks",
            "playlist_id = ? AND track_id = ?",
            arrayOf(playlistId.toString(), trackId),
        )
        reloadInternal()
    }

    suspend fun movePlaylistTrack(
        playlistId: Long,
        trackId: String,
        direction: Int,
    ) = withContext(Dispatchers.IO) {
        val db = database.writableDatabase
        val ids = mutableListOf<String>()
        db.rawQuery(
            "SELECT track_id FROM playlist_tracks WHERE playlist_id = ? ORDER BY position ASC",
            arrayOf(playlistId.toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) ids += cursor.getLong(0).toString()
        }
        val index = ids.indexOf(trackId)
        val target = (index + direction).coerceAtLeast(0).coerceAtMost(ids.lastIndex)
        if (index < 0 || index == target) return@withContext
        val moved = ids.removeAt(index)
        ids.add(target, moved)
        db.beginTransaction()
        try {
            ids.forEachIndexed { position, id ->
                db.update(
                    "playlist_tracks",
                    ContentValues().apply { put("position", position) },
                    "playlist_id = ? AND track_id = ?",
                    arrayOf(playlistId.toString(), id),
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        reloadInternal()
    }

    suspend fun clearArtworkCache() = withContext(Dispatchers.IO) {
        val keepPaths = mutableSetOf<String>()
        val clearIds = mutableListOf<String>()
        database.readableDatabase.rawQuery(
            "SELECT id, artwork_path, locked_fields FROM tracks",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0).toString()
                val artworkPath = cursor.getString(1)
                val locked = cursor.getString(2).orEmpty()
                    .split(',')
                    .filter(String::isNotBlank)
                    .toSet()
                if ("artwork" in locked && artworkPath != null) {
                    keepPaths += artworkPath
                } else {
                    clearIds += id
                }
            }
        }
        database.readableDatabase.rawQuery(
            "SELECT cover_path FROM playlists WHERE cover_path IS NOT NULL",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                cursor.getString(0)?.let(keepPaths::add)
            }
        }
        artworkStore.clearExcept(keepPaths)
        database.writableDatabase.beginTransaction()
        try {
            clearIds.forEach { id ->
                database.writableDatabase.update(
                    "tracks",
                    ContentValues().apply { putNull("artwork_path") },
                    "id = ?",
                    arrayOf(id),
                )
            }
            database.writableDatabase.setTransactionSuccessful()
        } finally {
            database.writableDatabase.endTransaction()
        }
        reloadInternal()
    }

    suspend fun findTrackById(trackId: String): Track? = withContext(Dispatchers.IO) {
        findTrack(trackId)
    }

    /**
     * Reconciles the persisted file_state with what the device currently exposes.
     * Returns the number of tracks whose availability changed.
     */
    suspend fun reconcileFileAvailability(): Int = withContext(Dispatchers.IO) {
        if (appContext.checkSelfPermission(android.Manifest.permission.READ_MEDIA_AUDIO) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED &&
            appContext.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            return@withContext 0
        }

        val mediaUris = runCatching { queryAvailableMediaUris() }.getOrNull()
        val db = database.writableDatabase
        var changed = 0
        db.beginTransaction()
        try {
            db.rawQuery("SELECT id, uri, file_state FROM tracks", null).use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(0).toString()
                    val uri = Uri.parse(cursor.getString(1))
                    val currentState = if (cursor.getInt(2) == FileState.Missing.ordinal) {
                        FileState.Missing
                    } else {
                        FileState.Available
                    }
                    val available = when {
                        uri.toString().startsWith("content://media/") -> {
                            mediaUris?.contains(uri.toString()) ?: (currentState == FileState.Available)
                        }
                        uri.scheme == "file" -> File(uri.path.orEmpty()).exists()
                        else -> runCatching {
                            DocumentFile.fromSingleUri(appContext, uri)?.exists() == true
                        }.getOrDefault(currentState == FileState.Available)
                    }
                    val newState = if (available) FileState.Available else FileState.Missing
                    if (newState != currentState) {
                        db.update(
                            "tracks",
                            ContentValues().apply { put("file_state", newState.ordinal) },
                            "id = ?",
                            arrayOf(id),
                        )
                        changed++
                    }
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (changed > 0) reloadInternal()
        changed
    }

    private fun queryAvailableMediaUris(): Set<String> {
        val result = mutableSetOf<String>()
        val uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        appContext.contentResolver.query(
            uri,
            arrayOf(MediaStore.Audio.Media._ID),
            null,
            null,
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                result += ContentUris.withAppendedId(uri, cursor.getLong(0)).toString()
            }
        }
        return result
    }

    suspend fun readEmbeddedArtwork(uri: Uri, key: String): String? =
        artworkStore.extractFromUri(uri, key)

    suspend fun downloadArtwork(url: String, key: String): String? =
        artworkStore.download(url, key)

    private fun reloadInternal() {
        val allTracks = queryAllTracks()
        _tracks.value = allTracks
        _savedPlaylists.value = querySavedPlaylists()
    }

    private fun queryAllTracks(): List<Track> {
        val db = database.readableDatabase
        val result = mutableListOf<Track>()
        db.rawQuery(
            "$TRACK_SELECT ORDER BY t.date_added DESC, t.title COLLATE NOCASE ASC",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += cursor.toTrack()
            }
        }
        return result
    }

    private fun querySavedPlaylists(): List<SavedPlaylist> {
        val db = database.readableDatabase
        val playlists = mutableListOf<Triple<Long, String, String?>>()
        db.rawQuery(
            "SELECT id, name, cover_path FROM playlists ORDER BY created_at ASC",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                playlists += Triple(cursor.getLong(0), cursor.getString(1), cursor.getString(2))
            }
        }
        return playlists.map { (id, name, coverPath) ->
            val trackIds = mutableListOf<String>()
            db.rawQuery(
                "SELECT track_id FROM playlist_tracks WHERE playlist_id = ? ORDER BY position ASC",
                arrayOf(id.toString()),
            ).use { cursor ->
                while (cursor.moveToNext()) trackIds += cursor.getLong(0).toString()
            }
            SavedPlaylist(id, name, trackIds, coverPath)
        }
    }

    suspend fun backfillFolderMetadataIfNeeded() = withContext(Dispatchers.IO) {
        val rows = mutableListOf<Triple<String, String, String>>()
        database.readableDatabase.rawQuery(
            "SELECT id, uri FROM tracks WHERE folder_key = '' OR folder_name = ''",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                rows += Triple(cursor.getLong(0).toString(), cursor.getString(1), "")
            }
        }
        if (rows.isEmpty()) return@withContext

        val mediaFolders = runCatching { queryMediaFolderMap() }.getOrNull()
        val db = database.writableDatabase
        var changed = false
        db.beginTransaction()
        try {
            rows.forEach { (id, uriString, _) ->
                val uri = Uri.parse(uriString)
                val info = when {
                    uriString.startsWith("content://media/") && mediaFolders != null -> {
                        val mediaId = runCatching { ContentUris.parseId(uri) }.getOrNull()
                        val data = mediaId?.let(mediaFolders::get)
                        mediaFolderInfo(data.orEmpty())
                    }

                    uri.scheme == "file" -> mediaFolderInfo(uri.path.orEmpty())

                    else -> {
                        val document = runCatching {
                            DocumentFile.fromSingleUri(appContext, uri)
                        }.getOrNull()
                        val parent = runCatching { document?.parentFile }.getOrNull()
                        if (parent != null) {
                            parent.uri.toString() to (parent.name ?: "导入的文件")
                        } else {
                            "folder:imported" to "导入的文件"
                        }
                    }
                }
                if (info.first.isNotBlank() && info.second.isNotBlank()) {
                    db.update(
                        "tracks",
                        ContentValues().apply {
                            put("folder_key", info.first)
                            put("folder_name", info.second)
                        },
                        "id = ?",
                        arrayOf(id),
                    )
                    changed = true
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (changed) reloadInternal()
    }

    private fun queryMediaFolderMap(): Map<Long, String> {
        val result = mutableMapOf<Long, String>()
        appContext.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DATA),
            null,
            null,
            null,
        )?.use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val dataIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            while (cursor.moveToNext()) {
                if (!cursor.isNull(dataIndex)) {
                    result[cursor.getLong(idIndex)] = cursor.getString(dataIndex).orEmpty()
                }
            }
        }
        return result
    }

    private fun mediaFolderInfo(dataPath: String): Pair<String, String> {
        val parent = dataPath.takeIf(String::isNotBlank)
            ?.let { File(it).parentFile?.absolutePath }
            .orEmpty()
        if (parent.isBlank()) return Track.UNKNOWN_FOLDER_KEY to "其他音频"
        val display = parent
            .substringAfter("/0/", parent)
            .ifBlank { parent }
        return parent to display
    }

    private fun findTrack(trackId: String): Track? {
        database.readableDatabase.rawQuery(
            "$TRACK_SELECT WHERE t.id = ?",
            arrayOf(trackId),
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.toTrack() else null
        }
    }

    private fun existingUris(): Set<String> {
        val result = mutableSetOf<String>()
        database.readableDatabase.rawQuery("SELECT uri FROM tracks", null).use { cursor ->
            while (cursor.moveToNext()) result += cursor.getString(0)
        }
        return result
    }

    private fun insertOrRefresh(
        uri: String,
        title: String,
        artist: String,
        album: String,
        albumArtist: String,
        durationMs: Long,
        trackNumber: Int,
        discNumber: Int,
        year: Int,
        genre: String,
        artworkPath: String?,
        fileName: String,
        mimeType: String,
        dateAdded: Long,
        originalSnapshot: String?,
        folderKey: String = "",
        folderName: String = "",
    ): Boolean {
        val db = database.writableDatabase
        val cleanTitle = title.trim().ifBlank { fileName.substringBeforeLast('.') }
        val now = System.currentTimeMillis()
        val initialSnapshot = originalSnapshot ?: snapshotJson(
            Track(
                id = "0",
                uri = uri,
                title = cleanTitle,
                artist = artist,
                album = album,
                albumArtist = albumArtist,
                durationMs = durationMs,
                trackNumber = trackNumber,
                discNumber = discNumber,
                year = year,
                genre = genre,
                artworkPath = artworkPath,
                lyrics = null,
                lyricsSource = null,
            ),
        )
        val values = ContentValues().apply {
            put("uri", uri)
            put("title", cleanTitle)
            put("artist", artist)
            put("album", album)
            put("album_artist", albumArtist)
            put("duration_ms", durationMs)
            put("track_no", trackNumber)
            put("disc_no", discNumber)
            put("year", year)
            put("genre", genre)
            put("artwork_path", artworkPath)
            put("file_name", fileName)
            put("mime_type", mimeType)
            put("folder_key", folderKey)
            put("folder_name", folderName)
            put("date_added", if (dateAdded > 0) dateAdded else now)
            put("file_state", FileState.Available.ordinal)
            put("metadata_source", MetadataSource.Local.name)
            put("original_snapshot", initialSnapshot)
        }
        val id = db.insertWithOnConflict("tracks", null, values, android.database.sqlite.SQLiteDatabase.CONFLICT_IGNORE)
        if (id != -1L) return true

        val refresh = ContentValues().apply {
            put("duration_ms", durationMs)
            put("file_name", fileName)
            put("mime_type", mimeType)
            put("file_state", FileState.Available.ordinal)
            if (artworkPath != null) put("artwork_path", artworkPath)
            if (folderKey.isNotBlank()) put("folder_key", folderKey)
            if (folderName.isNotBlank()) put("folder_name", folderName)
        }
        db.update("tracks", refresh, "uri = ?", arrayOf(uri))
        return false
    }

    private fun runBlockingArtwork(uri: Uri, key: String): String? {
        // Artwork extraction is intentionally best-effort; UI falls back to generated covers.
        return kotlinx.coroutines.runBlocking {
            artworkStore.extractFromUri(uri, key)
        }
    }

    private fun readDocumentMetadata(uri: Uri): ImportedMetadata? {
        val resolver = appContext.contentResolver
        var displayName = ""
        var mimeType = ""
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use {
            if (it.moveToFirst()) {
                displayName = it.getStringOrEmpty(OpenableColumns.DISPLAY_NAME)
                mimeType = resolver.getType(uri).orEmpty()
            }
        }
        if (mimeType.isBlank()) mimeType = resolver.getType(uri).orEmpty()

        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(appContext, uri)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                .orEmpty()
                .ifBlank { displayName.substringBeforeLast('.') }
                .ifBlank { "未命名音频" }
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty()
            val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty()
            val albumArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                .orEmpty()
                .ifBlank { artist }
            val year = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)
                ?.take(4)?.toIntOrNull() ?: 0
            val genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE).orEmpty()
            val trackNumber = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
                ?.substringBefore('/')?.toIntOrNull() ?: 0
            val discNumber = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)
                ?.substringBefore('/')?.toIntOrNull() ?: 0

            val artworkPath = runBlockingArtwork(uri, "uri-${uri.hashCode()}")
            ImportedMetadata(
                title = title,
                artist = artist,
                album = album,
                albumArtist = albumArtist,
                durationMs = duration,
                trackNumber = trackNumber,
                discNumber = discNumber,
                year = year,
                genre = genre,
                artworkPath = artworkPath,
                fileName = displayName,
                mimeType = mimeType,
            )
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun collectAudioWithSidecar(
        directory: DocumentFile,
        result: LinkedHashMap<Uri, Uri?>,
        depth: Int,
    ) {
        if (depth > 8) return
        val children = directory.listFiles()
        val lyricsByName = children.filter { child ->
            child.isFile && child.name.orEmpty().lowercase(Locale.US).endsWith(".lrc")
        }.associateBy { fileBaseName(it.name) }

        children.forEach { child ->
            when {
                child.isDirectory -> collectAudioWithSidecar(child, result, depth + 1)
                child.isFile && isAudioFile(child) -> {
                    result[child.uri] = lyricsByName[fileBaseName(child.name)]?.uri
                }
            }
        }
    }

    private fun applySidecarLyrics(mediaWithLyrics: Map<Uri, Uri?>) {
        val db = database.writableDatabase
        var changed = false
        mediaWithLyrics.forEach { (audioUri, lyricsUri) ->
            if (lyricsUri == null) return@forEach
            val lyrics = runCatching {
                appContext.contentResolver.openInputStream(lyricsUri)?.bufferedReader()?.use {
                    it.readText().take(2_000_000)
                }
            }.getOrNull()?.takeIf(String::isNotBlank) ?: return@forEach
            val trackId = db.rawQuery(
                "SELECT id FROM tracks WHERE uri = ? LIMIT 1",
                arrayOf(audioUri.toString()),
            ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }
                ?: return@forEach
            val updated = db.update(
                "tracks",
                ContentValues().apply {
                    put("lyrics", lyrics)
                    put("lyrics_source", "本地 LRC")
                },
                "id = ? AND (lyrics IS NULL OR lyrics = '' OR lyrics_source = '内嵌歌词')",
                arrayOf(trackId.toString()),
            )
            if (updated > 0) changed = true
        }
        if (changed) reloadInternal()
    }

    private fun fileBaseName(name: String?): String =
        name.orEmpty().substringBeforeLast('.', name.orEmpty()).lowercase(Locale.US)

    private fun isAudioFile(file: DocumentFile): Boolean {
        val name = file.name.orEmpty().lowercase(Locale.US)
        return file.type?.startsWith("audio/") == true ||
            SUPPORTED_EXTENSIONS.any(name::endsWith)
    }

    private fun contentResolverTakePermission(uri: Uri) {
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }

    private fun saveScanSource(uri: Uri, kind: String) {
        database.writableDatabase.insertWithOnConflict(
            "scan_sources",
            null,
            ContentValues().apply {
                put("uri", uri.toString())
                put("kind", kind)
                put("added_at", System.currentTimeMillis())
            },
            android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    private fun readMediaStoreTags(uri: Uri): Map<String, String>? {
        val projection = arrayOf(
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.GENRE,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.TRACK,
        )
        return runCatching {
            val cursor = appContext.contentResolver.query(uri, projection, null, null, null)
                ?: return@runCatching null
            cursor.use {
                if (!it.moveToFirst()) return@use emptyMap<String, String>()
                val result = mutableMapOf<String, String>()
                projection.forEach { column ->
                    val index = it.getColumnIndex(column)
                    if (index >= 0) {
                        result[column] = if (it.isNull(index)) "" else it.getString(index).orEmpty()
                    }
                }
                result
            }
        }.getOrNull()
    }

    private fun rollbackTags(uri: Uri, before: Map<String, String>) {
        val values = ContentValues().apply {
            TAG_WRITE_FIELDS.forEach { field ->
                val column = tagColumn(field)
                if (before.containsKey(column)) put(column, before[column])
            }
        }
        if (values.size() > 0) {
            appContext.contentResolver.update(uri, values, null, null)
        }
    }

    private fun expectedTagValue(track: Track, field: String): String = when (field) {
        MetadataFields.Title -> track.title
        MetadataFields.Artist -> track.artist
        MetadataFields.Album -> track.album
        MetadataFields.Genre -> track.genre
        MetadataFields.Year -> track.year.toString()
        MetadataFields.TrackNumber -> track.trackNumber.toString()
        else -> ""
    }

    private fun tagColumn(field: String): String = when (field) {
        MetadataFields.Title -> MediaStore.Audio.Media.TITLE
        MetadataFields.Artist -> MediaStore.Audio.Media.ARTIST
        MetadataFields.Album -> MediaStore.Audio.Media.ALBUM
        MetadataFields.Genre -> MediaStore.Audio.Media.GENRE
        MetadataFields.Year -> MediaStore.Audio.Media.YEAR
        MetadataFields.TrackNumber -> MediaStore.Audio.Media.TRACK
        else -> field
    }

    private fun tagValueMatches(field: String, expected: String, actual: String?): Boolean {
        val remote = actual?.trim().orEmpty()
        return when (field) {
            MetadataFields.Year -> remote.substringBefore('/').toIntOrNull() == expected.toIntOrNull()
            MetadataFields.TrackNumber ->
                (remote.substringBefore('/').toIntOrNull() ?: 0) == (expected.toIntOrNull() ?: 0)
            else -> remote == expected.trim()
        }
    }

    private fun parseTagMap(json: String): Map<String, String>? = runCatching {
        val objectValue = JSONObject(json)
        buildMap {
            objectValue.keys().forEach { key -> put(key, objectValue.optString(key)) }
        }
    }.getOrNull()

    private fun snapshotJson(track: Track): String = JSONObject().apply {
        put("title", track.title)
        put("artist", track.artist)
        put("album", track.album)
        put("albumArtist", track.albumArtist)
        put("trackNumber", track.trackNumber)
        put("discNumber", track.discNumber)
        put("year", track.year)
        put("genre", track.genre)
        put("artworkPath", track.artworkPath)
        put("lyrics", track.lyrics)
        put("lyricsSource", track.lyricsSource)
        put("lyricsOffsetMs", track.lyricsOffsetMs)
        put("metadataSource", track.metadataSource.name)
    }.toString()

    private fun valuesFromSnapshot(snapshot: String): ContentValues? {
        return runCatching {
            val json = JSONObject(snapshot)
            ContentValues().apply {
                put("title", json.optString("title"))
                put("artist", json.optString("artist"))
                put("album", json.optString("album"))
                put("album_artist", json.optString("albumArtist"))
                put("track_no", json.optInt("trackNumber"))
                put("disc_no", json.optInt("discNumber"))
                put("year", json.optInt("year"))
                put("genre", json.optString("genre"))
                val artwork = json.optString("artworkPath")
                if (artwork.isBlank()) putNull("artwork_path") else put("artwork_path", artwork)
                val lyrics = json.optString("lyrics")
                if (lyrics.isBlank()) putNull("lyrics") else put("lyrics", lyrics)
                put("lyrics_source", json.optString("lyricsSource"))
                put("lyrics_offset_ms", json.optLong("lyricsOffsetMs"))
                val metadataSource = json.optString("metadataSource")
                if (metadataSource.isNotBlank()) put("metadata_source", metadataSource)
            }
        }.getOrNull()
    }

    private fun normalizeTrackNumber(raw: Int): Int = if (raw <= 0) 0 else raw % 1000

    private fun android.database.Cursor.toTrack(): Track {
        val source = getString(getColumnIndexOrThrow("metadata_source"))
        return Track(
            id = getLong(getColumnIndexOrThrow("id")).toString(),
            uri = getString(getColumnIndexOrThrow("uri")),
            title = getString(getColumnIndexOrThrow("title")),
            artist = getString(getColumnIndexOrThrow("artist")),
            album = getString(getColumnIndexOrThrow("album")),
            albumArtist = getString(getColumnIndexOrThrow("album_artist")),
            durationMs = getLong(getColumnIndexOrThrow("duration_ms")),
            trackNumber = getInt(getColumnIndexOrThrow("track_no")),
            discNumber = getInt(getColumnIndexOrThrow("disc_no")),
            year = getInt(getColumnIndexOrThrow("year")),
            genre = getString(getColumnIndexOrThrow("genre")),
            artworkPath = getStringOrNull(getColumnIndexOrThrow("artwork_path")),
            fileName = getString(getColumnIndexOrThrow("file_name")),
            mimeType = getString(getColumnIndexOrThrow("mime_type")),
            folderKey = getStringOrEmpty("folder_key"),
            folderName = getStringOrEmpty("folder_name"),
            favorite = getInt(getColumnIndexOrThrow("favorite")) == 1,
            dateAdded = getLong(getColumnIndexOrThrow("date_added")),
            lastPlayedAt = getLong(getColumnIndexOrThrow("last_played_at")),
            playCount = getInt(getColumnIndexOrThrow("play_count")),
            fileState = if (getInt(getColumnIndexOrThrow("file_state")) == FileState.Missing.ordinal) {
                FileState.Missing
            } else {
                FileState.Available
            },
            lyrics = getStringOrNull(getColumnIndexOrThrow("lyrics")),
            lyricsSource = getStringOrNull(getColumnIndexOrThrow("lyrics_source")),
            lyricsOffsetMs = getLong(getColumnIndexOrThrow("lyrics_offset_ms")),
            lockedFields = getString(getColumnIndexOrThrow("locked_fields"))
                .split(',')
                .filter(String::isNotBlank)
                .toSet(),
            metadataSource = runCatching { MetadataSource.valueOf(source) }
                .getOrDefault(MetadataSource.Local),
            originalSnapshot = getStringOrNull(getColumnIndexOrThrow("original_snapshot")),
            matchSnapshot = getStringOrNull(getColumnIndexOrThrow("match_snapshot")),
            matchHistoryCount = getIntOrZero("match_history_count"),
            tagWriteHistoryCount = getIntOrZero("tag_write_history_count"),
        )
    }

    private fun android.database.Cursor.getStringOrEmpty(column: String): String {
        val index = getColumnIndex(column)
        return if (index >= 0) getString(index).orEmpty() else ""
    }

    private fun android.database.Cursor.getStringOrNull(index: Int): String? =
        if (isNull(index)) null else getString(index)

    private fun android.database.Cursor.getLongOrZero(column: String): Long {
        val index = getColumnIndex(column)
        return if (index >= 0) getLong(index) else 0L
    }

    private fun android.database.Cursor.getIntOrZero(column: String): Int {
        val index = getColumnIndex(column)
        return if (index >= 0) getInt(index) else 0
    }

    private data class ImportedMetadata(
        val title: String,
        val artist: String,
        val album: String,
        val albumArtist: String,
        val durationMs: Long,
        val trackNumber: Int,
        val discNumber: Int,
        val year: Int,
        val genre: String,
        val artworkPath: String?,
        val fileName: String,
        val mimeType: String,
    )

    private companion object {
        val SUPPORTED_EXTENSIONS = listOf(
            ".mp3", ".m4a", ".aac", ".flac", ".wav", ".ogg", ".opus", ".wma", ".ape",
        )

        val TAG_WRITE_FIELDS = setOf(
            MetadataFields.Title,
            MetadataFields.Artist,
            MetadataFields.Album,
            MetadataFields.Genre,
            MetadataFields.Year,
            MetadataFields.TrackNumber,
        )

        const val TRACK_SELECT =
            "SELECT t.*, " +
                "(SELECT COUNT(*) FROM match_history mh WHERE mh.track_id = t.id) " +
                "AS match_history_count, " +
                "(SELECT COUNT(*) FROM tag_write_history tw WHERE tw.track_id = t.id " +
                "AND tw.status = 'verified') AS tag_write_history_count " +
                "FROM tracks t"
    }
}
