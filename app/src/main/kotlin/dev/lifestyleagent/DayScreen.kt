package dev.lifestyleagent

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.lifestyleagent.core.BodyLog
import dev.lifestyleagent.core.Budget
import dev.lifestyleagent.core.Burn
import dev.lifestyleagent.core.DaySummary
import dev.lifestyleagent.core.Energy
import dev.lifestyleagent.core.GirthReading
import dev.lifestyleagent.core.Meal
import dev.lifestyleagent.core.Product
import dev.lifestyleagent.core.Profile
import dev.lifestyleagent.core.withWeight
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Finished days this recent are read again, because the watch may sync late. */
private const val RECHECK_DAYS = 7L
private const val SAMSUNG_HEALTH = "com.sec.android.app.shealth"

private data class Loaded(
    val date: LocalDate,
    val isToday: Boolean,
    val summary: DaySummary,
    val meals: List<Meal>,
    val usual: List<Meal>,
    val history: List<DaySummary>,
    /** Null for an old day that is shown from the saved summary. */
    val activity: DayActivity?,
    val burn: Burn?,
    /** With the weight known on that day. */
    val profile: Profile,
    val scale: ScaleState,
    val girths: List<GirthReading>,
    val products: List<Product>,
)

private suspend fun load(source: HealthSource, scaleSource: ScaleSource, db: MealDb, store: Store, profile: Profile, date: LocalDate): Loaded {
    val today = LocalDate.now()
    val scale = scaleSource.read(store.scaleUser)
    val readings = (scale as? ScaleState.Ready)?.readings.orEmpty()

    fun profileOn(d: LocalDate) =
        profile.withWeight(BodyLog.weightBefore(readings, d.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant()))

    suspend fun refresh(d: LocalDate): Triple<DaySummary, DayActivity, Burn> {
        val a = source.day(d)
        val burn = Energy.burned(profileOn(d), a.day, a.stepsOutsideWorkouts, a.workouts)
        val fresh = DaySummary(d, burn.total, a.steps, store.deficit, sleepMinutes = a.sleepMinutes)
        val kept = if (d == today) fresh else DaySummary.latest(db.savedDay(d), fresh)
        db.saveDay(kept)
        return Triple(kept, a, burn)
    }

    if (date != today.minusDays(1)) refresh(today.minusDays(1)) // yesterday's late sync
    val saved = db.savedDay(date)
    val fresh = if (saved != null && date < today.minusDays(RECHECK_DAYS)) null else refresh(date)
    val meals = db.on(date)
    return Loaded(
        date = date,
        isToday = date == today,
        summary = (fresh?.first ?: saved!!).copy(eaten = if (meals.isEmpty()) null else meals.sumOf { it.kcal }),
        meals = meals,
        usual = db.usual(),
        history = db.daysBefore(today, 7),
        activity = fresh?.second,
        burn = fresh?.third,
        profile = profileOn(date),
        scale = scale,
        girths = db.girths(),
        products = db.products(),
    )
}

