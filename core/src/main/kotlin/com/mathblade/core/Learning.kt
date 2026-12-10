package com.mathblade.core

import kotlin.random.Random

enum class Topic { SUMS, PRODUCTS, QUOTIENTS, POWERS }
enum class SelfLevel { BEGINNING, CONFIDENT, CHALLENGE }

const val PLACEMENT_SIZE = 8
const val PRACTICE_SIZE = 3
const val MAX_SKILL = 120

fun Difficulty.victoryShards(): Int = if (this == Difficulty.MASTER) 3 else ordinal + 1

data class StudyProgress(
    val chapter: Int = 0,
    val skill: List<Int> = List(Topic.entries.size) { 0 },
    val practiced: Boolean = false,
    val expedition: Int = 0,
) {
    init {
        require(chapter in 0..Topic.entries.size)
        require(skill.size == Topic.entries.size && skill.all { it in 0..MAX_SKILL })
        require(expedition >= 0)
    }

    val endless get() = chapter == Topic.entries.size
    val currentTopic get() = Topic.entries[chapter.coerceAtMost(Topic.entries.lastIndex)]
    val weakest: Topic get() = Topic.entries.take((chapter + 1).coerceAtMost(Topic.entries.size))
        .minBy { skill[it.ordinal] }

    fun practiceTopic(index: Int): Topic = when {
        endless -> if (index % 2 == 0) weakest else Topic.entries[((expedition.toLong() + index) % Topic.entries.size).toInt()]
        index == 1 && chapter > 0 -> weakest
        else -> currentTopic
    }

    fun record(topic: Topic, correct: Boolean, strength: Int): StudyProgress {
        val marks = skill.toMutableList()
        val current = marks[topic.ordinal]
        val step = if (correct) (if (strength >= current / 12) 4 else 2) else -3
        marks[topic.ordinal] = (current + step).coerceIn(0, MAX_SKILL)
        return copy(skill = marks)
    }

    fun completePractice() = copy(practiced = true)

    fun completeBoss(): StudyProgress = when {
        !practiced -> this
        endless -> copy(expedition = if (expedition == Int.MAX_VALUE) expedition else expedition + 1)
        else -> copy(chapter = chapter + 1, practiced = false)
    }

    companion object {
        fun place(results: List<Boolean>, level: SelfLevel): StudyProgress {
            require(results.size == PLACEMENT_SIZE)
            val hits = results.chunked(2).map { pair -> pair.count { it } }
            // One miss is a reason to practice. A self-rating changes the sample, never grants a chapter.
            val chapter = (hits.indexOfFirst { it < 2 }.takeIf { it >= 0 } ?: Topic.entries.lastIndex)
                .coerceAtMost(Topic.entries.lastIndex)
            val skills = hits.map { n -> (n * (6 + level.ordinal * 4)).coerceAtMost(MAX_SKILL) }
            return StudyProgress(chapter, skills)
        }
    }
}

fun diagnosticQuestion(index: Int, level: SelfLevel): Problem {
    require(index in 0 until PLACEMENT_SIZE)
    val packs = when (level) {
        SelfLevel.BEGINNING -> listOf(
            Problem(7, 5, Operator.ADD), Problem(13, 6, Operator.SUBTRACT),
            Problem(3, 4, Operator.MULTIPLY), Problem(6, 5, Operator.MULTIPLY),
            Problem(12, 3, Operator.DIVIDE), Problem(24, 6, Operator.DIVIDE),
            Problem(2, 3, Operator.POW), Problem(4, 2, Operator.POW)
        )
        SelfLevel.CONFIDENT -> listOf(
            Problem(27, 16, Operator.ADD), Problem(54, 28, Operator.SUBTRACT),
            Problem(7, 8, Operator.MULTIPLY), Problem(12, 4, Operator.MULTIPLY),
            Problem(56, 7, Operator.DIVIDE), Problem(72, 9, Operator.DIVIDE),
            Problem(3, 3, Operator.POW), Problem(7, 2, Operator.POW)
        )
        SelfLevel.CHALLENGE -> listOf(
            Problem(268, 157, Operator.ADD), Problem(504, 267, Operator.SUBTRACT),
            Problem(19, 7, Operator.MULTIPLY), Problem(17, 12, Operator.MULTIPLY),
            Problem(168, 12, Operator.DIVIDE), Problem(216, 18, Operator.DIVIDE),
            Problem(4, 3, Operator.POW), Problem(2, 7, Operator.POW)
        )
    }
    return packs[index]
}

fun studyProblem(topic: Topic, level: Int, seed: Int, turn: Int): Problem {
    val r = Random(seed xor (turn * 73471) xor (topic.ordinal * 7919))
    val k = level.coerceIn(0, 15)
    return when (topic) {
        Topic.SUMS -> {
            val a = r.nextInt(3, 13 + k * k * 7)
            val b = r.nextInt(2, 10 + k * k * 3)
            if (turn % 2 == 0) Problem(a, b, Operator.ADD) else Problem(a + b, b, Operator.SUBTRACT)
        }
        Topic.PRODUCTS -> Problem(r.nextInt(2, 8 + k * 7), r.nextInt(2, 7 + k * 3), Operator.MULTIPLY)
        Topic.QUOTIENTS -> {
            val divisor = r.nextInt(2, 7 + k * 3)
            val quotient = r.nextInt(2, 8 + k * 7)
            Problem(divisor * quotient, divisor, Operator.DIVIDE)
        }
        Topic.POWERS -> {
            val maxExponent = minOf(6, 3 + k / 3)
            // Start with recognisable squares, then interleave cubes and higher powers.
            val exp = if (turn % 3 == 0) 2 else r.nextInt(2, maxExponent + 1)
            val maxBase = when (exp) { 2 -> 5 + k * 2; 3 -> 3 + k; 4 -> 7; 5 -> 5; else -> 4 }
            Problem(r.nextInt(2, maxBase + 1), exp, Operator.POW)
        }
    }
}

fun Problem.workedExample(): String = when (op) {
    Operator.ADD -> {
        val tens = right / 10 * 10
        if (tens == 0) "$expression = $result" else "($left + $tens) + ${right - tens} = $result"
    }
    Operator.SUBTRACT -> {
        val tens = right / 10 * 10
        if (tens == 0) "$expression = $result" else "($left − $tens) − ${right - tens} = $result"
    }
    Operator.MULTIPLY -> {
        val tens = left / 10 * 10
        if (tens == 0) "$expression = $result" else "($tens × $right) + (${left - tens} × $right) = $result"
    }
    Operator.DIVIDE -> "$right × $result = $left"
    Operator.POW -> List(right) { left.toString() }.joinToString(" × ") + " = $result"
}