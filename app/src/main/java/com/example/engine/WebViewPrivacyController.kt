package com.example.engine

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewDatabase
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

enum class AutoFillTarget {
    FULL_NAME,
    USERNAME
}

object WebViewPrivacyController {

    fun configureWebViewSettings(
        webView: WebView,
        profile: DeviceProfile,
        desktopMode: Boolean
    ) {
        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.useWideViewPort = desktopMode || true
        settings.loadWithOverviewMode = desktopMode
        settings.setSupportZoom(true)
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.javaScriptCanOpenWindowsAutomatically = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.userAgentString = if (desktopMode) profile.desktopUserAgent else profile.mobileUserAgent

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)
    }

    fun applySessionProfileIsolation(webView: WebView, sessionNumber: Int) {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            runCatching {
                WebViewCompat.setProfile(webView, "jz_session_$sessionNumber")
            }
        }
    }

    fun clearAllSessionData(context: Context, webView: WebView?, onDone: () -> Unit) {
        val cookieManager = CookieManager.getInstance()
        cookieManager.removeSessionCookies(null)
        cookieManager.removeAllCookies {
            cookieManager.flush()
            WebStorage.getInstance().deleteAllData()
            runCatching {
                WebViewDatabase.getInstance(context).clearHttpAuthUsernamePassword()
            }
            webView?.apply {
                clearCache(true)
                clearFormData()
                clearHistory()
                evaluateJavascript(
                    "try{localStorage.clear();sessionStorage.clear();}catch(e){}",
                    null
                )
            }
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
            val raw = cookieManager.getCookie(url).orEmpty()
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
        val langJs = JSONObject.quote(identity.locale)
        val seed = identity.canvasNoiseSeed
        val hw = if (desktopMode) 8 else profile.hardwareConcurrency
        val mem = if (desktopMode) 8 else profile.deviceMemoryGb

        val webRtcBlock = if (blockWebRtc) {
            """
            try {
              const blockedRtc = function() { throw new Error('WebRTC disabled by JZ Pro privacy shield'); };
              Object.defineProperty(window, 'RTCPeerConnection', { value: blockedRtc, configurable: true });
              Object.defineProperty(window, 'webkitRTCPeerConnection', { value: blockedRtc, configurable: true });
            } catch (e) {}
            """.trimIndent()
        } else ""

        return """
            (function() {
              try {
                Object.defineProperty(navigator, 'webdriver', { get: () => false, configurable: true });
                Object.defineProperty(navigator, 'platform', { get: () => $platformJs, configurable: true });
                Object.defineProperty(navigator, 'hardwareConcurrency', { get: () => $hw, configurable: true });
                Object.defineProperty(navigator, 'deviceMemory', { get: () => $mem, configurable: true });
                Object.defineProperty(navigator, 'language', { get: () => $langJs, configurable: true });
              } catch (e) {}
              try {
                if (!window.__jzCanvasPatched) {
                  window.__jzCanvasPatched = true;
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
                }
              } catch (e) {}
              $webRtcBlock
            })();
        """.trimIndent()
    }

    fun buildAutoFillJs(value: String, target: AutoFillTarget): String {
        val quotedValue = JSONObject.quote(value)
        val selectors = when (target) {
            AutoFillTarget.FULL_NAME -> listOf(
                "input[name='fullName']",
                "input[autocomplete='name']",
                "input[aria-label*='Full Name' i]",
                "input[placeholder*='Full Name' i]"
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
              const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
              setter.call(el, val);
              el.dispatchEvent(new Event('input', { bubbles: true }));
              el.dispatchEvent(new Event('change', { bubbles: true }));
              return 'FILLED';
            })();
        """.trimIndent()
    }
}
