package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.KeyEvent
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FilterBAndW
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VerticalSplit
import androidx.compose.material.icons.filled.ViewAgenda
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
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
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
    onToggleFullRender: () -> Unit,
    onToggleThumbnails: () -> Unit,
    onToggleSplit: () -> Unit,
    onRetryRemote: (String) -> Unit,
    onOpenWithExternal: (pathOrUrl: String, title: String) -> Unit,
    onFallbackPageChanged: (pageIndexZeroBased: Int, totalPages: Int) -> Unit = { _, _ -> },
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
                            val sizeProgress = if (state.totalBytes > 0L) {
                                "${UrlUtils.formatBytes(state.bytesDownloaded)} / ${UrlUtils.formatBytes(state.totalBytes)}  •  ${(p * 100).toInt()}%"
                            } else {
                                "${(p * 100).toInt()}%"
                            }
                            Text(
                                text = sizeProgress,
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
                            if (state.bytesDownloaded > 0L) {
                                Text(
                                    text = "${UrlUtils.formatBytes(state.bytesDownloaded)} downloaded",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                            }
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
                                Button(
                                    onClick = { onOpenWithExternal(state.retryUrl, "Open PDF with") },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                    ),
                                ) {
                                    Text(stringResource(R.string.open_with))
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

        is PdfViewerUiState.WebFallback -> {
            PdfWebFallbackPane(
                state = state,
                showSplitButton = showSplitButton,
                isSplitActive = isSplitActive,
                onCycleReadingMode = onCycleReadingMode,
                onToggleFullRender = onToggleFullRender,
                onPickLocalPdf = onPickLocalPdf,
                onToggleSplit = onToggleSplit,
                onOpenWithExternal = onOpenWithExternal,
                onFallbackPageChanged = onFallbackPageChanged,
                modifier = modifier,
            )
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
                    PdfReadingMode.BLACK_WHITE -> {
                        val c = 1.18f
                        val t = (-0.5f * c + 0.5f) * 255f
                        ColorFilter.colorMatrix(
                            ColorMatrix(
                                floatArrayOf(
                                    0.299f * c, 0.587f * c, 0.114f * c, 0f, t,
                                    0.299f * c, 0.587f * c, 0.114f * c, 0f, t,
                                    0.299f * c, 0.587f * c, 0.114f * c, 0f, t,
                                    0f, 0f, 0f, 1f, 0f,
                                ),
                            ),
                        )
                    }
                }
            }

            val readerBg = when (state.readingMode) {
                PdfReadingMode.LIGHT -> Color(0xFF0E1320)
                PdfReadingMode.NIGHT -> DarkPaperBg
                PdfReadingMode.SEPIA -> SepiaTint.copy(alpha = 0.2f)
                PdfReadingMode.BLACK_WHITE -> Color(0xFF0A0D14)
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
                                    PdfReadingMode.BLACK_WHITE -> Icons.Filled.FilterBAndW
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
                            onClick = {
                                onOpenWithExternal(state.note.sourceUri, state.note.title)
                            },
                            modifier = Modifier.testTag("pdf_open_with_button"),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = stringResource(R.string.cd_open_with),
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
                        val clockFormat = remember {
                            SimpleDateFormat("dd MMM  •  hh:mm a", Locale.getDefault())
                        }
                        var currentDateTime by remember {
                            mutableStateOf(clockFormat.format(Date()))
                        }
                        LaunchedEffect(Unit) {
                            while (true) {
                                currentDateTime = clockFormat.format(Date())
                                delay(15_000L)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.testTag("pdf_clock_badge"),
                        ) {
                            Text(
                                text = currentDateTime,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            )
                        }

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

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun PdfWebFallbackPane(
    state: PdfViewerUiState.WebFallback,
    showSplitButton: Boolean,
    isSplitActive: Boolean,
    onCycleReadingMode: () -> Unit,
    onToggleFullRender: () -> Unit,
    onPickLocalPdf: () -> Unit,
    onToggleSplit: () -> Unit,
    onOpenWithExternal: (pathOrUrl: String, title: String) -> Unit,
    onFallbackPageChanged: (pageIndexZeroBased: Int, totalPages: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestPageChanged by rememberUpdatedState(onFallbackPageChanged)
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    val tooLargeForCloudViewer = state.note.fileSizeBytes > 24L * 1024L * 1024L
    // Always default to local streaming HTTP Range PDF.js when a local copy exists,
    // avoiding Google Docs Viewer's 25 MB "The file is too large to preview" error.
    var usePdfJsLocal by remember(state.localFilePath, state.remoteUrl) {
        mutableStateOf(state.localFilePath.isNotBlank() || state.remoteUrl.isNullOrBlank())
    }
    // Unique unguessable token per opened file; same-origin avoids CORS/preflight issues on Fire OS WebView
    val sessionToken = remember(state.localFilePath) { UUID.randomUUID().toString() }
    val virtualPdfUrl = remember(sessionToken) { "https://cdnjs.cloudflare.com/__studytv_pdf__/$sessionToken.pdf" }

    val filterCss = remember(state.readingMode) {
        when (state.readingMode) {
            PdfReadingMode.LIGHT -> "none"
            PdfReadingMode.NIGHT -> "invert(0.92) hue-rotate(180deg)"
            PdfReadingMode.SEPIA -> "sepia(0.35) brightness(0.96)"
            PdfReadingMode.BLACK_WHITE -> "grayscale(1) contrast(1.18)"
        }
    }

    LaunchedEffect(filterCss, webViewRef, isLoading) {
        val wv = webViewRef ?: return@LaunchedEffect
        wv.evaluateJavascript(
            "(function(){var el=document.getElementById('pages')||document.body;if(el)el.style.filter='$filterCss';})();",
            null,
        )
    }

    LaunchedEffect(state.fullRenderMode, webViewRef, isLoading, usePdfJsLocal) {
        if (!usePdfJsLocal) return@LaunchedEffect
        val wv = webViewRef ?: return@LaunchedEffect
        wv.evaluateJavascript(
            "if(window.setFullRenderMode)window.setFullRenderMode(${state.fullRenderMode});",
            null,
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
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
                        text = if (usePdfJsLocal) {
                            val modeTag = if (state.fullRenderMode) "Full PDF" else "Lazy"
                            val themeTag = if (state.readingMode == PdfReadingMode.BLACK_WHITE) " • B&W" else ""
                            "Compatibility Reader • $modeTag$themeTag"
                        } else {
                            "Compatibility Reader (Cloud)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                    )
                }

                IconButton(
                    onClick = onCycleReadingMode,
                    modifier = Modifier.testTag("pdf_fallback_mode_button"),
                ) {
                    Icon(
                        imageVector = when (state.readingMode) {
                            PdfReadingMode.LIGHT -> Icons.Filled.LightMode
                            PdfReadingMode.NIGHT -> Icons.Filled.DarkMode
                            PdfReadingMode.SEPIA -> Icons.Filled.MenuBook
                            PdfReadingMode.BLACK_WHITE -> Icons.Filled.FilterBAndW
                        },
                        contentDescription = "Switch reading theme",
                        tint = MaterialTheme.colorScheme.secondary,
                    )
                }
                if (usePdfJsLocal) {
                    TvPillAction(
                        label = stringResource(
                            if (state.fullRenderMode) R.string.pdf_render_full else R.string.pdf_render_lazy,
                        ),
                        icon = if (state.fullRenderMode) Icons.Filled.AutoStories else Icons.Filled.ViewAgenda,
                        selected = state.fullRenderMode,
                        accentColor = MaterialTheme.colorScheme.primary,
                        onClick = onToggleFullRender,
                        testTag = "pdf_fallback_render_mode_toggle",
                    )
                }
                if (!state.remoteUrl.isNullOrBlank() && !tooLargeForCloudViewer) {
                    IconButton(
                        onClick = {
                            isLoading = true
                            usePdfJsLocal = !usePdfJsLocal
                        },
                        modifier = Modifier.testTag("pdf_fallback_switch_engine"),
                    ) {
                        Icon(
                            Icons.Filled.GridView,
                            contentDescription = "Switch compatibility reader mode",
                        )
                    }
                }
                TvPillAction(
                    label = stringResource(R.string.open_with),
                    icon = Icons.AutoMirrored.Filled.OpenInNew,
                    accentColor = MaterialTheme.colorScheme.secondary,
                    onClick = {
                        val target = state.localFilePath.ifBlank { state.note.sourceUri }
                        onOpenWithExternal(target, state.note.title)
                    },
                    testTag = "pdf_fallback_open_with",
                )
                IconButton(
                    onClick = {
                        isLoading = true
                        val wv = webViewRef
                        if (usePdfJsLocal && wv != null) {
                            wv.loadDataWithBaseURL(
                                "https://cdnjs.cloudflare.com/",
                                buildLocalPdfJsHtml(
                                    pdfUrl = virtualPdfUrl,
                                    sizeLabel = UrlUtils.formatBytes(state.note.fileSizeBytes),
                                    initialFullMode = state.fullRenderMode,
                                    initialPageOneBased = (state.note.lastPage + 1).coerceAtLeast(1),
                                ),
                                "text/html",
                                "UTF-8",
                                null,
                            )
                        } else {
                            wv?.reload()
                        }
                    },
                    modifier = Modifier.testTag("pdf_fallback_reload"),
                ) {
                    Icon(
                        Icons.Filled.Refresh,
                        contentDescription = stringResource(R.string.cd_reload),
                    )
                }
                IconButton(onClick = onPickLocalPdf) {
                    Icon(
                        Icons.Filled.UploadFile,
                        contentDescription = stringResource(R.string.open_local_pdf),
                    )
                }
                if (showSplitButton) {
                    IconButton(onClick = onToggleSplit) {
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

        if (isLoading) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = MaterialTheme.colorScheme.secondary,
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val remote = state.remoteUrl
            val targetModeKey = "${state.localFilePath}|$usePdfJsLocal"
            androidx.compose.runtime.key(targetModeKey) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        val rangeBridge = if (state.localFilePath.isNotBlank()) {
                            PdfRangeBridge(
                                filePath = state.localFilePath,
                                onPageProgress = { pageZeroBased, totalPages ->
                                    latestPageChanged(pageZeroBased, totalPages)
                                },
                            )
                        } else {
                            null
                        }
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            setBackgroundColor(android.graphics.Color.parseColor("#0E1320"))
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND, true)
                            }
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                builtInZoomControls = true
                                displayZoomControls = false
                                setSupportZoom(true)
                                useWideViewPort = true
                                loadWithOverviewMode = true
                                allowFileAccess = false
                                allowContentAccess = false
                                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            }
                            if (rangeBridge != null && usePdfJsLocal) {
                                addJavascriptInterface(rangeBridge, "StudyTvPdfBridge")
                                tag = rangeBridge
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): WebResourceResponse? {
                                    val reqUrl = request?.url ?: return null
                                    val expectedPath = "/__studytv_pdf__/$sessionToken.pdf"
                                    if (!reqUrl.host.equals("cdnjs.cloudflare.com", ignoreCase = true) ||
                                        !reqUrl.scheme.equals("https", ignoreCase = true) ||
                                        reqUrl.path != expectedPath
                                    ) {
                                        return null
                                    }
                                    return serveLocalPdfWithRange(
                                        filePath = state.localFilePath,
                                        request = request,
                                    )
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isLoading = false
                                }

                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: RenderProcessGoneDetail?,
                                ): Boolean {
                                    return true
                                }
                            }
                            webViewRef = this
                            isLoading = true
                            if (!usePdfJsLocal && !remote.isNullOrBlank()) {
                                val encoded = URLEncoder.encode(remote, "UTF-8")
                                loadUrl("https://docs.google.com/gview?embedded=true&url=$encoded")
                            } else {
                                loadDataWithBaseURL(
                                    "https://cdnjs.cloudflare.com/",
                                    buildLocalPdfJsHtml(
                                        pdfUrl = virtualPdfUrl,
                                        sizeLabel = UrlUtils.formatBytes(state.note.fileSizeBytes),
                                        initialFullMode = state.fullRenderMode,
                                        initialPageOneBased = (state.note.lastPage + 1).coerceAtLeast(1),
                                    ),
                                    "text/html",
                                    "UTF-8",
                                    null,
                                )
                            }
                        }
                    },
                    onRelease = { wv ->
                        if (webViewRef === wv) webViewRef = null
                        runCatching {
                            (wv.tag as? PdfRangeBridge)?.close()
                            wv.tag = null
                            wv.removeJavascriptInterface("StudyTvPdfBridge")
                            wv.stopLoading()
                            wv.onPause()
                            wv.webViewClient = WebViewClient()
                            wv.removeAllViews()
                            wv.post { runCatching { wv.destroy() } }
                        }
                    },
                )
            }
        }
    }
}

