package app.daystride

import app.daystride.data.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import kotlin.math.abs

class DietProfileTest {
    private val profile = DietProfile(35, Sex.Female, 170.0, 70.0, ActivityLevel.LowActive, WeightGoal.Maintain)

    @Test fun adultEnergyEquationsUseTheSelectedActivityAndSex() {
        fun calories(sex: Sex) = ActivityLevel.entries.map { profile.copy(sex = sex, activity = it).estimate()!!.calories }
        assertEquals(listOf(2130, 2300, 2440, 2690), calories(Sex.Female))
        assertEquals(listOf(2470, 2660, 2850, 3090), calories(Sex.Male))
        assertEquals(NutritionGoals(2300, 115, 288, 77), profile.estimate())
        assertEquals(2000, profile.copy(goal = WeightGoal.Lose).estimate()!!.calories)
        assertEquals(2600, profile.copy(goal = WeightGoal.Gain).estimate()!!.calories)
    }

    @Test fun changingTheSplitPreservesCaloriesAndAccountsForRounding() {
        val estimates = MacroSplit.entries.map { profile.copy(split = it).estimate()!! }
        for (plan in estimates) {
            assertEquals(2300, plan.calories)
            assertTrue(abs(plan.calories - 4 * (plan.carbs + plan.protein) - 9 * plan.fat) <= 9)
        }
        assertEquals(listOf(115, 144, 86), estimates.map { it.protein })
    }

    @Test fun invalidInputsAndOutOfScopeEstimatesCannotBeApplied() {
        listOf(
            profile.copy(age = 18), profile.copy(age = 121), profile.copy(heightCm = 0.0),
            profile.copy(weightKg = 0.0), profile.copy(weightKg = Double.NaN), profile.copy(heightCm = Double.POSITIVE_INFINITY),
        ).forEach {
            assertFalse(Preferences(profile = it).valid())
            assertNull(it.estimate())
        }
        listOf(
            profile.copy(age = 100, heightCm = 140.0, weightKg = 40.0),
            profile.copy(weightKg = 350.0, activity = ActivityLevel.VeryActive),
            profile.copy(weightKg = 50.0, goal = WeightGoal.Lose),
        ).forEach {
            assertNull(it.estimate())
            assertTrue(runCatching { Preferences().withProfile(it, applyGoals = true) }.isFailure)
            assertEquals(it, Preferences().withProfile(it, applyGoals = false).profile)
        }
    }

    @Test fun onlyExplicitlyAcceptedNutritionGoalsChange() {
        val before = Preferences(calories = 2175, usePounds = true, weightGoalKg = 74.5, welcomeDismissed = true,
            dailyReminder = 1234, stepSource = StepSource.Phone, privateScreen = true, appearance = Appearance.Dark)
        val kept = before.withProfile(profile, applyGoals = false)
        assertEquals(before.copy(profile = profile), kept)
        assertEquals(kept.copy(calories = 2300, protein = 115, carbs = 288, fat = 77),
            before.withProfile(profile, applyGoals = true))
    }

    @Test fun legacyAndCurrentBackupsPreserveGoalsAndValidateProfile() {
        val legacy = """{"format":"app.daystride/journal/1","entries":[],"foods":[],"readings":[],
            "preferences":{"welcomeDismissed":true,"calories":2175}}"""
        val old = Backup.read(legacy.byteInputStream())
        assertNull(old.preferences.profile)
        assertEquals(2175, old.preferences.calories)
        val saved = old.copy(preferences = old.preferences.withProfile(profile, applyGoals = false))
        val json = ByteArrayOutputStream().also(saved::writeTo).toString()
        assertEquals(saved, Backup.read(json.byteInputStream()))
        assertTrue(runCatching { Backup.read(json.replace("\"age\":35", "\"age\":-1").byteInputStream()) }.isFailure)
        val csv = ByteArrayOutputStream().also(saved::csv)
        assertEquals(1, csv.toString().trim().lines().size)
    }
}
