package com.mathblade.core

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Тактический слой боя: перегрев, телеграф врага и выбор действия.
 * Проверяются правила, на которые опирается экран боя, поэтому тесты
 * держат формулы из [resolveStrike] и счётчики [TacticalBattleState].
 */
class TacticalCombatTest {

    // ---- перегрев ----

    @Test
    fun `heat climbs from calm to critical and overheats on the fourth quick answer`() {
        var heat = HeatState.CALM
        assertEquals(HeatLevel.NONE, heat.level)

        heat = heat.register(true)
        assertEquals(HeatLevel.NONE, heat.level)

        heat = heat.register(true)
        assertEquals(HeatLevel.WARM, heat.level)

        heat = heat.register(true)
        assertEquals(HeatLevel.CRITICAL, heat.level)

        heat = heat.register(true)
        assertEquals(HeatLevel.OVERHEAT, heat.level)

        // Четвёртый и последующие быстрые ответы не двигают счётчик дальше.
        heat = heat.register(true)
        assertEquals(HeatLevel.OVERHEAT, heat.level)
        assertEquals(HeatState(4), heat)
    }

    @Test
    fun `slow answer resets heat completely`() {
        val hot = HeatState(3)
        assertEquals(HeatLevel.CRITICAL, hot.level)
        val cooled = hot.register(false)
        assertEquals(HeatState.CALM, cooled)
        assertEquals(HeatLevel.NONE, cooled.level)
    }

    @Test
    fun `heat multipliers match the displayed labels`() {
        assertEquals(1.0, HeatLevel.NONE.multiplier, 1e-9)
        assertEquals(1.1, HeatLevel.WARM.multiplier, 1e-9)
        assertEquals(1.35, HeatLevel.CRITICAL.multiplier, 1e-9)
        assertEquals(0.8, HeatLevel.OVERHEAT.multiplier, 1e-9)
    }

    // ---- удар, блок и приём ----

    @Test
    fun `neutral tactical strike reproduces the base damage formula`() {
        val base = computeDamage(Difficulty.MEDIUM, 15000L)
        val tactical = resolveStrike(
            difficulty = Difficulty.MEDIUM,
            elapsedMs = 15000L,
            action = StrikeAction.STRIKE,
            intent = EnemyIntent.NORMAL,
            heat = HeatState.CALM
        )
        assertEquals(base.total, tactical.damage)
        assertEquals(base.breakdownText, tactical.breakdownText)
    }

    @Test
    fun `guard deals no damage and cancels the enemy strike`() {
        val resolution = resolveStrike(
            difficulty = Difficulty.MEDIUM,
            elapsedMs = 15000L,
            action = StrikeAction.GUARD,
            intent = EnemyIntent.HEAVY,
            heat = HeatState.CALM
        )
        assertEquals(0, resolution.damage)
        assertTrue(resolution.guarded)
        assertFalse(resolution.finisher)
        assertEquals(0, counterDamage(EnemyIntent.HEAVY, StrikeAction.GUARD))
        assertEquals(0, counterDamage(EnemyIntent.FINISH, StrikeAction.GUARD))
        assertEquals(2, counterDamage(EnemyIntent.HEAVY, StrikeAction.STRIKE))
        assertEquals(2, counterDamage(EnemyIntent.FINISH, StrikeAction.FINISHER))
        assertEquals(1, counterDamage(EnemyIntent.NORMAL, StrikeAction.STRIKE))
    }

    @Test
    fun `finisher costs two charges and hits harder than a plain strike`() {
        val plain = resolveStrike(
            Difficulty.MEDIUM, 15000L, StrikeAction.STRIKE, EnemyIntent.NORMAL, HeatState.CALM
        )
        val finisher = resolveStrike(
            Difficulty.MEDIUM, 15000L, StrikeAction.FINISHER, EnemyIntent.NORMAL, HeatState.CALM
        )
        assertTrue(finisher.damage > plain.damage)
        assertTrue(finisher.finisher)
        assertFalse(plain.finisher)
        assertEquals(2, comboCost(StrikeAction.FINISHER))
        assertEquals(0, comboCost(StrikeAction.STRIKE))
        assertEquals(0, comboCost(StrikeAction.GUARD))
    }

