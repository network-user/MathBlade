package com.mathblade.app

import androidx.compose.animation.core.Animatable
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.mathblade.core.CombatAnimationState
import com.mathblade.core.Operation
import kotlin.math.sin

private val NightInk = Color(0xFF0B0F17)
private val StarGold = Color(0xFFF5D98A)
private val LineInk = Color(0xFF0A0D13)

private data class RegionPalette(val sky: List<Color>, val ridge: Color, val ground: Color, val accent: Color)

private fun paletteFor(regionId: Int): RegionPalette = when (regionId) {
    1 -> RegionPalette(
        listOf(Color(0xFF14243A), Color(0xFF243A55), Color(0xFF1A2B36), Color(0xFF14231C)),
        Color(0xFF16283A), Color(0xFF234A35), Color(0xFF8FD18A)
    )
    2 -> RegionPalette(
        listOf(Color(0xFF2A1B32), Color(0xFF4A3040), Color(0xFF33283A), Color(0xFF1E1A26)),
        Color(0xFF3A263C), Color(0xFF5A4438), Color(0xFFF0C272)
    )
    3 -> RegionPalette(
        listOf(Color(0xFF111E2C), Color(0xFF1E3547), Color(0xFF1A2C38), Color(0xFF101C24)),
        Color(0xFF162B3A), Color(0xFF2C4A55), Color(0xFF8ADDDD)
    )
    4 -> RegionPalette(
        listOf(Color(0xFF2A1A12), Color(0xFF4A2A18), Color(0xFF33210F), Color(0xFF1A140C)),
        Color(0xFF3A2414), Color(0xFF5A3A1C), Color(0xFFF0A050)
    )
    else -> RegionPalette(
        listOf(Color(0xFF1A0E26), Color(0xFF301640), Color(0xFF1E1230), Color(0xFF0E0818)),
        Color(0xFF281640), Color(0xFF3A2850), Color(0xFFD2A8FF)
    )
}

private fun swordShape(swordId: String): Triple<Color, Float, Float> = when (swordId) {
    "apprentice" -> Triple(Color(0xFFDDE8F2), 1.0f, 0.16f)
    "caravan" -> Triple(Color(0xFFF0C45A), 1.1f, 0.20f)
    "remainder" -> Triple(Color(0xFF8CE4DC), 1.05f, 0.18f)
    "archmage" -> Triple(Color(0xFFC9A6FF), 1.25f, 0.24f)
    else -> Triple(Color(0xFFC47750), 0.9f, 0.13f)
}

private fun armorStyle(armorId: String): Triple<Color, Boolean, Boolean> = when (armorId) {
    "leather" -> Triple(Color(0xFF8A5A38), false, false)
    "chainmail" -> Triple(Color(0xFFB8C2D0), true, true)
    else -> Triple(Color(0xFF5A4638), false, false)
}

private fun monsterStyle(monsterId: String): Triple<Color, Int, Boolean> = when (monsterId) {
    "ancient_slime" -> Triple(Color(0xFF4FC46A), 0, true)
    "slime_add" -> Triple(Color(0xFF62C878), 0, false)
    "wolf_sub" -> Triple(Color(0xFFA07A58), 1, false)
    "bat_mul" -> Triple(Color(0xFF7A6AB0), 2, false)
    "tax_div" -> Triple(Color(0xFF5B82C0), 3, false)
    "usurer_pct" -> Triple(Color(0xFFB24A72), 4, false)
    "caravan_master" -> Triple(Color(0xFFC8913C), 4, true)
    "golem_rem1", "golem_rem2" -> Triple(Color(0xFF8496A4), 5, false)
    "remainder_keeper" -> Triple(Color(0xFF9AAEC0), 5, true)
    "griffin_pow" -> Triple(Color(0xFFD89A40), 6, false)
    "root_beast" -> Triple(Color(0xFF4E9A5A), 7, false)
    "scribe_combo" -> Triple(Color(0xFF7058A8), 8, false)
    "chronicler" -> Triple(Color(0xFFC0603C), 8, true)
    "archchancellor" -> Triple(Color(0xFF9B6BE0), 9, true)
    else -> Triple(Color(0xFF6AA0B0), 0, false)
}

