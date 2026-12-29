package app.daystride

import app.daystride.data.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream

class JournalTest {
    private val porridge = Food("Porridge", 340.0, 5.0, 8.0, 4.5)
    private val breakfast = Entry(21, 10, Kind.Food, 50.0, food = porridge, meal = Meal.Breakfast)

    @Test fun workoutsNeverIncreaseFoodBudgetAndEntriesScale() {
        val log = Day(10, listOf(
            breakfast, breakfast.copy(id = 22, amount = 100.0),
            Entry(23, 10, Kind.Workout, 30.0, label = "Cycling", workoutKcal = 200),
            Entry(24, 10, Kind.Water, 400.0)
        ), null)
        assertEquals(510, log.kcal)
        assertEquals(7.5, log.protein, 0.001)
        assertEquals(12.0, log.carbs, .001)
        assertEquals(6.75, log.fat, .001)
        assertEquals(400.0, log.water, .001)
        assertEquals(30, log.active)
        assertEquals(200, log.burned)
        assertFalse(log.missingMacros)
    }

    @Test fun sourcesNeverStack() {
        val records = listOf(
            StepReading(10, StepSource.Phone, 4500, 1234),
            StepReading(10, StepSource.HealthConnect, 6000, 1233)
        )
        val prefs = Preferences(stepSource = StepSource.HealthConnect)
        val auto = timelineOf(prefs, listOf(breakfast), records, emptyList(), null)
        assertEquals(6000, auto[10].steps)
        assertEquals(0, auto[9].steps)
        assertEquals(7, auto.range(10, 7).size)
        val corrected = timelineOf(prefs, listOf(Entry(1, 10, Kind.Steps, 4321.0)), records, emptyList(), null)
        assertEquals(4321, corrected[10].steps)
        assertEquals(0, corrected[10].kcal)
    }

    @Test fun baselineRolloverRebootAndReset() {
        val baseline = CounterSample(day = 10, value = 1300, boot = 2, timestamp = 30)
        assertEquals(0, baseline.increment(null))
        assertEquals(0, baseline.increment(baseline))
        assertEquals(21, baseline.copy(value = 1321).increment(baseline))
        assertEquals(2, baseline.copy(day = 11, value = 1302).increment(baseline))
        assertEquals(0, baseline.copy(value = 5, boot = 3).increment(baseline))
        assertEquals(0, baseline.copy(value = 2).increment(baseline))
    }

    @Test fun backupPreservesDataAndRejectsInvalidInputs() {
        val backup = Backup(entries = listOf(breakfast), foods = listOf(SavedFood(porridge.key, porridge, 50.0)),
            readings = listOf(StepReading(11, StepSource.Phone, 200, 30)), preferences = Preferences(usePounds = true))
        val bytes = ByteArrayOutputStream().also(backup::writeTo).toByteArray()
        assertEquals(backup, Backup.read(bytes.inputStream()))
        val noVersion = bytes.decodeToString().replace("\"format\":\"app.daystride/journal/1\",", "")
            .replace("Porridge", "format")
        assertTrue(runCatching { Backup.read(noVersion.byteInputStream()) }.isFailure)
        assertFalse(backup.copy(entries = listOf(breakfast, breakfast)).valid())
        assertFalse(backup.copy(format = "wrong").valid())
        assertFalse(backup.copy(preferences = Preferences(steps = 0)).valid())
        assertFalse(backup.copy(entries = listOf(breakfast.copy(amount = -1.0))).valid())
        assertFalse(breakfast.copy(food = null).valid())
        assertFalse(breakfast.copy(amount = Double.NaN).valid())
        assertTrue(runCatching { Backup.read("{}".byteInputStream()) }.isFailure)
        val csv = ByteArrayOutputStream()
        backup.copy(entries = listOf(breakfast.copy(note = "=2+2,\"note\""))).csv(csv)
        assertTrue(csv.toString().contains("\"'=2+2,\"\"note\"\"\""))
    }

    @Test fun csvExportsTheSameSingleDailyStepTotalAsTheDashboard() {
        val data = Backup(
            entries = listOf(Entry(1, 11, Kind.Steps, 1122.0)),
            readings = listOf(
                StepReading(11, StepSource.Phone, 100, 4),
                StepReading(12, StepSource.Phone, 120, 5),
                StepReading(12, StepSource.HealthConnect, 130, 2),
            ),
            foods = emptyList(), preferences = Preferences(stepSource = StepSource.HealthConnect)
        )
        val lines = ByteArrayOutputStream().also(data::csv).toString().trim().lines().drop(1)
        assertEquals(2, lines.size)
        assertEquals(listOf("1122", "130"), lines.map { it.split(",")[5] })
        assertTrue(lines.all { it.split(",").size == 16 })
    }

    @Test fun unitChangesRoundTripWithoutChangingHistory() {
        val prefs = Preferences(useMiles = true, usePounds = true, useOunces = true)
        assertEquals(63.0, prefs.kg(prefs.weight(63.0)), .00001)
        assertEquals(16.0, prefs.distance(prefs.km(16.0)), .00001)
        assertEquals(8.0, prefs.volume(prefs.glass), .00001)
    }
}
