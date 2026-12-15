package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.webkit.WebView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.JzRepository
import com.example.engine.AutoFillTarget
import com.example.engine.CookieSnapshot
import com.example.engine.ProxyCheckResult
import com.example.engine.ProxyNetworkEngine
import com.example.engine.WebViewPrivacyController
import com.example.model.DeviceProfile
import com.example.model.DeviceProfileCatalog
import com.example.model.IdentityGenerator
import com.example.model.ProxyItem
import com.example.model.ProxyParser
import com.example.model.SheetEntry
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
    val desktopMode: Boolean = false,
    val fingerprintShield: Boolean = true,
    val autoRotateOnNext: Boolean = true,
    val softwareRenderMode: Boolean = false,
    val selectedDevice: DeviceProfile = DeviceProfileCatalog.presets.first(),
    val customUserAgent: String = "",
    val virtualIdentity: VirtualIdentity = IdentityGenerator.randomVirtualIdentity(),
    val sessionNumber: Int = 1,
    val lastGeneratedName: String = "",
    val lastGeneratedUser: String = "",
    val lastExitIp: String = "",
    val isCheckingIp: Boolean = false,
    val sheetEntries: List<SheetEntry> = emptyList(),
    val activeCookiePreview: CookieSnapshot? = null
)

sealed interface BrowserEffect {
    data class ShowMessage(val text: String) : BrowserEffect
    data class LoadUrl(val url: String) : BrowserEffect
    data object ReloadWebView : BrowserEffect
    data object GoBackWebView : BrowserEffect
    data object GoForwardWebView : BrowserEffect
    data class EvaluateJs(val script: String) : BrowserEffect
    data class ShareCsvIntent(val intent: Intent) : BrowserEffect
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
            desktopMode = persisted.desktopMode,
            fingerprintShield = persisted.fingerprintShield,
            autoRotateOnNext = persisted.autoRotateOnNext,
            softwareRenderMode = persisted.softwareRenderMode,
            selectedDevice = device,
            customUserAgent = persisted.customUserAgent,
            virtualIdentity = t.virtualIdentity,
            sessionNumber = persisted.activeSessionNumber,
            lastGeneratedName = t.lastGeneratedName,
            lastGeneratedUser = t.lastGeneratedUser,
            lastExitIp = t.lastExitIp,
            isCheckingIp = t.isCheckingIp,
            sheetEntries = persisted.sheetEntries,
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
            _effects.tryEmit(BrowserEffect.ShowMessage("All cookies, cache & storage wiped clean"))
        }
    }

    fun copyActiveCookies(): CookieSnapshot {
        val snap = WebViewPrivacyController.readActiveCookies(uiState.value.currentUrl)
        _transient.update { it.copy(activeCookiePreview = snap) }
        if (snap.rawCookieHeader.isNotBlank()) {
            copyToClipboard("JZ Pro Cookies", snap.rawCookieHeader)
            val tag = if (snap.hasSessionId) "LIVE sessionid found" else "${snap.cookieCount} cookies"
            _effects.tryEmit(BrowserEffect.ShowMessage("Copied $tag to clipboard"))
        } else {
            _effects.tryEmit(BrowserEffect.ShowMessage("No cookies yet — log in first"))
        }
        return snap
    }

    fun rotateVirtualMacAndIdentity() {
        val newIdentity = IdentityGenerator.randomVirtualIdentity()
        _transient.update {
            it.copy(
                virtualIdentity = newIdentity,
                pageError = null,
                webViewEpoch = it.webViewEpoch + 1
            )
        }
        _effects.tryEmit(
            BrowserEffect.ShowMessage("New Virtual MAC: ${newIdentity.virtualMac} • ID: ${newIdentity.deviceSerial}")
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
            _effects.tryEmit(BrowserEffect.ShowMessage(if (next) "Desktop mode ON" else "Mobile mode ON"))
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

    fun generateAndFillName() {
        val name = IdentityGenerator.randomFullName()
        _transient.update { it.copy(lastGeneratedName = name) }
        copyToClipboard("JZ Auto Name", name)
        val js = WebViewPrivacyController.buildAutoFillJs(name, AutoFillTarget.FULL_NAME)
        _effects.tryEmit(BrowserEffect.EvaluateJs(js))
        _effects.tryEmit(BrowserEffect.ShowMessage("Auto Name: $name (copied)"))
    }

    fun generateAndFillUsername() {
        val user = IdentityGenerator.randomUsername(uiState.value.lastGeneratedName)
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
            _effects.tryEmit(BrowserEffect.ShowMessage("Device: ${profile.name}"))
        }
    }

    fun toggleFingerprintShield(enabled: Boolean) {
        viewModelScope.launch {
            repository.setFingerprintShield(enabled)
            _effects.tryEmit(
                BrowserEffect.ShowMessage(if (enabled) "Fingerprint & WebRTC Shield ON" else "Shield OFF")
            )
        }
    }

    fun toggleAutoRotateOnNext(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoRotateOnNext(enabled)
        }
    }

    fun toggleProxy(): Boolean {
        val state = uiState.value
        val targetProxy = state.activeProxy
        if (!state.proxyEnabled && targetProxy == null) {
            return false
        }
        val nextEnabled = !state.proxyEnabled
        viewModelScope.launch {
            repository.setProxyState(nextEnabled, targetProxy?.id)
            val res = ProxyNetworkEngine.applyWebViewProxy(targetProxy, nextEnabled)
            _transient.update { it.copy(pageError = null) }
            _effects.tryEmit(BrowserEffect.ShowMessage(res.message))
            if (res.success) {
                checkCurrentExitIp(silent = true)
                _effects.tryEmit(BrowserEffect.ReloadWebView)
            }
        }
        return true
    }

    fun disableProxyNow() {
        viewModelScope.launch {
            repository.setProxyState(false, uiState.value.activeProxy?.id)
            ProxyNetworkEngine.applyWebViewProxy(null, false)
            _transient.update { it.copy(pageError = null, lastExitIp = "") }
            _effects.tryEmit(BrowserEffect.ReloadWebView)
            _effects.tryEmit(BrowserEffect.ShowMessage("Proxy turned OFF — using direct connection"))
        }
    }

    fun importProxies(rawText: String, replaceExisting: Boolean) {
        val parsed = ProxyParser.parseLines(rawText)
        if (parsed.isEmpty()) {
            _effects.tryEmit(BrowserEffect.ShowMessage("Invalid proxy format. Use host:port or host:port:user:pass"))
            return
        }
        viewModelScope.launch {
            val current = if (replaceExisting) emptyList() else uiState.value.proxies
            val existingKeys = current.map { it.toShareFormat() }.toSet()
            val merged = current + parsed.filterNot { it.toShareFormat() in existingKeys }
            val activeId = uiState.value.activeProxy?.id ?: merged.firstOrNull()?.id
            repository.saveProxies(merged, activeId, updateActive = true)
            _effects.tryEmit(BrowserEffect.ShowMessage("Added ${parsed.size} proxy item(s)"))
        }
    }

    fun selectProxyAndApply(proxy: ProxyItem, enableNow: Boolean = true) {
        viewModelScope.launch {
            repository.setProxyState(enableNow, proxy.id)
            val res = ProxyNetworkEngine.applyWebViewProxy(proxy, enableNow)
            _transient.update { it.copy(pageError = null) }
            _effects.tryEmit(BrowserEffect.ShowMessage(res.message))
            if (res.success && enableNow) {
                checkCurrentExitIp(silent = true)
                _effects.tryEmit(BrowserEffect.ReloadWebView)
            }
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
                if (nextActive == null) {
                    repository.setProxyState(false, null)
                    ProxyNetworkEngine.applyWebViewProxy(null, false)
                } else {
                    ProxyNetworkEngine.applyWebViewProxy(nextActive, true)
                }
            }
        }
    }

    fun clearAllProxies() {
        viewModelScope.launch {
            repository.saveProxies(emptyList(), null, updateActive = true)
            repository.setProxyState(false, null)
            ProxyNetworkEngine.applyWebViewProxy(null, false)
            _transient.update { it.copy(lastExitIp = "", pageError = null) }
            _effects.tryEmit(BrowserEffect.ShowMessage("All proxies cleared"))
        }
    }

    fun testSingleProxy(proxy: ProxyItem) {
        viewModelScope.launch {
            _effects.tryEmit(BrowserEffect.ShowMessage("Testing ${proxy.host}:${proxy.port}..."))
            val res: ProxyCheckResult = ProxyNetworkEngine.checkExitIp(proxy)
            val updatedList = uiState.value.proxies.map { item ->
                if (item.id == proxy.id) {
                    item.copy(
                        isAlive = res.success,
                        lastTestedIp = res.ipAddress,
                        lastLatencyMs = res.latencyMs
                    )
                } else item
            }
            repository.saveProxies(updatedList)
            if (res.success) {
                if (uiState.value.activeProxy?.id == proxy.id && uiState.value.proxyEnabled) {
                    _transient.update { it.copy(lastExitIp = res.ipAddress) }
                }
                _effects.tryEmit(
                    BrowserEffect.ShowMessage("Alive! IP: ${res.ipAddress} (${res.latencyMs}ms)")
                )
            } else {
                _effects.tryEmit(BrowserEffect.ShowMessage("Proxy failed: ${res.error}"))
            }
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
                    val mode = if (proxyToCheck != null) "Proxy IP" else "Direct IP"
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
            _effects.tryEmit(BrowserEffect.ShowMessage("Session label set to S$sessionNumber"))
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
                val newIdentity = IdentityGenerator.randomVirtualIdentity()

                var nextProxy = state.activeProxy
                var proxyMessage = ""
                if (state.proxies.isNotEmpty() && (state.proxyEnabled || state.autoRotateOnNext)) {
                    val curIdx = state.proxies.indexOfFirst { it.id == state.activeProxy?.id }
                    nextProxy = state.proxies[(curIdx + 1) % state.proxies.size]
                    if (state.proxyEnabled) {
                        repository.setProxyState(true, nextProxy.id)
                        val res = ProxyNetworkEngine.applyWebViewProxy(nextProxy, true)
                        proxyMessage = if (res.success) " | Proxy: ${nextProxy.host}" else " | Proxy err"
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
                        lastExitIp = nextProxy?.lastTestedIp?.takeIf { state.proxyEnabled } ?: "",
                        webViewEpoch = it.webViewEpoch + 1
                    )
                }

                _effects.tryEmit(
                    BrowserEffect.ShowMessage(
                        "Next Session S$nextSession ready (${nextDevice.name})$proxyMessage"
                    )
                )
            }
        }
    }

    fun restoreCookiesFromSheet(entry: SheetEntry) {
        if (entry.cookies.isBlank()) {
            _effects.tryEmit(BrowserEffect.ShowMessage("No cookies stored in this row"))
            return
        }
        val wv = webViewRef
        WebViewPrivacyController.clearAllSessionData(getApplication(), wv) {
            WebViewPrivacyController.injectCookiesForUrl("https://www.instagram.com/", entry.cookies) {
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
                    BrowserEffect.ShowMessage("Loaded cookies for ${entry.username.ifBlank { entry.sessionLabel }}")
                )
            }
        }
    }

    fun saveCurrentSessionToSheet(
        fullName: String,
        username: String,
        status: String,
        note: String
    ) {
        val state = uiState.value
        val cookies = WebViewPrivacyController.readActiveCookies(state.currentUrl).rawCookieHeader
        val entry = SheetEntry(
            sessionLabel = "S${state.sessionNumber}",
            fullName = fullName.ifBlank { state.lastGeneratedName },
            username = username.ifBlank { state.lastGeneratedUser },
            note = note,
            cookies = cookies,
            proxyUsed = if (state.proxyEnabled && state.activeProxy != null) {
                state.activeProxy.displayAddress
            } else {
                "Direct"
            },
            exitIp = state.lastExitIp,
            deviceName = state.selectedDevice.name,
            status = status.ifBlank { "Saved" }
        )
        viewModelScope.launch {
            val updated = listOf(entry) + state.sheetEntries
            repository.saveSheetEntries(updated)
            _effects.tryEmit(BrowserEffect.ShowMessage("Saved to Sheet (${updated.size} total)"))
        }
    }

    fun deleteSheetEntry(entryId: String) {
        viewModelScope.launch {
            val updated = uiState.value.sheetEntries.filterNot { it.id == entryId }
            repository.saveSheetEntries(updated)
        }
    }

    fun clearAllSheetEntries() {
        viewModelScope.launch {
            repository.saveSheetEntries(emptyList())
            _effects.tryEmit(BrowserEffect.ShowMessage("Sheet cleared"))
        }
    }

    fun exportSheetAsCsv() {
        val entries = uiState.value.sheetEntries
        if (entries.isEmpty()) {
            _effects.tryEmit(BrowserEffect.ShowMessage("Sheet is empty"))
            return
        }
        runCatching {
            val uri = repository.exportSheetCsvUri(entries)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "JZ Pro Session Sheet (${entries.size} rows)")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            _effects.tryEmit(
                BrowserEffect.ShareCsvIntent(Intent.createChooser(shareIntent, "Export JZ Pro Sheet"))
            )
        }.onFailure {
            _effects.tryEmit(BrowserEffect.ShowMessage("Export failed: ${it.localizedMessage}"))
        }
    }

    fun copyToClipboard(label: String, text: String) {
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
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
