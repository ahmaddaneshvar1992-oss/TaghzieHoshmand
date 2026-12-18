package ir.taghziehoshmand.app.ai

import ir.taghziehoshmand.app.core.Fa
import ir.taghziehoshmand.app.core.Goal
import ir.taghziehoshmand.app.core.HealthCalc
import ir.taghziehoshmand.app.data.model.Food
import ir.taghziehoshmand.app.data.model.MealEntry
import ir.taghziehoshmand.app.data.prefs.UserProfile
import kotlin.math.roundToInt

/** وضعیت لحظه‌ای کاربر که به پاسخ‌دهی (آنلاین و آفلاین) داده می‌شود */
data class UserSnapshot(
    val profile: UserProfile?,
    val kcalToday: Double,
    val proteinToday: Double,
    val carbToday: Double,
    val fatToday: Double,
    val targetKcal: Double,
    val waterMl: Int,
    val waterGoalMl: Int,
    val exerciseKcal: Double,
    val steps: Int,
    val weightTrend: String?,
    val remainingKcal: Double,
    val todayMeals: List<MealEntry> = emptyList(),
    val foodPool: List<Food> = emptyList(),
    val adaptiveInsight: String? = null,
    val ramadanMode: Boolean = false
)

/**
 * متخصص پیشرفته آفلاین تغذیه (موتور ترکیبی قاعده‌محور + محاسباتی + پایگاه داده ۳۳۹ غذایی).
 * بدون اینترنت هم گزارش دقیق امروز، مقایسه غذا، محاسبه چندغذایی، کالری‌سوزی ورزش و پاسخ تخصصی می‌دهد.
 */
class OfflineExpert(private val searchFood: suspend (String) -> List<Food>) {

    companion object {
        private val mealCalories = listOf(450, 600, 550, 150)
        private val breakfastIdeas = listOf(
            "نیمرو با نان سنگک", "عدسی با نان بربری", "نان و پنیر و گردو و چای",
            "حلیم گندم", "شیر با نان تست و عسل", "املت گوجه با نان", "کره و عسل با نان لواش"
        )
        private val lunchIdeas = listOf(
            "قورمه‌سبزی با برنج کم‌روغن", "چلوکباب کوبیده با سالاد شیرازی", "خوراک لوبیا با نان",
            "زرشک‌پلو با مرغ", "عدس‌پلو با کشمش و پیاز داغ", "کوکو سبزی با ماست", "فسنجان با برنج"
        )
        private val dinnerIdeas = listOf(
            "سوپ جو با مرغ", "ماهی گریل با سالاد", "خوراک مرغ و قارچ", "کوکو سیب‌زمینی با سالاد فصل",
            "ماست و خیار و گردو با نان", "میگو پخته با سبزیجات بخارپز", "تخم‌مرغ آب‌پز و سبزی"
        )
        private val snackIdeas = listOf(
            "یک عدد میوه", "مشتی آجیل خام", "ماست کم‌چرب", "سبزی خوردن و پنیر",
            "خیار و هویج", "کشمش و نخودچی"
        )
        private val tips = listOf(
            "برای کاهش وزن، نیم تا یک کیلوگرم در هفته کاهش، سالم‌ترین سرعت است.",
            "پروتئین کافی (حدود ۱٫۶ تا ۲ گرم به‌ازای هر کیلو وزن بدن) به حفظ عضلات کمک می‌کند.",
            "روزانه ۵ تا ۷ سرو میوه و سبزی، فیبر و سیری کافی می‌دهد.",
            "قبل از غذا یک لیوان آب بنوشید؛ به کنترل اشتها کمک می‌کند.",
            "غذا را آرام و با جویدن کامل بخورید؛ احساس سیری ۲۰ دقیقه بعد به مغز می‌رسد.",
            "شام را حداقل ۲ تا ۳ ساعت قبل از خواب بخورید.",
            "میان‌وعده سالم را از قبل آماده کنید تا سراغ تنقلات پرکالری نروید.",
            "روغن پخت‌وپز و سس‌ها معمولاً کالری پنهان دارند؛ مقدارشان را با قاشق اندازه بگیرید."
        )
    }

