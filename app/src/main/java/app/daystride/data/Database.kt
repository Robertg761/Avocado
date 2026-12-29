package app.daystride.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.serialization.json.Json

class Converters {
    @TypeConverter fun foodToString(item: Food?): String? = item?.let { Json.encodeToString(it) }
    @TypeConverter fun stringToFood(data: String?): Food? = data?.let { Json.decodeFromString<Food>(it) }
    @TypeConverter fun profileToString(profile: DietProfile?): String? = profile?.let { Json.encodeToString(it) }
    @TypeConverter fun stringToProfile(data: String?): DietProfile? = data?.let { Json.decodeFromString<DietProfile>(it) }
}

@Dao
abstract class JournalDao {
    @Query("SELECT * FROM entries WHERE day BETWEEN :start AND :end ORDER BY day DESC, minute DESC, id DESC")
    abstract fun entries(start: Long, end: Long): Flow<List<Entry>>

    @Query("SELECT * FROM entries WHERE kind = 'Weight' AND day <= :end ORDER BY day DESC, minute DESC, id DESC LIMIT 1")
    abstract fun weight(end: Long): Flow<Entry?>

    @Query("SELECT * FROM steps WHERE day BETWEEN :start AND :end")
    abstract fun steps(start: Long, end: Long): Flow<List<StepReading>>

    @Query("SELECT * FROM entries WHERE day = :day AND kind IN ('Food', 'Water', 'Steps')")
    abstract suspend fun summaryEntries(day: Long): List<Entry>

    @Query("SELECT * FROM steps WHERE day = :day")
    abstract suspend fun summaryReadings(day: Long): List<StepReading>

    @Transaction
    open suspend fun summary(day: Long): Timeline {
        val preferences = current() ?: Preferences()
        if (preferences.privateScreen) return Timeline(preferences, emptyMap(), emptyList())
        return timelineOf(preferences, summaryEntries(day), summaryReadings(day), emptyList(), null)
    }

    @Query("SELECT * FROM foods ORDER BY lastUsed DESC")
    abstract fun saved(): Flow<List<SavedFood>>

    @Query("SELECT * FROM preferences WHERE id = 1")
    abstract fun preferences(): Flow<Preferences?>

    @Query("SELECT * FROM preferences WHERE id = 1")
    abstract suspend fun current(): Preferences?

    @Query("SELECT * FROM foods WHERE `key` = :key")
    abstract suspend fun findFood(key: String): SavedFood?

    @Query("SELECT * FROM steps WHERE day = :day AND source = :source")
    abstract suspend fun reading(day: Long, source: StepSource): StepReading?

    @Query("SELECT * FROM counter LIMIT 1") abstract suspend fun cursor(): CounterSample?
    @Query("DELETE FROM counter") abstract suspend fun resetCounter()
    @Upsert abstract suspend fun store(sample: CounterSample)

    @Transaction
    open suspend fun record(sample: CounterSample) {
        if (current()?.stepSource != StepSource.Phone) return
        val delta = sample.increment(cursor())
        if (delta > 0) {
            val count = reading(sample.day, StepSource.Phone)?.total ?: 0
            store(StepReading(sample.day, StepSource.Phone, (count.toLong() + delta).coerceAtMost(999999).toInt(), sample.timestamp))
        }
        store(sample)
    }

    @Query("DELETE FROM steps WHERE source = 'HealthConnect' AND day BETWEEN :start AND :end")
    abstract suspend fun clearHealth(start: Long, end: Long)
    @Transaction
    open suspend fun replaceHealthDays(start: Long, end: Long, rows: List<StepReading>) {
        if (current()?.stepSource != StepSource.HealthConnect) return
        clearHealth(start, end)
        rows.forEach { store(it) }
    }

    @Upsert abstract suspend fun store(reading: StepReading)
    @Upsert abstract suspend fun store(settings: Preferences)
    @Upsert abstract suspend fun store(saved: SavedFood)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insert(entry: Entry): Long
    @Delete abstract suspend fun delete(entry: Entry)
    @Delete abstract suspend fun delete(food: SavedFood)

    @Query("DELETE FROM entries WHERE kind = 'Steps' AND day = :day AND id != :except")
    abstract suspend fun clearOtherTotals(day: Long, except: Long)

    @Transaction
    open suspend fun save(entry: Entry): Long {
        require(entry.valid())
        if (entry.kind == Kind.Steps) clearOtherTotals(entry.day, entry.id)
        entry.food?.let {
            store(SavedFood(it.key, it, entry.amount, findFood(it.key)?.pinned == true))
        }
        return insert(entry)
    }

    @Transaction
    open suspend fun togglePin(food: Food) {
        val existing = findFood(food.key) ?: SavedFood(food.key, food, food.suggested, lastUsed = 0)
        if (existing.pinned && existing.lastUsed == 0L) delete(existing)
        else store(existing.copy(pinned = !existing.pinned))
    }

    @Transaction
    open suspend fun change(block: (Preferences) -> Preferences) {
        val before = current() ?: Preferences()
        val next = block(before)
        if (next.stepSource != before.stepSource) resetCounter()
        require(next.valid())
        store(next)
    }

    @Query("SELECT * FROM entries ORDER BY day ASC, minute ASC, id ASC")
    abstract suspend fun allEntries(): List<Entry>
    @Query("SELECT * FROM foods")
    abstract suspend fun allFoods(): List<SavedFood>
    @Query("SELECT * FROM steps")
    abstract suspend fun allSteps(): List<StepReading>

    @Query("DELETE FROM entries") abstract suspend fun clearEntries()
    @Query("DELETE FROM foods") abstract suspend fun clearFoods()
    @Query("DELETE FROM steps") abstract suspend fun clearSteps()
    @Query("DELETE FROM preferences") abstract suspend fun clearPreferences()

    @Transaction
    open suspend fun clear() {
        clearEntries()
        clearFoods()
        clearSteps()
        clearPreferences()
        resetCounter()
    }

    @Transaction
    open suspend fun backup() = Backup(
        entries = allEntries(), foods = allFoods(), readings = allSteps(),
        preferences = current() ?: Preferences(),
    )

    @Transaction
    open suspend fun restore(backup: Backup) {
        require(backup.valid())
        clear()
        backup.entries.forEach { insert(it) }
        backup.foods.forEach { store(it) }
        backup.readings.forEach { store(it) }
        // Background work and device access need fresh, explicit consent on this installation.
        store(backup.preferences.copy(stepSource = StepSource.Manual, dailyReminder = null))
    }
}

@Database(
    entities = [Entry::class, SavedFood::class, StepReading::class, Preferences::class, CounterSample::class],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
@TypeConverters(Converters::class)
abstract class JournalDatabase : RoomDatabase() {
    abstract fun journal(): JournalDao
    companion object {
        @Volatile private var instance: JournalDatabase? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, JournalDatabase::class.java, "daystride.db"
            ).build().also { instance = it }
        }
    }
}

fun JournalDao.timeline(date: Long): Flow<Timeline> {
    // Read enough history for the longest range and a comparison period, plus the current week.
    val start = date - 185
    val end = date + 7
    return combine(preferences(), entries(start, end), steps(start, end), saved(), weight(date)) {
            prefs, entries, readings, saved, weight ->
        timelineOf(prefs ?: Preferences(), entries, readings, saved, weight)
    }
}
