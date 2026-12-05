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

    /** خروجی: b64(IV 12بایتی + ciphertext)؛ ورودی خالی → خالی */
    fun encrypt(plain: String): String {
        if (plain.isBlank()) return ""
        return runCatching {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, secretKey())
            val iv = c.iv
            val ct = c.doFinal(plain.toByteArray(Charsets.UTF_8))
            Base64.encodeToString(iv + ct, Base64.NO_WRAP)
        }.getOrDefault("")
    }

    fun decrypt(blob: String): String {
        if (blob.isBlank()) return ""
        return runCatching {
            val data = Base64.decode(blob, Base64.NO_WRAP)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, data.copyOfRange(0, 12)))
            String(c.doFinal(data.copyOfRange(12, data.size)), Charsets.UTF_8)
        }.getOrDefault("")
    }
}
