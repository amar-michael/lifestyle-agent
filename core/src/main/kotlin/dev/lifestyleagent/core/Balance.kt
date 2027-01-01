package dev.lifestyleagent.core

import java.time.Instant

/** Macros are null when unknown, so a missing value is never shown as zero. */
data class Meal(
    val id: Long,
    val name: String,
    val kcal: Int,
    val protein: Int? = null,
    val carbs: Int? = null,
    val fat: Int? = null,
    /** When it was eaten; null when unknown. */
    val at: Instant? = null,
)

/**
 * [now] is eaten minus burned so far: negative is a deficit.
 * [remaining] is what is left to eat today; negative means over the target.
 */
data class Balance(
    val eaten: Int,
    val burnedSoFar: Double,
    val expectedBurn: Double,
    val target: Double,
    val raisedToMinimum: Boolean,
    /** The part of [expectedBurn] that is movement not done yet. */
    val expectedActivity: Double = 0.0,
) {
    val now: Double get() = eaten - burnedSoFar
    val remaining: Double get() = target - eaten
}

object Budget {
    /** Positive is a deficit, negative a surplus. */
    val DEFICIT_RANGE = -500..750

    /** Common lower limits for eating without professional supervision. */
    fun minimumIntake(sex: Sex): Double = if (sex == Sex.MALE) 1500.0 else 1200.0

    /**
     * Expected burn is what was burned so far, rest until midnight, and [expectedActivity]: the usual
     * movement for the waking hours left (see [Forecast]). An unusual workout counts only once it is done.
     */
    fun balance(p: Profile, burn: Burn, dayFractionLeft: Double, meals: List<Meal>, deficit: Int, expectedActivity: Double = 0.0): Balance {
        require(deficit in DEFICIT_RANGE) { "deficit" }
        require(dayFractionLeft in 0.0..1.0) { "dayFractionLeft" }
        require(expectedActivity >= 0) { "expectedActivity" }
        val expected = burn.total + Energy.restingPerDay(p) * dayFractionLeft + expectedActivity
        val wanted = expected - deficit
        val minimum = minimumIntake(p.sex)
        return Balance(
            eaten = meals.sumOf { it.kcal },
            burnedSoFar = burn.total,
            expectedBurn = expected,
            target = maxOf(wanted, minimum),
            raisedToMinimum = wanted < minimum,
            expectedActivity = expectedActivity,
        )
    }
}
