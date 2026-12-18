package ir.taghziehoshmand.app.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.getSystemService
import ir.taghziehoshmand.app.MainActivity
import ir.taghziehoshmand.app.R
import ir.taghziehoshmand.app.TaghzieApp
import ir.taghziehoshmand.app.core.DayUtil
import ir.taghziehoshmand.app.core.Fa
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import kotlin.math.abs

/** نوع وعده برای انتخاب پیام‌های انگیزشی متناسب با زمان و عنوان */
enum class MealSlot(val labelFa: String, val emoji: String) {
    BREAKFAST("صبحانه", "☀️"),
    LUNCH("ناهار", "🍽"),
    SNACK("میان‌وعده", "🥗"),
    DINNER("شام", "🌙"),
    SUHOOR("سحری", "🌌"),
    IFTAR("افطار", "🕌")
}

data class MealNotificationContent(
    val title: String,
    val body: String,
    val slot: MealSlot
)

/**
 * موتور پیام‌های انگیزشی برای تایم‌های غذا خوردن:
 * متناسب با وعده (صبحانه، ناهار، میان‌وعده، شام، سحری، افطار)، نام کاربر،
 * کالری باقی‌مانده روز و هدف وزن ایده‌آل پیام‌های گرم و متنوع تولید می‌کند.
 */
object MealMotivationMessages {

    private val breakfastTitles = listOf(
        "صبح بخیر! وقت یک شروع پرانرژی ☀️",
        "صبحانه یعنی سوختِ تمرکز و حال خوب 🍳",
        "روزت رو با یک صبحانه متعادل بساز ✨",
        "انرژی صبحگاهی‌ت منتظر توئه 🌿"
    )

    private val breakfastQuotes = listOf(
        "یک صبحانه سرشار از پروتئین و فیبر، کل روزت رو پرانرژی و سیر نگه می‌داره. هر لقمه سالم یک پیروزی کوچیکه!",
        "شروع خوب یعنی نیمه راه! امروز هم به بدنت احترام بذار و با یک صبحانه مغذی روزت رو بساز.",
        "حذف نکردن صبحانه سوخت‌وساز بدنت رو بیدار می‌کنه و از هوس‌های عصرگاهی جلوگیری می‌کنه. نوش جانت!",
        "تخم‌مرغ، پنیر و سبزی یا اوتمیل؛ هر انتخاب سالمی که الان انجام بدی، شب از خودت ممنون می‌شی.",
        "امروز یک صفحه تازه است؛ با یک صبحانه متعادل و دو جرعه آب، بهترین نسخه خودت رو شروع کن.",
        "قرار نیست کامل باشی، همین که آگاهانه و با عشق برای سلامتیت وقت می‌ذاری فوق‌العاده‌ست."
    )

    private val lunchTitles = listOf(
        "وقت ناهار و تجدید قوای نیمه‌روز 🍽",
        "یه توقف کوتاه برای یک ناهار متعادل 🥗",
        "سوخت‌گیری هوشمندانه وسط روز ⚡",
        "وقت ناهاره؛ با آرامش و لذت غذا بخور 🌿"
    )

    private val lunchQuotes = listOf(
        "نصف بشقابت رو به سبزیجات رنگی بده و پروتئین رو فراموش نکن؛ ناهار متعادل یعنی عصرِ بدون خستگی!",
        "آروم‌تر غذا بخور و مزه هر لقمه رو حس کن؛ مغز حدود ۲۰ دقیقه زمان می‌خواد تا پیام سیری رو بشنوه.",
        "تو تا همین‌جای روز عالی پیش رفتی! با انتخاب یه ناهار خوشمزه و متعادل، مسیر سلامتیت رو ادامه بده.",
        "مراقبت از تغذیه یعنی دوست داشتنِ خودت. یه لیوان آب قبل ناهار و ثبت وعده توی اپ یادت نره.",
        "ناهار هوشمندانه انرژی کار و فکرت رو بالا می‌بره، بدون اینکه سنگین بشی. انتخاب امروزت چیه؟",
        "هر وعده سالم یک آجر برای ساختن بدنی قوی‌تر و سبک‌تره؛ با انگیزه ادامه بده!"
    )

