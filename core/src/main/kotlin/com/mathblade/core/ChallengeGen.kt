package com.mathblade.core

import kotlin.random.Random

/**
 * Rich math challenges: the player no longer only types the final number.
 * A challenge couples a [MathProblem] with an answer mode, the reasoning
 * trace, optional answer options and a quality weight for the reward layer.
 *
 * This file is pure JVM. It owns its own seeded RNG and never depends on
 * platform randomness, so a seed always produces the same challenge.
 */

enum class AnswerMode {
    /** Free numeric entry: the classic "solve, then strike" input. */
    NUMPAD,

    /** Pick one of several plausible answers. */
    CHOICE,

    /** Fill in an intermediate value from the reasoning trace. */
    STEP
}

data class ChoiceOption(val value: Int, val isCorrect: Boolean)

data class Challenge(
    val problem: MathProblem,
    val answerMode: AnswerMode,
    val options: List<ChoiceOption>,
    val targetStepIndex: Int,
    val steps: List<ReasoningStep>,
    val difficulty: Difficulty,
    val qualityWeight: Double
)

/**
 * SplitMix64-style generator. [state] is the counter that advances on every
 * [nextLong]; [derive] mixes the *current* counter with a salt, so derivation
 * is reproducible from the outside without exposing internal fields.
 */
class ChallengeRng(seed: Long) {
    private var state: Long = seed

    fun nextLong(): Long {
        state = state + GOLDEN_GAMMA
        var z = state
        z = (z xor (z ushr 30)) * MIX_1
        z = (z xor (z ushr 27)) * MIX_2
        return z xor (z ushr 31)
    }

    fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be positive" }
        return ((nextLong() ushr 1) % bound.toLong()).toInt()
    }

    fun derive(salt: Long): ChallengeRng = ChallengeRng(state xor salt)

    private companion object {
        const val GOLDEN_GAMMA: Long = -7046029254386353131L
        const val MIX_1: Long = -4658895280553007687L
        const val MIX_2: Long = -7723592293110705685L
    }
}

/** Adapts [ChallengeRng] to the `kotlin.random.Random` SPI used by [ProblemGenerator]. */
private class RngAdapter(private val rng: ChallengeRng) : Random() {
    override fun nextBits(bitCount: Int): Int {
        if (bitCount <= 0) return 0
        return (rng.nextLong() ushr (64 - bitCount)).toInt()
    }

    override fun nextInt(bound: Int): Int = rng.nextInt(bound)

    override fun nextLong(): Long = rng.nextLong()
}

enum class FeedbackTier { SMALL, MEDIUM, LARGE }

/** Damage tier for feedback bundles: hits below 25 are small, below 60 medium. */
fun feedbackTier(damage: Int, isCritical: Boolean): FeedbackTier = when {
    isCritical || damage >= 60 -> FeedbackTier.LARGE
    damage >= 25 -> FeedbackTier.MEDIUM
    else -> FeedbackTier.SMALL
}

fun hitStopMs(tier: FeedbackTier): Long = when (tier) {
    FeedbackTier.SMALL -> 0L
    FeedbackTier.MEDIUM -> 50L
    FeedbackTier.LARGE -> 120L
}

fun trauma(tier: FeedbackTier): Float = when (tier) {
    FeedbackTier.SMALL -> 0.15f
    FeedbackTier.MEDIUM -> 0.45f
    FeedbackTier.LARGE -> 0.9f
}

fun particleCount(tier: FeedbackTier): Int = when (tier) {
    FeedbackTier.SMALL -> 4
    FeedbackTier.MEDIUM -> 12
    FeedbackTier.LARGE -> 28
}

data class SweepReport(
    val generated: Int,
    val valid: Int,
    val modeCounts: Map<AnswerMode, Int>,
    val operationCounts: Map<String, Int>
)

private const val MIN_OPTION_VALUE = -1_000_000
private const val MAX_OPTION_VALUE = 1_000_000

/** Relative school preference: addition/subtraction are common, combos and powers rare. */
private fun operationWeight(operation: Operation, difficulty: Difficulty): Int = when (operation) {
    Operation.ADD -> 30
    Operation.SUB -> 26
    Operation.MUL -> 16
    Operation.DIV -> 12
    Operation.REMAINDER -> 7
    Operation.PERCENT -> 6
    Operation.SQRT -> if (difficulty == Difficulty.EASY) 2 else 5
    Operation.POWER -> if (difficulty == Difficulty.EASY) 2 else 5
    Operation.COMBO -> if (difficulty == Difficulty.EASY) 1 else 4
}

