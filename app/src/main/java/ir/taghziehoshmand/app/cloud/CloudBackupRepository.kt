package ir.taghziehoshmand.app.cloud

import android.content.Context
import androidx.room.withTransaction
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import ir.taghziehoshmand.app.BuildConfig
import ir.taghziehoshmand.app.R
import ir.taghziehoshmand.app.core.ActivityLevel
import ir.taghziehoshmand.app.core.Gender
import ir.taghziehoshmand.app.core.Goal
import ir.taghziehoshmand.app.data.db.AppDatabase
import ir.taghziehoshmand.app.data.model.ExerciseLog
import ir.taghziehoshmand.app.data.model.Food
import ir.taghziehoshmand.app.data.model.MealEntry
import ir.taghziehoshmand.app.data.model.PlanItem
import ir.taghziehoshmand.app.data.model.Reminder
import ir.taghziehoshmand.app.data.model.StepLog
import ir.taghziehoshmand.app.data.model.WaterLog
import ir.taghziehoshmand.app.data.model.WeightLog
import ir.taghziehoshmand.app.data.prefs.UserPrefs
import ir.taghziehoshmand.app.data.prefs.UserProfile
import ir.taghziehoshmand.app.service.HomeWidgetProvider
import ir.taghziehoshmand.app.service.PeriodicReminder
import ir.taghziehoshmand.app.service.ReminderScheduler
import ir.taghziehoshmand.app.service.SmartMealReminder
import ir.taghziehoshmand.app.ui.theme.ThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.io.File

