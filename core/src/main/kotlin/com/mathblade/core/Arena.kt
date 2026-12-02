package com.mathblade.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * PvP arena engine: two lanes, princess + king towers per side, mana,
 * an 8-card deck with a 4-card cycling hand, units / spells / buildings,
 * play-by-math (fast correct = empowered, correct = base, wrong =
 * weakened), combo streaks (2+ fast correct in a row add a damage bonus,
 * both for the player and for the fair bot), a fair bot with profiles,
 * and a fully serializable match state (groundwork for the online stage).
 *
 * Field coordinates: p in 0..1 along a lane; p = 0 is the PLAYER end
 * (king at 0.04, princess at 0.28), p = 1 is the BOT end (0.72, 0.96).
 * Units move toward the enemy end and stop in range of their target.
 */

enum class ArenaLane { TOP, BOTTOM }
enum class ArenaSide { PLAYER, BOT }
enum class ArenaCardKind { UNIT, SPELL, BUILDING }

data class ArenaCardDef(
    val id: String,
    val nameId: String,
    val kind: ArenaCardKind,
    val operation: Operation,
    val manaCost: Int,
    val normSeconds: Int,
    val problemDifficulty: Difficulty,
    val hp: Int,
    val dps: Int,
    val speed: Double,
    val range: Double,
    val aoe: Boolean,
    val heals: Boolean,
    val summonDelayMs: Long,
    val spellPower: Int,
    val unlockRegion: Int
)

object ArenaCatalog {

    val cards: List<ArenaCardDef> = listOf(
        ArenaCardDef("sprinter", "arena_card_sprinter", ArenaCardKind.UNIT, Operation.ADD, 2, 4,
            Difficulty.EASY, 140, 30, 0.20, 0.05, false, false, 500, 0, 0),
        ArenaCardDef("recruit", "arena_card_recruit", ArenaCardKind.UNIT, Operation.ADD, 3, 5,
            Difficulty.EASY, 260, 40, 0.12, 0.06, false, false, 800, 0, 0),
        ArenaCardDef("marksman", "arena_card_marksman", ArenaCardKind.UNIT, Operation.SUB, 4, 6,
            Difficulty.MEDIUM, 170, 55, 0.10, 0.16, false, false, 900, 0, 1),
        ArenaCardDef("squire", "arena_card_squire", ArenaCardKind.UNIT, Operation.MUL, 6, 7,
            Difficulty.MEDIUM, 900, 65, 0.07, 0.06, false, false, 1200, 0, 2),
        ArenaCardDef("priest", "arena_card_priest", ArenaCardKind.UNIT, Operation.PERCENT, 5, 7,
            Difficulty.MEDIUM, 240, 26, 0.09, 0.14, false, true, 1000, 0, 3),
        ArenaCardDef("bomber", "arena_card_bomber", ArenaCardKind.UNIT, Operation.COMBO, 5, 8,
            Difficulty.MEDIUM, 300, 50, 0.09, 0.08, true, false, 1000, 0, 3),
        ArenaCardDef("archmage", "arena_card_archmage", ArenaCardKind.UNIT, Operation.POWER, 8, 9,
            Difficulty.HARD, 420, 130, 0.08, 0.14, false, false, 1400, 0, 4),
        ArenaCardDef("barricade", "arena_card_barricade", ArenaCardKind.BUILDING, Operation.POWER, 4, 7,
            Difficulty.MEDIUM, 600, 0, 0.0, 0.10, false, false, 1000, 0, 2),
        ArenaCardDef("fireball", "arena_card_fireball", ArenaCardKind.SPELL, Operation.MUL, 5, 7,
            Difficulty.MEDIUM, 0, 0, 0.0, 0.0, false, false, 0, 240, 1),
        ArenaCardDef("frost", "arena_card_frost", ArenaCardKind.SPELL, Operation.SUB, 3, 5,
            Difficulty.EASY, 0, 0, 0.0, 0.0, false, false, 0, 0, 2),
        ArenaCardDef("shield", "arena_card_shield", ArenaCardKind.SPELL, Operation.REMAINDER, 4, 7,
            Difficulty.MEDIUM, 0, 0, 0.0, 0.0, false, false, 0, 300, 3),
        ArenaCardDef("repair", "arena_card_repair", ArenaCardKind.SPELL, Operation.SQRT, 4, 7,
            Difficulty.HARD, 0, 0, 0.0, 0.0, false, false, 0, 260, 4)
    )

    fun cardById(id: String): ArenaCardDef? = cards.find { it.id == id }

