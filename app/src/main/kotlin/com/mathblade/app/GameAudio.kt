package com.mathblade.app

import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import java.util.Random
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Small procedural sound engine for game events.
 *
 * It is intentionally self-contained and does not touch the existing SfxEngine.
 * Audio failures are swallowed: sound must never affect gameplay.
 */
class GameAudio {
    companion object {
        private const val SAMPLE_RATE = 44100
        private const val TWO_PI = 2.0 * PI
        // 44100 samples/s * 0.5 s * 2 bytes = 44100 bytes (about 44 KB).
        private const val MAX_SAMPLES = 22050
        private val EMPTY = ByteArray(0)
    }

    private val lock = Any()
    private var track: AudioTrack? = null
    private val random = Random()

    // PCM prepared by tone()/noise() and consumed by withTrack().
    private var prepared: ByteArray = EMPTY

    private fun ensureTrack(): AudioTrack {
        track?.let { return it }
        val minBuffer = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val bufferSize = maxOf(minBuffer, MAX_SAMPLES * 2)
        val created = AudioTrack(
            AudioManager.STREAM_MUSIC,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize,
            AudioTrack.MODE_STREAM,
        )
        created.play()
        track = created
        return created
    }

    /** Lazily creates the track, writes the prepared PCM, and never throws. */
    private inline fun withTrack(enabled: Boolean, block: (ByteArray) -> Unit) {
        if (!enabled) return
        try {
            synchronized(lock) {
                ensureTrack()
                block(prepared)
            }
        } catch (e: Exception) {
            // Audio is best-effort; silently ignore any failure.
        }
    }

    private fun emit(enabled: Boolean, bytes: ByteArray) {
        synchronized(lock) {
            prepared = bytes
            withTrack(enabled) { data ->
                track?.write(data, 0, data.size)
            }
        }
    }

    /** Generates one waveform with a gentle amplitude decay. */
    private fun tone(
        freq: Double,
        durationMs: Int,
        volume: Float,
        wave: (phase: Double) -> Double,
    ): ByteArray {
        val samples = minOf((SAMPLE_RATE.toLong() * durationMs / 1000L).toInt(), MAX_SAMPLES)
        if (samples <= 0) return EMPTY
        val bytes = ByteArray(samples * 2)
        val step = TWO_PI * freq / SAMPLE_RATE
        var phase = 0.0
        for (i in 0 until samples) {
            val decay = 1.0 - 0.3 * (i.toDouble() / samples)
            writeSample(bytes, i, wave(phase) * volume * decay)
            phase += step
        }
        return bytes
    }

    /** Frequency sweep with optional tremolo, used for dramatic cues. */
    private fun sweep(
        startFreq: Double,
        endFreq: Double,
        durationMs: Int,
        volume: Float,
        wave: (phase: Double) -> Double,
        tremolo: Boolean = false,
    ): ByteArray {
        val samples = minOf((SAMPLE_RATE.toLong() * durationMs / 1000L).toInt(), MAX_SAMPLES)
        if (samples <= 0) return EMPTY
        val bytes = ByteArray(samples * 2)
        var phase = 0.0
        for (i in 0 until samples) {
            val t = i.toDouble() / samples
            val freq = startFreq + (endFreq - startFreq) * t
            phase += TWO_PI * freq / SAMPLE_RATE
            var amp = volume * (1.0 - 0.3 * t)
            if (tremolo) {
                amp *= 0.7 + 0.3 * sin(TWO_PI * 6.0 * (i.toDouble() / SAMPLE_RATE))
            }
            writeSample(bytes, i, wave(phase) * amp)
        }
        return bytes
    }

