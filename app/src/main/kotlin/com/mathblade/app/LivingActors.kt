package com.mathblade.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.mathblade.core.CombatAnimationState
import com.mathblade.core.Operation
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Palette shared with VectorStage: dark ink outlines, warm gold, cream skin.
private val LaInk = Color(0xFF0A0D13)
private val LaGold = Color(0xFFF5D98A)
private val LaCream = Color(0xFFE8C6A0)
private val LaSteel = Color(0xFFD8DEE8)
private val LaHelm = Color(0xFFC6D0DC)
private val LaWood = Color(0xFF8A5A34)
private val LaNight = Color(0xFF2A1A24)

private data class LaHeroLook(val cloth: Color, val chain: Boolean, val plated: Boolean)
private data class LaBlade(val color: Color, val widthMul: Float, val lengthMul: Float)
private data class LaMonsterLook(val tint: Color, val shape: Int, val boss: Boolean)

private fun laArmor(id: String): LaHeroLook = when (id) {
    "leather" -> LaHeroLook(Color(0xFF8A5A38), false, false)
    "chainmail" -> LaHeroLook(Color(0xFFB8C2D0), true, true)
    else -> LaHeroLook(Color(0xFF5A4638), false, false)
}

/** Same sword ids, colors and proportions as VectorStage.swordShape. */
private fun laSword(id: String): LaBlade = when (id) {
    "apprentice" -> LaBlade(Color(0xFFDDE8F2), 1.0f, 0.16f)
    "caravan" -> LaBlade(Color(0xFFF0C45A), 1.1f, 0.20f)
    "remainder" -> LaBlade(Color(0xFF8CE4DC), 1.05f, 0.18f)
    "archmage" -> LaBlade(Color(0xFFC9A6FF), 1.25f, 0.24f)
    else -> LaBlade(Color(0xFFC47750), 0.9f, 0.13f)
}

/** Same monster ids and shape indices as VectorStage.monsterStyle. */
private fun laMonster(id: String): LaMonsterLook = when (id) {
    "ancient_slime" -> LaMonsterLook(Color(0xFF4FC46A), 0, true)
    "slime_add" -> LaMonsterLook(Color(0xFF62C878), 0, false)
    "wolf_sub" -> LaMonsterLook(Color(0xFFA07A58), 1, false)
    "bat_mul" -> LaMonsterLook(Color(0xFF7A6AB0), 2, false)
    "tax_div" -> LaMonsterLook(Color(0xFF5B82C0), 3, false)
    "usurer_pct" -> LaMonsterLook(Color(0xFFB24A72), 4, false)
    "caravan_master" -> LaMonsterLook(Color(0xFFC8913C), 4, true)
    "golem_rem1", "golem_rem2" -> LaMonsterLook(Color(0xFF8496A4), 5, false)
    "remainder_keeper" -> LaMonsterLook(Color(0xFF9AAEC0), 5, true)
    "griffin_pow" -> LaMonsterLook(Color(0xFFD89A40), 6, false)
    "root_beast" -> LaMonsterLook(Color(0xFF4E9A5A), 7, false)
    "scribe_combo" -> LaMonsterLook(Color(0xFF7058A8), 8, false)
    "chronicler" -> LaMonsterLook(Color(0xFFC0603C), 8, true)
    "archchancellor" -> LaMonsterLook(Color(0xFF9B6BE0), 9, true)
    else -> LaMonsterLook(Color(0xFF6AA0B0), 0, false)
}

// Deterministic alternating 3 s / 5 s blink cadence, no Random in composition.
private fun laBlink(seconds: Float): Float {
    var t = seconds
    var cycle = 0
    while (true) {
        val period = 3f + (cycle % 2) * 2f
        if (t < period) {
            val start = period - 0.35f
            if (t !in start..(start + 0.13f)) return 0f
            val u = (t - start) / 0.13f
            return if (u < 0.5f) u * 2f else (1f - u) * 2f
        }
        t -= period
        cycle++
    }
}

private class LaMotionClock {
    private var startNanos = -1L
    var value: Float = 0f
        private set

    fun tick(now: Long) {
        if (startNanos < 0L) startNanos = now
        value = (now - startNanos) / 1_000_000_000f
    }
}

