package dev.lifestyleagent

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.lifestyleagent.core.DaySummary
import dev.lifestyleagent.core.Meal
import dev.lifestyleagent.core.MealState
import dev.lifestyleagent.core.PlanEntry
import dev.lifestyleagent.core.Product
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Everything about meals of one day: the plan, what was eaten, and adding more. */
class MealsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        nightEdges()
        val store = Store(this)
        val db = MealDb(applicationContext)
        val past = intent.getStringExtra(PAST_DAY)?.let(LocalDate::parse)
        setContent { MealsScreen(store, db, past, onBack = ::finish) }
    }

    companion object {
        private const val PAST_DAY = "day"

        /** [past] is null for today, which then also follows midnight. */
        fun intent(context: Context, past: LocalDate?): Intent =
            Intent(context, MealsActivity::class.java).apply { if (past != null) putExtra(PAST_DAY, past.toString()) }
    }
}

private data class MealsState(val day: MealDay, val usual: List<Meal>, val products: List<Product>, val history: List<DaySummary>)

@Composable
private fun MealsScreen(store: Store, db: MealDb, past: LocalDate?, onBack: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val source = remember { HealthSource(context) }
    val scale = remember { ScaleSource(context) }
    val key = remember { ModelKey(context) }
    val model = remember { GroqFoodModel(key) { FoodTableAsset.get(context.applicationContext) } }
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<MealsState?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                try {
                    val date = past ?: LocalDate.now()
                    val b = if (past != null) null else today(source, scale, store)?.let { balance(source, store, it, db.on(date)) }
                    state = MealsState(mealDay(source, store, db, date, b), db.usual(), db.products(), if (past == null) db.daysBefore(date, 7) else emptyList())
                    error = null
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    error = "לא הצלחתי לקרוא את הנתונים (${e.javaClass.simpleName})."
                }
                delay(60_000)
            }
        }
    }

    fun change(work: suspend () -> Unit) { scope.launch { work(); reload++ } }
    // The hour of a past day is not known, so it stays empty until the user sets it.
    fun eat(m: Meal) = change { db.add(past ?: LocalDate.now(), m.copy(at = if (past == null) Instant.now() else null)) }

    fun setWake(time: LocalTime) {
        if (time > LocalTime.now()) note = "השעה הזו עוד לא הגיעה."
        else { store.setWakeTime(LocalDate.now(), time); note = null; reload++ }
    }

    fun setMealTime(m: Meal) {
        val zone = ZoneId.systemDefault()
        val day = m.at?.atZone(zone)?.toLocalDate() ?: past ?: LocalDate.now()
        pickTime(context, m.at?.atZone(zone)?.toLocalTime() ?: LocalTime.now()) { t ->
            val at = day.atTime(t).atZone(zone).toInstant()
            if (at > Instant.now()) note = "השעה הזו עוד לא הגיעה."
            else { note = null; change { db.setMealTime(m.id, at) } }
        }
    }

    Screen {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(painterResource(R.drawable.ic_back), "חזרה") }
            Title("הארוחות שלי")
        }
        past?.let { Body(it.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))) }
        error?.let { Body(it) }
        note?.let { Body(it) }
        val s = state
        if (s == null) {
            if (error == null) Body("טוען...")
            return@Screen
        }
        if (past == null) {
            WakeRow(
                s.day, onNow = { setWake(LocalTime.now().withSecond(0).withNano(0)) },
                onPick = { pickTime(context, LocalTime.now(), ::setWake) },
                onWatch = { store.setWakeTime(s.day.date, null); reload++ },
            )
        }
        if (s.day.entries.isEmpty()) Body("עוד לא נרשם כלום.")
        Column {
            s.day.entries.forEachIndexed { i, e ->
                TimelineRow(e, i == s.day.entries.lastIndex, s.day.perMeal, ::setMealTime) { m -> change { db.delete(m.id) } }
            }
        }
        HorizontalDivider()
        ProductSection(
            s.products, model.takeIf { key.exists }, context,
            onEat = ::eat,
            onSave = { change { db.saveProduct(it) } },
            onDelete = { change { db.deleteProduct(it.id) } },
        )
        HorizontalDivider()
        QuickMeals(s.usual, ::eat)
        if (s.history.isNotEmpty()) {
            HorizontalDivider()
            LastDays(s.history) { context.startActivity(MealsActivity.intent(context, it)) }
        }
    }
}

