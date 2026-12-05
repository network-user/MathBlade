package com.mathblade.app

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.mathblade.core.ArenaCardKind
import com.mathblade.core.ArenaCatalog
import com.mathblade.core.ArenaLane
import com.mathblade.core.ArenaSide
import com.mathblade.core.ArenaSnapshot
import kotlin.math.cos
import kotlin.math.sin

// Self-contained palette: keeps this renderer independent of ArenaScreen's private colors.
private val VisInk = Color(0xFF12100C)
private val VisStone = Color(0xFF1C1A15)
private val VisParchment = Color(0xFFE9DCC0)
private val VisGold = Color(0xFFD9A441)
private val VisPlayer = Color(0xFFD9A441) // gold / blue player side
private val VisPlayerBlue = Color(0xFF5C8FD6)
private val VisBot = Color(0xFFB03030) // crimson bot side
private val VisRune = Color(0xFF7FC7D8)
private val VisHpBack = Color(0xFF3A3226)
private val VisDestroyed = Color(0xFF333028)

private const val MAX_UNITS_PER_LANE = 24
private const val MAX_TOWERS = 12

private enum class UnitShape { KNIGHT, ARCHER, MAGE, BEAST }

private fun shapeFor(cardId: String): UnitShape = when (cardId) {
    "sprinter", "recruit", "squire" -> UnitShape.KNIGHT
    "marksman", "bomber" -> UnitShape.ARCHER
    "priest", "archmage" -> UnitShape.MAGE
    "barricade" -> UnitShape.BEAST
    else -> when (ArenaCatalog.cardById(cardId)?.kind) {
        ArenaCardKind.BUILDING -> UnitShape.BEAST
        ArenaCardKind.UNIT -> UnitShape.KNIGHT
        else -> UnitShape.MAGE
    }
}

/**
 * Drop-in vector renderer for the arena "field": two horizontal lanes on a
 * dark parchment/stone battlefield. Towers are vector castles and units are
 * distinct silhouettes derived from the deployed card id.
 *
 * Reads only fields that exist in [ArenaSnapshot] and its nested views.
 */
@Composable
fun VectorArenaField(snapshot: ArenaSnapshot, modifier: Modifier = Modifier) {
    val bob by rememberInfiniteTransition(label = "arena-bob").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Reverse),
        label = "bob"
    )
    val pulse by rememberInfiniteTransition(label = "arena-pulse").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Reverse),
        label = "pulse"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val laneH = h / 2f
        val bobOffset = (bob - 0.5f) * 3.dp.toPx()

        drawBackground(w, h, laneH)
        snapshot.selectedLane?.let { drawLaneHighlight(it, w, laneH) }
        if (snapshot.result != null) drawResultPulse(w, h, pulse)

        for (tower in snapshot.towers.take(MAX_TOWERS)) {
            val cy = when (tower.lane) {
                ArenaLane.TOP -> laneH / 2f
                ArenaLane.BOTTOM -> laneH + laneH / 2f
                null -> h / 2f
            }
            val x = when {
                tower.side == ArenaSide.PLAYER && !tower.isKing -> w * 0.22f
                tower.side == ArenaSide.PLAYER && tower.isKing -> w * 0.06f
                tower.side == ArenaSide.BOT && !tower.isKing -> w * 0.78f
                else -> w * 0.94f
            }
            drawCastle(x, cy, tower.side, tower.hp, tower.maxHp, tower.shieldHp, tower.destroyed)
        }

        val byLane = snapshot.units.groupBy { it.lane }
        for (lane in listOf(ArenaLane.TOP, ArenaLane.BOTTOM)) {
            val laneUnits = byLane[lane].orEmpty().take(MAX_UNITS_PER_LANE)
            for (unit in laneUnits) {
                val cy = (if (lane == ArenaLane.TOP) laneH / 2f else laneH + laneH / 2f) + bobOffset
                val cx = w * (0.04f + 0.92f * unit.p.toFloat().coerceIn(0f, 1f))
                drawUnit(cx, cy, unit.cardId, unit.side, unit.hp, unit.maxHp, unit.slow, unit.charged)
            }
        }
    }
}

