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
import com.example.model.RandomDob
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
        val hw = if (desktopMode) 8 else profile.hardwareConcurrency
        val mem = if (desktopMode) 8 else profile.deviceMemoryGb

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
              try { Object.defineProperty(navigator, 'webdriver', { get: () => false, configurable: true }); } catch (e) {}
              try { Object.defineProperty(navigator, 'platform', { get: () => $platformJs, configurable: true }); } catch (e) {}
              try { Object.defineProperty(navigator, 'vendor', { get: () => $vendorJs, configurable: true }); } catch (e) {}
              try { Object.defineProperty(navigator, 'hardwareConcurrency', { get: () => $hw, configurable: true }); } catch (e) {}
              try { Object.defineProperty(navigator, 'deviceMemory', { get: () => $mem, configurable: true }); } catch (e) {}
              try { Object.defineProperty(navigator, 'language', { get: () => $langJs, configurable: true }); } catch (e) {}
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

    fun buildAutoNameFillJs(fullName: String): String {
        val quotedValue = JSONObject.quote(fullName)
        return """
            (function() {
              const val = $quotedValue;
              const selectors = [
                "input[name='fullName']",
                "input[name='firstname']",
                "input[autocomplete='name']",
                "input[aria-label*='Full Name' i]",
                "input[placeholder*='Full Name' i]",
                "input[placeholder*='Name' i]"
              ];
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

    fun buildAutoDobJs(dob: RandomDob, onlyIfUnset: Boolean = false): String {
        return """
            (function() {
              if ($onlyIfUnset && window.__jzDobFilled) return 'ALREADY';
              const targetMonth = '${dob.month}';
              const targetDay = '${dob.day}';
              const targetYear = '${dob.year}';
              const targetAge = '${dob.age}';
              const selects = Array.from(document.querySelectorAll('select'));
              let filledAny = false;

              function setSelectVal(sel, val) {
                const opts = Array.from(sel.options || []);
                const found = opts.find(o => o.value === val || o.text.trim() === val);
                if (!found) return false;
                const setter = Object.getOwnPropertyDescriptor(window.HTMLSelectElement.prototype, 'value').set;
                setter.call(sel, found.value);
                sel.dispatchEvent(new Event('input', { bubbles: true }));
                sel.dispatchEvent(new Event('change', { bubbles: true }));
                return true;
              }

              for (const sel of selects) {
                const title = ((sel.title || '') + ' ' + (sel.getAttribute('aria-label') || '') + ' ' + (sel.name || '')).toLowerCase();
                const values = Array.from(sel.options || []).map(o => o.value);
                if (title.includes('month') || (values.includes('1') && values.includes('12') && !values.includes('15'))) {
                  if (setSelectVal(sel, targetMonth)) filledAny = true;
                } else if (title.includes('day') || (values.includes('1') && values.includes('28') && !values.includes('1995'))) {
                  if (setSelectVal(sel, targetDay)) filledAny = true;
                } else if (title.includes('year') || values.includes('1995') || values.includes('2000')) {
                  if (setSelectVal(sel, targetYear)) filledAny = true;
                } else if (title.includes('age')) {
                  if (setSelectVal(sel, targetAge)) filledAny = true;
                }
              }

              // Fallback if age input exists
              const ageInput = document.querySelector("input[name*='age' i], input[aria-label*='age' i], input[placeholder*='age' i]");
              if (ageInput) {
                const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
                setter.call(ageInput, targetAge);
                ageInput.dispatchEvent(new Event('input', { bubbles: true }));
                ageInput.dispatchEvent(new Event('change', { bubbles: true }));
                filledAny = true;
              }

              if (filledAny) {
                window.__jzDobFilled = true;
                return 'FILLED';
              }
              return 'NOT_FOUND';
            })();
        """.trimIndent()
    }
}
