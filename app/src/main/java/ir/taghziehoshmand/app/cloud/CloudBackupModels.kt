package ir.taghziehoshmand.app.cloud

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

private fun safeDouble(value: Double, min: Double, max: Double): Double =
    (if (value.isFinite()) value else min).coerceIn(min, max)

@Keep
@IgnoreExtraProperties
data class CloudBackupMeta(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val appVersion: String = "1.10.5",
    val deviceTimeMs: Long = 0L,
    val mealsCount: Long = 0L,
    val watersCount: Long = 0L,
    val exercisesCount: Long = 0L,
    val weightsCount: Long = 0L,
    val stepsCount: Long = 0L,
    val customFoodsCount: Long = 0L,
    val planItemsCount: Long = 0L,
    val remindersCount: Long = 0L,
    val hasProfile: Boolean = false,
    val profileName: String = "",
    val profileGender: String = "MALE",
    val profileAge: Long = 0L,
    val profileHeightCm: Double = 0.0,
    val profileWeightKg: Double = 0.0,
    val profileGoalWeightKg: Double = 0.0,
    val profileActivity: String = "SEDENTARY",
    val profileGoal: String = "KEEP",
    val profileTargetKcal: Double = 0.0,
    val profileProteinG: Double = 0.0,
    val profileCarbG: Double = 0.0,
    val profileFatG: Double = 0.0,
    val profileWaterGoalMl: Long = 2500L,
    val profileStepGoal: Long = 10000L,
    val profileCreatedAt: Long = 0L,
    val darkMode: String = "SYSTEM",
    val ramadanMode: Boolean = false,
    val suhoorMinute: Long = 270L,
    val iftarMinute: Long = 1095L,
    val dynamicColor: Boolean = false,
    val biometricUnlock: Boolean = false,
    val periodicReminder: Boolean = false,
    val smartMealReminder: Boolean = false,
    val aiConsent: String = "",
    val aiMemory: String = "",
    val autoCloudBackup: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    private fun mutableFields(): Map<String, Any> = mapOf(
        "email" to email.take(200),
        "displayName" to displayName.take(120),
        "appVersion" to appVersion.ifBlank { "1.10.5" }.take(32),
        "deviceTimeMs" to deviceTimeMs.coerceAtLeast(0L),
        "mealsCount" to mealsCount.coerceIn(0L, 100000L),
        "watersCount" to watersCount.coerceIn(0L, 100000L),
        "exercisesCount" to exercisesCount.coerceIn(0L, 100000L),
        "weightsCount" to weightsCount.coerceIn(0L, 100000L),
        "stepsCount" to stepsCount.coerceIn(0L, 100000L),
        "customFoodsCount" to customFoodsCount.coerceIn(0L, 10000L),
        "planItemsCount" to planItemsCount.coerceIn(0L, 50000L),
        "remindersCount" to remindersCount.coerceIn(0L, 1000L),
        "hasProfile" to hasProfile,
        "profileName" to profileName.take(100),
        "profileGender" to if (profileGender == "FEMALE") "FEMALE" else "MALE",
        "profileAge" to profileAge.coerceIn(0L, 150L),
        "profileHeightCm" to safeDouble(profileHeightCm, 0.0, 300.0),
        "profileWeightKg" to safeDouble(profileWeightKg, 0.0, 500.0),
        "profileGoalWeightKg" to safeDouble(profileGoalWeightKg, 0.0, 500.0),
        "profileActivity" to profileActivity.take(40),
        "profileGoal" to profileGoal.take(40),
        "profileTargetKcal" to safeDouble(profileTargetKcal, 0.0, 20000.0),
        "profileProteinG" to safeDouble(profileProteinG, 0.0, 2000.0),
        "profileCarbG" to safeDouble(profileCarbG, 0.0, 2000.0),
        "profileFatG" to safeDouble(profileFatG, 0.0, 2000.0),
        "profileWaterGoalMl" to profileWaterGoalMl.coerceIn(0L, 20000L),
        "profileStepGoal" to profileStepGoal.coerceIn(0L, 200000L),
        "profileCreatedAt" to profileCreatedAt.coerceAtLeast(0L),
        "darkMode" to if (darkMode in listOf("SYSTEM", "LIGHT", "DARK")) darkMode else "SYSTEM",
        "ramadanMode" to ramadanMode,
        "suhoorMinute" to suhoorMinute.coerceIn(0L, 1439L),
        "iftarMinute" to iftarMinute.coerceIn(0L, 1439L),
        "dynamicColor" to dynamicColor,
        "biometricUnlock" to biometricUnlock,
        "periodicReminder" to periodicReminder,
        "smartMealReminder" to smartMealReminder,
        "aiConsent" to aiConsent.take(32),
        "aiMemory" to aiMemory.take(4000),
        "autoCloudBackup" to autoCloudBackup,
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toCreateMap(): Map<String, Any> = mutableFields() + mapOf(
        "userId" to userId,
        "createdAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mutableFields()
}

@Keep
@IgnoreExtraProperties
data class BackupEntryDoc(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val kind: String = "meal",
    val dayId: Long = 0L,
    val intA: Long = 0L,
    val intB: Long = 0L,
    val intC: Long = 0L,
    val intD: Long = 0L,
    val numA: Double = 0.0,
    val numB: Double = 0.0,
    val numC: Double = 0.0,
    val numD: Double = 0.0,
    val numE: Double = 0.0,
    val flag: Boolean = false,
    val textA: String = "",
    val textB: String = "",
    val textC: String = "",
    val textD: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    private fun mutableFields(): Map<String, Any> = mapOf(
        "kind" to kind,
        "dayId" to dayId.coerceAtLeast(0L),
        "intA" to intA.coerceIn(-1000000L, 10000000L),
        "intB" to intB.coerceIn(-1000000L, 10000000L),
        "intC" to intC.coerceIn(-1000000L, 10000000L),
        "intD" to intD.coerceIn(-1000000L, 10000000L),
        "numA" to safeDouble(numA, 0.0, 1000000.0),
        "numB" to safeDouble(numB, 0.0, 1000000.0),
        "numC" to safeDouble(numC, 0.0, 1000000.0),
        "numD" to safeDouble(numD, 0.0, 1000000.0),
        "numE" to safeDouble(numE, 0.0, 1000000.0),
        "flag" to flag,
        "textA" to textA.take(250),
        "textB" to textB.take(120),
        "textC" to textC.take(120),
        "textD" to textD.take(120),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toCreateMap(): Map<String, Any> = mutableFields() + mapOf(
        "userId" to userId,
        "createdAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mutableFields()
}
