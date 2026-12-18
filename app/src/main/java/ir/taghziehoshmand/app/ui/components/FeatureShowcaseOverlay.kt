package ir.taghziehoshmand.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.taghziehoshmand.app.core.Fa
import ir.taghziehoshmand.app.ui.theme.Amber
import ir.taghziehoshmand.app.ui.theme.BlueWater
import ir.taghziehoshmand.app.ui.theme.Emerald
import ir.taghziehoshmand.app.ui.theme.EmeraldBright
import ir.taghziehoshmand.app.ui.theme.EmeraldDeep
import ir.taghziehoshmand.app.ui.theme.PurpleMacro
import ir.taghziehoshmand.app.ui.theme.Teal

private data class FeatureGuideStep(
    val title: String,
    val locationBadge: String,
    val description: String,
    val tip: String,
    val icon: ImageVector,
    val accent: Color
)

/** راهنمای تعاملی معرفی امکانات برنامه — فقط در اولین ورود پس از نصب نمایش داده می‌شود */
@Composable
fun FeatureShowcaseOverlay(
    userName: String,
    onDismiss: () -> Unit
) {
    val cleanName = userName.takeIf { it.isNotBlank() } ?: "دوست عزیز"
    val steps = remember(cleanName) {
        listOf(
            FeatureGuideStep(
                title = "خوش آمدی، $cleanName! با داشبورد آشنا شو",
                locationBadge = "صفحه خانه • بالای صفحه و حلقه کالری",
                description = "بالای صفحه تصویر پروفایل شماست (با لمس آن می‌توانید عکس پروفایل بگذارید) و کنار آن دکمه تم روشن/تیره، یادآورها و تنظیمات قرار دارد. حلقه وسط صفحه کالری مصرفی و باقی‌مانده را زنده نشان می‌دهد.",
                tip = "کارت سه‌ستونه زیر حلقه، میزان پروتئین، کربوهیدرات و چربی امروز را نمایش می‌دهد.",
                icon = Icons.Filled.Eco,
                accent = Emerald
            ),
            FeatureGuideStep(
                title = "ثبت غذا با عکس، جستجو، بارکد و صدا",
                locationBadge = "تب غذا و اقدام سریع داشبورد",
                description = "از غذای خود عکس بگیرید تا GLM-4.6V-Flash کالری را تخمین بزند، نام غذا را از بانک ۳۳۹ غذای ایرانی جستجو کنید، بارکد بسته‌بندی‌ها را اسکن کنید یا با گفتار فارسی وعده خود را فوری ثبت کنید.",
                tip = "نمونه گفتار: «دو تخم‌مرغ سرخ‌شده و گوجه سرخ‌شده و یک کف دست نان».",
                icon = Icons.Filled.Restaurant,
                accent = EmeraldBright
            ),
            FeatureGuideStep(
                title = "مربی هوشمند GLM (متنی + تصویر + آفلاین)",
                locationBadge = "تب مربی AI در نوار پایین",
                description = "از مربی هوشمند (متصل به GLM-4.7-Flash متنی و GLM-4.6V-Flash برای عکس غذا) برای پیشنهاد شام سبک، برنامه ورزشی و تحلیل هفته سوال بپرسید. هنگام قطعی اینترنت نیز هوش مصنوعی آفلاین همیشه پاسخ‌گوست.",
                tip = "می‌توانید پاسخ‌های مربی را با صدای فارسی هم گوش دهید.",
                icon = Icons.Filled.AutoAwesome,
                accent = Teal
            ),
            FeatureGuideStep(
                title = "ثبت آب، ورزش، قدم و حالت رمضان",
                locationBadge = "کارت‌های اقدام سریع و یادآورها",
                description = "مصرف آب روزانه و فعالیت‌های ورزشی خود را ثبت کنید تا هدف کالری پویا و هدف آب هوشمند دقیق تنظیم شوند. با یادآور هوشمند وعده‌ها، زمان صبحانه/ناهار/شام فراموش نمی‌شود.",
                tip = "اگر روزه می‌گیرید، از تنظیمات می‌توانید حالت رمضان (افطار تا سحر) را فعال کنید.",
                icon = Icons.Filled.WaterDrop,
                accent = BlueWater
            ),
            FeatureGuideStep(
                title = "آمار، پیش‌بینی وزن و خروجی پزشکی",
                locationBadge = "تب آمار در نوار پایین",
                description = "نمودار کالری ۷ روزه، روند تغییرات وزن، پیش‌بینی وزن ۳۰ روز آینده و هدف کالری تطبیقی را ببینید. در تنظیمات هم خروجی PDF، Excel و CSV قابل دریافت است.",
                tip = "هدف کالری تطبیقی بر اساس سرعت واقعی تغییر وزن شما به‌روزرسانی می‌شود.",
                icon = Icons.Filled.BarChart,
                accent = PurpleMacro
            ),
            FeatureGuideStep(
                title = "پشتیبان ابری گوگل، قفل برنامه و پشتیبانی",
                locationBadge = "تنظیمات و پروفایل کاربری",
                description = "برای اطمینان از حفظ داده‌ها، از حساب گوگل برای پشتیبان‌گیری ابری استفاده کنید یا فایل JSON بگیرید. رمز ۴ رقمی و اثر انگشت هم به‌صورت اختیاری در بخش امنیت تنظیمات در دسترس است.",
                tip = "هر سوال یا پیشنهادی داشتید، از بخش پشتیبانی مستقیم به جیمیل توسعه‌دهنده پیام بدهید.",
                icon = Icons.Filled.CloudDone,
                accent = Amber
            )
        )
    }

    var idx by remember { mutableIntStateOf(0) }
    val step = steps[idx]

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.68f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 20.dp)
            .testTag("feature_guide_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            shadowElevation = 16.dp,
            border = BorderStroke(1.dp, step.accent.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                // نوار بالایی: شماره مرحله + دکمه رد کردن
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = step.accent.copy(alpha = 0.14f)
                    ) {
                        Text(
                            "آشنایی با امکانات • ${Fa.num(idx + 1)} از ${Fa.num(steps.size)}",
                            color = step.accent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("feature_guide_skip_button")
                    ) {
                        Text(
                            "رد کردن",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                LinearProgressIndicator(
                    progress = { (idx + 1f) / steps.size.toFloat() },
                    color = step.accent,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                )

                Spacer(Modifier.height(18.dp))

                AnimatedContent(
                    targetState = step,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "featureGuideContent"
                ) { current ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(current.accent.copy(alpha = 0.22f), current.accent.copy(alpha = 0.10f))
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(current.accent),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    current.icon,
                                    contentDescription = current.title,
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                current.locationBadge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }

                        Spacer(Modifier.height(10.dp))

                        Text(
                            current.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )

                        Spacer(Modifier.height(10.dp))

                        Text(
                            current.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            lineHeight = 22.sp
                        )

                        Spacer(Modifier.height(12.dp))

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "💡 ${current.tip}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Start,
                                lineHeight = 19.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                // نشانگر نقطه‌ای مراحل
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(steps.size) { i ->
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 3.dp)
                                .height(7.dp)
                                .width(if (i == idx) 22.dp else 7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (i == idx) step.accent
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                )
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (idx > 0) {
                        OutlinedButton(
                            onClick = { idx-- },
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("feature_guide_prev_button")
                        ) {
                            Text(
                                "قبلی",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Button(
                        onClick = {
                            if (idx < steps.lastIndex) idx++ else onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldDeep,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1.6f)
                            .heightIn(min = 48.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("feature_guide_next_button")
                    ) {
                        Text(
                            if (idx < steps.lastIndex) "امکان بعدی" else "متوجه شدم، بزن بریم! ✅",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
