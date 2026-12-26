package com.example.engine

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.example.model.CookieSiteTarget
import com.example.model.ParsedCookieSet
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.WebExtension
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

object GeckoEngineController {

    private const val EXTENSION_LOCATION = "resource://android/assets/extensions/jz_cookies/"
    private const val EXTENSION_ID = "jz_cookies@jzpro.local"
    private const val NATIVE_APP = "jz_cookies"

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var runtime: GeckoRuntime? = null

    @Volatile
    private var extensionPort: WebExtension.Port? = null

    @Volatile
    private var extensionInstalled = false

    private val cookieCallbacks = ConcurrentHashMap<String, (CookieSnapshot) -> Unit>()
    private val setCookiesCallbacks = ConcurrentHashMap<String, (String) -> Unit>()
    private val clearCookiesCallbacks = ConcurrentHashMap<String, () -> Unit>()
    private val textCallbacks = ConcurrentHashMap<String, (String) -> Unit>()

    @Volatile
    var onBridgeCopyText: ((String) -> Unit)? = null

    fun getOrCreateRuntime(context: Context, darkModeEnabled: Boolean = true): GeckoRuntime {
        val existing = runtime
        if (existing != null) return existing
        synchronized(this) {
            val recheck = runtime
            if (recheck != null) return recheck
            val settings = GeckoRuntimeSettings.Builder()
                .consoleOutput(false)
                .aboutConfigEnabled(false)
                .javaScriptEnabled(true)
                .preferredColorScheme(
                    if (darkModeEnabled) {
                        GeckoRuntimeSettings.COLOR_SCHEME_DARK
                    } else {
                        GeckoRuntimeSettings.COLOR_SCHEME_LIGHT
                    }
                )
                .build()
            val created = GeckoRuntime.create(context.applicationContext, settings)
            runtime = created
            installBridgeExtension(created)
            return created
        }
    }

    fun applyThemeMode(darkModeEnabled: Boolean) {
        runCatching {
            runtime?.settings?.preferredColorScheme = if (darkModeEnabled) {
                GeckoRuntimeSettings.COLOR_SCHEME_DARK
            } else {
                GeckoRuntimeSettings.COLOR_SCHEME_LIGHT
            }
        }
    }

    private fun installBridgeExtension(geckoRuntime: GeckoRuntime) {
        if (extensionInstalled) return
        extensionInstalled = true
        val portDelegate = object : WebExtension.PortDelegate {
            override fun onPortMessage(message: Any, port: WebExtension.Port) {
                val json = when (message) {
                    is JSONObject -> message
                    is String -> runCatching { JSONObject(message) }.getOrNull()
                    else -> null
                } ?: return
                handlePortMessage(json)
            }

            override fun onDisconnect(port: WebExtension.Port) {
                if (extensionPort === port) {
                    extensionPort = null
                }
            }
        }
        val messageDelegate = object : WebExtension.MessageDelegate {
            override fun onConnect(port: WebExtension.Port) {
                extensionPort = port
                port.setDelegate(portDelegate)
            }
        }
        geckoRuntime.webExtensionController
            .ensureBuiltIn(EXTENSION_LOCATION, EXTENSION_ID)
            .accept(
                { ext ->
                    ext?.setMessageDelegate(messageDelegate, NATIVE_APP)
                },
                {
                    extensionInstalled = false
                }
            )
    }

    private fun handlePortMessage(json: JSONObject) {
        val type = json.optString("type")
        val reqId = json.optString("reqId")
        mainHandler.post {
            when (type) {
                "cookies_result" -> {
                    val cb = cookieCallbacks.remove(reqId) ?: return@post
                    cb(
                        CookieSnapshot(
                            rawCookieHeader = json.optString("header"),
                            cookieCount = json.optInt("count", 0),
                            hasSessionId = json.optBoolean("hasSessionId", false),
                            dsUserId = json.optString("dsUserId"),
                            platformHint = json.optString("hint")
                        )
                    )
                }
                "set_cookies_done" -> {
                    val cb = setCookiesCallbacks.remove(reqId) ?: return@post
                    cb(json.optString("targetUrl", "https://www.instagram.com/"))
                }
                "clear_cookies_done" -> {
                    val cb = clearCookiesCallbacks.remove(reqId) ?: return@post
                    cb()
                }
                "extract_2fa_result", "extract_fb_uid_result" -> {
                    val cb = textCallbacks.remove(reqId) ?: return@post
                    cb(json.optString("value"))
                }
                "copy_text" -> {
                    val value = json.optString("value")
                    if (value.isNotBlank()) {
                        onBridgeCopyText?.invoke(value)
                    }
                }
            }
        }
    }

    private fun postToPort(payload: JSONObject): Boolean {
        val port = extensionPort ?: return false
        return runCatching {
            port.postMessage(payload)
            true
        }.getOrDefault(false)
    }

