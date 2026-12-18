package ir.taghziehoshmand.app.ui.screens.auth

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import ir.taghziehoshmand.app.R
import ir.taghziehoshmand.app.TaghzieApp
import ir.taghziehoshmand.app.core.Fa
import ir.taghziehoshmand.app.ui.components.AnimatedFormSection
import ir.taghziehoshmand.app.ui.components.FaTextField
import ir.taghziehoshmand.app.ui.components.PrimaryButton
import ir.taghziehoshmand.app.ui.components.StaggeredFadeSlide
import ir.taghziehoshmand.app.ui.components.rememberEntranceVisible
import ir.taghziehoshmand.app.ui.theme.Navy
import ir.taghziehoshmand.app.ui.theme.Teal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * ورود و ثبت‌نام محلی (کاملاً آفلاین).
 * ثبت‌نام: نام + رمز ۴ رقمی اختیاری برای قفل برنامه.
 * ورود: بررسی رمز قبلی.
 */
@Composable
fun AuthScreen(
    mode: AuthMode,
    onDone: () -> Unit,
    showBiometric: Boolean = false
) {
    val container = TaghzieApp.container(androidx.compose.ui.platform.LocalContext.current)
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val isRegister = mode == AuthMode.REGISTER

    // اثر انگشت — فقط دستگاه دارای بیومتریک (نسخه ۱.۵.۱)
    val activity = LocalContext.current as? androidx.fragment.app.FragmentActivity
    val biometricAvailable = remember {
        runCatching {
            activity != null && androidx.biometric.BiometricManager.from(activity)
                .canAuthenticate(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
                androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS
        }.getOrDefault(false)
    }
    fun launchBiometric() {
        val act = activity ?: return
        val prompt = androidx.biometric.BiometricPrompt(
            act,
            ContextCompat.getMainExecutor(act),
            object : androidx.biometric.BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: androidx.biometric.BiometricPrompt.AuthenticationResult) {
                    onDone()
                }
                // خطا/لغو → کاربر با رمز وارد می‌شود؛ پیامی لازم نیست
            }
        )
        val info = androidx.biometric.BiometricPrompt.PromptInfo.Builder()
            .setTitle("ورود با اثر انگشت")
            .setSubtitle("برای باز کردن «تغذیه هوشمند» انگشت خود را روی حسگر بگذارید")
            .setNegativeButtonText("استفاده از رمز")
            .build()
        prompt.authenticate(info)
    }

    val entered = rememberEntranceVisible()

    Box(Modifier.fillMaxSize().background(Navy)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(72.dp))
            StaggeredFadeSlide(visible = entered, index = 0) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        modifier = Modifier.size(96.dp),
                        shape = RoundedCornerShape(26.dp),
                        color = Color(0xFFFFFFFD),
                        shadowElevation = 8.dp
                    ) {
                        Image(
                            painter = painterResource(R.drawable.app_brand_logo),
                            contentDescription = "لوگوی تغذیه هوشمند",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp)
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("تغذیه هوشمند", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "مشاور تغذیه و کالری‌شماری شخصی شما",
                        color = Color(0xFF9DB2C4),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
            Spacer(Modifier.height(36.dp))

            StaggeredFadeSlide(visible = entered, index = 1) {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(22.dp)) {
                    Text(
                        if (isRegister) "ثبت‌نام" else "ورود",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Navy,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(18.dp))

                    if (isRegister) {
                        FaTextField(value = name, onValueChange = { name = it }, label = "نام شما (مثلاً: سارا)")
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "برای شروع نیازی به رمز نیست؛ هر زمان خواستید از «تنظیمات ← امنیت» قفل بگذارید.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        FaTextField(
                            value = pin,
                            onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) pin = it },
                            label = "رمز ۴ رقمی",
                            keyboardType = KeyboardType.NumberPassword
                        )
                    }

                    AnimatedFormSection(visible = error != null) {
                        error?.let { msg ->
                            Column {
                                Spacer(Modifier.height(8.dp))
                                Text(msg, color = Color(0xFFEF4444), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    Spacer(Modifier.height(18.dp))
                    PrimaryButton(
                        text = if (isRegister) "شروع" else "ورود",
                        emoji = if (isRegister) "🚀" else "🔓",
                        onClick = {
                            scope.launch {
                                if (isRegister) {
                                    onDone()
                                } else {
                                    // نسخهٔ ۱.۹: قفل زمانی پس از ۵ تلاش ناموفق + تأیید هش PBKDF2
                                    val lockUntil = container.prefs.pinLockUntilFlow.first()
                                    if (lockUntil > System.currentTimeMillis()) {
                                        val mins = ((lockUntil - System.currentTimeMillis()) / 60_000L) + 1
                                        error = "پس از تلاش‌های ناموفق، ورود موقتاً قفل شده؛ حدود $mins دقیقهٔ دیگر تلاش کنید"
                                    } else {
                                        val ok = withContext(Dispatchers.IO) { container.prefs.verifyPin(pin) }
                                        if (ok) onDone() else {
                                            container.prefs.recordPinFailure()
                                            error = "رمز اشتباه است؛ پس از ۵ تلاش ناموفق، ورود ۵ دقیقه قفل می‌شود"
                                        }
                                    }
                                }
                            }
                        }
                    )

                    // ورود با اثر انگشت — فقط روی صفحه قفل و اگر دستگاه پشتیبانی کند
                    if (!isRegister && showBiometric && biometricAvailable) {
                        Spacer(Modifier.height(14.dp))
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .background(Color(0xFFE8F7FB), RoundedCornerShape(14.dp))
                                .clickable { launchBiometric() }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("🖐️", fontSize = 20.sp)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "ورود با اثر انگشت",
                                    color = Navy,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                        }
                        // در اولین نمایش صفحه قفل، پنجره بیومتریک خودکار باز می‌شود
                        LaunchedEffect(Unit) { launchBiometric() }
                    }
                }
            }
            }

            Spacer(Modifier.height(24.dp))
            StaggeredFadeSlide(visible = entered, index = 2) {
                Text(
                    "همه داده‌ها فقط روی خود گوشی شما ذخیره می‌شود",
                    color = Color(0xFF7E93A8),
                    fontSize = 11.sp
                )
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}

enum class AuthMode { REGISTER, LOGIN }

/** صفحه قفل با رمز — و اگر فعال باشد، با اثر انگشت (نسخه ۱.۵.۱) */
@Composable
fun LockScreen(onUnlock: () -> Unit) {
    val container = TaghzieApp.container(LocalContext.current)
    val settings by container.prefs.settingsFlow.collectAsState(initial = ir.taghziehoshmand.app.data.prefs.Settings())
    AuthScreen(mode = AuthMode.LOGIN, onDone = onUnlock, showBiometric = settings.biometricUnlock)
}
