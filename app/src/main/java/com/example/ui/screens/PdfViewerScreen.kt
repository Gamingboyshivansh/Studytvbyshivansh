package com.example.ui.screens

import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VerticalSplit
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.PdfNoteEntity
import com.example.data.pdf.PdfDocumentController
import com.example.data.repository.UrlUtils
import com.example.ui.components.GoToPageDialog
import com.example.ui.components.TvFocusCard
import com.example.ui.components.TvPillAction
import com.example.ui.state.PdfReadingMode
import com.example.ui.state.PdfViewerUiState
import com.example.ui.theme.DarkPaperBg
import com.example.ui.theme.SepiaTint

@Composable
fun StudyPdfViewerPane(
    state: PdfViewerUiState,
    savedNotes: List<PdfNoteEntity>,
    pdfController: PdfDocumentController,
    showSplitButton: Boolean,
    isSplitActive: Boolean,
    onPickLocalPdf: () -> Unit,
    onOpenPdfUrlDialog: () -> Unit,
    onOpenSavedNote: (PdfNoteEntity) -> Unit,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onSelectPage: (Int) -> Unit,
    onZoomChange: (Float) -> Unit,
    onRotate: () -> Unit,
    onCycleReadingMode: () -> Unit,
    onToggleThumbnails: () -> Unit,
    onToggleSplit: () -> Unit,
    onRetryRemote: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showGoToDialog by remember { mutableStateOf(false) }

    when (state) {
        PdfViewerUiState.Idle -> {
            PdfEmptyState(
                savedNotes = savedNotes,
                onPickLocalPdf = onPickLocalPdf,
                onOpenPdfUrlDialog = onOpenPdfUrlDialog,
                onOpenSavedNote = onOpenSavedNote,
                modifier = modifier,
            )
        }

        is PdfViewerUiState.Downloading -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.padding(24.dp).widthIn(max = 420.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(44.dp),
                        )
                        Text(
                            text = stringResource(R.string.pdf_downloading),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = UrlUtils.displayHost(state.url),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val p = state.progress
                        if (p != null) {
                            LinearProgressIndicator(
                                progress = { p },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(99.dp)),
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            Text(
                                text = "${(p * 100).toInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(99.dp)),
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                }
            }
        }

        is PdfViewerUiState.Loading -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
                    Text(
                        text = "Opening ${state.title}...",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        is PdfViewerUiState.Error -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.padding(24.dp).widthIn(max = 440.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(44.dp),
                        )
                        Text(
                            text = stringResource(R.string.pdf_error_title),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (state.retryUrl != null) {
                                Button(onClick = { onRetryRemote(state.retryUrl) }) {
                                    Text(stringResource(R.string.retry))
                                }
                            }
                            Button(
                                onClick = onPickLocalPdf,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary,
                                ),
                            ) {
                                Text(stringResource(R.string.open_local_pdf))
                            }
                        }
                    }
                }
            }
        }

        is PdfViewerUiState.Ready -> {
            var containerSize by remember { mutableStateOf(IntSize.Zero) }
            var panX by remember(state.currentPage, state.rotationDegrees) { mutableFloatStateOf(0f) }
            var panY by remember(state.currentPage, state.rotationDegrees) { mutableFloatStateOf(0f) }
            var renderedBitmap by remember { mutableStateOf<Bitmap?>(null) }
            var rendering by remember { mutableStateOf(false) }

            val renderWidth = remember(containerSize.width, state.zoomLevel) {
                val base = if (containerSize.width > 0) containerSize.width else 1080
                (base * state.zoomLevel.coerceAtLeast(1f)).toInt().coerceIn(720, 2200)
            }

            LaunchedEffect(state.note.sourceUri, state.currentPage, renderWidth, state.rotationDegrees) {
                rendering = true
                val bmp = pdfController.renderPage(
                    pageIndex = state.currentPage,
                    targetWidthPx = renderWidth,
                    rotationDegrees = state.rotationDegrees,
                )
                if (bmp != null) renderedBitmap = bmp
                rendering = false
            }

            val paperFilter = remember(state.readingMode) {
                when (state.readingMode) {
                    PdfReadingMode.LIGHT -> null
                    PdfReadingMode.NIGHT -> ColorFilter.colorMatrix(
                        ColorMatrix(
                            floatArrayOf(
                                -0.92f, 0f, 0f, 0f, 240f,
                                0f, -0.92f, 0f, 0f, 240f,
                                0f, 0f, -0.88f, 0f, 246f,
                                0f, 0f, 0f, 1f, 0f,
                            ),
                        ),
                    )
                    PdfReadingMode.SEPIA -> ColorFilter.colorMatrix(
                        ColorMatrix(
                            floatArrayOf(
                                0.96f, 0f, 0f, 0f, 0f,
                                0f, 0.91f, 0f, 0f, 0f,
                                0f, 0f, 0.80f, 0f, 0f,
                                0f, 0f, 0f, 1f, 0f,
                            ),
                        ),
                    )
                }
            }

            val readerBg = when (state.readingMode) {
                PdfReadingMode.LIGHT -> Color(0xFF0E1320)
                PdfReadingMode.NIGHT -> DarkPaperBg
                PdfReadingMode.SEPIA -> SepiaTint.copy(alpha = 0.2f)
            }

            Column(
                modifier = modifier
                    .fillMaxSize()
                    .background(readerBg)
                    .focusable()
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (event.nativeKeyEvent.keyCode) {
                            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                onNextPage()
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_LEFT -> {
                                onPrevPage()
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_UP -> {
                                if (state.zoomLevel > 1.05f) {
                                    panY = (panY + 90f).coerceIn(-900f, 900f)
                                    true
                                } else {
                                    false
                                }
                            }
                            KeyEvent.KEYCODE_DPAD_DOWN -> {
                                if (state.zoomLevel > 1.05f) {
                                    panY = (panY - 90f).coerceIn(-900f, 900f)
                                    true
                                } else {
                                    false
                                }
                            }
                            else -> false
                        }
                    },
            ) {
                // ---- Top PDF Toolbar ----
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            Icons.Filled.PictureAsPdf,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.note.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "Page ${state.currentPage + 1} / ${state.totalPages}  •  ${(state.zoomLevel * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }

                        IconButton(
                            onClick = onCycleReadingMode,
                            modifier = Modifier.testTag("pdf_reading_mode_button"),
                        ) {
                            Icon(
                                imageVector = when (state.readingMode) {
                                    PdfReadingMode.LIGHT -> Icons.Filled.LightMode
                                    PdfReadingMode.NIGHT -> Icons.Filled.DarkMode
                                    PdfReadingMode.SEPIA -> Icons.Filled.MenuBook
                                },
                                contentDescription = "Switch reading theme",
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        IconButton(
                            onClick = onRotate,
                            modifier = Modifier.testTag("pdf_rotate_button"),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.RotateRight,
                                contentDescription = stringResource(R.string.cd_rotate),
                            )
                        }
                        IconButton(
                            onClick = onToggleThumbnails,
                            modifier = Modifier.testTag("pdf_thumbnails_button"),
                        ) {
                            Icon(
                                Icons.Filled.GridView,
                                contentDescription = stringResource(R.string.cd_pages),
                                tint = if (state.showThumbnails) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        IconButton(
                            onClick = onPickLocalPdf,
                            modifier = Modifier.testTag("pdf_open_another_button"),
                        ) {
                            Icon(
                                Icons.Filled.UploadFile,
                                contentDescription = stringResource(R.string.open_local_pdf),
                            )
                        }
                        if (showSplitButton) {
                            IconButton(
                                onClick = onToggleSplit,
                                modifier = Modifier.testTag("pdf_split_button"),
                            ) {
                                Icon(
                                    Icons.Filled.VerticalSplit,
                                    contentDescription = stringResource(R.string.cd_split),
                                    tint = if (isSplitActive) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                // ---- Main Rendered PDF Canvas ----
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .onSizeChanged { containerSize = it }
                        .pointerInput(state.currentPage) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextZoom = (state.zoomLevel * zoom).coerceIn(0.75f, 2.75f)
                                if (zoom != 1f) onZoomChange(nextZoom)
                                if (nextZoom > 1.02f) {
                                    panX = (panX + pan.x).coerceIn(-800f, 800f)
                                    panY = (panY + pan.y).coerceIn(-1200f, 1200f)
                                } else {
                                    panX = 0f
                                    panY = 0f
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Crossfade(
                        targetState = renderedBitmap,
                        label = "pdf_page_fade",
                    ) { bmp ->
                        if (bmp != null && !bmp.isRecycled) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "PDF page ${state.currentPage + 1}",
                                contentScale = ContentScale.Fit,
                                colorFilter = paperFilter,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(10.dp)
                                    .graphicsLayer {
                                        scaleX = state.zoomLevel
                                        scaleY = state.zoomLevel
                                        translationX = panX
                                        translationY = panY
                                    }
                                    .clip(RoundedCornerShape(6.dp)),
                            )
                        }
                    }

                    if (rendering) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(16.dp)
                                .size(24.dp),
                            strokeWidth = 2.5.dp,
                        )
                    }
                }

                // ---- Optional Page Thumbnail Strip ----
                AnimatedVisibility(
                    visible = state.showThumbnails,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items((0 until state.totalPages).toList(), key = { it }) { pageIdx ->
                                PdfThumbnailChip(
                                    pageIndex = pageIdx,
                                    selected = pageIdx == state.currentPage,
                                    pdfController = pdfController,
                                    onClick = { onSelectPage(pageIdx) },
                                )
                            }
                        }
                    }
                }

                // ---- Bottom TV Controls Bar ----
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(
                            onClick = onPrevPage,
                            enabled = state.currentPage > 0,
                            modifier = Modifier.testTag("pdf_prev_page"),
                        ) {
                            Icon(
                                Icons.Filled.ChevronLeft,
                                contentDescription = stringResource(R.string.cd_prev_page),
                            )
                        }

                        Surface(
                            onClick = { showGoToDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.testTag("pdf_page_indicator"),
                        ) {
                            Text(
                                text = "${state.currentPage + 1} / ${state.totalPages}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }

                        IconButton(
                            onClick = onNextPage,
                            enabled = state.currentPage < state.totalPages - 1,
                            modifier = Modifier.testTag("pdf_next_page"),
                        ) {
                            Icon(
                                Icons.Filled.ChevronRight,
                                contentDescription = stringResource(R.string.cd_next_page),
                            )
                        }

                        if (state.totalPages > 1) {
                            Slider(
                                value = state.currentPage.toFloat(),
                                onValueChange = { onSelectPage(it.toInt()) },
                                valueRange = 0f..(state.totalPages - 1).coerceAtLeast(1).toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.secondary,
                                    activeTrackColor = MaterialTheme.colorScheme.secondary,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }

                        IconButton(
                            onClick = {
                                onZoomChange(state.zoomLevel - 0.25f)
                            },
                            modifier = Modifier.testTag("pdf_zoom_out"),
                        ) {
                            Icon(Icons.Filled.ZoomOut, contentDescription = stringResource(R.string.cd_zoom_out))
                        }
                        IconButton(
                            onClick = {
                                panX = 0f
                                panY = 0f
                                onZoomChange(1.0f)
                            },
                            modifier = Modifier.testTag("pdf_fit_width"),
                        ) {
                            Icon(Icons.Filled.FitScreen, contentDescription = stringResource(R.string.cd_fit_width))
                        }
                        IconButton(
                            onClick = {
                                onZoomChange(state.zoomLevel + 0.25f)
                            },
                            modifier = Modifier.testTag("pdf_zoom_in"),
                        ) {
                            Icon(Icons.Filled.ZoomIn, contentDescription = stringResource(R.string.cd_zoom_in))
                        }
                    }
                }
            }

            if (showGoToDialog) {
                GoToPageDialog(
                    currentPage = state.currentPage,
                    totalPages = state.totalPages,
                    onDismiss = { showGoToDialog = false },
                    onGo = { page ->
                        showGoToDialog = false
                        onSelectPage(page)
                    },
                )
            }
        }
    }
}