    private fun norm(s: String): String = s
        .replace('\u200c', ' ')
        .replace("ـ", "")
        .replace('ي', 'ی').replace('ك', 'ک').replace('ة', 'ه')
        .replace('أ', 'ا').replace('إ', 'ا').replace('ؤ', 'و').replace('ئ', 'ی')
        .replace(Regex("\\s+"), " ").trim()

    suspend fun reply(text: String, snap: UserSnapshot): String {
        val t = norm(text)
        val lower = t.replace(" ", "").lowercase()
        val has: (String) -> Boolean = { kw ->
            val k = norm(kw).lowercase()
            t.lowercase().contains(k) || lower.contains(k.replace(" ", ""))
        }

        // ۰) تشکر و احوال‌پرسی محاوره‌ای
        if (t.isBlank() || has("سلام") || has("درود") || has("درخدمت") || has("چطوری") || has("خوبی")) {
            return greeting(snap)
        }
        if (has("ممنون") || has("مرسی") || has("دمت گرم") || has("سپاس") || has("تشکر") || has("عالی بود")) {
            val name = snap.profile?.name?.takeIf { it.isNotBlank() } ?: "دوست من"
            return "خواهش می‌کنم $name! 😊 هر زمان نیاز به مقایسه غذا، محاسبه کالری یا برنامه جدید داشتی، همین‌جا بپرس."
        }

        // ۱) گزارش واقعی غذاهای ثبت‌شده امروز / وعده مشخص
        OfflineQuerySolver.todayMealsBreakdown(t, snap)?.let { return it }

        // ۲) محاسبه‌گر کالری‌سوزی ورزش بر اساس وزن واقعی کاربر
        OfflineQuerySolver.exerciseBurnCalculator(t, snap)?.let { return it }

        // ۳) مقایسه رودرروی دو غذا از پایگاه داده واقعی
        OfflineQuerySolver.compareFoods(t, snap.foodPool, snap.profile?.goal)?.let { return it }

        // ۴) رتبه‌بندی هوشمند غذاها (پرپروتئین، کم‌کالری، کم‌کربوهیدرات، کم‌چرب، پرکالری)
        OfflineQuerySolver.rankFoodsQuery(t, snap.foodPool)?.let { return it }

        // ۵) محاسبه‌گر کالری چندغذایی و مقداری (مثلاً ۲۰۰ گرم برنج و ۱۵۰ گرم مرغ)
        OfflineQuerySolver.multiFoodCalculator(t, snap)?.let { return it }

        // ۵.۵) الگوهای پیشرفته برنامه‌های ورزشی و تغذیه‌ای (خانگی، باشگاه، چربی‌سوزی، پرپروتئین، اقتصادی و...)
        OfflinePlanTemplates.match(t, snap)?.let { return it }

        // ۶) پایگاه دانش تخصصی شرایط بدنی و سبک زندگی
        OfflineKnowledgeBase.match(t, snap)?.let { return it }

        // ۷) خواص و فواید غذا
        if (has("خواص") || has("خاصیت") || has("فایده") || has("فواید") || (has("مفید") && !has("می تونم"))) {
            val found = findFoodInText(t)
            if (found != null) return foodBenefits(found)
            return "برای گفتن خواص، نام غذا را بنویسید؛ مثلاً «خواص تخم مرغ» یا «فواید ماست چیست؟»"
        }

        // ۸) پرسش کالری یک غذای مشخص
        if (has("کالری") && !has("امروز") && !has("باقیمانده") && !has("سوخته") && !has("هدف") && !has("باقی")) {
            val found = findFoodInText(t)
            if (found != null) return foodAnswer(found)
        }

        // ۹) وضعیت امروز
        if (has("امروز") && (has("کالری") || has("خورده") || has("مصرف") || has("وضعیت") || has("گزارش"))) {
            return todaySummary(snap)
        }

        // ۱۰) باقی‌مانده کالری
        if (has("باقیمانده") || has("باقی مانده") || has("بقیه") || (has("می تونم") && has("کالری")) || has("چقدر جا دارم")) {
            val rem = snap.remainingKcal
            val smartPick = if (snap.foodPool.isNotEmpty() && rem >= 40) {
                SnackSuggester.suggest(rem, snap.foodPool, limit = 3)
            } else emptyList()
            return buildString {
                if (rem >= 0) {
                    append("🔥 کالری باقی‌مانده امروز شما ${Fa.kcal(rem)} کیلوکالری است.")
                    if (rem < 150) append("\nسقف تقریباً پر شده؛ اگر گرسنه‌اید، یک گزینه خیلی سبک مثل سبزی و پنیر یا خیار بخورید.")
                    else append("\nمی‌توانید یک وعده سبک یا میان‌وعده متعادل در همین محدوده داشته باشید.")
                } else {
                    append("🔥 امروز ${Fa.kcal(-rem)} کیلوکالری بیش از هدف مصرف کرده‌اید.")
                    append("\nنگران نباشید؛ ۲۰ تا ۳۰ دقیقه پیاده‌روی آرام و یک شام خیلی سبک کمک می‌کند تعادل برگردد.")
                }
                if (smartPick.isNotEmpty()) {
                    append("\n\nپیشنهادهای آماده از پایگاه داده متناسب با بودجه فعلی:\n")
                    smartPick.forEach { (f, g) ->
                        append("• ${f.name} (${Fa.num(g)} گرم) — ${Fa.kcal(f.kcal100 * g / 100.0)} کالری\n")
                    }
                }
            }
        }

        // ۱۱) برنامه غذایی (ابتدا از پایگاه داده واقعی متناسب با هدف کاربر)
        if (has("برنامه") || has("رژیم")) {
            val isWeekly = has("هفتگی") || has("هفت")
            OfflineQuerySolver.smartPlanFromDb(snap, weekly = isWeekly)?.let { return it }
            return weeklyPlanText(snap, weekly = isWeekly)
        }

        // ۱۲) جایگزین غذا
        if (has("جایگزین") || has("به جای") || has("بهجای")) {
            val found = findFoodInText(t)
            if (found != null) return alternativesText(found, snap.foodPool)
            return "برای پیشنهاد جایگزین، نام غذا را بنویسید؛ مثلاً «جایگزین برنج سفید چی بخورم؟»"
        }

        // ۱۳) آب
        if (has("آب") && !has("آب پز") && !has("آبپز")) return waterAnswer(snap)

        // ۱۴) ورزش و قدم
        if (has("ورزش") || has("سوخته") || has("تمرین") || has("قدم") || has("گام")) {
            val burned = snap.exerciseKcal
            val stepGoal = snap.profile?.stepGoal ?: 10000
            val base = if (burned > 0) {
                "🏃 امروز با ورزش ${Fa.kcal(burned)} کیلوکالری سوزانده‌اید و ${Fa.num(snap.steps)} از هدف ${Fa.num(stepGoal)} قدم برداشته‌اید."
            } else {
                "🏃 امروز هنوز ورزشی ثبت نکرده‌اید (${Fa.num(snap.steps)} قدم ثبت شده). فقط ۳۰ دقیقه پیاده‌روی تند حدود ${Fa.kcal(4.3 * (snap.profile?.weightKg ?: 70.0) * 0.5)} کیلوکالری برای وزن شما می‌سوزاند."
            }
            return "$base\n\n💡 برای محاسبه کالری‌سوزی هر فعالیت، بپرسید: «۴۵ دقیقه دویدن چند کالری می‌سوزونه؟»"
        }

        // ۱۵) وزن و پیشرفت تطبیقی
        if (has("وزن") || has("پیشرفت")) {
            return buildString {
                append(
                    snap.weightTrend?.let { "⚖️ وضعیت وزن شما: $it.\n${adviceByGoal(snap)}" }
                        ?: "هنوز سنجش وزنی ثبت نشده. هر هفته صبح ناشتا وزنتان را ثبت کنید تا روند را دقیق تحلیل کنم."
                )
                snap.adaptiveInsight?.let { append("\n\n📈 ").append(it) }
            }
        }

        // ۱۶) وعده‌های خاص (با توجه به بودجه باقی‌مانده و دیتابیس واقعی)
        if (has("صبحانه")) return mealSuggest("صبحانه", breakfastIdeas, mealCalories[0], snap, listOf("صبحانه", "لبنیات", "حبوبات"))
        if (has("ناهار")) return mealSuggest("ناهار", lunchIdeas, mealCalories[1], snap, listOf("غذاهای ایرانی", "سوپ و خورش", "گوشت و پروتئین"))
        if (has("شام")) return mealSuggest("شام", dinnerIdeas, mealCalories[2], snap, listOf("سوپ و خورش", "گوشت و پروتئین", "غذاهای دریایی", "سبزیجات", "لبنیات"))
        if (has("میان وعده") || has("میانوعده") || has("عصرانه") || has("اسنک")) {
            return if (snap.foodPool.isNotEmpty()) {
                SnackSuggester.reply(snap.remainingKcal, snap.foodPool, snap.ramadanMode)
            } else {
                mealSuggest("میان‌وعده", snackIdeas, mealCalories[3], snap, emptyList())
            }
        }

        // ۱۷) پروتئین و ماکرو با پیشنهاد دقیق از دیتابیس برای جبران کمبود
        if (has("پروتئین") || has("ماکرو")) {
            val tg = snap.profile?.targets()
            val targetP = tg?.proteinG ?: 0.0
            val diffP = (targetP - snap.proteinToday).roundToInt()
            val proteinPick = snap.foodPool
                .filter { it.protein100 >= 12 && it.kcal100 > 20 }
                .sortedByDescending { it.protein100 / it.kcal100 }
                .take(3)
            return buildString {
                append("🥩 گزارش ماکرو امروز:\n")
                append("• پروتئین: ${Fa.d(snap.proteinToday)} گرم" + (if (targetP > 0) " از هدف ${Fa.kcal(targetP)} گرم" else "") + "\n")
                append("• کربوهیدرات: ${Fa.d(snap.carbToday)} گرم" + (if (tg != null) " از هدف ${Fa.kcal(tg.carbG)} گرم" else "") + "\n")
                append("• چربی: ${Fa.d(snap.fatToday)} گرم" + (if (tg != null) " از هدف ${Fa.kcal(tg.fatG)} گرم" else ""))
                if (targetP > 0) {
                    if (diffP > 0) append("\n\nبرای رسیدن به هدف پروتئین، حدود ${Fa.num(diffP)} گرم دیگر نیاز دارید.")
                    else append("\n\n👏 آفرین! هدف پروتئین امروز را کامل کرده‌اید.")
                }
                if (proteinPick.isNotEmpty() && (targetP == 0.0 || diffP > 0)) {
                    append("\nگزینه‌های پرپروتئین و سبک از پایگاه داده: ")
                    append(proteinPick.joinToString("، ") { "${it.name} (${Fa.d(it.protein100)}g/۱۰۰g)" })
                }
            }
        }
        if (has("کربوهیدرات")) {
            val tg = snap.profile?.targets()?.carbG ?: 0.0
            return "🌾 کربوهیدرات امروز شما ${Fa.d(snap.carbToday)} گرم است" +
                (if (tg > 0) " از هدف ${Fa.kcal(tg)} گرمی. " else ". ") +
                "منابع سالم و دیرجذب: نان سنگک، جو دوسر، عدسی، حبوبات، سیب‌زمینی پخته و برنج همراه سالاد."
        }
        if (has("چربی") || has("چرب")) {
            val tg = snap.profile?.targets()?.fatG ?: 0.0
            return "🫒 چربی امروز شما ${Fa.d(snap.fatToday)} گرم است" +
                (if (tg > 0) " از هدف ${Fa.kcal(tg)} گرمی. " else ". ") +
                "منابع سالم: روغن زیتون خام، گردو، بادام، ماهی و آووکادو (حدود ۱ تا ۲ قاشق روغن پخت در روز کافی است)."
        }

        // ۱۸) BMI و وزن ایده‌آل
        if (has("bmi") || has("بی ام") || has("ایده ال") || has("ایده آل")) {
            val p = snap.profile ?: return "اول پروفایل بدنی‌تان را کامل کنید تا BMI و وزن ایده‌آل را حساب کنم."
            val bmi = HealthCalc.bmi(p.weightKg, p.heightCm)
            val ideal = p.results().idealWeight
            val minHealthy = 18.5 * (p.heightCm / 100.0) * (p.heightCm / 100.0)
            val maxHealthy = 24.9 * (p.heightCm / 100.0) * (p.heightCm / 100.0)
            return "📏 شاخص توده بدنی (BMI) شما: ${Fa.d(bmi, 1)} — «${HealthCalc.bmiLabel(bmi)}»\n" +
                "• محدوده وزن سالم برای قد ${Fa.num(p.heightCm.roundToInt())} سانتی‌متر: ${Fa.weight(minHealthy)} تا ${Fa.weight(maxHealthy)} کیلوگرم\n" +
                "• وزن ایده‌آل پیشنهادی: حدود ${Fa.weight(ideal)} کیلوگرم"
        }

        // ۱۹) کالری هدف / TDEE / BMR
        if (has("هدف") || has("tdee") || has("تدی") || has("bmr") || has("متابولیسم پایه")) {
            val p = snap.profile ?: return "برای محاسبه کالری هدف، پروفایل بدنی را کامل کنید."
            val res = p.results()
            return "🎯 محاسبه دقیق متابولیسم و هدف شما:\n" +
                "• متابولیسم پایه (BMR): ${Fa.kcal(res.bmr)} کیلوکالری\n" +
                "• کالری نگهداری (TDEE): ${Fa.kcal(res.tdee)} کیلوکالری\n" +
                "• کالری هدف روزانه: ${Fa.kcal(p.targetKcal)} کیلوکالری (${p.goal.label})\n" +
                "• توزیع پیشنهادی: صبحانه ۲۵٪ • ناهار ۳۵٪ • شام ۳۰٪ • میان‌وعده ۱۰٪"
        }

        // ۲۰) آخرین تلاش: اگر نام غذایی در متن هست، همان را معرفی و خواصش را بگو
        findFoodInText(t)?.let { return foodBenefits(it) }

        return fallback(snap)
    }

