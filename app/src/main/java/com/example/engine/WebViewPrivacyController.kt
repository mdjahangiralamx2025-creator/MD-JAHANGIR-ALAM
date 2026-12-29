package com.example.engine

import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewDatabase
import androidx.webkit.ScriptHandler
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.example.model.CookieSiteTarget
import com.example.model.DeviceProfile
import com.example.model.DeviceProfileCatalog
import com.example.model.ParsedCookieSet
import com.example.model.VirtualIdentity
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.WeakHashMap
import java.util.concurrent.atomic.AtomicBoolean

data class CookieSnapshot(
    val rawCookieHeader: String,
    val cookieCount: Int,
    val hasSessionId: Boolean,
    val dsUserId: String,
    val platformHint: String = ""
)

object WebViewPrivacyController {

    const val DEFAULT_DESKTOP_ZOOM_PERCENT = 100
    const val DEFAULT_MOBILE_ZOOM_PERCENT = 100
    const val MIN_ZOOM_PERCENT = 30
    const val MAX_ZOOM_PERCENT = 150

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val scriptHandlers = WeakHashMap<WebView, ScriptHandler>()
    private val scriptHashes = WeakHashMap<WebView, Int>()

    fun resolveChromiumVersions(context: Context): Pair<String, String> {
        val raw = runCatching {
            WebViewCompat.getCurrentWebViewPackage(context)?.versionName
        }.getOrNull().orEmpty()
        val match = Regex("^(\\d+)\\.\\d+\\.\\d+\\.\\d+").find(raw)
        return if (match != null) {
            val full = match.value
            val major = match.groupValues[1]
            full to major
        } else {
            "131.0.6778.135" to "131"
        }
    }

    private fun alignUaWithSystemChromium(ua: String, fullVer: String, majorVer: String): String {
        return ua
            .replace(Regex("Chrome/\\d+\\.\\d+\\.\\d+\\.\\d+"), "Chrome/$fullVer")
            .replace(Regex("CriOS/\\d+\\.\\d+\\.\\d+\\.\\d+"), "CriOS/$fullVer")
            .replace(Regex("Edg/\\d+\\.\\d+\\.\\d+\\.\\d+"), "Edg/$majorVer.0.0.0")
            .replace(Regex("EdgA/\\d+\\.\\d+\\.\\d+\\.\\d+"), "EdgA/$majorVer.0.0.0")
            .replace(Regex("EdgiOS/\\d+\\.\\d+\\.\\d+\\.\\d+"), "EdgiOS/$majorVer.0.0.0")
    }

    @Suppress("DEPRECATION", "RequiresFeature")
    fun configureWebViewSettings(
        webView: WebView,
        profile: DeviceProfile,
        desktopMode: Boolean,
        softwareRenderMode: Boolean,
        nativeStealthMode: Boolean = false,
        targetUrl: String? = null,
        desktopZoomPercent: Int = DEFAULT_DESKTOP_ZOOM_PERCENT,
        mobileZoomPercent: Int = DEFAULT_MOBILE_ZOOM_PERCENT,
        darkModeEnabled: Boolean = true
    ) {
        if (webView.layoutParams == null) {
            webView.layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        applyThemeMode(webView, darkModeEnabled)
        webView.overScrollMode = View.OVER_SCROLL_NEVER
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            webView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            runCatching {
                webView.settings.safeBrowsingEnabled = false
                webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
            }
        }
        val targetLayer = if (softwareRenderMode) View.LAYER_TYPE_SOFTWARE else View.LAYER_TYPE_NONE
        if (webView.layerType != targetLayer) {
            webView.setLayerType(targetLayer, null)
        }

        val syncedUa = when {
            profile.isCustom && profile.mobileUserAgent.isNotBlank() -> profile.mobileUserAgent
            nativeStealthMode && !desktopMode ->
                DeviceProfileCatalog.sanitizeDefaultUserAgent(
                    WebSettings.getDefaultUserAgent(webView.context)
                )
            else -> {
                val (fullVer, majorVer) = resolveChromiumVersions(webView.context)
                val rawUa = if (desktopMode) profile.desktopUserAgent else profile.mobileUserAgent
                alignUaWithSystemChromium(rawUa, fullVer, majorVer)
            }
        }

        val isAccountsCenter = isAccountsCenterUrl(targetUrl ?: webView.url)
        val useDesktopScale = desktopMode && !isAccountsCenter
        val clampedDesktopZoom = desktopZoomPercent.coerceIn(MIN_ZOOM_PERCENT, MAX_ZOOM_PERCENT)
        val clampedMobileZoom = mobileZoomPercent.coerceIn(50, MAX_ZOOM_PERCENT)

        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.loadsImagesAutomatically = true
        val useDefaultDesktopFit = useDesktopScale && clampedDesktopZoom == 100
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = useDefaultDesktopFit
        settings.setSupportZoom(useDesktopScale)
        settings.builtInZoomControls = useDesktopScale
        settings.displayZoomControls = false
        settings.textZoom = if (useDesktopScale) 100 else clampedMobileZoom
        settings.setGeolocationEnabled(false)
        settings.saveFormData = false
        settings.javaScriptCanOpenWindowsAutomatically = true
        settings.setSupportMultipleWindows(false)
        settings.mediaPlaybackRequiresUserGesture = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.allowFileAccess = false
        settings.userAgentString = syncedUa

        // Strip X-Requested-With header so Meta/Instagram treats traffic as a regular browser
        if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
            runCatching {
                WebSettingsCompat.setRequestedWithHeaderOriginAllowList(settings, emptySet())
            }
        }

