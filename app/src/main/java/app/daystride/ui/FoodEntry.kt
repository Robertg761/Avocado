package app.daystride.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.daystride.*
import app.daystride.R
import app.daystride.data.*
import kotlin.math.roundToInt

@Composable
private fun NutritionBlock(food: Food, amount: Double) {
    val factor = food.scale(amount)
    SurfaceCard {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${food.calories(amount).roundToInt().grouped()} kcal", style = title, modifier = Modifier.weight(1f))
                Hint(food.amountLabel(amount))
            }
            Line()
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    Triple("Protein", food.protein, colors.protein),
                    Triple("Carbs", food.carbs, colors.carbs),
                    Triple("Fat", food.fat, colors.fat),
                    Triple("Fiber", food.fiber, colors.blue),
                ).forEach { (name, value, color) ->
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(7.dp).background(color, CircleShape))
                            Spacer(Modifier.width(5.dp))
                            Text(name, style = small, color = colors.muted)
                        }
                        Text(value?.let { "${(it * factor).short()} g" } ?: "—", style = strong)
                    }
                }
            }
            if (listOf(food.protein, food.carbs, food.fat, food.fiber).any { it == null }) {
                Hint("A dash means the nutrient value is unknown.")
            }
        }
    }
}

@Composable
fun PortionPage(model: JournalModel, state: Loaded, page: Page.Portion) {
    val food = page.food
    val saved = state.timeline.saved.find { it.key == food.key }
    val pinned = saved?.pinned == true
    val choices = remember(food) {
        buildList {
            addAll(food.portions)
            when (food.unit) {
                Measure.Grams -> { add(Portion("Grams", 1.0)); add(Portion("Ounces", 28.349523125)) }
                Measure.Milliliters -> { add(Portion("Milliliters", 1.0)); add(Portion("US fl oz", ML_PER_OUNCE)) }
                Measure.Servings -> add(Portion("Servings", 1.0))
            }
        }
    }
    val first = choices.indexOfFirst { it.size == page.amount }.takeIf { it != -1 } ?: food.portions.size
    var choice by rememberSaveable { mutableIntStateOf(first) }
    var quantity by rememberSaveable { mutableStateOf((page.amount / choices[first].size).short(4)) }
    var meal by rememberSaveable { mutableStateOf(page.meal) }
    var menu by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf(false) }
    var forget by remember { mutableStateOf(false) }
    val selected = choices[choice]
    val amount = selected.size * (quantity.number() ?: 0.0)
    val valid = food.validAmount(amount)
    val old = page.old
    fun option(p: Portion) = if (p.size == 1.0) p.label else "${p.label.replaceFirstChar { it.uppercase() }} · ${food.amountLabel(p.size)}"
    Frame(if (old == null) "Log food" else "Edit food", model::back, action = {
        if (old != null) RoundButton(R.drawable.ic_trash_2, "Delete food entry", tint = colors.danger) { delete = true }
        RoundButton(R.drawable.ic_heart, if (pinned) "Remove favorite" else "Add favorite",
            tint = if (pinned) colors.onPrimary else colors.primary, fill = if (pinned) colors.primary else colors.card) { model.toggle(food) }
    }, footer = {
        ActionButton(if (old == null) "Add to ${meal.name.lowercase()}" else "Save changes",
            enabled = valid && !model.saving, icon = if (old == null) R.drawable.ic_plus else R.drawable.ic_check) {
            val base = old ?: Entry(day = state.date, kind = Kind.Food, amount = amount)
            model.save(base.copy(meal = meal, amount = amount, food = food))
        }
    }) {
        FoodIdentity(food)
        NutritionBlock(food, if (valid) amount else 0.0)
        Text("Portion", style = strong)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumberBox(quantity, "Amount", Modifier.weight(.37f)) { quantity = it }
            Box(Modifier.weight(.63f)) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 57.dp).clip(controlShape).background(colors.card)
                        .border(1.dp, colors.line, controlShape).clickable(role = Role.DropdownList) { menu = true }
                        .padding(horizontal = 13.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(option(selected), style = label, modifier = Modifier.weight(1f), maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Glyph(R.drawable.ic_chevron_down, size = 17.dp)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.heightIn(max = 360.dp)) {
                    choices.forEachIndexed { index, portion ->
                        DropdownMenuItem(
                            text = { Text(option(portion), style = body, modifier = Modifier.widthIn(max = 255.dp)) },
                            onClick = {
                                val previous = choice
                                choice = index
                                // Changing to a physical unit converts the amount. A new household measure starts at one.
                                quantity = if (choice < food.portions.size) {
                                    if (previous < food.portions.size && quantity.isNotBlank()) quantity else "1"
                                } else if (valid) (amount / portion.size).short(4) else "1"
                                menu = false
                            },
                        )
                    }
                }
            }
        }
        val quick = when {
            choice < food.portions.size || food.unit == Measure.Servings -> listOf(0.5, 1.0, 1.5, 2.0)
            selected.size > 1 -> listOf(1.0, 2.0, 4.0, 8.0)
            else -> listOf(50.0, 100.0, 150.0, 200.0)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            quick.forEach { preset ->
                Chip(preset.short(), preset == quantity.number(), modifier = Modifier.weight(1f)) { quantity = preset.short() }
            }
        }
        if (!valid && quantity.isNotEmpty()) Hint("Enter a positive amount within the serving range.", color = colors.danger)
        Text("${state.date.dateString()} · Meal", style = strong)
        Chips(Meal.entries, meal) { meal = it }
        if (food.source == Source.OpenFoodFacts) {
            Notice("Values come from Open Food Facts contributors. Check the package label before saving.")
        }
        if (food.source == Source.Custom || food.source == Source.OpenFoodFacts) {
            ActionButton("Edit nutrition label", icon = R.drawable.ic_pencil, quiet = true) {
                model.push(Page.Custom(meal, food, old = old, portionAmount = if (valid) amount else page.amount))
            }
        }
        if (saved != null && old == null) {
            TextButton(onClick = { forget = true }) { Text("Remove from my library", color = colors.danger) }
        }
    }
    if (delete && old != null) DeleteEntry(model, old) { delete = false }
    if (forget && saved != null) Confirm("Remove saved food?", "Existing diary entries keep their nutrition values.",
        "Remove", { forget = false }, true) { model.forget(saved); model.back() }
}

