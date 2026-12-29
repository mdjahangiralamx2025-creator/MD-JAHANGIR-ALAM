package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.ProxyItem
import com.example.model.ProxyScheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.jzDataStore: DataStore<Preferences> by preferencesDataStore(name = "jz_pro_prefs")

data class PersistedSettings(
    val homeUrl: String = "https://www.instagram.com/",
    val proxies: List<ProxyItem> = emptyList(),
    val activeProxyId: String? = null,
    val proxyEnabled: Boolean = false,
    val desktopMode: Boolean = false,
    val desktopZoomPercent: Int = 100,
    val mobileZoomPercent: Int = 100,
    val fingerprintShield: Boolean = true,
    val autoMacOnDeleteEnabled: Boolean = true,
    val autoMac10sEnabled: Boolean = false,
    val selectedBrowserId: String = "chrome",
    val selectedPhoneId: String = "s25_ultra",
    val customUserAgent: String = "",
    val activeSessionNumber: Int = 1,
    val softwareRenderMode: Boolean = false,
    val autoTwoFactorEnabled: Boolean = false,
    val nativeStealthMode: Boolean = true,
    val autoRotateProxyOnDelete: Boolean = false,
    val darkModeEnabled: Boolean = true
)

class JzRepository(private val context: Context) {

    private object Keys {
        val HOME_URL = stringPreferencesKey("home_url")
        val PROXIES_JSON = stringPreferencesKey("proxies_json")
        val ACTIVE_PROXY_ID = stringPreferencesKey("active_proxy_id")
        val PROXY_ENABLED = booleanPreferencesKey("proxy_enabled")
        val DESKTOP_MODE = booleanPreferencesKey("desktop_mode")
        val DESKTOP_ZOOM_PERCENT = intPreferencesKey("desktop_zoom_percent")
        val MOBILE_ZOOM_PERCENT = intPreferencesKey("mobile_zoom_percent")
        val FINGERPRINT_SHIELD = booleanPreferencesKey("fingerprint_shield")
        val AUTO_MAC_ON_DELETE = booleanPreferencesKey("auto_mac_on_delete")
        val AUTO_MAC_10S = booleanPreferencesKey("auto_mac_10s")
        val SELECTED_BROWSER_ID = stringPreferencesKey("selected_browser_id")
        val SELECTED_PHONE_ID = stringPreferencesKey("selected_phone_id")
        val CUSTOM_UA = stringPreferencesKey("custom_ua")
        val SESSION_NUMBER = intPreferencesKey("session_number")
        val SOFTWARE_RENDER = booleanPreferencesKey("software_render")
        val AUTO_TWO_FACTOR = booleanPreferencesKey("auto_two_factor")
        val NATIVE_STEALTH_MODE = booleanPreferencesKey("native_stealth_mode")
        val AUTO_ROTATE_PROXY_ON_DELETE = booleanPreferencesKey("auto_rotate_proxy_on_delete")
        val DARK_MODE_ENABLED = booleanPreferencesKey("dark_mode_enabled")
        val GECKO_DEFAULT_V1_MIGRATED = booleanPreferencesKey("gecko_default_v1_migrated")
        val ZOOM_DEFAULT_100_MIGRATED = booleanPreferencesKey("zoom_default_100_migrated")
        val ZOOM_DEFAULT_60_MIGRATED = booleanPreferencesKey("zoom_default_60_migrated")
        val ZOOM_DEFAULT_100_RESET_MIGRATED = booleanPreferencesKey("zoom_default_100_reset_migrated")
        val NATIVE_DEFAULT_V1_MIGRATED = booleanPreferencesKey("native_default_v1_migrated")
    }

