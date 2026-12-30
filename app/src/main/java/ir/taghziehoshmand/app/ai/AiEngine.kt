package ir.taghziehoshmand.app.ai

import kotlinx.serialization.Serializable
import ir.taghziehoshmand.app.data.model.Reminder
import ir.taghziehoshmand.app.data.model.WaterLog
import ir.taghziehoshmand.app.data.model.WeightLog
import ir.taghziehoshmand.app.data.model.ExerciseLog
import android.content.Context
import ir.taghziehoshmand.app.core.DayUtil
import ir.taghziehoshmand.app.core.Fa
import ir.taghziehoshmand.app.core.WeightModel
import ir.taghziehoshmand.app.data.db.ChatDao
import ir.taghziehoshmand.app.data.db.ExerciseDao
import ir.taghziehoshmand.app.data.db.FoodDao
import ir.taghziehoshmand.app.data.db.MealDao
import ir.taghziehoshmand.app.data.db.WeightDao
import ir.taghziehoshmand.app.data.model.ChatMsg
import ir.taghziehoshmand.app.data.model.Food
import ir.taghziehoshmand.app.data.model.FoodSource
import ir.taghziehoshmand.app.data.model.MealEntry
import ir.taghziehoshmand.app.data.model.MealType
import ir.taghziehoshmand.app.data.prefs.UserPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import java.time.LocalTime
import kotlin.math.abs

private const val ENGINE_TAG = "AiEngine"

/** یک قلم غذای درخواستی مربی در JSON */
@Serializable
data class CoachActionItem(
    val name: String,
    val qty: Double = 1.0,
    val unit: String = ""
)

/** اکشن اجرایی مربی (ثبت غذا/آب/وزن/ورزش، یادآور، حافظه) — نسخهٔ ۱.۱۳.۰ */
@Serializable
data class CoachAction(
    val type: String = "",
    val meal: String? = null,
    val items: List<CoachActionItem> = emptyList(),
    val ml: Int? = null,
    val kg: Double? = null,
    val name: String? = null,
    val minutes: Int? = null,
    val title: String? = null,
    val time: String? = null,
    val fact: String? = null
)

/** نتیجهٔ یک نوبت گفتگو با مربی: متن نمایشی + اکشن‌های در انتظار اجرا */
data class CoachTurn(
    val reply: String,
    val intent: String = "",
    val actions: List<CoachAction> = emptyList(),
    val needsConfirmation: Boolean = false
)

/**
 * موتور هوش مصنوعی تغذیه — نسخهٔ ۱.۱۳.۸: کاملاً آفلاین.
 * همهٔ پاسخ‌ها (چت مربی، تحلیل هفته، استخراج غذا از صوت/متن) روی دستگاه و از پایگاه دانش
 * و پایگاه دادهٔ غذایی داخلی ساخته می‌شوند؛ هیچ داده‌ای از برنامه به هیچ سروری ارسال نمی‌شود.
 */
