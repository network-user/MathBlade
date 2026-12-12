package com.mathblade.core.rhythm

/** A turn is identified by the run, not by a UI frame or an animation counter. */
data class TurnId(val runId: Long, val index: Int)
enum class Arena { GATE, BRIDGE }
enum class Intent { OPEN, SHIELD, HEAVY }
enum class Move { STRIKE, BREAK, GUARD }
enum class Cue { SWING, CHIP, SHATTER, RIPOSTE, RELEASE, MISS }
enum class Stage { WINDUP, CONTACT, RECOVER, DONE }

/** No expected answer, digit count or reveal flag is part of the presentation state. */
data class Beat(
    val id: TurnId, val move: Move, val cue: Cue,
    val dealt: Int, val received: Int, val quickFlare: Boolean,
) {
    val solved: Boolean get() = cue != Cue.MISS
    fun stage(elapsedMs: Long, reduceMotion: Boolean = false): Stage = when {
        reduceMotion -> if (elapsedMs < 90) Stage.CONTACT else Stage.DONE
        elapsedMs < 90 -> Stage.WINDUP
        elapsedMs < 160 -> Stage.CONTACT
        elapsedMs < if (cue == Cue.RIPOSTE) 390 else 310 -> Stage.RECOVER
        else -> Stage.DONE
    }
}

/**
 * The host owns the lesson, equipment and save file. Use a single state owner on
 * the UI thread, not an old value captured by a recomposition. No timer job here.
 */
data class NightRhythm(
    val id: TurnId,
    val arena: Arena,
    val hp: Int,
    val foeHp: Int,
    val digits: String = "",
    val selected: Move = Move.STRIKE,
    val charged: Boolean = false,
    val combo: Int = 0,
    val missedTurns: List<Int> = emptyList(),
    val beat: Beat? = null,
    val undoStack: List<String> = emptyList(),
) {
    init {
        require(hp >= 0 && foeHp >= 0 && id.index >= 0)
        require(digits.length <= 5 && digits.all { it in '0'..'9' })
        require(beat == null || beat.id == id)
        require(undoStack.size <= 12 && undoStack.all { entry -> entry.length <= 5 && entry.all { it in '0'..'9' } })
    }
    val intent: Intent get() = when (arena) {
        Arena.GATE -> if (id.index % 3 == 2) Intent.SHIELD else Intent.OPEN
        Arena.BRIDGE -> when (id.index % 3) {
            0 -> Intent.SHIELD
            1 -> Intent.HEAVY
            else -> Intent.OPEN
        }
    }
    val over: Boolean get() = hp == 0 || foeHp == 0
    val editing: Boolean get() = beat == null && !over
    val canCommit: Boolean get() = editing && digits.isNotEmpty()
    val finished: Boolean get() = beat == null && over

    private fun edit(value: String) = copy(digits = value, undoStack = (undoStack + digits).takeLast(12))

    fun type(digit: Int, source: TurnId): NightRhythm =
        if (source == id && editing && digit in 0..9 && digits.length < 5) edit(digits + digit) else this

    fun backspace(source: TurnId): NightRhythm =
        if (source == id && editing && digits.isNotEmpty()) edit(digits.dropLast(1)) else this

    fun undo(source: TurnId): NightRhythm =
        if (source == id && editing && undoStack.isNotEmpty())
            copy(digits = undoStack.last(), undoStack = undoStack.dropLast(1)) else this

    fun select(move: Move, source: TurnId): NightRhythm =
        if (source == id && editing) copy(selected = move) else this

    /**
     * Both a move tap and focused Enter use this path. Omit move to use the
     * selected move. Judge must be pure and use the exact prompt shown at id.
     * Elapsed time can add a cosmetic trail, never damage, expiry or a hint.
     */
    fun commit(
        source: TurnId,
        move: Move = selected,
        power: Int = 12,
        counter: Int = 10,
        elapsedMs: Long? = null,
        judge: (TurnId, Int) -> Boolean,
    ): NightRhythm {
        if (source != id || !canCommit) return this
        require(power in 1..100_000 && counter in 1..100_000)
        val solved = judge(id, digits.toInt())
        val cue = when {
            !solved -> Cue.MISS
            intent == Intent.SHIELD -> if (move == Move.BREAK) Cue.SHATTER else Cue.CHIP
            intent == Intent.HEAVY && move == Move.GUARD -> Cue.RIPOSTE
            intent == Intent.OPEN && move == Move.STRIKE && charged -> Cue.RELEASE
            else -> Cue.SWING
        }
        val percent = when (cue) {
            Cue.MISS -> 0
            Cue.CHIP -> 25
            Cue.SHATTER -> 140
            Cue.RIPOSTE -> 100
            Cue.RELEASE -> 180
            Cue.SWING -> when {
                intent == Intent.HEAVY -> 50
                move == Move.STRIKE -> 100
                else -> 60
            }
        }
        val dealt = minOf(foeHp, (power * percent + 99) / 100)
        val received = if (solved) 0 else minOf(hp, counter)
        val flare = solved && combo >= 1 && elapsedMs != null && elapsedMs in 0L..2200L
        return copy(
            hp = hp - received, foeHp = foeHp - dealt, selected = move,
            beat = Beat(id, move, cue, dealt, received, flare),
            combo = if (solved) combo + 1 else 0,
            charged = cue == Cue.RIPOSTE,
            missedTurns = if (solved) missedTurns else missedTurns + id.index,
        )
    }

    /** Ignore late animation callbacks after retry, rotation, or navigation. */
    fun settle(source: TurnId): NightRhythm {
        if (source != id || beat == null) return this
        return copy(
            id = if (over) id else id.copy(index = id.index + 1),
            digits = "", beat = null, undoStack = emptyList(),
        )
    }
}

