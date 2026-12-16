package com.example.model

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
    val isCustom: Boolean = false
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
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Safari/605.1.15"

    val presets: List<DeviceProfile> = listOf(
        DeviceProfile(
            id = "opera_s24",
            name = "Opera • Galaxy S24 Ultra",
            osBadge = "Opera 85 • Android 14",
            mobileUserAgent = "Mozilla/5.0 (Linux; Android 14; SM-S928B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.6723.102 Mobile Safari/537.36 OPR/85.1.4480.82110",
            desktopUserAgent = OPERA_DESKTOP_WIN,
            platform = "Linux armv8l",
            vendor = "Google Inc.",
            screenWidth = 412,
            screenHeight = 915,
            dpr = 3.0f,
            hardwareConcurrency = 8,
            deviceMemoryGb = 12
        ),
        DeviceProfile(
            id = "brave_pixel9",
            name = "Brave • Pixel 9 Pro",
            osBadge = "Brave 1.73 • Android 15",
            mobileUserAgent = "Mozilla/5.0 (Linux; Android 15; Pixel 9 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
            desktopUserAgent = CHROME_DESKTOP_WIN,
            platform = "Linux armv8l",
            vendor = "Google Inc.",
            screenWidth = 412,
            screenHeight = 915,
            dpr = 3.0f,
            hardwareConcurrency = 8,
            deviceMemoryGb = 16
        ),
        DeviceProfile(
            id = "chrome_s24",
            name = "Chrome • Galaxy S24",
            osBadge = "Chrome 131 • Android 14",
            mobileUserAgent = "Mozilla/5.0 (Linux; Android 14; SM-S921B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.135 Mobile Safari/537.36",
            desktopUserAgent = CHROME_DESKTOP_WIN,
            platform = "Linux armv8l",
            vendor = "Google Inc.",
            screenWidth = 384,
            screenHeight = 854,
            dpr = 3.0f,
            hardwareConcurrency = 8,
            deviceMemoryGb = 8
        ),
        DeviceProfile(
            id = "safari_iphone16",
            name = "Safari • iPhone 16 Pro",
            osBadge = "Safari 18.2 • iOS 18",
            mobileUserAgent = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_2 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.2 Mobile/15E148 Safari/604.1",
            desktopUserAgent = SAFARI_DESKTOP_MAC,
            platform = "iPhone",
            vendor = "Apple Computer, Inc.",
            screenWidth = 402,
            screenHeight = 874,
            dpr = 3.0f,
            hardwareConcurrency = 6,
            deviceMemoryGb = 8
        ),
        DeviceProfile(
            id = "safari_iphone15",
            name = "Safari • iPhone 15",
            osBadge = "Safari 17.7 • iOS 17",
            mobileUserAgent = "Mozilla/5.0 (iPhone; CPU iPhone OS 17_7 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.7 Mobile/15E148 Safari/604.1",
            desktopUserAgent = SAFARI_DESKTOP_MAC,
            platform = "iPhone",
            vendor = "Apple Computer, Inc.",
            screenWidth = 393,
            screenHeight = 852,
            dpr = 3.0f,
            hardwareConcurrency = 6,
            deviceMemoryGb = 6
        ),
        DeviceProfile(
            id = "opera_gx_op12",
            name = "Opera GX • OnePlus 12",
            osBadge = "Opera GX • Android 14",
            mobileUserAgent = "Mozilla/5.0 (Linux; Android 14; CPH2583) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/129.0.6668.100 Mobile Safari/537.36 OPR/84.0.4446.81200",
            desktopUserAgent = OPERA_DESKTOP_WIN,
            platform = "Linux armv8l",
            vendor = "Google Inc.",
            screenWidth = 412,
            screenHeight = 919,
            dpr = 3.0f,
            hardwareConcurrency = 8,
            deviceMemoryGb = 16
        ),
        DeviceProfile(
            id = "samsung_internet",
            name = "Samsung Internet • S24",
            osBadge = "SBrowser 27 • Android 14",
            mobileUserAgent = "Mozilla/5.0 (Linux; Android 14; SM-S928B) AppleWebKit/537.36 (KHTML, like Gecko) SamsungBrowser/27.0 Chrome/125.0.0.0 Mobile Safari/537.36",
            desktopUserAgent = CHROME_DESKTOP_WIN,
            platform = "Linux armv8l",
            vendor = "Google Inc.",
            screenWidth = 412,
            screenHeight = 915,
            dpr = 3.0f,
            hardwareConcurrency = 8,
            deviceMemoryGb = 12
        ),
        DeviceProfile(
            id = "edge_xiaomi",
            name = "Edge • Xiaomi 14 Pro",
            osBadge = "Edge 131 • Android 14",
            mobileUserAgent = "Mozilla/5.0 (Linux; Android 14; 23116PN5BC) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36 EdgA/131.0.2903.78",
            desktopUserAgent = CHROME_DESKTOP_WIN,
            platform = "Linux armv8l",
            vendor = "Google Inc.",
            screenWidth = 393,
            screenHeight = 873,
            dpr = 3.0f,
            hardwareConcurrency = 8,
            deviceMemoryGb = 12
        ),
        DeviceProfile(
            id = "chrome_redmi",
            name = "Chrome • Redmi Note 13 Pro",
            osBadge = "Chrome 130 • Android 13",
            mobileUserAgent = "Mozilla/5.0 (Linux; Android 13; 2312DRA50G) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.6723.102 Mobile Safari/537.36",
            desktopUserAgent = CHROME_DESKTOP_WIN,
            platform = "Linux armv8l",
            vendor = "Google Inc.",
            screenWidth = 393,
            screenHeight = 873,
            dpr = 2.75f,
            hardwareConcurrency = 8,
            deviceMemoryGb = 8
        ),
        DeviceProfile(
            id = "opera_desktop",
            name = "Opera One • Windows 11 PC",
            osBadge = "Opera 115 Desktop",
            mobileUserAgent = OPERA_DESKTOP_WIN,
            desktopUserAgent = OPERA_DESKTOP_WIN,
            platform = "Win32",
            vendor = "Google Inc.",
            screenWidth = 1920,
            screenHeight = 1080,
            dpr = 1.0f,
            hardwareConcurrency = 8,
            deviceMemoryGb = 16
        ),
        DeviceProfile(
            id = "firefox_s24",
            name = "Firefox • Galaxy S24",
            osBadge = "Firefox 133 • Android 14",
            mobileUserAgent = "Mozilla/5.0 (Android 14; Mobile; rv:133.0) Gecko/133.0 Firefox/133.0",
            desktopUserAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:133.0) Gecko/20100101 Firefox/133.0",
            platform = "Linux armv8l",
            vendor = "",
            screenWidth = 412,
            screenHeight = 915,
            dpr = 3.0f,
            hardwareConcurrency = 8,
            deviceMemoryGb = 8
        ),
        DeviceProfile(
            id = "firefox_desktop",
            name = "Firefox • Windows 11 PC",
            osBadge = "Firefox 133 Desktop",
            mobileUserAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:133.0) Gecko/20100101 Firefox/133.0",
            desktopUserAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:133.0) Gecko/20100101 Firefox/133.0",
            platform = "Win32",
            vendor = "",
            screenWidth = 1920,
            screenHeight = 1080,
            dpr = 1.0f,
            hardwareConcurrency = 8,
            deviceMemoryGb = 16
        ),
        DeviceProfile(
            id = "duckduckgo_android",
            name = "DuckDuckGo • Galaxy A55",
            osBadge = "DDG Privacy • Android 14",
            mobileUserAgent = "Mozilla/5.0 (Linux; Android 14; SM-A556B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
            desktopUserAgent = CHROME_DESKTOP_WIN,
            platform = "Linux armv8l",
            vendor = "Google Inc.",
            screenWidth = 412,
            screenHeight = 892,
            dpr = 2.625f,
            hardwareConcurrency = 8,
            deviceMemoryGb = 8
        ),
        DeviceProfile(
            id = "vivaldi_pixel8",
            name = "Vivaldi • Pixel 8",
            osBadge = "Vivaldi 7.0 • Android 15",
            mobileUserAgent = "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.6723.102 Mobile Safari/537.36 Vivaldi/7.0.3505.84",
            desktopUserAgent = CHROME_DESKTOP_WIN,
            platform = "Linux armv8l",
            vendor = "Google Inc.",
            screenWidth = 412,
            screenHeight = 915,
            dpr = 2.625f,
            hardwareConcurrency = 8,
            deviceMemoryGb = 8
        ),
        DeviceProfile(
            id = "vivo_browser",
            name = "Vivo Browser • Vivo V30",
            osBadge = "VivoBrowser 17 • Android 14",
            mobileUserAgent = "Mozilla/5.0 (Linux; Android 14; V2318) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36 VivoBrowser/17.1.10.0",
            desktopUserAgent = CHROME_DESKTOP_WIN,
            platform = "Linux armv8l",
            vendor = "Google Inc.",
            screenWidth = 393,
            screenHeight = 873,
            dpr = 2.75f,
            hardwareConcurrency = 8,
            deviceMemoryGb = 8
        ),
        DeviceProfile(
            id = "oppo_browser",
            name = "Oppo Browser • Reno 12",
            osBadge = "HeyTap • Android 14",
            mobileUserAgent = "Mozilla/5.0 (Linux; Android 14; CPH2625) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36 HeyTapBrowser/45.10.2.1",
            desktopUserAgent = CHROME_DESKTOP_WIN,
            platform = "Linux armv8l",
            vendor = "Google Inc.",
            screenWidth = 393,
            screenHeight = 873,
            dpr = 2.75f,
            hardwareConcurrency = 8,
            deviceMemoryGb = 12
        ),
        DeviceProfile(
            id = "realme_browser",
            name = "Realme UI • Realme 12 Pro",
            osBadge = "Realme • Android 14",
            mobileUserAgent = "Mozilla/5.0 (Linux; Android 14; RMX3842) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/129.0.0.0 Mobile Safari/537.36",
            desktopUserAgent = CHROME_DESKTOP_WIN,
            platform = "Linux armv8l",
            vendor = "Google Inc.",
            screenWidth = 393,
            screenHeight = 873,
            dpr = 2.75f,
            hardwareConcurrency = 8,
            deviceMemoryGb = 8
        ),
        DeviceProfile(
            id = "chrome_a55",
            name = "Chrome • Galaxy A55 5G",
            osBadge = "Chrome 131 • Android 14",
            mobileUserAgent = "Mozilla/5.0 (Linux; Android 14; SM-A556E) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.135 Mobile Safari/537.36",
            desktopUserAgent = CHROME_DESKTOP_WIN,
            platform = "Linux armv8l",
            vendor = "Google Inc.",
            screenWidth = 412,
            screenHeight = 892,
            dpr = 2.625f,
            hardwareConcurrency = 8,
            deviceMemoryGb = 8
        )
    )

    fun findOrDefault(id: String, customUa: String): DeviceProfile {
        if (id == "custom" && customUa.isNotBlank()) {
            return DeviceProfile(
                id = "custom",
                name = "Custom Browser UA",
                osBadge = "Custom",
                mobileUserAgent = customUa,
                desktopUserAgent = OPERA_DESKTOP_WIN,
                platform = "Linux armv8l",
                vendor = "Google Inc.",
                screenWidth = 412,
                screenHeight = 915,
                dpr = 3.0f,
                hardwareConcurrency = 8,
                deviceMemoryGb = 8,
                isCustom = true
            )
        }
        return presets.firstOrNull { it.id == id } ?: presets.first()
    }
}