    fun unlocked(card: ArenaCardDef, unlockedRegion: Int): Boolean =
        card.unlockRegion <= unlockedRegion

    fun unlockedCards(unlockedRegion: Int): List<ArenaCardDef> =
        cards.filter { unlocked(it, unlockedRegion) }

    val DEFAULT_DECK: List<String> = listOf(
        "sprinter", "recruit", "marksman", "fireball", "frost", "squire", "bomber", "shield"
    )
}

// ---- bot profiles ----

data class ArenaBotDef(
    val id: String,
    val nameId: String,
    val baseRating: Int,
    val mathAccuracy: Double,
    val reactionMs: Long,
    val aggression: Double,
    val deck: List<String>
)

object ArenaBots {
    val bots: List<ArenaBotDef> = listOf(
        ArenaBotDef("bot_recruit", "arena_bot_recruit", 800,
            0.50, 3500, 0.30, listOf("sprinter", "recruit", "marksman", "frost", "recruit", "marksman", "sprinter", "frost")),
        ArenaBotDef("bot_apprentice", "arena_bot_apprentice", 950,
            0.60, 2800, 0.40, listOf("sprinter", "recruit", "marksman", "fireball", "frost", "recruit", "marksman", "frost")),
        ArenaBotDef("bot_caravan", "arena_bot_caravan", 1100,
            0.70, 2200, 0.50, listOf("sprinter", "recruit", "marksman", "fireball", "squire", "frost", "marksman", "fireball")),
        ArenaBotDef("bot_keeper", "arena_bot_keeper", 1250,
            0.80, 1800, 0.65, listOf("recruit", "marksman", "fireball", "squire", "barricade", "frost", "marksman", "fireball")),
        ArenaBotDef("bot_chronicler", "arena_bot_chronicler", 1400,
            0.90, 1400, 0.80, listOf("marksman", "fireball", "squire", "bomber", "repair", "marksman", "bomber", "fireball")),
        ArenaBotDef("bot_archchancellor", "arena_bot_archchancellor", 1600,
            0.95, 1000, 0.90, listOf("marksman", "fireball", "squire", "bomber", "archmage", "repair", "marksman", "archmage"))
    )

    fun byId(id: String): ArenaBotDef? = bots.find { it.id == id }
}

/** Elo-style rating: K = 24, 400-point logistic expectation. */
object ArenaRating {
    const val K: Int = 24
    const val START_RATING: Int = 1000

    fun expected(player: Int, opponent: Int): Double =
        1.0 / (1.0 + 10.0.pow((opponent - player) / 400.0))

    /** score: 1.0 win, 0.5 draw, 0.0 loss. */
    fun delta(playerRating: Int, opponentRating: Int, score: Double): Int =
        (K * (score - expected(playerRating, opponentRating))).roundToInt()
}

// ---- runtime entities ----

class LiveUnit(
    val uid: Long,
    val side: ArenaSide,
    val lane: ArenaLane,
    val cardId: String,
    var hp: Int,
    val maxHp: Int,
    val dps: Int,
    val speed: Double,
    val range: Double,
    val aoe: Boolean,
    val heals: Boolean,
    var p: Double,
    var slowUntilMs: Long,
    var charged: Boolean,
    var dpsRemainder: Long = 0L
)

class LiveTower(
    val uid: Long,
    val side: ArenaSide,
    val lane: ArenaLane?,
    val isKing: Boolean,
    var hp: Int,
    val maxHp: Int,
    val dps: Int,
    val range: Double,
    var shieldHp: Int,
    var destroyed: Boolean,
    var dpsRemainder: Long = 0L
)

internal data class DpsStep(val damage: Int, val remainder: Long)

/** Preserves fractional DPS across simulation steps instead of rounding each frame. */
internal fun nextDpsStep(dps: Int, dtMs: Long, remainder: Long): DpsStep {
    require(dps >= 0 && dtMs >= 0 && remainder in 0L..999L)
    val scaledDamage = remainder + dps.toLong() * dtMs
    return DpsStep((scaledDamage / 1000L).toInt(), scaledDamage % 1000L)
}

class SummonPlan(
    val atMs: Long,
    val side: ArenaSide,
    val lane: ArenaLane,
    val cardId: String,
    val hpMultiplier: Double,
    val dpsMultiplier: Double,
    val charged: Boolean
)

enum class ArenaEventKind { UNIT_SPAWNED, UNIT_DIED, TOWER_DESTROYED, SPELL_CAST, MATCH_END }

