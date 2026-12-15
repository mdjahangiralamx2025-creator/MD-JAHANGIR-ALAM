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
import com.example.engine.AutoFillTarget
import com.example.engine.CookieSnapshot
import com.example.engine.ProxyCheckResult
import com.example.engine.ProxyNetworkEngine
import com.example.engine.WebViewPrivacyController
import com.example.model.CookieInputParser
import com.example.model.DeviceProfile
import com.example.model.DeviceProfileCatalog
import com.example.model.IdentityGenerator
import com.example.model.NameRegion
import com.example.model.ProxyItem
import com.example.model.ProxyParser
import com.example.model.ProxyScheme
import com.example.model.VirtualIdentity
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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
    val autoRotateOnNext: Boolean = true,
    val softwareRenderMode: Boolean = false,
    val nameRegion: NameRegion = NameRegion.ALL,
    val selectedDevice: DeviceProfile = DeviceProfileCatalog.presets.first(),
    val customUserAgent: String = "",
    val virtualIdentity: VirtualIdentity = IdentityGenerator.randomVirtualIdentity(),
    val sessionNumber: Int = 1,
    val lastGeneratedName: String = "",
    val lastGeneratedUser: String = "",
    val lastExitIp: String = "",
    val isCheckingIp: Boolean = false,
    val activeCookiePreview: CookieSnapshot? = null
)

sealed interface BrowserEffect {
    data class ShowMessage(val text: String) : BrowserEffect
    data class LoadUrl(val url: String) : BrowserEffect
    data object ReloadWebView : BrowserEffect
    data object GoBackWebView : BrowserEffect
    data object GoForwardWebView : BrowserEffect
    data object ZoomInWebView : BrowserEffect
    data object ZoomOutWebView : BrowserEffect
    data class EvaluateJs(val script: String) : BrowserEffect
}

