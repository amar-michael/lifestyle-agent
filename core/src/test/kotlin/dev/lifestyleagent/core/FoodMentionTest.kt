package dev.lifestyleagent.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class FoodMentionTest {
    private val rice = Product(1, "אורז", Nutrients(350.0, 7.0, 78.0, 1.0), cookedPer100 = 280.0)
    private val bread = Product(2, "לחם", Nutrients(250.0), unitGrams = 30.0)
    private val saved = listOf(rice, bread)
    private fun mention(id: Long?, amount: Double?, unit: AmountUnit? = AmountUnit.GRAM, cooked: Boolean? = null, estimate: Nutrients? = null, typical: Double? = null) =
        FoodMention(id, "מאכל", amount, unit, cooked, typical, estimate, null)

    @Test fun `saved product uses its label, not the model's numbers`() {
        val r = Mentions.resolve(mention(1, 200.0, cooked = true, estimate = Nutrients(899.0)), saved)
        assertEquals(250.0, assertIs<Resolved.Ready>(r).portion.nutrients.kcal, 1e-9)
    }

    @Test fun `unclear cooking state is asked, and keeps the amount`() {
        val r = assertIs<Resolved.Ask>(Mentions.resolve(mention(1, 200.0), saved))
        assertEquals(200.0, r.grams)
    }

    @Test fun `units use the saved weight`() =
        assertEquals(60.0, assertIs<Resolved.Ready>(Mentions.resolve(mention(2, 2.0, AmountUnit.UNIT), saved)).portion.grams)

    @Test fun `two units of unknown weight are not read as two grams`() {
        val r = Mentions.resolve(mention(1, 2.0, AmountUnit.UNIT, cooked = true, typical = 150.0), saved)
        assertEquals(150.0, assertIs<Resolved.Ask>(r).grams)
    }

    @Test fun `missing amount is asked with a typical serving`() =
        assertEquals(150.0, assertIs<Resolved.Ask>(Mentions.resolve(mention(2, null, typical = 150.0), saved)).grams)

    @Test fun `unsaved food is an estimate and says so in the meal`() {
        val r = assertIs<Resolved.Ready>(Mentions.resolve(mention(null, 150.0, estimate = Nutrients(160.0)), saved))
        assertEquals(Source.MODEL, r.portion.product.source)
        assertTrue("הערכה" in Meals.of(listOf(r.portion)).name)
    }

    @Test fun `unsaved food that changes in cooking is asked about too`() {
        val chicken = mention(null, 150.0, estimate = Nutrients(110.0, 23.0)).copy(name = "חזה עוף", cookedPer100 = 70.0)
        val ask = assertIs<Resolved.Ask>(Mentions.resolve(chicken, saved))
        assertEquals(150.0, ask.grams)
        assertEquals(null, ask.cooked)
        val cooked = assertIs<Resolved.Ready>(Mentions.resolve(chicken.copy(cooked = true), saved)).portion
        assertEquals(235.7, cooked.nutrients.kcal, 0.1)
        assertEquals("חזה עוף 150 גרם אחרי בישול (הערכה)", cooked.text)
    }

    @Test fun `known cooking ratios give known cooked calories`() {
        fun cooked(raw: Double, kind: String) = raw * 100 / Cooking.of(kind)!!.cookedPer100
        assertEquals(130.0, cooked(365.0, "rice"), 10.0)
        assertEquals(158.0, cooked(371.0, "pasta"), 10.0)
        assertEquals(165.0, cooked(115.0, "poultry"), 10.0)
        assertEquals(null, Cooking.of("cake"))
        assertEquals(null, Cooking.of(null))
    }

    @Test fun `values are right whichever state the model gave`() {
        fun eaten(c: Cooking, kcal: Double, statedCooked: Boolean, grams: Double) =
            Portion(Product(0, "x", c.uncooked(Nutrients(kcal), statedCooked), cookedPer100 = c.cookedPer100), grams, cooked = true).nutrients.kcal
        for (stated in listOf(true, false)) { // for dry foods a wrong statement changes nothing
            assertEquals(260.0, eaten(Cooking.RICE, 130.0, stated, 200.0), 1.0)
            assertEquals(260.0, eaten(Cooking.RICE, 365.0, stated, 200.0), 1.0)
        }
        assertEquals(247.5, eaten(Cooking.POULTRY, 165.0, true, 150.0), 0.1)
        assertEquals(235.7, eaten(Cooking.POULTRY, 110.0, false, 150.0), 0.1)
    }

    @Test fun `suggested serving is a cooked one`() {
        val r = assertIs<Resolved.Ask>(Mentions.resolve(mention(1, null, typical = 180.0), saved))
        assertEquals(true, r.cooked)
    }

    @Test fun `a suggested serving of food that is not cooked can be added as is`() {
        for (said in listOf(null, true)) {
            val r = assertIs<Resolved.Ask>(Mentions.resolve(mention(2, null, cooked = said, typical = 100.0), saved))
            assertEquals(null, r.cooked)
            Portion(r.product, r.grams!!, r.cooked == true) // must not throw
        }
    }

    @Test fun `invented id or impossible values are not used`() {
        assertIs<Resolved.Unknown>(Mentions.resolve(mention(99, 100.0), saved))
        assertIs<Resolved.Unknown>(Mentions.resolve(mention(null, 100.0, estimate = Nutrients(5000.0)), saved))
        assertIs<Resolved.Ask>(Mentions.resolve(mention(2, -5.0), saved))
    }
}
