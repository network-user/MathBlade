package com.mathblade.app

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.mathblade.core.ArenaCardKind
import com.mathblade.core.ArenaCatalog
import com.mathblade.core.ArenaEventKind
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
private const val MAX_VISUAL_EVENTS = 12
private const val EVENT_VISUAL_MS = 600L

/** Marker drawn above each card so all twelve ids read at a glance. */
private enum class UnitMark { SPEAR, BOW, STAFF, SHIELD, CROSS }

private fun markFor(cardId: String): UnitMark = when (cardId) {
    "sprinter", "recruit", "squire" -> UnitMark.SPEAR
    "marksman", "bomber" -> UnitMark.BOW
    "priest", "archmage" -> UnitMark.STAFF
    "barricade", "shield" -> UnitMark.SHIELD
    "fireball", "frost", "repair" -> UnitMark.CROSS
    else -> when (ArenaCatalog.cardById(cardId)?.kind) {
        ArenaCardKind.BUILDING -> UnitMark.SHIELD
        ArenaCardKind.SPELL -> UnitMark.CROSS
        else -> UnitMark.SPEAR
    }
}

/** Readable glyph color per card id; independent of the side color. */
private fun cardGlyphColor(cardId: String): Color = when (cardId) {
    "sprinter" -> Color(0xFF9BE36C)
    "recruit" -> Color(0xFFE7D06A)
    "marksman" -> Color(0xFF67C9D8)
    "squire" -> Color(0xFFE39B4F)
    "priest" -> Color(0xFFF2E7C4)
    "bomber" -> Color(0xFFE46B4B)
    "archmage" -> Color(0xFFB78BE8)
    "barricade" -> Color(0xFFA8A08B)
    "fireball" -> Color(0xFFFF8A4C)
    "frost" -> Color(0xFF8FD9F2)
    "shield" -> Color(0xFF9FC8F2)
    "repair" -> Color(0xFF8FD9A0)
    else -> VisRune
}

private data class EventVisual(
    val key: String,
    val kind: ArenaEventKind,
    val side: ArenaSide?,
    val lane: ArenaLane?,
    val cardId: String?,
    val bornMs: Long
)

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

    // Remembered effect list keyed by identity (kind + index + elapsedMs),
    // bounded to the most recent twelve events. State is held in a
    // SnapshotStateList so mutations in LaunchedEffect trigger recomposition.
    val eventVisuals = remember { mutableStateListOf<EventVisual>() }
    val seenKeys = remember { mutableSetOf<String>() }
    LaunchedEffect(snapshot.elapsedMs) {
        snapshot.events.forEachIndexed { index, event ->
            val key = "${event.kind.name}#$index@${snapshot.elapsedMs}"
            if (event.kind != ArenaEventKind.MATCH_END && key !in seenKeys) {
                seenKeys.add(key)
                eventVisuals += EventVisual(
                    key = key,
                    kind = event.kind,
                    side = event.side,
                    lane = event.lane,
                    cardId = event.cardId,
                    bornMs = snapshot.elapsedMs
                )
                while (eventVisuals.size > MAX_VISUAL_EVENTS) {
                    val dropped = eventVisuals.removeAt(0)
                    seenKeys.remove(dropped.key)
                }
            }
        }
        eventVisuals.removeAll {
            val expired = snapshot.elapsedMs - it.bornMs > EVENT_VISUAL_MS
            if (expired) seenKeys.remove(it.key)
            expired
        }
    }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val laneH = h / 2f
        val bobOffset = (bob - 0.5f) * 3.dp.toPx()

        drawBackground(w, h, laneH)
        snapshot.selectedLane?.let { drawLaneHighlight(it, w, laneH) }
        if (snapshot.result != null) drawResultPulse(w, h, pulse)
        drawDistanceFog(w, h, laneH)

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
            drawCastle(
                x, cy, tower.side, tower.hp, tower.maxHp, tower.shieldHp,
                tower.destroyed, isKing = tower.isKing
            )
        }

        val byLane = snapshot.units.groupBy { it.lane }
        for (lane in listOf(ArenaLane.TOP, ArenaLane.BOTTOM)) {
            val laneUnits = byLane[lane].orEmpty().take(MAX_UNITS_PER_LANE)
            for ((index, unit) in laneUnits.withIndex()) {
                // Staggered bob: neighbours never sway in lockstep.
                val stagger = (bob - 0.5f) * 3.dp.toPx() * ((index % 4) - 1.5f) / 1.5f
                val cy = (if (lane == ArenaLane.TOP) laneH / 2f else laneH + laneH / 2f) + bobOffset + stagger
                val cx = w * (0.04f + 0.92f * unit.p.toFloat().coerceIn(0f, 1f))
                drawUnit(cx, cy, unit.cardId, unit.side, unit.hp, unit.maxHp, unit.slow, unit.charged)
            }
        }

        for (visual in eventVisuals) {
            drawEventVisual(visual, snapshot.elapsedMs, w, h, laneH)
        }
    }
}

