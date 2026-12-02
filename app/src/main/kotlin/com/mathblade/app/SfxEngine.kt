package com.mathblade.app

import android.media.AudioManager
import android.media.ToneGenerator

/**
 * Lightweight synthesized sound engine: no audio assets required. Every
 * effect is a short system tone with its own duration; all sounds respect
 * the player settings (sfxEnabled / musicEnabled gates the future music
 * channel). Safe on any device: a failed ToneGenerator disables audio
 * silently for the session.
 */
class SfxEngine {

    @Volatile
    private var generator: ToneGenerator? = create()

    private fun create(): ToneGenerator? = try {
        ToneGenerator(AudioManager.STREAM_MUSIC, 80)
    } catch (_: Exception) {
        null
    }

    fun release() {
        try {
            generator?.release()
        } catch (_: Exception) {
            // already released
        }
        generator = null
    }

    private fun tone(tone: Int, durationMs: Int, enabled: Boolean) {
        if (!enabled) return
        val g = generator ?: return
        try {
            g.startTone(tone, durationMs)
        } catch (_: Exception) {
            generator = create()
        }
    }

    /** Short confident blip: correct answer / deploy. */
    fun correct(enabled: Boolean) = tone(ToneGenerator.TONE_PROP_BEEP, 120, enabled)

    /** Low double buzz: wrong answer. */
    fun wrong(enabled: Boolean) = tone(ToneGenerator.TONE_PROP_NACK, 220, enabled)

    /** Crisp confirmation: card deployed. */
    fun deploy(enabled: Boolean) = tone(ToneGenerator.TONE_PROP_ACK, 90, enabled)

    /** Heavy thud: tower damage. */
    fun towerHit(enabled: Boolean) = tone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 160, enabled)

    /** Long alarm: a tower fell. */
    fun towerDown(enabled: Boolean) = tone(ToneGenerator.TONE_SUP_ERROR, 420, enabled)

    /** Rising chime: boss phase change. */
    fun phase(enabled: Boolean) = tone(ToneGenerator.TONE_SUP_CONFIRM, 200, enabled)

    /** Fanfare-ish triple beep: victory. */
    fun victory(enabled: Boolean) = tone(ToneGenerator.TONE_PROP_BEEP2, 350, enabled)

    /** Low tone: defeat. */
    fun defeat(enabled: Boolean) = tone(ToneGenerator.TONE_SUP_RINGBACKTONE, 400, enabled)
}
