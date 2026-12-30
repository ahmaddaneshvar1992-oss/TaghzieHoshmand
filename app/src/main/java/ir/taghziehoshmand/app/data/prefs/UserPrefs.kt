package ir.taghziehoshmand.app.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import ir.taghziehoshmand.app.core.ActivityLevel
import ir.taghziehoshmand.app.core.Gender
import ir.taghziehoshmand.app.core.Goal
import ir.taghziehoshmand.app.core.HealthCalc
import ir.taghziehoshmand.app.core.HealthResults
import ir.taghziehoshmand.app.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore(name = "taghzie_prefs")

/** پروفایل بدنی کاربر */
@Serializable
data class UserProfile(
    val name: String = "",
    val gender: Gender = Gender.MALE,
    val age: Int = 0,
    val heightCm: Double = 0.0,
    val weightKg: Double = 0.0,
    val goalWeightKg: Double = 0.0,
    val activity: ActivityLevel = ActivityLevel.SEDENTARY,
    val goal: Goal = Goal.KEEP,
    val targetKcal: Double = 0.0,
    val proteinG: Double = 0.0,
    val carbG: Double = 0.0,
    val fatG: Double = 0.0,
    val waterGoalMl: Int = 2500,
    val stepGoal: Int = 10000,
    val createdAt: Long = 0,
    val avatarPath: String = "",
    val weeklyPaceKg: Double = 0.5,
    val phoneNumber: String = ""
) {
    val isValid: Boolean
        get() = heightCm > 0 && weightKg > 0 && age > 0

    fun results(): HealthResults =
        HealthCalc.calculate(weightKg, heightCm, age, gender, activity, goal)

    fun targetPlan(): ir.taghziehoshmand.app.core.IdealWeightPlan =
        HealthCalc.planForGoalWeight(
            currentWeightKg = weightKg,
            heightCm = heightCm,
            age = age,
            gender = gender,
            level = activity,
            goalWeightKg = if (goalWeightKg > 0) goalWeightKg else HealthCalc.idealWeight(heightCm, gender),
            requestedWeeklyPaceKg = weeklyPaceKg
        )

    fun targets(): HealthResults = if (targetKcal > 0)
        HealthResults(
            bmi = HealthCalc.bmi(weightKg, heightCm),
            bmiLabel = HealthCalc.bmiLabel(HealthCalc.bmi(weightKg, heightCm)),
            bmr = results().bmr,
            tdee = results().tdee,
            targetKcal = targetKcal,
            proteinG = proteinG, carbG = carbG, fatG = fatG,
            waterGoalMl = waterGoalMl,
            idealWeight = results().idealWeight
        ) else results()
}

@Serializable
data class Settings(
    val darkMode: ThemeMode = ThemeMode.LIGHT,
    val autoWaterReminder: Boolean = true,
    /** حالت رمضان — پنجره غذایی افطار تا سحر و توزیع آب (نسخه ۱.۵) */
    val ramadanMode: Boolean = false,
    /** ساعت سحر به‌صورت دقیقه از نیمه‌شب (پیش‌فرض ۰۴:۳۰) */
    val suhoorMinute: Int = 270,
    /** ساعت افطار به‌صورت دقیقه از نیمه‌شب (پیش‌فرض ۱۸:۱۵) */
    val iftarMinute: Int = 1095,
    /** رنگ پویا (Material You) در اندروید ۱۲+ — غیرپیش‌فرض؛ تم سازمانی سرمه‌ای/فیروزه‌ای حفظ می‌شود */
    val dynamicColor: Boolean = false,
    /** ورود با اثر انگشت به‌جای رمز — فقط وقتی رمز وجود دارد و دستگاه بیومتریک دارد (نسخه ۱.۵.۱) */
    val biometricUnlock: Boolean = false,
    /** یادآور دوره‌ای نوتیفیکیشن هر ۲ ساعت برای ثبت غذا و آب (نسخه ۱.۵.۱) */
    val periodicReminder: Boolean = false,
    /** یادآور هوشمند وعده — ساعت‌های واقعی غذاخوردن کاربر یاد گرفته می‌شود (نسخهٔ ۱.۷) */
    val smartMealReminder: Boolean = false,
    /** ارسال پیام‌های انگیزشی در نوتیفیکیشن‌های وعده غذایی */
    val motivationalMealNotifs: Boolean = true,
    /** نسخهٔ ۱.۱۳.۸: هوش مصنوعی کاملاً آفلاین است — این فیلد فقط برای سازگاری پشتیبان ابری قدیمی حفظ شده */
    val aiConsent: String = "",
    /** حافظه بلندمدت چت‌بات — نکات کلیدی که AI درباره کاربر یاد گرفته */
    val aiMemory: String = "",
    /** پشتیبان‌گیری خودکار ابری در حساب گوگل */
    val autoCloudBackup: Boolean = false
) {
    /** برچسب زمان سحر مثل ۰۴:۳۰ */
    fun suhoorLabel(): String = minuteLabel(suhoorMinute)

    /** برچسب زمان افطار مثل ۱۸:۱۵ */
    fun iftarLabel(): String = minuteLabel(iftarMinute)

    private fun minuteLabel(total: Int): String {
        val h = total / 60
        val m = total % 60
        return ir.taghziehoshmand.app.core.Fa.num(String.format(java.util.Locale.US, "%02d:%02d", h, m))
    }
}

