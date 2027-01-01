package dev.lifestyleagent

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.lifestyleagent.core.Meal
import dev.lifestyleagent.core.Meals
import dev.lifestyleagent.core.Mentions
import dev.lifestyleagent.core.Nutrients
import dev.lifestyleagent.core.Portion
import dev.lifestyleagent.core.Product
import dev.lifestyleagent.core.Resolved
import dev.lifestyleagent.core.Source
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Builds a meal from saved products: choose, say how much, repeat, then log the sum. */
@Composable
internal fun ProductSection(products: List<Product>, model: FoodModel?, context: Context, onEat: (Meal) -> Unit, onSave: (Product) -> Unit, onDelete: (Product) -> Unit) {
    var portions by remember { mutableStateOf(emptyList<Portion>()) }
    var choosing by remember { mutableStateOf<Product?>(null) }
    var editing by remember { mutableStateOf<Product?>(null) }
    var draft by remember { mutableStateOf<LabelDraft?>(null) }
    var questions by remember { mutableStateOf(emptyList<Resolved.Ask>()) }
    var sentence by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun withModel(work: suspend (FoodModel) -> Unit) {
        if (model == null || busy) return
        busy = true
        message = null
        scope.launch {
            try { work(model) } catch (e: ModelException) { message = e.message } finally { busy = false }
        }
    }
    fun readLabel(photo: Uri) = withModel { m ->
        try {
            val d = m.label(Photo.read(context, photo))
            if (d.kcal == null) message = "לא הצלחתי לקרוא קלוריות מהתווית. אפשר לצלם מקרוב, או להשלים ידנית."
            draft = d; editing = null; choosing = null
        } finally {
            Photo.clear(context)
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) readLabel(Photo.target(context))
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(::readLabel) }

    Text("ארוחה מהמוצרים שלי", style = MaterialTheme.typography.titleLarge)
    if (model != null) {
        OutlinedTextField(sentence, { sentence = it }, Modifier.fillMaxWidth(), label = { Text("מה אכלת? אפשר להקליד או להכתיב") })
        Button(enabled = sentence.isNotBlank() && !busy, onClick = {
            withModel { m ->
                val reading = m.meal(sentence, products)
                val found = reading.foods.map { Mentions.resolve(it, products) }
                portions = portions + found.filterIsInstance<Resolved.Ready>().map { it.portion }
                questions = questions + found.filterIsInstance<Resolved.Ask>()
                val unknown = found.filterIsInstance<Resolved.Unknown>()
                message = when {
                    found.isEmpty() -> "לא מצאתי מאכל במשפט."
                    unknown.isNotEmpty() -> "לא הצלחתי להעריך: ${unknown.joinToString { it.name }}."
                    reading.tableProblem != null -> "לא הצלחתי לבדוק במאגר, ולכן חלק מהערכים הם הערכה. הסיבה: ${reading.tableProblem}"
                    else -> null
                }
                if (found.isNotEmpty()) sentence = ""
            }
        }) { Text("הכנת הארוחה") }
    }
    if (busy) Body("בודק...")
    message?.let { Body(it) }
    questions.firstOrNull()?.let { q ->
        Body("${q.product.name}: " + if (q.product.cookedPer100 != null && q.cooked == null) "כמה, ולפני או אחרי בישול?" else "כמה בערך?")
        SourceNote(q.product)
        key(questions.size) { // a fresh form for every question
            Amount(q.product, q.grams, q.cooked, onAdd = { portions = portions + it; questions = questions.drop(1) })
        }
        TextButton(onClick = { questions = questions.drop(1) }) { Text("דילוג") }
    }
    if (products.isEmpty()) Body("שומרים מוצר פעם אחת לפי התווית, ואחר כך רק אומרים כמה אכלתם.")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        products.forEach { p -> FilterChip(choosing?.id == p.id, { choosing = p; draft = null; editing = null }, { Text(p.name) }) }
    }
    choosing?.let { p ->
        Amount(
            p, null, null,
            onAdd = { portions = portions + it; choosing = null },
            onEdit = { editing = p; choosing = null },
            onDelete = { onDelete(p); choosing = null },
        )
    }

    if (portions.isNotEmpty()) {
        portions.forEachIndexed { i, x ->
            Line(x.text, "${x.nutrients.kcal.roundToInt()}")
            SourceNote(x.product)
            TextButton(onClick = { portions = portions.filterIndexed { n, _ -> n != i } }) { Text("הסרת ${x.product.name}") }
        }
        val meal = Meals.of(portions)
        Line("סך הכול", "${meal.kcal} קלוריות")
        Line("חלבון / פחמימות / שומן", listOf(meal.protein, meal.carbs, meal.fat).joinToString(" / ") { it?.toString() ?: "?" })
        Button(onClick = { onEat(meal); portions = emptyList() }) { Text("אכלתי את הארוחה") }
    }

    if (draft != null || editing != null) {
        ProductForm(editing, draft ?: LabelDraft(), products, onSave = { onSave(it); draft = null; editing = null }, onCancel = { draft = null; editing = null })
    } else {
        if (model != null) {
            OutlinedButton(enabled = !busy, onClick = {
                try { camera.launch(Photo.target(context)) } catch (e: ActivityNotFoundException) { message = "אין אפליקציית מצלמה." }
            }) { Text("צילום תווית") }
            OutlinedButton(enabled = !busy, onClick = {
                gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) { Text("תווית מהגלריה") }
        }
        OutlinedButton(onClick = { draft = LabelDraft(); choosing = null }) { Text("מוצר חדש ידנית") }
    }
}

