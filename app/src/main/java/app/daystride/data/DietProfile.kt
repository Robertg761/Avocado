package app.daystride.data

import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.roundToInt

@Serializable
enum class Sex { Female, Male }

@Serializable
enum class ActivityLevel { Inactive, LowActive, Active, VeryActive }

@Serializable
enum class WeightGoal(val adjustment: Int) { Lose(-300), Maintain(0), Gain(300) }

@Serializable
enum class MacroSplit(val protein: Int, val carbs: Int) {
    Balanced(20, 50), MoreProtein(25, 45), MoreCarbs(15, 55);

    val fat get() = 100 - protein - carbs
}

data class NutritionGoals(val calories: Int, val protein: Int, val carbs: Int, val fat: Int)

enum class LossLimit { LowWeight, LowGoal, GoalReached }

/** A snapshot for estimating goals. Editing the journal never silently changes this profile or its targets. */
@Serializable
data class DietProfile(
    val age: Int,
    val sex: Sex,
    val heightCm: Double,
    val weightKg: Double,
    val activity: ActivityLevel,
    val goal: WeightGoal,
    val split: MacroSplit = MacroSplit.Balanced,
    val imperial: Boolean = false,
) {
    fun valid() = age in ages && heightCm in heights && weightKg in weights

    // Health Canada, Dietary Reference Intakes, adult EER equations (19+).
    // https://www.canada.ca/en/health-canada/services/food-nutrition/healthy-eating/dietary-reference-intakes/tables/equations-estimate-energy-requirement.html
    private fun maintenance(): BigDecimal {
        // Preserve the published decimal coefficients through the range check and rounding.
        fun equation(base: Double, perYear: Double, perCm: Double, perKg: Double) =
            base.toBigDecimal() - perYear.toBigDecimal() * age.toBigDecimal() +
                perCm.toBigDecimal() * heightCm.toBigDecimal() + perKg.toBigDecimal() * weightKg.toBigDecimal()

        return when (sex) {
            Sex.Female -> when (activity) {
                ActivityLevel.Inactive -> equation(584.90, 7.01, 5.72, 11.71)
                ActivityLevel.LowActive -> equation(575.77, 7.01, 6.60, 12.14)
                ActivityLevel.Active -> equation(710.25, 7.01, 6.54, 12.34)
                ActivityLevel.VeryActive -> equation(511.83, 7.01, 9.07, 12.56)
            }
            Sex.Male -> when (activity) {
                ActivityLevel.Inactive -> equation(753.07, 10.83, 6.50, 14.10)
                ActivityLevel.LowActive -> equation(581.47, 10.83, 8.30, 14.94)
                ActivityLevel.Active -> equation(1004.82, 10.83, 6.52, 15.91)
                ActivityLevel.VeryActive -> equation(-517.88, 10.83, 15.61, 19.11)
            }
        }
    }

    /** Use the lower boundary of Health Canada's adult BMI range as a stop for loss. */
    fun atOrBelowLossBoundary(kg: Double): Boolean {
        val boundaryKg = (heightCm.toBigDecimal().pow(2) * 18.5.toBigDecimal()).movePointLeft(4)
        return kg <= boundaryKg.toDouble()
    }

    fun lossLimit(weightGoalKg: Double?, currentKg: Double = weightKg): LossLimit? {
        return when {
            atOrBelowLossBoundary(currentKg) -> LossLimit.LowWeight
            weightGoalKg == null -> null
            atOrBelowLossBoundary(weightGoalKg) -> LossLimit.LowGoal
            weightGoalKg >= currentKg -> LossLimit.GoalReached
            else -> null
        }
    }

    fun estimate(weightGoalKg: Double? = null): NutritionGoals? {
        if (!valid() || weightGoalKg?.isFinite() == false) return null
        if (goal == WeightGoal.Lose && lossLimit(weightGoalKg) != null) return null
        val energy = maintenance() + goal.adjustment.toBigDecimal()
        // Limit automatic suggestions only. Never clamp an unusual result into a seemingly suitable plan.
        if (energy < suggestedKcal.first.toBigDecimal() || energy > suggestedKcal.last.toBigDecimal()) return null
        val kcal = energy.setScale(-1, RoundingMode.HALF_UP).toInt()
        return NutritionGoals(
            kcal,
            protein = (kcal * split.protein / 400.0).roundToInt(),
            carbs = (kcal * split.carbs / 400.0).roundToInt(),
            fat = (kcal * split.fat / 900.0).roundToInt(),
        )
    }

    companion object {
        val ages = 19..120
        val heights = 100.0..250.0
        val weights = 30.0..350.0
        val suggestedKcal = 1500..5000
    }
}

fun Preferences.withProfile(profile: DietProfile, applyGoals: Boolean): Preferences {
    require(profile.valid())
    if (!applyGoals) return copy(profile = profile)
    val goals = requireNotNull(profile.estimate(weightGoalKg))
    return copy(profile = profile, calories = goals.calories, protein = goals.protein, carbs = goals.carbs, fat = goals.fat)
}
