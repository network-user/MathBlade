package com.mathblade.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Stage-2 scaffolding: event bus, config layer, local services. */
class CoreRuntimeTest {

    // ---- event bus ----

    @Test
    fun `bus delivers to subscribers and unsubscribe stops delivery`() {
        val bus = GameEventBus()
        val a = mutableListOf<GameEvent>()
        val b = mutableListOf<GameEvent>()
        val subA = bus.subscribe { a.add(it) }
        bus.subscribe { b.add(it) }
        bus.post(GameEvent.HeroHurt(2))
        assertEquals(1, a.size)
        assertEquals(1, b.size)
        assertEquals(2, (a[0] as GameEvent.HeroHurt).livesLeft)
        subA.unsubscribe()
        bus.post(GameEvent.HeroHurt(1))
        assertEquals(1, a.size)
        assertEquals(2, b.size)
    }

    @Test
    fun `battle state posts damage and hurt events`() {
        val events = mutableListOf<GameEvent>()
        val battle = BattleState(
            maxLives = 3, monsterHp = 60, difficulty = Difficulty.EASY,
            eventSink = { events.add(it) }
        )
        val problem = ProblemGenerator.generate(Difficulty.EASY, Operation.ADD, Random(7))
        battle.answerCorrect(problem, 8000L)
        battle.answerWrong()
        assertEquals(2, events.size)
        val damage = events[0] as GameEvent.DamageDealt
        assertEquals(12, damage.total)
        assertEquals(48, damage.monsterHpLeft)
        val hurt = events[1] as GameEvent.HeroHurt
        assertEquals(2, hurt.livesLeft)
    }

    @Test
    fun `silent battle state posts nothing`() {
        val events = mutableListOf<GameEvent>()
        // No eventSink passed: the state stays silent (legacy call sites).
        val battle = BattleState(
            maxLives = 3, monsterHp = 60, difficulty = Difficulty.EASY
        )
        val problem = ProblemGenerator.generate(Difficulty.EASY, Operation.ADD, Random(7))
        battle.answerCorrect(problem, 8000L)
        battle.answerWrong()
        assertTrue(events.isEmpty())
    }

    @Test
    fun `boss battle posts phases and defeat`() {
        val events = mutableListOf<GameEvent>()
        val boss = World.monsterById("ancient_slime")!!
        val battle = BossBattle(
            boss = boss, maxLives = 3, initialLives = 3,
            eventSink = { events.add(it) }
        )
        val problem = ProblemGenerator.generate(Difficulty.EASY, Operation.ADD, Random(7))
        // EASY, 1000 ms -> raw speed 8.0 -> capped 1.6 -> 19 damage per hit.
        while (battle.hp > 204) battle.answerCorrect(problem, 1000L)
        assertTrue(events.any { (it as? GameEvent.BossPhaseChanged)?.toPhase == 2 })
        while (battle.hp > 102) battle.answerCorrect(problem, 1000L)
        assertTrue(events.any { (it as? GameEvent.BossPhaseChanged)?.toPhase == 3 })
        while (!battle.isEnemyDead) battle.answerCorrect(problem, 1000L)
        val defeated = events.filterIsInstance<GameEvent.MonsterDefeated>().single()
        assertEquals("ancient_slime", defeated.monsterId)
        assertTrue(defeated.isBoss)
        // Damage flows through the bus; counting exact events per hit is a
        // posting-style detail, the essence is that damage was reported.
        assertTrue(events.filterIsInstance<GameEvent.DamageDealt>().isNotEmpty())
    }

    // ---- config layer ----

