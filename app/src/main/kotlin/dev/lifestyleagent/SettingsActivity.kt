package dev.lifestyleagent

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import dev.lifestyleagent.core.Balance
import dev.lifestyleagent.core.Burn
import dev.lifestyleagent.core.Macros
import dev.lifestyleagent.core.Sex
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException

/** Everything that is set once or only checked now and then, kept off the daily screens. */
class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        nightEdges()
        val store = Store(this)
        val db = MealDb(applicationContext)
        setContent { SettingsScreen(store, db, onBack = ::finish) }
    }
}

@Composable
private fun SettingsScreen(store: Store, db: MealDb, onBack: () -> Unit) {
    val context = LocalContext.current
    val key = remember { ModelKey(context) }
    val source = remember { HealthSource(context) }
    val scale = remember { ScaleSource(context) }
    var profile by remember { mutableStateOf(store.profile) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var connected by remember { mutableStateOf(key.exists) }
    var today by remember { mutableStateOf<Today?>(null) }
    var goal by remember { mutableStateOf(Goal(store.deficit, store.macros)) }
    var balance by remember { mutableStateOf<Balance?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(profile, goal) {
        try {
            val t = today(source, scale, store)
            balance = t?.let { balance(source, store, it, db.on(LocalDate.now())) }
            today = t
            error = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = "לא הצלחתי לקרוא את נתוני השריפה (${e.javaClass.simpleName})."
        }
    }

    if (editing) {
        BackHandler { editing = false }
        ProfileScreen(profile, onCancel = { editing = false }) { store.profile = it; profile = it; editing = false }
        return
    }
    Screen {
        TextButton(onClick = onBack) { Text("חזרה") }
        Title("הגדרות")

        Text("פרופיל", style = MaterialTheme.typography.titleLarge)
        profile?.let {
            Line("מין", if (it.sex == Sex.MALE) "גבר" else "אישה")
            Line("גיל", "${it.ageYears}")
            Line("גובה", "${it.heightCm.roundToInt()} ס״מ")
        }
        OutlinedButton(onClick = { editing = true }) { Text("עריכת פרופיל") }
        HorizontalDivider()

        Text("היעד שלי", style = MaterialTheme.typography.titleLarge)
        val targets = today?.let { t -> balance?.let { Macros.targets(t.profile, it.target, goal.deficit, goal.macros) } }
        GoalEditor(goal, balance, targets) { store.deficit = it.deficit; store.macros = it.macros; goal = it }
        HorizontalDivider()

        ModelSettings(key, connected) { connected = key.exists }
        HorizontalDivider()

        error?.let { Body(it) }
        today?.let {
            BurnDetails(it.activity, it.burn, it.profile.weightKg)
            HorizontalDivider()
            Compare(store, it.burn.total.roundToInt())
        }
    }
}

@Composable
private fun BurnDetails(a: DayActivity, burn: Burn, weightKg: Double) {
    Text("איך חושבה השריפה היום", style = MaterialTheme.typography.titleLarge)
    Line("לפי משקל", "%.1f ק״ג".format(Locale.US, weightKg))
    Line("מנוחה", "${burn.resting.roundToInt()}")
    Line("הליכה (${a.steps} צעדים בסך הכול)", "${burn.walking.roundToInt()}")
    Line("אימונים (${a.workouts.size})", "${burn.workouts.roundToInt()}")
    if (a.workouts.any { it.totalKcal == null }) Body("יש אימון שהגיע בלי קלוריות, ולכן נספר לפי מנוחה וצעדים.")
    if (a.sources.isNotEmpty()) Body("מקורות: ${a.sources.joinToString()}")
}