data class ArenaEvent(
    val kind: ArenaEventKind,
    val side: ArenaSide? = null,
    val lane: ArenaLane? = null,
    val cardId: String? = null,
    val towerIndex: Int = -1
)

data class MatchResult(
    val playerWon: Boolean?,
    val reason: String,
    val elapsedMs: Long
)

data class ArenaSnapshot(
    val elapsedMs: Long,
    val timeLimitMs: Long,
    val manaPlayer: Double,
    val manaBot: Double,
    val hand: List<String>,
    val botHand: List<String>,
    val selectedHandIndex: Int?,
    val selectedLane: ArenaLane?,
    val problem: MathProblem?,
    val units: List<UnitView>,
    val towers: List<TowerView>,
    val events: List<ArenaEvent>,
    val comboPlayer: Int = 0,
    val comboBot: Int = 0,
    val result: MatchResult?
) {
    data class UnitView(
        val uid: Long,
        val side: ArenaSide,
        val lane: ArenaLane,
        val cardId: String,
        val hp: Int,
        val maxHp: Int,
        val p: Double,
        val slow: Boolean,
        val charged: Boolean
    )

    data class TowerView(
        val uid: Long,
        val side: ArenaSide,
        val lane: ArenaLane?,
        val isKing: Boolean,
        val hp: Int,
        val maxHp: Int,
        val shieldHp: Int,
        val destroyed: Boolean
    )
}

data class PendingDeploy(
    val handIndex: Int,
    val lane: ArenaLane,
    val problem: MathProblem
)

/**
 * One arena match. All mutable state is advanced by [advance]; commands
 * are player inputs. Serializable via [serializeArenaState] for the
 * online stage (lockstep replays need seed, hands, unit/tower states and
 * both combo streaks).
 */
