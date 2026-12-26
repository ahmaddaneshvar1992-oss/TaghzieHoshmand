package ir.taghziehoshmand.app.billing

import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import ir.cafebazaar.poolakey.Connection
import ir.cafebazaar.poolakey.Payment
import ir.cafebazaar.poolakey.config.PaymentConfiguration
import ir.cafebazaar.poolakey.config.SecurityCheck
import ir.cafebazaar.poolakey.entity.PurchaseInfo
import ir.cafebazaar.poolakey.request.PurchaseRequest
import ir.taghziehoshmand.app.core.DayUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.security.KeyFactory
import java.security.spec.X509EncodedKeySpec
import kotlin.math.ceil

private val Context.billingDataStore by preferencesDataStore(name = "billing_prefs")

enum class BazaarConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    UNAVAILABLE
}

enum class AccessTier {
    PREMIUM,
    FREE_TRIAL,
    DAILY_FREE,
    QUOTA_EXCEEDED
}

data class AiAccessStatus(
    val tier: AccessTier = AccessTier.FREE_TRIAL,
    val isPremium: Boolean = false,
    val isInFreeTrial: Boolean = true,
    val trialDaysRemaining: Int = BillingManager.TRIAL_DAYS,
    val dailyRemaining: Int = BillingManager.DAILY_FREE_AI_LIMIT,
    val dailyLimit: Int = BillingManager.DAILY_FREE_AI_LIMIT,
    val newUserOfferEndMs: Long = 0L
) {
    val canUseAi: Boolean get() = tier != AccessTier.QUOTA_EXCEEDED
    val canLogFoodAndWater: Boolean get() = isPremium || isInFreeTrial
    /** پاسخ آنلاین (کلید پیش‌فرض GLM) فقط با اشتراک فعال یا دورهٔ تست — نسخهٔ ۱.۱۳.۲ */
    val hasOnlineAi: Boolean get() = isPremium || isInFreeTrial
    val isTrialExpired: Boolean get() = !isPremium && !isInFreeTrial
    val newUserOfferRemainingMs: Long
        get() = if (isPremium || newUserOfferEndMs <= 0L) 0L
        else (newUserOfferEndMs - System.currentTimeMillis()).coerceAtLeast(0L)
    val hasNewUserOffer: Boolean get() = !isPremium && newUserOfferRemainingMs > 0L
}

data class SubscriptionPlan(
    val id: String,
    val productId: String,
    val title: String,
    val durationLabel: String,
    val badge: String,
    val originalPriceToman: Int,
    val discountedPriceToman: Int,
    val discountPercent: Int = BillingManager.NEW_USER_DISCOUNT_PERCENT
)

/**
 * مدیریت پرداخت درون‌برنامه‌ای کافه‌بازار با کتابخانه رسمی Poolakey
 * و ذخیرهٔ وضعیت خرید در DataStore روی دستگاه کاربر (بدون نیاز به سرور).
 */
class BillingManager(private val context: Context) {

