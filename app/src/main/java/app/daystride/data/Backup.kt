package app.daystride.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.Required
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

private val dates = LocalDate.of(1900, 1, 1).toEpochDay()..LocalDate.of(2200, 12, 31).toEpochDay()

fun Food.valid(): Boolean =
    name.isNotBlank() && name.length <= 300 && brand.length <= 200 &&
        kcal in 0.0..99999.0 && reference in 0.01..100000.0 &&
        listOf(protein, carbs, fat, fiber).all { it == null || it in 0.0..10000.0 } &&
        (barcode == null || barcode.matches(Regex("[0-9]{8,14}"))) &&
        portions.size <= 100 && portions.all { it.size in 0.001..100000.0 && it.label.length in 1..200 }

fun Food.validAmount(amount: Double) =
    amount in 0.001..100000.0 && calories(amount) in 0.0..99999.0 &&
        listOfNotNull(protein, fat, carbs, fiber).all { it * scale(amount) <= 100000.0 }

fun Entry.valid() = id in 0 until Long.MAX_VALUE && day in dates && minute in 0..1439 &&
    label.length <= 180 && note.length <= 5000 && (kind == Kind.Food) == (food != null) &&
    (distanceKm == null || distanceKm in 0.0..9999.0) && (workoutKcal == null || workoutKcal in 0..99999) &&
    when (kind) {
        Kind.Food -> food != null && food.valid() && food.validAmount(amount)
        Kind.Sleep -> amount in 1.0..1440.0
        Kind.Workout -> amount in 1.0..1440.0 && label.isNotBlank()
        Kind.Water -> amount in 1.0..20000.0
        Kind.Weight -> amount in 0.1..1500.0
        Kind.Steps -> amount in 0.0..999999.0 && amount % 1.0 == 0.0
        Kind.Journal -> amount in 1.0..5.0 && amount % 1.0 == 0.0
    }

fun Preferences.valid() = id == 1 && accent in 0..0xFFFFFF && calories in 1..99999 && protein in 1..9999 &&
    carbs in 1..9999 && fat in 1..9999 && water in 1..30000 && steps in 1..999999 &&
    activity in 1..1440 && sleep in 1..1440 && (weightGoalKg == null || weightGoalKg in 0.1..1500.0) &&
    (dailyReminder == null || dailyReminder in 0..1439) && (profile == null || profile.valid())

@Serializable
data class Backup(
    @Required val format: String = "app.daystride/journal/1",
    val entries: List<Entry>,
    val foods: List<SavedFood>,
    val readings: List<StepReading>,
    val preferences: Preferences,
) {
    fun valid() = format == "app.daystride/journal/1" && preferences.valid() &&
        entries.all { it.id > 0 && it.valid() } && entries.distinctBy { it.id }.size == entries.size &&
        entries.filter { it.kind == Kind.Steps }.let { steps -> steps.distinctBy { it.day }.size == steps.size } &&
        foods.all { it.key == it.food.key && it.food.valid() && it.food.validAmount(it.amount) } &&
        foods.distinctBy { it.key }.size == foods.size &&
        readings.all { it.day in dates && it.total in 0..999999 && it.source != StepSource.Manual } &&
        readings.distinctBy { it.day to it.source }.size == readings.size

    fun writeTo(stream: OutputStream) {
        require(valid())
        stream.bufferedWriter().use { it.write(codec.encodeToString(this)) }
    }

    fun csv(stream: OutputStream) {
        stream.bufferedWriter().use { out ->
            out.appendLine("date,time,type,name,meal,amount,unit,kcal,protein_g,carbs_g,fat_g,fiber_g,workout_kcal,distance_km,note,source")
            entries.forEach { e ->
                val f = e.food
                val unit = when (e.kind) {
                    Kind.Food -> f?.unit?.symbol
                    Kind.Workout, Kind.Sleep -> "min"
                    Kind.Water -> "ml"
                    Kind.Weight -> "kg"
                    Kind.Journal -> "mood/5"
                    Kind.Steps -> "steps"
                }
                val values = listOf(
                    LocalDate.ofEpochDay(e.day), LocalTime.ofSecondOfDay(e.minute * 60L), e.kind,
                    f?.name ?: e.label, f?.let { e.meal }, e.amount, unit, f?.let { e.calories },
                    f?.protein?.times(e.multiplier), f?.carbs?.times(e.multiplier), f?.fat?.times(e.multiplier),
                    f?.fiber?.times(e.multiplier), e.workoutKcal, e.distanceKm, e.note, f?.source ?: "Manual",
                )
                out.appendLine(values.joinToString(",") { csvField(it) })
            }
            // Manual corrections were already written above. Keep every raw reading in JSON only.
            val manual = entries.filter { it.kind == Kind.Steps }
            val steps = timelineOf(preferences, manual, readings, emptyList(), null)
            steps.days.toSortedMap().values.forEach { day ->
                val reading = day.reading
                if (day.manualSteps == null && reading != null) {
                    out.appendLine("${LocalDate.ofEpochDay(day.date)},,Steps,,,${day.steps},steps,,,,,,,,,${reading.source}")
                }
            }
        }
    }

    companion object {
        private val codec = Json { encodeDefaults = true }
        fun read(stream: InputStream): Backup {
            val data = stream.bufferedReader().use { input ->
                val result = StringBuilder()
                val buffer = CharArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count == -1) break
                    require(result.length + count <= 32 * 1024 * 1024) { "Backup is larger than 32 MiB" }
                    result.append(buffer, 0, count)
                }
                result.toString()
            }
            return codec.decodeFromString<Backup>(data).also { require(it.valid()) }
        }

        private fun csvField(value: Any?): String {
            if (value == null) return ""
            if (value is Double) return "%.3f".format(Locale.ROOT, value).trimEnd('0').trimEnd('.')
            val text = value.toString()
            // Untrusted product names and notes must stay text when opened in a spreadsheet.
            val escaped = if (text.trimStart().firstOrNull() in listOf('=', '+', '-', '@')) "'$text" else text
            return "\"" + escaped.replace("\"", "\"\"") + "\""
        }
    }
}