    private fun greeting(snap: UserSnapshot): String {
        val name = snap.profile?.name?.takeIf { it.isNotBlank() } ?: "دوست من"
        return "سلام $name! 👋\nمربی تغذیه هوشمند شما هستم — نسخه آفلاین پیشرفته آماده پاسخ فوری روی گوشی است.\n\n" +
            "کارهایی که همین الان و بدون اینترنت انجام می‌دهم:\n" +
            "• 📋 گزارش دقیق امروز: «امروز چی خوردم؟»\n" +
            "• 🧮 محاسبه چندغذایی: «۲۰۰ گرم برنج و ۱۵۰ گرم مرغ چند کالری داره؟»\n" +
            "• ⚖️ مقایسه غذاها: «برنج یا ماکارونی؟»\n" +
            "• 🏆 جستجوی هوشمند: «غذاهای پرپروتئین» یا «شام سبک»\n" +
            "• 🏃 کالری‌سوزی ورزش: «۴۵ دقیقه پیاده‌روی چند کالری می‌سوزونه؟»\n" +
            "• 🏋️ برنامه‌های ورزشی و تغذیه‌ای: «برنامه ورزش در خانه»، «برنامه باشگاه»، «رژیم پرپروتئین»، «برنامه اقتصادی»\n" +
            "• 🩺 راهنمای دیابت، کبد چرب، استاپ وزنی، کم‌خونی، تیروئید، فستینگ و بیش از ۲۰ موضوع دیگر"
    }

