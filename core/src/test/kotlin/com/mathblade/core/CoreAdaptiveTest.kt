package com.mathblade.core

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Adaptive difficulty: accuracy, weights, step-down, adaptive lists. */
class CoreAdaptiveTest {

    @Test
    fun `accuracy percent handles zero and boundary cases`() {
        assertEquals(100, AdaptiveDifficulty.accuracyPercent(0, 0))
        assertEquals(100, AdaptiveDifficulty.accuracyPercent(5, 5))
        assertEquals(50, AdaptiveDifficulty.accuracyPercent(10, 5))
        assertEquals(0, AdaptiveDifficulty.accuracyPercent(7, 0))
        // Never above 100 even with inconsistent input.
        assertEquals(100, AdaptiveDifficulty.accuracyPercent(4, 9))
    }

    @Test
    fun `low accuracy steps base difficulty down exactly once`() {
        assertEquals(Difficulty.MEDIUM, AdaptiveDifficulty.effectiveDifficulty(Difficulty.HARD, 10, 3))
        assertEquals(Difficulty.EASY, AdaptiveDifficulty.effectiveDifficulty(Difficulty.MEDIUM, 10, 3))
        // Never below EASY.
        assertEquals(Difficulty.EASY, AdaptiveDifficulty.effectiveDifficulty(Difficulty.EASY, 10, 0))
        // 80% accuracy keeps the tier.
        assertEquals(Difficulty.HARD, AdaptiveDifficulty.effectiveDifficulty(Difficulty.HARD, 10, 8))
        // Exactly 40% keeps the tier.
        assertEquals(Difficulty.HARD, AdaptiveDifficulty.effectiveDifficulty(Difficulty.HARD, 10, 4))
        // Too few attempts: keep the tier.
        assertEquals(Difficulty.HARD, AdaptiveDifficulty.effectiveDifficulty(Difficulty.HARD, 5, 0))
        assertEquals(Difficulty.MEDIUM, AdaptiveDifficulty.effectiveDifficulty(Difficulty.MEDIUM, 8, 8))
    }

    @Test
    fun `struggling schools weigh more`() {
        val attempts = mapOf("add" to 20, "combo" to 20)
        val correct = mapOf("add" to 18, "combo" to 6)
        // 90% -> 1
        assertEquals(1, AdaptiveDifficulty.weight("add", attempts, correct))
        // 30% -> 3
        assertEquals(3, AdaptiveDifficulty.weight("combo", attempts, correct))
        // Unknown op: no data -> weight 1.
        assertEquals(1, AdaptiveDifficulty.weight("mul", attempts, correct))
        // Too few per-op attempts -> weight 1.
        assertEquals(1, AdaptiveDifficulty.weight("sub", mapOf("sub" to 3), emptyMap()))
        // Mid accuracy -> 2.
        assertEquals(2, AdaptiveDifficulty.weight("div", mapOf("div" to 10), mapOf("div" to 6)))
    }

    @Test
    fun `adaptive list is stable for a seed and respects count and ops`() {
        val ops = ALL_OPERATIONS
        val a = generateAdaptiveList(Difficulty.EASY, ops, 10, Random(4242))
        val b = generateAdaptiveList(Difficulty.EASY, ops, 10, Random(4242))
        assertEquals(a, b)
        assertEquals(10, a.size)
        assertTrue(a.all { it.operation in ops })
    }

    @Test
    fun `adaptive list with stats still produces every generated operation`() {
        val ops = listOf(Operation.ADD, Operation.MUL, Operation.COMBO)
        val stats = mapOf("add" to 30, "mul" to 30, "combo" to 30)
        val correct = mapOf("add" to 28, "mul" to 28, "combo" to 5)
        val list = generateAdaptiveList(Difficulty.EASY, ops, 40, Random(99), stats, correct)
        assertEquals(40, list.size)
        assertTrue(list.all { it.operation in ops })
        // Same inputs -> same output (weight ordering does not reshuffle rng).
        assertEquals(
            list,
            generateAdaptiveList(Difficulty.EASY, ops, 40, Random(99), stats, correct)
        )
    }

    @Test
    fun `empty stats equal plain generation`() {
        val ops = ALL_OPERATIONS
        val plain = ProblemGenerator.generateList(Difficulty.MEDIUM, ops, 12, Random(7))
        val adaptive = generateAdaptiveList(Difficulty.MEDIUM, ops, 12, Random(7))
        assertEquals(plain, adaptive)
    }
}