/** Atmospheric background with three depth layers and drifting motes. */
@Composable
fun VectorAtmosphere(
    regionId: Int,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = remember(regionId) { paletteFor(regionId) }
    val drift by rememberInfiniteTransition(label = "sky-drift").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart),
        label = "drift"
    )
    Box(modifier = modifier) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(brush = Brush.verticalGradient(palette.sky))
            val horizon = size.height * 0.68f
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(palette.accent.copy(alpha = 0.30f), Color.Transparent),
                    center = Offset(size.width * 0.78f, size.height * 0.18f),
                    radius = size.minDimension * 0.30f
                ),
                radius = size.minDimension * 0.30f,
                center = Offset(size.width * 0.78f, size.height * 0.18f)
            )
            drawCircle(StarGold.copy(alpha = 0.85f), size.minDimension * 0.045f,
                Offset(size.width * 0.78f, size.height * 0.18f))
            repeat(26) { i ->
                val x = ((i * 97 + drift * 13) % 100) / 100f * size.width
                val y = ((i * 53) % 58) / 100f * horizon
                val r = size.minDimension * (0.0015f + (i % 3) * 0.0008f)
                drawCircle(Color.White.copy(alpha = 0.18f + (i % 4) * 0.08f), r, Offset(x, y))
            }
            val far = Path().apply {
                moveTo(0f, horizon)
                quadraticTo(size.width * 0.22f, horizon - size.height * 0.13f, size.width * 0.48f, horizon - size.height * 0.02f)
                quadraticTo(size.width * 0.72f, horizon - size.height * 0.18f, size.width, horizon - size.height * 0.05f)
                lineTo(size.width, size.height); lineTo(0f, size.height); close()
            }
            drawPath(far, palette.ridge.copy(alpha = 0.75f))
            val near = Path().apply {
                moveTo(0f, horizon + size.height * 0.06f)
                quadraticTo(size.width * 0.35f, horizon + size.height * 0.01f, size.width, horizon + size.height * 0.09f)
                lineTo(size.width, size.height); lineTo(0f, size.height); close()
            }
            drawPath(near, palette.ground)
            drawLine(
                color = palette.accent.copy(alpha = 0.25f),
                start = Offset(0f, horizon + size.height * 0.06f),
                end = Offset(size.width, horizon + size.height * 0.09f),
                strokeWidth = 2f
            )
        }
        content()
    }
}

private data class HeroPose(val lunge: Float, val bladeAngle: Float, val lean: Float, val foot: Float)

private fun heroPose(animation: CombatAnimationState, p: Float): HeroPose = when (animation) {
    CombatAnimationState.HERO_ATTACK -> when {
        p < 0.25f -> HeroPose(-p * 4f, -p * 200f, -p * 8f, 0f)
        p < 0.55f -> HeroPose(34f * ((p - 0.25f) / 0.3f), -50f + 150f * ((p - 0.25f) / 0.3f), 10f, 4f)
        else -> HeroPose(34f * (1f - (p - 0.55f) / 0.45f), 100f * (1f - (p - 0.55f) / 0.45f), 10f * (1f - (p - 0.55f) / 0.45f), 0f)
    }
    CombatAnimationState.HERO_HURT -> HeroPose(-12f * (1f - p), 40f, -14f * (1f - p), 0f)
    CombatAnimationState.VICTORY -> HeroPose(0f, -150f + sin(p * 6.28f) * 20f, -4f, 0f)
    else -> HeroPose(0f, 0f, 0f, 0f)
}

