package ir.taghziehoshmand.app.ui.screens.ai

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import ir.taghziehoshmand.app.TaghzieApp
import ir.taghziehoshmand.app.ai.FaTts
import ir.taghziehoshmand.app.ai.OfflineSpeechModel
import ir.taghziehoshmand.app.core.DayUtil
import ir.taghziehoshmand.app.core.Fa
import ir.taghziehoshmand.app.data.model.ChatMsg
import ir.taghziehoshmand.app.ui.Routes
import ir.taghziehoshmand.app.ui.components.FaTextField
import ir.taghziehoshmand.app.ui.theme.Navy
import ir.taghziehoshmand.app.ui.theme.Teal
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * چت هوش مصنوعی تغذیه — نسخهٔ ۱.۶:
 * - سوالات آماده (چیپ‌ها): تحلیل هفته، کالری امروز، دیابت، شام سبک، جایگزین غذا، افطار و سحری و...
 * - گفت‌وگوی صوتی دوطرفه: پرسش با میکروفن (Vosk آفلاین یا تشخیص سیستم) + خواندن فارسی پاسخ با بلندگو (FaTts)
 * - تحلیل هفته: یک‌ضرب از چیپ «📊 تحلیل هفته» با مدل روی دستگاه/ابری/فال‌بک قاعده‌محور
 *
 * جدید در نسخهٔ ۱.۶.۱ — «دستیار صوتی همیشه‌شنو»:
 * - دکمهٔ 🎧 گفت‌وگوی پیوسته: پس از هر پاسخ، بلندگو جواب را می‌خواند و بدون هیچ لمسی
 *   دوباره میکروفن باز می‌شود تا کاربر پیوسته سوال بپرسد و جواب بشنود (حلقهٔ خودکار).
 * - چیپ «🍎 میان‌وعده چی بخورم؟» → کالری باقی‌ماندهٔ امروز + ۵ گزینهٔ واقعی از پایگاه داده.
 */
