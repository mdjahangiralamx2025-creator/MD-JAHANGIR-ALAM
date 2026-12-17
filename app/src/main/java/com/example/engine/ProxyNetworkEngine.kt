package com.example.engine

import android.os.Handler
import android.os.Looper
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import com.example.model.ProxyItem
import com.example.model.ProxyScheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

data class ProxyApplyResult(
    val success: Boolean,
    val message: String
)

data class ProxyCheckResult(
    val success: Boolean,
    val ipAddress: String = "",
    val latencyMs: Long = 0L,
    val error: String = ""
)

object ProxyNetworkEngine {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val mainExecutor = Executor { runnable ->
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runnable.run()
        } else {
            mainHandler.post(runnable)
        }
    }

    // Remembers whether a proxy expects TLS-to-proxy (true) or plain HTTP CONNECT (false)
    private val tlsUpstreamCache = ConcurrentHashMap<String, Boolean>()

    private val ipEndpoints = listOf(
        "https://api.ipify.org",
        "https://icanhazip.com",
        "https://checkip.amazonaws.com",
        "https://ifconfig.me/ip"
    )

    suspend fun applyWebViewProxy(proxy: ProxyItem?, enabled: Boolean): ProxyApplyResult {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            return ProxyApplyResult(
                success = false,
                message = "WebView Proxy Override is not supported on this device's System WebView."
            )
        }

        val localPort = if (enabled && proxy != null) {
            val useTls = tlsUpstreamCache[cacheKey(proxy)] ?: false
            withContext(Dispatchers.IO) {
                LocalProxyRelay.startOrUpdate(proxy, useTls)
            }
        } else {
            LocalProxyRelay.stop()
            0
        }

        return suspendCancellableCoroutine { cont ->
            mainHandler.post {
                try {
                    val controller = ProxyController.getInstance()
                    if (!enabled || proxy == null) {
                        controller.clearProxyOverride(mainExecutor) {
                            if (cont.isActive) {
                                cont.resume(ProxyApplyResult(true, "Direct / VPN connection active"))
                            }
                        }
                    } else {
                        val localProxyUrl = "http://127.0.0.1:$localPort"
                        val config = ProxyConfig.Builder()
                            .addProxyRule(localProxyUrl)
                            .addBypassRule("127.0.0.1")
                            .addBypassRule("localhost")
                            .build()

                        controller.setProxyOverride(config, mainExecutor) {
                            if (cont.isActive) {
                                cont.resume(ProxyApplyResult(true, "Proxy ON: ${proxy.host}:${proxy.port}"))
                            }
                        }
                    }
                } catch (e: Exception) {
                    if (cont.isActive) {
                        cont.resume(ProxyApplyResult(false, e.message ?: "Failed to apply proxy"))
                    }
                }
            }
        }
    }

    suspend fun checkExitIp(proxy: ProxyItem?): ProxyCheckResult = withContext(Dispatchers.IO) {
        if (proxy == null) {
            return@withContext executeIpCheck(proxySpec = null)
        }
        if (proxy.host.isBlank() || proxy.port !in 1..65535) {
            return@withContext ProxyCheckResult(
                success = false,
                error = "Wrong or incorrect proxy host/port"
            )
        }

        if (proxy.scheme == ProxyScheme.HTTPS) {
            val tlsResult = executeIpCheck(RelayUpstreamSpec(proxy, useTlsUpstream = true))
            if (tlsResult.success) {
                tlsUpstreamCache[cacheKey(proxy)] = true
                return@withContext tlsResult
            }
            val plainConnectResult = executeIpCheck(RelayUpstreamSpec(proxy, useTlsUpstream = false))
            if (plainConnectResult.success) {
                tlsUpstreamCache[cacheKey(proxy)] = false
                return@withContext plainConnectResult
            }
            return@withContext plainConnectResult
        }

        if (proxy.scheme == ProxyScheme.HTTP) {
            val plainResult = executeIpCheck(RelayUpstreamSpec(proxy, useTlsUpstream = false))
            if (plainResult.success) {
                tlsUpstreamCache[cacheKey(proxy)] = false
                return@withContext plainResult
            }
            // If not an auth (407) or DNS/refused failure, also check if upstream expects TLS-to-proxy
            val errLower = plainResult.error.lowercase()
            if (!errLower.contains("407") && !errLower.contains("refused") && !errLower.contains("not found")) {
                val tlsFallback = executeIpCheck(RelayUpstreamSpec(proxy, useTlsUpstream = true))
                if (tlsFallback.success) {
                    tlsUpstreamCache[cacheKey(proxy)] = true
                    return@withContext tlsFallback
                }
            }
            return@withContext plainResult
        }

        return@withContext executeIpCheck(RelayUpstreamSpec(proxy, useTlsUpstream = false))
    }

    private fun executeIpCheck(proxySpec: RelayUpstreamSpec?): ProxyCheckResult {
        val start = System.currentTimeMillis()
        return try {
            if (proxySpec == null) {
                val client = OkHttpClient.Builder()
                    .connectTimeout(10, TimeUnit.SECONDS)
                    .readTimeout(10, TimeUnit.SECONDS)
                    .writeTimeout(10, TimeUnit.SECONDS)
                    .build()
                runMultiEndpointCheck(client, start, fallbackHost = "")
            } else {
                LocalProxyRelay.withTempRelay(proxySpec) { tempPort ->
                    val client = OkHttpClient.Builder()
                        .proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", tempPort)))
                        .connectTimeout(14, TimeUnit.SECONDS)
                        .readTimeout(14, TimeUnit.SECONDS)
                        .writeTimeout(14, TimeUnit.SECONDS)
                        .build()
                    runMultiEndpointCheck(client, start, fallbackHost = proxySpec.proxy.host)
                }
            }
        } catch (_: UnknownHostException) {
            ProxyCheckResult(
                success = false,
                latencyMs = System.currentTimeMillis() - start,
                error = "Wrong Proxy Host (Server not found)"
            )
        } catch (_: SocketTimeoutException) {
            ProxyCheckResult(
                success = false,
                latencyMs = System.currentTimeMillis() - start,
                error = "Wrong or Dead Proxy (Connection timed out)"
            )
        } catch (e: Exception) {
            val msg = e.localizedMessage.orEmpty()
            val cleanErr = when {
                msg.contains("407") || msg.contains("auth", ignoreCase = true) ->
                    "Wrong Proxy Username or Password (407)"
                msg.contains("ECONNREFUSED") || msg.contains("refused", ignoreCase = true) ->
                    "Wrong Proxy Port or Server Refused"
                else -> "Incorrect or Dead Proxy: ${msg.ifBlank { "Connection failed" }}"
            }
            ProxyCheckResult(
                success = false,
                latencyMs = System.currentTimeMillis() - start,
                error = cleanErr
            )
        }
    }

    private fun runMultiEndpointCheck(
        client: OkHttpClient,
        startMs: Long,
        fallbackHost: String
    ): ProxyCheckResult {
        var lastError = "Connection failed"
        for (endpoint in ipEndpoints) {
            try {
                val req = Request.Builder()
                    .url(endpoint)
                    .header("User-Agent", "Mozilla/5.0")
                    .build()
                client.newCall(req).execute().use { resp ->
                    val elapsed = System.currentTimeMillis() - startMs
                    val body = resp.body?.string()?.trim().orEmpty()
                    if (resp.code == 407) {
                        return ProxyCheckResult(
                            success = false,
                            latencyMs = elapsed,
                            error = "Wrong Proxy Username or Password (407)"
                        )
                    }
                    if (resp.isSuccessful && body.isNotBlank() && body.length <= 64 && !body.contains("<")) {
                        return ProxyCheckResult(
                            success = true,
                            ipAddress = body,
                            latencyMs = elapsed
                        )
                    }
                    lastError = "Proxy HTTP ${resp.code}"
                }
            } catch (e: Exception) {
                val msg = e.localizedMessage.orEmpty()
                if (msg.contains("407")) {
                    return ProxyCheckResult(
                        success = false,
                        latencyMs = System.currentTimeMillis() - startMs,
                        error = "Wrong Proxy Username or Password (407)"
                    )
                }
                if (msg.isNotBlank()) lastError = msg
            }
        }

        // Final fallback: verify Instagram reachability directly if all IP-echo sites were blocked by the proxy
        if (fallbackHost.isNotBlank()) {
            runCatching {
                val igReq = Request.Builder()
                    .url("https://www.instagram.com/robots.txt")
                    .header("User-Agent", "Mozilla/5.0")
                    .build()
                client.newCall(igReq).execute().use { resp ->
                    if (resp.code in 200..399) {
                        return ProxyCheckResult(
                            success = true,
                            ipAddress = fallbackHost,
                            latencyMs = System.currentTimeMillis() - startMs
                        )
                    }
                }
            }
        }

        return ProxyCheckResult(
            success = false,
            latencyMs = System.currentTimeMillis() - startMs,
            error = if (lastError.contains("refused", true)) {
                "Wrong Proxy Port or Server Refused"
            } else {
                "Incorrect or Dead Proxy ($lastError)"
            }
        )
    }

    private fun cacheKey(proxy: ProxyItem): String = "${proxy.host.lowercase()}:${proxy.port}"
}
