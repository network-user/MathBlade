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
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.mathblade.core.CombatAnimationState
import com.mathblade.core.Operation
import kotlinx.coroutines.delay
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

/**
 * Shared lighting recipe for every vector actor. [lightColor] and [shadowColor]
 * feed the gradients, [rimColor] draws the thin light-facing contour.
 */
internal data class ShadeSpec(
    val lightColor: Color,
    val shadowColor: Color,
    val rimColor: Color,
    val outlineWidth: Float,
    val rimWidth: Float
)

internal fun laShade(
    base: Color,
    rim: Color = Color.White.copy(alpha = 0.55f),
    outlineWidth: Float = 2.5f,
    rimWidth: Float = 1.7f
): ShadeSpec = ShadeSpec(
    lightColor = lerp(base, Color.White, 0.34f),
    shadowColor = lerp(base, Color.Black, 0.42f),
    rimColor = rim,
    outlineWidth = outlineWidth,
    rimWidth = rimWidth
)

/** Soft oval where a limb or neck meets the body. */
internal fun DrawScope.laContact(center: Offset, radius: Float) {
    drawOval(
        Color.Black.copy(alpha = 0.26f),
        Offset(center.x - radius, center.y - radius * 0.45f),
        Size(radius * 2f, radius * 0.9f)
    )
}

private fun DrawScope.laBone(a: Offset, b: Offset, shade: ShadeSpec, width: Float) {
    drawLine(LaInk, a, b, width + 3f)
    drawLine(
        brush = Brush.linearGradient(listOf(shade.lightColor, shade.shadowColor), start = a, end = b),
        start = a,
        end = b,
        strokeWidth = width
    )
    drawCircle(LaInk, width * 0.50f, a)
    drawCircle(shade.lightColor, width * 0.34f, a)
    drawCircle(shade.shadowColor, width * 0.44f, b)
}

/** Two bone segments with a visible joint: replaces flat stick limbs. */
internal fun DrawScope.laSegmentedLimb(
    a: Offset,
    joint: Offset,
    b: Offset,
    shade: ShadeSpec,
    width: Float
) {
    laBone(a, joint, shade, width)
    laBone(joint, b, shade, width * 0.84f)
    drawCircle(LaInk, width * 0.62f, joint)
    drawCircle(shade.lightColor, width * 0.44f, joint)
}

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

