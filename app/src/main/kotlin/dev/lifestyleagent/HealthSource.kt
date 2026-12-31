package dev.lifestyleagent

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import dev.lifestyleagent.core.Energy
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
)

class HealthSource(context: Context) {
    private val client = HealthConnectClient.getOrCreate(context)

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

        return DayActivity(
            day = day,
            steps = steps,
            stepsOutsideWorkouts = (steps - inWorkouts).coerceAtLeast(0),
            workouts = workouts,
            lastUpdate = (stepRecords.map { it.metadata.lastModifiedTime } + sessions.map { it.metadata.lastModifiedTime }).maxOrNull(),
            sources = (stepRecords.map { it.metadata } + sessions.map { it.metadata })
                .map { it.dataOrigin.packageName }.toSet(),
            dayFractionLeft = (Duration.between(day.end, wholeDay.end).toMillis() / 86_400_000.0).coerceIn(0.0, 1.0),
        )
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
        val PERMISSIONS = setOf(
            HealthPermission.getReadPermission(StepsRecord::class),
            HealthPermission.getReadPermission(ExerciseSessionRecord::class),
            HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class),
        )

        fun isAvailable(context: Context) =
            HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE
    }
}
