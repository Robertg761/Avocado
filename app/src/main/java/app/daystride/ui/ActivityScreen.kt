package app.daystride.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.daystride.*
import app.daystride.R
import app.daystride.data.*
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

val exercises = linkedMapOf(
    "Walking" to R.drawable.ic_footprints, "Running" to R.drawable.ic_activity, "Strength" to R.drawable.ic_dumbbell,
    "Cycling" to R.drawable.ic_bike, "Yoga" to R.drawable.ic_person_standing, "Swimming" to R.drawable.ic_waves,
    "Hiking" to R.drawable.ic_mountain, "Stretching" to R.drawable.ic_stretch_horizontal,
    "Cardio" to R.drawable.ic_heart_pulse, "Sport" to R.drawable.ic_trophy, "Other" to R.drawable.ic_plus,
)

@Composable
fun ActivityScreen(model: JournalModel, state: Loaded) {
    val day = state.day
    val prefs = state.prefs
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = inset, end = inset, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        MainHeader(model, state, "Activity")
        StepOverview(model, state, canOpen = true)
        SurfaceCard {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Glyph(R.drawable.ic_activity, colors.orange)
                    Text("Active time", style = strong, modifier = Modifier.weight(1f))
                    Text("${day.active} / ${prefs.activity} min", style = label)
                }
                Track(day.active.toFloat() / prefs.activity, colors.orange)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActivityValue("Workouts", day.workouts.size.toString(), Modifier.weight(1f))
                    ActivityValue("Distance", "${prefs.distance(day.distance).short(2)} ${prefs.distanceUnit}", Modifier.weight(1f))
                    ActivityValue("Burned", if (day.workouts.none { it.workoutKcal != null }) "—" else "${day.burned.grouped()} kcal", Modifier.weight(1f))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ActionButton("Log workout", Modifier.weight(1.22f), R.drawable.ic_plus) { model.push(Page.Edit(Kind.Workout)) }
            ActionButton("Timer", Modifier.weight(1f), R.drawable.ic_timer, quiet = true) { model.push(Page.Timer) }
        }
        SectionTitle("Wellbeing")
        SurfaceCard {
            val rest = if (day.sleep > 0) "${day.sleep.duration()} of ${prefs.sleep.duration()}" else "Goal · ${prefs.sleep.duration()}"
            InfoRow(R.drawable.ic_moon, "Sleep", rest, colors.purple) { model.push(Page.Edit(Kind.Sleep)) }
            Line(66.dp)
            val latest = state.timeline.lastWeight
            val value = latest?.let { "${it.displayValue(prefs)} · ${it.day.dayName(model.now)}" }
            InfoRow(R.drawable.ic_scale, "Weight", value ?: "Add a measurement", colors.berry) { model.push(Page.Edit(Kind.Weight)) }
            Line(66.dp)
            InfoRow(R.drawable.ic_glass_water, "Water", "${prefs.waterLabel(day.water)} of ${prefs.waterLabel(prefs.water.toDouble())}", colors.blue) {
                model.push(Page.Edit(Kind.Water))
            }
            Line(66.dp)
            InfoRow(R.drawable.ic_smile, "Check-in", "Mood and notes", colors.orange) { model.push(Page.Edit(Kind.Journal)) }
        }
        SectionTitle("Daily log", "Trends") { model.root(Tab.Trends) }
        val other = day.entries.filter { it.kind != Kind.Food }
        if (other.isEmpty()) Notice("Your activity and wellbeing entries for this day will appear here.", R.drawable.ic_notebook_pen)
        else EntryList(model, state, other)
    }
}

@Composable
private fun ActivityValue(label: String, amount: String, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = small, color = colors.muted)
        Text(amount, style = strong)
    }
}

