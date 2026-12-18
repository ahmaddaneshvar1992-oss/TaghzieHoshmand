package ir.taghziehoshmand.app.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.taghziehoshmand.app.TaghzieApp
import ir.taghziehoshmand.app.billing.AccessTier
import ir.taghziehoshmand.app.billing.AiAccessStatus
import ir.taghziehoshmand.app.billing.BazaarConnectionStatus
import ir.taghziehoshmand.app.billing.BillingManager
import ir.taghziehoshmand.app.billing.SubscriptionPlan
import ir.taghziehoshmand.app.billing.findComponentActivity
import ir.taghziehoshmand.app.core.DayUtil
import ir.taghziehoshmand.app.core.Fa
import ir.taghziehoshmand.app.ui.theme.Amber
import ir.taghziehoshmand.app.ui.theme.Emerald
import ir.taghziehoshmand.app.ui.theme.EmeraldBright
import ir.taghziehoshmand.app.ui.theme.EmeraldDeep
import ir.taghziehoshmand.app.ui.theme.NavyDeep
import ir.taghziehoshmand.app.ui.theme.Red
import ir.taghziehoshmand.app.ui.theme.isAppDark
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * کارت مدیریت نسخه ویژه، دوره تست ۲ روزه و سهمیه ۲ بار در روز (پرداخت درون‌برنامه‌ای کافه‌بازار با Poolakey)
 */
