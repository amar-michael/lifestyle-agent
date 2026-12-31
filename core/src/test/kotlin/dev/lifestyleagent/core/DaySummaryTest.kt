package dev.lifestyleagent.core

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DaySummaryTest {
    private val saved = DaySummary(LocalDate.of(2026, 1, 10), burned = 2200.0, steps = 5000, deficit = 300)

    @Test fun `late steps correct a finished day and keep its goal`() {
        val fresh = saved.copy(burned = 2220.0, steps = 5500, deficit = 500)
        val result = DaySummary.latest(saved, fresh)
        assertEquals(5500, result.steps)
        assertEquals(2220.0, result.burned, 0.01)
        assertEquals(300, result.deficit)
    }

    @Test fun `saved day survives when the source lost its data`() {
        assertEquals(saved, DaySummary.latest(saved, saved.copy(burned = 1700.0, steps = 0)))
    }

    @Test fun `saved sleep is kept when a later reading has none`() {
        val slept = saved.copy(sleepMinutes = 400)
        assertEquals(400, DaySummary.latest(slept, saved).sleepMinutes)
        assertEquals(420, DaySummary.latest(slept, saved.copy(sleepMinutes = 420)).sleepMinutes)
    }

    @Test fun `first reading is kept as is`() = assertEquals(saved, DaySummary.latest(null, saved))

    @Test fun `no result without logged meals`() {
        assertNull(saved.result)
        assertEquals(-300.0, saved.copy(eaten = 1900).result!!, 0.01)
    }
}
