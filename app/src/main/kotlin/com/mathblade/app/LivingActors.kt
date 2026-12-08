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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Векторные персонажи в мультяшно-реалистичной манере.
 *
 * Приёмы, которые дают «мультяшность» без потери объёма:
 *  - карикатурные пропорции: голова ~30% роста, короткие ноги, крупные
 *    ступни и кисти;
 *  - толстая тёмная обводка по всему силуэту одинаковой толщины;
 *  - объём двумя градиентами (свет сверху-слева, тень снизу-справа)
 *    плюс маленький белый блик на металле и глазах;
 *  - контактная тень под каждой конечностью и под фигурой.
 *
 * Экспортируемые имена и сигнатуры сохранены: сцену боя и лагерь это
 * не ломает.
 */

// Палитра персонажей. Тёмный контур один на всех — это и есть «мультяшная» линия.
private val LaInk = Color(0xFF0A0D13)
private val LaGold = Color(0xFFF5D98A)
private val LaCream = Color(0xFFF2D3AE)
private val LaSkin = Color(0xFFE8B98C)
private val LaSteel = Color(0xFFD8DEE8)
private val LaHelm = Color(0xFFC6D0DC)
private val LaWood = Color(0xFF8A5A34)
private val LaNight = Color(0xFF22182A)
private val LaBlush = Color(0xFFD97A6C)

/** Толщина контура для 160dp-канвы; внутри Canvas масштабируется от размера. */
private fun DrawScope.inkWidth(scale: Float = 1f): Float =
    (size.minDimension * 0.022f).coerceAtLeast(1.6f) * scale

/**
 * Рецепт освещения для любой фигуры: [lightColor] и [shadowColor] дают
 * градиент, [rimColor] — тонкий контур со стороны света.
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
    lightColor = lerp(base, Color.White, 0.36f),
    shadowColor = lerp(base, Color.Black, 0.44f),
    rimColor = rim,
    outlineWidth = outlineWidth,
    rimWidth = rimWidth
)

/** Мягкий овал там, где конечность или шея входит в тело. */
internal fun DrawScope.laContact(center: Offset, radius: Float) {
    drawOval(
        Color.Black.copy(alpha = 0.28f),
        Offset(center.x - radius, center.y - radius * 0.42f),
        Size(radius * 2f, radius * 0.84f)
    )
}

/** Кость с толстым контуром и объёмом: базовая деталь конечностей. */
private fun DrawScope.laBone(a: Offset, b: Offset, shade: ShadeSpec, width: Float) {
    val outline = inkWidth(1.3f)
    drawLine(LaInk, a, b, width + outline)
    drawLine(
        brush = Brush.linearGradient(listOf(shade.lightColor, shade.shadowColor), start = a, end = b),
        start = a,
        end = b,
        strokeWidth = width
    )
    drawCircle(LaInk, width * 0.52f, a)
    drawCircle(shade.lightColor, width * 0.36f, a)
    drawCircle(LaInk, width * 0.52f, b)
    drawCircle(shade.shadowColor, width * 0.38f, b)
}

/** Два сегмента с видимым суставом: рука или нога. */
internal fun DrawScope.laSegmentedLimb(
    a: Offset,
    joint: Offset,
    b: Offset,
    shade: ShadeSpec,
    width: Float
) {
    laBone(a, joint, shade, width)
    laBone(joint, b, shade, width * 0.86f)
    drawCircle(LaInk, width * 0.68f, joint)
    drawCircle(shade.lightColor, width * 0.46f, joint)
}

/** Крупная ступня-«башмак»: один из главных признаков мультяшности. */
private fun DrawScope.laBoot(center: Offset, w: Float, h: Float, shade: ShadeSpec, faceRight: Boolean) {
    val direction = if (faceRight) 1f else -1f
    val left = center.x - w * (if (faceRight) 0.35f else 0.65f)
    drawOval(
        brush = Brush.linearGradient(
            listOf(shade.lightColor, shade.shadowColor),
            start = Offset(left, center.y - h),
            end = Offset(left + w, center.y + h)
        ),
        topLeft = Offset(left, center.y - h * 0.7f),
        size = Size(w, h * 1.4f)
    )
    drawOval(
        color = LaInk,
        topLeft = Offset(left, center.y - h * 0.7f),
        size = Size(w, h * 1.4f),
        style = Stroke(inkWidth(0.9f))
    )
    // Носок смотрит в сторону взгляда — так фигура читается сразу.
    drawOval(
        color = shade.lightColor.copy(alpha = 0.55f),
        topLeft = Offset(left + w * (if (faceRight) 0.42f else 0.10f), center.y - h * 0.42f),
        size = Size(w * 0.30f, h * 0.34f)
    )
    // Протектор подошвы.
    drawLine(
        color = LaInk.copy(alpha = 0.55f),
        start = Offset(left + w * 0.12f, center.y + h * 0.44f),
        end = Offset(left + w * 0.88f, center.y + h * 0.44f),
        strokeWidth = inkWidth(0.40f)
    )
    // Направление носа подошвы.
    drawLine(
        color = LaInk.copy(alpha = 0.35f),
        start = Offset(center.x + direction * w * 0.20f, center.y - h * 0.50f),
        end = Offset(center.x + direction * w * 0.20f, center.y + h * 0.42f),
        strokeWidth = inkWidth(0.25f)
    )
}

/** Кулак: круг с обводкой и бликом. */
private fun DrawScope.laFist(center: Offset, radius: Float, shade: ShadeSpec) {
    drawCircle(LaInk, radius * 1.14f, center)
    drawCircle(
        brush = Brush.radialGradient(
            listOf(shade.lightColor, shade.shadowColor),
            center = Offset(center.x - radius * 0.3f, center.y - radius * 0.3f),
            radius = radius * 1.4f
        ),
        radius = radius,
        center = center
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.35f),
        radius = radius * 0.26f,
        center = Offset(center.x - radius * 0.34f, center.y - radius * 0.36f)
    )
}

/** Глаз с бликом: белок, зрачок, маленький отблеск. */
private fun DrawScope.laEye(center: Offset, radius: Float, pupil: Color = LaInk, squint: Float = 0f) {
    drawOval(
        color = Color.White,
        topLeft = Offset(center.x - radius, center.y - radius * (1f - squint * 0.7f)),
        size = Size(radius * 2f, radius * 2f * (1f - squint * 0.7f))
    )
    drawOval(
        color = LaInk,
        topLeft = Offset(center.x - radius, center.y - radius * (1f - squint * 0.7f)),
        size = Size(radius * 2f, radius * 2f * (1f - squint * 0.7f)),
        style = Stroke(radius * 0.22f)
    )
    if (squint < 0.6f) {
        drawCircle(pupil, radius * 0.52f, Offset(center.x + radius * 0.10f, center.y + radius * 0.06f))
        drawCircle(
            Color.White.copy(alpha = 0.85f),
            radius * 0.20f,
            Offset(center.x + radius * 0.28f, center.y - radius * 0.28f)
        )
    }
}

/** Рот: дуга или ухмылка. [open] растягивает его в удивление. */
private fun DrawScope.laMouth(center: Offset, width: Float, open: Float, color: Color = LaNight) {
    val path = Path()
    val h = width * (0.28f + 0.34f * open)
    path.moveTo(center.x - width * 0.5f, center.y)
    path.quadraticTo(center.x, center.y + h, center.x + width * 0.5f, center.y)
    path.quadraticTo(center.x, center.y + h * 0.30f, center.x - width * 0.5f, center.y)
    path.close()
    drawPath(path, color)
    drawPath(path, LaInk, style = Stroke(width * 0.10f))
}

// ---------------------------------------------------------------- герой

private data class LaHeroLook(val cloth: Color, val chain: Boolean, val plated: Boolean, val cloak: Color)
private data class LaBlade(val color: Color, val widthMul: Float, val lengthMul: Float)
private enum class MonsterKind { SLIME, WOLF, BAT, TAXMAN, USURER, GOLEM, GRIFFIN, ROOT, SCRIBE, CHANCELLOR }
private data class LaMonsterLook(val tint: Color, val kind: MonsterKind, val boss: Boolean)

private fun laArmor(id: String): LaHeroLook = when (id) {
    "leather" -> LaHeroLook(Color(0xFF9A6538), false, false, Color(0xFF7A2E28))
    "chainmail" -> LaHeroLook(Color(0xFFAEBBCB), true, true, Color(0xFF2E4E7A))
    else -> LaHeroLook(Color(0xFF6B5442), false, false, Color(0xFF5A3A2A))
}

