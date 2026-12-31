package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.pdf.FileRootKind
import com.example.data.pdf.FolderBreadcrumb
import com.example.data.pdf.LocalBrowserRoot
import com.example.data.pdf.LocalFileBrowser
import com.example.data.pdf.LocalFileEntry
import com.example.data.pdf.PdfDownloader
import com.example.data.repository.UrlUtils
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

private enum class FileSortOrder(val label: String) {
    NEWEST("Newest"),
    NAME("Name"),
    SIZE("Size"),
}

@Composable
fun LocalPdfManagerDialog(
    fileBrowser: LocalFileBrowser,
    linkedFolderUris: Set<String>,
    onDismiss: () -> Unit,
    onSelectEntry: (LocalFileEntry) -> Unit,
    onAddFolder: () -> Unit,
    onRemoveLinkedFolder: (String) -> Unit,
    onOpenSystemPicker: () -> Unit,
    onOpenPdfUrlDialog: () -> Unit,
    onDeleteInternalPdf: (LocalFileEntry) -> Unit,
    onOpenWithExternal: (LocalFileEntry) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val roots = remember(linkedFolderUris) { fileBrowser.getRoots(linkedFolderUris) }
    var selectedRootId by remember { mutableStateOf(roots.firstOrNull()?.id ?: "all_pdfs") }
    val selectedRoot = roots.firstOrNull { it.id == selectedRootId } ?: roots.first()

    val breadcrumbs = remember { mutableStateListOf<FolderBreadcrumb>() }
    var entries by remember { mutableStateOf<List<LocalFileEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var sortOrder by remember { mutableStateOf(FileSortOrder.NEWEST) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var pendingDelete by remember { mutableStateOf<LocalFileEntry?>(null) }

    // Reset breadcrumbs when switching roots
    LaunchedEffect(selectedRoot.id) {
        breadcrumbs.clear()
        if (selectedRoot.kind != FileRootKind.ALL_PDFS) {
            breadcrumbs.add(
                FolderBreadcrumb(
                    label = selectedRoot.label,
                    pathOrUri = selectedRoot.pathOrUri,
                    isSafTree = selectedRoot.isSafTree,
                    safTreeUri = if (selectedRoot.isSafTree) selectedRoot.pathOrUri else null,
                ),
            )
        }
    }

    val currentCrumb = breadcrumbs.lastOrNull()

    LaunchedEffect(selectedRoot.id, currentCrumb?.pathOrUri, currentCrumb?.safDocumentId, linkedFolderUris, refreshTick) {
        loading = true
        entries = if (selectedRoot.kind == FileRootKind.ALL_PDFS) {
            fileBrowser.listAllAccessiblePdfs(linkedFolderUris)
        } else {
            val crumb = currentCrumb
            if (crumb == null) {
                emptyList()
            } else {
                fileBrowser.listDirectory(
                    pathOrUri = crumb.pathOrUri,
                    isSafTree = crumb.isSafTree,
                    sourceLabel = selectedRoot.label,
                    isInternal = selectedRoot.kind == FileRootKind.DOWNLOADED,
                    safTreeUri = crumb.safTreeUri,
                    safDocumentId = crumb.safDocumentId,
                )
            }
        }
        loading = false
    }

    val visibleEntries = remember(entries, searchQuery, sortOrder) {
        val q = searchQuery.trim().lowercase()
        val filtered = if (q.isEmpty()) entries else entries.filter { it.name.lowercase().contains(q) }
        val dirs = filtered.filter { it.isDirectory }
        val files = filtered.filter { !it.isDirectory }
        val sortedDirs = dirs.sortedBy { it.name.lowercase() }
        val sortedFiles = when (sortOrder) {
            FileSortOrder.NEWEST -> files.sortedByDescending { it.lastModified }
            FileSortOrder.NAME -> files.sortedBy { it.name.lowercase() }
            FileSortOrder.SIZE -> files.sortedByDescending { it.sizeBytes }
        }
        sortedDirs + sortedFiles
    }

    val canNavigateUp = selectedRoot.kind != FileRootKind.ALL_PDFS && breadcrumbs.size > 1

    Dialog(
        onDismissRequest = {
            if (canNavigateUp) {
                breadcrumbs.removeAt(breadcrumbs.lastIndex)
            } else {
                onDismiss()
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
        ),
    ) {
        BackHandler(enabled = canNavigateUp) {
            breadcrumbs.removeAt(breadcrumbs.lastIndex)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xB8050811))
                .padding(horizontal = 16.dp, vertical = 18.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 980.dp)
                    .fillMaxHeight(0.92f)
                    .testTag("local_pdf_manager_dialog"),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                tonalElevation = 10.dp,
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // ---- Header ----
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.secondaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Filled.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Local PDF File Manager",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Browse folders and pick PDF notes directly inside StudyTV",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(
                                onClick = { refreshTick += 1 },
                                modifier = Modifier.testTag("file_manager_refresh"),
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Refresh files")
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("file_manager_close"),
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close))
                            }
                        }
                    }

                    // ---- Location / Root Chips ----
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(roots, key = { it.id }) { root ->
                            val selected = root.id == selectedRoot.id
                            val icon = when (root.kind) {
                                FileRootKind.ALL_PDFS -> Icons.Filled.PictureAsPdf
                                FileRootKind.DOWNLOADED -> Icons.Filled.Download
                                FileRootKind.APP_STORAGE -> Icons.Filled.Storage
                                FileRootKind.PUBLIC_DOWNLOADS -> Icons.Filled.Folder
                                FileRootKind.LINKED_FOLDER -> Icons.Filled.FolderOpen
                            }
                            TvPillAction(
                                label = root.label,
                                icon = icon,
                                selected = selected,
                                accentColor = if (root.kind == FileRootKind.ALL_PDFS) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                onClick = { selectedRootId = root.id },
                                testTag = "root_${root.kind.name.lowercase()}",
                            )
                        }
                        item {
                            TvPillAction(
                                label = "Add Folder",
                                icon = Icons.Filled.CreateNewFolder,
                                accentColor = MaterialTheme.colorScheme.secondary,
                                onClick = onAddFolder,
                                testTag = "file_manager_add_folder",
                            )
                        }
                    }

                    // ---- Search, Sort & Breadcrumb Row ----
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Search PDF notes...") },
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("file_manager_search"),
                            )
                            TvPillAction(
                                label = sortOrder.label,
                                icon = Icons.Filled.Sort,
                                onClick = {
                                    val all = FileSortOrder.entries
                                    sortOrder = all[(sortOrder.ordinal + 1) % all.size]
                                },
                                testTag = "file_manager_sort",
                            )
                        }

                        if (selectedRoot.kind != FileRootKind.ALL_PDFS && breadcrumbs.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (canNavigateUp) {
                                    IconButton(
                                        onClick = { breadcrumbs.removeAt(breadcrumbs.lastIndex) },
                                        modifier = Modifier.testTag("file_manager_up"),
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Parent folder",
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                                Text(
                                    text = breadcrumbs.joinToString("  /  ") { it.label },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (selectedRoot.isSafTree) {
                                    OutlinedButton(
                                        onClick = {
                                            val removedUri = selectedRoot.pathOrUri
                                            selectedRootId = "all_pdfs"
                                            onRemoveLinkedFolder(removedUri)
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    ) {
                                        Text("Unlink", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // ---- File & Folder List ----
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        when {
                            loading -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
                                        Text(
                                            text = "Scanning folders for PDFs...",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }

                            visibleEntries.isEmpty() -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.FolderOpen,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(44.dp),
                                        )
                                        Text(
                                            text = if (searchQuery.isNotBlank()) {
                                                "No matching PDF files found."
                                            } else {
                                                "No PDFs found in ${selectedRoot.label} yet."
                                            },
                                            style = MaterialTheme.typography.titleMedium,
                                            textAlign = TextAlign.Center,
                                        )
                                        Text(
                                            text = "Tap Add Folder to link your Downloads, Next Toppers, or USB drive folder once and browse it right here.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.widthIn(max = 420.dp),
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            TvPillAction(
                                                label = "Add Folder",
                                                icon = Icons.Filled.CreateNewFolder,
                                                selected = true,
                                                accentColor = MaterialTheme.colorScheme.secondary,
                                                onClick = onAddFolder,
                                            )
                                            TvPillAction(
                                                label = "System Picker",
                                                icon = Icons.Filled.UploadFile,
                                                onClick = onOpenSystemPicker,
                                            )
                                        }
                                    }
                                }
                            }

                            else -> {
                                val dateFmt = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
                                LazyColumn(
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(
                                        visibleEntries,
                                        key = { "${it.isDirectory}:${it.pathOrUri}" },
                                    ) { entry ->
                                        FileEntryRow(
                                            entry = entry,
                                            dateText = if (entry.lastModified > 0L) dateFmt.format(Date(entry.lastModified)) else "",
                                            onClick = {
                                                if (entry.isDirectory) {
                                                    breadcrumbs.add(
                                                        FolderBreadcrumb(
                                                            label = entry.name,
                                                            pathOrUri = entry.pathOrUri,
                                                            isSafTree = entry.isSafDocument,
                                                            safTreeUri = entry.safTreeUri,
                                                            safDocumentId = entry.safDocumentId,
                                                        ),
                                                    )
                                                } else {
                                                    onSelectEntry(entry)
                                                }
                                            },
                                            onDelete = if (entry.isInternalDownloaded && !entry.isDirectory) {
                                                { pendingDelete = entry }
                                            } else {
                                                null
                                            },
                                            onOpenWith = if (!entry.isDirectory) {
                                                { onOpenWithExternal(entry) }
                                            } else {
                                                null
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // ---- Footer Action Bar ----
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "${visibleEntries.count { !it.isDirectory }} PDF(s)  •  Downloads auto-delete in 48h",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TvPillAction(
                                    label = "PDF Link",
                                    icon = Icons.Filled.Link,
                                    onClick = {
                                        onDismiss()
                                        onOpenPdfUrlDialog()
                                    },
                                    testTag = "file_manager_pdf_link",
                                )
                                TvPillAction(
                                    label = "System Picker",
                                    icon = Icons.Filled.UploadFile,
                                    onClick = onOpenSystemPicker,
                                    testTag = "file_manager_system_picker",
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Delete Downloaded PDF?") },
            text = { Text("Remove \"${target.name}\" from StudyTV storage?") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDelete = null
                        scope.launch {
                            onDeleteInternalPdf(target)
                            refreshTick += 1
                        }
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
                OutlinedButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun FileEntryRow(
    entry: LocalFileEntry,
    dateText: String,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?,
    onOpenWith: (() -> Unit)?,
) {
    TvFocusCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        focusedBorderColor = if (entry.isDirectory) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.secondary
        },
        testTag = "file_entry_${entry.name.take(20).lowercase().replace(' ', '_')}",
    ) { _ ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (entry.isDirectory) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.secondaryContainer,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (entry.isDirectory) Icons.Filled.Folder else Icons.Filled.PictureAsPdf,
                    contentDescription = null,
                    tint = if (entry.isDirectory) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = if (entry.isDirectory) {
                    "Folder • ${entry.sourceLabel}"
                } else {
                    buildList {
                        add(UrlUtils.formatBytes(entry.sizeBytes))
                        if (entry.isInternalDownloaded) {
                            add(PdfDownloader.formatRemainingTtl(entry.lastModified))
                        } else if (dateText.isNotBlank()) {
                            add(dateText)
                        }
                        add(entry.sourceLabel)
                    }.joinToString("  •  ")
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onOpenWith != null) {
                IconButton(
                    onClick = onOpenWith,
                    modifier = Modifier.testTag("file_open_with"),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = stringResource(R.string.cd_open_with),
                        tint = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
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