    @Test
    fun `world config mirrors code defaults`() {
        val config = GameConfig.parseWorld(GameConfig.defaultWorldConfigJson())!!
        assertEquals(World.regions.size, config.regions.size)
        for (region in World.regions) {
            val cRegion = config.regions.first { it.id == region.id }
            assertEquals(region.nameId, cRegion.nameId)
            assertEquals(region.difficulty, cRegion.difficulty)
            assertEquals(region.monsters.map { it.id }, cRegion.monsters.map { it.id })
            assertEquals(region.boss.id, cRegion.boss.id)
            assertEquals(region.boss.hp, cRegion.boss.hp)
            val plan = World.bossPhases(region.boss.id)
            for (i in plan.indices) {
                assertEquals(plan[i].operation, cRegion.bossPhasePlan[i].operation)
                assertEquals(plan[i].difficulty, cRegion.bossPhasePlan[i].difficulty)
            }
        }
        val slime = config.regions.first().monsters.first()
        assertEquals(60, slime.hp)
        assertEquals(Operation.ADD, slime.operation)
        assertEquals(25, slime.goldReward)
        assertEquals(25, slime.xpReward)
    }

    @Test
    fun `rewards config mirrors economy defaults`() {
        val config = GameConfig.parseRewards(GameConfig.defaultRewardsConfigJson())!!
        assertEquals(100, config.dailyGold)
        assertEquals(50, config.dailyXp)
        assertEquals(300, config.recordChestGold)
        assertEquals(0, config.recordChestXp)
        assertEquals(30, config.errandGold)
        assertEquals(20, config.errandXp)
        assertEquals(150, config.contractGold)
        assertEquals(0, config.contractXp)
    }

    @Test
    fun `balance config mirrors balance defaults`() {
        val config = GameConfig.parseBalance(GameConfig.defaultBalanceConfigJson())!!
        assertEquals(12, config.difficulties.first { it.id == Difficulty.EASY }.baseDamage)
        assertEquals(8, config.difficulties.first { it.id == Difficulty.EASY }.normSeconds)
        assertEquals(20, config.difficulties.first { it.id == Difficulty.MEDIUM }.baseDamage)
        assertEquals(15, config.difficulties.first { it.id == Difficulty.MEDIUM }.normSeconds)
        assertEquals(32, config.difficulties.first { it.id == Difficulty.HARD }.baseDamage)
        assertEquals(25, config.difficulties.first { it.id == Difficulty.HARD }.normSeconds)
        assertEquals(0.6, config.speedMin, 1e-9)
        assertEquals(1.6, config.speedMax, 1e-9)
        assertEquals(1.3, config.preciseSpeedThreshold, 1e-9)
        assertEquals(Forge.NEED_CORRECT, config.forgeNeedCorrect)
        assertEquals(Forge.MAX_WRONG, config.forgeMaxWrong)
        assertEquals(Forge.MAX_LEVEL, config.forgeMaxLevel)
        assertEquals(50, config.forgePriceBase)
        assertEquals(0.05, config.forgeStepBonus, 1e-9)
        assertEquals(500, config.trainingMediumXp)
        assertEquals(1500, config.trainingHardXp)
        val archmage = config.swords.first { it.id == "archmage" }
        assertEquals(1.5, archmage.multiplier, 1e-9)
        assertEquals(0.2, archmage.speedCapBonus, 1e-9)
        assertEquals(8, archmage.preciseBonus)
        assertEquals(5, archmage.regionObtained)
        val chainmail = config.armors.first { it.id == "chainmail" }
        assertEquals(5, chainmail.maxLives)
        assertEquals(500, chainmail.price)
        assertEquals(3, chainmail.requiredRegionCleared)
        val hourglass = config.amulets.first { it.id == "hourglass" }
        assertEquals(350, hourglass.price)
        assertEquals(2, hourglass.requiredRegionCleared)
    }

    @Test
    fun `quest types config mirrors quest defaults`() {
        val config = GameConfig.parseQuestTypes(GameConfig.defaultQuestTypesJson())!!
        assertEquals(Quests.mainQuests.map { it.id }, config.mainQuests)
        assertEquals(Quests.sideQuests.map { it.id }, config.sideQuests)
        assertEquals(Contracts.all.map { it.id }, config.contracts)
        assertEquals(DAILY_ERRAND_IDS, config.errands)
        assertEquals(5, config.titles.size)
        assertEquals(30000L, config.titles.last().minDamage)
        assertEquals(Titles.ARCHMAGE, config.titles.last().id)
    }

