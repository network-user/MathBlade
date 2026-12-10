package com.mathblade.core

import org.junit.Assert.*
import org.junit.Test

class CampaignTest {
    @Test fun forgeSpendsOnlyTheSelectedSlotAndSurvivesGearSwap() {
        var gear = Loadout()
        val (first, left) = gear.forge(Slot.WEAPON, 3)
        assertEquals(2, left)
        assertEquals(110, first.effective(Slot.WEAPON))
        assertEquals(100, first.effective(Slot.ARMOR))
        gear = first.equip(Gear.IRON, 2)
        assertEquals(135, gear.effective(Slot.WEAPON))
        val (second, empty) = gear.forge(Slot.WEAPON, left)
        assertEquals(0, empty)
        assertEquals(2, second.rank(Slot.WEAPON))
        assertEquals(second to 0, second.forge(Slot.WEAPON, 0))
        val (last, remaining) = second.forge(Slot.WEAPON, 4)
        assertEquals(1, remaining)
        assertNull(last.forgeCost(Slot.WEAPON))
        assertEquals(last to 10, last.forge(Slot.WEAPON, 10))
    }

    @Test fun forgeChangesRealCombatStatsNotJustLabels() {
        val plain = Duel(seed = 42)
        val gear = Loadout(temper = listOf(1, 1, 1))
        val forged = plain.copy(loadout = gear)
        assertTrue(forged.limitMs > plain.limitMs)
        assertTrue(forged.answer(forged.problem().result, 100).dealt > plain.answer(plain.problem().result, 100).dealt)
        assertTrue(forged.answer(0, 100).received < plain.answer(0, 100).received)
    }

    @Test fun guardianTelegraphsShieldAndSentinelRewardsASequence() {
        val sentinel = Duel(seed = 2, enemy = Encounter.SENTINEL, topic = Topic.PRODUCTS, bossHp = 75)
        assertTrue(sentinel.guarding)
        val first = sentinel.answer(sentinel.problem().result, 150)
        assertFalse(first.next.guarding)
        assertTrue(first.next.answer(first.next.problem().result, 150).dealt > first.dealt)
        val watcher = Duel(seed = 2, enemy = Encounter.WATCHER, topic = Topic.SUMS, bossHp = 45)
        assertTrue(watcher.guarding)
        assertFalse(watcher.copy(turn = 1).guarding)
    }

    @Test fun latePhasesRecallEarlierOperationsWithoutSkippingTheMainOne() {
        val titan = Duel(seed = 3, enemy = Encounter.TITAN, topic = Topic.QUOTIENTS, bossHp = 66)
        assertEquals(Operator.DIVIDE, titan.copy(turn = 1).problem().op)
        assertEquals(Operator.MULTIPLY, titan.copy(turn = 2).problem().op)
        val archon = Duel(seed = 3, enemy = Encounter.ASTRAL, topic = Topic.POWERS, bossHp = 35)
        assertEquals(Operator.POW, archon.copy(turn = 1).problem().op)
        assertEquals(Operator.MULTIPLY, archon.copy(turn = 2).problem().op)
        assertEquals(Operator.POW, archon.copy(turn = 3).problem().op)
        assertEquals(listOf(1, 2, 3), Difficulty.entries.map { it.victoryShards() })
    }

    @Test fun eachStoryBattleAndFirstExpeditionAreWinnableWithStarterEquipmentAndNoTimer() {
        val battles = listOf(Encounter.WATCHER, Encounter.SENTINEL, Encounter.TITAN, Encounter.ASTRAL, Encounter.ARCHIVE)
        for ((i, enemy) in battles.withIndex()) {
            var duel = Duel(seed = i, difficulty = Difficulty.PRACTICE, enemy = enemy, topic = Topic.entries.getOrNull(i))
            repeat(13) {
                if (!duel.isOver) duel = duel.answer(duel.problem().result, 1_000).next
            }
            assertEquals(enemy.name, 0, duel.bossHp)
            assertEquals(PLAYER_MAX_HP, duel.hp)
        }
    }
}
