package app.daystride.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.daystride.*
import app.daystride.R
import app.daystride.data.*
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun MainHeader(model: JournalModel, state: Loaded, titleText: String) {
    val update by model.updates.state.collectAsState()
    Row(
        Modifier.fillMaxWidth().padding(start = 2.dp, top = 12.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                .clickable(onClickLabel = "Choose date") { model.showCalendar = true }
        ) {
            Text(titleText, style = display, maxLines = 1, autoSize = fit(16, 34), overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val format = when {
                    state.date.dateString("yyyy") != model.now.dateString("yyyy") -> "MMM d, yyyy"
                    compact -> "EEE, MMM d"
                    else -> "EEEE, MMMM d"
                }
                Text(state.date.dateString(format), style = detail, color = colors.muted, modifier = Modifier.weight(1f, false), maxLines = 1, autoSize = fit(10, 13))
                Glyph(R.drawable.ic_chevron_down, colors.muted, 15.dp)
            }
        }
        if (state.date != model.now) {
            RoundButton(R.drawable.ic_calendar_check, "Go to today", tint = colors.primary) { model.select(model.now) }
        } else if (model.tab in listOf(Tab.Today, Tab.Food)) {
            RoundButton(R.drawable.ic_scan_barcode, "Scan barcode") { model.push(Page.Scan()) }
        }
        Box {
            RoundButton(R.drawable.ic_settings, "Settings") { model.push(Page.Settings) }
            if (update.release != null) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(10.dp).background(colors.orange, CircleShape))
        }
    }
}

