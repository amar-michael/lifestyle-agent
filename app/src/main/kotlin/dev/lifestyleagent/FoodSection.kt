package dev.lifestyleagent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.lifestyleagent.core.Balance
import dev.lifestyleagent.core.Budget
import dev.lifestyleagent.core.DaySummary
import dev.lifestyleagent.core.Meal
import kotlin.math.abs
import kotlin.math.roundToInt

/** A finished day: what it ended on, with no "left to eat". */
@Composable
internal fun FinishedDay(s: DaySummary) {
    val result = s.result?.roundToInt()
    if (result == null) {
        Body("לא נרשם אוכל ביום הזה, ולכן אין מאזן.")
    } else {
        Body(if (result <= 0) "היום הסתיים בגירעון (מינוס)" else "היום הסתיים בעודף (פלוס)")
        Text("${abs(result)}", style = MaterialTheme.typography.displayLarge)
        Line("נאכל", "${s.eaten}")
    }
    Line("נשרף (הערכה)", "${s.burned.roundToInt()}")
    Line("צעדים", "${s.steps}")
    Line("היעד היה", if (s.deficit >= 0) "גירעון ${s.deficit}" else "עודף ${-s.deficit}")
}

@Composable
internal fun BalanceSection(b: Balance, deficit: Int, onDeficit: (Int) -> Unit) {
    val left = b.remaining.roundToInt()
    Body(if (left >= 0) "נשאר לאכול היום" else "מעל היעד היום")
    Text("${abs(left)}", style = MaterialTheme.typography.displayLarge)
    Line("נאכל", "${b.eaten}")
    Line("נשרף עד עכשיו (הערכה)", "${b.burnedSoFar.roundToInt()}")
    val now = b.now.roundToInt()
    Line(if (now <= 0) "מצב עכשיו: גירעון (מינוס)" else "מצב עכשיו: עודף (פלוס)", "${abs(now)}")
    Line("צפי שריפה עד חצות", "${b.expectedBurn.roundToInt()}")
    if (b.raisedToMinimum) Body("היעד הועלה ל-${b.target.roundToInt()} קלוריות, המינימום באפליקציה. ליעד נמוך יותר כדאי להתייעץ עם דיאטן.")

    var editing by rememberSaveable { mutableStateOf(false) }
    if (!editing) {
        TextButton(onClick = { editing = true }) {
            Text(if (deficit == 0) "יעד: שמירה על המשקל. שינוי" else if (deficit > 0) "יעד: גירעון $deficit ליום. שינוי" else "יעד: עודף ${-deficit} ליום. שינוי")
        }
    } else {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0, 200, 300, 400, 500, 750, -300).filter { it in Budget.DEFICIT_RANGE }.forEach { d ->
                AssistChip(onClick = { onDeficit(d); editing = false }, label = {
                    Text(if (d == 0) "שמירה על המשקל" else if (d > 0) "גירעון $d" else "עודף ${-d}")
                })
            }
        }
    }
}

@Composable
internal fun MealSection(meals: List<Meal>, usual: List<Meal>, onAdd: (Meal) -> Unit, onDelete: (Meal) -> Unit) {
    Text("מה אכלתי", style = MaterialTheme.typography.titleLarge)
    if (meals.isEmpty()) Body("עוד לא נרשם כלום.")
    meals.forEach { m ->
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("${m.name}: ${m.kcal}", Modifier.weight(1f))
            TextButton(onClick = { onDelete(m) }) { Text("מחיקה") }
        }
    }
    Macro("חלבון", meals) { it.protein }
    Macro("פחמימות", meals) { it.carbs }
    Macro("שומן", meals) { it.fat }

    if (usual.isNotEmpty()) {
        Body("רישום בלחיצה")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            usual.forEach { m -> AssistChip(onClick = { onAdd(m) }, label = { Text("${m.name} ${m.kcal}") }) }
        }
    }
    AddMeal(onAdd)
}

@Composable
private fun Macro(label: String, meals: List<Meal>, value: (Meal) -> Int?) {
    val known = meals.mapNotNull(value)
    if (known.isNotEmpty()) Line(if (known.size == meals.size) label else "$label (חלקי)", "${known.sum()} ג׳")
}

@Composable
private fun AddMeal(onAdd: (Meal) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var kcal by rememberSaveable { mutableStateOf("") }
    var protein by rememberSaveable { mutableStateOf("") }
    var carbs by rememberSaveable { mutableStateOf("") }
    var fat by rememberSaveable { mutableStateOf("") }
    val calories = kcal.toDoubleOrNull()?.roundToInt()?.takeIf { it in 0..5000 }
    fun grams(s: String) = s.toDoubleOrNull()?.roundToInt()?.takeIf { it in 0..1000 }

    OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("מאכל בלי תווית") }, singleLine = true)
    NumberField("קלוריות", kcal) { kcal = it }
    Body("לא חובה, בגרמים:")
    NumberField("חלבון", protein) { protein = it }
    NumberField("פחמימות", carbs) { carbs = it }
    NumberField("שומן", fat) { fat = it }
    Button(enabled = name.isNotBlank() && calories != null, onClick = {
        onAdd(Meal(0, name.trim(), calories!!, grams(protein), grams(carbs), grams(fat)))
        name = ""; kcal = ""; protein = ""; carbs = ""; fat = ""
    }) { Text("אכלתי") }
}
