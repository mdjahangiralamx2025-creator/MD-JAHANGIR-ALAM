package com.example.engine

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.WebExtension
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Official Mozilla WebExtension messaging bridge for reading (including HttpOnly & partitioned
 * Firefox dFPI cookies), importing cookies, extracting FB UID, and extracting/copying 2FA keys
 * directly inside the real Firefox GeckoView 150 runtime.
 */
object GeckoCookieBridge {
    private const val TAG = "GeckoCookieBridge"
    private const val EXTENSION_URI = "resource://android/assets/extensions/jz_cookies/"
    private const val EXTENSION_ID = "jz-cookies@jzpro.local"
    private const val NATIVE_APP_NAME = "jz_cookies"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val reqSeq = AtomicInteger(1)
    private val pending = ConcurrentHashMap<Int, (JSONObject?) -> Unit>()
    private val readyWaiters = mutableListOf<(WebExtension.Port?) -> Unit>()

    @Volatile
    private var installedExt: WebExtension? = null
    @Volatile
    private var installing = false
    @Volatile
    private var activePort: WebExtension.Port? = null
    @Volatile
    private var onBridgeCopyListener: ((String) -> Unit)? = null

    fun setCopyBridgeListener(listener: ((String) -> Unit)?) {
        onBridgeCopyListener = listener
    }

    private fun handleIncomingPayload(message: Any?) {
        val json = when (message) {
            is JSONObject -> message
            is String -> runCatching { JSONObject(message) }.getOrNull()
            else -> null
        } ?: return

        if (json.optString("type") == "jz_copied_2fa") {
            val copied = json.optString("text").trim()
            if (copied.isNotEmpty()) {
                mainHandler.post { onBridgeCopyListener?.invoke(copied) }
            }
            return
        }

        val id = json.optInt("id", -1)
        if (id > 0) {
            val cb = pending.remove(id)
            if (cb != null) {
                mainHandler.post { cb(json) }
            }
        }
    }

    private val portDelegate = object : WebExtension.PortDelegate {
        override fun onPortMessage(message: Any, port: WebExtension.Port) {
            handleIncomingPayload(message)
        }

        override fun onDisconnect(port: WebExtension.Port) {
            Log.w(TAG, "WebExtension port disconnected")
            if (activePort === port) {
                activePort = null
            }
        }
    }

    private val messageDelegate = object : WebExtension.MessageDelegate {
        override fun onMessage(
            nativeApp: String,
            message: Any,
            sender: WebExtension.MessageSender
        ): GeckoResult<Any>? {
            handleIncomingPayload(message)
            return GeckoResult.fromValue(JSONObject().put("ok", true))
        }

        override fun onConnect(port: WebExtension.Port) {
            Log.i(TAG, "WebExtension port connected: $NATIVE_APP_NAME")
            activePort = port
            port.setDelegate(portDelegate)
            val waiters = synchronized(readyWaiters) {
                readyWaiters.toList().also { readyWaiters.clear() }
            }
            waiters.forEach { w -> mainHandler.post { w(port) } }
        }
    }

    fun attachToSession(session: GeckoSession?) {
        val ext = installedExt ?: return
        if (session == null || !session.isOpen) return
        runCatching {
            session.webExtensionController.setMessageDelegate(ext, messageDelegate, NATIVE_APP_NAME)
        }.onFailure {
            Log.w(TAG, "attachToSession setMessageDelegate failed: ${it.message}")
        }
    }

    fun ensureInstalled(runtime: GeckoRuntime) {
        val existing = installedExt
        if (existing != null) {
            runCatching {
                existing.setMessageDelegate(messageDelegate, NATIVE_APP_NAME)
            }
            return
        }
        if (installing) return
        installing = true
        runCatching {
            runtime.webExtensionController
                .ensureBuiltIn(EXTENSION_URI, EXTENSION_ID)
                .accept(
                    { ext ->
                        installing = false
                        if (ext != null) {
                            installedExt = ext
                            ext.setMessageDelegate(messageDelegate, NATIVE_APP_NAME)
                            Log.i(TAG, "Built-in extension installed: $EXTENSION_ID")
                        } else {
                            Log.e(TAG, "ensureBuiltIn returned null for $EXTENSION_ID")
                        }
                    },
                    { err ->
                        installing = false
                        Log.e(TAG, "ensureBuiltIn failed: ${err?.message}", err)
                    }
                )
        }.onFailure { err ->
            installing = false
            Log.e(TAG, "ensureBuiltIn threw: ${err.message}", err)
        }
    }

