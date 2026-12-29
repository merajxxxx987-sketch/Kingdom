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
    val locked: Boolean,
    val metadataProvider: String?,
    val metadataProviderId: String?,
    val canonicalTitle: String?,
    val artworkUrl: String?,
    val metadataYear: Int?
)

class DownloadLibraryStore(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "kingdom_download_library.db", null, 2) {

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
                locked INTEGER NOT NULL DEFAULT 0,
                metadata_provider TEXT,
                metadata_provider_id TEXT,
                canonical_title TEXT,
                artwork_url TEXT,
                metadata_year INTEGER
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX idx_download_series_episode ON downloads(series_name, season, episode)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE downloads ADD COLUMN metadata_provider TEXT")
            db.execSQL("ALTER TABLE downloads ADD COLUMN metadata_provider_id TEXT")
            db.execSQL("ALTER TABLE downloads ADD COLUMN canonical_title TEXT")
            db.execSQL("ALTER TABLE downloads ADD COLUMN artwork_url TEXT")
            db.execSQL("ALTER TABLE downloads ADD COLUMN metadata_year INTEGER")
        }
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
        return writableDatabase.insertWithOnConflict("downloads", null, values, SQLiteDatabase.CONFLICT_IGNORE)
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
                    locked = cursor.getInt(cursor.getColumnIndexOrThrow("locked")) == 1,
                    metadataProvider = cursor.getString(cursor.getColumnIndexOrThrow("metadata_provider")),
                    metadataProviderId = cursor.getString(cursor.getColumnIndexOrThrow("metadata_provider_id")),
                    canonicalTitle = cursor.getString(cursor.getColumnIndexOrThrow("canonical_title")),
                    artworkUrl = cursor.getString(cursor.getColumnIndexOrThrow("artwork_url")),
                    metadataYear = cursor.getInt(cursor.getColumnIndexOrThrow("metadata_year")).let {
                        if (cursor.isNull(cursor.getColumnIndexOrThrow("metadata_year"))) null else it
                    }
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
        relativeFolder: String,
        candidate: MediaMetadataCandidate? = null
    ): Int {
        if (id <= 0L || season?.let { it < 1 } == true || episode?.let { it < 1 } == true) return 0
        val confirmedTitle = candidate?.canonicalTitle?.trim()?.takeIf { it.isNotBlank() }
        val finalSeries = confirmedTitle ?: seriesName?.trim()?.takeIf { it.isNotBlank() }
        val finalFolder = if (finalSeries == null) relativeFolder
            else DownloadOrganizer.seriesFolder(finalSeries, season)
        val db = writableDatabase
        db.beginTransaction()
        try {
            val values = ContentValues().apply {
                if (finalSeries == null) putNull("series_name") else put("series_name", finalSeries)
                if (season == null) putNull("season") else put("season", season)
                if (episode == null) putNull("episode") else put("episode", episode)
                put("relative_folder", finalFolder)
                if (candidate == null) {
                    putNull("metadata_provider")
                    putNull("metadata_provider_id")
                    putNull("canonical_title")
                    putNull("artwork_url")
                    putNull("metadata_year")
                } else {
                    put("metadata_provider", candidate.provider.name)
                    put("metadata_provider_id", candidate.providerId)
                    put("canonical_title", candidate.canonicalTitle)
                    if (candidate.artworkUrl.isNullOrBlank()) putNull("artwork_url") else put("artwork_url", candidate.artworkUrl)
                    if (candidate.year == null) putNull("metadata_year") else put("metadata_year", candidate.year)
                }
            }
            val updated = db.update("downloads", values, "id = ?", arrayOf(id.toString()))
            if (updated > 0) db.setTransactionSuccessful()
            return updated
        } finally {
            db.endTransaction()
        }
    }

    /** Persists only a candidate explicitly selected by the user and keeps its folder in sync. */
    fun confirmMetadataCandidate(id: Long, candidate: MediaMetadataCandidate): Int {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val season = db.query(
                "downloads", arrayOf("season"), "id = ?", arrayOf(id.toString()),
                null, null, null
            ).use { cursor ->
                if (!cursor.moveToFirst()) return 0
                if (cursor.isNull(0)) null else cursor.getInt(0)
            }
            val values = ContentValues().apply {
                put("metadata_provider", candidate.provider.name)
                put("metadata_provider_id", candidate.providerId)
                put("canonical_title", candidate.canonicalTitle)
                if (candidate.artworkUrl.isNullOrBlank()) putNull("artwork_url") else put("artwork_url", candidate.artworkUrl)
                if (candidate.year == null) putNull("metadata_year") else put("metadata_year", candidate.year)
                put("series_name", candidate.canonicalTitle)
                put("relative_folder", DownloadOrganizer.seriesFolder(candidate.canonicalTitle, season))
            }
            val updated = db.update("downloads", values, "id = ?", arrayOf(id.toString()))
            if (updated > 0) db.setTransactionSuccessful()
            return updated
        } finally {
            db.endTransaction()
        }
    }

    /** Clears stale provider linkage after the user manually edits the title. */
    fun clearConfirmedMetadata(id: Long): Int = writableDatabase.update(
        "downloads",
        ContentValues().apply {
            putNull("metadata_provider")
            putNull("metadata_provider_id")
            putNull("canonical_title")
            putNull("artwork_url")
            putNull("metadata_year")
        },
        "id = ?",
        arrayOf(id.toString())
    )

    fun setLocked(id: Long, locked: Boolean): Int =
        writableDatabase.update("downloads", ContentValues().apply { put("locked", if (locked) 1 else 0) }, "id = ?", arrayOf(id.toString()))
}