    private fun todaySummary(snap: UserSnapshot): String {
        val pct = if (snap.targetKcal > 0) (snap.kcalToday / snap.targetKcal * 100).roundToInt() else 0
        return "گزارش امروز:\n" +
            "• کالری: ${Fa.kcal(snap.kcalToday)} از ${Fa.kcal(snap.targetKcal)} کیلوکالری (${Fa.num(pct)}٪)\n" +
            "• پروتئین: ${Fa.d(snap.proteinToday)} گرم\n" +
            "• کربوهیدرات: ${Fa.d(snap.carbToday)} گرم\n" +
            "• چربی: ${Fa.d(snap.fatToday)} گرم\n" +
            "• آب: ${Fa.num(snap.waterMl)} از ${Fa.num(snap.waterGoalMl)} میلی‌لیتر\n" +
            "• ورزش: ${Fa.kcal(snap.exerciseKcal)} کیلوکالری (${Fa.num(snap.steps)} قدم)\n\n" +
            when {
                pct < 80 -> "هنوز ${Fa.kcal(snap.remainingKcal)} کیلوکالری جا دارید."
                pct <= 105 -> "عالی! دقیقاً در محدوده هدف هستید."
                else -> "کمی از سقف هدف گذشته‌اید؛ یک پیاده‌روی کوتاه جبران خوبی است."
            }
    }

