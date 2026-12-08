package com.mathblade.app

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.mathblade.core.CombatAnimationState
import com.mathblade.core.Operation
import kotlin.math.sin

/**
 * Атмосфера и сцена боя.
 *
 * Сцена собрана из слоёв глубины: небо, дальние горы, средние горы,
 * туман у горизонта, земля с камнями и травой, платформа под дерущимися.
 * Слои отличаются насыщенностью и размытостью силуэта, поэтому картинка
 * читается как объёмная, а не как плоская заливка.
 *
 * Палитра региона задаёт четыре цвета: небо, дальний хребет, землю и
 * акцент (светило). Все остальные оттенки выводятся из них.
 */

private val NightInk = Color(0xFF0B0F17)
private val StarGold = Color(0xFFF5D98A)
private val LineInk = Color(0xFF0A0D13)

/** Набор цветов одного региона. */
private data class RegionPalette(
    val sky: List<Color>,
    val ridgeFar: Color,
    val ridgeMid: Color,
    val ground: Color,
    val groundLight: Color,
    val accent: Color
)

private fun paletteFor(regionId: Int): RegionPalette = when (regionId) {
    1 -> RegionPalette(
        sky = listOf(Color(0xFF0E1F33), Color(0xFF254A63), Color(0xFF3D6E74), Color(0xFF1B3A2C)),
        ridgeFar = Color(0xFF2A4A63),
        ridgeMid = Color(0xFF1B3A44),
        ground = Color(0xFF1F4A32),
        groundLight = Color(0xFF2F6642),
        accent = Color(0xFF8FD18A)
    )
    2 -> RegionPalette(
        sky = listOf(Color(0xFF241428), Color(0xFF4A3040), Color(0xFF7A4A4A), Color(0xFF2A1E28)),
        ridgeFar = Color(0xFF5A3A4E),
        ridgeMid = Color(0xFF3A2A3A),
        ground = Color(0xFF4A3A28),
        groundLight = Color(0xFF6A5238),
        accent = Color(0xFFF0C272)
    )
    3 -> RegionPalette(
        sky = listOf(Color(0xFF0C1A2A), Color(0xFF1C3548), Color(0xFF2F5A6A), Color(0xFF16262E)),
        ridgeFar = Color(0xFF25495C),
        ridgeMid = Color(0xFF17323E),
        ground = Color(0xFF2C4A55),
        groundLight = Color(0xFF3E6470),
        accent = Color(0xFF8ADDDD)
    )
    4 -> RegionPalette(
        sky = listOf(Color(0xFF2A1408), Color(0xFF5A2A14), Color(0xFF8A4A1C), Color(0xFF241408)),
        ridgeFar = Color(0xFF6A3418),
        ridgeMid = Color(0xFF3E2010),
        ground = Color(0xFF4A2A12),
        groundLight = Color(0xFF6E421E),
        accent = Color(0xFFF0A050)
    )
    else -> RegionPalette(
        sky = listOf(Color(0xFF150826), Color(0xFF2E1044), Color(0xFF52246E), Color(0xFF1A0A2C)),
        ridgeFar = Color(0xFF3A2058),
        ridgeMid = Color(0xFF24123A),
        ground = Color(0xFF2E1E44),
        groundLight = Color(0xFF422C5E),
        accent = Color(0xFFD2A8FF)
    )
}

private class VsPaths {
    val far = Path()
    val mid = Path()
    val near = Path()
    val tuft = Path()
}

/**
 * Фон сцены: небо, два хребта, туман, земля и звёздная пыль.
 * [content] рисуется поверх — туда попадают герой и монстр.
 */