class ArenaMatch(
    val seed: Long,
    val botProfileId: String,
    playerDeck: List<String>,
    val playerRating: Int,
    val botRating: Int
) {
    private val bot: ArenaBotDef = ArenaBots.byId(botProfileId) ?: ArenaBots.bots.first()
    private val playerDeckList: List<String> =
        playerDeck.take(8).ifEmpty { ArenaCatalog.DEFAULT_DECK }

    private var randomCounter = 0
    private var uidCounter = 0L
    private fun nextRandom(): Random = Random(seed + (randomCounter++))
    private fun nextUid(): Long = uidCounter++

    var elapsedMs: Long = 0L
        private set
    val timeLimitMs: Long = 180_000L
    private val manaRegenPerSec: Double = 1.0 / 2.8

    private var manaPlayer: Double = 5.0
    private var manaBot: Double = 5.0

    private val deck: MutableList<String> = playerDeckList.shuffled(Random(seed)).toMutableList()
    private val hand: MutableList<String> = deck.take(4).toMutableList()
    private var nextCardIndex: Int = 4

    private val botDeck: MutableList<String> = bot.deck.take(8).toMutableList()
    private val botHand: MutableList<String> = botDeck.take(4).toMutableList()
    private var botNextCardIndex: Int = 4

    private val units: MutableList<LiveUnit> = mutableListOf()
    private val towers: MutableList<LiveTower> = mutableListOf()
    private val summons: MutableList<SummonPlan> = mutableListOf()
    private val recentEvents: ArrayDeque<ArenaEvent> = ArrayDeque()

    private var pending: PendingDeploy? = null
    private var botThinkTimerMs: Long = bot.reactionMs

    /** Consecutive fast correct answers; >= 2 charges the next deploys. */
    private var playerComboStreak: Int = 0
    private var botComboStreak: Int = 0

    var result: MatchResult? = null
        private set

    init {
        buildTowers()
    }

    private fun buildTowers() {
        for (side in listOf(ArenaSide.PLAYER, ArenaSide.BOT)) {
            for (lane in listOf(ArenaLane.TOP, ArenaLane.BOTTOM)) {
                towers.add(LiveTower(nextUid(), side, lane, false, 800, 800, 55, 0.20, 0, false))
            }
            towers.add(LiveTower(nextUid(), side, null, true, 1400, 1400, 90, 0.20, 0, false))
        }
    }

    private fun princess(side: ArenaSide, lane: ArenaLane): LiveTower =
        towers.first { it.side == side && it.lane == lane && !it.isKing }

    private fun king(side: ArenaSide): LiveTower =
        towers.first { it.side == side && it.isKing }

    // ---- player commands ----

    fun selectCard(handIndex: Int, lane: ArenaLane): Boolean {
        if (result != null || pending != null) return false
        val cardId = hand.getOrNull(handIndex) ?: return false
        val card = ArenaCatalog.cardById(cardId) ?: return false
        if (manaPlayer < card.manaCost) return false
        pending = PendingDeploy(handIndex, lane, generateProblem(card))
        return true
    }

    fun pendingProblem(): PendingDeploy? = pending

    fun cancelPending() {
        pending = null
    }

    /**
     * Submits the answer for the pending deploy. Numbers are checked in
     * :core; a null / blank input cancels the pending without spending.
     */
    fun submitAnswer(answer: Int?, quotient: Int?, remainder: Int?, elapsedMs: Long): Boolean {
        val p = pending ?: return false
        if (result != null) return false
        val cardId = hand.getOrNull(p.handIndex) ?: return false
        val card = ArenaCatalog.cardById(cardId) ?: return false
        if (manaPlayer < card.manaCost) { pending = null; return false }
        val correct = if (p.problem.operation == Operation.REMAINDER) {
            if (quotient == null || remainder == null) { pending = null; return false }
            checkRemainderAnswer(p.problem, quotient, remainder)
        } else {
            if (answer == null) { pending = null; return false }
            checkAnswer(p.problem, answer)
        }
        val fast = correct && elapsedMs <= card.normSeconds * 1000L * 0.83
        manaPlayer -= card.manaCost
        var replaced = false
        for (attempt in 0 until deck.size) {
            val candidate = deck[(nextCardIndex + attempt) % deck.size]
            if (candidate !in hand) {
                hand[p.handIndex] = candidate
                nextCardIndex = (nextCardIndex + attempt + 1) % deck.size
                replaced = true
                break
            }
        }
        if (!replaced) {
            hand[p.handIndex] = deck[nextCardIndex]
            nextCardIndex = (nextCardIndex + 1) % deck.size
        }
        pending = null
        deploy(ArenaSide.PLAYER, card, p.lane, correct, fast)
        return true
    }

    // ---- deploy ----

    /**
     * Updates the side's combo streak and reports whether the deploy is
     * charged by it. Fast correct grows the streak, a wrong answer resets
     * it, a slow correct keeps it. Streak >= 2 empowers unit deploys.
     */
    private fun registerStreak(side: ArenaSide, correct: Boolean, fast: Boolean): Boolean {
        val current = if (side == ArenaSide.PLAYER) playerComboStreak else botComboStreak
        val next = when {
            fast -> current + 1
            correct -> current
            else -> 0
        }
        if (side == ArenaSide.PLAYER) {
            playerComboStreak = next
        } else {
            botComboStreak = next
        }
        return next >= 2
    }

    private fun deploy(side: ArenaSide, card: ArenaCardDef, lane: ArenaLane, correct: Boolean, fast: Boolean) {
        when (card.kind) {
            ArenaCardKind.SPELL -> {
                val mult = if (correct) 1.0 else 0.5
                castSpell(side, card, lane, mult)
            }
            else -> {
                val charged = registerStreak(side, correct, fast)
                val hpMult = when { fast -> 1.5; correct -> 1.0; else -> 0.6 }
                val dpsMult = when { fast -> 1.3; correct -> 1.0; else -> 0.6 } *
                    if (charged) 1.25 else 1.0
                val delay = when { fast -> 0L; correct -> card.summonDelayMs; else -> card.summonDelayMs + 1500L }
                summons.add(SummonPlan(elapsedMs + delay, side, lane, card.id, hpMult, dpsMult, charged))
            }
        }
    }

    private fun spawnUnit(plan: SummonPlan) {
        val card = ArenaCatalog.cardById(plan.cardId) ?: return
        val spawnP = if (plan.side == ArenaSide.PLAYER) 0.05 else 0.95
        units.add(
            LiveUnit(
                uid = nextUid(),
                side = plan.side,
                lane = plan.lane,
                cardId = card.id,
                hp = (card.hp * plan.hpMultiplier).roundToInt(),
                maxHp = (card.hp * plan.hpMultiplier).roundToInt(),
                dps = (card.dps * plan.dpsMultiplier).roundToInt(),
                speed = card.speed,
                range = card.range,
                aoe = card.aoe,
                heals = card.heals,
                p = spawnP,
                slowUntilMs = 0L,
                charged = plan.charged
            )
        )
        pushEvent(ArenaEvent(ArenaEventKind.UNIT_SPAWNED, plan.side, plan.lane, card.id))
    }

    private fun castSpell(side: ArenaSide, card: ArenaCardDef, lane: ArenaLane, powerMult: Double) {
        val enemy = if (side == ArenaSide.PLAYER) ArenaSide.BOT else ArenaSide.PLAYER
        when (card.id) {
            "fireball" -> {
                units.filter { it.side == enemy && it.lane == lane && it.hp > 0 }.forEach {
                    it.hp -= (card.spellPower * powerMult).roundToInt()
                }
                val target = princess(enemy, lane)
                if (!target.destroyed) {
                    applyTowerDamage(target, (card.spellPower * powerMult * 0.4).roundToInt())
                }
            }
            "frost" -> {
                units.filter { it.side == enemy && it.lane == lane && it.hp > 0 }
                    .forEach { it.slowUntilMs = elapsedMs + 5000L }
            }
            "shield" -> {
                val own = princess(side, lane)
                if (!own.destroyed) own.shieldHp += (card.spellPower * powerMult).roundToInt()
            }
            "repair" -> {
                val own = princess(side, lane)
                val target = if (own.destroyed) king(side) else own
                if (!target.destroyed) {
                    target.hp = min(target.maxHp, target.hp + (card.spellPower * powerMult).roundToInt())
                }
            }
        }
        pushEvent(ArenaEvent(ArenaEventKind.SPELL_CAST, side, lane, card.id))
    }

    // ---- simulation ----

    fun advance(dtMsRaw: Long) {
        if (result != null) return
        val dt = dtMsRaw.coerceIn(1L, 200L)
        elapsedMs += dt

        manaPlayer = (manaPlayer + manaRegenPerSec * dt / 1000.0).coerceIn(0.0, 10.0)
        manaBot = (manaBot + manaRegenPerSec * dt / 1000.0).coerceIn(0.0, 10.0)

        val due = summons.filter { it.atMs <= elapsedMs }
        if (due.isNotEmpty()) {
            summons.removeAll(due)
            due.forEach { spawnUnit(it) }
        }

        botThink(dt)
        simulateUnits(dt)
        simulateTowers(dt)
        cleanupDead()
        checkOutcome()
    }

    private fun botThink(dt: Long) {
        if (result != null) return
        botThinkTimerMs -= dt
        if (botThinkTimerMs > 0) return
        botThinkTimerMs = bot.reactionMs

        val affordable = botHand
            .mapNotNull { id -> ArenaCatalog.cardById(id)?.let { id to it } }
            .filter { it.second.manaCost <= manaBot }
        if (affordable.isEmpty()) return

        fun tryPlay(cardId: String, lane: ArenaLane): Boolean {
            val idx = botHand.indexOf(cardId)
            if (idx < 0) return false
            val card = ArenaCatalog.cardById(cardId) ?: return false
            if (manaBot < card.manaCost) return false
            manaBot -= card.manaCost
            var replaced = false
            for (attempt in 0 until botDeck.size) {
                val candidate = botDeck[(botNextCardIndex + attempt) % botDeck.size]
                if (candidate !in botHand) {
                    botHand[idx] = candidate
                    botNextCardIndex = (botNextCardIndex + attempt + 1) % botDeck.size
                    replaced = true
                    break
                }
            }
            if (!replaced) {
                botHand[idx] = botDeck[botNextCardIndex]
                botNextCardIndex = (botNextCardIndex + 1) % botDeck.size
            }
            val rng = nextRandom()
            val correct = rng.nextDouble() < bot.mathAccuracy
            val fast = correct && rng.nextDouble() < bot.mathAccuracy * 0.4
            deploy(ArenaSide.BOT, card, lane, correct, fast)
            return true
        }

        val threats = units.filter { it.side == ArenaSide.PLAYER && it.p >= 0.5 && it.hp > 0 }
        if (threats.isNotEmpty()) {
            val lane = threats.first().lane
            val stackCount = threats.count { it.lane == lane }
            val aoeSpell = affordable.firstOrNull { it.second.id == "fireball" }
            if (stackCount >= 2 && aoeSpell != null) {
                tryPlay(aoeSpell.first, lane)
                return
            }
            val cheap = affordable.minByOrNull { it.second.manaCost }!!
            tryPlay(cheap.first, lane)
            return
        }

        val threshold = 6.0 + (1.0 - bot.aggression) * 3.0
        if (manaBot < threshold) return
        val pushCard = affordable.maxByOrNull { it.second.manaCost }!!
        val playerTop = units.count { it.side == ArenaSide.PLAYER && it.lane == ArenaLane.TOP && it.hp > 0 }
        val playerBottom = units.count { it.side == ArenaSide.PLAYER && it.lane == ArenaLane.BOTTOM && it.hp > 0 }
        val lane = if (playerTop <= playerBottom) ArenaLane.TOP else ArenaLane.BOTTOM
        tryPlay(pushCard.first, lane)
    }

    private fun simulateUnits(dtMs: Long) {
        val dtSec = dtMs / 1000.0
        for (unit in units) {
            if (unit.hp <= 0) continue
            val card = ArenaCatalog.cardById(unit.cardId) ?: continue
            val slowed = elapsedMs < unit.slowUntilMs
            val enemy = if (unit.side == ArenaSide.PLAYER) ArenaSide.BOT else ArenaSide.PLAYER
            val laneEnemies = units.filter { it.side == enemy && it.lane == unit.lane && it.hp > 0 }
            val enemyPrincess = princess(enemy, unit.lane)
            val enemyKing = king(enemy)
            val kingP = if (unit.side == ArenaSide.PLAYER) 0.96 else 0.04

            var acted = false
            val inRangeUnits = laneEnemies.filter { abs(it.p - unit.p) <= unit.range }
            if (inRangeUnits.isNotEmpty()) {
                if (card.heals) {
                    val ally = units.filter {
                        it.side == unit.side && it.lane == unit.lane && it.hp > 0 && it.uid != unit.uid
                    }.filter { abs(it.p - unit.p) <= unit.range }
                        .minByOrNull { it.hp }
                    if (ally != null) {
                        val tick = nextDpsStep(unit.dps, dtMs, unit.dpsRemainder)
                        unit.dpsRemainder = tick.remainder
                        if (tick.damage > 0) ally.hp = min(ally.maxHp, ally.hp + tick.damage)
                        acted = true
                    }
                } else {
                    val damaged = if (unit.aoe) {
                        inRangeUnits
                    } else {
                        listOf(inRangeUnits.minByOrNull { abs(it.p - unit.p) }!!)
                    }
                    val tick = nextDpsStep(unit.dps, dtMs, unit.dpsRemainder)
                    unit.dpsRemainder = tick.remainder
                    if (tick.damage > 0) {
                        for (t in damaged) t.hp -= tick.damage
                    }
                    acted = true
                }
            }
            if (!acted) {
                val princessP = if (unit.side == ArenaSide.PLAYER) 0.72 else 0.28
                val towerTarget = when {
                    !enemyPrincess.destroyed && abs(princessP - unit.p) <= unit.range -> enemyPrincess
                    !enemyKing.destroyed && abs(kingP - unit.p) <= unit.range -> enemyKing
                    else -> null
                }
                if (towerTarget != null) {
                    val tick = nextDpsStep(unit.dps, dtMs, unit.dpsRemainder)
                    unit.dpsRemainder = tick.remainder
                    if (tick.damage > 0) applyTowerDamage(towerTarget, tick.damage)
                    acted = true
                }
            }
            if (!acted) {
                val dir = if (unit.side == ArenaSide.PLAYER) 1.0 else -1.0
                val eff = if (slowed) unit.speed * 0.5 else unit.speed
                unit.p = (unit.p + dir * eff * dtSec).coerceIn(0.0, 1.0)
            }
        }
    }

    private fun simulateTowers(dtMs: Long) {
        for (tower in towers) {
            if (tower.destroyed) continue
            val enemies = units.filter { it.side != tower.side && it.hp > 0 }
            if (enemies.isEmpty()) continue
            val targets = if (tower.isKing) {
                val endP = if (tower.side == ArenaSide.PLAYER) 0.04 else 0.96
                enemies.filter { abs(it.p - endP) <= tower.range }
            } else {
                val lane = tower.lane!!
                val towerP = if (tower.side == ArenaSide.PLAYER) 0.28 else 0.72
                enemies.filter { it.lane == lane && abs(it.p - towerP) <= tower.range }
            }
            val towerP = if (tower.side == ArenaSide.PLAYER) 0.28 else 0.72
            targets.minByOrNull { abs(it.p - towerP) }?.let {
                val tick = nextDpsStep(tower.dps, dtMs, tower.dpsRemainder)
                tower.dpsRemainder = tick.remainder
                if (tick.damage > 0) it.hp -= tick.damage
            }
        }
    }

    private fun applyTowerDamage(tower: LiveTower, damage: Int) {
        if (tower.destroyed || damage <= 0) return
        var remaining = damage
        if (tower.shieldHp > 0) {
            val absorbed = min(tower.shieldHp, remaining)
            tower.shieldHp -= absorbed
            remaining -= absorbed
        }
        if (remaining > 0) {
            tower.hp = (tower.hp - remaining).coerceAtLeast(0)
        }
        if (tower.hp <= 0) {
            tower.destroyed = true
            pushEvent(
                ArenaEvent(
                    ArenaEventKind.TOWER_DESTROYED, tower.side, tower.lane,
                    towerIndex = towerIndexOf(tower)
                )
            )
        }
    }

    private fun towerIndexOf(tower: LiveTower): Int {
        val base = if (tower.side == ArenaSide.PLAYER) 0 else 2
        return base + if (tower.lane == ArenaLane.TOP) 0 else 1
    }

    private fun cleanupDead() {
        val dead = units.filter { it.hp <= 0 }
        if (dead.isNotEmpty()) {
            units.removeAll(dead)
            dead.forEach { pushEvent(ArenaEvent(ArenaEventKind.UNIT_DIED, it.side, it.lane, it.cardId)) }
        }
    }

    private fun checkOutcome() {
        val playerKing = king(ArenaSide.PLAYER)
        val botKing = king(ArenaSide.BOT)
        if (playerKing.destroyed) { finish(false, "king"); return }
        if (botKing.destroyed) { finish(true, "king"); return }
        if (elapsedMs >= timeLimitMs) {
            val playerScore = towers.count { it.side == ArenaSide.BOT && it.destroyed }
            val botScore = towers.count { it.side == ArenaSide.PLAYER && it.destroyed }
            when {
                playerScore > botScore -> finish(true, "towers")
                playerScore < botScore -> finish(false, "towers")
                else -> {
                    val a = playerKing.hp.toDouble() / playerKing.maxHp
                    val b = botKing.hp.toDouble() / botKing.maxHp
                    finish(if (a == b) null else a > b, "time")
                }
            }
        }
    }

    private fun finish(playerWon: Boolean?, reason: String) {
        result = MatchResult(playerWon, reason, elapsedMs)
        pushEvent(ArenaEvent(ArenaEventKind.MATCH_END))
    }

    private fun generateProblem(card: ArenaCardDef): MathProblem =
        ProblemGenerator.generate(card.problemDifficulty, card.operation, nextRandom())

    private fun pushEvent(event: ArenaEvent) {
        recentEvents.addLast(event)
        while (recentEvents.size > 8) recentEvents.removeFirst()
    }

    fun snapshot(): ArenaSnapshot = ArenaSnapshot(
        elapsedMs = elapsedMs,
        timeLimitMs = timeLimitMs,
        manaPlayer = manaPlayer,
        manaBot = manaBot,
        hand = hand.toList(),
        botHand = botHand.toList(),
        selectedHandIndex = pending?.handIndex,
        selectedLane = pending?.lane,
        problem = pending?.problem,
        units = units.map {
            ArenaSnapshot.UnitView(
                it.uid, it.side, it.lane, it.cardId, it.hp, it.maxHp, it.p,
                elapsedMs < it.slowUntilMs, it.charged
            )
        },
        towers = towers.map {
            ArenaSnapshot.TowerView(it.uid, it.side, it.lane, it.isKing, it.hp, it.maxHp, it.shieldHp, it.destroyed)
        },
        events = recentEvents.toList(),
        comboPlayer = playerComboStreak,
        comboBot = botComboStreak,
        result = result
    )

    fun botProfile(): ArenaBotDef = bot
}

