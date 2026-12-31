package dev.lifestyleagent.core

import java.time.LocalDate

/** One saved day. [deficit] is the goal on that day, so changing it later does not rewrite history. */
data class DaySummary(
    val day: LocalDate,
    val burned: Double,
    val steps: Long,
    val deficit: Int,
    /** Null when no meal was logged: an empty log is not a day without food. */
    val eaten: Int? = null,
    /** Null when no sleep was recorded. */
    val sleepMinutes: Int? = null,
) {
    /** Eaten minus burned; negative is a deficit. */
    val result: Double? get() = eaten?.let { it - burned }

    companion object {
        /**
         * Late syncs may correct a finished day, so the fresh reading normally wins. A fresh reading
         * with no steps, after steps were saved, means the source no longer has that day.
         */
        fun latest(saved: DaySummary?, fresh: DaySummary): DaySummary = when {
            saved == null -> fresh
            fresh.steps == 0L && saved.steps > 0 -> saved
            else -> fresh.copy(deficit = saved.deficit, sleepMinutes = fresh.sleepMinutes ?: saved.sleepMinutes)
        }
    }
}
