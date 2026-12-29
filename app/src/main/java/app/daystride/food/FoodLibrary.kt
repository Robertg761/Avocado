package app.daystride.food

import app.daystride.data.*
import java.io.Reader
import java.text.Normalizer
import java.util.Locale

class FoodLibrary(reader: Reader) {
    private val rows = reader.useLines { lines ->
        lines.map { row ->
            val name = row.substringAfter('\t').substringBefore('\t')
            normalize(name) to row
        }.toList()
    }

    fun search(query: String, limit: Int = 60): List<Food> {
        val tokens = normalize(query).split(' ').filter { it.isNotEmpty() }
            .map { if (it.length > 3 && it.endsWith("s")) it.dropLast(1) else it }
        return rows.asSequence()
            .filter { (name, _) -> tokens.all { it in name } }
            .take(if (tokens.isEmpty()) 12 else limit)
            .map { parseRow(it.second) }.toList()
    }

    companion object {
        private val separators = Regex("[^a-z0-9%]+")
        fun normalize(name: String) = Normalizer.normalize(name.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "").replace(separators, " ").trim()

        internal fun parseRow(row: String): Food {
            val raw = row.split('\t')
            val portions = (7 until raw.lastIndex step 2).map { Portion(raw[it], raw[it + 1].toDouble()) }
            return Food(
                name = raw[1], kcal = raw[2].toDouble(), protein = raw[3].toDoubleOrNull(),
                carbs = raw[4].toDoubleOrNull(), fat = raw[5].toDoubleOrNull(), fiber = raw[6].toDoubleOrNull(),
                source = Source.USDA, fdcId = raw[0].toInt(), portions = portions,
            )
        }
    }
}
