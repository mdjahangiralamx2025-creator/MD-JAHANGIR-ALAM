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
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlin.coroutines.resume

data class ProxyApplyResult(
    val success: Boolean,
    val message: String
)

data class ProxyCheckResult(
    val success: Boolean,
    val ipAddress: String = "",
    val latencyMs: Long = 0L,
    val error: String = "",
    val detectedScheme: ProxyScheme? = null,
    val tunnelVerifiedOnly: Boolean = false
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

    @Volatile
    private var isProxyOverrideApplied: Boolean = false

    private val ipEndpoints = listOf(
        "https://api.ipify.org",
        "https://icanhazip.com"
    )

    suspend fun applyWebViewProxy(proxy: ProxyItem?, enabled: Boolean): ProxyApplyResult {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            return ProxyApplyResult(
                success = false,
                message = "WebView Proxy Override is not supported on this device's System WebView."
            )
        }

        if (!enabled || proxy == null) {
            LocalProxyRelay.stop()
            if (!isProxyOverrideApplied) {
                return ProxyApplyResult(true, "Direct / VPN connection active")
            }
            return suspendCancellableCoroutine { cont ->
                mainHandler.post {
                    try {
                        ProxyController.getInstance().clearProxyOverride(mainExecutor) {
                            isProxyOverrideApplied = false
                            if (cont.isActive) {
                                cont.resume(ProxyApplyResult(true, "Direct / VPN connection active"))
                            }
                        }
                    } catch (e: Exception) {
                        isProxyOverrideApplied = false
                        if (cont.isActive) {
                            cont.resume(ProxyApplyResult(false, e.message ?: "Failed to clear proxy"))
                        }
                    }
                }
            }
        }

        val useTls = tlsUpstreamCache[cacheKey(proxy)] ?: false
        val localPort = withContext(Dispatchers.IO) {
            LocalProxyRelay.startOrUpdate(proxy, useTls)
        }

        return suspendCancellableCoroutine { cont ->
            mainHandler.post {
                try {
                    val controller = ProxyController.getInstance()
                    val localProxyUrl = "http://127.0.0.1:$localPort"
                    val config = ProxyConfig.Builder()
                        .addProxyRule(localProxyUrl)
                        .addBypassRule("127.0.0.1")
                        .addBypassRule("localhost")
                        .build()

                    controller.setProxyOverride(config, mainExecutor) {
                        isProxyOverrideApplied = true
                        if (cont.isActive) {
                            cont.resume(ProxyApplyResult(true, "Proxy ON: ${proxy.host}:${proxy.port}"))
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

        val probeSpec = probeWorkingTunnelSpec(proxy)
        if (probeSpec.spec == null) {
            return@withContext ProxyCheckResult(
                success = false,
                latencyMs = probeSpec.latencyMs,
                error = probeSpec.error
            )
        }

        val workingSpec = probeSpec.spec
        tlsUpstreamCache[cacheKey(workingSpec.proxy)] = workingSpec.useTlsUpstream
        val ipCheck = executeIpCheck(workingSpec)
        if (ipCheck.success) {
            return@withContext ipCheck.copy(detectedScheme = workingSpec.proxy.scheme)
        }

        // Tunnel + auth already succeeded — allow activation even if IP-echo sites were blocked on this exit IP
        return@withContext ProxyCheckResult(
            success = true,
            ipAddress = workingSpec.proxy.host,
            latencyMs = probeSpec.latencyMs,
            detectedScheme = workingSpec.proxy.scheme,
            tunnelVerifiedOnly = true
        )
    }

    private data class ProbeOutcome(
        val spec: RelayUpstreamSpec? = null,
        val latencyMs: Long = 0L,
        val error: String = ""
    )

    private fun probeWorkingTunnelSpec(proxy: ProxyItem): ProbeOutcome {
        val candidates = when (proxy.scheme) {
            ProxyScheme.HTTP -> listOf(
                RelayUpstreamSpec(proxy, useTlsUpstream = false),
                RelayUpstreamSpec(proxy.copy(scheme = ProxyScheme.SOCKS5), useTlsUpstream = false),
                RelayUpstreamSpec(proxy.copy(scheme = ProxyScheme.HTTPS), useTlsUpstream = true)
            )
            ProxyScheme.HTTPS -> if (proxy.port in setOf(443, 8443, 4443)) {
                listOf(
                    RelayUpstreamSpec(proxy, useTlsUpstream = true),
                    RelayUpstreamSpec(proxy.copy(scheme = ProxyScheme.HTTP), useTlsUpstream = false),
                    RelayUpstreamSpec(proxy.copy(scheme = ProxyScheme.SOCKS5), useTlsUpstream = false)
                )
            } else {
                // Most HTTP/HTTPS proxies on non-443 ports use plain HTTP CONNECT for HTTPS tunneling
                listOf(
                    RelayUpstreamSpec(proxy.copy(scheme = ProxyScheme.HTTP), useTlsUpstream = false),
                    RelayUpstreamSpec(proxy, useTlsUpstream = true),
                    RelayUpstreamSpec(proxy.copy(scheme = ProxyScheme.SOCKS5), useTlsUpstream = false)
                )
            }
            ProxyScheme.SOCKS5 -> listOf(
                RelayUpstreamSpec(proxy, useTlsUpstream = false),
                RelayUpstreamSpec(proxy.copy(scheme = ProxyScheme.HTTP), useTlsUpstream = false)
            )
        }

        val start = System.currentTimeMillis()
        var bestError = "Proxy connection failed"
        var hasBestError = false

        for ((idx, spec) in candidates.withIndex()) {
            try {
                LocalProxyRelay.probeTunnelHandshake(spec, "www.instagram.com", 443)
                return ProbeOutcome(
                    spec = spec,
                    latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                )
            } catch (e: UnknownHostException) {
                return ProbeOutcome(
                    latencyMs = System.currentTimeMillis() - start,
                    error = "Wrong Proxy Host (Server not found)"
                )
            } catch (e: SocketTimeoutException) {
                val err = "Wrong or Dead Proxy (Timed out)"
                if (!hasBestError) {
                    bestError = err
                }
                // Don't waste extra time probing other schemes if TCP itself timed out
                return ProbeOutcome(
                    latencyMs = System.currentTimeMillis() - start,
                    error = bestError
                )
            } catch (e: Exception) {
                val msg = e.localizedMessage.orEmpty()
                val friendly = formatProxyException(e)
                val isSsl = isSslError(e, msg)
                if (!hasBestError || (!isSsl && bestError.contains("SSL", ignoreCase = true))) {
                    bestError = friendly
                    hasBestError = true
                }
                // Auth (407) or Connection Refused won't pass on another protocol either — fail immediately
                if (msg.contains("407") ||
                    msg.contains("Username or Password", ignoreCase = true) ||
                    msg.contains("ECONNREFUSED", ignoreCase = true) ||
                    msg.contains("refused", ignoreCase = true)
                ) {
                    return ProbeOutcome(
                        latencyMs = System.currentTimeMillis() - start,
                        error = friendly
                    )
                }
            }
        }

        return ProbeOutcome(
            latencyMs = System.currentTimeMillis() - start,
            error = bestError
        )
    }

    private fun executeIpCheck(proxySpec: RelayUpstreamSpec?): ProxyCheckResult {
        val start = System.currentTimeMillis()
        return try {
            if (proxySpec == null) {
                val client = OkHttpClient.Builder()
                    .connectionPool(ConnectionPool(0, 1, TimeUnit.NANOSECONDS))
                    .protocols(listOf(Protocol.HTTP_1_1))
                    .connectTimeout(4, TimeUnit.SECONDS)
                    .readTimeout(4, TimeUnit.SECONDS)
                    .writeTimeout(4, TimeUnit.SECONDS)
                    .callTimeout(6, TimeUnit.SECONDS)
                    .build()
                runMultiEndpointCheck(client, start)
            } else {
                LocalProxyRelay.withTempRelay(proxySpec) { tempPort ->
                    val client = OkHttpClient.Builder()
                        .proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", tempPort)))
                        .connectionPool(ConnectionPool(0, 1, TimeUnit.NANOSECONDS))
                        .protocols(listOf(Protocol.HTTP_1_1))
                        .connectTimeout(4, TimeUnit.SECONDS)
                        .readTimeout(4, TimeUnit.SECONDS)
                        .writeTimeout(4, TimeUnit.SECONDS)
                        .callTimeout(5, TimeUnit.SECONDS)
                        .build()
                    runMultiEndpointCheck(client, start)
                }
            }
        } catch (e: Exception) {
            ProxyCheckResult(
                success = false,
                latencyMs = System.currentTimeMillis() - start,
                error = formatProxyException(e)
            )
        }
    }

    private fun isSslError(e: Throwable, msg: String): Boolean {
        return e is SSLException ||
            msg.contains("CertPathValidatorException", ignoreCase = true) ||
            msg.contains("Trust anchor", ignoreCase = true) ||
            msg.contains("SSLHandshake", ignoreCase = true)
    }

    private fun formatProxyException(e: Exception): String {
        return when (e) {
            is UnknownHostException -> "Wrong Proxy Host (Server not found)"
            is SocketTimeoutException -> "Wrong or Dead Proxy (Timed out)"
            else -> {
                val msg = e.localizedMessage.orEmpty()
                when {
                    isSslError(e, msg) ->
                        "Proxy SSL untrusted — try HTTP or SOCKS5 mode (or tap Force ON)"
                    msg.contains("407") || msg.contains("Username or Password", ignoreCase = true) ->
                        "Wrong Proxy Username or Password (407)"
                    msg.contains("502") ->
                        "Proxy returned HTTP 502 (Blocked or offline — try Force ON)"
                    msg.contains("Network unreachable", ignoreCase = true) ||
                        msg.contains("Host unreachable", ignoreCase = true) ->
                        "Proxy network unreachable — check proxy/internet or tap Force ON"
                    msg.contains("ECONNREFUSED") || msg.contains("refused", ignoreCase = true) ->
                        "Wrong Proxy Port or Server Refused"
                    else -> msg.ifBlank { "Incorrect or Dead Proxy" }
                }
            }
        }
    }

    private fun runMultiEndpointCheck(
        client: OkHttpClient,
        startMs: Long
    ): ProxyCheckResult {
        var lastError = "Connection failed"
        for (endpoint in ipEndpoints) {
            try {
                val req = Request.Builder()
                    .url(endpoint)
                    .header("User-Agent", "Mozilla/5.0")
                    .header("Connection", "close")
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
                lastError = formatProxyException(e)
            }
        }

        return ProxyCheckResult(
            success = false,
            latencyMs = System.currentTimeMillis() - startMs,
            error = lastError
        )
    }

    private fun cacheKey(proxy: ProxyItem): String = "${proxy.host.lowercase()}:${proxy.port}"
}