/** Normalized attack timeline: 0..120 ms anticipation, 120..300 strike, 300..500 recovery. */
private data class LaHeroPose(
    val anticipation: Float,
    val strike: Float,
    val recovery: Float,
    val bladeAngle: Float,
    val lunge: Float,
    val lean: Float,
    val trail: Float
)

private fun laHeroPose(animation: CombatAnimationState, p: Float): LaHeroPose = when (animation) {
    CombatAnimationState.HERO_ATTACK -> when {
        p < 0.24f -> {
            val a = p / 0.24f
            val e = EaseOut.transform(a)
            LaHeroPose(e, 0f, 0f, -34f * e, -10f * e, -9f * e, 0f)
        }
        p < 0.60f -> {
            val s = (p - 0.24f) / 0.36f
            val e = FastOutSlowInEasing.transform(s)
            LaHeroPose(0f, e, 0f, -34f + 152f * e, -10f + 56f * e, -9f + 22f * e, e)
        }
        else -> {
            val r = (p - 0.60f) / 0.40f
            val e = EaseOut.transform(r)
            LaHeroPose(0f, 0f, e, 118f * (1f - e), 46f * (1f - e), 13f * (1f - e), 1f - e)
        }
    }
    CombatAnimationState.HERO_HURT -> LaHeroPose(0f, 0f, 0f, 34f, -16f, -15f, 0f)
    CombatAnimationState.VICTORY -> {
        val sway = sin(p * 2f * PI).toFloat()
        LaHeroPose(0f, 0f, 0f, -174f - 14f * sway, 0f, -6f, 0f)
    }
    else -> LaHeroPose(0f, 0f, 0f, 0f, 0f, 0f, 0f)
}

/**
 * Draw the knight around a local centre. [headTilt]/[bodyTilt] are degrees,
 * [bladeAngle] is measured from vertical. Paths are scratch objects that live
 * only inside this frame's draw call.
 */
