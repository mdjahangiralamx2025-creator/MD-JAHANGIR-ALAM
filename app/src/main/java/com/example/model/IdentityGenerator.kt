package com.example.model

import org.json.JSONArray
import java.util.Calendar
import kotlin.random.Random

object IdentityGenerator {

    private val bdFirst = listOf(
        "Zara", "Jahangir", "Nadia", "Tariqul", "Farhan", "Sadia", "Mahira", "Rayan",
        "Nusrat", "Ariful", "Tasnim", "Mehedi", "Samira", "Tanvir", "Sabrina", "Imran",
        "Fariha", "Rakibul", "Lamia", "Ashraful", "Sumaiya", "Nafisa", "Sabbir", "Tanjila"
    )
    private val bdMiddle = listOf(
        "Alam", "Islam", "Hossain", "Ahmed", "Afrin", "Sultana", "Jahan", "Hasan",
        "Tasnim", "Tabassum", "Karim", "Rahman", "Akter", "Siddiq"
    )
    private val bdLast = listOf(
        "Chowdhury", "Bhuiyan", "Siddiqui", "Talukder", "Khan", "Rahman", "Haque",
        "Patwary", "Majumder", "Howlader", "Sarker", "Khandaker", "Jahangir"
    )

    private val pkFirst = listOf(
        "Ayesha", "Hamza", "Zainab", "Bilal", "Hira", "Usman", "Mahnoor", "Saad",
        "Nimra", "Fahad", "Aliza", "Salman", "Kinza", "Shahzaib", "Anum", "Taimoor",
        "Iqra", "Daniyal", "Laiba", "Awais", "Sana", "Zohaib"
    )
    private val pkMiddle = listOf(
        "Ali", "Fatima", "Ahmed", "Tariq", "Farooq", "Khalid", "Raza", "Noor",
        "Hassan", "Batool", "Aslam", "Javed"
    )
    private val pkLast = listOf(
        "Qureshi", "Abbasi", "Bukhari", "Sheikh", "Mahmood", "Malik", "Afridi",
        "Cheema", "Rajput", "Gilani", "Durrani", "Chaudhry"
    )

    private val ukFirst = listOf(
        "Oliver", "Amelia", "Charlotte", "Harry", "Isla", "George", "Freya", "Arthur",
        "Poppy", "Edward", "Evie", "Henry", "Florence", "Theo", "Sophie", "Sebastian",
        "Eleanor", "Alfie", "Grace", "William", "Chloe", "Benjamin"
    )
    private val ukMiddle = listOf(
        "James", "Grace", "Rose", "Alexander", "Victoria", "Edward", "Elizabeth", "William",
        "Louise", "Thomas", "Claire", "Charles"
    )
    private val ukLast = listOf(
        "Whitaker", "Thornton", "Bennett", "Dawson", "Kensington", "Pemberton", "Fletcher",
        "Montgomery", "Harrison", "Ashworth", "Harrington", "Blackwood"
    )

    private val deFirst = listOf(
        "Lukas", "Hannah", "Leon", "Emilia", "Julian", "Mia", "Jonas", "Sophia",
        "Maximilian", "Lina", "Felix", "Marie", "Niklas", "Clara", "Tobias", "Laura",
        "Moritz", "Helena", "Fabian", "Johanna", "Paul", "Katharina"
    )
    private val deMiddle = listOf(
        "Maximilian", "Sophie", "Alexander", "Charlotte", "Sebastian", "Katharina",
        "Frederik", "Magdalena", "Henrik", "Luise", "Valentin", "Theresa"
    )
    private val deLast = listOf(
        "Weber", "Schneider", "Fischer", "Becker", "Hoffmann", "Wagner", "Bauer",
        "Richter", "Schaefer", "Zimmermann", "Hartmann", "Krueger"
    )

    private val monthNames = listOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )

    private val localesByRegion = mapOf(
        NameRegion.BANGLADESH to "en-GB",
        NameRegion.PAKISTAN to "en-GB",
        NameRegion.UK to "en-GB",
        NameRegion.GERMANY to "de-DE"
    )

    private val timezonesByRegion = mapOf(
        NameRegion.BANGLADESH to "Asia/Dhaka",
        NameRegion.PAKISTAN to "Asia/Karachi",
        NameRegion.UK to "Europe/London",
        NameRegion.GERMANY to "Europe/Berlin"
    )

    fun randomFullName(region: NameRegion = NameRegion.ALL): String {
        val picked = if (region == NameRegion.ALL) {
            listOf(NameRegion.BANGLADESH, NameRegion.PAKISTAN, NameRegion.UK, NameRegion.GERMANY).random()
        } else region

        val (firstList, midList, lastList) = when (picked) {
            NameRegion.BANGLADESH -> Triple(bdFirst, bdMiddle, bdLast)
            NameRegion.PAKISTAN -> Triple(pkFirst, pkMiddle, pkLast)
            NameRegion.UK -> Triple(ukFirst, ukMiddle, ukLast)
            NameRegion.GERMANY -> Triple(deFirst, deMiddle, deLast)
            NameRegion.ALL -> Triple(bdFirst, bdMiddle, bdLast)
        }

        val first = firstList.random()
        var middle = midList.random()
        var last = lastList.random()
        if (middle.equals(first, ignoreCase = true)) {
            middle = midList.firstOrNull { !it.equals(first, ignoreCase = true) } ?: middle
        }
        if (last.equals(middle, ignoreCase = true) || last.equals(first, ignoreCase = true)) {
            last = lastList.firstOrNull { !it.equals(first, ignoreCase = true) } ?: last
        }
        return "$first $middle $last"
    }

    fun randomDob(): RandomDob {
        val year = Random.nextInt(1985, 2006) // inclusive 1985..2005
        val month = Random.nextInt(1, 13)     // 1..12
        val day = Random.nextInt(1, 29)       // 1..28 (always valid)
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        val computedAge = (currentYear - year).coerceIn(18, 55)
        val monthLabel = monthNames[month - 1]
        return RandomDob(
            month = month,
            day = day,
            year = year,
            age = computedAge,
            formatted = "$day $monthLabel $year (Age $computedAge)"
        )
    }

    fun randomVirtualIdentity(region: NameRegion = NameRegion.ALL): VirtualIdentity {
        val firstByte = (Random.nextInt(0, 64) shl 2) or 0x02
        val macBytes = listOf(firstByte) + List(5) { Random.nextInt(0, 256) }
        val virtualMac = macBytes.joinToString(":") { "%02X".format(it) }
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val serial = buildString {
            append("JZ-")
            repeat(8) { append(chars[Random.nextInt(chars.length)]) }
        }
        val pickedRegion = if (region == NameRegion.ALL) {
            listOf(NameRegion.BANGLADESH, NameRegion.PAKISTAN, NameRegion.UK, NameRegion.GERMANY).random()
        } else region
        return VirtualIdentity(
            virtualMac = virtualMac,
            deviceSerial = serial,
            canvasNoiseSeed = Random.nextInt(1, 999999),
            locale = localesByRegion[pickedRegion] ?: "en-US",
            timezone = timezonesByRegion[pickedRegion] ?: "Europe/London"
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
