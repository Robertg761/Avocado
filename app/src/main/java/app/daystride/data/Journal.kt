package app.daystride.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import kotlin.math.roundToInt

@Serializable
enum class Meal {
    Breakfast, Lunch, Dinner, Snacks;

    companion object {
        fun now(hour: Int = LocalTime.now().hour) = when (hour) {
            in 5..10 -> Breakfast
            in 11..15 -> Lunch
            in 16..20 -> Dinner
            else -> Snacks
        }
    }
}

@Serializable
enum class Source { USDA, OpenFoodFacts, Custom, Recipe }
@Serializable
enum class Measure(val symbol: String) { Grams("g"), Milliliters("ml"), Servings("serving") }
@Serializable
data class Portion(val label: String, val size: Double)

/** All nutrient values are for [reference] units. A missing macro is distinct from a measured zero. */
@Serializable
data class Food(
    val name: String,
    val kcal: Double,
    val protein: Double? = null,
    val carbs: Double? = null,
    val fat: Double? = null,
    val fiber: Double? = null,
    val reference: Double = 100.0,
    val unit: Measure = Measure.Grams,
    val portions: List<Portion> = emptyList(),
    val source: Source = Source.Custom,
    val barcode: String? = null,
    val brand: String = "",
    val fdcId: Int? = null,
) {
    val key: String get() = when {
        barcode != null -> "code:$barcode"
        fdcId != null -> "usda:$fdcId"
        else -> "$source:${name.trim().lowercase(Locale.ROOT)}"
    }
    val suggested get() = portions.firstOrNull()?.size ?: reference
    fun scale(amount: Double) = amount / reference
    fun calories(amount: Double) = kcal * scale(amount)
}

@Serializable
@Entity(tableName = "foods")
data class SavedFood(
    @PrimaryKey val key: String,
    val food: Food,
    val amount: Double,
    val pinned: Boolean = false,
    val lastUsed: Long = System.currentTimeMillis(),
)

@Serializable
enum class Kind { Food, Workout, Water, Sleep, Weight, Steps, Journal }

/**
 * Amount uses food units, workout/sleep minutes, ml, kg or a manual daily step total.
 * The nutrition snapshot is kept with the entry so editing a saved food never rewrites history.
 */
@Serializable
@Entity(tableName = "entries", indices = [Index("day"), Index(value = ["kind", "day"])])
data class Entry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    val kind: Kind,
    val amount: Double,
    val minute: Int = LocalTime.now().toSecondOfDay() / 60,
    val meal: Meal = Meal.Snacks,
    val food: Food? = null,
    val label: String = "",
    val workoutKcal: Int? = null,
    val distanceKm: Double? = null,
    val note: String = "",
) {
    val calories get() = food?.calories(amount) ?: 0.0
    val multiplier get() = food?.scale(amount) ?: 0.0
}

@Serializable
enum class StepSource(val label: String) { Manual("Manual"), Phone("Phone sensor"), HealthConnect("Health Connect") }

@Serializable
@Entity(tableName = "steps", primaryKeys = ["day", "source"])
data class StepReading(val day: Long, val source: StepSource, val total: Int, val updated: Long)

@Serializable
enum class Appearance { System, Light, Dark }

const val DUSK = 0x644CBF

@Serializable
@Entity(tableName = "preferences")
data class Preferences(
    @PrimaryKey val id: Int = 1,
    val calories: Int = 2000,
    val protein: Int = 100,
    val carbs: Int = 250,
    val fat: Int = 70,
    val water: Int = 2000,
    val steps: Int = 8000,
    val activity: Int = 30,
    val sleep: Int = 480,
    val weightGoalKg: Double? = null,
    val usePounds: Boolean = false,
    val useMiles: Boolean = false,
    val useOunces: Boolean = false,
    val appearance: Appearance = Appearance.System,
    val accent: Int = DUSK,
    val stepSource: StepSource = StepSource.Manual,
    val autoUpdate: Boolean = true,
    val previews: Boolean = true,
    val dailyReminder: Int? = null,
    val welcomeDismissed: Boolean = false,
    val privateScreen: Boolean = false,
    val profile: DietProfile? = null,
) {
    val weightUnit get() = if (usePounds) "lb" else "kg"
    val waterUnit get() = if (useOunces) "fl oz" else "ml"
    val distanceUnit get() = if (useMiles) "mi" else "km"
    val glass get() = if (useOunces) 8 * ML_PER_OUNCE else 250.0
    fun weight(kg: Double) = if (usePounds) kg * POUNDS_PER_KG else kg
    fun kg(display: Double) = if (usePounds) display / POUNDS_PER_KG else display
    fun volume(ml: Double) = if (useOunces) ml / ML_PER_OUNCE else ml
    fun ml(display: Double) = if (useOunces) display * ML_PER_OUNCE else display
    fun distance(km: Double) = if (useMiles) km / KM_PER_MILE else km
    fun km(display: Double) = if (useMiles) display * KM_PER_MILE else display
}

const val POUNDS_PER_KG = 2.2046226218487757
const val ML_PER_OUNCE = 29.5735295625
const val KM_PER_MILE = 1.609344
fun today() = LocalDate.now().toEpochDay()

/** A single source wins each day. A user's correction takes priority over any device. */
data class Day(val date: Long, val entries: List<Entry>, val reading: StepReading?) {
    val foods = entries.filter { it.kind == Kind.Food }
    val workouts = entries.filter { it.kind == Kind.Workout }
    val kcal = foods.sumOf { it.calories }.roundToInt()
    val protein = foods.sumOf { (it.food?.protein ?: 0.0) * it.multiplier }
    val carbs = foods.sumOf { (it.food?.carbs ?: 0.0) * it.multiplier }
    val fat = foods.sumOf { (it.food?.fat ?: 0.0) * it.multiplier }
    val fiber = foods.sumOf { (it.food?.fiber ?: 0.0) * it.multiplier }
    val missingMacros = foods.any { it.food?.run { protein == null || carbs == null || fat == null } != false }
    val water = entries.filter { it.kind == Kind.Water }.sumOf { it.amount }
    val active = workouts.sumOf { it.amount }.roundToInt()
    val burned = workouts.sumOf { it.workoutKcal ?: 0 }
    val distance = workouts.sumOf { it.distanceKm ?: 0.0 }
    val sleep = entries.filter { it.kind == Kind.Sleep }.sumOf { it.amount }.roundToInt()
    val weight = entries.firstOrNull { it.kind == Kind.Weight }
    val manualSteps = entries.firstOrNull { it.kind == Kind.Steps }
    val steps = manualSteps?.amount?.toInt() ?: reading?.total ?: 0
    val hasData get() = entries.isNotEmpty() || steps > 0
}

data class Timeline(
    val preferences: Preferences,
    val days: Map<Long, Day>,
    val saved: List<SavedFood>,
    val lastWeight: Entry? = null,
) {
    operator fun get(date: Long) = days[date] ?: Day(date, emptyList(), null)
    fun range(end: Long, count: Int) = (end - count + 1..end).map { this[it] }
}

fun timelineOf(
    prefs: Preferences, entries: List<Entry>, readings: List<StepReading>, saved: List<SavedFood>, weight: Entry?,
): Timeline {
    val logged = entries.groupBy { it.day }
    val automatic = readings.groupBy { it.day }.mapValues { (_, records) ->
        records.firstOrNull { it.source == prefs.stepSource } ?: records.maxBy { it.updated }
    }
    val days = (logged.keys + automatic.keys).associateWith { Day(it, logged[it].orEmpty(), automatic[it]) }
    return Timeline(prefs, days, saved, weight)
}