    @Test
    fun `open enemy takes more from a finisher`() {
        val closedTarget = resolveStrike(
            Difficulty.MEDIUM, 15000L, StrikeAction.FINISHER, EnemyIntent.NORMAL, HeatState.CALM
        )
        val openTarget = resolveStrike(
            Difficulty.MEDIUM, 15000L, StrikeAction.FINISHER, EnemyIntent.FINISH, HeatState.CALM
        )
        assertTrue(openTarget.damage > closedTarget.damage)
    }

    @Test
    fun `guarded enemy takes reduced damage from a plain strike`() {
        val open = resolveStrike(
            Difficulty.MEDIUM, 15000L, StrikeAction.STRIKE, EnemyIntent.NORMAL, HeatState.CALM
        )
        val closed = resolveStrike(
            Difficulty.MEDIUM, 15000L, StrikeAction.STRIKE, EnemyIntent.GUARDED, HeatState.CALM
        )
        assertTrue(closed.damage < open.damage)
        assertEquals(EnemyIntent.GUARDED, closed.intent)
    }

    @Test
    fun `overheat lowers the strike below a calm one`() {
        val calm = resolveStrike(
            Difficulty.MEDIUM, 15000L, StrikeAction.STRIKE, EnemyIntent.NORMAL, HeatState.CALM
        )
        val overheated = resolveStrike(
            Difficulty.MEDIUM, 15000L, StrikeAction.STRIKE, EnemyIntent.NORMAL, HeatState(4)
        )
        assertTrue(overheated.damage < calm.damage)
        assertEquals(HeatLevel.OVERHEAT, overheated.heatBefore)
        assertEquals(HeatLevel.OVERHEAT, overheated.heatAfter.level)
    }

    @Test
    fun `critical heat is flagged for the screen`() {
        val resolution = resolveStrike(
            Difficulty.MEDIUM, 15000L, StrikeAction.STRIKE, EnemyIntent.NORMAL, HeatState(3)
        )
        assertTrue(resolution.critical)
        assertEquals(HeatLevel.CRITICAL, resolution.heatBefore)
    }

    @Test
    fun `breakdown text stays numeric for plain strikes`() {
        val resolution = resolveStrike(
            Difficulty.EASY, 8000L, StrikeAction.STRIKE, EnemyIntent.NORMAL, HeatState.CALM
        )
        assertEquals("12 x 1 x 1 = 12", resolution.breakdownText)
    }

    // ---- телеграф врага ----

    @Test
    fun `first turn always opens with a normal swing`() {
        assertEquals(EnemyIntent.NORMAL, rollIntent(Random(1), turn = 0, isBoss = true))
        assertEquals(EnemyIntent.NORMAL, rollIntent(Random(2), turn = -3, isBoss = false))
    }

    @Test
    fun `roll is deterministic for the same seed`() {
        val first = (1..20).map { i -> rollIntent(Random(i.toLong()), i, isBoss = false) }
        val second = (1..20).map { i -> rollIntent(Random(i.toLong()), i, isBoss = false) }
        assertEquals(first, second)
    }

    @Test
    fun `heavy blow never follows a heavy blow`() {
        repeat(500) { i ->
            val picked = rollIntent(
                rng = Random(i.toLong() * 31 + 7),
                turn = i + 1,
                isBoss = true,
                previous = EnemyIntent.HEAVY
            )
            assertNotEquals(EnemyIntent.HEAVY, picked)
        }
    }

    @Test
    fun `intent ids round-trip through the saved value`() {
        for (intent in EnemyIntent.entries) {
            assertEquals(intent, EnemyIntent.byId(intent.id))
        }
        assertEquals(EnemyIntent.NORMAL, EnemyIntent.byId(null))
        assertEquals(EnemyIntent.NORMAL, EnemyIntent.byId("unknown"))
        for (heat in HeatLevel.entries) {
            assertEquals(heat, HeatLevel.byId(heat.id))
        }
        assertEquals(HeatLevel.NONE, HeatLevel.byId(null))
    }

    // ---- боевое состояние ----

