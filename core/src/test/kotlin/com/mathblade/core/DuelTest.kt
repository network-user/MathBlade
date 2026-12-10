package com.mathblade.core

import org.junit.Assert.*
import org.junit.Test

class DuelTest {
    @Test fun proceduralTasksAreValidAndSupportAllOperations() {
        val operations = mutableSetOf<Operator>()
        for (difficulty in Difficulty.entries) for (enemy in Encounter.entries.filterNot { it == Encounter.ARCHIVE }) for (seed in -20..20) {
            val questions = (0..20).map { Duel(seed, difficulty, enemy, turn = it).problem() }
            for (p in questions) {
                operations += p.op
                if (p.op == Operator.DIVIDE) assertEquals(0, p.left % p.right)
                assertTrue(p.result in 1..999)
            }
        }
        assertEquals(Operator.entries.filterNot { it == Operator.POW }.toSet(), operations)
    }

    @Test fun newSeedsVaryEvenTheFirstRune() {
        assertTrue((0..30).map { Duel(it).problem() }.distinct().size > 10)
    }

    @Test fun exactInputSpeedAndWeaponChangeDamageWithoutDamagingPlayer() {
        val duel = Duel(seed = 42)
        val p = duel.problem()
        val swift = duel.answer(p.result, 100)
        val slow = duel.answer(p.result, duel.limitMs - 20)
        val armed = duel.copy(loadout = Loadout(weapon = Gear.IRON)).answer(p.result, 100)
        assertTrue(swift.correct)
        assertEquals(PLAYER_MAX_HP, swift.next.hp)
        assertTrue(swift.dealt > slow.dealt)
        assertTrue(armed.dealt > swift.dealt)
    }

    @Test fun lowerDifficultyKeepsTimeOptionalAndHarderDifficultyHitsHarder() {
        val easy = Duel(4, Difficulty.PRACTICE)
        val hard = Duel(4, Difficulty.MASTER)
        assertEquals(0L, easy.limitMs)
        assertTrue(easy.answer(easy.problem().result, 100_000).correct)
        assertTrue(hard.answer(hard.problem().result, 2_000).dealt > easy.answer(easy.problem().result, 2_000).dealt)
    }

    @Test fun expiryRejectsEvenCorrectDigitsAndCharmAddsTime() {
        val duel = Duel(9)
        val protected = duel.copy(loadout = Loadout(charm = Gear.AMBER))
        val late = duel.answer(duel.problem().result, duel.limitMs)
        assertTrue(late.expired)
        assertFalse(late.correct)
        assertEquals(0, late.dealt)
        assertTrue(protected.answer(protected.problem().result, duel.limitMs).correct)
    }

    @Test fun armorMitigatesCounterAndErrorBreaksCombo() {
        val duel = Duel(9, streak = 2)
        val bare = duel.answer(0, 50)
        val armored = duel.copy(loadout = Loadout(armor = Gear.CHAIN)).answer(0, 50)
        assertFalse(bare.correct)
        assertEquals(duel.problem().result, bare.answer)
        assertEquals(0, bare.next.streak)
        assertTrue(armored.received < bare.received)
        assertEquals(duel.enemy.maxHp, bare.next.bossHp)
    }

    @Test fun winUnlocksSecondEncounterAndEquipment() {
        val start = Career()
        assertFalse(start.canFight(Encounter.SENTINEL))
        assertEquals(start, start.complete(Encounter.SENTINEL, Difficulty.MASTER))
        assertEquals(Gear.WOOD, Loadout().equip(Gear.IRON, start.level).weapon)
        val new = start.complete(Encounter.WATCHER, Difficulty.RUNE)
        assertEquals(24, new.xp)
        assertEquals(2, new.level)
        assertTrue(new.canFight(Encounter.SENTINEL))
        assertFalse(new.canFight(Encounter.TITAN))
        assertEquals(Gear.IRON, Loadout().equip(Gear.IRON, new.level).weapon)
        assertEquals(Gear.CHAIN, Loadout().equip(Gear.CHAIN, new.level).armor)
        assertTrue(new.complete(Encounter.SENTINEL, Difficulty.RUNE).canFight(Encounter.TITAN))
    }

    @Test fun winningAndLosingBothReachTerminalState() {
        var win = Duel(6, Difficulty.PRACTICE)
        repeat(10) { if (!win.isOver) win = win.answer(win.problem().result, 0).next }
        assertEquals(0, win.bossHp)
        var lose = Duel(6)
        repeat(6) { if (!lose.isOver) lose = lose.answer(0, 0).next }
        assertEquals(0, lose.hp)
        assertTrue(win.isOver && lose.isOver)
    }
}