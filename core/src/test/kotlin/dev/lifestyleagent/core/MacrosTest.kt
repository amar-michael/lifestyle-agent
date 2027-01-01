package dev.lifestyleagent.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MacrosTest {
    private val p = Profile(Sex.MALE, 40, 180.0, 80.0)

    @Test fun `targets add up to the calories`() {
        val t = Macros.targets(p, 2000.0, 300)
        assertEquals(144, t.protein)
        assertEquals(67, t.fat)
        assertTrue(abs(t.protein * 4 + t.carbs * 4 + t.fat * 9 - 2000) <= 10)
    }

    @Test fun `less protein is needed without a deficit`() = assertEquals(128, Macros.targets(p, 2000.0, 0).protein)

    @Test fun `extra body weight does not raise protein`() =
        assertEquals(Macros.targets(p.copy(weightKg = 81.0), 2000.0, 300).protein, Macros.targets(p.copy(weightKg = 130.0), 2000.0, 300).protein)

    @Test fun `carbs never go below zero`() = assertEquals(0, Macros.targets(Profile(Sex.MALE, 40, 230.0, 200.0), 1200.0, 300).carbs)

    @Test fun `chosen grams are kept and the rest fills the calories`() {
        val t = Macros.targets(p, 2000.0, 300, MacroGoals(protein = 160, fat = 50))
        assertEquals(160 to 50, t.protein to t.fat)
        assertTrue(abs(t.kcal - 2000) <= 10)
        val byCarbs = Macros.targets(p, 2000.0, 300, MacroGoals(carbs = 150))
        assertEquals(150, byCarbs.carbs)
        assertTrue(abs(byCarbs.kcal - 2000) <= 10)
    }

    @Test fun `fat never falls too low to make room`() =
        assertEquals(48, Macros.targets(p, 1500.0, 300, MacroGoals(protein = 200, carbs = 300)).fat)

    @Test fun `unreasonable grams are refused`() {
        assertTrue(runCatching { MacroGoals(protein = 900) }.isFailure)
        assertTrue(runCatching { MacroGoals(fat = 0) }.isFailure)
    }

    @Test fun `a meal without values is reported`() {
        val meals = listOf(Meal(1, "a", 200, protein = 20), Meal(2, "b", 100))
        assertEquals(MacroEaten(20, false), MacroEaten.of(meals) { it.protein })
        assertEquals(MacroEaten(0, true), MacroEaten.of(emptyList()) { it.protein })
    }
}
