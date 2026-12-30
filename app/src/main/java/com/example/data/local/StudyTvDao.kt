package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY isPinned DESC, createdAt DESC")
    fun observeAll(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE isPinned = 1 ORDER BY createdAt ASC")
    fun observePinned(): Flow<List<BookmarkEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM bookmarks WHERE url = :url)")
    fun observeIsBookmarked(url: String): Flow<Boolean>

    @Query("SELECT COUNT(*) FROM bookmarks")
    suspend fun count(): Int

    @Query("SELECT * FROM bookmarks WHERE url = :url LIMIT 1")
    suspend fun findByUrl(url: String): BookmarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(bookmark: BookmarkEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(bookmarks: List<BookmarkEntity>)

    @Update
    suspend fun update(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM bookmarks WHERE url = :url")
    suspend fun deleteByUrl(url: String)
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history ORDER BY visitedAt DESC LIMIT 120")
    fun observeRecent(): Flow<List<HistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: HistoryEntity)

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM history")
    suspend fun clearAll()
}

@Dao
interface PdfNoteDao {
    @Query("SELECT * FROM pdf_notes ORDER BY lastOpenedAt DESC")
    fun observeAll(): Flow<List<PdfNoteEntity>>

    @Query("SELECT * FROM pdf_notes WHERE sourceUri = :sourceUri LIMIT 1")
    suspend fun findBySourceUri(sourceUri: String): PdfNoteEntity?

    @Query("SELECT * FROM pdf_notes WHERE remoteUrl = :remoteUrl LIMIT 1")
    suspend fun findByRemoteUrl(remoteUrl: String): PdfNoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(note: PdfNoteEntity): Long

    @Query(
        "UPDATE pdf_notes SET lastPage = :lastPage, totalPages = :totalPages, " +
            "zoomLevel = :zoomLevel, lastOpenedAt = :openedAt WHERE sourceUri = :sourceUri"
    )
    suspend fun updateProgress(
        sourceUri: String,
        lastPage: Int,
        totalPages: Int,
        zoomLevel: Float,
        openedAt: Long = System.currentTimeMillis(),
    )

    @Query("DELETE FROM pdf_notes WHERE id = :id")
    suspend fun deleteById(id: Long)
}
