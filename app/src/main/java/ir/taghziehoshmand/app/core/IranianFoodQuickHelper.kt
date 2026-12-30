package ir.taghziehoshmand.app.core

import ir.taghziehoshmand.app.data.model.Food
import ir.taghziehoshmand.app.data.model.MealType
import java.time.LocalTime

/** نتیجه محاسبه خودکار کالری و درشت‌مغذی‌ها برای مقدار مشخص */
data class NutritionSnapshot(
    val grams: Double,
    val kcal: Double,
    val protein: Double,
    val carb: Double,
    val fat: Double
)

/** واحد/سهم آماده برای محاسبه فوری کالری غذا */
data class QuickPortionPreset(
    val label: String,
    val grams: Double,
    val kcal: Double
)

/**
 * موتور جستجوی هوشمند و ثبت سریع اقلام غذایی رایج ایرانی:
 * - نرمال‌سازی حروف فارسی/عربی، نیم‌فاصله و مترادف‌های رایج آشپزی ایرانی
 * - اولویت‌بندی بر اساس علاقه‌مندی، دفعات مصرف کاربر، تطابق نام و اقلام رایج ایرانی
 * - پیشنهاد اقلام رایج ایرانی متناسب با وعده (صبحانه، ناهار، شام، میان‌وعده)
 * - محاسبه خودکار کالری، پروتئین، کربوهیدرات و چربی بر اساس سهم استاندارد یا مقدار دلخواه
 */
object IranianFoodQuickHelper {

    const val FILTER_IRANIAN_COMMON = "__iranian_common__"

    private val IRANIAN_CORE_CATEGORIES = setOf(
        "غذاهای ایرانی",
        "صبحانه",
        "سوپ و خورش"
    )

    private val IRANIAN_STAPLE_NAMES_BY_MEAL: Map<Int, List<String>> = mapOf(
        MealType.BREAKFAST to listOf(
            "نان سنگک",
            "نان بربری",
            "نان و پنیر",
            "تخم‌مرغ آب‌پز",
            "نیمرو",
            "املت گوجه‌فرنگی",
            "پنیر فتا",
            "پنیر و گردو و سبزی",
            "عدسی صبحانه",
            "حلیم",
            "کره و عسل",
            "چای بدون قند",
            "چای با یک حبه قند",
            "شیر کم‌چرب"
        ),
        MealType.LUNCH to listOf(
            "برنج سفید پخته",
            "قورمه‌سبزی",
            "قیمه",
            "زرشک‌پلو با مرغ",
            "چلوکباب کوبیده",
            "جوجه کباب بی استخوان",
            "ماکارونی پخته",
            "آبگوشت",
            "فسنجان",
            "لوبیاپلو",
            "کباب کوبیده",
            "ماست و خیار",
            "دوغ",
            "سالاد شیرازی با آبلیمو"
        ),
        MealType.DINNER to listOf(
            "کوکو سبزی",
            "کتلت",
            "میرزا قاسمی",
            "کشک بادمجان",
            "سینه مرغ گریل",
            "آش رشته",
            "سوپ جو با مرغ",
            "نان سنگک",
            "ماست کم‌چرب",
            "سالاد شیرازی با آبلیمو",
            "کوکو سیب‌زمینی",
            "املت گوجه‌فرنگی"
        ),
        MealType.SNACK to listOf(
            "سیب",
            "موز",
            "خرما",
            "چای بدون قند",
            "گردو",
            "بادام",
            "پسته",
            "شیر کم‌چرب",
            "ماست یونانی",
            "بیسکویت ساقه‌طلایی",
            "کیک یزدی",
            "دوغ"
        )
    )

    private val SYNONYM_REPLACEMENTS = listOf(
        "قورمه" to "قرمه",
        "خورشت" to "خورش",
        "نون" to "نان",
        "ابگوشت" to "آبگوشت",
        "استانبولی" to "استامبولی",
        "ماش پلو" to "ماشپلو",
        "عدس پلو" to "عدسیپلو",
        "لوبیا پلو" to "لوبیاپلو",
        "زرشک پلو" to "زرشکپلو",
        "باقالی پلو" to "باقالیپلو"
    )