private fun chooseOperation(
    difficulty: Difficulty,
    operations: List<Operation>,
    rng: ChallengeRng
): Operation {
    val pool = operations.distinct()
    require(pool.isNotEmpty()) { "operations must not be empty" }
    val weights = pool.map { operationWeight(it, difficulty).coerceAtLeast(1) }
    var roll = rng.nextInt(weights.sum())
    for (i in pool.indices) {
        if (roll < weights[i]) return pool[i]
        roll -= weights[i]
    }
    return pool.last()
}

/**
 * Answer mode by difficulty. STEP is rare on MEDIUM and common on HARD;
 * EASY stays with free entry and multiple choice.
 */
private fun chooseMode(difficulty: Difficulty, rng: ChallengeRng): AnswerMode {
    val roll = rng.nextInt(100)
    return when (difficulty) {
        Difficulty.EASY -> if (roll < 60) AnswerMode.NUMPAD else AnswerMode.CHOICE
        Difficulty.MEDIUM -> when {
            roll < 45 -> AnswerMode.NUMPAD
            roll < 85 -> AnswerMode.CHOICE
            else -> AnswerMode.STEP
        }
        Difficulty.HARD -> when {
            roll < 30 -> AnswerMode.NUMPAD
            roll < 65 -> AnswerMode.CHOICE
            else -> AnswerMode.STEP
        }
    }
}

/** Last integer after the final '=' of a step, when it stands alone. */
private fun stepValue(step: ReasoningStep): Int? {
    val eq = step.expression.lastIndexOf('=')
    if (eq < 0) return null
    val tail = step.expression.substring(eq + 1).trim()
    if (tail.isEmpty()) return null
    return tail.toIntOrNull()
}

/** Non-final steps with a concrete intermediate value, usable for STEP mode. */
private fun stepCandidates(steps: List<ReasoningStep>): List<Int> =
    steps.indices.filter { index ->
        val step = steps[index]
        step.kind != ReasoningStepKind.FINAL &&
            step.expression.isNotEmpty() &&
            stepValue(step) != null
    }

private fun digitSwap(value: Int): Int? {
    val text = value.toString()
    if (text.length < 2) return null
    val chars = text.toCharArray()
    if (chars[0] == chars[1]) return null
    val temp = chars[0]
    chars[0] = chars[1]
    chars[1] = temp
    return String(chars).toIntOrNull()
}

/** Plausible wrong answers: off-by-one, digit swap and a different operation. */
private fun distractorsFor(problem: MathProblem, target: Int): List<Int> {
    val a = problem.operands.getOrElse(0) { 0 }
    val b = problem.operands.getOrElse(1) { 0 }
    val wrongOperation = when (problem.operation) {
        Operation.ADD -> a - b
        Operation.SUB -> a + b
        Operation.MUL -> a + b
        Operation.DIV -> a - b
        Operation.REMAINDER -> a / maxOf(1, b)
        Operation.POWER -> a
        Operation.SQRT -> problem.operands.firstOrNull() ?: 0
        Operation.PERCENT -> a + b
        Operation.COMBO -> a + b
    }
    return listOf(target + 1, target - 1, digitSwap(target), wrongOperation, target + 10, target - 10)
        .filterNotNull()
        .distinct()
        .filter { it in MIN_OPTION_VALUE..MAX_OPTION_VALUE && it != target }
}

private fun buildOptions(target: Int, count: Int, problem: MathProblem, rng: ChallengeRng): List<ChoiceOption> {
    val wrong = distractorsFor(problem, target).toMutableList()
    // Deterministic Fisher-Yates on the distractor pool.
    for (i in wrong.indices.reversed()) {
        val j = rng.nextInt(i + 1)
        val tmp = wrong[i]
        wrong[i] = wrong[j]
        wrong[j] = tmp
    }
    var nextFallback = 1
    val values = mutableListOf(target)
    for (candidate in wrong) {
        if (values.size >= count) break
        values.add(candidate)
    }
    while (values.size < count) {
        val candidate = target + nextFallback
        if (candidate in MIN_OPTION_VALUE..MAX_OPTION_VALUE && candidate != target) {
            values.add(candidate)
        }
        nextFallback++
    }
    // Shuffle the final list so the correct slot is not always first.
    for (i in values.indices.reversed()) {
        val j = rng.nextInt(i + 1)
        val tmp = values[i]
        values[i] = values[j]
        values[j] = tmp
    }
    return values.map { ChoiceOption(it, it == target) }
}

private fun qualityWeight(operation: Operation, difficulty: Difficulty, rng: ChallengeRng): Double {
    val school = operation.damageCoefficient()
    val difficultyPart = 0.05 * difficulty.ordinal
    val jitter = rng.nextInt(6) / 100.0
    return (0.8 + 0.15 * (school - 1.0) + difficultyPart + jitter).coerceIn(0.8, 1.3)
}

