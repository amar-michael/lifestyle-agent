package dev.lifestyleagent

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import dev.lifestyleagent.core.Energy
import dev.lifestyleagent.core.Sleep
import dev.lifestyleagent.core.SleepSession
import dev.lifestyleagent.core.TimeRange
import dev.lifestyleagent.core.Workout
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class DayActivity(
    val day: TimeRange,
    val steps: Long,
    val stepsOutsideWorkouts: Long,
    val workouts: List<Workout>,
    val lastUpdate: Instant?,
    val sources: Set<String>,
    /** Share of 24 hours left until midnight. */
    val dayFractionLeft: Double,
    /** Null when there is no record or no permission. */
    val sleepMinutes: Int?,
    /** Falling asleep to waking, without naps. */
    val night: TimeRange?,
)

class HealthSource(context: Context) {
    private val client = HealthConnectClient.getOrCreate(context)

    suspend fun hasSleepPermission() =
        SLEEP_PERMISSION in client.permissionController.getGrantedPermissions()

    suspend fun hasPermissions() =
        client.permissionController.getGrantedPermissions().containsAll(PERMISSIONS)

    /** A finished day is read whole, including anything that synced late. */
    suspend fun day(date: LocalDate): DayActivity {
        val zone = ZoneId.systemDefault()
        // Some apps write one step record for the whole day. Health Connect splits a record by time,
        // so asking only up to "now" would lose part of the steps already taken.
        val wholeDay = TimeRange(date.atStartOfDay(zone).toInstant(), date.plusDays(1).atStartOfDay(zone).toInstant())
        val day = TimeRange(wholeDay.start, Instant.now().coerceIn(wholeDay.start, wholeDay.end))
        val stepRecords = client.readRecords(ReadRecordsRequest(StepsRecord::class, filter(wholeDay), pageSize = 1000)).records
        val sessions = client.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class, filter(day))).records

        val workouts = Energy.merge(sessions.map { TimeRange(it.startTime, it.endTime) }, day)
            .filter { !it.duration.isZero }
            .map { Workout(it, workoutCalories(it)) }
        val steps = steps(wholeDay)
        // Known gap: with a whole-day record, steps inside a workout are only a time-based share.
        val inWorkouts = workouts.filter { it.totalKcal != null }.sumOf { steps(it.range) }

        val slept = if (hasSleepPermission()) sleep(wholeDay) else null

        return DayActivity(
            day = day,
            steps = steps,
            stepsOutsideWorkouts = (steps - inWorkouts).coerceAtLeast(0),
            workouts = workouts,
            lastUpdate = (stepRecords.map { it.metadata.lastModifiedTime } + sessions.map { it.metadata.lastModifiedTime }).maxOrNull(),
            sources = (stepRecords.map { it.metadata } + sessions.map { it.metadata })
                .map { it.dataOrigin.packageName }.toSet(),
            dayFractionLeft = (Duration.between(day.end, wholeDay.end).toMillis() / 86_400_000.0).coerceIn(0.0, 1.0),
            sleepMinutes = slept?.let { Sleep.minutes(it, wholeDay) },
            night = slept?.let { Sleep.night(it, wholeDay) },
        )
    }

    /** The night that ended on [date]. Needs the sleep permission. */
    suspend fun night(date: LocalDate): TimeRange? {
        val zone = ZoneId.systemDefault()
        val day = TimeRange(date.atStartOfDay(zone).toInstant(), date.plusDays(1).atStartOfDay(zone).toInstant())
        return Sleep.night(sleep(day), day)
    }

    private suspend fun sleep(day: TimeRange): List<SleepSession> {
        // Start a day early to include a night that began before midnight.
        val window = TimeRange(day.start.minus(Duration.ofDays(1)), day.end)
        val awakeStages = setOf(
            SleepSessionRecord.STAGE_TYPE_AWAKE,
            SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED,
            SleepSessionRecord.STAGE_TYPE_OUT_OF_BED,
        )
        return client.readRecords(ReadRecordsRequest(SleepSessionRecord::class, filter(window))).records.map { r ->
            SleepSession(
                TimeRange(r.startTime, r.endTime),
                r.stages.filter { it.stage in awakeStages }.map { TimeRange(it.startTime, it.endTime) },
            )
        }
    }

    /** Aggregation removes duplicates between apps that report the same steps. */
    private suspend fun steps(r: TimeRange): Long =
        client.aggregate(AggregateRequest(setOf(StepsRecord.COUNT_TOTAL), filter(r)))[StepsRecord.COUNT_TOTAL] ?: 0

    /** Null when no app wrote calories: Health Connect would otherwise fill in resting burn alone. */
    private suspend fun workoutCalories(r: TimeRange): Double? {
        val written = client.readRecords(
            ReadRecordsRequest(TotalCaloriesBurnedRecord::class, filter(r), pageSize = 1),
        ).records.isNotEmpty()
        if (!written) return null
        val metric = TotalCaloriesBurnedRecord.ENERGY_TOTAL
        return client.aggregate(AggregateRequest(setOf(metric), filter(r)))[metric]?.inKilocalories
    }

    private fun filter(r: TimeRange) = TimeRangeFilter.between(r.start, r.end)

    companion object {
        /** Optional: everything else works without it. */
        val SLEEP_PERMISSION = HealthPermission.getReadPermission(SleepSessionRecord::class)

        val PERMISSIONS = setOf(
            HealthPermission.getReadPermission(StepsRecord::class),
            HealthPermission.getReadPermission(ExerciseSessionRecord::class),
            HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class),
        )

        fun isAvailable(context: Context) =
            HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE
    }
}
