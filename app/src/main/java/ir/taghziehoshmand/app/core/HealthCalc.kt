package ir.taghziehoshmand.app.core

import kotlinx.serialization.Serializable

@Serializable
enum class Gender { MALE, FEMALE }

@Serializable
enum class ActivityLevel(val label: String, val factor: Double) {
    SEDENTARY("کم‌تحرک (کار پشت میز)", 1.2),
    LIGHT("سبک (ورزش ۱ تا ۳ روز در هفته)", 1.375),
    MODERATE("متوسط (ورزش ۳ تا ۵ روز در هفته)", 1.55),
    ACTIVE("زیاد (ورزش ۶ تا ۷ روز در هفته)", 1.725),
    VERY_ACTIVE("خیلی زیاد (کار فیزیکی سنگین)", 1.9)
}

@Serializable
enum class Goal(val label: String) {
    LOSE("کاهش وزن"),
    KEEP("حفظ وزن"),
    GAIN("افزایش وزن")
}

/** نتایج محاسبات بدنی */
data class HealthResults(
    val bmi: Double,
    val bmiLabel: String,
    val bmr: Double,
    val tdee: Double,
    val targetKcal: Double,
    val proteinG: Double,
    val carbG: Double,
    val fatG: Double,
    val waterGoalMl: Int,
    val idealWeight: Double
)

/** نتایج کامل برنامه وزن ایده‌آل و کالری روزانه بر اساس وزن هدف و سرعت */
data class IdealWeightPlan(
    val idealWeightKg: Double,
    val healthyMinKg: Double,
    val healthyMaxKg: Double,
    val currentWeightKg: Double,
    val goalWeightKg: Double,
    val inferredGoal: Goal,
    val weightDiffKg: Double,
    val weeklyPaceKg: Double,
    val dailyDeltaKcal: Double,
    val bmr: Double,
    val tdee: Double,
    val targetKcal: Double,
    val hitSafetyFloor: Boolean,
    val isGoalUnderweight: Boolean,
    val effectiveWeeklyChangeKg: Double,
    val estimatedWeeks: Int,
    val estimatedDays: Int,
    val goalBmi: Double,
    val goalBmiLabel: String,
    val proteinG: Double,
    val carbG: Double,
    val fatG: Double,
    val waterGoalMl: Int
)

object HealthCalc {

    fun bmi(weightKg: Double, heightCm: Double): Double {
        if (heightCm <= 0 || weightKg <= 0) return 0.0
        val h = heightCm / 100.0
        return weightKg / (h * h)
    }

    fun bmiLabel(bmi: Double): String = when {
        bmi <= 0 -> "نامشخص"
        bmi < 18.5 -> "کم‌وزن"
        bmi < 25 -> "وزن نرمال"
        bmi < 30 -> "اضافه‌وزن"
        else -> "چاقی"
    }

    fun bmiColor(bmi: Double): Int = when {
        bmi < 18.5 -> 2   // فیروزه‌ای
        bmi < 25 -> 1     // سبز
        bmi < 30 -> 3     // کهربایی
        else -> 4         // قرمز
    }

    /** مترم Mifflin–St Jeor */
    fun bmr(weightKg: Double, heightCm: Double, age: Int, gender: Gender): Double {
        if (weightKg <= 0 || heightCm <= 0 || age <= 0) return 0.0
        val base = 10.0 * weightKg + 6.25 * heightCm - 5.0 * age
        return if (gender == Gender.MALE) base + 5 else base - 161
    }

    fun tdee(bmr: Double, level: ActivityLevel): Double = bmr * level.factor

    /** کالری هدف بر اساس هدف وزن */
    fun targetKcal(tdee: Double, goal: Goal, gender: Gender = Gender.MALE): Double = when (goal) {
        Goal.LOSE -> (tdee - 500).coerceAtLeast(if (gender == Gender.FEMALE) 1200.0 else 1500.0)
        Goal.KEEP -> tdee
        Goal.GAIN -> tdee + 300
    }

