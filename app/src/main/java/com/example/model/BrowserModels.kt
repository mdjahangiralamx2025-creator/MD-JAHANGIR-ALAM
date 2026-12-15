package com.example.model

import java.util.UUID

enum class ProxyScheme(val prefix: String, val label: String) {
    HTTP("http", "HTTP"),
    HTTPS("https", "HTTPS"),
    SOCKS5("socks5", "SOCKS5")
}

enum class NameRegion(val label: String, val flagCode: String) {
    ALL("All (BD/PK/UK/DE)", "ALL"),
    BANGLADESH("Bangladesh", "BD"),
    PAKISTAN("Pakistan", "PK"),
    UK("United Kingdom", "UK"),
    GERMANY("Germany", "DE")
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
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36 OPR/114.0.0.0"
    private const val OPERA_DESKTOP_MAC =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36 OPR/114.0.0.0"

    val presets: List<DeviceProfile> = listOf(
        DeviceProfile(
            id = "opera_s24",
            name = "Opera • Galaxy S24 Ultra",
            osBadge = "Opera 84 • Android 14",
            mobileUserAgent = "Mozilla/5.0 (Linux; Android 14; SM-S928B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/129.0.6668.100 Mobile Safari/537.36 OPR/84.2.4446.81475",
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
            id = "opera_pixel9",
            name = "Opera • Pixel 9 Pro",
            osBadge = "Opera 84 • Android 15",
            mobileUserAgent = "Mozilla/5.0 (Linux; Android 15; Pixel 9 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.6723.86 Mobile Safari/537.36 OPR/84.1.4446.81320",
            desktopUserAgent = OPERA_DESKTOP_WIN,
            platform = "Linux armv8l",
            vendor = "Google Inc.",
            screenWidth = 412,
            screenHeight = 915,
            dpr = 3.0f,
            hardwareConcurrency = 8,
            deviceMemoryGb = 16
        ),
        DeviceProfile(
            id = "opera_xiaomi14",
            name = "Opera • Xiaomi 14 Pro",
            osBadge = "Opera 83 • Android 14",
            mobileUserAgent = "Mozilla/5.0 (Linux; Android 14; 23116PN5BC) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.6613.146 Mobile Safari/537.36 OPR/83.0.4390.81121",
            desktopUserAgent = OPERA_DESKTOP_WIN,
            platform = "Linux armv8l",
            vendor = "Google Inc.",
            screenWidth = 393,
            screenHeight = 873,
            dpr = 3.0f,
            hardwareConcurrency = 8,
            deviceMemoryGb = 12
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
            id = "opera_a55",
            name = "Opera Mini • Galaxy A55",
            osBadge = "Opera 82 • Android 14",
            mobileUserAgent = "Mozilla/5.0 (Linux; Android 14; SM-A556E) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/127.0.6533.103 Mobile Safari/537.36 OPR/82.1.4342.80550",
            desktopUserAgent = OPERA_DESKTOP_WIN,
            platform = "Linux armv8l",
            vendor = "Google Inc.",
            screenWidth = 384,
            screenHeight = 854,
            dpr = 2.75f,
            hardwareConcurrency = 8,
            deviceMemoryGb = 8
        ),
        DeviceProfile(
            id = "opera_redmi",
            name = "Opera • Redmi Note 13 Pro",
            osBadge = "Opera 83 • Android 13",
            mobileUserAgent = "Mozilla/5.0 (Linux; Android 13; 2312DRA50G) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.6613.146 Mobile Safari/537.36 OPR/83.2.4390.81295",
            desktopUserAgent = OPERA_DESKTOP_WIN,
            platform = "Linux armv8l",
            vendor = "Google Inc.",
            screenWidth = 393,
            screenHeight = 873,
            dpr = 2.75f,
            hardwareConcurrency = 8,
            deviceMemoryGb = 8
        ),
        DeviceProfile(
            id = "opera_ios16",
            name = "Opera Touch • iPhone 16 Pro",
            osBadge = "Opera iOS 18.1",
            mobileUserAgent = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) OPT/5.2.0 Mobile/15E148 Safari/605.1.15",
            desktopUserAgent = OPERA_DESKTOP_MAC,
            platform = "iPhone",
            vendor = "Apple Computer, Inc.",
            screenWidth = 402,
            screenHeight = 874,
            dpr = 3.0f,
            hardwareConcurrency = 6,
            deviceMemoryGb = 8
        ),
        DeviceProfile(
            id = "opera_desktop",
            name = "Opera One • Windows 11 PC",
            osBadge = "Opera 114 Desktop",
            mobileUserAgent = OPERA_DESKTOP_WIN,
            desktopUserAgent = OPERA_DESKTOP_WIN,
            platform = "Win32",
            vendor = "Google Inc.",
            screenWidth = 1920,
            screenHeight = 1080,
            dpr = 1.0f,
            hardwareConcurrency = 8,
            deviceMemoryGb = 16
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