    private fun withPort(
        context: Context,
        darkModeEnabled: Boolean,
        timeoutMs: Long = 4500L,
        onReady: (WebExtension.Port?) -> Unit
    ) {
        val current = activePort
        if (current != null) {
            onReady(current)
            return
        }
        val runtime = runCatching {
            GeckoEngineController.getOrCreateRuntime(context, darkModeEnabled)
        }.getOrNull()
        if (runtime == null) {
            onReady(null)
            return
        }
        ensureInstalled(runtime)
        var finished = false
        val waiter: (WebExtension.Port?) -> Unit = { p ->
            if (!finished) {
                finished = true
                onReady(p)
            }
        }
        synchronized(readyWaiters) {
            readyWaiters.add(waiter)
        }
        mainHandler.postDelayed({
            val stillWaiting = synchronized(readyWaiters) { readyWaiters.remove(waiter) }
            if (stillWaiting && !finished) {
                finished = true
                onReady(activePort)
            }
        }, timeoutMs)
    }

    private fun sendCommand(
        context: Context,
        darkModeEnabled: Boolean,
        payload: JSONObject,
        timeoutMs: Long = 4500L,
        onResponse: (JSONObject?) -> Unit
    ) {
        withPort(context, darkModeEnabled, timeoutMs) { port ->
            if (port == null) {
                Log.w(TAG, "sendCommand aborted: activePort is null for action=${payload.optString("action")}")
                mainHandler.post { onResponse(null) }
                return@withPort
            }
            val id = reqSeq.getAndIncrement()
            payload.put("id", id)
            pending[id] = onResponse
            runCatching {
                port.postMessage(payload)
            }.onFailure { err ->
                Log.e(TAG, "port.postMessage failed: ${err.message}", err)
                pending.remove(id)
                if (activePort === port) activePort = null
                mainHandler.post { onResponse(null) }
            }
            mainHandler.postDelayed({
                val cb = pending.remove(id)
                if (cb != null) {
                    Log.w(TAG, "sendCommand timed out for action=${payload.optString("action")}")
                    cb(null)
                }
            }, 4500L)
        }
    }

