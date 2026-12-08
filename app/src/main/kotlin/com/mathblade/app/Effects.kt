package com.mathblade.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.random.Random

/**
 * Combat "juice" engine: camera shake, hit flash, floating damage numbers
 * and a fixed-size particle pool. Effects respect the quality setting
 * (EffectsQuality from SettingsRepository): LOW disables particles,
 * MEDIUM uses fewer, HIGH is full. Pool objects are reused; the number
 * of simultaneous effects is capped.
 */

// ---- camera shake ----

/** Потолок амплитуды тряски: сильнее этого экран не ходит. */
private const val MAX_SHAKE_DP = 20f

/**
 * Тряска камеры. [shake] принимает амплитуду в dp — ту же величину, что
 * видно в коде вызова (`shake(6f)` — слабый удар, `shake(10f)` — сильный).
 *
 * Раньше параметр назывался strengthDp, но внутри трактовался как trauma
 * из диапазона 0..1 и зажимался в единицу: любой удар давал одинаковые
 * 18 dp. Теперь амплитуда задаётся напрямую, затухает экспоненциально и
 * два подряд удара не складываются в тряску по всему экрану.
 */
@Stable
class CameraShakeController {
    /** Текущая амплитуда в dp; затухает каждый кадр, пока > 0. */
    val magnitudeDp = mutableFloatStateOf(0f)
    val offsetX = mutableFloatStateOf(0f)
    val offsetY = mutableFloatStateOf(0f)

    /** Нормированная сила тряски (0..1) — для отладки и предпросмотра. */
    val trauma = mutableFloatStateOf(0f)

    /** Задаёт амплитуду тряски в dp. Значение больше нуля обязательно. */
    fun shake(strengthDp: Float) {
        if (strengthDp <= 0f) return
        val clamped = strengthDp.coerceAtMost(MAX_SHAKE_DP)
        // Сильный удар перекрывает слабый, слабый не гасит сильный.
        magnitudeDp.floatValue = maxOf(magnitudeDp.floatValue, clamped)
        trauma.floatValue = (magnitudeDp.floatValue / MAX_SHAKE_DP).coerceIn(0f, 1f)
    }

    fun tick(dtSeconds: Float, enabled: Boolean) {
        if (!enabled) {
            trauma.floatValue = 0f
            magnitudeDp.floatValue = 0f
            offsetX.floatValue = 0f
            offsetY.floatValue = 0f
            return
        }
        val m = magnitudeDp.floatValue
        if (m > 0.05f) {
            offsetX.floatValue = (Random.nextFloat() - 0.5f) * 2f * m
            offsetY.floatValue = (Random.nextFloat() - 0.5f) * 2f * m
            // Затухание ~0.2 с: удар чувствуется, но кадр не трясётся полсекунды.
            val decayed = m * (1f - (dtSeconds * 9f).coerceIn(0f, 1f))
            magnitudeDp.floatValue = if (decayed > 0.05f) decayed else 0f
            trauma.floatValue = (magnitudeDp.floatValue / MAX_SHAKE_DP).coerceIn(0f, 1f)
        } else {
            offsetX.floatValue = 0f
            offsetY.floatValue = 0f
            magnitudeDp.floatValue = 0f
            trauma.floatValue = 0f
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

/**
 * Localized radial contact flash drawn where a hit landed. The ring grows
 * and fades from the impact point; [trigger] re-arms the animation, and a
 * non-positive trigger keeps it invisible. Default modifier fills the parent
 * so callers can simply drop it into their stage Box.
 */
@Composable
fun ImpactFlash(
    trigger: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(trigger) {
        if (trigger > 0) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
        }
    }
    Canvas(modifier = modifier) {
        val p = progress.value
        if (p <= 0f || p >= 1f) return@Canvas
        val center = Offset(size.width * 0.5f, size.height * 0.45f)
        val base = minOf(size.width, size.height)
        val radius = base * (0.04f + 0.16f * p)
        val fade = (1f - p) * (1f - p)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    color.copy(alpha = 0.85f * fade),
                    color.copy(alpha = 0.25f * fade),
                    Color.Transparent
                ),
                center = center,
                radius = radius
            ),
            radius = radius,
            center = center
        )
        drawCircle(
            color = color.copy(alpha = 0.5f * fade),
            radius = radius,
            center = center,
            style = Stroke(width = 2.dp.toPx())
        )
    }
}

/**
 * Super-brief freeze frame: a semi-transparent vignette darkens the edges
 * and the scene scales down slightly, then snaps back. [trigger] re-arms the
 * effect; [durationMs] controls how long the hold lasts.
 */
@Composable
fun HitStopOverlay(
    trigger: Int,
    durationMs: Long,
    modifier: Modifier = Modifier
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(trigger) {
        if (trigger > 0 && durationMs > 0L) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(durationMs.coerceAtLeast(16L).toInt(), easing = LinearOutSlowInEasing))
        }
    }
    val p = progress.value
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val punch = if (p < 0.5f) p / 0.5f else (1f - p) / 0.5f
                val scale = 1f - 0.02f * punch
                scaleX = scale
                scaleY = scale
                alpha = 1f
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (p <= 0f || p >= 1f) return@Canvas
            val punch = if (p < 0.5f) p / 0.5f else (1f - p) / 0.5f
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.35f * punch)
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.45f),
                    radius = maxOf(size.width, size.height) * 0.75f
                )
            )
        }
    }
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
        var aliveAfter = 0
        for (p in pool) {
            if (!p.alive) continue
            p.life -= dtSeconds
            if (p.life <= 0f) {
                p.alive = false
                continue
            }
            aliveAfter++
            p.x += p.vx * dtSeconds
            p.y += p.vy * dtSeconds
            p.vy += dtSeconds * 0.6f
        }
        // Only bump when something survived: a frame that kills the last
        // particle leaves an empty pool and must not trigger another draw.
        if (aliveAfter > 0) version.intValue++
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

/**
 * One floating number: overshoots on entry (0.6 -> 1.2 -> 1.0), tilts
 * slightly and drifts upward with a per-item horizontal/vertical jitter so
 * simultaneous numbers do not overlap perfectly. The trailing [modifier]
 * is optional: existing two-argument calls still compile.
 */
@Composable
fun FloatingDamageText(
    item: FloatingDamageItem,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = remember(item.id) { Animatable(0f) }
    LaunchedEffect(item.id) {
        progress.animateTo(1f, tween(1100, easing = LinearOutSlowInEasing))
        onDone()
    }
    val p = progress.value
    // Squash & stretch: 0.6 -> 1.2 -> 1.0 with a small settle at the end.
    val scale = when {
        p < 0.18f -> 0.6f + (p / 0.18f) * 0.6f
        p < 0.34f -> 1.2f - ((p - 0.18f) / 0.16f) * 0.2f
        else -> 1f + (kotlin.math.sin((p - 0.34f) * 12f) * 0.02f * (1f - p))
    }
    val tilt = ((item.id % 5) - 2) * 1.6f
    val jitterX = (((item.id * 7) % 11) - 5) * 1.4f
    val jitterY = (abs(item.id) % 4) * 2.5f
    Box(
        modifier = modifier.graphicsLayer {
            alpha = if (p < 0.75f) 1f else (1f - (p - 0.75f) / 0.25f).coerceIn(0f, 1f)
            translationX = jitterX
            translationY = -(70.dp.toPx()) * p - jitterY
            scaleX = scale
            scaleY = scale
            rotationZ = tilt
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
