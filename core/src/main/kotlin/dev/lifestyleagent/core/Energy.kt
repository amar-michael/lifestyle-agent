package dev.lifestyleagent.core

import java.time.Duration
import java.time.Instant

enum class Sex { MALE, FEMALE }

data class Profile(val sex: Sex, val ageYears: Int, val heightCm: Double, val weightKg: Double) {
    init {
        require(ageYears in 18..100) { "ageYears" }
        require(heightCm in 120.0..230.0) { "heightCm" }
        require(weightKg in 35.0..300.0) { "weightKg" }
    }
}

data class TimeRange(val start: Instant, val end: Instant) {
    init { require(!end.isBefore(start)) { "end before start" } }
    val duration: Duration get() = Duration.between(start, end)
}

/** [totalKcal] includes resting burn during the workout. Null when the source gave no calories. */
data class Workout(val range: TimeRange, val totalKcal: Double?)

/** All values are estimates, in kcal. */
data class Burn(val resting: Double, val walking: Double, val workouts: Double) {
    val total: Double get() = resting + walking + workouts
}

object Energy {
    /** Net cost of walking above rest, kcal per kg per km. An approximation. */
    private const val WALK_KCAL_PER_KG_KM = 0.5
    private const val STRIDE_PER_HEIGHT = 0.414

    /** Mifflin-St Jeor resting burn for a full day. */
    fun restingPerDay(p: Profile): Double =
        10 * p.weightKg + 6.25 * p.heightCm - 5 * p.ageYears + if (p.sex == Sex.MALE) 5 else -161

    fun walking(p: Profile, steps: Long): Double {
        val km = steps * p.heightCm * STRIDE_PER_HEIGHT / 100_000
        return km * p.weightKg * WALK_KCAL_PER_KG_KM
    }

    /**
     * Burn since the start of [day]. [stepsOutsideWorkouts] must exclude steps taken during
     * workouts that have calories, so movement is not counted twice. Workouts must not overlap.
     */
    fun burned(p: Profile, day: TimeRange, stepsOutsideWorkouts: Long, workouts: List<Workout>): Burn {
        val measured = workouts.filter { it.totalKcal != null }
        val workoutTime = measured.fold(Duration.ZERO) { sum, w -> sum + w.range.duration }
        val restTime = (day.duration - workoutTime).coerceAtLeast(Duration.ZERO)
        return Burn(
            resting = restingPerDay(p) * restTime.toMillis() / Duration.ofDays(1).toMillis(),
            walking = walking(p, stepsOutsideWorkouts),
            workouts = measured.sumOf { it.totalKcal ?: 0.0 },
        )
    }

    /** Clips to [day] and joins overlapping ranges, e.g. one workout reported by two apps. */
    fun merge(ranges: List<TimeRange>, day: TimeRange): List<TimeRange> {
        val out = mutableListOf<TimeRange>()
        ranges.filter { it.end > day.start && it.start < day.end }
            .map { TimeRange(maxOf(it.start, day.start), minOf(it.end, day.end)) }
            .sortedBy { it.start }
            .forEach { r ->
                val last = out.lastOrNull()
                if (last != null && r.start <= last.end) {
                    out[out.lastIndex] = TimeRange(last.start, maxOf(last.end, r.end))
                } else out += r
            }
        return out
    }
}
