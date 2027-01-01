package dev.lifestyleagent.core

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Minimal reader for old Excel (.xls, BIFF8) files: text and plain numbers of the first sheet.
 * Some apps export this format under a .csv name. Anything unexpected throws [IllegalArgumentException].
 */
object Xls {
    private const val MAX_BYTES = 5_000_000
    private const val EOF = 0x0A
    private const val CONTINUE = 0x3C
    private const val SST = 0xFC
    private const val LABEL_SST = 0xFD
    private const val NUMBER = 0x203
    private const val MAX_ROWS = 20_000
    private const val MAX_COLUMNS = 256

    fun firstSheet(bytes: ByteArray): List<List<String>> = try {
        require(bytes.size in 1024..MAX_BYTES) { "size" }
        cells(workbook(ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)))
    } catch (e: IndexOutOfBoundsException) {
        throw IllegalArgumentException("damaged file", e)
    } catch (e: java.nio.BufferUnderflowException) {
        throw IllegalArgumentException("damaged file", e)
    }

    /** The file is a small file system (sectors linked through a table); pulls out the "Workbook" stream. */
    private fun workbook(b: ByteBuffer): ByteBuffer {
        require(b.getLong(0) == 0xE11AB1A1E011CFD0uL.toLong()) { "not an xls file" }
        val shift = b.getShort(30).toInt()
        require(shift == 9 || shift == 12) { "sector size" }
        val size = 1 shl shift
        val tableSectors = b.getInt(44)
        require(tableSectors in 1..109) { "sector table" }
        fun offset(sector: Int) = Math.multiplyExact(Math.addExact(sector, 1), size)
        val next = IntArray(tableSectors * size / 4)
        for (t in 0 until tableSectors) {
            val from = offset(b.getInt(76 + 4 * t))
            for (i in 0 until size / 4) next[t * size / 4 + i] = b.getInt(from + 4 * i)
        }
        fun stream(first: Int): ByteBuffer {
            val order = mutableListOf<Int>()
            var s = first
            while (s >= 0) {
                require(order.size < next.size) { "sector loop" }
                order += s
                s = next[s]
            }
            val out = ByteArray(order.size * size)
            order.forEachIndexed { i, sector ->
                val from = offset(sector)
                require(from >= 0 && from < b.capacity()) { "sector" }
                System.arraycopy(b.array(), from, out, i * size, minOf(size, b.capacity() - from))
            }
            return ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        }
        val directory = stream(b.getInt(48))
        for (e in 0 until directory.capacity() / 128) {
            val at = e * 128
            val nameBytes = directory.getShort(at + 64).toInt()
            if (nameBytes !in 2..64) continue
            if (String(directory.array(), at, nameBytes - 2, Charsets.UTF_16LE) != "Workbook") continue
            // Smaller streams are stored differently; known exporters pad to this size.
            require(directory.getInt(at + 120) >= b.getInt(56)) { "small stream" }
            return stream(directory.getInt(at + 116))
        }
        throw IllegalArgumentException("no workbook")
    }

    private fun cells(w: ByteBuffer): List<List<String>> {
        var texts = emptyList<String>()
        val rows = sortedMapOf<Int, MutableMap<Int, String>>()
        fun put(at: Int, value: String) {
            val row = w.getShort(at).toInt() and 0xFFFF
            val column = w.getShort(at + 2).toInt() and 0xFFFF
            require(row < MAX_ROWS && column < MAX_COLUMNS) { "too large" }
            rows.getOrPut(row) { mutableMapOf() }[column] = value
        }
        var at = 0
        var ends = 0
        while (ends < 2) { // workbook settings, then the first sheet
            val type = w.getShort(at).toInt() and 0xFFFF
            val length = w.getShort(at + 2).toInt() and 0xFFFF
            val data = at + 4
            at = data + length
            when (type) {
                EOF -> ends++
                SST -> {
                    val parts = mutableListOf(data until at)
                    while ((w.getShort(at).toInt() and 0xFFFF) == CONTINUE) {
                        val more = w.getShort(at + 2).toInt() and 0xFFFF
                        parts += at + 4 until at + 4 + more
                        at += 4 + more
                    }
                    texts = Texts(w, parts).read()
                }
                LABEL_SST -> put(data, texts[w.getInt(data + 6)])
                NUMBER -> put(data, w.getDouble(data + 6).toString())
            }
        }
        return rows.values.map { row -> List(row.keys.max() + 1) { row[it].orEmpty() } }
    }

    /** The shared text table. A long table is split into parts, possibly in the middle of a text. */
    private class Texts(private val w: ByteBuffer, private val parts: List<IntRange>) {
        private var part = 0
        private var at = parts[0].first

        private fun partEnded() = at > parts[part].last
        private fun nextPart() { part++; at = parts[part].first }
        private fun byte(): Int { if (partEnded()) nextPart(); return w.get(at++).toInt() and 0xFF }
        private fun short() = byte() or (byte() shl 8)
        private fun int() = short() or (short() shl 16)
        private fun skip(n: Int) { require(n >= 0) { "text table" }; repeat(n) { byte() } }

        fun read(): List<String> {
            skip(4)
            val count = int()
            require(count in 0..1_000_000) { "text count" }
            return buildList { repeat(count) { add(text()) } }
        }

        private fun text(): String {
            val length = short()
            val flags = byte()
            val runs = if (flags and 8 != 0) short() else 0
            val extra = if (flags and 4 != 0) int() else 0
            var wide = flags and 1 != 0
            val out = StringBuilder(length)
            repeat(length) {
                if (partEnded()) { nextPart(); wide = w.get(at++).toInt() and 1 != 0 } // the width is stated again
                out.append((if (wide) short() else byte()).toChar())
            }
            skip(runs * 4)
            skip(extra)
            return out.toString()
        }
    }
}