private fun laSword(id: String): LaBlade = when (id) {
    "apprentice" -> LaBlade(Color(0xFFDDE8F2), 1.0f, 0.20f)
    "caravan" -> LaBlade(Color(0xFFF0C45A), 1.1f, 0.24f)
    "remainder" -> LaBlade(Color(0xFF8CE4DC), 1.05f, 0.22f)
    "archmage" -> LaBlade(Color(0xFFC9A6FF), 1.25f, 0.28f)
    else -> LaBlade(Color(0xFFC47750), 0.9f, 0.17f)
}

private fun laMonster(id: String): LaMonsterLook = when (id) {
    "ancient_slime" -> LaMonsterLook(Color(0xFF4FC46A), MonsterKind.SLIME, true)
    "slime_add" -> LaMonsterLook(Color(0xFF62C878), MonsterKind.SLIME, false)
    "wolf_sub" -> LaMonsterLook(Color(0xFFA07A58), MonsterKind.WOLF, false)
    "bat_mul" -> LaMonsterLook(Color(0xFF7A6AB0), MonsterKind.BAT, false)
    "tax_div" -> LaMonsterLook(Color(0xFF5B82C0), MonsterKind.TAXMAN, false)
    "usurer_pct" -> LaMonsterLook(Color(0xFFB24A72), MonsterKind.USURER, false)
    "caravan_master" -> LaMonsterLook(Color(0xFFC8913C), MonsterKind.USURER, true)
    "golem_rem1", "golem_rem2" -> LaMonsterLook(Color(0xFF8496A4), MonsterKind.GOLEM, false)
    "remainder_keeper" -> LaMonsterLook(Color(0xFF9AAEC0), MonsterKind.GOLEM, true)
    "griffin_pow" -> LaMonsterLook(Color(0xFFD89A40), MonsterKind.GRIFFIN, false)
    "root_beast" -> LaMonsterLook(Color(0xFF4E9A5A), MonsterKind.ROOT, false)
    "scribe_combo" -> LaMonsterLook(Color(0xFF7058A8), MonsterKind.SCRIBE, false)
    "chronicler" -> LaMonsterLook(Color(0xFFC0603C), MonsterKind.SCRIBE, true)
    "archchancellor" -> LaMonsterLook(Color(0xFF9B6BE0), MonsterKind.CHANCELLOR, true)
    else -> LaMonsterLook(Color(0xFF6AA0B0), MonsterKind.SLIME, false)
}

/** Детерминированный ритм моргания: 3 с и 5 с в суперцикле 8 с. */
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

/** Таймлайн удара: замах, выпад, возврат. */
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
            val e = EaseOut.transform(p / 0.24f)
            LaHeroPose(e, 0f, 0f, -38f * e, -12f * e, -10f * e, 0f)
        }
        p < 0.60f -> {
            val e = FastOutSlowInEasing.transform((p - 0.24f) / 0.36f)
            LaHeroPose(0f, e, 0f, -38f + 160f * e, -12f + 58f * e, -10f + 23f * e, e)
        }
        else -> {
            val e = EaseOut.transform((p - 0.60f) / 0.40f)
            LaHeroPose(0f, 0f, e, 122f * (1f - e), 46f * (1f - e), 13f * (1f - e), 1f - e)
        }
    }
    CombatAnimationState.HERO_HURT -> LaHeroPose(0f, 0f, 0f, 36f, -18f, -16f, 0f)
    CombatAnimationState.VICTORY -> {
        val sway = sin(p * 2f * PI).toFloat()
        LaHeroPose(0f, 0f, 0f, -168f - 14f * sway, 0f, -6f, 0f)
    }
    else -> LaHeroPose(0f, 0f, 0f, 0f, 0f, 0f, 0f)
}

private class LaKnightPaths {
    val cloakBack = Path()
    val cloakMid = Path()
    val cloakFront = Path()
    val cloakRim = Path()
    val torso = Path()
    val plate = Path()
    val helm = Path()
    val visor = Path()
    val shieldShape = Path()
    val arc = Path()
}

/**
 * Рыцарь целиком. Пропорции карикатурные: голова диаметром около 30%
 * роста, торс короткий и широкий, ноги короткие, ступни крупные.
 */
