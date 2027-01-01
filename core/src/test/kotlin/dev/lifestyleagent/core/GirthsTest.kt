package dev.lifestyleagent.core

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** All measurements here are invented. */
class GirthsTest {
    private val header = listOf("Time", "Waist", "Hip", "L Arm", "Waist-to-Hip Ratio")

    @Test fun `reads values and skips empty ones`() {
        val t = Girths.parse(listOf(header, listOf("2026-01-02 08:30", "90.5 cm", "-- cm", "33 cm", "0")))
        assertEquals(mapOf(Girth.WAIST to 90.5, Girth.LEFT_ARM to 33.0), t.readings.single().cm)
        assertEquals("2026-01-02T08:30", t.readings.single().time.toString())
        assertEquals(0, t.ignored)
    }

    @Test fun `a closed tape is not a measurement`() {
        val t = Girths.parse(listOf(header, listOf("2026-01-02 08:30", "1.8 cm", "1.8 cm", "1.8 cm", "1.0")))
        assertEquals(emptyList(), t.readings)
        assertEquals(3, t.ignored)
    }

    @Test fun `inches become centimetres`() = assertEquals(
        88.9, Girths.parse(listOf(header, listOf("2026-01-02 08:30", "35 in"))).readings.single().cm.getValue(Girth.WAIST), 1e-9,
    )

    @Test fun `another table is refused`() {
        assertFailsWith<IllegalArgumentException> { Girths.parse(listOf(listOf("Date", "Amount"))) }
        assertFailsWith<IllegalArgumentException> { Girths.parse(emptyList()) }
    }

    @Test fun `xls round trip`() {
        val rows = listOf(header, listOf("2026-01-02 08:30", "90.5 cm", "-- cm", "33 cm", "היקף"))
        assertEquals(rows, Xls.firstSheet(xls(rows, partSize = 8000)))
    }

    @Test fun `long text table split in the middle of texts`() {
        val rows = listOf(header) + List(400) { listOf("2026-01-02 08:30", "$it.5 cm", "x$it", "-- cm", "0") }
        assertEquals(rows, Xls.firstSheet(xls(rows, partSize = 101)))
    }

    @Test fun `damaged or foreign files fail cleanly`() {
        val good = xls(listOf(header), partSize = 8000)
        assertFailsWith<IllegalArgumentException> { Xls.firstSheet("Time,Waist\n".repeat(200).toByteArray()) }
        assertFailsWith<IllegalArgumentException> { Xls.firstSheet(ByteArray(0)) }
        assertFailsWith<IllegalArgumentException> { Xls.firstSheet(good.copyOf(1100)) }
        for (i in good.indices step 7) { // any other exception type fails the test
            try { Xls.firstSheet(good.copyOf().also { it[i] = (it[i] + 77).toByte() }) } catch (e: IllegalArgumentException) { }
        }
    }

    // --- builds a small xls file ---

    private fun le(size: Int, fill: ByteBuffer.() -> Unit): ByteArray =
        ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN).apply(fill).array()

    private fun record(type: Int, data: ByteArray) = le(4) { putShort(type.toShort()); putShort(data.size.toShort()) } + data

    /** Text table cut into parts of about [partSize] bytes; a cut inside a text repeats the width flag. */
    private fun textTable(texts: List<String>, partSize: Int): ByteArray {
        val parts = mutableListOf(ByteArrayOutputStream())
        parts.last().write(le(8) { putInt(texts.size); putInt(texts.size) })
        for (t in texts) {
            if (parts.last().size() + 5 > partSize) parts += ByteArrayOutputStream()
            parts.last().write(le(3) { putShort(t.length.toShort()); put(1) })
            for (c in t) {
                if (parts.last().size() + 2 > partSize) parts += ByteArrayOutputStream().apply { write(1) }
                parts.last().write(le(2) { putChar(c) })
            }
        }
        return parts.mapIndexed { i, p -> record(if (i == 0) 0xFC else 0x3C, p.toByteArray()) }.reduce(ByteArray::plus)
    }

    private fun xls(rows: List<List<String>>, partSize: Int): ByteArray {
        val bof = record(0x809, ByteArray(16))
        val eof = record(0x0A, ByteArray(0))
        val labels = ByteArrayOutputStream()
        var n = 0
        rows.forEachIndexed { y, row ->
            row.indices.forEach { x -> labels.write(record(0xFD, le(10) { putShort(y.toShort()); putShort(x.toShort()); putShort(0); putInt(n++) })) }
        }
        val content = bof + textTable(rows.flatten(), partSize) + eof + bof + labels.toByteArray() + eof
        val sectors = maxOf(8, (content.size + 511) / 512)
        val tables = (sectors + 1 + 127) / 128 + 1
        // Layout: workbook sectors, one directory sector, then the sector table.
        val next = IntArray(tables * 128) { -1 }
        for (i in 0 until sectors) next[i] = if (i == sectors - 1) -2 else i + 1
        next[sectors] = -2
        for (i in 0 until tables) next[sectors + 1 + i] = -3
        val head = le(512) {
            putLong(0, 0xE11AB1A1E011CFD0uL.toLong()); putShort(30, 9); putInt(44, tables); putInt(48, sectors); putInt(56, 4096)
            for (i in 0 until 109) putInt(76 + 4 * i, if (i < tables) sectors + 1 + i else -1)
        }
        val directory = le(512) {
            put("Workbook".toByteArray(Charsets.UTF_16LE)); putShort(64, 18); putInt(116, 0); putInt(120, sectors * 512)
        }
        return head + content.copyOf(sectors * 512) + directory + le(tables * 512) { next.forEach { putInt(it) } }
    }
}
