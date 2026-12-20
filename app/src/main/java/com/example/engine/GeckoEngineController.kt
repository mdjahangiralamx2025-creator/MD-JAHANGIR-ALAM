package com.example.engine

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.StorageController
import org.mozilla.geckoview.WebRequestError

/**
 * Manages the process-wide Mozilla GeckoRuntime singleton (real Firefox Gecko engine)
 * and provides safe helpers for session creation, mode switching, theme sync, and data clearing.
 */
object GeckoEngineController {
    @Volatile
    private var runtimeInstance: GeckoRuntime? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    fun isGeckoBrowser(browserId: String): Boolean =
        browserId.equals("firefox", ignoreCase = true)

    @Synchronized
    fun getOrCreateRuntime(context: Context, darkModeEnabled: Boolean): GeckoRuntime {
        val existing = runtimeInstance
        if (existing != null) {
            applyThemeMode(existing, darkModeEnabled)
            return existing
        }
        val settings = GeckoRuntimeSettings.Builder()
            .javaScriptEnabled(true)
            .consoleOutput(false)
            .aboutConfigEnabled(false)
            .preferredColorScheme(
                if (darkModeEnabled) GeckoRuntimeSettings.COLOR_SCHEME_DARK
                else GeckoRuntimeSettings.COLOR_SCHEME_LIGHT
            )
            .build()
        return GeckoRuntime.create(context.applicationContext, settings).also {
            runtimeInstance = it
        }
    }

    fun applyThemeMode(runtime: GeckoRuntime?, darkModeEnabled: Boolean) {
        if (runtime == null) return
        runCatching {
            runtime.settings.preferredColorScheme =
                if (darkModeEnabled) GeckoRuntimeSettings.COLOR_SCHEME_DARK
                else GeckoRuntimeSettings.COLOR_SCHEME_LIGHT
        }
    }

    fun createSession(
        desktopMode: Boolean,
        customUserAgent: String? = null
    ): GeckoSession {
        val builder = GeckoSessionSettings.Builder()
            .usePrivateMode(false)
            .userAgentMode(
                if (desktopMode) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
            )
            .viewportMode(
                if (desktopMode) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
                else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
            )
            .displayMode(GeckoSessionSettings.DISPLAY_MODE_BROWSER)
            .fullAccessibilityTree(false)
        val cleanCustomUa = customUserAgent?.trim().orEmpty()
        if (cleanCustomUa.isNotEmpty()) {
            builder.userAgentOverride(cleanCustomUa)
        }
        return GeckoSession(builder.build())
    }

    fun applySessionMode(
        session: GeckoSession?,
        desktopMode: Boolean,
        customUserAgent: String? = null
    ) {
        if (session == null) return
        runCatching {
            session.settings.userAgentMode =
                if (desktopMode) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
            session.settings.viewportMode =
                if (desktopMode) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
                else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
            val cleanCustomUa = customUserAgent?.trim().orEmpty()
            session.settings.userAgentOverride = cleanCustomUa.ifEmpty { null }
        }
    }

    fun clearAllSessionData(
        context: Context,
        darkModeEnabled: Boolean,
        onComplete: () -> Unit
    ) {
        val runtime = runCatching { runtimeInstance ?: getOrCreateRuntime(context, darkModeEnabled) }
            .getOrNull()
        if (runtime == null) {
            mainHandler.post(onComplete)
            return
        }
        var notified = false
        val finishOnce = {
            if (!notified) {
                notified = true
                mainHandler.post(onComplete)
            }
        }
        runCatching {
            runtime.storageController
                .clearData(StorageController.ClearFlags.ALL)
                .accept(
                    { finishOnce() },
                    { finishOnce() }
                )
        }.onFailure {
            finishOnce()
        }
        // Safety fallback so UI never stalls waiting for storage cleanup
        mainHandler.postDelayed({ finishOnce() }, 1800L)
    }

    fun formatLoadError(error: WebRequestError?): String {
        if (error == null) return "Page failed to load in Firefox Gecko engine."
        return when (error.code) {
            WebRequestError.ERROR_UNKNOWN_HOST -> "Host not found (check internet or VPN/Proxy)"
            WebRequestError.ERROR_CONNECTION_REFUSED -> "Connection refused by server"
            WebRequestError.ERROR_NET_TIMEOUT -> "Connection timed out"
            WebRequestError.ERROR_OFFLINE -> "No internet connection"
            WebRequestError.ERROR_PROXY_CONNECTION_REFUSED -> "Proxy connection refused"
            WebRequestError.ERROR_SECURITY_SSL,
            WebRequestError.ERROR_SECURITY_BAD_CERT -> "SSL certificate error (TLS blocked for safety)"
            else -> "Gecko load error (${error.code})"
        }
    }
}
