package com.mathblade.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.random.Random

/**
 * Combat "juice" engine: camera shake, hit flash, floating damage numbers
 * and a fixed-size particle pool. Effects respect the quality setting
 * (EffectsQuality from SettingsRepository): LOW disables particles,
 * MEDIUM uses fewer, HIGH is full. Pool objects are reused; the number
 * of simultaneous effects is capped.
 */

// ---- camera shake ----

@Stable
class CameraShakeController {
    /** Current shake magnitude in dp; decays every frame while > 0. */
    val magnitudeDp = mutableFloatStateOf(0f)
    val offsetX = mutableFloatStateOf(0f)
    val offsetY = mutableFloatStateOf(0f)

    /** A stronger request wins; repeated triggers extend the shake. */
    fun shake(strengthDp: Float) {
        if (strengthDp > magnitudeDp.floatValue) {
            magnitudeDp.floatValue = strengthDp
        }
    }

    fun tick(dtSeconds: Float, enabled: Boolean) {
        val m = magnitudeDp.floatValue
        if (enabled && m > 0.05f) {
            offsetX.floatValue = (Random.nextFloat() - 0.5f) * 2f * m
            offsetY.floatValue = (Random.nextFloat() - 0.5f) * 2f * m
            val decayed = m * (1f - dtSeconds * 6f)
            magnitudeDp.floatValue = if (decayed > 0f) decayed else 0f
        } else {
            offsetX.floatValue = 0f
            offsetY.floatValue = 0f
            magnitudeDp.floatValue = 0f
        }
    }
}

@Composable
fun rememberCameraShake(enabled: Boolean): CameraShakeController {
    val controller = remember { CameraShakeController() }

    LaunchedEffect(controller, enabled) {
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val dt = (now - last).coerceAtLeast(1L) / 1_000_000_000f
                last = now
                controller.tick(dt, enabled)
            }
        }
    }

    return controller
}

fun Modifier.cameraShake(controller: CameraShakeController): Modifier = this.graphicsLayer {
    translationX = controller.offsetX.floatValue
    translationY = controller.offsetY.floatValue
}

// ---- hit flash ----

/**
 * Full-screen color flash that fades out in [durationMs]. Re-arms when
 * [trigger] changes; trigger <= 0 keeps it invisible.
 */
@Composable
fun FlashOverlay(
    trigger: Int,
    strength: Float,
    durationMs: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(trigger) {
        if (trigger > 0) {
            alpha.snapTo(strength)
            alpha.animateTo(0f, tween(durationMs))
        }
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha.value }
            .background(color)
    )
}

// ---- particles ----

/** One particle in normalized (0..1) coordinates; a pooled, mutable object. */
class Particle {
    var alive: Boolean = false
    var x: Float = 0.5f
    var y: Float = 0.5f
    var vx: Float = 0f
    var vy: Float = 0f
    var life: Float = 0f
    var maxLife: Float = 1f
    var color: Color = Color.White
}

/**
 * Fixed-size particle pool: no per-burst allocation, at most
 * [poolSize] objects ever exist (the cursor recycles the oldest slot).
 */
class ParticleSystem(poolSize: Int) {
    private val pool: List<Particle> = List(poolSize) { Particle() }
    private var cursor: Int = 0
    private var version = mutableIntStateOf(0)

    fun burst(center: Offset, countRequest: Int, palette: List<Color>) {
        if (palette.isEmpty()) return
        var count = countRequest
        while (count > 0) {
            val p = pool[cursor]
            cursor = (cursor + 1) % pool.size
            p.alive = true
            p.x = center.x
            p.y = center.y
            val angle = Random.nextFloat() * 2f * Math.PI.toFloat()
            val speed = 0.15f + Random.nextFloat() * 0.25f
            p.vx = kotlin.math.cos(angle) * speed
            p.vy = kotlin.math.sin(angle) * speed - 0.15f
            p.maxLife = 0.35f + Random.nextFloat() * 0.3f
            p.life = p.maxLife
            p.color = palette[Random.nextInt(palette.size)]
            count--
        }
        version.intValue++
    }

    fun tick(dtSeconds: Float) {
        var hadAlive = false
        for (p in pool) {
            if (p.alive) {
                hadAlive = true
                break
            }
        }
        for (p in pool) {
            if (!p.alive) continue
            p.life -= dtSeconds
            if (p.life <= 0f) {
                p.alive = false
                continue
            }
            p.x += p.vx * dtSeconds
            p.y += p.vy * dtSeconds
            p.vy += dtSeconds * 0.6f
        }
        if (hadAlive) version.intValue++
    }

    fun forEachAlive(block: (Particle) -> Unit) {
        for (p in pool) {
            if (p.alive) block(p)
        }
    }

    val versionValue: Int
        get() = version.intValue
}

/** Particle burst size for a quality setting. */
fun particleBurstCount(quality: EffectsQuality): Int = when (quality) {
    EffectsQuality.LOW -> 0
    EffectsQuality.MEDIUM -> 10
    EffectsQuality.HIGH -> 20
}

fun particlePoolSize(quality: EffectsQuality): Int = when (quality) {
    EffectsQuality.LOW -> 8
    EffectsQuality.MEDIUM -> 24
    EffectsQuality.HIGH -> 40
}

@Composable
fun rememberParticleSystem(quality: EffectsQuality): ParticleSystem =
    remember(quality) { ParticleSystem(particlePoolSize(quality)) }

/**
 * Draws the particle system over the battle stage. [burstTrigger] > 0
 * spawns a burst at [burstCenter]; the tick loop runs every frame but
 * does nothing while the pool is empty.
 */
@Composable
fun ParticleLayer(
    system: ParticleSystem,
    burstTrigger: Int,
    burstCenter: Offset,
    burstCount: Int,
    palette: List<Color>,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(burstTrigger) {
        if (burstTrigger > 0 && burstCount > 0) {
            system.burst(burstCenter, burstCount, palette)
        }
    }
    LaunchedEffect(system) {
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val dt = (now - last).coerceAtLeast(1L) / 1_000_000_000f
                last = now
                system.tick(dt)
            }
        }
    }
    Canvas(modifier = modifier) {
        system.versionValue
        system.forEachAlive { p ->
            val fade = (p.life / p.maxLife).coerceIn(0f, 1f)
            drawCircle(
                color = p.color.copy(alpha = fade),
                radius = size.minDimension * 0.018f * (0.6f + 0.4f * fade),
                center = Offset(p.x * size.width, p.y * size.height)
            )
        }
    }
}

// ---- floating damage numbers ----

data class FloatingDamageItem(val id: Int, val text: String)

/** Cap of simultaneous floating numbers; overflow drops the oldest. */
object FloatingDamagePool {
    const val MAX_ITEMS: Int = 6
}

@Composable
fun FloatingDamageText(
    item: FloatingDamageItem,
    onDone: () -> Unit
) {
    val progress = remember(item.id) { Animatable(0f) }
    LaunchedEffect(item.id) {
        progress.animateTo(1f, tween(1100, easing = LinearOutSlowInEasing))
        onDone()
    }
    val p = progress.value
    Box(
        modifier = Modifier.graphicsLayer {
            alpha = if (p < 0.75f) 1f else (1f - (p - 0.75f) / 0.25f).coerceIn(0f, 1f)
            translationY = -(70.dp.toPx()) * p
        }
    ) {
        Text(
            text = item.text,
            color = Color(0xFFFFD66B),
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
