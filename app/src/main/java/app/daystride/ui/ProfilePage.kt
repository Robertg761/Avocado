package app.daystride.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.daystride.JournalModel
import app.daystride.Loaded
import app.daystride.R
import app.daystride.data.*
import kotlin.math.roundToInt

private const val CM_PER_INCH = 2.54

internal fun LossLimit.explanation() = when (this) {
    LossLimit.LowWeight -> "Avocado skips weight-loss suggestions at a BMI of 18.5 or lower. Ask a health professional about your goals."
    LossLimit.LowGoal -> "Your goal weight would put your BMI at 18.5 or lower. Review it in Goals and units with a health professional."
    LossLimit.GoalReached -> "Your weight is already at or below your goal weight. Review your nutrition profile."
}

@Composable
fun ProfilePage(model: JournalModel, state: Loaded, initial: Boolean) {
    val p = state.prefs
    val saved = p.profile
    val latest = state.latestWeight
    var step by rememberSaveable { mutableIntStateOf(1) }
    var age by rememberSaveable { mutableStateOf(saved?.age?.toString().orEmpty()) }
    var sex by rememberSaveable { mutableStateOf(saved?.sex) }
    var imperial by rememberSaveable { mutableStateOf(saved?.imperial ?: p.usePounds) }
    var heightCm by rememberSaveable { mutableStateOf(saved?.heightCm) }
    var weightKg by rememberSaveable { mutableStateOf(saved?.weightKg ?: latest?.amount) }
    var weightConfirmed by rememberSaveable(latest?.id, latest?.amount) { mutableStateOf(false) }
    var activity by rememberSaveable { mutableStateOf(saved?.activity) }
    var goal by rememberSaveable { mutableStateOf(saved?.goal ?: WeightGoal.Maintain) }
    var split by rememberSaveable { mutableStateOf(saved?.split ?: MacroSplit.Balanced) }
    var removing by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current

    val years = age.toIntOrNull() ?: 0
    val cm = heightCm ?: 0.0
    val kg = weightKg ?: 0.0
    val selectedSex = sex
    val level = activity
    val valid = years in DietProfile.ages && cm in DietProfile.heights && kg in DietProfile.weights
    val profile = if (valid && selectedSex != null && level != null) {
        DietProfile(years, selectedSex, cm, kg, level, goal, split, imperial)
    } else null
    val lossProfile = profile?.takeIf { it.goal == WeightGoal.Lose }
    val lossLimit = lossProfile?.lossLimit(p.weightGoalKg)
    val checkWeight = !weightConfirmed && latest != null && lossLimit == null &&
        lossProfile?.lossLimit(p.weightGoalKg, latest.amount) != null
    val plan = if (checkWeight) null else profile?.estimate(p.weightGoalKg)
    val unavailable = when {
        profile == null || plan != null -> null
        lossLimit != null -> lossLimit.explanation()
        checkWeight ->
            "Your last weigh-in conflicts with a weight-loss plan. Go back to About you and confirm your current weight."
        else -> with(DietProfile.suggestedKcal) {
            "This estimate falls outside Avocado’s range for suggestions (${first.grouped()}–${last.grouped()} kcal per day). Ask a dietitian about your needs."
        }
    }

    fun back() {
        if (model.saving) return
        focus.clearFocus()
        if (step > 1) step-- else if (initial) model.profileDeferred = true else model.back()
    }
    BackHandler { back() }
    Column(Modifier.fillMaxSize().imePadding()) {
        if (initial && step == 1) {
            Row(Modifier.fillMaxWidth().padding(horizontal = inset, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Glyph(R.drawable.ic_sunrise, colors.primary, 26.dp)
                Text("Nutrition profile", style = section, modifier = Modifier.weight(1f), maxLines = 2, autoSize = fit(12, 18))
                TextButton(::back, enabled = !model.saving) { Text("Not now", style = strong) }
            }
        } else PageHeader("Nutrition profile", ::back)
        key(step) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = inset, end = inset, top = 6.dp, bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                ProfileBanner(step)
                when (step) {
                    1 -> {
                        Text("Estimate your daily calories, protein, carbs and fat. You’ll review the numbers before saving.", style = body)
                        NumberBox(age, "Age", suffix = "years", whole = true) { age = it }
                        if (age.isNotBlank() && years !in DietProfile.ages) {
                            Hint("Estimates are for ages 19–120. You can use your own goals in Settings.", color = colors.danger)
                        }
                        Text("Sex for the estimate", style = strong)
                        Segments(Sex.entries, sex) { sex = it }
                        Measurements(p.copy(usePounds = imperial), heightCm, weightKg, latest, checkWeight,
                            changeUnits = { imperial = it }, setHeight = { heightCm = it },
                            setWeight = {
                                weightKg = it
                                weightConfirmed = true
                            })
                        Notice("Your profile stays on this device and is included in backups you save.", R.drawable.ic_shield_check)
                        Hint("For adults 19 and older. If you’re pregnant, breastfeeding, managing an eating disorder or following a medical diet, use goals from your care team.")
                        if (saved != null) TextButton({ removing = true }, enabled = !model.saving) {
                            Text("Remove profile", color = colors.danger)
                        }
                    }
                    2 -> {
                        Text("How active are you?", style = section)
                        Hint("Pick the example closest to your usual day, including work and exercise.")
                        ActivityChoices(activity) { activity = it }
                        Text("Weight goal", style = section)
                        Segments(WeightGoal.entries, goal) { goal = it }
                        if (goal == WeightGoal.Lose && p.weightGoalKg != null) {
                            Hint("Goal weight in Settings · ${p.weight(p.weightGoalKg).short(2)} ${p.weightUnit}")
                        }
                        Hint(when {
                            level == null -> "Choose an activity level to estimate your daily needs."
                            unavailable != null -> unavailable
                            goal == WeightGoal.Maintain -> "Estimate what you need to maintain your current weight."
                            goal == WeightGoal.Lose -> "Avocado subtracts ${-goal.adjustment} kcal from estimated daily maintenance. Actual weight change varies."
                            else -> "Avocado adds ${goal.adjustment} kcal to estimated daily maintenance. Actual weight change varies."
                        })
                    }
                    3 -> if (profile != null) PlanReview(profile, plan, unavailable, p) { split = it }
                }
            }
        }
        Column(Modifier.padding(horizontal = inset, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (step < 3) {
                ActionButton(if (step == 1) "Continue" else "Review goals", icon = R.drawable.ic_arrow_right,
                    enabled = !model.saving && valid && selectedSex != null && (step == 1 || level != null)) {
                    focus.clearFocus()
                    step++
                }
            } else if (profile != null) {
                if (plan != null) {
                    ActionButton("Use suggested goals", icon = R.drawable.ic_check, enabled = !model.saving) {
                        model.saveProfile(profile, applyGoals = true)
                    }
                }
                ActionButton("Keep current goals", quiet = plan != null, enabled = !model.saving) {
                    model.saveProfile(profile, applyGoals = false)
                }
            }
        }
    }
    if (removing) Confirm("Remove nutrition profile?",
        "Your goals and journal will stay on this device. You’ll see setup again the next time you start the app.",
        "Remove", { removing = false }, destructive = true) {
        removing = false
        model.removeProfile()
    }
}

