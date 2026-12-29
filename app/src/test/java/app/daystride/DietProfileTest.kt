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

    @Test fun publishedMaintenanceExamplesRoundOnceToTheNearestTen() {
        // National Academies, Dietary Reference Intakes for Energy, ch. 7 (2023).
        // https://www.nationalacademies.org/read/26818/chapter/9
        val woman = profile.copy(age = 22, heightCm = 165.0, weightKg = 63.0)
        val man = profile.copy(age = 45, sex = Sex.Male, heightCm = 175.0, weightKg = 100.0)
        assertEquals(2280, woman.estimate()!!.calories) // 2,275.37
        assertEquals(3040, man.estimate()!!.calories) // 3,040.62
        // This equation gives exactly 2,825. Binary arithmetic previously rounded it down.
        val tie = DietProfile(19, Sex.Male, 160.0, 55.0, ActivityLevel.VeryActive, WeightGoal.Maintain)
        assertEquals(2830, tie.estimate()!!.calories)
        assertEquals(2820, tie.copy(weightKg = 54.999).estimate()!!.calories)
    }

    @Test fun calorieLimitsApplyBeforeRoundingAndAfterTheAdjustment() {
        val low = DietProfile(36, Sex.Female, 146.0, 54.0, ActivityLevel.Inactive, WeightGoal.Lose)
        val high = DietProfile(19, Sex.Male, 179.0, 212.0, ActivityLevel.Inactive, WeightGoal.Gain)
        assertEquals(1500, low.estimate()!!.calories)
        assertEquals(5000, high.estimate()!!.calories)
        assertNull(low.copy(weightKg = 53.99).estimate())
        assertNull(high.copy(weightKg = 212.01).estimate())
    }

    @Test fun lossIsUnavailableAtOrBelowTheCurrentOrGoalBmiBoundary() {
        val loss = profile.copy(heightCm = 160.0, goal = WeightGoal.Lose)
        for (kg in listOf(45.0, 47.36)) {
            val atLimit = loss.copy(weightKg = kg)
            assertEquals(LossLimit.LowWeight, atLimit.lossLimit(null))
            assertNull(atLimit.estimate())
            assertNotNull(atLimit.copy(goal = WeightGoal.Maintain).estimate())
            assertNotNull(atLimit.copy(goal = WeightGoal.Gain).estimate())
            assertEquals(LossLimit.LowGoal, loss.lossLimit(kg))
            assertNull(loss.estimate(kg))
        }
        assertNull(loss.copy(heightCm = 150.2, weightKg = 41.736074).estimate())
        assertNotNull(loss.copy(weightKg = 47.37).estimate())
        assertEquals(loss.estimate(), loss.estimate(47.37))
        assertEquals(loss.estimate(), loss.estimate(60.0))
        assertEquals(LossLimit.GoalReached, loss.lossLimit(65.0, currentKg = 65.0))
        assertNull(loss.estimate(70.0))
        assertNull(loss.estimate(75.0))
        assertNull(loss.estimate(Double.NaN))
    }

    @Test fun applyingRechecksTheStoredWeightGoalAndKeepingPreservesEvenLegacyTargets() {
        val loss = profile.copy(goal = WeightGoal.Lose)
        val before = Preferences(calories = 1390, protein = 83, weightGoalKg = 49.0, usePounds = true)
        assertNull(loss.estimate(before.weightGoalKg))
        assertThrows(IllegalArgumentException::class.java) { before.withProfile(loss, applyGoals = true) }
        val kept = before.withProfile(loss, applyGoals = false)
        assertEquals(before.copy(profile = loss), kept)
        val backup = Backup(entries = emptyList(), foods = emptyList(), readings = emptyList(), preferences = kept)
        val bytes = ByteArrayOutputStream().also(backup::writeTo).toByteArray()
        assertEquals(kept, Backup.read(bytes.inputStream()).preferences)
        assertEquals(2000, before.copy(weightGoalKg = 65.0).withProfile(loss, applyGoals = true).calories)
        assertEquals(2300, before.withProfile(profile, applyGoals = true).calories)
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
