package com.example.ui.screens

import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.preferences.BrowserSettings
import com.example.data.repository.SearchEngine
import com.example.ui.components.TvPillAction

@Composable
fun SettingsScreen(
    settings: BrowserSettings,
    onSaveHomeUrl: (String, (Boolean) -> Unit) -> Unit,
    onSelectSearchEngine: (SearchEngine) -> Unit,
    onToggleDesktopMode: (Boolean) -> Unit,
    onCursorSpeedChange: (Float) -> Unit,
    onToggleInterceptPdf: (Boolean) -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onPostMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var homeDraft by remember(settings.homeUrl) { mutableStateOf(settings.homeUrl) }
    var homeError by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        // Default Home Portal
        item {
            SettingsCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            Icons.Filled.Home,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(R.string.settings_home_url),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = homeDraft,
                            onValueChange = {
                                homeDraft = it
                                homeError = null
                            },
                            singleLine = true,
                            isError = homeError != null,
                            supportingText = homeError?.let { msg -> { Text(msg) } },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).testTag("settings_home_url_input"),
                        )
                        Button(
                            onClick = {
                                onSaveHomeUrl(homeDraft) { ok ->
                                    if (!ok) homeError = "Enter a valid https URL"
                                }
                            },
                            modifier = Modifier.testTag("settings_home_url_save"),
                        ) {
                            Text(stringResource(R.string.save))
                        }
                    }
                }
            }
        }

        // Search Engine Picker
        item {
            SettingsCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            Icons.Filled.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(R.string.settings_search_engine),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SearchEngine.entries.forEach { engine ->
                            TvPillAction(
                                label = engine.label,
                                icon = Icons.Filled.Search,
                                selected = settings.searchEngine == engine,
                                onClick = { onSelectSearchEngine(engine) },
                                testTag = "engine_${engine.name.lowercase()}",
                            )
                        }
                    }
                }
            }
        }

        // D-Pad Cursor Speed
        item {
            SettingsCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                Icons.Filled.Mouse,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                            Text(
                                text = stringResource(R.string.settings_cursor_speed),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        Text(
                            text = String.format("%.1fx", settings.cursorSpeed),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    Slider(
                        value = settings.cursorSpeed,
                        onValueChange = onCursorSpeedChange,
                        valueRange = 0.5f..2.0f,
                        steps = 5,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.secondary,
                            activeTrackColor = MaterialTheme.colorScheme.secondary,
                        ),
                    )
                }
            }
        }

        // Toggles
        item {
            SettingsCard {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    SettingsToggleRow(
                        icon = Icons.Filled.Computer,
                        title = stringResource(R.string.settings_desktop_ua),
                        subtitle = stringResource(R.string.settings_desktop_ua_desc),
                        checked = settings.desktopModeDefault,
                        onCheckedChange = onToggleDesktopMode,
                        testTag = "toggle_desktop_mode",
                    )
                    SettingsToggleRow(
                        icon = Icons.Filled.PictureAsPdf,
                        title = stringResource(R.string.settings_intercept_pdf),
                        subtitle = stringResource(R.string.settings_intercept_pdf_desc),
                        checked = settings.interceptPdfLinks,
                        onCheckedChange = onToggleInterceptPdf,
                        testTag = "toggle_intercept_pdf",
                    )
                    SettingsToggleRow(
                        icon = Icons.Filled.Visibility,
                        title = stringResource(R.string.settings_keep_screen_on),
                        subtitle = stringResource(R.string.settings_keep_screen_on_desc),
                        checked = settings.keepScreenOn,
                        onCheckedChange = onToggleKeepScreenOn,
                        testTag = "toggle_keep_screen_on",
                    )
                }
            }
        }

        // Maintenance
        item {
            SettingsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TvPillAction(
                        label = stringResource(R.string.settings_clear_cache),
                        icon = Icons.Filled.CleaningServices,
                        onClick = {
                            runCatching {
                                val temp = WebView(context)
                                temp.clearCache(true)
                                temp.destroy()
                            }
                            onPostMessage(context.getString(R.string.settings_cache_cleared))
                        },
                        testTag = "settings_clear_cache",
                    )
                    TvPillAction(
                        label = stringResource(R.string.settings_clear_cookies),
                        icon = Icons.Filled.DeleteOutline,
                        accentColor = MaterialTheme.colorScheme.error,
                        onClick = {
                            runCatching {
                                CookieManager.getInstance().removeAllCookies(null)
                                CookieManager.getInstance().flush()
                                WebStorage.getInstance().deleteAllData()
                            }
                            onPostMessage(context.getString(R.string.settings_cookies_cleared))
                        },
                        testTag = "settings_clear_cookies",
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 820.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        androidx.compose.foundation.layout.Box(modifier = Modifier.padding(18.dp)) {
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}
