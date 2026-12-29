package app.daystride

import app.daystride.data.*
import app.daystride.food.*
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class FoodTest {
    private val file = File("src/main/assets/foods.tsv")

    @Test fun checkEveryOfflineFoodAndPortion() {
        val rows = file.readLines().map(FoodLibrary::parseRow)
        assertEquals(7793, rows.size)
        assertEquals(rows.size, rows.distinctBy { it.key }.size)
        rows.forEach {
            assertTrue(it.name, it.valid())
            assertEquals(Measure.Grams, it.unit)
            assertEquals(100.0, it.reference, 0.0)
            assertTrue(it.name, it.validAmount(it.suggested))
            for (portion in it.portions) {
                assertTrue(it.name, it.validAmount(portion.size))
                assertEquals(it.name, it.kcal * portion.size / 100, it.calories(portion.size), 1e-8)
            }
        }
    }

    @Test fun findStaplesBySeveralWords() {
        val library = file.reader().use(::FoodLibrary)
        assertEquals("Chicken breast, roasted", library.search("breast CHICKEN").first().name)
        val banana = library.search("bananas").first()
        assertEquals(118.0, banana.suggested, 0.001)
        assertEquals(105.02, banana.calories(banana.suggested), 0.001)
        assertEquals(171711, library.search("blueberry").first().fdcId)
        assertEquals(170894, library.search("greek yoghurt").first().fdcId)
        assertEquals(173904, library.search("oats").first().fdcId)
        assertEquals(170093, library.search("baked potatoes").first().fdcId)
        assertFalse(library.search("oats").any { it.name.contains("goat", true) })
        assertFalse(library.search("apple").any { it.name.startsWith("Pineapple") })
        assertTrue(FoodLibrary.matchSaved("cafe apples")(Food("Café apple pie", 300.0)))
    }

    @Test fun decodeRenderedBarcodesAndRotatedSensorBuffers() {
        val decoder = BarcodeDecoder()
        listOf(
            BarcodeFormat.EAN_13 to "3017620422003",
            BarcodeFormat.UPC_A to "036000291452",
            BarcodeFormat.EAN_8 to "96385074",
            BarcodeFormat.UPC_E to "04252614",
        ).forEach { (format, value) ->
            val output = if (format == BarcodeFormat.UPC_E) "042100005264" else value
            val bits = MultiFormatWriter().encode(value, format, 500, 230, mapOf(com.google.zxing.EncodeHintType.MARGIN to 24))
            val pixels = ByteArray(bits.width * bits.height)
            val rotated = ByteArray(pixels.size)
            for (y in 0 until bits.height) for (x in 0 until bits.width) {
                val color: Byte = if (bits[x, y]) 15 else 235.toByte()
                pixels[y * bits.width + x] = color
                rotated[x * bits.height + bits.height - y - 1] = color
            }
            assertEquals(format.name, output, decoder.decode(pixels, bits.width, bits.height))
            assertEquals(format.name, output, decoder.decode(rotated, bits.height, bits.width))
        }
        assertNull(decoder.decode(ByteArray(600 * 400), 600, 400))
        assertFalse(validBarcode("3017620422004"))
        assertFalse(validBarcode("../abc"))
    }

    @Test fun productLookupAndScaling() {
        val product = Products.parse("3017620422003", """
            {"product":{"product_name":"Example","brands":"ABC, other","serving_quantity":"30",
             "nutriments":{"energy-kcal_100g":"250","fat_100g":12.4,"carbohydrates_100g":2,
             "proteins_100g":2.5,"fiber_100g":0}}}
        """)!!
        assertEquals(75.0, product.calories(product.suggested), .001)
        assertEquals("ABC", product.brand)
        assertEquals(0.0, product.fiber!!, .001)
        assertNull(Products.parse("3017620422003", """{"status":0}"""))
        assertNull(Products.parse("3017620422003", """{"product":{"product_name":"No data","nutriments":{}}}"""))
        val drink = Products.parse("3017620422003", """
            {"product":{"product_name":"Juice","serving_size":"250 ml","serving_quantity":250,
            "nutriments":{"energy-kj_100g":418.4}}}
        """)!!
        assertEquals(250.0, drink.calories(drink.suggested), .01)
        assertEquals(Measure.Milliliters, drink.unit)
        assertNull(drink.protein)
    }

    @Test fun distinguishServingOnlyNutrition() {
        val food = Products.parse("3017620422003", """
            {"product":{"product_name":"Bar","nutriments":{"energy-kcal_serving":80}}}
        """)!!
        assertEquals(Measure.Servings, food.unit)
        assertEquals(160.0, food.calories(2.0), .01)
    }

    @Test fun useOneEnergyBasisForTheWholeScannedLabel() {
        val label = Products.parse("3017620422003", """
            {"product":{"product_name":"Cereal","serving_quantity":30,"serving_quantity_unit":"g",
            "nutriments":{"energy-kcal_100g":250,"energy-kj_100g":1045,"energy-kcal_serving":75,
                          "proteins_100g":10,"proteins_serving":3}}}
        """)!!
        val bowl = Entry(day = 1, kind = Kind.Food, amount = label.suggested * 2, food = label)
        assertEquals(150.0, bowl.calories, .001)
        assertEquals(6.0, Day(1, listOf(bowl), null).protein, .001)
        val servingOnly = Products.parse("3017620422003", """
            {"product":{"product_name":"Drink","serving_quantity":250,"serving_quantity_unit":"ml",
            "nutriments":{"energy_serving":418.4,"carbohydrates_serving":25}}}
        """)!!
        assertEquals(Measure.Milliliters, servingOnly.unit)
        assertEquals(50.0, servingOnly.calories(125.0), .001)
        assertEquals(100.0, servingOnly.calories(servingOnly.suggested), .001)
    }
}