    fun readActiveCookies(currentUrl: String?, onResult: (CookieSnapshot) -> Unit) {
        val reqId = UUID.randomUUID().toString()
        cookieCallbacks[reqId] = onResult
        val sent = postToPort(
            JSONObject()
                .put("type", "get_cookies")
                .put("reqId", reqId)
                .put("url", currentUrl.orEmpty())
        )
        if (!sent) {
            cookieCallbacks.remove(reqId)
            onResult(CookieSnapshot("", 0, false, "", ""))
            return
        }
        mainHandler.postDelayed({
            cookieCallbacks.remove(reqId)?.invoke(CookieSnapshot("", 0, false, "", ""))
        }, 2_500L)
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
            CookieSiteTarget.CURRENT_SITE, CookieSiteTarget.AUTO -> when {
                parsed.customDomain.isNotBlank() -> "https://${parsed.customDomain.trimStart('.')}/"
                currentUrl.startsWith("http", ignoreCase = true) &&
                    !currentUrl.startsWith("https://jzpro.local", ignoreCase = true) -> currentUrl
                else -> "https://www.instagram.com/"
            }
        }

        val entriesArr = JSONArray()
        parsed.entries.forEach { entry ->
            val obj = JSONObject()
                .put("name", entry.name)
                .put("value", entry.value.replace(";", "").trim())
                .put("path", entry.path.ifBlank { "/" })
                .put("url", landingUrl)
            when {
                entry.domain.isNotBlank() && effectiveTarget == CookieSiteTarget.CURRENT_SITE -> {
                    obj.put("domain", entry.domain.trim())
                }
                effectiveTarget == CookieSiteTarget.FACEBOOK -> {
                    obj.put("domain", ".facebook.com")
                    obj.put("url", "https://m.facebook.com/")
                }
                effectiveTarget == CookieSiteTarget.INSTAGRAM -> {
                    obj.put("domain", ".instagram.com")
                    obj.put("url", "https://www.instagram.com/")
                }
            }
            entriesArr.put(obj)
        }

        val reqId = UUID.randomUUID().toString()
        setCookiesCallbacks[reqId] = onDone
        val sent = postToPort(
            JSONObject()
                .put("type", "set_cookies")
                .put("reqId", reqId)
                .put("targetUrl", landingUrl)
                .put("entries", entriesArr)
        )
        if (!sent) {
            setCookiesCallbacks.remove(reqId)
            onDone(landingUrl)
            return landingUrl
        }
        mainHandler.postDelayed({
            setCookiesCallbacks.remove(reqId)?.invoke(landingUrl)
        }, 3_000L)
        return landingUrl
    }

    fun clearAllCookies(onDone: () -> Unit) {
        val reqId = UUID.randomUUID().toString()
        clearCookiesCallbacks[reqId] = onDone
        val sent = postToPort(
            JSONObject()
                .put("type", "clear_cookies")
                .put("reqId", reqId)
        )
        if (!sent) {
            clearCookiesCallbacks.remove(reqId)
            onDone()
            return
        }
        mainHandler.postDelayed({
            clearCookiesCallbacks.remove(reqId)?.invoke()
        }, 2_500L)
    }

    fun extractTwoFactorKey(onResult: (String) -> Unit) {
        val reqId = UUID.randomUUID().toString()
        textCallbacks[reqId] = onResult
        val sent = postToPort(
            JSONObject()
                .put("type", "extract_2fa")
                .put("reqId", reqId)
        )
        if (!sent) {
            textCallbacks.remove(reqId)
            onResult("")
            return
        }
        mainHandler.postDelayed({
            textCallbacks.remove(reqId)?.invoke("")
        }, 2_000L)
    }

    fun extractFacebookUidFromDom(onResult: (String) -> Unit) {
        val reqId = UUID.randomUUID().toString()
        textCallbacks[reqId] = onResult
        val sent = postToPort(
            JSONObject()
                .put("type", "extract_fb_uid")
                .put("reqId", reqId)
        )
        if (!sent) {
            textCallbacks.remove(reqId)
            onResult("")
            return
        }
        mainHandler.postDelayed({
            textCallbacks.remove(reqId)?.invoke("")
        }, 2_000L)
    }

    fun syncViewportForUrl(
        url: String?,
        desktopMode: Boolean,
        desktopZoomPercent: Int
    ) {
        val useMobileResponsive = !desktopMode || WebViewPrivacyController.isAccountsCenterUrl(url)
        val clampedZoom = desktopZoomPercent.coerceIn(
            WebViewPrivacyController.MIN_ZOOM_PERCENT,
            WebViewPrivacyController.MAX_ZOOM_PERCENT
        )
        val scaleStr = String.format(java.util.Locale.US, "%.2f", clampedZoom / 100.0)
        val content = when {
            useMobileResponsive ->
                "width=device-width, initial-scale=1.0, minimum-scale=1.0, maximum-scale=1.0, user-scalable=no"
            clampedZoom == 100 ->
                "width=1024, initial-scale=1.0, minimum-scale=0.30, maximum-scale=3.0, user-scalable=yes"
            else ->
                "width=720, initial-scale=$scaleStr, minimum-scale=$scaleStr, maximum-scale=$scaleStr, user-scalable=no"
        }
        postToPort(
            JSONObject()
                .put("type", "apply_viewport")
                .put("content", content)
        )
    }
}
