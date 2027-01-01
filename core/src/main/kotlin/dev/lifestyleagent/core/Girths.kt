package dev.lifestyleagent.core

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

enum class Girth(internal val header: String) {
    WAIST("waist"), HIP("hip"), CHEST("chest"), SHOULDER("shoulder"), NECK("neck"),
    LEFT_ARM("l arm"), RIGHT_ARM("r arm"), LEFT_THIGH("l thigh"), RIGHT_THIGH("r thigh"),
    LEFT_CALF("l calf"), RIGHT_CALF("r calf"), HEAD("head"),
}

data class GirthReading(val time: LocalDateTime, val cm: Map<Girth, Double>)

/** [ignored] counts values that cannot be a body part, such as a tape read while closed. */
data class GirthTable(val readings: List<GirthReading>, val ignored: Int)

object Girths {
    private val PLAUSIBLE_CM = 10.0..250.0
    private val TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    private val VALUE = Regex("""(\d+(?:\.\d+)?)\s*(cm|in|inch)""", RegexOption.IGNORE_CASE)

    /** First row is headers. Throws [IllegalArgumentException] when this is not a measurements table. */
    fun parse(rows: List<List<String>>): GirthTable {
        val headers = rows.firstOrNull().orEmpty().map { it.trim().lowercase() }
        val timeColumn = headers.indexOf("time")
        val columns = Girth.entries.associateWith { headers.indexOf(it.header) }.filterValues { it >= 0 }
        require(timeColumn >= 0 && columns.isNotEmpty()) { "not a measurements table" }
        var ignored = 0
        val readings = rows.drop(1).mapNotNull { row ->
            val time = try {
                LocalDateTime.parse(row.getOrNull(timeColumn).orEmpty().trim(), TIME)
            } catch (e: DateTimeParseException) {
                return@mapNotNull null
            }
            val cm = columns.mapNotNull { (girth, i) ->
                val value = centimetres(row.getOrNull(i).orEmpty()) ?: return@mapNotNull null
                if (value in PLAUSIBLE_CM) girth to value else { ignored++; null }
            }.toMap()
            if (cm.isEmpty()) null else GirthReading(time, cm)
        }
        return GirthTable(readings, ignored)
    }

    /** Null for an empty measurement, written "-- cm". */
    private fun centimetres(text: String): Double? {
        val (number, unit) = VALUE.matchEntire(text.trim())?.destructured ?: return null
        return number.toDouble() * if (unit.equals("cm", ignoreCase = true)) 1.0 else 2.54
    }
}
