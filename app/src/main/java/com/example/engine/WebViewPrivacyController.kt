package com.example.engine

import android.content.Context
import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewDatabase
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.example.model.DeviceProfile
import com.example.model.VirtualIdentity
import org.json.JSONObject

data class CookieSnapshot(
    val rawCookieHeader: String,
    val cookieCount: Int,
    val hasSessionId: Boolean,
    val dsUserId: String
)

object WebViewPrivacyController {

    private val mainHandler = Handler(Looper.getMainLooper())

    @Suppress("DEPRECATION", "RequiresFeature")
    fun configureWebViewSettings(
        webView: WebView,
        profile: DeviceProfile,
        desktopMode: Boolean,
        softwareRenderMode: Boolean
    ) {
        webView.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        webView.setBackgroundColor(Color.WHITE)
        webView.overScrollMode = View.OVER_SCROLL_NEVER
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            webView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        }
        // LAYER_TYPE_NONE lets Chromium composite directly on GPU without extra offscreen buffer lag
        webView.setLayerType(
            if (softwareRenderMode) View.LAYER_TYPE_SOFTWARE else View.LAYER_TYPE_NONE,
            null
        )

        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.loadsImagesAutomatically = true
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = desktopMode
        settings.setSupportZoom(true)
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.setGeolocationEnabled(false)
        settings.saveFormData = false
        settings.javaScriptCanOpenWindowsAutomatically = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.allowFileAccess = true
        settings.userAgentString = if (desktopMode) profile.desktopUserAgent else profile.mobileUserAgent