private fun DrawScope.drawLaKnight(
    armor: LaHeroLook,
    blade: LaBlade,
    pose: LaHeroPose,
    breath: Float,
    cloakPhase: Float,
    headTilt: Float,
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
    val groundY = h * 0.94f - bounce
    val outline = inkWidth()

    // Контактная тень под фигурой.
    drawOval(
        Color.Black.copy(alpha = 0.34f),
        Offset(cx - w * 0.30f, groundY - h * 0.012f),
        Size(w * 0.60f, h * 0.055f)
    )

    // ---- плащ: три слоя со сдвигом фазы ----
    val cloakPush = (pose.strike * 0.6f + pose.recovery * 0.9f) * w * 0.14f
    fun buildCloak(path: Path, phase: Float, inset: Float) {
        val s = sin((cloakPhase + phase).toDouble()).toFloat()
        path.reset()
        path.moveTo(cx - w * 0.10f, groundY - h * 0.52f)
        path.quadraticTo(
            cx - w * 0.40f - cloakPush - s * w * 0.05f + inset,
            groundY - h * 0.36f - s * h * 0.045f,
            cx - w * 0.26f - cloakPush + inset,
            groundY - h * 0.04f + s * h * 0.02f
        )
        path.quadraticTo(
            cx - w * 0.04f + inset * 0.4f,
            groundY - h * 0.08f,
            cx + w * 0.10f + inset * 0.2f,
            groundY - h * 0.48f
        )
        path.close()
    }
    buildCloak(paths.cloakBack, -0.62f, w * 0.030f)
    buildCloak(paths.cloakMid, -0.30f, w * 0.015f)
    buildCloak(paths.cloakFront, 0f, 0f)
    drawPath(paths.cloakBack, shade.shadowColor.copy(alpha = 0.38f))
    drawPath(paths.cloakMid, armor.cloak.copy(alpha = 0.72f))
    drawPath(
        paths.cloakFront,
        Brush.linearGradient(
            listOf(lerp(armor.cloak, Color.White, 0.28f), armor.cloak, lerp(armor.cloak, Color.Black, 0.42f)),
            start = Offset(cx - w * 0.32f, groundY - h * 0.52f),
            end = Offset(cx + w * 0.08f, groundY - h * 0.02f)
        )
    )
    drawPath(paths.cloakFront, LaInk, style = Stroke(outline))
    paths.cloakRim.reset()
    paths.cloakRim.moveTo(cx - w * 0.10f, groundY - h * 0.52f)
    paths.cloakRim.quadraticTo(
        cx - w * 0.40f - cloakPush, groundY - h * 0.36f,
        cx - w * 0.26f - cloakPush, groundY - h * 0.04f
    )
    drawPath(paths.cloakRim, shade.rimColor, style = Stroke(outline * 0.65f))

    // ---- ноги: бедро, колено, голень, крупный башмак ----
    val stride = pose.strike * 12f
    val hipL = Offset(cx - w * 0.11f, groundY - h * 0.26f)
    val kneeL = Offset(cx - w * 0.14f - stride * 0.4f, groundY - h * 0.14f)
    val ankleL = Offset(cx - w * 0.15f - stride, groundY - h * 0.035f)
    val hipR = Offset(cx + w * 0.11f, groundY - h * 0.26f)
    val kneeR = Offset(cx + w * 0.14f + stride * 0.4f, groundY - h * 0.14f)
    val ankleR = Offset(cx + w * 0.15f + stride, groundY - h * 0.035f)
    laContact(hipL, w * 0.075f)
    laContact(hipR, w * 0.075f)
    laSegmentedLimb(hipL, kneeL, ankleL, shade, w * 0.085f)
    laSegmentedLimb(hipR, kneeR, ankleR, shade, w * 0.085f)
    laBoot(Offset(ankleL.x - w * 0.045f, ankleL.y + h * 0.018f), w * 0.20f, h * 0.055f, shade, faceRight = true)
    laBoot(Offset(ankleR.x + w * 0.045f, ankleR.y + h * 0.018f), w * 0.20f, h * 0.055f, shade, faceRight = true)

    // ---- торс: короткий и широкий, с нагрудником ----
    val torsoTop = groundY - h * 0.56f * (1f + breath * 0.025f)
    val torsoHalf = w * 0.185f * (1f - breath * 0.012f)
    val waistY = groundY - h * 0.26f
    paths.torso.reset()
    paths.torso.moveTo(cx - torsoHalf * 0.92f, torsoTop + h * 0.04f)
    paths.torso.quadraticTo(cx - torsoHalf, torsoTop, cx, torsoTop - h * 0.012f)
    paths.torso.quadraticTo(cx + torsoHalf, torsoTop, cx + torsoHalf * 0.92f, torsoTop + h * 0.04f)
    paths.torso.lineTo(cx + torsoHalf * 0.80f, waistY)
    paths.torso.quadraticTo(cx, waistY + h * 0.035f, cx - torsoHalf * 0.80f, waistY)
    paths.torso.close()
    drawPath(
        paths.torso,
        Brush.linearGradient(
            listOf(shade.lightColor, armor.cloth, shade.shadowColor),
            start = Offset(cx - torsoHalf, torsoTop),
            end = Offset(cx + torsoHalf, waistY)
        )
    )
    drawPath(paths.torso, LaInk, style = Stroke(outline))
    if (armor.chain) {
        // Кольчужная сетка: редкие штрихи, не сплошная заливка.
        var gy = torsoTop + h * 0.05f
        while (gy < waistY - h * 0.02f) {
            drawLine(
                color = Color.White.copy(alpha = 0.18f),
                start = Offset(cx - torsoHalf * 0.80f, gy),
                end = Offset(cx + torsoHalf * 0.80f, gy),
                strokeWidth = outline * 0.35f
            )
            gy += h * 0.045f
        }
    }
    if (armor.plated) {
        paths.plate.reset()
        paths.plate.moveTo(cx - w * 0.13f, torsoTop + h * 0.045f)
        paths.plate.quadraticTo(cx, torsoTop + h * 0.02f, cx + w * 0.13f, torsoTop + h * 0.045f)
        paths.plate.lineTo(cx + w * 0.10f, torsoTop + h * 0.19f)
        paths.plate.quadraticTo(cx, torsoTop + h * 0.22f, cx - w * 0.10f, torsoTop + h * 0.19f)
        paths.plate.close()
        drawPath(
            paths.plate,
            Brush.linearGradient(
                listOf(Color.White.copy(alpha = 0.75f), LaSteel, shade.shadowColor),
                start = Offset(cx - w * 0.13f, torsoTop),
                end = Offset(cx + w * 0.13f, torsoTop + h * 0.22f)
            )
        )
        drawPath(paths.plate, LaInk, style = Stroke(outline * 0.8f))
    }
    // Ремень.
    drawRoundRect(
        color = LaWood,
        topLeft = Offset(cx - torsoHalf * 0.82f, waistY - h * 0.028f),
        size = Size(torsoHalf * 1.64f, h * 0.045f),
        cornerRadius = CornerRadius(h * 0.02f, h * 0.02f)
    )
    drawRoundRect(
        color = LaInk,
        topLeft = Offset(cx - torsoHalf * 0.82f, waistY - h * 0.028f),
        size = Size(torsoHalf * 1.64f, h * 0.045f),
        cornerRadius = CornerRadius(h * 0.02f, h * 0.02f),
        style = Stroke(outline * 0.6f)
    )
    drawRoundRect(
        color = LaGold,
        topLeft = Offset(cx - w * 0.030f, waistY - h * 0.030f),
        size = Size(w * 0.060f, h * 0.048f),
        cornerRadius = CornerRadius(h * 0.012f, h * 0.012f)
    )

    // ---- голова: крупная, с лицом и шлемом ----
    val headRadius = h * 0.135f
    val headCenter = Offset(
        cx + headTilt * w * 0.004f,
        torsoTop - headRadius * 0.92f - breath * h * 0.008f
    )
    // Шея.
    drawRoundRect(
        color = LaNight,
        topLeft = Offset(headCenter.x - w * 0.05f, headCenter.y + headRadius * 0.55f),
        size = Size(w * 0.10f, h * 0.07f),
        cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
    )
    // Лицо.
    drawCircle(
        brush = Brush.radialGradient(
            listOf(lerp(LaSkin, Color.White, 0.30f), LaSkin, lerp(LaSkin, Color.Black, 0.30f)),
            center = Offset(headCenter.x - headRadius * 0.32f, headCenter.y - headRadius * 0.36f),
            radius = headRadius * 1.7f
        ),
        radius = headRadius,
        center = headCenter
    )
    drawCircle(LaInk, headRadius, headCenter, style = Stroke(outline))
    // Уши.
    drawCircle(shade.lightColor, headRadius * 0.20f, Offset(headCenter.x - headRadius * 0.96f, headCenter.y + headRadius * 0.10f))
    drawCircle(shade.lightColor, headRadius * 0.20f, Offset(headCenter.x + headRadius * 0.96f, headCenter.y + headRadius * 0.10f))
    // Румянец и глаза.
    drawCircle(LaBlush.copy(alpha = 0.30f), headRadius * 0.22f, Offset(headCenter.x - headRadius * 0.52f, headCenter.y + headRadius * 0.30f))
    drawCircle(LaBlush.copy(alpha = 0.30f), headRadius * 0.22f, Offset(headCenter.x + headRadius * 0.52f, headCenter.y + headRadius * 0.30f))
    if (blink > 0.05f) {
        drawLine(
            LaInk,
            Offset(headCenter.x - headRadius * 0.48f, headCenter.y + headRadius * 0.05f),
            Offset(headCenter.x - headRadius * 0.12f, headCenter.y + headRadius * 0.05f),
            outline * 0.8f
        )
        drawLine(
            LaInk,
            Offset(headCenter.x + headRadius * 0.12f, headCenter.y + headRadius * 0.05f),
            Offset(headCenter.x + headRadius * 0.48f, headCenter.y + headRadius * 0.05f),
            outline * 0.8f
        )
    } else {
        laEye(Offset(headCenter.x - headRadius * 0.30f, headCenter.y + headRadius * 0.02f), headRadius * 0.24f)
        laEye(Offset(headCenter.x + headRadius * 0.30f, headCenter.y + headRadius * 0.02f), headRadius * 0.24f)
    }
    laMouth(Offset(headCenter.x, headCenter.y + headRadius * 0.50f), headRadius * 0.40f, open = 0f)

    // Шлем: купол с гребнем и поднятым забралом.
    paths.helm.reset()
    paths.helm.moveTo(headCenter.x - headRadius * 1.10f, headCenter.y - headRadius * 0.16f)
    paths.helm.quadraticTo(
        headCenter.x - headRadius * 0.95f, headCenter.y - headRadius * 1.45f,
        headCenter.x, headCenter.y - headRadius * 1.40f
    )
    paths.helm.quadraticTo(
        headCenter.x + headRadius * 0.95f, headCenter.y - headRadius * 1.45f,
        headCenter.x + headRadius * 1.10f, headCenter.y - headRadius * 0.16f
    )
    paths.helm.quadraticTo(
        headCenter.x, headCenter.y - headRadius * 0.42f,
        headCenter.x - headRadius * 1.10f, headCenter.y - headRadius * 0.16f
    )
    paths.helm.close()
    val helmColor = if (armor.plated) LaHelm else armor.cloth
    drawPath(
        paths.helm,
        Brush.linearGradient(
            listOf(lerp(helmColor, Color.White, 0.45f), helmColor, lerp(helmColor, Color.Black, 0.35f)),
            start = Offset(headCenter.x - headRadius, headCenter.y - headRadius * 1.4f),
            end = Offset(headCenter.x + headRadius, headCenter.y)
        )
    )
    drawPath(paths.helm, LaInk, style = Stroke(outline))
    // Блик на шлеме.
    drawPath(
        paths.helm,
        Color.White.copy(alpha = 0.45f),
        style = Stroke(outline * 0.9f)
    )
    drawOval(
        color = Color.White.copy(alpha = 0.55f),
        topLeft = Offset(headCenter.x - headRadius * 0.62f, headCenter.y - headRadius * 1.16f),
        size = Size(headRadius * 0.55f, headRadius * 0.26f)
    )
    // Гребень.
    paths.visor.reset()
    paths.visor.moveTo(headCenter.x, headCenter.y - headRadius * 1.40f)
    paths.visor.quadraticTo(
        headCenter.x + headRadius * 0.30f, headCenter.y - headRadius * 1.85f,
        headCenter.x + headRadius * 0.05f, headCenter.y - headRadius * 2.05f
    )
    paths.visor.quadraticTo(
        headCenter.x - headRadius * 0.10f, headCenter.y - headRadius * 1.70f,
        headCenter.x, headCenter.y - headRadius * 1.40f
    )
    paths.visor.close()
    drawPath(paths.visor, armor.cloak)
    drawPath(paths.visor, LaInk, style = Stroke(outline * 0.7f))

    // ---- левая рука со щитом ----
    val shieldLift = if (victoryLift > 0f) victoryLift * h * 0.10f else 0f
    val shoulderL = Offset(cx - torsoHalf * 0.92f, torsoTop + h * 0.05f)
    val elbowL = Offset(cx - torsoHalf * 1.55f, torsoTop + h * 0.14f - shieldLift * 0.4f)
    val handL = Offset(cx - torsoHalf * 1.55f, torsoTop + h * 0.24f - shieldLift)
    laContact(shoulderL, w * 0.065f)
    laSegmentedLimb(shoulderL, elbowL, handL, shade, w * 0.080f)
    laFist(handL, w * 0.042f, shade)

    paths.shieldShape.reset()
    paths.shieldShape.moveTo(handL.x - w * 0.055f, handL.y - h * 0.055f)
    paths.shieldShape.lineTo(handL.x + w * 0.115f, handL.y - h * 0.075f)
    paths.shieldShape.lineTo(handL.x + w * 0.115f, handL.y + h * 0.075f)
    paths.shieldShape.quadraticTo(handL.x + w * 0.03f, handL.y + h * 0.145f, handL.x - w * 0.055f, handL.y + h * 0.055f)
    paths.shieldShape.close()
    drawPath(
        paths.shieldShape,
        Brush.linearGradient(
            listOf(shade.lightColor, armor.cloth, shade.shadowColor),
            start = Offset(handL.x - w * 0.055f, handL.y - h * 0.075f),
            end = Offset(handL.x + w * 0.115f, handL.y + h * 0.145f)
        )
    )
    drawPath(paths.shieldShape, LaInk, style = Stroke(outline))
    drawLine(
        color = LaGold,
        start = Offset(handL.x - w * 0.030f, handL.y - h * 0.005f),
        end = Offset(handL.x + w * 0.090f, handL.y - h * 0.010f),
        strokeWidth = outline * 1.2f
    ).also {
        drawCircle(LaGold, w * 0.020f, Offset(handL.x + w * 0.030f, handL.y + h * 0.020f))
    }

    // ---- правая рука с мечом ----
    val armLift = victoryLift * h * 0.14f
    val shoulderR = Offset(cx + torsoHalf * 0.92f, torsoTop + h * 0.05f)
    val elbowR = Offset(
        cx + torsoHalf * 1.45f,
        torsoTop + h * 0.13f - pose.strike * h * 0.03f - armLift * 0.5f
    )
    val handR = Offset(
        cx + torsoHalf * 1.55f + pose.strike * w * 0.06f,
        torsoTop + h * 0.21f - armLift
    )
    laContact(shoulderR, w * 0.065f)
    laSegmentedLimb(shoulderR, elbowR, handR, shade, w * 0.080f)
    laFist(handR, w * 0.042f, shade)

    val rad = Math.toRadians((pose.bladeAngle - victoryLift * 16f).toDouble()).toFloat()
    val dx = sin(rad) * h * 0.42f * blade.lengthMul
    val dy = -cos(rad) * h * 0.42f * blade.lengthMul
    val hiltEnd = Offset(handR.x - dx * 0.18f, handR.y - dy * 0.18f)
    val tip = Offset(handR.x + dx, handR.y + dy)

    if (pose.trail > 0.04f) {
        paths.arc.reset()
        paths.arc.moveTo(handR.x - dx * 0.26f, handR.y - dy * 0.26f)
        paths.arc.quadraticTo(
            handR.x + dx * 0.66f - dy * 0.50f,
            handR.y + dy * 0.66f + dx * 0.50f,
            tip.x, tip.y
        )
        drawPath(paths.arc, Color.White.copy(alpha = 0.42f * pose.trail), style = Stroke(outline * 3.4f))
        drawPath(paths.arc, blade.color.copy(alpha = 0.30f * pose.trail), style = Stroke(outline * 6.6f))
    }
    // Рукоять.
    drawLine(LaInk, hiltEnd, handR, w * 0.055f)
    drawLine(LaWood, hiltEnd, handR, w * 0.036f)
    // Гарда.
    val guardDx = cos(rad) * w * 0.055f
    val guardDy = sin(rad) * w * 0.055f
    drawLine(
        LaInk,
        Offset(handR.x + guardDx, handR.y + guardDy),
        Offset(handR.x - guardDx, handR.y - guardDy),
        outline * 1.6f
    )
    drawLine(
        LaGold,
        Offset(handR.x + guardDx, handR.y + guardDy),
        Offset(handR.x - guardDx, handR.y - guardDy),
        outline * 1.0f
    )
    // Клинок.
    drawLine(LaInk, handR, tip, w * 0.055f * blade.widthMul)
    drawLine(
        brush = Brush.linearGradient(
            listOf(lerp(blade.color, Color.White, 0.55f), blade.color, lerp(blade.color, Color.Black, 0.25f)),
            start = handR,
            end = tip
        ),
        start = handR,
        end = tip,
        strokeWidth = w * 0.036f * blade.widthMul
    )
    // Блик по кромке.
    drawLine(
        color = Color.White.copy(alpha = 0.60f),
        start = Offset(handR.x + dx * 0.20f, handR.y + dy * 0.20f),
        end = Offset(handR.x + dx * 0.92f, handR.y + dy * 0.92f),
        strokeWidth = w * 0.010f
    )

    if (hurtFlash > 0f) {
        drawCircle(
            Color.White.copy(alpha = 0.30f * hurtFlash),
            headRadius * 2.4f,
            Offset(cx, groundY - h * 0.40f)
        )
    }
}

