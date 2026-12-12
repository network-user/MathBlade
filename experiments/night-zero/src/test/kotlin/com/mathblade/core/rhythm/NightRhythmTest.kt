package com.mathblade.core.rhythm

import org.junit.Assert.*
import org.junit.Test

class NightRhythmTest {
    // Only the synchronous test fixture may default to the current id.
    private fun NightRhythm.type(n: Int) = type(n, id)
    private fun NightRhythm.select(move: Move) = select(move, id)
    private fun NightRhythm.backspace() = backspace(id)
    private fun NightRhythm.undo() = undo(id)
    private val first = NightRhythm(TurnId(17, 0), Arena.BRIDGE, 40, 120)
    private fun NightRhythm.play(move: Move = selected, elapsed: Long? = null) =
        commit(id, move, elapsedMs = elapsed) { _, entered -> entered == 12 }
    private fun NightRhythm.solve(move: Move) = type(1).type(2).play(move)
    private fun NightRhythm.key(
        key: LocalKey, focused: Boolean = true, down: Boolean = true, repeats: Int = 0,
        modified: Boolean = false, source: TurnId = id,
    ) = onAnswerKey(source, key, focused, down, repeats, modified) { play() }

    @Test fun noSubmissionOrLengthHintWhenTypingEvenTheCorrectNumber() {
        var asks = 0
        val judge: (TurnId, Int) -> Boolean = { _, value -> asks++; value == 12 }
        assertSame(first, first.commit(first.id, judge = judge))
        assertSame(first, first.type(-1))
        assertSame(first, first.type(12))
        assertSame(first, first.backspace())
        val typed = first.type(1).type(2).type(9).type(8).type(7).type(6)
        assertEquals("12987", typed.digits)
        assertNull(typed.beat)
        assertEquals(0, asks)
        val edited = typed.backspace().backspace().backspace()
        assertEquals("12", edited.digits)
        assertEquals(Cue.SHATTER, edited.commit(first.id, Move.BREAK, judge = judge).beat!!.cue)
        assertEquals(1, asks)
    }

    @Test fun zeroIsEligibleAndPlaceValueSurvivesEdits() {
        val zero = first.type(0)
        assertTrue(zero.canCommit)
        assertTrue(zero.commit(first.id) { _, n -> n == 0 }.beat!!.solved)
        assertEquals("001", zero.type(0).type(1).type(9).backspace().digits)
    }

    @Test fun tapAndEnterProduceTheSameImmediateBeat() {
        val ready = first.select(Move.BREAK).type(1).type(2)
        val tap = ready.play(Move.BREAK)
        assertEquals(tap, ready.key(LocalKey.ENTER))
        assertEquals(tap, ready.key(LocalKey.NUMPAD_ENTER))
        val beat = requireNotNull(tap.beat)
        assertEquals(Stage.WINDUP, beat.stage(0))
        assertEquals(Stage.CONTACT, beat.stage(90))
        assertEquals(Stage.RECOVER, beat.stage(160))
        assertEquals(Stage.DONE, beat.stage(310))
        assertEquals(Stage.CONTACT, beat.stage(0, true))
        assertEquals(Stage.DONE, beat.stage(90, true))
    }

    @Test fun onlyPlainFocusedNonRepeatedKeyDownIsHandled() {
        val ready = first.type(1).type(2)
        assertSame(ready, ready.key(LocalKey.OTHER))
        assertSame(ready, ready.key(LocalKey.ENTER, focused = false))
        assertSame(ready, ready.key(LocalKey.ENTER, down = false))
        assertSame(ready, ready.key(LocalKey.ENTER, repeats = 1))
        assertSame(ready, ready.key(LocalKey.BACKSPACE, modified = true))
        assertSame(ready, ready.key(LocalKey.ENTER, source = TurnId(42,0)))
        assertSame(first, first.key(LocalKey.ENTER))
        assertEquals("1", ready.key(LocalKey.BACKSPACE).digits)
    }

    @Test fun staleOrDuplicateCallbacksCannotDealDamageOrConsumeANewAnswer() {
        val confirmed = first.solve(Move.BREAK)
        assertSame(confirmed, confirmed.type(4))
        assertSame(confirmed, confirmed.select(Move.GUARD))
        assertSame(confirmed, confirmed.backspace())
        assertSame(confirmed, confirmed.key(LocalKey.ENTER))
        assertSame(confirmed, confirmed.commit(first.id) { _, _ -> error("repeat") })
        val second = confirmed.settle(first.id).type(1)
        assertSame(second, second.settle(first.id))
        assertSame(second, second.commit(first.id) { _, _ -> error("stale") })
        val rerun = confirmed.copy(id = TurnId(18, 0), beat = confirmed.beat!!.copy(id = TurnId(18, 0)))
        assertSame(rerun, rerun.settle(first.id))
    }