// ---- serialization (online groundwork) ----

fun serializeArenaState(match: ArenaMatch, snapshot: ArenaSnapshot): String {
    val sb = StringBuilder()
    fun esc(v: String): String = "\"" + v + "\""
    sb.append("{")
    sb.append("\"seed\":").append(match.seed)
    sb.append(",\"bot\":").append(esc(match.botProfile().id))
    sb.append(",\"elapsed\":").append(snapshot.elapsedMs)
    sb.append(",\"manaP\":").append((snapshot.manaPlayer * 1000).roundToInt())
    sb.append(",\"manaB\":").append((snapshot.manaBot * 1000).roundToInt())
    sb.append(",\"pc\":").append(snapshot.comboPlayer)
    sb.append(",\"bc\":").append(snapshot.comboBot)
    sb.append(",\"hand\":[").append(snapshot.hand.joinToString(",") { esc(it) }).append("]")
    sb.append(",\"botHand\":[").append(snapshot.botHand.joinToString(",") { esc(it) }).append("]")
    sb.append(",\"units\":[")
    sb.append(snapshot.units.joinToString(",") { u ->
        "{\"u\":" + u.uid + ",\"s\":\"" + u.side.name + "\",\"l\":\"" + u.lane.name +
            "\",\"c\":\"" + u.cardId + "\",\"hp\":" + u.hp + ",\"mhp\":" + u.maxHp +
            ",\"p\":" + (u.p * 10000).roundToInt() + ",\"sl\":" + (if (u.slow) 1 else 0) +
            ",\"cb\":" + (if (u.charged) 1 else 0) + "}"
    })
    sb.append("],\"towers\":[")
    sb.append(snapshot.towers.joinToString(",") { t ->
        "{\"u\":" + t.uid + ",\"s\":\"" + t.side.name + "\",\"l\":" +
            (t.lane?.let { esc(it.name) } ?: "null") + ",\"k\":" + (if (t.isKing) 1 else 0) +
            ",\"hp\":" + t.hp + ",\"mhp\":" + t.maxHp + ",\"sh\":" + t.shieldHp +
            ",\"d\":" + (if (t.destroyed) 1 else 0) + "}"
    })
    sb.append("],\"over\":").append(if (snapshot.result != null) 1 else 0)
    sb.append("}")
    return sb.toString()
}

