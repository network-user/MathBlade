package com.mathblade.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** Streak bonus curve and config-driven training thresholds. */
class CoreStreakBalanceTest {

    @Test
    fun `streak bonus stays neutral below the gate`() {
        assertEquals(1.0, StreakBonus.bonus(0), 1e-9)
        assertEquals(1.0, StreakBonus.bonus(1), 1e-9)
        assertEquals(1.0, StreakBonus.bonus(-3), 1e-9)
    }

    @Test
    fun `streak bonus grows by five percent and caps at ten`() {
        assertEquals(1.10, StreakBonus.bonus(2), 1e-9)
        assertEquals(1.25, StreakBonus.bonus(5), 1e-9)
        assertEquals(1.50, StreakBonus.bonus(10), 1e-9)
        // Beyond the cap: no further growth.
        assertEquals(1.50, StreakBonus.bonus(25), 1e-9)
    }

    @Test
    fun `training honors config thresholds`() {
        val balance = GameConfig.parseBalance(GameConfig.defaultBalanceConfigJson())!!
        assertEquals(Difficulty.EASY, TrainingFromConfig.difficulty(balance, 499))
        assertEquals(Difficulty.MEDIUM, TrainingFromConfig.difficulty(balance, 500))
        assertEquals(Difficulty.HARD, TrainingFromConfig.difficulty(balance, 1500))
        // Null config falls back to the hard-coded table (same numbers).
        assertEquals(Training.unlockedDifficulty(600), TrainingFromConfig.difficulty(null, 600))
    }

    @Test
    fun `config-driven training differs from code when config is edited`() {
        // A modded balance (medium at 100) actually changes the unlock.
        assertEquals(Difficulty.MEDIUM, TrainingFromConfig.difficulty(100, 200, 150))
        assertEquals(Difficulty.HARD, TrainingFromConfig.difficulty(100, 200, 200))
    }
}