private fun DrawScope.drawLaKnight(
    armor: LaHeroLook,
    blade: LaBlade,
    pose: LaHeroPose,
    breath: Float,
    sway: Float,
    headTilt: Float,
    bodyTilt: Float,
    shieldRaise: Float,
    recoil: Float,
    bounce: Float,
    blink: Float,
    hurtFlash: Float,
    victoryLift: Float
) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f + pose.lunge + recoil
    val baseY = h * 0.86f - bounce

    // Grounding and legs: a soft contact shadow keeps the lunge readable.
    drawOval(
        Color.Black.copy(alpha = 0.32f),
        Offset(cx - w * 0.32f, baseY + h * 0.02f),
        Size(w * 0.64f, h * 0.07f)
    )
    val footSwing = pose.strike * 10f
    drawLine(LaInk, Offset(cx - w * 0.08f, baseY - h * 0.24f), Offset(cx - w * 0.12f - footSwing, baseY), 10f)
    drawLine(LaInk, Offset(cx + w * 0.08f, baseY - h * 0.24f), Offset(cx + w * 0.12f + footSwing, baseY), 10f)

    // Cloak sways with a delayed phase and whips on strike/recovery.
    val capePush = (pose.strike * 0.7f + pose.recovery * 0.9f) * w * 0.16f
    val cape = Path().apply {
        moveTo(cx - w * 0.15f, baseY - h * 0.52f)
        quadraticTo(
            cx - w * 0.45f - capePush - sway * w * 0.06f,
            baseY - h * 0.40f - sway * h * 0.05f,
            cx - w * 0.30f - capePush,
            baseY - h * 0.04f + sway * h * 0.02f
        )
        quadraticTo(cx - w * 0.08f, baseY - h * 0.12f, cx + w * 0.06f, baseY - h * 0.48f)
        close()
    }
    drawPath(cape, armor.cloth.copy(alpha = 0.88f))
    drawPath(cape, LaInk, style = Stroke(2.5f))

    // Torso breathing: scaleY grows 1.00..1.03, scaleX narrows to keep volume.
    val torsoTop = baseY - h * 0.55f * (1f + breath * 0.03f)
    val torsoHalf = w * 0.17f * (1f - breath * 0.015f)
    val torso = Path().apply {
        moveTo(cx - torsoHalf, torsoTop + h * 0.02f)
        lineTo(cx + torsoHalf, torsoTop)
        lineTo(cx + torsoHalf + w * 0.02f, baseY - h * 0.24f)
        lineTo(cx - torsoHalf - w * 0.02f, baseY - h * 0.24f)
        close()
    }
    drawPath(torso, armor.cloth)
    drawPath(torso, LaInk, style = Stroke(3f))
    if (armor.chain) drawPath(torso, Color.White.copy(alpha = 0.16f), style = Stroke(1.5f))
    if (armor.plated) {
        drawRoundRect(
            LaSteel,
            Offset(cx - w * 0.14f, torsoTop + h * 0.03f),
            Size(w * 0.28f, h * 0.14f),
            CornerRadius(8f, 8f)
        )
    }

    // Back (shield) arm: the shield lifts on a hurt recoil.
    val shieldLift = shieldRaise * h * 0.14f
    drawLine(armor.cloth, Offset(cx - w * 0.15f, torsoTop + h * 0.08f), Offset(cx - w * 0.34f, torsoTop + h * 0.20f - shieldLift), 11f)
    val shield = Path().apply {
        moveTo(cx - w * 0.46f, torsoTop + h * 0.18f - shieldLift)
        lineTo(cx - w * 0.28f, torsoTop + h * 0.14f - shieldLift)
        lineTo(cx - w * 0.28f, torsoTop + h * 0.42f - shieldLift)
        quadraticTo(
            cx - w * 0.38f, torsoTop + h * 0.50f - shieldLift,
            cx - w * 0.46f, torsoTop + h * 0.38f - shieldLift
        )
        close()
    }
    drawPath(shield, armor.cloth.copy(alpha = 0.92f))
    drawPath(shield, LaInk, style = Stroke(2.5f))
    drawLine(LaGold.copy(alpha = 0.65f), Offset(cx - w * 0.43f, torsoTop + h * 0.30f - shieldLift), Offset(cx - w * 0.31f, torsoTop + h * 0.30f - shieldLift), 2f)

    // Head: bob with the breath, tilt on hurt, blink on a fixed cadence.
    val rawHeadY = torsoTop - h * 0.10f - breath * h * 0.018f
    val headCenterX = cx + headTilt * w * 0.004f
    val headCenterY = rawHeadY + h * 0.03f
    val headRadians = Math.toRadians(headTilt.toDouble()).toFloat()
    val headCos = cos(headRadians)
    val headSin = sin(headRadians)
    fun headPoint(x: Float, y: Float): Offset {
        val rx = x - headCenterX
        val ry = y - headCenterY
        return Offset(headCenterX + rx * headCos - ry * headSin, headCenterY + rx * headSin + ry * headCos)
    }
    val headY = rawHeadY
    drawCircle(LaCream, w * 0.13f, Offset(headCenterX, headCenterY))
    val helm = Path().apply {
        moveTo(headPoint(cx - w * 0.16f, headY).x, headPoint(cx - w * 0.16f, headY).y)
        quadraticTo(
            headPoint(cx, headY - h * 0.19f).x, headPoint(cx, headY - h * 0.19f).y,
            headPoint(cx + w * 0.16f, headY).x, headPoint(cx + w * 0.16f, headY).y
        )
        lineTo(headPoint(cx + w * 0.12f, headY - h * 0.05f).x, headPoint(cx + w * 0.12f, headY - h * 0.05f).y)
        lineTo(headPoint(cx - w * 0.12f, headY - h * 0.05f).x, headPoint(cx - w * 0.12f, headY - h * 0.05f).y)
        close()
    }
    drawPath(helm, if (armor.plated) LaHelm else armor.cloth)
    drawPath(helm, LaInk, style = Stroke(2.5f))
    if (armor.chain) {
        val crestA = headPoint(cx - w * 0.09f, headY - h * 0.07f)
        val crestB = headPoint(cx + w * 0.09f, headY - h * 0.07f)
        drawLine(Color.White.copy(alpha = 0.30f), crestA, crestB, 1.5f)
    }
    val eye = headPoint(cx + w * 0.065f, headY + h * 0.035f)
    if (blink > 0.05f) {
        val lidA = headPoint(cx + w * 0.02f, headY + h * 0.035f)
        val lidB = headPoint(cx + w * 0.10f, headY + h * 0.035f)
        drawLine(LaInk, lidA, lidB, 2.5f)
    } else {
        drawCircle(LaInk, 3f, eye)
    }

    // Sword arm: shoulder is the pivot, the forearm and blade rotate together.
    val shoulderX = cx + w * 0.15f
    val shoulderY = torsoTop + h * 0.10f
    val handX = shoulderX + w * 0.24f * (1f + pose.strike * 0.2f)
    val handYBase = shoulderY + h * 0.04f - pose.recovery * h * 0.02f

    val armLift = victoryLift * 0.85f * h * 0.16f
    val handY = handYBase - armLift
    val rad = Math.toRadians((pose.bladeAngle - victoryLift * 18f).toDouble()).toFloat()
    val dx = sin(rad) * h * 0.40f * blade.lengthMul
    val dy = -cos(rad) * h * 0.40f * blade.lengthMul
    val tipX = handX + dx
    val tipY = handY + dy

    // Blade trail is an arc swept behind the tip during the fast strike.
    if (pose.trail > 0.04f) {
        val arc = Path().apply {
            moveTo(handX - dx * 0.30f, handY - dy * 0.30f)
            quadraticTo(
                handX + dx * 0.70f - dy * 0.55f,
                handY + dy * 0.70f + dx * 0.55f,
                tipX, tipY
            )
        }
        drawPath(arc, Color.White.copy(alpha = 0.50f * pose.trail), style = Stroke(5f))
        drawPath(arc, blade.color.copy(alpha = 0.35f * pose.trail), style = Stroke(11f))
    }
    drawLine(LaWood, Offset(handX - dx * 0.14f, handY - dy * 0.14f), Offset(handX, handY), 7f)
    drawLine(
        brush = Brush.linearGradient(listOf(blade.color, Color.White, blade.color), start = Offset(handX, handY), end = Offset(tipX, tipY)),
        start = Offset(handX, handY), end = Offset(tipX, tipY),
        strokeWidth = 9f * blade.widthMul
    )
    if (hurtFlash > 0f) {
        drawCircle(Color.White.copy(alpha = 0.35f * hurtFlash), w * 0.34f, Offset(cx, baseY - h * 0.42f))
    }
    // Keep bodyTilt visually present as a lean of the whole silhouette.
    if (bodyTilt != 0f) {
        drawLine(
            LaGold.copy(alpha = 0.18f),
            Offset(cx - w * 0.12f, torsoTop + h * 0.12f),
            Offset(cx + w * 0.12f, torsoTop + h * 0.12f + bodyTilt * 0.4f),
            2f
        )
    }
}

