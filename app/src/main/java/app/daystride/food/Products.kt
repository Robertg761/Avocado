package app.daystride.food

import app.daystride.data.*
import kotlinx.serialization.json.*

/** Validate the retail GTIN check digit before a network request, including typed values. */
fun validBarcode(code: String): Boolean {
    if (code.length !in listOf(8, 12, 13, 14) || !code.all { it in '0'..'9' }) return false
    return code.reversed().mapIndexed { i, c -> c.digitToInt() * if (i % 2 == 0) 1 else 3 }.sum() % 10 == 0
}

object Products {
    private const val FIELDS = "product_name,product_name_en,brands,nutriments,serving_size," +
        "serving_quantity,serving_quantity_unit,product_quantity_unit,nutrition_data_per"

    fun fetch(code: String): Food? {
        require(validBarcode(code))
        return try {
            parse(code, getJson("https://world.openfoodfacts.org/api/v2/product/$code.json?fields=$FIELDS"))
        } catch (e: HttpFailure) {
            if (e.status == 404) null else throw e
        }
    }

    fun parse(code: String, json: String): Food? {
        val product = Json.parseToJsonElement(json).jsonObject["product"] as? JsonObject ?: return null
        val values = product["nutriments"] as? JsonObject ?: return null
        fun JsonObject.string(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty().trim()
        fun JsonObject.number(key: String) = string(key).toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
        fun energy(basis: String) = values.number("energy-kcal_$basis")
            ?: values.number("energy-kj_$basis")?.div(4.184)
            ?: values.number("energy_$basis")?.div(4.184)

        val name = product.string("product_name_en").ifBlank { product.string("product_name") }
        if (name.isBlank()) return null
        val basis = if (energy("100g") != null) "100g" else "serving"
        val kcal = energy(basis) ?: return null
        val size = product.number("serving_quantity")?.takeIf { it in 0.01..10000.0 }
        val liquid = listOf("product_quantity_unit", "serving_quantity_unit").any {
            product.string(it).lowercase() in setOf("ml", "l", "cl")
        } || product.string("serving_size").contains("ml", ignoreCase = true)
        val unit = when {
            basis == "serving" && size == null -> Measure.Servings
            liquid -> Measure.Milliliters
            else -> Measure.Grams
        }
        val portion = if (size == null) emptyList() else listOf(Portion("Serving", size))
        return Food(
            name = name.take(300), kcal = kcal, protein = values.number("proteins_$basis"),
            carbs = values.number("carbohydrates_$basis"), fat = values.number("fat_$basis"),
            fiber = values.number("fiber_$basis"), reference = if (basis == "100g") 100.0 else size ?: 1.0,
            unit = unit, portions = portion, barcode = code, source = Source.OpenFoodFacts,
            brand = product.string("brands").substringBefore(',').take(200),
        ).takeIf { it.valid() && it.validAmount(it.suggested) }
    }
}
