package dev.lifestyleagent.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Runs on the real table that ships with the app, so a bad rebuild of it fails here. */
class FoodTableTest {
    private val table = File("../app/src/main/assets/foods.tsv").useLines { FoodTable.parse(it) }
    private fun find(name: String) = table.foods.first { it.name == name }
    private val dryRice = find("אורז, לבן, לא מבושל")
    private val cookedRice = find("אורז לבן, מבושל, ללא תוספת שומן בבישול")

    @Test fun `table is complete`() = assertTrue(table.foods.size > 4500)

    @Test fun `common foods are among the suggestions`() {
        val wanted = mapOf(
            "חזה עוף צלוי" to "חזה, ללא עצם, צלוי", "בננה" to "בננה, טריה", "ביצה קשה" to "ביצה קשה",
            "טחינה גולמית" to "טחינה גולמית", "פסטרמה הודו" to "פסטרמה הודו", "לחם לבן" to "לחם לבן",
            "קוטג'" to "גבינת קוטג' 5%", "קולה זירו" to "קולה",
        )
        for ((query, part) in wanted) assertTrue(table.search(listOf(query), 15).any { part in it.name }, query)
        assertTrue(cookedRice in table.search(listOf("אורז לבן מבושל"), 10) { !it.uncooked })
        assertTrue(dryRice in table.search(listOf("אורז לבן"), 10) { it.uncooked })
    }

    @Test fun `cooking state is read from whole words`() {
        assertTrue(dryRice.uncooked)
        assertTrue(!cookedRice.uncooked)
        assertTrue(!find("בשר עוף, חזה, ללא עצם, צלוי, נאכל ללא עור").uncooked)
    }

    @Test fun `toasted or fried is offered only when said`() {
        val bread = table.search(listOf("לחם", "לחם לבן"), 14)
        assertTrue(bread.isNotEmpty() && bread.none { "קלוי" in it.name || "מטוגן" in it.name })
        assertTrue(bread.take(5).any { it.name.startsWith("לחם לבן, ברמן") }, bread.joinToString { it.name })
        assertTrue(table.search(listOf("לחם לבן קלוי"), 14).any { "קלוי" in it.name })
        assertTrue(table.search(listOf("ביצה מטוגנת"), 14).any { "מטוגנת" in it.name })
    }

    @Test fun `unrelated words find nothing`() = assertEquals(emptyList(), table.search(listOf("qqqq", ""), 5))

    @Test fun `both states give exact values for both weights`() {
        val p = assertNotNull(TableProducts.of("אורז", TableMatch(uncooked = dryRice, cooked = cookedRice), Cooking.RICE, null))
        assertEquals(260.0, Portion(p, 200.0, cooked = true).nutrients.kcal, 0.5)
        assertEquals(365.0, Portion(p, 100.0).nutrients.kcal, 0.5)
    }

    @Test fun `one state is enough`() {
        val fromCooked = assertNotNull(TableProducts.of("אורז", TableMatch(cooked = cookedRice), Cooking.RICE, null))
        assertEquals(260.0, Portion(fromCooked, 200.0, cooked = true).nutrients.kcal, 0.5)
        val fromDry = assertNotNull(TableProducts.of("אורז", TableMatch(uncooked = dryRice), Cooking.RICE, null))
        assertEquals(260.0, Portion(fromDry, 200.0, cooked = true).nutrients.kcal, 10.0)
    }

    @Test fun `rows of two different foods do not give a wild ratio`() {
        val oil = TableFood(1, "שמן", Nutrients(884.0), emptyMap())
        val p = assertNotNull(TableProducts.of("אורז", TableMatch(uncooked = oil, cooked = cookedRice), Cooking.RICE, null))
        assertEquals(260.0, Portion(p, 200.0, cooked = true).nutrients.kcal, 0.5)
    }

    @Test fun `label, then table, then model`() {
        val m = FoodMention(7, "אורז", 200.0, AmountUnit.GRAM, true, null, Nutrients(899.0), null, cooking = Cooking.RICE, match = TableMatch(cooked = cookedRice))
        fun source(x: FoodMention, saved: List<Product>) = (Mentions.resolve(x, saved) as Resolved.Ready).portion.product.source
        assertEquals(Source.LABEL, source(m, listOf(Product(7, "אורז", Nutrients(350.0), cookedPer100 = 280.0))))
        assertEquals(Source.TABLE, source(m, emptyList()))
        assertEquals(Source.MODEL, source(m.copy(match = null), emptyList()))
    }

    @Test fun `unit weights and broken lines`() {
        val t = FoodTable.parse(sequenceOf("1\tלחם\t250\t8\t50\t\tפרוסה בינונית:30;כף:x", "bad", "2\tx\t\t\t\t\t"))
        val bread = t.foods.single()
        assertEquals(30.0, bread.unitGrams("פרוסה"))
        assertNull(bread.unitGrams("כוס"))
        assertNull(bread.per100.fat)
    }
}
