package ir.taghziehoshmand.app.service

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.widget.RemoteViews
import androidx.core.content.getSystemService
import ir.taghziehoshmand.app.MainActivity
import ir.taghziehoshmand.app.R
import ir.taghziehoshmand.app.TaghzieApp
import ir.taghziehoshmand.app.core.DayUtil
import ir.taghziehoshmand.app.core.Fa
import ir.taghziehoshmand.app.core.SmartWaterGoal
import ir.taghziehoshmand.app.data.model.WaterLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * ویجت صفحه اصلی — نسخهٔ ۱.۷:
 * حلقهٔ پیشرفت آب (با هدف آبِ هوشمند) + حلقهٔ کالری + «بودجهٔ کالری باقی‌ماندهٔ امروز»
 * + دو دکمهٔ ثبت سریع: ＋ یک لیوان آب بدون باز کردن اپ، و 🍽 ثبت غذا (مستقیم صفحهٔ ثبت).
 * حلقه‌ها به‌صورت Bitmap رسم می‌شوند تا روی همهٔ لانچرها دقیق و یکنواخت باشند.
 * به‌روزرسانی: باز شدن اپ، ثبت آب، و هر ۳۰ دقیقه توسط سیستم.
 */
class HomeWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                appWidgetIds.forEach { render(context, manager, it) }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {

        private const val RING_TRACK_COLOR = 0x33FFFFFF
        private const val RING_WATER_COLOR = 0xFF00B4D8.toInt() // فیروزه‌ای سازمانی
        private const val RING_KCAL_COLOR = 0xFF10B981.toInt()  // سبز