        // Strip X-Requested-With: <packageName> header so Instagram does not tag requests as an embedded WebView
        if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
            runCatching {
                WebSettingsCompat.setRequestedWithHeaderOriginAllowList(settings, emptySet())
            }
        }

        if (desktopMode) {
            webView.setInitialScale(0)
        }

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)
    }

    fun attachDocumentStartShield(
        webView: WebView,
        profile: DeviceProfile,
        identity: VirtualIdentity,
        desktopMode: Boolean,
        shieldEnabled: Boolean,
        blockWebRtc: Boolean
    ) {
        if (!shieldEnabled) return
        val script = buildAntiCorrelationJs(
            profile = profile,
            identity = identity,
            desktopMode = desktopMode,
            shieldEnabled = true,
            blockWebRtc = blockWebRtc
        )
        if (script.isBlank()) return
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            runCatching {
                WebViewCompat.addDocumentStartJavaScript(webView, script, setOf("*"))
            }
        }
    }

    fun clearAllSessionData(context: Context, webView: WebView?, onDone: () -> Unit) {
        mainHandler.post {
            runCatching {
                webView?.apply {
                    stopLoading()
                    clearCache(true)
                    clearFormData()
                    clearHistory()
                    evaluateJavascript(
                        """
                        try{localStorage.clear();sessionStorage.clear();}catch(e){}
                        try{if(navigator.serviceWorker){navigator.serviceWorker.getRegistrations().then(function(rs){rs.forEach(function(r){r.unregister();});});}}catch(e){}
                        try{if(window.caches){caches.keys().then(function(ks){ks.forEach(function(k){caches.delete(k);});});}}catch(e){}
                        """.trimIndent(),
                        null
                    )
                }
            }
            runCatching {
                WebStorage.getInstance().deleteAllData()
                WebViewDatabase.getInstance(context).clearHttpAuthUsernamePassword()
                @Suppress("DEPRECATION")
                WebViewDatabase.getInstance(context).clearFormData()
            }
            val cookieManager = CookieManager.getInstance()
            cookieManager.removeSessionCookies(null)
            cookieManager.removeAllCookies {
                cookieManager.flush()
                mainHandler.post { onDone() }
            }
        }
    }

    fun injectInstagramCookies(cookieMap: Map<String, String>, onDone: () -> Unit) {
        mainHandler.post {
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            val domains = listOf("https://www.instagram.com", "https://instagram.com")
            domains.forEach { domain ->
                cookieMap.forEach { (key, value) ->
                    val cleanVal = value.replace(";", "").trim()
                    cm.setCookie(domain, "$key=$cleanVal; Domain=.instagram.com; Path=/; Secure")
                }
            }
            cm.flush()
            onDone()
        }
    }

    fun readActiveCookies(currentUrl: String?): CookieSnapshot {
        val cookieManager = CookieManager.getInstance()
        val urlsToCheck = linkedSetOf(
            "https://www.instagram.com/",
            "https://instagram.com/",
            "https://i.instagram.com/"
        )
        if (!currentUrl.isNullOrBlank() && currentUrl.startsWith("http")) {
            urlsToCheck.add(currentUrl)
        }

        val mergedMap = linkedMapOf<String, String>()
        urlsToCheck.forEach { url ->
            val raw = runCatching { cookieManager.getCookie(url).orEmpty() }.getOrDefault("")
            raw.split(";").forEach { part ->
                val trimmed = part.trim()
                val eqIdx = trimmed.indexOf('=')
                if (eqIdx > 0) {
                    val key = trimmed.substring(0, eqIdx).trim()
                    val value = trimmed.substring(eqIdx + 1).trim()
                    if (key.isNotEmpty()) {
                        mergedMap[key] = value
                    }
                }
            }
        }

        val header = mergedMap.entries.joinToString("; ") { "${it.key}=${it.value}" }
        val hasSessionId = !mergedMap["sessionid"].isNullOrBlank()
        val dsUserId = mergedMap["ds_user_id"].orEmpty()
        return CookieSnapshot(
            rawCookieHeader = header,
            cookieCount = mergedMap.size,
            hasSessionId = hasSessionId,
            dsUserId = dsUserId
        )
    }

    fun buildAntiCorrelationJs(
        profile: DeviceProfile,
        identity: VirtualIdentity,
        desktopMode: Boolean,
        shieldEnabled: Boolean,
        blockWebRtc: Boolean
    ): String {
        if (!shieldEnabled) return ""
        val isIosSafari = !desktopMode && profile.platform.equals("iPhone", ignoreCase = true)
        val isDesktopMac = desktopMode && profile.desktopUserAgent.contains("Macintosh", ignoreCase = true)

        val effectivePlatform = when {
            isDesktopMac -> "MacIntel"
            desktopMode -> "Win32"
            else -> profile.platform
        }
        val effectiveVendor = when {
            isIosSafari || isDesktopMac -> "Apple Computer, Inc."
            else -> profile.vendor
        }
        val platformJs = JSONObject.quote(effectivePlatform)
        val vendorJs = JSONObject.quote(effectiveVendor)
        val langJs = JSONObject.quote(identity.locale)
        val langShortJs = JSONObject.quote(identity.locale.substringBefore("-").ifBlank { "en" })
        val hw = if (desktopMode) 8 else profile.hardwareConcurrency
        val mem = if (desktopMode) 8 else profile.deviceMemoryGb
        val touchPoints = if (desktopMode) 0 else 5

        val chromeOrSafariPatch = if (isIosSafari || isDesktopMac) {
            "try { if ('userAgentData' in navigator) Object.defineProperty(Navigator.prototype, 'userAgentData', { get: () => undefined, configurable: true }); } catch (e) {}"
        } else {
            val chPlatform = JSONObject.quote(if (desktopMode) "Windows" else "Android")
            val chMobile = if (desktopMode) "false" else "true"
            val brandName = when {
                profile.name.contains("Opera", ignoreCase = true) -> "Opera"
                profile.name.contains("Edge", ignoreCase = true) -> "Microsoft Edge"
                profile.name.contains("Brave", ignoreCase = true) -> "Brave"
                profile.name.contains("Samsung", ignoreCase = true) -> "Samsung Internet"
                else -> "Google Chrome"
            }
            val brandJs = JSONObject.quote(brandName)
            """
            try {
              if (!window.chrome) window.chrome = { runtime: {} };
              if (navigator.userAgentData) {
                const origUad = navigator.userAgentData;
                const cleanBrands = [{ brand: 'Chromium', version: '131' }, { brand: $brandJs, version: '131' }, { brand: 'Not_A Brand', version: '24' }];
                Object.defineProperty(navigator, 'userAgentData', {
                  get: () => ({
                    brands: cleanBrands,
                    mobile: $chMobile,
                    platform: $chPlatform,
                    getHighEntropyValues: (hints) => origUad.getHighEntropyValues ? origUad.getHighEntropyValues(hints).then(v => Object.assign({}, v, { brands: cleanBrands, fullVersionList: cleanBrands, platform: $chPlatform, mobile: $chMobile })) : Promise.resolve({ brands: cleanBrands, platform: $chPlatform, mobile: $chMobile }),
                    toJSON: () => ({ brands: cleanBrands, mobile: $chMobile, platform: $chPlatform })
                  }),
                  configurable: true
                });
              }
            } catch (e) {}
            """.trimIndent()
        }

        val webRtcIceSanitizer = if (blockWebRtc) {
            """
            try {
              const OrigRTC = window.RTCPeerConnection || window.webkitRTCPeerConnection;
              if (OrigRTC) {
                const SafeRTC = function(config, constraints) {
                  const cleanConfig = Object.assign({}, config || {}, { iceServers: [] });
                  return new OrigRTC(cleanConfig, constraints);
                };
                SafeRTC.prototype = OrigRTC.prototype;
                window.RTCPeerConnection = SafeRTC;
                if (window.webkitRTCPeerConnection) window.webkitRTCPeerConnection = SafeRTC;
              }
            } catch (e) {}
            """.trimIndent()
        } else ""

        return """
            (function() {
              if (window.__jzShieldApplied) return;
              window.__jzShieldApplied = true;
              try { Object.defineProperty(Navigator.prototype, 'webdriver', { get: () => false, configurable: true }); } catch (e) {}
              try { Object.defineProperty(Navigator.prototype, 'platform', { get: () => $platformJs, configurable: true }); } catch (e) {}
              try { Object.defineProperty(Navigator.prototype, 'vendor', { get: () => $vendorJs, configurable: true }); } catch (e) {}
              try { Object.defineProperty(Navigator.prototype, 'hardwareConcurrency', { get: () => $hw, configurable: true }); } catch (e) {}
              try { Object.defineProperty(Navigator.prototype, 'deviceMemory', { get: () => $mem, configurable: true }); } catch (e) {}
              try { Object.defineProperty(Navigator.prototype, 'maxTouchPoints', { get: () => $touchPoints, configurable: true }); } catch (e) {}
              try { Object.defineProperty(Navigator.prototype, 'language', { get: () => $langJs, configurable: true }); } catch (e) {}
              try { Object.defineProperty(Navigator.prototype, 'languages', { get: () => [$langJs, $langShortJs], configurable: true }); } catch (e) {}
              $chromeOrSafariPatch
              $webRtcIceSanitizer
            })();
        """.trimIndent()
    }

    fun buildViewportZoomJs(desktopMode: Boolean): String {
        val content = if (desktopMode) {
            "width=1280, initial-scale=0.35, minimum-scale=0.1, maximum-scale=6.0, user-scalable=yes"
        } else {
            "width=device-width, initial-scale=1.0, minimum-scale=0.25, maximum-scale=5.0, user-scalable=yes"
        }
        return """
            (function() {
              try {
                var meta = document.querySelector('meta[name="viewport"]');
                if (meta) {
                  meta.setAttribute('content', '$content');
                } else {
                  meta = document.createElement('meta');
                  meta.name = 'viewport';
                  meta.content = '$content';
                  if (document.head) document.head.appendChild(meta);
                }
              } catch (e) {}
            })();
        """.trimIndent()
    }
}
