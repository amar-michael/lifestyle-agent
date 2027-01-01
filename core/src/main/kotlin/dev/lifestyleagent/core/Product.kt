package dev.lifestyleagent.core

import kotlin.math.abs
import kotlin.math.roundToInt

/** Grams except [kcal]. A macro is null when the label was not read for it; it is never assumed to be zero. */
data class Nutrients(val kcal: Double, val protein: Double? = null, val carbs: Double? = null, val fat: Double? = null) {
    operator fun times(f: Double) = Nutrients(kcal * f, protein?.times(f), carbs?.times(f), fat?.times(f))

    /** One unknown part makes that total unknown. */
    operator fun plus(o: Nutrients) = Nutrients(kcal + o.kcal, add(protein, o.protein), add(carbs, o.carbs), add(fat, o.fat))

    private fun add(a: Double?, b: Double?) = if (a == null || b == null) null else a + b
}

/** Where the values come from, most reliable first. */
enum class Source { LABEL, TABLE, MODEL }

/**
 * A food with the values of its label, per 100 g.
 * [unitGrams] is the weight of one slice, egg or pack.
 * [cookedPer100] is how many grams 100 g weigh after cooking; set when the label is for the uncooked food.
 * [cookedEstimated] says that ratio was not weighed by the user. [reference] is the national database row used.
 */
data class Product(
    val id: Long,
    val name: String,
    val per100: Nutrients,
    val unitGrams: Double? = null,
    val cookedPer100: Double? = null,
    val cookedEstimated: Boolean = false,
    val source: Source = Source.LABEL,
    val reference: String? = null,
) {
    init {
        require(name.isNotBlank()) { "name" }
        require(per100.kcal in 0.0..900.0) { "kcal" } // pure fat is 900
        val macros = listOf(per100.protein, per100.carbs, per100.fat)
        require(macros.all { it == null || it in 0.0..100.0 } && macros.sumOf { it ?: 0.0 } <= 102.0) { "macros" }
        require(unitGrams == null || unitGrams in 0.1..5000.0) { "unitGrams" }
        require(cookedPer100 == null || cookedPer100 in 20.0..1000.0) { "cookedPer100" }
    }

    /**
     * True when calories are far from what the macros give (4, 4 and 9 per gram): usually a typing
     * mistake. Only a hint, since fibre, alcohol and sweeteners differ for good reasons.
     */
    val looksWrong: Boolean
        get() {
            val expected = 4 * (per100.protein ?: return false) + 4 * (per100.carbs ?: return false) + 9 * (per100.fat ?: return false)
            return abs(expected - per100.kcal) > maxOf(30.0, 0.25 * maxOf(expected, per100.kcal))
        }
}

/** [grams] as weighed. [cooked] says the weight is after cooking and must be converted to the label's state. */
data class Portion(val product: Product, val grams: Double, val cooked: Boolean = false) {
    init {
        require(grams > 0 && grams <= 5000) { "grams" }
        require(!cooked || product.cookedPer100 != null) { "no cooking ratio" }
    }

    val nutrients: Nutrients
        get() {
            val labelGrams = if (cooked) grams * 100 / product.cookedPer100!! else grams
            return product.per100 * (labelGrams / 100)
        }

    val text: String get() = "${product.name} ${grams.roundToInt()} גרם" + when { cooked -> " אחרי בישול"; product.cookedPer100 != null -> " לפני בישול"; else -> "" } + if (product.source == Source.MODEL) " (הערכה)" else ""
}

object Meals {
    /** The meal keeps its own numbers, so a later correction of a label does not rewrite past days. */
    fun of(portions: List<Portion>): Meal {
        require(portions.isNotEmpty()) { "empty meal" }
        val sum = portions.map { it.nutrients }.reduce(Nutrients::plus)
        return Meal(
            0, portions.joinToString(", ") { it.text },
            sum.kcal.roundToInt(), sum.protein?.roundToInt(), sum.carbs?.roundToInt(), sum.fat?.roundToInt(),
        )
    }
}
