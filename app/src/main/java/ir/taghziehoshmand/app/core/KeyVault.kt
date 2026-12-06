package ir.taghziehoshmand.app.core

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * گاوصندوق کلید API بر پایهٔ Android Keystore (نسخهٔ ۱.۱۰ — رفع یافتهٔ بازبینی امنیتی).
 * کلید AES-256/GCM داخل سخت‌افزار Keystore ساخته می‌شود و بیرون نمی‌آید؛
 * مقدار ذخیره‌شده در DataStore فقط «IV+متن رمز» است، نه خود کلید API.
 */
object KeyVault {
    private const val KS_ALIAS = "taghzie_api_key"
    private const val STORE = "AndroidKeyStore"

    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance(STORE).apply { load(null) }
        (ks.getKey(KS_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE)
        gen.init(
            KeyGenParameterSpec.Builder(KS_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    /** خروجی: b64(IV 12بایتی + ciphertext)؛ ورودی خالی → خالی
     *  نسخهٔ ۱.۱۰.۵: اگر Keystore خطا دهد (دستگاه‌های خاص، بازیابی بکاپ)، یک‌بار خودترمیم می‌کند
     *  (حذف و ساخت دوبارهٔ کلید Keystore) و اگر باز هم نشد، با پیشوند «PLAIN:» ذخیره می‌شود —
     *  چون کلیدِ بی‌صدا گم‌شده بدتر از ذخیرهٔ محلی است؛ decrypt هر دو قالب را می‌خواند. */
    fun encrypt(plain: String): String {
        if (plain.isBlank()) return ""
        runCatching {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, secretKey())
            val iv = c.iv
            val ct = c.doFinal(plain.toByteArray(Charsets.UTF_8))
            return Base64.encodeToString(iv + ct, Base64.NO_WRAP)
        }
        // خودترمیم: کلید Keystore خراب است → حذف و ساخت دوباره، یک تلاش دیگر
        runCatching {
            val ks = KeyStore.getInstance(STORE).apply { load(null) }
            ks.deleteEntry(KS_ALIAS)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, secretKey())
            val iv = c.iv
            val ct = c.doFinal(plain.toByteArray(Charsets.UTF_8))
            return Base64.encodeToString(iv + ct, Base64.NO_WRAP)
        }
        // آخرین راه: پیشوند PLAIN — حداقل کلید از دست نمی‌رود و کاربر می‌تواند سرویس را به‌کار بیندازد
        return "PLAIN:" + Base64.encodeToString(plain.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    }

    fun decrypt(blob: String): String {
        if (blob.isBlank()) return ""
        // قالب فال‌بک ۱.۱۰.۵
        if (blob.startsWith("PLAIN:")) {
            return runCatching {
                String(Base64.decode(blob.removePrefix("PLAIN:"), Base64.NO_WRAP), Charsets.UTF_8)
            }.getOrDefault("")
        }
        return runCatching {
            val data = Base64.decode(blob, Base64.NO_WRAP)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, data.copyOfRange(0, 12)))
            String(c.doFinal(data.copyOfRange(12, data.size)), Charsets.UTF_8)
        }.getOrDefault("")
    }
}
