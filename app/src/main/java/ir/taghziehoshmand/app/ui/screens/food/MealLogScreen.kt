@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package ir.taghziehoshmand.app.ui.screens.food

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.navigation.NavHostController
import ir.taghziehoshmand.app.R
import ir.taghziehoshmand.app.TaghzieApp
import ir.taghziehoshmand.app.ai.OfflineSpeechModel
import ir.taghziehoshmand.app.ai.ParsedFood
import ir.taghziehoshmand.app.ai.VoiceParser
import ir.taghziehoshmand.app.core.DayUtil
import ir.taghziehoshmand.app.core.Fa
import ir.taghziehoshmand.app.core.IranianFoodQuickHelper
import ir.taghziehoshmand.app.core.JalaliDate
import ir.taghziehoshmand.app.data.model.Food
import ir.taghziehoshmand.app.data.model.FoodSource
import ir.taghziehoshmand.app.data.model.MealEntry
import ir.taghziehoshmand.app.data.model.MealType
import ir.taghziehoshmand.app.data.model.PlanItem
import ir.taghziehoshmand.app.ai.SnackSuggester
import ir.taghziehoshmand.app.billing.AiAccessStatus
import ir.taghziehoshmand.app.ui.components.AnimatedFormSection
import ir.taghziehoshmand.app.ui.components.CurvedHeader
import ir.taghziehoshmand.app.ui.components.EmptyState
import ir.taghziehoshmand.app.ui.components.PhotoCalorieSheet
import ir.taghziehoshmand.app.ui.components.PrimaryButton
import ir.taghziehoshmand.app.ui.components.StaggeredFadeSlide
import ir.taghziehoshmand.app.ui.components.TrialExpiredPaywallGate
import ir.taghziehoshmand.app.ui.components.directionalFadeSlideSpec
import ir.taghziehoshmand.app.ui.components.rememberEntranceVisible
import ir.taghziehoshmand.app.ui.components.rememberPhotoCalorieController
import ir.taghziehoshmand.app.ui.theme.EmeraldDeep
import ir.taghziehoshmand.app.ui.theme.Navy
import ir.taghziehoshmand.app.ui.theme.NavyLight
import ir.taghziehoshmand.app.ui.theme.Teal
import kotlinx.coroutines.launch