/** Deterministic 3 s / 5 s blink cadence. One 8 s supercycle, no loop. */
private fun laBlink(seconds: Float): Float {
    val cycle = 8f
    val t = (seconds % cycle + cycle) % cycle
    val periodStart = if (t < 3f) 0f else 3f
    val period = if (t < 3f) 3f else 5f
    val local = t - periodStart
    val start = period - 0.35f
    if (local !in start..(start + 0.13f)) return 0f
    val u = (local - start) / 0.13f
    return if (u < 0.5f) u * 2f else (1f - u) * 2f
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

/** Reused mutable paths. Every draw resets them instead of allocating new ones. */
private class LaKnightPaths {
    val capeBack = Path()
    val capeMid = Path()
    val capeFront = Path()
    val capeRim = Path()
    val torso = Path()
    val torsoRim = Path()
    val shield = Path()
    val neck = Path()
    val helm = Path()
    val helmRim = Path()
    val helmShine = Path()
    val jaw = Path()
    val arc = Path()
}

private class LaCreaturePaths {
    val a = Path()
    val b = Path()
    val c = Path()
    val d = Path()
    val wing = Path()
}

/**
 * Draw the knight around a local centre. [capePhase] drives three phase-delayed
 * cloak layers; [headTilt]/[bodyTilt] are degrees, [bladeAngle] is from vertical.
 */
private fun DrawScope.drawLaKnight(
    armor: LaHeroLook,
    blade: LaBlade,
    pose: LaHeroPose,
    breath: Float,
    capePhase: Float,
    headTilt: Float,
    bodyTilt: Float,
    shieldRaise: Float,
    recoil: Float,
    bounce: Float,
    blink: Float,
    hurtFlash: Float,
    victoryLift: Float,
    shade: ShadeSpec,
    paths: LaKnightPaths
) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f + pose.lunge + recoil
    val baseY = h * 0.86f - bounce

    drawOval(
        Color.Black.copy(alpha = 0.32f),
        Offset(cx - w * 0.32f, baseY + h * 0.02f),
        Size(w * 0.64f, h * 0.07f)
    )

    // Layered cloak: same silhouette, each layer sways with a delayed phase.
    val capePush = (pose.strike * 0.7f + pose.recovery * 0.9f) * w * 0.16f
    fun buildCape(path: Path, phase: Float, inset: Float) {
        val s = sin((capePhase + phase).toDouble()).toFloat()
        path.reset()
        path.moveTo(cx - w * 0.15f, baseY - h * 0.52f)
        path.quadraticTo(
            cx - w * 0.45f - capePush - s * w * 0.06f + inset,
            baseY - h * 0.40f - s * h * 0.05f,
            cx - w * 0.30f - capePush + inset,
            baseY - h * 0.04f + s * h * 0.02f
        )
        path.quadraticTo(
            cx - w * 0.08f + inset * 0.4f,
            baseY - h * 0.12f,
            cx + w * 0.06f + inset * 0.2f,
            baseY - h * 0.48f
        )
        path.close()
    }
    buildCape(paths.capeBack, -0.62f, w * 0.035f)
    buildCape(paths.capeMid, -0.30f, w * 0.018f)
    buildCape(paths.capeFront, 0f, 0f)
    drawPath(paths.capeBack, shade.shadowColor.copy(alpha = 0.40f))
    drawPath(paths.capeMid, armor.cloth.copy(alpha = 0.68f))
    drawPath(
        paths.capeFront,
        Brush.linearGradient(
            listOf(shade.lightColor, armor.cloth, shade.shadowColor),
            start = Offset(cx - w * 0.34f, baseY - h * 0.52f),
            end = Offset(cx + w * 0.08f, baseY - h * 0.02f)
        )
    )
    drawPath(paths.capeFront, LaInk, style = Stroke(shade.outlineWidth))
    paths.capeRim.reset()
    paths.capeRim.moveTo(cx - w * 0.15f, baseY - h * 0.52f)
    paths.capeRim.quadraticTo(
        cx - w * 0.45f - capePush, baseY - h * 0.40f,
        cx - w * 0.30f - capePush, baseY - h * 0.04f
    )
    drawPath(paths.capeRim, shade.rimColor, style = Stroke(shade.rimWidth))

    // Legs: thigh, knee, shin, boot.
    val footSwing = pose.strike * 10f
    val hipL = Offset(cx - w * 0.08f, baseY - h * 0.24f)
    val kneeL = Offset(cx - w * 0.11f - footSwing * 0.5f, baseY - h * 0.13f)
    val ankleL = Offset(cx - w * 0.12f - footSwing, baseY - h * 0.02f)
    val hipR = Offset(cx + w * 0.08f, baseY - h * 0.24f)
    val kneeR = Offset(cx + w * 0.11f + footSwing * 0.5f, baseY - h * 0.13f)
    val ankleR = Offset(cx + w * 0.12f + footSwing, baseY - h * 0.02f)
    laContact(hipL, w * 0.075f)
    laContact(hipR, w * 0.075f)
    laSegmentedLimb(hipL, kneeL, ankleL, shade, 11f)
    laSegmentedLimb(hipR, kneeR, ankleR, shade, 11f)
    drawOval(shade.shadowColor, Offset(ankleL.x - w * 0.05f, ankleL.y - h * 0.01f), Size(w * 0.11f, h * 0.045f))
    drawOval(shade.shadowColor, Offset(ankleR.x - w * 0.05f, ankleR.y - h * 0.01f), Size(w * 0.11f, h * 0.045f))

    // Torso breathing: scaleY grows 1.00..1.03, scaleX narrows to keep volume.
    val torsoTop = baseY - h * 0.55f * (1f + breath * 0.03f)
    val torsoHalf = w * 0.17f * (1f - breath * 0.015f)
    paths.torso.reset()
    paths.torso.moveTo(cx - torsoHalf, torsoTop + h * 0.02f)
    paths.torso.lineTo(cx + torsoHalf, torsoTop)
    paths.torso.lineTo(cx + torsoHalf + w * 0.02f, baseY - h * 0.24f)
    paths.torso.lineTo(cx - torsoHalf - w * 0.02f, baseY - h * 0.24f)
    paths.torso.close()
    drawPath(
        paths.torso,
        Brush.linearGradient(
            listOf(shade.lightColor, armor.cloth, shade.shadowColor),
            start = Offset(cx - torsoHalf, torsoTop),
            end = Offset(cx + torsoHalf, baseY - h * 0.24f)
        )
    )
    drawPath(paths.torso, LaInk, style = Stroke(3f))
    if (armor.chain) drawPath(paths.torso, Color.White.copy(alpha = 0.16f), style = Stroke(1.5f))
    paths.torsoRim.reset()
    paths.torsoRim.moveTo(cx - torsoHalf, torsoTop + h * 0.02f)
    paths.torsoRim.lineTo(cx - torsoHalf - w * 0.02f, baseY - h * 0.24f)
    drawPath(paths.torsoRim, shade.rimColor, style = Stroke(shade.rimWidth))
    if (armor.plated) {
        drawRoundRect(
            brush = Brush.linearGradient(
                listOf(shade.lightColor, LaSteel, shade.shadowColor),
                start = Offset(cx - w * 0.14f, torsoTop + h * 0.03f),
                end = Offset(cx + w * 0.14f, torsoTop + h * 0.17f)
            ),
            topLeft = Offset(cx - w * 0.14f, torsoTop + h * 0.03f),
            size = Size(w * 0.28f, h * 0.14f),
            cornerRadius = CornerRadius(8f, 8f)
        )
    }

    // Shield arm: shoulder, elbow, hand; the shield lifts on a hurt recoil.
    val shieldLift = shieldRaise * h * 0.14f
    val shoulderL = Offset(cx - w * 0.15f, torsoTop + h * 0.08f)
    val elbowL = Offset(cx - w * 0.24f, torsoTop + h * 0.14f - shieldLift * 0.4f)
    val handL = Offset(cx - w * 0.34f, torsoTop + h * 0.20f - shieldLift)
    laContact(shoulderL, w * 0.07f)
    laSegmentedLimb(shoulderL, elbowL, handL, shade, 11f)
    paths.shield.reset()
    paths.shield.moveTo(cx - w * 0.46f, torsoTop + h * 0.18f - shieldLift)
    paths.shield.lineTo(cx - w * 0.28f, torsoTop + h * 0.14f - shieldLift)
    paths.shield.lineTo(cx - w * 0.28f, torsoTop + h * 0.42f - shieldLift)
    paths.shield.quadraticTo(
        cx - w * 0.38f, torsoTop + h * 0.50f - shieldLift,
        cx - w * 0.46f, torsoTop + h * 0.38f - shieldLift
    )
    paths.shield.close()
    drawPath(
        paths.shield,
        Brush.linearGradient(
            listOf(shade.lightColor, armor.cloth, shade.shadowColor),
            start = Offset(cx - w * 0.46f, torsoTop + h * 0.14f - shieldLift),
            end = Offset(cx - w * 0.28f, torsoTop + h * 0.44f - shieldLift)
        )
    )
    drawPath(paths.shield, LaInk, style = Stroke(2.5f))
    drawLine(
        LaGold.copy(alpha = 0.65f),
        Offset(cx - w * 0.43f, torsoTop + h * 0.30f - shieldLift),
        Offset(cx - w * 0.31f, torsoTop + h * 0.30f - shieldLift),
        2f
    )

    // Head: dark neck, shaded face, jaw/chin, cheek, helmet rim, two eyes.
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
    paths.neck.reset()
    paths.neck.moveTo(cx - w * 0.075f, torsoTop + h * 0.01f)
    paths.neck.quadraticTo(cx, torsoTop - h * 0.02f, cx + w * 0.075f, torsoTop + h * 0.01f)
    paths.neck.lineTo(cx + w * 0.06f, headCenterY + h * 0.04f)
    paths.neck.quadraticTo(cx, headCenterY + h * 0.07f, cx - w * 0.06f, headCenterY + h * 0.04f)
    paths.neck.close()
    drawPath(paths.neck, LaNight)
    drawPath(paths.neck, LaInk, style = Stroke(2f))
    drawCircle(
        brush = Brush.radialGradient(
            listOf(shade.lightColor, LaCream, shade.shadowColor),
            center = Offset(headCenterX - w * 0.04f, headCenterY - h * 0.04f),
            radius = w * 0.20f
        ),
        radius = w * 0.13f,
        center = Offset(headCenterX, headCenterY)
    )
    paths.jaw.reset()
    val jawL = headPoint(cx - w * 0.06f, headY + h * 0.09f)
    val jawC = headPoint(cx, headY + h * 0.12f)
    val jawR = headPoint(cx + w * 0.06f, headY + h * 0.09f)
    paths.jaw.moveTo(jawL.x, jawL.y)
    paths.jaw.quadraticTo(jawC.x, jawC.y, jawR.x, jawR.y)
    drawPath(paths.jaw, shade.lightColor.copy(alpha = 0.85f), style = Stroke(2.5f))
    drawOval(
        shade.rimColor.copy(alpha = 0.50f),
        Offset(headCenterX - w * 0.095f, headCenterY - h * 0.005f),
        Size(w * 0.06f, h * 0.028f)
    )

    paths.helm.reset()
    val helmA = headPoint(cx - w * 0.16f, headY)
    val helmTop = headPoint(cx, headY - h * 0.19f)
    val helmB = headPoint(cx + w * 0.16f, headY)
    val helmInB = headPoint(cx + w * 0.12f, headY - h * 0.05f)
    val helmInA = headPoint(cx - w * 0.12f, headY - h * 0.05f)
    paths.helm.moveTo(helmA.x, helmA.y)
    paths.helm.quadraticTo(helmTop.x, helmTop.y, helmB.x, helmB.y)
    paths.helm.lineTo(helmInB.x, helmInB.y)
    paths.helm.lineTo(helmInA.x, helmInA.y)
    paths.helm.close()
    val helmColor = if (armor.plated) LaHelm else armor.cloth
    drawPath(
        paths.helm,
        Brush.linearGradient(
            listOf(shade.lightColor, helmColor, shade.shadowColor),
            start = Offset(helmA.x, helmTop.y),
            end = Offset(helmB.x, headY)
        )
    )
    drawPath(paths.helm, LaInk, style = Stroke(2.5f))
    paths.helmRim.reset()
    paths.helmRim.moveTo(helmInA.x, helmInA.y)
    paths.helmRim.lineTo(helmA.x, helmA.y)
    paths.helmRim.quadraticTo(helmTop.x, helmTop.y, helmB.x, helmB.y)
    drawPath(paths.helmRim, shade.rimColor, style = Stroke(shade.rimWidth))
    paths.helmShine.reset()
    val shineA = headPoint(cx - w * 0.11f, headY - h * 0.09f)
    val shineB = headPoint(cx - w * 0.03f, headY - h * 0.15f)
    paths.helmShine.moveTo(shineA.x, shineA.y)
    paths.helmShine.quadraticTo(
        headPoint(cx - w * 0.09f, headY - h * 0.15f).x,
        headPoint(cx - w * 0.09f, headY - h * 0.15f).y,
        shineB.x, shineB.y
    )
    drawPath(paths.helmShine, Color.White.copy(alpha = 0.50f), style = Stroke(2f))
    if (armor.chain) {
        val crestA = headPoint(cx - w * 0.09f, headY - h * 0.07f)
        val crestB = headPoint(cx + w * 0.09f, headY - h * 0.07f)
        drawLine(Color.White.copy(alpha = 0.30f), crestA, crestB, 1.5f)
    }

    val eyeL = headPoint(cx - w * 0.035f, headY + h * 0.035f)
    val eyeR = headPoint(cx + w * 0.065f, headY + h * 0.035f)
    if (blink > 0.05f) {
        drawLine(
            LaInk,
            headPoint(cx - w * 0.065f, headY + h * 0.035f),
            headPoint(cx - w * 0.005f, headY + h * 0.035f),
            2.5f
        )
        drawLine(
            LaInk,
            headPoint(cx + w * 0.035f, headY + h * 0.035f),
            headPoint(cx + w * 0.095f, headY + h * 0.035f),
            2.5f
        )
    } else {
        drawCircle(LaInk, 3f, eyeL)
        drawCircle(LaInk, 3f, eyeR)
        drawCircle(Color.White.copy(alpha = 0.75f), 1f, Offset(eyeL.x - 0.8f, eyeL.y - 0.8f))
        drawCircle(Color.White.copy(alpha = 0.75f), 1f, Offset(eyeR.x - 0.8f, eyeR.y - 0.8f))
    }

    // Sword arm: shoulder, elbow, hand, then hilt and blade.
    val shoulderR = Offset(cx + w * 0.15f, torsoTop + h * 0.10f)
    val handX = shoulderR.x + w * 0.24f * (1f + pose.strike * 0.2f)
    val handYBase = shoulderR.y + h * 0.04f - pose.recovery * h * 0.02f
    val armLift = victoryLift * 0.85f * h * 0.16f
    val hand = Offset(handX, handYBase - armLift)
    val elbowR = Offset(
        shoulderR.x + w * 0.12f,
        shoulderR.y + h * 0.06f - pose.strike * h * 0.02f - armLift * 0.5f
    )
    laContact(shoulderR, w * 0.07f)
    laSegmentedLimb(shoulderR, elbowR, hand, shade, 11f)

    val rad = Math.toRadians((pose.bladeAngle - victoryLift * 18f).toDouble()).toFloat()
    val dx = sin(rad) * h * 0.40f * blade.lengthMul
    val dy = -cos(rad) * h * 0.40f * blade.lengthMul
    val tipX = handX + dx
    val tipY = hand.y + dy
    if (pose.trail > 0.04f) {
        paths.arc.reset()
        paths.arc.moveTo(handX - dx * 0.30f, hand.y - dy * 0.30f)
        paths.arc.quadraticTo(
            handX + dx * 0.70f - dy * 0.55f,
            hand.y + dy * 0.70f + dx * 0.55f,
            tipX, tipY
        )
        drawPath(paths.arc, Color.White.copy(alpha = 0.50f * pose.trail), style = Stroke(5f))
        drawPath(paths.arc, blade.color.copy(alpha = 0.35f * pose.trail), style = Stroke(11f))
    }
    drawLine(LaWood, Offset(handX - dx * 0.14f, hand.y - dy * 0.14f), hand, 7f)
    drawLine(
        brush = Brush.linearGradient(
            listOf(blade.color, Color.White, blade.color),
            start = hand,
            end = Offset(tipX, tipY)
        ),
        start = hand,
        end = Offset(tipX, tipY),
        strokeWidth = 9f * blade.widthMul
    )
    if (hurtFlash > 0f) {
        drawCircle(Color.White.copy(alpha = 0.35f * hurtFlash), w * 0.34f, Offset(cx, baseY - h * 0.42f))
    }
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
 * Animated vector knight. One LaunchedEffect owns the animation event id and
 * the timelines, so every new trigger starts from a fresh id with no stale
 * effect racing it. Breathing, blinking and cloak sway use one continuous clock.
 */
@Composable
fun LivingHero(
    armorId: String,
    swordId: String,
    animation: CombatAnimationState,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "living-hero-motion")
    val clockSeconds by transition.animateFloat(
        initialValue = 0f, targetValue = 3600f,
        animationSpec = infiniteRepeatable(tween(3_600_000, easing = LinearEasing), RepeatMode.Restart),
        label = "hero-clock"
    )
    val breath by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = EaseIn), RepeatMode.Reverse),
        label = "hero-breath"
    )
    val capePhase by transition.animateFloat(
        initialValue = 0f, targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "hero-sway"
    )
    val bobPhase by transition.animateFloat(
        initialValue = 0f, targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart),
        label = "hero-bob"
    )

    // Event id: the ONLY writer is the single animation effect below. It is
    // incremented before any timeline is touched and captured as `myId`, so a
    // superseded run can never set state after a newer trigger. Because the
    // increment and the animation live in one effect, there is no ordering race
    // between a writer effect and a reader effect keyed on the id.
    var animEventId by remember { mutableIntStateOf(0) }
    val attack = remember { Animatable(0f) }
    val hurt = remember { Animatable(0f) }
    val victory = remember { Animatable(0f) }
    val hurtFlash = remember { Animatable(0f) }
    val impact = remember { Animatable(0f) }

    LaunchedEffect(animation) {
        val myId = ++animEventId
        when (animation) {
            CombatAnimationState.HERO_ATTACK -> {
                attack.snapTo(0f)
                attack.animateTo(1f, tween(500, easing = LinearEasing))
                if (myId != animEventId) return@LaunchedEffect
                impact.snapTo(1f)
                impact.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 260f))
            }
            CombatAnimationState.HERO_HURT -> {
                hurt.snapTo(-1f)
                hurt.animateTo(0f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 220f))
                if (myId != animEventId) return@LaunchedEffect
                hurtFlash.snapTo(1f)
                hurtFlash.animateTo(0f, tween(260, easing = EaseOut))
                if (myId != animEventId) return@LaunchedEffect
                impact.snapTo(1f)
                impact.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 260f))
            }
            CombatAnimationState.VICTORY -> {
                victory.snapTo(0f)
                victory.animateTo(1f, tween(1200, easing = FastOutSlowInEasing))
            }
            else -> {
                attack.snapTo(0f)
                hurt.snapTo(0f)
                victory.snapTo(0f)
                impact.snapTo(0f)
            }
        }
    }

    val look = remember(armorId) { laArmor(armorId) }
    val blade = remember(swordId) { laSword(swordId) }
    val shade = remember(armorId) { laShade(look.cloth) }
    val paths = remember { LaKnightPaths() }

    Canvas(
        modifier.size(160.dp, 190.dp).graphicsLayer {
            // Impact squash/stretch: 14% wide, 12% flat, springy overshoot.
            val p = impact.value
            scaleX = 1f + p * 0.14f
            scaleY = 1f - p * 0.12f
        }
    ) {
        // Animatable reads stay in the draw phase.
        val attackValue = attack.value
        val hurtValue = hurt.value
        val victoryValue = victory.value
        val flashValue = hurtFlash.value
        val bob = sin(bobPhase.toDouble()).toFloat()
        val blink = laBlink(clockSeconds)

        val pose = laHeroPose(CombatAnimationState.HERO_ATTACK, attackValue)
        val hurtPose = laHeroPose(CombatAnimationState.HERO_HURT, 1f)
        val victoryPose = laHeroPose(CombatAnimationState.VICTORY, victoryValue)
        val mixed = when (animation) {
            CombatAnimationState.HERO_ATTACK -> pose
            CombatAnimationState.HERO_HURT -> hurtPose
            CombatAnimationState.VICTORY -> victoryPose
            else -> pose
        }

        val recoil = hurtValue * 22f
        val headTilt = -hurtValue * 14f
        val bounce = when (animation) {
            CombatAnimationState.VICTORY -> sin(victoryValue * 2f * PI).toFloat().coerceAtLeast(0f) * 12f
            CombatAnimationState.HERO_ATTACK -> mixed.strike * 5f
            else -> 0f
        }
        val shieldRaise = if (animation == CombatAnimationState.HERO_HURT) {
            (-hurtValue).coerceIn(0f, 1f)
        } else 0f
        val bodyTilt = if (animation == CombatAnimationState.HERO_HURT) -14f * hurtValue else mixed.lean

        drawLaKnight(
            armor = look,
            blade = blade,
            pose = mixed,
            breath = breath,
            capePhase = capePhase,
            headTilt = headTilt,
            bodyTilt = bodyTilt,
            shieldRaise = shieldRaise,
            recoil = recoil,
            bounce = bounce + bob * 2f,
            blink = blink,
            hurtFlash = flashValue,
            victoryLift = if (animation == CombatAnimationState.VICTORY) victoryValue else 0f,
            shade = shade,
            paths = paths
        )
    }
}

