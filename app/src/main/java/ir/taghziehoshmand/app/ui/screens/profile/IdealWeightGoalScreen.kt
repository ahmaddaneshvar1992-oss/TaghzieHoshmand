package ir.taghziehoshmand.app.ui.screens.profile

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import ir.taghziehoshmand.app.TaghzieApp
import ir.taghziehoshmand.app.core.ActivityLevel
import ir.taghziehoshmand.app.core.Fa
import ir.taghziehoshmand.app.core.HealthCalc
import ir.taghziehoshmand.app.ui.components.AnimatedFormSection
import ir.taghziehoshmand.app.ui.components.CurvedHeader
import ir.taghziehoshmand.app.ui.components.IdealWeightPlannerCard
import ir.taghziehoshmand.app.ui.components.PrimaryButton
import ir.taghziehoshmand.app.ui.components.StaggeredFadeSlide
import ir.taghziehoshmand.app.ui.components.rememberEntranceVisible
import ir.taghziehoshmand.app.ui.theme.Green
import ir.taghziehoshmand.app.ui.theme.Teal
import kotlinx.coroutines.launch

/**
 * صفحه اختصاصی تنظیم هدف وزن ایده‌آل و محاسبه خودکار کالری مورد نیاز روزانه بر اساس آن.
 */
@Composable
fun IdealWeightGoalScreen(nav: NavHostController) {
    val context = LocalContext.current
    val container = TaghzieApp.container(context)
    val scope = rememberCoroutineScope()

    val profile by container.prefs.profileFlow.collectAsState(initial = null)
    var loaded by remember { mutableStateOf(false) }
    var goalWeightKg by remember { mutableDoubleStateOf(68.0) }
    var weeklyPaceKg by remember { mutableDoubleStateOf(0.5) }
    var activity by remember { mutableStateOf(ActivityLevel.SEDENTARY) }
    var showActivityPicker by remember { mutableStateOf(false) }
    var savedMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(profile) {
        val p = profile ?: return@LaunchedEffect
        if (!loaded) {
            loaded = true
            val defaultIdeal = HealthCalc.idealWeight(p.heightCm, p.gender)
            goalWeightKg = if (p.goalWeightKg > 0) p.goalWeightKg else if (defaultIdeal > 0) defaultIdeal else p.weightKg
            weeklyPaceKg = if (p.weeklyPaceKg in 0.2..1.0) p.weeklyPaceKg else 0.5
            activity = p.activity
        }
    }

    val p = profile
    val plan = if (p != null && p.isValid) {
        HealthCalc.planForGoalWeight(
            currentWeightKg = p.weightKg,
            heightCm = p.heightCm,
            age = p.age,
            gender = p.gender,
            level = activity,
            goalWeightKg = goalWeightKg,
            requestedWeeklyPaceKg = weeklyPaceKg
        )
    } else null

    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(loaded) {
        if (loaded) entered = true
    }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(120)
        entered = true
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
    ) {
        CurvedHeader(
            title = "هدف وزن ایده‌آل",
            subtitle = "محاسبه خودکار کالری مورد نیاز روزانه",
            showBack = true,
            onBack = { nav.popBackStack() }
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(14.dp))

            if (p == null && !entered) {
                // انتظار کوتاه برای بارگذاری اولیه از DataStore بدون پرش صفحه
                Spacer(Modifier.height(1.dp))
            } else if (p == null || !p.isValid || plan == null) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "ابتدا قد، وزن و سن خود را در پروفایل بدنی تکمیل کنید.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            } else {
                // خلاصه وضعیت فعلی کاربر + انتخاب سریع سطح فعالیت
                StaggeredFadeSlide(visible = entered, index = 0) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("وزن فعلی", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    "${Fa.weight(p.weightKg)} کیلوگرم",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("قد", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    "${Fa.num(p.heightCm.toInt())} سانتی‌متر",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("BMI فعلی", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                val curBmi = HealthCalc.bmi(p.weightKg, p.heightCm)
                                Text(
                                    Fa.d(curBmi, 1),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = Teal
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { showActivityPicker = true }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("سطح فعالیت:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                activity.label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Teal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text("✏️", fontSize = 13.sp)
                        }
                    }
                }
                }

                Spacer(Modifier.height(12.dp))

                StaggeredFadeSlide(visible = entered, index = 1) {
                    IdealWeightPlannerCard(
                        plan = plan,
                        goalWeightKg = goalWeightKg,
                        weeklyPaceKg = weeklyPaceKg,
                        onGoalWeightChange = {
                            goalWeightKg = it
                            savedMessage = null
                        },
                        onWeeklyPaceChange = {
                            weeklyPaceKg = it
                            savedMessage = null
                        }
                    )
                }

                AnimatedFormSection(visible = savedMessage != null) {
                    savedMessage?.let { msg ->
                        Column {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                msg,
                                color = Green,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                StaggeredFadeSlide(visible = entered, index = 2) {
                    PrimaryButton(
                        text = "ذخیره هدف وزن و تنظیم کالری روزانه",
                        emoji = "🎯",
                        modifier = Modifier.testTag("save_ideal_weight_goal_button"),
                        onClick = {
                            scope.launch {
                                val updated = p.copy(
                                    goalWeightKg = plan.goalWeightKg,
                                    activity = activity,
                                    goal = plan.inferredGoal,
                                    weeklyPaceKg = weeklyPaceKg,
                                    targetKcal = plan.targetKcal,
                                    proteinG = plan.proteinG,
                                    carbG = plan.carbG,
                                    fatG = plan.fatG,
                                    waterGoalMl = plan.waterGoalMl
                                )
                                container.prefs.saveProfile(updated)
                                runCatching { ir.taghziehoshmand.app.service.HomeWidgetProvider.updateAll(context) }
                                savedMessage = "هدف وزن ${Fa.weight(plan.goalWeightKg)} کیلوگرم و کالری روزانه ${Fa.kcal(plan.targetKcal)} کیلوکالری ذخیره شد ✅"
                            }
                        }
                    )
                }

                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showActivityPicker) {
        AlertDialog(
            onDismissRequest = { showActivityPicker = false },
            title = { Text("سطح فعالیت") },
            text = {
                Column {
                    ActivityLevel.entries.forEach { lvl ->
                        val selected = lvl == activity
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) Teal.copy(alpha = 0.12f) else Color.Transparent)
                                .clickable {
                                    activity = lvl
                                    savedMessage = null
                                    showActivityPicker = false
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                lvl.label,
                                modifier = Modifier.weight(1f),
                                color = if (selected) Teal else MaterialTheme.colorScheme.onSurface
                            )
                            if (selected) Text("✓", color = Teal, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showActivityPicker = false }) { Text("بستن") } }
        )
    }
}
