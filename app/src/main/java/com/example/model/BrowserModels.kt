package com.example.model

import androidx.annotation.DrawableRes
import com.example.R
import java.util.UUID

enum class ProxyScheme(val prefix: String, val label: String) {
    HTTP("http", "HTTP"),
    HTTPS("https", "HTTPS"),
    SOCKS5("socks5", "SOCKS5")
}

data class ProxyItem(
    val id: String = UUID.randomUUID().toString(),
    val scheme: ProxyScheme = ProxyScheme.HTTP,
    val host: String,
    val port: Int,
    val username: String = "",
    val password: String = "",
    val lastTestedIp: String = "",
    val lastLatencyMs: Long? = null,
    val isAlive: Boolean? = null
) {
    val displayAddress: String
        get() = "${scheme.prefix}://$host:$port"

    val hasAuth: Boolean
        get() = username.isNotBlank() || password.isNotBlank()

    fun toShareFormat(): String {
        return if (hasAuth) {
            "${scheme.prefix}://$username:$password@$host:$port"
        } else {
            "${scheme.prefix}://$host:$port"
        }
    }
}

data class BrowserBrand(
    val id: String,
    val name: String,
    val shortName: String,
    @DrawableRes val logoRes: Int,
    val desktopUa: String,
    val uaSuffix: String = ""
)

data class PhoneDeviceSpec(
    val id: String,
    val name: String,
    val shortName: String,
    @DrawableRes val logoRes: Int,
    val androidVersion: String,
    val osLabel: String,
    val modelCode: String,
    val isIos: Boolean = false,
    val isDesktopOnly: Boolean = false,
    val platform: String,
    val vendor: String,
    val screenWidth: Int,
    val screenHeight: Int,
    val dpr: Float,
    val hardwareConcurrency: Int,
    val deviceMemoryGb: Int
)

data class DeviceProfile(
    val id: String,
    val name: String,
    val osBadge: String,
    val mobileUserAgent: String,
    val desktopUserAgent: String,
    val platform: String,
    val vendor: String,
    val screenWidth: Int,
    val screenHeight: Int,
    val dpr: Float,
    val hardwareConcurrency: Int,
    val deviceMemoryGb: Int,
    val isCustom: Boolean = false,
    val browserId: String = "opera",
    val phoneId: String = "s24_ultra"
)

data class VirtualIdentity(
    val virtualMac: String,
    val deviceSerial: String,
    val canvasNoiseSeed: Int,
    val locale: String,
    val timezone: String
)

