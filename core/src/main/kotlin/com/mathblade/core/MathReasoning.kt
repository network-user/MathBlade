package com.mathblade.core

/**
 * Pure-JVM explanation layer. It turns a [MathProblem] into a deterministic
 * step-by-step trace plus a compact [VisualSpec] that a renderer can draw.
 *
 * Everything here is language neutral: labels and hints are ids, and every
 * expression is built only from digits, spaces and + - x / = ( ) % ^.
 */

enum class VisualKind {
    GROUPS,
    NUMBER_LINE,
    AREA,
    SHARES,
    REMAINDER_SPLIT,
    POWER_STACK,
    RADICAL_TREE,
    PERCENT_SECTOR,
    EXPRESSION_TREE
}

enum class ReasoningStepKind {
    DECOMPOSE,
    REGROUP,
    REDUCE,
    CHECK,
    FINAL
}

data class ReasoningStep(
    val kind: ReasoningStepKind,
    val labelId: String,
    val expression: String,
    val highlight: List<Int> = emptyList()
)

/**
 * Drawing instructions. [parts] are non-negative segment sizes that always
 * add up to [total]; for stacked and tree visuals the single part is the
 * whole, and [groups] / [perGroup] carry the decomposition.
 */
data class VisualSpec(
    val kind: VisualKind,
    val groups: Int,
    val perGroup: Int,
    val total: Int,
    val parts: List<Int>,
    val accentIndex: Int
)

data class SolutionTrace(
    val problem: MathProblem,
    val steps: List<ReasoningStep>,
    val visual: VisualSpec,
    val hintId: String,
    val masteryBonus: Double
)

private const val MAX_VISUAL_TOTAL = 10000

private fun MathProblem.op(index: Int): Int = operands.getOrElse(index) { 0 }

private fun clampTotal(value: Long): Int =
    value.coerceIn(0L, MAX_VISUAL_TOTAL.toLong()).toInt()

private fun powLong(base: Int, exponent: Int): Long {
    if (exponent <= 0) return 1L
    var result = 1L
    repeat(exponent) { result *= base.toLong() }
    return result
}

/** Builds a grouped visual where groups x perGroup (+ leftover) == total. */
private fun groupedVisual(
    kind: VisualKind,
    total: Int,
    preferredGroups: Int,
    preferredPerGroup: Int,
    accentIndex: Int
): VisualSpec {
    val safeTotal = total.coerceAtLeast(0)
    val perGroup = if (preferredPerGroup > 0) minOf(preferredPerGroup, safeTotal) else 0
    val groups = if (perGroup > 0) safeTotal / perGroup else 0
    val leftover = if (perGroup > 0) safeTotal % perGroup else 0
    val parts = MutableList(groups) { perGroup }
    if (leftover > 0) parts.add(leftover)
    val safeAccent = if (parts.isEmpty()) 0 else accentIndex.coerceIn(0, parts.lastIndex)
    return VisualSpec(kind, groups, perGroup, safeTotal, parts, safeAccent)
}

private fun finalStep(expression: String): ReasoningStep =
    ReasoningStep(ReasoningStepKind.FINAL, "reason_final", expression, listOf(0))

/** Mastery bonus depends only on the school, not on the operands. */
private fun masteryFor(operation: Operation): Double = when (operation) {
    Operation.ADD, Operation.SUB -> 0.0
    Operation.MUL, Operation.DIV -> 0.1
    Operation.REMAINDER, Operation.PERCENT -> 0.15
    Operation.POWER, Operation.SQRT -> 0.2
    Operation.COMBO -> 0.3
}

/**
 * Builds the full reasoning trace for one problem. Deterministic: the same
 * problem always yields the same steps, visual and ids.
 */
