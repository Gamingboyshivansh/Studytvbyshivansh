package com.example.ui.state

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import coil.Coil
import com.example.StudyTvApplication
import com.example.data.local.BookmarkEntity
import com.example.data.local.HistoryEntity
import com.example.data.local.PdfNoteEntity
import com.example.data.pdf.ExternalPdfLauncher
import com.example.data.pdf.LocalFileBrowser
import com.example.data.pdf.LocalFileEntry
import com.example.data.pdf.PdfDocumentController
import com.example.data.pdf.PdfDownloader
import com.example.data.pdf.PdfOpenResult
import com.example.data.preferences.BrowserSettings
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.SearchEngine
import com.example.data.repository.StudyTvRepository
import com.example.data.repository.UrlUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class AppScreen {
    HOME,
    BROWSER,
    PDF_VIEWER,
    SPLIT_VIEW,
    LIBRARY,
    SETTINGS,
}

enum class LibraryTab {
    BOOKMARKS,
    PDFS,
    HISTORY,
}

enum class PdfReadingMode {
    LIGHT,
    NIGHT,
    SEPIA,
    BLACK_WHITE,
}

data class BrowserUiState(
    val currentUrl: String = "https://nexttoppers.com",
    val pendingLoadUrl: String? = null,
    val pageTitle: String = "Next Toppers",
    val progress: Int = 0,
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isDesktopMode: Boolean = true,
    val isCursorMode: Boolean = false,
    val isFullscreenVideo: Boolean = false,
    val controlsVisible: Boolean = true,
    val textZoomPercent: Int = 100,
    val errorMessage: String? = null,
    val hasActiveSession: Boolean = false,
    val splitRatio: Float = 0.56f,
)

sealed interface PdfViewerUiState {
    data object Idle : PdfViewerUiState
    data class Downloading(
        val url: String,
        val progress: Float?,
        val bytesDownloaded: Long = 0L,
        val totalBytes: Long = -1L,
    ) : PdfViewerUiState
    data class Loading(val title: String) : PdfViewerUiState
    data class Ready(
        val note: PdfNoteEntity,
        val currentPage: Int,
        val totalPages: Int,
        val zoomLevel: Float,
        val rotationDegrees: Int,
        val readingMode: PdfReadingMode,
        val showThumbnails: Boolean = false,
    ) : PdfViewerUiState

    data class WebFallback(
        val note: PdfNoteEntity,
        val localFilePath: String,
        val remoteUrl: String?,
        val reason: String,
        val readingMode: PdfReadingMode = PdfReadingMode.LIGHT,
        val fullRenderMode: Boolean = false,
    ) : PdfViewerUiState

    data class Error(val message: String, val retryUrl: String? = null) : PdfViewerUiState
}

