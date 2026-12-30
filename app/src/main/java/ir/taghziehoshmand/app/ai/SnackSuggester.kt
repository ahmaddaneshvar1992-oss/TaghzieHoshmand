package ir.taghziehoshmand.app.ai

import ir.taghziehoshmand.app.core.Fa
import ir.taghziehoshmand.app.data.model.Food

/**
 * پیشنهاد میان‌وعده بر اساس «کالری باقی‌ماندهٔ امروز» (نسخهٔ ۱.۶).
 *
 * اپ را از «بعدِ خوردن، حساب می‌کند» به «قبل از خوردن، کمک می‌کند» تغییر می‌دهد:
 * کاربر می‌بیند تا امشب چند کیلوکالری جا دارد و ۵ گزینهٔ واقعی از پایگاه دادهٔ
 * ۳۳۹ غذایی که در همان بودجه جا می‌شوند پیشنهاد می‌شود — کاملاً آفلاین و عددی.
 */
object SnackSuggester {

    /** وزن متوسط یک «میان‌وعدهٔ واقعی» از هر غذا (گرم) */
    fun portionGrams(f: Food): Int {
        // اولویت: مقدار سرو ثبت‌شده برای غذا اگر منطقی باشد
        val sg = f.servingGrams
        if (sg in 10..400) return sg
        val n = f.name
        val c = f.category
        return when {
            n.contains("آجیل") || n.contains("مغز") || n.contains("بادم") || n.contains("پسته") ||
                n.contains("گردو") || n.contains("فندق") || n.contains("تخمه") || n.contains("کنجد") ||
                c.contains("آجیل") || c.contains("دانه") -> 30
            n.contains("پنیر") || n.contains("کره") || n.contains("عسل") || n.contains("خامه") -> 30
            n.contains("چیپس") || n.contains("پاپ‌کورن") || n.contains("پفک") || n.contains("بیسکویت") ||
                n.contains("کلوچه") || n.contains("شکلات") || c.contains("شیرینی") -> 40
            c.contains("لبنیات") || c.contains("میوه") || c.contains("سبزی") || n.contains("سالاد") ||
                n.contains("ماست") || n.contains("هویج") || n.contains("خیار") || n.contains("گوجه") -> 150
            c.contains("نوشیدنی") || n.contains("دوغ") || n.contains("آبمیوه") || n.contains("نوشابه") -> 250
            n.contains("تخم‌مرغ") || n.contains("تخم مرغ") -> 60
            else -> 100
        }
    }

    /**
     * گزینه‌های برتر میان‌وعده که کالری بخش واقعی‌شان در «کالری باقی‌مانده» جا می‌شود.
     * امتیازدهی: نسبت پروتئین به کالری + نزدیکی به حدود ۶۰٪ بودجهٔ باقی‌مانده + بونوس دسته‌های میان‌وعده‌ای.
     */
    fun suggest(remainingKcal: Double, pool: List<Food>, limit: Int = 5): List<Pair<Food, Int>> {
        if (remainingKcal < 40) return emptyList()
        val budget = remainingKcal.coerceAtMost(700.0)
        val target = budget * 0.6
        data class Cand(val food: Food, val grams: Int, val kcal: Double, val score: Double)
        val cands = pool.mapNotNull { f ->
            val g = portionGrams(f)
            val kcal = f.kcal100 * g / 100.0
            if (f.kcal100 < 15) return@mapNotNull null
            if (kcal < 30 || kcal > budget) return@mapNotNull null
            val proteinRatio = if (f.kcal100 > 0) f.protein100 / f.kcal100 else 0.0
            val closeness = 1.0 - (kotlin.math.abs(kcal - target) / (target + 1.0)).coerceIn(0.0, 1.0)
            val cat = f.category
            val categoryBonus = when {
                cat.contains("میوه") || cat.contains("لبنیات") -> 0.45
                cat.contains("آجیل") || cat.contains("دانه") -> 0.40
                cat.contains("سبزی") -> 0.35
                cat.contains("شیرینی") || cat.contains("فست‌فود") -> -0.35
                else -> 0.0
            }
            Cand(f, g, kcal, proteinRatio * 1.6 + closeness * 0.8 + categoryBonus)
        }
        // تنوع: حداکثر ۲ گزینه از هر دسته
        val perCategory = mutableMapOf<String, Int>()
        return cands
            .sortedByDescending { it.score }
            .mapNotNull { cand ->
                val key = cand.food.category.ifBlank { cand.food.name }
                val used = perCategory[key] ?: 0
                if (used >= 2) null else { perCategory[key] = used + 1; cand }
            }
            .take(limit)
            .map { it.food to it.grams }
    }