    fun normalizePersian(raw: String): String {
        var s = raw
            .replace("\u200C", " ")
            .replace("\u200D", "")
            .replace("ـ", "")
            .replace('ي', 'ی')
            .replace('ك', 'ک')
            .replace('ة', 'ه')
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ؤ', 'و')
            .replace('ئ', 'ی')
            .replace("‌", " ")
            .trim()
            .lowercase()

        // تبدیل ارقام فارسی/عربی به انگلیسی
        val sb = StringBuilder(s.length)
        for (ch in s) {
            when (ch) {
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        s = sb.toString().replace(Regex("\\s+"), " ").trim()
        return s
    }

    private fun canonicalForMatch(raw: String): String {
        var s = normalizePersian(raw)
        for ((from, to) in SYNONYM_REPLACEMENTS) {
            s = s.replace(from, to)
        }
        return s
    }

    private fun compactNoSpace(raw: String): String =
        canonicalForMatch(raw).replace(" ", "")

    private fun expandQueryTerms(normalizedQuery: String): List<String> {
        val terms = mutableListOf(normalizedQuery)
        if (normalizedQuery == "چلو" || normalizedQuery == "پلو") {
            terms.add("برنج سفید")
        }
        if (normalizedQuery.contains("ماهیچه")) terms.add("باقالی")
        if (normalizedQuery.contains("دیزی")) terms.add("آبگوشت")
        if (normalizedQuery.contains("تخم مرغ")) terms.add("نیمرو")
        return terms.distinct()
    }

    fun calcNutrition(food: Food, grams: Double): NutritionSnapshot {
        val safeGrams = grams.coerceAtLeast(0.0)
        val factor = safeGrams / 100.0
        return NutritionSnapshot(
            grams = safeGrams,
            kcal = food.kcal100 * factor,
            protein = food.protein100 * factor,
            carb = food.carb100 * factor,
            fat = food.fat100 * factor
        )
    }

    fun servingKcal(food: Food): Double =
        food.kcal100 * (food.servingGrams.coerceAtLeast(1) / 100.0)

    fun isIranianStaple(food: Food): Boolean {
        if (food.category in IRANIAN_CORE_CATEGORIES) return true
        val n = food.name
        return n.contains("برنج") ||
            n.contains("نان سنگک") ||
            n.contains("نان بربری") ||
            n.contains("نان لواش") ||
            n.contains("نان تافتون") ||
            n.contains("چای") ||
            n.contains("دوغ") ||
            n.contains("خرما") ||
            n.contains("ماست") ||
            n.contains("پنیر") ||
            n.contains("شله") ||
            n.contains("سمنو") ||
            n.contains("سوهان") ||
            n.contains("گز") ||
            n.contains("سالاد شیرازی") ||
            n.contains("سبزی خوردن") ||
            n.contains("ته‌دیگ")
    }

    /** جستجوی سریع و رتبه‌بندی‌شده غذاها با پشتیبانی از مترادف‌های فارسی */
    fun searchFoods(
        pool: List<Food>,
        query: String,
        category: String? = null,
        limit: Int = 60
    ): List<Food> {
        val basePool = when (category) {
            null -> pool
            FILTER_IRANIAN_COMMON -> pool.filter { isIranianStaple(it) }
            else -> pool.filter { it.category == category }
        }

        val cleanQ = canonicalForMatch(query)
        if (cleanQ.isEmpty()) {
            return basePool
                .sortedWith(
                    compareByDescending<Food> { it.favorite }
                        .thenByDescending { it.useCount }
                        .thenByDescending { if (isIranianStaple(it)) 1 else 0 }
                        .thenByDescending { it.commonWeight }
                        .thenBy { it.name }
                )
                .take(limit)
        }

        val variants = expandQueryTerms(cleanQ)
        val tokens = cleanQ.split(' ').filter { it.isNotBlank() }
        val compactQ = compactNoSpace(cleanQ)

        val scored = basePool.mapNotNull { food ->
            val foodNorm = canonicalForMatch(food.name)
            val foodCompact = compactNoSpace(food.name)
            val catNorm = canonicalForMatch(food.category)

            val score = when {
                foodNorm == cleanQ || foodCompact == compactQ -> 1000
                foodNorm.startsWith(cleanQ) || foodCompact.startsWith(compactQ) -> 850
                variants.any { v -> foodNorm.contains(v) } -> 700
                foodCompact.contains(compactQ) -> 660
                tokens.size > 1 && tokens.all { t -> foodNorm.contains(t) || foodCompact.contains(t) } -> 600
                catNorm.contains(cleanQ) -> 320
                else -> 0
            }
            if (score == 0) null
            else {
                val bonus =
                    (if (food.favorite) 120 else 0) +
                        (food.useCount.coerceAtMost(25) * 4) +
                        (if (isIranianStaple(food)) 35 else 0) +
                        (food.commonWeight * 5)
                food to (score + bonus)
            }
        }

        return scored
            .sortedWith(compareByDescending<Pair<Food, Int>> { it.second }.thenBy { it.first.name })
            .take(limit)
            .map { it.first }
    }

    /** لیست اقلام رایج ایرانی متناسب با وعده انتخاب‌شده برای ثبت یک‌لمسی */
    fun commonIranianForMeal(
        pool: List<Food>,
        mealType: Int,
        limit: Int = 14
    ): List<Food> {
        if (pool.isEmpty()) return emptyList()
        val curatedNames = IRANIAN_STAPLE_NAMES_BY_MEAL[mealType]
            ?: IRANIAN_STAPLE_NAMES_BY_MEAL[MealType.LUNCH].orEmpty()

        val byCanonical = pool.associateBy { canonicalForMatch(it.name) }
        val picked = LinkedHashSet<Food>()

        // ۱. ابتدا علاقه‌مندی‌ها و پرمصرف‌های خود کاربر
        pool.filter { it.favorite || it.useCount > 0 }
            .sortedWith(compareByDescending<Food> { it.favorite }.thenByDescending { it.useCount })
            .take(4)
            .forEach { picked.add(it) }

        // ۲. سپس اقلام رایج ایرانی مناسب این وعده
        for (targetName in curatedNames) {
            val key = canonicalForMatch(targetName)
            val exact = byCanonical[key] ?: pool.firstOrNull { canonicalForMatch(it.name).contains(key) }
            if (exact != null) picked.add(exact)
            if (picked.size >= limit) break
        }

        // ۳. تکمیل در صورت نیاز از سایر اقلام پربسامد ایرانی
        if (picked.size < limit) {
            pool.filter { isIranianStaple(it) && it !in picked }
                .sortedByDescending { it.commonWeight }
                .take(limit - picked.size)
                .forEach { picked.add(it) }
        }
        return picked.toList()
    }

    /** ساخت پیش‌تنظیم‌های سهم/واحد ایرانی برای هر غذا با کالری خودکار */
    fun buildPortionPresets(food: Food): List<QuickPortionPreset> {
        val srv = food.servingGrams.coerceAtLeast(10).toDouble()
        val list = mutableListOf(
            QuickPortionPreset("۰.۵× سهم", srv * 0.5, calcNutrition(food, srv * 0.5).kcal),
            QuickPortionPreset("۱× استاندارد", srv, calcNutrition(food, srv).kcal),
            QuickPortionPreset("۱.۵× سهم", srv * 1.5, calcNutrition(food, srv * 1.5).kcal),
            QuickPortionPreset("۲× سهم", srv * 2.0, calcNutrition(food, srv * 2.0).kcal)
        )

        val name = food.name
        val cat = food.category
        when {
            name.contains("نان") -> {
                list.add(QuickPortionPreset("۱ کف دست (۳۰g)", 30.0, calcNutrition(food, 30.0).kcal))
            }
            cat == "نوشیدنی‌ها" || name.contains("دوغ") || name.contains("شیر") -> {
                list.add(QuickPortionPreset("۱ لیوان (۲۰۰g)", 200.0, calcNutrition(food, 200.0).kcal))
            }
            cat == "غذاهای ایرانی" || cat == "غلات و نشاسته" || cat == "سوپ و خورش" -> {
                list.add(QuickPortionPreset("۳ قاشق (۴۵g)", 45.0, calcNutrition(food, 45.0).kcal))
            }
            else -> {
                list.add(QuickPortionPreset("۱۰۰ گرم", 100.0, food.kcal100))
            }
        }
        return list.distinctBy { it.grams.toInt() }
    }

    fun suggestMealTypeForHour(hour: Int = LocalTime.now().hour): Int = when (hour) {
        in 5..10 -> MealType.BREAKFAST
        in 11..15 -> MealType.LUNCH
        in 16..18 -> MealType.SNACK
        else -> MealType.DINNER
    }
}
