package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.webkit.WebView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.JzRepository
import com.example.engine.CookieSnapshot
import com.example.engine.GeckoCookieBridge
import com.example.engine.GeckoEngineController
import com.example.engine.ProxyCheckResult
import com.example.engine.ProxyNetworkEngine
import com.example.engine.TwoFactorKeyExtractor
import com.example.engine.WebViewPrivacyController
import org.mozilla.geckoview.GeckoSession
import com.example.model.CookieInputParser
import com.example.model.CookieSiteTarget
import com.example.model.DeviceProfile
import com.example.model.DeviceProfileCatalog
import com.example.model.IdentityGenerator
import com.example.model.ProxyItem
import com.example.model.ProxyParser
import com.example.model.ProxyScheme
import com.example.model.VirtualIdentity
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

data class BrowserUiState(
    val urlInput: String = "",
    val currentUrl: String = "https://www.instagram.com/",
    val pageTitle: String = "Instagram",
    val loadProgress: Int = 0,
    val isLoading: Boolean = false,
    val isSlowLoading: Boolean = false,
    val pageError: String? = null,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isToolsHidden: Boolean = false,
    val webViewEpoch: Int = 0,
    val proxies: List<ProxyItem> = emptyList(),
    val activeProxy: ProxyItem? = null,
    val proxyEnabled: Boolean = false,
    val isValidatingProxy: Boolean = false,
    val proxyValidationError: String? = null,
    val desktopMode: Boolean = false,
    val desktopZoomPercent: Int = WebViewPrivacyController.DEFAULT_DESKTOP_ZOOM_PERCENT,
    val mobileZoomPercent: Int = WebViewPrivacyController.DEFAULT_MOBILE_ZOOM_PERCENT,
    val zoomPercent: Int = WebViewPrivacyController.DEFAULT_MOBILE_ZOOM_PERCENT,
    val nativeStealthMode: Boolean = false,
    val fingerprintShield: Boolean = true,
    val autoMacOnDeleteEnabled: Boolean = true,
    val autoMac10sEnabled: Boolean = false,
    val autoRotateProxyOnDelete: Boolean = false,
    val softwareRenderMode: Boolean = false,
    val autoTwoFactorEnabled: Boolean = false,
    val selectedBrowserId: String = "firefox",
    val selectedPhoneId: String = "s25_ultra",
    val selectedDevice: DeviceProfile = DeviceProfileCatalog.buildProfile("firefox", "s25_ultra"),
    val customUserAgent: String = "",
    val virtualIdentity: VirtualIdentity = IdentityGenerator.randomVirtualIdentity(),
    val sessionNumber: Int = 1,
    val lastExitIp: String = "",
    val isCheckingIp: Boolean = false,
    val activeCookiePreview: CookieSnapshot? = null,
    val showStartupTelegramNotice: Boolean = true,
    val darkModeEnabled: Boolean = true
) {
    val isGeckoEngine: Boolean
        get() = true
}

sealed interface BrowserEffect {
    data class ShowTopStatus(val text: String) : BrowserEffect
    data class LoadUrl(val url: String) : BrowserEffect
    data object ReloadWebView : BrowserEffect
    data object GoBackWebView : BrowserEffect
    data object GoForwardWebView : BrowserEffect
    data object ZoomInWebView : BrowserEffect
    data object ZoomOutWebView : BrowserEffect
    data class EvaluateJs(val script: String) : BrowserEffect
}

class JzBrowserViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        const val URL_IG_HOME = "https://www.instagram.com/"
        const val URL_IG_SIGNUP = "https://www.instagram.com/accounts/emailsignup/"
        const val URL_FB_HOME = "https://m.facebook.com/"
        const val URL_TWO_FACTOR_DARK =
            "https://accountscenter.instagram.com/password_and_security/two_factor/?theme=dark"
        const val URL_FB_TWO_FACTOR =
            "https://accountscenter.facebook.com/password_and_security/two_factor"
        const val URL_ACCOUNT_OVERVIEW =
            "https://accountscenter.instagram.com/account_overview/"
        const val URL_MANAGE_DARK =
            "https://accountscenter.instagram.com/manage/?theme=dark"
        const val TELEGRAM_URL = "https://t.me/EasyIncomeJobs"
        private const val AUTO_MAC_INTERVAL_MS = 10_000L
    }

    private val repository = JzRepository(application.applicationContext)

    private val _transient = MutableStateFlow(TransientState())
    private val _effects = MutableSharedFlow<BrowserEffect>(extraBufferCapacity = 16)
    val effects = _effects.asSharedFlow()

    private data class TransientState(
        val urlInput: String = "",
        val currentUrl: String = "https://www.instagram.com/",
        val pageTitle: String = "Instagram",
        val loadProgress: Int = 0,
        val isLoading: Boolean = false,
        val isSlowLoading: Boolean = false,
        val pageError: String? = null,
        val canGoBack: Boolean = false,
        val canGoForward: Boolean = false,
        val isToolsHidden: Boolean = false,
        val webViewEpoch: Int = 0,
        val isValidatingProxy: Boolean = false,
        val proxyValidationError: String? = null,
        val virtualIdentity: VirtualIdentity = IdentityGenerator.randomVirtualIdentity(),
        val lastExitIp: String = "",
        val isCheckingIp: Boolean = false,
        val activeCookiePreview: CookieSnapshot? = null,
        val showStartupTelegramNotice: Boolean = true
    )

    val uiState: StateFlow<BrowserUiState> = combine(
        repository.settingsFlow,
        _transient
    ) { persisted, t ->
        val activeProxy = persisted.proxies.firstOrNull { it.id == persisted.activeProxyId }
            ?: persisted.proxies.firstOrNull()
        val device = DeviceProfileCatalog.buildProfile(
            browserId = persisted.selectedBrowserId,
            phoneId = persisted.selectedPhoneId,
            customUa = persisted.customUserAgent
        )
        BrowserUiState(
            urlInput = t.urlInput,
            currentUrl = t.currentUrl,
            pageTitle = t.pageTitle,
            loadProgress = t.loadProgress,
            isLoading = t.isLoading,
            isSlowLoading = t.isSlowLoading,
            pageError = t.pageError,
            canGoBack = t.canGoBack,
            canGoForward = t.canGoForward,
            isToolsHidden = t.isToolsHidden,
            webViewEpoch = t.webViewEpoch,
            proxies = persisted.proxies,
            activeProxy = activeProxy,
            proxyEnabled = persisted.proxyEnabled && activeProxy != null,
            isValidatingProxy = t.isValidatingProxy,
            proxyValidationError = t.proxyValidationError,
            desktopMode = persisted.desktopMode,
            desktopZoomPercent = persisted.desktopZoomPercent,
            mobileZoomPercent = persisted.mobileZoomPercent,
            zoomPercent = if (persisted.desktopMode) persisted.desktopZoomPercent else persisted.mobileZoomPercent,
            nativeStealthMode = persisted.nativeStealthMode,
            fingerprintShield = persisted.fingerprintShield,
            autoMacOnDeleteEnabled = persisted.autoMacOnDeleteEnabled,
            autoMac10sEnabled = persisted.autoMac10sEnabled,
            autoRotateProxyOnDelete = persisted.autoRotateProxyOnDelete,
            softwareRenderMode = persisted.softwareRenderMode,
            autoTwoFactorEnabled = persisted.autoTwoFactorEnabled,
            selectedBrowserId = persisted.selectedBrowserId,
            selectedPhoneId = persisted.selectedPhoneId,
            selectedDevice = device,
            customUserAgent = persisted.customUserAgent,
            virtualIdentity = t.virtualIdentity,
            sessionNumber = persisted.activeSessionNumber,
            lastExitIp = t.lastExitIp,
            isCheckingIp = t.isCheckingIp,
            activeCookiePreview = t.activeCookiePreview,
            showStartupTelegramNotice = t.showStartupTelegramNotice,
            darkModeEnabled = persisted.darkModeEnabled
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BrowserUiState()
    )

    private var webViewRef: WebView? = null
    private var geckoSessionRef: GeckoSession? = null
    private var hasRedirectedThisSession = false
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var lastNetworkSignature: String = ""
    private var loadingWatchdogJob: Job? = null
    private var silentIpJob: Job? = null
    private var networkChangeJob: Job? = null
    private var proxyValidationJob: Job? = null
    private var lastAutoReloadAtMs: Long = 0L
    private var lastSilentIpCheckAtMs: Long = 0L

    init {
        GeckoCookieBridge.setCopyBridgeListener { raw ->
            copyFromWebBridge(raw)
        }
        viewModelScope.launch {
            val persisted = repository.settingsFlow.first()
            val savedProxy = persisted.proxies.firstOrNull { it.id == persisted.activeProxyId }
                ?: persisted.proxies.firstOrNull()
            if (persisted.proxyEnabled && savedProxy != null) {
                val ipCheck = ProxyNetworkEngine.checkExitIp(savedProxy)
                if (ipCheck.success) {
                    _transient.update { it.copy(lastExitIp = ipCheck.ipAddress) }
                }
                val res = ProxyNetworkEngine.applyWebViewProxy(savedProxy, true)
                if (res.success) {
                    reloadCurrentOrLoad("https://www.instagram.com/")
                } else {
                    ProxyNetworkEngine.applyWebViewProxy(null, false)
                    repository.setProxyState(false, savedProxy.id)
                }
            } else {
                // Ensure no stale WebView proxy override lingers so VPN / direct traffic works cleanly
                ProxyNetworkEngine.applyWebViewProxy(null, false)
                refreshExitIpSilently(delayMs = 400L)
            }
        }

        registerVpnAndNetworkWatcher()

        // Optional background 10s Auto MAC rotation (only active if user explicitly enables it)
        viewModelScope.launch {
            while (isActive) {
                delay(AUTO_MAC_INTERVAL_MS)
                val state = uiState.value
                if (state.autoMac10sEnabled) {
                    val rotated = IdentityGenerator.randomVirtualIdentity(state.selectedDevice.id)
                    _transient.update { it.copy(virtualIdentity = rotated) }
                    if (state.fingerprintShield && (!state.nativeStealthMode || state.desktopMode)) {
                        _effects.tryEmit(
                            BrowserEffect.EvaluateJs(
                                WebViewPrivacyController.buildDynamicIdentityRefreshJs(rotated)
                            )
                        )
                    }
                }
            }
        }
    }

    private fun registerVpnAndNetworkWatcher() {
        runCatching {
            val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    handleNetworkChange(cm, network)
                }

                override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                    handleNetworkChange(cm, network, capabilities)
                }
            }
            networkCallback = cb
            cm.registerDefaultNetworkCallback(cb)
        }
    }

    private fun handleNetworkChange(
        cm: ConnectivityManager,
        network: Network,
        knownCaps: NetworkCapabilities? = null
    ) {
        val caps = knownCaps ?: runCatching { cm.getNetworkCapabilities(network) }.getOrNull() ?: return
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return
        val hasVpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        val sig = "${network}_${hasVpn}"
        if (sig == lastNetworkSignature) return
        val isFirstEvent = lastNetworkSignature.isEmpty()
        lastNetworkSignature = sig
        if (isFirstEvent) return

        networkChangeJob?.cancel()
        networkChangeJob = viewModelScope.launch {
            // Debounce VPN/network routing transitions so Instagram never receives duplicate burst hits
            delay(900L)
            val state = uiState.value
            if (!state.proxyEnabled) {
                ProxyNetworkEngine.applyWebViewProxy(null, false)
            }
            val wv = webViewRef
            refreshExitIpSilently(delayMs = 200L, force = true)
            val curWvUrl = wv?.url
            val isStuckOnBlank = curWvUrl.isNullOrBlank() ||
                curWvUrl == "about:blank" ||
                curWvUrl.startsWith("https://jzpro.local", ignoreCase = true)
            val now = System.currentTimeMillis()
            if (wv != null &&
                (now - lastAutoReloadAtMs > 3_000L) &&
                (state.pageError != null || isStuckOnBlank)
            ) {
                lastAutoReloadAtMs = now
                // Flush stale pre-VPN socket pools only when recovering a failed/stuck page
                wv.setNetworkAvailable(false)
                wv.setNetworkAvailable(true)
                _transient.update {
                    it.copy(
                        pageError = null,
                        isSlowLoading = false,
                        isLoading = true,
                        loadProgress = 12
                    )
                }
                restartLoadingWatchdog()
                val target = curWvUrl?.takeIf {
                    it.startsWith("http") && !it.startsWith("https://jzpro.local", ignoreCase = true)
                } ?: state.currentUrl
                wv.stopLoading()
                wv.loadUrl(normalizeUrl(target))
            }
        }
    }

    private fun refreshExitIpSilently(delayMs: Long = 0L, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && (now - lastSilentIpCheckAtMs < 8_000L)) return
        lastSilentIpCheckAtMs = now
        silentIpJob?.cancel()
        silentIpJob = viewModelScope.launch {
            if (delayMs > 0L) delay(delayMs)
            val state = uiState.value
            val proxyToCheck = if (state.proxyEnabled) state.activeProxy else null
            val res = ProxyNetworkEngine.checkExitIp(proxyToCheck)
            if (res.success && res.ipAddress.isNotBlank()) {
                _transient.update { it.copy(lastExitIp = res.ipAddress) }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        loadingWatchdogJob?.cancel()
        silentIpJob?.cancel()
        networkChangeJob?.cancel()
        proxyValidationJob?.cancel()
        runCatching {
            val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            networkCallback?.let { cm?.unregisterNetworkCallback(it) }
        }
        networkCallback = null
    }

    private fun restartLoadingWatchdog() {
        loadingWatchdogJob?.cancel()
        loadingWatchdogJob = viewModelScope.launch {
            delay(5_000L)
            val mid = uiState.value
            if (mid.isLoading && mid.loadProgress <= 25 && mid.pageError == null) {
                webViewRef?.setNetworkAvailable(true)
            }
            delay(7_000L)
            val late = uiState.value
            if (late.isLoading && late.loadProgress <= 25 && late.pageError == null) {
                _transient.update { it.copy(isSlowLoading = true) }
            }
        }
    }

    private fun stopLoadingWatchdog() {
        loadingWatchdogJob?.cancel()
        loadingWatchdogJob = null
    }

    fun dismissStartupTelegramNotice() {
        _transient.update { it.copy(showStartupTelegramNotice = false) }
    }

    fun attachWebView(webView: WebView) {
        geckoSessionRef = null
        webViewRef = webView
        webView.setNetworkAvailable(true)
        val state = uiState.value
        syncWarmWebViewConfig(
            webView = webView,
            profile = state.selectedDevice,
            identity = state.virtualIdentity,
            desktopMode = state.desktopMode,
            shieldEnabled = state.fingerprintShield,
            softwareRenderMode = state.softwareRenderMode,
            nativeStealthMode = state.nativeStealthMode,
            proxyEnabled = state.proxyEnabled
        )
    }

    fun attachGeckoSession(session: GeckoSession) {
        webViewRef = null
        geckoSessionRef = session
        val state = uiState.value
        GeckoEngineController.applySessionMode(
            session = session,
            desktopMode = state.desktopMode,
            customUserAgent = if (state.selectedDevice.isCustom) state.customUserAgent else null
        )
    }

    fun detachGeckoSession(session: GeckoSession) {
        if (geckoSessionRef === session) {
            geckoSessionRef = null
        }
    }

    private fun syncWarmWebViewConfig(
        webView: WebView,
        profile: DeviceProfile,
        identity: VirtualIdentity,
        desktopMode: Boolean,
        shieldEnabled: Boolean,
        softwareRenderMode: Boolean,
        nativeStealthMode: Boolean,
        proxyEnabled: Boolean,
        targetUrl: String? = null,
        desktopZoomPercent: Int = uiState.value.desktopZoomPercent,
        mobileZoomPercent: Int = uiState.value.mobileZoomPercent
    ) {
        WebViewPrivacyController.configureWebViewSettings(
            webView = webView,
            profile = profile,
            desktopMode = desktopMode,
            softwareRenderMode = softwareRenderMode,
            nativeStealthMode = nativeStealthMode,
            targetUrl = targetUrl,
            desktopZoomPercent = desktopZoomPercent,
            mobileZoomPercent = mobileZoomPercent,
            darkModeEnabled = uiState.value.darkModeEnabled
        )
        WebViewPrivacyController.attachDocumentStartShield(
            webView = webView,
            profile = profile,
            identity = identity,
            desktopMode = desktopMode,
            shieldEnabled = shieldEnabled,
            blockWebRtc = shieldEnabled,
            nativeStealthMode = nativeStealthMode
        )
    }

    private fun reloadCurrentOrLoad(
        targetUrl: String?,
        profile: DeviceProfile = uiState.value.selectedDevice,
        identity: VirtualIdentity = uiState.value.virtualIdentity,
        desktopMode: Boolean = uiState.value.desktopMode,
        shieldEnabled: Boolean = uiState.value.fingerprintShield,
        softwareRenderMode: Boolean = uiState.value.softwareRenderMode,
        nativeStealthMode: Boolean = uiState.value.nativeStealthMode,
        proxyEnabled: Boolean = uiState.value.proxyEnabled,
        desktopZoomPercent: Int = uiState.value.desktopZoomPercent,
        mobileZoomPercent: Int = uiState.value.mobileZoomPercent
    ) {
        val gs = geckoSessionRef
        if (GeckoEngineController.isGeckoBrowser(profile.browserId)) {
            val urlToLoad = targetUrl ?: uiState.value.currentUrl
            _transient.update {
                it.copy(
                    currentUrl = urlToLoad,
                    pageError = null,
                    isSlowLoading = false,
                    loadProgress = 12,
                    isLoading = true
                )
            }
            if (gs != null && gs.isOpen) {
                GeckoEngineController.applySessionMode(
                    session = gs,
                    desktopMode = desktopMode,
                    customUserAgent = if (profile.isCustom) profile.mobileUserAgent else null
                )
                restartLoadingWatchdog()
                runCatching {
                    gs.stop()
                    gs.loadUri(normalizeUrl(urlToLoad))
                }
            } else {
                _transient.update { it.copy(webViewEpoch = it.webViewEpoch + 1) }
            }
            return
        }

        val wv = webViewRef
        if (wv == null) {
            _transient.update {
                it.copy(
                    currentUrl = targetUrl ?: it.currentUrl,
                    pageError = null,
                    isSlowLoading = false,
                    webViewEpoch = it.webViewEpoch + 1
                )
            }
            return
        }
        wv.setNetworkAvailable(true)
        val urlToLoad = targetUrl ?: wv.url?.takeIf {
            it.startsWith("http") && !it.startsWith("https://jzpro.local", ignoreCase = true)
        } ?: uiState.value.currentUrl
        syncWarmWebViewConfig(
            webView = wv,
            profile = profile,
            identity = identity,
            desktopMode = desktopMode,
            shieldEnabled = shieldEnabled,
            softwareRenderMode = softwareRenderMode,
            nativeStealthMode = nativeStealthMode,
            proxyEnabled = proxyEnabled,
            targetUrl = urlToLoad,
            desktopZoomPercent = desktopZoomPercent,
            mobileZoomPercent = mobileZoomPercent
        )
        _transient.update {
            it.copy(
                currentUrl = urlToLoad,
                pageError = null,
                isSlowLoading = false,
                loadProgress = 12,
                isLoading = true
            )
        }
        restartLoadingWatchdog()
        wv.stopLoading()
        wv.loadUrl(normalizeUrl(urlToLoad))
    }

    fun recoverFromRendererCrash() {
        webViewRef = null
        stopLoadingWatchdog()
        _transient.update {
            it.copy(
                pageError = null,
                isSlowLoading = false,
                isLoading = true,
                loadProgress = 12,
                webViewEpoch = it.webViewEpoch + 1
            )
        }
    }

    fun onWebViewResumed() {
        val gs = geckoSessionRef
        if (uiState.value.isGeckoEngine && gs != null && gs.isOpen) {
            runCatching {
                gs.setPriorityHint(GeckoSession.PRIORITY_HIGH)
                gs.setActive(true)
                gs.setFocused(true)
            }
            refreshExitIpSilently(delayMs = 400L)
            return
        }
        val wv = webViewRef ?: return
        runCatching {
            wv.onResume()
            wv.resumeTimers()
            wv.setNetworkAvailable(true)
        }
        val state = uiState.value
        refreshExitIpSilently(delayMs = 250L)
        val now = System.currentTimeMillis()
        if ((state.pageError != null || state.isSlowLoading) && (now - lastAutoReloadAtMs > 3_000L)) {
            lastAutoReloadAtMs = now
            viewModelScope.launch {
                if (!state.proxyEnabled) {
                    ProxyNetworkEngine.applyWebViewProxy(null, false)
                }
                delay(350L)
                reloadFast()
            }
        }
    }

    fun onUrlInputChange(value: String) {
        _transient.update { it.copy(urlInput = value) }
    }

    fun navigateToInput(raw: String = uiState.value.urlInput) {
        if (raw.isBlank()) return
        val normalized = normalizeUrl(raw)
        _transient.update {
            it.copy(
                urlInput = "",
                currentUrl = normalized,
                pageError = null,
                isSlowLoading = false,
                loadProgress = 12,
                isLoading = true
            )
        }
        restartLoadingWatchdog()
        val gs = geckoSessionRef
        if (uiState.value.isGeckoEngine && gs != null && gs.isOpen) {
            runCatching {
                gs.stop()
                gs.loadUri(normalized)
            }
            return
        }
        val wv = webViewRef
        if (wv != null) {
            WebViewPrivacyController.syncViewportForUrl(
                webView = wv,
                url = normalized,
                desktopMode = uiState.value.desktopMode,
                desktopZoomPercent = uiState.value.desktopZoomPercent,
                mobileZoomPercent = uiState.value.mobileZoomPercent
            )
            wv.setNetworkAvailable(true)
            wv.stopLoading()
            wv.loadUrl(normalized)
        } else {
            _effects.tryEmit(BrowserEffect.LoadUrl(normalized))
        }
    }

    fun openInstagram() {
        navigateToInput(URL_IG_HOME)
    }

    fun openInstagramSignup() {
        navigateToInput(URL_IG_SIGNUP)
    }

    fun openFacebook() {
        navigateToInput(URL_FB_HOME)
    }

    fun openTwoFactorManual() {
        val current = uiState.value.currentUrl.lowercase()
        val isOnFb = current.contains("facebook.com") || current.contains("fb.com")
        val isOnIg = current.contains("instagram.com")
        val fbUid = WebViewPrivacyController.extractFacebookUid(uiState.value.currentUrl)
        val igSnap = WebViewPrivacyController.readActiveCookies(URL_IG_HOME)
        val targetUrl = when {
            isOnFb -> URL_FB_TWO_FACTOR
            isOnIg && igSnap.hasSessionId -> URL_TWO_FACTOR_DARK
            fbUid.isNotBlank() && !igSnap.hasSessionId -> URL_FB_TWO_FACTOR
            else -> URL_TWO_FACTOR_DARK
        }
        navigateToInput(targetUrl)
    }

    fun openUsernameChanger() {
        navigateToInput(URL_ACCOUNT_OVERVIEW)
    }

    fun openManageAccounts() {
        navigateToInput(URL_MANAGE_DARK)
    }

    fun updateWebNavigationState(
        url: String?,
        title: String?,
        progress: Int,
        isLoading: Boolean,
        canGoBack: Boolean,
        canGoForward: Boolean,
        clearError: Boolean = false
    ) {
        if (!isLoading || progress >= 35) {
            stopLoadingWatchdog()
        } else if (progress <= 25 && loadingWatchdogJob?.isActive != true) {
            restartLoadingWatchdog()
        }
        _transient.update { cur ->
            val nextUrl = url ?: cur.currentUrl
            val nextTitle = title?.takeIf { it.isNotBlank() } ?: cur.pageTitle
            val nextSlow = if (!isLoading || progress >= 35 || clearError) false else cur.isSlowLoading
            val meaningfulChange = clearError ||
                nextSlow != cur.isSlowLoading ||
                nextUrl != cur.currentUrl ||
                isLoading != cur.isLoading ||
                canGoBack != cur.canGoBack ||
                canGoForward != cur.canGoForward ||
                (progress == 100 && cur.loadProgress != 100) ||
                cur.loadProgress == 0 ||
                abs(progress - cur.loadProgress) >= 8

            if (!meaningfulChange) return@update cur

            cur.copy(
                currentUrl = nextUrl,
                pageTitle = nextTitle,
                loadProgress = progress,
                isLoading = isLoading,
                isSlowLoading = nextSlow,
                canGoBack = canGoBack,
                canGoForward = canGoForward,
                pageError = if (clearError) null else cur.pageError
            )
        }
    }

    fun onPageNavigatedCheck(url: String?) {
        // Open 2FA is manual-only (triggered by clicking Open 2FA button), never auto-redirected.
        if (url.isNullOrBlank()) return
    }

    fun reportPageError(description: String) {
        stopLoadingWatchdog()
        _transient.update {
            it.copy(
                isLoading = false,
                isSlowLoading = false,
                pageError = description
            )
        }
    }

    fun clearPageError() {
        _transient.update { it.copy(pageError = null) }
    }

    fun showTopStatus(message: String) {
        _effects.tryEmit(BrowserEffect.ShowTopStatus(message))
    }

    fun goBack() {
        val gs = geckoSessionRef
        if (uiState.value.isGeckoEngine && gs != null && gs.isOpen) {
            if (uiState.value.canGoBack) runCatching { gs.goBack() }
            return
        }
        val wv = webViewRef
        if (wv != null) {
            if (wv.canGoBack()) wv.goBack()
        } else {
            _effects.tryEmit(BrowserEffect.GoBackWebView)
        }
    }

    fun goForward() {
        val gs = geckoSessionRef
        if (uiState.value.isGeckoEngine && gs != null && gs.isOpen) {
            if (uiState.value.canGoForward) runCatching { gs.goForward() }
            return
        }
        val wv = webViewRef
        if (wv != null) {
            if (wv.canGoForward()) wv.goForward()
        } else {
            _effects.tryEmit(BrowserEffect.GoForwardWebView)
        }
    }

    fun zoomIn() {
        updateZoom(uiState.value.zoomPercent + 5)
    }

    fun zoomOut() {
        updateZoom(uiState.value.zoomPercent - 5)
    }

    fun resetZoom() {
        val target = if (uiState.value.desktopMode) {
            WebViewPrivacyController.DEFAULT_DESKTOP_ZOOM_PERCENT
        } else {
            WebViewPrivacyController.DEFAULT_MOBILE_ZOOM_PERCENT
        }
        updateZoom(target)
    }

    private fun updateZoom(rawPercent: Int) {
        val state = uiState.value
        val minAllowed = if (state.desktopMode) WebViewPrivacyController.MIN_ZOOM_PERCENT else 50
        val next = rawPercent.coerceIn(minAllowed, WebViewPrivacyController.MAX_ZOOM_PERCENT)
        val wv = webViewRef
        if (state.isGeckoEngine) {
            GeckoEngineController.applyFontScale(GeckoEngineController.getRuntimeIfReady(), next)
            viewModelScope.launch {
                if (state.desktopMode) repository.setDesktopZoomPercent(next)
                else repository.setMobileZoomPercent(next)
            }
            _effects.tryEmit(BrowserEffect.ShowTopStatus("Firefox Zoom: $next%"))
            return
        }
        if (state.desktopMode) {
            if (wv != null) {
                WebViewPrivacyController.syncViewportForUrl(
                    webView = wv,
                    url = wv.url ?: state.currentUrl,
                    desktopMode = true,
                    desktopZoomPercent = next,
                    mobileZoomPercent = state.mobileZoomPercent
                )
            }
            viewModelScope.launch {
                repository.setDesktopZoomPercent(next)
            }
            _effects.tryEmit(BrowserEffect.ShowTopStatus("Desktop Zoom Locked: $next%"))
        } else {
            if (wv != null) {
                WebViewPrivacyController.syncViewportForUrl(
                    webView = wv,
                    url = wv.url ?: state.currentUrl,
                    desktopMode = false,
                    desktopZoomPercent = state.desktopZoomPercent,
                    mobileZoomPercent = next
                )
            }
            viewModelScope.launch {
                repository.setMobileZoomPercent(next)
            }
            _effects.tryEmit(BrowserEffect.ShowTopStatus("Zoom Locked: $next%"))
        }
    }

    fun goHome() {
        val wv = webViewRef
        _transient.update {
            it.copy(
                urlInput = "",
                currentUrl = URL_IG_HOME,
                pageError = null,
                isSlowLoading = false,
                canGoBack = false,
                canGoForward = false,
                loadProgress = 12,
                isLoading = true
            )
        }
        restartLoadingWatchdog()
        val gs = geckoSessionRef
        if (uiState.value.isGeckoEngine && gs != null && gs.isOpen) {
            runCatching {
                gs.stop()
                gs.purgeHistory()
                gs.loadUri(URL_IG_HOME)
            }
            return
        }
        if (wv != null) {
            wv.setNetworkAvailable(true)
            wv.stopLoading()
            wv.scrollTo(0, 0)
            wv.clearHistory()
            wv.loadUrl(URL_IG_HOME)
        } else {
            _effects.tryEmit(BrowserEffect.LoadUrl(URL_IG_HOME))
        }
    }

    fun reloadFast() {
        val wv = webViewRef
        _transient.update {
            it.copy(
                pageError = null,
                isSlowLoading = false,
                loadProgress = 12,
                isLoading = true
            )
        }
        restartLoadingWatchdog()
        val gs = geckoSessionRef
        if (uiState.value.isGeckoEngine && gs != null && gs.isOpen) {
            GeckoEngineController.reloadBypassCache(gs)
            return
        }
        if (wv != null) {
            wv.setNetworkAvailable(true)
            wv.stopLoading()
            val target = wv.url?.takeIf {
                it.startsWith("http") && !it.startsWith("https://jzpro.local", ignoreCase = true)
            }
            if (target != null) {
                wv.loadUrl(normalizeUrl(target))
            } else {
                wv.loadUrl(normalizeUrl(uiState.value.currentUrl))
            }
        } else {
            _effects.tryEmit(BrowserEffect.ReloadWebView)
        }
    }

    fun toggleToolsHidden(hidden: Boolean? = null) {
        _transient.update { it.copy(isToolsHidden = hidden ?: !it.isToolsHidden) }
    }

    fun deleteAllData(reloadAfter: Boolean = true) {
        val wv = webViewRef
        val state = uiState.value
        hasRedirectedThisSession = false
        stopLoadingWatchdog()
        val nextIdentity = if (state.autoMacOnDeleteEnabled) {
            IdentityGenerator.randomVirtualIdentity(state.selectedDevice.id)
        } else {
            state.virtualIdentity
        }
        val cleanTarget = "https://www.instagram.com/"
        _transient.update {
            it.copy(
                virtualIdentity = nextIdentity,
                activeCookiePreview = null,
                pageError = null,
                isSlowLoading = false,
                currentUrl = cleanTarget,
                urlInput = "",
                loadProgress = if (reloadAfter) 12 else 0,
                isLoading = reloadAfter
            )
        }
        if (state.isGeckoEngine) {
            GeckoEngineController.lastSavedSessionState = null
            GeckoEngineController.clearAllSessionData(
                context = getApplication(),
                darkModeEnabled = state.darkModeEnabled
            ) {
                if (reloadAfter) {
                    val activeGs = geckoSessionRef
                    if (activeGs != null && activeGs.isOpen) {
                        GeckoEngineController.applySessionMode(
                            session = activeGs,
                            desktopMode = state.desktopMode,
                            customUserAgent = if (state.selectedDevice.isCustom) state.customUserAgent else null
                        )
                        runCatching {
                            activeGs.stop()
                            activeGs.loadUri(cleanTarget)
                        }
                        restartLoadingWatchdog()
                    } else {
                        _transient.update {
                            it.copy(
                                currentUrl = cleanTarget,
                                urlInput = "",
                                pageError = null,
                                isSlowLoading = false,
                                loadProgress = 12,
                                isLoading = true,
                                webViewEpoch = it.webViewEpoch + 1
                            )
                        }
                        restartLoadingWatchdog()
                    }
                    refreshExitIpSilently(delayMs = 800L)
                }
            }
            return
        }

        WebViewPrivacyController.clearAllSessionData(getApplication(), wv) {
            if (reloadAfter) {
                val shouldRotateProxy = state.autoRotateProxyOnDelete &&
                    state.proxyEnabled &&
                    state.proxies.size >= 2
                if (shouldRotateProxy) {
                    val pool = state.proxies.filterNot { it.id == state.activeProxy?.id }.ifEmpty { state.proxies }
                    val nextProxy = pool.random()
                    verifyAndActivateProxyItem(nextProxy, addToSaved = false) {
                        val activeWv = webViewRef
                        if (activeWv != null) {
                            activeWv.stopLoading()
                            activeWv.loadUrl(cleanTarget)
                        }
                    }
                    return@clearAllSessionData
                }

                val activeWv = webViewRef
                if (activeWv != null) {
                    activeWv.setNetworkAvailable(true)
                    syncWarmWebViewConfig(
                        webView = activeWv,
                        profile = state.selectedDevice,
                        identity = nextIdentity,
                        desktopMode = state.desktopMode,
                        shieldEnabled = state.fingerprintShield,
                        softwareRenderMode = state.softwareRenderMode,
                        nativeStealthMode = state.nativeStealthMode,
                        proxyEnabled = state.proxyEnabled
                    )
                    activeWv.stopLoading()
                    activeWv.loadUrl(cleanTarget)
                    restartLoadingWatchdog()
                } else {
                    _transient.update {
                        it.copy(
                            currentUrl = cleanTarget,
                            urlInput = "",
                            pageError = null,
                            isSlowLoading = false,
                            loadProgress = 12,
                            isLoading = true,
                            webViewEpoch = it.webViewEpoch + 1
                        )
                    }
                    restartLoadingWatchdog()
                }
                refreshExitIpSilently(delayMs = 800L)
            }
        }
    }

    fun copyFacebookUid() {
        if (uiState.value.isGeckoEngine) {
            GeckoCookieBridge.extractFacebookUid(
                context = getApplication(),
                darkModeEnabled = uiState.value.darkModeEnabled,
                currentUrl = uiState.value.currentUrl
            ) { uid ->
                if (uid.isNotBlank() && uid != "0") {
                    copyToClipboard("Facebook UID", uid)
                    _effects.tryEmit(BrowserEffect.ShowTopStatus("FB UID Copied: $uid"))
                } else {
                    _effects.tryEmit(BrowserEffect.ShowTopStatus("No Facebook UID yet (login FB first)"))
                }
            }
            return
        }
        val cookieUid = WebViewPrivacyController.extractFacebookUid(uiState.value.currentUrl)
        if (cookieUid.isNotBlank()) {
            copyToClipboard("Facebook UID", cookieUid)
            _effects.tryEmit(BrowserEffect.ShowTopStatus("FB UID Copied: $cookieUid"))
            return
        }
        val wv = webViewRef
        val current = uiState.value.currentUrl.lowercase()
        if (wv != null && (current.contains("facebook.com") || current.contains("fb.com"))) {
            wv.evaluateJavascript(
                """
                (function(){
                  try{
                    var m = document.cookie.match(/(?:^|;\s*)(?:c_user|i_user)=(\d+)/);
                    if(m && m[1]) return m[1];
                    if(window.require){
                      try{
                        var cu = window.require('CurrentUserInitialData');
                        if(cu && cu.USER_ID && cu.USER_ID !== '0') return String(cu.USER_ID);
                      }catch(e){}
                    }
                    var html = document.documentElement ? document.documentElement.innerHTML : '';
                    var m2 = html.match(/"(?:USER_ID|actorID)"\s*:\s*"(\d{5,})"/);
                    if(m2 && m2[1]) return m2[1];
                  }catch(e){}
                  return '';
                })();
                """.trimIndent()
            ) { rawRes ->
                val uid = rawRes?.trim()?.removeSurrounding("\"").orEmpty()
                if (uid.isNotBlank() && uid != "0") {
                    copyToClipboard("Facebook UID", uid)
                    _effects.tryEmit(BrowserEffect.ShowTopStatus("FB UID Copied: $uid"))
                } else {
                    _effects.tryEmit(BrowserEffect.ShowTopStatus("No Facebook UID yet (login FB first)"))
                }
            }
        } else {
            _effects.tryEmit(BrowserEffect.ShowTopStatus("No Facebook UID yet (login FB first)"))
        }
    }

    fun copyActiveCookies() {
        if (uiState.value.isGeckoEngine) {
            GeckoCookieBridge.readActiveCookies(
                context = getApplication(),
                darkModeEnabled = uiState.value.darkModeEnabled,
                currentUrl = uiState.value.currentUrl
            ) { snap ->
                _transient.update { it.copy(activeCookiePreview = snap) }
                if (snap.rawCookieHeader.isNotBlank()) {
                    copyToClipboard("JZ PRO Firefox Cookies", snap.rawCookieHeader)
                    val msg = when {
                        snap.platformHint == "Facebook" && snap.dsUserId.isNotBlank() ->
                            "FB Cookies Copied (UID: ${snap.dsUserId})"
                        snap.hasSessionId -> "${snap.platformHint} Live Cookies Copied (${snap.cookieCount})"
                        else -> "${snap.platformHint} Cookies Copied (${snap.cookieCount})"
                    }
                    _effects.tryEmit(BrowserEffect.ShowTopStatus(msg))
                } else {
                    _effects.tryEmit(BrowserEffect.ShowTopStatus("No cookies found on this site yet"))
                }
            }
            return
        }
        val snap = WebViewPrivacyController.readActiveCookies(uiState.value.currentUrl)
        _transient.update { it.copy(activeCookiePreview = snap) }
        if (snap.rawCookieHeader.isNotBlank()) {
            copyToClipboard("JZ PRO Cookies", snap.rawCookieHeader)
            val msg = when {
                snap.platformHint == "Facebook" && snap.dsUserId.isNotBlank() ->
                    "FB Cookies Copied (UID: ${snap.dsUserId})"
                snap.hasSessionId -> "${snap.platformHint} Live Cookies Copied"
                else -> "${snap.platformHint} Cookies Copied (${snap.cookieCount})"
            }
            _effects.tryEmit(BrowserEffect.ShowTopStatus(msg))
        } else {
            _effects.tryEmit(BrowserEffect.ShowTopStatus("No cookies found on this site"))
        }
    }

    fun rotateVirtualMacAndIdentity() {
        hasRedirectedThisSession = false
        val state = uiState.value
        val newIdentity = IdentityGenerator.randomVirtualIdentity(state.selectedDevice.id)
        val cur = state.currentUrl
        val resetTarget = if (isChallengeOrSuspendedUrl(cur)) "https://www.instagram.com/" else cur
        _transient.update {
            it.copy(
                virtualIdentity = newIdentity,
                pageError = null
            )
        }
        reloadCurrentOrLoad(
            targetUrl = resetTarget,
            identity = newIdentity
        )
    }

    private fun isChallengeOrSuspendedUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("/suspended") ||
            lower.contains("/challenge") ||
            lower.contains("/checkpoint")
    }

    fun toggleDesktopMode() {
        val state = uiState.value
        val next = !state.desktopMode
        if (state.isGeckoEngine) {
            val gs = geckoSessionRef
            if (gs != null && gs.isOpen) {
                GeckoEngineController.applySessionMode(
                    session = gs,
                    desktopMode = next,
                    customUserAgent = if (state.selectedDevice.isCustom) state.customUserAgent else null
                )
                GeckoEngineController.reloadBypassCache(gs)
            }
            viewModelScope.launch {
                repository.setDesktopMode(next)
            }
            _effects.tryEmit(
                BrowserEffect.ShowTopStatus(
                    if (next) "Firefox Desktop Site ON" else "Firefox Mobile Site ON"
                )
            )
            return
        }
        reloadCurrentOrLoad(
            targetUrl = null,
            desktopMode = next,
            desktopZoomPercent = state.desktopZoomPercent,
            mobileZoomPercent = state.mobileZoomPercent
        )
        viewModelScope.launch {
            repository.setDesktopMode(next)
        }
        val statusMsg = if (next) {
            "Desktop Mode Locked: ${state.desktopZoomPercent}%"
        } else {
            "Mobile Mode Locked: ${state.mobileZoomPercent}%"
        }
        _effects.tryEmit(BrowserEffect.ShowTopStatus(statusMsg))
    }

    fun toggleSoftwareRenderMode(enabled: Boolean) {
        _transient.update { it.copy(webViewEpoch = it.webViewEpoch + 1, pageError = null) }
        viewModelScope.launch {
            repository.setSoftwareRenderMode(enabled)
        }
    }

    fun toggleAutoTwoFactor() {
        openTwoFactorManual()
    }

    fun selectBrowser(browserId: String, customUa: String? = null) {
        val state = uiState.value
        val wasGecko = state.isGeckoEngine
        val willBeGecko = GeckoEngineController.isGeckoBrowser(browserId)
        val engineChanged = wasGecko != willBeGecko
        val effectiveCustomUa = customUa?.trim() ?: state.customUserAgent
        val profile = DeviceProfileCatalog.buildProfile(
            browserId = browserId,
            phoneId = state.selectedPhoneId,
            customUa = effectiveCustomUa
        )
        val rotatedIdentity = IdentityGenerator.randomVirtualIdentity(profile.id)
        if (engineChanged) {
            webViewRef = null
            geckoSessionRef = null
            _transient.update {
                it.copy(
                    virtualIdentity = rotatedIdentity,
                    pageError = null,
                    isSlowLoading = false,
                    canGoBack = false,
                    canGoForward = false,
                    loadProgress = 12,
                    isLoading = true,
                    webViewEpoch = it.webViewEpoch + 1
                )
            }
        } else {
            _transient.update {
                it.copy(
                    virtualIdentity = rotatedIdentity,
                    pageError = null
                )
            }
            reloadCurrentOrLoad(
                targetUrl = null,
                profile = profile,
                identity = rotatedIdentity,
                nativeStealthMode = false
            )
        }
        val statusMsg = when {
            profile.isCustom -> "Custom User-Agent Applied (Gecko 150)"
            else -> "Firefox (Real Gecko 150 Engine)"
        }
        _effects.tryEmit(BrowserEffect.ShowTopStatus(statusMsg))
        viewModelScope.launch {
            repository.setNativeStealthMode(false)
            repository.setBrowserId(browserId, if (customUa != null) effectiveCustomUa else null)
        }
    }

    fun selectPhone(phoneId: String) {
        val state = uiState.value
        val browserId = if (state.selectedBrowserId == "custom") "firefox" else state.selectedBrowserId
        val profile = DeviceProfileCatalog.buildProfile(
            browserId = browserId,
            phoneId = phoneId,
            customUa = state.customUserAgent
        )
        val rotatedIdentity = IdentityGenerator.randomVirtualIdentity(profile.id)
        _transient.update {
            it.copy(
                virtualIdentity = rotatedIdentity,
                pageError = null
            )
        }
        reloadCurrentOrLoad(
            targetUrl = null,
            profile = profile,
            identity = rotatedIdentity,
            nativeStealthMode = false
        )
        _effects.tryEmit(BrowserEffect.ShowTopStatus("${profile.name} Applied"))
        viewModelScope.launch {
            repository.setNativeStealthMode(false)
            repository.setPhoneId(phoneId)
            if (state.selectedBrowserId == "custom") {
                repository.setBrowserId(browserId)
            }
        }
    }

    fun selectRandomPhone() {
        val candidates = DeviceProfileCatalog.phones
        val pool = candidates.filterNot { it.id == uiState.value.selectedPhoneId }.ifEmpty { candidates }
        selectPhone(pool.random().id)
    }

    fun toggleNativeStealthMode(enabled: Boolean) {
        reloadCurrentOrLoad(
            targetUrl = null,
            nativeStealthMode = enabled
        )
        viewModelScope.launch {
            repository.setNativeStealthMode(enabled)
        }
    }

    fun toggleFingerprintShield(enabled: Boolean) {
        reloadCurrentOrLoad(
            targetUrl = null,
            shieldEnabled = enabled
        )
        viewModelScope.launch {
            repository.setFingerprintShield(enabled)
        }
    }

    fun toggleAutoMacOnDelete(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoMacOnDelete(enabled)
        }
    }

    fun toggleAutoMac10s(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoMac10s(enabled)
        }
    }

    fun toggleAutoRotateProxyOnDelete(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoRotateProxyOnDelete(enabled)
        }
    }

    fun toggleDarkMode() {
        val next = !uiState.value.darkModeEnabled
        webViewRef?.let { wv ->
            WebViewPrivacyController.applyThemeMode(wv, next)
        }
        GeckoEngineController.applyThemeMode(GeckoEngineController.getRuntimeIfReady(), next)
        viewModelScope.launch {
            repository.setDarkMode(next)
        }
        _effects.tryEmit(
            BrowserEffect.ShowTopStatus(if (next) "Dark Mode ON" else "Light Mode ON")
        )
    }

    fun clearProxyValidationError() {
        _transient.update { it.copy(proxyValidationError = null) }
    }

    fun cancelProxyValidation() {
        proxyValidationJob?.cancel()
        proxyValidationJob = null
        _transient.update {
            it.copy(
                isValidatingProxy = false,
                proxyValidationError = "Cancelled proxy check"
            )
        }
    }

    private fun buildCandidateProxy(
        scheme: ProxyScheme,
        host: String,
        portText: String,
        username: String,
        password: String
    ): ProxyItem? {
        val rawHost = host.trim()
        val parsedFromHost = if (rawHost.contains(":") || rawHost.contains("@") || rawHost.contains(" ")) {
            ProxyParser.parseSingle(rawHost, scheme)
        } else null

        if (parsedFromHost != null) {
            return parsedFromHost.copy(
                username = username.trim().ifBlank { parsedFromHost.username },
                password = password.trim().ifBlank { parsedFromHost.password }
            )
        }

        val port = portText.trim().toIntOrNull()
        if (rawHost.isEmpty() || port == null || port !in 1..65535) {
            return null
        }
        return ProxyItem(
            scheme = scheme,
            host = rawHost,
            port = port,
            username = username.trim(),
            password = password.trim()
        )
    }

    fun verifyAndStartProxy(
        scheme: ProxyScheme,
        host: String,
        portText: String,
        username: String,
        password: String,
        onConnected: () -> Unit = {}
    ) {
        val candidate = buildCandidateProxy(scheme, host, portText, username, password)
        if (candidate == null) {
            _transient.update {
                it.copy(proxyValidationError = "Enter valid Host & Port (1-65535), or paste host:port:user:pass.")
            }
            return
        }
        verifyAndActivateProxyItem(candidate, addToSaved = true, onConnected = onConnected)
    }

    fun forceStartProxy(
        scheme: ProxyScheme,
        host: String,
        portText: String,
        username: String,
        password: String,
        onConnected: () -> Unit = {}
    ) {
        val candidate = buildCandidateProxy(scheme, host, portText, username, password)
        if (candidate == null) {
            _transient.update {
                it.copy(proxyValidationError = "Enter valid Host & Port (1-65535) first.")
            }
            return
        }
        proxyValidationJob?.cancel()
        proxyValidationJob = viewModelScope.launch {
            _transient.update { it.copy(isValidatingProxy = false, proxyValidationError = null) }
            val currentList = uiState.value.proxies
            val existingIdx = currentList.indexOfFirst {
                it.host.equals(candidate.host, true) && it.port == candidate.port && it.scheme == candidate.scheme
            }
            val savedId = if (existingIdx >= 0) currentList[existingIdx].id else candidate.id
            val finalProxy = candidate.copy(id = savedId, isAlive = true)
            val newList = if (existingIdx >= 0) {
                currentList.mapIndexed { idx, item -> if (idx == existingIdx) finalProxy else item }
            } else {
                listOf(finalProxy) + currentList
            }
            repository.saveProxies(newList, savedId, updateActive = true)
            repository.setProxyState(true, savedId)
            val applyRes = ProxyNetworkEngine.applyWebViewProxy(finalProxy, true)
            _transient.update {
                it.copy(
                    proxyValidationError = if (applyRes.success) null else applyRes.message,
                    lastExitIp = finalProxy.host,
                    pageError = null
                )
            }
            if (applyRes.success) {
                _effects.tryEmit(BrowserEffect.ShowTopStatus("Proxy ON: ${finalProxy.host}:${finalProxy.port}"))
                reloadCurrentOrLoad(targetUrl = null)
                onConnected()
            }
        }
    }

    fun verifyAndActivateProxyItem(
        proxy: ProxyItem,
        addToSaved: Boolean = false,
        onConnected: () -> Unit = {}
    ) {
        proxyValidationJob?.cancel()
        proxyValidationJob = viewModelScope.launch {
            _transient.update { it.copy(isValidatingProxy = true, proxyValidationError = null) }
            val checkRes: ProxyCheckResult = withTimeoutOrNull(11_000L) {
                ProxyNetworkEngine.checkExitIp(proxy)
            } ?: ProxyCheckResult(
                success = false,
                latencyMs = 11_000L,
                error = "Wrong or Dead Proxy (Timed out after 11s)"
            )

            val resolvedScheme = checkRes.detectedScheme ?: proxy.scheme
            val effectiveProxy = proxy.copy(scheme = resolvedScheme)
            val updatedProxy = effectiveProxy.copy(
                isAlive = checkRes.success,
                lastTestedIp = checkRes.ipAddress,
                lastLatencyMs = checkRes.latencyMs
            )

            val currentList = uiState.value.proxies
            val existingIdx = currentList.indexOfFirst {
                it.host.equals(proxy.host, true) && it.port == proxy.port &&
                    (it.scheme == proxy.scheme || it.scheme == resolvedScheme)
            }
            val newList = when {
                existingIdx >= 0 -> currentList.mapIndexed { idx, item ->
                    if (idx == existingIdx) updatedProxy.copy(id = item.id) else item
                }
                addToSaved -> listOf(updatedProxy) + currentList
                else -> currentList
            }
            val savedId = if (existingIdx >= 0) currentList[existingIdx].id else updatedProxy.id

            if (!checkRes.success) {
                if (addToSaved && existingIdx >= 0) {
                    repository.saveProxies(newList)
                }
                _transient.update {
                    it.copy(
                        isValidatingProxy = false,
                        proxyValidationError = checkRes.error
                    )
                }
                return@launch
            }

            val finalProxy = updatedProxy.copy(id = savedId)
            repository.saveProxies(newList, savedId, updateActive = true)
            repository.setProxyState(true, savedId)
            val applyRes = ProxyNetworkEngine.applyWebViewProxy(finalProxy, true)

            _transient.update {
                it.copy(
                    isValidatingProxy = false,
                    proxyValidationError = if (applyRes.success) null else applyRes.message,
                    lastExitIp = checkRes.ipAddress,
                    pageError = null
                )
            }
            if (applyRes.success) {
                val badge = if (checkRes.tunnelVerifiedOnly) {
                    "Proxy ON (${resolvedScheme.label})"
                } else {
                    "Proxy ON: ${checkRes.ipAddress}"
                }
                _effects.tryEmit(BrowserEffect.ShowTopStatus(badge))
                reloadCurrentOrLoad(targetUrl = null)
                onConnected()
            }
        }
    }

    fun toggleProxy(): Boolean {
        val state = uiState.value
        val targetProxy = state.activeProxy
        if (!state.proxyEnabled) {
            if (targetProxy == null) return false
            _effects.tryEmit(BrowserEffect.ShowTopStatus("Connecting Proxy..."))
            verifyAndActivateProxyItem(targetProxy, addToSaved = false)
            return true
        }
        disableProxyNow()
        return true
    }

    fun disableProxyNow() {
        _transient.update {
            it.copy(
                pageError = null,
                lastExitIp = "",
                proxyValidationError = null
            )
        }
        viewModelScope.launch {
            ProxyNetworkEngine.applyWebViewProxy(null, false)
            reloadCurrentOrLoad(targetUrl = null)
            repository.setProxyState(false, uiState.value.activeProxy?.id)
        }
    }

    fun importProxies(rawText: String, replaceExisting: Boolean) {
        val parsed = ProxyParser.parseLines(rawText)
        if (parsed.isEmpty()) {
            _transient.update {
                it.copy(proxyValidationError = "Wrong proxy format! Use host:port or host:port:user:pass")
            }
            return
        }
        viewModelScope.launch {
            val current = if (replaceExisting) emptyList() else uiState.value.proxies
            val existingKeys = current.map { it.toShareFormat() }.toSet()
            val merged = current + parsed.filterNot { it.toShareFormat() in existingKeys }
            val activeId = uiState.value.activeProxy?.id ?: merged.firstOrNull()?.id
            repository.saveProxies(merged, activeId, updateActive = true)
            _transient.update { it.copy(proxyValidationError = null) }
        }
    }

    fun deleteProxy(proxyId: String) {
        viewModelScope.launch {
            val current = uiState.value.proxies
            val updated = current.filterNot { it.id == proxyId }
            val wasActive = uiState.value.activeProxy?.id == proxyId
            val nextActive = if (wasActive) updated.firstOrNull() else uiState.value.activeProxy
            repository.saveProxies(updated, nextActive?.id, updateActive = true)
            if (wasActive && uiState.value.proxyEnabled) {
                repository.setProxyState(false, nextActive?.id)
                ProxyNetworkEngine.applyWebViewProxy(null, false)
                _transient.update { it.copy(lastExitIp = "") }
                reloadCurrentOrLoad(targetUrl = null)
            }
        }
    }

    fun clearAllProxies() {
        viewModelScope.launch {
            repository.saveProxies(emptyList(), null, updateActive = true)
            repository.setProxyState(false, null)
            ProxyNetworkEngine.applyWebViewProxy(null, false)
            _transient.update {
                it.copy(
                    lastExitIp = "",
                    pageError = null,
                    proxyValidationError = null
                )
            }
            reloadCurrentOrLoad(targetUrl = null)
        }
    }

    fun checkCurrentExitIp() {
        if (_transient.value.isCheckingIp) return
        viewModelScope.launch {
            _transient.update { it.copy(isCheckingIp = true) }
            val state = uiState.value
            val proxyToCheck = if (state.proxyEnabled) state.activeProxy else null
            val res = ProxyNetworkEngine.checkExitIp(proxyToCheck)
            _transient.update {
                it.copy(
                    isCheckingIp = false,
                    lastExitIp = if (res.success) res.ipAddress else it.lastExitIp
                )
            }
            if (res.success) {
                _effects.tryEmit(BrowserEffect.ShowTopStatus("IP: ${res.ipAddress}"))
            } else {
                _effects.tryEmit(BrowserEffect.ShowTopStatus("IP check failed"))
            }
        }
    }

    fun switchSessionNumber(sessionNumber: Int) {
        viewModelScope.launch {
            repository.setActiveSessionNumber(sessionNumber)
        }
    }

    fun loginWithCookies(
        rawCookies: String,
        targetSite: CookieSiteTarget = CookieSiteTarget.AUTO,
        onSuccess: () -> Unit
    ) {
        val parsed = CookieInputParser.parseRich(rawCookies)
        if (parsed.entries.isEmpty()) {
            _effects.tryEmit(BrowserEffect.ShowTopStatus("Invalid cookies format"))
            return
        }
        hasRedirectedThisSession = false
        val wv = webViewRef
        val currentUrlSnapshot = uiState.value.currentUrl
        if (uiState.value.isGeckoEngine) {
            val effectiveTarget = if (targetSite == CookieSiteTarget.AUTO) parsed.detectedTarget else targetSite
            val (landingUrl, domain) = when (effectiveTarget) {
                CookieSiteTarget.FACEBOOK -> "https://m.facebook.com/" to "facebook.com"
                CookieSiteTarget.INSTAGRAM -> "https://www.instagram.com/" to "instagram.com"
                CookieSiteTarget.CURRENT_SITE, CookieSiteTarget.AUTO -> {
                    val host = parsed.customDomain?.takeIf { it.isNotBlank() }
                        ?: runCatching { Uri.parse(currentUrlSnapshot).host?.removePrefix("www.") }.getOrNull()
                        ?: "instagram.com"
                    "https://$host/" to host
                }
            }
            GeckoEngineController.clearAllSessionData(
                context = getApplication(),
                darkModeEnabled = uiState.value.darkModeEnabled
            ) {
                GeckoCookieBridge.importCookies(
                    context = getApplication(),
                    darkModeEnabled = uiState.value.darkModeEnabled,
                    targetUrl = landingUrl,
                    domain = domain,
                    cookieMap = parsed.cookieMap
                ) { importedCount ->
                    val activeGs = geckoSessionRef
                    _transient.update {
                        it.copy(
                            currentUrl = landingUrl,
                            urlInput = "",
                            pageError = null,
                            isSlowLoading = false,
                            loadProgress = 12,
                            isLoading = true,
                            webViewEpoch = if (activeGs == null || !activeGs.isOpen) it.webViewEpoch + 1 else it.webViewEpoch
                        )
                    }
                    if (activeGs != null && activeGs.isOpen) {
                        runCatching {
                            activeGs.stop()
                            activeGs.loadUri(landingUrl)
                        }
                    }
                    restartLoadingWatchdog()
                    val hostLabel = runCatching { Uri.parse(landingUrl).host?.removePrefix("www.") }.getOrNull()
                        ?: "Site"
                    _effects.tryEmit(BrowserEffect.ShowTopStatus("Firefox Cookies Applied ($importedCount) • $hostLabel"))
                    onSuccess()
                }
            }
            return
        }
        WebViewPrivacyController.clearAllSessionData(getApplication(), wv) {
            WebViewPrivacyController.injectCookiesUniversal(
                parsed = parsed,
                targetChoice = targetSite,
                currentUrl = currentUrlSnapshot
            ) { landingUrl ->
                val activeWv = webViewRef
                _transient.update {
                    it.copy(
                        currentUrl = landingUrl,
                        urlInput = "",
                        pageError = null,
                        isSlowLoading = false,
                        loadProgress = 12,
                        isLoading = true,
                        webViewEpoch = if (activeWv == null) it.webViewEpoch + 1 else it.webViewEpoch
                    )
                }
                if (activeWv != null) {
                    activeWv.setNetworkAvailable(true)
                    activeWv.stopLoading()
                    activeWv.loadUrl(landingUrl)
                }
                restartLoadingWatchdog()
                val hostLabel = runCatching { Uri.parse(landingUrl).host?.removePrefix("www.") }.getOrNull()
                    ?: "Site"
                _effects.tryEmit(BrowserEffect.ShowTopStatus("Cookies Applied • Opening $hostLabel"))
                onSuccess()
            }
        }
    }

    fun openTelegramChannel(context: Context) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(TELEGRAM_URL))
            context.startActivity(intent)
        }.onFailure {
            _effects.tryEmit(BrowserEffect.ShowTopStatus("t.me/EasyIncomeJobs"))
        }
    }

    fun extractAndCopyTwoFactorKey() {
        if (uiState.value.isGeckoEngine) {
            GeckoCookieBridge.extractTwoFactorKey(
                context = getApplication(),
                darkModeEnabled = uiState.value.darkModeEnabled
            ) { rawKey ->
                val cleaned = TwoFactorKeyExtractor.cleanKeyCandidate(rawKey)
                if (cleaned.isNotEmpty()) {
                    copyToClipboard("2FA Secret Key", cleaned)
                    _effects.tryEmit(BrowserEffect.ShowTopStatus("2FA Copied: $cleaned"))
                } else {
                    _effects.tryEmit(BrowserEffect.ShowTopStatus("2FA key not visible"))
                }
            }
            return
        }
        val wv = webViewRef ?: return
        wv.evaluateJavascript(TwoFactorKeyExtractor.JS_EXTRACT_2FA_KEY) { rawResult ->
            val raw = rawResult?.trim()?.removeSurrounding("\"").orEmpty()
            val cleaned = TwoFactorKeyExtractor.cleanKeyCandidate(raw)
            if (cleaned.isNotEmpty()) {
                copyToClipboard("2FA Secret Key", cleaned)
                _effects.tryEmit(BrowserEffect.ShowTopStatus("2FA Copied: $cleaned"))
            } else {
                _effects.tryEmit(BrowserEffect.ShowTopStatus("2FA key not visible"))
            }
        }
    }

    fun copyFromWebBridge(rawText: String) {
        val cleanKey = TwoFactorKeyExtractor.cleanKeyCandidate(rawText)
        if (cleanKey.isNotEmpty()) {
            copyToClipboard("2FA Secret Key", cleanKey)
            _effects.tryEmit(BrowserEffect.ShowTopStatus("2FA Copied: $cleanKey"))
        } else {
            val trimmed = rawText.trim()
            if (trimmed.isNotEmpty()) {
                copyToClipboard("JZ PRO", trimmed)
                _effects.tryEmit(BrowserEffect.ShowTopStatus("Copied: ${trimmed.take(24)}"))
            }
        }
    }

    fun copyToClipboard(label: String, text: String) {
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun readFromClipboard(): String {
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = cm.primaryClip
        return if (clip != null && clip.itemCount > 0) {
            clip.getItemAt(0).coerceToText(getApplication()).toString()
        } else ""
    }

    private fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "https://www.instagram.com/"
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("about:", ignoreCase = true)
        ) {
            return trimmed
        }
        return if (trimmed.contains(".") && !trimmed.contains(" ")) {
            "https://$trimmed"
        } else {
            "https://www.google.com/search?q=${java.net.URLEncoder.encode(trimmed, "UTF-8")}"
        }
    }
}