@Composable
fun VectorAtmosphere(
    regionId: Int,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = remember(regionId) { paletteFor(regionId) }
    val paths = remember { VsPaths() }
    val drift by rememberInfiniteTransition(label = "sky-drift").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(11_000, easing = LinearEasing), RepeatMode.Restart),
        label = "drift"
    )
    val sway by rememberInfiniteTransition(label = "grass-sway").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3_200, easing = LinearEasing), RepeatMode.Reverse),
        label = "sway"
    )

    Box(modifier = modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val horizon = h * 0.64f

            // --- небо: четыре полосы, верх темнее ---
            drawRect(brush = Brush.verticalGradient(palette.sky))

            // Светило с мягким ореолом.
            val sunX = w * 0.76f
            val sunY = h * 0.16f
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(palette.accent.copy(alpha = 0.34f), Color.Transparent),
                    center = Offset(sunX, sunY),
                    radius = w * 0.34f
                ),
                radius = w * 0.34f,
                center = Offset(sunX, sunY)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color.White.copy(alpha = 0.90f), palette.accent.copy(alpha = 0.65f), Color.Transparent),
                    center = Offset(sunX, sunY),
                    radius = w * 0.070f
                ),
                radius = w * 0.070f,
                center = Offset(sunX, sunY)
            )

            // Звёзды: псевдослучайные, но детерминированные по индексу.
            repeat(34) { i ->
                val x = ((i * 97 + drift * 17f) % 100) / 100f * w
                val y = ((i * 53) % 60) / 100f * horizon
                val r = w * (0.0012f + (i % 4) * 0.0007f)
                val alpha = 0.16f + (i % 5) * 0.09f
                drawCircle(Color.White.copy(alpha = alpha), r, Offset(x, y))
            }

            // --- дальний хребет: низкий контраст, размытый силуэт ---
            paths.far.reset()
            paths.far.moveTo(0f, horizon)
            paths.far.quadraticTo(w * 0.18f, horizon - h * 0.17f, w * 0.36f, horizon - h * 0.055f)
            paths.far.quadraticTo(w * 0.52f, horizon - h * 0.21f, w * 0.70f, horizon - h * 0.045f)
            paths.far.quadraticTo(w * 0.86f, horizon - h * 0.15f, w, horizon - h * 0.075f)
            paths.far.lineTo(w, h)
            paths.far.lineTo(0f, h)
            paths.far.close()
            drawPath(paths.far, palette.ridgeFar.copy(alpha = 0.62f))

            // --- средний хребет: темнее и ближе ---
            paths.mid.reset()
            paths.mid.moveTo(0f, horizon + h * 0.035f)
            paths.mid.quadraticTo(w * 0.26f, horizon - h * 0.085f, w * 0.50f, horizon + h * 0.02f)
            paths.mid.quadraticTo(w * 0.74f, horizon - h * 0.055f, w, horizon + h * 0.045f)
            paths.mid.lineTo(w, h)
            paths.mid.lineTo(0f, h)
            paths.mid.close()
            drawPath(paths.mid, palette.ridgeMid.copy(alpha = 0.88f))

            // --- туман у горизонта: растворяет стык хребтов и земли ---
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(
                        Color.Transparent,
                        palette.accent.copy(alpha = 0.12f),
                        Color.Transparent
                    ),
                    startY = horizon - h * 0.06f,
                    endY = horizon + h * 0.12f
                ),
                topLeft = Offset(0f, horizon - h * 0.06f),
                size = Size(w, h * 0.18f)
            )

            // --- земля: два тона плюс светлая кромка ---
            paths.near.reset()
            paths.near.moveTo(0f, horizon + h * 0.10f)
            paths.near.quadraticTo(w * 0.40f, horizon + h * 0.04f, w, horizon + h * 0.12f)
            paths.near.lineTo(w, h)
            paths.near.lineTo(0f, h)
            paths.near.close()
            drawPath(
                paths.near,
                Brush.verticalGradient(
                    listOf(palette.groundLight, palette.ground),
                    startY = horizon + h * 0.06f,
                    endY = h
                )
            )
            drawLine(
                color = palette.accent.copy(alpha = 0.32f),
                start = Offset(0f, horizon + h * 0.10f),
                end = Offset(w, horizon + h * 0.12f),
                strokeWidth = 3f
            )

            // Камни на земле: эллипсы с бликом.
            repeat(9) { i ->
                val x = w * (0.08f + 0.10f * i)
                val y = horizon + h * (0.16f + 0.045f * (i % 3))
                val rw = w * (0.024f + 0.012f * (i % 3))
                drawOval(
                    color = palette.groundLight.copy(alpha = 0.55f),
                    topLeft = Offset(x - rw, y - rw * 0.32f),
                    size = Size(rw * 2f, rw * 0.64f)
                )
                drawOval(
                    color = Color.Black.copy(alpha = 0.20f),
                    topLeft = Offset(x - rw, y - rw * 0.32f),
                    size = Size(rw * 2f, rw * 0.64f),
                    style = Stroke(1.4f)
                )
            }

            // Трава: короткие дуги, качаются.
            repeat(26) { i ->
                val x = w * (0.02f + 0.037f * i)
                val baseY = horizon + h * (0.20f + 0.02f * (i % 4))
                val lean = sin((sway * 6.28f + i * 0.7f).toDouble()).toFloat() * w * 0.008f
                paths.tuft.reset()
                paths.tuft.moveTo(x, baseY)
                paths.tuft.quadraticTo(x + lean, baseY - h * 0.030f, x + lean * 2.2f, baseY - h * 0.052f)
                drawPath(
                    paths.tuft,
                    palette.accent.copy(alpha = 0.42f),
                    style = Stroke(w * 0.0042f)
                )
            }
        }
        content()
    }
}

