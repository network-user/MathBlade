package com.mathblade.core

import kotlin.random.Random

const val PLAYER_MAX_HP = 40
const val XP_PER_LEVEL = 24
const val MAX_FORGE_RANK = 3
const val MAX_SHARDS = 9_999

enum class Difficulty(val power: Int, val seconds: Int, val reward: Int) {
    PRACTICE(100, 0, 100), RUNE(135, 24, 135), MASTER(175, 18, 175)
}

enum class Slot { WEAPON, ARMOR, CHARM }

enum class Gear(val slot: Slot, val multiplier: Int, val atLevel: Int) {
    WOOD(Slot.WEAPON, 100, 1),
    IRON(Slot.WEAPON, 125, 2),
    EMBER(Slot.WEAPON, 155, 4),
    CLOTH(Slot.ARMOR, 100, 1),
    CHAIN(Slot.ARMOR, 80, 2),
    PLATE(Slot.ARMOR, 65, 4),
    SEED(Slot.CHARM, 100, 1),
    AMBER(Slot.CHARM, 120, 3),
    MOON(Slot.CHARM, 140, 5)
}

data class Loadout(
    val weapon: Gear = Gear.WOOD,
    val armor: Gear = Gear.CLOTH,
    val charm: Gear = Gear.SEED,
    val temper: List<Int> = List(Slot.entries.size) { 0 },
) {
    init {
        require(weapon.slot == Slot.WEAPON && armor.slot == Slot.ARMOR && charm.slot == Slot.CHARM)
        require(temper.size == Slot.entries.size && temper.all { it in 0..MAX_FORGE_RANK })
    }

    operator fun get(slot: Slot) = when (slot) {
        Slot.WEAPON -> weapon
        Slot.ARMOR -> armor
        Slot.CHARM -> charm
    }

    fun rank(slot: Slot) = temper[slot.ordinal]
    fun forgeCost(slot: Slot): Int? = (rank(slot) + 1).takeIf { it <= MAX_FORGE_RANK }

    fun effective(slot: Slot, piece: Gear = this[slot]): Int {
        require(piece.slot == slot)
        return piece.multiplier + rank(slot) * when (slot) {
            Slot.WEAPON -> 10
            Slot.ARMOR -> -10
            Slot.CHARM -> 10
        }
    }

    fun forge(slot: Slot, shards: Int): Pair<Loadout, Int> {
        val cost = forgeCost(slot) ?: return this to shards
        if (shards < cost) return this to shards
        return copy(temper = temper.mapIndexed { i, rank -> rank + if (i == slot.ordinal) 1 else 0 }) to shards - cost
    }

    fun equip(gear: Gear, level: Int): Loadout {
        if (gear.atLevel > level) return this
        return when (gear.slot) {
            Slot.WEAPON -> copy(weapon = gear)
            Slot.ARMOR -> copy(armor = gear)
            Slot.CHARM -> copy(charm = gear)
        }
    }
}

enum class Encounter(val maxHp: Int, val counter: Int, val baseXp: Int) {
    WATCHER(78, 10, 18), SENTINEL(120, 12, 24), TITAN(120, 14, 33), ASTRAL(132, 15, 42), ARCHIVE(116, 14, 28)
}

data class Career(val xp: Int = 0, val cleared: Int = 0) {
    val level: Int get() = xp / XP_PER_LEVEL + 1
    val levelProgress: Int get() = xp % XP_PER_LEVEL

    fun canFight(enemy: Encounter) = enemy.ordinal <= cleared

    fun complete(enemy: Encounter, difficulty: Difficulty): Career {
        if (!canFight(enemy)) return this
        return copy(
            xp = (xp + enemy.baseXp * difficulty.reward / 100).coerceAtMost(999_999),
            cleared = maxOf(cleared, enemy.ordinal + 1)
        )
    }
}

enum class Operator(val symbol: String) {
    ADD("+"), SUBTRACT("−"), MULTIPLY("×"), DIVIDE("÷"), POW("^")
}

data class Problem(val left: Int, val right: Int, val op: Operator) {
    val result: Int get() = when (op) {
        Operator.ADD -> left + right
        Operator.SUBTRACT -> left - right
        Operator.MULTIPLY -> left * right
        Operator.DIVIDE -> left / right
        Operator.POW -> (1..right).fold(1) { power, _ -> power * left }
    }
    val expression: String get() = if (op == Operator.POW) "$left${"⁰¹²³⁴⁵⁶⁷⁸⁹"[right]}" else "$left ${op.symbol} $right"
}

