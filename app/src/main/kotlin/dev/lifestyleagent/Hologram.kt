package dev.lifestyleagent

import android.graphics.Paint
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import dev.lifestyleagent.core.BodyShape
import dev.lifestyleagent.core.Girth
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.delay

internal val HoloNight = Color(0xFF071420)
internal val HoloLight = Color(0xFF55E0FF)

/** Text beside one measured place. */
internal data class HoloLabel(val part: Girth, val name: String, val value: String)

/**
 * The body as lines of light, turning slowly. With [labels] a finger turns it too, and while it does
 * each measured place shows its figure; they stay long enough to be read and then the turning goes on.
 */
@Composable
internal fun Hologram(shape: BodyShape, modifier: Modifier, labels: List<HoloLabel>? = null) {
    val scan by rememberInfiniteTransition(label = "hologram")
        .animateFloat(-.1f, 1.1f, infiniteRepeatable(tween(4_200, easing = LinearEasing)), "scan")
    var angle by remember { mutableFloatStateOf(0f) }
    var held by remember { mutableStateOf(false) }
    var touches by remember { mutableIntStateOf(0) }
    var reading by remember { mutableStateOf(false) }
    val shown by animateFloatAsState(if (reading) 1f else 0f, tween(450), label = "labels")
    LaunchedEffect(touches, held) {
        if (touches == 0) return@LaunchedEffect
        reading = true
        if (!held) { delay(READ_MILLIS); reading = false }
    }
    LaunchedEffect(Unit) {
        var last = withFrameNanos { it }
        while (true) withFrameNanos { now ->
            if (!reading) angle += (now - last) / 1e9f * TURN_PER_SECOND
            last = now
        }
    }
    val mesh = remember(shape) { Mesh(shape) }
    val measurer = rememberTextMeasurer()
    val small = MaterialTheme.typography.labelMedium
    val large = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
    val texts = remember(labels) { labels.orEmpty().map { Triple(it.part, measurer.measure(it.name, small), measurer.measure(it.value, large)) } }
    val touch = if (labels == null) Modifier else Modifier
        .pointerInput(Unit) { detectTapGestures { touches++ } }
        .pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragStart = { held = true; touches++ }, onDragEnd = { held = false }, onDragCancel = { held = false },
            ) { change, dx -> change.consume(); angle += dx / 180f }
        }
    Canvas(modifier.then(touch).semantics { contentDescription = "דמות של הגוף לפי המדידות האחרונות" }) {
        // Read here and not above, so that only the drawing is repeated for every frame.
        stage()
        mesh.draw(this, angle, scan)
        if (shown > 0f) texts.forEach { (part, name, value) -> callout(shape, part, name, value, angle, shown) }
    }
}

private const val READ_MILLIS = 5_000L
private const val TURN_PER_SECOND = .4f
internal val HoloGold = Color(0xFFFFC76B)

/** Side (-1 left, 1 right; null for a limb, which changes sides as it turns) and the height of the text. */
private fun row(part: Girth): Pair<Int?, Float> = when (part) {
    Girth.HEAD -> -1 to .95f
    Girth.SHOULDER -> -1 to .84f
    Girth.WAIST -> -1 to .59f
    Girth.NECK -> 1 to .89f
    Girth.CHEST -> 1 to .78f
    Girth.HIP -> 1 to .55f
    Girth.LEFT_ARM, Girth.RIGHT_ARM -> null to .68f
    Girth.LEFT_THIGH, Girth.RIGHT_THIGH -> null to .43f
    Girth.LEFT_CALF, Girth.RIGHT_CALF -> null to .215f
}

/** A gold band around the measured place, and a line from it to the figure at the edge. */
private fun DrawScope.callout(shape: BodyShape, part: Girth, name: TextLayoutResult, value: TextLayoutResult, turn: Float, shown: Float) {
    val r = shape.places[part] ?: return
    val scale = size.height * TALL / shape.heightCm.toFloat()
    val c = cos(turn); val s = sin(turn)
    fun at(x: Float, z: Float): Offset {
        val depth = z * c - x * s
        return Offset(
            size.width / 2 + (x * c + z * s) * scale * (1f + depth / (shape.heightCm.toFloat() * 5f)),
            size.height * FLOOR - r.y.toFloat() * scale + depth * scale * TILT,
        )
    }
    val (fixed, height) = row(part)
    val middle = at(r.x.toFloat(), r.z.toFloat())
    val side = fixed ?: if (middle.x < size.width / 2) -1 else 1
    // Seen from the side both limbs are in the middle; their figures fade there instead of jumping across.
    val alpha = shown * if (fixed != null) 1f else ((abs(c) - .25f) / .35f).coerceIn(0f, 1f)
    if (alpha <= 0f) return

    val band = Path()
    var edge = middle
    for (k in 0..36) {
        val p = at((r.x + r.a * 1.03 * cos(2 * PI * k / 36)).toFloat(), (r.z + r.b * 1.03 * sin(2 * PI * k / 36)).toFloat())
        if (k == 0) band.moveTo(p.x, p.y) else band.lineTo(p.x, p.y)
        if ((p.x - edge.x) * side > 0) edge = p
    }
    drawPath(band, HoloGold, alpha, Stroke(1.8.dp.toPx()))

    val wide = maxOf(name.size.width, value.size.width)
    val gap = 14.dp.toPx()
    val left = if (side < 0) gap else size.width - gap - wide
    val y = size.height * FLOOR - height * size.height * TALL
    val end = Offset(if (side < 0) left + wide + 6.dp.toPx() else left - 6.dp.toPx(), y)
    drawLine(HoloGold, edge, end, 1.dp.toPx(), alpha = alpha * .7f)
    drawCircle(HoloGold, 3.dp.toPx(), edge, alpha)
    fun place(t: TextLayoutResult, top: Float, color: Color) =
        drawText(t, color, Offset(if (side < 0) left + wide - t.size.width else left, top), alpha)
    place(name, y - name.size.height, HoloLight)
    place(value, y - 2.dp.toPx(), Color.White)
}

