package ir.taghziehoshmand.app.ui.screens.progress

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import ir.taghziehoshmand.app.TaghzieApp
import ir.taghziehoshmand.app.core.DayUtil
import ir.taghziehoshmand.app.core.Fa
import ir.taghziehoshmand.app.core.HealthCalc
import ir.taghziehoshmand.app.core.JalaliDate
import ir.taghziehoshmand.app.core.WeightModel
import ir.taghziehoshmand.app.data.model.MealType
import ir.taghziehoshmand.app.ui.Routes
import ir.taghziehoshmand.app.ui.components.BarChart
import ir.taghziehoshmand.app.ui.components.ForecastChart
import ir.taghziehoshmand.app.ui.components.ForecastPoint
import ir.taghziehoshmand.app.ui.components.LineChart
import ir.taghziehoshmand.app.ui.components.MintWashBackground
import ir.taghziehoshmand.app.ui.components.RingProgress
import ir.taghziehoshmand.app.ui.components.SproutMascot
import ir.taghziehoshmand.app.ui.theme.Emerald
import ir.taghziehoshmand.app.ui.theme.EmeraldBright
import ir.taghziehoshmand.app.ui.theme.EmeraldDeep
import ir.taghziehoshmand.app.ui.theme.EmeraldSoft
import ir.taghziehoshmand.app.ui.theme.Green
import ir.taghziehoshmand.app.ui.theme.Teal
import kotlinx.coroutines.launch

