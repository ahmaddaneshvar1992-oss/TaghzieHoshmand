package ir.taghziehoshmand.app.core

import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * هدف آبِ هوشمند (نسخهٔ ۱.۶) — به‌جای عدد ثابت، عددِ درست برای همان روز:
 *  • پایه: هدف ثبت‌شدهٔ کاربر (یا ۳۳ میلی‌لیتر به‌ازای هر کیلوگرم وزن)
 *  • حداقل علمی: اگر وزن ثبت شده، هدف پایه از ۳۰ میلی‌لیتر بر کیلوگرم کمتر نمی‌شود
 *  • بونوس ورزش: حدود ۱ میلی‌لیتر به‌ازای هر کیلوکالری سوزانده‌شده (سقف ۸۰۰)
 *  • بونوس گرمای فصل: خرداد تا شهریور +۳۰۰ و اردیبهشت/مهر +۲۰۰ میلی‌لیتر
 * سقف کل ۴٫۲ لیتر است تا هدف غیرواقعی ساخته نشود. همه‌چیز آفلاین و قطعی است.
 */
object SmartWaterGoal {

    data class Goal(
        val totalMl: Int,
        val baseMl: Int,
        val exerciseBonusMl: Int,
        val heatBonusMl: Int
    )

    fun compute(
        baseMl: Int,
        weightKg: Double,
        exerciseKcal: Double,
        month: Int = LocalDate.now().monthValue
    ): Goal {
        var base = if (baseMl > 0) baseMl
        else if (weightKg > 0) (weightKg * 33).roundToInt()
        else 2500
        if (weightKg > 0) base = base.coerceAtLeast((weightKg * 30).roundToInt())
        val ex = (exerciseKcal * 1.0).roundToInt().coerceIn(0, 800)
        val heat = when (month) {
            6, 7, 8 -> 300
            5, 9 -> 200
            else -> 0
        }
        val total = (base + ex + heat).coerceAtMost(4200)
        return Goal(total, base, ex, heat)
    }
}
