package com.ons.audioplayer.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.ons.audioplayer.model.Playlist

data class TrackStat(
    val trackId: String,
    val isFavorite: Boolean,
    val playCount: Int,
    val lastPlayedAt: Long,
)

class OnsDatabase(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE playlists (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE playlist_tracks (
                playlist_id INTEGER NOT NULL,
                track_id TEXT NOT NULL,
                position INTEGER NOT NULL,
                PRIMARY KEY (playlist_id, track_id),
                FOREIGN KEY (playlist_id) REFERENCES playlists(id) ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE track_stats (
                track_id TEXT PRIMARY KEY,
                is_favorite INTEGER NOT NULL DEFAULT 0,
                play_count INTEGER NOT NULL DEFAULT 0,
                last_played_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE custom_lyrics (
                track_id TEXT PRIMARY KEY,
                lyrics_text TEXT NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE imported_sources (
                uri TEXT PRIMARY KEY,
                source_type TEXT NOT NULL,
                display_name TEXT NOT NULL,
                added_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Initial version 1
    }

    // region Playlists
    fun getAllPlaylists(): List<Playlist> {
        val db = readableDatabase
        val playlists = mutableListOf<Playlist>()
        db.rawQuery("SELECT id, name, created_at FROM playlists ORDER BY created_at DESC", null).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val name = cursor.getString(1)
                val createdAt = cursor.getLong(2)
                val trackIds = getTrackIdsForPlaylist(db, id)
                playlists.add(Playlist(id = id, name = name, trackIds = trackIds, createdAt = createdAt))
            }
        }
        return playlists
    }

    private fun getTrackIdsForPlaylist(db: SQLiteDatabase, playlistId: Long): List<String> {
        val ids = mutableListOf<String>()
        db.rawQuery(
            "SELECT track_id FROM playlist_tracks WHERE playlist_id = ? ORDER BY position ASC",
            arrayOf(playlistId.toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                ids.add(cursor.getString(0))
            }
        }
        return ids
    }

    fun createPlaylist(name: String): Long {
        val values = ContentValues().apply {
            put("name", name.trim())
            put("created_at", System.currentTimeMillis())
        }
        return writableDatabase.insert("playlists", null, values)
    }

    fun renamePlaylist(playlistId: Long, newName: String) {
        val values = ContentValues().apply { put("name", newName.trim()) }
        writableDatabase.update("playlists", values, "id = ?", arrayOf(playlistId.toString()))
    }

    fun deletePlaylist(playlistId: Long) {
        writableDatabase.delete("playlists", "id = ?", arrayOf(playlistId.toString()))
    }

    fun addTrackToPlaylist(playlistId: Long, trackId: String) {
        val db = writableDatabase
        val nextPos = db.rawQuery(
            "SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_tracks WHERE playlist_id = ?",
            arrayOf(playlistId.toString()),
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
        val values = ContentValues().apply {
            put("playlist_id", playlistId)
            put("track_id", trackId)
            put("position", nextPos)
        }
        db.insertWithOnConflict("playlist_tracks", null, values, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: String) {
        writableDatabase.delete(
            "playlist_tracks",
            "playlist_id = ? AND track_id = ?",
            arrayOf(playlistId.toString(), trackId),
        )
    }
    // endregion

    // region Track Stats (Favorites & Play History)
    fun getAllTrackStats(): Map<String, TrackStat> {
        val stats = mutableMapOf<String, TrackStat>()
        readableDatabase.rawQuery(
            "SELECT track_id, is_favorite, play_count, last_played_at FROM track_stats",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val trackId = cursor.getString(0)
                stats[trackId] = TrackStat(
                    trackId = trackId,
                    isFavorite = cursor.getInt(1) == 1,
                    playCount = cursor.getInt(2),
                    lastPlayedAt = cursor.getLong(3),
                )
            }
        }
        return stats
    }

    fun setFavorite(trackId: String, favorite: Boolean) {
        val db = writableDatabase
        val existing = getTrackStat(db, trackId)
        val values = ContentValues().apply {
            put("track_id", trackId)
            put("is_favorite", if (favorite) 1 else 0)
            put("play_count", existing?.playCount ?: 0)
            put("last_played_at", existing?.lastPlayedAt ?: 0L)
        }
        db.insertWithOnConflict("track_stats", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun recordPlay(trackId: String) {
        val db = writableDatabase
        val existing = getTrackStat(db, trackId)
        val values = ContentValues().apply {
            put("track_id", trackId)
            put("is_favorite", if (existing?.isFavorite == true) 1 else 0)
            put("play_count", (existing?.playCount ?: 0) + 1)
            put("last_played_at", System.currentTimeMillis())
        }
        db.insertWithOnConflict("track_stats", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun getTrackStat(db: SQLiteDatabase, trackId: String): TrackStat? {
        db.rawQuery(
            "SELECT track_id, is_favorite, play_count, last_played_at FROM track_stats WHERE track_id = ?",
            arrayOf(trackId),
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                return TrackStat(
                    trackId = cursor.getString(0),
                    isFavorite = cursor.getInt(1) == 1,
                    playCount = cursor.getInt(2),
                    lastPlayedAt = cursor.getLong(3),
                )
            }
        }
        return null
    }
    // endregion

    // region Custom Lyrics
    fun getCustomLyrics(trackId: String): String? {
        readableDatabase.rawQuery(
            "SELECT lyrics_text FROM custom_lyrics WHERE track_id = ?",
            arrayOf(trackId),
        ).use { cursor ->
            if (cursor.moveToFirst()) return cursor.getString(0)
        }
        return null
    }

    fun saveCustomLyrics(trackId: String, lyricsText: String) {
        val trimmed = lyricsText.trim()
        if (trimmed.isEmpty()) {
            writableDatabase.delete("custom_lyrics", "track_id = ?", arrayOf(trackId))
            return
        }
        val values = ContentValues().apply {
            put("track_id", trackId)
            put("lyrics_text", trimmed)
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("custom_lyrics", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }
    // endregion

    // region Imported SAF Folders & Files
    data class ImportedSource(
        val uri: String,
        val sourceType: String, // "FOLDER" or "FILE"
        val displayName: String,
    )

    fun getImportedSources(): List<ImportedSource> {
        val list = mutableListOf<ImportedSource>()
        readableDatabase.rawQuery(
            "SELECT uri, source_type, display_name FROM imported_sources ORDER BY added_at DESC",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(
                    ImportedSource(
                        uri = cursor.getString(0),
                        sourceType = cursor.getString(1),
                        displayName = cursor.getString(2),
                    ),
                )
            }
        }
        return list
    }

    fun addImportedSource(uri: String, sourceType: String, displayName: String) {
        val values = ContentValues().apply {
            put("uri", uri)
            put("source_type", sourceType)
            put("display_name", displayName)
            put("added_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("imported_sources", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun removeImportedSource(uri: String) {
        writableDatabase.delete("imported_sources", "uri = ?", arrayOf(uri))
    }
    // endregion

    companion object {
        private const val DB_NAME = "ons_audio_player.db"
        private const val DB_VERSION = 1
    }
}
