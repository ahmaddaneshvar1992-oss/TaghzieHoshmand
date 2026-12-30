package ir.taghziehoshmand.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

private val LightScheme = lightColorScheme(
    primary = Teal,
    onPrimary = Color.White,
    primaryContainer = TealSoft,
    onPrimaryContainer = EmeraldDeep,
    secondary = Emerald,
    onSecondary = Color.White,
    secondaryContainer = EmeraldSoft,
    onSecondaryContainer = EmeraldDeep,
    tertiary = EmeraldMint,
    onTertiary = Color.White,
    background = BgLight,
    onBackground = TextDark,
    surface = CardWhite,
    onSurface = TextDark,
    surfaceVariant = Color(0xFFEAF3ED),
    onSurfaceVariant = TextGray,
    outline = LineGray,
    error = Red,
    onError = Color.White
)

private val DarkScheme = darkColorScheme(
    primary = TealGlow,
    onPrimary = Color(0xFF04261D),
    primaryContainer = Color(0xFF123D31),
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = Color(0xFF4ADE80),
    onSecondary = Color(0xFF04261D),
    secondaryContainer = CardDark,
    onSecondaryContainer = TextLight,
    tertiary = Green,
    onTertiary = Color(0xFF04261D),
    background = BgDark,
    onBackground = TextLight,
    surface = CardDark2,
    onSurface = TextLight,
    surfaceVariant = CardDark,
    onSurfaceVariant = TextLightGray,
    outline = LineDark,
    error = Red,
    onError = Color.White
)

/** حالت تم: سیستم / روشن / تیره */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** تشخیص پویا و دقیق حالت تاریک در سراسر برنامه */
@Composable
fun isAppDark(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.25f

/**
 * تم اپ — پالت سبز زمردی و نعنایی روشن و تاریک.
 * با [dynamicColor] در اندروید ۱۲+ رنگ از کاغذدیواری سیستم گرفته می‌شود (Material You).
 */
@Composable
fun TaghzieTheme(
    mode: ThemeMode = ThemeMode.LIGHT,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val scheme = when {
        dynamicColor && android.os.Build.VERSION.SDK_INT >= 31 -> {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            if (dark) androidx.compose.material3.dynamicDarkColorScheme(ctx)
            else androidx.compose.material3.dynamicLightColorScheme(ctx)
        }
        dark -> DarkScheme
        else -> LightScheme
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = AppTypography,
        content = content
    )
}

/** برای کامپوننت‌هایی که پنل روشن روی زمردی دارند */
object DarkPanel {
    val bg = EmeraldDeep
    val card = Color.White
    val onCard = TextDark
    val accent = Teal
}
