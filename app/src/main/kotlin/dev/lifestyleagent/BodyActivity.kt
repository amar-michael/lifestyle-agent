package dev.lifestyleagent

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import dev.lifestyleagent.core.BodyLog
import dev.lifestyleagent.core.BodyShape
import dev.lifestyleagent.core.Girth
import dev.lifestyleagent.core.GirthReading
import dev.lifestyleagent.core.Profile
import dev.lifestyleagent.core.withWeight
import java.time.Instant
import kotlinx.coroutines.CancellationException

/** The body page: the hologram, and under it every weight and girth figure. */
class BodyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        nightEdges()
        val store = Store(this)
        val db = MealDb(applicationContext)
        setContent { BodyScreen(store, db, onBack = ::finish) }
    }
}

private data class BodyState(val scale: ScaleState, val girths: List<GirthReading>, val profile: Profile?)

@Composable
private fun BodyScreen(store: Store, db: MealDb, onBack: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val source = remember { ScaleSource(context) }
    var state by remember { mutableStateOf<BodyState?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                val scale = source.read(store.scaleUser)
                val weight = BodyLog.weightBefore((scale as? ScaleState.Ready)?.readings.orEmpty(), Instant.now())
                state = BodyState(scale, db.girths(), store.profile?.withWeight(weight))
                error = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "לא הצלחתי לקרוא את המדידות (${e.javaClass.simpleName})."
            }
        }
    }
    Screen {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(painterResource(R.drawable.ic_back), "חזרה") }
            Title("הגוף שלי")
        }
        error?.let { Body(it) }
        val s = state
        if (s == null) {
            if (error == null) Body("טוען...")
            return@Screen
        }
        s.profile?.let { p ->
            val latest = remember(s) { BodyShape.latest(s.girths) }
            val shape = remember(s) { BodyShape.of(p, latest) }
            val labels = remember(s) { shape.measured.map { HoloLabel(it, label(it), amount(latest.getValue(it), "cm")) } }
            Surface(Modifier.fillMaxWidth(), RoundedCornerShape(28.dp), color = HoloNight) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Hologram(shape, Modifier.fillMaxWidth().height(460.dp), labels)
                    Text(
                        when (shape.measured.size) {
                            0 -> "הערכה לפי גובה ומשקל. היקפים יהפכו אותה למדויקת."
                            Girth.entries.size -> "לפי כל ההיקפים האחרונים. סיבוב באצבע מציג את המידות."
                            else -> "לפי ${shape.measured.size} היקפים שנמדדו, והשאר הערכה. סיבוב באצבע מציג את המידות."
                        },
                        Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                        color = HoloLight, style = MaterialTheme.typography.bodySmall,
                    )
                    if (shape.doubtful.isNotEmpty()) {
                        Text(
                            "לא נכנסו לדמות, כי הן לא מתאימות לגובה ולמשקל: ${shape.doubtful.joinToString { label(it) }}. כדאי למדוד שוב.",
                            Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                            color = HoloLight, style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
        BodySection(s.scale, onChanged = { reload++ }, onUser = { store.scaleUser = it; reload++ })
        GirthSection(s.girths, db, context) { reload++ }
    }
}

/** On the home page: the hologram beside the main figures. */
@Composable
internal fun BodyCard(profile: Profile, scale: ScaleState, girths: List<GirthReading>, onOpen: () -> Unit) {
    val shape = remember(profile, girths) { BodyShape.of(profile, BodyShape.latest(girths)) }
    val trends = remember(scale) { BodyLog.trends((scale as? ScaleState.Ready)?.readings.orEmpty()) }
    Surface(onOpen, Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = HoloNight) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(10.dp)) {
                Text("הגוף שלי", color = HoloLight, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Figure("משקל", amount(profile.weightKg, "kg"))
                trends["builtin.body_fat"]?.latest?.let { Figure("שומן", amount(it.value, it.unit)) }
                trends["builtin.muscle"]?.latest?.let { Figure("שריר", amount(it.value, it.unit)) }
                BodyShape.latest(girths)[Girth.WAIST]?.let { Figure("מותניים", amount(it, "cm")) }
            }
            Hologram(shape, Modifier.weight(1.1f).height(270.dp))
        }
    }
}

@Composable
private fun Figure(label: String, value: String) = Column {
    Text(label, color = HoloLight.copy(alpha = .8f), style = MaterialTheme.typography.labelMedium)
    Text(value, color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
}

/** Two tiles in a row; an odd one at the end keeps its half. */
@Composable
internal fun Tiles(items: List<Triple<String, String, String>>) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    items.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pair.forEach { (label, value, note) ->
                Surface(Modifier.weight(1f), RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column(Modifier.padding(14.dp)) {
                        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (pair.size == 1) Column(Modifier.weight(1f)) {}
        }
    }
}
