package ir.taghziehoshmand.app.service

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.getSystemService
import ir.taghziehoshmand.app.MainActivity
import ir.taghziehoshmand.app.R
import ir.taghziehoshmand.app.TaghzieApp
import ir.taghziehoshmand.app.core.DayUtil
import ir.taghziehoshmand.app.core.Fa
import ir.taghziehoshmand.app.data.db.ReminderDao
import ir.taghziehoshmand.app.data.model.Reminder
import ir.taghziehoshmand.app.data.model.WaterLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** زمان‌بند یادآورها با AlarmManager */
class ReminderScheduler(private val context: Context, private val dao: ReminderDao) {

    private val alarm get() = context.getSystemService<AlarmManager>()!!

    suspend fun rescheduleAll() {
        val list = dao.enabled()
        list.forEach { scheduleNext(it) }
    }

    suspend fun schedule(reminder: Reminder) {
        val insertedId = dao.insert(reminder)
        scheduleNext(reminder.copy(id = insertedId))
    }

    fun cancel(reminderId: Long) {
        val pi = pendingIntent(reminderId)
        alarm.cancel(pi)
    }

    suspend fun update(reminder: Reminder) {
        dao.update(reminder)
        cancel(reminder.id)
        if (reminder.enabled) scheduleNext(reminder)
    }

    suspend fun delete(reminder: Reminder) {
        cancel(reminder.id)
        dao.delete(reminder.id)
    }

    /** زمان بعدی اجرای یادآور بر اساس ماسک روزها */
    fun nextTrigger(reminder: Reminder): Long {
        val now = LocalDateTime.now()
        val time = LocalTime.of(reminder.hour, reminder.minute)
        var day = LocalDate.now()
        if (now.toLocalTime().isAfter(time)) day = day.plusDays(1)
        repeat(8) {
            val bit = dayBit(day)
            if (reminder.daysMask and (1 shl bit) != 0) {
                val dt = day.atTime(time)
                if (dt.isAfter(now)) {
                    return dt.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                }
            }
            day = day.plusDays(1)
        }
        return now.plusHours(1).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    private fun scheduleNext(reminder: Reminder) {
        val trigger = nextTrigger(reminder)
        val pi = pendingIntent(reminder.id)
        val canExact = if (Build.VERSION.SDK_INT >= 31) alarm.canScheduleExactAlarms() else true
        if (canExact) alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
        else alarm.set(AlarmManager.RTC_WAKEUP, trigger, pi)
    }

    private fun pendingIntent(reminderId: Long): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).putExtra("reminder_id", reminderId)
        return PendingIntent.getBroadcast(
            context,
            reminderId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        /** بیت ۰ = شنبه ... بیت ۶ = جمعه */
        fun dayBit(d: LocalDate): Int = when (d.dayOfWeek) {
            DayOfWeek.SATURDAY -> 0
            DayOfWeek.SUNDAY -> 1
            DayOfWeek.MONDAY -> 2
            DayOfWeek.TUESDAY -> 3
            DayOfWeek.WEDNESDAY -> 4
            DayOfWeek.THURSDAY -> 5
            else -> 6
        }
    }
}

