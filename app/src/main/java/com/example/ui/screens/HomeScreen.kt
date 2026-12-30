package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VerticalSplit
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.BookmarkEntity
import com.example.data.local.HistoryEntity
import com.example.data.local.PdfNoteEntity
import com.example.data.repository.UrlUtils
import com.example.ui.components.TvFocusCard
import com.example.ui.components.TvPillAction

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    pinnedBookmarks: List<BookmarkEntity>,
    recentHistory: List<HistoryEntity>,
    pdfNotes: List<PdfNoteEntity>,
    onOpenUrl: (String) -> Unit,
    onPickLocalPdf: () -> Unit,
    onOpenPdfUrlDialog: () -> Unit,
    onOpenAddBookmark: () -> Unit,
    onOpenPdfNote: (PdfNoteEntity) -> Unit,
    onOpenSplitView: () -> Unit,
    onViewAllLibrary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var queryText by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        // ---- Atmospheric TV Hero Card + Search Bar ----
        item {
            HeroBannerCard(
                queryText = queryText,
                onQueryChange = { queryText = it },
                onSubmit = {
                    val target = queryText.trim().ifEmpty { "https://nexttoppers.com" }
                    onOpenUrl(target)
                },
                onPickLocalPdf = onPickLocalPdf,
                onOpenPdfUrlDialog = onOpenPdfUrlDialog,
                onOpenSplitView = onOpenSplitView,
            )
        }

        // ---- Quick Launch Pinned Tiles ----
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.section_quick_launch),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "TV Remote Friendly",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    pinnedBookmarks.forEach { bookmark ->
                        QuickLaunchTile(
                            bookmark = bookmark,
                            onClick = { onOpenUrl(bookmark.url) },
                            modifier = Modifier.widthIn(min = 160.dp, max = 230.dp),
                        )
                    }
                    AddBookmarkTile(
                        onClick = onOpenAddBookmark,
                        modifier = Modifier.widthIn(min = 148.dp, max = 190.dp),
                    )
                }
            }
        }

        // ---- Continue Reading PDF Notes ----
        if (pdfNotes.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.section_continue_reading),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        TvPillAction(
                            label = "All Notes",
                            icon = Icons.AutoMirrored.Filled.ArrowForward,
                            onClick = onViewAllLibrary,
                            testTag = "home_all_notes_button",
                        )
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(pdfNotes.take(10), key = { it.id }) { note ->
                            PdfNoteResumeCard(
                                note = note,
                                onClick = { onOpenPdfNote(note) },
                            )
                        }
                    }
                }
            }
        }

        // ---- Recent Lectures & Pages ----
        if (recentHistory.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.section_recent_pages),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        recentHistory.take(5).forEach { item ->
                            RecentHistoryRow(
                                entry = item,
                                onClick = { onOpenUrl(item.url) },
                            )
                        }
                    }
                }
            }
        } else {
            // Friendly getting-started strip for first launch
            item {
                StudyWorkflowHintStrip(
                    onLaunchNextToppers = { onOpenUrl("https://nexttoppers.com") },
                    onPickPdf = onPickLocalPdf,
                )
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroBannerCard(
    queryText: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onPickLocalPdf: () -> Unit,
    onOpenPdfUrlDialog: () -> Unit,
    onOpenSplitView: () -> Unit,
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_hero_study)
    } else {
        null
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp)),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 4.dp,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            AsyncImage(
                model = R.drawable.img_hero_study,
                contentDescription = stringResource(R.string.cd_hero_art),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize(),
            )
            // High-contrast scrim for crisp 10-foot readability over sweeping light ribbons
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xEC090D18),
                                Color(0xCC0B1224),
                                Color(0x66090D18),
                            ),
                        ),
                    ),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AsyncImage(
                        model = R.drawable.ic_launcher_art,
                        contentDescription = stringResource(R.string.cd_app_logo),
                        placeholder = if (LocalInspectionMode.current) painterResource(R.drawable.ic_launcher_art) else null,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Crop,
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = stringResource(R.string.app_tagline),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.hero_title),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.widthIn(max = 580.dp),
                )
                Text(
                    text = stringResource(R.string.hero_subtitle),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.widthIn(max = 560.dp),
                )

                // Prominent Search / URL Input
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = queryText,
                        onValueChange = onQueryChange,
                        placeholder = {
                            Text(
                                stringResource(R.string.search_hint),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color(0xD90E1629),
                            unfocusedContainerColor = Color(0xC20E1629),
                            focusedBorderColor = MaterialTheme.colorScheme.secondary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            focusedTextColor = MaterialTheme.colorScheme.onBackground,
                            unfocusedTextColor = MaterialTheme.colorScheme.onBackground,
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { onSubmit() }),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_url_input"),
                    )
                    Button(
                        onClick = onSubmit,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .heightIn(min = 54.dp)
                            .testTag("home_go_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.go_action),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // Quick TV Actions Row
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TvPillAction(
                        label = "Watch Next Toppers",
                        icon = Icons.Filled.PlayArrow,
                        selected = true,
                        accentColor = MaterialTheme.colorScheme.primary,
                        onClick = { onQueryChange("https://nexttoppers.com"); onSubmit() },
                        testTag = "hero_next_toppers_button",
                    )
                    TvPillAction(
                        label = stringResource(R.string.open_local_pdf),
                        icon = Icons.Filled.UploadFile,
                        accentColor = MaterialTheme.colorScheme.secondary,
                        onClick = onPickLocalPdf,
                        testTag = "hero_open_pdf_button",
                    )
                    TvPillAction(
                        label = stringResource(R.string.paste_pdf_url),
                        icon = Icons.Filled.Link,
                        onClick = onOpenPdfUrlDialog,
                        testTag = "hero_pdf_url_button",
                    )
                    TvPillAction(
                        label = "Lecture + Notes Split",
                        icon = Icons.Filled.VerticalSplit,
                        onClick = onOpenSplitView,
                        testTag = "hero_split_button",
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickLaunchTile(
    bookmark: BookmarkEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (icon, accent) = bookmarkVisuals(bookmark)
    TvFocusCard(
        onClick = onClick,
        modifier = modifier.heightIn(min = 104.dp),
        testTag = "quick_launch_${bookmark.title.lowercase().replace(' ', '_')}",
    ) { isFocused ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = if (isFocused) 0.3f else 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accent.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = bookmark.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        maxLines = 1,
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = bookmark.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = UrlUtils.displayHost(bookmark.url),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun AddBookmarkTile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TvFocusCard(
        onClick = onClick,
        modifier = modifier.heightIn(min = 104.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        testTag = "add_bookmark_tile",
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.add_bookmark),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.add_bookmark),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = "Pin any site",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PdfNoteResumeCard(
    note: PdfNoteEntity,
    onClick: () -> Unit,
) {
    val progress = if (note.totalPages > 0) {
        ((note.lastPage + 1).toFloat() / note.totalPages.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    TvFocusCard(
        onClick = onClick,
        modifier = Modifier.width(236.dp),
        focusedBorderColor = MaterialTheme.colorScheme.secondary,
        testTag = "resume_pdf_${note.id}",
    ) { _ ->
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.PictureAsPdf,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = note.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (note.totalPages > 0) {
                            "Page ${note.lastPage + 1} of ${note.totalPages}"
                        } else {
                            UrlUtils.formatBytes(note.fileSizeBytes)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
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

@Composable
private fun RecentHistoryRow(
    entry: HistoryEntity,
    onClick: () -> Unit,
) {
    TvFocusCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        testTag = "history_row_${entry.id}",
    ) { _ ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.History,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = entry.url,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun StudyWorkflowHintStrip(
    onLaunchNextToppers: () -> Unit,
    onPickPdf: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AsyncImage(
                model = R.drawable.img_empty_pdf,
                contentDescription = stringResource(R.string.cd_empty_pdf_art),
                placeholder = if (LocalInspectionMode.current) painterResource(R.drawable.img_empty_pdf) else null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(96.dp)
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(14.dp)),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Tip for Fire Stick Viewing",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Switch on Cursor Mode in the browser to click video controls easily with your D-pad. Any PDF notes link opens automatically inside the built-in Night/Sepia reader.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvPillAction(
                        label = "Open Next Toppers",
                        icon = Icons.Filled.Public,
                        onClick = onLaunchNextToppers,
                    )
                    TvPillAction(
                        label = "Pick PDF",
                        icon = Icons.Filled.Description,
                        accentColor = MaterialTheme.colorScheme.secondary,
                        onClick = onPickPdf,
                    )
                }
            }
        }
    }
}

@Composable
private fun bookmarkVisuals(bookmark: BookmarkEntity): Pair<ImageVector, Color> {
    val lower = (bookmark.title + " " + bookmark.url).lowercase()
    return when {
        "nexttoppers" in lower && "youtube" !in lower ->
            Icons.Filled.PlayArrow to MaterialTheme.colorScheme.primary
        "youtube" in lower || bookmark.category.equals("Video", ignoreCase = true) ->
            Icons.Filled.VideoLibrary to Color(0xFFFB7185)
        "pdf" in lower || "ncert" in lower ->
            Icons.Filled.MenuBook to MaterialTheme.colorScheme.secondary
        "drive" in lower ->
            Icons.Filled.Description to Color(0xFF34D399)
        else ->
            Icons.Filled.Public to MaterialTheme.colorScheme.primary
    }
}
