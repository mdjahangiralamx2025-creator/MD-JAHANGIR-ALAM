package com.example.engine

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.WebExtension
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Official Mozilla WebExtension messaging bridge for reading (including HttpOnly)
 * and importing cookies directly inside the real Firefox GeckoView 150 cookie jar.
 */
object GeckoCookieBridge {
    private const val EXTENSION_URI = "resource://android/assets/extensions/jz_cookies/"
    private const val EXTENSION_ID = "jz-cookies@jzpro.local"
    private const val NATIVE_APP_NAME = "jz_cookies"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val reqSeq = AtomicInteger(1)
    private val pending = ConcurrentHashMap<Int, (JSONObject?) -> Unit>()
    private val readyWaiters = mutableListOf<(WebExtension.Port?) -> Unit>()

    @Volatile
    private var installed = false
    @Volatile
    private var installing = false
    @Volatile
    private var activePort: WebExtension.Port? = null

    private val portDelegate = object : WebExtension.PortDelegate {
        override fun onPortMessage(message: Any, port: WebExtension.Port) {
            val json = when (message) {
                is JSONObject -> message
                is String -> runCatching { JSONObject(message) }.getOrNull()
                else -> null
            } ?: return
            val id = json.optInt("id", -1)
            val cb = pending.remove(id)
            if (cb != null) {
                mainHandler.post { cb(json) }
            }
        }

        override fun onDisconnect(port: WebExtension.Port) {
            if (activePort === port) {
                activePort = null
            }
        }
    }

    private val messageDelegate = object : WebExtension.MessageDelegate {
        override fun onConnect(port: WebExtension.Port) {
            activePort = port
            port.setDelegate(portDelegate)
            val waiters = synchronized(readyWaiters) {
                readyWaiters.toList().also { readyWaiters.clear() }
            }
            waiters.forEach { w -> mainHandler.post { w(port) } }
        }
    }

    fun ensureInstalled(runtime: GeckoRuntime) {
        if (installed || installing) return
        installing = true
        runCatching {
            runtime.webExtensionController
                .ensureBuiltIn(EXTENSION_URI, EXTENSION_ID)
                .accept(
                    { ext ->
                        installing = false
                        if (ext != null) {
                            installed = true
                            ext.setMessageDelegate(messageDelegate, NATIVE_APP_NAME)
                        }
                    },
                    {
                        installing = false
                    }
                )
        }.onFailure {
            installing = false
        }
    }

    private fun withPort(
        context: Context,
        darkModeEnabled: Boolean,
        timeoutMs: Long = 2600L,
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
        onResponse: (JSONObject?) -> Unit
    ) {
        withPort(context, darkModeEnabled) { port ->
            if (port == null) {
                mainHandler.post { onResponse(null) }
                return@withPort
            }
            val id = reqSeq.getAndIncrement()
            payload.put("id", id)
            pending[id] = onResponse
            runCatching {
                port.postMessage(payload)
            }.onFailure {
                pending.remove(id)
                mainHandler.post { onResponse(null) }
            }
            mainHandler.postDelayed({
                val cb = pending.remove(id)
                if (cb != null) {
                    cb(null)
                }
            }, 3000L)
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
            var csrf = ""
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
                        "csrftoken" -> csrf = value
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
            onResult(found)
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