    fun readActiveCookies(
        context: Context,
        darkModeEnabled: Boolean,
        currentUrl: String,
        onResult: (CookieSnapshot) -> Unit
    ) {
        val lower = currentUrl.lowercase()
        val isFacebook = lower.contains("facebook.com") || lower.contains("fb.com")
        val isInstagram = lower.contains("instagram.com")

        val urls = JSONArray()
        val domains = JSONArray()
        when {
            isFacebook -> {
                urls.put("https://www.facebook.com/")
                urls.put("https://m.facebook.com/")
                urls.put("https://web.facebook.com/")
                urls.put("https://accountscenter.facebook.com/")
                domains.put("facebook.com")
            }
            isInstagram -> {
                urls.put("https://www.instagram.com/")
                urls.put("https://i.instagram.com/")
                urls.put("https://accountscenter.instagram.com/")
                domains.put("instagram.com")
            }
            else -> {
                if (currentUrl.startsWith("http", ignoreCase = true)) {
                    urls.put(currentUrl)
                    val host = runCatching { Uri.parse(currentUrl).host }.getOrNull()
                    if (!host.isNullOrBlank()) {
                        domains.put(host.removePrefix("www."))
                    }
                } else {
                    urls.put("https://www.instagram.com/")
                    domains.put("instagram.com")
                }
            }
        }

        val req = JSONObject()
            .put("action", "getCookies")
            .put("urls", urls)
            .put("domains", domains)

        sendCommand(context, darkModeEnabled, req) { resp ->
            val arr = resp?.optJSONArray("cookies")
            if (arr == null || arr.length() == 0) {
                onResult(
                    CookieSnapshot(
                        platformHint = when {
                            isFacebook -> "Facebook"
                            isInstagram -> "Instagram"
                            else -> "Site"
                        },
                        rawCookieHeader = "",
                        cookieCount = 0,
                        hasSessionId = false,
                        dsUserId = ""
                    )
                )
                return@sendCommand
            }
            val pairs = mutableListOf<String>()
            var sessionId = ""
            var xs = ""
            var uid = ""
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name").trim()
                val value = obj.optString("value")
                if (name.isNotEmpty()) {
                    pairs.add("$name=$value")
                    when (name) {
                        "sessionid" -> sessionId = value
                        "xs" -> xs = value
                        "ds_user_id", "c_user", "i_user" -> if (uid.isBlank() || name == "c_user") uid = value
                    }
                }
            }
            val platform = when {
                isFacebook -> "Facebook"
                isInstagram -> "Instagram"
                else -> runCatching { Uri.parse(currentUrl).host.orEmpty() }.getOrDefault("Site").ifBlank { "Site" }
            }
            onResult(
                CookieSnapshot(
                    platformHint = platform,
                    rawCookieHeader = pairs.joinToString("; "),
                    cookieCount = pairs.size,
                    hasSessionId = if (isFacebook) (uid.isNotBlank() && xs.isNotBlank()) else sessionId.isNotBlank(),
                    dsUserId = uid
                )
            )
        }
    }

    fun extractFacebookUid(
        context: Context,
        darkModeEnabled: Boolean,
        currentUrl: String,
        onResult: (String) -> Unit
    ) {
        val req = JSONObject()
            .put("action", "getCookies")
            .put(
                "urls",
                JSONArray().apply {
                    put("https://www.facebook.com/")
                    put("https://m.facebook.com/")
                    put("https://web.facebook.com/")
                    put("https://accountscenter.facebook.com/")
                    if (currentUrl.contains("facebook.com", ignoreCase = true) ||
                        currentUrl.contains("fb.com", ignoreCase = true)
                    ) {
                        put(currentUrl)
                    }
                }
            )
            .put("domains", JSONArray().put("facebook.com"))

        sendCommand(context, darkModeEnabled, req) { resp ->
            val arr = resp?.optJSONArray("cookies")
            var found = ""
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name")
                    val value = obj.optString("value").trim()
                    if (name == "c_user" && value.isNotBlank()) {
                        found = value
                        break
                    }
                    if (name == "i_user" && value.isNotBlank() && found.isBlank()) {
                        found = value
                    }
                }
            }
            if (found.isNotBlank()) {
                onResult(found)
            } else {
                // Fallback to page JS / HTML extraction
                sendCommand(
                    context,
                    darkModeEnabled,
                    JSONObject().put("action", "extractFbUid")
                ) { pageResp ->
                    onResult(pageResp?.optString("uid").orEmpty().trim())
                }
            }
        }
    }

    fun extractTwoFactorKey(
        context: Context,
        darkModeEnabled: Boolean,
        onResult: (String) -> Unit
    ) {
        val req = JSONObject().put("action", "extract2FA")
        sendCommand(context, darkModeEnabled, req) { resp ->
            onResult(resp?.optString("key").orEmpty().trim())
        }
    }

    fun importCookies(
        context: Context,
        darkModeEnabled: Boolean,
        targetUrl: String,
        domain: String,
        cookieMap: Map<String, String>,
        onComplete: (Int) -> Unit
    ) {
        val arr = JSONArray()
        for ((name, value) in cookieMap) {
            if (name.isBlank()) continue
            arr.put(
                JSONObject()
                    .put("name", name.trim())
                    .put("value", value)
                    .put("path", "/")
                    .put("secure", true)
                    .put("httpOnly", name == "sessionid" || name == "xs" || name == "datr" || name == "fr" || name == "sb")
            )
        }
        val req = JSONObject()
            .put("action", "setCookies")
            .put("url", targetUrl)
            .put("domain", domain)
            .put("cookies", arr)

        sendCommand(context, darkModeEnabled, req) { resp ->
            onComplete(resp?.optInt("count", 0) ?: 0)
        }
    }
}
