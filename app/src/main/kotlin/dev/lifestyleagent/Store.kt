package dev.lifestyleagent

import android.content.Context
import androidx.core.content.edit
import dev.lifestyleagent.core.Budget
import dev.lifestyleagent.core.MacroGoals
import dev.lifestyleagent.core.Profile
import dev.lifestyleagent.core.Sex
import java.time.LocalDate
import java.time.LocalTime

/** Kept on the phone only. Backup is off in the manifest. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("feasibility", Context.MODE_PRIVATE)

    var profile: Profile?
        get() = prefs.getString("profile", null)?.split(";")?.let { p ->
            runCatching { Profile(Sex.valueOf(p[0]), p[1].toInt(), p[2].toDouble(), p[3].toDouble()) }.getOrNull()
        }
        set(p) = prefs.edit {
            putString("profile", p?.let { "${it.sex};${it.ageYears};${it.heightCm};${it.weightKg}" })
        }

    /** Wanted daily deficit in kcal; negative is a surplus. */
    var deficit: Int
        get() = prefs.getInt("deficit", 0).coerceIn(Budget.DEFICIT_RANGE)
        set(v) = prefs.edit { putInt("deficit", v) }

    /** Grams the user chose for a day; an empty part is calculated. */
    var macros: MacroGoals
        get() = prefs.getString("macros", null)?.split(";")?.map { it.toIntOrNull() }
            ?.let { m -> runCatching { MacroGoals(m[0], m[1], m[2]) }.getOrNull() } ?: MacroGoals()
        set(v) = prefs.edit { putString("macros", listOf(v.protein, v.carbs, v.fat).joinToString(";") { it?.toString().orEmpty() }) }

    /** Which openScale user this is; needed only when there are several. */
    var scaleUser: Int?
        get() = prefs.getInt("scaleUser", -1).takeIf { it >= 0 }
        set(v) = prefs.edit { putInt("scaleUser", v ?: -1) }

    /** A waking time the user entered for [day]; it wins over the watch. */
    fun wakeTime(day: LocalDate): LocalTime? = wakes()[day.toString()]?.let { runCatching { LocalTime.parse(it) }.getOrNull() }

    fun setWakeTime(day: LocalDate, time: LocalTime?) {
        val kept = (wakes() - day.toString() + listOfNotNull(time?.let { day.toString() to it.toString() })).toSortedMap()
        prefs.edit { putString("wakes", kept.entries.toList().takeLast(7).joinToString("\n") { "${it.key}=${it.value}" }) }
    }

    private fun wakes(): Map<String, String> = prefs.getString("wakes", "").orEmpty().lines()
        .filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }

    /** Newest first, one line per comparison with the watch. */
    var comparisons: List<String>
        get() = prefs.getString("comparisons", "").orEmpty().lines().filter { it.isNotBlank() }
        set(v) = prefs.edit { putString("comparisons", v.take(30).joinToString("\n")) }
}