    val settingsFlow: Flow<PersistedSettings> = context.jzDataStore.data.map { prefs ->
        val rawDesktopZoom = prefs[Keys.DESKTOP_ZOOM_PERCENT]
        val zoom100ResetMigrated = prefs[Keys.ZOOM_DEFAULT_100_RESET_MIGRATED] == true
        val effectiveDesktopZoom = when {
            rawDesktopZoom == null -> 100
            !zoom100ResetMigrated && (rawDesktopZoom == 60 || rawDesktopZoom == 50) -> 100
            else -> rawDesktopZoom.coerceIn(30, 150)
        }
        val savedBrowser = prefs[Keys.SELECTED_BROWSER_ID]?.takeIf { id ->
            id == "custom" || com.example.model.DeviceProfileCatalog.browsers.any { it.id == id }
        } ?: "chrome"
        val savedPhone = prefs[Keys.SELECTED_PHONE_ID]?.takeIf { id ->
            com.example.model.DeviceProfileCatalog.phones.any { it.id == id }
        } ?: "s25_ultra"
        PersistedSettings(
            homeUrl = prefs[Keys.HOME_URL] ?: "https://www.instagram.com/",
            proxies = decodeProxies(prefs[Keys.PROXIES_JSON]),
            activeProxyId = prefs[Keys.ACTIVE_PROXY_ID],
            proxyEnabled = prefs[Keys.PROXY_ENABLED] ?: false,
            desktopMode = prefs[Keys.DESKTOP_MODE] ?: false,
            desktopZoomPercent = effectiveDesktopZoom,
            mobileZoomPercent = (prefs[Keys.MOBILE_ZOOM_PERCENT] ?: 100).coerceIn(50, 150),
            fingerprintShield = prefs[Keys.FINGERPRINT_SHIELD] ?: true,
            autoMacOnDeleteEnabled = prefs[Keys.AUTO_MAC_ON_DELETE] ?: true,
            autoMac10sEnabled = prefs[Keys.AUTO_MAC_10S] ?: false,
            selectedBrowserId = savedBrowser,
            selectedPhoneId = savedPhone,
            customUserAgent = prefs[Keys.CUSTOM_UA] ?: "",
            activeSessionNumber = (prefs[Keys.SESSION_NUMBER] ?: 1).coerceIn(1, 20),
            softwareRenderMode = prefs[Keys.SOFTWARE_RENDER] ?: false,
            autoTwoFactorEnabled = prefs[Keys.AUTO_TWO_FACTOR] ?: false,
            nativeStealthMode = if (prefs[Keys.NATIVE_DEFAULT_V1_MIGRATED] == true) {
                prefs[Keys.NATIVE_STEALTH_MODE] ?: true
            } else {
                true
            },
            autoRotateProxyOnDelete = prefs[Keys.AUTO_ROTATE_PROXY_ON_DELETE] ?: false,
            darkModeEnabled = prefs[Keys.DARK_MODE_ENABLED] ?: true
        )
    }

    suspend fun saveProxies(proxies: List<ProxyItem>, activeProxyId: String? = null, updateActive: Boolean = false) {
        context.jzDataStore.edit { prefs ->
            prefs[Keys.PROXIES_JSON] = encodeProxies(proxies)
            if (updateActive) {
                if (activeProxyId != null) prefs[Keys.ACTIVE_PROXY_ID] = activeProxyId
                else prefs.remove(Keys.ACTIVE_PROXY_ID)
            }
        }
    }

    suspend fun setProxyState(enabled: Boolean, activeProxyId: String?) {
        context.jzDataStore.edit { prefs ->
            prefs[Keys.PROXY_ENABLED] = enabled
            if (activeProxyId != null) prefs[Keys.ACTIVE_PROXY_ID] = activeProxyId
            else prefs.remove(Keys.ACTIVE_PROXY_ID)
        }
    }

    suspend fun setDesktopMode(enabled: Boolean) {
        context.jzDataStore.edit { it[Keys.DESKTOP_MODE] = enabled }
    }

    suspend fun setDesktopZoomPercent(percent: Int) {
        context.jzDataStore.edit {
            it[Keys.DESKTOP_ZOOM_PERCENT] = percent.coerceIn(30, 150)
            it[Keys.ZOOM_DEFAULT_100_MIGRATED] = true
            it[Keys.ZOOM_DEFAULT_60_MIGRATED] = true
            it[Keys.ZOOM_DEFAULT_100_RESET_MIGRATED] = true
        }
    }

