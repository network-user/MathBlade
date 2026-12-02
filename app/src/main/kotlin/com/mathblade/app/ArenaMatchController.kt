package com.mathblade.app

import android.os.SystemClock
import com.mathblade.core.ArenaLane
import com.mathblade.core.ArenaMatch
import com.mathblade.core.ArenaSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * App-side wrapper of the arena engine: a fixed-rate ticker, answer
 * timing, UI snapshot. The engine lives in :core and is serializable.
 */
class ArenaMatchController(
    seed: Long,
    botProfileId: String,
    playerDeck: List<String>,
    playerRating: Int,
    botRating: Int
) {
    private val match = ArenaMatch(seed, botProfileId, playerDeck, playerRating, botRating)
    private var problemShownAtMs = 0L

    private val _ui = MutableStateFlow(match.snapshot())
    val ui: StateFlow<ArenaSnapshot> = _ui.asStateFlow()

    val botId: String = botProfileId
    val playerRating: Int = playerRating
    val botRating: Int = botRating

    fun tick() {
        match.advance(33L)
        _ui.value = match.snapshot()
    }

    fun selectCard(handIndex: Int, lane: ArenaLane): Boolean {
        val ok = match.selectCard(handIndex, lane)
        if (ok) problemShownAtMs = SystemClock.elapsedRealtime()
        _ui.value = match.snapshot()
        return ok
    }

    fun cancelPending() {
        match.cancelPending()
        _ui.value = match.snapshot()
    }

    /** 0 = deployed; 2 = wrong answer / blank. */
    fun submitAnswer(answerText: String?, quotientText: String?, remainderText: String?): Int {
        if (match.pendingProblem() == null) return 2
        val elapsed = SystemClock.elapsedRealtime() - problemShownAtMs
        val answer = com.mathblade.core.parseAnswer(answerText)
        val quotient = com.mathblade.core.parseAnswer(quotientText)
        val remainder = com.mathblade.core.parseAnswer(remainderText)
        val deployed = match.submitAnswer(answer, quotient, remainder, elapsed)
        _ui.value = match.snapshot()
        return if (deployed) 0 else 2
    }
}
