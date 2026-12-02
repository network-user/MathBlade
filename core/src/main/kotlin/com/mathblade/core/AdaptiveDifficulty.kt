package com.mathblade.core

import kotlin.random.Random

/**
 * Adaptive difficulty from per-operation answer stats (attemptsByOp /
 * correctByOp in the save). Rules:
 * - accuracy < 50% school weighs 3, < 75% weighs 2, else 1: struggling
 *   schools appear more often in mixed problem streams (more practice);
 * - effective difficulty steps down exactly one tier when recent total
 *   accuracy is < 40% (only with enough data); never below EASY;
 * - stats are read-only facts: the game code still owns real thresholds,
 *   so a save can always be played straight.
 */
object AdaptiveDifficulty {

    /** Accuracy in whole percents; 100 when there are no attempts yet. */
    fun accuracyPercent(attempts: Int, correct: Int): Int =
        if (attempts <= 0) 100 else ((correct * 100) / attempts).coerceIn(0, 100)

    /** Minimum total attempts before a difficulty step-down applies. */
    const val MIN_ATTEMPTS_FOR_STEP: Int = 8

    /**
     * Effective difficulty for a problem stream: one tier down when
     * overall accuracy is very low and the data is sufficient.
     */
    fun effectiveDifficulty(base: Difficulty, totalAttempts: Int, totalCorrect: Int): Difficulty {
        if (totalAttempts < MIN_ATTEMPTS_FOR_STEP) return base
        val acc = accuracyPercent(totalAttempts, totalCorrect)
        if (acc >= 40) return base
        return when (base) {
            Difficulty.HARD -> Difficulty.MEDIUM
            Difficulty.MEDIUM -> Difficulty.EASY
            Difficulty.EASY -> Difficulty.EASY
        }
    }

    /** Sampling weight for one operation; >= MIN per-op attempts required. */
    const val MIN_OP_ATTEMPTS: Int = 5

    fun weight(
        operationId: String,
        attemptsByOp: Map<String, Int>,
        correctByOp: Map<String, Int>
    ): Int {
        val attempts = attemptsByOp[operationId] ?: 0
        val correct = correctByOp[operationId] ?: 0
        if (attempts < MIN_OP_ATTEMPTS) return 1
        val acc = accuracyPercent(attempts, correct)
        return when {
            acc < 50 -> 3
            acc < 75 -> 2
            else -> 1
        }
    }
}

/**
 * Mixed problem list driven by per-operation weights: struggling schools
 * appear more often. Deterministic for a given seed + stats pair.
 */
fun generateAdaptiveList(
    difficulty: Difficulty,
    operations: List<Operation>,
    count: Int,
    rng: Random,
    attemptsByOp: Map<String, Int> = emptyMap(),
    correctByOp: Map<String, Int> = emptyMap()
): List<MathProblem> {
    require(operations.isNotEmpty()) { "operations must not be empty" }
    require(count >= 0) { "count must be >= 0" }
    val weighted = mutableListOf<Operation>()
    for (op in operations) {
        val w = AdaptiveDifficulty.weight(op.id, attemptsByOp, correctByOp)
        repeat(w) { weighted.add(op) }
    }
    return List(count) {
        val op = weighted[rng.nextInt(weighted.size)]
        ProblemGenerator.generate(difficulty, op, rng)
    }
}
