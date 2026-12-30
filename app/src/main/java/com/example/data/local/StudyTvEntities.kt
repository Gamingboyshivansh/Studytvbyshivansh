package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "bookmarks",
    indices = [Index(value = ["url"], unique = true)],
)
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val category: String = "Study",
    val isPinned: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "history",
    indices = [Index(value = ["visitedAt"])],
)
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val visitedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "pdf_notes",
    indices = [Index(value = ["sourceUri"], unique = true)],
)
data class PdfNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val sourceUri: String,
    val remoteUrl: String? = null,
    val isInternalFile: Boolean = false,
    val fileSizeBytes: Long = 0L,
    val lastPage: Int = 0,
    val totalPages: Int = 0,
    val zoomLevel: Float = 1f,
    val lastOpenedAt: Long = System.currentTimeMillis(),
)
