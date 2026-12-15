package com.example.engine

import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import com.example.model.ProxyItem
import com.example.model.ProxyScheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetSocketAddress
import java.net.Proxy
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

    private val mainExecutor = Executor { runnable -> runnable.run() }

    suspend fun applyWebViewProxy(proxy: ProxyItem?, enabled: Boolean): ProxyApplyResult {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            return ProxyApplyResult(
                success = false,
                message = "WebView Proxy Override is not supported on this device's System WebView. Update Android System WebView."
            )
        }

        return suspendCancellableCoroutine { cont ->
            try {
                val controller = ProxyController.getInstance()
                if (!enabled || proxy == null) {
                    controller.clearProxyOverride(mainExecutor) {
                        if (cont.isActive) {
                            cont.resume(ProxyApplyResult(true, "Direct connection restored"))
                        }
                    }
                } else {
                    val ruleScheme = when (proxy.scheme) {
                        ProxyScheme.HTTP -> "http"
                        ProxyScheme.HTTPS -> "https"
                        ProxyScheme.SOCKS5 -> "socks5"
                    }
                    val proxyUrl = "$ruleScheme://${proxy.host}:${proxy.port}"
                    val config = ProxyConfig.Builder()
                        .addProxyRule(proxyUrl)
                        .build()

                    controller.setProxyOverride(config, mainExecutor) {
                        if (cont.isActive) {
                            cont.resume(ProxyApplyResult(true, "Proxy active: ${proxy.displayAddress}"))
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

    suspend fun checkExitIp(proxy: ProxyItem?): ProxyCheckResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val builder = OkHttpClient.Builder()
                .connectTimeout(9, TimeUnit.SECONDS)
                .readTimeout(9, TimeUnit.SECONDS)
                .writeTimeout(9, TimeUnit.SECONDS)

            if (proxy != null) {
                val javaProxyType = when (proxy.scheme) {
                    ProxyScheme.SOCKS5 -> Proxy.Type.SOCKS
                    ProxyScheme.HTTP, ProxyScheme.HTTPS -> Proxy.Type.HTTP
                }
                builder.proxy(Proxy(javaProxyType, InetSocketAddress(proxy.host, proxy.port)))
                if (proxy.hasAuth && proxy.scheme != ProxyScheme.SOCKS5) {
                    builder.proxyAuthenticator { _, response ->
                        val credential = Credentials.basic(proxy.username, proxy.password)
                        response.request.newBuilder()
                            .header("Proxy-Authorization", credential)
                            .build()
                    }
                }
            }

            val client = builder.build()
            val req = Request.Builder()
                .url("https://api.ipify.org")
                .header("User-Agent", "Mozilla/5.0")
                .build()

            client.newCall(req).execute().use { resp ->
                val elapsed = System.currentTimeMillis() - start
                val body = resp.body?.string()?.trim().orEmpty()
                if (resp.isSuccessful && body.isNotBlank() && body.length <= 64) {
                    ProxyCheckResult(success = true, ipAddress = body, latencyMs = elapsed)
                } else {
                    ProxyCheckResult(
                        success = false,
                        latencyMs = elapsed,
                        error = "HTTP ${resp.code}"
                    )
                }
            }
        } catch (e: Exception) {
            val elapsed = System.currentTimeMillis() - start
            ProxyCheckResult(
                success = false,
                latencyMs = elapsed,
                error = e.localizedMessage ?: "Connection failed"
            )
        }
    }
}
