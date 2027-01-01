package dev.lifestyleagent.core

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Planned hours here are 8, 11, 14, 17, 20 and 23. */
class DayPlanTest {
    private fun at(h: Double) = Instant.parse("2026-01-10T00:00:00Z").plusSeconds((h * 3600).toLong())
    private val times = MealTimes.from(at(8.0))
    private fun meal(h: Double?, id: Long = 1) = Meal(id, "m$id", 300, at = h?.let(::at))
    private fun next(now: Double, vararg meals: Meal) = DayPlan.of(times, meals.toList(), at(now)).find { it.state == MealState.NEXT }?.time

    @Test fun `first meal is next on waking`() = assertEquals(at(8.0), next(8.0))
    @Test fun `a meal eaten early or late uses up its hour`() {
        assertEquals(at(14.0), next(10.2, meal(10.1)))
        assertEquals(at(17.0), next(14.9, meal(14.8)))
    }
    @Test fun `a late meal stays next for a while, then is skipped`() {
        assertEquals(at(11.0), next(12.0))
        assertEquals(at(14.0), next(12.6))
    }
    @Test fun `several foods at one hour are one meal`() {
        val e = DayPlan.of(times, listOf(meal(11.2, 2), meal(11.0, 1)), at(12.0)).single { it.state == MealState.EATEN }
        assertEquals(listOf(1L, 2L), e.meals.map { it.id })
    }
    @Test fun `food after midnight does not use up the first meal`() {
        val plan = DayPlan.of(times, listOf(meal(1.0)), at(8.0))
        assertEquals(at(8.0), plan.first { it.state == MealState.NEXT }.time)
        assertEquals(false, plan.first().planned)
    }
    @Test fun `a meal without an hour is kept and changes nothing`() {
        val plan = DayPlan.of(times, listOf(meal(null)), at(8.0))
        assertNull(plan.first().time)
        assertEquals(6, plan.count { it.planned })
        assertEquals(at(8.0), next(8.0, meal(null)))
    }
    @Test fun `what is left is shared by the meals ahead`() {
        val plan = DayPlan.of(times, listOf(meal(8.0), meal(11.0, 2)), at(11.5))
        assertEquals(300, DayPlan.perMeal(plan, 1200.0))
        assertEquals(0, DayPlan.perMeal(plan, -50.0))
        assertNull(DayPlan.perMeal(DayPlan.of(times, emptyList(), at(25.0)), 500.0))
    }
    @Test fun `a past day has no plan`() = assertEquals(1, DayPlan.of(emptyList(), listOf(meal(9.0)), at(40.0)).size)
}