/**
 * Animated vector creature. Delayed death (180 ms hold, then 440 ms sink/fade),
 * directional hurt recoil, impact squash/stretch and drooping appendages.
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
    val transition = rememberInfiniteTransition(label = "living-creature-motion")
    val clockSeconds by transition.animateFloat(
        initialValue = 0f, targetValue = 3600f,
        animationSpec = infiniteRepeatable(tween(3_600_000, easing = LinearEasing), RepeatMode.Restart),
        label = "creature-clock"
    )
    val breath by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1250, easing = EaseIn), RepeatMode.Reverse),
        label = "creature-breath"
    )
    val appendagePhase by transition.animateFloat(
        initialValue = 0f, targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1700, easing = LinearEasing), RepeatMode.Restart),
        label = "creature-sway"
    )
    val auraPhase by transition.animateFloat(
        initialValue = 0f, targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(if (phase > 1) 900 else 2400, easing = LinearEasing), RepeatMode.Restart),
        label = "creature-aura"
    )

    val hurtAnim = remember { Animatable(0f) }
    val dieAnim = remember { Animatable(0f) }
    val phaseAnim = remember { Animatable(0f) }
    val impact = remember { Animatable(0f) }

    LaunchedEffect(hurt) {
        if (hurt) {
            hurtAnim.snapTo(1f)
            hurtAnim.animateTo(0f, tween(320, easing = EaseOut))
            impact.snapTo(1f)
            impact.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 260f))
        }
    }
    LaunchedEffect(dying) {
        if (dying) {
            dieAnim.snapTo(0f)
            delay(180)
            dieAnim.animateTo(1f, tween(440, easing = EaseIn))
        } else {
            dieAnim.snapTo(0f)
        }
    }
    LaunchedEffect(phase) {
        phaseAnim.snapTo(0f)
        phaseAnim.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
    }

    val look = remember(monsterId) { laMonster(monsterId) }
    val shade = remember(monsterId) { laShade(look.tint, rim = Color.White.copy(alpha = 0.42f)) }
    val paths = remember { LaCreaturePaths() }

    Canvas(
        modifier.size(if (look.boss) 190.dp else 150.dp, if (look.boss) 180.dp else 150.dp)
            .graphicsLayer {
                // Animatable reads here run in the layer/draw phase.
                val d = dieAnim.value
                val f = hurtAnim.value
                val punch = impact.value
                rotationZ = -f * 8f + d * 22f
                translationX = -f * 0.10f * 150f
                translationY = d * 0.18f * 150f
                scaleX = (1f - d * 0.18f) * (1f + punch * 0.14f)
                scaleY = (1f - d * 0.18f) * (1f - punch * 0.12f)
                // This composable owns the death fade; the stage stays at 1f.
                alpha = 1f - d
            }
    ) {
        val death = dieAnim.value
        val flash = hurtAnim.value
        val phaseValue = phaseAnim.value
        val aura = sin(auraPhase.toDouble()).toFloat()
        val appendage = sin(appendagePhase.toDouble() - 0.7f).toFloat()
        val blink = laBlink(clockSeconds + 2.5f)
        val eyeOffset = (operation.ordinal % 3 - 1) * 0.012f
        val squash = breath * (1f - death)

        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.5f
        val droop = death * h * 0.14f
        val bodyBrush = Brush.radialGradient(
            listOf(shade.lightColor, look.tint, shade.shadowColor),
            center = Offset(cx, cy - h * 0.17f),
            radius = h * 0.50f
        )

        drawOval(
            Color.Black.copy(alpha = 0.30f * (1f - death)),
            Offset(w * 0.16f, h * 0.88f), Size(w * 0.68f, h * 0.07f)
        )

        if (phase > 1 || look.boss) {
            val auraRadius = w * (0.42f + phase * 0.03f + aura * 0.04f) * phaseValue
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(look.tint.copy(alpha = 0.30f + aura * 0.12f), Color.Transparent),
                    center = Offset(cx, cy), radius = auraRadius
                ),
                radius = auraRadius, center = Offset(cx, cy)
            )
        }

        fun bodyOval(left: Float, top: Float, width: Float, height: Float, brush: Brush) {
            drawOval(
                brush,
                Offset(left, top),
                Size(width, height)
            )
            drawOval(
                shade.rimColor.copy(alpha = 0.55f),
                Offset(left + width * 0.16f, top + height * 0.08f),
                Size(width * 0.36f, height * 0.10f)
            )
        }
        fun bodyLine(x1: Float, y1: Float, x2: Float, y2: Float, color: Color, stroke: Float) {
            drawLine(color, Offset(x1, y1), Offset(x2, y2), stroke)
        }
        fun bodyPath(path: Path, points: FloatArray, brush: Brush, stroke: Color? = null) {
            path.reset()
            path.moveTo(points[0], points[1])
            for (i in 2 until points.size step 2) path.lineTo(points[i], points[i + 1])
            path.close()
            drawPath(path, brush)
            if (stroke != null) drawPath(path, stroke, style = Stroke(2f))
        }

        val squeezeX = 1f + squash * 0.06f
        val squeezeY = 1f - squash * 0.05f
        when (look.shape) {
            0 -> {
                bodyOval(
                    w * 0.5f - w * 0.34f * squeezeX,
                    h * 0.5f - h * 0.31f * squeezeY,
                    w * 0.68f * squeezeX, h * 0.62f * squeezeY, bodyBrush
                )
                bodyLine(w * 0.42f, h * 0.26f, w * 0.40f, h * 0.14f - appendage * h * 0.07f + droop, shade.lightColor, 4f)
                drawCircle(LaGold.copy(alpha = 0.8f), w * 0.03f, Offset(w * 0.40f, h * 0.14f - appendage * h * 0.07f + droop))
            }
            1 -> {
                bodyPath(paths.a, floatArrayOf(
                    w * 0.28f, h * 0.38f,
                    w * 0.22f, h * 0.16f - appendage * h * 0.06f + droop,
                    w * 0.40f, h * 0.32f
                ), bodyBrush)
                bodyPath(paths.b, floatArrayOf(
                    w * 0.60f, h * 0.34f,
                    w * 0.72f, h * 0.14f + appendage * h * 0.05f + droop,
                    w * 0.74f, h * 0.40f
                ), bodyBrush)
                bodyPath(paths.c, floatArrayOf(
                    w * 0.12f, h * 0.66f, w * 0.26f, h * 0.38f,
                    w * 0.72f, h * 0.36f, w * 0.90f, h * 0.58f,
                    w * 0.70f, h * 0.80f, w * 0.18f, h * 0.80f
                ), bodyBrush, LaInk)
            }
            2 -> {
                val flap = appendage * h * 0.08f
                bodyPath(paths.a, floatArrayOf(
                    w * 0.40f, h * 0.42f,
                    w * 0.02f, h * 0.18f - flap + droop,
                    w * 0.10f, h * 0.56f + flap * 0.3f + droop * 0.5f
                ), bodyBrush)
                bodyPath(paths.b, floatArrayOf(
                    w * 0.60f, h * 0.42f,
                    w * 0.98f, h * 0.18f - flap + droop,
                    w * 0.90f, h * 0.56f + flap * 0.3f + droop * 0.5f
                ), bodyBrush)
                bodyOval(
                    w * 0.5f - w * 0.16f * squeezeX,
                    h * 0.5f - h * 0.23f * squeezeY,
                    w * 0.32f * squeezeX, h * 0.46f * squeezeY, bodyBrush
                )
            }
            3 -> {
                drawRoundRect(
                    brush = bodyBrush,
                    topLeft = Offset(w * 0.5f - w * 0.28f * squeezeX, h * 0.5f - h * 0.25f * squeezeY),
                    size = Size(w * 0.56f * squeezeX, h * 0.50f * squeezeY),
                    cornerRadius = CornerRadius(10f, 10f)
                )
                bodyLine(w * 0.30f, h * 0.42f, w * 0.70f, h * 0.42f, Color.White.copy(alpha = 0.28f), 2f)
                bodyLine(w * 0.30f, h * 0.58f, w * 0.70f, h * 0.58f, Color.White.copy(alpha = 0.18f), 2f)
                bodyLine(w * 0.38f, h * 0.30f, w * 0.34f, h * 0.20f - appendage * h * 0.06f + droop, shade.lightColor, 4f)
                bodyLine(w * 0.62f, h * 0.30f, w * 0.66f, h * 0.20f - appendage * h * 0.06f + droop, shade.lightColor, 4f)
            }
            4 -> {
                drawArc(
                    brush = bodyBrush, startAngle = -90f, sweepAngle = 300f, useCenter = true,
                    topLeft = Offset(w * 0.18f, h * 0.22f), size = Size(w * 0.64f, h * 0.64f)
                )
                drawCircle(LaNight, w * 0.10f, Offset(w * 0.50f, h * 0.52f))
                bodyLine(w * 0.30f, h * 0.26f, w * 0.24f, h * 0.14f - appendage * h * 0.05f + droop, shade.lightColor, 4f)
            }
            5 -> {
                drawRoundRect(
                    brush = bodyBrush,
                    topLeft = Offset(w * 0.5f - w * 0.26f * squeezeX, h * 0.5f - h * 0.28f * squeezeY),
                    size = Size(w * 0.52f * squeezeX, h * 0.56f * squeezeY),
                    cornerRadius = CornerRadius(14f, 14f)
                )
                drawRect(
                    brush = Brush.linearGradient(
                        listOf(shade.lightColor, shade.shadowColor),
                        start = Offset(w * 0.18f, h * 0.48f), end = Offset(w * 0.82f, h * 0.58f)
                    ),
                    topLeft = Offset(w * 0.18f, h * 0.48f), size = Size(w * 0.64f, h * 0.10f)
                )
                bodyLine(w * 0.36f, h * 0.28f, w * 0.36f, h * 0.76f, Color.White.copy(alpha = 0.30f), 2f)
                bodyLine(w * 0.50f, h * 0.24f, w * 0.50f, h * 0.14f - appendage * h * 0.06f + droop, shade.lightColor, 5f)
                drawCircle(LaGold.copy(alpha = 0.8f), w * 0.03f, Offset(w * 0.50f, h * 0.14f - appendage * h * 0.06f + droop))
            }
            6 -> {
                val b = bodyPoint(w * 0.14f, h * 0.12f - appendage * h * 0.06f + droop)
                paths.wing.reset()
                paths.wing.moveTo(w * 0.20f, h * 0.56f)
                paths.wing.quadraticTo(b.x, b.y, w * 0.72f, h * 0.30f + droop * 0.5f)
                paths.wing.lineTo(w * 0.56f, h * 0.60f)
                paths.wing.close()
                drawPath(paths.wing, bodyBrush)
                drawPath(paths.wing, LaInk, style = Stroke(2f))
                drawCircle(bodyBrush, w * 0.12f, Offset(w * 0.68f, h * 0.40f))
            }
            7 -> {
                bodyPath(paths.a, floatArrayOf(
                    w * 0.50f, h * 0.28f, w * 0.16f, h * 0.82f, w * 0.84f, h * 0.82f
                ), bodyBrush)
                bodyOval(w * 0.34f, h * 0.22f, w * 0.32f, h * 0.30f, bodyBrush)
                bodyLine(w * 0.44f, h * 0.24f, w * 0.36f, h * 0.12f - appendage * h * 0.06f + droop, shade.lightColor, 4f)
            }
            8 -> {
                drawRoundRect(
                    brush = bodyBrush,
                    topLeft = Offset(w * 0.5f - w * 0.20f * squeezeX, h * 0.5f - h * 0.30f * squeezeY),
                    size = Size(w * 0.40f * squeezeX, h * 0.60f * squeezeY),
                    cornerRadius = CornerRadius(24f, 24f)
                )
                drawCircle(LaCream, w * 0.09f, Offset(w * 0.50f, h * 0.34f))
                bodyLine(w * 0.32f, h * 0.56f, w * 0.68f, h * 0.56f, Color.White.copy(alpha = 0.35f), 2f)
                bodyLine(w * 0.42f, h * 0.22f, w * 0.38f, h * 0.12f - appendage * h * 0.05f + droop, shade.lightColor, 4f)
            }
            else -> {
                bodyPath(paths.d, floatArrayOf(
                    w * 0.50f, h * 0.12f, w * 0.86f, h * 0.82f, w * 0.14f, h * 0.82f
                ), bodyBrush)
                drawCircle(LaGold.copy(alpha = 0.9f), w * 0.05f, Offset(w * 0.50f, h * 0.26f))
                bodyLine(w * 0.30f, h * 0.60f, w * 0.70f, h * 0.60f, LaGold.copy(alpha = 0.5f), 2f)
            }
        }

        // Eyes glow on later phases and close briefly on the blink cadence.
        val eye = Offset(w * (0.42f + eyeOffset), h * 0.50f)
        val eye2 = Offset(w * (0.58f + eyeOffset), h * 0.50f)
        val eyeRadius = w * 0.035f
        val glow = if (phase > 1) 0.30f + aura * 0.25f else 0f
        if (blink > 0.05f) {
            drawLine(LaInk, Offset(eye.x - eyeRadius, eye.y), Offset(eye.x + eyeRadius, eye.y), 2.5f)
            drawLine(LaInk, Offset(eye2.x - eyeRadius, eye2.y), Offset(eye2.x + eyeRadius, eye2.y), 2.5f)
        } else {
            if (glow > 0f) {
                drawCircle(look.tint.copy(alpha = glow), eyeRadius * 2.6f, eye)
                drawCircle(look.tint.copy(alpha = glow), eyeRadius * 2.6f, eye2)
            }
            drawCircle(Color.White, eyeRadius, eye)
            drawCircle(Color.White, eyeRadius, eye2)
            drawCircle(LaInk, eyeRadius * 0.45f, eye)
            drawCircle(LaInk, eyeRadius * 0.45f, eye2)
        }

        if (look.boss) {
            drawLine(LaGold, Offset(w * 0.32f, h * 0.12f), Offset(w * 0.68f, h * 0.12f), 5f)
            repeat(phase) { i ->
                drawCircle(LaGold, 4f, Offset(w * (0.40f + i * 0.10f), h * 0.07f))
            }
        }
        if (flash > 0f) {
            drawCircle(Color.White.copy(alpha = 0.55f * flash), w * 0.30f, Offset(cx, cy))
        }
    }
}

private fun bodyPoint(x: Float, y: Float): Offset = Offset(x, y)
