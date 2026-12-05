package com.mathblade.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChallengeGenTest {

    private val allOperations = Operation.entries

    @Test
    fun `challenge rng first outputs are pinned`() {
        // SplitMix64: golden gamma + two avalanche stages. Pinning these
        // values keeps future refactors from silently changing every seed.
        val rng = ChallengeRng(0L)
        assertEquals(-2152535657050944081L, rng.nextLong())
        assertEquals(7960286522194355700L, rng.nextLong())
        assertEquals(487617019471545679L, rng.nextLong())
        assertEquals(-537132696929009172L, rng.nextLong())
        assertEquals(1961750202426094747L, rng.nextLong())

        val seeded = ChallengeRng(42L)
        assertEquals(-4767286540954276203L, seeded.nextLong())
        assertEquals(2949826092126892291L, seeded.nextLong())
        assertEquals(5139283748462763858L, seeded.nextLong())
    }

    @Test
    fun `derive is reproducible and independent of the parent stream`() {
        val parent = ChallengeRng(42L)
        val derived = parent.derive(7L)
        assertEquals(-582666427928917290L, derived.nextLong())
        assertEquals(-4767286540954276203L, ChallengeRng(42L).nextLong())

        val a = ChallengeRng(99L).derive(3L)
        val b = ChallengeRng(99L).derive(3L)
        repeat(8) { assertEquals(a.nextLong(), b.nextLong()) }

        // Derivation uses the current state, so it is tied to the point in
        // the stream where it happens, but remains reproducible.
        val consumed = ChallengeRng(99L).apply { repeat(5) { nextLong() } }
        val derivedAfter = consumed.derive(3L)
        val reference = ChallengeRng(99L).apply { repeat(5) { nextLong() } }
        val expected = reference.derive(3L)
        repeat(4) { assertEquals(expected.nextLong(), derivedAfter.nextLong()) }
    }

    @Test
    fun `generated challenges are deterministic for the same seed`() {
        fun sample() = generateChallenge(Difficulty.MEDIUM, allOperations, ChallengeRng(2024L))
        val first = sample()
        val second = sample()
        assertEquals(first, second)
        assertTrue(validateChallenge(first))
    }

    @Test
    fun `all generated challenges validate across difficulties and operations`() {
        var generated = 0
        for (difficulty in Difficulty.entries) {
            for (seed in 1L..200L) {
                val challenge = generateValidatedChallenge(
                    difficulty,
                    allOperations,
                    ChallengeRng(seed * 31 + difficulty.ordinal)
                )
                assertTrue(
                    "invalid $difficulty seed=$seed: $challenge",
                    validateChallenge(challenge)
                )
                generated++
            }
        }
        assertEquals(600, generated)
    }

    @Test
    fun `choice challenges have exactly one correct option across 200 seeds`() {
        var checked = 0
        for (difficulty in Difficulty.entries) {
            for (seed in 1L..200L) {
                val challenge = generateValidatedChallenge(
                    difficulty, allOperations, ChallengeRng(seed + difficulty.ordinal * 1000L)
                )
                if (challenge.answerMode == AnswerMode.CHOICE) {
                    assertEquals(
                        1,
                        challenge.options.count { it.isCorrect }
                    )
                    checked++
                }
            }
        }
        assertTrue("no CHOICE challenges produced", checked > 0)
    }

    @Test
    fun `step target index always points to a valid non-final step`() {
        var checked = 0
        for (difficulty in Difficulty.entries) {
            for (seed in 1L..200L) {
                val challenge = generateValidatedChallenge(
                    difficulty, allOperations, ChallengeRng(seed * 7 + difficulty.ordinal)
                )
                if (challenge.answerMode == AnswerMode.STEP) {
                    val index = challenge.targetStepIndex
                    assertTrue("index out of range: $index", index in challenge.steps.indices)
                    val step = challenge.steps[index]
                    assertTrue("empty expression", step.expression.isNotEmpty())
                    assertTrue("target is final", step.kind != ReasoningStepKind.FINAL)
                    assertEquals(1, challenge.options.count { it.isCorrect })
                    checked++
                }
            }
        }
        assertTrue("no STEP challenges produced", checked > 0)
    }

    @Test
    fun `validation rejects broken choices, bad step targets and extreme values`() {
        val base = generateValidatedChallenge(Difficulty.EASY, allOperations, ChallengeRng(5L))
            .copy(answerMode = AnswerMode.CHOICE)
        val noCorrect = base.copy(
            options = base.options.map { it.copy(isCorrect = false) }
        )
        assertTrue(!validateChallenge(noCorrect))

        val twoCorrect = base.copy(
            options = listOf(
                ChoiceOption(1, true),
                ChoiceOption(2, true),
                ChoiceOption(3, false)
            )
        )
        assertTrue(!validateChallenge(twoCorrect))

        val badTarget = base.copy(answerMode = AnswerMode.STEP, targetStepIndex = 999)
        assertTrue(!validateChallenge(badTarget))

        val extreme = base.copy(
            options = listOf(
                ChoiceOption(-2_000_000, true),
                ChoiceOption(2, false)
            )
        )
        assertTrue(!validateChallenge(extreme))

        val tooFewOptions = base.copy(options = listOf(ChoiceOption(1, true)))
        assertTrue(!validateChallenge(tooFewOptions))
    }

    @Test
    fun `seed sweep of 200 reports all valid challenges`() {
        val report = sweepSeeds(200, Difficulty.MEDIUM)
        assertEquals(200, report.generated)
        assertEquals(200, report.valid)
        assertEquals(report.generated, report.modeCounts.values.sum())
        assertEquals(report.generated, report.operationCounts.values.sum())
        assertTrue(report.modeCounts.keys.containsAll(AnswerMode.entries))
    }

    @Test
    fun `feedback tiers match damage thresholds`() {
        assertEquals(FeedbackTier.SMALL, feedbackTier(0, false))
        assertEquals(FeedbackTier.SMALL, feedbackTier(24, false))
        assertEquals(FeedbackTier.MEDIUM, feedbackTier(25, false))
        assertEquals(FeedbackTier.MEDIUM, feedbackTier(59, false))
        assertEquals(FeedbackTier.LARGE, feedbackTier(60, false))
        assertEquals(FeedbackTier.LARGE, feedbackTier(120, false))
        assertEquals(FeedbackTier.LARGE, feedbackTier(1, true))
    }

    @Test
    fun `feedback bundles are monotonic and finite`() {
        val tiers = FeedbackTier.entries
        val stops = tiers.map(::hitStopMs)
        val traumas = tiers.map(::trauma)
        val particles = tiers.map(::particleCount)
        assertEquals(listOf(0L, 50L, 120L), stops)
        assertEquals(listOf(0.15f, 0.45f, 0.9f), traumas)
        assertEquals(listOf(4, 12, 28), particles)
        for (i in 1 until tiers.size) {
            assertTrue(stops[i] > stops[i - 1])
            assertTrue(traumas[i] > traumas[i - 1])
            assertTrue(particles[i] > particles[i - 1])
        }
        assertTrue(traumas.all { it.isFinite() && it in 0f..1f })
    }
}