fun deserializeArenaState(json: String): ArenaSnapshot? {
    return try {
        val root = JsonParser(json).parseDocument() as? Map<*, *> ?: return null
        val units = (root["units"] as? List<*>).orEmpty().mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            ArenaSnapshot.UnitView(
                uid = (m["u"] as? Number)?.toLong() ?: return@mapNotNull null,
                side = if (m["s"] == "BOT") ArenaSide.BOT else ArenaSide.PLAYER,
                lane = when (m["l"]) {
                    "TOP" -> ArenaLane.TOP
                    "BOTTOM" -> ArenaLane.BOTTOM
                    else -> return@mapNotNull null
                },
                cardId = m["c"] as? String ?: return@mapNotNull null,
                hp = (m["hp"] as? Number)?.toInt() ?: 0,
                maxHp = (m["mhp"] as? Number)?.toInt() ?: 1,
                p = ((m["p"] as? Number)?.toInt() ?: 0) / 10000.0,
                slow = (m["sl"] as? Number)?.toInt() == 1,
                charged = (m["cb"] as? Number)?.toInt() == 1
            )
        }
        val towers = (root["towers"] as? List<*>).orEmpty().mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            ArenaSnapshot.TowerView(
                uid = (m["u"] as? Number)?.toLong() ?: return@mapNotNull null,
                side = if (m["s"] == "BOT") ArenaSide.BOT else ArenaSide.PLAYER,
                lane = when (m["l"]) {
                    "TOP" -> ArenaLane.TOP
                    "BOTTOM" -> ArenaLane.BOTTOM
                    else -> null
                },
                isKing = (m["k"] as? Number)?.toInt() == 1,
                hp = (m["hp"] as? Number)?.toInt() ?: 0,
                maxHp = (m["mhp"] as? Number)?.toInt() ?: 1,
                shieldHp = (m["sh"] as? Number)?.toInt() ?: 0,
                destroyed = (m["d"] as? Number)?.toInt() == 1
            )
        }
        ArenaSnapshot(
            elapsedMs = (root["elapsed"] as? Number)?.toLong() ?: 0L,
            timeLimitMs = 180_000L,
            manaPlayer = ((root["manaP"] as? Number)?.toInt() ?: 0) / 1000.0,
            manaBot = ((root["manaB"] as? Number)?.toInt() ?: 0) / 1000.0,
            hand = (root["hand"] as? List<*>).orEmpty().filterIsInstance<String>(),
            botHand = (root["botHand"] as? List<*>).orEmpty().filterIsInstance<String>(),
            selectedHandIndex = null,
            selectedLane = null,
            problem = null,
            units = units,
            towers = towers,
            events = emptyList(),
            comboPlayer = (root["pc"] as? Number)?.toInt() ?: 0,
            comboBot = (root["bc"] as? Number)?.toInt() ?: 0,
            result = if ((root["over"] as? Number)?.toInt() == 1) {
                MatchResult(null, "deserialized", (root["elapsed"] as? Number)?.toLong() ?: 0L)
            } else null
        )
    } catch (_: Exception) {
        null
    }
}