    companion object {
        // ================== این قسمت را پیش از انتشار در پیشخوان کافه‌بازار تنظیم کنید ==================
        // کلید RSA عمومی خود را از پنل توسعه‌دهندگان کافه‌بازار (پیشخوان -> پرداخت درون‌برنامه‌ای) اینجا قرار دهید.
        const val RSA_PUBLIC_KEY = ""
        const val PRODUCT_ID = "premium_unlock"
        const val PRODUCT_1M_ID = "premium_1_month"
        const val PRODUCT_3M_ID = "premium_3_months"
        const val PRODUCT_1Y_ID = "premium_1_year"
        const val TRIAL_DAYS = 2
        const val DAILY_FREE_AI_LIMIT = 2
        const val NEW_USER_OFFER_HOURS = 48L
        const val NEW_USER_DISCOUNT_PERCENT = 50

        val SUBSCRIPTION_PLANS = listOf(
            SubscriptionPlan(
                id = "monthly",
                productId = PRODUCT_1M_ID,
                title = "اشتراک ۱ ماهه",
                durationLabel = "۳۰ روز دسترسی کامل",
                badge = "۵۰٪ تخفیف",
                originalPriceToman = 500_000,
                discountedPriceToman = 250_000
            ),
            SubscriptionPlan(
                id = "halfyear",
                productId = PRODUCT_3M_ID,
                title = "اشتراک ۶ ماهه",
                durationLabel = "۱۸۰ روز دسترسی کامل",
                badge = "محبوب‌ترین • ۵۰٪ تخفیف",
                originalPriceToman = 800_000,
                discountedPriceToman = 400_000
            ),
            SubscriptionPlan(
                id = "yearly",
                productId = PRODUCT_1Y_ID,
                title = "اشتراک ۱ ساله",
                durationLabel = "۳۶۵ روز دسترسی کامل",
                badge = "به‌صرفه‌ترین • ۶۳٪ تخفیف",
                originalPriceToman = 1_500_000,
                discountedPriceToman = 550_000
            )
        )
        // ===============================================================================================

        private const val BAZAAR_PACKAGE = "com.farsitel.bazaar"
        private const val DAY_MS = 24L * 60L * 60L * 1000L
        private const val NEW_USER_OFFER_MS = NEW_USER_OFFER_HOURS * 60L * 60L * 1000L
    }

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** بررسی معتبر بودن کلید RSA پیش از فعال‌سازی SecurityCheck.Enable تا در حالت پیش‌نمایش کرش نکند */
    val isRsaConfigured: Boolean = isValidRsaPublicKey(RSA_PUBLIC_KEY)

    private val paymentConfig = PaymentConfiguration(
        localSecurityCheck = if (isRsaConfigured) {
            SecurityCheck.Enable(rsaPublicKey = RSA_PUBLIC_KEY.trim())
        } else {
            SecurityCheck.Disable
        }
    )

    private val payment = Payment(appContext, paymentConfig)
    private var connection: Connection? = null
    @Volatile private var isPoolakeyConnected = false

    private val PREMIUM_KEY = booleanPreferencesKey("is_premium")
    private val PURCHASE_TOKEN_KEY = stringPreferencesKey("purchase_token")
    private val PURCHASE_TIME_KEY = stringPreferencesKey("purchase_order_id")
    private val TRIAL_START_MS_KEY = longPreferencesKey("trial_start_ms")
    private val DAILY_AI_DAY_KEY = longPreferencesKey("daily_ai_day")
    private val DAILY_AI_COUNT_KEY = intPreferencesKey("daily_ai_count")

    private val _connectionStatus = MutableStateFlow(BazaarConnectionStatus.DISCONNECTED)
    val connectionStatus: StateFlow<BazaarConnectionStatus> = _connectionStatus.asStateFlow()

    /** وضعیت خرید کاربر به‌صورت Flow زنده از DataStore */
    val isPremium: Flow<Boolean> = appContext.billingDataStore.data.map { prefs ->
        prefs[PREMIUM_KEY] ?: false
    }

    /** وضعیت دسترسی به امکانات هوشمند (نسخه پلاس / دوره تست ۲ روزه / سهمیه ۲ عدد در روز) */
    fun accessStatusFlow(todayDayId: Long = DayUtil.today()): Flow<AiAccessStatus> =
        appContext.billingDataStore.data.map { prefs ->
            computeAccessStatus(
                isPremium = prefs[PREMIUM_KEY] ?: false,
                trialStartMs = prefs[TRIAL_START_MS_KEY] ?: 0L,
                savedDay = prefs[DAILY_AI_DAY_KEY] ?: 0L,
                savedCount = prefs[DAILY_AI_COUNT_KEY] ?: 0,
                todayDayId = todayDayId
            )
        }

    suspend fun currentAccessStatus(todayDayId: Long = DayUtil.today()): AiAccessStatus {
        ensureTrialStarted()
        return accessStatusFlow(todayDayId).first()
    }

    /** ثبت زمان شروع دوره آزمایشی ۲ روزه در اولین اجرای کاربر */
    suspend fun ensureTrialStarted() {
        appContext.billingDataStore.edit { prefs ->
            if ((prefs[TRIAL_START_MS_KEY] ?: 0L) == 0L) {
                prefs[TRIAL_START_MS_KEY] = System.currentTimeMillis()
            }
        }
    }

