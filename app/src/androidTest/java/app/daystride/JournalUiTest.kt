package app.daystride

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.daystride.data.JournalDatabase
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.runner.RunWith

/** Run on a disposable emulator with a fresh debug installation. Never targets the release package. */
@RunWith(AndroidJUnit4::class)
class JournalUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun waitText(name: String) {
        rule.waitUntil(15_000) { rule.onAllNodesWithText(name).fetchSemanticsNodes().isNotEmpty() }
    }

    @Before fun deferSetup() {
        waitText("Not now")
        rule.onNodeWithText("Not now").performClick()
    }

    @Test fun addEditAndDeleteBreakfast() {
        waitText("Calories left")
        rule.onNodeWithText("Food").performClick()
        rule.onNodeWithContentDescription("Add to Breakfast").performScrollTo().performClick()
        waitText("Banana")
        rule.onNodeWithText("Banana").performClick()
        rule.onNodeWithText("1.5").performScrollTo().performClick()
        rule.onNodeWithText("158 kcal").assertExists()
        rule.onNodeWithText("Add to breakfast").performClick()
        waitText("158 kcal")
        rule.onNodeWithText("Banana").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Delete food entry").performClick()
        rule.onNodeWithText("Delete").performClick()
        waitText("0 kcal")
        rule.onNodeWithText("Banana").assertDoesNotExist()
    }

    @Test fun correctingTheLabelKeepsTheChosenPortionThroughSaving() {
        val dao = JournalDatabase.get(rule.activity).journal()
        waitText("Calories left")
        rule.onNodeWithText("Food").performClick()
        rule.onNodeWithContentDescription("Add to Breakfast").performScrollTo().performClick()
        rule.onNodeWithText("Enter calories or a new food").performClick()
        rule.onNodeWithText("Food name (optional)").performTextReplacement("Portion test")
        rule.onNodeWithText("Calories").performTextReplacement("250")
        rule.onNode(hasClickAction() and hasText("g")).performScrollTo().performClick()
        rule.onNodeWithText("Choose portion").performClick()
        rule.onNodeWithText("Amount").performTextReplacement("0.3")
        rule.onNodeWithText("75 kcal").assertExists()
        rule.onNodeWithText("Edit nutrition label").performScrollTo().performClick()
        rule.onNodeWithText("Calories").performTextReplacement("300")
        rule.onNodeWithText("Choose portion").performClick()
        rule.onNodeWithText("90 kcal").assertExists()
        rule.onNodeWithText("Add to breakfast").performClick()
        waitText("Food diary")
        runBlocking {
            val entry = dao.allEntries().single { it.food?.name == "Portion test" }
            try {
                Assert.assertEquals(30.0, entry.amount, .001)
                Assert.assertEquals(90.0, entry.calories, .001)
            } finally {
                dao.delete(entry)
                dao.findFood(entry.food!!.key)?.let { dao.delete(it) }
            }
        }
    }

    @Test fun appearanceAndManualFallbackAreAvailable() {
        waitText("Calories left")
        rule.onNodeWithContentDescription("Settings").performClick()
        rule.onNodeWithText("Appearance").performClick()
        rule.onNodeWithText("Dark").performClick()
        rule.onNodeWithText("Berry").performScrollTo().performClick()
        rule.onNodeWithText("Apply theme").performClick()
        waitText("Berry · Dark")
        rule.onNodeWithText("Appearance").performClick()
        rule.onNodeWithText("Reset").performClick()
        rule.onNodeWithText("Apply theme").performClick()
        waitText("Dusk · System")
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithContentDescription("Scan barcode").performClick()
        rule.onNodeWithText("UPC or EAN").performTextInput("3017620422004")
        rule.onNodeWithText("Look up food").assertIsNotEnabled()
        rule.onNodeWithText("UPC or EAN").performTextReplacement("3017620422003")
        rule.onNodeWithText("Look up food").assertIsEnabled()
    }
}
