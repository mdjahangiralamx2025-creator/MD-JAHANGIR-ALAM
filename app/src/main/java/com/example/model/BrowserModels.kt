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
    private const val TOR_DESKTOP_WIN =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0"
    private const val EDGE_DESKTOP_WIN =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36 Edg/131.0.0.0"
    private const val YANDEX_DESKTOP_WIN =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 YaBrowser/24.10.1.0 Safari/537.36"

    // 24 real web browsers with distinct logos & compatible User-Agents
    val browsers: List<BrowserBrand> = listOf(
        BrowserBrand("opera", "Opera", "Opera", R.drawable.ic_browser_opera, OPERA_DESKTOP_WIN, " OPR/85.1.4480.82110"),
        BrowserBrand("chrome", "Chrome", "Chrome", R.drawable.ic_browser_chrome, CHROME_DESKTOP_WIN, ""),
        BrowserBrand("kiwi", "Kiwi Browser", "Kiwi", R.drawable.ic_browser_kiwi, CHROME_DESKTOP_WIN, ""),
        BrowserBrand("quetta", "Quetta Browser", "Quetta", R.drawable.ic_browser_quetta, CHROME_DESKTOP_WIN, ""),
        BrowserBrand("lemur", "Lemur Browser", "Lemur", R.drawable.ic_browser_lemur, CHROME_DESKTOP_WIN, ""),
        BrowserBrand("brave", "Brave", "Brave", R.drawable.ic_browser_brave, CHROME_DESKTOP_WIN, ""),
        BrowserBrand("safari", "Safari", "Safari", R.drawable.ic_browser_safari, SAFARI_DESKTOP_MAC, ""),
        BrowserBrand("firefox", "Firefox", "Firefox", R.drawable.ic_browser_firefox, FIREFOX_DESKTOP_WIN, ""),
        BrowserBrand("edge", "Edge", "Edge", R.drawable.ic_browser_edge, EDGE_DESKTOP_WIN, " EdgA/131.0.2903.78"),
        BrowserBrand("samsung", "Samsung Internet", "Samsung", R.drawable.ic_browser_samsung, CHROME_DESKTOP_WIN, ""),
        BrowserBrand("yandex", "Yandex Browser", "Yandex", R.drawable.ic_browser_yandex, YANDEX_DESKTOP_WIN, " YaBrowser/24.10.1.121.00"),
        BrowserBrand("uc", "UC Browser", "UC Browser", R.drawable.ic_browser_uc, CHROME_DESKTOP_WIN, " UCBrowser/15.5.0.1419"),
        BrowserBrand("tor", "Tor Browser", "Tor", R.drawable.ic_browser_tor, TOR_DESKTOP_WIN, ""),
        BrowserBrand("ddg", "DuckDuckGo", "DuckDuckGo", R.drawable.ic_browser_ddg, CHROME_DESKTOP_WIN, " DuckDuckGo/5"),
        BrowserBrand("vivaldi", "Vivaldi", "Vivaldi", R.drawable.ic_browser_vivaldi, CHROME_DESKTOP_WIN, " Vivaldi/7.0.3505.84"),
        BrowserBrand("opera_gx", "Opera GX", "Opera GX", R.drawable.ic_browser_opera_gx, OPERA_DESKTOP_WIN, " OPR/84.0.4446.81200"),
        BrowserBrand("mi_browser", "Mi Browser", "Mi Browser", R.drawable.ic_browser_mi, CHROME_DESKTOP_WIN, " MiuiBrowser/14.41.0"),
        BrowserBrand("via", "Via Browser", "Via", R.drawable.ic_browser_via, CHROME_DESKTOP_WIN, " Via/5.7.1"),
        BrowserBrand("aloha", "Aloha Browser", "Aloha", R.drawable.ic_browser_aloha, CHROME_DESKTOP_WIN, " AlohaBrowser/6.3.1"),
        BrowserBrand("soul", "Soul Browser", "Soul", R.drawable.ic_browser_soul, CHROME_DESKTOP_WIN, " SoulBrowser/1.4.0"),
        BrowserBrand("puffin", "Puffin Browser", "Puffin", R.drawable.ic_browser_puffin, CHROME_DESKTOP_WIN, " Puffin/9.10.0.51791AP"),
        BrowserBrand("dolphin", "Dolphin Browser", "Dolphin", R.drawable.ic_browser_dolphin, CHROME_DESKTOP_WIN, " Dolphin/12.3.1"),
        BrowserBrand("phoenix", "Phoenix Browser", "Phoenix", R.drawable.ic_browser_phoenix, CHROME_DESKTOP_WIN, " Phoenix/14.2.0"),
        BrowserBrand("arc", "Arc Search", "Arc", R.drawable.ic_browser_arc, CHROME_DESKTOP_WIN, " ArcMobile/1.0")
    )

    // 51 real phone & tablet models across 22 global brands with logos + model & OS info
    val phones: List<PhoneDeviceSpec> = listOf(
        // Samsung
        PhoneDeviceSpec("s25_ultra", "Galaxy S25 Ultra", "Galaxy S25 Ultra", R.drawable.ic_phone_samsung, "15", "Android 15", "SM-S938B", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("s24_ultra", "Galaxy S24 Ultra", "Galaxy S24 Ultra", R.drawable.ic_phone_samsung, "14", "Android 14", "SM-S928B", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("s23_ultra", "Galaxy S23 Ultra", "Galaxy S23 Ultra", R.drawable.ic_phone_samsung, "14", "Android 14", "SM-S918B", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("z_fold6", "Galaxy Z Fold 6", "Galaxy Z Fold 6", R.drawable.ic_phone_samsung, "14", "Android 14", "SM-F956B", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 420, screenHeight = 920, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("a55", "Galaxy A55 5G", "Galaxy A55 5G", R.drawable.ic_phone_samsung, "14", "Android 14", "SM-A556E", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 892, dpr = 2.625f, hardwareConcurrency = 8, deviceMemoryGb = 8),
        PhoneDeviceSpec("a54", "Galaxy A54 5G", "Galaxy A54 5G", R.drawable.ic_phone_samsung, "14", "Android 14", "SM-A546E", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 892, dpr = 2.625f, hardwareConcurrency = 8, deviceMemoryGb = 8),
        PhoneDeviceSpec("a15", "Galaxy A15 5G", "Galaxy A15 5G", R.drawable.ic_phone_samsung, "14", "Android 14", "SM-A156E", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 384, screenHeight = 854, dpr = 2.0f, hardwareConcurrency = 8, deviceMemoryGb = 6),
        // Apple
        PhoneDeviceSpec("iphone_16_pro_max", "iPhone 16 Pro Max", "iPhone 16 Pro Max", R.drawable.ic_phone_apple, "18_2", "iOS 18.2", "iPhone17,2", isIos = true, platform = "iPhone", vendor = "Apple Computer, Inc.", screenWidth = 440, screenHeight = 956, dpr = 3.0f, hardwareConcurrency = 6, deviceMemoryGb = 8),
        PhoneDeviceSpec("iphone_16", "iPhone 16 Pro", "iPhone 16 Pro", R.drawable.ic_phone_apple, "18_2", "iOS 18.2", "iPhone17,1", isIos = true, platform = "iPhone", vendor = "Apple Computer, Inc.", screenWidth = 402, screenHeight = 874, dpr = 3.0f, hardwareConcurrency = 6, deviceMemoryGb = 8),
        PhoneDeviceSpec("iphone_15", "iPhone 15 Pro", "iPhone 15 Pro", R.drawable.ic_phone_apple, "17_7", "iOS 17.7", "iPhone16,1", isIos = true, platform = "iPhone", vendor = "Apple Computer, Inc.", screenWidth = 393, screenHeight = 852, dpr = 3.0f, hardwareConcurrency = 6, deviceMemoryGb = 8),
        PhoneDeviceSpec("iphone_15_base", "iPhone 15", "iPhone 15", R.drawable.ic_phone_apple, "17_7", "iOS 17.7", "iPhone15,4", isIos = true, platform = "iPhone", vendor = "Apple Computer, Inc.", screenWidth = 393, screenHeight = 852, dpr = 3.0f, hardwareConcurrency = 6, deviceMemoryGb = 6),
        PhoneDeviceSpec("iphone_14", "iPhone 14", "iPhone 14", R.drawable.ic_phone_apple, "17_6", "iOS 17.6", "iPhone14,7", isIos = true, platform = "iPhone", vendor = "Apple Computer, Inc.", screenWidth = 390, screenHeight = 844, dpr = 3.0f, hardwareConcurrency = 6, deviceMemoryGb = 6),
        PhoneDeviceSpec("iphone_13", "iPhone 13", "iPhone 13", R.drawable.ic_phone_apple, "17_5", "iOS 17.5", "iPhone14,5", isIos = true, platform = "iPhone", vendor = "Apple Computer, Inc.", screenWidth = 390, screenHeight = 844, dpr = 3.0f, hardwareConcurrency = 6, deviceMemoryGb = 4),
        PhoneDeviceSpec("ipad_pro_m4", "iPad Pro M4", "iPad Pro M4", R.drawable.ic_phone_apple, "18_2", "iPadOS 18.2", "iPad16,3", isIos = true, platform = "iPad", vendor = "Apple Computer, Inc.", screenWidth = 1024, screenHeight = 1366, dpr = 2.0f, hardwareConcurrency = 8, deviceMemoryGb = 16),
        // Google Pixel
        PhoneDeviceSpec("pixel_9_pro_xl", "Pixel 9 Pro XL", "Pixel 9 Pro XL", R.drawable.ic_phone_pixel, "15", "Android 15", "Pixel 9 Pro XL", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 448, screenHeight = 998, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 16),
        PhoneDeviceSpec("pixel_9", "Pixel 9 Pro", "Pixel 9 Pro", R.drawable.ic_phone_pixel, "15", "Android 15", "Pixel 9 Pro", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 16),
        PhoneDeviceSpec("pixel_8", "Pixel 8", "Pixel 8", R.drawable.ic_phone_pixel, "15", "Android 15", "Pixel 8", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 2.625f, hardwareConcurrency = 8, deviceMemoryGb = 8),
        PhoneDeviceSpec("pixel_7_pro", "Pixel 7 Pro", "Pixel 7 Pro", R.drawable.ic_phone_pixel, "14", "Android 14", "Pixel 7 Pro", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 892, dpr = 3.5f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        // Xiaomi / Redmi / POCO
        PhoneDeviceSpec("xiaomi_15_pro", "Xiaomi 15 Pro", "Xiaomi 15 Pro", R.drawable.ic_phone_xiaomi, "15", "Android 15", "24101PNB7C", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 393, screenHeight = 873, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 16),
        PhoneDeviceSpec("xiaomi_14", "Xiaomi 14 Pro", "Xiaomi 14 Pro", R.drawable.ic_phone_xiaomi, "14", "Android 14", "23116PN5BC", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 393, screenHeight = 873, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("redmi_14_pro", "Redmi Note 14 Pro", "Redmi Note 14 Pro", R.drawable.ic_phone_redmi, "14", "Android 14", "24090RA29G", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 393, screenHeight = 873, dpr = 2.75f, hardwareConcurrency = 8, deviceMemoryGb = 8),
        PhoneDeviceSpec("redmi_13_pro", "Redmi Note 13 Pro", "Redmi Note 13 Pro", R.drawable.ic_phone_redmi, "13", "Android 13", "2312DRA50G", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 393, screenHeight = 873, dpr = 2.75f, hardwareConcurrency = 8, deviceMemoryGb = 8),
        PhoneDeviceSpec("redmi_14c", "Redmi 14C", "Redmi 14C", R.drawable.ic_phone_redmi, "14", "Android 14", "2409BRN2CL", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 360, screenHeight = 820, dpr = 2.0f, hardwareConcurrency = 8, deviceMemoryGb = 6),
        PhoneDeviceSpec("redmi_13c", "Redmi 13C", "Redmi 13C", R.drawable.ic_phone_redmi, "13", "Android 13", "23100RN82L", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 360, screenHeight = 800, dpr = 2.0f, hardwareConcurrency = 8, deviceMemoryGb = 6),
        PhoneDeviceSpec("poco_f6_pro", "POCO F6 Pro", "POCO F6 Pro", R.drawable.ic_phone_poco, "14", "Android 14", "23113RKC6G", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 406, screenHeight = 902, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("poco_x6", "POCO X6 Pro", "POCO X6 Pro", R.drawable.ic_phone_poco, "14", "Android 14", "2311DRK48G", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 406, screenHeight = 902, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        // OnePlus
        PhoneDeviceSpec("oneplus_13", "OnePlus 13", "OnePlus 13", R.drawable.ic_phone_oneplus, "15", "Android 15", "CPH2653", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 919, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 16),
        PhoneDeviceSpec("oneplus_12", "OnePlus 12", "OnePlus 12", R.drawable.ic_phone_oneplus, "14", "Android 14", "CPH2583", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 919, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 16),
        PhoneDeviceSpec("oneplus_nord4", "OnePlus Nord 4", "OnePlus Nord 4", R.drawable.ic_phone_oneplus, "14", "Android 14", "CPH2663", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 2.75f, hardwareConcurrency = 8, deviceMemoryGb = 8),
        // Vivo & iQOO
        PhoneDeviceSpec("vivo_x200_pro", "Vivo X200 Pro", "Vivo X200 Pro", R.drawable.ic_phone_vivo, "15", "Android 15", "V2413", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 16),
        PhoneDeviceSpec("vivo_v30", "Vivo V30", "Vivo V30", R.drawable.ic_phone_vivo, "14", "Android 14", "V2318", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 393, screenHeight = 873, dpr = 2.75f, hardwareConcurrency = 8, deviceMemoryGb = 8),
        PhoneDeviceSpec("iqoo_13", "iQOO 13 5G", "iQOO 13", R.drawable.ic_phone_iqoo, "15", "Android 15", "I2401", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 16),
        // Oppo & Realme
        PhoneDeviceSpec("oppo_find_x8", "Oppo Find X8 Pro", "Oppo Find X8 Pro", R.drawable.ic_phone_oppo, "15", "Android 15", "CPH2659", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 16),
        PhoneDeviceSpec("oppo_reno12", "Oppo Reno 12", "Oppo Reno 12", R.drawable.ic_phone_oppo, "14", "Android 14", "CPH2625", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 393, screenHeight = 873, dpr = 2.75f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("oppo_a79", "Oppo A79 5G", "Oppo A79 5G", R.drawable.ic_phone_oppo, "14", "Android 14", "CPH2557", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 384, screenHeight = 854, dpr = 2.25f, hardwareConcurrency = 8, deviceMemoryGb = 8),
        PhoneDeviceSpec("realme_gt6", "Realme GT 6", "Realme GT 6", R.drawable.ic_phone_realme, "14", "Android 14", "RMX3851", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("realme_12", "Realme 12 Pro", "Realme 12 Pro", R.drawable.ic_phone_realme, "14", "Android 14", "RMX3842", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 393, screenHeight = 873, dpr = 2.75f, hardwareConcurrency = 8, deviceMemoryGb = 8),
        // Huawei & Honor
        PhoneDeviceSpec("huawei_pura70", "Huawei Pura 70 Pro", "Huawei Pura 70", R.drawable.ic_phone_huawei, "12", "Android 12", "HBN-LX9", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("honor_magic6", "Honor Magic 6 Pro", "Honor Magic 6", R.drawable.ic_phone_honor, "14", "Android 14", "BVL-N49", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 3.0f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("honor_200_pro", "Honor 200 Pro", "Honor 200 Pro", R.drawable.ic_phone_honor, "14", "Android 14", "ELP-NX9", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 393, screenHeight = 873, dpr = 2.75f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        // ASUS, Sony, RedMagic, Nothing, Motorola
        PhoneDeviceSpec("rog_phone_8", "ASUS ROG Phone 8", "ROG Phone 8", R.drawable.ic_phone_asus, "14", "Android 14", "ASUS_AI2401", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 2.625f, hardwareConcurrency = 8, deviceMemoryGb = 16),
        PhoneDeviceSpec("xperia_1_vi", "Sony Xperia 1 VI", "Xperia 1 VI", R.drawable.ic_phone_sony, "14", "Android 14", "XQ-EC54", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 892, dpr = 2.625f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("redmagic_9_pro", "RedMagic 9 Pro", "RedMagic 9 Pro", R.drawable.ic_phone_redmagic, "14", "Android 14", "NX769J", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 2.75f, hardwareConcurrency = 8, deviceMemoryGb = 16),
        PhoneDeviceSpec("moto_edge50", "Motorola Edge 50", "Moto Edge 50", R.drawable.ic_phone_motorola, "14", "Android 14", "XT2407-1", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 2.75f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("nothing_2", "Nothing Phone (2)", "Nothing Phone 2", R.drawable.ic_phone_nothing, "14", "Android 14", "A065", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 2.625f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("nothing_2a", "Nothing Phone (2a)", "Nothing Phone 2a", R.drawable.ic_phone_nothing, "14", "Android 14", "A142", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 412, screenHeight = 915, dpr = 2.625f, hardwareConcurrency = 8, deviceMemoryGb = 8),
        // Tecno, Infinix, Nokia, Itel
        PhoneDeviceSpec("tecno_camon30", "Tecno Camon 30", "Tecno Camon 30", R.drawable.ic_phone_tecno, "14", "Android 14", "CL6", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 393, screenHeight = 873, dpr = 2.625f, hardwareConcurrency = 8, deviceMemoryGb = 8),
        PhoneDeviceSpec("infinix_gt20", "Infinix GT 20 Pro", "Infinix GT 20", R.drawable.ic_phone_infinix, "14", "Android 14", "X6871", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 393, screenHeight = 873, dpr = 2.625f, hardwareConcurrency = 8, deviceMemoryGb = 12),
        PhoneDeviceSpec("infinix_note40", "Infinix Note 40", "Infinix Note 40", R.drawable.ic_phone_infinix, "14", "Android 14", "X6853", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 393, screenHeight = 873, dpr = 2.625f, hardwareConcurrency = 8, deviceMemoryGb = 8),
        PhoneDeviceSpec("nokia_g42", "Nokia G42 5G", "Nokia G42 5G", R.drawable.ic_phone_nokia, "14", "Android 14", "TA-1581", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 360, screenHeight = 806, dpr = 2.0f, hardwareConcurrency = 8, deviceMemoryGb = 6),
        PhoneDeviceSpec("itel_s24", "Itel S24", "Itel S24", R.drawable.ic_phone_itel, "14", "Android 14", "S666LN", platform = "Linux armv8l", vendor = "Google Inc.", screenWidth = 360, screenHeight = 800, dpr = 2.0f, hardwareConcurrency = 8, deviceMemoryGb = 8)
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
        val isFirefoxFamily = browser.id == "firefox" || browser.id == "tor"
        val isIpad = phone.platform == "iPad"

        val mobileUa = when {
            phone.isDesktopOnly -> browser.desktopUa
            isFirefoxFamily && phone.isIos -> {
                val ver = if (browser.id == "tor") "128.0" else "133.0"
                if (isIpad) {
                    "Mozilla/5.0 (iPad; CPU OS ${phone.androidVersion} like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) FxiOS/$ver Mobile/15E148 Safari/605.1.15"
                } else {
                    "Mozilla/5.0 (iPhone; CPU iPhone OS ${phone.androidVersion} like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) FxiOS/$ver Mobile/15E148 Safari/605.1.15"
                }
            }
            isFirefoxFamily -> {
                val ver = if (browser.id == "tor") "128.0" else "133.0"
                "Mozilla/5.0 (Android ${phone.androidVersion}; Mobile; rv:$ver) Gecko/$ver Firefox/$ver"
            }
            browser.id == "safari" || phone.isIos -> {
                val osVerDot = phone.androidVersion.replace("_", ".")
                if (isIpad) {
                    "Mozilla/5.0 (iPad; CPU OS ${phone.androidVersion} like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/$osVerDot Mobile/15E148 Safari/604.1"
                } else {
                    "Mozilla/5.0 (iPhone; CPU iPhone OS ${if (phone.isIos) phone.androidVersion else "18_2"} like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/${if (phone.isIos) osVerDot else "18.2"} Mobile/15E148 Safari/604.1"
                }
            }
            browser.id == "samsung" ->
                "Mozilla/5.0 (Linux; Android ${phone.androidVersion}; ${phone.modelCode}) AppleWebKit/537.36 (KHTML, like Gecko) SamsungBrowser/27.0 Chrome/125.0.0.0 Mobile Safari/537.36"
            else ->
                "Mozilla/5.0 (Linux; Android ${phone.androidVersion}; ${phone.modelCode}) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.135 Mobile Safari/537.36${browser.uaSuffix}"
        }

        val effectivePlatform = if (browser.id == "safari" && !phone.isIos && !phone.isDesktopOnly) "iPhone" else phone.platform
        val effectiveVendor = when {
            isFirefoxFamily -> ""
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
