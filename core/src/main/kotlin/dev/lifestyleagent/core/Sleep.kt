package dev.lifestyleagent.core

import java.time.Duration

/** One reported night or nap, with the parts of it spent awake. */
data class SleepSession(val range: TimeRange, val awake: List<TimeRange> = emptyList())

object Sleep {
    /**
     * Minutes asleep credited to [day]. A session belongs to the day it ended on, so a night that
     * started before midnight counts for the morning after. Overlaps between apps count once.
     * Null when nothing was recorded, which is not the same as no sleep.
     */
    fun minutes(sessions: List<SleepSession>, day: TimeRange): Int? {
        val mine = sessions.filter { it.range.end > day.start && it.range.end <= day.end && !it.range.duration.isZero }
        if (mine.isEmpty()) return null
        val window = TimeRange(mine.minOf { it.range.start }, mine.maxOf { it.range.end })
        val inBed = Energy.merge(mine.map { it.range }, window)
        val awake = Energy.merge(mine.flatMap { s -> Energy.merge(s.awake, s.range) }, window)
        return (total(inBed) - total(awake)).toMinutes().toInt()
    }

    /**
     * From falling asleep to waking for [day]: the longest sleep that ended on it, so a nap does not move
     * the morning. Parts less than an hour apart are one night. Null when only short sleep was recorded,
     * because then the night itself is probably not synced yet.
     */
    fun night(sessions: List<SleepSession>, day: TimeRange): TimeRange? {
        val nights = mutableListOf<TimeRange>()
        for (r in sessions.map { it.range }.sortedBy { it.start }) {
            val last = nights.lastOrNull()
            if (last != null && Duration.between(last.end, r.start) < JOIN) {
                nights[nights.lastIndex] = TimeRange(last.start, maxOf(last.end, r.end))
            } else nights += r
        }
        return nights.filter { it.end > day.start && it.end <= day.end && it.duration >= SHORTEST }.maxByOrNull { it.duration }
    }

    private val JOIN = Duration.ofHours(1)
    private val SHORTEST = Duration.ofHours(3)

    private fun total(ranges: List<TimeRange>) = ranges.fold(Duration.ZERO) { sum, r -> sum + r.duration }
}