    /** Filtered white noise with exponential decay. */
    private fun noise(durationMs: Int, volume: Float): ByteArray {
        val samples = minOf((SAMPLE_RATE.toLong() * durationMs / 1000L).toInt(), MAX_SAMPLES)
        if (samples <= 0) return EMPTY
        val bytes = ByteArray(samples * 2)
        for (i in 0 until samples) {
            val t = i.toDouble() / samples
            val envelope = exp(-5.0 * t)
            val value = (random.nextDouble() * 2.0 - 1.0) * volume * envelope
            writeSample(bytes, i, value)
        }
        return bytes
    }

    private fun writeSample(bytes: ByteArray, index: Int, value: Double) {
        val pcm = (value * 32767.0).toInt().coerceIn(-32768, 32767)
        bytes[index * 2] = (pcm and 0xFF).toByte()
        bytes[index * 2 + 1] = ((pcm shr 8) and 0xFF).toByte()
    }

    private fun concat(vararg parts: ByteArray): ByteArray {
        var total = 0
        for (part in parts) total += part.size
        total = minOf(total, MAX_SAMPLES * 2)
        if (total <= 0) return EMPTY
        val result = ByteArray(total)
        var offset = 0
        for (part in parts) {
            if (offset >= total) break
            val length = minOf(part.size, total - offset)
            System.arraycopy(part, 0, result, offset, length)
            offset += length
        }
        return result
    }

    /** Bright rising three-note arpeggio. */
    fun playCorrect(enabled: Boolean) {
        if (!enabled) return
        val sine: (Double) -> Double = { sin(it) }
        emit(
            enabled,
            concat(
                tone(660.0, 60, 0.35f, sine),
                tone(880.0, 60, 0.35f, sine),
                tone(1320.0, 60, 0.35f, sine),
            ),
        )
    }

    /** Low descending sawtooth buzz. */
    fun playWrong(enabled: Boolean) {
        if (!enabled) return
        val saw: (Double) -> Double = { ((it / TWO_PI) % 1.0) * 2.0 - 1.0 }
        emit(enabled, sweep(140.0, 90.0, 180, 0.4f, saw))
    }

    /** Short noise hit; strength 0..1 scales loudness and length (40..140 ms). */
    fun playHit(enabled: Boolean, strength: Float) {
        if (!enabled) return
        val s = strength.coerceIn(0f, 1f)
        emit(enabled, noise((40 + 100 * s).toInt(), 0.15f + 0.7f * s))
    }

    /** Dramatic rising sweep with tremolo. */
    fun playPhase(enabled: Boolean) {
        if (!enabled) return
        val sine: (Double) -> Double = { sin(it) }
        emit(enabled, sweep(220.0, 660.0, 350, 0.4f, sine, tremolo = true))
    }

    /** Four-note major arpeggio. */
    fun playVictory(enabled: Boolean) {
        if (!enabled) return
        val sine: (Double) -> Double = { sin(it) }
        emit(
            enabled,
            concat(
                tone(523.0, 120, 0.4f, sine),
                tone(659.0, 120, 0.4f, sine),
                tone(784.0, 120, 0.4f, sine),
                tone(1047.0, 120, 0.4f, sine),
            ),
        )
    }

    /** Descending three-note minor phrase. */
    fun playDefeat(enabled: Boolean) {
        if (!enabled) return
        val sine: (Double) -> Double = { sin(it) }
        emit(
            enabled,
            concat(
                tone(392.0, 180, 0.4f, sine),
                tone(330.0, 180, 0.4f, sine),
                tone(262.0, 180, 0.4f, sine),
            ),
        )
    }

    /** Stops and releases the track; safe to call repeatedly. */
    fun release() {
        try {
            synchronized(lock) {
                track?.let { active ->
                    try {
                        active.stop()
                    } catch (e: Exception) {
                        // Ignore stop failures.
                    }
                    try {
                        active.release()
                    } catch (e: Exception) {
                        // Ignore release failures.
                    }
                }
                track = null
                prepared = EMPTY
            }
        } catch (e: Exception) {
            // Ignore any unexpected failure.
        }
    }
}
