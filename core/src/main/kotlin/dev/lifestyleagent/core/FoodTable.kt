package dev.lifestyleagent.core

/** One food of the national nutrition database, per 100 g. [units] maps a measure such as "כוס" to grams. */
data class TableFood(val code: Int, val name: String, val per100: Nutrients, val units: Map<String, Double>) {
    /** The database writes the state into the name. */
    val uncooked: Boolean = UNCOOKED.containsMatchIn(name)

    /** "פרוסה" finds "פרוסה בינונית" when there is no plain one. */
    fun unitGrams(unit: String?): Double? {
        val wanted = unit?.trim()?.ifEmpty { null } ?: return null
        return units[wanted] ?: units["$wanted בינונית"] ?: units["$wanted בינוני"]
            ?: units.entries.firstOrNull { it.key.startsWith("$wanted ") }?.value
    }

    private companion object {
        /** Whole words: "נא" (raw) must not match "נאכל" (eaten). */
        val UNCOOKED = Regex("(?<!\\p{L})(לא מבושלת?|לא מבושלים|יבשה?|יבשים|נא|נאה|לפני)(?!\\p{L})")
    }
}

/** Search in memory: about 4,600 foods, no network. It only suggests; the model picks from the result. */
class FoodTable(val foods: List<TableFood>) {
    private val byCode = foods.associateBy { it.code }
    private val words = foods.map { it to words(it.name) }

    operator fun get(code: Int?): TableFood? = byCode[code]

    /** Best matches for any of the [phrases], best first. */
    fun search(phrases: List<String>, limit: Int, filter: (TableFood) -> Boolean = { true }): List<TableFood> {
        val queries = phrases.map(::words).filter { it.isNotEmpty() }
        // Toasted, fried, dried or special food has different values, so it is offered only when it was said.
        val unsaid = SPECIAL.filter { stem -> phrases.none { stem in it } }
        fun plain(f: TableFood) = unsaid.none { it in f.name }
        val matches = words.asSequence().filter { filter(it.first) }
            .map { (food, name) -> food to queries.sumOf { score(it, name) } }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }.map { it.first }.toList()
        return matches.filter(::plain).ifEmpty { matches }.take(limit)
    }

    private fun score(query: List<String>, name: List<String>): Double {
        var sum = 0.0
        for (q in query) {
            sum += name.withIndex().maxOfOrNull { (i, n) ->
                val match = when {
                    n == q -> 3.0
                    q.length >= 3 && n.startsWith(q) || n.length >= 3 && q.startsWith(n) -> 2.0
                    q.length >= 4 && q in n -> 1.0
                    else -> 0.0
                }
                match * when { i == 0 -> 1.5; i < 3 -> 1.3; else -> 1.0 } // the first words say what the food is
            } ?: 0.0
        }
        if (sum == 0.0) return 0.0
        return sum / query.size - minOf(name.size, 8) * 0.03 // simple foods before recipes; a long list of brands is not a recipe
    }

    companion object {
        private val SPECIAL = listOf("קלוי", "מטוגנ", "מטוגן", "מיובש", "אבקה", "אבקת", "ללא גלוטן")

        private fun words(text: String) =
            text.replace(Regex("[\"'׳״`]"), "").split(Regex("[^\\p{L}\\p{N}%.]+")).filter { it.length > 1 }

        /** Lines of code, name, kcal, protein, carbs, fat, units; a broken line is skipped. */
        fun parse(lines: Sequence<String>): FoodTable = FoodTable(lines.mapNotNull { line ->
            val c = line.split('\t')
            if (c.size != 7) return@mapNotNull null
            val code = c[0].toIntOrNull() ?: return@mapNotNull null
            val kcal = c[2].toDoubleOrNull() ?: return@mapNotNull null
            val units = c[6].split(';').mapNotNull { u ->
                val (name, grams) = u.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
                grams.toDoubleOrNull()?.let { name to it }
            }.toMap()
            TableFood(code, c[1], Nutrients(kcal, c[3].toDoubleOrNull(), c[4].toDoubleOrNull(), c[5].toDoubleOrNull()), units)
        }.toList())
    }
}

/** Which table foods a mention was matched to. For food that changes in cooking there may be one of each state. */
data class TableMatch(val asEaten: TableFood? = null, val uncooked: TableFood? = null, val cooked: TableFood? = null)

object TableProducts {
    /** Null when nothing fits. Values always come from the table; the ratio too, when it has both states. */
    fun of(name: String, match: TableMatch, cooking: Cooking?, unit: String?): Product? {
        val raw = match.uncooked
        val cooked = match.cooked
        val served = match.asEaten ?: cooked ?: raw ?: return null
        val grams = served.unitGrams(unit)
        return runCatching {
            if (cooking == null || (raw == null && cooked == null)) {
                return@runCatching Product(0, name, served.per100, grams, source = Source.TABLE, reference = served.name)
            }
            val typical = cooking.cookedPer100
            val own = if (raw != null && cooked != null && cooked.per100.kcal > 0) raw.per100.kcal * 100 / cooked.per100.kcal else typical
            // Far from the usual ratio means the two rows are not the same food; the cooked row is the safer one.
            val fits = own in typical * 0.65..typical * 1.5
            val ratio = if (fits) own else typical
            val base = if (raw != null && (cooked == null || fits)) raw.per100 else cooked!!.per100 * (ratio / 100)
            Product(
                0, name, base, grams, ratio, cookedEstimated = true, source = Source.TABLE,
                reference = listOfNotNull(cooked?.name, raw?.name?.takeIf { cooked == null }).first(),
            )
        }.getOrNull()
    }
}