/** نمایش نوتیفیکیشن یادآور و زمان‌بندی اجرای بعدی */
class ReminderReceiver : BroadcastReceiver() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        val container = TaghzieApp.container(context)
        val pending = goAsync()
        scope.launch {
            try {
                // یادآور مستقیماً با شناسه از اینتنت پیدا می‌شود؛ حتی اگر آلارم با تأخیر (Doze) اجرا شود
                val reminderId = intent.getLongExtra("reminder_id", -1L)
                val byId = if (reminderId >= 0) container.reminderDao.byId(reminderId) else null
                if (byId != null && byId.enabled) {
                    notify(context, byId)
                } else if (byId == null) {
                    // فال‌بک دفاعی برای آلارم‌های بدون شناسه: پنجره ۲ دقیقه‌ای
                    val now = LocalDateTime.now()
                    val windowStart = now.minusMinutes(2).toLocalTime()
                    val nowTime = now.toLocalTime()
                    val matched = container.reminderDao.enabled().filter {
                        val t = LocalTime.of(it.hour, it.minute)
                        !t.isBefore(windowStart) && !t.isAfter(nowTime)
                    }
                    matched.forEach { notify(context, it) }
                }
                // زمان‌بندی مجدد برای اجرای بعدی
                container.reminders.rescheduleAll()
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun notify(context: Context, r: Reminder) {
        val container = TaghzieApp.container(context)
        val settings = runCatching { container.prefs.settingsFlow.first() }.getOrNull()
        val ramadanMode = settings?.ramadanMode ?: false
        val mealSlot = MealMotivationMessages.resolveMealSlot(
            type = r.type,
            title = r.title,
            hour = r.hour,
            ramadanMode = ramadanMode
        )

        if (mealSlot != null) {
            // نسخهٔ ۱.۱۳.۶ — رفع نوتیفیکیشن تکراری صبحانه/ناهار/شام: با روشن‌بودن «یادآور هوشمند
            // وعده» در تنظیمات، یادآور دیتابیسیِ همان وعده‌ها بی‌صدا رد می‌شود تا فقط یک
            // نوتیفیکیشن بیاید (قبلاً «وقت صبحانه» ساعت ۸ + یادآور هوشمند ~۸:۳۰ دو نوتیف مستقل
            // می‌فرستادند). یادآورهای سحری/افطاری مستقل از این قاعده می‌مانند.
            val smartOwnsMeals = settings?.smartMealReminder == true &&
                mealSlot in listOf(MealSlot.BREAKFAST, MealSlot.LUNCH, MealSlot.SNACK, MealSlot.DINNER)
            val mealType = when (mealSlot) {
                MealSlot.BREAKFAST -> 0
                MealSlot.LUNCH -> 1
                MealSlot.SNACK -> 3
                MealSlot.DINNER -> 2
                MealSlot.SUHOOR -> 10
                MealSlot.IFTAR -> 11
            }
            if (smartOwnsMeals) return
            // اگر همان وعده امروز ثبت شده، یادآوریِ ثبتِ تکراری معنی ندارد
            val logged = runCatching {
                container.mealDao.between(DayUtil.today(), DayUtil.today()).any { it.mealType == mealType }
            }.getOrDefault(false)
            if (logged) return
            val content = MealMotivationMessages.buildForContext(
                context = context,
                slot = mealSlot,
                customTitle = r.title,
                variantSeed = LocalDate.now().dayOfYear + r.id.toInt()
            )
            // شناسهٔ پایدار نوتیف (هم‌راستا با مسیر یادآور هوشمند ۸۸۳۱۰۰) — در صورت هم‌زمانیِ
            // دو مسیر، نوتیف دوم جایگزین اولی می‌شود به‌جای اینکه جداگانه بچیند
            MealMotivationMessages.showMealNotification(
                context = context,
                content = content,
                notifId = 883100 + mealType
            )
            return
        }

        val isWater = r.type == 1 || r.title.contains("آب")
        val isWeight = r.type == 2 || r.title.contains("وزن") || r.title.contains("سنجش")
        val body = when {
            isWater -> "یک لیوان آب بنوشید و در اپ ثبت کنید 💧"
            isWeight -> "زمان سنجش وزن است؛ با آرامش خودتان را وزن و ثبت کنید تا پیشرفت واقعی‌تان مشخص بماند ⚖️"
            else -> "یادآوری کالرو؛ مراقب تعادل و سلامت امروزت باش ✨"
        }
        val notifId = (System.currentTimeMillis() and 0x7fffffff).toInt()
        val navTarget = when {
            isWater -> "water"
            isWeight -> "progress"
            else -> ""
        }
        // ضربه روی نوتیفیکیشن → باز شدن اپ و انتقال مستقیم به بخش مربوطه
        val contentIntent = PendingIntent.getActivity(
            context,
            notifId,
            Intent(context, MainActivity::class.java).apply {
                putExtra("nav_target", navTarget)
                putExtra("nav_seq", System.currentTimeMillis())
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(context, TaghzieApp.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_logo)
            .setContentTitle(r.title.ifBlank { "کالرو" })
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        // دکمه ثبت سریع آب: یک لیوان بدون باز شدن اپ ثبت می‌شود
        if (isWater) {
            val addIntent = Intent(context, WaterQuickAddReceiver::class.java).putExtra("notif_id", notifId)
            val addPi = PendingIntent.getBroadcast(
                context, WaterQuickAddReceiver.ACTION_CODE, addIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "ثبت یک لیوان 💧", addPi)
        }
        val nm = context.getSystemService<NotificationManager>()
        try {
            nm?.notify(notifId, builder.build())
        } catch (_: SecurityException) {
        }
    }
}

/** ثبت سریع یک لیوان آب از دکمه نوتیفیکیشن — بدون باز شدن اپ */
class WaterQuickAddReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_CODE = 4242
        private const val OK_NOTIF_ID = 999001
    }

    override fun onReceive(context: Context, intent: Intent) {
        val container = TaghzieApp.container(context)
        val notifId = intent.getIntExtra("notif_id", -1)
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val today = DayUtil.today()
                val access = container.billing.currentAccessStatus(today)
                val nm = context.getSystemService<NotificationManager>()
                if (notifId != -1) nm?.cancel(notifId)
                if (!access.canLogFoodAndWater) {
                    val openPi = PendingIntent.getActivity(
                        context, 999002,
                        Intent(context, MainActivity::class.java).apply {
                            putExtra("nav_target", "water")
                            putExtra("nav_seq", System.currentTimeMillis())
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    val locked = NotificationCompat.Builder(context, TaghzieApp.CHANNEL_REMINDERS)
                        .setSmallIcon(R.drawable.ic_logo)
                        .setContentTitle("دوره تست ۲ روزه به پایان رسید 🔒")
                        .setContentText("برای ادامه ثبت آب و غذا ابتدا اشتراک نسخه پلاس را تهیه کنید.")
                        .setContentIntent(openPi)
                        .setTimeoutAfter(8000)
                        .setAutoCancel(true)
                        .build()
                    nm?.notify(OK_NOTIF_ID, locked)
                    return@launch
                }
                container.waterDao.insert(WaterLog(dayId = today, ml = 250))
                // ویجت صفحه اصلی هم فوری به‌روزرسانی شود
                runCatching { HomeWidgetProvider.updateAll(context) }
                val total = container.waterDao.totalMl(today).first()
                val goal = container.prefs.profileFlow.first()?.waterGoalMl ?: 2500
                val ok = NotificationCompat.Builder(context, TaghzieApp.CHANNEL_REMINDERS)
                    .setSmallIcon(R.drawable.ic_logo)
                    .setContentTitle("ثبت شد ✅")
                    .setContentText("یک لیوان آب (۲۵۰ میلی‌لیتر) ثبت شد — مجموع امروز: ${Fa.num(total)} از ${Fa.num(goal)} میلی‌لیتر")
                    .setTimeoutAfter(8000)
                    .setAutoCancel(true)
                    .build()
                nm?.notify(OK_NOTIF_ID, ok)
            } catch (_: Exception) {
            } finally {
                pending.finish()
            }
        }
    }
}

/** زمان‌بندی مجدد پس از ری‌استارت دستگاه */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val container = TaghzieApp.container(context)
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val s = container.prefs.settingsFlow.first()
                container.reminders.rescheduleAll()
                if (s.smartMealReminder) {
                    // یادآور هوشمند جایگزین دوره‌ای ثابت می‌شود (نسخهٔ ۱.۷)
                    PeriodicReminder.cancel(context)
                    SmartMealReminder.schedule(context)
                } else if (s.periodicReminder) {
                    // یادآور دوره‌ای هر ۲ ساعت هم بعد از بوت دوباره زمان‌بندی شود
                    PeriodicReminder.schedule(context)
                }
            } finally {
                pending.finish()
            }
        }
    }
}

