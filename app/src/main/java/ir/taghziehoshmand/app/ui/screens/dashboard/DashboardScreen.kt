package ir.taghziehoshmand.app.ui.screens.dashboard

import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BakeryDining
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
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
import ir.taghziehoshmand.app.core.SmartWaterGoal
import ir.taghziehoshmand.app.data.model.FoodSource
import ir.taghziehoshmand.app.data.model.MealType
import ir.taghziehoshmand.app.data.model.WaterLog
import ir.taghziehoshmand.app.data.prefs.Settings
import ir.taghziehoshmand.app.billing.AiAccessStatus
import ir.taghziehoshmand.app.ui.Routes
import ir.taghziehoshmand.app.ui.components.AnimatedFormSection
import ir.taghziehoshmand.app.ui.components.BazaarPremiumBottomSheet
import ir.taghziehoshmand.app.ui.components.DashboardBazaarBanner
import ir.taghziehoshmand.app.ui.components.DashboardWaterWaveCard
import ir.taghziehoshmand.app.ui.components.FeatureShowcaseOverlay
import ir.taghziehoshmand.app.ui.components.InfoStatCard
import ir.taghziehoshmand.app.ui.components.MiniWaterWaveBackdrop
import ir.taghziehoshmand.app.ui.components.MintWashBackground
import ir.taghziehoshmand.app.ui.components.NewUserDiscountBanner
import ir.taghziehoshmand.app.ui.components.PhotoCalorieSheet
import ir.taghziehoshmand.app.ui.components.ProfileAvatarImage
import ir.taghziehoshmand.app.ui.components.RingProgress
import ir.taghziehoshmand.app.ui.components.SproutMascot
import ir.taghziehoshmand.app.ui.components.StaggeredFadeSlide
import ir.taghziehoshmand.app.ui.components.StartupPermissionsDialog
import ir.taghziehoshmand.app.ui.components.hasAllRuntimePermissions
import ir.taghziehoshmand.app.ui.components.rememberEntranceVisible
import ir.taghziehoshmand.app.ui.components.rememberPhotoCalorieController
import ir.taghziehoshmand.app.ui.components.softContentFadeSlideSpec
import ir.taghziehoshmand.app.ui.theme.Amber
import ir.taghziehoshmand.app.ui.theme.AmberSoft
import ir.taghziehoshmand.app.ui.theme.BlueSoft
import ir.taghziehoshmand.app.ui.theme.BlueWater
import ir.taghziehoshmand.app.ui.theme.Emerald
import ir.taghziehoshmand.app.ui.theme.EmeraldBright
import ir.taghziehoshmand.app.ui.theme.EmeraldDeep
import ir.taghziehoshmand.app.ui.theme.EmeraldMint
import ir.taghziehoshmand.app.ui.theme.EmeraldSoft
import ir.taghziehoshmand.app.ui.theme.GreenSoft
import ir.taghziehoshmand.app.ui.theme.PurpleMacro
import ir.taghziehoshmand.app.ui.theme.PurpleSoft
import ir.taghziehoshmand.app.ui.theme.Teal
import ir.taghziehoshmand.app.ui.theme.TealGlow
import ir.taghziehoshmand.app.ui.theme.TealSoft
import ir.taghziehoshmand.app.ui.theme.ThemeMode
import ir.taghziehoshmand.app.ui.theme.isAppDark
import kotlinx.coroutines.launch