    /** اهداف ماکرو (گرم) — پروتئین بر اساس وزن بدن، چربی درصد ثابت، بقیه کربوهیدرات */
    fun macros(targetKcal: Double, weightKg: Double, goal: Goal): Triple<Double, Double, Double> {
        val proteinPerKg = when (goal) {
            Goal.LOSE -> 2.0
            Goal.KEEP -> 1.6
            Goal.GAIN -> 1.8
        }
        val fatPerKg = when (goal) {
            Goal.LOSE -> 0.8
            else -> 1.0
        }
        var protein = proteinPerKg * weightKg
        var fat = fatPerKg * weightKg
        // محدودیت: پروتئین+چربی حداکثر ۶۵٪ کالری
        val maxSumKcal = targetKcal * 0.65
        val sumKcal = protein * 4 + fat * 9
        if (sumKcal > maxSumKcal && sumKcal > 0) {
            val scale = maxSumKcal / sumKcal
            protein *= scale
            fat *= scale
        }
        val carb = ((targetKcal - protein * 4 - fat * 9) / 4).coerceAtLeast(0.0)
        return Triple(kotlin.math.round(protein), kotlin.math.round(carb), kotlin.math.round(fat))
    }

    fun waterGoal(weightKg: Double): Int =
        ((weightKg * 35).toInt() / 250 * 250).coerceIn(1500, 4000)

    fun idealWeight(heightCm: Double): Double = idealWeight(heightCm, Gender.MALE)

    /** وزن ایده‌آل علمی بر اساس قد و جنسیت (BMI هدف ۲۱.۵ برای خانم‌ها و ۲۲.۳ برای آقایان) */
    fun idealWeight(heightCm: Double, gender: Gender): Double {
        if (heightCm <= 0) return 0.0
        val h = heightCm / 100.0
        val targetBmi = if (gender == Gender.FEMALE) 21.5 else 22.3
        return kotlin.math.round(targetBmi * h * h * 10) / 10
    }

    /** بازه وزن سالم (BMI بین ۱۸.۵ تا ۲۴.۹) */
    fun healthyWeightRange(heightCm: Double): Pair<Double, Double> {
        if (heightCm <= 0) return 0.0 to 0.0
        val h = heightCm / 100.0
        val min = kotlin.math.round(18.5 * h * h * 10) / 10
        val max = kotlin.math.round(24.9 * h * h * 10) / 10
        return min to max
    }

    /** تشخیص خودکار جهت هدف (کاهش/حفظ/افزایش) بر اساس فاصله وزن فعلی تا وزن هدف */
    fun inferGoal(currentWeightKg: Double, goalWeightKg: Double): Goal {
        if (currentWeightKg <= 0 || goalWeightKg <= 0) return Goal.KEEP
        val diff = goalWeightKg - currentWeightKg
        return when {
            diff < -0.4 -> Goal.LOSE
            diff > 0.4 -> Goal.GAIN
            else -> Goal.KEEP
        }
    }

