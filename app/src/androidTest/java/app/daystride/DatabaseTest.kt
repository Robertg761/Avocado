package app.daystride

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.daystride.data.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseTest {
    private lateinit var db: JournalDatabase
    private lateinit var dao: JournalDao

    @Before fun setup() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), JournalDatabase::class.java).build()
        dao = db.journal()
    }

    @After fun close() { db.close() }

    @Test fun editingFoodAndRestoringDoesNotRewriteOtherDays() = runBlocking {
        val first = Food("Sample", 320.0, protein = 15.0, barcode = "3017620422003")
        val id = dao.save(Entry(day = 2, kind = Kind.Food, amount = 50.0, food = first))
        dao.togglePin(first)
        val newer = first.copy(kcal = 500.0)
        dao.save(Entry(day = 3, kind = Kind.Food, amount = 200.0, food = newer))
        assertTrue(dao.findFood(newer.key)!!.pinned)
        assertEquals(160, dao.timeline(2).first()[2].kcal)
        dao.change { it.copy(stepSource = StepSource.HealthConnect, dailyReminder = 345, appearance = Appearance.Dark) }
        val backup = dao.backup()
        assertTrue(runCatching { dao.restore(backup.copy(format = "unsupported version")) }.isFailure)
        assertEquals(2, dao.allEntries().size)
        dao.clear()
        assertTrue(dao.allEntries().isEmpty())
        dao.restore(backup)
        val restored = dao.timeline(3).first()
        assertEquals(160, restored[2].kcal)
        assertEquals(1000, restored[3].kcal)
        assertEquals(Appearance.Dark, restored.preferences.appearance)
        assertEquals(StepSource.Manual, restored.preferences.stepSource)
        assertNull(restored.preferences.dailyReminder)
        assertEquals(id, restored[2].entries.single().id)
    }

    @Test fun sensorSurvivesRecreationAndSwitchingSources() = runBlocking {
        dao.change { it.copy(stepSource = StepSource.Phone) }
        val a = CounterSample(day = 1, boot = 4, timestamp = 234, value = 1000)
        dao.record(a)
        dao.record(a.copy(value = 1301))
        dao.record(a.copy(value = 1301))
        dao.record(a.copy(value = 1303, day = 2))
        assertEquals(301, dao.timeline(2).first()[1].steps)
        assertEquals(2, dao.timeline(2).first()[2].steps)
        dao.change { it.copy(stepSource = StepSource.HealthConnect) }
        dao.record(a.copy(value = 1403, day = 2))
        dao.replaceHealthDays(1, 2, listOf(StepReading(2, StepSource.HealthConnect, 74, 4521)))
        assertEquals(74, dao.timeline(2).first()[2].steps)
        dao.save(Entry(day = 2, kind = Kind.Steps, amount = 55.0))
        dao.save(Entry(day = 2, kind = Kind.Steps, amount = 15.0))
        val log = dao.timeline(2).first()
        assertEquals(15, log[2].steps)
        dao.delete(log[2].entries.single())
        assertEquals(74, dao.timeline(2).first()[2].steps)
        dao.change { it.copy(stepSource = StepSource.Phone) }
        dao.record(a.copy(value = 1888, day = 2))
        assertEquals(2, dao.timeline(2).first()[2].steps)
    }
}
