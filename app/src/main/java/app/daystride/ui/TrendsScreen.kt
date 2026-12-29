package app.daystride.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.daystride.*
import app.daystride.R
import app.daystride.data.*
import kotlin.math.*
import kotlinx.coroutines.launch

fun Metric.format(value: Double?, p: Preferences): String {
    if (value == null) return "—"
    return when (this) {
        Metric.Calories -> "${value.roundToInt().grouped()} kcal"
        Metric.Steps -> "${value.roundToInt().grouped()} steps"
        Metric.Water -> p.waterLabel(value)
        Metric.Sleep, Metric.Activity -> value.roundToInt().duration()
        Metric.Distance -> "${p.distance(value).short(2)} ${p.distanceUnit}"
        Metric.Weight -> "${p.weight(value).short(2)} ${p.weightUnit}"
        Metric.Mood -> "${value.short()} / 5"
        else -> "${value.short()} g"
    }
}

@Composable
fun TrendsScreen(model: JournalModel, state: Loaded) {
    var count by rememberSaveable { mutableIntStateOf(7) }
    var metric by rememberSaveable { mutableStateOf(Metric.Steps) }
    val p = state.prefs
    val days = remember(state, count) { state.timeline.range(state.date, count) }
    val metrics = remember(days) { Metric.entries.associateWith { Series(it, days) } }
    val series = metrics.getValue(metric)
    val goal = metric.target(p)
    var selected by rememberSaveable(state.date, metric, count) { mutableIntStateOf(series.lastIndex) }
    val highlight = when (metric) {
        Metric.Protein -> colors.protein
        Metric.Carbs -> colors.carbs
        Metric.Fat -> colors.fat
        else -> metric.kind.tint()
    }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxSize().verticalScroll(scroll).padding(start = inset, end = inset, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        MainHeader(model, state, "Trends")
        Segments(listOf(7, 30, 90), count, { "$it days" }) { count = it }
        val choices = rememberScrollState()
        Row(Modifier.fillMaxWidth().horizontalScroll(choices), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Metric.entries.forEach { option ->
                Chip(option.title, option == metric, icon = option.kind.icon()) { metric = option }
            }
        }
        SurfaceCard {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${metric.title} · Daily average", style = label, color = colors.muted)
                        Text(metric.format(series.average, p), style = title)
                    }
                    BadgeIcon(metric.kind.icon(), highlight, 46.dp)
                }
                if (series.observed.isEmpty()) {
                    Box(Modifier.fillMaxWidth().heightIn(min = 133.dp).background(colors.soft, controlShape).padding(19.dp),
                        contentAlignment = Alignment.Center) {
                        Text("No ${metric.title.lowercase()} logged from ${days.first().date.dateString("MMM d")} to ${days.last().date.dateString("MMM d")}.",
                            style = body, color = colors.muted, textAlign = TextAlign.Center)
                    }
                    ActionButton("Log ${metric.title.lowercase()}", quiet = true, icon = R.drawable.ic_plus) {
                        model.push(when (metric.kind) {
                            Kind.Food -> Page.Search()
                            Kind.Steps -> Page.Steps
                            else -> Page.Edit(metric.kind)
                        })
                    }
                } else {
                    TrendPlot(series, goal, highlight, selected, p) { selected = it }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (goal != null) {
                            Box(Modifier.width(14.dp).height(2.dp).background(colors.muted))
                            Spacer(Modifier.width(6.dp))
                            Text("Goal · ${metric.format(goal, p)}", style = small, color = colors.muted, modifier = Modifier.weight(1f))
                        } else Spacer(Modifier.weight(1f))
                        Text("${series.observed.size} of $count days", style = small, color = colors.muted)
                    }
                    Line()
                    Row(
                        Modifier.fillMaxWidth().clip(controlShape).clickable {
                            model.select(days[selected].date)
                            model.root(Tab.Today)
                        }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Text(days[selected].date.dateString(), style = label, modifier = Modifier.weight(1f))
                        Text(metric.format(series.values[selected], p), style = strong)
                        Glyph(R.drawable.ic_chevron_right, colors.muted, 17.dp)
                    }
                }
            }
        }
        Hint("Average uses days with entries. " + when (metric) {
            Metric.Calories -> "Even a single logged food counts as a day. Incomplete days can lower the average."
            Metric.Weight -> "Each day uses its latest weight."
            Metric.Mood -> "Each day uses all check-ins, from 1 (rough) to 5 (great)."
            Metric.Protein, Metric.Carbs, Metric.Fat, Metric.Fiber -> "Only known nutrient values count."
            else -> "Tap or drag across the chart to inspect a day."
        })
        SectionTitle("Daily averages")
        SurfaceCard {
            val overview = listOf(Metric.Steps, Metric.Calories, Metric.Activity, Metric.Water, Metric.Weight, Metric.Sleep)
            overview.forEachIndexed { i, item ->
                if (i > 0) Line(65.dp)
                val summary = metrics.getValue(item)
                InfoRow(item.kind.icon(), item.title, tint = item.kind.tint(), value = item.format(summary.average, p)) {
                    metric = item
                    scope.launch {
                        choices.scrollTo(0)
                        scroll.animateScrollTo(0)
                    }
                }
            }
        }
        val logged = days.filter { it.hasData }
        if (logged.isNotEmpty()) {
            SectionTitle("History")
            SurfaceCard {
                logged.asReversed().forEachIndexed { i, day ->
                    if (i > 0) Line(65.dp)
                    val items = buildList {
                        if (day.foods.isNotEmpty()) add(Metric.Calories.format(day.kcal.toDouble(), p))
                        if (day.steps > 0 || day.manualSteps != null) add(Metric.Steps.format(day.steps.toDouble(), p))
                        if (day.active > 0) add("${day.active} active min")
                    }
                    InfoRow(R.drawable.ic_calendar_days, day.date.dateString(), items.joinToString(" · ")) {
                        model.select(day.date)
                        model.root(Tab.Today)
                    }
                }
            }
        }
    }
}

