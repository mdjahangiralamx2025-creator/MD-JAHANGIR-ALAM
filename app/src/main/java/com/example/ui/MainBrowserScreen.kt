package com.example.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.webkit.HttpAuthHandler
import android.webkit.JsPromptResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.engine.TwoFactorKeyExtractor
import com.example.engine.WebViewPrivacyController
import com.example.model.DeviceProfileCatalog
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BtnClearView
import com.example.ui.theme.BtnCopyCookies
import com.example.ui.theme.BtnCustomDevice
import com.example.ui.theme.BtnDeleteData
import com.example.ui.theme.BtnDesktopActive
import com.example.ui.theme.BtnDesktopOff
import com.example.ui.theme.BtnFb
import com.example.ui.theme.BtnFbUid
import com.example.ui.theme.BtnIg
import com.example.ui.theme.BtnMacChanger
import com.example.ui.theme.BtnProxyOff
import com.example.ui.theme.BtnProxyOn
import com.example.ui.theme.BtnReload
import com.example.ui.theme.BtnSheet
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PillHighlightBorder
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceDock
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MainBrowserScreen(
    viewModel: JzBrowserViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var topStatusEvent by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var showProxySheet by remember { mutableStateOf(false) }
    var showDeviceSheet by remember { mutableStateOf(false) }
    var showQuickBrowserDialog by remember { mutableStateOf(false) }
    var showCookiesLoginSheet by remember { mutableStateOf(false) }
    var showQuickSitesMenu by remember { mutableStateOf(false) }

    var webViewInstance by remember { mutableStateOf<WebView?>(null) }
    var filePathCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var pendingCameraRequest by remember { mutableStateOf<PermissionRequest?>(null) }
    var showCameraOriginDialog by remember { mutableStateOf(false) }
    val allowedCameraOrigins = remember { mutableStateOf(setOf<String>()) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val req = pendingCameraRequest
        pendingCameraRequest = null
        showCameraOriginDialog = false
        if (req != null) {
            if (granted) {
                val origin = req.origin?.toString().orEmpty()
                if (origin.isNotBlank()) {
                    allowedCameraOrigins.value = allowedCameraOrigins.value + origin
                }
                runCatching {
                    req.grant(arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE))
                }
            } else {
                runCatching { req.deny() }
            }
        }
    }

    val fileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        filePathCallback?.onReceiveValue(uris.toTypedArray())
        filePathCallback = null
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onWebViewResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            pendingCameraRequest?.let { req -> runCatching { req.deny() } }
            pendingCameraRequest = null
        }
    }

    LaunchedEffect(topStatusEvent?.first) {
        if (topStatusEvent != null) {
            delay(1_400L)
            topStatusEvent = null
        }
    }

    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is BrowserEffect.ShowTopStatus -> {
                    topStatusEvent = System.nanoTime() to effect.text
                }
                is BrowserEffect.LoadUrl -> {
                    webViewInstance?.loadUrl(effect.url)
                }
                BrowserEffect.ReloadWebView -> {
                    webViewInstance?.reload()
                }
                BrowserEffect.GoBackWebView -> {
                    webViewInstance?.let { if (it.canGoBack()) it.goBack() }
                }
                BrowserEffect.GoForwardWebView -> {
                    webViewInstance?.let { if (it.canGoForward()) it.goForward() }
                }
                BrowserEffect.ZoomInWebView -> {
                    webViewInstance?.zoomIn()
                }
                BrowserEffect.ZoomOutWebView -> {
                    webViewInstance?.zoomOut()
                }
                is BrowserEffect.EvaluateJs -> {
                    webViewInstance?.evaluateJavascript(effect.script, null)
                }
            }
        }
    }

    BackHandler(
        enabled = uiState.showStartupTelegramNotice || uiState.canGoBack || uiState.isToolsHidden || showProxySheet || showDeviceSheet || showQuickBrowserDialog || showCookiesLoginSheet
    ) {
        when {
            uiState.showStartupTelegramNotice -> viewModel.dismissStartupTelegramNotice()
            showQuickBrowserDialog -> showQuickBrowserDialog = false
            showProxySheet -> showProxySheet = false
            showDeviceSheet -> showDeviceSheet = false
            showCookiesLoginSheet -> showCookiesLoginSheet = false
            uiState.canGoBack -> viewModel.goBack()
            uiState.isToolsHidden -> viewModel.toggleToolsHidden(false)
        }
    }

    Scaffold(
        containerColor = ObsidianBg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            AnimatedVisibility(
                visible = !uiState.isToolsHidden,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                BrowserBottomBar(
                    canGoBack = uiState.canGoBack,
                    canGoForward = uiState.canGoForward,
                    isCheckingIp = uiState.isCheckingIp,
                    shieldActive = uiState.fingerprintShield,
                    zoomPercent = uiState.zoomPercent,
                    onBack = { viewModel.goBack() },
                    onForward = { viewModel.goForward() },
                    onHome = { viewModel.goHome() },
                    onZoomOut = { viewModel.zoomOut() },
                    onZoomIn = { viewModel.zoomIn() },
                    onResetZoom = { viewModel.resetZoom() },
                    onCheckIp = { viewModel.checkCurrentExitIp() },
                    onOpenShield = { showDeviceSheet = true }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                AnimatedVisibility(
                    visible = !uiState.isToolsHidden,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    TopBrowserDock(
                        uiState = uiState,
                        showQuickSitesMenu = showQuickSitesMenu,
                        onToggleQuickSites = { showQuickSitesMenu = it },
                        onUrlChange = viewModel::onUrlInputChange,
                        onGoUrl = {
                            focusManager.clearFocus()
                            viewModel.navigateToInput()
                        },
                        onSelectQuickSite = { url ->
                            showQuickSitesMenu = false
                            focusManager.clearFocus()
                            viewModel.navigateToInput(url)
                        },
                        onOpenProxySheet = { showProxySheet = true },
                        onOpenQuickBrowser = { showQuickBrowserDialog = true },
                        onOpenDeviceSheet = { showDeviceSheet = true },
                        onToggleDarkMode = viewModel::toggleDarkMode,
                        onOpenTelegram = { viewModel.openTelegramChannel(context) },
                        onDeleteData = { viewModel.deleteAllData(reloadAfter = true) },
                        onOpenIg = {
                            focusManager.clearFocus()
                            viewModel.openInstagram()
                        },
                        onOpenFb = {
                            focusManager.clearFocus()
                            viewModel.openFacebook()
                        },
                        onCopyFbUid = { viewModel.copyFacebookUid() },
                        onCopyCookies = { viewModel.copyActiveCookies() },
                        onMacReset = { viewModel.rotateVirtualMacAndIdentity() },
                        onToggleDesktop = { viewModel.toggleDesktopMode() },
                        onOpenTwoFactor = {
                            focusManager.clearFocus()
                            viewModel.openTwoFactorManual()
                        },
                        onCopyTwoFactorKey = { viewModel.extractAndCopyTwoFactorKey() },
                        onOpenUsernameChanger = {
                            focusManager.clearFocus()
                            viewModel.openUsernameChanger()
                        },
                        onOpenManageAccounts = {
                            focusManager.clearFocus()
                            viewModel.openManageAccounts()
                        },
                        onToggleProxy = {
                            val toggled = viewModel.toggleProxy()
                            if (!toggled) {
                                showProxySheet = true
                            }
                        },
                        onFullScreen = { viewModel.toggleToolsHidden(true) },
                        onOpenCookiesLogin = { showCookiesLoginSheet = true },
                        onReload = { viewModel.reloadFast() }
                    )
                }

                if (uiState.isToolsHidden) {
                    Spacer(Modifier.statusBarsPadding())
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(ObsidianBg)
                ) {
                    key(uiState.webViewEpoch, uiState.isGeckoEngine) {
                        if (uiState.isGeckoEngine) {
                            GeckoBrowserPane(
                                initialUrl = uiState.currentUrl,
                                desktopMode = uiState.desktopMode,
                                zoomPercent = uiState.zoomPercent,
                                customUserAgent = if (uiState.selectedDevice.isCustom) uiState.customUserAgent else null,
                                darkModeEnabled = uiState.darkModeEnabled,
                                onAttachSession = viewModel::attachGeckoSession,
                                onDetachSession = viewModel::detachGeckoSession,
                                onNavigationUpdate = { url, title, progress, isLoading, canBack, canFwd, clearErr ->
                                    viewModel.updateWebNavigationState(
                                        url = url,
                                        title = title,
                                        progress = progress,
                                        isLoading = isLoading,
                                        canGoBack = canBack,
                                        canGoForward = canFwd,
                                        clearError = clearErr
                                    )
                                },
                                onPageError = { msg -> viewModel.reportPageError(msg) },
                                onCrashRecover = { viewModel.recoverFromRendererCrash() },
                                onFullscreenChange = { isFs -> viewModel.toggleToolsHidden(isFs) },
                                onCopyText = { label, text ->
                                    viewModel.copyToClipboard(label, text)
                                    viewModel.showTopStatus("$label Copied")
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                        AndroidView(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("jz_webview"),
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    webViewInstance = this
                                    viewModel.attachWebView(this)
                                    webViewClient = object : WebViewClient() {
                                        private var lastMainHttpStatus = 0
                                        private var lastMainHttpUrl = ""
                                        private var autoRecoveryAttempts = 0
                                        private var recoveryStartedAtMs = 0L
                                        private var currentLoadToken = 0
                                        private var handledErrorToken = -1

                                        private fun isInternalOrBlank(url: String?): Boolean {
                                            val u = url.orEmpty()
                                            return u.isBlank() ||
                                                u == "about:blank" ||
                                                u.startsWith("data:", ignoreCase = true) ||
                                                u.startsWith("chromewebdata", ignoreCase = true) ||
                                                u.startsWith("https://jzpro.local", ignoreCase = true)
                                        }

                                        private fun hideChromiumErrorPage(view: WebView) {
                                            view.post {
                                                view.stopLoading()
                                                val bgHex = if (viewModel.uiState.value.darkModeEnabled) "#0B0F17" else "#FFFFFF"
                                                view.loadDataWithBaseURL(
                                                    "https://jzpro.local/",
                                                    "<html><body style=\"margin:0;background:$bgHex;\"></body></html>",
                                                    "text/html",
                                                    "UTF-8",
                                                    null
                                                )
                                            }
                                        }

                                        private fun handleMainFrameFailure(
                                            view: WebView,
                                            failingUrl: String,
                                            httpCode: Int,
                                            desc: String
                                        ) {
                                            if (handledErrorToken == currentLoadToken) return
                                            handledErrorToken = currentLoadToken

                                            val isNetworkBounce = desc.contains("ERR_NETWORK_CHANGED", ignoreCase = true) ||
                                                desc.contains("ERR_CONNECTION_RESET", ignoreCase = true)
                                            val canTrySignupRoute = (httpCode == 429 ||
                                                httpCode == 503 ||
                                                desc.contains("ERR_HTTP_RESPONSE_CODE_FAILURE", ignoreCase = true)) &&
                                                failingUrl.contains("instagram.com", ignoreCase = true) &&
                                                !failingUrl.contains("emailsignup", ignoreCase = true)

                                            if ((isNetworkBounce || canTrySignupRoute) && autoRecoveryAttempts < 1) {
                                                autoRecoveryAttempts++
                                                recoveryStartedAtMs = System.currentTimeMillis()
                                                val nextUrl = if (isNetworkBounce) {
                                                    failingUrl
                                                } else {
                                                    "https://www.instagram.com/accounts/emailsignup/"
                                                }
                                                val codeLabel = if (httpCode >= 400) " ($httpCode)" else ""
                                                viewModel.showTopStatus("VPN IP busy$codeLabel • Trying Sign Up route...")
                                                hideChromiumErrorPage(view)
                                                val expectedToken = currentLoadToken
                                                view.postDelayed({
                                                    if (viewModel.uiState.value.pageError == null &&
                                                        currentLoadToken == expectedToken
                                                    ) {
                                                        view.setNetworkAvailable(true)
                                                        view.loadUrl(nextUrl)
                                                    }
                                                }, 350L)
                                                return
                                            }

                                            autoRecoveryAttempts = 0
                                            recoveryStartedAtMs = 0L
                                            val activeIp = viewModel.uiState.value.lastExitIp
                                            val ipHint = if (activeIp.isNotBlank()) " ($activeIp)" else ""
                                            val codePrefix = if (httpCode >= 400) "HTTP $httpCode • " else ""
                                            val msg = if (httpCode >= 400 || desc.contains("ERR_HTTP_RESPONSE_CODE_FAILURE", ignoreCase = true)) {
                                                "${codePrefix}Instagram rate-limited this VPN/Proxy IP$ipHint. Change VPN server/country or use a clean Proxy."
                                            } else {
                                                desc
                                            }
                                            viewModel.reportPageError(msg)
                                            hideChromiumErrorPage(view)
                                        }

                                        override fun onPageStarted(
                                            view: WebView,
                                            url: String?,
                                            favicon: Bitmap?
                                        ) {
                                            super.onPageStarted(view, url, favicon)
                                            if (isInternalOrBlank(url) || viewModel.uiState.value.pageError != null) {
                                                return
                                            }
                                            currentLoadToken++
                                            if (System.currentTimeMillis() - recoveryStartedAtMs > 10_000L) {
                                                autoRecoveryAttempts = 0
                                            }
                                            lastMainHttpStatus = 0
                                            lastMainHttpUrl = ""
                                            viewModel.updateWebNavigationState(
                                                url = url,
                                                title = view.title,
                                                progress = 15,
                                                isLoading = true,
                                                canGoBack = view.canGoBack(),
                                                canGoForward = view.canGoForward(),
                                                clearError = false
                                            )
                                        }

                                        override fun onPageCommitVisible(view: WebView, url: String?) {
                                            super.onPageCommitVisible(view, url)
                                            if (isInternalOrBlank(url) || viewModel.uiState.value.pageError != null) {
                                                return
                                            }
                                            val latest = viewModel.uiState.value
                                            WebViewPrivacyController.syncViewportForUrl(
                                                view,
                                                url,
                                                latest.desktopMode,
                                                latest.desktopZoomPercent,
                                                latest.mobileZoomPercent
                                            )
                                            viewModel.updateWebNavigationState(
                                                url = url,
                                                title = view.title,
                                                progress = view.progress.coerceAtLeast(60),
                                                isLoading = view.progress < 100,
                                                canGoBack = view.canGoBack(),
                                                canGoForward = view.canGoForward(),
                                                clearError = false
                                            )
                                        }

                                        override fun onPageFinished(view: WebView, url: String?) {
                                            super.onPageFinished(view, url)
                                            if (isInternalOrBlank(url) || viewModel.uiState.value.pageError != null) {
                                                return
                                            }
                                            val httpCode = lastMainHttpStatus
                                            val finishedUrl = url.orEmpty()
                                            lastMainHttpStatus = 0
                                            lastMainHttpUrl = ""
                                            val tokenSnapshot = currentLoadToken
                                            view.evaluateJavascript(
                                                "(function(){var t=(document.title||'').toLowerCase();var d=(document.body?document.body.innerText:'');var dl=d.toLowerCase();if(t.indexOf('not available')!==-1||dl.indexOf('err_http_response_code_failure')!==-1||dl.indexOf('webpage not available')!==-1||(d.trim().length===0&&$httpCode>=400)){return 'ERR';}return 'OK';})()"
                                            ) { rawRes ->
                                                if (tokenSnapshot != currentLoadToken) return@evaluateJavascript
                                                val tag = rawRes?.trim()?.removeSurrounding("\"")
                                                if (tag == "ERR") {
                                                    handleMainFrameFailure(
                                                        view = view,
                                                        failingUrl = finishedUrl,
                                                        httpCode = httpCode,
                                                        desc = "ERR_HTTP_RESPONSE_CODE_FAILURE"
                                                    )
                                                    return@evaluateJavascript
                                                }
                                                autoRecoveryAttempts = 0
                                                recoveryStartedAtMs = 0L
                                                val latest = viewModel.uiState.value
                                                WebViewPrivacyController.syncViewportForUrl(
                                                    view,
                                                    finishedUrl,
                                                    latest.desktopMode,
                                                    latest.desktopZoomPercent,
                                                    latest.mobileZoomPercent
                                                )
                                                val lowerUrl = finishedUrl.lowercase()
                                                if (lowerUrl.contains("accountscenter") || lowerUrl.contains("two_factor")) {
                                                    view.evaluateJavascript(
                                                        TwoFactorKeyExtractor.JS_INSTALL_2FA_COPY_BRIDGE,
                                                        null
                                                    )
                                                }
                                                viewModel.updateWebNavigationState(
                                                    url = url,
                                                    title = view.title,
                                                    progress = 100,
                                                    isLoading = false,
                                                    canGoBack = view.canGoBack(),
                                                    canGoForward = view.canGoForward()
                                                )
                                                viewModel.onPageNavigatedCheck(url)
                                            }
                                        }

                                        override fun doUpdateVisitedHistory(
                                            view: WebView,
                                            url: String?,
                                            isReload: Boolean
                                        ) {
                                            super.doUpdateVisitedHistory(view, url, isReload)
                                            if (isInternalOrBlank(url) || viewModel.uiState.value.pageError != null) {
                                                return
                                            }
                                            val lowerUrl = url.orEmpty().lowercase()
                                            val latest = viewModel.uiState.value
                                            WebViewPrivacyController.syncViewportForUrl(
                                                view,
                                                url,
                                                latest.desktopMode,
                                                latest.desktopZoomPercent,
                                                latest.mobileZoomPercent
                                            )
                                            if (lowerUrl.contains("accountscenter") || lowerUrl.contains("two_factor")) {
                                                view.evaluateJavascript(
                                                    TwoFactorKeyExtractor.JS_INSTALL_2FA_COPY_BRIDGE,
                                                    null
                                                )
                                            }
                                            viewModel.updateWebNavigationState(
                                                url = url,
                                                title = view.title,
                                                progress = if (view.progress >= 100) 100 else view.progress,
                                                isLoading = view.progress < 100,
                                                canGoBack = view.canGoBack(),
                                                canGoForward = view.canGoForward()
                                            )
                                            viewModel.onPageNavigatedCheck(url)
                                        }

                                        override fun onReceivedHttpError(
                                            view: WebView,
                                            request: WebResourceRequest,
                                            errorResponse: WebResourceResponse
                                        ) {
                                            super.onReceivedHttpError(view, request, errorResponse)
                                            if (request.isForMainFrame) {
                                                val failingUrl = request.url?.toString().orEmpty()
                                                if (!isInternalOrBlank(failingUrl) && errorResponse.statusCode >= 400) {
                                                    val statusCode = errorResponse.statusCode
                                                    lastMainHttpStatus = statusCode
                                                    lastMainHttpUrl = failingUrl
                                                    val tokenSnapshot = currentLoadToken
                                                    view.postDelayed({
                                                        if (tokenSnapshot != currentLoadToken ||
                                                            handledErrorToken == tokenSnapshot ||
                                                            viewModel.uiState.value.pageError != null
                                                        ) {
                                                            return@postDelayed
                                                        }
                                                        val curUrl = view.url.orEmpty()
                                                        if (curUrl.startsWith("https://jzpro.local", ignoreCase = true)) return@postDelayed
                                                        view.evaluateJavascript(
                                                            "(function(){var t=(document.title||'').toLowerCase();var d=(document.body?document.body.innerText:'');var dl=d.toLowerCase();if(t.indexOf('not available')!==-1||dl.indexOf('err_http_response_code_failure')!==-1||dl.indexOf('webpage not available')!==-1||d.trim().length===0){return 'ERR';}return 'OK';})()"
                                                        ) { rawRes ->
                                                            if (tokenSnapshot == currentLoadToken &&
                                                                rawRes?.trim()?.removeSurrounding("\"") == "ERR" &&
                                                                viewModel.uiState.value.pageError == null
                                                            ) {
                                                                handleMainFrameFailure(
                                                                    view = view,
                                                                    failingUrl = failingUrl,
                                                                    httpCode = statusCode,
                                                                    desc = "ERR_HTTP_RESPONSE_CODE_FAILURE"
                                                                )
                                                            }
                                                        }
                                                    }, 350L)
                                                }
                                            }
                                        }

                                        override fun onReceivedError(
                                            view: WebView,
                                            request: WebResourceRequest,
                                            error: WebResourceError
                                        ) {
                                            super.onReceivedError(view, request, error)
                                            if (request.isForMainFrame) {
                                                val failingUrl = request.url?.toString().orEmpty()
                                                if (isInternalOrBlank(failingUrl)) return
                                                val desc = error.description?.toString().orEmpty()
                                                if (!desc.contains("ERR_ABORTED", ignoreCase = true) &&
                                                    !desc.contains("ERR_CACHE_MISS", ignoreCase = true)
                                                ) {
                                                    handleMainFrameFailure(
                                                        view = view,
                                                        failingUrl = failingUrl,
                                                        httpCode = lastMainHttpStatus,
                                                        desc = "$desc (Code ${error.errorCode})"
                                                    )
                                                }
                                            }
                                        }

                                        override fun onRenderProcessGone(
                                            view: WebView?,
                                            detail: RenderProcessGoneDetail?
                                        ): Boolean {
                                            viewModel.recoverFromRendererCrash()
                                            return true
                                        }

                                        override fun onReceivedSslError(
                                            view: WebView,
                                            handler: SslErrorHandler,
                                            error: SslError
                                        ) {
                                            handler.cancel()
                                            viewModel.reportPageError(
                                                "SSL blocked — check proxy or device date/time"
                                            )
                                        }

                                        override fun shouldOverrideUrlLoading(
                                            view: WebView,
                                            request: WebResourceRequest
                                        ): Boolean {
                                            val scheme = request.url.scheme.orEmpty().lowercase()
                                            return if (scheme == "http" || scheme == "https" || scheme == "about") {
                                                false
                                            } else {
                                                runCatching {
                                                    ctx.startActivity(Intent(Intent.ACTION_VIEW, request.url))
                                                }
                                                true
                                            }
                                        }

                                        override fun onReceivedHttpAuthRequest(
                                            view: WebView,
                                            handler: HttpAuthHandler,
                                            host: String,
                                            realm: String
                                        ) {
                                            val activeProxy = viewModel.uiState.value.activeProxy
                                            if (viewModel.uiState.value.proxyEnabled &&
                                                activeProxy != null &&
                                                activeProxy.hasAuth
                                            ) {
                                                handler.proceed(activeProxy.username, activeProxy.password)
                                            } else {
                                                super.onReceivedHttpAuthRequest(view, handler, host, realm)
                                            }
                                        }
                                    }
                                    webChromeClient = object : WebChromeClient() {
                                        override fun onProgressChanged(view: WebView, newProgress: Int) {
                                            val cur = view.url.orEmpty()
                                            val isInternal = cur.isBlank() ||
                                                cur == "about:blank" ||
                                                cur.startsWith("data:", ignoreCase = true) ||
                                                cur.startsWith("chromewebdata", ignoreCase = true) ||
                                                cur.startsWith("https://jzpro.local", ignoreCase = true)
                                            if (isInternal || viewModel.uiState.value.pageError != null) return
                                            viewModel.updateWebNavigationState(
                                                url = view.url,
                                                title = view.title,
                                                progress = newProgress,
                                                isLoading = newProgress < 100,
                                                canGoBack = view.canGoBack(),
                                                canGoForward = view.canGoForward()
                                            )
                                        }

                                        override fun onJsPrompt(
                                            view: WebView?,
                                            url: String?,
                                            message: String?,
                                            defaultValue: String?,
                                            result: JsPromptResult?
                                        ): Boolean {
                                            if (message != null && message.startsWith(TwoFactorKeyExtractor.PROMPT_COPY_PREFIX)) {
                                                val payload = message.removePrefix(TwoFactorKeyExtractor.PROMPT_COPY_PREFIX)
                                                viewModel.copyFromWebBridge(payload)
                                                result?.confirm("")
                                                return true
                                            }
                                            return super.onJsPrompt(view, url, message, defaultValue, result)
                                        }

                                        override fun onShowFileChooser(
                                            webView: WebView?,
                                            callback: ValueCallback<Array<Uri>>?,
                                            fileChooserParams: FileChooserParams?
                                        ): Boolean {
                                            filePathCallback?.onReceiveValue(null)
                                            filePathCallback = callback
                                            fileChooserLauncher.launch("*/*")
                                            return true
                                        }

                                        override fun onPermissionRequest(request: PermissionRequest?) {
                                            if (request == null) return
                                            val wantsCamera = request.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
                                            val originUri = request.origin
                                            val isHttps = originUri?.scheme.equals("https", ignoreCase = true)
                                            if (!wantsCamera || !isHttps) {
                                                runCatching { request.deny() }
                                                return
                                            }
                                            val originKey = originUri.toString()
                                            val hasOsPermission = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.CAMERA
                                            ) == PackageManager.PERMISSION_GRANTED

                                            if (hasOsPermission && allowedCameraOrigins.value.contains(originKey)) {
                                                runCatching {
                                                    request.grant(arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE))
                                                }
                                            } else {
                                                pendingCameraRequest?.let { prev ->
                                                    if (prev != request) runCatching { prev.deny() }
                                                }
                                                pendingCameraRequest = request
                                                if (!hasOsPermission) {
                                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                                } else {
                                                    showCameraOriginDialog = true
                                                }
                                            }
                                        }

                                        override fun onPermissionRequestCanceled(request: PermissionRequest?) {
                                            if (request != null && pendingCameraRequest == request) {
                                                pendingCameraRequest = null
                                                showCameraOriginDialog = false
                                            }
                                        }
                                    }
                                    loadUrl(uiState.currentUrl)
                                }
                            },
                            update = { view ->
                                webViewInstance = view
                            },
                            onRelease = { view ->
                                view.stopLoading()
                                view.destroy()
                            }
                        )
                        }
                    }

                    if (uiState.isLoading) {
                        LinearProgressIndicator(
                            progress = { (uiState.loadProgress / 100f).coerceIn(0.05f, 1f) },
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .height(3.dp),
                            color = CyanPrimary,
                            trackColor = Color.Transparent
                        )
                    }

                    if (uiState.isLoading && uiState.isSlowLoading && uiState.pageError == null && topStatusEvent == null) {
                        Surface(
                            color = SurfaceDock.copy(alpha = 0.92f),
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, AmberWarn),
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 12.dp)
                                .clickable { viewModel.reloadFast() }
                                .testTag("connecting_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(13.dp),
                                    strokeWidth = 2.dp,
                                    color = AmberWarn
                                )
                                Text(
                                    text = "Slow VPN/Network • Tap to Retry",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AmberWarn,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    // Tiny unobtrusive top pill ONLY for explicit copy/check actions (never at bottom!)
                    androidx.compose.animation.AnimatedVisibility(
                        visible = topStatusEvent != null,
                        enter = fadeIn(tween(120)) + expandVertically(),
                        exit = fadeOut(tween(120)) + shrinkVertically(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 6.dp)
                    ) {
                        topStatusEvent?.second?.let { msg ->
                            Surface(
                                color = SurfaceDock.copy(alpha = 0.94f),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, CyanPrimary),
                                shadowElevation = 4.dp
                            ) {
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    uiState.pageError?.let { errorMsg ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(ObsidianBg)
                                .padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = SurfaceDock),
                                border = BorderStroke(1.dp, CrimsonDanger.copy(alpha = 0.6f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = AmberWarn,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Text(
                                        "Page Could Not Load",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary
                                    )
                                    Text(
                                        errorMsg,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                                    ) {
                                        val compactPad = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                        Button(
                                            onClick = {
                                                viewModel.clearPageError()
                                                viewModel.reloadFast()
                                            },
                                            contentPadding = compactPad
                                        ) {
                                            Text("Retry", fontSize = 12.sp, maxLines = 1, softWrap = false)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                viewModel.clearPageError()
                                                viewModel.navigateToInput("https://www.instagram.com/accounts/emailsignup/")
                                            },
                                            contentPadding = compactPad
                                        ) {
                                            Text("Sign Up", fontSize = 12.sp, maxLines = 1, softWrap = false)
                                        }
                                        if (uiState.proxyEnabled) {
                                            OutlinedButton(
                                                onClick = { viewModel.disableProxyNow() },
                                                contentPadding = compactPad
                                            ) {
                                                Text("Proxy OFF", fontSize = 12.sp, maxLines = 1, softWrap = false)
                                            }
                                        } else {
                                            OutlinedButton(
                                                onClick = { showProxySheet = true },
                                                contentPadding = compactPad
                                            ) {
                                                Text("Use Proxy", fontSize = 12.sp, maxLines = 1, softWrap = false)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (uiState.isToolsHidden) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(16.dp)
                        .testTag("restore_tools_pill"),
                    shape = RoundedCornerShape(50),
                    color = SurfaceDock.copy(alpha = 0.95f),
                    border = BorderStroke(1.dp, CyanPrimary),
                    shadowElevation = 8.dp
                ) {
                    Row(
                        modifier = Modifier
                            .clickable { viewModel.toggleToolsHidden(false) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Image(
                            painter = painterResource(R.drawable.jz_pro_logo),
                            contentDescription = "JZ PRO Logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                        )
                        Text(
                            text = "JZ PRO • S${uiState.sessionNumber}",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        Icon(
                            Icons.Rounded.ExpandMore,
                            contentDescription = "Show tools",
                            tint = CyanPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    if (showProxySheet) {
        ProxyManagerSheet(
            proxies = uiState.proxies,
            activeProxy = uiState.activeProxy,
            proxyEnabled = uiState.proxyEnabled,
            isValidatingProxy = uiState.isValidatingProxy,
            proxyValidationError = uiState.proxyValidationError,
            lastExitIp = uiState.lastExitIp,
            isCheckingIp = uiState.isCheckingIp,
            autoRotateProxyOnDelete = uiState.autoRotateProxyOnDelete,
            onToggleAutoRotateProxy = viewModel::toggleAutoRotateProxyOnDelete,
            onDismiss = { showProxySheet = false },
            onVerifyAndStart = { scheme, host, port, user, pass ->
                viewModel.verifyAndStartProxy(scheme, host, port, user, pass) {
                    showProxySheet = false
                }
            },
            onImportBulkProxies = viewModel::importProxies,
            onSelectAndStartProxy = { item ->
                viewModel.verifyAndActivateProxyItem(item, addToSaved = false) {
                    showProxySheet = false
                }
            },
            onDisableProxy = { viewModel.disableProxyNow() },
            onDeleteProxy = viewModel::deleteProxy,
            onClearAll = viewModel::clearAllProxies,
            onCheckCurrentIp = { viewModel.checkCurrentExitIp() },
            onClearError = viewModel::clearProxyValidationError,
            onCancelValidation = viewModel::cancelProxyValidation,
            onForceConnect = { scheme, host, port, user, pass ->
                viewModel.forceStartProxy(scheme, host, port, user, pass) {
                    showProxySheet = false
                }
            }
        )
    }

    if (showQuickBrowserDialog) {
        QuickSetBrowserDialog(
            selectedBrowserId = uiState.selectedBrowserId,
            onSelectBrowser = { browserId ->
                viewModel.selectBrowser(browserId, null)
            },
            onOpenAllDevices = { showDeviceSheet = true },
            onDismiss = { showQuickBrowserDialog = false }
        )
    }

    if (showDeviceSheet) {
        DeviceAndIdentitySheet(
            uiState = uiState,
            onDismiss = { showDeviceSheet = false },
            onSelectBrowser = viewModel::selectBrowser,
            onSelectPhone = viewModel::selectPhone,
            onSelectRandomPhone = viewModel::selectRandomPhone,
            onToggleNativeStealth = viewModel::toggleNativeStealthMode,
            onToggleShield = viewModel::toggleFingerprintShield,
            onToggleAutoMacOnDelete = viewModel::toggleAutoMacOnDelete,
            onToggleAutoMac10s = viewModel::toggleAutoMac10s,
            onToggleSoftwareRender = viewModel::toggleSoftwareRenderMode,
            onSelectSession = viewModel::switchSessionNumber
        )
    }

    if (showCookiesLoginSheet) {
        val currentHostLabel = remember(uiState.currentUrl) {
            runCatching { Uri.parse(uiState.currentUrl).host?.removePrefix("www.") }.getOrNull().orEmpty()
        }
        CookiesLoginModal(
            currentSiteLabel = currentHostLabel,
            onDismiss = { showCookiesLoginSheet = false },
            onReadClipboard = viewModel::readFromClipboard,
            onLoginCookies = { raw, target ->
                viewModel.loginWithCookies(raw, target) {
                    showCookiesLoginSheet = false
                }
            },
            onCopyActiveCookies = { viewModel.copyActiveCookies() }
        )
    }

    if (showCameraOriginDialog && pendingCameraRequest != null) {
        val siteHost = pendingCameraRequest?.origin?.host.orEmpty().ifBlank { "this site" }
        AlertDialog(
            onDismissRequest = {
                pendingCameraRequest?.let { runCatching { it.deny() } }
                pendingCameraRequest = null
                showCameraOriginDialog = false
            },
            containerColor = SurfaceDock,
            title = { Text("Allow camera access?", color = TextPrimary) },
            text = {
                Text(
                    text = "$siteHost wants to use your camera.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val req = pendingCameraRequest
                        pendingCameraRequest = null
                        showCameraOriginDialog = false
                        if (req != null) {
                            val origin = req.origin?.toString().orEmpty()
                            if (origin.isNotBlank()) {
                                allowedCameraOrigins.value = allowedCameraOrigins.value + origin
                            }
                            runCatching {
                                req.grant(arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE))
                            }
                        }
                    }
                ) {
                    Text("Allow", color = EmeraldLive)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingCameraRequest?.let { runCatching { it.deny() } }
                        pendingCameraRequest = null
                        showCameraOriginDialog = false
                    }
                ) {
                    Text("Deny", color = CrimsonDanger)
                }
            }
        )
    }

    if (uiState.showStartupTelegramNotice) {
        JoinTelegramNoticeDialog(
            onJoinTelegram = {
                viewModel.openTelegramChannel(context)
                viewModel.dismissStartupTelegramNotice()
            },
            onClose = { viewModel.dismissStartupTelegramNotice() }
        )
    }
}

@Composable
private fun TopBrowserDock(
    uiState: BrowserUiState,
    showQuickSitesMenu: Boolean,
    onToggleQuickSites: (Boolean) -> Unit,
    onUrlChange: (String) -> Unit,
    onGoUrl: () -> Unit,
    onSelectQuickSite: (String) -> Unit,
    onOpenProxySheet: () -> Unit,
    onOpenQuickBrowser: () -> Unit,
    onOpenDeviceSheet: () -> Unit,
    onToggleDarkMode: () -> Unit,
    onOpenTelegram: () -> Unit,
    onDeleteData: () -> Unit,
    onOpenIg: () -> Unit,
    onOpenFb: () -> Unit,
    onCopyFbUid: () -> Unit,
    onCopyCookies: () -> Unit,
    onMacReset: () -> Unit,
    onToggleDesktop: () -> Unit,
    onOpenTwoFactor: () -> Unit,
    onCopyTwoFactorKey: () -> Unit,
    onOpenUsernameChanger: () -> Unit,
    onOpenManageAccounts: () -> Unit,
    onToggleProxy: () -> Unit,
    onFullScreen: () -> Unit,
    onOpenCookiesLogin: () -> Unit,
    onReload: () -> Unit
) {
    var controlsExpanded by remember { mutableStateOf(true) }
    val activeBrowserBrand = remember(uiState.selectedBrowserId) {
        DeviceProfileCatalog.findBrowser(uiState.selectedBrowserId)
    }
    val activePhoneSpec = remember(uiState.selectedPhoneId) {
        DeviceProfileCatalog.findPhone(uiState.selectedPhoneId)
    }

    Surface(
        color = SurfaceDock,
        shadowElevation = 6.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Vivid Header row: App Logo + JZ PRO + Stealth tag + Telegram + Proxy/IP + Collapse
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.2.dp, CyanPrimary.copy(alpha = 0.7f)),
                    color = ObsidianBg,
                    modifier = Modifier.size(30.dp)
                ) {
                    Image(
                        painter = painterResource(R.drawable.jz_pro_logo),
                        contentDescription = "JZ PRO Logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = CyanPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(onClick = onOpenDeviceSheet)
                            .testTag("session_badge")
                    ) {
                        if (!uiState.selectedDevice.isCustom) {
                            Image(
                                painter = painterResource(activeBrowserBrand.logoRes),
                                contentDescription = activeBrowserBrand.name,
                                modifier = Modifier.size(11.dp)
                            )
                            Image(
                                painter = painterResource(activePhoneSpec.logoRes),
                                contentDescription = activePhoneSpec.shortName,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                        val engineTag = if (uiState.isGeckoEngine) com.example.engine.GeckoEngineController.ENGINE_LABEL else "Chromium"
                        val engineColor = if (uiState.isGeckoEngine) Color(0xFFFF7139) else CyanPrimary
                        val modeLabel = when {
                            uiState.selectedDevice.isCustom -> "Custom UA"
                            uiState.nativeStealthMode && !uiState.desktopMode -> "Real Stealth"
                            else -> uiState.selectedDevice.name
                        }
                        Surface(
                            color = engineColor.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(4.dp),
                            border = BorderStroke(0.6.dp, engineColor.copy(alpha = 0.65f))
                        ) {
                            Text(
                                text = engineTag,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = engineColor,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                        Text(
                            text = "${BuildConfig.VERSION_NAME} • $modeLabel",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.5.sp,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Direct Telegram Channel Button with Real Telegram Logo
                Surface(
                    color = Color(0xFF0088CC),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.7f)),
                    modifier = Modifier
                        .clickable(onClick = onOpenTelegram)
                        .testTag("header_telegram_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_logo_telegram),
                            contentDescription = "Telegram",
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Telegram",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                // Active Proxy / Live VPN IP Pill
                Surface(
                    color = if (uiState.proxyEnabled) EmeraldLive else SurfaceCard,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(
                        1.dp,
                        when {
                            uiState.proxyEnabled -> Color.White.copy(alpha = 0.35f)
                            uiState.lastExitIp.isNotBlank() -> CyanPrimary.copy(alpha = 0.65f)
                            else -> BtnProxyOff.copy(alpha = 0.6f)
                        }
                    ),
                    modifier = Modifier
                        .clickable(onClick = onOpenProxySheet)
                        .testTag("header_proxy_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        uiState.proxyEnabled -> Color.White
                                        uiState.lastExitIp.isNotBlank() -> CyanPrimary
                                        else -> BtnProxyOff
                                    }
                                )
                        )
                        Text(
                            text = when {
                                uiState.isCheckingIp -> "..."
                                uiState.proxyEnabled && uiState.lastExitIp.isNotBlank() -> uiState.lastExitIp
                                uiState.proxyEnabled && uiState.activeProxy != null -> uiState.activeProxy.host
                                uiState.lastExitIp.isNotBlank() -> uiState.lastExitIp
                                else -> "Proxy"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (uiState.proxyEnabled) Color.White else TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Dark Mode / Light Mode Toggle Button
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(29.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(SurfaceCard)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggleDarkMode)
                        .testTag("toggle_theme_btn")
                ) {
                    Icon(
                        imageVector = if (uiState.darkModeEnabled) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        contentDescription = if (uiState.darkModeEnabled) "Switch to Light Mode" else "Switch to Dark Mode",
                        tint = if (uiState.darkModeEnabled) AmberWarn else CyanPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(29.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(SurfaceCard)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                        .clickable { controlsExpanded = !controlsExpanded }
                        .testTag("toggle_grid_btn")
                ) {
                    Icon(
                        imageVector = if (controlsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.Tune,
                        contentDescription = "Toggle control buttons",
                        tint = CyanPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Segmented Top Strip: Manual Open 2FA | Copy 2FA | UserChanger | Manage
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TopToggleChip(
                    label = "Open 2FA",
                    icon = Icons.Rounded.VerifiedUser,
                    accentColor = EmeraldLive,
                    tag = "toggle_two_factor",
                    onClick = onOpenTwoFactor,
                    modifier = Modifier.weight(1.0f)
                )
                TopToggleChip(
                    label = "Copy 2FA",
                    icon = Icons.Rounded.Key,
                    accentColor = AmberWarn,
                    tag = "btn_copy_2fa_key",
                    onClick = onCopyTwoFactorKey,
                    modifier = Modifier.weight(0.95f)
                )
                TopToggleChip(
                    label = "UserChanger",
                    icon = Icons.Rounded.ManageAccounts,
                    accentColor = CyanPrimary,
                    tag = "btn_user_changer_direct",
                    onClick = onOpenUsernameChanger,
                    modifier = Modifier.weight(1.15f)
                )
                TopToggleChip(
                    label = "Manage",
                    icon = Icons.Rounded.AdminPanelSettings,
                    accentColor = CoralAccent,
                    tag = "btn_manage_accounts",
                    onClick = onOpenManageAccounts,
                    modifier = Modifier.weight(0.9f)
                )
            }

            // Empty-By-Default Search Bar + Vivid Search Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(31.dp),
                    color = SurfaceCard,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .clickable { onToggleQuickSites(true) }
                            ) {
                                Icon(
                                    Icons.Rounded.Language,
                                    contentDescription = "Quick sites",
                                    tint = CyanPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showQuickSitesMenu,
                                onDismissRequest = { onToggleQuickSites(false) }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Instagram Home") },
                                    onClick = { onSelectQuickSite(JzBrowserViewModel.URL_IG_HOME) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Instagram Sign Up") },
                                    onClick = { onSelectQuickSite(JzBrowserViewModel.URL_IG_SIGNUP) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Facebook Mobile (m.facebook.com)") },
                                    onClick = { onSelectQuickSite(JzBrowserViewModel.URL_FB_HOME) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Facebook 2FA Center") },
                                    onClick = { onSelectQuickSite(JzBrowserViewModel.URL_FB_TWO_FACTOR) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Instagram 2FA Center (Dark)") },
                                    onClick = { onSelectQuickSite(JzBrowserViewModel.URL_TWO_FACTOR_DARK) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Manage Accounts (Dark)") },
                                    onClick = { onSelectQuickSite(JzBrowserViewModel.URL_MANAGE_DARK) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Outlook Sign Up (Mail)") },
                                    onClick = { onSelectQuickSite("https://signup.live.com/") }
                                )
                                DropdownMenuItem(
                                    text = { Text("Check IP (api.ipify.org)") },
                                    onClick = { onSelectQuickSite("https://api.ipify.org") }
                                )
                                DropdownMenuItem(
                                    text = { Text("Whoer IP & Fingerprint") },
                                    onClick = { onSelectQuickSite("https://whoer.net/") }
                                )
                            }
                        }

                        BasicTextField(
                            value = uiState.urlInput,
                            onValueChange = onUrlChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                color = TextPrimary,
                                fontSize = 12.5.sp
                            ),
                            cursorBrush = SolidColor(CyanPrimary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onGoUrl() }),
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 6.dp)
                                .testTag("url_input")
                        ) { innerTextField ->
                            if (uiState.urlInput.isEmpty()) {
                                Text(
                                    stringResource(R.string.url_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontSize = 12.sp,
                                    color = TextMuted
                                )
                            }
                            innerTextField()
                        }

                        if (uiState.urlInput.isNotEmpty()) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .clickable { onUrlChange("") }
                            ) {
                                Icon(
                                    Icons.Rounded.Cancel,
                                    contentDescription = "Clear search",
                                    tint = TextMuted,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(31.dp)
                        .clip(CircleShape)
                        .border(1.dp, PillHighlightBorder, CircleShape)
                        .background(
                            Brush.verticalGradient(
                                listOf(BtnProxyOff, BtnProxyOn)
                            )
                        )
                        .clickable(onClick = onGoUrl)
                        .testTag("go_url_button")
                ) {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.action_go),
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Vivid Compact 4x3 Colored Action Grid
            AnimatedVisibility(
                visible = controlsExpanded,
                enter = expandVertically(spring(stiffness = Spring.StiffnessHigh)) + fadeIn(tween(120)),
                exit = shrinkVertically(spring(stiffness = Spring.StiffnessHigh)) + fadeOut(tween(100))
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    // Row 1: Delete | IG | FB | FB UID
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        GridActionPill(
                            label = "Delete",
                            icon = Icons.Rounded.DeleteSweep,
                            bgColor = BtnDeleteData,
                            tag = "btn_delete_data",
                            onClick = onDeleteData,
                            modifier = Modifier.weight(1f)
                        )
                        GridActionPill(
                            label = "IG",
                            icon = Icons.Rounded.Public,
                            drawableLogoRes = R.drawable.ic_logo_instagram,
                            bgColor = BtnIg,
                            tag = "btn_ig_home",
                            onClick = onOpenIg,
                            modifier = Modifier.weight(1f)
                        )
                        GridActionPill(
                            label = "FB",
                            icon = Icons.Rounded.Public,
                            drawableLogoRes = R.drawable.ic_logo_facebook,
                            bgColor = BtnFb,
                            tag = "btn_fb_home",
                            onClick = onOpenFb,
                            modifier = Modifier.weight(1f)
                        )
                        GridActionPill(
                            label = "FB UID",
                            icon = Icons.Rounded.Public,
                            drawableLogoRes = R.drawable.ic_logo_fb_uid,
                            bgColor = BtnFbUid,
                            tag = "btn_fb_uid",
                            onClick = onCopyFbUid,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Row 2: MAC | Desktop | Browser | Reload
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        GridActionPill(
                            label = "MAC",
                            icon = Icons.Rounded.Fingerprint,
                            bgColor = BtnMacChanger,
                            tag = "btn_mac_changer",
                            onClick = onMacReset,
                            modifier = Modifier.weight(1f)
                        )
                        GridActionPill(
                            label = if (uiState.desktopMode) "Desktop ON" else "Desktop",
                            icon = if (uiState.desktopMode) Icons.Rounded.DesktopWindows else Icons.Rounded.Smartphone,
                            bgColor = if (uiState.desktopMode) BtnDesktopActive else BtnDesktopOff,
                            tag = "btn_desktop_toggle",
                            onClick = onToggleDesktop,
                            modifier = Modifier.weight(1f)
                        )
                        GridActionPill(
                            label = "Browser",
                            icon = Icons.Rounded.Devices,
                            drawableLogoRes = activeBrowserBrand.logoRes,
                            bgColor = BtnCustomDevice,
                            tag = "btn_custom_device",
                            onClick = onOpenQuickBrowser,
                            modifier = Modifier.weight(1f)
                        )
                        GridActionPill(
                            label = "Reload",
                            icon = Icons.Rounded.Refresh,
                            bgColor = BtnReload,
                            tag = "btn_reload",
                            onClick = onReload,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Row 3: Copy Cookies | Cookies Login | Full Screen | Proxy
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        GridActionPill(
                            label = "Copy Cookies",
                            icon = Icons.Rounded.Cookie,
                            bgColor = BtnCopyCookies,
                            tag = "btn_copy_cookies",
                            onClick = onCopyCookies,
                            modifier = Modifier.weight(1f)
                        )
                        GridActionPill(
                            label = "Cookies Login",
                            icon = Icons.Rounded.Key,
                            bgColor = BtnSheet,
                            tag = "btn_cookies_login",
                            onClick = onOpenCookiesLogin,
                            modifier = Modifier.weight(1f)
                        )
                        GridActionPill(
                            label = "Full Screen",
                            icon = Icons.Rounded.Fullscreen,
                            bgColor = BtnClearView,
                            tag = "btn_clear_view",
                            onClick = onFullScreen,
                            modifier = Modifier.weight(1f)
                        )
                        GridActionPill(
                            label = if (uiState.proxyEnabled) "Proxy ON" else "Proxy",
                            icon = Icons.Rounded.VpnLock,
                            bgColor = if (uiState.proxyEnabled) EmeraldLive else BtnProxyOff,
                            tag = "btn_proxy_toggle",
                            onClick = onToggleProxy,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GridActionPill(
    label: String,
    icon: ImageVector,
    bgColor: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes drawableLogoRes: Int? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "pill_scale"
    )
    val animatedBg by animateColorAsState(
        targetValue = bgColor,
        animationSpec = tween(120),
        label = "pill_bg"
    )

    Box(
        modifier = modifier
            .scale(scale)
            .height(30.dp)
            .clip(RoundedCornerShape(50))
            .background(
                Brush.horizontalGradient(
                    listOf(
                        animatedBg,
                        animatedBg.copy(alpha = 0.86f)
                    )
                )
            )
            .border(0.8.dp, PillHighlightBorder.copy(alpha = 0.28f), RoundedCornerShape(50))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(color = Color.White),
                onClick = onClick
            )
            .testTag(tag)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 3.dp, vertical = 1.dp)
        ) {
            if (drawableLogoRes != null) {
                Image(
                    painter = painterResource(drawableLogoRes),
                    contentDescription = label,
                    modifier = Modifier.size(12.5.dp)
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
            }
            Spacer(Modifier.height(0.5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                fontSize = 8.2.sp,
                lineHeight = 9.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TopToggleChip(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = accentColor.copy(alpha = 0.16f),
        shape = RoundedCornerShape(50),
        border = BorderStroke(
            width = 1.dp,
            color = accentColor.copy(alpha = 0.72f)
        ),
        modifier = modifier
            .height(25.dp)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accentColor,
                modifier = Modifier.size(11.dp)
            )
            Spacer(Modifier.size(3.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BrowserBottomBar(
    canGoBack: Boolean,
    canGoForward: Boolean,
    isCheckingIp: Boolean,
    shieldActive: Boolean,
    zoomPercent: Int,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onHome: () -> Unit,
    onZoomOut: () -> Unit,
    onZoomIn: () -> Unit,
    onResetZoom: () -> Unit,
    onCheckIp: () -> Unit,
    onOpenShield: () -> Unit
) {
    Surface(
        color = SurfaceDock,
        border = BorderStroke(0.5.dp, BorderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 2.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                enabled = canGoBack,
                modifier = Modifier
                    .weight(1f)
                    .testTag("nav_back")
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = if (canGoBack) TextPrimary else TextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onForward,
                enabled = canGoForward,
                modifier = Modifier
                    .weight(1f)
                    .testTag("nav_forward")
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = "Forward",
                    tint = if (canGoForward) TextPrimary else TextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onHome,
                modifier = Modifier
                    .weight(1f)
                    .testTag("nav_home")
            ) {
                Icon(
                    Icons.Rounded.Home,
                    contentDescription = "Instagram Home",
                    tint = CyanPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = SurfaceCard,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .height(34.dp)
                    .testTag("zoom_pill_control")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 2.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(width = 30.dp, height = 34.dp)
                            .clickable(onClick = onZoomOut)
                            .testTag("nav_zoom_out")
                    ) {
                        Icon(
                            Icons.Rounded.Remove,
                            contentDescription = "Zoom out",
                            tint = TextPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(34.dp)
                            .clickable(onClick = onResetZoom)
                            .padding(horizontal = 4.dp)
                            .testTag("nav_zoom_reset")
                    ) {
                        Text(
                            text = "$zoomPercent%",
                            color = CyanPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(width = 30.dp, height = 34.dp)
                            .clickable(onClick = onZoomIn)
                            .testTag("nav_zoom_in")
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = "Zoom in",
                            tint = TextPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            IconButton(
                onClick = onCheckIp,
                enabled = !isCheckingIp,
                modifier = Modifier
                    .weight(1f)
                    .testTag("nav_check_ip")
            ) {
                Icon(
                    Icons.Rounded.Public,
                    contentDescription = "Check current IP",
                    tint = if (isCheckingIp) AmberWarn else TextPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onOpenShield,
                modifier = Modifier
                    .weight(1f)
                    .testTag("nav_shield")
            ) {
                Icon(
                    Icons.Rounded.Shield,
                    contentDescription = "Browser & Privacy Shield",
                    tint = if (shieldActive) EmeraldLive else TextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