class CloudBackupRepository(
    private val db: FirebaseFirestore,
    private val appDb: AppDatabase,
    private val prefs: UserPrefs,
    private val context: Context,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context, appDb: AppDatabase, prefs: UserPrefs) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        appDb = appDb,
        prefs = prefs,
        context = context.applicationContext
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("کاربر باید با حساب گوگل وارد شده باشد.")
    }

    fun observeBackupMeta(userId: String): Flow<CloudBackupMeta?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "کاربر احراز هویت شده تغییر کرده است." }
        val docRef = db.collection("users").document(uid)
            .collection("backups").document(LATEST_DOC_ID)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        CloudBackupMeta::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    suspend fun hasRemoteBackup(userId: String): Result<CloudBackupMeta?> {
        val path = "users/$userId/backups/$LATEST_DOC_ID"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "عدم تطابق شناسه کاربر." }
            val snap = db.collection("users").document(uid)
                .collection("backups").document(LATEST_DOC_ID)
                .get()
                .await()
            val meta = if (snap.exists()) {
                snap.toObject(
                    CloudBackupMeta::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            } else null
            Result.success(meta)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun backupNow(userId: String): Result<CloudBackupMeta> {
        val metaPath = "users/$userId/backups/$LATEST_DOC_ID"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "کاربر تغییر کرده است." }
            val user = auth.currentUser

            val profile = prefs.profileFlow.first()
            val settings = prefs.settingsFlow.first()

            val meals = appDb.mealDao().between(0, Long.MAX_VALUE)
            val waters = appDb.waterDao().between(0, Long.MAX_VALUE)
            val exercises = appDb.exerciseDao().between(0, Long.MAX_VALUE)
            val weights = appDb.weightDao().between(0, Long.MAX_VALUE)
            val steps = appDb.stepDao().between(0, Long.MAX_VALUE)
            val customFoods = appDb.foodDao().customs().first()
            val plans = appDb.planDao().range(0, Long.MAX_VALUE).first()
            val reminders = appDb.reminderDao().all().first()

            val desiredEntries = buildList {
                meals.forEachIndexed { idx, it ->
                    add(
                        "meal_$idx" to BackupEntryDoc(
                            userId = uid, kind = "meal", dayId = it.dayId,
                            intA = it.mealType.toLong(), intB = it.source.toLong(),
                            numA = it.grams, numB = it.kcal, numC = it.protein,
                            numD = it.carb, numE = it.fat, textA = it.name
                        )
                    )
                }
                waters.forEachIndexed { idx, it ->
                    add(
                        "water_$idx" to BackupEntryDoc(
                            userId = uid, kind = "water", dayId = it.dayId,
                            intA = it.ml.toLong()
                        )
                    )
                }
                exercises.forEachIndexed { idx, it ->
                    add(
                        "exercise_$idx" to BackupEntryDoc(
                            userId = uid, kind = "exercise", dayId = it.dayId,
                            intA = it.minutes.toLong(), numA = it.met, numB = it.kcal,
                            textA = it.name
                        )
                    )
                }
                weights.forEachIndexed { idx, it ->
                    add(
                        "weight_$idx" to BackupEntryDoc(
                            userId = uid, kind = "weight", dayId = it.dayId,
                            numA = it.weightKg, textA = it.note.orEmpty()
                        )
                    )
                }
                steps.forEachIndexed { idx, it ->
                    add(
                        "step_$idx" to BackupEntryDoc(
                            userId = uid, kind = "step", dayId = it.dayId,
                            intA = it.steps.toLong()
                        )
                    )
                }
                customFoods.forEachIndexed { idx, it ->
                    add(
                        "food_$idx" to BackupEntryDoc(
                            userId = uid, kind = "food", dayId = 0L,
                            intA = it.servingGrams.toLong(), intB = it.useCount.toLong(),
                            numA = it.kcal100, numB = it.protein100, numC = it.carb100, numD = it.fat100,
                            flag = it.favorite,
                            textA = it.name, textB = it.category,
                            textC = it.servingLabel, textD = it.barcode.orEmpty()
                        )
                    )
                }
                plans.forEachIndexed { idx, it ->
                    add(
                        "plan_$idx" to BackupEntryDoc(
                            userId = uid, kind = "plan", dayId = it.dayId,
                            intA = it.mealType.toLong(),
                            numA = it.grams, numB = it.kcal, numC = it.protein,
                            numD = it.carb, numE = it.fat,
                            flag = it.done, textA = it.name
                        )
                    )
                }
                reminders.forEachIndexed { idx, it ->
                    add(
                        "reminder_$idx" to BackupEntryDoc(
                            userId = uid, kind = "reminder", dayId = 0L,
                            intA = it.type.toLong(), intB = it.hour.toLong(),
                            intC = it.minute.toLong(), intD = it.daysMask.toLong(),
                            flag = it.enabled, textA = it.title
                        )
                    )
                }
            }

            val entriesCollection = db.collection("users").document(uid).collection("backup_entries")
            val existingSnapshot = entriesCollection.get().await()
            val existingIds = existingSnapshot.documents.mapTo(HashSet()) { it.id }
            val desiredIds = desiredEntries.mapTo(HashSet()) { it.first }
            val staleIds = existingIds.filter { it !in desiredIds }

            val operations = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()
            staleIds.forEach { staleId ->
                val ref = entriesCollection.document(staleId)
                operations.add { batch -> batch.delete(ref) }
            }
            desiredEntries.forEach { (docId, entry) ->
                val ref = entriesCollection.document(docId)
                if (docId in existingIds) {
                    operations.add { batch -> batch.update(ref, entry.toUpdateMap()) }
                } else {
                    operations.add { batch -> batch.set(ref, entry.toCreateMap()) }
                }
            }

            operations.chunked(BATCH_CHUNK_SIZE).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { op -> op(batch) }
                batch.commit().await()
            }

            val nowMs = System.currentTimeMillis()
            val meta = CloudBackupMeta(
                docId = LATEST_DOC_ID,
                userId = uid,
                email = user?.email.orEmpty(),
                displayName = user?.displayName.orEmpty(),
                appVersion = BuildConfig.VERSION_NAME,
                deviceTimeMs = nowMs,
                mealsCount = meals.size.toLong(),
                watersCount = waters.size.toLong(),
                exercisesCount = exercises.size.toLong(),
                weightsCount = weights.size.toLong(),
                stepsCount = steps.size.toLong(),
                customFoodsCount = customFoods.size.toLong(),
                planItemsCount = plans.size.toLong(),
                remindersCount = reminders.size.toLong(),
                hasProfile = profile != null && profile.isValid,
                profileName = profile?.name.orEmpty(),
                profileGender = (profile?.gender ?: Gender.MALE).name,
                profileAge = (profile?.age ?: 0).toLong(),
                profileHeightCm = profile?.heightCm ?: 0.0,
                profileWeightKg = profile?.weightKg ?: 0.0,
                profileGoalWeightKg = profile?.goalWeightKg ?: 0.0,
                profileActivity = (profile?.activity ?: ActivityLevel.SEDENTARY).name,
                profileGoal = (profile?.goal ?: Goal.KEEP).name,
                profileTargetKcal = profile?.targetKcal ?: 0.0,
                profileProteinG = profile?.proteinG ?: 0.0,
                profileCarbG = profile?.carbG ?: 0.0,
                profileFatG = profile?.fatG ?: 0.0,
                profileWaterGoalMl = (profile?.waterGoalMl ?: 2500).toLong(),
                profileStepGoal = (profile?.stepGoal ?: 10000).toLong(),
                profileCreatedAt = profile?.createdAt ?: 0L,
                darkMode = settings.darkMode.name,
                ramadanMode = settings.ramadanMode,
                suhoorMinute = settings.suhoorMinute.toLong(),
                iftarMinute = settings.iftarMinute.toLong(),
                dynamicColor = settings.dynamicColor,
                biometricUnlock = settings.biometricUnlock,
                periodicReminder = settings.periodicReminder,
                smartMealReminder = settings.smartMealReminder,
                aiConsent = settings.aiConsent,
                aiMemory = settings.aiMemory,
                autoCloudBackup = settings.autoCloudBackup
            )

            val metaRef = db.collection("users").document(uid)
                .collection("backups").document(LATEST_DOC_ID)
            val metaExists = metaRef.get().await().exists()
            if (metaExists) {
                metaRef.update(meta.toUpdateMap()).await()
            } else {
                metaRef.set(meta.toCreateMap()).await()
            }
            prefs.setLastCloudBackupMs(nowMs)
            Result.success(meta)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, metaPath)
            Result.failure(e)
        }
    }

    suspend fun backupIfAutoDue(minIntervalMs: Long = AUTO_BACKUP_INTERVAL_MS) {
        val uid = auth.currentUser?.uid ?: return
        val settings = runCatching { prefs.settingsFlow.first() }.getOrNull() ?: return
        if (!settings.autoCloudBackup) return
        val lastMs = runCatching { prefs.lastCloudBackupMsFlow.first() }.getOrDefault(0L)
        if (System.currentTimeMillis() - lastMs < minIntervalMs) return
        backupNow(uid)
    }

    suspend fun restoreFromCloud(userId: String): Result<Int> {
        val metaPath = "users/$userId/backups/$LATEST_DOC_ID"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "کاربر تغییر کرده است." }

            val metaSnap = db.collection("users").document(uid)
                .collection("backups").document(LATEST_DOC_ID)
                .get()
                .await()
            if (!metaSnap.exists()) {
                return Result.failure(IllegalStateException("نسخه پشتیبانی در حساب گوگل پیدا نشد."))
            }
            val meta = metaSnap.toObject(
                CloudBackupMeta::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("اطلاعات پشتیبان ابری نامعتبر است."))

            val entriesSnap = db.collection("users").document(uid)
                .collection("backup_entries")
                .get()
                .await()
            val entries = entriesSnap.toObjects(
                BackupEntryDoc::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )

            appDb.withTransaction {
                appDb.mealDao().clearAll()
                appDb.waterDao().clearAll()
                appDb.exerciseDao().clearAll()
                appDb.weightDao().clearAll()
                appDb.stepDao().clearAll()
                appDb.planDao().clearAll()
                appDb.foodDao().clearCustoms()
                appDb.reminderDao().clearAll()

                val planList = mutableListOf<PlanItem>()
                entries.forEach { e ->
                    when (e.kind) {
                        "meal" -> appDb.mealDao().insert(
                            MealEntry(
                                dayId = e.dayId,
                                mealType = e.intA.toInt(),
                                name = e.textA,
                                grams = e.numA,
                                kcal = e.numB,
                                protein = e.numC,
                                carb = e.numD,
                                fat = e.numE,
                                source = e.intB.toInt()
                            )
                        )
                        "water" -> appDb.waterDao().insert(
                            WaterLog(dayId = e.dayId, ml = e.intA.toInt())
                        )
                        "exercise" -> appDb.exerciseDao().insert(
                            ExerciseLog(
                                dayId = e.dayId,
                                name = e.textA,
                                minutes = e.intA.toInt(),
                                met = e.numA,
                                kcal = e.numB
                            )
                        )
                        "weight" -> appDb.weightDao().insert(
                            WeightLog(
                                dayId = e.dayId,
                                weightKg = e.numA,
                                note = e.textA.takeIf { it.isNotBlank() }
                            )
                        )
                        "step" -> appDb.stepDao().set(
                            StepLog(dayId = e.dayId, steps = e.intA.toInt())
                        )
                        "food" -> appDb.foodDao().insert(
                            Food(
                                name = e.textA,
                                category = e.textB,
                                kcal100 = e.numA,
                                protein100 = e.numB,
                                carb100 = e.numC,
                                fat100 = e.numD,
                                servingGrams = e.intA.toInt().coerceAtLeast(1),
                                servingLabel = e.textC,
                                isCustom = true,
                                barcode = e.textD.takeIf { it.isNotBlank() },
                                favorite = e.flag,
                                useCount = e.intB.toInt()
                            )
                        )
                        "plan" -> planList.add(
                            PlanItem(
                                dayId = e.dayId,
                                mealType = e.intA.toInt(),
                                name = e.textA,
                                grams = e.numA,
                                kcal = e.numB,
                                protein = e.numC,
                                carb = e.numD,
                                fat = e.numE,
                                done = e.flag
                            )
                        )
                        "reminder" -> appDb.reminderDao().insert(
                            Reminder(
                                type = e.intA.toInt(),
                                title = e.textA,
                                hour = e.intB.toInt(),
                                minute = e.intC.toInt(),
                                enabled = e.flag,
                                daysMask = e.intD.toInt()
                            )
                        )
                    }
                }
                if (planList.isNotEmpty()) {
                    appDb.planDao().insertAll(planList)
                }
            }

            runCatching {
                appDb.photoDao().all().first().forEach { pp ->
                    if (!File(pp.filePath).exists()) appDb.photoDao().delete(pp.id)
                }
            }

            if (meta.hasProfile) {
                val restoredProfile = UserProfile(
                    name = meta.profileName,
                    gender = Gender.entries.firstOrNull { it.name == meta.profileGender } ?: Gender.MALE,
                    age = meta.profileAge.toInt(),
                    heightCm = meta.profileHeightCm,
                    weightKg = meta.profileWeightKg,
                    goalWeightKg = meta.profileGoalWeightKg,
                    activity = ActivityLevel.entries.firstOrNull { it.name == meta.profileActivity } ?: ActivityLevel.SEDENTARY,
                    goal = Goal.entries.firstOrNull { it.name == meta.profileGoal } ?: Goal.KEEP,
                    targetKcal = meta.profileTargetKcal,
                    proteinG = meta.profileProteinG,
                    carbG = meta.profileCarbG,
                    fatG = meta.profileFatG,
                    waterGoalMl = meta.profileWaterGoalMl.toInt(),
                    stepGoal = meta.profileStepGoal.toInt(),
                    createdAt = meta.profileCreatedAt
                )
                prefs.saveProfile(restoredProfile)
            }

            val currentSettings = prefs.settingsFlow.first()
            val restoredSettings = currentSettings.copy(
                darkMode = ThemeMode.entries.firstOrNull { it.name == meta.darkMode } ?: ThemeMode.SYSTEM,
                ramadanMode = meta.ramadanMode,
                suhoorMinute = meta.suhoorMinute.toInt(),
                iftarMinute = meta.iftarMinute.toInt(),
                dynamicColor = meta.dynamicColor,
                biometricUnlock = meta.biometricUnlock,
                periodicReminder = meta.periodicReminder,
                smartMealReminder = meta.smartMealReminder,
                aiConsent = meta.aiConsent,
                aiMemory = meta.aiMemory,
                autoCloudBackup = meta.autoCloudBackup
            )
            prefs.saveSettings(restoredSettings)
            prefs.setOnboarded(true)
            prefs.setIntroSeen(true)

            ReminderScheduler(context, appDb.reminderDao()).rescheduleAll()
            if (restoredSettings.smartMealReminder) {
                PeriodicReminder.cancel(context)
                SmartMealReminder.schedule(context)
            } else {
                SmartMealReminder.cancel(context)
                PeriodicReminder.apply(context, restoredSettings.periodicReminder)
            }
            runCatching { HomeWidgetProvider.updateAll(context) }

            Result.success(entries.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, metaPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudBackup(userId: String): Result<Unit> {
        val metaPath = "users/$userId/backups/$LATEST_DOC_ID"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "کاربر تغییر کرده است." }

            val entriesCollection = db.collection("users").document(uid).collection("backup_entries")
            val existingSnapshot = entriesCollection.get().await()
            val operations = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()
            existingSnapshot.documents.forEach { doc ->
                val ref = doc.reference
                operations.add { batch -> batch.delete(ref) }
            }
            val metaRef = db.collection("users").document(uid)
                .collection("backups").document(LATEST_DOC_ID)
            operations.add { batch -> batch.delete(metaRef) }

            operations.chunked(BATCH_CHUNK_SIZE).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { op -> op(batch) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, metaPath)
            Result.failure(e)
        }
    }

    companion object {
        const val LATEST_DOC_ID = "latest"
        private const val BATCH_CHUNK_SIZE = 400
        private const val AUTO_BACKUP_INTERVAL_MS = 12 * 60 * 60 * 1000L
    }
}