    private fun mealSuggest(
        meal: String,
        ideas: List<String>,
        kcal: Int,
        snap: UserSnapshot,
        categories: List<String>
    ): String {
        val budget = if (snap.remainingKcal in 120.0..kcal.toDouble()) snap.remainingKcal.roundToInt() else kcal
        val dbChoices = if (snap.foodPool.isNotEmpty() && categories.isNotEmpty()) {
            val goal = snap.profile?.goal ?: Goal.KEEP
            val filtered = snap.foodPool.filter { it.category in categories && it.kcal100 in 30.0..500.0 }
            val ranked = when (goal) {
                Goal.LOSE -> filtered.sortedByDescending { it.protein100 * 3.0 - it.kcal100 * 0.05 + it.commonWeight }
                Goal.GAIN -> filtered.sortedByDescending { it.protein100 * 1.5 + it.kcal100 * 0.04 + it.commonWeight }
                Goal.KEEP -> filtered.sortedByDescending { it.protein100 * 2.0 + it.commonWeight * 1.5 }
            }
            ranked.take(8).shuffled().take(3)
        } else emptyList()

        if (dbChoices.isNotEmpty()) {
            return buildString {
                append("🍽 ۳ پیشنهاد هوشمند $meal متناسب با هدف و بودجه (~${Fa.num(budget)} کالری):\n\n")
                dbChoices.forEach { f ->
                    val g = (budget * 100.0 / f.kcal100).roundToInt().coerceIn(40, 400)
                    val realKcal = f.kcal100 * g / 100.0
                    val realProt = f.protein100 * g / 100.0
                    append("• ${f.name} — ${Fa.num(g)} گرم (${Fa.kcal(realKcal)} کالری • ${Fa.d(realProt)}g پروتئین)\n")
                }
                append("\nنکته: با یک بشقاب سبزی خوردن یا سالاد شروع کنید تا سیری طولانی‌تر شود.")
            }
        }

        val a = ideas.random()
        val b = ideas.filter { it != a }.random()
        return "دو پیشنهاد $meal با حدود ${Fa.num(budget)} کیلوکالری:\n• $a\n• $b\n\nنکته: با یک بشقاب سبزی خوردن شروع کنید تا سیری زودتر برسد."
    }