private fun DrawScope.drawBackground(w: Float, h: Float, laneH: Float) {
    drawRect(color = VisInk, size = Size(w, h))

    // Two lanes of dark stone/parchment with a central divider. Player side
    // is warmer (gold/blue), bot side crimson, so the conflict reads at once.
    drawRoundRect(
        color = Color(0xFF232318),
        topLeft = Offset(0f, 0f),
        size = Size(w, laneH - 3.dp.toPx()),
        cornerRadius = CornerRadius(10.dp.toPx())
    )
    drawRoundRect(
        color = Color(0xFF2A1818),
        topLeft = Offset(0f, laneH + 3.dp.toPx()),
        size = Size(w, laneH - 3.dp.toPx()),
        cornerRadius = CornerRadius(10.dp.toPx())
    )
    drawRect(
        color = VisPlayerBlue.copy(alpha = 0.05f),
        topLeft = Offset(0f, 0f),
        size = Size(w * 0.5f, laneH - 3.dp.toPx())
    )
    drawRect(
        color = VisBot.copy(alpha = 0.06f),
        topLeft = Offset(w * 0.5f, laneH + 3.dp.toPx()),
        size = Size(w * 0.5f, laneH - 3.dp.toPx())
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

/** Soft gradient along the top edge: distant haze without hiding the field. */
private fun DrawScope.drawDistanceFog(w: Float, h: Float, laneH: Float) {
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                VisRune.copy(alpha = 0.16f),
                VisRune.copy(alpha = 0.04f),
                Color.Transparent
            ),
            startY = 0f,
            endY = laneH * 0.7f
        ),
        size = Size(w, laneH * 0.7f)
    )
}

