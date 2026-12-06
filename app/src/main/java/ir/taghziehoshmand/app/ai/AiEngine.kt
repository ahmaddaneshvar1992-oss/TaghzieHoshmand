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
 * جدید در نسخهٔ ۱.۸: «مدل هوشمند روی دستگاه» حذف شد — پاسخ آفلاین از متخصص داخلی
 * (پایگاه دانش) داده می‌شود و با اینترنت، سرویس ابری پاسخ می‌دهد؛ اپ حدود ۲۶ مگابایت سبک‌تر.
 *
 * جدید در نسخهٔ ۱.۶:
 * - «تحلیل هفته»: آمار ۷ روز اخیر (WeekAnalyzer) + تحلیل هوشمند با زنجیرهٔ
 *   سرویس ابری ← تحلیل قاعده‌محور داخلی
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

    /**
     * نسخهٔ ۱.۱۰.۱: پاسخ‌های آفلاینِ قطعی برای سوال‌های آمادهٔ وضعیت روز.
     * همیشه و در همهٔ حالت‌ها (ابری/فقط‌آفلاین/بدون اینترنت) از دادهٔ محلی کاربر ساخته می‌شود
     * و هیچ داده‌ای ارسال نمی‌شود. اگر متن یکی از تریگرهای مشخص نبود null برمی‌گردد تا مسیر عادی چت پاسخ دهد.
     */
    suspend fun offlineQuickAnswer(text: String): String? {
        val t = text.trim()
        if (t.contains("جایگزین") || t.contains("بهجای") || t.contains("به جای")) return null
        val isCalorie = t.contains("کالری") && (t.contains("امروز") || t.contains("مصرف") || t.contains("استفاده") || t.contains("خوردم"))
        val isMacro = t.contains("ماکرو") || (t.contains("پروتئین") && (t.contains("امروز") || t.contains("لازم دارم")))
        val isWater = (t.contains("آب") && (t.contains("امروز") || t.contains("مصرف"))) || t.contains("وضعیت آب")
        val isWeight = t.contains("تحلیل وزن") || (t.contains("وزن") && (t.contains("پیشرفت") || t.contains("روند") || t.contains("چطور")))
        val isMove = (t.contains("قدم") || t.contains("ورزش") || t.contains("گام")) && (t.contains("امروز") || t.contains("وضعیت"))
        if (!isCalorie && !isMacro && !isWater && !isWeight && !isMove) return null
        val snap = snapshot(ir.taghziehoshmand.app.core.DayUtil.today())
        val footer = "\n\n✅ این پاسخ کاملاً آفلاین و از دادهٔ خودتان ساخته شد؛ هیچ داده‌ای ارسال نشد."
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
                append(snap.weightTrend?.let { "• روند اخیر: $it\n" } ?: "• هنوز وزنی ثبت نکرده‌اید؛ از تب «پیشرفت» وزن امروز را اضافه کنید\n")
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

    /** نتیجهٔ تخمین ابری غذا از عکس (نسخهٔ ۱.۱۰.۲) */
    data class PhotoEstimate(val foodName: String, val grams: Int, val note: String)

    /** نتیجهٔ تخمین ابری عکس — estimate=null یعنی انجام نشد و error دلیل فارسی را می‌گوید (نسخهٔ ۱.۱۰.۳) */
    data class PhotoEstimateResult(val estimate: PhotoEstimate?, val error: String?)

    /**
     * نسخهٔ ۱.۱۰.۳ — یافتهٔ بازبینی با تست واقعی سرویس‌ها:
     * سرویس پیش‌فرض رایگان مدلی با بینایی ندارد (پاسخ ۴۰۰ «This model does not support image input»
     * و سقف ۱۶هزار کاراکتری روی تیر رایگان) — پس ارسال تصویر به آن فقط خطای مبهم می‌دهد.
     * حالا: تصویر فقط به سرویس شخصیِ تنظیم‌شدهٔ کاربر فرستاده می‌شود؛ در نبود آن خطای واضح + راهنمای
     * سرویس‌های بینایی رایگان برمی‌گردد و مسیر محلی (PortionEstimator) فال‌بک است. بدون رضایت ابری هیچ داده‌ای ارسال نمی‌شود.
     */
    suspend fun estimatePhotoCloud(bitmap: android.graphics.Bitmap): PhotoEstimateResult {
        val settings = prefs.settingsFlow.first()
        if (settings.aiConsent != "online")
            return PhotoEstimateResult(null, "برای تخمین ابری، در «تنظیمات ← هوش مصنوعی» حالت «ابری + آفلاین خودکار» را انتخاب کنید")
        if (connectivity.online.first() != true)
            return PhotoEstimateResult(null, "اینترنت در دسترس نیست — تخمین محلی استفاده شد")
        if (!settings.ai.ready && prefs.apiKey().isBlank()) {
            val a = settings.ai
            val customSet = (a.baseUrl.isNotBlank() && a.baseUrl != ir.taghziehoshmand.app.data.prefs.AiConfig.DEFAULT_BASE_URL) ||
                (a.model.isNotBlank() && a.model != ir.taghziehoshmand.app.data.prefs.AiConfig.DEFAULT_MODEL)
            return PhotoEstimateResult(null, if (customSet)
                "سرویس انتخاب شده ولی «کلید API» ذخیره نشده است. کلید رایگان را بگیرید (Gemini: aistudio.google.com/apikey — GLM: z.ai بخش API Keys)، در «تنظیمات ← هوش مصنوعی» بگذارید و ذخیره کنید"
            else
                "سرویس پیش‌فرض فعلاً از تحلیل تصویر پشتیبانی نمی‌کند. در «تنظیمات ← هوش مصنوعی» یکی از دو پیش‌تنظیم آماده را لمس کنید: 🔵 Gemini گوگل یا 🟢 GLM زد‌آی — بعد فقط کلید رایگان را وارد کنید")
        }
        val cfg = cloudCfg()
        return kotlinx.coroutines.withTimeoutOrNull(45_000L) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val scale = minOf(512f / maxOf(bitmap.width, bitmap.height), 1f)
                    val w = maxOf((bitmap.width * scale).toInt(), 1)
                    val h = maxOf((bitmap.height * scale).toInt(), 1)
                    val small = android.graphics.Bitmap.createScaledBitmap(bitmap, w, h, true)
                    val baos = java.io.ByteArrayOutputStream()
                    small.compress(android.graphics.Bitmap.CompressFormat.JPEG, 70, baos)
                    val dataUrl = "data:image/jpeg;base64," +
                        android.util.Base64.encodeToString(baos.toByteArray(), android.util.Base64.NO_WRAP)
                    val prompt = "این عکس یک وعدهٔ غذایی کاربر است. غذای اصلی خوردنیِ قابل مشاهده را شناسایی کن و " +
                        "مقدار کل آن را با مقیاس بشقاب معمولی (حدود ۲۶ سانتی‌متر قطر) تخمین بزن. " +
                        "فقط و فقط JSON معتبر با این ساختار پاسخ بده و هیچ متن دیگری ننویس: " +
                        "{\"food\":\"نام غذا به فارسی\",\"grams\":عدد صحیح گرم کل,\"note\":\"یک جملهٔ کوتاه فارسی دربارهٔ مقدار\"}"
                    val reply = AiHttp.chat(
                        cfg.baseUrl, cfg.apiKey, cfg.model,
                        listOf(AiMsg("user", listOf(AiHttp.ImagePart(dataUrl), prompt))),
                        maxTokens = 300, temperature = 0.2
                    )
                    val s = reply.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
                    val i = s.indexOf('{')
                    val j = s.lastIndexOf('}')
                    if (i < 0 || j <= i)
                        return@runCatching PhotoEstimateResult(null, "پاسخ مدل قابل تفسیر نبود؛ سرویس انتخابی ممکن است از عکس پشتیبانی نکند")
                    val obj = org.json.JSONObject(s.substring(i, j + 1))
                    val grams = obj.optInt("grams", 0)
                    if (grams < 30 || grams > 2500)
                        return@runCatching PhotoEstimateResult(null, "مقدار تخمینی مدل نامعتبر بود؛ دوباره عکس بگیرید")
                    val name = obj.optString("food", "").trim()
                    if (name.isEmpty())
                        return@runCatching PhotoEstimateResult(null, "مدل نتوانست غذا را شناسایی کند؛ عکس نزدیک‌تر و روشن‌تر بگیرید")
                    PhotoEstimateResult(PhotoEstimate(name, grams, obj.optString("note", "").trim()), null)
                }.getOrElse {
                    PhotoEstimateResult(null, it.message?.takeIf { m -> m.isNotBlank() }
                        ?: "سرویس بینایی پاسخ نداد؛ دوباره امتحان کنید")
                }
            }
        } ?: PhotoEstimateResult(null, "پاسخ سرویس بینایی بیش از حد طول کشید؛ دوباره امتحان کنید")
    }

    /**
     * نسخهٔ ۱.۱۰.۴: تست سریع اتصال به سرویس شخصی کاربر از صفحهٔ تنظیمات — نتیجه به‌صورت متن فارسی.
     * فقط سرویسِ خودِ کاربر را می‌آزماید؛ اگر تنظیم نشده باشد پیام راهنما می‌دهد (سرویس پیش‌فرض را نمی‌کارد).
     */
    suspend fun pingService(): String {
        return try {
            val settings = prefs.settingsFlow.first()
            val a = settings.ai
            if (a.baseUrl.isBlank() || a.baseUrl == ir.taghziehoshmand.app.data.prefs.AiConfig.DEFAULT_BASE_URL || a.model.isBlank())
                return "⛔ ابتدا یکی از پیش‌تنظیم‌های Gemini یا GLM را انتخاب و ذخیره کنید"
            if (prefs.apiKey().isBlank())
                return "⛔ کلید API ذخیره نشده — کلید رایگان را در فیلد کلید بگذارید و ذخیره کنید"
            val cfg = a.copy(apiKey = prefs.apiKey())
            val reply = withContext(Dispatchers.IO) {
                AiHttp.chat(
                    cfg.baseUrl, cfg.apiKey, cfg.model,
                    listOf(AiMsg("user", "سلام — لطفاً فقط بنویس: اوکی")),
                    maxTokens = 10, temperature = 0.0
                )
            }
            "✅ اتصال برقرار است (${cfg.model}) — پاسخ: ${reply.take(40)}"
        } catch (e: Exception) {
            "⛔ ${e.message ?: "خطای نامشخص در اتصال"}"
        }
    }

    /** ارسال پیام کاربر و دریافت پاسخ — سوئیچ خودکار آنلاین/آفلاین بر اساس وضعیت اینترنت */
    suspend fun sendUserMessage(text: String, dayId: Long): String {
        chatDao.insert(ChatMsg(role = 0, text = text))
        val settings = prefs.settingsFlow.first()
        val snap = snapshot(dayId)
        // نسخهٔ ۱.۱۰.۱: سوال‌های آمادهٔ وضعیت → پاسخ قطعی آفلاین؛ در همهٔ حالت‌ها اولویت دارد و داده‌ای ارسال نمی‌شود
        offlineQuickAnswer(text)?.let {
            chatDao.insert(ChatMsg(role = 1, text = it))
            return it
        }
        // نسخهٔ ۱.۶.۱: درخواست میان‌وعده → پاسخ عددی «کالری باقی‌مانده + گزینه‌های واقعی»
        // از پایگاه دادهٔ داخلی؛ این مسیر قطعی است و در همهٔ حالت‌ها (آنلاین/آفلاین) اولویت دارد
        snackReply(text, snap)?.let {
            chatDao.insert(ChatMsg(role = 1, text = it))
            return it
        }
        val netUp = connectivity.now()
        val consented = settings.aiConsent == "online"
        val reply: String = when {
            // نسخهٔ ۱.۱۰: سرویس ابری فقط با رضایت صریح کاربر (رفع یافتهٔ بازبینی حریم خصوصی)
            !consented ->
                offlineReply(text, snap) + "\n\n📵 حالت «فقط آفلاین» فعال است؛ هیچ داده‌ای از گوشی خارج نمی‌شود. برای پاسخ ابری، در تنظیمات → هوش مصنوعی رضایت بدهید."

            // اینترنت قطع است → پاسخ فوری آفلاین، بدون انتظار برای تایم‌اوت شبکه
            !netUp ->
                offlineReply(text, snap) + "\n\n📶 اینترنت در دسترس نیست؛ پاسخ به‌صورت آفلاین (پایگاه دانش داخلی) داده شد. با وصل شدن اینترنت، پاسخ‌های ابری فعال می‌شوند."

            // آنلاین: سرویس ابری (کاربر یا پیش‌فرض رایگان) — در خطا فال‌بک آفلاین
            else -> try {
                chatViaApi(cloudCfg(), text, snap)
            } catch (e: Exception) {
                offlineReply(text, snap) + "\n\n⚠️ ${e.message?.take(180) ?: "سرویس ابری موقتاً در دسترس نبود"}\nدر همین حال پاسخ به‌صورت آفلاین داده شد."
            }
        }
        chatDao.insert(ChatMsg(role = 1, text = reply))
        // استخراج حافظه بلندمدت — بی‌صدا و موازی؛ خطا تأثیری روی پاسخ ندارد
        if (netUp && consented) {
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
            when {
                settings.aiConsent == "online" && connectivity.now() -> try {
                    val cfg = cloudCfg()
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

    /** نسخهٔ ۱.۱۰: پیکربندی ابری مؤثر — کلید API از Keystore (در اولویت) وگرنه پیش‌فرض رایگان */
    private suspend fun cloudCfg(): ir.taghziehoshmand.app.data.prefs.AiConfig {
        val cfg = prefs.settingsFlow.first().ai.effective()
        val vault = prefs.apiKey()
        return cfg.copy(apiKey = vault.ifBlank { cfg.apiKey })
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
        val cfg = cloudCfg()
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
        // نسخهٔ ۱.۸: «مدل هوشمند روی دستگاه» حذف شد؛ پاسخ آفلاین از متخصص داخلی
        // (پایگاه دانش + پایگاه دادهٔ ۳۳۹ غذایی) داده می‌شود.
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
        if (settings.aiConsent != "online") {
            // نسخهٔ ۱.۱۰: بدون رضایت ابری، عکس جایی فرستاده نمی‌شود
            val snap = snapshot(dayId)
            val expert = OfflineExpert { q -> foodDao.search(q).first() }
            val reply = "📵 تحلیل عکس ابری فقط در حالت «ابری + آفلاین خودکار» و با رضایت شما انجام می‌شود.\n\n" +
                "برای ثبت غذا بدون ارسال داده، از «📏 سنجش حجم با عکس» در «ثبت وعده» استفاده کنید — کاملاً آفلاین است و حجم تقریبی را تخمین می‌زند.\n\n" +
                expert.reply("وضعیت امروز", snap)
            chatDao.insert(ChatMsg(role = 1, text = reply))
            return reply
        }
        val snap = snapshot(dayId)
        val expert = OfflineExpert { q -> foodDao.search(q).first() }
        if (!settings.ai.ready && prefs.apiKey().isBlank()) {
            val reply = "تحلیل عکس به سرویس بینایی نیاز دارد (سرویس پیش‌فرض رایگان فقط متن را پشتیبانی می‌کند). در «تنظیمات → هوش مصنوعی» سرویس سازگار با OpenAI خود را وارد کنید؛ مثلاً OpenAI با مدل gpt-4o-mini یا OpenRouter با یک مدل بینایی.\n\n" +
                "تا آن زمان: از «📏 سنجش حجم با عکس» در ثبت وعده استفاده کنید (آفلاین)، یا نام غذا را جستجو و ثبت کنید.\n\n" + expert.reply("وضعیت امروز", snap)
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