    private suspend fun findFoodInText(text: String): Food? {
        val cleaned = norm(text.replace(Regex("[؟?!.,،:؛«»\\[\\]()ـ]"), " "))
        val stopWords = setOf(
            "خواص", "خاصیت", "خاصیتی", "فواید", "فایده", "مفید", "بد", "مضر",
            "چند", "داره", "دارد", "داری", "چیه", "چیست", "چقدر", "کالری",
            "بیشترین", "کمترین", "چه", "چی", "چیها", "ها", "های", "است", "هست", "هستش",
            "از", "در", "با", "و", "برای", "که", "می", "به", "یک", "شده",
            "غذا", "غذای", "مصرف", "خوردن", "خوردم", "بخورم", "سلام", "لطفا", "من", "تو", "رو",
            "جایگزین", "سالم", "کم", "زیاد"
        )
        val words = cleaned.split(Regex("\\s+"))
            .map { it.trim().removeSuffix("های").removeSuffix("ها").trim() }
            .filter { it.length >= 2 && it !in stopWords }
        if (words.isEmpty()) return null
        val candidates = mutableListOf(words.joinToString(" "))
        if (words.size > 1) {
            candidates.add(words.dropLast(1).joinToString(" "))
            words.sortedByDescending { it.length }.forEach { candidates.add(it) }
        }
        for (q in candidates) {
            if (q.length < 2) continue
            val results = searchFood(q)
            if (results.isNotEmpty()) return results.firstOrNull()
        }
        return null
    }

