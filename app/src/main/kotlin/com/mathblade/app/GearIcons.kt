package com.mathblade.app

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.mathblade.R
import kotlin.math.abs

private val IconPanelTop = Color(0xFF1A1F28)
private val IconPanelBottom = Color(0xFF0E1016)
private val IconEdge = Color(0xFF5A4A2E)
private val IconInk = Color(0xFF0B0F17)
private val IconGold = Color(0xFFE6B84A)
private val IconGoldSoft = Color(0xFFC9A24A)

/**
 * Compact vector icon used in equipment cards instead of the old pixel art.
 * Draws on a dark rounded panel with gold accents; scales to any square area.
 */
@Composable
fun GearIcon(
    swordId: String? = null,
    armorId: String? = null,
    amuletId: String? = null,
    modifier: Modifier = Modifier
) {
    Canvas(modifier) {
        val s = size.minDimension
        if (s <= 0f) return@Canvas
        val cx = size.width / 2f
        val cy = size.height / 2f
        val panelTopLeft = Offset(cx - s * 0.48f, cy - s * 0.48f)
        val panelSize = Size(s * 0.96f, s * 0.96f)
        val corner = CornerRadius(s * 0.14f, s * 0.14f)
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(IconPanelTop, IconPanelBottom)),
            topLeft = panelTopLeft,
            size = panelSize,
            cornerRadius = corner
        )
        drawRoundRect(
            color = IconEdge,
            topLeft = panelTopLeft,
            size = panelSize,
            cornerRadius = corner,
            style = Stroke(width = s * 0.018f)
        )
        when {
            swordId != null -> drawSwordIcon(swordId, cx, cy, s)
            armorId != null -> drawArmorIcon(armorId, cx, cy, s)
            amuletId != null -> drawAmuletIcon(amuletId, cx, cy, s)
            else -> drawRuneIcon(cx, cy, s)
        }
    }
}

/** Reverse of the gear mappings in Drawables.kt; unknown/monster ids get a rune. */
@Composable
fun GearIconFromDrawable(resId: Int, modifier: Modifier = Modifier) {
    val swordId = when (resId) {
        R.drawable.sword_rusty -> "rusty"
        R.drawable.sword_apprentice -> "apprentice"
        R.drawable.sword_caravan -> "caravan"
        R.drawable.sword_remainder -> "remainder"
        R.drawable.sword_archmage -> "archmage"
        else -> null
    }
    val armorId = when (resId) {
        R.drawable.armor_canvas -> "canvas"
        R.drawable.armor_leather -> "leather"
        R.drawable.armor_chainmail -> "chainmail"
        else -> null
    }
    val amuletId = when (resId) {
        R.drawable.amulet_beads -> "beads"
        R.drawable.amulet_hourglass -> "hourglass"
        else -> null
    }
    GearIcon(
        swordId = swordId,
        armorId = armorId,
        amuletId = amuletId,
        modifier = modifier
    )
}

private data class SwordStyle(val color: Color, val halfWidth: Float, val shape: Int)

private fun swordStyleFor(id: String): SwordStyle = when (id) {
    "apprentice" -> SwordStyle(Color(0xFFDDE8F2), 0.043f, 0)
    "caravan" -> SwordStyle(Color(0xFFF0C45A), 0.050f, 1)
    "remainder" -> SwordStyle(Color(0xFF8CE4DC), 0.047f, 2)
    "archmage" -> SwordStyle(Color(0xFFC9A6FF), 0.062f, 3)
    else -> SwordStyle(Color(0xFFC47750), 0.047f, 4)
}