/** داشبورد اصلی با طراحی روشن نعنایی-زمردی، حلقه کالری متحرک و ماکروهای سه‌ستونه */
@Composable
fun DashboardScreen(nav: NavHostController) {
    val context = LocalContext.current
    val container = TaghzieApp.container(context)
    val scope = rememberCoroutineScope()
    val today = DayUtil.today()

    val profile by container.prefs.profileFlow.collectAsState(initial = null)
    val settings by container.prefs.settingsFlow.collectAsState(initial = Settings())
    val featureGuideSeen by container.prefs.featureGuideSeenFlow.collectAsState(initial = true)
    val permissionsPromptSeen by container.prefs.permissionsPromptSeenFlow.collectAsState(initial = true)
    val newUserOfferDismissed by container.prefs.newUserOfferDismissedFlow.collectAsState(initial = false)
    val accessStatus by container.billing.accessStatusFlow(today).collectAsState(initial = AiAccessStatus())
    val entries by container.mealDao.byDay(today).collectAsState(initial = emptyList())
    val kcal by container.mealDao.kcalSum(today).collectAsState(initial = 0.0)
    val protein by container.mealDao.proteinSum(today).collectAsState(initial = 0.0)
    val carb by container.mealDao.carbSum(today).collectAsState(initial = 0.0)
    val fat by container.mealDao.fatSum(today).collectAsState(initial = 0.0)
    val waterMl by container.waterDao.totalMl(today).collectAsState(initial = 0)
    val exerciseKcal by container.exerciseDao.kcalSum(today).collectAsState(initial = 0.0)
    val steps by container.stepDao.forDay(today).collectAsState(initial = null)

    val targets = profile?.targets()
    val hcEnabled by container.prefs.hcSyncFlow.collectAsState(initial = false)
    var hcBurned by remember { mutableStateOf<Double?>(null) }
    LaunchedEffect(hcEnabled) {
        if (hcEnabled && runCatching { container.healthConnect.available() }.getOrDefault(false)) {
            hcBurned = runCatching { container.healthConnect.readTodayActivity() }.getOrNull()?.first
        }
    }
    val activityKcal = if (hcEnabled && hcBurned != null) hcBurned!! else exerciseKcal
    val targetKcal = (targets?.targetKcal ?: 2000.0) + activityKcal
    val remaining = (targetKcal - kcal).coerceAtLeast(0.0)
    val pct = if (targetKcal > 0) ((kcal / targetKcal) * 100.0).toInt().coerceIn(0, 999) else 0
    val rawProgress = if (targetKcal > 0) (kcal / targetKcal).toFloat().coerceIn(0f, 1f) else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 750),
        label = "calorieRing"
    )
    val bmi = HealthCalc.bmi(profile?.weightKg ?: 0.0, profile?.heightCm ?: 0.0)
    val smartWaterGoal = SmartWaterGoal.compute(
        baseMl = profile?.waterGoalMl ?: 0,
        weightKg = profile?.weightKg ?: 0.0,
        exerciseKcal = activityKcal,
        month = java.time.LocalDate.now().monthValue
    ).totalMl

    var showPremiumSheet by remember { mutableStateOf(false) }
    var premiumQuotaHeadline by remember { mutableStateOf<String?>(null) }
    val canLogFoodAndWater = accessStatus.canLogFoodAndWater
    val openFoodWaterPaywall: () -> Unit = {
        premiumQuotaHeadline = "🔒 دوره تست ۲ روزه به پایان رسید؛ برای ادامه ثبت غذا و آب، یکی از پلن‌های اشتراک را تهیه کنید."
        showPremiumSheet = true
    }
    val photoController = rememberPhotoCalorieController(
        defaultMealType = container.ai.mealTypeByClock(
            settings.ramadanMode,
            settings.suhoorMinute,
            settings.iftarMinute
        )
    )

    val isDark = isAppDark()
    val entered = rememberEntranceVisible()

    MintWashBackground {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .padding(horizontal = 18.dp)
        ) {
            Spacer(Modifier.height(10.dp))

            // هدر بالایی: پروفایل و خوش‌آمدگویی + تغییر سریع تم روشن/تیره، یادآور و تنظیمات
            StaggeredFadeSlide(visible = entered, index = 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                // آواتار با حلقه سبز و نقطه وضعیت
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clickable { nav.navigate(Routes.PROFILE) },
                    contentAlignment = Alignment.Center
                ) {
                    ProfileAvatarImage(
                        avatarPath = profile?.avatarPath,
                        modifier = Modifier
                            .size(50.dp)
                            .border(2.dp, EmeraldBright, CircleShape),
                        iconSize = 28.dp
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .size(13.dp)
                            .clip(CircleShape)
                            .background(EmeraldBright)
                            .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                    )
                }

                Spacer(Modifier.width(10.dp))

                Column(Modifier.weight(1f)) {
                    val userName = profile?.name?.takeIf { it.isNotBlank() } ?: "دوست عزیز"
                    Text(
                        "سلام، $userName! 👋",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "امروز هم به هدفت نزدیک‌تر شو! • ${JalaliDate.full(DayUtil.date(today))}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.width(6.dp))

                // دکمه جابه‌جایی یک‌لمسی حالت روشن / تیره
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 2.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .minimumInteractiveComponentSize()
                            .clickable {
                                val nextMode = if (isDark) ThemeMode.LIGHT else ThemeMode.DARK
                                scope.launch { container.prefs.saveSettings(settings.copy(darkMode = nextMode)) }
                            }
                            .testTag("dashboard_theme_toggle_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (isDark) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                            contentDescription = if (isDark) "تغییر به حالت روشن" else "تغییر به حالت تیره",
                            tint = if (isDark) Amber else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }

                Spacer(Modifier.width(6.dp))

                // دکمه اعلان‌ها
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 2.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .minimumInteractiveComponentSize()
                            .clickable { nav.navigate("reminders") }
                            .testTag("dashboard_reminders_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.NotificationsNone,
                            contentDescription = "یادآورها",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(EmeraldBright)
                        )
                    }
                }

                Spacer(Modifier.width(6.dp))

                // دکمه تنظیمات
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 2.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .minimumInteractiveComponentSize()
                            .clickable { nav.navigate("settings") }
                            .testTag("dashboard_settings_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Settings,
                            contentDescription = "تنظیمات",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }
            }

            Spacer(Modifier.height(14.dp))

            // بنر حالت رمضان
            AnimatedFormSection(visible = entered && settings.ramadanMode) {
                Column {
                    var nowMinute by remember { mutableStateOf(java.time.LocalTime.now().let { it.hour * 60 + it.minute }) }
                    LaunchedEffect(Unit) {
                        while (true) {
                            nowMinute = java.time.LocalTime.now().let { it.hour * 60 + it.minute }
                            kotlinx.coroutines.delay(30_000)
                        }
                    }
                    val fasting = nowMinute >= settings.suhoorMinute && nowMinute < settings.iftarMinute
                    val targetMin = if (fasting) settings.iftarMinute
                    else if (nowMinute < settings.suhoorMinute) settings.suhoorMinute
                    else settings.suhoorMinute + 1440
                    val diffMin = (targetMin - nowMinute).coerceAtLeast(0)
                    val hh = diffMin / 60
                    val mm = diffMin % 60
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("🕌", fontSize = 22.sp)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    if (fasting) "حالت روزه — تا افطار ${Fa.num(hh)} ساعت و ${Fa.num(mm)} دقیقه"
                                    else "پنجره غذایی باز — تا سحر ${Fa.num(hh)} ساعت و ${Fa.num(mm)} دقیقه",
                                    color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 13.sp, fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "افطار ${settings.iftarLabel()} | سحر ${settings.suhoorLabel()}",
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f), fontSize = 11.sp
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }

            // بنر تخفیف ویژه ۴۸ ساعته کاربر جدید (تفاوت کامل با طراحی پیش‌فرض)
            AnimatedFormSection(visible = entered && accessStatus.hasNewUserOffer && !newUserOfferDismissed) {
                Column {
                    NewUserDiscountBanner(
                        offerEndMs = accessStatus.newUserOfferEndMs,
                        onOpenOffer = {
                            premiumQuotaHeadline = null
                            showPremiumSheet = true
                        },
                        onDismiss = {
                            scope.launch { container.prefs.setNewUserOfferDismissed(true) }
                        }
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }

            // حلقه بزرگ کالری روزانه (مطابق طراحی مرجع ۱ در حالت روشن و تیره)
            StaggeredFadeSlide(visible = entered, index = 2) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 6.dp,
                    modifier = Modifier.size(234.dp)
                ) {
                    Box(Modifier.fillMaxSize().padding(6.dp), contentAlignment = Alignment.Center) {
                        RingProgress(
                            progress = animatedProgress,
                            modifier = Modifier.fillMaxSize(),
                            strokeWidth = 17.dp,
                            gradientColors = when {
                                kcal > targetKcal * 1.08 -> listOf(Amber, Color(0xFFEA580C))
                                isDark -> listOf(TealGlow, EmeraldBright, Teal)
                                else -> listOf(Color(0xFF86EFAC), EmeraldBright, EmeraldDeep)
                            },
                            trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.38f)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Filled.Eco,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    Fa.kcal(kcal),
                                    color = if (kcal > targetKcal * 1.08) Amber else if (isDark) TealGlow else EmeraldDeep,
                                    fontSize = 38.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    lineHeight = 42.sp
                                )
                                Text(
                                    "/ ${Fa.kcal(targetKcal)} kcal",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Spacer(Modifier.height(6.dp))
                                HorizontalDivider(
                                    modifier = Modifier.width(104.dp),
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                                )
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    "${Fa.num(pct)}٪",
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "از هدف روزانه",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // پیام انگیزشی کوتاه زیر حلقه
                val statusLabel = when {
                    kcal > targetKcal * 1.08 -> "⚖️ کمی بالاتر از هدف — وعده بعدی سبک‌تر"
                    pct >= 85 -> "✨ نزدیک به هدف امروز • ${Fa.kcal(remaining)} کالری مانده"
                    else -> "✨ ادامه بده 💪 • ${Fa.kcal(remaining)} کالری باقی‌مانده"
                }
                AnimatedContent(
                    targetState = statusLabel,
                    transitionSpec = { softContentFadeSlideSpec() },
                    label = "dashboardStatusLabel"
                ) { labelText ->
                    Text(
                        labelText,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                }
                AnimatedFormSection(visible = activityKcal > 0.5) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "هدف پویا: + ${Fa.kcal(activityKcal)} کالری فعالیت امروز",
                            color = EmeraldBright,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
            }

            Spacer(Modifier.height(14.dp))

            // کارت سه‌ستونه درشت‌مغذی‌ها (پروتئین / کربوهیدرات / چربی) — مطابق طراحی مرجع ۱
            StaggeredFadeSlide(visible = entered, index = 3) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 3.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MacroColumnCell(
                        label = "پروتئین",
                        current = protein,
                        target = targets?.proteinG ?: 120.0,
                        accent = Color(0xFF0D9488),
                        softBg = if (isDark) Color(0xFF0D9488).copy(alpha = 0.2f) else TealSoft,
                        icon = Icons.Filled.FitnessCenter,
                        modifier = Modifier.weight(1f)
                    )
                    VerticalDivider(
                        modifier = Modifier.height(78.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                    )
                    MacroColumnCell(
                        label = "کربوهیدرات",
                        current = carb,
                        target = targets?.carbG ?: 250.0,
                        accent = Amber,
                        softBg = if (isDark) Amber.copy(alpha = 0.2f) else AmberSoft,
                        icon = Icons.Filled.BakeryDining,
                        modifier = Modifier.weight(1f)
                    )
                    VerticalDivider(
                        modifier = Modifier.height(78.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                    )
                    MacroColumnCell(
                        label = "چربی",
                        current = fat,
                        target = targets?.fatG ?: 70.0,
                        accent = PurpleMacro,
                        softBg = if (isDark) PurpleMacro.copy(alpha = 0.2f) else PurpleSoft,
                        icon = Icons.Filled.Opacity,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            }

            Spacer(Modifier.height(16.dp))

            // بخش اقدام سریع (۲×۲ کارت پاستیلی در روشن / شیشه‌ای رنگی در تیره + دکمه سریع گالری)
            StaggeredFadeSlide(visible = entered, index = 4) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Eco, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "اقدام سریع",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    if (canLogFoodAndWater) photoController.startGallery()
                                    else openFoodWaterPaywall()
                                }
                                .testTag("dashboard_photo_gallery_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.PhotoLibrary,
                                    contentDescription = "انتخاب عکس از گالری",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    if (canLogFoodAndWater) "از گالری" else "🔒 از گالری",
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        PastelQuickTile(
                            title = "ثبت غذا با دوربین",
                            subtitle = if (canLogFoodAndWater) "تخمین کالری از عکس" else "🔒 نیازمند خرید اشتراک",
                            bgColor = if (isDark) Teal.copy(alpha = 0.18f) else TealSoft,
                            iconBg = Teal,
                            icon = Icons.Filled.CameraAlt,
                            isDark = isDark,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dashboard_photo_camera_button"),
                            onClick = {
                                if (canLogFoodAndWater) photoController.startCamera()
                                else openFoodWaterPaywall()
                            }
                        )
                        PastelQuickTile(
                            title = "ثبت غذا",
                            subtitle = if (!canLogFoodAndWater) "🔒 دوره ۲ روزه تمام شد" else if (entries.isEmpty()) "وعده یا ثبت صوتی" else "${Fa.num(entries.size)} مورد امروز",
                            bgColor = if (isDark) EmeraldBright.copy(alpha = 0.16f) else Color(0xFFEAF7F0),
                            iconBg = EmeraldBright,
                            icon = Icons.Filled.Restaurant,
                            isDark = isDark,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dashboard_quick_food_button"),
                            onClick = {
                                if (canLogFoodAndWater) nav.navigate(Routes.FOOD)
                                else openFoodWaterPaywall()
                            }
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        PastelQuickTile(
                            title = "ورزش",
                            subtitle = if (exerciseKcal > 0) "${Fa.kcal(exerciseKcal)} کالری" else "فعالیت ثبت کن",
                            bgColor = if (isDark) Color(0xFF16A34A).copy(alpha = 0.16f) else GreenSoft,
                            iconBg = Color(0xFF16A34A),
                            icon = Icons.AutoMirrored.Filled.DirectionsRun,
                            isDark = isDark,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_exercise_card"),
                            onClick = { nav.navigate("exercise") }
                        )
                        PastelQuickTile(
                            title = "آب",
                            subtitle = if (!canLogFoodAndWater) "🔒 نیازمند خرید اشتراک" else if (waterMl > 0) "${Fa.num(waterMl)} ml" else "ثبت مصرف آب",
                            bgColor = if (isDark) BlueWater.copy(alpha = 0.16f) else BlueSoft,
                            iconBg = BlueWater,
                            icon = Icons.Filled.WaterDrop,
                            isDark = isDark,
                            waterProgress = (waterMl.toFloat() / smartWaterGoal.coerceAtLeast(1)).coerceIn(0f, 1f),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_water_card"),
                            onClick = {
                                if (canLogFoodAndWater) nav.navigate("water")
                                else openFoodWaterPaywall()
                            }
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    // چیپ‌های دسترسی سریع به جستجوی غذای ایرانی، ثبت غذا، عکس، برنامه غذایی، گالری و یادآورها
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuickShortcutChip(
                            if (canLogFoodAndWater) "🇮🇷 جستجوی غذای ایرانی" else "🔒 جستجوی غذای ایرانی",
                            Modifier.testTag("quick_iranian_food_chip")
                        ) {
                            if (canLogFoodAndWater) {
                                nav.navigate("foodSearch?meal=${ir.taghziehoshmand.app.core.IranianFoodQuickHelper.suggestMealTypeForHour()}")
                            } else {
                                openFoodWaterPaywall()
                            }
                        }
                        QuickShortcutChip(
                            if (canLogFoodAndWater) "📸 اسکن عکس غذا" else "🔒 اسکن عکس غذا",
                            Modifier.testTag("quick_photo_scan_chip")
                        ) {
                            if (canLogFoodAndWater) photoController.openEmptySheet()
                            else openFoodWaterPaywall()
                        }
                        QuickShortcutChip("🎯 هدف وزن ایده‌آل", Modifier.testTag("quick_ideal_weight_chip")) { nav.navigate("idealWeight") }
                        QuickShortcutChip(
                            if (canLogFoodAndWater) "🍽 ثبت دستی / صوتی غذا" else "🔒 ثبت دستی / صوتی غذا",
                            Modifier.testTag("quick_meal_card")
                        ) {
                            if (canLogFoodAndWater) nav.navigate(Routes.FOOD)
                            else openFoodWaterPaywall()
                        }
                        QuickShortcutChip("📋 برنامه غذایی", Modifier.testTag("quick_plan_card")) { nav.navigate("plan") }
                        QuickShortcutChip("🖼 گالری پیشرفت", Modifier.testTag("quick_gallery_card")) { nav.navigate("gallery") }
                        QuickShortcutChip("⏰ یادآورها", Modifier.testTag("quick_reminders_card")) { nav.navigate("reminders") }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // ویجت تعاملی مصرف آب با انیمیشن موج زنده و دکمه ثبت سریع یک لیوان
            StaggeredFadeSlide(visible = entered, index = 5) {
                DashboardWaterWaveCard(
                    totalMl = waterMl,
                    goalMl = smartWaterGoal,
                    locked = !canLogFoodAndWater,
                    onQuickAddGlass = {
                        if (!canLogFoodAndWater) {
                            openFoodWaterPaywall()
                        } else {
                            scope.launch {
                                container.waterDao.insert(WaterLog(dayId = today, ml = 250))
                                runCatching { ir.taghziehoshmand.app.service.HomeWidgetProvider.updateAll(context) }
                            }
                        }
                    },
                    onOpenWaterScreen = {
                        if (canLogFoodAndWater) nav.navigate("water")
                        else openFoodWaterPaywall()
                    }
                )
            }

            Spacer(Modifier.height(16.dp))

            // وعده‌های اخیر امروز (الهام‌گرفته از تصویر ۲)
            StaggeredFadeSlide(visible = entered, index = 6) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "وعده‌های امروز",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    if (canLogFoodAndWater) nav.navigate(Routes.FOOD)
                                    else openFoodWaterPaywall()
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (canLogFoodAndWater) "مشاهده همه" else "🔒 خرید اشتراک",
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 2.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (entries.isEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (canLogFoodAndWater) photoController.openEmptySheet()
                                        else openFoodWaterPaywall()
                                    }
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(if (canLogFoodAndWater) "📸" else "🔒", fontSize = 22.sp)
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        if (canLogFoodAndWater) "هنوز وعده‌ای ثبت نشده" else "ثبت وعده‌های غذایی قفل شده است",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        if (canLogFoodAndWater) "برای تخمین کالری با عکس یا ثبت غذا لمس کنید" else "دوره تست ۲ روزه تمام شد — برای ثبت غذا اشتراک تهیه کنید",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            Column(Modifier.padding(vertical = 6.dp)) {
                                val shown = entries.take(3)
                                shown.forEachIndexed { idx, e ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (canLogFoodAndWater) nav.navigate(Routes.FOOD)
                                                else openFoodWaterPaywall()
                                            }
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            Modifier
                                                .size(42.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                when (e.mealType) {
                                                    MealType.BREAKFAST -> "🥣"
                                                    MealType.LUNCH -> "🍲"
                                                    MealType.DINNER -> "🥗"
                                                    else -> "🍏"
                                                },
                                                fontSize = 20.sp
                                            )
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    MealType.names.getOrElse(e.mealType) { "وعده" },
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                if (e.source == FoodSource.AI_PHOTO) {
                                                    Spacer(Modifier.width(6.dp))
                                                    Box(
                                                        Modifier
                                                            .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(6.dp))
                                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                                    ) {
                                                        Text("AI", color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }
                                            Text(
                                                "${e.name} • ${Fa.gram(e.grams)} گرم",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                Fa.kcal(e.kcal),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text("kcal", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    if (idx < shown.lastIndex) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(horizontal = 14.dp),
                                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // کارت‌های وزن / قد / BMI
            StaggeredFadeSlide(visible = entered, index = 8) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    InfoStatCard(
                        label = "وزن فعلی",
                        value = Fa.weight(profile?.weightKg ?: 0.0),
                        emoji = "⚖️",
                        note = "کیلوگرم",
                        modifier = Modifier.weight(1f).testTag("dashboard_weight_card"),
                        onClick = { nav.navigate(Routes.PROFILE) }
                    )
                    InfoStatCard(
                        label = "قد",
                        value = Fa.num(profile?.heightCm?.toInt() ?: 0),
                        emoji = "📏",
                        note = "سانتی‌متر",
                        modifier = Modifier.weight(1f)
                    )
                    InfoStatCard(
                        label = "BMI",
                        value = Fa.d(bmi, 1),
                        emoji = "🧍",
                        note = HealthCalc.bmiLabel(bmi),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            AnimatedFormSection(visible = entered && (steps ?: 0) > 0) {
                Column {
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth().clickable { nav.navigate(Routes.PROGRESS) }
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("👟", fontSize = 20.sp)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "قدم‌های امروز",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("${Fa.num(steps ?: 0)} قدم", color = Emerald, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            StaggeredFadeSlide(visible = entered, index = 9) {
                DashboardBazaarBanner(onOpenSheet = {
                    premiumQuotaHeadline = null
                    showPremiumSheet = true
                })
            }

            Spacer(Modifier.height(22.dp))
        }
    }

    if (showPremiumSheet) {
        BazaarPremiumBottomSheet(
            quotaHeadline = premiumQuotaHeadline,
            onDismiss = { showPremiumSheet = false },
            onToast = { msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }
        )
    }

    PhotoCalorieSheet(
        controller = photoController,
        onOpenFoodSearch = { mealType, areaTenths, grams, query ->
            nav.navigate("foodSearch?meal=$mealType&area=$areaTenths&grams=$grams&q=${Uri.encode(query)}")
        }
    )

    val needsStartupPerms = profile != null && !permissionsPromptSeen && !hasAllRuntimePermissions(context)
    if (needsStartupPerms) {
        StartupPermissionsDialog(
            onDismiss = {
                scope.launch { container.prefs.setPermissionsPromptSeen(true) }
            },
            onCompleted = {
                scope.launch { container.prefs.setPermissionsPromptSeen(true) }
            }
        )
    } else if (profile != null && !featureGuideSeen) {
        FeatureShowcaseOverlay(
            userName = profile?.name.orEmpty(),
            onDismiss = {
                scope.launch { container.prefs.setFeatureGuideSeen(true) }
            }
        )
    }
}

@Composable
private fun MacroColumnCell(
    label: String,
    current: Double,
    target: Double,
    accent: Color,
    softBg: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    val rawP = if (target > 0) (current / target).toFloat().coerceIn(0f, 1f) else 0f
    val animP by animateFloatAsState(targetValue = rawP, animationSpec = tween(600), label = label)
    Column(
        modifier = modifier.padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(softBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            "${Fa.d(current, 0)}g",
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            "از ${Fa.num(target.toInt())}g",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(accent.copy(alpha = 0.18f))
        ) {
            Box(
                Modifier
                    .fillMaxWidth(animP)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(accent)
            )
        }
    }
}

@Composable
private fun PastelQuickTile(
    title: String,
    subtitle: String,
    bgColor: Color,
    iconBg: Color,
    icon: ImageVector,
    isDark: Boolean = false,
    waterProgress: Float? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .heightIn(min = 112.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(20.dp),
        color = bgColor,
        border = BorderStroke(1.dp, iconBg.copy(alpha = if (isDark) 0.38f else 0.22f))
    ) {
        Box(Modifier.fillMaxWidth()) {
            if (waterProgress != null) {
                MiniWaterWaveBackdrop(
                    progress = waterProgress,
                    modifier = Modifier.matchParentSize()
                )
            }
            // بافت ظریف دکوراتیو مشابه تصویر مرجع ۱
            Canvas(Modifier.matchParentSize()) {
                drawCircle(
                    color = iconBg.copy(alpha = 0.08f),
                    radius = 32f,
                    center = Offset(size.width * 0.18f, size.height * 0.85f)
                )
                drawCircle(
                    color = iconBg.copy(alpha = 0.06f),
                    radius = 18f,
                    center = Offset(size.width * 0.34f, size.height * 0.92f)
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 112.dp)
                    .padding(10.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(iconBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        color = if (isDark) MaterialTheme.colorScheme.onSurface else EmeraldDeep,
                        maxLines = 2,
                        lineHeight = 15.sp,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    subtitle,
                    fontSize = 10.5.sp,
                    color = if (isDark) MaterialTheme.colorScheme.onSurfaceVariant else EmeraldDeep.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun QuickShortcutChip(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
    ) {
        Text(
            label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
        )
    }
}
