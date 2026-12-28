package com.kingdom.browser.downloads

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class StoredDownload(
    val id: Long,
    val downloadManagerId: Long,
    val fileName: String,
    val mimeType: String?,
    val sourceUrl: String?,
    val seriesName: String?,
    val season: Int?,
    val episode: Int?,
    val relativeFolder: String,
    val createdAt: Long,
    val locked: Boolean
)

class DownloadLibraryStore(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "kingdom_download_library.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE downloads (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                dm_id INTEGER NOT NULL UNIQUE,
                file_name TEXT NOT NULL,
                mime_type TEXT,
                source_url TEXT,
                series_name TEXT,
                season INTEGER,
                episode INTEGER,
                relative_folder TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                locked INTEGER NOT NULL DEFAULT 0
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX idx_download_series_episode ON downloads(series_name, season, episode)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Future schema changes must use explicit migrations; never discard the library.
    }

    fun insert(
        downloadManagerId: Long,
        fileName: String,
        mimeType: String?,
        sourceUrl: String?,
        seriesName: String?,
        season: Int?,
        episode: Int?,
        relativeFolder: String,
        createdAt: Long = System.currentTimeMillis()
    ): Long {
        val values = ContentValues().apply {
            put("dm_id", downloadManagerId)
            put("file_name", fileName)
            put("mime_type", mimeType)
            put("source_url", sourceUrl)
            put("series_name", seriesName)
            if (season == null) putNull("season") else put("season", season)
            if (episode == null) putNull("episode") else put("episode", episode)
            put("relative_folder", relativeFolder)
            put("created_at", createdAt)
        }
        return writableDatabase.insertWithOnConflict("downloads", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun all(): List<StoredDownload> {
        val result = mutableListOf<StoredDownload>()
        readableDatabase.query(
            "downloads", null, null, null, null, null,
            "COALESCE(series_name, '') COLLATE NOCASE ASC, COALESCE(season, 0) ASC, COALESCE(episode, 2147483647) ASC, created_at DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += StoredDownload(
                    id = cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                    downloadManagerId = cursor.getLong(cursor.getColumnIndexOrThrow("dm_id")),
                    fileName = cursor.getString(cursor.getColumnIndexOrThrow("file_name")),
                    mimeType = cursor.getString(cursor.getColumnIndexOrThrow("mime_type")),
                    sourceUrl = cursor.getString(cursor.getColumnIndexOrThrow("source_url")),
                    seriesName = cursor.getString(cursor.getColumnIndexOrThrow("series_name")),
                    season = cursor.getInt(cursor.getColumnIndexOrThrow("season")).let { if (cursor.isNull(cursor.getColumnIndexOrThrow("season"))) null else it },
                    episode = cursor.getInt(cursor.getColumnIndexOrThrow("episode")).let { if (cursor.isNull(cursor.getColumnIndexOrThrow("episode"))) null else it },
                    relativeFolder = cursor.getString(cursor.getColumnIndexOrThrow("relative_folder")),
                    createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("created_at")),
                    locked = cursor.getInt(cursor.getColumnIndexOrThrow("locked")) == 1
                )
            }
        }
        return result
    }

    fun delete(id: Long): Int = writableDatabase.delete("downloads", "id = ?", arrayOf(id.toString()))

    fun replaceDownloadManagerId(id: Long, newDownloadManagerId: Long): Int =
        writableDatabase.update(
            "downloads",
            ContentValues().apply { put("dm_id", newDownloadManagerId) },
            "id = ?",
            arrayOf(id.toString())
        )

    /** Updates organizer metadata only. It does not move or rename the physical download. */
    fun updateMediaMetadata(
        id: Long,
        seriesName: String?,
        season: Int?,
        episode: Int?,
        relativeFolder: String
    ): Int {
        val values = ContentValues().apply {
            if (seriesName.isNullOrBlank()) putNull("series_name") else put("series_name", seriesName.trim())
            if (season == null) putNull("season") else put("season", season)
            if (episode == null) putNull("episode") else put("episode", episode)
            put("relative_folder", relativeFolder)
        }
        return writableDatabase.update("downloads", values, "id = ?", arrayOf(id.toString()))
    }

    fun setLocked(id: Long, locked: Boolean): Int =
        writableDatabase.update("downloads", ContentValues().apply { put("locked", if (locked) 1 else 0) }, "id = ?", arrayOf(id.toString()))
}