@Composable
fun CalendarPicker(model: JournalModel, date: Long) {
    val context = LocalContext.current
    DisposableEffect(date) {
        val initial = LocalDate.ofEpochDay(date)
        val dialog = DatePickerDialog(
            context,
            { _, year, month, day -> model.select(LocalDate.of(year, month + 1, day).toEpochDay()) },
            initial.year, initial.monthValue - 1, initial.dayOfMonth,
        )
        dialog.datePicker.maxDate = System.currentTimeMillis()
        dialog.datePicker.minDate = LocalDate.of(1900, 1, 1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        dialog.setOnDismissListener { model.showCalendar = false }
        dialog.show()
        onDispose { dialog.dismiss() }
    }
}

@Composable
fun WeekRow(model: JournalModel, state: Loaded) {
    val start = state.date - LocalDate.ofEpochDay(state.date).dayOfWeek.value + 1
    Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 3.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(7) { offset ->
            val date = start + offset
            val selected = date == state.date
            val hasData = state.timeline.days[date]?.hasData == true
            val future = date > model.now
            val ink = when {
                selected -> colors.onPrimary
                future -> colors.muted.copy(alpha = .52f)
                else -> colors.ink
            }
            val shape = RoundedCornerShape(19.dp)
            Column(
                Modifier.weight(1f).clip(shape)
                    .background(if (selected) colors.primary else Color.Transparent)
                    .then(if (date == model.now && !selected) Modifier.border(1.dp, colors.primary, shape) else Modifier)
                    .clickable(enabled = !future) { model.select(date) }
                    .semantics(mergeDescendants = true) {
                        this.selected = selected
                        contentDescription = date.dateString("EEEE, MMMM d") + if (hasData) ", entries logged" else ""
                    }.padding(top = 8.dp, bottom = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(date.dateString("EEE").take(1), style = small, color = if (!selected && !future) colors.muted else ink)
                Spacer(Modifier.height(4.dp))
                Text(date.dateString("d"), style = strong, color = ink, maxLines = 1, autoSize = fit(10, 15))
                Spacer(Modifier.height(4.dp))
                Box(Modifier.size(4.dp).background(when {
                    selected -> colors.onPrimary
                    hasData -> colors.primary
                    else -> Color.Transparent
                }, CircleShape))
            }
        }
    }
}

@Composable
fun TodayScreen(model: JournalModel, state: Loaded) {
    val day = state.day
    val p = state.prefs
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = inset, end = inset, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MainHeader(model, state, state.date.dayName(model.now))
        WeekRow(model, state)
        val profile = p.profile
        if (state.date == model.now && profile?.goal == WeightGoal.Lose) {
            val currentKg = state.timeline.lastWeight?.amount ?: profile.weightKg
            profile.lossLimit(p.weightGoalKg, currentKg)?.let { limit ->
                SurfaceCard {
                    InfoRow(R.drawable.ic_circle_alert, "Review your weight-loss goal",
                        "${limit.explanation()} Your saved goals haven’t changed.", colors.berry) {
                        model.push(if (limit == LossLimit.LowGoal) Page.Goals else Page.Profile)
                    }
                }
            }
        }
        EnergyCard(day, p) { model.push(Page.Nutrition) }
        val narrow = compact
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), maxItemsInEachRow = if (narrow) 1 else 2) {
            val stepNote = if (day.manualSteps != null) "Manual total" else if (p.stepSource == StepSource.Manual && day.reading == null)
                "Set up tracking" else "of ${p.steps.grouped()}"
            DailyTile(
                Modifier.weight(1f), Kind.Steps, day.steps.grouped(), stepNote, day.steps.toFloat() / p.steps,
                actionIcon = R.drawable.ic_chevron_right,
            ) { model.push(Page.Steps) }
            DailyTile(
                Modifier.weight(1f), Kind.Water, p.waterLabel(day.water), "of ${p.waterLabel(p.water.toDouble())}", day.water.toFloat() / p.water,
                quick = { model.save(Entry(day = state.date, kind = Kind.Water, amount = p.glass), true) },
                shortcut = "Add ${p.waterLabel(p.glass)} of water",
            ) { model.push(Page.Edit(Kind.Water)) }
        }
        SectionTitle("Meals", "Food diary") { model.root(Tab.Food) }
        Meals(model, state, compact = true)
        SectionTitle(if (state.date == model.now) "More today" else "Wellbeing", "Activity") { model.root(Tab.Activity) }
        SurfaceCard {
            InfoRow(R.drawable.ic_dumbbell, "Exercise", tint = Kind.Workout.tint(),
                value = "${day.active} / ${p.activity} min") { model.push(Page.Edit(Kind.Workout)) }
            Line(66.dp)
            InfoRow(R.drawable.ic_moon, "Sleep", tint = Kind.Sleep.tint(),
                value = if (day.sleep > 0) day.sleep.duration() else "Add hours") { model.push(Page.Edit(Kind.Sleep)) }
            Line(66.dp)
            InfoRow(R.drawable.ic_scale, "Weight", tint = Kind.Weight.tint(),
                value = state.timeline.lastWeight?.displayValue(p) ?: "Add weight") { model.push(Page.Edit(Kind.Weight)) }
            Line(66.dp)
            val journal = day.entries.firstOrNull { it.kind == Kind.Journal }
            InfoRow(R.drawable.ic_smile, "How are you feeling?", tint = Kind.Journal.tint(),
                value = journal?.displayName(p)) { model.push(Page.Edit(Kind.Journal)) }
        }
        if (!p.welcomeDismissed && p.profile == null) {
            SurfaceCard {
                InfoRow(
                    R.drawable.ic_salad, "Set up your nutrition profile",
                    "Starting goals are examples. Estimate your daily needs.",
                    end = { RoundButton(R.drawable.ic_x, "Dismiss tip", size = 32.dp) { model.change { it.copy(welcomeDismissed = true) } } },
                ) { model.push(Page.Profile) }
            }
        }
    }
}

