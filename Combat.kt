package com.mathblade.core

import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Damage formula and battle state. Pure numbers only: [DamageBreakdown]
 * text contains digits, "x" and "=" and nothing else language-specific.
 *
 * speed = normSeconds * 1000 / elapsedMs, clamped to [0.6, speedCap].
 * damage = round(base * speed * swordMultiplier * typeBonus), at least 1.
 * If speed > 1.3, [preciseBonus] is added after rounding.
 */
data class DamageBreakdown(
    val base: Int,
    val speedMultiplier: Double,
    val swordMultiplier: Double,
    val typeBonus: Double,
    val preciseBonus: Int,
    val total: Int,
    val breakdownText: String
)

fun computeDamage(
    difficulty: Difficulty,
    elapsedMs: Long,
    swordMultiplier: Double = 1.0,
    speedCap: Double = 1.6,
    typeBonus: Double = 1.0,
    preciseBonus: Int = 0
): DamageBreakdown {
    val base = difficulty.baseDamage
    val speed = speedFor(difficulty, elapsedMs, speedCap)
    var total = (base * speed * swordMultiplier * typeBonus).roundToInt().coerceAtLeast(1)
    val preciseApplied = if (speed > PRECISE_SPEED) preciseBonus else 0
    total += preciseApplied
    val text = buildString {
        append(base)
        append(" x ")
        append(format2(speed))
        append(" x ")
        append(format2(swordMultiplier))
        if (typeBonus != 1.0) {
            append(" x ")
            append(format2(typeBonus))
        }
        if (preciseApplied != 0) {
            append(" + ")
            append(preciseApplied)
        }
        append(" = ")
        append(total)
    }
    return DamageBreakdown(base, speed, swordMultiplier, typeBonus, preciseApplied, total, text)
}

/** Ответ быстрее этого множителя считается спешным и копит перегрев. */
const val QUICK_SPEED = 1.25

/** Ответ быстрее этого порога получает [DamageBreakdown.preciseBonus]. */
private const val PRECISE_SPEED = 1.3

/** Скорость ответа: 1.0 — ровно норматив, выше — быстрее норматива. */
internal fun speedFor(difficulty: Difficulty, elapsedMs: Long, speedCap: Double): Double {
    val rawSpeed = if (elapsedMs <= 0L) {
        speedCap
    } else {
        difficulty.normSeconds * 1000.0 / elapsedMs
    }
    return rawSpeed.coerceIn(0.6, speedCap)
}

/** Rounded to two decimals; a trailing ".0" is dropped ("1.0" -> "1"). */
internal fun format2(value: Double): String {
    val rounded = (value * 100).roundToInt() / 100.0
    val text = rounded.toString()
    return if (text.endsWith(".0")) text.dropLast(2) else text
}

enum class CombatAnimationState {
    IDLE,
    HERO_ATTACK,
    HERO_HURT,
    PHASE_CHANGE,
    ENEMY_DYING,
    VICTORY
}

/**
 * One battle against a regular monster: hero lives vs monster HP.
 * Damage parameters are fixed for the battle; [answerCorrect] takes the
 * per-problem type bonus (school bonus of the equipped sword).
 *
 * [eventSink] receives combat events (GameEventBus::post to feed the
 * shared bus); null keeps the state silent, which is what the existing
 * tests and legacy call sites rely on. Regular monsters do not carry
 * their id here, so "monster defeated" for them is posted by the caller.
 */