    private val snackTitles = listOf(
        "وقت یک میان‌وعده سالم و خوشمزه 🥗",
        "انرژی‌ت رو با یه اسنک هوشمند شارژ کن 🍎",
        "فاصله بین وعده‌ها رو هوشمندانه پر کن ✨",
        "یه میان‌وعده سبک برای کنترل اشتها 🌰"
    )

    private val snackQuotes = listOf(
        "یک مشت آجیل، میوه تازه یا ماست یونانی جلوی گرسنگی شدید شب رو می‌گیره و قند خونت رو متعادل نگه می‌داره.",
        "میان‌پرده‌های ساده و طبیعی بهترین دوست هدف وزن تو هستن؛ هم انرژی می‌دن هم سبک نگهت می‌دارن.",
        "یه استراحت کوتاه بردار، یه لیوان آب یا دمنوش همراه با یه میان‌وعده سالم نوش جان کن.",
        "انتخاب‌های کوچیک وسط روز، تفاوت‌های بزرگ آخر هفته رو می‌سازن. تو عالی هستی!",
        "اگه الان گرسنه‌ای، به بدنت با یه خوراکی واقعی و مقوی پاداش بده؛ ثبتش هم فقط ۱۰ ثانیه طول می‌کشه."
    )

    private val dinnerTitles = listOf(
        "وقت شام سبک و آرامش شبانه 🌙",
        "روزت رو با یک شام هوشمند ببند ✨",
        "شام متعادل، خوابِ راحت‌تر و سبک‌تر 🌿",
        "به خودت برای امروز افتخار کن؛ وقت شامه 🍽"
    )

    private val dinnerQuotes = listOf(
        "یه شام سبک با پروتئین و سبزیجات، هم گوارشت رو راحت می‌کنه و هم کیفیت خوابت رو بالا می‌بره.",
        "امروز چطور پیش رفت؟ مهم نیست چقدر کامل بودی، هر ثبت صادقانه تو رو یک قدم به هدفت نزدیک‌تر می‌کنه.",
        "شام زودتر و سبک‌تر یعنی صبح فردا با انرژی بیشتر و احساس سبکی بیدار می‌شی. نوش جانت!",
        "به پایان یک روز دیگه نزدیک می‌شیم؛ با یه انتخاب آروم و متعادل، مزد زحمات امروزت رو تکمیل کن.",
        "یادت باشه استمرار از سخت‌گیری مهم‌تره. با لبخند شامت رو میل کن و در تغذیه هوشمند ثبتش کن.",
        "یه بشقاب ساده و گرم می‌تونه بهترین پایان برای یک روز پرانرژی باشه. مراقب خودت باش!"
    )

    private val suhoorTitles = listOf(
        "سحر بخیر! وقت یک سحری پرانرژی 🌌",
        "توشه آرامش و توان برای روزه امروز 🕌"
    )

    private val suhoorQuotes = listOf(
        "پروتئین، کربوهیدرات پیچیده و آب کافی در سحری، انرژی و طراوتت رو در طول روز حفظ می‌کنه.",
        "آرامش سحر بهترین زمان برای تغذیه آگاهانه است؛ وعده سحری رو با فیبر و پروتئین متعادل ببند."
    )

    private val iftarTitles = listOf(
        "افطار مبارک! با ملایمت روزه رو باز کن 🕌",
        "وقت افطار و تجدید انرژی با آرامش 🌙"
    )

    private val iftarQuotes = listOf(
        "با آب ولرم و خرما شروع کن و بعد از چند دقیقه استراحت، غذای اصلی رو سبک و متعادل میل کن.",
        "یک روز دیگه رو با اراده پشت سر گذاشتی؛ افطار رو آهسته و همراه با آبرسانی تدریجی نوش جان کن."
    )