fun traceFor(problem: MathProblem): SolutionTrace {
    val a = problem.op(0)
    val b = problem.op(1)
    val answer = problem.answer

    val steps: List<ReasoningStep>
    val visual: VisualSpec
    val hintId: String

    when (problem.operation) {
        Operation.ADD -> {
            val aTens = (a / 10) * 10
            val aOnes = a % 10
            val bTens = (b / 10) * 10
            val bOnes = b % 10
            val tensSum = aTens + bTens
            val onesSum = aOnes + bOnes
            steps = listOf(
                ReasoningStep(
                    ReasoningStepKind.DECOMPOSE,
                    "reason_decompose",
                    "$a + $b = $aTens + $aOnes + $bTens + $bOnes",
                    listOf(0)
                ),
                ReasoningStep(
                    ReasoningStepKind.REGROUP,
                    "reason_regroup",
                    "$aTens + $bTens + $aOnes + $bOnes = $tensSum + $onesSum",
                    listOf(0)
                ),
                ReasoningStep(
                    ReasoningStepKind.CHECK,
                    "reason_check",
                    "$tensSum + $onesSum = $answer",
                    listOf(0)
                ),
                finalStep("$a + $b = $answer")
            )
            val addTotal = clampTotal(answer.toLong())
            visual = VisualSpec(
                VisualKind.NUMBER_LINE,
                1,
                0,
                addTotal,
                listOf(addTotal),
                0
            )
            hintId = "hint_add_breaking"
        }

        Operation.SUB -> {
            val bTens = (b / 10) * 10
            val bOnes = b % 10
            val afterTens = a - bTens
            steps = listOf(
                ReasoningStep(
                    ReasoningStepKind.DECOMPOSE,
                    "reason_decompose",
                    "$a - $b = $a - $bTens - $bOnes",
                    listOf(0)
                ),
                ReasoningStep(
                    ReasoningStepKind.REGROUP,
                    "reason_regroup",
                    "$a - $bTens = $afterTens",
                    listOf(0)
                ),
                ReasoningStep(
                    ReasoningStepKind.CHECK,
                    "reason_check",
                    "$afterTens - $bOnes = $answer",
                    listOf(0)
                ),
                finalStep("$a - $b = $answer")
            )
            val subTotal = clampTotal(a.toLong())
            visual = VisualSpec(
                VisualKind.NUMBER_LINE,
                1,
                0,
                subTotal,
                listOf(subTotal),
                0
            )
            hintId = "hint_sub_counting"
        }

        Operation.MUL -> {
            val first = a / 2
            val second = a - first
            val firstPart = first * b
            val secondPart = second * b
            steps = listOf(
                ReasoningStep(
                    ReasoningStepKind.DECOMPOSE,
                    "reason_decompose",
                    "$a x $b = $first x $b + $second x $b",
                    listOf(0)
                ),
                ReasoningStep(
                    ReasoningStepKind.REGROUP,
                    "reason_regroup",
                    "$first x $b + $second x $b = $firstPart + $secondPart",
                    listOf(0)
                ),
                ReasoningStep(
                    ReasoningStepKind.CHECK,
                    "reason_check",
                    "$firstPart + $secondPart = $answer",
                    listOf(0)
                ),
                finalStep("$a x $b = $answer")
            )
            visual = groupedVisual(
                VisualKind.GROUPS,
                clampTotal(answer.toLong()),
                a,
                b,
                0
            )
            hintId = "hint_mul_place"
        }

        Operation.DIV -> {
            val dividend = a
            val divisor = problem.divisor ?: b
            val quotient = answer
            steps = listOf(
                ReasoningStep(
                    ReasoningStepKind.DECOMPOSE,
                    "reason_decompose",
                    "$dividend = $divisor x $quotient",
                    listOf(0)
                ),
                ReasoningStep(
                    ReasoningStepKind.CHECK,
                    "reason_check",
                    "$quotient x $divisor = $dividend",
                    listOf(0)
                ),
                finalStep("$dividend / $divisor = $quotient")
            )
            visual = groupedVisual(
                VisualKind.GROUPS,
                clampTotal(dividend.toLong()),
                divisor,
                quotient,
                0
            )
            hintId = "hint_div_sharing"
        }

        Operation.REMAINDER -> {
            val dividend = a
            val divisor = problem.divisor ?: b
            val quotient = answer
            val remainder = (problem.remainder ?: 0).coerceAtLeast(0)
            steps = listOf(
                ReasoningStep(
                    ReasoningStepKind.DECOMPOSE,
                    "reason_decompose",
                    "$dividend = $divisor x $quotient + $remainder",
                    listOf(0)
                ),
                ReasoningStep(
                    ReasoningStepKind.REGROUP,
                    "reason_regroup",
                    "$dividend - $remainder = $divisor x $quotient",
                    listOf(0)
                ),
                ReasoningStep(
                    ReasoningStepKind.CHECK,
                    "reason_check",
                    "$quotient x $divisor + $remainder = $dividend",
                    listOf(0)
                ),
                finalStep("($dividend - $remainder) / $divisor = $quotient")
            )
            visual = groupedVisual(
                VisualKind.REMAINDER_SPLIT,
                clampTotal(dividend.toLong()),
                divisor,
                quotient,
                quotient
            )
            hintId = "hint_remainder_left"
        }

        Operation.POWER -> {
            val base = a
            val exponent = (problem.exponent ?: 2).coerceAtLeast(0)
            val expansion = List(exponent) { "$base" }.joinToString(" x ")
            val previous = powLong(base, (exponent - 1).coerceAtLeast(0))
            val total = clampTotal(powLong(base, exponent))
            steps = listOf(
                ReasoningStep(
                    ReasoningStepKind.DECOMPOSE,
                    "reason_decompose",
                    "$base ^ $exponent = $expansion",
                    listOf(0)
                ),
                ReasoningStep(
                    ReasoningStepKind.REGROUP,
                    "reason_regroup",
                    "$previous x $base = $answer",
                    listOf(0)
                ),
                ReasoningStep(
                    ReasoningStepKind.CHECK,
                    "reason_check",
                    "$answer / $base = $previous",
                    listOf(0)
                ),
                finalStep("$base ^ $exponent = $answer")
            )
            visual = VisualSpec(
                VisualKind.POWER_STACK,
                exponent,
                base.coerceAtLeast(0),
                total,
                listOf(total),
                0
            )
            hintId = "hint_power_growth"
        }

        Operation.SQRT -> {
            val radicand = a
            val root = answer
            steps = listOf(
                ReasoningStep(
                    ReasoningStepKind.DECOMPOSE,
                    "reason_decompose",
                    "$radicand = $root x $root",
                    listOf(0)
                ),
                ReasoningStep(
                    ReasoningStepKind.CHECK,
                    "reason_check",
                    "$root ^ 2 = $radicand",
                    listOf(0)
                ),
                finalStep("$radicand / $root = $root")
            )
            val sqrtTotal = clampTotal(radicand.toLong())
            visual = VisualSpec(
                VisualKind.RADICAL_TREE,
                root.coerceAtLeast(0),
                root.coerceAtLeast(0),
                sqrtTotal,
                listOf(sqrtTotal),
                0
            )
            hintId = "hint_sqrt_nearest"
        }

        Operation.PERCENT -> {
            val base = a
            val percent = b
            val scaled = base * percent
            steps = listOf(
                ReasoningStep(
                    ReasoningStepKind.DECOMPOSE,
                    "reason_decompose",
                    "$base x $percent = $scaled",
                    listOf(0)
                ),
                ReasoningStep(
                    ReasoningStepKind.REDUCE,
                    "reason_reduce",
                    "$scaled / 100 = $answer",
                    listOf(0)
                ),
                ReasoningStep(
                    ReasoningStepKind.CHECK,
                    "reason_check",
                    "$answer x 100 = $scaled",
                    listOf(0)
                ),
                finalStep("$base x $percent / 100 = $answer")
            )
            val baseTotal = clampTotal(base.toLong())
            val taken = clampTotal(answer.toLong())
            visual = VisualSpec(
                VisualKind.PERCENT_SECTOR,
                percent.coerceAtLeast(0),
                1,
                baseTotal,
                listOf(taken, (baseTotal - taken).coerceAtLeast(0)),
                0
            )
            hintId = "hint_percent_ten"
        }

        Operation.COMBO -> {
            val c = problem.op(2)
            val sign = if (problem.innerSubtract) "-" else "+"
            val inner = if (problem.innerSubtract) a - b else a + b
            steps = listOf(
                ReasoningStep(
                    ReasoningStepKind.DECOMPOSE,
                    "reason_decompose",
                    "($a $sign $b)",
                    listOf(0)
                ),
                ReasoningStep(
                    ReasoningStepKind.REGROUP,
                    "reason_regroup",
                    "($a $sign $b) x $c = $inner x $c",
                    listOf(0)
                ),
                ReasoningStep(
                    ReasoningStepKind.CHECK,
                    "reason_check",
                    "$inner x $c = $answer",
                    listOf(0)
                ),
                finalStep("($a $sign $b) x $c = $answer")
            )
            val comboTotal = clampTotal(answer.toLong())
            visual = VisualSpec(
                VisualKind.EXPRESSION_TREE,
                1,
                0,
                comboTotal,
                listOf(comboTotal),
                0
            )
            hintId = "hint_combo_steps"
        }
    }

    return SolutionTrace(
        problem = problem,
        steps = steps,
        visual = visual,
        hintId = hintId,
        masteryBonus = masteryFor(problem.operation)
    )
}

/** Short symbolic description of a visual, safe to show next to a drawing. */
fun describeVisual(visual: VisualSpec): String = when (visual.kind) {
    VisualKind.GROUPS, VisualKind.AREA ->
        "${visual.groups} x ${visual.perGroup} = ${visual.total}"

    VisualKind.REMAINDER_SPLIT -> {
        val leftover = visual.parts.lastOrNull() ?: 0
        "${visual.groups} x ${visual.perGroup} + $leftover = ${visual.total}"
    }

    VisualKind.NUMBER_LINE, VisualKind.SHARES,
    VisualKind.POWER_STACK, VisualKind.RADICAL_TREE,
    VisualKind.EXPRESSION_TREE ->
        "${visual.parts.sum()} = ${visual.total}"

    VisualKind.PERCENT_SECTOR -> {
        val taken = visual.parts.firstOrNull() ?: 0
        "$taken + ${visual.parts.sum() - taken} = ${visual.total}"
    }
}
