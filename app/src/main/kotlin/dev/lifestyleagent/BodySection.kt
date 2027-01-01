package dev.lifestyleagent

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.lifestyleagent.core.BodyLog
import dev.lifestyleagent.core.BodyTrend
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** Display order. Anything else the scale reports is listed after these, under its own name. */
private val LABELS = linkedMapOf(
    BodyLog.WEIGHT to "משקל",
    "builtin.body_fat" to "שומן",
    "builtin.muscle" to "שריר",
    "builtin.visceral_fat" to "שומן ויסרלי",
    "builtin.water" to "מים",
    "builtin.lbm" to "מסה ללא שומן",
    "builtin.bone" to "עצם",
    "builtin.bmi" to "BMI",
    "builtin.bmr" to "קלוריות במנוחה לפי openScale",
    "builtin.waist" to "מותניים",
    "builtin.hips" to "ירכיים",
    "builtin.chest" to "חזה",
    "builtin.biceps" to "זרוע",
    "builtin.thigh" to "ירך",
    "builtin.neck" to "צוואר",
    "builtin.whr" to "יחס מותניים לירכיים",
    "builtin.whtr" to "יחס מותניים לגובה",
)

/** Raw sensor values and daily calorie figures that are not body measurements. */
private val HIDDEN = setOf("builtin.impedance", "builtin.impedance_low", "builtin.tdee", "builtin.calories")

@Composable
internal fun BodySection(state: ScaleState, onChanged: () -> Unit, onUser: (Int) -> Unit) {
    var refused by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refused = !it; onChanged() }
    Text("הרכב גוף", style = MaterialTheme.typography.titleLarge)
    when (state) {
        ScaleState.NotInstalled -> Body("כדי לראות משקל, שומן ושריר, צריך את openScale בטלפון.")
        ScaleState.Failed -> Body("לא הצלחתי לקרוא מ-openScale. השריפה מחושבת לפי המשקל בפרופיל.")
        is ScaleState.NeedsPermission -> {
            OutlinedButton(onClick = { ask.launch(state.permission) }) { Text("חיבור ל-openScale") }
            if (refused) Body("אם לא נפתח חלון, אפשר לאשר בהגדרות הטלפון, בהרשאות של האפליקציה הזו.")
        }
        is ScaleState.ChooseUser -> {
            Body("מי מהמשתמשים ב-openScale זה אתה?")
            state.users.forEach { u -> OutlinedButton(onClick = { onUser(u.id) }) { Text(u.name.ifBlank { "משתמש ${u.id}" }) } }
        }
        is ScaleState.Ready -> Trends(remember(state) { BodyLog.trends(state.readings) })
    }
}

@Composable
private fun Trends(all: Map<String, BodyTrend>) {
    val shown = all.filter { (id, t) -> id !in HIDDEN && t.latest.unit != "Ohm" }
    if (shown.isEmpty()) {
        Body("עוד אין מדידות ב-openScale.")
        return
    }
    val newest = shown.values.maxOf { it.latestAt }
    Body("מדידה אחרונה: ${date(newest)}. השינוי הוא מאז ${date(shown.values.minOf { it.startAt })}.")
    val order = LABELS.keys.toList()
    shown.entries.sortedBy { (id, _) -> order.indexOf(id).let { if (it < 0) order.size else it } }.map { (id, t) ->
        val old = if (date(t.latestAt) == date(newest)) "" else " (${date(t.latestAt)})"
        Triple((LABELS[id] ?: t.latest.name) + old, amount(t.latest.value, t.latest.unit), changeText(t))
    }.let { Tiles(it) }
    Body("משקל ביתי מעריך שומן, שריר ומים. כדאי להסתכל על המגמה ולא על מדידה אחת.")
}

/** In words, because a minus sign can land on the wrong side in right-to-left text. */
internal fun changeText(t: BodyTrend): String {
    val change = t.change ?: return ""
    val size = number(abs(change))
    return when {
        size == number(0.0) -> "ללא שינוי"
        change < 0 -> "ירד ב-$size"
        else -> "עלה ב-$size"
    }
}

internal fun amount(v: Double, unit: String) = when (unit) {
    "kg" -> "${number(v)} ק״ג"
    "cm" -> "${number(v)} ס״מ"
    "%" -> "${number(v)}%"
    else -> number(v)
}

private fun number(v: Double) = String.format(Locale.US, "%.1f", v)

internal fun date(t: Instant) = t.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd/MM/yy"))