    private fun foodBenefits(f: Food): String {
        val perks = mutableListOf<String>()
        if (f.kcal100 < 60) perks += "کم‌کالری است و در برنامه کاهش وزن گزینه بسیار خوبی است."
        else if (f.kcal100 > 300) perks += "کالری بالایی دارد؛ سهم مصرف را به «${f.servingLabel}» محدود کنید."
        if (f.protein100 >= 10) perks += "پروتئین قابل‌توجهی دارد؛ برای سیری طولانی و حفظ عضلات عالی است."
        if (f.carb100 >= 25) perks += "کربوهیدرات کافی برای انرژی دارد؛ بهترین زمان مصرف قبل یا بعد فعالیت بدنی است."
        if (f.fat100 >= 15) perks += "چربی بالایی دارد؛ در مصرف روزانه اعتدال را رعایت کنید."
        perks += when {
            f.category.contains("میوه") -> "منبع ویتامین‌ها، فیبر و آنتی‌اکسیدان‌هاست؛ روزانه ۲ تا ۳ سرو میوه توصیه می‌شود."
            f.category.contains("سبزی") -> "فیبر و ویتامین بالا با کالری بسیار کم؛ هر جا توانستید به وعده اضافه کنید."
            f.category.contains("لبنیات") -> "منبع کلسیم و پروتئین برای استحکام استخوان است؛ نسخه کم‌چرب بهتر است."
            f.category.contains("دریایی") -> "منبع پروتئین کامل، امگا۳ و ید است؛ بخارپز یا گریل بهتر از سرخ‌شده."
            f.category.contains("گوشت") -> "منبع پروتئین کامل، آهن و ویتامین B12 است؛ گریل یا بخارپز بهتر از سرخ‌شده."
            f.category.contains("حبوب") -> "فیبر و انرژی پایدار می‌دهد و جایگزین خوبی برای نان و برنج سفید است."
            f.category.contains("شیرینی") || f.category.contains("تنقلات") -> "کالری بالا و ارزش غذایی کم دارد؛ بهتر است گاهی و در مقدار کم مصرف شود."
            else -> "در یک برنامه متعادل، مصرف با اندازه سهم استاندارد بهترین اثر را دارد."
        }
        return foodAnswer(f) + "\n\nنکات تغذیه‌ای:\n" + perks.joinToString("\n") { "• $it" }
    }

    private fun foodAnswer(f: Food): String =
        "«${f.name}» به‌ازای هر ۱۰۰ گرم:\n" +
            "• کالری: ${Fa.kcal(f.kcal100)} کیلوکالری\n" +
            "• پروتئین: ${Fa.d(f.protein100)} گرم\n" +
            "• کربوهیدرات: ${Fa.d(f.carb100)} گرم\n" +
            "• چربی: ${Fa.d(f.fat100)} گرم\n\n" +
            "سهم استاندارد «${f.servingLabel}» حدود ${Fa.kcal(f.kcal100 * f.servingGrams / 100)} کیلوکالری است."

    private fun alternativesText(f: Food, pool: List<Food>): String {
        val dbAlts = if (pool.isNotEmpty()) {
            pool.filter {
                it.id != f.id && it.kcal100 < f.kcal100 * 0.78 && it.kcal100 > 20 &&
                    (it.category == f.category || it.protein100 >= f.protein100 * 0.7)
            }.sortedBy { kotlin.math.abs(it.kcal100 - f.kcal100 * 0.55) }.take(4)
        } else emptyList()

        if (dbAlts.isNotEmpty()) {
            return buildString {
                append("🍃 جایگزین‌های سبک‌تر برای «${f.name}» (${Fa.kcal(f.kcal100)} کالری در ۱۰۰ گرم):\n\n")
                dbAlts.forEach { a ->
                    append("• ${a.name} — ${Fa.kcal(a.kcal100)} کالری (${Fa.kcal(f.kcal100 - a.kcal100)} کالری کمتر)\n")
                }
                append("\nیا همان غذا را با نسخه بخارپز/آب‌پز و یک بشقاب سالاد مصرف کنید.")
            }
        }
        val ratio = 0.8
        return "به‌جای «${f.name}» (${Fa.kcal(f.kcal100)} کالری در ۱۰۰ گرم) این گزینه‌های کم‌کالری‌تر را امتحان کنید:\n" +
            "• همان غذا با سهم ${Fa.num((f.servingGrams * ratio).roundToInt())} گرمی — حدود ${Fa.kcal(f.kcal100 * f.servingGrams * ratio / 100)} کالری\n" +
            "• نسخه بخارپز یا آب‌پز به‌جای سرخ‌شده (۳۰ تا ۴۰٪ کمتر)\n" +
            "• نصف سهم + یک بشقاب سالاد یا سبزی بخارپز برای سیری بیشتر"
    }

