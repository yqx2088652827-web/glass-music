package com.yinyue.music.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class MusicDatabase(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DATABASE_NAME,
    null,
    DATABASE_VERSION,
) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE tracks (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                uri TEXT NOT NULL UNIQUE,
                title TEXT NOT NULL,
                artist TEXT NOT NULL DEFAULT '',
                album TEXT NOT NULL DEFAULT '',
                album_artist TEXT NOT NULL DEFAULT '',
                duration_ms INTEGER NOT NULL DEFAULT 0,
                track_no INTEGER NOT NULL DEFAULT 0,
                disc_no INTEGER NOT NULL DEFAULT 0,
                year INTEGER NOT NULL DEFAULT 0,
                genre TEXT NOT NULL DEFAULT '',
                artwork_path TEXT,
                file_name TEXT NOT NULL DEFAULT '',
                mime_type TEXT NOT NULL DEFAULT '',
                folder_key TEXT NOT NULL DEFAULT '',
                folder_name TEXT NOT NULL DEFAULT '',
                favorite INTEGER NOT NULL DEFAULT 0,
                date_added INTEGER NOT NULL DEFAULT 0,
                last_played_at INTEGER NOT NULL DEFAULT 0,
                play_count INTEGER NOT NULL DEFAULT 0,
                file_state INTEGER NOT NULL DEFAULT 1,
                lyrics TEXT,
                lyrics_source TEXT,
                lyrics_offset_ms INTEGER NOT NULL DEFAULT 0,
                locked_fields TEXT NOT NULL DEFAULT '',
                metadata_source TEXT NOT NULL DEFAULT 'Local',
                original_snapshot TEXT,
                match_snapshot TEXT
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX index_tracks_uri ON tracks(uri)")
        db.execSQL("CREATE INDEX index_tracks_last_played ON tracks(last_played_at)")
        db.execSQL("CREATE INDEX index_tracks_favorite ON tracks(favorite)")
        db.execSQL("CREATE INDEX index_tracks_album ON tracks(album, album_artist)")

        db.execSQL(
            """
            CREATE TABLE playlists (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                cover_path TEXT
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE playlist_tracks (
                playlist_id INTEGER NOT NULL,
                track_id INTEGER NOT NULL,
                position INTEGER NOT NULL,
                PRIMARY KEY (playlist_id, track_id),
                FOREIGN KEY (playlist_id) REFERENCES playlists(id) ON DELETE CASCADE,
                FOREIGN KEY (track_id) REFERENCES tracks(id) ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX index_playlist_tracks_order ON playlist_tracks(playlist_id, position)")

        db.execSQL(
            """
            CREATE TABLE scan_sources (
                uri TEXT PRIMARY KEY,
                kind TEXT NOT NULL,
                added_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        createMatchHistory(db)
        createTagWriteHistory(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE playlists ADD COLUMN cover_path TEXT")
        }
        if (oldVersion < 3) {
            createMatchHistory(db)
            createTagWriteHistory(db)
        }
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE tracks ADD COLUMN folder_key TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE tracks ADD COLUMN folder_name TEXT NOT NULL DEFAULT ''")
        }
    }

    private fun createMatchHistory(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS match_history (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                track_id INTEGER NOT NULL,
                snapshot TEXT NOT NULL,
                source TEXT,
                batch_id TEXT,
                applied_at INTEGER NOT NULL,
                FOREIGN KEY (track_id) REFERENCES tracks(id) ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_match_history_track ON match_history(track_id, id)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_match_history_batch ON match_history(batch_id)",
        )
    }

    private fun createTagWriteHistory(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS tag_write_history (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                track_id INTEGER NOT NULL,
                before_json TEXT NOT NULL,
                after_json TEXT,
                fields TEXT NOT NULL DEFAULT '',
                written_at INTEGER NOT NULL,
                status TEXT NOT NULL DEFAULT 'verified',
                FOREIGN KEY (track_id) REFERENCES tracks(id) ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_tag_write_history_track " +
                "ON tag_write_history(track_id, id)",
        )
    }

    private companion object {
        const val DATABASE_NAME = "music.db"
        const val DATABASE_VERSION = 4
    }
}
