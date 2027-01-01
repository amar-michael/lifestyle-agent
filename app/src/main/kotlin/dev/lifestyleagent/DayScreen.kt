package dev.lifestyleagent

import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.lifestyleagent.core.BodyLog
import dev.lifestyleagent.core.Balance
import dev.lifestyleagent.core.Burn
import dev.lifestyleagent.core.DaySummary
import dev.lifestyleagent.core.Energy
import dev.lifestyleagent.core.GirthReading
import dev.lifestyleagent.core.Macros
import dev.lifestyleagent.core.Meal
import dev.lifestyleagent.core.Profile
import dev.lifestyleagent.core.withWeight
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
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
    val mealDay: MealDay,
    /** Null for an old day that is shown from the saved summary. */
    val activity: DayActivity?,
    val burn: Burn?,
    /** Only for today. */
    val balance: Balance?,
    /** With the weight known on that day. */
    val profile: Profile,
    val scale: ScaleState,
    val girths: List<GirthReading>,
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
    val p = profileOn(date)
    val balance = if (date == today && fresh != null) balance(source, store, Today(p, fresh.second, fresh.third), meals) else null
    return Loaded(
        date = date,
        isToday = date == today,
        summary = (fresh?.first ?: saved!!).copy(eaten = if (meals.isEmpty()) null else meals.sumOf { it.kcal }),
        meals = meals,
        mealDay = mealDay(source, store, db, date, balance),
        activity = fresh?.second,
        burn = fresh?.third,
        balance = balance,
        profile = p,
        scale = scale,
        girths = db.girths(),
    )
}

@Composable
internal fun DayScreen(profile: Profile, store: Store, db: MealDb) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val source = remember { HealthSource(context) }
    val scaleSource = remember { ScaleSource(context) }
    var chosen by remember { mutableStateOf<LocalDate?>(null) } // null follows today, also past midnight
    var allowed by remember { mutableStateOf<Boolean?>(null) }
    var sleepAllowed by remember { mutableStateOf(true) }
    var loaded by remember { mutableStateOf<Loaded?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { reload++ }

    // Runs only while the screen is in front: at once on return, then every minute.
    LaunchedEffect(chosen, reload, profile) {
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
        LogoBar {
            context.startActivity(Intent(context, SettingsActivity::class.java))
        }
        error?.let { Body(it) }
        if (allowed == false) {
            Body("כדי לחשב, צריך הרשאה לקרוא צעדים, אימונים וקלוריות מ-Health Connect.")
            Button(onClick = { ask.launch(HealthSource.PERMISSIONS + HealthSource.SLEEP_PERMISSION) }) { Text("אישור גישה") }
        } else if (l != null) {
            DaySwitcher(l.date, l.isToday, onDay = ::go, onToday = { chosen = null })
            if (l.balance != null && l.burn != null) {
                l.activity?.let {
                    Text(
                        updatedText(it), Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val goal = Goal(store.deficit, store.macros)
                val targets = Macros.targets(l.profile, l.balance.target, goal.deficit, goal.macros)
                BalanceSection(
                    l.balance, l.burn, l.summary.steps, macroRings(l.meals, targets), goal, targets,
                    onGoal = { store.deficit = it.deficit; store.macros = it.macros; reload++ },
                ) { SyncButton(context) }
            } else {
                FinishedDay(l.summary)
            }
            if (sleepAllowed) {
                l.summary.sleepMinutes?.let { SleepLine(it, l.activity?.night) }
            } else {
                OutlinedButton(onClick = { ask.launch(setOf(HealthSource.SLEEP_PERMISSION)) }) { Text("הוספת נתוני שינה") }
            }
            if (l.isToday) BodyCard(l.profile, l.scale, l.girths) { context.startActivity(Intent(context, BodyActivity::class.java)) }
            MealCard(l.mealDay) { context.startActivity(MealsActivity.intent(context, l.date.takeIf { !l.isToday })) }
        } else if (error == null) Body("טוען...")
    }
}

private fun updatedText(a: DayActivity) =
    a.lastUpdate?.let { "עודכן ${ago(it)}" } ?: "עוד לא הגיעו היום נתונים מהשעון"

@Composable
private fun SyncButton(context: Context) {
    val open = remember { context.packageManager.getLaunchIntentForPackage(SAMSUNG_HEALTH) }
    if (open != null) OutlinedButton(onClick = { context.startActivity(open) }, Modifier.fillMaxWidth()) { Text("סנכרון ב-Samsung Health") }
}

private fun ago(t: Instant): String {
    val m = Duration.between(t, Instant.now()).toMinutes()
    return when {
        m < 1 -> "עכשיו"
        m < 60 -> "לפני $m דקות"
        else -> "לפני ${m / 60} שעות"
    }
}

internal fun dayName(d: LocalDate) =
    if (d == LocalDate.now().minusDays(1)) "אתמול" else d.format(DateTimeFormatter.ofPattern("dd/MM"))
