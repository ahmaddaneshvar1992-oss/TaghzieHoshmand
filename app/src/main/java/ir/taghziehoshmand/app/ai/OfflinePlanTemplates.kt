package ir.taghziehoshmand.app.ai

import ir.taghziehoshmand.app.core.Fa
import ir.taghziehoshmand.app.core.Goal
import ir.taghziehoshmand.app.core.HealthCalc
import ir.taghziehoshmand.app.data.model.Food
import kotlin.math.roundToInt

/**
 * الگوهای پیشرفته آفلاین برای تولید برنامه‌های ورزشی و تغذیه‌ای شخصی‌سازی‌شده.
 * تمام محاسبات (کالری هدف، پروتئین، کالری‌سوزی بر اساس وزن واقعی، مقدار گرم غذاها از پایگاه داده)
 * کاملاً آفلاین روی دستگاه انجام می‌شود.
 */
object OfflinePlanTemplates {

    private fun norm(s: String): String = Fa.latin(s)
        .replace('\u200c', ' ')
        .replace("ـ", "")
        .replace('ي', 'ی').replace('ك', 'ک').replace('ة', 'ه')
        .replace('أ', 'ا').replace('إ', 'ا').replace('ؤ', 'و').replace('ئ', 'ی')
        .replace(Regex("[؟?!.,،:؛«»\\[\\]()]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .lowercase()

    fun match(rawText: String, snap: UserSnapshot): String? {
        val t = norm(rawText)
        val c = t.replace(" ", "")
        fun has(vararg kws: String) = kws.any {
            val n = norm(it)
            t.contains(n) || c.contains(n.replace(" ", ""))
        }

        // ===== ۱) برنامه‌های ورزشی + ترکیبی =====
        if (has("برنامه ورزش و تغذیه", "برنامه جامع", "برنامه کامل", "ورزش و تغذیه", "برنامه ورزشی هفتگی", "برنامه لاغری کامل", "برنامه تناسب")) {
            return combinedWeeklyPlan(snap)
        }
        if (has("تغذیه ورزشی", "قبل تمرین", "بعد تمرین", "قبل باشگاه", "بعد باشگاه", "قبل ورزش", "بعد ورزش")) {
            return prePostWorkoutNutrition(snap)
        }
        if (has("برنامه ورزش در خانه", "برنامه ورزشی خانگی", "ورزش در خانه", "تمرین خانگی", "تمرین در خانه", "بدون وسیله", "بدون باشگاه", "بدون تجهیزات")) {
            return homeWorkoutPlan(snap)
        }
        if (has("برنامه باشگاه", "برنامه بدنسازی", "برنامه تمرینی", "برنامه ورزشی", "تمرین با وزنه", "برنامه حجم", "برنامه کات")) {
            return gymWorkoutPlan(snap, isCut = has("کات", "چربی سوزی", "لاغری"))
        }
        if (has("برنامه چربی سوزی", "برنامه هوازی", "برنامه شکم", "شکم و پهلو", "برنامه پیاده روی", "برنامه hiit", "برنامه دویدن")) {
            return cardioAndCorePlan(snap)
        }
        if (has("ورزش مبتدی", "تازه کار", "شروع ورزش", "بدون پرش", "کم فشار", "زانو درد", "کمردرد")) {
            return beginnerLowImpactPlan(snap)
        }
        if (has("حرکات کششی", "برنامه کششی", "اصلاحی", "قوز پشت", "گردن درد", "پشت میزنشین", "رفع خستگی", "برنامه یوگا")) {
            return mobilityStretchingPlan()
        }

        // ===== ۲) الگوهای تخصصی تغذیه‌ای =====
        if (has("رژیم پرپروتئین", "برنامه پرپروتئین", "رژیم پروتئین", "برنامه پروتئین")) {
            return highProteinTemplate(snap)
        }
        if (has("رژیم اقتصادی", "برنامه اقتصادی", "غذای ارزان", "غذاهای ارزان", "برنامه ارزان", "دانشجویی", "بودجه کم")) {
            return budgetIranianTemplate(snap)
        }
        if (has("رژیم لوکارب", "کم کربوهیدرات", "رژیم کتو", "بدون برنج", "بدون نان")) {
            return lowCarbTemplate(snap)
        }
        if (has("گیاهخوار", "گیاه‌خوار", "وجترین", "وگان", "بدون گوشت")) {
            return vegetarianTemplate(snap)
        }
        if (has("مدیترانه", "ضدالتهاب", "بشقاب سالم", "الگوی غذایی", "تقسیم بشقاب")) {
            return mediterraneanPlateTemplate(snap)
        }
        if (has("برنامه فستینگ", "وعده های فستینگ", "16:8", "۱۶:۸", "۱۶ به ۸", "فستینگ") &&
            has("برنامه", "وعده", "چی بخورم", "الگو", "رژیم")
        ) {
            return fastingScheduleTemplate(snap)
        }

        return null
    }

    private fun userWeight(snap: UserSnapshot): Double =
        snap.profile?.weightKg?.takeIf { it in 25.0..250.0 } ?: 70.0

    private fun userTargetKcal(snap: UserSnapshot): Double =
        snap.targetKcal.takeIf { it in 1000.0..6000.0 } ?: 2000.0

    private fun userProteinGoal(snap: UserSnapshot): Int {
        val fromProfile = snap.profile?.targets()?.proteinG?.takeIf { it > 30 }
        if (fromProfile != null) return fromProfile.roundToInt()
        val factor = when (snap.profile?.goal) {
            Goal.GAIN -> 1.8
            Goal.LOSE -> 1.7
            else -> 1.4
        }
        return (userWeight(snap) * factor).roundToInt()
    }

    private fun findBestFoods(pool: List<Food>, keywords: List<String>, limit: Int = 2): List<Food> {
        if (pool.isEmpty()) return emptyList()
        return pool.filter { f ->
            val n = norm(f.name)
            keywords.any { n.contains(norm(it)) }
        }.sortedByDescending { it.commonWeight }.take(limit)
    }

    private fun formatScaledFood(f: Food, mealKcal: Double): String {
        val safeKcal100 = f.kcal100.coerceAtLeast(15.0)
        val g = (mealKcal * 100.0 / safeKcal100).roundToInt().coerceIn(30, 420)
        val actual = safeKcal100 * g / 100.0
        val prot = f.protein100 * g / 100.0
        return "${f.name} (${Fa.num(g)} گرم • ${Fa.kcal(actual)} کالری • ${Fa.d(prot)}g پروتئین)"
    }

    private fun homeWorkoutPlan(snap: UserSnapshot): String {
        val w = userWeight(snap)
        val burn30 = (5.5 * w * 0.5).roundToInt()
        val pGoal = userProteinGoal(snap)
        return "🏠 برنامه ورزشی خانگی بدون تجهیزات (۳ تا ۴ روز در هفته):\n\n" +
            "• گرم‌کردن (۵ دقیقه): درجا زدن آرام، چرخش شانه و کمر، زانوبلند سبک\n" +
            "• مدار اصلی (۳ دور — بین حرکات ۳۰ ثانیه و بین دورها ۹۰ ثانیه استراحت):\n" +
            "  ۱. اسکوات وزن بدن: ۳ ست × ۱۲ تا ۱۵ تکرار\n" +
            "  ۲. شنا سوئدی (روی زمین یا زانو/دیوار): ۳ ست × ۸ تا ۱۲ تکرار\n" +
            "  ۳. لانج به عقب (هر پا): ۳ ست × ۱۰ تکرار\n" +
            "  ۴. پلانک شکم: ۳ ست × ۳۰ تا ۴۵ ثانیه\n" +
            "  ۵. پل باسن (Glute Bridge): ۳ ست × ۱۵ تکرار\n" +
            "  ۶. کوهنورد (Mountain Climber): ۳ ست × ۲۰ ثانیه\n" +
            "  ۷. پروانه (Jumping Jack): ۳ ست × ۳۰ ثانیه\n" +
            "• سرد کردن (۵ دقیقه): کشش ران، ساق، کمر و شانه\n\n" +
            "🔥 کالری‌سوزی تقریبی برای وزن ${Fa.weight(w)} کیلوگرم: حدود ${Fa.num(burn30)} کیلوکالری در هر جلسه ۳۰ دقیقه‌ای\n" +
            "🥗 تغذیه همراه: هدف روزانه ${Fa.kcal(userTargetKcal(snap))} کالری و ${Fa.num(pGoal)} گرم پروتئین (بعد از تمرین تخم‌مرغ آب‌پز، ماست یونانی یا مرغ + میوه عالی است)."
    }

    private fun gymWorkoutPlan(snap: UserSnapshot, isCut: Boolean): String {
        val w = userWeight(snap)
        val goal = snap.profile?.goal ?: Goal.KEEP
        val targetLabel = when {
            isCut || goal == Goal.LOSE -> "چربی‌سوزی و حفظ عضله (کات)"
            goal == Goal.GAIN -> "عضله‌سازی و افزایش حجم خشک"
            else -> "تناسب اندام و قدرت عمومی"
        }
        val burn = ((if (isCut || goal == Goal.LOSE) 5.8 else 4.8) * w * 0.85).roundToInt()
        val pGoal = (w * (if (goal == Goal.GAIN || isCut) 1.85 else 1.5)).roundToInt()
        return "🏋️ برنامه بدنسازی ۳ روزه باشگاه — هدف: $targetLabel:\n\n" +
            "📌 روز ۱ — بالاتنه هل‌دادنی (سینه، سرشانه، پشت‌بازو):\n" +
            "  • پرس سینه هالتر یا دمبل: ۴ × ۱۰\n" +
            "  • پرس بالاسینه دمبل: ۳ × ۱۲\n" +
            "  • نشر جانب دمبل: ۳ × ۱۵\n" +
            "  • پشت‌بازو سیم‌کش: ۳ × ۱۲\n" +
            "📌 روز ۲ — پایین‌تنه و شکم:\n" +
            "  • اسکوات یا پرس پا: ۴ × ۱۰\n" +
            "  • ددلیفت رومانیایی دمبل: ۳ × ۱۲\n" +
            "  • جلوپا دستگاه: ۳ × ۱۲\n" +
            "  • ساق پا ایستاده: ۳ × ۱۵ + پلانک ۳ × ۴۵ ثانیه\n" +
            "📌 روز ۳ — بالاتنه کششی (زیربغل، جلوبازو، کول):\n" +
            "  • زیربغل سیم‌کش از جلو: ۴ × ۱۰\n" +
            "  • قایقی (Seated Row): ۳ × ۱۲\n" +
            "  • نشر خم (دلتوئید خلفی): ۳ × ۱۵\n" +
            "  • جلوبازو دمبل: ۳ × ۱۲\n\n" +
            (if (isCut || goal == Goal.LOSE)
                "⏱ پایان هر جلسه: ۱۵ تا ۲۰ دقیقه تردمیل شیب‌دار یا دوچرخه ثابت\n"
            else
                "⏱ استراحت بین ست‌ها: ۶۰ تا ۹۰ ثانیه • هر هفته سعی کنید ۱ تا ۲ تکرار یا مقدار کمی وزنه اضافه کنید\n") +
            "🔥 کالری‌سوزی تقریبی هر جلسه: حدود ${Fa.num(burn)} کیلوکالری\n" +
            "🥩 پروتئین پیشنهادی روزانه: ${Fa.num(pGoal)} گرم | کالری هدف: ${Fa.kcal(userTargetKcal(snap))} کیلوکالری"
    }

    private fun cardioAndCorePlan(snap: UserSnapshot): String {
        val w = userWeight(snap)
        val walkBurn = (4.3 * w * 0.65).roundToInt()
        val hiitBurn = (8.0 * w * 0.25).roundToInt()
        return "🔥 برنامه چربی‌سوزی هوازی و شکم/پهلو (۴ روز در هفته):\n\n" +
            "• شنبه و سه‌شنبه (هوازی پایدار — ۴۰ دقیقه):\n" +
            "  پیاده‌روی تند یا دوچرخه ثابت با سرعتی که کمی نفس‌نفس بزنید (حدود ${Fa.num(walkBurn)} کالری)\n" +
            "• دوشنبه و پنج‌شنبه (HIIT کوتاه + شکم — ۲۵ دقیقه):\n" +
            "  – ۵ دقیقه گرم‌کردن\n" +
            "  – ۶ دور: ۳۰ ثانیه حرکت تند (پروانه، زانوبلند یا طناب زدن) + ۶۰ ثانیه راه رفتن آرام (حدود ${Fa.num(hiitBurn)} کالری)\n" +
            "  – شکم و پهلو (۳ دور): کرانچ دوچرخه ۱۵ تا، پلانک پهلو هر طرف ۳۰ ثانیه، بالا آوردن پا ۱۲ تا\n" +
            "• چهارشنبه و جمعه: پیاده‌روی آزاد ۷ تا ۹ هزار قدم + کشش سبک\n\n" +
            "💡 نکته کلیدی: چربی شکم فقط با کسری کالری پایدار (${Fa.kcal(userTargetKcal(snap))} کالری روزانه) و خواب کافی آب می‌شود؛ درازنشست به‌تنهایی چربی موضعی نمی‌سوزاند."
    }

    private fun beginnerLowImpactPlan(snap: UserSnapshot): String {
        val w = userWeight(snap)
        val bmi = snap.profile?.let { HealthCalc.bmi(it.weightKg, it.heightCm) } ?: 0.0
        val walkBurn = (3.5 * w * 0.5).roundToInt()
        return "🌱 برنامه ورزشی مبتدی و کم‌فشار (دوستدار مفاصل و بدون پرش):\n\n" +
            (if (bmi >= 30) "با توجه به شاخص توده بدنی فعلی، این برنامه بدون ضربه به زانو و کمر طراحی شده است.\n\n" else "") +
            "• پیاده‌روی معمولی: روزی ۲۵ تا ۳۰ دقیقه (شروع آرام — حدود ${Fa.num(walkBurn)} کالری)\n" +
            "• ۳ روز در هفته تقویت عضلات ایمن در خانه (۲ ست × ۱۰ تکرار):\n" +
            "  ۱. نشستن و برخاستن کنترل‌شده روی صندلی\n" +
            "  ۲. شنا دیواری (Wall Push-up)\n" +
            "  ۳. پل باسن روی زیرانداز\n" +
            "  ۴. حرکت گربه-گاو (Cat-Cow) برای نرم‌شدن کمر\n" +
            "  ۵. کشش آرام ساق و همسترینگ\n\n" +
            "🎯 هدف هفته اول و دوم: فقط حفظ تداوم (نه فشار زیاد!) و رسیدن تدریجی به ۶۰۰۰ قدم روزانه."
    }

    private fun mobilityStretchingPlan(): String =
        "🧘 برنامه حرکات کششی و اصلاحی روزانه (۱۲ دقیقه — عالی برای پشت‌میزنشین‌ها):\n\n" +
            "• چرخش آرام گردن و شانه به عقب: ۶۰ ثانیه\n" +
            "• کشش سینه در چارچوب در (رفع قوز پشت): ۲ × ۳۰ ثانیه\n" +
            "• حرکت گربه-گاو (نرم‌شدن ستون فقرات): ۱۰ تکرار آرام\n" +
            "• کشش خم‌کننده لگن در حالت زانوزده (عالی برای نشستن طولانی): هر طرف ۳۰ ثانیه\n" +
            "• پلانک کوتاه برای تقویت مرکز بدن: ۲ × ۳۰ ثانیه\n" +
            "• کشش بچه (Child’s Pose) برای آرامش کمر: ۶۰ ثانیه\n\n" +
            "💡 بهترین زمان انجام: صبح بعد بیدار شدن یا عصر بعد از کار پشت سیستم."

    private fun combinedWeeklyPlan(snap: UserSnapshot): String {
        val target = userTargetKcal(snap)
        val pGoal = userProteinGoal(snap)
        val wGoal = snap.waterGoalMl.takeIf { it > 0 } ?: 2500
        val pool = snap.foodPool
        val bf = findBestFoods(pool, listOf("تخم مرغ", "عدسی", "ماست", "جو"), 1).firstOrNull()
        val ln = findBestFoods(pool, listOf("مرغ", "کوبیده", "ماهی", "قیمه", "عدس پلو"), 1).firstOrNull()
        val dn = findBestFoods(pool, listOf("سوپ", "ماهی", "مرغ", "کوکو", "سالاد"), 1).firstOrNull()

        return buildString {
            append("🌟 برنامه جامع ۷ روزه ورزش + تغذیه (کاملاً آفلاین):\n\n")
            append("🎯 اهداف روزانه شما:\n")
            append("• کالری: ${Fa.kcal(target)} کیلوکالری | پروتئین: ${Fa.num(pGoal)} گرم | آب: ${Fa.num(wGoal)} میلی‌لیتر\n\n")
            append("🗓 برنامه هفتگی تمرین:\n")
            append("• شنبه: تمرین مقاومتی/خانگی فول‌بادی (۳۵ دقیقه)\n")
            append("• یکشنبه: پیاده‌روی تند (۳۰ تا ۴۰ دقیقه) + کشش\n")
            append("• دوشنبه: تمرین بالاتنه + شکم (۳۵ دقیقه)\n")
            append("• سه‌شنبه: استراحت فعال (۷۰۰۰ قدم سبک)\n")
            append("• چهارشنبه: تمرین پایین‌تنه + هوازی کوتاه (۴۰ دقیقه)\n")
            append("• پنج‌شنبه: هوازی HIIT کوتاه یا شنا/دوچرخه (۲۵ دقیقه)\n")
            append("• جمعه: استراحت کامل و ریکاوری\n\n")
            append("🍽 نمونه یک روز تغذیه متناسب با کالری هدف:\n")
            append("• صبحانه (~${Fa.kcal(target * 0.25)} کالری): ")
            append(bf?.let { formatScaledFood(it, target * 0.25) } ?: "تخم‌مرغ + نان سنگک + سبزی")
            append("\n• ناهار (~${Fa.kcal(target * 0.35)} کالری): ")
            append(ln?.let { formatScaledFood(it, target * 0.35) } ?: "مرغ/ماهی گریل + برنج کم‌روغن + سالاد")
            append("\n• شام (~${Fa.kcal(target * 0.30)} کالری): ")
            append(dn?.let { formatScaledFood(it, target * 0.30) } ?: "سوپ مرغ/ماهی + سبزیجات بخارپز")
            append("\n• میان‌وعده (~${Fa.kcal(target * 0.10)} کالری): ۱ عدد میوه + چند عدد بادام خام یا ماست کم‌چرب")
        }
    }

    private fun prePostWorkoutNutrition(snap: UserSnapshot): String {
        val pAfter = (userWeight(snap) * 0.4).roundToInt().coerceIn(20, 45)
        return "⏱ الگوی تغذیه قبل و بعد از تمرین:\n\n" +
            "• قبل تمرین (۶۰ تا ۹۰ دقیقه مانده):\n" +
            "  کربوهیدرات قابل هضم + پروتئین سبک (چربی و فیبر کم)\n" +
            "  مثال‌ها: ۱ عدد موز + ماست یونانی | ۲ عدد تخم‌مرغ + ۱ برش نان تست | جو دوسر با شیر\n" +
            "• حین تمرین: فقط آب خنک (برای تمرین بالای ۶۰ دقیقه کمی الکترولیت یا نمک کم + آب‌لیمو)\n" +
            "• بعد تمرین (تا ۲ ساعت بعد):\n" +
            "  حدود ${Fa.num(pAfter)} گرم پروتئین + کربوهیدرات برای پر کردن ذخایر انرژی\n" +
            "  مثال‌ها: سینه مرغ + برنج یا سیب‌زمینی پخته | املت ۳ تخم‌مرغ + نان سنگک | ماهی + سبزیجات و برنج\n" +
            "• نکته آب: به ازای هر ۳۰ دقیقه عرق‌ریزی، حدود ۲۵۰ تا ۳۵۰ میلی‌لیتر آب اضافه بنوشید."
    }

    private fun highProteinTemplate(snap: UserSnapshot): String {
        val target = userTargetKcal(snap)
        val pGoal = (userWeight(snap) * 1.9).roundToInt()
        val bf = findBestFoods(snap.foodPool, listOf("تخم مرغ", "پنیر", "عدسی"), 1).firstOrNull()
        val ln = findBestFoods(snap.foodPool, listOf("سینه مرغ", "مرغ", "ماهی", "جوجه"), 1).firstOrNull()
        val sn = findBestFoods(snap.foodPool, listOf("ماست", "یونانی", "بادام"), 1).firstOrNull()
        return buildString {
            append("💪 الگوی غذایی پرپروتئین (هدف روزانه: ${Fa.kcal(target)} کالری • ~${Fa.num(pGoal)} گرم پروتئین):\n\n")
            append("• صبحانه: ").append(bf?.let { formatScaledFood(it, target * 0.25) } ?: "۳ عدد سفیده + ۱ تخم‌مرغ کامل + نان سنگک").append("\n")
            append("• ناهار: ").append(ln?.let { formatScaledFood(it, target * 0.35) } ?: "۱۸۰ گرم سینه مرغ گریل + ۱۵۰ گرم برنج پخته + سالاد").append("\n")
            append("• میان‌وعده: ").append(sn?.let { formatScaledFood(it, target * 0.15) } ?: "۱ کاسه ماست یونانی کم‌چرب + ۱۰ عدد بادام").append("\n")
            append("• شام: ماهی یا خوراک مرغ و قارچ + سبزیجات بخارپز (~${Fa.kcal(target * 0.25)} کالری)\n\n")
            append("💡 تقسیم پروتئین در ۴ وعده (هر وعده حدود ${Fa.num((pGoal / 4.0).roundToInt())} گرم) بهترین جذب و سیری را می‌دهد.")
        }
    }

    private fun budgetIranianTemplate(snap: UserSnapshot): String {
        val target = userTargetKcal(snap)
        return "💰 الگوی غذایی اقتصادی، ساده و ایرانی (${Fa.kcal(target)} کیلوکالری):\n\n" +
            "• صبحانه (~${Fa.kcal(target * 0.25)} کالری): عدسی خانگی با نان سنگک یا ۲ عدد تخم‌مرغ آب‌پز با گوجه و نان\n" +
            "• ناهار (~${Fa.kcal(target * 0.35)} کالری): خوراک لوبیا چیتی / عدس‌پلو / تخم‌مرغ و سیب‌زمینی آب‌پز + ماست و خیار\n" +
            "• میان‌وعده (~${Fa.kcal(target * 0.10)} کالری): سیب یا پرتقال فصلی + تخمه خام کم‌نمک یا نخودچی کشمش\n" +
            "• شام (~${Fa.kcal(target * 0.30)} کالری): سوپ جو خانگی / املت گوجه / کوکو سیب‌زمینی کم‌روغن + سبزی خوردن\n\n" +
            "💡 حبوبات (عدس، لوبیا، نخود) و تخم‌مرغ ارزان‌ترین منابع پروتئین و فیبر با بیشترین سیری هستند."
    }

    private fun lowCarbTemplate(snap: UserSnapshot): String {
        val target = userTargetKcal(snap)
        return "🥑 الگوی غذایی کم‌کربوهیدرات / لوکارب (${Fa.kcal(target)} کیلوکالری):\n\n" +
            "• صبحانه: نیمرو یا املت اسفناج و قارچ با روغن زیتون + خیار و گردو (بدون نان یا فقط یک برش نازک سنگک)\n" +
            "• ناهار: جوجه کباب یا ماهی گریل + سالاد فصل فراوان + ماست کم‌چرب (جایگزین برنج: کاهو و سبزیجات بخارپز)\n" +
            "• میان‌وعده: مشتی بادام/گردو خام یا پنیر و خیار\n" +
            "• شام: خوراک مرغ و سبزیجات (کدو، بادمجان، فلفل دلمه) یا تن ماهی بدون روغن با سالاد شیرازی\n\n" +
            "⚠️ اگر دیابت یا دارو مصرف می‌کنید، کاهش شدید کربوهیدرات را با مشورت پزشک انجام دهید."
    }

    private fun vegetarianTemplate(snap: UserSnapshot): String {
        val target = userTargetKcal(snap)
        return "🌿 الگوی غذایی گیاه‌خواری متعادل (${Fa.kcal(target)} کیلوکالری):\n\n" +
            "• صبحانه: جو دوسر پخته با شیر/شیر سویا، موز و گردو یا عدسی با نان سبوس‌دار\n" +
            "• ناهار: عدس‌پلو یا خوراک لوبیا/نخود + سالاد شیرازی با آب‌لیمو (برای جذب بهتر آهن)\n" +
            "• میان‌وعده: ماست یونانی/بادام خام یا حمص با هویج و خیار\n" +
            "• شام: کوکو سبزی کم‌روغن یا سوپ عدس و سبزیجات + پنیر یا تخم‌مرغ (در صورت مصرف لبنیات/تخم‌مرغ)\n\n" +
            "💡 ترکیب غلات + حبوبات (مثل عدس‌پلو) پروتئین کامل گیاهی می‌سازد."
    }

    private fun mediterraneanPlateTemplate(snap: UserSnapshot): String {
        val target = userTargetKcal(snap)
        return "🫒 الگوی بشقاب سالم و مدیترانه‌ای (${Fa.kcal(target)} کیلوکالری):\n\n" +
            "در هر وعده اصلی بشقاب خود را این‌طور تقسیم کنید:\n" +
            "• ۵۰٪ بشقاب: سبزیجات رنگارنگ و سالاد (با ۱ قاشق غذاخوری روغن زیتون خام + لیموترش)\n" +
            "• ۲۵٪ بشقاب: پروتئین باکیفیت (ماهی، مرغ، تخم‌مرغ، حبوبات یا لبنیات کم‌چرب)\n" +
            "• ۲۵٪ بشقاب: کربوهیدرات پیچیده (نان سنگک، برنج قهوه‌ای، جو یا سیب‌زمینی پخته)\n\n" +
            "• ۲ تا ۳ بار در هفته ماهی • مصرف روزانه سبزی و میوه تازه • حذف نوشابه و فست‌فود"
    }

    private fun fastingScheduleTemplate(snap: UserSnapshot): String {
        val target = userTargetKcal(snap)
        val pGoal = userProteinGoal(snap)
        return "⏱ الگوی وعده‌های فستینگ ۱۶:۸ (${Fa.kcal(target)} کیلوکالری • ${Fa.num(pGoal)}g پروتئین):\n\n" +
            "• ساعت ۸ تا ۱۲ صبح (ناشتا): آب، چای سبز یا قهوه تلخ بدون قند و شیر\n" +
            "• ساعت ۱۲:۳۰ (وعده اول — ${Fa.kcal(target * 0.42)} کالری): شروع با پروتئین بالا + سالاد (مثلاً مرغ/ماهی + برنج کم + سبزیجات)\n" +
            "• ساعت ۱۶:۰۰ (میان‌وعده — ${Fa.kcal(target * 0.18)} کالری): ماست یونانی + میوه یا مشتی آجیل خام\n" +
            "• ساعت ۱۹:۳۰ (وعده پایانی — ${Fa.kcal(target * 0.40)} کالری): شام سیرکننده و متعادل (تخم‌مرغ، ماهی یا خوراک حبوبات + سالاد)\n" +
            "• ساعت ۲۰:۰۰ تا ۱۲ فردا: فقط آب و دمنوش بدون قند."
    }
}