/** Shows which table row was used, so a wrong match can be noticed. */
@Composable
private fun SourceNote(p: Product) {
    val text = when (p.source) {
        Source.LABEL -> return
        Source.TABLE -> "לפי המאגר הלאומי: ${p.reference}"
        Source.MODEL -> "הערכה של המודל, לא לפי תווית או מאגר."
    }
    Text(text, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Amount(
    p: Product, grams0: Double?, cooked0: Boolean?, onAdd: (Portion) -> Unit,
    onEdit: (() -> Unit)? = null, onDelete: (() -> Unit)? = null,
) {
    var text by remember(p) { mutableStateOf(grams0?.let(::trim).orEmpty()) }
    var units by remember(p) { mutableStateOf(false) }
    var cooked by remember(p) { mutableStateOf(cooked0) }
    var confirmDelete by remember(p) { mutableStateOf(false) }
    NumberField(if (units) "כמה יחידות" else "כמה גרם", text) { text = it }
    val unit = p.unitGrams
    if (unit != null) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!units, { units = false }, { Text("גרם") })
            FilterChip(units, { units = true }, { Text("יחידות של ${trim(unit)} גרם") })
        }
    }
    // Asked every time: guessing wrong can change the calories about threefold.
    if (p.cookedPer100 != null) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(cooked == false, { cooked = false }, { Text("משקל לפני בישול") })
            FilterChip(cooked == true, { cooked = true }, { Text("משקל אחרי בישול") })
        }
        if (p.cookedEstimated) Body("היחס בין לפני לאחרי בישול הוא הערכה. שמירת המוצר לפי תווית ושקילה ידייקו אותו.")
    }
    val grams = text.toDoubleOrNull()?.let { if (units && unit != null) it * unit else it }
    val ready = p.cookedPer100 == null || cooked != null
    val portion = if (grams == null || !ready) null else runCatching { Portion(p, grams, p.cookedPer100 != null && cooked == true) }.getOrNull()
    portion?.let { Body("${it.nutrients.kcal.roundToInt()} קלוריות") }
    Button(enabled = portion != null, onClick = { portion?.let(onAdd) }) { Text("הוספה לארוחה") }
    FlowRow {
        if (onEdit != null) TextButton(onClick = onEdit) { Text("עריכת המוצר") }
        if (onDelete != null) TextButton(onClick = { if (confirmDelete) onDelete() else confirmDelete = true }) {
            Text(if (confirmDelete) "לחיצה נוספת תמחק את המוצר" else "מחיקת המוצר")
        }
    }
}