/** صفحه پیشرفت، گزارش هفتگی و تحلیل روند — مطابق طراحی مرجع ۲ */
@Composable
fun ProgressScreen(nav: NavHostController) {
    val container = TaghzieApp.container(LocalContext.current)
    val today = DayUtil.today()

    var rangeDays by remember { mutableIntStateOf(30) }
    val from = today - rangeDays + 1

    val profile by container.prefs.profileFlow.collectAsState(initial = null)
    val weights by container.weightDao.since(from).collectAsState(initial = emptyList())
    val dayTotals by container.mealDao.dayTotals(from, today).collectAsState(initial = emptyList())
    val recentMeals by container.mealDao.byDay(today).collectAsState(initial = emptyList())
    val waterToday by container.waterDao.totalMl(today).collectAsState(initial = 0)
    val stepsToday by container.stepDao.forDay(today).collectAsState(initial = null)
    val exerciseKcal by container.exerciseDao.kcalSum(today).collectAsState(initial = 0.0)

    val targetKcal = profile?.targets()?.targetKcal ?: 2000.0
    val weightPoints = weights.map { it.weightKg.toFloat() }
    val weightLabels = weights.map { JalaliDate.short(DayUtil.date(it.dayId)) }
    val weightDiff = if (weights.size >= 2) weights.last().weightKg - weights.first().weightKg else null

    val avgKcal = if (dayTotals.isNotEmpty()) dayTotals.map { it.kcal }.average() else 0.0
    val successfulDays = dayTotals.count { kotlin.math.abs(it.kcal - targetKcal) <= targetKcal * 0.12 }

    // موتور تطبیقی وزن
    val scope = rememberCoroutineScope()
    var targetUpdated by remember { mutableStateOf(false) }
    val weightSamples = remember(weights) { weights.map { WeightModel.Sample(it.dayId, it.weightKg) } }
    val trend = remember(weightSamples) { WeightModel.regression(weightSamples) }
    val forecast = remember(weightSamples) { WeightModel.forecast(weightSamples) }
    val adaptive = remember(weights, dayTotals) {
        val span = if (weights.isNotEmpty()) (today - weights.minOf { it.dayId }).toInt() else 0
        val fTdee = profile?.targets()?.tdee ?: 0.0
        WeightModel.adaptiveTdee(if (dayTotals.isNotEmpty()) dayTotals.map { it.kcal }.average() else 0.0, trend, fTdee, span)
    }
    val forecastHorizonDays = listOf(7, 14, 21, 30)
    val fcHistory = remember(weights) {
        weights.map { ForecastPoint(it.weightKg.toFloat(), JalaliDate.short(DayUtil.date(it.dayId))) }
    }
    val forecastPts = remember(forecast) {
        forecast?.let { fc ->
            val last = weights.lastOrNull()?.dayId ?: today
            forecastHorizonDays.map { d ->
                ForecastPoint(
                    weight = fc.predictedKg(d).toFloat(),
                    label = JalaliDate.short(DayUtil.date(last + d))
                )
            }
        } ?: emptyList()
    }
    val bandLo = remember(forecast) { forecastHorizonDays.map { (forecast?.bandKg(it)?.let { b -> (forecast!!.predictedKg(it) - b).toFloat() } ?: 0f) } }
    val bandHi = remember(forecast) { forecastHorizonDays.map { (forecast?.bandKg(it)?.let { b -> (forecast!!.predictedKg(it) + b).toFloat() } ?: 0f) } }
    val goalWeightF = profile?.goalWeightKg?.takeIf { it > 0 }?.toFloat()
    val goalEta = forecast?.let { fc ->
        val p = profile
        if (p != null && p.goalWeightKg > 0) fc.daysToGoal(p.goalWeightKg, p.goal == ir.taghziehoshmand.app.core.Goal.LOSE) else null
    }

    // نمودار کالری ۷ روز اخیر
    val weekFrom = today - 6
    val weekTotals = dayTotals.filter { it.dayId >= weekFrom }
    val weekBars = (0..6).map { i ->
        val d = weekFrom + i
        weekTotals.firstOrNull { it.dayId == d }?.kcal?.toFloat() ?: 0f
    }
    val weekAvg = weekTotals.takeIf { it.isNotEmpty() }?.map { it.kcal }?.average() ?: avgKcal
    val weekLabels = (0..6).map { i ->
        val d = DayUtil.date(weekFrom + i)
        listOf("شنبه", "یکشنبه", "دوشنبه", "سه‌شنبه", "چهارشنبه", "پنجشنبه", "جمعه")[JalaliDate.weekDayIndex(d)]
    }
    val weekShortLabels = (0..6).map { i ->
        val d = DayUtil.date(weekFrom + i)
        listOf("ش", "ی", "د", "س", "چ", "پ", "ج")[JalaliDate.weekDayIndex(d)]
    }

    val stepGoal = (profile?.stepGoal ?: 10000).coerceAtLeast(1)
    val steps = stepsToday ?: 0
    val stepPct = ((steps * 100f) / stepGoal).toInt().coerceIn(0, 100)

    val waterGoal = (profile?.waterGoalMl ?: 2500).coerceAtLeast(1)
    val waterPct = ((waterToday * 100f) / waterGoal).toInt().coerceIn(0, 100)

    val curW = profile?.weightKg ?: 0.0
    val goalW = profile?.goalWeightKg ?: curW
    val weightGoalPct = if (curW > 0 && goalW > 0) {
        val ratio = 1f - (kotlin.math.abs(curW - goalW) / curW.coerceAtLeast(1.0)).toFloat() * 4f
        (ratio * 100f).toInt().coerceIn(15, 100)
    } else 0

    MintWashBackground {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(10.dp))

            // هدر تمیز بالای صفحه مطابق تصویر ۲
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Eco, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "گزارش و تحلیل",
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "همراه هوشمند سبک زندگی سالم",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.5.sp
                    )
                }
                Spacer(Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 2.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                ) {
                    Box(
                        Modifier
                            .size(44.dp)
                            .minimumInteractiveComponentSize()
                            .clickable { nav.navigate("reminders") },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.NotificationsNone, "یادآورها", tint = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // عنوان گزارش هفتگی
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.CalendarMonth, contentDescription = null, tint = Emerald, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "گزارش هفتگی",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            Spacer(Modifier.height(8.dp))

            // کارت نمودار منحنی کالری هفتگی با گرادیان سبز (مطابق تصویر ۲)
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "میانگین کالری دریافتی",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "میانگین ۷ روز اخیر",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                Fa.kcal(weekAvg),
                                fontSize = 24.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "kcal",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 3.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    val hasWeekCurve = weekBars.count { it > 0f } >= 2
                    if (hasWeekCurve) {
                        LineChart(
                            points = weekBars,
                            labels = weekShortLabels,
                            lineColor = EmeraldBright,
                            highlightPeak = true,
                            unitSuffix = " kcal",
                            modifier = Modifier.fillMaxWidth().height(180.dp)
                        )
                    } else {
                        BarChart(
                            values = weekBars,
                            labels = weekShortLabels,
                            barColor = EmeraldBright,
                            goal = targetKcal.toFloat(),
                            modifier = Modifier.fillMaxWidth().height(165.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // سه کارت حلقه پیشرفت دایره‌ای (هدف وزنی / مصرف آب / قدم‌ها — مطابق تصویر ۲)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                MiniGoalRingCard(
                    title = "هدف وزنی",
                    percent = weightGoalPct,
                    icon = Icons.Filled.MonitorWeight,
                    footer = if (profile?.goalWeightKg != null && profile!!.goalWeightKg > 0) "هدف ${Fa.weight(profile!!.goalWeightKg)}" else "در مسیر هدف",
                    showCheck = true,
                    modifier = Modifier.weight(1f),
                    onClick = { nav.navigate("idealWeight") }
                )
                MiniGoalRingCard(
                    title = "مصرف آب",
                    percent = waterPct,
                    icon = Icons.Filled.WaterDrop,
                    footer = "${Fa.d(waterToday / 1000.0, 1)} / ${Fa.d(waterGoal / 1000.0, 1)} لیتر",
                    modifier = Modifier.weight(1f),
                    onClick = { nav.navigate("water") }
                )
                MiniGoalRingCard(
                    title = "قدم‌ها",
                    percent = stepPct,
                    icon = Icons.AutoMirrored.Filled.DirectionsRun,
                    footer = "${Fa.num(steps)} / ${Fa.num(stepGoal)}",
                    modifier = Modifier.weight(1f),
                    onClick = { nav.navigate("exercise") }
                )
            }

            Spacer(Modifier.height(16.dp))

            // کارت وعده‌های اخیر (مطابق تصویر ۲)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Schedule, contentDescription = null, tint = Emerald, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "وعده‌های اخیر",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            Spacer(Modifier.height(8.dp))
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    if (recentMeals.isEmpty()) {
                        Text(
                            "هنوز وعده‌ای برای امروز ثبت نشده است.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    } else {
                        recentMeals.take(3).forEachIndexed { idx, m ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { nav.navigate(Routes.FOOD) }
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        when (m.mealType) {
                                            MealType.BREAKFAST -> "🥣"
                                            MealType.LUNCH -> "🥗"
                                            MealType.DINNER -> "🍲"
                                            else -> "🍇"
                                        },
                                        fontSize = 22.sp
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        MealType.names.getOrElse(m.mealType) { "وعده" },
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        m.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        Fa.kcal(m.kcal),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text("kcal", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (idx < recentMeals.take(3).lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { nav.navigate(Routes.FOOD) }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("مشاهده همه وعده‌ها", color = MaterialTheme.colorScheme.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // بنر انگیزشی با کاراکتر جوانه (مطابق تصویر ۲ در حالت روشن و تیره)
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SproutMascot()
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (successfulDays >= 2) "امروز عالی بودی! ✨" else "در مسیر سلامتی هستی! ✨",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.5.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "ادامه بده، نتایج فوق‌العاده در انتظارته",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                        Spacer(Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primary)
                                .clickable { nav.navigate("idealWeight") }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text("تنظیم هدف وزن 🎯", color = MaterialTheme.colorScheme.onPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // کارت روند وزن
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "روند وزن (کیلوگرم)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            listOf(7, 30, 90).forEach { r ->
                                val sel = rangeDays == r
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (sel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable { rangeDays = r }
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        "${Fa.num(r)} روز",
                                        fontSize = 11.sp,
                                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                        color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    LineChart(
                        points = weightPoints,
                        labels = weightLabels,
                        lineColor = EmeraldBright,
                        modifier = Modifier.fillMaxWidth().height(185.dp),
                        unitSuffix = " کیلو"
                    )
                }
            }

            // پیش‌بینی وزن آینده
            if (forecast != null && forecastPts.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("پیش‌بینی وزن آینده", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "خط‌چین = مسیر پیش‌بینی با ادامه روند فعلی؛ ناحیه کم‌رنگ = بازه اطمینان",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        ForecastChart(
                            history = fcHistory,
                            forecast = forecastPts,
                            bandLo = bandLo,
                            bandHi = bandHi,
                            goalWeight = goalWeightF,
                            modifier = Modifier.fillMaxWidth().height(195.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "پیش‌بینی ۳۰ روز آینده: حدود ${Fa.weight(forecast.predictedKg(30))} ± ${Fa.weight(forecast.bandKg(30))} کیلوگرم",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Emerald,
                            fontWeight = FontWeight.Bold
                        )
                        goalEta?.let { d ->
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "با ادامه این روند، حدود ${Fa.num(d)} روز دیگر به وزن هدف (${Fa.weight(profile?.goalWeightKg ?: 0.0)} کیلوگرم) می‌رسید 🎯",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (trend != null) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                WeightModel.trendText(trend),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // هدف کالری تطبیقی
            if (adaptive != null) {
                Spacer(Modifier.height(12.dp))
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "⚡ هدف کالری تطبیقی",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(
                                Modifier
                                    .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text("اعتماد ${Fa.num((adaptive.confidence * 100).toInt())}٪", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "بر اساس دریافت واقعی کالری و روند وزن شما، مصرف انرژی روزانه بدنتان حدود ${Fa.kcal(adaptive.tdee)} کیلوکالری برآورد می‌شود (فرمول اولیه: ${Fa.kcal(adaptive.formulaTdee)}).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        val diff = kotlin.math.abs(adaptive.tdee - targetKcal)
                        if (diff > 40 && profile != null && !targetUpdated) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.primary)
                                    .clickable {
                                        val p = profile!!
                                        scope.launch {
                                            val (pr, cb, ft) = HealthCalc.macros(adaptive.tdee, p.weightKg, p.goal)
                                            container.prefs.saveProfile(
                                                p.copy(targetKcal = adaptive.tdee, proteinG = pr, carbG = cb, fatG = ft)
                                            )
                                            targetUpdated = true
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "به‌روزرسانی هدف کالری به ${Fa.kcal(adaptive.tdee)}",
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else if (targetUpdated) {
                            Text("هدف کالری با موتور تطبیقی همگام شد ✅", style = MaterialTheme.typography.bodySmall, color = Green)
                        } else {
                            Text("هدف فعلی با برآورد واقعی بدن هم‌خوانی دارد ✅", style = MaterialTheme.typography.bodySmall, color = Green)
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // سه کارت آمار
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard(
                    title = "میانگین کالری",
                    value = Fa.kcal(avgKcal),
                    unit = "کیلوکالری",
                    emoji = "🔥",
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    title = if (weightDiff == null) "تغییر وزن" else if (weightDiff < 0) "کاهش وزن" else "افزایش وزن",
                    value = if (weightDiff == null) "—" else Fa.weight(kotlin.math.abs(weightDiff)),
                    unit = "کیلوگرم",
                    emoji = "⚖️",
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    title = "روزهای موفق",
                    value = "${Fa.num(successfulDays)} از ${Fa.num(dayTotals.size)}",
                    unit = "روز در هدف",
                    emoji = "✅",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(12.dp))

            // نمودار میله‌ای ۷ روز اخیر
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("کالری مصرفی ۷ روز اخیر", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(10.dp))
                    BarChart(
                        values = weekBars,
                        labels = weekShortLabels,
                        goal = targetKcal.toFloat(),
                        barColor = EmeraldBright,
                        modifier = Modifier.fillMaxWidth().height(165.dp)
                    )
                }
            }

            Spacer(Modifier.height(22.dp))
        }
    }
}

@Composable
private fun MiniGoalRingCard(
    title: String,
    percent: Int,
    icon: ImageVector,
    footer: String,
    modifier: Modifier = Modifier,
    showCheck: Boolean = false,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable { onClick() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            RingProgress(
                progress = (percent / 100f).coerceIn(0f, 1f),
                modifier = Modifier.size(64.dp),
                strokeWidth = 6.dp,
                gradientColors = listOf(Color(0xFF86EFAC), EmeraldBright, Teal),
                trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Text("${Fa.num(percent)}٪", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                title,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                if (showCheck) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = EmeraldBright, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(3.dp))
                }
                Text(
                    footer,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        }
    }
}

@Composable
private fun StatCard(title: String, value: String, unit: String, emoji: String, modifier: Modifier = Modifier) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier.heightIn(min = 114.dp)
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Text(emoji, fontSize = 20.sp)
            Spacer(Modifier.height(2.dp))
            Text(
                value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                unit,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
