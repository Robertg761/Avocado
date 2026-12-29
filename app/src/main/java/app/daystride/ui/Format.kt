package app.daystride.ui

import app.daystride.data.*
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

fun Int.grouped() = String.format(Locale.US, "%,d", this)
fun Double.short(places: Int = 1): String = BigDecimal.valueOf(this)
    .setScale(places, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
fun String.number(): Double? = trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
fun Int.duration(): String = when {
    this == 0 -> "0 min"
    this < 60 -> "$this min"
    this % 60 == 0 -> "${this / 60}h"
    else -> "${this / 60}h ${this % 60}m"
}
fun Int.asTime() = LocalTime.ofSecondOfDay(this * 60L).format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))
fun Long.dateString(pattern: String = "EEE, MMM d") =
    LocalDate.ofEpochDay(this).format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH))
fun Long.dayName(now: Long = today()) = when (this) {
    now -> "Today"
    now - 1 -> "Yesterday"
    else -> dateString("MMM d")
}
fun Preferences.waterLabel(amount: Double): String {
    val value = volume(amount)
    return if (useOunces) "${value.short()} fl oz" else "${value.roundToInt().grouped()} ml"
}
fun Food.amountLabel(amount: Double): String = when (unit) {
    Measure.Servings -> "${amount.short(2)} ${if (amount == 1.0) "serving" else "servings"}"
    else -> "${amount.short(2)} ${unit.symbol}"
}
fun Food.portionLabel(amount: Double): String {
    val portion = portions.firstOrNull { it.size == amount }
    return if (portion == null) amountLabel(amount) else "${portion.label.replaceFirstChar { it.uppercase() }} · ${amountLabel(amount)}"
}
fun Entry.displayName(p: Preferences): String = when (kind) {
    Kind.Food -> food!!.name
    Kind.Workout -> label
    Kind.Sleep -> "Sleep"
    Kind.Weight -> "Weight"
    Kind.Water -> "Water"
    Kind.Steps -> "Step total"
    Kind.Journal -> moodLabels[amount.toInt() - 1]
}
fun Entry.displayValue(p: Preferences): String = when (kind) {
    Kind.Food -> "${calories.roundToInt().grouped()} kcal"
    Kind.Workout, Kind.Sleep -> amount.toInt().duration()
    Kind.Weight -> "${p.weight(amount).short(2)} ${p.weightUnit}"
    Kind.Water -> p.waterLabel(amount)
    Kind.Steps -> amount.toInt().grouped()
    Kind.Journal -> "Check-in"
}
val moodLabels = listOf("Rough", "Low", "Okay", "Good", "Great")
