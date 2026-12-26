package ir.taghziehoshmand.app.ai

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import kotlinx.serialization.json.Json
import ir.taghziehoshmand.app.data.model.Reminder
import ir.taghziehoshmand.app.data.model.WaterLog
import ir.taghziehoshmand.app.data.model.WeightLog
import ir.taghziehoshmand.app.data.model.ExerciseLog
import android.content.Context
import android.util.Log
import ir.taghziehoshmand.app.BuildConfig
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
import ir.taghziehoshmand.app.data.prefs.AiConfig
import ir.taghziehoshmand.app.data.prefs.Settings
import ir.taghziehoshmand.app.data.prefs.UserPrefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

/** ساختار خام JSON خروجی مدل */
@Serializable
private data class CoachPayload(
    val intent: String = "",
    val reply: String = "",
    val actions: List<CoachAction> = emptyList(),
    @SerialName("needs_confirmation") val needsConfirmation: Boolean = false
)

/**
 * موتور هوش مصنوعی تغذیه (GLM-4.7-Flash متنی + هوش مصنوعی آفلاین):
 * - در حالت آنلاین: از GLM-4.7-Flash (متنی رایگان) برای چت، تحلیل هفته و استخراج گفتار استفاده می‌کند.
 * - در حالت قطع اینترنت، نبود کلید ZAI_API_KEY یا انتخاب «فقط آفلاین»، به موتور آفلاین سوییچ می‌کند.
 */
