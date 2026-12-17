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
    private const val SAFARI_DESKTOP_MAC =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.2 Safari/605.1.15"
    private const val FIREFOX_DESKTOP_WIN =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:133.0) Gecko/20100101 Firefox/133.0"
    private const val EDGE_DESKTOP_WIN =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36 Edg/131.0.0.0"

    // Only real web browsers (no phone brands here)
    val browsers: List<BrowserBrand> = listOf(
        BrowserBrand("opera", "Opera", "Opera", R.drawable.ic_browser_opera, OPERA_DESKTOP_WIN, " OPR/85.1.4480.82110"),
        BrowserBrand("chrome", "Chrome", "Chrome", R.drawable.ic_browser_chrome, CHROME_DESKTOP_WIN, ""),
        BrowserBrand("brave", "Brave", "Brave", R.drawable.ic_browser_brave, CHROME_DESKTOP_WIN, ""),
        BrowserBrand("safari", "Safari", "Safari", R.drawable.ic_browser_safari, SAFARI_DESKTOP_MAC, ""),
        BrowserBrand("firefox", "Firefox", "Firefox", R.drawable.ic_browser_firefox, FIREFOX_DESKTOP_WIN, ""),
        BrowserBrand("edge", "Edge", "Edge", R.drawable.ic_browser_edge, EDGE_DESKTOP_WIN, " EdgA/131.0.2903.78"),
        BrowserBrand("samsung", "Samsung Internet", "Samsung", R.drawable.ic_browser_samsung, CHROME_DESKTOP_WIN, ""),
        BrowserBrand("ddg", "DuckDuckGo", "DuckDuckGo", R.drawable.ic_browser_ddg, CHROME_DESKTOP_WIN, ""),
        BrowserBrand("vivaldi", "Vivaldi", "Vivaldi", R.drawable.ic_browser_vivaldi, CHROME_DESKTOP_WIN, " Vivaldi/7.0.3505.84"),
        BrowserBrand("opera_gx", "Opera GX", "Opera GX", R.drawable.ic_browser_opera_gx, OPERA_DESKTOP_WIN, " OPR/84.0.4446.81200")
    )

    // 20 real phone models with brand logos + model & OS info
    val phones: List<PhoneDeviceSpec> = listOf(
        PhoneDeviceSpec("s24_ultra", "Galaxy S24 Ultra", "Galaxy S24 Ultra", R.drawable.ic_phone_samsung, "14", "Android 14", "SM-S928B", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("s23_ultra", "Galaxy S23 Ultra", "Galaxy S23 Ultra", R.drawable.ic_phone_samsung, "14", "Android 14", "SM-S918B", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("a55", "Galaxy A55 5G", "Galaxy A55 5G", R.drawable.ic_phone_samsung, "14", "Android 14", "SM-A556E", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 892, dpr = 2.625f, hardwareConcurrency = 8, deviceMemoryGb = 8),
        PhoneDeviceSpec("iphone_16", "iPhone 16 Pro", "iPhone 16 Pro", R.drawable.ic_phone_apple, "18_2", "iOS 18.2", "iPhone17,1", isIos = true, platform = "iPhone", vendor = "Apple Computer, Inc.", screenWidth = 402, screenHeight = 874, dpr = 3.0f, hardwareConcurrency = 6, deviceMemoryGb = 8),
        PhoneDeviceSpec("iphone_15", "iPhone 15 Pro", "iPhone 15 Pro", R.drawable.ic_phone_apple, "17_7", "iOS 17.7", "iPhone16,1", isIos = true, platform = "iPhone", vendor = "Apple Computer, Inc.", screenWidth = 393, screenHeight = 852, dpr = 3.0f, hardwareConcurrency = 6, deviceMemoryGb = 8),
        PhoneDeviceSpec("iphone_14", "iPhone 14", "iPhone 14", R.drawable.ic_phone_apple, "17_6", "iOS 17.6", "iPhone14,7", isIos = true, platform = "iPhone", vendor = "Apple Computer, Inc.", screenWidth = 390, screenHeight = 844, dpr = 3.0f, hardwareConcurrency = 6, deviceMemoryGb = 6),
        PhoneDeviceSpec("pixel_9", "Pixel 9 Pro", "Pixel 9 Pro", R.drawable.ic_phone_pixel, "15", "Android 15", "Pixel 9 Pro", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 16),
        PhoneDeviceSpec("pixel_8", "Pixel 8", "Pixel 8", R.drawable.ic_phone_pixel, "15", "Android 15", "Pixel 8", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 2.625f, hardwareConcurrency = 8, deviceMemoryGb = 8),
        PhoneDeviceSpec("xiaomi_14", "Xiaomi 14 Pro", "Xiaomi 14 Pro", R.drawable.ic_phone_xiaomi, "14", "Android 14", "23116PN5BC", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 393, screenHeight = 873, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("redmi_13_pro", "Redmi Note 13 Pro", "Redmi Note 13 Pro", R.drawable.ic_phone_redmi, "13", "Android 13", "2312DRA50G", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 393, screenHeight = 873, dpr = 2.75f, hardwareConcurrency = 8, deviceMemoryGb = 8),
        PhoneDeviceSpec("redmi_13c", "Redmi 13C", "Redmi 13C", R.drawable.ic_phone_redmi, "13", "Android 13", "23100RN82L", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 360, screenHeight = 800, dpr = 2.0f, hardwareConcurrency = 8, deviceMemoryGb = 6),
        PhoneDeviceSpec("poco_x6", "POCO X6 Pro", "POCO X6 Pro", R.drawable.ic_phone_poco, "14", "Android 14", "2311DRK48G", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 406, screenHeight = 902, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("oneplus_12", "OnePlus 12", "OnePlus 12", R.drawable.ic_phone_oneplus, "14", "Android 14", "CPH2583", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 919, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 16),
        PhoneDeviceSpec("vivo_v30", "Vivo V30", "Vivo V30", R.drawable.ic_phone_vivo, "14", "Android 14", "V2318", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 393, screenHeight = 873, dpr = 2.75f, hardwareConcurrency = 8, deviceMemoryGb = 8),
        PhoneDeviceSpec("oppo_reno12", "Oppo Reno 12", "Oppo Reno 12", R.drawable.ic_phone_oppo, "14", "Android 14", "CPH2625", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 393, screenHeight = 873, dpr = 2.75f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("realme_12", "Realme 12 Pro", "Realme 12 Pro", R.drawable.ic_phone_realme, "14", "Android 14", "RMX3842", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 393, screenHeight = 873, dpr = 2.75f, hardwareConcurrency = 8, deviceMemoryGb = 8),
        PhoneDeviceSpec("moto_edge50", "Motorola Edge 50", "Moto Edge 50", R.drawable.ic_phone_motorola, "14", "Android 14", "XT2407-1", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 2.75f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("nothing_2", "Nothing Phone (2)", "Nothing Phone 2", R.drawable.ic_phone_nothing, "14", "Android 14", "A065", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 2.625f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("tecno_camon30", "Tecno Camon 30", "Tecno Camon 30", R.drawable.ic_phone_tecno, "14", "Android 14", "CL6", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 393, screenHeight = 873, dpr = 2.625f, hardwareConcurrency = 8, deviceMemoryGb = 8),
        PhoneDeviceSpec("infinix_note40", "Infinix Note 40", "Infinix Note 40", R.drawable.ic_phone_infinix, "14", "Android 14", "X6853", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 393, screenHeight = 873, dpr = 2.625f, hardwareConcurrency = 8, deviceMemoryGb = 8)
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
        val browser = browsers.firstOrNull { it.id == browserId } ?: browsers.first()
        val phone = phones.firstOrNull { it.id == phoneId } ?: phones.first()

        val mobileUa = when {
            phone.isDesktopOnly -> browser.desktopUa
            browser.id == "firefox" && phone.isIos ->
                "Mozilla/5.0 (iPhone; CPU iPhone OS ${phone.androidVersion} like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) FxiOS/133.0 Mobile/15E148 Safari/605.1.15"
            browser.id == "firefox" ->
                "Mozilla/5.0 (Android ${phone.androidVersion}; Mobile; rv:133.0) Gecko/133.0 Firefox/133.0"
            browser.id == "safari" || phone.isIos -> {
                val osVerDot = phone.androidVersion.replace("_", ".")
                "Mozilla/5.0 (iPhone; CPU iPhone OS ${if (phone.isIos) phone.androidVersion else "18_2"} like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/${if (phone.isIos) osVerDot else "18.2"} Mobile/15E148 Safari/604.1"
            }
            browser.id == "samsung" ->
                "Mozilla/5.0 (Linux; Android ${phone.androidVersion}; ${phone.modelCode}) AppleWebKit/537.36 (KHTML, like Gecko) SamsungBrowser/27.0 Chrome/125.0.0.0 Mobile Safari/537.36"
            else ->
                "Mozilla/5.0 (Linux; Android ${phone.androidVersion}; ${phone.modelCode}) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.135 Mobile Safari/537.36${browser.uaSuffix}"
        }

        val effectivePlatform = if (browser.id == "safari" && !phone.isIos && !phone.isDesktopOnly) "iPhone" else phone.platform
        val effectiveVendor = when {
            browser.id == "firefox" -> ""
            browser.id == "safari" || phone.isIos -> "Apple Computer, Inc."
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