@Composable
private fun EnergyCard(day: Day, p: Preferences, action: () -> Unit) {
    val left = p.calories - day.kcal
    SurfaceCard(onClick = action) {
        Box(Modifier.fillMaxWidth().heightIn(min = 158.dp).background(colors.landscape)) {
            Hills(Modifier.matchParentSize())
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Glyph(R.drawable.ic_flame, Sun, 18.dp)
                    Text(if (left >= 0) "Calories left" else "Over goal", style = label, color = Color.White.copy(alpha = .94f))
                }
                Row(Modifier.fillMaxWidth(.59f), verticalAlignment = Alignment.Bottom) {
                    Text(abs(left).grouped(), style = huge, color = Color.White, modifier = Modifier.weight(1f, false),
                        maxLines = 1, autoSize = fit(16, 42))
                    if (!compact) Text(" kcal", style = strong, color = Color.White.copy(alpha = .82f), modifier = Modifier.padding(bottom = 5.dp))
                }
                Spacer(Modifier.height(4.dp))
                Track(day.kcal.toFloat() / p.calories, if (left < 0) Sun else colors.glow, Modifier.fillMaxWidth(.53f),
                    empty = Color.White.copy(alpha = .23f), height = 7.dp)
                Spacer(Modifier.height(2.dp))
                Text("${day.kcal.grouped()} of ${p.calories.grouped()} ${if (compact) "kcal" else "logged"}", style = small,
                    color = Color.White.copy(alpha = .88f), modifier = Modifier.fillMaxWidth(.62f), maxLines = 1, autoSize = fit(9, 12))
            }
        }
        Macros(day, p, Modifier.padding(horizontal = 19.dp, vertical = 16.dp))
    }
}

@Composable
private fun DailyTile(
    modifier: Modifier,
    kind: Kind,
    value: String,
    note: String,
    fraction: Float,
    actionIcon: Int = R.drawable.ic_plus,
    quick: (() -> Unit)? = null,
    shortcut: String = "",
    tap: () -> Unit,
) {
    val tint = kind.tint()
    SurfaceCard(modifier, onClick = tap) {
        if (compact) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BadgeIcon(kind.icon(), tint, 38.dp)
                Column(Modifier.weight(1f)) {
                    Text(kind.name, style = label)
                    Text(value, style = section, maxLines = 1, autoSize = fit(12, 18))
                    Text(note, style = small, color = colors.muted)
                }
                if (quick != null) RoundButton(actionIcon, shortcut, tint = tint, fill = colors.tint(tint), size = 36.dp, action = quick)
                else Glyph(actionIcon, colors.muted, 18.dp)
            }
            Track(fraction, tint, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp))
            return@SurfaceCard
        }
        Row(
            Modifier.padding(start = 15.dp, end = 5.dp, top = 7.dp).fillMaxWidth().heightIn(min = 47.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Glyph(kind.icon(), tint, 19.dp)
            Spacer(Modifier.width(6.dp))
            Text(kind.name, style = label, modifier = Modifier.weight(1f))
            if (quick != null) RoundButton(actionIcon, shortcut, tint = tint, fill = colors.tint(tint), size = 32.dp, action = quick)
            else Box(Modifier.padding(end = 13.dp)) { Glyph(actionIcon, colors.muted, 18.dp) }
        }
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 17.dp)) {
            Text(value, style = title, maxLines = 1, autoSize = fit(13, 22), overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(note, color = if (note == "Set up tracking") colors.primary else colors.muted, style = small)
            Spacer(Modifier.height(12.dp))
            Track(fraction, tint, height = 6.dp)
        }
    }
}