@Composable
internal fun DayScreen(profile: Profile, store: Store, db: MealDb, onEditProfile: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val source = remember { HealthSource(context) }
    val scaleSource = remember { ScaleSource(context) }
    val key = remember { ModelKey(context) }
    val model = remember { GroqFoodModel(key) { FoodTableAsset.get(context.applicationContext) } }
    var connected by remember { mutableStateOf(key.exists) }
    val scope = rememberCoroutineScope()
    var chosen by remember { mutableStateOf<LocalDate?>(null) } // null follows today, also past midnight
    var allowed by remember { mutableStateOf<Boolean?>(null) }
    var sleepAllowed by remember { mutableStateOf(true) }
    var loaded by remember { mutableStateOf<Loaded?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { reload++ }

    // Runs only while the screen is in front: at once on return, then every minute.
    LaunchedEffect(chosen, reload) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                try {
                    allowed = source.hasPermissions()
                    sleepAllowed = source.hasSleepPermission()
                    if (allowed == true) loaded = load(source, scaleSource, db, store, profile, chosen ?: LocalDate.now())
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

    fun go(date: LocalDate) { chosen = date.takeIf { it < LocalDate.now() } }

    Screen {
        val l = loaded
        Title(if (l == null || l.isToday) "היום שלי" else dayName(l.date))
        error?.let { Body(it) }
        if (allowed == false) {
            Body("כדי לחשב, צריך הרשאה לקרוא צעדים, אימונים וקלוריות מ-Health Connect.")
            Button(onClick = { ask.launch(HealthSource.PERMISSIONS + HealthSource.SLEEP_PERMISSION) }) { Text("אישור גישה") }
        } else if (l != null) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                TextButton(onClick = { go(l.date.minusDays(1)) }) { Text("יום קודם") }
                if (!l.isToday) {
                    TextButton(onClick = { go(l.date.plusDays(1)) }) { Text("יום הבא") }
                    TextButton(onClick = { chosen = null }) { Text("להיום") }
                }
            }
            if (l.isToday) Freshness(l.activity, context)

            if (l.isToday && l.activity != null && l.burn != null) {
                BalanceSection(
                    Budget.balance(l.profile, l.burn, l.activity.dayFractionLeft, l.meals, store.deficit),
                    store.deficit,
                ) { store.deficit = it; reload++ }
            } else {
                FinishedDay(l.summary)
            }
            if (sleepAllowed) {
                Line("שינה בפועל", l.summary.sleepMinutes?.let { sleepText(it) } ?: "אין נתונים")
            } else {
                OutlinedButton(onClick = { ask.launch(setOf(HealthSource.SLEEP_PERMISSION)) }) { Text("הוספת נתוני שינה") }
            }
            HorizontalDivider()
            MealSection(
                l.meals, l.usual,
                onAdd = { scope.launch { db.add(l.date, it); reload++ } },
                onDelete = { scope.launch { db.delete(it.id); reload++ } },
            )
            ProductSection(
                l.products, model.takeIf { connected }, context,
                onEat = { scope.launch { db.add(l.date, it); reload++ } },
                onSave = { scope.launch { db.saveProduct(it); reload++ } },
                onDelete = { scope.launch { db.deleteProduct(it.id); reload++ } },
            )
            HorizontalDivider()
            if (l.history.isNotEmpty()) {
                Text("הימים האחרונים", style = MaterialTheme.typography.titleLarge)
                l.history.forEach { d -> TextButton(onClick = { go(d.day) }, Modifier.fillMaxWidth()) { Line(dayName(d.day), resultText(d)) } }
                HorizontalDivider()
            }
            if (l.isToday) {
                BodySection(l.scale, onChanged = { reload++ }, onUser = { store.scaleUser = it; reload++ })
                GirthSection(l.girths, db, context) { reload++ }
                HorizontalDivider()
            }
            if (l.activity != null && l.burn != null) BurnDetails(l.activity, l.burn, l.profile.weightKg)
            ModelSettings(key, connected) { connected = key.exists }
            if (l.isToday && l.burn != null) Compare(store, l.burn.total.roundToInt())
        } else if (error == null) Body("טוען...")
        TextButton(onClick = onEditProfile) { Text("עריכת פרופיל") }
    }
}

@Composable
private fun Freshness(a: DayActivity?, context: Context) {
    Body(
        a?.lastUpdate?.let { "צעדים ואימונים עודכנו ${ago(it)}" }
            ?: "עוד לא הגיעו היום צעדים או אימונים.",
    )
    val open = remember { context.packageManager.getLaunchIntentForPackage(SAMSUNG_HEALTH) }
    if (open != null) OutlinedButton(onClick = { context.startActivity(open) }) { Text("סנכרון ב-Samsung Health") }
}

@Composable
private fun BurnDetails(a: DayActivity, burn: Burn, weightKg: Double) {
    Text("איך חושבה השריפה", style = MaterialTheme.typography.titleLarge)
    Line("לפי משקל", "%.1f ק״ג".format(Locale.US, weightKg))
    Line("מנוחה", "${burn.resting.roundToInt()}")
    Line("הליכה (${a.steps} צעדים בסך הכול)", "${burn.walking.roundToInt()}")
    Line("אימונים (${a.workouts.size})", "${burn.workouts.roundToInt()}")
    if (a.workouts.any { it.totalKcal == null }) Body("יש אימון שהגיע בלי קלוריות, ולכן נספר לפי מנוחה וצעדים.")
    if (a.sources.isNotEmpty()) Body("מקורות: ${a.sources.joinToString()}")
}

private fun ago(t: Instant): String {
    val m = Duration.between(t, Instant.now()).toMinutes()
    return when {
        m < 1 -> "עכשיו"
        m < 60 -> "לפני $m דקות"
        else -> "לפני ${m / 60} שעות"
    }
}

private fun sleepText(minutes: Int) = "${minutes / 60} שעות ו-${minutes % 60} דקות"

private fun dayName(d: LocalDate) =
    if (d == LocalDate.now().minusDays(1)) "אתמול" else d.format(DateTimeFormatter.ofPattern("dd/MM"))

private fun resultText(d: DaySummary): String {
    val r = d.result?.roundToInt() ?: return "לא נרשם אוכל"
    return if (r <= 0) "גירעון ${abs(r)}" else "עודף $r"
}
