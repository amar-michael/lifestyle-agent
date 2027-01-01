package dev.lifestyleagent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.lifestyleagent.core.Balance
import dev.lifestyleagent.core.Budget
import dev.lifestyleagent.core.MacroGoals
import dev.lifestyleagent.core.MacroTargets
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class Aim(val label: String) { KEEP("שמירה על המשקל"), DEFICIT("גירעון"), SURPLUS("עודף") }

/** What the user wants. Everything that plans food reads it from [Store], so a change here reaches the menu too. */
internal data class Goal(val deficit: Int, val macros: MacroGoals)

/** [b] and [now] are null while today cannot be calculated; the goal can still be set. An empty macro field is filled in by [dev.lifestyleagent.core.Macros]; [now] shows with what. */
@Composable
internal fun GoalEditor(goal: Goal, b: Balance?, now: MacroTargets?, onSave: (Goal) -> Unit) {
    var aim by rememberSaveable(goal.deficit) { mutableStateOf(if (goal.deficit == 0) Aim.KEEP else if (goal.deficit > 0) Aim.DEFICIT else Aim.SURPLUS) }
    var amount by rememberSaveable(goal.deficit) { mutableStateOf(if (goal.deficit == 0) "" else "${abs(goal.deficit)}") }
    var protein by rememberSaveable(goal.macros.protein) { mutableStateOf(goal.macros.protein?.toString().orEmpty()) }
    var carbs by rememberSaveable(goal.macros.carbs) { mutableStateOf(goal.macros.carbs?.toString().orEmpty()) }
    var fat by rememberSaveable(goal.macros.fat) { mutableStateOf(goal.macros.fat?.toString().orEmpty()) }

    val most = if (aim == Aim.SURPLUS) -Budget.DEFICIT_RANGE.first else Budget.DEFICIT_RANGE.last
    val deficit = when (aim) {
        Aim.KEEP -> 0
        Aim.DEFICIT -> amount.toIntOrNull()?.takeIf { it in 1..most }
        Aim.SURPLUS -> amount.toIntOrNull()?.takeIf { it in 1..most }?.unaryMinus()
    }
    val goals = runCatching { MacroGoals(grams(protein), grams(carbs), grams(fat)) }.getOrNull()
    val wanted = if (deficit == null || goals == null) null else Goal(deficit, goals)

    Column(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(10.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Aim.entries.forEach { a -> FilterChip(aim == a, { aim = a }, { Text(a.label) }) }
        }
        if (aim != Aim.KEEP) {
            GoalField("כמה קלוריות ביום (עד $most)", amount, null, Modifier) { amount = it }
            if (amount.isNotEmpty() && deficit == null) Small("אפשר מספר בין 1 ל-$most.")
        }
        Text("גרמים ביום", style = MaterialTheme.typography.bodyLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GoalField("חלבון", protein, now?.protein, Modifier.weight(1f)) { protein = it }
            GoalField("פחמימות", carbs, now?.carbs, Modifier.weight(1f)) { carbs = it }
            GoalField("שומן", fat, now?.fat, Modifier.weight(1f)) { fat = it }
        }
        Small("שדה ריק מחושב אוטומטית. כדאי להשאיר אחד ריק, כדי שישלים את הקלוריות כשהצפי משתנה.")
        if (goals == null) Small("אפשר חלבון 20 עד 400, פחמימות 0 עד 800, שומן 20 עד 250.")
        if (b != null && now != null && wanted == goal && abs(now.kcal - b.target) > b.target * 0.05) {
            Small("הגרמים האלה הם ביחד ${number(now.kcal)} קלוריות, והיעד היום הוא ${number(b.target.roundToInt())}.")
        }
        Button({ wanted?.let(onSave) }, enabled = wanted != null && wanted != goal) { Text("שמירת היעד") }
        if (b?.raisedToMinimum == true) {
            val real = (b.expectedBurn - b.target).roundToInt()
            Small(
                "היעד הוא ${number(b.target.roundToInt())} קלוריות, המינימום באפליקציה. " +
                    (if (real > 0) "לכן הגירעון הצפוי היום הוא $real." else "לכן לא צפוי היום גירעון.") +
                    " ליעד נמוך יותר כדאי להתייעץ עם דיאטן.",
            )
        }
    }
}

/** Null for an empty field; anything that is not a number is refused by [MacroGoals]. */
private fun grams(s: String): Int? = if (s.isBlank()) null else s.toIntOrNull() ?: -1

@Composable
private fun Small(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun GoalField(label: String, value: String, automatic: Int?, modifier: Modifier, onChange: (String) -> Unit) = OutlinedTextField(
    value, { v -> if (v.length <= 4 && v.all { it in '0'..'9' }) onChange(v) }, modifier,
    label = { Text(label, maxLines = 1) },
    placeholder = { Text(automatic?.toString().orEmpty()) },
    singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
)