@Composable
fun Meals(model: JournalModel, state: Loaded, compact: Boolean) {
    SurfaceCard {
        Meal.entries.forEachIndexed { index, meal ->
            val items = state.day.foods.filter { it.meal == meal }
            val energy = items.sumOf { it.calories }.roundToInt()
            if (index != 0) Line(16.dp)
            Row(
                Modifier.fillMaxWidth()
                    .clickable { if (compact && items.isNotEmpty()) model.root(Tab.Food) else model.push(Page.Search(meal)) }
                    .padding(start = 14.dp, end = 8.dp, top = 13.dp, bottom = 13.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MealArt(meal, 46.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(meal.name, style = strong)
                    Text(
                        if (items.isEmpty()) "Add food" else "${energy.grouped()} kcal" +
                            if (compact) "  ·  " + items.joinToString(", ") { it.food!!.name } else "",
                        style = detail, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                if (items.isNotEmpty() && !compact) {
                    RoundButton(R.drawable.ic_bookmark, "Save ${meal.name} as a recipe", tint = colors.muted, size = 35.dp) {
                        model.push(Page.Recipe(meal))
                    }
                }
                RoundButton(R.drawable.ic_plus, "Add to ${meal.name}", tint = colors.primary, fill = colors.tint(colors.primary), size = 36.dp) {
                    model.push(Page.Search(meal))
                }
            }
            if (!compact) {
                items.forEach { entry ->
                    Row(
                        Modifier.fillMaxWidth().clickable { model.edit(entry) }
                            .padding(start = 19.dp, end = 15.dp, top = 7.dp, bottom = 15.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(entry.food!!.name, style = body, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(entry.food.portionLabel(entry.amount), style = small, color = colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Text(entry.displayValue(state.prefs), style = label)
                        Glyph(R.drawable.ic_chevron_right, colors.muted, 15.dp)
                    }
                }
            }
        }
    }
}

@Composable
fun FoodScreen(model: JournalModel, state: Loaded) {
    val day = state.day
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = inset, end = inset, bottom = 30.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MainHeader(model, state, "Food diary")
        SurfaceCard(onClick = { model.push(Page.Nutrition) }) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${day.kcal.grouped()} kcal", style = title)
                        Text("of ${state.prefs.calories.grouped()} daily goal", color = colors.muted, style = detail)
                    }
                    BadgeIcon(R.drawable.ic_chart_pie, colors.primary)
                }
                Line()
                Macros(day, state.prefs)
                if (day.missingMacros) Hint("Some entries have incomplete macros. Totals include known values only.")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ActionButton("Find food", Modifier.weight(1f), R.drawable.ic_search) { model.push(Page.Search()) }
            ActionButton("Quick add", Modifier.weight(1f), R.drawable.ic_plus, quiet = true) { model.push(Page.Custom(Meal.now())) }
        }
        SectionTitle("Meals", "Nutrition") { model.push(Page.Nutrition) }
        Meals(model, state, compact = false)
        val yesterday = state.timeline[state.date - 1].foods
        if (yesterday.isNotEmpty()) {
            SectionTitle("From the day before")
            SurfaceCard {
                yesterday.distinctBy { it.food?.key }.take(5).forEach { e ->
                    InfoRow(R.drawable.ic_repeat_2, e.food!!.name, "${e.meal} · ${e.displayValue(state.prefs)}") {
                        model.push(Page.Portion(e.food, e.meal, e.amount))
                    }
                }
            }
        }
    }
}

@Composable
fun NutritionPage(model: JournalModel, state: Loaded) {
    val day = state.day
    val prefs = state.prefs
    Frame("Daily nutrition", model::back, action = {
        RoundButton(R.drawable.ic_target, "Edit goals") { model.push(Page.Goals) }
    }) {
        Hint(state.date.dateString("EEEE, MMMM d"))
        SurfaceCard {
            Column(Modifier.padding(19.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("${day.kcal.grouped()} kcal logged", style = title)
                Track(day.kcal.toFloat() / prefs.calories, colors.primary)
                Hint("Daily goal · ${prefs.calories.grouped()} kcal")
                Line()
                Macros(day, prefs)
                Line()
                Text("Fiber · ${day.fiber.short()} g", style = strong)
                if (day.missingMacros || day.foods.any { it.food?.fiber == null }) {
                    Hint("Some nutrients are missing from food labels. Only known values are included.")
                }
            }
        }
        SectionTitle("By meal")
        SurfaceCard {
            Meal.entries.forEach { meal ->
                val total = day.foods.filter { it.meal == meal }.sumOf { it.calories }
                Row(Modifier.fillMaxWidth().clickable { model.push(Page.Search(meal)) }.padding(15.dp),
                    horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
                    MealArt(meal, 40.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row {
                            Text(meal.name, modifier = Modifier.weight(1f), style = strong)
                            Text("${total.roundToInt().grouped()} kcal", style = label)
                        }
                        Track(total.toFloat() / day.kcal.coerceAtLeast(1), colors.primary)
                    }
                }
            }
        }
        Notice("Calories left compares logged food with your daily goal. It can’t measure your actual calorie deficit. Workouts are tracked separately.")
        ActionButton("Add food", icon = R.drawable.ic_plus) { model.push(Page.Search()) }
    }
}
