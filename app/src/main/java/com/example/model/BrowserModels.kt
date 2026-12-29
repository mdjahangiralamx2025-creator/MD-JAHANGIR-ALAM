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

    private const val OPERA_GX_DESKTOP_WIN =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36 OPR/115.0.0.0"
    private const val YANDEX_DESKTOP_WIN =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 YaBrowser/24.12.0.0 Safari/537.36"
    private const val SAMSUNG_DESKTOP_WIN =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    private const val BRAVE_DESKTOP_WIN =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    private const val VIVALDI_DESKTOP_WIN =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    private const val SAFARI_DESKTOP_MAC =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_7_1) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Safari/605.1.15"

    // 24 browser User-Agent presets running on Android's lightweight built-in Chromium WebView engine
    val browsers: List<BrowserBrand> = listOf(
        BrowserBrand("chrome", "Chrome", "Chrome", R.drawable.ic_browser_chrome, CHROME_DESKTOP_WIN, ""),
        BrowserBrand("edge", "Edge", "Edge", R.drawable.ic_browser_edge, EDGE_DESKTOP_WIN, " EdgA/131.0.2903.70"),
        BrowserBrand("opera", "Opera", "Opera", R.drawable.ic_browser_opera, OPERA_DESKTOP_WIN, " OPR/86.0.4533.82112"),
        BrowserBrand("opera_gx", "Opera GX", "Opera GX", R.drawable.ic_browser_opera_gx, OPERA_GX_DESKTOP_WIN, " OPR/86.0.4533.82112"),
        BrowserBrand("brave", "Brave", "Brave", R.drawable.ic_browser_brave, BRAVE_DESKTOP_WIN, ""),
        BrowserBrand("vivaldi", "Vivaldi", "Vivaldi", R.drawable.ic_browser_vivaldi, VIVALDI_DESKTOP_WIN, ""),
        BrowserBrand("samsung", "Samsung Internet", "Samsung", R.drawable.ic_browser_samsung, SAMSUNG_DESKTOP_WIN, " SamsungBrowser/27.0"),
        BrowserBrand("firefox", "Firefox", "Firefox", R.drawable.ic_browser_firefox, FIREFOX_DESKTOP_WIN, ""),
        BrowserBrand("safari", "Safari", "Safari", R.drawable.ic_browser_safari, SAFARI_DESKTOP_MAC, ""),
        BrowserBrand("ddg", "DuckDuckGo", "DuckDuckGo", R.drawable.ic_browser_ddg, CHROME_DESKTOP_WIN, " DuckDuckGo/5"),
        BrowserBrand("yandex", "Yandex", "Yandex", R.drawable.ic_browser_yandex, YANDEX_DESKTOP_WIN, " YaBrowser/24.12.1.186.00 SA/3"),
        BrowserBrand("mi", "Mi Browser", "Mi Browser", R.drawable.ic_browser_mi, CHROME_DESKTOP_WIN, " MiuiBrowser/14.28.0"),
        BrowserBrand("uc", "UC Browser", "UC", R.drawable.ic_browser_uc, CHROME_DESKTOP_WIN, " UCBrowser/13.7.2.1322"),
        BrowserBrand("kiwi", "Kiwi", "Kiwi", R.drawable.ic_browser_kiwi, CHROME_DESKTOP_WIN, ""),
        BrowserBrand("dolphin", "Dolphin", "Dolphin", R.drawable.ic_browser_dolphin, CHROME_DESKTOP_WIN, ""),
        BrowserBrand("aloha", "Aloha", "Aloha", R.drawable.ic_browser_aloha, CHROME_DESKTOP_WIN, " AlohaBrowser/6.12.0"),
        BrowserBrand("arc", "Arc Search", "Arc", R.drawable.ic_browser_arc, SAFARI_DESKTOP_MAC, ""),
        BrowserBrand("lemur", "Lemur", "Lemur", R.drawable.ic_browser_lemur, CHROME_DESKTOP_WIN, ""),
        BrowserBrand("phoenix", "Phoenix", "Phoenix", R.drawable.ic_browser_phoenix, CHROME_DESKTOP_WIN, " PHX/14.5"),
        BrowserBrand("puffin", "Puffin", "Puffin", R.drawable.ic_browser_puffin, CHROME_DESKTOP_WIN, " Puffin/9.10.0"),
        BrowserBrand("quetta", "Quetta", "Quetta", R.drawable.ic_browser_quetta, CHROME_DESKTOP_WIN, ""),
        BrowserBrand("soul", "Soul", "Soul", R.drawable.ic_browser_soul, CHROME_DESKTOP_WIN, ""),
        BrowserBrand("tor", "Tor UA Preset", "Tor (UA)", R.drawable.ic_browser_tor, FIREFOX_DESKTOP_WIN, ""),
        BrowserBrand("via", "Via", "Via", R.drawable.ic_browser_via, CHROME_DESKTOP_WIN, "")
    )

    // 20 popular real phone & tablet User-Agent models with accurate dimensions, OS & platform values
    val phones: List<PhoneDeviceSpec> = listOf(
        PhoneDeviceSpec("s25_ultra", "Galaxy S25 Ultra", "S25 Ultra", R.drawable.ic_phone_samsung, "15", "Android 15", "SM-S938B", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("s24_ultra", "Galaxy S24 Ultra", "S24 Ultra", R.drawable.ic_phone_samsung, "14", "Android 14", "SM-S928B", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("iphone_16_pro_max", "iPhone 16 Pro Max", "iPhone 16 Pro Max", R.drawable.ic_phone_apple, "18_2", "iOS 18.2", "iPhone17,2", isIos = true, platform = "iPhone", vendor = "Apple Computer, Inc.", screenWidth = 440, screenHeight = 956, dpr = 3.0f, hardwareConcurrency = 6, deviceMemoryGb = 8),
        PhoneDeviceSpec("iphone_15_pro", "iPhone 15 Pro", "iPhone 15 Pro", R.drawable.ic_phone_apple, "17_7", "iOS 17.7", "iPhone16,1", isIos = true, platform = "iPhone", vendor = "Apple Computer, Inc.", screenWidth = 393, screenHeight = 852, dpr = 3.0f, hardwareConcurrency = 6, deviceMemoryGb = 8),
        PhoneDeviceSpec("pixel_9_pro_xl", "Pixel 9 Pro XL", "Pixel 9 Pro XL", R.drawable.ic_phone_pixel, "15", "Android 15", "Pixel 9 Pro XL", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 448, screenHeight = 998, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 16),
        PhoneDeviceSpec("oneplus_13", "OnePlus 13", "OnePlus 13", R.drawable.ic_phone_oneplus, "15", "Android 15", "CPH2653", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 919, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 16),
        PhoneDeviceSpec("xiaomi_15_pro", "Xiaomi 15 Pro", "Xiaomi 15 Pro", R.drawable.ic_phone_xiaomi, "15", "Android 15", "24101PNB7C", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 393, screenHeight = 873, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 16),
        PhoneDeviceSpec("redmi_note_14_pro", "Redmi Note 14 Pro", "Redmi Note 14 Pro", R.drawable.ic_phone_redmi, "14", "Android 14", "24090RA29G", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 393, screenHeight = 873, dpr = 2.75f, hardwareConcurrency = 8, deviceMemoryGb = 8),
        PhoneDeviceSpec("poco_f6_pro", "POCO F6 Pro", "POCO F6 Pro", R.drawable.ic_phone_poco, "14", "Android 14", "23113RKC6G", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("vivo_x200_pro", "Vivo X200 Pro", "Vivo X200 Pro", R.drawable.ic_phone_vivo, "15", "Android 15", "V2413", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 16),
        PhoneDeviceSpec("iqoo_13", "iQOO 13", "iQOO 13", R.drawable.ic_phone_iqoo, "15", "Android 15", "I2401", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 16),
        PhoneDeviceSpec("oppo_find_x8", "OPPO Find X8 Pro", "Find X8 Pro", R.drawable.ic_phone_oppo, "15", "Android 15", "CPH2659", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 16),
        PhoneDeviceSpec("realme_gt7_pro", "Realme GT 7 Pro", "GT 7 Pro", R.drawable.ic_phone_realme, "15", "Android 15", "RMX5011", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("nothing_phone_2a", "Nothing Phone (2a)", "Nothing 2a", R.drawable.ic_phone_nothing, "14", "Android 14", "A142", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 2.625f, hardwareConcurrency = 8, deviceMemoryGb = 8),
        PhoneDeviceSpec("rog_phone_8", "ASUS ROG Phone 8", "ROG Phone 8", R.drawable.ic_phone_asus, "14", "Android 14", "ASUS_AI2401", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 2.625f, hardwareConcurrency = 8, deviceMemoryGb = 16),
        PhoneDeviceSpec("sony_xperia_1_vi", "Sony Xperia 1 VI", "Xperia 1 VI", R.drawable.ic_phone_sony, "14", "Android 14", "XQ-EC54", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 384, screenHeight = 832, dpr = 2.8125f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("motorola_edge_50", "Motorola Edge 50 Pro", "Edge 50 Pro", R.drawable.ic_phone_motorola, "14", "Android 14", "XT2403-1", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 2.75f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("tecno_camon_30", "Tecno Camon 30 Pro", "Camon 30 Pro", R.drawable.ic_phone_tecno, "14", "Android 14", "CL8", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 2.625f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("infinix_gt_20_pro", "Infinix GT 20 Pro", "GT 20 Pro", R.drawable.ic_phone_infinix, "14", "Android 14", "X6871", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 2.625f, hardwareConcurrency = 8, deviceMemoryGb = 8),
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
            phone.isIos -> {
                val deviceToken = if (isIpad) "iPad; CPU OS ${phone.androidVersion}" else "iPhone; CPU iPhone OS ${phone.androidVersion}"
                val osVerDot = phone.androidVersion.replace("_", ".")
                when (browser.id) {
                    "firefox" ->
                        "Mozilla/5.0 ($deviceToken like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) FxiOS/133.0 Mobile/15E148 Safari/605.1.15"
                    "chrome" ->
                        "Mozilla/5.0 ($deviceToken like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) CriOS/131.0.6778.135 Mobile/15E148 Safari/604.1"
                    "edge" ->
                        "Mozilla/5.0 ($deviceToken like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) EdgiOS/131.0.2903.70 Version/$osVerDot Mobile/15E148 Safari/604.1"
                    "opera", "opera_gx" ->
                        "Mozilla/5.0 ($deviceToken like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) OPiOS/16.0.14.122059 Mobile/15E148 Safari/9537.53"
                    "ddg" ->
                        "Mozilla/5.0 ($deviceToken like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/$osVerDot Mobile/15E148 Safari/604.1 DuckDuckGo/7"
                    else ->
                        "Mozilla/5.0 ($deviceToken like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/$osVerDot Mobile/15E148 Safari/604.1"
                }
            }
            isFirefox -> {
                "Mozilla/5.0 (Android ${phone.androidVersion}; Mobile; rv:133.0) Gecko/133.0 Firefox/133.0"
            }
            browser.id == "safari" -> {
                "Mozilla/5.0 (iPhone; CPU iPhone OS 18_2 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.2 Mobile/15E148 Safari/604.1"
            }
            else ->
                "Mozilla/5.0 (Linux; Android ${phone.androidVersion}; ${phone.modelCode}) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.135 Mobile Safari/537.36${browser.uaSuffix}"
        }

        val effectivePlatform = if (browser.id == "safari" && !phone.isIos) "iPhone" else phone.platform
        val effectiveVendor = when {
            isFirefox -> ""
            phone.isIos || browser.id == "safari" -> "Apple Computer, Inc."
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