/** صفحه ثبت وعده‌های غذایی روز — جستجو، اسکن بارکد و ثبت صوتی هوشمند */
@Composable
fun MealLogScreen(nav: NavHostController) {
    val context = LocalContext.current
    val container = TaghzieApp.container(context)
    val scope = rememberCoroutineScope()
    val today = DayUtil.today()

    val accessStatus by container.billing.accessStatusFlow(today).collectAsState(initial = AiAccessStatus())
    if (!accessStatus.canLogFoodAndWater) {
        TrialExpiredPaywallGate(
            headerTitle = "ثبت وعده‌های امروز",
            featureName = "ثبت غذا و محاسبه کالری",
            showBack = true,
            onBack = { nav.popBackStack() }
        )
        return
    }

    val entries by container.mealDao.byDay(today).collectAsState(initial = emptyList())
    val dayKcal by container.mealDao.kcalSum(today).collectAsState(initial = 0.0)
    val protein by container.mealDao.proteinSum(today).collectAsState(initial = 0.0)
    val carb by container.mealDao.carbSum(today).collectAsState(initial = 0.0)
    val fat by container.mealDao.fatSum(today).collectAsState(initial = 0.0)
    val frequent by container.foodDao.frequent(10).collectAsState(initial = emptyList())
    val favorites by container.foodDao.favorites().collectAsState(initial = emptyList())
    val profile by container.prefs.profileFlow.collectAsState(initial = null)

    var selectedMeal by remember { mutableIntStateOf(MealType.BREAKFAST) }
    var planItems by remember { mutableStateOf<List<PlanItem>>(emptyList()) }
    var foodPool by remember { mutableStateOf<List<Food>>(emptyList()) }
    var foodPoolVersion by remember { mutableIntStateOf(0) }
    var portionSheetFood by remember { mutableStateOf<Food?>(null) }
    var portionAlternatives by remember { mutableStateOf<List<Food>>(emptyList()) }
    var quickLogFeedback by remember { mutableStateOf<String?>(null) }
    val photoController = rememberPhotoCalorieController(defaultMealType = selectedMeal)

    LaunchedEffect(selectedMeal) {
        photoController.setMealType(selectedMeal)
    }

    LaunchedEffect(Unit) {
        planItems = container.planDao.forDay(today)
    }

    LaunchedEffect(foodPoolVersion) {
        foodPool = container.foodDao.pool()
    }

    // ===== ثبت صوتی غذا (آنلاین + آفلاین) =====
    val isOnline by container.connectivity.online.collectAsState()
    var voiceState by remember { mutableStateOf("idle") }
    var voiceTranscript by remember { mutableStateOf("") }
    var voicePartial by remember { mutableStateOf("") }
    var voiceItems by remember { mutableStateOf<List<ParsedFood>>(emptyList()) }
    var voiceFromCloud by remember { mutableStateOf(false) }
    var showVoiceSheet by remember { mutableStateOf(false) }
    var voiceMessage by remember { mutableStateOf<String?>(null) }
    var showTextSheet by remember { mutableStateOf(false) }
    var manualText by remember { mutableStateOf("") }
    val speechModelStatus by OfflineSpeechModel.status.collectAsState()

    val onlineSpeech = remember {
        runCatching {
            if (android.speech.SpeechRecognizer.isRecognitionAvailable(context)) {
                android.speech.SpeechRecognizer.createSpeechRecognizer(context)
            } else null
        }.getOrNull()
    }
    val offlineDeviceSpeech = remember {
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= 31 &&
                android.speech.SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
            ) {
                android.speech.SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } else null
        }.getOrNull()
    }

    DisposableEffect(onlineSpeech, offlineDeviceSpeech) {
        onDispose {
            runCatching { onlineSpeech?.destroy() }
            runCatching { offlineDeviceSpeech?.destroy() }
        }
    }
    DisposableEffect(Unit) {
        onDispose { OfflineSpeechModel.stopListening() }
    }

    LaunchedEffect(Unit) { OfflineSpeechModel.resumePending(context) }

    fun logVoiceItems() {
        val items = voiceItems
        if (items.isEmpty()) return
        scope.launch {
            items.forEach { f ->
                container.mealDao.insert(
                    MealEntry(
                        dayId = today, mealType = selectedMeal, foodId = null,
                        name = f.name, grams = f.grams, kcal = f.kcal,
                        protein = f.protein, carb = f.carb, fat = f.fat,
                        source = FoodSource.AI_PHOTO
                    )
                )
            }
            showVoiceSheet = false
            voiceItems = emptyList()
            voiceState = "idle"
        }
    }

    fun extractFromText(text: String) {
        if (text.isBlank()) return
        voiceTranscript = text
        voicePartial = ""
        voiceMessage = null
        voiceState = "extracting"
        scope.launch {
            val res = runCatching { container.ai.parseVoiceFoods(text) }
                .getOrNull()
            voiceState = "idle"
            if (res == null || res.items.isEmpty()) {
                voiceMessage = "غذایی از «$text» شناسایی نشد؛ دقیق‌تر بگویید یا بنویسید (مثلاً: دو تخم‌مرغ سرخ‌شده و گوجه سرخ‌شده)."
            } else {
                voiceItems = res.items
                voiceFromCloud = res.fromCloud
                showVoiceSheet = true
            }
        }
    }

    fun startVoskListening() {
        voiceState = "preparing"
        voiceMessage = null
        voicePartial = ""
        OfflineSpeechModel.startListeningAsync(
            context,
            onReady = { voiceState = "listening" },
            onPartial = { p -> voicePartial = p },
            onFinal = { text ->
                voicePartial = ""
                if (text.isNotBlank()) {
                    extractFromText(text)
                } else {
                    voiceState = "idle"
                    voiceMessage = "چیزی شنیده نشد؛ دوباره تلاش کنید یا جمله را بنویسید."
                }
            },
            onError = { msg ->
                voiceState = "idle"
                voicePartial = ""
                voiceMessage = msg
            }
        )
    }

    fun startListening() {
        // در حالت آفلاین اگر مدل آفلاین فارسی نصب است از همان استفاده کن
        if (!isOnline && OfflineSpeechModel.isReady(context)) {
            startVoskListening()
            return
        }
        val s = if (isOnline) (onlineSpeech ?: offlineDeviceSpeech) else (offlineDeviceSpeech ?: onlineSpeech)
        if (s == null) {
            if (OfflineSpeechModel.isReady(context)) {
                startVoskListening()
            } else {
                showTextSheet = true
                voiceMessage = "قابلیت تشخیص گفتار روی این دستگاه فعال نیست؛ جمله را بنویسید (آنلاین و آفلاین کار می‌کند)."
            }
            return
        }
        voiceState = "listening"
        voiceMessage = null
        voicePartial = ""
        val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "fa-IR")
            putExtra(android.speech.RecognizerIntent.EXTRA_PREFER_OFFLINE, !isOnline)
            putExtra(android.speech.RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "مثلاً: دو تخم‌مرغ سرخ‌شده و گوجه سرخ‌شده خوردم")
        }
        s.setRecognitionListener(object : android.speech.RecognitionListener {
            override fun onReadyForSpeech(params: android.os.Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { voiceState = "extracting" }
            override fun onError(error: Int) {
                voiceState = "idle"
                voicePartial = ""
                if (OfflineSpeechModel.isReady(context) &&
                    (error == android.speech.SpeechRecognizer.ERROR_NETWORK ||
                        error == android.speech.SpeechRecognizer.ERROR_NETWORK_TIMEOUT ||
                        error == android.speech.SpeechRecognizer.ERROR_SERVER)
                ) {
                    startVoskListening()
                    return
                }
                voiceMessage = when (error) {
                    android.speech.SpeechRecognizer.ERROR_NO_MATCH,
                    android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "صدایی شنیده نشد؛ دوباره تلاش کنید یا جمله را بنویسید."
                    android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "مجوز میکروفن داده نشده است."
                    android.speech.SpeechRecognizer.ERROR_NETWORK,
                    android.speech.SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                    android.speech.SpeechRecognizer.ERROR_SERVER -> {
                        showTextSheet = true
                        "سرویس گفتار ابری گوگل در دسترس نیست؛ جمله را بنویسید — استخراج غذا با متن کار می‌کند ✍️"
                    }
                    else -> "تشخیص گفتار ناموفق بود؛ دوباره تلاش کنید یا از «یا جمله را بنویسید» استفاده کنید."
                }
            }
            override fun onResults(results: android.os.Bundle?) {
                val text = results?.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (text.isNullOrBlank()) {
                    voiceState = "idle"
                    voiceMessage = "متنی شنیده نشد؛ دوباره تلاش کنید یا جمله را بنویسید."
                    return
                }
                extractFromText(text)
            }
            override fun onPartialResults(partialResults: android.os.Bundle?) {
                val p = partialResults?.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!p.isNullOrBlank()) voicePartial = p
            }
            override fun onEvent(eventType: Int, params: android.os.Bundle?) {}
        })
        try {
            s.startListening(intent)
        } catch (_: Exception) {
            voiceState = "idle"
            if (OfflineSpeechModel.isReady(context)) {
                startVoskListening()
            } else {
                showTextSheet = true
                voiceMessage = "اجرای میکروفن ممکن نشد؛ جمله را تایپ کنید."
            }
        }
    }

    fun stopVoiceListening() {
        runCatching { onlineSpeech?.stopListening() }
        runCatching { offlineDeviceSpeech?.stopListening() }
        OfflineSpeechModel.stopListening()
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startListening()
        else voiceMessage = "برای ثبت صوتی، مجوز میکروفن را تأیید کنید."
    }

    fun startVoiceFlow() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) startListening() else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    fun addFood(f: Food, grams: Double = f.servingGrams.toDouble(), meal: Int = selectedMeal) {
        scope.launch {
            val snap = IranianFoodQuickHelper.calcNutrition(f, grams)
            container.mealDao.insert(
                MealEntry(
                    dayId = today, mealType = meal, foodId = f.id,
                    name = f.name, grams = snap.grams,
                    kcal = snap.kcal, protein = snap.protein,
                    carb = snap.carb, fat = snap.fat,
                    source = if (f.isCustom) FoodSource.CUSTOM else FoodSource.DATABASE
                )
            )
            container.foodDao.incrementUse(f.id)
            foodPoolVersion++
            quickLogFeedback = "✅ «${f.name}» (${Fa.gram(snap.grams)} گرم • ${Fa.kcal(snap.kcal)} کالری) در ${MealType.names[meal]} ثبت شد"
        }
    }

    val entered = rememberEntranceVisible()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        CurvedHeader(
            title = "ثبت وعده‌های امروز",
            subtitle = JalaliDate.full(DayUtil.date(today)),
            showBack = true,
            onBack = { nav.popBackStack() }
        )
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(14.dp))

            // زبانه‌های وعده‌ها با جمع کالری هر وعده
            StaggeredFadeSlide(visible = entered, index = 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    MealType.names.forEachIndexed { i, name ->
                        val mealKcal = entries.filter { it.mealType == i }.sumOf { it.kcal }
                        val selected = selectedMeal == i
                        Box(
                            Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) Teal else MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { selectedMeal = i }
                                .padding(horizontal = 4.dp, vertical = 10.dp)
                                .testTag("meal_tab_$i"),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    name,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    if (mealKcal > 0) Fa.kcal(mealKcal) + " کالری" else "—",
                                    color = if (selected) Color.White.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // جستجوی فوری و ثبت سریع اقلام غذایی رایج ایرانی با محاسبه خودکار کالری
            StaggeredFadeSlide(visible = entered, index = 1) {
                QuickIranianFoodSearchCard(
                    pool = foodPool,
                    selectedMeal = selectedMeal,
                    lastLoggedFeedback = quickLogFeedback,
                    onQuickAdd = { food, grams -> addFood(food, grams, selectedMeal) },
                    onOpenPortionSheet = { food ->
                        portionSheetFood = food
                        portionAlternatives = emptyList()
                    },
                    onOpenFullSearch = { q ->
                        nav.navigate("foodSearch?meal=$selectedMeal&q=${Uri.encode(q)}")
                    },
                    onOpenScanner = { nav.navigate("scanner?meal=$selectedMeal") },
                    onDismissFeedback = { quickLogFeedback = null }
                )
            }

            Spacer(Modifier.height(14.dp))

            // لیست ثبت‌های این وعده با انیمیشن جابه‌جایی نرم بین وعده‌ها
            StaggeredFadeSlide(visible = entered, index = 1) {
                AnimatedContent(
                    targetState = selectedMeal,
                    transitionSpec = {
                        directionalFadeSlideSpec(
                            forward = targetState >= initialState,
                            isRtl = isRtl,
                            durationMs = 240
                        )
                    },
                    label = "mealEntriesTabTransition"
                ) { activeMeal ->
                    val mealEntries = entries.filter { it.mealType == activeMeal }
                    Column(Modifier.fillMaxWidth()) {
                        if (mealEntries.isEmpty()) {
                            EmptyState("برای ${MealType.names[activeMeal]} هنوز چیزی ثبت نشده است.\nمی‌توانید با عکس غذا، جستجو، بارکد یا ثبت صوتی اضافه کنید.", "🍽")
                        } else {
                            mealEntries.forEach { e ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    ) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(e.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                    if (e.source == FoodSource.AI_PHOTO) {
                                        Spacer(Modifier.width(6.dp))
                                        Box(
                                            Modifier
                                                .background(Teal.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text("AI", color = Teal, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                Text(
                                    "${Fa.gram(e.grams)} گرم • ${Fa.kcal(e.kcal)} کالری",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Teal
                                )
                                Text(
                                    "پ ${Fa.d(e.protein)} • ک ${Fa.d(e.carb)} • چ ${Fa.d(e.fat)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { scope.launch { container.mealDao.delete(e.id) } },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.Delete, "حذف", tint = Color(0xFFEF4444))
                            }
                        }
                    }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // از برنامه غذایی امروز
            StaggeredFadeSlide(visible = entered, index = 2) {
                Column {
            if (planItems.isNotEmpty()) {
                Text("از برنامه غذایی امروز 📋", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                Spacer(Modifier.height(8.dp))
                planItems.filter { !it.done }.take(6).forEach { p ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                    ) {
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(p.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${MealType.names[p.mealType]} • ${Fa.gram(p.grams)} گرم • ${Fa.kcal(p.kcal)} کالری",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Box(
                                Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Teal.copy(alpha = 0.15f))
                                    .clickable {
                                        scope.launch {
                                            container.mealDao.insert(
                                                MealEntry(
                                                    dayId = today, mealType = p.mealType, name = p.name, grams = p.grams,
                                                    kcal = p.kcal, protein = p.protein, carb = p.carb, fat = p.fat
                                                )
                                            )
                                            container.planDao.setDone(p.id, true)
                                            planItems = container.planDao.forDay(today)
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("ثبت ✓", color = Teal, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
                }
            }

            // جمع کل روز
            StaggeredFadeSlide(visible = entered, index = 3) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("جمع کل امروز", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "${Fa.kcal(dayKcal)} از ${Fa.kcal(profile?.targets()?.targetKcal ?: 2000.0)} کیلوکالری",
                            style = MaterialTheme.typography.titleLarge,
                            color = Teal,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("پروتئین ${Fa.d(protein)} گرم", style = MaterialTheme.typography.bodySmall)
                        Text("کربوهیدرات ${Fa.d(carb)} گرم", style = MaterialTheme.typography.bodySmall)
                        Text("چربی ${Fa.d(fat)} گرم", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            }

            Spacer(Modifier.height(14.dp))

            // کارت تخمین کالری با عکس غذا (Gemini Multimodal + فال‌بک آفلاین)
            StaggeredFadeSlide(visible = entered, index = 4) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, Teal.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(R.drawable.img_photo_scan_1797010832737),
                            contentDescription = "تخمین کالری با عکس غذا",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "تخمین کالری با عکس غذا (GLM-4.6V-Flash)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "عکس بشقاب را بفرستید تا نوع غذا، وزن تقریبی و کالری خودکار محاسبه شود.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { photoController.startCamera(selectedMeal) },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldDeep),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("meal_photo_camera_button")
                        ) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("دوربین غذا", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { photoController.startGallery(selectedMeal) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("meal_photo_gallery_button")
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("انتخاب از گالری", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            }

            Spacer(Modifier.height(12.dp))
            StaggeredFadeSlide(visible = entered, index = 5) {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        PrimaryButton(
                            text = "افزودن غذا",
                            emoji = "➕",
                            modifier = Modifier.weight(1f).testTag("meal_add_search_button"),
                            onClick = { nav.navigate("foodSearch?meal=$selectedMeal") }
                        )
                        PrimaryButton(
                            text = "اسکن بارکد",
                            emoji = "📷",
                            modifier = Modifier.weight(1f).testTag("meal_scan_barcode_button"),
                            onClick = { nav.navigate("scanner?meal=$selectedMeal") }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    PrimaryButton(
                        text = when (voiceState) {
                            "preparing" -> "در حال آماده‌سازی موتور گفتار…"
                            "listening" -> "در حال شنیدن… برای پایان بزنید"
                            "extracting" -> "در حال استخراج هوشمند غذاها…"
                            else -> if (isOnline) "ثبت صوتی غذا (آنلاین + آفلاین)" else "ثبت صوتی غذا (آفلاین)"
                        },
                        emoji = when (voiceState) {
                            "preparing" -> "⏳"
                            "listening" -> "⏹"
                            "extracting" -> "⏳"
                            else -> "🎤"
                        },
                        enabled = voiceState == "idle" || voiceState == "preparing" || voiceState == "listening",
                        container = Color(0xFF0E7490),
                        modifier = Modifier.testTag("meal_voice_button"),
                        onClick = {
                            if (voiceState == "preparing" || voiceState == "listening") {
                                voiceState = "idle"
                                stopVoiceListening()
                            } else {
                                startVoiceFlow()
                            }
                        }
                    )

                    AnimatedFormSection(visible = (voiceState == "listening" || voiceState == "preparing") && voicePartial.isNotBlank()) {
                        Column {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "شنیده شد: «$voicePartial»",
                                style = MaterialTheme.typography.bodySmall,
                                color = Teal,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clickable { showTextSheet = true }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "یا جمله را بنویسید ✍️",
                            color = Teal,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    }
                    AnimatedFormSection(visible = voiceMessage != null) {
                        voiceMessage?.let { msg ->
                            Column {
                                Spacer(Modifier.height(4.dp))
                                Text(msg, style = MaterialTheme.typography.bodySmall, color = Color(0xFFEF4444))
                            }
                        }
                    }
                }
            }

            if (!OfflineSpeechModel.isReady(context)) {
                Spacer(Modifier.height(8.dp))
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp)) {
                        when (val st = speechModelStatus) {
                            is OfflineSpeechModel.Status.Downloading -> {
                                val pct = if (st.total > 0) ((st.downloaded * 100) / st.total).toInt() else 0
                                Text(
                                    "در حال دانلود مدل گفتار آفلاین… ${Fa.num(pct)}٪",
                                    fontWeight = FontWeight.Bold,
                                    color = Teal,
                                    fontSize = 13.sp
                                )
                                Spacer(Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { st.downloaded.toFloat() / st.total.toFloat() },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "${Fa.num((st.downloaded / 1_000_000L).toInt())} از ${Fa.num((st.total / 1_000_000L).toInt())} مگابایت — دانلود در پس‌زمینه ادامه دارد.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(onClick = { OfflineSpeechModel.cancelDownload(context) }) {
                                    Text("لغو دانلود", color = Color(0xFFEF4444))
                                }
                            }
                            is OfflineSpeechModel.Status.Unpacking -> {
                                val pct = if (st.total > 0) ((st.done * 100) / st.total).toInt() else 0
                                Text(
                                    "در حال آماده‌سازی مدل… ${Fa.num(pct)}٪",
                                    fontWeight = FontWeight.Bold,
                                    color = Teal,
                                    fontSize = 13.sp
                                )
                                Spacer(Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { st.done.toFloat() / st.total.toFloat() },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            is OfflineSpeechModel.Status.Error -> {
                                Text(st.message, style = MaterialTheme.typography.bodySmall, color = Color(0xFFEF4444))
                                TextButton(onClick = { OfflineSpeechModel.startDownload(context) }) {
                                    Text("تلاش دوباره", color = Teal, fontWeight = FontWeight.Bold)
                                }
                            }
                            else -> {
                                Text(
                                    "🎙 موتور گفتار آفلاین فارسی — تشخیص مطمئن بدون سرویس گوگل",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    "برای تشخیص گفتار آفلاین روی دستگاه (۱٫۷ گیگابایت)، می‌توانید مدل گفتار فارسی را دانلود کنید.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(8.dp))
                                PrimaryButton(
                                    text = "دانلود مدل گفتار آفلاین (۱٫۷ گیگابایت)",
                                    emoji = "⬇️",
                                    container = Teal,
                                    onClick = { OfflineSpeechModel.startDownload(context) }
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    // شیت تأیید غذاهای شناسایی‌شده از گفتار یا نوشتار
    if (showVoiceSheet) {
        ModalBottomSheet(onDismissRequest = { showVoiceSheet = false }) {
            Column(Modifier.padding(horizontal = 18.dp).navigationBarsPadding().padding(bottom = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("غذاها از گفتار شما", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            if (voiceFromCloud) "✨ هوشمند آنلاین" else "⚡ پایگاه داده آفلاین",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text("«$voiceTranscript»", style = MaterialTheme.typography.bodySmall, color = Teal)
                Spacer(Modifier.height(10.dp))
                voiceItems.forEachIndexed { i, f ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    ) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(f.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    "${Fa.gram(f.grams)} گرم • ${Fa.kcal(f.kcal)} کیلوکالری • پ ${Fa.d(f.protein)} ک ${Fa.d(f.carb)} چ ${Fa.d(f.fat)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { voiceItems = voiceItems.filterIndexed { idx, _ -> idx != i } }) {
                                Icon(Icons.Filled.Delete, "حذف", tint = Color(0xFFEF4444))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                PrimaryButton(
                    text = if (voiceItems.size == 1) "ثبت این غذا در ${MealType.names[selectedMeal]}" else "ثبت ${Fa.num(voiceItems.size)} غذا در ${MealType.names[selectedMeal]}",
                    emoji = "✅",
                    enabled = voiceItems.isNotEmpty(),
                    onClick = { logVoiceItems() }
                )
            }
        }
    }

    if (showTextSheet) {
        AlertDialog(
            onDismissRequest = { showTextSheet = false },
            title = { Text("نوشتن به‌جای گفتن ✍️", color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Column {
                    Text(
                        if (isOnline) "به‌صورت هوشمند (آنلاین و آفلاین) غذاها را جدا می‌کند:" else "بدون اینترنت هم کار می‌کند. مثلاً بنویسید:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("«دو تخم‌مرغ سرخ‌شده و گوجه سرخ‌شده و یک کف دست نان»", style = MaterialTheme.typography.bodySmall, color = Teal)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = manualText,
                        onValueChange = { manualText = it },
                        placeholder = { Text("چه خوردید؟") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (manualText.isNotBlank()) {
                            showTextSheet = false
                            extractFromText(manualText.trim())
                        }
                    },
                    enabled = manualText.isNotBlank()
                ) { Text("استخراج غذاها", color = Teal) }
            },
            dismissButton = {
                TextButton(onClick = { showTextSheet = false }) { Text("انصراف") }
            }
        )
    }

    PhotoCalorieSheet(
        controller = photoController,
        onOpenFoodSearch = { mealType, areaTenths, grams, query ->
            nav.navigate("foodSearch?meal=$mealType&area=$areaTenths&grams=$grams&q=${Uri.encode(query)}")
        }
    )

    portionSheetFood?.let { activeFood ->
        val dailyTarget = profile?.targets()?.targetKcal ?: 2000.0
        QuickPortionCalorieSheet(
            food = activeFood,
            mealType = selectedMeal,
            remainingTodayKcal = dailyTarget - dayKcal,
            onDismiss = {
                portionSheetFood = null
                portionAlternatives = emptyList()
            },
            onAdd = { f, grams ->
                addFood(f, grams, selectedMeal)
                portionSheetFood = null
                portionAlternatives = emptyList()
            },
            onToggleFavorite = { f ->
                scope.launch {
                    container.foodDao.setFavorite(f.id, !f.favorite)
                    portionSheetFood = f.copy(favorite = !f.favorite)
                    foodPoolVersion++
                }
            },
            onAlternatives = { f ->
                scope.launch {
                    portionAlternatives = SnackSuggester.lowerCalorieAlternatives(foodPool.ifEmpty { container.foodDao.pool() }, f)
                }
            },
            alternatives = portionAlternatives,
            onPickAlternative = { alt ->
                portionSheetFood = alt
                portionAlternatives = emptyList()
            }
        )
    }
}
