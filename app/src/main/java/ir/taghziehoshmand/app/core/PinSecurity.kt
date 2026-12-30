package ir.taghziehoshmand.app.core

import android.util.Base64
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * هش رمز با PBKDF2-HmacSHA256 و salt تصادفی (نسخهٔ ۱.۹) — رمز خام هرگز ذخیره نمی‌شود.
 * فرمت ذخیره: v1:<تکرار>:<salt b64>:<hash b64>؛ مقدارهای قدیمی فقط ۴ رقم خام‌اند و با مهاجرت خاموش هش می‌شوند.
 */
object PinSecurity {
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val PREFIX = "v1"

    fun hash(pin: String): String {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        return "$PREFIX:$ITERATIONS:${b64(salt)}:${b64(pbkdf2(pin, salt, ITERATIONS))}"
    }

    /** مقدارهای قدیمی قبل از مهاجرت */
    fun isLegacy(stored: String): Boolean = !stored.startsWith("$PREFIX:")

    fun verify(pin: String, stored: String): Boolean {
        if (isLegacy(stored)) return pin == stored
        val parts = stored.split(":")
        if (parts.size != 4 || parts[0] != PREFIX) return false
        val iters = parts[1].toIntOrNull() ?: return false
        if (iters !in 1..500_000) return false
        val salt = unb64(parts[2]) ?: return false
        val expected = unb64(parts[3]) ?: return false
        val actual = pbkdf2(pin, salt, iters)
        // مقایسهٔ زمان-ثابت
        if (actual.size != expected.size) return false
        var diff = 0
        for (i in actual.indices) diff = diff or (actual[i].toInt() xor expected[i].toInt())
        return diff == 0
    }

    private fun pbkdf2(pin: String, salt: ByteArray, iterations: Int): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(pin.toCharArray(), salt, iterations, KEY_BITS)).encoded

    private fun b64(b: ByteArray): String = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun unb64(s: String): ByteArray? = runCatching { Base64.decode(s, Base64.NO_WRAP) }.getOrNull()
}
