package ir.taghziehoshmand.app.ui.screens.settings

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.navigation.NavHostController
import ir.taghziehoshmand.app.TaghzieApp
import ir.taghziehoshmand.app.ai.OfflineSpeechModel
import ir.taghziehoshmand.app.core.DayUtil
import ir.taghziehoshmand.app.data.prefs.AiConfig
import ir.taghziehoshmand.app.core.Fa
import ir.taghziehoshmand.app.data.prefs.Settings
import ir.taghziehoshmand.app.ui.components.BazaarPremiumCard
import ir.taghziehoshmand.app.ui.components.CurvedHeader
import ir.taghziehoshmand.app.ui.components.FaTextField
import ir.taghziehoshmand.app.ui.components.PrimaryButton
import ir.taghziehoshmand.app.ui.components.SectionTitle
import ir.taghziehoshmand.app.ui.components.SupportContactCard
import ir.taghziehoshmand.app.ui.screens.profile.ChoiceChip
import ir.taghziehoshmand.app.ui.theme.Green
import ir.taghziehoshmand.app.ui.theme.Navy
import ir.taghziehoshmand.app.ui.theme.Teal
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** تنظیمات: ظاهر، موتور گفتار آفلاین، خروجی گزارش، پشتیبان‌گیری، Health Connect */
@Composable
fun SettingsScreen(nav: NavHostController) {
    val context = LocalContext.current
    val container = TaghzieApp.container(context)
    val scope = rememberCoroutineScope()

    val settings by container.prefs.settingsFlow.collectAsState(initial = Settings())
    val profile by container.prefs.profileFlow.collectAsState(initial = null)
    val hcSync by container.prefs.hcSyncFlow.collectAsState(initial = false)
    var toast by remember { mutableStateOf<String?>(null) }
    // نسخهٔ ۱.۱۰: پیکربندی اختیاری سرویس ابری هوش مصنوعی
    var aiBase by remember(settings.ai.baseUrl) { mutableStateOf(settings.ai.baseUrl) }
    var aiKey by remember { mutableStateOf("") }
    var aiModel by remember(settings.ai.model) { mutableStateOf(settings.ai.model) }
    var suhoorText by remember(settings.suhoorMinute) { mutableStateOf(settings.suhoorLabel()) }
    var iftarText by remember(settings.iftarMinute) { mutableStateOf(settings.iftarLabel()) }

    // دورهٔ گزارش خروجی (نسخهٔ ۱.۶): هفتگی برای پزشک یا ۳۰ روز اخیر
    var reportDays by remember { mutableStateOf(30) }

    val hcAvailable = container.healthConnect.available()

    // پشتیبان‌گیری و بازیابی
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = container.export.backupTo(uri)
                toast = if (ok) "پشتیبان‌گیری کامل شد ✅" else "پشتیبان‌گیری ناموفق بود"
            }
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = container.export.restoreFrom(uri)
                toast = if (ok) "داده‌ها بازیابی شد ✅" else "فایل پشتیبان معتبر نیست"
            }
        }
    }

    // مجوز Health Connect
    val hcPermissions = setOf(
        HealthPermission.getWritePermission(WeightRecord::class),
        HealthPermission.getWritePermission(HydrationRecord::class),
        HealthPermission.getWritePermission(TotalCaloriesBurnedRecord::class),
        HealthPermission.getWritePermission(StepsRecord::class),
        // خواندن برای هدف کالری پویا (نسخه ۱.۵)
        HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(StepsRecord::class)
    )
    val hcPermissionLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { toast = "پاسخ مجوزهای Health Connect ثبت شد؛ اکنون می‌توانید همگام‌سازی کنید" }

    // مجوز نوتیفیکیشن
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        toast = if (it) "مجوز نوتیفیکیشن داده شد" else "بدون این مجوز یادآورها نمایش داده نمی‌شوند"
    }

    LaunchedEffect(toast) {
        if (toast != null) {
            delay(3500)
            toast = null
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize()) {
            CurvedHeader(title = "تنظیمات", showBack = true, onBack = { nav.popBackStack() })
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(14.dp))

            // نسخه ویژه کافه‌بازار (Poolakey)
            SectionTitle("نسخه ویژه کافه‌بازار 👑")
            BazaarPremiumCard(onToast = { toast = it })

            Spacer(Modifier.height(16.dp))

            // ظاهر
            SectionTitle("ظاهر و پوسته")
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(14.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(
                            "روشن ☀️" to ir.taghziehoshmand.app.ui.theme.ThemeMode.LIGHT,
                            "تیره 🌙" to ir.taghziehoshmand.app.ui.theme.ThemeMode.DARK,
                            "سیستم" to ir.taghziehoshmand.app.ui.theme.ThemeMode.SYSTEM
                        ).forEach { (label, mode) ->
                            ChoiceChip(label, settings.darkMode == mode, Modifier.weight(1f)) {
                                scope.launch {
                                    container.prefs.saveSettings(settings.copy(darkMode = mode))
                                    toast = when (mode) {
                                        ir.taghziehoshmand.app.ui.theme.ThemeMode.LIGHT -> "تم روشن (سفید) فعال شد ☀️"
                                        ir.taghziehoshmand.app.ui.theme.ThemeMode.DARK -> "تم تیره (دارک) فعال شد 🌙"
                                        ir.taghziehoshmand.app.ui.theme.ThemeMode.SYSTEM -> "تم هماهنگ با سیستم فعال شد"
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "حالت پیش‌فرض هنگام نصب روشن (سفید) است؛ هر زمان بخواهید می‌توانید به حالت تیره تغییر دهید.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    // رنگ پویا (Material You) — اندروید ۱۲ و بالاتر
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("رنگ پویا (Material You)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                if (android.os.Build.VERSION.SDK_INT >= 31)
                                    "رنگ‌های اپ از کاغذدیسی سیستم شما پیروی می‌کند"
                                else
                                    "فقط در اندروید ۱۲ و بالاتر در دسترس است",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.dynamicColor,
                            enabled = android.os.Build.VERSION.SDK_INT >= 31,
                            onCheckedChange = { on ->
                                scope.launch { container.prefs.saveSettings(settings.copy(dynamicColor = on)) }
                                toast = if (on) "رنگ پویا فعال شد ✅" else "تم سازمانی پیش‌فرض فعال شد"
                            },
                            colors = SwitchDefaults.colors(checkedTrackColor = Teal)
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // حالت رمضان (نسخه ۱.۵)
            SectionTitle("حالت رمضان 🌙")
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(14.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("فعال‌سازی حالت رمضان", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "پنجره غذایی افطار تا سحر؛ پیشنهادها و توزیع آب با روزه‌داری هماهنگ می‌شود",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.ramadanMode,
                            onCheckedChange = { on ->
                                scope.launch { container.prefs.saveSettings(settings.copy(ramadanMode = on)) }
                                toast = if (on) "حالت رمضان فعال شد ✅" else "حالت رمضان غیرفعال شد"
                            },
                            colors = SwitchDefaults.colors(checkedTrackColor = Teal)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        androidx.compose.material3.OutlinedTextField(
                            value = suhoorText,
                            onValueChange = { suhoorText = it },
                            label = { Text("سحر (مثل ۰۴:۳۰)") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true
                        )
                        androidx.compose.material3.OutlinedTextField(
                            value = iftarText,
                            onValueChange = { iftarText = it },
                            label = { Text("افطار (مثل ۱۸:۱۵)") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    PrimaryButton(
                        text = "ذخیره ساعت سحر و افطار",
                        emoji = "🕌",
                        container = Navy,
                        onClick = {
                            val suhoor = parseClockMinutes(suhoorText)
                            val iftar = parseClockMinutes(iftarText)
                            if (suhoor == null || iftar == null) {
                                toast = "قالب ساعت درست نیست؛ مثل ۰۴:۳۰ وارد کنید"
                            } else if (iftar <= suhoor) {
                                toast = "افطار باید بعد از سحر باشد"
                            } else {
                                scope.launch {
                                    container.prefs.saveSettings(settings.copy(suhoorMinute = suhoor, iftarMinute = iftar))
                                    toast = "ساعات پنجره غذایی ذخیره شد ✅"
                                }
                            }
                        }
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "پنجره فعلی: افطار ${settings.iftarLabel()} تا سحر ${settings.suhoorLabel()} — در صفحه آب، یادآورها فقط داخل همین پنجره تنظیم می‌شوند.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // امنیت — تنظیم رمز ۴ رقمی اختیاری و اثر انگشت
            SectionTitle("امنیت و قفل برنامه 🔐")
            val pinSaved by container.prefs.pinFlow.collectAsState(initial = null)
            SecuritySettingsCard(
                pinSaved = pinSaved,
                settings = settings,
                onToast = { toast = it }
            )

            Spacer(Modifier.height(16.dp))

            // یادآوری دوره‌ای هر ۲ ساعت (نسخه ۱.۵.۱)
            SectionTitle("یادآوری دوره‌ای ⏰")
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(14.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("یادآور نوتیفیکیشن هر ۲ ساعت", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "هر دو ساعت یک نوتیفیکیشن برای ثبت غذا، آب یا ورزش — فقط بین ۸ صبح تا ۱۱ شب، حتی وقتی اپ بسته است",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.periodicReminder,
                            onCheckedChange = { on ->
                                scope.launch {
                                    container.prefs.saveSettings(settings.copy(periodicReminder = on))
                                    ir.taghziehoshmand.app.service.PeriodicReminder.apply(context, on)
                                    toast = if (on) "یادآور هر ۲ ساعت فعال شد ✅" else "یادآور دوره‌ای خاموش شد"
                                }
                            },
                            colors = SwitchDefaults.colors(checkedTrackColor = Teal)
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // یادآور هوشمند وعده — یادگیری از ساعت‌های واقعی غذاخوردن (نسخهٔ ۱.۷)
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(14.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("یادآور هوشمند وعده ⏰", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "به‌جای فاصلهٔ ثابت، ساعت‌های معمول صبحانه/ناهار/شام شما از ۱۴ روز گذشته یاد گرفته می‌شود و دقیقاً همان ساعت‌ها نوتیفیکیشن می‌آید؛ اگر همان وعده را ثبت کرده باشید، ارسال نمی‌شود. فعال‌شدن آن جایگزین یادآور ثابت هر ۲ ساعت می‌شود",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            var smartSummary by remember { mutableStateOf<String?>(null) }
                            LaunchedEffect(settings.smartMealReminder) {
                                smartSummary = runCatching {
                                    ir.taghziehoshmand.app.service.SmartMealReminder.summaryFa(context)
                                }.getOrNull()
                            }
                            smartSummary?.let {
                                Spacer(Modifier.height(4.dp))
                                Text("ساعت‌های فعلی: $it", style = MaterialTheme.typography.bodySmall, color = Teal)
                            }
                        }
                        Switch(
                            checked = settings.smartMealReminder,
                            onCheckedChange = { on ->
                                scope.launch {
                                    container.prefs.saveSettings(settings.copy(smartMealReminder = on))
                                    if (on) {
                                        ir.taghziehoshmand.app.service.PeriodicReminder.cancel(context)
                                        ir.taghziehoshmand.app.service.SmartMealReminder.schedule(context)
                                    } else {
                                        ir.taghziehoshmand.app.service.SmartMealReminder.cancel(context)
                                    }
                                    toast = if (on) "یادآور هوشمند وعده فعال شد ✅" else "یادآور هوشمند خاموش شد"
                                }
                            },
                            colors = SwitchDefaults.colors(checkedTrackColor = Teal)
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // هوش مصنوعی — متصل مستقیم به GLM-4.7-Flash (متنی) و GLM-4.6V-Flash (عکس غذا) + آفلاین هوشمند
            SectionTitle("هوش مصنوعی (GLM رایگان + آفلاین)")
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        "چت، تحلیل هفتگی و پردازش گفتار با مدل متنی رایگان GLM-4.7-Flash و تخمین کالری از عکس غذا با مدل بینایی رایگان GLM-4.6V-Flash انجام می‌شود. در صورت قطع اینترنت یا نبود کلید، پایگاه دانش داخلی و برآوردگر آفلاین بشقاب فعال می‌شوند.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChoiceChip("⚡ GLM-4.7-Flash + آفلاین", settings.aiConsent != "offline", Modifier.weight(1f)) {
                            scope.launch { container.prefs.setAiConsent("online"); toast = "حالت GLM-4.7-Flash متنی فعال شد — بدون اینترنت خودکار آفلاین می‌شود" }
                        }
                        ChoiceChip("📵 فقط آفلاین", settings.aiConsent == "offline", Modifier.weight(1f)) {
                            scope.launch { container.prefs.setAiConsent("offline"); toast = "حالت فقط‌آفلاین — هیچ داده‌ای ارسال نمی‌شود" }
                        }
                    }
                    if (settings.aiConsent != "offline") {
                        Spacer(Modifier.height(10.dp))
                        PrimaryButton(
                            text = "تست اتصال GLM-4.7-Flash",
                            emoji = "🔌",
                            onClick = { scope.launch { toast = container.ai.pingService() } }
                        )
                        var showAdvancedAi by remember { mutableStateOf(false) }
                        TextButton(
                            onClick = { showAdvancedAi = !showAdvancedAi },
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                        ) {
                            Text(
                                if (showAdvancedAi) "بستن تنظیمات پیشرفته کلید و سرور ▲" else "تنظیم کلید شخصی یا سرور سفارشی (اختیاری) ▼",
                                color = Teal,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        }
                        if (showAdvancedAi) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "فقط در صورتی پر کنید که بخواهید کلید شخصی Z.ai/Zhipu یا سرور OpenAI-compatible دیگری وارد کنید (برای بازگشت به پیش‌فرض GLM-4.7-Flash، فیلدها را خالی و ذخیره کنید):",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            FaTextField(value = aiBase, onValueChange = { aiBase = it }, label = "آدرس سرویس — فقط https پذیرفته می‌شود")
                            Spacer(Modifier.height(6.dp))
                            FaTextField(value = aiKey, onValueChange = { aiKey = it }, label = "کلید API (با Keystore رمزنگاری می‌شود)")
                            Spacer(Modifier.height(6.dp))
                            FaTextField(value = aiModel, onValueChange = { aiModel = it }, label = "نام مدل (پیش‌فرض: glm-4.7-flash)")
                            Spacer(Modifier.height(8.dp))
                            PrimaryButton(
                                text = "ذخیرهٔ تنظیمات",
                                emoji = "💾",
                                onClick = {
                                    val clean = { s: String -> s.replace(Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2066-\\u2069\\u00AD]"), "").trim() }
                                    val base = clean(aiBase)
                                    val mdl = clean(aiModel)
                                    aiBase = base
                                    aiModel = mdl
                                    if (base.isNotBlank() && !base.startsWith("https://")) {
                                        toast = "آدرس سرویس باید با https:// شروع شود"
                                    } else scope.launch {
                                        try {
                                            if (base.isBlank() && mdl.isBlank() && aiKey.isBlank()) {
                                                container.prefs.setApiKey("")
                                                container.prefs.saveSettings(settings.copy(ai = AiConfig()))
                                                aiKey = ""
                                                toast = "بازگشت به تنظیمات پیش‌فرض GLM-4.7-Flash ✅"
                                            } else {
                                                if (aiKey.isNotBlank()) container.prefs.setApiKey(aiKey)
                                                container.prefs.saveSettings(
                                                    settings.copy(
                                                        ai = AiConfig(
                                                            baseUrl = base.ifBlank { AiConfig.GLM_BASE_URL },
                                                            model = mdl.ifBlank { AiConfig.GLM_MODEL }
                                                        )
                                                    )
                                                )
                                                aiKey = ""
                                                toast = "✅ تنظیمات ذخیره شد — دکمه تست اتصال را بزنید"
                                            }
                                        } catch (e: Exception) {
                                            aiKey = ""
                                            toast = "⛔ خطا در ذخیرهٔ پیکربندی: ${e.message ?: e.javaClass.simpleName}"
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // موتور گفتار آفلاین فارسی (نسخهٔ ۱.۵.۳) — مدل اختیاری Vosk
            SectionTitle("موتور گفتار آفلاین فارسی 🎙")
            SpeechModelCard()

            Spacer(Modifier.height(16.dp))

            // خروجی گزارش
            SectionTitle("خروجی گزارش")
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(14.dp)) {
                    Text("دورهٔ گزارش (وعده‌ها، وزن، آب و ورزش):", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    // انتخاب دوره — گزارش هفتگی برای پزشک یا ۳۰ روز اخیر (نسخهٔ ۱.۶)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(7 to "هفتگی (۷ روز) 📅", 30 to "۳۰ روز اخیر 📆").forEach { (days, label) ->
                            val selected = reportDays == days
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(if (selected) Teal else MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(14.dp))
                                    .clickable { reportDays = days }
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    label,
                                    fontSize = 12.sp,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            Modifier.weight(1f).background(Teal, RoundedCornerShape(12.dp)).clickable {
                                scope.launch {
                                    val f = container.export.exportPdf(DayUtil.today() - (reportDays - 1), DayUtil.today())
                                    if (f != null) share(context, container.export.shareIntent(f, "application/pdf"))
                                    else toast = "داده‌ای برای گزارش وجود ندارد"
                                }
                            }.padding(horizontal = 6.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) { Text("PDF 📄", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        Box(
                            Modifier.weight(1f).background(Navy, RoundedCornerShape(12.dp)).clickable {
                                scope.launch {
                                    val f = container.export.exportXlsx(DayUtil.today() - (reportDays - 1), DayUtil.today())
                                    if (f != null) share(context, container.export.shareIntent(f, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                                    else toast = "داده‌ای برای گزارش وجود ندارد"
                                }
                            }.padding(horizontal = 6.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) { Text("Excel 📊", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        Box(
                            Modifier.weight(1f).background(Color(0xFF10B981), RoundedCornerShape(12.dp)).clickable {
                                scope.launch {
                                    val f = container.export.exportCsv(DayUtil.today() - (reportDays - 1), DayUtil.today())
                                    if (f != null) share(context, container.export.shareIntent(f, "text/csv"))
                                    else toast = "داده‌ای برای گزارش وجود ندارد"
                                }
                            }.padding(horizontal = 6.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) { Text("CSV 📃", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // پشتیبان‌گیری ابری گوگل + فایل محلی JSON
            SectionTitle("پشتیبان‌گیری ابری و بازیابی ☁️")
            GoogleCloudBackupCard(
                settings = settings,
                onToast = { toast = it }
            )
            Spacer(Modifier.height(10.dp))
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(14.dp)) {
                    Text("پشتیبان‌گیری محلی (فایل JSON): کل داده‌های شما روی حافظه گوشی ذخیره یا بازیابی می‌شود.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f).background(Teal, RoundedCornerShape(12.dp)).clickable {
                            backupLauncher.launch("taghzie_backup.json")
                        }.padding(horizontal = 8.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
                            Text("پشتیبان فایل 💾", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Box(Modifier.weight(1f).background(Navy, RoundedCornerShape(12.dp)).clickable {
                            restoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        }.padding(horizontal = 8.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
                            Text("بازیابی فایل ♻️", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Health Connect
            SectionTitle("همگام‌سازی سلامت (Google Fit / Health Connect)")
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        if (hcAvailable) "Health Connect روی این دستگاه فعال است. وزن، آب، کالری ورزشی و قدم‌ها می‌توانند در آن ثبت شوند."
                        else "اپ Health Connect روی این دستگاه نصب نیست. از فروشگاه Play آن را نصب کنید؛ این سرویس جایگزین رسمی Google Fit در اندروید جدید است.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (hcAvailable) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFFF59E0B)
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("ثبت خودکار داده‌ها در Health Connect", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = hcSync,
                            onCheckedChange = { v -> scope.launch { container.prefs.setHcSync(v) } },
                            colors = SwitchDefaults.colors(checkedTrackColor = Teal)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f).background(Teal, RoundedCornerShape(12.dp)).clickable {
                            hcPermissionLauncher.launch(hcPermissions)
                        }.padding(horizontal = 8.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
                            Text("دریافت مجوزها 🔑", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Box(Modifier.weight(1f).background(Green, RoundedCornerShape(12.dp)).clickable {
                            // همگام‌سازی به مجوزهای Health Connect نیاز دارد — از دکمه «دریافت مجوزها» گرفته می‌شود
                            scope.launch {
                                val res = container.healthConnect.syncDay(DayUtil.today())
                                toast = res.message
                            }
                        }.padding(horizontal = 8.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
                            Text("همگام‌سازی امروز 🔄", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // یادآورها و نوتیفیکیشن
            SectionTitle("یادآورها و نوتیفیکیشن")
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(14.dp)) {
                    TextButton(onClick = { nav.navigate("reminders") }) {
                        Text("⏰ مدیریت یادآورها (وعده غذایی، آب، وزن)", color = Teal, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = {
                        if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }) {
                        Text("🔔 درخواست مجوز نوتیفیکیشن", color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // پشتیبانی و ارتباط مستقیم با جیمیل
            SectionTitle("پشتیبانی و ارتباط با ما 💬")
            SupportContactCard(
                userName = profile?.name.orEmpty(),
                onToast = { toast = it }
            )

            Spacer(Modifier.height(16.dp))

            // درباره
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.padding(14.dp)) {
                    Text("درباره «تغذیه هوشمند»", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(6.dp))
                    Text("نسخه ${Fa.num(ir.taghziehoshmand.app.BuildConfig.VERSION_NAME)} — کاملاً فارسی با هوش مصنوعی متنی GLM-4.7-Flash، تخمین کالری عکس غذا با GLM-4.6V-Flash، چت هوشمند، ثبت صوتی و بارکد غذا، موتور گفتار و پایگاه دانش آفلاین، یادآور هوشمند وعده و آب، گزارش PDF و Excel پزشکی.", style = MaterialTheme.typography.bodySmall)
                }
            }

            Spacer(Modifier.navigationBarsPadding().height(24.dp))
        }
        }
        AnimatedVisibility(
            visible = toast != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 16.dp)
        ) {
            toast?.let { msg ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.inverseSurface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                    modifier = Modifier.clickable { toast = null }
                ) {
                    Text(
                        msg,
                        color = MaterialTheme.colorScheme.inverseOnSurface,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }
        }
    }
}

/** کارت مدیریت مدل گفتار آفلاین فارسی (Vosk) — دانلود اختیاری ۱٫۷ گیگابایتی */
@Composable
private fun SpeechModelCard() {
    val context = LocalContext.current
    val st by OfflineSpeechModel.status.collectAsState()
    LaunchedEffect(Unit) { OfflineSpeechModel.resumePending(context) }
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(14.dp)) {
            Text(
                "اگر ثبت صوتی غذا پیام «گفتار ناموفق بود» می‌دهد، سرویس گفتار گوگل روی گوشی شما در دسترس نیست. با دانلود این مدل، تشخیص گفتار کاملاً روی خود دستگاه و حتی بدون اینترنت انجام می‌شود — یک بار دانلود، همیشه آفلاین.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            when (val s = st) {
                is OfflineSpeechModel.Status.Downloading -> {
                    val pct = if (s.total > 0) ((s.downloaded * 100) / s.total).toInt() else 0
                    Text(
                        "در حال دانلود مدل… ${Fa.num(pct)}٪ (${Fa.num((s.downloaded / 1_000_000L).toInt())} از ${Fa.num((s.total / 1_000_000L).toInt())} مگابایت)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Teal
                    )
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { s.downloaded.toFloat() / s.total.toFloat() },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "دانلود در پس‌زمینه ادامه دارد؛ می‌توانید از برنامه خارج شوید. پس از پایان دانلود، مدل خودکار آماده می‌شود.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = { OfflineSpeechModel.cancelDownload(context) }) {
                        Text("لغو دانلود", color = Color(0xFFEF4444))
                    }
                }
                is OfflineSpeechModel.Status.Unpacking -> {
                    val pct = if (s.total > 0) ((s.done * 100) / s.total).toInt() else 0
                    Text(
                        "در حال آماده‌سازی مدل روی دستگاه… ${Fa.num(pct)}٪",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Teal
                    )
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { s.done.toFloat() / s.total.toFloat() },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                is OfflineSpeechModel.Status.Error -> {
                    Text(s.message, style = MaterialTheme.typography.bodySmall, color = Color(0xFFEF4444))
                    TextButton(onClick = { OfflineSpeechModel.startDownload(context) }) {
                        Text("تلاش دوباره", color = Teal, fontWeight = FontWeight.Bold)
                    }
                }
                OfflineSpeechModel.Status.Ready -> {
                    Text(
                        "مدل گفتار آفلاین روی این دستگاه نصب و آماده است ✅",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Green
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "از این پس ثبت صوتی غذا بدون اینترنت و بدون سرویس گوگل کار می‌کند.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = { OfflineSpeechModel.deleteModel(context) }) {
                        Text("حذف مدل از دستگاه", color = Color(0xFFEF4444))
                    }
                }
                OfflineSpeechModel.Status.Idle -> {
                    val free = OfflineSpeechModel.freeSpaceBytes(context)
                    val enough = free >= OfflineSpeechModel.MODEL_SIZE_BYTES + 1_900_000_000L
                    Text(
                        "حجم مدل: حدود ۱٫۷ گیگابایت — برای باز کردن بسته حدود ۳٫۵ گیگابایت فضای خالی لازم است. فضای آزاد فعلی: ${Fa.num((free / 1_000_000_000L).toInt())} گیگابایت",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (enough) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFFF59E0B)
                    )
                    Spacer(Modifier.height(10.dp))
                    PrimaryButton(
                        text = "دانلود مدل گفتار آفلاین (۱٫۷ گیگابایت)",
                        emoji = "⬇️",
                        container = Navy,
                        onClick = { OfflineSpeechModel.startDownload(context) }
                    )
                }
            }
        }
    }
}

private fun share(context: android.content.Context, intent: Intent) {
    val chooser = Intent.createChooser(intent, "ذخیره یا اشتراک گزارش")
    chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(chooser)
}

/** پارس «HH:MM» (فارسی یا لاتین) به دقیقه از نیمه‌شب — برای ساعت سحر و افطار */
private fun parseClockMinutes(raw: String): Int? {
    val t = ir.taghziehoshmand.app.core.Fa.latin(raw.trim())
    val parts = t.split(":")
    if (parts.size != 2) return null
    val h = parts[0].trim().toIntOrNull() ?: return null
    val m = parts[1].trim().toIntOrNull() ?: return null
    if (h !in 0..23 || m !in 0..59) return null
    return h * 60 + m
}