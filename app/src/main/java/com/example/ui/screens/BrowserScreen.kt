package com.example.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ProgressBar
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.VerticalSplit
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.repository.UrlUtils
import com.example.ui.state.BrowserUiState
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.WarmAmber

private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
private const val MOBILE_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 13; TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun StudyWebBrowserPane(
    state: BrowserUiState,
    isBookmarked: Boolean,
    interceptPdfLinks: Boolean,
    cursorSpeed: Float,
    reloadNonce: Int,
    stopNonce: Int,
    navBackNonce: Int,
    navForwardNonce: Int,
    showSplitButton: Boolean,
    isSplitActive: Boolean,
    onPendingLoadConsumed: () -> Unit,
    onPageStarted: (String) -> Unit,
    onPageFinished: (String, String?) -> Unit,
    onProgress: (Int) -> Unit,
    onNavState: (Boolean, Boolean) -> Unit,
    onError: (String) -> Unit,
    onSubmitUrl: (String) -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReload: () -> Unit,
    onStop: () -> Unit,
    onHome: () -> Unit,
    onToggleBookmark: () -> Unit,
    onToggleCursor: () -> Unit,
    onToggleDesktop: () -> Unit,
    onAdjustZoom: (Int) -> Unit,
    onToggleSplit: () -> Unit,
    onToggleControls: () -> Unit,
    onFullscreenChanged: (Boolean) -> Unit,
    onInterceptPdf: (url: String, contentDisposition: String?, cookie: String?, ua: String?) -> Unit,
    onBlockedSchemeNotice: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var customVideoView by remember { mutableStateOf<View?>(null) }
    var customViewContainer by remember { mutableStateOf<FrameLayout?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    fun exitFullscreenVideo(notifyCallback: Boolean) {
        val container = customViewContainer
        val video = customVideoView
        val cb = customViewCallback
        customViewContainer = null
        customVideoView = null
        customViewCallback = null

        runCatching {
            if (video != null) {
                (video.parent as? ViewGroup)?.removeView(video)
            }
            if (container != null) {
                container.removeAllViews()
                (container.parent as? ViewGroup)?.removeView(container)
            }
        }
        activity?.window?.let { win ->
            WindowInsetsControllerCompat(win, win.decorView).show(WindowInsetsCompat.Type.systemBars())
        }
        if (notifyCallback) {
            runCatching { cb?.onCustomViewHidden() }
        }
        onFullscreenChanged(false)
    }

    fun enterFullscreenVideo(view: View, callback: WebChromeClient.CustomViewCallback?) {
        if (customVideoView != null) {
            exitFullscreenVideo(notifyCallback = true)
        }
        customVideoView = view
        customViewCallback = callback

        val hostActivity = activity
        val decor = hostActivity?.window?.decorView as? ViewGroup
        if (hostActivity != null && decor != null) {
            val density = hostActivity.resources.displayMetrics.density
            val container = FrameLayout(hostActivity).apply {
                setBackgroundColor(android.graphics.Color.BLACK)
                isFocusable = true
                isFocusableInTouchMode = true
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                setOnKeyListener { _, keyCode, event ->
                    if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                        exitFullscreenVideo(notifyCallback = true)
                        true
                    } else {
                        false
                    }
                }
            }
            (view.parent as? ViewGroup)?.removeView(view)
            container.addView(
                view,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Gravity.CENTER,
                ),
            )
            val exitSizePx = (48 * density).toInt()
            val exitMarginPx = (16 * density).toInt()
            val exitButton = ImageButton(hostActivity).apply {
                setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
                setColorFilter(android.graphics.Color.WHITE)
                contentDescription = hostActivity.getString(R.string.cd_fullscreen)
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(android.graphics.Color.argb(150, 0, 0, 0))
                }
                setOnClickListener { exitFullscreenVideo(notifyCallback = true) }
                layoutParams = FrameLayout.LayoutParams(exitSizePx, exitSizePx, Gravity.TOP or Gravity.END).apply {
                    setMargins(exitMarginPx, exitMarginPx, exitMarginPx, exitMarginPx)
                }
            }
            container.addView(exitButton)
            decor.addView(container)
            container.requestFocus()
            hostActivity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            WindowInsetsControllerCompat(hostActivity.window, decor).apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
            customViewContainer = container
        }
        onFullscreenChanged(true)
    }

    var editingUrl by remember { mutableStateOf(false) }
    var urlDraft by remember(state.currentUrl) { mutableStateOf(state.currentUrl) }

    // Virtual Fire Stick cursor coordinates inside the WebView container
    var webBoxSize by remember { mutableStateOf(IntSize.Zero) }
    var cursorX by remember { mutableFloatStateOf(300f) }
    var cursorY by remember { mutableFloatStateOf(220f) }
    val cursorFocusRequester = remember { FocusRequester() }

    // Safe recovery key when Chromium's renderer process terminates under memory pressure
    var rendererGeneration by remember { mutableIntStateOf(0) }
    var lastCrashTimeMs by remember { mutableStateOf(0L) }
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(state.isCursorMode) {
        if (state.isCursorMode) {
            if (webBoxSize.width > 0 && webBoxSize.height > 0) {
                cursorX = cursorX.coerceIn(24f, webBoxSize.width - 24f)
                cursorY = cursorY.coerceIn(24f, webBoxSize.height - 24f)
            }
            runCatching { cursorFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(state.pendingLoadUrl, webViewRef) {
        val target = state.pendingLoadUrl
        val wv = webViewRef
        if (target != null && wv != null) {
            wv.loadUrl(target)
            onPendingLoadConsumed()
        }
    }

    LaunchedEffect(reloadNonce) {
        if (reloadNonce > 0) webViewRef?.reload()
    }
    LaunchedEffect(stopNonce) {
        if (stopNonce > 0) webViewRef?.stopLoading()
    }
    LaunchedEffect(navBackNonce) {
        if (navBackNonce > 0 && webViewRef?.canGoBack() == true) webViewRef?.goBack()
    }
    LaunchedEffect(navForwardNonce) {
        if (navForwardNonce > 0 && webViewRef?.canGoForward() == true) webViewRef?.goForward()
    }

    LaunchedEffect(state.isDesktopMode, state.textZoomPercent, webViewRef) {
        webViewRef?.settings?.apply {
            userAgentString = if (state.isDesktopMode) DESKTOP_USER_AGENT else MOBILE_USER_AGENT
            textZoom = state.textZoomPercent
            useWideViewPort = state.isDesktopMode
            loadWithOverviewMode = state.isDesktopMode
        }
    }

    DisposableEffect(lifecycleOwner, webViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> webViewRef?.onPause()
                Lifecycle.Event.ON_RESUME -> webViewRef?.onResume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    BackHandler(enabled = customVideoView != null) {
        exitFullscreenVideo(notifyCallback = true)
    }

    DisposableEffect(Unit) {
        onDispose {
            exitFullscreenVideo(notifyCallback = true)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // ---- Sleek Auto-Hideable TV Browser Toolbar ----
        AnimatedVisibility(
            visible = state.controlsVisible && customVideoView == null,
            enter = slideInVertically() + fadeIn(),
            exit = slideOutVertically() + fadeOut(),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                tonalElevation = 4.dp,
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        IconButton(
                            onClick = onBack,
                            enabled = state.canGoBack,
                            modifier = Modifier.testTag("browser_back_button"),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = if (state.canGoBack) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            )
                        }
                        IconButton(
                            onClick = onForward,
                            enabled = state.canGoForward,
                            modifier = Modifier.testTag("browser_forward_button"),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = stringResource(R.string.cd_forward),
                                tint = if (state.canGoForward) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            )
                        }
                        IconButton(
                            onClick = { if (state.isLoading) onStop() else onReload() },
                            modifier = Modifier.testTag("browser_reload_button"),
                        ) {
                            Icon(
                                imageVector = if (state.isLoading) Icons.Filled.Close else Icons.Filled.Refresh,
                                contentDescription = stringResource(if (state.isLoading) R.string.cd_stop else R.string.cd_reload),
                            )
                        }
                        IconButton(
                            onClick = onHome,
                            modifier = Modifier.testTag("browser_home_button"),
                        ) {
                            Icon(
                                Icons.Filled.Home,
                                contentDescription = stringResource(R.string.cd_home),
                            )
                        }

                        // Address bar (tap to type/edit URL or search)
                        if (editingUrl) {
                            OutlinedTextField(
                                value = urlDraft,
                                onValueChange = { urlDraft = it },
                                singleLine = true,
                                placeholder = { Text("Enter URL or search...") },
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    focusedBorderColor = MaterialTheme.colorScheme.secondary,
                                ),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                keyboardActions = KeyboardActions(
                                    onGo = {
                                        editingUrl = false
                                        onSubmitUrl(urlDraft)
                                    },
                                ),
                                trailingIcon = {
                                    IconButton(
                                        onClick = {
                                            editingUrl = false
                                            onSubmitUrl(urlDraft)
                                        },
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.ArrowForward,
                                            contentDescription = stringResource(R.string.go_action),
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("browser_address_input"),
                            )
                        } else {
                            Surface(
                                onClick = {
                                    urlDraft = state.currentUrl
                                    editingUrl = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("browser_address_bar"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = state.pageTitle.ifBlank { UrlUtils.displayHost(state.currentUrl) },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = UrlUtils.displayHost(state.currentUrl),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = onToggleBookmark,
                            modifier = Modifier.testTag("browser_bookmark_button"),
                        ) {
                            Icon(
                                imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                contentDescription = stringResource(R.string.cd_bookmark),
                                tint = if (isBookmarked) MaterialTheme.colorScheme.secondary
                                else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    // Secondary compact TV remote toolbar row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            IconButton(
                                onClick = onToggleCursor,
                                modifier = Modifier.testTag("browser_cursor_button"),
                            ) {
                                Icon(
                                    Icons.Filled.Mouse,
                                    contentDescription = stringResource(R.string.cd_cursor),
                                    tint = if (state.isCursorMode) MaterialTheme.colorScheme.secondary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = onToggleDesktop,
                                modifier = Modifier.testTag("browser_ua_button"),
                            ) {
                                Icon(
                                    if (state.isDesktopMode) Icons.Filled.Computer else Icons.Filled.Smartphone,
                                    contentDescription = stringResource(
                                        if (state.isDesktopMode) R.string.desktop_mode else R.string.mobile_mode,
                                    ),
                                    tint = if (state.isDesktopMode) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = { onAdjustZoom(-15) },
                                modifier = Modifier.testTag("browser_zoom_out"),
                            ) {
                                Icon(
                                    Icons.Filled.ZoomOut,
                                    contentDescription = stringResource(R.string.cd_zoom_out),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Text(
                                text = "${state.textZoomPercent}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            IconButton(
                                onClick = { onAdjustZoom(15) },
                                modifier = Modifier.testTag("browser_zoom_in"),
                            ) {
                                Icon(
                                    Icons.Filled.ZoomIn,
                                    contentDescription = stringResource(R.string.cd_zoom_in),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (UrlUtils.looksLikePdfUrl(state.currentUrl)) {
                                IconButton(
                                    onClick = {
                                        onInterceptPdf(
                                            state.currentUrl,
                                            null,
                                            CookieManager.getInstance().getCookie(state.currentUrl),
                                            webViewRef?.settings?.userAgentString,
                                        )
                                    },
                                    modifier = Modifier.testTag("browser_open_pdf_action"),
                                ) {
                                    Icon(
                                        Icons.Filled.PictureAsPdf,
                                        contentDescription = stringResource(R.string.cd_open_in_pdf),
                                        tint = MaterialTheme.colorScheme.secondary,
                                    )
                                }
                            }
                            if (showSplitButton) {
                                IconButton(
                                    onClick = onToggleSplit,
                                    modifier = Modifier.testTag("browser_split_button"),
                                ) {
                                    Icon(
                                        Icons.Filled.VerticalSplit,
                                        contentDescription = stringResource(R.string.cd_split),
                                        tint = if (isSplitActive) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            IconButton(
                                onClick = onToggleControls,
                                modifier = Modifier.testTag("browser_hide_controls"),
                            ) {
                                Icon(
                                    Icons.Filled.ExpandLess,
                                    contentDescription = stringResource(R.string.cd_fullscreen),
                                )
                            }
                        }
                    }

                    if (state.isLoading && state.progress < 100) {
                        LinearProgressIndicator(
                            progress = { (state.progress / 100f).coerceIn(0.05f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        )
                    }
                }
            }
        }

        // ---- WebView + Virtual Fire Stick D-Pad Cursor Overlay ----
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onSizeChanged { webBoxSize = it }
                .then(
                    if (state.isCursorMode && customVideoView == null) {
                        Modifier
                            .focusRequester(cursorFocusRequester)
                            .focusable()
                            .onPreviewKeyEvent { event ->
                                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                val step = 28f * cursorSpeed
                                val nativeCode = event.nativeKeyEvent.keyCode
                                val wv = webViewRef
                                when (nativeCode) {
                                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                                        cursorX = (cursorX - step).coerceIn(12f, (webBoxSize.width - 12f).coerceAtLeast(12f))
                                        true
                                    }
                                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                        cursorX = (cursorX + step).coerceIn(12f, (webBoxSize.width - 12f).coerceAtLeast(12f))
                                        true
                                    }
                                    KeyEvent.KEYCODE_DPAD_UP -> {
                                        if (cursorY <= 56f && wv != null) {
                                            wv.scrollBy(0, -(160 * cursorSpeed).toInt())
                                        }
                                        cursorY = (cursorY - step).coerceIn(12f, (webBoxSize.height - 12f).coerceAtLeast(12f))
                                        true
                                    }
                                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                                        if (cursorY >= webBoxSize.height - 56f && wv != null) {
                                            wv.scrollBy(0, (160 * cursorSpeed).toInt())
                                        }
                                        cursorY = (cursorY + step).coerceIn(12f, (webBoxSize.height - 12f).coerceAtLeast(12f))
                                        true
                                    }
                                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                                        wv?.dispatchSyntheticTap(cursorX, cursorY)
                                        true
                                    }
                                    KeyEvent.KEYCODE_MENU -> {
                                        onToggleCursor()
                                        true
                                    }
                                    else -> false
                                }
                            }
                    } else {
                        Modifier
                    },
                ),
        ) {
            key(rendererGeneration) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            // Transparent backing prevents TV/Fire Stick hardware video overlay holes
                            // from being covered; the Compose container supplies the dark canvas.
                            // Use default LAYER_TYPE_NONE with Window hardwareAccelerated=true so
                            // SurfaceView / Widevine DRM video composites directly to the hardware plane.
                            setBackgroundColor(android.graphics.Color.TRANSPARENT)

                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND, true)
                            }

                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                @Suppress("DEPRECATION")
                                databaseEnabled = true
                                mediaPlaybackRequiresUserGesture = false
                                builtInZoomControls = true
                                displayZoomControls = false
                                setSupportZoom(true)
                                useWideViewPort = state.isDesktopMode
                                loadWithOverviewMode = state.isDesktopMode
                                userAgentString = if (state.isDesktopMode) DESKTOP_USER_AGENT else MOBILE_USER_AGENT
                                textZoom = state.textZoomPercent
                                allowFileAccess = false
                                allowContentAccess = false
                                // Allow passive HTTPS->HTTP media streams/posters without allowing active mixed scripts
                                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    safeBrowsingEnabled = true
                                }
                            }

                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean {
                                    val targetUri = request?.url ?: return false
                                    val urlStr = targetUri.toString()
                                    val scheme = targetUri.scheme?.lowercase().orEmpty()

                                    if (scheme != "http" && scheme != "https") {
                                        onBlockedSchemeNotice(
                                            context.getString(R.string.blocked_scheme_msg),
                                        )
                                        return true
                                    }

                                    if (interceptPdfLinks && UrlUtils.looksLikePdfUrl(urlStr)) {
                                        onInterceptPdf(
                                            urlStr,
                                            null,
                                            CookieManager.getInstance().getCookie(urlStr),
                                            view?.settings?.userAgentString,
                                        )
                                        return true
                                    }
                                    return false
                                }

                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    if (!url.isNullOrBlank()) onPageStarted(url)
                                    onNavState(view?.canGoBack() == true, view?.canGoForward() == true)
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    if (!url.isNullOrBlank()) {
                                        onPageFinished(url, view?.title)
                                    }
                                    onNavState(view?.canGoBack() == true, view?.canGoForward() == true)
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?,
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        onError(error?.description?.toString() ?: "Unable to connect to page.")
                                    }
                                }

                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: RenderProcessGoneDetail?,
                                ): Boolean {
                                    // Return true so the host app stays alive instead of crashing
                                    val crashedView = view ?: return true
                                    runCatching {
                                        (crashedView.parent as? ViewGroup)?.removeView(crashedView)
                                        crashedView.destroy()
                                    }
                                    if (webViewRef === crashedView) {
                                        webViewRef = null
                                    }
                                    exitFullscreenVideo(notifyCallback = true)

                                    val now = SystemClock.uptimeMillis()
                                    if (now - lastCrashTimeMs > 8_000L) {
                                        lastCrashTimeMs = now
                                        onBlockedSchemeNotice("Browser tab restarted after a renderer reset.")
                                        rendererGeneration += 1
                                    } else {
                                        lastCrashTimeMs = now
                                        onError("This page used too much memory and was stopped. Tap Retry to reload.")
                                    }
                                    return true
                                }
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    onProgress(newProgress)
                                }

                                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                    if (view == null) return
                                    enterFullscreenVideo(view, callback)
                                }

                                override fun onHideCustomView() {
                                    exitFullscreenVideo(notifyCallback = false)
                                }

                                override fun getDefaultVideoPoster(): Bitmap {
                                    return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply {
                                        eraseColor(android.graphics.Color.parseColor("#090D18"))
                                    }
                                }

                                override fun getVideoLoadingProgressView(): View {
                                    return FrameLayout(context).apply {
                                        setBackgroundColor(android.graphics.Color.BLACK)
                                        addView(
                                            ProgressBar(context),
                                            FrameLayout.LayoutParams(
                                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                                Gravity.CENTER,
                                            ),
                                        )
                                    }
                                }

                                override fun onPermissionRequest(request: PermissionRequest?) {
                                    val req = request ?: return
                                    val allowed = req.resources.filter {
                                        it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID
                                    }.toTypedArray()
                                    post {
                                        runCatching {
                                            if (allowed.isNotEmpty()) {
                                                req.grant(allowed)
                                            } else {
                                                req.deny()
                                            }
                                        }
                                    }
                                }
                            }

                            setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                                val isPdf = UrlUtils.looksLikePdfUrl(url, mimeType) ||
                                    contentDisposition?.contains(".pdf", ignoreCase = true) == true
                                if (isPdf) {
                                    onInterceptPdf(
                                        url,
                                        contentDisposition,
                                        CookieManager.getInstance().getCookie(url),
                                        userAgent,
                                    )
                                } else {
                                    onBlockedSchemeNotice("Only PDF downloads are supported directly inside StudyTV.")
                                }
                            }

                            webViewRef = this
                            onResume()
                            resumeTimers()
                            loadUrl(state.currentUrl)
                        }
                    },
                    onRelease = { wv ->
                        exitFullscreenVideo(notifyCallback = true)
                        if (webViewRef === wv) webViewRef = null
                        runCatching {
                            wv.stopLoading()
                            wv.onPause()
                            wv.webChromeClient = null
                            wv.webViewClient = WebViewClient()
                            wv.removeAllViews()
                            wv.post { runCatching { wv.destroy() } }
                        }
                    },
                )
            }

            // Virtual D-pad Pointer Reticle
            if (state.isCursorMode && customVideoView == null) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(cursorX, cursorY)
                    drawCircle(
                        color = WarmAmber.copy(alpha = 0.25f),
                        radius = 22f,
                        center = center,
                    )
                    drawCircle(
                        color = ElectricCyan,
                        radius = 12f,
                        center = center,
                        style = Stroke(width = 3.5f),
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 4f,
                        center = center,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = Color(0xCC090D18),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.dpad_tip_cursor),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }

            // Floating expand pill when controls are hidden
            if (!state.controlsVisible && customVideoView == null) {
                Surface(
                    onClick = onToggleControls,
                    shape = CircleShape,
                    color = Color(0xD90E1629),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .testTag("browser_show_controls"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            Icons.Filled.ExpandMore,
                            contentDescription = stringResource(R.string.cd_menu),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Controls",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }
            }

            // Network / Load Error overlay
            state.errorMessage?.let { err ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.94f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.padding(24.dp),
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
                                modifier = Modifier.size(40.dp),
                            )
                            Text(
                                text = stringResource(R.string.browser_error_title),
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(onClick = onReload) {
                                    Text(stringResource(R.string.retry))
                                }
                                Button(onClick = onHome) {
                                    Text(stringResource(R.string.nav_home))
                                }
                            }
                        }
                    }
                }
            }

            // Fallback fullscreen container only if Activity DecorView is unavailable
            val fallbackVideo = customVideoView
            if (fallbackVideo != null && customViewContainer == null) {
                key(fallbackVideo) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black),
                    ) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                FrameLayout(ctx).apply {
                                    (fallbackVideo.parent as? ViewGroup)?.removeView(fallbackVideo)
                                    addView(
                                        fallbackVideo,
                                        FrameLayout.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                        ),
                                    )
                                }
                            },
                        )
                        IconButton(
                            onClick = { exitFullscreenVideo(notifyCallback = true) },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(14.dp)
                                .background(Color(0x99000000), CircleShape),
                        ) {
                            Icon(
                                Icons.Filled.Fullscreen,
                                contentDescription = stringResource(R.string.cd_fullscreen),
                                tint = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

private fun WebView.dispatchSyntheticTap(x: Float, y: Float) {
    val downTime = SystemClock.uptimeMillis()
    val downEvent = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, x, y, 0)
    val upEvent = MotionEvent.obtain(downTime, downTime + 45L, MotionEvent.ACTION_UP, x, y, 0)
    dispatchTouchEvent(downEvent)
    dispatchTouchEvent(upEvent)
    downEvent.recycle()
    upEvent.recycle()
}
