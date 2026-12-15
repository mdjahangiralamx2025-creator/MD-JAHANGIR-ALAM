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

data class SheetEntry(
    val id: String = UUID.randomUUID().toString(),
    val sessionLabel: String,
    val fullName: String,
    val username: String,
    val note: String,
    val cookies: String,
    val proxyUsed: String,
    val exitIp: String,
    val deviceName: String,
    val status: String,
    val createdAt: Long = System.currentTimeMillis()
)

object DeviceProfileCatalog {
    private const val DESKTOP_CHROME_WIN =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    private const val DESKTOP_CHROME_MAC =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    val presets: List<DeviceProfile> = listOf(
        DeviceProfile(
            id = "s24_ultra",
            name = "Samsung Galaxy S24 Ultra",
            osBadge = "Android 14",
            mobileUserAgent = "Mozilla/5.0 (Linux; Android 14; SM-S928B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.135 Mobile Safari/537.36",
            desktopUserAgent = DESKTOP_CHROME_WIN,
            platform = "Linux armv8l",
            screenWidth = 412,
            screenHeight = 915,
            dpr = 3.0f,
            hardwareConcurrency = 8,
            deviceMemoryGb = 12
        ),
        DeviceProfile(
            id = "pixel_9_pro",
            name = "Google Pixel 9 Pro",
            osBadge = "Android 15",
            mobileUserAgent = "Mozilla/5.0 (Linux; Android 15; Pixel 9 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.104 Mobile Safari/537.36",
            desktopUserAgent = DESKTOP_CHROME_WIN,
            platform = "Linux armv8l",
            screenWidth = 412,
            screenHeight = 915,
            dpr = 3.0f,
            hardwareConcurrency = 8,
            deviceMemoryGb = 16
        ),
        DeviceProfile(
            id = "xiaomi_14",
            name = "Xiaomi 14 Pro",
            osBadge = "Android 14",
            mobileUserAgent = "Mozilla/5.0 (Linux; Android 14; 23116PN5BC) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.6723.86 Mobile Safari/537.36",
            desktopUserAgent = DESKTOP_CHROME_WIN,
            platform = "Linux armv8l",
            screenWidth = 393,
            screenHeight = 873,
            dpr = 3.0f,
            hardwareConcurrency = 8,
            deviceMemoryGb = 12
        ),
        DeviceProfile(
            id = "oneplus_12",
            name = "OnePlus 12",
            osBadge = "Android 14",
            mobileUserAgent = "Mozilla/5.0 (Linux; Android 14; CPH2583) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/129.0.6668.100 Mobile Safari/537.36",
            desktopUserAgent = DESKTOP_CHROME_WIN,
            platform = "Linux armv8l",
            screenWidth = 412,
            screenHeight = 919,
            dpr = 3.0f,
            hardwareConcurrency = 8,
            deviceMemoryGb = 16
        ),
        DeviceProfile(
            id = "galaxy_a55",
            name = "Samsung Galaxy A55 5G",
            osBadge = "Android 14",
            mobileUserAgent = "Mozilla/5.0 (Linux; Android 14; SM-A556E) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.6723.102 Mobile Safari/537.36",
            desktopUserAgent = DESKTOP_CHROME_WIN,
            platform = "Linux armv8l",
            screenWidth = 384,
            screenHeight = 854,
            dpr = 2.75f,
            hardwareConcurrency = 8,
            deviceMemoryGb = 8
        ),
        DeviceProfile(
            id = "iphone_16_pro",
            name = "iPhone 16 Pro",
            osBadge = "iOS 18.1",
            mobileUserAgent = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1",
            desktopUserAgent = DESKTOP_CHROME_MAC,
            platform = "iPhone",
            screenWidth = 402,
            screenHeight = 874,
            dpr = 3.0f,
            hardwareConcurrency = 6,
            deviceMemoryGb = 8
        ),
        DeviceProfile(
            id = "iphone_15",
            name = "iPhone 15",
            osBadge = "iOS 17.6",
            mobileUserAgent = "Mozilla/5.0 (iPhone; CPU iPhone OS 17_6_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.6 Mobile/15E148 Safari/604.1",
            desktopUserAgent = DESKTOP_CHROME_MAC,
            platform = "iPhone",
            screenWidth = 393,
            screenHeight = 852,
            dpr = 3.0f,
            hardwareConcurrency = 6,
            deviceMemoryGb = 6
        ),
        DeviceProfile(
            id = "redmi_note_13",
            name = "Redmi Note 13 Pro",
            osBadge = "Android 13",
            mobileUserAgent = "Mozilla/5.0 (Linux; Android 13; 2312DRA50G) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.6613.146 Mobile Safari/537.36",
            desktopUserAgent = DESKTOP_CHROME_WIN,
            platform = "Linux armv8l",
            screenWidth = 393,
            screenHeight = 873,
            dpr = 2.75f,
            hardwareConcurrency = 8,
            deviceMemoryGb = 8
        )
    )

    fun findOrDefault(id: String, customUa: String): DeviceProfile {
        if (id == "custom" && customUa.isNotBlank()) {
            return DeviceProfile(
                id = "custom",
                name = "Custom User-Agent",
                osBadge = "Custom",
                mobileUserAgent = customUa,
                desktopUserAgent = DESKTOP_CHROME_WIN,
                platform = "Linux armv8l",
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
