package ir.taghziehoshmand.app.ui.screens.water

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import ir.taghziehoshmand.app.TaghzieApp
import ir.taghziehoshmand.app.billing.AiAccessStatus
import ir.taghziehoshmand.app.core.DayUtil
import ir.taghziehoshmand.app.core.Fa
import ir.taghziehoshmand.app.core.JalaliDate
import ir.taghziehoshmand.app.core.SmartWaterGoal
import ir.taghziehoshmand.app.data.model.WaterLog
import ir.taghziehoshmand.app.ui.components.CurvedHeader
import ir.taghziehoshmand.app.ui.components.EmptyState
import ir.taghziehoshmand.app.ui.components.TrialExpiredPaywallGate
import ir.taghziehoshmand.app.ui.components.WaterWaveOrb
import ir.taghziehoshmand.app.ui.theme.Amber
import ir.taghziehoshmand.app.ui.theme.BlueWater
import ir.taghziehoshmand.app.ui.theme.Teal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** پیگیری مصرف آب روزانه — با هدف آبِ هوشمند (نسخهٔ ۱.۶.۱) */
@Composable
fun WaterScreen(nav: NavHostController) {
    val container = TaghzieApp.container(LocalContext.current)
    val scope = rememberCoroutineScope()
    val today = DayUtil.today()

    val accessStatus by container.billing.accessStatusFlow(today).collectAsState(initial = AiAccessStatus())
    if (!accessStatus.canLogFoodAndWater) {
        TrialExpiredPaywallGate(
            headerTitle = "مصرف آب",
            featureName = "ثبت مصرف آب",
            showBack = true,
            onBack = {
                if (!nav.popBackStack()) {
                    nav.navigate(ir.taghziehoshmand.app.ui.Routes.HOME) {
                        popUpTo(0) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }
        )
        return
    }

    val logs by container.waterDao.byDay(today).collectAsState(initial = emptyList())
    val totalMl by container.waterDao.totalMl(today).collectAsState(initial = 0)
    val profile by container.prefs.profileFlow.collectAsState(initial = null)

    var customDialog by remember { mutableStateOf(false) }
    var customMl by remember { mutableStateOf("") }
    var ramadanSaved by remember { mutableStateOf(false) }
    var splashEventId by remember { mutableIntStateOf(0) }
    var lastAddedMl by remember { mutableIntStateOf(0) }
    val settings by container.prefs.settingsFlow.collectAsState(initial = ir.taghziehoshmand.app.data.prefs.Settings())
    val appContext = LocalContext.current
    val haptic = LocalHapticFeedback.current

    // هدف آبِ هوشمند (نسخهٔ ۱.۶.۱): به‌جای عدد ثابت، عددِ درست برای همان روز —
    // پایهٔ وزن (آخرین وزن ثبت‌شده یا پروفایل) + بونوس کالری ورزش امروز + بونوس گرمای فصل
    val burnedKcal by container.exerciseDao.kcalSum(today).collectAsState(initial = 0.0)
    var dbWeightKg by remember { mutableStateOf<Double?>(null) }
    LaunchedEffect(Unit) { dbWeightKg = container.weightDao.latest()?.weightKg }
    val weightKg = dbWeightKg ?: profile?.weightKg ?: 0.0
    val smart = SmartWaterGoal.compute(
        baseMl = profile?.waterGoalMl ?: 0,
        weightKg = weightKg,
        exerciseKcal = burnedKcal,
        month = LocalDate.now().monthValue
    )
    val goal = smart.totalMl

    fun add(ml: Int) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        lastAddedMl = ml
        splashEventId++
        scope.launch {
            container.waterDao.insert(WaterLog(dayId = today, ml = ml))
            // ویجت صفحه اصلی هم همگام شود
            runCatching { ir.taghziehoshmand.app.service.HomeWidgetProvider.updateAll(appContext) }
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        CurvedHeader(
            title = "مصرف آب",
            subtitle = "${JalaliDate.full(DayUtil.date(today))} — هدف: ${Fa.num(goal)} میلی‌لیتر",
            showBack = true,
            onBack = {
                if (!nav.popBackStack()) {
                    nav.navigate(ir.taghziehoshmand.app.ui.Routes.HOME) {
                        popUpTo(0) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }
        )
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(10.dp))

            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                WaterWaveOrb(
                    totalMl = totalMl,
                    goalMl = goal,
                    splashEventId = splashEventId,
                    lastAddedMl = lastAddedMl,
                    size = 224.dp
                )
            }

            Spacer(Modifier.height(16.dp))

            // هدف آبِ هوشمند — تفکیک شفاف عدد هدف امروز (نسخهٔ ۱.۶.۱)
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Teal.copy(alpha = 0.08f))
            ) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("🎯", fontSize = 18.sp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "هدف آبِ هوشمند امروز: ${Fa.num(smart.totalMl)} میلی‌لیتر",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    val parts = mutableListOf("پایهٔ بدن: ${Fa.num(smart.baseMl)}")
                    if (smart.exerciseBonusMl > 0) parts.add("ورزش امروز: +${Fa.num(smart.exerciseBonusMl)}")
                    if (smart.heatBonusMl > 0) parts.add("گرمای فصل: +${Fa.num(smart.heatBonusMl)}")
                    Text(
                        parts.joinToString(" | "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (weightKg <= 0.0) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "💡 با ثبت وزن در صفحهٔ «پیشرفت»، هدف دقیق‌تر می‌شود.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Teal
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // دکمه‌های افزودن سریع با افکت موج و پرش تعاملی
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WaterButton("لیوان", "🥛", 250, Modifier.weight(1f).testTag("water_add_250_button")) { add(250) }
                WaterButton("بطری", "🍶", 500, Modifier.weight(1f).testTag("water_add_500_button")) { add(500) }
                WaterButton("پارچ", "🫗", 750, Modifier.weight(1f).testTag("water_add_750_button")) { add(750) }
            }
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = BlueWater.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, BlueWater.copy(alpha = 0.28f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { customDialog = true }
                    .testTag("water_custom_button")
            ) {
                Box(
                    Modifier.padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("➕ مقدار دلخواه...", color = BlueWater, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(16.dp))

            // توزیع آب در حالت رمضان (نسخه ۱.۵)
            if (settings.ramadanMode) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Amber.copy(alpha = 0.14f))
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("🕌", fontSize = 18.sp)
                            Spacer(Modifier.width(8.dp))
                            Text("توزیع آب در رمضان", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "هدف ${Fa.num(goal)} میلی‌لیتر را فقط بین افطار (${settings.iftarLabel()}) تا سحر (${settings.suhoorLabel()}) بنوشید؛ هر ۹۰ دقیقه یک لیوان بزرگ و با افطار و سحر، دو لیوان.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .background(Teal, RoundedCornerShape(12.dp))
                                .clickable {
                                    scope.launch {
                                        // حذف یادآورهای قبلی رمضان و ساخت از نو
                                        container.reminderDao.all().first()
                                            .filter { it.title.contains("رمضان") }
                                            .forEach { r ->
                                                container.reminders.cancel(r.id)
                                                container.reminderDao.delete(r.id)
                                            }
                                        val span = (settings.suhoorMinute + 1440 - settings.iftarMinute) % 1440
                                        val count = (span / 90).coerceIn(2, 8)
                                        var t = settings.iftarMinute + 30
                                        repeat(count) {
                                            val hh = (t / 60) % 24
                                            val mm = t % 60
                                            container.reminders.schedule(
                                                ir.taghziehoshmand.app.data.model.Reminder(
                                                    type = 1, title = "یادآور آب رمضان 💧", hour = hh, minute = mm
                                                )
                                            )
                                            t += 90
                                        }
                                        ramadanSaved = true
                                    }
                                }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "ساخت یادآور آب در بازه افطار تا سحر",
                                color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp
                            )
                        }
                        if (ramadanSaved) {
                            Spacer(Modifier.height(6.dp))
                            Text("یادآورها ساخته شد ✅ در «یادآورها» قابل ویرایش است.", style = MaterialTheme.typography.bodySmall, color = Teal)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            // توصیه
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Teal.copy(alpha = 0.1f))
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("⏰", fontSize = 18.sp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (settings.ramadanMode)
                            if (totalMl < goal * 0.5) "در پنجره افطار تا سحر، آب را به‌تدریج بنوشید؛ با افطار دو لیوان شروع کنید."
                            else if (totalMl < goal) "خوب پیش رفته‌اید؛ تا سحر به هدف برسید."
                            else "هدف آب امروز کامل شد؛ عالی بود! 🎉"
                        else
                            if (totalMl < goal * 0.5) "عقب افتاده‌اید! همین حالا دو لیوان آب بنوشید."
                            else if (totalMl < goal) "خوب پیش رفته‌اید؛ ادامه دهید تا هدف کامل شود."
                            else "هدف آب امروز کامل شد؛ عالی بود! 🎉",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // لیست ثبت‌ها
            Text("ثبت‌های امروز", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(8.dp))
            if (logs.isEmpty()) {
                EmptyState("امروز هنوز آبی ثبت نشده است.", "💧")
            } else {
                logs.forEach { log ->
                    val time = LocalDateTime.ofInstant(Instant.ofEpochMilli(log.createdAt), ZoneId.systemDefault())
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                    ) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("💧", fontSize = 18.sp)
                            Spacer(Modifier.width(10.dp))
                            Text("${Fa.num(log.ml)} میلی‌لیتر", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            Text(
                                "${Fa.num("%02d:%02d".format(time.hour, time.minute))}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            IconButton(onClick = { scope.launch { container.waterDao.delete(log.id) } }) {
                                Icon(Icons.Filled.Delete, "حذف", tint = Color(0xFFEF4444))
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                "برای یادآوری منظم آب، صفحه «یادآورها» را تنظیم کنید.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(24.dp))
        }
    }

    if (customDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { customDialog = false },
            title = { Text("مقدار دلخواه آب") },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = customMl,
                    onValueChange = { customMl = it.filter { c -> c.isDigit() }.take(5) },
                    label = { Text("میلی‌لیتر") }
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    val ml = customMl.toIntOrNull() ?: 0
                    if (ml in 10..3000) {
                        add(ml)
                        customDialog = false
                        customMl = ""
                    }
                }) { Text("افزودن", color = Teal, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { customDialog = false }) { Text("انصراف") }
            }
        )
    }
}

@Composable
private fun WaterButton(
    label: String,
    emoji: String,
    ml: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = 420f),
        label = "waterBtnScale_$ml"
    )
    var tapCount by remember { mutableIntStateOf(0) }
    val burstAnim = remember { Animatable(0f) }

    LaunchedEffect(tapCount) {
        if (tapCount == 0) return@LaunchedEffect
        burstAnim.snapTo(0f)
        burstAnim.animateTo(1f, tween(durationMillis = 520, easing = FastOutSlowInEasing))
    }

    Surface(
        modifier = modifier
            .scale(scale)
            .heightIn(min = 98.dp)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(20.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(color = BlueWater)
            ) {
                tapCount++
                onClick()
            },
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, BlueWater.copy(alpha = if (pressed) 0.55f else 0.24f)),
        shadowElevation = if (pressed) 1.dp else 3.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val b = burstAnim.value
                if (b > 0f && b < 1f) {
                    drawCircle(
                        color = BlueWater.copy(alpha = (1f - b) * 0.34f),
                        radius = size.minDimension * 0.72f * b,
                        style = Stroke(width = 3.dp.toPx() * (1f - b))
                    )
                }
            }
            Column(
                modifier = Modifier.padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(emoji, fontSize = 24.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    label,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "+${Fa.num(ml)} میلی‌لیتر",
                    fontSize = 10.5.sp,
                    color = BlueWater,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}