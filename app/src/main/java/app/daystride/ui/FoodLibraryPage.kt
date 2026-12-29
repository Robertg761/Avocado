package app.daystride.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.daystride.*
import app.daystride.R
import app.daystride.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private enum class Filter { All, Recent, Favorites, Custom }

@Composable
fun SearchPage(model: JournalModel, state: Loaded, page: Page.Search) {
    var meal by rememberSaveable { mutableStateOf(page.meal) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(Filter.All) }
    val focus = LocalFocusManager.current
    val scroll = rememberLazyListState()
    val hits by produceState<List<Food>?>(null, query, filter) {
        value = if (filter == Filter.All) withContext(Dispatchers.Default) {
            model.foods.await().search(query)
        } else emptyList()
    }
    LaunchedEffect(query, filter) { scroll.scrollToItem(0) }
    val saved = state.timeline.saved
    val savedByKey = remember(saved) { saved.associateBy(SavedFood::key) }
    val local = remember(query, filter, saved) {
        val words = query.trim().lowercase().split(Regex("\\s+"))
        saved.filter { entry ->
            val text = "${entry.food.name} ${entry.food.brand} ${entry.food.barcode.orEmpty()}".lowercase()
            words.all { it in text } && when (filter) {
                Filter.All -> true
                Filter.Recent -> entry.lastUsed > 0
                Filter.Favorites -> entry.pinned
                Filter.Custom -> entry.food.source == Source.Custom || entry.food.source == Source.Recipe
            }
        }.take(if (filter == Filter.All) 6 else Int.MAX_VALUE)
    }
    val foods = remember(hits, local) { hits.orEmpty().filterNot { f -> local.any { it.key == f.key } } }

    Frame("Add food", model::back, scroll = false, action = {
        RoundButton(R.drawable.ic_scan_barcode, "Scan barcode") { model.push(Page.Scan(meal)) }
    }) {
        Chips(Meal.entries, meal) { meal = it }
        OutlinedTextField(
            query, { query = it.take(120) }, Modifier.fillMaxWidth(),
            singleLine = true, shape = controlShape,
            placeholder = { Text("Search foods", style = body) },
            leadingIcon = { Glyph(R.drawable.ic_search, colors.muted) },
            trailingIcon = if (query.isNotEmpty()) ({ IconButton(onClick = { query = "" }) {
                Glyph(R.drawable.ic_x, colors.muted, 19.dp, "Clear search")
            } }) else null,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = colors.line, focusedContainerColor = colors.card, unfocusedContainerColor = colors.card,
            )
        )
        Segments(Filter.entries, filter) { filter = it }
        LazyColumn(
            state = scroll, modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 28.dp),
        ) {
            item {
                SurfaceCard {
                    InfoRow(R.drawable.ic_square_pen,
                        if (query.isBlank()) "Enter calories or a new food" else "Create “${query.take(28)}”",
                        tint = colors.primary,
                    ) {
                        model.push(Page.Custom(meal, initialName = query.trim()))
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            if (local.isNotEmpty()) {
                item { SectionTitle(if (filter == Filter.All) "Your foods" else filter.name) }
                items(local, key = { it.key }) { stored ->
                    FoodRow(model, state, stored.food, meal, stored.amount)
                }
            }
            if (foods.isNotEmpty()) {
                item { SectionTitle(if (query.isBlank()) "Common foods" else "Food library") }
                items(foods, key = { it.key }) { food ->
                    FoodRow(model, state, food, meal, savedByKey[food.key]?.amount ?: food.suggested)
                }
                item {
                    Hint("USDA FoodData Central · SR Legacy", Modifier.padding(vertical = 16.dp))
                    if (foods.size >= 50) Hint("Showing the closest matches. Add another word to narrow the results.")
                }
            } else if (hits == null) item {
                Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else if (local.isEmpty()) item {
                val empty = when {
                    query.isNotBlank() -> "No matches. Try a shorter name, scan a package, or enter the label above."
                    filter == Filter.Favorites -> "Tap the heart on a food to keep it here, or save a meal as a recipe."
                    filter == Filter.Custom -> "Foods you create and recipes you save will appear here."
                    else -> "Your recent foods will show up after your first meal."
                }
                Notice(empty, R.drawable.ic_salad)
            }
        }
    }
}

@Composable
private fun FoodRow(model: JournalModel, state: Loaded, food: Food, meal: Meal, amount: Double) {
    val pinned = state.timeline.saved.any { it.key == food.key && it.pinned }
    Row(
        Modifier.fillMaxWidth().clip(controlShape).clickable { model.push(Page.Portion(food, meal, amount)) }
            .padding(start = 1.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        FoodBadge(food)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(food.name, style = strong, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
                if (pinned) Box(Modifier.padding(start = 4.dp)) { Glyph(R.drawable.ic_heart, colors.berry, 17.dp, "Favorite") }
            }
            Text("${food.calories(amount).roundToInt()} kcal · ${food.portionLabel(amount)}", style = detail,
                color = colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (food.brand.isNotEmpty()) Hint(food.brand)
        }
        RoundButton(R.drawable.ic_plus, "Log ${food.name}", size = 35.dp, tint = colors.primary, fill = colors.tint(colors.primary)) {
            model.save(Entry(day = state.date, kind = Kind.Food, amount = amount, meal = meal, food = food), quick = true)
        }
    }
    Line(54.dp)
}

@Composable
fun FoodBadge(food: Food, large: Boolean = false) {
    val name = food.name.lowercase()
    val (icon, color) = when {
        food.source == Source.Recipe -> R.drawable.ic_chef_hat to colors.primary
        food.barcode != null -> R.drawable.ic_barcode to colors.primary
        "banana" in name -> R.drawable.ic_banana to colors.orange
        "egg" in name -> R.drawable.ic_egg_fried to colors.orange
        "apple" in name -> R.drawable.ic_apple to colors.berry
        "coff" in name || "tea," in name -> R.drawable.ic_coffee to colors.orange
        "milk" in name || "yogurt" in name -> R.drawable.ic_milk to colors.blue
        "chicken" in name || "turkey" in name -> R.drawable.ic_drumstick to colors.orange
        "nuts" in name || "almond" in name -> R.drawable.ic_nut to colors.orange
        "fish" in name || "salmon" in name || "tuna" in name -> R.drawable.ic_fish to colors.blue
        "rice" in name || "soup" in name -> R.drawable.ic_soup to colors.orange
        "beef" in name || "pork" in name -> R.drawable.ic_beef to colors.berry
        "bread" in name || "oat" in name || "cereal" in name -> R.drawable.ic_wheat to colors.orange
        "berr" in name || "grape" in name -> R.drawable.ic_grape to colors.purple
        "oran" in name -> R.drawable.ic_cherry to colors.orange
        "cake" in name || "biscuit" in name -> R.drawable.ic_cake_slice to colors.berry
        "carrot" in name -> R.drawable.ic_carrot to colors.orange
        "butter" in name -> R.drawable.ic_sandwich to colors.orange
        "avocado" in name || "spinach" in name -> R.drawable.ic_leaf to colors.primary
        else -> R.drawable.ic_salad to colors.primary
    }
    BadgeIcon(icon, color, if (large) 60.dp else 42.dp)
}

@Composable
fun FoodIdentity(food: Food) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(15.dp), verticalAlignment = Alignment.CenterVertically) {
        FoodBadge(food, large = true)
        Column(Modifier.weight(1f)) {
            Text(food.name, style = title)
            if (food.brand.isNotBlank()) Hint(food.brand)
            Hint(when (food.source) {
                Source.OpenFoodFacts -> "Open Food Facts · ${food.barcode}"
                Source.USDA -> "USDA FoodData Central"
                Source.Custom -> if (food.barcode == null) "Custom food" else "Custom food · ${food.barcode}"
                Source.Recipe -> "Saved recipe"
            })
        }
    }
}
