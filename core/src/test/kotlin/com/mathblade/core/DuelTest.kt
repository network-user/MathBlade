package com.mathblade.core

import org.junit.Assert.*
import org.junit.Test

class DuelTest {
    @Test fun optionsAreDistinctAndAlwaysContainOneCorrectAnswer() {
        for (seed in -30..30) for (hp in listOf(72, 48, 24)) for (turn in 0..15) {
            val p = Duel(seed, turn = turn, bossHp = hp).problem()
            assertEquals(4, p.choices.distinct().size)
            assertEquals(1, p.choices.count { it == p.result })
            assertTrue(p.choices.all { it >= 0 })
        }
    }

    @Test fun firstCorrectAnswerHurtsGolemAndNotPlayer() {
        val state = Duel(seed = 42)
        val hit = state.answer(12)
        assertTrue(hit.correct)
        assertEquals(60, hit.next.bossHp)
        assertEquals(PLAYER_MAX_HP, hit.next.hp)
        assertEquals(1, hit.next.streak)
    }

    @Test fun thirdConsecutiveHitIsCritical() {
        val state = Duel(seed = 42, turn = 2, bossHp = 48, streak = 2)
        val hit = state.answer(state.problem().result)
        assertTrue(hit.critical)
        assertEquals(20, hit.dealt)
        assertEquals(2, hit.next.phase)
    }

    @Test fun wrongAnswerBreaksComboAndShowsCorrectNumber() {
        val state = Duel(seed = 42, streak = 2, hp = 1)
        val p = state.problem()
        val hit = state.answer(p.choices.first { it != p.result })
        assertFalse(hit.correct)
        assertEquals(p.result, hit.answer)
        assertEquals(0, hit.next.streak)
        assertEquals(BOSS_MAX_HP, hit.next.bossHp)
        assertTrue(hit.next.isOver)
    }

    @Test fun winningRunIsShortAndVisitsAllPhases() {
        var state = Duel(seed = 7)
        val phases = mutableSetOf<Int>()
        while (!state.isOver && state.turn < 10) {
            phases += state.phase
            state = state.answer(state.problem().result).next
        }
        assertEquals(0, state.bossHp)
        assertEquals(PLAYER_MAX_HP, state.hp)
        assertEquals(setOf(1, 2, 3), phases)
        assertEquals(6, state.turn)
    }
}