package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.engine.GeckoCookieBridge
import com.example.engine.GeckoEngineController
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebRequestError

private data class PendingGeckoMediaRequest(
    val uri: String,
    val videoSources: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
    val callback: GeckoSession.PermissionDelegate.MediaCallback
)

private data class PendingGeckoFileRequest(
    val prompt: GeckoSession.PromptDelegate.FilePrompt,
    val result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>
)

private data class ContextMenuTarget(
    val linkUri: String?,
    val imageUri: String?,
    val title: String?
)

@Composable
fun GeckoBrowserPane(
    sessionEpoch: Int,
    initialUrl: String,
    desktopMode: Boolean,
    zoomPercent: Int,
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
    onCrashRecover: () -> Unit,
    onFullscreenChange: (Boolean) -> Unit,
    onCopyText: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val runtime = remember(context) {
        GeckoEngineController.getOrCreateRuntime(context, darkModeEnabled)
    }
    val sessionPair = remember(sessionEpoch) {
        GeckoEngineController.obtainSessionForEpoch(
            epoch = sessionEpoch,
            desktopMode = desktopMode,
            customUserAgent = customUserAgent
        )
    }
    val session = sessionPair.first
    val isFreshSession = sessionPair.second

    val latestNavUpdate by rememberUpdatedState(onNavigationUpdate)
    val latestPageError by rememberUpdatedState(onPageError)
    val latestDarkMode by rememberUpdatedState(darkModeEnabled)
    val latestAttach by rememberUpdatedState(onAttachSession)
    val latestDetach by rememberUpdatedState(onDetachSession)
    val latestCrashRecover by rememberUpdatedState(onCrashRecover)
    val latestFullscreenChange by rememberUpdatedState(onFullscreenChange)

    var lastUrl by remember { mutableStateOf(GeckoEngineController.lastKnownUrl.ifBlank { initialUrl }) }
    var lastTitle by remember { mutableStateOf(GeckoEngineController.lastKnownTitle) }
    var lastProgress by remember { mutableStateOf(if (isFreshSession) 0 else 100) }
    var lastCanGoBack by remember { mutableStateOf(GeckoEngineController.lastCanGoBack) }
    var lastCanGoForward by remember { mutableStateOf(GeckoEngineController.lastCanGoForward) }

    var activePrompt by remember { mutableStateOf<ActiveGeckoPrompt?>(null) }
    var pendingFileReq by remember { mutableStateOf<PendingGeckoFileRequest?>(null) }
    var contextMenuTarget by remember { mutableStateOf<ContextMenuTarget?>(null) }

    var pendingMedia by remember { mutableStateOf<PendingGeckoMediaRequest?>(null) }
    var showMediaDialog by remember { mutableStateOf(false) }
    var pendingAndroidCallback by remember {
        mutableStateOf<GeckoSession.PermissionDelegate.Callback?>(null)
    }
    val allowedOrigins = remember { mutableStateOf(setOf<String>()) }

    val singleFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        val req = pendingFileReq
        pendingFileReq = null
        if (req != null) {
            confirmGeckoFiles(context, req.prompt, req.result, listOfNotNull(uri))
        }
    }

    val multiFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        val req = pendingFileReq
        pendingFileReq = null
        if (req != null) {
            confirmGeckoFiles(context, req.prompt, req.result, uris)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val req = pendingFileReq
        pendingFileReq = null
        if (req != null) {
            confirmGeckoFiles(context, req.prompt, req.result, listOfNotNull(uri))
        }
    }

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

    LaunchedEffect(zoomPercent) {
        GeckoEngineController.applyFontScale(runtime, zoomPercent)
    }

    DisposableEffect(session, runtime) {
        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                if (url.startsWith("data:", ignoreCase = true) || url == "about:blank") return
                lastUrl = url
                GeckoEngineController.lastKnownUrl = url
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
                val stillLoading = lastProgress < 95
                latestNavUpdate(
                    lastUrl,
                    lastTitle.ifBlank { null },
                    if (stillLoading) lastProgress else 100,
                    stillLoading,
                    lastCanGoBack,
                    lastCanGoForward,
                    false
                )
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                lastProgress = 100
                // Always clear spinner even when a navigation was stopped or redirected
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

            override fun onSessionStateChange(
                session: GeckoSession,
                sessionState: GeckoSession.SessionState
            ) {
                GeckoEngineController.lastSavedSessionState = sessionState
            }
        }

        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                val clean = title.orEmpty().trim()
                if (clean.isNotEmpty()) {
                    lastTitle = clean
                    GeckoEngineController.lastKnownTitle = clean
                    latestNavUpdate(
                        lastUrl,
                        clean,
                        lastProgress,
                        lastProgress < 95,
                        lastCanGoBack,
                        lastCanGoForward,
                        false
                    )
                }
            }

            override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
                latestFullscreenChange(fullScreen)
            }

            override fun onCrash(session: GeckoSession) {
                GeckoEngineController.releaseRetainedSessionForCrash(session)
                latestCrashRecover()
            }

            override fun onKill(session: GeckoSession) {
                GeckoEngineController.releaseRetainedSessionForCrash(session)
                latestCrashRecover()
            }

            override fun onContextMenu(
                session: GeckoSession,
                screenX: Int,
                screenY: Int,
                element: GeckoSession.ContentDelegate.ContextElement
            ) {
                val link = element.linkUri?.takeIf { it.isNotBlank() }
                val img = element.srcUri?.takeIf {
                    it.isNotBlank() && element.type == GeckoSession.ContentDelegate.ContextElement.TYPE_IMAGE
                }
                if (link != null || img != null) {
                    contextMenuTarget = ContextMenuTarget(
                        linkUri = link,
                        imageUri = img,
                        title = element.linkText?.takeIf { it.isNotBlank() }
                            ?: element.title?.takeIf { it.isNotBlank() }
                            ?: element.altText?.takeIf { it.isNotBlank() }
                    )
                }
            }
        }

        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                lastCanGoBack = canGoBack
                GeckoEngineController.lastCanGoBack = canGoBack
                latestNavUpdate(
                    lastUrl,
                    lastTitle.ifBlank { null },
                    lastProgress,
                    lastProgress < 95,
                    canGoBack,
                    lastCanGoForward,
                    false
                )
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                lastCanGoForward = canGoForward
                GeckoEngineController.lastCanGoForward = canGoForward
                latestNavUpdate(
                    lastUrl,
                    lastTitle.ifBlank { null },
                    lastProgress,
                    lastProgress < 95,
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
                GeckoEngineController.lastKnownUrl = next
                latestNavUpdate(
                    next,
                    lastTitle.ifBlank { null },
                    lastProgress,
                    lastProgress < 95,
                    lastCanGoBack,
                    lastCanGoForward,
                    false
                )
            }

            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny>? {
                val uri = request.uri.orEmpty()
                val lower = uri.lowercase()
                if (lower.startsWith("http://") ||
                    lower.startsWith("https://") ||
                    lower.startsWith("about:") ||
                    lower.startsWith("data:") ||
                    lower.startsWith("blob:")
                ) {
                    return GeckoResult.fromValue(AllowOrDeny.ALLOW)
                }
                // Handle external schemes like tel:, mailto:, sms:
                if (lower.startsWith("tel:") || lower.startsWith("mailto:") || lower.startsWith("sms:")) {
                    runCatching {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri))
                        context.startActivity(intent)
                    }
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                return GeckoResult.fromValue(AllowOrDeny.DENY)
            }

            override fun onNewSession(
                session: GeckoSession,
                uri: String
            ): GeckoResult<GeckoSession>? {
                // Keep target="_blank" links and popups inside the active Firefox Gecko tab
                if (uri.startsWith("http://", ignoreCase = true) ||
                    uri.startsWith("https://", ignoreCase = true)
                ) {
                    session.loadUri(uri)
                }
                return null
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

        session.promptDelegate = object : GeckoSession.PromptDelegate {
            override fun onAlertPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.AlertPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val res = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                activePrompt = ActiveGeckoPrompt.Alert(prompt, res)
                return res
            }

            override fun onButtonPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.ButtonPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val res = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                activePrompt = ActiveGeckoPrompt.Confirm(prompt, res)
                return res
            }

            override fun onTextPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.TextPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val res = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                activePrompt = ActiveGeckoPrompt.TextInput(prompt, res)
                return res
            }

            override fun onChoicePrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.ChoicePrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val res = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                activePrompt = ActiveGeckoPrompt.Choice(prompt, res)
                return res
            }

            override fun onDateTimePrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.DateTimePrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val res = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                launchGeckoDateTimePicker(context, prompt, res)
                return res
            }

            override fun onAuthPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.AuthPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val res = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                activePrompt = ActiveGeckoPrompt.Auth(prompt, res)
                return res
            }

            override fun onPopupPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.PopupPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val res = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                activePrompt = ActiveGeckoPrompt.Popup(prompt, res)
                return res
            }

            override fun onFilePrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.FilePrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val res = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                pendingFileReq?.let { prev -> prev.result.completeSafe(prev.prompt.dismiss()) }
                pendingFileReq = PendingGeckoFileRequest(prompt, res)
                val mimeTypes = prompt.mimeTypes?.map { it.lowercase() }.orEmpty()
                val imagesOnly = mimeTypes.isNotEmpty() && mimeTypes.all { it.startsWith("image/") }
                val isMultiple = prompt.type == GeckoSession.PromptDelegate.FilePrompt.Type.MULTIPLE
                runCatching {
                    when {
                        imagesOnly && !isMultiple -> {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        isMultiple -> {
                            val mime = if (mimeTypes.size == 1) mimeTypes.first() else "*/*"
                            multiFileLauncher.launch(mime)
                        }
                        else -> {
                            val mime = if (mimeTypes.size == 1) mimeTypes.first() else "*/*"
                            singleFileLauncher.launch(mime)
                        }
                    }
                }.onFailure {
                    pendingFileReq = null
                    res.completeSafe(prompt.dismiss())
                }
                return res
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

        val wasAlreadyOpen = session.isOpen
        if (!wasAlreadyOpen) {
            session.open(runtime)
        }
        GeckoCookieBridge.attachToSession(session)
        runCatching { session.setPriorityHint(GeckoSession.PRIORITY_HIGH) }
        session.setActive(true)
        session.setFocused(true)
        latestAttach(session)
        if (!wasAlreadyOpen) {
            val savedState = GeckoEngineController.lastSavedSessionState
            if (savedState != null) {
                runCatching { session.restoreState(savedState) }
                    .onFailure { session.loadUri(initialUrl) }
            } else {
                session.loadUri(initialUrl)
            }
        }

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    runCatching { session.flushSessionState() }
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (session.isOpen) {
                        runCatching { session.setPriorityHint(GeckoSession.PRIORITY_HIGH) }
                        session.setActive(true)
                        session.setFocused(true)
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            runCatching { session.flushSessionState() }
            pendingFileReq?.let { prev -> prev.result.completeSafe(prev.prompt.dismiss()) }
            pendingFileReq = null
            pendingMedia?.callback?.let { runCatching { it.reject() } }
            pendingMedia = null
            pendingAndroidCallback?.reject()
            pendingAndroidCallback = null
            latestDetach(session)
            // Keep the live GeckoSession retained across minimize/recomposition!
            // It is only closed explicitly when sessionEpoch changes or on Delete/crash.
        }
    }

    val bgColor = if (darkModeEnabled) AndroidColor.parseColor("#0B0F17") else AndroidColor.WHITE
    AndroidView(
        modifier = modifier
            .fillMaxSize()
            .testTag("jz_geckoview"),
        factory = { ctx ->
            GeckoView(ctx).apply {
                isFocusable = true
                isFocusableInTouchMode = true
                setBackgroundColor(bgColor)
                coverUntilFirstPaint(bgColor)
                setSession(session)
            }
        },
        update = { gv ->
            gv.setBackgroundColor(bgColor)
            if (gv.session !== session) {
                gv.coverUntilFirstPaint(bgColor)
                gv.setSession(session)
            }
        },
        onRelease = { gv ->
            runCatching { gv.releaseSession() }
        }
    )

    GeckoPromptHost(
        activePrompt = activePrompt,
        onDismissed = { activePrompt = null }
    )

    contextMenuTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { contextMenuTarget = null },
            title = {
                Text(
                    text = target.title ?: (target.linkUri ?: target.imageUri ?: "Options"),
                    maxLines = 2
                )
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (target.linkUri != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable {
                                    contextMenuTarget = null
                                    session.loadUri(target.linkUri)
                                }
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Open Link", style = MaterialTheme.typography.bodyLarge)
                        }
                        HorizontalDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable {
                                    contextMenuTarget = null
                                    onCopyText("Link", target.linkUri)
                                }
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Copy Link Address", style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    if (target.imageUri != null) {
                        if (target.linkUri != null) HorizontalDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable {
                                    contextMenuTarget = null
                                    session.loadUri(target.imageUri)
                                }
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("View Image", style = MaterialTheme.typography.bodyLarge)
                        }
                        HorizontalDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable {
                                    contextMenuTarget = null
                                    onCopyText("Image URL", target.imageUri)
                                }
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Copy Image Link", style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { contextMenuTarget = null }) {
                    Text("Close")
                }
            }
        )
    }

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