class BattleState(
    val maxLives: Int,
    monsterHp: Int,
    val difficulty: Difficulty,
    val swordMultiplier: Double = 1.0,
    val speedCap: Double = 1.6,
    val preciseBonus: Int = 0,
    initialLives: Int = maxLives,
    val eventSink: ((GameEvent) -> Unit)? = null
) {
    var lives: Int = initialLives.coerceIn(0, maxLives)
        private set
    var monsterHp: Int = monsterHp
        private set
    val monsterMaxHp: Int = monsterHp
    var currentAnimation: CombatAnimationState = CombatAnimationState.IDLE
        private set

    val isRunOver: Boolean get() = lives <= 0
    val isEnemyDead: Boolean get() = monsterHp <= 0

    fun answerCorrect(
        problem: MathProblem,
        elapsedMs: Long,
        typeBonus: Double = 1.0,
        difficulty: Difficulty = this.difficulty
    ): DamageBreakdown {
        val breakdown = computeDamage(
            difficulty, elapsedMs, swordMultiplier, speedCap, typeBonus, preciseBonus
        )
        monsterHp = (monsterHp - breakdown.total).coerceAtLeast(0)
        currentAnimation = if (isEnemyDead) {
            CombatAnimationState.ENEMY_DYING
        } else {
            CombatAnimationState.HERO_ATTACK
        }
        eventSink?.invoke(GameEvent.DamageDealt(breakdown.total, monsterHp))
        return breakdown
    }

    fun answerWrong() {
        lives = (lives - 1).coerceAtLeast(0)
        currentAnimation = CombatAnimationState.HERO_HURT
        eventSink?.invoke(GameEvent.HeroHurt(lives))
    }
}

// ---------------------------------------------------------------------------
// Тактический слой: телеграф врага, выбор действия и перегрев.
//
// Старые типы выше не менялись, поэтому BossBattle и экраны, написанные до
// этого слоя, продолжают компилироваться. Всё новое ниже подключается
// постепенно: сначала вьюмодель, затем экран боя.
// ---------------------------------------------------------------------------

/** Что герой делает в этот ход. */
enum class StrikeAction {
    /** Обычный удар: полный урон, перегрев копится как обычно. */
    STRIKE,

    /** Блок: урона нет, но телеграф врага гасится и ход героя не тратится зря. */
    GUARD,

    /** Приём: урон в полтора раза выше, стоимость — два заряда комбо. */
    FINISHER
}

/**
 * Телеграф следующего хода врага. Показывается до примера, чтобы игрок
 * выбирал действие осознанно, а не угадывал.
 *
 * [damageToLives] — сколько сердец снимает провал ответа.
 * [damageTakenMultiplier] — сколько урона проходит по врагу в этот ход.
 * [opensForFinisher] — приём бьёт по открытому врагу сильнее.
 */
enum class EnemyIntent(
    val id: String,
    val damageToLives: Int,
    val damageTakenMultiplier: Double,
    val opensForFinisher: Boolean
) {
    /** Обычный замах. */
    NORMAL("normal", 1, 1.0, false),

    /** Тяжёлый удар: провал стоит два сердца. */
    HEAVY("heavy", 2, 1.0, false),

    /** Враг закрылся: проходит только 60% урона. */
    GUARDED("guarded", 1, 0.6, false),

    /** Добивание: враг открыт, по нему проходит больше, но провал стоит два сердца. */
    FINISH("finish", 2, 1.5, true);

    companion object {
        fun byId(id: String?): EnemyIntent =
            entries.firstOrNull { it.id == id } ?: NORMAL
    }
}

/** Ступень перегрева: множитель к урону и понятная подпись для экрана. */
enum class HeatLevel(val id: String, val multiplier: Double) {
    /** Спокойный темп. */
    NONE("none", 1.0),

    /** Два быстрых ответа подряд: лёгкий разгон. */
    WARM("warm", 1.1),

    /** Три быстрых ответа подряд: критический удар. */
    CRITICAL("critical", 1.35),

    /** Четыре быстрых ответа подряд: спешка режет урон, пока не остынешь. */
    OVERHEAT("overheat", 0.8);

    companion object {
        fun byId(id: String?): HeatLevel =
            entries.firstOrNull { it.id == id } ?: NONE
    }
}

/**
 * Счётчик быстрых ответов. Быстрый ответ — тот, где скорость не ниже
 * [QUICK_SPEED]; медленный ответ обнуляет счёт, и это единственный способ
 * выйти из [HeatLevel.OVERHEAT].
 */
data class HeatState(val quick: Int = 0) {
    val level: HeatLevel
        get() = when {
            quick >= 4 -> HeatLevel.OVERHEAT
            quick == 3 -> HeatLevel.CRITICAL
            quick == 2 -> HeatLevel.WARM
            else -> HeatLevel.NONE
        }

    /** Учитывает текущий ответ и возвращает новое состояние. */
    fun register(wasQuick: Boolean): HeatState = when {
        !wasQuick -> HeatState(0)
        quick >= 4 -> HeatState(4)
        else -> HeatState(quick + 1)
    }

