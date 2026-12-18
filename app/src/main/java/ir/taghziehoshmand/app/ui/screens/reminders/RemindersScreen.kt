package ir.taghziehoshmand.app.ui.screens.reminders

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.navigation.NavHostController
import ir.taghziehoshmand.app.TaghzieApp
import ir.taghziehoshmand.app.core.Fa
import ir.taghziehoshmand.app.data.model.Reminder
import ir.taghziehoshmand.app.data.prefs.Settings
import ir.taghziehoshmand.app.service.MealMotivationMessages
import ir.taghziehoshmand.app.service.MealNotificationContent
import ir.taghziehoshmand.app.service.MealSlot
import ir.taghziehoshmand.app.service.PeriodicReminder
import ir.taghziehoshmand.app.service.SmartMealReminder
import ir.taghziehoshmand.app.ui.components.AnimatedFormSection
import ir.taghziehoshmand.app.ui.components.CurvedHeader
import ir.taghziehoshmand.app.ui.components.EmptyState
import ir.taghziehoshmand.app.ui.components.SectionTitle
import ir.taghziehoshmand.app.ui.components.StaggeredFadeSlide
import ir.taghziehoshmand.app.ui.components.rememberEntranceVisible
import ir.taghziehoshmand.app.ui.components.softContentFadeSlideSpec
import ir.taghziehoshmand.app.ui.theme.Navy
import ir.taghziehoshmand.app.ui.theme.Teal
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val dayLabels = listOf("ش", "ی", "د", "س", "چ", "پ", "ج")

private data class MealPreset(
    val label: String,
    val title: String,
    val type: Int,
    val hour: Int,
    val minute: Int
)

private val mealPresets = listOf(
    MealPreset("☀️ صبحانه ۰۸:۰۰", "وقت صبحانه", 0, 8, 0),
    MealPreset("🍽 ناهار ۱۳:۰۰", "وقت ناهار", 0, 13, 0),
    MealPreset("🥗 میان‌وعده ۱۶:۳۰", "وقت میان‌وعده", 3, 16, 30),
    MealPreset("🌙 شام ۲۰:۰۰", "وقت شام", 0, 20, 0)
)