/** A tap opens the meals of that day. */
@Composable
private fun LastDays(days: List<DaySummary>, onDay: (LocalDate) -> Unit) {
    Text("הימים האחרונים", style = MaterialTheme.typography.titleLarge)
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column {
            days.forEachIndexed { i, d ->
                if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                Row(
                    Modifier.fillMaxWidth().clickable { onDay(d.day) }.padding(horizontal = 16.dp, vertical = 12.dp),
                    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(dayName(d.day), fontWeight = FontWeight.Bold)
                        Text(
                            d.eaten?.let { "אכלת ${number(it)} מתוך ${number(d.burned.roundToInt())} שנשרפו" } ?: "נשרפו ${number(d.burned.roundToInt())}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(resultText(d))
                    Icon(painterResource(R.drawable.ic_forward), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private fun resultText(d: DaySummary): String {
    val r = d.result?.roundToInt() ?: return "לא נרשם אוכל"
    return if (r <= 0) "גירעון ${abs(r)}" else "עודף $r"
}

private fun pickTime(context: Context, start: LocalTime, onTime: (LocalTime) -> Unit) =
    TimePickerDialog(context, { _, h, m -> onTime(LocalTime.of(h, m)) }, start.hour, start.minute, true).show()

/** The hour the plan starts from, and how to correct it. */
@Composable
private fun WakeRow(d: MealDay, onNow: () -> Unit, onPick: () -> Unit, onWatch: () -> Unit) {
    val wake = d.wake
    if (wake == null) {
        Body("השעון עוד לא העביר מתי התעוררת. לפי השעה הזו מסתדרות הארוחות.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onNow) { Text("התעוררתי עכשיו") }
            OutlinedButton(onPick) { Text("בחירת שעה") }
        }
        return
    }
    if (d.fromYesterday) {
        Body("ההמשך של אתמול, עד שתירשם התעוררות חדשה.")
        Button(onNow) { Text("התעוררתי עכשיו") }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("התעוררת ב-${clock(wake.at)}" + if (wake.manual) " (ידני)" else "", Modifier.weight(1f))
        if (wake.manual && !d.fromYesterday) TextButton(onWatch) { Text("לפי השעון") }
        TextButton(onPick) { Text("שינוי") }
    }
}

/** A tap on an eaten meal opens its actions. */
@Composable
private fun TimelineRow(e: PlanEntry, last: Boolean, perMeal: Int?, onTime: (Meal) -> Unit, onDelete: (Meal) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val isNext = e.state == MealState.NEXT
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
        Text(
            e.time?.let(::clock) ?: "", Modifier.width(46.dp).padding(top = 12.dp),
            fontWeight = if (isNext) FontWeight.Bold else FontWeight.Normal,
            color = if (e.state == MealState.MISSED) colors.outline else colors.onSurface,
        )
        Column(Modifier.fillMaxHeight().width(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.padding(top = 16.dp, bottom = 4.dp)) { StateDot(e.state, 13) }
            if (!last) Box(Modifier.weight(1f).width(2.dp).background(colors.outlineVariant))
        }
        Surface(
            Modifier.weight(1f).padding(vertical = 4.dp), RoundedCornerShape(16.dp),
            color = when (e.state) {
                MealState.EATEN -> colors.surfaceContainer
                MealState.NEXT -> colors.primaryContainer
                else -> colors.surface
            },
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                when (e.state) {
                    MealState.EATEN -> e.meals.forEach { EatenMeal(it, onTime, onDelete) }
                    MealState.NEXT -> {
                        Text("הארוחה הבאה, ${until(e.time!!)}", fontWeight = FontWeight.Bold)
                        mealSize(perMeal)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    }
                    MealState.LATER -> Text(mealSize(perMeal) ?: "ארוחה")
                    MealState.MISSED -> Text("לא נרשמה ארוחה", color = colors.outline)
                }
            }
        }
    }
}

@Composable
private fun EatenMeal(m: Meal, onTime: (Meal) -> Unit, onDelete: (Meal) -> Unit) {
    var open by remember(m.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 4.dp)) {
        Text(m.name)
        val values = listOfNotNull(
            "${number(m.kcal)} קלוריות", m.protein?.let { "חלבון $it" }, m.carbs?.let { "פחמימות $it" }, m.fat?.let { "שומן $it" },
        )
        Text(values.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (open) Row {
            TextButton({ onTime(m) }) { Text("שינוי שעה") }
            TextButton({ onDelete(m) }) { Text("מחיקה") }
        }
    }
}

internal fun clock(t: Instant): String = t.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))
