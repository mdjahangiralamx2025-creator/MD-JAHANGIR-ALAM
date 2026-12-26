package com.example.ui

import android.net.Uri
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import com.example.engine.GeckoEngineController
import com.example.engine.WebViewPrivacyController
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebRequestError

@Composable
fun GeckoBrowserPane(
    uiState: BrowserUiState,
    viewModel: JzBrowserViewModel,
    onRequestCameraPermission: (onGranted: () -> Unit, onDenied: () -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val initialUrl = remember {
        uiState.currentUrl.takeIf {
            it.startsWith("http://", ignoreCase = true) ||
                it.startsWith("https://", ignoreCase = true)
        } ?: JzBrowserViewModel.URL_IG_HOME
    }

    val geckoSession = remember {
        val runtime = GeckoEngineController.getOrCreateRuntime(context, uiState.darkModeEnabled)
        val useDesktop = uiState.desktopMode && !WebViewPrivacyController.isAccountsCenterUrl(initialUrl)
        val settings = GeckoSessionSettings.Builder()
            .usePrivateMode(false)
            .useTrackingProtection(false)
            .userAgentMode(
                if (useDesktop) {
                    GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                } else {
                    GeckoSessionSettings.USER_AGENT_MODE_MOBILE
                }
            )
            .viewportMode(
                if (useDesktop) {
                    GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
                } else {
                    GeckoSessionSettings.VIEWPORT_MODE_MOBILE
                }
            )
            .build()

        GeckoSession(settings).also { session ->
            session.open(runtime)
            var currentUrl = initialUrl
            var currentTitle = uiState.pageTitle
            var canGoBack = false
            var canGoForward = false

            session.navigationDelegate = object : GeckoSession.NavigationDelegate {
                override fun onLocationChange(
                    session: GeckoSession,
                    url: String?,
                    perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                    hasUserGesture: Boolean
                ) {
                    if (url.isNullOrBlank() || url == "about:blank") return
                    currentUrl = url
                    val latest = viewModel.uiState.value
                    GeckoEngineController.syncViewportForUrl(
                        url = url,
                        desktopMode = latest.desktopMode,
                        desktopZoomPercent = latest.desktopZoomPercent
                    )
                    viewModel.updateWebNavigationState(
                        url = url,
                        title = currentTitle,
                        progress = if (latest.isLoading) latest.loadProgress.coerceAtLeast(35) else 100,
                        isLoading = latest.isLoading,
                        canGoBack = canGoBack,
                        canGoForward = canGoForward
                    )
                    viewModel.onPageNavigatedCheck(url)
                }

                override fun onCanGoBack(session: GeckoSession, canGoBackValue: Boolean) {
                    canGoBack = canGoBackValue
                    val latest = viewModel.uiState.value
                    viewModel.updateWebNavigationState(
                        url = currentUrl,
                        title = currentTitle,
                        progress = latest.loadProgress,
                        isLoading = latest.isLoading,
                        canGoBack = canGoBack,
                        canGoForward = canGoForward
                    )
                }

                override fun onCanGoForward(session: GeckoSession, canGoForwardValue: Boolean) {
                    canGoForward = canGoForwardValue
                    val latest = viewModel.uiState.value
                    viewModel.updateWebNavigationState(
                        url = currentUrl,
                        title = currentTitle,
                        progress = latest.loadProgress,
                        isLoading = latest.isLoading,
                        canGoBack = canGoBack,
                        canGoForward = canGoForward
                    )
                }

                override fun onLoadError(
                    session: GeckoSession,
                    uri: String?,
                    error: WebRequestError
                ): GeckoResult<String>? {
                    viewModel.reportPageError(
                        "Firefox failed to load (${error.code}). Check connection or proxy."
                    )
                    return null
                }

                override fun onNewSession(
                    session: GeckoSession,
                    uri: String
                ): GeckoResult<GeckoSession>? {
                    if (uri.startsWith("http://", true) || uri.startsWith("https://", true)) {
                        session.loadUri(uri)
                    }
                    return null
                }

                override fun onLoadRequest(
                    session: GeckoSession,
                    request: GeckoSession.NavigationDelegate.LoadRequest
                ): GeckoResult<AllowOrDeny> {
                    val scheme = runCatching { Uri.parse(request.uri).scheme.orEmpty().lowercase() }.getOrDefault("")
                    return if (scheme == "http" || scheme == "https" || scheme == "about" || scheme == "data" || scheme == "blob") {
                        GeckoResult.allow()
                    } else {
                        GeckoResult.deny()
                    }
                }
            }

            session.progressDelegate = object : GeckoSession.ProgressDelegate {
                override fun onPageStart(session: GeckoSession, url: String) {
                    if (url.isBlank() || url == "about:blank") return
                    currentUrl = url
                    viewModel.updateWebNavigationState(
                        url = url,
                        title = currentTitle,
                        progress = 15,
                        isLoading = true,
                        canGoBack = canGoBack,
                        canGoForward = canGoForward,
                        clearError = true
                    )
                }

                override fun onProgressChange(session: GeckoSession, progress: Int) {
                    viewModel.updateWebNavigationState(
                        url = currentUrl,
                        title = currentTitle,
                        progress = progress,
                        isLoading = progress < 100,
                        canGoBack = canGoBack,
                        canGoForward = canGoForward
                    )
                }

                override fun onPageStop(session: GeckoSession, success: Boolean) {
                    val latest = viewModel.uiState.value
                    if (success) {
                        GeckoEngineController.syncViewportForUrl(
                            url = currentUrl,
                            desktopMode = latest.desktopMode,
                            desktopZoomPercent = latest.desktopZoomPercent
                        )
                    }
                    viewModel.updateWebNavigationState(
                        url = currentUrl,
                        title = currentTitle,
                        progress = 100,
                        isLoading = false,
                        canGoBack = canGoBack,
                        canGoForward = canGoForward
                    )
                }
            }

            session.contentDelegate = object : GeckoSession.ContentDelegate {
                override fun onTitleChange(session: GeckoSession, title: String?) {
                    if (!title.isNullOrBlank()) {
                        currentTitle = title
                        val latest = viewModel.uiState.value
                        viewModel.updateWebNavigationState(
                            url = currentUrl,
                            title = title,
                            progress = latest.loadProgress,
                            isLoading = latest.isLoading,
                            canGoBack = canGoBack,
                            canGoForward = canGoForward
                        )
                    }
                }

                override fun onCrash(session: GeckoSession) {
                    viewModel.recoverFromRendererCrash()
                }
            }

            session.permissionDelegate = object : GeckoSession.PermissionDelegate {
                override fun onAndroidPermissionsRequest(
                    session: GeckoSession,
                    permissions: Array<out String>?,
                    callback: GeckoSession.PermissionDelegate.Callback
                ) {
                    val wantsCamera = permissions?.any { it == android.Manifest.permission.CAMERA } == true
                    if (wantsCamera) {
                        onRequestCameraPermission(
                            { callback.grant() },
                            { callback.reject() }
                        )
                    } else {
                        callback.reject()
                    }
                }

                override fun onContentPermissionRequest(
                    session: GeckoSession,
                    perm: GeckoSession.PermissionDelegate.ContentPermission
                ): GeckoResult<Int> {
                    return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
                }
            }

            session.loadUri(initialUrl)
        }
    }

    LaunchedEffect(geckoSession) {
        viewModel.attachGeckoSession(geckoSession)
    }

    LaunchedEffect(uiState.darkModeEnabled) {
        GeckoEngineController.applyThemeMode(uiState.darkModeEnabled)
    }

    DisposableEffect(geckoSession) {
        onDispose {
            viewModel.detachGeckoSession(geckoSession)
            runCatching { geckoSession.close() }
        }
    }

    AndroidView(
        modifier = modifier.testTag("jz_geckoview"),
        factory = { ctx ->
            GeckoView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setSession(geckoSession)
            }
        },
        update = { view ->
            if (view.session !== geckoSession) {
                view.setSession(geckoSession)
            }
        }
    )
}
