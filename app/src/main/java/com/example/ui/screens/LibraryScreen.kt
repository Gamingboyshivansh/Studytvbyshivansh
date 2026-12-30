package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.BookmarkEntity
import com.example.data.local.HistoryEntity
import com.example.data.local.PdfNoteEntity
import com.example.data.pdf.PdfDownloader
import com.example.data.repository.UrlUtils
import com.example.ui.components.TvFocusCard
import com.example.ui.components.TvPillAction
import com.example.ui.state.LibraryTab
import java.text.DateFormat
import java.util.Date

@Composable
fun LibraryScreen(
    activeTab: LibraryTab,
    bookmarks: List<BookmarkEntity>,
    pdfNotes: List<PdfNoteEntity>,
    history: List<HistoryEntity>,
    onSelectTab: (LibraryTab) -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenAddBookmark: () -> Unit,
    onTogglePin: (BookmarkEntity) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onPickLocalPdf: () -> Unit,
    onOpenPdfNote: (PdfNoteEntity) -> Unit,
    onDeletePdfNote: (PdfNoteEntity) -> Unit,
    onDeleteHistoryItem: (Long) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var historyQuery by remember { mutableStateOf("") }
    var showClearConfirm by remember { mutableStateOf(false) }

    val filteredHistory = remember(history, historyQuery) {
        val q = historyQuery.trim().lowercase()
        if (q.isEmpty()) history
        else history.filter { it.title.lowercase().contains(q) || it.url.lowercase().contains(q) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Study Library",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            when (activeTab) {
                LibraryTab.BOOKMARKS -> TvPillAction(
                    label = stringResource(R.string.add_bookmark),
                    icon = Icons.Filled.Add,
                    selected = true,
                    onClick = onOpenAddBookmark,
                    testTag = "library_add_bookmark",
                )
                LibraryTab.PDFS -> TvPillAction(
                    label = stringResource(R.string.open_local_pdf),
                    icon = Icons.Filled.UploadFile,
                    selected = true,
                    accentColor = MaterialTheme.colorScheme.secondary,
                    onClick = onPickLocalPdf,
                    testTag = "library_pick_pdf",
                )
                LibraryTab.HISTORY -> if (history.isNotEmpty()) {
                    TvPillAction(
                        label = stringResource(R.string.clear_history),
                        icon = Icons.Filled.DeleteSweep,
                        accentColor = MaterialTheme.colorScheme.error,
                        onClick = { showClearConfirm = true },
                        testTag = "library_clear_history",
                    )
                }
            }
        }

        // TV-friendly tab strip
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TvPillAction(
                label = "${stringResource(R.string.tab_bookmarks)} (${bookmarks.size})",
                icon = Icons.Filled.Bookmarks,
                selected = activeTab == LibraryTab.BOOKMARKS,
                onClick = { onSelectTab(LibraryTab.BOOKMARKS) },
                testTag = "tab_bookmarks",
            )
            TvPillAction(
                label = "${stringResource(R.string.tab_pdfs)} (${pdfNotes.size})",
                icon = Icons.Filled.PictureAsPdf,
                selected = activeTab == LibraryTab.PDFS,
                accentColor = MaterialTheme.colorScheme.secondary,
                onClick = { onSelectTab(LibraryTab.PDFS) },
                testTag = "tab_pdfs",
            )
            TvPillAction(
                label = "${stringResource(R.string.tab_history)} (${history.size})",
                icon = Icons.Filled.History,
                selected = activeTab == LibraryTab.HISTORY,
                onClick = { onSelectTab(LibraryTab.HISTORY) },
                testTag = "tab_history",
            )
        }

        if (activeTab == LibraryTab.HISTORY && history.isNotEmpty()) {
            OutlinedTextField(
                value = historyQuery,
                onValueChange = { historyQuery = it },
                placeholder = { Text("Filter visited lectures & pages...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("history_search_input"),
            )
        }

        when (activeTab) {
            LibraryTab.BOOKMARKS -> {
                if (bookmarks.isEmpty()) {
                    LibraryEmptyCard(
                        icon = Icons.Filled.Bookmarks,
                        message = stringResource(R.string.empty_library_bookmarks),
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                    ) {
                        items(bookmarks, key = { it.id }) { bm ->
                            TvFocusCard(
                                onClick = { onOpenUrl(bm.url) },
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "bookmark_item_${bm.id}",
                            ) { _ ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        Icons.Filled.Public,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = bm.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = bm.url,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    IconButton(onClick = { onTogglePin(bm) }) {
                                        Icon(
                                            imageVector = if (bm.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                            contentDescription = if (bm.isPinned) "Unpin from home" else "Pin to home",
                                            tint = if (bm.isPinned) MaterialTheme.colorScheme.secondary
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(onClick = { onDeleteBookmark(bm.id) }) {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = stringResource(R.string.cd_remove_item),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            LibraryTab.PDFS -> {
                if (pdfNotes.isEmpty()) {
                    LibraryEmptyCard(
                        icon = Icons.Filled.PictureAsPdf,
                        message = stringResource(R.string.empty_library_pdfs),
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                    ) {
                        item(key = "pdf_ttl_banner") {
                            Text(
                                text = "Downloaded PDFs auto-delete after 48h. Opening them again resets the timer without re-downloading.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                        }
                        items(pdfNotes, key = { it.id }) { note ->
                            val progress = if (note.totalPages > 0) {
                                ((note.lastPage + 1).toFloat() / note.totalPages.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            TvFocusCard(
                                onClick = { onOpenPdfNote(note) },
                                modifier = Modifier.fillMaxWidth(),
                                focusedBorderColor = MaterialTheme.colorScheme.secondary,
                                testTag = "pdf_library_item_${note.id}",
                            ) { _ ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Icon(
                                            Icons.Filled.PictureAsPdf,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(28.dp),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = note.title,
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            val metaText = buildList {
                                                add("Page ${note.lastPage + 1} of ${note.totalPages.coerceAtLeast(1)}")
                                                add(UrlUtils.formatBytes(note.fileSizeBytes))
                                                if (note.isInternalFile) {
                                                    add(PdfDownloader.formatRemainingTtl(note.lastOpenedAt))
                                                }
                                            }.joinToString("  •  ")
                                            Text(
                                                text = metaText,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        IconButton(onClick = { onDeletePdfNote(note) }) {
                                            Icon(
                                                Icons.Filled.Delete,
                                                contentDescription = stringResource(R.string.cd_remove_item),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(5.dp)
                                            .clip(RoundedCornerShape(99.dp)),
                                        color = MaterialTheme.colorScheme.secondary,
                                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            LibraryTab.HISTORY -> {
                if (filteredHistory.isEmpty()) {
                    LibraryEmptyCard(
                        icon = Icons.Filled.History,
                        message = stringResource(R.string.empty_library_history),
                    )
                } else {
                    val dateFmt = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                    ) {
                        items(filteredHistory, key = { it.id }) { entry ->
                            TvFocusCard(
                                onClick = { onOpenUrl(entry.url) },
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "history_item_${entry.id}",
                            ) { _ ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        Icons.Filled.History,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${UrlUtils.displayHost(entry.url)}  •  ${dateFmt.format(Date(entry.visitedAt))}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    IconButton(onClick = { onDeleteHistoryItem(entry.id) }) {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = stringResource(R.string.cd_remove_item),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text(stringResource(R.string.clear_history)) },
            text = { Text(stringResource(R.string.clear_history_confirm)) },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirm = false
                        onClearHistory()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showClearConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun LibraryEmptyCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    message: String,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(38.dp),
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(2.dp))
            }
        }
    }
}
