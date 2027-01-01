package dev.lifestyleagent.core

import java.time.Duration
import java.time.Instant
import java.time.LocalTime

/** What recent days say about today. Null fields mean there is not enough history. */
data class Usual(
    /** Burn above rest on an ordinary day, in kcal. */
    val activityKcal: Double? = null,
    val wake: LocalTime? = null,
)

/** Movement still expected today. It shrinks with the waking hours left, so by midnight only real burn counts. */
object Forecast {
    private const val MIN_DAYS = 3
    private val AWAKE: Duration = Duration.ofHours(16)

    /** The median, so one hard workout or one day in bed does not set the plan. */
    fun usual(activityKcal: List<Double>, wakes: List<LocalTime>) = Usual(
        activityKcal.map { it.coerceAtLeast(0.0) }.takeIf { it.size >= MIN_DAYS }?.let(::median),
        wakes.takeIf { it.size >= MIN_DAYS }
            ?.let { w -> LocalTime.ofSecondOfDay(median(w.map { it.toSecondOfDay().toDouble() }).toLong()) },
    )

    /**
     * Share of an ordinary waking day that is left before [midnight]. Waking late leaves less of it.
     * [wake] may still be ahead; null counts every hour until midnight.
     */
    fun awakeShareLeft(now: Instant, wake: Instant?, midnight: Instant): Double {
        val start = if (wake == null) now else maxOf(now, wake)
        val end = if (wake == null) midnight else minOf(midnight, wake.plus(AWAKE))
        if (end <= start) return 0.0
        return (Duration.between(start, end).toMillis().toDouble() / AWAKE.toMillis()).coerceAtMost(1.0)
    }

    private fun median(values: List<Double>): Double {
        val s = values.sorted()
        return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
    }
}
