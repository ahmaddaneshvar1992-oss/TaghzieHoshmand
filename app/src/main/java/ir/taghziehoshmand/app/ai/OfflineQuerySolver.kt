package ir.taghziehoshmand.app.ai

import ir.taghziehoshmand.app.core.Fa
import ir.taghziehoshmand.app.core.Goal
import ir.taghziehoshmand.app.data.model.Food
import ir.taghziehoshmand.app.data.model.MealEntry
import ir.taghziehoshmand.app.data.model.MealType
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * حل‌کننده محاسباتی و دیتابیس‌محور آفلاین:
 * - مقایسه رودرروی دو غذا (کالری، پروتئین، کربوهیدرات، چربی و برنده هر هدف)
 * - محاسبه کالری و ماکرو جمله چندغذایی با گرم/واحدهای فارسی
 * - رتبه‌بندی غذاهای واقعی پایگاه داده (پرپروتئین، کم‌کالری، کم‌کربوهیدرات، ...)
 * - محاسبه کالری‌سوزی ورزش بر اساس وزن واقعی کاربر (MET)
 * - گزارش واقعی وعده‌های ثبت‌شده امروز و پیشنهاد برنامه متناسب با هدف و بودجه باقی‌مانده
 */
object OfflineQuerySolver {

    private fun norm(s: String): String = s
        .replace('\u200c', ' ')
        .replace("ـ", "")
        .replace('ي', 'ی').replace('ك', 'ک').replace('ة', 'ه')
        .replace('أ', 'ا').replace('إ', 'ا').replace('ؤ', 'و').replace('ئ', 'ی')
        .replace(Regex("[؟?!.,،:؛«»\\[\\]()]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    /** ۱) گزارش غذاهای ثبت‌شده امروز (کلاً یا یک وعده مشخص) */
    fun todayMealsBreakdown(rawText: String, snap: UserSnapshot): String? {
        val t = norm(rawText).lowercase()
        val askedMeals = (t.contains("امروز") && (t.contains("چی خوردم") || t.contains("چه خوردم") || t.contains("ثبت کردم") || t.contains("وعده ها") || t.contains("لیست غذا"))) ||
            (t.contains("چی ثبت") || t.contains("گزارش وعده") || t.contains("فهرست غذا")) ||
            ((t.contains("صبحانه") || t.contains("ناهار") || t.contains("شام") || t.contains("میان وعده") || t.contains("میانوعده")) &&
                (t.contains("خوردم") || t.contains("ثبت کردم")))
        if (!askedMeals) return null

        val mealFilter: Int? = when {
            t.contains("صبحانه") -> MealType.BREAKFAST
            t.contains("ناهار") -> MealType.LUNCH
            t.contains("شام") -> MealType.DINNER
            t.contains("میان وعده") || t.contains("میانوعده") -> MealType.SNACK
            else -> null
        }

        val meals = if (mealFilter != null) {
            snap.todayMeals.filter { it.mealType == mealFilter }
        } else {
            snap.todayMeals
        }

        if (meals.isEmpty()) {
            val label = mealFilter?.let { MealType.names[it] } ?: "امروز"
            return "📋 هنوز هیچ غذایی برای «$label» ثبت نکرده‌اید.\n\nاز تب «غذا» می‌توانید سریع‌ترین جستجوی ایرانی، بارکد یا ثبت صوتی را انجام دهید."
        }

        val sb = StringBuilder()
        val title = mealFilter?.let { "گزارش «${MealType.names[it]}» امروز" } ?: "گزارش کامل غذاهای امروز"
        sb.append("📋 ").append(title).append(":\n\n")

        val grouped = meals.groupBy { it.mealType }.toSortedMap()
        grouped.forEach { (type, list) ->
            val sumKcal = list.sumOf { it.kcal }
            sb.append("• ").append(MealType.names.getOrElse(type) { "وعده" })
                .append(" (${Fa.kcal(sumKcal)} کیلوکالری):\n")
            list.forEach { m ->
                sb.append("  – ").append(m.name)
                    .append(" (${Fa.gram(m.grams)} گرم • ").append(Fa.kcal(m.kcal)).append(" کالری)\n")
            }
        }

        val totalKcal = meals.sumOf { it.kcal }
        val totalP = meals.sumOf { it.protein }
        val totalC = meals.sumOf { it.carb }
        val totalF = meals.sumOf { it.fat }
        sb.append("\n🔥 جمع: ").append(Fa.kcal(totalKcal)).append(" کیلوکالری")
        sb.append(" | پروتئین ").append(Fa.d(totalP)).append(" گرم")
        sb.append(" | کربوهیدرات ").append(Fa.d(totalC)).append(" گرم")
        sb.append(" | چربی ").append(Fa.d(totalF)).append(" گرم")

        if (mealFilter == null && snap.targetKcal > 0) {
            val rem = snap.targetKcal - snap.kcalToday
            if (rem > 0) sb.append("\n\nباقی‌مانده از هدف امروز: ${Fa.kcal(rem)} کیلوکالری.")
            else sb.append("\n\nبه اندازه ${Fa.kcal(-rem)} کیلوکالری از هدف امروز بیشتر ثبت شده است.")
        }
        return sb.toString()
    }

    /** ۲) محاسبه کالری‌سوزی ورزش با فرمول علمی MET × وزن × ساعت */
    fun exerciseBurnCalculator(rawText: String, snap: UserSnapshot): String? {
        val t = norm(Fa.latin(rawText)).lowercase()
        val asksBurn = t.contains("می سوزونه") || t.contains("میسوزونه") || t.contains("سوزوند") ||
            t.contains("می سوزاند") || t.contains("چند کالری") || t.contains("چقدر کالری") || t.contains("کالری سوزی")
        if (!asksBurn) return null

        val activities = listOf(
            Triple(listOf("پیاده روی تند", "تردمیل سریع"), "پیاده‌روی تند", 4.3),
            Triple(listOf("پیاده روی", "راه رفتن", "قدم زدن"), "پیاده‌روی معمولی", 3.3),
            Triple(listOf("دویدن", "دو آهسته", "جاگینگ"), "دویدن", 8.5),
            Triple(listOf("طناب"), "طناب‌زدن", 11.0),
            Triple(listOf("شنا"), "شنا", 7.0),
            Triple(listOf("دوچرخه"), "دوچرخه‌سواری", 6.8),
            Triple(listOf("بدنسازی", "وزنه", "باشگاه", "تمرین قدرتی"), "تمرین بدنسازی / وزنه", 5.0),
            Triple(listOf("فوتبال"), "فوتبال", 7.5),
            Triple(listOf("یوگا", "پیلاتس"), "یوگا / پیلاتس", 3.0),
            Triple(listOf("رقص", "زومبا", "ایروبیک"), "رقص / ایروبیک", 6.0),
            Triple(listOf("کوهنوردی", "کوه"), "کوهنوردی", 6.5),
            Triple(listOf("پله"), "بالا رفتن از پله", 8.0),
            Triple(listOf("بوکس", "کیک بوکس"), "بوکس / ورزش رزمی", 9.0)
        )

        val matched = activities.firstOrNull { (kws, _, _) ->
            kws.any { t.contains(norm(it)) }
        } ?: return null

        val minutes = extractMinutes(t) ?: 30
        val weight = snap.profile?.weightKg?.takeIf { it in 25.0..250.0 } ?: 70.0
        val burned = matched.third * weight * (minutes / 60.0)
        val stepsEst = when (matched.second) {
            "پیاده‌روی معمولی" -> minutes * 100
            "پیاده‌روی تند" -> minutes * 125
            "دویدن" -> minutes * 160
            else -> 0
        }

        return buildString {
            append("🏃 کالری‌سوزی تقریبی «").append(matched.second).append("»:\n\n")
            append("• مدت: ").append(Fa.num(minutes)).append(" دقیقه\n")
            append("• وزن مبنا: ").append(Fa.weight(weight)).append(" کیلوگرم\n")
            append("• کالری سوزانده‌شده: حدود ").append(Fa.kcal(burned)).append(" کیلوکالری")
            if (stepsEst > 0) append("\n• معادل تقریبی قدم: حدود ").append(Fa.num(stepsEst)).append(" گام")
            append("\n\n💡 برای محاسبه دقیق‌تر، می‌توانید از صفحه «ورزش» فعالیت را مستقیم ثبت کنید تا به گزارش روز اضافه شود.")
        }
    }

    private fun extractMinutes(t: String): Int? {
        Regex("(\\d+(?:\\.\\d+)?)\\s*ساعت").find(t)?.let {
            val h = it.groupValues[1].toDoubleOrNull() ?: return@let
            return (h * 60).roundToInt().coerceIn(5, 360)
        }
        Regex("(\\d+)\\s*دقیقه").find(t)?.let {
            return it.groupValues[1].toIntOrNull()?.coerceIn(5, 360)
        }
        return when {
            t.contains("یک ساعت و نیم") || t.contains("یه ساعت و نیم") -> 90
            t.contains("یک ساعت") || t.contains("یه ساعت") -> 60
            t.contains("ربع ساعت") -> 15
            t.contains("نیم ساعت") || t.contains("نصف ساعت") -> 30
            t.contains("دو ساعت") -> 120
            else -> null
        }
    }

    /** ۳) مقایسه دو غذا از پایگاه داده واقعی */
    fun compareFoods(rawText: String, pool: List<Food>, goal: Goal?): String? {
        if (pool.isEmpty()) return null
        val t = norm(rawText).lowercase()
        val isCompare = t.contains("مقایسه") || t.contains("تفاوت") || t.contains("فرق") ||
            Regex("\\S+\\s+یا\\s+\\S+").containsMatchIn(t)
        if (!isCompare) return null

        val cleaned = t
            .replace(Regex("(?<=^|\\s)(مقایسه|تفاوت|فرق|بین|کدام|کدوم|بهتره|بهتر|است|هست|چیه|چیست|برای|لاغری|چاقی|عضله|سازی|رژیم|کاهش|افزایش|وزن|و|یا|با)(?=$|\\s)"), " | ")
        val parts = cleaned.split("|")
            .map { it.trim() }
            .filter { it.length >= 2 }

        val found = mutableListOf<Food>()
        for (p in parts) {
            val hit = bestFoodMatch(p, pool)
            if (hit != null && found.none { it.id == hit.id }) {
                found.add(hit)
            }
            if (found.size == 2) break
        }
        if (found.size < 2) {
            // تلاش جایگزین با شکستن روی «یا» یا «و»
            val altParts = t.split(Regex("\\s+(?:یا|و)\\s+"))
                .map { stripCompareStops(it) }
                .filter { it.length >= 2 }
            for (p in altParts) {
                val hit = bestFoodMatch(p, pool)
                if (hit != null && found.none { it.id == hit.id }) {
                    found.add(hit)
                }
                if (found.size == 2) break
            }
        }
        if (found.size < 2) return null

        val a = found[0]
        val b = found[1]
        val lowerCal = if (a.kcal100 <= b.kcal100) a else b
        val higherProt = if (a.protein100 >= b.protein100) a else b
        val aProtDensity = if (a.kcal100 > 0) a.protein100 / a.kcal100 else 0.0
        val bProtDensity = if (b.kcal100 > 0) b.protein100 / b.kcal100 else 0.0
        val leaner = if (aProtDensity >= bProtDensity) a else b
        val calDiff = abs(a.kcal100 - b.kcal100)
        val protDiff = abs(a.protein100 - b.protein100)

        return buildString {
            append("⚖️ مقایسه رودرروی «").append(a.name).append("» و «").append(b.name).append("» (در ۱۰۰ گرم):\n\n")
            append("• ").append(a.name).append(": ")
                .append(Fa.kcal(a.kcal100)).append(" کالری | پ ").append(Fa.d(a.protein100))
                .append(" | ک ").append(Fa.d(a.carb100)).append(" | چ ").append(Fa.d(a.fat100)).append(" گرم\n")
            append("• ").append(b.name).append(": ")
                .append(Fa.kcal(b.kcal100)).append(" کالری | پ ").append(Fa.d(b.protein100))
                .append(" | ک ").append(Fa.d(b.carb100)).append(" | چ ").append(Fa.d(b.fat100)).append(" گرم\n\n")

            append("🏆 جمع‌بندی:\n")
            if (calDiff >= 5) {
                append("• برای کاهش وزن و کالری کمتر: «").append(lowerCal.name).append("» (")
                    .append(Fa.kcal(calDiff)).append(" کالری کمتر در ۱۰۰ گرم)\n")
            } else {
                append("• کالری این دو غذا تقریباً برابر است.\n")
            }
            if (protDiff >= 1.0) {
                append("• برای عضله‌سازی و سیری بیشتر: «").append(higherProt.name).append("» (")
                    .append(Fa.d(protDiff)).append(" گرم پروتئین بیشتر)\n")
            }
            if (leaner.id != lowerCal.id || goal == Goal.LOSE) {
                append("• نسبت پروتئین به کالری بهتر: «").append(leaner.name).append("»")
            }
        }
    }

    private fun stripCompareStops(s: String): String = norm(s)
        .replace(Regex("(?<=^|\\s)(مقایسه|تفاوت|فرق|بین|کدام|کدوم|بهتره|بهتر|است|هست|چیه|چیست|برای|لاغری|چاقی|رژیم|کاهش|افزایش|وزن)(?=$|\\s)"), " ")
        .replace(Regex("\\s+"), " ").trim()

    /** ۴) رتبه‌بندی و جستجوی هوشمند غذاها بر اساس ویژگی تغذیه‌ای */
    fun rankFoodsQuery(rawText: String, pool: List<Food>): String? {
        if (pool.isEmpty()) return null
        val t = norm(rawText).lowercase()
        val listIntent = t.contains("غذاهای") || t.contains("غذا") || t.contains("خوراکی") ||
            t.contains("منابع") || t.contains("پیشنهاد") || t.contains("لیست") || t.contains("چی") ||
            t.contains("بهترین") || t.contains("پرپروتئین") || t.contains("کم کالری") || t.contains("کمکالری") ||
            t.contains("کم کربوهیدرات") || t.contains("پرفیبر") || t.contains("پرانرژی") ||
            t.contains("صبحانه") || t.contains("شام") || t.contains("ناهار")
        if (!listIntent) return null

        val mealPool = when {
            t.contains("صبحانه") -> pool.filter { it.category in listOf("صبحانه", "لبنیات", "حبوبات", "میوه‌ها", "آجیل و دانه") }
            t.contains("شام") -> pool.filter { it.category in listOf("سوپ و خورش", "گوشت و پروتئین", "غذاهای دریایی", "سبزیجات", "لبنیات", "غذاهای ایرانی") }
            t.contains("ناهار") -> pool.filter { it.category in listOf("غذاهای ایرانی", "سوپ و خورش", "گوشت و پروتئین", "غذاهای دریایی", "حبوبات") }
            else -> pool
        }.ifEmpty { pool }

        val result: Pair<String, List<Food>>? = when {
            t.contains("پرپروتئین") || t.contains("پر پروتئین") || t.contains("پروتئین بالا") || t.contains("منابع پروتئین") || t.contains("پروتئین زیاد") ->
                "💪 پرفروغ‌ترین منابع پروتئین در پایگاه داده اپ" to mealPool
                    .filter { it.protein100 >= 8 && it.kcal100 > 20 }
                    .sortedByDescending { it.protein100 / (it.kcal100 / 100.0).coerceAtLeast(0.5) }
                    .take(6)

            t.contains("کم کالری") || t.contains("کمکالری") || t.contains("کالری کم") || t.contains("رژیمی") || t.contains("سبک") ->
                "🥗 گزینه‌های کم‌کالری و سیرکننده از پایگاه داده" to mealPool
                    .filter { it.kcal100 in 18.0..145.0 }
                    .sortedByDescending { it.protein100 * 3.0 - it.kcal100 * 0.08 + it.commonWeight * 1.5 }
                    .take(6)

            t.contains("کم کربوهیدرات") || t.contains("کربوهیدرات کم") || t.contains("کتو") || t.contains("لوکارب") ->
                "🥑 غذاهای کم‌کربوهیدرات از پایگاه داده" to mealPool
                    .filter { it.carb100 <= 7.0 && it.kcal100 in 35.0..450.0 }
                    .sortedByDescending { it.protein100 - it.carb100 * 2.0 + it.commonWeight }
                    .take(6)

            t.contains("پرکالری") || t.contains("پر کالری") || t.contains("پرانرژی") || t.contains("افزایش وزن") ->
                "⚡ غذاهای پرکالری و مغذی برای افزایش وزن" to mealPool
                    .filter { it.kcal100 >= 280.0 && !it.category.contains("شیرینی") && !it.category.contains("فست") }
                    .sortedByDescending { it.protein100 * 2.0 + it.commonWeight * 3.0 + it.kcal100 * 0.03 }
                    .take(6)

            t.contains("کم چرب") || t.contains("کمچرب") || t.contains("چربی کم") ->
                "🌿 غذاهای کم‌چرب و سالم از پایگاه داده" to mealPool
                    .filter { it.fat100 <= 3.5 && it.kcal100 in 25.0..260.0 }
                    .sortedByDescending { it.protein100 * 2.0 + it.commonWeight }
                    .take(6)

            else -> null
        }

        val (title, items) = result ?: return null
        if (items.isEmpty()) return null

        return buildString {
            append(title).append(" (در ۱۰۰ گرم):\n\n")
            items.forEachIndexed { idx, f ->
                append(Fa.num(idx + 1)).append(". ").append(f.name)
                    .append(" — ").append(Fa.kcal(f.kcal100)).append(" کالری")
                    .append(" | پ ").append(Fa.d(f.protein100)).append(" گرم")
                    .append(" | ک ").append(Fa.d(f.carb100)).append(" گرم")
                    .append(" | چ ").append(Fa.d(f.fat100)).append(" گرم\n")
            }
            append("\nبرای ثبت مستقیم هرکدام، نام آن را در صفحه «ثبت وعده» جستجو کنید.")
        }
    }

    /** ۵) محاسبه‌گر کالری چندغذایی و مقداری (مثلاً «۲۰۰ گرم برنج و ۱۵۰ گرم مرغ چند کالری داره؟») */
    fun multiFoodCalculator(rawText: String, snap: UserSnapshot): String? {
        if (snap.foodPool.isEmpty()) return null
        val t = norm(Fa.latin(rawText)).lowercase()
        val hasNumberOrUnit = Regex("(\\d+|دو|سه|چهار|پنج|یک|یه|نیم|نصف|بشقاب|لیوان|قاشق|کف دست|سیخ|تکه|کاسه|عدد|گرم)").containsMatchIn(t)
        val hasFoodCalcIntent = t.contains("کالری") || t.contains("ماکرو") || t.contains("پروتئین") ||
            t.contains("حساب") || t.contains("مجموع") || t.contains("جمع") || (t.contains(" و ") && hasNumberOrUnit)
        if (!hasNumberOrUnit || !hasFoodCalcIntent) return null

        // اگر کاربر درباره گرم مشخص پرسیده باشد، مستقیم گرم را محاسبه کن
        val explicitGramMatches = Regex("(\\d+(?:\\.\\d+)?)\\s*گرم\\s+([^،,;؛و]+)").findAll(t).toList()
        val parsedItems: List<ParsedFood> = if (explicitGramMatches.isNotEmpty()) {
            explicitGramMatches.mapNotNull { m ->
                val g = m.groupValues[1].toDoubleOrNull()?.coerceIn(1.0, 3000.0) ?: return@mapNotNull null
                val nameFrag = m.groupValues[2]
                    .replace(Regex("(چند|چقدر|کالری|داره|دارد|میشه|می شه|است|هست|بهم|بگو|ماکرو|پروتئین).*"), "")
                    .trim()
                val food = bestFoodMatch(nameFrag, snap.foodPool) ?: return@mapNotNull null
                val f = g / 100.0
                ParsedFood(
                    name = food.name,
                    grams = g,
                    kcal = food.kcal100 * f,
                    protein = food.protein100 * f,
                    carb = food.carb100 * f,
                    fat = food.fat100 * f
                )
            }
        } else {
            val sanitized = t
                .replace(Regex("(چند|چقدر|کالری|داره|دارد|میشه|می شه|حساب کن|محاسبه|بگو|ماکرو|جمعش|مجموع)"), " ")
                .trim()
            VoiceParser.parse(sanitized, snap.foodPool)
        }

        if (parsedItems.isEmpty()) return null
        // اگر فقط یک آیتم بدون واحد عددی/گرامی بوده، اجازه بده پاسخ تک‌غذای استاندارد بهتر عمل کند
        if (parsedItems.size == 1 && explicitGramMatches.isEmpty() && !Regex("(\\d+|دو|سه|چهار|پنج|نیم|نصف|بشقاب|لیوان|قاشق|کف دست|سیخ|تکه|کاسه)").containsMatchIn(t)) {
            return null
        }

        val totalKcal = parsedItems.sumOf { it.kcal }
        val totalP = parsedItems.sumOf { it.protein }
        val totalC = parsedItems.sumOf { it.carb }
        val totalF = parsedItems.sumOf { it.fat }

        return buildString {
            append("🧮 محاسبه دقیق کالری و ماکرو (آفلاین):\n\n")
            parsedItems.forEach { it ->
                append("• ").append(it.name)
                    .append(" — ").append(Fa.gram(it.grams)).append(" گرم: ")
                    .append(Fa.kcal(it.kcal)).append(" کالری")
                    .append(" (پ ").append(Fa.d(it.protein)).append(" • ک ").append(Fa.d(it.carb)).append(" • چ ").append(Fa.d(it.fat)).append(")\n")
            }
            append("\n🔥 جمع کل: ").append(Fa.kcal(totalKcal)).append(" کیلوکالری")
            append("\n🥩 پروتئین: ").append(Fa.d(totalP)).append(" گرم | کربوهیدرات: ").append(Fa.d(totalC)).append(" گرم | چربی: ").append(Fa.d(totalF)).append(" گرم")
            if (snap.targetKcal > 0) {
                val sharePct = ((totalKcal / snap.targetKcal) * 100).roundToInt()
                append("\n\n📊 این مقدار برابر با ").append(Fa.num(sharePct)).append("٪ از هدف روزانه شماست.")
                val after = snap.remainingKcal - totalKcal
                if (after >= 0) append(" پس از خوردن آن، ").append(Fa.kcal(after)).append(" کیلوکالری دیگر جا دارید.")
                else append(" با خوردن آن، ").append(Fa.kcal(-after)).append(" کیلوکالری از سقف امروز بیشتر می‌شود.")
            }
        }
    }

    /** ۶) ساخت برنامه واقعی از پایگاه داده متناسب با هدف کاربر */
    fun smartPlanFromDb(snap: UserSnapshot, weekly: Boolean): String? {
        val pool = snap.foodPool.filter { it.kcal100 in 20.0..650.0 }
        if (pool.size < 12) return null
        val target = snap.targetKcal.takeIf { it > 0 } ?: 2000.0
        val goal = snap.profile?.goal ?: Goal.KEEP
        val bPool = pool.filter { it.category in listOf("صبحانه", "لبنیات", "حبوبات") }.ifEmpty { pool }
        val lPool = pool.filter { it.category in listOf("غذاهای ایرانی", "سوپ و خورش", "گوشت و پروتئین", "غذاهای دریایی") }.ifEmpty { pool }
        val dPool = pool.filter { it.category in listOf("سوپ و خورش", "گوشت و پروتئین", "غذاهای دریایی", "سبزیجات", "لبنیات") }.ifEmpty { pool }
        val sPool = pool.filter { it.category in listOf("میوه‌ها", "آجیل و دانه", "لبنیات", "سبزیجات") }.ifEmpty { pool }

        fun pickFor(candidates: List<Food>, mealKcal: Double, exclude: Set<Long>): Pair<Food, Int> {
            val fresh = candidates.filter { it.id !in exclude }.ifEmpty { candidates }
            val ranked = when (goal) {
                Goal.LOSE -> fresh.sortedByDescending { it.protein100 * 3.0 - it.kcal100 * 0.04 + it.commonWeight * 1.8 }
                Goal.GAIN -> fresh.sortedByDescending { it.protein100 * 1.5 + it.kcal100 * 0.04 + it.commonWeight * 1.8 }
                Goal.KEEP -> fresh.sortedByDescending { it.protein100 * 1.8 + it.commonWeight * 2.2 }
            }
            val pick = ranked.take(10).random()
            val grams = (mealKcal * 100.0 / pick.kcal100).roundToInt().coerceIn(30, 450)
            return pick to grams
        }

        val sb = StringBuilder()
        val goalLabel = goal.label
        if (weekly) {
            sb.append("🗓 برنامه پیشنهادی ۳ نمونه روز متنوع (هدف: ${Fa.kcal(target)} کیلوکالری • $goalLabel):\n")
            val used = mutableSetOf<Long>()
            listOf("روز اول", "روز دوم", "روز سوم").forEach { dayName ->
                val (b, bg) = pickFor(bPool, target * 0.25, used); used += b.id
                val (l, lg) = pickFor(lPool, target * 0.35, used); used += l.id
                val (d, dg) = pickFor(dPool, target * 0.30, used); used += d.id
                val (s, sg) = pickFor(sPool, target * 0.10, used); used += s.id
                sb.append("\n📌 ").append(dayName).append(":\n")
                    .append("• صبحانه: ").append(b.name).append(" (").append(Fa.num(bg)).append(" گرم)\n")
                    .append("• ناهار: ").append(l.name).append(" (").append(Fa.num(lg)).append(" گرم)\n")
                    .append("• شام: ").append(d.name).append(" (").append(Fa.num(dg)).append(" گرم)\n")
                    .append("• میان‌وعده: ").append(s.name).append(" (").append(Fa.num(sg)).append(" گرم)\n")
            }
            sb.append("\n💡 برای برنامه کامل ۷ روزه و جایگزینی هر وعده، صفحه «برنامه غذایی» را باز کنید.")
        } else {
            val used = mutableSetOf<Long>()
            val (b, bg) = pickFor(bPool, target * 0.25, used); used += b.id
            val (l, lg) = pickFor(lPool, target * 0.35, used); used += l.id
            val (d, dg) = pickFor(dPool, target * 0.30, used); used += d.id
            val (s, sg) = pickFor(sPool, target * 0.10, used); used += s.id
            sb.append("🍽 برنامه غذایی پیشنهادی امروز (${Fa.kcal(target)} کیلوکالری • $goalLabel):\n\n")
                .append("• صبحانه (≈${Fa.kcal(target * 0.25)} کالری): ").append(b.name).append(" — ").append(Fa.num(bg)).append(" گرم\n")
                .append("• ناهار (≈${Fa.kcal(target * 0.35)} کالری): ").append(l.name).append(" — ").append(Fa.num(lg)).append(" گرم\n")
                .append("• شام (≈${Fa.kcal(target * 0.30)} کالری): ").append(d.name).append(" — ").append(Fa.num(dg)).append(" گرم\n")
                .append("• میان‌وعده (≈${Fa.kcal(target * 0.10)} کالری): ").append(s.name).append(" — ").append(Fa.num(sg)).append(" گرم\n")
                .append("\n💡 با توجه به هدف شما اولویت روی غذاهای سیرکننده و متناسب از پایگاه داده اپ تنظیم شده است.")
        }
        return sb.toString()
    }

    /** تطبیق هوشمند بهترین غذا با بخش متن */
    fun bestFoodMatch(query: String, pool: List<Food>): Food? {
        val q = norm(query)
        if (q.length < 2) return null
        val exact = pool.filter { norm(it.name).contains(q, ignoreCase = true) }
        if (exact.isNotEmpty()) return exact.minByOrNull { norm(it.name).length }
        val qTokens = q.split(' ').filter { it.length >= 2 }.toSet()
        if (qTokens.isEmpty()) return null
        return pool.mapNotNull { food ->
            val fn = norm(food.name)
            val ft = fn.split(' ').filter { it.length >= 2 }.toSet()
            val hits = qTokens.count { qt -> ft.any { it.contains(qt) || qt.contains(it) } }
            if (hits > 0) food to (hits.toDouble() / (qTokens.size + ft.size)) else null
        }.maxByOrNull { it.second }?.takeIf { it.second >= 0.22 }?.first
    }
}
