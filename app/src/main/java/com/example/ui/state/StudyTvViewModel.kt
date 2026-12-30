package com.example.ui.state

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.StudyTvApplication
import com.example.data.local.BookmarkEntity
import com.example.data.local.HistoryEntity
import com.example.data.local.PdfNoteEntity
import com.example.data.pdf.PdfDocumentController
import com.example.data.pdf.PdfDownloader
import com.example.data.preferences.BrowserSettings
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.SearchEngine
import com.example.data.repository.StudyTvRepository
import com.example.data.repository.UrlUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    data class Downloading(val url: String, val progress: Float?) : PdfViewerUiState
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

    data class Error(val message: String, val retryUrl: String? = null) : PdfViewerUiState
}

class StudyTvViewModel(
    application: Application,
    private val repository: StudyTvRepository,
    private val settingsRepository: SettingsRepository,
    private val pdfDownloader: PdfDownloader,
) : AndroidViewModel(application) {

    val pdfController = PdfDocumentController(application)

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
        navigateToScreen(target)
        openPdfSource(
            sourceUri = note.sourceUri,
            title = note.title,
            remoteUrl = note.remoteUrl,
            isInternalFile = note.isInternalFile,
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
            val cached = repository.findPdfByRemoteUrl(cleanUrl)
            if (cached != null && java.io.File(cached.sourceUri).exists()) {
                openPdfSource(
                    sourceUri = cached.sourceUri,
                    title = cached.title,
                    remoteUrl = cached.remoteUrl,
                    isInternalFile = true,
                    sizeBytes = cached.fileSizeBytes,
                )
                return@launch
            }

            _pdfState.value = PdfViewerUiState.Downloading(url = cleanUrl, progress = null)
            val result = pdfDownloader.download(
                rawUrl = cleanUrl,
                contentDisposition = contentDisposition,
                cookieHeader = cookieHeader,
                userAgent = userAgent,
                refererHeader = refererHeader,
                onProgress = { progress ->
                    _pdfState.value = PdfViewerUiState.Downloading(url = cleanUrl, progress = progress)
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
            val openResult = pdfController.open(sourceUri)
            openResult.onSuccess { totalPages ->
                val existing = repository.findPdfBySource(sourceUri)
                val resumePage = (existing?.lastPage ?: 0).coerceIn(0, (totalPages - 1).coerceAtLeast(0))
                val resumeZoom = (existing?.zoomLevel ?: 1.0f).coerceIn(0.75f, 2.5f)
                val record = PdfNoteEntity(
                    id = existing?.id ?: 0,
                    title = existing?.title ?: title,
                    sourceUri = sourceUri,
                    remoteUrl = existing?.remoteUrl ?: remoteUrl,
                    isInternalFile = existing?.isInternalFile ?: isInternalFile,
                    fileSizeBytes = if (sizeBytes > 0L) sizeBytes else existing?.fileSizeBytes ?: 0L,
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
        _pdfState.value = current.copy(currentPage = clamped)
        persistPdfProgress(current.note.sourceUri, clamped, current.totalPages, current.zoomLevel)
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
        val current = _pdfState.value as? PdfViewerUiState.Ready ?: return
        val next = when (current.readingMode) {
            PdfReadingMode.LIGHT -> PdfReadingMode.NIGHT
            PdfReadingMode.NIGHT -> PdfReadingMode.SEPIA
            PdfReadingMode.SEPIA -> PdfReadingMode.LIGHT
        }
        _pdfState.value = current.copy(readingMode = next)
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
            if (active is PdfViewerUiState.Ready && active.note.sourceUri == note.sourceUri) {
                pdfController.close()
                _pdfState.value = PdfViewerUiState.Idle
            }
            repository.deletePdfNote(note)
            postMessage("Removed from saved PDFs")
        }
    }

    private fun persistPdfProgress(sourceUri: String, page: Int, total: Int, zoom: Float) {
        viewModelScope.launch {
            repository.updatePdfProgress(sourceUri, page, total, zoom)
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

    override fun onCleared() {
        super.onCleared()
        pdfController.close()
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
