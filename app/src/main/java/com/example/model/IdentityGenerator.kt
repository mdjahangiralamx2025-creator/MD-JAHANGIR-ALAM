package com.example.model

import kotlin.random.Random

object IdentityGenerator {
    private val firstNames = listOf(
        "Aarav", "Zayan", "Rayan", "Nadia", "Sadia", "Tariq", "Farhan", "Mahira",
        "Liam", "Noah", "Maya", "Elena", "Ethan", "Chloe", "Lucas", "Sofia",
        "Arjun", "Ananya", "Kieran", "Hana", "Omar", "Layla", "Daniel", "Zara",
        "Rohan", "Tania", "Imran", "Samira", "Leo", "Aisha", "Julian", "Nora"
    )

    private val lastNames = listOf(
        "Rahman", "Ahmed", "Hossain", "Khan", "Islam", "Chowdhury", "Hassan", "Karim",
        "Bennett", "Carter", "Hayes", "Brooks", "Parker", "Foster", "Reed", "Morgan",
        "Patel", "Verma", "Malik", "Sultana", "Akter", "Siddiqui", "Miller", "Wilson"
    )

    private val adjectives = listOf(
        "swift", "bright", "nova", "urban", "velvet", "solar", "amber", "pixel",
        "azure", "crisp", "echo", "mint", "lucky", "prime", "peak", "true"
    )

    private val locales = listOf("en-US", "en-GB", "en-CA", "en-AU", "en-IN")
    private val timezones = listOf(
        "America/New_York", "Europe/London", "Asia/Dhaka",
        "Asia/Singapore", "America/Toronto", "Europe/Berlin"
    )

    fun randomFullName(): String {
        val first = firstNames.random()
        val last = lastNames.random()
        return "$first $last"
    }

    fun randomUsername(baseName: String? = null): String {
        val cleanBase = baseName
            ?.lowercase()
            ?.replace(Regex("[^a-z]"), "")
            ?.take(8)
            ?.ifBlank { null }
            ?: firstNames.random().lowercase()
        val suffix = adjectives.random()
        val digits = Random.nextInt(100, 9999)
        return listOf(
            "${cleanBase}_${suffix}$digits",
            "${cleanBase}.${digits}",
            "${suffix}.${cleanBase}${digits % 100}"
        ).random()
    }

    fun randomVirtualIdentity(): VirtualIdentity {
        // Locally administered unicast MAC format (second hex nibble is 2, 6, A, or E)
        val firstByte = (Random.nextInt(0, 64) shl 2) or 0x02
        val macBytes = listOf(firstByte) + List(5) { Random.nextInt(0, 256) }
        val virtualMac = macBytes.joinToString(":") { "%02X".format(it) }
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val serial = buildString {
            append("JZ-")
            repeat(8) { append(chars[Random.nextInt(chars.length)]) }
        }
        return VirtualIdentity(
            virtualMac = virtualMac,
            deviceSerial = serial,
            canvasNoiseSeed = Random.nextInt(1, 999999),
            locale = locales.random(),
            timezone = timezones.random()
        )
    }
}

object ProxyParser {
    fun parseLines(rawText: String): List<ProxyItem> {
        return rawText
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .mapNotNull { parseSingle(it) }
            .toList()
    }

    fun parseSingle(rawLine: String): ProxyItem? {
        var line = rawLine.trim()
        if (line.isEmpty()) return null

        var scheme = ProxyScheme.HTTP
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

        line = line.substringBefore("/")

        // Format 1: user:pass@host:port
        if (line.contains("@")) {
            val parts = line.split("@", limit = 2)
            val auth = parts[0].split(":", limit = 2)
            val hostPort = parts[1].split(":", limit = 2)
            if (hostPort.size == 2) {
                val port = hostPort[1].toIntOrNull() ?: return null
                if (port !in 1..65535 || hostPort[0].isBlank()) return null
                return ProxyItem(
                    scheme = scheme,
                    host = hostPort[0].trim(),
                    port = port,
                    username = auth.getOrElse(0) { "" }.trim(),
                    password = auth.getOrElse(1) { "" }.trim()
                )
            }
            return null
        }

        val colonParts = line.split(":")
        return when (colonParts.size) {
            2 -> {
                // host:port
                val host = colonParts[0].trim()
                val port = colonParts[1].trim().toIntOrNull() ?: return null
                if (host.isBlank() || port !in 1..65535) null
                else ProxyItem(scheme = scheme, host = host, port = port)
            }
            4 -> {
                // host:port:user:pass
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