/**
 * Animated vector knight. Breathing, blinking and cloak sway run on a
 * deterministic clock; attack/hurt/victory run on Animatable timelines with
 * anticipation, follow-through and spring recoil.
 */
@Composable
fun LivingHero(
    armorId: String,
    swordId: String,
    animation: CombatAnimationState,
    modifier: Modifier = Modifier
) {
    val clock = remember { LaMotionClock() }
    var animEpoch by remember { mutableIntStateOf(0) }

    val attack = remember { Animatable(0f) }
    val hurt = remember { Animatable(0f) }
    val victory = remember { Animatable(0f) }
    val hurtFlash = remember { Animatable(0f) }

    val breath by rememberInfiniteTransition(label = "living-hero-breath").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = EaseIn), RepeatMode.Reverse),
        label = "hero-breath"
    )
    val capePhase by rememberInfiniteTransition(label = "living-hero-cape").animateFloat(
        initialValue = 0f, targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "hero-sway"
    )
    val bobPhase by rememberInfiniteTransition(label = "living-hero-bob").animateFloat(
        initialValue = 0f, targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart),
        label = "hero-bob"
    )

    LaunchedEffect(animation, animEpoch) {
        when (animation) {
            CombatAnimationState.HERO_ATTACK -> {
                attack.snapTo(0f)
                attack.animateTo(1f, tween(500, easing = LinearEasing))
            }
            CombatAnimationState.HERO_HURT -> {
                hurt.snapTo(-1f)
                hurt.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 170f))
                hurtFlash.snapTo(1f)
                hurtFlash.animateTo(0f, tween(260, easing = EaseOut))
            }
            CombatAnimationState.VICTORY -> {
                victory.snapTo(0f)
                victory.animateTo(1f, tween(1200, easing = FastOutSlowInEasing))
            }
            else -> {
                attack.snapTo(0f)
                hurt.snapTo(0f)
                victory.snapTo(0f)
            }
        }
    }

    val look = remember(armorId) { laArmor(armorId) }
    val blade = remember(swordId) { laSword(swordId) }

    Canvas(modifier.size(160.dp, 190.dp)) {
        val seconds = clock.value
        val sway = sin(capePhase.toDouble()).toFloat()
        val bob = sin(bobPhase.toDouble()).toFloat()
        val blink = laBlink(seconds)

        val pose = laHeroPose(CombatAnimationState.HERO_ATTACK, attack.value)
        val hurtPose = laHeroPose(CombatAnimationState.HERO_HURT, 1f)
        val victoryPose = laHeroPose(CombatAnimationState.VICTORY, victory.value)
        val mixed = when (animation) {
            CombatAnimationState.HERO_ATTACK -> pose
            CombatAnimationState.HERO_HURT -> hurtPose
            CombatAnimationState.VICTORY -> victoryPose
            else -> pose
        }

        val unclampedHurt = hurt.value
        val recoil = unclampedHurt * -22f
        val headTilt = unclampedHurt.coerceIn(-1f, 1f) * 16f
        val bounce = when (animation) {
            CombatAnimationState.VICTORY -> sin(victory.value * 2f * PI).toFloat().coerceAtLeast(0f) * 12f
            CombatAnimationState.HERO_ATTACK -> mixed.strike * 5f
            else -> 0f
        }
        val shieldRaise = if (animation == CombatAnimationState.HERO_HURT) {
            unclampedHurt.coerceIn(0f, 1f)
        } else 0f
        val bodyTilt = if (animation == CombatAnimationState.HERO_HURT) -14f * unclampedHurt.coerceIn(-1f, 1f) else mixed.lean

        drawLaKnight(
            armor = look,
            blade = blade,
            pose = mixed,
            breath = breath,
            sway = sway,
            headTilt = headTilt,
            bodyTilt = bodyTilt,
            shieldRaise = shieldRaise,
            recoil = recoil,
            bounce = bounce + bob * 2f,
            blink = blink,
            hurtFlash = hurtFlash.value,
            victoryLift = if (animation == CombatAnimationState.VICTORY) victory.value else 0f
        )
    }

    // A new non-idle state arriving with the same enum value must restart the
    // timeline; key an epoch on state transitions that begin at one.
    LaunchedEffect(animation) {
        if (animation != CombatAnimationState.IDLE) animEpoch++
    }

    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { now -> clock.tick(now) }
        }
    }
}