private fun DrawScope.drawSwordIcon(id: String, cx: Float, cy: Float, s: Float) {
    val st = swordStyleFor(id)
    val tipY = cy - s * 0.34f
    val guardY = cy + s * 0.12f
    val h = s * st.halfWidth
    val blade = Path().apply {
        when (st.shape) {
            0 -> {
                moveTo(cx, tipY)
                lineTo(cx + h, tipY + s * 0.10f)
                lineTo(cx + h * 0.8f, guardY)
                lineTo(cx - h * 0.8f, guardY)
                lineTo(cx - h, tipY + s * 0.10f)
                close()
            }
            1 -> {
                moveTo(cx, tipY)
                quadraticTo(cx + h * 1.5f, tipY + s * 0.14f, cx + h, cy - s * 0.02f)
                lineTo(cx + h * 0.7f, guardY)
                lineTo(cx - h * 0.7f, guardY)
                lineTo(cx - h, cy - s * 0.02f)
                quadraticTo(cx - h * 1.5f, tipY + s * 0.14f, cx, tipY)
                close()
            }
            2 -> {
                moveTo(cx - h, tipY + s * 0.04f)
                lineTo(cx - h * 0.25f, tipY + s * 0.15f)
                lineTo(cx, tipY + s * 0.06f)
                lineTo(cx + h * 0.25f, tipY + s * 0.15f)
                lineTo(cx + h, tipY + s * 0.04f)
                lineTo(cx + h * 0.85f, guardY)
                lineTo(cx - h * 0.85f, guardY)
                close()
            }
            3 -> {
                moveTo(cx, tipY)
                lineTo(cx + h, tipY + s * 0.09f)
                lineTo(cx + h * 1.12f, cy - s * 0.06f)
                lineTo(cx + h * 0.72f, cy - s * 0.06f)
                lineTo(cx + h * 0.72f, guardY)
                lineTo(cx - h * 0.72f, guardY)
                lineTo(cx - h * 0.72f, cy - s * 0.06f)
                lineTo(cx - h * 1.12f, cy - s * 0.06f)
                lineTo(cx - h, tipY + s * 0.09f)
                close()
            }
            else -> {
                moveTo(cx, tipY)
                lineTo(cx + h, tipY + s * 0.08f)
                lineTo(cx + h * 0.55f, cy - s * 0.10f)
                lineTo(cx + h, cy - s * 0.05f)
                lineTo(cx + h * 0.7f, guardY)
                lineTo(cx - h * 0.8f, guardY)
                lineTo(cx - h, cy - s * 0.08f)
                lineTo(cx - h * 0.6f, cy - s * 0.16f)
                lineTo(cx - h, tipY + s * 0.10f)
                close()
            }
        }
    }
    drawPath(blade, st.color)
    drawPath(blade, IconInk, style = Stroke(width = s * 0.018f))
    drawLine(
        color = Color.White.copy(alpha = 0.45f),
        start = Offset(cx, tipY + s * 0.11f),
        end = Offset(cx, guardY - s * 0.02f),
        strokeWidth = s * 0.012f
    )
    if (st.shape == 4) {
        repeat(3) { i ->
            drawLine(
                color = Color(0xFF7A3E28),
                start = Offset(cx - h * 0.4f, tipY + s * (0.17f + i * 0.08f)),
                end = Offset(cx + h * 0.3f, tipY + s * (0.19f + i * 0.08f)),
                strokeWidth = s * 0.014f
            )
        }
    }
    if (st.shape == 3) {
        repeat(3) { i ->
            drawCircle(IconGold, s * 0.020f, Offset(cx, tipY + s * (0.15f + i * 0.10f)))
        }
    }
    drawGrip(st, cx, s, guardY)
}

private fun DrawScope.drawGrip(st: SwordStyle, cx: Float, s: Float, guardY: Float) {
    val gripBottom = guardY + s * 0.19f
    drawRoundRect(
        color = Color(0xFF6E4A28),
        topLeft = Offset(cx - s * 0.033f, guardY),
        size = Size(s * 0.066f, gripBottom - guardY),
        cornerRadius = CornerRadius(s * 0.02f, s * 0.02f)
    )
    repeat(3) { i ->
        drawLine(
            color = Color(0xFF3A2616),
            start = Offset(cx - s * 0.033f, guardY + s * (0.05f + i * 0.055f)),
            end = Offset(cx + s * 0.033f, guardY + s * (0.07f + i * 0.055f)),
            strokeWidth = s * 0.014f
        )
    }
    if (st.shape == 3) {
        val guard = Path().apply {
            moveTo(cx - s * 0.19f, guardY - s * 0.03f)
            quadraticTo(cx, guardY + s * 0.10f, cx + s * 0.19f, guardY - s * 0.03f)
            quadraticTo(cx, guardY + s * 0.02f, cx - s * 0.19f, guardY - s * 0.03f)
            close()
        }
        drawPath(guard, IconGold)
    } else {
        drawRoundRect(
            color = IconGold,
            topLeft = Offset(cx - s * 0.15f, guardY - s * 0.02f),
            size = Size(s * 0.30f, s * 0.045f),
            cornerRadius = CornerRadius(s * 0.018f, s * 0.018f)
        )
    }
    drawCircle(IconGold, s * 0.045f, Offset(cx, gripBottom + s * 0.01f))
    drawCircle(st.color, s * 0.018f, Offset(cx, gripBottom + s * 0.01f))
}

private data class ArmorStyle(val base: Color, val texture: Int)