        /** رندر یک نمونه ویجت با داده امروز */
        suspend fun render(context: Context, manager: AppWidgetManager, appWidgetId: Int) {
            val container = TaghzieApp.container(context)
            val today = DayUtil.today()

            val kcal = runCatching { container.mealDao.kcalSum(today).first() }.getOrDefault(0.0)
            val profile = runCatching { container.prefs.profileFlow.first() }.getOrNull()
            val target = runCatching { profile?.targets()?.targetKcal ?: 2000.0 }.getOrDefault(2000.0)
            val water = runCatching { container.waterDao.totalMl(today).first() }.getOrDefault(0)
            val burnedKcal = runCatching { container.exerciseDao.kcalSum(today).first() }.getOrDefault(0.0)
            val weightKg = runCatching {
                container.weightDao.latest()?.weightKg ?: profile?.weightKg ?: 0.0
            }.getOrDefault(0.0)
            // هدف آبِ هوشمند (نسخهٔ ۱.۶.۱) — همان فرمول صفحهٔ آب: وزن + ورزش امروز + گرمای فصل
            val waterGoal = runCatching {
                SmartWaterGoal.compute(
                    baseMl = profile?.waterGoalMl ?: 0,
                    weightKg = weightKg,
                    exerciseKcal = burnedKcal,
                    month = LocalDate.now().monthValue
                ).totalMl
            }.getOrDefault(2500)

            // بودجهٔ کالری باقی‌مانده — مثبت: مانده؛ صفر/منفی: هدف امروز کامل شد
            val remaining = target - kcal
            val kcalPct = ((kcal / target.coerceAtLeast(1.0)) * 100).toInt().coerceIn(0, 100)
            val waterPct = ((water.toDouble() / waterGoal.coerceAtLeast(1)) * 100).toInt().coerceIn(0, 100)
            val access = runCatching { container.billing.currentAccessStatus(today) }.getOrNull()
            val canLog = access?.canLogFoodAndWater ?: true
            val budgetFa = if (!canLog) {
                "🔒 مهلت ۲ روزه تمام شد • خرید اشتراک"
            } else if (remaining > 1.0) {
                "بودجهٔ کالری: ${Fa.kcal(remaining)} باقی‌مانده"
            } else {
                "بودجهٔ کالری امروز کامل شد ✅"
            }

            val views = RemoteViews(context.packageName, R.layout.widget_home).apply {
                // حلقه‌های پیشرفت — رسم Bitmap با کمان درصد از بالای حلقه
                setImageViewBitmap(R.id.widget_water_ring, ringBitmap(context, waterPct / 100.0, RING_WATER_COLOR))
                setImageViewBitmap(R.id.widget_kcal_ring, ringBitmap(context, kcalPct / 100.0, RING_KCAL_COLOR))
                setTextViewText(R.id.widget_water_ring_text, "${Fa.num(waterPct)}٪")
                setTextViewText(R.id.widget_kcal_ring_text, "${Fa.num(kcalPct)}٪")
                setTextViewText(R.id.widget_title, "تغذیه هوشمند")
                setTextViewText(
                    R.id.widget_water,
                    if (canLog) "آب: ${Fa.num(water)} از ${Fa.num(waterGoal)} میلی‌لیتر"
                    else "🔒 ثبت آب قفل شده • نیازمند اشتراک"
                )
                setTextViewText(R.id.widget_kcal, budgetFa)
                // دکمهٔ ثبت سریع آب — در دوره فعال یک لیوان اضافه می‌کند و پس از انقضا اپ را باز می‌کند
                val addPi = if (canLog) {
                    PendingIntent.getBroadcast(
                        context, 777001, Intent(context, WidgetWaterReceiver::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                } else {
                    PendingIntent.getActivity(
                        context, 777001,
                        Intent(context, MainActivity::class.java).apply {
                            putExtra("nav_target", "water")
                            putExtra("nav_seq", System.currentTimeMillis())
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                }
                setOnClickPendingIntent(R.id.widget_water_add, addPi)
                // دکمهٔ ثبت غذا → باز شدن اپ مستقیم روی صفحهٔ ثبت غذا
                val foodPi = PendingIntent.getActivity(
                    context, 777003,
                    Intent(context, MainActivity::class.java).apply {
                        putExtra("nav_target", "food")
                        putExtra("nav_seq", System.currentTimeMillis())
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                setOnClickPendingIntent(R.id.widget_food_add, foodPi)
                // کلیک روی بدنه ویجت → باز شدن اپ
                val appPi = PendingIntent.getActivity(
                    context, 777002, Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                setOnClickPendingIntent(R.id.widget_root, appPi)
            }
            runCatching { manager.updateAppWidget(appWidgetId, views) }
        }

        /** رسم حلقهٔ پیشرفت — زمینهٔ کامل + کمان درصد با نوک گرد، شروع از بالای حلقه */
        private fun ringBitmap(context: Context, progress: Double, arcColor: Int): Bitmap {
            val d = context.resources.displayMetrics.density
            val size = (56 * d).toInt().coerceIn(48, 256)
            val stroke = 7 * d
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val rect = RectF(stroke, stroke, size - stroke, size - stroke)
            val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke
                color = RING_TRACK_COLOR
                strokeCap = Paint.Cap.ROUND
            }
            val prog = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke
                color = arcColor
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawArc(rect, 0f, 360f, false, track)
            val sweep = (360.0 * progress.coerceIn(0.0, 1.0)).toFloat()
            if (sweep >= 2f) canvas.drawArc(rect, -90f, sweep, false, prog)
            return bmp
        }

        /** به‌روزرسانی همه نمونه‌های ویجت روی صفحه اصلی — از داخل اپ صدا زده می‌شود */
        fun updateAll(context: Context) {
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                val manager = context.getSystemService<AppWidgetManager>() ?: return@launch
                val ids = manager.getAppWidgetIds(ComponentName(context, HomeWidgetProvider::class.java))
                ids.forEach { runCatching { render(context, manager, it) } }
            }
        }
    }
}

/** دکمه «＋» ویجت: ثبت یک لیوان آب و به‌روزرسانی فوری ویجت */
class WidgetWaterReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val container = TaghzieApp.container(context)
                val today = DayUtil.today()
                val access = container.billing.currentAccessStatus(today)
                if (access.canLogFoodAndWater) {
                    container.waterDao.insert(WaterLog(dayId = today, ml = 250))
                } else {
                    context.startActivity(
                        Intent(context, MainActivity::class.java).apply {
                            putExtra("nav_target", "water")
                            putExtra("nav_seq", System.currentTimeMillis())
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        }
                    )
                }
                val manager = context.getSystemService<AppWidgetManager>()
                if (manager != null) {
                    val ids = manager.getAppWidgetIds(ComponentName(context, HomeWidgetProvider::class.java))
                    ids.forEach { runCatching { HomeWidgetProvider.render(context, manager, it) } }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