class StudyTvViewModel(
    application: Application,
    private val repository: StudyTvRepository,
    private val settingsRepository: SettingsRepository,
    private val pdfDownloader: PdfDownloader,
) : AndroidViewModel(application) {

    val pdfController = PdfDocumentController(application)
    val fileBrowser = LocalFileBrowser(application)

    private val _screen = MutableStateFlow(AppScreen.HOME)
    val screen: StateFlow<AppScreen> = _screen.asStateFlow()

    private val screenBackStack = ArrayDeque<AppScreen>()

    private val _libraryTab = MutableStateFlow(LibraryTab.BOOKMARKS)
    val libraryTab: StateFlow<LibraryTab> = _libraryTab.asStateFlow()

    private val _browserState = MutableStateFlow(BrowserUiState())
    val browserState: StateFlow<BrowserUiState> = _browserState.asStateFlow()

    private val _pdfState = MutableStateFlow<PdfViewerUiState>(PdfViewerUiState.Idle)
    val pdfState: StateFlow<PdfViewerUiState> = _pdfState.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _reloadNonce = MutableStateFlow(0)
    val reloadNonce: StateFlow<Int> = _reloadNonce.asStateFlow()

    private val _stopNonce = MutableStateFlow(0)
    val stopNonce: StateFlow<Int> = _stopNonce.asStateFlow()

    private val _navBackNonce = MutableStateFlow(0)
    val navBackNonce: StateFlow<Int> = _navBackNonce.asStateFlow()

    private val _navForwardNonce = MutableStateFlow(0)
    val navForwardNonce: StateFlow<Int> = _navForwardNonce.asStateFlow()

    val settings: StateFlow<BrowserSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, BrowserSettings())

    val bookmarks: StateFlow<List<BookmarkEntity>> = repository.allBookmarks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pinnedBookmarks: StateFlow<List<BookmarkEntity>> = repository.pinnedBookmarks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val history: StateFlow<List<HistoryEntity>> = repository.recentHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pdfNotes: StateFlow<List<PdfNoteEntity>> = repository.allPdfNotes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var downloadJob: Job? = null
    private var lastLoggedUrl: String = ""

    init {
        viewModelScope.launch {
            repository.ensureDefaultBookmarks()
        }
        viewModelScope.launch {
            cleanupExpiredDownloadedPdfs()
            // Periodically sweep while the app stays open on Fire TV / Android TV
            while (isActive) {
                delay(15L * 60L * 1000L)
                cleanupExpiredDownloadedPdfs()
            }
        }
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { s ->
                _browserState.update { state ->
                    if (!state.hasActiveSession) {
                        state.copy(
                            currentUrl = s.homeUrl,
                            isDesktopMode = s.desktopModeDefault,
                        )
                    } else {
                        state
                    }
                }
            }
        }
    }

    fun navigateToScreen(target: AppScreen, addToBackStack: Boolean = true) {
        val current = _screen.value
        if (current == target) return
        if (addToBackStack) {
            screenBackStack.addLast(current)
            if (screenBackStack.size > 16) screenBackStack.removeFirst()
        }
        _screen.value = target
    }

    fun goBackScreen(): Boolean {
        return if (screenBackStack.isNotEmpty()) {
            _screen.value = screenBackStack.removeLast()
            true
        } else if (_screen.value != AppScreen.HOME) {
            _screen.value = AppScreen.HOME
            true
        } else {
            false
        }
    }

    fun selectLibraryTab(tab: LibraryTab) {
        _libraryTab.value = tab
    }

    fun openUrlOrSearch(rawInput: String, openInSplit: Boolean = false) {
        val resolved = UrlUtils.resolveInputToUrl(rawInput, settings.value.searchEngine)
        if (settings.value.interceptPdfLinks && UrlUtils.looksLikePdfUrl(resolved)) {
            openRemotePdf(resolved, switchToSplitIfActive = openInSplit || _screen.value == AppScreen.SPLIT_VIEW)
            return
        }
        _browserState.update {
            it.copy(
                currentUrl = resolved,
                pendingLoadUrl = resolved,
                hasActiveSession = true,
                errorMessage = null,
                controlsVisible = true,
            )
        }
        navigateToScreen(if (openInSplit) AppScreen.SPLIT_VIEW else AppScreen.BROWSER)
    }

    fun consumePendingLoadUrl() {
        _browserState.update { it.copy(pendingLoadUrl = null) }
    }

    fun onWebPageStarted(url: String) {
        _browserState.update {
            it.copy(
                currentUrl = url,
                isLoading = true,
                errorMessage = null,
                hasActiveSession = true,
            )
        }
    }

    fun onWebPageFinished(url: String, title: String?) {
        val safeTitle = title?.takeIf { it.isNotBlank() } ?: UrlUtils.displayHost(url)
        _browserState.update {
            it.copy(
                currentUrl = url,
                pageTitle = safeTitle,
                isLoading = false,
                progress = 100,
                hasActiveSession = true,
            )
        }
        if (url != lastLoggedUrl && UrlUtils.isAllowedWebUrl(url)) {
            lastLoggedUrl = url
            viewModelScope.launch {
                repository.recordHistory(safeTitle, url)
            }
        }
    }

    fun onWebProgress(progress: Int) {
        _browserState.update { it.copy(progress = progress, isLoading = progress < 100) }
    }

    fun onWebNavigationState(canGoBack: Boolean, canGoForward: Boolean) {
        _browserState.update { it.copy(canGoBack = canGoBack, canGoForward = canGoForward) }
    }

    fun onWebError(message: String) {
        _browserState.update { it.copy(errorMessage = message, isLoading = false) }
    }

    fun requestWebReload() {
        _browserState.update { it.copy(errorMessage = null) }
        _reloadNonce.update { it + 1 }
    }

    fun requestWebStop() {
        _stopNonce.update { it + 1 }
    }

    fun requestWebBack() {
        _navBackNonce.update { it + 1 }
    }

    fun requestWebForward() {
        _navForwardNonce.update { it + 1 }
    }

    fun toggleDesktopMode() {
        _browserState.update { it.copy(isDesktopMode = !it.isDesktopMode) }
        requestWebReload()
    }

    fun toggleCursorMode() {
        val next = !_browserState.value.isCursorMode
        _browserState.update { it.copy(isCursorMode = next) }
        if (next) {
            postMessage("Cursor Mode on — D-pad moves pointer, OK clicks")
        }
    }

    fun setFullscreenVideo(fullscreen: Boolean) {
        _browserState.update { it.copy(isFullscreenVideo = fullscreen) }
    }

    fun toggleBrowserControls() {
        _browserState.update { it.copy(controlsVisible = !it.controlsVisible) }
    }

    fun setBrowserControlsVisible(visible: Boolean) {
        _browserState.update { it.copy(controlsVisible = visible) }
    }

    fun adjustBrowserZoom(delta: Int) {
        _browserState.update {
            it.copy(textZoomPercent = (it.textZoomPercent + delta).coerceIn(70, 200))
        }
    }

    fun toggleSplitView() {
        if (_screen.value == AppScreen.SPLIT_VIEW) {
            navigateToScreen(AppScreen.BROWSER)
        } else {
            if (!_browserState.value.hasActiveSession) {
                _browserState.update {
                    it.copy(
                        pendingLoadUrl = settings.value.homeUrl,
                        currentUrl = settings.value.homeUrl,
                        hasActiveSession = true,
                    )
                }
            }
            navigateToScreen(AppScreen.SPLIT_VIEW)
        }
    }

    fun adjustSplitRatio(ratio: Float) {
        _browserState.update { it.copy(splitRatio = ratio.coerceIn(0.35f, 0.72f)) }
    }

    // ---- Bookmarks & History ----

    fun toggleCurrentPageBookmark() {
        val state = _browserState.value
        viewModelScope.launch {
            val added = repository.toggleBookmark(state.pageTitle, state.currentUrl)
            postMessage(if (added) "Bookmark pinned" else "Bookmark removed")
        }
    }

    fun saveCustomBookmark(title: String, url: String, isPinned: Boolean, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = repository.saveBookmark(title, url, isPinned)
            if (ok) postMessage("Bookmark saved")
            onResult(ok)
        }
    }

    fun toggleBookmarkPin(bookmark: BookmarkEntity) {
        viewModelScope.launch { repository.togglePin(bookmark) }
    }

    fun deleteBookmark(id: Long) {
        viewModelScope.launch {
            repository.deleteBookmark(id)
            postMessage("Bookmark removed")
        }
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch { repository.deleteHistoryItem(id) }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            postMessage("Browsing history cleared")
        }
    }

    // ---- PDF Viewer ----

    fun openLocalPdfUri(uri: Uri) {
        val context = getApplication<Application>()
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        val (displayName, sizeBytes) = resolveUriMetadata(context, uri)
        val uriString = uri.toString()
        val targetScreen = if (_screen.value == AppScreen.SPLIT_VIEW) AppScreen.SPLIT_VIEW else AppScreen.PDF_VIEWER
        navigateToScreen(targetScreen)
        openPdfSource(
            sourceUri = uriString,
            title = displayName.removeSuffix(".pdf").ifBlank { "Study Notes" },
            remoteUrl = null,
            isInternalFile = false,
            sizeBytes = sizeBytes,
        )
    }

    fun openSavedPdfNote(note: PdfNoteEntity, keepSplit: Boolean = false) {
        val target = if (keepSplit || _screen.value == AppScreen.SPLIT_VIEW) AppScreen.SPLIT_VIEW else AppScreen.PDF_VIEWER
        if (note.isInternalFile) {
            viewModelScope.launch {
                val nowMs = System.currentTimeMillis()
                val file = File(note.sourceUri)
                val lastActive = maxOf(file.lastModified(), note.lastOpenedAt)
                if (!file.exists() || PdfDownloader.isExpired(lastActive, nowMs)) {
                    withContext(Dispatchers.IO) {
                        pdfDownloader.deleteInternalFile(note.sourceUri)
                    }
                    repository.deletePdfNote(note)
                    val remote = note.remoteUrl
                    if (!remote.isNullOrBlank()) {
                        postMessage("PDF expired after 48h — downloading again")
                        openRemotePdf(remote, switchToSplitIfActive = keepSplit)
                    } else {
                        postMessage("This downloaded PDF expired after 48h and was removed")
                    }
                    return@launch
                }
                // Reset 48-hour auto-delete timer on reopen
                withContext(Dispatchers.IO) {
                    pdfDownloader.touchInternalFile(note.sourceUri, nowMs)
                }
                navigateToScreen(target)
                openPdfSource(
                    sourceUri = note.sourceUri,
                    title = note.title,
                    remoteUrl = note.remoteUrl,
                    isInternalFile = true,
                    sizeBytes = note.fileSizeBytes,
                )
            }
            return
        }
        navigateToScreen(target)
        openPdfSource(
            sourceUri = note.sourceUri,
            title = note.title,
            remoteUrl = note.remoteUrl,
            isInternalFile = false,
            sizeBytes = note.fileSizeBytes,
        )
    }

    fun openRemotePdf(
        rawUrl: String,
        contentDisposition: String? = null,
        cookieHeader: String? = null,
        userAgent: String? = null,
        refererHeader: String? = null,
        switchToSplitIfActive: Boolean = false,
    ) {
        val cleanUrl = UrlUtils.normalizeStrictWebUrl(rawUrl)
        if (cleanUrl == null) {
            postMessage("Only valid http or https PDF links can be opened.")
            return
        }

        val targetScreen = if (switchToSplitIfActive || _screen.value == AppScreen.SPLIT_VIEW) {
            AppScreen.SPLIT_VIEW
        } else {
            AppScreen.PDF_VIEWER
        }
        navigateToScreen(targetScreen)

        downloadJob?.cancel()
        downloadJob = viewModelScope.launch {
            cleanupExpiredDownloadedPdfs()
            val nowMs = System.currentTimeMillis()

            // 1. Check Room record for an existing non-expired download of this URL
            val cachedNote = repository.findPdfByRemoteUrl(cleanUrl)
            if (cachedNote != null && cachedNote.isInternalFile) {
                val cachedFile = File(cachedNote.sourceUri)
                val lastActive = maxOf(cachedFile.lastModified(), cachedNote.lastOpenedAt)
                if (cachedFile.exists() && !PdfDownloader.isExpired(lastActive, nowMs)) {
                    withContext(Dispatchers.IO) {
                        pdfDownloader.touchInternalFile(cachedNote.sourceUri, nowMs)
                    }
                    postMessage("Opened saved PDF — 48h delete timer reset")
                    openPdfSource(
                        sourceUri = cachedNote.sourceUri,
                        title = cachedNote.title,
                        remoteUrl = cachedNote.remoteUrl,
                        isInternalFile = true,
                        sizeBytes = if (cachedFile.length() > 0L) cachedFile.length() else cachedNote.fileSizeBytes,
                    )
                    return@launch
                } else {
                    withContext(Dispatchers.IO) {
                        pdfDownloader.deleteInternalFile(cachedNote.sourceUri)
                    }
                    repository.deletePdfNote(cachedNote)
                }
            }

            // 2. Also check internal downloads folder directly by URL hash (prevents duplicate download even if DB entry was removed)
            val diskCached = pdfDownloader.findCachedByUrl(cleanUrl, nowMs)
            if (diskCached != null) {
                postMessage("Opened saved PDF — 48h delete timer reset")
                openPdfSource(
                    sourceUri = diskCached.file.absolutePath,
                    title = diskCached.title,
                    remoteUrl = diskCached.sourceUrl,
                    isInternalFile = true,
                    sizeBytes = diskCached.sizeBytes,
                )
                return@launch
            }

            // 3. Not present locally (or expired & deleted) — download fresh
            _pdfState.value = PdfViewerUiState.Downloading(url = cleanUrl, progress = null)
            val result = pdfDownloader.download(
                rawUrl = cleanUrl,
                contentDisposition = contentDisposition,
                cookieHeader = cookieHeader,
                userAgent = userAgent,
                refererHeader = refererHeader,
                onProgress = { bytesRead, totalBytes ->
                    val pct = if (totalBytes > 0L) {
                        (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                    } else {
                        null
                    }
                    _pdfState.value = PdfViewerUiState.Downloading(
                        url = cleanUrl,
                        progress = pct,
                        bytesDownloaded = bytesRead,
                        totalBytes = totalBytes,
                    )
                },
            )
            result.onSuccess { downloaded ->
                openPdfSource(
                    sourceUri = downloaded.file.absolutePath,
                    title = downloaded.title,
                    remoteUrl = downloaded.sourceUrl,
                    isInternalFile = true,
                    sizeBytes = downloaded.sizeBytes,
                )
            }.onFailure { err ->
                _pdfState.value = PdfViewerUiState.Error(
                    message = err.message ?: "Unable to download PDF document.",
                    retryUrl = cleanUrl,
                )
            }
        }
    }

    private fun openPdfSource(
        sourceUri: String,
        title: String,
        remoteUrl: String?,
        isInternalFile: Boolean,
        sizeBytes: Long,
    ) {
        viewModelScope.launch {
            _pdfState.value = PdfViewerUiState.Loading(title)
            if (isInternalFile) {
                withContext(Dispatchers.IO) {
                    pdfDownloader.touchInternalFile(sourceUri)
                }
            }
            val openResult = pdfController.open(sourceUri)
            openResult.onSuccess { result ->
                val canonicalSource = if (!sourceUri.startsWith("content://")) {
                    withContext(Dispatchers.IO) {
                        runCatching { File(sourceUri).canonicalPath }.getOrNull()
                    }
                } else {
                    null
                }
                val existing = repository.findPdfBySource(sourceUri)
                    ?: canonicalSource?.takeIf { it != sourceUri }?.let { repository.findPdfBySource(it) }
                    ?: remoteUrl?.let { repository.findPdfByRemoteUrl(it) }
                when (result) {
                    is PdfOpenResult.NativeReady -> {
                        val totalPages = result.pageCount
                        val resumePage = (existing?.lastPage ?: 0).coerceIn(0, (totalPages - 1).coerceAtLeast(0))
                        val resumeZoom = (existing?.zoomLevel ?: 1.0f).coerceIn(0.75f, 2.5f)
                        val record = PdfNoteEntity(
                            id = existing?.id ?: 0,
                            title = existing?.title ?: title,
                            sourceUri = sourceUri,
                            remoteUrl = existing?.remoteUrl ?: remoteUrl,
                            isInternalFile = existing?.isInternalFile ?: isInternalFile,
                            fileSizeBytes = if (result.fileSizeBytes > 0L) result.fileSizeBytes else sizeBytes,
                            lastPage = resumePage,
                            totalPages = totalPages,
                            zoomLevel = resumeZoom,
                            lastOpenedAt = System.currentTimeMillis(),
                        )
                        val id = repository.upsertPdfNote(record)
                        val savedNote = if (record.id == 0L) record.copy(id = id) else record
                        _pdfState.value = PdfViewerUiState.Ready(
                            note = savedNote,
                            currentPage = resumePage,
                            totalPages = totalPages,
                            zoomLevel = resumeZoom,
                            rotationDegrees = 0,
                            readingMode = PdfReadingMode.LIGHT,
                        )
                    }

                    is PdfOpenResult.FallbackRequired -> {
                        val savedTotal = existing?.totalPages ?: 0
                        val resumePage = if (savedTotal > 0) {
                            (existing?.lastPage ?: 0).coerceIn(0, savedTotal - 1)
                        } else {
                            (existing?.lastPage ?: 0).coerceAtLeast(0)
                        }
                        val record = PdfNoteEntity(
                            id = existing?.id ?: 0,
                            title = existing?.title ?: title,
                            sourceUri = sourceUri,
                            remoteUrl = existing?.remoteUrl ?: remoteUrl,
                            isInternalFile = existing?.isInternalFile ?: isInternalFile,
                            fileSizeBytes = if (result.fileSizeBytes > 0L) result.fileSizeBytes else sizeBytes,
                            lastPage = resumePage,
                            totalPages = savedTotal,
                            zoomLevel = existing?.zoomLevel ?: 1.0f,
                            lastOpenedAt = System.currentTimeMillis(),
                        )
                        val id = repository.upsertPdfNote(record)
                        val savedNote = if (record.id == 0L) record.copy(id = id) else record
                        postMessage(
                            if (resumePage > 0) {
                                "Resumed at Page ${resumePage + 1}"
                            } else {
                                "Opened in Compatibility PDF Reader"
                            },
                        )
                        _pdfState.value = PdfViewerUiState.WebFallback(
                            note = savedNote,
                            localFilePath = result.localFilePath,
                            remoteUrl = savedNote.remoteUrl,
                            reason = result.reason,
                        )
                    }
                }
            }.onFailure { err ->
                _pdfState.value = PdfViewerUiState.Error(
                    message = err.message ?: "Could not render this PDF file.",
                    retryUrl = remoteUrl,
                )
            }
        }
    }

    fun setPdfPage(pageIndex: Int) {
        val current = _pdfState.value as? PdfViewerUiState.Ready ?: return
        val clamped = pageIndex.coerceIn(0, (current.totalPages - 1).coerceAtLeast(0))
        if (clamped == current.currentPage) return
        _pdfState.value = current.copy(
            note = current.note.copy(lastPage = clamped),
            currentPage = clamped,
        )
        persistPdfProgress(current.note.sourceUri, clamped, current.totalPages, current.zoomLevel)
    }

    fun updateFallbackPdfProgress(pageIndexZeroBased: Int, totalPages: Int) {
        val current = _pdfState.value as? PdfViewerUiState.WebFallback ?: return
        val safeTotal = if (totalPages > 0) totalPages else current.note.totalPages
        val clamped = if (safeTotal > 0) {
            pageIndexZeroBased.coerceIn(0, safeTotal - 1)
        } else {
            pageIndexZeroBased.coerceAtLeast(0)
        }
        if (clamped == current.note.lastPage && safeTotal == current.note.totalPages) return
        val updatedNote = current.note.copy(
            lastPage = clamped,
            totalPages = safeTotal,
        )
        _pdfState.value = current.copy(note = updatedNote)
        persistPdfProgress(updatedNote.sourceUri, clamped, safeTotal, updatedNote.zoomLevel)
    }

    fun nextPdfPage() {
        val current = _pdfState.value as? PdfViewerUiState.Ready ?: return
        setPdfPage(current.currentPage + 1)
    }

    fun prevPdfPage() {
        val current = _pdfState.value as? PdfViewerUiState.Ready ?: return
        setPdfPage(current.currentPage - 1)
    }

    fun setPdfZoom(zoom: Float) {
        val current = _pdfState.value as? PdfViewerUiState.Ready ?: return
        val clamped = zoom.coerceIn(0.75f, 2.75f)
        _pdfState.value = current.copy(zoomLevel = clamped)
        persistPdfProgress(current.note.sourceUri, current.currentPage, current.totalPages, clamped)
    }

    fun rotatePdf() {
        val current = _pdfState.value as? PdfViewerUiState.Ready ?: return
        _pdfState.value = current.copy(rotationDegrees = (current.rotationDegrees + 90) % 360)
    }

    fun cyclePdfReadingMode() {
        fun nextMode(current: PdfReadingMode): PdfReadingMode = when (current) {
            PdfReadingMode.LIGHT -> PdfReadingMode.NIGHT
            PdfReadingMode.NIGHT -> PdfReadingMode.SEPIA
            PdfReadingMode.SEPIA -> PdfReadingMode.BLACK_WHITE
            PdfReadingMode.BLACK_WHITE -> PdfReadingMode.LIGHT
        }
        fun labelFor(mode: PdfReadingMode): String = when (mode) {
            PdfReadingMode.LIGHT -> "Light Mode"
            PdfReadingMode.NIGHT -> "Night Mode"
            PdfReadingMode.SEPIA -> "Sepia Mode"
            PdfReadingMode.BLACK_WHITE -> "Black & White Mode"
        }
        when (val current = _pdfState.value) {
            is PdfViewerUiState.Ready -> {
                val next = nextMode(current.readingMode)
                _pdfState.value = current.copy(readingMode = next)
                postMessage(labelFor(next))
            }
            is PdfViewerUiState.WebFallback -> {
                val next = nextMode(current.readingMode)
                _pdfState.value = current.copy(readingMode = next)
                postMessage(labelFor(next))
            }
            else -> Unit
        }
    }

    fun togglePdfFullRenderMode() {
        val current = _pdfState.value as? PdfViewerUiState.WebFallback ?: return
        val next = !current.fullRenderMode
        _pdfState.value = current.copy(fullRenderMode = next)
        postMessage(
            if (next) "Full PDF rendering on — loading all pages"
            else "Lazy page-by-page mode on — saves memory",
        )
    }

    fun togglePdfThumbnails() {
        val current = _pdfState.value as? PdfViewerUiState.Ready ?: return
        _pdfState.value = current.copy(showThumbnails = !current.showThumbnails)
    }

    fun deletePdfNote(note: PdfNoteEntity) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                if (note.isInternalFile) {
                    pdfDownloader.deleteInternalFile(note.sourceUri)
                }
            }
            val active = _pdfState.value
            val isActiveNote = (active is PdfViewerUiState.Ready && active.note.sourceUri == note.sourceUri) ||
                (active is PdfViewerUiState.WebFallback && active.note.sourceUri == note.sourceUri)
            if (isActiveNote) {
                pdfController.close()
                _pdfState.value = PdfViewerUiState.Idle
            }
            repository.deletePdfNote(note)
            postMessage("Removed from saved PDFs")
        }
    }

    private fun persistPdfProgress(sourceUri: String, page: Int, total: Int, zoom: Float) {
        viewModelScope.launch {
            val nowMs = System.currentTimeMillis()
            val activeNote = when (val state = _pdfState.value) {
                is PdfViewerUiState.Ready -> state.note
                is PdfViewerUiState.WebFallback -> state.note
                else -> null
            }
            if (activeNote?.isInternalFile == true) {
                withContext(Dispatchers.IO) {
                    pdfDownloader.touchInternalFile(sourceUri, nowMs)
                }
            }
            repository.updatePdfProgress(sourceUri, page, total, zoom)
        }
    }

    private suspend fun cleanupExpiredDownloadedPdfs() {
        val nowMs = System.currentTimeMillis()
        val activeSource = when (val state = _pdfState.value) {
            is PdfViewerUiState.Ready -> state.note.sourceUri
            is PdfViewerUiState.WebFallback -> state.note.sourceUri
            else -> null
        }
        val protected = if (activeSource != null) setOf(activeSource) else emptySet()
        val deletedPaths = pdfDownloader.purgeExpiredInternalFiles(
            protectedPaths = protected,
            nowMs = nowMs,
        )
        val deletedSet = deletedPaths.toSet()

        val allNotes = repository.allPdfNotes.first()
        for (note in allNotes) {
            if (!note.isInternalFile) continue
            if (note.sourceUri == activeSource) continue
            val file = File(note.sourceUri)
            val canonical = withContext(Dispatchers.IO) {
                runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
            }
            val missingOrPurged = !file.exists() || canonical in deletedSet
            val expiredByRecord = PdfDownloader.isExpired(
                maxOf(file.lastModified(), note.lastOpenedAt),
                nowMs,
            )
            if (missingOrPurged || expiredByRecord) {
                if (file.exists()) {
                    withContext(Dispatchers.IO) {
                        pdfDownloader.deleteInternalFile(note.sourceUri)
                    }
                }
                repository.deletePdfNote(note)
            }
        }
    }

    fun cleanupExpiredDownloadsNow() {
        viewModelScope.launch {
            cleanupExpiredDownloadedPdfs()
        }
    }

    // ---- Settings ----

    fun updateHomeUrl(rawUrl: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = settingsRepository.setHomeUrl(rawUrl)
            if (ok) postMessage("Home portal updated")
            onResult(ok)
        }
    }

    fun updateSearchEngine(engine: SearchEngine) {
        viewModelScope.launch { settingsRepository.setSearchEngine(engine) }
    }

    fun updateDesktopModeDefault(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setDesktopModeDefault(enabled)
            _browserState.update { it.copy(isDesktopMode = enabled) }
        }
    }

    fun updateCursorSpeed(speed: Float) {
        viewModelScope.launch { settingsRepository.setCursorSpeed(speed) }
    }

    fun updateInterceptPdfLinks(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setInterceptPdfLinks(enabled) }
    }

    fun updateKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setKeepScreenOn(enabled) }
    }

    // ---- In-App Local PDF File Manager ----

    fun openFileManagerEntry(entry: LocalFileEntry) {
        if (entry.isDirectory) return
        val targetScreen = if (_screen.value == AppScreen.SPLIT_VIEW) AppScreen.SPLIT_VIEW else AppScreen.PDF_VIEWER
        navigateToScreen(targetScreen)
        openPdfSource(
            sourceUri = entry.pathOrUri,
            title = entry.name.removeSuffix(".pdf").ifBlank { "Study Notes" },
            remoteUrl = null,
            isInternalFile = entry.isInternalDownloaded,
            sizeBytes = entry.sizeBytes,
        )
    }

    fun addLinkedFolderUri(uri: Uri) {
        val context = getApplication<Application>()
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
        }
        viewModelScope.launch {
            settingsRepository.addLinkedFolder(uri.toString())
            postMessage("Folder linked to StudyTV File Manager")
        }
    }

    fun removeLinkedFolderUri(uriString: String) {
        viewModelScope.launch {
            settingsRepository.removeLinkedFolder(uriString)
            postMessage("Folder unlinked")
        }
    }

    fun openPdfWithExternalApp(sourcePathOrUri: String, title: String = "Open PDF with") {
        viewModelScope.launch {
            val result = ExternalPdfLauncher.openWithChooser(
                context = getApplication<Application>(),
                sourcePathOrUri = sourcePathOrUri,
                title = title,
            )
            result.onFailure { err ->
                postMessage(err.message ?: "No external PDF app available.")
            }
        }
    }

    fun deleteInternalFileEntry(entry: LocalFileEntry) {
        viewModelScope.launch {
            fileBrowser.deleteInternalPdf(entry.pathOrUri)
            val existing = repository.findPdfBySource(entry.pathOrUri)
            if (existing != null) {
                repository.deletePdfNote(existing)
            }
            val active = _pdfState.value
            val isActive = (active is PdfViewerUiState.Ready && active.note.sourceUri == entry.pathOrUri) ||
                (active is PdfViewerUiState.WebFallback && active.note.sourceUri == entry.pathOrUri)
            if (isActive) {
                pdfController.close()
                _pdfState.value = PdfViewerUiState.Idle
            }
            postMessage("Deleted ${entry.name}")
        }
    }

    fun postMessage(message: String) {
        _statusMessage.value = message
    }

    fun clearMessage() {
        _statusMessage.value = null
    }

    private fun resolveUriMetadata(context: Application, uri: Uri): Pair<String, Long> {
        var name = "Study Notes"
        var size = 0L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) cursor.getString(nameIdx)?.let { name = it }
                    if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                }
            }
        }
        return name to size
    }

    /**
     * Releases all heavy in-memory resources (PDF renderer, PDF.js/WebView sessions,
     * thumbnail bitmaps, Coil decoded image cache) when the user leaves the app.
     * Saved bookmarks, history, downloaded PDFs, and reading progress stay intact in Room.
     */
    fun releaseAllMemoryForLeave() {
        // Flush the latest reading position to Room before tearing down the PDF session
        when (val active = _pdfState.value) {
            is PdfViewerUiState.Ready -> {
                persistPdfProgress(
                    sourceUri = active.note.sourceUri,
                    page = active.currentPage,
                    total = active.totalPages,
                    zoom = active.zoomLevel,
                )
            }
            is PdfViewerUiState.WebFallback -> {
                persistPdfProgress(
                    sourceUri = active.note.sourceUri,
                    page = active.note.lastPage,
                    total = active.note.totalPages,
                    zoom = active.note.zoomLevel,
                )
            }
            else -> Unit
        }
        downloadJob?.cancel()
        downloadJob = null
        pdfController.close()
        _pdfState.value = PdfViewerUiState.Idle
        _browserState.update {
            BrowserUiState(
                currentUrl = settings.value.homeUrl,
                isDesktopMode = settings.value.desktopModeDefault,
                hasActiveSession = false,
            )
        }
        screenBackStack.clear()
        _screen.value = AppScreen.HOME
        runCatching {
            Coil.imageLoader(getApplication()).memoryCache?.clear()
        }
        runCatching {
            Runtime.getRuntime().gc()
        }
    }

    fun trimMemoryOnly() {
        pdfController.evictThumbnails()
        runCatching {
            Coil.imageLoader(getApplication()).memoryCache?.clear()
        }
    }

    override fun onCleared() {
        super.onCleared()
        pdfController.close()
        runCatching {
            Coil.imageLoader(getApplication()).memoryCache?.clear()
        }
    }

    companion object {
        fun factory(application: StudyTvApplication): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return StudyTvViewModel(
                        application = application,
                        repository = application.container.repository,
                        settingsRepository = application.container.settingsRepository,
                        pdfDownloader = application.container.pdfDownloader,
                    ) as T
                }
            }
    }
}
