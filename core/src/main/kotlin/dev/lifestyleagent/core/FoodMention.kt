package dev.lifestyleagent.core

enum class AmountUnit { GRAM, UNIT }

/**
 * One food the model found in a sentence. Values are only used when the food is not a saved product;
 * for a saved product the label always wins. Null means the user did not say.
 */
data class FoodMention(
    val productId: Long?,
    val name: String,
    val amount: Double?,
    val unit: AmountUnit?,
    val cooked: Boolean?,
    /** A typical serving as served, so after cooking. Offered for the user to confirm. */
    val typicalGrams: Double?,
    /** Estimated, per 100 g: before cooking when [cookedPer100] is set, otherwise as eaten. */
    val estimate: Nutrients?,
    val unitGrams: Double?,
    val cookedPer100: Double? = null,
    /** The measure the user used, for example "כוס" or "פרוסה". */
    val unitName: String? = null,
    val cooking: Cooking? = null,
    /** Words to look for in the national database. */
    val search: List<String> = emptyList(),
    val match: TableMatch? = null,
)

sealed interface Resolved {
    data class Ready(val portion: Portion) : Resolved
    /** Something that changes the result is missing: the amount, or dry against cooked. */
    data class Ask(val product: Product, val grams: Double?, val cooked: Boolean?) : Resolved
    data class Unknown(val name: String) : Resolved
}

object Mentions {
    /** The model's output is checked like any outside input: a made-up id or impossible numbers are not used. */
    fun resolve(m: FoodMention, products: List<Product>): Resolved {
        val product = products.find { it.id == m.productId }
            ?: m.match?.let { TableProducts.of(m.name.trim(), it, m.cooking, m.unitName) }
                ?.let { if (it.unitGrams == null && m.unitGrams != null && m.unitGrams in 0.1..5000.0) it.copy(unitGrams = m.unitGrams) else it }
            ?: m.estimate?.let { e ->
                val name = m.name.trim()
                val ratio = m.cookedPer100
                runCatching { Product(0, name, e, m.unitGrams, ratio, cookedEstimated = ratio != null, source = Source.MODEL) }
                    .recoverCatching { Product(0, name, e, null, ratio, cookedEstimated = ratio != null, source = Source.MODEL) }.getOrNull()
            }
            ?: return Resolved.Unknown(m.name)
        val said = when (m.unit) {
            AmountUnit.UNIT -> product.unitGrams?.let { u -> m.amount?.times(u) }
            else -> m.amount
        }
        val stateKnown = product.cookedPer100 == null || m.cooked != null
        val portion = if (said == null || !stateKnown) null else
            runCatching { Portion(product, said, product.cookedPer100 != null && m.cooked == true) }.getOrNull()
        return portion?.let { Resolved.Ready(it) }
            // A suggested serving is a cooked one; for an amount the user gave, the state stays open.
            ?: Resolved.Ask(
                product, (said ?: m.typicalGrams)?.takeIf { it > 0 && it <= 5000 },
                // Food that does not change in cooking has no state at all.
                if (product.cookedPer100 == null) null else m.cooked ?: if (said == null && m.typicalGrams != null) true else null,
            )
    }
}