/**
 * Animated vector creature. Idle squash/stretch, delayed antenna sway and
 * blinking run on a deterministic clock; hurt, phase changes and death use
 * eased Animatable timelines.
 */
@Composable
fun LivingCreature(
    monsterId: String,
    operation: Operation,
    hurt: Boolean,
    phase: Int,
    dying: Boolean,
    modifier: Modifier = Modifier
) {
    val clock = remember { LaMotionClock() }

    val hurtAnim = remember { Animatable(0f) }
    val dieAnim = remember { Animatable(0f) }
    val phaseAnim = remember { Animatable(0f) }

    val breath by rememberInfiniteTransition(label = "living-creature-breath").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1250, easing = EaseIn), RepeatMode.Reverse),
        label = "creature-breath"
    )
    val appendagePhase by rememberInfiniteTransition(label = "living-creature-sway").animateFloat(
        initialValue = 0f, targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1700, easing = LinearEasing), RepeatMode.Restart),
        label = "creature-sway"
    )
    val auraPhase by rememberInfiniteTransition(label = "living-creature-aura").animateFloat(
        initialValue = 0f, targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(if (phase > 1) 900 else 2400, easing = LinearEasing), RepeatMode.Restart),
        label = "creature-aura"
    )

    LaunchedEffect(hurt) {
        if (hurt) {
            hurtAnim.snapTo(1f)
            hurtAnim.animateTo(0f, tween(320, easing = EaseOut))
        }
    }
    LaunchedEffect(dying) {
        if (dying) {
            dieAnim.snapTo(0f)
            dieAnim.animateTo(1f, tween(620, easing = EaseIn))
        }
    }
    LaunchedEffect(phase) {
        phaseAnim.snapTo(0f)
        phaseAnim.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
    }

    val look = remember(monsterId) { laMonster(monsterId) }

    val death = dieAnim.value
    val flash = hurtAnim.value
    val aura = sin(auraPhase.toDouble()).toFloat()
    val appendage = sin(appendagePhase.toDouble() - 0.7f).toFloat()
    val blink = laBlink(clock.value + 2.5f)
    val eyeOffset = (operation.ordinal % 3 - 1) * 0.012f
    val recoil = -flash * 0.10f
    val rotation = -flash * 8f + death * 22f
    val scale = (1f - death * 0.18f) * (1f + flash * 0.04f)
    val sink = death * 0.18f
    val squash = breath * (1f - death)

    Canvas(
        modifier.size(if (look.boss) 190.dp else 150.dp, if (look.boss) 180.dp else 150.dp)
            .graphicsLayer {
                rotationZ = rotation
                translationX = recoil * 150f
                translationY = sink * 150f
                scaleX = scale
                scaleY = scale
                alpha = 1f - death * 0.9f
            }
    ) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.5f

        drawOval(Color.Black.copy(alpha = 0.30f * (1f - death)), Offset(w * 0.16f, h * 0.88f), Size(w * 0.68f, h * 0.07f))

        if (phase > 1 || look.boss) {
            val auraRadius = w * (0.42f + phase * 0.03f + aura * 0.04f) * phaseAnim.value
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(look.tint.copy(alpha = (0.30f + aura * 0.12f)), Color.Transparent),
                    center = Offset(cx, cy), radius = auraRadius
                ),
                radius = auraRadius, center = Offset(cx, cy)
            )
        }

        // Transformation lives in the layer; geometry stays in local space.
        val localW = w
        val localH = h
        val pivot = Offset(cx, cy)
        fun bodyPoint(x: Float, y: Float): Offset = Offset(x, y)
        fun bodyOval(left: Float, top: Float, width: Float, height: Float, color: Color) {
            val c = bodyPoint(left + width * 0.5f, top + height * 0.5f)
            drawOval(color, Offset(c.x - width * 0.5f, c.y - height * 0.5f), Size(width, height))
        }
        fun bodyLine(x1: Float, y1: Float, x2: Float, y2: Float, color: Color, stroke: Float) {
            drawLine(color, bodyPoint(x1, y1), bodyPoint(x2, y2), stroke)
        }
        fun bodyPath(points: List<Offset>, color: Color, stroke: Color? = null) {
            val path = Path().apply {
                val first = bodyPoint(points[0].x, points[0].y)
                moveTo(first.x, first.y)
                for (i in 1 until points.size) {
                    val p = bodyPoint(points[i].x, points[i].y)
                    lineTo(p.x, p.y)
                }
                close()
            }
            drawPath(path, color)
            if (stroke != null) drawPath(path, stroke, style = Stroke(2f))
        }

        // Body silhouette, same shape ids as VectorStage, now alive.
        // The layer already fades the whole actor; keep shape colors opaque.
        val tinted = look.tint
        val ink = LaInk
        val squeezeX = 1f + squash * 0.06f
        val squeezeY = 1f - squash * 0.05f
        when (look.shape) {
            0 -> {
                bodyOval(
                    localW * 0.5f - localW * 0.34f * squeezeX,
                    localH * 0.5f - localH * 0.31f * squeezeY,
                    localW * 0.68f * squeezeX, localH * 0.62f * squeezeY, tinted
                )
                bodyOval(localW * 0.30f, localH * 0.32f, localW * 0.24f, localH * 0.12f, tinted.copy(alpha = 0.45f))
                bodyLine(localW * 0.42f, localH * 0.26f, localW * 0.40f, localH * 0.14f - appendage * localH * 0.07f, tinted, 4f)
                val feeler = bodyPoint(localW * 0.40f, localH * 0.14f - appendage * localH * 0.07f)
                drawCircle(LaGold.copy(alpha = 0.8f), localW * 0.03f, feeler)
            }
            1 -> {
                bodyPath(
                    listOf(
                        Offset(localW * 0.28f, localH * 0.38f),
                        Offset(localW * 0.22f, localH * 0.16f - appendage * localH * 0.06f),
                        Offset(localW * 0.40f, localH * 0.32f)
                    ), tinted
                )
                bodyPath(
                    listOf(
                        Offset(localW * 0.60f, localH * 0.34f),
                        Offset(localW * 0.72f, localH * 0.14f + appendage * localH * 0.05f),
                        Offset(localW * 0.74f, localH * 0.40f)
                    ), tinted
                )
                bodyPath(
                    listOf(
                        Offset(localW * 0.12f, localH * 0.66f), Offset(localW * 0.26f, localH * 0.38f),
                        Offset(localW * 0.72f, localH * 0.36f), Offset(localW * 0.90f, localH * 0.58f),
                        Offset(localW * 0.70f, localH * 0.80f), Offset(localW * 0.18f, localH * 0.80f)
                    ), tinted, ink
                )
            }
            2 -> {
                val flap = appendage * localH * 0.08f
                bodyPath(
                    listOf(
                        Offset(localW * 0.40f, localH * 0.42f),
                        Offset(localW * 0.02f, localH * 0.18f - flap),
                        Offset(localW * 0.10f, localH * 0.56f + flap * 0.3f)
                    ), tinted.copy(alpha = 0.85f)
                )
                bodyPath(
                    listOf(
                        Offset(localW * 0.60f, localH * 0.42f),
                        Offset(localW * 0.98f, localH * 0.18f - flap),
                        Offset(localW * 0.90f, localH * 0.56f + flap * 0.3f)
                    ), tinted.copy(alpha = 0.85f)
                )
                bodyOval(
                    localW * 0.5f - localW * 0.16f * squeezeX,
                    localH * 0.5f - localH * 0.23f * squeezeY,
                    localW * 0.32f * squeezeX, localH * 0.46f * squeezeY, tinted
                )
            }
            3 -> {
                val box = bodyPoint(localW * 0.5f, localH * 0.5f)
                drawRoundRect(
                    tinted,
                    Offset(box.x - localW * 0.28f * squeezeX, box.y - localH * 0.25f * squeezeY),
                    Size(localW * 0.56f * squeezeX, localH * 0.50f * squeezeY),
                    CornerRadius(10f, 10f)
                )
                bodyLine(localW * 0.30f, localH * 0.42f, localW * 0.70f, localH * 0.42f, Color.White.copy(alpha = 0.25f), 2f)
                bodyLine(localW * 0.30f, localH * 0.58f, localW * 0.70f, localH * 0.58f, Color.White.copy(alpha = 0.25f), 2f)
                bodyLine(localW * 0.38f, localH * 0.30f, localW * 0.34f, localH * 0.20f - appendage * localH * 0.06f, tinted, 4f)
                bodyLine(localW * 0.62f, localH * 0.30f, localW * 0.66f, localH * 0.20f - appendage * localH * 0.06f, tinted, 4f)
            }
            4 -> {
                val arcCenter = bodyPoint(localW * 0.5f, localH * 0.54f)
                drawArc(
                    tinted, -90f, 300f, true,
                    Offset(arcCenter.x - localW * 0.32f, arcCenter.y - localH * 0.32f),
                    Size(localW * 0.64f, localH * 0.64f)
                )
                val core = bodyPoint(localW * 0.50f, localH * 0.52f)
                drawCircle(LaNight.copy(), localW * 0.10f, core)
                bodyLine(localW * 0.30f, localH * 0.26f, localW * 0.24f, localH * 0.14f - appendage * localH * 0.05f, tinted, 4f)
            }
            5 -> {
                val box = bodyPoint(localW * 0.5f, localH * 0.5f)
                drawRoundRect(
                    tinted,
                    Offset(box.x - localW * 0.26f * squeezeX, box.y - localH * 0.28f * squeezeY),
                    Size(localW * 0.52f * squeezeX, localH * 0.56f * squeezeY),
                    CornerRadius(14f, 14f)
                )
                val belt = bodyPoint(localW * 0.5f, localH * 0.53f)
                drawRect(tinted.copy(alpha = 0.65f), Offset(belt.x - localW * 0.32f, belt.y - localH * 0.05f), Size(localW * 0.64f, localH * 0.10f))
                bodyLine(localW * 0.36f, localH * 0.28f, localW * 0.36f, localH * 0.76f, Color.White.copy(alpha = 0.30f), 2f)
                bodyLine(localW * 0.50f, localH * 0.24f, localW * 0.50f, localH * 0.14f - appendage * localH * 0.06f, tinted, 5f)
                drawCircle(LaGold.copy(alpha = 0.8f), localW * 0.03f, bodyPoint(localW * 0.50f, localH * 0.14f - appendage * localH * 0.06f))
            }
            6 -> {
                val wing = Path().apply {
                    val a = bodyPoint(localW * 0.20f, localH * 0.56f)
                    val b = bodyPoint(localW * 0.14f, localH * 0.12f - appendage * localH * 0.06f)
                    val c = bodyPoint(localW * 0.72f, localH * 0.30f)
                    val d = bodyPoint(localW * 0.56f, localH * 0.60f)
                    moveTo(a.x, a.y); quadraticTo(b.x, b.y, c.x, c.y); lineTo(d.x, d.y); close()
                }
                drawPath(wing, tinted)
                drawPath(wing, ink, style = Stroke(2f))
                drawCircle(tinted, localW * 0.12f, bodyPoint(localW * 0.68f, localH * 0.40f))
            }
            7 -> {
                bodyPath(
                    listOf(
                        Offset(localW * 0.50f, localH * 0.28f),
                        Offset(localW * 0.16f, localH * 0.82f),
                        Offset(localW * 0.84f, localH * 0.82f)
                    ), tinted
                )
                bodyOval(localW * 0.34f, localH * 0.22f, localW * 0.32f, localH * 0.30f, tinted.copy(alpha = 0.8f))
                bodyLine(localW * 0.44f, localH * 0.24f, localW * 0.36f, localH * 0.12f - appendage * localH * 0.06f, tinted, 4f)
            }
            8 -> {
                val box = bodyPoint(localW * 0.5f, localH * 0.5f)
                drawRoundRect(
                    tinted,
                    Offset(box.x - localW * 0.20f * squeezeX, box.y - localH * 0.30f * squeezeY),
                    Size(localW * 0.40f * squeezeX, localH * 0.60f * squeezeY),
                    CornerRadius(24f, 24f)
                )
                drawCircle(LaCream.copy(), localW * 0.09f, bodyPoint(localW * 0.50f, localH * 0.34f))
                bodyLine(localW * 0.32f, localH * 0.56f, localW * 0.68f, localH * 0.56f, Color.White.copy(alpha = 0.35f), 2f)
                bodyLine(localW * 0.42f, localH * 0.22f, localW * 0.38f, localH * 0.12f - appendage * localH * 0.05f, tinted, 4f)
            }
            else -> {
                bodyPath(
                    listOf(
                        Offset(localW * 0.50f, localH * 0.12f),
                        Offset(localW * 0.86f, localH * 0.82f),
                        Offset(localW * 0.14f, localH * 0.82f)
                    ), tinted
                )
                drawCircle(LaGold.copy(alpha = 0.9f), localW * 0.05f, bodyPoint(localW * 0.50f, localH * 0.26f))
                bodyLine(localW * 0.30f, localH * 0.60f, localW * 0.70f, localH * 0.60f, LaGold.copy(alpha = 0.5f), 2f)
            }
        }

        // Eyes glow on later phases and close briefly on the blink cadence.
        val eye = bodyPoint(localW * (0.42f + eyeOffset), localH * 0.50f)
        val eye2 = bodyPoint(localW * (0.58f + eyeOffset), localH * 0.50f)
        val eyeRadius = localW * 0.035f
        val glow = if (phase > 1) 0.30f + aura * 0.25f else 0f
        if (blink > 0.05f) {
            drawLine(ink, Offset(eye.x - eyeRadius, eye.y), Offset(eye.x + eyeRadius, eye.y), 2.5f)
            drawLine(ink, Offset(eye2.x - eyeRadius, eye2.y), Offset(eye2.x + eyeRadius, eye2.y), 2.5f)
        } else {
            if (glow > 0f) {
                drawCircle(look.tint.copy(alpha = glow), eyeRadius * 2.6f, eye)
                drawCircle(look.tint.copy(alpha = glow), eyeRadius * 2.6f, eye2)
            }
            drawCircle(Color.White.copy(), eyeRadius, eye)
            drawCircle(Color.White.copy(), eyeRadius, eye2)
            drawCircle(ink, eyeRadius * 0.45f, eye)
            drawCircle(ink, eyeRadius * 0.45f, eye2)
        }

        if (look.boss) {
            drawLine(LaGold.copy(), bodyPoint(localW * 0.32f, localH * 0.12f), bodyPoint(localW * 0.68f, localH * 0.12f), 5f)
            repeat(phase) { i ->
                drawCircle(LaGold.copy(), 4f, bodyPoint(localW * (0.40f + i * 0.10f), localH * 0.07f))
            }
        }
        if (flash > 0f) {
            drawCircle(Color.White.copy(alpha = 0.55f * flash), localW * 0.30f, pivot)
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { now -> clock.tick(now) }
        }
    }
}