/** Dispatch from the focused in-game answer control only. Never install a global listener. */
enum class LocalKey { ENTER, NUMPAD_ENTER, BACKSPACE, OTHER }

fun NightRhythm.onAnswerKey(
    source: TurnId, key: LocalKey, focused: Boolean, down: Boolean, repeats: Int,
    modified: Boolean, submit: NightRhythm.(TurnId) -> NightRhythm,
): NightRhythm {
    if (!focused || !down || repeats != 0 || modified || source != id || !editing) return this
    return when (key) {
        LocalKey.ENTER, LocalKey.NUMPAD_ENTER -> if (canCommit) submit(source) else this
        LocalKey.BACKSPACE -> backspace(source)
        LocalKey.OTHER -> this
    }
}

sealed interface Command {
    data class Digit(val value: Int) : Command
    data class Select(val move: Move) : Command
    data class Tap(val move: Move) : Command
    data class Key(
        val key: LocalKey, val focused: Boolean, val down: Boolean, val repeats: Int, val modified: Boolean,
    ) : Command
    data object Erase : Command
    data object Undo : Command
    data object Settle : Command
}

enum class InputStatus { ACCEPTED, IGNORED, STALE, LOCKED, INVALID_DIGIT, FULL, EMPTY }

/** started is a one-shot edge, unlike state.beat which survives redraw and rotation. */
data class Receipt(val status: InputStatus, val state: NightRhythm, val started: Beat? = null)

/**
 * Retain ONE controller per run in the screen model. Pass only the id drawn when
 * the control was bound. Every callback reads the latest state under the same lock.
 * judge must be a short in-memory predicate, never loading/saving data or driving UI.
 */
class NightController(
    initial: NightRhythm,
    private val power: Int = 12,
    private val counter: Int = 10,
    private val judge: (TurnId, Int) -> Boolean,
) {
    @Volatile var state = initial
        private set
    private var dispatching = false

    @Synchronized
    fun send(source: TurnId, command: Command, elapsedMs: Long? = null): Receipt {
        val current = state
        fun rejected(status: InputStatus) = Receipt(status, current)
        if (source != current.id) return rejected(InputStatus.STALE)
        if (dispatching) return rejected(InputStatus.LOCKED)
        if (!current.editing && command != Command.Settle) return rejected(InputStatus.LOCKED)
        dispatching = true
        try {
            val next = when (command) {
                is Command.Digit -> {
                    if (command.value !in 0..9) return rejected(InputStatus.INVALID_DIGIT)
                    if (current.digits.length == 5) return rejected(InputStatus.FULL)
                    current.type(command.value, source)
                }
                Command.Erase -> current.backspace(source)
                Command.Undo -> current.undo(source)
                is Command.Select -> current.select(command.move, source)
                is Command.Tap -> {
                    if (!current.canCommit) return rejected(InputStatus.EMPTY)
                    current.commit(source, command.move, power, counter, elapsedMs, judge)
                }
                is Command.Key -> current.onAnswerKey(
                    source, command.key, command.focused, command.down, command.repeats, command.modified,
                ) { id -> commit(id, selected, power, counter, elapsedMs, judge) }
                Command.Settle -> current.settle(source)
            }
            if (next === current) return rejected(InputStatus.IGNORED)
            state = next
            val started = if (current.beat == null) next.beat else null
            return Receipt(InputStatus.ACCEPTED, next, started)
        } finally {
            dispatching = false
        }
    }
}
