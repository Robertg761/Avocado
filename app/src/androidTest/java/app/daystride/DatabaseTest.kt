package app.daystride

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import android.content.Context
import android.widget.FrameLayout
import android.widget.TextView
import android.view.View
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

    @Test fun widgetUsesDailyTotalsAndClearsRecycledValuesForPrivacy() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        dao.save(Entry(day = 2, kind = Kind.Water, amount = 500.0))
        dao.save(Entry(day = 1, kind = Kind.Water, amount = 250.0))
        dao.save(Entry(day = 2, kind = Kind.Food, amount = 50.0, food = Food("Sample", 120.0)))
        dao.save(Entry(day = 2, kind = Kind.Steps, amount = 4567.0))
        val snapshot = dao.summary(2)
        dao.change { it.copy(privateScreen = true) }
        val private = dao.summary(2)
        assertTrue(private.days.isEmpty())
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val root = DailyWidget.views(context, snapshot, 2).apply(context, FrameLayout(context))
            fun value(id: Int) = root.findViewById<TextView>(id).text.toString()
            assertEquals("1,940", value(R.id.widget_kcal))
            assertEquals("500", value(R.id.widget_water))
            assertEquals("4,567", value(R.id.widget_steps))
            DailyWidget.views(context, private, 2).reapply(context, root)
            assertEquals(View.GONE, root.findViewById<View>(R.id.widget_totals).visibility)
            assertEquals("", value(R.id.widget_kcal))
            assertEquals("", value(R.id.widget_steps))
            assertEquals("", value(R.id.widget_water))
        }
    }

    @Test fun editingFoodAndRestoringDoesNotRewriteOtherDays() = runBlocking {
        val first = Food("Sample", 320.0, protein = 15.0, barcode = "3017620422003")
        val id = dao.save(Entry(day = 2, kind = Kind.Food, amount = 50.0, food = first))
        dao.togglePin(first)
        val newer = first.copy(kcal = 500.0)
        dao.save(Entry(day = 3, kind = Kind.Food, amount = 200.0, food = newer))
        assertTrue(dao.findFood(newer.key)!!.pinned)
        assertEquals(160, dao.timeline(2).first()[2].kcal)
        val profile = DietProfile(35, Sex.Female, 170.0, 70.0, ActivityLevel.Active, WeightGoal.Maintain)
        dao.change { it.copy(stepSource = StepSource.HealthConnect, dailyReminder = 345, appearance = Appearance.Dark, profile = profile) }
        val backup = dao.backup()
        assertTrue(runCatching { dao.restore(backup.copy(format = "unsupported version")) }.isFailure)
        assertEquals(2, dao.allEntries().size)
        dao.clear()
        assertTrue(dao.allEntries().isEmpty())
        assertNull(dao.current())
        dao.restore(backup)
        val restored = dao.timeline(3).first()
        assertEquals(160, restored[2].kcal)
        assertEquals(1000, restored[3].kcal)
        assertEquals(Appearance.Dark, restored.preferences.appearance)
        assertEquals(profile, restored.preferences.profile)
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

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), JournalDatabase::class.java)

    @Test fun upgradingPreservesTheJournalAndRequiresAProfileEvenAfterDismissingTheTip() = runBlocking {
        val name = "profile-migration.db"
        helper.createDatabase(name, 1).use {
            it.execSQL("""INSERT INTO preferences VALUES
                (1,2175,120,250,70,2000,8000,30,480,NULL,1,0,0,'Dark',12345,'Manual',0,1,NULL,1,1)""")
            it.execSQL("INSERT INTO entries VALUES (1,42,'Water',250,720,'Lunch',NULL,'',NULL,NULL,'')")
        }
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.databaseBuilder(context, JournalDatabase::class.java, name).build()
        helper.closeWhenFinished(db)
        val migrated = db.journal().timeline(42).first()
        with(migrated.preferences) {
            assertNull(profile)
            assertTrue(welcomeDismissed && privateScreen && usePounds)
            assertEquals(Appearance.Dark, appearance)
            assertEquals(2175, calories)
            assertEquals(120, protein)
        }
        assertEquals(250.0, migrated[42].water, 0.0)
    }
}
