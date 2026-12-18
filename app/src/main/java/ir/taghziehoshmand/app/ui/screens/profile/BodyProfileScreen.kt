package ir.taghziehoshmand.app.ui.screens.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import ir.taghziehoshmand.app.TaghzieApp
import ir.taghziehoshmand.app.core.ActivityLevel
import ir.taghziehoshmand.app.core.DayUtil
import ir.taghziehoshmand.app.core.Fa
import ir.taghziehoshmand.app.core.Gender
import ir.taghziehoshmand.app.core.Goal
import ir.taghziehoshmand.app.core.HealthCalc
import ir.taghziehoshmand.app.core.PhoneUtil
import ir.taghziehoshmand.app.data.model.WeightLog
import ir.taghziehoshmand.app.ui.components.AnimatedFormSection
import ir.taghziehoshmand.app.ui.components.CurvedHeader
import ir.taghziehoshmand.app.ui.components.FaTextField
import ir.taghziehoshmand.app.ui.components.IdealWeightPlannerCard
import ir.taghziehoshmand.app.ui.components.LineChart
import ir.taghziehoshmand.app.ui.components.MetricWheelPickerDialog
import ir.taghziehoshmand.app.ui.components.PrimaryButton
import ir.taghziehoshmand.app.ui.components.ProfileAvatarImage
import ir.taghziehoshmand.app.ui.components.SUPPORT_EMAIL
import ir.taghziehoshmand.app.ui.components.SectionTitle
import ir.taghziehoshmand.app.ui.components.StaggeredFadeSlide
import ir.taghziehoshmand.app.ui.components.WheelMetricTile
import ir.taghziehoshmand.app.ui.components.deleteProfileAvatar
import ir.taghziehoshmand.app.ui.components.launchSupportEmail
import ir.taghziehoshmand.app.ui.components.saveProfileAvatarFromUri
import ir.taghziehoshmand.app.ui.theme.Amber
import ir.taghziehoshmand.app.ui.theme.EmeraldDeep
import ir.taghziehoshmand.app.ui.theme.Green
import ir.taghziehoshmand.app.ui.theme.Red
import ir.taghziehoshmand.app.ui.theme.Teal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** پروفایل بدنی — ویرایش داده‌ها، BMI و نمودار وزن */
@Composable
fun BodyProfileScreen(nav: NavHostController) {
    val context = LocalContext.current
    val container = TaghzieApp.container(context)
    val scope = rememberCoroutineScope()
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    val profile by container.prefs.profileFlow.collectAsState(initial = null)
    val weights by container.weightDao.since(DayUtil.today() - 29).collectAsState(initial = emptyList())

    var loaded by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var phoneNumber by remember { mutableStateOf("") }
    var weight by remember { mutableStateOf("") }
    var height by remember { mutableStateOf("") }
    var age by remember { mutableStateOf("") }
    var goalWeight by remember { mutableStateOf("") }
    var weeklyPaceKg by remember { mutableDoubleStateOf(0.5) }
    var gender by remember { mutableStateOf(Gender.MALE) }
    var activity by remember { mutableStateOf(ActivityLevel.SEDENTARY) }
    var goal by remember { mutableStateOf(Goal.KEEP) }
    var showActivityPicker by remember { mutableStateOf(false) }
    var showGoalPicker by remember { mutableStateOf(false) }
    var wheelDialogTarget by remember { mutableStateOf<String?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }
    var toastIsError by remember { mutableStateOf(false) }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val p = profile ?: return@launch
                val savedPath = saveProfileAvatarFromUri(context, uri, p.avatarPath)
                if (savedPath != null) {
                    container.prefs.saveProfile(p.copy(avatarPath = savedPath))
                    toast = "عکس پروفایل ذخیره شد ✅"
                } else {
                    toast = "ذخیره عکس ممکن نشد؛ تصویر دیگری انتخاب کنید"
                }
            }
        }
    }

    LaunchedEffect(profile) {
        val p = profile ?: return@LaunchedEffect
        if (!loaded) {
            loaded = true
            name = p.name
            phoneNumber = p.phoneNumber.ifBlank { container.prefs.phoneNumberFlow.first() }
            weight = p.weightKg.toString()
            height = p.heightCm.toString()
            age = p.age.toString()
            val resolvedGoal = if (p.goalWeightKg > 0) p.goalWeightKg else HealthCalc.idealWeight(p.heightCm, p.gender)
            goalWeight = resolvedGoal.toString()
            weeklyPaceKg = if (p.weeklyPaceKg in 0.2..1.0) p.weeklyPaceKg else 0.5
            gender = p.gender
            activity = p.activity
            goal = p.goal
        }
    }

    val w = weight.toDoubleOrNull() ?: 0.0
    val h = height.toDoubleOrNull() ?: 0.0
    val ageInt = age.toIntOrNull() ?: 0
    val gw = goalWeight.toDoubleOrNull() ?: 0.0
    val bmi = HealthCalc.bmi(w, h)
    val r = if (w > 0 && h > 0 && ageInt > 0)
        HealthCalc.calculate(w, h, ageInt, gender, activity, goal) else null
    val plan = if (w > 0 && h > 0 && ageInt > 0)
        HealthCalc.planForGoalWeight(
            currentWeightKg = w,
            heightCm = h,
            age = ageInt,
            gender = gender,
            level = activity,
            goalWeightKg = gw,
            requestedWeeklyPaceKg = weeklyPaceKg
        ) else null

    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(loaded) {
        if (loaded) ready = true
    }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(80)
        ready = true
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        CurvedHeader(
            title = "پروفایل بدنی",
            showBack = true,
            onBack = { nav.popBackStack() }
        )
        if (!ready) {
            Box(Modifier.fillMaxSize())
        } else {
        val entered = true
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(14.dp))

            // کارت عکس پروفایل
            StaggeredFadeSlide(visible = entered, index = 0) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ProfileAvatarImage(
                        avatarPath = profile?.avatarPath,
                        modifier = Modifier
                            .size(78.dp)
                            .border(2.dp, Teal, CircleShape)
                            .clickable {
                                avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                            .testTag("profile_avatar_image"),
                        iconSize = 38.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            name.ifBlank { profile?.name ?: "کاربر تغذیه هوشمند" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "عکس پروفایل در داشبورد نیز نمایش داده می‌شود",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldDeep,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("profile_pick_avatar_button")
                            ) {
                                Icon(Icons.Filled.AddAPhoto, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    if (profile?.avatarPath.isNullOrBlank()) "انتخاب عکس" else "تغییر عکس",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!profile?.avatarPath.isNullOrBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            val p = profile ?: return@launch
                                            deleteProfileAvatar(p.avatarPath)
                                            container.prefs.saveProfile(p.copy(avatarPath = ""))
                                            toast = "عکس پروفایل حذف شد"
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .heightIn(min = 44.dp)
                                        .minimumInteractiveComponentSize()
                                        .testTag("profile_remove_avatar_button")
                                ) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف عکس", tint = Red, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        "حذف",
                                        color = Red,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }
            Spacer(Modifier.height(12.dp))

            StaggeredFadeSlide(visible = entered, index = 1) {
                Column {
                    FaTextField(name, { name = it }, "نام (فارسی یا انگلیسی)")
                    Spacer(Modifier.height(10.dp))
                    FaTextField(
                        value = phoneNumber,
                        onValueChange = { raw ->
                            phoneNumber = PhoneUtil.filterPhoneInput(raw)
                            toast = null
                            toastIsError = false
                        },
                        label = "شماره موبایل",
                        keyboardType = KeyboardType.Phone,
                        modifier = Modifier.testTag("profile_phone_input")
                    )
                    Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WheelMetricTile(
                    label = "سن",
                    valueText = if (ageInt > 0) Fa.num(ageInt) else "—",
                    unit = "سال",
                    emoji = "🎂",
                    onClick = { wheelDialogTarget = "age" },
                    modifier = Modifier.weight(1f).testTag("profile_age_wheel_tile")
                )
                WheelMetricTile(
                    label = "قد",
                    valueText = if (h > 0) Fa.num(h.toInt()) else "—",
                    unit = "cm",
                    emoji = "📏",
                    onClick = { wheelDialogTarget = "height" },
                    modifier = Modifier.weight(1f).testTag("profile_height_wheel_tile")
                )
                WheelMetricTile(
                    label = "وزن",
                    valueText = if (w > 0) Fa.weight(w) else "—",
                    unit = "kg",
                    emoji = "⚖️",
                    onClick = { wheelDialogTarget = "weight" },
                    modifier = Modifier.weight(1f).testTag("profile_weight_wheel_tile")
                )
            }
            Spacer(Modifier.height(10.dp))
            FaTextField(
                value = goalWeight,
                onValueChange = { raw ->
                    val clean = raw.filter { c -> c.isDigit() || c == '.' }.take(6)
                    goalWeight = clean
                    val parsedGw = clean.toDoubleOrNull()
                    if (parsedGw != null && w > 0) {
                        goal = HealthCalc.inferGoal(w, parsedGw)
                    }
                },
                label = "وزن هدف (کیلوگرم)",
                modifier = Modifier.fillMaxWidth(),
                keyboardType = KeyboardType.Number
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ChoiceChip("مرد 👨", gender == Gender.MALE, Modifier.weight(1f)) { gender = Gender.MALE }
                ChoiceChip("زن 👩", gender == Gender.FEMALE, Modifier.weight(1f)) { gender = Gender.FEMALE }
            }
            Spacer(Modifier.height(10.dp))

            PickerRow(label = "سطح فعالیت", value = activity.label) { showActivityPicker = true }
                }
            }

            StaggeredFadeSlide(visible = entered && plan != null, index = 2) {
                plan?.let { p ->
                    Column {
                        Spacer(Modifier.height(14.dp))
                        IdealWeightPlannerCard(
                            plan = p,
                            goalWeightKg = p.goalWeightKg,
                            weeklyPaceKg = weeklyPaceKg,
                            onGoalWeightChange = { nextGw ->
                                goalWeight = nextGw.toString()
                                if (w > 0) goal = HealthCalc.inferGoal(w, nextGw)
                                toast = null
                            },
                            onWeeklyPaceChange = { nextPace ->
                                weeklyPaceKg = nextPace
                                toast = null
                            }
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // BMI
            StaggeredFadeSlide(visible = entered, index = 3) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("BMI شما", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            if (bmi > 0) "${Fa.d(bmi, 1)} — ${HealthCalc.bmiLabel(bmi)}" else "—",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Teal,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    // خط‌کش BMI
                    Box(Modifier.fillMaxWidth().height(14.dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(7.dp))) {
                        Row(Modifier.fillMaxSize()) {
                            val fractions = listOf(18.5f, 25f, 30f)
                            val span = 42f - 14f
                            val seg1 = ((18.5f - 14f) / span).coerceIn(0f, 1f)
                            val seg2 = ((25f - 18.5f) / span).coerceIn(0f, 1f)
                            val seg3 = ((30f - 25f) / span).coerceIn(0f, 1f)
                            // weight: تقسیم دقیق بر اساس کل عرض ردیف (fillMaxWidth نسبتی از «باقیمانده» می‌گرفت)
                            Box(Modifier.weight(seg1).fillMaxHeight().background(Teal.copy(alpha = 0.5f)))
                            Box(Modifier.weight(seg2).fillMaxHeight().background(Green.copy(alpha = 0.6f)))
                            Box(Modifier.weight(seg3).fillMaxHeight().background(Amber.copy(alpha = 0.7f)))
                            Box(Modifier.weight((1f - seg1 - seg2 - seg3).coerceAtLeast(0f)).fillMaxHeight().background(Red.copy(alpha = 0.7f)))
                        }
                        if (bmi in 14.0..42.0) {
                            val pos = ((bmi - 14) / 28).toFloat().coerceIn(0f, 1f)
                            Box(
                                Modifier
                                    .fillMaxWidth(pos)
                                    .fillMaxHeight()
                            ) {
                                Box(
                                    Modifier
                                        .size(width = 6.dp, height = 20.dp)
                                        .align(Alignment.BottomEnd)
                                        .background(MaterialTheme.colorScheme.onSurface, RoundedCornerShape(3.dp))
                                )
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                        Text("۱۴", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.weight(1f))
                        Text("۴۲", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (r != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "وزن ایده‌آل برای قد شما: ${Fa.weight(r.idealWeight)} کیلوگرم • BMR: ${Fa.kcal(r.bmr)} • TDEE: ${Fa.kcal(r.tdee)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            }

            Spacer(Modifier.height(14.dp))

            StaggeredFadeSlide(visible = entered, index = 4) {
                Column {
                    SectionTitle("نمودار تغییرات وزن — ۳۰ روز گذشته")
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            LineChart(
                                points = weights.map { it.weightKg.toFloat() },
                                labels = weights.map { ir.taghziehoshmand.app.core.JalaliDate.short(ir.taghziehoshmand.app.core.DayUtil.date(it.dayId)) },
                                lineColor = Teal,
                                modifier = Modifier.fillMaxWidth().height(180.dp),
                                unitSuffix = " کیلو"
                            )
                        }
                    }
                }
            }

            StaggeredFadeSlide(visible = entered, index = 5) {
                Column {
                    if (plan != null) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "با فشردن ذخیره، کالری روزانه (${Fa.kcal(plan.targetKcal)} کیلوکالری) و ماکروها در کل برنامه اعمال می‌شود.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    AnimatedFormSection(visible = toast != null) {
                        toast?.let { msg ->
                            Column {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    msg,
                                    color = if (toastIsError) Red else Green,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    PrimaryButton(
                        text = "ذخیره اطلاعات و اهداف",
                        emoji = "💾",
                        enabled = w > 0 && h > 0 && ageInt > 0,
                        onClick = {
                            scope.launch {
                                val p = profile ?: return@launch
                                if (phoneNumber.isNotBlank() && !PhoneUtil.isValidIranianMobile(phoneNumber)) {
                                    toastIsError = true
                                    toast = "شماره موبایل معتبر ۱۱ رقمی با شروع ۰۹ وارد کنید"
                                    return@launch
                                }
                                val normalizedPhone = if (phoneNumber.isNotBlank()) {
                                    PhoneUtil.normalizeIranianMobile(phoneNumber)
                                } else {
                                    ""
                                }
                                val resolvedPlan = HealthCalc.planForGoalWeight(
                                    currentWeightKg = w,
                                    heightCm = h,
                                    age = ageInt,
                                    gender = gender,
                                    level = activity,
                                    goalWeightKg = gw,
                                    requestedWeeklyPaceKg = weeklyPaceKg
                                )
                                val newProfile = p.copy(
                                    name = name.ifBlank { p.name },
                                    phoneNumber = normalizedPhone,
                                    weightKg = w,
                                    heightCm = h,
                                    age = ageInt,
                                    goalWeightKg = resolvedPlan.goalWeightKg,
                                    gender = gender,
                                    activity = activity,
                                    goal = resolvedPlan.inferredGoal,
                                    weeklyPaceKg = weeklyPaceKg,
                                    targetKcal = resolvedPlan.targetKcal,
                                    proteinG = resolvedPlan.proteinG,
                                    carbG = resolvedPlan.carbG,
                                    fatG = resolvedPlan.fatG,
                                    waterGoalMl = resolvedPlan.waterGoalMl
                                )
                                container.prefs.saveProfile(newProfile)
                                if (normalizedPhone.isNotBlank()) {
                                    container.prefs.savePhoneNumber(normalizedPhone)
                                }
                                runCatching { ir.taghziehoshmand.app.service.HomeWidgetProvider.updateAll(context) }
                                if (kotlin.math.abs(newProfile.weightKg - p.weightKg) > 0.05) {
                                    container.weightDao.insert(WeightLog(dayId = DayUtil.today(), weightKg = newProfile.weightKg))
                                }
                                toastIsError = false
                                toast = "اطلاعات و کالری روزانه (${Fa.kcal(resolvedPlan.targetKcal)}) ذخیره شد ✅"
                            }
                        }
                    )
                }
            }
            Spacer(Modifier.height(16.dp))

            // کارت سریع پشتیبانی با جیمیل
            StaggeredFadeSlide(visible = entered, index = 6) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.SupportAgent, contentDescription = null, tint = Teal, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "پشتیبانی و ارتباط با ما",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            SUPPORT_EMAIL,
                            style = MaterialTheme.typography.bodySmall,
                            color = Teal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = {
                            launchSupportEmail(
                                context = context,
                                userName = name,
                                onFallbackCopied = {
                                    clipboard.setText(AnnotatedString(SUPPORT_EMAIL))
                                    toast = "آدرس پشتیبانی کپی شد"
                                }
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .minimumInteractiveComponentSize()
                    ) {
                        Text("ایمیل", color = Teal, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
            }

            Spacer(Modifier.height(24.dp))
        }
        }
    }

    if (showActivityPicker) {
        OptionDialog(
            title = "سطح فعالیت",
            options = ActivityLevel.entries.map { it.label },
            selected = activity.label,
            onSelect = { i -> activity = ActivityLevel.entries[i]; showActivityPicker = false },
            onDismiss = { showActivityPicker = false }
        )
    }
    if (showGoalPicker) {
        OptionDialog(
            title = "هدف وزن",
            options = Goal.entries.map { it.label },
            selected = goal.label,
            onSelect = { i -> goal = Goal.entries[i]; showGoalPicker = false },
            onDismiss = { showGoalPicker = false }
        )
    }
    when (wheelDialogTarget) {
        "age" -> MetricWheelPickerDialog(
            title = "سن",
            unit = "سال",
            emoji = "🎂",
            values = remember { (12..95).map { it.toDouble() } },
            initialValue = (ageInt.takeIf { it in 12..95 } ?: 28).toDouble(),
            formatValue = { Fa.num(it.toInt()) },
            allowDecimalInput = false,
            onConfirm = { v -> age = v.toInt().toString(); wheelDialogTarget = null },
            onDismiss = { wheelDialogTarget = null }
        )
        "height" -> MetricWheelPickerDialog(
            title = "قد",
            unit = "cm",
            emoji = "📏",
            values = remember { (120..220).map { it.toDouble() } },
            initialValue = h.takeIf { it in 120.0..220.0 } ?: 170.0,
            formatValue = { Fa.num(it.toInt()) },
            allowDecimalInput = false,
            onConfirm = { v -> height = v.toInt().toString(); wheelDialogTarget = null },
            onDismiss = { wheelDialogTarget = null }
        )
        "weight" -> MetricWheelPickerDialog(
            title = "وزن فعلی",
            unit = "kg",
            emoji = "⚖️",
            values = remember { (70..400).map { it * 0.5 } },
            initialValue = w.takeIf { it in 35.0..200.0 } ?: 72.0,
            formatValue = { Fa.weight(it) },
            allowDecimalInput = true,
            onConfirm = { v ->
                val rounded = kotlin.math.round(v * 10.0) / 10.0
                weight = rounded.toString()
                val gwParsed = goalWeight.toDoubleOrNull()
                if (gwParsed != null && gwParsed > 0) goal = HealthCalc.inferGoal(rounded, gwParsed)
                wheelDialogTarget = null
            },
            onDismiss = { wheelDialogTarget = null }
        )
    }
}

@Composable
fun ChoiceChip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .heightIn(min = 50.dp)
            .background(if (selected) Teal.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = if (selected) Teal else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PickerRow(label: String, value: String, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(10.dp))
            Text(
                value,
                style = MaterialTheme.typography.titleSmall,
                color = Teal,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(6.dp))
            Text("✏️", fontSize = 14.sp)
        }
    }
}

@Composable
private fun OptionDialog(title: String, options: List<String>, selected: String, onSelect: (Int) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEachIndexed { i, opt ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(if (opt == selected) Teal.copy(alpha = 0.12f) else Color.Transparent, RoundedCornerShape(10.dp))
                            .clickable { onSelect(i) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(opt, Modifier.weight(1f), color = if (opt == selected) Teal else MaterialTheme.colorScheme.onSurface)
                        if (opt == selected) Text("✓", color = Teal, fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("بستن") } }
    )
}
