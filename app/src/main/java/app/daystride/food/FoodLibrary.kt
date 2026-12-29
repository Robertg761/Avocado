package app.daystride.food

import app.daystride.data.*
import java.io.Reader
import java.text.Normalizer
import java.util.Locale

class FoodLibrary(reader: Reader) {
    private val rows = reader.useLines { lines ->
        lines.map { row ->
            val name = row.substringAfter('\t').substringBefore('\t')
            words(name) to row
        }.toList()
    }

    fun search(query: String, limit: Int = 60): List<Food> {
        val terms = words(query)
        if (terms.isEmpty()) return rows.take(minOf(12, limit)).map { parseRow(it.second) }
        // Whole words first, then type-ahead matches. Preserve the staple order within each group.
        val whole = mutableListOf<String>()
        val prefix = mutableListOf<String>()
        for ((name, row) in rows) {
            if (terms.all { it in name }) {
                whole.add(row)
                if (whole.size >= limit) break
            } else if (prefix.size < limit && matches(name, terms)) prefix.add(row)
        }
        return (whole + prefix).take(limit).map(::parseRow)
    }

    companion object {
        private val separators = Regex("[^\\p{L}\\p{N}%]+")
        private val accents = Regex("\\p{M}+")
        private fun words(name: String): List<String> =
            Normalizer.normalize(name.lowercase(Locale.ROOT), Normalizer.Form.NFD)
                .replace(accents, "").replace(separators, " ").trim().split(' ').filter(String::isNotEmpty)
                .map { term ->
                    val singular = when {
                        term.length > 4 && term.endsWith("ies") -> term.dropLast(3) + "y"
                        term.endsWith("toes") || term.endsWith("ches") -> term.dropLast(2)
                        term.length > 3 && term.endsWith('s') && !term.endsWith("ss") && !term.endsWith("us") ->
                            term.dropLast(1)
                        else -> term
                    }
                    when (singular) {
                        "yoghurt" -> "yogurt"
                        "aubergine" -> "eggplant"
                        "courgette" -> "zucchini"
                        "garbanzo" -> "chickpea"
                        else -> singular
                    }
                }

        private fun matches(name: List<String>, terms: List<String>) = terms.all { term ->
            name.any { it.startsWith(term) || (term == "berry" && it.endsWith("berry")) }
        }

        fun matchSaved(query: String): (Food) -> Boolean {
            val terms = words(query)
            return { food ->
                terms.isEmpty() || matches(words("${food.name} ${food.brand} ${food.barcode.orEmpty()}"), terms)
            }
        }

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
