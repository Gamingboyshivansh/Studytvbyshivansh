package com.example

import android.app.Application
import com.example.data.local.StudyTvDatabase
import com.example.data.pdf.PdfDownloader
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.StudyTvRepository

class AppContainer(application: Application) {
    private val database = StudyTvDatabase.getInstance(application)
    val repository = StudyTvRepository(
        bookmarkDao = database.bookmarkDao(),
        historyDao = database.historyDao(),
        pdfNoteDao = database.pdfNoteDao(),
    )
    val settingsRepository = SettingsRepository(application)
    val pdfDownloader = PdfDownloader(application)
}

class StudyTvApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
