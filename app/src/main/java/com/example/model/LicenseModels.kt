package com.example.model

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.security.MessageDigest
import kotlin.random.Random

enum class LicenseMode(val label: String, val shortTag: String) {
    PHONE("Phone (1 Device Only)", "PHONE"),
    PC("PC / MuMu / LD (Multi-Instance)", "PC");

    companion object {
        fun fromRaw(raw: String): LicenseMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PHONE
    }
}

enum class LicenseStatus(val label: String) {
    UNUSED("Unused"),
    ACTIVE("Active"),
    BLOCKED("Blocked");

    companion object {
        fun fromRaw(raw: String): LicenseStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UNUSED
    }
}

@Keep
@IgnoreExtraProperties
data class LicenseKey(
    @DocumentId val id: String = "",
    val keyCode: String = "",
    val mode: String = LicenseMode.PHONE.name,
    val status: String = LicenseStatus.UNUSED.name,
    val boundUid: String = "",
    val boundDeviceId: String = "",
    val deviceLabel: String = "",
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @ServerTimestamp val activatedAt: Timestamp? = null
) {
    val parsedMode: LicenseMode get() = LicenseMode.fromRaw(mode)
    val parsedStatus: LicenseStatus get() = LicenseStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class UserLicenseRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val activeLicenseKey: String = "",
    val deviceId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object LicenseKeyGenerator {
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    fun generateRandomKey(prefix: String = "JZ"): String {
        val cleanPrefix = prefix.trim().uppercase()
            .replace(Regex("[^A-Z0-9]"), "")
            .ifBlank { "JZ" }
            .take(8)
        val body = buildString {
            repeat(8) { append(ALPHABET[Random.nextInt(ALPHABET.length)]) }
        }
        return "$cleanPrefix-$body"
    }

    fun normalize(raw: String): String {
        return raw.trim().uppercase().replace(Regex("\\s+"), "")
    }

    fun isValidKeyFormat(key: String): Boolean {
        return key.length in 4..64 && key.matches(Regex("^[A-Za-z0-9_-]+$"))
    }
}

object DeviceFingerprintHelper {
    @SuppressLint("HardwareIds")
    fun getDeviceId(context: Context): String {
        val androidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty()
        val raw = if (androidId.isNotBlank() && androidId != "9774d56d682e549c") {
            "JZ_${androidId}_${Build.BOARD}_${Build.HARDWARE}"
        } else {
            val prefs = context.applicationContext.getSharedPreferences("jz_device_lock", Context.MODE_PRIVATE)
            val existing = prefs.getString("fallback_device_id", null)
            if (!existing.isNullOrBlank()) {
                existing
            } else {
                val created = "FB_${java.util.UUID.randomUUID()}"
                prefs.edit().putString("fallback_device_id", created).apply()
                created
            }
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        return "DEV_" + digest.take(12).joinToString("") { "%02X".format(it) }
    }

    fun getDeviceLabel(): String {
        val label = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
        return label.ifBlank { "Android Device" }.take(60)
    }
}
