package com.example.engine

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.MimeTypeMap
import android.webkit.WebResourceResponse
import com.example.model.ExtensionContentRule
import com.example.model.ExtensionImportResult
import com.example.model.InstalledExtension
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

data class LoadedExtensionBundle(
    val meta: InstalledExtension,
    val rules: List<ExtensionContentRule>,
    val jsTexts: Map<String, String>,
    val cssTexts: Map<String, String>,
    val manifestJson: String,
    val localeJson: String,
    val backgroundCode: String
)

class JzWebExtensionBridge(
    private val context: Context,
    private val bridgeSource: String, // "main" | "bg" | "popup"
    private val onOpenTab: (String) -> Unit,
    private val onRouteMessage: (source: String, extId: String, reqId: String, msgJson: String) -> Unit,
    private val onRouteReply: (reqId: String, replyJson: String) -> Unit,
    private val onDeliverFetchResult: (targetSource: String, fetchReqId: String, payloadJson: String) -> Unit,
    private val onExecuteScriptInMain: (extId: String, code: String) -> Unit,
    private val onReadCookiesHeader: () -> String
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    private fun prefsFor(extId: String) =
        context.getSharedPreferences(
            "jz_ext_store_${extId.replace(Regex("[^A-Za-z0-9_-]"), "_")}",
            Context.MODE_PRIVATE
        )

    @JavascriptInterface
    fun getStorage(extId: String?, keysJson: String?): String {
        val safeId = extId?.takeIf { it.isNotBlank() } ?: return "{}"
        val allEntries = prefsFor(safeId).all
        val result = JSONObject()
        if (keysJson.isNullOrBlank() || keysJson == "null" || keysJson == "undefined") {
            allEntries.forEach { (k, v) -> result.put(k, JSONObject.wrap(v)) }
            return result.toString()
        }
        return runCatching {
            val trimmed = keysJson.trim()
            when {
                trimmed.startsWith("[") -> {
                    val arr = JSONArray(trimmed)
                    for (i in 0 until arr.length()) {
                        val k = arr.optString(i)
                        if (k.isNotBlank() && allEntries.containsKey(k)) {
                            result.put(k, JSONObject.wrap(allEntries[k]))
                        }
                    }
                }
                trimmed.startsWith("{") -> {
                    val defaults = JSONObject(trimmed)
                    val keys = defaults.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val value = if (allEntries.containsKey(k)) allEntries[k] else defaults.opt(k)
                        result.put(k, JSONObject.wrap(value))
                    }
                }
                else -> {
                    val k = trimmed.removeSurrounding("\"")
                    if (k.isNotBlank() && allEntries.containsKey(k)) {
                        result.put(k, JSONObject.wrap(allEntries[k]))
                    }
                }
            }
            result.toString()
        }.getOrDefault("{}")
    }

    @JavascriptInterface
    fun setStorage(extId: String?, itemsJson: String?) {
        val safeId = extId?.takeIf { it.isNotBlank() } ?: return
        if (itemsJson.isNullOrBlank()) return
        runCatching {
            val obj = JSONObject(itemsJson)
            val editor = prefsFor(safeId).edit()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.opt(k)
                when (v) {
                    null, JSONObject.NULL -> editor.remove(k)
                    is Boolean -> editor.putBoolean(k, v)
                    is Int -> editor.putInt(k, v)
                    is Long -> editor.putLong(k, v)
                    is Float -> editor.putFloat(k, v)
                    is Double -> editor.putFloat(k, v.toFloat())
                    else -> editor.putString(k, v.toString())
                }
            }
            editor.apply()
        }
    }

    @JavascriptInterface
    fun removeStorage(extId: String?, keysJson: String?) {
        val safeId = extId?.takeIf { it.isNotBlank() } ?: return
        if (keysJson.isNullOrBlank()) return
        runCatching {
            val editor = prefsFor(safeId).edit()
            val trimmed = keysJson.trim()
            if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                for (i in 0 until arr.length()) {
                    val k = arr.optString(i)
                    if (k.isNotBlank()) editor.remove(k)
                }
            } else {
                editor.remove(trimmed.removeSurrounding("\""))
            }
            editor.apply()
        }
    }

    @JavascriptInterface
    fun clearStorage(extId: String?) {
        val safeId = extId?.takeIf { it.isNotBlank() } ?: return
        prefsFor(safeId).edit().clear().apply()
    }

    @JavascriptInterface
    fun openTab(url: String?) {
        val target = url?.trim().orEmpty()
        if (target.startsWith("http://") || target.startsWith("https://")) {
            mainHandler.post { onOpenTab(target) }
        }
    }

    @JavascriptInterface
    fun sendRuntimeMessage(extId: String?, reqId: String?, msgJson: String?) {
        val safeId = extId?.takeIf { it.isNotBlank() } ?: return
        val safeReq = reqId?.takeIf { it.isNotBlank() } ?: return
        val safeMsg = msgJson ?: "{}"
        mainHandler.post {
            onRouteMessage(bridgeSource, safeId, safeReq, safeMsg)
        }
    }

    @JavascriptInterface
    fun sendRuntimeReply(reqId: String?, replyJson: String?) {
        val safeReq = reqId?.takeIf { it.isNotBlank() } ?: return
        val safeReply = replyJson ?: "null"
        mainHandler.post {
            onRouteReply(safeReq, safeReply)
        }
    }

    @JavascriptInterface
    fun readExtFile(extId: String?, relativePath: String?): String {
        val safeId = extId?.takeIf { it.isNotBlank() } ?: return ""
        val rel = relativePath?.trim()?.trimStart('/')?.takeIf { it.isNotBlank() } ?: return ""
        return ExtensionManager.readExtensionFileText(context, safeId, rel).orEmpty()
    }

    @JavascriptInterface
    fun executeCodeInTab(extId: String?, code: String?) {
        val safeId = extId?.takeIf { it.isNotBlank() } ?: return
        val js = code?.takeIf { it.isNotBlank() } ?: return
        mainHandler.post { onExecuteScriptInMain(safeId, js) }
    }

    @JavascriptInterface
    fun executeFileInTab(extId: String?, relativePath: String?) {
        val safeId = extId?.takeIf { it.isNotBlank() } ?: return
        val rel = relativePath?.trim()?.trimStart('/')?.takeIf { it.isNotBlank() } ?: return
        val wrapped = ExtensionManager.wrapScriptFileForExtension(context, safeId, rel) ?: return
        mainHandler.post { onExecuteScriptInMain(safeId, wrapped) }
    }

    @JavascriptInterface
    fun extFetchAsync(fetchReqId: String?, url: String?, optionsJson: String?) {
        val safeReq = fetchReqId?.takeIf { it.isNotBlank() } ?: return
        val cleanUrl = url?.trim().orEmpty()
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            val err = JSONObject().apply {
                put("ok", false)
                put("status", 0)
                put("error", "Invalid URL")
            }.toString()
            mainHandler.post { onDeliverFetchResult(bridgeSource, safeReq, err) }
            return
        }

        val opts = runCatching {
            if (optionsJson.isNullOrBlank()) JSONObject() else JSONObject(optionsJson)
        }.getOrDefault(JSONObject())
        val method = opts.optString("method", "GET").uppercase()
        val headersObj = opts.optJSONObject("headers")
        val bodyStr = if (opts.has("body") && !opts.isNull("body")) opts.optString("body") else null
        val contentType = headersObj?.optString("Content-Type")
            ?: headersObj?.optString("content-type")
            ?: "application/json; charset=utf-8"

        val reqBuilder = Request.Builder().url(cleanUrl)
        if (headersObj != null) {
            val keys = headersObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = headersObj.optString(k)
                if (v.isNotEmpty()) reqBuilder.header(k, v)
            }
        }
        val reqBody = when (method) {
            "GET", "HEAD" -> null
            else -> (bodyStr ?: "").toRequestBody(contentType.toMediaTypeOrNull())
        }
        reqBuilder.method(method, reqBody)

        ExtensionManager.extHttpClient.newCall(reqBuilder.build()).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                val err = JSONObject().apply {
                    put("ok", false)
                    put("status", 0)
                    put("error", e.message ?: "Network error")
                }.toString()
                mainHandler.post { onDeliverFetchResult(bridgeSource, safeReq, err) }
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    val bytes = runCatching { res.body?.bytes() ?: ByteArray(0) }.getOrDefault(ByteArray(0))
                    val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                    val mime = res.header("Content-Type") ?: "application/octet-stream"
                    val outHeaders = JSONObject()
                    for (i in 0 until res.headers.size) {
                        outHeaders.put(res.headers.name(i).lowercase(), res.headers.value(i))
                    }
                    val payload = JSONObject().apply {
                        put("ok", res.isSuccessful)
                        put("status", res.code)
                        put("statusText", res.message)
                        put("url", res.request.url.toString())
                        put("contentType", mime)
                        put("headers", outHeaders)
                        put("bodyBase64", b64)
                    }.toString()
                    mainHandler.post { onDeliverFetchResult(bridgeSource, safeReq, payload) }
                }
            }
        })
    }

    @JavascriptInterface
    fun getActiveCookies(): String = onReadCookiesHeader()
}