    /** مصرف یک سهمیه رایگان روزانه (پس از اتمام دوره ۲ روزه و برای کاربران غیرپلاس) */
    suspend fun consumeAiCreditIfNeeded(todayDayId: Long = DayUtil.today()) {
        appContext.billingDataStore.edit { prefs ->
            if (prefs[PREMIUM_KEY] == true) return@edit
            val trialStart = prefs[TRIAL_START_MS_KEY] ?: System.currentTimeMillis().also {
                prefs[TRIAL_START_MS_KEY] = it
            }
            if (computeTrialDaysLeft(trialStart) > 0) return@edit

            val prevDay = prefs[DAILY_AI_DAY_KEY] ?: 0L
            val prevCount = if (prevDay == todayDayId) (prefs[DAILY_AI_COUNT_KEY] ?: 0) else 0
            prefs[DAILY_AI_DAY_KEY] = todayDayId
            prefs[DAILY_AI_COUNT_KEY] = (prevCount + 1).coerceAtMost(DAILY_FREE_AI_LIMIT)
        }
    }

    private fun computeTrialDaysLeft(trialStartMs: Long): Int {
        if (trialStartMs <= 0L) return TRIAL_DAYS
        val elapsed = (System.currentTimeMillis() - trialStartMs).coerceAtLeast(0L)
        val total = TRIAL_DAYS * DAY_MS
        val rem = (total - elapsed).coerceAtLeast(0L)
        return if (rem == 0L) 0 else ceil(rem.toDouble() / DAY_MS.toDouble()).toInt().coerceIn(1, TRIAL_DAYS)
    }

    private fun computeAccessStatus(
        isPremium: Boolean,
        trialStartMs: Long,
        savedDay: Long,
        savedCount: Int,
        todayDayId: Long
    ): AiAccessStatus {
        val trialDaysLeft = computeTrialDaysLeft(trialStartMs)
        val usedToday = if (savedDay == todayDayId) savedCount.coerceAtLeast(0) else 0
        val dailyRem = (DAILY_FREE_AI_LIMIT - usedToday).coerceAtLeast(0)
        val tier = when {
            isPremium -> AccessTier.PREMIUM
            trialDaysLeft > 0 -> AccessTier.FREE_TRIAL
            dailyRem > 0 -> AccessTier.DAILY_FREE
            else -> AccessTier.QUOTA_EXCEEDED
        }
        val offerEndMs = if (isPremium) 0L else if (trialStartMs > 0L) trialStartMs + NEW_USER_OFFER_MS else System.currentTimeMillis() + NEW_USER_OFFER_MS
        return AiAccessStatus(
            tier = tier,
            isPremium = isPremium,
            isInFreeTrial = !isPremium && trialDaysLeft > 0,
            trialDaysRemaining = if (isPremium) 0 else trialDaysLeft,
            dailyRemaining = dailyRem,
            dailyLimit = DAILY_FREE_AI_LIMIT,
            newUserOfferEndMs = offerEndMs
        )
    }

