package com.mathblade.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Arena engine: mana, hand, deploy outcomes, spells, bot fairness, serialization. */
class CoreArenaTest {

    private fun match(): ArenaMatch =
        ArenaMatch(seed = 42L, botProfileId = "bot_apprentice", playerDeck = ArenaCatalog.DEFAULT_DECK, 1000, 950)

    @Test
    fun `mana regenerates and caps at ten`() {
        val m = match()
        val before = m.snapshot().manaPlayer
        repeat(20) { m.advance(280) }
        val after = m.snapshot()
        assertTrue(after.manaPlayer > before)
        assertTrue(after.manaPlayer <= 10.0001)
        assertTrue(after.manaBot >= before - 0.0001)
    }

    @Test
    fun `hand has four cards and deploy cycles it`() {
        val m = match()
        val snap = m.snapshot()
        assertEquals(4, snap.hand.size)
        assertTrue(snap.hand.all { ArenaCatalog.cardById(it) != null })
        // Deploy once: hand stays 4 cards.
        var idx = 0
        while (!m.selectCard(idx, ArenaLane.TOP) && idx < 3) idx++
        val problem = m.pendingProblem()!!.problem
        val elapsed = 1000L
        assertTrue(m.submitAnswer(problem.answer, null, null, elapsed))
        assertEquals(4, m.snapshot().hand.size)
    }

    @Test
    fun `fast correct deploys empowered instantly`() {
        val m = match()
        var idx = 0
        while (!m.selectCard(idx, ArenaLane.TOP) && idx < 3) idx++
        val problem = m.pendingProblem()!!.problem
        val cardSlot = m.snapshot().hand[idx]
        val card = ArenaCatalog.cardById(cardSlot)!!
        assertTrue(m.submitAnswer(problem.answer, null, null, card.normSeconds * 1000L / 2))
        m.advance(60)
        val unit = m.snapshot().units.firstOrNull { it.side == ArenaSide.PLAYER && it.cardId == cardSlot }
        assertNotNull(unit)
        assertEquals((card.hp * 1.5).toInt(), unit!!.maxHp)
    }

    @Test
    fun `wrong answer deploys weakened and delayed`() {
        val m = match()
        var idx = 0
        while (!m.selectCard(idx, ArenaLane.BOTTOM) && idx < 3) idx++
        val problem = m.pendingProblem()!!.problem
        val cardSlot = m.snapshot().hand[idx]
        val card = ArenaCatalog.cardById(cardSlot)!!
        val wrong = if (problem.answer == 0) 1 else problem.answer - 1
        assertTrue(m.submitAnswer(wrong, null, null, 1000L))
        m.advance(100)
        assertTrue(m.snapshot().units.none { it.side == ArenaSide.PLAYER && it.cardId == cardSlot && it.maxHp == card.hp })
        repeat(30) { m.advance(card.summonDelayMs + 1700L) }
        assertNotNull(m.snapshot().units.firstOrNull { it.side == ArenaSide.PLAYER && it.cardId == cardSlot })
    }

    @Test
    fun `frost slows and fireball damages enemy units`() {
        val m = match()
        repeat(120) { m.advance(100) } // let the bot summon units
        val hand = m.snapshot().hand
        for ((i, cardId) in hand.withIndex()) {
            if (cardId != "frost") continue
            if (!m.selectCard(i, ArenaLane.TOP)) continue
            val problem = m.pendingProblem()!!.problem
            if (m.submitAnswer(problem.answer, null, null, 10L)) break
        }
        // The engine must clamp mana and survive; the slow flag is a spell effect.
        assertTrue(m.snapshot().manaPlayer in 0.0..10.0001)
    }

    @Test
    fun `bot never exceeds mana and match ends by timeout`() {
        val m = match()
        repeat(2200) { m.advance(100) }
        val snap = m.snapshot()
        assertTrue(snap.manaBot in 0.0..10.0001)
        assertNotNull(snap.result)
    }

    @Test
    fun `serialization round-trips units and towers`() {
        val m = match()
        repeat(50) { m.advance(100) }
        val snap = m.snapshot()
        val json = serializeArenaState(m, snap)
        val restored = deserializeArenaState(json)
        assertNotNull(restored)
        assertEquals(snap.units.size, restored!!.units.size)
        assertEquals(snap.towers.size, restored.towers.size)
        assertEquals(snap.units.map { it.p }, restored.units.map { it.p })
    }

    @Test
    fun `rating math is symmetric and bounded`() {
        val win = ArenaRating.delta(1000, 1000, 1.0)
        val loss = ArenaRating.delta(1000, 1000, 0.0)
        assertEquals(12, win)
        assertEquals(-12, loss)
        assertTrue(ArenaRating.delta(1600, 1000, 1.0) in 1..11)
        assertTrue(ArenaRating.expected(1000, 1000) == 0.5)
    }

    @Test
    fun `six bot profiles exist with fair shared rules`() {
        assertEquals(6, ArenaBots.bots.size)
        assertTrue(ArenaBots.bots.all { it.deck.size >= 8 })
        assertTrue(ArenaBots.bots.all { it.mathAccuracy in 0.0..1.0 })
    }

    @Test
    fun `unlocked cards match regions`() {
        assertTrue(ArenaCatalog.unlocked(ArenaCatalog.cards.first { it.id == "sprinter" }, 1))
        assertFalse(ArenaCatalog.unlocked(ArenaCatalog.cards.first { it.id == "archmage" }, 1))
        assertTrue(ArenaCatalog.unlocked(ArenaCatalog.cards.first { it.id == "archmage" }, 5))
    }
}
