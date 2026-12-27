package ir.taghziehoshmand.app.billing

import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.datastore.preferences.core.Preferences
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
    val discountPercent: Int = BillingManager.NEW_USER_DISCOUNT_PERCENT,
    // نسخهٔ ۱.۱۳.۷ — مدت اعتبار طرح و نوع محصول ثبت‌شده در پیشخوان کافه‌بازار
    val durationDays: Int = 30,
    val isSubscription: Boolean = true
)

/**
 * مدیریت پرداخت درون‌برنامه‌ای کافه‌بازار با کتابخانه رسمی Poolakey 2.3.0
 * و ذخیرهٔ وضعیت خرید در DataStore روی دستگاه کاربر (بدون نیاز به سرور).
 * نسخهٔ ۱.۱۳.۷: خرید اشتراکی با subscribeProduct (§۶)، همگام‌سازی هم خریدها (§۸) و
 * هم اشتراک‌های فعال (§۹) و اعمال مهلت طرح‌های ۳۰/۱۸۰/۳۶۵ روزه.
 */
class BillingManager(private val context: Context) {

    companion object {
        // ================== کلید پرداخت درون‌برنامه‌ای کافه‌بازار ==================
        // کلید RSA عمومی از پیشخوان کافه‌بازار (صفحهٔ برنامه -> تب «پرداخت درون‌برنامه‌ای»).
        // نسخهٔ ۱.۱۳.۷ تنظیم شد — با آن SecurityCheck.Enable فعال است و صحت امضای خریدها
        // روی دستگاه بررسی می‌شود (§۲ مستندات پولکی و سؤال متداول ۳). اگر کلید در پیشخوان
        // عوض شد، همین مقدار باید به‌روز شود.
        const val RSA_PUBLIC_KEY = "MIHNMA0GCSqGSIb3DQEBAQUAA4G7ADCBtwKBrwDK3uBwbEgy4JSlG92gecgAOyzs17t2p5S129x15SfFOyUarTtHVzkoZ4yh0T/nm9wchCB2SS67Wlbhhc6L3+uwRQ75BVPq1AQ5ZkJiNLN5QEGNV5z3K2egHRsPXfRXg/aP760wRfac2bKk7Qeat7p8DxLzJiywsf3irtpoMLZko67tjOUn5RxGo0XTgRWUEHJ3m/joImCZ2dr0SVH6LpNkDjcWDXA7E6b8RKrfD10CAwEAAQ=="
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
                discountedPriceToman = 250_000,
                durationDays = 30
            ),
            SubscriptionPlan(
                id = "halfyear",
                productId = PRODUCT_3M_ID,
                title = "اشتراک ۶ ماهه",
                durationLabel = "۱۸۰ روز دسترسی کامل",
                badge = "محبوب‌ترین • ۵۰٪ تخفیف",
                originalPriceToman = 800_000,
                discountedPriceToman = 400_000,
                durationDays = 180
            ),
            SubscriptionPlan(
                id = "yearly",
                productId = PRODUCT_1Y_ID,
                title = "اشتراک ۱ ساله",
                durationLabel = "۳۶۵ روز دسترسی کامل",
                badge = "به‌صرفه‌ترین • ۶۳٪ تخفیف",
                originalPriceToman = 1_500_000,
                discountedPriceToman = 550_000,
                durationDays = 365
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
    // نسخهٔ ۱.۱۳.۷ — منبع پرمیوم و مهلت طرح (۳۰/۱۸۰/۳۶۵ روز؛ ۰ = دائمی)
    private val PREMIUM_SOURCE_KEY = stringPreferencesKey("premium_source_product_id")
    private val PREMIUM_EXPIRY_KEY = longPreferencesKey("premium_expiry_ms")
    private val TRIAL_START_MS_KEY = longPreferencesKey("trial_start_ms")
    private val DAILY_AI_DAY_KEY = longPreferencesKey("daily_ai_day")
    private val DAILY_AI_COUNT_KEY = intPreferencesKey("daily_ai_count")

    private val _connectionStatus = MutableStateFlow(BazaarConnectionStatus.DISCONNECTED)
    val connectionStatus: StateFlow<BazaarConnectionStatus> = _connectionStatus.asStateFlow()

    /** وضعیت خرید کاربر به‌صورت Flow زنده از DataStore (با احتساب مهلت طرح) */
    val isPremium: Flow<Boolean> = appContext.billingDataStore.data.map { prefs ->
        effectivePremium(prefs)
    }

    /** وضعیت دسترسی به امکانات هوشمند (نسخه پلاس / دوره تست ۲ روزه / سهمیه ۲ عدد در روز) */
    fun accessStatusFlow(todayDayId: Long = DayUtil.today()): Flow<AiAccessStatus> =
        appContext.billingDataStore.data.map { prefs ->
            computeAccessStatus(
                isPremium = effectivePremium(prefs),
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

    /**
     * نسخهٔ ۱.۱۳.۷ — هم‌راستا با مستندات پولکی:
     * §۶) محصولات اشتراکی با subscribeProduct شروع می‌شوند و محصولات عادی با purchaseProduct؛
     * چون نوع محصول ثبت‌شده در پیشخوان کافه‌بازار از بیرون معلوم نیست، در صورت خطا یک‌بار
     * با مسیر دیگر تلاش می‌شود تا خرید در هر دو حالت پیشخوان کار کند.
     */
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

        val plan = SUBSCRIPTION_PLANS.firstOrNull { it.productId == productId }
        val preferSubscription = plan?.isSubscription ?: false
        val durationDays = plan?.durationDays ?: 0
        var triedOtherFlow = false

        fun start(useSubscription: Boolean) {
            val request = PurchaseRequest(
                productId = productId,
                payload = "taghzie_${productId}_${System.currentTimeMillis()}"
            )
            val handleSuccess: (PurchaseInfo) -> Unit = { purchaseInfo ->
                savePremiumStatus(
                    isPremium = true,
                    purchaseToken = purchaseInfo.purchaseToken,
                    orderId = purchaseInfo.orderId,
                    sourceProductId = productId,
                    expiryAtMs = if (durationDays > 0) {
                        purchaseInfo.purchaseTime + durationDays * DAY_MS
                    } else {
                        0L
                    }
                )
                onSuccess(purchaseInfo)
            }
            val tryFallbackOrFail: (Throwable) -> Unit = { err ->
                if (!triedOtherFlow) {
                    triedOtherFlow = true
                    start(!useSubscription)
                } else {
                    onFailed(err)
                }
            }
            runCatching {
                if (useSubscription) {
                    payment.subscribeProduct(
                        registry = activity.activityResultRegistry,
                        request = request
                    ) {
                        purchaseFlowBegan { }
                        failedToBeginFlow { tryFallbackOrFail(it) }
                        purchaseSucceed { handleSuccess(it) }
                        purchaseCanceled { onCanceled() }
                        purchaseFailed { tryFallbackOrFail(it) }
                    }
                } else {
                    payment.purchaseProduct(
                        registry = activity.activityResultRegistry,
                        request = request
                    ) {
                        purchaseFlowBegan { }
                        failedToBeginFlow { tryFallbackOrFail(it) }
                        purchaseSucceed { handleSuccess(it) }
                        purchaseCanceled { onCanceled() }
                        purchaseFailed { tryFallbackOrFail(it) }
                    }
                }
            }.onFailure { onFailed(it) }
        }

        if (isPoolakeyConnected) {
            start(preferSubscription)
        } else {
            connect(
                onConnected = { start(preferSubscription) },
                onFailed = { onFailed(it) }
            )
        }
    }

    /**
     * نسخهٔ ۱.۱۳.۷ — بررسی خریدها و اشتراک‌های قبلی کاربر (نصب مجدد / تعویض گوشی / تمدید):
     * §۸) getPurchasedProducts برای محصولات عادی و §۹) getSubscribedProducts برای اشتراک‌های
     * فعال؛ فقط وقتی هیچ‌کدام چیزی پیدا نکنند و مهلت هم گذشته باشد پرمیوم حذف می‌شود.
     */
    fun queryPurchasedProducts(onResult: (Boolean) -> Unit) {
        val runQuery = {
            runCatching {
                val validProductIds = setOf(PRODUCT_ID, PRODUCT_1M_ID, PRODUCT_3M_ID, PRODUCT_1Y_ID)
                var inAppMatch: PurchaseInfo? = null

                fun finish(subsMatch: PurchaseInfo?, subsQuerySucceeded: Boolean) {
                    val match = inAppMatch ?: subsMatch
                    if (match != null) {
                        val plan = SUBSCRIPTION_PLANS.firstOrNull { it.productId == match.productId }
                        savePremiumStatus(
                            isPremium = true,
                            purchaseToken = match.purchaseToken,
                            orderId = match.orderId,
                            sourceProductId = match.productId,
                            expiryAtMs = if (subsMatch != null && plan != null) {
                                // اشتراک فعال در بازار: تا یک دورهٔ کامل از همین امروز تمدید می‌شود
                                System.currentTimeMillis() + plan.durationDays * DAY_MS
                            } else if (plan != null) {
                                // محصول عادی ثبت‌شده در پیشخوان: مهلت دقیق از زمان خرید
                                match.purchaseTime + plan.durationDays * DAY_MS
                            } else {
                                0L
                            }
                        )
                    } else if (subsQuerySucceeded) {
                        downgradeExpiredSubscriptionIfAny()
                    }
                    onResult(match != null)
                }

                fun querySubscriptions() {
                    runCatching {
                        payment.getSubscribedProducts {
                            querySucceed { subscribedList ->
                                finish(subscribedList.firstOrNull { it.productId in validProductIds }, true)
                            }
                            queryFailed { finish(null, false) }
                        }
                    }.onFailure { finish(null, false) }
                }

                runCatching {
                    payment.getPurchasedProducts {
                        querySucceed { purchasedList ->
                            inAppMatch = purchasedList.firstOrNull { it.productId in validProductIds }
                            querySubscriptions()
                        }
                        queryFailed { querySubscriptions() }
                    }
                }.onFailure { querySubscriptions() }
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
        orderId: String = "",
        sourceProductId: String = "",
        expiryAtMs: Long = 0L
    ) {
        scope.launch {
            appContext.billingDataStore.edit { prefs ->
                prefs[PREMIUM_KEY] = isPremium
                if (purchaseToken.isNotBlank()) prefs[PURCHASE_TOKEN_KEY] = purchaseToken
                if (orderId.isNotBlank()) prefs[PURCHASE_TIME_KEY] = orderId
                if (sourceProductId.isNotBlank()) prefs[PREMIUM_SOURCE_KEY] = sourceProductId
                // نسخهٔ ۱.۱۳.۷ — مهلت طرح (۰ = دائمی؛ کاربران قدیمی هم بدون مهلت می‌مانند)
                prefs[PREMIUM_EXPIRY_KEY] = expiryAtMs
            }
            runCatching { ir.taghziehoshmand.app.service.HomeWidgetProvider.updateAll(appContext) }
        }
    }

    /** نسخهٔ ۱.۱۳.۷ — پرمیوم مؤثر: پرچم ذخیره‌شده باید مهلت طرحِ آن هم معتبر باشد */
    private fun effectivePremium(prefs: Preferences): Boolean {
        if (prefs[PREMIUM_KEY] != true) return false
        val expiry = prefs[PREMIUM_EXPIRY_KEY] ?: 0L
        return expiry == 0L || System.currentTimeMillis() < expiry
    }

    /**
     * اگر پرمیوم از یک طرح اشتراکی آمده باشد و همگام‌سازی هیچ اشتراک فعالی در بازار پیدا نکند
     * و مهلت ذخیره‌شده هم گذشته باشد، یعنی اشتراک لغو/تمدیدنشده است — پرمیوم حذف می‌شود.
     */
    private fun downgradeExpiredSubscriptionIfAny() {
        scope.launch {
            appContext.billingDataStore.edit { prefs ->
                val source = prefs[PREMIUM_SOURCE_KEY] ?: ""
                val isPlanSource = SUBSCRIPTION_PLANS.any { it.productId == source }
                if (prefs[PREMIUM_KEY] == true && isPlanSource) {
                    val expiry = prefs[PREMIUM_EXPIRY_KEY] ?: 0L
                    if (expiry in 1..System.currentTimeMillis()) {
                        prefs[PREMIUM_KEY] = false
                    }
                }
            }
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
