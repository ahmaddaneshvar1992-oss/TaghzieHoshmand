package ir.taghziehoshmand.app.ai

import ir.taghziehoshmand.app.core.DayUtil
import ir.taghziehoshmand.app.core.Fa
import ir.taghziehoshmand.app.core.JalaliDate
import ir.taghziehoshmand.app.data.model.DayTotal
import ir.taghziehoshmand.app.data.model.ExerciseLog
import ir.taghziehoshmand.app.data.model.MealEntry
import ir.taghziehoshmand.app.data.model.MealType
import ir.taghziehoshmand.app.data.model.StepLog
import ir.taghziehoshmand.app.data.model.WaterLog
import ir.taghziehoshmand.app.data.model.WeightLog
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * تحلیل هفته (نسخهٔ ۱.۶) — جمع‌بندی داده‌های ۷ روز اخیر و تحلیل قاعده‌محور فارسی.
 *
 * خروجی دو کاربرد دارد:
 * ۱) «آمار متنی» برای پرامپت مدل هوشمند (مدل روی دستگاه یا سرویس ابری)
 * ۲) «تحلیل فال‌بک» قاعده‌محور که بدون هیچ مدلی و کاملاً آفلاین همیشه کار می‌کند.
 */
object WeekAnalyzer {

    data class Report(
        val hasData: Boolean,
        val statsText: String,
        val fallback: String
    )