/**
 * Builds one challenge. The problem still comes from [ProblemGenerator], so
 * existing operand guarantees (integer answers, capped results) are kept.
 */
fun generateChallenge(
    difficulty: Difficulty,
    operations: List<Operation>,
    rng: ChallengeRng
): Challenge {
    val operation = chooseOperation(difficulty, operations, rng)
    val problem = ProblemGenerator.generate(difficulty, operation, RngAdapter(rng))
    val trace = traceFor(problem)
    val steps = trace.steps
    val candidates = stepCandidates(steps)

    var mode = chooseMode(difficulty, rng)
    if (mode == AnswerMode.STEP && candidates.isEmpty()) mode = AnswerMode.CHOICE

    val targetStepIndex: Int
    val answerValue: Int
    if (mode == AnswerMode.STEP) {
        targetStepIndex = candidates[rng.nextInt(candidates.size)]
        answerValue = stepValue(steps[targetStepIndex])!!
    } else {
        targetStepIndex = -1
        answerValue = problem.answer
    }

    val optionCount = when (mode) {
        AnswerMode.CHOICE -> 3 + rng.nextInt(2) // 3 or 4
        AnswerMode.NUMPAD -> 2
        AnswerMode.STEP -> 3
    }
    val weight = qualityWeight(operation, difficulty, rng)
    return Challenge(
        problem = problem,
        answerMode = mode,
        options = buildOptions(answerValue, optionCount, problem, rng),
        targetStepIndex = targetStepIndex,
        steps = steps,
        difficulty = difficulty,
        qualityWeight = weight
    )
}

/** Deterministic guard for generated data before it reaches the player. */
fun validateChallenge(challenge: Challenge): Boolean {
    val answer = challenge.problem.answer
    val asDouble = answer.toDouble()
    if (!asDouble.isFinite() || asDouble.toInt() != answer) return false
    if (challenge.options.size !in 2..4) return false
    if (challenge.options.any { it.value < MIN_OPTION_VALUE }) return false

    val correctCount = challenge.options.count { it.isCorrect }
    if (challenge.answerMode == AnswerMode.CHOICE && correctCount != 1) return false
    if (challenge.answerMode == AnswerMode.STEP) {
        if (correctCount != 1) return false
        val index = challenge.targetStepIndex
        if (index !in challenge.steps.indices) return false
        val step = challenge.steps[index]
        if (step.expression.isEmpty() || step.kind == ReasoningStepKind.FINAL) return false
    }
    return challenge.qualityWeight in 0.8..1.3
}

/** Retries with derived seeds, then falls back to a validated simple ADD challenge. */
fun generateValidatedChallenge(
    difficulty: Difficulty,
    operations: List<Operation>,
    rng: ChallengeRng
): Challenge {
    var candidateRng = rng
    repeat(32) {
        val challenge = generateChallenge(difficulty, operations, candidateRng)
        if (validateChallenge(challenge)) return challenge
        candidateRng = candidateRng.derive(it + 1L)
    }
    val a = rng.nextInt(20) + 1
    val b = rng.nextInt(20) + 1
    val problem = MathProblem(Operation.ADD, listOf(a, b), a + b)
    val fallback = Challenge(
        problem = problem,
        answerMode = AnswerMode.NUMPAD,
        options = buildOptions(problem.answer, 2, problem, rng),
        targetStepIndex = -1,
        steps = traceFor(problem).steps,
        difficulty = difficulty,
        qualityWeight = 0.8
    )
    check(validateChallenge(fallback)) { "fallback challenge must be valid" }
    return fallback
}

/** Seed sweep: seeds 1..count, fixed operation pool, aggregated report. */
fun sweepSeeds(count: Int, difficulty: Difficulty): SweepReport {
    require(count >= 0) { "count must be >= 0" }
    val modeCounts = AnswerMode.entries.associateWith { 0 }.toMutableMap()
    val operationCounts = mutableMapOf<String, Int>()
    var valid = 0
    for (seed in 1..count) {
        val challenge = generateValidatedChallenge(
            difficulty, Operation.entries, ChallengeRng(seed.toLong())
        )
        if (validateChallenge(challenge)) valid++
        val mode = challenge.answerMode
        modeCounts[mode] = (modeCounts[mode] ?: 0) + 1
        val operationId = challenge.problem.operation.id
        operationCounts[operationId] = (operationCounts[operationId] ?: 0) + 1
    }
    return SweepReport(count, valid, modeCounts.toMap(), operationCounts.toMap())
}
