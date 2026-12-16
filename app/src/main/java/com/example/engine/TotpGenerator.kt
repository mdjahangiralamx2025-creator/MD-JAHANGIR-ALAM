package com.example.engine

import java.nio.ByteBuffer
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class TotpCodeResult(
    val cleanSecret: String,
    val code: String,
    val secondsRemaining: Int
)

object TotpGenerator {

    fun normalizeSecret(raw: String): String {
        return raw.uppercase(Locale.US)
            .replace(Regex("[^A-Z2-7]"), "")
    }

    fun generateCode(rawSecret: String, nowMillis: Long = System.currentTimeMillis()): TotpCodeResult? {
        val secret = normalizeSecret(rawSecret)
        if (secret.length < 16) return null
        val keyBytes = decodeBase32(secret) ?: return null
        if (keyBytes.isEmpty()) return null

        val epochSec = nowMillis / 1000L
        val timeStep = epochSec / 30L
        val remaining = (30L - (epochSec % 30L)).toInt()

        val msg = ByteBuffer.allocate(8).putLong(timeStep).array()
        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(keyBytes, "HmacSHA1"))
        val hash = mac.doFinal(msg)

        val offset = hash[hash.size - 1].toInt() and 0x0F
        val binary = ((hash[offset].toInt() and 0x7F) shl 24) or
            ((hash[offset + 1].toInt() and 0xFF) shl 16) or
            ((hash[offset + 2].toInt() and 0xFF) shl 8) or
            (hash[offset + 3].toInt() and 0xFF)

        val otp = (binary % 1_000_000).toString().padStart(6, '0')
        return TotpCodeResult(
            cleanSecret = secret,
            code = otp,
            secondsRemaining = remaining
        )
    }

    private fun decodeBase32(input: String): ByteArray? {
        val out = ArrayList<Byte>((input.length * 5) / 8)
        var buffer = 0
        var bitsLeft = 0
        for (ch in input) {
            val val5 = when (ch) {
                in 'A'..'Z' -> ch - 'A'
                in '2'..'7' -> (ch - '2') + 26
                else -> return null
            }
            buffer = (buffer shl 5) or val5
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                out.add(((buffer shr bitsLeft) and 0xFF).toByte())
            }
        }
        return out.toByteArray()
    }

    /**
     * Extracts an Instagram 2FA Base32 setup key from the currently open WebView DOM.
     */
    const val JS_EXTRACT_2FA_KEY: String = """
        (function() {
          try {
            var candidates = [];
            var els = document.querySelectorAll('code, span, div, p, strong, b, input, textarea');
            for (var i = 0; i < els.length; i++) {
              var txt = (els[i].value !== undefined && els[i].value !== null) ? String(els[i].value) : (els[i].innerText || els[i].textContent || '');
              txt = txt.trim();
              if (txt.length >= 16 && txt.length <= 80) {
                var compact = txt.replace(/[\s\-]+/g, '').toUpperCase();
                if (/^[A-Z2-7]{16,64}$/.test(compact)) {
                  candidates.push(compact);
                }
              }
            }
            if (candidates.length === 0) {
              var bodyTxt = document.body ? (document.body.innerText || '') : '';
              var matches = bodyTxt.match(/(?:[A-Z2-7]{4}[\s\-]?){4,12}/gi) || [];
              for (var j = 0; j < matches.length; j++) {
                var c = matches[j].replace(/[\s\-]+/g, '').toUpperCase();
                if (c.length >= 16 && c.length <= 64) {
                  candidates.push(c);
                }
              }
            }
            candidates.sort(function(a, b) { return b.length - a.length; });
            return candidates.length > 0 ? candidates[0] : '';
          } catch (e) {
            return '';
          }
        })();
    """
}
