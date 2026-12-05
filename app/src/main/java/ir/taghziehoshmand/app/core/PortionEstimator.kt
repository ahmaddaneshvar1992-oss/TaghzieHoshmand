package ir.taghziehoshmand.app.core

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * تخمین حجم غذا از عکس — کاملاً آفلاین و بدون مدل یادگیری (نسخهٔ ۱.۹)
 *
 * روش مرجع‌محور: بشقاب (بزرگ‌ترین ناحیهٔ روشن و همبند تصویر) با قطر استاندارد ~۲۶ سانتی‌متر
 * مقیاس می‌شود؛ ناحیهٔ غذا = پیکسل‌های داخل بشقاب که روشنایی یا اشباع رنگشان با میانگین
 * بشقاب فاصلهٔ معنادار دارد؛ و حجم ≈ مساحت × ضخامت متوسط دستهٔ غذا × چگالی تقریبی همان دسته.
 * خروجی یک «تخمین ±۳۰٪» است و در برگهٔ افزودن غذا با تکست‌فیلد گرم قابل اصلاح.
 * مزیت نسبت به مدل‌های بخش‌بندی (DeepLab/U2Net): بدون فایل مدل نایابیتی، سبک روی همهٔ گوشی‌ها،
 * و برای غذاهای ایرانی بدون سوگیری ImageNet.
 */
object PortionEstimator {

    /** quality: ۲ = بشقاب پیدا شد (خوب)، ۱ = فال‌بک عرض تصویر (متوسط)، ۰ = نامطمئن */
    data class Result(val areaCm2: Double, val quality: Int)

    private const val GRID = 160          // حداکثر بعد تحلیل (سرعت)
    private const val PLATE_CM = 26.0     // قطر بشقاب استاندارد
    private const val PLATE_LUM_MIN = 180 // آستانهٔ روشنایی برای یافتن بشقاب
    private const val DIFF_MIN = 32       // اختلاف روشنایی غذا با بشقاب
    private const val SAT_MIN = 48        // اشباع رنگ غذا

    fun estimate(bitmap: Bitmap): Result {
        val scale = min(GRID.toFloat() / bitmap.width, GRID.toFloat() / bitmap.height)
        val w = (bitmap.width * scale).toInt().coerceIn(24, GRID)
        val h = (bitmap.height * scale).toInt().coerceIn(24, GRID)
        val bmp = Bitmap.createScaledBitmap(bitmap, w, h, true)
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        val lum = IntArray(w * h) { i ->
            val c = px[i]
            ((c shr 16 and 0xFF) * 299 + (c shr 8 and 0xFF) * 587 + (c and 0xFF) * 114) / 1000
        }

        // --- بشقاب: بزرگ‌ترین مؤلفهٔ همبند روشن (flood fill) ---
        val comp = IntArray(w * h)
        var bestSize = 0
        var bestId = 0
        var compId = 0
        val stack = IntArray(w * h)
        for (i in lum.indices) {
            if (comp[i] != 0 || lum[i] < PLATE_LUM_MIN) continue
            compId++
            var sp = 0
            stack[sp++] = i
            comp[i] = compId
            var size = 0
            while (sp > 0) {
                val p = stack[--sp]
                size++
                val x = p % w
                if (x > 0 && comp[p - 1] == 0 && lum[p - 1] >= PLATE_LUM_MIN) { comp[p - 1] = compId; stack[sp++] = p - 1 }
                if (x < w - 1 && comp[p + 1] == 0 && lum[p + 1] >= PLATE_LUM_MIN) { comp[p + 1] = compId; stack[sp++] = p + 1 }
                if (p - w >= 0 && comp[p - w] == 0 && lum[p - w] >= PLATE_LUM_MIN) { comp[p - w] = compId; stack[sp++] = p - w }
                if (p + w < lum.size && comp[p + w] == 0 && lum[p + w] >= PLATE_LUM_MIN) { comp[p + w] = compId; stack[sp++] = p + w }
            }
            if (size > bestSize) { bestSize = size; bestId = compId }
        }

        var quality = 2
        var pxPerCm: Double
        if (bestSize >= w * h * 0.06 && bestSize > 0) {
            var minX = w; var maxX = -1; var minY = h; var maxY = -1
            for (i in lum.indices) if (comp[i] == bestId) {
                val x = i % w; val y = i / w
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
            val diameterPx = max((maxX - minX).toDouble(), (maxY - minY).toDouble()) * 0.95
            pxPerCm = diameterPx / PLATE_CM
        } else {
            // فال‌بک: عرض تصویر ≈ ۳۲ سانتی‌متر (فاصلهٔ معمول دوربین از میز)
            pxPerCm = (w * 0.82) / PLATE_CM
            quality = 1
        }
        if (pxPerCm < 2.0) pxPerCm = 2.0

        if (bestSize == 0) return Result(0.0, 0)

        // --- میانگین روشنایی بشقاب ---
        var sum = 0L
        for (i in lum.indices) if (comp[i] == bestId) sum += lum[i]
        val plateLum = (sum / bestSize).toInt()

        // --- ناحیهٔ غذا: داخل بشقاب، فاصلهٔ روشنایی یا اشباع بالا ---
        var foodPx = 0
        for (i in lum.indices) {
            if (comp[i] != bestId) continue
            val c = px[i]
            val r = c shr 16 and 0xFF
            val g = c shr 8 and 0xFF
            val b = c and 0xFF
            if (abs(lum[i] - plateLum) > DIFF_MIN || (maxOf(r, g, b) - minOf(r, g, b)) > SAT_MIN) foodPx++
        }
        if (foodPx < w * h * 0.02) quality = 0

        val plateArea = bestSize / (pxPerCm * pxPerCm)
        val areaCm2 = min(foodPx / (pxPerCm * pxPerCm), plateArea * 0.85)
        return Result(areaCm2.roundToInt().toDouble(), quality)
    }

    /** گرم تخمینی برای یک دستهٔ غذایی بر اساس مساحت (ضخامت × چگالی تقریبی دسته) */
    fun gramsFor(areaCm2: Double, category: String): Int {
        val (thickness, density) = params(category)
        val g = areaCm2 * thickness * density
        return ((g / 10.0).roundToInt() * 10).coerceIn(20, 1500)
    }

    /** (ضخامت متوسط سانتی‌متر، چگالی گرم بر سانتی‌متر مکعب) بر اساس دستهٔ پایگاه داده */
    private fun params(category: String): Pair<Double, Double> = when {
        category.contains("خورش") || category.contains("سوپ") -> 1.8 to 1.00
        category.contains("ایرانی") || category.contains("غلات") || category.contains("برنج") -> 3.2 to 1.15
        category.contains("گوشت") || category.contains("پروتئین") || category.contains("دریایی") -> 2.4 to 1.05
        category.contains("میوه") -> 2.8 to 0.75
        category.contains("سبزی") || category.contains("سالاد") -> 2.6 to 0.55
        category.contains("لبنیات") -> 2.2 to 1.00
        category.contains("شیرینی") || category.contains("تنقلات") || category.contains("فست‌فود") -> 2.0 to 0.90
        else -> 2.6 to 1.00
    }
}
