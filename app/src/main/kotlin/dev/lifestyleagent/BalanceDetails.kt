package dev.lifestyleagent

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.lifestyleagent.core.Balance
import dev.lifestyleagent.core.Burn
import dev.lifestyleagent.core.MacroTargets
import kotlin.math.abs
import kotlin.math.roundToInt

/** The ring alone; a tap opens everything behind it. */
@Composable
internal fun BalanceSection(
    b: Balance, burn: Burn, steps: Long, macros: List<MacroRing>,
    goal: Goal, targets: MacroTargets, onGoal: (Goal) -> Unit, sync: @Composable () -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    CalorieRing(b, macros) { open = true }
    if (open) BalanceDetails(b, burn, steps, macros, goal, targets, onGoal, sync) { open = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BalanceDetails(
    b: Balance, burn: Burn, steps: Long, macros: List<MacroRing>,
    goal: Goal, targets: MacroTargets, onGoal: (Goal) -> Unit, sync: @Composable () -> Unit, onClose: () -> Unit,
) = ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
    Column(
        Modifier.imePadding().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
        Arrangement.spacedBy(16.dp),
    ) {
        Title("הפירוט של היום")
        Surface(Modifier.fillMaxWidth(), RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.primaryContainer) {
            Text(stateText(b), Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium)
        }

        Group("אוכל") {
            Detail("אכלת", kcal(b.eaten))
            Detail("היעד להיום", kcal(b.target.roundToInt()))
            val left = b.remaining.roundToInt()
            Detail(if (left >= 0) "נשאר לאכול" else "מעל היעד", kcal(abs(left)), total = true)
        }

        Group("ערכים") {
            macros.forEach { m ->
                val left = m.target - m.eaten.grams
                Detail(
                    m.name, "${m.eaten.grams} מתוך ${m.target} גרם",
                    note = (if (left >= 0) "נשארו $left גרם" else "${-left} גרם מעל היעד") + if (m.eaten.complete) "" else ", לא כל הארוחות כוללות ערך",
                    dot = m.color,
                )
            }
        }

        Group("שריפה") {
            Detail("מנוחה עד עכשיו", kcal(burn.resting.roundToInt()))
            Detail("הליכה", kcal(burn.walking.roundToInt()), note = "${number(steps.toInt())} צעדים")
            Detail("אימונים", kcal(burn.workouts.roundToInt()))
            Detail("נשרף עד עכשיו", kcal(b.burnedSoFar.roundToInt()), total = true)
            Detail("מנוחה עד חצות", kcal((b.expectedBurn - b.burnedSoFar - b.expectedActivity).roundToInt()))
            Detail(
                "תנועה צפויה", kcal(b.expectedActivity.roundToInt()),
                note = if (b.expectedActivity >= 1) "לפי הימים האחרונים ושעות הערות שנשארו" else null,
            )
            Detail("צפי להיום", kcal(b.expectedBurn.roundToInt()), total = true)
        }

        Group("מאזן") {
            val now = b.now.roundToInt()
            Detail("מול מה שנשרף עד עכשיו", balanceText(now), note = "משתנה לאורך היום")
            Detail("מול הצפי להיום", balanceText((b.eaten - b.expectedBurn).roundToInt()), total = true)
        }

        Group("היעד שלי") { GoalEditor(goal, b, targets, onGoal) }

        sync()
    }
}

@Composable
private fun Group(title: String, rows: @Composable ColumnScope.() -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(title, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), content = rows)
    }
}

/** [total] sums up the rows above it. */
@Composable
private fun Detail(label: String, value: String, note: String? = null, total: Boolean = false, dot: Color? = null) {
    if (total) HorizontalDivider()
    val weight = if (total) FontWeight.Bold else FontWeight.Normal
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        if (dot != null) Box(Modifier.size(10.dp).background(dot, CircleShape))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = weight)
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = weight)
    }
}

/** The day in one sentence. */
internal fun stateText(b: Balance): String {
    val left = b.remaining.roundToInt()
    val gap = (b.expectedBurn - b.eaten).roundToInt()
    return when {
        left >= 0 -> "נשאר לאכול ${number(left)} קלוריות עד היעד."
        gap > 0 -> "אכלת ${number(-left)} קלוריות יותר מהיעד, אבל עדיין פחות ממה שצפוי להישרף היום. הגירעון הצפוי: ${number(gap)}."
        else -> "אכלת ${number(-left)} קלוריות יותר מהיעד, וזה ${number(-gap)} יותר ממה שצפוי להישרף היום."
    }
}

private fun kcal(n: Int) = "${number(n)} קל׳"

private fun balanceText(n: Int) = if (n <= 0) "גירעון ${number(-n)}" else "עודף ${number(n)}"