class AiEngine(
    private val context: Context,
    private val prefs: UserPrefs,
    private val chatDao: ChatDao,
    private val mealDao: MealDao,
    private val weightDao: WeightDao,
    private val exerciseDao: ExerciseDao,
    private val foodDao: FoodDao,
    private val waterDao: ir.taghziehoshmand.app.data.db.WaterDao,
    private val stepDao: ir.taghziehoshmand.app.data.db.StepDao,
    private val reminderDao: ir.taghziehoshmand.app.data.db.ReminderDao,
    private val reminders: ir.taghziehoshmand.app.service.ReminderScheduler,
    private val scope: CoroutineScope
) {

    init {
        // بارگذاری یک‌بارهٔ واژگان هوشمند کالو از assets: ۸۰ نیت، دیکشنری استخراج غذا، ۶۰ جایگزین هوشمند، ۵۰ ترکیب وعده و ماتریس هوش هیجانی (نسخهٔ ۱.۱۳.۱۱)
        KaloAssets.init(context)
    }

    /** خلاصه وضعیت امروز برای پاسخ‌دهی */
    suspend fun snapshot(dayId: Long): UserSnapshot {
        val profile = prefs.profileFlow.first()
        val settings = prefs.settingsFlow.first()
        val todayMeals = mealDao.byDay(dayId).first()
        val kcal = todayMeals.sumOf { it.kcal }
        val protein = todayMeals.sumOf { it.protein }
        val carb = todayMeals.sumOf { it.carb }
        val fat = todayMeals.sumOf { it.fat }
        val waterMl = waterDao.totalMl(dayId).first()
        val waterGoal = profile?.waterGoalMl ?: 2500
        val burned = exerciseDao.kcalSum(dayId).first()
        val steps = stepDao.forDay(dayId).first() ?: 0
        val target = profile?.targets()?.targetKcal ?: 2000.0
        val trend = weightTrendText()
        val pool = runCatching { foodDao.pool() }.getOrDefault(emptyList())
        val adaptive = runCatching { adaptiveInsightText() }.getOrNull()
        return UserSnapshot(
            profile = profile,
            kcalToday = kcal, proteinToday = protein, carbToday = carb, fatToday = fat,
            targetKcal = target,
            waterMl = waterMl, waterGoalMl = waterGoal,
            exerciseKcal = burned, steps = steps,
            weightTrend = trend,
            remainingKcal = target - kcal,
            todayMeals = todayMeals,
            foodPool = pool,
            adaptiveInsight = adaptive,
            ramadanMode = settings.ramadanMode
        )
    }

    private suspend fun weightTrendText(): String? {
        val all = weightDao.since(java.time.LocalDate.now().minusDays(60).toEpochDay()).first()
        if (all.size < 2) return all.lastOrNull()?.let { "${Fa.weight(it.weightKg)} کیلوگرم" }
        val first = all.first().weightKg
        val last = all.last().weightKg
        val diff = last - first
        val dir = if (abs(diff) < 0.15) "ثابت" else if (diff < 0) "کاهش ${Fa.weight(abs(diff))} کیلو" else "افزایش ${Fa.weight(diff)} کیلو"
        return "${Fa.weight(last)} کیلوگرم، $dir در ${all.size} سنجش اخیر"
    }

    /** خلاصه «موتور تطبیقی» برای کانتکست AI */
    suspend fun adaptiveInsightText(): String? {
        val profile = prefs.profileFlow.first() ?: return null
        val today = DayUtil.today()
        val from = today - 41
        val weights = weightDao.since(from).first().map { WeightModel.Sample(it.dayId, it.weightKg) }
        val trend = WeightModel.regression(weights) ?: return null
        val parts = mutableListOf("موتور تطبیقی وزن: " + WeightModel.trendText(trend))
        val totals = mealDao.dayTotals(from, today).first()
        if (totals.isNotEmpty()) {
            val span = (today - weights.minOf { it.dayId }).toInt().coerceAtLeast(10)
            val formulaTdee = profile.targets().tdee
            val adaptive = WeightModel.adaptiveTdee(totals.map { it.kcal }.average(), trend, formulaTdee, span)
            adaptive?.let {
                parts.add("TDEE فرمولی: ${Fa.kcal(it.formulaTdee)} | TDEE واقعی مشاهده‌شده ≈ ${Fa.kcal(it.observed)} | مقدار تطبیقی: ${Fa.kcal(it.tdee)} کیلوکالری (اعتماد ${Fa.num((it.confidence * 100).toInt())}٪)")
            }
        }
        WeightModel.forecast(weights)?.let { fc ->
            parts.add("پیش‌بینی وزن ۳۰ روز آینده: حدود ${Fa.weight(fc.predictedKg(30))} ± ${Fa.weight(fc.bandKg(30))} کیلوگرم")
            if (profile.goalWeightKg > 0) {
                fc.daysToGoal(profile.goalWeightKg, profile.goal == ir.taghziehoshmand.app.core.Goal.LOSE)?.let { d ->
                    parts.add("با ادامه این روند، حدود ${Fa.num(d)} روز دیگر به وزن هدف (${Fa.weight(profile.goalWeightKg)} کیلوگرم) می‌رسید")
                }
            }
        }
        return parts.joinToString("\n")
    }

    /** پاسخ‌های آفلاینِ قطعی برای سوال‌های آمادهٔ وضعیت روز و محاسبات فوری */
    suspend fun offlineQuickAnswer(text: String): String? {
        val t = text.trim()
        if (t.contains("جایگزین") || t.contains("بهجای") || t.contains("به جای")) return null
        val snap = snapshot(DayUtil.today())
        val footer = "\n\n✅ این پاسخ کاملاً آفلاین و از دادهٔ خودتان ساخته شد؛ هیچ داده‌ای ارسال نشد."

        // گزارش غذاهای ثبت‌شده امروز / محاسبات فوری دیتابیس و الگوهای برنامه ورزشی و تغذیه‌ای بدون نیاز به اینترنت
        OfflineQuerySolver.todayMealsBreakdown(t, snap)?.let { return it + footer }
        OfflinePlanTemplates.match(t, snap)?.let { return it + footer }
        OfflineQuerySolver.compareFoods(t, snap.foodPool, snap.profile?.goal)?.let { return it + footer }
        OfflineQuerySolver.exerciseBurnCalculator(t, snap)?.let { return it + footer }
        OfflineQuerySolver.rankFoodsQuery(t, snap.foodPool)?.let { return it + footer }

        val isCalorie = t.contains("کالری") && (t.contains("امروز") || t.contains("مصرف") || t.contains("استفاده") || t.contains("خوردم"))
        val isMacro = t.contains("ماکرو") || (t.contains("پروتئین") && (t.contains("امروز") || t.contains("لازم دارم")))
        val isWater = (t.contains("آب") && (t.contains("امروز") || t.contains("مصرف"))) || t.contains("وضعیت آب")
        val isWeight = t.contains("تحلیل وزن") || (t.contains("وزن") && (t.contains("پیشرفت") || t.contains("روند") || t.contains("چطور")))
        val isMove = (t.contains("قدم") || t.contains("ورزش") || t.contains("گام")) && (t.contains("امروز") || t.contains("وضعیت"))
        if (!isCalorie && !isMacro && !isWater && !isWeight && !isMove) return null
        return when {
            isCalorie -> buildString {
                append("🔥 وضعیت کالری امروز:\n\n")
                append("• مصرف‌شده: ${Fa.kcal(snap.kcalToday)} کیلوکالری\n")
                append("• هدف روزانه: ${Fa.kcal(snap.targetKcal)} کیلوکالری\n")
                val rem = snap.remainingKcal
                if (rem >= 0) {
                    append("• باقی‌مانده: ${Fa.kcal(rem)} کیلوکالری — هنوز جا دارید\n")
                    val pct = if (snap.targetKcal > 0) ((snap.kcalToday / snap.targetKcal) * 100).toInt() else 0
                    append("• ${Fa.num(pct)}٪ از هدف امروز را مصرف کرده‌اید")
                } else {
                    append("• ${Fa.kcal(-rem)} کیلوکالری بیش از هدف مصرف شده\n")
                    append("• اگر گرسنه‌اید، گزینه‌های سبک در چیپ «🍎 میان‌وعده چی بخورم؟» را ببینید")
                }
                if (snap.exerciseKcal > 0) append("\n• با ورزش ${Fa.kcal(snap.exerciseKcal)} کیلوکالری سوزانده‌اید — پس بودجهٔ بیشتری دارید")
                append(footer)
            }
            isMacro -> buildString {
                append("🥩 ماکروی امروز:\n\n")
                append("• پروتئین: ${Fa.num(snap.proteinToday.toInt())} گرم\n")
                append("• کربوهیدرات: ${Fa.num(snap.carbToday.toInt())} گرم\n")
                append("• چربی: ${Fa.num(snap.fatToday.toInt())} گرم\n")
                snap.profile?.let { p ->
                    val tg = p.targets()
                    append("\nهدف پیشنهادی: پروتئین ${Fa.num(tg.proteinG.toInt())} گرم، کربوهیدرات ${Fa.num(tg.carbG.toInt())} گرم، چربی ${Fa.num(tg.fatG.toInt())} گرم\n")
                    val dp = (tg.proteinG - snap.proteinToday).toInt()
                    if (dp > 0) append("\nبرای رسیدن به هدف پروتئین، ${Fa.num(dp)} گرم دیگر بخورید: تخم‌مرغ، ماست یونانی، مرغ، ماهی یا عدسی")
                    else append("\nپروتئین امروز را به هدف رسیده‌اید 👏")
                }
                append(footer)
            }
            isWater -> buildString {
                append("💧 وضعیت آب امروز:\n\n")
                append("• مصرف‌شده: ${Fa.num(snap.waterMl)} میلی‌لیتر از هدف ${Fa.num(snap.waterGoalMl)} میلی‌لیتر\n")
                val pct = if (snap.waterGoalMl > 0) ((snap.waterMl * 100) / snap.waterGoalMl).toInt() else 0
                append("• ${Fa.num(pct)}٪ هدف آب امروز\n")
                val left = snap.waterGoalMl - snap.waterMl
                if (left > 0) append("• حدود ${Fa.num(left)} میلی‌لیتر دیگر (یعنی ${Fa.num((left + 249) / 250)} لیوان) تا هدف")
                else append("• هدف آب امروز را کامل کرده‌اید 👏")
                append(footer)
            }
            isWeight -> buildString {
                append("⚖️ تحلیل وزن (آفلاین):\n\n")
                append(snap.weightTrend?.let { "• روند اخیر: $it\n" } ?: "• هنوز وزنی ثبت نکرده‌اید؛ از تب «آمار» وزن امروز را اضافه کنید\n")
                adaptiveInsightText()?.let { ins -> append("\n• ").append(ins.replace("\n", "\n• ")) }
                append(footer)
            }
            else -> buildString {
                append("👟 قدم و ورزش امروز:\n\n")
                append("• قدم: ${Fa.num(snap.steps)} گام\n")
                append("• کالری سوزانده‌شده با ورزش: ${Fa.kcal(snap.exerciseKcal)} کیلوکالری\n")
                if (snap.steps < 5000) append("\nیک پیاده‌روی ۱۵ دقیقه‌ای سبک حدود ${Fa.num(1500)} گام اضافه می‌کند — بعد از وعدهٔ اصلی بهترین زمانش است")
                else append("\nفعالیت خوبی داشتید 👏")
                append(footer)
            }
        }
    }

    /** نتیجهٔ استخراج غذا از صوت/متن — کاملاً آفلاین (نسخهٔ ۱.۱۳.۸) */
    data class VoiceParseResult(val items: List<ParsedFood>, val fromCloud: Boolean = false)

    /**
     * استخراج هوشمند غذاها از جمله گفتاری/متنی — کاملاً آفلاین:
     * با VoiceParser روی پایگاه غذایی داخلی دستگاه اجرا می‌شود و هیچ داده‌ای ارسال نمی‌شود.
     */
    suspend fun parseVoiceFoods(text: String): VoiceParseResult {
        val localItems = VoiceParser.parse(text, foodDao.pool())
        return VoiceParseResult(localItems, fromCloud = false)
    }


    private fun normFa(s: String): String = s
        .replace('\u200c', ' ')
        .replace("ـ", "")
        .replace('ي', 'ی').replace('ك', 'ک').replace('ة', 'ه')
        .replace('أ', 'ا').replace('إ', 'ا').replace('ؤ', 'و').replace('ئ', 'ی')
        .replace(Regex("\\s+"), " ").trim()

    private suspend fun offlineFoodSearch(query: String): List<Food> {
        val q = normFa(query)
        if (q.isBlank()) return emptyList()
        val pool = foodDao.pool()
        val exact = pool.filter { normFa(it.name).contains(q, ignoreCase = true) }
        if (exact.isNotEmpty()) return exact.sortedBy { normFa(it.name).length }
        val qTokens = q.split(' ').filter { it.length >= 2 }
        if (qTokens.isEmpty()) return emptyList()
        return pool.mapNotNull { food ->
            val fn = normFa(food.name)
            val hits = qTokens.count { fn.contains(it, ignoreCase = true) }
            if (hits > 0) food to hits else null
        }.sortedByDescending { it.second }.map { it.first }
    }

    /** ارسال پیام کاربر و دریافت پاسخ از موتور هوش مصنوعی کاملاً آفلاین (نسخهٔ ۱.۱۳.۸) */
    suspend fun sendUserMessage(
        text: String,
        dayId: Long,
        onStreamText: (String) -> Unit = {}
    ): CoachTurn {
        chatDao.insert(ChatMsg(role = 0, text = text))
        // فیلتر ایمنی: علائم اختلال خوردن → بدون توصیهٔ رژیمی و بدون فراخوانی مدل
        val guard = SafetyGuard.check(text)
        if (guard is SafetyGuard.Result.Block) {
            chatDao.insert(ChatMsg(role = 1, text = guard.message))
            return CoachTurn(reply = guard.message)
        }
        val snap = snapshot(dayId)

        // هوشمندی کالو (نسخهٔ ۱.۱۳.۱۱): هوش هیجانی، جایگزین‌های هوشمند و پیشنهاد وعدهٔ واقعی —
        // هر لایه اگر تطبیق نکند null می‌دهد و رفتار قبلی برنامه کامل ادامه می‌یابد
        KaloSmart.rememberTopic(text)
        KaloSmart.emotionReply(text, snap.profile?.name, snap.kcalToday, snap.remainingKcal)?.let {
            chatDao.insert(ChatMsg(role = 1, text = it))
            return CoachTurn(reply = it)
        }
        KaloSmart.swapReply(text)?.let {
            chatDao.insert(ChatMsg(role = 1, text = it))
            return CoachTurn(reply = it)
        }
        KaloSmart.mealComboReply(text, snap.remainingKcal)?.let {
            chatDao.insert(ChatMsg(role = 1, text = it))
            return CoachTurn(reply = it)
        }
        offlineQuickAnswer(text)?.let {
            chatDao.insert(ChatMsg(role = 1, text = it))
            return CoachTurn(reply = it)
        }
        // نیتی‌های چت‌بات کالو (۸۰ نیت محاوره‌ای) — قبل از پیشنهاد میان‌وعده تا نیتی‌های اختصاصی
        // مثل ولع شب، استپ وزنی و هوس شیرینی برنده شوند؛ گرسنگی عمومی و حذف وعده به لایهٔ
        // پیشنهاد میان‌وعده شخصی‌سازی‌شده سپرده می‌شود (نسخهٔ ۱.۱۳.۹)
        KaloIntents.reply(text, skipIds = setOf("hungry_between_meals", "skipped_meal"))?.let {
            chatDao.insert(ChatMsg(role = 1, text = it))
            return CoachTurn(reply = it)
        }
        // پاسخ دنباله‌دار موضوع قبلی (برنج، آب، ورزش، شام، …) — بعد از نیت‌های مستقیم (نسخهٔ ۱.۱۳.۱۱)
        KaloSmart.contextReply(text)?.let {
            chatDao.insert(ChatMsg(role = 1, text = it))
            return CoachTurn(reply = it)
        }
        snackReply(text, snap)?.let {
            chatDao.insert(ChatMsg(role = 1, text = it))
            return CoachTurn(reply = it)
        }

        // نسخهٔ ۱.۱۳.۸ — پاسخ فقط و فقط آفلاین: جایگزین دیتابیس → پایگاه دانش تخصصی داخلی
        val turn = CoachTurn(offlineReply(text, snap))
        // هشدار مشورت پزشک برای شرایط پزشکی حساس (نسخهٔ ۱.۱۳.۰)
        val finalReply = if (guard is SafetyGuard.Result.AddNote) turn.reply + "\n\n" + guard.note else turn.reply
        chatDao.insert(ChatMsg(role = 1, text = finalReply))
        return turn.copy(reply = finalReply)
    }

    /** تحلیل هفته — کاملاً آفلاین با تحلیل‌گر قاعده‌محور داخلی (نسخهٔ ۱.۱۳.۸) */
    suspend fun weeklyAnalysisMessage(
        dayId: Long,
        onStreamText: (String) -> Unit = {}
    ): String {
        chatDao.insert(ChatMsg(role = 0, text = "[تحلیل هفته] 📊"))
        val from = dayId - 6
        val settings = prefs.settingsFlow.first()
        val profile = prefs.profileFlow.first()
        val targetKcal = profile?.targets()?.targetKcal ?: 2000.0
        val waterGoal = profile?.waterGoalMl ?: 2500
        val report = WeekAnalyzer.analyze(
            meals = mealDao.between(from, dayId),
            dayTotals = mealDao.dayTotals(from, dayId).first(),
            waters = waterDao.between(from, dayId),
            exercises = exerciseDao.between(from, dayId),
            weights = weightDao.between(from, dayId),
            steps = stepDao.between(from, dayId),
            targetKcal = targetKcal,
            waterGoalMl = waterGoal,
            from = from,
            to = dayId
        )
        // نسخهٔ ۱.۱۳.۸ — تحلیل هفته کاملاً آفلاین با تحلیل‌گر قاعده‌محور داخلی انجام می‌شود
        val reply = report.fallback

        chatDao.insert(ChatMsg(role = 1, text = reply))
        return reply
    }

    suspend fun executeCoachActions(actions: List<CoachAction>, dayId: Long): String {
        val profile = prefs.profileFlow.first()
        val out = mutableListOf<String>()
        for (a in actions) {
            when (a.type) {
                "log_meal" -> {
                    val mealIdx = MealType.names.indexOfFirst { a.meal?.contains(it) == true }
                        .takeIf { it >= 0 } ?: MealType.SNACK
                    var saved = 0
                    val missing = mutableListOf<String>()
                    for (item in a.items) {
                        val food = offlineFoodSearch(item.name).firstOrNull()
                        if (food == null) {
                            missing.add(item.name)
                            continue
                        }
                        val grams = (if (item.unit.contains("گرم")) item.qty else item.qty * food.servingGrams)
                            .coerceIn(1.0, 3000.0)
                        mealDao.insert(
                            MealEntry(
                                dayId = dayId, mealType = mealIdx, foodId = food.id, name = food.name,
                                grams = grams, kcal = food.kcal100 * grams / 100.0,
                                protein = food.protein100 * grams / 100.0,
                                carb = food.carb100 * grams / 100.0,
                                fat = food.fat100 * grams / 100.0,
                                source = FoodSource.DATABASE
                            )
                        )
                        saved++
                    }
                    val parts = mutableListOf<String>()
                    if (saved > 0) parts.add("$saved قلم غذا ثبت شد")
                    if (missing.isNotEmpty()) parts.add("در دیتابیس نبود: ${missing.joinToString("، ")}")
                    if (parts.isNotEmpty()) out.add("🍽 ${MealType.names[mealIdx]} — ${parts.joinToString(" | ")}")
                }
                "log_water" -> a.ml?.takeIf { it in 1..5000 }?.let {
                    waterDao.insert(WaterLog(dayId = dayId, ml = it))
                    out.add("💧 $it میلی‌لیتر آب ثبت شد")
                }
                "log_weight" -> a.kg?.takeIf { it in 25.0..300.0 }?.let {
                    weightDao.insert(WeightLog(dayId = dayId, weightKg = it))
                    out.add("⚖️ وزن $it کیلوگرم ثبت شد")
                }
                "log_activity" -> {
                    val minutes = a.minutes ?: 0
                    if (minutes in 1..600) {
                        val name = (a.name ?: "ورزش").take(40)
                        val met = activityMet(name)
                        exerciseDao.insert(
                            ExerciseLog(
                                dayId = dayId, name = name, minutes = minutes, met = met,
                                kcal = met * (profile?.weightKg ?: 70.0) * minutes / 60.0
                            )
                        )
                        out.add("🏃 $name — $minutes دقیقه ثبت شد")
                    }
                }
                "set_reminder" -> {
                    val title = (a.title ?: "یادآور").take(60)
                    val (h, m) = parseClock(a.time)
                    val type = when {
                        title.contains("آب") -> 1
                        title.contains("وزن") -> 2
                        title.contains("میان‌وعده") -> 3
                        else -> 0
                    }
                    val reminder = Reminder(type = type, title = title, hour = h, minute = m)
                    // نسخهٔ ۱.۱۳.۶: اگر یادآور فعال دیگری با همان عنوان و ساعت وجود دارد، دوباره ثبت نمی‌شود
                    val exists = runCatching {
                        reminderDao.enabled().any {
                            it.title.trim() == title.trim() && it.hour == h && it.minute == m && it.type == type
                        }
                    }.getOrDefault(false)
                    if (exists) {
                        out.add("⏰ یادآور «$title» از قبل ساعت ${"%02d".format(h)}:${"%02d".format(m)} فعال است")
                    } else {
                        reminderDao.insert(reminder)
                        reminders.schedule(reminder)
                        out.add("⏰ یادآور «$title» ساعت ${"%02d".format(h)}:${"%02d".format(m)} تنظیم شد")
                    }
                }
                "remember_fact" -> a.fact?.takeIf { it.isNotBlank() }?.let {
                    addMemory("- ${it.trim().take(120)}")
                    out.add("🧠 یادگرفتم: ${it.trim()}")
                }
            }
        }
        return if (out.isEmpty()) "ثبت شد ✅" else "ثبت شد ✅\n${out.joinToString("\n")}"
    }

    /** MET تقریبی فعالیت‌های رایج برای محاسبهٔ کالری ورزش */
    private fun activityMet(name: String): Double {
        val n = name.lowercase()
        return when {
            n.contains("پیاده") -> 3.5
            n.contains("دوید") || n.contains("جگ") || n.contains("مارا") -> 8.0
            n.contains("دوچرخه") -> 6.0
            n.contains("شنا") -> 7.0
            n.contains("طناب") -> 10.0
            n.contains("ایروبیک") || n.contains("هوازی") || n.contains("زربیک") -> 6.0
            n.contains("فوتبال") || n.contains("بسکتبال") || n.contains("والیبال") || n.contains("هندبال") -> 6.5
            n.contains("وزنه") || n.contains("بدنساز") || n.contains("کشتی") -> 5.0
            n.contains("یوگا") || n.contains("پیلاتس") || n.contains("کشش") || n.contains("مدیتیشن") -> 3.0
            n.contains("کوه") || n.contains("طبیعت‌گردی") || n.contains("پیمودن") -> 6.0
            else -> 4.5
        }
    }

    /** تبدیل «16:00» یا «۴:۳۰» (با ارقام فارسی) به ساعت و دقیقه */
    private fun parseClock(time: String?): Pair<Int, Int> {
        val t = (time ?: "").trim()
        var latin = ""
        for (c in t) {
            when (c) {
                '۰' -> latin += '0'; '۱' -> latin += '1'; '۲' -> latin += '2'; '۳' -> latin += '3'
                '۴' -> latin += '4'; '۵' -> latin += '5'; '۶' -> latin += '6'; '۷' -> latin += '7'
                '۸' -> latin += '8'; '۹' -> latin += '9'
                else -> latin += c
            }
        }
        val m = Regex("(\\d{1,2})[:.](\\d{1,2})|(\\d{1,2})").find(latin)
        return when {
            m == null -> 8 to 0
            m.groupValues[1].isNotEmpty() -> {
                (m.groupValues[1].toIntOrNull()?.coerceIn(0, 23) ?: 8) to
                    (m.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0)
            }
            else -> (m.groupValues[3].toIntOrNull()?.coerceIn(0, 23) ?: 8) to 0
        }
    }

    /** افزودن یک خط به حافظهٔ بلندمدت کاربر (بدون فراخوانی مدل) */
    private suspend fun addMemory(line: String) {
        val settings = prefs.settingsFlow.first()
        val oldLines = settings.aiMemory.lines().filter { it.isNotBlank() }
        val merged = (oldLines + line)
            .distinctBy { it.trim().lowercase() }
            .takeLast(12)
            .joinToString("\n")
        prefs.saveSettings(settings.copy(aiMemory = merged.take(1200)))
    }

    private suspend fun offlineReply(text: String, snap: UserSnapshot): String {
        alternativeFromDb(text)?.let { return it }
        // لایهٔ کامل نیتی‌ها (شامل گرسنگی بین وعده‌ها و حذف وعده) بعد از جایگزین دیتابیس و
        // قبل از پایگاه دانش تخصصی (نسخهٔ ۱.۱۳.۹)
        KaloIntents.reply(text)?.let { return it }
        val expert = OfflineExpert(::offlineFoodSearch)
        return expert.reply(text, snap)
    }

    /**
     * پیشنهاد جایگزین مستقیم از پایگاه داده — با مرز کلمه تا واژه‌هایی مثل «خوراک»
     * به‌خاطر کلمه «را» خراب نشوند.
     */
    private suspend fun alternativeFromDb(text: String): String? {
        val t = normFa(text)
        if (!t.contains("جایگزین") && !t.contains("بهجای") && !t.contains("به جای")) return null
        var q = t
        listOf(
            "جایگزین", "بهجای", "به جای", "چی", "بخورم", "برای", "من",
            "را", "رو", "خوبه", "بهتره", "کند", "دیگه", "دیگر", "چیه", "سالم", "کم", "کالری"
        ).forEach { stopWord ->
            q = q.replace(Regex("(?<=^|\\s|[؟?!.،,])${Regex.escape(stopWord)}(?=$|\\s|[؟?!.،,])"), " ")
        }
        q = q.replace(Regex("[؟?!.،,]+"), " ").replace(Regex("\\s+"), " ").trim()
        if (q.isBlank() || q.length < 2) return null
        val food = offlineFoodSearch(q).firstOrNull() ?: return null
        val alts = lowerCalorieAlternatives(food)
        if (alts.isEmpty()) return null
        return buildString {
            append("🍃 جایگزین‌های سبک‌تر برای «").append(food.name).append("» (").append(Fa.kcal(food.kcal100)).append(" کیلوکالری در ۱۰۰ گرم):\n\n")
            alts.forEach { a ->
                append("• ").append(a.name).append(" — ").append(Fa.kcal(a.kcal100)).append(" کیلوکالری در ۱۰۰ گرم (")
                append(Fa.kcal(food.kcal100 - a.kcal100)).append(" کیلوکالری کمتر)\n")
            }
            append("\nمقایسه‌ها بر پایهٔ ۱۰۰ گرم است؛ مقدار واقعی وعده‌تان را در «ثبت وعده» تنظیم کنید.")
        }
    }

    private suspend fun snackReply(text: String, snap: UserSnapshot): String? {
        val t = text.trim()
        val trigger = t.contains("میان‌وعده") || t.contains("میان وعده") || t.contains("میانوعده") ||
            t.contains("حس میل") || t.contains("گرسنه") || t.contains("گشنه") || t.contains("اسنک") ||
            t.contains("چی بخورم") || t.contains("چي بخورم") || t.contains("چی بخورام")
        if (!trigger) return null
        val specialized = t.contains("جایگزین") || t.contains("بهجای") || t.contains("به جای") ||
            t.contains("دیابت") || t.contains("فشار") || t.contains("کبد") || t.contains("کلسترول") ||
            t.contains("نقرس") || t.contains("کلیه") || t.contains("باردار") || t.contains("شیرده")
        if (specialized) return null
        val settings = prefs.settingsFlow.first()
        return SnackSuggester.reply(snap.remainingKcal, foodDao.pool(), settings.ramadanMode)
    }

    fun mealTypeByClock(ramadan: Boolean = false, suhoorMinute: Int = 270, iftarMinute: Int = 1095): Int {
        val h = LocalTime.now().hour
        if (ramadan) {
            val suhoorH = suhoorMinute / 60
            val iftarH = iftarMinute / 60
            return when {
                h <= suhoorH + 1 -> MealType.BREAKFAST
                h >= iftarH -> MealType.DINNER
                else -> MealType.SNACK
            }
        }
        return when {
            h < 10 -> MealType.BREAKFAST
            h < 16 -> MealType.LUNCH
            h < 22 -> MealType.DINNER
            else -> MealType.SNACK
        }
    }

    /** پیشنهاد جایگزین کم‌کالری‌تر از پایگاه داده */
    suspend fun lowerCalorieAlternatives(food: Food, limit: Int = 5): List<Food> {
        val all = foodDao.pool()
        val maxKcal = food.kcal100 * 0.75
        return all.filter {
            it.id != food.id && it.kcal100 < maxKcal && it.kcal100 > 20 &&
                (it.category == food.category || similarCategory(it.category, food.category))
        }.sortedBy { abs(it.kcal100 - food.kcal100 * 0.55) }.take(limit)
    }

    private fun similarCategory(a: String, b: String): Boolean = when (setOf(a, b)) {
        setOf("غذاهای ایرانی", "سوپ و خورش"), setOf("غذاهای ایرانی", "غلات و نشاسته"),
        setOf("گوشت و پروتئین", "غذاهای دریایی"), setOf("فست‌فود", "غذاهای بین‌المللی"),
        setOf("میوه‌ها", "شیرینی و تنقلات"), setOf("لبنیات", "نوشیدنی‌ها") -> true
        else -> a == b
    }

    companion object {
        /**
         * پارس خطوط «غذا N:» از پاسخ مدل — مقاوم در برابر پیشوندهای مارک‌داون مثل - یا * یا **
         */
        fun parseFoodItems(reply: String): List<ParsedFood> {
            val items = mutableListOf<ParsedFood>()
            for (raw in reply.lines()) {
                val cleaned = raw.trim()
                    .replace(Regex("^[\\-*•\\d.()\\s*]+(?=غذا)"), "")
                    .replace("**", "")
                    .trim()
                val line = Fa.latin(cleaned)
                if (!line.startsWith("غذا")) continue
                val body = line.substringAfter(":", "").trim()
                if (body.isBlank()) continue
                val grams = Regex("(\\d+(?:\\.\\d+)?)\\s*گرم").find(body)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
                val kcal = Regex("(\\d+(?:\\.\\d+)?)\\s*کالری").find(body)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
                if (kcal <= 0.0) continue
                val protein = Regex("پ\\s*[:：]\\s*(\\d+(?:\\.\\d+)?)").find(body)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
                val carb = Regex("ک\\s*[:：]\\s*(\\d+(?:\\.\\d+)?)").find(body)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
                val fat = Regex("چ\\s*[:：]\\s*(\\d+(?:\\.\\d+)?)").find(body)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
                val name = body
                    .replace(Regex("\\d+(?:\\.\\d+)?\\s*گرم"), "")
                    .replace(Regex("\\d+(?:\\.\\d+)?\\s*کالری"), "")
                    .replace(Regex("[پکچ]\\s*[:：]\\s*\\d+(?:\\.\\d+)?"), "")
                    .replace("—", "").trim()
                    .trimEnd('-', '–', ' ').trim()
                if (name.isBlank()) continue
                items.add(ParsedFood(name = name, grams = if (grams > 0) grams else 100.0, kcal = kcal, protein = protein, carb = carb, fat = fat))
                if (items.size >= 8) break
            }
            return items
        }
    }
}
