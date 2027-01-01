package dev.lifestyleagent

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import dev.lifestyleagent.core.BodyLog
import dev.lifestyleagent.core.BodyReading
import dev.lifestyleagent.core.BodyValue
import dev.lifestyleagent.core.Girth
import dev.lifestyleagent.core.GirthReading
import dev.lifestyleagent.core.Girths
import dev.lifestyleagent.core.Xls
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_FILE_BYTES = 5_000_000

/** From the top down, with left and right side by side. */
private val ORDER = listOf(
    Girth.SHOULDER, Girth.CHEST, Girth.WAIST, Girth.HIP, Girth.NECK, Girth.HEAD,
    Girth.RIGHT_ARM, Girth.LEFT_ARM, Girth.RIGHT_THIGH, Girth.LEFT_THIGH, Girth.RIGHT_CALF, Girth.LEFT_CALF,
)

internal fun label(g: Girth) = when (g) {
    Girth.WAIST -> "מותניים"
    Girth.HIP -> "ירכיים"
    Girth.CHEST -> "חזה"
    Girth.SHOULDER -> "כתפיים"
    Girth.NECK -> "צוואר"
    Girth.LEFT_ARM -> "זרוע שמאל"
    Girth.RIGHT_ARM -> "זרוע ימין"
    Girth.LEFT_THIGH -> "ירך שמאל"
    Girth.RIGHT_THIGH -> "ירך ימין"
    Girth.LEFT_CALF -> "שוק שמאל"
    Girth.RIGHT_CALF -> "שוק ימין"
    Girth.HEAD -> "ראש"
}

/** Imports a shared or chosen file and returns what to tell the user. Importing it again adds nothing. */
internal suspend fun importGirths(context: Context, file: Uri, db: MealDb): String = withContext(Dispatchers.IO) {
    try {
        val table = Girths.parse(Xls.firstSheet(read(context, file)))
        val added = db.addGirths(table.readings)
        val ignored = if (table.ignored == 0) "" else " דילגתי על ${table.ignored} ערכים קטנים או גדולים מדי."
        when {
            table.readings.isEmpty() -> "אין בקובץ מדידות תקינות.$ignored"
            added == 0 -> "כל המדידות בקובץ כבר היו כאן.$ignored"
            else -> "נוספו $added מדידות.$ignored"
        }
    } catch (e: IllegalArgumentException) {
        "זה לא קובץ היקפים שאני מכיר."
    } catch (e: IOException) {
        "לא הצלחתי לקרוא את הקובץ."
    } catch (e: SecurityException) {
        "אין גישה לקובץ. אפשר לשתף אותו שוב."
    }
}

private fun read(context: Context, file: Uri): ByteArray {
    require(file.scheme == "content") { "only files handed over by another app" }
    val out = ByteArrayOutputStream()
    (context.contentResolver.openInputStream(file) ?: throw IOException("no file")).use { input ->
        val buffer = ByteArray(16_384)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            require(out.size() <= MAX_FILE_BYTES) { "too large" }
        }
    }
    return out.toByteArray()
}

@Composable
internal fun GirthSection(readings: List<GirthReading>, db: MealDb, context: Context, onChanged: () -> Unit) {
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file != null) scope.launch { message = importGirths(context, file, db); onChanged() }
    }
    Text("היקפים", style = MaterialTheme.typography.titleLarge)
    if (readings.isEmpty()) {
        Body("אחרי מדידה, מייצאים קובץ מאפליקציית המדידות ומשתפים אותו לכאן.")
    } else {
        val trends = remember(readings) {
            BodyLog.trends(readings.map { r ->
                BodyReading(r.time.atZone(ZoneId.systemDefault()).toInstant(), r.cm.map { (g, v) -> BodyValue(g.name, g.name, v, "cm") })
            })
        }
        val newest = trends.values.maxOf { it.latestAt }
        Body("מדידה אחרונה: ${date(newest)}. השינוי הוא מאז ${date(trends.values.minOf { it.startAt })}.")
        val tiles = Girth.entries.sortedBy { ORDER.indexOf(it) }.mapNotNull { g ->
            trends[g.name]?.let { t ->
                val old = if (date(t.latestAt) == date(newest)) "" else " (${date(t.latestAt)})"
                Triple(label(g) + old, amount(t.latest.value, "cm"), changeText(t))
            }
        }
        Tiles(tiles)
    }
    message?.let { Body(it) }
    OutlinedButton(onClick = { pick.launch(arrayOf("*/*")) }) { Text("בחירת קובץ היקפים") }
    if (readings.isNotEmpty()) {
        TextButton(onClick = {
            if (confirmDelete) scope.launch { db.deleteGirths(); message = null; onChanged() }
            confirmDelete = !confirmDelete
        }) { Text(if (confirmDelete) "לחיצה נוספת תמחק את כל ההיקפים" else "מחיקת ההיקפים") }
    }
}
