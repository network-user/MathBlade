package com.mathblade.core

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MathReasoningTest {

    private val problems: List<MathProblem> =
        Operation.entries.flatMap { operation ->
            Difficulty.entries.flatMap { difficulty ->
                List(40) { i ->
                    ProblemGenerator.generate(
                        difficulty,
                        operation,
                        Random(1000L * (difficulty.ordinal + 1) + 77L * operation.ordinal + i)
                    )
                }
            }
        }

    @Test
    fun `all nine operations produce non-empty steps ending in FINAL`() {
        for (operation in Operation.entries) {
            val samples = problems.filter { it.operation == operation }
            assertTrue("no samples for $operation", samples.isNotEmpty())
            for (problem in samples) {
                val trace = traceFor(problem)
                assertTrue(trace.steps.isNotEmpty())
                assertEquals(ReasoningStepKind.FINAL, trace.steps.last().kind)
                assertEquals("reason_final", trace.steps.last().labelId)
            }
        }
        assertEquals(Operation.entries.size, problems.map { it.operation }.toSet().size)
    }

    @Test
    fun `expressions contain only allowed symbols, never Cyrillic`() {
        val allowed = Regex("[0-9 +x/=()%^-]*")
        for (problem in problems) {
            for (step in traceFor(problem).steps) {
                assertTrue(
                    "illegal expression: ${step.expression}",
                    allowed.matches(step.expression)
                )
                assertTrue(
                    "no Cyrillic expected: ${step.expression}",
                    step.expression.none { it.code in 0x0400..0x04FF }
                )
            }
        }
    }

    @Test
    fun `visual totals and parts are non-negative and clamped`() {
        for (problem in problems) {
            val visual = traceFor(problem).visual
            assertTrue(visual.total in 0..10000)
            assertTrue(visual.groups >= 0)
            assertTrue(visual.perGroup >= 0)
            assertTrue(visual.parts.isNotEmpty())
            assertTrue(visual.parts.all { it >= 0 })
            assertEquals(visual.total, visual.parts.sum())
            assertTrue(visual.accentIndex in visual.parts.indices)
        }
    }

    @Test
    fun `remainder final step contains quotient and remainder`() {
        val samples = problems.filter { it.operation == Operation.REMAINDER }
        assertTrue(samples.isNotEmpty())
        for (problem in samples) {
            val final = traceFor(problem).steps.last().expression
            assertTrue(final.contains("= ${problem.answer}"))
            assertTrue(final.contains("${problem.remainder}"))
            assertEquals(VisualKind.REMAINDER_SPLIT, traceFor(problem).visual.kind)
        }
    }

    @Test
    fun `describeVisual has no letters`() {
        for (problem in problems) {
            val description = describeVisual(traceFor(problem).visual)
            assertTrue(description.isNotBlank())
            assertTrue(
                "description must be symbolic: $description",
                description.all { it.isDigit() || it in " +x/=()%^-" }
            )
        }
    }

    @Test
    fun `same problem gives same trace`() {
        for (problem in problems) {
            assertEquals(traceFor(problem), traceFor(problem))
        }
    }

    @Test
    fun `mastery bonus matches the school`() {
        val expected = mapOf(
            Operation.ADD to 0.0,
            Operation.SUB to 0.0,
            Operation.MUL to 0.1,
            Operation.DIV to 0.1,
            Operation.REMAINDER to 0.15,
            Operation.PERCENT to 0.15,
            Operation.POWER to 0.2,
            Operation.SQRT to 0.2,
            Operation.COMBO to 0.3
        )
        for (operation in Operation.entries) {
            val problem = problems.first { it.operation == operation }
            val bonus = traceFor(problem).masteryBonus
            assertEquals(expected[operation] ?: 0.0, bonus, 0.00001)
            assertTrue(bonus in 0.0..0.3)
        }
    }

    @Test
    fun `hint ids are language neutral and school specific`() {
        val expected = mapOf(
            Operation.ADD to "hint_add_breaking",
            Operation.SUB to "hint_sub_counting",
            Operation.MUL to "hint_mul_place",
            Operation.DIV to "hint_div_sharing",
            Operation.REMAINDER to "hint_remainder_left",
            Operation.POWER to "hint_power_growth",
            Operation.SQRT to "hint_sqrt_nearest",
            Operation.PERCENT to "hint_percent_ten",
            Operation.COMBO to "hint_combo_steps"
        )
        for (operation in Operation.entries) {
            val problem = problems.first { it.operation == operation }
            assertEquals(expected[operation], traceFor(problem).hintId)
        }
    }
}
