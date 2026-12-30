package ir.taghziehoshmand.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.taghziehoshmand.app.core.Fa
import ir.taghziehoshmand.app.core.Goal
import ir.taghziehoshmand.app.core.HealthCalc
import ir.taghziehoshmand.app.core.IdealWeightPlan
import ir.taghziehoshmand.app.core.JalaliDate
import ir.taghziehoshmand.app.data.prefs.UserProfile
import ir.taghziehoshmand.app.ui.theme.Amber
import ir.taghziehoshmand.app.ui.theme.AmberSoft
import ir.taghziehoshmand.app.ui.theme.BlueWater
import ir.taghziehoshmand.app.ui.theme.EmeraldBright
import ir.taghziehoshmand.app.ui.theme.EmeraldDeep
import ir.taghziehoshmand.app.ui.theme.PurpleMacro
import ir.taghziehoshmand.app.ui.theme.Red
import ir.taghziehoshmand.app.ui.theme.Teal
import ir.taghziehoshmand.app.ui.theme.isAppDark
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.round

private data class PacePreset(
    val paceKg: Double,
    val title: String,
    val subtitle: String
)

private val PacePresets = listOf(
    PacePreset(0.25, "آرام", "۰.۲۵ کیلو/هفته"),
    PacePreset(0.5, "استاندارد", "۰.۵ کیلو/هفته"),
    PacePreset(0.75, "متمرکز", "۰.۷۵ کیلو/هفته"),
    PacePreset(1.0, "سریع", "۱.۰ کیلو/هفته")
)

/**
 * کارت تعاملی تنظیم هدف وزن ایده‌آل و محاسبه خودکار کالری و درشت‌مغذی‌های روزانه.
 */
