package com.mathblade.core

/**
 * PvE streak bonus: a run of consecutive correct answers heats the hero
 * up. From streak 2 every consecutive correct answer adds +5% to the
 * next strike's damage multiplier, capped at streak 10 (+50%). A wrong
 * answer resets the streak in the save, so the bonus collapses back to
 * 1.0. Pure function, unit-tested; the daily challenge stays neutral by
 * spec and never applies it.
 */
object StreakBonus {
    /** +5% damage per consecutive correct answer past the gate. */
    const val STEP: Double = 0.05
    /** Streak at which the bonus stops growing. */
    const val CAP_STREAK: Int = 10
    /** Streak required before any bonus applies. */
    const val MIN_STREAK: Int = 2

    fun bonus(streak: Int): Double {
        if (streak < MIN_STREAK) return 1.0
        return 1.0 + STEP * minOf(streak, CAP_STREAK)
    }
}

/**
 * Training difficulty from the balance config; the hard-coded Training
 * thresholds remain the fallback when no config loaded.
 */
object TrainingFromConfig {
    fun difficulty(mediumXp: Int, hardXp: Int, xp: Int): Difficulty = when {
        xp >= hardXp -> Difficulty.HARD
        xp >= mediumXp -> Difficulty.MEDIUM
        else -> Difficulty.EASY
    }

    fun difficulty(balance: BalanceConfig?, xp: Int): Difficulty =
        if (balance == null) {
            Training.unlockedDifficulty(xp)
        } else {
            difficulty(balance.trainingMediumXp, balance.trainingHardXp, xp)
        }
}