@Composable
private fun TrendPlot(
    series: Series, target: Double?, color: Color, selected: Int, prefs: Preferences, choose: (Int) -> Unit,
) {
    val n = series.days.size
    val metric = series.metric
    val line = metric == Metric.Weight
    val minValue = listOfNotNull(target, series.observed.minOrNull()).min()
    val maxValue = listOfNotNull(target, series.observed.maxOrNull()).max()
    val low = if (line) max(0.0, minValue - max(1.0, (maxValue - minValue) * .2)) else 0.0
    val high = if (line) maxValue + max(1.0, (maxValue - minValue) * .2) else max(1.0, maxValue * 1.12)
    val guide = colors.line
    val muted = colors.muted
    val card = colors.card
    val faint = color.copy(alpha = if (colors.dark) .48f else .32f)
    val current by rememberUpdatedState(choose)
    val spoken = series.days[selected].date.dateString() + " " + metric.format(series.values[selected], prefs)
    fun index(x: Float, w: Int) = (x / w * n).toInt().coerceIn(0, n - 1)
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Canvas(Modifier.fillMaxWidth().height(151.dp).semantics {
            contentDescription = "${metric.title} chart"
            stateDescription = spoken
            progressBarRangeInfo = ProgressBarRangeInfo(selected.toFloat(), 0f..(n - 1f), n - 2)
            setProgress { current(it.roundToInt().coerceIn(0, n - 1)); true }
        }.pointerInput(n) { detectTapGestures { current(index(it.x, size.width)) } }
            .pointerInput(n) { detectDragGestures { change, _ -> change.consume(); current(index(change.position.x, size.width)) } }) {
            val width = size.width / n
            val height = size.height - 8.dp.toPx()
            fun y(v: Double) = 4.dp.toPx() + (height * (1 - ((v - low) / (high - low)))).toFloat()
            fun x(i: Int) = (i + .5f) * width
            val baseline = y(low)
            repeat(4) { i ->
                val y = 4.dp.toPx() + height * (i / 3f)
                drawLine(guide, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
            val bar = min(width * .62f, 30.dp.toPx())
            var previous: Offset? = null
            series.values.forEachIndexed { i, value ->
                val point = value?.let { Offset(x(i), y(it)) }
                if (line) {
                    if (point != null) {
                        previous?.let { drawLine(color, it, point, 2.4.dp.toPx(), StrokeCap.Round) }
                        drawCircle(color, if (n <= 30) 3.dp.toPx() else 2.dp.toPx(), point)
                        previous = point
                    }
                } else if (value != null) {
                    val h = (baseline - y(value)).coerceAtLeast(2.dp.toPx())
                    val top = baseline - h
                    drawRoundRect(
                        if (i == selected) color else faint, Offset(x(i) - bar / 2, top), Size(bar, h),
                        CornerRadius(min(bar / 2, 9.dp.toPx())),
                    )
                }
            }
            if (target != null) drawLine(
                muted, Offset(0f, y(target)), Offset(size.width, y(target)), 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
            )
            if (line || series.values[selected] == null) {
                drawLine(faint, Offset(x(selected), 0f), Offset(x(selected), baseline), 1.5.dp.toPx())
                series.values[selected]?.let {
                    val point = Offset(x(selected), y(it))
                    drawCircle(card, 6.dp.toPx(), point)
                    drawCircle(color, 5.dp.toPx(), point, style = Stroke(3.dp.toPx()))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val dates = if (n == 7) series.days.indices.toList() else listOf(0, n / 3, 2 * n / 3, n - 1)
            dates.forEach { i ->
                Text(series.days[i].date.dateString(if (n == 7) "EEE" else "MMM d"), style = small,
                    color = if (i == selected) colors.primary else colors.muted,
                    modifier = if (n == 7) Modifier.weight(1f) else Modifier, textAlign = TextAlign.Center)
            }
        }
    }
}