/**
 * Сцена боя: герой слева, монстр справа, оба стоят на земле.
 * Между ними — тонкая линия противостояния, которая слегка пульсирует.
 */
@Composable
fun VectorBattleStage(
    regionId: Int,
    monsterId: String,
    operation: Operation,
    armorId: String,
    swordId: String,
    animation: CombatAnimationState,
    showHit: Boolean,
    phase: Int = 1,
    modifier: Modifier = Modifier
) {
    val bob by rememberInfiniteTransition(label = "stage-bob").animateFloat(
        initialValue = 0f, targetValue = -5f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Reverse),
        label = "stage-bob"
    )
    val pulse by rememberInfiniteTransition(label = "stage-pulse").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Reverse),
        label = "stage-pulse"
    )

    VectorAtmosphere(regionId, modifier) {
        // Линия противостояния на земле.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val y = size.height * 0.86f
            drawLine(
                brush = Brush.horizontalGradient(
                    listOf(
                        Color.Transparent,
                        GameColors.gold.copy(alpha = 0.10f + pulse * 0.10f),
                        GameColors.gold.copy(alpha = 0.10f + pulse * 0.10f),
                        Color.Transparent
                    )
                ),
                start = Offset(size.width * 0.18f, y),
                end = Offset(size.width * 0.82f, y),
                strokeWidth = 2.5f
            )
        }
        LivingHero(
            armorId = armorId,
            swordId = swordId,
            animation = animation,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset(x = 10.dp, y = (bob - 12f).dp)
        )
        LivingCreature(
            monsterId = monsterId,
            operation = operation,
            hurt = showHit,
            phase = phase,
            dying = animation == CombatAnimationState.ENEMY_DYING,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = (-8f).dp, y = (bob * 0.5f - 10f).dp)
        )
    }
}

/** Совместимость: прежний вызов героя без монстра. */
@Composable
fun VectorHero(
    armorId: String,
    swordId: String,
    animation: CombatAnimationState,
    modifier: Modifier = Modifier
) {
    LivingHero(armorId = armorId, swordId = swordId, animation = animation, modifier = modifier)
}

/** Совместимость: прежний вызов существа. */
@Composable
fun VectorCreature(
    monsterId: String,
    operation: Operation,
    hurt: Boolean,
    phase: Int,
    dying: Boolean,
    modifier: Modifier = Modifier
) {
    LivingCreature(
        monsterId = monsterId,
        operation = operation,
        hurt = hurt,
        phase = phase,
        dying = dying,
        modifier = modifier
    )
}