object ExtensionManager {

    private const val EXT_ROOT_DIR = "extensions"
    private const val INDEX_FILE = "index.json"
    private const val MAX_UNCOMPRESSED_BYTES = 45L * 1024L * 1024L
    const val EXT_ASSET_HOST = "appassets.androidplatform.net"
    const val EXT_ASSET_PREFIX = "/__jz_ext__/"

    val extHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    @Volatile
    private var loadedCache: List<LoadedExtensionBundle> = emptyList()

    @Volatile
    private var cacheInitialized: Boolean = false

    private fun rootDir(context: Context): File =
        File(context.filesDir, EXT_ROOT_DIR).apply { mkdirs() }

    private fun indexFile(context: Context): File =
        File(rootDir(context), INDEX_FILE)

    fun loadExtensions(context: Context): List<InstalledExtension> {
        val list = readIndexFromDisk(context)
        refreshCache(context, list)
        return list
    }

    suspend fun installFromZipUri(context: Context, uri: Uri): ExtensionImportResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val displayName = resolveFileName(context, uri)
                val inputStream = context.contentResolver.openInputStream(uri)
                    ?: return@withContext ExtensionImportResult.Error("Could not read selected ZIP file.")
                inputStream.use { stream ->
                    installFromZipStream(context, stream, displayName)
                }
            }.getOrElse { err ->
                ExtensionImportResult.Error(err.message ?: "Invalid extension ZIP package.")
            }
        }

    fun installFromZipStream(
        context: Context,
        inputStream: InputStream,
        zipDisplayName: String = "Extension"
    ): ExtensionImportResult {
        val extId = "ext_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val stagingDir = File(rootDir(context), "_tmp_$extId").apply {
            deleteRecursively()
            mkdirs()
        }

        try {
            var totalBytes = 0L
            var entryCount = 0
            ZipInputStream(inputStream.buffered()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val cleanName = entry.name.replace("\\", "/").trimStart('/')
                    if (cleanName.isNotEmpty() && !cleanName.startsWith("__MACOSX/")) {
                        val dest = File(stagingDir, cleanName)
                        val canonicalRoot = stagingDir.canonicalPath + File.separator
                        val canonicalDest = dest.canonicalPath
                        if (!canonicalDest.startsWith(canonicalRoot) && canonicalDest != stagingDir.canonicalPath) {
                            throw SecurityException("Unsafe path inside ZIP archive")
                        }
                        if (entry.isDirectory) {
                            dest.mkdirs()
                        } else {
                            dest.parentFile?.mkdirs()
                            val buffer = ByteArray(8192)
                            dest.outputStream().use { out ->
                                while (true) {
                                    val read = zis.read(buffer)
                                    if (read <= 0) break
                                    totalBytes += read
                                    if (totalBytes > MAX_UNCOMPRESSED_BYTES) {
                                        throw IllegalStateException("ZIP extension exceeds 45 MB limit")
                                    }
                                    out.write(buffer, 0, read)
                                }
                            }
                            entryCount++
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            if (entryCount == 0) {
                stagingDir.deleteRecursively()
                return ExtensionImportResult.Error("ZIP archive is empty.")
            }

            val extContentRoot = locateExtensionRoot(stagingDir)
            val manifestFile = File(extContentRoot, "manifest.json")

            val parsedManifest: JSONObject = if (manifestFile.exists()) {
                JSONObject(manifestFile.readText(Charsets.UTF_8))
            } else {
                val jsFiles = extContentRoot.walkTopDown()
                    .filter { it.isFile && it.extension.equals("js", ignoreCase = true) }
                    .map { it.relativeTo(extContentRoot).path.replace("\\", "/") }
                    .toList()
                val cssFiles = extContentRoot.walkTopDown()
                    .filter { it.isFile && it.extension.equals("css", ignoreCase = true) }
                    .map { it.relativeTo(extContentRoot).path.replace("\\", "/") }
                    .toList()
                if (jsFiles.isEmpty() && cssFiles.isEmpty()) {
                    stagingDir.deleteRecursively()
                    return ExtensionImportResult.Error("No manifest.json or .js/.css scripts found in ZIP.")
                }
                val fallbackName = zipDisplayName
                    .removeSuffix(".zip")
                    .removeSuffix(".crx")
                    .ifBlank { "Custom Script Extension" }
                JSONObject().apply {
                    put("manifest_version", 3)
                    put("name", fallbackName)
                    put("version", "1.0")
                    put("description", "User script extension imported from ZIP")
                    put("content_scripts", JSONArray().apply {
                        put(JSONObject().apply {
                            put("matches", JSONArray().apply { put("<all_urls>") })
                            put("js", JSONArray(jsFiles))
                            put("css", JSONArray(cssFiles))
                            put("run_at", "document_idle")
                            put("all_frames", true)
                        })
                    })
                }.also { generated ->
                    manifestFile.writeText(generated.toString(2), Charsets.UTF_8)
                }
            }

            val finalDir = File(rootDir(context), extId).apply { deleteRecursively() }
            if (extContentRoot == stagingDir) {
                if (!stagingDir.renameTo(finalDir)) {
                    stagingDir.copyRecursively(finalDir, overwrite = true)
                    stagingDir.deleteRecursively()
                }
            } else {
                extContentRoot.copyRecursively(finalDir, overwrite = true)
                stagingDir.deleteRecursively()
            }

            val locales = loadLocaleMessages(finalDir, parsedManifest.optString("default_locale", "en"))
            val rawName = parsedManifest.optString("name", zipDisplayName.removeSuffix(".zip")).ifBlank { "Extension" }
            val resolvedName = resolveMessageToken(rawName, locales)
                .ifBlank { zipDisplayName.removeSuffix(".zip").ifBlank { "Extension" } }
            val resolvedDesc = resolveMessageToken(parsedManifest.optString("description", ""), locales)
            val version = parsedManifest.optString("version", "1.0").ifBlank { "1.0" }
            val manifestVersion = parsedManifest.optInt("manifest_version", 3)

            val popupPath = parsedManifest.optJSONObject("action")?.optString("default_popup")?.takeIf { it.isNotBlank() }
                ?: parsedManifest.optJSONObject("browser_action")?.optString("default_popup")?.takeIf { it.isNotBlank() }
                ?: parsedManifest.optJSONObject("page_action")?.optString("default_popup")?.takeIf { it.isNotBlank() }

            val bgScripts = parseBackgroundScripts(parsedManifest)
            val rules = parseContentRules(parsedManifest)
            val matchesSummary = rules.flatMap { it.matches }.distinct().take(4)

            val installed = InstalledExtension(
                id = extId,
                name = resolvedName,
                version = version,
                description = resolvedDesc,
                enabled = true,
                manifestVersion = manifestVersion,
                folderName = extId,
                popupPath = popupPath?.trimStart('/'),
                backgroundScriptPath = bgScripts.firstOrNull(),
                backgroundScripts = bgScripts,
                contentScriptsCount = rules.sumOf { it.jsFiles.size + it.cssFiles.size },
                matchesSummary = matchesSummary
            )

            val updatedList = listOf(installed) + readIndexFromDisk(context)
            writeIndexToDisk(context, updatedList)
            refreshCache(context, updatedList)

            return ExtensionImportResult.Success(installed)
        } catch (t: Throwable) {
            stagingDir.deleteRecursively()
            return ExtensionImportResult.Error(t.message ?: "Failed to install ZIP extension.")
        }
    }

    fun setExtensionEnabled(context: Context, id: String, enabled: Boolean): List<InstalledExtension> {
        val updated = readIndexFromDisk(context).map {
            if (it.id == id) it.copy(enabled = enabled) else it
        }
        writeIndexToDisk(context, updated)
        refreshCache(context, updated)
        return updated
    }

    fun removeExtension(context: Context, id: String): List<InstalledExtension> {
        val current = readIndexFromDisk(context)
        val target = current.firstOrNull { it.id == id }
        val updated = current.filterNot { it.id == id }
        writeIndexToDisk(context, updated)
        if (target != null) {
            File(rootDir(context), target.folderName).deleteRecursively()
        }
        context.getSharedPreferences(
            "jz_ext_store_${id.replace(Regex("[^A-Za-z0-9_-]"), "_")}",
            Context.MODE_PRIVATE
        ).edit().clear().apply()
        refreshCache(context, updated)
        return updated
    }

    fun readExtensionFileText(context: Context, extId: String, relativePath: String): String? {
        val extDir = File(rootDir(context), extId)
        if (!extDir.exists()) return null
        val target = File(extDir, relativePath.trimStart('/'))
        val canonicalRoot = extDir.canonicalPath + File.separator
        if (!target.canonicalPath.startsWith(canonicalRoot) || !target.isFile) return null
        return runCatching { target.readText(Charsets.UTF_8) }.getOrNull()
    }

    fun getExtensionDirectory(context: Context, folderName: String): File =
        File(rootDir(context), folderName)

    /**
     * Serves chrome.runtime.getURL(...) assets (https://appassets.androidplatform.net/__jz_ext__/<extId>/<path>)
     */
    fun interceptExtensionAsset(context: Context, uri: Uri?): WebResourceResponse? {
        if (uri == null || uri.host != EXT_ASSET_HOST) return null
        val path = uri.path ?: return null
        if (!path.startsWith(EXT_ASSET_PREFIX)) return null
        val rest = path.removePrefix(EXT_ASSET_PREFIX)
        val slash = rest.indexOf('/')
        if (slash <= 0) return null
        val extId = rest.substring(0, slash)
        val relPath = rest.substring(slash + 1).trimStart('/')
        if (relPath.isEmpty()) return null

        val extDir = File(rootDir(context), extId)
        val target = File(extDir, relPath)
        val canonicalRoot = extDir.canonicalPath + File.separator
        if (!target.canonicalPath.startsWith(canonicalRoot) || !target.isFile) return null

        val ext = target.extension.lowercase()
        val mime = when (ext) {
            "js", "mjs" -> "application/javascript"
            "css" -> "text/css"
            "html", "htm" -> "text/html"
            "json" -> "application/json"
            "wasm" -> "application/wasm"
            "svg" -> "image/svg+xml"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        }
        val headers = mapOf(
            "Access-Control-Allow-Origin" to "*",
            "Access-Control-Allow-Methods" to "GET, POST, OPTIONS",
            "Access-Control-Allow-Headers" to "*"
        )
        return runCatching {
            WebResourceResponse(mime, "UTF-8", 200, "OK", headers, target.inputStream().buffered())
        }.getOrNull()
    }

    fun buildPopupPolyfillJs(context: Context, ext: InstalledExtension): String {
        val bundle = loadedCache.firstOrNull { it.meta.id == ext.id }
        val manifestJson = bundle?.manifestJson ?: (readExtensionFileText(context, ext.folderName, "manifest.json") ?: "{}")
        val localeJson = bundle?.localeJson ?: "{}"
        return buildChromeApiPolyfillJs(ext.id, manifestJson, localeJson, isBackground = false)
    }

    fun hasEnabledBackgroundExtensions(): Boolean =
        loadedCache.any { it.meta.enabled && it.backgroundCode.isNotBlank() }

    fun buildBackgroundHostHtml(): String {
        val bundles = loadedCache.filter { it.meta.enabled && it.backgroundCode.isNotBlank() }
        if (bundles.isEmpty()) return "<!DOCTYPE html><html><head></head><body></body></html>"
        val scriptsHtml = bundles.joinToString("\n") { bundle ->
            val wrapped = wrapScriptForExtension(
                extId = bundle.meta.id,
                manifestJson = bundle.manifestJson,
                localeJson = bundle.localeJson,
                rawJs = bundle.backgroundCode,
                isBackground = true
            )
            val safeQuoted = JSONObject.quote(wrapped).replace("</", "<\\/")
            "<script>(0,eval)($safeQuoted);</script>"
        }
        return "<!DOCTYPE html><html><head><meta charset='utf-8'></head><body>$scriptsHtml</body></html>"
    }

    fun wrapScriptFileForExtension(context: Context, extId: String, relativePath: String): String? {
        val raw = readExtensionFileText(context, extId, relativePath) ?: return null
        val bundle = loadedCache.firstOrNull { it.meta.id == extId }
        val manifestJson = bundle?.manifestJson ?: (readExtensionFileText(context, extId, "manifest.json") ?: "{}")
        val localeJson = bundle?.localeJson ?: "{}"
        return wrapScriptForExtension(extId, manifestJson, localeJson, raw, isBackground = false)
    }

    /**
     * Generates a single document_start script registered via addDocumentStartJavaScript(setOf("*")).
     * Runs in BOTH the top frame AND every cross-origin iframe (including reCAPTCHA anchor/bframe!).
     * Zero disk reads: uses strictly in-memory loadedCache.
     */
    fun buildDocumentStartExtensionsJs(): String {
        val bundles = loadedCache.filter { it.meta.enabled }
        if (bundles.isEmpty()) return ""
        val sb = StringBuilder()
        bundles.forEach { bundle ->
            bundle.rules.forEachIndexed { idx, rule ->
                val jsBody = rule.jsFiles.mapNotNull { bundle.jsTexts[it] }.joinToString(";\n")
                val cssBody = rule.cssFiles.mapNotNull { bundle.cssTexts[it] }.joinToString("\n")
                if (jsBody.isBlank() && cssBody.isBlank()) return@forEachIndexed

                val matchArr = JSONArray(rule.matches).toString()
                val excludeArr = JSONArray(rule.excludeMatches).toString()
                val allFramesJs = if (rule.allFrames) "true" else "false"
                val runAtJs = JSONObject.quote(rule.runAt)
                val styleIdJs = JSONObject.quote("jz_ext_css_${bundle.meta.id}_$idx")
                val cssQuoted = JSONObject.quote(cssBody)
                val runFlagJs = JSONObject.quote("__jz_ext_frame_${bundle.meta.id}_$idx")
                val spaFlagJs = JSONObject.quote("__jz_ext_spa_${bundle.meta.id}_$idx")
                val wrappedJs = if (jsBody.isNotBlank()) {
                    wrapScriptForExtension(
                        extId = bundle.meta.id,
                        manifestJson = bundle.manifestJson,
                        localeJson = bundle.localeJson,
                        rawJs = jsBody,
                        isBackground = false
                    )
                } else ""

                sb.append(
                    """
                    (function(){
                      try {
                        var isTop = (window.top === window.self);
                        if (!$allFramesJs && !isTop) return;
                        if (!${buildJsUrlMatcherExpr(matchArr, excludeArr)}) return;
                        if (window[$runFlagJs]) return;
                        window[$runFlagJs] = true;
                        if (isTop) window[$spaFlagJs] = window.location.href;
                        var injectCss = function() {
                          var c = $cssQuoted;
                          if (!c) return;
                          try {
                            if (!document.getElementById($styleIdJs)) {
                              var st = document.createElement('style');
                              st.id = $styleIdJs;
                              st.textContent = c;
                              (document.head || document.documentElement).appendChild(st);
                            }
                          } catch(e) {}
                        };
                        var runUserScript = function() {
                          injectCss();
                          $wrappedJs
                        };
                        var phase = $runAtJs;
                        if (phase === 'document_start') {
                          runUserScript();
                        } else if (phase === 'document_end') {
                          if (document.readyState !== 'loading') {
                            runUserScript();
                          } else {
                            document.addEventListener('DOMContentLoaded', runUserScript, { once: true });
                          }
                        } else {
                          if (document.readyState === 'complete') {
                            setTimeout(runUserScript, 25);
                          } else {
                            var done = false;
                            var fire = function() {
                              if (done) return;
                              done = true;
                              setTimeout(runUserScript, 25);
                            };
                            document.addEventListener('DOMContentLoaded', function() { setTimeout(fire, 120); }, { once: true });
                            window.addEventListener('load', fire, { once: true });
                          }
                        }
                      } catch(e) {}
                    })();
                    """.trimIndent()
                ).append('\n')
            }
        }
        return sb.toString()
    }

    /**
     * Fallback / SPA re-evaluation for top-frame URL transitions or freshly enabled extensions.
     * Uses only in-memory cache (0 disk I/O).
     */
    fun buildTopFrameSpaExtensionsJs(url: String?): String {
        if (!cacheInitialized || url.isNullOrBlank()) return ""
        if (!url.startsWith("http://") && !url.startsWith("https://")) return ""
        val bundles = loadedCache.filter { it.meta.enabled }
        if (bundles.isEmpty()) return ""
        val sb = StringBuilder()
        bundles.forEach { bundle ->
            bundle.rules.forEachIndexed { idx, rule ->
                if (!ruleMatchesUrl(rule, url)) return@forEachIndexed
                val cssBody = rule.cssFiles.mapNotNull { bundle.cssTexts[it] }.joinToString("\n")
                val jsBody = rule.jsFiles.mapNotNull { bundle.jsTexts[it] }.joinToString(";\n")
                if (cssBody.isBlank() && jsBody.isBlank()) return@forEachIndexed

                val styleIdJs = JSONObject.quote("jz_ext_css_${bundle.meta.id}_$idx")
                val cssQuoted = JSONObject.quote(cssBody)
                val spaFlagJs = JSONObject.quote("__jz_ext_spa_${bundle.meta.id}_$idx")
                val wrapped = if (jsBody.isNotBlank()) {
                    wrapScriptForExtension(
                        extId = bundle.meta.id,
                        manifestJson = bundle.manifestJson,
                        localeJson = bundle.localeJson,
                        rawJs = jsBody,
                        isBackground = false
                    )
                } else ""

                sb.append(
                    """
                    (function(){
                      try {
                        if (window[$spaFlagJs] === window.location.href) return;
                        window[$spaFlagJs] = window.location.href;
                        var c = $cssQuoted;
                        if (c && !document.getElementById($styleIdJs)) {
                          var st = document.createElement('style');
                          st.id = $styleIdJs;
                          st.textContent = c;
                          (document.head || document.documentElement).appendChild(st);
                        }
                        $wrapped
                      } catch(e) {}
                    })();
                    """.trimIndent()
                ).append('\n')
            }
        }
        return sb.toString()
    }

    fun wrapScriptForExtension(
        extId: String,
        manifestJson: String,
        localeJson: String,
        rawJs: String,
        isBackground: Boolean = false
    ): String {
        val polyfill = buildChromeApiPolyfillJs(extId, manifestJson, localeJson, isBackground)
        return """
            (function() {
              try {
                $polyfill
                const fetch = __jzExtFetch;
                $rawJs
              } catch (err) {
                try { console.error('[JZ Ext $extId]', err); } catch (e) {}
              }
            })();
        """.trimIndent()
    }

    private fun buildChromeApiPolyfillJs(
        extId: String,
        manifestJson: String,
        localeJson: String,
        isBackground: Boolean
    ): String {
        val extIdJs = JSONObject.quote(extId)
        val safeManifest = runCatching { JSONObject(manifestJson).toString() }.getOrDefault("{}")
        val safeLocale = runCatching { JSONObject(localeJson).toString() }.getOrDefault("{}")
        val assetBaseJs = JSONObject.quote("https://$EXT_ASSET_HOST$EXT_ASSET_PREFIX$extId/")
        val bgFlag = if (isBackground) "true" else "false"
        return """
            var __jzExtId = $extIdJs;
            var __jzManifest = $safeManifest;
            var __jzLocales = $safeLocale;
            var __jzAssetBase = $assetBaseJs;
            var __jzIsBg = $bgFlag;
            window.__jzExtListeners = window.__jzExtListeners || {};
            window.__jzExtListeners[__jzExtId] = window.__jzExtListeners[__jzExtId] || [];
            window.__jzPendingReplies = window.__jzPendingReplies || {};
            window.__jzPendingFetches = window.__jzPendingFetches || {};
            window.__jzReqSeq = window.__jzReqSeq || 1;
            window.__jzNativeFetch = window.__jzNativeFetch || window.fetch.bind(window);

            window.__jzDeliverFetchResult = window.__jzDeliverFetchResult || function(fetchReqId, payloadJson) {
              var entry = window.__jzPendingFetches && window.__jzPendingFetches[fetchReqId];
              if (!entry) return;
              delete window.__jzPendingFetches[fetchReqId];
              try {
                var p = JSON.parse(payloadJson || '{}');
                if (p.error && !p.status) {
                  entry.reject(new TypeError(p.error));
                  return;
                }
                var binStr = p.bodyBase64 ? atob(p.bodyBase64) : '';
                var bytes = new Uint8Array(binStr.length);
                for (var i = 0; i < binStr.length; i++) bytes[i] = binStr.charCodeAt(i);
                var hdrMap = p.headers || {};
                var resp = {
                  ok: !!p.ok,
                  status: p.status || 0,
                  statusText: p.statusText || '',
                  url: p.url || '',
                  headers: {
                    get: function(name) { return hdrMap[String(name || '').toLowerCase()] || null; },
                    has: function(name) { return String(name || '').toLowerCase() in hdrMap; }
                  },
                  arrayBuffer: function() { return Promise.resolve(bytes.buffer.slice(0)); },
                  blob: function() { return Promise.resolve(new Blob([bytes], { type: p.contentType || 'application/octet-stream' })); },
                  text: function() {
                    try { return Promise.resolve(new TextDecoder('utf-8').decode(bytes)); }
                    catch (e) { return Promise.resolve(binStr); }
                  },
                  json: function() {
                    return resp.text().then(function(t) { return JSON.parse(t); });
                  },
                  clone: function() { return resp; }
                };
                entry.resolve(resp);
              } catch (err) {
                entry.reject(err);
              }
            };

            window.__jzDeliverRuntimeReply = window.__jzDeliverRuntimeReply || function(reqId, replyJson) {
              var entry = window.__jzPendingReplies && window.__jzPendingReplies[reqId];
              if (!entry) return;
              delete window.__jzPendingReplies[reqId];
              var parsed;
              try { parsed = (replyJson && replyJson !== 'undefined') ? JSON.parse(replyJson) : undefined; } catch (e) { parsed = undefined; }
              if (typeof entry.cb === 'function') { try { entry.cb(parsed); } catch (e) {} }
              entry.resolve(parsed);
            };

            window.__jzDispatchExtMessage = window.__jzDispatchExtMessage || function(targetExtId, reqId, msgJson) {
              try {
                var arr = (window.__jzExtListeners && window.__jzExtListeners[targetExtId]) || [];
                var parsed = (typeof msgJson === 'string') ? JSON.parse(msgJson) : msgJson;
                var sender = { id: targetExtId, url: window.location.href };
                var responded = false;
                var sendResponse = function(reply) {
                  if (responded) return;
                  responded = true;
                  if (reqId && window.JzExtBridge && window.JzExtBridge.sendRuntimeReply) {
                    window.JzExtBridge.sendRuntimeReply(reqId, JSON.stringify(reply === undefined ? null : reply));
                  }
                };
                var keepAsync = false;
                for (var i = 0; i < arr.length; i++) {
                  try {
                    var res = arr[i](parsed, sender, sendResponse);
                    if (res === true) keepAsync = true;
                    else if (res && typeof res.then === 'function') {
                      keepAsync = true;
                      res.then(sendResponse).catch(function() { sendResponse(null); });
                    }
                  } catch (e) {}
                }
                if (!keepAsync && !responded && reqId && arr.length > 0 && window.JzExtBridge && window.JzExtBridge.sendRuntimeReply) {
                  // Allow synchronous completion if listener didn't return true
                  setTimeout(function() {
                    if (!responded) sendResponse(undefined);
                  }, 15);
                }
              } catch (e) {}
            };

            var __jzExtFetch = function(input, init) {
              var targetUrl = (typeof input === 'string') ? input : (input && input.url ? input.url : String(input || ''));
              if (/^https?:\/\//i.test(targetUrl) && targetUrl.indexOf('appassets.androidplatform.net') < 0 && window.JzExtBridge && window.JzExtBridge.extFetchAsync) {
                return new Promise(function(resolve, reject) {
                  var fid = 'f_' + (++window.__jzReqSeq) + '_' + Date.now();
                  window.__jzPendingFetches[fid] = { resolve: resolve, reject: reject };
                  var opts = {};
                  if (init) {
                    if (init.method) opts.method = init.method;
                    if (init.headers) {
                      var h = {};
                      if (init.headers.forEach) {
                        init.headers.forEach(function(v, k) { h[k] = v; });
                      } else {
                        h = Object.assign({}, init.headers);
                      }
                      opts.headers = h;
                    }
                    if (init.body !== undefined && init.body !== null) {
                      opts.body = (typeof init.body === 'string') ? init.body : String(init.body);
                    }
                  }
                  window.JzExtBridge.extFetchAsync(fid, targetUrl, JSON.stringify(opts));
                });
              }
              return window.__jzNativeFetch(input, init);
            };

            var importScripts = function() {
              if (!window.JzExtBridge || !window.JzExtBridge.readExtFile) return;
              for (var i = 0; i < arguments.length; i++) {
                var p = String(arguments[i] || '').replace(/^\/+/, '');
                var src = window.JzExtBridge.readExtFile(__jzExtId, p);
                if (src) {
                  try { (0, eval)(src); } catch (e) {}
                }
              }
            };
            if (__jzIsBg) { window.importScripts = importScripts; }

            var __jzStorageArea = {
              get: function(keys, cb) {
                var keyStr = (keys === undefined || keys === null) ? '' : (typeof keys === 'string' ? keys : JSON.stringify(keys));
                var raw = (window.JzExtBridge && window.JzExtBridge.getStorage)
                  ? window.JzExtBridge.getStorage(__jzExtId, keyStr) : '{}';
                var obj = {};
                try { obj = JSON.parse(raw || '{}'); } catch (e) {}
                if (typeof cb === 'function') { try { cb(obj); } catch (e) {} }
                return Promise.resolve(obj);
              },
              set: function(items, cb) {
                if (window.JzExtBridge && window.JzExtBridge.setStorage) {
                  window.JzExtBridge.setStorage(__jzExtId, JSON.stringify(items || {}));
                }
                if (typeof cb === 'function') { try { cb(); } catch (e) {} }
                return Promise.resolve();
              },
              remove: function(keys, cb) {
                var keyStr = (typeof keys === 'string') ? keys : JSON.stringify(keys || []);
                if (window.JzExtBridge && window.JzExtBridge.removeStorage) {
                  window.JzExtBridge.removeStorage(__jzExtId, keyStr);
                }
                if (typeof cb === 'function') { try { cb(); } catch (e) {} }
                return Promise.resolve();
              },
              clear: function(cb) {
                if (window.JzExtBridge && window.JzExtBridge.clearStorage) {
                  window.JzExtBridge.clearStorage(__jzExtId);
                }
                if (typeof cb === 'function') { try { cb(); } catch (e) {} }
                return Promise.resolve();
              }
            };

            var __jzSendMessage = function(msg, cb) {
              return new Promise(function(resolve) {
                var reqId = 'm_' + (++window.__jzReqSeq) + '_' + Date.now();
                window.__jzPendingReplies[reqId] = { resolve: resolve, cb: cb };
                if (window.JzExtBridge && window.JzExtBridge.sendRuntimeMessage) {
                  window.JzExtBridge.sendRuntimeMessage(__jzExtId, reqId, JSON.stringify(msg === undefined ? null : msg));
                } else {
                  setTimeout(function() { window.__jzDeliverRuntimeReply(reqId, 'undefined'); }, 0);
                }
                setTimeout(function() {
                  if (window.__jzPendingReplies[reqId]) {
                    window.__jzDeliverRuntimeReply(reqId, 'undefined');
                  }
                }, 25000);
              });
            };

            var __jzChromeShim = {
              runtime: {
                id: __jzExtId,
                getManifest: function() { return __jzManifest; },
                getURL: function(p) { return __jzAssetBase + String(p || '').replace(/^\/+/, ''); },
                sendMessage: function(extOrMsg, msgOrCb, maybeCb) {
                  var msg = (typeof extOrMsg === 'string') ? msgOrCb : extOrMsg;
                  var cb = (typeof extOrMsg === 'string') ? maybeCb : msgOrCb;
                  return __jzSendMessage(msg, cb);
                },
                onMessage: {
                  addListener: function(fn) {
                    if (typeof fn === 'function') window.__jzExtListeners[__jzExtId].push(fn);
                  },
                  removeListener: function(fn) {
                    var arr = window.__jzExtListeners[__jzExtId] || [];
                    var idx = arr.indexOf(fn);
                    if (idx >= 0) arr.splice(idx, 1);
                  },
                  hasListener: function(fn) {
                    return (window.__jzExtListeners[__jzExtId] || []).indexOf(fn) >= 0;
                  }
                },
                onInstalled: { addListener: function() {}, removeListener: function() {} },
                onStartup: { addListener: function() {}, removeListener: function() {} },
                connect: function() {
                  return { postMessage: function(){}, onMessage: { addListener: function(){}, removeListener: function(){} }, onDisconnect: { addListener: function(){} }, disconnect: function(){} };
                },
                lastError: null
              },
              extension: {
                getURL: function(p) { return __jzAssetBase + String(p || '').replace(/^\/+/, ''); }
              },
              storage: {
                local: __jzStorageArea,
                sync: __jzStorageArea,
                session: __jzStorageArea,
                onChanged: { addListener: function() {}, removeListener: function() {} }
              },
              tabs: {
                query: function(q, cb) {
                  var tabs = [{ id: 1, index: 0, active: true, url: window.location.href, title: document.title || '' }];
                  if (typeof cb === 'function') { try { cb(tabs); } catch (e) {} }
                  return Promise.resolve(tabs);
                },
                create: function(opts, cb) {
                  if (opts && opts.url && window.JzExtBridge && window.JzExtBridge.openTab) {
                    window.JzExtBridge.openTab(opts.url);
                  }
                  var tab = { id: 1, url: (opts && opts.url) || '' };
                  if (typeof cb === 'function') { try { cb(tab); } catch (e) {} }
                  return Promise.resolve(tab);
                },
                update: function(tabId, opts, cb) {
                  if (opts && opts.url && window.JzExtBridge && window.JzExtBridge.openTab) {
                    window.JzExtBridge.openTab(opts.url);
                  }
                  if (typeof cb === 'function') { try { cb({ id: 1 }); } catch (e) {} }
                  return Promise.resolve({ id: 1 });
                },
                sendMessage: function(tabId, msg, optsOrCb, maybeCb) {
                  var cb = (typeof optsOrCb === 'function') ? optsOrCb : maybeCb;
                  return __jzSendMessage(msg, cb);
                },
                executeScript: function(tabId, details, cb) {
                  var d = (typeof tabId === 'object') ? tabId : details;
                  if (d && window.JzExtBridge) {
                    if (d.code) window.JzExtBridge.executeCodeInTab(__jzExtId, String(d.code));
                    else if (d.file) window.JzExtBridge.executeFileInTab(__jzExtId, String(d.file));
                  }
                  if (typeof cb === 'function') { try { cb([]); } catch (e) {} }
                  return Promise.resolve([]);
                },
                onUpdated: { addListener: function() {}, removeListener: function() {} }
              },
              scripting: {
                executeScript: function(inj, cb) {
                  if (inj && window.JzExtBridge) {
                    if (typeof inj.func === 'function') {
                      var argsJson = JSON.stringify(inj.args || []);
                      var callCode = '(' + inj.func.toString() + ').apply(null, ' + argsJson + ');';
                      window.JzExtBridge.executeCodeInTab(__jzExtId, callCode);
                    }
                    if (Array.isArray(inj.files)) {
                      for (var i = 0; i < inj.files.length; i++) {
                        window.JzExtBridge.executeFileInTab(__jzExtId, String(inj.files[i]));
                      }
                    }
                  }
                  if (typeof cb === 'function') { try { cb([]); } catch (e) {} }
                  return Promise.resolve([]);
                }
              },
              alarms: {
                create: function() {},
                clear: function(n, cb) { if (typeof cb === 'function') cb(true); return Promise.resolve(true); },
                onAlarm: { addListener: function() {}, removeListener: function() {} }
              },
              permissions: {
                contains: function(p, cb) { if (typeof cb === 'function') cb(true); return Promise.resolve(true); },
                request: function(p, cb) { if (typeof cb === 'function') cb(true); return Promise.resolve(true); }
              },
              webRequest: {
                onBeforeRequest: { addListener: function() {}, removeListener: function() {} },
                onBeforeSendHeaders: { addListener: function() {}, removeListener: function() {} },
                onHeadersReceived: { addListener: function() {}, removeListener: function() {} }
              },
              declarativeNetRequest: {
                updateDynamicRules: function(o, cb) { if (typeof cb === 'function') cb(); return Promise.resolve(); }
              },
              action: {
                setBadgeText: function() { return Promise.resolve(); },
                setBadgeBackgroundColor: function() { return Promise.resolve(); },
                setIcon: function() { return Promise.resolve(); }
              },
              browserAction: {
                setBadgeText: function() {},
                setBadgeBackgroundColor: function() {},
                setIcon: function() {}
              },
              i18n: {
                getMessage: function(key) { return __jzLocales[key] || ''; },
                getUILanguage: function() { return navigator.language || 'en-US'; }
              }
            };
            var chrome = Object.assign({}, window.chrome || {}, __jzChromeShim);
            var browser = chrome;
        """.trimIndent()
    }

    private fun buildJsUrlMatcherExpr(matchesJsonArray: String, excludesJsonArray: String): String {
        return """
            (function(u, mList, eList) {
              function matchOne(pat, target) {
                if (!pat || !target) return false;
                if (pat === '<all_urls>' || pat === '*://*/*') return /^https?:\/\//i.test(target);
                var idx = pat.indexOf('://');
                if (idx <= 0) return false;
                var patScheme = pat.slice(0, idx).toLowerCase();
                var rest = pat.slice(idx + 3);
                var slash = rest.indexOf('/');
                var patHost = (slash >= 0 ? rest.slice(0, slash) : rest).toLowerCase();
                var patPath = slash >= 0 ? rest.slice(slash) : '/*';
                var urlObj;
                try { urlObj = new URL(target); } catch (e) { return false; }
                var uScheme = (urlObj.protocol || '').replace(':', '').toLowerCase();
                if (patScheme !== '*' && patScheme !== uScheme) return false;
                if (patScheme === '*' && uScheme !== 'http' && uScheme !== 'https') return false;
                var uHost = (urlObj.hostname || '').toLowerCase();
                if (patHost !== '*') {
                  if (patHost.indexOf('*.') === 0) {
                    var base = patHost.slice(2);
                    if (uHost !== base && !uHost.endsWith('.' + base)) return false;
                  } else if (uHost !== patHost) {
                    return false;
                  }
                }
                var uPath = (urlObj.pathname || '/') + (urlObj.search || '');
                var pathRegex = '^' + patPath.replace(/[.+?^${'$'}()|[\]\\]/g, '\\${'$'}&').replace(/\*/g, '.*') + '${'$'}';
                try { return new RegExp(pathRegex, 'i').test(uPath); } catch (e) { return false; }
              }
              for (var j = 0; j < eList.length; j++) { if (matchOne(eList[j], u)) return false; }
              for (var i = 0; i < mList.length; i++) { if (matchOne(mList[i], u)) return true; }
              return false;
            })(window.location.href, $matchesJsonArray, $excludesJsonArray)
        """.trimIndent()
    }

    fun ruleMatchesUrl(rule: ExtensionContentRule, url: String): Boolean {
        if (rule.excludeMatches.any { patternMatchesUrl(it, url) }) return false
        return rule.matches.any { patternMatchesUrl(it, url) }
    }

    fun patternMatchesUrl(pattern: String, url: String): Boolean {
        val cleanPattern = pattern.trim()
        if (cleanPattern.isEmpty()) return false
        if (cleanPattern == "<all_urls>") {
            return url.startsWith("http://", ignoreCase = true) ||
                url.startsWith("https://", ignoreCase = true)
        }
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        val urlScheme = uri.scheme?.lowercase().orEmpty()
        val urlHost = uri.host?.lowercase().orEmpty()
        val urlPath = (uri.rawPath ?: "/").ifEmpty { "/" } + (uri.rawQuery?.let { "?$it" } ?: "")

        val schemeSep = cleanPattern.indexOf("://")
        if (schemeSep <= 0) return false
        val patScheme = cleanPattern.substring(0, schemeSep).lowercase()
        if (patScheme != "*" && patScheme != urlScheme) return false
        if (patScheme == "*" && urlScheme != "http" && urlScheme != "https") return false

        val rest = cleanPattern.substring(schemeSep + 3)
        val slashIdx = rest.indexOf('/')
        val patHost = if (slashIdx >= 0) rest.substring(0, slashIdx).lowercase() else rest.lowercase()
        val patPath = if (slashIdx >= 0) rest.substring(slashIdx) else "/*"

        val hostMatches = when {
            patHost == "*" -> true
            patHost.startsWith("*.") -> {
                val base = patHost.removePrefix("*.")
                urlHost == base || urlHost.endsWith(".$base")
            }
            else -> urlHost == patHost
        }
        if (!hostMatches) return false

        val pathRegex = buildString {
            append('^')
            patPath.forEach { ch ->
                if (ch == '*') append(".*")
                else append(Regex.escape(ch.toString()))
            }
            append('$')
        }
        return runCatching { Regex(pathRegex, RegexOption.IGNORE_CASE).matches(urlPath) }.getOrDefault(false)
    }

    private fun refreshCache(context: Context, list: List<InstalledExtension>) {
        val bundles = list.mapNotNull { ext ->
            val extDir = File(rootDir(context), ext.folderName)
            val manifestFile = File(extDir, "manifest.json")
            if (!manifestFile.exists()) return@mapNotNull null
            val manifestText = runCatching { manifestFile.readText(Charsets.UTF_8) }.getOrNull()
                ?: return@mapNotNull null
            val manifest = runCatching { JSONObject(manifestText) }.getOrNull()
                ?: return@mapNotNull null
            val rules = parseContentRules(manifest)
            val jsMap = mutableMapOf<String, String>()
            val cssMap = mutableMapOf<String, String>()
            rules.forEach { r ->
                r.jsFiles.forEach { rel ->
                    if (!jsMap.containsKey(rel)) {
                        readExtensionFileText(context, ext.folderName, rel)?.let { jsMap[rel] = it }
                    }
                }
                r.cssFiles.forEach { rel ->
                    if (!cssMap.containsKey(rel)) {
                        readExtensionFileText(context, ext.folderName, rel)?.let { cssMap[rel] = it }
                    }
                }
            }
            val bgPaths = if (ext.backgroundScripts.isNotEmpty()) ext.backgroundScripts
            else parseBackgroundScripts(manifest)
            val bgCode = bgPaths.mapNotNull { rel ->
                readExtensionFileText(context, ext.folderName, rel)
            }.joinToString(";\n")
            val locales = loadLocaleMessages(extDir, manifest.optString("default_locale", "en"))
            LoadedExtensionBundle(
                meta = ext,
                rules = rules,
                jsTexts = jsMap,
                cssTexts = cssMap,
                manifestJson = manifestText,
                localeJson = JSONObject(locales).toString(),
                backgroundCode = bgCode
            )
        }
        loadedCache = bundles
        cacheInitialized = true
    }

    private fun locateExtensionRoot(stagingDir: File): File {
        if (File(stagingDir, "manifest.json").exists()) return stagingDir
        val subDirs = stagingDir.listFiles()?.filter { it.isDirectory }.orEmpty()
        val topFiles = stagingDir.listFiles()?.filter { it.isFile }.orEmpty()
        if (topFiles.isEmpty() && subDirs.size == 1 && File(subDirs.first(), "manifest.json").exists()) {
            return subDirs.first()
        }
        val nestedManifest = stagingDir.walkTopDown()
            .maxDepth(3)
            .firstOrNull { it.isFile && it.name == "manifest.json" }
        return nestedManifest?.parentFile ?: stagingDir
    }

    private fun parseBackgroundScripts(manifest: JSONObject): List<String> {
        val bgObj = manifest.optJSONObject("background") ?: return emptyList()
        val sw = bgObj.optString("service_worker").trim().trimStart('/')
        val scripts = jsonArrayToList(bgObj.optJSONArray("scripts")).map { it.trimStart('/') }
        return buildList {
            if (sw.isNotEmpty()) add(sw)
            addAll(scripts)
        }.distinct()
    }

    private fun parseContentRules(manifest: JSONObject): List<ExtensionContentRule> {
        val arr = manifest.optJSONArray("content_scripts") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val matches = jsonArrayToList(o.optJSONArray("matches"))
                val excludes = jsonArrayToList(o.optJSONArray("exclude_matches"))
                val jsFiles = jsonArrayToList(o.optJSONArray("js")).map { it.trimStart('/') }
                val cssFiles = jsonArrayToList(o.optJSONArray("css")).map { it.trimStart('/') }
                val runAt = o.optString("run_at", "document_idle").ifBlank { "document_idle" }
                val allFrames = o.optBoolean("all_frames", false)
                if (matches.isNotEmpty() && (jsFiles.isNotEmpty() || cssFiles.isNotEmpty())) {
                    add(ExtensionContentRule(matches, excludes, jsFiles, cssFiles, runAt, allFrames))
                }
            }
        }
    }

    private fun jsonArrayToList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val s = arr.optString(i).trim()
                if (s.isNotEmpty()) add(s)
            }
        }
    }

    private fun loadLocaleMessages(extDir: File, defaultLocale: String): Map<String, String> {
        val candidates = listOf(defaultLocale, "en", "en_US")
        val localesRoot = File(extDir, "_locales")
        if (!localesRoot.isDirectory) return emptyMap()
        val msgFile = candidates
            .map { File(File(localesRoot, it), "messages.json") }
            .firstOrNull { it.isFile }
            ?: localesRoot.listFiles()?.firstOrNull { it.isDirectory }?.let { File(it, "messages.json") }
                ?.takeIf { it.isFile }
            ?: return emptyMap()

        return runCatching {
            val obj = JSONObject(msgFile.readText(Charsets.UTF_8))
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val msg = obj.optJSONObject(k)?.optString("message").orEmpty()
                    if (msg.isNotEmpty()) put(k, msg)
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun resolveMessageToken(raw: String, locales: Map<String, String>): String {
        val trimmed = raw.trim()
        if (trimmed.startsWith("__MSG_") && trimmed.endsWith("__")) {
            val key = trimmed.removePrefix("__MSG_").removeSuffix("__")
            return locales[key] ?: locales.entries.firstOrNull { it.key.equals(key, true) }?.value ?: ""
        }
        return trimmed
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = c.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "extension.zip" } ?: "extension.zip"
    }

    private fun readIndexFromDisk(context: Context): List<InstalledExtension> {
        val file = indexFile(context)
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val bgSingle = o.optString("backgroundScriptPath").takeIf { it.isNotBlank() }
                    val bgList = jsonArrayToList(o.optJSONArray("backgroundScripts")).ifEmpty {
                        listOfNotNull(bgSingle)
                    }
                    add(
                        InstalledExtension(
                            id = o.optString("id"),
                            name = o.optString("name", "Extension"),
                            version = o.optString("version", "1.0"),
                            description = o.optString("description", ""),
                            enabled = o.optBoolean("enabled", true),
                            manifestVersion = o.optInt("manifestVersion", 3),
                            folderName = o.optString("folderName"),
                            popupPath = o.optString("popupPath").takeIf { it.isNotBlank() },
                            backgroundScriptPath = bgSingle,
                            backgroundScripts = bgList,
                            contentScriptsCount = o.optInt("contentScriptsCount", 0),
                            matchesSummary = jsonArrayToList(o.optJSONArray("matchesSummary")),
                            installedAt = o.optLong("installedAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeIndexToDisk(context: Context, list: List<InstalledExtension>) {
        val arr = JSONArray()
        list.forEach { ext ->
            arr.put(JSONObject().apply {
                put("id", ext.id)
                put("name", ext.name)
                put("version", ext.version)
                put("description", ext.description)
                put("enabled", ext.enabled)
                put("manifestVersion", ext.manifestVersion)
                put("folderName", ext.folderName)
                put("popupPath", ext.popupPath ?: "")
                put("backgroundScriptPath", ext.backgroundScriptPath ?: "")
                put("backgroundScripts", JSONArray(ext.backgroundScripts))
                put("contentScriptsCount", ext.contentScriptsCount)
                put("matchesSummary", JSONArray(ext.matchesSummary))
                put("installedAt", ext.installedAt)
            })
        }
        indexFile(context).writeText(arr.toString(2), Charsets.UTF_8)
    }
}