class JzBrowserViewModel(application: Application) : AndroidViewModel(application) {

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
        val lastGeneratedName: String = "",
        val lastGeneratedUser: String = "",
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
        val device = DeviceProfileCatalog.findOrDefault(
            persisted.selectedDeviceId,
            persisted.customUserAgent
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
            autoRotateOnNext = persisted.autoRotateOnNext,
            softwareRenderMode = persisted.softwareRenderMode,
            nameRegion = persisted.nameRegion,
            selectedDevice = device,
            customUserAgent = persisted.customUserAgent,
            virtualIdentity = t.virtualIdentity,
            sessionNumber = persisted.activeSessionNumber,
            lastGeneratedName = t.lastGeneratedName,
            lastGeneratedUser = t.lastGeneratedUser,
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
    private var initialProxySynced = false

    fun attachWebView(webView: WebView) {
        webViewRef = webView
        val state = uiState.value
        WebViewPrivacyController.configureWebViewSettings(
            webView = webView,
            profile = state.selectedDevice,
            desktopMode = state.desktopMode,
            softwareRenderMode = state.softwareRenderMode
        )
        if (!initialProxySynced) {
            initialProxySynced = true
            viewModelScope.launch {
                ProxyNetworkEngine.applyWebViewProxy(state.activeProxy, state.proxyEnabled)
            }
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
        _effects.tryEmit(BrowserEffect.LoadUrl(normalized))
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
            cur.copy(
                currentUrl = url ?: cur.currentUrl,
                urlInput = url ?: cur.urlInput,
                pageTitle = title?.takeIf { it.isNotBlank() } ?: cur.pageTitle,
                loadProgress = progress,
                isLoading = isLoading,
                canGoBack = canGoBack,
                canGoForward = canGoForward,
                pageError = if (clearError) null else cur.pageError
            )
        }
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
        val home = "https://www.instagram.com/"
        _transient.update { it.copy(urlInput = home, currentUrl = home, pageError = null) }
        _effects.tryEmit(BrowserEffect.LoadUrl(home))
    }

    fun reloadOrStop() {
        val wv = webViewRef ?: return
        _transient.update { it.copy(pageError = null) }
        if (uiState.value.isLoading) {
            wv.stopLoading()
            _transient.update { it.copy(isLoading = false) }
        } else {
            _effects.tryEmit(BrowserEffect.ReloadWebView)
        }
    }

    fun toggleToolsHidden(hidden: Boolean? = null) {
        _transient.update { it.copy(isToolsHidden = hidden ?: !it.isToolsHidden) }
    }

    fun deleteAllData(reloadAfter: Boolean = true) {
        val wv = webViewRef
        WebViewPrivacyController.clearAllSessionData(getApplication(), wv) {
            val target = normalizeUrl(uiState.value.currentUrl.ifBlank { "https://www.instagram.com/" })
            _transient.update {
                it.copy(
                    activeCookiePreview = null,
                    pageError = null,
                    currentUrl = target,
                    urlInput = target,
                    webViewEpoch = if (reloadAfter) it.webViewEpoch + 1 else it.webViewEpoch
                )
            }
            _effects.tryEmit(BrowserEffect.ShowMessage("All data, cookies & cache wiped clean"))
        }
    }

    fun copyActiveCookies(): CookieSnapshot {
        val snap = WebViewPrivacyController.readActiveCookies(uiState.value.currentUrl)
        _transient.update { it.copy(activeCookiePreview = snap) }
        if (snap.rawCookieHeader.isNotBlank()) {
            copyToClipboard("JZ Pro Tools Cookies", snap.rawCookieHeader)
            val tag = if (snap.hasSessionId) "LIVE sessionid copied" else "${snap.cookieCount} cookies copied"
            _effects.tryEmit(BrowserEffect.ShowMessage(tag))
        } else {
            _effects.tryEmit(BrowserEffect.ShowMessage("No Instagram cookies found yet — log in first"))
        }
        return snap
    }

    fun rotateVirtualMacAndIdentity() {
        val region = uiState.value.nameRegion
        val newIdentity = IdentityGenerator.randomVirtualIdentity(region)
        _transient.update {
            it.copy(
                virtualIdentity = newIdentity,
                pageError = null,
                webViewEpoch = it.webViewEpoch + 1
            )
        }
        _effects.tryEmit(
            BrowserEffect.ShowMessage("New Opera Identity: ${newIdentity.virtualMac} (${newIdentity.deviceSerial})")
        )
    }

    fun toggleDesktopMode() {
        viewModelScope.launch {
            val next = !uiState.value.desktopMode
            repository.setDesktopMode(next)
            webViewRef?.let {
                WebViewPrivacyController.configureWebViewSettings(
                    it,
                    uiState.value.selectedDevice,
                    next,
                    uiState.value.softwareRenderMode
                )
                _effects.tryEmit(BrowserEffect.ReloadWebView)
            }
            _effects.tryEmit(
                BrowserEffect.ShowMessage(
                    if (next) "Desktop Mode ON (Pinch or tap +/- to zoom)" else "Mobile Mode ON"
                )
            )
        }
    }

    fun toggleSoftwareRenderMode(enabled: Boolean) {
        viewModelScope.launch {
            repository.setSoftwareRenderMode(enabled)
            _transient.update { it.copy(webViewEpoch = it.webViewEpoch + 1, pageError = null) }
            _effects.tryEmit(
                BrowserEffect.ShowMessage(
                    if (enabled) "Emulator Software Render ON" else "Hardware GPU Render ON"
                )
            )
        }
    }

    fun setNameRegion(region: NameRegion) {
        viewModelScope.launch {
            repository.setNameRegion(region)
            _effects.tryEmit(BrowserEffect.ShowMessage("Name region: ${region.label}"))
        }
    }

    fun generateAndFillName() {
        val name = IdentityGenerator.randomFullName(uiState.value.nameRegion)
        _transient.update { it.copy(lastGeneratedName = name) }
        copyToClipboard("JZ Auto Name", name)
        val js = WebViewPrivacyController.buildAutoFillJs(name, AutoFillTarget.FULL_NAME)
        _effects.tryEmit(BrowserEffect.EvaluateJs(js))
        _effects.tryEmit(BrowserEffect.ShowMessage("Auto Name: $name (copied)"))
    }

    fun generateAndFillUsername() {
        val state = uiState.value
        val user = IdentityGenerator.randomUsername(state.lastGeneratedName, state.nameRegion)
        _transient.update { it.copy(lastGeneratedUser = user) }
        copyToClipboard("JZ Auto User", user)
        val js = WebViewPrivacyController.buildAutoFillJs(user, AutoFillTarget.USERNAME)
        _effects.tryEmit(BrowserEffect.EvaluateJs(js))
        _effects.tryEmit(BrowserEffect.ShowMessage("Auto User: $user (copied)"))
    }

    fun selectDeviceProfile(deviceId: String, customUa: String? = null) {
        viewModelScope.launch {
            repository.setDeviceProfile(deviceId, customUa)
            val effectiveUa = customUa ?: uiState.value.customUserAgent
            val profile = DeviceProfileCatalog.findOrDefault(deviceId, effectiveUa)
            webViewRef?.let {
                WebViewPrivacyController.configureWebViewSettings(
                    it,
                    profile,
                    uiState.value.desktopMode,
                    uiState.value.softwareRenderMode
                )
                _effects.tryEmit(BrowserEffect.ReloadWebView)
            }
            _effects.tryEmit(BrowserEffect.ShowMessage("Browser: ${profile.name}"))
        }
    }

    fun toggleFingerprintShield(enabled: Boolean) {
        viewModelScope.launch {
            repository.setFingerprintShield(enabled)
            _effects.tryEmit(
                BrowserEffect.ShowMessage(if (enabled) "Privacy & WebRTC Shield ON" else "Shield OFF")
            )
        }
    }

    fun toggleAutoRotateOnNext(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoRotateOnNext(enabled)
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
                _effects.tryEmit(BrowserEffect.ShowMessage(checkRes.error))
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
                    pageError = null,
                    webViewEpoch = if (applyRes.success) it.webViewEpoch + 1 else it.webViewEpoch
                )
            }
            if (applyRes.success) {
                _effects.tryEmit(
                    BrowserEffect.ShowMessage("Proxy ON! IP: ${checkRes.ipAddress} (${checkRes.latencyMs}ms)")
                )
                onConnected()
            } else {
                _effects.tryEmit(BrowserEffect.ShowMessage(applyRes.message))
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
                    proxyValidationError = null,
                    webViewEpoch = it.webViewEpoch + 1
                )
            }
            _effects.tryEmit(BrowserEffect.ShowMessage("Proxy OFF — Direct / TunnelBear VPN active"))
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
            _effects.tryEmit(BrowserEffect.ShowMessage("Saved ${parsed.size} proxy item(s) — tap to Verify & Start"))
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
                _transient.update { it.copy(lastExitIp = "", webViewEpoch = it.webViewEpoch + 1) }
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
                    proxyValidationError = null,
                    webViewEpoch = it.webViewEpoch + 1
                )
            }
            _effects.tryEmit(BrowserEffect.ShowMessage("All proxies cleared"))
        }
    }

    fun checkCurrentExitIp(silent: Boolean = false) {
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
            if (!silent) {
                if (res.success) {
                    val mode = if (proxyToCheck != null) "Proxy IP" else "Direct/VPN IP"
                    _effects.tryEmit(
                        BrowserEffect.ShowMessage("$mode: ${res.ipAddress} (${res.latencyMs}ms)")
                    )
                } else {
                    _effects.tryEmit(BrowserEffect.ShowMessage("IP check failed: ${res.error}"))
                }
            }
        }
    }

    fun switchSessionNumber(sessionNumber: Int) {
        viewModelScope.launch {
            repository.setActiveSessionNumber(sessionNumber)
            _effects.tryEmit(BrowserEffect.ShowMessage("Session label: S$sessionNumber"))
        }
    }

    fun loginWithInstagramCookies(rawCookies: String, onSuccess: () -> Unit) {
        val cookieMap = CookieInputParser.parseToMap(rawCookies)
        if (cookieMap.isEmpty()) {
            _effects.tryEmit(BrowserEffect.ShowMessage("Invalid cookies! Paste sessionid=... or JSON cookies"))
            return
        }
        val wv = webViewRef
        WebViewPrivacyController.clearAllSessionData(getApplication(), wv) {
            WebViewPrivacyController.injectInstagramCookies(cookieMap) {
                val target = "https://www.instagram.com/"
                _transient.update {
                    it.copy(
                        urlInput = target,
                        currentUrl = target,
                        pageError = null,
                        webViewEpoch = it.webViewEpoch + 1
                    )
                }
                _effects.tryEmit(
                    BrowserEffect.ShowMessage("Injected ${cookieMap.size} cookies — logging into Instagram...")
                )
                onSuccess()
            }
        }
    }

    fun runNextSessionWorkflow() {
        val state = uiState.value
        val wv = webViewRef
        WebViewPrivacyController.clearAllSessionData(getApplication(), wv) {
            viewModelScope.launch {
                val nextSession = (state.sessionNumber % 20) + 1
                repository.setActiveSessionNumber(nextSession)

                val presets = DeviceProfileCatalog.presets
                var nextDevice = state.selectedDevice
                if (state.autoRotateOnNext && presets.size > 1) {
                    val idx = presets.indexOfFirst { it.id == state.selectedDevice.id }
                    nextDevice = presets[(idx + 1).coerceAtLeast(0) % presets.size]
                    repository.setDeviceProfile(nextDevice.id)
                }
                val newIdentity = IdentityGenerator.randomVirtualIdentity(state.nameRegion)

                var nextProxy = state.activeProxy
                var proxyMessage = ""
                var exitIp = ""
                if (state.proxies.isNotEmpty() && state.proxyEnabled) {
                    val curIdx = state.proxies.indexOfFirst { it.id == state.activeProxy?.id }
                    nextProxy = state.proxies[(curIdx + 1) % state.proxies.size]
                    val check = ProxyNetworkEngine.checkExitIp(nextProxy)
                    if (check.success) {
                        repository.setProxyState(true, nextProxy.id)
                        ProxyNetworkEngine.applyWebViewProxy(nextProxy, true)
                        exitIp = check.ipAddress
                        proxyMessage = " | IP: ${check.ipAddress}"
                    } else {
                        proxyMessage = " | Next proxy failed: ${check.error}"
                    }
                }

                val target = "https://www.instagram.com/"
                _transient.update {
                    it.copy(
                        virtualIdentity = newIdentity,
                        lastGeneratedName = "",
                        lastGeneratedUser = "",
                        activeCookiePreview = null,
                        pageError = null,
                        urlInput = target,
                        currentUrl = target,
                        lastExitIp = exitIp,
                        webViewEpoch = it.webViewEpoch + 1
                    )
                }

                _effects.tryEmit(
                    BrowserEffect.ShowMessage(
                        "Next S$nextSession ready (${nextDevice.name})$proxyMessage"
                    )
                )
            }
        }
    }

    fun openTelegramChannel(context: Context) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/EasyIncomeJobs"))
            context.startActivity(intent)
        }.onFailure {
            _effects.tryEmit(BrowserEffect.ShowMessage("Channel: https://t.me/EasyIncomeJobs"))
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
