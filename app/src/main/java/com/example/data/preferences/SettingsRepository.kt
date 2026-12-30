package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.repository.SearchEngine
import com.example.data.repository.UrlUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studyTvDataStore: DataStore<Preferences> by preferencesDataStore(name = "studytv_settings")

data class BrowserSettings(
    val homeUrl: String = "https://nexttoppers.com",
    val searchEngine: SearchEngine = SearchEngine.GOOGLE,
    val desktopModeDefault: Boolean = true,
    val cursorSpeed: Float = 1.0f,
    val interceptPdfLinks: Boolean = true,
    val keepScreenOn: Boolean = true,
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val homeUrl = stringPreferencesKey("home_url")
        val searchEngine = stringPreferencesKey("search_engine")
        val desktopModeDefault = booleanPreferencesKey("desktop_mode_default")
        val cursorSpeed = floatPreferencesKey("cursor_speed")
        val interceptPdfLinks = booleanPreferencesKey("intercept_pdf_links")
        val keepScreenOn = booleanPreferencesKey("keep_screen_on")
    }

    val settingsFlow: Flow<BrowserSettings> = context.studyTvDataStore.data.map { prefs ->
        val rawHome = prefs[Keys.homeUrl] ?: "https://nexttoppers.com"
        val validHome = UrlUtils.normalizeStrictWebUrl(rawHome) ?: "https://nexttoppers.com"
        val engine = prefs[Keys.searchEngine]?.let { name ->
            SearchEngine.entries.firstOrNull { it.name == name }
        } ?: SearchEngine.GOOGLE
        BrowserSettings(
            homeUrl = validHome,
            searchEngine = engine,
            desktopModeDefault = prefs[Keys.desktopModeDefault] ?: true,
            cursorSpeed = (prefs[Keys.cursorSpeed] ?: 1.0f).coerceIn(0.5f, 2.0f),
            interceptPdfLinks = prefs[Keys.interceptPdfLinks] ?: true,
            keepScreenOn = prefs[Keys.keepScreenOn] ?: true,
        )
    }

    suspend fun setHomeUrl(rawUrl: String): Boolean {
        val normalized = UrlUtils.normalizeStrictWebUrl(rawUrl) ?: return false
        context.studyTvDataStore.edit { it[Keys.homeUrl] = normalized }
        return true
    }

    suspend fun setSearchEngine(engine: SearchEngine) {
        context.studyTvDataStore.edit { it[Keys.searchEngine] = engine.name }
    }

    suspend fun setDesktopModeDefault(enabled: Boolean) {
        context.studyTvDataStore.edit { it[Keys.desktopModeDefault] = enabled }
    }

    suspend fun setCursorSpeed(speed: Float) {
        context.studyTvDataStore.edit { it[Keys.cursorSpeed] = speed.coerceIn(0.5f, 2.0f) }
    }

    suspend fun setInterceptPdfLinks(enabled: Boolean) {
        context.studyTvDataStore.edit { it[Keys.interceptPdfLinks] = enabled }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.studyTvDataStore.edit { it[Keys.keepScreenOn] = enabled }
    }
}
