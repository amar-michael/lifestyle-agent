package dev.lifestyleagent.core

import java.time.Duration
import java.time.Instant

/** When to eat: the first meal on waking, then one every [GAP]. What to eat comes from the weekly menu. */
object MealTimes {
    const val MEALS = 6
    val GAP: Duration = Duration.ofHours(3)

    fun from(wake: Instant, meals: Int = MEALS, gap: Duration = GAP): List<Instant> {
        require(meals in 1..10) { "meals" }
        require(!gap.isNegative && !gap.isZero) { "gap" }
        return List(meals) { wake.plus(gap.multipliedBy(it.toLong())) }
    }

    /** True until one [gap] after the last meal; after that the plan belongs to a day that is over. */
    fun isRunning(wake: Instant, now: Instant, meals: Int = MEALS, gap: Duration = GAP): Boolean =
        now >= wake && now < wake.plus(gap.multipliedBy(meals.toLong()))
}
