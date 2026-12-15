package com.example.engine

import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewDatabase
import com.example.model.DeviceProfile
import com.example.model.VirtualIdentity
import org.json.JSONObject

data class CookieSnapshot(
    val rawCookieHeader: String,
    val cookieCount: Int,
    val hasSessionId: Boolean,
    val dsUserId: String
)

enum class AutoFillTarget {
    FULL_NAME,
    USERNAME
}

object WebViewPrivacyController {

    private val mainHandler = Handler(Looper.getMainLooper())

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
        webView.setLayerType(
            if (softwareRenderMode) View.LAYER_TYPE_SOFTWARE else View.LAYER_TYPE_HARDWARE,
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
        settings.javaScriptCanOpenWindowsAutomatically = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.allowFileAccess = true
        settings.userAgentString = if (desktopMode) profile.desktopUserAgent else profile.mobileUserAgent

        if (desktopMode) {
            webView.setInitialScale(0)
        }

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)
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
                        "try{localStorage.clear();sessionStorage.clear();}catch(e){}",
                        null
                    )
                }
            }
            runCatching {
                WebStorage.getInstance().deleteAllData()
                WebViewDatabase.getInstance(context).clearHttpAuthUsernamePassword()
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
        val platformJs = JSONObject.quote(if (desktopMode) "Win32" else profile.platform)
        val vendorJs = JSONObject.quote(if (desktopMode) "Google Inc." else profile.vendor)
        val langJs = JSONObject.quote(identity.locale)
        val seed = identity.canvasNoiseSeed
        val hw = if (desktopMode) 8 else profile.hardwareConcurrency
        val mem = if (desktopMode) 8 else profile.deviceMemoryGb

        val webRtcBlock = if (blockWebRtc) {
            """
            try {
              const blockedRtc = function() { throw new Error('WebRTC disabled by JZ Pro Tools'); };
              Object.defineProperty(window, 'RTCPeerConnection', { value: blockedRtc, configurable: true });
              Object.defineProperty(window, 'webkitRTCPeerConnection', { value: blockedRtc, configurable: true });
            } catch (e) {}
            """.trimIndent()
        } else ""

        return """
            (function() {
              if (window.__jzShieldApplied) return;
              window.__jzShieldApplied = true;
              try { Object.defineProperty(navigator, 'webdriver', { get: () => false, configurable: true }); } catch (e) {}
              try { Object.defineProperty(navigator, 'platform', { get: () => $platformJs, configurable: true }); } catch (e) {}
              try { Object.defineProperty(navigator, 'vendor', { get: () => $vendorJs, configurable: true }); } catch (e) {}
              try { Object.defineProperty(navigator, 'hardwareConcurrency', { get: () => $hw, configurable: true }); } catch (e) {}
              try { Object.defineProperty(navigator, 'deviceMemory', { get: () => $mem, configurable: true }); } catch (e) {}
              try { Object.defineProperty(navigator, 'language', { get: () => $langJs, configurable: true }); } catch (e) {}
              try {
                const origToDataURL = HTMLCanvasElement.prototype.toDataURL;
                HTMLCanvasElement.prototype.toDataURL = function() {
                  try {
                    const ctx = this.getContext('2d');
                    if (ctx && this.width > 0 && this.height > 0) {
                      const shift = (($seed % 3) + 1) * 0.001;
                      ctx.fillStyle = 'rgba(1,1,1,' + shift + ')';
                      ctx.fillRect(0, 0, 1, 1);
                    }
                  } catch (err) {}
                  return origToDataURL.apply(this, arguments);
                };
              } catch (e) {}
              $webRtcBlock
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

    fun buildAutoFillJs(value: String, target: AutoFillTarget): String {
        val quotedValue = JSONObject.quote(value)
        val selectors = when (target) {
            AutoFillTarget.FULL_NAME -> listOf(
                "input[name='fullName']",
                "input[name='firstname']",
                "input[autocomplete='name']",
                "input[aria-label*='Full Name' i]",
                "input[placeholder*='Full Name' i]",
                "input[placeholder*='Name' i]"
            )
            AutoFillTarget.USERNAME -> listOf(
                "input[name='username']",
                "input[autocomplete='username']",
                "input[aria-label*='Username' i]",
                "input[placeholder*='Username' i]"
            )
        }
        val selectorArray = selectors.joinToString(",") { JSONObject.quote(it) }

        return """
            (function() {
              const val = $quotedValue;
              const selectors = [$selectorArray];
              let el = null;
              for (const sel of selectors) {
                el = document.querySelector(sel);
                if (el) break;
              }
              if (!el && document.activeElement && document.activeElement.tagName === 'INPUT') {
                el = document.activeElement;
              }
              if (!el) return 'NOT_FOUND';
              el.focus();
              const proto = window.HTMLInputElement.prototype;
              const setter = Object.getOwnPropertyDescriptor(proto, 'value').set;
              setter.call(el, val);
              el.dispatchEvent(new Event('input', { bubbles: true }));
              el.dispatchEvent(new Event('change', { bubbles: true }));
              return 'FILLED';
            })();
        """.trimIndent()
    }
}
