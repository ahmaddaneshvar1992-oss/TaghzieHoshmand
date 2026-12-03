package ir.taghziehoshmand.app.ai

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * گفتار فارسی (نسخهٔ ۱.۶) — خواندن پاسخ‌های چت‌بات با بلندگو برای «گفت‌وگوی دوطرفه»:
 * کاربر با میکروفن سوال می‌پرسد و پاسخ با صدا خوانده می‌شود.
 *
 * از TextToSpeech سیستم با زبان فارسی استفاده می‌شود؛ اگر موتور فارسی نصب نباشد،
 * با زبان پیش‌فرض دستگاه تلاش می‌کند (سامسونگ/گوگل در بیشتر گوشی‌ها فارسی دارند).
 * همهٔ فراخوانی‌ها خطا را بی‌صدا نادیده می‌گیرند — گفتار نباید هرگز اپ را بشکند.
 */
object FaTts {

    @Volatile private var tts: TextToSpeech? = null
    @Volatile private var ready = false
    @Volatile private var pending: String? = null

    /** خواندن متن فارسی با بلندگو؛ اگر موتور آماده نیست، اول آماده‌سازی می‌شود و متن در صف می‌ماند */
    fun speak(context: Context, text: String) {
        val clean = cleanForSpeech(text)
        if (clean.isBlank()) return
        val t = tts
        if (ready && t != null) {
            runCatching {
                t.stop()
                t.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "taghzie" + System.currentTimeMillis())
            }
            return
        }
        synchronized(this) {
            if (tts == null) {
                pending = clean
                tts = TextToSpeech(context.applicationContext) { status ->
                    ready = status == TextToSpeech.SUCCESS
                    val eng = tts ?: return@TextToSpeech
                    if (ready) {
                        runCatching {
                            val r = eng.setLanguage(Locale("fa", "IR"))
                            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                                eng.setLanguage(Locale("fa"))
                            }
                            eng.setSpeechRate(0.95f)
                            val p = pending
                            pending = null
                            if (!p.isNullOrBlank()) {
                                eng.speak(p, TextToSpeech.QUEUE_FLUSH, null, "taghzie_init")
                            }
                        }
                    } else {
                        // موتور گفتار در دسترس نیست — بدون شکست، فقط غیرفعال می‌شود
                        tts = null
                    }
                }
            } else {
                // موتور در حال آماده‌سازی است — آخرین متن در صف می‌ماند
                pending = clean
            }
        }
    }

    /** قطع خواندن جاری (مثلاً وقتی کاربر دوباره میکروفن را می‌زند) */
    fun stop() {
        runCatching { tts?.stop() }
    }

    fun isSpeaking(): Boolean =
        runCatching { tts?.isSpeaking ?: false }.getOrDefault(false)

    /** آزادسازی منابع — هنگام بستن صفحهٔ چت */
    fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ready = false
        pending = null
    }

    /** حذف ایموجی و نمادها برای خوانش تمیزتر پاسخ */
    private fun cleanForSpeech(text: String): String =
        text
            .replace(Regex("[\\uD83C-\\uDBFF\\uDC00-\\uDFFF\\uFE0F\\u200D\\u2190-\\u21FF\\u2B00-\\u2BFF]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
}
