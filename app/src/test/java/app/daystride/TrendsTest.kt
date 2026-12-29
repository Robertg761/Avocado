package app.daystride

import app.daystride.data.*
import app.daystride.ui.*
import org.junit.Assert.*
import org.junit.Test

class TrendsTest {
    @Test fun dailyAverageSkipsMissingButCountsZero() {
        val series = Series(Metric.Steps, listOf(
            Day(1, emptyList(), StepReading(1, StepSource.Phone, 1000, 1)),
            Day(2, listOf(Entry(day = 2, kind = Kind.Steps, amount = 0.0)), null),
            Day(3, emptyList(), null)
        ))
        assertEquals(listOf(1000.0, 0.0, null), series.values)
        assertEquals(500.0, series.average!!, 0.0)
    }

    @Test fun omissionsDoNotBecomeZeroMacros() {
        val day = Day(10, listOf(Entry(day = 10, kind = Kind.Food, amount = 1.0,
            food = Food("Calories only", 300.0, reference = 1.0))), null)
        assertNull(Metric.Protein.value(day))
        assertTrue(day.missingMacros)
        assertEquals(300.0, Metric.Calories.value(day)!!, .001)
    }

    @Test fun calorieAverageIncludesPartialAndZeroCalorieDaysButSkipsUnloggedDays() {
        fun logged(date: Long, kcal: Double) = Day(date, listOf(
            Entry(day = date, kind = Kind.Food, amount = 1.0, food = Food("Drink", kcal, reference = 1.0))
        ), null)
        val workout = Entry(day = 3, kind = Kind.Workout, amount = 20.0, label = "Walk", workoutKcal = 85)
        val series = Series(Metric.Calories, listOf(
            logged(1, 150.0), logged(2, 0.0), Day(3, listOf(workout), null), Day(4, emptyList(), null)
        ))
        assertEquals(listOf(150.0, 0.0, null, null), series.values)
        assertEquals(75.0, series.average!!, 0.0)
    }

    @Test fun colorContrastOnBothSurfaces() {
        val colors = themes.keys + listOf(0x000000, 0xFFFFFF, 0xAAAAAA, 0x333333, 0xFFEE88, 0xFD33EE, 0x00FFFF)
        for (rgb in colors) for (dark in listOf(false, true)) {
            val p = Palette(dark, rgb)
            assertTrue(contrast(p.onPrimary, p.primary) >= 4.5f)
            assertTrue(contrast(p.paper, p.primary) >= 4.5f)
            assertTrue(contrast(p.card, p.primary) >= 4.5f)
            assertTrue(contrast(p.card, p.ink) >= 7f)
            assertTrue(contrast(p.muted, p.paper) >= 4.5f)
            assertTrue(contrast(p.landscape, androidx.compose.ui.graphics.Color.White) >= 4.5f)
        }
    }
}
