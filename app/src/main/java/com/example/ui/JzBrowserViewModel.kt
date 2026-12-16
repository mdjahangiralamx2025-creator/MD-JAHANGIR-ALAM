package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.WebView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.JzRepository
import com.example.engine.CookieSnapshot
import com.example.engine.ProxyCheckResult
import com.example.engine.ProxyNetworkEngine
import com.example.engine.TwoFactorKeyExtractor
import com.example.engine.WebViewPrivacyController
import com.example.model.CookieInputParser
import com.example.model.DeviceProfile
import com.example.model.DeviceProfileCatalog
import com.example.model.IdentityGenerator
import com.example.model.ProxyItem
import com.example.model.ProxyParser
import com.example.model.ProxyScheme
import com.example.model.VirtualIdentity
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
import kotlin.math.abs

data class BrowserUiState(
    val urlInput: String = "https://www.instagram.com/",
    val currentUrl: String = "https://www.instagram.com/",
    val pageTitle: String = "Instagram",
    val loadProgress: Int = 0,
    val isLoading: Boolean = false,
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
    val fingerprintShield: Boolean = true,
    val autoMacOnDeleteEnabled: Boolean = true,
    val autoMac10sEnabled: Boolean = false,
    val softwareRenderMode: Boolean = false,
    val autoTwoFactorEnabled: Boolean = false,
    val selectedBrowserId: String = "opera",
    val selectedPhoneId: String = "s24_ultra",
    val selectedDevice: DeviceProfile = DeviceProfileCatalog.buildProfile("opera", "s24_ultra"),
    val customUserAgent: String = "",
    val virtualIdentity: VirtualIdentity = IdentityGenerator.randomVirtualIdentity(),
    val sessionNumber: Int = 1,
    val lastExitIp: String = "",
    val isCheckingIp: Boolean = false,
    val activeCookiePreview: CookieSnapshot? = null
)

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
        const val URL_TWO_FACTOR_DARK =
            "https://accountscenter.instagram.com/password_and_security/two_factor/?theme=dark"
        const val URL_ACCOUNT_OVERVIEW =
            "https://accountscenter.instagram.com/account_overview/"
        private const val AUTO_MAC_INTERVAL_MS = 10_000L
    }

    private val repository = JzRepository(application.applicationContext)

    private val _transient = MutableStateFlow(TransientState())
    private val _effects = MutableSharedFlow<BrowserEffect>(extraBufferCapacity = 16)
    val effects = _effects.asSharedFlow()

    private data class TransientState(
        val urlInput: String = "https://www.instagram.com/",
        val currentUrl: String = "https://www.instagram.com/",
        val pageTitle: String = "Instagram",
        val loadProgress: Int = 0,
        val isLoading: Boolean = false,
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
        val activeCookiePreview: CookieSnapshot? = null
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
            fingerprintShield = persisted.fingerprintShield,
            autoMacOnDeleteEnabled = persisted.autoMacOnDeleteEnabled,
            autoMac10sEnabled = persisted.autoMac10sEnabled,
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
            activeCookiePreview = t.activeCookiePreview
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BrowserUiState()
    )

    private var webViewRef: WebView? = null
    private var hasRedirectedThisSession = false

    init {
        viewModelScope.launch {
            val persisted = repository.settingsFlow.first()
            val savedProxy = persisted.proxies.firstOrNull { it.id == persisted.activeProxyId }
                ?: persisted.proxies.firstOrNull()
            if (persisted.proxyEnabled && savedProxy != null) {
                if (savedProxy.scheme == ProxyScheme.HTTPS) {
                    ProxyNetworkEngine.checkExitIp(savedProxy)
                }
                val res = ProxyNetworkEngine.applyWebViewProxy(savedProxy, true)
                if (res.success) {
                    reloadCurrentOrLoad("https://www.instagram.com/")
                }
            }
        }

        // Optional background 10s Auto MAC rotation (only active if user explicitly enables it)
        viewModelScope.launch {
            while (isActive) {
                delay(AUTO_MAC_INTERVAL_MS)
                val state = uiState.value
                if (state.autoMac10sEnabled) {
                    val rotated = IdentityGenerator.randomVirtualIdentity(state.selectedDevice.id)
                    _transient.update { it.copy(virtualIdentity = rotated) }
                    if (state.fingerprintShield) {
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

    fun attachWebView(webView: WebView) {
        webViewRef = webView
        val state = uiState.value
        syncWarmWebViewConfig(
            webView = webView,
            profile = state.selectedDevice,
            identity = state.virtualIdentity,
            desktopMode = state.desktopMode,
            shieldEnabled = state.fingerprintShield,
            proxyEnabled = state.proxyEnabled,
            softwareRenderMode = state.softwareRenderMode
        )
    }

    private fun syncWarmWebViewConfig(
        webView: WebView,
        profile: DeviceProfile,
        identity: VirtualIdentity,
        desktopMode: Boolean,
        shieldEnabled: Boolean,
        proxyEnabled: Boolean,
        softwareRenderMode: Boolean
    ) {
        WebViewPrivacyController.configureWebViewSettings(
            webView = webView,
            profile = profile,
            desktopMode = desktopMode,
            softwareRenderMode = softwareRenderMode
        )
        WebViewPrivacyController.attachDocumentStartShield(
            webView = webView,
            profile = profile,
            identity = identity,
            desktopMode = desktopMode,
            shieldEnabled = shieldEnabled,
            blockWebRtc = shieldEnabled && proxyEnabled
        )
    }

    private fun reloadCurrentOrLoad(
        targetUrl: String?,
        profile: DeviceProfile = uiState.value.selectedDevice,
        identity: VirtualIdentity = uiState.value.virtualIdentity,
        desktopMode: Boolean = uiState.value.desktopMode,
        shieldEnabled: Boolean = uiState.value.fingerprintShield,
        proxyEnabled: Boolean = uiState.value.proxyEnabled,
        softwareRenderMode: Boolean = uiState.value.softwareRenderMode
    ) {
        val wv = webViewRef
        if (wv == null) {
            _transient.update {
                it.copy(
                    currentUrl = targetUrl ?: it.currentUrl,
                    urlInput = targetUrl ?: it.urlInput,
                    pageError = null,
                    webViewEpoch = it.webViewEpoch + 1
                )
            }
            return
        }
        syncWarmWebViewConfig(
            webView = wv,
            profile = profile,
            identity = identity,
            desktopMode = desktopMode,
            shieldEnabled = shieldEnabled,
            proxyEnabled = proxyEnabled,
            softwareRenderMode = softwareRenderMode
        )
        val urlToLoad = targetUrl ?: wv.url?.takeIf { it.startsWith("http") } ?: uiState.value.currentUrl
        _transient.update {
            it.copy(
                currentUrl = urlToLoad,
                urlInput = urlToLoad,
                pageError = null,
                loadProgress = 12,
                isLoading = true
            )
        }
        wv.stopLoading()
        if (targetUrl != null) {
            wv.loadUrl(normalizeUrl(targetUrl))
        } else {
            wv.reload()
        }
    }

    fun onUrlInputChange(value: String) {
        _transient.update { it.copy(urlInput = value) }
    }

    fun navigateToInput(raw: String = uiState.value.urlInput) {
        val normalized = normalizeUrl(raw)
        _transient.update {
            it.copy(
                urlInput = normalized,
                currentUrl = normalized,
                pageError = null
            )
        }
        val wv = webViewRef
        if (wv != null) {
            wv.stopLoading()
            wv.loadUrl(normalized)
        } else {
            _effects.tryEmit(BrowserEffect.LoadUrl(normalized))
        }
    }

    fun openUsernameChanger() {
        navigateToInput(URL_ACCOUNT_OVERVIEW)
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
        _transient.update { cur ->
            val nextUrl = url ?: cur.currentUrl
            val nextTitle = title?.takeIf { it.isNotBlank() } ?: cur.pageTitle
            val meaningfulChange = clearError ||
                nextUrl != cur.currentUrl ||
                isLoading != cur.isLoading ||
                canGoBack != cur.canGoBack ||
                canGoForward != cur.canGoForward ||
                progress == 100 ||
                progress <= 15 ||
                abs(progress - cur.loadProgress) >= 15

            if (!meaningfulChange) return@update cur

            cur.copy(
                currentUrl = nextUrl,
                urlInput = nextUrl,
                pageTitle = nextTitle,
                loadProgress = progress,
                isLoading = isLoading,
                canGoBack = canGoBack,
                canGoForward = canGoForward,
                pageError = if (clearError) null else cur.pageError
            )
        }
    }

    fun onPageNavigatedCheck(url: String?) {
        val cleanUrl = url?.lowercase().orEmpty()
        if (cleanUrl.isBlank()) return
        val state = uiState.value

        val shouldCheckRedirect = state.autoTwoFactorEnabled &&
            !hasRedirectedThisSession &&
            cleanUrl.contains("instagram.com") &&
            !cleanUrl.contains("accountscenter.instagram.com") &&
            !isAuthOrChallengePath(cleanUrl)

        if (shouldCheckRedirect) {
            val cookies = WebViewPrivacyController.readActiveCookies(url)
            if (cookies.hasSessionId) {
                hasRedirectedThisSession = true
                navigateToInput(URL_TWO_FACTOR_DARK)
            }
        }
    }

    private fun isAuthOrChallengePath(lowerUrl: String): Boolean {
        val blockedSegments = listOf(
            "/accounts/login",
            "/accounts/emailsignup",
            "/accounts/signup",
            "/challenge",
            "/checkpoint",
            "/consent",
            "/suspended",
            "/two_factor",
            "/confirm",
            "/birthday"
        )
        return blockedSegments.any { lowerUrl.contains(it) }
    }

    fun reportPageError(description: String) {
        _transient.update {
            it.copy(
                isLoading = false,
                pageError = description
            )
        }
    }

    fun clearPageError() {
        _transient.update { it.copy(pageError = null) }
    }

    fun goBack() = _effects.tryEmit(BrowserEffect.GoBackWebView)
    fun goForward() = _effects.tryEmit(BrowserEffect.GoForwardWebView)
    fun zoomIn() = _effects.tryEmit(BrowserEffect.ZoomInWebView)
    fun zoomOut() = _effects.tryEmit(BrowserEffect.ZoomOutWebView)

    fun goHome() {
        navigateToInput("https://www.instagram.com/")
    }

    fun reloadFast() {
        val wv = webViewRef
        _transient.update { it.copy(pageError = null, loadProgress = 12, isLoading = true) }
        if (wv != null) {
            wv.stopLoading()
            val target = wv.url?.takeIf { it.startsWith("http") }
            if (target != null) {
                wv.reload()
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
                currentUrl = cleanTarget,
                urlInput = cleanTarget
            )
        }
        WebViewPrivacyController.clearAllSessionData(getApplication(), wv) {
            if (reloadAfter) {
                reloadCurrentOrLoad(
                    targetUrl = cleanTarget,
                    identity = nextIdentity
                )
            }
        }
    }

    fun copyActiveCookies() {
        val snap = WebViewPrivacyController.readActiveCookies(uiState.value.currentUrl)
        _transient.update { it.copy(activeCookiePreview = snap) }
        if (snap.rawCookieHeader.isNotBlank()) {
            copyToClipboard("JZ Tools Pro Cookies", snap.rawCookieHeader)
            _effects.tryEmit(
                BrowserEffect.ShowTopStatus(
                    if (snap.hasSessionId) "Live Cookies Copied" else "Cookies Copied"
                )
            )
        } else {
            _effects.tryEmit(BrowserEffect.ShowTopStatus("No Instagram cookies yet"))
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
        viewModelScope.launch {
            val next = !uiState.value.desktopMode
            repository.setDesktopMode(next)
            reloadCurrentOrLoad(
                targetUrl = null,
                desktopMode = next
            )
        }
    }

    fun toggleSoftwareRenderMode(enabled: Boolean) {
        viewModelScope.launch {
            repository.setSoftwareRenderMode(enabled)
            _transient.update { it.copy(webViewEpoch = it.webViewEpoch + 1, pageError = null) }
        }
    }

    fun toggleAutoTwoFactor() {
        viewModelScope.launch {
            val next = !uiState.value.autoTwoFactorEnabled
            hasRedirectedThisSession = false
            repository.setAutoTwoFactor(next)
            if (next) {
                onPageNavigatedCheck(uiState.value.currentUrl)
            }
        }
    }

    fun selectBrowser(browserId: String, customUa: String? = null) {
        viewModelScope.launch {
            repository.setBrowserId(browserId, customUa)
            val state = uiState.value
            val profile = DeviceProfileCatalog.buildProfile(
                browserId = browserId,
                phoneId = state.selectedPhoneId,
                customUa = customUa ?: state.customUserAgent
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
                identity = rotatedIdentity
            )
        }
    }

    fun selectPhone(phoneId: String) {
        viewModelScope.launch {
            repository.setPhoneId(phoneId)
            val state = uiState.value
            val browserId = if (state.selectedBrowserId == "custom") "opera" else state.selectedBrowserId
            if (state.selectedBrowserId == "custom") {
                repository.setBrowserId(browserId)
            }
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
                identity = rotatedIdentity
            )
        }
    }

    fun selectRandomPhone() {
        val candidates = DeviceProfileCatalog.phones
        val pool = candidates.filterNot { it.id == uiState.value.selectedPhoneId }.ifEmpty { candidates }
        selectPhone(pool.random().id)
    }

    fun toggleFingerprintShield(enabled: Boolean) {
        viewModelScope.launch {
            repository.setFingerprintShield(enabled)
            reloadCurrentOrLoad(
                targetUrl = null,
                shieldEnabled = enabled
            )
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

    fun clearProxyValidationError() {
        _transient.update { it.copy(proxyValidationError = null) }
    }

    fun verifyAndStartProxy(
        scheme: ProxyScheme,
        host: String,
        portText: String,
        username: String,
        password: String,
        onConnected: () -> Unit = {}
    ) {
        val cleanHost = host.trim()
        val port = portText.trim().toIntOrNull()
        if (cleanHost.isEmpty() || port == null || port !in 1..65535) {
            _transient.update {
                it.copy(proxyValidationError = "Wrong or incorrect proxy! Enter valid Server Host and Port (1-65535).")
            }
            return
        }
        val candidate = ProxyItem(
            scheme = scheme,
            host = cleanHost,
            port = port,
            username = username.trim(),
            password = password.trim()
        )
        verifyAndActivateProxyItem(candidate, addToSaved = true, onConnected = onConnected)
    }

    fun verifyAndActivateProxyItem(
        proxy: ProxyItem,
        addToSaved: Boolean = false,
        onConnected: () -> Unit = {}
    ) {
        if (_transient.value.isValidatingProxy) return
        viewModelScope.launch {
            _transient.update { it.copy(isValidatingProxy = true, proxyValidationError = null) }
            val checkRes: ProxyCheckResult = ProxyNetworkEngine.checkExitIp(proxy)

            val updatedProxy = proxy.copy(
                isAlive = checkRes.success,
                lastTestedIp = checkRes.ipAddress,
                lastLatencyMs = checkRes.latencyMs
            )

            val currentList = uiState.value.proxies
            val existingIdx = currentList.indexOfFirst {
                it.host.equals(proxy.host, true) && it.port == proxy.port && it.scheme == proxy.scheme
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
                reloadCurrentOrLoad(targetUrl = null, proxyEnabled = true)
                onConnected()
            }
        }
    }

    fun toggleProxy(): Boolean {
        val state = uiState.value
        val targetProxy = state.activeProxy
        if (!state.proxyEnabled) {
            if (targetProxy == null) return false
            verifyAndActivateProxyItem(targetProxy, addToSaved = false)
            return true
        }
        disableProxyNow()
        return true
    }

    fun disableProxyNow() {
        viewModelScope.launch {
            repository.setProxyState(false, uiState.value.activeProxy?.id)
            ProxyNetworkEngine.applyWebViewProxy(null, false)
            _transient.update {
                it.copy(
                    pageError = null,
                    lastExitIp = "",
                    proxyValidationError = null
                )
            }
            reloadCurrentOrLoad(targetUrl = null, proxyEnabled = false)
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
                reloadCurrentOrLoad(targetUrl = null, proxyEnabled = false)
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
            reloadCurrentOrLoad(targetUrl = null, proxyEnabled = false)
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

    fun loginWithInstagramCookies(rawCookies: String, onSuccess: () -> Unit) {
        val cookieMap = CookieInputParser.parseToMap(rawCookies)
        if (cookieMap.isEmpty()) {
            _effects.tryEmit(BrowserEffect.ShowTopStatus("Invalid cookies format"))
            return
        }
        hasRedirectedThisSession = false
        val wv = webViewRef
        WebViewPrivacyController.clearAllSessionData(getApplication(), wv) {
            WebViewPrivacyController.injectInstagramCookies(cookieMap) {
                val target = if (uiState.value.autoTwoFactorEnabled) {
                    hasRedirectedThisSession = true
                    URL_TWO_FACTOR_DARK
                } else {
                    "https://www.instagram.com/"
                }
                reloadCurrentOrLoad(targetUrl = target)
                onSuccess()
            }
        }
    }

    fun openTelegramChannel(context: Context) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/EasyIncomeJobs"))
            context.startActivity(intent)
        }.onFailure {
            _effects.tryEmit(BrowserEffect.ShowTopStatus("t.me/EasyIncomeJobs"))
        }
    }

    fun extractAndCopyTwoFactorKey() {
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
                copyToClipboard("JZ Tools Pro", trimmed)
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