    /** تشخیص وعده غذایی از روی نوع یادآور، عنوان و ساعت */
    fun resolveMealSlot(
        type: Int,
        title: String,
        hour: Int,
        ramadanMode: Boolean = false
    ): MealSlot? {
        val clean = title.trim()
        if (type == 1 || (type != 0 && type != 3 && clean.contains("آب"))) return null
        if (type == 2 || (type != 0 && type != 3 && (clean.contains("وزن") || clean.contains("سنجش")))) return null
        val looksLikeMeal = type == 0 || type == 3 ||
            clean.contains("صبحانه") || clean.contains("ناهار") || clean.contains("نهار") ||
            clean.contains("شام") || clean.contains("میان‌وعده") || clean.contains("میان وعده") ||
            clean.contains("عصرانه") || clean.contains("وعده") || clean.contains("غذا") ||
            clean.contains("سحر") || clean.contains("افطار")
        if (!looksLikeMeal) return null

        return when {
            clean.contains("سحر") -> MealSlot.SUHOOR
            clean.contains("افطار") -> MealSlot.IFTAR
            clean.contains("صبحانه") -> MealSlot.BREAKFAST
            clean.contains("ناهار") || clean.contains("نهار") -> MealSlot.LUNCH
            clean.contains("میان‌وعده") || clean.contains("میان وعده") || clean.contains("عصرانه") || type == 3 -> MealSlot.SNACK
            clean.contains("شام") -> MealSlot.DINNER
            ramadanMode && hour in 2..6 -> MealSlot.SUHOOR
            ramadanMode && hour in 17..20 -> MealSlot.IFTAR
            hour in 5..10 -> MealSlot.BREAKFAST
            hour in 11..15 -> MealSlot.LUNCH
            hour in 16..18 -> MealSlot.SNACK
            else -> MealSlot.DINNER
        }
    }

    /** ساخت متن عنوان و بدنه نوتیفیکیشن متناسب با پروفایل و وضعیت امروز */
    fun buildMealNotification(
        slot: MealSlot,
        customTitle: String? = null,
        userName: String? = null,
        kcalToday: Double = 0.0,
        targetKcal: Double = 0.0,
        goalWeightKg: Double = 0.0,
        currentWeightKg: Double = 0.0,
        showPersonalDetails: Boolean = true,
        motivational: Boolean = true,
        variantSeed: Int = LocalDate.now().dayOfYear
    ): MealNotificationContent {
        if (!motivational) {
            val simpleTitle = customTitle?.takeIf { it.isNotBlank() } ?: "وقت ${slot.labelFa} ${slot.emoji}"
            val simpleBody = when (slot) {
                MealSlot.BREAKFAST -> "وقت صبحانه است؛ یک وعده متعادل با پروتئین میل و ثبت کنید 🍳"
                MealSlot.LUNCH -> "وقت ناهار است؛ وعده امروزتان را در اپ ثبت کنید 🍽"
                MealSlot.SNACK -> "زمان میان‌وعده است؛ یک انتخاب سالم مثل میوه یا آجیل داشته باشید 🥗"
                MealSlot.DINNER -> "وقت شام است؛ یک وعده سبک و متعادل به خواب بهتر کمک می‌کند 🌙"
                MealSlot.SUHOOR -> "وقت سحری است؛ آب و پروتئین کافی را فراموش نکنید 🌌"
                MealSlot.IFTAR -> "وقت افطار است؛ با آرامش و تعادل روزه‌تان را باز کنید 🕌"
            }
            return MealNotificationContent(simpleTitle, simpleBody, slot)
        }

        val titles = when (slot) {
            MealSlot.BREAKFAST -> breakfastTitles
            MealSlot.LUNCH -> lunchTitles
            MealSlot.SNACK -> snackTitles
            MealSlot.DINNER -> dinnerTitles
            MealSlot.SUHOOR -> suhoorTitles
            MealSlot.IFTAR -> iftarTitles
        }
        val quotes = when (slot) {
            MealSlot.BREAKFAST -> breakfastQuotes
            MealSlot.LUNCH -> lunchQuotes
            MealSlot.SNACK -> snackQuotes
            MealSlot.DINNER -> dinnerQuotes
            MealSlot.SUHOOR -> suhoorQuotes
            MealSlot.IFTAR -> iftarQuotes
        }

        val idxT = abs(variantSeed + slot.ordinal) % titles.size
        val idxQ = abs(variantSeed * 3 + slot.ordinal * 2) % quotes.size

        val resolvedTitle = if (!customTitle.isNullOrBlank() && customTitle != "وقت وعده") {
            "$customTitle ${slot.emoji}"
        } else {
            titles[idxT]
        }

        val namePrefix = userName?.trim()?.takeIf { it.isNotBlank() && it != "کاربر" }
            ?.let { "${it} جان، " } ?: ""

        val baseQuote = quotes[idxQ]

        val contextLine = if (showPersonalDetails && targetKcal > 0) {
            val remaining = (targetKcal - kcalToday).toInt()
            when {
                remaining > 250 ->
                    "\n🔥 حدود ${Fa.num(remaining)} کیلوکالری از هدف امروزت باقی مونده — با خیال راحت و آگاهانه نوش جان کن."
                remaining in 1..250 ->
                    "\n🎯 خیلی به هدف کالری امروزت نزدیکی؛ یک انتخاب سبک و مغذی عالیه!"
                else ->
                    "\n💚 تعادل و تداوم از هر عددی مهم‌تره؛ با آرامش یک وعده سبک انتخاب کن."
            }
        } else if (showPersonalDetails && goalWeightKg > 0 && currentWeightKg > 0 && abs(currentWeightKg - goalWeightKg) >= 0.4) {
            "\n💪 یک قدم دیگه به سمت وزن هدف (${Fa.num(goalWeightKg)} کیلو) بردار."
        } else {
            ""
        }

        return MealNotificationContent(
            title = resolvedTitle,
            body = "$namePrefix$baseQuote$contextLine",
            slot = slot
        )
    }