    companion object {
        val CALM = HeatState(0)
    }
}

/** Итог одного хода героя: урон, новое состояние перегрева и что было учтено. */
data class StrikeResolution(
    val damage: Int,
    val breakdownText: String,
    val action: StrikeAction,
    val intent: EnemyIntent,
    val heatBefore: HeatLevel,
    val heatAfter: HeatState,
    val guarded: Boolean,
    val finisher: Boolean,
    val critical: Boolean
)

/**
 * Считает удар героя с учётом действия, телеграфа и перегрева.
 *
 * damage = round(base * speed * sword * type * heat * action * intent)
 *
 * Блок (`GUARD`) урона не наносит: он существует ради гашения телеграфа,
 * поэтому возвращает 0 и флаг [StrikeResolution.guarded].
 * Приём (`FINISHER`) множится на 1.5, а по открытому врагу — ещё на 1.25.
 */
fun resolveStrike(
    difficulty: Difficulty,
    elapsedMs: Long,
    action: StrikeAction,
    intent: EnemyIntent,
    heat: HeatState,
    swordMultiplier: Double = 1.0,
    speedCap: Double = 1.6,
    typeBonus: Double = 1.0,
    preciseBonus: Int = 0
): StrikeResolution {
    val base = difficulty.baseDamage
    val speed = speedFor(difficulty, elapsedMs, speedCap)
    val heatLevel = heat.level
    val wasQuick = speed >= QUICK_SPEED
    val heatAfter = heat.register(wasQuick)

    if (action == StrikeAction.GUARD) {
        return StrikeResolution(
            damage = 0,
            breakdownText = "блок",
            action = action,
            intent = intent,
            heatBefore = heatLevel,
            heatAfter = heatAfter,
            guarded = true,
            finisher = false,
            critical = false
        )
    }

    val actionMultiplier = if (action == StrikeAction.FINISHER) 1.5 else 1.0
    val openBonus = if (action == StrikeAction.FINISHER && intent.opensForFinisher) 1.25 else 1.0
    val raw = base * speed * swordMultiplier * typeBonus *
        heatLevel.multiplier * actionMultiplier * intent.damageTakenMultiplier * openBonus
    var total = raw.roundToInt().coerceAtLeast(1)
    val preciseApplied = if (speed > PRECISE_SPEED && action != StrikeAction.FINISHER) preciseBonus else 0
    total += preciseApplied
    val critical = heatLevel == HeatLevel.CRITICAL

    val text = buildString {
        append(base)
        append(" x ")
        append(format2(speed))
        append(" x ")
        append(format2(swordMultiplier))
        if (typeBonus != 1.0) {
            append(" x ")
            append(format2(typeBonus))
        }
        if (heatLevel.multiplier != 1.0) {
            append(" x ")
            append(format2(heatLevel.multiplier))
        }
        if (actionMultiplier != 1.0) {
            append(" x ")
            append(format2(actionMultiplier))
        }
        if (intent.damageTakenMultiplier != 1.0) {
            append(" x ")
            append(format2(intent.damageTakenMultiplier))
        }
        if (openBonus != 1.0) {
            append(" x ")
            append(format2(openBonus))
        }
        if (preciseApplied != 0) {
            append(" + ")
            append(preciseApplied)
        }
        append(" = ")
        append(total)
    }

    return StrikeResolution(
        damage = total,
        breakdownText = text,
        action = action,
        intent = intent,
        heatBefore = heatLevel,
        heatAfter = heatAfter,
        guarded = false,
        finisher = action == StrikeAction.FINISHER,
        critical = critical
    )
}

/**
 * Сколько сердец снимает враг, если ответ неверный. Блок гасит удар
 * полностью: в этом его смысл, иначе действие бесполезно.
 */
fun counterDamage(intent: EnemyIntent, action: StrikeAction): Int =
    if (action == StrikeAction.GUARD) 0 else intent.damageToLives

/**
 * Новый телеграф врага. Босс чередует тяжёлые ходы чаще обычного монстра.
 * [turn] — номер хода в бою, чтобы последовательность не была совсем хаотичной:
 * первый ход всегда обычный, тяжёлый не выпадает два раза подряд.
 */
