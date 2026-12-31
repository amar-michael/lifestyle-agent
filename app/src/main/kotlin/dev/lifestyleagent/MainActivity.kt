package dev.lifestyleagent

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import dev.lifestyleagent.core.Budget
import dev.lifestyleagent.core.Energy
import dev.lifestyleagent.core.Meal
import dev.lifestyleagent.core.Profile
import dev.lifestyleagent.core.Sex
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var resumes by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = Store(this)
        val db = MealDb(applicationContext)
        setContent {
            var profile by remember { mutableStateOf(store.profile) }
            val p = profile
            when {
                !HealthSource.isAvailable(this) -> Screen {
                    Title("Health Connect לא זמין")
                    Body("צריך להתקין או לעדכן את Health Connect ולפתוח שוב.")
                }
                p == null -> ProfileScreen { store.profile = it; profile = it }
                else -> TodayScreen(p, store, db, resumes) { profile = null }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumes++ // reload when returning from Samsung Health or from settings
    }
}

@Composable
private fun TodayScreen(profile: Profile, store: Store, db: MealDb, resumes: Int, onEditProfile: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val source = remember { HealthSource(context) }
    var allowed by remember { mutableStateOf<Boolean?>(null) }
    var activity by remember { mutableStateOf<DayActivity?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var meals by remember { mutableStateOf(emptyList<Meal>()) }
    var usual by remember { mutableStateOf(emptyList<Meal>()) }
    var deficit by remember { mutableIntStateOf(store.deficit) }
    val scope = rememberCoroutineScope()
    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { reload++ }

    LaunchedEffect(resumes, reload) {
        try {
            error = null
            meals = db.on(LocalDate.now())
            usual = db.usual()
            allowed = source.hasPermissions()
            if (allowed == true) activity = source.today()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = "לא הצלחתי לקרוא את הנתונים (${e.javaClass.simpleName})."
        }
    }

    Screen {
        Title("היום שלי")
        error?.let { Body(it) }
        val a = activity
        if (allowed == false) {
            Body("כדי לחשב, צריך הרשאה לקרוא צעדים, אימונים וקלוריות מ-Health Connect.")
            Button(onClick = { ask.launch(HealthSource.PERMISSIONS) }) { Text("אישור גישה") }
        } else if (a != null) {
            val burn = Energy.burned(profile, a.day, a.stepsOutsideWorkouts, a.workouts)
            val total = burn.total.roundToInt()
            val balance = Budget.balance(profile, burn, a.dayFractionLeft, meals, deficit)
            BalanceSection(balance, deficit) { store.deficit = it; deficit = it }
            HorizontalDivider()
            MealSection(
                meals, usual,
                onAdd = { scope.launch { db.add(LocalDate.now(), it); reload++ } },
                onDelete = { scope.launch { db.delete(it.id); reload++ } },
            )
            HorizontalDivider()
            Text("איך חושבה השריפה", style = MaterialTheme.typography.titleLarge)
            Line("מנוחה", "${burn.resting.roundToInt()}")
            Line("הליכה (${a.steps} צעדים בסך הכול)", "${burn.walking.roundToInt()}")
            Line("אימונים (${a.workouts.size})", "${burn.workouts.roundToInt()}")
            if (a.workouts.any { it.totalKcal == null }) Body("יש אימון שהגיע בלי קלוריות, ולכן נספר לפי מנוחה וצעדים.")
            HorizontalDivider()
            Body(a.lastUpdate?.let { "הנתון האחרון: לפני ${Duration.between(it, Instant.now()).toMinutes()} דקות" }
                ?: "עוד לא הגיעו היום צעדים או אימונים. בדוק שהסנכרון ל-Health Connect פעיל ב-Samsung Health.")
            if (a.sources.isNotEmpty()) Body("מקורות: ${a.sources.joinToString()}")
            Button(onClick = { reload++ }) { Text("רענון") }
            Compare(store, total)
        } else if (error == null) Body("טוען...")
        TextButton(onClick = onEditProfile) { Text("עריכת פרופיל") }
    }
}

@Composable
private fun Compare(store: Store, ours: Int) {
    var watch by rememberSaveable { mutableStateOf("") }
    var log by remember { mutableStateOf(store.comparisons) }
    Text("השוואה לשעון", style = MaterialTheme.typography.titleLarge)
    NumberField("סך הקלוריות ב-Samsung Health", watch) { watch = it }
    val value = watch.toIntOrNull()?.takeIf { it in 1..15_000 }
    Button(enabled = value != null, onClick = {
        val time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM HH:mm"))
        val gap = ((ours - value!!) * 100.0 / value).roundToInt()
        log = listOf("$time: שלנו $ours, שעון $value, פער $gap%") + log
        store.comparisons = log
        watch = ""
    }) { Text("שמירת השוואה") }
    log.forEach { Body(it) }
}

@Composable
private fun ProfileScreen(onSave: (Profile) -> Unit) {
    var sex by rememberSaveable { mutableStateOf<Sex?>(null) }
    var age by rememberSaveable { mutableStateOf("") }
    var height by rememberSaveable { mutableStateOf("") }
    var weight by rememberSaveable { mutableStateOf("") }
    val profile = runCatching { Profile(sex!!, age.toInt(), height.toDouble(), weight.toDouble()) }.getOrNull()
    Screen {
        Title("כמה פרטים לחישוב")
        Body("נשמרים רק בטלפון.")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilterChip(sex == Sex.MALE, { sex = Sex.MALE }, { Text("גבר") })
            FilterChip(sex == Sex.FEMALE, { sex = Sex.FEMALE }, { Text("אישה") })
        }
        NumberField("גיל", age) { age = it }
        NumberField("גובה בס״מ", height) { height = it }
        NumberField("משקל בק״ג", weight) { weight = it }
        Button(enabled = profile != null, onClick = { profile?.let(onSave) }) { Text("שמירה") }
    }
}

@Composable
internal fun NumberField(label: String, value: String, onChange: (String) -> Unit) = OutlinedTextField(
    value = value,
    onValueChange = onChange,
    label = { Text(label) },
    singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    modifier = Modifier.fillMaxWidth(),
)

@Composable
internal fun Line(label: String, value: String) =
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text(label); Text(value) }

@Composable
internal fun Title(text: String) = Text(text, style = MaterialTheme.typography.headlineMedium)

@Composable
internal fun Body(text: String) = Text(text, style = MaterialTheme.typography.bodyLarge)

@Composable
internal fun Screen(content: @Composable ColumnScope.() -> Unit) = MaterialTheme {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
                Arrangement.spacedBy(14.dp),
                content = content,
            )
        }
    }
}
