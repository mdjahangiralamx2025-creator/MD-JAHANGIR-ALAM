package com.example.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.HttpAuthHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.engine.CookieSnapshot
import com.example.engine.WebViewPrivacyController
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BtnAutoName
import com.example.ui.theme.BtnAutoUser
import com.example.ui.theme.BtnClearView
import com.example.ui.theme.BtnCopyCookies
import com.example.ui.theme.BtnCustomDevice
import com.example.ui.theme.BtnDeleteData
import com.example.ui.theme.BtnDesktopActive
import com.example.ui.theme.BtnDesktopOff
import com.example.ui.theme.BtnMacChanger
import com.example.ui.theme.BtnNext
import com.example.ui.theme.BtnProxyOff
import com.example.ui.theme.BtnProxyOn
import com.example.ui.theme.BtnReload
import com.example.ui.theme.BtnSheet
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceDock
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MainBrowserScreen(
    viewModel: JzBrowserViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showProxySheet by remember { mutableStateOf(false) }
    var showDeviceSheet by remember { mutableStateOf(false) }
    var showSessionSheet by remember { mutableStateOf(false) }
    var cookieDialogSnapshot by remember { mutableStateOf<CookieSnapshot?>(null) }
    var showQuickSitesMenu by remember { mutableStateOf(false) }

    var webViewInstance by remember { mutableStateOf<WebView?>(null) }
    var filePathCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    val fileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        filePathCallback?.onReceiveValue(uris.toTypedArray())
        filePathCallback = null
    }

    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is BrowserEffect.ShowMessage -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(effect.text)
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
                is BrowserEffect.EvaluateJs -> {
                    webViewInstance?.evaluateJavascript(effect.script, null)
                }
                is BrowserEffect.ShareCsvIntent -> {
                    context.startActivity(effect.intent)
                }
            }
        }
    }

    BackHandler(
        enabled = uiState.canGoBack || uiState.isToolsHidden || showProxySheet || showDeviceSheet || showSessionSheet
    ) {
        when {
            showProxySheet -> showProxySheet = false
            showDeviceSheet -> showDeviceSheet = false
            showSessionSheet -> showSessionSheet = false
            uiState.canGoBack -> viewModel.goBack()
            uiState.isToolsHidden -> viewModel.toggleToolsHidden(false)
        }
    }

    Scaffold(
        containerColor = ObsidianBg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (!uiState.isToolsHidden) {
                BrowserBottomBar(
                    canGoBack = uiState.canGoBack,
                    canGoForward = uiState.canGoForward,
                    isCheckingIp = uiState.isCheckingIp,
                    shieldActive = uiState.fingerprintShield,
                    onBack = { viewModel.goBack() },
                    onForward = { viewModel.goForward() },
                    onHome = { viewModel.goHome() },
                    onCheckIp = { viewModel.checkCurrentExitIp() },
                    onOpenShield = { showDeviceSheet = true },
                    onQuickSave = { showSessionSheet = true }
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
                if (!uiState.isToolsHidden) {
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
                        onOpenDeviceSheet = { showDeviceSheet = true },
                        onCollapseTools = { viewModel.toggleToolsHidden(true) },
                        onDeleteData = { viewModel.deleteAllData(reloadAfter = true) },
                        onCopyCookies = {
                            val snap = viewModel.copyActiveCookies()
                            if (snap.rawCookieHeader.isNotBlank()) {
                                cookieDialogSnapshot = snap
                            }
                        },
                        onMacReset = { viewModel.rotateVirtualMacAndIdentity() },
                        onToggleDesktop = { viewModel.toggleDesktopMode() },
                        onAutoName = { viewModel.generateAndFillName() },
                        onAutoUser = { viewModel.generateAndFillUsername() },
                        onToggleProxy = {
                            val toggled = viewModel.toggleProxy()
                            if (!toggled) {
                                showProxySheet = true
                            }
                        },
                        onClearView = { viewModel.toggleToolsHidden(true) },
                        onOpenSheet = { showSessionSheet = true },
                        onNextSession = { viewModel.runNextSessionWorkflow() },
                        onReload = { viewModel.reloadOrStop() }
                    )
                } else {
                    Spacer(Modifier.statusBarsPadding())
                }

                if (uiState.isLoading) {
                    LinearProgressIndicator(
                        progress = { (uiState.loadProgress / 100f).coerceIn(0.05f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp),
                        color = CyanPrimary,
                        trackColor = SurfaceCard
                    )
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("jz_webview"),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                webViewInstance = this
                                viewModel.attachWebView(this)
                                webViewClient = object : WebViewClient() {
                                    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                                        super.onPageStarted(view, url, favicon)
                                        viewModel.updateWebNavigationState(
                                            url = url,
                                            title = view.title,
                                            progress = 15,
                                            isLoading = true,
                                            canGoBack = view.canGoBack(),
                                            canGoForward = view.canGoForward()
                                        )
                                        val latest = viewModel.uiState.value
                                        val shieldJs = WebViewPrivacyController.buildAntiCorrelationJs(
                                            profile = latest.selectedDevice,
                                            identity = latest.virtualIdentity,
                                            desktopMode = latest.desktopMode,
                                            shieldEnabled = latest.fingerprintShield,
                                            blockWebRtc = latest.fingerprintShield && latest.proxyEnabled
                                        )
                                        if (shieldJs.isNotEmpty()) {
                                            view.evaluateJavascript(shieldJs, null)
                                        }
                                    }

                                    override fun onPageFinished(view: WebView, url: String?) {
                                        super.onPageFinished(view, url)
                                        viewModel.updateWebNavigationState(
                                            url = url,
                                            title = view.title,
                                            progress = 100,
                                            isLoading = false,
                                            canGoBack = view.canGoBack(),
                                            canGoForward = view.canGoForward()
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
                                        viewModel.updateWebNavigationState(
                                            url = view.url,
                                            title = view.title,
                                            progress = newProgress,
                                            isLoading = newProgress < 100,
                                            canGoBack = view.canGoBack(),
                                            canGoForward = view.canGoForward()
                                        )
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
                                }
                                loadUrl(uiState.currentUrl)
                            }
                        },
                        update = { view ->
                            webViewInstance = view
                        }
                    )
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
                    color = SurfaceDock.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, CyanPrimary),
                    shadowElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier
                            .clickable { viewModel.toggleToolsHidden(false) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Rounded.ExpandMore,
                            contentDescription = "Show JZ Pro tools",
                            tint = CyanPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "JZ Pro • S${uiState.sessionNumber}",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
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
            lastExitIp = uiState.lastExitIp,
            isCheckingIp = uiState.isCheckingIp,
            onDismiss = { showProxySheet = false },
            onImportProxies = viewModel::importProxies,
            onSelectProxy = { item, enable -> viewModel.selectProxyAndApply(item, enable) },
            onDisableProxy = { viewModel.toggleProxy() },
            onTestProxy = viewModel::testSingleProxy,
            onDeleteProxy = viewModel::deleteProxy,
            onClearAll = viewModel::clearAllProxies,
            onCheckCurrentIp = { viewModel.checkCurrentExitIp() }
        )
    }

    if (showDeviceSheet) {
        DeviceAndIdentitySheet(
            selectedDevice = uiState.selectedDevice,
            customUserAgent = uiState.customUserAgent,
            fingerprintShield = uiState.fingerprintShield,
            autoRotateOnNext = uiState.autoRotateOnNext,
            sessionNumber = uiState.sessionNumber,
            virtualMac = uiState.virtualIdentity.virtualMac,
            deviceSerial = uiState.virtualIdentity.deviceSerial,
            onDismiss = { showDeviceSheet = false },
            onSelectDevice = viewModel::selectDeviceProfile,
            onToggleShield = viewModel::toggleFingerprintShield,
            onToggleAutoRotate = viewModel::toggleAutoRotateOnNext,
            onSelectSession = viewModel::switchSessionNumber
        )
    }

    if (showSessionSheet) {
        SessionSheetModal(
            uiState = uiState,
            onDismiss = { showSessionSheet = false },
            onSaveEntry = viewModel::saveCurrentSessionToSheet,
            onCopyText = { label, text ->
                viewModel.copyToClipboard(label, text)
            },
            onDeleteEntry = viewModel::deleteSheetEntry,
            onClearAll = viewModel::clearAllSheetEntries,
            onExportCsv = viewModel::exportSheetAsCsv
        )
    }

    cookieDialogSnapshot?.let { snap ->
        AlertDialog(
            onDismissRequest = { cookieDialogSnapshot = null },
            containerColor = SurfaceDock,
            title = {
                Text(
                    text = if (snap.hasSessionId) "Live Session Cookies Copied" else "Cookies Copied (${snap.cookieCount})",
                    style = MaterialTheme.typography.titleMedium
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (snap.dsUserId.isNotBlank()) {
                        Text(
                            text = "Account ID (ds_user_id): ${snap.dsUserId}",
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldLive
                        )
                    }
                    Surface(
                        color = SurfaceCard,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BorderSubtle)
                    ) {
                        Text(
                            text = snap.rawCookieHeader.take(360) + if (snap.rawCookieHeader.length > 360) "..." else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        cookieDialogSnapshot = null
                        showSessionSheet = true
                    }
                ) {
                    Text("Save to Sheet")
                }
            },
            dismissButton = {
                TextButton(onClick = { cookieDialogSnapshot = null }) {
                    Text("Close")
                }
            }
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
    onOpenDeviceSheet: () -> Unit,
    onCollapseTools: () -> Unit,
    onDeleteData: () -> Unit,
    onCopyCookies: () -> Unit,
    onMacReset: () -> Unit,
    onToggleDesktop: () -> Unit,
    onAutoName: () -> Unit,
    onAutoUser: () -> Unit,
    onToggleProxy: () -> Unit,
    onClearView: () -> Unit,
    onOpenSheet: () -> Unit,
    onNextSession: () -> Unit,
    onReload: () -> Unit
) {
    var controlsExpanded by remember { mutableStateOf(true) }

    Surface(
        color = SurfaceDock,
        shadowElevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Header row: Brand + Session Badge + IP/Proxy pill + Collapse tools
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            Brush.linearGradient(listOf(CyanPrimary, CoralAccent))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "JZ",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = ObsidianBg
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Surface(
                            color = SurfaceElevated,
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .clickable(onClick = onOpenDeviceSheet)
                                .testTag("session_badge")
                        ) {
                            Text(
                                text = "S${uiState.sessionNumber} • ${uiState.selectedDevice.name.substringBefore(" ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanPrimary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "MAC ${uiState.virtualIdentity.virtualMac}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Active Proxy / IP Pill
                Surface(
                    color = if (uiState.proxyEnabled) BtnProxyOn.copy(alpha = 0.2f) else SurfaceCard,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(
                        1.dp,
                        if (uiState.proxyEnabled) CyanPrimary else BorderSubtle
                    ),
                    modifier = Modifier
                        .clickable(onClick = onOpenProxySheet)
                        .testTag("header_proxy_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Rounded.VpnKey,
                            contentDescription = "Proxy settings",
                            tint = if (uiState.proxyEnabled) CyanPrimary else TextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = when {
                                uiState.proxyEnabled && uiState.lastExitIp.isNotBlank() -> uiState.lastExitIp
                                uiState.proxyEnabled && uiState.activeProxy != null -> uiState.activeProxy.host
                                uiState.lastExitIp.isNotBlank() -> "Direct (${uiState.lastExitIp})"
                                else -> "Proxy Setup"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (uiState.proxyEnabled) CyanPrimary else TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = { controlsExpanded = !controlsExpanded },
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("toggle_grid_btn")
                ) {
                    Icon(
                        imageVector = if (controlsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.Tune,
                        contentDescription = "Toggle control buttons",
                        tint = TextSecondary
                    )
                }
            }

            // URL Bar + Go
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    color = SurfaceCard,
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            IconButton(
                                onClick = { onToggleQuickSites(true) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Language,
                                    contentDescription = "Quick sites",
                                    tint = CyanPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showQuickSitesMenu,
                                onDismissRequest = { onToggleQuickSites(false) }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Instagram (www)") },
                                    onClick = { onSelectQuickSite("https://www.instagram.com/") }
                                )
                                DropdownMenuItem(
                                    text = { Text("Instagram Sign Up") },
                                    onClick = { onSelectQuickSite("https://www.instagram.com/accounts/emailsignup/") }
                                )
                                DropdownMenuItem(
                                    text = { Text("Check IP (ipify)") },
                                    onClick = { onSelectQuickSite("https://api.ipify.org") }
                                )
                                DropdownMenuItem(
                                    text = { Text("Whoer IP & Fingerprint") },
                                    onClick = { onSelectQuickSite("https://whoer.net/") }
                                )
                                DropdownMenuItem(
                                    text = { Text("BrowserLeaks WebRTC") },
                                    onClick = { onSelectQuickSite("https://browserleaks.com/webrtc") }
                                )
                            }
                        }

                        BasicTextField(
                            value = uiState.urlInput,
                            onValueChange = onUrlChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                            cursorBrush = SolidColor(CyanPrimary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { onGoUrl() }),
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp)
                                .testTag("url_input")
                        ) { innerTextField ->
                            if (uiState.urlInput.isEmpty()) {
                                Text(
                                    stringResource(R.string.url_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextMuted
                                )
                            }
                            innerTextField()
                        }
                    }
                }

                FilledTonalIconButton(
                    onClick = onGoUrl,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = BtnProxyOn,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("go_url_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(R.string.action_go)
                    )
                }
            }

            // 3 x 4 Multi-Browser Control Grid
            AnimatedVisibility(
                visible = controlsExpanded,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        GridActionPill(
                            label = stringResource(R.string.action_delete_data),
                            color = BtnDeleteData,
                            tag = "btn_delete_data",
                            onClick = onDeleteData,
                            modifier = Modifier.weight(1f)
                        )
                        GridActionPill(
                            label = stringResource(R.string.action_copy_cookies),
                            color = BtnCopyCookies,
                            tag = "btn_copy_cookies",
                            onClick = onCopyCookies,
                            modifier = Modifier.weight(1f)
                        )
                        GridActionPill(
                            label = stringResource(R.string.action_mac_changer),
                            color = BtnMacChanger,
                            tag = "btn_mac_changer",
                            onClick = onMacReset,
                            modifier = Modifier.weight(1f)
                        )
                        GridActionPill(
                            label = if (uiState.desktopMode) {
                                stringResource(R.string.action_desktop_on)
                            } else {
                                stringResource(R.string.action_desktop_off)
                            },
                            color = if (uiState.desktopMode) BtnDesktopActive else BtnDesktopOff,
                            tag = "btn_desktop_toggle",
                            onClick = onToggleDesktop,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        GridActionPill(
                            label = stringResource(R.string.action_auto_name),
                            color = BtnAutoName,
                            tag = "btn_auto_name",
                            onClick = onAutoName,
                            modifier = Modifier.weight(1f)
                        )
                        GridActionPill(
                            label = stringResource(R.string.action_auto_user),
                            color = BtnAutoUser,
                            tag = "btn_auto_user",
                            onClick = onAutoUser,
                            modifier = Modifier.weight(1f)
                        )
                        GridActionPill(
                            label = stringResource(R.string.action_custom_device),
                            color = BtnCustomDevice,
                            tag = "btn_custom_device",
                            onClick = onOpenDeviceSheet,
                            modifier = Modifier.weight(1f)
                        )
                        GridActionPill(
                            label = if (uiState.proxyEnabled) {
                                stringResource(R.string.action_proxy_on)
                            } else {
                                stringResource(R.string.action_proxy_off)
                            },
                            color = if (uiState.proxyEnabled) EmeraldLive else BtnProxyOff,
                            tag = "btn_proxy_toggle",
                            onClick = onToggleProxy,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        GridActionPill(
                            label = stringResource(R.string.action_clear_view),
                            color = BtnClearView,
                            tag = "btn_clear_view",
                            onClick = onClearView,
                            modifier = Modifier.weight(1f)
                        )
                        GridActionPill(
                            label = "${stringResource(R.string.action_sheet)} (${uiState.sheetEntries.size})",
                            color = BtnSheet,
                            tag = "btn_sheet",
                            onClick = onOpenSheet,
                            modifier = Modifier.weight(1f)
                        )
                        GridActionPill(
                            label = stringResource(R.string.action_next),
                            color = BtnNext,
                            tag = "btn_next",
                            onClick = onNextSession,
                            modifier = Modifier.weight(1f)
                        )
                        GridActionPill(
                            label = stringResource(R.string.action_reload),
                            color = BtnReload,
                            tag = "btn_reload",
                            onClick = onReload,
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
    color: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = color,
        shape = RoundedCornerShape(9.dp),
        modifier = modifier
            .heightIn(min = 42.dp)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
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
    onBack: () -> Unit,
    onForward: () -> Unit,
    onHome: () -> Unit,
    onCheckIp: () -> Unit,
    onOpenShield: () -> Unit,
    onQuickSave: () -> Unit
) {
    Surface(
        color = SurfaceDock,
        border = BorderStroke(0.5.dp, BorderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                enabled = canGoBack,
                modifier = Modifier.testTag("nav_back")
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = if (canGoBack) TextPrimary else TextMuted
                )
            }
            IconButton(
                onClick = onForward,
                enabled = canGoForward,
                modifier = Modifier.testTag("nav_forward")
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = "Forward",
                    tint = if (canGoForward) TextPrimary else TextMuted
                )
            }
            IconButton(
                onClick = onHome,
                modifier = Modifier.testTag("nav_home")
            ) {
                Icon(
                    Icons.Rounded.Home,
                    contentDescription = "Instagram Home",
                    tint = CyanPrimary
                )
            }
            IconButton(
                onClick = onCheckIp,
                enabled = !isCheckingIp,
                modifier = Modifier.testTag("nav_check_ip")
            ) {
                Icon(
                    Icons.Rounded.Public,
                    contentDescription = "Check current IP",
                    tint = if (isCheckingIp) AmberWarn else TextPrimary
                )
            }
            IconButton(
                onClick = onOpenShield,
                modifier = Modifier.testTag("nav_shield")
            ) {
                Icon(
                    Icons.Rounded.Shield,
                    contentDescription = "Privacy shield & sessions",
                    tint = if (shieldActive) EmeraldLive else TextMuted
                )
            }
            IconButton(
                onClick = onQuickSave,
                modifier = Modifier.testTag("nav_save_sheet")
            ) {
                Icon(
                    Icons.Rounded.BookmarkAdd,
                    contentDescription = "Save to Sheet",
                    tint = CoralAccent
                )
            }
        }
    }
}
