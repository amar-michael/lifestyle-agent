package dev.lifestyleagent.core

import java.time.Instant

/** One metric of one weighing. [id] is stable; [unit] is kg, %, cm, kcal or empty. */
data class BodyValue(val id: String, val name: String, val value: Double, val unit: String)

data class BodyReading(val time: Instant, val values: List<BodyValue>)

/** [change] is null when there is one reading, or when the unit changed in between. */
data class BodyTrend(val latest: BodyValue, val latestAt: Instant, val startAt: Instant, val change: Double?)

object BodyLog {
    const val WEIGHT = "builtin.weight"

    /** Newest value of each metric against its first one. Metrics may be missing from some readings. */
    fun trends(readings: List<BodyReading>): Map<String, BodyTrend> =
        readings.sortedBy { it.time }
            .flatMap { r -> r.values.map { r.time to it } }
            .groupBy { it.second.id }
            .mapValues { (_, points) ->
                val (startAt, start) = points.first()
                val (latestAt, latest) = points.last()
                val comparable = points.size > 1 && start.unit == latest.unit
                BodyTrend(latest, latestAt, startAt, if (comparable) latest.value - start.value else null)
            }

    /** The last weight in kg known before [until]. */
    fun weightBefore(readings: List<BodyReading>, until: Instant): Double? =
        readings.filter { it.time < until }.sortedByDescending { it.time }
            .firstNotNullOfOrNull { r -> r.values.find { it.id == WEIGHT && it.unit == "kg" }?.value }
}

/** Keeps the typed weight when the scale has none, or reports one that cannot be right. */
fun Profile.withWeight(kg: Double?): Profile =
    if (kg == null) this else runCatching { copy(weightKg = kg) }.getOrDefault(this)
