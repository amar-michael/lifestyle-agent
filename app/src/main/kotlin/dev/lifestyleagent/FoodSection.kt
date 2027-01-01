package dev.lifestyleagent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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

/** Foods logged before, and a form for one without a label, which stays closed until it is needed. */
@Composable
internal fun QuickMeals(usual: List<Meal>, onAdd: (Meal) -> Unit) {
    if (usual.isNotEmpty()) {
        Text("אכלת לאחרונה, רישום בלחיצה", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            usual.forEach { m -> AssistChip(onClick = { onAdd(m) }, label = { Text("${m.name} ${m.kcal}") }) }
        }
    }
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { open = !open }) { Text(if (open) "סגירה" else "מאכל בלי תווית") }
    if (open) AddMeal(onAdd)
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

    OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("שם המאכל") }, singleLine = true)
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