/**
 * یادآور دوره‌ای هر ۲ ساعت (نسخه ۱.۵.۱):
 * نوتیفیکیشن «وقت ثبت غذا و آب» با AlarmManager تکرارشو — حتی وقتی اپ بسته است.
 * فقط بین ۸ صبح تا ۱۱ شب ارسال می‌شود تا شب‌ها مزاحم نباشد.
 */
class PeriodicReminderReceiver : BroadcastReceiver() {

    companion object {
        private const val NOTIF_ID = 999002
    }

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val hour = LocalTime.now().hour
                if (hour < 8 || hour >= 23) return@launch // سکوت شبانه
                // اگر کاربر قفل اپ دارد، نوتیفیکیشن محتوای خصوصی ندارد
                val tapIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val tapPi = PendingIntent.getActivity(
                    context, 888002, tapIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val nm = context.getSystemService<NotificationManager>()
                val notif = NotificationCompat.Builder(context, TaghzieApp.CHANNEL_REMINDERS)
                    .setSmallIcon(R.drawable.ic_logo)
                    .setContentTitle("یادآور کالرو ⏰")
                    .setContentText("دو ساعت گذشته است؛ غذا، آب یا ورزش امروز را ثبت کنید 💧")
                    .setAutoCancel(true)
                    .setContentIntent(tapPi)
                    .build()
                nm?.notify(NOTIF_ID, notif)
            } catch (_: Exception) {
            } finally {
                pending.finish()
            }
        }
    }
}