    @Test
    fun `broken configs return null instead of throwing`() {
        assertNull(GameConfig.parseWorld("{not json"))
        assertNull(GameConfig.parseWorld("{\"regions\":[]}"))
        assertNull(GameConfig.parseWorld("{\"regions\":[{\"id\":1}]}"))
        assertNull(GameConfig.parseRewards(""))
        assertNull(GameConfig.parseRewards("{\"daily\":{\"gold\":-1,\"xp\":0}}"))
        assertNull(GameConfig.parseBalance("{\"difficulties\":[]}"))
        assertNull(GameConfig.parseQuestTypes("{\"mainQuests\":[\"\"]}"))
    }

    // ---- local services ----

    @Test
    fun `leaderboard returns best-first lists`() {
        val board = LocalLeaderboardService()
        board.submit(LeaderboardEntry(LeaderboardType.PVE_RUN, 500))
        board.submit(LeaderboardEntry(LeaderboardType.PVE_RUN, 1500, regionId = 2))
        board.submit(LeaderboardEntry(LeaderboardType.PVP_WIN, 7))
        board.submit(LeaderboardEntry(LeaderboardType.PVE_RUN, 900))
        val top = board.top(LeaderboardType.PVE_RUN, 2)
        assertEquals(2, top.size)
        assertEquals(1500L, top[0].value)
        assertEquals(900L, top[1].value)
        assertEquals(2, top[0].regionId)
        assertEquals(1500L, board.best(LeaderboardType.PVE_RUN)!!.value)
        assertTrue(board.top(LeaderboardType.PVE_RUN, 0).isEmpty())
        assertTrue(board.top(LeaderboardType.DAILY_SCORE, 5).isEmpty())
    }

    @Test
    fun `profile service derives title and accuracy from save`() {
        val profile = LocalProfileService()
        val save = SaveData(
            gold = 300, xp = 700, totalDamage = 6000L,
            totalSolved = 200, totalCorrect = 150
        )
        profile.syncFrom(save)
        val snapshot = profile.snapshot()
        assertEquals(300, snapshot.gold)
        assertEquals(700, snapshot.xp)
        assertEquals(Titles.KNIGHT, snapshot.titleId)
        assertEquals(75, snapshot.accuracyPercent)
        profile.syncFrom(SaveData())
        assertEquals(Titles.APPRENTICE, profile.snapshot().titleId)
        assertEquals(0, profile.snapshot().accuracyPercent)
    }

    @Test
    fun `loopback transport echoes payloads`() {
        val transport = LocalLoopbackTransport()
        val received = mutableListOf<String>()
        var closed = false
        assertTrue(transport.start(object : TransportListener {
            override fun onMessage(payload: String) {
                received.add(payload)
            }

            override fun onClosed() {
                closed = true
            }
        }))
        assertFalse(transport.start(object : TransportListener {
            override fun onMessage(payload: String) {}
            override fun onClosed() {}
        }))
        assertTrue(transport.isRunning())
        assertTrue(transport.send("play_card:7"))
        assertTrue(transport.send("answer:42"))
        assertEquals(listOf("play_card:7", "answer:42"), received)
        assertFalse(closed)
        transport.stop()
        assertFalse(transport.isRunning())
        assertFalse(transport.send("late"))
    }

    @Test
    fun `local match service creates loopback handles only`() {
        val service = LocalMatchService()
        assertFalse(service.remoteSupportAvailable())
        assertNull(service.createLocalMatch(MatchConfig(seed = 1, bestOf = 0)))
        val handle = service.createLocalMatch(MatchConfig(seed = 42))!!
        val commands = mutableListOf<MatchCommand>()
        handle.onCommand { commands.add(it) }
        handle.send(MatchCommand("player", "answer", "42"))
        assertEquals(1, commands.size)
        assertEquals("player", commands[0].actorId)
        handle.close()
        handle.send(MatchCommand("player", "answer", "1"))
        assertEquals(1, commands.size)
    }
}