class UserPrefs(private val context: Context) {

    private object K {
        val PROFILE = stringPreferencesKey("profile_json")
        val SETTINGS = stringPreferencesKey("settings_json")
        val ONBOARDED = booleanPreferencesKey("onboarded")
        val PIN = stringPreferencesKey("pin")
        val PIN_FAILS = intPreferencesKey("pin_fails")
        val PIN_LOCK_UNTIL = longPreferencesKey("pin_lock_until")
        val HC_SYNC = booleanPreferencesKey("hc_sync_enabled")
        val INTRO_SEEN = booleanPreferencesKey("intro_seen")
        val FEATURE_GUIDE_SEEN = booleanPreferencesKey("feature_guide_seen")
        val LAST_CLOUD_BACKUP_MS = longPreferencesKey("last_cloud_backup_ms")
        val PERMISSIONS_PROMPT_SEEN = booleanPreferencesKey("permissions_prompt_seen")
        val NEW_USER_OFFER_DISMISSED = booleanPreferencesKey("new_user_offer_dismissed")
        val PHONE_NUMBER = stringPreferencesKey("user_phone_number")
    }

    private val json = Json { ignoreUnknownKeys = true }

    val profileFlow: Flow<UserProfile?> = context.dataStore.data.map { p ->
        p[K.PROFILE]?.let { runCatching { json.decodeFromString<UserProfile>(it) }.getOrNull() }
    }

    val settingsFlow: Flow<Settings> = context.dataStore.data.map { p ->
        p[K.SETTINGS]?.let { runCatching { json.decodeFromString<Settings>(it) }.getOrNull() } ?: Settings()
    }

    val onboardedFlow: Flow<Boolean> = context.dataStore.data.map { p -> p[K.ONBOARDED] ?: false }

    val pinFlow: Flow<String?> = context.dataStore.data.map { p -> p[K.PIN] }
    /** تا کی ورود با رمز قفل است (epoch ms) — نسخهٔ ۱.۹ */
    val pinLockUntilFlow: Flow<Long> = context.dataStore.data.map { p -> p[K.PIN_LOCK_UNTIL] ?: 0L }

    val hcSyncFlow: Flow<Boolean> = context.dataStore.data.map { p -> p[K.HC_SYNC] ?: false }

    suspend fun saveProfile(profile: UserProfile) {
        context.dataStore.edit { it[K.PROFILE] = json.encodeToString(profile) }
    }

    suspend fun saveSettings(settings: Settings) {
        context.dataStore.edit { it[K.SETTINGS] = json.encodeToString(settings) }
    }

    val introSeenFlow: Flow<Boolean> = context.dataStore.data.map { p -> p[K.INTRO_SEEN] ?: false }
    val featureGuideSeenFlow: Flow<Boolean> = context.dataStore.data.map { p -> p[K.FEATURE_GUIDE_SEEN] ?: false }
    val lastCloudBackupMsFlow: Flow<Long> = context.dataStore.data.map { p -> p[K.LAST_CLOUD_BACKUP_MS] ?: 0L }
    val permissionsPromptSeenFlow: Flow<Boolean> = context.dataStore.data.map { p -> p[K.PERMISSIONS_PROMPT_SEEN] ?: false }
    val newUserOfferDismissedFlow: Flow<Boolean> = context.dataStore.data.map { p -> p[K.NEW_USER_OFFER_DISMISSED] ?: false }
    val phoneNumberFlow: Flow<String> = context.dataStore.data.map { p ->
        val direct = p[K.PHONE_NUMBER].orEmpty()
        if (direct.isNotBlank()) direct
        else p[K.PROFILE]?.let { runCatching { json.decodeFromString<UserProfile>(it).phoneNumber }.getOrNull() }.orEmpty()
    }

    suspend fun savePhoneNumber(rawPhone: String) {
        val normalized = ir.taghziehoshmand.app.core.PhoneUtil.normalizeIranianMobile(rawPhone)
        context.dataStore.edit { p ->
            p[K.PHONE_NUMBER] = normalized
            val existing = p[K.PROFILE]?.let { runCatching { json.decodeFromString<UserProfile>(it) }.getOrNull() }
            if (existing != null) {
                p[K.PROFILE] = json.encodeToString(existing.copy(phoneNumber = normalized))
            }
        }
    }