@Composable
private fun ProfileBanner(step: Int) {
    SurfaceCard {
        Box(Modifier.fillMaxWidth().heightIn(min = 132.dp)) {
            Hills(Modifier.matchParentSize())
            Column(Modifier.padding(19.dp).fillMaxWidth(.62f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Step $step of 3", style = label, color = colors.glow)
                Text(when (step) { 1 -> "About you"; 2 -> "Your routine"; else -> "Your plan" },
                    Modifier.semantics { heading() }, color = Color.White, style = display, maxLines = 1, autoSize = fit(16, 32))
                Track(step / 3f, colors.glow, Modifier.fillMaxWidth(.81f), empty = Color.White.copy(alpha = .22f))
            }
        }
    }
}

/** Only reformat text on a unit change. Repeated switches must not round the underlying measurements. */
@Composable
private fun Measurements(
    units: Preferences, cm: Double?, kg: Double?, latest: Entry?, checkWeight: Boolean,
    changeUnits: (Boolean) -> Unit, setHeight: (Double?) -> Unit, setWeight: (Double?) -> Unit,
) {
    val focus = LocalFocusManager.current
    val imperial = units.usePounds
    val hundredthsOfInch = cm?.let { (it / CM_PER_INCH * 100).roundToInt() }
    var height by rememberSaveable(imperial) {
        mutableStateOf(if (imperial) hundredthsOfInch?.div(1200)?.toString().orEmpty() else cm?.short(2).orEmpty())
    }
    var inches by rememberSaveable(imperial) {
        mutableStateOf(hundredthsOfInch?.let { (it % 1200 / 100.0).short(2) }.orEmpty())
    }
    var weight by rememberSaveable(imperial) { mutableStateOf(kg?.let { units.weight(it).short(2) }.orEmpty()) }

    fun updateHeight() {
        val feet = height.toIntOrNull()
        val fraction = inches.ifBlank { "0" }.number()
        setHeight(when {
            !imperial -> height.number()
            feet == null || fraction == null || fraction >= 12 -> null
            else -> (feet * 12.0 + fraction) * CM_PER_INCH
        })
    }

    Text("Measurements", style = strong)
    Segments(listOf(false, true), imperial, { if (it) "ft, in and lb" else "cm and kg" }) {
        focus.clearFocus()
        changeUnits(it)
    }
    @Composable
    fun HeightFields(modifier: Modifier) {
        NumberBox(height, "Height", modifier, if (imperial) "ft" else "cm", whole = imperial) {
            height = it
            updateHeight()
        }
        if (imperial) NumberBox(inches, "Inches", modifier, "in") {
            inches = it
            updateHeight()
        }
    }
    @Composable
    fun WeightField(modifier: Modifier) {
        NumberBox(weight, "Weight", modifier, units.weightUnit) {
            weight = it
            setWeight(it.number()?.let(units::kg))
        }
    }
    if (compact) {
        HeightFields(Modifier)
        WeightField(Modifier)
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HeightFields(Modifier.weight(1f))
            if (!imperial) WeightField(Modifier.weight(1f))
        }
        if (imperial) WeightField(Modifier)
    }
    if (height.isNotBlank() && (cm == null || cm !in DietProfile.heights)) {
        Hint(if (imperial) "Check your height. Use less than 12 inches after feet." else "Enter a height of 100–250 cm.",
            color = colors.danger)
    }
    if (weight.isNotBlank() && (kg == null || kg !in DietProfile.weights)) {
        Hint(if (imperial) "Enter a weight of 66.14–771.61 lb." else "Enter a weight of 30–350 kg.", color = colors.danger)
    }
    if (latest != null) {
        Hint("Last weigh-in · ${latest.displayValue(units)} on ${latest.day.dateString("MMM d, yyyy")}")
        if (latest.amount != kg) {
            if (checkWeight) Hint("Check which weight is current before reviewing a weight-loss plan.")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (latest.amount in DietProfile.weights) TextButton(onClick = {
                    weight = units.weight(latest.amount).short(2)
                    setWeight(latest.amount)
                }) { Text("Use last weight") }
                if (checkWeight && kg != null) TextButton(onClick = { setWeight(kg) }) {
                    Text("Confirm profile weight")
                }
            }
        }
    }
}

