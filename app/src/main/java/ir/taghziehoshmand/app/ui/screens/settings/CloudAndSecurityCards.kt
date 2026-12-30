package ir.taghziehoshmand.app.ui.screens.settings

import androidx.biometric.BiometricManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import ir.taghziehoshmand.app.R
import ir.taghziehoshmand.app.TaghzieApp
import ir.taghziehoshmand.app.cloud.BackupActionState
import ir.taghziehoshmand.app.cloud.BackupMetaUiState
import ir.taghziehoshmand.app.cloud.CloudBackupRepository
import ir.taghziehoshmand.app.cloud.CloudBackupViewModel
import ir.taghziehoshmand.app.cloud.GoogleSignInButton
import ir.taghziehoshmand.app.cloud.authStateFlow
import ir.taghziehoshmand.app.cloud.signOutGoogle
import ir.taghziehoshmand.app.core.Fa
import ir.taghziehoshmand.app.core.JalaliDate
import ir.taghziehoshmand.app.data.prefs.Settings
import ir.taghziehoshmand.app.ui.components.FaTextField
import ir.taghziehoshmand.app.ui.theme.Emerald
import ir.taghziehoshmand.app.ui.theme.EmeraldDeep
import ir.taghziehoshmand.app.ui.theme.Teal
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

@Composable
fun SecuritySettingsCard(
    pinSaved: String?,
    settings: Settings,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val container = TaghzieApp.container(context)
    val scope = rememberCoroutineScope()

    val bioOk = remember {
        runCatching {
            BiometricManager.from(context)
                .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
                BiometricManager.BIOMETRIC_SUCCESS
        }.getOrDefault(false)
    }

    var showPinDialog by remember { mutableStateOf(false) }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }

    val hasPin = !pinSaved.isNullOrBlank()

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (hasPin) Emerald.copy(alpha = 0.14f)
                            else MaterialTheme.colorScheme.surfaceVariant
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (hasPin) Icons.Filled.Lock else Icons.Filled.LockOpen,
                        contentDescription = null,
                        tint = if (hasPin) Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (hasPin) "قفل ۴ رقمی فعال است 🔒" else "قفل برنامه غیرفعال است",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        if (hasPin) "هنگام باز کردن برنامه رمز یا اثر انگشت درخواست می‌شود"
                        else "اختیاری: برای حفظ حریم خصوصی می‌توانید رمز ۴ رقمی و اثر انگشت بگذارید",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        newPin = ""
                        confirmPin = ""
                        pinError = null
                        showPinDialog = true
                    },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Teal,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("settings_set_pin_button")
                ) {
                    Text(
                        if (hasPin) "تغییر رمز ۴ رقمی" else "تنظیم رمز ۴ رقمی",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (hasPin) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                container.prefs.setPin(null)
                                if (settings.biometricUnlock) {
                                    container.prefs.saveSettings(settings.copy(biometricUnlock = false))
                                }
                                onToast("قفل رمز برنامه حذف شد")
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("settings_remove_pin_button")
                    ) {
                        Text(
                            "حذف رمز",
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "ورود با اثر انگشت",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        when {
                            !hasPin -> "ابتدا از دکمه بالا یک رمز ۴ رقمی تنظیم کنید"
                            !bioOk -> "این دستگاه حسگر اثر انگشت ندارد یا انگشتی ثبت نشده"
                            else -> "باز کردن برنامه با اثر انگشت به‌جای رمز ۴ رقمی"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.biometricUnlock && hasPin,
                    enabled = bioOk && hasPin,
                    onCheckedChange = { on ->
                        scope.launch { container.prefs.saveSettings(settings.copy(biometricUnlock = on)) }
                        onToast(if (on) "ورود با اثر انگشت فعال شد ✅" else "ورود با اثر انگشت غیرفعال شد")
                    },
                    colors = SwitchDefaults.colors(checkedTrackColor = Teal)
                )
            }
        }
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text(if (hasPin) "تغییر رمز ۴ رقمی" else "تنظیم رمز ۴ رقمی") },
            text = {
                Column {
                    FaTextField(
                        value = newPin,
                        onValueChange = {
                            if (it.length <= 4 && it.all { c -> c.isDigit() }) {
                                newPin = it
                                pinError = null
                            }
                        },
                        label = "رمز ۴ رقمی جدید",
                        keyboardType = KeyboardType.NumberPassword
                    )
                    Spacer(Modifier.height(10.dp))
                    FaTextField(
                        value = confirmPin,
                        onValueChange = {
                            if (it.length <= 4 && it.all { c -> c.isDigit() }) {
                                confirmPin = it
                                pinError = null
                            }
                        },
                        label = "تکرار رمز ۴ رقمی",
                        keyboardType = KeyboardType.NumberPassword
                    )
                    pinError?.let { err ->
                        Spacer(Modifier.height(8.dp))
                        Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    when {
                        newPin.length != 4 -> pinError = "رمز باید دقیقاً ۴ رقم باشد"
                        newPin != confirmPin -> pinError = "دو رمز با هم یکسان نیستند"
                        else -> {
                            scope.launch {
                                container.prefs.setPin(newPin)
                                showPinDialog = false
                                onToast("رمز ۴ رقمی ذخیره شد ✅")
                            }
                        }
                    }
                }) {
                    Text("ذخیره", color = Teal, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text("انصراف") }
            }
        )
    }
}