    fun analyze(
        meals: List<MealEntry>,
        dayTotals: List<DayTotal>,
        waters: List<WaterLog>,
        exercises: List<ExerciseLog>,
        weights: List<WeightLog>,
        steps: List<StepLog>,
        targetKcal: Double,
        waterGoalMl: Int,
        from: Long,
        to: Long
    ): Report {
        val spanDays = ((to - from) + 1).coerceIn(1, 14)
        if (meals.isEmpty() && waters.isEmpty() && exercises.isEmpty() && weights.isEmpty() &&
            steps.all { it.steps == 0 }
        ) {
            return Report(
                hasData = false,
                statsText = "",
                fallback = "هنوز داده‌ای برای تحلیل ندارم. 📝\n\nچند روز غذا و آب‌تان را در «ثبت وعده» ثبت کنید، بعد دوباره «تحلیل هفته» را بزنید تا نقاط قوت و ضعف رژیم‌تان را با هم بررسی کنیم."
            )
        }

        val loggedDays = dayTotals.size
        val avgKcal = if (dayTotals.isNotEmpty()) dayTotals.map { it.kcal }.average() else 0.0
        val avgProtein = if (dayTotals.isNotEmpty()) dayTotals.map { it.protein }.average() else 0.0
        val avgCarb = if (dayTotals.isNotEmpty()) dayTotals.map { it.carb }.average() else 0.0
        val avgFat = if (dayTotals.isNotEmpty()) dayTotals.map { it.fat }.average() else 0.0
        val proteinShare = if (avgKcal > 50) (avgProtein * 4.0 / avgKcal * 100).roundToInt() else 0

        val waterByDay = waters.groupBy { it.dayId }.mapValues { e -> e.value.sumOf { it.ml } }
        val avgWater = if (waterByDay.isNotEmpty()) waterByDay.values.average() else 0.0

        val exKcal = exercises.sumOf { it.kcal }
        val exDays = exercises.map { it.dayId }.distinct().size
        val avgSteps = if (steps.isNotEmpty()) steps.map { it.steps }.average() else 0.0

        val dinnerLateDays = meals
            .filter { it.mealType == MealType.DINNER && hourOf(it.createdAt) >= 22 }
            .map { it.dayId }.distinct().size
        val breakfastDays = meals.filter { it.mealType == MealType.BREAKFAST }.map { it.dayId }.distinct().size
        val missedBreakfast = (loggedDays - breakfastDays).coerceAtLeast(0)

        val topFood = meals.groupBy { it.name.trim() }
            .maxByOrNull { it.value.size }?.let { (name, list) -> name to list.size }

        val weightDiff = if (weights.size >= 2) weights.last().weightKg - weights.first().weightKg else null

        // ===== آمار متنی برای پرامپت مدل هوشمند =====
        val stats = buildString {
            append("آمار ").append(Fa.num(spanDays)).append(" روز اخیر کاربر:")
            append("\n- روزهای دارای ثبت غذا: ").append(Fa.num(loggedDays)).append(" از ").append(Fa.num(spanDays))
            if (loggedDays > 0) {
                append("\n- میانگین کالری روزانه: ").append(Fa.kcal(avgKcal)).append(" از هدف ").append(Fa.kcal(targetKcal)).append(" کیلوکالری")
                append("\n- میانگین ماکرو: پروتئین ").append(Fa.d(avgProtein)).append(" گرم، کربوهیدرات ").append(Fa.d(avgCarb)).append(" گرم، چربی ").append(Fa.d(avgFat)).append(" گرم")
                append("\n- سهم پروتئین از کالری: ").append(Fa.num(proteinShare)).append("٪")
            }
            append("\n- میانگین آب روزانه: ").append(Fa.num(avgWater.roundToInt())).append(" از ").append(Fa.num(waterGoalMl)).append(" میلی‌لیتر")
            append("\n- ورزش: ").append(Fa.num(exDays)).append(" روز فعال، مجموع ").append(Fa.kcal(exKcal)).append(" کیلوکالری")
            append("\n- میانگین قدم روزانه: ").append(Fa.num(avgSteps.roundToInt()))
            append("\n- شب‌های شام دیر (بعد از ساعت ۲۲): ").append(Fa.num(dinnerLateDays))
            append("\n- روزهای بدون صبحانه: ").append(Fa.num(missedBreakfast))
            topFood?.let { append("\n- پرتکرارترین غذا: ").append(it.first).append(" (").append(Fa.num(it.second)).append(" بار)") }
            weightDiff?.let {
                append("\n- تغییر وزن در بازه: ").append(Fa.weight(abs(it))).append(" کیلوگرم ")
                append(if (it < 0) "کاهش" else "افزایش")
            }
        }

        // ===== تحلیل قاعده‌محور (فال‌بک بدون مدل) =====
        val kcalVerdict = if (loggedDays == 0) "" else {
            val ratio = avgKcal / targetKcal.coerceAtLeast(1.0)
            when {
                ratio < 0.75 -> "خیلی کمتر از هدف؛ کم‌خوری طولانی می‌تواند متابولیسم را پایین بیاورد. ⚠️"
                ratio < 0.92 -> "کمی کمتر از هدف؛ برای کاهش وزن مناسب است. ✅"
                ratio <= 1.08 -> "تقریباً هم‌اندازهٔ هدف؛ عالی است. ✅"
                else -> "بیشتر از هدف؛ اگر هدفتان کاهش وزن است، کالری را کمی کم کنید. ⚠️"
            }
        }
        val proteinVerdict = if (loggedDays == 0) "" else {
            when {
                proteinShare < 15 -> "کم است؛ سهم پروتئین باید حدود ۲۰ تا ۳۰٪ کالری باشد. ⚠️"
                proteinShare <= 30 -> "در بازهٔ مناسب است. ✅"
                else -> "خیلی بالاست؛ متعادل‌ترش کنید ولی نه به قیمت حذف کامل پروتئین."
            }
        }
        val waterVerdict = when {
            avgWater < waterGoalMl * 0.5 -> "خیلی کم است. ⚠️"
            avgWater < waterGoalMl * 0.8 -> "کمی کم است؛ به هدف نزدیک‌تر شوید."
            else -> "مناسب است. ✅"
        }

        val tips = mutableListOf<String>()
        if (loggedDays > 0 && avgKcal / targetKcal.coerceAtLeast(1.0) > 1.08)
            tips.add("کالری بالاتر از هدف است؛ یکی از وعده‌های نشاسته‌ای را با سبزیجات یا سالاد جایگزین کنید")
        if (loggedDays > 0 && proteinShare < 15)
            tips.add("پروتئین کم است؛ به هر وعده یک منبع پروتئینی اضافه کنید (تخم‌مرغ، مرغ، ماهی، حبوبات، لبنیات)")
        if (avgWater < waterGoalMl * 0.7)
            tips.add("آب کم است؛ یک بطری آب همیشه در دسترس بگذارید و هر ساعت یک لیوان بنوشید")
        if (dinnerLateDays >= 3)
            tips.add("شام‌ها دیر است؛ سعی کنید شام را تا ساعت ۲۱ خورده باشید و بعد از آن فقط نوشیدنی سبک بخورید")
        if (missedBreakfast >= 3)
            tips.add("صبحانه چند روز حذف شده؛ حتی یک نان و پنیر و چای، سوخت‌سازی صبح را منظم می‌کند")
        if (exDays == 0)
            tips.add("هیچ فعالیت ورزشی ثبت نشده؛ روزی ۲۰ دقیقه پیاده‌روی تند برای شروع کافی است")
        if (steps.isNotEmpty() && avgSteps < 4000)
            tips.add("قدم‌ها کم است؛ پیاده‌روی روزانه را کم‌کم به ۷ هزار قدم برسانید")
        if (weightDiff != null && weightDiff > 0.8)
            tips.add("روند وزن صعودی است؛ به هدف کالری برگردید و ثبت‌ها را منظم‌تر کنید")
        while (tips.size < 3)
            tips.add("برای هفتهٔ آینده یک هدف کوچک و مشخص انتخاب کنید؛ مثل نوشیدن آب بیشتر یا شام زودتر")

        val fallback = buildString {
            append("📊 تحلیل ").append(Fa.num(spanDays)).append(" روز اخیر شما")
            append(" (").append(JalaliDate.short(DayUtil.date(from))).append(" تا ").append(JalaliDate.short(DayUtil.date(to))).append(")\n\n")
            append("📅 ثبت: ").append(Fa.num(loggedDays)).append(" از ").append(Fa.num(spanDays)).append(" روز غذایتان ثبت شده؛ ")
            append(
                when {
                    loggedDays >= spanDays - 1 -> "ثبت منظم، مهم‌ترین شرط موفقیت است. ✅"
                    loggedDays >= spanDays / 2 -> "خوب است؛ با ثبت کامل‌تر، تحلیل دقیق‌تر می‌شود."
                    else -> "ثبت‌ها پراکنده است؛ هر روز ثبت کنید تا تحلیل واقعی‌تر شود."
                }
            )
            if (loggedDays > 0) {
                append("\n🔥 کالری: میانگین ").append(Fa.kcal(avgKcal)).append(" از هدف ").append(Fa.kcal(targetKcal)).append(" کیلوکالری — ").append(kcalVerdict)
                append("\n🥩 پروتئین: میانگین ").append(Fa.d(avgProtein)).append(" گرم در روز (سهم ").append(Fa.num(proteinShare)).append("٪ کالری) — ").append(proteinVerdict)
            }
            append("\n💧 آب: میانگین ").append(Fa.num(avgWater.roundToInt())).append(" از ").append(Fa.num(waterGoalMl)).append(" میلی‌لیتر — ").append(waterVerdict)
            append("\n🏃 ورزش و قدم: ").append(Fa.num(exDays)).append(" روز فعال با مجموع ").append(Fa.kcal(exKcal)).append(" کیلوکالری؛ میانگین ").append(Fa.num(avgSteps.roundToInt())).append(" قدم در روز")
            if (dinnerLateDays > 0 || missedBreakfast > 0 || topFood != null) {
                append("\n🕐 عادت‌ها:")
                if (dinnerLateDays > 0) append(" شام دیر (بعد از ۲۲) در ").append(Fa.num(dinnerLateDays)).append(" شب؛")
                if (missedBreakfast > 0) append(" بدون صبحانه در ").append(Fa.num(missedBreakfast)).append(" روز؛")
                topFood?.let { append(" پرتکرارترین غذا: «").append(it.first).append("» (").append(Fa.num(it.second)).append(" بار)") }
                append("\n")
            }
            weightDiff?.let {
                append("⚖️ وزن: ").append(Fa.weight(abs(it))).append(" کیلوگرم ").append(if (it < 0) "کاهش" else "افزایش").append(" در این بازه\n")
            }
            append("\n💡 توصیه‌های این هفته:\n")
            tips.take(3).forEachIndexed { i, t -> append(Fa.num(i + 1)).append(". ").append(t).append("\n") }
            append("\n(این تحلیل قاعده‌محور آفلاین است؛ با دانلود «مدل هوشمند روی دستگاه» از تنظیمات یا اتصال اینترنت، تحلیل هوشمندتر و شخصی‌تر می‌گیرید.)")
        }

        return Report(hasData = true, statsText = stats, fallback = fallback)
    }

    /** ساعت شبانه‌روز از زمان ثبت (برای تشخیص شام دیر) */
    private fun hourOf(epochMs: Long): Int =
        Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).hour
}