@Composable
private fun ActivityChoices(current: ActivityLevel?, choose: (ActivityLevel) -> Unit) {
    SurfaceCard(Modifier.selectableGroup()) {
        ActivityLevel.entries.forEach { level ->
            val (name, description, icon) = when (level) {
                ActivityLevel.Inactive -> Triple("Mostly seated", "Chores, errands and short walks", R.drawable.ic_person_standing)
                ActivityLevel.LowActive -> Triple("Lightly active", "An extra 60–80 min of brisk walking", R.drawable.ic_footprints)
                ActivityLevel.Active -> Triple("Active", "About 2 extra hours of brisk walking, cycling and doubles tennis", R.drawable.ic_bike)
                ActivityLevel.VeryActive -> Triple("Very active", "Over 2 extra hours split between cycling, running and tennis", R.drawable.ic_mountain)
            }
            if (level != ActivityLevel.Inactive) Line(67.dp)
            Box(Modifier.selectable(current == level, role = Role.RadioButton) { choose(level) }) {
                InfoRow(icon, name, description, end = { RadioButton(current == level, onClick = null) })
            }
        }
    }
}

@Composable
private fun PlanReview(profile: DietProfile, plan: NutritionGoals?, unavailable: String?, prefs: Preferences, select: (MacroSplit) -> Unit) {
    if (plan == null) {
        Notice(requireNotNull(unavailable), R.drawable.ic_circle_alert)
    } else {
        val split = profile.split
        Text("Daily nutrition", style = section)
        Segments(MacroSplit.entries, split, {
            when (it) {
                MacroSplit.Balanced -> "Balanced"
                MacroSplit.MoreProtein -> "More protein"
                MacroSplit.MoreCarbs -> "More carbs"
            }
        }, select)
        SurfaceCard {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BadgeIcon(R.drawable.ic_flame, colors.orange, 40.dp)
                    Text("${plan.calories.grouped()} kcal", style = title)
                }
                Row(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    for ((amount, color) in listOf(split.protein to colors.protein, split.carbs to colors.carbs, split.fat to colors.fat)) {
                        Box(Modifier.weight(amount.toFloat()).fillMaxHeight().background(color))
                    }
                }
                MacroTarget("Protein", colors.protein, split.protein, plan.protein)
                MacroTarget("Carbs", colors.carbs, split.carbs, plan.carbs)
                MacroTarget("Fat", colors.fat, split.fat, plan.fat)
            }
        }
        val adjustment = profile.goal.adjustment
        val maintenance = plan.calories - adjustment
        if (adjustment != 0) {
            Text("Estimated maintenance · ${maintenance.grouped()} kcal/day", style = strong)
        }
        val estimate = when (profile.goal) {
            WeightGoal.Maintain -> "Health Canada’s equation estimates your maintenance needs."
            WeightGoal.Lose -> "Avocado subtracts ${-adjustment} kcal from Health Canada’s estimate. This doesn’t guarantee weight loss."
            WeightGoal.Gain -> "Avocado adds $adjustment kcal to Health Canada’s estimate. This doesn’t guarantee weight gain."
        }
        Hint("$estimate Your usual activity is included. Review your weight trend over time and update your profile as needed.")
        if (profile.goal == WeightGoal.Lose) {
            Hint("BMI alone can’t tell you whether weight loss is right for you. Check with a health professional if you’re unsure.")
        }
    }
    Text("Current goals", style = strong)
    Hint("${prefs.calories.grouped()} kcal · ${prefs.protein} g protein · ${prefs.carbs} g carbs · ${prefs.fat} g fat")
    Hint(if (plan == null) "Saving keeps your existing goals. Avocado hasn’t assessed whether they fit your needs."
        else "Both choices save your profile. Your journal and other goals stay unchanged.")
}

@Composable
private fun MacroTarget(name: String, color: Color, percent: Int, grams: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Text(name, style = body)
        Text("$percent%", Modifier.weight(1f), style = detail, color = colors.muted)
        Text("$grams g", style = strong)
    }
}
