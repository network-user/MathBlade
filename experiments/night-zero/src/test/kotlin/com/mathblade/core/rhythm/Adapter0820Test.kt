package com.mathblade.core.rhythm

import com.mathblade.core.*
import org.junit.Assert.*
import org.junit.Test

/**
 * 0820e39 ONLY: executable wiring example, not part of the portable patch.
 * No Android, no disk persistence, no ledgers. Every auto-solved answer is in this test file.
 */
class Adapter0820Test {
    private val source = 1042
    private fun prompt(arena: Arena, turn: Int, level: Int = 0): Problem {
        if (arena == Arena.BRIDGE && turn == 0) return Problem(3, 4, Operator.MULTIPLY)
        val topic = if (arena == Arena.GATE) Topic.SUMS else Topic.PRODUCTS
        return studyProblem(topic, level, source, turn)
    }

    private fun NightRhythm.enterAnswer(value: Int, action: Move, gear: Loadout, level: Int = 0): NightRhythm {
        val typed = value.toString().fold(this) { s, d -> s.type(d.digitToInt(), s.id) }
        val hit = 12 * gear.effective(Slot.WEAPON) / 100
        val counter = 10 * gear.effective(Slot.ARMOR) / 100
        return typed.commit(id, action, power = hit, counter = counter) { ticket, answer ->
            ticket == id && answer == prompt(arena, ticket.index, level).result
        }
    }

    private fun NightRhythm.recommendedMove() = when (intent) {
        Intent.SHIELD -> Move.BREAK
        Intent.HEAVY -> Move.GUARD
        Intent.OPEN -> Move.STRIKE
    }

    @Test fun gateOpensProductsAndBridgeUsesThemInCombatThenOpensDivision() {
        var path = StudyProgress().completePractice()
        val starting = Loadout()
        var gate = NightRhythm(TurnId(11, 0), Arena.GATE, PLAYER_MAX_HP, Encounter.WATCHER.maxHp)
        while (!gate.finished) {
            assertTrue(gate.id.index < 20)
            val question = prompt(gate.arena, gate.id.index)
            assertTrue(question.op == Operator.ADD || question.op == Operator.SUBTRACT)
            val beat = gate.enterAnswer(question.result,gate.recommendedMove(),starting)
            path = path.record(Topic.SUMS, beat.beat!!.solved, 0)
            gate = beat.settle(gate.id)
        }
        assertEquals(0, gate.foeHp)
        path = path.completeBoss()
        assertEquals(Topic.PRODUCTS, path.currentTopic)
        val career = Career().complete(Encounter.WATCHER, Difficulty.RUNE)
        assertTrue(career.canFight(Encounter.SENTINEL))
        val forged = starting.forge(Slot.WEAPON, Difficulty.RUNE.victoryShards()).first
        val gear = forged.equip(Gear.IRON,career.level).equip(Gear.CHAIN,career.level)
        assertEquals(135,gear.effective(Slot.WEAPON))
        assertEquals(80,gear.effective(Slot.ARMOR))
        assertEquals(Topic.PRODUCTS, path.practiceTopic(0))
        path = path.completePractice()

        var bridge = NightRhythm(TurnId(12, 0), Arena.BRIDGE, PLAYER_MAX_HP, Encounter.SENTINEL.maxHp)
        val effects = mutableListOf<Cue>()
        val trace = mutableListOf<String>()
        while (!bridge.finished) {
            assertTrue(bridge.id.index < 20)
            // The first groups are a tutorial; all other tasks use the current skill.
            val level = path.skill[Topic.PRODUCTS.ordinal] / 12
            val question = prompt(bridge.arena, bridge.id.index, level)
            assertEquals(Operator.MULTIPLY,question.op)
            if (bridge.id.index == 0) assertEquals("3 × 4",question.expression)
            val step = bridge.enterAnswer(question.result,bridge.recommendedMove(),gear,level)
            val beat = step.beat!!
            effects += beat.cue
            trace += question.expression + " " + beat.cue + " " + beat.dealt
            path = path.record(Topic.PRODUCTS, beat.solved,level)
            bridge = step.settle(bridge.id)
        }
        assertEquals(listOf(Cue.SHATTER,Cue.RIPOSTE,Cue.RELEASE), effects.take(3))
        assertEquals(0, bridge.foeHp)
        assertEquals(PLAYER_MAX_HP, bridge.hp)
        assertTrue(path.skill[Topic.PRODUCTS.ordinal] > 0)
        assertEquals(Topic.QUOTIENTS, path.completeBoss().currentTopic)
        println("0820e39 JVM bridge, forged iron: " + trace.joinToString(" | "))
    }

    @Test fun firstErrorQueuesItsExactPromptAndArmorMatters() {
        val battle = NightRhythm(TurnId(14,0), Arena.BRIDGE,40,120)
        val plain = battle.enterAnswer(11,Move.BREAK,Loadout())
        val armored = battle.enterAnswer(11,Move.BREAK,Loadout(armor = Gear.CHAIN))
        assertEquals(10,plain.beat!!.received)
        assertEquals(8,armored.beat!!.received)
        val next = armored.settle(battle.id)
        assertEquals(1,next.id.index)
        assertEquals(listOf("3 × 4"), next.missedTurns.map { prompt(next.arena,it).expression })
        assertEquals(120,next.foeHp)
    }

    @Test fun everyGeneratedRuneFitsTheSameInputWidthWithoutLeakingLength() {
        for (t in Topic.entries) for (level in 0..15) for (turn in 0..300) {
            val p = studyProblem(t,level,source,turn)
            assertTrue(p.result in 0..99999)
            val start = NightRhythm(TurnId(15,turn),Arena.BRIDGE,40,120)
            val ready = p.result.toString().fold(start) { s,c -> s.type(c.digitToInt(), s.id) }
            assertNull(ready.beat)
            assertEquals(p.result,ready.digits.toInt())
            assertTrue(ready.commit(ready.id) { _,input -> input == p.result }.beat!!.solved)
        }
    }

    @Test fun replayKeepsTheActualMissEvenIfTheNextSkillBandChanges() {
        val battle = NightRhythm(TurnId(18,3), Arena.BRIDGE,40,120)
        var path = StudyProgress(chapter = 1, skill = listOf(14,12,0,0))
        val frozenBand = path.skill[Topic.PRODUCTS.ordinal] / 12
        val shown = mapOf(battle.id to prompt(battle.arena, battle.id.index, frozenBand))
        val miss = battle.enterAnswer(0,Move.BREAK,Loadout(),frozenBand)
        path = path.record(Topic.PRODUCTS,miss.beat!!.solved,frozenBand)
        val nextBand = path.skill[Topic.PRODUCTS.ordinal] / 12
        assertNotEquals(frozenBand, nextBand)
        val sameTurn = miss.missedTurns.single()
        val replay = shown.getValue(TurnId(battle.id.runId, sameTurn))
        assertEquals(prompt(battle.arena, sameTurn, frozenBand), replay)
        assertNotEquals(prompt(battle.arena, sameTurn, nextBand), replay)
    }
}
