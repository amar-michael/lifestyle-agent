package dev.lifestyleagent.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Synthetic people only. */
class BalanceTest {
    private val man = Profile(Sex.MALE, 40, 180.0, 80.0) // rests at 1730 a day
    private val noon = Burn(resting = 865.0, walking = 200.0, workouts = 300.0)
    private fun meal(kcal: Int) = Meal(0, "test", kcal)

    @Test fun `noon with a 300 deficit`() {
        val b = Budget.balance(man, noon, 0.5, listOf(meal(500), meal(400)), 300)
        assertEquals(900, b.eaten)
        assertEquals(-465.0, b.now, 0.01)
        assertEquals(2230.0, b.expectedBurn, 0.01)
        assertEquals(1030.0, b.remaining, 0.01)
        assertFalse(b.raisedToMinimum)
    }

    @Test fun `eating exactly the target ends the day at the wanted deficit`() {
        val end = Burn(1730.0, 300.0, 300.0)
        val b = Budget.balance(man, end, 0.0, listOf(meal(2030)), 300)
        assertEquals(-300.0, b.now, 0.01)
        assertEquals(0.0, b.remaining, 0.01)
    }

    @Test fun `overeating gives a negative remainder`() {
        assertEquals(-770.0, Budget.balance(man, noon, 0.5, listOf(meal(2700)), 300).remaining, 0.01)
    }

    @Test fun `target never drops below the safe minimum`() {
        val b = Budget.balance(man, Burn(865.0, 0.0, 0.0), 0.5, emptyList(), 750)
        assertEquals(1500.0, b.target, 0.01)
        assertTrue(b.raisedToMinimum)
    }

    @Test fun `surplus goal raises the target`() {
        assertEquals(2530.0, Budget.balance(man, noon, 0.5, emptyList(), -300).target, 0.01)
    }

    @Test fun `extreme deficit is rejected`() {
        assertFailsWith<IllegalArgumentException> { Budget.balance(man, noon, 0.5, emptyList(), 1500) }
    }
}
