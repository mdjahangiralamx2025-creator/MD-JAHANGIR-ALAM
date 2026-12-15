package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.NameRegion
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
    val fingerprintShield: Boolean = true,
    val autoRotateOnNext: Boolean = true,
    val selectedDeviceId: String = "opera_s24",
    val customUserAgent: String = "",
    val activeSessionNumber: Int = 1,
    val softwareRenderMode: Boolean = false,
    val nameRegion: NameRegion = NameRegion.ALL,
    val autoDobEnabled: Boolean = true,
    val autoTwoFactorEnabled: Boolean = false,
    val autoAccountOverviewEnabled: Boolean = false
)

class JzRepository(private val context: Context) {

    private object Keys {
        val HOME_URL = stringPreferencesKey("home_url")
        val PROXIES_JSON = stringPreferencesKey("proxies_json")
        val ACTIVE_PROXY_ID = stringPreferencesKey("active_proxy_id")
        val PROXY_ENABLED = booleanPreferencesKey("proxy_enabled")
        val DESKTOP_MODE = booleanPreferencesKey("desktop_mode")
        val FINGERPRINT_SHIELD = booleanPreferencesKey("fingerprint_shield")
        val AUTO_ROTATE_NEXT = booleanPreferencesKey("auto_rotate_next")
        val SELECTED_DEVICE_ID = stringPreferencesKey("selected_device_id")
        val CUSTOM_UA = stringPreferencesKey("custom_ua")
        val SESSION_NUMBER = intPreferencesKey("session_number")
        val SOFTWARE_RENDER = booleanPreferencesKey("software_render")
        val NAME_REGION = stringPreferencesKey("name_region")
        val AUTO_DOB = booleanPreferencesKey("auto_dob")
        val AUTO_TWO_FACTOR = booleanPreferencesKey("auto_two_factor")
        val AUTO_ACCOUNT_OVERVIEW = booleanPreferencesKey("auto_account_overview")
    }

    val settingsFlow: Flow<PersistedSettings> = context.jzDataStore.data.map { prefs ->
        PersistedSettings(
            homeUrl = prefs[Keys.HOME_URL] ?: "https://www.instagram.com/",
            proxies = decodeProxies(prefs[Keys.PROXIES_JSON]),
            activeProxyId = prefs[Keys.ACTIVE_PROXY_ID],
            proxyEnabled = prefs[Keys.PROXY_ENABLED] ?: false,
            desktopMode = prefs[Keys.DESKTOP_MODE] ?: false,
            fingerprintShield = prefs[Keys.FINGERPRINT_SHIELD] ?: true,
            autoRotateOnNext = prefs[Keys.AUTO_ROTATE_NEXT] ?: true,
            selectedDeviceId = prefs[Keys.SELECTED_DEVICE_ID] ?: "opera_s24",
            customUserAgent = prefs[Keys.CUSTOM_UA] ?: "",
            activeSessionNumber = (prefs[Keys.SESSION_NUMBER] ?: 1).coerceIn(1, 20),
            softwareRenderMode = prefs[Keys.SOFTWARE_RENDER] ?: false,
            nameRegion = runCatching {
                NameRegion.valueOf(prefs[Keys.NAME_REGION] ?: "ALL")
            }.getOrDefault(NameRegion.ALL),
            autoDobEnabled = prefs[Keys.AUTO_DOB] ?: true,
            autoTwoFactorEnabled = prefs[Keys.AUTO_TWO_FACTOR] ?: false,
            autoAccountOverviewEnabled = prefs[Keys.AUTO_ACCOUNT_OVERVIEW] ?: false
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

    suspend fun setFingerprintShield(enabled: Boolean) {
        context.jzDataStore.edit { it[Keys.FINGERPRINT_SHIELD] = enabled }
    }

    suspend fun setAutoRotateOnNext(enabled: Boolean) {
        context.jzDataStore.edit { it[Keys.AUTO_ROTATE_NEXT] = enabled }
    }

    suspend fun setDeviceProfile(deviceId: String, customUa: String? = null) {
        context.jzDataStore.edit { prefs ->
            prefs[Keys.SELECTED_DEVICE_ID] = deviceId
            if (customUa != null) prefs[Keys.CUSTOM_UA] = customUa
        }
    }

    suspend fun setActiveSessionNumber(num: Int) {
        context.jzDataStore.edit { it[Keys.SESSION_NUMBER] = num.coerceIn(1, 20) }
    }

    suspend fun setSoftwareRenderMode(enabled: Boolean) {
        context.jzDataStore.edit { it[Keys.SOFTWARE_RENDER] = enabled }
    }

    suspend fun setNameRegion(region: NameRegion) {
        context.jzDataStore.edit { it[Keys.NAME_REGION] = region.name }
    }

    suspend fun setAutoDobEnabled(enabled: Boolean) {
        context.jzDataStore.edit { it[Keys.AUTO_DOB] = enabled }
    }

    suspend fun setPostLoginRedirects(twoFactor: Boolean, accountOverview: Boolean) {
        context.jzDataStore.edit {
            it[Keys.AUTO_TWO_FACTOR] = twoFactor
            it[Keys.AUTO_ACCOUNT_OVERVIEW] = accountOverview
        }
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