@Composable
fun GoogleCloudBackupCard(
    settings: Settings,
    onToast: (String) -> Unit
) {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(14.dp)) {
            val user = currentUser
            if (user == null) {
                var authError by remember { mutableStateOf<String?>(null) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Emerald.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.CloudUpload,
                            contentDescription = null,
                            tint = Emerald,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "پشتیبان‌گیری ابری با حساب گوگل",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "حساب گوگل خود را متصل کنید تا تمام وعده‌ها، وزن، آب، ورزش، برنامه غذایی و غذاهای شخصی امن در ابر ذخیره شوند.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                GoogleSignInButton(
                    label = "اتصال و ورود با حساب گوگل",
                    onAuthSuccess = {
                        authError = null
                        onToast("حساب گوگل با موفقیت متصل شد ✅")
                    },
                    onAuthError = { msg -> authError = msg }
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "نکته: در صورت مسدود بودن سرویس گوگل روی اینترنت فعلی (خطای ۴۰۳)، پیش از اتصال فیلترشکن (VPN) را روشن کنید.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                authError?.let { err ->
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            err,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
            } else {
                key(user.uid) {
                    AuthenticatedCloudBackupContent(
                        uid = user.uid,
                        email = user.email.orEmpty(),
                        displayName = user.displayName.orEmpty(),
                        settings = settings,
                        onToast = onToast
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthenticatedCloudBackupContent(
    uid: String,
    email: String,
    displayName: String,
    settings: Settings,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val container = TaghzieApp.container(context)
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val vm: CloudBackupViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val dbId = app.getString(R.string.firestore_database_id)
                val firestore = FirebaseFirestore.getInstance(dbId)
                val repo = CloudBackupRepository(firestore, container.db, container.prefs, app)
                CloudBackupViewModel(repo, uid)
            }
        }
    )

    val metaState by vm.metaState.collectAsStateWithLifecycle()
    val actionState by vm.actionState.collectAsStateWithLifecycle()

    var confirmRestore by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(actionState) {
        when (val st = actionState) {
            is BackupActionState.Done -> {
                onToast(st.message)
                vm.clearAction()
            }
            is BackupActionState.Error -> {
                onToast(st.message)
                vm.clearAction()
            }
            else -> Unit
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Emerald.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.CloudDone,
                contentDescription = null,
                tint = Emerald,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                displayName.ifBlank { "حساب گوگل متصل" },
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (email.isNotBlank()) {
                Text(
                    email,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        TextButton(
            onClick = {
                signOutGoogle(credentialManager, scope) {
                    onToast("از حساب گوگل خارج شدید")
                }
            },
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("google_sign_out_button")
        ) {
            Icon(
                Icons.AutoMirrored.Filled.Logout,
                contentDescription = "خروج از حساب گوگل",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text("خروج", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
    }

    Spacer(Modifier.height(10.dp))

    when (val st = metaState) {
        is BackupMetaUiState.Loading -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Teal)
                Spacer(Modifier.width(8.dp))
                Text(
                    "در حال بررسی وضعیت پشتیبان ابری...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        is BackupMetaUiState.Error -> {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Text(
                    st.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
        is BackupMetaUiState.Success -> {
            val meta = st.meta
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp)) {
                    if (meta == null) {
                        Text(
                            "هنوز نسخه پشتیبانی در حساب گوگل ذخیره نشده است.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val timeMs = meta.updatedAt?.toDate()?.time ?: meta.deviceTimeMs
                        val timeLabel = remember(timeMs) {
                            if (timeMs <= 0L) "نامشخص"
                            else {
                                val dt = Instant.ofEpochMilli(timeMs).atZone(ZoneId.systemDefault()).toLocalDateTime()
                                "${JalaliDate.full(dt.toLocalDate())} — ${Fa.num("%02d:%02d".format(dt.hour, dt.minute))}"
                            }
                        }
                        Text(
                            "آخرین پشتیبان ابری: $timeLabel",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = Teal
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "وعده‌ها: ${Fa.num(meta.mealsCount.toInt())} • آب: ${Fa.num(meta.watersCount.toInt())} • وزن: ${Fa.num(meta.weightsCount.toInt())} • ورزش: ${Fa.num(meta.exercisesCount.toInt())} • غذاهای شخصی: ${Fa.num(meta.customFoodsCount.toInt())}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (actionState is BackupActionState.Working) {
        Spacer(Modifier.height(10.dp))
        Text(
            (actionState as BackupActionState.Working).label,
            style = MaterialTheme.typography.bodySmall,
            color = Teal
        )
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(Modifier.fillMaxWidth(), color = Teal)
    }

    Spacer(Modifier.height(12.dp))

    val busy = actionState is BackupActionState.Working
    val hasRemote = (metaState as? BackupMetaUiState.Success)?.meta != null

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = { vm.backupNow() },
            enabled = !busy,
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = EmeraldDeep,
                contentColor = Color.White
            ),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .minimumInteractiveComponentSize()
                .testTag("cloud_backup_now_button")
        ) {
            Icon(Icons.Filled.CloudUpload, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text(
                "پشتیبان‌گیری ابری",
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Button(
            onClick = { confirmRestore = true },
            enabled = !busy && hasRemote,
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Teal,
                contentColor = Color.White
            ),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .minimumInteractiveComponentSize()
                .testTag("cloud_restore_now_button")
        ) {
            Icon(Icons.Filled.CloudDownload, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text(
                "بازیابی از ابر",
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    Spacer(Modifier.height(10.dp))

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                "پشتیبان‌گیری خودکار ابری",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                "در صورت اتصال اینترنت و ورود به حساب گوگل، هر ۱۲ ساعت به‌صورت خودکار پشتیبان تهیه می‌شود",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = settings.autoCloudBackup,
            onCheckedChange = { on ->
                scope.launch {
                    container.prefs.saveSettings(settings.copy(autoCloudBackup = on))
                    onToast(if (on) "پشتیبان‌گیری خودکار ابری فعال شد ✅" else "پشتیبان‌گیری خودکار ابری خاموش شد")
                }
            },
            colors = SwitchDefaults.colors(checkedTrackColor = Teal)
        )
    }

    if (hasRemote) {
        Spacer(Modifier.height(6.dp))
        TextButton(
            onClick = { confirmDelete = true },
            enabled = !busy,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("cloud_delete_backup_button")
        ) {
            Icon(
                Icons.Filled.DeleteOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                "حذف نسخه پشتیبان از حساب گوگل",
                color = MaterialTheme.colorScheme.error,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }

    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text("بازیابی از حساب گوگل") },
            text = {
                Text("با بازیابی نسخه ابری، داده‌های فعلی این گوشی با آخرین نسخه ذخیره‌شده در حساب گوگل جایگزین می‌شوند. ادامه می‌دهید؟")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestore = false
                    vm.restoreNow()
                }) { Text("بله، بازیابی کن", color = Teal, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRestore = false }) { Text("انصراف") }
            }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("حذف نسخه ابری") },
            text = {
                Text("نسخه پشتیبان ذخیره‌شده در حساب گوگل حذف می‌شود (داده‌های روی گوشی شما پاک نمی‌شوند).")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.deleteBackup()
                }) { Text("حذف نسخه ابری", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("انصراف") }
            }
        )
    }
}
