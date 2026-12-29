package app.daystride.data

import kotlinx.serialization.Serializable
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
    private fun maintenance(): Double = when (sex) {
        Sex.Female -> when (activity) {
            ActivityLevel.Inactive -> 584.90 + 5.72 * heightCm + 11.71 * weightKg
            ActivityLevel.LowActive -> 575.77 + 6.60 * heightCm + 12.14 * weightKg
            ActivityLevel.Active -> 710.25 + 6.54 * heightCm + 12.34 * weightKg
            ActivityLevel.VeryActive -> 511.83 + 9.07 * heightCm + 12.56 * weightKg
        } - 7.01 * age
        Sex.Male -> when (activity) {
            ActivityLevel.Inactive -> 753.07 + 6.50 * heightCm + 14.10 * weightKg
            ActivityLevel.LowActive -> 581.47 + 8.30 * heightCm + 14.94 * weightKg
            ActivityLevel.Active -> 1004.82 + 6.52 * heightCm + 15.91 * weightKg
            ActivityLevel.VeryActive -> -517.88 + 15.61 * heightCm + 19.11 * weightKg
        } - 10.83 * age
    }

    fun estimate(): NutritionGoals? {
        if (!valid()) return null
        val bmi = weightKg * 10000 / (heightCm * heightCm)
        val energy = maintenance() + goal.adjustment
        // Limit automatic suggestions only. Never clamp an unusual result into a seemingly suitable plan.
        if (energy !in 1500.0..5000.0 || (goal == WeightGoal.Lose && bmi < 18.5)) return null
        val kcal = (energy / 10).roundToInt() * 10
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
    }
}

fun Preferences.withProfile(profile: DietProfile, applyGoals: Boolean): Preferences {
    require(profile.valid())
    if (!applyGoals) return copy(profile = profile)
    val goals = requireNotNull(profile.estimate())
    return copy(profile = profile, calories = goals.calories, protein = goals.protein, carbs = goals.carbs, fat = goals.fat)
}
