package ir.taghziehoshmand.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.content.getSystemService
import ir.taghziehoshmand.app.ai.AiEngine
import ir.taghziehoshmand.app.billing.BillingManager
import ir.taghziehoshmand.app.cloud.CloudBackupRepository
import ir.taghziehoshmand.app.data.db.AppDatabase
import ir.taghziehoshmand.app.data.prefs.UserPrefs
import ir.taghziehoshmand.app.data.repo.FoodCatalog
import ir.taghziehoshmand.app.export.ExportManager
import ir.taghziehoshmand.app.service.ReminderScheduler
import ir.taghziehoshmand.app.sync.HealthConnectSync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** کانتینر وابستگی‌ها (تزریق دستی) */
class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val db: AppDatabase by lazy { AppDatabase.build(context) }
    val prefs = UserPrefs(context)
    val catalog = FoodCatalog(context)

    val foodDao get() = db.foodDao()
    val mealDao get() = db.mealDao()
    val waterDao get() = db.waterDao()
    val exerciseDao get() = db.exerciseDao()
    val weightDao get() = db.weightDao()
    val photoDao get() = db.photoDao()
    val chatDao get() = db.chatDao()
    val planDao get() = db.planDao()
    val reminderDao get() = db.reminderDao()
    val stepDao get() = db.stepDao()

    /** نسخهٔ ۱.۱۰: چت هوشمند — ابری با رضایت صریح + فال‌بک خودکار آفلاین */
    val ai: AiEngine by lazy {
        AiEngine(
            context, prefs, connectivity, chatDao, mealDao, weightDao, exerciseDao, foodDao, waterDao, stepDao, reminderDao, reminders, appScope,
            onlineAiUnlocked = { billing.currentAccessStatus().hasOnlineAi }
        )
    }
    /** مشاهده‌گر زندهٔ اتصال اینترنت — سوئیچ خودکار ابری/آفلاین */
    val connectivity by lazy { ir.taghziehoshmand.app.core.ConnectivityObserver(context) }
    val export: ExportManager by lazy { ExportManager(context, db, prefs) }
    val healthConnect: HealthConnectSync by lazy { HealthConnectSync(context, db, prefs) }
    val reminders: ReminderScheduler by lazy { ReminderScheduler(context, reminderDao) }
    val cloudBackup: CloudBackupRepository by lazy { CloudBackupRepository(context, db, prefs) }
    val billing: BillingManager by lazy { BillingManager(context) }

    init {
        appScope.launch { runCatching { catalog.seedFoods(foodDao) } }
        appScope.launch { runCatching { reminders.rescheduleAll() } }
        appScope.launch { runCatching { billing.ensureTrialStarted() } }
        // نسخهٔ ۱.۱۰: مهاجرت کلید API متن‌باز قدیمی به Keystore
        appScope.launch { runCatching { prefs.migrateLegacyApiKey() } }
        // نسخهٔ ۱.۹: پاکسازی ردیف‌های عکس‌هایی که فایل‌شان دیگر روی گوشی نیست (پس از ریستور/انتقال دستگاه)
        appScope.launch {
            runCatching {
                photoDao.all().first().forEach { p ->
                    if (!java.io.File(p.filePath).exists()) photoDao.delete(p.id)
                }
            }
        }
    }
}

class TaghzieApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        createChannels()
        container = AppContainer(this)
        // به‌روزرسانی ویجت صفحه اصلی با داده‌های امروز هنگام باز شدن اپ
        container.appScope.launch {
            runCatching { ir.taghziehoshmand.app.service.HomeWidgetProvider.updateAll(this@TaghzieApp) }
        }
        // یادآورها پس از باز شدن اپ تضمین می‌شوند — هوشمند اگر فعال باشد جایگزین دوره‌ای ثابت (نسخهٔ ۱.۷)
        container.appScope.launch {
            runCatching {
                val s = container.prefs.settingsFlow.first()
                if (s.smartMealReminder) {
                    ir.taghziehoshmand.app.service.PeriodicReminder.cancel(this@TaghzieApp)
                    ir.taghziehoshmand.app.service.SmartMealReminder.schedule(this@TaghzieApp)
                } else if (s.periodicReminder) {
                    ir.taghziehoshmand.app.service.PeriodicReminder.schedule(this@TaghzieApp)
                }
                if (s.autoCloudBackup && container.connectivity.now()) {
                    container.cloudBackup.backupIfAutoDue()
                }
            }
        }
    }

    private fun createChannels() {
        val nm = getSystemService<NotificationManager>() ?: return
        val ch = NotificationChannel(
            CHANNEL_REMINDERS,
            getString(ir.taghziehoshmand.app.R.string.channel_reminders),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = getString(ir.taghziehoshmand.app.R.string.channel_reminders_desc)
        }
        nm.createNotificationChannel(ch)
    }

    companion object {
        const val CHANNEL_REMINDERS = "reminders"

        fun container(context: Context): AppContainer =
            (context.applicationContext as TaghzieApp).container
    }
}