object DeviceProfileCatalog {
    private const val OPERA_DESKTOP_WIN =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36 OPR/115.0.0.0"
    private const val CHROME_DESKTOP_WIN =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    private const val FIREFOX_DESKTOP_WIN =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:133.0) Gecko/20100101 Firefox/133.0"
    private const val EDGE_DESKTOP_WIN =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36 Edg/131.0.0.0"

    // Dual real browser engines: Android System WebView (Chromium) + Mozilla Firefox (GeckoView 150)
    val browsers: List<BrowserBrand> = listOf(
        BrowserBrand("chrome", "Chrome", "Chrome", R.drawable.ic_browser_chrome, CHROME_DESKTOP_WIN, ""),
        BrowserBrand("firefox", "Firefox", "Firefox", R.drawable.ic_browser_firefox, FIREFOX_DESKTOP_WIN, "")
    )

    // Top 10 flagship real phone & tablet models with real logos, model codes & OS versions
    val phones: List<PhoneDeviceSpec> = listOf(
        PhoneDeviceSpec("s25_ultra", "Galaxy S25 Ultra", "Galaxy S25 Ultra", R.drawable.ic_phone_samsung, "15", "Android 15", "SM-S938B", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("s24_ultra", "Galaxy S24 Ultra", "Galaxy S24 Ultra", R.drawable.ic_phone_samsung, "14", "Android 14", "SM-S928B", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("iphone_16_pro_max", "iPhone 16 Pro Max", "iPhone 16 Pro Max", R.drawable.ic_phone_apple, "18_2", "iOS 18.2", "iPhone17,2", isIos = true, platform = "iPhone", vendor = "Apple Computer, Inc.", screenWidth = 440, screenHeight = 956, dpr = 3.0f, hardwareConcurrency = 6, deviceMemoryGb = 8),
        PhoneDeviceSpec("iphone_15_pro", "iPhone 15 Pro", "iPhone 15 Pro", R.drawable.ic_phone_apple, "17_7", "iOS 17.7", "iPhone16,1", isIos = true, platform = "iPhone", vendor = "Apple Computer, Inc.", screenWidth = 393, screenHeight = 852, dpr = 3.0f, hardwareConcurrency = 6, deviceMemoryGb = 8),
        PhoneDeviceSpec("pixel_9_pro_xl", "Pixel 9 Pro XL", "Pixel 9 Pro XL", R.drawable.ic_phone_pixel, "15", "Android 15", "Pixel 9 Pro XL", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 448, screenHeight = 998, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 16),
        PhoneDeviceSpec("oneplus_13", "OnePlus 13", "OnePlus 13", R.drawable.ic_phone_oneplus, "15", "Android 15", "CPH2653", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 919, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 16),
        PhoneDeviceSpec("xiaomi_15_pro", "Xiaomi 15 Pro", "Xiaomi 15 Pro", R.drawable.ic_phone_xiaomi, "15", "Android 15", "24101PNB7C", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 393, screenHeight = 873, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 16),
        PhoneDeviceSpec("vivo_x200_pro", "Vivo X200 Pro", "Vivo X200 Pro", R.drawable.ic_phone_vivo, "15", "Android 15", "V2413", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 16),
        PhoneDeviceSpec("rog_phone_8", "ASUS ROG Phone 8", "ROG Phone 8", R.drawable.ic_phone_asus, "14", "Android 14", "ASUS_AI2401", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 2.625f, hardwareConcurrency = 8, deviceMemoryGb = 16),
        PhoneDeviceSpec("ipad_pro_m4", "iPad Pro M4", "iPad Pro M4", R.drawable.ic_phone_apple, "18_2", "iPadOS 18.2", "iPad16,3", isIos = true, platform = "iPad", vendor = "Apple Computer, Inc.", screenWidth = 1024, screenHeight = 1366, dpr = 2.0f, hardwareConcurrency = 8, deviceMemoryGb = 16)
    )

    fun buildProfile(browserId: String, phoneId: String, customUa: String = ""): DeviceProfile {
        val cleanCustomUa = customUa.trim()
        if (browserId == "custom" && cleanCustomUa.isNotEmpty()) {
            val isIpad = cleanCustomUa.contains("iPad", ignoreCase = true)
            val isIphone = !isIpad && cleanCustomUa.contains("iPhone", ignoreCase = true)
            val isMac = !isIpad && !isIphone && cleanCustomUa.contains("Macintosh", ignoreCase = true)
            val isWin = cleanCustomUa.contains("Windows", ignoreCase = true)
            val isFirefox = cleanCustomUa.contains("Firefox/", ignoreCase = true) ||
                cleanCustomUa.contains("FxiOS/", ignoreCase = true)
            val detectedPlatform = when {
                isIpad -> "iPad"
                isIphone -> "iPhone"
                isMac -> "MacIntel"
                isWin -> "Win32"
                else -> "Linux armv8l"
            }
            val detectedVendor = when {
                isFirefox -> ""
                isIpad || isIphone || isMac -> "Apple Computer, Inc."
                else -> "Google Inc."
            }
            return DeviceProfile(
                id = "custom",
                name = "Custom UA",
                osBadge = "Custom UA",
                mobileUserAgent = cleanCustomUa,
                desktopUserAgent = cleanCustomUa,
                platform = detectedPlatform,
                vendor = detectedVendor,
                screenWidth = if (isWin || isMac) 1920 else 412,
                screenHeight = if (isWin || isMac) 1080 else 915,
                dpr = if (isWin || isMac) 1.0f else 3.0f,
                hardwareConcurrency = 8,
                deviceMemoryGb = 8,
                isCustom = true,
                browserId = "custom",
                phoneId = phoneId
            )
        }
        val browser = browsers.firstOrNull { it.id == browserId } ?: browsers.firstOrNull { it.id == "chrome" } ?: browsers.first()
        val phone = phones.firstOrNull { it.id == phoneId } ?: phones.first()
        val isFirefox = browser.id == "firefox"
        val isIpad = phone.platform == "iPad"

        val mobileUa = when {
            phone.isDesktopOnly -> browser.desktopUa
            isFirefox && phone.isIos -> {
                if (isIpad) {
                    "Mozilla/5.0 (iPad; CPU OS ${phone.androidVersion} like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) FxiOS/133.0 Mobile/15E148 Safari/605.1.15"
                } else {
                    "Mozilla/5.0 (iPhone; CPU iPhone OS ${phone.androidVersion} like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) FxiOS/133.0 Mobile/15E148 Safari/605.1.15"
                }
            }
            isFirefox -> {
                "Mozilla/5.0 (Android ${phone.androidVersion}; Mobile; rv:133.0) Gecko/133.0 Firefox/133.0"
            }
            phone.isIos -> {
                val osVerDot = phone.androidVersion.replace("_", ".")
                if (isIpad) {
                    "Mozilla/5.0 (iPad; CPU OS ${phone.androidVersion} like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/$osVerDot Mobile/15E148 Safari/604.1"
                } else {
                    "Mozilla/5.0 (iPhone; CPU iPhone OS ${phone.androidVersion} like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/$osVerDot Mobile/15E148 Safari/604.1"
                }
            }
            else ->
                "Mozilla/5.0 (Linux; Android ${phone.androidVersion}; ${phone.modelCode}) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.135 Mobile Safari/537.36${browser.uaSuffix}"
        }

        val effectivePlatform = phone.platform
        val effectiveVendor = when {
            isFirefox -> ""
            phone.isIos -> "Apple Computer, Inc."
            else -> phone.vendor
        }

        return DeviceProfile(
            id = "${browser.id}_${phone.id}",
            name = "${browser.shortName} • ${phone.shortName}",
            osBadge = "${browser.shortName} • ${phone.modelCode}",
            mobileUserAgent = mobileUa,
            desktopUserAgent = browser.desktopUa,
            platform = effectivePlatform,
            vendor = effectiveVendor,
            screenWidth = phone.screenWidth,
            screenHeight = phone.screenHeight,
            dpr = phone.dpr,
            hardwareConcurrency = phone.hardwareConcurrency,
            deviceMemoryGb = phone.deviceMemoryGb,
            browserId = browser.id,
            phoneId = phone.id
        )
    }

    fun sanitizeDefaultUserAgent(rawDefaultUa: String): String {
        return rawDefaultUa
            .replace("; wv)", ")")
            .replace("; wv;", ";")
            .replace("Version/4.0 ", "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
    }

    fun findBrowser(id: String): BrowserBrand = browsers.firstOrNull { it.id == id } ?: browsers.first()
    fun findPhone(id: String): PhoneDeviceSpec = phones.firstOrNull { it.id == id } ?: phones.first()
}