/** صفحه یادآورها: وعده غذایی با پیام‌های انگیزشی، آب و وزن */
@Composable
fun RemindersScreen(nav: NavHostController) {
    val context = LocalContext.current
    val container = TaghzieApp.container(context)
    val scope = rememberCoroutineScope()

    val reminders by container.reminderDao.all().collectAsState(initial = emptyList())
    val settings by container.prefs.settingsFlow.collectAsState(initial = Settings())
    var editDialog by remember { mutableStateOf<Reminder?>(null) }
    var addDialog by remember { mutableStateOf(false) }

    var previewSlot by remember { mutableStateOf(MealSlot.BREAKFAST) }
    var previewSeed by remember { mutableIntStateOf(1) }
    var previewContent by remember { mutableStateOf<MealNotificationContent?>(null) }
    var smartSummary by remember { mutableStateOf<String?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            scope.launch {
                val content = MealMotivationMessages.buildForContext(
                    context = context,
                    slot = previewSlot,
                    variantSeed = previewSeed
                )
                previewContent = content
                MealMotivationMessages.showMealNotification(context, content)
                toast = "نوتیفیکیشن انگیزشی ${previewSlot.labelFa} ارسال شد 🔔"
            }
        } else {
            toast = "برای نمایش نوتیفیکیشن، مجوز اعلان لازم است"
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(previewSlot, previewSeed, settings.motivationalMealNotifs) {
        previewContent = runCatching {
            MealMotivationMessages.buildForContext(
                context = context,
                slot = previewSlot,
                variantSeed = previewSeed
            )
        }.getOrNull()
    }

    LaunchedEffect(settings.smartMealReminder) {
        smartSummary = runCatching { SmartMealReminder.summaryFa(context) }.getOrNull()
    }

    LaunchedEffect(toast) {
        if (toast != null) {
            delay(3200)
            toast = null
        }
    }

    val entered = rememberEntranceVisible()

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize()) {
            CurvedHeader(title = "یادآورهای هوشمند", showBack = true, onBack = { nav.popBackStack() })
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(Modifier.height(14.dp))
                StaggeredFadeSlide(visible = entered, index = 0) {
                    Column {
                        Text(
                            "یادآورها در زمان‌های وعده غذایی پیام‌های انگیزشی و متناسب با هدف روزانه‌تان ارسال می‌کنند — حتی وقتی اپ بسته است.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))

                        // کارت تنظیمات و پیش‌نمایش پیام‌های انگیزشی وعده‌ها
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, Teal.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(40.dp)
                                    .background(Teal.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("✨", fontSize = 20.sp)
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "پیام‌های انگیزشی تایم غذا",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    "متناسب با صبحانه، ناهار، میان‌وعده، شام و کالری باقی‌مانده",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.motivationalMealNotifs,
                                onCheckedChange = { enabled ->
                                    scope.launch {
                                        container.prefs.saveSettings(settings.copy(motivationalMealNotifs = enabled))
                                        toast = if (enabled) "پیام‌های انگیزشی وعده‌ها فعال شد ✨" else "یادآورهای وعده به حالت ساده تغییر یافت"
                                    }
                                },
                                modifier = Modifier.testTag("motivational_meal_switch"),
                                colors = SwitchDefaults.colors(checkedTrackColor = Teal)
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Spacer(Modifier.height(10.dp))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "یادآور هوشمند ساعت عادت غذایی",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    "ساعت معمول وعده‌های شما را یاد می‌گیرد و اگر ثبت نکرده باشید با پیام انگیزشی یادآوری می‌کند",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                AnimatedFormSection(visible = settings.smartMealReminder && smartSummary != null) {
                                    smartSummary?.let { summary ->
                                        Column {
                                            Spacer(Modifier.height(4.dp))
                                            Text(summary, style = MaterialTheme.typography.labelSmall, color = Teal)
                                        }
                                    }
                                }
                            }
                            Switch(
                                checked = settings.smartMealReminder,
                                onCheckedChange = { enabled ->
                                    scope.launch {
                                        container.prefs.saveSettings(settings.copy(smartMealReminder = enabled))
                                        if (enabled) {
                                            PeriodicReminder.cancel(context)
                                            SmartMealReminder.schedule(context)
                                        } else {
                                            SmartMealReminder.cancel(context)
                                        }
                                        toast = if (enabled) "یادآور هوشمند وعده‌ها فعال شد ✅" else "یادآور هوشمند خاموش شد"
                                    }
                                },
                                modifier = Modifier.testTag("smart_meal_reminder_switch"),
                                colors = SwitchDefaults.colors(checkedTrackColor = Teal)
                            )
                        }

                        Spacer(Modifier.height(12.dp))
                        Text(
                            "پیش‌نمایش و تست پیام انگیزشی:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))

                        Row(
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                MealSlot.BREAKFAST,
                                MealSlot.LUNCH,
                                MealSlot.SNACK,
                                MealSlot.DINNER
                            ).forEach { slot ->
                                val selected = previewSlot == slot
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) Teal else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            previewSlot = slot
                                            previewSeed += 1
                                        }
                                        .testTag("meal_slot_chip_${slot.name.lowercase()}")
                                ) {
                                    Box(
                                        Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            "${slot.emoji} ${slot.labelFa}",
                                            fontSize = 13.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        AnimatedFormSection(visible = previewContent != null) {
                            previewContent?.let { currentMsg ->
                                Column {
                                    Spacer(Modifier.height(10.dp))
                                    AnimatedContent(
                                        targetState = currentMsg,
                                        transitionSpec = { softContentFadeSlideSpec(230) },
                                        label = "motivationalPreviewContent"
                                    ) { msg ->
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = Teal.copy(alpha = 0.08f),
                                            border = BorderStroke(1.dp, Teal.copy(alpha = 0.2f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(Modifier.padding(12.dp)) {
                                                Text(
                                                    msg.title,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Teal
                                                )
                                                Spacer(Modifier.height(4.dp))
                                                Text(
                                                    msg.body,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    lineHeight = 20.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { previewSeed += 1 },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("shuffle_meal_quote_button"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, Teal.copy(alpha = 0.5f))
                            ) {
                                Text("پیام بعدی 🔄", color = Teal, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = {
                                    val needsPerm = Build.VERSION.SDK_INT >= 33 &&
                                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                    if (needsPerm) {
                                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        scope.launch {
                                            val content = MealMotivationMessages.buildForContext(
                                                context = context,
                                                slot = previewSlot,
                                                variantSeed = previewSeed
                                            )
                                            previewContent = content
                                            MealMotivationMessages.showMealNotification(context, content)
                                            toast = "نوتیفیکیشن انگیزشی ${previewSlot.labelFa} ارسال شد 🔔"
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("send_sample_meal_notif_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Teal)
                            ) {
                                Icon(
                                    Icons.Filled.NotificationsActive,
                                    contentDescription = "ارسال نوتیفیکیشن نمونه",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "ارسال نوتیفیکیشن نمونه",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
                    }
                }

                Spacer(Modifier.height(18.dp))
                StaggeredFadeSlide(visible = entered, index = 1) {
                    Column {
                        SectionTitle("برنامه یادآورهای من")
                        Spacer(Modifier.height(6.dp))
                    }
                }

                if (reminders.isEmpty()) {
                    StaggeredFadeSlide(visible = entered, index = 2) {
                        EmptyState("یادآوری ندارید. با دکمه ➕ یک یادآور بسازید.", "⏰")
                    }
                } else {
                    reminders.forEachIndexed { idx, r ->
                        val isMeal = r.type == 0 || r.type == 3
                        val slot = if (isMeal) {
                            MealMotivationMessages.resolveMealSlot(r.type, r.title, r.hour, settings.ramadanMode)
                        } else null
                        StaggeredFadeSlide(visible = entered, index = 2 + idx.coerceAtMost(5)) {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { editDialog = r }
                                .testTag("reminder_card_${r.id}")
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier
                                        .size(44.dp)
                                        .background(
                                            when (r.type) {
                                                1 -> Teal.copy(alpha = 0.15f)
                                                2 -> Color(0xFFF59E0B).copy(alpha = 0.15f)
                                                3 -> Color(0xFF10B981).copy(alpha = 0.15f)
                                                else -> Navy.copy(alpha = 0.08f)
                                            },
                                            RoundedCornerShape(12.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        when (r.type) {
                                            1 -> "💧"
                                            2 -> "⚖️"
                                            3 -> "🥗"
                                            else -> slot?.emoji ?: "🍽"
                                        },
                                        fontSize = 18.sp
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        r.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (r.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    val motivationBadge = if (slot != null && settings.motivationalMealNotifs) " • ✨ پیام انگیزشی" else ""
                                    Text(
                                        "${Fa.num("%02d:%02d".format(r.hour, r.minute))} • ${reminderType(r.type)}$motivationBadge",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Teal
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        dayLabels.forEachIndexed { i, d ->
                                            val on = (r.daysMask and (1 shl i)) != 0
                                            Box(
                                                Modifier
                                                    .background(
                                                        if (on) Teal else MaterialTheme.colorScheme.surfaceVariant,
                                                        RoundedCornerShape(6.dp)
                                                    )
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    d,
                                                    fontSize = 9.sp,
                                                    color = if (on) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                                Switch(
                                    checked = r.enabled,
                                    onCheckedChange = { v ->
                                        scope.launch {
                                            container.reminders.update(r.copy(enabled = v))
                                        }
                                    },
                                    modifier = Modifier.testTag("reminder_toggle_${r.id}"),
                                    colors = SwitchDefaults.colors(checkedTrackColor = Teal)
                                )
                                IconButton(
                                    onClick = { scope.launch { container.reminders.delete(r) } },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("reminder_delete_${r.id}")
                                ) {
                                    Icon(Icons.Filled.Delete, "حذف یادآور", tint = Color(0xFFEF4444))
                                }
                            }
                        }
                        }
                    }
                }
                Spacer(Modifier.navigationBarsPadding().height(88.dp))
            }
        }

        // دکمه شناور افزودن
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(20.dp)
        ) {
            Box(
                Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Teal)
                    .clickable { addDialog = true }
                    .testTag("add_reminder_fab"),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Add, "افزودن یادآور", tint = Color.White, modifier = Modifier.size(26.dp))
            }
        }

        AnimatedVisibility(
            visible = toast != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 90.dp, bottom = 24.dp)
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
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }

    // گفتگوی افزودن/ویرایش
    val showDialog = addDialog || editDialog != null
    if (showDialog) {
        val editing = editDialog
        var type by remember(showDialog) { mutableIntStateOf(editing?.type ?: 0) }
        var title by remember(showDialog) { mutableStateOf(editing?.title ?: "وقت صبحانه") }
        var hour by remember(showDialog) { mutableStateOf((editing?.hour ?: 8).toString()) }
        var minute by remember(showDialog) { mutableStateOf("%02d".format(editing?.minute ?: 0)) }
        var daysMask by remember(showDialog) { mutableIntStateOf(editing?.daysMask ?: 127) }

        AlertDialog(
            onDismissRequest = { addDialog = false; editDialog = null },
            title = { Text(if (editing == null) "یادآور جدید" else "ویرایش یادآور") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("🍽 وعده" to 0, "🥗 میان‌وعده" to 3, "💧 آب" to 1, "⚖️ وزن" to 2).forEach { (label, t) ->
                            Box(
                                Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (type == t) Teal.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable {
                                        type = t
                                        if (title.isBlank() || title in listOf("وقت وعده", "وقت صبحانه", "وقت میان‌وعده", "لیوان آب", "سنجش وزن")) {
                                            title = when (t) {
                                                1 -> "لیوان آب"
                                                2 -> "سنجش وزن"
                                                3 -> "وقت میان‌وعده"
                                                else -> "وقت وعده"
                                            }
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    label,
                                    fontSize = 12.sp,
                                    fontWeight = if (type == t) FontWeight.Bold else FontWeight.Normal,
                                    color = if (type == t) Teal else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    if (type == 0 || type == 3) {
                        Spacer(Modifier.height(10.dp))
                        Text("الگوهای آماده وعده (با پیام انگیزشی):", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(6.dp))
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            mealPresets.forEach { preset ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            type = preset.type
                                            title = preset.title
                                            hour = preset.hour.toString()
                                            minute = "%02d".format(preset.minute)
                                        }
                                ) {
                                    Box(Modifier.padding(horizontal = 10.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                                        Text(preset.label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it.take(40) },
                        label = { Text("عنوان") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("reminder_title_input")
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = hour,
                            onValueChange = { hour = it.filter { c -> c.isDigit() }.take(2) },
                            label = { Text("ساعت (۰-۲۳)") },
                            modifier = Modifier.weight(1f).testTag("reminder_hour_input"),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        OutlinedTextField(
                            value = minute,
                            onValueChange = { minute = it.filter { c -> c.isDigit() }.take(2) },
                            label = { Text("دقیقه") },
                            modifier = Modifier.weight(1f).testTag("reminder_minute_input"),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("روزها:", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        dayLabels.forEachIndexed { i, d ->
                            val on = (daysMask and (1 shl i)) != 0
                            Box(
                                Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (on) Teal else MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { daysMask = if (on) daysMask and (1 shl i).inv() else daysMask or (1 shl i) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(d, color = if (on) Color.White else MaterialTheme.colorScheme.onSurface, fontSize = 12.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = { daysMask = 127 }) { Text("همه روزها", color = Teal) }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val h = hour.toIntOrNull() ?: 0
                        val m = minute.toIntOrNull() ?: 0
                        if (h in 0..23 && m in 0..59 && title.isNotBlank()) {
                            scope.launch {
                                if (editing != null) {
                                    container.reminders.update(editing.copy(type = type, title = title, hour = h, minute = m, daysMask = daysMask))
                                } else {
                                    container.reminders.schedule(Reminder(type = type, title = title, hour = h, minute = m, daysMask = daysMask))
                                }
                                addDialog = false
                                editDialog = null
                                toast = "یادآور ذخیره و زمان‌بندی شد ✅"
                            }
                        }
                    },
                    enabled = (hour.toIntOrNull() ?: 0) in 0..23 && (minute.toIntOrNull() ?: 0) in 0..59 && title.isNotBlank(),
                    modifier = Modifier.testTag("reminder_save_button")
                ) { Text("ذخیره", color = Teal, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { addDialog = false; editDialog = null }) { Text("انصراف") }
            }
        )
    }
}

private fun reminderType(type: Int): String = when (type) {
    0 -> "وعده غذایی"
    1 -> "مصرف آب"
    3 -> "میان‌وعده"
    else -> "سنجش وزن"
}
