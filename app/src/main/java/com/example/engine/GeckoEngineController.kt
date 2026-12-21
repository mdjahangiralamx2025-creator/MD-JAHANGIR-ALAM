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
 * Manages the process-wide Mozilla GeckoRuntime singleton (real Firefox 150 Gecko engine)
 * and provides safe helpers for session creation, mode switching, font scaling, theme sync,
 * and full storage clearing.
 */
object GeckoEngineController {
    const val ENGINE_LABEL = "Gecko 150"

    @Volatile
    private var runtimeInstance: GeckoRuntime? = null
    @Volatile
    private var retainedSession: GeckoSession? = null
    @Volatile
    private var retainedEpoch: Int = -1
    @Volatile
    var lastSavedSessionState: GeckoSession.SessionState? = null
    @Volatile
    var lastKnownUrl: String = ""
    @Volatile
    var lastKnownTitle: String = ""
    @Volatile
    var lastCanGoBack: Boolean = false
    @Volatile
    var lastCanGoForward: Boolean = false
    private val mainHandler = Handler(Looper.getMainLooper())

    fun isGeckoBrowser(browserId: String): Boolean =
        browserId.equals("firefox", ignoreCase = true)

    @Synchronized
    fun getOrCreateRuntime(context: Context, darkModeEnabled: Boolean): GeckoRuntime {
        val existing = runtimeInstance
        if (existing != null) {
            applyThemeMode(existing, darkModeEnabled)
            GeckoCookieBridge.ensureInstalled(existing)
            return existing
        }
        val settings = GeckoRuntimeSettings.Builder()
            .javaScriptEnabled(true)
            .webFontsEnabled(true)
            .automaticFontSizeAdjustment(true)
            .fontInflation(false)
            .doubleTapZoomingEnabled(true)
            .inputAutoZoomEnabled(true)
            .aboutConfigEnabled(true)
            .extensionsProcessEnabled(true)
            .extensionsWebAPIEnabled(true)
            .fissionEnabled(false)
            .lowMemoryDetection(false)
            .consoleOutput(false)
            .preferredColorScheme(
                if (darkModeEnabled) GeckoRuntimeSettings.COLOR_SCHEME_DARK
                else GeckoRuntimeSettings.COLOR_SCHEME_LIGHT
            )
            .build()
        return GeckoRuntime.create(context.applicationContext, settings).also {
            runtimeInstance = it
            GeckoCookieBridge.ensureInstalled(it)
        }
    }

    fun getRuntimeIfReady(): GeckoRuntime? = runtimeInstance

    fun applyThemeMode(runtime: GeckoRuntime?, darkModeEnabled: Boolean) {
        if (runtime == null) return
        runCatching {
            runtime.settings.preferredColorScheme =
                if (darkModeEnabled) GeckoRuntimeSettings.COLOR_SCHEME_DARK
                else GeckoRuntimeSettings.COLOR_SCHEME_LIGHT
        }
    }

    fun applyFontScale(runtime: GeckoRuntime?, zoomPercent: Int) {
        if (runtime == null) return
        val clamped = zoomPercent.coerceIn(50, 150)
        val factor = clamped / 100f
        runCatching {
            if (clamped == 100) {
                runtime.settings.setAutomaticFontSizeAdjustment(true)
                runtime.settings.setFontSizeFactor(1.0f)
            } else {
                runtime.settings.setAutomaticFontSizeAdjustment(false)
                runtime.settings.setFontSizeFactor(factor)
            }
        }
    }

    fun createSession(
        desktopMode: Boolean,
        customUserAgent: String? = null
    ): GeckoSession {
        val builder = GeckoSessionSettings.Builder()
            .usePrivateMode(false)
            .allowJavascript(true)
            .useTrackingProtection(false)
            .userAgentMode(
                if (desktopMode) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
            )
            .viewportMode(
                if (desktopMode) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
                else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
            )
            .displayMode(GeckoSessionSettings.DISPLAY_MODE_BROWSER)
            .suspendMediaWhenInactive(false)
            .fullAccessibilityTree(false)
        val cleanCustomUa = customUserAgent?.trim().orEmpty()
        if (cleanCustomUa.isNotEmpty()) {
            builder.userAgentOverride(cleanCustomUa)
        }
        return GeckoSession(builder.build()).also { session ->
            runCatching { session.setPriorityHint(GeckoSession.PRIORITY_HIGH) }
        }
    }

    /**
     * Returns the live retained GeckoSession for [epoch] so minimizing the app,
     * opening the keyboard, or minor Activity/Compose recreations NEVER reload the page
     * or wipe typed form fields. Returns a Pair(session, isFreshlyCreated).
     */
    @Synchronized
    fun obtainSessionForEpoch(
        epoch: Int,
        desktopMode: Boolean,
        customUserAgent: String? = null
    ): Pair<GeckoSession, Boolean> {
        val current = retainedSession
        if (current != null && retainedEpoch == epoch && current.isOpen) {
            return current to false
        }
        // Only close the old session when explicitly moving to a new epoch (e.g. Delete/MAC reset)
        if (current != null && retainedEpoch != epoch) {
            runCatching { current.close() }
            retainedSession = null
            lastSavedSessionState = null
        } else if (current != null && !current.isOpen) {
            retainedSession = null
        }
        val created = createSession(desktopMode = desktopMode, customUserAgent = customUserAgent)
        retainedSession = created
        retainedEpoch = epoch
        return created to true
    }

    @Synchronized
    fun resetRetainedSession() {
        val current = retainedSession
        retainedSession = null
        retainedEpoch = -1
        lastSavedSessionState = null
        if (current != null) {
            runCatching { current.close() }
        }
    }

    @Synchronized
    fun releaseRetainedSessionForCrash(failed: GeckoSession) {
        if (retainedSession === failed) {
            retainedSession = null
            retainedEpoch = -1
        }
        runCatching { failed.close() }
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

    fun reloadBypassCache(session: GeckoSession?) {
        if (session == null || !session.isOpen) return
        runCatching {
            session.reload(GeckoSession.LOAD_FLAGS_BYPASS_CACHE)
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