/** مدیریت زمان‌بندی یادآور دوره‌ای هر ۲ ساعت */
object PeriodicReminder {

    private const val REQUEST_CODE = 888001
    private val INTERVAL_MS = 2L * 60 * 60 * 1000

    private fun pendingIntent(context: Context): PendingIntent {
        val i = Intent(context, PeriodicReminderReceiver::class.java)
        return PendingIntent.getBroadcast(
            context, REQUEST_CODE, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun schedule(context: Context) {
        val alarm = context.getSystemService<AlarmManager>() ?: return
        val first = System.currentTimeMillis() + INTERVAL_MS
        alarm.setRepeating(AlarmManager.RTC_WAKEUP, first, INTERVAL_MS, pendingIntent(context))
    }

    fun cancel(context: Context) {
        val alarm = context.getSystemService<AlarmManager>() ?: return
        alarm.cancel(pendingIntent(context))
    }

    /** بر اساس سوئیچ تنظیمات، فعال یا غیرفعال می‌کند */
    fun apply(context: Context, enabled: Boolean) {
        if (enabled) schedule(context) else cancel(context)
    }
}

/**
 * یادآور هوشمند وعده‌ها (نسخهٔ ۱.۷):
 * به‌جای فاصلهٔ ثابت هر ۲ ساعت، ساعت‌های معمول صبحانه/ناهار/شام کاربر از تاریخچهٔ
 * ۱۴ روز گذشته یاد گرفته می‌شود (میانگین زمان واقعی ثبت هر وعده) و دقیقاً همان
 * ساعت‌ها نوتیفیکیشن می‌آید. اگر همان وعده امروز قبلاً ثبت شده باشد، با ادب حذف
 * می‌شود؛ دادهٔ ناکافی → ساعت‌های پیش‌فرض منطقی. پس از هر اجرا، روز بعد زمان‌بندی می‌شود.
 */
object SmartMealReminder {

    private const val BASE_CODE = 883001
    private const val LOOKBACK_DAYS = 14L
    private const val MIN_OCCURRENCES = 4

    /** وعده‌های اصلی که یادآور دارند: صبحانه، ناهار، شام، میان‌وعده */
    val MEALS = listOf(0, 1, 2, 3)

    private val NAMES = mapOf(0 to "صبحانه", 1 to "ناهار", 2 to "شام", 3 to "میان‌وعده")

    /** ساعت پیش‌فرض (دقیقه از نیمه‌شب) وقتی دادهٔ کافی برای یادگیری نیست */
    val DEFAULT_MINUTES = mapOf(
        0 to 8 * 60 + 30,
        1 to 13 * 60,
        3 to 16 * 60 + 30,
        2 to 20 * 60 + 15
    )

    private fun pendingIntent(context: Context, mealType: Int): PendingIntent {
        val i = Intent(context, SmartMealReminderReceiver::class.java).putExtra("meal_type", mealType)
        return PendingIntent.getBroadcast(
            context, BASE_CODE + mealType, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /**
     * یادگیری ساعت‌های وعده از تاریخچه — mealType → دقیقه از نیمه‌شب.
     * هر وعده فقط وقتی یاد گرفته می‌شود که دست‌کم ۴ ثبت در ۱۴ روز گذشته داشته باشد.
     */
    suspend fun learn(context: Context): Map<Int, Int> {
        val container = TaghzieApp.container(context)
        val today = DayUtil.today()
        val entries = runCatching {
            container.mealDao.between(today - LOOKBACK_DAYS + 1, today)
        }.getOrDefault(emptyList())
        val out = mutableMapOf<Int, Int>()
        for (type in MEALS) {
            val minutes = entries.filter { it.mealType == type }.map { e ->
                val lt = java.time.Instant.ofEpochMilli(e.createdAt)
                    .atZone(java.time.ZoneId.systemDefault()).toLocalTime()
                lt.hour * 60 + lt.minute
            }
            if (minutes.size >= MIN_OCCURRENCES) out[type] = minutes.sum() / minutes.size
        }
        return out
    }

    /** خلاصهٔ فارسی برای نمایش در تنظیمات — مثلا «صبحانه ≈ ۰۸:۲۵، ناهار ≈ ۱۳:۱۰، میان‌وعده ≈ ۱۶:۳۰، شام ≈ ۲۰:۰۰» */
    suspend fun summaryFa(context: Context): String {
        val learned = learn(context)
        return MEALS.mapNotNull { type ->
            val learnedFlag = learned.containsKey(type)
            val m = learned[type] ?: DEFAULT_MINUTES[type] ?: return@mapNotNull null
            val lbl = String.format(java.util.Locale.US, "%02d:%02d", m / 60, m % 60)
            "${NAMES[type]} ≈ ${Fa.num(lbl)}${if (learnedFlag) "" else " (پیش‌فرض)"}"
        }.joinToString("، ")
    }

    /** زمان‌بندی یک‌ضرب همهٔ وعده‌ها برای نزدیک‌ترین اجرا — پس از هر اجرا روز بعد دوباره زمان‌بندی می‌شود */
    suspend fun schedule(context: Context) {
        val alarm = context.getSystemService<AlarmManager>() ?: return
        val learned = learn(context)
        val now = LocalDateTime.now()
        for (type in MEALS) {
            val minutes = learned[type] ?: DEFAULT_MINUTES[type] ?: continue
            var trigger = now.toLocalDate().atTime(minutes / 60, minutes % 60)
            if (!trigger.isAfter(now)) trigger = trigger.plusDays(1)
            val millis = trigger.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            val pi = pendingIntent(context, type)
            val canExact = if (Build.VERSION.SDK_INT >= 31) alarm.canScheduleExactAlarms() else true
            if (canExact) alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
            else alarm.set(AlarmManager.RTC_WAKEUP, millis, pi)
        }
    }

    fun cancel(context: Context) {
        val alarm = context.getSystemService<AlarmManager>() ?: return
        for (type in MEALS) alarm.cancel(pendingIntent(context, type))
    }

    /** بر اساس سوئیچ تنظیمات — فعال‌شدن آن جایگزین یادآور ثابت هر ۲ ساعت می‌شود */
    suspend fun apply(context: Context, enabled: Boolean) {
        if (enabled) schedule(context) else cancel(context)
    }
}

/** اجرای یادآور هوشمند وعده — اگر همان وعده ثبت نشده باشد نوتیفیکیشن انگیزشی می‌آید و روز بعد زمان‌بندی می‌شود */
class SmartMealReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val container = TaghzieApp.container(context)
        val type = intent.getIntExtra("meal_type", -1)
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val hour = LocalTime.now().hour
                if (type in SmartMealReminder.MEALS && hour in 6..23) {
                    val today = DayUtil.today()
                    val logged = container.mealDao.between(today, today).any { it.mealType == type }
                    if (!logged) notifyMeal(context, type)
                }
                // زمان‌بندی اجرای بعدی (روز بعد) — با یادگیری تازه از آخرین ثبت‌ها
                runCatching { SmartMealReminder.schedule(context) }
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun notifyMeal(context: Context, type: Int) {
        val slot = when (type) {
            0 -> MealSlot.BREAKFAST
            1 -> MealSlot.LUNCH
            3 -> MealSlot.SNACK
            else -> MealSlot.DINNER
        }
        val content = MealMotivationMessages.buildForContext(
            context = context,
            slot = slot,
            variantSeed = LocalDate.now().dayOfYear + type * 7
        )
        MealMotivationMessages.showMealNotification(
            context = context,
            content = content,
            notifId = 883100 + type,
            titlePrefix = "یادآور هوشمند — "
        )
    }
}
