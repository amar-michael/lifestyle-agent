package dev.lifestyleagent.core

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BodyLogTest {
    private fun day(n: Long) = Instant.parse("2026-01-01T07:00:00Z").plusSeconds(n * 86_400)
    private fun weight(v: Double) = BodyValue(BodyLog.WEIGHT, "weight", v, "kg")
    private fun muscle(v: Double, unit: String = "%") = BodyValue("builtin.muscle", "muscle", v, unit)

    @Test fun `change is newest minus first, in any input order`() {
        val t = BodyLog.trends(listOf(
            BodyReading(day(9), listOf(weight(78.5))), BodyReading(day(0), listOf(weight(80.0))), BodyReading(day(4), listOf(weight(81.0))),
        )).getValue(BodyLog.WEIGHT)
        assertEquals(78.5, t.latest.value)
        assertEquals(-1.5, t.change!!, 1e-9)
        assertEquals(day(0), t.startAt)
    }

    @Test fun `metric missing from the last weighing keeps its own last value`() {
        val t = BodyLog.trends(listOf(BodyReading(day(0), listOf(weight(80.0), muscle(40.0))), BodyReading(day(1), listOf(weight(79.0)))))
        assertEquals(day(0), t.getValue("builtin.muscle").latestAt)
        assertNull(t.getValue("builtin.muscle").change)
    }

    @Test fun `percent and kg are never subtracted`() = assertNull(
        BodyLog.trends(listOf(BodyReading(day(0), listOf(muscle(40.0))), BodyReading(day(1), listOf(muscle(33.0, "kg")))))
            .getValue("builtin.muscle").change,
    )

    @Test fun `a past day uses the weight known then`() {
        val all = listOf(BodyReading(day(0), listOf(weight(80.0))), BodyReading(day(5), listOf(weight(78.0))))
        assertEquals(80.0, BodyLog.weightBefore(all, day(3)))
        assertEquals(78.0, BodyLog.weightBefore(all, day(6)))
        assertNull(BodyLog.weightBefore(all, day(0)))
    }

    @Test fun `impossible or missing weight keeps the profile`() {
        val p = Profile(Sex.MALE, 30, 175.0, 80.0)
        assertEquals(78.0, p.withWeight(78.0).weightKg)
        assertEquals(80.0, p.withWeight(7.8).weightKg)
        assertEquals(80.0, p.withWeight(null).weightKg)
    }
}