@Composable
private fun ProductForm(old: Product?, read: LabelDraft, existing: List<Product>, onSave: (Product) -> Unit, onCancel: () -> Unit) {
    fun start(v: Double?) = v?.let(::trim).orEmpty()
    var name by remember(old, read) { mutableStateOf(old?.name ?: read.name) }
    var kcal by remember(old, read) { mutableStateOf(start(old?.per100?.kcal ?: read.kcal)) }
    var protein by remember(old, read) { mutableStateOf(start(old?.per100?.protein ?: read.protein)) }
    var carbs by remember(old, read) { mutableStateOf(start(old?.per100?.carbs ?: read.carbs)) }
    var fat by remember(old, read) { mutableStateOf(start(old?.per100?.fat ?: read.fat)) }
    var unit by remember(old, read) { mutableStateOf(start(old?.unitGrams ?: read.unitGrams)) }
    var cooked by remember(old, read) { mutableStateOf(start(old?.cookedPer100 ?: read.cookedPer100)) }

    Body(if (read.kcal != null) "זה מה שקראתי. כדאי להשוות לתווית לפני ששומרים. הערכים ל-100 גרם:" else "הערכים מהתווית, ל-100 גרם:")
    OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("שם המוצר") }, singleLine = true)
    NumberField("קלוריות", kcal) { kcal = it }
    NumberField("חלבון", protein) { protein = it }
    NumberField("פחמימות", carbs) { carbs = it }
    NumberField("שומן", fat) { fat = it }
    Body("לא חובה:")
    NumberField("משקל יחידה אחת בגרם, למשל פרוסה", unit) { unit = it }
    NumberField("כמה גרם יוצאים אחרי בישול מ-100 גרם", cooked) { cooked = it }
    Body("את השדה האחרון ממלאים באורז, פסטה וכדומה, כשהתווית היא למוצר לפני בישול. הכי מדויק לשקול פעם אחת לפני ואחרי.")

    // The ratio stays an estimate until the user changes the number.
    val ratio = cooked.toDoubleOrNull()
    val ratioEstimated = ratio != null && if (old != null) old.cookedEstimated && ratio == old.cookedPer100 else ratio == read.cookedPer100
    if (ratioEstimated) Body("היחס בבישול הוא ערך מקובל, לא שקילה שלך.")

    // A filled field that is not a number must block saving, not be dropped silently.
    val fields = listOf(kcal, protein, carbs, fat, unit, cooked)
    val product = if (fields.any { it.isNotBlank() && it.toDoubleOrNull() == null }) null else runCatching {
        Product(
            old?.id ?: 0, name.trim(),
            Nutrients(kcal.toDouble(), protein.toDoubleOrNull(), carbs.toDoubleOrNull(), fat.toDoubleOrNull()),
            unit.toDoubleOrNull(), ratio, ratioEstimated,
        )
    }.getOrNull()
    val taken = existing.any { it.id != old?.id && it.name == name.trim() }
    if (taken) Body("כבר יש מוצר בשם הזה.")
    if (product == null && name.isNotBlank() && kcal.isNotBlank()) Body("משהו לא מסתדר במספרים. כדאי לבדוק מול התווית.")
    if (product?.looksWrong == true) Body("הקלוריות לא מתאימות לחלבון, לפחמימות ולשומן. כדאי לבדוק שוב, ואם זה מה שכתוב בתווית, אפשר לשמור.")
    Button(enabled = product != null && !taken, onClick = { product?.let(onSave) }) { Text("שמירת המוצר") }
    TextButton(onClick = onCancel) { Text("ביטול") }
}

private fun trim(v: Double) = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
