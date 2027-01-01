package dev.lifestyleagent

import dev.lifestyleagent.core.Balance
import dev.lifestyleagent.core.BodyLog
import dev.lifestyleagent.core.Budget
import dev.lifestyleagent.core.Burn
import dev.lifestyleagent.core.DayPlan
import dev.lifestyleagent.core.Energy
import dev.lifestyleagent.core.Forecast
import dev.lifestyleagent.core.Meal
import dev.lifestyleagent.core.MealTimes
import dev.lifestyleagent.core.PlanEntry
import dev.lifestyleagent.core.Profile
import dev.lifestyleagent.core.Usual
import dev.lifestyleagent.core.withWeight
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Today's burn so far, with the latest known weight. */
internal data class Today(val profile: Profile, val activity: DayActivity, val burn: Burn)

/** Null without a profile or without permission to read activity. */
internal suspend fun today(source: HealthSource, scale: ScaleSource, store: Store): Today? {
    val saved = store.profile ?: return null
    if (!source.hasPermissions()) return null
    val date = LocalDate.now()
    val readings = (scale.read(store.scaleUser) as? ScaleState.Ready)?.readings.orEmpty()
    val profile = saved.withWeight(
        BodyLog.weightBefore(readings, date.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant()),
    )
    val a = source.day(date)
    return Today(profile, a, Energy.burned(profile, a.day, a.stepsOutsideWorkouts, a.workouts))
}

/** When the day began: entered by the user, or else reported by the watch. */
internal data class Wake(val at: Instant, val manual: Boolean)

internal suspend fun wake(source: HealthSource, store: Store, day: LocalDate): Wake? =
    store.wakeTime(day)?.let { Wake(day.atTime(it).atZone(ZoneId.systemDefault()).toInstant(), true) }
        ?: if (source.hasSleepPermission()) source.night(day)?.let { Wake(it.end, false) } else null

/** The balance of today, with the movement still expected for the waking hours left. */
internal suspend fun balance(source: HealthSource, store: Store, t: Today, meals: List<Meal>): Balance {
    val zone = ZoneId.systemDefault()
    val date = LocalDate.now()
    val usual = UsualDays.get(source, t.profile)
    val wake = wake(source, store, date)?.at ?: usual.wake?.let { date.atTime(it).atZone(zone).toInstant() }
    val share = Forecast.awakeShareLeft(Instant.now(), wake, date.plusDays(1).atStartOfDay(zone).toInstant())
    return Budget.balance(t.profile, t.burn, t.activity.dayFractionLeft, meals, store.deficit, (usual.activityKcal ?: 0.0) * share)
}

/** The last week, read straight from Health Connect once a day, so it works from the first use. */
private object UsualDays {
    private const val DAYS = 7L
    private var known: Triple<LocalDate, Profile, Usual>? = null

    suspend fun get(source: HealthSource, p: Profile): Usual {
        val today = LocalDate.now()
        known?.let { (date, profile, usual) -> if (date == today && profile == p) return usual }
        val days = (1..DAYS).map { source.day(today.minusDays(it)) }
        val usual = Forecast.usual(
            days.filter { it.steps > 0 }
                .map { Energy.burned(p, it.day, it.stepsOutsideWorkouts, it.workouts).total - Energy.restingPerDay(p) },
            days.mapNotNull { it.night?.end?.atZone(ZoneId.systemDefault())?.toLocalTime() },
        )
        known = Triple(today, p, usual)
        return usual
    }
}

/** The meals of one day against the plan. */
internal data class MealDay(
    val date: LocalDate,
    /** Null when unknown, and for a past day, which has no plan. */
    val wake: Wake?,
    val entries: List<PlanEntry>,
    /** What is left for each meal still ahead; null when it cannot be known. */
    val perMeal: Int?,
    val isPast: Boolean = false,
    /** After midnight the plan of yesterday goes on until a new waking. */
    val fromYesterday: Boolean = false,
)

internal suspend fun mealDay(source: HealthSource, store: Store, db: MealDb, date: LocalDate, balance: Balance?): MealDay {
    val now = Instant.now()
    if (date != LocalDate.now()) return MealDay(date, null, DayPlan.of(emptyList(), db.on(date), now), null, isPast = true)
    val wake = wake(source, store, date)
    if (wake == null) {
        val before = date.minusDays(1)
        val earlier = wake(source, store, before)
        if (earlier != null && MealTimes.isRunning(earlier.at, now)) {
            // Calories of the new day belong to the next waking, so no amount is suggested here.
            val entries = DayPlan.of(MealTimes.from(earlier.at), db.on(before) + db.on(date), now)
            return MealDay(before, earlier, entries, null, fromYesterday = true)
        }
    }
    val entries = DayPlan.of(wake?.let { MealTimes.from(it.at) }.orEmpty(), db.on(date), now)
    return MealDay(date, wake, entries, balance?.let { DayPlan.perMeal(entries, it.remaining) })
}