    @Test
    fun `finisher is unavailable without charges`() {
        val battle = TacticalBattleState(
            maxLives = 3,
            monsterHp = 200,
            difficulty = Difficulty.MEDIUM,
            rng = Random(5)
        )
        assertFalse(battle.canFinish)
        assertNull(battle.strike(15000L, StrikeAction.FINISHER))
        assertEquals(200, battle.monsterHp)
        assertEquals(0, battle.turn)
    }

    @Test
    fun `every correct answer grants a charge and two charges open the finisher`() {
        val battle = TacticalBattleState(
            maxLives = 3,
            monsterHp = 400,
            difficulty = Difficulty.MEDIUM,
            rng = Random(5)
        )
        battle.strike(15000L, StrikeAction.STRIKE)
        assertEquals(1, battle.combo)
        assertFalse(battle.canFinish)

        battle.strike(15000L, StrikeAction.STRIKE)
        assertEquals(2, battle.combo)
        assertTrue(battle.canFinish)

        val before = battle.monsterHp
        val resolution = battle.strike(15000L, StrikeAction.FINISHER)
        assertNotNull(resolution)
        assertEquals(1, battle.combo)
        assertTrue(battle.monsterHp < before)
    }

    @Test
    fun `guard keeps lives intact and still grants a charge`() {
        val battle = TacticalBattleState(
            maxLives = 3,
            monsterHp = 200,
            difficulty = Difficulty.MEDIUM,
            rng = Random(5)
        )
        val livesBefore = battle.lives
        val hpBefore = battle.monsterHp
        val resolution = battle.strike(15000L, StrikeAction.GUARD)
        assertNotNull(resolution)
        assertEquals(0, resolution!!.damage)
        assertEquals(livesBefore, battle.lives)
        assertEquals(hpBefore, battle.monsterHp)
        assertEquals(1, battle.combo)
    }

    @Test
    fun `wrong answer takes hearts according to the telegraph`() {
        val battle = TacticalBattleState(
            maxLives = 3,
            monsterHp = 200,
            difficulty = Difficulty.MEDIUM,
            rng = Random(5)
        )
        assertEquals(EnemyIntent.NORMAL, battle.intent)
        assertEquals(1, battle.answerWrong(StrikeAction.STRIKE))
        assertEquals(2, battle.lives)
        assertEquals(0, battle.combo)
    }

    @Test
    fun `wrong answer on guard never costs a life`() {
        val battle = TacticalBattleState(
            maxLives = 3,
            monsterHp = 200,
            difficulty = Difficulty.MEDIUM,
            rng = Random(5)
        )
        repeat(6) {
            val livesBefore = battle.lives
            assertEquals(0, battle.answerWrong(StrikeAction.GUARD))
            assertEquals(livesBefore, battle.lives)
        }
        assertFalse(battle.isRunOver)
    }

    @Test
    fun `four quick answers overheat the battle and a slow one cools it`() {
        val battle = TacticalBattleState(
            maxLives = 5,
            monsterHp = 5000,
            difficulty = Difficulty.MEDIUM,
            rng = Random(11)
        )
        // MEDIUM норм 15 с, ответ за 5 с даёт скорость 3.0 — это быстрый ответ.
        repeat(4) { battle.strike(5000L, StrikeAction.STRIKE) }
        assertEquals(HeatLevel.OVERHEAT, battle.heat.level)

        battle.strike(20000L, StrikeAction.STRIKE)
        assertEquals(HeatLevel.NONE, battle.heat.level)
    }

    @Test
    fun `battle ends when the monster dies or the hero runs out of lives`() {
        val battle = TacticalBattleState(
            maxLives = 1,
            monsterHp = 400,
            difficulty = Difficulty.MEDIUM,
            rng = Random(3)
        )
        battle.answerWrong(StrikeAction.STRIKE)
        assertTrue(battle.isRunOver)
        assertEquals(0, battle.lives)

        val slaying = TacticalBattleState(
            maxLives = 3,
            monsterHp = 1,
            difficulty = Difficulty.MEDIUM,
            rng = Random(3)
        )
        slaying.strike(15000L, StrikeAction.STRIKE)
        assertTrue(slaying.isEnemyDead)
        assertEquals(0, slaying.monsterHp)
    }
}