@Composable
fun CustomPage(model: JournalModel, state: Loaded, page: Page.Custom) {
    val original = page.original
    var name by rememberSaveable { mutableStateOf(original?.name ?: page.initialName) }
    var calories by rememberSaveable { mutableStateOf(original?.kcal?.short(2).orEmpty()) }
    var protein by rememberSaveable { mutableStateOf(original?.protein?.short(2).orEmpty()) }
    var carbs by rememberSaveable { mutableStateOf(original?.carbs?.short(2).orEmpty()) }
    var fat by rememberSaveable { mutableStateOf(original?.fat?.short(2).orEmpty()) }
    var fiber by rememberSaveable { mutableStateOf(original?.fiber?.short(2).orEmpty()) }
    var unit by rememberSaveable { mutableStateOf(original?.unit ?: Measure.Servings) }
    var reference by rememberSaveable { mutableStateOf(original?.reference?.short(2) ?: "1") }
    var meal by rememberSaveable { mutableStateOf(page.meal) }
    val ref = reference.number() ?: 0.0
    val food = Food(
        name = name.trim().ifBlank { "Quick calories" }, kcal = calories.number() ?: -1.0,
        protein = protein.number(), carbs = carbs.number(), fat = fat.number(), fiber = fiber.number(),
        unit = unit, reference = ref, barcode = page.code, brand = original?.brand.orEmpty(),
        portions = when {
            unit == Measure.Servings -> emptyList()
            original?.unit == unit && original.reference == ref -> original.portions
            else -> listOf(Portion("Serving", ref))
        },
    )
    val valid = food.valid() && food.validAmount(ref) && (page.code == null || name.isNotBlank()) &&
        listOf(protein, carbs, fat, fiber).all { it.isBlank() || it.number() != null }
    val quick = unit == Measure.Servings && ref == 1.0 && original == null && page.code == null
    Frame(if (original == null) "Custom food" else "Nutrition label", model::back, footer = {
        ActionButton(if (quick) "Add to ${meal.name.lowercase()}" else "Choose portion",
            enabled = valid && !model.saving, icon = if (quick) R.drawable.ic_plus else R.drawable.ic_arrow_right) {
            if (quick) model.save(Entry(day = state.date, kind = Kind.Food, amount = 1.0, meal = meal, food = food))
            else {
                // The amount eaten and the label's reference quantity can differ (e.g. 30 g vs 100 g).
                val amount = page.portionAmount?.takeIf { original?.unit == unit } ?: ref
                model.push(Page.Portion(food, meal, amount, page.old))
            }
        }
    }) {
        if (page.code != null) Notice("Barcode ${page.code} will be remembered on this device.", R.drawable.ic_barcode)
        TextFieldBox(name, if (page.code == null) "Food name (optional)" else "Food name", maxLength = 300) { name = it }
        NumberBox(calories, "Calories", suffix = "kcal") { calories = it }
        Text("Values per", style = strong)
        Segments(Measure.entries, unit, { if (it == Measure.Servings) "Serving" else it.symbol }) {
            if (it != unit) {
                unit = it
                reference = if (it == Measure.Servings) "1" else "100"
            }
        }
        if (unit != Measure.Servings) NumberBox(reference, "Serving size", suffix = unit.symbol) { reference = it }
        Text("Macros per serving · optional", style = strong)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumberBox(protein, "Protein", Modifier.weight(1f), "g") { protein = it }
            NumberBox(carbs, "Carbs", Modifier.weight(1f), "g") { carbs = it }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumberBox(fat, "Fat", Modifier.weight(1f), "g") { fat = it }
            NumberBox(fiber, "Fiber", Modifier.weight(1f), "g") { fiber = it }
        }
        Text("${state.date.dateString()} · Meal", style = strong)
        Chips(Meal.entries, meal) { meal = it }
        Hint("Leave any unknown values blank. For a quick calorie entry, only the calories are required.")
        if (!valid && calories.isNotBlank()) Hint("Check the serving size, calories, and any required name.", color = colors.danger)
    }
}