fun rollIntent(
    rng: Random,
    turn: Int,
    isBoss: Boolean,
    previous: EnemyIntent? = null
): EnemyIntent {
    if (turn <= 0) return EnemyIntent.NORMAL
    val heavyChance = if (isBoss) 0.35 else 0.22
    val guardedChance = if (isBoss) 0.25 else 0.18
    val finishChance = if (isBoss) 0.18 else 0.12
    val roll = rng.nextDouble()

    val picked = when {
        roll < heavyChance -> EnemyIntent.HEAVY
        roll < heavyChance + guardedChance -> EnemyIntent.GUARDED
        roll < heavyChance + guardedChance + finishChance -> EnemyIntent.FINISH
        else -> EnemyIntent.NORMAL
    }
    // Тяжёлый удар подряд — это не тактика, а невезение: заменяем на обычный.
    if (picked == EnemyIntent.HEAVY && previous == EnemyIntent.HEAVY) {
        return EnemyIntent.NORMAL
    }
    return picked
}

/** Сколько зарядов комбо стоит действие. */
fun comboCost(action: StrikeAction): Int = if (action == StrikeAction.FINISHER) 2 else 0

/**
 * Боевое состояние с телеграфом и перегревом. Дублирует [BattleState] по
 * живому HP и сердцам, но ведёт ход через [strike]: игрок выбирает действие,
 * видит телеграф и получает [StrikeResolution] для экрана.
 *
 * Заряд приёма даёт любой верный ход: блок тоже считается ответом, поэтому
 * combo растёт и после него. Приём тратит два заряда и сам приносит один.
 */
class TacticalBattleState(
    val maxLives: Int,
    monsterHp: Int,
    val difficulty: Difficulty,
    private val rng: Random,
    val swordMultiplier: Double = 1.0,
    val speedCap: Double = 1.6,
    val preciseBonus: Int = 0,
    initialLives: Int = maxLives,
    val isBoss: Boolean = false
) {
    var lives: Int = initialLives.coerceIn(0, maxLives)
        private set
    var monsterHp: Int = monsterHp
        private set
    val monsterMaxHp: Int = monsterHp
    var heat: HeatState = HeatState.CALM
        private set
    var intent: EnemyIntent = EnemyIntent.NORMAL
        private set
    var turn: Int = 0
        private set
    var combo: Int = 0
        private set

    val isRunOver: Boolean get() = lives <= 0
    val isEnemyDead: Boolean get() = monsterHp <= 0

    /** Можно ли сейчас потратить два заряда на приём. */
    val canFinish: Boolean get() = combo >= 2

    /**
     * Ход героя. Возвращает null, если приём недоступен (нет зарядов):
     * экран в этом случае просто не должен предлагать кнопку.
     */
    fun strike(
        elapsedMs: Long,
        action: StrikeAction,
        typeBonus: Double = 1.0
    ): StrikeResolution? {
        if (action == StrikeAction.FINISHER && !canFinish) return null
        val cost = comboCost(action)
        if (cost > 0) combo -= cost

        val resolution = resolveStrike(
            difficulty = difficulty,
            elapsedMs = elapsedMs,
            action = action,
            intent = intent,
            heat = heat,
            swordMultiplier = swordMultiplier,
            speedCap = speedCap,
            typeBonus = typeBonus,
            preciseBonus = preciseBonus
        )
        heat = resolution.heatAfter
        combo = (combo + 1).coerceAtMost(4)
        monsterHp = (monsterHp - resolution.damage).coerceAtLeast(0)
        turn += 1
        advanceIntent()
        return resolution
    }

    /** Неверный ответ: враг бьёт по сердцам с учётом телеграфа. */
    fun answerWrong(action: StrikeAction): Int {
        heat = heat.register(false)
        combo = 0
        val lost = counterDamage(intent, action)
        lives = (lives - lost).coerceAtLeast(0)
        turn += 1
        advanceIntent()
        return lost
    }

    /**
     * Блок гасит телеграф: враг после него бьёт обычным замахом.
     * Иначе телеграф просто перекатывается дальше.
     */
    private fun advanceIntent() {
        val previous = intent
        intent = if (previous == EnemyIntent.HEAVY && heat.level == HeatLevel.OVERHEAT) {
            EnemyIntent.NORMAL
        } else {
            rollIntent(rng, turn, isBoss, previous)
        }
    }
}