@Composable
fun BazaarPremiumCard(
    onToast: (String) -> Unit,
    modifier: Modifier = Modifier,
    quotaHeadline: String? = null
) {
    val context = LocalContext.current
    val container = TaghzieApp.container(context)
    val billing = container.billing
    val today = DayUtil.today()
    val access by billing.accessStatusFlow(today).collectAsState(initial = AiAccessStatus())
    val isPremium = access.isPremium
    val connStatus by billing.connectionStatus.collectAsState()
    var busy by remember { mutableStateOf(false) }
    val plans = BillingManager.SUBSCRIPTION_PLANS
    var selectedPlan by remember { mutableStateOf(plans[1]) } // پیش‌فرض: اشتراک ۳ ماهه محبوب‌ترین

    val perks = remember {
        listOf(
            "ثبت نامحدود وعده‌های غذایی ایرانی، آب مصرفی و اسکن بارکد",
            "گفتگو با هوش مصنوعی متنی GLM-4.7-Flash، تخمین کالری عکس غذا با GLM-4.6V-Flash و ثبت صوتی",
            "تحلیل هفتگی برنامه غذایی و خروجی گزارش‌های PDF و Excel"
        )
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isPremium) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            1.dp,
            if (isPremium) Emerald.copy(alpha = 0.45f)
            else if (access.tier == AccessTier.QUOTA_EXCEEDED) Red.copy(alpha = 0.45f)
            else Amber.copy(alpha = 0.45f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            if (!isPremium) {
                val isDark = isAppDark()
                val badgeBg = when (access.tier) {
                    AccessTier.FREE_TRIAL -> Emerald.copy(alpha = 0.14f)
                    AccessTier.DAILY_FREE -> Amber.copy(alpha = 0.15f)
                    AccessTier.QUOTA_EXCEEDED -> Red.copy(alpha = 0.14f)
                    AccessTier.PREMIUM -> Emerald.copy(alpha = 0.14f)
                }
                val badgeFg = when (access.tier) {
                    AccessTier.FREE_TRIAL -> if (isDark) EmeraldBright else EmeraldDeep
                    AccessTier.DAILY_FREE -> if (isDark) Amber else Color(0xFFB45309)
                    AccessTier.QUOTA_EXCEEDED -> Red
                    AccessTier.PREMIUM -> if (isDark) EmeraldBright else EmeraldDeep
                }
                val badgeText = quotaHeadline ?: when (access.tier) {
                    AccessTier.FREE_TRIAL ->
                        "🎁 تست رایگان ۲ روزه فعال است • ${Fa.num(access.trialDaysRemaining)} روز باقی‌مانده"
                    AccessTier.DAILY_FREE ->
                        "⚡ دوره ۲ روزه به پایان رسید • سهمیه امروز: ${Fa.num(access.dailyRemaining)} از ${Fa.num(access.dailyLimit)} اسکن/سؤال رایگان"
                    AccessTier.QUOTA_EXCEEDED ->
                        "⏳ ۲ اسکن/سؤال رایگان امروز استفاده شد — با ارتقا نامحدود شوید!"
                    AccessTier.PREMIUM -> ""
                }
                if (badgeText.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = badgeBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = badgeText,
                            color = badgeFg,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }
                if (access.hasNewUserOffer) {
                    val offerTimerText = rememberNewUserCountdownText(access.newUserOfferEndMs)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Amber.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, Amber.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "🎉 ${Fa.num(BillingManager.NEW_USER_DISCOUNT_PERCENT)}٪ تخفیف ویژه کاربر جدید",
                                color = if (isDark) Amber else Color(0xFFB45309),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = offerTimerText,
                                color = if (isDark) Amber else Color(0xFFB45309),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                if (isPremium) listOf(Emerald, EmeraldDeep)
                                else listOf(Amber, Color(0xFFD97706))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPremium) Icons.Filled.CheckCircle else Icons.Filled.WorkspacePremium,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (isPremium) "نسخه ویژه فعال است 👑" else "تغذیه هوشمند پلاس 👑",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isPremium) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isPremium) {
                            "تمامی امکانات پلاس از طریق کافه‌بازار برای شما باز است."
                        } else {
                            "۲ روز تست نامحدود + روزی ۲ اسکن رایگان • پلن‌های اشتراک با ۵۰٪ تخفیف (تومان)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isPremium) {
                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            perks.forEach { perk ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = if (isPremium) Emerald else Amber,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = perk,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isPremium) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            if (!isPremium) {
                Text(
                    text = "انتخاب پلن اشتراک (با ۵۰٪ تخفیف ویژه):",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    plans.forEach { plan ->
                        SubscriptionPlanOptionCard(
                            plan = plan,
                            selected = selectedPlan.id == plan.id,
                            onSelect = { selectedPlan = plan }
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val act = context.findComponentActivity()
                            if (act == null) {
                                onToast("پنجره فعال برنامه برای شروع خرید پیدا نشد")
                                return@Button
                            }
                            busy = true
                            billing.purchase(
                                activity = act,
                                productId = selectedPlan.productId,
                                onSuccess = {
                                    busy = false
                                    onToast("${selectedPlan.title} با موفقیت فعال شد! 🎉")
                                },
                                onCanceled = {
                                    busy = false
                                    onToast("خرید لغو شد")
                                },
                                onFailed = { err ->
                                    busy = false
                                    onToast(err.message ?: "خطا در ارتباط با پرداخت کافه‌بازار")
                                }
                            )
                        },
                        enabled = !busy,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldDeep,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1.35f)
                            .heightIn(min = 48.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("bazaar_buy_premium_button")
                    ) {
                        if (busy) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                Icons.Filled.ShoppingBag,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "خرید • ${Fa.toman(selectedPlan.discountedPriceToman)}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            busy = true
                            billing.queryPurchasedProducts { hasPremium ->
                                busy = false
                                onToast(
                                    if (hasPremium) "خرید قبلی شما بازیابی و فعال شد ✅"
                                    else if (!billing.isBazaarInstalled()) "اپلیکیشن کافه‌بازار روی گوشی نصب نیست"
                                    else "خرید قبلی برای این حساب پیدا نشد"
                                )
                            }
                        },
                        enabled = !busy,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("bazaar_restore_purchase_button")
                    ) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "بررسی خرید",
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                OutlinedButton(
                    onClick = {
                        busy = true
                        billing.queryPurchasedProducts { hasPremium ->
                            busy = false
                            onToast(
                                if (hasPremium) "اشتراک نسخه ویژه کافه‌بازار تأیید شد ✅"
                                else "وضعیت محلی فعال است (کافه‌بازار در دسترس نبود)"
                            )
                        }
                    },
                    enabled = !busy,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("bazaar_verify_purchase_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "استعلام مجدد از کافه‌بازار",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!billing.isBazaarInstalled() || connStatus == BazaarConnectionStatus.UNAVAILABLE || !billing.isRsaConfigured) {
                Spacer(Modifier.height(8.dp))
                val statusNote = buildString {
                    if (!billing.isBazaarInstalled()) {
                        append("کافه‌بازار روی این دستگاه نصب نیست؛ پس از نصب بازار، خرید فعال می‌شود.")
                    } else if (!billing.isRsaConfigured) {
                        append("برای انتشار نهایی، کلید RSA را از پیشخوان کافه‌بازار در BillingManager.kt قرار دهید.")
                    } else {
                        append("در حال آماده‌سازی ارتباط با سرویس پرداخت کافه‌بازار…")
                    }
                }
                Text(
                    text = statusNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** نشانگر جمع‌وجور وضعیت تست رایگان / سهمیه روزانه برای صفحه چت هوشمند */
@Composable
fun AiAccessStatusPill(
    status: AiAccessStatus,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = when (status.tier) {
        AccessTier.PREMIUM -> "👑 نسخه پلاس کافه‌بازار فعال (نامحدود)"
        AccessTier.FREE_TRIAL -> "🎁 تست رایگان: ${Fa.num(status.trialDaysRemaining)} روز مانده • ارتقا به پلاس"
        AccessTier.DAILY_FREE -> "⚡ سهمیه رایگان امروز: ${Fa.num(status.dailyRemaining)} از ${Fa.num(status.dailyLimit)} • ارتقا"
        AccessTier.QUOTA_EXCEEDED -> "🔒 سهمیه رایگان امروز تمام شد • خرید از کافه‌بازار"
    }
    val bg = when (status.tier) {
        AccessTier.PREMIUM -> Emerald.copy(alpha = 0.2f)
        AccessTier.FREE_TRIAL -> Emerald.copy(alpha = 0.16f)
        AccessTier.DAILY_FREE -> Amber.copy(alpha = 0.18f)
        AccessTier.QUOTA_EXCEEDED -> Red.copy(alpha = 0.18f)
    }
    val fg = when (status.tier) {
        AccessTier.PREMIUM -> Emerald
        AccessTier.FREE_TRIAL -> Emerald
        AccessTier.DAILY_FREE -> Amber
        AccessTier.QUOTA_EXCEEDED -> Red
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.45f)),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .testTag("ai_access_status_pill")
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

/** بنر جمع‌وجور نسخه ویژه کافه‌بازار در صفحه خانه — پس از خرید خودکار پنهان می‌شود */
@Composable
fun DashboardBazaarBanner(
    onOpenSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val access by TaghzieApp.container(context).billing.accessStatusFlow(DayUtil.today())
        .collectAsState(initial = AiAccessStatus())
    if (access.isPremium) return

    val subtitle = when {
        access.isInFreeTrial ->
            "🎁 تست رایگان ${Fa.num(access.trialDaysRemaining)} روز مانده • اشتراک با ۵۰٪ تخفیف از ۲۵۰٬۰۰۰ تومان"
        access.isTrialExpired ->
            "🔒 دوره ۲ روزه تمام شد • برای ثبت غذا و آب اشتراک تهیه کنید"
        else -> ""
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, Amber.copy(alpha = 0.45f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable { onOpenSheet() }
            .testTag("dashboard_bazaar_premium_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Amber.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.WorkspacePremium,
                    contentDescription = null,
                    tint = Amber,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "نسخه ویژه تغذیه هوشمند 👑",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = EmeraldDeep
            ) {
                Text(
                    "ارتقا",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BazaarPremiumBottomSheet(
    onDismiss: () -> Unit,
    onToast: (String) -> Unit,
    quotaHeadline: String? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            BazaarPremiumCard(
                quotaHeadline = quotaHeadline,
                onToast = { msg ->
                    onToast(msg)
                    if (msg.contains("موفقیت") || msg.contains("فعال شد")) {
                        onDismiss()
                    }
                }
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SubscriptionPlanOptionCard(
    plan: SubscriptionPlan,
    selected: Boolean,
    onSelect: () -> Unit
) {
    val isDark = isAppDark()
    val selectedAccent = if (isDark) EmeraldBright else EmeraldDeep
    val borderColor = if (selected) selectedAccent else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val bgColor = if (selected) Emerald.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        border = BorderStroke(if (selected) 1.6.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .minimumInteractiveComponentSize()
            .clickable { onSelect() }
            .testTag("subscription_plan_${plan.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (selected) EmeraldDeep else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = plan.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (selected) EmeraldDeep else Amber.copy(alpha = 0.22f)
                    ) {
                        Text(
                            text = plan.badge,
                            color = if (selected) Color.White else if (isDark) Amber else Color(0xFFB45309),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = plan.durationLabel,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = Fa.toman(plan.originalPriceToman),
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textDecoration = TextDecoration.LineThrough
                )
                Text(
                    text = Fa.toman(plan.discountedPriceToman),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = selectedAccent
                )
            }
        }
    }
}

@Composable
private fun rememberNewUserCountdownText(offerEndMs: Long): String {
    var nowMs by remember(offerEndMs) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(offerEndMs) {
        while (offerEndMs > System.currentTimeMillis()) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }
    val remSec = ((offerEndMs - nowMs).coerceAtLeast(0L) / 1000L)
    val h = (remSec / 3600L).toInt()
    val m = ((remSec % 3600L) / 60L).toInt()
    val s = (remSec % 60L).toInt()
    return Fa.num(String.format(Locale.US, "%02d:%02d:%02d", h, m, s))
}

/**
 * بنر مدرن تخفیف ویژه کاربر جدید (۴۸ ساعته) با طراحی زمردی-طلایی و شمارش معکوس زنده.
 */
@Composable
fun NewUserDiscountBanner(
    offerEndMs: Long,
    onOpenOffer: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var nowMs by remember(offerEndMs) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(offerEndMs) {
        while (offerEndMs > System.currentTimeMillis()) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }
    val remSec = ((offerEndMs - nowMs).coerceAtLeast(0L) / 1000L)
    if (remSec <= 0L) return

    val h = (remSec / 3600L).toInt()
    val m = ((remSec % 3600L) / 60L).toInt()
    val s = (remSec % 60L).toInt()

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent,
        border = BorderStroke(1.2.dp, Amber.copy(alpha = 0.65f)),
        shadowElevation = 4.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        NavyDeep,
                        EmeraldDeep,
                        Color(0xFF115E59)
                    )
                )
            )
            .clickable { onOpenOffer() }
            .testTag("new_user_discount_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Amber.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.LocalOffer,
                    contentDescription = null,
                    tint = Color(0xFFFCD34D),
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(Modifier.width(10.dp))

            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Amber
                    ) {
                        Text(
                            "${Fa.num(BillingManager.NEW_USER_DISCOUNT_PERCENT)}٪ تخفیف",
                            color = NavyDeep,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "تخفیف ویژه کاربر جدید",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    "۱ ماهه ۲۵۰٬۰۰۰ • ۳ ماهه ۴۰۰٬۰۰۰ • ۱ ساله ۸۰۰٬۰۰۰ تومان",
                    color = Color.White.copy(alpha = 0.86f),
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(6.dp))

            // شمارش معکوس مدرن شیشه‌ای (ثانیه : دقیقه : ساعت)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                CountdownDigitPill(Fa.num(String.format(Locale.US, "%02d", s)))
                Text(":", color = Color(0xFFFCD34D), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                CountdownDigitPill(Fa.num(String.format(Locale.US, "%02d", m)))
                Text(":", color = Color(0xFFFCD34D), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                CountdownDigitPill(Fa.num(String.format(Locale.US, "%02d", h)))
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("dismiss_new_user_offer_button")
            ) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = "بستن تخفیف کاربر جدید",
                    tint = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun CountdownDigitPill(value: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color.White.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
    ) {
        Text(
            text = value,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
        )
    }
}

/**
 * صفحه مسدودسازی ثبت غذا و آب پس از اتمام دوره آزمایشی ۲ روزه تا زمان خرید اشتراک
 */
@Composable
fun TrialExpiredPaywallGate(
    headerTitle: String,
    featureName: String,
    showBack: Boolean = false,
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val isDark = isAppDark()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CurvedHeader(
            title = headerTitle,
            subtitle = "دوره آزمایشی ۲ روزه به پایان رسید",
            showBack = showBack,
            onBack = onBack
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = if (isDark) Red.copy(alpha = 0.14f) else Color(0xFFFEF2F2),
                border = BorderStroke(1.dp, Red.copy(alpha = 0.42f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("trial_expired_gate_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(Red.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = "نیازمند خرید اشتراک",
                            tint = Red,
                            modifier = Modifier.size(25.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "دسترسی $featureName قفل شد",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "مهلت استفاده رایگان ۲ روزه شما به پایان رسیده است. برای ادامه $featureName و استفاده نامحدود از برنامه، اشتراک نسخه پلاس را تهیه کنید.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 19.sp
                        )
                    }
                }
            }

            BazaarPremiumCard(
                quotaHeadline = "🔒 دوره ۲ روزه تمام شد • برای فعال‌سازی $featureName خرید را انجام دهید",
                onToast = { msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }
            )

            Spacer(Modifier.height(12.dp))
        }
    }
}

