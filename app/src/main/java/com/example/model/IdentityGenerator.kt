package com.example.model

import org.json.JSONArray
import java.util.Locale
import kotlin.random.Random

object IdentityGenerator {

    // Realistic locally-administered MAC prefixes matching real mobile/desktop NIC styles
    private val ouiPrefixes = listOf(
        listOf(0x02, 0x1A, 0x11), // Android randomized
        listOf(0xDA, 0xA1, 0x19), // Pixel / Android LAA
        listOf(0x12, 0x34, 0x88), // Galaxy LAA
        listOf(0x9E, 0x20, 0x7B), // iOS Private Wi-Fi Address
        listOf(0xF2, 0x5C, 0x4A), // OnePlus / Qualcomm LAA
        listOf(0x4E, 0x7B, 0x91)  // Xiaomi / MediaTek LAA
    )

    fun randomVirtualIdentity(deviceId: String = ""): VirtualIdentity {
        val prefix = when {
            deviceId.contains("iphone", ignoreCase = true) || deviceId.contains("safari", ignoreCase = true) ->
                ouiPrefixes[3]
            deviceId.contains("pixel", ignoreCase = true) ->
                ouiPrefixes[1]
            deviceId.contains("s24", ignoreCase = true) || deviceId.contains("samsung", ignoreCase = true) ->
                ouiPrefixes[2]
            else -> ouiPrefixes.random()
        }
        val tail = List(3) { Random.nextInt(0, 256) }
        val macBytes = prefix + tail
        val virtualMac = macBytes.joinToString(":") { "%02X".format(Locale.US, it) }

        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val serial = buildString {
            append("JZ")
            repeat(10) { append(chars[Random.nextInt(chars.length)]) }
        }
        val localeTag = Locale.getDefault().toLanguageTag().ifBlank { "en-US" }
        val tzId = java.util.TimeZone.getDefault().id.ifBlank { "UTC" }
        return VirtualIdentity(
            virtualMac = virtualMac,
            deviceSerial = serial,
            canvasNoiseSeed = Random.nextInt(1, 999_999),
            locale = localeTag,
            timezone = tzId
        )
    }
}

object ProxyParser {
    fun parseLines(rawText: String, defaultScheme: ProxyScheme = ProxyScheme.HTTP): List<ProxyItem> {
        return rawText
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .mapNotNull { parseSingle(it, defaultScheme) }
            .toList()
    }

    fun parseSingle(rawLine: String, defaultScheme: ProxyScheme = ProxyScheme.HTTP): ProxyItem? {
        var line = rawLine.trim()
        if (line.isEmpty()) return null

        var scheme = defaultScheme
        when {
            line.startsWith("https://", ignoreCase = true) -> {
                scheme = ProxyScheme.HTTPS
                line = line.substring(8)
            }
            line.startsWith("http://", ignoreCase = true) -> {
                scheme = ProxyScheme.HTTP
                line = line.substring(7)
            }
            line.startsWith("socks5://", ignoreCase = true) -> {
                scheme = ProxyScheme.SOCKS5
                line = line.substring(9)
            }
            line.startsWith("socks://", ignoreCase = true) -> {
                scheme = ProxyScheme.SOCKS5
                line = line.substring(8)
            }
        }

        line = line.substringBefore("/").trim()

        if (line.contains("@")) {
            val parts = line.split("@", limit = 2)
            val left = parts[0].split(":", limit = 2)
            val right = parts[1].split(":", limit = 2)
            // Standard user:pass@host:port
            val rightPort = right.getOrNull(1)?.trim()?.toIntOrNull()
            if (right.size == 2 && rightPort != null && rightPort in 1..65535 && right[0].trim().isNotEmpty()) {
                return ProxyItem(
                    scheme = scheme,
                    host = right[0].trim(),
                    port = rightPort,
                    username = left.getOrElse(0) { "" }.trim(),
                    password = left.getOrElse(1) { "" }.trim()
                )
            }
            // Alternate host:port@user:pass
            val leftPort = left.getOrNull(1)?.trim()?.toIntOrNull()
            if (left.size == 2 && leftPort != null && leftPort in 1..65535 && left[0].trim().isNotEmpty()) {
                return ProxyItem(
                    scheme = scheme,
                    host = left[0].trim(),
                    port = leftPort,
                    username = right.getOrElse(0) { "" }.trim(),
                    password = right.getOrElse(1) { "" }.trim()
                )
            }
            return null
        }

        // Support space/tab separated format: "host port [user pass]"
        if (!line.contains(":") && line.contains(Regex("\\s+"))) {
            val ws = line.split(Regex("\\s+"))
            if (ws.size == 2 || ws.size == 4) {
                val host = ws[0].trim()
                val port = ws[1].trim().toIntOrNull() ?: return null
                if (host.isBlank() || port !in 1..65535) return null
                return ProxyItem(
                    scheme = scheme,
                    host = host,
                    port = port,
                    username = ws.getOrElse(2) { "" }.trim(),
                    password = ws.getOrElse(3) { "" }.trim()
                )
            }
        }

        val colonParts = line.split(":")
        return when (colonParts.size) {
            2 -> {
                val host = colonParts[0].trim()
                val port = colonParts[1].trim().toIntOrNull() ?: return null
                if (host.isBlank() || port !in 1..65535) null
                else ProxyItem(scheme = scheme, host = host, port = port)
            }
            4 -> {
                val host = colonParts[0].trim()
                val port = colonParts[1].trim().toIntOrNull() ?: return null
                if (host.isBlank() || port !in 1..65535) null
                else ProxyItem(
                    scheme = scheme,
                    host = host,
                    port = port,
                    username = colonParts[2].trim(),
                    password = colonParts[3].trim()
                )
            }
            else -> null
        }
    }
}

object CookieInputParser {
    fun parseToMap(rawInput: String): Map<String, String> {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return emptyMap()
        val map = linkedMapOf<String, String>()

        if (trimmed.startsWith("[")) {
            runCatching {
                val arr = JSONArray(trimmed)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val name = obj.optString("name").trim()
                    val value = obj.optString("value").trim()
                    if (name.isNotEmpty() && value.isNotEmpty()) {
                        map[name] = value
                    }
                }
            }
            if (map.isNotEmpty()) return map
        }

        trimmed
            .replace("\r\n", ";")
            .replace("\n", ";")
            .split(";")
            .forEach { part ->
                val clean = part.trim()
                val eq = clean.indexOf('=')
                if (eq > 0) {
                    val key = clean.substring(0, eq).trim()
                    val value = clean.substring(eq + 1).trim()
                    if (key.isNotEmpty() && !key.equals("Path", true) &&
                        !key.equals("Domain", true) && !key.equals("Expires", true) &&
                        !key.equals("Max-Age", true) && !key.equals("SameSite", true)
                    ) {
                        map[key] = value
                    }
                }
            }
        return map
    }
}
