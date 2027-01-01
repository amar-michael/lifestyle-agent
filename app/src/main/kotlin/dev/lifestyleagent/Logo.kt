package dev.lifestyleagent

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.lifestyleagent.core.BodyShape
import dev.lifestyleagent.core.Profile
import dev.lifestyleagent.core.Sex
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Top of the home page: the logo, with the settings button beside it. */
@Composable
internal fun LogoBar(onSettings: () -> Unit) =
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(24.dp), color = HoloNight) {
        Box {
            Logo(Modifier.fillMaxWidth().height(112.dp))
            IconButton(onSettings, Modifier.align(Alignment.CenterEnd).padding(end = 6.dp)) {
                Icon(painterResource(R.drawable.ic_settings), "הגדרות", tint = HoloLight)
            }
        }
    }

// Corners of each letter, as shares of its height, clockwise from the top left.
private const val WIDE = .56f
private const val BAR = .19f
private val L = listOf(0f to 0f, BAR to 0f, BAR to 1 - BAR, WIDE to 1 - BAR, WIDE to 1f, 0f to 1f)
private val F = listOf(0f to 0f, WIDE to 0f, WIDE to BAR, BAR to BAR, BAR to .41f, .48f to .41f, .48f to .6f, BAR to .6f, BAR to 1f, 0f to 1f)
private val E = listOf(
    0f to 0f, WIDE to 0f, WIDE to BAR, BAR to BAR, BAR to .41f, .48f to .41f, .48f to .6f, BAR to .6f,
    BAR to 1 - BAR, WIDE to 1 - BAR, WIDE to 1f, 0f to 1f,
)
private const val GAP = .24f
private const val FIGURE = .52f

/** LIFE in letters of light; its I is a small turning body. It is always the same body, not the user's. */
@Composable
private fun Logo(modifier: Modifier) {
    val clock = rememberInfiniteTransition(label = "logo")
    val turn by clock.animateFloat(0f, 2 * PI.toFloat(), infiniteRepeatable(tween(14_000, easing = LinearEasing)), "turn")
    val scan by clock.animateFloat(-.2f, 1.6f, infiniteRepeatable(tween(4_200, easing = LinearEasing)), "scan")
    // At this size the full mesh would melt into a blot, so fewer lines are drawn.
    val body = remember { Mesh(BodyShape.of(Profile(Sex.MALE, 30, 178.0, 73.0), emptyMap()), sides = 12, every = 3, boost = 1.9f) }
    val measurer = rememberTextMeasurer()
    val small = remember(measurer) {
        measurer.measure("STYLE AGENT", TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 3.4.sp))
    }
    Canvas(modifier.semantics { contentDescription = "Lifestyle Agent"; heading() }) {
        val h = 44.dp.toPx()
        val base = 78.dp.toPx()
        val left = (size.width - (3 * WIDE + FIGURE + 3 * GAP) * h) / 2
        val first = left
        val figure = first + (WIDE + GAP) * h
        val second = figure + (FIGURE + GAP) * h
        val third = second + (WIDE + GAP) * h
        // The letters lean with the turning body, so all four seem to stand in one space.
        val lean = Offset(sin(turn) * .13f * h, -.07f * h)
        letter(L, Offset(first, base - h), h, lean, scan)
        letter(F, Offset(second, base - h), h, lean, scan)
        letter(E, Offset(third, base - h), h, lean, scan)

        val middle = figure + FIGURE * h / 2
        for ((wide, alpha) in listOf(1.25f to .35f, .85f to .7f)) {
            val w = wide * FIGURE * h
            drawOval(HoloLight, Offset(middle - w / 2, base - w * .13f), Size(w, w * .26f), alpha, Stroke(1.dp.toPx()))
        }
        drawCircle(Brush.radialGradient(listOf(HoloLight.copy(alpha = .28f), Color.Transparent), Offset(middle, base - h * .6f), h * .8f), h * .8f, Offset(middle, base - h * .6f))
        val box = h * 1.36f / TALL
        val top = base - box * FLOOR
        inset(middle - h, top, size.width - middle - h, size.height - top - box) { body.draw(this, turn, scan) }

        drawText(small, HoloLight, Offset((size.width - small.size.width) / 2 + 1.7.sp.toPx(), base + 9.dp.toPx()), .85f)
    }
}

/** A block letter: faint back, edges to the front, and a front filled with slices like the body's. */
private fun DrawScope.letter(corners: List<Pair<Float, Float>>, at: Offset, h: Float, lean: Offset, scan: Float) {
    val front = corners.map { (x, y) -> Offset(at.x + x * h, at.y + y * h) }
    fun outline(points: List<Offset>) = Path().apply {
        points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
        close()
    }
    val line = 1.dp.toPx()
    drawPath(outline(front.map { it + lean }), HoloLight, .3f, Stroke(line))
    front.forEach { drawLine(HoloLight, it, it + lean, line, alpha = .3f) }
    val face = outline(front)
    clipPath(face) {
        drawRect(HoloNight, at, Size(WIDE * h, h), .6f)
        for (i in 1 until SLICES) {
            val up = 1f - i / SLICES.toFloat()
            val glow = (1f - abs(up - scan) / .12f).coerceAtLeast(0f)
            val y = at.y + h * i / SLICES
            drawLine(HoloLight, Offset(at.x, y), Offset(at.x + WIDE * h, y), line, alpha = .35f + .65f * glow)
        }
    }
    drawPath(face, HoloLight, .16f, Stroke(5 * line))
    drawPath(face, HoloLight, 1f, Stroke(1.4f * line))
}

private const val SLICES = 14