/** Layered vector knight. Silhouette changes with armor and sword. */
@Composable
fun VectorHero(
    armorId: String,
    swordId: String,
    animation: CombatAnimationState,
    modifier: Modifier = Modifier
) {
    val swing = remember { Animatable(0f) }
    val idle by rememberInfiniteTransition(label = "hero-idle").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Reverse),
        label = "breath"
    )
    LaunchedEffect(animation) {
        if (animation == CombatAnimationState.HERO_ATTACK ||
            animation == CombatAnimationState.HERO_HURT ||
            animation == CombatAnimationState.VICTORY
        ) {
            swing.snapTo(0f)
            swing.animateTo(1f, tween(420, easing = LinearEasing))
        } else {
            swing.snapTo(0f)
        }
    }
    val pose = heroPose(animation, swing.value)
    val (cloth, chain, plated) = armorStyle(armorId)
    val (blade, widthMul, lengthMul) = swordShape(swordId)
    Canvas(modifier.size(160.dp, 190.dp)) {
        val w = size.width
        val h = size.height
        val bob = idle * 3f
        val cx = pose.lunge
        drawOval(Color.Black.copy(alpha = 0.35f), Offset(w * 0.18f + cx, h * 0.90f), Size(w * 0.62f, h * 0.07f))
        drawLine(LineInk, Offset(w * 0.42f + cx, h * 0.62f), Offset(w * 0.38f + cx + pose.foot, h * 0.86f), 10f)
        drawLine(LineInk, Offset(w * 0.58f + cx, h * 0.62f), Offset(w * 0.62f + cx - pose.foot, h * 0.86f), 10f)
        val torso = Path().apply {
            moveTo(w * 0.34f + cx, h * (0.32f + pose.lean * 0.01f))
            lineTo(w * 0.66f + cx, h * (0.30f + pose.lean * 0.01f))
            lineTo(w * 0.68f + cx, h * 0.62f)
            lineTo(w * 0.32f + cx, h * 0.62f)
            close()
        }
        drawPath(torso, cloth)
        drawPath(torso, LineInk, style = Stroke(width = 3f))
        if (chain) drawPath(torso, Color.White.copy(alpha = 0.16f), style = Stroke(width = 1.5f))
        if (plated) {
            drawRoundRect(Color(0xFFD8DEE8), Offset(w * 0.36f + cx, h * 0.34f), Size(w * 0.28f, h * 0.14f), androidx.compose.ui.geometry.CornerRadius(8f, 8f))
        }
        drawLine(cloth, Offset(w * 0.30f + cx, h * 0.38f), Offset(w * 0.14f + cx, h * 0.56f), 11f)
        drawLine(cloth, Offset(w * 0.70f + cx, h * 0.38f), Offset(w * 0.82f + cx, h * 0.48f + pose.lean * 0.02f), 11f)
        drawCircle(Color(0xFFE8C6A0), w * 0.14f, Offset(w * 0.50f + cx, h * (0.24f + pose.lean * 0.01f) - bob))
        val helm = Path().apply {
            moveTo(w * 0.34f + cx, h * 0.20f - bob)
            quadraticTo(w * 0.50f + cx, h * 0.02f - bob, w * 0.66f + cx, h * 0.20f - bob)
            lineTo(w * 0.62f + cx, h * 0.14f - bob)
            lineTo(w * 0.38f + cx, h * 0.14f - bob)
            close()
        }
        drawPath(helm, if (plated) Color(0xFFC6D0DC) else cloth)
        drawPath(helm, LineInk, style = Stroke(2.5f))
        drawCircle(LineInk, 3f, Offset(w * 0.58f + cx, h * 0.23f - bob))
        val shield = Path().apply {
            moveTo(w * 0.12f + cx, h * 0.38f)
            lineTo(w * 0.30f + cx, h * 0.34f)
            lineTo(w * 0.30f + cx, h * 0.58f)
            quadraticTo(w * 0.20f + cx, h * 0.66f, w * 0.12f + cx, h * 0.56f)
            close()
        }
        drawPath(shield, cloth.copy(alpha = 0.92f))
        drawPath(shield, LineInk, style = Stroke(2.5f))
        drawLine(StarGold.copy(alpha = 0.65f), Offset(w * 0.15f + cx, h * 0.50f), Offset(w * 0.27f + cx, h * 0.50f), 2f)
        val hx = w * 0.82f + cx + pose.lunge * 0.25f
        val hy = h * 0.48f + pose.lean * 0.02f
        val angleRad = Math.toRadians(pose.bladeAngle.toDouble()).toFloat()
        val dx = sin(angleRad) * h * 0.32f * lengthMul
        val dy = -Math.cos(angleRad.toDouble()).toFloat() * h * 0.32f * lengthMul
        drawLine(Color(0xFF8A5A34), Offset(hx - dx * 0.12f, hy - dy * 0.12f), Offset(hx, hy), 7f)
        drawLine(
            brush = Brush.linearGradient(listOf(blade, Color.White, blade),
                start = Offset(hx, hy), end = Offset(hx + dx, hy + dy)),
            start = Offset(hx, hy), end = Offset(hx + dx, hy + dy),
            strokeWidth = 9f * widthMul
        )
        if (animation == CombatAnimationState.HERO_ATTACK && swing.value in 0.22f..0.62f) {
            val arc = Path().apply {
                moveTo(hx - dx * 0.4f, hy - dy * 0.4f)
                quadraticTo(hx + dx * 0.7f - dy * 0.5f, hy + dy * 0.7f + dx * 0.5f, hx + dx * 1.1f, hy + dy * 1.1f)
            }
            drawPath(arc, Color.White.copy(alpha = 0.55f), style = Stroke(5f))
        }
    }
}

