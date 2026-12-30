package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [BookmarkEntity::class, HistoryEntity::class, PdfNoteEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class StudyTvDatabase : RoomDatabase() {
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun historyDao(): HistoryDao
    abstract fun pdfNoteDao(): PdfNoteDao

    companion object {
        @Volatile
        private var instance: StudyTvDatabase? = null

        fun getInstance(context: Context): StudyTvDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    StudyTvDatabase::class.java,
                    "studytv_browser.db",
                ).build().also { instance = it }
            }
        }
    }
}
