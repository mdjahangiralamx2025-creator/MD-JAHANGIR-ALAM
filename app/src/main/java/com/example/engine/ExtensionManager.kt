package com.example.engine

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.webkit.JavascriptInterface
import com.example.model.ExtensionContentRule
import com.example.model.ExtensionImportResult
import com.example.model.InstalledExtension
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.URI
import java.util.UUID
import java.util.zip.ZipInputStream

data class LoadedExtensionBundle(
    val meta: InstalledExtension,
    val rules: List<ExtensionContentRule>,
    val jsTexts: Map<String, String>,
    val cssTexts: Map<String, String>,
    val localeMessages: Map<String, String>
)

class JzWebExtensionBridge(
    private val context: Context,
    private val onOpenTab: (String) -> Unit,
    private val onSendMessageToMain: (extId: String, messageJson: String) -> Unit,
    private val onExecuteScriptInMain: (extId: String, code: String) -> Unit,
    private val onReadCookiesHeader: () -> String
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    private fun prefsFor(extId: String) =
        context.getSharedPreferences("jz_ext_store_${extId.replace(Regex("[^A-Za-z0-9_-]"), "_")}", Context.MODE_PRIVATE)

    @JavascriptInterface
    fun getStorage(extId: String?, keysJson: String?): String {
        val safeId = extId?.takeIf { it.isNotBlank() } ?: return "{}"
        val prefs = prefsFor(safeId)
        val allEntries = prefs.all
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
    fun sendMessageToTab(extId: String?, messageJson: String?) {
        val safeId = extId?.takeIf { it.isNotBlank() } ?: return
        val msg = messageJson ?: "{}"
        mainHandler.post { onSendMessageToMain(safeId, msg) }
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
        val code = ExtensionManager.readExtensionFileText(context, safeId, rel) ?: return
        val wrapped = ExtensionManager.wrapScriptForExtension(
            extId = safeId,
            manifestJson = ExtensionManager.readExtensionFileText(context, safeId, "manifest.json") ?: "{}",
            localeJson = "{}",
            rawJs = code
        )
        mainHandler.post { onExecuteScriptInMain(safeId, wrapped) }
    }

    @JavascriptInterface
    fun getActiveCookies(): String = onReadCookiesHeader()
}

object ExtensionManager {

    private const val EXT_ROOT_DIR = "extensions"
    private const val INDEX_FILE = "index.json"
    private const val MAX_UNCOMPRESSED_BYTES = 35L * 1024L * 1024L // 35 MB safety cap

    @Volatile
    private var loadedCache: List<LoadedExtensionBundle> = emptyList()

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
                                        throw IllegalStateException("ZIP extension exceeds 35 MB limit")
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

            val bgObj = parsedManifest.optJSONObject("background")
            val bgScript = bgObj?.optString("service_worker")?.takeIf { it.isNotBlank() }
                ?: bgObj?.optJSONArray("scripts")?.optString(0)?.takeIf { it.isNotBlank() }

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
                backgroundScriptPath = bgScript?.trimStart('/'),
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
        context.getSharedPreferences("jz_ext_store_${id.replace(Regex("[^A-Za-z0-9_-]"), "_")}", Context.MODE_PRIVATE)
            .edit().clear().apply()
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

    fun buildPopupPolyfillJs(context: Context, ext: InstalledExtension): String {
        val manifestText = readExtensionFileText(context, ext.folderName, "manifest.json") ?: "{}"
        val extDir = getExtensionDirectory(context, ext.folderName)
        val manifestObj = runCatching { JSONObject(manifestText) }.getOrNull()
        val locales = loadLocaleMessages(extDir, manifestObj?.optString("default_locale", "en") ?: "en")
        return buildChromeApiPolyfillJs(ext.id, manifestText, JSONObject(locales).toString())
    }

    fun getPopupBundle(context: Context, ext: InstalledExtension): Pair<String, String>? {
        val popupRel = ext.popupPath?.takeIf { it.isNotBlank() } ?: return null
        val extDir = File(rootDir(context), ext.folderName)
        val popupFile = File(extDir, popupRel)
        if (!popupFile.exists()) return null
        val rawHtml = runCatching { popupFile.readText(Charsets.UTF_8) }.getOrNull() ?: return null
        val polyfill = buildPopupPolyfillJs(context, ext)
        val headMatch = Regex("<head[^>]*>", RegexOption.IGNORE_CASE).find(rawHtml)
        val injectedHtml = if (headMatch != null) {
            rawHtml.replaceRange(headMatch.range, "${headMatch.value}<script>$polyfill</script>")
        } else {
            "<head><script>$polyfill</script></head>$rawHtml"
        }
        val baseUrl = "https://appassets.androidplatform.net/ext/${popupRel.trimStart('/')}"
        return baseUrl to injectedHtml
    }

    /**
     * Builds a combined document_start script that checks window.location.href inside JS before running each matching rule.
     */
    fun buildDocumentStartExtensionsJs(context: Context): String {
        val bundles = getCache(context).filter { it.meta.enabled }
        if (bundles.isEmpty()) return ""
        val sb = StringBuilder()
        bundles.forEach { bundle ->
            val startRules = bundle.rules.filter { it.runAt == "document_start" }
            if (startRules.isNotEmpty()) {
                val manifestText = readExtensionFileText(context, bundle.meta.folderName, "manifest.json") ?: "{}"
                val localeJson = JSONObject(bundle.localeMessages).toString()
                startRules.forEach { rule ->
                    val jsBody = rule.jsFiles.mapNotNull { bundle.jsTexts[it] }.joinToString("\n")
                    if (jsBody.isNotBlank()) {
                        val matchArr = JSONArray(rule.matches).toString()
                        val excludeArr = JSONArray(rule.excludeMatches).toString()
                        val wrapped = wrapScriptForExtension(bundle.meta.id, manifestText, localeJson, jsBody)
                        sb.append(
                            """
                            (function(){
                              try {
                                if (!${buildJsUrlMatcherExpr(matchArr, excludeArr)}) return;
                                $wrapped
                              } catch(e) {}
                            })();
                            """.trimIndent()
                        ).append('\n')
                    }
                }
            }
        }
        return sb.toString()
    }

    /**
     * Builds CSS + JS script payload to run on onPageFinished / doUpdateVisitedHistory for matching URL.
     */
    fun buildPageFinishedExtensionsJs(context: Context, url: String?): String {
        if (url.isNullOrBlank() || (!url.startsWith("http://") && !url.startsWith("https://"))) {
            return ""
        }
        val bundles = getCache(context).filter { it.meta.enabled }
        if (bundles.isEmpty()) return ""
        val sb = StringBuilder()
        bundles.forEach { bundle ->
            val matchingRules = bundle.rules.filter { rule ->
                ruleMatchesUrl(rule, url)
            }
            if (matchingRules.isNotEmpty()) {
                val manifestText = readExtensionFileText(context, bundle.meta.folderName, "manifest.json") ?: "{}"
                val localeJson = JSONObject(bundle.localeMessages).toString()
                matchingRules.forEachIndexed { idx, rule ->
                    val cssCombined = rule.cssFiles.mapNotNull { bundle.cssTexts[it] }.joinToString("\n")
                    if (cssCombined.isNotBlank()) {
                        val cssJs = JSONObject.quote(cssCombined)
                        val styleIdJs = JSONObject.quote("jz_ext_css_${bundle.meta.id}_$idx")
                        sb.append(
                            """
                            (function(){
                              try {
                                if (!document.getElementById($styleIdJs)) {
                                  var st = document.createElement('style');
                                  st.id = $styleIdJs;
                                  st.textContent = $cssJs;
                                  (document.head || document.documentElement).appendChild(st);
                                }
                              } catch(e) {}
                            })();
                            """.trimIndent()
                        ).append('\n')
                    }

                    if (rule.runAt != "document_start") {
                        val jsBody = rule.jsFiles.mapNotNull { bundle.jsTexts[it] }.joinToString("\n")
                        if (jsBody.isNotBlank()) {
                            val runFlag = JSONObject.quote("__jz_ext_ran_${bundle.meta.id}_$idx")
                            val wrapped = wrapScriptForExtension(bundle.meta.id, manifestText, localeJson, jsBody)
                            sb.append(
                                """
                                (function(){
                                  try {
                                    if (window[$runFlag] === window.location.href) return;
                                    window[$runFlag] = window.location.href;
                                    $wrapped
                                  } catch(e) {}
                                })();
                                """.trimIndent()
                            ).append('\n')
                        }
                    }
                }
            }
        }
        return sb.toString()
    }

    fun wrapScriptForExtension(
        extId: String,
        manifestJson: String,
        localeJson: String,
        rawJs: String
    ): String {
        val polyfill = buildChromeApiPolyfillJs(extId, manifestJson, localeJson)
        return """
            (function() {
              try {
                $polyfill
                $rawJs
              } catch (err) {
                try { console.error('[JZ Ext $extId]', err); } catch (e) {}
              }
            })();
        """.trimIndent()
    }

    private fun buildChromeApiPolyfillJs(extId: String, manifestJson: String, localeJson: String): String {
        val extIdJs = JSONObject.quote(extId)
        val safeManifest = runCatching { JSONObject(manifestJson).toString() }.getOrDefault("{}")
        val safeLocale = runCatching { JSONObject(localeJson).toString() }.getOrDefault("{}")
        return """
            var __jzExtId = $extIdJs;
            var __jzManifest = $safeManifest;
            var __jzLocales = $safeLocale;
            window.__jzExtListeners = window.__jzExtListeners || {};
            window.__jzExtListeners[__jzExtId] = window.__jzExtListeners[__jzExtId] || [];
            window.__jzDispatchExtMessage = window.__jzDispatchExtMessage || function(targetExtId, msgJson) {
              try {
                var arr = (window.__jzExtListeners && window.__jzExtListeners[targetExtId]) || [];
                var parsed = (typeof msgJson === 'string') ? JSON.parse(msgJson) : msgJson;
                for (var i = 0; i < arr.length; i++) {
                  try { arr[i](parsed, { id: targetExtId }, function(){}); } catch (e) {}
                }
              } catch (e) {}
            };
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
            var __jzChromeShim = {
              runtime: {
                id: __jzExtId,
                getManifest: function() { return __jzManifest; },
                getURL: function(p) { return String(p || ''); },
                sendMessage: function(msg, cb) {
                  try {
                    if (window.JzExtBridge && window.JzExtBridge.sendMessageToTab) {
                      window.JzExtBridge.sendMessageToTab(__jzExtId, JSON.stringify(msg || {}));
                    }
                  } catch (e) {}
                  if (typeof cb === 'function') { try { cb({}); } catch (e) {} }
                  return Promise.resolve({});
                },
                onMessage: {
                  addListener: function(fn) {
                    if (typeof fn === 'function') window.__jzExtListeners[__jzExtId].push(fn);
                  },
                  removeListener: function(fn) {
                    var arr = window.__jzExtListeners[__jzExtId] || [];
                    var idx = arr.indexOf(fn);
                    if (idx >= 0) arr.splice(idx, 1);
                  }
                },
                lastError: null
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
                sendMessage: function(tabId, msg, cb) {
                  if (window.JzExtBridge && window.JzExtBridge.sendMessageToTab) {
                    window.JzExtBridge.sendMessageToTab(__jzExtId, JSON.stringify(msg || {}));
                  }
                  if (typeof cb === 'function') { try { cb({}); } catch (e) {} }
                  return Promise.resolve({});
                },
                executeScript: function(tabId, details, cb) {
                  var d = (typeof tabId === 'object') ? tabId : details;
                  if (d && window.JzExtBridge) {
                    if (d.code) window.JzExtBridge.executeCodeInTab(__jzExtId, String(d.code));
                    else if (d.file) window.JzExtBridge.executeFileInTab(__jzExtId, String(d.file));
                  }
                  if (typeof cb === 'function') { try { cb([]); } catch (e) {} }
                  return Promise.resolve([]);
                }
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
                if (!pat) return false;
                if (pat === '<all_urls>' || pat === '*://*/*') return /^https?:\/\//i.test(target);
                var esc = pat.replace(/[.+?^${'$'}()|[\]\\]/g, '\\${'$'}&').replace(/\*/g, '.*');
                if (pat.indexOf('*://') === 0) {
                  esc = '^https?:\\/\\/' + esc.slice(7);
                } else {
                  esc = '^' + esc;
                }
                try { return new RegExp(esc + '$', 'i').test(target); } catch (e) { return false; }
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

    private fun getCache(context: Context): List<LoadedExtensionBundle> {
        val current = loadedCache
        if (current.isNotEmpty()) return current
        val list = readIndexFromDisk(context)
        refreshCache(context, list)
        return loadedCache
    }

    private fun refreshCache(context: Context, list: List<InstalledExtension>) {
        val bundles = list.mapNotNull { ext ->
            val extDir = File(rootDir(context), ext.folderName)
            val manifestFile = File(extDir, "manifest.json")
            if (!manifestFile.exists()) return@mapNotNull null
            val manifest = runCatching { JSONObject(manifestFile.readText(Charsets.UTF_8)) }.getOrNull()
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
            val locales = loadLocaleMessages(extDir, manifest.optString("default_locale", "en"))
            LoadedExtensionBundle(ext, rules, jsMap, cssMap, locales)
        }
        loadedCache = bundles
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
                            backgroundScriptPath = o.optString("backgroundScriptPath").takeIf { it.isNotBlank() },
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
                put("contentScriptsCount", ext.contentScriptsCount)
                put("matchesSummary", JSONArray(ext.matchesSummary))
                put("installedAt", ext.installedAt)
            })
        }
        indexFile(context).writeText(arr.toString(2), Charsets.UTF_8)
    }
}