    @Test fun groupsFollowedByRiposteAndStrikeBeatBlindTapping() {
        val smash = first.solve(Move.BREAK)
        assertEquals(Cue.SHATTER, smash.beat!!.cue)
        val defend = smash.settle(smash.id).solve(Move.GUARD)
        val riposte = requireNotNull(defend.beat)
        assertEquals(Cue.RIPOSTE, riposte.cue)
        assertEquals(Stage.RECOVER, riposte.stage(320))
        val strike = defend.settle(defend.id).solve(Move.STRIKE)
        assertEquals(Cue.RELEASE, strike.beat!!.cue)
        assertFalse(strike.charged)
        assertEquals(69, strike.foeHp)
        var spam = first
        repeat(3) { spam = spam.solve(Move.STRIKE).settle(spam.id) }
        assertEquals(99, spam.foeHp)
        assertEquals(strike.hp, spam.hp)
    }

    @Test fun gateAndBridgeTeachDifferentPatterns() {
        val gate = first.copy(arena = Arena.GATE)
        assertEquals(Intent.OPEN, gate.intent)
        assertEquals(Intent.SHIELD, first.intent)
        assertTrue(gate.solve(Move.STRIKE).foeHp < gate.solve(Move.BREAK).foeHp)
        assertTrue(first.solve(Move.BREAK).foeHp < first.solve(Move.STRIKE).foeHp)
        val gateThird = gate.copy(id = TurnId(17,2))
        assertEquals(Intent.SHIELD, gateThird.intent)
    }

    @Test fun mistypedAnswerQueuesOnlyItsOwnTurnAndNeverGrantsAFreeBlock() {
        val window = first.copy(id = TurnId(17, 2), charged = true, combo = 2)
        val miss = window.type(5).play(Move.GUARD)
        val missBeat = requireNotNull(miss.beat)
        assertEquals(Cue.MISS, missBeat.cue)
        assertEquals(0, missBeat.dealt)
        assertEquals(30, miss.hp)
        assertEquals(0, miss.combo)
        assertFalse(miss.charged)
        assertEquals(listOf(2), miss.settle(miss.id).missedTurns)
    }

    @Test fun speedChangesOnlyAnOptionalEffect() {
        val ready = first.copy(combo = 1).type(1).type(2)
        val fast = ready.play(elapsed = 1200)
        val slow = ready.play(elapsed = Long.MAX_VALUE)
        val flare = requireNotNull(fast.beat)
        assertTrue(flare.quickFlare)
        assertFalse(slow.beat!!.quickFlare)
        assertEquals(slow, fast.copy(beat = flare.copy(quickFlare = false)))
        assertEquals(slow, ready.play())
    }

    @Test fun defeatAndVictoryDoNotAllowAnotherHitOrAdvanceTwice() {
        val outcomes = listOf(first.copy(foeHp = 1).solve(Move.BREAK), first.copy(hp = 1).type(4).play())
        for (impact in outcomes) {
            assertTrue(impact.over)
            assertFalse(impact.finished)
            val landed = requireNotNull(impact.beat)
            assertEquals(1, landed.dealt + landed.received)
            val end = impact.settle(impact.id)
            assertTrue(end.finished)
            assertSame(end, end.settle(end.id))
            assertSame(end, end.type(2))
            assertSame(end, end.key(LocalKey.ENTER))
        }
    }

    @Test fun undoRestoresAnAccidentallyErasedDigitButNeverAnOldTurn() {
        val edited = first.type(1).type(2).backspace()
        assertEquals("12", edited.undo().digits)
        assertSame(edited, edited.undo(TurnId(18, 0)))
        val impact = edited.undo().play()
        assertSame(impact, impact.undo())
        val following = impact.settle(impact.id)
        assertSame(following, following.undo())
        assertSame(following, following.type(3, impact.id))
        assertSame(following, following.select(Move.BREAK, impact.id))
        val newEntry = following.type(2)
        assertSame(newEntry, newEntry.backspace(impact.id))
        var bounded = first
        repeat(30) { bounded = bounded.type(8).backspace() }
        assertEquals(12, bounded.undoStack.size)
    }