/** Short-lived marker for one arena event; fades out over [EVENT_VISUAL_MS]. */
private fun DrawScope.drawEventVisual(
    visual: EventVisual,
    elapsedMs: Long,
    w: Float,
    h: Float,
    laneH: Float
) {
    val age = (elapsedMs - visual.bornMs).coerceAtLeast(0L)
    val life = (1f - age.toFloat() / EVENT_VISUAL_MS).coerceIn(0f, 1f)
    if (life <= 0f) return
    val cy = when (visual.lane) {
        ArenaLane.TOP -> laneH / 2f
        ArenaLane.BOTTOM -> laneH + laneH / 2f
        null -> h / 2f
    }
    val cx = when (visual.kind) {
        ArenaEventKind.TOWER_DESTROYED -> {
            if (visual.side == ArenaSide.PLAYER) w * 0.2f else w * 0.8f
        }
        else -> w * 0.5f
    }
    val tint = when (visual.kind) {
        ArenaEventKind.UNIT_SPAWNED -> VisPlayerBlue
        ArenaEventKind.UNIT_DIED -> VisBot
        ArenaEventKind.TOWER_DESTROYED -> Color(0xFFFF7A4C)
        ArenaEventKind.SPELL_CAST -> cardGlyphColor(visual.cardId.orEmpty())
        ArenaEventKind.MATCH_END -> VisGold
    }
    val radius = (12f + (1f - life) * 34f).dp.toPx()
    drawCircle(
        color = tint.copy(alpha = 0.55f * life),
        radius = radius,
        center = Offset(cx, cy),
        style = Stroke(width = 2.dp.toPx())
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(tint.copy(alpha = 0.30f * life), Color.Transparent),
            center = Offset(cx, cy),
            radius = radius
        ),
        radius = radius,
        center = Offset(cx, cy)
    )
    if (visual.kind == ArenaEventKind.TOWER_DESTROYED) {
        drawLine(
            color = tint.copy(alpha = life),
            start = Offset(cx - radius, cy - radius),
            end = Offset(cx + radius, cy + radius),
            strokeWidth = 3.dp.toPx()
        )
        drawLine(
            color = tint.copy(alpha = life),
            start = Offset(cx + radius, cy - radius),
            end = Offset(cx - radius, cy + radius),
            strokeWidth = 3.dp.toPx()
        )
    }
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
    destroyed: Boolean,
    isKing: Boolean = false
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
    // Banners follow the side: gold/blue for player, crimson for bot.
    val banner = if (side == ArenaSide.PLAYER) VisPlayerBlue else VisBot

    // Ground shadow anchors the tower to the lane.
    drawOval(
        color = Color.Black.copy(alpha = 0.45f),
        topLeft = Offset(left - 4.dp.toPx(), cy + th / 2f - 2.dp.toPx()),
        size = Size(tw + 8.dp.toPx(), 10.dp.toPx())
    )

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

    // Visible crown marks the King tower on both sides.
    if (isKing) {
        val crownBase = top - 10.dp.toPx()
        val crownW = 20.dp.toPx()
        val crown = Path().apply {
            moveTo(cx - crownW / 2f, crownBase)
            lineTo(cx - crownW / 2f, crownBase - 7.dp.toPx())
            lineTo(cx - crownW / 4f, crownBase - 3.dp.toPx())
            lineTo(cx, crownBase - 10.dp.toPx())
            lineTo(cx + crownW / 4f, crownBase - 3.dp.toPx())
            lineTo(cx + crownW / 2f, crownBase - 7.dp.toPx())
            lineTo(cx + crownW / 2f, crownBase)
            close()
        }
        drawPath(crown, color = if (side == ArenaSide.PLAYER) VisGold else Color(0xFFFFC866))
        drawCircle(
            color = if (side == ArenaSide.PLAYER) VisPlayerBlue else VisBot,
            radius = 2.dp.toPx(),
            center = Offset(cx, crownBase - 4.dp.toPx())
        )
    }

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
    val trim = if (side == ArenaSide.PLAYER) VisPlayerBlue else Color(0xFFD96060)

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

    // Card-id glyph above the unit: shape + color unique to all twelve cards.
    drawCardMark(cx, cy - r - 12.dp.toPx(), cardId)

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

private fun DrawScope.drawCardMark(cx: Float, cy: Float, cardId: String) {
    val tint = cardGlyphColor(cardId)
    val s = 4.dp.toPx()
    when (markFor(cardId)) {
        UnitMark.SPEAR -> {
            drawLine(
                color = tint,
                start = Offset(cx, cy + s),
                end = Offset(cx, cy - s),
                strokeWidth = 2.dp.toPx()
            )
            drawCircle(tint, radius = 1.8.dp.toPx(), center = Offset(cx, cy - s))
        }
        UnitMark.BOW -> {
            val bow = Path().apply {
                moveTo(cx - s, cy - s)
                quadraticTo(cx - s * 1.8f, cy, cx - s, cy + s)
            }
            drawPath(bow, tint, style = Stroke(width = 1.5.dp.toPx()))
            drawLine(
                tint,
                start = Offset(cx - s, cy - s),
                end = Offset(cx - s, cy + s),
                strokeWidth = 1.dp.toPx()
            )
        }
        UnitMark.STAFF -> {
            drawLine(
                tint,
                start = Offset(cx, cy + s),
                end = Offset(cx, cy - s),
                strokeWidth = 1.5.dp.toPx()
            )
            drawCircle(tint, radius = 2.4.dp.toPx(), center = Offset(cx, cy - s))
        }
        UnitMark.SHIELD -> {
            val shield = Path().apply {
                moveTo(cx - s, cy - s)
                lineTo(cx + s, cy - s)
                lineTo(cx + s, cy + s * 0.4f)
                quadraticTo(cx, cy + s * 1.6f, cx - s, cy + s * 0.4f)
                close()
            }
            drawPath(shield, tint)
        }
        UnitMark.CROSS -> {
            drawLine(
                tint,
                start = Offset(cx - s, cy - s),
                end = Offset(cx + s, cy + s),
                strokeWidth = 2.dp.toPx()
            )
            drawLine(
                tint,
                start = Offset(cx + s, cy - s),
                end = Offset(cx - s, cy + s),
                strokeWidth = 2.dp.toPx()
            )
        }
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