@Composable
private fun PdfThumbnailChip(
    pageIndex: Int,
    selected: Boolean,
    pdfController: PdfDocumentController,
    onClick: () -> Unit,
) {
    var thumb by remember(pageIndex) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(pageIndex) {
        thumb = pdfController.renderThumbnail(pageIndex)
    }

    Column(
        modifier = Modifier
            .width(66.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(
                width = if (selected) 2.5.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(10.dp),
            )
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val bmp = thumb
        if (bmp != null && !bmp.isRecycled) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Thumbnail page ${pageIndex + 1}",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp)
                    .clip(RoundedCornerShape(6.dp)),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Text("${pageIndex + 1}", style = MaterialTheme.typography.labelSmall)
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = "${pageIndex + 1}",
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PdfEmptyState(
    savedNotes: List<PdfNoteEntity>,
    onPickLocalPdf: () -> Unit,
    onOpenPdfUrlDialog: () -> Unit,
    onOpenSavedNote: (PdfNoteEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AsyncImage(
            model = R.drawable.img_empty_pdf,
            contentDescription = stringResource(R.string.cd_empty_pdf_art),
            placeholder = if (LocalInspectionMode.current) painterResource(R.drawable.img_empty_pdf) else null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .width(196.dp)
                .aspectRatio(4f / 3f)
                .clip(RoundedCornerShape(20.dp)),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.empty_pdf_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.empty_pdf_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 460.dp),
        )
        Spacer(Modifier.height(20.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TvPillAction(
                label = stringResource(R.string.open_local_pdf),
                icon = Icons.Filled.UploadFile,
                selected = true,
                accentColor = MaterialTheme.colorScheme.secondary,
                onClick = onPickLocalPdf,
                testTag = "empty_pick_pdf_button",
            )
            TvPillAction(
                label = stringResource(R.string.paste_pdf_url),
                icon = Icons.Filled.Link,
                onClick = onOpenPdfUrlDialog,
                testTag = "empty_pdf_url_button",
            )
        }

        if (savedNotes.isNotEmpty()) {
            Spacer(Modifier.height(28.dp))
            Text(
                text = "Recent Study Notes",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(10.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                items(savedNotes.take(6), key = { it.id }) { note ->
                    TvFocusCard(
                        onClick = { onOpenSavedNote(note) },
                        modifier = Modifier.width(210.dp),
                        focusedBorderColor = MaterialTheme.colorScheme.secondary,
                    ) { _ ->
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                Icons.Filled.PictureAsPdf,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = note.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Page ${note.lastPage + 1}/${note.totalPages}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
