package app.daystride

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.daystride.data.*
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProfileUiTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val dao = JournalDatabase.get(ApplicationProvider.getApplicationContext<Context>()).journal()
    private var original: Preferences? = null

    @Before fun prepare() = runBlocking {
        original = dao.current()
        dao.clearPreferences()
    }

    @After fun restore() = runBlocking {
        original?.let { dao.store(it) } ?: dao.clearPreferences()
    }

    private fun waitText(label: String) {
        rule.waitUntil(15_000) { rule.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun tap(label: String) = rule.onNodeWithText(label).assertIsEnabled().performClick()
    // The on-screen keyboard can push choices below the visible part of the form.
    private fun select(label: String) = rule.onNodeWithText(label).performScrollTo().performClick().assertIsSelected()
    private fun fill(label: String, value: String) = rule.onNodeWithText(label).performScrollTo().performTextReplacement(value)

    @Test fun atTheLowerBmiBoundaryOnlyKeepingGoalsIsOfferedForLoss() {
        val before = Preferences(calories = 2175, protein = 92)
        runBlocking { dao.store(before) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitText("About you")
            fill("Age", "35")
            select("Female")
            fill("Height", "160")
            fill("Weight", "47.36")
            tap("Continue")
            select("Lightly active")
            select("Lose")
            tap("Review goals")
            scenario.recreate()
            waitText("Your plan")
            rule.onNodeWithText("BMI of 18.5 or lower", substring = true).assertExists()
            rule.onNodeWithText("Use suggested goals").assertDoesNotExist()
            tap("Keep current goals")
            waitText("Calories left")
        }
        val profile = DietProfile(35, Sex.Female, 160.0, 47.36, ActivityLevel.LowActive, WeightGoal.Lose)
        assertEquals(before.copy(profile = profile), runBlocking { dao.current() })
    }

    @Test fun goalWeightKeepsItsPrecisionAndBlocksAnUnsafeLossPlan() {
        val profile = DietProfile(35, Sex.Female, 170.0, 70.0, ActivityLevel.LowActive, WeightGoal.Maintain)
        // Exactly BMI 18.5. Rounding to two decimal places in kg would move it above that boundary.
        val before = Preferences(calories = 2175, weightGoalKg = 53.465, profile = profile, welcomeDismissed = true)
        runBlocking { dao.store(before) }
        ActivityScenario.launch(MainActivity::class.java).use {
            waitText("Calories left")
            rule.onNodeWithContentDescription("Settings").performClick()
            tap("Goals and units")
            fill("Goal weight (optional)", "50")
            rule.onNodeWithText("Avocado won’t suggest weight loss", substring = true).assertExists()
            fill("Goal weight (optional)", "53.465")
            select("Pounds")
            select("Kilograms")
            rule.onNodeWithText("Avocado won’t suggest weight loss", substring = true).performScrollTo().assertIsDisplayed()
            tap("Save goals")
            waitText("Nutrition profile")
            assertEquals(before, runBlocking { dao.current() })
            tap("Nutrition profile")
            tap("Continue")
            select("Lose")
            tap("Review goals")
            rule.onNodeWithText("Your goal weight would put", substring = true).assertExists()
            rule.onNodeWithText("Use suggested goals").assertDoesNotExist()
            rule.onNodeWithContentDescription("Back").performClick()
            select("Maintain")
            tap("Review goals")
            rule.onNodeWithText("2,300 kcal").assertExists()
            tap("Keep current goals")
            waitText("Nutrition profile")
        }
        assertEquals(before, runBlocking { dao.current() })
    }

    @Test fun aWeighInAtTheGoalPromptsReviewWithoutChangingThePlan() {
        val profile = DietProfile(35, Sex.Female, 170.0, 70.0, ActivityLevel.LowActive, WeightGoal.Lose)
        val before = Preferences(weightGoalKg = 65.0).withProfile(profile, applyGoals = true)
        val weighIn = Entry(day = today(), kind = Kind.Weight, amount = 65.0)
        val id = runBlocking { dao.store(before); dao.save(weighIn) }
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                waitText("Review your weight-loss goal")
                tap("Review your weight-loss goal")
                waitText("About you")
                rule.onNodeWithText("Confirm profile weight").assertExists()
                rule.onNodeWithContentDescription("Back").performClick()
                // Opening Settings from a past day must still use today's most recent measurement.
                scenario.onActivity { ViewModelProvider(it)[JournalModel::class.java].select(today() - 1) }
                waitText("Yesterday")
                rule.onNodeWithContentDescription("Settings").performClick()
                tap("Nutrition profile")
                waitText("Use last weight")
                tap("Continue")
                tap("Review goals")
                rule.onNodeWithText("Your last weigh-in conflicts", substring = true).assertExists()
                rule.onNodeWithText("Use suggested goals").assertDoesNotExist()
                repeat(2) { rule.onNodeWithContentDescription("Back").performClick() }
                rule.onNodeWithText("Use last weight").performScrollTo().performClick()
                tap("Continue")
                tap("Review goals")
                rule.onNodeWithText("already at or below", substring = true).assertExists()
                rule.onNodeWithText("Use suggested goals").assertDoesNotExist()
            }
            assertEquals(before, runBlocking { dao.current() })
        } finally {
            runBlocking { dao.delete(weighIn.copy(id = id)) }
        }
    }

    @Test fun existingManualCaloriesArePreservedUntilAnEligiblePlanIsAccepted() {
        val profile = DietProfile(35, Sex.Female, 170.0, 70.0, ActivityLevel.LowActive, WeightGoal.Maintain)
        val before = Preferences(calories = 1390, weightGoalKg = 65.0, profile = profile, welcomeDismissed = true)
        runBlocking { dao.store(before) }
        ActivityScenario.launch(MainActivity::class.java).use {
            waitText("Calories left")
            rule.onNodeWithContentDescription("Settings").performClick()
            tap("Goals and units")
            rule.onNodeWithText("outside Avocado’s range", substring = true).performScrollTo().assertIsDisplayed()
            rule.onNodeWithText("about 2,030 kcal", substring = true).assertExists()
            tap("Save goals")
            waitText("Nutrition profile")
            tap("Nutrition profile")
            tap("Continue")
            select("Lose")
            tap("Review goals")
            rule.onNodeWithText("2,000 kcal").assertExists()
            rule.onNodeWithText("Estimated maintenance · 2,300 kcal/day").assertExists()
            rule.onNodeWithText("subtracts 300 kcal", substring = true).assertExists()
            assertEquals(before, runBlocking { dao.current() })
            tap("Use suggested goals")
            waitText("Goals and units")
            tap("Goals and units")
            rule.onNodeWithText("Your macro goals add up", substring = true).assertDoesNotExist()
        }
        assertEquals(before.copy(profile = profile.copy(goal = WeightGoal.Lose),
            calories = 2000, protein = 100, carbs = 250, fat = 67), runBlocking { dao.current() })
    }

    @Test fun deferralResumesTheWidgetShortcutWithoutMarkingSetupComplete() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = Intent(context, MainActivity::class.java).setAction(Shortcut.Water.action)
        ActivityScenario.launch<MainActivity>(intent).use {
            waitText("About you")
            rule.onNodeWithText("Log water").assertDoesNotExist()
            tap("Not now")
            waitText("Log water")
            assertNull(runBlocking { dao.current()?.profile })
        }
        ActivityScenario.launch(MainActivity::class.java).use { waitText("About you") }
    }

    @Test fun freshInstallReviewsBeforeSavingAndSkipsSetupOnRelaunch() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitText("About you")
            rule.onNodeWithText("Calories left").assertDoesNotExist()
            // Select before opening the keyboard so resizing the form can't move the tap target.
            select("Female")
            fill("Age", "17")
            fill("Height", "170")
            fill("Weight", "70")
            rule.onNodeWithText("Continue").assertIsNotEnabled()
            fill("Age", "35")
            tap("Continue")
            rule.onNodeWithText("Review goals").assertIsNotEnabled()
            select("Lightly active")
            tap("Review goals")
            rule.onNodeWithText("2,300 kcal").assertExists()
            rule.onNodeWithContentDescription("Back").performClick()
            select("Gain")
            tap("Review goals")
            select("More protein")
            scenario.recreate()
            waitText("Your plan")
            rule.onNodeWithText("2,600 kcal").assertExists()
            rule.onNodeWithText("Estimated maintenance · 2,300 kcal/day").assertExists()
            rule.onNodeWithText("163 g").assertExists()
            assertNull(runBlocking { dao.current() })
            tap("Use suggested goals")
            waitText("Calories left")
        }
        val saved = runBlocking { dao.current()!! }
        assertEquals(DietProfile(35, Sex.Female, 170.0, 70.0, ActivityLevel.LowActive, WeightGoal.Gain, MacroSplit.MoreProtein), saved.profile)
        assertEquals(2600, saved.calories)
        assertEquals(163, saved.protein)
        ActivityScenario.launch(MainActivity::class.java).use {
            waitText("Calories left")
            rule.onNodeWithText("About you").assertDoesNotExist()
            rule.onNodeWithContentDescription("Settings").performClick()
            tap("Nutrition profile")
            rule.onNodeWithText("35").assertExists()
            rule.onNodeWithText("Remove profile").performScrollTo().performClick()
            tap("Remove")
            waitText("Set up personalized nutrition goals")
            assertEquals(saved.copy(profile = null), runBlocking { dao.current() })
        }
    }

    @Test fun dismissedLegacyTipStillPromptsAndImperialProfileCanKeepManualGoals() {
        val before = Preferences(calories = 2175, usePounds = true, welcomeDismissed = true, appearance = Appearance.Dark)
        runBlocking { dao.store(before) }
        ActivityScenario.launch(MainActivity::class.java).use {
            waitText("About you")
            select("Male")
            fill("Age", "35")
            fill("Height", "5")
            fill("Inches", "12")
            fill("Weight", "154")
            rule.onNodeWithText("Continue").assertIsNotEnabled()
            fill("Inches", "7")
            select("cm and kg")
            rule.onNodeWithText("170.18").assertExists()
            select("ft, in and lb")
            tap("Continue")
            select("Lightly active")
            tap("Review goals")
            tap("Keep current goals")
            waitText("Calories left")
        }
        val after = runBlocking { dao.current()!! }
        val profile = requireNotNull(after.profile)
        assertTrue(profile.imperial)
        assertEquals(170.18, profile.heightCm, .0001)
        assertEquals(before.kg(154.0), profile.weightKg, .0001)
        assertEquals(before.copy(profile = profile), after)
    }
}