        webView.setInitialScale(if (useDesktopScale && !useDefaultDesktopFit) clampedDesktopZoom else 0)

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)
    }

    fun applyThemeMode(webView: WebView, darkModeEnabled: Boolean) {
        webView.setBackgroundColor(
            if (darkModeEnabled) Color.rgb(11, 15, 23) else Color.rgb(255, 255, 255)
        )
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            runCatching {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(webView.settings, darkModeEnabled)
            }
        }
    }

    fun attachDocumentStartShield(
        webView: WebView,
        profile: DeviceProfile,
        identity: VirtualIdentity,
        desktopMode: Boolean,
        shieldEnabled: Boolean,
        blockWebRtc: Boolean,
        nativeStealthMode: Boolean = false
    ) {
        val shieldScript = when {
            profile.isCustom -> {
                if (shieldEnabled) {
                    val (_, majorVer) = resolveChromiumVersions(webView.context)
                    val customMajor = Regex("Chrome/(\\d+)")
                        .find(profile.mobileUserAgent)
                        ?.groupValues
                        ?.getOrNull(1)
                        ?: majorVer
                    val isDesktopCustom = desktopMode ||
                        profile.platform == "Win32" ||
                        profile.platform == "MacIntel"
                    buildAntiCorrelationJs(
                        profile = profile,
                        identity = identity,
                        desktopMode = isDesktopCustom,
                        shieldEnabled = true,
                        blockWebRtc = blockWebRtc,
                        chromiumMajor = customMajor
                    )
                } else {
                    ""
                }
            }
            nativeStealthMode && !desktopMode -> ""
            shieldEnabled -> {
                val (_, majorVer) = resolveChromiumVersions(webView.context)
                buildAntiCorrelationJs(
                    profile = profile,
                    identity = identity,
                    desktopMode = desktopMode,
                    shieldEnabled = true,
                    blockWebRtc = blockWebRtc,
                    chromiumMajor = majorVer
                )
            }
            else -> ""
        }

        val hash = shieldScript.hashCode()
        if (scriptHashes[webView] == hash && scriptHandlers.containsKey(webView)) {
            return
        }
        runCatching { scriptHandlers.remove(webView)?.remove() }
        if (shieldScript.isBlank()) {
            scriptHashes.remove(webView)
            return
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            runCatching {
                scriptHandlers[webView] =
                    WebViewCompat.addDocumentStartJavaScript(webView, shieldScript, setOf("*"))
                scriptHashes[webView] = hash
            }
        }
    }

    private fun buildMinimalWebRtcIceGuardJs(): String {
        return """
            (function() {
              try {
                const OrigRTC = window.RTCPeerConnection || window.webkitRTCPeerConnection;
                if (OrigRTC) {
                  const SafeRTC = function RTCPeerConnection(config, constraints) {
                    const cleanConfig = Object.assign({}, config || {}, { iceServers: [] });
                    return new OrigRTC(cleanConfig, constraints);
                  };
                  SafeRTC.prototype = OrigRTC.prototype;
                  try {
                    Object.defineProperty(SafeRTC, 'toString', {
                      value: function toString() { return 'function RTCPeerConnection() { [native code] }'; },
                      configurable: true
                    });
                  } catch (e) {}
                  window.RTCPeerConnection = SafeRTC;
                  if (window.webkitRTCPeerConnection) window.webkitRTCPeerConnection = SafeRTC;
                }
              } catch (e) {}
            })();
        """.trimIndent()
    }

    fun releaseScriptHandler(webView: WebView) {
        runCatching {
            scriptHandlers.remove(webView)?.remove()
            scriptHashes.remove(webView)
        }
    }

    fun clearAllSessionData(
        context: Context,
        webView: WebView?,
        wipeDiskFiles: Boolean = true,
        onDone: () -> Unit
    ) {
        val appCtx = context.applicationContext
        val finished = AtomicBoolean(false)
        val finishOnce = {
            if (finished.compareAndSet(false, true)) {
                if (Looper.myLooper() == Looper.getMainLooper()) {
                    onDone()
                } else {
                    mainHandler.post(onDone)
                }
            }
        }
        // Safety fallback so UI never stalls on slow vendor WebView callbacks.
        mainHandler.postDelayed({ finishOnce() }, 1200L)

        mainHandler.post {
            val jsCleanup = """
                (function(){
                  try{localStorage.clear();}catch(e){}
                  try{sessionStorage.clear();}catch(e){}
                  try{
                    var cookies = (document.cookie || '').split(';');
                    for (var i = 0; i < cookies.length; i++) {
                      var eq = cookies[i].indexOf('=');
                      var name = (eq > -1 ? cookies[i].substr(0, eq) : cookies[i]).trim();
                      if (!name) continue;
                      var host = location.hostname || '';
                      document.cookie = name + '=;expires=Thu, 01 Jan 1970 00:00:00 GMT;path=/';
                      if (host) {
                        document.cookie = name + '=;expires=Thu, 01 Jan 1970 00:00:00 GMT;path=/;domain=' + host;
                        var parts = host.split('.');
                        if (parts.length >= 2) {
                          document.cookie = name + '=;expires=Thu, 01 Jan 1970 00:00:00 GMT;path=/;domain=.' + parts.slice(-2).join('.');
                        }
                      }
                    }
                  }catch(e){}
                  try{
                    if(window.indexedDB && indexedDB.databases){
                      indexedDB.databases().then(function(dbs){
                        (dbs || []).forEach(function(d){
                          try{ if(d && d.name) indexedDB.deleteDatabase(d.name); }catch(e){}
                        });
                      }).catch(function(){});
                    }
                  }catch(e){}
                  try{
                    if(navigator.serviceWorker && navigator.serviceWorker.getRegistrations){
                      navigator.serviceWorker.getRegistrations().then(function(rs){
                        (rs || []).forEach(function(r){ try{ r.unregister(); }catch(e){} });
                      }).catch(function(){});
                    }
                  }catch(e){}
                  try{
                    if(window.caches && caches.keys){
                      caches.keys().then(function(ks){
                        (ks || []).forEach(function(k){ try{ caches.delete(k); }catch(e){} });
                      }).catch(function(){});
                    }
                  }catch(e){}
                  return 'ok';
                })();
            """.trimIndent()

            val runFinalCleanup: () -> Unit = {
                runCatching {
                    webView?.apply {
                        stopLoading()
                        loadUrl("about:blank")
                        clearCache(true)
                        clearFormData()
                        clearHistory()
                        clearSslPreferences()
                        clearMatches()
                    }
                }
                if (webView != null) {
                    releaseScriptHandler(webView)
                }
                runCatching { WebStorage.getInstance().deleteAllData() }
                runCatching { GeolocationPermissions.getInstance().clearAll() }

                val cookieManager = CookieManager.getInstance()
                cookieManager.removeSessionCookies {
                    cookieManager.removeAllCookies {
                        Thread {
                            runCatching { cookieManager.flush() }
                            runCatching {
                                val db = WebViewDatabase.getInstance(appCtx)
                                db.clearHttpAuthUsernamePassword()
                                @Suppress("DEPRECATION")
                                db.clearFormData()
                            }
                            if (wipeDiskFiles) {
                                // Brief pause lets renderer flush pending deletions before disk sweep.
                                runCatching { Thread.sleep(160L) }
                                clearWebViewDiskData(appCtx)
                                runCatching {
                                    mainHandler.post {
                                        runCatching { WebStorage.getInstance().deleteAllData() }
                                        runCatching { cookieManager.removeAllCookies(null) }
                                        finishOnce()
                                    }
                                }.onFailure { finishOnce() }
                            } else {
                                finishOnce()
                            }
                        }.start()
                    }
                }
            }

            if (webView != null) {
                var jsDone = false
                val proceed = {
                    if (!jsDone) {
                        jsDone = true
                        runFinalCleanup()
                    }
                }
                mainHandler.postDelayed({ proceed() }, 280L)
                val dispatched = runCatching {
                    webView.stopLoading()
                    webView.evaluateJavascript(jsCleanup) {
                        proceed()
                    }
                    true
                }.getOrDefault(false)
                if (!dispatched) {
                    proceed()
                }
            } else {
                runFinalCleanup()
            }
        }
    }

    private fun clearWebViewDiskData(appCtx: Context) {
        // Clear app HTTP/WebView/code caches (never touches filesDir or DataStore prefs).
        clearDirectoryContents(appCtx.cacheDir)
        clearDirectoryContents(appCtx.codeCacheDir)
        appCtx.externalCacheDir?.let { clearDirectoryContents(it) }

        val targetNames = listOf(
            "Cache",
            "Code Cache",
            "GPUCache",
            "DawnCache",
            "DawnGraphiteCache",
            "DawnWebGPUCache",
            "GrShaderCache",
            "ShaderCache",
            "Local Storage",
            "Session Storage",
            "IndexedDB",
            "Service Worker",
            "blob_storage",
            "File System",
            "WebStorage",
            "shared_proto_db",
            "databases",
            "Local Extension Settings",
            "AutofillStrikeDatabase",
            "Session",
            "Sessions",
            "Web Data",
            "Web Data-journal",
            "History",
            "History-journal",
            "Favicons",
            "Favicons-journal",
            "Visited Links",
            "Network Persistent State",
            "TransportSecurity",
            "Reporting and NEL",
            "Reporting and NEL-journal",
            "SharedStorage",
            "SharedStorage-wal",
            "Trust Tokens",
            "Trust Tokens-journal",
            "Top Sites",
            "Top Sites-journal",
            "Shortcuts",
            "Shortcuts-journal",
            "Login Data",
            "Login Data-journal",
            "MediaDeviceSalts",
            "MediaDeviceSalts-journal"
        )

        val webViewRoots = listOf(
            File(appCtx.dataDir, "app_webview"),
            File(appCtx.dataDir, "app_webview/Default"),
            runCatching { appCtx.getDir("webview", Context.MODE_PRIVATE) }.getOrNull(),
            runCatching {
                File(appCtx.getDir("webview", Context.MODE_PRIVATE), "Default")
            }.getOrNull()
        ).filterNotNull().distinctBy { it.absolutePath }

        webViewRoots.forEach { root ->
            if (!root.exists() || !root.isDirectory) return@forEach
            targetNames.forEach { name ->
                val f = File(root, name)
                if (f.exists()) {
                    runCatching {
                        if (f.isDirectory) {
                            f.deleteRecursively()
                        } else {
                            f.delete()
                        }
                    }
                }
            }
        }

        // Remove legacy Android WebView SQLite files only (never touch app DBs/DataStore).
        listOf("webview.db", "webview.db-journal", "webviewCache.db", "webviewCache.db-journal")
            .forEach { dbName ->
                runCatching { appCtx.deleteDatabase(dbName) }
            }
    }

    private fun clearDirectoryContents(dir: File?) {
        if (dir == null || !dir.exists() || !dir.isDirectory) return
        val children = dir.listFiles() ?: return
        children.forEach { child ->
            runCatching {
                if (child.isDirectory) {
                    child.deleteRecursively()
                } else {
                    child.delete()
                }
            }
        }
    }

    fun injectCookiesUniversal(
        parsed: ParsedCookieSet,
        targetChoice: CookieSiteTarget,
        currentUrl: String,
        onDone: (String) -> Unit
    ): String {
        val currentHost = runCatching { Uri.parse(currentUrl).host?.lowercase().orEmpty() }.getOrDefault("")
        val effectiveTarget = when {
            targetChoice != CookieSiteTarget.AUTO -> targetChoice
            parsed.detectedTarget != CookieSiteTarget.AUTO -> parsed.detectedTarget
            currentHost.contains("facebook.com") || currentHost.contains("fb.com") -> CookieSiteTarget.FACEBOOK
            currentHost.isNotBlank() && !currentHost.contains("instagram.com") -> CookieSiteTarget.CURRENT_SITE
            else -> CookieSiteTarget.INSTAGRAM
        }

        val landingUrl = when (effectiveTarget) {
            CookieSiteTarget.FACEBOOK -> "https://m.facebook.com/"
            CookieSiteTarget.INSTAGRAM -> "https://www.instagram.com/"
            CookieSiteTarget.CURRENT_SITE, CookieSiteTarget.AUTO -> {
                when {
                    parsed.customDomain.isNotBlank() -> "https://${parsed.customDomain.trimStart('.')}/"
                    currentUrl.startsWith("http", ignoreCase = true) &&
                        !currentUrl.startsWith("https://jzpro.local", ignoreCase = true) -> currentUrl
                    else -> "https://www.instagram.com/"
                }
            }
        }

        mainHandler.post {
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            parsed.entries.forEach { entry ->
                val cleanVal = entry.value.replace(";", "").trim()
                val explicitDomain = entry.domain.trim()
                val cleanPath = entry.path.ifBlank { "/" }
                when {
                    explicitDomain.isNotBlank() && effectiveTarget == CookieSiteTarget.CURRENT_SITE -> {
                        val hostOnly = explicitDomain.trimStart('.')
                        val targetOrigin = "https://$hostOnly"
                        cm.setCookie(targetOrigin, "${entry.name}=$cleanVal; Domain=$explicitDomain; Path=$cleanPath; Secure")
                    }
                    effectiveTarget == CookieSiteTarget.FACEBOOK -> {
                        listOf("https://m.facebook.com", "https://www.facebook.com", "https://facebook.com").forEach { origin ->
                            cm.setCookie(origin, "${entry.name}=$cleanVal; Domain=.facebook.com; Path=$cleanPath; Secure")
                        }
                    }
                    effectiveTarget == CookieSiteTarget.INSTAGRAM -> {
                        listOf("https://www.instagram.com", "https://instagram.com").forEach { origin ->
                            cm.setCookie(origin, "${entry.name}=$cleanVal; Domain=.instagram.com; Path=$cleanPath; Secure")
                        }
                    }
                    else -> {
                        val host = runCatching { Uri.parse(landingUrl).host.orEmpty() }.getOrDefault("")
                        val origin = if (host.isNotBlank()) "https://$host" else landingUrl
                        val domAttr = if (host.contains(".")) "; Domain=.${host.removePrefix("www.")}" else ""
                        cm.setCookie(origin, "${entry.name}=$cleanVal$domAttr; Path=$cleanPath; Secure")
                    }
                }
            }
            onDone(landingUrl)
            Thread { runCatching { cm.flush() } }.start()
        }
        return landingUrl
    }

    fun extractFacebookUid(currentUrl: String? = null): String {
        val cm = CookieManager.getInstance()
        val fbUrls = linkedSetOf(
            "https://m.facebook.com/",
            "https://www.facebook.com/",
            "https://facebook.com/",
            "https://mbasic.facebook.com/"
        )
        if (!currentUrl.isNullOrBlank() &&
            (currentUrl.contains("facebook.com", ignoreCase = true) || currentUrl.contains("fb.com", ignoreCase = true))
        ) {
            fbUrls.add(currentUrl)
        }
        var fallbackIUser = ""
        fbUrls.forEach { url ->
            val raw = runCatching { cm.getCookie(url).orEmpty() }.getOrDefault("")
            raw.split(";").forEach { part ->
                val trimmed = part.trim()
                val eq = trimmed.indexOf('=')
                if (eq > 0) {
                    val key = trimmed.substring(0, eq).trim()
                    val value = trimmed.substring(eq + 1).trim()
                    if (key == "c_user" && value.isNotBlank()) {
                        return value
                    }
                    if (key == "i_user" && value.isNotBlank() && fallbackIUser.isBlank()) {
                        fallbackIUser = value
                    }
                }
            }
        }
        return fallbackIUser
    }

    fun readActiveCookies(currentUrl: String?): CookieSnapshot {
        val cookieManager = CookieManager.getInstance()
        val host = runCatching { Uri.parse(currentUrl.orEmpty()).host?.lowercase().orEmpty() }.getOrDefault("")
        val igUrls = listOf(
            "https://www.instagram.com/",
            "https://instagram.com/",
            "https://i.instagram.com/",
            "https://accountscenter.instagram.com/"
        )
        val fbUrls = listOf(
            "https://m.facebook.com/",
            "https://www.facebook.com/",
            "https://facebook.com/",
            "https://mbasic.facebook.com/",
            "https://accountscenter.facebook.com/"
        )

        val urlsToCheck = linkedSetOf<String>()
        val siteLabel: String
        when {
            host.contains("facebook.com") || host.contains("fb.com") -> {
                siteLabel = "Facebook"
                urlsToCheck.addAll(fbUrls)
                if (!currentUrl.isNullOrBlank()) urlsToCheck.add(currentUrl)
            }
            host.contains("instagram.com") -> {
                siteLabel = "Instagram"
                urlsToCheck.addAll(igUrls)
                if (!currentUrl.isNullOrBlank()) urlsToCheck.add(currentUrl)
            }
            host.isNotBlank() && currentUrl?.startsWith("http") == true -> {
                siteLabel = host.removePrefix("www.")
                urlsToCheck.add(currentUrl)
                urlsToCheck.add("https://$host/")
                urlsToCheck.add("https://${host.removePrefix("www.")}/")
            }
            else -> {
                siteLabel = "Browser"
                urlsToCheck.addAll(igUrls)
                urlsToCheck.addAll(fbUrls)
            }
        }

        fun collectFromUrls(urls: Iterable<String>): LinkedHashMap<String, String> {
            val map = linkedMapOf<String, String>()
            urls.forEach { url ->
                val raw = runCatching { cookieManager.getCookie(url).orEmpty() }.getOrDefault("")
                raw.split(";").forEach { part ->
                    val trimmed = part.trim()
                    val eqIdx = trimmed.indexOf('=')
                    if (eqIdx > 0) {
                        val key = trimmed.substring(0, eqIdx).trim()
                        val value = trimmed.substring(eqIdx + 1).trim()
                        if (key.isNotEmpty()) {
                            map[key] = value
                        }
                    }
                }
            }
            return map
        }

        var mergedMap = collectFromUrls(urlsToCheck)
        if (mergedMap.isEmpty() && host.isNotBlank()) {
            mergedMap = collectFromUrls(igUrls + fbUrls)
        }

        val header = mergedMap.entries.joinToString("; ") { "${it.key}=${it.value}" }
        val fbUid = mergedMap["c_user"].orEmpty().ifBlank { mergedMap["i_user"].orEmpty() }
        val igUid = mergedMap["ds_user_id"].orEmpty()
        val hasSessionId = !mergedMap["sessionid"].isNullOrBlank() ||
            (fbUid.isNotBlank() && !mergedMap["xs"].isNullOrBlank())
        val detectedHint = when {
            fbUid.isNotBlank() || !mergedMap["xs"].isNullOrBlank() -> "Facebook"
            !mergedMap["sessionid"].isNullOrBlank() || igUid.isNotBlank() -> "Instagram"
            else -> siteLabel
        }
        return CookieSnapshot(
            rawCookieHeader = header,
            cookieCount = mergedMap.size,
            hasSessionId = hasSessionId,
            dsUserId = fbUid.ifBlank { igUid },
            platformHint = detectedHint
        )
    }

    fun buildAntiCorrelationJs(
        profile: DeviceProfile,
        identity: VirtualIdentity,
        desktopMode: Boolean,
        shieldEnabled: Boolean,
        blockWebRtc: Boolean,
        chromiumMajor: String = "131"
    ): String {
        if (!shieldEnabled) return ""
        val isIosSafari = !desktopMode && (profile.platform.equals("iPhone", ignoreCase = true) ||
            profile.platform.equals("iPad", ignoreCase = true))
        val isDesktopMac = (desktopMode && profile.desktopUserAgent.contains("Macintosh", ignoreCase = true)) ||
            profile.platform.equals("MacIntel", ignoreCase = true)

        val effectivePlatform = when {
            profile.isCustom -> profile.platform
            isDesktopMac -> "MacIntel"
            desktopMode -> "Win32"
            else -> profile.platform
        }
        val effectiveVendor = when {
            profile.isCustom -> profile.vendor
            isIosSafari || isDesktopMac -> "Apple Computer, Inc."
            profile.browserId == "firefox" -> ""
            else -> profile.vendor
        }
        val platformJs = JSONObject.quote(effectivePlatform)
        val vendorJs = JSONObject.quote(effectiveVendor)
        val langJs = JSONObject.quote(identity.locale)
        val langShortJs = JSONObject.quote(identity.locale.substringBefore("-").ifBlank { "en" })
        val hw = if (desktopMode) 8 else profile.hardwareConcurrency
        val mem = if (desktopMode) 8 else profile.deviceMemoryGb
        val touchPoints = if (desktopMode) 0 else 5

        val scrW = if (desktopMode) 1920 else profile.screenWidth
        val scrH = if (desktopMode) 1080 else profile.screenHeight
        val canvasSeed = identity.canvasNoiseSeed

        val (webglVendor, webglRenderer) = when {
            isIosSafari -> "Apple Inc." to "Apple GPU"
            isDesktopMac -> "Apple Inc." to "Apple M2"
            desktopMode -> "Google Inc. (Intel)" to "ANGLE (Intel, Intel(R) UHD Graphics 630 Direct3D11 vs_5_0 ps_5_0, D3D11)"
            profile.name.contains("Pixel", ignoreCase = true) -> "Google Inc. (ARM)" to "ANGLE (ARM, Mali-G715, OpenGL ES 3.2)"
            profile.name.contains("Redmi", ignoreCase = true) -> "Google Inc. (ARM)" to "ANGLE (ARM, Mali-G610 MC6, OpenGL ES 3.2)"
            else -> "Google Inc. (Qualcomm)" to "ANGLE (Qualcomm, Adreno (TM) 750, OpenGL ES 3.2)"
        }
        val glVendorJs = JSONObject.quote(webglVendor)
        val glRendererJs = JSONObject.quote(webglRenderer)

        val isFirefox = profile.browserId == "firefox" ||
            (profile.isCustom && (profile.mobileUserAgent.contains("Firefox/", ignoreCase = true) ||
                profile.mobileUserAgent.contains("FxiOS/", ignoreCase = true)))
        val chMajorJs = JSONObject.quote(chromiumMajor)
        val chModelJs = JSONObject.quote(profile.osBadge.substringAfter("•").trim())
        val chromeOrSafariPatch = if (isIosSafari || isDesktopMac || isFirefox) {
            """
            try {
              if ('userAgentData' in navigator) {
                defineNativeGetter(Navigator.prototype, 'userAgentData', function userAgentData() { return undefined; });
              }
            } catch (e) {}
            """.trimIndent()
        } else {
            val chPlatform = JSONObject.quote(if (desktopMode) "Windows" else "Android")
            val chMobile = if (desktopMode) "false" else "true"
            val brandName = when (profile.browserId) {
                "opera", "opera_gx" -> "Opera"
                "edge" -> "Microsoft Edge"
                "brave" -> "Brave"
                "vivaldi" -> "Vivaldi"
                "samsung" -> "Samsung Internet"
                "yandex" -> "Yandex"
                "ddg" -> "DuckDuckGo"
                "uc" -> "UCBrowser"
                else -> "Google Chrome"
            }
            val brandJs = JSONObject.quote(brandName)
            """
            try {
              if (navigator.userAgentData) {
                const origUad = navigator.userAgentData;
                const cleanBrands = [
                  { brand: 'Chromium', version: $chMajorJs },
                  { brand: $brandJs, version: $chMajorJs },
                  { brand: 'Not_A Brand', version: '24' }
                ];
                const getHighEntropyValues = makeNative(function getHighEntropyValues(hints) {
                  if (origUad.getHighEntropyValues) {
                    return origUad.getHighEntropyValues(hints).then(function(v) {
                      return Object.assign({}, v, {
                        brands: cleanBrands,
                        fullVersionList: cleanBrands,
                        platform: $chPlatform,
                        mobile: $chMobile,
                        model: $chModelJs
                      });
                    });
                  }
                  return Promise.resolve({ brands: cleanBrands, platform: $chPlatform, mobile: $chMobile, model: $chModelJs });
                }, 'getHighEntropyValues');
                const toJSON = makeNative(function toJSON() {
                  return { brands: cleanBrands, mobile: $chMobile, platform: $chPlatform };
                }, 'toJSON');
                const fakeUad = {
                  brands: cleanBrands,
                  mobile: $chMobile,
                  platform: $chPlatform,
                  getHighEntropyValues: getHighEntropyValues,
                  toJSON: toJSON
                };
                defineNativeGetter(Navigator.prototype, 'userAgentData', function userAgentData() { return fakeUad; });
              }
            } catch (e) {}
            """.trimIndent()
        }

        val desktopTouchMask = if (desktopMode) {
            """
            try {
              if ('ontouchstart' in window) { delete window.ontouchstart; }
              defineNativeGetter(window, 'ontouchstart', function ontouchstart() { return undefined; });
            } catch (e) {}
            """.trimIndent()
        } else ""

        val webRtcIceSanitizer = if (blockWebRtc) {
            """
            try {
              const OrigRTC = window.RTCPeerConnection || window.webkitRTCPeerConnection;
              if (OrigRTC) {
                const SafeRTC = makeNative(function RTCPeerConnection(config, constraints) {
                  const cleanConfig = Object.assign({}, config || {}, { iceServers: [] });
                  return new OrigRTC(cleanConfig, constraints);
                }, 'RTCPeerConnection');
                SafeRTC.prototype = OrigRTC.prototype;
                window.RTCPeerConnection = SafeRTC;
                if (window.webkitRTCPeerConnection) window.webkitRTCPeerConnection = SafeRTC;
              }
            } catch (e) {}
            """.trimIndent()
        } else ""

        return """
            (function() {
              const S_KEY = Symbol.for('jz_shield_state');
              if (window[S_KEY] && window[S_KEY].applied) return;
              window[S_KEY] = { applied: true, canvasSeed: $canvasSeed };

              // Native-code toString cloak so BotGuard/Meta prototype integrity checks pass
              const nativeNames = new WeakMap();
              const origToStr = Function.prototype.toString;
              const safeToStr = function toString() {
                if (nativeNames.has(this)) {
                  return 'function ' + nativeNames.get(this) + '() { [native code] }';
                }
                return origToStr.call(this);
              };
              nativeNames.set(safeToStr, 'toString');
              try {
                Object.defineProperty(Function.prototype, 'toString', {
                  value: safeToStr,
                  writable: true,
                  configurable: true
                });
              } catch (e) {}

              function makeNative(fn, name) {
                if (typeof fn === 'function') nativeNames.set(fn, name || fn.name || '');
                return fn;
              }
              function defineNativeGetter(target, prop, getterFn) {
                try {
                  nativeNames.set(getterFn, 'get ' + prop);
                  Object.defineProperty(target, prop, {
                    get: getterFn,
                    enumerable: true,
                    configurable: true
                  });
                } catch (e) {}
              }

              try {
                if (navigator.webdriver) {
                  defineNativeGetter(Navigator.prototype, 'webdriver', function webdriver() { return false; });
                }
              } catch (e) {}
              defineNativeGetter(Navigator.prototype, 'platform', function platform() { return $platformJs; });
              defineNativeGetter(Navigator.prototype, 'vendor', function vendor() { return $vendorJs; });
              defineNativeGetter(Navigator.prototype, 'hardwareConcurrency', function hardwareConcurrency() { return $hw; });
              defineNativeGetter(Navigator.prototype, 'deviceMemory', function deviceMemory() { return $mem; });
              defineNativeGetter(Navigator.prototype, 'maxTouchPoints', function maxTouchPoints() { return $touchPoints; });
              defineNativeGetter(Navigator.prototype, 'language', function language() { return $langJs; });
              defineNativeGetter(Navigator.prototype, 'languages', function languages() { return [$langJs, $langShortJs]; });

              try {
                const isDesk = ${if (desktopMode) "true" else "false"};
                const realW = (window.innerWidth && window.innerWidth > 200) ? Math.round(window.innerWidth) : $scrW;
                const realH = (window.innerHeight && window.innerHeight > 300) ? Math.round(window.innerHeight) : $scrH;
                const targetW = isDesk ? $scrW : realW;
                const targetH = isDesk ? $scrH : Math.max($scrH, realH);
                defineNativeGetter(Screen.prototype, 'width', function width() { return targetW; });
                defineNativeGetter(Screen.prototype, 'height', function height() { return targetH; });
                defineNativeGetter(Screen.prototype, 'availWidth', function availWidth() { return targetW; });
                defineNativeGetter(Screen.prototype, 'availHeight', function availHeight() { return targetH; });
                defineNativeGetter(Screen.prototype, 'colorDepth', function colorDepth() { return 24; });
                defineNativeGetter(Screen.prototype, 'pixelDepth', function pixelDepth() { return 24; });
              } catch (e) {}

              // Non-destructive offscreen canvas clone tweak (preserves page rendering & consistent hash)
              try {
                if (!window[S_KEY].canvasPatched) {
                  window[S_KEY].canvasPatched = true;
                  const origToDataUrl = HTMLCanvasElement.prototype.toDataURL;
                  HTMLCanvasElement.prototype.toDataURL = makeNative(function toDataURL() {
                    try {
                      if (this.width > 16 && this.height > 16 && this.width <= 600 && this.height <= 600) {
                        const clone = document.createElement('canvas');
                        clone.width = this.width;
                        clone.height = this.height;
                        const cctx = clone.getContext('2d');
                        if (cctx) {
                          cctx.drawImage(this, 0, 0);
                          const s = Number((window[S_KEY] && window[S_KEY].canvasSeed) || 1);
                          const img = cctx.getImageData(0, 0, 1, 1);
                          img.data[0] = (img.data[0] + (s % 3) - 1 + 256) % 256;
                          img.data[1] = (img.data[1] + ((s >> 2) % 3) - 1 + 256) % 256;
                          cctx.putImageData(img, 0, 0);
                          return origToDataUrl.apply(clone, arguments);
                        }
                      }
                    } catch (e) {}
                    return origToDataUrl.apply(this, arguments);
                  }, 'toDataURL');
                }
              } catch (e) {}

              try {
                const patchGl = function(proto) {
                  if (!proto || !proto.getParameter) return;
                  const orig = proto.getParameter;
                  proto.getParameter = makeNative(function getParameter(param) {
                    if (param === 37445) return $glVendorJs;
                    if (param === 37446) return $glRendererJs;
                    return orig.apply(this, arguments);
                  }, 'getParameter');
                };
                patchGl(window.WebGLRenderingContext && WebGLRenderingContext.prototype);
                patchGl(window.WebGL2RenderingContext && WebGL2RenderingContext.prototype);
              } catch (e) {}

              $desktopTouchMask
              $chromeOrSafariPatch
              $webRtcIceSanitizer
            })();
        """.trimIndent()
    }

    fun buildDynamicIdentityRefreshJs(identity: VirtualIdentity): String {
        val macJs = JSONObject.quote(identity.virtualMac)
        val serialJs = JSONObject.quote(identity.deviceSerial)
        return """
            (function() {
              try {
                const st = window[Symbol.for('jz_shield_state')] || {};
                st.canvasSeed = ${identity.canvasNoiseSeed};
                st.mac = $macJs;
                st.serial = $serialJs;
                window[Symbol.for('jz_shield_state')] = st;
              } catch (e) {}
            })();
        """.trimIndent()
    }

    fun isAccountsCenterUrl(url: String?): Boolean {
        val lower = url.orEmpty().lowercase()
        if (lower.isBlank()) return false
        return lower.contains("accountscenter.") ||
            lower.contains("auth.meta.com") ||
            lower.contains("horizon.meta.com") ||
            lower.contains("meta.com/account") ||
            lower.contains("/two_factor") ||
            lower.contains("/account_overview") ||
            lower.contains("accountscenter.instagram.com") ||
            lower.contains("accountscenter.facebook.com")
    }

    fun syncViewportForUrl(
        webView: WebView,
        url: String?,
        desktopMode: Boolean,
        desktopZoomPercent: Int = DEFAULT_DESKTOP_ZOOM_PERCENT,
        mobileZoomPercent: Int = DEFAULT_MOBILE_ZOOM_PERCENT
    ) {
        val isAccountsCenter = isAccountsCenterUrl(url)
        val useDesktopScale = desktopMode && !isAccountsCenter
        val clampedDesktopZoom = desktopZoomPercent.coerceIn(MIN_ZOOM_PERCENT, MAX_ZOOM_PERCENT)
        val clampedMobileZoom = mobileZoomPercent.coerceIn(50, MAX_ZOOM_PERCENT)
        val useDefaultDesktopFit = useDesktopScale && clampedDesktopZoom == 100
        webView.settings.loadWithOverviewMode = useDefaultDesktopFit
        webView.settings.setSupportZoom(useDesktopScale)
        webView.settings.builtInZoomControls = useDesktopScale
        webView.settings.displayZoomControls = false
        webView.settings.textZoom = if (useDesktopScale) 100 else clampedMobileZoom
        webView.setInitialScale(if (useDesktopScale && !useDefaultDesktopFit) clampedDesktopZoom else 0)
        webView.evaluateJavascript(
            buildViewportZoomJs(desktopMode, url, clampedDesktopZoom),
            null
        )
    }

    fun buildViewportZoomJs(
        desktopMode: Boolean,
        url: String? = null,
        zoomPercent: Int = DEFAULT_DESKTOP_ZOOM_PERCENT
    ): String {
        val useMobileResponsive = !desktopMode || isAccountsCenterUrl(url)
        val clampedZoom = zoomPercent.coerceIn(MIN_ZOOM_PERCENT, MAX_ZOOM_PERCENT)
        val scaleStr = String.format(Locale.US, "%.2f", clampedZoom / 100.0)
        val content = when {
            useMobileResponsive ->
                "width=device-width, initial-scale=1.0, minimum-scale=1.0, maximum-scale=1.0, user-scalable=no"
            clampedZoom == 100 ->
                "width=1024, initial-scale=1.0, minimum-scale=0.30, maximum-scale=3.0, user-scalable=yes"
            else ->
                "width=720, initial-scale=$scaleStr, minimum-scale=$scaleStr, maximum-scale=$scaleStr, user-scalable=no"
        }
        val resetScroll = if (useMobileResponsive) "try{window.scrollTo(0,0);}catch(e){}" else ""
        return """
            (function() {
              try {
                var target = '$content';
                window.__jzVpContent = target;
                function applyLock() {
                  var c = window.__jzVpContent || target;
                  var meta = document.querySelector('meta[name="viewport"]');
                  if (meta) {
                    if (meta.getAttribute('content') !== c) {
                      meta.setAttribute('content', c);
                    }
                  } else if (document.head) {
                    meta = document.createElement('meta');
                    meta.name = 'viewport';
                    meta.content = c;
                    document.head.appendChild(meta);
                  }
                }
                applyLock();
                if (!window.__jzVpObserver && window.MutationObserver && document.documentElement) {
                  var obs = new MutationObserver(function() { applyLock(); });
                  obs.observe(document.head || document.documentElement, {
                    childList: true,
                    subtree: true,
                    attributes: true,
                    attributeFilter: ['content']
                  });
                  window.__jzVpObserver = obs;
                }
                $resetScroll
              } catch (e) {}
            })();
        """.trimIndent()
    }
}