private const val LOCAL_PDF_CORS_ORIGIN = "https://cdnjs.cloudflare.com"
private val RANGE_HEADER_REGEX = Regex("^bytes=(\\d*)-(\\d*)$", RegexOption.IGNORE_CASE)

/**
 * Streams a single verified local PDF file to WebView's PDF.js engine with full HTTP Range
 * (206 Partial Content) support. Uses constant memory even for 100-200 MB PDFs and keeps
 * allowFileAccess/allowContentAccess disabled.
 */
private fun serveLocalPdfWithRange(
    filePath: String,
    request: WebResourceRequest,
): WebResourceResponse {
    val corsHeaders = mapOf(
        "Access-Control-Allow-Origin" to LOCAL_PDF_CORS_ORIGIN,
        "Access-Control-Allow-Methods" to "GET, HEAD, OPTIONS",
        "Access-Control-Allow-Headers" to "Range, Content-Type",
        "Access-Control-Expose-Headers" to "Accept-Ranges, Content-Range, Content-Length",
        "Access-Control-Max-Age" to "600",
        "Cache-Control" to "no-store",
    )

    if (request.method.equals("OPTIONS", ignoreCase = true)) {
        return WebResourceResponse(
            "text/plain",
            "UTF-8",
            200,
            "OK",
            corsHeaders,
            ByteArrayInputStream(ByteArray(0)),
        )
    }

    val file = File(filePath)
    if (!file.exists() || !file.isFile || !file.canRead()) {
        return WebResourceResponse(
            "text/plain",
            "UTF-8",
            404,
            "Not Found",
            corsHeaders,
            ByteArrayInputStream(ByteArray(0)),
        )
    }

    val fileLength = file.length()
    if (fileLength <= 0L) {
        return WebResourceResponse(
            "text/plain",
            "UTF-8",
            404,
            "Empty File",
            corsHeaders,
            ByteArrayInputStream(ByteArray(0)),
        )
    }

    if (request.method.equals("HEAD", ignoreCase = true)) {
        val headHeaders = corsHeaders + mapOf(
            "Accept-Ranges" to "bytes",
            "Content-Length" to fileLength.toString(),
        )
        return WebResourceResponse(
            "application/pdf",
            null,
            200,
            "OK",
            headHeaders,
            ByteArrayInputStream(ByteArray(0)),
        )
    }

    val rangeHeader = request.requestHeaders?.entries
        ?.firstOrNull { it.key.equals("Range", ignoreCase = true) }
        ?.value
        ?.trim()

    if (!rangeHeader.isNullOrEmpty()) {
        val match = RANGE_HEADER_REGEX.matchEntire(rangeHeader)
        if (match != null) {
            val startStr = match.groupValues[1]
            val endStr = match.groupValues[2]
            val start: Long
            val end: Long
            if (startStr.isEmpty() && endStr.isNotEmpty()) {
                val suffixLen = endStr.toLongOrNull() ?: 0L
                start = (fileLength - suffixLen).coerceAtLeast(0L)
                end = fileLength - 1L
            } else {
                start = startStr.toLongOrNull() ?: 0L
                end = (endStr.toLongOrNull() ?: (fileLength - 1L)).coerceAtMost(fileLength - 1L)
            }

            if (start in 0 until fileLength && start <= end) {
                val contentLength = end - start + 1L
                val rangeHeaders = corsHeaders + mapOf(
                    "Accept-Ranges" to "bytes",
                    "Content-Range" to "bytes $start-$end/$fileLength",
                    "Content-Length" to contentLength.toString(),
                )
                return runCatching {
                    WebResourceResponse(
                        "application/pdf",
                        null,
                        206,
                        "Partial Content",
                        rangeHeaders,
                        BoundedFileInputStream(file, start, contentLength),
                    )
                }.getOrElse {
                    WebResourceResponse(
                        "text/plain",
                        "UTF-8",
                        500,
                        "Read Error",
                        corsHeaders,
                        ByteArrayInputStream(ByteArray(0)),
                    )
                }
            }
            return WebResourceResponse(
                "text/plain",
                "UTF-8",
                416,
                "Range Not Satisfiable",
                corsHeaders + ("Content-Range" to "bytes */$fileLength"),
                ByteArrayInputStream(ByteArray(0)),
            )
        }
    }

    val okHeaders = corsHeaders + mapOf(
        "Accept-Ranges" to "bytes",
        "Content-Length" to fileLength.toString(),
    )
    return runCatching {
        WebResourceResponse(
            "application/pdf",
            null,
            200,
            "OK",
            okHeaders,
            FileInputStream(file),
        )
    }.getOrElse {
        WebResourceResponse(
            "text/plain",
            "UTF-8",
            500,
            "Read Error",
            corsHeaders,
            ByteArrayInputStream(ByteArray(0)),
        )
    }
}

