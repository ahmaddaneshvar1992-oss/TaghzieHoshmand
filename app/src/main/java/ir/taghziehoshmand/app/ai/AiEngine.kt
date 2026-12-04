package ir.taghziehoshmand.app.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.time.LocalTime
import kotlin.math.abs

/**
 * موتور هوش مصنوعی تغذیه — دومُد با سوئیچ خودکار:
 * - اینترنت وصل + حالت آنلاین فعال → پاسخ از سرویس ابری (پیش‌فرض رایگان یا سرویس کاربر).
 * - اینترنت قطع → بلافاصله (بدون انتظارِ تایم‌اوت) «متخصص آفلاین» فارسی پاسخ می‌دهد.
 * - خطای سرویس ابری در میانه کار → فال‌بک خودکار به آفلاین.
 *
 * جدید در نسخه ۱.۵:
 * - حافظه بلندمدت چت‌بات (System prompt داینامیک + استخراج نکات ماندگار)
 * - کانتکست موتور تطبیقی: TDEE واقعی، روند وزن و پیش‌بینی آینده در پاسخ‌های AI
 * - تحلیل چندغذایی یک عکس با ثبت جداگانهٔ هر غذا در «ثبت وعده»
 * - استخراج غذا از جمله صوتی (ثبت صوتی) — از ۱.۵.۲ کاملاً آفلاین هم کار می‌کند
 *
 * جدید در نسخهٔ ۱.۵.۳: «مدل هوشمند روی دستگاه» — اگر کاربر مدل Qwen2.5-1.5B را در
 * تنظیمات دانلود کند، پاسخ‌های آفلاین چت از همان مدل (MediaPipe LlmInference) تولید می‌شود.
 *
 * جدید در نسخهٔ ۱.۶:
 * - «تحلیل هفته»: آمار ۷ روز اخیر (WeekAnalyzer) + تحلیل هوشمند با زنجیرهٔ
 *   مدل روی دستگاه ← سرویس ابری ← تحلیل قاعده‌محور داخلی
 * - «پیشنهاد جایگزین» دیتابیسی: وقتی کاربر می‌پرسد «جایگزین X چی بخورم؟» حتی بدون
 *   مدل و بدون اینترنت، مقایسهٔ عددی جایگزین‌های سبک‌تر از پایگاه دادهٔ ۳۳۹ غذایی داده می‌شود
 * - ثبت خودکار وعده از عکس در حالت رمضان با پنجرهٔ سحری/افطار (سحری=صبحانه، افطار=شام)
 *
 * جدید در نسخهٔ ۱.۶.۱:
 * - «میان‌وعدهٔ هوشمند»: پرسش دربارهٔ میان‌وعده یا «چی بخورم» → کالری باقی‌ماندهٔ امروز +
 *   ۵ گزینهٔ واقعی از پایگاه دادهٔ ۳۳۹ غذایی با اندازهٔ بخش منطقی؛ مسیر قطعی و کاملاً
 *   آفلاین که در همهٔ حالت‌ها (آنلاین/آفلاین) اولویت دارد.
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
    private val scope: CoroutineScope
) {

    /** خلاصه وضعیت امروز برای پاسخ‌دهی */
    suspend fun snapshot(dayId: Long): UserSnapshot {
        val profile = prefs.profileFlow.first()
        val kcal = mealDao.kcalSum(dayId).first()
        val protein = mealDao.proteinSum(dayId).first()
        val carb = mealDao.carbSum(dayId).first()
        val fat = mealDao.fatSum(dayId).first()
        val waterMl = waterDao.totalMl(dayId).first()
        val waterGoal = profile?.waterGoalMl ?: 2500
        val burned = exerciseDao.kcalSum(dayId).first()
        val steps = stepDao.forDay(dayId).first() ?: 0
        val target = profile?.targets()?.targetKcal ?: 2000.0
        val trend = weightTrendText()
        return UserSnapshot(
            profile = profile,
            kcalToday = kcal, proteinToday = protein, carbToday = carb, fatToday = fat,
            targetKcal = target,
            waterMl = waterMl, waterGoalMl = waterGoal,
            exerciseKcal = burned, steps = steps,
            weightTrend = trend,
            remainingKcal = target - kcal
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

    /**
     * خلاصه «موتور تطبیقی» برای کانتکست AI (ایده ۷ و ۸):
     * روند واقعی وزن، TDEE مشاهده‌شده از داده و پیش‌بینی ۳۰ روز آینده.
     */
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

    /** ارسال پیام کاربر و دریافت پاسخ — سوئیچ خودکار آنلاین/آفلاین بر اساس وضعیت اینترنت */
    suspend fun sendUserMessage(text: String, dayId: Long): String {
        chatDao.insert(ChatMsg(role = 0, text = text))
        val settings = prefs.settingsFlow.first()
        val snap = snapshot(dayId)
        // نسخهٔ ۱.۶.۱: درخواست میان‌وعده → پاسخ عددی «کالری باقی‌مانده + گزینه‌های واقعی»
        // از پایگاه دادهٔ داخلی؛ این مسیر قطعی است و در همهٔ حالت‌ها (آنلاین/آفلاین) اولویت دارد
        snackReply(text, snap)?.let {
            chatDao.insert(ChatMsg(role = 1, text = it))
            return it
        }
        val netUp = connectivity.now()
        val reply: String = when {
            // کاربر حالت آفلاین را در تنظیمات انتخاب کرده
            !settings.aiOnline ->
                offlineReply(text, snap) + "\n\n⚙️ حالت آفلاین در تنظیمات انتخاب شده است؛ برای پاسخ‌های ابری آن را فعال کنید."

            // اینترنت قطع است → پاسخ فوری آفلاین، بدون انتظار برای تایم‌اوت شبکه
            !netUp ->
                offlineReply(text, snap) + "\n\n📶 اینترنت در دسترس نیست؛ پاسخ به‌صورت آفلاین (مدل روی دستگاه یا پایگاه دانش داخلی) داده شد. با وصل شدن اینترنت، پاسخ‌های ابری فعال می‌شوند."

            // آنلاین: سرویس ابری (کاربر یا پیش‌فرض رایگان) — در خطا فال‌بک آفلاین
            else -> try {
                chatViaApi(settings.ai.effective(), text, snap)
            } catch (e: Exception) {
                offlineReply(text, snap) + "\n\n⚠️ ${e.message?.take(180) ?: "سرویس ابری موقتاً در دسترس نبود"}\nدر همین حال پاسخ به‌صورت آفلاین داده شد."
            }
        }
        chatDao.insert(ChatMsg(role = 1, text = reply))
        // استخراج حافظه بلندمدت — بی‌صدا و موازی؛ خطا تأثیری روی پاسخ ندارد
        if (netUp && settings.aiOnline) {
            scope.launch { runCatching { maybeExtractMemory(text, reply) } }
        }
        return reply
    }

    /**
     * تحلیل هفته (نسخهٔ ۱.۶): آمار ۷ روز اخیر جمع می‌شود؛ اگر «مدل روی دستگاه» نصب باشد
     * تحلیل اصلی با همان مدل تولید می‌شود، در حالت آنلاین از سرویس ابری، و در نبود هر دو
     * تحلیل قاعده‌محور داخلی (WeekAnalyzer) به‌عنوان فال‌بک نمایش داده می‌شود.
     */
    suspend fun weeklyAnalysisMessage(dayId: Long): String {
        chatDao.insert(ChatMsg(role = 0, text = "[تحلیل هفته] 📊"))
        val from = dayId - 6
        val settings = prefs.settingsFlow.first()
        val profile = prefs.profileFlow.first()
        val target = profile?.targets()?.targetKcal ?: 2000.0
        val waterGoal = profile?.waterGoalMl ?: 2500
        val report = WeekAnalyzer.analyze(
            meals = mealDao.between(from, dayId),
            dayTotals = mealDao.dayTotals(from, dayId).first(),
            waters = waterDao.between(from, dayId),
            exercises = exerciseDao.between(from, dayId),
            weights = weightDao.between(from, dayId),
            steps = stepDao.between(from, dayId),
            targetKcal = target,
            waterGoalMl = waterGoal,
            from = from,
            to = dayId
        )
        val reply: String = if (!report.hasData) {
            report.fallback
        } else {
            val snap = snapshot(dayId)
            val question = "این آمار را مثل یک متخصص تغذیه تحلیل کن: نقاط قوت، نقاط ضعف و حداکثر سه توصیهٔ عملی و ساده بده."
            val prompt = buildString {
                append(dynamicSystemPrompt(settings))
                append("\n\n")
                append(Prompts.userContext(OfflineContext.summary(snap)))
                append("\n\n")
                append(report.statsText)
                append("\n\n")
                append(question)
                append("\nپاسخ (فقط فارسی، مفید و مختصر):")
            }
            val local = if (LocalLlm.isInstalled(context))
                runCatching { LocalLlm.generate(context, prompt) }.getOrNull() else null
            when {
                !local.isNullOrBlank() -> local
                connectivity.now() && settings.aiOnline && settings.ai.ready -> try {
                    val cfg = settings.ai.effective()
                    AiHttp.chat(
                        cfg.baseUrl, cfg.apiKey, cfg.model,
                        listOf(
                            AiMsg("system", dynamicSystemPrompt(settings)),
                            AiMsg("user", Prompts.userContext(OfflineContext.summary(snap)) + "\n\n" + report.statsText + "\n\n" + question)
                        )
                    )
                } catch (e: Exception) {
                    report.fallback + "\n\n⚠️ سرویس ابری در دسترس نبود؛ تحلیل قاعده‌محور نمایش داده شد."
                }
                else -> report.fallback
            }
        }
        chatDao.insert(ChatMsg(role = 1, text = reply))
        return reply
    }

    /** System prompt داینامیک: قواعد پایه + حافظه بلندمدت + حالت رمضان */
    private fun dynamicSystemPrompt(settings: ir.taghziehoshmand.app.data.prefs.Settings): String {
        val sb = StringBuilder(Prompts.CHAT_SYSTEM)
        Prompts.memorySection(settings.aiMemory)?.let {
            sb.append("\n").append(it).append("\n")
        }
        if (settings.ramadanMode) {
            sb.append("\n").append(Prompts.ramadanSection(settings.suhoorLabel(), settings.iftarLabel())).append("\n")
        }
        return sb.toString()
    }

    private suspend fun chatViaApi(cfg: ir.taghziehoshmand.app.data.prefs.AiConfig, text: String, snap: UserSnapshot): String {
        val settings = prefs.settingsFlow.first()
        // تاریخچه بدون آخرین پیام — همان پیام فعلی کاربر است که پایین‌تر جداگانه اضافه می‌شود
        // (بدون این، آخرین پیام دو بار به سرویس ابری ارسال می‌شد)؛ پنجره به ۱۲ پیام گسترش یافته (حافظه بلندتر)
        val history = chatDao.all().first().dropLast(1).takeLast(12).map {
            AiMsg(if (it.role == 0) "user" else "assistant", it.text)
        }
        val context = Prompts.userContext(OfflineContext.summary(snap))
        val adaptive = adaptiveInsightText()?.let { "\n" + it }
        val messages = mutableListOf(
            AiMsg("system", dynamicSystemPrompt(settings)),
            AiMsg("system", context + (adaptive ?: ""))
        )
        messages.addAll(history)
        messages.add(AiMsg("user", text))
        return AiHttp.chat(cfg.baseUrl, cfg.apiKey, cfg.model, messages)
    }

    /**
     * حافظه بلندمدت (ایده ۴): هر ۴ پیام کاربر، نکات ماندگار گفتگو توسط خود مدل استخراج
     * و به حافظه در DataStore اضافه می‌شود؛ از این پس همه پاسخ‌ها با آن شخصی می‌شوند.
     */
    private suspend fun maybeExtractMemory(userText: String, reply: String) {
        val settings = prefs.settingsFlow.first()
        val userCount = chatDao.all().first().count { it.role == 0 }
        if (userCount % 4 != 0) return
        val cfg = settings.ai.effective()
        val convo = "کاربر: $userText\nدستیار: ${reply.take(500)}"
        val out = try {
            AiHttp.chat(cfg.baseUrl, cfg.apiKey, cfg.model,
                listOf(AiMsg("system", Prompts.MEMORY_EXTRACT + convo)),
                maxTokens = 200, temperature = 0.3)
        } catch (e: Exception) {
            return // حافظه بهینه است؛ خطا نادیده گرفته می‌شود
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

    private suspend fun offlineReply(text: String, snap: UserSnapshot): String {
        // نسخهٔ ۱.۵.۳: اگر «مدل هوشمند روی دستگاه» دانلود شده باشد، پاسخ اصلی از همان مدل
        // تولید می‌شود (کیفیت نزدیک به چت ابری، کاملاً بدون اینترنت)؛ در هر خطا یا نبود مدل،
        // متخصص آفلاین داخلی (پایگاه دانش + پایگاه دادهٔ ۳۳۹ غذایی) پاسخ می‌دهد.
        if (LocalLlm.isInstalled(context)) {
            val settings = prefs.settingsFlow.first()
            val prompt = buildString {
                append(dynamicSystemPrompt(settings))
                append("\n\n")
                append(Prompts.userContext(OfflineContext.summary(snap)))
                adaptiveInsightText()?.let { append("\n").append(it) }
                append("\n\nپرسش کاربر: ").append(text)
                append("\nپاسخ (فقط فارسی، مفید، مختصر و بدون تکرار پرسش):")
            }
            val local = runCatching { LocalLlm.generate(context, prompt) }.getOrNull()
            if (!local.isNullOrBlank()) return local
        }
        // نسخهٔ ۱.۶: درخواست «جایگزین X چی بخورم؟» → مقایسهٔ عددی مستقیم از پایگاه داده
        // (دقیق‌تر از پاسخ عمومی؛ حتی بدون مدل هوشمند و کاملاً آفلاین کار می‌کند)
        alternativeFromDb(text)?.let { return it }
        val expert = OfflineExpert { q -> foodDao.search(q).first() }
        return expert.reply(text, snap)
    }

    /**
     * پیشنهاد جایگزین مستقیم از پایگاه داده (نسخهٔ ۱.۶) — وقتی متن کاربر درخواست «جایگزین»
     * دارد و غذا در دیتابیس پیدا می‌شود؛ این مسیر حتی بدون مدل هوشمند و بدون اینترنت هم
     * پاسخ عددی و دقیق می‌دهد. اگر غذا یا جایگزینی پیدا نشود null برمی‌گردد تا چت‌بات عادی پاسخ دهد.
     */
    private suspend fun alternativeFromDb(text: String): String? {
        val t = text.trim()
        if (!t.contains("جایگزین") && !t.contains("بهجای") && !t.contains("به جای")) return null
        var q = t
        listOf("جایگزین", "بهجای", "به جای", "چی", "بخورم", "برای", "من", "را", "رو", "خوبه", "بهتره", "کند", "دیگه", "دیگر", "چیه", "سالم", "کم", "کالری")
            .forEach { q = q.replace(it, " ") }
        q = q.replace(Regex("[؟?!.،,]+"), " ").replace(Regex("\\s+"), " ").trim()
        if (q.isBlank() || q.length < 2) return null
        val food = foodDao.search(q).first().firstOrNull() ?: return null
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

    /**
     * پیشنهاد میان‌وعده بر اساس کالری باقی‌ماندهٔ امروز (نسخهٔ ۱.۶.۱).
     * اگر متن کاربر درخواست میان‌وعده یا «چی بخورم» بود، پاسخ دقیق و عددی از SnackSuggester
     * (پایگاه دادهٔ ۳۳۹ غذایی با اندازهٔ بخش واقعی) ساخته می‌شود؛ بدون مدل، بدون اینترنت
     * و بدون تاخیر. اگر پیام دربارهٔ موضوع خاصی مثل دیابت یا «جایگزینِ» یک غذا بود،
     * null برمی‌گردد تا همان مسیر تخصصی قبلی پاسخ دهد.
     */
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

    /** تحلیل عکس غذا — نسخه چندغذایی (ایده ۱): همه غذاهای یک سفره جدا شناسایی و ثبت می‌شوند */
    suspend fun analyzeFoodImage(imageBytes: ByteArray, dayId: Long): String {
        val settings = prefs.settingsFlow.first()
        chatDao.insert(ChatMsg(role = 0, text = "[تحلیل عکس غذا] 📸"))
        // یک‌بار decode — هم برای بینایی آفلاین و هم مسیر ابری
        val bmp = withContext(Dispatchers.IO) {
            BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
        }
        if (!connectivity.now()) {
            // تشخیص آفلاین واقعی با موتور بینایی روی دستگاه (نسخه ۱.۵)
            val offline = offlineVisionReply(bmp)
            if (offline != null) {
                chatDao.insert(ChatMsg(role = 1, text = offline))
                return offline
            }
            val snap = snapshot(dayId)
            val expert = OfflineExpert { q -> foodDao.search(q).first() }
            val reply = "📶 اینترنت متصل نیست و تحلیل عکس به مدل بینایی ابری نیاز دارد.\n\n" +
                "برای همین الان به‌صورت آفلاین کمک می‌کنم: نام غذا را در «ثبت وعده» جستجو و مقدارش را ثبت کنید؛ یا همین‌جا از من بپرسید:\n\n" +
                expert.reply("وضعیت امروز", snap)
            chatDao.insert(ChatMsg(role = 1, text = reply))
            return reply
        }
        if (!settings.ai.ready) {
            // اگر سرویس بینایی تنظیم نشده، اول موتور آفلاین روی دستگاه امتحان می‌شود
            val offline = offlineVisionReply(bmp)
            if (offline != null) {
                chatDao.insert(ChatMsg(role = 1, text = offline))
                return offline
            }
            val snap = snapshot(dayId)
            val expert = OfflineExpert { q -> foodDao.search(q).first() }
            val reply = "تحلیل عکس به سرویس بینایی نیاز دارد (سرویس پیش‌فرض رایگان فقط متن را پشتیبانی می‌کند). در «تنظیمات → هوش مصنوعی» سرویس سازگار با OpenAI خود را وارد کنید؛ مثلاً OpenAI با مدل gpt-4o-mini یا OpenRouter با یک مدل بینایی.\n\n" +
                "تا آن زمان: نام غذا را در جستجو بزنید و مقدارش را دستی ثبت کنید؛ اگر لازم شد پرسش‌تان را مستقیم از من بپرسید.\n\n" + expert.reply("وضعیت امروز", snap)
            chatDao.insert(ChatMsg(role = 1, text = reply))
            return reply
        }
        return try {
            if (bmp == null) throw IllegalStateException("تصویر نامعتبر")
            val scaled = withContext(Dispatchers.IO) { scaleForUpload(bmp) }
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 82, baos)
            val dataUrl = "data:image/jpeg;base64," + Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            val cfg = settings.ai
            val reply = AiHttp.chat(
                cfg.baseUrl, cfg.apiKey, cfg.model,
                listOf(
                    AiMsg("system", dynamicSystemPrompt(settings)),
                    AiMsg("user", listOf(Prompts.IMAGE_ANALYSIS_MULTI, AiHttp.ImagePart(dataUrl)))
                )
            )
            // ثبت خودکار هر غذای شناسایی‌شده به‌صورت جداگانه
            val items = parseFoodItems(reply)
            val finalReply = if (items.isNotEmpty()) {
                // نسخهٔ ۱.۶: در حالت رمضان، وعده با پنجرهٔ سحری/افطار تعیین می‌شود
                val mealType = mealTypeByClock(settings.ramadanMode, settings.suhoorMinute, settings.iftarMinute)
                items.forEach { f ->
                    mealDao.insert(
                        MealEntry(
                            dayId = dayId, mealType = mealType, foodId = null,
                            name = f.name, grams = f.grams, kcal = f.kcal,
                            protein = f.protein, carb = f.carb, fat = f.fat,
                            source = FoodSource.AI_PHOTO
                        )
                    )
                }
                val logged = items.joinToString("\n") { "• ${it.name} — ${Fa.gram(it.grams)} گرم — ${Fa.kcal(it.kcal)} کیلوکالری" }
                reply + "\n\n✅ هر غذا جداگانه در «ثبت وعده امروز» ذخیره شد:\n" + logged
            } else reply
            chatDao.insert(ChatMsg(role = 1, text = finalReply))
            finalReply
        } catch (e: Exception) {
            val reply = "تحلیل عکس موفق نشد: ${e.message?.take(180) ?: "خطای ناشناخته"}\nنام غذا را دستی جستجو و ثبت کنید."
            chatDao.insert(ChatMsg(role = 1, text = reply))
            reply
        }
    }

    /**
     * وعده بر اساس ساعت روز — برای ثبت خودکار از عکس.
     * نسخهٔ ۱.۶: در حالت رمضان با پنجرهٔ سحری/افطار هماهنگ می‌شود:
     * شب/نزدیک سحر → صبحانه (سحری) | بعد از ساعت افطار → شام (وعدهٔ افطار) | میانهٔ روز → میان‌وعده
     */
    private fun mealTypeByClock(ramadan: Boolean = false, suhoorMinute: Int = 270, iftarMinute: Int = 1095): Int {
        val h = LocalTime.now().hour
        if (ramadan) {
            val suhoorH = suhoorMinute / 60
            val iftarH = iftarMinute / 60
            return when {
                h <= suhoorH + 1 -> MealType.BREAKFAST   // از افطارِ شب تا پایان سحر → سحری
                h >= iftarH -> MealType.DINNER           // بعد از ساعت افطار → وعدهٔ افطار
                else -> MealType.SNACK                   // میانهٔ روز (روزه) → میان‌وعده
            }
        }
        return when {
            h < 10 -> MealType.BREAKFAST
            h < 16 -> MealType.LUNCH
            h < 22 -> MealType.DINNER
            else -> MealType.SNACK
        }
    }

    /**
     * تشخیص آفلاین واقعی غذا (نسخه ۱.۵) — موتور بینایی روی دستگاه (TFLite).
     * خروجی null یعنی مدل چیزی شناسایی نکرد یا در دسترس نیست.
     */
    private suspend fun offlineVisionReply(bmp: Bitmap?): String? {
        if (bmp == null) return null
        val dets = withContext(Dispatchers.Default) {
            runCatching { OfflineFoodVision.detect(context, bmp) }.getOrDefault(emptyList())
        }
        if (dets.isEmpty()) return null
        val lines = dets.map { d ->
            val match = runCatching { foodDao.search(d.labelFa).first().firstOrNull() }.getOrNull()
            val matchText = match?.let { m ->
                " → برای ثبت: «${m.name}» (${Fa.kcal(m.kcal100)} کیلوکالری در ۱۰۰ گرم)"
            } ?: ""
            "• ${d.labelFa} — اطمینان ${Fa.num((d.confidence * 100).toInt())}٪$matchText"
        }.joinToString("\n")
        return "📷 تحلیل آفلاین عکس با موتور بینایی روی دستگاه (بدون نیاز به اینترنت):\n\n$lines\n\n" +
            "⚠️ تشخیص آفلاین تقریبی است؛ برای تحلیل دقیق‌تر با مدل ابری و ثبت خودکار هر غذا، اینترنت را وصل کنید و دوباره عکس بفرستید."
    }

    /**
     * استخراج غذا از جملهٔ صوتی (ثبت صوتی — رفع کارکرد آفلاین در نسخهٔ ۱.۵.۲):
     * آنلاین → سرویس ابری؛ در خطای سرویس یا قطع اینترنت → پارسر آفلاین محلی
     * (VoiceParser) روی پایگاه دادهٔ داخلی غذا — بدون هیچ وابستگی شبکه‌ای.
     */
    suspend fun extractFoodsFromVoice(text: String): List<ParsedFood>? {
        if (text.isBlank()) return null
        val settings = prefs.settingsFlow.first()
        if (connectivity.now()) {
            try {
                val cfg = settings.ai.effective()
                val out = AiHttp.chat(cfg.baseUrl, cfg.apiKey, cfg.model,
                    listOf(AiMsg("system", Prompts.VOICE_EXTRACT + text)),
                    maxTokens = 350, temperature = 0.2)
                val items = parseFoodItems(out)
                if (items.isNotEmpty()) return items
            } catch (e: Exception) {
                // فال‌بک خودکار به پارسر آفلاین
            }
        }
        // آفلاین: پارسر محلی روی پایگاه دادهٔ داخلی غذا — بدون اینترنت کار می‌کند
        val offline = runCatching { VoiceParser.parse(text, foodDao.pool()) }.getOrDefault(emptyList())
        return if (offline.isEmpty()) null else offline
    }

    private fun scaleForUpload(bmp: Bitmap): Bitmap {
        val max = 1024
        val w = bmp.width
        val h = bmp.height
        if (w <= max && h <= max) return bmp
        val scale = if (w > h) max.toFloat() / w else max.toFloat() / h
        return Bitmap.createScaledBitmap(bmp, (w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1), true)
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
         * پارس خطوط «غذا N:» از پاسخ مدل (تحلیل عکس چندغذایی و استخراج صوتی).
         * اعداد فارسی/عربی به لاتین تبدیل می‌شوند؛ آیتم بدون کالری نادیده گرفته می‌شود.
         */
        fun parseFoodItems(reply: String): List<ParsedFood> {
            val items = mutableListOf<ParsedFood>()
            for (raw in reply.lines()) {
                val line = Fa.latin(raw.trim())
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
                if (items.size >= 8) break // سقف منطقی برای یک عکس/جمله
            }
            return items
        }
    }
}

/** یک غذای پارس‌شده از پاسخ مدل (عکس یا صوت) */
data class ParsedFood(
    val name: String,
    val grams: Double,
    val kcal: Double,
    val protein: Double,
    val carb: Double,
    val fat: Double
)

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