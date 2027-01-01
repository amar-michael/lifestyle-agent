package dev.lifestyleagent

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.lifestyleagent.core.Balance
import dev.lifestyleagent.core.MacroEaten
import dev.lifestyleagent.core.MacroTargets
import dev.lifestyleagent.core.Meal
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val Calories = Color(0xFF338CED)

/** One inner ring: grams eaten out of the daily target. */
internal data class MacroRing(val name: String, val eaten: MacroEaten, val target: Int, val color: Color)

internal fun macroRings(meals: List<Meal>, t: MacroTargets) = listOf(
    MacroRing("חלבון", MacroEaten.of(meals) { it.protein }, t.protein, Color(0xFF00A888)),
    MacroRing("פחמימות", MacroEaten.of(meals) { it.carbs }, t.carbs, Color(0xFF9887EF)),
    MacroRing("שומן", MacroEaten.of(meals) { it.fat }, t.fat, Color(0xFFE76624)),
)

/** How much of [whole] was eaten: 1 fills the ring, and the drawing stops at a second full lap. */
private fun share(eaten: Int, whole: Double) = if (whole <= 0) 0f else (eaten / whole).toFloat().coerceIn(0f, 2f)

/**
 * Soft color up to [target] (a share of the ring, 1 is all of it) and a strong one past it, which
 * brightens the further it goes. Past a full ring the strong color starts a second lap.
 */
private fun DrawScope.ring(color: Color, surface: Color, share: Float, target: Float, width: Float, inset: Float) {
    val box = Size(size.width - 2 * inset, size.height - 2 * inset)
    fun arc(c: Color, from: Float, to: Float, cap: StrokeCap = StrokeCap.Round) =
        drawArc(c, 360f * from - 90f, 360f * (to - from), false, Offset(inset, inset), box, style = Stroke(width, cap = cap))
    arc(lerp(surface, color, 0.18f), 0f, 1f, StrokeCap.Butt)
    val soft = lerp(surface, color, 0.55f)
    if (share > 0f) arc(soft, 0f, minOf(share, 1f))
    val strong = lerp(color, lerp(color, Color.White, 0.3f), ((share - target) / 0.5f).coerceIn(0f, 1f))
    if (share > target && target < 1f) {
        arc(strong, target, minOf(share, 1f))
        arc(soft, (target - 0.05f).coerceAtLeast(0f), target, StrokeCap.Butt) // the round start must not show before the mark
    }
    if (share > 1f) arc(strong, 0f, share - 1f)
}

/** A line across the ring at [target], with its number outside. */
private fun DrawScope.targetMark(target: Float, width: Float, ink: Color, surface: Color, label: TextLayoutResult) {
    val angle = (target * 360 - 90) * PI / 180
    val along = Offset(cos(angle).toFloat(), sin(angle).toFloat())
    val radius = size.width / 2
    val from = center + along * (radius - width - 3.dp.toPx())
    val to = center + along * (radius + 5.dp.toPx())
    drawLine(surface, from, to, 7.dp.toPx())
    drawLine(ink, from, to, 3.dp.toPx(), StrokeCap.Round)
    val w = label.size.width
    val h = label.size.height
    // Far enough out that the number clears the line at any angle.
    val middle = center + along * (radius + 9.dp.toPx() + abs(along.x) * w / 2 + abs(along.y) * h / 2)
    drawText(label, ink, middle - Offset(w / 2f, h / 2f))
}

/**
 * Calories eaten out of the burn expected by midnight, with a mark at the daily target.
 * Inside it a thin ring each for protein, carbs and fat, where a full ring is the target.
 */
@Composable
internal fun CalorieRing(b: Balance, macros: List<MacroRing>, onClick: () -> Unit) {
    val filled by animateFloatAsState(share(b.eaten, b.expectedBurn), tween(900), label = "eaten")
    val macroFilled = macros.map { animateFloatAsState(share(it.eaten.grams, it.target.toDouble()), tween(900), label = it.name) }
    val target = (b.target / b.expectedBurn).toFloat()
    val surface = MaterialTheme.colorScheme.surface
    val ink = MaterialTheme.colorScheme.onSurface
    val label = rememberTextMeasurer().measure(
        number(b.target.roundToInt()), MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
    )

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).clickable(onClick = onClick).clearAndSetSemantics {
            role = Role.Button
            onClick(label = "פירוט") { onClick(); true }
            contentDescription = "נאכלו ${b.eaten} קלוריות מתוך צפי שריפה של ${b.expectedBurn.roundToInt()}. נשרפו עד עכשיו ${b.burnedSoFar.roundToInt()}. היעד ${b.target.roundToInt()}. ${stateText(b)}"
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.padding(horizontal = 30.dp, vertical = 28.dp).widthIn(max = 300.dp).fillMaxWidth().aspectRatio(1f), Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val width = 16.dp.toPx()
                val thin = 7.dp.toPx()
                ring(Calories, surface, filled, target, width, width / 2)
                if (target in 0.02f..0.98f) targetMark(target, width, ink, surface, label)
                macros.forEachIndexed { i, m ->
                    ring(m.color, surface, macroFilled[i].value, 1f, thin, width + 5.dp.toPx() + thin / 2 + i * (thin + 3.dp.toPx()))
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("אכלת", style = MaterialTheme.typography.bodyLarge)
                Text(number(b.eaten), style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.SemiBold)
                Text("מתוך", style = MaterialTheme.typography.bodyMedium)
                // Burned so far, then the forecast, which is what the ring is measured against.
                Text(
                    buildAnnotatedString {
                        append("${number(b.burnedSoFar.roundToInt())}/")
                        withStyle(SpanStyle(fontSize = MaterialTheme.typography.titleLarge.fontSize, fontWeight = FontWeight.Bold)) {
                            append(number(b.expectedBurn.roundToInt()))
                        }
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text("קלוריות", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    Row(Modifier.fillMaxWidth()) { macros.forEach { MacroCell(it, Modifier.weight(1f)) } }
    if (macros.any { !it.eaten.complete }) Body("יש ארוחות שנרשמו בלי כל הערכים, ולכן ייתכן שאכלת יותר מזה.")
}

/** Names the ring by its color and gives grams eaten out of the target. */
@Composable
private fun MacroCell(m: MacroRing, modifier: Modifier) = Column(
    modifier.clearAndSetSemantics { contentDescription = "${m.name}: ${m.eaten.grams} מתוך ${m.target} גרם" },
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).background(m.color, CircleShape))
        Text(m.name, style = MaterialTheme.typography.bodyMedium)
    }
    Text("${m.eaten.grams}/${m.target} ג׳", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
}

internal fun number(n: Int) = "%,d".format(Locale.US, n)