private class BoundedFileInputStream(
    file: File,
    startOffset: Long,
    length: Long,
) : InputStream() {
    private val raf = RandomAccessFile(file, "r").apply { seek(startOffset) }
    private var remaining = length

    override fun read(): Int {
        if (remaining <= 0L) return -1
        val b = raf.read()
        if (b >= 0) remaining -= 1L
        return b
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (remaining <= 0L) return -1
        val toRead = minOf(len.toLong(), remaining).toInt()
        val count = raf.read(b, off, toRead)
        if (count > 0) remaining -= count.toLong()
        return count
    }

    override fun available(): Int = minOf(remaining, Int.MAX_VALUE.toLong()).toInt()

    override fun close() {
        runCatching { raf.close() }
    }
}

/**
 * Direct byte-range bridge bound to ONE specific local PDF file for Fire Stick / Fire OS WebView.
 * Avoids fetch()/CORS/OPTIONS preflight/shouldInterceptRequest failures on Amazon System WebView
 * while keeping allowFileAccess and allowContentAccess disabled and accepting NO file paths from JS.
 */
private class PdfRangeBridge(
    filePath: String,
    private val onPageProgress: (pageIndexZeroBased: Int, totalPages: Int) -> Unit = { _, _ -> },
) {
    private val lock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val file = File(filePath)
    private var raf: RandomAccessFile? = null
    private val cachedLength: Long = if (file.exists() && file.isFile) file.length() else 0L
    private val maxChunkBytes = 512 * 1024 // 512 KB per bridge call
    @Volatile
    private var lastReportedPage: Int = -1
    @Volatile
    private var lastReportedTotal: Int = -1
    @Volatile
    private var closed: Boolean = false

    @JavascriptInterface
    fun getLength(): Long = cachedLength

    @JavascriptInterface
    fun onPageChanged(pageOneBased: Int, totalPages: Int) {
        if (closed || totalPages <= 0) return
        val clampedOneBased = pageOneBased.coerceIn(1, totalPages)
        val zeroBased = clampedOneBased - 1
        if (zeroBased == lastReportedPage && totalPages == lastReportedTotal) return
        lastReportedPage = zeroBased
        lastReportedTotal = totalPages
        mainHandler.post {
            if (!closed) {
                onPageProgress(zeroBased, totalPages)
            }
        }
    }

    @JavascriptInterface
    fun readRangeBase64(begin: Long, end: Long): String {
        if (cachedLength <= 0L || closed) return ""
        synchronized(lock) {
            if (closed) return ""
            return runCatching {
                val safeBegin = begin.coerceIn(0L, cachedLength)
                val safeEnd = end.coerceIn(safeBegin, cachedLength)
                val reqLen = (safeEnd - safeBegin).coerceAtMost(maxChunkBytes.toLong()).toInt()
                if (reqLen <= 0) return@runCatching ""
                val reader = raf ?: RandomAccessFile(file, "r").also { raf = it }
                val buffer = ByteArray(reqLen)
                reader.seek(safeBegin)
                var readTotal = 0
                while (readTotal < reqLen) {
                    val n = reader.read(buffer, readTotal, reqLen - readTotal)
                    if (n <= 0) break
                    readTotal += n
                }
                if (readTotal <= 0) return@runCatching ""
                Base64.encodeToString(buffer, 0, readTotal, Base64.NO_WRAP)
            }.getOrDefault("")
        }
    }

    fun close() {
        closed = true
        synchronized(lock) {
            runCatching { raf?.close() }
            raf = null
        }
    }
}

