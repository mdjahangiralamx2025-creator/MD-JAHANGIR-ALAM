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
import androidx.webkit.ScriptHandler
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.example.model.DeviceProfile
import com.example.model.VirtualIdentity
import org.json.JSONObject
import java.util.WeakHashMap

data class CookieSnapshot(
    val rawCookieHeader: String,
    val cookieCount: Int,
    val hasSessionId: Boolean,
    val dsUserId: String
)

object WebViewPrivacyController {

    private val mainHandler = Handler(Looper.getMainLooper())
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
            .replace(Regex("Edg/\\d+\\.\\d+\\.\\d+\\.\\d+"), "Edg/$majorVer.0.0.0")
            .replace(Regex("EdgA/\\d+\\.\\d+\\.\\d+\\.\\d+"), "EdgA/$majorVer.0.0.0")
    }

    @Suppress("DEPRECATION", "RequiresFeature")
    fun configureWebViewSettings(
        webView: WebView,
        profile: DeviceProfile,
        desktopMode: Boolean,
        softwareRenderMode: Boolean
    ) {
        if (webView.layoutParams == null) {
            webView.layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        webView.setBackgroundColor(Color.rgb(11, 15, 23))
        webView.overScrollMode = View.OVER_SCROLL_NEVER
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            webView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            runCatching {
                webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
            }
        }
        val targetLayer = if (softwareRenderMode) View.LAYER_TYPE_SOFTWARE else View.LAYER_TYPE_NONE
        if (webView.layerType != targetLayer) {
            webView.setLayerType(targetLayer, null)
        }

        val (fullVer, majorVer) = resolveChromiumVersions(webView.context)
        val rawUa = if (desktopMode) profile.desktopUserAgent else profile.mobileUserAgent
        val syncedUa = alignUaWithSystemChromium(rawUa, fullVer, majorVer)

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
        settings.userAgentString = syncedUa

        // Strip X-Requested-With: <packageName> header so Meta/Instagram does not see an embedded Android app package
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
        blockWebRtc: Boolean,
        extraDocumentStartJs: String = ""
    ) {
        runCatching { scriptHandlers.remove(webView)?.remove() }
        val (_, majorVer) = resolveChromiumVersions(webView.context)
        val shieldScript = if (shieldEnabled) {
            buildAntiCorrelationJs(
                profile = profile,
                identity = identity,
                desktopMode = desktopMode,
                shieldEnabled = true,
                blockWebRtc = blockWebRtc,
                chromiumMajor = majorVer
            )
        } else ""
        val combined = buildString {
            if (shieldScript.isNotBlank()) append(shieldScript).append('\n')
            if (extraDocumentStartJs.isNotBlank()) append(extraDocumentStartJs)
        }
        val hash = combined.hashCode()
        if (scriptHashes[webView] == hash && scriptHandlers.containsKey(webView)) {
            return
        }
        runCatching { scriptHandlers.remove(webView)?.remove() }
        if (combined.isBlank()) {
            scriptHashes.remove(webView)
            return
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            runCatching {
                scriptHandlers[webView] =
                    WebViewCompat.addDocumentStartJavaScript(webView, combined, setOf("*"))
                scriptHashes[webView] = hash
            }
        }
    }

    fun clearAllSessionData(context: Context, webView: WebView?, onDone: () -> Unit) {
        val appCtx = context.applicationContext
        mainHandler.post {
            runCatching {
                webView?.apply {
                    stopLoading()
                    evaluateJavascript(
                        """
                        (function(){
                          try{localStorage.clear();sessionStorage.clear();}catch(e){}
                          try{if(indexedDB&&indexedDB.databases){indexedDB.databases().then(function(dbs){dbs.forEach(function(d){try{indexedDB.deleteDatabase(d.name);}catch(e){}});});}}catch(e){}
                          try{if(navigator.serviceWorker){navigator.serviceWorker.getRegistrations().then(function(rs){rs.forEach(function(r){r.unregister();});});}}catch(e){}
                          try{if(window.caches){caches.keys().then(function(ks){ks.forEach(function(k){caches.delete(k);});});}}catch(e){}
                        })();
                        """.trimIndent(),
                        null
                    )
                    clearCache(true)
                    clearFormData()
                    clearHistory()
                }
            }
            runCatching {
                WebStorage.getInstance().deleteAllData()
            }
            Thread {
                runCatching {
                    val db = WebViewDatabase.getInstance(appCtx)
                    db.clearHttpAuthUsernamePassword()
                    @Suppress("DEPRECATION")
                    db.clearFormData()
                }
            }.start()
            val cookieManager = CookieManager.getInstance()
            cookieManager.removeSessionCookies(null)
            cookieManager.removeAllCookies {
                cookieManager.flush()
                mainHandler.postDelayed({ onDone() }, 15L)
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
        blockWebRtc: Boolean,
        chromiumMajor: String = "131"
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

        val isFirefox = profile.name.contains("Firefox", ignoreCase = true)
        val chMajorJs = JSONObject.quote(chromiumMajor)
        val chModelJs = JSONObject.quote(profile.osBadge.substringAfter("•").trim())
        val chromeOrSafariPatch = if (isIosSafari || isDesktopMac || isFirefox) {
            "try { if ('userAgentData' in navigator) Object.defineProperty(Navigator.prototype, 'userAgentData', { get: () => undefined, configurable: true }); } catch (e) {}"
        } else {
            val chPlatform = JSONObject.quote(if (desktopMode) "Windows" else "Android")
            val chMobile = if (desktopMode) "false" else "true"
            val brandName = when {
                profile.name.contains("Opera", ignoreCase = true) -> "Opera"
                profile.name.contains("Edge", ignoreCase = true) -> "Microsoft Edge"
                profile.name.contains("Brave", ignoreCase = true) -> "Brave"
                profile.name.contains("Vivaldi", ignoreCase = true) -> "Vivaldi"
                profile.name.contains("Samsung", ignoreCase = true) -> "Samsung Internet"
                else -> "Google Chrome"
            }
            val brandJs = JSONObject.quote(brandName)
            """
            try {
              if (!window.chrome) window.chrome = { app: { isInstalled: false }, runtime: {} };
              if (navigator.userAgentData) {
                const origUad = navigator.userAgentData;
                const cleanBrands = [{ brand: 'Chromium', version: $chMajorJs }, { brand: $brandJs, version: $chMajorJs }, { brand: 'Not_A Brand', version: '24' }];
                Object.defineProperty(navigator, 'userAgentData', {
                  get: () => ({
                    brands: cleanBrands,
                    mobile: $chMobile,
                    platform: $chPlatform,
                    getHighEntropyValues: (hints) => origUad.getHighEntropyValues ? origUad.getHighEntropyValues(hints).then(v => Object.assign({}, v, { brands: cleanBrands, fullVersionList: cleanBrands, platform: $chPlatform, mobile: $chMobile, model: $chModelJs })) : Promise.resolve({ brands: cleanBrands, platform: $chPlatform, mobile: $chMobile, model: $chModelJs }),
                    toJSON: () => ({ brands: cleanBrands, mobile: $chMobile, platform: $chPlatform })
                  }),
                  configurable: true
                });
              }
            } catch (e) {}
            """.trimIndent()
        }

        val desktopTouchMask = if (desktopMode) {
            """
            try {
              if ('ontouchstart' in window) { delete window.ontouchstart; }
              Object.defineProperty(window, 'ontouchstart', { get: () => undefined, configurable: true });
            } catch (e) {}
            """.trimIndent()
        } else ""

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
              try {
                const isDesk = ${if (desktopMode) "true" else "false"};
                const realW = (window.innerWidth && window.innerWidth > 200) ? Math.round(window.innerWidth) : $scrW;
                const targetW = isDesk ? $scrW : realW;
                const targetH = isDesk ? $scrH : Math.max($scrH, window.innerHeight || $scrH);
                Object.defineProperty(Screen.prototype, 'width', { get: () => targetW, configurable: true });
                Object.defineProperty(Screen.prototype, 'height', { get: () => targetH, configurable: true });
                Object.defineProperty(Screen.prototype, 'availWidth', { get: () => targetW, configurable: true });
                Object.defineProperty(Screen.prototype, 'availHeight', { get: () => targetH, configurable: true });
                Object.defineProperty(Screen.prototype, 'colorDepth', { get: () => 24, configurable: true });
                Object.defineProperty(Screen.prototype, 'pixelDepth', { get: () => 24, configurable: true });
                if (!isDesk) {
                  Object.defineProperty(window, 'outerWidth', { get: () => targetW, configurable: true });
                  Object.defineProperty(window, 'outerHeight', { get: () => targetH, configurable: true });
                }
              } catch (e) {}
              try {
                window.__jzCanvasSeed = $canvasSeed;
                if (!window.__jzCanvasPatched) {
                  window.__jzCanvasPatched = true;
                  const origToDataUrl = HTMLCanvasElement.prototype.toDataURL;
                  HTMLCanvasElement.prototype.toDataURL = function() {
                    try {
                      if (this.width > 16 && this.height > 16 && this.width <= 512 && this.height <= 512) {
                        const ctx = this.getContext('2d');
                        if (ctx) {
                          const s = Number(window.__jzCanvasSeed || 0);
                          const shiftR = (s % 3) - 1;
                          const shiftG = ((s >> 2) % 3) - 1;
                          const shiftB = ((s >> 4) % 3) - 1;
                          const img = ctx.getImageData(0, 0, 2, 2);
                          img.data[0] = (img.data[0] + shiftR + 256) % 256;
                          img.data[1] = (img.data[1] + shiftG + 256) % 256;
                          img.data[2] = (img.data[2] + shiftB + 256) % 256;
                          ctx.putImageData(img, 0, 0);
                        }
                      }
                    } catch (e) {}
                    return origToDataUrl.apply(this, arguments);
                  };
                }
              } catch (e) {}
              try {
                const patchGl = function(proto) {
                  if (!proto || !proto.getParameter) return;
                  const orig = proto.getParameter;
                  proto.getParameter = function(param) {
                    if (param === 37445) return $glVendorJs;
                    if (param === 37446) return $glRendererJs;
                    return orig.apply(this, arguments);
                  };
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
                window.__jzCanvasSeed = ${identity.canvasNoiseSeed};
                window.__jzVirtualMac = $macJs;
                window.__jzDeviceSerial = $serialJs;
              } catch (e) {}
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