@Composable
fun RecipePage(model: JournalModel, state: Loaded, page: Page.Recipe) {
    val items = state.day.foods.filter { it.meal == page.meal }
    var name by rememberSaveable { mutableStateOf("") }
    var servings by rememberSaveable { mutableStateOf("1") }
    val count = servings.number()?.takeIf { it in 0.01..999.0 }
    fun nutrient(value: (Food) -> Double?): Double? {
        if (count == null || items.any { value(it.food!!) == null }) return null
        return items.sumOf { value(it.food!!)!! * it.multiplier } / count
    }
    val food = Food(
        name.trim(), nutrient { it.kcal } ?: 0.0, nutrient { it.protein }, nutrient { it.carbs },
        nutrient { it.fat }, nutrient { it.fiber }, 1.0, Measure.Servings, source = Source.Recipe,
    )
    val duplicate = state.timeline.saved.any { it.key == food.key }
    Frame("Save as recipe", model::back, footer = {
        ActionButton("Save to favorites", enabled = !duplicate && food.valid() && count != null && items.isNotEmpty() && !model.saving) {
            model.saveRecipe(food)
        }
    }) {
        Hint("Save everything in ${page.meal.name.lowercase()} as a reusable food. Your diary will stay as it is.")
        TextFieldBox(name, "Recipe name") { name = it }
        if (duplicate) Hint("You already have a recipe with this name.", color = colors.danger)
        NumberBox(servings, "How many servings does this make?") { servings = it }
        if (count != null) NutritionBlock(food, 1.0)
        SectionTitle("Ingredients")
        SurfaceCard {
            items.forEach {
                InfoRow(R.drawable.ic_utensils, it.food!!.name, it.food.amountLabel(it.amount), value = it.displayValue(state.prefs))
            }
        }
    }
}

@Composable
fun DeleteEntry(model: JournalModel, entry: Entry, dismiss: () -> Unit) {
    Confirm("Delete this entry?", "It will be removed from ${entry.day.dateString("MMMM d, yyyy")}.", "Delete", dismiss, true) {
        dismiss()
        model.delete(entry)
    }
}
