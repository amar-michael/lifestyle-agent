package dev.lifestyleagent.core

import kotlin.math.roundToInt

/** Daily grams. */
data class MacroTargets(val protein: Int, val carbs: Int, val fat: Int) {
    val kcal: Int get() = protein * 4 + carbs * 4 + fat * 9
}

/** Grams the user chose; null leaves that one to [Macros]. */
data class MacroGoals(val protein: Int? = null, val carbs: Int? = null, val fat: Int? = null) {
    init {
        require(protein == null || protein in 20..400) { "protein" }
        require(carbs == null || carbs in 0..800) { "carbs" }
        require(fat == null || fat in 20..250) { "fat" }
    }
}

/** What was eaten; [complete] is false when some meal was logged without this value. */
data class MacroEaten(val grams: Int, val complete: Boolean) {
    companion object {
        fun of(meals: List<Meal>, value: (Meal) -> Int?): MacroEaten {
            val known = meals.mapNotNull(value)
            return MacroEaten(known.sum(), known.size == meals.size)
        }
    }
}

/** General starting points for healthy, active adults. Not suitable with kidney disease or a prescribed diet. */
object Macros {
    private const val PROTEIN_PER_KG = 1.6
    /** A deficit needs a little more, to protect muscle. */
    private const val PROTEIN_PER_KG_DEFICIT = 1.8
    private const val FAT_SHARE = 0.30
    /** The body needs some fat even when the other goals leave no room for it. */
    private const val MIN_FAT_PER_KG = 0.6

    /**
     * Protein by body weight, fat as a share of calories, and carbs fill the rest of [kcal].
     * A chosen goal is kept as is; when carbs are chosen and fat is not, fat fills the rest.
     */
    fun targets(p: Profile, kcal: Double, deficit: Int, goals: MacroGoals = MacroGoals()): MacroTargets {
        // Body fat does not need protein, so weight counts only up to a BMI of 25.
        val metres = p.heightCm / 100
        val weight = minOf(p.weightKg, 25 * metres * metres)
        val protein = goals.protein?.toDouble() ?: weight * if (deficit > 0) PROTEIN_PER_KG_DEFICIT else PROTEIN_PER_KG
        val fat = goals.fat?.toDouble()
            ?: goals.carbs?.let { ((kcal - protein * 4 - it * 4) / 9).coerceAtLeast(weight * MIN_FAT_PER_KG) }
            ?: (kcal * FAT_SHARE / 9)
        val carbs = goals.carbs?.toDouble() ?: ((kcal - protein * 4 - fat * 9) / 4).coerceAtLeast(0.0)
        return MacroTargets(protein.roundToInt(), carbs.roundToInt(), fat.roundToInt())
    }
}