/**
 * Живой рыцарь. Один `LaunchedEffect` владеет и идентификатором события,
 * и таймлайнами, поэтому новый триггер не может быть перебит старым.
 */
@Composable
fun LivingHero(
    armorId: String,
    swordId: String,
    animation: CombatAnimationState,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "hero-motion")
    val clockSeconds by transition.animateFloat(
        initialValue = 0f, targetValue = 3600f,
        animationSpec = infiniteRepeatable(tween(3_600_000, easing = LinearEasing), RepeatMode.Restart),
        label = "hero-clock"
    )
    val breath by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1150, easing = EaseIn), RepeatMode.Reverse),
        label = "hero-breath"
    )
    val cloakPhase by transition.animateFloat(
        initialValue = 0f, targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2800, easing = LinearEasing), RepeatMode.Restart),
        label = "hero-sway"
    )
    val bobPhase by transition.animateFloat(
        initialValue = 0f, targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "hero-bob"
    )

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
                hurtFlash.animateTo(0f, tween(280, easing = EaseOut))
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
        modifier.size(160.dp, 200.dp).graphicsLayer {
            val p = impact.value
            scaleX = 1f + p * 0.12f
            scaleY = 1f - p * 0.10f
        }
    ) {
        val attackValue = attack.value
        val hurtValue = hurt.value
        val victoryValue = victory.value
        val flashValue = hurtFlash.value
        val bob = sin(bobPhase.toDouble()).toFloat()
        val blink = laBlink(clockSeconds)

        val attackPose = laHeroPose(CombatAnimationState.HERO_ATTACK, attackValue)
        val hurtPose = laHeroPose(CombatAnimationState.HERO_HURT, hurtValue)
        val victoryPose = laHeroPose(CombatAnimationState.VICTORY, victoryValue)
        val mixed = when (animation) {
            CombatAnimationState.HERO_ATTACK -> attackPose
            CombatAnimationState.HERO_HURT -> hurtPose
            CombatAnimationState.VICTORY -> victoryPose
            else -> laHeroPose(CombatAnimationState.IDLE, 0f)
        }

        val recoil = -hurtValue * 20f
        val headTilt = -hurtValue * 12f
        val bounce = when (animation) {
            CombatAnimationState.VICTORY -> sin(victoryValue * 2f * PI).toFloat().coerceAtLeast(0f) * 12f
            CombatAnimationState.HERO_ATTACK -> mixed.strike * 5f
            else -> bob * 2f
        }

        drawLaKnight(
            armor = look,
            blade = blade,
            pose = mixed,
            breath = breath,
            cloakPhase = cloakPhase,
            headTilt = headTilt,
            recoil = recoil,
            bounce = bounce,
            blink = blink,
            hurtFlash = flashValue,
            victoryLift = if (animation == CombatAnimationState.VICTORY) victoryValue else 0f,
            shade = shade,
            paths = paths
        )
    }
}