    /** محاسبه خودکار کالری روزانه، ماکروها و زمان رسیدن به وزن هدف ایده‌آل */
    fun planForGoalWeight(
        currentWeightKg: Double,
        heightCm: Double,
        age: Int,
        gender: Gender,
        level: ActivityLevel,
        goalWeightKg: Double,
        requestedWeeklyPaceKg: Double = 0.5
    ): IdealWeightPlan {
        val idealKg = idealWeight(heightCm, gender)
        val (minHealthy, maxHealthy) = healthyWeightRange(heightCm)
        val effectiveGoalWeight = if (goalWeightKg > 0.0) kotlin.math.round(goalWeightKg * 10) / 10 else idealKg
        val inferredGoal = inferGoal(currentWeightKg, effectiveGoalWeight)
        val pace = if (inferredGoal == Goal.KEEP) 0.0 else requestedWeeklyPaceKg.coerceIn(0.2, 1.0)

        val bmrVal = kotlin.math.round(bmr(currentWeightKg, heightCm, age, gender))
        val tdeeVal = kotlin.math.round(tdee(bmrVal, level))
        val rawDailyDelta = when (inferredGoal) {
            Goal.LOSE -> -(pace * 7700.0 / 7.0)
            Goal.GAIN -> (pace * 7700.0 / 7.0)
            Goal.KEEP -> 0.0
        }
        val rawTarget = tdeeVal + rawDailyDelta
        val minSafeKcal = if (gender == Gender.FEMALE) 1200.0 else 1500.0
        val hitSafetyFloor = inferredGoal == Goal.LOSE && rawTarget < minSafeKcal
        val target = kotlin.math.round(
            when (inferredGoal) {
                Goal.LOSE -> rawTarget.coerceAtLeast(minSafeKcal)
                Goal.KEEP -> tdeeVal
                Goal.GAIN -> rawTarget.coerceIn(minSafeKcal, 5500.0)
            }
        )
        val actualDailyDelta = kotlin.math.round(target - tdeeVal)
        val effectiveWeekly = kotlin.math.round((kotlin.math.abs(actualDailyDelta) * 7.0 / 7700.0) * 100.0) / 100.0
        val diffKg = kotlin.math.round(kotlin.math.abs(effectiveGoalWeight - currentWeightKg) * 10) / 10
        val estDays = if (inferredGoal == Goal.KEEP || effectiveWeekly < 0.05) {
            0
        } else {
            kotlin.math.ceil((diffKg / effectiveWeekly) * 7.0).toInt().coerceIn(1, 1825)
        }
        val estWeeks = if (estDays == 0) 0 else kotlin.math.ceil(estDays / 7.0).toInt()
        val goalBmi = bmi(effectiveGoalWeight, heightCm)
        val (p, c, f) = macros(target, currentWeightKg, inferredGoal)
        return IdealWeightPlan(
            idealWeightKg = idealKg,
            healthyMinKg = minHealthy,
            healthyMaxKg = maxHealthy,
            currentWeightKg = currentWeightKg,
            goalWeightKg = effectiveGoalWeight,
            inferredGoal = inferredGoal,
            weightDiffKg = diffKg,
            weeklyPaceKg = pace,
            dailyDeltaKcal = actualDailyDelta,
            bmr = bmrVal,
            tdee = tdeeVal,
            targetKcal = target,
            hitSafetyFloor = hitSafetyFloor,
            isGoalUnderweight = goalBmi in 1.0..18.49,
            effectiveWeeklyChangeKg = effectiveWeekly,
            estimatedWeeks = estWeeks,
            estimatedDays = estDays,
            goalBmi = goalBmi,
            goalBmiLabel = bmiLabel(goalBmi),
            proteinG = p,
            carbG = c,
            fatG = f,
            waterGoalMl = waterGoal(currentWeightKg)
        )
    }

    fun calculate(
        weightKg: Double, heightCm: Double, age: Int, gender: Gender,
        level: ActivityLevel, goal: Goal
    ): HealthResults {
        val bmi = bmi(weightKg, heightCm)
        val bmr = bmr(weightKg, heightCm, age, gender)
        val tdee = tdee(bmr, level)
        val target = targetKcal(tdee, goal, gender)
        val (p, c, f) = macros(target, weightKg, goal)
        return HealthResults(
            bmi = bmi,
            bmiLabel = bmiLabel(bmi),
            bmr = kotlin.math.round(bmr),
            tdee = kotlin.math.round(tdee),
            targetKcal = kotlin.math.round(target),
            proteinG = p,
            carbG = c,
            fatG = f,
            waterGoalMl = waterGoal(weightKg),
            idealWeight = idealWeight(heightCm, gender)
        )
    }
}