    /** ساخت و ارسال فوری نوتیفیکیشن انگیزشی (هم برای آلارم هم برای پیش‌نمایش و تست) */
    suspend fun buildForContext(
        context: Context,
        slot: MealSlot,
        customTitle: String? = null,
        variantSeed: Int = LocalDate.now().dayOfYear
    ): MealNotificationContent {
        val container = TaghzieApp.container(context)
        val settings = runCatching { container.prefs.settingsFlow.first() }.getOrNull()
        val profile = runCatching { container.prefs.profileFlow.first() }.getOrNull()
        val hasPin = runCatching { container.prefs.pinFlow.first() != null }.getOrDefault(false)
        val todayKcal = runCatching { container.mealDao.kcalSum(DayUtil.today()).first() }.getOrDefault(0.0)
        val targets = profile?.targets()

        return buildMealNotification(
            slot = slot,
            customTitle = customTitle,
            userName = profile?.name,
            kcalToday = todayKcal,
            targetKcal = targets?.targetKcal ?: 0.0,
            goalWeightKg = profile?.goalWeightKg ?: 0.0,
            currentWeightKg = profile?.weightKg ?: 0.0,
            showPersonalDetails = !hasPin,
            motivational = settings?.motivationalMealNotifs ?: true,
            variantSeed = variantSeed
        )
    }

    /** ارسال فوری نوتیفیکیشن وعده با دکمه «ثبت وعده» و بازکردن مستقیم صفحه غذا */
    fun showMealNotification(
        context: Context,
        content: MealNotificationContent,
        notifId: Int = (System.currentTimeMillis() and 0x7fffffff).toInt(),
        titlePrefix: String = ""
    ) {
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            putExtra("nav_target", "food")
            putExtra("nav_seq", System.currentTimeMillis())
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val tapPi = PendingIntent.getActivity(
            context,
            notifId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val actionPi = PendingIntent.getActivity(
            context,
            notifId + 17,
            Intent(context, MainActivity::class.java).apply {
                putExtra("nav_target", "food")
                putExtra("nav_seq", System.currentTimeMillis() + 1L)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val fullTitle = if (titlePrefix.isNotBlank()) "$titlePrefix${content.title}" else content.title
        val notif = NotificationCompat.Builder(context, TaghzieApp.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_logo)
            .setContentTitle(fullTitle)
            .setContentText(content.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content.body))
            .setContentIntent(tapPi)
            .addAction(0, "ثبت ${content.slot.labelFa} 🍽", actionPi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        try {
            context.getSystemService<NotificationManager>()?.notify(notifId, notif)
        } catch (_: SecurityException) {
        }
    }
}