@Composable
fun AiChatScreen(nav: NavHostController) {
    val context = LocalContext.current
    val container = TaghzieApp.container(context)
    val scope = rememberCoroutineScope()
    val today = DayUtil.today()

    val messages by container.chatDao.all().collectAsState(initial = emptyList())
    val profile by container.prefs.profileFlow.collectAsState(initial = null)
    val settings by container.prefs.settingsFlow.collectAsState(initial = ir.taghziehoshmand.app.data.prefs.Settings())
    val isOnline by container.connectivity.online.collectAsState()
    var input by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    // متن نشانگر «در حال کار» بسته به نوع درخواست (متن یا تحلیل عکس) تغییر می‌کند
    var busyText by remember { mutableStateOf("در حال فکر کردن...") }
    val listState = rememberLazyListState()

    // گفت‌وگوی صوتی دوطرفه (نسخهٔ ۱.۶)
    var voiceState by remember { mutableStateOf("idle") }   // idle | listening | processing
    var voiceNotice by remember { mutableStateOf<String?>(null) }
    var speakingMsgId by remember { mutableStateOf<Long?>(null) }
    // دستیار صوتی همیشه‌شنو (نسخهٔ ۱.۶.۱) — گفت‌وگوی پیوسته: پس از هر پاسخ، خودکار دوباره می‌شنود
    var continuousMode by remember { mutableStateOf(false) }
    var speaking by remember { mutableStateOf(false) }

    val aiModeText = when {
        !settings.aiOnline -> "⚙️ حالت آفلاین (از تنظیمات)"
        isOnline -> "🟢 آنلاین — پاسخ از هوش مصنوعی ابری"
        else -> "🔴 آفلاین — پایگاه دانش داخلی"
    }
    val aiModeColor = when {
        !settings.aiOnline || !isOnline -> Color(0xFF8A94A6)
        else -> Teal
    }

    LaunchedEffect(messages.size, sending) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
    }

    // پایان خودکار نشانگر «در حال خواندن» وقتی خوانش تمام می‌شود
    LaunchedEffect(speakingMsgId) {
        while (speakingMsgId != null) {
            delay(500)
            if (!FaTts.isSpeaking()) speakingMsgId = null
        }
    }

    // پایان خودکار وضعیت «در حال خواندن» — برای حلقهٔ همیشه‌شنو (اگر خوانش آغاز نشد یا تمام شد)
    LaunchedEffect(speaking) {
        if (!speaking) return@LaunchedEffect
        var silentTicks = 0
        while (speaking) {
            delay(400)
            if (FaTts.isSpeaking()) silentTicks = 0 else silentTicks++
            if (silentTicks >= 8) { speaking = false; break }
        }
    }

    // تشخیص گفتار سیستم — روی دستگاه (اندروید ۱۲+) یا سرویس معمول؛ Vosk اولویت دارد (پایین‌تر)
    val speech = remember {
        runCatching {
            if (android.speech.SpeechRecognizer.isOnDeviceRecognitionAvailable(context))
                android.speech.SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            else if (android.speech.SpeechRecognizer.isRecognitionAvailable(context))
                android.speech.SpeechRecognizer.createSpeechRecognizer(context)
            else null
        }.getOrNull()
    }
    DisposableEffect(speech) {
        onDispose {
            runCatching { speech?.destroy() }
            runCatching { FaTts.shutdown() }
        }
    }

    // خواندن عکس و تحلیل — هر خطا به‌صورت پیام ربات داخل چت نمایش داده می‌شود (بدون شکست بی‌صدا)
    suspend fun analyzeImageUri(uri: Uri) {
        busyText = "در حال تحلیل عکس 📸 (چند ثانیه)..."
        sending = true
        try {
            val bytes = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }
            if (bytes == null) {
                container.chatDao.insert(
                    ChatMsg(role = 1, text = "⚠️ خواندن عکس ممکن نشد؛ لطفاً دوباره تلاش کنید یا عکس دیگری انتخاب کنید.")
                )
            } else {
                container.ai.analyzeFoodImage(bytes, today)
            }
        } catch (e: Exception) {
            container.chatDao.insert(
                ChatMsg(
                    role = 1,
                    text = "⚠️ تحلیل عکس با خطا مواجه شد (${e.message?.take(90)}).\nلطفاً دوباره تلاش کنید یا نام غذا را در «ثبت وعده» جستجو و ثبت کنید."
                )
            )
        } finally {
            sending = false
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { analyzeImageUri(uri) }
    }

    // گرفتن عکس با دوربین سیستم — چون مانیفست مجوز CAMERA را اعلام کرده، باید قبل از اجرای دوربین مجوز رانتایم گرفته شود؛
    // در غیر این صورت دوربین سیستم باعث SecurityException و بسته‌شدن اپ می‌شود
    var pendingCameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var pendingCameraFile by rememberSaveable { mutableStateOf<String?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pendingCameraUri
        val tmpPath = pendingCameraFile
        if (ok && uri != null) scope.launch {
            analyzeImageUri(uri)
            // عکس موقت گرفته‌شده برای تحلیل — بعد از تحلیل پاک می‌شود
            tmpPath?.let { p -> runCatching { java.io.File(p).delete() } }
        } else {
            // دوربین لغو شد — فایل خالیِ ساخته‌شده هم پاک شود
            tmpPath?.let { p -> runCatching { java.io.File(p).delete() } }
        }
    }

    fun startCameraCapture() {
        val dir = java.io.File(context.filesDir, "photos").apply { mkdirs() }
        val file = java.io.File(dir, "food_${System.currentTimeMillis()}.jpg")
        val uri = try {
            androidx.core.content.FileProvider.getUriForFile(context, "ir.taghziehoshmand.app.fileprovider", file)
        } catch (e: Exception) {
            Toast.makeText(context, "ایجاد فایل عکس ممکن نشد", Toast.LENGTH_SHORT).show()
            return
        }
        pendingCameraUri = uri
        pendingCameraFile = file.absolutePath
        try {
            cameraLauncher.launch(uri)
        } catch (e: Exception) {
            Toast.makeText(context, "اجرای دوربین ممکن نشد؛ از گالری استفاده کنید", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startCameraCapture()
        else Toast.makeText(context, "برای گرفتن عکس، مجوز دوربین را تأیید کنید؛ یا از گالری انتخاب کنید", Toast.LENGTH_LONG).show()
    }

    fun shootFoodPhoto() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) startCameraCapture() else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    /** ارسال متن (تایپی یا چیپ) — speakReply=true یعنی پاسخ با بلندگو خوانده شود */
    fun send(text: String, speakReply: Boolean = false) {
        if (text.isBlank() || sending) return
        input = ""
        FaTts.stop()
        busyText = "در حال فکر کردن..."
        scope.launch {
            sending = true
            val reply = runCatching { container.ai.sendUserMessage(text.trim(), today) }.getOrNull()
            sending = false
            if (speakReply && !reply.isNullOrBlank()) {
                speaking = true
                FaTts.speak(context, reply)
            }
        }
    }

    /** تحلیل هفته — یک‌ضرب از چیپ؛ مدل روی دستگاه ← ابری ← فال‌بک قاعده‌محور (خودکار) */
    fun runWeeklyAnalysis() {
        if (sending) return
        FaTts.stop()
        busyText = "در حال تحلیل هفته 📊 (چند ثانیه)..."
        scope.launch {
            sending = true
            val reply = runCatching { container.ai.weeklyAnalysisMessage(today) }.getOrNull()
            sending = false
            if (!reply.isNullOrBlank()) {
                speaking = true
                FaTts.speak(context, reply)
            }
        }
    }

    /** پایان گفتار — برای حالت Vosk که تا دکمهٔ توقف شنیدن ادامه می‌دهد */
    fun stopVoice() {
        runCatching { speech?.stopListening() }
        OfflineSpeechModel.stopListening()
        voiceState = "idle"
    }

    /**
     * پرسش صوتی (نسخهٔ ۱.۶) — اولویت با موتور آفلاین Vosk (اگر مدل دانلود شده باشد)،
     * سپس تشخیص روی دستگاه/سرویس سیستم با زبان fa-IR. متن شنیده‌شده بلافاصله ارسال
     * و پاسخ با بلندگو خوانده می‌شود (گفت‌وگوی دوطرفه).
     * در «گفت‌وگوی پیوسته» (همیشه‌شنو)، پس از پایان هر پاسخ حلقهٔ خودکار دوباره شنیدن را آغاز می‌کند.
     */
    fun startVoiceQuestion() {
        if (voiceState == "listening" || sending) return
        FaTts.stop()
        if (OfflineSpeechModel.isReady(context)) {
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
                    if (continuousMode) {
                        // خطای واقعی موتور گفتار → حلقهٔ پیوسته متوقف می‌شود تا کاربر در جریان باشد
                        continuousMode = false
                        voiceNotice = "خطای تشخیص گفتار: $msg — گفت‌وگوی پیوسته متوقف شد."
                    } else {
                        voiceNotice = msg
                    }
                }
            )
            return
        }
        val s = speech
        if (s == null) {
            voiceNotice = "تشخیص گفتار روی این دستگاه در دسترس نیست؛ لطفاً سوال را بنویسید یا مدل گفتار آفلاین را در تنظیمات دانلود کنید."
            return
        }
        voiceState = "listening"
        voiceNotice = null
        val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
            putExtra(android.speech.RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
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
                // در گفت‌وگوی پیوسته، «صدایی شنیده نشد» طبیعی است — بی‌صدا دوباره می‌شنویم
                voiceNotice = if (continuousMode &&
                    (error == android.speech.SpeechRecognizer.ERROR_NO_MATCH || error == android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
                ) {
                    null
                } else when (error) {
                    android.speech.SpeechRecognizer.ERROR_NO_MATCH,
                    android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "صدایی شنیده نشد؛ دوباره دکمهٔ میکروفن را بزنید یا سوال را بنویسید."
                    android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        continuousMode = false
                        "مجوز میکروفن داده نشده است."
                    }
                    else -> {
                        if (continuousMode) continuousMode = false
                        "تشخیص گفتار ناموفق بود؛ سوال را بنویسید یا برای تشخیص مطمئن آفلاین، مدل گفتار فارسی را در تنظیمات دانلود کنید."
                    }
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
        } catch (e: Exception) {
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

    /**
     * روشن/خاموش کردن «دستیار صوتی همیشه‌شنو» (نسخهٔ ۱.۶.۱):
     * روشن → پس از هر پاسخ، بلندگو جواب را می‌خواند و خودکار دوباره می‌شنود؛
     * خاموش → شنیدن و خوانش متوقف می‌شود.
     */
    fun toggleContinuous() {
        if (!continuousMode) {
            val canListen = OfflineSpeechModel.isReady(context) || speech != null
            if (!canListen) {
                voiceNotice = "تشخیص گفتار روی این دستگاه در دسترس نیست؛ مدل گفتار آفلاین را در تنظیمات دانلود کنید یا با متن بپرسید."
                return
            }
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                voiceNotice = "برای گفت‌وگوی پیوسته، مجوز میکروفن را تأیید کنید؛ سپس دوباره دکمهٔ 🎧 را بزنید."
                return
            }
            continuousMode = true
            voiceNotice = null
            FaTts.stop()
            startVoiceQuestion()
        } else {
            continuousMode = false
            stopVoice()
            FaTts.stop()
        }
    }

    // حلقهٔ «همیشه‌شنو» (نسخهٔ ۱.۶.۱): وقتی گفت‌وگوی پیوسته فعال است، پس از پایان هر
    // پاسخ (خوانش بلندگو) خودکار دوباره شنیدن آغاز می‌شود تا کاربر بدون لمس دکمه،
    // پیوسته سوال بپرسد و جواب بشنود.
    LaunchedEffect(continuousMode, sending, speaking, voiceState) {
        if (!continuousMode || sending || speaking || voiceState != "idle") return@LaunchedEffect
        delay(900)
        if (continuousMode && !sending && !speaking && voiceState == "idle") {
            startVoiceQuestion()
        }
    }

    // سوالات آماده (نسخهٔ ۱.۶) — یک لمس، بدون تایپ؛ «تحلیل هفته» مسیر اختصاصی دارد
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

    // imePadding: وقتی صفحه‌کلید باز می‌شود، کل صفحه (و نوار ورودی) بالای صفحه‌کلید می‌آید
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        // هدر سرمه‌ای با ربات
        Box(
            Modifier
                .fillMaxWidth()
                .background(Navy)
                .padding(top = 40.dp, bottom = 22.dp)
        ) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .size(58.dp)
                        .background(Teal, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("🤖", fontSize = 28.sp)
                }
                Spacer(Modifier.height(8.dp))
                Text("هوش مصنوعی تغذیه", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text("مشاور تغذیه هوشمند و شخصی شما", color = Color(0xFFB9CFE0), fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                // نشانگر زنده حالت: آنلاین (ابری) / آفلاین (پایگاه دانش داخلی)
                Box(
                    Modifier
                        .background(aiModeColor.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(aiModeText, color = Color.White, fontSize = 11.sp)
                }
            }
        }

        // پیام‌ها
        if (messages.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.padding(20.dp)
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Text("سلام ${profile?.name ?: ""}! 👋", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "مشاور تغذیه شما هستم. از چیپ‌های زیر یک لمس بپرسید، با میکروفن صوتی بپرسید، یا بنویسید:\n• 📊 تحلیل هفته\n• 🍎 میان‌وعده چی بخورم؟\n• 🍃 جایگزین برنج سفید چی بخورم؟\n• وضعیت آب و ورزش من چطوره؟\n\n🎧 دکمهٔ هدفون را بزنید تا دستیار «همیشه‌شنو» شود: بدون لمس دکمه، پیوسته می‌شنوید و جواب را با بلندگو می‌شنوید.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!settings.aiOnline || !isOnline) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                if (!settings.aiOnline)
                                    "⚙️ حالت آفلاین فعال است؛ پاسخ‌ها از پایگاه دانش داخلی داده می‌شود. برای پاسخ‌های ابری، در تنظیمات فعالش کنید."
                                else
                                    "📶 اینترنت متصل نیست؛ همین حالا هم پاسخ می‌دهم (پایگاه دانش داخلی). با وصل شدن اینترنت، پاسخ‌های ابری خودکار فعال می‌شوند.",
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
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages, key = { it.id }) { m ->
                    if (m.role == 0) {
                        // پیام کاربر — سمت راست (شروع در RTL)
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                Modifier
                                    .weight(1f),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Box(
                                    Modifier
                                        .background(Teal, RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp))
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        m.text,
                                        color = Color.White,
                                        fontSize = 13.5.sp
                                    )
                                }
                            }
                        }
                    } else {
                        // پاسخ ربات — با آواتار و دکمهٔ خواندن با صدا (نسخهٔ ۱.۶)
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f)) {
                                Box(
                                    Modifier
                                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp))
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        m.text,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 13.5.sp,
                                        lineHeight = 21.sp
                                    )
                                }
                                // خواندن فارسی پاسخ با بلندگو — لمس دوباره برای توقف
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
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.VolumeUp,
                                        contentDescription = if (speakingMsgId == m.id) "توقف خواندن" else "خواندن پاسخ با صدا",
                                        tint = if (speakingMsgId == m.id) Teal else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Box(
                                Modifier
                                    .size(38.dp)
                                    .background(Teal.copy(alpha = 0.16f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("🤖", fontSize = 18.sp)
                            }
                        }
                    }
                }
                if (sending) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("🤖", fontSize = 16.sp)
                            Spacer(Modifier.width(8.dp))
                            Text(busyText, color = Teal, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        // نوار وضعیت گفتار صوتی (نسخهٔ ۱.۶) + وضعیت همیشه‌شنو (نسخهٔ ۱.۶.۱)
        val voiceLine = when (voiceState) {
            "listening" -> if (continuousMode) "🎧 همیشه‌شنو — در حال شنیدن... سوال‌تان را بگویید" else "🎙 در حال شنیدن... سوال‌تان را بگویید"
            "processing" -> "⏳ در حال پردازش گفتار..."
            else -> when {
                sending -> if (continuousMode) "🤖 در حال پاسخ‌دادن؛ سپس دوباره می‌شنوم..." else (voiceNotice ?: "")
                speaking -> if (continuousMode) "🔊 خواندن پاسخ؛ سپس دوباره می‌شنوم..." else (voiceNotice ?: "")
                continuousMode -> "🎧 آمادهٔ شنیدن — سوال بعدی را بگویید"
                else -> voiceNotice ?: ""
            }
        }
        if (voiceLine.isNotBlank()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(voiceLine, color = Teal, fontSize = 12.sp, modifier = Modifier.weight(1f))
                if (voiceState == "listening" && !continuousMode) {
                    Text(
                        "توقف",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .background(Teal, RoundedCornerShape(10.dp))
                            .clickable { stopVoice() }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                if (continuousMode) {
                    Text(
                        "پایان گفت‌وگو",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .background(Color(0xFFEF4444), RoundedCornerShape(10.dp))
                            .clickable { toggleContinuous() }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // چیپ‌های سوالات آماده (نسخهٔ ۱.۶) — یک لمس، بدون تایپ
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp)
        ) {
            items(quickQuestions) { chip ->
                Box(
                    Modifier
                        .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(20.dp))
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

        // نوار ورودی — با میکروفن پرسش صوتی (نسخهٔ ۱.۶) و دستیار همیشه‌شنو (نسخهٔ ۱.۶.۱)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(46.dp)
                    .background(Teal, CircleShape)
                    .clickable { shootFoodPhoto() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.PhotoCamera, "گرفتن عکس غذا", tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .size(46.dp)
                    .background(Navy, CircleShape)
                    .clickable { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.PhotoLibrary, "انتخاب از گالری", tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(8.dp))
            FaTextField(
                value = input,
                onValueChange = { input = it },
                label = "سوال یا درخواست خود را بنویسید...",
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(6.dp))
            // دستیار صوتی همیشه‌شنو — گفت‌وگوی پیوسته (نسخهٔ ۱.۶.۱)
            Box(
                Modifier
                    .size(46.dp)
                    .background(if (continuousMode) Color(0xFF7C3AED) else Navy, CircleShape)
                    .clickable { toggleContinuous() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Headset, "دستیار همیشه‌شنو (گفت‌وگوی پیوسته)", tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .size(46.dp)
                    .background(if (voiceState == "listening") Teal else Navy, CircleShape)
                    .clickable { startVoiceFlow() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Mic, "پرسش صوتی", tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .size(46.dp)
                    .background(if (input.isNotBlank() && !sending) Teal else Teal.copy(alpha = 0.4f), CircleShape)
                    .clickable { send(input) },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, "ارسال", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
    }
}