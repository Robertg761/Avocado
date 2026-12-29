package app.daystride.ui

import android.app.TimePickerDialog
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import app.daystride.*
import app.daystride.R
import app.daystride.data.*
import java.time.LocalTime
import kotlin.math.roundToInt

@Composable
fun TimeRow(value: Int, title: String = "Time", onTime: (Int) -> Unit) {
    val context = LocalContext.current
    SurfaceCard {
        InfoRow(R.drawable.ic_clock, title, value = value.asTime()) {
            TimePickerDialog(context, { _, hour, minute -> onTime(hour * 60 + minute) }, value / 60, value % 60,
                android.text.format.DateFormat.is24HourFormat(context)).show()
        }
    }
}

@Composable
fun EditPage(model: JournalModel, state: Loaded, page: Page.Edit) {
    val p = state.prefs
    val kind = page.kind
    val old = page.previous ?: if (kind == Kind.Steps) state.day.manualSteps else null
    var delete by remember { mutableStateOf(false) }
    var minute by rememberSaveable { mutableIntStateOf(old?.minute ?: LocalTime.now().toSecondOfDay() / 60) }
    var amount by rememberSaveable {
        mutableStateOf(when (kind) {
            Kind.Water -> p.volume(old?.amount ?: p.glass).short(2)
            Kind.Weight -> old?.let { p.weight(it.amount).short(2) }.orEmpty()
            Kind.Workout -> (old?.amount?.toInt() ?: page.duration)?.toString().orEmpty()
            Kind.Steps -> old?.amount?.toInt()?.toString().orEmpty()
            Kind.Sleep -> old?.let { (it.amount.toInt() / 60).toString() }.orEmpty()
            Kind.Journal -> (old?.amount?.toInt() ?: 3).toString()
            else -> ""
        })
    }
    var minutes by rememberSaveable { mutableStateOf((old?.amount?.toInt()?.rem(60) ?: 0).toString()) }
    var workout by rememberSaveable {
        mutableStateOf(old?.label?.takeIf { it in exercises.keys } ?: if (old != null) "Other" else page.activity ?: "Walking")
    }
    var custom by rememberSaveable { mutableStateOf(old?.label.orEmpty()) }
    var kcal by rememberSaveable { mutableStateOf(old?.workoutKcal?.toString().orEmpty()) }
    var distance by rememberSaveable { mutableStateOf(old?.distanceKm?.let { p.distance(it).short(3) }.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(old?.note.orEmpty()) }
    val converted = amount.number() ?: 0.0
    val value = when (kind) {
        Kind.Water -> p.ml(converted)
        Kind.Weight -> p.kg(converted)
        Kind.Sleep -> converted * 60 + (minutes.toIntOrNull() ?: 0)
        else -> converted
    }
    val past = state.day.entries.filter { it.kind == kind && it.id != old?.id }
    val entry = Entry(
        id = old?.id ?: 0, day = old?.day ?: state.date, kind = kind, amount = value,
        label = if (kind != Kind.Workout) "" else if (workout == "Other") custom.trim() else workout,
        minute = minute, workoutKcal = kcal.toIntOrNull(), distanceKm = distance.number()?.let(p::km), note = note.trim(),
    )
    val valid = entry.valid() && when (kind) {
        Kind.Workout -> (kcal.isBlank() || kcal.toIntOrNull() != null) && (distance.isBlank() || distance.number() != null)
        Kind.Sleep -> (minutes.ifEmpty { "0" }.toIntOrNull() ?: 60) in 0..59 && past.sumOf { it.amount } + value <= 1440
        Kind.Steps -> amount.isNotBlank()
        else -> true
    }
    val noun = if (kind == Kind.Journal) "check-in" else kind.name.lowercase()
    val heading = when {
        old != null -> "Edit $noun"
        kind == Kind.Journal -> "Daily check-in"
        kind == Kind.Steps -> "Set daily steps"
        else -> "Log $noun"
    }
    Frame(heading, model::back, action = {
        if (old != null) RoundButton(R.drawable.ic_trash_2, "Delete entry", tint = colors.danger) { delete = true }
    }, footer = {
        ActionButton(if (old == null) "Save $noun" else "Save changes", icon = R.drawable.ic_check,
            enabled = valid && !model.saving) { model.save(entry) }
    }) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            BadgeIcon(kind.icon(), kind.tint(), 40.dp)
            Text(state.date.dateString("EEEE, MMMM d"), style = strong)
        }
        when (kind) {
            Kind.Workout -> {
                ExerciseChoice(workout) { workout = it }
                if (workout == "Other") TextFieldBox(custom, "Activity name") { custom = it }
                NumberBox(amount, "Duration", suffix = "min", whole = true) { amount = it }
                if (page.duration == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15, 30, 45, 60).forEach { n ->
                            Chip("$n min", amount == n.toString(), modifier = Modifier.weight(1f)) { amount = n.toString() }
                        }
                    }
                }
                Text("Optional details", style = strong)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberBox(distance, "Distance", Modifier.weight(1f), p.distanceUnit) { distance = it }
                    NumberBox(kcal, "Burned", Modifier.weight(1f), "kcal", whole = true) { kcal = it }
                }
                Hint("Use the calorie estimate from your watch or equipment, or leave it blank.")
            }
            Kind.Water -> {
                SurfaceCard {
                    Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("${p.waterLabel(state.day.water)} so far", style = section)
                        Track(state.day.water.toFloat() / p.water, colors.blue)
                        Hint("Goal · ${p.waterLabel(p.water.toDouble())}")
                    }
                }
                NumberBox(amount, "Drink size", suffix = p.waterUnit) { amount = it }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    (if (p.useOunces) listOf(8, 12, 16, 24) else listOf(150, 250, 330, 500)).forEach { n ->
                        Chip("$n ${p.waterUnit}", amount == n.toString()) { amount = n.toString() }
                    }
                }
            }
            Kind.Weight -> {
                state.timeline.lastWeight?.let { last ->
                    if (old == null) Notice("Last entry · ${last.displayValue(p)} on ${last.day.dateString()}", R.drawable.ic_history)
                }
                NumberBox(amount, "Weight", suffix = p.weightUnit) { amount = it }
                p.weightGoalKg?.let { Hint("Personal goal · ${p.weight(it).short(2)} ${p.weightUnit}") }
            }
            Kind.Steps -> {
                NumberBox(amount, "Daily step total", suffix = "steps", whole = true) { amount = it }
                Notice("This replaces the displayed total for this date. Delete the manual entry to use device totals again.")
            }
            Kind.Sleep -> {
                Text("How long did you sleep?", style = section)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberBox(amount, "Hours", Modifier.weight(1f), "h", whole = true) { amount = it }
                    NumberBox(minutes, "Minutes", Modifier.weight(1f), "min", whole = true) { minutes = it }
                }
                Hint("Use the day you woke up. You can log naps as separate entries.")
            }
            Kind.Journal -> {
                Text("How are you feeling?", style = section)
                val icons = listOf(R.drawable.ic_angry, R.drawable.ic_frown, R.drawable.ic_meh, R.drawable.ic_smile, R.drawable.ic_laugh)
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    moodLabels.forEachIndexed { index, mood ->
                        val selected = amount == (index + 1).toString()
                        val tint = if (selected) colors.onPrimary else colors.muted
                        Column(
                            Modifier.weight(1f).clip(controlShape).background(if (selected) colors.primary else colors.card)
                                .semantics { this.selected = selected }.clickable { amount = (index + 1).toString() }.padding(vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Glyph(icons[index], tint, 25.dp)
                            Text(mood, style = small, color = tint)
                        }
                    }
                }
            }
            Kind.Food -> Unit
        }
        if (!valid && (amount.isNotBlank() || minutes != "0")) {
            Hint(when (kind) {
                Kind.Sleep -> "Use 0–59 minutes and up to 24 hours of sleep per day."
                Kind.Workout -> "Enter the activity, 1–1,440 minutes, and check any optional values."
                Kind.Steps -> "Enter a total from 0 to 999,999."
                else -> "Check this value and its unit."
            }, color = colors.danger)
        }
        if (kind != Kind.Steps) TimeRow(minute, if (kind == Kind.Sleep) "Wake time" else "Time") { minute = it }
        if (kind in listOf(Kind.Workout, Kind.Journal, Kind.Weight, Kind.Sleep)) {
            TextFieldBox(note, if (kind == Kind.Workout) "Notes, sets or reps (optional)" else "Notes (optional)",
                multiline = true, maxLength = 5000) { note = it }
        }
        if (past.isNotEmpty() && old == null) {
            SectionTitle("Earlier this day")
            EntryList(model, state, past)
        }
    }
    if (delete && old != null) DeleteEntry(model, old) { delete = false }
}