@Composable
fun StepOverview(model: JournalModel, state: Loaded, canOpen: Boolean) {
    val day = state.day
    val goal = state.prefs.steps
    val ratio = (day.steps.toFloat() / goal).coerceIn(0f, 1f)
    val color = colors.primary
    val background = colors.soft
    SurfaceCard(onClick = if (canOpen) ({ model.push(Page.Steps) }) else null) {
        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(17.dp)) {
            Box(Modifier.size(90.dp).semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(ratio, 0f..1f)
            }, contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().padding(6.dp)) {
                    val stroke = Stroke(9.dp.toPx(), cap = StrokeCap.Round)
                    drawCircle(background, style = stroke)
                    if (ratio > 0) drawArc(color, -90f, ratio * 360f, false, style = stroke)
                }
                Glyph(R.drawable.ic_footprints, color, 33.dp)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val source = when {
                    day.manualSteps != null -> "Manual total"
                    day.reading != null -> day.reading.source.label
                    state.prefs.stepSource == StepSource.Manual -> "Set up tracking"
                    else -> state.prefs.stepSource.label
                }
                Text("${day.steps.grouped()} steps", style = title)
                Hint("Goal · ${goal.grouped()} steps")
                Text(source, style = label, color = color)
            }
            if (canOpen) Glyph(R.drawable.ic_chevron_right, colors.muted, 18.dp)
        }
    }
}

@Composable
fun EntryList(model: JournalModel, state: Loaded, entries: List<Entry>) {
    SurfaceCard {
        entries.forEachIndexed { index, e ->
            if (index != 0) Line(63.dp)
            val extra = listOfNotNull(
                e.minute.asTime(),
                e.distanceKm?.let { "${state.prefs.distance(it).short(2)} ${state.prefs.distanceUnit}" },
                e.workoutKcal?.let { "$it kcal" },
            ).joinToString(" · ")
            Row(
                Modifier.fillMaxWidth().clickable { model.edit(e) }.padding(horizontal = 14.dp, vertical = 13.dp),
                horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                BadgeIcon(exercises[e.label] ?: e.kind.icon(), e.kind.tint(), 39.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(e.displayName(state.prefs), style = strong, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Hint(extra)
                    if (e.note.isNotBlank()) Text(e.note, style = detail, color = colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Text(e.displayValue(state.prefs), style = label)
                Glyph(R.drawable.ic_chevron_right, colors.muted, 15.dp)
            }
        }
    }
}

@Composable
fun ExerciseChoice(selected: String, change: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        exercises.forEach { (name, icon) -> Chip(name, selected == name, icon = icon) { change(name) } }
    }
}

@Composable
fun TimerPage(model: JournalModel) {
    var started by rememberSaveable { mutableLongStateOf(0L) }
    var accumulated by rememberSaveable { mutableLongStateOf(0L) }
    var exercise by rememberSaveable { mutableStateOf("Walking") }
    var discard by remember { mutableStateOf(false) }
    var seconds by remember { mutableLongStateOf(accumulated / 1000) }
    val running = started != 0L
    fun elapsed() = accumulated + if (started > 0L) (SystemClock.elapsedRealtime() - started).coerceAtLeast(0) else 0
    fun pause() {
        accumulated = elapsed()
        started = 0L
        seconds = accumulated / 1000
    }
    fun leave() {
        if (elapsed() > 0) discard = true else model.back()
    }
    LaunchedEffect(running, accumulated) {
        while (running) {
            seconds = elapsed() / 1000
            delay(250)
        }
    }
    BackHandler { leave() }
    Frame("Workout timer", ::leave, footer = {
        ActionButton("Review workout", icon = R.drawable.ic_check, enabled = seconds > 0) {
            pause()
            val minutes = (seconds / 60.0).roundToInt().coerceIn(1, 1440)
            model.push(Page.Edit(Kind.Workout, duration = minutes, activity = exercise))
        }
    }) {
        SurfaceCard {
            Column(
                Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BadgeIcon(exercises[exercise]!!, colors.primary, 62.dp)
                Text(String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60), style = huge)
                ActionButton(if (running) "Pause" else if (accumulated == 0L) "Start" else "Resume",
                    icon = if (running) R.drawable.ic_pause else R.drawable.ic_play) {
                    if (running) pause() else started = SystemClock.elapsedRealtime()
                }
            }
        }
        Text("Activity", style = section)
        ExerciseChoice(exercise) { exercise = it }
        Hint("The timer keeps time with the screen off. Review and save to log the duration in minutes.")
    }
    if (discard) Confirm("Discard this timer?", "This workout hasn’t been logged.", "Discard", { discard = false }, true) { model.back() }
}