private fun DrawScope.drawBackground(w: Float, h: Float, laneH: Float) {
    drawRect(color = VisInk, size = Size(w, h))

    // Two lanes of dark stone/parchment with a central divider.
    drawRoundRect(
        color = VisStone,
        topLeft = Offset(0f, 0f),
        size = Size(w, laneH - 3.dp.toPx()),
        cornerRadius = CornerRadius(10.dp.toPx())
    )
    drawRoundRect(
        color = VisStone,
        topLeft = Offset(0f, laneH + 3.dp.toPx()),
        size = Size(w, laneH - 3.dp.toPx()),
        cornerRadius = CornerRadius(10.dp.toPx())
    )
    drawLine(
        color = VisGold.copy(alpha = 0.35f),
        start = Offset(0f, laneH),
        end = Offset(w, laneH),
        strokeWidth = 2.dp.toPx()
    )

    // Subtle grid.
    val gridStep = 32.dp.toPx()
    var gx = gridStep
    while (gx < w) {
        drawLine(
            color = VisParchment.copy(alpha = 0.05f),
            start = Offset(gx, 0f),
            end = Offset(gx, h),
            strokeWidth = 1f
        )
        gx += gridStep
    }
    var gy = gridStep
    while (gy < h) {
        drawLine(
            color = VisParchment.copy(alpha = 0.05f),
            start = Offset(0f, gy),
            end = Offset(w, gy),
            strokeWidth = 1f
        )
        gy += gridStep
    }

    // Glowing rune circles at the lane centres.
    drawRuneCircle(w * 0.5f, laneH / 2f, minOf(laneH, w) * 0.22f)
    drawRuneCircle(w * 0.5f, laneH + laneH / 2f, minOf(laneH, w) * 0.22f)
}

private fun DrawScope.drawRuneCircle(cx: Float, cy: Float, radius: Float) {
    drawCircle(
        color = VisRune.copy(alpha = 0.20f),
        radius = radius,
        center = Offset(cx, cy),
        style = Stroke(width = 1.5.dp.toPx())
    )
    drawCircle(
        color = VisRune.copy(alpha = 0.12f),
        radius = radius * 0.65f,
        center = Offset(cx, cy),
        style = Stroke(width = 1.dp.toPx())
    )
    for (i in 0 until 8) {
        val a = (i / 8f) * 6.283185f
        val inner = radius * 0.72f
        val outer = radius * 0.94f
        drawLine(
            color = VisRune.copy(alpha = 0.28f),
            start = Offset(cx + cos(a) * inner, cy + sin(a) * inner),
            end = Offset(cx + cos(a) * outer, cy + sin(a) * outer),
            strokeWidth = 1.5.dp.toPx()
        )
    }
}

private fun DrawScope.drawLaneHighlight(lane: ArenaLane, w: Float, laneH: Float) {
    val top = if (lane == ArenaLane.TOP) 0f else laneH
    drawRoundRect(
        color = VisGold.copy(alpha = 0.10f),
        topLeft = Offset(0f, top + 3.dp.toPx()),
        size = Size(w, laneH - 6.dp.toPx()),
        cornerRadius = CornerRadius(10.dp.toPx())
    )
    drawLine(
        color = VisGold.copy(alpha = 0.55f),
        start = Offset(0f, top + 3.dp.toPx()),
        end = Offset(w, top + 3.dp.toPx()),
        strokeWidth = 2.dp.toPx()
    )
    drawLine(
        color = VisGold.copy(alpha = 0.55f),
        start = Offset(0f, top + laneH - 3.dp.toPx()),
        end = Offset(w, top + laneH - 3.dp.toPx()),
        strokeWidth = 2.dp.toPx()
    )
}

private fun DrawScope.drawResultPulse(w: Float, h: Float, pulse: Float) {
    drawRect(
        color = VisGold.copy(alpha = 0.04f + pulse * 0.10f),
        size = Size(w, h)
    )
    drawLine(
        color = VisGold.copy(alpha = 0.30f + pulse * 0.45f),
        start = Offset(0f, h / 2f),
        end = Offset(w, h / 2f),
        strokeWidth = (2f + pulse * 3f).dp.toPx()
    )
}

