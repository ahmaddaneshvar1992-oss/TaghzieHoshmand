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

        // --- بشقاب: آستانهٔ نزولی تطبیقی — نسخهٔ ۱.۱۰.۳ ---
        // عکس‌های واقعی اغلب تیره‌اند و بشقاب با روشنایی ≥۱۸۰ پیدا نمی‌شود؛ پس بعد از ۱۸۰ با ۱۵۰ و ۱۲۰ هم تلاش می‌کنیم.
        // آستانه‌های پایین‌تر فقط با شرط سخت‌گیرانه‌تر پذیرفته می‌شوند (≥۱۲٪ تصویر + نسبت ضلع ۰.۴۵ تا ۲.۲)
        // تا رگهٔ روبان‌میز یا لبهٔ روشن کاذب، بشقاب فرض نشود.
        val thresholds = intArrayOf(PLATE_LUM_MIN, 150, 120)
        val minFracs = doubleArrayOf(0.06, 0.12, 0.12)
        var comp = IntArray(w * h)
        var bestSize = 0
        var bestId = 0
        var quality = 2
        var pxPerCm = 0.0
        var minX = 0; var maxX = 0; var minY = 0; var maxY = 0
        val stack = IntArray(w * h)
        run@ for (ti in thresholds.indices) {
            val thr = thresholds[ti]
            val c = IntArray(w * h)
            var bestS = 0
            var bestI = 0
            var compId = 0
            for (i in lum.indices) {
                if (c[i] != 0 || lum[i] < thr) continue
                compId++
                var sp = 0
                stack[sp++] = i
                c[i] = compId
                var size = 0
                while (sp > 0) {
                    val p = stack[--sp]
                    size++
                    val x = p % w
                    if (x > 0 && c[p - 1] == 0 && lum[p - 1] >= thr) { c[p - 1] = compId; stack[sp++] = p - 1 }
                    if (x < w - 1 && c[p + 1] == 0 && lum[p + 1] >= thr) { c[p + 1] = compId; stack[sp++] = p + 1 }
                    if (p - w >= 0 && c[p - w] == 0 && lum[p - w] >= thr) { c[p - w] = compId; stack[sp++] = p - w }
                    if (p + w < lum.size && c[p + w] == 0 && lum[p + w] >= thr) { c[p + w] = compId; stack[sp++] = p + w }
                }
                if (size > bestS) { bestS = size; bestI = compId }
            }
            if (bestS >= w * h * minFracs[ti] && bestS > 0) {
                var x0 = w; var x1 = -1; var y0 = h; var y1 = -1
                for (i in lum.indices) if (c[i] == bestI) {
                    val x = i % w; val y = i / w
                    if (x < x0) x0 = x
                    if (x > x1) x1 = x
                    if (y < y0) y0 = y
                    if (y > y1) y1 = y
                }
                val aspect = max(x1 - x0, y1 - y0).toDouble() / max(1, min(x1 - x0, y1 - y0))
                // آستانهٔ ۱۸۰ مثل قبل بی‌قید؛ آستانه‌های پایین‌تر فقط برای ناحیهٔ تقریباً دایره‌ای
                if (ti == 0 || aspect in 0.45..2.2) {
                    comp = c; bestSize = bestS; bestId = bestI
                    minX = x0; maxX = x1; minY = y0; maxY = y1
                    pxPerCm = max((maxX - minX).toDouble(), (maxY - minY).toDouble()) * 0.95 / PLATE_CM
                    break@run
                }
            }
        }
        if (bestSize == 0) return Result(0.0, 1) // بدون بشقاب معتبر — تخمین بی‌پایه نمی‌دهیم
        if (pxPerCm < 2.0) pxPerCm = 2.0

        // --- میانگین روشنایی بشقاب ---
        var sum = 0L
        for (i in lum.indices) if (comp[i] == bestId) sum += lum[i]
        val plateLum = (sum / bestSize).toInt()

        // --- ناحیهٔ غذا — رفع باگ ریشه‌ای نسخه‌های قبل (نسخهٔ ۱.۱۰.۳) ---
        // قبلاً فقط پیکسل‌های روشنِ مؤلفهٔ بشقاب شمرده می‌شد، ولی غذا معمولاً تیره‌تر از بشقاب است و در آن
        // مؤلفه نیست → foodPx همیشه نزدیک صفر و خروجی همیشه «۸ سانتی‌متر مربع — نامطمئن» بود.
        // حالا: همهٔ پیکسل‌های متفاوت (روشنایی/اشباع) داخل بیضیِ محدودهٔ بشقاب و خارج از مؤلفهٔ بشقاب.
        val cx = (minX + maxX) / 2.0
        val cy = (minY + maxY) / 2.0
        val rx = max(1.0, (maxX - minX) / 2.0)
        val ry = max(1.0, (maxY - minY) / 2.0)
        var foodPx = 0
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            if (comp[i] == bestId) continue
            val dx = (x - cx) / rx
            val dy = (y - cy) / ry
            if (dx * dx + dy * dy > 1.0) continue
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