// -------------------------------------------------------------- монстры

private class LaCreaturePaths {
    val a = Path()
    val b = Path()
    val c = Path()
    val d = Path()
    val wing = Path()
    val robe = Path()
}

/**
 * Живое существо. У каждого вида свой силуэт: слизь — капля, волк — на
 * четырёх лапах, мышь — с перепонками крыльев, голем — из блоков, грифон
 * — с клювом и крыльями, писарь — в мантии со свитком.
 *
 * Смерть: короткая пауза, затем сползание и растворение.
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
    val transition = rememberInfiniteTransition(label = "creature-motion")
    val clockSeconds by transition.animateFloat(
        initialValue = 0f, targetValue = 3600f,
        animationSpec = infiniteRepeatable(tween(3_600_000, easing = LinearEasing), RepeatMode.Restart),
        label = "creature-clock"
    )
    val breath by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1300, easing = EaseIn), RepeatMode.Reverse),
        label = "creature-breath"
    )
    val appendagePhase by transition.animateFloat(
        initialValue = 0f, targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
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
            hurtAnim.animateTo(0f, tween(340, easing = EaseOut))
            impact.snapTo(1f)
            impact.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 260f))
        }
    }
    LaunchedEffect(dying) {
        if (dying) {
            dieAnim.snapTo(0f)
            delay(180)
            dieAnim.animateTo(1f, tween(460, easing = EaseIn))
        } else {
            dieAnim.snapTo(0f)
        }
    }
    LaunchedEffect(phase) {
        phaseAnim.snapTo(0f)
        phaseAnim.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
    }

    val look = remember(monsterId) { laMonster(monsterId) }
    val shade = remember(monsterId) { laShade(look.tint, rim = Color.White.copy(alpha = 0.45f)) }
    val paths = remember { LaCreaturePaths() }

    Canvas(
        modifier.size(if (look.boss) 200.dp else 160.dp, if (look.boss) 190.dp else 160.dp)
            .graphicsLayer {
                val d = dieAnim.value
                val f = hurtAnim.value
                val punch = impact.value
                rotationZ = -f * 7f + d * 20f
                translationX = -f * 0.09f * 150f
                translationY = d * 0.16f * 150f
                scaleX = (1f - d * 0.16f) * (1f + punch * 0.12f)
                scaleY = (1f - d * 0.16f) * (1f - punch * 0.10f)
                alpha = 1f - d
            }
    ) {
        val death = dieAnim.value
        val flashValue = hurtAnim.value
        val phaseValue = phaseAnim.value
        val aura = sin(auraPhase.toDouble()).toFloat()
        val appendage = sin(appendagePhase.toDouble() - 0.7f).toFloat()
        val blink = laBlink(clockSeconds + 2.5f)
        val breathValue = breath * (1f - death)
        val outline = inkWidth()

        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val groundY = h * 0.92f + death * h * 0.06f
        val bodyBrush = Brush.radialGradient(
            listOf(
                lerp(look.tint, Color.White, 0.38f),
                look.tint,
                lerp(look.tint, Color.Black, 0.46f)
            ),
            center = Offset(cx - w * 0.10f, h * 0.34f),
            radius = h * 0.60f
        )

        // Тень под существом.
        drawOval(
            Color.Black.copy(alpha = 0.30f * (1f - death)),
            Offset(cx - w * 0.30f, groundY - h * 0.015f),
            Size(w * 0.60f, h * 0.055f)
        )

        // Аура поздних фаз.
        if (phase > 1 || look.boss) {
            val auraRadius = w * (0.40f + phase * 0.035f + aura * 0.04f) * phaseValue
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(look.tint.copy(alpha = 0.26f + aura * 0.12f), Color.Transparent),
                    center = Offset(cx, h * 0.52f),
                    radius = auraRadius
                ),
                radius = auraRadius,
                center = Offset(cx, h * 0.52f)
            )
        }

        val eyePupil = if (phase > 1) Color(0xFFFF7A4C) else LaInk
        val squint = if (death > 0.3f) 0.8f else 0f
        val glow = if (phase > 1) 0.28f + aura * 0.20f else 0f

        when (look.kind) {
            MonsterKind.SLIME -> {
                val squash = 1f + 0.07f * sin(appendagePhase.toDouble()).toFloat() * (1f - death)
                val bodyW = w * 0.62f / squash
                val bodyH = h * 0.50f * squash
                drawOval(
                    brush = bodyBrush,
                    topLeft = Offset(cx - bodyW / 2f, groundY - bodyH * 1.02f),
                    size = Size(bodyW, bodyH)
                )
                drawOval(
                    color = LaInk,
                    topLeft = Offset(cx - bodyW / 2f, groundY - bodyH * 1.02f),
                    size = Size(bodyW, bodyH),
                    style = Stroke(outline)
                )
                // Верхний блик — «желейность».
                drawOval(
                    color = Color.White.copy(alpha = 0.48f),
                    topLeft = Offset(cx - bodyW * 0.28f, groundY - bodyH * 0.92f),
                    size = Size(bodyW * 0.30f, bodyH * 0.20f)
                )
                // Капли желе сверху.
                drawCircle(
                    brush = bodyBrush,
                    radius = w * 0.045f,
                    center = Offset(cx - w * 0.10f, groundY - bodyH * 1.06f + appendage * h * 0.01f)
                )
                drawCircle(
                    brush = bodyBrush,
                    radius = w * 0.030f,
                    center = Offset(cx + w * 0.12f, groundY - bodyH * 1.10f - appendage * h * 0.01f)
                )
                laEye(Offset(cx - bodyW * 0.20f, groundY - bodyH * 0.62f), w * 0.055f, eyePupil, squint)
                laEye(Offset(cx + bodyW * 0.20f, groundY - bodyH * 0.62f), w * 0.055f, eyePupil, squint)
                laMouth(Offset(cx, groundY - bodyH * 0.34f), w * 0.13f, open = 0.35f)
            }

            MonsterKind.WOLF -> {
                val legSwing = appendage * h * 0.02f
                // Хвост.
                paths.d.reset()
                paths.d.moveTo(cx - w * 0.30f, groundY - h * 0.34f)
                paths.d.quadraticTo(
                    cx - w * 0.46f, groundY - h * 0.48f - appendage * h * 0.03f,
                    cx - w * 0.40f, groundY - h * 0.56f
                )
                paths.d.quadraticTo(
                    cx - w * 0.34f, groundY - h * 0.44f,
                    cx - w * 0.26f, groundY - h * 0.36f
                )
                paths.d.close()
                drawPath(paths.d, bodyBrush)
                drawPath(paths.d, LaInk, style = Stroke(outline * 0.8f))
                // Задние и передние лапы.
                for (x in listOf(-0.24f, -0.10f, 0.12f, 0.24f)) {
                    val swing = if (x < 0) legSwing else -legSwing
                    drawLine(
                        LaInk,
                        Offset(cx + w * x, groundY - h * 0.30f),
                        Offset(cx + w * x + swing, groundY - h * 0.02f),
                        w * 0.070f
                    )
                    drawLine(
                        brush = Brush.linearGradient(
                            listOf(shade.lightColor, shade.shadowColor),
                            start = Offset(cx + w * x, groundY - h * 0.30f),
                            end = Offset(cx + w * x + swing, groundY - h * 0.02f)
                        ),
                        start = Offset(cx + w * x, groundY - h * 0.30f),
                        end = Offset(cx + w * x + swing, groundY - h * 0.02f),
                        strokeWidth = w * 0.048f
                    )
                    drawOval(
                        color = shade.shadowColor,
                        topLeft = Offset(cx + w * x + swing - w * 0.035f, groundY - h * 0.035f),
                        size = Size(w * 0.070f, h * 0.030f)
                    )
                }
                // Корпус.
                drawOval(
                    brush = bodyBrush,
                    topLeft = Offset(cx - w * 0.32f, groundY - h * 0.46f),
                    size = Size(w * 0.64f, h * 0.30f)
                )
                drawOval(
                    color = LaInk,
                    topLeft = Offset(cx - w * 0.32f, groundY - h * 0.46f),
                    size = Size(w * 0.64f, h * 0.30f),
                    style = Stroke(outline)
                )
                // Голова с мордой.
                val headC = Offset(cx + w * 0.24f, groundY - h * 0.50f)
                drawCircle(LaInk, w * 0.155f, headC)
                drawCircle(bodyBrush, w * 0.140f, headC)
                drawOval(
                    brush = bodyBrush,
                    topLeft = Offset(headC.x - w * 0.02f, headC.y + h * 0.02f),
                    size = Size(w * 0.16f, h * 0.10f)
                )
                drawOval(
                    color = LaInk,
                    topLeft = Offset(headC.x - w * 0.02f, headC.y + h * 0.02f),
                    size = Size(w * 0.16f, h * 0.10f),
                    style = Stroke(outline * 0.7f)
                )
                drawCircle(LaNight, w * 0.028f, Offset(headC.x + w * 0.115f, headC.y + h * 0.035f))
                // Уши.
                fun wolfEar(baseX: Float, tilt: Float) {
                    val ear = Path()
                    ear.moveTo(headC.x + baseX - w * 0.035f, headC.y - h * 0.06f)
                    ear.lineTo(headC.x + baseX + tilt, headC.y - h * 0.20f)
                    ear.lineTo(headC.x + baseX + w * 0.045f, headC.y - h * 0.055f)
                    ear.close()
                    drawPath(ear, bodyBrush)
                    drawPath(ear, LaInk, style = Stroke(outline * 0.7f))
                }
                wolfEar(-w * 0.06f, -w * 0.02f)
                wolfEar(w * 0.05f, w * 0.02f)
                laEye(Offset(headC.x - w * 0.03f, headC.y - h * 0.01f), w * 0.036f, eyePupil, squint)
                laEye(Offset(headC.x + w * 0.06f, headC.y - h * 0.01f), w * 0.030f, eyePupil, squint)
                // Клыки.
                drawLine(
                    Color.White,
                    Offset(headC.x + w * 0.055f, headC.y + h * 0.055f),
                    Offset(headC.x + w * 0.075f, headC.y + h * 0.085f),
                    outline * 1.2f
                )
            }

            MonsterKind.BAT -> {
                val flap = appendage * h * 0.10f
                fun wing(sign: Float) {
                    paths.wing.reset()
                    paths.wing.moveTo(cx + sign * w * 0.08f, h * 0.44f)
                    paths.wing.quadraticTo(
                        cx + sign * w * 0.34f, h * 0.20f - flap,
                        cx + sign * w * 0.50f, h * 0.40f
                    )
                    paths.wing.quadraticTo(
                        cx + sign * w * 0.34f, h * 0.40f + flap * 0.4f,
                        cx + sign * w * 0.26f, h * 0.56f
                    )
                    paths.wing.lineTo(cx + sign * w * 0.10f, h * 0.52f)
                    paths.wing.close()
                    drawPath(paths.wing, bodyBrush)
                    drawPath(paths.wing, LaInk, style = Stroke(outline * 0.85f))
                    // Перепонки.
                    for (i in 1..2) {
                        val t = i / 3f
                        drawLine(
                            color = LaInk.copy(alpha = 0.45f),
                            start = Offset(cx + sign * w * 0.10f, h * 0.50f),
                            end = Offset(
                                cx + sign * (w * 0.20f + w * 0.24f * t),
                                h * (0.42f - 0.16f * t) - flap * t
                            ),
                            strokeWidth = outline * 0.4f
                        )
                    }
                }
                wing(-1f)
                wing(1f)
                // Тело.
                drawOval(
                    brush = bodyBrush,
                    topLeft = Offset(cx - w * 0.11f, h * 0.38f),
                    size = Size(w * 0.22f, h * 0.28f)
                )
                drawOval(
                    color = LaInk,
                    topLeft = Offset(cx - w * 0.11f, h * 0.38f),
                    size = Size(w * 0.22f, h * 0.28f),
                    style = Stroke(outline * 0.9f)
                )
                // Голова с ушами.
                val headC = Offset(cx, h * 0.34f)
                drawCircle(bodyBrush, w * 0.095f, headC)
                drawCircle(LaInk, w * 0.095f, headC, style = Stroke(outline * 0.9f))
                fun batEar(sign: Float) {
                    val ear = Path()
                    ear.moveTo(headC.x + sign * w * 0.05f, headC.y - h * 0.04f)
                    ear.lineTo(headC.x + sign * w * 0.085f, headC.y - h * 0.16f)
                    ear.lineTo(headC.x + sign * w * 0.015f, headC.y - h * 0.055f)
                    ear.close()
                    drawPath(ear, bodyBrush)
                    drawPath(ear, LaInk, style = Stroke(outline * 0.6f))
                }
                batEar(-1f)
                batEar(1f)
                laEye(Offset(headC.x - w * 0.035f, headC.y), w * 0.026f, eyePupil, squint)
                laEye(Offset(headC.x + w * 0.035f, headC.y), w * 0.026f, eyePupil, squint)
                // Клыки.
                drawLine(
                    Color.White,
                    Offset(headC.x - w * 0.020f, headC.y + h * 0.040f),
                    Offset(headC.x - w * 0.020f, headC.y + h * 0.070f),
                    outline
                )
                drawLine(
                    Color.White,
                    Offset(headC.x + w * 0.020f, headC.y + h * 0.040f),
                    Offset(headC.x + w * 0.020f, headC.y + h * 0.070f),
                    outline
                )
            }

            MonsterKind.TAXMAN, MonsterKind.USURER -> {
                val isUsurer = look.kind == MonsterKind.USURER
                val torsoW = w * 0.52f
                val torsoH = h * 0.44f
                // Широкая мантия.
                drawRoundRect(
                    brush = bodyBrush,
                    topLeft = Offset(cx - torsoW / 2f, groundY - torsoH),
                    size = Size(torsoW, torsoH),
                    cornerRadius = CornerRadius(w * 0.14f, w * 0.14f)
                )
                drawRoundRect(
                    color = LaInk,
                    topLeft = Offset(cx - torsoW / 2f, groundY - torsoH),
                    size = Size(torsoW, torsoH),
                    cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
                    style = Stroke(outline)
                )
                // Воротник.
                drawOval(
                    color = LaGold.copy(alpha = 0.85f),
                    topLeft = Offset(cx - torsoW * 0.32f, groundY - torsoH - h * 0.02f),
                    size = Size(torsoW * 0.64f, h * 0.10f)
                )
                // Голова.
                val headC = Offset(cx, groundY - torsoH - h * 0.09f)
                drawCircle(LaInk, w * 0.125f, headC)
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(lerp(LaSkin, Color.White, 0.30f), LaSkin, lerp(LaSkin, Color.Black, 0.28f)),
                        center = Offset(headC.x - w * 0.04f, headC.y - h * 0.03f),
                        radius = w * 0.20f
                    ),
                    radius = w * 0.115f,
                    center = headC
                )
                laEye(Offset(headC.x - w * 0.045f, headC.y - h * 0.005f), w * 0.032f, eyePupil, squint)
                laEye(Offset(headC.x + w * 0.045f, headC.y - h * 0.005f), w * 0.032f, eyePupil, squint)
                laMouth(Offset(headC.x, headC.y + h * 0.045f), w * 0.08f, open = if (isUsurer) 0.1f else 0.5f)
                // Шляпа-цилиндр у ростовщика, котелок у сборщика.
                if (isUsurer) {
                    drawRoundRect(
                        color = LaNight,
                        topLeft = Offset(headC.x - w * 0.075f, headC.y - h * 0.20f),
                        size = Size(w * 0.15f, h * 0.13f),
                        cornerRadius = CornerRadius(w * 0.02f, w * 0.02f)
                    )
                    drawRoundRect(
                        color = LaNight,
                        topLeft = Offset(headC.x - w * 0.13f, headC.y - h * 0.085f),
                        size = Size(w * 0.26f, h * 0.028f),
                        cornerRadius = CornerRadius(h * 0.014f, h * 0.014f)
                    )
                    // Монокль.
                    drawCircle(
                        color = LaGold.copy(alpha = 0.75f),
                        radius = w * 0.045f,
                        center = Offset(headC.x + w * 0.045f, headC.y - h * 0.005f),
                        style = Stroke(outline * 0.7f)
                    )
                    drawLine(
                        LaGold.copy(alpha = 0.6f),
                        Offset(headC.x + w * 0.075f, headC.y + h * 0.005f),
                        Offset(headC.x + w * 0.10f, headC.y + h * 0.055f),
                        outline * 0.5f
                    )
                } else {
                    drawRoundRect(
                        color = LaNight,
                        topLeft = Offset(headC.x - w * 0.12f, headC.y - h * 0.105f),
                        size = Size(w * 0.24f, h * 0.055f),
                        cornerRadius = CornerRadius(h * 0.027f, h * 0.027f)
                    )
                }
                // Монеты / мешочек в руке.
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFFFFD98A), LaGold, Color(0xFFB08A2E)),
                        center = Offset(cx + torsoW * 0.42f, groundY - torsoH * 0.42f),
                        radius = w * 0.09f
                    ),
                    radius = w * 0.055f,
                    center = Offset(cx + torsoW * 0.42f, groundY - torsoH * 0.42f)
                )
                drawCircle(
                    LaInk,
                    w * 0.055f,
                    Offset(cx + torsoW * 0.42f, groundY - torsoH * 0.42f),
                    style = Stroke(outline * 0.6f)
                )
            }

            MonsterKind.GOLEM -> {
                val bodyW = w * 0.48f
                val bodyH = h * 0.40f
                // Ноги-блоки.
                for (x in listOf(-0.16f, 0.16f)) {
                    drawRoundRect(
                        brush = bodyBrush,
                        topLeft = Offset(cx + w * x - w * 0.075f, groundY - h * 0.20f),
                        size = Size(w * 0.15f, h * 0.20f),
                        cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
                    )
                    drawRoundRect(
                        color = LaInk,
                        topLeft = Offset(cx + w * x - w * 0.075f, groundY - h * 0.20f),
                        size = Size(w * 0.15f, h * 0.20f),
                        cornerRadius = CornerRadius(w * 0.03f, w * 0.03f),
                        style = Stroke(outline)
                    )
                }
                // Корпус.
                drawRoundRect(
                    brush = bodyBrush,
                    topLeft = Offset(cx - bodyW / 2f, groundY - h * 0.58f),
                    size = Size(bodyW, bodyH),
                    cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
                )
                drawRoundRect(
                    color = LaInk,
                    topLeft = Offset(cx - bodyW / 2f, groundY - h * 0.58f),
                    size = Size(bodyW, bodyH),
                    cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
                    style = Stroke(outline)
                )
                // Трещины и жила света.
                drawLine(
                    color = LaInk.copy(alpha = 0.45f),
                    start = Offset(cx - bodyW * 0.30f, groundY - h * 0.52f),
                    end = Offset(cx - bodyW * 0.10f, groundY - h * 0.34f),
                    strokeWidth = outline * 0.7f
                )
                drawLine(
                    color = LaInk.copy(alpha = 0.45f),
                    start = Offset(cx + bodyW * 0.28f, groundY - h * 0.26f),
                    end = Offset(cx + bodyW * 0.06f, groundY - h * 0.44f),
                    strokeWidth = outline * 0.7f
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFFFFD98A), Color.Transparent),
                        center = Offset(cx, groundY - h * 0.40f),
                        radius = w * 0.10f
                    ),
                    radius = w * 0.10f,
                    center = Offset(cx, groundY - h * 0.40f)
                )
                // Руки-блоки.
                for (sign in listOf(-1f, 1f)) {
                    val shoulder = Offset(cx + sign * bodyW * 0.58f, groundY - h * 0.52f)
                    val hand = Offset(
                        cx + sign * bodyW * 0.80f,
                        groundY - h * 0.28f + appendage * h * 0.012f
                    )
                    drawLine(LaInk, shoulder, hand, w * 0.105f)
                    drawLine(
                        brush = Brush.linearGradient(
                            listOf(shade.lightColor, shade.shadowColor),
                            start = shoulder,
                            end = hand
                        ),
                        start = shoulder, end = hand, strokeWidth = w * 0.080f
                    )
                    drawCircle(LaInk, w * 0.065f, hand)
                    drawCircle(bodyBrush, w * 0.052f, hand)
                }
                // Голова с глазами-щелями.
                val headC = Offset(cx, groundY - h * 0.68f)
                drawRoundRect(
                    brush = bodyBrush,
                    topLeft = Offset(headC.x - w * 0.13f, headC.y - h * 0.09f),
                    size = Size(w * 0.26f, h * 0.18f),
                    cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
                )
                drawRoundRect(
                    color = LaInk,
                    topLeft = Offset(headC.x - w * 0.13f, headC.y - h * 0.09f),
                    size = Size(w * 0.26f, h * 0.18f),
                    cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
                    style = Stroke(outline)
                )
                drawRoundRect(
                    color = eyePupil,
                    topLeft = Offset(headC.x - w * 0.085f, headC.y - h * 0.015f),
                    size = Size(w * 0.055f, h * 0.022f),
                    cornerRadius = CornerRadius(h * 0.011f, h * 0.011f)
                )
                drawRoundRect(
                    color = eyePupil,
                    topLeft = Offset(headC.x + w * 0.030f, headC.y - h * 0.015f),
                    size = Size(w * 0.055f, h * 0.022f),
                    cornerRadius = CornerRadius(h * 0.011f, h * 0.011f)
                )
            }

            MonsterKind.GRIFFIN -> {
                val flap = appendage * h * 0.08f
                fun griffinWing(sign: Float) {
                    paths.wing.reset()
                    paths.wing.moveTo(cx + sign * w * 0.10f, h * 0.46f)
                    paths.wing.quadraticTo(
                        cx + sign * w * 0.40f, h * 0.16f - flap,
                        cx + sign * w * 0.54f, h * 0.44f
                    )
                    paths.wing.quadraticTo(
                        cx + sign * w * 0.36f, h * 0.42f + flap * 0.4f,
                        cx + sign * w * 0.16f, h * 0.58f
                    )
                    paths.wing.close()
                    drawPath(paths.wing, bodyBrush)
                    drawPath(paths.wing, LaInk, style = Stroke(outline * 0.85f))
                    // Маховые перья.
                    for (i in 0 until 3) {
                        val t = (i + 1) / 4f
                        drawLine(
                            color = LaInk.copy(alpha = 0.40f),
                            start = Offset(cx + sign * w * 0.14f, h * 0.54f),
                            end = Offset(
                                cx + sign * w * (0.30f + 0.22f * t),
                                h * (0.30f - 0.10f * t) - flap * t
                            ),
                            strokeWidth = outline * 0.45f
                        )
                    }
                }
                griffinWing(-1f)
                griffinWing(1f)
                // Тело.
                drawOval(
                    brush = bodyBrush,
                    topLeft = Offset(cx - w * 0.20f, groundY - h * 0.52f),
                    size = Size(w * 0.40f, h * 0.40f)
                )
                drawOval(
                    color = LaInk,
                    topLeft = Offset(cx - w * 0.20f, groundY - h * 0.52f),
                    size = Size(w * 0.40f, h * 0.40f),
                    style = Stroke(outline)
                )
                // Лапы.
                for (x in listOf(-0.10f, 0.10f)) {
                    drawLine(
                        LaInk,
                        Offset(cx + w * x, groundY - h * 0.16f),
                        Offset(cx + w * x, groundY),
                        w * 0.060f
                    )
                    drawLine(LaGold, Offset(cx + w * x, groundY - h * 0.16f), Offset(cx + w * x, groundY), w * 0.038f)
                    for (claw in listOf(-0.03f, 0f, 0.03f)) {
                        drawLine(
                            LaInk,
                            Offset(cx + w * x, groundY),
                            Offset(cx + w * (x + claw), groundY + h * 0.02f),
                            outline * 0.8f
                        )
                    }
                }
                // Голова с клювом.
                val headC = Offset(cx, groundY - h * 0.62f)
                drawCircle(LaInk, w * 0.115f, headC)
                drawCircle(bodyBrush, w * 0.104f, headC)
                val beak = Path()
                beak.moveTo(headC.x + w * 0.06f, headC.y - h * 0.02f)
                beak.lineTo(headC.x + w * 0.20f, headC.y + h * 0.02f)
                beak.lineTo(headC.x + w * 0.06f, headC.y + h * 0.055f)
                beak.close()
                drawPath(beak, LaGold)
                drawPath(beak, LaInk, style = Stroke(outline * 0.7f))
                laEye(Offset(headC.x - w * 0.01f, headC.y - h * 0.015f), w * 0.030f, eyePupil, squint)
                // Хохолок.
                for (i in 0 until 3) {
                    drawLine(
                        LaInk,
                        Offset(headC.x - w * 0.02f + i * w * 0.02f, headC.y - h * 0.085f),
                        Offset(headC.x - w * 0.05f + i * w * 0.03f, headC.y - h * 0.15f),
                        outline
                    )
                }
            }

            MonsterKind.ROOT -> {
                // Корни-щупальца снизу.
                for (i in 0 until 5) {
                    val t = (i - 2) / 2f
                    val sway = sin((appendagePhase + i).toDouble()).toFloat() * h * 0.02f
                    val root = Path()
                    root.moveTo(cx + w * t * 0.10f, groundY - h * 0.28f)
                    root.quadraticTo(
                        cx + w * (t * 0.30f) + sway, groundY - h * 0.10f,
                        cx + w * (t * 0.44f) + sway * 1.6f, groundY + h * 0.02f
                    )
                    drawPath(root, LaInk, style = Stroke(w * 0.065f))
                    drawPath(
                        root,
                        Brush.linearGradient(
                            listOf(shade.lightColor, shade.shadowColor),
                            start = Offset(cx, groundY - h * 0.28f),
                            end = Offset(cx + w * t * 0.44f, groundY)
                        ),
                        style = Stroke(w * 0.042f)
                    )
                }
                // Ствол-тело.
                val trunk = Path()
                trunk.moveTo(cx - w * 0.20f, groundY - h * 0.28f)
                trunk.quadraticTo(cx - w * 0.16f, groundY - h * 0.66f, cx, groundY - h * 0.70f)
                trunk.quadraticTo(cx + w * 0.16f, groundY - h * 0.66f, cx + w * 0.20f, groundY - h * 0.28f)
                trunk.close()
                drawPath(trunk, bodyBrush)
                drawPath(trunk, LaInk, style = Stroke(outline))
                // Кора.
                for (i in 0 until 3) {
                    drawLine(
                        color = LaInk.copy(alpha = 0.35f),
                        start = Offset(cx - w * 0.09f + i * w * 0.06f, groundY - h * 0.62f),
                        end = Offset(cx - w * 0.05f + i * w * 0.06f, groundY - h * 0.32f),
                        strokeWidth = outline * 0.5f
                    )
                }
                // Листва-шапка.
                drawCircle(
                    brush = bodyBrush,
                    radius = w * 0.20f,
                    center = Offset(cx, groundY - h * 0.76f)
                )
                drawCircle(LaInk, w * 0.20f, Offset(cx, groundY - h * 0.76f), style = Stroke(outline))
                laEye(Offset(cx - w * 0.055f, groundY - h * 0.60f), w * 0.035f, eyePupil, squint)
                laEye(Offset(cx + w * 0.055f, groundY - h * 0.60f), w * 0.035f, eyePupil, squint)
                laMouth(Offset(cx, groundY - h * 0.50f), w * 0.10f, open = 0.25f, color = LaNight)
            }

            MonsterKind.SCRIBE, MonsterKind.CHANCELLOR -> {
                val isChancellor = look.kind == MonsterKind.CHANCELLOR
                val robeW = w * 0.50f
                // Мантия.
                paths.robe.reset()
                paths.robe.moveTo(cx, groundY - h * 0.66f)
                paths.robe.quadraticTo(
                    cx - robeW * 0.55f, groundY - h * 0.34f,
                    cx - robeW * 0.62f, groundY
                )
                paths.robe.lineTo(cx + robeW * 0.62f, groundY)
                paths.robe.quadraticTo(
                    cx + robeW * 0.55f, groundY - h * 0.34f,
                    cx, groundY - h * 0.66f
                )
                paths.robe.close()
                drawPath(
                    paths.robe,
                    Brush.linearGradient(
                        listOf(shade.lightColor, look.tint, shade.shadowColor),
                        start = Offset(cx - robeW * 0.5f, groundY - h * 0.66f),
                        end = Offset(cx + robeW * 0.5f, groundY)
                    )
                )
                drawPath(paths.robe, LaInk, style = Stroke(outline))
                // Подол.
                drawLine(
                    color = LaGold.copy(alpha = 0.75f),
                    start = Offset(cx - robeW * 0.58f, groundY - h * 0.03f),
                    end = Offset(cx + robeW * 0.58f, groundY - h * 0.03f),
                    strokeWidth = outline * 1.2f
                )
                // Рукав со свитком.
                val handC = Offset(cx - robeW * 0.46f, groundY - h * 0.34f)
                laContact(handC, w * 0.055f)
                drawRoundRect(
                    color = Color(0xFFF0E4C8),
                    topLeft = Offset(handC.x - w * 0.075f, handC.y - h * 0.055f),
                    size = Size(w * 0.15f, h * 0.11f),
                    cornerRadius = CornerRadius(w * 0.02f, w * 0.02f)
                )
                drawRoundRect(
                    color = LaInk,
                    topLeft = Offset(handC.x - w * 0.075f, handC.y - h * 0.055f),
                    size = Size(w * 0.15f, h * 0.11f),
                    cornerRadius = CornerRadius(w * 0.02f, w * 0.02f),
                    style = Stroke(outline * 0.7f)
                )
                for (i in 0 until 3) {
                    drawLine(
                        color = LaInk.copy(alpha = 0.45f),
                        start = Offset(handC.x - w * 0.050f, handC.y - h * 0.030f + h * 0.028f * i),
                        end = Offset(handC.x + w * 0.045f, handC.y - h * 0.030f + h * 0.028f * i),
                        strokeWidth = outline * 0.35f
                    )
                }
                // Голова в капюшоне.
                val headC = Offset(cx, groundY - h * 0.74f)
                drawCircle(LaInk, w * 0.115f, headC)
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(lerp(LaSkin, Color.White, 0.28f), LaSkin, lerp(LaSkin, Color.Black, 0.30f)),
                        center = Offset(headC.x - w * 0.03f, headC.y - h * 0.03f),
                        radius = w * 0.18f
                    ),
                    radius = w * 0.100f,
                    center = headC
                )
                laEye(Offset(headC.x - w * 0.038f, headC.y), w * 0.026f, eyePupil, squint)
                laEye(Offset(headC.x + w * 0.038f, headC.y), w * 0.026f, eyePupil, squint)
                laMouth(Offset(headC.x, headC.y + h * 0.045f), w * 0.06f, open = 0f)
                // Капюшон.
                val hood = Path()
                hood.moveTo(headC.x - w * 0.135f, headC.y + h * 0.045f)
                hood.quadraticTo(headC.x - w * 0.130f, headC.y - h * 0.145f, headC.x, headC.y - h * 0.150f)
                hood.quadraticTo(headC.x + w * 0.130f, headC.y - h * 0.145f, headC.x + w * 0.135f, headC.y + h * 0.045f)
                hood.quadraticTo(headC.x, headC.y - h * 0.020f, headC.x - w * 0.135f, headC.y + h * 0.045f)
                hood.close()
                drawPath(hood, look.tint)
                drawPath(hood, LaInk, style = Stroke(outline))
                if (isChancellor) {
                    // Корона.
                    val crown = Path()
                    val baseY = headC.y - h * 0.145f
                    crown.moveTo(headC.x - w * 0.090f, baseY)
                    crown.lineTo(headC.x - w * 0.090f, baseY - h * 0.050f)
                    crown.lineTo(headC.x - w * 0.040f, baseY - h * 0.020f)
                    crown.lineTo(headC.x, baseY - h * 0.065f)
                    crown.lineTo(headC.x + w * 0.040f, baseY - h * 0.020f)
                    crown.lineTo(headC.x + w * 0.090f, baseY - h * 0.050f)
                    crown.lineTo(headC.x + w * 0.090f, baseY)
                    crown.close()
                    drawPath(crown, LaGold)
                    drawPath(crown, LaInk, style = Stroke(outline * 0.8f))
                    drawCircle(LaBlood(), w * 0.016f, Offset(headC.x, baseY - h * 0.030f))
                }
            }
        }

        if (flashValue > 0f) {
            drawCircle(
                Color.White.copy(alpha = 0.50f * flashValue),
                w * 0.30f,
                Offset(cx, h * 0.52f)
            )
        }
    }
}

private fun LaBlood(): Color = Color(0xFFD9443C)