private fun buildLocalPdfJsHtml(
    pdfUrl: String,
    sizeLabel: String,
    initialFullMode: Boolean = false,
    initialPageOneBased: Int = 1,
): String {
    val safeSize = sizeLabel.replace(Regex("[^0-9A-Za-z .]"), "")
    val safeInitialPage = initialPageOneBased.coerceAtLeast(1)
    return """
<!doctype html>
<html>
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width,initial-scale=1.0,user-scalable=yes"/>
<style>
  html,body{margin:0;padding:0;background:#0E1320;color:#F1F5F9;font-family:sans-serif;}
  #topbar{position:sticky;top:0;z-index:10;display:flex;flex-wrap:wrap;align-items:center;justify-content:center;gap:10px;padding:8px 12px;background:rgba(14,19,32,0.92);border-bottom:1px solid #1E293B;font-size:13px;color:#CBD5E1;}
  #topbar button{background:#1E293B;color:#F1F5F9;border:1px solid #334155;border-radius:8px;padding:6px 12px;font-size:13px;}
  #clock{white-space:nowrap;color:#F59E0B;background:#161E31;border:1px solid #334155;border-radius:8px;padding:5px 10px;font-size:12px;font-weight:600;letter-spacing:0.2px;}
  #pages{display:flex;flex-direction:column;align-items:center;gap:12px;padding:10px 8px 32px;}
  .page-slot{position:relative;display:flex;align-items:center;justify-content:center;background:#161E31;border-radius:6px;box-shadow:0 6px 20px rgba(0,0,0,0.4);overflow:hidden;color:#64748B;font-size:13px;scroll-margin-top:64px;}
  .page-slot canvas{display:block;width:100%;height:100%;background:#ffffff;}
</style>
<script src="https://cdnjs.cloudflare.com/ajax/libs/pdf.js/3.11.174/pdf.min.js"></script>
</head>
<body>
<div id="topbar">
  <span id="clock">--</span>
  <button id="prevBtn" type="button">Prev</button>
  <span id="status">Loading PDF ($safeSize)...</span>
  <button id="nextBtn" type="button">Next</button>
</div>
<div id="pages"></div>
<script>
  (async function() {
    var status = document.getElementById('status');
    var clockEl = document.getElementById('clock');
    var container = document.getElementById('pages');
    var prevBtn = document.getElementById('prevBtn');
    var nextBtn = document.getElementById('nextBtn');

    function updateClock() {
      if (!clockEl) return;
      try {
        var now = new Date();
        var d = now.toLocaleDateString(undefined, { day: '2-digit', month: 'short' });
        var t = now.toLocaleTimeString(undefined, { hour: '2-digit', minute: '2-digit' });
        clockEl.textContent = d + '  •  ' + t;
      } catch (_) {
        clockEl.textContent = new Date().toLocaleString();
      }
    }
    updateClock();
    setInterval(updateClock, 10000);

    var pdfUrl = '$pdfUrl';
    var requestedStartPage = $safeInitialPage;
    var currentPage = requestedStartPage;
    var totalPages = 0;
    var pdfDoc = null;
    var slots = [];
    var renderTasks = {};
    var renderedSet = {};
    var fullRenderEnabled = $initialFullMode;
    var fullRenderRunId = 0;
    var initialRestoreDone = false;
    var manualJumpUntil = 0;
    var lastNotifiedPage = -1;
    var scrollRaf = null;
    var topbarEl = document.getElementById('topbar');

    function updateStatus(extra) {
      if (totalPages > 0) {
        var base = 'Page ' + currentPage + ' / ' + totalPages + '  •  $safeSize';
        status.textContent = extra ? (base + '  •  ' + extra) : base;
      }
    }

    function notifyNativePage(pageNum) {
      if (!initialRestoreDone || !totalPages) return;
      var p = Math.max(1, Math.min(totalPages, Math.floor(pageNum)));
      if (p === lastNotifiedPage) return;
      lastNotifiedPage = p;
      try {
        if (window.StudyTvPdfBridge && typeof window.StudyTvPdfBridge.onPageChanged === 'function') {
          window.StudyTvPdfBridge.onPageChanged(p, totalPages);
        }
      } catch (_) {}
    }

    function setActivePage(pageNum, shouldNotify) {
      if (!totalPages) return;
      var clamped = Math.max(1, Math.min(totalPages, Math.floor(pageNum)));
      if (clamped !== currentPage) {
        currentPage = clamped;
        updateStatus();
      }
      if (shouldNotify) {
        notifyNativePage(clamped);
      }
    }

    function computeVisiblePage() {
      if (!slots.length) return currentPage;
      var topEdge = (topbarEl ? topbarEl.getBoundingClientRect().bottom : 0) + 12;
      var bestPage = currentPage;
      var bestDist = Infinity;
      for (var i = 0; i < slots.length; i++) {
        var r = slots[i].getBoundingClientRect();
        if (r.bottom <= topEdge) continue;
        if (r.top <= topEdge && r.bottom > topEdge) {
          return i + 1;
        }
        var d = Math.abs(r.top - topEdge);
        if (d < bestDist) {
          bestDist = d;
          bestPage = i + 1;
        }
        if (r.top > window.innerHeight + 100) break;
      }
      return bestPage;
    }

    function scrollToPageInstant(pageNum) {
      var el = slots[pageNum - 1];
      if (!el) return;
      var topOffset = topbarEl ? (topbarEl.offsetHeight + 8) : 64;
      var targetY = Math.max(0, el.offsetTop - topOffset);
      try {
        window.scrollTo({ top: targetY, behavior: 'auto' });
      } catch (_) {
        window.scrollTo(0, targetY);
      }
    }

    async function renderAllPagesLoop(runId) {
      if (!pdfDoc) return;
      var start = Math.max(1, Math.min(totalPages, currentPage));
      for (var p = start; p <= totalPages; p++) {
        if (!fullRenderEnabled || runId !== fullRenderRunId) return;
        if (!renderedSet[p]) {
          updateStatus('Rendering ' + p + '/' + totalPages);
          await renderSlot(p);
        }
      }
      for (var q = start - 1; q >= 1; q--) {
        if (!fullRenderEnabled || runId !== fullRenderRunId) return;
        if (!renderedSet[q]) {
          updateStatus('Rendering ' + q + '/' + totalPages);
          await renderSlot(q);
        }
      }
      if (fullRenderEnabled && runId === fullRenderRunId) {
        updateStatus('Full PDF ready');
      }
    }

    window.setFullRenderMode = function(enabled) {
      var next = !!enabled;
      if (fullRenderEnabled === next && !next) return;
      fullRenderEnabled = next;
      fullRenderRunId += 1;
      if (!pdfDoc) return;
      if (fullRenderEnabled) {
        renderAllPagesLoop(fullRenderRunId);
      } else {
        recycleFarPages(currentPage);
        updateStatus('Lazy');
      }
    };

    function jumpTo(pageNum) {
      if (!totalPages) return;
      var target = Math.max(1, Math.min(totalPages, pageNum));
      var dist = Math.abs(target - currentPage);
      manualJumpUntil = Date.now() + 550;
      setActivePage(target, true);
      var el = slots[target - 1];
      if (el) {
        if (dist > 3) {
          scrollToPageInstant(target);
        } else {
          el.scrollIntoView({ behavior: 'smooth', block: 'start' });
        }
      }
      renderSlot(target);
      if (target + 1 <= totalPages) renderSlot(target + 1);
      recycleFarPages(target);
    }

    prevBtn.addEventListener('click', function() { jumpTo(currentPage - 1); });
    nextBtn.addEventListener('click', function() { jumpTo(currentPage + 1); });

    function onScrollCheck() {
      if (!initialRestoreDone || !totalPages) return;
      if (Date.now() < manualJumpUntil) return;
      var visible = computeVisiblePage();
      setActivePage(visible, true);
    }

    window.addEventListener('scroll', function() {
      if (scrollRaf !== null) return;
      scrollRaf = window.requestAnimationFrame(function() {
        scrollRaf = null;
        onScrollCheck();
      });
    }, { passive: true });

    document.addEventListener('visibilitychange', function() {
      if (document.visibilityState === 'hidden' && initialRestoreDone) {
        onScrollCheck();
        notifyNativePage(currentPage);
      }
    });
    window.addEventListener('pagehide', function() {
      if (initialRestoreDone) {
        onScrollCheck();
        notifyNativePage(currentPage);
      }
    });

    async function renderSlot(pageNum) {
      if (!pdfDoc || renderedSet[pageNum] || renderTasks[pageNum]) return;
      var slot = slots[pageNum - 1];
      if (!slot) return;
      try {
        var page = await pdfDoc.getPage(pageNum);
        var maxWidth = Math.max(320, window.innerWidth - 20);
        var vp1 = page.getViewport({ scale: 1 });
        var dpr = Math.min(window.devicePixelRatio || 1, 1.5);
        var cssScale = Math.min(2.0, maxWidth / vp1.width);
        var cssW = Math.round(vp1.width * cssScale);
        var cssH = Math.round(vp1.height * cssScale);
        slot.style.width = cssW + 'px';
        slot.style.height = cssH + 'px';
        var vp = page.getViewport({ scale: cssScale * dpr });
        var canvas = document.createElement('canvas');
        canvas.width = Math.round(vp.width);
        canvas.height = Math.round(vp.height);
        var task = page.render({ canvasContext: canvas.getContext('2d'), viewport: vp });
        renderTasks[pageNum] = task;
        await task.promise;
        delete renderTasks[pageNum];
        slot.innerHTML = '';
        slot.appendChild(canvas);
        renderedSet[pageNum] = true;
      } catch (err) {
        delete renderTasks[pageNum];
      }
    }

    function recycleFarPages(centerPage) {
      if (fullRenderEnabled) return;
      // Keep at most ~5 rendered canvases in memory so 100 MB+ scanned books stay smooth on low-RAM TVs
      var keepDistance = 2;
      for (var p = 1; p <= totalPages; p++) {
        if (Math.abs(p - centerPage) > keepDistance) {
          if (renderTasks[p]) {
            try { renderTasks[p].cancel(); } catch (_) {}
            delete renderTasks[p];
          }
          if (renderedSet[p]) {
            var slot = slots[p - 1];
            if (slot) {
              var c = slot.querySelector('canvas');
              if (c) { c.width = 0; c.height = 0; }
              slot.textContent = 'Page ' + p;
            }
            delete renderedSet[p];
          }
        }
      }
    }

    function decodeBridgeChunk(pos, endPos) {
      var b64 = window.StudyTvPdfBridge.readRangeBase64(pos, endPos);
      if (!b64 || b64.length === 0) return new Uint8Array(0);
      var bin = atob(b64);
      var bytes = new Uint8Array(bin.length);
      for (var i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
      return bytes;
    }

    try {
      if (typeof pdfjsLib === 'undefined') {
        status.textContent = 'PDF reader engine needs internet once to load.';
        return;
      }
      pdfjsLib.GlobalWorkerOptions.workerSrc = 'https://cdnjs.cloudflare.com/ajax/libs/pdf.js/3.11.174/pdf.worker.min.js';
      var loadingTask;
      var hasBridge = (window.StudyTvPdfBridge && typeof window.StudyTvPdfBridge.getLength === 'function');
      if (hasBridge) {
        var fileLen = Number(window.StudyTvPdfBridge.getLength());
        if (fileLen > 0 && fileLen <= 524288) {
          // Small PDF: load in one direct bridge read (zero fetch)
          loadingTask = pdfjsLib.getDocument({ data: decodeBridgeChunk(0, fileLen) });
        } else if (fileLen > 524288 && typeof pdfjsLib.PDFDataRangeTransport === 'function') {
          // Large PDF (up to 1 GB+): read in safe 512 KB native bridge slices, then deliver
          // ONE combined buffer with the EXACT original `begin` offset required by PDF.js 3.x.
          class StudyTvRangeTransport extends pdfjsLib.PDFDataRangeTransport {
            constructor(length) {
              super(length, null);
              this._fileLength = length;
              this._aborted = false;
            }
            abort() {
              this._aborted = true;
            }
            requestDataRange(begin, end) {
              var self = this;
              var exactBegin = begin;
              var start = Math.max(0, Math.floor(begin));
              var limit = Math.min(self._fileLength, Math.floor(end));
              if (limit <= start) return;
              var sliceSize = 524288;
              var chunks = [];
              var totalBytes = 0;

              function pump(pos) {
                if (self._aborted) return;
                if (pos >= limit) {
                  if (totalBytes <= 0) return;
                  var combined;
                  if (chunks.length === 1) {
                    combined = chunks[0];
                  } else {
                    combined = new Uint8Array(totalBytes);
                    var writeOffset = 0;
                    for (var i = 0; i < chunks.length; i++) {
                      combined.set(chunks[i], writeOffset);
                      writeOffset += chunks[i].length;
                    }
                  }
                  try {
                    self.onDataRange(exactBegin, combined);
                  } catch (err) {
                    if (!self._aborted) {
                      status.textContent = 'Could not read PDF bytes: ' + (err && err.message ? err.message : err);
                    }
                  }
                  return;
                }
                var nextEnd = Math.min(limit, pos + sliceSize);
                setTimeout(function() {
                  if (self._aborted) return;
                  try {
                    var bytes = decodeBridgeChunk(pos, nextEnd);
                    if (bytes.length === 0) {
                      pump(limit);
                      return;
                    }
                    chunks.push(bytes);
                    totalBytes += bytes.length;
                    pump(pos + bytes.length);
                  } catch (err) {
                    if (!self._aborted) {
                      status.textContent = 'Could not read PDF bytes: ' + (err && err.message ? err.message : err);
                    }
                  }
                }, 0);
              }
              pump(start);
            }
          }
          var transport = new StudyTvRangeTransport(fileLen);
          loadingTask = pdfjsLib.getDocument({
            length: fileLen,
            range: transport,
            rangeChunkSize: 524288,
            disableRange: false,
            disableAutoFetch: true,
            disableStream: true,
          });
        } else {
          loadingTask = pdfjsLib.getDocument({
            url: pdfUrl,
            rangeChunkSize: 524288,
            disableAutoFetch: true,
            disableStream: true,
          });
        }
      } else {
        loadingTask = pdfjsLib.getDocument({
          url: pdfUrl,
          rangeChunkSize: 524288,
          disableAutoFetch: true,
          disableStream: true,
        });
      }
      pdfDoc = await loadingTask.promise;
      totalPages = pdfDoc.numPages;

      var firstPage = await pdfDoc.getPage(1);
      var maxWidth = Math.max(320, window.innerWidth - 20);
      var vpFirst = firstPage.getViewport({ scale: 1 });
      var estW = Math.round(maxWidth);
      var estH = Math.round((vpFirst.height / Math.max(1, vpFirst.width)) * estW);

      container.innerHTML = '';
      for (var i = 1; i <= totalPages; i++) {
        var slot = document.createElement('div');
        slot.className = 'page-slot';
        slot.dataset.page = String(i);
        slot.style.width = estW + 'px';
        slot.style.height = estH + 'px';
        slot.textContent = 'Page ' + i;
        container.appendChild(slot);
        slots.push(slot);
      }

      var startPage = Math.max(1, Math.min(totalPages, requestedStartPage));
      currentPage = startPage;
      updateStatus();

      if (startPage > 1) {
        scrollToPageInstant(startPage);
      }

      var observer = new IntersectionObserver(function(entries) {
        entries.forEach(function(entry) {
          if (entry.isIntersecting) {
            var p = parseInt(entry.target.dataset.page, 10);
            if (!initialRestoreDone) return;
            renderSlot(p);
            if (p + 1 <= totalPages) renderSlot(p + 1);
            recycleFarPages(currentPage);
          }
        });
      }, { rootMargin: '700px 0px' });

      slots.forEach(function(s) { observer.observe(s); });
      await renderSlot(startPage);
      if (startPage > 1) {
        scrollToPageInstant(startPage);
        window.requestAnimationFrame(function() {
          if (!initialRestoreDone) scrollToPageInstant(startPage);
        });
      }
      if (startPage + 1 <= totalPages) renderSlot(startPage + 1);
      if (startPage - 1 >= 1) renderSlot(startPage - 1);

      setTimeout(function() {
        if (startPage > 1 && !initialRestoreDone) {
          scrollToPageInstant(startPage);
        }
        initialRestoreDone = true;
        currentPage = startPage;
        updateStatus();
        notifyNativePage(startPage);
      }, 300);

      if (fullRenderEnabled) {
        fullRenderRunId += 1;
        renderAllPagesLoop(fullRenderRunId);
      }
    } catch (e) {
      status.textContent = 'Could not render PDF: ' + (e && e.message ? e.message : e);
    }
  })();
</script>
</body>
</html>
""".trimIndent()
}