private fun armorStyleFor(id: String): ArmorStyle = when (id) {
    "leather" -> ArmorStyle(Color(0xFF8A5A38), 0)
    "chainmail" -> ArmorStyle(Color(0xFFB8C2D0), 2)
    else -> ArmorStyle(Color(0xFF5A4638), 1)
}

private fun DrawScope.drawArmorIcon(id: String, cx: Float, cy: Float, s: Float) {
    val st = armorStyleFor(id)
    val top = cy - s * 0.30f
    val bottom = cy + s * 0.32f
    val chest = Path().apply {
        moveTo(cx - s * 0.24f, top + s * 0.06f)
        lineTo(cx - s * 0.06f, top)
        lineTo(cx + s * 0.06f, top)
        lineTo(cx + s * 0.24f, top + s * 0.06f)
        lineTo(cx + s * 0.30f, top + s * 0.14f)
        lineTo(cx + s * 0.20f, top + s * 0.22f)
        lineTo(cx + s * 0.17f, bottom)
        lineTo(cx - s * 0.17f, bottom)
        lineTo(cx - s * 0.20f, top + s * 0.22f)
        lineTo(cx - s * 0.30f, top + s * 0.14f)
        close()
    }
    drawPath(chest, st.base)
    drawPath(chest, IconInk, style = Stroke(width = s * 0.018f))
    drawArc(
        color = IconInk,
        startAngle = 0f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(cx - s * 0.08f, top - s * 0.01f),
        size = Size(s * 0.16f, s * 0.10f),
        style = Stroke(width = s * 0.014f)
    )
    drawLine(
        color = IconGold,
        start = Offset(cx - s * 0.17f, bottom - s * 0.02f),
        end = Offset(cx + s * 0.17f, bottom - s * 0.02f),
        strokeWidth = s * 0.016f
    )
    drawLine(
        color = IconGoldSoft,
        start = Offset(cx - s * 0.28f, top + s * 0.14f),
        end = Offset(cx - s * 0.19f, top + s * 0.21f),
        strokeWidth = s * 0.014f
    )
    drawLine(
        color = IconGoldSoft,
        start = Offset(cx + s * 0.28f, top + s * 0.14f),
        end = Offset(cx + s * 0.19f, top + s * 0.21f),
        strokeWidth = s * 0.014f
    )
    when (st.texture) {
        0 -> {
            drawLine(
                color = Color(0xFF5A3A20),
                start = Offset(cx, top + s * 0.10f),
                end = Offset(cx, bottom - s * 0.04f),
                strokeWidth = s * 0.020f
            )
            repeat(4) { i ->
                val y = top + s * (0.14f + i * 0.14f)
                drawLine(
                    color = Color(0xFFD8B48A),
                    start = Offset(cx - s * 0.14f, y),
                    end = Offset(cx - s * 0.02f, y + s * 0.02f),
                    strokeWidth = s * 0.012f
                )
                drawLine(
                    color = Color(0xFFD8B48A),
                    start = Offset(cx + s * 0.02f, y + s * 0.02f),
                    end = Offset(cx + s * 0.14f, y),
                    strokeWidth = s * 0.012f
                )
            }
        }
        2 -> {
            for (row in 0..5) {
                for (col in -2..2) {
                    val x = cx + col * s * 0.09f + (if (row % 2 == 0) 0f else s * 0.045f)
                    val y = top + s * (0.12f + row * 0.075f)
                    if (y < bottom - s * 0.03f && abs(x - cx) < s * 0.19f) {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.35f),
                            radius = s * 0.018f,
                            center = Offset(x, y),
                            style = Stroke(width = s * 0.008f)
                        )
                    }
                }
            }
        }
        else -> {
            repeat(5) { i ->
                val y = top + s * (0.16f + i * 0.11f)
                drawLine(
                    color = Color(0xFF8A6E52).copy(alpha = 0.7f),
                    start = Offset(cx - s * 0.16f, y),
                    end = Offset(cx + s * 0.16f, y),
                    strokeWidth = s * 0.012f
                )
            }
            repeat(3) { i ->
                val x = cx + (i - 1) * s * 0.10f
                drawLine(
                    color = Color(0xFF3A2E22).copy(alpha = 0.5f),
                    start = Offset(x, top + s * 0.12f),
                    end = Offset(x, bottom - s * 0.05f),
                    strokeWidth = s * 0.012f
                )
            }
            drawCircle(IconGoldSoft, s * 0.035f, Offset(cx, cy + s * 0.04f))
        }
    }
}