private fun DrawScope.drawMonsterBody(shape: Int, tint: Color, w: Float, h: Float) {
    when (shape) {
        0 -> {
            drawOval(tint, Offset(w * 0.16f, h * 0.26f), Size(w * 0.68f, h * 0.62f))
            drawOval(tint.copy(alpha = 0.45f), Offset(w * 0.30f, h * 0.32f), Size(w * 0.24f, h * 0.12f))
        }
        1 -> {
            val body = Path().apply {
                moveTo(w * 0.12f, h * 0.66f); lineTo(w * 0.26f, h * 0.38f)
                lineTo(w * 0.72f, h * 0.36f); lineTo(w * 0.90f, h * 0.58f)
                lineTo(w * 0.70f, h * 0.80f); lineTo(w * 0.18f, h * 0.80f); close()
            }
            drawPath(body, tint)
            drawCircle(tint, w * 0.11f, Offset(w * 0.24f, h * 0.32f))
            drawCircle(tint, w * 0.08f, Offset(w * 0.40f, h * 0.26f))
        }
        2 -> {
            val wingL = Path().apply {
                moveTo(w * 0.40f, h * 0.42f); lineTo(w * 0.02f, h * 0.18f)
                lineTo(w * 0.10f, h * 0.56f); close()
            }
            val wingR = Path().apply {
                moveTo(w * 0.60f, h * 0.42f); lineTo(w * 0.98f, h * 0.18f)
                lineTo(w * 0.90f, h * 0.56f); close()
            }
            drawPath(wingL, tint.copy(alpha = 0.85f)); drawPath(wingR, tint.copy(alpha = 0.85f))
            drawOval(tint, Offset(w * 0.34f, h * 0.30f), Size(w * 0.32f, h * 0.46f))
        }
        3 -> {
            drawRoundRect(tint, Offset(w * 0.22f, h * 0.30f), Size(w * 0.56f, h * 0.50f), androidx.compose.ui.geometry.CornerRadius(10f, 10f))
            drawLine(Color.White.copy(alpha = 0.25f), Offset(w * 0.30f, h * 0.42f), Offset(w * 0.70f, h * 0.42f), 2f)
            drawLine(Color.White.copy(alpha = 0.25f), Offset(w * 0.30f, h * 0.58f), Offset(w * 0.70f, h * 0.58f), 2f)
        }
        4 -> {
            drawArc(tint, -90f, 300f, true, Offset(w * 0.18f, h * 0.22f), Size(w * 0.64f, h * 0.64f))
            drawCircle(Color(0xFF2A1A24), w * 0.10f, Offset(w * 0.50f, h * 0.52f))
        }
        5 -> {
            drawRoundRect(tint, Offset(w * 0.24f, h * 0.24f), Size(w * 0.52f, h * 0.56f), androidx.compose.ui.geometry.CornerRadius(14f, 14f))
            drawRect(tint.copy(alpha = 0.65f), Offset(w * 0.18f, h * 0.48f), Size(w * 0.64f, h * 0.10f))
            drawLine(Color.White.copy(alpha = 0.30f), Offset(w * 0.36f, h * 0.28f), Offset(w * 0.36f, h * 0.76f), 2f)
        }
        6 -> {
            val wing = Path().apply {
                moveTo(w * 0.20f, h * 0.56f); quadraticTo(w * 0.14f, h * 0.12f, w * 0.72f, h * 0.30f)
                lineTo(w * 0.56f, h * 0.60f); close()
            }
            drawPath(wing, tint)
            drawCircle(tint, w * 0.12f, Offset(w * 0.68f, h * 0.40f))
        }
        7 -> {
            val roots = Path().apply {
                moveTo(w * 0.50f, h * 0.28f); lineTo(w * 0.16f, h * 0.82f)
                lineTo(w * 0.84f, h * 0.82f); close()
            }
            drawPath(roots, tint)
            drawOval(tint.copy(alpha = 0.8f), Offset(w * 0.34f, h * 0.22f), Size(w * 0.32f, h * 0.30f))
        }
        8 -> {
            drawRoundRect(tint, Offset(w * 0.30f, h * 0.20f), Size(w * 0.40f, h * 0.60f), androidx.compose.ui.geometry.CornerRadius(24f, 24f))
            drawCircle(Color(0xFFF0E0C0), w * 0.09f, Offset(w * 0.50f, h * 0.34f))
            drawLine(Color.White.copy(alpha = 0.35f), Offset(w * 0.32f, h * 0.56f), Offset(w * 0.68f, h * 0.56f), 2f)
        }
        else -> {
            val robe = Path().apply {
                moveTo(w * 0.50f, h * 0.12f); lineTo(w * 0.86f, h * 0.82f)
                lineTo(w * 0.14f, h * 0.82f); close()
            }
            drawPath(robe, tint)
            drawCircle(StarGold.copy(alpha = 0.9f), w * 0.05f, Offset(w * 0.50f, h * 0.26f))
            drawLine(StarGold.copy(alpha = 0.5f), Offset(w * 0.30f, h * 0.60f), Offset(w * 0.70f, h * 0.60f), 2f)
        }
    }
}