/** Share of the picture the body takes, where its feet are, and how far we look down on it. */
internal const val TALL = .86f
internal const val FLOOR = .935f
private const val TILT = .10f

/** The light the body stands in. */
private fun DrawScope.stage() {
    val floor = Offset(size.width / 2, size.height * .935f)
    val w = minOf(size.width * .84f, size.height * .5f)
    drawOval(
        Brush.radialGradient(listOf(HoloLight.copy(alpha = .35f), Color.Transparent), floor, w / 2),
        Offset(floor.x - w / 2, floor.y - w * .13f), Size(w, w * .26f),
    )
    for ((part, alpha) in listOf(1f to .35f, .78f to .6f, .5f to .25f)) {
        drawOval(HoloLight.copy(alpha = alpha), Offset(floor.x - w * part / 2, floor.y - w * .11f * part), Size(w * part, w * .22f * part), style = Stroke(1.dp.toPx()))
    }
}

/** Lines are sorted by brightness into [LEVELS] arrays that are reused, so a frame allocates almost nothing. */
internal class Mesh(private val shape: BodyShape, private val sides: Int = 28, every: Int = 1, private val boost: Float = 1f) {
    /** Every n-th slice, and always the last so that no limb is cut short. */
    private val parts = shape.parts.map { part -> part.filterIndexed { i, _ -> i % every == 0 || i == part.lastIndex } }
    private val cos = FloatArray(sides) { cos(2 * PI * it / sides).toFloat() }
    private val sin = FloatArray(sides) { sin(2 * PI * it / sides).toFloat() }
    private val rings = parts.sumOf { it.size }
    private val lines = Array(LEVELS) { FloatArray(rings * sides * 2 * 4) }
    private val used = IntArray(LEVELS)
    private val px = Array(2) { FloatArray(sides) }
    private val py = Array(2) { FloatArray(sides) }
    private val light = Array(2) { FloatArray(sides) }
    private val paint = Paint().apply { isAntiAlias = true; strokeCap = Paint.Cap.ROUND }

    fun draw(scope: DrawScope, turn: Float, scan: Float) = with(scope) {
        used.fill(0)
        val tall = shape.heightCm.toFloat()
        val scale = size.height * TALL / tall
        val floor = size.height * FLOOR
        val c = cos(turn)
        val s = sin(turn)
        for (part in parts) {
            part.forEachIndexed { i, r ->
                val row = i % 2
                val a = r.a.toFloat(); val b = r.b.toFloat(); val x0 = r.x.toFloat(); val z0 = r.z.toFloat(); val y = r.y.toFloat()
                val glow = (1f - abs(y / tall - scan) / .05f).coerceAtLeast(0f)
                for (k in 0 until sides) {
                    val x = x0 + a * cos[k]
                    val z = z0 + b * sin[k]
                    val depth = z * c - x * s // towards the viewer
                    val near = 1f + depth / (tall * 5f)
                    px[row][k] = size.width / 2 + (x * c + z * s) * scale * near
                    // Seen slightly from above, so the slices look round.
                    py[row][k] = floor - y * scale + depth * scale * TILT
                    val nx = cos[k] / a; val nz = sin[k] / b
                    val facing = (nz * c - nx * s) / sqrt(nx * nx + nz * nz)
                    // The outline is brightest, like light on glass; the far side stays faint.
                    val edge = 1f - abs(facing)
                    light[row][k] = ((if (facing < 0) .05f + .18f * edge else (.20f + .62f * edge * edge) * boost) + glow * .5f).coerceIn(0f, 1f)
                }
                for (k in 0 until sides) {
                    val n = (k + 1) % sides
                    line(px[row][k], py[row][k], px[row][n], py[row][n], light[row][k])
                    if (i > 0 && k % 2 == 0) line(px[1 - row][k], py[1 - row][k], px[row][k], py[row][k], light[row][k] * .8f)
                }
            }
        }
        drawIntoCanvas { canvas ->
            for (level in 0 until LEVELS) {
                paint.color = HoloLight.copy(alpha = (level + 1f) / LEVELS).toArgb()
                paint.strokeWidth = (.6f + .8f * level / LEVELS) * density
                canvas.nativeCanvas.drawLines(lines[level], 0, used[level], paint)
            }
        }
    }

    private fun line(x1: Float, y1: Float, x2: Float, y2: Float, brightness: Float) {
        val level = (brightness * LEVELS).toInt().coerceAtMost(LEVELS - 1)
        val to = lines[level]
        var i = used[level]
        to[i++] = x1; to[i++] = y1; to[i++] = x2; to[i++] = y2
        used[level] = i
    }

    private companion object { const val LEVELS = 8 }
}
