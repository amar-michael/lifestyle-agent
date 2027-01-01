package dev.lifestyleagent.core

import java.time.Instant
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ForecastTest {
    private fun at(h: Double) = Instant.parse("2026-01-10T00:00:00Z").plusSeconds((h * 3600).toLong())
    private fun left(now: Double, wake: Double?) = Forecast.awakeShareLeft(at(now), wake?.let(::at), at(24.0))

    @Test fun `a full day is ahead on waking early`() = assertEquals(1.0, left(7.0, 7.0))
    @Test fun `waking late leaves less movement`() = assertEquals(11.0 / 16, left(13.0, 13.0), 1e-9)
    @Test fun `it shrinks as the day passes`() = assertEquals(0.5, left(15.0, 7.0), 1e-9)
    @Test fun `hours asleep before waking do not count`() = assertEquals(10.0 / 16, left(5.0, 14.0), 1e-9)
    @Test fun `nothing is left at the end`() {
        assertEquals(0.0, left(23.5, 7.0))
        assertEquals(0.0, left(24.0, 13.0))
    }
    @Test fun `unknown waking counts until midnight`() = assertEquals(0.5, left(16.0, null), 1e-9)

    @Test fun `one hard day does not set the plan`() {
        val u = Forecast.usual(listOf(300.0, 1200.0, 250.0, -20.0, 280.0), listOf(LocalTime.of(8, 0), LocalTime.of(7, 0), LocalTime.of(13, 0)))
        assertEquals(280.0, u.activityKcal)
        assertEquals(LocalTime.of(8, 0), u.wake)
    }

    @Test fun `too few days say nothing`() = assertNull(Forecast.usual(listOf(300.0, 300.0), emptyList()).activityKcal)

    @Test fun `expected movement raises the target and the minimum still holds`() {
        val p = Profile(Sex.MALE, 40, 175.0, 80.0)
        val burn = Burn(400.0, 0.0, 0.0)
        val without = Budget.balance(p, burn, 0.5, emptyList(), 300)
        val with = Budget.balance(p, burn, 0.5, emptyList(), 300, expectedActivity = 900.0)
        assertEquals(without.expectedBurn + 900, with.expectedBurn, 1e-9)
        assertEquals(with.expectedBurn - 300, with.target, 1e-9)
        assertEquals(1500.0, without.target)
    }
}
