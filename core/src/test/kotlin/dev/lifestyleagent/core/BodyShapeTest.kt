package dev.lifestyleagent.core

import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BodyShapeTest {
    private val p = Profile(Sex.MALE, 40, 180.0, 80.0)
    private fun near(s: BodyShape, part: Int, y: Double) = s.parts[part].minBy { abs(it.y - y * s.heightCm) }

    @Test fun `measured girths are kept exactly`() {
        val s = BodyShape.of(p, mapOf(Girth.WAIST to 91.0, Girth.CHEST to 104.0, Girth.LEFT_THIGH to 58.0, Girth.RIGHT_THIGH to 60.0))
        assertEquals(91.0, near(s, 0, .615).girth, 1e-6)
        assertEquals(104.0, near(s, 0, .725).girth, 1e-6)
        assertEquals(58.0, near(s, 4, .480).girth, 1e-6)
        assertEquals(60.0, near(s, 5, .480).girth, 1e-6)
    }

    @Test fun `missing girths follow weight and sex`() {
        val waist = { x: Profile -> near(BodyShape.of(x, emptyMap()), 0, .615).girth }
        assertTrue(waist(p.copy(weightKg = 110.0)) > waist(p))
        assertTrue(waist(p.copy(sex = Sex.FEMALE)) < waist(p))
    }

    @Test fun `every girth is pointed at where it was measured`() {
        val cm = mapOf(
            Girth.WAIST to 91.0, Girth.HIP to 101.0, Girth.CHEST to 104.0, Girth.SHOULDER to 120.0, Girth.NECK to 39.0, Girth.LEFT_ARM to 33.0,
            Girth.RIGHT_ARM to 34.0, Girth.LEFT_THIGH to 58.0, Girth.RIGHT_THIGH to 59.0, Girth.LEFT_CALF to 38.0, Girth.RIGHT_CALF to 39.0,
        )
        val places = BodyShape.of(p, cm).places
        assertEquals(Girth.entries.toSet(), places.keys)
        cm.forEach { (part, value) -> assertEquals(value, places.getValue(part).girth, 1e-6, part.name) }
    }

    @Test fun `a slip of the tape is left out and reported`() {
        val s = BodyShape.of(p, mapOf(Girth.LEFT_THIGH to 25.0, Girth.RIGHT_THIGH to 58.0))
        assertEquals(setOf(Girth.LEFT_THIGH), s.doubtful)
        assertEquals(setOf(Girth.RIGHT_THIGH), s.measured)
        assertTrue(near(s, 4, .480).girth > 50)
    }

    @Test fun `extreme bodies can still be drawn`() {
        for (x in listOf(Profile(Sex.FEMALE, 20, 120.0, 35.0), Profile(Sex.MALE, 20, 230.0, 300.0), Profile(Sex.FEMALE, 20, 150.0, 250.0))) {
            for (girths in listOf(emptyMap(), Girth.entries.associateWith { 10.0 }, Girth.entries.associateWith { 250.0 })) {
                BodyShape.of(x, girths).parts.flatten().forEach { r ->
                    assertTrue(listOf(r.x, r.y, r.z).all { it.isFinite() } && r.a > 0 && r.b > 0)
                    assertTrue(r.y in -5.0..x.heightCm + 5)
                }
            }
        }
    }

    @Test fun `each part takes its newest value`() {
        val day = LocalDateTime.of(2026, 1, 1, 8, 0)
        val readings = listOf(
            GirthReading(day.plusDays(5), mapOf(Girth.WAIST to 90.0)),
            GirthReading(day, mapOf(Girth.WAIST to 95.0, Girth.CHEST to 100.0)),
        )
        assertEquals(mapOf(Girth.WAIST to 90.0, Girth.CHEST to 100.0), BodyShape.latest(readings))
    }
}
