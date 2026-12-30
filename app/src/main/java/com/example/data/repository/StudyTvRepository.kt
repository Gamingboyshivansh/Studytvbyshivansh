package com.example.data.repository

import com.example.data.local.BookmarkDao
import com.example.data.local.BookmarkEntity
import com.example.data.local.HistoryDao
import com.example.data.local.HistoryEntity
import com.example.data.local.PdfNoteDao
import com.example.data.local.PdfNoteEntity
import kotlinx.coroutines.flow.Flow

class StudyTvRepository(
    private val bookmarkDao: BookmarkDao,
    private val historyDao: HistoryDao,
    private val pdfNoteDao: PdfNoteDao,
) {
    val allBookmarks: Flow<List<BookmarkEntity>> = bookmarkDao.observeAll()
    val pinnedBookmarks: Flow<List<BookmarkEntity>> = bookmarkDao.observePinned()
    val recentHistory: Flow<List<HistoryEntity>> = historyDao.observeRecent()
    val allPdfNotes: Flow<List<PdfNoteEntity>> = pdfNoteDao.observeAll()

    suspend fun ensureDefaultBookmarks() {
        if (bookmarkDao.count() > 0) return
        val now = System.currentTimeMillis()
        bookmarkDao.insertAllIgnore(
            listOf(
                BookmarkEntity(
                    title = "Next Toppers",
                    url = "https://nexttoppers.com",
                    category = "Lectures",
                    isPinned = true,
                    createdAt = now,
                ),
                BookmarkEntity(
                    title = "Next Toppers Videos",
                    url = "https://www.youtube.com/results?search_query=Next+Toppers+lecture",
                    category = "Video",
                    isPinned = true,
                    createdAt = now + 1,
                ),
                BookmarkEntity(
                    title = "NCERT PDF Books",
                    url = "https://ncert.nic.in/textbook.php",
                    category = "PDF Notes",
                    isPinned = true,
                    createdAt = now + 2,
                ),
                BookmarkEntity(
                    title = "Google Drive",
                    url = "https://drive.google.com",
                    category = "Notes",
                    isPinned = true,
                    createdAt = now + 3,
                ),
            ),
        )
    }

    fun observeIsBookmarked(url: String): Flow<Boolean> = bookmarkDao.observeIsBookmarked(url)

    suspend fun toggleBookmark(title: String, url: String): Boolean {
        val cleanUrl = url.trim()
        if (!UrlUtils.isAllowedWebUrl(cleanUrl)) return false
        val existing = bookmarkDao.findByUrl(cleanUrl)
        return if (existing != null) {
            bookmarkDao.deleteById(existing.id)
            false
        } else {
            val label = title.trim().ifBlank { UrlUtils.displayHost(cleanUrl) }
            bookmarkDao.upsert(
                BookmarkEntity(
                    title = label,
                    url = cleanUrl,
                    category = if (UrlUtils.looksLikePdfUrl(cleanUrl)) "PDF Notes" else "Study",
                    isPinned = true,
                ),
            )
            true
        }
    }

    suspend fun saveBookmark(title: String, rawUrl: String, isPinned: Boolean): Boolean {
        val normalized = UrlUtils.normalizeStrictWebUrl(rawUrl) ?: return false
        val label = title.trim().ifBlank { UrlUtils.displayHost(normalized) }
        val existing = bookmarkDao.findByUrl(normalized)
        if (existing != null) {
            bookmarkDao.update(existing.copy(title = label, isPinned = isPinned))
        } else {
            bookmarkDao.upsert(
                BookmarkEntity(
                    title = label,
                    url = normalized,
                    category = if (UrlUtils.looksLikePdfUrl(normalized)) "PDF Notes" else "Study",
                    isPinned = isPinned,
                ),
            )
        }
        return true
    }

    suspend fun togglePin(bookmark: BookmarkEntity) {
        bookmarkDao.update(bookmark.copy(isPinned = !bookmark.isPinned))
    }

    suspend fun deleteBookmark(id: Long) = bookmarkDao.deleteById(id)

    suspend fun recordHistory(title: String, url: String) {
        val clean = url.trim()
        if (!UrlUtils.isAllowedWebUrl(clean)) return
        val label = title.trim().ifBlank { UrlUtils.displayHost(clean) }
        historyDao.insert(
            HistoryEntity(
                title = label,
                url = clean,
                visitedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun deleteHistoryItem(id: Long) = historyDao.deleteById(id)

    suspend fun clearHistory() = historyDao.clearAll()

    suspend fun findPdfBySource(sourceUri: String): PdfNoteEntity? =
        pdfNoteDao.findBySourceUri(sourceUri)

    suspend fun findPdfByRemoteUrl(remoteUrl: String): PdfNoteEntity? =
        pdfNoteDao.findByRemoteUrl(remoteUrl)

    suspend fun upsertPdfNote(note: PdfNoteEntity): Long = pdfNoteDao.upsert(note)

    suspend fun updatePdfProgress(
        sourceUri: String,
        lastPage: Int,
        totalPages: Int,
        zoomLevel: Float,
    ) {
        pdfNoteDao.updateProgress(
            sourceUri = sourceUri,
            lastPage = lastPage.coerceAtLeast(0),
            totalPages = totalPages.coerceAtLeast(0),
            zoomLevel = zoomLevel.coerceIn(0.75f, 3.0f),
            openedAt = System.currentTimeMillis(),
        )
    }

    suspend fun deletePdfNote(note: PdfNoteEntity) {
        pdfNoteDao.deleteById(note.id)
    }
}
