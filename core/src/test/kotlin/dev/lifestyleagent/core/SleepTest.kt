package dev.lifestyleagent.core

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Hours count from midnight of the tested day; negative hours are the evening before. */
class SleepTest {
    private fun at(h: Double) = Instant.parse("2026-01-10T00:00:00Z").plusSeconds((h * 3600).toLong())
    private fun range(a: Double, b: Double) = TimeRange(at(a), at(b))
    private val day = range(0.0, 24.0)

    @Test fun `night across midnight counts fully for the morning`() =
        assertEquals(480, Sleep.minutes(listOf(SleepSession(range(-1.0, 7.0))), day))

    @Test fun `tonight's sleep belongs to tomorrow`() =
        assertNull(Sleep.minutes(listOf(SleepSession(range(23.0, 31.0))), day))

    @Test fun `time awake is removed`() =
        assertEquals(450, Sleep.minutes(listOf(SleepSession(range(-1.0, 7.0), listOf(range(3.0, 3.5)))), day))

    @Test fun `same night from two apps counts once`() =
        assertEquals(480, Sleep.minutes(listOf(SleepSession(range(-1.0, 7.0)), SleepSession(range(-0.5, 6.5))), day))

    @Test fun `nap is added`() =
        assertEquals(510, Sleep.minutes(listOf(SleepSession(range(-1.0, 7.0)), SleepSession(range(14.0, 14.5))), day))

    @Test fun `no record is unknown, not zero`() = assertNull(Sleep.minutes(emptyList(), day))
}
