package ir.taghziehoshmand.app.ui.screens.ai

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.navigation.NavHostController
import ir.taghziehoshmand.app.R
import ir.taghziehoshmand.app.TaghzieApp
import ir.taghziehoshmand.app.ai.FaTts
import ir.taghziehoshmand.app.ai.OfflineSpeechModel
import ir.taghziehoshmand.app.billing.AiAccessStatus
import ir.taghziehoshmand.app.core.DayUtil
import ir.taghziehoshmand.app.core.ImageDecodeUtil
import ir.taghziehoshmand.app.data.model.ChatMsg
import ir.taghziehoshmand.app.data.prefs.Settings
import ir.taghziehoshmand.app.ui.components.AiAccessStatusPill
import ir.taghziehoshmand.app.ui.components.BazaarPremiumBottomSheet
import ir.taghziehoshmand.app.ui.components.FaTextField
import ir.taghziehoshmand.app.ui.components.PrimaryButton
import ir.taghziehoshmand.app.ui.theme.Green
import ir.taghziehoshmand.app.ui.theme.Navy
import ir.taghziehoshmand.app.ui.theme.NavyDeep
import ir.taghziehoshmand.app.ui.theme.NavyLight
import ir.taghziehoshmand.app.ui.theme.Teal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * چت هوش مصنوعی تغذیه — متصل مستقیم به GLM-4.7-Flash (متنی رایگان) و GLM-4.6V-Flash (عکس غذا) + آفلاین:
 * - پاسخ‌دهی متنی شخصی‌سازی‌شده از طریق GLM-4.7-Flash
 * - تخمین کالری و درشت‌مغذی از عکس غذا با GLM-4.6V-Flash (و فال‌بک آفلاین حجم بشقاب)
 * - گفت‌وگوی صوتی دوطرفه فارسی + چیپ‌های آماده آفلاین و آنلاین
 */