private fun DrawScope.drawCastle(
    cx: Float,
    cy: Float,
    side: ArenaSide,
    hp: Int,
    maxHp: Int,
    shieldHp: Int,
    destroyed: Boolean
) {
    val tw = 34.dp.toPx()
    val th = 56.dp.toPx()
    val left = cx - tw / 2f
    val top = cy - th / 2f
    val main = if (destroyed || hp <= 0) {
        VisDestroyed
    } else if (side == ArenaSide.PLAYER) {
        VisPlayer
    } else {
        VisBot
    }
    val banner = if (side == ArenaSide.PLAYER) VisPlayerBlue else VisGold

    // Body + outline.
    drawRoundRect(
        color = main,
        topLeft = Offset(left, top + 6.dp.toPx()),
        size = Size(tw, th - 6.dp.toPx()),
        cornerRadius = CornerRadius(4.dp.toPx())
    )
    drawRoundRect(
        color = VisInk,
        topLeft = Offset(left, top + 6.dp.toPx()),
        size = Size(tw, th - 6.dp.toPx()),
        cornerRadius = CornerRadius(4.dp.toPx()),
        style = Stroke(width = 1.5.dp.toPx())
    )

    // Crenellations.
    val merlonW = tw / 5f
    val merlonH = 7.dp.toPx()
    for (i in 0 until 5 step 2) {
        drawRect(
            color = main,
            topLeft = Offset(left + i * merlonW, top),
            size = Size(merlonW, merlonH + 6.dp.toPx())
        )
    }

    // Gate.
    drawRoundRect(
        color = VisInk.copy(alpha = 0.75f),
        topLeft = Offset(cx - tw * 0.16f, cy + th * 0.12f),
        size = Size(tw * 0.32f, th * 0.28f),
        cornerRadius = CornerRadius(4.dp.toPx())
    )

    // Banner on a pole.
    val poleX = left + tw * 0.82f
    drawLine(
        color = VisParchment.copy(alpha = 0.8f),
        start = Offset(poleX, top - 6.dp.toPx()),
        end = Offset(poleX, top + 18.dp.toPx()),
        strokeWidth = 1.5.dp.toPx()
    )
    val flag = Path().apply {
        moveTo(poleX, top - 6.dp.toPx())
        lineTo(poleX + 12.dp.toPx(), top - 2.dp.toPx())
        lineTo(poleX, top + 4.dp.toPx())
        close()
    }
    drawPath(path = flag, color = banner)

    // HP bar.
    val barTop = cy + th / 2f + 4.dp.toPx()
    drawRoundRect(
        color = VisHpBack,
        topLeft = Offset(left, barTop),
        size = Size(tw, 6.dp.toPx()),
        cornerRadius = CornerRadius(3.dp.toPx())
    )
    val frac = (hp.toFloat() / maxHp.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    if (frac > 0f) {
        drawRoundRect(
            color = if (side == ArenaSide.PLAYER) VisGold else VisBot,
            topLeft = Offset(left, barTop),
            size = Size(tw * frac, 6.dp.toPx()),
            cornerRadius = CornerRadius(3.dp.toPx())
        )
    }
    if (shieldHp > 0) {
        drawRoundRect(
            color = VisPlayerBlue,
            topLeft = Offset(left, top - 2.dp.toPx()),
            size = Size(tw, 4.dp.toPx()),
            cornerRadius = CornerRadius(2.dp.toPx())
        )
    }
}

private fun DrawScope.drawUnit(
    cx: Float,
    cy: Float,
    cardId: String,
    side: ArenaSide,
    hp: Int,
    maxHp: Int,
    slowed: Boolean,
    charged: Boolean
) {
    val r = 11.dp.toPx()
    val body = if (side == ArenaSide.PLAYER) VisPlayer else VisBot
    val trim = if (side == ArenaSide.PLAYER) VisPlayerBlue else VisGold

    // Ground shadow.
    drawOval(
        color = Color.Black.copy(alpha = 0.35f),
        topLeft = Offset(cx - r, cy + r * 0.7f),
        size = Size(r * 2f, r * 0.5f)
    )

    if (slowed) {
        drawCircle(
            color = VisPlayerBlue.copy(alpha = 0.45f),
            radius = r + 4.dp.toPx(),
            center = Offset(cx, cy),
            style = Stroke(width = 2.dp.toPx())
        )
    }
    if (charged) {
        drawCircle(
            color = VisGold.copy(alpha = 0.55f),
            radius = r + 6.dp.toPx(),
            center = Offset(cx, cy),
            style = Stroke(width = 1.dp.toPx())
        )
    }

    when (shapeFor(cardId)) {
        UnitShape.KNIGHT -> drawKnight(cx, cy, r, body, trim)
        UnitShape.ARCHER -> drawArcher(cx, cy, r, body, trim)
        UnitShape.MAGE -> drawMage(cx, cy, r, body, trim)
        UnitShape.BEAST -> drawBeast(cx, cy, r, body, trim)
    }

    // HP pips: five segments reflecting remaining fraction.
    val frac = (hp.toFloat() / maxHp.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val pipCount = 5
    val pipW = (r * 2f) / pipCount
    val pipY = cy - r - 6.dp.toPx()
    for (i in 0 until pipCount) {
        val filled = frac > (i.toFloat() / pipCount)
        drawRect(
            color = if (filled) VisGold else VisHpBack,
            topLeft = Offset(cx - r + i * pipW + 0.5f, pipY),
            size = Size(pipW - 1f, 3.dp.toPx())
        )
    }
}

private fun DrawScope.drawKnight(cx: Float, cy: Float, r: Float, body: Color, trim: Color) {
    val shield = Path().apply {
        moveTo(cx - r * 0.7f, cy - r * 0.55f)
        lineTo(cx + r * 0.1f, cy - r * 0.55f)
        lineTo(cx + r * 0.1f, cy + r * 0.45f)
        quadraticTo(cx - r * 0.3f, cy + r * 0.9f, cx - r * 0.7f, cy + r * 0.45f)
        close()
    }
    drawPath(shield, body)
    drawCircle(
        color = trim,
        radius = r * 0.42f,
        center = Offset(cx + r * 0.35f, cy - r * 0.45f)
    )
    drawLine(
        color = VisParchment.copy(alpha = 0.85f),
        start = Offset(cx + r * 0.35f, cy - r * 0.1f),
        end = Offset(cx + r * 0.35f, cy + r * 0.8f),
        strokeWidth = 2.dp.toPx()
    )
}

private fun DrawScope.drawArcher(cx: Float, cy: Float, r: Float, body: Color, trim: Color) {
    drawCircle(color = body, radius = r * 0.38f, center = Offset(cx + r * 0.25f, cy - r * 0.35f))
    val cloak = Path().apply {
        moveTo(cx + r * 0.25f, cy - r * 0.1f)
        lineTo(cx - r * 0.55f, cy - r * 0.4f)
        lineTo(cx - r * 0.35f, cy + r * 0.8f)
        lineTo(cx + r * 0.35f, cy + r * 0.8f)
        close()
    }
    drawPath(cloak, trim)
    val bow = Path().apply {
        moveTo(cx - r * 0.6f, cy - r * 0.7f)
        quadraticTo(cx - r * 1.1f, cy, cx - r * 0.6f, cy + r * 0.7f)
    }
    drawPath(bow, color = body, style = Stroke(width = 2.dp.toPx()))
    drawLine(
        color = VisParchment.copy(alpha = 0.7f),
        start = Offset(cx - r * 0.6f, cy - r * 0.7f),
        end = Offset(cx - r * 0.6f, cy + r * 0.7f),
        strokeWidth = 1.dp.toPx()
    )
}

private fun DrawScope.drawMage(cx: Float, cy: Float, r: Float, body: Color, trim: Color) {
    val robe = Path().apply {
        moveTo(cx, cy - r * 0.5f)
        lineTo(cx + r * 0.55f, cy + r * 0.85f)
        lineTo(cx - r * 0.55f, cy + r * 0.85f)
        close()
    }
    drawPath(robe, body)
    drawCircle(color = trim, radius = r * 0.32f, center = Offset(cx, cy - r * 0.6f))
    drawLine(
        color = VisParchment.copy(alpha = 0.85f),
        start = Offset(cx + r * 0.65f, cy - r * 0.8f),
        end = Offset(cx + r * 0.65f, cy + r * 0.8f),
        strokeWidth = 2.dp.toPx()
    )
    drawCircle(
        color = VisRune.copy(alpha = 0.9f),
        radius = r * 0.2f,
        center = Offset(cx + r * 0.65f, cy - r * 0.9f)
    )
}

private fun DrawScope.drawBeast(cx: Float, cy: Float, r: Float, body: Color, trim: Color) {
    val torso = Path().apply {
        moveTo(cx - r * 0.8f, cy - r * 0.1f)
        quadraticTo(cx, cy - r * 0.9f, cx + r * 0.8f, cy - r * 0.1f)
        lineTo(cx + r * 0.6f, cy + r * 0.5f)
        lineTo(cx - r * 0.6f, cy + r * 0.5f)
        close()
    }
    drawPath(torso, body)
    // Legs.
    for (dx in listOf(-0.6f, -0.2f, 0.2f, 0.6f)) {
        drawLine(
            color = trim,
            start = Offset(cx + r * dx, cy + r * 0.4f),
            end = Offset(cx + r * dx, cy + r * 0.95f),
            strokeWidth = 2.dp.toPx()
        )
    }
    // Horns.
    drawLine(
        color = VisParchment.copy(alpha = 0.8f),
        start = Offset(cx - r * 0.6f, cy - r * 0.25f),
        end = Offset(cx - r * 0.9f, cy - r * 0.7f),
        strokeWidth = 1.5.dp.toPx()
    )
    drawLine(
        color = VisParchment.copy(alpha = 0.8f),
        start = Offset(cx + r * 0.6f, cy - r * 0.25f),
        end = Offset(cx + r * 0.9f, cy - r * 0.7f),
        strokeWidth = 1.5.dp.toPx()
    )
}
