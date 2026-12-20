package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.engine.GeckoEngineController
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebRequestError

private data class PendingGeckoMediaRequest(
    val uri: String,
    val videoSources: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
    val callback: GeckoSession.PermissionDelegate.MediaCallback
)

@Composable
fun GeckoBrowserPane(
    initialUrl: String,
    desktopMode: Boolean,
    customUserAgent: String?,
    darkModeEnabled: Boolean,
    onAttachSession: (GeckoSession) -> Unit,
    onDetachSession: (GeckoSession) -> Unit,
    onNavigationUpdate: (
        url: String?,
        title: String?,
        progress: Int,
        isLoading: Boolean,
        canGoBack: Boolean,
        canGoForward: Boolean,
        clearError: Boolean
    ) -> Unit,
    onPageError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val runtime = remember(context) {
        GeckoEngineController.getOrCreateRuntime(context, darkModeEnabled)
    }
    val session = remember {
        GeckoEngineController.createSession(
            desktopMode = desktopMode,
            customUserAgent = customUserAgent
        )
    }

    val latestNavUpdate by rememberUpdatedState(onNavigationUpdate)
    val latestPageError by rememberUpdatedState(onPageError)
    val latestDarkMode by rememberUpdatedState(darkModeEnabled)
    val latestAttach by rememberUpdatedState(onAttachSession)
    val latestDetach by rememberUpdatedState(onDetachSession)

    var lastUrl by remember { mutableStateOf(initialUrl) }
    var lastTitle by remember { mutableStateOf("") }
    var lastProgress by remember { mutableStateOf(0) }
    var lastCanGoBack by remember { mutableStateOf(false) }
    var lastCanGoForward by remember { mutableStateOf(false) }

    var pendingMedia by remember { mutableStateOf<PendingGeckoMediaRequest?>(null) }
    var showMediaDialog by remember { mutableStateOf(false) }
    var pendingAndroidCallback by remember {
        mutableStateOf<GeckoSession.PermissionDelegate.Callback?>(null)
    }
    val allowedOrigins = remember { mutableStateOf(setOf<String>()) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val androidCb = pendingAndroidCallback
        pendingAndroidCallback = null
        if (androidCb != null) {
            if (granted) androidCb.grant() else androidCb.reject()
        }
        val media = pendingMedia
        pendingMedia = null
        showMediaDialog = false
        if (media != null) {
            val video = media.videoSources?.firstOrNull()
            if (granted && video != null) {
                val originKey = runCatching { Uri.parse(media.uri).host.orEmpty() }.getOrDefault(media.uri)
                if (originKey.isNotBlank()) {
                    allowedOrigins.value = allowedOrigins.value + originKey
                }
                runCatching { media.callback.grant(video, null) }
            } else {
                runCatching { media.callback.reject() }
            }
        }
    }

    LaunchedEffect(darkModeEnabled) {
        GeckoEngineController.applyThemeMode(runtime, darkModeEnabled)
    }

    LaunchedEffect(desktopMode, customUserAgent) {
        GeckoEngineController.applySessionMode(session, desktopMode, customUserAgent)
    }

    DisposableEffect(session, runtime) {
        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                if (url.startsWith("data:", ignoreCase = true)) return
                lastUrl = url
                lastProgress = 12
                latestNavUpdate(
                    url,
                    lastTitle.ifBlank { null },
                    12,
                    true,
                    lastCanGoBack,
                    lastCanGoForward,
                    true
                )
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                lastProgress = progress.coerceIn(0, 100)
                latestNavUpdate(
                    lastUrl,
                    lastTitle.ifBlank { null },
                    lastProgress,
                    lastProgress < 100,
                    lastCanGoBack,
                    lastCanGoForward,
                    false
                )
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                lastProgress = 100
                if (success) {
                    latestNavUpdate(
                        lastUrl,
                        lastTitle.ifBlank { null },
                        100,
                        false,
                        lastCanGoBack,
                        lastCanGoForward,
                        false
                    )
                }
            }
        }

        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                val clean = title.orEmpty().trim()
                if (clean.isNotEmpty()) {
                    lastTitle = clean
                    latestNavUpdate(
                        lastUrl,
                        clean,
                        lastProgress,
                        lastProgress < 100,
                        lastCanGoBack,
                        lastCanGoForward,
                        false
                    )
                }
            }
        }

        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                lastCanGoBack = canGoBack
                latestNavUpdate(
                    lastUrl,
                    lastTitle.ifBlank { null },
                    lastProgress,
                    lastProgress < 100,
                    canGoBack,
                    lastCanGoForward,
                    false
                )
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                lastCanGoForward = canGoForward
                latestNavUpdate(
                    lastUrl,
                    lastTitle.ifBlank { null },
                    lastProgress,
                    lastProgress < 100,
                    lastCanGoBack,
                    canGoForward,
                    false
                )
            }

            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: List<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                val next = url.orEmpty()
                if (next.isBlank() || next.startsWith("data:", ignoreCase = true)) return
                lastUrl = next
                latestNavUpdate(
                    next,
                    lastTitle.ifBlank { null },
                    lastProgress,
                    lastProgress < 100,
                    lastCanGoBack,
                    lastCanGoForward,
                    false
                )
            }

            override fun onLoadError(
                session: GeckoSession,
                uri: String?,
                error: WebRequestError
            ): GeckoResult<String>? {
                latestPageError(GeckoEngineController.formatLoadError(error))
                val bgHex = if (latestDarkMode) "#0B0F17" else "#FFFFFF"
                return GeckoResult.fromValue(
                    "data:text/html;charset=utf-8,<html><body style=\"margin:0;background:$bgHex;\"></body></html>"
                )
            }
        }

        session.permissionDelegate = object : GeckoSession.PermissionDelegate {
            override fun onAndroidPermissionsRequest(
                session: GeckoSession,
                permissions: Array<out String>?,
                callback: GeckoSession.PermissionDelegate.Callback
            ) {
                val wantsCamera = permissions?.contains(Manifest.permission.CAMERA) == true
                if (!wantsCamera) {
                    callback.reject()
                    return
                }
                val hasCam = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                if (hasCam) {
                    callback.grant()
                } else {
                    pendingAndroidCallback?.reject()
                    pendingAndroidCallback = callback
                    cameraLauncher.launch(Manifest.permission.CAMERA)
                }
            }

            override fun onMediaPermissionRequest(
                session: GeckoSession,
                uri: String,
                video: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
                audio: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
                callback: GeckoSession.PermissionDelegate.MediaCallback
            ) {
                val videoSource = video?.firstOrNull()
                val isHttps = runCatching { Uri.parse(uri).scheme.equals("https", ignoreCase = true) }
                    .getOrDefault(false)
                if (videoSource == null || !isHttps) {
                    callback.reject()
                    return
                }
                val originKey = runCatching { Uri.parse(uri).host.orEmpty() }.getOrDefault(uri)
                val hasCam = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                if (hasCam && allowedOrigins.value.contains(originKey)) {
                    callback.grant(videoSource, null)
                } else {
                    pendingMedia?.callback?.let { runCatching { it.reject() } }
                    pendingMedia = PendingGeckoMediaRequest(uri, video, callback)
                    if (!hasCam) {
                        cameraLauncher.launch(Manifest.permission.CAMERA)
                    } else {
                        showMediaDialog = true
                    }
                }
            }

            override fun onContentPermissionRequest(
                session: GeckoSession,
                perm: GeckoSession.PermissionDelegate.ContentPermission
            ): GeckoResult<Int> {
                return GeckoResult.fromValue(
                    GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                )
            }
        }

        if (!session.isOpen) {
            session.open(runtime)
        }
        latestAttach(session)
        session.loadUri(initialUrl)

        onDispose {
            pendingMedia?.callback?.let { runCatching { it.reject() } }
            pendingMedia = null
            pendingAndroidCallback?.reject()
            pendingAndroidCallback = null
            latestDetach(session)
            runCatching { session.close() }
        }
    }

    AndroidView(
        modifier = modifier
            .fillMaxSize()
            .testTag("jz_geckoview"),
        factory = { ctx ->
            GeckoView(ctx).apply {
                setBackgroundColor(
                    if (darkModeEnabled) AndroidColor.parseColor("#0B0F17")
                    else AndroidColor.WHITE
                )
                setSession(session)
            }
        },
        update = { gv ->
            gv.setBackgroundColor(
                if (darkModeEnabled) AndroidColor.parseColor("#0B0F17")
                else AndroidColor.WHITE
            )
            if (gv.session !== session) {
                gv.setSession(session)
            }
        },
        onRelease = { gv ->
            runCatching { gv.releaseSession() }
        }
    )

    if (showMediaDialog && pendingMedia != null) {
        val host = runCatching { Uri.parse(pendingMedia!!.uri).host }.getOrNull()
            ?: pendingMedia!!.uri
        AlertDialog(
            onDismissRequest = {
                pendingMedia?.callback?.let { runCatching { it.reject() } }
                pendingMedia = null
                showMediaDialog = false
            },
            title = { Text("Allow Camera?") },
            text = { Text("$host wants to use your camera in Firefox GeckoView.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        val req = pendingMedia
                        pendingMedia = null
                        showMediaDialog = false
                        val video = req?.videoSources?.firstOrNull()
                        if (req != null && video != null) {
                            val originKey = runCatching { Uri.parse(req.uri).host.orEmpty() }
                                .getOrDefault(req.uri)
                            if (originKey.isNotBlank()) {
                                allowedOrigins.value = allowedOrigins.value + originKey
                            }
                            runCatching { req.callback.grant(video, null) }
                        }
                    }
                ) {
                    Text("Allow")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingMedia?.callback?.let { runCatching { it.reject() } }
                        pendingMedia = null
                        showMediaDialog = false
                    }
                ) {
                    Text("Deny")
                }
            }
        )
    }
}