/** Distinct vector creature per monster id, with phase aura and hit flash. */
@Composable
fun VectorCreature(
    monsterId: String,
    operation: Operation,
    hurt: Boolean,
    phase: Int,
    dying: Boolean,
    modifier: Modifier = Modifier
) {
    val (tint, shape, boss) = monsterStyle(monsterId)
    val pulse by rememberInfiniteTransition(label = "monster-idle").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Reverse),
        label = "pulse"
    )
    Canvas(modifier.size(if (boss) 190.dp else 150.dp, if (boss) 180.dp else 150.dp)) {
        val w = size.width
        val h = size.height
        val scale = if (dying) 0.82f else 1f + pulse * 0.02f
        val cx = w * 0.5f
        val cy = h * 0.5f
        drawOval(Color.Black.copy(alpha = 0.32f), Offset(w * 0.16f, h * 0.88f), Size(w * 0.68f, h * 0.07f))
        if (phase > 1 || boss) {
            drawCircle(
                brush = Brush.radialGradient(listOf(tint.copy(alpha = 0.35f), Color.Transparent)),
                radius = w * (0.42f + phase * 0.03f), center = Offset(cx, cy)
            )
        }
        drawMonsterBody(shape, tint, w, h)
        drawCircle(Color.White, w * 0.035f, Offset(w * 0.42f, h * 0.50f))
        drawCircle(Color.White, w * 0.035f, Offset(w * 0.58f, h * 0.50f))
        drawCircle(LineInk, w * 0.016f, Offset(w * 0.42f, h * 0.50f))
        drawCircle(LineInk, w * 0.016f, Offset(w * 0.58f, h * 0.50f))
        if (boss) {
            drawLine(StarGold, Offset(w * 0.32f, h * 0.12f), Offset(w * 0.68f, h * 0.12f), 5f)
            repeat(phase) { i ->
                drawCircle(StarGold, 4f, Offset(w * (0.40f + i * 0.10f), h * 0.07f))
            }
        }
        if (hurt) drawCircle(Color.White.copy(alpha = 0.55f), w * 0.30f, Offset(cx, cy))
    }
}

/** Drop-in replacement for the old BattleStage, with region-aware art. */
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
        initialValue = 0f, targetValue = -6f,
        animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Reverse),
        label = "stage-bob"
    )
    VectorAtmosphere(regionId, modifier) {
        VectorHero(
            armorId = armorId, swordId = swordId, animation = animation,
            modifier = Modifier.align(Alignment.BottomStart).offset(x = 8.dp, y = (bob - 10f).dp)
        )
        VectorCreature(
            monsterId = monsterId, operation = operation, hurt = showHit, phase = phase,
            dying = animation == CombatAnimationState.ENEMY_DYING,
            modifier = Modifier.align(Alignment.BottomEnd).offset(x = (-6f).dp, y = (bob * 0.4f - 8f).dp)
                .graphicsLayer { alpha = if (animation == CombatAnimationState.ENEMY_DYING) 0.35f else 1f }
        )
    }
}
