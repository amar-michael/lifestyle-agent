package dev.lifestyleagent.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Round example values, not a real label. */
class ProductTest {
    private val rice = Product(1, "אורז", Nutrients(350.0, 7.0, 78.0, 1.0), cookedPer100 = 280.0)
    private val chicken = Product(2, "עוף", Nutrients(160.0, 30.0, 0.0, 4.0))

    @Test fun `meal adds its products`() {
        val m = Meals.of(listOf(Portion(rice, 100.0), Portion(chicken, 150.0)))
        assertEquals(Meal(0, "אורז 100 גרם לפני בישול, עוף 150 גרם", 590, 52, 78, 7), m)
    }

    @Test fun `cooked weight is converted to the dry label`() {
        assertEquals(350.0, Portion(rice, 280.0, cooked = true).nutrients.kcal, 1e-9)
        assertEquals(700.0, Portion(rice, 200.0).nutrients.kcal, 1e-9)
        assertEquals(250.0, Portion(rice, 200.0, cooked = true).nutrients.kcal, 1e-9)
    }

    @Test fun `cooked weight needs a ratio`() { assertFailsWith<IllegalArgumentException> { Portion(chicken, 100.0, cooked = true) } }

    @Test fun `unknown macro makes only that total unknown`() {
        val sauce = Product(3, "רוטב", Nutrients(100.0, protein = 1.0))
        val m = Meals.of(listOf(Portion(chicken, 100.0), Portion(sauce, 100.0)))
        assertEquals(260, m.kcal)
        assertEquals(31, m.protein)
        assertNull(m.fat)
    }

    @Test fun `impossible labels are refused`() {
        assertFailsWith<IllegalArgumentException> { Product(0, "x", Nutrients(1500.0)) }
        assertFailsWith<IllegalArgumentException> { Product(0, "x", Nutrients(400.0, 60.0, 60.0, 0.0)) }
        assertFailsWith<IllegalArgumentException> { Product(0, " ", Nutrients(100.0)) }
        assertFailsWith<IllegalArgumentException> { Portion(chicken, 0.0) }
    }

    @Test fun `typing mistake is flagged, normal and partial labels are not`() {
        assertTrue(Product(0, "x", Nutrients(35.0, 7.0, 78.0, 1.0)).looksWrong)
        assertFalse(rice.looksWrong)
        assertFalse(Product(0, "x", Nutrients(35.0, protein = 7.0)).looksWrong)
    }
}