    private fun waterAnswer(snap: UserSnapshot): String {
        val pct = if (snap.waterGoalMl > 0) (snap.waterMl * 100 / snap.waterGoalMl) else 0
        val left = (snap.waterGoalMl - snap.waterMl).coerceAtLeast(0)
        val glasses = (left + 249) / 250
        return "💧 آب امروز: ${Fa.num(snap.waterMl)} از ${Fa.num(snap.waterGoalMl)} میلی‌لیتر (${Fa.num(pct)}٪).\n" +
            when {
                pct < 50 -> "حدود ${Fa.num(glasses)} لیوان دیگر باقی مانده؛ همین حالا یک تا دو لیوان آب بنوشید."
                pct < 100 -> "خوب پیش رفته‌اید؛ حدود ${Fa.num(glasses)} لیوان دیگر تا هدف امروز باقی است."
                else -> "فوق‌العاده! هدف آب امروز کامل شده است 👏"
            }
    }

    private fun adviceByGoal(snap: UserSnapshot): String = when (snap.profile?.goal) {
        Goal.LOSE -> {
            val pace = snap.profile.weeklyPaceKg.takeIf { it in 0.2..1.0 } ?: 0.5
            val remain = (snap.profile.weightKg - snap.profile.goalWeightKg).coerceAtLeast(0.0)
            val weeks = (remain / pace).roundToInt()
            if (remain > 0.3) "با سرعت ${Fa.weight(pace)} کیلو در هفته حدود ${Fa.num(weeks)} هفته تا وزن هدف فاصله دارید؛ پروتئین بالا را حفظ کنید."
            else "بسیار نزدیک وزن هدف هستید! تمرکز را روی تثبیت وزن بگذارید."
        }
        Goal.GAIN -> "افزایش آرام با کالری متعادل، پروتئین کافی و تمرین قدرتی بهترین مسیر است."
        else -> "حفظ وزن یعنی پایداری؛ کالری را نزدیک هدف روزانه نگه دارید."
    }

    fun weeklyPlanText(snap: UserSnapshot, weekly: Boolean = true): String {
        val target = snap.targetKcal.takeIf { it > 0 } ?: 2000.0
        val breakfast = (target * 0.25).roundToInt()
        val lunch = (target * 0.35).roundToInt()
        val dinner = (target * 0.30).roundToInt()
        val snack = (target * 0.10).roundToInt()
        val head = if (weekly)
            "برنامه غذایی هفتگی متعادل با ${Fa.kcal(target)} کیلوکالری در روز:"
        else
            "برنامه غذایی امروز با ${Fa.kcal(target)} کیلوکالری:"
        val day = listOf(
            "• صبحانه: ${breakfastIdeas.random()} (تقریباً ${Fa.num(breakfast)} کالری)",
            "• میان‌وعده: ${snackIdeas.random()} (تقریباً ${Fa.num(snack)} کالری)",
            "• ناهار: ${lunchIdeas.random()} (تقریباً ${Fa.num(lunch)} کالری)",
            "• شام: ${dinnerIdeas.random()} (تقریباً ${Fa.num(dinner)} کالری)"
        ).joinToString("\n")
        return "$head\n$day\n\n💡 ${tips.random()}"
    }

    private fun fallback(snap: UserSnapshot): String {
        val t = tips.random()
        return "سؤال را کمی دقیق‌تر بنویسید تا بهتر و عددی‌تر پاسخ بدهم؛ مثلاً:\n" +
            "• «امروز چی خوردم؟»\n" +
            "• «۲۰۰ گرم برنج و ۱۵۰ گرم مرغ چند کالری داره؟»\n" +
            "• «برنج یا ماکارونی؟»\n" +
            "• «غذاهای پرپروتئین»\n" +
            "• «۳۰ دقیقه پیاده‌روی چند کالری می‌سوزونه؟»\n" +
            "• «استاپ وزنی چیکار کنم؟»\n\n" +
            "💡 نکته امروز: $t"
    }
}
