package ir.taghziehoshmand.app

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.fragment.app.FragmentActivity
import ir.taghziehoshmand.app.ai.configureAppCheck
import ir.taghziehoshmand.app.data.prefs.Settings
import ir.taghziehoshmand.app.ui.RootNav
import ir.taghziehoshmand.app.ui.theme.TaghzieTheme
import ir.taghziehoshmand.app.ui.theme.ThemeMode
import java.util.Locale

/** FragmentActivity برای پشتیبانی از BiometricPrompt (اثر انگشت) */
class MainActivity : FragmentActivity() {

    /** هدف ناوبری از نوتیفیکیشن: (مسیر، شناسه ضربه) — شناسه برای اجرای مجدد لازم است */
    private val navTarget = mutableStateOf<Pair<String, Long>?>(null)

    /** فارسی‌سازی کامل و راست‌به‌چپ */
    override fun attachBaseContext(newBase: Context) {
        val locale = Locale("fa")
        Locale.setDefault(locale)
        val config = Configuration(newBase.resources.configuration)
        config.setLocale(locale)
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        val container = TaghzieApp.container(this)
        container.billing.connect(
            onConnected = {
                container.billing.queryPurchasedProducts { _ -> }
            },
            onFailed = { /* کافه‌بازار روی دستگاه نصب نیست یا در دسترس نیست */ }
        )
        readTarget(intent)
        setContent {
            val settings by container.prefs.settingsFlow.collectAsState(initial = Settings())
            val systemDark = isSystemInDarkTheme()
            val isDark = when (settings.darkMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            LaunchedEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    ) { isDark },
                    navigationBarStyle = SystemBarStyle.auto(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    ) { isDark }
                )
            }
            TaghzieTheme(mode = settings.darkMode, dynamicColor = settings.dynamicColor) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    RootNav(
                        pendingTarget = navTarget.value?.first,
                        pendingSeq = navTarget.value?.second ?: 0L,
                        onPendingConsumed = { navTarget.value = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readTarget(intent)
    }

    override fun onDestroy() {
        TaghzieApp.container(this).billing.disconnect()
        super.onDestroy()
    }

    private fun readTarget(intent: Intent?) {
        val target = intent?.getStringExtra("nav_target")?.takeIf { it.isNotBlank() } ?: return
        val seq = intent.getLongExtra("nav_seq", System.currentTimeMillis())
        intent.removeExtra("nav_target")
        intent.removeExtra("nav_seq")
        navTarget.value = target to seq
    }
}