    @Test fun tapChangesTheSelectedMoveAndEnterRepeatsItOnlyWithNewDigits() {
        val impact = first.select(Move.BREAK).solve(Move.GUARD)
        assertEquals(Move.GUARD, impact.selected)
        assertEquals(impact.selected, impact.beat!!.move)
        val ready = impact.settle(impact.id)
        assertEquals(Move.GUARD, ready.selected)
        assertSame(ready, ready.key(LocalKey.ENTER))
        val next = ready.type(1).type(2).key(LocalKey.ENTER)
        assertEquals(Cue.RIPOSTE, next.beat!!.cue)
    }

    @Test fun twoCallbacksCapturedOnTheSameFrameCanOnlyStartOneAttack() {
        val checks = java.util.concurrent.atomic.AtomicInteger()
        val driver = NightController(first.type(1).type(2)) { _,n ->
            checks.incrementAndGet()
            n == 12
        }
        val shown = driver.state
        val enter = Command.Key(LocalKey.ENTER, true, true, 0, false)
        val ready = java.util.concurrent.CyclicBarrier(2)
        val pool = java.util.concurrent.Executors.newFixedThreadPool(2)
        try {
            val jobs = listOf(enter,Command.Tap(Move.BREAK)).map { action ->
                pool.submit<Receipt> {
                    ready.await(3, java.util.concurrent.TimeUnit.SECONDS)
                    driver.send(shown.id, action)
                }
            }
            val replies = jobs.map { it.get(4,java.util.concurrent.TimeUnit.SECONDS) }
            val winner = replies.single { it.started != null }
            assertEquals(1, checks.get())
            val started = requireNotNull(winner.started)
            assertEquals(started.move, driver.state.selected)
            assertEquals(120 - started.dealt, driver.state.foeHp)
            assertEquals(1, replies.count { it.status == InputStatus.LOCKED })
            assertNull(driver.send(shown.id, Command.Settle).started)
            assertEquals(InputStatus.STALE, driver.send(shown.id, enter).status)
            assertEquals(InputStatus.STALE, driver.send(shown.id, Command.Settle).status)
            assertEquals(1, checks.get())
        } finally {
            pool.shutdownNow()
        }
    }

    @Test fun callbacksDuringValidationCannotReenterTheOwner() {
        lateinit var driver: NightController
        driver = NightController(first.type(1).type(2)) { id, _ ->
            val nested = driver.send(id,Command.Tap(Move.BREAK))
            assertEquals(InputStatus.LOCKED, nested.status)
            assertNull(nested.started)
            true
        }
        assertEquals(Move.STRIKE,driver.send(first.id,Command.Tap(Move.STRIKE)).started!!.move)
        assertNull(driver.send(first.id,Command.Tap(Move.BREAK)).started)
    }

    @Test fun unsignedInputReportsLimitsInsteadOfSendingOrTruncatingAnAnswer() {
        var asks = 0
        val driver = NightController(first) { _,_ -> asks++; true }
        assertEquals(InputStatus.EMPTY, driver.send(first.id,Command.Tap(Move.GUARD)).status)
        assertEquals(InputStatus.INVALID_DIGIT,driver.send(first.id,Command.Digit(-1)).status)
        repeat(5) { driver.send(first.id,Command.Digit(it)) }
        val before = driver.state
        val sixth = driver.send(first.id,Command.Digit(9))
        assertEquals(InputStatus.FULL,sixth.status)
        assertSame(before,sixth.state)
        assertEquals("01234",driver.state.digits)
        assertEquals(0,asks)
        assertNull(sixth.started)
        assertEquals("0123",driver.send(first.id,Command.Erase).state.digits)
        assertEquals("01234",driver.send(first.id,Command.Undo).state.digits)
    }

    @Test fun aRestoredInFlightBeatIsNotAnInstructionToStartItAgain() {
        val snapshot = first.solve(Move.BREAK)
        val owner = NightController(snapshot) { _,_ -> error("already judged") }
        val repeat = owner.send(snapshot.id,Command.Tap(Move.BREAK))
        assertNull(repeat.started)
        val completion = owner.send(snapshot.id,Command.Settle)
        assertNull(completion.started)
        assertEquals(1,completion.state.id.index)
        assertEquals(snapshot.foeHp,owner.state.foeHp)
    }
}