    /** متن فارسی نهایی برای چت‌بات */
    fun reply(remainingKcal: Double, pool: List<Food>, ramadan: Boolean): String {
        val rem = remainingKcal.coerceAtLeast(0.0)
        if (rem < 40) {
            return if (ramadan)
                "🍎 برای امروز تقریباً کالری باقی‌مانده‌ای نمانده (${Fa.kcal(rem)} کیلوکالری). در پنجرهٔ افطار تا سحر آب و چای بدون قند بهترین انتخاب است تا وعدهٔ بعدی را خراب نکنید."
            else
                "🍎 برای امروز تقریباً کالری باقی‌مانده‌ای نمانده (${Fa.kcal(rem)} کیلوکالری). اگر گرسنه‌اید، سبزیجات تازه یا خیار و کاهو بهترین انتخاب‌اند؛ چای یا دمنوش بدون قند هم کمک می‌کند تا شام را خراب نکنید."
        }
        val items = suggest(rem, pool)
        val head = if (ramadan)
            "🍎 تا پایان پنجرهٔ افطار تا سحر حدود ${Fa.kcal(rem)} کیلوکالری جا دارید — این میان‌وعده‌ها از پایگاه دادهٔ اپ مناسب‌اند:"
        else
            "🍎 تا امشب حدود ${Fa.kcal(rem)} کیلوکالری جا دارید — این میان‌وعده‌ها از پایگاه دادهٔ اپ در همین بودجه جا می‌شوند:"
        if (items.isEmpty()) {
            return head + "\n\nبا این بودجه گزینهٔ آماده‌ای در پایگاه داده پیدا نکردم؛ گزینه‌های سبک مثل خیار، گوجه یا چای بدون قند انتخاب کنید یا بخشی از شام را کمی سبک‌تر کنید."
        }
        val body = items.joinToString("\n") { (f, g) ->
            val kcal = f.kcal100 * g / 100.0
            "• ${f.name} (${Fa.gram(g.toDouble())} گرم) — ${Fa.kcal(kcal)} کیلوکالری"
        }
        val tail = buildString {
            append("\n\n💡 ")
            if (rem > 500) append("جای زیادی مانده؛ می‌توانید بخشی از شام را جلو بیندازید تا شب پرخوری نشود.")
            else append("اگر بیشتر از این بخورید، بهتر است شام را کمی سبک‌تر کنید. نوشیدن یک لیوان آب پیش از میان‌وعده هم به کنترل مقدار کمک می‌کند.")
        }
        return head + "\n\n" + body + tail
    }

    /** جایگزین‌های سبک‌تر از پایگاه داده (نسخهٔ ۱.۹) — کاملاً آفلاین و عددی */
    suspend fun lowerCalorieAlternatives(pool: List<Food>, food: Food, limit: Int = 5): List<Food> {
        val maxKcal = food.kcal100 * 0.75
        return pool.filter {
            it.id != food.id && it.kcal100 < maxKcal && it.kcal100 > 20 &&
                (it.category == food.category || similarCategory(it.category, food.category))
        }.sortedBy { kotlin.math.abs(it.kcal100 - food.kcal100 * 0.55) }.take(limit)
    }

    private fun similarCategory(a: String, b: String): Boolean = when (setOf(a, b)) {
        setOf("غذاهای ایرانی", "سوپ و خورش"), setOf("غذاهای ایرانی", "غلات و نشاسته"),
        setOf("گوشت و پروتئین", "غذاهای دریایی"), setOf("فست‌فود", "غذاهای بین‌المللی"),
        setOf("میوه‌ها", "شیرینی و تنقلات"), setOf("لبنیات", "نوشیدنی‌ها") -> true
        else -> a == b
    }
}
