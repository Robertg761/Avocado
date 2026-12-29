package app.daystride

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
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