    fun isBazaarInstalled(): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.packageManager.getPackageInfo(
                BAZAAR_PACKAGE,
                PackageManager.PackageInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            appContext.packageManager.getPackageInfo(BAZAAR_PACKAGE, 0)
        }
        true
    } catch (_: Exception) {
        false
    }

    fun connect(
        onConnected: () -> Unit = {},
        onFailed: (Throwable) -> Unit = {}
    ) {
        if (isPoolakeyConnected) {
            _connectionStatus.value = BazaarConnectionStatus.CONNECTED
            onConnected()
            return
        }
        if (!isBazaarInstalled()) {
            isPoolakeyConnected = false
            _connectionStatus.value = BazaarConnectionStatus.UNAVAILABLE
            onFailed(IllegalStateException("اپلیکیشن کافه‌بازار روی این دستگاه نصب نیست"))
            return
        }

        _connectionStatus.value = BazaarConnectionStatus.CONNECTING
        runCatching {
            connection = payment.connect {
                connectionSucceed {
                    isPoolakeyConnected = true
                    _connectionStatus.value = BazaarConnectionStatus.CONNECTED
                    onConnected()
                }
                connectionFailed { throwable ->
                    isPoolakeyConnected = false
                    _connectionStatus.value = BazaarConnectionStatus.UNAVAILABLE
                    onFailed(throwable)
                }
                disconnected {
                    isPoolakeyConnected = false
                    _connectionStatus.value = BazaarConnectionStatus.DISCONNECTED
                }
            }
        }.onFailure { err ->
            isPoolakeyConnected = false
            _connectionStatus.value = BazaarConnectionStatus.UNAVAILABLE
            onFailed(err)
        }
    }

    fun purchase(
        activity: ComponentActivity,
        productId: String = PRODUCT_ID,
        onSuccess: (PurchaseInfo) -> Unit = {},
        onCanceled: () -> Unit = {},
        onFailed: (Throwable) -> Unit = {}
    ) {
        if (!isBazaarInstalled()) {
            onFailed(IllegalStateException("برای خرید نسخه ویژه ابتدا کافه‌بازار را نصب کنید"))
            return
        }

        val startPurchase = {
            val request = PurchaseRequest(
                productId = productId,
                payload = "taghzie_${productId}_${System.currentTimeMillis()}"
            )
            runCatching {
                payment.purchaseProduct(
                    registry = activity.activityResultRegistry,
                    request = request
                ) {
                    purchaseFlowBegan { }
                    failedToBeginFlow { onFailed(it) }
                    purchaseSucceed { purchaseInfo ->
                        savePremiumStatus(
                            isPremium = true,
                            purchaseToken = purchaseInfo.purchaseToken,
                            orderId = purchaseInfo.orderId
                        )
                        onSuccess(purchaseInfo)
                    }
                    purchaseCanceled { onCanceled() }
                    purchaseFailed { throwable -> onFailed(throwable) }
                }
            }.onFailure { onFailed(it) }
            Unit
        }

        if (isPoolakeyConnected) {
            startPurchase()
        } else {
            connect(
                onConnected = { startPurchase() },
                onFailed = { onFailed(it) }
            )
        }
    }

    /** بررسی خریدهای قبلی کاربر (مثلاً پس از نصب مجدد یا تعویض گوشی) */
    fun queryPurchasedProducts(onResult: (Boolean) -> Unit) {
        val runQuery = {
            runCatching {
                payment.getPurchasedProducts {
                    querySucceed { purchasedList ->
                        val validProductIds = setOf(PRODUCT_ID, PRODUCT_1M_ID, PRODUCT_3M_ID, PRODUCT_1Y_ID)
                        val match = purchasedList.firstOrNull { it.productId in validProductIds }
                        if (match != null) {
                            savePremiumStatus(
                                isPremium = true,
                                purchaseToken = match.purchaseToken,
                                orderId = match.orderId
                            )
                        }
                        onResult(match != null)
                    }
                    queryFailed {
                        onResult(false)
                    }
                }
            }.onFailure {
                onResult(false)
            }
            Unit
        }

        if (isPoolakeyConnected) {
            runQuery()
        } else {
            connect(
                onConnected = { runQuery() },
                onFailed = { onResult(false) }
            )
        }
    }

    private fun savePremiumStatus(
        isPremium: Boolean,
        purchaseToken: String = "",
        orderId: String = ""
    ) {
        scope.launch {
            appContext.billingDataStore.edit { prefs ->
                prefs[PREMIUM_KEY] = isPremium
                if (purchaseToken.isNotBlank()) prefs[PURCHASE_TOKEN_KEY] = purchaseToken
                if (orderId.isNotBlank()) prefs[PURCHASE_TIME_KEY] = orderId
            }
            runCatching { ir.taghziehoshmand.app.service.HomeWidgetProvider.updateAll(appContext) }
        }
    }

    fun disconnect() {
        isPoolakeyConnected = false
        runCatching { connection?.disconnect() }
        connection = null
        _connectionStatus.value = BazaarConnectionStatus.DISCONNECTED
    }

    private fun isValidRsaPublicKey(key: String): Boolean {
        val cleaned = key.trim()
        if (cleaned.isBlank()) return false
        return runCatching {
            val decoded = Base64.decode(cleaned, Base64.DEFAULT)
            KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(decoded))
            true
        }.getOrDefault(false)
    }
}

tailrec fun Context.findComponentActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findComponentActivity()
    else -> null
}
