package com.example.model

data class ExtensionContentRule(
    val matches: List<String>,
    val excludeMatches: List<String> = emptyList(),
    val jsFiles: List<String> = emptyList(),
    val cssFiles: List<String> = emptyList(),
    val runAt: String = "document_idle",
    val allFrames: Boolean = false
)

data class InstalledExtension(
    val id: String,
    val name: String,
    val version: String,
    val description: String,
    val enabled: Boolean = true,
    val manifestVersion: Int = 3,
    val folderName: String,
    val popupPath: String? = null,
    val backgroundScriptPath: String? = null,
    val backgroundScripts: List<String> = emptyList(),
    val contentScriptsCount: Int = 0,
    val matchesSummary: List<String> = emptyList(),
    val installedAt: Long = System.currentTimeMillis()
)

sealed interface ExtensionImportResult {
    data class Success(val extension: InstalledExtension) : ExtensionImportResult
    data class Error(val message: String) : ExtensionImportResult
}
