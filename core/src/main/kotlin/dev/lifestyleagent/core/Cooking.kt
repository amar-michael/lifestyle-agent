package dev.lifestyleagent.core

/**
 * Typical weight of 100 g after cooking. Kept in code because a model's own number was far off in practice:
 * the model only names the kind. Rounded from usual calories per 100 g before and after cooking; the real
 * ratio depends on water and time, so it is always shown as an estimate.
 */
enum class Cooking(val cookedPer100: Double) {
    RICE(280.0), PASTA(235.0), LEGUMES(260.0), GRAINS(320.0), POULTRY(70.0), MEAT(70.0), FISH(80.0);

    /** Sold dry and takes in water, so dry and cooked calories are far apart. */
    private val dry get() = cookedPer100 > 100

    /** True when [kcal] per 100 g can only be the cooked food: dry ones have over 300, cooked ones under 200. */
    fun isCookedValue(kcal: Double) = dry && kcal < DRY_LIMIT

    /**
     * [values] per 100 g brought to the uncooked state. For dry foods the number itself decides, because a
     * model mixes the two up; for meat and fish the states overlap, so [statedCooked] is used.
     */
    fun uncooked(values: Nutrients, statedCooked: Boolean): Nutrients =
        if (if (dry) isCookedValue(values.kcal) else statedCooked) values * (cookedPer100 / 100) else values

    companion object {
        private const val DRY_LIMIT = 230.0

        /** Null for anything else, including kinds a model makes up. */
        fun of(kind: String?): Cooking? = entries.find { it.name.equals(kind, ignoreCase = true) }
    }
}