    suspend fun setMobileZoomPercent(percent: Int) {
        context.jzDataStore.edit { it[Keys.MOBILE_ZOOM_PERCENT] = percent.coerceIn(50, 150) }
    }

    suspend fun setFingerprintShield(enabled: Boolean) {
        context.jzDataStore.edit { it[Keys.FINGERPRINT_SHIELD] = enabled }
    }

    suspend fun setAutoMacOnDelete(enabled: Boolean) {
        context.jzDataStore.edit { it[Keys.AUTO_MAC_ON_DELETE] = enabled }
    }

    suspend fun setAutoMac10s(enabled: Boolean) {
        context.jzDataStore.edit { it[Keys.AUTO_MAC_10S] = enabled }
    }

    suspend fun setBrowserId(browserId: String, customUa: String? = null) {
        context.jzDataStore.edit { prefs ->
            prefs[Keys.SELECTED_BROWSER_ID] = browserId
            prefs[Keys.GECKO_DEFAULT_V1_MIGRATED] = true
            if (customUa != null) prefs[Keys.CUSTOM_UA] = customUa
        }
    }

    suspend fun setPhoneId(phoneId: String) {
        context.jzDataStore.edit { prefs ->
            prefs[Keys.SELECTED_PHONE_ID] = phoneId
        }
    }

    suspend fun setActiveSessionNumber(num: Int) {
        context.jzDataStore.edit { it[Keys.SESSION_NUMBER] = num.coerceIn(1, 20) }
    }

    suspend fun setSoftwareRenderMode(enabled: Boolean) {
        context.jzDataStore.edit { it[Keys.SOFTWARE_RENDER] = enabled }
    }

    suspend fun setAutoTwoFactor(enabled: Boolean) {
        context.jzDataStore.edit { it[Keys.AUTO_TWO_FACTOR] = enabled }
    }

    suspend fun setNativeStealthMode(enabled: Boolean) {
        context.jzDataStore.edit {
            it[Keys.NATIVE_STEALTH_MODE] = enabled
            it[Keys.NATIVE_DEFAULT_V1_MIGRATED] = true
        }
    }

    suspend fun setAutoRotateProxyOnDelete(enabled: Boolean) {
        context.jzDataStore.edit { it[Keys.AUTO_ROTATE_PROXY_ON_DELETE] = enabled }
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.jzDataStore.edit { it[Keys.DARK_MODE_ENABLED] = enabled }
    }

    private fun encodeProxies(list: List<ProxyItem>): String {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("scheme", p.scheme.name)
                put("host", p.host)
                put("port", p.port)
                put("username", p.username)
                put("password", p.password)
                put("lastTestedIp", p.lastTestedIp)
                if (p.lastLatencyMs != null) put("lastLatencyMs", p.lastLatencyMs)
                if (p.isAlive != null) put("isAlive", p.isAlive)
            })
        }
        return arr.toString()
    }

    private fun decodeProxies(json: String?): List<ProxyItem> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        ProxyItem(
                            id = o.optString("id"),
                            scheme = runCatching {
                                ProxyScheme.valueOf(o.optString("scheme", "HTTP"))
                            }.getOrDefault(ProxyScheme.HTTP),
                            host = o.optString("host"),
                            port = o.optInt("port", 8080),
                            username = o.optString("username", ""),
                            password = o.optString("password", ""),
                            lastTestedIp = o.optString("lastTestedIp", ""),
                            lastLatencyMs = if (o.has("lastLatencyMs")) o.optLong("lastLatencyMs") else null,
                            isAlive = if (o.has("isAlive")) o.optBoolean("isAlive") else null
                        )
                    )
                }
            }.filter { it.host.isNotBlank() }
        }.getOrDefault(emptyList())
    }
}
