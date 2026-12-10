package com.mathblade.core

import kotlin.random.Random

const val BOSS_MAX_HP = 72
const val PLAYER_MAX_HP = 4

enum class Operator(val symbol: String) {
    ADD("+"), SUBTRACT("−"), MULTIPLY("×")
}

data class Problem(val left: Int, val right: Int, val op: Operator, val choices: List<Int>) {
    val result: Int get() = when (op) {
        Operator.ADD -> left + right
        Operator.SUBTRACT -> left - right
        Operator.MULTIPLY -> left * right
    }
    val expression: String get() = "$left ${op.symbol} $right"
}

data class Duel(
    val seed: Int,
    val turn: Int = 0,
    val hp: Int = PLAYER_MAX_HP,
    val bossHp: Int = BOSS_MAX_HP,
    val streak: Int = 0,
) {
    val phase: Int get() = if (bossHp > 48) 1 else if (bossHp > 24) 2 else 3
    val isOver: Boolean get() = bossHp == 0 || hp == 0

    fun problem(): Problem {
        val rng = Random(seed xor (turn * 73471))
        val op = when {
            turn == 0 || phase == 1 -> Operator.ADD
            phase == 2 && turn % 2 == 0 -> Operator.ADD
            phase == 2 -> Operator.SUBTRACT
            turn % 2 == 0 -> Operator.MULTIPLY
            else -> Operator.SUBTRACT
        }
        val (left, right) = when (op) {
            Operator.ADD -> if (turn == 0) 7 to 5 else rng.nextInt(8, 24) to rng.nextInt(4, 17)
            Operator.SUBTRACT -> rng.nextInt(21, 43) to rng.nextInt(3, 21)
            Operator.MULTIPLY -> rng.nextInt(2, 8) to rng.nextInt(2, 9)
        }
        val correct = Problem(left, right, op, emptyList()).result
        val distractors = listOf(-3, -2, -1, 1, 2, 3, 4)
            .map { correct + it }.filter { it >= 0 }.shuffled(rng).take(3)
        return Problem(left, right, op, (distractors + correct).shuffled(rng))
    }

    fun answer(selected: Int): Strike {
        check(!isOver)
        val problem = problem()
        require(selected in problem.choices)
        val correct = selected == problem.result
        val combo = if (correct) streak + 1 else 0
        val critical = correct && combo % 3 == 0
        val damage = if (critical) 20 else if (correct) 12 else 0
        return Strike(
            next = copy(
                turn = turn + 1,
                bossHp = (bossHp - damage).coerceAtLeast(0),
                hp = if (correct) hp else hp - 1,
                streak = combo,
            ),
            correct = correct,
            critical = critical,
            dealt = damage.coerceAtMost(bossHp),
            answer = problem.result,
        )
    }
}

data class Strike(val next: Duel, val correct: Boolean, val critical: Boolean, val dealt: Int, val answer: Int)