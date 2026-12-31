package com.example

import android.content.ComponentCallbacks2
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.Coil
import com.example.data.repository.UrlUtils
import com.example.ui.components.AddBookmarkDialog
import com.example.ui.components.LocalPdfManagerDialog
import com.example.ui.components.OpenPdfUrlDialog
import com.example.ui.components.StudyTvBottomBar
import com.example.ui.components.StudyTvNavRail
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudyPdfViewerPane
import com.example.ui.screens.StudyWebBrowserPane
import com.example.ui.state.AppScreen
import com.example.ui.state.LibraryTab
import com.example.ui.state.StudyTvViewModel
import com.example.ui.theme.StudyTvTheme

class MainActivity : ComponentActivity() {
    private var viewModelRef: StudyTvViewModel? = null
    @Volatile
    private var suppressAutoClearOnce: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as StudyTvApplication
        val incomingIntent = intent

        setContent {
            StudyTvTheme {
                val vm: StudyTvViewModel = viewModel(factory = StudyTvViewModel.factory(app))
                val settings by vm.settings.collectAsStateWithLifecycle()

                DisposableEffect(vm) {
                    viewModelRef = vm
                    onDispose {
                        if (viewModelRef === vm) {
                            viewModelRef = null
                        }
                    }
                }

                // Keep Fire Stick TV screen awake while watching lectures / reading notes
                DisposableEffect(settings.keepScreenOn) {
                    if (settings.keepScreenOn) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                    onDispose {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }

                // Handle external PDF VIEW intent on cold launch
                LaunchedEffect(incomingIntent?.dataString) {
                    val data = incomingIntent?.data ?: return@LaunchedEffect
                    if (incomingIntent.action == Intent.ACTION_VIEW) {
                        when (data.scheme?.lowercase()) {
                            "content" -> vm.openLocalPdfUri(data)
                            "https", "http" -> {
                                val urlStr = data.toString()
                                if (UrlUtils.looksLikePdfUrl(urlStr)) {
                                    vm.openRemotePdf(urlStr)
                                } else {
                                    vm.openUrlOrSearch(urlStr)
                                }
                            }
                        }
                    }
                }

                StudyTvRootApp(
                    viewModel = vm,
                    onBeforeExternalLaunch = { suppressAutoClearOnce = true },
                    onExternalLaunchFailed = { suppressAutoClearOnce = false },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        suppressAutoClearOnce = false
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && !suppressAutoClearOnce) {
            viewModelRef?.releaseAllMemoryForLeave()
            runCatching {
                Coil.imageLoader(applicationContext).memoryCache?.clear()
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        ) {
            viewModelRef?.trimMemoryOnly()
        }
    }
}

@Composable
private fun StudyTvRootApp(
    viewModel: StudyTvViewModel,
    onBeforeExternalLaunch: () -> Unit,
    onExternalLaunchFailed: () -> Unit,
) {
    val screen by viewModel.screen.collectAsStateWithLifecycle()
    val libraryTab by viewModel.libraryTab.collectAsStateWithLifecycle()
    val browserState by viewModel.browserState.collectAsStateWithLifecycle()
    val pdfState by viewModel.pdfState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val pinnedBookmarks by viewModel.pinnedBookmarks.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val pdfNotes by viewModel.pdfNotes.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    val reloadNonce by viewModel.reloadNonce.collectAsStateWithLifecycle()
    val stopNonce by viewModel.stopNonce.collectAsStateWithLifecycle()
    val navBackNonce by viewModel.navBackNonce.collectAsStateWithLifecycle()
    val navForwardNonce by viewModel.navForwardNonce.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showAddBookmarkDialog by remember { mutableStateOf(false) }
    var showOpenPdfUrlDialog by remember { mutableStateOf(false) }
    var showLocalFileManager by remember { mutableStateOf(false) }

    val isCurrentPageBookmarked = remember(bookmarks, browserState.currentUrl) {
        bookmarks.any { it.url == browserState.currentUrl }
    }

    // Zero-permission SAF PDF picker (available as fallback inside in-app file manager)
    val openPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            showLocalFileManager = false
            viewModel.openLocalPdfUri(uri)
        }
    }

    // Zero-permission SAF Folder Tree linker so users can permanently browse Downloads / USB folders inside StudyTV
    val openFolderTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            viewModel.addLinkedFolderUri(uri)
        }
    }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearMessage()
    }

    // Fire Stick remote Back handling across secondary screens
    BackHandler(enabled = screen != AppScreen.HOME) {
        when (screen) {
            AppScreen.BROWSER -> {
                if (browserState.isCursorMode) {
                    viewModel.toggleCursorMode()
                } else if (browserState.canGoBack) {
                    viewModel.requestWebBack()
                } else {
                    viewModel.goBackScreen()
                }
            }
            else -> viewModel.goBackScreen()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background),
        ) {
            val isWideLayout = maxWidth >= 680.dp
            val hideChrome = browserState.isFullscreenVideo &&
                (screen == AppScreen.BROWSER || screen == AppScreen.SPLIT_VIEW)

            Row(modifier = Modifier.fillMaxSize()) {
                // Wide / Fire Stick TV landscape side rail
                if (isWideLayout && !hideChrome) {
                    StudyTvNavRail(
                        currentScreen = screen,
                        onSelect = { viewModel.navigateToScreen(it) },
                    )
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when (screen) {
                            AppScreen.HOME -> {
                                HomeScreen(
                                    pinnedBookmarks = pinnedBookmarks,
                                    recentHistory = history,
                                    pdfNotes = pdfNotes,
                                    onOpenUrl = { viewModel.openUrlOrSearch(it) },
                                    onPickLocalPdf = { showLocalFileManager = true },
                                    onOpenPdfUrlDialog = { showOpenPdfUrlDialog = true },
                                    onOpenAddBookmark = { showAddBookmarkDialog = true },
                                    onOpenPdfNote = { viewModel.openSavedPdfNote(it) },
                                    onOpenSplitView = { viewModel.toggleSplitView() },
                                    onViewAllLibrary = {
                                        viewModel.selectLibraryTab(LibraryTab.PDFS)
                                        viewModel.navigateToScreen(AppScreen.LIBRARY)
                                    },
                                )
                            }

                            AppScreen.BROWSER, AppScreen.SPLIT_VIEW -> {
                                val isSplit = screen == AppScreen.SPLIT_VIEW
                                val browserContent: @Composable (Modifier) -> Unit = { paneModifier ->
                                    StudyWebBrowserPane(
                                        state = browserState,
                                        isBookmarked = isCurrentPageBookmarked,
                                        interceptPdfLinks = settings.interceptPdfLinks,
                                        cursorSpeed = settings.cursorSpeed,
                                        reloadNonce = reloadNonce,
                                        stopNonce = stopNonce,
                                        navBackNonce = navBackNonce,
                                        navForwardNonce = navForwardNonce,
                                        showSplitButton = true,
                                        isSplitActive = isSplit,
                                        onPendingLoadConsumed = viewModel::consumePendingLoadUrl,
                                        onPageStarted = viewModel::onWebPageStarted,
                                        onPageFinished = viewModel::onWebPageFinished,
                                        onProgress = viewModel::onWebProgress,
                                        onNavState = viewModel::onWebNavigationState,
                                        onError = viewModel::onWebError,
                                        onSubmitUrl = { viewModel.openUrlOrSearch(it, openInSplit = isSplit) },
                                        onBack = viewModel::requestWebBack,
                                        onForward = viewModel::requestWebForward,
                                        onReload = viewModel::requestWebReload,
                                        onStop = viewModel::requestWebStop,
                                        onHome = { viewModel.navigateToScreen(AppScreen.HOME) },
                                        onToggleBookmark = viewModel::toggleCurrentPageBookmark,
                                        onToggleCursor = viewModel::toggleCursorMode,
                                        onToggleDesktop = viewModel::toggleDesktopMode,
                                        onAdjustZoom = viewModel::adjustBrowserZoom,
                                        onToggleSplit = viewModel::toggleSplitView,
                                        onToggleControls = viewModel::toggleBrowserControls,
                                        onFullscreenChanged = viewModel::setFullscreenVideo,
                                        onInterceptPdf = { url, cd, cookie, ua ->
                                            viewModel.openRemotePdf(
                                                rawUrl = url,
                                                contentDisposition = cd,
                                                cookieHeader = cookie,
                                                userAgent = ua,
                                                refererHeader = browserState.currentUrl,
                                                switchToSplitIfActive = isSplit,
                                            )
                                        },
                                        onBlockedSchemeNotice = viewModel::postMessage,
                                        modifier = paneModifier,
                                    )
                                }

                                val pdfSplitContent: @Composable (Modifier) -> Unit = { paneModifier ->
                                    StudyPdfViewerPane(
                                        state = pdfState,
                                        savedNotes = pdfNotes,
                                        pdfController = viewModel.pdfController,
                                        showSplitButton = true,
                                        isSplitActive = true,
                                        onPickLocalPdf = { showLocalFileManager = true },
                                        onOpenPdfUrlDialog = { showOpenPdfUrlDialog = true },
                                        onOpenSavedNote = { viewModel.openSavedPdfNote(it, keepSplit = true) },
                                        onPrevPage = viewModel::prevPdfPage,
                                        onNextPage = viewModel::nextPdfPage,
                                        onSelectPage = viewModel::setPdfPage,
                                        onZoomChange = viewModel::setPdfZoom,
                                        onRotate = viewModel::rotatePdf,
                                        onCycleReadingMode = viewModel::cyclePdfReadingMode,
                                        onToggleFullRender = viewModel::togglePdfFullRenderMode,
                                        onToggleThumbnails = viewModel::togglePdfThumbnails,
                                        onToggleSplit = viewModel::toggleSplitView,
                                        onRetryRemote = {
                                            viewModel.openRemotePdf(it, switchToSplitIfActive = true)
                                        },
                                        onOpenWithExternal = { uri, title ->
                                            onBeforeExternalLaunch()
                                            viewModel.openPdfWithExternalApp(uri, title)
                                        },
                                        onFallbackPageChanged = viewModel::updateFallbackPdfProgress,
                                        modifier = paneModifier,
                                    )
                                }

                                if (isWideLayout) {
                                    Row(modifier = Modifier.fillMaxSize()) {
                                        browserContent(
                                            Modifier.weight(if (isSplit) browserState.splitRatio else 1f),
                                        )
                                        if (isSplit) {
                                            VerticalDivider(
                                                thickness = 2.dp,
                                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                            )
                                            pdfSplitContent(
                                                Modifier.weight(1f - browserState.splitRatio),
                                            )
                                        }
                                    }
                                } else {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        browserContent(
                                            Modifier.weight(if (isSplit) 0.48f else 1f),
                                        )
                                        if (isSplit) {
                                            HorizontalDivider(
                                                thickness = 2.dp,
                                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                            )
                                            pdfSplitContent(
                                                Modifier.weight(0.52f),
                                            )
                                        }
                                    }
                                }
                            }

                            AppScreen.PDF_VIEWER -> {
                                StudyPdfViewerPane(
                                    state = pdfState,
                                    savedNotes = pdfNotes,
                                    pdfController = viewModel.pdfController,
                                    showSplitButton = true,
                                    isSplitActive = false,
                                    onPickLocalPdf = { showLocalFileManager = true },
                                    onOpenPdfUrlDialog = { showOpenPdfUrlDialog = true },
                                    onOpenSavedNote = { viewModel.openSavedPdfNote(it) },
                                    onPrevPage = viewModel::prevPdfPage,
                                    onNextPage = viewModel::nextPdfPage,
                                    onSelectPage = viewModel::setPdfPage,
                                    onZoomChange = viewModel::setPdfZoom,
                                    onRotate = viewModel::rotatePdf,
                                    onCycleReadingMode = viewModel::cyclePdfReadingMode,
                                    onToggleFullRender = viewModel::togglePdfFullRenderMode,
                                    onToggleThumbnails = viewModel::togglePdfThumbnails,
                                    onToggleSplit = viewModel::toggleSplitView,
                                    onRetryRemote = { viewModel.openRemotePdf(it) },
                                    onOpenWithExternal = { uri, title ->
                                        onBeforeExternalLaunch()
                                        viewModel.openPdfWithExternalApp(uri, title)
                                    },
                                    onFallbackPageChanged = viewModel::updateFallbackPdfProgress,
                                )
                            }

                            AppScreen.LIBRARY -> {
                                LibraryScreen(
                                    activeTab = libraryTab,
                                    bookmarks = bookmarks,
                                    pdfNotes = pdfNotes,
                                    history = history,
                                    onSelectTab = viewModel::selectLibraryTab,
                                    onOpenUrl = { viewModel.openUrlOrSearch(it) },
                                    onOpenAddBookmark = { showAddBookmarkDialog = true },
                                    onTogglePin = viewModel::toggleBookmarkPin,
                                    onDeleteBookmark = viewModel::deleteBookmark,
                                    onPickLocalPdf = { showLocalFileManager = true },
                                    onOpenPdfNote = { viewModel.openSavedPdfNote(it) },
                                    onDeletePdfNote = viewModel::deletePdfNote,
                                    onDeleteHistoryItem = viewModel::deleteHistoryItem,
                                    onClearHistory = viewModel::clearHistory,
                                )
                            }

                            AppScreen.SETTINGS -> {
                                SettingsScreen(
                                    settings = settings,
                                    onSaveHomeUrl = viewModel::updateHomeUrl,
                                    onSelectSearchEngine = viewModel::updateSearchEngine,
                                    onToggleDesktopMode = viewModel::updateDesktopModeDefault,
                                    onCursorSpeedChange = viewModel::updateCursorSpeed,
                                    onToggleInterceptPdf = viewModel::updateInterceptPdfLinks,
                                    onToggleKeepScreenOn = viewModel::updateKeepScreenOn,
                                    onPostMessage = viewModel::postMessage,
                                )
                            }
                        }
                    }

                    // Compact / Portrait bottom navigation bar
                    if (!isWideLayout && !hideChrome) {
                        StudyTvBottomBar(
                            currentScreen = screen,
                            onSelect = { viewModel.navigateToScreen(it) },
                        )
                    }
                }
            }
        }
    }

    if (showAddBookmarkDialog) {
        AddBookmarkDialog(
            initialTitle = if (screen == AppScreen.BROWSER) browserState.pageTitle else "",
            initialUrl = if (screen == AppScreen.BROWSER) browserState.currentUrl else "",
            onDismiss = { showAddBookmarkDialog = false },
            onSave = { title, url, pinned ->
                viewModel.saveCustomBookmark(title, url, pinned) { ok ->
                    if (ok) {
                        showAddBookmarkDialog = false
                    } else {
                        viewModel.postMessage("Please enter a valid http or https address.")
                    }
                }
            },
        )
    }

    if (showOpenPdfUrlDialog) {
        OpenPdfUrlDialog(
            onDismiss = { showOpenPdfUrlDialog = false },
            onOpen = { rawUrl ->
                showOpenPdfUrlDialog = false
                viewModel.openRemotePdf(rawUrl)
            },
        )
    }

    if (showLocalFileManager) {
        LocalPdfManagerDialog(
            fileBrowser = viewModel.fileBrowser,
            linkedFolderUris = settings.linkedFolderUris,
            onDismiss = { showLocalFileManager = false },
            onSelectEntry = { entry ->
                showLocalFileManager = false
                viewModel.openFileManagerEntry(entry)
            },
            onAddFolder = {
                onBeforeExternalLaunch()
                runCatching { openFolderTreeLauncher.launch(null) }
                    .onFailure {
                        onExternalLaunchFailed()
                        viewModel.postMessage("Folder picker is unavailable on this device.")
                    }
            },
            onRemoveLinkedFolder = { uri -> viewModel.removeLinkedFolderUri(uri) },
            onOpenSystemPicker = {
                onBeforeExternalLaunch()
                runCatching { openPdfLauncher.launch(arrayOf("application/pdf")) }
                    .onFailure {
                        onExternalLaunchFailed()
                        viewModel.postMessage("System file picker is unavailable on this device.")
                    }
            },
            onOpenPdfUrlDialog = { showOpenPdfUrlDialog = true },
            onDeleteInternalPdf = { entry -> viewModel.deleteInternalFileEntry(entry) },
            onOpenWithExternal = { entry ->
                onBeforeExternalLaunch()
                viewModel.openPdfWithExternalApp(entry.pathOrUri, entry.name)
            },
        )
    }
}