    suspend fun setOnboarded(v: Boolean) {
        context.dataStore.edit { it[K.ONBOARDED] = v }
    }

    suspend fun setIntroSeen(v: Boolean) {
        context.dataStore.edit { it[K.INTRO_SEEN] = v }
    }

    suspend fun setFeatureGuideSeen(v: Boolean) {
        context.dataStore.edit { it[K.FEATURE_GUIDE_SEEN] = v }
    }

    suspend fun setLastCloudBackupMs(ms: Long) {
        context.dataStore.edit { it[K.LAST_CLOUD_BACKUP_MS] = ms }
    }

    suspend fun setPermissionsPromptSeen(v: Boolean) {
        context.dataStore.edit { it[K.PERMISSIONS_PROMPT_SEEN] = v }
    }

    suspend fun setNewUserOfferDismissed(v: Boolean) {
        context.dataStore.edit { it[K.NEW_USER_OFFER_DISMISSED] = v }
    }

    /** نسخهٔ ۱.۹: رمز هرگز خام ذخیره نمی‌شود — PBKDF2-HmacSHA256 با salt تصادفی */
    suspend fun setPin(pin: String?) {
        context.dataStore.edit {
            if (pin.isNullOrBlank()) {
                it.remove(K.PIN)
                it.remove(K.PIN_FAILS)
                it.remove(K.PIN_LOCK_UNTIL)
            } else {
                it[K.PIN] = ir.taghziehoshmand.app.core.PinSecurity.hash(pin)
            }
        }
    }

    /** تأیید رمز — مقدارهای قدیمی (۴ رقم خام) درست تشخیص و پس از ورود موفق خاموشانه هش می‌شوند */
    suspend fun verifyPin(pin: String): Boolean {
        val stored = pinFlow.first()
        if (stored == null) return false
        if (!ir.taghziehoshmand.app.core.PinSecurity.verify(pin, stored)) return false
        if (ir.taghziehoshmand.app.core.PinSecurity.isLegacy(stored)) {
            context.dataStore.edit { it[K.PIN] = ir.taghziehoshmand.app.core.PinSecurity.hash(pin) }
        }
        context.dataStore.edit { it.remove(K.PIN_FAILS); it.remove(K.PIN_LOCK_UNTIL) }
        return true
    }

    /** ثبت تلاش ناموفق — پس از ۵ تلاش، ۵ دقیقه قفل زمانی؛ تا زمان قفل برمی‌گرداند (۰ = قفل نیست) */
    suspend fun recordPinFailure(): Long {
        var lockUntil = 0L
        context.dataStore.edit {
            val fails = (it[K.PIN_FAILS] ?: 0) + 1
            if (fails >= 5) {
                lockUntil = System.currentTimeMillis() + 5 * 60_000L
                it[K.PIN_LOCK_UNTIL] = lockUntil
                it[K.PIN_FAILS] = 0
            } else {
                it[K.PIN_FAILS] = fails
            }
        }
        return lockUntil
    }

    suspend fun setHcSync(v: Boolean) {
        context.dataStore.edit { it[K.HC_SYNC] = v }
    }

    /** ساخت پروفایل از داده‌های آنبوردینگ با محاسبه کامل اهداف بر اساس وزن هدف و سرعت */
    fun buildProfile(
        name: String, gender: Gender, age: Int, heightCm: Double, weightKg: Double,
        goalWeightKg: Double, activity: ActivityLevel, goal: Goal,
        weeklyPaceKg: Double = 0.5,
        phoneNumber: String = ""
    ): UserProfile {
        val ideal = HealthCalc.idealWeight(heightCm, gender)
        val resolvedGoalWeight = if (goalWeightKg > 0) goalWeightKg else ideal
        val plan = HealthCalc.planForGoalWeight(
            currentWeightKg = weightKg,
            heightCm = heightCm,
            age = age,
            gender = gender,
            level = activity,
            goalWeightKg = resolvedGoalWeight,
            requestedWeeklyPaceKg = weeklyPaceKg
        )
        return UserProfile(
            name = name.ifBlank { "کاربر" },
            gender = gender, age = age,
            heightCm = heightCm, weightKg = weightKg,
            goalWeightKg = resolvedGoalWeight,
            activity = activity, goal = plan.inferredGoal,
            targetKcal = plan.targetKcal,
            proteinG = plan.proteinG, carbG = plan.carbG, fatG = plan.fatG,
            waterGoalMl = plan.waterGoalMl,
            stepGoal = 10000,
            createdAt = System.currentTimeMillis(),
            weeklyPaceKg = weeklyPaceKg,
            phoneNumber = ir.taghziehoshmand.app.core.PhoneUtil.normalizeIranianMobile(phoneNumber)
                .takeIf { it.isNotBlank() }.orEmpty()
        )
    }
}
