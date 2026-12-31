package dev.lifestyleagent.core

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Synthetic people only. */
class EnergyTest {
    private val man = Profile(Sex.MALE, 40, 180.0, 80.0)
    private fun at(h: Int, m: Int = 0) = Instant.parse("2026-01-10T00:00:00Z").plusSeconds(h * 3600L + m * 60L)
    private fun range(a: Int, b: Int) = TimeRange(at(a), at(b))

    @Test fun `resting burn follows Mifflin-St Jeor`() {
        assertEquals(1730.0, Energy.restingPerDay(man), 0.01)
        assertEquals(1564.0, Energy.restingPerDay(man.copy(sex = Sex.FEMALE)), 0.01)
    }

    @Test fun `midnight is zero and noon is half the resting day`() {
        assertEquals(0.0, Energy.burned(man, range(0, 0), 0, emptyList()).total, 0.01)
        assertEquals(865.0, Energy.burned(man, range(0, 12), 0, emptyList()).total, 0.01)
    }

    @Test fun `walking scales with steps`() {
        assertEquals(298.08, Energy.walking(man, 10_000), 0.01)
        assertEquals(0.0, Energy.walking(man, 0), 0.01)
    }

    @Test fun `workout time is not also counted as rest`() {
        val b = Energy.burned(man, range(0, 12), 0, listOf(Workout(range(8, 9), 500.0)))
        assertEquals(1730.0 * 11 / 24, b.resting, 0.01)
        assertEquals(1730.0 * 11 / 24 + 500, b.total, 0.01)
    }

    @Test fun `workout without calories stays as rest`() {
        val b = Energy.burned(man, range(0, 12), 0, listOf(Workout(range(8, 9), null)))
        assertEquals(865.0, b.total, 0.01)
    }

    @Test fun `overlapping workouts are joined and clipped to the day`() {
        val merged = Energy.merge(listOf(range(9, 11), range(8, 10), range(14, 30), range(25, 26)), range(0, 15))
        assertEquals(listOf(range(8, 11), range(14, 15)), merged)
    }

    @Test fun `impossible profile is rejected`() {
        assertFailsWith<IllegalArgumentException> { man.copy(weightKg = 5.0) }
    }
}
