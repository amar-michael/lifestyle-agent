package dev.lifestyleagent.core

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MealTimesTest {
    private val wake = Instant.parse("2026-01-10T08:10:00Z")

    @Test fun `six meals, three hours apart, from waking`() = assertEquals(
        listOf("08:10", "11:10", "14:10", "17:10", "20:10", "23:10"),
        MealTimes.from(wake).map { it.toString().substring(11, 16) },
    )

    @Test fun `a late start runs past midnight`() {
        val late = Instant.parse("2026-01-10T13:00:00Z")
        assertEquals(Instant.parse("2026-01-11T04:00:00Z"), MealTimes.from(late).last())
        assertTrue(MealTimes.isRunning(late, Instant.parse("2026-01-11T04:30:00Z")))
        assertFalse(MealTimes.isRunning(late, Instant.parse("2026-01-11T07:00:00Z")))
    }

    @Test fun `not running before waking`() = assertFalse(MealTimes.isRunning(wake, wake.minusSeconds(1)))

    @Test fun `bad settings are refused`() {
        assertFailsWith<IllegalArgumentException> { MealTimes.from(wake, meals = 0) }
    }
}
