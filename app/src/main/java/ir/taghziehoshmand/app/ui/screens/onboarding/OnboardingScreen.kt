package ir.taghziehoshmand.app.ui.screens.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.taghziehoshmand.app.TaghzieApp
import ir.taghziehoshmand.app.core.ActivityLevel
import ir.taghziehoshmand.app.core.Fa
import ir.taghziehoshmand.app.core.Gender
import ir.taghziehoshmand.app.core.Goal
import ir.taghziehoshmand.app.core.HealthCalc
import ir.taghziehoshmand.app.data.model.Reminder
import ir.taghziehoshmand.app.data.model.WeightLog
import ir.taghziehoshmand.app.core.DayUtil
import ir.taghziehoshmand.app.ui.components.AnimatedFormSection
import ir.taghziehoshmand.app.ui.components.FaTextField
import ir.taghziehoshmand.app.ui.components.MetricWheelCard
import ir.taghziehoshmand.app.ui.components.PrimaryButton
import ir.taghziehoshmand.app.ui.components.StaggeredFadeSlide
import ir.taghziehoshmand.app.ui.components.directionalFadeSlideSpec
import ir.taghziehoshmand.app.ui.components.rememberEntranceVisible
import ir.taghziehoshmand.app.ui.components.softContentFadeSlideSpec
import ir.taghziehoshmand.app.ui.theme.Navy
import ir.taghziehoshmand.app.ui.theme.Teal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** آنبوردینگ ۵ مرحله‌ای — سوالات اولیه و ساخت پروفایل با محاسبات کامل */
@Composable
fun OnboardingScreen(
    initialName: String,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val container = TaghzieApp.container(context)
    val scope = rememberCoroutineScope()

    var step by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf(initialName) }
    var gender by remember { mutableStateOf<Gender?>(null) }
    var age by remember { mutableStateOf("28") }
    var height by remember { mutableStateOf("170") }
    var weight by remember { mutableStateOf("72.0") }
    var activity by remember { mutableStateOf<ActivityLevel?>(null) }
    var goal by remember { mutableStateOf<Goal?>(null) }
    var goalWeight by remember { mutableStateOf("") }
    var weeklyPaceKg by remember { mutableDoubleStateOf(0.5) }
    val ageOptions = remember { (12..95).map { it.toDouble() } }
    val heightOptions = remember { (120..220).map { it.toDouble() } }
    val weightOptions = remember { (70..400).map { it * 0.5 } } // ۳۵ تا ۲۰۰ کیلو با گام ۰٫۵ کیلوگرم

    val wVal = weight.toDoubleOrNull() ?: 0.0
    val hVal = height.toDoubleOrNull() ?: 0.0
    val ageVal = age.toIntOrNull() ?: 0
    val gwVal = goalWeight.toDoubleOrNull() ?: 0.0

    val r = runCatching {
        ir.taghziehoshmand.app.core.HealthCalc.calculate(
            wVal, hVal, ageVal,
            gender ?: Gender.MALE,
            activity ?: ActivityLevel.SEDENTARY,
            goal ?: Goal.KEEP
        )
    }.getOrNull()

    val plan = if (wVal > 0 && hVal > 0 && ageVal > 0) {
        ir.taghziehoshmand.app.core.HealthCalc.planForGoalWeight(
            currentWeightKg = wVal,
            heightCm = hVal,
            age = ageVal,
            gender = gender ?: Gender.MALE,
            level = activity ?: ActivityLevel.SEDENTARY,
            goalWeightKg = gwVal,
            requestedWeeklyPaceKg = weeklyPaceKg
        )
    } else null

    fun valid(step: Int): Boolean = when (step) {
        0 -> name.isNotBlank() && gender != null
        1 -> ageVal in 10..100 && hVal in 100.0..230.0 && wVal in 30.0..300.0
        2 -> activity != null
        3 -> goal != null && gwVal > 0
        else -> true
    }

    val animatedStepProgress by animateFloatAsState(
        targetValue = (step + 1) / 5f,
        animationSpec = tween(durationMillis = 350),
        label = "onboardingProgress"
    )
    val entered = rememberEntranceVisible()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(ir.taghziehoshmand.app.ui.theme.NavyDeep, Navy, ir.taghziehoshmand.app.ui.theme.NavyLight)))
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            // نشانگر مراحل نرم
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(Color(0x33FFFFFF))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(animatedStepProgress)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(Teal)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(5) { i ->
                    Box(
                        Modifier
                            .padding(horizontal = 4.dp)
                            .size(if (i == step) 10.dp else 7.dp)
                            .background(if (i <= step) Teal else Color(0x44FFFFFF), CircleShape)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            StaggeredFadeSlide(visible = entered, index = 0) {
                AnimatedContent(
                    targetState = step,
                    transitionSpec = { softContentFadeSlideSpec(240) },
                    label = "onboardingTitle"
                ) { currentStep ->
                    Text(
                        listOf("خوش آمدید 👋", "داده‌های بدنی 📏", "سطح فعالیت 🏃", "هدف شما 🎯", "خلاصه و شروع ✅")[currentStep],
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            StaggeredFadeSlide(
                visible = entered,
                index = 1,
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false)
            ) {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    AnimatedContent(
                        targetState = step,
                        transitionSpec = {
                            directionalFadeSlideSpec(
                                forward = targetState >= initialState,
                                isRtl = isRtl,
                                durationMs = 280
                            )
                        },
                        label = "onboardingStepCard"
                    ) { currentStep ->
                        val cardScroll = rememberScrollState()
                        val contentModifier = if (currentStep == 1) {
                            Modifier.fillMaxWidth().padding(16.dp)
                        } else {
                            Modifier.fillMaxWidth().padding(20.dp).verticalScroll(cardScroll)
                        }
                        Column(contentModifier) {
                            when (currentStep) {
                        0 -> {
                            FaTextField(
                                value = name,
                                onValueChange = { name = it },
                                label = "نام شما (فارسی یا انگلیسی)"
                            )
                            Spacer(Modifier.height(16.dp))
                            Text("جنسیت:", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                ChoiceChip("مرد 👨", gender == Gender.MALE, Modifier.weight(1f)) { gender = Gender.MALE }
                                ChoiceChip("زن 👩", gender == Gender.FEMALE, Modifier.weight(1f)) { gender = Gender.FEMALE }
                            }
                        }
                        1 -> {
                            val liveBmi = HealthCalc.bmi(wVal, hVal)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                MetricWheelCard(
                                    title = "سن",
                                    unit = "سال",
                                    emoji = "🎂",
                                    values = ageOptions,
                                    selectedValue = ageVal.toDouble().coerceIn(12.0, 95.0),
                                    onValueChange = { v -> age = v.toInt().toString() },
                                    formatValue = { Fa.num(it.toInt()) },
                                    allowDecimalInput = false,
                                    wheelHeight = 126.dp,
                                    testTagPrefix = "onboarding_age",
                                    modifier = Modifier.weight(1f)
                                )
                                MetricWheelCard(
                                    title = "قد",
                                    unit = "cm",
                                    emoji = "📏",
                                    values = heightOptions,
                                    selectedValue = hVal.coerceIn(120.0, 220.0),
                                    onValueChange = { v -> height = v.toInt().toString() },
                                    formatValue = { Fa.num(it.toInt()) },
                                    allowDecimalInput = false,
                                    wheelHeight = 126.dp,
                                    testTagPrefix = "onboarding_height",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            MetricWheelCard(
                                title = "وزن فعلی",
                                unit = "kg",
                                emoji = "⚖️",
                                values = weightOptions,
                                selectedValue = wVal.coerceIn(35.0, 200.0),
                                onValueChange = { v ->
                                    weight = ((kotlin.math.round(v * 10.0) / 10.0)).toString()
                                },
                                formatValue = { Fa.weight(it) },
                                allowDecimalInput = true,
                                wheelHeight = 126.dp,
                                testTagPrefix = "onboarding_weight",
                                modifier = Modifier.fillMaxWidth()
                            )
                            AnimatedFormSection(visible = liveBmi > 0) {
                                Column {
                                    Spacer(Modifier.height(10.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Teal.copy(alpha = 0.12f))
                                            .padding(horizontal = 12.dp, vertical = 9.dp)
                                    ) {
                                        Text(
                                            "📊 شاخص BMI فعلی: ${Fa.d(liveBmi, 1)} — ${HealthCalc.bmiLabel(liveBmi)} • وزن ایده‌آل: ${Fa.weight(HealthCalc.idealWeight(hVal, gender ?: Gender.MALE))} کیلوگرم",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Teal,
                                            fontWeight = FontWeight.SemiBold,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                        2 -> {
                            Text("در یک هفته معمولی، چقدر فعال هستید؟", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(12.dp))
                            ActivityLevel.entries.forEach { lvl ->
                                ChoiceRow(lvl.label, activity == lvl) { activity = lvl }
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                        3 -> {
                            Text("هدف شما چیست؟", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Goal.entries.forEach { g ->
                                    ChoiceChip(g.label, goal == g, Modifier.weight(1f)) {
                                        goal = g
                                        if (goalWeight.isBlank() && r != null) {
                                            val suggested = when (g) {
                                                Goal.LOSE -> kotlin.math.min(r.idealWeight, (wVal - 2.0).coerceAtLeast(r.idealWeight * 0.92))
                                                Goal.KEEP -> wVal
                                                Goal.GAIN -> kotlin.math.max(r.idealWeight, wVal + 3.0)
                                            }
                                            goalWeight = (kotlin.math.round(suggested * 10) / 10).toString()
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            FaTextField(
                                value = goalWeight,
                                onValueChange = { raw ->
                                    goalWeight = raw.filter { c -> c.isDigit() || c == '.' }.take(6)
                                    val parsed = goalWeight.toDoubleOrNull()
                                    if (parsed != null && wVal > 0) {
                                        goal = ir.taghziehoshmand.app.core.HealthCalc.inferGoal(wVal, parsed)
                                    }
                                },
                                label = "وزن هدف ایده‌آل (کیلوگرم)",
                                keyboardType = KeyboardType.Number
                            )
                            AnimatedFormSection(visible = plan != null && plan.idealWeightKg > 0) {
                                plan?.let { p ->
                                    Column {
                                        Spacer(Modifier.height(8.dp))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(Teal.copy(alpha = 0.12f))
                                                .clickable {
                                                    goalWeight = p.idealWeightKg.toString()
                                                    goal = ir.taghziehoshmand.app.core.HealthCalc.inferGoal(wVal, p.idealWeightKg)
                                                }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                "✨ وزن ایده‌آل برای قد شما: ${Fa.weight(p.idealWeightKg)} کیلوگرم (محدوده سالم ${Fa.weight(p.healthyMinKg)} تا ${Fa.weight(p.healthyMaxKg)}) — لمس برای انتخاب",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Teal,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                            AnimatedFormSection(visible = goal != null && goal != Goal.KEEP) {
                                Column {
                                    Spacer(Modifier.height(12.dp))
                                    Text("سرعت رسیدن به وزن هدف:", style = MaterialTheme.typography.titleSmall)
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(
                                            0.25 to "آرام\n۰.۲۵ کیلو",
                                            0.5 to "استاندارد\n۰.۵ کیلو",
                                            0.75 to "سریع\n۰.۷۵ کیلو"
                                        ).forEach { (pace, label) ->
                                            ChoiceChip(label, kotlin.math.abs(weeklyPaceKg - pace) < 0.08, Modifier.weight(1f)) {
                                                weeklyPaceKg = pace
                                            }
                                        }
                                    }
                                }
                            }
                            AnimatedFormSection(visible = plan != null && gwVal > 0) {
                                plan?.let { p ->
                                    Column {
                                        Spacer(Modifier.height(10.dp))
                                        Text(
                                            "🔥 کالری پیشنهادی روزانه: ${Fa.kcal(p.targetKcal)} کیلوکالری" +
                                                if (p.estimatedWeeks > 0) " • حدود ${Fa.num(p.estimatedWeeks)} هفته" else "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Teal,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                        4 -> {
                            val finalPlan = plan ?: return@Column
                            if (gender != null) {
                                SummaryRow("BMI فعلی", "${Fa.d(HealthCalc.bmi(wVal, hVal), 1)} — ${HealthCalc.bmiLabel(HealthCalc.bmi(wVal, hVal))}")
                                SummaryRow("متابولیسم پایه (BMR)", "${Fa.kcal(finalPlan.bmr)} کیلوکالری")
                                SummaryRow("کالری نگهداری (TDEE)", "${Fa.kcal(finalPlan.tdee)} کیلوکالری")
                                SummaryRow("وزن هدف ایده‌آل", "${Fa.weight(finalPlan.goalWeightKg)} کیلوگرم")
                                SummaryRow("کالری هدف روزانه", "${Fa.kcal(finalPlan.targetKcal)} کیلوکالری")
                                SummaryRow("پروتئین / کربوهیدرات / چربی", "${Fa.kcal(finalPlan.proteinG)} / ${Fa.kcal(finalPlan.carbG)} / ${Fa.kcal(finalPlan.fatG)} گرم")
                                if (finalPlan.estimatedWeeks > 0) {
                                    SummaryRow("زمان تخمینی", "حدود ${Fa.num(finalPlan.estimatedWeeks)} هفته")
                                }
                                SummaryRow("هدف آب روزانه", "${Fa.num(finalPlan.waterGoalMl)} میلی‌لیتر")
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    "می‌توانید همه این اهداف را بعداً در صفحه «پروفایل بدنی» یا «هدف وزن ایده‌آل» تغییر دهید.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            StaggeredFadeSlide(visible = entered, index = 2) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AnimatedVisibility(
                    visible = step > 0,
                    enter = fadeIn(tween(200, easing = FastOutSlowInEasing)) + expandHorizontally(),
                    exit = fadeOut(tween(150)) + shrinkHorizontally()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(54.dp)
                                .background(Color(0x22FFFFFF), RoundedCornerShape(16.dp))
                                .clickable { step-- },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("→", color = Color.White, fontSize = 22.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                    }
                }
                PrimaryButton(
                    text = if (step == 4) "شروع کنیم!" else "مرحله بعد",
                    enabled = valid(step),
                    onClick = {
                        if (step < 4) {
                            step++
                        } else {
                            scope.launch {
                                val savedPhone = container.prefs.phoneNumberFlow.first()
                                val profile = container.prefs.buildProfile(
                                    name = name.trim(),
                                    gender = gender ?: Gender.MALE,
                                    age = ageVal,
                                    heightCm = hVal,
                                    weightKg = wVal,
                                    goalWeightKg = gwVal,
                                    activity = activity ?: ActivityLevel.SEDENTARY,
                                    goal = goal ?: Goal.KEEP,
                                    weeklyPaceKg = weeklyPaceKg,
                                    phoneNumber = savedPhone
                                )
                                container.prefs.saveProfile(profile)
                                container.prefs.setOnboarded(true)
                                // اولین سنجش وزن
                                container.weightDao.insert(WeightLog(dayId = DayUtil.today(), weightKg = profile.weightKg))
                                // یادآورهای پیش‌فرض
                                val dao = container.reminderDao
                                if (dao.enabled().isEmpty()) {
                                    dao.insert(Reminder(type = 0, title = "وقت صبحانه", hour = 8, minute = 0))
                                    dao.insert(Reminder(type = 0, title = "وقت ناهار", hour = 13, minute = 0))
                                    dao.insert(Reminder(type = 0, title = "وقت شام", hour = 20, minute = 0))
                                    dao.insert(Reminder(type = 1, title = "لیوان آب", hour = 10, minute = 0))
                                    dao.insert(Reminder(type = 1, title = "لیوان آب", hour = 14, minute = 0))
                                    dao.insert(Reminder(type = 1, title = "لیوان آب", hour = 18, minute = 0))
                                    dao.insert(Reminder(type = 2, title = "سنجش وزن هفتگی", hour = 9, minute = 0, daysMask = 32))
                                    container.reminders.rescheduleAll()
                                }
                                onDone()
                            }
                        }
                    }
                )
            }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ChoiceChip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .heightIn(min = 52.dp)
            .background(
                if (selected) Teal.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant,
                RoundedCornerShape(14.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = if (selected) Teal else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ChoiceRow(text: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (selected) Teal.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant,
                RoundedCornerShape(14.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, Modifier.weight(1f), color = if (selected) Teal else MaterialTheme.colorScheme.onSurface, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
        if (selected) Text("✓", color = Teal, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1.2f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.End)
    }
}
