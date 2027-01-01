package dev.lifestyleagent.core

import java.time.Duration
import java.time.Instant
import kotlin.math.roundToInt

enum class MealState { EATEN, MISSED, NEXT, LATER }

/** One line of the day. [time] is null only for a meal logged without an hour; [planned] is false for an extra meal. */
data class PlanEntry(val time: Instant?, val state: MealState, val meals: List<Meal> = emptyList(), val planned: Boolean = true)

/** Puts what was eaten on the planned hours, so the next meal follows what really happened. */
object DayPlan {
    /**
     * A meal takes the planned hour nearest to it, up to half a [gap] away; anything else is an extra.
     * The next meal is the first free hour after the last one eaten that is not long gone.
     */
    fun of(times: List<Instant>, meals: List<Meal>, now: Instant, gap: Duration = MealTimes.GAP): List<PlanEntry> {
        val half = gap.dividedBy(2)
        val (timed, untimed) = meals.partition { it.at != null }
        val bySlot = timed.groupBy { m ->
            times.indices.minByOrNull { Duration.between(times[it], m.at).abs() }
                ?.takeIf { Duration.between(times[it], m.at).abs() <= half }
        }
        val lastEaten = bySlot.keys.filterNotNull().maxOrNull() ?: -1
        val next = times.indices.firstOrNull { it > lastEaten && times[it].plus(half) > now }
        val slots = times.mapIndexed { i, t ->
            val eaten = bySlot[i].orEmpty().sortedBy { it.at }
            when {
                eaten.isNotEmpty() -> PlanEntry(eaten.first().at, MealState.EATEN, eaten)
                i == next -> PlanEntry(t, MealState.NEXT)
                next != null && i > next -> PlanEntry(t, MealState.LATER)
                else -> PlanEntry(t, MealState.MISSED)
            }
        }
        val extras = bySlot[null].orEmpty().map { PlanEntry(it.at, MealState.EATEN, listOf(it), planned = false) }
        return untimed.map { PlanEntry(null, MealState.EATEN, listOf(it), planned = false) } + (slots + extras).sortedBy { it.time }
    }

    /** What is left to eat, shared by the meals still ahead. Null when none is ahead. */
    fun perMeal(entries: List<PlanEntry>, remaining: Double): Int? {
        val ahead = entries.count { it.state == MealState.NEXT || it.state == MealState.LATER }
        return if (ahead == 0) null else (remaining.coerceAtLeast(0.0) / ahead / 10).roundToInt() * 10
    }
}
