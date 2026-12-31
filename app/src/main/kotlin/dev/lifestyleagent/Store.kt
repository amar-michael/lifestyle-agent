package dev.lifestyleagent

import android.content.Context
import androidx.core.content.edit
import dev.lifestyleagent.core.Budget
import dev.lifestyleagent.core.Profile
import dev.lifestyleagent.core.Sex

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

    /** Which openScale user this is; needed only when there are several. */
    var scaleUser: Int?
        get() = prefs.getInt("scaleUser", -1).takeIf { it >= 0 }
        set(v) = prefs.edit { putInt("scaleUser", v ?: -1) }

    /** Newest first, one line per comparison with the watch. */
    var comparisons: List<String>
        get() = prefs.getString("comparisons", "").orEmpty().lines().filter { it.isNotBlank() }
        set(v) = prefs.edit { putString("comparisons", v.take(30).joinToString("\n")) }
}