data class Duel(
    val seed: Int,
    val difficulty: Difficulty = Difficulty.RUNE,
    val enemy: Encounter = Encounter.WATCHER,
    val loadout: Loadout = Loadout(),
    val turn: Int = 0,
    val hp: Int = PLAYER_MAX_HP,
    val bossHp: Int = enemy.maxHp,
    val streak: Int = 0,
    val topic: Topic? = null,
    val topicBand: Int = 0,
    val expedition: Int = 0,
    val hpCap: Int = enemy.maxHp,
) {
    val phase: Int get() = if (bossHp * 3 > hpCap * 2) 1 else if (bossHp * 3 > hpCap) 2 else 3
    val isOver: Boolean get() = bossHp == 0 || hp == 0
    val limitMs: Long get() = difficulty.seconds * 1000L * loadout.effective(Slot.CHARM) / 100L

    // Only the story route has boss-specific rules. Preserve standalone/legacy duel behaviour.
    val guarding: Boolean get() = topic != null && when (enemy) {
        Encounter.WATCHER -> phase >= 2 && turn % 2 == 0
        Encounter.SENTINEL -> phase >= 2 && streak == 0
        else -> false
    }

    fun lessonTopic(): Topic? = when {
        enemy == Encounter.ARCHIVE -> Topic.entries[((turn.toLong() + expedition) % Topic.entries.size).toInt()]
        topic == Topic.QUOTIENTS && phase >= 2 && turn % 3 == 2 -> Topic.PRODUCTS
        topic == Topic.POWERS && phase == 3 && turn % 3 == 2 -> Topic.PRODUCTS
        else -> topic
    }

    fun problem(): Problem {
        val subject = lessonTopic() ?: return legacyProblem()
        return studyProblem(subject, topicBand + difficulty.ordinal + if (turn >= 3) 1 else 0, seed, turn)
    }

    private fun legacyProblem(): Problem = makeProblem(turn).let { candidate ->
        if (turn > 0 && candidate == makeProblem(turn - 1)) makeProblem(turn, salt = 49) else candidate
    }

    private fun makeProblem(turnIndex: Int, salt: Int = 0): Problem {
        val rng = Random(seed xor (turnIndex * 73471) xor salt)
        val rank = difficulty.ordinal
        val spread = enemy.ordinal * 6 + (if (turnIndex >= 3) 6 else 0) + rank * 10
        val op = when {
            rank == 0 && turnIndex < 2 -> Operator.ADD
            rank == 0 -> if (turnIndex % 3 == 2) Operator.SUBTRACT else Operator.ADD
            rank == 1 && turnIndex == 0 -> Operator.ADD
            rank == 1 -> listOf(Operator.ADD, Operator.SUBTRACT, Operator.MULTIPLY)[turnIndex % 3]
            rank == 2 -> listOf(Operator.MULTIPLY, Operator.DIVIDE, Operator.ADD, Operator.SUBTRACT)[turnIndex % 4]
            else -> error("Unknown rank")
        }
        return when (op) {
            Operator.ADD -> Problem(rng.nextInt(5 + rank * 10, 15 + spread), rng.nextInt(3, 10 + spread), op)
            Operator.SUBTRACT -> {
                val removed = rng.nextInt(3, 13 + spread)
                Problem(removed + rng.nextInt(2, 14 + spread), removed, op)
            }
            Operator.MULTIPLY -> Problem(
                rng.nextInt(if (rank == 2) 11 else 3, if (rank == 2) 22 + spread else 9 + enemy.ordinal * 2),
                rng.nextInt(2, 10), op
            )
            Operator.DIVIDE -> {
                val divisor = rng.nextInt(3, 10)
                Problem(divisor * rng.nextInt(3, 14 + enemy.ordinal * 4), divisor, op)
            }
            Operator.POW -> error("Legacy duel does not generate powers")
        }
    }

    fun answer(selected: Int?, elapsedMs: Long): Strike {
        check(!isOver)
        val expired = limitMs > 0 && elapsedMs >= limitMs
        val correct = !expired && selected == problem().result
        val combo = if (correct) streak + 1 else 0
        val critical = correct && combo % 3 == 0
        val speed = if (limitMs == 0L || !correct) 100 else
            100 + (50L * (limitMs - elapsedMs.coerceAtLeast(0L)) / limitMs).toInt()
        val damage = if (correct) {
            val comboMultiplier = if (critical) 120L else 100L
            val base = ((12L * difficulty.power * loadout.effective(Slot.WEAPON) * speed * comboMultiplier + 50_000_000) /
                100_000_000).toInt()
            (if (guarding) (base * 70 / 100).coerceAtLeast(1) else base).coerceAtMost(bossHp)
        } else 0
        val received = if (correct) 0 else
            ((enemy.counter + (phase - 1) * 2 + difficulty.ordinal) * loadout.effective(Slot.ARMOR) + 99) / 100
        return Strike(
            next = copy(turn = turn + 1, hp = (hp - received).coerceAtLeast(0), bossHp = bossHp - damage, streak = combo),
            correct = correct, critical = critical, expired = expired, dealt = damage, received = received.coerceAtMost(hp),
            answer = problem().result, speed = speed
        )
    }
}

data class Strike(
    val next: Duel,
    val correct: Boolean,
    val critical: Boolean,
    val expired: Boolean,
    val dealt: Int,
    val received: Int,
    val answer: Int,
    val speed: Int,
)