@Composable
fun AiChatScreen(nav: NavHostController) {
    val context = LocalContext.current
    val container = TaghzieApp.container(context)
    val scope = rememberCoroutineScope()
    val today = DayUtil.today()

    val messages by container.chatDao.all().collectAsState(initial = emptyList())
    val profile by container.prefs.profileFlow.collectAsState(initial = null)
    val settings by container.prefs.settingsFlow.collectAsState(initial = Settings())
    val isOnline by container.connectivity.online.collectAsState()
    val access by container.billing.accessStatusFlow(today).collectAsState(initial = AiAccessStatus())
    var showUpgradeSheet by remember { mutableStateOf(false) }
    var upgradeQuotaHeadline by remember { mutableStateOf<String?>(null) }
    var input by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var streamingReply by remember { mutableStateOf("") }
    var busyText by remember { mutableStateOf("در حال فکر کردن…") }
    val listState = rememberLazyListState()

    var voiceState by remember { mutableStateOf("idle") }
    var voiceNotice by remember { mutableStateOf<String?>(null) }
    var speakingMsgId by remember { mutableStateOf<Long?>(null) }
    var speaking by remember { mutableStateOf(false) }

    val aiModeText = when {
        settings.aiConsent != "online" -> "🧠 حالت آفلاین همیشه فعال (لمس برای آنلاین)"
        isOnline -> "🟢 GLM-4.7-Flash (متنی رایگان) + آفلاین (لمس برای تغییر)"
        else -> "📶 اینترنت قطع — هوش مصنوعی آفلاین فعال"
    }
    val aiModeColor = when {
        settings.aiConsent != "online" || !isOnline -> Color(0xFF9DB2C4)
        else -> Green
    }

    if (settings.aiConsent.isBlank()) {
        ConsentCard(
            onOnline = { scope.launch { container.prefs.setAiConsent("online") } },
            onOffline = { scope.launch { container.prefs.setAiConsent("offline") } }
        )
        return
    }

    LaunchedEffect(messages.size, sending, streamingReply.length) {
        if (messages.isNotEmpty() || streamingReply.isNotEmpty()) {
            val targetIdx = (messages.size - 1).coerceAtLeast(0)
            listState.animateScrollToItem(targetIdx)
        }
    }

    LaunchedEffect(speakingMsgId) {
        while (speakingMsgId != null) {
            delay(500)
            if (!FaTts.isSpeaking()) speakingMsgId = null
        }
    }

    LaunchedEffect(speaking) {
        if (!speaking) return@LaunchedEffect
        var silentTicks = 0
        while (speaking) {
            delay(400)
            if (FaTts.isSpeaking()) silentTicks = 0 else silentTicks++
            if (silentTicks >= 8) { speaking = false; break }
        }
    }

    val onlineSpeech = remember {
        runCatching {
            if (android.speech.SpeechRecognizer.isRecognitionAvailable(context))
                android.speech.SpeechRecognizer.createSpeechRecognizer(context)
            else null
        }.getOrNull()
    }
    val offlineDeviceSpeech = remember {
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= 31 &&
                android.speech.SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
            )
                android.speech.SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            else null
        }.getOrNull()
    }
    DisposableEffect(onlineSpeech, offlineDeviceSpeech) {
        onDispose {
            runCatching { onlineSpeech?.destroy() }
            runCatching { offlineDeviceSpeech?.destroy() }
            runCatching { FaTts.shutdown() }
        }
    }

    fun send(text: String, speakReply: Boolean = false) {
        if (text.isBlank() || sending) return
        val trimmed = text.trim()
        scope.launch {
            val curAccess = container.billing.currentAccessStatus(today)
            if (!curAccess.canUseAi) {
                upgradeQuotaHeadline = "⏳ دوره ۲ روزه رایگان به پایان رسید و ۲ سؤال رایگان امروز تکمیل شد؛ با ارتقا به پلاس نامحدود گفتگو کنید."
                showUpgradeSheet = true
                return@launch
            }
            if (input.trim() == trimmed) input = ""
            FaTts.stop()
            busyText = "در حال فکر کردن…"
            streamingReply = ""
            sending = true
            val reply = runCatching {
                container.ai.sendUserMessage(
                    text = trimmed,
                    dayId = today,
                    onStreamText = { partial -> streamingReply = partial }
                )
            }.getOrNull()
            streamingReply = ""
            sending = false
            if (!reply.isNullOrBlank() && !reply.startsWith("⚠️")) {
                container.billing.consumeAiCreditIfNeeded(today)
            }
            if (speakReply && !reply.isNullOrBlank()) {
                speaking = true
                FaTts.speak(context, reply)
            }
        }
    }

    fun runWeeklyAnalysis() {
        if (sending) return
        scope.launch {
            val curAccess = container.billing.currentAccessStatus(today)
            if (!curAccess.canUseAi) {
                upgradeQuotaHeadline = "⏳ سهمیه رایگان امروز تکمیل شد؛ برای دریافت تحلیل‌های نامحدود هفتگی نسخه پلاس را فعال کنید."
                showUpgradeSheet = true
                return@launch
            }
            FaTts.stop()
            busyText = "در حال تحلیل هفته 📊…"
            streamingReply = ""
            sending = true
            val reply = runCatching {
                container.ai.weeklyAnalysisMessage(today) { partial ->
                    streamingReply = partial
                }
            }.getOrNull()
            streamingReply = ""
            sending = false
            if (!reply.isNullOrBlank() && !reply.startsWith("⚠️")) {
                container.billing.consumeAiCreditIfNeeded(today)
            }
            if (!reply.isNullOrBlank()) {
                speaking = true
                FaTts.speak(context, reply)
            }
        }
    }

    fun stopVoice() {
        runCatching { onlineSpeech?.stopListening() }
        runCatching { offlineDeviceSpeech?.stopListening() }
        OfflineSpeechModel.stopListening()
        voiceState = "idle"
    }

    fun startVoiceQuestion() {
        if (voiceState == "listening" || sending) return
        FaTts.stop()
        if (!isOnline && OfflineSpeechModel.isReady(context)) {
            voiceState = "listening"
            voiceNotice = null
            OfflineSpeechModel.startListeningAsync(
                context,
                onReady = { },
                onPartial = { },
                onFinal = { text ->
                    voiceState = "idle"
                    if (text.isNotBlank()) send(text.trim(), speakReply = true)
                    else voiceNotice = "چیزی شنیده نشد؛ دوباره تلاش کنید یا سوال را بنویسید."
                },
                onError = { msg ->
                    voiceState = "idle"
                    voiceNotice = msg
                }
            )
            return
        }
        val s = if (isOnline) (onlineSpeech ?: offlineDeviceSpeech) else (offlineDeviceSpeech ?: onlineSpeech)
        if (s == null) {
            voiceNotice = "تشخیص گفتار روی این دستگاه در دسترس نیست؛ لطفاً سوال را بنویسید یا مدل گفتار آفلاین را در تنظیمات دانلود کنید."
            return
        }
        voiceState = "listening"
        voiceNotice = null
        val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "fa-IR")
            putExtra(android.speech.RecognizerIntent.EXTRA_PREFER_OFFLINE, !isOnline)
            putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "سوال خود را بپرسید؛ مثلاً: شام سبک چی خوبه؟")
        }
        s.setRecognitionListener(object : android.speech.RecognitionListener {
            override fun onReadyForSpeech(params: android.os.Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { voiceState = "processing" }
            override fun onError(error: Int) {
                voiceState = "idle"
                voiceNotice = when (error) {
                    android.speech.SpeechRecognizer.ERROR_NO_MATCH,
                    android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "صدایی شنیده نشد؛ دوباره دکمهٔ میکروفن را بزنید یا سوال را بنویسید."
                    android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "مجوز میکروفن داده نشده است."
                    else -> "تشخیص گفتار ناموفق بود؛ سوال را بنویسید یا مدل گفتار فارسی را در تنظیمات دانلود کنید."
                }
            }
            override fun onResults(results: android.os.Bundle?) {
                voiceState = "idle"
                val text = results?.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!text.isNullOrBlank()) send(text.trim(), speakReply = true)
                else voiceNotice = "متنی شنیده نشد؛ دوباره تلاش کنید یا سوال را بنویسید."
            }
            override fun onPartialResults(partialResults: android.os.Bundle?) {}
            override fun onEvent(eventType: Int, params: android.os.Bundle?) {}
        })
        try {
            s.startListening(intent)
        } catch (_: Exception) {
            voiceState = "idle"
            voiceNotice = "اجرای میکروفن ممکن نشد؛ لطفاً سوال را بنویسید."
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startVoiceQuestion()
        else voiceNotice = "برای پرسش صوتی، مجوز میکروفن را تأیید کنید؛ یا سوال را بنویسید."
    }

    fun startVoiceFlow() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) startVoiceQuestion() else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    fun analyzeImageUri(uri: Uri) {
        if (sending) return
        scope.launch {
            if (settings.aiConsent == "online" && isOnline) {
                val curAccess = container.billing.currentAccessStatus(today)
                if (!curAccess.canUseAi) {
                    upgradeQuotaHeadline = "⏳ سهمیه رایگان امروز تکمیل شد؛ برای تخمین نامحدود کالری با عکس غذا نسخه پلاس را فعال کنید."
                    showUpgradeSheet = true
                    return@launch
                }
            }
            FaTts.stop()
            busyText = "در حال تحلیل عکس غذا با GLM-4.6V-Flash 📸…"
            streamingReply = ""
            sending = true
            try {
                val bytes = withContext(Dispatchers.Default) {
                    val bmp = ImageDecodeUtil.decodeOrientedBitmap(context, uri, 1024) ?: return@withContext null
                    val baos = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.JPEG, 85, baos)
                    baos.toByteArray()
                }
                if (bytes == null) {
                    Toast.makeText(context, "تصویر قابل خواندن نبود؛ لطفاً عکس دیگری انتخاب کنید.", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                val res = container.ai.analyzeFoodImage(bytes, today)
                if (res.fromCloud && res.items.isNotEmpty()) {
                    container.billing.consumeAiCreditIfNeeded(today)
                }
            } catch (e: Exception) {
                Toast.makeText(context, "خطا در تحلیل عکس غذا: ${e.message ?: "لطفاً دوباره تلاش کنید"}", Toast.LENGTH_SHORT).show()
            } finally {
                streamingReply = ""
                sending = false
            }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) analyzeImageUri(uri)
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (ok && uri != null) analyzeImageUri(uri)
    }

    fun launchCameraCapture() {
        runCatching {
            val dir = File(context.cacheDir, "shared").apply { mkdirs() }
            val file = File(dir, "chat_food_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        }.onFailure {
            Toast.makeText(context, "امکان باز کردن دوربین وجود ندارد.", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchCameraCapture()
        else Toast.makeText(context, "برای عکاسی از غذا، مجوز دوربین را تأیید کنید یا از گالری انتخاب کنید.", Toast.LENGTH_SHORT).show()
    }

    fun shootFoodPhoto() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) launchCameraCapture() else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    val quickQuestions = remember {
        listOf(
            "📊 تحلیل هفته",
            "🔥 کالری امروز",
            "🍎 میان‌وعده چی بخورم؟",
            "🩺 برای دیابت چی بخورم؟",
            "🍽 شام سبک چی خوبه؟",
            "🍃 جایگزین برنج سفید چی بخورم؟",
            "🌙 پیشنهاد افطار و سحری",
            "🥩 چقدر پروتئین لازم دارم؟",
            "💧 وضعیت آب",
            "⚖️ پیشرفت وزن"
        )
    }

    val offlineQuestions = listOf(
        "📋 امروز چی خوردم؟",
        "🏋️ برنامه ورزش در خانه",
        "💪 برنامه بدنسازی",
        "🌟 برنامه ورزش و تغذیه",
        "🥗 رژیم پرپروتئین",
        "💰 رژیم اقتصادی",
        "🔥 چقدر کالری مصرف کردم؟",
        "⚖️ مقایسه برنج و ماکارونی",
        "🏆 غذاهای پرپروتئین",
        "🏃 ۳۰ دقیقه پیاده‌روی چند کالری می‌سوزونه؟",
        "🧱 استاپ وزنی چیکار کنم؟",
        "🥩 پروتئین و ماکروی امروز",
        "💧 آب امروز چقدره؟",
        "⚖️ تحلیل وزن من",
        "👟 قدم و ورزش امروز"
    )

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        // هدر سرمه‌ای گرادیان با آواتار مربی هوشمند
        Box(
            Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(NavyDeep, Navy, NavyLight)))
                .statusBarsPadding()
                .padding(top = 12.dp, bottom = 16.dp)
        ) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Image(
                    painter = painterResource(R.drawable.img_ai_coach_1797010832409),
                    contentDescription = "مربی هوشمند تغذیه",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .border(2.dp, Teal, CircleShape)
                )
                Spacer(Modifier.height(8.dp))
                Text("مربی هوشمند تغذیه", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text("GLM-4.7-Flash متنی • GLM-4.6V-Flash تصویر + آفلاین", color = Color(0xFFCDEEE2), fontSize = 11.5.sp)
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(aiModeColor.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
                        .border(1.dp, aiModeColor.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .clickable {
                            val next = if (settings.aiConsent == "online") "offline" else "online"
                            scope.launch {
                                container.prefs.setAiConsent(next)
                                Toast.makeText(
                                    context,
                                    if (next == "online") "حالت GLM-4.7-Flash متنی + آفلاین خودکار فعال شد" else "حالت کاملاً آفلاین فعال شد",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("chat_mode_toggle_pill")
                ) {
                    Text(aiModeText, color = Color.White, fontSize = 11.sp)
                }
                if (!access.isPremium) {
                    Spacer(Modifier.height(6.dp))
                    AiAccessStatusPill(
                        status = access,
                        onClick = {
                            upgradeQuotaHeadline = null
                            showUpgradeSheet = true
                        }
                    )
                }
            }
        }

        // پیام‌ها
        if (messages.isEmpty() && !sending) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    modifier = Modifier.padding(20.dp)
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Text("سلام ${profile?.name ?: ""}! 👋", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "مشاور تغذیه هوشمند شما هستم — حتی بدون اینترنت هم با موتور آفلاین پیشرفته همراهتان هستم:\n• 📋 گزارش واقعی امروز: «امروز چی خوردم؟»\n• 🧮 محاسبه چندغذایی: «۲۰۰ گرم برنج و ۱۵۰ گرم مرغ چند کالری داره؟»\n• ⚖️ مقایسه غذاها: «برنج یا ماکارونی؟»\n• 🏆 فهرست هوشمند: «غذاهای پرپروتئین» یا «شام سبک»\n• 🏃 کالری‌سوزی ورزش بر اساس وزن شما\n• 🩺 راهنمای دیابت، کبد چرب، استاپ وزنی، کم‌خونی، تیروئید و فستینگ",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (settings.aiConsent != "online" || !isOnline) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                if (settings.aiConsent != "online")
                                    "⚙️ حالت آفلاین فعال است؛ پاسخ‌ها از پایگاه دانش داخلی داده می‌شود. برای پاسخ‌های متنی رایگان GLM-4.7-Flash، از نوار بالا یا تنظیمات فعالش کنید."
                                else
                                    "📶 اینترنت متصل نیست؛ همین حالا هم از پایگاه دانش داخلی پاسخ می‌دهم.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Teal
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages, key = { it.id }) { m ->
                    if (m.role == 0) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                Modifier.weight(1f),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Box(
                                    Modifier
                                        .background(Teal, RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp))
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Text(m.text, color = Color.White, fontSize = 13.5.sp)
                                }
                            }
                        }
                    } else {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f)) {
                                Box(
                                    Modifier
                                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp))
                                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp))
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        m.text,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 13.5.sp,
                                        lineHeight = 21.sp
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (speakingMsgId == m.id) {
                                            FaTts.stop()
                                            speakingMsgId = null
                                        } else {
                                            FaTts.speak(context, m.text)
                                            speaking = true
                                            speakingMsgId = m.id
                                        }
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = if (speakingMsgId == m.id) "توقف خواندن" else "خواندن پاسخ با صدا",
                                        tint = if (speakingMsgId == m.id) Teal else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Image(
                                painter = painterResource(R.drawable.img_ai_coach_1797010832409),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .border(1.dp, Teal.copy(alpha = 0.5f), CircleShape)
                            )
                        }
                    }
                }
                if (sending) {
                    item(key = "streaming_bubble") {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                            Box(
                                Modifier
                                    .weight(1f)
                                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp))
                                    .border(1.dp, Teal.copy(alpha = 0.4f), RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp))
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = if (streamingReply.isNotBlank()) streamingReply else busyText,
                                    color = if (streamingReply.isNotBlank()) MaterialTheme.colorScheme.onSurface else Teal,
                                    fontSize = 13.5.sp,
                                    lineHeight = 21.sp
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Image(
                                painter = painterResource(R.drawable.img_ai_coach_1797010832409),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(36.dp).clip(CircleShape)
                            )
                        }
                    }
                }
            }
        }

        val voiceLine = when (voiceState) {
            "listening" -> "🎙 در حال شنیدن… سوال‌تان را بگویید"
            "processing" -> "⏳ در حال پردازش گفتار…"
            else -> voiceNotice ?: ""
        }
        if (voiceLine.isNotBlank()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(voiceLine, color = Teal, fontSize = 12.sp, modifier = Modifier.weight(1f))
                if (voiceState == "listening") {
                    Text(
                        "توقف",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Teal)
                            .clickable { stopVoice() }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        Text(
            "سوال‌های آفلاین — پاسخ فوری از دادهٔ خودتان:",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp)
        )
        Spacer(Modifier.height(4.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 14.dp)
        ) {
            items(offlineQuestions) { chip ->
                Box(
                    Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Teal.copy(alpha = 0.14f))
                        .clickable { send(chip.substringAfter(" ")) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(chip, fontSize = 12.sp, color = Teal, fontWeight = FontWeight.Medium)
                }
            }
        }
        Spacer(Modifier.height(8.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 14.dp)
        ) {
            items(quickQuestions) { chip ->
                Box(
                    Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .clickable {
                            if (chip == "📊 تحلیل هفته") runWeeklyAnalysis()
                            else send(chip.substringAfter(" "))
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(chip, fontSize = 12.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // نوار سریع عکس غذا (دوربین و گالری) — با ارتفاع استاندارد ۴۸dp
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Teal.copy(alpha = 0.13f))
                    .border(1.dp, Teal.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .clickable(enabled = !sending) { shootFoodPhoto() }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("chat_camera_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Filled.CameraAlt, contentDescription = "عکس غذا با دوربین", tint = Teal, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("📸 عکس از غذا", color = Teal, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .clickable(enabled = !sending) {
                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("chat_gallery_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = "انتخاب عکس غذا از گالری", tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("🖼 انتخاب از گالری", color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // نوار ورودی — دکمه‌های استاندارد ۴۸dp
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FaTextField(
                value = input,
                onValueChange = { input = it },
                label = "سوال یا درخواست خود را بنویسید…",
                modifier = Modifier.weight(1f).testTag("chat_input")
            )
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .size(48.dp)
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .background(if (voiceState == "listening") Teal else MaterialTheme.colorScheme.primaryContainer)
                    .clickable { startVoiceFlow() }
                    .testTag("chat_mic_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Mic,
                    "پرسش صوتی",
                    tint = if (voiceState == "listening") Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(4.dp))
            Box(
                Modifier
                    .size(48.dp)
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .background(if (input.isNotBlank() && !sending) Teal else Teal.copy(alpha = 0.4f))
                    .clickable(enabled = input.isNotBlank() && !sending) { send(input) }
                    .testTag("chat_send_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, "ارسال", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
    }

    if (showUpgradeSheet) {
        BazaarPremiumBottomSheet(
            quotaHeadline = upgradeQuotaHeadline,
            onDismiss = { showUpgradeSheet = false },
            onToast = { msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }
        )
    }
}

/** کارت رضایت صریح پیش از استفاده از مربی هوشمند GLM-4.7-Flash */
@Composable
private fun ConsentCard(onOnline: () -> Unit, onOffline: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(NavyDeep, Navy, NavyLight)))
            .statusBarsPadding()
            .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(R.drawable.img_ai_coach_1797010832409),
            contentDescription = "مربی هوشمند تغذیه",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .border(2.dp, Teal, CircleShape)
        )
        Spacer(Modifier.height(14.dp))
        Text(
            "مربی هوشمند تغذیه",
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(14.dp))
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("حریم خصوصی و نحوه عملکرد:", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(8.dp))
                Text(
                    "• حالت آنلاین (GLM رایگان): با اتصال اینترنت، وضعیت روز شما و متن سوال به GLM-4.7-Flash و در صورت ارسال عکس غذا، تصویر برای تخمین کالری به GLM-4.6V-Flash ارسال می‌شود. هنگام قطعی اینترنت، برنامه خودکار از پایگاه دانش داخلی و برآورد آفلاین استفاده می‌کند.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "• فقط آفلاین: هیچ داده‌ای از گوشی خارج نمی‌شود؛ پاسخ‌ها از پایگاه دانش داخلی و پایگاه داده غذایی ساخته می‌شوند.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "این انتخاب هر زمان در «تنظیمات ← هوش مصنوعی» قابل تغییر است.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Teal,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        PrimaryButton(
            text = "GLM-4.7-Flash متنی + آفلاین خودکار",
            emoji = "✨",
            modifier = Modifier.testTag("consent_online_button"),
            onClick = onOnline
        )
        Spacer(Modifier.height(10.dp))
        PrimaryButton(
            text = "فقط آفلاین — بدون ارسال داده",
            emoji = "🔒",
            container = NavyLight,
            modifier = Modifier.testTag("consent_offline_button"),
            onClick = onOffline
        )
    }
}