class AiEngine(
    private val context: Context,
    private val prefs: UserPrefs,
    private val connectivity: ir.taghziehoshmand.app.core.ConnectivityObserver,
    private val chatDao: ChatDao,
    private val mealDao: MealDao,
    private val weightDao: WeightDao,
    private val exerciseDao: ExerciseDao,
    private val foodDao: FoodDao,
    private val waterDao: ir.taghziehoshmand.app.data.db.WaterDao,
    private val stepDao: ir.taghziehoshmand.app.data.db.StepDao,
    private val reminderDao: ir.taghziehoshmand.app.data.db.ReminderDao,
    private val reminders: ir.taghziehoshmand.app.service.ReminderScheduler,
    private val scope: CoroutineScope,
    /** قفل آنلاین: کلید پیش‌فرض GLM فقط با اشتراک فعال/دورهٔ تست — سرور سفارشی کاربر مستقل است (۱.۱۳.۲) */
    private val onlineAiUnlocked: suspend () -> Boolean = { true }
) {

    private fun isGlmBaseUrl(url: String): Boolean {
        val u = url.trim().lowercase()
        return u.isBlank() || u.contains("open.bigmodel.cn") || u.contains("api.z.ai")
    }

    private suspend fun hasCustomEndpoint(settings: Settings): Boolean {
        val customKey = prefs.apiKey().trim()
        return settings.ai.isCustom && customKey.isNotBlank() && !isGlmBaseUrl(settings.ai.baseUrl)
    }

    private suspend fun effectiveGlmKey(): String {
        return prefs.apiKey().trim().ifBlank { BuildConfig.ZAI_API_KEY.trim() }
    }

    /** فراخوانی مستقیم مدل‌های رایگان GLM (پیش‌فرض متن GLM-4.7-Flash / قابل تغییر برای GLM-4.6V-Flash) با فال‌بک خودکار به Z.ai */
    private suspend fun glmTextChat(
        settings: Settings,
        messages: List<AiMsg>,
        maxTokens: Int = 1200,
        temperature: Double = 0.7,
        modelOverride: String? = null,
        onPartial: ((String) -> Unit)? = null
    ): String {
        val key = effectiveGlmKey()
        if (key.isBlank()) {
            val label = modelOverride ?: AiConfig.GLM_MODEL
            throw AiHttp.AiServiceException(
                false,
                "کلید رایگان ZAI_API_KEY برای $label تنظیم نشده است؛ از پنل Secrets در AI Studio یا بخش تنظیمات پیشرفته کلید را وارد کنید."
            )
        }
        val rawBase = settings.ai.baseUrl.trim()
        val primaryBase = if (rawBase.isNotBlank() && isGlmBaseUrl(rawBase)) rawBase else AiConfig.GLM_BASE_URL
        val model = modelOverride ?: if (isGlmBaseUrl(rawBase)) {
            settings.ai.model.trim().ifBlank { AiConfig.GLM_MODEL }
        } else {
            AiConfig.GLM_MODEL
        }
        val altBase = if (primaryBase.contains("open.bigmodel.cn")) AiConfig.GLM_ALT_BASE_URL else AiConfig.GLM_BASE_URL

        suspend fun call(baseUrl: String): String = if (onPartial != null) {
            AiHttp.streamChat(
                baseUrl = baseUrl,
                apiKey = key,
                model = model,
                messages = messages,
                maxTokens = maxTokens,
                temperature = temperature,
                onPartial = onPartial
            )
        } else {
            AiHttp.chat(
                baseUrl = baseUrl,
                apiKey = key,
                model = model,
                messages = messages,
                maxTokens = maxTokens,
                temperature = temperature
            )
        }

        return try {
            call(primaryBase)
        } catch (e: CancellationException) {
            throw e
        } catch (e: AiHttp.AiServiceException) {
            val msg = e.message.orEmpty()
            val canFallback = msg.contains("نامعتبر") || msg.contains("برقرار نشد")
            if (canFallback && altBase != primaryBase) {
                Log.w(ENGINE_TAG, "Primary GLM endpoint failed ($primaryBase), retrying alternate ($altBase)")
                call(altBase)
            } else {
                throw e
            }
        }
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

    /** نتیجهٔ استخراج غذا از صوت/متن (آنلاین یا آفلاین) */
    data class VoiceParseResult(val items: List<ParsedFood>, val fromCloud: Boolean)

    /**
     * استخراج هوشمند غذاها از جمله گفتاری/متنی:
     * در حالت آنلاین با GLM-4.7-Flash (یا سرور سفارشی) پارس می‌شود،
     * و در صورت قطعی اینترنت، نبود کلید یا خطای شبکه بلافاصله روی VoiceParser آفلاین سوئیچ می‌کند.
     */
    suspend fun parseVoiceFoods(text: String): VoiceParseResult {
        val settings = prefs.settingsFlow.first()
        if (settings.aiConsent != "offline" && connectivity.now() && (hasCustomEndpoint(settings) || onlineAiUnlocked())) {
            val cloudItems = try {
                when {
                    hasCustomEndpoint(settings) -> {
                        val reply = AiHttp.chat(
                            baseUrl = settings.ai.baseUrl.trim(),
                            apiKey = prefs.apiKey().trim(),
                            model = settings.ai.model.trim(),
                            messages = listOf(AiMsg("user", Prompts.VOICE_EXTRACT + text)),
                            maxTokens = 650,
                            temperature = 0.2
                        )
                        if (reply.trim() == "هیچ") emptyList() else parseFoodItems(reply)
                    }
                    effectiveGlmKey().isNotBlank() -> {
                        val reply = glmTextChat(
                            settings = settings,
                            messages = listOf(AiMsg("user", Prompts.VOICE_EXTRACT + text)),
                            maxTokens = 700,
                            temperature = 0.2
                        )
                        if (reply.trim() == "هیچ") emptyList() else parseFoodItems(reply)
                    }
                    else -> emptyList()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(ENGINE_TAG, "Cloud voice parsing failed, falling back offline", e)
                emptyList()
            }
            if (cloudItems.isNotEmpty()) {
                return VoiceParseResult(cloudItems, fromCloud = true)
            }
        }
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

    /** تست اتصال سریع: بررسی GLM-4.7-Flash (متنی رایگان) یا سرور سفارشی کاربر */
    suspend fun pingService(): String {
        return try {
            val settings = prefs.settingsFlow.first()
            if (hasCustomEndpoint(settings)) {
                val reply = AiHttp.chat(
                    baseUrl = settings.ai.baseUrl.trim(),
                    apiKey = prefs.apiKey().trim(),
                    model = settings.ai.model.trim(),
                    messages = listOf(AiMsg("user", "سلام — لطفاً فقط یک کلمه بنویس: آماده")),
                    maxTokens = 32,
                    temperature = 0.0
                )
                "✅ اتصال سرویس سفارشی برقرار است (${settings.ai.model}) — پاسخ: ${reply.take(40)}"
            } else {
                if (!onlineAiUnlocked()) {
                    return "🔒 پاسخ آنلاین GLM ویژهٔ اعضای کالرو پلاس است — اشتراک را از کافه‌بازار تهیه کنید"
                }
                val reply = glmTextChat(
                    settings = settings,
                    messages = listOf(AiMsg("user", "سلام — لطفاً فقط یک کلمه بنویس: آماده")),
                    maxTokens = 128,
                    temperature = 0.0
                )
                "✅ اتصال مستقیم GLM-4.7-Flash (متنی رایگان) برقرار است — پاسخ: ${reply.take(40)}"
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(ENGINE_TAG, "pingService failed", e)
            "⛔ ${friendlyError(e)}"
        }
    }

    /** نکته سریع روزانه مربی هوشمند برای داشبورد (با فال‌بک خودکار آفلاین) */
    suspend fun dailyCoachTip(dayId: Long): Result<String> {
        val settings = prefs.settingsFlow.first()
        val snap = snapshot(dayId)
        val offlineTip: suspend () -> Result<String> = {
            val expert = OfflineExpert(::offlineFoodSearch)
            Result.success(expert.reply("وضعیت امروز", snap).lines().take(3).joinToString("\n"))
        }
        if (settings.aiConsent == "offline" || !connectivity.now()) {
            return offlineTip()
        }
        if (!hasCustomEndpoint(settings) && !onlineAiUnlocked()) {
            return offlineTip()
        }
        if (!hasCustomEndpoint(settings) && effectiveGlmKey().isBlank()) {
            return offlineTip()
        }
        return try {
            val prompt = buildString {
                append(Prompts.userContext(OfflineContext.summary(snap)))
                append("\nفقط ۲ جمله کوتاه، انگیزه‌بخش و بسیار کاربردی به فارسی درباره ادامه امروز کاربر بنویس (بدون تیتر و بدون علامت ستاره).")
            }
            val messages = listOf(
                AiMsg("system", Prompts.CHAT_SYSTEM),
                AiMsg("user", prompt)
            )
            val tip = if (hasCustomEndpoint(settings)) {
                AiHttp.chat(
                    baseUrl = settings.ai.baseUrl.trim(),
                    apiKey = prefs.apiKey().trim(),
                    model = settings.ai.model.trim(),
                    messages = messages,
                    maxTokens = 300,
                    temperature = 0.65
                )
            } else {
                glmTextChat(
                    settings = settings,
                    messages = messages,
                    maxTokens = 600,
                    temperature = 0.65
                )
            }
            if (tip.isBlank()) offlineTip() else Result.success(tip)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(ENGINE_TAG, "dailyCoachTip cloud failed, using offline fallback", e)
            offlineTip()
        }
    }

    /**
     * ارسال پیام کاربر و دریافت پاسخ متنی مستقیم از GLM-4.7-Flash یا هوش مصنوعی همیشه فعال آفلاین.
     */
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
        val settings = prefs.settingsFlow.first()
        val snap = snapshot(dayId)

        offlineQuickAnswer(text)?.let {
            chatDao.insert(ChatMsg(role = 1, text = it))
            return CoachTurn(reply = it)
        }
        snackReply(text, snap)?.let {
            chatDao.insert(ChatMsg(role = 1, text = it))
            return CoachTurn(reply = it)
        }

        val netUp = connectivity.now()
        val onlineAllowed = settings.aiConsent == "online"
        val hasCloudAccess = hasCustomEndpoint(settings) || effectiveGlmKey().isNotBlank()
        val turn: CoachTurn = when {
            !onlineAllowed ->
                CoachTurn(offlineReply(text, snap) + "\n\n📵 حالت آفلاین فعال — پاسخ فوری از پایگاه دانش داخلی")

            !netUp ->
                CoachTurn(offlineReply(text, snap) + "\n\n📶 آفلاین — پاسخ از هوش مصنوعی داخلی داده شد")

            !hasCloudAccess ->
                CoachTurn(offlineReply(text, snap) + "\n\n🔑 کلید رایگان GLM-4.7-Flash (ZAI_API_KEY) هنوز تنظیم نشده؛ پاسخ از هوش مصنوعی داخلی داده شد")

            !hasCustomEndpoint(settings) && !onlineAiUnlocked() ->
                CoachTurn(offlineReply(text, snap) + "\n\n🔒 پاسخ آنلاین GLM ویژهٔ اعضای کالرو پلاس است — این پاسخ رایگان با موتور آفلاین داده شد")

            else -> try {
                coachViaCloud(text, snap, settings)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(ENGINE_TAG, "sendUserMessage cloud error", e)
                val errText = friendlyError(e)
                CoachTurn("⚠️ $errText\n\n— پاسخ پشتیبان از پایگاه دانش داخلی:\n${offlineReply(text, snap)}")
            }
        }
        // هشدار مشورت پزشک برای شرایط پزشکی حساس (نسخهٔ ۱.۱۳.۰)
        val finalReply = if (guard is SafetyGuard.Result.AddNote) turn.reply + "\n\n" + guard.note else turn.reply
        chatDao.insert(ChatMsg(role = 1, text = finalReply))
        if (netUp && onlineAllowed && hasCloudAccess && (hasCustomEndpoint(settings) || onlineAiUnlocked()) && !finalReply.startsWith("⚠️")) {
            scope.launch { runCatching { maybeExtractMemory(text, finalReply) } }
        }
        return turn.copy(reply = finalReply)
    }

    /** تحلیل هفته با GLM-4.7-Flash یا فال‌بک قاعده‌محور داخلی */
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
        val reply: String = if (!report.hasData) {
            report.fallback
        } else {
            val snap = snapshot(dayId)
            val question = "این آمار را مثل یک متخصص تغذیه تحلیل کن: نقاط قوت، نقاط ضعف و حداکثر سه توصیهٔ عملی و ساده بده."
            val hasCloudAccess = hasCustomEndpoint(settings) || effectiveGlmKey().isNotBlank()
            when {
                settings.aiConsent == "online" && connectivity.now() && hasCloudAccess && (hasCustomEndpoint(settings) || onlineAiUnlocked()) -> try {
                    val sys = dynamicSystemPrompt(settings)
                    val userPrompt = Prompts.userContext(OfflineContext.summary(snap)) + "\n\n" + report.statsText + "\n\n" + question
                    val messages = listOf(AiMsg("system", sys), AiMsg("user", userPrompt))
                    if (hasCustomEndpoint(settings)) {
                        AiHttp.streamChat(
                            baseUrl = settings.ai.baseUrl.trim(),
                            apiKey = prefs.apiKey().trim(),
                            model = settings.ai.model.trim(),
                            messages = messages,
                            maxTokens = 1100,
                            temperature = 0.65,
                            onPartial = onStreamText
                        )
                    } else {
                        glmTextChat(
                            settings = settings,
                            messages = messages,
                            maxTokens = 1400,
                            temperature = 0.65,
                            onPartial = onStreamText
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(ENGINE_TAG, "weeklyAnalysisMessage cloud error", e)
                    "⚠️ ${friendlyError(e)}\n\n${report.fallback}"
                }
                else -> if (settings.aiConsent == "online" && connectivity.now() && hasCloudAccess && !hasCustomEndpoint(settings) && !onlineAiUnlocked()) {
                    report.fallback + "\n\n🔒 تحلیل آنلاین GLM ویژهٔ اعضای کالرو پلاس است — این گزارش با موتور آفلاین ساخته شد"
                } else {
                    report.fallback
                }
            }
        }
        chatDao.insert(ChatMsg(role = 1, text = reply))
        return reply
    }

    private fun dynamicSystemPrompt(settings: Settings): String {
        val sb = StringBuilder(Prompts.CHAT_SYSTEM)
        Prompts.memorySection(settings.aiMemory)?.let {
            sb.append("\n").append(it).append("\n")
        }
        if (settings.ramadanMode) {
            sb.append("\n").append(Prompts.ramadanSection(settings.suhoorLabel(), settings.iftarLabel())).append("\n")
        }
        return sb.toString()
    }

    private suspend fun chatViaCloud(
        text: String,
        snap: UserSnapshot,
        onStreamText: (String) -> Unit
    ): String {
        val settings = prefs.settingsFlow.first()
        val sysPrompt = dynamicSystemPrompt(settings)
        val contextSummary = Prompts.userContext(OfflineContext.summary(snap))
        val adaptive = adaptiveInsightText()?.let { "\n$it" } ?: ""
        val fullSystem = "$sysPrompt\n\n$contextSummary$adaptive"

        val historyRows = chatDao.all().first().dropLast(1).takeLast(12)
        val messages = mutableListOf(AiMsg("system", fullSystem))
        historyRows.forEach {
            messages.add(AiMsg(if (it.role == 0) "user" else "assistant", it.text))
        }
        messages.add(AiMsg("user", text))
        return if (hasCustomEndpoint(settings)) {
            AiHttp.streamChat(
                baseUrl = settings.ai.baseUrl.trim(),
                apiKey = prefs.apiKey().trim(),
                model = settings.ai.model.trim(),
                messages = messages,
                maxTokens = 1100,
                temperature = 0.7,
                onPartial = onStreamText
            )
        } else {
            glmTextChat(
                settings = settings,
                messages = messages,
                maxTokens = 1400,
                temperature = 0.7,
                onPartial = onStreamText
            )
        }
    }

    private suspend fun maybeExtractMemory(userText: String, reply: String) {
        val settings = prefs.settingsFlow.first()
        val userCount = chatDao.all().first().count { it.role == 0 }
        if (userCount % 4 != 0) return
        val convo = "کاربر: $userText\nدستیار: ${reply.take(500)}"
        val out = try {
            when {
                hasCustomEndpoint(settings) -> AiHttp.chat(
                    baseUrl = settings.ai.baseUrl.trim(),
                    apiKey = prefs.apiKey().trim(),
                    model = settings.ai.model.trim(),
                    messages = listOf(AiMsg("user", Prompts.MEMORY_EXTRACT + convo)),
                    maxTokens = 250,
                    temperature = 0.2
                )
                effectiveGlmKey().isNotBlank() -> glmTextChat(
                    settings = settings,
                    messages = listOf(AiMsg("user", Prompts.MEMORY_EXTRACT + convo)),
                    maxTokens = 400,
                    temperature = 0.2
                )
                else -> return
            }
        } catch (_: Exception) {
            return
        }
        val newLines = out.lines().map { it.trim() }.filter { it.startsWith("-") && it.length > 5 }.take(4)
        if (newLines.isEmpty()) return
        val old = settings.aiMemory.lines().filter { it.isNotBlank() }
        val merged = (old + newLines)
            .distinctBy { it.trim().lowercase() }
            .takeLast(12)
            .joinToString("\n")
        prefs.saveSettings(settings.copy(aiMemory = merged.take(1200)))
    }
    // ═══ مربی هوشمند با خروجی JSON قاعدمند و اجرای اکشن — نسخهٔ ۱.۱۳.۰ ═══

    private val coachJson = Json { ignoreUnknownKeys = true; isLenient = true }

    /** گفتگو با مربی: پرامپت کامل با دادهٔ واقعی اپ + تاریخچه + خروجی JSON (بدون استریم) */
    private suspend fun coachViaCloud(text: String, snap: UserSnapshot, settings: Settings): CoachTurn {
        val sys = Prompts.coachSystemPrompt(
            profileSection = Prompts.profileSection(snap.profile),
            targetsSection = Prompts.targetsSection(snap.profile),
            allergiesSection = Prompts.allergiesSection(settings.aiMemory),
            preferencesSection = Prompts.preferencesSection(settings.aiMemory),
            todaySection = Prompts.todaySection(snap),
            memorySection = settings.aiMemory.trim().ifBlank { "هنوز حافظه‌ای ثبت نشده" },
            foodDbSection = Prompts.foodDbSection(relatedFoods(text)),
            datetimeSection = Prompts.datetimeSection()
        )
        val historyRows = chatDao.all().first().dropLast(1).takeLast(12)
        val messages = mutableListOf(AiMsg("system", sys))
        historyRows.forEach {
            messages.add(AiMsg(if (it.role == 0) "user" else "assistant", it.text))
        }
        messages.add(AiMsg("user", text))
        // خروجی JSON است؛ استریم خام به کاربر نمایش داده نمی‌شود
        val raw = if (hasCustomEndpoint(settings)) {
            AiHttp.chat(
                baseUrl = settings.ai.baseUrl.trim(),
                apiKey = prefs.apiKey().trim(),
                model = settings.ai.model.trim(),
                messages = messages,
                maxTokens = 2400,
                temperature = 0.6
            )
        } else {
            glmTextChat(
                settings = settings,
                messages = messages,
                maxTokens = 2400,
                temperature = 0.6,
                onPartial = null
            )
        }
        return parseCoachTurn(raw)
    }

    /** تبدیل خروجی خام مدل به CoachTurn — اگر JSON خراب بود، کل متن به‌عنوان پاسخ نمایش داده می‌شود */
    private fun parseCoachTurn(raw: String): CoachTurn {
        val cleaned = raw.trim()
            .removePrefix("```json").removePrefix("```JSON").removePrefix("```")
            .removeSuffix("```").trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start < 0 || end <= start) return CoachTurn(reply = cleaned.ifBlank { raw })
        val payload = runCatching { coachJson.decodeFromString<CoachPayload>(cleaned.substring(start, end + 1)) }
            .getOrNull() ?: return CoachTurn(reply = cleaned)
        return CoachTurn(
            reply = payload.reply.ifBlank { cleaned },
            intent = payload.intent,
            actions = payload.actions.filter { it.type.isNotBlank() },
            needsConfirmation = payload.needsConfirmation
        )
    }

    /** غذاهای مرتبط با متن کاربر برای بخش «دیتابیس اپ» پرامپت — جستجوی سبک روی پایگاه غذاها */
    private suspend fun relatedFoods(text: String): List<Food> {
        val stop = setOf(
            "خوردم", "خوردن", "بخورم", "خوراکی", "چقدر", "چیه", "چیست", "برای", "کالری", "پروتئین",
            "کربوهیدرات", "چربی", "دوست", "دارم", "ندارم", "می‌کنم", "میکنم", "امروز", "دیروز", "فردا",
            "پیشنهاد", "سلام", "می‌خوام", "میخوام", "باشه", "لطفاً", "لطفا", "کنم", "شدم", "وزنم",
            "ممنون", "میشه", "می‌شه", "بده", "بگو", "کارت", "خوبه", "سالم", "سلامت", "چند",
            "صبحانه", "ناهار", "شام", "میان‌وعده", "وعده", "لیوان", "قاشق", "عدد", "گرم", "بشقاب",
            "نصف", "بالا", "پایین", "خیلی", "کمتر", "بیشتر", "هرگز", "همیشه"
        )
        val tokens = text.split(' ', '،', '؟', '!', '.', ':', '؛', '\u200C')
            .map { it.trim() }
            .filter { it.length >= 3 && it !in stop && it.none { c -> c.isDigit() } }
            .distinct()
            .take(10)
        val found = mutableListOf<Food>()
        for (tk in tokens) {
            if (found.size >= 8) break
            offlineFoodSearch(tk).firstOrNull()?.let { f -> if (found.none { it.id == f.id }) found.add(f) }
        }
        return found
    }

    /**
     * اجرای اکشن‌های تأییدشدهٔ مربی روی دادهٔ واقعی — نسخهٔ ۱.۱۳.۰
     * غذا فقط از دیتابیس ثبت می‌شود؛ نام‌هایی که در دیتابیس نباشند ثبت نمی‌شوند
     * و در خلاصه اعلام می‌شوند (بدون ساخت عدد از خود).
     */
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

    fun friendlyError(e: Throwable): String {
        if (e is AiHttp.AiServiceException) return e.message ?: "خطا در سرویس هوش مصنوعی"
        if (e is CancellationException) throw e
        // نگاشت خطاهای رایج سرویس ابری به پیام فارسی — بدون وابستگی به firebase-ai (نسخهٔ ۱.۱۳.۳)
        val raw = e.message.orEmpty().lowercase()
        val cls = e.javaClass.simpleName.lowercase()
        return when {
            e is TimeoutCancellationException || "timeout" in cls || "timeout" in raw || "timed out" in raw ->
                "زمان پاسخ‌گویی هوش مصنوعی آنلاین به پایان رسید؛ لطفاً دوباره تلاش کنید."
            "quota" in cls || "quota" in raw || "429" in raw || "resource_exhausted" in raw ->
                "سهمیه لحظه‌ای سرویس آنلاین پر شده است؛ لطفاً چند لحظه بعد دوباره امتحان کنید."
            "stopped" in cls ->
                "پاسخ مدل ناقص متوقف شد؛ لطفاً دوباره امتحان کنید."
            "app check" in raw || "403" in raw ->
                "تأیید امنیتی برای سرویس آنلاین انجام نشد؛ اینترنت را بررسی کرده و دوباره امتحان کنید."
            "unable to resolve host" in raw || "network" in raw || "connect" in raw ->
                "اتصال اینترنت برقرار نیست؛ از ابزارهای آفلاین استفاده می‌شود."
            else -> e.localizedMessage?.takeIf { it.isNotBlank() } ?: "خطا در ارتباط با سرویس ابری"
        }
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

/** خلاصه متنی وضعیت کاربر برای پرامپت */
object OfflineContext {
    fun summary(s: UserSnapshot): String {
        val p = s.profile
        return listOfNotNull(
            p?.let { "نام: ${it.name} | جنسیت: ${if (it.gender == ir.taghziehoshmand.app.core.Gender.MALE) "مرد" else "زن"} | سن: ${it.age} | قد: ${it.heightCm} سانتی‌متر | وزن: ${it.weightKg} کیلوگرم | هدف: ${it.goal.label} (${it.goalWeightKg} کیلوگرم) | سطح فعالیت: ${it.activity.label}" },
            "کالری امروز: ${s.kcalToday.toInt()} از هدف ${s.targetKcal.toInt()} کیلوکالری",
            "ماکرو امروز: پروتئین ${s.proteinToday.toInt()} گرم، کربوهیدرات ${s.carbToday.toInt()} گرم، چربی ${s.fatToday.toInt()} گرم",
            "آب: ${s.waterMl} از ${s.waterGoalMl} میلی‌لیتر | ورزش: ${s.exerciseKcal.toInt()} کیلوکالری | قدم: ${s.steps}",
            s.weightTrend?.let { "روند وزن: $it" }
        ).joinToString("\n")
    }
}