@Composable
fun IdealWeightPlannerCard(
    plan: IdealWeightPlan,
    goalWeightKg: Double,
    weeklyPaceKg: Double,
    onGoalWeightChange: (Double) -> Unit,
    onWeeklyPaceChange: (Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = isAppDark()
    val haptic = LocalHapticFeedback.current

    val minSliderD = ((plan.healthyMinKg.takeIf { it > 0 } ?: 45.0) - 10.0)
        .coerceIn(32.0, 90.0)
    val maxSliderD = remember(plan.currentWeightKg, plan.healthyMaxKg, plan.idealWeightKg, minSliderD) {
        (maxOf(plan.currentWeightKg, plan.healthyMaxKg, plan.idealWeightKg, goalWeightKg) + 15.0)
            .coerceIn(minSliderD + 20.0, 200.0)
    }
    val minSlider = minSliderD.toFloat()
    val maxSlider = maxSliderD.toFloat()
    val sliderVal = goalWeightKg.toFloat().coerceIn(minSlider, maxSlider)

    val animatedKcal by animateFloatAsState(
        targetValue = plan.targetKcal.toFloat(),
        animationSpec = tween(durationMillis = 320),
        label = "idealTargetKcal"
    )

    val directionBadge = when (plan.inferredGoal) {
        Goal.LOSE -> "کاهش ${Fa.weight(plan.weightDiffKg)} کیلوگرم"
        Goal.GAIN -> "افزایش ${Fa.weight(plan.weightDiffKg)} کیلوگرم"
        Goal.KEEP -> "حفظ و تثبیت وزن فعلی"
    }
    val directionColor = when (plan.inferredGoal) {
        Goal.LOSE -> Teal
        Goal.GAIN -> PurpleMacro
        Goal.KEEP -> EmeraldBright
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // کارت ۱: بازه وزن سالم + اسلایدر و دکمه‌های تنظیم وزن هدف ایده‌آل
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "تنظیم وزن ایده‌آل و هدف",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (plan.healthyMinKg > 0 && plan.healthyMaxKg > 0) {
                            Text(
                                "محدوده وزن سالم قد شما: ${Fa.weight(plan.healthyMinKg)} تا ${Fa.weight(plan.healthyMaxKg)} کیلوگرم",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (plan.idealWeightKg > 0) {
                        val alreadyIdeal = abs(goalWeightKg - plan.idealWeightKg) < 0.2
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (alreadyIdeal) Teal else MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, Teal.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onGoalWeightChange(plan.idealWeightKg)
                                }
                                .testTag("apply_ideal_weight_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    if (alreadyIdeal) Icons.Filled.CheckCircle else Icons.Filled.AutoAwesome,
                                    contentDescription = "اعمال وزن ایده‌آل",
                                    tint = if (alreadyIdeal) Color.White else Teal,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    "ایده‌آل ${Fa.weight(plan.idealWeightKg)}",
                                    color = if (alreadyIdeal) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // نمایش عدد وزن هدف + فاصله با وزن فعلی
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = directionColor.copy(alpha = if (isDark) 0.16f else 0.08f),
                    border = BorderStroke(1.dp, directionColor.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 12.dp, horizontal = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                Fa.weight(plan.goalWeightKg),
                                fontSize = 32.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = directionColor
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "کیلوگرم",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 5.dp)
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = directionColor.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    directionBadge,
                                    color = directionColor,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            if (plan.goalBmi > 0) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.surface
                                ) {
                                    Text(
                                        "BMI ${Fa.d(plan.goalBmi, 1)} (${plan.goalBmiLabel})",
                                        color = if (plan.isGoalUnderweight) Amber else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // کنترل اسلایدر و دکمه‌های −۰.۵ و +۰.۵ کیلوگرم
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .size(48.dp)
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val next = (round((goalWeightKg - 0.5) * 10) / 10).coerceAtLeast(minSlider.toDouble())
                                onGoalWeightChange(next)
                            }
                            .testTag("goal_weight_minus_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Remove, contentDescription = "کاهش نیم کیلوگرم", tint = MaterialTheme.colorScheme.onSurface)
                        }
                    }

                    Slider(
                        value = sliderVal,
                        onValueChange = { raw ->
                            val snapped = round(raw * 2.0) / 2.0
                            onGoalWeightChange(snapped)
                        },
                        valueRange = minSlider..maxSlider,
                        colors = SliderDefaults.colors(
                            thumbColor = directionColor,
                            activeTrackColor = directionColor,
                            inactiveTrackColor = directionColor.copy(alpha = 0.20f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp)
                            .testTag("goal_weight_slider")
                    )

                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .size(48.dp)
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val next = (round((goalWeightKg + 0.5) * 10) / 10).coerceAtMost(maxSlider.toDouble())
                                onGoalWeightChange(next)
                            }
                            .testTag("goal_weight_plus_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Add, contentDescription = "افزایش نیم کیلوگرم", tint = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }

                // انتخاب سرعت تغییر وزن هفتگی (وقتی کاهش یا افزایش وزن است)
                AnimatedVisibility(
                    visible = plan.inferredGoal != Goal.KEEP,
                    enter = fadeIn(tween(120)) + expandVertically(tween(120)),
                    exit = fadeOut(tween(90)) + shrinkVertically(tween(100))
                ) {
                    Column {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            if (plan.inferredGoal == Goal.LOSE) "سرعت کاهش وزن هفتگی:" else "سرعت افزایش وزن هفتگی:",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PacePresets.forEach { preset ->
                                val selected = abs(weeklyPaceKg - preset.paceKg) < 0.08
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) directionColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) directionColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 52.dp)
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onWeeklyPaceChange(preset.paceKg)
                                        }
                                        .testTag("pace_chip_${preset.paceKg}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 7.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            preset.title,
                                            fontSize = 11.5.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) directionColor else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            preset.subtitle,
                                            fontSize = 9.5.sp,
                                            color = if (selected) directionColor else MaterialTheme.colorScheme.onSurfaceVariant,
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
        }

        // کارت ۲: محاسبه خودکار کالری روزانه و ماکروها بر اساس وزن هدف
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, Teal.copy(alpha = 0.35f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                // نوار بالای گرادیان با کالری محاسبه‌شده
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(EmeraldDeep, Teal)))
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.LocalFireDepartment,
                                    contentDescription = null,
                                    tint = Color(0xFFA7F3D0),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    "کالری مورد نیاز روزانه شما",
                                    color = Color(0xFFD1FAE5),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            val deltaLabel = when {
                                plan.dailyDeltaKcal < -10 -> "کسر ${Fa.kcal(-plan.dailyDeltaKcal)} کالری نسبت به مصرف پایه (TDEE: ${Fa.kcal(plan.tdee)})"
                                plan.dailyDeltaKcal > 10 -> "مازاد +${Fa.kcal(plan.dailyDeltaKcal)} کالری نسبت به مصرف پایه (TDEE: ${Fa.kcal(plan.tdee)})"
                                else -> "مساوی با کالری نگهداری روزانه (TDEE: ${Fa.kcal(plan.tdee)})"
                            }
                            Text(
                                deltaLabel,
                                color = Color.White.copy(alpha = 0.86f),
                                fontSize = 11.sp
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                Fa.kcal(animatedKcal.toDouble()),
                                color = Color.White,
                                fontSize = 30.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                "کیلوکالری / روز",
                                color = Color(0xFFA7F3D0),
                                fontSize = 10.5.sp
                            )
                        }
                    }
                }

                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // سهم درشت‌مغذی‌ها
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MacroMiniBadge("پروتئین", "${Fa.kcal(plan.proteinG)} گرم", Teal, Modifier.weight(1f))
                        MacroMiniBadge("کربوهیدرات", "${Fa.kcal(plan.carbG)} گرم", Amber, Modifier.weight(1f))
                        MacroMiniBadge("چربی", "${Fa.kcal(plan.fatG)} گرم", PurpleMacro, Modifier.weight(1f))
                    }

                    // زمان تخمینی رسیدن به وزن ایده‌آل
                    if (plan.estimatedDays > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                        val estDate = JalaliDate.full(LocalDate.now().plusDays(plan.estimatedDays.toLong()))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Schedule,
                                contentDescription = null,
                                tint = Teal,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "زمان تقریبی رسیدن به ${Fa.weight(plan.goalWeightKg)} کیلوگرم: حدود ${Fa.num(plan.estimatedWeeks)} هفته (${Fa.num(plan.estimatedDays)} روز) — تا $estDate",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    // هشدار ایمنی در صورت برخورد به کف کالری سالم یا وزن هدف خیلی پایین
                    if (plan.hitSafetyFloor) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isDark) Amber.copy(alpha = 0.16f) else AmberSoft,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = Amber, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "برای حفظ سلامت بدن، کالری روزانه از حداقل ایمن (${Fa.kcal(plan.targetKcal)} کیلوکالری) کمتر نشد و سرعت واقعی حدود ${Fa.weight(plan.effectiveWeeklyChangeKg)} کیلوگرم در هفته محاسبه شد.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    if (plan.isGoalUnderweight) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isDark) Amber.copy(alpha = 0.16f) else AmberSoft,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = Amber, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "توجه: وزن هدف انتخابی کمتر از محدوده BMI سالم (${Fa.weight(plan.healthyMinKg)} کیلوگرم) است؛ پیشنهاد می‌کنیم وزن هدف را درون بازه سبز انتخاب کنید.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MacroMiniBadge(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.11f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                label,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                value,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = accent,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * کارت مدرن نمایش وضعیت اضافه وزن / کمبود وزن / تناسب و فاصله تا وزن ایده‌آل در صفحه خانه.
 */
@Composable
fun DashboardWeightGapCard(
    profile: UserProfile,
    onOpenIdealWeight: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!profile.isValid) return
    val isDark = isAppDark()
    val bmi = HealthCalc.bmi(profile.weightKg, profile.heightCm)
    val idealKg = HealthCalc.idealWeight(profile.heightCm, profile.gender)
    val (_, healthyMax) = HealthCalc.healthyWeightRange(profile.heightCm)
    val goalKg = if (profile.goalWeightKg > 0) profile.goalWeightKg else idealKg

    val isOverweight = bmi >= 25.0 || (healthyMax > 0 && profile.weightKg > healthyMax + 0.5)
    val isUnderweight = bmi in 1.0..18.49
    val overKg = (profile.weightKg - idealKg).coerceAtLeast(0.5)
    val underKg = (idealKg - profile.weightKg).coerceAtLeast(0.5)
    val gapToGoal = abs(profile.weightKg - goalKg)

    val accent = when {
        bmi >= 30.0 -> Color(0xFFEA580C)
        isOverweight -> Amber
        isUnderweight -> BlueWater
        else -> EmeraldBright
    }
    val headline = when {
        isOverweight -> "${Fa.weight(overKg)} کیلوگرم اضافه وزن دارید"
        isUnderweight -> "${Fa.weight(underKg)} کیلوگرم کمبود وزن دارید"
        else -> "در محدوده وزن ایده‌آل هستید ✨"
    }
    val subtitle = when {
        isOverweight -> "وزن هدف: ${Fa.weight(goalKg)} کیلوگرم • برای تنظیم مسیر کاهش وزن لمس کنید"
        isUnderweight -> "وزن هدف: ${Fa.weight(goalKg)} کیلوگرم • برای تنظیم افزایش وزن سالم لمس کنید"
        gapToGoal >= 0.4 -> "فاصله تا وزن هدف: ${Fa.weight(gapToGoal)} کیلوگرم • ایده‌آل ${Fa.weight(idealKg)} کیلو"
        else -> "تناسب اندام عالی • BMI ${Fa.d(bmi, 1)} (${HealthCalc.bmiLabel(bmi)})"
    }
    val ctaLabel = when {
        isOverweight -> "هدف کاهش"
        isUnderweight -> "هدف افزایش"
        else -> "هدف وزن"
    }

    val animatedMarker by animateFloatAsState(
        targetValue = ((bmi - 15.0) / 23.0).toFloat().coerceIn(0.03f, 0.97f),
        animationSpec = tween(durationMillis = 650),
        label = "dashboardWeightMarker"
    )
    val goalBmi = HealthCalc.bmi(goalKg, profile.heightCm)
    val goalMarker = ((goalBmi - 15.0) / 23.0).toFloat().coerceIn(0.05f, 0.95f)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accent.copy(alpha = if (isDark) 0.45f else 0.32f)),
        shadowElevation = 3.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable { onOpenIdealWeight() }
            .testTag("dashboard_weight_gap_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            accent.copy(alpha = if (isDark) 0.14f else 0.08f),
                            Color.Transparent
                        )
                    )
                )
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.MonitorWeight,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(Modifier.width(10.dp))

                Column(Modifier.weight(1f)) {
                    Text(
                        text = headline,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = ctaLabel,
                            color = if (isDark) accent else Color(0xFF0F172A).takeIf { accent == Amber } ?: accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = null,
                            tint = if (isDark) accent else Color(0xFF0F172A).takeIf { accent == Amber } ?: accent,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // نوار طیف مدرن وضعیت وزن (کمبود / سالم / اضافه وزن / چاقی) + نشانگر وزن فعلی و هدف
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(16.dp)
            ) {
                val barTop = size.height / 2f - 4.dp.toPx()
                val barHeight = 8.dp.toPx()
                val w = size.width

                // ۴ ناحیه طیف با گوشه‌های نرم
                val s1 = ((18.5f - 15f) / 23f) * w
                val s2 = ((25.0f - 18.5f) / 23f) * w
                val s3 = ((30.0f - 25.0f) / 23f) * w
                val s4 = (w - s1 - s2 - s3).coerceAtLeast(0f)

                drawRoundRect(
                    color = BlueWater.copy(alpha = 0.45f),
                    topLeft = Offset(0f, barTop),
                    size = Size(s1, barHeight),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
                drawRect(
                    color = EmeraldBright.copy(alpha = 0.65f),
                    topLeft = Offset(s1 + 2f, barTop),
                    size = Size((s2 - 4f).coerceAtLeast(0f), barHeight)
                )
                drawRect(
                    color = Amber.copy(alpha = 0.72f),
                    topLeft = Offset(s1 + s2 + 2f, barTop),
                    size = Size((s3 - 4f).coerceAtLeast(0f), barHeight)
                )
                drawRoundRect(
                    color = Red.copy(alpha = 0.65f),
                    topLeft = Offset(s1 + s2 + s3 + 2f, barTop),
                    size = Size((s4 - 2f).coerceAtLeast(0f), barHeight),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )

                // حلقه وزن هدف
                val gx = goalMarker * w
                drawCircle(
                    color = Color.White,
                    radius = 5.dp.toPx(),
                    center = Offset(gx, size.height / 2f)
                )
                drawCircle(
                    color = EmeraldDeep,
                    radius = 5.dp.toPx(),
                    center = Offset(gx, size.height / 2f),
                    style = Stroke(width = 2.dp.toPx())
                )

                // نشانگر وزن فعلی
                val cx = animatedMarker * w
                drawCircle(
                    color = accent.copy(alpha = 0.25f),
                    radius = 9.dp.toPx(),
                    center = Offset(cx, size.height / 2f)
                )
                drawCircle(
                    color = Color.White,
                    radius = 6.dp.toPx(),
                    center = Offset(cx, size.height / 2f)
                )
                drawCircle(
                    color = accent,
                    radius = 4.dp.toPx(),
                    center = Offset(cx, size.height / 2f)
                )
            }
        }
    }
}

