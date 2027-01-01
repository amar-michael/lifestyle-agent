package dev.lifestyleagent

import android.os.Bundle
import androidx.activity.ComponentActivity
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.lifestyleagent.core.Profile
import dev.lifestyleagent.core.Sex
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        nightEdges()
        val store = Store(this)
        val db = MealDb(applicationContext)
        setContent {
            var profile by remember { mutableStateOf(store.profile) }
            LifecycleResumeEffect(Unit) {
                profile = store.profile // may have changed in the settings
                onPauseOrDispose {}
            }
            val p = profile
            when {
                !HealthSource.isAvailable(this) -> Screen {
                    Title("Health Connect לא זמין")
                    Body("צריך להתקין או לעדכן את Health Connect ולפתוח שוב.")
                }
                p == null -> ProfileScreen(null) { store.profile = it; profile = it }
                else -> DayScreen(p, store, db)
            }
        }
    }
}

@Composable
internal fun Compare(store: Store, ours: Int) {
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
internal fun ProfileScreen(current: Profile?, onCancel: (() -> Unit)? = null, onSave: (Profile) -> Unit) {
    var sex by rememberSaveable { mutableStateOf(current?.sex) }
    var age by rememberSaveable { mutableStateOf(current?.ageYears?.toString().orEmpty()) }
    var height by rememberSaveable { mutableStateOf(current?.heightCm?.toString().orEmpty()) }
    var weight by rememberSaveable { mutableStateOf(current?.weightKg?.toString().orEmpty()) }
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
        if (onCancel != null) TextButton(onClick = onCancel) { Text("ביטול") }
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
internal fun Screen(content: @Composable ColumnScope.() -> Unit) = MaterialTheme(NightColors) {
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
