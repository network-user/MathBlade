package com.mathblade.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** The config-built world must match the hard-coded :core tables. */
class CoreConfigWorldTest {

    private fun configWorld(): List<RegionDef> =
        worldFromConfig(GameConfig.parseWorld(GameConfig.defaultWorldConfigJson())!!)

    @Test
    fun `config world mirrors the hard coded regions`() {
        val built = configWorld()
        assertEquals(World.regions.size, built.size)
        for (expected in World.regions) {
            val actual = built.first { it.id == expected.id }
            assertEquals(expected.nameId, actual.nameId)
            assertEquals(expected.difficulty, actual.difficulty)
            assertEquals(expected.monsters.map { it.id }, actual.monsters.map { it.id })
            assertEquals(expected.boss.id, actual.boss.id)
            assertEquals(expected.boss.hp, actual.boss.hp)
            assertEquals(expected.boss.goldReward, actual.boss.goldReward)
            assertEquals(expected.boss.xpReward, actual.boss.xpReward)
            assertEquals(expected.boss.phases, actual.boss.phases)
        }
        val slime = built.first { it.id == 1 }.monsters.first { it.id == "slime_add" }
        assertEquals(60, slime.hp)
        assertEquals(25, slime.goldReward)
        assertEquals(25, slime.xpReward)
    }

    @Test
    fun `config built battle accepts the config monsters`() {
        // Smoke: a BattleState built from a config monster behaves like
        // the code-built one (same hp, same damage on the same answer).
        val cfgMonster = configWorld().first { it.id == 1 }
            .monsters.first { it.id == "slime_add" }
        val codeMonster = World.monsterById("slime_add")!!
        val a = BattleState(maxLives = 3, monsterHp = cfgMonster.hp, difficulty = Difficulty.EASY)
        val b = BattleState(maxLives = 3, monsterHp = codeMonster.hp, difficulty = Difficulty.EASY)
        val problem = ProblemGenerator.generate(Difficulty.EASY, Operation.ADD, kotlin.random.Random(7))
        a.answerCorrect(problem, 8000L)
        b.answerCorrect(problem, 8000L)
        assertEquals(b.monsterHp, a.monsterHp)
    }

    @Test
    fun `boss phases from config match the code plan`() {
        val config = GameConfig.parseWorld(GameConfig.defaultWorldConfigJson())!!
        for (bossId in listOf("ancient_slime", "caravan_master", "remainder_keeper", "chronicler", "archchancellor")) {
            val fromCode = World.bossPhases(bossId)
            val fromConfig = bossPhasesFromConfig(bossId, config)
            assertNotNull(fromConfig)
            assertEquals(fromCode.size, fromConfig!!.size)
            for (i in fromCode.indices) {
                assertEquals(fromCode[i].operation, fromConfig[i].operation)
                assertEquals(fromCode[i].difficulty, fromConfig[i].difficulty)
            }
        }
        // The archchancellor keeps his mixed all-schools pools.
        val mixed = bossPhasesFromConfig("archchancellor", config)!!
        assertEquals(ALL_OPERATIONS, mixed[0].mixedOperations)
        // A boss absent from the config returns null (caller falls back).
        assertNull(bossPhasesFromConfig("unknown_boss", config))
    }
}
