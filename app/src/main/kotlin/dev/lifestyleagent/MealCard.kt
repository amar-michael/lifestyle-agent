package dev.lifestyleagent

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.lifestyleagent.core.MealState
import dev.lifestyleagent.core.PlanEntry
import java.time.Duration
import java.time.Instant

/** On the home page: the last meal, the next one, and how far along the day is. A tap opens the meals page. */
@Composable
internal fun MealCard(d: MealDay, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(onOpen, Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = colors.surfaceContainer) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("הארוחות שלי", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                MealDots(d.entries.filter { it.planned })
                Icon(painterResource(R.drawable.ic_forward), null, tint = colors.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(10.dp)) {
                val last = d.entries.lastOrNull { it.state == MealState.EATEN }
                Panel(
                    Modifier.weight(1f), R.drawable.ic_check, "אכלת לאחרונה", colors.surface,
                    big = last?.let { e -> e.time?.let(::clock) ?: "היום" } ?: "עדיין לא",
                    small = last?.let { e -> e.meals.joinToString(", ") { it.name } } ?: "אפשר לרשום בלחיצה",
                    strong = last?.let { e -> "${number(e.meals.sumOf { it.kcal })} קלוריות" },
                )
                if (d.isPast) return@Row
                val next = d.entries.find { it.state == MealState.NEXT }
                Panel(
                    Modifier.weight(1f), R.drawable.ic_clock, "הארוחה הבאה", colors.primaryContainer,
                    big = when { next != null -> clock(next.time!!); d.wake == null -> "מתי קמת?"; else -> "סיימת" },
                    small = when {
                        next != null -> until(next.time!!)
                        d.wake == null -> "לפי זה מסדרים את הארוחות"
                        else -> "אין עוד ארוחות בתוכנית"
                    },
                    strong = if (next == null) null else mealSize(d.perMeal),
                )
            }
        }
    }
}

@Composable
private fun Panel(modifier: Modifier, icon: Int, title: String, color: Color, big: String, small: String, strong: String?) =
    Surface(modifier.fillMaxHeight(), RoundedCornerShape(18.dp), color = color) {
        Column(Modifier.padding(12.dp), Arrangement.spacedBy(3.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(icon), null, Modifier.size(15.dp), MaterialTheme.colorScheme.primary)
                Text(title, style = MaterialTheme.typography.labelMedium)
            }
            Text(big, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(small, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (strong != null) Text(strong, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
    }

/** One dot per planned meal: full when eaten, ringed when next, faint when missed. */
@Composable
private fun MealDots(slots: List<PlanEntry>) = Row(Modifier.padding(horizontal = 8.dp), Arrangement.spacedBy(5.dp)) {
    slots.forEach { StateDot(it.state, 9) }
}

@Composable
internal fun StateDot(state: MealState, size: Int) {
    val c = MaterialTheme.colorScheme
    val dot = Modifier.size(size.dp)
    when (state) {
        MealState.EATEN -> Box(dot.background(c.primary, CircleShape))
        MealState.NEXT -> Box(dot.border(2.5.dp, c.primary, CircleShape))
        MealState.LATER -> Box(dot.border(1.dp, c.outline, CircleShape))
        MealState.MISSED -> Box(dot.background(c.outlineVariant, CircleShape))
    }
}

/** Never suggests skipping a meal, even when the target was passed. */
internal fun mealSize(kcal: Int?): String? = when {
    kcal == null -> null
    kcal < 100 -> "ארוחה קלה"
    else -> "בערך ${number(kcal)} קלוריות"
}

internal fun until(t: Instant): String {
    val m = Duration.between(Instant.now(), t).toMinutes()
    return when {
        m < 1 -> "הגיע הזמן"
        m < 60 -> "בעוד $m דקות"
        else -> "בעוד ${m / 60}:${"%02d".format(m % 60)} שעות"
    }
}