private fun DrawScope.drawAmuletIcon(id: String, cx: Float, cy: Float, s: Float) {
    val chainTop = cy - s * 0.32f
    drawArc(
        color = IconGoldSoft,
        startAngle = 200f,
        sweepAngle = 140f,
        useCenter = false,
        topLeft = Offset(cx - s * 0.16f, chainTop),
        size = Size(s * 0.32f, s * 0.24f),
        style = Stroke(width = s * 0.016f)
    )
    drawCircle(IconGold, s * 0.028f, Offset(cx, chainTop + s * 0.12f))
    if (id == "hourglass") {
        val topY = cy - s * 0.12f
        val botY = cy + s * 0.26f
        val frame = Path().apply {
            moveTo(cx - s * 0.14f, topY)
            lineTo(cx + s * 0.14f, topY)
            lineTo(cx + s * 0.14f, topY + s * 0.03f)
            lineTo(cx + s * 0.04f, cy + s * 0.07f)
            lineTo(cx + s * 0.14f, botY - s * 0.03f)
            lineTo(cx + s * 0.14f, botY)
            lineTo(cx - s * 0.14f, botY)
            lineTo(cx - s * 0.14f, botY - s * 0.03f)
            lineTo(cx - s * 0.04f, cy + s * 0.07f)
            lineTo(cx - s * 0.14f, topY + s * 0.03f)
            close()
        }
        drawPath(frame, IconGold)
        drawPath(
            Path().apply {
                moveTo(cx - s * 0.10f, topY + s * 0.04f)
                lineTo(cx + s * 0.10f, topY + s * 0.04f)
                lineTo(cx, cy + s * 0.05f)
                close()
            },
            Color(0xFFE6D090)
        )
        drawPath(
            Path().apply {
                moveTo(cx, cy + s * 0.09f)
                lineTo(cx + s * 0.10f, botY - s * 0.04f)
                lineTo(cx - s * 0.10f, botY - s * 0.04f)
                close()
            },
            IconGold
        )
        drawRoundRect(
            color = IconGold,
            topLeft = Offset(cx - s * 0.16f, topY - s * 0.02f),
            size = Size(s * 0.32f, s * 0.04f),
            cornerRadius = CornerRadius(s * 0.01f, s * 0.01f)
        )
        drawRoundRect(
            color = IconGold,
            topLeft = Offset(cx - s * 0.16f, botY - s * 0.01f),
            size = Size(s * 0.32f, s * 0.04f),
            cornerRadius = CornerRadius(s * 0.01f, s * 0.01f)
        )
    } else {
        val beads = listOf(
            Offset(-0.20f, -0.02f),
            Offset(-0.12f, 0.10f),
            Offset(0f, 0.16f),
            Offset(0.12f, 0.10f),
            Offset(0.20f, -0.02f)
        )
        drawLine(
            color = IconGoldSoft,
            start = Offset(cx - s * 0.20f, cy - s * 0.02f),
            end = Offset(cx - s * 0.12f, cy + s * 0.10f),
            strokeWidth = s * 0.016f
        )
        drawLine(
            color = IconGoldSoft,
            start = Offset(cx + s * 0.20f, cy - s * 0.02f),
            end = Offset(cx + s * 0.12f, cy + s * 0.10f),
            strokeWidth = s * 0.016f
        )
        beads.forEach { b ->
            drawCircle(IconGold, s * 0.045f, Offset(cx + s * b.x, cy + s * b.y))
            drawCircle(
                color = Color.White.copy(alpha = 0.55f),
                radius = s * 0.014f,
                center = Offset(cx + s * b.x - s * 0.012f, cy + s * b.y - s * 0.012f)
            )
        }
        drawCircle(Color(0xFF8CE4DC), s * 0.028f, Offset(cx, cy + s * 0.16f))
    }
}

private fun DrawScope.drawRuneIcon(cx: Float, cy: Float, s: Float) {
    drawCircle(IconGoldSoft.copy(alpha = 0.20f), s * 0.30f, Offset(cx, cy))
    drawCircle(IconGold, s * 0.30f, Offset(cx, cy), style = Stroke(width = s * 0.022f))
    val r = s * 0.16f
    val rune = Path().apply {
        moveTo(cx, cy - r)
        lineTo(cx + r * 0.87f, cy + r * 0.5f)
        lineTo(cx - r * 0.87f, cy + r * 0.5f)
        close()
    }
    drawPath(rune, IconGold, style = Stroke(width = s * 0.022f))
    drawCircle(IconGold, s * 0.025f, Offset(cx, cy))
}
